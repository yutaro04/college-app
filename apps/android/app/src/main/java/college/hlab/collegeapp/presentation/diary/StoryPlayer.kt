package college.hlab.collegeapp.presentation.diary

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import college.hlab.collegeapp.domain.ResidentRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** ストーリー風プレーヤーの 1 本 */
internal class StoryItem(
    val key: String,
    /** 左上のアバター（月の再生では出さない） */
    val person: ResidentRef?,
    val title: String,
    val subtitle: String,
    /** 再生する前に動画を手元に用意する（取れなければ null） */
    val load: suspend () -> File?,
    /** 自分のクリップなら消せる */
    val onDelete: (suspend () -> Unit)? = null,
)

/**
 * Instagram のストーリー風の全画面プレーヤー（DESIGN.md の「日記」）。
 * 上に進み具合の細い棒、左 1/3 をタップで前・それ以外で次、最後まで再生したら次へ。下にスワイプか戻るで閉じる
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
internal fun StoryPlayer(
    items: List<StoryItem>,
    startIndex: Int = 0,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, maxOf(0, items.lastIndex))) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var deleting by remember { mutableStateOf(false) }

    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(player) { onDispose { player.release() } }

    fun next() {
        if (index < items.lastIndex) index++ else onDismiss()
    }
    fun previous() {
        if (index > 0) index-- else player.seekTo(0)
    }

    // 最後まで再生したら次へ
    DisposableEffect(player, items.size) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) next()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(index, items.size) {
        val item = items.getOrNull(index) ?: return@LaunchedEffect onDismiss()
        loading = true
        failed = false
        progress = 0f
        player.stop()
        val file = item.load()
        loading = false
        if (file == null) {
            failed = true
            delay(1500)
            next()
            return@LaunchedEffect
        }
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
        player.playWhenReady = true
        // 次の 1 本を先に用意しておく
        items.getOrNull(index + 1)?.let { scope.launch { it.load() } }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val duration = player.duration
            if (duration > 0) progress = (player.currentPosition.toFloat() / duration).coerceIn(0f, 1f)
            delay(50)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        val item = items.getOrNull(index)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .offset { IntOffset(0, dragOffset.roundToInt()) }
                .pointerInput(items.size) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffset > 160f) onDismiss() else dragOffset = 0f
                        },
                        onDragCancel = { dragOffset = 0f },
                    ) { _, amount -> dragOffset = (dragOffset + amount).coerceAtLeast(0f) }
                }
                .pointerInput(items.size) {
                    detectTapGestures { offset ->
                        if (offset.x < size.width / 3f) previous() else next()
                    }
                },
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                modifier = Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(clipAspect),
            )
            if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center).size(32.dp))
            if (failed) {
                Text("動画を読み込めませんでした", fontSize = 13.sp, color = Color.White, modifier = Modifier.align(Alignment.Center))
            }

            Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 8.dp, vertical = 8.dp)) {
                // 進み具合の棒
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    items.forEachIndexed { i, _ ->
                        val fraction = when {
                            i < index -> 1f
                            i == index -> progress
                            else -> 0f
                        }
                        Box(Modifier.weight(1f).height(2.dp).clip(RoundedCornerShape(1.dp)).background(Color.White.copy(alpha = 0.3f))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color.White))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    item?.person?.let {
                        DiaryAvatar(it, 32.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        item?.title ?: "",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(item?.subtitle ?: "", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    item?.onDelete?.let { delete ->
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).clickable(enabled = !deleting, onClickLabel = "自分のクリップを削除") {
                                scope.launch {
                                    deleting = true
                                    runCatching { delete() }
                                    deleting = false
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "自分のクリップを削除", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "閉じる", onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "閉じる", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }

            footer?.let {
                Box(
                    Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp).widthIn(max = 420.dp).fillMaxWidth(),
                ) { it() }
            }
        }
    }
}
