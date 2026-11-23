import Foundation

/// 日記の「日常」の 2 秒クリップ（`services/api` の `daily_clips`）。1 人 1 日 3 本まで、みんなが見られる。
/// 動画は `GET /daily-clips/:id/file`、一覧用のサムネイルは `/thumbnail` から取り、端末にキャッシュする（`ClipFileStore`）
struct DailyClip: Codable, Identifiable, Hashable {
    let id: String
    /// yyyy-MM-dd
    let date: String
    let residentId: String
    let author: ResidentRef
    let durationMs: Int?
    /// 一覧用の JPEG があるか（サーバー側の 0009 より前の投稿には無い。そのときは動画から作る）
    let hasThumbnail: Bool
    let createdAt: String
}

/// 日ごとのみんなの本数（カレンダーの月表示用）
struct DailyClipCount: Codable, Hashable {
    let date: String
    let count: Int
}
