package app.recitationreader.logic

/** Recitation pace: current WPM (last 30 s), mean WPM, listening time, and sentence and word counts. */
class PaceStats(private val clock: () -> Long = System::nanoTime) {
    private var running = false
    private var startNanos = 0L
    private var activeNanos = 0L
    var words = 0
        private set
    var sentences = 0
        private set
    private val recent = ArrayDeque<LongArray>() // {time, words}

    @Synchronized
    fun start() {
        if (!running) {
            running = true
            startNanos = clock()
        }
    }

    @Synchronized
    fun stop() {
        if (running) {
            activeNanos += clock() - startNanos
            running = false
        }
    }

    /** A sentence of the given length has been recited. */
    @Synchronized
    fun sentence(wordCount: Int) {
        sentences++
        words += wordCount
        recent.addLast(longArrayOf(clock(), wordCount.toLong()))
    }

    @Synchronized
    fun reset() {
        words = 0
        sentences = 0
        activeNanos = 0
        recent.clear()
        startNanos = clock()
    }

    /** Time spent listening, in milliseconds (pauses between sentences included). */
    @Synchronized
    fun activeMs(): Long {
        val n = activeNanos + if (running) clock() - startNanos else 0
        return n / 1_000_000
    }

    /** Words per minute averaged over the whole listening time. */
    @Synchronized
    fun meanWpm(): Double {
        val minutes = activeMs() / 60000.0
        return if (minutes < 2.0 / 60) 0.0 else words / minutes
    }

    /** Words per minute over the last 30 seconds of listening (or less at the start). */
    @Synchronized
    fun currentWpm(): Double {
        val now = clock()
        while (recent.isNotEmpty() && now - recent.first()[0] > WINDOW_NANOS) {
            recent.removeFirst()
        }
        val windowSec = minOf(WINDOW_NANOS / 1e9, activeMs() / 1000.0)
        if (!running || windowSec < 3 || recent.isEmpty()) return 0.0
        var w = 0L
        for (r in recent) w += r[1]
        return w * 60.0 / windowSec
    }

    private companion object {
        const val WINDOW_NANOS = 30_000_000_000L
    }
}
