import XCTest
@testable import RecitationReader

final class DocumentReadingTests: XCTestCase {
    func testWordsKeepTheirCharacterRanges() {
        let idx = TextIndex.build("  Hello   brave\n\n\n\nnew world.  ")
        XCTAssertEqual(idx.words, ["Hello", "brave", "new", "world."])
        let ns = idx.text as NSString
        for i in 0..<idx.words.count {
            XCTAssertEqual(ns.substring(with: NSRange(location: idx.start[i], length: idx.end[i] - idx.start[i])), idx.words[i])
        }
        XCTAssertEqual(idx.wordAt(idx.start[2] + 1), 2)
        XCTAssertEqual(idx.paragraphStart.count, 2)
        XCTAssertEqual(idx.paragraphOf(idx.start[3]), 1)
    }

    func testHtmlIsStrippedWithBlocksAsLineBreaks() {
        let t = MarkupText.stripHtml("<html><head><title>x</title></head><body><p>One &amp; two.</p><p>Three&nbsp;four</p></body></html>")
        let lines = t.components(separatedBy: "\n").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        XCTAssertEqual(lines, ["One & two.", "Three four"])
    }

    func testEpubPathResolution() {
        XCTAssertEqual(EpubReader.resolve(base: "OEBPS/", href: "text/ch%201.xhtml#a"), "OEBPS/text/ch 1.xhtml")
        XCTAssertEqual(EpubReader.resolve(base: "OEBPS/text/", href: "../images/x.png"), "OEBPS/images/x.png")
    }

    /// Builds a tiny ZIP with one stored (uncompressed) entry by hand, and reads it back.
    func testZipReaderReadsAStoredEntry() throws {
        let name = Array("word/document.xml".utf8)
        let body = Array("<w:p>Hello</w:p>".utf8)
        func le16(_ v: Int) -> [UInt8] { [UInt8(v & 0xFF), UInt8((v >> 8) & 0xFF)] }
        func le32(_ v: Int) -> [UInt8] { le16(v & 0xFFFF) + le16((v >> 16) & 0xFFFF) }
        var zip: [UInt8] = []
        zip += le32(0x0403_4b50) + le16(20) + le16(0) + le16(0) + le16(0) + le16(0) + le32(0)
        zip += le32(body.count) + le32(body.count) + le16(name.count) + le16(0) + name + body
        let cdStart = zip.count
        zip += le32(0x0201_4b50) + le16(20) + le16(20) + le16(0) + le16(0) + le16(0) + le16(0) + le32(0)
        zip += le32(body.count) + le32(body.count) + le16(name.count) + le16(0) + le16(0) + le16(0) + le16(0)
        zip += le32(0) + le32(0) + name
        let cdSize = zip.count - cdStart
        zip += le32(0x0605_4b50) + le16(0) + le16(0) + le16(1) + le16(1) + le32(cdSize) + le32(cdStart) + le16(0)

        let url = FileManager.default.temporaryDirectory.appendingPathComponent("test-\(UUID().uuidString).docx")
        try Data(zip).write(to: url)
        defer { try? FileManager.default.removeItem(at: url) }
        let archive = try ZipArchive(url: url)
        XCTAssertEqual(archive.names, ["word/document.xml"])
        XCTAssertEqual(try archive.readString("word/document.xml"), "<w:p>Hello</w:p>")
        XCTAssertEqual(try TextExtractor.extract(url, ext: "docx").trimmingCharacters(in: .whitespacesAndNewlines), "Hello")
    }
}
