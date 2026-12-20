import Foundation

/// Splits a document's word list into sentences. A sentence ends only at end punctuation
/// (. ! ? and the ellipsis character), possibly followed by closing quotes or brackets.
/// Line breaks, capital letters, colons and semicolons never end a sentence by themselves.
///
/// Numbers are ignored when looking for the end of a sentence: the dot in "3.14" or "1.2.3" is
/// never a sentence end, a list number such as "1." at the start of a sentence is not one either,
/// and a number followed by a period ends a sentence only if a capitalised word follows
/// ("... in 2020. The ..."), not for "Table 3. shows". Common abbreviations (Dr., Mr., Fig., e.g.)
/// and initials (J.) are likewise not sentence ends. A sentence longer than `maxWords` words
/// (a table or list without any punctuation) is cut, preferably at a comma, so it stays displayable.
struct Sentences {
    static let maxWords = 120
    private static let softBreakFrom = 60

    /// A number followed by a period ("... in 2020. The market ...") ends a sentence only if a capitalised
    /// word follows. Set to false to make numbers never end a sentence at all.
    static let numberBeforeCapitalEndsSentence = true

    private let words: [String]
    private let start: [Int] // sentence s covers words start[s] ..< start[s + 1]; the last entry is a sentinel

    private init(words: [String], start: [Int]) {
        self.words = words
        self.start = start
    }

    /// Number of sentences.
    var count: Int { start.count - 1 }

    func first(_ s: Int) -> Int { start[s] }

    func last(_ s: Int) -> Int { start[s + 1] - 1 }

    func wordCount(_ s: Int) -> Int { start[s + 1] - start[s] }

    func text(_ s: Int) -> String { words[start[s]..<start[s + 1]].joined(separator: " ") }

    /// Index of the sentence containing a word.
    func sentenceOf(_ word: Int) -> Int {
        var lo = 0
        var hi = count - 1
        var ans = 0
        while lo <= hi {
            let mid = (lo + hi) / 2
            if start[mid] <= word {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    // MARK: - building

    private static let alwaysAbbreviation: Set<String> = [
        "mr", "mrs", "ms", "dr", "prof", "vs", "fig", "figs", "eq", "eqs", "e.g", "i.e", "cf", "viz",
    ]
    private static let capitalRuleAbbreviation: Set<String> = [
        "al", "jr", "sr", "inc", "ltd", "co", "corp", "approx", "etc", "a.m", "p.m",
    ]
    private static let numeric = try! NSRegularExpression(
        pattern: #"^[\p{Sc}(\[]*[0-9]+(?:[.,:/\-][0-9]+)*[)\]%]*$"#)
    private static let initialism = try! NSRegularExpression(pattern: #"^(?:\p{L}\.)+\p{L}$"#)
    private static let singleUpper = try! NSRegularExpression(pattern: #"^\p{Lu}$"#)
    private static let closers: Set<Character> = ["\"", "'", ")", "]", "}", "»", "”", "’", "*"]
    private static let openers: Set<Character> = ["\"", "'", "(", "[", "{", "«", "“", "‘"]
    private static let softBreakChars: Set<Character> = [",", ";", ":", "–", "—"]

    static func build(_ words: [String]) -> Sentences {
        let n = words.count
        var starts: [Int] = []
        var s = 0
        var lastSoft = -1
        var i = 0
        while i < n {
            if endsSentence(words, i, first: i == s) {
                starts.append(s)
                s = i + 1
                lastSoft = -1
                i += 1
                continue
            }
            if isSoftBreak(words[i]) {
                lastSoft = i
            }
            if i - s + 1 >= maxWords {
                let cut = lastSoft >= s + softBreakFrom ? lastSoft : i
                starts.append(s)
                s = cut + 1
                i = cut // continue scanning after the cut
                lastSoft = -1
            }
            i += 1
        }
        if s < n {
            starts.append(s)
        }
        starts.append(n)
        return Sentences(words: words, start: starts)
    }

    private static func matches(_ re: NSRegularExpression, _ s: String) -> Bool {
        re.firstMatch(in: s, options: [], range: NSRange(location: 0, length: (s as NSString).length)) != nil
    }

    private static func isSoftBreak(_ w: String) -> Bool {
        guard let c = stripClosers(w).last else { return false }
        return softBreakChars.contains(c)
    }

    private static func stripClosers(_ w: String) -> String {
        var chars = Array(w)
        while let l = chars.last, closers.contains(l) {
            chars.removeLast()
        }
        return String(chars)
    }

    private static func stripOpeners(_ w: String) -> String {
        var chars = Substring(w)
        while let f = chars.first, openers.contains(f) {
            chars = chars.dropFirst()
        }
        return String(chars)
    }

    private static func startsUpper(_ token: String) -> Bool {
        guard let f = stripOpeners(token).first else { return false }
        return f.isUppercase
    }

    /// Does word i end a sentence? `first` says whether it is the first word of its sentence.
    static func endsSentence(_ w: [String], _ i: Int, first: Bool) -> Bool {
        let core = Array(stripClosers(w[i]))
        guard let last = core.last else { return false }
        if last == "!" || last == "?" || last == "…" {
            return true
        }
        if last != "." {
            return false
        }
        if core.count >= 2 && core[core.count - 2] == "." {
            return true // "..." ellipsis
        }
        let body = stripOpeners(String(core.dropLast()))
        if body.isEmpty {
            return true // a lone "."
        }
        let lastWord = i == w.count - 1
        let capitalNext = lastWord || startsUpper(w[i + 1])

        if matches(numeric, body) {
            // "1." list numbers and "Table 3. shows" do not end a sentence
            return numberBeforeCapitalEndsSentence && !first && capitalNext
        }
        let lower = body.lowercased()
        if alwaysAbbreviation.contains(lower) {
            return lastWord
        }
        if capitalRuleAbbreviation.contains(lower) || matches(initialism, body) {
            return capitalNext
        }
        if matches(singleUpper, body) {
            return lastWord // initials such as "J. Smith"
        }
        return true
    }
}
