import Foundation
import PDFKit

/// Maps between a page's raw PDF coordinates (origin bottom-left, unrotated) and display points
/// (origin top-left, as the page appears after rotation).
struct PageGeometry {
    let originX: Double
    let originY: Double
    let rawW: Double
    let rawH: Double
    let rotation: Int

    var displayW: Double { rotation == 90 || rotation == 270 ? rawH : rawW }
    var displayH: Double { rotation == 90 || rotation == 270 ? rawW : rawH }

    /// Raw point (page coordinates) to display point.
    func toDisplay(x rx: Double, y ry: Double) -> (Double, Double) {
        let x = rx - originX
        let y = ry - originY
        switch rotation {
        case 90: return (y, x)
        case 180: return (rawW - x, y)
        case 270: return (rawH - y, rawW - x)
        default: return (x, rawH - y)
        }
    }

    func toDisplay(_ r: CGRect) -> (x0: Double, y0: Double, x1: Double, y1: Double) {
        let a = toDisplay(x: Double(r.minX), y: Double(r.minY))
        let b = toDisplay(x: Double(r.maxX), y: Double(r.maxY))
        return (min(a.0, b.0), min(a.1, b.1), max(a.0, b.0), max(a.1, b.1))
    }

    /// Display point back to raw page coordinates.
    func toRaw(x u: Double, y v: Double) -> (Double, Double) {
        let x: Double
        let y: Double
        switch rotation {
        case 90: (x, y) = (v, u)
        case 180: (x, y) = (rawW - u, v)
        case 270: (x, y) = (rawW - v, rawH - u)
        default: (x, y) = (u, rawH - v)
        }
        return (x + originX, y + originY)
    }
}

/// Everything the reader needs about an opened PDF.
struct PdfSource {
    let pdf: PDFDocument
    let doc: PdfDoc
    let geometry: [PageGeometry]
    /// The raw (page-space) rectangle of every word of the raw extraction, indexed by `PdfWord.id`.
    let rawRects: [CGRect]
}

/// Paints PDF pages on sepia paper instead of white by filling the page with the paper colour and drawing the
/// page content over it with the multiply blend mode.
final class SepiaPage: PDFPage {
    static var enabled = true

    override func draw(with box: PDFDisplayBox, to context: CGContext) {
        if SepiaPage.enabled {
            context.saveGState()
            context.setFillColor(Theme.paper.cgColor)
            context.fill(bounds(for: box))
            context.setBlendMode(.multiply)
            super.draw(with: box, to: context)
            context.restoreGState()
        } else {
            super.draw(with: box, to: context)
        }
    }
}

private final class PageClassProvider: NSObject, PDFDocumentDelegate {
    func classForPage() -> AnyClass { SepiaPage.self }
}

enum PdfLoader {
    private static let provider = PageClassProvider()
    private static let wordPattern = try! NSRegularExpression(pattern: "\\S+")

    struct PdfError: LocalizedError {
        let errorDescription: String?
    }

    /// Reads every word of the PDF with its position. Call from a background queue.
    static func read(url: URL, progress: ((Int, Int) -> Void)? = nil) throws -> PdfSource {
        guard let pdf = PDFDocument(url: url) else {
            throw PdfError(errorDescription: "This PDF could not be read (it may be damaged).")
        }
        pdf.delegate = provider // pages are created lazily, so they use SepiaPage
        if pdf.isLocked {
            throw PdfError(errorDescription: "This PDF is password protected.")
        }
        let n = pdf.pageCount
        var geometry: [PageGeometry] = []
        var raw: [PdfWord] = []
        var rects: [CGRect] = []
        for p in 0..<n {
            guard let page = pdf.page(at: p) else {
                geometry.append(PageGeometry(originX: 0, originY: 0, rawW: 612, rawH: 792, rotation: 0))
                continue
            }
            let box = page.bounds(for: .cropBox)
            let rot = ((page.rotation % 360) + 360) % 360
            let g = PageGeometry(originX: Double(box.minX), originY: Double(box.minY),
                                 rawW: Double(box.width), rawH: Double(box.height), rotation: rot)
            geometry.append(g)
            progress?(p + 1, n)
            guard let str = page.string, !str.isEmpty else { continue }
            let ns = str as NSString
            var previous = CGRect.zero
            for m in wordPattern.matches(in: str, options: [], range: NSRange(location: 0, length: ns.length)) {
                var rect = previous
                if let sel = page.selection(for: m.range) {
                    let b = sel.bounds(for: page)
                    if !b.isEmpty && !b.isNull { rect = b }
                }
                previous = rect
                let d = g.toDisplay(rect)
                raw.append(PdfWord(text: ns.substring(with: m.range), page: p, x0: d.x0, y0: d.y0, x1: d.x1, y1: d.y1, id: rects.count))
                rects.append(rect)
            }
        }
        if raw.isEmpty {
            throw PdfError(errorDescription: "This PDF has no text layer (it may be a scan), so there is nothing to read aloud.")
        }
        let doc = PdfDoc.build(raw: raw, pageW: geometry.map { $0.displayW }, pageH: geometry.map { $0.displayH })
        return PdfSource(pdf: pdf, doc: doc, geometry: geometry, rawRects: rects)
    }
}
