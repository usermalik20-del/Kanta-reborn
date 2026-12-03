package ph.kanta.reborn.core;


import java.util.ArrayList;
import java.util.Locale;
import java.util.List;
import java.util.Random;

/**
 * Learning Assistant that provides contextual guidance based on pitch performance.
 * Analyzes pitch data and generates actionable advice for singers.
 */
public class LearningAssistant {

    private static final float BASE_PERFECT_THRESHOLD = 0.9f;
    private static final float BASE_GOOD_THRESHOLD = 0.7f;
    private static final float BASE_CLOSE_THRESHOLD = 0.4f;

    private float sensitivity = 1.0f; // 1.0 = normal, >1.0 = stricter, <1.0 = forgiving
    private String currentSongKey = "C major";
    private List<String> adviceHistory = new ArrayList<>();
    private final Random random = new Random();

    // Advice templates
    private static final String[] PITCH_TOO_LOW_ADVICE = {
            "A little low - lift it gently",
            "Lift the note, like a balloon rising",
            "Almost - aim just above it",
            "Support it and let it rise",
            "Hum it first, then sing it"
    };

    private static final String[] PITCH_TOO_HIGH_ADVICE = {
            "A little high - ease it down",
            "Let it land softly, like a feather",
            "Relax your jaw and settle in",
            "Think 'down' as you hit the note",
            "Slide up into it, don't push"
    };

    private static final String[] PITCH_CLOSE_ADVICE = {
            "So close - tiny lift",
            "Nearly there, breathe into it",
            "Great control, small tweak",
            "Just a hair off",
            "One small correction"
    };

    private static final String[] PITCH_PERFECT_ADVICE = {
            "Perfect - lock that in!",
            "Nailed it!",
            "Right on the note!",
            "Spot on - remember this feeling",
            "Beautiful control!"
    };

    private static final String[] GENERAL_TECHNIQUE_ADVICE = {
            "Breath support is key - engage your diaphragm, not your throat.",
            "Keep your jaw relaxed and your tongue forward.",
            "Visualize the pitch before you sing it - hear it in your mind first.",
            "Practice the target note silently (audiation) before singing.",
            "Record yourself and listen back - ears train faster than voice.",
            "Warm up with sirens (slide from low to high) to connect your range.",
            "Vowel modification helps: 'ah' opens the throat, 'ee' lifts placement.",
            "Stay hydrated - vocal folds need moisture for precise vibration."
    };

    public LearningAssistant() {}

    /**
     * Sets the sensitivity for pitch evaluation.
     * @param sensitivity 1.0 = normal, >1.0 = stricter thresholds, <1.0 = more forgiving
     */
    public void setSensitivity(float sensitivity) {
        this.sensitivity = Math.max(0.1f, Math.min(3.0f, sensitivity)); // clamp 0.1-3.0
    }

    public float getSensitivity() {
        return sensitivity;
    }

    public void setSongKey(String songKey) {
        this.currentSongKey = songKey;
    }

    /**
     * Generates contextual advice based on current pitch performance.
     */
    public String generateAdvice(PitchData pitchData) {
        if (pitchData == null || pitchData.currentPitchHz <= 0) {
            return getRandomGeneralAdvice();
        }

        String advice;
        float accuracy = pitchData.accuracy;
        int cents = pitchData.centsOffset;

        // Apply sensitivity to thresholds
        float perfectThreshold = BASE_PERFECT_THRESHOLD * sensitivity;
        float goodThreshold = BASE_GOOD_THRESHOLD * sensitivity;
        float closeThreshold = BASE_CLOSE_THRESHOLD * sensitivity;

        // Clamp thresholds to valid range
        perfectThreshold = Math.min(1.0f, Math.max(0.1f, perfectThreshold));
        goodThreshold = Math.min(1.0f, Math.max(0.1f, goodThreshold));
        closeThreshold = Math.min(1.0f, Math.max(0.1f, closeThreshold));

        if (accuracy >= perfectThreshold) {
            advice = getRandomAdvice(PITCH_PERFECT_ADVICE);
        } else if (accuracy >= goodThreshold) {
            advice = getRandomAdvice(PITCH_CLOSE_ADVICE);
        } else if (cents < 0 && Math.abs(cents) > 20) {
            advice = getRandomAdvice(PITCH_TOO_LOW_ADVICE);
        } else if (cents > 0 && Math.abs(cents) > 20) {
            advice = getRandomAdvice(PITCH_TOO_HIGH_ADVICE);
        } else {
            advice = getRandomAdvice(PITCH_CLOSE_ADVICE);
        }

        // Store in history (keep last 20)
        adviceHistory.add(0, advice);
        if (adviceHistory.size() > 20) {
            adviceHistory.remove(adviceHistory.size() - 1);
        }

        return advice;
    }

    /**
     * Generates a summary of recent performance with actionable tips.
     */
    public String generatePerformanceSummary(List<PitchData> recentPitches) {
        if (recentPitches == null || recentPitches.isEmpty()) {
            return "Sing a line and I'll cheer you on";
        }

        int total = recentPitches.size();
        int onPitch = 0;
        int sharpCount = 0, flatCount = 0;
        float perfectThreshold = Math.min(1.0f, BASE_PERFECT_THRESHOLD * sensitivity);

        for (PitchData pd : recentPitches) {
            if (pd.accuracy >= perfectThreshold) onPitch++;
            if (pd.centsOffset > 20) sharpCount++;
            else if (pd.centsOffset < -20) flatCount++;
        }

        String mood;
        if (onPitch * 100 / total >= 70) mood = "Sounding great";
        else if (onPitch * 100 / total >= 40) mood = "Nice progress";
        else mood = "Keep going";

        String tendency = "";
        if (sharpCount > flatCount && sharpCount > total * 0.3) tendency = " - ease notes down";
        else if (flatCount > sharpCount && flatCount > total * 0.3) tendency = " - lift notes a touch";

        return mood + " · " + onPitch * 100 / total + "% on pitch" + tendency;
    }

    /**
     * Generates a specific exercise recommendation based on weaknesses.
     */
    public String recommendExercise(List<PitchData> recentPitches) {
        if (recentPitches == null || recentPitches.isEmpty()) {
            return "Warm up: slide low to high and back";
        }

        int sharpCount = 0, flatCount = 0, offCount = 0;
        for (PitchData pd : recentPitches) {
            if (pd.centsOffset > 30) sharpCount++;
            else if (pd.centsOffset < -30) flatCount++;
            if (pd.accuracy < BASE_CLOSE_THRESHOLD) offCount++;
        }

        if (offCount > recentPitches.size() * 0.4) {
            return "Try matching one held note, then sing 'ah' on it";
        } else if (sharpCount > flatCount * 2) {
            return "Try a slow 5-note scale going down";
        } else if (flatCount > sharpCount * 2) {
            return "Try a slow 5-note scale going up";
        } else {
            return "Try do-mi, do-fa, do-sol intervals";
        }
    }

    /**
     * Returns a random general technique tip.
     */
    public String getRandomGeneralAdvice() {
        return "💡 " + GENERAL_TECHNIQUE_ADVICE[random.nextInt(GENERAL_TECHNIQUE_ADVICE.length)];
    }

    private String getRandomAdvice(String[] adviceArray) {
        return adviceArray[random.nextInt(adviceArray.length)];
    }

    public List<String> getAdviceHistory() {
        return new ArrayList<>(adviceHistory);
    }

    public void clearHistory() {
        adviceHistory.clear();
    }

    public ProgressReport generateProgressReport(List<PitchData> sessionPitches, List<PitchData> previousSessionPitches) {
        float currentAvg = calculateAverageAccuracy(sessionPitches);
        float previousAvg = calculateAverageAccuracy(previousSessionPitches);

        String trend;
        if (previousAvg <= 0) {
            trend = "First session! Establishing baseline.";
        } else if (currentAvg > previousAvg + 0.05f) {
            trend = "📈 Improving! Accuracy up " + Math.round((currentAvg - previousAvg) * 100) + "%";
        } else if (currentAvg < previousAvg - 0.05f) {
            trend = "📉 Slight dip. Focus on fundamentals.";
        } else {
            trend = "➡️ Consistent. Keep steady practice.";
        }

        return new ProgressReport(currentAvg, previousAvg, trend);
    }

    private float calculateAverageAccuracy(List<PitchData> pitches) {
        if (pitches == null || pitches.isEmpty()) return 0f;
        float sum = 0f;
        for (PitchData pd : pitches) sum += pd.accuracy;
        return sum / pitches.size();
    }

    public static class ProgressReport {
        public final float currentAccuracy;
        public final float previousAccuracy;
        public final String trend;

        public ProgressReport(float current, float previous, String trend) {
            this.currentAccuracy = current;
            this.previousAccuracy = previous;
            this.trend = trend;
        }
    }
}
