package college.hlab.collegeapp.presentation.laundry

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.LaundryStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.LaundryMachine
import college.hlab.collegeapp.domain.LaundryMachine.Status
import college.hlab.collegeapp.infrastructure.network.LaundryStatusChange
import college.hlab.collegeapp.presentation.login.LoginView
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalToast
import androidx.compose.material.icons.outlined.Refresh
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.shared.SegmentOption
import college.hlab.collegeapp.presentation.shared.TopBarIcon
import college.hlab.collegeapp.presentation.shared.UnderlineTabs
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date

/**
 * ランドリータブ。旧 Web 版（collegeCalendar/frontend の LaundryRoom.tsx）と同じく、
 * 4 階のランドリーの実際の並び（見取り図）で洗濯機・乾燥機を出す。
 * 自己申告式: 寮生が「開始」「取り出した」を押す。表示中は 60 秒ごとに読み直し、残り時間は 30 秒ごとに進める
 */
@Composable
fun LaundryScreen() {
    val auth = AuthStore.shared
    val store = LocalStores.current.laundry
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var now by remember { mutableStateOf(Date()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var commentToShow by remember { mutableStateOf<String?>(null) }

    // 表示中・アプリが前面にあるあいだだけ読み直す
    LaunchedEffect(auth.session?.user?.id) {
        if (!auth.isSignedIn) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                store.load()
                now = Date()
                delay(60_000)
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Date()
        }
    }

    Scaffold(
        containerColor = DS.background,
        topBar = {
            ScreenTopBar("ランドリー", actions = {
                if (auth.isSignedIn) {
                    TopBarIcon(Icons.Outlined.Refresh, "再読み込み") {
                        scope.launch {
                            store.load()
                            now = Date()
                        }
                    }
                }
            })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!auth.isSignedIn) {
                LoginView()
            } else {
                // 男子 / 女子（共通の文字のタブ＋下線）
                UnderlineTabs(RoomTab.entries, RoomTab.of(store.room), { store.selectRoom(it.room) })
                LaundryContent(
                    store = store,
                    now = now,
                    onRefresh = {
                        store.load()
                        now = Date()
                    },
                    onSelect = { selectedId = it.id },
                    onShowComment = { commentToShow = it },
                )
            }
        }
    }

    // 読み直しても同じ機械の最新の状態を出す
    val selected = selectedId?.let { id -> store.machines.firstOrNull { it.id == id } }
    if (selected != null) {
        MachineSheet(store, selected, now) { selectedId = null }
    }

    commentToShow?.let { comment ->
        AlertDialog(
            onDismissRequest = { commentToShow = null },
            title = { Text("コメント", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text(comment, fontSize = 14.sp) },
            confirmButton = { TextButton(onClick = { commentToShow = null }) { Text("閉じる") } },
            containerColor = Theme.card,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LaundryContent(
    store: LaundryStore,
    now: Date,
    onRefresh: suspend () -> Unit,
    onSelect: (LaundryMachine) -> Unit,
    onShowComment: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    fun refresh(showIndicator: Boolean) {
        scope.launch {
            if (showIndicator) refreshing = true
            onRefresh()
            refreshing = false
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { refresh(true) },
        modifier = Modifier.fillMaxSize(),
    ) {
        // タブレットで横に間延びしないよう、幅に上限を付けて中央に寄せる（旧 Web 版の max-w と同じ考え方）
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            ) {
                Spacer(Modifier.height(4.dp))

                when {
                    store.loading && store.machines.isEmpty() -> Box(Modifier.fillMaxWidth().height(200.dp)) { LoadingView() }
                    store.error != null && store.machines.isEmpty() ->
                        Box(Modifier.fillMaxWidth().height(240.dp)) {
                            ErrorRetryView(store.error ?: "") { refresh(false) }
                        }
                    else -> FloorPlan(store, store.room, now, onSelect, onShowComment)
                }
            }
        }
    }
}

/** 男子 / 女子 のタブ（`UnderlineTabs` に渡すための選択肢） */
private enum class RoomTab(val room: LaundryMachine.Room) : SegmentOption {
    men(LaundryMachine.Room.men),
    women(LaundryMachine.Room.women);

    override val label: String get() = room.label

    companion object {
        fun of(room: LaundryMachine.Room): RoomTab = entries.first { it.room == room }
    }
}

/** 左の壁の並び（入口から見て）。true は右寄せ（洗濯機 S）、false は左寄せ（乾燥機） */
private val LEFT_WALL: List<Pair<String, Boolean>> = listOf(
    "washer-s1" to true,
    "dryer-1" to false,
    "washer-s2" to true,
    "dryer-2" to false,
    "washer-s3" to true,
    "dryer-3" to false,
    "washer-s4" to true,
    "dryer-4" to false,
    "washer-s5" to true,
)

/** 右の壁の並び */
private val RIGHT_WALL: List<String> = listOf(
    "washer-a1", "washer-a2", "washer-a3", "washer-a4",
    "washer-s6", "washer-s7", "washer-s8", "washer-s9",
)

/** 実際のランドリーと同じ並びの見取り図。左の壁・通路・右の壁、下に入口 */
@Composable
private fun FloorPlan(
    store: LaundryStore,
    room: LaundryMachine.Room,
    now: Date,
    onSelect: (LaundryMachine) -> Unit,
    onShowComment: (String) -> Unit,
) {
    val byId = store.machines.associateBy { it.id }
    val prefix = "${room.name}-"
    val palette = laundryPalette()

    Column(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, Theme.cardShape)
            .clip(Theme.cardShape)
            .background(Theme.card)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
    ) {
        // 通路の線を左右の壁と同じ高さまで伸ばすため、行の高さを中身の高さに合わせる
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // 左の壁
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((suffix, alignEnd) in LEFT_WALL) {
                    val machine = byId[prefix + suffix] ?: continue
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart) {
                        MachineCell(machine, now, Modifier.fillMaxWidth(0.85f), onSelect, onShowComment)
                    }
                }
            }

            // 通路
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(32.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
            ) {
                Box(Modifier.weight(1f).width(1.dp).background(palette.line))
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 8.dp)) {
                    for (ch in "通路") {
                        Text(ch.toString(), fontSize = 9.sp, color = palette.faintText, lineHeight = 12.sp)
                    }
                }
                Box(Modifier.weight(1f).width(1.dp).background(palette.line))
            }

            // 右の壁
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (suffix in RIGHT_WALL) {
                    val machine = byId[prefix + suffix] ?: continue
                    MachineCell(machine, now, Modifier.fillMaxWidth(), onSelect, onShowComment)
                }
            }
        }

        // 入口
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            Box(Modifier.width(48.dp).height(1.dp).background(palette.doorLine))
            Text("入口", fontSize = 10.sp, color = palette.faintText, modifier = Modifier.padding(horizontal = 8.dp))
            Box(Modifier.width(48.dp).height(1.dp).background(palette.doorLine))
        }
    }
}

@Composable
private fun MachineCell(
    machine: LaundryMachine,
    now: Date,
    modifier: Modifier,
    onSelect: (LaundryMachine) -> Unit,
    onShowComment: (String) -> Unit,
) {
    val status = machine.effectiveStatus(now)
    val palette = laundryPalette()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.cellBackground(status))
            .clickable { onSelect(machine) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        StatusIcon(status)
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(
                machine.floorLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Theme.textPrimary,
                lineHeight = 13.sp,
            )
            val remaining = machine.remainingMinutes(now)
            Text(
                if (status == Status.active && remaining != null) "残り ${remaining}分" else statusLabel(status),
                fontSize = 10.sp,
                fontWeight = if (status == Status.active) FontWeight.Medium else FontWeight.Normal,
                color = statusTextColor(status),
                lineHeight = 13.sp,
            )
        }
        val comment = machine.comment
        if (comment != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onShowComment(comment) },
            ) {
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "コメントを見る",
                    tint = Theme.textTertiary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** 状態のアイコン（旧 Web 版と同じ: 空き=再生・使用中=回る弧・完了=チェック・使用不可=禁止・エラー=警告） */
@Composable
private fun StatusIcon(status: Status) {
    val size = 32.dp
    when (status) {
        Status.available -> Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Gray200, CircleShape),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Gray400, modifier = Modifier.size(16.dp))
        }

        Status.active -> {
            val rotation by rememberInfiniteTransition(label = "laundry-active").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
                label = "rotation",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(size).clip(CircleShape).background(Blue400),
            ) {
                Canvas(Modifier.size(14.dp).rotate(rotation)) {
                    val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    // 外側と内側の 2 本の弧（旧 Web 版の回るアイコン）
                    drawArc(Color.White, -90f, 90f, useCenter = false, style = stroke)
                    val inset = this.size.width * 0.2f
                    drawArc(
                        Color.White,
                        -90f,
                        90f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(this.size.width - inset * 2, this.size.height - inset * 2),
                        style = stroke,
                    )
                }
            }
        }

        Status.finished -> FilledStatusIcon(Green500, Icons.Filled.Check)
        Status.outOfOrder -> FilledStatusIcon(Red500, Icons.Filled.Block)
        Status.error -> FilledStatusIcon(Amber400, Icons.Filled.Warning)
    }
}

@Composable
private fun FilledStatusIcon(color: Color, icon: ImageVector) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp).clip(CircleShape).background(color)) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

private fun statusLabel(status: Status): String = when (status) {
    Status.available -> "空き"
    Status.active -> "使用中"
    Status.finished -> "完了"
    Status.error -> "エラー"
    Status.outOfOrder -> "使用不可"
}

@Composable
private fun statusTextColor(status: Status): Color = when (status) {
    Status.available -> Theme.textTertiary
    Status.active -> Blue500
    Status.finished -> Green500
    Status.error -> Amber500
    Status.outOfOrder -> Red500
}

// 旧 Web 版（Tailwind）の色
private val Gray200 = Color(0xFFE5E7EB)
private val Gray400 = Color(0xFF9CA3AF)
private val Blue400 = Color(0xFF60A5FA)
private val Blue500 = Color(0xFF3B82F6)
private val Green500 = Color(0xFF22C55E)
private val Amber400 = Color(0xFFFBBF24)
private val Amber500 = Color(0xFFF59E0B)
private val Red500 = Color(0xFFEF4444)

/** ライト / ダークで変わる色。ダークでは淡い地色の代わりに状態の色を薄く重ねる */
private class LaundryPalette(val dark: Boolean) {
    val toggleTrack = if (dark) Color(0xFF2C2C2E) else Color(0xFFF3F4F6)
    val line = if (dark) Color(0xFF3A3A3C) else Color(0xFFF3F4F6)
    val doorLine = if (dark) Color(0xFF48484A) else Color(0xFFD1D5DB)
    val faintText = if (dark) Color(0xFF8E8E93) else Color(0xFFD1D5DB)
    val popupButton = if (dark) Color(0xFF2C2C2E) else Color(0xFFF9FAFB)

    fun cellBackground(status: Status): Color = if (dark) {
        when (status) {
            Status.available -> Color(0xFF2C2C2E)
            Status.active -> Blue500.copy(alpha = 0.18f)
            Status.finished -> Green500.copy(alpha = 0.18f)
            Status.error -> Amber500.copy(alpha = 0.18f)
            Status.outOfOrder -> Red500.copy(alpha = 0.18f)
        }
    } else {
        when (status) {
            Status.available -> Color(0xFFF9FAFB)
            Status.active -> Color(0xFFEFF6FF)
            Status.finished -> Color(0xFFF0FDF4)
            Status.error -> Color(0xFFFFFBEB)
            Status.outOfOrder -> Color(0xFFFEF2F2)
        }
    }
}

@Composable
private fun laundryPalette(): LaundryPalette {
    val dark = isSystemInDarkTheme()
    return remember(dark) { LaundryPalette(dark) }
}

private enum class SheetView { main, comment, status, confirmPickup }

/** 機械を押したときのシート（旧 Web 版の MachinePopup と同じ構成） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MachineSheet(store: LaundryStore, machine: LaundryMachine, now: Date, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val status = machine.effectiveStatus(now)
    val palette = laundryPalette()
    var view by remember(machine.id) {
        mutableStateOf(if (status == Status.finished) SheetView.confirmPickup else SheetView.main)
    }
    var comment by remember(machine.id) { mutableStateOf(machine.comment ?: "") }
    var busy by remember { mutableStateOf(false) }

    fun run(success: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
                toast.show(success)
                onDismiss()
            } catch (e: Exception) {
                toast.show(e.message ?: "うまくいきませんでした")
                // ほかの人が先に操作した場合など、最新の状態に読み直す
                store.load()
            } finally {
                busy = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Theme.card,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp),
        ) {
            // 見出し: 名前・id・閉じる
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(machine.floorLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
                    Text(machine.id, fontSize = 12.sp, color = Theme.textTertiary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "閉じる", tint = Theme.textTertiary)
                }
            }

            when (view) {
                SheetView.main -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (status) {
                        Status.available -> PopupButton("開始（${machine.kind.durationMinutes}分）", palette) {
                            run("開始しました。終わったら通知します") { store.start(machine) }
                        }
                        Status.active -> PopupButton("取り出した", palette) { view = SheetView.confirmPickup }
                        else -> {}
                    }
                    PopupButton(if (machine.comment != null) "コメント編集" else "コメント追加", palette) {
                        view = SheetView.comment
                    }
                    PopupButton("ステータス変更", palette) { view = SheetView.status }
                    machine.comment?.let {
                        Text(
                            it,
                            fontSize = 12.sp,
                            color = Theme.textSecondary,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.popupButton)
                                .padding(12.dp),
                        )
                    }
                }

                SheetView.comment -> Column {
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { if (it.length <= LaundryStore.COMMENT_MAX) comment = it },
                        placeholder = { Text("コメントを入力...", fontSize = 14.sp) },
                        supportingText = { Text("${comment.length}/${LaundryStore.COMMENT_MAX}", fontSize = 12.sp) },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        DialogButton("戻る", primary = false, palette, Modifier.weight(1f)) { view = SheetView.main }
                        DialogButton("保存", primary = true, palette, Modifier.weight(1f)) {
                            run(if (comment.isBlank()) "コメントを消しました" else "コメントを保存しました") {
                                store.updateComment(machine, comment)
                            }
                        }
                    }
                }

                SheetView.status -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PopupButton("エラー", palette, dot = Amber400) {
                        run("エラーにしました") { store.changeStatus(machine, LaundryStatusChange.error) }
                    }
                    PopupButton("使用不可", palette, dot = Red500) {
                        run("使用不可にしました") { store.changeStatus(machine, LaundryStatusChange.outOfOrder) }
                    }
                    PopupButton("利用可能", palette, dot = Color(0xFFD1D5DB)) {
                        run("空きに戻しました") { store.changeStatus(machine, LaundryStatusChange.available) }
                    }
                    DialogButton("戻る", primary = false, palette, Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        view = SheetView.main
                    }
                }

                SheetView.confirmPickup -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "洗濯物を取り出しましたか？",
                        fontSize = 15.sp,
                        color = Theme.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DialogButton("いいえ", primary = false, palette, Modifier.weight(1f)) {
                            if (status == Status.finished) onDismiss() else view = SheetView.main
                        }
                        DialogButton("はい", primary = true, palette, Modifier.weight(1f)) {
                            run("空きに戻しました") { store.pickUp(machine) }
                        }
                    }
                }
            }
        }
    }
}

/** シートのメニューの 1 行（灰色の地・左寄せ。状態の変更では左に色の点） */
@Composable
private fun PopupButton(label: String, palette: LaundryPalette, dot: Color? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.popupButton)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (dot != null) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
    }
}

/** 戻る・保存・いいえ・はい のボタン */
@Composable
private fun DialogButton(label: String, primary: Boolean, palette: LaundryPalette, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) Theme.primary else palette.toggleTrack)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) Color.White else Theme.textSecondary,
        )
    }
}
