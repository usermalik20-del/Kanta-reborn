package ph.kanta.reborn.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import ph.kanta.reborn.R
import ph.kanta.reborn.ui.KantaLiquidGlass
import ph.kanta.reborn.ui.KantaTheme
import java.util.function.Consumer
import java.util.function.IntConsumer

/** Persistent number row and QWERTY keyboard with KEY/TEM; never opens the system IME. */
@SuppressLint("ViewConstructor")
class InlineKeyboard(
    context: Context,
    private val listener: Listener,
) : LinearLayout(context) {
    interface Listener {
        fun onText(value: String)

        fun onBackspace()

        fun onSubmit()

        fun onKeyStep(amount: Int)

        fun onTempoStep(amount: Int)
    }

    private companion object {
        const val ROW_HEIGHT_DP = 48
        const val ACTION_ROW_HEIGHT_DP = 36
        const val COMPACT_ROW_HEIGHT_DP = 38
        const val KEY_GAP_DP = 2
    }

    private enum class Tone(
        topColor: Long,
        bottomColor: Long,
        rimColor: Long,
        inkColor: Long = KantaTheme.TEXT_PRIMARY.toLong(),
    ) {
        RED(0xFFF83D66, 0xFFA10520, 0xFFFF7088, 0xFFFF93A5),
        ORANGE(0xFFFFA321, 0xFFD74700, 0xFFFFBA4A, 0xFFFFC079),
        YELLOW(0xFFFFED50, 0xFFBD9400, 0xFFFFEF7B, 0xFFFFEAA3),
        GREEN(0xFF44AD4A, 0xFF00511D, 0xFF68C771, 0xFF91DE79),
        CYAN(0xFF18BDF5, 0xFF0064B3, 0xFF58D0F5, 0xFF9DEAFF),
        VIOLET(0xFF8C3FBB, 0xFF44086B, 0xFFAC67DA, 0xFFE3A4FF),
        RED_ORANGE(0xFFFF743E, 0xFFAF1909, 0xFFFF9367, 0xFFFFB38B),
        AMBER(0xFFFFCB41, 0xFFAC6D00, 0xFFFFD86C, 0xFFFFE4A3),
        LIME(0xFF9CD440, 0xFF407404, 0xFFB0E36A, 0xFFC7F482),
        TEAL(0xFF278BA2, 0xFF033D56, 0xFF50ABC0, 0xFF8AD6E5),
        LETTER_TEAL(0xFF105C63, 0xFF043C45, 0xFF46A9AE),
        LETTER_VIOLET(0xFF503285, 0xFF35225E, 0xFF9463C7),
        LETTER_MAGENTA(0xFF67156C, 0xFF47094D, 0xFFB456B1),
        ACTION_BLUE(0xFF22274F, 0xFF171539, 0xFF67BDDF),
        ACTION_VIOLET(0xFF28234E, 0xFF181235, 0xFF9361D1),
        SPACE(0xFF221F4E, 0xFF171539, 0xFF67BDDF),
        DELETE(0xFF261F48, 0xFF171534, 0xFFBC55B1),
        ;

        val top: Int = topColor.toInt()
        val bottom: Int = bottomColor.toInt()
        val rim: Int = rimColor.toInt()
        val ink: Int = inkColor.toInt()
    }

    private val density = resources.displayMetrics.density
    private val rows = mutableListOf<LinearLayout>()
    private val digitRows = mutableListOf<LinearLayout>()
    private val letterRows = mutableListOf<LinearLayout>()
    private var spaceKey: Button? = null
    private var numbersMode = false
    private var compact = false
    private var stretched = false
    private var keyFeedback: Consumer<String> = Consumer { }

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        val hPadding = dp(5f)
        val vPadding = dp(6f)
        setPadding(hPadding, vPadding, hPadding, vPadding)

        // The reference repeats 4; use five equal columns and one button per digit.
        digits(
            digitRow(),
            "12345",
            listener,
            Tone.RED,
            Tone.ORANGE,
            Tone.YELLOW,
            Tone.GREEN,
            Tone.CYAN,
        )
        digits(
            digitRow(),
            "67890",
            listener,
            Tone.VIOLET,
            Tone.RED_ORANGE,
            Tone.AMBER,
            Tone.LIME,
            Tone.TEAL,
        )

        letters(letterRow(), "qwertyuiop", 3, 3, listener)

        val middle = letterRow()
        space(middle, 0.5f)
        letters(middle, "asdfghjkl", 3, 2, listener)
        space(middle, 0.5f)

        val lower = letterRow()
        space(lower, 1f)
        letters(lower, "zxcvbnm", 2, 3, listener)
        addKey(
            lower,
            context.getString(R.string.keyboard_delete_short),
            context.getString(R.string.keyboard_delete),
            "delete",
            2f,
            Tone.DELETE,
            14,
            0,
        ) {
            keyFeedback.accept("delete")
            listener.onBackspace()
        }

        // Bottom row: − + KEY | Space | TEM − +, without an oversized center key.
        val actions = row()
        val actionParams = actions.layoutParams as LayoutParams
        actionParams.height = dp(ACTION_ROW_HEIGHT_DP.toFloat())
        addAdjustments(
            actions,
            R.string.stage_key_short,
            "key",
            true,
            R.string.stage_key_lower,
            R.string.stage_key_raise,
            listener::onKeyStep,
        )
        val spaceLabel = context.getString(R.string.keyboard_space)
        // Space doubles as backspace in number mode, where a space would be noise.
        addKey(
            actions,
            spaceLabel,
            spaceLabel,
            "space",
            1.6f,
            Tone.SPACE,
            14,
            0,
        ) {
            if (numbersMode) {
                keyFeedback.accept("delete")
                listener.onBackspace()
            } else {
                listener.onText(" ")
            }
        }
        spaceKey = actions.findViewWithTag("kanta.keyboard.space") as Button
        addAdjustments(
            actions,
            R.string.stage_tempo_short,
            "tempo",
            false,
            R.string.stage_tempo_slower,
            R.string.stage_tempo_faster,
            listener::onTempoStep,
        )
    }

    fun setKeyFeedback(feedback: Consumer<String>) {
        keyFeedback = feedback
    }

    /** Fills spare height by growing the rows instead of leaving a band below the keys. */
    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (stretched) return
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        if (mode == MeasureSpec.UNSPECIFIED) return
        val natural = measuredHeight
        // The keyboard keeps the full key set's footprint (capped by the parent).
        // In a mode where rows are hidden, the visible rows stretch to fill it,
        // so toggling 123/ABC never collapses the keypad or leaves dead space.
        val rowHeight = if (compact) COMPACT_ROW_HEIGHT_DP else ROW_HEIGHT_DP
        val full = rows.size * dp(rowHeight.toFloat()) + paddingTop + paddingBottom
        val size = MeasureSpec.getSize(heightMeasureSpec)
        val target = if (mode == MeasureSpec.EXACTLY) size else minOf(size, maxOf(full, natural))
        val spare = target - natural
        var rowCount = 0
        for (index in 0 until childCount) {
            if (getChildAt(index).isVisible) rowCount++
        }
        if (spare < dp(12f) || rowCount == 0) return
        val grow = spare / rowCount
        for (index in 0 until childCount) {
            val row = getChildAt(index) as LinearLayout
            if (row.visibility != VISIBLE) continue
            val params = row.layoutParams as LayoutParams
            params.height += grow
            row.measure(
                MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(params.height, MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(measuredWidth, target)
        stretched = true
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        // A real resize invalidates the previous stretch so the rows can grow again.
        if (oldh > 0 && h != oldh) stretched = false
    }

    fun setCompact(compact: Boolean) {
        this.compact = compact
        val rowHeight = if (compact) COMPACT_ROW_HEIGHT_DP else ROW_HEIGHT_DP
        for (row in rows) {
            val params = row.layoutParams as LayoutParams
            params.height = dp(rowHeight.toFloat())
        }
        val delete = findViewWithTag("kanta.keyboard.delete") as Button?
        if (delete != null) {
            if (compact) {
                // The compact row is too short for the DEL glyph to stay legible; the icon carries
                // the meaning visually while the content description keeps the spoken label.
                delete.text = ""
                delete.foreground = context.getDrawable(R.drawable.kanta_menu_back)
                delete.foregroundGravity = Gravity.CENTER
            } else {
                delete.text = context.getString(R.string.keyboard_delete_short)
                delete.foreground = null
            }
        }
        stretched = false
        requestLayout()
    }

    private fun dp(value: Float): Int = Math.round(value * density)

    private fun row(): LinearLayout {
        val row = LinearLayout(context)
        row.isBaselineAligned = false
        addView(row, LayoutParams(-1, dp(ROW_HEIGHT_DP.toFloat()), 1f))
        rows.add(row)
        return row
    }

    private fun digitRow(): LinearLayout {
        val row = row()
        digitRows.add(row)
        return row
    }

    private fun letterRow(): LinearLayout {
        val row = row()
        letterRows.add(row)
        return row
    }

    /**
     * Numbers mode keeps only the number pad (plus the Space/KEY/TEMPO row, where
     * Space becomes backspace); letters mode keeps the full QWERTY without the pad.
     * Hiding half the rows is what gives each key its size back.
     */
    fun setKeyMode(numbers: Boolean) {
        numbersMode = numbers
        for (digit in digitRows) {
            digit.visibility = if (numbers) VISIBLE else GONE
        }
        for (letters in letterRows) {
            letters.visibility = if (numbers) GONE else VISIBLE
        }
        val space = spaceKey
        if (space != null) {
            val spaceHint = if (numbers) R.string.keyboard_delete_short else R.string.keyboard_space
            val spaceLabel = if (numbers) R.string.keyboard_delete else R.string.keyboard_space
            space.text = context.getString(spaceHint)
            space.contentDescription = context.getString(spaceLabel)
        }
        // Back to natural first, then onMeasure stretches the visible set.
        val rowHeight = if (compact) COMPACT_ROW_HEIGHT_DP else ROW_HEIGHT_DP
        for (row in rows) {
            val params = row.layoutParams as LayoutParams
            params.height = dp(rowHeight.toFloat())
        }
        stretched = false
        requestLayout()
    }

    // Signature kept 1:1 with the Java original (title/tag/labelLast/lower/raise/change).
    @Suppress("LongParameterList")
    private fun addAdjustments(
        row: LinearLayout,
        title: Int,
        tag: String,
        labelLast: Boolean,
        lower: Int,
        raise: Int,
        change: IntConsumer,
    ) {
        val label = TextView(context)
        label.text = context.getString(title)
        fitLabel(label, 12)
        val labelParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 0.8f)
        if (!labelLast) row.addView(label, labelParams)
        val lowerTone = if (labelLast) Tone.ACTION_BLUE else Tone.ACTION_VIOLET
        addKey(
            row,
            "−",
            context.getString(lower),
            "$tag.down",
            1f,
            lowerTone,
            19,
            0,
        ) {
            change.accept(-1)
        }
        addKey(row, "+", context.getString(raise), "$tag.up", 1f, Tone.ACTION_VIOLET, 19, 0) {
            change.accept(1)
        }
        if (labelLast) row.addView(label, labelParams)
    }

    private fun space(
        row: LinearLayout,
        weight: Float,
    ) {
        row.addView(View(context), LayoutParams(0, 0, weight))
    }

    private fun digits(
        row: LinearLayout,
        digits: String,
        listener: Listener,
        vararg tones: Tone,
    ) {
        for (i in digits.indices) {
            val value = digits[i].toString()
            val tone = tones[i]
            val caption = SpannableString(value)
            caption.setSpan(DigitOutline(tone.ink), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            addKey(
                row,
                caption,
                value,
                "digit.$value",
                1f,
                tone,
                37,
                0,
            ) {
                keyFeedback.accept(value)
                listener.onText(value)
            }
        }
    }

    private fun letters(
        row: LinearLayout,
        letters: String,
        tealCount: Int,
        violetCount: Int,
        listener: Listener,
    ) {
        for (i in letters.indices) {
            val value = letters[i].toString()
            val tone =
                when {
                    i < tealCount -> Tone.LETTER_TEAL
                    i < tealCount + violetCount -> Tone.LETTER_VIOLET
                    else -> Tone.LETTER_MAGENTA
                }
            addKey(row, value, value, "letter.$value", 1f, tone, 17, 0) { listener.onText(value) }
        }
    }

    private fun fitLabel(
        label: TextView,
        maxSp: Int,
    ) {
        label.maxLines = 1
        label.includeFontPadding = false
        label.gravity = Gravity.CENTER
        label.setTextColor(KantaTheme.TEXT_PRIMARY)
        label.setAutoSizeTextTypeUniformWithConfiguration(9, maxSp, 1, TypedValue.COMPLEX_UNIT_SP)
    }

    // Signature kept 1:1 with the Java original (label/description/tag/weight/tone/sizeSp/icon/click).
    @Suppress("LongParameterList")
    private fun addKey(
        row: LinearLayout,
        label: CharSequence,
        description: String,
        tag: String,
        weight: Float,
        tone: Tone,
        sizeSp: Int,
        icon: Int,
        click: () -> Unit,
    ) {
        val key = Button(context)
        key.isAllCaps = false
        key.text = label
        key.contentDescription = description
        key.tag = "kanta.keyboard.$tag"
        key.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fitLabel(key, sizeSp)
        key.minWidth = 0
        key.minimumWidth = 0
        key.minHeight = 0
        key.minimumHeight = 0
        key.backgroundTintList = null
        key.stateListAnimator = null
        val actionTone =
            tone == Tone.ACTION_BLUE ||
                tone == Tone.ACTION_VIOLET ||
                tone == Tone.SPACE ||
                tone == Tone.DELETE
        key.background =
            if (actionTone) {
                KantaLiquidGlass.slimControlPill(density)
            } else {
                KantaLiquidGlass.jewelKeyTile(tone.top, tone.bottom, tone.rim, density)
            }
        key.setPadding(0, 0, 0, 0)
        if (icon != 0) {
            key.foreground = context.getDrawable(icon)
            key.foregroundGravity = Gravity.CENTER
        }
        key.setOnClickListener { click() }
        val params = LayoutParams(0, LayoutParams.MATCH_PARENT, weight)
        val gap = dp(KEY_GAP_DP.toFloat())
        params.setMargins(gap, gap, gap, gap)
        row.addView(key, params)
    }

    /** Outline the native digit text without replacing its label or clickable semantics. */
    private class DigitOutline(
        private val ink: Int,
    ) : ReplacementSpan() {
        private fun strokeWidth(paint: Paint): Float = paint.textSize * 0.085f

        override fun getSize(
            paint: Paint,
            text: CharSequence,
            start: Int,
            end: Int,
            metrics: Paint.FontMetricsInt?,
        ): Int {
            if (metrics != null) paint.getFontMetricsInt(metrics)
            val width = paint.measureText(text, start, end) + strokeWidth(paint)
            return kotlin.math.ceil(width).toInt()
        }

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val style = paint.style
            val width = paint.strokeWidth
            val color = paint.color
            val edge = strokeWidth(paint)
            paint.color = 0xFF141021.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = edge
            canvas.drawText(text, start, end, x + edge / 2f, y.toFloat(), paint)
            paint.color = ink
            paint.style = Paint.Style.FILL
            canvas.drawText(text, start, end, x + edge / 2f, y.toFloat(), paint)
            paint.style = style
            paint.strokeWidth = width
            paint.color = color
        }
    }
}
