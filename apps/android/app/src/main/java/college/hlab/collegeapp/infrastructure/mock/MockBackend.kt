package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.domain.AttributeCategory
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.domain.CoffeeChatRequest
import college.hlab.collegeapp.domain.DailyClip
import college.hlab.collegeapp.domain.InviteGroup
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.domain.ResidentAttribute
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.domain.ResidentRef
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * モックモードのインメモリ「サーバー」。
 *
 * 状態はアプリ起動中だけメモリに保持する（プロセスを作り直すと `MockSeed` の初期データに戻る）。
 * レスポンスの形は `services/api` の実装（未実装分は README の API 設計）に合わせている。
 * iOS の MockBackend.swift と同じ JSON を返す
 */
object MockBackend {
    /** モックのサーバーは動画本体を持たない。他の人のクリップは ID をこれで始め、アプリ側がサンプル動画を作る */
    const val sampleClipPrefix = "sample-"

    data class Reply(val status: Int, val body: String)

    /** 図鑑の居住者（サーバー側の行に相当） */
    data class ResidentRow(
        val id: String,
        var displayName: String,
        var email: String,
        var bio: String?,
        val attributeIds: MutableList<String>,
        /** プロフィール画像。モックは画像をキャッシュフォルダに置き、file:// の URL で持つ */
        var avatarUrl: String? = null,
    )

    internal val lock = Any()
    /** 「少し後に誰かが反応した」ことにする自動応答用 */
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val categories: List<AttributeCategory> = MockSeed.categories
    private val attributes = mutableListOf<ResidentAttribute>()
    internal val residents = mutableListOf<ResidentRow>()
    private val coffeeChats = mutableListOf<CoffeeChatRequest>()
    internal val events: MutableList<CalendarEvent> = MockSeed.events()
    /** いまひま・カレンダー招待・MY EVENT（`/hima-statuses` `/invite-groups` `/calendar-events`） */
    private val himaStatuses = MockSeed.himaStatuses().toMutableList()
    private val himaInvites = mutableListOf<MockSeed.HimaInviteRow>()
    private val inviteGroups = MockSeed.inviteGroups.toMutableList()
    private val createdEventIds = mutableListOf<String>()
    /** カレンダーの予定の版（予定が変わったときだけ進む。`GET /calendar-events` の version） */
    private var calendarVersion = ISODate.string(Date())
    /** 交流機能の状態（`MockBackend+Social.kt`） */
    internal val social: MockSocialState
    /** 日記のイベントクリップの状態（`MockBackend+Events.kt`） */
    internal val eventClips = MockEventClipState()
    /** 日記の日常クリップ（動画本体は持たない）。最初に使われたときにサンプルを入れる */
    internal val dailyClips = mutableListOf<DailyClip>()
    internal var dailyClipsSeeded = false
    /** ランドリーの使用状況（`MockBackend+Laundry.kt`） */
    internal val laundry = MockLaundryState()

    init {
        for (seed in MockSeed.residents) {
            val ids = seed.attributes.map { findOrCreateAttribute(it.first, it.second).id }
            residents += ResidentRow(seed.id, seed.name, seed.email, seed.bio, ids.toMutableList())
        }
        social = MockSeed.social(Date())
        MockSeed.coffeeChats.forEach { seed ->
            val requester = ref(seed.from) ?: return@forEach
            val recipient = ref(seed.to) ?: return@forEach
            coffeeChats += CoffeeChatRequest(
                id = seed.id, requesterId = seed.from, recipientId = seed.to, status = seed.status,
                message = seed.message, createdAt = MockSeed.iso(minutesAgo = seed.minutesAgo),
                respondedAt = if (seed.status == CoffeeChatRequest.Status.pending) null else MockSeed.iso(minutesAgo = seed.minutesAgo / 2),
                requester = requester, recipient = recipient,
            )
        }
    }

    val myId: String get() = MockSeed.myId

    // MARK: - ルーティング

    fun handle(method: String, url: HttpUrl, body: ByteArray?): Reply = synchronized(lock) {
        val segments = url.pathSegments.filter { it.isNotEmpty() }
        collegeAPI(method, segments, url, body)
    }

    // MARK: - services/api（図鑑・属性・コヒチャ）

    private fun collegeAPI(method: String, path: List<String>, query: HttpUrl, body: ByteArray?): Reply {
        val input: JsonObject = body
            ?.takeIf { it.isNotEmpty() && it[0] == '{'.code.toByte() }
            ?.let { runCatching { CollegeAPI.json.parseToJsonElement(String(it)).jsonObject }.getOrNull() }
            ?: JsonObject(emptyMap())

        val (route, param) = match(path, collegeRoutes)
        when (method to route) {
            "GET" to "health" -> return json(obj("ok" to JsonPrimitive(true)))

            "GET" to "calendar-events" -> {
                if (query.queryParameter("version") == calendarVersion) {
                    return json(obj("notModified" to JsonPrimitive(true), "version" to JsonPrimitive(calendarVersion)))
                }
                val from = query.queryParameter("from") ?: ""
                val to = query.queryParameter("to") ?: "9999"
                val page = events.filter { it.dateKey >= from && it.dateKey <= to }.sortedBy { it.startISO }
                val syncEnd = DateUtil.dateKey(DateUtil.addDays(Date(), 60))
                return json(obj(
                    "notModified" to JsonPrimitive(false),
                    "version" to JsonPrimitive(calendarVersion),
                    "events" to el(page),
                    "hasMore" to JsonPrimitive(to < syncEnd),
                ))
            }

            "GET" to "auth/me", "GET" to "residents/me" ->
                return json(obj("email" to JsonPrimitive(MockSeed.myEmail), "resident" to el(resident(myId)!!)))

            "GET" to "attribute-categories" -> return json(obj("categories" to el(categories)))

            "GET" to "attributes" -> {
                val q = normalize(query.queryParameter("q") ?: "")
                val key = query.queryParameter("categoryKey")
                val hits = attributes
                    .filter { key == null || it.categoryKey == key }
                    .filter { q.isEmpty() || normalize(it.value).contains(q) }
                return json(obj("attributes" to el(hits.take(100))))
            }

            "GET" to "residents" -> {
                val q = normalize(query.queryParameter("q") ?: "")
                val attributeIds = query.queryParameterValues("attributeId").filterNotNull().toSet()
                val key = query.queryParameter("categoryKey")
                val hits = residents
                    .filter { q.isEmpty() || normalize(it.displayName).contains(q) || attributesMatch(it, q) }
                    .filter { attributeIds.isEmpty() || it.attributeIds.any(attributeIds::contains) }
                    .filter { row -> key == null || row.attributeIds.any { attribute(it)?.categoryKey == key } }
                    .mapNotNull { resident(it.id) }
                return json(obj("residents" to el(hits)))
            }

            "GET" to "residents/matches" -> {
                val me = residents.firstOrNull { it.id == myId } ?: return notFound()
                val mine = me.attributeIds.toSet()
                val matches = residents
                    .filter { it.id != myId }
                    .map { row -> row to row.attributeIds.filter(mine::contains) }
                    .filter { it.second.isNotEmpty() }
                    .sortedByDescending { it.second.size }
                    .mapNotNull { (row, shared) ->
                        resident(row.id)?.let { ResidentMatch(it, shared.mapNotNull(::attribute)) }
                    }
                return json(obj("matches" to el(matches)))
            }

            "PATCH" to "residents/me" -> {
                val row = residents.firstOrNull { it.id == myId } ?: return notFound()
                input.str("displayName")?.takeIf { it.isNotEmpty() }?.let { row.displayName = it }
                input.str("bio")?.let { row.bio = it }
                return json(obj("resident" to el(resident(myId)!!)))
            }

            "PUT" to "residents/me/avatar" -> {
                val row = residents.firstOrNull { it.id == myId } ?: return notFound()
                val jpeg = multipartFile("file", body) ?: return error(400, "画像ファイル（file）を添えてください")
                // モックは画像を置くサーバーが無いので、端末のキャッシュに置いて file:// の URL を返す
                val dir = File(AppContext.context.cacheDir, "mock-avatars").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val file = File(dir, "${UUID.randomUUID()}.jpg").apply { writeBytes(jpeg) }
                row.avatarUrl = file.toURI().toString()
                return json(obj("resident" to el(resident(myId)!!)))
            }

            "DELETE" to "residents/me/avatar" -> {
                val row = residents.firstOrNull { it.id == myId } ?: return notFound()
                row.avatarUrl = null
                return json(obj("resident" to el(resident(myId)!!)))
            }

            "GET" to "residents/me/attributes" ->
                return json(obj("attributes" to el(resident(myId)?.attributes ?: emptyList())))

            "POST" to "residents/me/attributes" -> {
                val key = input.str("categoryKey")
                val value = input.str("value")?.trim()
                if (key == null || categories.none { it.key == key } || value.isNullOrEmpty()) {
                    return error(400, "カテゴリと値を指定してください")
                }
                val attr = findOrCreateAttribute(key, value)
                residents.firstOrNull { it.id == myId }?.let {
                    if (attr.id !in it.attributeIds) it.attributeIds += attr.id
                }
                return json(obj("attribute" to el(attr)))
            }

            "DELETE" to "residents/me/attributes/:id" -> {
                residents.firstOrNull { it.id == myId }?.attributeIds?.removeAll { it == param }
                return json(obj())
            }

            "GET" to "residents/:id" -> {
                val found = resident(param ?: "") ?: return error(404, "居住者が見つかりません")
                return json(obj("resident" to el(found)))
            }

            "GET" to "coffee-chat-requests" -> {
                val box = query.queryParameter("box") ?: "received"
                val status = query.queryParameter("status")
                val list = coffeeChats
                    .filter { if (box == "sent") it.requesterId == myId else it.recipientId == myId }
                    .filter { status == null || it.status.name == status }
                    .sortedByDescending { it.createdAt }
                return json(obj("requests" to el(list)))
            }

            "POST" to "coffee-chat-requests" -> {
                val recipientId = input.str("recipientId")
                val recipient = recipientId?.let(::ref) ?: return error(400, "申請先が見つかりません")
                if (recipientId == myId) return error(400, "自分には申請できません")
                val duplicated = coffeeChats.any {
                    it.status == CoffeeChatRequest.Status.pending &&
                        setOf(it.requesterId, it.recipientId) == setOf(myId, recipientId)
                }
                if (duplicated) return error(409, "すでに返事待ちの申請があります")
                val created = CoffeeChatRequest(
                    id = newId("req"), requesterId = myId, recipientId = recipientId,
                    status = CoffeeChatRequest.Status.pending, message = input.str("message")?.takeIf { it.isNotEmpty() },
                    createdAt = ISODate.string(Date()), respondedAt = null,
                    requester = ref(myId)!!, recipient = recipient,
                )
                coffeeChats += created
                return json(obj("request" to el(created)), status = 201)
            }

            "PATCH" to "coffee-chat-requests/:id" -> {
                val index = coffeeChats.indexOfFirst { it.id == param }
                if (index < 0) return error(404, "申請が見つかりません")
                val request = coffeeChats[index]
                if (request.status != CoffeeChatRequest.Status.pending) return error(409, "この申請はすでに処理済みです")
                val action = input.str("action")
                val next = when {
                    action == "accept" && request.recipientId == myId -> CoffeeChatRequest.Status.accepted
                    action == "decline" && request.recipientId == myId -> CoffeeChatRequest.Status.declined
                    action == "cancel" && request.requesterId == myId -> CoffeeChatRequest.Status.cancelled
                    else -> return error(403, "この操作はできません")
                }
                coffeeChats[index] = request.copy(status = next, respondedAt = ISODate.string(Date()))
                return json(obj("request" to el(coffeeChats[index])))
            }
        }
        if (path.firstOrNull() == "events") return eventsAPI(method, path, query, input)
        if (path.firstOrNull() == "daily-clips") return dailyClipsAPI(method, path, query, body)
        if (path.firstOrNull() == "laundry-machines") return laundryAPI(method, path, input)
        legacyAPI(method, route, param, input)?.let { return it }
        return socialAPI(method, path, query, input)
    }

    /** 上から順に照合するので、`residents/matches` のような固定パスは `:id` より先に置く */
    private val collegeRoutes = listOf(
        "health", "auth/me", "attribute-categories", "attributes",
        "residents", "residents/matches", "residents/me",
        "residents/me/attributes", "residents/me/attributes/:id", "residents/me/avatar", "residents/:id",
        "coffee-chat-requests", "coffee-chat-requests/:id",
        "hima-statuses", "hima-statuses/me", "hima-statuses/me/invites", "hima-statuses/:id/invites",
        "invite-groups", "invite-groups/:id", "invite-directory",
        "calendar-events", "calendar-events/config", "calendar-events/mine",
    )

    /** パスをルート定義に照合し、(ルート, `:id` の値) を返す */
    internal fun match(path: List<String>, routes: List<String>): Pair<String, String?> {
        for (route in routes) {
            val template = route.split("/")
            if (template.size != path.size) continue
            var param: String? = null
            val ok = template.zip(path).all { (t, p) ->
                if (t == ":id") {
                    param = p; true
                } else {
                    t == p
                }
            }
            if (ok) return route to param
        }
        return "" to null
    }

    internal fun resident(id: String): Resident? {
        val row = residents.firstOrNull { it.id == id } ?: return null
        return Resident(row.id, row.displayName, row.avatarUrl, row.bio, row.attributeIds.mapNotNull(::attribute))
    }

    /** multipart の本文からファイルの中身を取り出す（モックでプロフィール画像を読むためだけの簡易版） */
    private fun multipartFile(name: String, body: ByteArray?): ByteArray? {
        body ?: return null
        val header = indexOf(body, "name=\"$name\"".toByteArray(), 0)
        if (header < 0) return null
        val startMarker = indexOf(body, "\r\n\r\n".toByteArray(), header)
        if (startMarker < 0) return null
        val start = startMarker + 4
        val end = indexOf(body, "\r\n--".toByteArray(), start)
        if (end < 0) return null
        return body.copyOfRange(start, end)
    }

    private fun indexOf(data: ByteArray, pattern: ByteArray, from: Int): Int {
        outer@ for (i in from..data.size - pattern.size) {
            for (j in pattern.indices) if (data[i + j] != pattern[j]) continue@outer
            return i
        }
        return -1
    }

    /** multipart の本文からテキストの項目を取り出す（モックで date を読むためだけの簡易版） */
    internal fun multipartField(name: String, body: ByteArray?): String? {
        body ?: return null
        val text = String(body, 0, minOf(body.size, 4096), Charsets.ISO_8859_1)
        val marker = "name=\"$name\"\r\n\r\n"
        val start = text.indexOf(marker).takeIf { it >= 0 }?.plus(marker.length) ?: return null
        val end = text.indexOf("\r\n", start).takeIf { it >= 0 } ?: return null
        return text.substring(start, end)
    }

    internal fun ref(id: String): ResidentRef? =
        residents.firstOrNull { it.id == id }?.let { ResidentRef(it.id, it.displayName, it.avatarUrl) }

    internal fun attribute(id: String): ResidentAttribute? = attributes.firstOrNull { it.id == id }

    private fun attributesMatch(row: ResidentRow, q: String): Boolean =
        row.attributeIds.any { id -> attribute(id)?.let { normalize(it.value).contains(q) } ?: false }

    /** services/api の `normalized_value` 相当（大文字小文字・前後空白の揺れを吸収） */
    private fun normalize(value: String): String = value.trim().lowercase()

    private fun findOrCreateAttribute(categoryKey: String, value: String): ResidentAttribute {
        attributes.firstOrNull { it.categoryKey == categoryKey && normalize(it.value) == normalize(value) }?.let { return it }
        val created = ResidentAttribute("attr_${attributes.size + 1}", categoryKey, value)
        attributes += created
        return created
    }

    // MARK: - いまひま・カレンダー招待・カレンダー（旧 Supabase / Next.js）

    private fun legacyAPI(method: String, route: String, param: String?, input: JsonObject): Reply? {
        when (method to route) {
            "GET" to "hima-statuses" -> {
                val now = Date()
                val statuses = himaStatuses.filter { it.expiresAt.after(now) }
                    .sortedByDescending { it.createdAt }
                    .mapNotNull(::himaStatusJSON)
                return json(obj("statuses" to JsonArray(statuses)))
            }

            "PUT" to "hima-statuses/me" -> {
                val expires = ISODate.parse(input.str("expiresAt") ?: "")
                if (expires == null || !expires.after(Date())) return error(400, "期限が不正です")
                clearMyHima()
                val row = MockSeed.HimaStatusRow(
                    UUID.randomUUID().toString(), myId, input.str("message") ?: "", expires, Date(),
                )
                himaStatuses += row
                scheduleInviteForMe(row.id)
                return json(obj("status" to (himaStatusJSON(row) ?: obj())))
            }

            "DELETE" to "hima-statuses/me" -> {
                clearMyHima()
                return Reply(204, "")
            }

            "GET" to "hima-statuses/me/invites" -> {
                val mine = himaStatuses.filter { it.residentId == myId }.map { it.id }.toSet()
                val invites = himaInvites.filter { it.statusId in mine }
                    .sortedByDescending { it.createdAt }
                    .take(50)
                    .mapNotNull { invite ->
                        val inviter = ref(invite.inviterId) ?: return@mapNotNull null
                        obj(
                            "id" to JsonPrimitive(invite.id), "inviter" to refJSON(inviter),
                            "message" to JsonPrimitive(invite.message),
                            "createdAt" to JsonPrimitive(ISODate.string(invite.createdAt)),
                        )
                    }
                return json(obj("invites" to JsonArray(invites)))
            }

            "POST" to "hima-statuses/:id/invites" -> {
                val status = himaStatuses.firstOrNull { it.id == param && it.expiresAt.after(Date()) }
                    ?: return error(404, "この「ひま」はもう終わっています")
                if (status.residentId == myId) return error(400, "自分には誘えません")
                val invite = MockSeed.HimaInviteRow(
                    UUID.randomUUID().toString(), status.id, myId, input.str("message") ?: "", Date(),
                )
                himaInvites += invite
                return json(obj("invite" to obj("id" to JsonPrimitive(invite.id))), status = 201)
            }

            "GET" to "invite-directory" -> {
                val users = residents.map {
                    obj("id" to JsonPrimitive(it.id), "displayName" to JsonPrimitive(it.displayName), "email" to JsonPrimitive(it.email))
                }
                return json(obj("users" to JsonArray(users)))
            }

            "GET" to "invite-groups" -> return json(obj("groups" to el(inviteGroups)))

            "POST" to "invite-groups" -> {
                val group = InviteGroup(
                    UUID.randomUUID().toString(), input.str("name") ?: "", input.strList("emails"),
                )
                inviteGroups += group
                return json(obj("group" to el(group)), status = 201)
            }

            "DELETE" to "invite-groups/:id" -> {
                inviteGroups.removeAll { it.id == param }
                return Reply(204, "")
            }

            "POST" to "calendar-events" -> {
                val dateKey = input.str("dateKey") ?: DateUtil.dateKey(Date())
                val startISO = input.str("startISO") ?: ""
                val endISO = input.str("endISO") ?: ""
                val calendarKey = input.str("calendarKey") ?: "event"
                val event = CalendarEvent(
                    id = newId("evt"),
                    calendarName = MockSeed.calendarName(calendarKey),
                    title = input.str("title") ?: "",
                    description = input.str("description") ?: "",
                    location = input.str("location") ?: "",
                    startISO = startISO, endISO = endISO, dateKey = dateKey,
                    startTime = MockSeed.hhmm(startISO), endTime = MockSeed.hhmm(endISO),
                    displayDate = MockSeed.displayDate(dateKey),
                    isAllDay = input.bool("isAllDay") ?: false,
                    color = if (calendarKey == "private") "#4285F4" else "#CB1B3B",
                )
                events += event
                calendarVersion = ISODate.string(Date())
                createdEventIds += event.id
                return json(obj("event" to el(event)), status = 201)
            }

            "GET" to "calendar-events/config" -> return json(obj("config" to MockSeed.postConfig))

            "GET" to "calendar-events/mine" -> return json(obj("eventIds" to el(createdEventIds.toList())))
        }
        return null
    }

    private fun himaStatusJSON(row: MockSeed.HimaStatusRow): JsonObject? {
        val resident = ref(row.residentId) ?: return null
        return obj(
            "id" to JsonPrimitive(row.id), "resident" to refJSON(resident), "message" to JsonPrimitive(row.message),
            "expiresAt" to JsonPrimitive(ISODate.string(row.expiresAt)),
            "createdAt" to JsonPrimitive(ISODate.string(row.createdAt)),
        )
    }

    private fun refJSON(ref: ResidentRef): JsonObject = obj(
        "id" to JsonPrimitive(ref.id), "displayName" to JsonPrimitive(ref.displayName),
        "avatarUrl" to (ref.avatarUrl?.let(::JsonPrimitive) ?: JsonNull),
    )

    /** 自分の表明と、それへの誘いを消す（サーバーの ON DELETE CASCADE 相当） */
    private fun clearMyHima() {
        val mine = himaStatuses.filter { it.residentId == myId }.map { it.id }.toSet()
        himaStatuses.removeAll { it.id in mine }
        himaInvites.removeAll { it.statusId in mine }
    }

    /**
     * 自分が「ひま」を表明したら、少し後に誰かから誘いが届いたことにする
     * （ポーリングで新着として検知され、トースト + ローカル通知が出る）
     */
    private fun scheduleInviteForMe(statusId: String) {
        scope.launch {
            delay(10_000)
            synchronized(lock) {
                if (himaStatuses.none { it.id == statusId }) return@synchronized
                val (inviterId, message) = MockSeed.himaInviters.random()
                himaInvites += MockSeed.HimaInviteRow(UUID.randomUUID().toString(), statusId, inviterId, message, Date())
            }
        }
    }

    // MARK: - レスポンス生成

    internal inline fun <reified T> el(value: T): JsonElement = CollegeAPI.json.encodeToJsonElement(value)

    internal fun obj(vararg pairs: Pair<String, JsonElement>): JsonObject = JsonObject(linkedMapOf(*pairs))

    internal fun json(value: JsonElement, status: Int = 200): Reply =
        Reply(status, CollegeAPI.json.encodeToString(value))

    internal fun error(status: Int, message: String): Reply = json(obj("error" to JsonPrimitive(message)), status)

    internal fun notFound(): Reply = error(404, "Not Found (mock)")

    internal fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"

    internal fun nonEmpty(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
}

// MARK: - 本文（JSON）の読み取り

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

internal fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

internal fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.strList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

