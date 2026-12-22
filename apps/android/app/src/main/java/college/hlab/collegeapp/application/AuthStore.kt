package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.AuthError
import college.hlab.collegeapp.domain.AuthSession
import college.hlab.collegeapp.domain.Profile
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.domain.SessionUser
import college.hlab.collegeapp.infrastructure.auth.GoogleAuth
import college.hlab.collegeapp.infrastructure.config.AppConfig
import college.hlab.collegeapp.infrastructure.config.LaunchArgs
import college.hlab.collegeapp.infrastructure.mock.MockSeed
import college.hlab.collegeapp.infrastructure.network.APIError
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.updateMe
import college.hlab.collegeapp.infrastructure.notifications.PushRegistrar
import college.hlab.collegeapp.infrastructure.persistence.SecureStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString

/**
 * ログイン状態・プロフィールを一元管理する（iOS の `AuthStore`）。
 *
 * ログインは hlab.college の Google アカウントで 1 回だけ行う:
 * 1. アプリが Google から access token を得る（`GoogleAuth`）
 * 2. access token を新 API の `POST /auth/google` に送る。サーバーが本人確認・ドメイン判定をして
 *    無期限のセッショントークンを返す（`CollegeAPI.Session`）
 * 暗号化ストレージに置き、明示的にログアウトするまで残す。以後ログイン画面は出ない。
 * Google の access token はプライベートカレンダーへの投稿にだけ使う（要るたびに `GoogleAuth` から取り直す）。
 *
 * 状態は Compose の State なので、画面はそのまま読めば再描画される（iOS の @Observable と同じ使い方）
 */
class AuthStore private constructor() {
    companion object {
        val shared = AuthStore()
        private const val SESSION_KEY = "college.authSession"
    }

    var session by mutableStateOf<AuthSession?>(null)
        private set
    var profile by mutableStateOf<Profile?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var authError by mutableStateOf<String?>(null)

    val user: SessionUser? get() = session?.user
    val isSignedIn: Boolean get() = session != null

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // MARK: - 起動時復元

    suspend fun restore() {
        try {
            // モックモードではダミーのセッションで自動ログインする（保存はしない）
            if (AppConfig.useMockAPI) {
                session = MockSeed.session
                fetchProfile()
                return
            }

            // ローカルの API（wrangler dev）に繋いで確かめるとき用（debug ビルドだけ）。Google ログインを通さず、
            // DB に入れたテスト用のセッションで入る: -e DebugSessionToken <token> -e DebugResidentId <resident id>
            if (AppConfig.isDebug) {
                val token = LaunchArgs.string("DebugSessionToken")
                val residentId = LaunchArgs.string("DebugResidentId")
                if (token != null && residentId != null) {
                    CollegeAPI.Session.save(token)
                    session = AuthSession(SessionUser(residentId, null))
                    fetchProfile()
                    return
                }
            }

            if (CollegeAPI.Session.token == null) return
            val stored = SecureStore.load(SESSION_KEY)?.let {
                runCatching { CollegeAPI.json.decodeFromString<AuthSession>(it) }.getOrNull()
            } ?: return

            // オフラインでもログイン状態は保つ。サーバーがセッションを消していた場合は 401 → sessionRevoked で戻る
            session = stored
            fetchProfile()
        } finally {
            loading = false
        }
    }

    // MARK: - サインイン / サインアウト

    suspend fun signInWithGoogle() {
        authError = null
        if (AppConfig.useMockAPI) {
            session = MockSeed.session
            fetchProfile()
            return
        }
        try {
            val accessToken = GoogleAuth.accessToken(email = null, interactive = true)
            val me = try {
                CollegeAPI.signIn(accessToken)
            } catch (e: Exception) {
                // 許可外ドメインなどで断られたら、Google 側の許可も残さない
                GoogleAuth.revoke(accessToken)
                throw e
            }
            persist(AuthSession(SessionUser(me.resident.id, me.email)))
            profile = me.resident.toProfile()
        } catch (_: AuthError.Cancelled) {
            // ユーザー自身のキャンセルなのでエラー表示はしない
        } catch (e: Exception) {
            authError = e.message ?: "ログインに失敗しました"
        }
    }

    suspend fun signOut() {
        PushRegistrar.shared.unregister()
        val email = user?.email
        CollegeAPI.signOut()
        if (email != null && !AppConfig.useMockAPI) {
            runCatching { GoogleAuth.accessToken(email, interactive = false) }.getOrNull()?.let { GoogleAuth.revoke(it) }
        }
        clearLocalSession()
    }

    /** 画面を閉じながらログアウトするとき用（画面のコルーチンスコープに縛られない） */
    fun signOutInBackground() {
        mainScope.launch { signOut() }
    }

    /** 新 API が 401 を返した（サーバー側でセッションが消された）ときに呼ばれる。ログイン画面へ戻す（どのスレッドからでもよい） */
    fun sessionRevoked() {
        mainScope.launch {
            if (AppConfig.useMockAPI || session == null) return@launch
            clearLocalSession()
            authError = "ログインの有効期限が切れました。もう一度ログインしてください"
        }
    }

    private fun clearLocalSession() {
        session = null
        profile = null
        CollegeAPI.Session.clear()
        SecureStore.delete(SESSION_KEY)
    }

    private fun persist(newSession: AuthSession) {
        session = newSession
        SecureStore.save(CollegeAPI.json.encodeToString(newSession), SESSION_KEY)
    }

    // MARK: - Google の access token（プライベートカレンダー投稿用）

    /** 有効な Google の access token を返す。期限切れなら Play 開発者サービスが更新する。同意が要るときは画面を出す */
    suspend fun googleAccessToken(): String {
        val email = user?.email
            ?: throw APIError("Googleカレンダーとの連携が必要です。一度ログアウトして再ログインしてください")
        return try {
            GoogleAuth.accessToken(email, interactive = true)
        } catch (e: AuthError.Cancelled) {
            throw APIError("Googleカレンダーとの連携がキャンセルされました")
        } catch (e: Exception) {
            throw APIError("Googleカレンダーとの連携が切れました。一度ログアウトして再ログインしてください")
        }
    }

    // MARK: - プロフィール

    suspend fun fetchProfile() {
        if (session == null) return
        val me = runCatching { CollegeAPI.me() }.getOrNull() ?: return
        profile = me.resident.toProfile()
        val current = session
        if (me.email != null && current != null && current.user.email != me.email) {
            persist(current.copy(user = current.user.copy(email = me.email)))
        }
    }

    /** 図鑑側でプロフィール（名前・画像）を変えたときに、こちらの表示も合わせる */
    fun apply(resident: Resident) {
        if (session?.user?.id != resident.id) return
        profile = resident.toProfile()
    }

    suspend fun updateDisplayName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val resident = CollegeAPI.updateMe(displayName = trimmed, bio = null)
        profile = resident.toProfile()
    }
}

private fun Resident.toProfile() = Profile(id = id, display_name = displayName, avatar_url = avatarUrl)
