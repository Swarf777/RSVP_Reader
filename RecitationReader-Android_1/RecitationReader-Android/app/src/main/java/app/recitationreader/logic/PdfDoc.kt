package app.recitationreader.logic

/** One word read from a PDF page; coordinates are PDF points with the origin at the top-left of the page. */
class PdfWord(
    val text: String,
    val page: Int,
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float
)

/** A highlighted line box of a sentence on one page (PDF points). */
class Seg(val page: Int, var x0: Float, var y0: Float, var x1: Float, var y1: Float)

/**
 * A PDF's words in reading order, each with its page and bounding box, after running headers, footers
 * and page numbers have been removed so they never appear in the middle of a sentence.
 */
class PdfDoc private constructor(
    val words: List<String>,
    val wordPage: IntArray,
    val x0: FloatArray,
    val y0: FloatArray,
    val x1: FloatArray,
    val y1: FloatArray,
    val pageW: FloatArray,
    val pageH: FloatArray,
    /** pageFirstWord[p] = index of the first word on page p; one extra entry marks the end. */
    val pageFirstWord: IntArray
) {
    val pageCount: Int get() = pageW.size

    /** The word on a page nearest to a point given in PDF points (top-left origin). */
    fun wordAt(page: Int, x: Double, y: Double): Int {
        val lo = pageFirstWord[page]
        val hi = pageFirstWord[page + 1]
        if (lo >= hi) {
            return minOf(lo, words.size - 1)
        }
        var best = lo
        var bestD = Double.MAX_VALUE
        for (i in lo until hi) {
            val dx = if (x < x0[i]) x0[i] - x else if (x > x1[i]) x - x1[i] else 0.0
            val dy = if (y < y0[i]) y0[i] - y else if (y > y1[i]) y - y1[i] else 0.0
            val d = dx * dx + 4 * dy * dy // weight vertical distance so the right line wins
            if (d == 0.0) return i
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    /** The line boxes covering words first..last (one sentence). */
    fun segments(first: Int, last: Int): List<Seg> {
        val out = ArrayList<Seg>()
        var cur: Seg? = null
        if (first < 0 || last < first || last >= words.size) return out
        for (i in first..last) {
            val h = y1[i] - y0[i]
            val c = cur
            if (c != null && wordPage[i] == c.page) {
                val overlap = minOf(c.y1, y1[i]) - maxOf(c.y0, y0[i])
                val minH = minOf(c.y1 - c.y0, h)
                val gap = x0[i] - c.x1
                if (minH > 0 && overlap / minH >= 0.45f && gap < 4 * maxOf(h, 6f) && gap > -4 * maxOf(h, 6f)) {
                    c.x0 = minOf(c.x0, x0[i])
                    c.x1 = maxOf(c.x1, x1[i])
                    c.y0 = minOf(c.y0, y0[i])
                    c.y1 = maxOf(c.y1, y1[i])
                    continue
                }
            }
            val s = Seg(wordPage[i], x0[i], y0[i], x1[i], y1[i])
            cur = s
            out.add(s)
        }
        return out
    }

    companion object {
        /** Fraction of the page height, at the top and at the bottom, that can hold a running header or footer. */
        const val MARGIN_BAND = 0.09

        private val PAGE_NUMBER = Regex(
            "^(page\\s*)?([0-9]{1,4}|[ivxlc]{1,7})(\\s*(of|/)\\s*[0-9]{1,4})?$|^[-\u2013\u2014\\s]*[0-9]{1,4}[-\u2013\u2014\\s]*$",
            RegexOption.IGNORE_CASE
        )

        /**
         * Builds the document from raw words (in reading order, page by page). Words of running headers,
         * footers and page numbers are dropped unless that would leave no words at all.
         */
        fun build(raw: List<PdfWord>, pageW: FloatArray, pageH: FloatArray, dropHeadsAndFeet: Boolean = true): PdfDoc {
            val drop = if (dropHeadsAndFeet) findRunningHeadsAndFeet(raw, pageH) else BooleanArray(raw.size)
            var kept = 0
            for (d in drop) if (!d) kept++
            val useDrop = kept > 0
            val n = if (useDrop) kept else raw.size
            val words = ArrayList<String>(n)
            val wp = IntArray(n)
            val ax = FloatArray(n)
            val ay = FloatArray(n)
            val bx = FloatArray(n)
            val by = FloatArray(n)
            val pages = pageW.size
            val first = IntArray(pages + 1) { -1 }
            var k = 0
            for (i in raw.indices) {
                if (useDrop && drop[i]) continue
                val w = raw[i]
                words.add(w.text)
                wp[k] = w.page
                ax[k] = w.x0
                ay[k] = w.y0
                bx[k] = w.x1
                by[k] = w.y1
                if (first[w.page] < 0) first[w.page] = k
                k++
            }
            first[pages] = n
            for (p in pages - 1 downTo 0) { // pages with no words start where the next one does
                if (first[p] < 0) first[p] = first[p + 1]
            }
            return PdfDoc(words, wp, ax, ay, bx, by, pageW, pageH, first)
        }

        /**
         * Marks the words of running headers, footers and page numbers so they are never read as part of a
         * sentence. Only text inside the top or bottom margin band counts, and a line is dropped when it is
         * only a page number or when the same line (ignoring digits) recurs on several pages.
         */
        private fun findRunningHeadsAndFeet(raw: List<PdfWord>, pageH: FloatArray): BooleanArray {
            val n = raw.size
            val drop = BooleanArray(n)
            val lines = LinkedHashMap<String, ArrayList<Int>>()
            val pages = pageH.size
            for (i in 0 until n) {
                val w = raw[i]
                val h = pageH[w.page].toDouble()
                val mid = (w.y0 + w.y1) / 2.0
                val top = mid < h * MARGIN_BAND
                val bottom = mid > h * (1 - MARGIN_BAND)
                if (top || bottom) {
                    val key = "${w.page}${if (top) "T" else "B"}${Math.round(w.y0 / 4.0)}"
                    lines.getOrPut(key) { ArrayList() }.add(i)
                }
            }
            val pagesSeen = HashMap<String, HashSet<Int>>()
            val norm = HashMap<String, String>()
            val text = HashMap<String, String>()
            for ((key, idx) in lines) {
                val t = idx.joinToString(" ") { raw[it].text }
                val shape = t.lowercase().replace(Regex("[0-9]+"), "#")
                val side = if (key.contains("T")) 'T' else 'B'
                norm[key] = side + shape
                text[key] = t
                pagesSeen.getOrPut(side + shape) { HashSet() }.add(raw[idx[0]].page)
            }
            val needed = maxOf(3, pages / 4) // alternating even/odd heads still repeat on a quarter of the pages
            for ((key, idx) in lines) {
                val repeated = (pagesSeen[norm[key]]?.size ?: 0) >= needed
                val number = PAGE_NUMBER.matches(text[key]!!.trim())
                if (repeated || number) {
                    for (i in idx) drop[i] = true
                }
            }
            return drop
        }
    }
}
