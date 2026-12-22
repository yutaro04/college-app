package college.hlab.collegeapp.presentation.directory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.InviteWish
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.infrastructure.network.NewRecommendation
import college.hlab.collegeapp.presentation.hima.CapsuleButton
import college.hlab.collegeapp.presentation.hima.EmptyMessage
import college.hlab.collegeapp.presentation.hima.FormSection
import college.hlab.collegeapp.presentation.hima.FormSheet
import college.hlab.collegeapp.presentation.hima.PresetChips
import college.hlab.collegeapp.presentation.hima.PrimaryButton
import college.hlab.collegeapp.presentation.hima.RefreshableColumn
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import androidx.compose.material.icons.outlined.Storefront
import college.hlab.collegeapp.presentation.hima.SecondaryButton
import college.hlab.collegeapp.presentation.shared.CountBadge
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.PostAction
import college.hlab.collegeapp.presentation.shared.PostBody
import college.hlab.collegeapp.presentation.shared.PostCaption
import college.hlab.collegeapp.presentation.shared.PostRow
import college.hlab.collegeapp.presentation.shared.SectionHeader
import college.hlab.collegeapp.presentation.shared.TagChip
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.launch

/** ジャンルのアイコン（iOS の Genre.icon） */
val Recommendation.Genre.icon: ImageVector
    get() = when (this) {
        Recommendation.Genre.cafe -> Icons.Default.Coffee
        Recommendation.Genre.restaurant -> Icons.Default.Restaurant
        Recommendation.Genre.bar -> Icons.Default.LocalBar
        Recommendation.Genre.shop -> Icons.Default.ShoppingBag
        Recommendation.Genre.other -> Icons.Default.Place
    }

// MARK: - おすすめの店

/** みんなのおすすめの店 */
@Composable
fun RecommendationsListView() {
    val store = LocalStores.current.recommendations
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { store.load() }

    RefreshableColumn(onRefresh = { store.load() }, spacing = 0.dp, horizontalPadding = 0.dp) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TagChip("すべて", selected = store.genre == null, onClick = { store.genre = null; scope.launch { store.load() } })
            Recommendation.Genre.entries.forEach { g ->
                TagChip(g.label, selected = store.genre == g, leading = g.icon, onClick = { store.genre = g; scope.launch { store.load() } })
            }
        }
        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            SecondaryButton("おすすめの店を教える", { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        }
        Hairline()

        if (store.all.isEmpty() && !store.loading) EmptyState(Icons.Outlined.Storefront, "まだおすすめがありません")

        store.all.forEach { RecommendationCard(it, showsPoster = true) }
    }

    if (adding) AddRecommendationSheet(onDismiss = { adding = false })
}

/** おすすめの店の行。`showsPoster` なら投稿の行（投稿者のアバター）、そうでなければジャンルのアイコンの行 */
@Composable
fun RecommendationCard(
    recommendation: Recommendation,
    showsPoster: Boolean = false,
    onDelete: (() -> Unit)? = null,
) {
    val navigator = LocalNavigator.current
    val uriHandler = LocalUriHandler.current
    PostRow(
        name = if (showsPoster) recommendation.resident.displayName else recommendation.name,
        meta = listOfNotNull(recommendation.genre.label, recommendation.area).joinToString(" · "),
        avatar = { size ->
            if (showsPoster) {
                Box(Modifier.clickable { navigator.push { ResidentDetailView(residentId = recommendation.resident.id) } }) {
                    recommendation.resident.Avatar(size)
                }
            } else {
                Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(DS.raised), contentAlignment = Alignment.Center) {
                    Icon(recommendation.genre.icon, contentDescription = null, tint = DS.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        },
        trailing = onDelete?.let { delete ->
            {
                IconButton(onClick = delete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = DS.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        },
    ) {
        if (showsPoster) Text(recommendation.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
        PostBody(recommendation.comment.orEmpty())
        recommendation.url?.takeIf { it.isNotBlank() }?.let { url ->
            Row(Modifier.padding(top = 4.dp)) {
                PostAction(Icons.AutoMirrored.Outlined.OpenInNew, "リンクを開く", label = "リンクを開く") { runCatching { uriHandler.openUri(url) } }
            }
        }
    }
}

/** おすすめの店を追加する。`onAdded` は追加後に呼ぶ（図鑑プロフィール編集画面で自分の一覧を取り直す用） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddRecommendationSheet(onDismiss: () -> Unit, onAdded: (suspend () -> Unit)? = null) {
    val store = LocalStores.current.recommendations
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf(Recommendation.Genre.cafe) }
    var area by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    fun optional(s: String): String? = s.trim().ifEmpty { null }

    FormSheet(
        title = "おすすめの店",
        onDismiss = onDismiss,
        confirmLabel = "追加",
        confirmEnabled = name.isNotBlank(),
        onConfirm = {
            scope.launch {
                try {
                    store.add(NewRecommendation(name.trim(), genre, optional(area), optional(comment), optional(url)))
                    onAdded?.invoke()
                    toast.show("おすすめを追加しました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "追加に失敗しました")
                }
            }
        },
    ) {
        FormSection {
            OutlinedTextField(name, { name = it }, placeholder = { Text("店名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("ジャンル", fontSize = 13.sp, color = DS.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Recommendation.Genre.entries.forEach { g ->
                    TagChip(g.label, selected = g == genre, leading = g.icon, onClick = { genre = g })
                }
            }
            OutlinedTextField(area, { area = it }, placeholder = { Text("エリア（例: 下北沢 南口）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(comment, { comment = it }, placeholder = { Text("おすすめポイント") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                url,
                { url = it },
                placeholder = { Text("URL（任意）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// MARK: - 〇〇あったら誘って

/** 「〇〇あったら誘って」掲示板 */
@Composable
fun InviteWishesListView() {
    val auth = AuthStore.shared
    val store = LocalStores.current.inviteWishes
    val navigator = LocalNavigator.current
    var adding by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf<InviteWish?>(null) }

    LaunchedEffect(Unit) { store.load() }

    RefreshableColumn(onRefresh = { store.load() }, spacing = 0.dp, horizontalPadding = 0.dp) {
        if (store.receivedInvitations.isNotEmpty()) {
            SectionHeader("あなたへの誘い") { CountBadge(store.receivedInvitations.size) }
            store.receivedInvitations.forEach { invitation ->
                PostRow(
                    name = invitation.inviter.displayName,
                    meta = DateUtil.relativePast(invitation.createdAt),
                    avatar = { invitation.inviter.Avatar(it) },
                    onClick = { navigator.push { ResidentDetailView(residentId = invitation.inviter.id) } },
                ) {
                    PostCaption("「${invitation.wishTitle}」に誘っています")
                    PostBody(invitation.message)
                }
            }
        }

        Box(Modifier.padding(16.dp)) {
            SecondaryButton("「〇〇あったら誘って」を出す", { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Default.WavingHand)
        }
        Hairline()

        if (store.wishes.isEmpty() && !store.loading) EmptyState(Icons.Default.WavingHand, "まだ誰も出していません")
        store.wishes.forEach { wish ->
            WishCard(wish, isMine = wish.resident.id == auth.user?.id) { inviting = wish }
        }
    }

    if (adding) AddInviteWishSheet(onDismiss = { adding = false })
    inviting?.let { WishInviteSheet(it, onDismiss = { inviting = null }) }
}

@Composable
fun WishCard(wish: InviteWish, isMine: Boolean, showsOwner: Boolean = true, onInvite: () -> Unit) {
    val navigator = LocalNavigator.current
    PostRow(
        name = if (showsOwner) (if (isMine) "あなた" else wish.resident.displayName) else wish.title,
        meta = null,
        avatar = { size ->
            if (showsOwner) {
                Box(Modifier.clickable { navigator.push { ResidentDetailView(residentId = wish.resident.id) } }) { wish.resident.Avatar(size) }
            } else {
                Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(DS.raised), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.WavingHand, contentDescription = null, tint = DS.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        },
        trailing = if (!isMine) ({ CapsuleButton("誘う", onInvite) }) else null,
    ) {
        if (showsOwner) Text(wish.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
        PostCaption(wish.note.orEmpty())
    }
}

@Composable
fun AddInviteWishSheet(onDismiss: () -> Unit) {
    val store = LocalStores.current.inviteWishes
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val presets = listOf("銭湯行くなら誘って", "飲みに行くなら誘って", "映画行くなら誘って", "ご飯作るなら誘って", "散歩するなら誘って")

    FormSheet(
        title = "誘ってほしいこと",
        onDismiss = onDismiss,
        confirmLabel = "追加",
        confirmEnabled = title.isNotBlank(),
        onConfirm = {
            scope.launch {
                try {
                    store.add(title.trim(), note)
                    toast.show("追加しました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "追加に失敗しました")
                }
            }
        },
    ) {
        FormSection {
            OutlinedTextField(title, { title = it }, placeholder = { Text("例: 銭湯行くなら誘って") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, placeholder = { Text("ひとこと（任意）例: 平日の夜ならOK") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        FormSection("よく使われる例") {
            PresetChips(presets) { title = it }
        }
    }
}

@Composable
fun WishInviteSheet(wish: InviteWish, onDismiss: () -> Unit) {
    val store = LocalStores.current.inviteWishes
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    FormSheet(title = "誘う", onDismiss = onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            wish.resident.Avatar(44.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${wish.resident.displayName}さんを誘う", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
                Text("「${wish.title}」", fontSize = 12.sp, color = Theme.textSecondary)
            }
        }
        OutlinedTextField(
            message,
            { message = it },
            placeholder = { Text("いつ・どこで・何をするか") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton(if (sending) "送信中..." else "誘う", {
            scope.launch {
                sending = true
                try {
                    store.invite(wish, message)
                    toast.show("誘いを送りました")
                    onDismiss()
                } catch (e: Exception) {
                    toast.show(e.message ?: "送信に失敗しました")
                } finally {
                    sending = false
                }
            }
        }, enabled = !sending && message.isNotBlank())
    }
}
