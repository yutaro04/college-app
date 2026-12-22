package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.domain.DailyClip
import college.hlab.collegeapp.domain.DailyClipCount
import college.hlab.collegeapp.infrastructure.network.CollegeAPI.bytes
import college.hlab.collegeapp.infrastructure.network.CollegeAPI.file
import kotlinx.serialization.Serializable
import java.io.File

// 日記の「日常」— 1 人 1 日 3 本までの 2 秒クリップ。みんなが見られる（`/daily-clips`）

@Serializable private data class DailyClipsResponse(val clips: List<DailyClip>)
@Serializable private data class DailyClipCountsResponse(val counts: List<DailyClipCount>)
@Serializable private data class DailyClipResponse(val clip: DailyClip)

/** GET /daily-clips?date= — その日のみんなのクリップ（古い順） */
suspend fun CollegeAPI.dailyClips(on: String): List<DailyClip> =
    send<DailyClipsResponse>("/daily-clips", query = listOf("date" to on)).clips

/** GET /daily-clips/mine — 自分のクリップ全部（連続日数・カレンダーのサムネイル・思い出ビデオ用） */
suspend fun CollegeAPI.myDailyClips(): List<DailyClip> = send<DailyClipsResponse>("/daily-clips/mine").clips

/** GET /daily-clips/counts?from=&to= — 日ごとのみんなの本数（62 日まで） */
suspend fun CollegeAPI.dailyClipCounts(from: String, to: String): List<DailyClipCount> =
    send<DailyClipCountsResponse>("/daily-clips/counts", query = listOf("from" to from, "to" to to)).counts

/** POST /daily-clips — 切り出し済みの mp4 とサムネイル（JPEG）を multipart で送る。1 日 3 本を超えると 409 */
suspend fun CollegeAPI.postDailyClip(date: String, file: File, thumbnail: ByteArray?, durationMs: Int?): DailyClip =
    send<DailyClipResponse>("/daily-clips", "POST", upload = multipart {
        addFormDataPart("date", date)
        if (durationMs != null) addFormDataPart("durationMs", "$durationMs")
        this.file("file", "clip.mp4", "video/mp4", file)
        if (thumbnail != null) bytes("thumbnail", "thumbnail.jpg", "image/jpeg", thumbnail)
    }).clip

/** GET /daily-clips/:id/file — 動画本体を destination に保存する */
suspend fun CollegeAPI.downloadDailyClip(clip: DailyClip, destination: File) {
    download("/daily-clips/${clip.id}/file", destination)
}

/** GET /daily-clips/:id/thumbnail — サムネイルを destination に保存する */
suspend fun CollegeAPI.downloadDailyThumbnail(clip: DailyClip, destination: File) {
    download("/daily-clips/${clip.id}/thumbnail", destination)
}

/** DELETE /daily-clips/:id — 自分のクリップだけ消せる（その日の枠が戻る） */
suspend fun CollegeAPI.deleteDailyClip(clip: DailyClip) {
    send<Unit>("/daily-clips/${clip.id}", "DELETE")
}
