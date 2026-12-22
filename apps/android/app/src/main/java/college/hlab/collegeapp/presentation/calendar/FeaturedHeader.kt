package college.hlab.collegeapp.presentation.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import college.hlab.collegeapp.application.FavoritesStore
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.presentation.shared.DisclosureChevron
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.shared.AppConstants
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Date
import kotlin.math.absoluteValue

/**
 * Web 版 `Header.tsx` の移植。
 * 自前のドラッグカルーセルは HorizontalPager に置き換え、左右のピーク表示と縮小は contentPadding と graphicsLayer で再現している
 */
@Composable
fun FeaturedHeader(
    events: List<CalendarEvent>,
    favorites: FavoritesStore,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    // 【全員】【新入生】付き or お気に入りのイベントだけを ID 重複なしで拾う
    val headerEvents = events
        .filter { DateUtil.isMandatoryEvent(it.title) || favorites.isFavorite(it.id) }
        .distinctBy { it.id }

    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = Date()
        }
    }

    val pager = rememberPagerState { headerEvents.size }
    val current = headerEvents.getOrNull(pager.currentPage) ?: headerEvents.firstOrNull()
    var detailOpenID by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
            .background(Theme.primary),
    ) {
        current?.let { alertText(it, favorites, now) }?.let {
            Text(
                it, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.15f)).padding(vertical = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }

        if (headerEvents.isEmpty()) {
            Text(
                "注目イベントはありません", fontSize = 14.sp, color = Color.White.copy(alpha = 0.5f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            )
        } else {
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = 28.dp),
                pageSpacing = 8.dp,
                modifier = Modifier.fillMaxWidth().height(140.dp).padding(top = 8.dp),
            ) { page ->
                val event = headerEvents[page]
                val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Box(
                    Modifier.graphicsLayer {
                        val scale = lerp(1f, 0.88f, offset)
                        scaleX = scale
                        scaleY = scale
                        alpha = lerp(1f, 0.5f, offset)
                    },
                ) { HeaderCard(event, isActive = page == pager.currentPage) }
            }

            if (current != null && current.description.isNotBlank()) {
                val isOpen = detailOpenID == current.id
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            detailOpenID = if (isOpen) null else current.id
                        }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { DisclosureChevron(isOpen, Color.White.copy(alpha = 0.6f)) }
                AnimatedVisibility(isOpen) {
                    Text(
                        current.description, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp),
                    )
                }
            }
        }

        // ドット + 同期
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp)) {
            if (headerEvents.size > 1) {
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    headerEvents.forEachIndexed { index, _ ->
                        val active = index == pager.currentPage
                        val width by animateDpAsState(if (active) 16.dp else 6.dp, tween(250), label = "dot")
                        Box(
                            Modifier.width(width).height(6.dp).clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.3f)),
                        )
                    }
                }
            }
            val spin = rememberInfiniteTransition(label = "refresh")
            val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "angle")
            IconButton(onClick = onRefresh, enabled = !refreshing, modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)) {
                Icon(
                    Icons.Default.Refresh, contentDescription = "同期", tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp).rotate(if (refreshing) angle else 0f),
                )
            }
        }
    }
}

@Composable
private fun HeaderCard(event: CalendarEvent, isActive: Boolean) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
            .padding(horizontal = if (isActive) 20.dp else 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (isActive) 6.dp else 4.dp),
    ) {
        Text(
            event.title, fontSize = if (isActive) 18.sp else 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (isActive) {
            Text(headline(event), fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
            if (event.location.isNotEmpty()) {
                Text(event.location, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(timeRange(event), fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

// MARK: - テキスト生成

private fun alertText(event: CalendarEvent, favorites: FavoritesStore, now: Date): String? {
    val start = event.startDate ?: return null
    val countdown = DateUtil.timeUntil((start.time - now.time) / 1000)
    val labels = DateUtil.bracketLabels(event.title)
    val tag = if (labels.isEmpty()) (if (favorites.isFavorite(event.id)) "お気に入り" else "") else labels.joinToString(" / ")
    return if (tag.isEmpty()) countdown else "$countdown — $tag"
}

private fun timeRange(event: CalendarEvent): String =
    if (event.isAllDay) "終日" else "${event.startTime} - ${event.endTime}"

private fun headline(event: CalendarEvent): String {
    val date = event.startDate ?: return timeRange(event)
    val c = Calendar.getInstance().apply { time = date }
    val month = AppConstants.monthNamesEN[c.get(Calendar.MONTH)]
    val day = c.get(Calendar.DAY_OF_MONTH)
    val weekday = AppConstants.dayNamesEN[c.get(Calendar.DAY_OF_WEEK) - 1]
    return "$month $day ($weekday) ${timeRange(event)}"
}
