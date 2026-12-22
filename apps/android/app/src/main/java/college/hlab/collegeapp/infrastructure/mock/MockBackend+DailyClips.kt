package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.domain.DailyClip
import college.hlab.collegeapp.domain.DailyClipCount
import college.hlab.collegeapp.infrastructure.mock.MockBackend.el
import college.hlab.collegeapp.infrastructure.mock.MockBackend.error
import college.hlab.collegeapp.infrastructure.mock.MockBackend.json
import college.hlab.collegeapp.infrastructure.mock.MockBackend.newId
import college.hlab.collegeapp.infrastructure.mock.MockBackend.obj
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import okhttp3.HttpUrl
import java.util.Date

/**
 * `/daily-clips`（日記の日常。1 人 1 日 3 本まで、みんなが見られる）。
 * モックのサーバーは動画本体もサムネイルも持たない。他の人のクリップ（と最初から入っている自分のクリップ）は ID を
 * `sampleClipPrefix` で始め、アプリ側（`DiaryStore`）がダウンロードの代わりにサンプル動画を作る。
 * 自分で投稿したものはアプリが手元に持っている
 */
internal fun MockBackend.dailyClipsAPI(method: String, path: List<String>, query: HttpUrl, body: ByteArray?): MockBackend.Reply {
    seedDailyClipsIfNeeded()
    val id = if (path.size > 1) path[1] else ""
    when {
        method == "GET" && path.size == 1 -> {
            val date = query.queryParameter("date") ?: ""
            return json(obj("clips" to el(dailyClips.filter { it.date == date }.sortedBy { it.createdAt })))
        }

        method == "GET" && path.size == 2 && id == "mine" -> {
            val list = dailyClips.filter { it.residentId == myId }.sortedWith(compareBy({ it.date }, { it.createdAt }))
            return json(obj("clips" to el(list)))
        }

        method == "GET" && path.size == 2 && id == "counts" -> {
            val from = query.queryParameter("from") ?: ""
            val to = query.queryParameter("to") ?: ""
            val counts = dailyClips.filter { it.date >= from && it.date <= to }
                .groupBy { it.date }
                .map { DailyClipCount(it.key, it.value.size) }
                .sortedBy { it.date }
            return json(obj("counts" to el(counts)))
        }

        method == "POST" && path.size == 1 -> {
            val date = multipartField("date", body) ?: return error(400, "date を yyyy-MM-dd で指定してください")
            if (dailyClips.count { it.residentId == myId && it.date == date } >= 3) {
                return error(409, "1 日に投稿できるのは 3 本までです")
            }
            val clip = DailyClip(
                id = newId("daily"), date = date, residentId = myId, author = ref(myId)!!,
                durationMs = 2000, hasThumbnail = true, createdAt = ISODate.string(Date()),
            )
            dailyClips += clip
            return json(obj("clip" to el(clip)), status = 201)
        }

        method == "DELETE" && path.size == 2 -> {
            val clip = dailyClips.firstOrNull { it.id == id } ?: return error(404, "クリップが見つかりません")
            if (clip.residentId != myId) return error(403, "自分のクリップだけ削除できます")
            dailyClips.removeAll { it.id == id }
            return MockBackend.Reply(204, "")
        }
    }
    return notFound()
}

/** 過去 2 週間、みんなが 0〜3 本ずつ撮ったことにする。自分はところどころ抜けて 1 本ずつ */
private fun MockBackend.seedDailyClipsIfNeeded() {
    if (dailyClipsSeeded) return
    dailyClipsSeeded = true
    val others = residents.filter { it.id != myId }
    for (offset in 1..14) {
        val date = DateUtil.dateKey(DateUtil.addDays(Date(), -offset))
        val authors = others.shuffled().take(offset % 4).toMutableList()
        if (offset !in listOf(4, 9)) residents.firstOrNull { it.id == myId }?.let { authors += it }
        authors.forEachIndexed { index, author ->
            val ref = ref(author.id) ?: return@forEachIndexed
            dailyClips += DailyClip(
                id = "${MockBackend.sampleClipPrefix}d$offset-$index", date = date, residentId = author.id, author = ref,
                durationMs = 2000, hasThumbnail = false,
                createdAt = MockSeed.iso(minutesAgo = offset * 1440 - index * 30),
            )
        }
    }
}
