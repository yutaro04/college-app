package college.hlab.collegeapp.presentation.directory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.FreeSlot
import college.hlab.collegeapp.domain.InviteWish
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.domain.ResidentRef
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.freeSlots
import college.hlab.collegeapp.infrastructure.network.inviteWishes
import college.hlab.collegeapp.infrastructure.network.like
import college.hlab.collegeapp.infrastructure.network.recommendations
import college.hlab.collegeapp.presentation.hima.FreeSlotWeekView
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.hima.PrimaryButton
import college.hlab.collegeapp.presentation.hima.SecondaryButton
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.shared.SectionHeader
import college.hlab.collegeapp.presentation.shared.TagChip
import college.hlab.collegeapp.presentation.shared.TopBarTextButton
import college.hlab.collegeapp.presentation.theme.DS
import androidx.compose.ui.graphics.Color
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 図鑑の個人ページ。プロフィール・属性・コーヒーチャット申請 */
@Composable
fun ResidentDetailView(residentId: String) {
    val stores = LocalStores.current
    val directory = stores.directory
    val coffeeChat = stores.coffeeChat
    val likes = stores.likes
    val toast = LocalToast.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()

    var resident by remember { mutableStateOf<Resident?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var composing by remember { mutableStateOf(false) }
    var recommendations by remember { mutableStateOf<List<Recommendation>>(emptyList()) }
    var wishes by remember { mutableStateOf<List<InviteWish>>(emptyList()) }
    var freeSlots by remember { mutableStateOf<List<FreeSlot>>(emptyList()) }
    var inviting by remember { mutableStateOf<InviteWish?>(null) }

    val isMe = residentId == directory.me?.id

    suspend fun load() {
        error = null
        try {
            coroutineScope {
                val r = async { directory.resident(residentId) }
                val recs = async { runCatching { CollegeAPI.recommendations(residentId = residentId) }.getOrNull() }
                val ws = async { runCatching { CollegeAPI.inviteWishes(residentId = residentId) }.getOrNull() }
                val slots = async { runCatching { CollegeAPI.freeSlots(residentId = residentId) }.getOrNull() }
                resident = r.await()
                // 付随情報は取れなくても個人ページ自体は表示する
                recommendations = recs.await() ?: emptyList()
                wishes = ws.await() ?: emptyList()
                freeSlots = slots.await() ?: emptyList()
            }
        } catch (e: Exception) {
            error = e.message ?: "読み込みに失敗しました"
        }
    }

    LaunchedEffect(residentId) { load() }

    // 「気になる」を送る（相手も気になったらマッチ）
    fun sendLike() {
        scope.launch {
            try {
                val matched = CollegeAPI.like(residentId = residentId, kind = "like", topic = null)
                toast.show(
                    if (matched) "マッチしました。交流タブの「気になる」で確認できます"
                    else "「気になる」を送りました。相手も気になったらマッチします",
                )
                likes.load()
            } catch (e: Exception) {
                toast.show(e.message ?: "送れませんでした")
            }
        }
    }

    Scaffold(
        containerColor = DS.background,
        topBar = {
            ScreenTopBar(resident?.displayName ?: "", actions = {
                if (isMe) TopBarTextButton("編集") { navigator.push { MyDirectoryProfileView() } }
            })
        },
    ) { padding ->
        // 自分のページは、編集画面で変えた内容（directory.me）をすぐ出す
        val shown = if (isMe) directory.me ?: resident else resident
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                shown != null -> DetailContent(
                    resident = shown,
                    isMe = isMe,
                    wishes = wishes,
                    freeSlots = freeSlots,
                    recommendations = recommendations,
                    onCompose = { composing = true },
                    onLike = { sendLike() },
                    onInvite = { inviting = it },
                )
                error != null -> ErrorRetryView(error ?: "") { scope.launch { load() } }
                else -> LoadingView()
            }
        }
    }

    inviting?.let { wish: InviteWish -> WishInviteSheet(wish = wish, onDismiss = { inviting = null }) }

    val target = resident
    if (composing && target != null) {
        CoffeeChatComposeSheet(
            recipient = target.ref,
            onDismiss = { composing = false },
            onSend = { message ->
                try {
                    coffeeChat.send(target.id, message)
                    toast.show("コーヒーチャットを申請しました")
                    true
                } catch (e: Exception) {
                    toast.show(e.message ?: "申請に失敗しました")
                    false
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    resident: Resident,
    isMe: Boolean,
    wishes: List<InviteWish>,
    freeSlots: List<FreeSlot>,
    recommendations: List<Recommendation>,
    onCompose: () -> Unit,
    onLike: () -> Unit,
    onInvite: (InviteWish) -> Unit,
) {
    val directory = LocalStores.current.directory
    val myAttributes = directory.me?.attributes?.toSet() ?: emptySet()
    val shared = if (isMe) emptyList() else resident.attributes.filter { it in myAttributes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
    ) {
        // Instagram のプロフィール: 左にアバター 88、右に数字
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ResidentAvatar(resident.id, resident.displayName, resident.avatarUrl, 88.dp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                ProfileStat("${resident.attributes.size}", "タグ")
                ProfileStat("${recommendations.size}", "おすすめ")
                if (isMe) ProfileStat("${wishes.size}", "誘って") else ProfileStat("${shared.size}", "共通")
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(resident.displayName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
            resident.affiliation?.let { Text(it, fontSize = 13.sp, color = DS.textSecondary) }
            val bio = resident.bio
            if (!bio.isNullOrEmpty()) Text(bio, fontSize = 15.sp, color = DS.text, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
        }

        if (!isMe) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CoffeeChatButton(resident, onCompose, Modifier.weight(1f))
                SecondaryButton("気になる", onLike, Modifier.weight(1f), icon = Icons.Outlined.FavoriteBorder)
            }
        }

        if (shared.isNotEmpty()) {
            SectionHeader("あなたとの共通点")
            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { shared.forEach { AttributeChip(it, highlighted = true) } }
        }

        if (resident.attributes.isNotEmpty()) {
            SectionHeader("タグ")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                directory.categories.forEach { category ->
                    val tags = resident.attributes(category.key)
                    if (tags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CategoryLabel(category.key, category.label)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                tags.forEach { AttributeChip(it, highlighted = it in shared) }
                            }
                        }
                    }
                }
            }
        }

        if (wishes.isNotEmpty()) {
            SectionHeader("こんなことあったら誘って")
            Column {
                wishes.forEach { wish ->
                    WishCard(wish = wish, isMine = isMe, showsOwner = false, onInvite = { onInvite(wish) })
                }
            }
        }

        SectionHeader("空いている時間")
        Column(Modifier.padding(horizontal = 16.dp)) { FreeSlotWeekView(slots = freeSlots) }

        if (recommendations.isNotEmpty()) {
            SectionHeader("おすすめの店")
            Column {
                recommendations.forEach { RecommendationCard(recommendation = it) }
            }
        }
    }
}

@Composable
private fun ProfileStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
        Text(label, fontSize = 13.sp, color = DS.textSecondary)
    }
}

@Composable
private fun CoffeeChatButton(resident: Resident, onCompose: () -> Unit, modifier: Modifier = Modifier) {
    val pending = LocalStores.current.coffeeChat.pendingRequest(resident.id)
    if (pending != null) {
        SecondaryButton(
            if (pending.requesterId == resident.id) "申請が届いています" else "返事待ち",
            onClick = {},
            modifier = modifier,
            tint = DS.textSecondary,
            icon = Icons.Outlined.Schedule,
        )
    } else {
        PrimaryButton(onCompose, modifier, height = 36.dp) {
            Text("コヒチャを申し込む", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
        }
    }
}

/** iOS の PrimaryButtonStyle（塗りつぶしの横幅いっぱいのボタン） */
@Composable
internal fun DirectoryPrimaryButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (icon != null) PrimaryButton(text, icon, onClick, modifier, enabled) else PrimaryButton(text, onClick, modifier, enabled)
}

/** コーヒーチャット申請の入力シート */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CoffeeChatComposeSheet(
    recipient: ResidentRef,
    onDismiss: () -> Unit,
    /** 送信に成功したら true を返す */
    onSend: suspend (String) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val presets = listOf("お茶しながらお話ししませんか", "研究や仕事の話を聞かせてください", "共通の趣味の話をしましょう")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DS.background,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDismiss) { Text("キャンセル", fontSize = 15.sp, color = DS.text) }
            Text(
                "コーヒーチャット",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(80.dp, 1.dp))
        }
        Column(
            Modifier
                .padding(16.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                recipient.Avatar(44.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${recipient.displayName}さんに", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
                    Text("1on1 のコーヒーチャットを申請します", fontSize = 13.sp, color = DS.textSecondary)
                }
            }

            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                placeholder = { Text("ひとことメッセージ（任意）", fontSize = 15.sp) },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = DS.raised,
                    unfocusedContainerColor = DS.raised,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEach { preset -> TagChip(preset, onClick = { message = preset }) }
            }

            Text("日程や場所は、承諾されたあと直接やり取りして決めてください。", fontSize = 12.sp, color = DS.textMuted)

            DirectoryPrimaryButton(if (sending) "送信中..." else "申請する", enabled = !sending) {
                scope.launch {
                    sending = true
                    if (onSend(message)) onDismiss()
                    sending = false
                }
            }
        }
    }
}
