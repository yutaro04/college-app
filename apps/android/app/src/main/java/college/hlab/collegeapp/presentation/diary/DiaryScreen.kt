package college.hlab.collegeapp.presentation.diary

import college.hlab.collegeapp.presentation.shared.SegmentOption

import college.hlab.collegeapp.presentation.shared.UnderlineTabs

import college.hlab.collegeapp.presentation.shared.TopBarIcon

import college.hlab.collegeapp.presentation.shared.ScreenTopBar

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.DiaryStore
import college.hlab.collegeapp.application.EventClipsStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.DailyClip
import college.hlab.collegeapp.domain.EventClip
import college.hlab.collegeapp.domain.EventSummary
import college.hlab.collegeapp.infrastructure.config.LaunchArgs
import college.hlab.collegeapp.infrastructure.media.ClipProcessing
import college.hlab.collegeapp.presentation.settings.SettingsSheet
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.shared.AppConstants
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import college.hlab.collegeapp.shared.TimeRangeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/**
 * 日記タブ（SetLog / BeReal 風。DESIGN.md の「日記」）。毎日 2 秒を撮ってみんなで見る「日常」と、
 * その都度作ったイベントでみんなで撮る「イベント」。動画はどちらも横長（16:9）に固定し、撮影はアプリ内カメラ（`DiaryCamera`）
 */
enum class DiaryMode(override val label: String) : SegmentOption {
    daily("日常"),
    event("イベント"),
}

@Composable
fun DiaryScreen() {
    var mode by rememberSaveable {
        mutableStateOf(LaunchArgs.string("InitialSegment")?.let { key -> DiaryMode.entries.firstOrNull { it.name == key } } ?: DiaryMode.daily)
    }
    var showingSettings by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Diary.background)) {
        DiaryHeader(mode, onModeChange = { mode = it }, onSettings = { showingSettings = true })
        when (mode) {
            DiaryMode.daily -> DailyDiaryView()
            DiaryMode.event -> EventClipListView()
        }
    }
    if (showingSettings) SettingsSheet(onDismiss = { showingSettings = false })
}

/**
 * 上部バー（左に「日記」28/600、右に設定の歯車）＋文字のタブ＋下線（DESIGN.md の「骨組み」）。
 * 共通の部品（presentation/shared）に置き換えやすいよう、この 1 か所にまとめてある
 */
@Composable
private fun DiaryHeader(mode: DiaryMode, onModeChange: (DiaryMode) -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        ScreenTopBar("日記", onBack = null) {
            TopBarIcon(Icons.Outlined.Settings, "設定", onClick = onSettings)
        }
        UnderlineTabs(DiaryMode.entries, mode, onModeChange)
    }
}

/** その月の 1 日 0:00 */
private fun firstOfMonth(date: Date): Date = Calendar.getInstance().apply {
    time = date
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.time

private fun addMonths(date: Date, months: Int): Date = Calendar.getInstance().apply {
    time = date
    add(Calendar.MONTH, months)
}.time

private fun dayLabel(key: String): String = DateUtil.dateFromKey(key)?.let { TimeRangeFormat.dayLabel(it) } ?: key

private fun timeLabel(iso: String): String = ISODate.parse(iso)?.let { DateUtil.format(it, "H:mm") } ?: ""

private val shadowStyle = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 4f))

/** セクション見出し（17/600） */
@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Diary.textPrimary, modifier = modifier)
}

// MARK: - 日常

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyDiaryView() {
    val store = LocalStores.current.diary
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val myId = AuthStore.shared.user?.id ?: ""

    var monthMillis by rememberSaveable { mutableStateOf(firstOfMonth(Date()).time) }
    val month = Date(monthMillis)
    var storyDay by rememberSaveable { mutableStateOf<String?>(null) }
    var playingMonth by rememberSaveable { mutableStateOf(false) }
    var cameraDay by rememberSaveable { mutableStateOf<String?>(null) }
    var buildingReel by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val monthPrefix = DateUtil.dateKey(month).take(7)
    val today = store.todayKey

    LaunchedEffect(monthMillis) { store.load(month) }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                store.refresh(month)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                TodaySection(
                    store,
                    onCapture = { cameraDay = today },
                    onWatch = { storyDay = today },
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MonthHeader(month, onMonthChange = { monthMillis = it.time })
                    MonthGrid(store, month) { key, date ->
                        when {
                            store.count(key) > 0 || store.myClips(key).isNotEmpty() -> storyDay = key
                            !date.after(Date()) && store.remaining(key) > 0 -> cameraDay = key
                        }
                    }
                    Text(
                        "連続 ${store.streak}日 · 今月 ${store.mine.count { it.date.startsWith(monthPrefix) }}本 · 合計 ${store.mine.size}本",
                        fontSize = 13.sp,
                        color = Diary.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiarySecondaryButton(
                            "この月を再生",
                            icon = Icons.Outlined.PlayArrow,
                            enabled = store.mine.any { it.date.startsWith(monthPrefix) },
                            modifier = Modifier.weight(1f),
                        ) { playingMonth = true }
                        DiarySecondaryButton(
                            "書き出す",
                            icon = Icons.Outlined.Movie,
                            enabled = store.mine.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { buildingReel = true }
                    }
                }

                store.error?.let { Text(it, fontSize = 13.sp, color = Diary.textSecondary) }
            }
        }
    }

    storyDay?.let { key ->
        DayStoryPlayer(
            dateKey = key,
            myId = myId,
            onDismiss = { storyDay = null },
            onCapture = {
                storyDay = null
                cameraDay = key
            },
        )
    }
    if (playingMonth) {
        val clips = store.mine.filter { it.date.startsWith(monthPrefix) }.sortedWith(compareBy({ it.date }, { it.createdAt }))
        StoryPlayer(
            items = clips.map { clip ->
                StoryItem(
                    key = clip.id,
                    person = null,
                    title = dayLabel(clip.date),
                    subtitle = timeLabel(clip.createdAt),
                    load = { store.prepareVideo(clip) },
                )
            },
            onDismiss = { playingMonth = false },
        )
    }
    cameraDay?.let { key ->
        DiaryCamera(
            size = ClipProcessing.dailySize,
            onDismiss = { cameraDay = null },
            onUse = { file ->
                store.add(file, key, processed = true)
                toast.show(if (key == today) "今日の2秒を投稿しました" else "${dayLabel(key)}に投稿しました")
                true
            },
        )
    }
    if (buildingReel) DailyReelSheet(month, onDismiss = { buildingReel = false })
}

// MARK: 今日

/** 今日の 2 秒。まだ撮っていなければ大きな 16:9 のマスで撮影へ誘う */
@Composable
private fun TodaySection(store: DiaryStore, onCapture: () -> Unit, onWatch: () -> Unit) {
    val today = store.todayKey
    val mine = store.myClips(today)
    val remaining = store.remaining(today)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            SectionTitle("今日の2秒", Modifier.weight(1f))
            Text(TimeRangeFormat.dayLabel(Date()), fontSize = 12.sp, color = Diary.textMuted)
        }
        if (mine.isEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(clipAspect)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Diary.raised)
                    .pressable(onClick = onCapture),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = Diary.textPrimary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                Text("今日の2秒を撮る", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Diary.textPrimary)
                Text("1日${DiaryStore.perDayMax}本まで · 横長で残ります", fontSize = 12.sp, color = Diary.textMuted)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                mine.forEach { clip ->
                    DailyThumbnail(
                        store,
                        clip,
                        cornerRadius = 8.dp,
                        modifier = Modifier.weight(1f).clickable(onClick = onWatch),
                    )
                }
                repeat(DiaryStore.perDayMax - mine.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mine.isNotEmpty() && remaining > 0) {
                DiaryPrimaryButton("もう1本撮る（あと${remaining}本）", icon = Icons.Outlined.Videocam, modifier = Modifier.weight(1f), onClick = onCapture)
            }
            DiarySecondaryButton(
                "みんなの今日 ${store.count(today)}",
                icon = Icons.Outlined.PlayArrow,
                enabled = store.count(today) > 0,
                modifier = Modifier.weight(1f),
                onClick = onWatch,
            )
        }
    }
}

// MARK: カレンダー

@Composable
private fun MonthHeader(month: Date, onMonthChange: (Date) -> Unit) {
    val isCurrentMonth = DateUtil.dateKey(month).take(7) == DateUtil.dateKey(Date()).take(7)
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(DateUtil.format(month, "yyyy年M月"), Modifier.weight(1f))
        IconButton(onClick = { onMonthChange(addMonths(month, -1)) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "前の月", tint = Diary.textPrimary)
        }
        IconButton(onClick = { onMonthChange(addMonths(month, 1)) }, enabled = !isCurrentMonth) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "次の月",
                tint = if (isCurrentMonth) Diary.textMuted else Diary.textPrimary,
            )
        }
    }
}

@Composable
private fun MonthGrid(store: DiaryStore, month: Date, onSelect: (String, Date) -> Unit) {
    val cal = Calendar.getInstance().apply { time = month }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val leading = cal.get(Calendar.DAY_OF_WEEK) - 1
    val days: List<Date?> = List(leading) { null } + (0 until daysInMonth).map { DateUtil.addDays(month, it) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            AppConstants.dayNames.forEach {
                Text(it, fontSize = 12.sp, color = Diary.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        days.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 7) {
                    val day = week.getOrNull(i)
                    Box(Modifier.weight(1f)) {
                        if (day != null) DayCell(store, day, onSelect) else Spacer(Modifier.fillMaxWidth().aspectRatio(clipAspect))
                    }
                }
            }
        }
    }
}

/** 横長のマス。自分の投稿があればそのサムネイル（写真が主役）、右下にみんなの本数 */
@Composable
private fun DayCell(store: DiaryStore, day: Date, onSelect: (String, Date) -> Unit) {
    val key = DateUtil.dateKey(day)
    val isFuture = day.after(Date())
    val isToday = DateUtil.isToday(day)
    val mine = store.myClips(key).firstOrNull()
    val count = store.count(key)
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(clipAspect)
            .clip(shape)
            .background(if (isFuture) Diary.raised.copy(alpha = 0.4f) else Diary.raised)
            .border(BorderStroke(2.dp, if (isToday) Diary.textPrimary else Color.Transparent), shape)
            .clickable(enabled = !isFuture) { onSelect(key, day) },
    ) {
        if (mine != null) DailyThumbnail(store, mine, cornerRadius = 4.dp, modifier = Modifier.fillMaxSize())
        Text(
            "${Calendar.getInstance().apply { time = day }.get(Calendar.DAY_OF_MONTH)}",
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                mine != null -> Color.White
                isToday -> Diary.textPrimary
                isFuture -> Diary.textMuted
                else -> Diary.textSecondary
            },
            style = if (mine != null) shadowStyle else TextStyle.Default,
            modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 4.dp, vertical = 2.dp),
        )
        if (count > 0) {
            Text(
                "$count",
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

/** 日常クリップのサムネイル（サーバーから取った JPEG）。まだ無ければ一段上の面 */
@Composable
private fun DailyThumbnail(store: DiaryStore, clip: DailyClip, modifier: Modifier = Modifier, cornerRadius: Dp = 8.dp) {
    val file = store.thumbnailURL(clip)
    var image by remember(file?.absolutePath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file?.absolutePath) {
        image = file?.let { f -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() } }
    }
    // 形は 16:9 の枠で決め、画像は枠に合わせて切り抜く（縦長で撮られた古いクリップでもマスが伸びないように）
    Box(modifier.aspectRatio(clipAspect).clip(RoundedCornerShape(cornerRadius)).background(placeholderFill)) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

// MARK: その日のみんな（ストーリー）

/** ある日のみんなのクリップをストーリー風に流す。自分の分は消せる。枠が残っていれば下に「この日に撮る」 */
@Composable
private fun DayStoryPlayer(dateKey: String, myId: String, onDismiss: () -> Unit, onCapture: () -> Unit) {
    val store = LocalStores.current.diary
    val toast = LocalToast.current
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(dateKey) {
        store.loadDay(dateKey)
        loaded = true
    }
    val clips = store.clipsByDate[dateKey]

    if (clips == null || (!loaded && clips.isEmpty())) {
        LoadingOverlay(onDismiss)
        return
    }
    if (clips.isEmpty()) {
        LaunchedEffect(Unit) {
            toast.show("この日のクリップはまだありません")
            onDismiss()
        }
        return
    }
    val canPost = dateKey <= store.todayKey && store.remaining(dateKey) > 0
    StoryPlayer(
        items = clips.map { clip ->
            val isMine = clip.residentId == myId
            StoryItem(
                key = clip.id,
                person = clip.author,
                title = if (isMine) "あなた" else clip.author.displayName,
                subtitle = timeLabel(clip.createdAt),
                load = { store.prepareVideo(clip) },
                onDelete = if (isMine) {
                    {
                        try {
                            store.delete(clip)
                            toast.show("削除しました")
                        } catch (e: Exception) {
                            toast.show(e.message ?: "削除に失敗しました")
                        }
                    }
                } else {
                    null
                },
            )
        },
        onDismiss = onDismiss,
        footer = if (canPost) {
            {
                DiaryPrimaryButton(
                    "この日に撮る（あと${store.remaining(dateKey)}本）",
                    icon = Icons.Outlined.Videocam,
                    onClick = onCapture,
                )
            }
        } else {
            null
        },
    )
}

/** 黒い全画面のくるくる（ストーリーの読み込み中） */
@Composable
private fun LoadingOverlay(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}

// MARK: 思い出ビデオ（書き出し）

/** 日常の思い出ビデオ（自分のクリップ。期間 + 任意の音源）を書き出して共有する */
@Composable
private fun DailyReelSheet(month: Date, onDismiss: () -> Unit) {
    val store = LocalStores.current.diary
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var start by remember { mutableStateOf(month) }
    var end by remember {
        val monthEnd = DateUtil.addDays(addMonths(month, 1), -1)
        mutableStateOf(if (monthEnd.before(Date())) monthEnd else DateUtil.startOfDay(Date()))
    }
    var music by remember { mutableStateOf<File?>(null) }
    var composing by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<File?>(null) }
    val count = store.myClips(start, end).size

    DiarySheet("思い出ビデオ", onDismiss) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("期間")
                DateField("から", start, onChange = {
                    start = it
                    if (end.before(it)) end = it
                })
                HorizontalDivider(color = Diary.hairline)
                DateField("まで", end, minDate = start, onChange = { end = it })
                Text(
                    "自分の${count}本 · 約${(count * ClipProcessing.clipSeconds).toInt()}秒の動画になります",
                    fontSize = 13.sp,
                    color = Diary.textSecondary,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("音楽（任意）")
                MusicPickerButton(music, onChange = { music = it })
            }
            DiaryPrimaryButton(
                if (composing) "書き出しています" else "書き出す",
                enabled = !composing && count > 0,
                busy = composing,
            ) {
                scope.launch {
                    composing = true
                    try {
                        output = store.compose(start, end, music)
                    } catch (e: Exception) {
                        toast.show(e.message ?: "書き出しに失敗しました")
                    } finally {
                        composing = false
                    }
                }
            }
        }
    }
    output?.let { VideoPlayerSheet(it, "思い出ビデオ", onDismiss = { output = null }) }
}

/** 日付を選ぶ行 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, date: Date, onChange: (Date) -> Unit, minDate: Date? = null) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(44.dp).clickable { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 15.sp, color = Diary.textPrimary, modifier = Modifier.weight(1f))
        Text(
            DateUtil.format(date, "yyyy/M/d(E)"),
            fontSize = 15.sp,
            color = Diary.textPrimary,
            modifier = Modifier.background(Diary.raised, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    if (open) {
        val minUtc = minDate?.let { localToUtcMillis(it) }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = localToUtcMillis(date),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = minUtc == null || utcTimeMillis >= minUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(utcMillisToLocal(it)) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("キャンセル") } },
        ) { DatePicker(state) }
    }
}

/** DatePicker は UTC の 0:00 で日付を表すので、ローカルの日付と相互に変換する */
private fun localToUtcMillis(date: Date): Long {
    val local = Calendar.getInstance().apply { time = date }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun utcMillisToLocal(millis: Long): Date {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
    return Calendar.getInstance().apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
    }.time
}

// MARK: - イベント

/** その都度作ったイベントの一覧（カレンダーの予定とは結び付けない）。行を細線で区切る */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventClipListView() {
    val store = LocalStores.current.eventClips
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { store.loadEvents() }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                store.loadEvents(force = true)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(bottom = 32.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "イベントを作って、みんなで2秒ずつ撮り、1本の思い出ビデオにします",
                        fontSize = 13.sp,
                        color = Diary.textSecondary,
                    )
                    DiaryPrimaryButton("イベントを作る", icon = Icons.Outlined.Add) { creating = true }
                }

                if (store.events.isEmpty() && !store.loadingEvents) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Movie, contentDescription = null, tint = Diary.textMuted, modifier = Modifier.size(32.dp))
                        Text("まだイベントはありません", fontSize = 15.sp, color = Diary.textSecondary)
                    }
                }

                store.events.forEach { event ->
                    HorizontalDivider(color = Diary.hairline)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { navigator.push { EventClipsView(event) } }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(40.dp).background(Diary.raised, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Movie, contentDescription = null, tint = Diary.textSecondary, modifier = Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(event.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Diary.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(dayLabel(event.eventDate), fontSize = 12.sp, color = Diary.textMuted)
                        }
                        Text("${store.count(event)}本", fontSize = 12.sp, color = Diary.textMuted)
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Diary.textMuted)
                    }
                }
                if (store.events.isNotEmpty()) HorizontalDivider(color = Diary.hairline)

                store.error?.let { Text(it, fontSize = 13.sp, color = Diary.textSecondary, modifier = Modifier.padding(16.dp)) }
            }
        }
        if (store.loadingEvents) CircularProgressIndicator(color = Diary.textSecondary, modifier = Modifier.align(Alignment.Center))
    }

    if (creating) {
        CreateEventSheet(
            store,
            onDismiss = { creating = false },
            onCreated = { event -> navigator.push { EventClipsView(event) } },
        )
    }
}

/** イベントを作る（名前と日付だけ） */
@Composable
private fun CreateEventSheet(store: EventClipsStore, onDismiss: () -> Unit, onCreated: (EventSummary) -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var date by remember { mutableStateOf(DateUtil.startOfDay(Date())) }
    var saving by remember { mutableStateOf(false) }
    val trimmed = title.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Diary.background,
        title = { Text("イベントを作る", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Diary.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("イベント名（例：屋上BBQ）", fontSize = 15.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Diary.raised,
                        unfocusedContainerColor = Diary.raised,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                DateField("日付", date, onChange = { date = it })
            }
        },
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && trimmed.length <= 60 && !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        try {
                            val event = store.create(trimmed, date)
                            onDismiss()
                            onCreated(event)
                        } catch (e: Exception) {
                            toast.show(e.message ?: "作成に失敗しました")
                        } finally {
                            saving = false
                        }
                    }
                },
            ) { Text("作る", fontWeight = FontWeight.SemiBold, color = Diary.textPrimary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("やめる", color = Diary.textSecondary) } },
    )
}

/** 1 つのイベントのクリップ（みんなの分）と思い出ビデオ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventClipsView(event: EventSummary) {
    val store = LocalStores.current.eventClips
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val myId = AuthStore.shared.user?.id ?: ""

    var storyStart by remember { mutableStateOf<Int?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var music by remember { mutableStateOf<File?>(null) }
    var composing by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf<File?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    val clips = store.clips(event)
    /** 思い出ビデオに使える（ダウンロード済みの）本数 */
    val readyCount = clips.count { store.localURL(it) != null }
    fun authorName(clip: EventClip) = if (clip.residentId == myId) "あなた" else clip.author.displayName

    LaunchedEffect(event.id) { store.load(event) }

    Scaffold(containerColor = Diary.background, topBar = { AppTopBar("") }) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    store.load(event)
                    refreshing = false
                }
            },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(event.title, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, color = Diary.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${dayLabel(event.eventDate)} · ${clips.size}本", fontSize = 13.sp, color = Diary.textSecondary)
                    }

                    DiaryPrimaryButton("2秒を撮る", icon = Icons.Outlined.Videocam) { capturing = true }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionTitle("みんなのクリップ")
                        if (clips.isEmpty() && !store.loading) {
                            Text("まだクリップはありません。最初の2秒を撮りましょう", fontSize = 15.sp, color = Diary.textSecondary)
                        }
                        clips.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                row.forEach { clip ->
                                    val local = store.localURL(clip)
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .aspectRatio(clipAspect)
                                            .clickable { storyStart = clips.indexOf(clip) },
                                    ) {
                                        // ダウンロードが済むまではサムネイルの代わりにくるくるを出す
                                        if (local != null) {
                                            ClipThumbnail(local, Modifier.fillMaxSize(), cornerRadius = 8.dp)
                                        } else {
                                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(placeholderFill)) {
                                                CircularProgressIndicator(color = Diary.textSecondary, modifier = Modifier.align(Alignment.Center).size(24.dp))
                                            }
                                        }
                                        Text(
                                            authorName(clip),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            style = shadowStyle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                        )
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    store.error?.let { Text(it, fontSize = 13.sp, color = Diary.textSecondary) }

                    HorizontalDivider(color = Diary.hairline)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("思い出ビデオ")
                        Text("みんなのクリップと音源をつなげて1本にします", fontSize = 13.sp, color = Diary.textSecondary)
                        MusicPickerButton(music, onChange = { music = it }, required = true)
                        DiarySecondaryButton(
                            if (composing) "書き出しています" else "${readyCount}本をつなげて書き出す",
                            icon = Icons.Outlined.Movie,
                            enabled = !composing && readyCount > 0 && music != null,
                        ) {
                            val picked = music ?: return@DiarySecondaryButton
                            scope.launch {
                                composing = true
                                try {
                                    output = store.compose(event, picked)
                                } catch (e: Exception) {
                                    toast.show(e.message ?: "書き出しに失敗しました")
                                } finally {
                                    composing = false
                                }
                            }
                        }
                    }
                }
            }
            if (store.loading && clips.isEmpty()) {
                CircularProgressIndicator(color = Diary.textSecondary, modifier = Modifier.align(Alignment.Center))
            }
        }
    }

    storyStart?.let { start ->
        StoryPlayer(
            items = clips.map { clip ->
                val isMine = clip.residentId == myId
                StoryItem(
                    key = clip.id,
                    person = clip.author,
                    title = authorName(clip),
                    subtitle = event.title,
                    load = {
                        // まだダウンロード中なら、済むまで少し待つ
                        var file = store.localURL(clip)
                        var waited = 0
                        while (file == null && waited < 15_000) {
                            delay(250)
                            waited += 250
                            file = store.localURL(clip)
                        }
                        file
                    },
                    onDelete = if (isMine) {
                        {
                            try {
                                store.delete(clip)
                                toast.show("削除しました")
                            } catch (e: Exception) {
                                toast.show(e.message ?: "削除に失敗しました")
                            }
                        }
                    } else {
                        null
                    },
                )
            },
            startIndex = start,
            onDismiss = { storyStart = null },
        )
    }
    if (capturing) {
        DiaryCamera(
            size = ClipProcessing.eventSize,
            onDismiss = { capturing = false },
            onUse = { file ->
                store.add(file, event, processed = true)
                toast.show("投稿しました")
                true
            },
        )
    }
    output?.let { VideoPlayerSheet(it, "思い出ビデオ", onDismiss = { output = null }) }
}
