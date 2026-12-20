import Foundation

/// Breaks a sentence into lines the way a typesetter would, rather than filling each line greedily.
/// It minimises raggedness over the whole paragraph (so lines come out about equally long), and adds
/// typographic preferences: do not end a line with a short function word ("the", "of", "and"),
/// prefer breaking after a comma or other punctuation, never leave a lone short word on the last
/// line, and do not start a line with a dash.
enum LineBreaker {
    private static let weakEnd: Set<String> = [
        "a", "an", "the", "of", "to", "in", "on", "at", "by", "for",
        "and", "or", "but", "nor", "as", "with", "from", "into", "than", "if", "so", "yet", "is", "are", "was",
        "were", "be", "not", "no", "my", "your", "his", "her", "its", "our", "their",
    ]
    private static let goodStart: Set<String> = [
        "and", "but", "or", "which", "who", "whose", "while",
        "because", "although", "though", "when", "where", "whereas", "unless", "until",
    ]

    /// Cost of ending a line with a short function word; raggedness costs up to ~100.
    private static let weakEndPenalty = 12.0

    /// - Parameters:
    ///   - words: the sentence's words (punctuation attached)
    ///   - width: each word's width
    ///   - space: width of one space
    ///   - maxWidth: available line width
    static func balance(words: [String], width: [Double], space: Double, maxWidth: Double) -> [String] {
        let n = words.count
        if n == 0 {
            return []
        }
        var pre = [Double](repeating: 0, count: n + 1)
        var maxWord = 0.0
        for i in 0..<n {
            pre[i + 1] = pre[i] + width[i]
            maxWord = max(maxWord, width[i])
        }
        let total = pre[n] + space * Double(n - 1)
        if total <= maxWidth {
            return [words.joined(separator: " ")]
        }
        let minLines = Int((total / maxWidth).rounded(.up))
        let ideal = max(maxWord, min(maxWidth, total / Double(minLines)))

        var best = [Double](repeating: Double.greatestFiniteMagnitude, count: n + 1)
        var from = [Int](repeating: 0, count: n + 1)
        best[0] = 0
        for j in 1...n {
            var i = j - 1
            while i >= 0 {
                let w = pre[j] - pre[i] + space * Double(j - i - 1)
                if w > maxWidth && j - i > 1 {
                    break // adding more words on the left only makes it wider
                }
                if best[i] == Double.greatestFiniteMagnitude {
                    i -= 1
                    continue
                }
                var cost: Double
                if j < n {
                    let d = (ideal - w) / ideal
                    cost = d * d * 100 + breakPenalty(words, j - 1)
                } else {
                    let r = w / ideal
                    // the last line may be short, but not very short, and should not be the longest by much
                    if r >= 1 {
                        cost = (r - 1) * (r - 1) * 100
                    } else if r >= 0.55 {
                        cost = 0
                    } else {
                        cost = pow((0.55 - r) / 0.55, 2.0) * 80
                    }
                    if j - i == 1 && n > 1 {
                        cost += 30 + (w < 0.15 * ideal ? 20 : 0) // a lone word on the last line
                    }
                }
                cost += 6 // each extra line costs a little
                if best[i] + cost < best[j] {
                    best[j] = best[i] + cost
                    from[j] = i
                }
                i -= 1
            }
        }
        var lines: [String] = []
        var j = n
        while j > 0 {
            let i = from[j]
            lines.append(words[i..<j].joined(separator: " "))
            j = i
        }
        return lines.reversed()
    }

    private static func lettersOnly(_ s: String) -> String {
        String(s.lowercased().filter { $0.isLetter })
    }

    /// Cost of ending a line after word k (negative = a good place to break).
    private static func breakPenalty(_ words: [String], _ k: Int) -> Double {
        let tok = words[k]
        let next = words[k + 1]
        let end = tok.last!
        var p = 0.0
        if ".!?…".contains(end) {
            p -= 9
        } else if ",;:".contains(end) {
            p -= 7
        } else if end == "—" || end == "–" {
            p -= 5
        } else if "([“‘\"'".contains(end) && tok.count == 1 {
            p += 20
        } else if weakEnd.contains(lettersOnly(tok)) {
            p += weakEndPenalty
        }
        if goodStart.contains(lettersOnly(next)) {
            p -= 3
        }
        if next == "—" || next == "–" || next == "-" || next == "--" {
            p += 20 // do not start a line with a dash
        }
        return p
    }
}
