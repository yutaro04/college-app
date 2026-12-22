import AVKit
import PhotosUI
import SwiftUI

/// フォトライブラリの動画を一時ファイルとして受け取る
struct PickedMovie: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(contentType: .movie) { movie in
            SentTransferredFile(movie.url)
        } importing: { received in
            let copy = FileManager.default.temporaryDirectory
                .appendingPathComponent("\(UUID().uuidString).\(received.file.pathExtension)")
            try FileManager.default.copyItem(at: received.file, to: copy)
            return PickedMovie(url: copy)
        }
    }
}

/// クリップのサムネイル
struct ClipThumbnail: View {
    let url: URL
    var revision = 0
    var cornerRadius: CGFloat = 8

    @State private var image: UIImage?

    var body: some View {
        // 大きさは呼び出し側の枠で決め、画像は枠に合わせて切り抜く
        DiaryStyle.raised
            .overlay {
                if let image {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .task(id: "\(url.path)#\(revision)") {
            image = await ThumbnailCache.shared.image(for: url)
        }
    }
}

/// 動画をループ再生し、共有（写真に保存など）できるシート（思い出ビデオの書き出し結果に使う）
struct VideoPlayerSheet: View {
    let url: URL
    let title: String
    var extraActions: AnyView?

    @Environment(\.dismiss) private var dismiss
    @State private var player: AVQueuePlayer?
    @State private var looper: AVPlayerLooper?

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                if let player {
                    VideoPlayer(player: player)
                        .aspectRatio(16 / 9, contentMode: .fit)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                ShareLink(item: url) {
                    Label("保存・共有", systemImage: "square.and.arrow.up")
                }
                .buttonStyle(DiarySecondaryButtonStyle())
                if let extraActions { extraActions }
            }
            .padding(16)
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("閉じる") { dismiss() }
                }
            }
        }
        .onAppear {
            let queue = AVQueuePlayer()
            looper = AVPlayerLooper(player: queue, templateItem: AVPlayerItem(url: url))
            player = queue
            queue.play()
        }
        .onDisappear { player?.pause() }
    }
}

/// 自分の端末にある音源ファイル（MP3 など）を選ぶ。選んだファイルは一時領域にコピーして返す
/// （YouTube などからの音声抽出は行わない。AGENTS.md の決定事項）
struct MusicPickerButton: View {
    @Binding var music: URL?
    var required = false

    @State private var importing = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Image(systemName: "music.note")
                    .font(.system(size: 18))
                    .foregroundStyle(DiaryStyle.textSecondary)
                Text(music?.lastPathComponent ?? (required ? "音源を選んでください（必須）" : "音源なし（クリップの音を使う）"))
                    .font(.system(size: 15))
                    .foregroundStyle(music == nil ? DiaryStyle.textMuted : DiaryStyle.textPrimary)
                    .lineLimit(1)
                Spacer()
                if music != nil, !required {
                    Button("外す") { music = nil }
                        .font(.system(size: 13))
                        .foregroundStyle(DiaryStyle.textSecondary)
                }
                Button("選ぶ") { importing = true }
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(DiaryStyle.textPrimary)
            }
            Text("自分で用意した、使ってよい音源（MP3 など）だけを選んでください")
                .font(.system(size: 12))
                .foregroundStyle(DiaryStyle.textMuted)
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.mp3, .audio]) { result in
            guard case .success(let picked) = result else { return }
            let accessing = picked.startAccessingSecurityScopedResource()
            defer { if accessing { picked.stopAccessingSecurityScopedResource() } }
            let copy = FileManager.default.temporaryDirectory.appendingPathComponent(picked.lastPathComponent)
            try? FileManager.default.removeItem(at: copy)
            if (try? FileManager.default.copyItem(at: picked, to: copy)) != nil {
                music = copy
            }
        }
    }
}
