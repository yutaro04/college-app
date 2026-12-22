package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.domain.FreeSlot
import college.hlab.collegeapp.domain.HimaGathering
import college.hlab.collegeapp.domain.InviteWish
import college.hlab.collegeapp.domain.LikeMatch
import college.hlab.collegeapp.domain.PenPalLetter
import college.hlab.collegeapp.domain.PenPalThread
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.domain.WishInvitation
import college.hlab.collegeapp.infrastructure.mock.MockBackend.el
import college.hlab.collegeapp.infrastructure.mock.MockBackend.error
import college.hlab.collegeapp.infrastructure.mock.MockBackend.json
import college.hlab.collegeapp.infrastructure.mock.MockBackend.newId
import college.hlab.collegeapp.infrastructure.mock.MockBackend.nonEmpty
import college.hlab.collegeapp.infrastructure.mock.MockBackend.obj
import college.hlab.collegeapp.shared.ISODate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import java.util.Date

/** 交流機能のインメモリ状態（`0003_social.sql` のテーブルに対応） */
class MockSocialState {
    data class RecommendationRow(
        val id: String,
        val residentId: String,
        val name: String,
        val genre: Recommendation.Genre,
        val area: String?,
        val comment: String?,
        val url: String?,
        val createdAt: String,
    )

    data class LikeRow(
        val from: String,
        val to: String,
        var kind: String,
        var topic: String?,
        var createdAt: String,
    )

    data class WishRow(
        val id: String,
        val residentId: String,
        val title: String,
        val note: String?,
        val createdAt: String,
    )

    data class WishInvitationRow(
        val id: String,
        val wishId: String,
        val inviterId: String,
        val message: String,
        val createdAt: String,
    )

    data class SlotRow(
        val id: String,
        val residentId: String,
        val start: Date,
        val end: Date,
        val note: String?,
    )

    data class GatheringRow(
        val id: String,
        val hostId: String,
        val title: String,
        val location: String?,
        val start: Date,
        val end: Date,
        val capacity: Int?,
        val note: String?,
        val participantIds: MutableList<String>,
        var cancelled: Boolean = false,
    )

    data class ThreadRow(
        val id: String,
        val starterId: String,
        val partnerId: String,
        val starterAlias: String,
        val partnerAlias: String,
        val createdAt: String,
        var closedAt: String? = null,
    )

    data class LetterRow(
        val id: String,
        val threadId: String,
        val senderId: String,
        val body: String,
        val createdAt: String,
        var readAt: String? = null,
    )

    val recommendations = mutableListOf<RecommendationRow>()
    val likes = mutableListOf<LikeRow>()
    val wishes = mutableListOf<WishRow>()
    val wishInvitations = mutableListOf<WishInvitationRow>()
    val slots = mutableListOf<SlotRow>()
    val gatherings = mutableListOf<GatheringRow>()
    val threads = mutableListOf<ThreadRow>()
    val letters = mutableListOf<LetterRow>()
}

/** `residents/me/...` は `residents/:id/...` より先に置く（上から順に照合するため） */
private val socialRoutes = listOf(
    "recommendations",
    "residents/me/recommendations", "residents/me/recommendations/:id", "residents/:id/recommendations",
    "likes/discover", "likes/matches", "likes/received-count", "likes/:id",
    "invite-wishes", "invite-wishes/invitations", "invite-wishes/:id/invitations",
    "residents/me/invite-wishes", "residents/me/invite-wishes/:id",
    "free-slots", "residents/me/free-slots", "residents/me/free-slots/:id", "residents/:id/free-slots",
    "hima-gatherings", "hima-gatherings/:id", "hima-gatherings/:id/join",
    "pen-pals", "pen-pals/:id", "pen-pals/:id/letters", "pen-pals/:id/report",
)

/** 呼び出し元（`handle`）で lock 済み */
internal fun MockBackend.socialAPI(method: String, path: List<String>, query: HttpUrl, input: JsonObject): MockBackend.Reply {
    val (route, param) = match(path, socialRoutes)
    val id = param ?: ""
    val now = Date()
    val nowISO = ISODate.string(now)
    val week = 7 * 86_400_000L

    when (method to route) {
        // MARK: おすすめの店
        "GET" to "recommendations" -> {
            val genre = query.queryParameter("genre")
            val list = social.recommendations
                .filter { genre == null || it.genre.name == genre }
                .sortedByDescending { it.createdAt }
                .mapNotNull(::recommendation)
            return json(obj("recommendations" to el(list)))
        }

        "GET" to "residents/:id/recommendations" -> {
            val list = social.recommendations.filter { it.residentId == id }.mapNotNull(::recommendation)
            return json(obj("recommendations" to el(list)))
        }

        "POST" to "residents/me/recommendations" -> {
            val name = nonEmpty(input.str("name"))
            val genre = input.str("genre")?.let { g -> Recommendation.Genre.entries.firstOrNull { it.name == g } }
            if (name == null || genre == null) return error(400, "店名とジャンルを入力してください")
            val row = MockSocialState.RecommendationRow(
                newId("rec"), myId, name, genre,
                nonEmpty(input.str("area")), nonEmpty(input.str("comment")), nonEmpty(input.str("url")), nowISO,
            )
            social.recommendations += row
            return json(obj("recommendation" to el(recommendation(row)!!)), status = 201)
        }

        "DELETE" to "residents/me/recommendations/:id" -> {
            social.recommendations.removeAll { it.id == id && it.residentId == myId }
            return json(obj())
        }

        // MARK: 気になる
        "GET" to "likes/discover" -> {
            val decided = social.likes.filter { it.from == myId }.map { it.to }.toSet()
            val mine = residents.firstOrNull { it.id == myId }?.attributeIds?.toSet() ?: emptySet()
            val candidates = residents
                .filter { it.id != myId && it.id !in decided }
                .map { row -> row to row.attributeIds.filter(mine::contains) }
                .sortedByDescending { it.second.size }
                .mapNotNull { (row, shared) ->
                    resident(row.id)?.let { ResidentMatch(it, shared.mapNotNull(::attribute)) }
                }
            return json(obj("candidates" to el(candidates)))
        }

        "GET" to "likes/matches" -> return json(obj("matches" to el(likeMatches())))

        "GET" to "likes/received-count" -> {
            val count = social.likes.count { it.to == myId && it.kind == "like" }
            return json(obj("count" to JsonPrimitive(count)))
        }

        "PUT" to "likes/:id" -> {
            if (id == myId || ref(id) == null) return error(400, "相手が見つかりません")
            val kind = input.str("kind")
            if (kind != "like" && kind != "pass") return error(400, "kind は like か pass です")
            val topic = nonEmpty(input.str("topic"))
            val existing = social.likes.firstOrNull { it.from == myId && it.to == id }
            if (existing != null) {
                existing.kind = kind
                existing.topic = topic
                existing.createdAt = nowISO
            } else {
                social.likes += MockSocialState.LikeRow(myId, id, kind, topic, nowISO)
            }
            val matched = kind == "like" && social.likes.any { it.from == id && it.to == myId && it.kind == "like" }
            return json(obj("matched" to JsonPrimitive(matched)))
        }

        // MARK: 〇〇あったら誘って
        "GET" to "invite-wishes" -> {
            val residentId = query.queryParameter("residentId")
            val list = social.wishes
                .filter { residentId == null || it.residentId == residentId }
                .sortedByDescending { it.createdAt }
                .mapNotNull(::wish)
            return json(obj("wishes" to el(list)))
        }

        "GET" to "invite-wishes/invitations" -> {
            val myWishes = social.wishes.filter { it.residentId == myId }.associateBy { it.id }
            val list = social.wishInvitations
                .filter { myWishes[it.wishId] != null }
                .sortedByDescending { it.createdAt }
                .mapNotNull { row ->
                    ref(row.inviterId)?.let {
                        WishInvitation(row.id, myWishes.getValue(row.wishId).title, row.message, row.createdAt, it)
                    }
                }
            return json(obj("invitations" to el(list)))
        }

        "POST" to "invite-wishes/:id/invitations" -> {
            val target = social.wishes.firstOrNull { it.id == id } ?: return error(404, "見つかりません")
            if (target.residentId == myId) return error(400, "自分の「誘って」には誘えません")
            social.wishInvitations += MockSocialState.WishInvitationRow(
                newId("winv"), id, myId, nonEmpty(input.str("message")) ?: "誘いたいです！", nowISO,
            )
            return json(obj(), status = 201)
        }

        "POST" to "residents/me/invite-wishes" -> {
            val title = nonEmpty(input.str("title")) ?: return error(400, "内容を入力してください")
            val row = MockSocialState.WishRow(newId("wish"), myId, title, nonEmpty(input.str("note")), nowISO)
            social.wishes += row
            return json(obj("wish" to el(wish(row)!!)), status = 201)
        }

        "DELETE" to "residents/me/invite-wishes/:id" -> {
            social.wishes.removeAll { it.id == id && it.residentId == myId }
            return json(obj())
        }

        // MARK: 空き時間
        "GET" to "residents/:id/free-slots" -> {
            val horizon = Date(now.time + week)
            val list = social.slots
                .filter { it.residentId == id && it.end.after(now) && it.start.before(horizon) }
                .sortedBy { it.start }
                .map { freeSlot(it, withResident = false) }
            return json(obj("slots" to el(list)))
        }

        "GET" to "free-slots" -> {
            val from = ISODate.parse(query.queryParameter("from"))
            val to = ISODate.parse(query.queryParameter("to"))
            val horizon = Date(now.time + week)
            val list = social.slots
                .filter { it.residentId != myId }
                .filter { slot ->
                    if (from != null && to != null) !slot.start.after(from) && !slot.end.before(to)
                    else slot.end.after(now) && slot.start.before(horizon)
                }
                .sortedBy { it.start }
                .map { freeSlot(it, withResident = true) }
            return json(obj("slots" to el(list)))
        }

        "POST" to "residents/me/free-slots" -> {
            val start = ISODate.parse(input.str("startsAt"))
            val end = ISODate.parse(input.str("endsAt"))
            if (start == null || end == null || !end.after(start)) return error(400, "終了は開始より後にしてください")
            val row = MockSocialState.SlotRow(newId("slot"), myId, start, end, nonEmpty(input.str("note")))
            social.slots += row
            return json(obj("slot" to el(freeSlot(row, withResident = false))), status = 201)
        }

        "DELETE" to "residents/me/free-slots/:id" -> {
            social.slots.removeAll { it.id == id && it.residentId == myId }
            return json(obj())
        }

        // MARK: ひま募集
        "GET" to "hima-gatherings" -> {
            val list = social.gatherings
                .filter { !it.cancelled && it.end.after(now) }
                .sortedBy { it.start }
                .mapNotNull(::gathering)
            return json(obj("gatherings" to el(list)))
        }

        "POST" to "hima-gatherings" -> {
            val title = nonEmpty(input.str("title"))
            val start = ISODate.parse(input.str("startsAt"))
            val end = ISODate.parse(input.str("endsAt"))
            if (title == null || start == null || end == null || !end.after(start)) {
                return error(400, "タイトルと時間を正しく入力してください")
            }
            val row = MockSocialState.GatheringRow(
                newId("gath"), myId, title, nonEmpty(input.str("location")),
                start, end, input.int("capacity"), nonEmpty(input.str("note")), mutableListOf(),
            )
            social.gatherings += row
            scheduleJoin(row.id)
            return json(obj("gathering" to el(gathering(row)!!)), status = 201)
        }

        "DELETE" to "hima-gatherings/:id" -> {
            val row = social.gatherings.firstOrNull { it.id == id } ?: return error(404, "見つかりません")
            if (row.hostId != myId) return error(403, "主催者だけが取り消せます")
            row.cancelled = true
            return json(obj())
        }

        "POST" to "hima-gatherings/:id/join", "DELETE" to "hima-gatherings/:id/join" -> {
            val row = social.gatherings.firstOrNull { it.id == id && !it.cancelled } ?: return error(404, "見つかりません")
            if (method == "POST") {
                if (row.hostId == myId) return error(400, "主催者は参加者に数えません")
                if (myId !in row.participantIds) {
                    if (row.capacity != null && row.participantIds.size >= row.capacity) {
                        return error(409, "定員に達しています")
                    }
                    row.participantIds += myId
                }
            } else {
                row.participantIds.removeAll { it == myId }
            }
            return json(obj("gathering" to el(gathering(row)!!)))
        }

        // MARK: 匿名文通
        "GET" to "pen-pals" -> {
            val list = social.threads
                .filter { it.starterId == myId || it.partnerId == myId }
                .map(::thread)
                .sortedByDescending { it.lastLetter?.createdAt ?: it.createdAt }
            return json(obj("threads" to el(list)))
        }

        "POST" to "pen-pals" -> {
            val body = nonEmpty(input.str("body")) ?: return error(400, "手紙を書いてください")
            val busy = social.threads
                .filter { it.closedAt == null && (it.starterId == myId || it.partnerId == myId) }
                .flatMap { listOf(it.starterId, it.partnerId) }
                .toSet()
            val partner = residents.filter { it.id != myId && it.id !in busy }.randomOrNull()
                ?: return error(409, "いま手紙を受け取れる人がいません")
            val aliases = MockSeed.penNames.shuffled()
            val row = MockSocialState.ThreadRow(newId("pp"), myId, partner.id, aliases[0], aliases[1], nowISO)
            social.threads += row
            social.letters += MockSocialState.LetterRow(newId("ltr"), row.id, myId, body, nowISO)
            scheduleReply(row.id)
            return json(obj("thread" to el(thread(row))), status = 201)
        }

        "GET" to "pen-pals/:id/letters" -> {
            val row = myThread(id) ?: return error(404, "見つかりません")
            social.letters
                .filter { it.threadId == row.id && it.senderId != myId && it.readAt == null }
                .forEach { it.readAt = nowISO }
            val list = social.letters.filter { it.threadId == row.id }.sortedBy { it.createdAt }.map(::letter)
            return json(obj("letters" to el(list)))
        }

        "POST" to "pen-pals/:id/letters" -> {
            val row = myThread(id) ?: return error(404, "見つかりません")
            if (row.closedAt != null) return error(409, "この文通は終了しています")
            val body = nonEmpty(input.str("body")) ?: return error(400, "手紙を書いてください")
            val created = MockSocialState.LetterRow(newId("ltr"), row.id, myId, body, nowISO)
            social.letters += created
            scheduleReply(row.id)
            return json(obj("letter" to el(letter(created))), status = 201)
        }

        "PATCH" to "pen-pals/:id" -> {
            val row = social.threads.firstOrNull { it.id == id && (it.starterId == myId || it.partnerId == myId) }
                ?: return error(404, "見つかりません")
            row.closedAt = nowISO
            return json(obj())
        }

        "POST" to "pen-pals/:id/report" -> {
            myThread(id) ?: return error(404, "見つかりません")
            return json(obj(), status = 201)
        }
    }
    return notFound()
}

// MARK: - 行 → レスポンス

private fun MockBackend.recommendation(row: MockSocialState.RecommendationRow): Recommendation? =
    ref(row.residentId)?.let {
        Recommendation(row.id, row.name, row.genre, row.area, row.comment, row.url, row.createdAt, it)
    }

private fun MockBackend.wish(row: MockSocialState.WishRow): InviteWish? =
    ref(row.residentId)?.let { InviteWish(row.id, row.title, row.note, row.createdAt, it) }

private fun MockBackend.freeSlot(row: MockSocialState.SlotRow, withResident: Boolean): FreeSlot =
    FreeSlot(
        row.id, ISODate.string(row.start), ISODate.string(row.end), row.note,
        if (withResident) ref(row.residentId) else null,
    )

private fun MockBackend.gathering(row: MockSocialState.GatheringRow): HimaGathering? {
    val host = ref(row.hostId) ?: return null
    return HimaGathering(
        row.id, row.title, row.location, ISODate.string(row.start), ISODate.string(row.end),
        row.capacity, row.note, host, row.participantIds.mapNotNull(::ref),
    )
}

private fun MockBackend.likeMatches(): List<LikeMatch> =
    social.likes
        .filter { it.from == myId && it.kind == "like" }
        .mapNotNull { mine ->
            val theirs = social.likes.firstOrNull { it.from == mine.to && it.to == myId && it.kind == "like" }
                ?: return@mapNotNull null
            val other = ref(mine.to) ?: return@mapNotNull null
            LikeMatch(other, mine.topic, theirs.topic, maxOf(mine.createdAt, theirs.createdAt))
        }
        .sortedByDescending { it.matchedAt }

private fun MockBackend.myThread(id: String): MockSocialState.ThreadRow? =
    social.threads.firstOrNull { it.id == id && (it.starterId == myId || it.partnerId == myId) }

/** 自分から見たスレッド。相手の resident id・名前は含めない */
private fun MockBackend.thread(row: MockSocialState.ThreadRow): PenPalThread {
    val iAmStarter = row.starterId == myId
    val letters = social.letters.filter { it.threadId == row.id }.sortedBy { it.createdAt }
    return PenPalThread(
        id = row.id,
        myAlias = if (iAmStarter) row.starterAlias else row.partnerAlias,
        partnerAlias = if (iAmStarter) row.partnerAlias else row.starterAlias,
        createdAt = row.createdAt, closedAt = row.closedAt,
        lastLetter = letters.lastOrNull()?.let { letter(it) },
        unreadCount = letters.count { it.senderId != myId && it.readAt == null },
    )
}

private fun MockBackend.letter(row: MockSocialState.LetterRow): PenPalLetter =
    PenPalLetter(row.id, row.senderId == myId, row.body, row.createdAt)

// MARK: - モックならではの自動応答

/** 文通相手が少し後に返事をくれたことにする */
private fun MockBackend.scheduleReply(threadId: String) {
    scope.launch {
        delay(15_000)
        synchronized(lock) {
            val row = social.threads.firstOrNull { it.id == threadId } ?: return@synchronized
            if (row.closedAt != null) return@synchronized
            val partner = if (row.starterId == myId) row.partnerId else row.starterId
            social.letters += MockSocialState.LetterRow(
                newId("ltr"), threadId, partner, MockSeed.penPalReplies.random(), ISODate.string(Date()),
            )
        }
    }
}

/** 自分が立てた募集に、少し後に誰かが参加したことにする */
private fun MockBackend.scheduleJoin(gatheringId: String) {
    scope.launch {
        delay(10_000)
        synchronized(lock) {
            val row = social.gatherings.firstOrNull { it.id == gatheringId } ?: return@synchronized
            val joiner = residents.filter { it.id != myId }.randomOrNull() ?: return@synchronized
            row.participantIds += joiner.id
        }
    }
}
