package college.hlab.collegeapp.infrastructure.mock

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * モックモード用のサンプル 2 秒クリップを生成する。
 * カメラの無いエミュレータでも日記・思い出ビデオを試せるように、色が流れる背景に文字を描いた動画を作る。
 * 横長 1280x720・H.264・音声なしの MP4（MediaCodec の入力 Surface に Canvas で描いて MediaMuxer で書き出す）
 */
object SampleClipGenerator {
    private const val WIDTH = 1280
    private const val HEIGHT = 720
    private const val FPS = 30
    private const val SECONDS = 2
    private const val TIMEOUT_US = 10_000L

    suspend fun generate(destination: File, title: String, subtitle: String, hue: Float) = withContext(Dispatchers.Default) {
        destination.parentFile?.mkdirs()
        val temp = File(destination.parentFile, destination.name + ".tmp")
        temp.delete()

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = encoder.createInputSurface()
        encoder.start()
        val muxer = MediaMuxer(temp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxerStarted = false
        val info = MediaCodec.BufferInfo()

        fun drain(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val index = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    index >= 0 -> {
                        val buffer = encoder.getOutputBuffer(index)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && muxerStarted) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buffer, info)
                        }
                        encoder.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        try {
            val frames = FPS * SECONDS
            for (frame in 0 until frames) {
                val canvas = surface.lockHardwareCanvas()
                try {
                    draw(canvas, frame.toFloat() / frames, title, subtitle, hue)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drain(endOfStream = false)
            }
            drain(endOfStream = true)
        } finally {
            runCatching { encoder.stop() }
            encoder.release()
            surface.release()
            if (muxerStarted) runCatching { muxer.stop() }
            muxer.release()
        }
        destination.delete()
        if (!temp.renameTo(destination)) error("サンプル動画を保存できませんでした")
    }

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 64f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(217, 255, 255, 255)
        textSize = 36f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255) }

    private fun draw(canvas: android.graphics.Canvas, progress: Float, title: String, subtitle: String, hue: Float) {
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()
        val top = Color.HSVToColor(floatArrayOf(((hue + progress * 0.08f) % 1f) * 360f, 0.55f, 0.95f))
        val bottom = Color.HSVToColor(floatArrayOf(((hue + 0.12f + progress * 0.08f) % 1f) * 360f, 0.7f, 0.7f))
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, maxOf(w * progress, 1f), h, top, bottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, bg)

        // ゆっくり動く円で「動画らしさ」を出す
        val radius = 220f
        canvas.drawCircle(w * progress * 1.2f, h * 0.62f + radius, radius, circlePaint)

        canvas.drawText(title, w / 2, h * 0.4f + 64f, titlePaint)
        canvas.drawText(subtitle, w / 2, h * 0.4f + 90f + 40f, subtitlePaint)
    }
}
