package college.hlab.collegeapp.presentation.diary

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import android.view.Surface
import android.view.OrientationEventListener
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import college.hlab.collegeapp.infrastructure.media.ClipFileStore
import college.hlab.collegeapp.infrastructure.media.ClipProcessing
import college.hlab.collegeapp.infrastructure.media.VideoSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 日記のアプリ内カメラ（SetLog 風）。2 秒で自動的に止まり、撮った動画は横長（16:9）に切り出してからプレビューする。
 *
 * 向き: 画面の向きは固定しない（端末や設定によっては固定が効かず、縦の画面に横用の配置が出て撮影ボタンが見切れたため）。
 * iOS と同じく、端末の持ち方を OrientationEventListener で見て録画の向き（targetRotation）を変える。
 * 横に持てば横長で録れ、縦のままなら縦で録って ClipProcessing が中央を 16:9 に切り抜く。
 * 配置は画面の縦横に合わせる（縦の画面: 撮影ボタンは下、横の画面: 右）。残る範囲以外は暗くする。
 *
 * [onUse] には切り出し済みのファイルを渡す（呼び出し側は `processed = true` で投稿する）。true を返したら閉じる
 */
@Composable
fun DiaryCamera(
    size: VideoSize,
    onDismiss: () -> Unit,
    onUse: suspend (File) -> Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cameraGranted by remember { mutableStateOf(context.granted(Manifest.permission.CAMERA)) }
    var audioGranted by remember { mutableStateOf(context.granted(Manifest.permission.RECORD_AUDIO)) }
    var asked by remember { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        cameraGranted = result[Manifest.permission.CAMERA] ?: cameraGranted
        audioGranted = result[Manifest.permission.RECORD_AUDIO] ?: audioGranted
        asked = true
    }
    // 設定アプリで許可して戻ってきたとき
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        cameraGranted = context.granted(Manifest.permission.CAMERA)
        audioGranted = context.granted(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) {
        if (!cameraGranted || !audioGranted) {
            permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        } else {
            asked = true
        }
    }

    /** 切り出し中・切り出し済みの動画（null ならカメラ） */
    var processing by remember { mutableStateOf(false) }
    var clip by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var using by remember { mutableStateOf(false) }

    fun process(raw: File) {
        scope.launch {
            processing = true
            val out = ClipFileStore.newPendingClipURL()
            try {
                ClipProcessing.trimToClip(raw, out, size)
                clip = out
            } catch (e: Exception) {
                out.delete()
                message = e.message ?: "動画を切り出せませんでした"
            } finally {
                raw.delete()
                processing = false
            }
        }
    }

    DisposableEffect(Unit) { onDispose { clip?.delete() } }

    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            processing = true
            val copy = context.copyToTemp(uri, "mp4")
            if (copy != null) process(copy) else {
                processing = false
                message = "動画を読み込めませんでした"
            }
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2500)
            message = null
        }
    }

    Dialog(
        onDismissRequest = { if (!using) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val current = clip
            when {
                current != null -> ClipPreview(
                    file = current,
                    using = using,
                    onRetake = {
                        current.delete()
                        clip = null
                    },
                    onUse = {
                        scope.launch {
                            using = true
                            val done = runCatching { onUse(current) }.getOrElse {
                                message = it.message ?: "投稿に失敗しました"
                                false
                            }
                            using = false
                            if (done) onDismiss()
                        }
                    },
                )
                !cameraGranted -> PermissionDenied(asked, onClose = onDismiss)
                else -> CameraViewfinder(
                    size = size,
                    audio = audioGranted,
                    enabled = !processing,
                    onRecorded = ::process,
                    onFailed = { message = it },
                    onGallery = { library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    onClose = onDismiss,
                )
            }

            if (processing) {
                Column(
                    Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text("2秒に切り出しています", fontSize = 13.sp, color = Color.White)
                }
            }
            message?.let {
                Text(
                    it,
                    fontSize = 13.sp,
                    color = Color.Black,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .safeDrawingPadding()
                        .padding(top = 12.dp)
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}

// MARK: - ファインダー

@SuppressLint("MissingPermission") // 録音は RECORD_AUDIO を確かめたときだけ有効にする
@Composable
private fun CameraViewfinder(
    size: VideoSize,
    audio: Boolean,
    enabled: Boolean,
    onRecorded: (File) -> Unit,
    onFailed: (String) -> Unit,
    onGallery: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var front by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    val progress = remember { Animatable(0f) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val quality = if (size.height >= 1080) Quality.FHD else Quality.HD
    val videoCapture = remember(quality) {
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
            .setAspectRatio(AspectRatio.RATIO_16_9)
            .build()
        VideoCapture.withOutput(recorder)
    }

    LaunchedEffect(front) {
        torch = false
        val provider = runCatching { context.cameraProvider() }.getOrNull() ?: run {
            onFailed("カメラを開けませんでした")
            return@LaunchedEffect
        }
        val preview = Preview.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).build(),
            )
            .build()
            .also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        runCatching {
            provider.unbindAll()
            camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
        }.onFailure { onFailed("カメラを開けませんでした") }
    }
    DisposableEffect(Unit) {
        onDispose {
            recording?.close()
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }

    // 端末の持ち方（画面が回らなくても分かる）。録画していないときだけ録画の向きに反映する
    var rotation by remember { mutableIntStateOf(previewView.display?.rotation ?: Surface.ROTATION_0) }
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees == ORIENTATION_UNKNOWN) return
                val next = when (degrees) {
                    in 45 until 135 -> Surface.ROTATION_270
                    in 135 until 225 -> Surface.ROTATION_180
                    in 225 until 315 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                if (next != rotation) rotation = next
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }
    LaunchedEffect(rotation, recording == null) {
        if (recording == null) videoCapture.targetRotation = rotation
    }

    fun start() {
        if (recording != null) return
        val file = ClipFileStore.newTempURL("mp4")
        val options = FileOutputOptions.Builder(file).setDurationLimitMillis(4_000).build()
        val pending = videoCapture.output.prepareRecording(context, options)
            .let { if (audio && context.granted(Manifest.permission.RECORD_AUDIO)) it.withAudioEnabled() else it }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> scope.launch {
                    progress.snapTo(0f)
                    progress.animateTo(1f, tween(ClipProcessing.clipMs.toInt(), easing = LinearEasing))
                    // 2 秒より少しだけ長く撮ってから止める（先頭の 2 秒を切り出す）
                    delay(150)
                    recording?.stop()
                }
                is VideoRecordEvent.Finalize -> {
                    recording = null
                    scope.launch { progress.snapTo(0f) }
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val ok = event.error == VideoRecordEvent.Finalize.ERROR_NONE ||
                        event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
                    if (ok && file.length() > 0) onRecorded(file) else {
                        file.delete()
                        onFailed("撮影に失敗しました")
                    }
                }
                else -> Unit
            }
        }
    }

    val isRecording = recording != null
    // 録画が横長になるか（センサーから見た回転が 0 / 180 度なら、センサーの横長のまま録れる）
    val landscapeVideo = camera?.cameraInfo?.getSensorRotationDegrees(rotation)?.let { it % 180 == 0 } ?: true

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val landscapeUI = maxWidth > maxHeight
        // 操作部の分を空けて、ファインダーをできるだけ大きく置く（縦の画面は下、横の画面は右に操作部）
        val controls = 132.dp
        val areaW = if (landscapeUI) maxWidth - controls else maxWidth
        val areaH = if (landscapeUI) maxHeight else maxHeight - controls - 56.dp
        val previewAspect = if (landscapeUI) clipAspect else 1f / clipAspect
        val (previewW, previewH) = fitSize(areaW, areaH, previewAspect)
        // 実際に残る範囲（縦の画面で縦に持っていれば中央の横長の帯、それ以外は全体）
        val keptH = if (!landscapeUI && !landscapeVideo) previewW / clipAspect else previewH

        Box(
            Modifier
                .align(if (landscapeUI) Alignment.CenterStart else Alignment.TopCenter)
                .padding(top = if (landscapeUI) 0.dp else 56.dp)
                .size(areaW, areaH),
        ) {
            Box(Modifier.align(Alignment.Center).size(previewW, previewH).clip(RoundedCornerShape(12.dp))) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                if (keptH < previewH) {
                    val dim = Color.Black.copy(alpha = 0.6f)
                    val band = (previewH - keptH) / 2
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(band).background(dim))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(band).background(dim))
                }
            }
        }

        // 上: 閉じる・ライト（左）、カメラの切り替え（右）
        Row(
            Modifier.align(Alignment.TopStart).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CameraIconButton(Icons.Outlined.Close, "閉じる", enabled = !isRecording, onClick = onClose)
            if (!front && camera?.cameraInfo?.hasFlashUnit() == true) {
                CameraIconButton(
                    if (torch) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                    if (torch) "ライトを消す" else "ライトをつける",
                    active = torch,
                ) { torch = !torch }
            }
        }
        if (!landscapeUI) {
            CameraIconButton(
                Icons.Outlined.Cameraswitch,
                "カメラを切り替える",
                enabled = !isRecording,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) { front = !front }
        }

        // 操作部: 縦の画面は下に横並び、横の画面は右に縦並び（ライブラリ・撮影・切り替え）
        val shutter: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isRecording) "%.1f".format((1f - progress.value) * ClipProcessing.clipSeconds) else "2秒",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
                ShutterButton(progress = progress.value, recording = isRecording, enabled = enabled) { start() }
            }
        }
        val gallery: @Composable () -> Unit = {
            CameraIconButton(Icons.Outlined.PhotoLibrary, "ライブラリから選ぶ", enabled = !isRecording && enabled, onClick = onGallery)
        }
        if (landscapeUI) {
            Column(
                Modifier.align(Alignment.CenterEnd).width(controls).fillMaxHeight().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CameraIconButton(Icons.Outlined.Cameraswitch, "カメラを切り替える", enabled = !isRecording) { front = !front }
                shutter()
                gallery()
            }
        } else {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(controls).padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                gallery()
                shutter()
                Box(Modifier.size(44.dp))
            }
        }
    }
}

/** aspect（幅 / 高さ）を保って maxW × maxH に収まる最大の大きさ */
private fun fitSize(maxW: Dp, maxH: Dp, aspect: Float): Pair<Dp, Dp> {
    val w = minOf(maxW, maxH * aspect)
    return w to w / aspect
}

/** 白い輪 72。撮っている間はクリムゾンの輪で進み具合を見せる */
@Composable
private fun ShutterButton(progress: Float, recording: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled && !recording, onClickLabel = "2秒撮る", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (recording) {
                drawArc(Diary.cameraAccent, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            }
        }
        Box(
            Modifier
                .size(if (recording) 28.dp else 58.dp)
                .background(if (recording) Diary.cameraAccent else Color.White, if (recording) RoundedCornerShape(6.dp) else CircleShape),
        )
    }
}

@Composable
private fun CameraIconButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (active) Color.White else Color.Black.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (active) Color.Black else Color.White, modifier = Modifier.size(24.dp))
    }
}

// MARK: - 撮ったあと

/** 切り出した 2 秒を繰り返し再生し、「撮り直す」「使う」を選ぶ */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
private fun ClipPreview(file: File, using: Boolean, onRetake: () -> Unit, onUse: () -> Unit) {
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

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            // 縦の画面でもはみ出さないよう、幅か高さの小さい方に合わせる
            modifier = Modifier.align(Alignment.Center).aspectRatio(clipAspect),
        )
        Row(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 16.dp).widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CameraTextButton("撮り直す", primary = false, enabled = !using, modifier = Modifier.weight(1f), onClick = onRetake)
            CameraTextButton(if (using) "投稿しています" else "使う", primary = true, enabled = !using, busy = using, modifier = Modifier.weight(1f), onClick = onUse)
        }
    }
}

/** 黒い画面の上のボタン（主 = クリムゾン・白文字、二次 = #262626・白文字） */
@Composable
private fun CameraTextButton(
    text: String,
    primary: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (primary) Diary.cameraAccent else Color(0xFF262626))
            .pressable(enabled, onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Box(Modifier.width(8.dp))
        }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

// MARK: - 許可がないとき

@Composable
private fun PermissionDenied(asked: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        CameraIconButton(
            Icons.Outlined.Close,
            "閉じる",
            modifier = Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(12.dp),
            onClick = onClose,
        )
        if (asked) {
            Column(
                Modifier.align(Alignment.Center).widthIn(max = 360.dp).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.VideocamOff, contentDescription = null, tint = Color(0xFFA8A8A8), modifier = Modifier.size(32.dp))
                Text(
                    "2秒動画を撮るには、カメラの使用を許可してください",
                    fontSize = 15.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                CameraTextButton("設定を開く", primary = false, enabled = true, modifier = Modifier.fillMaxWidth()) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    }
}

// MARK: - 補助

private fun Context.granted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

internal fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private suspend fun Context.cameraProvider(): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
    val future = ProcessCameraProvider.getInstance(this)
    future.addListener(
        {
            runCatching { future.get() }
                .onSuccess { cont.resume(it) }
                .onFailure { cont.resumeWithException(it) }
        },
        ContextCompat.getMainExecutor(this),
    )
}
