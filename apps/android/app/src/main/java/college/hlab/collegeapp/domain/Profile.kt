package college.hlab.collegeapp.domain

import kotlinx.serialization.Serializable

/** ログイン中の本人の表示名・画像 */
@Serializable
data class Profile(
    val id: String,
    val display_name: String,
    val avatar_url: String? = null,
)

/** 招待先の予測変換用 */
@Serializable
data class DirectoryUser(
    val id: String,
    val display_name: String,
    val email: String,
)

/** 招待グループ */
@Serializable
data class InviteGroup(
    val id: String,
    val name: String,
    val emails: List<String>,
)

/** 招待候補（登録ユーザー / メーリングリスト / 自由入力） */
data class InviteSuggestion(val label: String, val email: String) {
    val id: String get() = email
}
