package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.domain.AvailabilityEntry
import college.hlab.collegeapp.domain.AvailabilityInvite
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.domain.DirectoryUser
import college.hlab.collegeapp.domain.InviteGroup
import college.hlab.collegeapp.domain.ResidentRef
import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Date

// 既存機能（いまひま・カレンダー招待・カレンダー）のエンドポイント。
// 以前は Supabase と Next.js の `/api/events*` が担っていたもの

// MARK: - いまひま

@Serializable
private data class HimaStatusDTO(
    val id: String,
    val resident: ResidentRef,
    val message: String,
    val expiresAt: String,
    val createdAt: String,
) {
    val entry: AvailabilityEntry
        get() = AvailabilityEntry(
            id = id, user_id = resident.id, display_name = resident.displayName,
            message = message, expires_at = expiresAt, created_at = createdAt,
        )
}

@Serializable
private data class HimaInviteDTO(
    val id: String,
    val inviter: ResidentRef,
    val message: String,
    val createdAt: String,
) {
    val invite: AvailabilityInvite
        get() = AvailabilityInvite(
            id = id, inviter_id = inviter.id, inviter_name = inviter.displayName,
            message = message, created_at = createdAt,
        )
}

@Serializable private data class HimaStatusesResponse(val statuses: List<HimaStatusDTO>)
@Serializable private data class HimaInvitesResponse(val invites: List<HimaInviteDTO>)

/** GET /hima-statuses — 期限内の表明（新しい順） */
suspend fun CollegeAPI.himaStatuses(): List<AvailabilityEntry> =
    send<HimaStatusesResponse>("/hima-statuses").statuses.map { it.entry }

/** PUT /hima-statuses/me — 表明する（既存の表明と、それへの誘いは消える） */
suspend fun CollegeAPI.postHima(message: String, expiresAt: Date) {
    send<Unit>("/hima-statuses/me", "PUT", json = buildJsonObject {
        put("message", message)
        put("expiresAt", ISODate.string(expiresAt))
    })
}

/** DELETE /hima-statuses/me */
suspend fun CollegeAPI.clearHima() {
    send<Unit>("/hima-statuses/me", "DELETE")
}

/** GET /hima-statuses/me/invites — 自分の表明に届いた誘い（新しい順） */
suspend fun CollegeAPI.himaInvites(): List<AvailabilityInvite> =
    send<HimaInvitesResponse>("/hima-statuses/me/invites").invites.map { it.invite }

/** POST /hima-statuses/:id/invites — 誘う */
suspend fun CollegeAPI.inviteHima(statusId: String, message: String) {
    send<Unit>("/hima-statuses/$statusId/invites", "POST", json = buildJsonObject { put("message", message) })
}

// MARK: - カレンダー招待

@Serializable private data class InviteDirectoryEntry(val id: String, val displayName: String, val email: String)
@Serializable private data class InviteDirectoryResponse(val users: List<InviteDirectoryEntry>)
@Serializable private data class InviteGroupsResponse(val groups: List<InviteGroup>)
@Serializable private data class InviteGroupResponse(val group: InviteGroup)

/** GET /invite-directory — 招待先の候補（居住者の名前とメールアドレス） */
suspend fun CollegeAPI.inviteDirectory(): List<DirectoryUser> =
    send<InviteDirectoryResponse>("/invite-directory").users.map { DirectoryUser(it.id, it.displayName, it.email) }

/** GET /invite-groups */
suspend fun CollegeAPI.inviteGroups(): List<InviteGroup> = send<InviteGroupsResponse>("/invite-groups").groups

/** POST /invite-groups */
suspend fun CollegeAPI.createInviteGroup(name: String, emails: List<String>): InviteGroup =
    send<InviteGroupResponse>("/invite-groups", "POST", json = buildJsonObject {
        put("name", name)
        put("emails", buildJsonArray { emails.forEach { add(JsonPrimitive(it)) } })
    }).group

/** DELETE /invite-groups/:id */
suspend fun CollegeAPI.deleteInviteGroup(id: String) {
    send<Unit>("/invite-groups/$id", "DELETE")
}

// MARK: - カレンダー

@Serializable
data class CalendarOption(val key: String, val name: String) {
    val id: String get() = key
}

@Serializable
data class RoomOption(val label: String, val email: String) {
    val id: String get() = email
}

@Serializable
data class PostConfig(val calendars: List<CalendarOption> = emptyList(), val rooms: List<RoomOption> = emptyList())

sealed class CalendarPage {
    /** 送った版が最新（手元のキャッシュをそのまま使ってよい） */
    object NotModified : CalendarPage()
    data class Page(val version: String, val events: List<CalendarEvent>, val hasMore: Boolean) : CalendarPage()
}

@Serializable
private data class CalendarEventsResponse(
    val notModified: Boolean = false,
    val version: String = "",
    val events: List<CalendarEvent>? = null,
    val hasMore: Boolean? = null,
)

/**
 * GET /calendar-events?from=&to=&version= — 共有カレンダーの予定（日本時間の日付。両端を含む）。
 * サーバーが 15 分ごとに GAS から取り直して D1 に溜めたもの。手元のキャッシュの版を送ると、
 * 変わっていなければ予定を返さずに `NotModified` になる
 */
suspend fun CollegeAPI.calendarEvents(from: String, to: String, version: String?): CalendarPage {
    val query = mutableListOf("from" to from, "to" to to)
    if (version != null) query += "version" to version
    val body = send<CalendarEventsResponse>("/calendar-events", query = query)
    if (body.notModified) return CalendarPage.NotModified
    return CalendarPage.Page(body.version, body.events ?: emptyList(), body.hasMore ?: false)
}

@Serializable private data class PostConfigResponse(val config: PostConfig)

/** GET /calendar-events/config — 投稿先カレンダーと ROOM の選択肢（「プライベート」込み） */
suspend fun CollegeAPI.calendarPostConfig(): PostConfig = send<PostConfigResponse>("/calendar-events/config").config

data class CalendarEventInput(
    val calendarKey: String,
    val title: String,
    val description: String,
    val location: String,
    val roomEmail: String,
    val attendees: List<String>,
    val isAllDay: Boolean,
    /** yyyy-MM-dd */
    val dateKey: String,
    val startISO: String,
    val endISO: String,
)

@Serializable private data class CalendarEventResponse(val event: CalendarEvent)

/**
 * POST /calendar-events — 共有カレンダー（event / house）は GAS 経由、プライベートは本人の Google カレンダーに作る。
 * プライベートのときだけ本人の Google access token を渡す
 */
suspend fun CollegeAPI.createCalendarEvent(input: CalendarEventInput, googleAccessToken: String?): CalendarEvent =
    send<CalendarEventResponse>("/calendar-events", "POST", json = buildJsonObject {
        put("calendarKey", input.calendarKey)
        put("title", input.title)
        put("description", input.description)
        put("location", input.location)
        put("roomEmail", input.roomEmail)
        put("attendees", buildJsonArray { input.attendees.forEach { add(JsonPrimitive(it)) } })
        put("isAllDay", input.isAllDay)
        put("dateKey", input.dateKey)
        put("startISO", input.startISO)
        put("endISO", input.endISO)
        putIfNotNull("googleAccessToken", googleAccessToken)
    }).event

@Serializable private data class MyEventIdsResponse(val eventIds: List<String>)

/** GET /calendar-events/mine — 自分が作ったイベントの ID（MY EVENT 用） */
suspend fun CollegeAPI.myCalendarEventIds(): List<String> = send<MyEventIdsResponse>("/calendar-events/mine").eventIds
