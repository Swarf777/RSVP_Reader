package app.recitationreader.ui

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat

/**
 * Finds the sentence font. Merriweather is used when its file has been added to the project as
 * app/src/main/res/font/merriweather.ttf (see FONT.md); otherwise the system serif is used.
 */
object Fonts {
    class Result(val typeface: Typeface, val isMerriweather: Boolean)

    fun sentenceFont(ctx: Context): Result {
        val id = ctx.resources.getIdentifier("merriweather", "font", ctx.packageName)
        if (id != 0) {
            try {
                val tf = ResourcesCompat.getFont(ctx, id)
                if (tf != null) return Result(tf, true)
            } catch (e: Exception) {
                // fall through to the system serif
            }
        }
        return Result(Typeface.SERIF, false)
    }
}
