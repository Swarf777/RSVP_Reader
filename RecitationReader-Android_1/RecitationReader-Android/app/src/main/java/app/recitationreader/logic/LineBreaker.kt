package app.recitationreader.logic

import java.util.Locale

/**
 * Breaks a sentence into lines the way a typesetter would, rather than filling each line greedily.
 * It minimises raggedness over the whole paragraph (so lines come out about equally long), and adds
 * typographic preferences: do not end a line with a short function word ("the", "of", "and"),
 * prefer breaking after a comma or other punctuation, never leave a lone short word on the last
 * line, and do not start a line with a dash.
 */
object LineBreaker {
    private val WEAK_END = setOf(
        "a", "an", "the", "of", "to", "in", "on", "at", "by", "for",
        "and", "or", "but", "nor", "as", "with", "from", "into", "than", "if", "so", "yet", "is", "are", "was",
        "were", "be", "not", "no", "my", "your", "his", "her", "its", "our", "their"
    )
    private val GOOD_START = setOf(
        "and", "but", "or", "which", "who", "whose", "while",
        "because", "although", "though", "when", "where", "whereas", "unless", "until"
    )

    /** Cost of ending a line with a short function word; raggedness costs up to ~100. */
    private const val WEAK_END_PENALTY = 12.0

    private val NON_LETTER = Regex("[^\\p{L}]")

    /**
     * @param words    the sentence's words (punctuation attached)
     * @param width    each word's width
     * @param space    width of one space
     * @param maxWidth available line width
     */
    fun balance(words: List<String>, width: DoubleArray, space: Double, maxWidth: Double): List<String> {
        val n = words.size
        if (n == 0) {
            return emptyList()
        }
        val pre = DoubleArray(n + 1)
        var maxWord = 0.0
        for (i in 0 until n) {
            pre[i + 1] = pre[i] + width[i]
            maxWord = maxOf(maxWord, width[i])
        }
        val total = pre[n] + space * (n - 1)
        if (total <= maxWidth) {
            return listOf(words.joinToString(" "))
        }
        val minLines = Math.ceil(total / maxWidth).toInt()
        val ideal = maxOf(maxWord, minOf(maxWidth, total / minLines))

        val best = DoubleArray(n + 1) { Double.MAX_VALUE }
        val from = IntArray(n + 1)
        best[0] = 0.0
        for (j in 1..n) {
            var i = j - 1
            while (i >= 0) {
                val w = pre[j] - pre[i] + space * (j - i - 1)
                if (w > maxWidth && j - i > 1) {
                    break // adding more words on the left only makes it wider
                }
                if (best[i] == Double.MAX_VALUE) {
                    i--
                    continue
                }
                var cost: Double
                if (j < n) {
                    val d = (ideal - w) / ideal
                    cost = d * d * 100 + breakPenalty(words, j - 1)
                } else {
                    val r = w / ideal
                    // the last line may be short, but not very short, and should not be the longest by much
                    cost = if (r >= 1) (r - 1) * (r - 1) * 100
                    else if (r >= 0.55) 0.0
                    else Math.pow((0.55 - r) / 0.55, 2.0) * 80
                    if (j - i == 1 && n > 1) {
                        cost += 30 + (if (w < 0.15 * ideal) 20 else 0) // a lone word on the last line
                    }
                }
                cost += 6 // each extra line costs a little
                if (best[i] + cost < best[j]) {
                    best[j] = best[i] + cost
                    from[j] = i
                }
                i--
            }
        }
        val lines = ArrayList<String>()
        var j = n
        while (j > 0) {
            val i = from[j]
            lines.add(words.subList(i, j).joinToString(" "))
            j = i
        }
        lines.reverse()
        return lines
    }

    /** Cost of ending a line after word k (negative = a good place to break). */
    private fun breakPenalty(words: List<String>, k: Int): Double {
        val tok = words[k]
        val next = words[k + 1]
        val end = tok[tok.length - 1]
        var p = 0.0
        if (".!?…".indexOf(end) >= 0) {
            p -= 9
        } else if (",;:".indexOf(end) >= 0) {
            p -= 7
        } else if (end == '—' || end == '–') {
            p -= 5
        } else if ("([“‘\"'".indexOf(end) >= 0 && tok.length == 1) {
            p += 20
        } else {
            val core = NON_LETTER.replace(tok.lowercase(Locale.ROOT), "")
            if (core in WEAK_END) {
                p += WEAK_END_PENALTY
            }
        }
        val nextCore = NON_LETTER.replace(next.lowercase(Locale.ROOT), "")
        if (nextCore in GOOD_START) {
            p -= 3
        }
        if (next == "—" || next == "–" || next == "-" || next == "--") {
            p += 20 // do not start a line with a dash
        }
        return p
    }
}
