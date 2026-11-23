import Foundation

/// 日記の「日常」— 1 人 1 日 3 本までの 2 秒クリップ。みんなが見られる（`/daily-clips`）
extension CollegeAPI {
    /// GET /daily-clips?date= — その日のみんなのクリップ（古い順）
    static func dailyClips(on date: String) async throws -> [DailyClip] {
        struct Response: Decodable { let clips: [DailyClip] }
        let body: Response = try await send(path: "/daily-clips", query: [URLQueryItem(name: "date", value: date)])
        return body.clips
    }

    /// GET /daily-clips/mine — 自分のクリップ全部（連続日数・カレンダーのサムネイル・思い出ビデオ用）
    static func myDailyClips() async throws -> [DailyClip] {
        struct Response: Decodable { let clips: [DailyClip] }
        let body: Response = try await send(path: "/daily-clips/mine")
        return body.clips
    }

    /// GET /daily-clips/counts?from=&to= — 日ごとのみんなの本数（62 日まで）
    static func dailyClipCounts(from: String, to: String) async throws -> [DailyClipCount] {
        struct Response: Decodable { let counts: [DailyClipCount] }
        let body: Response = try await send(
            path: "/daily-clips/counts",
            query: [URLQueryItem(name: "from", value: from), URLQueryItem(name: "to", value: to)]
        )
        return body.counts
    }

    /// POST /daily-clips — 切り出し済みの mp4 とサムネイル（JPEG）を multipart で送る。1 日 3 本を超えると 409
    static func postDailyClip(date: String, file: URL, thumbnail: Data?, durationMs: Int?) async throws -> DailyClip {
        struct Response: Decodable { let clip: DailyClip }
        var form = MultipartForm()
        form.addField("date", date)
        if let durationMs { form.addField("durationMs", "\(durationMs)") }
        form.addFile("file", filename: "clip.mp4", contentType: "video/mp4", data: try Data(contentsOf: file))
        if let thumbnail { form.addFile("thumbnail", filename: "thumbnail.jpg", contentType: "image/jpeg", data: thumbnail) }
        let body: Response = try await send(path: "/daily-clips", method: "POST", upload: form.finish())
        return body.clip
    }

    /// GET /daily-clips/:id/file — 動画本体を destination に保存する
    static func downloadDailyClip(_ clip: DailyClip, to destination: URL) async throws {
        try await download(path: "/daily-clips/\(clip.id)/file", to: destination)
    }

    /// GET /daily-clips/:id/thumbnail — サムネイルを destination に保存する
    static func downloadDailyThumbnail(_ clip: DailyClip, to destination: URL) async throws {
        try await download(path: "/daily-clips/\(clip.id)/thumbnail", to: destination)
    }

    /// DELETE /daily-clips/:id — 自分のクリップだけ消せる（その日の枠が戻る）
    static func deleteDailyClip(_ clip: DailyClip) async throws {
        let _: Empty = try await send(path: "/daily-clips/\(clip.id)", method: "DELETE")
    }
}
