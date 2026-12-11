package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import ph.kanta.reborn.ui.KantaTheme

class KantaTabSelector
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : LinearLayout(context, attrs) {
        interface OnTabSelectedListener {
            fun onTabSelected(
                index: Int,
                label: String,
            )
        }

        private val density = context.resources.displayMetrics.density
        private var listener: OnTabSelectedListener? = null
        private var selectedIndex = 0

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun setTabs(
            tabs: Array<String>,
            initiallySelected: Int,
            tabListener: OnTabSelectedListener?,
        ) {
            removeAllViews()
            selectedIndex = initiallySelected
            this.listener = tabListener
            for (i in tabs.indices) {
                val index = i
                val tab = TextView(context)
                tab.text = tabs[i]
                tab.textSize = 13f
                tab.typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
                tab.gravity = Gravity.CENTER
                val selected = i == initiallySelected
                applyStyle(tab, selected)
                val sidePadding = (8 * density).toInt()
                tab.setPadding(sidePadding, 0, sidePadding, 0)
                val params = LayoutParams(0, (42 * density).toInt(), 1f)
                val sideMargin = (3 * density).toInt()
                params.leftMargin = sideMargin
                params.rightMargin = sideMargin
                tab.layoutParams = params
                tab.contentDescription = tabs[i]
                tab.setOnClickListener {
                    selectedIndex = index
                    refresh()
                    tabListener?.onTabSelected(index, tabs[index])
                }
                addView(tab)
            }
        }

        private fun refresh() {
            for (i in 0 until childCount) {
                val tab = getChildAt(i) as TextView
                applyStyle(tab, i == selectedIndex)
            }
        }

        private fun applyStyle(
            tab: TextView,
            selected: Boolean,
        ) {
            val text = if (selected) KantaTheme.PRIMARY_CYAN else KantaTheme.TEXT_SECONDARY
            tab.setTextColor(text)
            val surface = if (selected) KantaTheme.SURFACE_ELEVATED else KantaTheme.BG_ELEVATED
            val border = if (selected) KantaTheme.PRIMARY_CYAN else KantaTheme.BORDER
            val normal = KantaTheme.backgroundDrawable(surface, 12, border, 1, density)
            val pressed =
                KantaTheme.backgroundDrawable(
                    KantaTheme.SURFACE_ELEVATED,
                    12,
                    KantaTheme.PRIMARY_CYAN,
                    1,
                    density,
                )
            val backgrounds = StateListDrawable()
            backgrounds.addState(intArrayOf(android.R.attr.state_pressed), pressed)
            backgrounds.addState(intArrayOf(), normal)
            tab.background = backgrounds
        }
    }
