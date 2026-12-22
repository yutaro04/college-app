package college.hlab.collegeapp.presentation.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.PenPalLetter
import college.hlab.collegeapp.domain.PenPalThread
import college.hlab.collegeapp.presentation.hima.FormSection
import college.hlab.collegeapp.presentation.hima.FormSheet
import college.hlab.collegeapp.presentation.hima.PrimaryButton
import college.hlab.collegeapp.presentation.hima.RefreshableColumn
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Edit
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.LiveDot
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.shared.TopBarIcon
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.presentation.theme.colorFromHex
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.launch

/** 便箋の色 */

/** 匿名文通。相手はランダムに選ばれ、お互いペンネームしか分からない */
@Composable
fun PenPalListView() {
    val store = LocalStores.current.penPal
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var writing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { store.load() }

    val error = store.error
    when {
        store.loading -> LoadingView()
        error != null && store.threads.isEmpty() -> ErrorRetryView(error) { scope.launch { store.load() } }
        else -> RefreshableColumn(onRefresh = { store.load() }, spacing = 0.dp, horizontalPadding = 0.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "手紙はカレッジの誰かにランダムで届きます。お互いペンネームだけで、名前は明かされません",
                    fontSize = 13.sp,
                    color = DS.textSecondary,
                    lineHeight = 18.sp,
                )
                PrimaryButton("手紙を書く", Icons.Outlined.Edit, { writing = true })
            }
            Hairline()
            if (store.threads.isEmpty()) EmptyState(Icons.Outlined.Drafts, "まだ文通はありません")
            store.threads.forEach { thread ->
                Box(Modifier.clickable { navigator.push { PenPalThreadView(thread.id) } }) {
                    ThreadRow(thread)
                }
            }
        }
    }

    if (writing) {
        LetterComposeSheet(
            title = "誰かに手紙を出す",
            note = "カレッジの誰か 1 人にランダムで届きます。あなたの名前は相手に伝わりません。",
            onDismiss = { writing = false },
        ) { body -> store.start(body) }
    }
}

/** DM の一覧の 1 行（ペンネームの頭文字のアバター、最後の 1 行、時刻、未読はクリムゾンの丸） */
@Composable
private fun ThreadRow(thread: PenPalThread) {
    val unread = thread.unreadCount > 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(DS.raised), contentAlignment = Alignment.Center) {
            Text(thread.partnerAlias.take(1), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = DS.textSecondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(thread.partnerAlias, fontSize = 15.sp, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, color = DS.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (thread.closedAt != null) Text("終了", fontSize = 12.sp, color = DS.textMuted)
            }
            thread.lastLetter?.let { last ->
                Text(
                    (if (last.fromMe) "あなた: " else "") + last.body + "  ·  " + DateUtil.relativePast(last.createdAt),
                    fontSize = 13.sp,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (unread) DS.text else DS.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("あなたのペンネーム: ${thread.myAlias}", fontSize = 12.sp, color = DS.textMuted, maxLines = 1)
        }
        if (unread) LiveDot()
    }
}

/** 1 つの文通のやり取り */
@Composable
fun PenPalThreadView(threadId: String) {
    val store = LocalStores.current.penPal
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var letters by remember { mutableStateOf<List<PenPalLetter>>(emptyList()) }
    var replying by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    val thread = store.threads.firstOrNull { it.id == threadId }

    suspend fun load() {
        try {
            letters = store.letters(threadId)
        } catch (e: Exception) {
            toast.show(e.message ?: "読み込みに失敗しました")
        }
    }

    LaunchedEffect(threadId) { load() }

    Scaffold(
        containerColor = DS.background,
        topBar = {
            ScreenTopBar(thread?.partnerAlias ?: "文通", actions = {
                TopBarIcon(Icons.Outlined.MoreVert, "メニュー") { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("文通を終える") },
                        leadingIcon = { Icon(Icons.Outlined.HighlightOff, contentDescription = null) },
                        enabled = thread?.closedAt == null,
                        onClick = {
                            menuOpen = false
                            confirmClose = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("運営に通報する", color = Color.Red) },
                        leadingIcon = { Icon(Icons.Outlined.Report, contentDescription = null, tint = Color.Red) },
                        onClick = {
                            menuOpen = false
                            reporting = true
                        },
                    )
                }
            })
        },
        bottomBar = {
            if (thread?.closedAt == null) {
                PrimaryButton(
                    "返事を書く",
                    Icons.Default.Edit,
                    { replying = true },
                    Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            RefreshableColumn(onRefresh = { load() }, spacing = 8.dp) {
                Box(Modifier.padding(top = 12.dp))
                letters.forEach { letter ->
                    LetterCard(letter, if (letter.fromMe) (thread?.myAlias ?: "") else (thread?.partnerAlias ?: ""))
                }
                if (thread?.closedAt != null) {
                    StatusNote("この文通は終了しました")
                } else if (letters.lastOrNull()?.fromMe == true) {
                    StatusNote("返事を待っています")
                }
            }
        }
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("文通を終えますか") },
            text = { Text("相手にはもう手紙が届かなくなります") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClose = false
                    scope.launch {
                        try {
                            store.close(threadId)
                            toast.show("文通を終えました")
                        } catch (e: Exception) {
                            toast.show(e.message ?: "失敗しました")
                        }
                    }
                }) { Text("終える", color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("キャンセル") } },
        )
    }
    if (replying) {
        LetterComposeSheet(title = "${thread?.partnerAlias ?: ""}さんへ", note = null, onDismiss = { replying = false }) { body ->
            val sent = store.send(threadId, body)
            letters = letters + sent
        }
    }
    if (reporting) {
        ReportSheet(onDismiss = { reporting = false }) { reason -> store.report(threadId, reason) }
    }
}

@Composable
private fun StatusNote(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        color = DS.textMuted,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}

/** 手紙の吹き出し（自分 = アクセントの塗り・白文字、相手 = 一段上の面） */
@Composable
private fun LetterCard(letter: PenPalLetter, alias: String) {
    val mine = letter.fromMe
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (mine) 18.dp else 4.dp,
        bottomEnd = if (mine) 4.dp else 18.dp,
    )
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (mine) "あなた（$alias）" else alias,
            fontSize = 12.sp,
            color = DS.textMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            letter.body,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = if (mine) Color.White else DS.text,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(if (mine) DS.accent else DS.raised)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        Text(DateUtil.shortDateTime(letter.createdAt), fontSize = 12.sp, color = DS.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** 手紙を書くシート（新規・返事 共通） */
@Composable
private fun LetterComposeSheet(title: String, note: String?, onDismiss: () -> Unit, onSend: suspend (String) -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    FormSheet(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = if (sending) "送信中" else "送る",
        confirmEnabled = !sending && text.isNotBlank(),
        onConfirm = {
            scope.launch {
                sending = true
                try {
                    onSend(text.trim())
                    toast.show("手紙を送りました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "送信に失敗しました")
                } finally {
                    sending = false
                }
            }
        },
    ) {
        if (note != null) Text(note, fontSize = 13.sp, color = DS.textSecondary)
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = TextStyle(fontSize = 15.sp, color = DS.text, lineHeight = 22.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(DS.accent),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp)
                .background(DS.raised, RoundedCornerShape(10.dp))
                .padding(12.dp),
        )
        Text("個人が特定できる情報（部屋番号・連絡先など）は書かないようにしましょう", fontSize = 12.sp, color = DS.textMuted)
    }
}

@Composable
private fun ReportSheet(onDismiss: () -> Unit, onReport: suspend (String) -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }

    FormSheet(
        title = "運営に通報",
        onDismiss = onDismiss,
        confirmLabel = "通報する",
        onConfirm = {
            scope.launch {
                try {
                    onReport(reason)
                    toast.show("通報しました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "通報に失敗しました")
                }
            }
        },
    ) {
        FormSection(footer = "運営が内容を確認します。相手にあなたが通報したことは伝わりません。") {
            OutlinedTextField(
                reason,
                { reason = it },
                placeholder = { Text("どんなことがありましたか（任意）") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
