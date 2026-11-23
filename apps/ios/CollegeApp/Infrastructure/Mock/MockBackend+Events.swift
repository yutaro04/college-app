import Foundation

/// 日記のイベントクリップのインメモリ状態（`events` / `event_video_clips` に対応）
struct MockEventClipState {
    struct EventRow {
        let id: String
        let eventDate: String
        let title: String
    }

    var events: [EventRow] = []
    var clips: [EventClip] = []
    var seeded = false
}

/// `/events`（日記のイベントクリップ。イベントはカレンダーと結び付けず、その都度作る）。
/// モックのサーバーは動画本体を持たない。他の人のクリップは ID を `sampleClipPrefix` で始め、
/// アプリ側（`EventClipsStore`）がダウンロードの代わりにサンプル動画を作る。自分で投稿したものはアプリが手元に持っている
extension MockBackend {
    static let sampleClipPrefix = "sample-"

    func eventsAPI(method: String, path: [String], query: [URLQueryItem], input: [String: Any]) -> Reply {
        seedEventsIfNeeded()
        // path は ["events", ...]。`:eventId/clips/:clipId` は (method, ルート) に直して照合する
        let rest = Array(path.dropFirst())
        let eventId = rest.first ?? ""
        let clipId = rest.count > 2 ? rest[2] : ""
        let route = rest.enumerated().map { $0.offset == 0 ? ":eventId" : $0.offset == 2 ? ":clipId" : $0.element }
            .joined(separator: "/")
        switch (method, route) {
        case ("GET", ""):
            let from = query.value("from") ?? "", to = query.value("to") ?? ""
            let list = eventClips.events
                .filter { $0.eventDate >= from && $0.eventDate <= to }
                .sorted { $0.eventDate > $1.eventDate }
                .map(summary)
            return encode(["events": list])

        case ("POST", ""):
            let title = (input["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !title.isEmpty else { return error(400, "イベント名を入れてください") }
            guard let date = input["eventDate"] as? String else { return error(400, "eventDate を yyyy-MM-dd で指定してください") }
            let row = MockEventClipState.EventRow(id: "event_\(UUID().uuidString.prefix(8).lowercased())", eventDate: date, title: title)
            eventClips.events.append(row)
            return encode(["event": summary(row)], status: 201)

        case ("GET", ":eventId/clips"):
            guard eventClips.events.contains(where: { $0.id == eventId }) else { return error(404, "イベントが見つかりません") }
            return encode(["clips": eventClips.clips.filter { $0.eventId == eventId }])

        case ("POST", ":eventId/clips"):
            guard eventClips.events.contains(where: { $0.id == eventId }) else { return error(404, "イベントが見つかりません") }
            let clip = EventClip(
                id: "clip_\(UUID().uuidString.prefix(8).lowercased())", eventId: eventId, residentId: myId,
                author: ref(myId)!, durationMs: 2000, createdAt: ISODate.string(from: Date())
            )
            eventClips.clips.append(clip)
            return encode(["clip": clip], status: 201)

        case ("DELETE", ":eventId/clips/:clipId"):
            guard let clip = eventClips.clips.first(where: { $0.id == clipId && $0.eventId == eventId }) else {
                return error(404, "クリップが見つかりません")
            }
            guard clip.residentId == myId else { return error(403, "自分のクリップだけ削除できます") }
            eventClips.clips.removeAll { $0.id == clipId }
            return Reply(status: 204, data: Data())

        default:
            return notFound()
        }
    }

    private func summary(_ row: MockEventClipState.EventRow) -> EventSummary {
        EventSummary(
            id: row.id, title: row.title, eventDate: row.eventDate,
            clipCount: eventClips.clips.filter { $0.eventId == row.id }.count
        )
    }

    /// 誰かが作ったイベントを 2 つ入れ、他の居住者が撮ったことにしたクリップを 3 本ずつ入れておく
    private func seedEventsIfNeeded() {
        guard !eventClips.seeded else { return }
        eventClips.seeded = true
        for (daysAgo, title) in [(2, "屋上BBQ"), (9, "餅つき大会")] {
            let date = DateUtil.dateKey(Calendar.current.date(byAdding: .day, value: -daysAgo, to: Date())!)
            let row = MockEventClipState.EventRow(id: "event_seed\(daysAgo)", eventDate: date, title: title)
            eventClips.events.append(row)
            let authors = residents.filter { $0.id != myId }.shuffled().prefix(3)
            for (index, author) in authors.enumerated() {
                guard let ref = ref(author.id) else { continue }
                eventClips.clips.append(EventClip(
                    id: "\(Self.sampleClipPrefix)\(UUID().uuidString.prefix(8).lowercased())", eventId: row.id,
                    residentId: author.id, author: ref, durationMs: 2000,
                    createdAt: MockSeed.iso(minutesAgo: daysAgo * 1440 - index * 20)
                ))
            }
        }
    }
}
