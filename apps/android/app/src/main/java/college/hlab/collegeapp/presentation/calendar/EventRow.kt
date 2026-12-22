package college.hlab.collegeapp.presentation.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.presentation.shared.DisclosureChevron
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.presentation.theme.colorFromHex
import college.hlab.collegeapp.shared.AppConstants
import java.util.Calendar

/** Web 版 `EventCard.tsx` の移植 */
@Composable
fun EventRow(event: CalendarEvent, isFavorite: Boolean, onToggleFavorite: () -> Unit, modifier: Modifier = Modifier) {
    var detailOpen by rememberSaveable(event.rowKey) { mutableStateOf(false) }
    val hasDescription = event.description.isNotBlank()

    Column(modifier.cardStyle()) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            DateBadge(event)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (event.isAllDay) "終日" else "${event.startTime} - ${event.endTime}",
                    fontSize = 12.sp, color = Theme.textTertiary,
                )
                Text(
                    event.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                if (event.location.isNotEmpty()) {
                    Text(event.location, fontSize = 12.sp, color = Theme.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Host: ${event.calendarName}", fontSize = 12.sp, color = Theme.textTertiary)
            }
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.End) {
                badge(event)?.let { (label, color) ->
                    Text(
                        label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                        modifier = Modifier.background(color, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (isFavorite) "お気に入り解除" else "お気に入り追加",
                    tint = if (isFavorite) Theme.primary else Theme.textTertiary,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(22.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggleFavorite),
                )
            }
        }

        if (hasDescription) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { detailOpen = !detailOpen }
                    .padding(top = 6.dp),
                contentAlignment = Alignment.Center,
            ) { DisclosureChevron(detailOpen) }
            AnimatedVisibility(detailOpen) {
                Text(
                    event.description, fontSize = 13.sp, color = Theme.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DateBadge(event: CalendarEvent) {
    val c = event.startDate?.let { Calendar.getInstance().apply { time = it } }
    Column(
        Modifier
            .defaultMinSize(minWidth = 52.dp)
            .background(colorFromHex(event.color) ?: Theme.primary, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(c?.let { AppConstants.monthNamesEN[it.get(Calendar.MONTH)] } ?: "", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(c?.get(Calendar.DAY_OF_MONTH)?.toString() ?: "-", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(c?.let { AppConstants.dayNamesEN[it.get(Calendar.DAY_OF_WEEK) - 1] } ?: "", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

private fun badge(event: CalendarEvent): Pair<String, Color>? {
    val text = (event.description + " " + event.title).lowercase()
    if (text.contains("mandatory") || text.contains("必須")) return "必須" to Theme.primary
    if (text.contains("registration") || text.contains("登録")) return "REGISTRATION OPEN" to Color(0xFF10B981)
    return null
}
