package college.hlab.collegeapp.presentation.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.EventsStore
import college.hlab.collegeapp.application.FavoritesStore
import college.hlab.collegeapp.application.MyCreatedEventsStore
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.shared.AppConstants
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date

/** Web 版 `Calendar.tsx` のカレンダー画面部分 + `TabBar.tsx` + `Timeline.tsx` */
enum class EventTab(val label: String, val emptyMessage: String) {
    all("ALL EVENTS", "予定はありません"),
    myCreated("MY EVENT", "作成した予定はありません"),
    myEvents("FAVORITE", "お気に入りの予定はありません"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(events: EventsStore, favorites: FavoritesStore, myCreated: MyCreatedEventsStore) {
    val auth = AuthStore.shared
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf(EventTab.all) }
    var refreshing by remember { mutableStateOf(false) }
    var pulling by remember { mutableStateOf(false) }
    var showAddEvent by remember { mutableStateOf(false) }

    // 開くたびに呼ぶが、前回の確認から 15 分以内ならサーバーには問い合わせない
    LaunchedEffect(Unit) { events.load() }

    fun reload() {
        scope.launch {
            refreshing = true
            events.refresh()
            refreshing = false
            toast.show("同期完了")
        }
    }

    fun toggleFavorite(id: String) {
        val added = favorites.toggle(id)
        toast.show(if (added) "お気に入り追加" else "お気に入り解除")
    }

    Box(Modifier.fillMaxSize().background(Theme.surface)) {
        val error = events.error
        when {
            events.loading -> LoadingView()
            error != null && events.events.isEmpty() -> ErrorRetryView(error) { reload() }
            else -> {
                val groups = groupedEvents(events.events, tab, favorites, myCreated)
                val todayKey = DateUtil.dateKey(Date())
                PullToRefreshBox(
                    isRefreshing = pulling,
                    onRefresh = {
                        scope.launch {
                            pulling = true
                            events.refresh()
                            pulling = false
                        }
                    },
                ) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        item(key = "header") {
                            FeaturedHeader(events.events, favorites, refreshing, onRefresh = { reload() })
                        }
                        item(key = "tabs") {
                            TabBar(tab, onSelect = { tab = it }, modifier = Modifier.padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 16.dp))
                        }
                        if (groups.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    tab.emptyMessage, fontSize = 14.sp, color = Theme.textTertiary, textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                                )
                            }
                        } else {
                            groups.forEach { (dateKey, dayEvents) ->
                                stickyHeader(key = "h-$dateKey") {
                                    DateSectionHeader(dateKey, todayKey, Modifier.padding(horizontal = 16.dp))
                                }
                                items(dayEvents, key = { it.rowKey }) { event ->
                                    EventRow(
                                        event = event,
                                        isFavorite = favorites.isFavorite(event.id),
                                        onToggleFavorite = { toggleFavorite(event.id) },
                                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                                    )
                                }
                            }
                        }
                        // 一番下までスクロールして見えたときに次の 30 日を読む
                        if (events.hasMore) {
                            item(key = "more") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp), color = Theme.primary, strokeWidth = 2.dp)
                                }
                                // 読み終わると loadedTo が変わるので、まだ見えていればもう一度読む
                                LaunchedEffect(events.loadedTo) { events.loadMore() }
                            }
                        }
                        item(key = "bottom") { Box(Modifier.height(96.dp)) }
                    }
                }

                FloatingActionButton(
                    onClick = {
                        if (!auth.isSignedIn) {
                            toast.show("ログインが必要です")
                            scope.launch { auth.signInWithGoogle() }
                        } else {
                            showAddEvent = true
                        }
                    },
                    shape = CircleShape,
                    containerColor = Theme.primary,
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .shadow(6.dp, CircleShape, ambientColor = Theme.primary.copy(alpha = 0.4f), spotColor = Theme.primary.copy(alpha = 0.4f)),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "イベントを追加", modifier = Modifier.size(28.dp))
                }
            }
        }
    }

    if (showAddEvent) {
        AddEventSheet(
            onDismiss = { showAddEvent = false },
            onCreated = { created ->
                events.addLocalEvent(created)
                myCreated.add(created.id)
                favorites.add(created.id)
                toast.show("イベントを追加しました")
            },
        )
    }
}

@Composable
private fun TabBar(selection: EventTab, onSelect: (EventTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
            .padding(4.dp),
    ) {
        EventTab.entries.forEach { item ->
            val selected = item == selection
            Text(
                item.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
                color = if (selected) Theme.primary else Theme.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) Modifier.shadow(1.dp, RoundedCornerShape(8.dp)).background(Theme.card, RoundedCornerShape(8.dp))
                        else Modifier,
                    )
                    .clickable { onSelect(item) }
                    .padding(vertical = 10.dp),
            )
        }
    }
}

// MARK: - ロジック（Web 版 Timeline.tsx と同じ）

/** 終了時刻が現在より後のイベントのみ（終日イベントは当日中なら表示）→ タブで絞り込み → 日付ごとにグループ化 */
private fun groupedEvents(
    all: List<CalendarEvent>,
    tab: EventTab,
    favorites: FavoritesStore,
    myCreated: MyCreatedEventsStore,
): List<Pair<String, List<CalendarEvent>>> {
    val now = Date()
    val today = DateUtil.dateKey(now)
    val upcoming = all.filter { event ->
        if (event.isAllDay) event.dateKey >= today else event.endDate?.after(now) ?: false
    }
    val filtered = when (tab) {
        EventTab.all -> upcoming
        EventTab.myCreated -> upcoming.filter { myCreated.isMine(it.id) }
        EventTab.myEvents -> upcoming.filter { favorites.isFavorite(it.id) }
    }
    return filtered.groupBy { it.dateKey }
        .toSortedMap()
        .map { (key, list) -> key to list.sortedBy { it.startISO } }
}

/** Web 版の sticky な日付ヘッダー */
@Composable
fun DateSectionHeader(dateKey: String, todayKey: String, modifier: Modifier = Modifier) {
    val parts = dateKey.split("-").mapNotNull { it.toIntOrNull() }
    val month = if (parts.size == 3) parts[1] else 0
    val day = if (parts.size == 3) parts[2] else 0
    val weekdayIndex = DateUtil.dateFromKey(dateKey)?.let { DateUtil.calendar(it).get(Calendar.DAY_OF_WEEK) - 1 } ?: 0
    // 日曜=赤・土曜=青
    val weekdayColor = when (weekdayIndex) {
        0 -> Theme.primary
        6 -> Color(0xFF007AFF)
        else -> Theme.textTertiary
    }
    val relative = when {
        dateKey == todayKey -> "今日"
        DateUtil.dateFromKey(todayKey)?.let { DateUtil.dateKey(DateUtil.addDays(it, 1)) } == dateKey -> "明日"
        else -> null
    }

    Row(
        modifier.fillMaxWidth().background(Theme.surface).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$month/$day", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Theme.textPrimary)
        Text("（${AppConstants.dayNames[weekdayIndex]}）", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = weekdayColor)
        if (relative != null) {
            Text(
                relative, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Theme.primary,
                modifier = Modifier.background(Theme.primaryLight, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        HorizontalDivider(Modifier.weight(1f), color = Theme.separator)
    }
}
