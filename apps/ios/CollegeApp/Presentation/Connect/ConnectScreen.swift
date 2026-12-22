import SwiftUI

/// 交流タブ。図鑑 / コヒチャ / 気になる / 文通 / おすすめ店 / 誘って。
/// 6 つあるので、文字のタブ＋下線を横にスクロールさせて切り替える（DESIGN.md）。
/// 選んでいるタブは `RootView` が持つ（通知を開いたときにそのタブを選ぶため）
struct ConnectScreen: View {
    @Environment(AuthStore.self) private var auth
    @Environment(CoffeeChatStore.self) private var coffeeChat
    @Environment(PenPalStore.self) private var penPal

    @Binding var mode: Mode
    @State private var showMyProfile = false

    enum Mode: String, SegmentOption {
        case directory, coffeeChat, likes, penPal, recommendations, wishes

        var label: String {
            switch self {
            case .directory: return "図鑑"
            case .coffeeChat: return "コヒチャ"
            case .likes: return "気になる"
            case .penPal: return "文通"
            case .recommendations: return "おすすめ店"
            case .wishes: return "誘って"
            }
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                AppTopBar("交流") {
                    if auth.isSignedIn {
                        NavigationLink { MyDirectoryProfileView() } label: {
                            Avatar(name: auth.profile?.display_name ?? "", url: auth.profile?.avatar_url, size: 28)
                        }
                        .buttonStyle(PressableStyle())
                        .accessibilityLabel("自分のプロフィール")
                    }
                }
                if auth.isSignedIn {
                    UnderlineTabs(selection: $mode, scrollable: true) { option in
                        switch option {
                        case .coffeeChat: return coffeeChat.pendingReceivedCount
                        case .penPal: return penPal.unreadCount
                        default: return 0
                        }
                    }
                }
                Group {
                    if !auth.isSignedIn {
                        LoginView()
                    } else {
                        switch mode {
                        case .directory: DirectoryPeopleView()
                        case .coffeeChat: CoffeeChatListView()
                        case .likes: LikesView()
                        case .penPal: PenPalListView()
                        case .recommendations: RecommendationsListView()
                        case .wishes: InviteWishesListView()
                        }
                    }
                }
                .frame(maxHeight: .infinity)
            }
            .background(DS.background)
            .toolbar(.hidden, for: .navigationBar)
        }
    }
}

/// 受け取った / 送った
private enum CoffeeChatBox: String, SegmentOption {
    case received, sent

    var label: String { self == .received ? "受け取った" : "送った" }
    var api: CollegeAPI.Box { self == .received ? .received : .sent }
}

/// コーヒーチャット申請の受信箱 / 送信箱
struct CoffeeChatListView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(CoffeeChatStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var box: CoffeeChatBox = .received

    var body: some View {
        Group {
            if store.loading {
                LoadingView()
            } else if let error = store.error, store.received.isEmpty, store.sent.isEmpty {
                ErrorRetryView(message: error) { Task { await store.load() } }
            } else {
                content
            }
        }
        .task { await store.load() }
    }

    private var requests: [CoffeeChatRequest] { box == .received ? store.received : store.sent }

    private var content: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                // 受け取った / 送ったは、小さなチップで切り替える（上のタブと二重にしないため）
                HStack(spacing: 8) {
                    ForEach(CoffeeChatBox.allCases) { option in
                        Button { box = option } label: {
                            TagChip(
                                title: option == .received && store.pendingReceivedCount > 0
                                    ? "\(option.label) \(store.pendingReceivedCount)" : option.label,
                                selected: box == option
                            )
                        }
                        .buttonStyle(PressableStyle())
                    }
                }
                .padding(.horizontal, DS.screenPadding)
                .padding(.vertical, 12)

                if requests.isEmpty {
                    EmptyState("cup.and.saucer", box == .received ? "まだ申請は届いていません" : "図鑑から気になる人を誘ってみましょう")
                } else {
                    ForEach(requests) { request in
                        RequestCard(request: request, myId: auth.user?.id ?? "") { action in
                            await respond(request, action)
                        }
                    }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load() }
    }

    private func respond(_ request: CoffeeChatRequest, _ action: CoffeeChatRequest.Action) async {
        do {
            try await store.respond(request, action: action)
            switch action {
            case .accept: toast.show("承諾しました。日程を相談しましょう")
            case .decline: toast.show("今回は見送りました")
            case .cancel: toast.show("申請を取り消しました")
            }
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

private struct RequestCard: View {
    let request: CoffeeChatRequest
    let myId: String
    let onAction: (CoffeeChatRequest.Action) async -> Void

    @State private var working = false

    private var counterpart: ResidentRef { request.counterpart(myId: myId) }
    private var isReceived: Bool { request.recipientId == myId }

    var body: some View {
        PostRow(name: counterpart.displayName, avatarUrl: counterpart.avatarUrl,
                meta: DateUtil.relativePast(request.createdAt), live: isReceived && request.status == .pending) {
            VStack(alignment: .leading, spacing: 8) {
                Text(isReceived ? "コヒチャの申請が届きました" : "コヒチャを申し込みました")
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textSecondary)
                if let message = request.message, !message.isEmpty {
                    Text(message)
                        .font(DSFont.body)
                        .foregroundStyle(DS.text)
                        .fixedSize(horizontal: false, vertical: true)
                }

                Group {
                    if request.status == .pending {
                        if isReceived {
                            HStack(spacing: 8) {
                                PrimaryButton("承諾する", size: .regular) { run(.accept) }
                                SecondaryButton("見送る", size: .regular) { run(.decline) }
                            }
                        } else {
                            SecondaryButton("申請を取り消す", size: .small, fullWidth: false) { run(.cancel) }
                        }
                    } else if request.status == .accepted {
                        Label("マッチしました。日程や場所は直接やり取りして決めてください", systemImage: "checkmark.circle")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.text)
                    } else {
                        Text(request.status.label)
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                    }
                }
                .padding(.top, 4)
                .disabled(working)
            }
        }
        .overlay(alignment: .topLeading) {
            NavigationLink { ResidentDetailView(residentId: counterpart.id) } label: {
                Color.clear.frame(width: 56, height: 56)
            }
            .buttonStyle(.plain)
        }
    }

    private func run(_ action: CoffeeChatRequest.Action) {
        Task {
            working = true
            await onAction(action)
            working = false
        }
    }
}
