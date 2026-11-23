import AVFoundation
import UIKit

enum ClipError: LocalizedError {
    case noVideoTrack
    case exportFailed(String)

    var errorDescription: String? {
        switch self {
        case .noVideoTrack: return "動画を読み込めませんでした"
        case .exportFailed(let message): return "動画の書き出しに失敗しました（\(message)）"
        }
    }
}

/// クリップの切り出し・サムネイル
enum ClipProcessing {
    /// 1 本あたりの長さ（setlog の 1 秒より少し長い 2 秒）
    static let clipSeconds = 2.0

    /// 日常のクリップの大きさ（毎日撮るので R2 の容量を抑えて 720p）
    static let dailySize = CGSize(width: 1280, height: 720)
    /// イベントのクリップの大きさ
    static let eventSize = CGSize(width: 1920, height: 1080)

    /// 撮影・選択した動画の先頭 2 秒を、横長（16:9）の mp4 で書き出す。既存ファイルは上書きする。
    /// 動画は横画面に固定するので、縦で撮った動画は中央を横長に切り抜く（`MemoryVideoComposer.fillTransform` と同じ揃え方）。
    /// クリップはこのままアップロードするので、4K で撮った動画も `size` に落として軽くする
    static func trimToClip(source: URL, destination: URL, size: CGSize) async throws {
        let asset = AVURLAsset(url: source)
        guard let track = try await asset.loadTracks(withMediaType: .video).first else { throw ClipError.noVideoTrack }
        let duration = try await asset.load(.duration)
        let length = CMTimeMinimum(duration, CMTime(seconds: clipSeconds, preferredTimescale: 600))

        let layer = AVMutableVideoCompositionLayerInstruction(assetTrack: track)
        layer.setTransform(try await MemoryVideoComposer.fillTransform(for: track, renderSize: size), at: .zero)
        let instruction = AVMutableVideoCompositionInstruction()
        instruction.timeRange = CMTimeRange(start: .zero, duration: length)
        instruction.layerInstructions = [layer]
        let composition = AVMutableVideoComposition()
        composition.renderSize = size
        composition.frameDuration = CMTime(value: 1, timescale: 30)
        composition.instructions = [instruction]

        guard let export = AVAssetExportSession(asset: asset, presetName: AVAssetExportPresetHighestQuality) else {
            throw ClipError.exportFailed("export session")
        }
        let temp = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).mp4")
        export.outputURL = temp
        export.outputFileType = .mp4
        export.timeRange = CMTimeRange(start: .zero, duration: length)
        export.videoComposition = composition
        await export.export()
        guard export.status == .completed else {
            throw ClipError.exportFailed(export.error?.localizedDescription ?? "unknown")
        }

        try? FileManager.default.removeItem(at: destination)
        try FileManager.default.moveItem(at: temp, to: destination)
    }

    /// 一覧用の小さなサムネイル（JPEG）。日常のクリップと一緒にアップロードする
    static func thumbnailJPEG(for url: URL) async -> Data? {
        await thumbnail(for: url, maxSize: 480)?.jpegData(compressionQuality: 0.7)
    }

    /// 動画の長さ（ミリ秒）。読めなければ nil
    static func durationMs(of url: URL) async -> Int? {
        guard let duration = try? await AVURLAsset(url: url).load(.duration), duration.isNumeric else { return nil }
        return Int((duration.seconds * 1000).rounded())
    }

    /// 先頭フレームのサムネイル（向きを反映する）
    static func thumbnail(for url: URL, maxSize: CGFloat = 300) async -> UIImage? {
        let generator = AVAssetImageGenerator(asset: AVURLAsset(url: url))
        generator.appliesPreferredTrackTransform = true
        generator.maximumSize = CGSize(width: maxSize, height: maxSize)
        guard let (image, _) = try? await generator.image(at: CMTime(seconds: 0.1, preferredTimescale: 600)) else {
            return nil
        }
        return UIImage(cgImage: image)
    }
}

/// サムネイルのメモリキャッシュ
@MainActor
final class ThumbnailCache {
    static let shared = ThumbnailCache()
    private var cache: [URL: UIImage] = [:]

    func image(for url: URL) async -> UIImage? {
        if let cached = cache[url] { return cached }
        let image = await ClipProcessing.thumbnail(for: url)
        cache[url] = image
        return image
    }

    func invalidate(_ url: URL) {
        cache[url] = nil
    }
}
