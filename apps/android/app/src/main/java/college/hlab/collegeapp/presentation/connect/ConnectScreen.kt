package college.hlab.collegeapp.presentation.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.CoffeeChatRequest
import college.hlab.collegeapp.infrastructure.network.CoffeeChatBox
import college.hlab.collegeapp.presentation.directory.Avatar
import college.hlab.collegeapp.presentation.directory.DirectoryFilterButton
import college.hlab.collegeapp.presentation.directory.DirectoryPeopleView
import college.hlab.collegeapp.presentation.directory.InviteWishesListView
import college.hlab.collegeapp.presentation.directory.RecommendationsListView
import college.hlab.collegeapp.presentation.directory.ResidentDetailView
import college.hlab.collegeapp.presentation.hima.PrimaryButton
import college.hlab.collegeapp.presentation.hima.RefreshableColumn
import college.hlab.collegeapp.presentation.hima.SecondaryButton
import college.hlab.collegeapp.presentation.login.LoginView
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.LiveDot
import college.hlab.collegeapp.presentation.shared.PostBody
import college.hlab.collegeapp.presentation.shared.PostCaption
import college.hlab.collegeapp.presentation.shared.PostRow
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.shared.TagChip
import college.hlab.collegeapp.presentation.shared.UnderlineTabs
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.shared.SegmentOption
import college.hlab.collegeapp.presentation.shared.initialSegment
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.presentation.theme.colorFromHex
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.launch

/**
 * 交流タブ。図鑑（みんな）/ コーヒーチャット / 気になる / 匿名文通 / おすすめ店 / 誘って。
 * 6 つあるので、上部は横にスクロールする文字のタブ（`UnderlineTabs`）
 */
enum class ConnectMode(override val label: String) : SegmentOption {
    directory("図鑑"),
    coffeeChat("コヒチャ"),
    likes("気になる"),
    penPal("文通"),
    recommendations("おすすめ店"),
    wishes("誘って"),
}

/** 通知を開いたときなどに、交流タブのどのセグメントを開くか（`RootView` が入れ、`ConnectScreen` が受け取る） */
object ConnectNavigation {
    var pending by mutableStateOf<ConnectMode?>(null)
}

@Composable
fun ConnectScreen() {
    val auth = AuthStore.shared
    val stores = LocalStores.current
    var mode by rememberSaveable { mutableStateOf(initialSegment(ConnectMode.directory)) }

    LaunchedEffect(ConnectNavigation.pending) {
        ConnectNavigation.pending?.let { mode = it }
        ConnectNavigation.pending = null
    }

    Scaffold(
        containerColor = DS.background,
        topBar = {
            ScreenTopBar("交流", actions = {
                if (auth.isSignedIn && mode == ConnectMode.directory) DirectoryFilterButton()
            })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!auth.isSignedIn) {
                LoginView()
                return@Column
            }
            UnderlineTabs(ConnectMode.entries, mode, { mode = it }) { option ->
                when (option) {
                    ConnectMode.coffeeChat -> stores.coffeeChat.pendingReceivedCount
                    ConnectMode.penPal -> stores.penPal.unreadCount
                    else -> 0
                }
            }
            when (mode) {
                ConnectMode.directory -> DirectoryPeopleView()
                ConnectMode.coffeeChat -> CoffeeChatListView()
                ConnectMode.likes -> LikesView()
                ConnectMode.penPal -> PenPalListView()
                ConnectMode.recommendations -> RecommendationsListView()
                ConnectMode.wishes -> InviteWishesListView()
            }
        }
    }
}

/** コーヒーチャット申請の受信箱 / 送信箱 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoffeeChatListView() {
    val auth = AuthStore.shared
    val store = LocalStores.current.coffeeChat
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var box by rememberSaveable { mutableStateOf(CoffeeChatBox.received) }

    LaunchedEffect(Unit) { store.load() }

    suspend fun respond(request: CoffeeChatRequest, action: CoffeeChatRequest.Action) {
        try {
            store.respond(request, action)
            toast.show(
                when (action) {
                    CoffeeChatRequest.Action.accept -> "承諾しました。日程を相談しましょう"
                    CoffeeChatRequest.Action.decline -> "今回は見送りました"
                    CoffeeChatRequest.Action.cancel -> "申請を取り消しました"
                },
            )
        } catch (e: Exception) {
            toast.show(e.message ?: "失敗しました")
        }
    }

    val error = store.error
    when {
        store.loading -> LoadingView()
        error != null && store.received.isEmpty() && store.sent.isEmpty() ->
            ErrorRetryView(error) { scope.launch { store.load() } }
        else -> {
            val requests = if (box == CoffeeChatBox.received) store.received else store.sent
            RefreshableColumn(onRefresh = { store.load() }, spacing = 0.dp, horizontalPadding = 0.dp) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pending = store.pendingReceivedCount
                    TagChip(if (pending > 0) "受け取った $pending" else "受け取った", selected = box == CoffeeChatBox.received, onClick = { box = CoffeeChatBox.received })
                    TagChip("送った", selected = box == CoffeeChatBox.sent, onClick = { box = CoffeeChatBox.sent })
                }
                Hairline()
                if (requests.isEmpty()) {
                    EmptyState(
                        Icons.Outlined.Coffee,
                        if (box == CoffeeChatBox.received) "まだ申請は届いていません" else "図鑑から気になる人を誘ってみましょう",
                    )
                } else {
                    requests.forEach { request ->
                        RequestCard(request, auth.user?.id ?: "") { action -> respond(request, action) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestCard(request: CoffeeChatRequest, myId: String, onAction: suspend (CoffeeChatRequest.Action) -> Unit) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    val counterpart = request.counterpart(myId)
    val isReceived = request.recipientId == myId

    fun run(action: CoffeeChatRequest.Action) {
        scope.launch {
            working = true
            onAction(action)
            working = false
        }
    }

    PostRow(
        name = counterpart.displayName,
        meta = DateUtil.relativePast(request.createdAt),
        avatar = { counterpart.Avatar(it) },
        onClick = { navigator.push { ResidentDetailView(residentId = counterpart.id) } },
        trailing = { StatusBadge(request.status) },
    ) {
        PostCaption(if (isReceived) "コヒチャの申請が届きました" else "コヒチャを申請しました")
        PostBody(request.message.orEmpty())
        if (request.status == CoffeeChatRequest.Status.pending) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isReceived) {
                    PrimaryButton({ run(CoffeeChatRequest.Action.accept) }, Modifier.weight(1f), enabled = !working, height = 36.dp) {
                        Text("承諾する", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                    SecondaryButton("見送る", { run(CoffeeChatRequest.Action.decline) }, Modifier.weight(1f), enabled = !working)
                } else {
                    SecondaryButton("申請を取り消す", { run(CoffeeChatRequest.Action.cancel) }, Modifier.weight(1f), enabled = !working)
                }
            }
        } else if (request.status == CoffeeChatRequest.Status.accepted) {
            PostCaption("日程や場所は直接やり取りして決めてください")
        }
    }
}

@Composable
private fun StatusBadge(status: CoffeeChatRequest.Status) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // 返事待ちは「いま」の丸。ほかは文字だけ
        if (status == CoffeeChatRequest.Status.pending) LiveDot()
        Text(status.label, fontSize = 12.sp, color = if (status == CoffeeChatRequest.Status.accepted) DS.text else DS.textMuted)
    }
}
