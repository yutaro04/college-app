package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.domain.AttributeCategory
import college.hlab.collegeapp.domain.CoffeeChatRequest
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.domain.ResidentAttribute
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.infrastructure.network.CollegeAPI.bytes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// 図鑑・属性・コーヒーチャット（iOS の CollegeAPI.swift の後半）

data class ResidentQuery(
    val q: String = "",
    val attributeIds: List<String> = emptyList(),
    val categoryKey: String? = null,
)

@Serializable private data class ResidentsResponse(val residents: List<Resident>)
@Serializable private data class ResidentResponse(val resident: Resident)
@Serializable private data class MatchesResponse(val matches: List<ResidentMatch>)
@Serializable private data class CategoriesResponse(val categories: List<AttributeCategory>)
@Serializable private data class AttributesResponse(val attributes: List<ResidentAttribute>)
@Serializable private data class AttributeResponse(val attribute: ResidentAttribute)
@Serializable private data class CoffeeChatRequestsResponse(val requests: List<CoffeeChatRequest>)
@Serializable private data class CoffeeChatRequestResponse(val request: CoffeeChatRequest)

/** GET /residents */
suspend fun CollegeAPI.residents(query: ResidentQuery = ResidentQuery()): List<Resident> {
    val items = mutableListOf<Pair<String, String>>()
    val q = query.q.trim()
    if (q.isNotEmpty()) items += "q" to q
    items += query.attributeIds.map { "attributeId" to it }
    query.categoryKey?.let { items += "categoryKey" to it }
    return send<ResidentsResponse>("/residents", query = items).residents
}

/** GET /residents/:id */
suspend fun CollegeAPI.resident(id: String): Resident = send<ResidentResponse>("/residents/$id").resident

/** GET /residents/matches */
suspend fun CollegeAPI.matches(): List<ResidentMatch> = send<MatchesResponse>("/residents/matches").matches

/** PATCH /residents/me */
suspend fun CollegeAPI.updateMe(displayName: String?, bio: String?): Resident =
    send<ResidentResponse>("/residents/me", "PATCH", json = buildJsonObject {
        putIfNotNull("displayName", displayName)
        putIfNotNull("bio", bio)
    }).resident

/** PUT /residents/me/avatar — 正方形の JPEG を multipart で送ってプロフィール画像を差し替える */
suspend fun CollegeAPI.uploadMyAvatar(jpeg: ByteArray): Resident =
    send<ResidentResponse>("/residents/me/avatar", "PUT", upload = multipart {
        bytes("file", "avatar.jpg", "image/jpeg", jpeg)
    }).resident

/** DELETE /residents/me/avatar — プロフィール画像を外す（イニシャルの丸に戻る） */
suspend fun CollegeAPI.deleteMyAvatar(): Resident = send<ResidentResponse>("/residents/me/avatar", "DELETE").resident

// MARK: - 属性

/** GET /attribute-categories */
suspend fun CollegeAPI.attributeCategories(): List<AttributeCategory> =
    send<CategoriesResponse>("/attribute-categories").categories

/** GET /attributes?categoryKey=&q= — 既存タグの検索（オートコンプリート） */
suspend fun CollegeAPI.searchAttributes(categoryKey: String?, q: String): List<ResidentAttribute> {
    val items = mutableListOf("q" to q)
    categoryKey?.let { items += "categoryKey" to it }
    return send<AttributesResponse>("/attributes", query = items).attributes
}

/** POST /residents/me/attributes — 既存タグがあれば再利用、なければ作成して紐付け */
suspend fun CollegeAPI.addMyAttribute(categoryKey: String, value: String): ResidentAttribute =
    send<AttributeResponse>("/residents/me/attributes", "POST", json = buildJsonObject {
        put("categoryKey", categoryKey)
        put("value", value)
    }).attribute

/** DELETE /residents/me/attributes/:attributeId */
suspend fun CollegeAPI.removeMyAttribute(id: String) {
    send<Unit>("/residents/me/attributes/$id", "DELETE")
}

// MARK: - コーヒーチャット

enum class CoffeeChatBox { sent, received }

/** GET /coffee-chat-requests?box= */
suspend fun CollegeAPI.coffeeChatRequests(box: CoffeeChatBox): List<CoffeeChatRequest> =
    send<CoffeeChatRequestsResponse>("/coffee-chat-requests", query = listOf("box" to box.name)).requests

/** POST /coffee-chat-requests */
suspend fun CollegeAPI.createCoffeeChatRequest(recipientId: String, message: String?): CoffeeChatRequest =
    send<CoffeeChatRequestResponse>("/coffee-chat-requests", "POST", json = buildJsonObject {
        put("recipientId", recipientId)
        putIfNotNull("message", message)
    }).request

/** PATCH /coffee-chat-requests/:id */
suspend fun CollegeAPI.respondCoffeeChatRequest(id: String, action: CoffeeChatRequest.Action): CoffeeChatRequest =
    send<CoffeeChatRequestResponse>("/coffee-chat-requests/$id", "PATCH", json = buildJsonObject {
        put("action", action.name)
    }).request
