package college.hlab.collegeapp.infrastructure.network

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder

// プッシュ通知の宛先（FCM の登録トークン）の登録（`/devices`）

/** POST /devices — 起動のたびに呼んでよい（変わっていなければサーバーは書き込まない） */
suspend fun CollegeAPI.registerDevice(token: String, environment: String) {
    send<Unit>("/devices", "POST", json = buildJsonObject {
        put("token", token)
        put("environment", environment)
    })
}

/** DELETE /devices/:token — ログアウト時。この端末へ通知が届かないようにする */
suspend fun CollegeAPI.unregisterDevice(token: String) {
    send<Unit>("/devices/${URLEncoder.encode(token, "UTF-8")}", "DELETE")
}
