package app.recitationreader.logic

/**
 * Decides when the reader has finished a sentence. It is told about each burst of speech the
 * [PauseDetector] reports and answers whether to advance, keep waiting (the caller then starts a
 * grace timer), or ignore it. Pure logic, no clocks and no threads: the caller owns the timer.
 *
 * A pause only finishes a sentence once enough speech has been heard for it (70% of what is expected
 * for that many words, learned from the reader's own pace). If less was heard but the reader then stays
 * quiet for [GRACE_MS] longer, the sentence advances anyway so the reader is never stuck.
 */
class ReciteEngine(private var sentences: Sentences) {

    enum class Outcome { WAITING, ADVANCED, FINISHED }

    var current = 0
        private set
    var voicedMs = 0L
        private set
    var voicedPerWord = INITIAL_VOICED_MS_PER_WORD
        private set
    var finished = false
        private set

    /** Called with the word count of each sentence that was recited (for the pace statistics). */
    var onSentenceDone: ((Int) -> Unit)? = null

    fun setSentences(s: Sentences, start: Int) {
        sentences = s
        current = start.coerceIn(0, maxOf(0, s.count - 1))
        voicedMs = 0
        finished = false
    }

    /** Jump to a sentence and start it afresh (speech heard so far no longer counts). */
    fun seek(target: Int) {
        if (sentences.count == 0) return
        current = target.coerceIn(0, sentences.count - 1)
        finished = false
        voicedMs = 0
    }

    /** Called when the user starts listening again. */
    fun restartIfFinished() {
        if (finished) {
            current = 0
            finished = false
        }
        voicedMs = 0
    }

    /** The detector heard speech followed by a sentence-ending pause. */
    fun onSpeech(voiced: Long): Outcome {
        if (sentences.count == 0) return Outcome.WAITING
        voicedMs += voiced
        val required = (REQUIRED_FRACTION * voicedPerWord * sentences.wordCount(current)).toLong()
        return if (voicedMs >= required) advance() else Outcome.WAITING
    }

    /** The grace timer fired: a longer pause after too little speech. Returns null if nothing happens. */
    fun onGrace(speaking: Boolean): Outcome? {
        if (sentences.count == 0 || speaking || voicedMs < MIN_VOICED_MS) return null
        return advance()
    }

    private fun advance(): Outcome {
        val wc = sentences.wordCount(current)
        onSentenceDone?.invoke(wc)
        val per = voicedMs.toDouble() / wc
        if (per in 60.0..600.0) {
            voicedPerWord = (0.8 * voicedPerWord + 0.2 * per).coerceIn(100.0, 450.0) // adapt to this reader
        }
        voicedMs = 0
        if (current >= sentences.count - 1) {
            finished = true
            return Outcome.FINISHED
        }
        current++
        return Outcome.ADVANCED
    }

    companion object {
        const val REQUIRED_FRACTION = 0.7
        const val INITIAL_VOICED_MS_PER_WORD = 250.0
        const val GRACE_MS = 1200
        const val MIN_VOICED_MS = 300
    }
}
