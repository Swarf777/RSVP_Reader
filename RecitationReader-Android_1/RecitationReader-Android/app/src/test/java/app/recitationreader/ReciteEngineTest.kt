package app.recitationreader

import app.recitationreader.logic.ReciteEngine
import app.recitationreader.logic.ReciteEngine.Outcome
import app.recitationreader.logic.Sentences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReciteEngineTest {
    private fun engine(): ReciteEngine {
        // sentence 0 has 10 words, sentence 1 has 2, sentence 2 has 2
        val words = "a b c d e f g h i j. k l. m n.".split(" ")
        return ReciteEngine(Sentences.build(words))
    }

    @Test fun enoughSpeechAdvances() {
        val e = engine()
        assertEquals(Outcome.ADVANCED, e.onSpeech(2000))
        assertEquals(1, e.current)
    }

    @Test fun aBreathMidSentenceWaits() {
        val e = engine()
        assertEquals(Outcome.WAITING, e.onSpeech(600))
        assertEquals(0, e.current)
        assertEquals(Outcome.ADVANCED, e.onSpeech(1300)) // the rest of the sentence arrives
        assertEquals(1, e.current)
    }

    @Test fun graceAdvancesAfterAShortReadAndNeverWhileSpeaking() {
        val e = engine()
        assertEquals(Outcome.WAITING, e.onSpeech(500))
        assertNull(e.onGrace(true))
        assertEquals(Outcome.ADVANCED, e.onGrace(false))
        assertNull(e.onGrace(false)) // nothing heard for the new sentence
    }

    @Test fun seekForgetsEarlierSpeech() {
        val e = engine()
        e.onSpeech(600)
        e.seek(0)
        assertNull(e.onGrace(false))
    }

    @Test fun finishesAtTheEndAndRestarts() {
        val e = engine()
        e.seek(2)
        assertEquals(Outcome.FINISHED, e.onSpeech(2000))
        assertEquals(true, e.finished)
        e.restartIfFinished()
        assertEquals(0, e.current)
        assertEquals(false, e.finished)
    }

    @Test fun learnsTheReadersPace() {
        val e = engine()
        val before = e.voicedPerWord
        e.onSpeech(1800) // 180 ms per word is faster than the initial 250
        assertEquals(true, e.voicedPerWord < before)
    }
}
