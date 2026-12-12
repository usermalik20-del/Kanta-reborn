package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import ph.kanta.reborn.ui.KantaTheme

class KantaStepper
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : LinearLayout(context, attrs) {
        interface OnChangeListener {
            fun onDecrement()

            fun onIncrement()
        }

        private val density = context.resources.displayMetrics.density
        private val valueView = TextView(context)
        private var listener: OnChangeListener? = null
        private var currentValue = "0"

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            // Touch target >= 48dp per accessibility guidelines
            val buttonSize = (48 * density).toInt()
            val valueMargin = (12 * density).toInt()

            val decrement = KantaIconButton(context)
            decrement.text = "−"
            decrement.textSize = 20f
            decrement.setOnClickListener { listener?.onDecrement() }
            decrement.tag = "kanta.stepper.decrement"

            valueView.text = "0"
            valueView.textSize = 20f
            valueView.typeface = Typeface.create(null as Typeface?, Typeface.BOLD)
            valueView.setTextColor(KantaTheme.TEXT_PRIMARY)
            valueView.gravity = Gravity.CENTER
            val valueParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            valueParams.leftMargin = valueMargin
            valueParams.rightMargin = valueMargin
            valueView.layoutParams = valueParams

            val increment = KantaIconButton(context)
            increment.tag = "kanta.stepper.increment"
            increment.text = "+"
            increment.textSize = 20f
            increment.setOnClickListener { listener?.onIncrement() }

            addView(decrement, LayoutParams(buttonSize, buttonSize))
            addView(valueView)
            addView(increment, LayoutParams(buttonSize, buttonSize))
        }

        fun setValue(value: String) {
            currentValue = value
            valueView.text = value
        }

        fun getValue(): String = currentValue

        fun setOnChangeListener(listener: OnChangeListener?) {
            this.listener = listener
        }
    }
