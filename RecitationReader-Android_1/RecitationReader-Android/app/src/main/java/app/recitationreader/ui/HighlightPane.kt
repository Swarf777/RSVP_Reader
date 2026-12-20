package app.recitationreader.ui

/** The document pane: a PDF page view or a plain-text view, both able to highlight one sentence. */
interface HighlightPane {
    /** Highlights words first..last (a sentence); first = -1 clears. Optionally scrolls it into view. */
    fun setHighlight(first: Int, last: Int, scroll: Boolean)

    /** Called with a word index when the user taps a word. */
    var onWordTapped: ((Int) -> Unit)?
}
