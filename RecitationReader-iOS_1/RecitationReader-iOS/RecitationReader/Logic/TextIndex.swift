import Foundation

/// The cleaned document text plus the exact character range of every word in it (in UTF-16 units, like NSRange),
/// so the reader can map a word number to a place in the text view (and back again).
struct TextIndex {
    let text: String
    let words: [String]
    let start: [Int] // start[i] = UTF-16 offset of word i in text
    let end: [Int]   // end[i]   = UTF-16 offset just after word i
    /// Paragraphs (non-empty lines of the text) as UTF-16 ranges, for the scrolling text view.
    let paragraphStart: [Int]
    let paragraphEnd: [Int]

    private static let wordPattern = try! NSRegularExpression(pattern: "[^\\s\u{00A0}\u{2007}\u{202F}\u{FEFF}]+")

    static func build(_ raw: String) -> TextIndex {
        let t = clean(raw)
        let ns = t as NSString
        var words: [String] = []
        var st: [Int] = []
        var en: [Int] = []
        for m in wordPattern.matches(in: t, options: [], range: NSRange(location: 0, length: ns.length)) {
            words.append(ns.substring(with: m.range))
            st.append(m.range.location)
            en.append(m.range.location + m.range.length)
        }
        var ps: [Int] = []
        var pe: [Int] = []
        var p = 0
        while p <= ns.length {
            var q = ns.range(of: "\n", options: [], range: NSRange(location: p, length: ns.length - p)).location
            if q == NSNotFound { q = ns.length }
            if q > p {
                ps.append(p)
                pe.append(q)
            }
            p = q + 1
        }
        return TextIndex(text: t, words: words, start: st, end: en, paragraphStart: ps, paragraphEnd: pe)
    }

    /// Index of the paragraph containing a UTF-16 offset.
    func paragraphOf(_ offset: Int) -> Int {
        var lo = 0
        var hi = paragraphStart.count - 1
        var ans = 0
        while lo <= hi {
            let mid = (lo + hi) / 2
            if paragraphStart[mid] <= offset {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    /// Index of the word at (or, between words, just before) a UTF-16 offset.
    func wordAt(_ offset: Int) -> Int {
        var lo = 0
        var hi = start.count - 1
        var ans = 0
        while lo <= hi {
            let mid = (lo + hi) / 2
            if start[mid] <= offset {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    /// Tidies whitespace so the text view looks like prose rather than raw extractor output.
    private static func clean(_ raw: String) -> String {
        var t = raw.replacingOccurrences(of: "\u{00AD}", with: "")
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")
        t = t.replacingOccurrences(of: "[ \\t\u{00A0}\u{2007}\u{202F}\u{FEFF}]+", with: " ", options: .regularExpression)
        t = t.replacingOccurrences(of: " ?\\n ?", with: "\n", options: .regularExpression)
        t = t.replacingOccurrences(of: "\\n{3,}", with: "\n\n", options: .regularExpression)
        return t.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
