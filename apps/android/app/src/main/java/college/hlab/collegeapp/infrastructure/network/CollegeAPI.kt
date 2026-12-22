package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.infrastructure.config.AppConfig
import college.hlab.collegeapp.infrastructure.mock.MockInterceptor
import college.hlab.collegeapp.infrastructure.persistence.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 新バックエンド（`services/api`、Cloudflare Workers + Hono）のクライアント。
 * エンドポイントは `services/api/README.md` の API 設計どおり。iOS の `CollegeAPI` と同じ形にしている。
 *
 * 機能ごとのエンドポイントは `CollegeAPI+Xxx.kt` に `CollegeAPI` の拡張関数として置く（iOS の extension と同じ）。
 * 書き方の例:
 * ```
 * @Serializable private data class ResidentsResponse(val residents: List<Resident>)
 * suspend fun CollegeAPI.residents(): List<Resident> =
 *     send<ResidentsResponse>("/residents", query = listOf("q" to "abc")).residents
 * suspend fun CollegeAPI.updateMe(name: String?) =
 *     send<ResidentResponse>("/residents/me", "PATCH", json = buildJsonObject { putIfNotNull("displayName", name) })
 * ```
 * 本文の無い応答（204）は `send<Unit>(...)`。
 *
 * モックモード（`AppConfig.useMockAPI`）では `MockInterceptor` が返すダミーデータを受け取る。
 */
object CollegeAPI {
    /** JSON の読み書き。サーバーが項目を増やしても壊れないよう、知らないキーは無視する */
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
    }

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .apply { if (AppConfig.useMockAPI) addInterceptor(MockInterceptor()) }
            .build()
    }

    // MARK: - 認証

    data class Me(val email: String?, val resident: Resident)

    /** 新 API のセッショントークン（無期限）。暗号化ストレージに置き、全リクエストに Bearer で付ける */
    object Session {
        private const val KEY = "college.sessionToken"
        val token: String? get() = SecureStore.load(KEY)
        fun save(token: String) = SecureStore.save(token, KEY)
        fun clear() = SecureStore.delete(KEY)
    }

    @Serializable private data class SignInResponse(val token: String, val email: String? = null, val resident: Resident)
    @Serializable private data class MeResponse(val email: String? = null, val resident: Resident)

    /**
     * POST /auth/google — Google の access token を渡してセッションを発行してもらう。
     * hlab.college 以外のアカウントはサーバーが 403 で拒否する
     */
    suspend fun signIn(googleAccessToken: String): Me {
        val body = send<SignInResponse>(
            "/auth/google", "POST",
            json = kotlinx.serialization.json.buildJsonObject { put("accessToken", googleAccessToken) },
        )
        Session.save(body.token)
        return Me(body.email, body.resident)
    }

    /** POST /auth/logout — サーバー側のセッションを消してから手元のトークンを捨てる */
    suspend fun signOut() {
        if (Session.token != null) {
            runCatching { send<Unit>("/auth/logout", "POST") }
        }
        Session.clear()
    }

    /** GET /auth/me */
    suspend fun me(): Me {
        val body = send<MeResponse>("/auth/me")
        return Me(body.email, body.resident)
    }

    // MARK: - 実行

    @Serializable private data class ErrorBody(val error: String? = null)

    /**
     * リクエストを送り、JSON を T として読む。T が Unit なら本文は読まない。
     * `upload` は JSON 以外の本文（multipart など）を送るとき用（`multipart { ... }` で作る）
     */
    suspend inline fun <reified T> send(
        path: String,
        method: String = "GET",
        query: List<Pair<String, String>> = emptyList(),
        json: JsonElement? = null,
        upload: RequestBody? = null,
    ): T {
        val (status, text) = execute(path, method, query, json, upload)
        if (T::class == Unit::class) return Unit as T
        return try {
            this.json.decodeFromString<T>(text)
        } catch (e: Exception) {
            throw APIError("サーバーから予期しない応答が返りました ($status)")
        }
    }

    /** 送受信の本体。成功（2xx）なら (ステータス, 本文) を返し、失敗なら APIError を投げる */
    suspend fun execute(
        path: String,
        method: String,
        query: List<Pair<String, String>>,
        json: JsonElement?,
        upload: RequestBody?,
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val body: RequestBody? = when {
            upload != null -> upload
            json != null -> json.toString().toRequestBody("application/json".toMediaType())
            method == "GET" || method == "DELETE" -> null
            else -> ByteArray(0).toRequestBody(null)
        }
        val request = request(url(path, query), method, body)
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw APIError("ネットワークエラー")
        }
        response.use {
            val status = it.code
            val text = it.body?.string().orEmpty()
            handleUnauthorized(status, request)
            if (status !in 200..299) {
                val message = runCatching { this@CollegeAPI.json.decodeFromString<ErrorBody>(text).error }.getOrNull()
                throw APIError(message ?: "通信に失敗しました ($status)")
            }
            status to text
        }
    }

    /** 動画などのファイルを destination に保存する（既存ファイルは置き換える） */
    suspend fun download(path: String, destination: File) = withContext(Dispatchers.IO) {
        val request = request(url(path, emptyList()), "GET", null)
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw APIError("ネットワークエラー")
        }
        response.use {
            handleUnauthorized(it.code, request)
            if (!it.isSuccessful) throw APIError("ダウンロードに失敗しました (${it.code})")
            destination.parentFile?.mkdirs()
            val temp = File(destination.parentFile, destination.name + ".part")
            it.body!!.byteStream().use { input -> temp.outputStream().use { out -> input.copyTo(out) } }
            destination.delete()
            if (!temp.renameTo(destination)) throw APIError("ファイルを保存できませんでした")
        }
    }

    /** multipart/form-data の本文を作る。例: `multipart { addFormDataPart("date", d); file("file", "clip.mp4", "video/mp4", f) }` */
    fun multipart(build: MultipartBody.Builder.() -> Unit): RequestBody =
        MultipartBody.Builder().setType(MultipartBody.FORM).apply(build).build()

    fun MultipartBody.Builder.file(name: String, filename: String, contentType: String, file: File) {
        addFormDataPart(name, filename, file.asRequestBody(contentType.toMediaType()))
    }

    fun MultipartBody.Builder.bytes(name: String, filename: String, contentType: String, data: ByteArray) {
        addFormDataPart(name, filename, data.toRequestBody(contentType.toMediaType()))
    }

    fun url(path: String, query: List<Pair<String, String>>): okhttp3.HttpUrl {
        val base = AppConfig.collegeAPIBaseURL.trimEnd('/') + path
        return base.toHttpUrl().newBuilder().apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
    }

    private fun request(url: okhttp3.HttpUrl, method: String, body: RequestBody?): Request =
        Request.Builder().url(url).method(method, body).apply {
            Session.token?.let { header("Authorization", "Bearer $it") }
        }.build()

    private fun handleUnauthorized(status: Int, request: Request) {
        if (status == 401 && request.header("Authorization") != null) {
            // サーバー側でセッションが消された（ログアウト・管理者による失効）のでログイン画面へ戻す
            AuthStore.shared.sessionRevoked()
        }
    }
}

/** API のエラー。message はそのまま画面（トースト）に出してよい日本語 */
class APIError(message: String) : Exception(message)

/** null のときはキーごと省く（iOS の JSONEncoder と同じ。サーバーは null と未指定を区別することがある） */
fun JsonObjectBuilder.putIfNotNull(key: String, value: String?) {
    if (value != null) put(key, value)
}

fun JsonObjectBuilder.putIfNotNull(key: String, value: Number?) {
    if (value != null) put(key, value)
}

fun JsonObjectBuilder.putIfNotNull(key: String, value: Boolean?) {
    if (value != null) put(key, value)
}
