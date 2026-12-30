package ph.kanta.reborn.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import ph.kanta.reborn.SessionController

/**
 * Fullscreen stage chrome: the auto-dim HUD and the bare right-edge chevron, which is the
 * fullscreen toggle itself (tapping it exits fullscreen back to the Stage, dual purpose
 * with the search-row fullscreen icon). The Stage's landscape view shows the same glyph
 * on its right edge to re-enter.
 *
 * The overlay pills (header, timer, adjustments, chevron) go INVISIBLE, never GONE, so their
 * layout space - and the stage overlay insets derived from it - never reflow while they sit
 * still.
 *
 * The session is the single playback-state source: the activity tick calls [onTick] (~10 Hz)
 * and real user events call [pulse].
 */
class FullscreenHud(
    private val session: SessionController,
    private val context: Context,
    private val hideables: List<View>,
    private val chevron: View,
) {
    private companion object {
        const val HIDE_DELAY_MS = 3500L
        const val FADE_MS = 220L
        const val CHEVRON_EDGE_DP = 12
    }

    private val handler = Handler(Looper.getMainLooper())
    private var hidePending = false
    private var hudHidden = false
    private var destroyed = false
    private var landscape = true
    private var safeRight = 0
    private var safeBottom = 0
    private val hideRunnable =
        Runnable {
            hidePending = false
            // The HUD dims only while a song is actively playing.
            if (destroyed || !session.isPlaying() || hudHidden) return@Runnable
            dimHud()
        }

    init {
        // Keep the chevron clear of the display cutout and the edge-swipe gesture zone:
        // the system insets push the touch target in.
        ViewCompat.setOnApplyWindowInsetsListener(chevron) { view, insets ->
            val safe =
                insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                )
            safeRight = safe.right
            safeBottom = safe.bottom
            applyChevronEdge(view)
            insets
        }
        ViewCompat.requestApplyInsets(chevron)
    }

    /** Portrait also keeps the chevron clear of the bottom system bar. */
    fun setOrientation(landscape: Boolean) {
        if (this.landscape == landscape) return
        this.landscape = landscape
        applyChevronEdge(chevron)
        ViewCompat.requestApplyInsets(chevron)
    }

    /** ~10 Hz activity heartbeat: keeps the auto-dim schedule alive while actively playing. */
    fun onTick() {
        if (destroyed) return
        if (!session.isPlaying() || hudHidden) {
            cancelPending()
            return
        }
        if (!hidePending) {
            hidePending = true
            handler.postDelayed(hideRunnable, HIDE_DELAY_MS)
        }
    }

    /** Any real interaction with the fullscreen chrome: reveal the HUD and restart the timer. */
    fun pulse() {
        if (destroyed) return
        revealHud()
        scheduleHide()
    }

    /** Transparent background layer: reveals the dimmed HUD. */
    fun onBackgroundTap() {
        if (destroyed) return
        pulse()
    }

    /** Window focus loss (app backgrounded): drop the pending hide, keep visibility. */
    fun onFocusChanged(hasFocus: Boolean) {
        if (destroyed || hasFocus) return
        cancelPending()
    }

    /** Dialog teardown: nothing may fire after this. */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        for (view in hideables) view.animate().cancel()
    }

    private fun applyChevronEdge(view: View) {
        val lp = view.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            lp.setMargins(
                0,
                0,
                dp(CHEVRON_EDGE_DP.toFloat()) + safeRight,
                if (landscape) 0 else dp(CHEVRON_EDGE_DP.toFloat()) + safeBottom,
            )
            view.requestLayout()
        }
    }

    private fun scheduleHide() {
        if (hudHidden) return
        cancelPending()
        hidePending = true
        handler.postDelayed(hideRunnable, HIDE_DELAY_MS)
    }

    private fun cancelPending() {
        if (!hidePending) return
        hidePending = false
        handler.removeCallbacks(hideRunnable)
    }

    private fun revealHud() {
        if (destroyed || !hudHidden) return
        hudHidden = false
        for (view in hideables) {
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view
                .animate()
                .alpha(1f)
                .setDuration(FADE_MS)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun dimHud() {
        if (destroyed || hudHidden) return
        hudHidden = true
        for (view in hideables) {
            view
                .animate()
                .alpha(0f)
                .setDuration(FADE_MS)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction {
                    if (hudHidden && view.visibility != View.INVISIBLE) {
                        view.visibility = View.INVISIBLE
                    }
                }.start()
        }
    }

    private fun dp(value: Float): Int = (value * context.resources.displayMetrics.density).toInt()
}
