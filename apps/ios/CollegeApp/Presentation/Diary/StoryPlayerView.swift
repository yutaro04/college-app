import AVFoundation
import Observation
import SwiftUI

/// ストーリー風プレーヤーで流す 1 本
struct StoryItem: Identifiable {
    let id: String
    let author: ResidentRef?
    /// 名前（自分なら「あなた」）や日付
    let title: String
    /// 時刻など
    let subtitle: String
    let isMine: Bool
    /// 動画のファイル（キャッシュが無ければダウンロードする）
    let load: () async -> URL?
}

/// Instagram のストーリー風の全画面プレーヤー。上に進み具合の細い棒、右をタップで次、左で前、下にスワイプで閉じる。
/// 1 本が終わると自動で次へ進み、最後まで行ったら閉じる
struct StoryPlayerView: View {
    @State var items: [StoryItem]
    var startIndex = 0
    /// 自分のクリップを消す（消せたら true）。nil なら削除ボタンを出さない
    var onDelete: ((StoryItem) async -> Bool)?
    /// 下に出す追加の操作（「この日に撮る」など）
    var footer: AnyView?

    @Environment(\.dismiss) private var dismiss
    @State private var model = StoryPlaybackModel()
    @State private var index = 0
    @State private var dragOffset: CGFloat = 0
    @State private var confirmingDelete = false

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            VStack(spacing: 0) {
                progressBars
                    .padding(.horizontal, 8)
                    .padding(.top, 8)
                header
                    .padding(.horizontal, 16)
                    .padding(.top, 12)
                Spacer()
                ZStack {
                    StoryVideoLayer(player: model.player)
                        .aspectRatio(DiaryStyle.clipAspect, contentMode: .fit)
                    if model.loading {
                        ProgressView().tint(.white)
                    } else if model.failed {
                        Text("動画を読み込めませんでした")
                            .font(.system(size: 13))
                            .foregroundStyle(.white.opacity(0.8))
                    }
                }
                Spacer()
                if let footer {
                    footer
                        .padding(.horizontal, 16)
                        .padding(.bottom, 16)
                }
            }
            // 左右のタップで前後（上の棒と名前の行は除く）
            .overlay {
                HStack(spacing: 0) {
                    Color.clear.contentShape(Rectangle()).onTapGesture { go(-1) }
                    Color.clear.contentShape(Rectangle()).onTapGesture { go(1) }
                }
                .padding(.top, 72)
                .padding(.bottom, footer == nil ? 0 : 80)
            }
        }
        .offset(y: dragOffset)
        .gesture(
            DragGesture(minimumDistance: 20)
                .onChanged { value in dragOffset = max(0, value.translation.height) }
                .onEnded { value in
                    if value.translation.height > 120 {
                        dismiss()
                    } else {
                        withAnimation(.easeOut(duration: 0.2)) { dragOffset = 0 }
                    }
                }
        )
        .preferredColorScheme(.dark)
        .statusBarHidden()
        .onAppear {
            index = min(max(0, startIndex), max(0, items.count - 1))
            model.onFinished = { go(1) }
            play()
        }
        .onDisappear { model.stop() }
        .confirmationDialog("このクリップを削除しますか", isPresented: $confirmingDelete, titleVisibility: .visible) {
            Button("削除", role: .destructive) { Task { await deleteCurrent() } }
            Button("やめる", role: .cancel) { model.player.play() }
        }
    }

    private var current: StoryItem? { items.indices.contains(index) ? items[index] : nil }

    private var progressBars: some View {
        HStack(spacing: 4) {
            ForEach(Array(items.enumerated()), id: \.element.id) { offset, _ in
                GeometryReader { geo in
                    Capsule().fill(Color.white.opacity(0.3))
                        .overlay(alignment: .leading) {
                            Capsule().fill(Color.white)
                                .frame(width: geo.size.width * fill(for: offset))
                        }
                }
                .frame(height: 2)
            }
        }
    }

    private func fill(for offset: Int) -> CGFloat {
        if offset < index { return 1 }
        if offset > index { return 0 }
        return model.progress
    }

    private var header: some View {
        HStack(spacing: 10) {
            if let author = current?.author {
                DiaryAvatar(ref: author, size: 32)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(current?.title ?? "")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(.white)
                if let subtitle = current?.subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 12))
                        .monospacedDigit()
                        .foregroundStyle(.white.opacity(0.7))
                }
            }
            Spacer()
            if onDelete != nil, current?.isMine == true {
                Button {
                    model.player.pause()
                    confirmingDelete = true
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 18))
                        .frame(width: 44, height: 44)
                }
                .foregroundStyle(.white)
                .accessibilityLabel("削除")
            }
            Button {
                dismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 20))
                    .frame(width: 44, height: 44)
            }
            .foregroundStyle(.white)
            .accessibilityLabel("閉じる")
        }
        .frame(height: 44)
    }

    private func go(_ step: Int) {
        let next = index + step
        if next < 0 {
            model.restart()
            return
        }
        guard next < items.count else {
            dismiss()
            return
        }
        index = next
        play()
    }

    private func play() {
        guard let item = current else { return }
        let upcoming = items.indices.contains(index + 1) ? items[index + 1] : nil
        model.play(item, preload: upcoming)
    }

    private func deleteCurrent() async {
        guard let item = current, let onDelete else { return }
        if await onDelete(item) {
            items.remove(at: index)
            if items.isEmpty {
                dismiss()
            } else {
                index = min(index, items.count - 1)
                play()
            }
        } else {
            model.player.play()
        }
    }
}

/// プレーヤーの中身（AVPlayer と進み具合）
@MainActor
@Observable
final class StoryPlaybackModel {
    let player = AVPlayer()
    private(set) var progress: CGFloat = 0
    private(set) var loading = false
    private(set) var failed = false
    var onFinished: (() -> Void)?

    private var timeObserver: Any?
    private var endObserver: NSObjectProtocol?
    private var loadTask: Task<Void, Never>?
    private var generation = 0

    init() {
        player.actionAtItemEnd = .pause
    }

    func play(_ item: StoryItem, preload next: StoryItem?) {
        generation += 1
        let current = generation
        loadTask?.cancel()
        player.pause()
        player.replaceCurrentItem(with: nil)
        progress = 0
        failed = false
        loading = true
        loadTask = Task {
            let url = await item.load()
            guard !Task.isCancelled, current == self.generation else { return }
            self.loading = false
            guard let url else {
                self.failed = true
                // 読めなかったら少し見せてから次へ
                try? await Task.sleep(for: .seconds(1.5))
                if current == self.generation { self.onFinished?() }
                return
            }
            self.start(url)
            // 次の 1 本を先に取っておく（ダウンロードが要るとき待たせないように）
            if let next { _ = await next.load() }
        }
    }

    func restart() {
        player.seek(to: .zero)
        player.play()
    }

    func stop() {
        loadTask?.cancel()
        player.pause()
        removeObservers()
    }

    private func start(_ url: URL) {
        removeObservers()
        let item = AVPlayerItem(url: url)
        player.replaceCurrentItem(with: item)
        timeObserver = player.addPeriodicTimeObserver(forInterval: CMTime(value: 1, timescale: 30), queue: .main) { [weak self] time in
            MainActor.assumeIsolated {
                guard let self, let item = self.player.currentItem else { return }
                let duration = item.duration.seconds
                guard duration.isFinite, duration > 0 else { return }
                self.progress = min(1, CGFloat(time.seconds / duration))
            }
        }
        endObserver = NotificationCenter.default.addObserver(
            forName: AVPlayerItem.didPlayToEndTimeNotification, object: item, queue: .main
        ) { [weak self] _ in
            MainActor.assumeIsolated {
                self?.progress = 1
                self?.onFinished?()
            }
        }
        player.play()
    }

    private func removeObservers() {
        if let timeObserver { player.removeTimeObserver(timeObserver) }
        timeObserver = nil
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        endObserver = nil
    }
}

private struct StoryVideoLayer: UIViewRepresentable {
    let player: AVPlayer

    func makeUIView(context: Context) -> PlayerLayerView {
        let view = PlayerLayerView()
        view.playerLayer.player = player
        view.playerLayer.videoGravity = .resizeAspect
        return view
    }

    func updateUIView(_ uiView: PlayerLayerView, context: Context) {}
}
