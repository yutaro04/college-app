import Observation
import UIKit
import UserNotifications

/// プッシュ通知（APNs）。通知の許可を求め、APNs から受け取ったデバイストークンを新 API（`/devices`）に登録する。
/// 通知はサーバーが送る（コヒチャの申請・承諾、文通の手紙、気になるのマッチ、ひま募集への参加）。
/// 開いた通知の `screen` は `pendingScreen` に入れ、`RootView` がそのタブを開く
@MainActor
@Observable
final class PushRegistrar {
    static let shared = PushRegistrar()

    /// 通知を開いたときに出す画面（`RootView` が読んだら nil に戻す）
    var pendingScreen: String?

    private static let registeredKey = "push.registered"

    /// Xcode から入れた開発版は APNs の sandbox、TestFlight / App Store 版は production に届く
    private static var environment: String {
        #if DEBUG
        return "sandbox"
        #else
        return "production"
        #endif
    }

    private var deviceToken: String?

    private init() {}

    /// ログイン後に呼ぶ。許可されたら APNs にデバイストークンを求める（届くと `didRegister` が呼ばれる）
    func start() async {
        let granted = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        guard granted, !AppConfig.useMockAPI else { return }
        UIApplication.shared.registerForRemoteNotifications()
    }

    func didRegister(_ token: Data) {
        let hex = token.map { String(format: "%02x", $0) }.joined()
        deviceToken = hex
        Task { await register() }
    }

    /// 同じ人・同じトークンで登録済みなら送らない
    private func register() async {
        guard let token = deviceToken, let userId = AuthStore.shared.user?.id else { return }
        let key = "\(userId):\(token):\(Self.environment)"
        guard UserDefaults.standard.string(forKey: Self.registeredKey) != key else { return }
        do {
            try await CollegeAPI.registerDevice(token: token, environment: Self.environment)
            UserDefaults.standard.set(key, forKey: Self.registeredKey)
        } catch {
            // 次の起動で登録し直す
        }
    }

    /// ログアウトの前に呼ぶ（セッションが消えると削除を送れないため）
    func unregister() async {
        UserDefaults.standard.removeObject(forKey: Self.registeredKey)
        guard let token = deviceToken else { return }
        try? await CollegeAPI.unregisterDevice(token: token)
    }
}

/// APNs のトークン受け取りと、通知の表示・タップを受ける
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Task { @MainActor in PushRegistrar.shared.didRegister(deviceToken) }
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        print("APNs registration failed: \(error.localizedDescription)")
    }

    /// アプリを開いている間も通知を出す
    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        guard let screen = response.notification.request.content.userInfo["screen"] as? String else { return }
        await MainActor.run { PushRegistrar.shared.pendingScreen = screen }
    }
}
