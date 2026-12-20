import CoreText
import SwiftUI
import UIKit

/// Finds the sentence font. Merriweather is used when its .ttf/.otf file has been added to the app
/// (see Resources/Fonts/README.txt); otherwise Georgia, a serif that ships with iOS.
enum SentenceFont {
    private static var merriweatherFound = false
    private static var resolvedName: String?
    private static var searched = false

    /// Registers any font files bundled with the app. Call once at launch.
    static func register() {
        for ext in ["ttf", "otf"] {
            for url in Bundle.main.urls(forResourcesWithExtension: ext, subdirectory: nil) ?? [] {
                CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
            }
        }
    }

    private static func resolve() {
        if searched { return }
        searched = true
        var candidates = ["Merriweather-Regular", "Merriweather Regular", "Merriweather"]
        candidates.append(contentsOf: UIFont.fontNames(forFamilyName: "Merriweather"))
        for n in candidates where UIFont(name: n, size: 12) != nil {
            resolvedName = n
            merriweatherFound = true
            return
        }
        if UIFont(name: "Georgia", size: 12) != nil {
            resolvedName = "Georgia"
        }
    }

    static var isMerriweather: Bool {
        resolve()
        return merriweatherFound
    }

    /// The sentence font for SwiftUI views.
    static func swiftUI(size: CGFloat) -> Font {
        Font(font(size: size) as CTFont)
    }

    static func font(size: CGFloat) -> UIFont {
        resolve()
        if let n = resolvedName, let f = UIFont(name: n, size: size) { return f }
        let base = UIFont.systemFont(ofSize: size)
        if let d = base.fontDescriptor.withDesign(.serif) { return UIFont(descriptor: d, size: size) }
        return base
    }

    static var displayName: String {
        resolve()
        return isMerriweather ? "Merriweather" : (resolvedName ?? "system serif")
    }
}

/// Chooses the largest font size at which a sentence fits, and breaks it into balanced lines.
struct SentenceLayoutResult {
    let lines: [String]
    let size: CGFloat
}

enum SentenceLayout {
    private static var cacheKey = ""
    private static var cacheValue = SentenceLayoutResult(lines: [], size: 20)

    static func layout(_ text: String, width: CGFloat, height: CGFloat) -> SentenceLayoutResult {
        let key = "\(text)|\(Int(width))|\(Int(height))"
        if key == cacheKey { return cacheValue }
        let r = compute(text, width: width, height: height)
        cacheKey = key
        cacheValue = r
        return r
    }

    private static func compute(_ text: String, width: CGFloat, height: CGFloat) -> SentenceLayoutResult {
        let side = max(16, width * 0.07)
        let vert = max(12, height * 0.08)
        let maxW = Double(width - 2 * side)
        let maxH = height - 2 * vert
        let words = text.split(separator: " ").map(String.init)
        if words.isEmpty || maxW <= 0 { return SentenceLayoutResult(lines: [text], size: 20) }
        let maxSize = min(46, max(22, width / 11))
        let minSize: CGFloat = 15
        var size = maxSize
        var best = SentenceLayoutResult(lines: [text], size: minSize)
        while true {
            let font = SentenceFont.font(size: size)
            let attrs: [NSAttributedString.Key: Any] = [.font: font]
            let widths = words.map { Double(($0 as NSString).size(withAttributes: attrs).width) }
            let widest = widths.max() ?? 0
            let atMin = size <= minSize + 0.01
            if widest <= maxW || atMin {
                let space = Double((" " as NSString).size(withAttributes: attrs).width)
                let lines = LineBreaker.balance(words: words, width: widths, space: space, maxWidth: maxW)
                best = SentenceLayoutResult(lines: lines, size: size)
                if CGFloat(lines.count) * size * 1.45 <= maxH || atMin { return best }
            }
            if atMin { return best }
            size = max(minSize, size - 1)
        }
    }
}
