import SwiftUI

// MARK: - ひま募集

/// 「この時間空いてるから誰か〇〇しよう」の一覧
struct GatheringListView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(HimaPlanStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var creating = false

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                Button { creating = true } label: {
                    HStack(spacing: 12) {
                        Avatar(name: auth.profile?.display_name ?? "あ", url: auth.profile?.avatar_url, size: 40)
                        Text("空いてる時間で人を集める")
                            .font(DSFont.body)
                            .foregroundStyle(DS.textMuted)
                        Spacer()
                        Image(systemName: "plus.circle")
                            .font(.system(size: 22))
                            .foregroundStyle(DS.text)
                    }
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.vertical, 12)
                    .contentShape(Rectangle())
                }
                .buttonStyle(PressableStyle())
                Hairline()

                if store.gatherings.isEmpty, !store.loading {
                    EmptyState("person.3", "いまは募集がありません")
                }

                ForEach(store.gatherings) { gathering in
                    GatheringCard(gathering: gathering, myId: auth.user?.id ?? "") { action in
                        await perform(action, on: gathering)
                    }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load(myId: auth.user?.id) }
        .task { await store.load(myId: auth.user?.id) }
        .sheet(isPresented: $creating) { CreateGatheringSheet() }
    }

    private func perform(_ action: GatheringCard.Action, on gathering: HimaGathering) async {
        do {
            switch action {
            case .join:
                try await store.setJoined(gathering, joined: true)
                toast.show("参加します")
            case .leave:
                try await store.setJoined(gathering, joined: false)
                toast.show("参加を取り消しました")
            case .cancel:
                try await store.cancel(gathering)
                toast.show("募集を取り消しました")
            }
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

private struct GatheringCard: View {
    enum Action { case join, leave, cancel }

    let gathering: HimaGathering
    let myId: String
    let onAction: (Action) async -> Void

    @State private var working = false

    private var isHost: Bool { gathering.host.id == myId }
    private var joined: Bool { gathering.participants.contains { $0.id == myId } }

    var body: some View {
        PostRow(name: isHost ? "あなた" : gathering.host.displayName, avatarUrl: gathering.host.avatarUrl,
                meta: TimeRangeFormat.full(gathering.startsAt, gathering.endsAt)) {
            VStack(alignment: .leading, spacing: 8) {
                Text(gathering.title)
                    .font(DSFont.body)
                    .foregroundStyle(DS.text)
                    .fixedSize(horizontal: false, vertical: true)
                if let location = gathering.location {
                    Label(location, systemImage: "mappin")
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                }
                if let note = gathering.note {
                    Text(note)
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                }

                HStack(spacing: 8) {
                    if !gathering.participants.isEmpty {
                        AvatarStack(people: gathering.participants.map { ($0.displayName, $0.avatarUrl) })
                    }
                    Text(gathering.capacity.map { "\(gathering.participants.count)/\($0)人" } ?? "\(gathering.participants.count)人")
                        .font(DSFont.meta)
                        .foregroundStyle(gathering.isFull ? DS.accent : DS.textMuted)
                    Spacer()
                    action
                }
                .padding(.top, 4)
            }
        }
        .overlay(alignment: .topLeading) {
            // 主催者の顔を押すと個人ページへ
            NavigationLink { ResidentDetailView(residentId: gathering.host.id) } label: {
                Color.clear.frame(width: 56, height: 56)
            }
            .buttonStyle(.plain)
        }
        .disabled(working)
    }

    @ViewBuilder
    private var action: some View {
        if isHost {
            SecondaryButton("取り消す", size: .small, fullWidth: false) { run(.cancel) }
        } else if joined {
            SecondaryButton("参加をやめる", size: .small, fullWidth: false) { run(.leave) }
        } else if gathering.isFull {
            Text("満員")
                .font(DSFont.caption)
                .foregroundStyle(DS.textMuted)
        } else {
            PrimaryButton("参加する", size: .small, fullWidth: false) { run(.join) }
        }
    }

    private func run(_ action: Action) {
        Task {
            working = true
            await onAction(action)
            working = false
        }
    }
}

/// 募集の作成。時間を決めると「その時間空いている人」が見える
private struct CreateGatheringSheet: View {
    @Environment(HimaPlanStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var location = ""
    @State private var note = ""
    @State private var start = CreateGatheringSheet.defaultStart
    @State private var end = CreateGatheringSheet.defaultStart.addingTimeInterval(2 * 3600)
    @State private var limited = false
    @State private var capacity = 4
    @State private var freePeople: [FreeSlot] = []
    @State private var submitting = false

    private static var defaultStart: Date {
        let next = Date().addingTimeInterval(3600)
        return Calendar.current.date(bySetting: .minute, value: 0, of: next) ?? next
    }

    private var canSubmit: Bool {
        !submitting && !title.trimmingCharacters(in: .whitespaces).isEmpty && end > start
    }

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("ひま募集", closeTitle: "キャンセル")
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    FieldBlock(label: "何する") {
                        DSTextField(placeholder: "例: 銭湯行く人 / ラウンジでボドゲ", text: $title)
                    }
                    FieldBlock(label: "場所（任意）") {
                        DSTextField(placeholder: "例: 2階ラウンジ", text: $location)
                    }
                    FieldBlock(label: "ひとこと（任意）") {
                        DSTextField(placeholder: "ひとこと", text: $note, axis: .vertical)
                    }
                    FieldBlock(label: "いつ") {
                        VStack(spacing: 8) {
                            DatePicker("開始", selection: $start, in: Date()...)
                            DatePicker("終了", selection: $end, in: start...)
                            Toggle("定員を決める", isOn: $limited)
                            if limited {
                                Stepper("定員 \(capacity)人", value: $capacity, in: 1...30)
                            }
                        }
                        .font(DSFont.body)
                        .tint(DS.accent)
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("この時間空いている人 \(freePeople.count)人")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.textSecondary)
                        if freePeople.isEmpty {
                            Text("この時間をまるごと空けている人はいません")
                                .font(DSFont.caption)
                                .foregroundStyle(DS.textMuted)
                        } else {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(alignment: .top, spacing: 12) {
                                    ForEach(freePeople) { slot in
                                        if let resident = slot.resident {
                                            StoryAvatar(name: resident.displayName, url: resident.avatarUrl, ringed: false)
                                        }
                                    }
                                }
                            }
                        }
                        Text("空き時間を登録している人だけが出ます。募集はみんなに公開されます")
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                    }

                    PrimaryButton(submitting ? "募集中" : "募集する", loading: submitting) {
                        Task { await submit() }
                    }
                    .disabled(!canSubmit)
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .presentationDragIndicator(.visible)
        .task(id: "\(start.timeIntervalSince1970)-\(end.timeIntervalSince1970)") {
            freePeople = await store.freeResidents(from: start, to: end)
        }
        .onChange(of: start) { _, new in
            if end <= new { end = new.addingTimeInterval(2 * 3600) }
        }
    }

    private func submit() async {
        submitting = true
        defer { submitting = false }
        do {
            try await store.create(.init(
                title: title.trimmingCharacters(in: .whitespaces),
                location: location.isEmpty ? nil : location,
                startsAt: ISODate.string(from: start), endsAt: ISODate.string(from: end),
                capacity: limited ? capacity : nil,
                note: note.isEmpty ? nil : note
            ))
            toast.show("募集しました")
            dismiss()
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

// MARK: - 空き時間

/// 自分の空き時間の登録 + みんなの空き時間
struct FreeSlotsView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(HimaPlanStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var adding = false

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                SectionHeader("あなたの空き時間") {
                    Button { adding = true } label: {
                        Label("追加", systemImage: "plus")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(DS.text)
                    }
                    .buttonStyle(PressableStyle())
                }
                .padding(.top, 16)
                .padding(.bottom, 8)

                if store.mySlots.isEmpty {
                    Text("登録すると、図鑑の個人ページやひま募集で「この時間空いている人」として出ます")
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                        .padding(.horizontal, DS.screenPadding)
                        .padding(.bottom, 12)
                }
                ForEach(store.mySlots) { slot in
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(TimeRangeFormat.full(slot.startsAt, slot.endsAt))
                                .font(DSFont.name)
                                .foregroundStyle(DS.text)
                            if let note = slot.note {
                                Text(note).font(DSFont.caption).foregroundStyle(DS.textSecondary)
                            }
                        }
                        Spacer()
                        Button {
                            Task {
                                do { try await store.deleteSlot(slot) } catch { toast.show("削除できませんでした") }
                            }
                        } label: {
                            Image(systemName: "trash")
                                .font(.system(size: 17))
                                .foregroundStyle(DS.textSecondary)
                                .frame(width: 32, height: 32)
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("削除")
                    }
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.vertical, 12)
                    .overlay(alignment: .bottom) { Hairline().padding(.leading, DS.screenPadding) }
                }

                SectionHeader("みんなの空き時間") {
                    Text("7日間").font(DSFont.meta).foregroundStyle(DS.textMuted)
                }
                .padding(.top, 24)
                .padding(.bottom, 4)

                if groupedByDay.isEmpty {
                    EmptyState("clock", "まだ誰も登録していません")
                }

                ForEach(groupedByDay, id: \.day) { group in
                    Text(TimeRangeFormat.dayLabel(group.day))
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                        .padding(.horizontal, DS.screenPadding)
                        .padding(.top, 12)
                        .padding(.bottom, 4)
                    ForEach(group.slots) { slot in
                        if let resident = slot.resident, let s = slot.start, let e = slot.end {
                            NavigationLink {
                                ResidentDetailView(residentId: resident.id)
                            } label: {
                                HStack(spacing: 12) {
                                    resident.avatar(size: 40)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(resident.displayName)
                                            .font(DSFont.name)
                                            .foregroundStyle(DS.text)
                                        if let note = slot.note {
                                            Text(note).font(DSFont.caption).foregroundStyle(DS.textSecondary).lineLimit(1)
                                        }
                                    }
                                    Spacer()
                                    Text(TimeRangeFormat.timeRange(s, e))
                                        .font(DSFont.meta)
                                        .foregroundStyle(DS.textSecondary)
                                }
                                .padding(.horizontal, DS.screenPadding)
                                .padding(.vertical, 8)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load(myId: auth.user?.id) }
        .task { await store.load(myId: auth.user?.id) }
        .sheet(isPresented: $adding) { AddFreeSlotSheet() }
    }

    private var groupedByDay: [(day: Date, slots: [FreeSlot])] {
        let groups = Dictionary(grouping: store.everyonesSlots) { slot in
            Calendar.current.startOfDay(for: slot.start ?? .distantPast)
        }
        return groups.keys.sorted().map { ($0, groups[$0]!) }
    }
}

private struct AddFreeSlotSheet: View {
    @Environment(HimaPlanStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var start: Date = {
        let next = Date().addingTimeInterval(3600)
        return Calendar.current.date(bySetting: .minute, value: 0, of: next) ?? next
    }()
    @State private var hours = 2.0
    @State private var note = ""

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("空き時間を追加", closeTitle: "キャンセル")
            VStack(alignment: .leading, spacing: 20) {
                VStack(spacing: 8) {
                    DatePicker("開始", selection: $start, in: Date()...)
                    Stepper("長さ \(hours.formatted())時間", value: $hours, in: 0.5...12, step: 0.5)
                }
                .font(DSFont.body)
                .tint(DS.accent)
                FieldBlock(label: "ひとこと（任意）") {
                    DSTextField(placeholder: "例: 部屋にいます", text: $note)
                }
                PrimaryButton("追加") {
                    Task {
                        do {
                            try await store.addSlot(start: start, end: start.addingTimeInterval(hours * 3600), note: note)
                            toast.show("空き時間を追加しました")
                            dismiss()
                        } catch {
                            toast.show(error.localizedDescription)
                        }
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(DS.screenPadding)
        }
        .background(DS.background)
        .presentationDetents([.medium])
        .presentationDragIndicator(.visible)
    }
}

/// 個人ページの「空き時間」。7 日分を 8:00〜24:00 の帯で表示する
struct FreeSlotWeekView: View {
    let slots: [FreeSlot]

    private let startHour = 8.0
    private let endHour = 24.0

    private var days: [Date] {
        let today = Calendar.current.startOfDay(for: Date())
        return (0..<7).compactMap { Calendar.current.date(byAdding: .day, value: $0, to: today) }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Spacer().frame(width: 70)
                ForEach([8, 12, 16, 20], id: \.self) { h in
                    Text("\(h)")
                        .font(DSFont.meta)
                        .foregroundStyle(DS.textMuted)
                    if h != 20 { Spacer() }
                }
                Spacer()
            }
            ForEach(days, id: \.self) { day in
                HStack(spacing: 8) {
                    Text(TimeRangeFormat.dayLabel(day).replacingOccurrences(of: " ", with: "\n"))
                        .font(DSFont.meta)
                        .foregroundStyle(DS.textSecondary)
                        .frame(width: 62, alignment: .leading)
                        .lineLimit(2)
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(DS.raised)
                            ForEach(segments(on: day), id: \.0) { _, from, to in
                                Capsule()
                                    .fill(DS.text)
                                    .frame(width: max(4, geo.size.width * (to - from)))
                                    .offset(x: geo.size.width * from)
                            }
                        }
                    }
                    .frame(height: 12)
                }
            }
            if slots.isEmpty {
                Text("空き時間は登録されていません")
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textMuted)
            } else {
                ForEach(slots.prefix(4)) { slot in
                    Text("・\(TimeRangeFormat.full(slot.startsAt, slot.endsAt))\(slot.note.map { " \($0)" } ?? "")")
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                }
            }
        }
    }

    /// その日の帯の中での位置（0〜1）
    private func segments(on day: Date) -> [(String, Double, Double)] {
        let dayStart = day.addingTimeInterval(startHour * 3600)
        let dayEnd = day.addingTimeInterval(endHour * 3600)
        let span = dayEnd.timeIntervalSince(dayStart)
        return slots.compactMap { slot in
            guard let s = slot.start, let e = slot.end, e > dayStart, s < dayEnd else { return nil }
            let from = max(s, dayStart).timeIntervalSince(dayStart) / span
            let to = min(e, dayEnd).timeIntervalSince(dayStart) / span
            return (slot.id, from, to)
        }
    }
}
