import Foundation

/// 日記の「イベント」用の 2 秒クリップ（`services/api` の `event_video_clips`）。参加者みんなで撮ってみんなで見る。
/// 動画本体は `GET /events/:eventId/clips/:clipId/file` から取り、端末にキャッシュする（`ClipFileStore`）
struct EventClip: Codable, Identifiable, Hashable {
    let id: String
    let eventId: String
    let residentId: String
    let author: ResidentRef
    let durationMs: Int?
    let createdAt: String
}

/// クリップを集めるイベント（`events` の行）とクリップ数。カレンダーの予定とは結び付けず、居住者がその都度作る
struct EventSummary: Codable, Identifiable, Hashable {
    let id: String
    let title: String
    /// yyyy-MM-dd
    let eventDate: String
    let clipCount: Int
}
