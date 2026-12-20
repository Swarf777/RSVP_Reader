package app.recitationreader

import app.recitationreader.io.MarkupText
import app.recitationreader.io.TextExtractor
import app.recitationreader.logic.TextIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class TextIndexTest {
    @Test fun wordsKeepTheirCharacterRanges() {
        val idx = TextIndex.build("  Hello   brave\n\n\n\nnew world.  ")
        assertEquals(listOf("Hello", "brave", "new", "world."), idx.words)
        for (i in idx.words.indices) assertEquals(idx.words[i], idx.text.substring(idx.start[i], idx.end[i]))
        assertEquals(2, idx.wordAt(idx.start[2] + 1))
    }

    @Test fun htmlIsStrippedWithBlocksAsLineBreaks() {
        val t = MarkupText.stripHtml("<html><head><title>x</title></head><body><p>One &amp; two.</p><p>Three&nbsp;four</p></body></html>")
        assertEquals(listOf("One & two.", "Three four"), t.lines().map { it.trim() }.filter { it.isNotEmpty() })
    }

    @Test fun rtfEscapesAndParagraphs() {
        val t = TextExtractor.rtfToText("{\\rtf1\\ansi{\\fonttbl{\\f0 Arial;}}Caf\\'e9 one.\\par Two \\u8212? three.}")
        assertEquals("Café one.\nTwo — three.", t)
    }
}
