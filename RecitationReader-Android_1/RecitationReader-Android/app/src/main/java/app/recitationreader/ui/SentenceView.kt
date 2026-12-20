package app.recitationreader.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import app.recitationreader.logic.LineBreaker

/**
 * Shows the sentence being read, centred, on sepia paper. The font size is the largest that lets the whole
 * sentence fit, and the lines are broken by [LineBreaker].
 */
class SentenceView(context: Context, private val face: Typeface) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = face
        color = Theme.INK
    }
    private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(face, Typeface.ITALIC)
        color = Theme.MUTED
    }

    var sentence: String = ""
        set(value) {
            field = value
            laid = false
            contentDescription = value
            invalidate()
        }

    /** Text shown (muted, italic) when there is no sentence yet. */
    var emptyNote: String = ""
        set(value) {
            field = value
            invalidate()
        }

    private var laid = false
    private var lines: List<String> = emptyList()
    private var laidSize = 0f

    /** The lines of the current layout (for tests and debugging). */
    fun currentLines(): List<String> = lines

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        laid = false
    }

    private fun layoutText() {
        val w = width.toFloat()
        val h = height.toFloat()
        val sp = resources.displayMetrics.density * resources.configuration.fontScale
        val side = maxOf(16 * resources.displayMetrics.density, w * 0.07f)
        val vert = maxOf(12 * resources.displayMetrics.density, h * 0.08f)
        val maxW = (w - 2 * side).toDouble()
        val maxH = h - 2 * vert
        val words = sentence.split(" ").filter { it.isNotEmpty() }
        val maxSize = minOf(40 * sp, maxOf(20 * sp, w / 11f))
        val minSize = 14 * sp
        var size = maxSize
        while (true) {
            paint.textSize = size
            val widths = DoubleArray(words.size) { paint.measureText(words[it]).toDouble() }
            val widest = widths.maxOrNull() ?: 0.0
            val atMin = size <= minSize + 0.01f
            if (widest <= maxW || atMin) {
                val space = paint.measureText(" ").toDouble()
                val ls = LineBreaker.balance(words, widths, space, maxW)
                if (ls.size * size * 1.45f <= maxH || atMin) {
                    lines = ls
                    laidSize = size
                    break
                }
            }
            if (atMin) break
            size = maxOf(minSize, size - sp)
        }
        laid = true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Theme.PAPER)
        val w = width.toFloat()
        val h = height.toFloat()
        if (sentence.isEmpty()) {
            lines = emptyList()
            if (emptyNote.isNotEmpty()) {
                val sp = resources.displayMetrics.density * resources.configuration.fontScale
                notePaint.textSize = 16 * sp
                val parts = emptyNote.split("\n")
                val lineH = notePaint.fontSpacing * 1.3f
                var y = (h - parts.size * lineH) / 2f - notePaint.fontMetrics.ascent
                for (p in parts) {
                    canvas.drawText(p, (w - notePaint.measureText(p)) / 2f, y, notePaint)
                    y += lineH
                }
            }
            return
        }
        if (!laid) layoutText()
        paint.textSize = laidSize
        val fm = paint.fontMetrics
        val lineH = laidSize * 1.45f
        val top = (h - lines.size * lineH) / 2f
        for (i in lines.indices) {
            val ln = lines[i]
            val lw = paint.measureText(ln)
            val baseline = top + i * lineH + (lineH - (fm.descent - fm.ascent)) / 2f - fm.ascent
            canvas.drawText(ln, (w - lw) / 2f, baseline, paint)
        }
    }
}
