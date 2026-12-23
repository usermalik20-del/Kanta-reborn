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
import ph.kanta.reborn.R
import ph.kanta.reborn.SessionController

/**
 * Fullscreen-landscape stage chrome: the right-edge chevron, the side panel
 * (song-code keypad + stage controls) and the auto-dim HUD timer.
 *
 * The session is the single playback-state source: the activity tick calls
 * [onTick] (~10 Hz) and real user events call [pulse]. Hidden HUD views go
 * INVISIBLE, never GONE, so their layout space - and the stage overlay insets
 * derived from it - never reflow while the pills stay put.
 */
class FullscreenHud(
    private val session: SessionController,
    private val context: Context,
    private val hideables: List<View>,
    private val chevron: View,
    private val panel: View,
) {
    private companion object {
        const val HIDE_DELAY_MS = 3500L
        const val FADE_MS = 220L
        const val SLIDE_MS = 240L
        const val PANEL_EDGE_DP = 12
        const val PEEK_DP = 24
    }

    private val handler = Handler(Looper.getMainLooper())
    private var hidePending = false
    private var hudHidden = false
    private var destroyed = false
    private val hideRunnable =
        Runnable {
            hidePending = false
            // The HUD may only dim while a song is actively playing and the panel is closed.
            val mayDim = session.isPlaying() && !panelOpen
            if (destroyed || !mayDim || hudHidden) return@Runnable
            dimHud()
        }

    var panelOpen: Boolean = false
        private set

    init {
        // Keep the chevron and the panel clear of the display cutout and the
        // edge-swipe gesture zone: the system insets push the touch targets in.
        ViewCompat.setOnApplyWindowInsetsListener(chevron) { view, insets ->
            val safe =
                insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                )
            applyEdgeMargin(view, dp(PANEL_EDGE_DP + 8f) + safe.right, safe.top)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(panel) { view, insets ->
            val safe =
                insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                )
            applyEdgeMargin(view, dp(PANEL_EDGE_DP.toFloat()) + safe.right, safe.top)
            insets
        }
        ViewCompat.requestApplyInsets(chevron)
        ViewCompat.requestApplyInsets(panel)
    }

    /** ~10 Hz activity heartbeat: keeps the auto-dim schedule alive while actively playing. */
    fun onTick() {
        if (destroyed) return
        if (!session.isPlaying() || panelOpen || hudHidden) {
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
        if (!panelOpen) scheduleHide()
    }

    fun togglePanel() {
        setPanelOpen(!panelOpen)
    }

    fun setPanelOpen(open: Boolean) {
        if (destroyed || panelOpen == open) return
        panelOpen = open
        chevron.rotation = if (open) 180f else 0f
        chevron.contentDescription =
            context.getString(
                if (open) R.string.stage_controls_collapse else R.string.stage_controls_expand,
            )
        if (open) {
            cancelPending()
            revealHud()
            panel.visibility = View.VISIBLE
            panel.alpha = 0f
            panel.translationX = dp(PEEK_DP.toFloat()).toFloat()
            panel
                .animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(SLIDE_MS)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            panel
                .animate()
                .alpha(0f)
                .translationX(dp(PEEK_DP.toFloat()).toFloat())
                .setDuration(SLIDE_MS)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction {
                    if (!panelOpen && panel.visibility != View.INVISIBLE) {
                        panel.visibility = View.INVISIBLE
                    }
                }.start()
            pulse()
        }
    }

    /** Back first closes the open panel; the activity falls through to fullscreen exit. */
    fun interceptBack(): Boolean {
        if (!panelOpen) return false
        setPanelOpen(false)
        return true
    }

    /** Transparent background layer: closes the open panel, or reveals the dimmed HUD. */
    fun onBackgroundTap() {
        if (destroyed) return
        if (panelOpen) setPanelOpen(false) else pulse()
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
        panel.animate().cancel()
    }

    private fun applyEdgeMargin(
        view: View,
        end: Int,
        top: Int,
    ) {
        val lp = view.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            lp.setMargins(0, top, end, 0)
            view.requestLayout()
        }
    }

    private fun scheduleHide() {
        if (panelOpen || hudHidden) return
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
