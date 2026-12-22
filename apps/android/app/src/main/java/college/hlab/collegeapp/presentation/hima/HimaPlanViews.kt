package college.hlab.collegeapp.presentation.hima

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.HimaPlanStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.FreeSlot
import college.hlab.collegeapp.domain.HimaGathering
import college.hlab.collegeapp.infrastructure.network.NewGathering
import college.hlab.collegeapp.presentation.directory.Avatar
import college.hlab.collegeapp.presentation.directory.ResidentDetailView
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.AvatarStack
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.PostBody
import college.hlab.collegeapp.presentation.shared.PostRow
import college.hlab.collegeapp.presentation.shared.SectionHeader
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.presentation.theme.colorFromHex
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import college.hlab.collegeapp.shared.TimeRangeFormat
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date
import kotlin.math.max
import kotlin.math.min

// MARK: - ひま募集

/** 「この時間空いてるから誰か〇〇しよう」の一覧 */
@Composable
fun GatheringListView() {
    val auth = AuthStore.shared
    val store = LocalStores.current.himaPlan
    val toast = LocalToast.current
    var creating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { store.load(auth.user?.id) }

    RefreshableColumn(onRefresh = { store.load(auth.user?.id) }, spacing = 0.dp, horizontalPadding = 0.dp) {
        Box(Modifier.padding(16.dp)) {
            SecondaryButton("空いてる時間で人を集める", { creating = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Groups)
        }
        Hairline()

        if (store.gatherings.isEmpty() && !store.loading) {
            EmptyState(Icons.Default.Groups, "いまは募集がありません")
        }

        store.gatherings.forEach { gathering ->
            GatheringCard(gathering, auth.user?.id ?: "") { action ->
                try {
                    when (action) {
                        GatheringAction.join -> {
                            store.setJoined(gathering, true)
                            toast.show("参加します")
                        }
                        GatheringAction.leave -> {
                            store.setJoined(gathering, false)
                            toast.show("参加を取り消しました")
                        }
                        GatheringAction.cancel -> {
                            store.cancel(gathering)
                            toast.show("募集を取り消しました")
                        }
                    }
                } catch (e: Exception) {
                    toast.show(e.message ?: "失敗しました")
                }
            }
        }
    }

    if (creating) CreateGatheringSheet(store, onDismiss = { creating = false })
}

private enum class GatheringAction { join, leave, cancel }

@Composable
private fun GatheringCard(gathering: HimaGathering, myId: String, onAction: suspend (GatheringAction) -> Unit) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    val isHost = gathering.host.id == myId
    val joined = gathering.participants.any { it.id == myId }

    fun run(action: GatheringAction) {
        scope.launch {
            working = true
            onAction(action)
            working = false
        }
    }

    PostRow(
        name = if (isHost) "あなた" else gathering.host.displayName,
        meta = "募集",
        avatar = { gathering.host.Avatar(it) },
        onClick = { navigator.push { ResidentDetailView(residentId = gathering.host.id) } },
    ) {
        Text(gathering.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
        IconLabel(Icons.Outlined.Schedule, TimeRangeFormat.full(gathering.startsAt, gathering.endsAt))
        gathering.location?.let { IconLabel(Icons.Outlined.Place, it) }
        gathering.note?.let { PostBody(it) }
        Row(
            Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (gathering.participants.isNotEmpty()) {
                AvatarStack(gathering.participants.size) { i, size -> gathering.participants[i].Avatar(size) }
            }
            Text(
                gathering.capacity?.let { "${gathering.participants.size}/${it}人" } ?: "${gathering.participants.size}人",
                fontSize = 12.sp,
                color = DS.textMuted,
            )
            Spacer(Modifier.weight(1f))
            when {
                isHost -> SecondaryButton("募集を取り消す", { run(GatheringAction.cancel) }, enabled = !working)
                joined -> SecondaryButton("参加をやめる", { run(GatheringAction.leave) }, enabled = !working)
                gathering.isFull -> Text("満員です", fontSize = 13.sp, color = DS.textMuted)
                else -> CapsuleButton("参加する") { if (!working) run(GatheringAction.join) }
            }
        }
    }
}

@Composable
private fun IconLabel(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = DS.textSecondary, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 13.sp, color = DS.textSecondary)
    }
}

/** 次の正時（1 時間後の 0 分） */
private fun defaultStart(): Date = Calendar.getInstance().apply {
    add(Calendar.HOUR_OF_DAY, 1)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.time

private const val HOUR_MS = 3600 * 1000L

/** 募集の作成。時間を決めると「その時間空いている人」が見える */
@Composable
private fun CreateGatheringSheet(store: HimaPlanStore, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(defaultStart()) }
    var end by remember { mutableStateOf(Date(defaultStart().time + 2 * HOUR_MS)) }
    var limited by remember { mutableStateOf(false) }
    var capacity by remember { mutableStateOf(4) }
    var freePeople by remember { mutableStateOf<List<FreeSlot>>(emptyList()) }
    var submitting by remember { mutableStateOf(false) }

    val canSubmit = !submitting && title.isNotBlank() && end.after(start)

    LaunchedEffect(start, end) { freePeople = store.freeResidents(start, end) }

    FormSheet(
        title = "ひま募集",
        onDismiss = onDismiss,
        confirmLabel = "募集する",
        confirmEnabled = canSubmit,
        onConfirm = {
            scope.launch {
                submitting = true
                try {
                    store.create(
                        NewGathering(
                            title = title.trim(),
                            location = location.ifEmpty { null },
                            startsAt = ISODate.string(start),
                            endsAt = ISODate.string(end),
                            capacity = if (limited) capacity else null,
                            note = note.ifEmpty { null },
                        ),
                    )
                    toast.show("募集しました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "失敗しました")
                } finally {
                    submitting = false
                }
            }
        },
    ) {
        FormSection("何する？") {
            OutlinedTextField(title, { title = it }, placeholder = { Text("例: 銭湯行く人〜 / ラウンジでボドゲ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(location, { location = it }, placeholder = { Text("場所（任意）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, placeholder = { Text("ひとこと（任意）") }, modifier = Modifier.fillMaxWidth())
        }
        FormSection("いつ") {
            DateTimeField("開始", start, { new ->
                start = new
                if (!end.after(new)) end = Date(new.time + 2 * HOUR_MS)
            }, minDate = Date())
            DateTimeField("終了", end, { end = it }, minDate = start)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("定員を決める", fontSize = 15.sp, color = Theme.textPrimary, modifier = Modifier.weight(1f))
                Switch(limited, { limited = it }, colors = SwitchDefaults.colors(checkedTrackColor = Theme.primary))
            }
            if (limited) {
                StepperRow("定員 ${capacity}人", capacity > 1, capacity < 30, { capacity-- }, { capacity++ })
            }
        }
        FormSection(
            header = "この時間空いている人 (${freePeople.size})",
            footer = "空き時間を登録している人だけが表示されます。募集はみんなに公開されます。",
        ) {
            if (freePeople.isEmpty()) {
                Text("この時間をまるごと空けている人はいません", fontSize = 13.sp, color = Theme.textTertiary)
            } else {
                freePeople.forEach { slot ->
                    val resident = slot.resident ?: return@forEach
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        resident.Avatar(28.dp)
                        Text(resident.displayName, fontSize = 14.sp, color = Theme.textPrimary, modifier = Modifier.weight(1f))
                        val s = slot.start
                        val e = slot.end
                        if (s != null && e != null) {
                            Text(TimeRangeFormat.timeRange(s, e), fontSize = 12.sp, color = Theme.textTertiary)
                        }
                    }
                }
            }
        }
    }
}

// MARK: - 空き時間

/** 自分の空き時間の登録 + みんなの空き時間 */
@Composable
fun FreeSlotsView() {
    val auth = AuthStore.shared
    val store = LocalStores.current.himaPlan
    val toast = LocalToast.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { store.load(auth.user?.id) }

    RefreshableColumn(onRefresh = { store.load(auth.user?.id) }, spacing = 0.dp, horizontalPadding = 0.dp) {
        SectionHeader("あなたの空き時間") {
            TextButton(onClick = { adding = true }) {
                Icon(Icons.Default.Add, contentDescription = null, tint = DS.text, modifier = Modifier.size(18.dp))
                Text("追加", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
            }
        }
        if (store.mySlots.isEmpty()) {
            Text(
                "空き時間を登録すると、図鑑の個人ページやひま募集で「この時間空いてる人」として表示されます",
                fontSize = 13.sp,
                color = DS.textSecondary,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        store.mySlots.forEach { slot ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(TimeRangeFormat.full(slot.startsAt, slot.endsAt), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
                    slot.note?.let { Text(it, fontSize = 13.sp, color = DS.textSecondary) }
                }
                IconButton(onClick = {
                    scope.launch {
                        try {
                            store.deleteSlot(slot)
                        } catch (_: Exception) {
                            toast.show("削除に失敗しました")
                        }
                    }
                }) {
                    Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = DS.textSecondary, modifier = Modifier.size(22.dp))
                }
            }
        }

        SectionHeader("みんなの空き時間") { Text("7日間", fontSize = 12.sp, color = DS.textMuted) }

        if (store.everyonesSlots.isEmpty()) EmptyState(Icons.Outlined.Schedule, "まだ誰も登録していません")
        groupedByDay(store.everyonesSlots).forEach { (day, slots) ->
            Text(
                TimeRangeFormat.dayLabel(day),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = DS.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 4.dp),
            )
            slots.forEach { slot ->
                val resident = slot.resident
                val s = slot.start
                val e = slot.end
                if (resident != null && s != null && e != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { navigator.push { ResidentDetailView(residentId = resident.id) } }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        resident.Avatar(40.dp)
                        Text(resident.displayName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text, modifier = Modifier.weight(1f))
                        Text(TimeRangeFormat.timeRange(s, e), fontSize = 13.sp, color = DS.textSecondary)
                    }
                }
            }
        }
    }

    if (adding) AddFreeSlotSheet(store, onDismiss = { adding = false })
}

private fun groupedByDay(slots: List<FreeSlot>): List<Pair<Date, List<FreeSlot>>> =
    slots.groupBy { DateUtil.startOfDay(it.start ?: Date(0)) }
        .toSortedMap()
        .map { (day, list) -> day to list }

@Composable
private fun AddFreeSlotSheet(store: HimaPlanStore, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var start by remember { mutableStateOf(defaultStart()) }
    var hours by remember { mutableStateOf(2.0) }
    var note by remember { mutableStateOf("") }

    FormSheet(
        title = "空き時間を追加",
        onDismiss = onDismiss,
        confirmLabel = "追加",
        onConfirm = {
            scope.launch {
                try {
                    store.addSlot(start, Date(start.time + (hours * HOUR_MS).toLong()), note)
                    toast.show("空き時間を追加しました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "失敗しました")
                }
            }
        },
    ) {
        FormSection {
            DateTimeField("開始", start, { start = it }, minDate = Date())
            val hoursLabel = if (hours % 1.0 == 0.0) hours.toInt().toString() else hours.toString()
            StepperRow("長さ ${hoursLabel}時間", hours > 0.5, hours < 12, { hours -= 0.5 }, { hours += 0.5 })
            OutlinedTextField(note, { note = it }, placeholder = { Text("ひとこと（任意）例: 部屋にいます") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** 個人ページの「空き時間」。7 日分を 8:00〜24:00 の帯で表示する */
@Composable
fun FreeSlotWeekView(slots: List<FreeSlot>) {
    val startHour = 8.0
    val endHour = 24.0
    val today = DateUtil.startOfDay(Date())
    val days = (0 until 7).map { DateUtil.addDays(today, it) }
    val bar = DS.text

    /** その日の帯の中での位置（0〜1） */
    fun segments(day: Date): List<Pair<Double, Double>> {
        val dayStart = day.time + (startHour * HOUR_MS).toLong()
        val dayEnd = day.time + (endHour * HOUR_MS).toLong()
        val span = (dayEnd - dayStart).toDouble()
        return slots.mapNotNull { slot ->
            val s = slot.start?.time ?: return@mapNotNull null
            val e = slot.end?.time ?: return@mapNotNull null
            if (e <= dayStart || s >= dayEnd) return@mapNotNull null
            (max(s, dayStart) - dayStart) / span to (min(e, dayEnd) - dayStart) / span
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(70.dp))
            BoxWithConstraints(Modifier.weight(1f)) {
                listOf(8, 12, 16, 20).forEach { h ->
                    Text(
                        "$h",
                        fontSize = 12.sp,
                        color = DS.textMuted,
                        modifier = Modifier.offset(x = maxWidth * ((h - startHour) / (endHour - startHour)).toFloat()),
                    )
                }
            }
        }
        days.forEach { day ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    TimeRangeFormat.dayLabel(day).replace(" ", "\n"),
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = DS.textSecondary,
                    maxLines = 2,
                    modifier = Modifier.width(62.dp),
                )
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(DS.raised),
                ) {
                    segments(day).forEach { (from, to) ->
                        Box(
                            Modifier
                                .offset(x = maxWidth * from.toFloat())
                                .width(maxOf(4.dp, maxWidth * (to - from).toFloat()))
                                .height(12.dp)
                                .clip(CircleShape)
                                .background(bar),
                        )
                    }
                }
            }
        }
        if (slots.isEmpty()) {
            Text("空き時間は登録されていません", fontSize = 13.sp, color = DS.textMuted)
        } else {
            slots.take(4).forEach { slot ->
                Text(
                    "・${TimeRangeFormat.full(slot.startsAt, slot.endsAt)}${slot.note?.let { " $it" } ?: ""}",
                    fontSize = 13.sp,
                    color = DS.textSecondary,
                )
            }
        }
    }
}
