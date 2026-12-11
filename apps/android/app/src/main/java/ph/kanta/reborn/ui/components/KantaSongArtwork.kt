package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class KantaSongArtwork
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var color: Int = 0xFF203459.toInt()
        private var radius = 12

        init {
            paint.style = Paint.Style.FILL
            paint.color = color
        }

        fun setColor(value: Int) {
            color = value
            paint.color = value
            invalidate()
        }

        fun setRadiusDp(radiusDp: Int) {
            radius = radiusDp
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width
            val h = height
            if (w <= 0 || h <= 0) return
            val density = resources.displayMetrics.density
            rect.set(0f, 0f, w.toFloat(), h.toFloat())
            val corner = radius * density
            canvas.drawRoundRect(rect, corner, corner, paint)
        }
    }
