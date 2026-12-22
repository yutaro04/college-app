import SwiftUI

/// Web 版 `HimaView.tsx` + `AvailabilityView.tsx` の移植。
struct HimaScreen: View {
    @Environment(AuthStore.self) private var auth
    @Environment(ToastCenter.self) private var toast
    @Environment(DirectoryStore.self) private var directory

    @State private var store = AvailabilityStore()
    @State private var editing = false
    @State private var inviteTarget: AvailabilityEntry?
    @State private var mode: Mode = .initial(.now)

    enum Mode: String, SegmentOption {
        case now, gather, free

        var label: String {
            switch self {
            case .now: return "いまひま"
            case .gather: return "募集"
            case .free: return "空き時間"
            }
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                AppTopBar("ひま") {
                    if auth.isSignedIn && mode == .now {
                        TopBarIconButton(store.myEntry == nil ? "plus.app" : "square.and.pencil") { editing = true }
                    }
                }
                if auth.isSignedIn {
                    UnderlineTabs(selection: $mode)
                }
                Group {
                    if !auth.isSignedIn {
                        LoginView()
                    } else if mode == .gather {
                        GatheringListView()
                    } else if mode == .free {
                        FreeSlotsView()
                    } else if store.loading {
                        LoadingView()
                    } else if let error = store.error, store.entries.isEmpty {
                        ErrorRetryView(message: error) { Task { await store.fetchEntries() } }
                    } else {
                        content
                    }
                }
                .frame(maxHeight: .infinity)
            }
            .background(DS.background)
            .toolbar(.hidden, for: .navigationBar)
        }
        .task(id: auth.session?.user.id) {
            store.onInviteReceived = { name, message in
                toast.show(message.isEmpty ? "\(name)さんが誘っています" : "\(name)さん: \(message)")
            }
            await store.start()
            // ストーリー列の顔写真のため（図鑑を開く前でも）
            if auth.isSignedIn && directory.residents.isEmpty { await directory.load() }
        }
        .onDisappear { store.stop() }
        .sheet(isPresented: $editing) {
            AvailabilityEditSheet(current: store.myEntry) { message, expiresAt in
                do {
                    try await store.post(message: message, expiresAt: expiresAt)
                    toast.show("ステータスを登録しました")
                    // ここから誘いが届きうるので、このタイミングで通知許可を求める
                    await LocalNotifier.requestAuthorization()
                    return true
                } catch {
                    toast.show("登録に失敗しました")
                    return false
                }
            }
        }
        .sheet(item: $inviteTarget) { target in
            InviteSheet(target: target) { message in
                do {
                    try await store.invite(target, message: message)
                    toast.show("誘いを送りました")
                    return true
                } catch {
                    toast.show("送信に失敗しました")
                    return false
                }
            }
        }
    }

    private var content: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                storyRow
                Hairline()

                if let mine = store.myEntry {
                    myStatus(mine)
                }

                if !store.invites.isEmpty {
                    SectionHeader("あなたへの誘い") {
                        Text("\(store.invites.count)件").font(DSFont.meta).foregroundStyle(DS.textMuted)
                    }
                    .padding(.top, 24)
                    .padding(.bottom, 4)
                    ForEach(store.invites) { invite in
                        PostRow(name: invite.inviter_name, avatarUrl: avatarUrl(invite.inviter_id),
                                meta: DateUtil.relativePast(invite.created_at)) {
                            Text(invite.message.isEmpty ? "誘いが届きました" : invite.message)
                                .font(DSFont.body)
                                .foregroundStyle(DS.text)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }

                SectionHeader("ひまな人") {
                    if !others.isEmpty {
                        Text("\(others.count)人").font(DSFont.meta).foregroundStyle(DS.textMuted)
                    }
                }
                .padding(.top, 24)
                .padding(.bottom, 4)

                if others.isEmpty {
                    EmptyState("bubble.left.and.bubble.right", "いまひまな人はいません")
                } else {
                    ForEach(others) { entry in
                        otherRow(entry)
                    }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.fetchEntries() }
    }

    private var others: [AvailabilityEntry] {
        store.entries.filter { $0.user_id != auth.user?.id }
    }

    /// 図鑑に載っている顔写真（ひまの API は写真を返さないので、図鑑の一覧から引く）
    private func avatarUrl(_ residentId: String) -> String? {
        directory.residents.first { $0.id == residentId }?.avatarUrl
    }

    // MARK: - ストーリー列

    private var storyRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(alignment: .top, spacing: 12) {
                Button { editing = true } label: {
                    StoryAvatar(
                        name: store.myEntry == nil ? "ひまを出す" : "あなた",
                        url: auth.profile?.avatar_url,
                        ringed: store.myEntry != nil,
                        showsPlus: store.myEntry == nil
                    )
                }
                .buttonStyle(PressableStyle())

                ForEach(others) { entry in
                    Button { inviteTarget = entry } label: {
                        StoryAvatar(name: entry.display_name, url: avatarUrl(entry.user_id))
                    }
                    .buttonStyle(PressableStyle())
                }
            }
            .padding(.horizontal, DS.screenPadding)
            .padding(.vertical, 12)
        }
    }

    // MARK: - 行

    private func myStatus(_ mine: AvailabilityEntry) -> some View {
        PostRow(name: "あなた", avatarUrl: auth.profile?.avatar_url,
                meta: DateUtil.relativeFuture(mine.expires_at), live: true) {
            VStack(alignment: .leading, spacing: 12) {
                Text(mine.message.isEmpty ? "ひまです" : mine.message)
                    .font(DSFont.body)
                    .foregroundStyle(DS.text)
                    .fixedSize(horizontal: false, vertical: true)
                Text("\(DateUtil.shortDateTime(mine.expires_at)) まで")
                    .font(DSFont.meta)
                    .foregroundStyle(DS.textMuted)
                HStack(spacing: 8) {
                    SecondaryButton("編集", size: .small, fullWidth: false) { editing = true }
                    SecondaryButton("取り下げる", size: .small, fullWidth: false) {
                        Task {
                            do {
                                try await store.clear()
                                toast.show("ひまを取り下げました")
                            } catch {
                                toast.show("取り下げられませんでした")
                            }
                        }
                    }
                }
            }
        }
    }

    private func otherRow(_ entry: AvailabilityEntry) -> some View {
        PostRow(name: entry.display_name, avatarUrl: avatarUrl(entry.user_id),
                meta: DateUtil.relativeFuture(entry.expires_at), live: true) {
            VStack(alignment: .leading, spacing: 12) {
                if !entry.message.isEmpty {
                    Text(entry.message)
                        .font(DSFont.body)
                        .foregroundStyle(DS.text)
                        .fixedSize(horizontal: false, vertical: true)
                }
                PrimaryButton("誘う", systemImage: "paperplane", size: .small, fullWidth: false) {
                    inviteTarget = entry
                }
            }
        }
    }
}

// MARK: - 暇を表明 / 編集

struct AvailabilityEditSheet: View {
    let current: AvailabilityEntry?
    /// 成功したら true を返す（false のときはシートを閉じない）
    let onSubmit: (String, Date) async -> Bool

    @Environment(\.dismiss) private var dismiss
    @State private var message = ""
    @State private var expiresAt = Date().addingTimeInterval(2 * 3600)
    @State private var submitting = false

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader(current == nil ? "ひまを出す" : "ひまを編集", closeTitle: "キャンセル")
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    FieldBlock(label: "ひとこと", note: "\(message.count)/200") {
                        DSTextField(placeholder: "例: お茶しませんか", text: $message, axis: .vertical)
                            .lineLimit(3...6)
                            .onChange(of: message) { _, new in
                                if new.count > 200 { message = String(new.prefix(200)) }
                            }
                    }
                    FieldBlock(label: "いつまで") {
                        DatePicker("いつまで", selection: $expiresAt, in: Date()...)
                            .labelsHidden()
                            .tint(DS.accent)
                    }
                    PrimaryButton(submitting ? "登録中" : "ひまを出す", loading: submitting) {
                        Task {
                            submitting = true
                            let ok = await onSubmit(message, expiresAt)
                            submitting = false
                            if ok { dismiss() }
                        }
                    }
                    .disabled(submitting || expiresAt <= Date())
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .onAppear {
            message = current?.message ?? ""
            if let iso = current?.expires_at, let date = ISODate.parse(iso) {
                expiresAt = date
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

// MARK: - 誘う

struct InviteSheet: View {
    let target: AvailabilityEntry
    let onSubmit: (String) async -> Bool

    @Environment(\.dismiss) private var dismiss
    @State private var message = ""
    @State private var submitting = false

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("\(target.display_name)さんを誘う", closeTitle: "キャンセル")
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    if !target.message.isEmpty {
                        Text("「\(target.message)」")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.textSecondary)
                    }
                    FieldBlock(label: "ひとこと", note: "\(message.count)/200") {
                        DSTextField(placeholder: "例: カフェ行きませんか", text: $message, axis: .vertical)
                            .lineLimit(3...6)
                            .onChange(of: message) { _, new in
                                if new.count > 200 { message = String(new.prefix(200)) }
                            }
                    }
                    PrimaryButton(submitting ? "送信中" : "送る", systemImage: "paperplane", loading: submitting) {
                        Task {
                            submitting = true
                            let ok = await onSubmit(message)
                            submitting = false
                            if ok { dismiss() }
                        }
                    }
                    .disabled(submitting || message.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

// MARK: - ボタンスタイル（DESIGN.md の主ボタン・二次ボタン。日記の画面でも使う）

struct PrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .frame(minHeight: 44)
            .background(DS.accent, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

struct SecondaryButtonStyle: ButtonStyle {
    var tint: Color = DS.text

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 13, weight: .semibold))
            .foregroundStyle(tint)
            .frame(maxWidth: .infinity)
            .frame(minHeight: 36)
            .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}
