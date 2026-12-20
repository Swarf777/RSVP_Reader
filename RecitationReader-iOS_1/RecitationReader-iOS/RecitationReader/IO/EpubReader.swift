import Foundation

/// Reads EPUB files: follows the OPF spine, strips each XHTML chapter.
enum EpubReader {
    static func read(_ url: URL) throws -> String {
        let zip = try ZipArchive(url: url)
        var sb = ""
        if let container = try zip.readString("META-INF/container.xml"),
           let opfPath = firstAttribute(in: container, tag: "rootfile", attribute: "full-path"),
           let opf = try zip.readString(opfPath) {
            let base = opfPath.contains("/") ? String(opfPath[...opfPath.lastIndex(of: "/")!]) : ""
            var manifest: [String: String] = [:]
            for tag in tags(in: opf, named: "item") {
                if let id = attribute(tag, "id"), let href = attribute(tag, "href") {
                    manifest[id] = href
                }
            }
            for tag in tags(in: opf, named: "itemref") {
                if let idref = attribute(tag, "idref"), let href = manifest[idref] {
                    try append(zip, resolve(base: base, href: href), &sb)
                }
            }
        }
        if sb.isEmpty { // brute force: every HTML file in the archive
            for name in zip.names {
                let l = name.lowercased()
                if l.hasSuffix(".xhtml") || l.hasSuffix(".html") || l.hasSuffix(".htm") {
                    try append(zip, name, &sb)
                }
            }
        }
        return sb
    }

    private static func append(_ zip: ZipArchive, _ name: String, _ sb: inout String) throws {
        guard let html = try zip.readString(name) else { return }
        sb += MarkupText.stripHtml(html) + "\n\n"
    }

    static func resolve(base: String, href: String) -> String {
        var h = href
        if let hash = h.firstIndex(of: "#") { h = String(h[..<hash]) }
        h = h.removingPercentEncoding ?? h
        var parts: [String] = []
        for s in (base + h).split(separator: "/", omittingEmptySubsequences: true) {
            if s == "." { continue }
            if s == ".." {
                if !parts.isEmpty { parts.removeLast() }
            } else {
                parts.append(String(s))
            }
        }
        return parts.joined(separator: "/")
    }

    // MARK: - tiny tag scanner (attribute order and quoting vary between publishers)

    private static func tags(in xml: String, named name: String) -> [String] {
        guard let re = try? NSRegularExpression(pattern: "<(?:[A-Za-z0-9]+:)?" + name + "\\b[^>]*>", options: [.caseInsensitive]) else { return [] }
        let ns = xml as NSString
        return re.matches(in: xml, options: [], range: NSRange(location: 0, length: ns.length)).map { ns.substring(with: $0.range) }
    }

    private static func attribute(_ tag: String, _ name: String) -> String? {
        guard let re = try? NSRegularExpression(pattern: "\\b" + name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')") else { return nil }
        let ns = tag as NSString
        guard let m = re.firstMatch(in: tag, options: [], range: NSRange(location: 0, length: ns.length)) else { return nil }
        for g in 1...2 where m.range(at: g).location != NSNotFound {
            return MarkupText.decode(ns.substring(with: m.range(at: g)))
        }
        return nil
    }

    private static func firstAttribute(in xml: String, tag: String, attribute attr: String) -> String? {
        for t in tags(in: xml, named: tag) {
            if let v = attribute(t, attr) { return v }
        }
        return nil
    }
}
