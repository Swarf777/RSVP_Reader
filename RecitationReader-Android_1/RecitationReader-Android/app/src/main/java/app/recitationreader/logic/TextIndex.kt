package app.recitationreader.logic

/**
 * The cleaned document text plus the exact character range of every word in it, so the reader
 * can map a word number to a place in the text view (and back again).
 */
class TextIndex private constructor(
    val text: String,
    val words: List<String>,
    val start: IntArray, // start[i] = offset of word i in text
    val end: IntArray // end[i] = offset just after word i
) {
    /** Index of the word at (or, between words, just before) a character offset. */
    fun wordAt(offset: Int): Int {
        var lo = 0
        var hi = start.size - 1
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (start[mid] <= offset) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    companion object {
        private val WORD = Regex("[^\\s\u00A0\u2007\u202F\uFEFF]+")
        private val SPACES = Regex("[ \\t\u00A0\u2007\u202F\uFEFF]+")
        private val AROUND_NEWLINE = Regex(" ?\\n ?")
        private val MANY_NEWLINES = Regex("\\n{3,}")

        fun build(raw: String): TextIndex {
            val t = clean(raw)
            val words = ArrayList<String>()
            var st = IntArray(1024)
            var en = IntArray(1024)
            var n = 0
            for (m in WORD.findAll(t)) {
                if (n == st.size) {
                    st = st.copyOf(n * 2)
                    en = en.copyOf(n * 2)
                }
                st[n] = m.range.first
                en[n] = m.range.last + 1
                words.add(m.value)
                n++
            }
            return TextIndex(t, words, st.copyOf(n), en.copyOf(n))
        }

        /** Tidies whitespace so the text view looks like prose rather than raw extractor output. */
        private fun clean(raw: String): String {
            var t = raw.replace("\u00AD", "").replace("\r\n", "\n").replace('\r', '\n')
            t = SPACES.replace(t, " ")
            t = AROUND_NEWLINE.replace(t, "\n")
            t = MANY_NEWLINES.replace(t, "\n\n")
            return t.trim()
        }
    }
}
