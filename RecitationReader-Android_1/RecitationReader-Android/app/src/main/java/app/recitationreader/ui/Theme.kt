package app.recitationreader.ui

import android.graphics.Color

/** Colours shared by the sentence display, the PDF pages and the text view. */
object Theme {
    /** Light sepia, like old paper. Used for the sentence display and (multiplied in) for PDF pages. */
    val PAPER: Int = 0xFFF2E8CF.toInt()
    /** Slightly darker sepia for the app chrome around the paper. */
    val CHROME: Int = 0xFFE3D6B4.toInt()
    /** Ocean blue text. */
    val INK: Int = 0xFF0B5D8F.toInt()
    /** Muted text for hints and empty states. */
    val MUTED: Int = 0xFF6F6648.toInt()
    /** Body text colour in the plain-text document view. */
    val BODY: Int = 0xFF2B2417.toInt()
    /** Sky blue used for the sentence highlight (translucent when painted over the document). */
    val SKY: Int = 0xFF38ACF0.toInt()
    val SKY_FILL: Int = Color.argb(95, 56, 172, 240)
    val SKY_EDGE: Int = Color.argb(170, 56, 172, 240)
}
