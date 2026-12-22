package college.hlab.collegeapp.domain

import kotlinx.serialization.Serializable

/** ログイン状態。暗号化した端末ストレージに保存し、ログアウトするまで残す（無期限） */
@Serializable
data class AuthSession(val user: SessionUser)

/** ログイン中のユーザー。`id` は新 API（services/api）の resident id */
@Serializable
data class SessionUser(val id: String, val email: String? = null)

sealed class AuthError(message: String) : Exception(message) {
    object Cancelled : AuthError("ログインをキャンセルしました")
    class Server(message: String) : AuthError(message)
}
