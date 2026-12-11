package ph.kanta.reborn.ui.components

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.LinearLayout
import ph.kanta.reborn.ui.KantaTheme

class KantaCard
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : FrameLayout(context, attrs) {
        init {
            val density = context.resources.displayMetrics.density
            val surfaceElevated = KantaTheme.SURFACE_ELEVATED
            val border = KantaTheme.BORDER
            background = KantaTheme.backgroundDrawable(surfaceElevated, 16, border, 1, density)
            val padding = (16 * density).toInt()
            setPadding(padding, padding, padding, padding)
            clipToOutline = false
        }

        fun setContent(content: LinearLayout) {
            removeAllViews()
            addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }
