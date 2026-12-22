import UIKit

/// プロフィール画像の下ごしらえ。中央を正方形に切り抜き、512px の JPEG にする（API は 1MB まで）
enum AvatarImage {
    static let side: CGFloat = 512

    static func jpeg(from image: UIImage) -> Data? {
        let size = image.size
        guard size.width > 0, size.height > 0 else { return nil }
        // 短い辺を side に合わせて拡大縮小し、はみ出た分を左右（上下）均等に落とす
        let scale = side / min(size.width, size.height)
        let drawn = CGSize(width: size.width * scale, height: size.height * scale)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format)
        let square = renderer.image { _ in
            image.draw(in: CGRect(
                x: (side - drawn.width) / 2, y: (side - drawn.height) / 2,
                width: drawn.width, height: drawn.height
            ))
        }
        return square.jpegData(compressionQuality: 0.8)
    }
}
