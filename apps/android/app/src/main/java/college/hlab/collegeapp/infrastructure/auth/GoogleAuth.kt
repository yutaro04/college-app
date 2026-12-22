package college.hlab.collegeapp.infrastructure.auth

import android.accounts.Account
import android.content.Context
import android.content.IntentSender
import androidx.activity.result.ActivityResult
import college.hlab.collegeapp.domain.AuthError
import college.hlab.collegeapp.infrastructure.config.AppConfig
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Google にログインし、access token を得る（Google Play 開発者サービスの AuthorizationClient）。
 * Android 用の OAuth クライアント（パッケージ名 + 署名証明書の SHA-1 で登録）を使うので、client secret も
 * refresh token も端末に持たない。access token が要るたびに authorize を呼び直せば、Play 開発者サービスが更新してくれる。
 *
 * ここで得た access token は、新 API の `POST /auth/google` に送って本人確認・ドメイン判定してもらう。
 * プライベートカレンダーへの投稿にも使う（calendar.events スコープ）。
 */
object GoogleAuth {
    /**
     * 同意画面などユーザーの操作が要るときに、その画面（IntentSender）を出して結果を待つ。
     * `MainActivity` が ActivityResultLauncher を使って用意する
     */
    var resolver: (suspend (IntentSender) -> ActivityResult)? = null

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * access token を返す。`email` を渡すとそのアカウントで（2 回目以降）、渡さなければアカウントを選ばせる。
     * `interactive` が false のときは画面を出さず、操作が要るなら AuthError.Server を投げる
     */
    suspend fun accessToken(email: String? = null, interactive: Boolean = true): String {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(AppConfig.googleScopes.map { Scope(it) })
            .apply { if (email != null) setAccount(Account(email, "com.google")) }
            .build()
        val client = Identity.getAuthorizationClient(appContext)
        val result: AuthorizationResult = try {
            client.authorize(request).await()
        } catch (e: ApiException) {
            throw AuthError.Server("Google の認証に失敗しました (${e.statusCode})")
        }
        if (!result.hasResolution()) {
            return result.accessToken ?: throw AuthError.Server("Google の認証に失敗しました")
        }
        if (!interactive) throw AuthError.Server("Google の再認証が必要です")
        val pending = result.pendingIntent ?: throw AuthError.Server("Google の認証に失敗しました")
        val resolve = resolver ?: throw AuthError.Server("ログイン画面を開けませんでした")
        val activityResult = resolve(pending.intentSender)
        if (activityResult.resultCode != android.app.Activity.RESULT_OK) throw AuthError.Cancelled
        val resolved = try {
            client.getAuthorizationResultFromIntent(activityResult.data)
        } catch (e: ApiException) {
            throw AuthError.Server("Google の認証に失敗しました (${e.statusCode})")
        }
        return resolved.accessToken ?: throw AuthError.Server("Google の認証に失敗しました")
    }

    /** アプリへの許可を取り消す（ログアウト時）。失敗しても気にしない */
    suspend fun revoke(token: String) = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://oauth2.googleapis.com/revoke")
                .post(FormBody.Builder().add("token", token).build())
                .build()
            OkHttpClient().newCall(req).execute().close()
        }
        Unit
    }
}
