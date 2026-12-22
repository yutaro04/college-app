import AVFoundation
import PhotosUI
import SwiftUI

extension View {
    /// アプリ内カメラを全画面で開く。`onUse` には 2 秒・横長に切り出し済みのファイルが渡る（投稿まで済ませて返す。失敗したら throw）
    func clipCamera(
        isPresented: Binding<Bool>,
        size: CGSize,
        title: String,
        onUse: @escaping (URL) async throws -> Void
    ) -> some View {
        fullScreenCover(isPresented: isPresented) {
            ClipCameraView(outputSize: size, title: title, onUse: onUse)
        }
    }
}

/// 日記のアプリ内カメラ（SetLog 風）。黒い全画面に 16:9 のファインダー、大きな撮影ボタンで 2 秒だけ撮る。
/// 撮り終えたら切り出した 2 秒を繰り返し再生して「撮り直す / 使う」を選ぶ
struct ClipCameraView: View {
    let outputSize: CGSize
    let title: String
    let onUse: (URL) async throws -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase

    @State private var camera = CameraController()
    @State private var stage: Stage = .camera
    @State private var progress: CGFloat = 0
    @State private var libraryItem: PhotosPickerItem?
    @State private var message: String?
    @State private var posting = false

    enum Stage: Equatable {
        case camera
        case processing
        case review(URL)
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            switch stage {
            case .camera, .processing:
                cameraStage
            case .review(let url):
                reviewStage(url)
            }
        }
        .preferredColorScheme(.dark)
        .statusBarHidden()
        .task { await camera.start() }
        .onDisappear { camera.stop() }
        .onChange(of: scenePhase) { _, phase in
            guard stage == .camera else { return }
            if phase == .active { Task { await camera.start() } } else { camera.stop() }
        }
        .onChange(of: camera.recordedURL) { _, url in
            guard let url else { return }
            camera.recordedURL = nil
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            Task { await process(url, deleteSource: true) }
        }
        .onChange(of: camera.isRecording) { _, recording in
            if recording {
                progress = 0
                withAnimation(.linear(duration: ClipProcessing.clipSeconds)) { progress = 1 }
            } else {
                progress = 0
            }
        }
        .onChange(of: libraryItem) { _, item in
            guard let item else { return }
            libraryItem = nil
            Task {
                stage = .processing
                if let movie = try? await item.loadTransferable(type: PickedMovie.self) {
                    await process(movie.url, deleteSource: true)
                } else {
                    stage = .camera
                    message = "動画を読み込めませんでした"
                }
            }
        }
    }

    // MARK: - 撮影

    private var cameraStage: some View {
        VStack(spacing: 0) {
            topBar
            ZStack {
                if camera.permission == .denied {
                    deniedView
                } else {
                    viewfinder
                }
            }
            .frame(maxHeight: .infinity)
            bottomBar
        }
        .overlay {
            if stage == .processing {
                VStack(spacing: 12) {
                    ProgressView().tint(.white).controlSize(.large)
                    Text("2秒に切り出しています")
                        .font(.system(size: 13))
                        .foregroundStyle(.white.opacity(0.8))
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color.black.opacity(0.6))
            }
        }
    }

    private var topBar: some View {
        HStack(spacing: 16) {
            iconButton("xmark", label: "閉じる") { dismiss() }
            if camera.hasTorch {
                iconButton(camera.torchOn ? "bolt.fill" : "bolt.slash", label: "ライト") { camera.toggleTorch() }
                    .foregroundStyle(camera.torchOn ? Color.yellow : .white)
            }
            Spacer()
            Text(title)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(.white)
                .opacity(camera.orientation.isLandscape ? 0 : 1)
            Spacer()
            iconButton("arrow.triangle.2.circlepath.camera", label: "カメラを切り替える") {
                Task { await camera.switchCamera() }
            }
            .disabled(camera.isRecording)
        }
        .padding(.horizontal, 16)
        .frame(height: 52)
    }

    private func iconButton(_ symbol: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol)
                .font(.system(size: 20, weight: .regular))
                .frame(width: 44, height: 44)
                .rotationEffect(.degrees(camera.orientation.iconRotation))
                .animation(.easeOut(duration: 0.25), value: camera.orientation)
        }
        .foregroundStyle(.white)
        .accessibilityLabel(label)
    }

    /// 縦長のプレビュー（センサーの 16:9 を縦に表示）の上に、実際に残る範囲の枠を出す。
    /// 縦持ちなら中央の横長の帯だけが残り、横持ちならプレビュー全体が残る
    private var viewfinder: some View {
        GeometryReader { geo in
            let previewWidth = min(geo.size.width, geo.size.height * 9 / 16)
            let previewHeight = previewWidth * 16 / 9
            let landscape = camera.orientation.isLandscape
            let bandHeight = landscape ? previewHeight : previewWidth * 9 / 16
            ZStack {
                CameraPreview(session: camera.session, position: camera.position)
                    .frame(width: previewWidth, height: previewHeight)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                // 残らない部分を暗くする
                Rectangle()
                    .fill(Color.black.opacity(0.6))
                    .frame(width: previewWidth, height: previewHeight)
                    .mask {
                        Rectangle()
                            .overlay {
                                Rectangle()
                                    .frame(width: previewWidth, height: bandHeight)
                                    .blendMode(.destinationOut)
                            }
                            .compositingGroup()
                    }
                    .allowsHitTesting(false)

                RoundedRectangle(cornerRadius: landscape ? 12 : 2, style: .continuous)
                    .stroke(Color.white.opacity(0.5), lineWidth: 1)
                    .frame(width: previewWidth, height: bandHeight)
                    .allowsHitTesting(false)

                if !landscape, !camera.isRecording {
                    Text("横に持つと画面いっぱいに撮れます")
                        .font(.system(size: 12))
                        .foregroundStyle(.white.opacity(0.75))
                        .offset(y: bandHeight / 2 + 20)
                }

                if let error = message ?? camera.error {
                    Text(error)
                        .font(.system(size: 13))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(Color.black.opacity(0.6), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        .offset(y: -bandHeight / 2 - 24)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .animation(.easeOut(duration: 0.3), value: landscape)
        }
    }

    private var bottomBar: some View {
        let iconRotation = camera.orientation.iconRotation
        return HStack {
            PhotosPicker(selection: $libraryItem, matching: .videos) {
                Image(systemName: "photo.on.rectangle")
                    .font(.system(size: 20))
                    .foregroundStyle(.white)
                    .frame(width: 48, height: 48)
                    .background(Color.white.opacity(0.15), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .rotationEffect(.degrees(iconRotation))
            }
            .accessibilityLabel("ライブラリから選ぶ")
            .disabled(camera.isRecording || stage == .processing)
            .frame(maxWidth: .infinity, alignment: .leading)

            shutter

            Text("2秒")
                .font(.system(size: 13, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(.white.opacity(0.7))
                .rotationEffect(.degrees(camera.orientation.iconRotation))
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .padding(.horizontal, 24)
        .frame(height: 120)
    }

    private var shutter: some View {
        Button {
            message = nil
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            camera.record()
        } label: {
            ZStack {
                Circle()
                    .stroke(Color.white, lineWidth: 4)
                Circle()
                    .trim(from: 0, to: progress)
                    .stroke(DiaryStyle.accentOnDark, style: StrokeStyle(lineWidth: 4, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                RoundedRectangle(cornerRadius: camera.isRecording ? 8 : 29, style: .continuous)
                    .fill(camera.isRecording ? DiaryStyle.accentOnDark : Color.white)
                    .frame(width: camera.isRecording ? 28 : 58, height: camera.isRecording ? 28 : 58)
                    .animation(.easeOut(duration: 0.2), value: camera.isRecording)
            }
            .frame(width: 72, height: 72)
        }
        .buttonStyle(DiaryPressableStyle())
        .disabled(camera.isRecording || camera.permission != .granted || stage == .processing)
        .accessibilityLabel("2秒撮る")
    }

    private var deniedView: some View {
        VStack(spacing: 16) {
            Image(systemName: "video.slash")
                .font(.system(size: 32))
                .foregroundStyle(.white.opacity(0.6))
            Text("カメラへのアクセスが許可されていません。設定アプリで「カメラ」と「マイク」をオンにしてください")
                .font(.system(size: 15))
                .foregroundStyle(.white.opacity(0.8))
                .multilineTextAlignment(.center)
            Button("設定を開く") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
            .buttonStyle(DarkSecondaryButtonStyle())
            .frame(width: 200)
        }
        .padding(.horizontal, 32)
    }

    // MARK: - 確認

    private func reviewStage(_ url: URL) -> some View {
        VStack(spacing: 24) {
            HStack {
                Spacer()
                Text("この2秒を使いますか")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(.white)
                Spacer()
            }
            .frame(height: 52)
            Spacer()
            LoopingPlayerView(url: url)
                .aspectRatio(DiaryStyle.clipAspect, contentMode: .fit)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .padding(.horizontal, 16)
            if let message {
                Text(message)
                    .font(.system(size: 13))
                    .foregroundStyle(.white.opacity(0.8))
            }
            Spacer()
            HStack(spacing: 12) {
                Button("撮り直す") {
                    try? FileManager.default.removeItem(at: url)
                    message = nil
                    stage = .camera
                    Task { await camera.start() }
                }
                .buttonStyle(DarkSecondaryButtonStyle())
                .disabled(posting)

                Button {
                    Task { await use(url) }
                } label: {
                    if posting {
                        ProgressView().tint(.white)
                    } else {
                        Text("使う")
                    }
                }
                .buttonStyle(DiaryPrimaryButtonStyle())
                .disabled(posting)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
    }

    // MARK: - 処理

    private func process(_ source: URL, deleteSource: Bool) async {
        stage = .processing
        camera.stop()
        let output = FileManager.default.temporaryDirectory.appendingPathComponent("clip-\(UUID().uuidString).mp4")
        do {
            try await ClipProcessing.trimToClip(source: source, destination: output, size: outputSize)
            if deleteSource { try? FileManager.default.removeItem(at: source) }
            stage = .review(output)
        } catch {
            message = error.localizedDescription
            stage = .camera
            await camera.start()
        }
    }

    private func use(_ url: URL) async {
        posting = true
        defer { posting = false }
        do {
            try await onUse(url)
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            try? FileManager.default.removeItem(at: url)
            dismiss()
        } catch {
            message = error.localizedDescription
        }
    }
}

/// 黒地の上の二次ボタン
struct DarkSecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .frame(height: 44)
            .background(Color.white.opacity(0.15), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

/// カメラのプレビュー。向きは `AVCaptureDevice.RotationCoordinator` に任せる（Apple の推奨）。
/// 前カメラと後ろカメラではセンサーの向きが違うので、決め打ちの角度（90 度）では前カメラが横倒しになった。
/// カメラを切り替えるたびにそのカメラ用の RotationCoordinator を作り直し、角度が変わるたびにプレビューの接続へ当てる
private struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession
    /// 切り替えたら `updateUIView` が呼ばれ、新しいカメラ用に作り直す
    let position: AVCaptureDevice.Position

    func makeUIView(context: Context) -> PreviewView {
        let view = PreviewView()
        view.previewLayer.session = session
        view.previewLayer.videoGravity = .resizeAspectFill
        view.track(position: position)
        return view
    }

    func updateUIView(_ uiView: PreviewView, context: Context) { uiView.track(position: position) }

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }

        private var trackedPosition: AVCaptureDevice.Position?
        private var coordinator: AVCaptureDevice.RotationCoordinator?
        private var angleObservation: NSKeyValueObservation?
        private var portObserver: NSObjectProtocol?

        override init(frame: CGRect) {
            super.init(frame: frame)
            // 切り替え直後はプレビューの接続が少し遅れて作り直されるので、入力の形式が変わった通知でも当て直す
            portObserver = NotificationCenter.default.addObserver(
                forName: AVCaptureInput.Port.formatDescriptionDidChangeNotification, object: nil, queue: .main
            ) { [weak self] _ in
                MainActor.assumeIsolated { self?.applyAngle() }
            }
        }

        required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

        deinit {
            if let portObserver { NotificationCenter.default.removeObserver(portObserver) }
        }

        func track(position: AVCaptureDevice.Position) {
            if trackedPosition != position || coordinator == nil {
                trackedPosition = position
                angleObservation = nil
                coordinator = nil
                if let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position) {
                    let coordinator = AVCaptureDevice.RotationCoordinator(device: device, previewLayer: previewLayer)
                    self.coordinator = coordinator
                    angleObservation = coordinator.observe(\.videoRotationAngleForHorizonLevelPreview, options: [.new]) { [weak self] _, _ in
                        DispatchQueue.main.async { self?.applyAngle() }
                    }
                }
            }
            applyAngle()
        }

        override func layoutSubviews() {
            super.layoutSubviews()
            applyAngle()
        }

        func applyAngle() {
            let angle = coordinator?.videoRotationAngleForHorizonLevelPreview ?? 90
            if let connection = previewLayer.connection, connection.isVideoRotationAngleSupported(angle),
               connection.videoRotationAngle != angle {
                connection.videoRotationAngle = angle
            }
        }
    }
}

/// 操作部のない、繰り返し再生するだけの動画
struct LoopingPlayerView: UIViewRepresentable {
    let url: URL

    func makeUIView(context: Context) -> PlayerLayerView {
        let view = PlayerLayerView()
        let player = AVQueuePlayer()
        player.isMuted = false
        context.coordinator.looper = AVPlayerLooper(player: player, templateItem: AVPlayerItem(url: url))
        view.playerLayer.player = player
        view.playerLayer.videoGravity = .resizeAspectFill
        player.play()
        return view
    }

    func updateUIView(_ uiView: PlayerLayerView, context: Context) {}

    static func dismantleUIView(_ uiView: PlayerLayerView, coordinator: Coordinator) {
        uiView.playerLayer.player?.pause()
        uiView.playerLayer.player = nil
        coordinator.looper = nil
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator {
        var looper: AVPlayerLooper?
    }
}

/// AVPlayerLayer をそのまま持つ UIView
final class PlayerLayerView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}
