package ph.kanta.reborn.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import ph.kanta.reborn.R
import ph.kanta.reborn.core.PartySounds
import ph.kanta.reborn.ui.KantaTheme

/**
 * Inline audio control panel for the Stage tab. Rendered as the bottom section of the
 * Stage view (never a dialog, sheet or separate window) while the search-row control
 * toggle is active, in place of the keypad and the transport buttons.
 *
 * Rows: party sound grid (2 x 4), mic/monitor/scoring toggles with status dots,
 * music + monitor volume sliders, and the pitch practice / voice coach / settings row.
 */
@android.annotation.SuppressLint("ViewConstructor") // Programmatic-only view; not inflated from XML.
class KantaAudioPanel(
    context: Context,
    private val listener: Listener,
) : ScrollView(context) {
    interface Listener {
        fun onPad(slot: Int)

        fun onMic()

        fun onMonitor()

        fun onScoring()

        fun onMusicVolume(progress: Int)

        fun onMonitorVolume(progress: Int)

        fun onPitchPractice()

        fun onVoiceCoach()

        fun onPitchSettings()
    }

    private val density = context.resources.displayMetrics.density
    private var micCell: LinearLayout? = null
    private var monitorCell: LinearLayout? = null
    private var scoringCell: LinearLayout? = null
    private var practiceCell: LinearLayout? = null
    private var coachCell: LinearLayout? = null
    private var musicSlider: SeekBar? = null
    private var monitorSlider: SeekBar? = null
    private var musicLabel: TextView? = null
    private var monitorLabel: TextView? = null
    private var musicSeeking = false
    private var monitorSeeking = false
    private var firstSliderAssigned = false

    init {
        setTag("kanta.stage.audio-panel")
        setBackgroundColor(Color.TRANSPARENT)
        // fillViewport keeps the card filling the slot in a tall (portrait) pane and
        // lets it scroll instead of clipping in a short landscape pane, so the
        // panel reads identically in both orientations.
        isFillViewport = true

        val inner = LinearLayout(context)
        inner.orientation = LinearLayout.VERTICAL
        val card = GradientDrawable()
        // Dark navy translucent card per the Stage blue design language.
        card.setColor(Color.argb(217, 10, 20, 35))
        card.cornerRadius = dp(16f).toFloat()
        card.setStroke(1, 0x2EFFFFFF)
        inner.background = card
        inner.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))

        inner.addView(soundRow(0, 4))
        inner.addView(soundRow(4, 8))
        inner.addView(toggleRow())
        inner.addView(sliderRow())
        inner.addView(actionRow())
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun dp(value: Float): Int = (value * density + 0.5f).toInt()

    private fun cellBackground(): GradientDrawable {
        val cell = GradientDrawable()
        cell.setColor(Color.argb(140, 15, 23, 42))
        cell.cornerRadius = dp(12f).toFloat()
        cell.setStroke(1, 0x2EFFFFFF)
        return cell
    }

    private fun soundRow(
        from: Int,
        to: Int,
    ): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        for (slot in from until to) {
            val button = TextView(context)
            button.text = PartySounds.TITLES[slot]
            button.setAllCaps(false)
            button.gravity = Gravity.CENTER
            button.setTextColor(KantaTheme.TEXT_PRIMARY)
            button.textSize = 12f
            button.maxLines = 1
            button.setEllipsize(android.text.TextUtils.TruncateAt.END)
            button.background = cellBackground()
            button.setPadding(dp(4f), 0, dp(4f), 0)
            button.setOnClickListener { if (it.isEnabled) listener.onPad(slot) }
            val params = LinearLayout.LayoutParams(0, dp(44f), 1f)
            params.setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
            row.addView(button, params)
        }
        return row
    }

    private fun toggleRow(): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        micCell =
            toggleCell(
                row,
                "kanta.stage.audio.mic",
                R.string.stage_mic,
                R.drawable.kanta_stage_action_mic,
            ) { listener.onMic() }
        monitorCell =
            toggleCell(
                row,
                "kanta.stage.audio.monitor",
                R.string.stage_monitor,
                R.drawable.kanta_stage_action_monitor,
            ) { listener.onMonitor() }
        scoringCell =
            toggleCell(
                row,
                "kanta.stage.audio.scoring",
                R.string.stage_scoring,
                R.drawable.kanta_stage_action_scoring,
            ) { listener.onScoring() }
        return row
    }

    private fun toggleCell(
        row: LinearLayout,
        tag: String,
        labelRes: Int,
        iconRes: Int,
        action: () -> Unit,
    ): LinearLayout {
        val cell = LinearLayout(context)
        cell.orientation = LinearLayout.HORIZONTAL
        cell.gravity = Gravity.CENTER_VERTICAL
        cell.background = cellBackground()
        cell.isClickable = true
        cell.isFocusable = true
        cell.setPadding(dp(9f), dp(8f), dp(8f), dp(8f))
        cell.setTag(tag)
        val icon = ImageView(context)
        val bounds = dp(18f)
        icon.setImageResource(iconRes)
        icon.contentDescription = null
        cell.addView(icon, LinearLayout.LayoutParams(bounds, bounds))
        val label = TextView(context)
        label.text = context.getString(labelRes)
        label.setTextColor(KantaTheme.TEXT_PRIMARY)
        label.textSize = 12f
        label.maxLines = 1
        label.setEllipsize(android.text.TextUtils.TruncateAt.END)
        val labelParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        labelParams.marginStart = dp(7f)
        cell.addView(label, labelParams)
        val dot = View(context)
        dot.layoutParams =
            LinearLayout.LayoutParams(dp(7f), dp(7f)).apply {
                marginStart = dp(6f)
            }
        dot.setBackgroundColor(KantaTheme.DANGER)
        dot.visibility = View.INVISIBLE
        cell.addView(dot)
        cell.setOnClickListener { if (cell.isEnabled) action() }
        val params = LinearLayout.LayoutParams(0, dp(50f), 1f)
        params.setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
        row.addView(cell, params)
        return cell
    }

    private fun sliderRow(): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        musicLabel =
            sliderCell(
                row,
                R.string.controls_intermission_volume,
                "kanta.stage.audio.music-volume",
            ) { progress ->
                listener.onMusicVolume(progress)
            }
        monitorLabel =
            sliderCell(
                row,
                R.string.controls_monitor_gain,
                "kanta.stage.audio.monitor-volume",
            ) { progress ->
                listener.onMonitorVolume(progress)
            }
        return row
    }

    private fun sliderCell(
        row: LinearLayout,
        labelRes: Int,
        tag: String,
        onProgress: (Int) -> Unit,
    ): TextView {
        val cell = LinearLayout(context)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.setTag(tag)
        val label = TextView(context)
        label.text = context.getString(labelRes)
        label.setTextColor(KantaTheme.TEXT_SECONDARY)
        label.textSize = 11f
        label.gravity = Gravity.CENTER
        cell.addView(label, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val slider = KantaTheme.adjustmentSlider(context)
        slider.max = 100
        slider.contentDescription = context.getString(labelRes)
        slider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar,
                    progress: Int,
                    fromUser: Boolean,
                ) {
                    if (fromUser) onProgress(progress)
                }

                override fun onStartTrackingTouch(bar: SeekBar) {
                    if (bar === musicSlider) {
                        musicSeeking = true
                    } else {
                        monitorSeeking = true
                    }
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    if (bar === musicSlider) {
                        musicSeeking = false
                    } else {
                        monitorSeeking = false
                    }
                }
            },
        )
        cell.addView(slider, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(40f)))
        if (!firstSliderAssigned) {
            musicSlider = slider
            firstSliderAssigned = true
        } else {
            monitorSlider = slider
        }
        val params = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        params.setMargins(dp(2f), dp(6f), dp(2f), dp(6f))
        row.addView(cell, params)
        return label
    }

    private fun actionRow(): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        practiceCell =
            actionCell(
                row,
                "kanta.stage.audio.pitch-practice",
                R.string.stage_pitch_practice,
                R.drawable.kanta_submenu_score,
            ) {
                listener.onPitchPractice()
            }
        coachCell =
            actionCell(
                row,
                "kanta.stage.audio.voice-coach",
                R.string.stage_voice_coach,
                R.drawable.kanta_stage_action_mic,
            ) {
                listener.onVoiceCoach()
            }
        actionCell(
            row,
            "kanta.stage.audio.pitch-settings",
            R.string.stage_pitch_settings,
            R.drawable.kanta_menu_gear,
        ) {
            listener.onPitchSettings()
        }
        return row
    }

    private fun actionCell(
        row: LinearLayout,
        tag: String,
        labelRes: Int,
        iconRes: Int,
        action: () -> Unit,
    ): LinearLayout {
        val cell = toggleCell(row, tag, labelRes, iconRes, action)
        // Row 5 cells carry status dots only for the practice features; the gear
        // action has no on/off state, so its dot stays hidden for good.
        return cell
    }

    /**
     * Syncs dots and slider positions with the live session. Called on the activity
     * tick while the panel is open, and right after any panel action. The seven
     * inputs mirror the session surface one-for-one; a wrapper type would add a
     * name for a value read once per tick.
     */
    @Suppress("LongParameterList")
    fun refresh(
        micOn: Boolean,
        monitorOn: Boolean,
        scoringOn: Boolean,
        practiceOn: Boolean,
        coachOn: Boolean,
        musicProgress: Int,
        monitorProgress: Int,
    ) {
        applyDot(micCell, micOn, R.string.stage_mic)
        applyDot(monitorCell, monitorOn, R.string.stage_monitor)
        applyDot(scoringCell, scoringOn, R.string.stage_scoring)
        applyDot(practiceCell, practiceOn, R.string.stage_pitch_practice)
        applyDot(coachCell, coachOn, R.string.stage_voice_coach)
        if (!musicSeeking) musicSlider?.progress = musicProgress
        if (!monitorSeeking) monitorSlider?.progress = monitorProgress
        musicLabel?.text = context.getString(R.string.controls_intermission_volume)
        monitorLabel?.text = context.getString(R.string.controls_monitor_gain)
    }

    private fun applyDot(
        cell: LinearLayout?,
        on: Boolean,
        labelRes: Int,
    ) {
        if (cell == null) return
        val dot = cell.getChildAt(cell.childCount - 1) as View
        dot.visibility = if (on) View.VISIBLE else View.INVISIBLE
        val label = context.getString(labelRes)
        cell.contentDescription =
            context.getString(
                R.string.stage_control_state,
                label,
                context.getString(if (on) R.string.stage_state_on else R.string.stage_state_off),
            )
    }
}
