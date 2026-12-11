package ph.kanta.reborn.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.StateListDrawable
import android.widget.ImageButton
import ph.kanta.reborn.ui.KantaTheme

// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.

/** Accessible image action with the shared KANTA surface and pressed states. */
@SuppressLint("ViewConstructor")
class KantaImageButton(
    context: Context,
    iconResource: Int,
    description: String,
    prominent: Boolean,
) : ImageButton(context) {
    private val density = context.resources.displayMetrics.density

    init {
        scaleType = ScaleType.CENTER_INSIDE
        setIcon(iconResource, description)
        val padding = dp(if (prominent) 20 else 10)
        setPadding(padding, padding, padding, padding)

        val stroke = if (prominent) 2 else 1
        val pressed =
            KantaTheme.backgroundDrawable(
                KantaTheme.SURFACE,
                9999,
                KantaTheme.PRIMARY_CYAN,
                stroke,
                density,
            )
        val normalBorder = if (prominent) KantaTheme.PRIMARY_CYAN else KantaTheme.BORDER
        val normal =
            KantaTheme.backgroundDrawable(
                KantaTheme.SURFACE_ELEVATED,
                9999,
                normalBorder,
                stroke,
                density,
            )
        val backgrounds = StateListDrawable()
        backgrounds.addState(intArrayOf(android.R.attr.state_pressed), pressed)
        backgrounds.addState(intArrayOf(), normal)
        background = backgrounds
    }

    fun setIcon(
        iconResource: Int,
        description: String,
    ) {
        setImageResource(iconResource)
        contentDescription = description
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.45f
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()
}
