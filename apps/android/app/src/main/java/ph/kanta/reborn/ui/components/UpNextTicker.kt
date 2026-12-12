package ph.kanta.reborn.ui.components

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import ph.kanta.reborn.core.ReservationQueue
import ph.kanta.reborn.ui.KantaLiquidGlass

/** Read-only queue hint. Native marquee owns scrolling; the controller owns the FIFO. */
class UpNextTicker(
    context: Context,
) : FrameLayout(context) {
    private companion object {
        const val MAX_ITEMS = 8

        fun bounded(
            value: String,
            max: Int,
        ): String {
            val clean = value.replace('\n', ' ').replace('\r', ' ')
            val count = clean.codePointCount(0, clean.length)
            val truncated = clean.substring(0, clean.offsetByCodePoints(0, max)) + "…"
            return if (count <= max) clean else truncated
        }
    }

    private val text: TextView
    private var visualActive = true
    private var style = "ticker"
    private var showCount = false

    init {
        tag = "kanta.stage.up-next"
        isClickable = false
        isFocusable = false
        val density = resources.displayMetrics.density
        background = KantaLiquidGlass.floatingPill(density)
        val hPad = Math.round(12 * density)
        val vPad = Math.round(3 * density)
        setPadding(hPad, vPad, hPad, vPad)
        val textView = TextView(context)
        textView.tag = "kanta.stage.up-next.text"
        textView.isSingleLine = true
        textView.ellipsize = TextUtils.TruncateAt.MARQUEE
        textView.marqueeRepeatLimit = -1
        textView.isFocusable = false
        textView.isClickable = false
        textView.gravity = Gravity.CENTER_VERTICAL
        textView.setTextColor(0xFFF3F6FF.toInt())
        textView.textSize = 14f
        val tvHPad = (12 * density).toInt()
        val tvVPad = (6 * density).toInt()
        textView.setPadding(tvHPad, tvVPad, tvHPad, tvVPad)
        addView(textView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        text = textView
        visibility = GONE
    }

    fun updateFromSnapshot(entries: List<ReservationQueue.Entry>) {
        val label = StringBuilder()
        for (i in 0 until minOf(MAX_ITEMS, entries.size)) {
            val entry = entries[i]
            label.append(if (i == 0) "Up next · " else "   •   ")
            label.append(i + 1).append(". ").append(bounded(entry.song.title, 60))
            if (entry.singer.isNotEmpty()) label.append(" — ").append(bounded(entry.singer, 30))
        }
        if (entries.size > MAX_ITEMS) {
            label.append("   •   +").append(entries.size - MAX_ITEMS).append(" more")
        }
        if (showCount && entries.isNotEmpty()) {
            label.append("   •   ").append(entries.size).append(" in queue")
        }
        val next = label.toString()
        // Clock/session publications must not reset the marquee or accessibility text.
        if (!TextUtils.equals(text.text.toString(), next)) text.text = next
        val target = if (entries.isEmpty()) GONE else VISIBLE
        if (visibility != target) visibility = target
        updateScrolling()
    }

    fun setVisualActive(active: Boolean) {
        visualActive = active
        updateScrolling()
    }

    fun setStyle(value: String?) {
        style = if (value.isNullOrEmpty()) "ticker" else value
        applyStyle()
        updateScrolling()
    }

    fun setShowCount(value: Boolean) {
        showCount = value
    }

    private fun applyStyle() {
        val isTicker = style == "ticker"
        text.ellipsize = if (isTicker) TextUtils.TruncateAt.MARQUEE else TextUtils.TruncateAt.END
        text.marqueeRepeatLimit = if (isTicker) -1 else 0
        when (style) {
            "card" -> {
                text.textSize = 18f
                text.gravity = Gravity.CENTER
            }
            "badge" -> {
                text.textSize = 12f
                text.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
            else -> {
                text.textSize = 14f
                text.gravity = Gravity.CENTER_VERTICAL
            }
        }
    }

    private fun updateScrolling() {
        val isTicker = style == "ticker"
        val selected =
            isTicker &&
                visualActive &&
                isAttachedToWindow() &&
                isShown &&
                windowVisibility == VISIBLE
        text.isSelected = selected
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateScrolling()
    }

    override fun onDetachedFromWindow() {
        text.isSelected = false
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(
        view: View,
        state: Int,
    ) {
        super.onVisibilityChanged(view, state)
        updateScrolling()
    }

    override fun onWindowVisibilityChanged(state: Int) {
        super.onWindowVisibilityChanged(state)
        updateScrolling()
    }
}
