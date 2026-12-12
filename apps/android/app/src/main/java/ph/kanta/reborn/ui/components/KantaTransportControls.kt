package ph.kanta.reborn.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import ph.kanta.reborn.R

// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
@SuppressLint("ViewConstructor")
class KantaTransportControls(
    context: Context,
    private val listener: Listener,
) : LinearLayout(context) {
    interface Listener {
        fun onShuffle()

        fun onPrevious()

        fun onPlayPause()

        fun onNext()

        fun onRepeat()
    }

    private val density = context.resources.displayMetrics.density
    private var playing = false
    private var shuffleEnabled = false
    private var previousEnabled = false
    private var nextEnabled = true
    private var repeatEnabled = false
    private val shuffleButton: KantaImageButton
    private val previousButton: KantaImageButton
    private val playButton: KantaImageButton
    private val nextButton: KantaImageButton
    private val repeatButton: KantaImageButton

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER

        val shuffle = KantaImageButton(context, R.drawable.kanta_shuffle_color, "Shuffle", false)
        shuffle.tag = "kanta.transport.shuffle"
        shuffle.setOnClickListener { listener.onShuffle() }
        val previous =
            KantaImageButton(context, R.drawable.kanta_previous_color, "Previous track", false)
        previous.tag = "kanta.transport.previous"
        previous.setOnClickListener { listener.onPrevious() }
        val play =
            KantaImageButton(
                context,
                if (playing) R.drawable.kanta_pause_color else R.drawable.kanta_play_color,
                if (playing) "Pause" else "Play",
                true,
            )
        play.tag = "kanta.transport.play-pause"
        play.setOnClickListener { listener.onPlayPause() }
        val next = KantaImageButton(context, R.drawable.kanta_next_color, "Next track", false)
        next.tag = "kanta.transport.next"
        next.setOnClickListener { listener.onNext() }
        val repeat = KantaImageButton(context, R.drawable.kanta_repeat_color, "Repeat", false)
        repeat.tag = "kanta.transport.repeat"
        repeat.setOnClickListener { listener.onRepeat() }

        shuffleButton = shuffle
        previousButton = previous
        playButton = play
        nextButton = next
        repeatButton = repeat
        shuffleButton.isEnabled = shuffleEnabled
        previousButton.isEnabled = previousEnabled
        nextButton.isEnabled = nextEnabled
        repeatButton.isEnabled = repeatEnabled

        // Fixed button widths: 48+48+72+48+48 = 264dp. Use weighted SPACE views between for responsive gaps.
        // Total min gap budget = 4dp * 4 spacers = 16dp. 264 + 16 = 280dp fits 320dp screens.
        val minGap = (4 * density).toInt()

        addView(shuffleButton, fixedParams(48))
        addView(space(minGap))
        addView(previousButton, fixedParams(48))
        addView(space(minGap))
        addView(playButton, fixedParams(72))
        addView(space(minGap))
        addView(nextButton, fixedParams(48))
        addView(space(minGap))
        addView(repeatButton, fixedParams(48))
    }

    private fun fixedParams(sizeDp: Int): LayoutParams {
        val size = (sizeDp * density).toInt()
        return LayoutParams(size, size)
    }

    private fun space(minGap: Int): View {
        val spacer = View(context)
        val lp = LayoutParams(minGap, 0, 1f)
        spacer.layoutParams = lp
        return spacer
    }

    fun setPlaying(isPlaying: Boolean) {
        if (playing == isPlaying) return
        playing = isPlaying
        playButton.setIcon(
            if (isPlaying) R.drawable.kanta_pause_color else R.drawable.kanta_play_color,
            if (isPlaying) "Pause" else "Play",
        )
    }

    fun setShuffleEnabled(enabled: Boolean) {
        shuffleEnabled = enabled
        shuffleButton.isEnabled = enabled
    }

    fun setPreviousEnabled(enabled: Boolean) {
        previousEnabled = enabled
        previousButton.isEnabled = enabled
    }

    fun setNextEnabled(enabled: Boolean) {
        nextEnabled = enabled
        nextButton.isEnabled = enabled
    }

    fun setRepeatEnabled(enabled: Boolean) {
        repeatEnabled = enabled
        repeatButton.isEnabled = enabled
    }
}
