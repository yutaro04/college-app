package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.domain.EventClip
import college.hlab.collegeapp.domain.EventSummary
import college.hlab.collegeapp.infrastructure.mock.MockBackend.el
import college.hlab.collegeapp.infrastructure.mock.MockBackend.error
import college.hlab.collegeapp.infrastructure.mock.MockBackend.json
import college.hlab.collegeapp.infrastructure.mock.MockBackend.newId
import college.hlab.collegeapp.infrastructure.mock.MockBackend.obj
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import java.util.Date
import java.util.UUID

/** 日記のイベントクリップのインメモリ状態（`events` / `event_video_clips` に対応） */
class MockEventClipState {
    data class EventRow(val id: String, val eventDate: String, val title: String)

    val events = mutableListOf<EventRow>()
    val clips = mutableListOf<EventClip>()
    var seeded = false
}

/**
 * `/events`（日記のイベントクリップ。イベントはカレンダーと結び付けず、その都度作る）。
 * モックのサーバーは動画本体を持たない。他の人のクリップは ID を `sampleClipPrefix` で始め、
 * アプリ側（`EventClipsStore`）がダウンロードの代わりにサンプル動画を作る。自分で投稿したものはアプリが手元に持っている
 */
internal fun MockBackend.eventsAPI(method: String, path: List<String>, query: HttpUrl, input: JsonObject): MockBackend.Reply {
    seedEventsIfNeeded()
    // path は ["events", ...]。`:eventId/clips/:clipId` は (method, ルート) に直して照合する
    val rest = path.drop(1)
    val eventId = rest.firstOrNull() ?: ""
    val clipId = if (rest.size > 2) rest[2] else ""
    val route = rest.mapIndexed { i, s -> if (i == 0) ":eventId" else if (i == 2) ":clipId" else s }.joinToString("/")
    when (method to route) {
        "GET" to "" -> {
            val from = query.queryParameter("from") ?: ""
            val to = query.queryParameter("to") ?: ""
            val list = eventClips.events
                .filter { it.eventDate >= from && it.eventDate <= to }
                .sortedByDescending { it.eventDate }
                .map(::summary)
            return json(obj("events" to el(list)))
        }

        "POST" to "" -> {
            val title = (input.str("title") ?: "").trim()
            if (title.isEmpty()) return error(400, "イベント名を入れてください")
            val date = input.str("eventDate") ?: return error(400, "eventDate を yyyy-MM-dd で指定してください")
            val row = MockEventClipState.EventRow(newId("event"), date, title)
            eventClips.events += row
            return json(obj("event" to el(summary(row))), status = 201)
        }

        "GET" to ":eventId/clips" -> {
            if (eventClips.events.none { it.id == eventId }) return error(404, "イベントが見つかりません")
            return json(obj("clips" to el(eventClips.clips.filter { it.eventId == eventId })))
        }

        "POST" to ":eventId/clips" -> {
            if (eventClips.events.none { it.id == eventId }) return error(404, "イベントが見つかりません")
            val clip = EventClip(
                id = newId("clip"), eventId = eventId, residentId = myId,
                author = ref(myId)!!, durationMs = 2000, createdAt = ISODate.string(Date()),
            )
            eventClips.clips += clip
            return json(obj("clip" to el(clip)), status = 201)
        }

        "DELETE" to ":eventId/clips/:clipId" -> {
            val clip = eventClips.clips.firstOrNull { it.id == clipId && it.eventId == eventId }
                ?: return error(404, "クリップが見つかりません")
            if (clip.residentId != myId) return error(403, "自分のクリップだけ削除できます")
            eventClips.clips.removeAll { it.id == clipId }
            return MockBackend.Reply(204, "")
        }
    }
    return notFound()
}

private fun MockBackend.summary(row: MockEventClipState.EventRow): EventSummary =
    EventSummary(row.id, row.title, row.eventDate, eventClips.clips.count { it.eventId == row.id })

/** 誰かが作ったイベントを 2 つ入れ、他の居住者が撮ったことにしたクリップを 3 本ずつ入れておく */
private fun MockBackend.seedEventsIfNeeded() {
    if (eventClips.seeded) return
    eventClips.seeded = true
    for ((daysAgo, title) in listOf(2 to "屋上BBQ", 9 to "餅つき大会")) {
        val date = DateUtil.dateKey(DateUtil.addDays(Date(), -daysAgo))
        val row = MockEventClipState.EventRow("event_seed$daysAgo", date, title)
        eventClips.events += row
        val authors = residents.filter { it.id != myId }.shuffled().take(3)
        authors.forEachIndexed { index, author ->
            val ref = ref(author.id) ?: return@forEachIndexed
            eventClips.clips += EventClip(
                id = "${MockBackend.sampleClipPrefix}${UUID.randomUUID().toString().take(8)}", eventId = row.id,
                residentId = author.id, author = ref, durationMs = 2000,
                createdAt = MockSeed.iso(minutesAgo = daysAgo * 1440 - index * 20),
            )
        }
    }
}
