package college.hlab.collegeapp.presentation.diary

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import college.hlab.collegeapp.infrastructure.media.ClipFileStore
import college.hlab.collegeapp.infrastructure.media.ThumbnailCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 動画の縦横比（横画面に固定） */
internal const val clipAspect = 16f / 9f

/** 空のマス・読み込み中の下地 */
internal val placeholderFill: Color @Composable get() = Diary.raised

/**
 * 全画面のシート。上に小さなつまみの代わりに閉じる（×）、タイトル 17/600 を中央に（DESIGN.md の「シート」）
 */
@Composable
internal fun DiarySheet(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = Diary.background,
            topBar = {
                Column(Modifier.statusBarsPadding()) {
                    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp)) {
                        IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) {
                            Icon(Icons.Outlined.Close, contentDescription = "閉じる", tint = Diary.textPrimary)
                        }
                        Text(
                            title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Diary.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
                        )
                        Row(Modifier.align(Alignment.CenterEnd), content = actions)
                    }
                    HorizontalDivider(color = Diary.hairline)
                }
            },
            content = content,
        )
    }
}

/** FileProvider の uri（共有シートに渡す） */
internal fun Context.providerUri(file: File): Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)

/** content:// の中身を一時ファイルにコピーする（ライブラリの動画・音源） */
internal suspend fun Context.copyToTemp(uri: Uri, extension: String, name: String? = null): File? = withContext(Dispatchers.IO) {
    val dest = if (name != null) File(cacheDir, name) else ClipFileStore.newTempURL(extension)
    runCatching {
        contentResolver.openInputStream(uri)!!.use { input -> dest.outputStream().use { input.copyTo(it) } }
        dest
    }.getOrNull()
}

// MARK: - サムネイル

/** クリップのサムネイル。大きさは呼び出し側の枠で決め、画像は枠に合わせて切り抜く */
@Composable
fun ClipThumbnail(file: File, modifier: Modifier = Modifier, revision: Int = 0, cornerRadius: Dp = 8.dp) {
    var image by remember(file.absolutePath, revision) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file.absolutePath, revision) { image = ThumbnailCache.image(file) }
    Box(modifier.clip(RoundedCornerShape(cornerRadius)).background(placeholderFill)) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

// MARK: - 再生

/** 動画を共有シートで渡す（写真アプリに保存など） */
internal fun Context.shareVideo(file: File) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, providerUri(file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(intent, "保存・共有"))
}

/** 書き出した思い出ビデオをループ再生し、共有（保存など）できるシート */
@Composable
fun VideoPlayerSheet(
    file: File,
    title: String,
    onDismiss: () -> Unit,
    extraActions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val context = LocalContext.current
    val player = remember(file.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    DiarySheet(title, onDismiss) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
                modifier = Modifier.fillMaxWidth().aspectRatio(clipAspect).clip(RoundedCornerShape(12.dp)).background(Color.Black),
            )
            DiarySecondaryButton("保存・共有", icon = Icons.Outlined.Share) { context.shareVideo(file) }
            extraActions?.invoke(this)
        }
    }
}

// MARK: - 音源

/**
 * 自分の端末にある音源ファイル（MP3 など）を選ぶ。選んだファイルは一時領域にコピーして返す
 * （YouTube などからの音声抽出は行わない。AGENTS.md の決定事項）
 */
@Composable
fun MusicPickerButton(music: File?, onChange: (File?) -> Unit, required: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = context.displayName(uri) ?: "music.mp3"
            context.copyToTemp(uri, "mp3", name = "music-${System.currentTimeMillis()}-$name")?.let { onChange(it) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = Diary.textSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                music?.name?.substringAfter('-')?.substringAfter('-')
                    ?: if (required) "音源を選んでください" else "音源なし（クリップの音を使う）",
                fontSize = 15.sp,
                color = if (music == null) Diary.textSecondary else Diary.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (music != null && !required) {
                Text(
                    "外す",
                    fontSize = 15.sp,
                    color = Diary.textSecondary,
                    modifier = Modifier.clickable { onChange(null) }.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            Text(
                "選ぶ",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Diary.textPrimary,
                modifier = Modifier.clickable { importer.launch(arrayOf("audio/*")) }.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
        Text("自分で用意した、使ってよい音源（MP3 など）だけを選んでください", fontSize = 12.sp, color = Diary.textMuted)
    }
}

private fun Context.displayName(uri: Uri): String? = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()
