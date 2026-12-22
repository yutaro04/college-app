package college.hlab.collegeapp.infrastructure.media

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 2 秒クリップを連結して「思い出ビデオ」を書き出す（オンデバイス合成。AGENTS.md の決定事項）。Media3 Transformer を使う。
 *
 * - 横長 1920x1080 にアスペクトフィルで揃える（動画は横画面に固定。縦長で撮られた古いクリップが混ざっても崩れない）
 * - 音源は居住者が自分で選んだ MP3（等）のみ。指定があればクリップの音は使わず音源を流し（短ければループ）、
 *   最後の 1 秒でフェードアウトする。YouTube などからの音声抽出は行わない
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
object MemoryVideoComposer {
    val renderSize = VideoSize(1920, 1080)

    suspend fun compose(clips: List<File>, music: File?, output: File) {
        // 動画の入っていないファイルは飛ばし、長さ（最大 2 秒）を測っておく（フェードアウトの位置に使う）
        val usable = clips.mapNotNull { file ->
            val ms = videoDurationMs(file) ?: return@mapNotNull null
            file to minOf(ms, ClipProcessing.clipMs)
        }
        if (usable.isEmpty()) throw ClipError.NoVideoTrack
        val totalUs = usable.sumOf { it.second } * 1000

        val videoItems = usable.map { (file, ms) ->
            EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(Uri.fromFile(file))
                    .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(ms).build())
                    .build(),
            )
                .setRemoveAudio(music != null)
                .setEffects(Effects(emptyList(), listOf(ClipProcessing.fill(renderSize))))
                .build()
        }
        val sequences = mutableListOf(EditedMediaItemSequence(videoItems))
        if (music != null) {
            // 音源は動画が終わるまでループする（ループするシーケンスは、ほかのシーケンスの長さで止まる）
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(music))).setRemoveVideo(true).build()
            sequences += EditedMediaItemSequence(listOf(musicItem), true)
        }
        val composition = Composition.Builder(sequences)
            // 音の無いクリップが混ざっても書き出せるよう、無音で埋める
            .experimentalSetForceAudioTrack(true)
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .apply {
                if (music != null) setEffects(Effects(listOf<AudioProcessor>(FadeOutAudioProcessor(totalUs, 1_000_000)), emptyList()))
            }
            .build()
        ClipProcessing.export(composition, output)
    }

    private suspend fun videoDurationMs(file: File): Long? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes") return@withContext null
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }
}

/**
 * 最後の `fadeUs` で音量を 1 → 0 に下げる（16bit PCM）。合成後の音声全体にかける（Composition の effects）
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
private class FadeOutAudioProcessor(private val totalUs: Long, private val fadeUs: Long) : BaseAudioProcessor() {
    private var framesProcessed = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val format = inputAudioFormat
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining).order(ByteOrder.nativeOrder())
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val channels = format.channelCount
        val fadeStartUs = (totalUs - fadeUs).coerceAtLeast(0)
        while (input.remaining() >= 2 * channels) {
            val timeUs = framesProcessed * 1_000_000 / format.sampleRate
            val gain = when {
                timeUs <= fadeStartUs -> 1f
                timeUs >= totalUs -> 0f
                else -> 1f - (timeUs - fadeStartUs).toFloat() / (totalUs - fadeStartUs).coerceAtLeast(1)
            }
            repeat(channels) {
                val sample = input.short
                out.putShort((sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
            framesProcessed++
        }
        out.flip()
    }

    override fun onFlush() {
        framesProcessed = 0
    }

    override fun onReset() {
        framesProcessed = 0
    }
}
