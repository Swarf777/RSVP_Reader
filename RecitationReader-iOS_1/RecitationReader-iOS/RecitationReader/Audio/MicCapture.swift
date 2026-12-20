import AVFoundation

/// Captures microphone audio with AVAudioEngine and feeds it to a `PauseDetector`.
/// The caller must have microphone permission before calling `start`.
final class MicCapture {
    struct MicError: LocalizedError {
        let errorDescription: String?
    }

    private let engine = AVAudioEngine()
    private(set) var isOpen = false

    func start(detector: PauseDetector) throws {
        if isOpen { return }
        let session = AVAudioSession.sharedInstance()
        try session.setCategory(.record, mode: .measurement, options: [])
        try session.setActive(true)
        let input = engine.inputNode
        let format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0, format.channelCount > 0 else {
            throw MicError(errorDescription: "No microphone is available.")
        }
        detector.reset(sampleRate: format.sampleRate)
        input.removeTap(onBus: 0)
        input.installTap(onBus: 0, bufferSize: 1024, format: format) { buffer, _ in
            guard let channels = buffer.floatChannelData else { return }
            detector.feed(UnsafeBufferPointer(start: channels[0], count: Int(buffer.frameLength)))
        }
        engine.prepare()
        try engine.start()
        isOpen = true
    }

    func stop() {
        if !isOpen { return }
        engine.inputNode.removeTap(onBus: 0)
        engine.stop()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        isOpen = false
    }

    // MARK: - permission

    enum Permission { case granted, denied, undetermined }

    static var permission: Permission {
        if #available(iOS 17.0, *) {
            switch AVAudioApplication.shared.recordPermission {
            case .granted: return .granted
            case .denied: return .denied
            default: return .undetermined
            }
        } else {
            switch AVAudioSession.sharedInstance().recordPermission {
            case .granted: return .granted
            case .denied: return .denied
            default: return .undetermined
            }
        }
    }

    static func requestPermission(_ done: @escaping (Bool) -> Void) {
        if #available(iOS 17.0, *) {
            AVAudioApplication.requestRecordPermission { granted in
                DispatchQueue.main.async { done(granted) }
            }
        } else {
            AVAudioSession.sharedInstance().requestRecordPermission { granted in
                DispatchQueue.main.async { done(granted) }
            }
        }
    }
}
