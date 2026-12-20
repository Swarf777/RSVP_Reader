package app.recitationreader.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.recitationreader.logic.PdfDoc
import app.recitationreader.logic.Seg
import java.io.File
import java.util.concurrent.Executors

/**
 * The original PDF pages (images, tables, columns, fonts) in a scrolling list. Pages are rendered on demand with
 * Android's PdfRenderer, optionally tinted to the sepia paper colour, and the current sentence is drawn on top
 * as translucent sky-blue boxes, one per line.
 */
class PdfPagesView(context: Context, file: File, private val doc: PdfDoc) : RecyclerView(context), HighlightPane {
    override var onWordTapped: ((Int) -> Unit)? = null

    /** Multiply the pages by the paper colour, so white becomes the same sepia as the sentence display. */
    var sepia: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                cache.evictAll()
                adapter?.notifyDataSetChanged()
            }
        }

    /** Whether the sentence highlight is drawn. */
    var highlightOn: Boolean = true
        set(value) {
            field = value
            refreshSegs()
        }

    private val main = Handler(Looper.getMainLooper())
    private val renderThread = Executors.newSingleThreadExecutor()
    private val fd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val lm = LinearLayoutManager(context)
    private var segs: List<Seg> = emptyList()
    private var closed = false

    private val cache = object : LruCache<Int, Bitmap>(
        maxOf(8 * 1024 * 1024L, minOf(Runtime.getRuntime().maxMemory() / 6, 96L * 1024 * 1024)).toInt()
    ) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    init {
        layoutManager = lm
        setBackgroundColor(if (sepia) Theme.PAPER else Color.WHITE)
        adapter = PageAdapter()
        setItemViewCacheSize(2)
    }

    // ---------------------------------------------------------------- highlight

    private var lastFirst = -1
    private var lastLast = -1

    override fun setHighlight(first: Int, last: Int, scroll: Boolean) {
        lastFirst = first
        lastLast = last
        refreshSegs()
        if (scroll && segs.isNotEmpty()) scrollToSegs()
    }

    private fun refreshSegs() {
        segs = if (highlightOn && lastFirst >= 0) doc.segments(lastFirst, lastLast) else emptyList()
        for (i in 0 until childCount) {
            val h = getChildViewHolder(getChildAt(i)) as? PageHolder ?: continue
            h.view.segs = segs.filter { it.page == h.view.page }
            h.view.invalidate()
        }
    }

    private fun scrollToSegs() {
        val first = segs[0]
        val pageView = lm.findViewByPosition(first.page) as? PageView
        val scale = (pageView?.width ?: width).toFloat() / doc.pageW[first.page]
        val segTop = first.y0 * scale
        if (pageView != null) {
            val y = pageView.top + segTop
            if (y > height * 0.08f && y + (first.y1 - first.y0) * scale < height * 0.8f) return // already comfortably visible
        }
        lm.scrollToPositionWithOffset(first.page, (height / 3f - segTop).toInt())
    }

    // ---------------------------------------------------------------- pages

    private inner class PageHolder(val view: PageView) : RecyclerView.ViewHolder(view)

    private inner class PageView(context: Context) : View(context) {
        var page = -1
        var bitmap: Bitmap? = null
        var segs: List<Seg> = emptyList()
        private val bmPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Theme.SKY_FILL }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Theme.SKY_EDGE
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * resources.displayMetrics.density
        }
        private val tap = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (page < 0) return false
                val scale = width.toFloat() / doc.pageW[page]
                onWordTapped?.invoke(doc.wordAt(page, (e.x / scale).toDouble(), (e.y / scale).toDouble()))
                return true
            }
        })

        init {
            setOnTouchListener { _, ev -> tap.onTouchEvent(ev) }
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val w = MeasureSpec.getSize(widthSpec)
            val ratio = if (page >= 0) doc.pageH[page] / doc.pageW[page] else 1.3f
            setMeasuredDimension(w, (w * ratio).toInt())
        }

        override fun onDraw(canvas: Canvas) {
            val bm = bitmap
            if (bm != null && !bm.isRecycled) {
                canvas.drawBitmap(bm, null, Rect(0, 0, width, height), bmPaint)
            } else {
                canvas.drawColor(if (sepia) Theme.PAPER else Color.WHITE)
            }
            if (page < 0 || segs.isEmpty()) return
            val scale = width.toFloat() / doc.pageW[page]
            val pad = 2f * resources.displayMetrics.density
            val r = 3f * resources.displayMetrics.density
            for (s in segs) {
                val rect = RectF(s.x0 * scale - pad, s.y0 * scale - pad, s.x1 * scale + pad, s.y1 * scale + pad)
                canvas.drawRoundRect(rect, r, r, fill)
                canvas.drawRoundRect(rect, r, r, edge)
            }
        }
    }

    private inner class PageAdapter : RecyclerView.Adapter<PageHolder>() {
        override fun getItemCount(): Int = doc.pageCount

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val v = PageView(parent.context)
            val gap = (6 * resources.displayMetrics.density).toInt()
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
                it.bottomMargin = gap
            }
            return PageHolder(v)
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            val v = holder.view
            v.page = position
            v.segs = segs.filter { it.page == position }
            v.bitmap = cache.get(position)
            v.requestLayout()
            v.invalidate()
            if (v.bitmap == null) requestRender(position, holder)
        }
    }

    private fun requestRender(page: Int, holder: PageHolder) {
        val w = if (width > 0) width else resources.displayMetrics.widthPixels
        renderThread.execute {
            if (closed) return@execute
            val bm = try {
                synchronized(renderer) {
                    if (closed) return@execute
                    renderer.openPage(page).use { p ->
                        val h = (w.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        b.eraseColor(Color.WHITE) // PdfRenderer needs an opaque white page to draw on
                        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        if (sepia) {
                            Canvas(b).drawColor(Theme.PAPER, PorterDuff.Mode.MULTIPLY)
                        }
                        b
                    }
                }
            } catch (e: Exception) {
                null
            }
            if (bm != null) {
                main.post {
                    if (closed) return@post
                    cache.put(page, bm)
                    if (holder.bindingAdapterPosition == page) {
                        holder.view.bitmap = bm
                        holder.view.invalidate()
                    }
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw) {
            cache.evictAll()
            adapter?.notifyDataSetChanged()
        }
    }

    /** Releases the renderer; call when the document is closed. */
    fun close() {
        if (closed) return
        closed = true
        renderThread.shutdown()
        synchronized(renderer) {
            try {
                renderer.close()
                fd.close()
            } catch (e: Exception) {
                // already closed
            }
        }
        cache.evictAll()
    }
}
