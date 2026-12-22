import Foundation
import UserNotifications

/// ランドリーの終了通知（端末内のローカル通知）。自分が開始した機械の終了予定時刻に出す。
/// 識別子は `laundry-<機械の id>`。お気に入りの通知（`FavoriteReminders`）は `favorite-` だけを消すので混ざらない
enum LaundryReminders {
    private static let prefix = "laundry-"

    static func schedule(_ machine: LaundryMachine) async {
        guard machine.startedByMe, machine.currentStatus() == .active, let end = machine.finishDate, end > Date() else { return }
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        guard [.authorized, .provisional, .ephemeral].contains(settings.authorizationStatus) else { return }

        let content = UNMutableNotificationContent()
        content.title = "ランドリー"
        content.body = "\(machine.name)（\(machine.room.label)）が終わりました。取り出しましょう"
        content.sound = .default
        // 開くとランドリーのタブへ（`AppDelegate` → `PushRegistrar.pendingScreen` → `RootView`）
        content.userInfo = ["screen": "laundry"]
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, end.timeIntervalSinceNow), repeats: false)
        try? await center.add(UNNotificationRequest(identifier: prefix + machine.id, content: content, trigger: trigger))
    }

    static func cancel(machineId: String) {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [prefix + machineId])
    }

    /// 読み込んだ状態に合わせる: 自分が使用中の機械は予約し、それ以外（取り出された・他の人が状態を変えた）は消す
    static func reconcile(_ machines: [LaundryMachine]) async {
        let center = UNUserNotificationCenter.current()
        let mine = machines.filter { $0.startedByMe && $0.currentStatus() == .active }
        let keep = Set(mine.map { prefix + $0.id })
        let pending = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix(prefix) }
        center.removePendingNotificationRequests(withIdentifiers: pending.filter { !keep.contains($0) })
        for machine in mine { await schedule(machine) }
    }
}
