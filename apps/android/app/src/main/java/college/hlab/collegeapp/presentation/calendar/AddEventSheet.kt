package college.hlab.collegeapp.presentation.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import college.hlab.collegeapp.application.AddEventStore
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.infrastructure.network.CalendarEventInput
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Calendar
import java.util.Locale

/** Web 版 `AddEventModal.tsx` の移植。全画面のシートで出す */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEventSheet(onDismiss: () -> Unit, onCreated: (CalendarEvent) -> Unit) {
    val store = remember { AddEventStore() }
    val scope = rememberCoroutineScope()

    // Web 版と同じく「次の正時」を既定の開始時刻にする
    val defaultStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.HOUR_OF_DAY, 1)
        }
    }
    var calendarKey by remember { mutableStateOf("event") }
    var title by remember { mutableStateOf("") }
    var isAllDay by remember { mutableStateOf(false) }
    var dateKey by remember { mutableStateOf(DateUtil.dateKey(defaultStart.time)) }
    var startTime by remember { mutableStateOf(hhmm(defaultStart.get(Calendar.HOUR_OF_DAY), 0)) }
    var endTime by remember { mutableStateOf(hhmm((defaultStart.get(Calendar.HOUR_OF_DAY) + 1) % 24, 0)) }
    var roomEmail by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var descriptionText by remember { mutableStateOf("") }
    var attendees by remember { mutableStateOf(listOf<String>()) }
    var error by remember { mutableStateOf<String?>(null) }

    var showDatePicker by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<String?>(null) } // "start" / "end"

    val canSubmit = title.trim().isNotEmpty() && !store.submitting

    LaunchedEffect(Unit) { store.loadConfig() }

    fun submit() {
        error = null
        val startISO = if (isAllDay) "" else DateUtil.iso(dateKey, startTime)
        val endISO = if (isAllDay) "" else DateUtil.iso(dateKey, endTime)
        if (!isAllDay && endISO <= startISO) {
            error = "終了時刻は開始時刻より後にしてください"
            return
        }
        scope.launch {
            try {
                val created = store.createEvent(
                    CalendarEventInput(
                        calendarKey = calendarKey,
                        title = title.trim(),
                        description = descriptionText.trim(),
                        location = location.trim(),
                        roomEmail = roomEmail,
                        attendees = attendees,
                        isAllDay = isAllDay,
                        dateKey = dateKey,
                        startISO = startISO,
                        endISO = endISO,
                    ),
                )
                onCreated(created)
                onDismiss()
            } catch (e: Exception) {
                error = e.message
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = Theme.surface,
            topBar = {
                AppTopBar(
                    "イベントを追加",
                    onBack = onDismiss,
                    actions = {
                        TextButton(onClick = { submit() }, enabled = canSubmit) {
                            Text(if (store.submitting) "追加中..." else "追加", fontWeight = FontWeight.SemiBold)
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                store.configError?.let {
                    Text(
                        "設定を取得できませんでした（$it）。カレンダーは既定の選択肢で投稿できます。",
                        fontSize = 12.sp, color = Color(0xFFFF9500), modifier = Modifier.cardStyle(12.dp),
                    )
                }

                FormSection("投稿先カレンダー") {
                    Dropdown(
                        options = store.calendars.map { it.key to it.name },
                        selected = calendarKey,
                        onSelect = { calendarKey = it },
                    )
                }

                FormSection("タイトル *") {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it.take(100) },
                        placeholder = { Text("例: ハウスミーティング") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }

                FormSection("日時") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("終日", fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = isAllDay, onCheckedChange = { isAllDay = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = Theme.primary),
                        )
                    }
                    HorizontalDivider(color = Theme.separator)
                    PickerRow("日付", dateLabel(dateKey)) { showDatePicker = true }
                    if (!isAllDay) {
                        HorizontalDivider(color = Theme.separator)
                        PickerRow("開始", startTime) { editingTime = "start" }
                        HorizontalDivider(color = Theme.separator)
                        PickerRow("終了", endTime) { editingTime = "end" }
                    }
                }

                if (store.rooms.isNotEmpty()) {
                    FormSection("ROOM（任意）") {
                        Dropdown(
                            options = listOf("" to "指定なし") + store.rooms.map { it.email to it.label },
                            selected = roomEmail,
                            onSelect = { email ->
                                roomEmail = email
                                // Web 版と同じく、ROOM を選ぶと場所に自動入力する
                                store.rooms.firstOrNull { it.email == email }?.let { location = it.label }
                            },
                        )
                    }
                }

                FormSection("場所（任意）") {
                    OutlinedTextField(
                        value = location, onValueChange = { location = it },
                        placeholder = { Text("ROOMを選ぶと自動入力されます") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }

                FormSection("説明（任意）") {
                    OutlinedTextField(
                        value = descriptionText, onValueChange = { descriptionText = it },
                        minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                    )
                }

                FormSection("招待するユーザー（任意）") {
                    InviteUserPickerView(selected = attendees, onChange = { attendees = it })
                }

                error?.let { Text(it, fontSize = 12.sp, color = Color.Red, modifier = Modifier.cardStyle(12.dp)) }
            }
        }

        if (showDatePicker) {
            val state = rememberDatePickerState(initialSelectedDateMillis = utcMillis(dateKey))
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let {
                            dateKey = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDatePicker = false
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("キャンセル") } },
            ) { DatePicker(state) }
        }

        editingTime?.let { which ->
            val current = if (which == "start") startTime else endTime
            val (h, m) = current.split(":").map { it.toInt() }
            val state = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = true)
            AlertDialog(
                onDismissRequest = { editingTime = null },
                confirmButton = {
                    TextButton(onClick = {
                        val value = hhmm(state.hour, state.minute)
                        if (which == "start") startTime = value else endTime = value
                        editingTime = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { editingTime = null }) { Text("キャンセル") } },
                text = { TimePicker(state) },
            )
        }
    }
}

@Composable
private fun FormSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 12.sp, color = Theme.textSecondary, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.cardStyle(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun PickerRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, color = Theme.textPrimary, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = Theme.primary, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dropdown(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == selected }?.second ?: "",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    onSelect(key)
                    expanded = false
                })
            }
        }
    }
}

private fun hhmm(hour: Int, minute: Int) = String.format(Locale.US, "%02d:%02d", hour, minute)

private fun utcMillis(dateKey: String): Long =
    runCatching { LocalDate.parse(dateKey).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        .getOrDefault(System.currentTimeMillis())

private fun dateLabel(dateKey: String): String =
    DateUtil.dateFromKey(dateKey)?.let { DateUtil.format(it, "yyyy/M/d(E)") } ?: dateKey

