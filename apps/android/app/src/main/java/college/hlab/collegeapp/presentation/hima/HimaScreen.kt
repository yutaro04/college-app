package college.hlab.collegeapp.presentation.hima

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.AvailabilityStore
import college.hlab.collegeapp.domain.AvailabilityEntry
import college.hlab.collegeapp.infrastructure.notifications.PushRegistrar
import college.hlab.collegeapp.presentation.login.LoginView
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import college.hlab.collegeapp.presentation.directory.ResidentAvatar
import college.hlab.collegeapp.presentation.shared.CountBadge
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.LiveDot
import college.hlab.collegeapp.presentation.shared.PostBody
import college.hlab.collegeapp.presentation.shared.PostCaption
import college.hlab.collegeapp.presentation.shared.PostRow
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.shared.SectionHeader
import college.hlab.collegeapp.presentation.shared.StoryAvatar
import college.hlab.collegeapp.presentation.shared.UnderlineTabs
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.SegmentOption
import college.hlab.collegeapp.presentation.shared.initialSegment
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import kotlinx.coroutines.launch
import java.util.Date

/** Web 版 `HimaView.tsx` + `AvailabilityView.tsx` の移植 */
enum class HimaMode(override val label: String) : SegmentOption {
    now("いまひま"),
    gather("募集"),
    free("空き時間"),
}

@Composable
fun HimaScreen() {
    val auth = AuthStore.shared
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    val store = remember { AvailabilityStore() }
    var editing by remember { mutableStateOf(false) }
    var inviteTarget by remember { mutableStateOf<AvailabilityEntry?>(null) }
    var mode by rememberSaveable { mutableStateOf(initialSegment(HimaMode.now)) }

    // 画面を出している間だけ 30 秒ごとに取り直す（離れるとコルーチンごと止まる）
    LaunchedEffect(auth.session?.user?.id) {
        store.onInviteReceived = { name, message ->
            toast.show(if (message.isEmpty()) "${name}さんが誘っています" else "${name}さん: $message")
        }
        store.start()
    }
    DisposableEffect(Unit) { onDispose { store.onInviteReceived = null } }

    Scaffold(containerColor = DS.background, topBar = { ScreenTopBar("ひま") }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!auth.isSignedIn) {
                LoginView()
                return@Column
            }
            UnderlineTabs(HimaMode.entries, mode, { mode = it })
            val error = store.error
            when {
                mode == HimaMode.gather -> GatheringListView()
                mode == HimaMode.free -> FreeSlotsView()
                store.loading -> LoadingView()
                error != null && store.entries.isEmpty() -> ErrorRetryView(error) { scope.launch { store.fetchEntries() } }
                else -> HimaNowContent(store, onEdit = { editing = true }, onInvite = { inviteTarget = it })
            }
        }
    }

    if (editing) {
        AvailabilityEditSheet(current = store.myEntry, onDismiss = { editing = false }) { message, expiresAt ->
            try {
                store.post(message, expiresAt)
                toast.show("ステータスを登録しました")
                // ここから誘いが届きうるので、このタイミングで通知許可を求める
                PushRegistrar.shared.requestPermission?.invoke()
                true
            } catch (e: Exception) {
                toast.show("登録に失敗しました")
                false
            }
        }
    }
    inviteTarget?.let { target ->
        InviteSheet(target = target, onDismiss = { inviteTarget = null }) { message ->
            try {
                store.invite(target, message)
                toast.show("誘いを送りました")
                true
            } catch (e: Exception) {
                toast.show("送信に失敗しました")
                false
            }
        }
    }
}

@Composable
private fun HimaNowContent(store: AvailabilityStore, onEdit: () -> Unit, onInvite: (AvailabilityEntry) -> Unit) {
    val auth = AuthStore.shared
    val others = store.entries.filter { it.user_id != auth.user?.id }

    RefreshableColumn(onRefresh = { store.fetchEntries() }, spacing = 0.dp, horizontalPadding = 0.dp) {
        StoryStrip(store, others, onEdit, onInvite)
        Hairline()
        MyStatusRow(store, onEdit)
        if (store.invites.isNotEmpty()) {
            SectionHeader("あなたへの誘い") { CountBadge(store.invites.size) }
            store.invites.forEach { invite ->
                PostRow(
                    name = invite.inviter_name,
                    meta = DateUtil.relativePast(invite.created_at),
                    avatar = { ResidentAvatar(invite.inviter_id, invite.inviter_name, size = it) },
                ) {
                    PostBody(invite.message.ifEmpty { "誘っています" })
                }
            }
        }
        SectionHeader("ひまな人")
        if (others.isEmpty()) {
            EmptyState(Icons.Outlined.Forum, "いまは誰もいません")
        } else {
            others.forEach { entry ->
                PostRow(
                    name = entry.display_name,
                    meta = DateUtil.relativeFuture(entry.expires_at),
                    avatar = { ResidentAvatar(entry.user_id, entry.display_name, size = it) },
                    trailing = { CapsuleButton("誘う") { onInvite(entry) } },
                ) {
                    PostBody(entry.message.ifEmpty { "ひまです" })
                    PostCaption("〜${DateUtil.shortDateTime(entry.expires_at)}", color = DS.textMuted)
                }
            }
        }
    }
}

// MARK: - ストーリー列（先頭は自分。ひま中の人はクリムゾンの輪）

@Composable
private fun StoryStrip(
    store: AvailabilityStore,
    others: List<AvailabilityEntry>,
    onEdit: () -> Unit,
    onInvite: (AvailabilityEntry) -> Unit,
) {
    val auth = AuthStore.shared
    val me = auth.profile
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            StoryAvatar(
                name = if (store.myEntry != null) "あなた" else "ひまを出す",
                ring = store.myEntry != null,
                plus = store.myEntry == null,
                onClick = onEdit,
            ) { size -> ResidentAvatar(me?.id ?: "me", me?.display_name ?: "あ", me?.avatar_url, size) }
        }
        items(others, key = { it.id }) { entry ->
            StoryAvatar(name = entry.display_name, ring = true, onClick = { onInvite(entry) }) { size ->
                ResidentAvatar(entry.user_id, entry.display_name, size = size)
            }
        }
    }
}

// MARK: - 自分のステータス

@Composable
private fun MyStatusRow(store: AvailabilityStore, onEdit: () -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val mine = store.myEntry
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mine != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveDot()
                Text("ひまを出しています", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
                Text(
                    "${DateUtil.shortDateTime(mine.expires_at)}まで",
                    fontSize = 12.sp,
                    color = DS.textMuted,
                )
            }
            Text(mine.message.ifEmpty { "ひまです" }, fontSize = 15.sp, color = DS.text)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("編集", onEdit, Modifier.weight(1f))
                SecondaryButton("取り下げる", {
                    scope.launch {
                        try {
                            store.clear()
                            toast.show("ステータスを取り下げました")
                        } catch (_: Exception) {
                            toast.show("取り下げられませんでした")
                        }
                    }
                }, Modifier.weight(1f))
            }
        } else {
            Text("いまひまなら、ひまを出すとみんなに伝わります", fontSize = 13.sp, color = DS.textSecondary)
            PrimaryButton("ひまを出す", onEdit)
        }
    }
    Hairline()
}

// MARK: - 暇を表明 / 編集

/** 成功したら true を返す（false のときはシートを閉じない） */
@Composable
fun AvailabilityEditSheet(
    current: AvailabilityEntry?,
    onDismiss: () -> Unit,
    onSubmit: suspend (String, Date) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf(current?.message ?: "") }
    var expiresAt by remember {
        mutableStateOf(current?.expires_at?.let { ISODate.parse(it) } ?: Date(System.currentTimeMillis() + 2 * 3600 * 1000))
    }
    var submitting by remember { mutableStateOf(false) }

    FormSheet(
        title = "ひまを出す",
        onDismiss = onDismiss,
        confirmLabel = if (submitting) "登録中..." else "登録",
        confirmEnabled = !submitting && expiresAt.after(Date()),
        onConfirm = {
            scope.launch {
                submitting = true
                val ok = onSubmit(message, expiresAt)
                submitting = false
                if (ok) onDismiss()
            }
        },
    ) {
        FormSection("一言") {
            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(200) },
                placeholder = { Text("例: お茶しませんか") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FormSection("有効期限") {
            DateTimeField("有効期限", expiresAt, { expiresAt = it }, minDate = Date())
        }
    }
}

// MARK: - 誘う

@Composable
fun InviteSheet(target: AvailabilityEntry, onDismiss: () -> Unit, onSubmit: suspend (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    FormSheet(
        title = "${target.display_name}さんを誘う",
        onDismiss = onDismiss,
        confirmLabel = if (submitting) "送信中..." else "送る",
        confirmEnabled = !submitting && message.isNotBlank(),
        onConfirm = {
            scope.launch {
                submitting = true
                val ok = onSubmit(message)
                submitting = false
                if (ok) onDismiss()
            }
        },
    ) {
        if (target.message.isNotEmpty()) {
            FormSection {
                Text("「${target.message}」", fontSize = 13.sp, color = DS.textSecondary)
            }
        }
        FormSection("一言") {
            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(200) },
                placeholder = { Text("例: カフェ行きませんか") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
