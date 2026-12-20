import XCTest
@testable import RecitationReader

final class PdfDocTests: XCTestCase {
    private let pages = 5
    private var pw: [Double] { [Double](repeating: 612, count: pages) }
    private var ph: [Double] { [Double](repeating: 792, count: pages) }
    private var nextId = 0

    private func line(_ page: Int, _ y: Double, _ text: String, x: Double = 72) -> [PdfWord] {
        var cx = x
        var out: [PdfWord] = []
        for t in text.split(separator: " ") {
            out.append(PdfWord(text: String(t), page: page, x0: cx, y0: y, x1: cx + Double(t.count) * 6, y1: y + 10, id: nextId))
            nextId += 1
            cx += Double(t.count) * 6 + 4
        }
        return out
    }

    private func sample() -> [PdfWord] {
        let body = ("The quick brown fox jumped over the lazy dog and kept running through the long field until the sun set. "
            + "Then it rested for a while near the old stone wall.").split(separator: " ").map(String.init)
        var raw: [PdfWord] = []
        var k = 0
        for p in 0..<pages {
            raw += line(p, 25, "Annual Report on Foxes")
            raw += line(p, 760, "Page \(p + 1)")
            raw += line(p, 770, "Confidential")
            let chunk = Array(body.dropFirst(k).prefix(8))
            k += 8
            raw += line(p, 300, (chunk.isEmpty ? ["filler."] : chunk).joined(separator: " "))
        }
        return raw
    }

    func testRunningHeadsAndFeetAreRemoved() {
        let doc = PdfDoc.build(raw: sample(), pageW: pw, pageH: ph)
        XCTAssertFalse(doc.words.contains("Annual"))
        XCTAssertFalse(doc.words.contains("Confidential"))
        XCTAssertFalse(doc.words.contains("Page"))
        XCTAssertTrue(doc.words.contains("quick"))
        let s = Sentences.build(doc.words)
        XCTAssertEqual(s.text(0), "The quick brown fox jumped over the lazy dog and kept running through the long field until the sun set.")
    }

    func testPageStartsStayConsistent() {
        let doc = PdfDoc.build(raw: sample(), pageW: pw, pageH: ph)
        XCTAssertEqual(doc.pageFirstWord[0], 0)
        XCTAssertEqual(doc.pageFirstWord[pages], doc.words.count)
        for p in 0..<pages {
            for i in doc.pageFirstWord[p]..<doc.pageFirstWord[p + 1] {
                XCTAssertEqual(doc.wordPage[i], p)
            }
        }
    }

    func testOneOffTextInTheMarginIsKept() {
        var raw = sample()
        raw += line(2, 20, "Unique Chapter Title")
        raw.sort { $0.page < $1.page }
        let doc = PdfDoc.build(raw: raw, pageW: pw, pageH: ph)
        XCTAssertTrue(doc.words.contains("Unique"))
    }

    func testSegmentsFollowLines() {
        let doc = PdfDoc.build(raw: sample(), pageW: pw, pageH: ph)
        let segs = doc.segments(first: 0, last: 15) // spans pages 0 and 1
        XCTAssertEqual(segs.count, 2)
        XCTAssertEqual(segs[0].page, 0)
        XCTAssertEqual(segs[1].page, 1)
    }

    func testWordAtFindsNearestWord() {
        let doc = PdfDoc.build(raw: sample(), pageW: pw, pageH: ph)
        XCTAssertEqual(doc.wordAt(page: 0, x: doc.x0[2] + 1, y: doc.y0[2] + 2), 2)
    }

    func testPageGeometryRoundTrips() {
        for rot in [0, 90, 180, 270] {
            let g = PageGeometry(originX: 10, originY: 20, rawW: 600, rawH: 800, rotation: rot)
            let d = g.toDisplay(x: 110, y: 220)
            let r = g.toRaw(x: d.0, y: d.1)
            XCTAssertEqual(r.0, 110, accuracy: 0.001, "rotation \(rot)")
            XCTAssertEqual(r.1, 220, accuracy: 0.001, "rotation \(rot)")
        }
    }
}
