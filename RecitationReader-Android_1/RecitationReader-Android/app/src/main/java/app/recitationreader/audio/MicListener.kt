package app.recitationreader.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import app.recitationreader.logic.PauseDetector

/**
 * Captures microphone audio (16 kHz, 16-bit mono) on a background thread and feeds it to a [PauseDetector].
 * The caller must hold the RECORD_AUDIO permission before calling [start].
 */
class MicListener(private val detector: PauseDetector) {
    private var record: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    val isOpen: Boolean get() = running

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start() {
        if (running) return
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) throw IllegalStateException("No microphone is available on this device.")
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw IllegalStateException("The microphone could not be opened. Is another app using it?")
        }
        detector.reset(rate)
        rec.startRecording()
        record = rec
        running = true
        thread = Thread({
            val buf = ShortArray(rate / 50)
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) detector.feed(buf, n) else if (n < 0) break
            }
            try {
                rec.stop()
            } catch (e: IllegalStateException) {
                // already stopped
            }
            rec.release()
        }, "mic-listener").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        running = false
        try {
            thread?.join(500)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        thread = null
        record = null
    }
}
