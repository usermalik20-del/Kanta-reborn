package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import ph.kanta.reborn.R
import ph.kanta.reborn.ui.KantaTheme

class KantaSectionHeader
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : LinearLayout(context, attrs) {
        private val density = context.resources.displayMetrics.density
        private val label = TextView(context)

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (16 * density).toInt(),
                (12 * density).toInt(),
                (16 * density).toInt(),
                (4 * density).toInt(),
            )
            label.text = context.getString(R.string.label_section)
            label.textSize = 13f
            label.typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
            label.setTextColor(KantaTheme.TEXT_SECONDARY)
            label.isAllCaps = true
            label.letterSpacing = 0.08f
            addView(label)
        }

        fun setText(text: String) {
            label.text = text
        }

        fun setColor(color: Int) {
            label.setTextColor(color)
        }
    }
