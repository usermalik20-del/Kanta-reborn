package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.widget.FrameLayout;
import java.util.Locale;
import android.widget.TextView;

import ph.kanta.reborn.core.AudioService;
import ph.kanta.reborn.core.AudioServiceImpl;
import ph.kanta.reborn.core.LearningAssistant;
import ph.kanta.reborn.core.PitchData;
import ph.kanta.reborn.core.PitchSource;
import ph.kanta.reborn.feature.achievement.AchievementSystem;
import ph.kanta.reborn.settings.SettingsStore;

import java.util.ArrayList;
import java.util.List;

/**
 * Overlay for the Learning Assistant feature.
 * Displays real-time advice and progress tracking.
 */
public class LearningAssistantOverlay extends FrameLayout {

    private static final int MAX_HISTORY = 50;

    private TextView adviceTextView;
    private TextView summaryTextView;
    private TextView exerciseTextView;
    private TextView progressTextView;

    private LearningAssistant learningAssistant;
    private AchievementSystem achievementSystem;
    private AudioService audioService;
    private PitchSource pitchSource;
    private SettingsStore settingsStore;
    private boolean isVisible = false;
    private LearningAssistantListener listener;

    private final List<PitchData> pitchHistory = new ArrayList<>();

    public interface LearningAssistantListener {
        void onAdviceGenerated(String advice);
        void onDismissed();
    }

    /** Supplies the shared pitch estimate. Set once by the presenter. */
    public void setPitchSource(PitchSource source) {
        this.pitchSource = source;
    }

    public LearningAssistantOverlay(Context context) {
        this(context, null);
    }

    public LearningAssistantOverlay(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LearningAssistantOverlay(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        int inset = (int) (8 * getResources().getDisplayMetrics().density + .5f);
        setBackgroundColor(Color.parseColor("#D6101B2D"));
        setPadding(inset, inset / 2, inset, inset / 2);
        android.widget.LinearLayout content = new android.widget.LinearLayout(context);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        addView(content, new FrameLayout.LayoutParams(-1, -1));
        adviceTextView = new TextView(context);
        adviceTextView.setText(ph.kanta.reborn.R.string.label_start_singing_for_personalized_guidance);
        adviceTextView.setTextColor(Color.WHITE);
        adviceTextView.setTextSize(15);
        adviceTextView.setMaxLines(3);
        content.addView(adviceTextView, new android.widget.LinearLayout.LayoutParams(-1, 0, 1));
        progressTextView = new TextView(context);
        progressTextView.setText(ph.kanta.reborn.R.string.label_no_data_yet);
        progressTextView.setTextColor(Color.parseColor("#D0D9EF"));
        progressTextView.setTextSize(12);
        progressTextView.setMaxLines(1);
        content.addView(progressTextView);
        exerciseTextView = new TextView(context);
        exerciseTextView.setText(ph.kanta.reborn.R.string.label_will_appear_after_singing);
        exerciseTextView.setTextColor(Color.parseColor("#F7C968"));
        exerciseTextView.setTextSize(12);
        exerciseTextView.setMaxLines(2);
        content.addView(exerciseTextView);
        summaryTextView = new TextView(context);
        summaryTextView.setText(ph.kanta.reborn.R.string.label_summary_will_appear_after_session);
        summaryTextView.setTextColor(Color.parseColor("#9BA4D4"));
        summaryTextView.setTextSize(12);
        summaryTextView.setMaxLines(2);
        content.addView(summaryTextView);
        setTag("kanta.stage.voice-coach");
        setVisibility(GONE);
    }

    public void setListener(LearningAssistantListener listener) {
        this.listener = listener;
    }

    /** Shows the coach panel without opening the microphone. */
    public void showPanel() {
        setVisibility(VISIBLE);
    }

    public void startSession() {
        if (learningAssistant == null) {
            learningAssistant = new LearningAssistant();
        }
        if (achievementSystem == null) {
            achievementSystem = new AchievementSystem(getContext());
        }

        pitchHistory.clear();

        // Load pitch settings (sensitivity)
        if (settingsStore == null) {
            settingsStore = new SettingsStore(getContext());
        }

        // Setup audio service
        if (audioService == null) {
            if (pitchSource == null) {
                adviceTextView.setText(ph.kanta.reborn.R.string.label_pitch_detection_needs_a_microphone_source);
                return;
            }
            audioService = new AudioServiceImpl(pitchSource);
            audioService.addListener(new AudioService.AudioListener() {
                @Override
                public void onPitchDetected(PitchData pitchData) {
                    post(() -> {
                        updateAdvice(pitchData);
                        pitchHistory.add(pitchData);
                        if (pitchHistory.size() > MAX_HISTORY) {
                            pitchHistory.remove(0);
                        }
                    });
                }

                @Override
                public void onListeningStarted() {
                    post(() -> adviceTextView.setText(ph.kanta.reborn.R.string.label_listening_i_ll_analyze_your_pitch_in_real_time));
                }

                @Override
                public void onListeningStopped() {
                    post(() -> adviceTextView.setText(ph.kanta.reborn.R.string.label_session_ended_great_practice));
                }

                @Override
                public void onError(String error) {
                    post(() -> adviceTextView.setText(adviceTextView.getContext().getString(ph.kanta.reborn.R.string.error_detail, error)));
                }
            });
        }

        audioService.startListening();
        isVisible = true;
        setVisibility(VISIBLE);
    }

    private void updateAdvice(PitchData pitchData) {
        if (learningAssistant == null) return;
        // Apply sensitivity from settings
        float sensitivity = settingsStore != null ? settingsStore.getAssistantSensitivity() : 1.0f;
        learningAssistant.setSensitivity(sensitivity);

        String advice = learningAssistant.generateAdvice(pitchData);
        adviceTextView.setText(advice);

        // Update progress
        float avgAccuracy = 0f;
        if (!pitchHistory.isEmpty()) {
            float sum = 0f;
            for (PitchData pd : pitchHistory) sum += pd.accuracy;
            avgAccuracy = sum / pitchHistory.size();
        }
        progressTextView.setText(String.format(Locale.getDefault(), "Average Accuracy: %.0f%% | Notes Analyzed: %d",
                avgAccuracy * 100, pitchHistory.size()));

        // Update exercise recommendation periodically
        if (pitchHistory.size() % 10 == 0) {
            String exercise = learningAssistant.recommendExercise(pitchHistory);
            exerciseTextView.setText(exercise);
        }

        // Update summary periodically
        if (pitchHistory.size() % 20 == 0) {
            String summary = learningAssistant.generatePerformanceSummary(pitchHistory);
            summaryTextView.setText(summary);
        }

        // Check achievements
        if (achievementSystem != null) {
            int perfectCount = 0;
            for (PitchData pd : pitchHistory) {
                if (pd.accuracy >= 0.9f) perfectCount++;
            }
            achievementSystem.checkGameStats(0, 0, perfectCount, 0);
        }

        if (listener != null) listener.onAdviceGenerated(advice);
    }

    public void endSession() {
        if (audioService != null) {
            audioService.stopListening();
        }

        // Generate final summary
        if (learningAssistant != null && !pitchHistory.isEmpty()) {
            String finalSummary = learningAssistant.generatePerformanceSummary(pitchHistory);
            summaryTextView.setText(finalSummary);

            String exercise = learningAssistant.recommendExercise(pitchHistory);
            exerciseTextView.setText(exercise);

            float avgAccuracy = 0f;
            float sum = 0f;
            for (PitchData pd : pitchHistory) sum += pd.accuracy;
            avgAccuracy = sum / pitchHistory.size();
            progressTextView.setText(String.format(Locale.getDefault(), "Final Accuracy: %.0f%% | Total Notes: %d",
                    avgAccuracy * 100, pitchHistory.size()));

            // Record session for achievements
            if (achievementSystem != null) {
                achievementSystem.recordSession(avgAccuracy >= 0.9f);
            }
        }

        isVisible = false;
        setVisibility(GONE);
        if (listener != null) listener.onDismissed();
    }

    public void dismiss() {
        endSession();
    }

    public void setSongKey(String songKey) {
        if (learningAssistant != null) {
            learningAssistant.setSongKey(songKey);
        }
    }

    public boolean isVisible() {
        return isVisible;
    }

    public void shutdown() {
        dismiss();
        if (audioService instanceof AudioServiceImpl) {
            ((AudioServiceImpl) audioService).shutdown();
        }
    }
}
