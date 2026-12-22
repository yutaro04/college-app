package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.domain.FreeSlot
import college.hlab.collegeapp.domain.HimaGathering
import college.hlab.collegeapp.domain.InviteWish
import college.hlab.collegeapp.domain.LikeMatch
import college.hlab.collegeapp.domain.PenPalLetter
import college.hlab.collegeapp.domain.PenPalThread
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.domain.WishInvitation
import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import java.util.Date

// 交流機能（おすすめの店・気になる・誘って・空き時間・ひま募集・匿名文通）のエンドポイント

@Serializable private data class RecommendationsResponse(val recommendations: List<Recommendation>)
@Serializable private data class RecommendationResponse(val recommendation: Recommendation)
@Serializable private data class CandidatesResponse(val candidates: List<ResidentMatch>)
@Serializable private data class LikeMatchesResponse(val matches: List<LikeMatch>)
@Serializable private data class CountResponse(val count: Int)
@Serializable private data class MatchedResponse(val matched: Boolean)
@Serializable private data class WishesResponse(val wishes: List<InviteWish>)
@Serializable private data class WishResponse(val wish: InviteWish)
@Serializable private data class InvitationsResponse(val invitations: List<WishInvitation>)
@Serializable private data class SlotsResponse(val slots: List<FreeSlot>)
@Serializable private data class SlotResponse(val slot: FreeSlot)
@Serializable private data class GatheringsResponse(val gatherings: List<HimaGathering>)
@Serializable private data class GatheringResponse(val gathering: HimaGathering)
@Serializable private data class ThreadsResponse(val threads: List<PenPalThread>)
@Serializable private data class ThreadResponse(val thread: PenPalThread)
@Serializable private data class LettersResponse(val letters: List<PenPalLetter>)
@Serializable private data class LetterResponse(val letter: PenPalLetter)

// MARK: - おすすめの店

/** GET /recommendations?genre= */
suspend fun CollegeAPI.recommendations(genre: Recommendation.Genre? = null): List<Recommendation> =
    send<RecommendationsResponse>("/recommendations", query = genre?.let { listOf("genre" to it.name) } ?: emptyList())
        .recommendations

/** GET /residents/:id/recommendations */
suspend fun CollegeAPI.recommendations(residentId: String): List<Recommendation> =
    send<RecommendationsResponse>("/residents/$residentId/recommendations").recommendations

@Serializable
data class NewRecommendation(
    val name: String,
    val genre: Recommendation.Genre,
    val area: String? = null,
    val comment: String? = null,
    val url: String? = null,
)

/** POST /residents/me/recommendations */
suspend fun CollegeAPI.addRecommendation(input: NewRecommendation): Recommendation =
    send<RecommendationResponse>("/residents/me/recommendations", "POST", json = json.encodeToJsonElement(input))
        .recommendation

/** DELETE /residents/me/recommendations/:id */
suspend fun CollegeAPI.deleteRecommendation(id: String) {
    send<Unit>("/residents/me/recommendations/$id", "DELETE")
}

// MARK: - 気になる

/** GET /likes/discover — まだ振り分けていない人（共通点の多い順） */
suspend fun CollegeAPI.discover(): List<ResidentMatch> = send<CandidatesResponse>("/likes/discover").candidates

/** GET /likes/matches */
suspend fun CollegeAPI.likeMatches(): List<LikeMatch> = send<LikeMatchesResponse>("/likes/matches").matches

/** GET /likes/received-count */
suspend fun CollegeAPI.receivedLikeCount(): Int = send<CountResponse>("/likes/received-count").count

/** PUT /likes/:residentId — マッチが成立したら true */
suspend fun CollegeAPI.like(residentId: String, kind: String, topic: String?): Boolean =
    send<MatchedResponse>("/likes/$residentId", "PUT", json = buildJsonObject {
        put("kind", kind)
        putIfNotNull("topic", topic)
    }).matched

// MARK: - 〇〇あったら誘って

/** GET /invite-wishes?residentId= */
suspend fun CollegeAPI.inviteWishes(residentId: String? = null): List<InviteWish> =
    send<WishesResponse>("/invite-wishes", query = residentId?.let { listOf("residentId" to it) } ?: emptyList()).wishes

/** POST /residents/me/invite-wishes */
suspend fun CollegeAPI.addInviteWish(title: String, note: String?): InviteWish =
    send<WishResponse>("/residents/me/invite-wishes", "POST", json = buildJsonObject {
        put("title", title)
        putIfNotNull("note", note)
    }).wish

/** DELETE /residents/me/invite-wishes/:id */
suspend fun CollegeAPI.deleteInviteWish(id: String) {
    send<Unit>("/residents/me/invite-wishes/$id", "DELETE")
}

/** POST /invite-wishes/:id/invitations */
suspend fun CollegeAPI.inviteForWish(id: String, message: String) {
    send<Unit>("/invite-wishes/$id/invitations", "POST", json = buildJsonObject { put("message", message) })
}

/** GET /invite-wishes/invitations — 自分の「誘って」に届いた誘い */
suspend fun CollegeAPI.receivedWishInvitations(): List<WishInvitation> =
    send<InvitationsResponse>("/invite-wishes/invitations").invitations

// MARK: - 空き時間

/** GET /residents/:id/free-slots */
suspend fun CollegeAPI.freeSlots(residentId: String): List<FreeSlot> =
    send<SlotsResponse>("/residents/$residentId/free-slots").slots

/** GET /free-slots?from=&to= — 期間を指定すると、その時間帯をまるごと空けている人だけ返す */
suspend fun CollegeAPI.everyonesFreeSlots(from: Date? = null, to: Date? = null): List<FreeSlot> {
    val query = if (from != null && to != null) {
        listOf("from" to ISODate.string(from), "to" to ISODate.string(to))
    } else {
        emptyList()
    }
    return send<SlotsResponse>("/free-slots", query = query).slots
}

/** POST /residents/me/free-slots */
suspend fun CollegeAPI.addFreeSlot(start: Date, end: Date, note: String?): FreeSlot =
    send<SlotResponse>("/residents/me/free-slots", "POST", json = buildJsonObject {
        put("startsAt", ISODate.string(start))
        put("endsAt", ISODate.string(end))
        putIfNotNull("note", note)
    }).slot

/** DELETE /residents/me/free-slots/:id */
suspend fun CollegeAPI.deleteFreeSlot(id: String) {
    send<Unit>("/residents/me/free-slots/$id", "DELETE")
}

// MARK: - ひま募集

/** GET /hima-gatherings */
suspend fun CollegeAPI.himaGatherings(): List<HimaGathering> = send<GatheringsResponse>("/hima-gatherings").gatherings

@Serializable
data class NewGathering(
    val title: String,
    val location: String? = null,
    val startsAt: String,
    val endsAt: String,
    val capacity: Int? = null,
    val note: String? = null,
)

/** POST /hima-gatherings */
suspend fun CollegeAPI.createHimaGathering(input: NewGathering): HimaGathering =
    send<GatheringResponse>("/hima-gatherings", "POST", json = json.encodeToJsonElement(input)).gathering

/** DELETE /hima-gatherings/:id */
suspend fun CollegeAPI.cancelHimaGathering(id: String) {
    send<Unit>("/hima-gatherings/$id", "DELETE")
}

/** POST / DELETE /hima-gatherings/:id/join */
suspend fun CollegeAPI.setJoined(gatheringId: String, joined: Boolean): HimaGathering =
    send<GatheringResponse>("/hima-gatherings/$gatheringId/join", if (joined) "POST" else "DELETE").gathering

// MARK: - 匿名文通

/** GET /pen-pals */
suspend fun CollegeAPI.penPalThreads(): List<PenPalThread> = send<ThreadsResponse>("/pen-pals").threads

/** POST /pen-pals — 誰かに最初の手紙を出す（相手はサーバーがランダムに選ぶ） */
suspend fun CollegeAPI.startPenPal(body: String): PenPalThread =
    send<ThreadResponse>("/pen-pals", "POST", json = buildJsonObject { put("body", body) }).thread

/** GET /pen-pals/:id/letters */
suspend fun CollegeAPI.penPalLetters(threadId: String): List<PenPalLetter> =
    send<LettersResponse>("/pen-pals/$threadId/letters").letters

/** POST /pen-pals/:id/letters */
suspend fun CollegeAPI.sendPenPalLetter(threadId: String, body: String): PenPalLetter =
    send<LetterResponse>("/pen-pals/$threadId/letters", "POST", json = buildJsonObject { put("body", body) }).letter

/** PATCH /pen-pals/:id {action: "close"} */
suspend fun CollegeAPI.closePenPal(threadId: String) {
    send<Unit>("/pen-pals/$threadId", "PATCH", json = buildJsonObject { put("action", "close") })
}

/** POST /pen-pals/:id/report */
suspend fun CollegeAPI.reportPenPal(threadId: String, reason: String) {
    send<Unit>("/pen-pals/$threadId/report", "POST", json = buildJsonObject { put("reason", reason) })
}
