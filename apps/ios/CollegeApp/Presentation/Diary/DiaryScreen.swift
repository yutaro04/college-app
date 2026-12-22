import SwiftUI

/// 日記タブ（SetLog / BeReal 風）。毎日 2 秒を撮ってみんなで見る「日常」と、その都度作ったイベントでみんなで撮る「イベント」。
/// 撮影はアプリ内カメラ（`ClipCameraView`）、見るのはストーリー風のプレーヤー（`StoryPlayerView`）。動画はどちらも横長（16:9）
struct DiaryScreen: View {
    /// 起動引数 `-InitialSegment event` で最初に開くタブを指定できる（スクリーンショット確認用）
    @State private var mode: Mode = .initial(.daily)
    @State private var showingSettings = false

    enum Mode: String, SegmentOption {
        case daily, event

        var label: String {
            switch self {
            case .daily: return "日常"
            case .event: return "イベント"
            }
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                DiaryHeader(mode: $mode) { showingSettings = true }
                switch mode {
                case .daily: DailyDiaryView()
                case .event: EventClipListView()
                }
            }
            .background(DiaryStyle.background)
            .toolbar(.hidden, for: .navigationBar)
            .sheet(isPresented: $showingSettings) { SettingsScreen() }
        }
    }
}

/// 日記タブの上部（タイトル・設定・日常 / イベントのタブ）。ほかのタブと同じ共通の部品（DesignSystem.swift）で組む
private struct DiaryHeader: View {
    @Binding var mode: DiaryScreen.Mode
    let onSettings: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            AppTopBar("日記") {
                TopBarIconButton("gearshape", action: onSettings)
                    .accessibilityLabel("設定")
            }
            UnderlineTabs(selection: $mode)
        }
        .background(DS.background)
    }
}

/// 全画面のプレーヤーに渡すもの（`.fullScreenCover(item:)` 用）
private struct StorySession: Identifiable {
    let id = UUID()
    let items: [StoryItem]
    var startIndex = 0
    /// その日に撮れるなら日付（「この日に撮る」を出す）
    var postableDate: String?
}

/// カメラを開く先（日常の日付）
private struct CameraTarget: Identifiable {
    let date: String
    var id: String { date }
}

// MARK: - 日常

private struct DailyDiaryView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(DiaryStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var month = Calendar.current.date(from: Calendar.current.dateComponents([.year, .month], from: Date()))!
    @State private var story: StorySession?
    @State private var camera: CameraTarget?
    /// ストーリーの「この日に撮る」から、閉じたあとにカメラを開く
    @State private var pendingCamera: CameraTarget?
    @State private var buildingReel = false
    @State private var openingDay: String?

    private var myId: String { auth.user?.id ?? "" }
    private var monthPrefix: String { String(DateUtil.dateKey(month).prefix(7)) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 32) {
                todaySection
                monthSection

                Button {
                    buildingReel = true
                } label: {
                    Label("思い出ビデオを書き出す", systemImage: "square.and.arrow.up")
                }
                .buttonStyle(DiarySecondaryButtonStyle())
                .disabled(store.mine.isEmpty)

                if let error = store.error {
                    Text(error)
                        .font(.system(size: 13))
                        .foregroundStyle(DiaryStyle.textSecondary)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 20)
            .padding(.bottom, 40)
        }
        .background(DiaryStyle.background)
        .task(id: month) { await store.load(month: month) }
        .refreshable { await store.refresh(month: month) }
        .fullScreenCover(item: $story, onDismiss: {
            if let pendingCamera {
                camera = pendingCamera
                self.pendingCamera = nil
            }
        }) { session in
            StoryPlayerView(
                items: session.items,
                startIndex: session.startIndex,
                onDelete: { item in await delete(item) },
                footer: session.postableDate.map { date in
                    AnyView(
                        Button {
                            pendingCamera = CameraTarget(date: date)
                            story = nil
                        } label: {
                            Label("この日に撮る（あと\(store.remaining(on: date))本）", systemImage: "camera")
                        }
                        .buttonStyle(DarkSecondaryButtonStyle())
                    )
                }
            )
        }
        .fullScreenCover(item: $camera) { target in
            ClipCameraView(outputSize: ClipProcessing.dailySize, title: dayTitle(target.date)) { url in
                try await store.add(source: url, date: target.date, alreadyTrimmed: true)
                toast.show("投稿しました")
            }
        }
        .sheet(isPresented: $buildingReel) { DailyReelSheet(month: month) }
    }

    // MARK: 今日

    private var todaySection: some View {
        let today = store.todayKey
        let mine = store.myClips(on: today)
        let remaining = store.remaining(on: today)
        let everyone = store.count(on: today)
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                Text("今日")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(DiaryStyle.textPrimary)
                Text(TimeRangeFormat.dayLabel(Date()).replacingOccurrences(of: "今日 ", with: ""))
                    .font(.system(size: 13))
                    .foregroundStyle(DiaryStyle.textSecondary)
                Spacer()
                Text("あと\(remaining)本")
                    .font(.system(size: 12))
                    .monospacedDigit()
                    .foregroundStyle(DiaryStyle.textMuted)
            }

            // 今日のいちばん新しい自分のクリップ。まだ無ければ撮る入口
            Button {
                if mine.isEmpty {
                    if remaining > 0 { camera = CameraTarget(date: today) }
                } else {
                    Task { await openDay(today) }
                }
            } label: {
                ZStack {
                    if let latest = mine.last {
                        DailyThumbnail(clip: latest, cornerRadius: 12)
                            .overlay(alignment: .bottomLeading) {
                                HStack(spacing: 6) {
                                    Image(systemName: "play.fill")
                                        .font(.system(size: 12))
                                    Text("今日の2秒 · \(mine.count)本")
                                        .font(.system(size: 13, weight: .semibold))
                                }
                                .foregroundStyle(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(Color.black.opacity(0.45), in: Capsule())
                                .padding(12)
                            }
                    } else {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(DiaryStyle.raised)
                            .aspectRatio(DiaryStyle.clipAspect, contentMode: .fit)
                            .overlay {
                                VStack(spacing: 8) {
                                    Image(systemName: "camera")
                                        .font(.system(size: 32))
                                        .foregroundStyle(DiaryStyle.textMuted)
                                    Text("今日の一瞬を2秒だけ残す")
                                        .font(.system(size: 15))
                                        .foregroundStyle(DiaryStyle.textSecondary)
                                }
                            }
                    }
                }
                .overlay {
                    if openingDay == today { ProgressView().tint(.white) }
                }
            }
            .buttonStyle(DiaryPressableStyle())

            HStack(spacing: 8) {
                if remaining > 0 {
                    Button {
                        camera = CameraTarget(date: today)
                    } label: {
                        Label("2秒を撮る", systemImage: "camera.fill")
                    }
                    .buttonStyle(DiaryPrimaryButtonStyle())
                }
                Button {
                    Task { await openDay(today) }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "person.2")
                        Text("みんなの今日")
                        Text("\(everyone)")
                            .monospacedDigit()
                            .foregroundStyle(DiaryStyle.textSecondary)
                    }
                }
                .buttonStyle(DiarySecondaryButtonStyle())
                .disabled(everyone == 0 && mine.isEmpty)
            }

            Text("連続 \(store.streak)日 · 今月 \(store.mine.filter { $0.date.hasPrefix(monthPrefix) }.count)本 · 合計 \(store.mine.count)本")
                .font(.system(size: 13))
                .monospacedDigit()
                .foregroundStyle(DiaryStyle.textSecondary)
        }
    }

    // MARK: 月のカレンダー

    private var monthDays: [Date?] {
        let cal = Calendar.current
        let range = cal.range(of: .day, in: .month, for: month)!
        let leading = cal.component(.weekday, from: month) - 1
        let days = range.map { cal.date(byAdding: .day, value: $0 - 1, to: month)! }
        return Array(repeating: nil, count: leading) + days
    }

    private var isCurrentMonth: Bool { Calendar.current.isDate(month, equalTo: Date(), toGranularity: .month) }

    private var monthSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 4) {
                Button {
                    month = Calendar.current.date(byAdding: .month, value: -1, to: month)!
                } label: {
                    Image(systemName: "chevron.left").frame(width: 32, height: 32)
                }
                .accessibilityLabel("前の月")
                Text(month.formatted(.dateTime.year().month(.wide).locale(Locale(identifier: "ja_JP"))))
                    .font(.system(size: 17, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(DiaryStyle.textPrimary)
                Button {
                    month = Calendar.current.date(byAdding: .month, value: 1, to: month)!
                } label: {
                    Image(systemName: "chevron.right").frame(width: 32, height: 32)
                }
                .disabled(isCurrentMonth)
                .opacity(isCurrentMonth ? 0.3 : 1)
                .accessibilityLabel("次の月")
                Spacer()
                Button {
                    playMonth()
                } label: {
                    Label("この月を再生", systemImage: "play.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .padding(.horizontal, 12)
                        .frame(height: 32)
                        .background(DiaryStyle.raised, in: Capsule())
                }
                .buttonStyle(DiaryPressableStyle())
                .disabled(store.myClips(inMonth: month).isEmpty)
                .opacity(store.myClips(inMonth: month).isEmpty ? 0.4 : 1)
            }
            .foregroundStyle(DiaryStyle.textPrimary)
            .font(.system(size: 15, weight: .semibold))

            let columns = Array(repeating: GridItem(.flexible(), spacing: 4), count: 7)
            LazyVGrid(columns: columns, spacing: 4) {
                ForEach(AppConstants.dayNames, id: \.self) { name in
                    Text(name)
                        .font(.system(size: 12))
                        .foregroundStyle(DiaryStyle.textMuted)
                        .frame(height: 20)
                }
                ForEach(Array(monthDays.enumerated()), id: \.offset) { _, day in
                    if let day {
                        dayCell(day)
                    } else {
                        Color.clear.aspectRatio(1, contentMode: .fit)
                    }
                }
            }

            Text("写真は自分の2秒、右下の数字はみんなの本数")
                .font(.system(size: 12))
                .foregroundStyle(DiaryStyle.textMuted)
        }
    }

    /// 正方形のマス。自分の投稿があればそのサムネイル、右下にみんなの本数
    private func dayCell(_ day: Date) -> some View {
        let key = DateUtil.dateKey(day)
        let isFuture = key > store.todayKey
        let isToday = key == store.todayKey
        let mine = store.myClips(on: key).last
        let count = store.count(on: key)
        return Button {
            Task { await openDay(key) }
        } label: {
            ZStack {
                if let mine {
                    Color.clear
                        .overlay { DailyThumbnail(clip: mine, cornerRadius: 0, fill: true) }
                        .clipped()
                } else {
                    DiaryStyle.raised.opacity(isFuture ? 0.4 : 1)
                }
            }
            .aspectRatio(1, contentMode: .fit)
            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
            .overlay(alignment: .topLeading) {
                HStack(spacing: 3) {
                    Text("\(Calendar.current.component(.day, from: day))")
                        .font(.system(size: 12, weight: isToday ? .semibold : .regular))
                        .monospacedDigit()
                        .foregroundStyle(mine != nil ? .white : (isToday ? DiaryStyle.textPrimary : DiaryStyle.textSecondary))
                        .shadow(color: .black.opacity(mine != nil ? 0.5 : 0), radius: 2)
                    if isToday {
                        Circle().fill(DiaryStyle.accent).frame(width: 6, height: 6)
                    }
                }
                .padding(4)
            }
            .overlay(alignment: .bottomTrailing) {
                if count > 0 {
                    Text("\(count)")
                        .font(.system(size: 12, weight: .semibold))
                        .monospacedDigit()
                        .foregroundStyle(mine != nil ? .white : DiaryStyle.textSecondary)
                        .padding(.horizontal, 4)
                        .background {
                            if mine != nil { Capsule().fill(Color.black.opacity(0.5)) }
                        }
                        .padding(3)
                }
            }
            .overlay {
                if openingDay == key { ProgressView().controlSize(.small) }
            }
            .overlay(
                RoundedRectangle(cornerRadius: 6, style: .continuous)
                    .stroke(isToday ? DiaryStyle.textPrimary : .clear, lineWidth: 2)
            )
        }
        .buttonStyle(DiaryPressableStyle())
        .disabled(isFuture)
    }

    // MARK: 開く

    private func dayTitle(_ key: String) -> String {
        DateUtil.date(fromKey: key).map(TimeRangeFormat.dayLabel) ?? key
    }

    private func canPost(_ key: String) -> Bool {
        key <= store.todayKey && store.remaining(on: key) > 0
    }

    /// その日のみんなのクリップをストーリーで流す。1 本も無ければ、撮れる日ならカメラを開く
    private func openDay(_ key: String) async {
        openingDay = key
        await store.loadDay(key)
        openingDay = nil
        let clips = (store.clipsByDate[key] ?? []).sorted { $0.createdAt < $1.createdAt }
        guard !clips.isEmpty else {
            if canPost(key) {
                camera = CameraTarget(date: key)
            } else {
                toast.show("この日のクリップはありません")
            }
            return
        }
        let items = clips.map { clip in
            StoryItem(
                id: clip.id,
                author: clip.author,
                title: clip.residentId == myId ? "あなた" : clip.author.displayName,
                subtitle: "\(dayTitle(key)) \(timeLabel(clip.createdAt))",
                isMine: clip.residentId == myId,
                load: { await store.prepareVideo(clip) }
            )
        }
        story = StorySession(items: items, postableDate: canPost(key) ? key : nil)
    }

    /// 表示中の月の自分のクリップを日付順に続けて流す
    private func playMonth() {
        let clips = store.myClips(inMonth: month)
        guard !clips.isEmpty else { return }
        let items = clips.map { clip in
            StoryItem(
                id: clip.id,
                author: clip.author,
                title: dayTitle(clip.date),
                subtitle: timeLabel(clip.createdAt),
                isMine: true,
                load: { await store.prepareVideo(clip) }
            )
        }
        story = StorySession(items: items)
    }

    private func timeLabel(_ iso: String) -> String {
        guard let date = ISODate.parse(iso) else { return "" }
        return date.formatted(.dateTime.hour().minute().locale(Locale(identifier: "ja_JP")))
    }

    private func delete(_ item: StoryItem) async -> Bool {
        guard let clip = store.mine.first(where: { $0.id == item.id }) else { return false }
        do {
            try await store.delete(clip)
            toast.show("削除しました")
            return true
        } catch {
            toast.show(error.localizedDescription)
            return false
        }
    }
}

/// 日常クリップのサムネイル（サーバーから取った JPEG）。まだ無ければ一段上の面
private struct DailyThumbnail: View {
    let clip: DailyClip
    var cornerRadius: CGFloat = 8
    /// 枠いっぱいに切り抜く（カレンダーのマス用）。false なら 16:9 の枠を作る
    var fill = false

    @Environment(DiaryStore.self) private var store

    var body: some View {
        if fill {
            image
        } else {
            // 形は 16:9 の枠で決め、画像は枠に合わせて切り抜く（縦長で撮られた古いクリップでもマスが伸びないように）
            DiaryStyle.raised
                .aspectRatio(DiaryStyle.clipAspect, contentMode: .fit)
                .overlay { image }
                .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        }
    }

    @ViewBuilder
    private var image: some View {
        if let url = store.thumbnailURL(clip), let image = UIImage(contentsOfFile: url.path) {
            Image(uiImage: image)
                .resizable()
                .scaledToFill()
        } else {
            DiaryStyle.raised
        }
    }
}

/// 日常の思い出ビデオ（自分のクリップ。期間 + 任意の音源）を書き出して共有する
private struct DailyReelSheet: View {
    let month: Date

    @Environment(DiaryStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var start = Date()
    @State private var end = Date()
    @State private var music: URL?
    @State private var composing = false
    @State private var output: ExportedVideo?

    private var count: Int { store.myClips(from: start, to: end).count }

    var body: some View {
        NavigationStack {
            Form {
                Section("期間") {
                    DatePicker("から", selection: $start, displayedComponents: .date)
                    DatePicker("まで", selection: $end, in: start..., displayedComponents: .date)
                    Text("自分の\(count)本 · 約\(Int(Double(count) * ClipProcessing.clipSeconds))秒の動画になります")
                        .font(.system(size: 13))
                        .foregroundStyle(DiaryStyle.textSecondary)
                }
                Section("音楽（任意）") {
                    MusicPickerButton(music: $music)
                }
                Section {
                    Button {
                        Task { await compose() }
                    } label: {
                        if composing {
                            HStack { ProgressView(); Text("書き出し中") }
                        } else {
                            Text("作る")
                        }
                    }
                    .disabled(composing || count == 0)
                }
            }
            .navigationTitle("思い出ビデオ")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("閉じる") { dismiss() }
                }
            }
            .onAppear {
                let cal = Calendar.current
                start = month
                let monthEnd = cal.date(byAdding: DateComponents(month: 1, day: -1), to: month)!
                end = min(monthEnd, Date())
            }
            .sheet(item: $output) { video in
                VideoPlayerSheet(url: video.url, title: "思い出ビデオ")
            }
        }
    }

    private func compose() async {
        composing = true
        defer { composing = false }
        do {
            output = ExportedVideo(url: try await store.compose(from: start, to: end, music: music))
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

/// 書き出した動画（`.sheet(item:)` 用）
struct ExportedVideo: Identifiable {
    let url: URL
    var id: URL { url }
}

// MARK: - イベント

/// その都度作ったイベントの一覧（カレンダーの予定とは結び付けない）
private struct EventClipListView: View {
    @Environment(EventClipsStore.self) private var store

    @State private var creating = false
    @State private var opened: EventSummary?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                VStack(alignment: .leading, spacing: 12) {
                    Button {
                        creating = true
                    } label: {
                        Label("イベントを作る", systemImage: "plus")
                    }
                    .buttonStyle(DiaryPrimaryButtonStyle())
                    Text("イベントを作って、みんなで2秒ずつ撮り、1本の思い出ビデオにします")
                        .font(.system(size: 13))
                        .foregroundStyle(DiaryStyle.textSecondary)
                }
                .padding(.horizontal, 16)
                .padding(.top, 20)
                .padding(.bottom, 12)

                if store.events.isEmpty, !store.loadingEvents {
                    VStack(spacing: 8) {
                        Image(systemName: "film.stack")
                            .font(.system(size: 32))
                            .foregroundStyle(DiaryStyle.textMuted)
                        Text("まだイベントはありません")
                            .font(.system(size: 15))
                            .foregroundStyle(DiaryStyle.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 48)
                }

                ForEach(store.events) { event in
                    NavigationLink {
                        EventClipsView(event: event)
                    } label: {
                        DiaryEventRow(event: event, count: store.count(for: event))
                    }
                    .buttonStyle(.plain)
                    Rectangle().fill(DiaryStyle.hairline).frame(height: 0.5).padding(.leading, 80)
                }

                if let error = store.error {
                    Text(error)
                        .font(.system(size: 13))
                        .foregroundStyle(DiaryStyle.textSecondary)
                        .padding(16)
                }
            }
            .padding(.bottom, 40)
        }
        .background(DiaryStyle.background)
        .overlay {
            if store.loadingEvents { ProgressView() }
        }
        .task { await store.loadEvents() }
        .refreshable { await store.loadEvents(force: true) }
        .sheet(isPresented: $creating) {
            CreateEventSheet { event in opened = event }
        }
        .navigationDestination(item: $opened) { EventClipsView(event: $0) }
    }
}

/// イベントの行（左に日付のブロック、右に名前と本数）
private struct DiaryEventRow: View {
    let event: EventSummary
    let count: Int

    private var date: Date? { DateUtil.date(fromKey: event.eventDate) }

    var body: some View {
        HStack(spacing: 16) {
            VStack(spacing: 0) {
                Text(date.map { "\(Calendar.current.component(.month, from: $0))月" } ?? "")
                    .font(.system(size: 12))
                    .foregroundStyle(DiaryStyle.textSecondary)
                Text(date.map { "\(Calendar.current.component(.day, from: $0))" } ?? "")
                    .font(.system(size: 17, weight: .semibold))
                    .monospacedDigit()
                    .foregroundStyle(DiaryStyle.textPrimary)
            }
            .frame(width: 48, height: 48)
            .background(DiaryStyle.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))

            VStack(alignment: .leading, spacing: 4) {
                Text(event.title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(DiaryStyle.textPrimary)
                    .lineLimit(1)
                Text(count == 0 ? "まだクリップはありません" : "\(count)本のクリップ")
                    .font(.system(size: 12))
                    .monospacedDigit()
                    .foregroundStyle(DiaryStyle.textMuted)
            }
            Spacer()
            Image(systemName: "chevron.right")
                .font(.system(size: 13))
                .foregroundStyle(DiaryStyle.textMuted)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .contentShape(Rectangle())
    }
}

/// イベントを作る（名前と日付だけ）
private struct CreateEventSheet: View {
    let onCreated: (EventSummary) -> Void

    @Environment(EventClipsStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var date = Date()
    @State private var saving = false

    private var trimmed: String { title.trimmingCharacters(in: .whitespacesAndNewlines) }

    var body: some View {
        NavigationStack {
            Form {
                Section("イベント名") {
                    TextField("例：屋上BBQ", text: $title)
                }
                Section {
                    DatePicker("日付", selection: $date, displayedComponents: .date)
                }
            }
            .navigationTitle("イベントを作る")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("やめる") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("作る") { Task { await save() } }
                        .disabled(trimmed.isEmpty || trimmed.count > 60 || saving)
                }
            }
        }
        .presentationDetents([.medium])
    }

    private func save() async {
        saving = true
        defer { saving = false }
        do {
            let event = try await store.create(title: trimmed, date: date)
            dismiss()
            onCreated(event)
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

/// 1 つのイベントのクリップ（みんなの分）と思い出ビデオ
struct EventClipsView: View {
    let event: EventSummary

    @Environment(AuthStore.self) private var auth
    @Environment(EventClipsStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var story: StorySession?
    @State private var showingCamera = false
    @State private var music: URL?
    @State private var composing = false
    @State private var output: ExportedVideo?

    private var clips: [EventClip] { store.clips(for: event).sorted { $0.createdAt < $1.createdAt } }
    /// 思い出ビデオに使える（ダウンロード済みの）本数
    private var readyCount: Int { clips.filter { store.localURL($0) != nil }.count }
    private var myId: String { auth.user?.id ?? "" }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 32) {
                VStack(alignment: .leading, spacing: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(event.title)
                            .font(.system(size: 28, weight: .semibold))
                            .foregroundStyle(DiaryStyle.textPrimary)
                            .lineLimit(2)
                        Text(DateUtil.date(fromKey: event.eventDate).map(TimeRangeFormat.dayLabel) ?? event.eventDate)
                            .font(.system(size: 13))
                            .foregroundStyle(DiaryStyle.textSecondary)
                    }
                    Button {
                        showingCamera = true
                    } label: {
                        Label("2秒を撮る", systemImage: "camera.fill")
                    }
                    .buttonStyle(DiaryPrimaryButtonStyle())
                }

                VStack(alignment: .leading, spacing: 12) {
                    HStack(alignment: .firstTextBaseline) {
                        Text("みんなのクリップ")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(DiaryStyle.textPrimary)
                        Text("\(clips.count)")
                            .font(.system(size: 12))
                            .monospacedDigit()
                            .foregroundStyle(DiaryStyle.textMuted)
                        Spacer()
                        if readyCount > 0 {
                            Button {
                                open(at: 0)
                            } label: {
                                Label("続けて再生", systemImage: "play.fill")
                                    .font(.system(size: 13, weight: .semibold))
                                    .padding(.horizontal, 12)
                                    .frame(height: 32)
                                    .background(DiaryStyle.raised, in: Capsule())
                            }
                            .buttonStyle(DiaryPressableStyle())
                            .foregroundStyle(DiaryStyle.textPrimary)
                        }
                    }

                    if clips.isEmpty, !store.loading {
                        Text("まだクリップはありません。最初の2秒を撮りましょう")
                            .font(.system(size: 15))
                            .foregroundStyle(DiaryStyle.textSecondary)
                            .padding(.vertical, 16)
                    }

                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 2), spacing: 4) {
                        ForEach(Array(clips.enumerated()), id: \.element.id) { offset, clip in
                            Button {
                                open(at: offset)
                            } label: {
                                thumbnail(clip)
                                    .aspectRatio(DiaryStyle.clipAspect, contentMode: .fit)
                                    .overlay(alignment: .bottomLeading) {
                                        Text(authorName(clip))
                                            .font(.system(size: 12, weight: .semibold))
                                            .foregroundStyle(.white)
                                            .shadow(color: .black.opacity(0.6), radius: 2)
                                            .padding(6)
                                    }
                            }
                            .buttonStyle(DiaryPressableStyle())
                            .disabled(store.localURL(clip) == nil)
                        }
                    }

                    if let error = store.error {
                        Text(error)
                            .font(.system(size: 13))
                            .foregroundStyle(DiaryStyle.textSecondary)
                    }
                }

                VStack(alignment: .leading, spacing: 12) {
                    Text("思い出ビデオ")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(DiaryStyle.textPrimary)
                    MusicPickerButton(music: $music, required: true)
                    Button {
                        Task { await compose() }
                    } label: {
                        if composing {
                            HStack(spacing: 8) { ProgressView().tint(.white); Text("書き出し中") }
                        } else {
                            Text("\(readyCount)本をつなげて作る")
                        }
                    }
                    .buttonStyle(DiaryPrimaryButtonStyle())
                    .disabled(composing || readyCount == 0 || music == nil)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .background(DiaryStyle.background)
        .navigationBarTitleDisplayMode(.inline)
        .overlay {
            if store.loading {
                ProgressView("クリップを読み込み中")
                    .padding(20)
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
            }
        }
        .task { await store.load(event) }
        .refreshable { await store.load(event) }
        .fullScreenCover(item: $story) { session in
            StoryPlayerView(items: session.items, startIndex: session.startIndex) { item in
                await delete(item)
            }
        }
        .clipCamera(isPresented: $showingCamera, size: ClipProcessing.eventSize, title: event.title) { url in
            try await store.add(source: url, to: event, alreadyTrimmed: true)
            toast.show("投稿しました")
        }
        .sheet(item: $output) { video in
            VideoPlayerSheet(url: video.url, title: "思い出ビデオ")
        }
    }

    /// ダウンロードが済むまではサムネイルの代わりにくるくるを出す
    @ViewBuilder
    private func thumbnail(_ clip: EventClip) -> some View {
        if let url = store.localURL(clip) {
            ClipThumbnail(url: url, cornerRadius: 6)
        } else {
            RoundedRectangle(cornerRadius: 6, style: .continuous)
                .fill(DiaryStyle.raised)
                .overlay { ProgressView() }
        }
    }

    private func authorName(_ clip: EventClip) -> String {
        clip.residentId == myId ? "あなた" : clip.author.displayName
    }

    /// ダウンロード済みのクリップをストーリーで流す（押したものから）
    private func open(at offset: Int) {
        let ready = clips.filter { store.localURL($0) != nil }
        guard !ready.isEmpty else { return }
        let start = clips.indices.contains(offset) ? (ready.firstIndex { $0.id == clips[offset].id } ?? 0) : 0
        let items = ready.map { clip in
            StoryItem(
                id: clip.id,
                author: clip.author,
                title: authorName(clip),
                subtitle: event.title,
                isMine: clip.residentId == myId,
                load: { store.localURL(clip) }
            )
        }
        story = StorySession(items: items, startIndex: start)
    }

    private func delete(_ item: StoryItem) async -> Bool {
        guard let clip = clips.first(where: { $0.id == item.id }) else { return false }
        do {
            try await store.delete(clip)
            toast.show("削除しました")
            return true
        } catch {
            toast.show(error.localizedDescription)
            return false
        }
    }

    private func compose() async {
        guard let music else { return }
        composing = true
        defer { composing = false }
        do {
            output = ExportedVideo(url: try await store.compose(event, music: music))
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}
