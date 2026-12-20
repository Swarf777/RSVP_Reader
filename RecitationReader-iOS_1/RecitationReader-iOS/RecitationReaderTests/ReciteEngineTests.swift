import XCTest
@testable import RecitationReader

final class ReciteEngineTests: XCTestCase {
    private func engine() -> ReciteEngine {
        // sentence 0 has 10 words, sentence 1 has 2, sentence 2 has 2
        let words = "a b c d e f g h i j. k l. m n.".split(separator: " ").map(String.init)
        return ReciteEngine(sentences: Sentences.build(words))
    }

    func testEnoughSpeechAdvances() {
        let e = engine()
        XCTAssertEqual(e.onSpeech(voiced: 2000), .advanced)
        XCTAssertEqual(e.current, 1)
    }

    func testABreathMidSentenceWaits() {
        let e = engine()
        XCTAssertEqual(e.onSpeech(voiced: 600), .waiting)
        XCTAssertEqual(e.current, 0)
        XCTAssertEqual(e.onSpeech(voiced: 1300), .advanced) // the rest of the sentence arrives
        XCTAssertEqual(e.current, 1)
    }

    func testGraceAdvancesAfterAShortReadAndNeverWhileSpeaking() {
        let e = engine()
        XCTAssertEqual(e.onSpeech(voiced: 500), .waiting)
        XCTAssertNil(e.onGrace(speaking: true))
        XCTAssertEqual(e.onGrace(speaking: false), .advanced)
        XCTAssertNil(e.onGrace(speaking: false)) // nothing heard for the new sentence
    }

    func testSeekForgetsEarlierSpeech() {
        let e = engine()
        _ = e.onSpeech(voiced: 600)
        e.seek(0)
        XCTAssertNil(e.onGrace(speaking: false))
    }

    func testFinishesAtTheEndAndRestarts() {
        let e = engine()
        e.seek(2)
        XCTAssertEqual(e.onSpeech(voiced: 2000), .finished)
        XCTAssertTrue(e.finished)
        e.restartIfFinished()
        XCTAssertEqual(e.current, 0)
        XCTAssertFalse(e.finished)
    }

    func testLearnsTheReadersPace() {
        let e = engine()
        let before = e.voicedPerWord
        _ = e.onSpeech(voiced: 1800) // 180 ms per word is faster than the initial 250
        XCTAssertLessThan(e.voicedPerWord, before)
    }
}
