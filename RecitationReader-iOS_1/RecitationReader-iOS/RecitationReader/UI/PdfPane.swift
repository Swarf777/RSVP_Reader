import PDFKit
import SwiftUI

/// The original PDF pages, drawn by PDFKit on sepia paper, with the current sentence highlighted in translucent sky
/// blue (one highlight annotation per line). Annotations only live in memory; the PDF file is never modified.
final class PdfController: NSObject, UIGestureRecognizerDelegate {
    let view = PDFView()
    var onWordTapped: ((Int) -> Void)?

    private var source: PdfSource?
    private var annotations: [(PDFPage, PDFAnnotation)] = []
    private var lastFirst = -1
    private var lastLast = -1

    /// Multiply the pages by the paper colour, so white becomes the same sepia as the sentence display.
    var sepia = true {
        didSet {
            SepiaPage.enabled = sepia
            if oldValue != sepia { redraw() }
        }
    }

    /// Whether the sentence highlight is drawn.
    var highlightOn = true {
        didSet { refresh(scroll: false) }
    }

    override init() {
        super.init()
        view.autoScales = true
        view.displayMode = .singlePageContinuous
        view.displayDirection = .vertical
        view.pageShadowsEnabled = false
        view.backgroundColor = Theme.chrome
        let tap = UITapGestureRecognizer(target: self, action: #selector(tapped(_:)))
        tap.delegate = self
        view.addGestureRecognizer(tap)
    }

    func open(_ s: PdfSource) {
        clearAnnotations()
        source = s
        lastFirst = -1
        lastLast = -1
        SepiaPage.enabled = sepia
        view.document = s.pdf
    }

    func close() {
        clearAnnotations()
        view.document = nil
        source = nil
    }

    private func redraw() {
        guard let s = source else { return }
        let dest = view.currentDestination
        view.document = nil
        view.document = s.pdf
        if let d = dest { view.go(to: d) }
    }

    private func clearAnnotations() {
        for (p, a) in annotations { p.removeAnnotation(a) }
        annotations.removeAll()
    }

    func setHighlight(first: Int, last: Int, scroll: Bool) {
        lastFirst = first
        lastLast = last
        refresh(scroll: scroll)
    }

    private func refresh(scroll: Bool) {
        clearAnnotations()
        guard let s = source, highlightOn, lastFirst >= 0 else { return }
        let segs = s.doc.segments(first: lastFirst, last: lastLast)
        var firstTarget: (PDFPage, CGRect)?
        for seg in segs {
            guard let page = s.pdf.page(at: seg.page) else { continue }
            var r = CGRect.null
            for k in seg.from...seg.to {
                r = r.union(s.rawRects[s.doc.sourceId[k]])
            }
            if r.isNull || r.isEmpty { continue }
            r = r.insetBy(dx: -2, dy: -1)
            let a = PDFAnnotation(bounds: r, forType: .highlight, withProperties: nil)
            a.color = Theme.skyFill
            a.quadrilateralPoints = [
                NSValue(cgPoint: CGPoint(x: 0, y: r.height)), NSValue(cgPoint: CGPoint(x: r.width, y: r.height)),
                NSValue(cgPoint: CGPoint(x: 0, y: 0)), NSValue(cgPoint: CGPoint(x: r.width, y: 0)),
            ]
            page.addAnnotation(a)
            annotations.append((page, a))
            if firstTarget == nil { firstTarget = (page, r) }
        }
        if scroll, let t = firstTarget { scrollTo(rect: t.1, on: t.0) }
    }

    /// Brings the sentence into view, about a third of the way down, unless it is already comfortably visible.
    private func scrollTo(rect: CGRect, on page: PDFPage) {
        let b = view.bounds
        if b.height <= 0 { return }
        let inView = view.convert(rect, from: page)
        if inView.minY > b.height * 0.08 && inView.maxY < b.height * 0.8 { return }
        let extra = (b.height / 3) / max(view.scaleFactor, 0.1)
        view.go(to: PDFDestination(page: page, at: CGPoint(x: max(rect.minX - 24, 0), y: rect.maxY + extra)))
    }

    // MARK: - tapping a word jumps to its sentence

    @objc private func tapped(_ g: UITapGestureRecognizer) {
        guard let s = source else { return }
        let pt = g.location(in: view)
        guard let page = view.page(for: pt, nearest: true) else { return }
        let pp = view.convert(pt, to: page)
        let idx = s.pdf.index(for: page)
        if idx < 0 || idx >= s.geometry.count { return }
        let d = s.geometry[idx].toDisplay(x: Double(pp.x), y: Double(pp.y))
        onWordTapped?(s.doc.wordAt(page: idx, x: d.0, y: d.1))
    }

    func gestureRecognizer(_ g: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool {
        true
    }
}

struct PdfRepresentable: UIViewRepresentable {
    let controller: PdfController

    func makeUIView(context: Context) -> PDFView { controller.view }

    func updateUIView(_ uiView: PDFView, context: Context) {}
}
