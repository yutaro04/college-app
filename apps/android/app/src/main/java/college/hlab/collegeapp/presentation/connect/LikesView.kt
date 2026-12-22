package college.hlab.collegeapp.presentation.connect

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.LikeMatch
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.domain.ResidentRef
import college.hlab.collegeapp.presentation.directory.AttributeChip
import college.hlab.collegeapp.presentation.directory.Avatar
import college.hlab.collegeapp.presentation.directory.ResidentAvatar
import college.hlab.collegeapp.presentation.directory.ResidentDetailView
import college.hlab.collegeapp.presentation.hima.FormSheet
import college.hlab.collegeapp.presentation.hima.PresetChips
import college.hlab.collegeapp.presentation.hima.PrimaryButton
import college.hlab.collegeapp.presentation.hima.RefreshableColumn
import college.hlab.collegeapp.presentation.hima.SectionCaption
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.SubcomposeAsyncImage
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.LiveDot
import college.hlab.collegeapp.presentation.shared.pressable
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 気になる（マチアプ風）。カードを右に振ると「気になる」、左で「スキップ」。
 * お互いに「気になる」したときだけマッチとして相手が分かる。
 */
@Composable
fun LikesView() {
    val stores = LocalStores.current
    val store = stores.likes
    val coffeeChat = stores.coffeeChat
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var topic by remember { mutableStateOf<String?>(null) }
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    var newMatch by remember { mutableStateOf<LikeMatch?>(null) }
    var composingTo by remember { mutableStateOf<ResidentRef?>(null) }
    var working by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { store.load() }

    fun decide(candidate: ResidentMatch, like: Boolean) {
        if (working) return
        scope.launch {
            working = true
            try {
                dragX.animateTo(if (like) 1500f else -1500f, tween(200))
                try {
                    if (like) {
                        store.like(candidate, topic)?.let { newMatch = it }
                    } else {
                        store.pass(candidate)
                    }
                } catch (e: Exception) {
                    toast.show(e.message ?: "失敗しました")
                }
                topic = null
                dragX.snapTo(0f)
                dragY.snapTo(0f)
            } finally {
                working = false
            }
        }
    }

    val error = store.error
    when {
        store.loading -> LoadingView()
        error != null && store.candidates.isEmpty() && store.matches.isEmpty() ->
            ErrorRetryView(error) { scope.launch { store.load() } }
        else -> RefreshableColumn(onRefresh = { store.load() }, spacing = 16.dp) {
            Spacer(Modifier.size(4.dp))
            if (store.receivedCount > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiveDot()
                    Text(
                        "${store.receivedCount}人があなたを「気になる」しています。お互いに気になるとマッチします",
                        fontSize = 13.sp,
                        color = DS.text,
                    )
                }
            }

            val candidate = store.candidates.firstOrNull()
            if (candidate != null) {
                key(candidate.id) {
                    CandidateCard(
                        candidate = candidate,
                        topic = topic,
                        onTopic = { topic = if (topic == it) null else it },
                        dragX = dragX.value,
                        dragY = dragY.value,
                        onDrag = { dx, dy ->
                            scope.launch {
                                dragX.snapTo(dragX.value + dx)
                                dragY.snapTo(dragY.value + dy)
                            }
                        },
                        onDragEnd = {
                            when {
                                dragX.value > 300f -> decide(candidate, true)
                                dragX.value < -300f -> decide(candidate, false)
                                else -> scope.launch {
                                    launch { dragX.animateTo(0f, spring()) }
                                    dragY.animateTo(0f, spring())
                                }
                            }
                        },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(40.dp, Alignment.CenterHorizontally)) {
                    CircleActionButton(Icons.Default.Close, DS.textSecondary, "スキップ", enabled = !working) { decide(candidate, false) }
                    CircleActionButton(Icons.Default.Favorite, DS.accent, "気になる", enabled = !working) { decide(candidate, true) }
                }
            } else {
                EmptyState(Icons.Outlined.Verified, "いまいる全員をチェックしました")
            }

            if (store.matches.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionCaption("マッチした人")
                    Spacer(Modifier.weight(1f))
                    Text("${store.matches.size}人", fontSize = 12.sp, color = DS.textMuted)
                }
                // 顔の格子（3 列）
                store.matches.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { match ->
                            MatchTile(match, canInvite = coffeeChat.pendingRequest(match.resident.id) == null, modifier = Modifier.weight(1f)) {
                                composingTo = match.resident
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    newMatch?.let { match ->
        MatchedSheet(
            match = match,
            onDismiss = { newMatch = null },
            onInvite = {
                newMatch = null
                // 閉じるアニメーションが終わる前に次のシートを出すと表示が乱れるので少し待つ
                scope.launch {
                    delay(450)
                    composingTo = match.resident
                }
            },
        )
    }
    composingTo?.let { recipient ->
        LikesCoffeeChatComposeSheet(recipient, onDismiss = { composingTo = null }) { message ->
            try {
                coffeeChat.send(recipient.id, message)
                toast.show("コーヒーチャットを申請しました")
                true
            } catch (e: Exception) {
                toast.show(e.message ?: "失敗しました")
                false
            }
        }
    }
}

// MARK: - カード

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateCard(
    candidate: ResidentMatch,
    topic: String?,
    onTopic: (String) -> Unit,
    dragX: Float,
    dragY: Float,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val resident = candidate.resident
    val shared = candidate.sharedAttributes.toSet()
    Box(
        Modifier
            .offset { IntOffset(dragX.roundToInt(), (dragY * 0.2f).roundToInt()) }
            .graphicsLayer { rotationZ = dragX / 60f }
            .pointerInput(candidate.id) {
                detectDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, amount ->
                    change.consume()
                    onDrag(amount.x, amount.y)
                }
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(DS.background)
                .border(0.5.dp, DS.hairline, RoundedCornerShape(16.dp)),
        ) {
            // 写真が主役。名前は写真の下の黒い下地に載せる
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f)) {
                FacePhoto(resident.id, resident.displayName, resident.avatarUrl, Modifier.matchParentSize())
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(resident.displayName, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        val line = listOfNotNull(resident.affiliation, if (shared.isNotEmpty()) "共通のタグ ${shared.size}" else null).joinToString("  ·  ")
                        if (line.isNotEmpty()) Text(line, fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                resident.bio?.let { Text(it, fontSize = 15.sp, color = DS.text, lineHeight = 22.sp) }
                Text("どこが気になるか選ぶと、マッチしたときに相手に伝わります", fontSize = 12.sp, color = DS.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    resident.attributes.forEach { attribute ->
                        Box(Modifier.clickable { onTopic(attribute.value) }) {
                            AttributeChip(attribute, highlighted = topic == attribute.value)
                            if (attribute in shared && topic != attribute.value) {
                                Box(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)) { LiveDot(size = 6.dp) }
                            }
                        }
                    }
                }
            }
        }
        if (abs(dragX) > 100f) {
            val liking = dragX > 0
            val color = if (liking) DS.accent else Color.White
            Text(
                if (liking) "気になる" else "スキップ",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .rotate(-12f)
                    .border(2.dp, color, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun CircleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: androidx.compose.ui.graphics.Color,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(DS.background)
            .border(0.5.dp, DS.hairline, CircleShape)
            .pressable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = color, modifier = Modifier.size(28.dp))
    }
}

// MARK: - マッチ

/** 写真を枠いっぱいに出す。写真がなければ一段上の面に大きな頭文字 */
@Composable
private fun FacePhoto(id: String, name: String, url: String?, modifier: Modifier) {
    val fallback = @Composable {
        Box(modifier.background(DS.raised), contentAlignment = Alignment.Center) {
            Text(name.take(1), fontSize = 64.sp, fontWeight = FontWeight.SemiBold, color = DS.textSecondary)
        }
    }
    if (url.isNullOrEmpty()) {
        fallback()
    } else {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            loading = { fallback() },
            error = { fallback() },
        )
    }
}

/** マッチした人の顔のマス（タップでプロフィール。右下にコヒチャのボタン） */
@Composable
private fun MatchTile(match: LikeMatch, canInvite: Boolean, modifier: Modifier, onInvite: () -> Unit) {
    val navigator = LocalNavigator.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .pressable { navigator.push { ResidentDetailView(residentId = match.resident.id) } },
        ) {
            FacePhoto(match.resident.id, match.resident.displayName, match.resident.avatarUrl, Modifier.matchParentSize())
            if (canInvite) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(DS.accent)
                        .clickable(onClick = onInvite),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Coffee, contentDescription = "コーヒーチャットに誘う", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
        Text(match.resident.displayName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DS.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        (match.theirTopic ?: match.myTopic)?.let { Text("「$it」", fontSize = 12.sp, color = DS.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchedSheet(match: LikeMatch, onDismiss: () -> Unit, onInvite: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = DS.background) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("マッチしました", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
            match.resident.Avatar(88.dp)
            Text(
                "${match.resident.displayName}さんも、あなたのことが気になっています",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            match.theirTopic?.let { Text("気になっているところ:「$it」", fontSize = 13.sp, color = DS.textSecondary) }
            PrimaryButton("コーヒーチャットに誘う", onInvite)
            TextButton(onClick = onDismiss) { Text("あとで", fontSize = 15.sp, color = DS.textSecondary) }
        }
    }
}

/**
 * コーヒーチャットの申請（iOS の CoffeeChatComposeSheet と同じ内容）。
 * 図鑑の個人ページ側のシートとは別に持っている（交流タブだけで完結させるため）
 */
@Composable
private fun LikesCoffeeChatComposeSheet(recipient: ResidentRef, onDismiss: () -> Unit, onSend: suspend (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val presets = listOf("お茶しながらお話ししませんか", "研究や仕事の話を聞かせてください", "共通の趣味の話をしましょう")

    FormSheet(title = "コーヒーチャット", onDismiss = onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            recipient.Avatar(44.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${recipient.displayName}さんに", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
                Text("1on1 のコーヒーチャットを申請します", fontSize = 13.sp, color = DS.textSecondary)
            }
        }
        OutlinedTextField(
            message,
            { message = it },
            placeholder = { Text("ひとことメッセージ（任意）") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        PresetChips(presets) { message = it }
        Text("日程や場所は、承諾されたあと直接やり取りして決めてください。", fontSize = 12.sp, color = DS.textMuted)
        Spacer(Modifier.width(1.dp))
        PrimaryButton(if (sending) "送信中..." else "申請する", {
            scope.launch {
                sending = true
                if (onSend(message)) onDismiss()
                sending = false
            }
        }, enabled = !sending)
    }
}
