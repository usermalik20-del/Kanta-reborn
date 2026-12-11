package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ph.kanta.reborn.R
import ph.kanta.reborn.ui.KantaTheme

class KantaSearchBar
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : LinearLayout(context, attrs) {
        private val input = EditText(context)
        private val density = context.resources.displayMetrics.density

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            val iconView = ImageView(context)
            iconView.setImageResource(R.drawable.kanta_search_color)
            iconView.contentDescription = "Search"
            val iconSize = (24 * density).toInt()
            val iconParams = LayoutParams(iconSize, iconSize)
            iconParams.gravity = Gravity.CENTER_VERTICAL
            addView(iconView, iconParams)

            input.isSingleLine = true
            input.imeOptions = EditorInfo.IME_ACTION_SEARCH
            input.setTextColor(KantaTheme.TEXT_PRIMARY)
            input.setHintTextColor(KantaTheme.TEXT_MUTED)
            input.hint = "Search songs, artists, or enter code"
            input.textSize = 16f
            input.typeface = Typeface.create(null as Typeface?, Typeface.NORMAL)
            val inputParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            inputParams.weight = 1f
            inputParams.leftMargin = (8 * density).toInt()
            addView(input, inputParams)

            val normal =
                KantaTheme.backgroundDrawable(
                    KantaTheme.SURFACE_ELEVATED,
                    10,
                    KantaTheme.BORDER,
                    1,
                    density,
                )
            val focused =
                KantaTheme.backgroundDrawable(
                    KantaTheme.SURFACE,
                    10,
                    KantaTheme.PRIMARY_CYAN,
                    1,
                    density,
                )
            val states = StateListDrawable()
            states.addState(intArrayOf(android.R.attr.state_focused), focused)
            states.addState(intArrayOf(), normal)
            background = states
            val hPadding = (14 * density).toInt()
            val vPadding = (12 * density).toInt()
            setPadding(hPadding, vPadding, hPadding, vPadding)
        }

        fun getText(): String = input.text.toString()

        fun setHint(hint: String?) {
            input.hint = hint
        }

        override fun setEnabled(enabled: Boolean) {
            input.isEnabled = enabled
            alpha = if (enabled) 1f else 0.45f
        }

        fun requestFocusInput() {
            input.requestFocus()
        }

        fun addTextChangedListener(watcher: TextWatcher) {
            input.addTextChangedListener(watcher)
        }

        fun setOnEditorActionListener(listener: TextView.OnEditorActionListener?) {
            input.setOnEditorActionListener(listener)
        }

        fun getEditText(): EditText = input

        /** Keeps text entry focusable while preventing the system IME from covering the UI. */
        fun setEmbeddedKeyboardMode(enabled: Boolean) {
            input.showSoftInputOnFocus = !enabled
        }
    }
