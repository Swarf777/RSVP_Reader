import XCTest
@testable import RecitationReader

final class PauseDetectorTests: XCTestCase {
    private let rate = 16000.0
    private var phase = 0.0

    private func tone(_ ms: Int, _ amp: Float) -> [Float] {
        (0..<Int(rate) * ms / 1000).map { _ in
            phase += 2 * Double.pi * 220 / rate
            return amp * Float(sin(phase))
        }
    }

    private func hiss(_ ms: Int, _ amp: Float) -> [Float] {
        var seed: UInt64 = 12345
        return (0..<Int(rate) * ms / 1000).map { _ in
            seed = seed &* 6364136223846793005 &+ 1442695040888963407
            let u = Float((seed >> 33) & 0xFFFF) / 65535 - 0.5
            return u * 2 * amp
        }
    }

    private func detector(_ heard: Box) -> PauseDetector {
        let d = PauseDetector()
        d.reset(sampleRate: rate)
        d.setSensitivity(5)
        d.setMinPauseMs(600)
        d.listener = { s, e, v in heard.items.append((s, e, v)) }
        return d
    }

    final class Box {
        var items: [(Int64, Int64, Int64)] = []
    }

    func testOneBurstAndOnePauseIsOneUtterance() {
        let heard = Box()
        let d = detector(heard)
        d.feed(hiss(1000, 0.0003))
        d.feed(tone(1500, 0.18))
        d.feed(hiss(1000, 0.0003))
        XCTAssertEqual(heard.items.count, 1)
        if let h = heard.items.first {
            XCTAssertTrue((1300...1600).contains(h.2), "voiced \(h.2)")
        }
    }

    func testShortGapsInsideSpeechDoNotSplitIt() {
        let heard = Box()
        let d = detector(heard)
        d.feed(hiss(800, 0.0003))
        for _ in 0..<3 {
            d.feed(tone(500, 0.18))
            d.feed(hiss(200, 0.0003))
        }
        d.feed(hiss(1000, 0.0003))
        XCTAssertEqual(heard.items.count, 1)
    }

    func testClicksAreIgnored() {
        let heard = Box()
        let d = detector(heard)
        d.feed(hiss(800, 0.0003))
        d.feed(tone(40, 0.27))
        d.feed(hiss(1000, 0.0003))
        XCTAssertEqual(heard.items.count, 0)
    }

    func testDiscardCurrentDropsSpeechInProgress() {
        let heard = Box()
        let d = detector(heard)
        d.feed(hiss(800, 0.0003))
        d.feed(tone(500, 0.18))
        d.discardCurrent()
        d.feed(tone(500, 0.18))
        d.feed(hiss(1000, 0.0003))
        XCTAssertEqual(heard.items.count, 0)
        d.feed(tone(600, 0.18))
        d.feed(hiss(1000, 0.0003))
        XCTAssertEqual(heard.items.count, 1)
    }
}
