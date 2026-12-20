import Foundation

/// Minimal HTML/XML to plain-text helper (regex based, no dependencies).
enum MarkupText {
    /// Tags that should become a line break when stripping HTML-like markup.
    static let htmlBlocks = "br|/p|/div|/h[1-6]|/li|/tr|/td|/th|/title|/section|/blockquote|/pre|mbp:pagebreak"

    private static let named: [String: String] = [
        "amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'", "nbsp": " ",
        "mdash": "\u{2014}", "ndash": "\u{2013}", "hellip": "\u{2026}",
        "lsquo": "\u{2018}", "rsquo": "\u{2019}", "ldquo": "\u{201C}", "rdquo": "\u{201D}",
    ]
    private static let entity = try! NSRegularExpression(pattern: "&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")

    static func stripHtml(_ s: String) -> String {
        strip(s, blockTags: htmlBlocks)
    }

    /// Removes all tags, turning the tags matched by `blockTags` (a regex alternation of tag names,
    /// with a leading '/' for closing tags) into newlines.
    static func strip(_ input: String, blockTags: String) -> String {
        var s = input.replacingOccurrences(of: "(?is)<(script|style|head)\\b.*?</\\1\\s*>", with: " ", options: .regularExpression)
        s = s.replacingOccurrences(of: "(?s)<!--.*?-->", with: " ", options: .regularExpression)
        s = s.replacingOccurrences(of: "(?i)<\\s*(?:" + blockTags + ")\\b[^>]*>", with: "\n", options: .regularExpression)
        s = s.replacingOccurrences(of: "(?s)<[^>]*>", with: "", options: .regularExpression)
        return decode(s)
    }

    static func decode(_ s: String) -> String {
        if !s.contains("&") { return s }
        let ns = s as NSString
        let matches = entity.matches(in: s, options: [], range: NSRange(location: 0, length: ns.length))
        if matches.isEmpty { return s }
        var out = ""
        var last = 0
        for m in matches {
            out += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            let g = ns.substring(with: m.range(at: 1))
            var r: String?
            if g.hasPrefix("#x") || g.hasPrefix("#X") {
                if let v = UInt32(g.dropFirst(2), radix: 16), let u = Unicode.Scalar(v) { r = String(Character(u)) }
            } else if g.hasPrefix("#") {
                if let v = UInt32(g.dropFirst(1)), let u = Unicode.Scalar(v) { r = String(Character(u)) }
            } else {
                r = named[g]
            }
            out += r ?? ns.substring(with: m.range)
            last = m.range.location + m.range.length
        }
        out += ns.substring(from: last)
        return out
    }
}
