@preconcurrency import AVFoundation
import CoreMotion
import Observation
import UIKit

/// 日記のアプリ内カメラ。AVCaptureSession で 2 秒だけ録画する。
/// - アプリは縦固定なので、端末の向きは CoreMotion の重力から取る（画面の回転ロック中でも分かる）
/// - 横に持っていれば横長で録画する（録画の接続の回転角を変える）。縦のままなら縦で録り、あとで `ClipProcessing` が中央を 16:9 に切り抜く
/// - セッションの操作はすべて専用のキューで行い、画面に出す状態だけをメインスレッドで更新する
@MainActor
@Observable
final class CameraController: NSObject {
    enum Permission { case unknown, granted, denied }

    /// 端末の持ち方（画面の向きではない）
    enum HoldOrientation: Equatable {
        case portrait, landscapeLeft, landscapeRight

        var isLandscape: Bool { self != .portrait }

        /// 画面上のアイコンを回す角度（横に持ったとき文字やアイコンが正立して見えるように）
        var iconRotation: Double {
            switch self {
            case .portrait: return 0
            case .landscapeLeft: return 90
            case .landscapeRight: return -90
            }
        }

        /// 録画の接続に設定する回転角（0 = ホームボタン右の横持ち、90 = 縦持ち、180 = 反対の横持ち）
        var captureRotationAngle: CGFloat {
            switch self {
            case .portrait: return 90
            case .landscapeLeft: return 0
            case .landscapeRight: return 180
            }
        }
    }

    private(set) var permission: Permission = .unknown
    private(set) var position: AVCaptureDevice.Position = .back
    private(set) var hasTorch = false
    private(set) var torchOn = false
    private(set) var isRecording = false
    private(set) var orientation: HoldOrientation = .portrait
    private(set) var error: String?
    /// 録画が終わったファイル（呼び出し側が受け取ったら nil に戻す）
    var recordedURL: URL?

    let session = AVCaptureSession()

    private let sessionQueue = DispatchQueue(label: "college.camera.session")
    private let motion = CMMotionManager()
    nonisolated(unsafe) private let movieOutput = AVCaptureMovieFileOutput()
    private var configured = false
    private var stopTask: Task<Void, Never>?

    // MARK: 許可

    func requestPermission() async {
        let video = await Self.access(for: .video)
        // マイクは断られても録画はできる（音なし）
        _ = await Self.access(for: .audio)
        permission = video ? .granted : .denied
    }

    private static func access(for type: AVMediaType) async -> Bool {
        switch AVCaptureDevice.authorizationStatus(for: type) {
        case .authorized: return true
        case .notDetermined: return await AVCaptureDevice.requestAccess(for: type)
        default: return false
        }
    }

    // MARK: 開始・停止

    func start() async {
        if permission == .unknown { await requestPermission() }
        guard permission == .granted else { return }
        if !configured {
            configured = true
            let result = await runOnSessionQueue { [session, movieOutput] in
                Self.configure(session: session, output: movieOutput, position: .back)
            }
            apply(result)
        }
        let session = session
        sessionQueue.async { if !session.isRunning { session.startRunning() } }
        startMotion()
    }

    func stop() {
        stopTask?.cancel()
        if isRecording { movieOutput.stopRecording() }
        motion.stopDeviceMotionUpdates()
        torchOn = false
        let session = session
        sessionQueue.async { if session.isRunning { session.stopRunning() } }
    }

    // MARK: 操作

    func switchCamera() async {
        guard !isRecording else { return }
        let next: AVCaptureDevice.Position = position == .back ? .front : .back
        torchOn = false
        let result = await runOnSessionQueue { [session, movieOutput] in
            Self.configure(session: session, output: movieOutput, position: next)
        }
        apply(result)
    }

    func toggleTorch() {
        guard hasTorch else { return }
        let on = !torchOn
        torchOn = on
        let session = session
        sessionQueue.async {
            let device = session.inputs
                .compactMap { $0 as? AVCaptureDeviceInput }
                .first { $0.device.hasMediaType(.video) }?
                .device
            guard let device, device.hasTorch else { return }
            do {
                try device.lockForConfiguration()
                device.torchMode = on ? .on : .off
                device.unlockForConfiguration()
            } catch {}
        }
    }

    /// 2 秒だけ録画する。終わると `recordedURL` に入る
    func record() {
        guard !isRecording, permission == .granted else { return }
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("capture-\(UUID().uuidString).mov")
        let angle = orientation.captureRotationAngle
        let mirrored = position == .front
        isRecording = true
        error = nil
        let output = movieOutput
        sessionQueue.async { [self] in
            if let connection = output.connection(with: .video) {
                if connection.isVideoRotationAngleSupported(angle) { connection.videoRotationAngle = angle }
                if connection.isVideoMirroringSupported {
                    connection.automaticallyAdjustsVideoMirroring = false
                    connection.isVideoMirrored = mirrored
                }
            }
            // 念のため上限も決めておく（タイマーが遅れても長くならない）
            output.maxRecordedDuration = CMTime(seconds: ClipProcessing.clipSeconds + 0.5, preferredTimescale: 600)
            output.startRecording(to: url, recordingDelegate: self)
        }
        stopTask = Task { [weak self] in
            // 書き出しの先頭が少し欠けることがあるので、2 秒より少しだけ長く撮る
            try? await Task.sleep(for: .seconds(ClipProcessing.clipSeconds + 0.2))
            guard !Task.isCancelled else { return }
            self?.finishRecording()
        }
    }

    private func finishRecording() {
        let output = movieOutput
        sessionQueue.async { if output.isRecording { output.stopRecording() } }
    }

    // MARK: 向き

    private func startMotion() {
        guard motion.isDeviceMotionAvailable, !motion.isDeviceMotionActive else { return }
        motion.deviceMotionUpdateInterval = 0.2
        motion.startDeviceMotionUpdates(to: .main) { [weak self] data, _ in
            guard let self, let gravity = data?.gravity else { return }
            // 録画中は向きを変えない（途中で回ると動画が崩れる）
            guard !self.isRecording else { return }
            let next: HoldOrientation
            // 傾きがはっきりしているときだけ切り替える（斜めでばたつかないように）
            if abs(gravity.x) > 0.65, abs(gravity.x) > abs(gravity.y) {
                next = gravity.x < 0 ? .landscapeLeft : .landscapeRight
            } else if abs(gravity.y) > 0.65 {
                next = .portrait
            } else {
                return
            }
            if next != self.orientation { self.orientation = next }
        }
    }

    // MARK: セッションの組み立て（sessionQueue で動く）

    private struct ConfigureResult: Sendable {
        var position: AVCaptureDevice.Position
        var hasTorch: Bool
        var error: String?
    }

    private func apply(_ result: ConfigureResult) {
        position = result.position
        hasTorch = result.hasTorch
        error = result.error
    }

    private func runOnSessionQueue<T: Sendable>(_ work: @escaping @Sendable () -> T) async -> T {
        await withCheckedContinuation { continuation in
            sessionQueue.async { continuation.resume(returning: work()) }
        }
    }

    nonisolated private static func configure(
        session: AVCaptureSession,
        output: AVCaptureMovieFileOutput,
        position: AVCaptureDevice.Position
    ) -> ConfigureResult {
        session.beginConfiguration()
        defer { session.commitConfiguration() }

        for input in session.inputs { session.removeInput(input) }

        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position),
              let input = try? AVCaptureDeviceInput(device: device),
              session.canAddInput(input) else {
            return ConfigureResult(position: position, hasTorch: false, error: "カメラを使えません")
        }
        session.addInput(input)

        if let mic = AVCaptureDevice.default(for: .audio),
           AVCaptureDevice.authorizationStatus(for: .audio) == .authorized,
           let audio = try? AVCaptureDeviceInput(device: mic),
           session.canAddInput(audio) {
            session.addInput(audio)
        }

        // 1080p で撮り、日常は投稿時に 720p に落とす
        if session.canSetSessionPreset(.hd1920x1080) {
            session.sessionPreset = .hd1920x1080
        } else {
            session.sessionPreset = .high
        }

        if !session.outputs.contains(output), session.canAddOutput(output) {
            session.addOutput(output)
        }
        if let connection = output.connection(with: .video), connection.isVideoStabilizationSupported {
            connection.preferredVideoStabilizationMode = .auto
        }

        return ConfigureResult(position: position, hasTorch: device.hasTorch && device.isTorchAvailable, error: nil)
    }
}

extension CameraController: AVCaptureFileOutputRecordingDelegate {
    nonisolated func fileOutput(
        _ output: AVCaptureFileOutput,
        didFinishRecordingTo outputFileURL: URL,
        from connections: [AVCaptureConnection],
        error: Error?
    ) {
        // maxRecordedDuration で止まったときも error が入るが、ファイルは使える
        let usable = error == nil || ((error as NSError?)?.userInfo[AVErrorRecordingSuccessfullyFinishedKey] as? Bool ?? false)
        Task { @MainActor in
            self.isRecording = false
            self.stopTask?.cancel()
            if usable {
                self.recordedURL = outputFileURL
            } else {
                self.error = "録画できませんでした"
                try? FileManager.default.removeItem(at: outputFileURL)
            }
        }
    }
}
