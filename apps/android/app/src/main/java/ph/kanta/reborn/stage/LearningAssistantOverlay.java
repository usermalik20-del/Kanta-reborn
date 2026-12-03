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
    private SongNoteSource songNoteSource;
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

    /** Supplies the note the song's melody is sounding right now, or -1 when none. */
    public void setSongNoteSource(SongNoteSource source) {
        this.songNoteSource = source;
    }

    /** Read-only view of the song's current melody note. */
    public interface SongNoteSource {
        int currentMelodyNote();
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
        setBackgroundColor(Color.TRANSPARENT);
        setPadding(inset, 0, inset, 0);
        setClipChildren(false);
        android.widget.LinearLayout content = new android.widget.LinearLayout(context);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        addView(content, new FrameLayout.LayoutParams(-1, -1));

        // Coaching feedback is intentionally not rendered as a banner over lyrics. The
        // shared pitch guide is the visual feedback surface; these views remain state-only.
        adviceTextView = new TextView(context);
        progressTextView = new TextView(context);

        exerciseTextView = new TextView(context);
        exerciseTextView.setText(ph.kanta.reborn.R.string.label_will_appear_after_singing);
        exerciseTextView.setTextColor(Color.parseColor("#F7C968"));
        exerciseTextView.setTextSize(12);
        exerciseTextView.setVisibility(GONE);
        exerciseTextView.setShadowLayer(inset / 2f, 0, 1, Color.parseColor("#CC000000"));
        exerciseTextView.setMaxLines(1);
        exerciseTextView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // Keep recommendations available to the controller without reserving lyric space.
        content.addView(exerciseTextView, new android.widget.LinearLayout.LayoutParams(-1, 0));
        exerciseTextView.setVisibility(GONE);

        summaryTextView = new TextView(context);
        summaryTextView.setVisibility(GONE);
        content.addView(summaryTextView, new android.widget.LinearLayout.LayoutParams(-1, -2));
        setTag("kanta.stage.voice-coach");
        setVisibility(GONE);
    }

    public void setListener(LearningAssistantListener listener) {
        this.listener = listener;
    }

    /** Shows the coach panel without opening the microphone. */
    /** Presents coaching and starts listening; presenting the accessory is the enable step. */
    public void showPanel() {
        adviceTextView.setText(ph.kanta.reborn.R.string.label_start_singing_for_personalized_guidance);
        progressTextView.setText(ph.kanta.reborn.R.string.label_no_data_yet);
        exerciseTextView.setText(ph.kanta.reborn.R.string.label_will_appear_after_singing);
        summaryTextView.setVisibility(GONE);
        setVisibility(VISIBLE);
    }

    /** One-call enable: starts the session without a separate Start control. */
    public void enable() {
        startSession();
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

        // Coaching follows the song actually being sung: when the melody is sounding, the
        // observation is measured against that note instead of a fixed reference pitch.
        int songNote = songNoteSource == null ? -1 : songNoteSource.currentMelodyNote();
        PitchData observed = pitchData;
        if (songNote >= 0 && pitchData.currentPitchHz > 0) {
            float referenceHz = (float) (440.0 * Math.pow(2, (songNote - 69) / 12.0));
            observed = new PitchData(pitchData.currentPitchHz, referenceHz, pitchData.accuracy,
                pitchData.timestampMs);
        }
        String advice = learningAssistant.generateAdvice(observed);
        adviceTextView.setText(advice);

        // Update progress
        float avgAccuracy = 0f;
        if (!pitchHistory.isEmpty()) {
            float sum = 0f;
            for (PitchData pd : pitchHistory) sum += pd.accuracy;
            avgAccuracy = sum / pitchHistory.size();
        }
        progressTextView.setText(String.format(Locale.getDefault(), "%.0f%% on pitch",
                avgAccuracy * 100));

        // Update exercise recommendation periodically
        if (pitchHistory.size() % 10 == 0) {
            String exercise = learningAssistant.recommendExercise(pitchHistory);
            exerciseTextView.setText(exercise);
            exerciseTextView.setVisibility(GONE);
        }

        // Update summary periodically; only show it once there is real content.
        if (pitchHistory.size() % 20 == 0) {
            String summary = learningAssistant.generatePerformanceSummary(pitchHistory);
            summaryTextView.setText(summary);
            summaryTextView.setVisibility(pitchHistory.isEmpty() ? GONE : VISIBLE);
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
            exerciseTextView.setVisibility(GONE);

            float avgAccuracy = 0f;
            float sum = 0f;
            for (PitchData pd : pitchHistory) sum += pd.accuracy;
            avgAccuracy = sum / pitchHistory.size();
            progressTextView.setText(String.format(Locale.getDefault(), "%.0f%% on pitch",
                    avgAccuracy * 100));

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
