package app.recitationreader

import app.recitationreader.logic.PauseDetector
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseDetectorTest {
    private val rate = 16000
    private var phase = 0.0

    private fun tone(ms: Int, amp: Double): ShortArray = ShortArray(rate * ms / 1000) {
        phase += 2 * PI * 220.0 / rate
        (amp * sin(phase)).toInt().toShort()
    }

    private fun hiss(ms: Int, amp: Int): ShortArray {
        val r = java.util.Random(1)
        return ShortArray(rate * ms / 1000) { (r.nextGaussian() * amp).toInt().toShort() }
    }

    private class Heard(val start: Long, val end: Long, val voiced: Long)

    private fun detector(heard: MutableList<Heard>, pauseMs: Int = 600): PauseDetector {
        val d = PauseDetector()
        d.reset(rate)
        d.setSensitivity(5)
        d.setMinPauseMs(pauseMs)
        d.listener = PauseDetector.Listener { s, e, v -> heard += Heard(s, e, v) }
        return d
    }

    private fun feed(d: PauseDetector, a: ShortArray) = d.feed(a, a.size)

    @Test fun oneBurstAndOnePauseIsOneUtterance() {
        val heard = ArrayList<Heard>()
        val d = detector(heard)
        feed(d, hiss(1000, 8))
        feed(d, tone(1500, 6000.0))
        feed(d, hiss(1000, 8))
        assertEquals(1, heard.size)
        assertTrue("voiced ${heard[0].voiced}", heard[0].voiced in 1300..1600)
    }

    @Test fun shortGapsInsideSpeechDoNotSplitIt() {
        val heard = ArrayList<Heard>()
        val d = detector(heard)
        feed(d, hiss(800, 8))
        feed(d, tone(500, 6000.0)); feed(d, hiss(200, 8))
        feed(d, tone(500, 6000.0)); feed(d, hiss(200, 8))
        feed(d, tone(500, 6000.0)); feed(d, hiss(1000, 8))
        assertEquals(1, heard.size)
    }

    @Test fun clicksAreIgnored() {
        val heard = ArrayList<Heard>()
        val d = detector(heard)
        feed(d, hiss(800, 8))
        feed(d, tone(40, 9000.0))
        feed(d, hiss(1000, 8))
        assertEquals(0, heard.size)
    }

    @Test fun discardCurrentDropsSpeechInProgress() {
        val heard = ArrayList<Heard>()
        val d = detector(heard)
        feed(d, hiss(800, 8))
        feed(d, tone(500, 6000.0))
        d.discardCurrent()
        feed(d, tone(500, 6000.0))
        feed(d, hiss(1000, 8))
        assertEquals(0, heard.size)
        feed(d, tone(600, 6000.0))
        feed(d, hiss(1000, 8))
        assertEquals(1, heard.size)
    }
}
