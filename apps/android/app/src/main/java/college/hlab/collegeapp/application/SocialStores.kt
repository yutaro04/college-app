package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.FreeSlot
import college.hlab.collegeapp.domain.HimaGathering
import college.hlab.collegeapp.domain.InviteWish
import college.hlab.collegeapp.domain.LikeMatch
import college.hlab.collegeapp.domain.PenPalLetter
import college.hlab.collegeapp.domain.PenPalThread
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.domain.WishInvitation
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.NewGathering
import college.hlab.collegeapp.infrastructure.network.NewRecommendation
import college.hlab.collegeapp.infrastructure.network.addFreeSlot
import college.hlab.collegeapp.infrastructure.network.addInviteWish
import college.hlab.collegeapp.infrastructure.network.addRecommendation
import college.hlab.collegeapp.infrastructure.network.cancelHimaGathering
import college.hlab.collegeapp.infrastructure.network.closePenPal
import college.hlab.collegeapp.infrastructure.network.createHimaGathering
import college.hlab.collegeapp.infrastructure.network.deleteFreeSlot
import college.hlab.collegeapp.infrastructure.network.deleteInviteWish
import college.hlab.collegeapp.infrastructure.network.deleteRecommendation
import college.hlab.collegeapp.infrastructure.network.discover
import college.hlab.collegeapp.infrastructure.network.everyonesFreeSlots
import college.hlab.collegeapp.infrastructure.network.freeSlots
import college.hlab.collegeapp.infrastructure.network.himaGatherings
import college.hlab.collegeapp.infrastructure.network.inviteForWish
import college.hlab.collegeapp.infrastructure.network.inviteWishes
import college.hlab.collegeapp.infrastructure.network.like
import college.hlab.collegeapp.infrastructure.network.likeMatches
import college.hlab.collegeapp.infrastructure.network.penPalLetters
import college.hlab.collegeapp.infrastructure.network.penPalThreads
import college.hlab.collegeapp.infrastructure.network.receivedLikeCount
import college.hlab.collegeapp.infrastructure.network.receivedWishInvitations
import college.hlab.collegeapp.infrastructure.network.recommendations
import college.hlab.collegeapp.infrastructure.network.reportPenPal
import college.hlab.collegeapp.infrastructure.network.sendPenPalLetter
import college.hlab.collegeapp.infrastructure.network.setJoined
import college.hlab.collegeapp.infrastructure.network.startPenPal
import college.hlab.collegeapp.shared.ISODate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Date

/** 読み込みの失敗を画面用のメッセージにする（キャンセルはそのまま投げ直す） */
private inline fun captureError(setError: (String?) -> Unit, block: () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        setError(e.message ?: "読み込みに失敗しました")
    }
}

/** おすすめの店（みんなの一覧 + 自分の登録） */
class RecommendationsStore {
    var all by mutableStateOf<List<Recommendation>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var genre by mutableStateOf<Recommendation.Genre?>(null)

    suspend fun load() {
        error = null
        captureError({ error = it }) { all = CollegeAPI.recommendations(genre) }
        loading = false
    }

    suspend fun add(input: NewRecommendation) {
        val created = CollegeAPI.addRecommendation(input)
        if (genre == null || genre == created.genre) all = listOf(created) + all
    }

    suspend fun delete(recommendation: Recommendation) {
        CollegeAPI.deleteRecommendation(recommendation.id)
        all = all.filter { it.id != recommendation.id }
    }
}

/** 気になる（マチアプ風のカード + 相互マッチ） */
class LikesStore {
    var candidates by mutableStateOf<List<ResidentMatch>>(emptyList())
        private set
    var matches by mutableStateOf<List<LikeMatch>>(emptyList())
        private set
    var receivedCount by mutableStateOf(0)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun load() {
        error = null
        captureError({ error = it }) {
            coroutineScope {
                val c = async { CollegeAPI.discover() }
                val m = async { CollegeAPI.likeMatches() }
                val n = async { CollegeAPI.receivedLikeCount() }
                candidates = c.await()
                matches = m.await()
                receivedCount = n.await()
            }
        }
        loading = false
    }

    /** 「気になる」を送る。マッチが成立したら相手を返す */
    suspend fun like(candidate: ResidentMatch, topic: String?): LikeMatch? {
        val matched = CollegeAPI.like(candidate.id, "like", topic)
        candidates = candidates.filter { it.id != candidate.id }
        if (!matched) return null
        matches = runCatching { CollegeAPI.likeMatches() }.getOrDefault(matches)
        return matches.firstOrNull { it.id == candidate.id }
    }

    suspend fun pass(candidate: ResidentMatch) {
        CollegeAPI.like(candidate.id, "pass", null)
        candidates = candidates.filter { it.id != candidate.id }
    }
}

/** 「〇〇あったら誘って」 */
class InviteWishesStore {
    var wishes by mutableStateOf<List<InviteWish>>(emptyList())
        private set
    var receivedInvitations by mutableStateOf<List<WishInvitation>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun load() {
        error = null
        captureError({ error = it }) {
            coroutineScope {
                val w = async { CollegeAPI.inviteWishes() }
                val i = async { CollegeAPI.receivedWishInvitations() }
                wishes = w.await()
                receivedInvitations = i.await()
            }
        }
        loading = false
    }

    fun mine(myId: String?): List<InviteWish> = wishes.filter { it.resident.id == myId }

    suspend fun add(title: String, note: String) {
        val trimmed = note.trim()
        val created = CollegeAPI.addInviteWish(title, trimmed.ifEmpty { null })
        wishes = listOf(created) + wishes
    }

    suspend fun delete(wish: InviteWish) {
        CollegeAPI.deleteInviteWish(wish.id)
        wishes = wishes.filter { it.id != wish.id }
    }

    suspend fun invite(wish: InviteWish, message: String) {
        CollegeAPI.inviteForWish(wish.id, message)
    }
}

/** 空き時間とひま募集 */
class HimaPlanStore {
    var gatherings by mutableStateOf<List<HimaGathering>>(emptyList())
        private set
    /** みんなの空き時間（今後 7 日間） */
    var everyonesSlots by mutableStateOf<List<FreeSlot>>(emptyList())
        private set
    var mySlots by mutableStateOf<List<FreeSlot>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun load(myId: String?) {
        error = null
        captureError({ error = it }) {
            coroutineScope {
                val g = async { CollegeAPI.himaGatherings() }
                val e = async { CollegeAPI.everyonesFreeSlots() }
                gatherings = g.await()
                everyonesSlots = e.await()
                if (myId != null) mySlots = CollegeAPI.freeSlots(myId)
            }
        }
        loading = false
    }

    /** その時間帯をまるごと空けている人 */
    suspend fun freeResidents(from: Date, to: Date): List<FreeSlot> =
        try {
            CollegeAPI.everyonesFreeSlots(from, to)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

    suspend fun create(input: NewGathering) {
        val created = CollegeAPI.createHimaGathering(input)
        gatherings = (gatherings + created).sortedBy { it.startsAt }
    }

    suspend fun cancel(gathering: HimaGathering) {
        CollegeAPI.cancelHimaGathering(gathering.id)
        gatherings = gatherings.filter { it.id != gathering.id }
    }

    suspend fun setJoined(gathering: HimaGathering, joined: Boolean) {
        val updated = CollegeAPI.setJoined(gathering.id, joined)
        gatherings = gatherings.map { if (it.id == updated.id) updated else it }
    }

    suspend fun addSlot(start: Date, end: Date, note: String) {
        val trimmed = note.trim()
        val created = CollegeAPI.addFreeSlot(start, end, trimmed.ifEmpty { null })
        mySlots = (mySlots + created).sortedBy { it.startsAt }
    }

    suspend fun deleteSlot(slot: FreeSlot) {
        CollegeAPI.deleteFreeSlot(slot.id)
        mySlots = mySlots.filter { it.id != slot.id }
    }
}

/** 匿名文通 */
class PenPalStore {
    var threads by mutableStateOf<List<PenPalThread>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val unreadCount: Int get() = threads.sumOf { it.unreadCount }

    suspend fun load() {
        error = null
        captureError({ error = it }) { threads = CollegeAPI.penPalThreads() }
        loading = false
    }

    suspend fun start(letter: String) {
        val created = CollegeAPI.startPenPal(letter)
        threads = listOf(created) + threads
    }

    suspend fun letters(threadId: String): List<PenPalLetter> {
        val letters = CollegeAPI.penPalLetters(threadId)
        // 取得したら既読になるので一覧側の未読数も消す
        threads = threads.map { if (it.id == threadId) it.copy(unreadCount = 0) else it }
        return letters
    }

    suspend fun send(threadId: String, body: String): PenPalLetter {
        val letter = CollegeAPI.sendPenPalLetter(threadId, body)
        threads = threads.map { if (it.id == threadId) it.copy(lastLetter = letter) else it }
        return letter
    }

    suspend fun close(threadId: String) {
        CollegeAPI.closePenPal(threadId)
        val now = ISODate.string(Date())
        threads = threads.map { if (it.id == threadId) it.copy(closedAt = now) else it }
    }

    suspend fun report(threadId: String, reason: String) {
        CollegeAPI.reportPenPal(threadId, reason)
    }
}
