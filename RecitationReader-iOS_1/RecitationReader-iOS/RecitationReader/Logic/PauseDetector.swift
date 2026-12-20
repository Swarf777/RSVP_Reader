import Foundation

/// Energy-based voice activity detector. It listens to mono PCM samples (Float, -1...1), measures loudness
/// every 10 ms, and reports each burst of speech followed by a long enough silence as one utterance
/// (for recitation: a sentence, or part of one). Short gaps between words stay inside the burst.
/// The noise floor is measured at the start and tracked slowly, so no manual calibration is needed.
final class PauseDetector {
    /// Called when speech has ended and the pause after it has been detected:
    /// (startMs, endMs, voicedMs), where voicedMs is the time within the utterance that was actually loud
    /// enough to be speech (the gaps between words are not counted).
    typealias Listener = (_ startMs: Int64, _ endMs: Int64, _ voicedMs: Int64) -> Void

    private enum State { case calibrating, silence, speech }

    private static let frameMs = 10.0
    private static let calibrationFrames = 50 // 0.5 s of room noise
    private static let onsetFrames = 3 // 30 ms above threshold starts a word
    private static let minWordMs = 70.0 // shorter bursts (clicks, bumps) are ignored
    private static let absMinDb = -52.0 // never trigger below this level (dBFS)
    private static let hysteresisDb = 3.0 // speech continues until 3 dB below the start level
    private static let noiseAdapt = 0.004

    private let lock = NSLock()
    private var marginDb = 10.5
    private var minPauseMs = 160
    private var levelDbValue = -90.0
    private var thresholdDbValue = PauseDetector.absMinDb
    private var stateCode = 0

    private var frameSamples = 160
    private var state = State.calibrating
    private var calib = [Double](repeating: 0, count: PauseDetector.calibrationFrames)
    private var calibCount = 0
    private var noiseDb = -60.0
    private var aboveRun = 0
    private var belowRun = 0
    private var voicedFrames = 0
    private var boundaryFrame: Int64 = -1
    private var frameIndex: Int64 = 0
    private var speechStartFrame: Int64 = 0
    private var lastSpeechFrame: Int64 = 0
    private var sumSq = 0.0
    private var inFrame = 0

    /// Called on the thread that feeds the audio; hop to the main queue inside it.
    var listener: Listener?

    init() {
        reset(sampleRate: 16000)
    }

    /// Starts over (including a fresh noise calibration) for audio at the given sample rate.
    func reset(sampleRate: Double) {
        lock.lock()
        defer { lock.unlock() }
        frameSamples = max(1, Int(sampleRate / 100))
        state = .calibrating
        calibCount = 0
        noiseDb = -60
        aboveRun = 0
        belowRun = 0
        voicedFrames = 0
        boundaryFrame = -1
        frameIndex = 0
        sumSq = 0
        inFrame = 0
        levelDbValue = -90
        thresholdDbValue = PauseDetector.absMinDb
        stateCode = 0
    }

    /// Sensitivity 1 (needs loud speech) to 10 (very sensitive); sets how far above the noise floor speech must be.
    func setSensitivity(_ level: Int) {
        let s = max(1, min(10, level))
        lock.lock()
        marginDb = 18 - 1.5 * Double(s)
        lock.unlock()
    }

    /// How long the silence after an utterance must last before it counts as finished.
    func setMinPauseMs(_ ms: Int) {
        lock.lock()
        minPauseMs = max(30, ms)
        lock.unlock()
    }

    /// Forget speech that is in progress: an utterance that started before this call is dropped when it
    /// ends. Used when the reader jumps to another sentence, so the old words do not count for the new one.
    func discardCurrent() {
        lock.lock()
        boundaryFrame = frameIndex
        lock.unlock()
    }

    var levelDb: Double {
        lock.lock()
        defer { lock.unlock() }
        return levelDbValue
    }

    var thresholdDb: Double {
        lock.lock()
        defer { lock.unlock() }
        return thresholdDbValue
    }

    var isSpeaking: Bool {
        lock.lock()
        defer { lock.unlock() }
        return stateCode == 2
    }

    var stateLabel: String {
        lock.lock()
        defer { lock.unlock() }
        switch stateCode {
        case 0: return "Calibrating..."
        case 1: return "Listening"
        default: return "Speech"
        }
    }

    /// Feeds mono samples in the range -1...1.
    func feed(_ samples: UnsafeBufferPointer<Float>) {
        var events: [(Int64, Int64, Int64)] = []
        lock.lock()
        for s in samples {
            sumSq += Double(s) * Double(s)
            inFrame += 1
            if inFrame == frameSamples {
                let rms = (sumSq / Double(frameSamples)).squareRoot()
                if let e = frame(20 * log10(rms + 1e-9)) {
                    events.append(e)
                }
                sumSq = 0
                inFrame = 0
            }
        }
        let l = listener
        lock.unlock()
        for e in events {
            l?(e.0, e.1, e.2)
        }
    }

    func feed(_ samples: [Float]) {
        samples.withUnsafeBufferPointer { feed($0) }
    }

    private func threshold() -> Double {
        max(PauseDetector.absMinDb, noiseDb + marginDb)
    }

    /// Processes one 10 ms frame (lock held). Returns an utterance when one has just ended.
    private func frame(_ db: Double) -> (Int64, Int64, Int64)? {
        levelDbValue = db
        let t = frameIndex
        frameIndex += 1
        switch state {
        case .calibrating:
            calib[calibCount] = db
            calibCount += 1
            if calibCount == calib.count {
                let sorted = calib.sorted()
                noiseDb = max(-80, sorted[Int(Double(sorted.count) * 0.3)])
                state = .silence
                stateCode = 1
            }
            thresholdDbValue = threshold()
        case .silence:
            thresholdDbValue = threshold()
            if db > thresholdDbValue {
                aboveRun += 1
                if aboveRun >= PauseDetector.onsetFrames {
                    state = .speech
                    stateCode = 2
                    speechStartFrame = t - Int64(aboveRun) + 1
                    lastSpeechFrame = t
                    voicedFrames = aboveRun
                    belowRun = 0
                }
            } else {
                aboveRun = 0
                noiseDb += (db - noiseDb) * PauseDetector.noiseAdapt // follow slow changes in room noise
            }
        case .speech:
            thresholdDbValue = threshold()
            if db > thresholdDbValue - PauseDetector.hysteresisDb {
                lastSpeechFrame = t
                voicedFrames += 1
                belowRun = 0
            } else {
                belowRun += 1
                if Double(belowRun) * PauseDetector.frameMs >= Double(minPauseMs) {
                    let durMs = Double(lastSpeechFrame - speechStartFrame + 1) * PauseDetector.frameMs
                    state = .silence
                    stateCode = 1
                    aboveRun = 0
                    belowRun = 0
                    if durMs >= PauseDetector.minWordMs && speechStartFrame >= boundaryFrame {
                        return (
                            Int64(Double(speechStartFrame) * PauseDetector.frameMs),
                            Int64(Double(lastSpeechFrame + 1) * PauseDetector.frameMs),
                            Int64(Double(voicedFrames) * PauseDetector.frameMs)
                        )
                    }
                }
            }
        }
        return nil
    }
}
