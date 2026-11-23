import Foundation

/// 2 秒クリップの端末内保存先（Application Support/Clips 以下）。
///
/// - 日常: `Clips/daily-cache/<clipId>.mp4` と `Clips/daily-thumbs/<clipId>.jpg`。正はサーバー（R2）で、ここはキャッシュ。
///   サムネイルは一覧を開いたときに取り、動画は再生・思い出ビデオのときに取る
/// - イベント: `Clips/event-cache/<eventId>/<clipId>.mp4`。正はサーバー（R2）で、ここはダウンロードしたもののキャッシュ
enum ClipFileStore {
    private static var root: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return base.appendingPathComponent("Clips", isDirectory: true)
    }

    private static func directory(_ components: String...) -> URL {
        let url = components.reduce(root) { $0.appendingPathComponent($1, isDirectory: true) }
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    // MARK: - 日常

    /// クリップの中身は変わらない（撮り直しは別のクリップ）ので、一度取れば取り直さない
    static func dailyClipURL(_ clip: DailyClip) -> URL {
        directory("daily-cache").appendingPathComponent("\(safe(clip.id)).mp4")
    }

    static func dailyThumbnailURL(_ clip: DailyClip) -> URL {
        directory("daily-thumbs").appendingPathComponent("\(safe(clip.id)).jpg")
    }

    static func exists(_ url: URL) -> Bool {
        FileManager.default.fileExists(atPath: url.path)
    }

    // MARK: - イベント

    /// サーバーから取ったイベントクリップのキャッシュ。クリップの中身は変わらないので、一度取れば取り直さない
    static func eventClipURL(_ clip: EventClip) -> URL {
        directory("event-cache", safe(clip.eventId)).appendingPathComponent("\(safe(clip.id)).mp4")
    }

    static func isCached(_ clip: EventClip) -> Bool {
        FileManager.default.fileExists(atPath: eventClipURL(clip).path)
    }

    /// 投稿前に切り出したクリップの一時置き場（投稿できたら `eventClipURL` に移す）
    static func newPendingClipURL() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("clip-\(UUID().uuidString).mp4")
    }

    static func delete(_ url: URL) {
        try? FileManager.default.removeItem(at: url)
    }

    /// ID はサーバー由来なので、ファイル名に使えない文字を置き換えておく
    private static func safe(_ id: String) -> String {
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-_"))
        return String(id.unicodeScalars.map { allowed.contains($0) ? Character($0) : "_" })
    }

    // MARK: - 書き出し先

    /// 思い出ビデオの書き出し先（一時ファイル。共有・保存はユーザーが行う）
    static func newExportURL() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("memory-\(UUID().uuidString).mp4")
    }
}
