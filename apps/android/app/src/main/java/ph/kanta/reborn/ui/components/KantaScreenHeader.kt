package ph.kanta.reborn.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View.OnClickListener
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import ph.kanta.reborn.R
import ph.kanta.reborn.ui.KantaTheme

/** Shared branded app bar for non-home destinations. */
@SuppressLint("ViewConstructor")
class KantaScreenHeader(
    context: Context,
    title: String,
    backDescription: String,
    backTag: String,
    onBack: OnClickListener,
) : LinearLayout(context) {
    private val density = context.resources.displayMetrics.density
    private val titleView: android.widget.TextView
    private val actions: LinearLayout

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(8))

        val back =
            ImageButton(context).apply {
                setImageResource(R.drawable.kanta_back_color)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setContentDescription(backDescription)
                setTag(backTag)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background =
                    StateListDrawable().apply {
                        addState(
                            intArrayOf(android.R.attr.state_pressed),
                            KantaTheme.backgroundDrawable(
                                KantaTheme.SURFACE,
                                16,
                                KantaTheme.PRIMARY_CYAN,
                                1,
                                density,
                            ),
                        )
                        addState(
                            intArrayOf(),
                            KantaTheme.backgroundDrawable(
                                KantaTheme.SURFACE_ELEVATED,
                                16,
                                KantaTheme.BORDER,
                                1,
                                density,
                            ),
                        )
                    }
                setOnClickListener(onBack)
            }
        addView(back, LayoutParams(dp(48), dp(48)))

        titleView =
            KantaTheme.titleText(context, title, 20f).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
        val titleParams =
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(12)
            }
        addView(titleView, titleParams)

        actions =
            LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
        addView(actions, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun setTitle(title: String) {
        titleView.text = title
    }

    fun addAction(
        label: String,
        tag: String,
        onClick: OnClickListener,
    ): Button {
        val action =
            Button(context).apply {
                text = label
                setTag(tag)
                isAllCaps = false
                textSize = 13f
                typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
                setTextColor(KantaTheme.PRIMARY_CYAN)
                minimumWidth = dp(64)
                minimumHeight = dp(40)
                setPadding(dp(12), 0, dp(12), 0)
                background =
                    KantaTheme.backgroundDrawable(
                        KantaTheme.SURFACE,
                        12,
                        KantaTheme.BORDER,
                        1,
                        density,
                    )
                setOnClickListener(onClick)
            }
        val params =
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(44)).apply {
                leftMargin = dp(8)
            }
        actions.addView(action, params)
        return action
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()
}
