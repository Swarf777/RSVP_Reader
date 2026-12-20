import XCTest
@testable import RecitationReader

final class SentencesTests: XCTestCase {
    private func split(_ text: String) -> [String] {
        let s = Sentences.build(text.split(separator: " ").map(String.init))
        return (0..<s.count).map { s.text($0) }
    }

    func testEndPunctuationOnly() {
        XCTAssertEqual(
            split("It was late. Was it? Yes! Then we left; nobody minded: not at all."),
            ["It was late.", "Was it?", "Yes!", "Then we left; nobody minded: not at all."])
    }

    func testNumbersAreIgnored() {
        XCTAssertEqual(split("Pi is 3.14 and costs $1,200.50 today."), ["Pi is 3.14 and costs $1,200.50 today."])
        XCTAssertEqual(split("See version 1.2.3 for details."), ["See version 1.2.3 for details."])
        XCTAssertEqual(split("1. Introduction begins here."), ["1. Introduction begins here."])
        XCTAssertEqual(split("Table 3. shows the results."), ["Table 3. shows the results."])
        XCTAssertEqual(split("It rose in 2020. The market grew."), ["It rose in 2020.", "The market grew."])
    }

    func testAbbreviationsAndInitials() {
        XCTAssertEqual(split("Dr. Smith arrived. He sat."), ["Dr. Smith arrived.", "He sat."])
        XCTAssertEqual(split("J. R. R. Tolkien wrote it."), ["J. R. R. Tolkien wrote it."])
        XCTAssertEqual(split("See Fig. 2 for e.g. this."), ["See Fig. 2 for e.g. this."])
    }

    func testEllipsisAndClosers() {
        XCTAssertEqual(split("He said \"stop.\" We did."), ["He said \"stop.\"", "We did."])
        XCTAssertEqual(split("Well... Maybe."), ["Well...", "Maybe."])
    }

    func testVeryLongRunsAreCut() {
        let words = (1...300).map { "w\($0)" }
        let s = Sentences.build(words)
        XCTAssertGreaterThanOrEqual(s.count, 3)
        for k in 0..<s.count {
            XCTAssertLessThanOrEqual(s.wordCount(k), Sentences.maxWords)
        }
    }

    func testSentenceOfMapsWordsBack() {
        let s = Sentences.build("One two. Three four five. Six.".split(separator: " ").map(String.init))
        XCTAssertEqual(s.sentenceOf(0), 0)
        XCTAssertEqual(s.sentenceOf(1), 0)
        XCTAssertEqual(s.sentenceOf(2), 1)
        XCTAssertEqual(s.sentenceOf(4), 1)
        XCTAssertEqual(s.sentenceOf(5), 2)
    }
}
