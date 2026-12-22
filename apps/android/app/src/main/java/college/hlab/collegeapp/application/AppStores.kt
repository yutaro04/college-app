package college.hlab.collegeapp.application

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * ログイン中に使う状態の入れ物（iOS の RootView が @State で持ち、.environment で配っていたもの）。
 * ログインし直すと作り直す。画面からは `LocalStores.current.directory` のように読む
 */
class AppStores {
    val events = EventsStore()
    val favorites = FavoritesStore()
    val myCreated = MyCreatedEventsStore()
    val directory = DirectoryStore()
    val coffeeChat = CoffeeChatStore()
    val recommendations = RecommendationsStore()
    val likes = LikesStore()
    val inviteWishes = InviteWishesStore()
    val himaPlan = HimaPlanStore()
    val penPal = PenPalStore()
    val diary = DiaryStore()
    val eventClips = EventClipsStore()
    val laundry = LaundryStore()
}

val LocalStores = staticCompositionLocalOf<AppStores> { error("AppStores が渡されていません") }
