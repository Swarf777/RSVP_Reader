package app.recitationreader

import app.recitationreader.logic.LineBreaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineBreakerTest {
    private fun run(text: String, maxWidth: Double): List<String> {
        val words = text.split(" ")
        val w = DoubleArray(words.size) { words[it].length * 10.0 }
        return LineBreaker.balance(words, w, 10.0, maxWidth)
    }

    @Test fun shortSentenceStaysOnOneLine() {
        assertEquals(listOf("A short one."), run("A short one.", 500.0))
    }

    @Test fun linesAreBalancedAndNeverTooWide() {
        val text = "The quick brown fox jumped over the lazy dog and kept running through the long field until sunset."
        val lines = run(text, 400.0)
        assertEquals(text, lines.joinToString(" "))
        for (l in lines) assertTrue(l.length * 10.0 <= 400.0 + 10)
        val longest = lines.maxOf { it.length }
        val shortest = lines.minOf { it.length }
        assertTrue("lines should be of similar length: $lines", longest - shortest <= 22)
    }

    @Test fun avoidsEndingALineWithTheOrLeavingALoneWord() {
        val lines = run("We walked down to the river and sat quietly by the water for hours.", 330.0)
        for (l in lines.dropLast(1)) assertTrue("ends with a weak word: $lines", !l.endsWith(" the") && !l.endsWith(" of"))
        assertTrue("lone last word: $lines", lines.last().contains(" "))
    }
}
