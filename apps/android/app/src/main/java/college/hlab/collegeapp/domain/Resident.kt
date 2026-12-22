package college.hlab.collegeapp.domain

import kotlinx.serialization.Serializable

/** カレッジ生図鑑の居住者（services/api の `Resident` + 属性一覧） */
@Serializable
data class Resident(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val bio: String? = null,
    val attributes: List<ResidentAttribute> = emptyList(),
) {
    fun attributes(categoryKey: String): List<ResidentAttribute> = attributes.filter { it.categoryKey == categoryKey }

    val ref: ResidentRef get() = ResidentRef(id = id, displayName = displayName, avatarUrl = avatarUrl)

    /** 一覧で名前の下に出す「所属」（大学 or 会社） */
    val affiliation: String?
        get() = (attributes("university") + attributes("company")).map { it.value }.firstOrNull()
}

/** 申請一覧などに埋め込まれる居住者の最小情報 */
@Serializable
data class ResidentRef(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
)

/** 属性カテゴリ（趣味 / 興味 / 専門分野 / 大学 / 会社） */
@Serializable
data class AttributeCategory(
    val id: String,
    val key: String,
    val label: String,
    val sortOrder: Int = 0,
)

/** 属性タグ。ユーザーが自由に追加できるフリータグ */
@Serializable
data class ResidentAttribute(
    val id: String,
    val categoryKey: String,
    val value: String,
)

/** `GET /residents/matches` の 1 件。自分と共有している属性つき */
@Serializable
data class ResidentMatch(
    val resident: Resident,
    val sharedAttributes: List<ResidentAttribute> = emptyList(),
) {
    val id: String get() = resident.id
}
