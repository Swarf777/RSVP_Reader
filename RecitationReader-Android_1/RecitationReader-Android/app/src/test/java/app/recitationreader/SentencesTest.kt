package app.recitationreader

import app.recitationreader.logic.Sentences
import org.junit.Assert.assertEquals
import org.junit.Test

class SentencesTest {
    private fun split(text: String): List<String> {
        val words = text.split(" ")
        val s = Sentences.build(words)
        return (0 until s.count).map { s.text(it) }
    }

    @Test fun endPunctuationOnly() {
        assertEquals(
            listOf("It was late.", "Was it?", "Yes!", "Then we left; nobody minded: not at all."),
            split("It was late. Was it? Yes! Then we left; nobody minded: not at all.")
        )
    }

    @Test fun numbersAreIgnored() {
        assertEquals(listOf("Pi is 3.14 and costs \$1,200.50 today."), split("Pi is 3.14 and costs \$1,200.50 today."))
        assertEquals(listOf("See version 1.2.3 for details."), split("See version 1.2.3 for details."))
        assertEquals(listOf("1. Introduction begins here."), split("1. Introduction begins here."))
        assertEquals(listOf("Table 3. shows the results."), split("Table 3. shows the results."))
        assertEquals(listOf("It rose in 2020.", "The market grew."), split("It rose in 2020. The market grew."))
    }

    @Test fun abbreviationsAndInitials() {
        assertEquals(listOf("Dr. Smith arrived.", "He sat."), split("Dr. Smith arrived. He sat."))
        assertEquals(listOf("J. R. R. Tolkien wrote it."), split("J. R. R. Tolkien wrote it."))
        assertEquals(listOf("See Fig. 2 for e.g. this."), split("See Fig. 2 for e.g. this."))
    }

    @Test fun ellipsisAndClosers() {
        assertEquals(listOf("He said \"stop.\"", "We did."), split("He said \"stop.\" We did."))
        assertEquals(listOf("Well...", "Maybe."), split("Well... Maybe."))
    }

    @Test fun veryLongRunsAreCut() {
        val words = (1..300).map { "w$it" }
        val s = Sentences.build(words)
        assertEquals(true, s.count >= 3)
        for (k in 0 until s.count) assertEquals(true, s.wordCount(k) <= Sentences.MAX_WORDS)
    }

    @Test fun sentenceOfMapsWordsBack() {
        val s = Sentences.build("One two. Three four five. Six.".split(" "))
        assertEquals(0, s.sentenceOf(0))
        assertEquals(0, s.sentenceOf(1))
        assertEquals(1, s.sentenceOf(2))
        assertEquals(1, s.sentenceOf(4))
        assertEquals(2, s.sentenceOf(5))
    }
}
