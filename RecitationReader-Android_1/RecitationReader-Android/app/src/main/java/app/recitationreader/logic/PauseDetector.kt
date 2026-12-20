package app.recitationreader.logic

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Energy-based voice activity detector. It listens to 16-bit mono PCM, measures loudness every
 * 10 ms, and reports each burst of speech followed by a long enough silence as one utterance
 * (for recitation: a sentence, or part of one). Short gaps between words stay inside the burst.
 * The noise floor is measured at the start and tracked slowly, so no manual calibration is needed.
 */
class PauseDetector {

    fun interface Listener {
        /**
         * Called when speech has ended and the pause after it has been detected.
         *
         * @param voicedMs time within the utterance that was actually loud enough to be speech
         *                 (the gaps between words are not counted)
         */
        fun onSpeech(startMs: Long, endMs: Long, voicedMs: Long)
    }

    private enum class State { CALIBRATING, SILENCE, SPEECH }

    @Volatile private var marginDb = 10.5
    @Volatile private var minPauseMs = 160
    @Volatile var listener: Listener? = null
    @Volatile var levelDb = -90.0
        private set
    @Volatile var thresholdDb = ABS_MIN_DB
        private set
    @Volatile private var stateCode = 0

    private var frameSamples = 160
    private var state = State.CALIBRATING
    private val calib = DoubleArray(CALIBRATION_FRAMES)
    private var calibCount = 0
    private var noiseDb = -60.0
    private var aboveRun = 0
    private var belowRun = 0
    private var voicedFrames = 0
    private var boundaryFrame = -1L
    private var frameIndex = 0L
    private var speechStartFrame = 0L
    private var lastSpeechFrame = 0L
    private var sumSq = 0.0
    private var inFrame = 0

    init {
        reset(16000)
    }

    /** Starts over (including a fresh noise calibration) for audio at the given sample rate. */
    @Synchronized
    fun reset(sampleRate: Int) {
        frameSamples = max(1, sampleRate / 100)
        state = State.CALIBRATING
        calibCount = 0
        noiseDb = -60.0
        aboveRun = 0
        belowRun = 0
        voicedFrames = 0
        boundaryFrame = -1
        frameIndex = 0
        sumSq = 0.0
        inFrame = 0
        levelDb = -90.0
        thresholdDb = ABS_MIN_DB
        stateCode = 0
    }

    /** Sensitivity 1 (needs loud speech) to 10 (very sensitive); sets how far above the noise floor speech must be. */
    fun setSensitivity(level: Int) {
        val s = max(1, min(10, level))
        marginDb = 18 - 1.5 * s
    }

    /**
     * Forget speech that is in progress: an utterance that started before this call is dropped when it
     * ends. Used when the reader jumps to another sentence, so the old words do not count for the new one.
     */
    @Synchronized
    fun discardCurrent() {
        boundaryFrame = frameIndex
    }

    /** How long the silence after an utterance must last before it counts as finished. */
    fun setMinPauseMs(ms: Int) {
        minPauseMs = max(30, ms)
    }

    val isSpeaking: Boolean get() = stateCode == 2

    fun stateLabel(): String = when (stateCode) {
        0 -> "Calibrating..."
        1 -> "Listening"
        else -> "Speech"
    }

    /** Feeds 16-bit mono PCM samples. */
    @Synchronized
    fun feed(buf: ShortArray, len: Int) {
        for (i in 0 until len) {
            val s = buf[i].toInt()
            sumSq += s.toDouble() * s
            if (++inFrame == frameSamples) {
                val rms = sqrt(sumSq / frameSamples)
                frame(20 * log10(rms / 32768.0 + 1e-9))
                sumSq = 0.0
                inFrame = 0
            }
        }
    }

    private fun threshold(): Double = max(ABS_MIN_DB, noiseDb + marginDb)

    private fun frame(db: Double) {
        levelDb = db
        val t = frameIndex++
        when (state) {
            State.CALIBRATING -> {
                calib[calibCount++] = db
                if (calibCount == calib.size) {
                    val sorted = calib.clone()
                    sorted.sort()
                    noiseDb = max(-80.0, sorted[(sorted.size * 0.3).toInt()])
                    state = State.SILENCE
                    stateCode = 1
                }
                thresholdDb = threshold()
            }
            State.SILENCE -> {
                thresholdDb = threshold()
                if (db > thresholdDb) {
                    if (++aboveRun >= ONSET_FRAMES) {
                        state = State.SPEECH
                        stateCode = 2
                        speechStartFrame = t - aboveRun + 1
                        lastSpeechFrame = t
                        voicedFrames = aboveRun
                        belowRun = 0
                    }
                } else {
                    aboveRun = 0
                    noiseDb += (db - noiseDb) * NOISE_ADAPT // follow slow changes in room noise
                }
            }
            State.SPEECH -> {
                thresholdDb = threshold()
                if (db > thresholdDb - HYSTERESIS_DB) {
                    lastSpeechFrame = t
                    voicedFrames++
                    belowRun = 0
                } else if (++belowRun * FRAME_MS >= minPauseMs) {
                    val durMs = (lastSpeechFrame - speechStartFrame + 1) * FRAME_MS
                    state = State.SILENCE
                    stateCode = 1
                    aboveRun = 0
                    belowRun = 0
                    val l = listener
                    if (l != null && durMs >= MIN_WORD_MS && speechStartFrame >= boundaryFrame) {
                        l.onSpeech(
                            (speechStartFrame * FRAME_MS).toLong(),
                            ((lastSpeechFrame + 1) * FRAME_MS).toLong(),
                            (voicedFrames * FRAME_MS).toLong()
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val FRAME_MS = 10.0
        const val CALIBRATION_FRAMES = 50 // 0.5 s of room noise
        const val ONSET_FRAMES = 3 // 30 ms above threshold starts a word
        const val MIN_WORD_MS = 70.0 // shorter bursts (clicks, bumps) are ignored
        const val ABS_MIN_DB = -52.0 // never trigger below this level (dBFS)
        const val HYSTERESIS_DB = 3.0 // speech continues until 3 dB below the start level
        const val NOISE_ADAPT = 0.004
    }
}
