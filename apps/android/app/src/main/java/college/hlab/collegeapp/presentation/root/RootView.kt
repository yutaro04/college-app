package college.hlab.collegeapp.presentation.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.People
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.theme.CollegeTheme
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.SocialTheme
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import college.hlab.collegeapp.application.AppStores
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.infrastructure.config.LaunchArgs
import college.hlab.collegeapp.infrastructure.notifications.FavoriteReminders
import college.hlab.collegeapp.infrastructure.notifications.LaundryReminders
import college.hlab.collegeapp.infrastructure.notifications.PushRegistrar
import college.hlab.collegeapp.presentation.calendar.CalendarScreen
import college.hlab.collegeapp.presentation.connect.ConnectMode
import college.hlab.collegeapp.presentation.connect.ConnectNavigation
import college.hlab.collegeapp.presentation.connect.ConnectScreen
import college.hlab.collegeapp.presentation.diary.DiaryScreen
import college.hlab.collegeapp.presentation.hima.HimaScreen
import college.hlab.collegeapp.presentation.laundry.LaundryScreen
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.NavStack
import college.hlab.collegeapp.presentation.shared.Navigator
import college.hlab.collegeapp.presentation.shared.ToastView
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Web 版 `Calendar.tsx` + `BottomNav.tsx` に相当するルート（iOS の RootView）。
 * タブは Calendar・ひま・交流（図鑑を含む）・ランドリー・日記。
 * 「各種情報」と Settings は日記タブ右上の歯車から開く。
 */
enum class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    calendar("Calendar", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    hima("ひま", Icons.Outlined.Forum, Icons.Filled.Forum),
    /** 図鑑もここに含む（セグメントの「図鑑」） */
    connect("交流", Icons.Outlined.People, Icons.Filled.People),
    laundry("ランドリー", Icons.Outlined.LocalLaundryService, Icons.Filled.LocalLaundryService),
    diary("日記", Icons.Outlined.Movie, Icons.Filled.Movie),
}

@Composable
fun RootView() {
    val auth = AuthStore.shared
    val toast = LocalToast.current
    val push = PushRegistrar.shared
    val stores = remember(auth.user?.id) { AppStores() }
    // 起動時の extra `-e InitialTab laundry` などで最初に開くタブを指定できる（スクリーンショット確認用）。
    // 図鑑は交流タブに入ったので、旧名の directory は交流タブを開く
    var selection by remember {
        mutableStateOf(
            LaunchArgs.string("InitialTab")?.let { key ->
                if (key == "directory") Tab.connect else Tab.entries.firstOrNull { it.name == key }
            } ?: Tab.calendar,
        )
    }
    // タブごとの画面の積み重ね。タブを切り替えても戻ってきたら同じ画面のまま
    val navigators = remember(auth.user?.id) { Tab.entries.associateWith { Navigator() } }
    val holder = rememberSaveableStateHolder()

    LaunchedEffect(auth.session?.user?.id) {
        push.start()
        FavoriteReminders.reschedule(stores.events.events, stores.favorites.ids)
        stores.myCreated.refresh()
        // バッジ表示のため、コヒチャタブを開く前に申請一覧を取っておく
        if (auth.isSignedIn) {
            stores.coffeeChat.load()
            stores.penPal.load()
        }
    }
    // お気に入り・予定が変わったら、お気に入りの通知を予約し直す
    LaunchedEffect(stores) {
        snapshotFlow { stores.favorites.ids to stores.events.events }
            .distinctUntilChanged()
            .collect { (ids, events) -> FavoriteReminders.reschedule(events, ids) }
    }
    // プッシュ通知を開いたら、その機能のタブへ
    LaunchedEffect(push.pendingScreen) {
        when (push.pendingScreen) {
            null -> return@LaunchedEffect
            "coffeeChat", "penPal", "likes" -> {
                ConnectNavigation.pending = ConnectMode.valueOf(push.pendingScreen!!)
                selection = Tab.connect
            }
            "himaGathering" -> selection = Tab.hima
            LaundryReminders.SCREEN -> selection = Tab.laundry
        }
        push.pendingScreen = null
    }
    LaunchedEffect(auth.authError) {
        auth.authError?.let { toast.show(it) }
    }

    // カレンダー以外は SNS 型の配色（DESIGN.md）。カレンダーだけは今までの配色のまま
    CompositionLocalProvider(LocalStores provides stores) {
        SocialTheme {
            Scaffold(
                containerColor = DS.background,
                bottomBar = { TabBar(selection, stores) { tab ->
                    // 選択中のタブをもう一度押したら、そのタブの最初の画面に戻る
                    if (selection == tab) navigators.getValue(tab).popToRoot() else selection = tab
                } },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    holder.SaveableStateProvider(selection.name) {
                        // カレンダーは押した先の画面も含めて今までの配色
                        val stack = @Composable {
                            NavStack(navigators.getValue(selection)) {
                                when (selection) {
                                    Tab.calendar -> CalendarScreen(stores.events, stores.favorites, stores.myCreated)
                                    Tab.hima -> HimaScreen()
                                    Tab.connect -> ConnectScreen()
                                    Tab.laundry -> LaundryScreen()
                                    Tab.diary -> DiaryScreen()
                                }
                            }
                        }
                        if (selection == Tab.calendar) CollegeTheme(stack) else stack()
                    }
                    ToastView(toast, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
                }
            }
        }
    }
}

/** 下のタブ。丸い選択の地は出さず、選んだタブだけ塗りのアイコンにする。色は文字色、バッジだけクリムゾン */
@Composable
private fun TabBar(selection: Tab, stores: AppStores, onSelect: (Tab) -> Unit) {
    Column {
        Hairline()
        NavigationBar(containerColor = DS.background, tonalElevation = 0.dp) {
            Tab.entries.forEach { tab ->
                val selected = selection == tab
                val badge = if (tab == Tab.connect) stores.coffeeChat.pendingReceivedCount + stores.penPal.unreadCount else 0
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    icon = {
                        BadgedBox(badge = {
                            if (badge > 0) Badge(containerColor = DS.accent, contentColor = Color.White) { Text("$badge") }
                        }) {
                            Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null)
                        }
                    },
                    label = { Text(tab.label, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = DS.text,
                        selectedTextColor = DS.text,
                        unselectedIconColor = DS.text,
                        unselectedTextColor = DS.textSecondary,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}
