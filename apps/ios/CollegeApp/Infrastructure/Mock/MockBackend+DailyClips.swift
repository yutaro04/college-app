import Foundation

/// `/daily-clips`（日記の日常。1 人 1 日 3 本まで、みんなが見られる）。
/// モックのサーバーは動画本体もサムネイルも持たない。他の人のクリップ（と最初から入っている自分のクリップ）は ID を
/// `sampleClipPrefix` で始め、アプリ側（`DiaryStore`）がダウンロードの代わりにサンプル動画を作る。
/// 自分で投稿したものはアプリが手元に持っている
extension MockBackend {
    func dailyClipsAPI(method: String, path: [String], query: [URLQueryItem], body: Data?) -> Reply {
        seedDailyClipsIfNeeded()
        let id = path.count > 1 ? path[1] : ""
        switch (method, path.count) {
        case ("GET", 1):
            let date = query.value("date") ?? ""
            return encode(["clips": dailyClips.filter { $0.date == date }.sorted { $0.createdAt < $1.createdAt }])

        case ("GET", 2) where id == "mine":
            return encode(["clips": dailyClips.filter { $0.residentId == myId }.sorted { ($0.date, $0.createdAt) < ($1.date, $1.createdAt) }])

        case ("GET", 2) where id == "counts":
            let from = query.value("from") ?? "", to = query.value("to") ?? ""
            let counts = Dictionary(grouping: dailyClips.filter { $0.date >= from && $0.date <= to }, by: \.date)
                .map { DailyClipCount(date: $0.key, count: $0.value.count) }
                .sorted { $0.date < $1.date }
            return encode(["counts": counts])

        case ("POST", 1):
            guard let date = Self.multipartField("date", in: body) else { return error(400, "date を yyyy-MM-dd で指定してください") }
            guard dailyClips.filter({ $0.residentId == myId && $0.date == date }).count < 3 else {
                return error(409, "1 日に投稿できるのは 3 本までです")
            }
            let clip = DailyClip(
                id: "daily_\(UUID().uuidString.prefix(8).lowercased())", date: date, residentId: myId,
                author: ref(myId)!, durationMs: 2000, hasThumbnail: true, createdAt: ISODate.string(from: Date())
            )
            dailyClips.append(clip)
            return encode(["clip": clip], status: 201)

        case ("DELETE", 2):
            guard let clip = dailyClips.first(where: { $0.id == id }) else { return error(404, "クリップが見つかりません") }
            guard clip.residentId == myId else { return error(403, "自分のクリップだけ削除できます") }
            dailyClips.removeAll { $0.id == id }
            return Reply(status: 204, data: Data())

        default:
            return notFound()
        }
    }

    /// 過去 2 週間、みんなが 0〜3 本ずつ撮ったことにする。自分はところどころ抜けて 1 本ずつ
    private func seedDailyClipsIfNeeded() {
        guard !dailyClipsSeeded else { return }
        dailyClipsSeeded = true
        let others = residents.filter { $0.id != myId }
        for offset in 1...14 {
            let date = DateUtil.dateKey(Calendar.current.date(byAdding: .day, value: -offset, to: Date())!)
            var authors = Array(others.shuffled().prefix(offset % 4))
            if ![4, 9].contains(offset), let me = residents.first(where: { $0.id == myId }) { authors.append(me) }
            for (index, author) in authors.enumerated() {
                guard let ref = ref(author.id) else { continue }
                dailyClips.append(DailyClip(
                    id: "\(Self.sampleClipPrefix)d\(offset)-\(index)", date: date, residentId: author.id, author: ref,
                    durationMs: 2000, hasThumbnail: false,
                    createdAt: MockSeed.iso(minutesAgo: offset * 1440 - index * 30)
                ))
            }
        }
    }

    /// multipart の本文からテキストの項目を取り出す（モックで date を読むためだけの簡易版）
    private static func multipartField(_ name: String, in body: Data?) -> String? {
        guard let body, let text = String(data: body.prefix(4096), encoding: .isoLatin1) else { return nil }
        let marker = "name=\"\(name)\"\r\n\r\n"
        guard let start = text.range(of: marker)?.upperBound, let end = text[start...].range(of: "\r\n")?.lowerBound else {
            return nil
        }
        return String(text[start..<end])
    }
}
