import SwiftUI

/// 日記タブ。setlog 風に毎日 2 秒を撮ってみんなで見る「日常」と、その都度作ったイベントでみんなで撮る「イベント」。
/// 動画はどちらも横長（16:9）に固定する
struct DiaryScreen: View {
    @Environment(AuthStore.self) private var auth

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
            Group {
                switch mode {
                case .daily: DailyDiaryView()
                case .event: EventClipListView()
                }
            }
            .safeAreaInset(edge: .top, spacing: 0) { SegmentBar(selection: $mode) }
            .background(Theme.surface)
            .navigationTitle("日記")
            .navigationBarTitleDisplayMode(.large)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        showingSettings = true
                    } label: {
                        Image(systemName: "gearshape")
                    }
                }
            }
            .sheet(isPresented: $showingSettings) { SettingsScreen() }
        }
    }
}

/// 動画の縦横比（横画面に固定）
private let clipAspect: CGFloat = 16 / 9

/// 日常クリップを投稿してトーストで結果を出す（今日のカードと、日付のシートから使う）
@MainActor
private func postDailyClip(_ url: URL, date: String, store: DiaryStore, toast: ToastCenter) async {
    do {
        try await store.add(source: url, date: date)
        toast.show("投稿しました")
    } catch {
        toast.show(error.localizedDescription)
    }
}

// MARK: - 日常

private struct DailyDiaryView: View {
    @Environment(DiaryStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var month = Calendar.current.date(from: Calendar.current.dateComponents([.year, .month], from: Date()))!
    @State private var selectedDay: DaySelection?
    @State private var buildingReel = false

    struct DaySelection: Identifiable {
        let dateKey: String
        var id: String { dateKey }
    }

    private var monthPrefix: String { String(DateUtil.dateKey(month).prefix(7)) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                todayCard

                HStack(spacing: 10) {
                    stat("連続", "\(store.streak)日", icon: "flame.fill")
                    stat("今月", "\(store.mine.filter { $0.date.hasPrefix(monthPrefix) }.count)本", icon: "film.stack")
                    stat("合計", "\(store.mine.count)本", icon: "square.stack.3d.up.fill")
                }

                monthGrid

                if let error = store.error {
                    Text(error)
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                }

                Button {
                    buildingReel = true
                } label: {
                    Label("自分の思い出ビデオを作る", systemImage: "sparkles.tv")
                }
                .buttonStyle(PrimaryButtonStyle())
                .disabled(store.mine.isEmpty)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 32)
        }
        .task(id: month) { await store.load(month: month) }
        .refreshable { await store.refresh(month: month) }
        .sheet(item: $selectedDay) { DayClipsSheet(dateKey: $0.dateKey) }
        .sheet(isPresented: $buildingReel) { DailyReelSheet(month: month) }
    }

    // MARK: 今日

    private var todayCard: some View {
        let today = store.todayKey
        let mine = store.myClips(on: today)
        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("今日の2秒")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(Theme.textSecondary)
                Spacer()
                Text("あと\(store.remaining(on: today))本 · \(TimeRangeFormat.dayLabel(Date()))")
                    .font(.system(size: 12))
                    .foregroundStyle(Theme.textTertiary)
            }
            if mine.isEmpty {
                Text("今日の一瞬を2秒だけ残しましょう（1日\(DiaryStore.perDayMax)本まで）。みんなの今日も見られます。")
                    .font(.system(size: 12))
                    .foregroundStyle(Theme.textSecondary)
            } else {
                HStack(spacing: 8) {
                    ForEach(mine) { clip in
                        DailyThumbnail(clip: clip, cornerRadius: 6)
                            .frame(width: 96)
                    }
                    Spacer(minLength: 0)
                }
            }
            if store.remaining(on: today) > 0 {
                ClipSourceButtons { url in await postDailyClip(url, date: today, store: store, toast: toast) }
            }
            Button {
                selectedDay = DaySelection(dateKey: today)
            } label: {
                Label("みんなの今日を見る（\(store.count(on: today))本）", systemImage: "person.3.sequence")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(SecondaryButtonStyle())
        }
        .cardStyle()
    }

    private func stat(_ label: String, _ value: String, icon: String) -> some View {
        VStack(spacing: 4) {
            Image(systemName: icon)
                .font(.system(size: 14))
                .foregroundStyle(Theme.primary)
            Text(value)
                .font(.system(size: 17, weight: .bold))
                .foregroundStyle(Theme.textPrimary)
            Text(label)
                .font(.system(size: 10))
                .foregroundStyle(Theme.textTertiary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 12)
        .background(Theme.card, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    // MARK: カレンダー

    private var monthDays: [Date?] {
        let cal = Calendar.current
        let range = cal.range(of: .day, in: .month, for: month)!
        let leading = cal.component(.weekday, from: month) - 1
        let days = range.map { cal.date(byAdding: .day, value: $0 - 1, to: month)! }
        return Array(repeating: nil, count: leading) + days
    }

    private var monthGrid: some View {
        VStack(spacing: 10) {
            HStack {
                Button {
                    month = Calendar.current.date(byAdding: .month, value: -1, to: month)!
                } label: {
                    Image(systemName: "chevron.left")
                }
                Spacer()
                Text(month.formatted(.dateTime.year().month(.wide).locale(Locale(identifier: "ja_JP"))))
                    .font(.system(size: 15, weight: .bold))
                Spacer()
                Button {
                    month = Calendar.current.date(byAdding: .month, value: 1, to: month)!
                } label: {
                    Image(systemName: "chevron.right")
                }
                .disabled(Calendar.current.isDate(month, equalTo: Date(), toGranularity: .month))
            }
            .font(.system(size: 14, weight: .semibold))

            let columns = Array(repeating: GridItem(.flexible(), spacing: 3), count: 7)
            LazyVGrid(columns: columns, spacing: 3) {
                ForEach(AppConstants.dayNames, id: \.self) { name in
                    Text(name)
                        .font(.system(size: 10))
                        .foregroundStyle(Theme.textTertiary)
                }
                ForEach(Array(monthDays.enumerated()), id: \.offset) { _, day in
                    if let day {
                        dayCell(day)
                    } else {
                        Color.clear.aspectRatio(clipAspect, contentMode: .fit)
                    }
                }
            }
            HStack(spacing: 12) {
                Label("自分の投稿", systemImage: "photo")
                Label("数字はみんなの本数", systemImage: "number")
            }
            .font(.system(size: 10))
            .foregroundStyle(Theme.textTertiary)
        }
        .cardStyle(padding: 12)
    }

    /// 横長のマス。自分の投稿があればそのサムネイル、無くてもみんなの投稿があれば色を付け、右下にみんなの本数を出す
    private func dayCell(_ day: Date) -> some View {
        let key = DateUtil.dateKey(day)
        let isFuture = day > Date()
        let isToday = Calendar.current.isDateInToday(day)
        let mine = store.myClips(on: key).first
        let count = store.count(on: key)
        return Button {
            selectedDay = DaySelection(dateKey: key)
        } label: {
            ZStack {
                if let mine {
                    DailyThumbnail(clip: mine, cornerRadius: 4)
                } else {
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .fill(count > 0 ? Theme.primary.opacity(0.18) : Color(.tertiarySystemFill).opacity(isFuture ? 0.4 : 1))
                }
            }
            .aspectRatio(clipAspect, contentMode: .fit)
            .overlay(alignment: .topLeading) {
                Text("\(Calendar.current.component(.day, from: day))")
                    .font(.system(size: 9, weight: isToday ? .heavy : .semibold))
                    .foregroundStyle(mine != nil ? .white : (isToday ? Theme.primary : Theme.textTertiary))
                    .shadow(color: .black.opacity(mine != nil ? 0.6 : 0), radius: 1.5)
                    .padding(.horizontal, 3)
            }
            .overlay(alignment: .bottomTrailing) {
                if count > 0 {
                    Text("\(count)")
                        .font(.system(size: 8, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 3)
                        .background(Theme.primary, in: Capsule())
                        .padding(2)
                }
            }
            .overlay(
                RoundedRectangle(cornerRadius: 4, style: .continuous)
                    .stroke(isToday ? Theme.primary : .clear, lineWidth: 1.5)
            )
        }
        .buttonStyle(.plain)
        .disabled(isFuture)
    }
}

/// 日常クリップのサムネイル（サーバーから取った JPEG）。まだ無ければ灰色
private struct DailyThumbnail: View {
    let clip: DailyClip
    var cornerRadius: CGFloat = 8

    @Environment(DiaryStore.self) private var store

    var body: some View {
        // 形は 16:9 の枠で決め、画像は枠に合わせて切り抜く（縦長で撮られた古いクリップでもマスが伸びないように）
        Color(.tertiarySystemFill)
            .aspectRatio(clipAspect, contentMode: .fit)
            .overlay {
                if let url = store.thumbnailURL(clip), let image = UIImage(contentsOfFile: url.path) {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
    }
}

/// ある日のみんなのクリップ。自分の分は消せる（消すと枠が戻る）。枠が残っていれば投稿できる
private struct DayClipsSheet: View {
    let dateKey: String

    @Environment(AuthStore.self) private var auth
    @Environment(DiaryStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var playing: PlayingClip?
    @State private var preparing: String?

    struct PlayingClip: Identifiable {
        let clip: DailyClip
        let url: URL
        var id: String { clip.id }
    }

    private var title: String {
        DateUtil.date(fromKey: dateKey).map(TimeRangeFormat.dayLabel) ?? dateKey
    }

    private var clips: [DailyClip] { store.clipsByDate[dateKey] ?? [] }
    private var myId: String { auth.user?.id ?? "" }
    private var canPost: Bool { dateKey <= store.todayKey && store.remaining(on: dateKey) > 0 }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if canPost {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("この日に投稿（あと\(store.remaining(on: dateKey))本）")
                                .font(.system(size: 12))
                                .foregroundStyle(Theme.textTertiary)
                            ClipSourceButtons { url in await postDailyClip(url, date: dateKey, store: store, toast: toast) }
                        }
                        .cardStyle()
                    }

                    Text("みんなの2秒 (\(clips.count))")
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textTertiary)
                        .padding(.horizontal, 4)

                    if clips.isEmpty, !store.loadingDay {
                        Text("この日のクリップはまだありません")
                            .font(.system(size: 14))
                            .foregroundStyle(Theme.textTertiary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 24)
                    }

                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 2), spacing: 8) {
                        ForEach(clips) { clip in
                            Button {
                                Task { await play(clip) }
                            } label: {
                                DailyThumbnail(clip: clip)
                                    .overlay(alignment: .bottomLeading) {
                                        Text(clip.residentId == myId ? "あなた" : clip.author.displayName)
                                            .font(.system(size: 11, weight: .semibold))
                                            .foregroundStyle(.white)
                                            .shadow(color: .black.opacity(0.6), radius: 2)
                                            .padding(6)
                                    }
                                    .overlay {
                                        if preparing == clip.id { ProgressView().tint(.white) }
                                    }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(16)
            }
            .background(Theme.surface)
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("閉じる") { dismiss() }
                }
            }
            .overlay {
                if store.loadingDay { ProgressView() }
            }
            .task { await store.loadDay(dateKey) }
            .refreshable { await store.loadDay(dateKey) }
            .sheet(item: $playing) { item in
                VideoPlayerSheet(
                    url: item.url,
                    title: item.clip.residentId == myId ? "あなた" : item.clip.author.displayName,
                    extraActions: item.clip.residentId == myId ? AnyView(
                        Button("自分のクリップを削除", role: .destructive) {
                            Task { await delete(item.clip) }
                        }
                        .font(.system(size: 13))
                    ) : nil
                )
            }
        }
    }

    private func play(_ clip: DailyClip) async {
        preparing = clip.id
        defer { preparing = nil }
        if let url = await store.prepareVideo(clip) {
            playing = PlayingClip(clip: clip, url: url)
        } else {
            toast.show("動画を読み込めませんでした")
        }
    }

    private func delete(_ clip: DailyClip) async {
        do {
            try await store.delete(clip)
            playing = nil
            toast.show("削除しました")
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

/// 日常の思い出ビデオ（自分のクリップ。期間 + 任意の音源）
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
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                }
                Section("音楽（任意）") {
                    MusicPickerButton(music: $music)
                }
                Section {
                    Button {
                        Task { await compose() }
                    } label: {
                        if composing {
                            HStack { ProgressView(); Text("書き出し中…") }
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
            VStack(alignment: .leading, spacing: 10) {
                Text("イベントを作って、みんなで2秒ずつ撮り、1本の思い出ビデオにしましょう")
                    .font(.system(size: 12))
                    .foregroundStyle(Theme.textSecondary)
                    .padding(.horizontal, 4)

                Button {
                    creating = true
                } label: {
                    Label("イベントを作る", systemImage: "plus")
                }
                .buttonStyle(PrimaryButtonStyle())

                if store.events.isEmpty, !store.loadingEvents {
                    Text("まだイベントはありません")
                        .font(.system(size: 14))
                        .foregroundStyle(Theme.textTertiary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 40)
                }

                ForEach(store.events) { event in
                    NavigationLink {
                        EventClipsView(event: event)
                    } label: {
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 3) {
                                Text(event.title)
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(Theme.textPrimary)
                                    .lineLimit(1)
                                Text(DateUtil.date(fromKey: event.eventDate).map(TimeRangeFormat.dayLabel) ?? event.eventDate)
                                    .font(.system(size: 11))
                                    .foregroundStyle(Theme.textTertiary)
                            }
                            Spacer()
                            Label("\(store.count(for: event))", systemImage: "film")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Theme.textSecondary)
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Theme.textTertiary)
                        }
                        .cardStyle(padding: 14)
                    }
                    .buttonStyle(.plain)
                }

                if let error = store.error {
                    Text(error)
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 32)
        }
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
                    TextField("例: 屋上BBQ", text: $title)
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

    @State private var playing: EventClip?
    @State private var music: URL?
    @State private var composing = false
    @State private var output: ExportedVideo?

    private var clips: [EventClip] { store.clips(for: event) }
    /// 思い出ビデオに使える（ダウンロード済みの）本数
    private var readyCount: Int { clips.filter { store.localURL($0) != nil }.count }
    private var myId: String { auth.user?.id ?? "" }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(event.title)
                        .font(.system(size: 18, weight: .bold))
                    Text(DateUtil.date(fromKey: event.eventDate).map(TimeRangeFormat.dayLabel) ?? event.eventDate)
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("あなたも2秒を投稿")
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textTertiary)
                    ClipSourceButtons { url in
                        do {
                            try await store.add(source: url, to: event)
                            toast.show("投稿しました")
                        } catch {
                            toast.show(error.localizedDescription)
                        }
                    }
                }
                .cardStyle()

                Text("みんなのクリップ (\(clips.count))")
                    .font(.system(size: 12))
                    .foregroundStyle(Theme.textTertiary)
                    .padding(.horizontal, 4)

                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 2), spacing: 8) {
                    ForEach(clips) { clip in
                        Button {
                            playing = clip
                        } label: {
                            thumbnail(clip)
                                .aspectRatio(clipAspect, contentMode: .fit)
                                .overlay(alignment: .bottomLeading) {
                                    Text(authorName(clip))
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundStyle(.white)
                                        .shadow(color: .black.opacity(0.6), radius: 2)
                                        .padding(6)
                                }
                        }
                        .buttonStyle(.plain)
                        .disabled(store.localURL(clip) == nil)
                    }
                }

                if let error = store.error {
                    Text(error)
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                        .padding(.horizontal, 4)
                }

                VStack(alignment: .leading, spacing: 12) {
                    Text("思い出ビデオ")
                        .font(.system(size: 13, weight: .bold))
                    MusicPickerButton(music: $music, required: true)
                    Button {
                        Task { await compose() }
                    } label: {
                        if composing {
                            HStack { ProgressView().tint(.white); Text("書き出し中…") }
                        } else {
                            Label("\(readyCount)本をつなげて作る", systemImage: "sparkles.tv")
                        }
                    }
                    .buttonStyle(PrimaryButtonStyle())
                    .disabled(composing || readyCount == 0 || music == nil)
                    .opacity(readyCount == 0 || music == nil ? 0.5 : 1)
                }
                .cardStyle()
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 32)
        }
        .background(Theme.surface)
        .navigationBarTitleDisplayMode(.inline)
        .overlay {
            if store.loading {
                ProgressView("クリップを読み込み中…")
                    .padding(20)
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
            }
        }
        .task { await store.load(event) }
        .refreshable { await store.load(event) }
        .sheet(item: $playing) { clip in
            if let url = store.localURL(clip) {
                VideoPlayerSheet(
                    url: url, title: authorName(clip),
                    extraActions: clip.residentId == myId ? AnyView(
                        Button("自分のクリップを削除", role: .destructive) {
                            Task { await delete(clip) }
                        }
                        .font(.system(size: 13))
                    ) : nil
                )
            }
        }
        .sheet(item: $output) { video in
            VideoPlayerSheet(url: video.url, title: "思い出ビデオ")
        }
    }

    /// ダウンロードが済むまではサムネイルの代わりにくるくるを出す
    @ViewBuilder
    private func thumbnail(_ clip: EventClip) -> some View {
        if let url = store.localURL(clip) {
            ClipThumbnail(url: url)
        } else {
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(Color(.tertiarySystemFill))
                .overlay { ProgressView() }
        }
    }

    private func authorName(_ clip: EventClip) -> String {
        clip.residentId == myId ? "あなた" : clip.author.displayName
    }

    private func delete(_ clip: EventClip) async {
        do {
            try await store.delete(clip)
            playing = nil
            toast.show("削除しました")
        } catch {
            toast.show(error.localizedDescription)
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
