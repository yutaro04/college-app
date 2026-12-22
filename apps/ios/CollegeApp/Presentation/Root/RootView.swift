import SwiftUI
import UIKit

/// Web 版 `Calendar.tsx` + `BottomNav.tsx` に相当するルート。
/// タブは Calendar・ひま・交流（図鑑を含む）・ランドリー・日記。Bathroom は載せていない。
/// 「各種情報」は Settings 内のリンクにあり、Settings 自体は日記タブ右上の歯車から開くシート。
struct RootView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(ToastCenter.self) private var toast

    @State private var events = EventsStore()
    @State private var favorites = FavoritesStore()
    @State private var myCreated = MyCreatedEventsStore()
    @State private var directory = DirectoryStore()
    @State private var coffeeChat = CoffeeChatStore()
    @State private var recommendations = RecommendationsStore()
    @State private var likes = LikesStore()
    @State private var inviteWishes = InviteWishesStore()
    @State private var himaPlan = HimaPlanStore()
    @State private var penPal = PenPalStore()
    @State private var diary = DiaryStore()
    @State private var eventClips = EventClipsStore()
    @State private var laundry = LaundryStore()
    private let push = PushRegistrar.shared
    /// 起動引数 `-InitialTab directory` などで最初に開くタブを指定できる（スクリーンショット確認用）
    @State private var selection: Tab = UserDefaults.standard.string(forKey: "InitialTab")
        .flatMap { $0 == "directory" ? .connect : Tab(rawValue: $0) } ?? .calendar
    /// 交流タブで選んでいるセグメント（通知を開いたときに切り替えるためここで持つ。`-InitialSegment` も効く）
    @State private var connectMode: ConnectScreen.Mode = .initial(.directory)

    init() {
        Self.styleTabBar()
    }

    enum Tab: String, Hashable {
        case calendar, hima, connect, laundry, diary
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            TabView(selection: $selection) {
                CalendarScreen(events: events, favorites: favorites, myCreated: myCreated)
                    .tabItem { Label("Calendar", systemImage: "calendar") }
                    .tag(Tab.calendar)

                HimaScreen()
                    .tabItem { Label("ひま", systemImage: "bubble.left.and.bubble.right") }
                    .tag(Tab.hima)

                ConnectScreen(mode: $connectMode)
                    .tabItem { Label("交流", systemImage: "person.2") }
                    .badge(coffeeChat.pendingReceivedCount + penPal.unreadCount)
                    .tag(Tab.connect)

                LaundryScreen()
                    .tabItem { Label("ランドリー", systemImage: "washer") }
                    .tag(Tab.laundry)

                DiaryScreen()
                    .tabItem { Label("日記", systemImage: "film.stack") }
                    .tag(Tab.diary)
            }
            .environment(directory)
            .environment(coffeeChat)
            .environment(recommendations)
            .environment(likes)
            .environment(inviteWishes)
            .environment(himaPlan)
            .environment(penPal)
            .environment(diary)
            .environment(eventClips)
            .environment(laundry)
            .environment(events)
            // DESIGN.md: タブバーのアイコンは文字（主）の色。選ぶと塗りつぶし（iOS 既定）。バッジはクリムゾン
            .tint(DS.text)

            ToastView(center: toast)
                .padding(.bottom, 56)
        }
        .task(id: auth.session?.user.id) {
            await push.start()
            await FavoriteReminders.reschedule(events: events.events, favoriteIds: favorites.ids)
            await myCreated.refresh()
            // バッジ表示のため、コヒチャタブを開く前に申請一覧を取っておく
            if auth.isSignedIn {
                await coffeeChat.load()
                await penPal.load()
            }
        }
        // お気に入り・予定が変わったら、お気に入りの通知を予約し直す
        .task(id: ReminderInput(ids: favorites.ids, events: events.events)) {
            await FavoriteReminders.reschedule(events: events.events, favoriteIds: favorites.ids)
        }
        // 通知（プッシュ通知・ランドリーの終了通知）を開いたら、その機能のタブへ
        .onChange(of: push.pendingScreen) { _, screen in
            guard let screen else { return }
            switch screen {
            case "coffeeChat": selection = .connect; connectMode = .coffeeChat
            case "penPal": selection = .connect; connectMode = .penPal
            case "likes": selection = .connect; connectMode = .likes
            case "himaGathering": selection = .hima
            case "laundry": selection = .laundry
            default: break
            }
            push.pendingScreen = nil
        }
        .onChange(of: auth.authError) { _, newValue in
            if let newValue { toast.show(newValue) }
        }
    }
}

extension RootView {
    /// タブバーのバッジをアクセント色にする（tint は文字色にしたので、バッジだけ UIKit で指定する）
    static func styleTabBar() {
        let appearance = UITabBarAppearance()
        appearance.configureWithDefaultBackground()
        for layout in [appearance.stackedLayoutAppearance, appearance.inlineLayoutAppearance, appearance.compactInlineLayoutAppearance] {
            layout.normal.badgeBackgroundColor = UIColor(DS.accent)
            layout.normal.iconColor = UIColor(DS.textSecondary)
            layout.normal.titleTextAttributes = [.foregroundColor: UIColor(DS.textSecondary)]
        }
        UITabBar.appearance().standardAppearance = appearance
        UITabBar.appearance().scrollEdgeAppearance = appearance
    }
}

/// お気に入りの通知を予約し直すきっかけ
private struct ReminderInput: Equatable {
    let ids: Set<String>
    let events: [CalendarEvent]
}
