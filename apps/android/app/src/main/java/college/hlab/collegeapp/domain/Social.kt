package college.hlab.collegeapp.domain

import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Date

// 交流機能のドメインモデル。JSON の形は services/api/README.md の API 設計に合わせている。

// MARK: - おすすめの店

@Serializable
data class Recommendation(
    val id: String,
    val name: String,
    val genre: Genre,
    val area: String? = null,
    val comment: String? = null,
    val url: String? = null,
    val createdAt: String,
    /** 投稿者 */
    val resident: ResidentRef,
) {
    /** `icon` は Material Icons の名前（presentation 側で ImageVector に変換する。`GenreIcons` 参照） */
    @Serializable
    enum class Genre(val label: String) {
        @SerialName("cafe") cafe("カフェ"),
        @SerialName("restaurant") restaurant("ごはん"),
        @SerialName("bar") bar("バー・居酒屋"),
        @SerialName("shop") shop("ショップ"),
        @SerialName("other") other("その他");

        val id: String get() = name
    }
}

// MARK: - 気になる（マチアプ風）

@Serializable
data class LikeMatch(
    val resident: ResidentRef,
    /** 自分が相手のどこに興味を持ったか */
    val myTopic: String? = null,
    /** 相手が自分のどこに興味を持ったか */
    val theirTopic: String? = null,
    val matchedAt: String,
) {
    val id: String get() = resident.id
}

// MARK: - 〇〇あったら誘って

@Serializable
data class InviteWish(
    val id: String,
    val title: String,
    val note: String? = null,
    val createdAt: String,
    val resident: ResidentRef,
)

/** 自分の「誘って」に届いた誘い */
@Serializable
data class WishInvitation(
    val id: String,
    val wishTitle: String,
    val message: String,
    val createdAt: String,
    val inviter: ResidentRef,
)

// MARK: - 空き時間・ひま募集

@Serializable
data class FreeSlot(
    val id: String,
    val startsAt: String,
    val endsAt: String,
    val note: String? = null,
    /** `GET /free-slots` のように複数人分を返すときだけ入る */
    val resident: ResidentRef? = null,
) {
    val start: Date? get() = ISODate.parse(startsAt)
    val end: Date? get() = ISODate.parse(endsAt)
}

@Serializable
data class HimaGathering(
    val id: String,
    val title: String,
    val location: String? = null,
    val startsAt: String,
    val endsAt: String,
    val capacity: Int? = null,
    val note: String? = null,
    val host: ResidentRef,
    val participants: List<ResidentRef> = emptyList(),
) {
    val isFull: Boolean get() = capacity?.let { participants.size >= it } ?: false
}

// MARK: - 匿名文通

/** 相手の正体（resident id・名前）は API が返さない。ペンネームだけで表示する */
@Serializable
data class PenPalThread(
    val id: String,
    val myAlias: String,
    val partnerAlias: String,
    val createdAt: String,
    val closedAt: String? = null,
    val lastLetter: PenPalLetter? = null,
    val unreadCount: Int = 0,
)

@Serializable
data class PenPalLetter(
    val id: String,
    val fromMe: Boolean,
    val body: String,
    val createdAt: String,
)
