import Foundation

/// One word read from a PDF page; coordinates are display points with the origin at the top-left of the page.
struct PdfWord {
    let text: String
    let page: Int
    let x0: Double
    let y0: Double
    let x1: Double
    let y1: Double
    /// Index of this word in the raw extraction, so callers can find their own data for it (e.g. the raw rectangle).
    let id: Int
}

/// A highlighted line box of a sentence on one page (display points), covering the words `from`...`to`.
struct Seg {
    let page: Int
    var x0: Double
    var y0: Double
    var x1: Double
    var y1: Double
    let from: Int
    var to: Int
}

/// A PDF's words in reading order, each with its page and bounding box, after running headers, footers
/// and page numbers have been removed so they never appear in the middle of a sentence.
struct PdfDoc {
    let words: [String]
    let wordPage: [Int]
    let x0: [Double]
    let y0: [Double]
    let x1: [Double]
    let y1: [Double]
    let pageW: [Double]
    let pageH: [Double]
    /// pageFirstWord[p] = index of the first word on page p; one extra entry marks the end.
    let pageFirstWord: [Int]
    /// sourceId[k] = the `PdfWord.id` of kept word k.
    let sourceId: [Int]

    var pageCount: Int { pageW.count }

    /// The word on a page nearest to a point given in display points (top-left origin).
    func wordAt(page: Int, x: Double, y: Double) -> Int {
        let lo = pageFirstWord[page]
        let hi = pageFirstWord[page + 1]
        if lo >= hi {
            return min(lo, words.count - 1)
        }
        var best = lo
        var bestD = Double.greatestFiniteMagnitude
        for i in lo..<hi {
            let dx = x < x0[i] ? x0[i] - x : (x > x1[i] ? x - x1[i] : 0)
            let dy = y < y0[i] ? y0[i] - y : (y > y1[i] ? y - y1[i] : 0)
            let d = dx * dx + 4 * dy * dy // weight vertical distance so the right line wins
            if d == 0 { return i }
            if d < bestD {
                bestD = d
                best = i
            }
        }
        return best
    }

    /// The line boxes covering words first...last (one sentence).
    func segments(first: Int, last: Int) -> [Seg] {
        var out: [Seg] = []
        if first < 0 || last < first || last >= words.count { return out }
        for i in first...last {
            let h = y1[i] - y0[i]
            if var c = out.last, wordPage[i] == c.page {
                let overlap = min(c.y1, y1[i]) - max(c.y0, y0[i])
                let minH = min(c.y1 - c.y0, h)
                let gap = x0[i] - c.x1
                if minH > 0 && overlap / minH >= 0.45 && gap < 4 * max(h, 6) && gap > -4 * max(h, 6) {
                    c.x0 = min(c.x0, x0[i])
                    c.x1 = max(c.x1, x1[i])
                    c.y0 = min(c.y0, y0[i])
                    c.y1 = max(c.y1, y1[i])
                    c.to = i
                    out[out.count - 1] = c
                    continue
                }
            }
            out.append(Seg(page: wordPage[i], x0: x0[i], y0: y0[i], x1: x1[i], y1: y1[i], from: i, to: i))
        }
        return out
    }

    // MARK: - building

    /// Fraction of the page height, at the top and at the bottom, that can hold a running header or footer.
    static let marginBand = 0.09

    private static let pageNumber = try! NSRegularExpression(
        pattern: #"^(page\s*)?([0-9]{1,4}|[ivxlc]{1,7})(\s*(of|/)\s*[0-9]{1,4})?$|^[-\u2013\u2014\s]*[0-9]{1,4}[-\u2013\u2014\s]*$"#,
        options: [.caseInsensitive])

    /// Builds the document from raw words (in reading order, page by page). Words of running headers,
    /// footers and page numbers are dropped unless that would leave no words at all.
    static func build(raw: [PdfWord], pageW: [Double], pageH: [Double], dropHeadsAndFeet: Bool = true) -> PdfDoc {
        let drop = dropHeadsAndFeet ? findRunningHeadsAndFeet(raw, pageH) : [Bool](repeating: false, count: raw.count)
        let kept = drop.filter { !$0 }.count
        let useDrop = kept > 0
        let pages = pageW.count
        var words: [String] = []
        var wp: [Int] = []
        var ax: [Double] = []
        var ay: [Double] = []
        var bx: [Double] = []
        var by: [Double] = []
        var ids: [Int] = []
        var first = [Int](repeating: -1, count: pages + 1)
        for i in 0..<raw.count {
            if useDrop && drop[i] { continue }
            let w = raw[i]
            if first[w.page] < 0 { first[w.page] = words.count }
            words.append(w.text)
            wp.append(w.page)
            ax.append(w.x0)
            ay.append(w.y0)
            bx.append(w.x1)
            by.append(w.y1)
            ids.append(w.id)
        }
        first[pages] = words.count
        var p = pages - 1
        while p >= 0 { // pages with no words start where the next one does
            if first[p] < 0 { first[p] = first[p + 1] }
            p -= 1
        }
        return PdfDoc(words: words, wordPage: wp, x0: ax, y0: ay, x1: bx, y1: by, pageW: pageW, pageH: pageH,
                      pageFirstWord: first, sourceId: ids)
    }

    /// Marks the words of running headers, footers and page numbers so they are never read as part of a
    /// sentence. Only text inside the top or bottom margin band counts, and a line is dropped when it is
    /// only a page number or when the same line (ignoring digits) recurs on several pages.
    private static func findRunningHeadsAndFeet(_ raw: [PdfWord], _ pageH: [Double]) -> [Bool] {
        var drop = [Bool](repeating: false, count: raw.count)
        struct Line {
            let side: Character
            let page: Int
            var idx: [Int]
        }
        var order: [String] = []
        var lines: [String: Line] = [:]
        for i in 0..<raw.count {
            let w = raw[i]
            let h = pageH[w.page]
            let mid = (w.y0 + w.y1) / 2.0
            let top = mid < h * marginBand
            let bottom = mid > h * (1 - marginBand)
            if top || bottom {
                let side: Character = top ? "T" : "B"
                let key = "\(w.page)\(side)\(Int((w.y0 / 4.0).rounded()))"
                if lines[key] == nil {
                    lines[key] = Line(side: side, page: w.page, idx: [])
                    order.append(key)
                }
                lines[key]!.idx.append(i)
            }
        }
        var pagesSeen: [String: Set<Int>] = [:]
        var norm: [String: String] = [:]
        var text: [String: String] = [:]
        for key in order {
            let line = lines[key]!
            let t = line.idx.map { raw[$0].text }.joined(separator: " ")
            let shape = t.lowercased().replacingOccurrences(of: "[0-9]+", with: "#", options: .regularExpression)
            let nk = String(line.side) + shape
            norm[key] = nk
            text[key] = t
            pagesSeen[nk, default: []].insert(line.page)
        }
        let needed = max(3, pageH.count / 4) // alternating even/odd heads still repeat on a quarter of the pages
        for key in order {
            let repeated = (pagesSeen[norm[key]!]?.count ?? 0) >= needed
            let t = text[key]!.trimmingCharacters(in: .whitespacesAndNewlines)
            let number = pageNumber.firstMatch(in: t, options: [], range: NSRange(location: 0, length: (t as NSString).length)) != nil
            if repeated || number {
                for i in lines[key]!.idx { drop[i] = true }
            }
        }
        return drop
    }
}
