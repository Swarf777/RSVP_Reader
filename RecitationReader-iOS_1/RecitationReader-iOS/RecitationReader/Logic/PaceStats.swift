import Foundation

/// Recitation pace: current WPM (last 30 s), mean WPM, listening time, and sentence and word counts.
final class PaceStats {
    private static let windowNanos: UInt64 = 30_000_000_000

    private let clock: () -> UInt64
    private var running = false
    private var startNanos: UInt64 = 0
    private var activeNanos: UInt64 = 0
    private(set) var words = 0
    private(set) var sentences = 0
    private var recent: [(time: UInt64, words: Int)] = []

    init(clock: @escaping () -> UInt64 = { DispatchTime.now().uptimeNanoseconds }) {
        self.clock = clock
    }

    func start() {
        if !running {
            running = true
            startNanos = clock()
        }
    }

    func stop() {
        if running {
            activeNanos += clock() - startNanos
            running = false
        }
    }

    /// A sentence of the given length has been recited.
    func sentence(wordCount: Int) {
        sentences += 1
        words += wordCount
        recent.append((clock(), wordCount))
    }

    func reset() {
        words = 0
        sentences = 0
        activeNanos = 0
        recent.removeAll()
        startNanos = clock()
    }

    /// Time spent listening, in milliseconds (pauses between sentences included).
    var activeMs: Int64 {
        let n = activeNanos + (running ? clock() - startNanos : 0)
        return Int64(n / 1_000_000)
    }

    /// Words per minute averaged over the whole listening time.
    var meanWpm: Double {
        let minutes = Double(activeMs) / 60000.0
        return minutes < 2.0 / 60 ? 0 : Double(words) / minutes
    }

    /// Words per minute over the last 30 seconds of listening (or less at the start).
    var currentWpm: Double {
        let now = clock()
        while let f = recent.first, now - f.time > PaceStats.windowNanos {
            recent.removeFirst()
        }
        let windowSec = min(Double(PaceStats.windowNanos) / 1e9, Double(activeMs) / 1000.0)
        if !running || windowSec < 3 || recent.isEmpty { return 0 }
        let w = recent.reduce(0) { $0 + $1.words }
        return Double(w) * 60.0 / windowSec
    }
}
