package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.domain.DirectoryUser
import college.hlab.collegeapp.domain.InviteGroup
import college.hlab.collegeapp.domain.InviteSuggestion
import college.hlab.collegeapp.infrastructure.network.CalendarEventInput
import college.hlab.collegeapp.infrastructure.network.CalendarOption
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.PostConfig
import college.hlab.collegeapp.infrastructure.network.RoomOption
import college.hlab.collegeapp.infrastructure.network.calendarPostConfig
import college.hlab.collegeapp.infrastructure.network.createCalendarEvent
import college.hlab.collegeapp.infrastructure.network.createInviteGroup
import college.hlab.collegeapp.infrastructure.network.deleteInviteGroup
import college.hlab.collegeapp.infrastructure.network.inviteDirectory
import college.hlab.collegeapp.infrastructure.network.inviteGroups
import college.hlab.collegeapp.infrastructure.staticdata.MailingLists
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Web 版 `useAddEvent` の移植。投稿フォームの設定取得とイベント作成を担う */
class AddEventStore {
    companion object {
        /** GAS から設定を取れなかった場合のフォールバック（Web 版と同じ既定値） */
        val fallbackCalendars = listOf(
            CalendarOption("event", "000_イベントカレンダー"),
            CalendarOption("house", "001_ハウス/委員会"),
            CalendarOption("private", "プライベート"),
        )
    }

    var config by mutableStateOf<PostConfig?>(null)
        private set
    var configError by mutableStateOf<String?>(null)
        private set
    var submitting by mutableStateOf(false)
        private set

    val calendars: List<CalendarOption> get() = config?.calendars ?: fallbackCalendars
    val rooms: List<RoomOption> get() = config?.rooms ?: emptyList()

    suspend fun loadConfig() {
        if (config != null) return
        try {
            config = CollegeAPI.calendarPostConfig()
            configError = null
        } catch (e: Exception) {
            configError = e.message
        }
    }

    suspend fun createEvent(input: CalendarEventInput): CalendarEvent {
        submitting = true
        try {
            // プライベートは本人の Google カレンダーに作るので、本人の Google access token を渡す
            val googleToken = if (input.calendarKey == "private") AuthStore.shared.googleAccessToken() else null
            return CollegeAPI.createCalendarEvent(input, googleToken)
        } finally {
            submitting = false
        }
    }
}

/** Web 版 `useUserDirectory` + `useInviteGroups` の移植。招待先ピッカー用 */
class InvitePickerStore {
    var directory by mutableStateOf<List<DirectoryUser>>(emptyList())
        private set
    var groups by mutableStateOf<List<InviteGroup>>(emptyList())
        private set

    suspend fun load() = coroutineScope {
        val users = async { runCatching { CollegeAPI.inviteDirectory() }.getOrNull() }
        val myGroups = async { runCatching { CollegeAPI.inviteGroups() }.getOrNull() }
        directory = users.await() ?: emptyList()
        groups = myGroups.await() ?: emptyList()
    }

    suspend fun createGroup(name: String, emails: List<String>) {
        val created = CollegeAPI.createInviteGroup(name, emails)
        groups = groups + created
    }

    suspend fun deleteGroup(id: String) {
        CollegeAPI.deleteInviteGroup(id)
        groups = groups.filter { it.id != id }
    }

    /** Web 版と同じ: 登録ユーザー → メーリングリストの順に最大 8 件 */
    fun suggestions(query: String, selected: List<String>): List<InviteSuggestion> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()

        val users = directory
            .filter { it.email !in selected }
            .filter { it.display_name.lowercase().contains(q) || it.email.lowercase().contains(q) }
            .map { InviteSuggestion("${it.display_name}（${it.email}）", it.email) }

        val lists = MailingLists.all
            .filter { it.email !in selected }
            .filter { it.label.lowercase().contains(q) || it.email.lowercase().contains(q) }
            .map { InviteSuggestion("${it.label}（メーリングリスト）", it.email) }

        return (users + lists).take(8)
    }
}
