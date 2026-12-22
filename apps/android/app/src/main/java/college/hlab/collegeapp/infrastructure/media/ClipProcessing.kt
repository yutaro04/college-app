package college.hlab.collegeapp.infrastructure.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import college.hlab.collegeapp.app.AppContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

sealed class ClipError(message: String) : Exception(message) {
    object NoVideoTrack : ClipError("動画を読み込めませんでした")
    class ExportFailed(detail: String) : ClipError("動画の書き出しに失敗しました（$detail）")
}

/** 動画の大きさ（iOS の CGSize） */
data class VideoSize(val width: Int, val height: Int)

/** クリップの切り出し・サムネイル */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
object ClipProcessing {
    /** 1 本あたりの長さ（setlog の 1 秒より少し長い 2 秒） */
    const val clipSeconds = 2.0
    const val clipMs = 2000L

    /** 日常のクリップの大きさ（毎日撮るので R2 の容量を抑えて 720p） */
    val dailySize = VideoSize(1280, 720)
    /** イベントのクリップの大きさ */
    val eventSize = VideoSize(1920, 1080)

    /**
     * 撮影・選択した動画の先頭 2 秒を、横長（16:9）の mp4 で書き出す。既存ファイルは上書きする。
     * 動画は横画面に固定するので、縦で撮った動画は中央を横長に切り抜く（`MemoryVideoComposer` と同じ揃え方）。
     * クリップはこのままアップロードするので、4K で撮った動画も `size` に落として軽くする
     */
    suspend fun trimToClip(source: File, destination: File, size: VideoSize) {
        if (!hasVideoTrack(source)) throw ClipError.NoVideoTrack
        val item = EditedMediaItem.Builder(
            MediaItem.Builder()
                .setUri(android.net.Uri.fromFile(source))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setEndPositionMs(clipMs).build(),
                )
                .build(),
        )
            .setEffects(Effects(emptyList(), listOf(fill(size))))
            .build()
        val composition = Composition.Builder(EditedMediaItemSequence(listOf(item)))
            // HDR で撮られた動画も、どの端末でも再生できる SDR の H.264 にする
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()
        val temp = ClipFileStore.newTempURL("mp4")
        try {
            export(composition, temp)
            if (!ClipFileStore.move(temp, destination)) throw ClipError.ExportFailed("move")
        } finally {
            temp.delete()
        }
    }

    /** renderSize をはみ出しなく埋める（はみ出た分は中央で切り落とす）。撮影時の向きは Transformer が先に反映する */
    fun fill(size: VideoSize): Presentation =
        Presentation.createForWidthAndHeight(size.width, size.height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)

    /**
     * Transformer で書き出す（H.264 + AAC の mp4）。Transformer はメインスレッド（Looper のあるスレッド）から動かす。
     * コルーチンが取り消されたら書き出しも止める
     */
    suspend fun export(composition: Composition, output: File) = withContext(Dispatchers.Main) {
        output.delete()
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(AppContext.context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (cont.isActive) cont.resumeWithException(ClipError.ExportFailed(exportException.errorCodeName))
                    }
                })
                .build()
            cont.invokeOnCancellation { transformer.cancel() }
            transformer.start(composition, output.absolutePath)
        }
    }

    /** 一覧用の小さなサムネイル（JPEG）。日常のクリップと一緒にアップロードする */
    suspend fun thumbnailJPEG(file: File): ByteArray? {
        val bitmap = thumbnail(file, maxSize = 480) ?: return null
        return withContext(Dispatchers.Default) {
            ByteArrayOutputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it)
                it.toByteArray()
            }
        }
    }

    /** 動画の長さ（ミリ秒）。読めなければ null */
    suspend fun durationMs(file: File): Int? = withContext(Dispatchers.IO) {
        retrieve(file) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.toInt() }
    }

    /** 動画が入っているか */
    suspend fun hasVideoTrack(file: File): Boolean = withContext(Dispatchers.IO) {
        retrieve(file) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes" } ?: false
    }

    /** 先頭付近（0.1 秒）のフレームのサムネイル（向きは MediaMetadataRetriever が反映する） */
    suspend fun thumbnail(file: File, maxSize: Int = 300): Bitmap? = withContext(Dispatchers.IO) {
        retrieve(file) { r ->
            val frame = r.getFrameAtTime(100_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@retrieve null
            val scale = maxSize.toFloat() / max(frame.width, frame.height)
            if (scale >= 1f) {
                frame
            } else {
                Bitmap.createScaledBitmap(frame, (frame.width * scale).roundToInt(), (frame.height * scale).roundToInt(), true)
            }
        }
    }

    private fun <T> retrieve(file: File, block: (MediaMetadataRetriever) -> T?): T? {
        if (!file.exists()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            block(retriever)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}

/** サムネイルのメモリキャッシュ */
object ThumbnailCache {
    private val cache = mutableMapOf<String, ImageBitmap?>()

    suspend fun image(file: File): ImageBitmap? {
        val key = file.absolutePath
        if (cache.containsKey(key)) return cache[key]
        val image = ClipProcessing.thumbnail(file)?.asImageBitmap()
        cache[key] = image
        return image
    }

    fun invalidate(file: File) {
        cache.remove(file.absolutePath)
    }
}
