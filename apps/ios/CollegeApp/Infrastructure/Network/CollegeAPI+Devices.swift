import Foundation

/// プッシュ通知の宛先（APNs のデバイストークン）の登録（`/devices`）
extension CollegeAPI {
    /// POST /devices — 起動のたびに呼んでよい（変わっていなければサーバーは書き込まない）
    static func registerDevice(token: String, environment: String) async throws {
        struct Body: Encodable {
            let token: String
            let environment: String
        }
        let _: Empty = try await send(path: "/devices", method: "POST", json: Body(token: token, environment: environment))
    }

    /// DELETE /devices/:token — ログアウト時。この端末へ通知が届かないようにする
    static func unregisterDevice(token: String) async throws {
        let _: Empty = try await send(path: "/devices/\(token)", method: "DELETE")
    }
}
