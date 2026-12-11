package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class KantaProgressBar
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var trackColor: Int = 0xFF203459.toInt()
        private var progressStart: Int = 0xFF29D9FF.toInt()
        private var progressEnd: Int = 0xFF2589FF.toInt()
        private var progress = 0f

        init {
            trackPaint.style = Paint.Style.FILL
            trackPaint.color = trackColor
            progressPaint.style = Paint.Style.FILL
        }

        fun getProgress(): Float = progress

        fun setProgress(p: Float) {
            progress = p.coerceIn(0f, 1f)
            invalidate()
        }

        fun setTrackColor(color: Int) {
            trackColor = color
            trackPaint.color = color
            invalidate()
        }

        fun setProgressColors(
            start: Int,
            end: Int,
        ) {
            progressStart = start
            progressEnd = end
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width
            val h = height
            if (w <= 0 || h <= 0) return
            val radius = (h / 2).toFloat()
            rect.set(0f, 0f, w.toFloat(), h.toFloat())
            canvas.drawRoundRect(rect, radius, radius, trackPaint)
            if (progress > 0f) {
                val fillW = (w * progress).toInt()
                rect.set(0f, 0f, fillW.toFloat(), h.toFloat())
                progressPaint.color = progressStart
                canvas.drawRoundRect(rect, radius, radius, progressPaint)
            }
        }
    }
