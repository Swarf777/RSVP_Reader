package app.recitationreader.io

import android.content.Context
import app.recitationreader.logic.PdfDoc
import app.recitationreader.logic.PdfWord
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.IOException

/**
 * Reads every word of a PDF with its page and bounding box using PDFBox for Android. Page rendering is done
 * separately by PdfPagesView with the platform's PdfRenderer.
 */
object PdfReader {
    private var inited = false

    @Synchronized
    private fun ensureInit(ctx: Context) {
        if (!inited) {
            PDFBoxResourceLoader.init(ctx.applicationContext)
            inited = true
        }
    }

    fun read(ctx: Context, file: File, progress: ((Int, Int) -> Unit)? = null): PdfDoc {
        ensureInit(ctx)
        val doc = try {
            PDDocument.load(file)
        } catch (e: Exception) {
            throw IOException("This PDF could not be read (it may be encrypted or damaged).", e)
        }
        doc.use { d ->
            val n = d.numberOfPages
            val pw = FloatArray(n)
            val ph = FloatArray(n)
            for (p in 0 until n) {
                val page = d.getPage(p)
                val box = page.cropBox ?: page.mediaBox
                val rot = ((page.rotation % 360) + 360) % 360
                if (rot == 90 || rot == 270) {
                    pw[p] = box.height
                    ph[p] = box.width
                } else {
                    pw[p] = box.width
                    ph[p] = box.height
                }
            }
            val stripper = WordStripper(progress, n)
            stripper.getText(d)
            if (stripper.words.isEmpty()) {
                throw IOException("This PDF has no text layer (it may be a scan), so there is nothing to read aloud.")
            }
            return PdfDoc.build(stripper.words, pw, ph)
        }
    }

    /** PDFBox calls writeString once per word, with the glyph positions that make it up. */
    private class WordStripper(private val progress: ((Int, Int) -> Unit)?, private val pages: Int) : PDFTextStripper() {
        val words = ArrayList<PdfWord>()
        private var lastPage = -1

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (text == null || textPositions == null || textPositions.isEmpty()) return
            val page = currentPageNo - 1
            if (page != lastPage) {
                lastPage = page
                progress?.invoke(page + 1, pages)
            }
            var x0 = Float.MAX_VALUE
            var y0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE
            for (tp in textPositions) {
                val gx0 = tp.xDirAdj
                val gx1 = gx0 + tp.widthDirAdj
                val gy1 = tp.yDirAdj // baseline
                val gy0 = gy1 - tp.heightDir
                x0 = minOf(x0, gx0)
                x1 = maxOf(x1, gx1)
                y0 = minOf(y0, gy0)
                y1 = maxOf(y1, gy1)
            }
            y1 += (y1 - y0) * 0.2f // room for descenders
            for (piece in text.trim().split(Regex("\\s+"))) {
                if (piece.isNotEmpty()) words.add(PdfWord(piece, page, x0, y0, x1, y1))
            }
        }
    }
}
