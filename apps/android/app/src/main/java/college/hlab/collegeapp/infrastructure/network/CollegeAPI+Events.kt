package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.domain.EventClip
import college.hlab.collegeapp.domain.EventSummary
import college.hlab.collegeapp.infrastructure.network.CollegeAPI.file
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

// 日記の「イベント」— みんなで撮る 2 秒クリップ（`/events`）

@Serializable private data class EventsResponse(val events: List<EventSummary>)
@Serializable private data class EventResponse(val event: EventSummary)
@Serializable private data class EventClipsResponse(val clips: List<EventClip>)
@Serializable private data class EventClipResponse(val clip: EventClip)

/** GET /events?from=&to= — 期間内のイベントとクリップ数（yyyy-MM-dd。日付の新しい順） */
suspend fun CollegeAPI.events(from: String, to: String): List<EventSummary> =
    send<EventsResponse>("/events", query = listOf("from" to from, "to" to to)).events

/** POST /events — クリップを集めるイベントを作る（カレンダーとは結び付けない） */
suspend fun CollegeAPI.createEvent(title: String, eventDate: String): EventSummary =
    send<EventResponse>("/events", "POST", json = buildJsonObject {
        put("title", title)
        put("eventDate", eventDate)
    }).event

/** GET /events/:eventId/clips — みんなのクリップ（古い順） */
suspend fun CollegeAPI.eventClips(eventId: String): List<EventClip> =
    send<EventClipsResponse>("/events/$eventId/clips").clips

/** POST /events/:eventId/clips — 切り出し済みの mp4 を multipart で送る */
suspend fun CollegeAPI.uploadEventClip(eventId: String, file: File, durationMs: Int?): EventClip =
    send<EventClipResponse>("/events/$eventId/clips", "POST", upload = multipart {
        if (durationMs != null) addFormDataPart("durationMs", "$durationMs")
        this.file("file", "clip.mp4", "video/mp4", file)
    }).clip

/** GET /events/:eventId/clips/:clipId/file — 動画本体を destination に保存する */
suspend fun CollegeAPI.downloadEventClip(clip: EventClip, destination: File) {
    download("/events/${clip.eventId}/clips/${clip.id}/file", destination)
}

/** DELETE /events/:eventId/clips/:clipId — 自分のクリップだけ消せる */
suspend fun CollegeAPI.deleteEventClip(clip: EventClip) {
    send<Unit>("/events/${clip.eventId}/clips/${clip.id}", "DELETE")
}
