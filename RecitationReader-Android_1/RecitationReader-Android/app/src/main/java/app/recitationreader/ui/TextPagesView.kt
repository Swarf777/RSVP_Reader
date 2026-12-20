package app.recitationreader.ui

import android.content.Context
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.recitationreader.logic.TextIndex

/** Plain text documents (docx, epub, txt, ...) as scrolling paragraphs with the current sentence highlighted. */
class TextPagesView(context: Context, private val index: TextIndex) : RecyclerView(context), HighlightPane {
    override var onWordTapped: ((Int) -> Unit)? = null

    private val text = index.text
    private val starts: IntArray
    private val ends: IntArray
    private var hlStart = -1
    private var hlEnd = -1
    private val lm = LinearLayoutManager(context)

    init {
        val s = ArrayList<Int>()
        val e = ArrayList<Int>()
        var p = 0
        while (p <= text.length) {
            var q = text.indexOf('\n', p)
            if (q < 0) q = text.length
            if (q > p) {
                s.add(p)
                e.add(q)
            }
            p = q + 1
        }
        starts = s.toIntArray()
        ends = e.toIntArray()
        layoutManager = lm
        setBackgroundColor(Theme.PAPER)
        adapter = Adapter()
    }

    private fun paragraphOf(offset: Int): Int {
        var lo = 0
        var hi = starts.size - 1
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (starts[mid] <= offset) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    override fun setHighlight(first: Int, last: Int, scroll: Boolean) {
        if (first < 0 || last < first || starts.isEmpty()) {
            hlStart = -1
            hlEnd = -1
        } else {
            hlStart = index.start[first]
            hlEnd = index.end[last]
        }
        adapter?.notifyDataSetChanged()
        if (scroll && hlStart >= 0) {
            val p = paragraphOf(hlStart)
            val firstVis = lm.findFirstCompletelyVisibleItemPosition()
            val lastVis = lm.findLastCompletelyVisibleItemPosition()
            val inside = firstVis in 0..p && p <= lastVis && p > firstVis // keep a little context above
            if (!inside) lm.scrollToPositionWithOffset(p, height / 4)
        }
    }

    private inner class Holder(val tv: TextView) : RecyclerView.ViewHolder(tv) {
        var lastX = 0f
        var lastY = 0f
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount(): Int = starts.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val tv = TextView(parent.context)
            tv.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            val pad = (16 * resources.displayMetrics.density).toInt()
            tv.setPadding(pad, pad / 2, pad, pad / 2)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            tv.setLineSpacing(0f, 1.25f)
            tv.setTextColor(Theme.BODY)
            tv.typeface = Typeface.SERIF
            val h = Holder(tv)
            tv.setOnTouchListener { _, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    h.lastX = ev.x
                    h.lastY = ev.y
                }
                false
            }
            tv.setOnClickListener {
                val pos = h.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    val off = starts[pos] + tv.getOffsetForPosition(h.lastX, h.lastY).coerceIn(0, ends[pos] - starts[pos])
                    onWordTapped?.invoke(index.wordAt(off))
                }
            }
            return h
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val s = starts[position]
            val e = ends[position]
            val para = SpannableString(text.substring(s, e))
            if (hlStart < e && hlEnd > s) {
                val a = maxOf(hlStart, s) - s
                val b = minOf(hlEnd, e) - s
                para.setSpan(BackgroundColorSpan(Theme.SKY_FILL), a, b, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            holder.tv.text = para
        }
    }
}
