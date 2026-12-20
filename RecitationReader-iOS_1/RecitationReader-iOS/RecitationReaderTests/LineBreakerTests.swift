import XCTest
@testable import RecitationReader

final class LineBreakerTests: XCTestCase {
    private func run(_ text: String, _ maxWidth: Double) -> [String] {
        let words = text.split(separator: " ").map(String.init)
        let w = words.map { Double($0.count) * 10 }
        return LineBreaker.balance(words: words, width: w, space: 10, maxWidth: maxWidth)
    }

    func testShortSentenceStaysOnOneLine() {
        XCTAssertEqual(run("A short one.", 500), ["A short one."])
    }

    func testLinesAreBalancedAndNeverTooWide() {
        let text = "The quick brown fox jumped over the lazy dog and kept running through the long field until sunset."
        let lines = run(text, 400)
        XCTAssertEqual(lines.joined(separator: " "), text)
        for l in lines { XCTAssertLessThanOrEqual(Double(l.count) * 10, 410) }
        let longest = lines.map { $0.count }.max()!
        let shortest = lines.map { $0.count }.min()!
        XCTAssertLessThanOrEqual(longest - shortest, 22, "lines should be of similar length: \(lines)")
    }

    func testAvoidsEndingALineWithTheOrLeavingALoneWord() {
        let lines = run("We walked down to the river and sat quietly by the water for hours.", 330)
        for l in lines.dropLast() {
            XCTAssertFalse(l.hasSuffix(" the") || l.hasSuffix(" of"), "ends with a weak word: \(lines)")
        }
        XCTAssertTrue(lines.last!.contains(" "), "lone last word: \(lines)")
    }
}
