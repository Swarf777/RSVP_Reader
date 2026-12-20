package app.recitationreader.io

/** Minimal HTML/XML to plain-text helper (regex based, no dependencies). */
object MarkupText {
    /** Tags that should become a line break when stripping HTML-like markup. */
    const val HTML_BLOCKS = "br|/p|/div|/h[1-6]|/li|/tr|/td|/th|/title|/section|/blockquote|/pre|mbp:pagebreak"

    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "mdash" to "—", "ndash" to "–", "hellip" to "…",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”"
    )
    private val ENTITY = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
    private val SKIPPED = Regex("(?is)<(script|style|head)\\b.*?</\\1\\s*>")
    private val COMMENT = Regex("(?s)<!--.*?-->")
    private val ANY_TAG = Regex("(?s)<[^>]*>")

    fun stripHtml(s: String): String = strip(s, HTML_BLOCKS)

    /**
     * Removes all tags, turning the tags matched by [blockTags] (a regex alternation of tag names,
     * with a leading '/' for closing tags) into newlines.
     */
    fun strip(input: String, blockTags: String): String {
        var s = SKIPPED.replace(input, " ")
        s = COMMENT.replace(s, " ")
        s = Regex("(?i)<\\s*(?:$blockTags)\\b[^>]*>").replace(s, "\n")
        s = ANY_TAG.replace(s, "")
        return decode(s)
    }

    fun decode(s: String): String {
        if (s.indexOf('&') < 0) return s
        return ENTITY.replace(s) { m ->
            val g = m.groupValues[1]
            val r: String? = try {
                when {
                    g.startsWith("#x") || g.startsWith("#X") -> String(Character.toChars(g.substring(2).toInt(16)))
                    g[0] == '#' -> String(Character.toChars(g.substring(1).toInt()))
                    else -> NAMED[g]
                }
            } catch (e: IllegalArgumentException) {
                null
            }
            r ?: m.value
        }
    }
}
