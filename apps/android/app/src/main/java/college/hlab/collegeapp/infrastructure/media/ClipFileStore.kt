package college.hlab.collegeapp.infrastructure.media

import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.domain.DailyClip
import college.hlab.collegeapp.domain.EventClip
import java.io.File
import java.util.UUID

/**
 * 2 秒クリップの端末内保存先（files/Clips 以下）。
 *
 * - 日常: `Clips/daily-cache/<clipId>.mp4` と `Clips/daily-thumbs/<clipId>.jpg`。正はサーバー（R2）で、ここはキャッシュ。
 *   サムネイルは一覧を開いたときに取り、動画は再生・思い出ビデオのときに取る
 * - イベント: `Clips/event-cache/<eventId>/<clipId>.mp4`。正はサーバー（R2）で、ここはダウンロードしたもののキャッシュ
 */
object ClipFileStore {
    private val root: File get() = File(AppContext.context.filesDir, "Clips")

    private fun directory(vararg components: String): File {
        val dir = components.fold(root) { acc, c -> File(acc, c) }
        dir.mkdirs()
        return dir
    }

    // MARK: - 日常

    /** クリップの中身は変わらない（撮り直しは別のクリップ）ので、一度取れば取り直さない */
    fun dailyClipURL(clip: DailyClip): File = File(directory("daily-cache"), "${safe(clip.id)}.mp4")

    fun dailyThumbnailURL(clip: DailyClip): File = File(directory("daily-thumbs"), "${safe(clip.id)}.jpg")

    fun exists(file: File): Boolean = file.exists()

    // MARK: - イベント

    /** サーバーから取ったイベントクリップのキャッシュ。クリップの中身は変わらないので、一度取れば取り直さない */
    fun eventClipURL(clip: EventClip): File =
        File(directory("event-cache", safe(clip.eventId)), "${safe(clip.id)}.mp4")

    fun isCached(clip: EventClip): Boolean = eventClipURL(clip).exists()

    /** 投稿前に切り出したクリップの一時置き場（投稿できたら `eventClipURL` に移す） */
    fun newPendingClipURL(): File = File(AppContext.context.cacheDir, "clip-${UUID.randomUUID()}.mp4")

    fun delete(file: File) {
        file.delete()
    }

    /** ID はサーバー由来なので、ファイル名に使えない文字を置き換えておく */
    private fun safe(id: String): String =
        id.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }.joinToString("")

    // MARK: - 書き出し先

    /** 思い出ビデオの書き出し先（一時ファイル。共有・保存はユーザーが行う） */
    fun newExportURL(): File = File(AppContext.context.cacheDir, "memory-${UUID.randomUUID()}.mp4")

    /** 撮影・選択した動画や音源を受け取る一時ファイル */
    fun newTempURL(extension: String): File =
        File(AppContext.context.cacheDir, "${UUID.randomUUID()}.$extension")

    /** File → 別名へ移す（同じファイルシステム内なら rename、だめならコピー） */
    fun move(from: File, to: File): Boolean {
        to.parentFile?.mkdirs()
        to.delete()
        if (from.renameTo(to)) return true
        return runCatching { from.copyTo(to, overwrite = true); from.delete(); true }.getOrDefault(false)
    }
}
