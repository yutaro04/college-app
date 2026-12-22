package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.infrastructure.config.AppConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/**
 * モックモード用に API への通信を横取りし、`MockBackend` の応答を返す OkHttp の Interceptor（iOS の MockURLProtocol）。
 *
 * バックエンド（services/api）宛ての通信をすべて引き受けるので、
 * 呼び出し側のコードはモックかどうかを意識しない。ネットワークには一切出ない
 */
class MockInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val mockedHost = AppConfig.collegeAPIBaseURL.toHttpUrlOrNull()?.host
        if (request.url.host != mockedHost) return chain.proceed(request)

        val body = request.body?.let { b ->
            Buffer().also { b.writeTo(it) }.readByteArray()
        }

        // 通信している雰囲気を出すため少しだけ遅延させる
        Thread.sleep(250)

        val reply = MockBackend.handle(request.method, request.url, body)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(reply.status)
            .message("mock")
            .header("Content-Type", "application/json")
            .body(reply.body.toResponseBody("application/json".toMediaType()))
            .build()
    }
}
