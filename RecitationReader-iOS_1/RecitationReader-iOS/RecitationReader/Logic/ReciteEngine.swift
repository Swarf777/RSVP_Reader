import Foundation

/// Decides when the reader has finished a sentence. It is told about each burst of speech the
/// `PauseDetector` reports and answers whether to advance, keep waiting (the caller then starts a
/// grace timer), or ignore it. Pure logic, no clocks and no threads: the caller owns the timer.
///
/// A pause only finishes a sentence once enough speech has been heard for it (70% of what is expected
/// for that many words, learned from the reader's own pace). If less was heard but the reader then stays
/// quiet for `graceMs` longer, the sentence advances anyway so the reader is never stuck.
final class ReciteEngine {
    enum Outcome { case waiting, advanced, finished }

    static let requiredFraction = 0.7
    static let initialVoicedMsPerWord = 250.0
    static let graceMs = 1200
    static let minVoicedMs: Int64 = 300

    private var sentences: Sentences
    private(set) var current = 0
    private(set) var voicedMs: Int64 = 0
    private(set) var voicedPerWord = ReciteEngine.initialVoicedMsPerWord
    private(set) var finished = false

    /// Called with the word count of each sentence that was recited (for the pace statistics).
    var onSentenceDone: ((Int) -> Void)?

    init(sentences: Sentences) {
        self.sentences = sentences
    }

    func setSentences(_ s: Sentences, start: Int) {
        sentences = s
        current = min(max(0, start), max(0, s.count - 1))
        voicedMs = 0
        finished = false
    }

    /// Jump to a sentence and start it afresh (speech heard so far no longer counts).
    func seek(_ target: Int) {
        if sentences.count == 0 { return }
        current = min(max(0, target), sentences.count - 1)
        finished = false
        voicedMs = 0
    }

    /// Called when the user starts listening again.
    func restartIfFinished() {
        if finished {
            current = 0
            finished = false
        }
        voicedMs = 0
    }

    /// The detector heard speech followed by a sentence-ending pause.
    func onSpeech(voiced: Int64) -> Outcome {
        if sentences.count == 0 { return .waiting }
        voicedMs += voiced
        let required = Int64(ReciteEngine.requiredFraction * voicedPerWord * Double(sentences.wordCount(current)))
        return voicedMs >= required ? advance() : .waiting
    }

    /// The grace timer fired: a longer pause after too little speech. Returns nil if nothing happens.
    func onGrace(speaking: Bool) -> Outcome? {
        if sentences.count == 0 || speaking || voicedMs < ReciteEngine.minVoicedMs { return nil }
        return advance()
    }

    private func advance() -> Outcome {
        let wc = sentences.wordCount(current)
        onSentenceDone?(wc)
        let per = Double(voicedMs) / Double(wc)
        if per >= 60 && per <= 600 {
            // adapt to this reader
            voicedPerWord = min(450, max(100, 0.8 * voicedPerWord + 0.2 * per))
        }
        voicedMs = 0
        if current >= sentences.count - 1 {
            finished = true
            return .finished
        }
        current += 1
        return .advanced
    }
}
