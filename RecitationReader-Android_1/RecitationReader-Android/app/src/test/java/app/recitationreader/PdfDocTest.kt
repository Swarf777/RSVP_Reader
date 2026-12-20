package app.recitationreader

import app.recitationreader.logic.PdfDoc
import app.recitationreader.logic.PdfWord
import app.recitationreader.logic.Sentences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfDocTest {
    private val pages = 5
    private val pw = FloatArray(pages) { 612f }
    private val ph = FloatArray(pages) { 792f }

    private fun line(page: Int, y: Float, text: String, x: Float = 72f): List<PdfWord> {
        var cx = x
        return text.split(" ").map {
            val w = PdfWord(it, page, cx, y, cx + it.length * 6f, y + 10f)
            cx += it.length * 6f + 4f
            w
        }
    }

    private fun sample(): List<PdfWord> {
        val body = ("The quick brown fox jumped over the lazy dog and kept running through the long field until the sun set. " +
            "Then it rested for a while near the old stone wall.").split(" ")
        val raw = ArrayList<PdfWord>()
        var k = 0
        for (p in 0 until pages) {
            raw += line(p, 25f, "Annual Report on Foxes")
            raw += line(p, 760f, "Page ${p + 1}")
            raw += line(p, 770f, "Confidential")
            val chunk = body.drop(k).take(8)
            k += 8
            raw += line(p, 300f, chunk.ifEmpty { listOf("filler.") }.joinToString(" "))
        }
        return raw
    }

    @Test fun runningHeadsAndFeetAreRemoved() {
        val doc = PdfDoc.build(sample(), pw, ph)
        assertFalse(doc.words.contains("Annual"))
        assertFalse(doc.words.contains("Confidential"))
        assertFalse(doc.words.contains("Page"))
        assertTrue(doc.words.contains("quick"))
        // the sentence continues across the page break without any header words in the middle
        val s = Sentences.build(doc.words)
        assertEquals("The quick brown fox jumped over the lazy dog and kept running through the long field until the sun set.", s.text(0))
    }

    @Test fun pageStartsStayConsistent() {
        val doc = PdfDoc.build(sample(), pw, ph)
        assertEquals(0, doc.pageFirstWord[0])
        assertEquals(doc.words.size, doc.pageFirstWord[pages])
        for (p in 0 until pages) {
            for (i in doc.pageFirstWord[p] until doc.pageFirstWord[p + 1]) assertEquals(p, doc.wordPage[i])
        }
    }

    @Test fun oneOffTextInTheMarginIsKept() {
        val raw = sample().toMutableList()
        raw += line(2, 20f, "Unique Chapter Title")
        val doc = PdfDoc.build(raw.sortedBy { it.page }, pw, ph)
        assertTrue(doc.words.contains("Unique"))
    }

    @Test fun segmentsFollowLines() {
        val doc = PdfDoc.build(sample(), pw, ph)
        val segs = doc.segments(0, 15) // spans pages 0 and 1
        assertEquals(2, segs.size)
        assertEquals(0, segs[0].page)
        assertEquals(1, segs[1].page)
    }

    @Test fun wordAtFindsNearestWord() {
        val doc = PdfDoc.build(sample(), pw, ph)
        val i = doc.wordAt(0, doc.x0[2] + 1.0, doc.y0[2] + 2.0)
        assertEquals(2, i)
    }
}
