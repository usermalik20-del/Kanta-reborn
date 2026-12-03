package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import ph.kanta.reborn.core.AudioService;
import ph.kanta.reborn.core.AudioServiceImpl;
import ph.kanta.reborn.core.PitchData;
import ph.kanta.reborn.core.PitchSource;
import ph.kanta.reborn.settings.SettingsStore;

/**
 * Overlay for the Pitch Meter Game feature.
 * Displays real-time pitch feedback and game UI.
 */
public class PitchGameOverlay extends FrameLayout {

    private PitchMeterView pitchMeterView;
    private TextView scoreTextView;
    private TextView streakTextView;
    private TextView statusTextView;

    private KaraokeGameManager gameManager;
    private AudioService audioService;
    private PitchSource pitchSource;
    private SettingsStore settingsStore;
    private boolean isVisible = false;
    private PitchGameListener listener;

    public interface PitchGameListener {
        void onGameStarted();
        void onGameEnded(int score, int maxStreak);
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
        float density = getResources().getDisplayMetrics().density;
        int inset = (int) (8 * density + .5f);
        setBackgroundColor(Color.parseColor("#D6101B2D"));
        setPadding(inset, inset / 2, inset, inset / 2);

        android.widget.LinearLayout content = new android.widget.LinearLayout(context);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        addView(content, new FrameLayout.LayoutParams(-1, -1));
        pitchMeterView = new PitchMeterView(context);
        content.addView(pitchMeterView, new android.widget.LinearLayout.LayoutParams(-1, 0, 1));

        android.widget.LinearLayout readouts = new android.widget.LinearLayout(context);
        readouts.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(readouts, new android.widget.LinearLayout.LayoutParams(-1, -2));
        scoreTextView = new TextView(context);
        scoreTextView.setText(ph.kanta.reborn.R.string.label_score_0);
        scoreTextView.setTextColor(Color.WHITE);
        scoreTextView.setTextSize(13);
        readouts.addView(scoreTextView);
        streakTextView = new TextView(context);
        streakTextView.setText(ph.kanta.reborn.R.string.label_streak_0);
        streakTextView.setTextColor(Color.parseColor("#FFD600"));
        streakTextView.setTextSize(13);
        streakTextView.setPadding(inset, 0, 0, 0);
        readouts.addView(streakTextView);
        statusTextView = new TextView(context);
        statusTextView.setText(ph.kanta.reborn.R.string.label_tap_to_start_pitch_practice);
        statusTextView.setTextColor(Color.WHITE);
        statusTextView.setTextSize(13);
        statusTextView.setMaxLines(2);
        statusTextView.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(statusTextView, new android.widget.LinearLayout.LayoutParams(-1, -2));

        setTag("kanta.stage.pitch-game");
        setVisibility(GONE);
    }

    public void setListener(PitchGameListener listener) {
        this.listener = listener;
    }

    /** Shows the practice panel without opening the microphone. */
    public void showPanel() {
        statusTextView.setText(ph.kanta.reborn.R.string.label_tap_start_to_begin_pitch_practice);
        setVisibility(VISIBLE);
    }

    public void startGame(float targetPitchHz) {
        // If no explicit target provided (0 or negative), use stored default
        if (targetPitchHz <= 0 && settingsStore != null) {
            targetPitchHz = settingsStore.getPitchTargetHz();
        }
        // Default to A4 if still not set
        if (targetPitchHz <= 0) {
            targetPitchHz = 440.0f;
        }

        if (gameManager == null) {
            gameManager = new KaraokeGameManager();
            gameManager.setListener(new KaraokeGameManager.GameListener() {
                @Override
                public void onScoreChanged(int score) {
                    post(() -> scoreTextView.setText(scoreTextView.getContext().getString(ph.kanta.reborn.R.string.game_score, score)));
                }

                @Override
                public void onStreakChanged(int streak) {
                    post(() -> streakTextView.setText(streakTextView.getContext().getString(ph.kanta.reborn.R.string.game_streak, streak)));
                }

                @Override
                public void onPerfectHit() {
                    pitchMeterView.triggerSuccess();
                    post(() -> statusTextView.setText(ph.kanta.reborn.R.string.label_perfect));
                }

                @Override
                public void onGoodHit() {
                    post(() -> statusTextView.setText(ph.kanta.reborn.R.string.label_good));
                }

                @Override
                public void onCloseHit() {
                    post(() -> statusTextView.setText(ph.kanta.reborn.R.string.label_close));
                }

                @Override
                public void onMiss() {
                    post(() -> statusTextView.setText(ph.kanta.reborn.R.string.label_keep_trying));
                }

                @Override
                public void onAchievementUnlocked(String achievementName) {
                    post(() -> statusTextView.setText(statusTextView.getContext().getString(ph.kanta.reborn.R.string.achievement_unlocked, achievementName)));
                }

                @Override
                public void onGameEnded(int finalScore, int maxStreak) {
                    post(() -> {
                        statusTextView.setText(statusTextView.getContext().getString(ph.kanta.reborn.R.string.game_final_score, finalScore));
                        if (listener != null) listener.onGameEnded(finalScore, maxStreak);
                    });
                }
            });
        }

        gameManager.startGame(targetPitchHz);
        pitchMeterView.setTargetPitch(targetPitchHz);
        pitchMeterView.setScore(0);
        pitchMeterView.setStreak(0);

        // Initialize settings store if needed
        if (settingsStore == null) {
            settingsStore = new SettingsStore(getContext());
        }

        // Setup audio service
        if (audioService == null) {
            if (pitchSource == null) {
                statusTextView.setText(ph.kanta.reborn.R.string.label_pitch_detection_needs_a_microphone_source);
                return;
            }
            audioService = new AudioServiceImpl(pitchSource);
            ((AudioServiceImpl) audioService).setTargetPitch(targetPitchHz);
            audioService.addListener(new AudioService.AudioListener() {
                @Override
                public void onPitchDetected(PitchData pitchData) {
                    post(() -> {
                        pitchMeterView.updatePitch(pitchData);
                        if (gameManager != null && gameManager.isGameActive()) {
                            gameManager.processPitch(pitchData);
                        }
                    });
                }

                @Override
                public void onListeningStarted() {
                    post(() -> statusTextView.setText(ph.kanta.reborn.R.string.label_listening_sing_the_target_note));
                }

                @Override
                public void onListeningStopped() {
                    post(() -> statusTextView.setText(ph.kanta.reborn.R.string.label_stopped));
                }

                @Override
                public void onError(String error) {
                    post(() -> statusTextView.setText(statusTextView.getContext().getString(ph.kanta.reborn.R.string.error_detail, error)));
                }
            });
        }

        audioService.startListening();
        isVisible = true;
        setVisibility(VISIBLE);
        statusTextView.setText(ph.kanta.reborn.R.string.label_listening_sing_the_target_note);
        // Make the compact Stage lane useful before the first detector sample:
        // the meter remains visible and explicitly reports that it is waiting.
        pitchMeterView.setContentDescription("Pitch practice meter. Listening for your voice.");

        if (listener != null) listener.onGameStarted();
    }

    public void dismiss() {
        if (audioService != null) {
            audioService.stopListening();
        }
        if (gameManager != null) {
            gameManager.endGame();
        }
        isVisible = false;
        setVisibility(GONE);
        if (listener != null) listener.onDismissed();
    }

    public void pauseGame() {
        if (gameManager != null) gameManager.pauseGame();
        if (audioService != null) audioService.stopListening();
    }

    public void resumeGame() {
        if (gameManager != null) gameManager.resumeGame();
        if (audioService != null) audioService.startListening();
    }

    public boolean isVisible() {
        return isVisible;
    }

    public int getCurrentScore() {
        return gameManager != null ? gameManager.getScore() : 0;
    }

    public int getCurrentStreak() {
        return gameManager != null ? gameManager.getStreak() : 0;
    }

    public void setTargetPitch(float targetPitchHz) {
        if (pitchMeterView != null) pitchMeterView.setTargetPitch(targetPitchHz);
        if (audioService instanceof AudioServiceImpl) {
            ((AudioServiceImpl) audioService).setTargetPitch(targetPitchHz);
        }
        // Also persist if user explicitly sets a new target
        if (settingsStore != null && targetPitchHz > 0) {
            settingsStore.setPitchTargetHz(targetPitchHz);
        }
    }

    public void shutdown() {
        dismiss();
        if (audioService instanceof AudioServiceImpl) {
            ((AudioServiceImpl) audioService).shutdown();
        }
    }
}
