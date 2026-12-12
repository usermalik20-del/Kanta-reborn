package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import ph.kanta.reborn.ui.KantaTheme

class KantaIconButton
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : Button(context, attrs) {
        init {
            applyStyle()
        }

        fun applyStyle() {
            val context = context
            val density = context.resources.displayMetrics.density
            val surface = KantaTheme.SURFACE
            val surfaceElevated = KantaTheme.SURFACE_ELEVATED
            val border = KantaTheme.BORDER
            val textPrimary = KantaTheme.TEXT_PRIMARY
            val cyan = KantaTheme.PRIMARY_CYAN
            typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
            textSize = 16f
            gravity = Gravity.CENTER
            val normal = KantaTheme.backgroundDrawable(surfaceElevated, 9999, border, 1, density)
            val pressed = KantaTheme.backgroundDrawable(surface, 9999, cyan, 1, density)
            val states = StateListDrawable()
            states.addState(intArrayOf(android.R.attr.state_pressed), pressed)
            states.addState(intArrayOf(), normal)
            background = states
            setTextColor(textPrimary)
            setPadding(0, 0, 0, 0)
        }

        fun setActive(active: Boolean) {
            setTextColor(if (active) KantaTheme.PRIMARY_CYAN else KantaTheme.TEXT_PRIMARY)
        }

        fun setDisabled(disabled: Boolean) {
            isEnabled = !disabled
            alpha = if (disabled) 0.45f else 1f
        }
    }
