import Foundation
import UserNotifications

/// お気に入りしたイベントの通知（端末内で予約するローカル通知。サーバーは使わない）。
/// 時刻のある予定は 24 時間前と 1 時間前、終日の予定は前日 20 時と当日 8 時に知らせる。
/// お気に入りか予定が変わるたびに予約を作り直す。予約できるのは読み込み済み（今日から 30 日以上先まで）の予定だけ
enum FavoriteReminders {
    private static let prefix = "favorite-"
    /// iOS が 1 アプリに予約を許すのは 64 件まで。ほかの通知のために少し残す
    private static let limit = 56

    static func reschedule(events: [CalendarEvent], favoriteIds: Set<String>) async {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        guard [.authorized, .provisional, .ephemeral].contains(settings.authorizationStatus) else { return }

        let old = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix(prefix) }
        center.removePendingNotificationRequests(withIdentifiers: old)

        let now = Date()
        let reminders = events
            .filter { favoriteIds.contains($0.id) }
            .flatMap(reminders(for:))
            .filter { $0.date > now }
            .sorted { $0.date < $1.date }
            .prefix(limit)
        for reminder in reminders {
            let content = UNMutableNotificationContent()
            content.title = reminder.title
            content.body = reminder.body
            content.sound = .default
            let components = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute, .second], from: reminder.date)
            try? await center.add(UNNotificationRequest(
                identifier: reminder.id, content: content,
                trigger: UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
            ))
        }
    }

    private struct Reminder {
        let id: String
        let date: Date
        let title: String
        let body: String
    }

    private static func reminders(for event: CalendarEvent) -> [Reminder] {
        let place = event.location.isEmpty ? "" : "・\(event.location)"
        let cal = Calendar.current
        if event.isAllDay {
            guard let day = DateUtil.date(fromKey: event.dateKey),
                  let eve = cal.date(byAdding: .hour, value: -4, to: day),
                  let morning = cal.date(byAdding: .hour, value: 8, to: day)
            else { return [] }
            return [
                Reminder(id: "\(prefix)\(event.rowKey)-eve", date: eve, title: event.title, body: "明日（終日）\(place)"),
                Reminder(id: "\(prefix)\(event.rowKey)-morning", date: morning, title: event.title, body: "今日（終日）\(place)"),
            ]
        }
        guard let start = event.startDate else { return [] }
        return [
            Reminder(
                id: "\(prefix)\(event.rowKey)-24h", date: start.addingTimeInterval(-24 * 3600),
                title: event.title, body: "明日 \(event.startTime) から\(place)"
            ),
            Reminder(
                id: "\(prefix)\(event.rowKey)-1h", date: start.addingTimeInterval(-3600),
                title: event.title, body: "1時間後（\(event.startTime)）に始まります\(place)"
            ),
        ]
    }
}
