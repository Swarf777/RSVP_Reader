package app.recitationreader.logic

import java.util.Locale

/**
 * Splits a document's word list into sentences. A sentence ends only at end punctuation
 * (. ! ? and the ellipsis character), possibly followed by closing quotes or brackets.
 * Line breaks, capital letters, colons and semicolons never end a sentence by themselves.
 *
 * Numbers are ignored when looking for the end of a sentence: the dot in "3.14" or "1.2.3" is
 * never a sentence end, a list number such as "1." at the start of a sentence is not one either,
 * and a number followed by a period ends a sentence only if a capitalised word follows
 * ("... in 2020. The ..."), not for "Table 3. shows". Common abbreviations (Dr., Mr., Fig., e.g.)
 * and initials (J.) are likewise not sentence ends. A sentence longer than [MAX_WORDS] words
 * (a table or list without any punctuation) is cut, preferably at a comma, so it stays displayable.
 */
class Sentences private constructor(private val words: List<String>, private val start: IntArray) {

    /** Number of sentences. */
    val count: Int get() = start.size - 1

    fun first(s: Int): Int = start[s]

    fun last(s: Int): Int = start[s + 1] - 1

    fun wordCount(s: Int): Int = start[s + 1] - start[s]

    fun text(s: Int): String = words.subList(start[s], start[s + 1]).joinToString(" ")

    /** Index of the sentence containing a word. */
    fun sentenceOf(word: Int): Int {
        val pos = java.util.Arrays.binarySearch(start, 0, count, word)
        return if (pos >= 0) pos else maxOf(0, -pos - 2)
    }

    companion object {
        const val MAX_WORDS = 120
        private const val SOFT_BREAK_FROM = 60

        /**
         * A number followed by a period ("... in 2020. The market ...") ends a sentence only if a capitalised
         * word follows. Set to false to make numbers never end a sentence at all.
         */
        const val NUMBER_BEFORE_CAPITAL_ENDS_SENTENCE = true

        private val ALWAYS_ABBREVIATION = setOf(
            "mr", "mrs", "ms", "dr", "prof", "vs", "fig", "figs", "eq", "eqs", "e.g", "i.e", "cf", "viz"
        )
        private val CAPITAL_RULE_ABBREVIATION = setOf(
            "al", "jr", "sr", "inc", "ltd", "co", "corp", "approx", "etc", "a.m", "p.m"
        )
        private val NUMERIC = Regex("""^[\p{Sc}(\[]*[0-9]+(?:[.,:/\-][0-9]+)*[)\]%]*$""")
        private val INITIALISM = Regex("""^(?:\p{L}\.)+\p{L}$""")
        private val SINGLE_UPPER = Regex("""^\p{Lu}$""")
        private const val CLOSERS = "\"')]}»”’*"
        private const val OPENERS = "\"'([{«“‘"

        fun build(words: List<String>): Sentences {
            val n = words.size
            val starts = ArrayList<Int>()
            var s = 0
            var lastSoft = -1
            var i = 0
            while (i < n) {
                if (endsSentence(words, i, i == s)) {
                    starts.add(s)
                    s = i + 1
                    lastSoft = -1
                    i++
                    continue
                }
                if (isSoftBreak(words[i])) {
                    lastSoft = i
                }
                if (i - s + 1 >= MAX_WORDS) {
                    val cut = if (lastSoft >= s + SOFT_BREAK_FROM) lastSoft else i
                    starts.add(s)
                    s = cut + 1
                    i = cut // continue scanning after the cut
                    lastSoft = -1
                }
                i++
            }
            if (s < n) {
                starts.add(s)
            }
            val arr = IntArray(starts.size + 1)
            for (k in starts.indices) {
                arr[k] = starts[k]
            }
            arr[starts.size] = n
            return Sentences(words, arr)
        }

        private fun isSoftBreak(w: String): Boolean {
            val c = stripClosers(w)
            if (c.isEmpty()) {
                return false
            }
            return ",;:–—".indexOf(c[c.length - 1]) >= 0
        }

        private fun stripClosers(w: String): String {
            var end = w.length
            while (end > 0 && CLOSERS.indexOf(w[end - 1]) >= 0) {
                end--
            }
            return w.substring(0, end)
        }

        private fun stripOpeners(w: String): String {
            var st = 0
            while (st < w.length && OPENERS.indexOf(w[st]) >= 0) {
                st++
            }
            return w.substring(st)
        }

        private fun startsUpper(token: String): Boolean {
            val t = stripOpeners(token)
            return t.isNotEmpty() && Character.isUpperCase(t.codePointAt(0))
        }

        /** Does word i end a sentence? [first] says whether it is the first word of its sentence. */
        fun endsSentence(w: List<String>, i: Int, first: Boolean): Boolean {
            val core = stripClosers(w[i])
            if (core.isEmpty()) {
                return false
            }
            val last = core[core.length - 1]
            if (last == '!' || last == '?' || last == '…') {
                return true
            }
            if (last != '.') {
                return false
            }
            if (core.length >= 2 && core[core.length - 2] == '.') {
                return true // "..." ellipsis
            }
            val body = stripOpeners(core.substring(0, core.length - 1))
            if (body.isEmpty()) {
                return true // a lone "."
            }
            val lastWord = i == w.size - 1
            val capitalNext = lastWord || startsUpper(w[i + 1])

            if (NUMERIC.matches(body)) {
                // "1." list numbers and "Table 3. shows" do not end a sentence
                return NUMBER_BEFORE_CAPITAL_ENDS_SENTENCE && !first && capitalNext
            }
            val lower = body.lowercase(Locale.ROOT)
            if (lower in ALWAYS_ABBREVIATION) {
                return lastWord
            }
            if (lower in CAPITAL_RULE_ABBREVIATION || INITIALISM.matches(body)) {
                return capitalNext
            }
            if (SINGLE_UPPER.matches(body)) {
                return lastWord // initials such as "J. Smith"
            }
            return true
        }
    }
}
