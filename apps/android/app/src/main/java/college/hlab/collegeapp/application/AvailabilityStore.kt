package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.domain.AvailabilityEntry
import college.hlab.collegeapp.domain.AvailabilityInvite
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.clearHima
import college.hlab.collegeapp.infrastructure.network.himaInvites
import college.hlab.collegeapp.infrastructure.network.himaStatuses
import college.hlab.collegeapp.infrastructure.network.inviteHima
import college.hlab.collegeapp.infrastructure.network.postHima
import college.hlab.collegeapp.infrastructure.notifications.LocalNotifier
import kotlinx.coroutines.delay
import java.util.Date

/**
 * いまひま（「今ひま」の表明と、それへの「誘う」）。新 API の `/hima-statuses` を使う。
 *
 * 新着の誘いは 30 秒ごとのポーリングで検知する。ポーリングは `start()` を呼んだコルーチンの中で回るので、
 * 画面の LaunchedEffect から呼べば画面を離れたときに止まる（iOS の onDisappear → stop() と同じ）
 */
class AvailabilityStore {
    var entries by mutableStateOf<List<AvailabilityEntry>>(emptyList())
        private set
    var myEntry by mutableStateOf<AvailabilityEntry?>(null)
        private set
    var invites by mutableStateOf<List<AvailabilityInvite>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 新しい誘いを受け取ったときにトーストを出すためのコールバック */
    var onInviteReceived: ((String, String) -> Unit)? = null

    private var lastInviteID: String? = null

    // MARK: - ライフサイクル

    /** 取得してから、キャンセルされるまで 30 秒ごとに取り直す */
    suspend fun start() {
        if (AuthStore.shared.user == null) {
            loading = false
            return
        }
        fetchEntries()
        fetchInvites(notifyNew = false)
        while (true) {
            delay(30_000)
            fetchEntries()
            fetchInvites(notifyNew = true)
        }
    }

    // MARK: - 取得

    suspend fun fetchEntries() {
        error = null
        try {
            entries = CollegeAPI.himaStatuses()
            myEntry = entries.firstOrNull { it.user_id == AuthStore.shared.user?.id }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            error = e.message
        }
        loading = false
    }

    private suspend fun fetchInvites(notifyNew: Boolean) {
        if (AuthStore.shared.user == null) return
        val fetched = try {
            CollegeAPI.himaInvites()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return
        }

        // 前回の先頭より新しいものを新着とみなす（Web 版と同じ判定）
        val previousTop = lastInviteID
        if (notifyNew && previousTop != null && fetched.firstOrNull()?.id != previousTop) {
            for (invite in fetched) {
                if (invite.id == previousTop) break
                notify(invite)
            }
        }

        invites = fetched
        lastInviteID = fetched.firstOrNull()?.id
    }

    private fun notify(invite: AvailabilityInvite) {
        val body = if (invite.message.isEmpty()) {
            "${invite.inviter_name}さんが誘っています"
        } else {
            "${invite.inviter_name}さん: ${invite.message}"
        }
        LocalNotifier.show(AppContext.context, "ゆる募 / ひま", body, screen = "himaGathering")
        onInviteReceived?.invoke(invite.inviter_name, invite.message)
    }

    // MARK: - 更新

    /** 暇を表明する。既存の表明は置き換わる（紐づく誘いも消える） */
    suspend fun post(message: String, expiresAt: Date) {
        CollegeAPI.postHima(message.trim(), expiresAt)
        fetchEntries()
    }

    suspend fun clear() {
        CollegeAPI.clearHima()
        fetchEntries()
    }

    suspend fun invite(target: AvailabilityEntry, message: String) {
        CollegeAPI.inviteHima(target.id, message.trim())
    }
}
