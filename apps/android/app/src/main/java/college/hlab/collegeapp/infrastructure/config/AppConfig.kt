package college.hlab.collegeapp.infrastructure.config

import android.content.Intent
import college.hlab.collegeapp.BuildConfig

/**
 * アプリ全体の接続先設定。
 *
 * ここに置くのは公開してよい値だけ。GAS のシークレットなどは **絶対にここに置かない** こと
 * （それを使うイベント作成は新 API がサーバー側で行う）。
 */
object AppConfig {
    /** 本番のデプロイ先（Cloudflare Workers の workers.dev） */
    const val defaultCollegeAPIBaseURL = "https://college-app-api.whitepenguinmatsuo.workers.dev"

    /**
     * バックエンド（`services/api`）の接続先。開発中は起動時の extra で差し替えられる:
     *   `adb shell am start -n college.hlab.collegeapp/.app.MainActivity -e CollegeAPIBaseURL http://10.0.2.2:8787`
     */
    val collegeAPIBaseURL: String get() = LaunchArgs.string("CollegeAPIBaseURL") ?: defaultCollegeAPIBaseURL

    /**
     * モックモード。true の間は全ての通信（services/api）を `MockInterceptor` がアプリ内で横取りしてダミーデータを返し、
     * ログインも自動で済ませる。既定は無効。起動時の extra `--ez UseMockAPI true` で有効にする
     */
    val useMockAPI: Boolean get() = LaunchArgs.bool("UseMockAPI")

    /** ログインを許可するメールドメイン（最終判定は新 API の `ALLOWED_EMAIL_DOMAIN`） */
    const val allowedDomain = "hlab.college"

    /** Google OAuth で要求するスコープ（プライベートカレンダー投稿用に calendar.events を含む） */
    val googleScopes = listOf(
        "openid",
        "email",
        "profile",
        "https://www.googleapis.com/auth/calendar.events",
    )

    /** FCM の送り先。サーバーは `environment` でこれを見て APNs か FCM かを選ぶ */
    const val pushEnvironment = "fcm"

    val isDebug: Boolean get() = BuildConfig.DEBUG
}

/**
 * iOS の起動引数（`-UseMockAPI YES` など）に相当するもの。`adb shell am start ... -e Key value` の extra を
 * 起動時に読み込み、プロセスが生きている間は保持する
 */
object LaunchArgs {
    private val values = mutableMapOf<String, String>()

    private val keys = listOf(
        "UseMockAPI", "CollegeAPIBaseURL", "InitialTab", "InitialSegment", "DebugSessionToken", "DebugResidentId",
    )

    fun load(intent: Intent?) {
        val extras = intent?.extras ?: return
        for (key in keys) {
            @Suppress("DEPRECATION")
            val value = extras.get(key) ?: continue
            values[key] = value.toString()
        }
    }

    fun string(key: String): String? = values[key]?.takeIf { it.isNotBlank() }

    fun bool(key: String): Boolean = when (values[key]?.lowercase()) {
        "yes", "true", "1" -> true
        else -> false
    }
}
