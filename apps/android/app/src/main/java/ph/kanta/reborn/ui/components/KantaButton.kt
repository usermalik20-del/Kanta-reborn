package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import ph.kanta.reborn.ui.KantaTheme

class KantaButton
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : Button(context, attrs) {
        enum class Variant {
            PRIMARY,
            SECONDARY,
            OUTLINE,
            TEXT,
        }

        init {
            applyStyle(Variant.PRIMARY)
        }

        fun applyStyle(variant: Variant) {
            val ctx = context
            val density = ctx.resources.displayMetrics.density
            val cyan = KantaTheme.PRIMARY_CYAN
            val blue = KantaTheme.PRIMARY_BLUE
            val surface = KantaTheme.SURFACE
            val surfaceElevated = KantaTheme.SURFACE_ELEVATED
            val border = KantaTheme.BORDER
            val textPrimary = KantaTheme.TEXT_PRIMARY
            val textSecondary = KantaTheme.TEXT_SECONDARY

            typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
            textSize = 14f
            gravity = Gravity.CENTER
            val padding = (16 * density).toInt()
            val vpad = (12 * density).toInt()
            setPadding(padding, vpad, padding, vpad)

            val normal: GradientDrawable
            val pressed: GradientDrawable
            val states = StateListDrawable()

            when (variant) {
                Variant.PRIMARY -> {
                    setTextColor(textPrimary)
                    val colors = intArrayOf(cyan, blue)
                    normal = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors)
                    normal.cornerRadius = 12 * density
                    pressed = KantaTheme.backgroundDrawable(blue, 12, cyan, 2, density)
                }
                Variant.SECONDARY -> {
                    setTextColor(textPrimary)
                    normal = KantaTheme.backgroundDrawable(surfaceElevated, 12, border, 1, density)
                    pressed = KantaTheme.backgroundDrawable(surface, 12, cyan, 1, density)
                }
                Variant.OUTLINE -> {
                    setTextColor(cyan)
                    normal = KantaTheme.backgroundDrawable(surfaceElevated, 12, cyan, 1, density)
                    pressed = KantaTheme.backgroundDrawable(cyan, 12, blue, 1, density)
                }
                Variant.TEXT -> {
                    setTextColor(textSecondary)
                    normal = KantaTheme.backgroundDrawable(surfaceElevated, 0, 0, 0, density)
                    pressed = KantaTheme.backgroundDrawable(surface, 0, 0, 0, density)
                }
            }

            states.addState(intArrayOf(android.R.attr.state_pressed), pressed)
            states.addState(intArrayOf(), normal)
            background = states
        }

        fun setDisabled(disabled: Boolean) {
            isEnabled = !disabled
            alpha = if (disabled) 0.45f else 1f
        }
    }
