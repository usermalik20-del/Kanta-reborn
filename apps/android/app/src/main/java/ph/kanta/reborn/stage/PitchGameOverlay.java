package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import ph.kanta.reborn.core.AudioService;
import ph.kanta.reborn.core.AudioServiceImpl;
import ph.kanta.reborn.core.PitchData;
import ph.kanta.reborn.core.PitchSource;

/**
 * Always-on pitch guide lane. There is no start or stop step: presenting the accessory
 * enables guidance, and presenting it again disables it. Guidance reads the shared pitch
 * estimate through {@link PitchSource} and never opens its own capture.
 */
public class PitchGameOverlay extends FrameLayout {

    private PitchGuideView guideView;
    private TextView guidanceTextView;

    private AudioService audioService;
    private PitchSource pitchSource;
    private boolean isVisible = false;
    private PitchGameListener listener;

    public interface PitchGameListener {
        void onGuidanceStarted();
        void onDismissed();
    }

    /** Supplies the shared pitch estimate. Set once by the presenter. */
    public void setPitchSource(PitchSource source) {
        this.pitchSource = source;
    }

    public PitchGameOverlay(Context context) {
        this(context, null);
    }

    public PitchGameOverlay(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PitchGameOverlay(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        int inset = (int) (8 * getResources().getDisplayMetrics().density + .5f);
        setBackgroundColor(Color.TRANSPARENT);
        setPadding(inset, 0, inset, 0);
        setClipChildren(false);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        addView(content, new FrameLayout.LayoutParams(-1, -1));

        guideView = new PitchGuideView(context);
        content.addView(guideView, new LinearLayout.LayoutParams(-1, 0, 1));

        guidanceTextView = new TextView(context);
        guidanceTextView.setTextColor(Color.parseColor("#F7C968"));
        guidanceTextView.setTextSize(11);
        guidanceTextView.setMaxLines(1);
        guidanceTextView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        guidanceTextView.setShadowLayer(inset / 2f, 0, 1, Color.parseColor("#CC000000"));
        guidanceTextView.setVisibility(GONE);
        content.addView(guidanceTextView, new LinearLayout.LayoutParams(-1, -2));

        setTag("kanta.stage.pitch-game");
        setVisibility(GONE);
    }

    public void setListener(PitchGameListener listener) {
        this.listener = listener;
    }

    /** Presents the guide and begins reading the shared estimate; no user start step. */
    public void showPanel() {
        // No headline: the lane itself is the whole surface. Unavailable states are drawn
        // inside the lane instead of as an extra banner over the stage.
        setVisibility(VISIBLE);
    }

    /**
     * Binds the guide to authoritative playback state and starts its frame loop. Called by the
     * host whenever the lane is presented or the song changes.
     */
    public void bindGuide(PitchGuideView.Source source) {
        if (guideView == null) return;
        if (source == null) {
            guideView.stop();
            return;
        }
        guideView.start(source);
    }

    /** Rebinds the melody after a song or key change without tearing down the lane. */
    public void refreshGuide() {
        if (guideView != null) guideView.refreshMelody();
    }

    /** Enables guidance: one call, no separate start action. */
    public void enable() {
        if (audioService == null && pitchSource != null) {
            audioService = new AudioServiceImpl(pitchSource);
            audioService.addListener(new AudioService.AudioListener() {
                @Override
                public void onPitchDetected(PitchData pitchData) {
                    post(PitchGameOverlay.this::updateGuidance);
                }

                @Override
                public void onListeningStarted() { }

                @Override
                public void onListeningStopped() { }

                @Override
                public void onError(String error) {
                    post(() -> guideView.setUnavailable(
                        ph.kanta.reborn.R.string.pitch_guide_unavailable));
                }
            });
        }
        if (audioService != null) audioService.startListening();
        isVisible = true;
        setVisibility(VISIBLE);
        guideView.setContentDescription(getContext()
            .getString(ph.kanta.reborn.R.string.pitch_guide_description));
        if (listener != null) listener.onGuidanceStarted();
    }

    /** Friendly coaching caption, replacing the old cents/percentage readout. */
    private void updateGuidance() {
        if (guidanceTextView == null) return;
        String guidance = guideView == null ? "" : guideView.friendlyStatus();
        if (guidance.isEmpty()) {
            if (guidanceTextView.getVisibility() != GONE) guidanceTextView.setVisibility(GONE);
            return;
        }
        guidanceTextView.setText(guidance);
        if (guidanceTextView.getVisibility() != VISIBLE) guidanceTextView.setVisibility(VISIBLE);
    }

    public void dismiss() {
        if (audioService != null) {
            audioService.stopListening();
        }
        if (guideView != null) guideView.stop();
        isVisible = false;
        setVisibility(GONE);
        if (listener != null) listener.onDismissed();
    }

    public boolean isVisible() {
        return isVisible;
    }

    public void shutdown() {
        dismiss();
    }
}