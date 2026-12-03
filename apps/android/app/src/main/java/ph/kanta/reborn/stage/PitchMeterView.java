package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ph.kanta.reborn.core.PitchData;

/**
 * Karaoke-style pitch lane: a soft glowing note trail that floats through a target band,
 * the way mainstream sing-along apps show pitch. It deliberately avoids analyzer chrome
 * (cents readouts, TARGET/YOU labels) so practice feels like play, not calibration.
 */
public class PitchMeterView extends View {

    private static final int DEFAULT_WIDTH = 600;
    private static final int DEFAULT_HEIGHT = 96;
    /** How long a note trail stays on screen, in milliseconds. */
    private static final long TRAIL_WINDOW_MS = 2600L;
    private static final int MAX_SAMPLES = 160;
    /** Vertical half-height of the "in tune" band, as a fraction of the lane height. */
    private static final float BAND_FRACTION = 0.14f;

    private final Paint lanePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trailGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trailPath = new Path();
    private final RectF bandRect = new RectF();
    private final RectF laneRect = new RectF();

    private static final class Sample {
        final long atMs;
        final float deviation; // -1 (far flat) .. +1 (far sharp)
        final float accuracy;

        Sample(long atMs, float deviation, float accuracy) {
            this.atMs = atMs;
            this.deviation = deviation;
            this.accuracy = accuracy;
        }
    }

    private final List<Sample> samples = new ArrayList<>();

    private PitchData currentPitchData;
    private float targetPitchHz = 440f;
    private float smoothedDeviation = 0f;
    private long lastFrameMs = 0L;
    private boolean hasReading = false;

    private boolean showSuccess = false;
    private long successStartMs = 0L;
    private String noteLabel = "";

    public PitchMeterView(Context context) {
        this(context, null);
    }

    public PitchMeterView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PitchMeterView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        lanePaint.setStyle(Paint.Style.FILL);
        lanePaint.setColor(Color.parseColor("#1AFFFFFF"));

        bandPaint.setStyle(Paint.Style.FILL);
        bandPaint.setColor(Color.parseColor("#4DF7C968"));

        bandEdgePaint.setStyle(Paint.Style.STROKE);
        bandEdgePaint.setStrokeWidth(dp(1.4f));
        bandEdgePaint.setColor(Color.parseColor("#99F7C968"));

        trailGlowPaint.setStyle(Paint.Style.STROKE);
        trailGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        trailGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        trailGlowPaint.setStrokeWidth(dp(14));
        trailGlowPaint.setColor(Color.parseColor("#4D5FD1D9"));

        trailPaint.setStyle(Paint.Style.STROKE);
        trailPaint.setStrokeCap(Paint.Cap.ROUND);
        trailPaint.setStrokeJoin(Paint.Join.ROUND);
        trailPaint.setStrokeWidth(dp(3.5f));
        trailPaint.setColor(Color.parseColor("#FF7CE7F0"));

        headGlowPaint.setStyle(Paint.Style.FILL);
        headGlowPaint.setColor(Color.parseColor("#80FFD98A"));

        headPaint.setStyle(Paint.Style.FILL);
        headPaint.setColor(Color.parseColor("#FFFFE0A3"));

        sparklePaint.setStyle(Paint.Style.STROKE);
        sparklePaint.setStrokeWidth(dp(2.5f));
        sparklePaint.setColor(Color.parseColor("#FFF7C968"));

        notePaint.setColor(Color.WHITE);
        notePaint.setTextSize(dp(13));
        notePaint.setTextAlign(Paint.Align.CENTER);
        notePaint.setShadowLayer(dp(4), 0, dp(1), Color.parseColor("#CC000000"));

        hintPaint.setColor(Color.parseColor("#CCE6ECFF"));
        hintPaint.setTextSize(dp(12));
        hintPaint.setTextAlign(Paint.Align.CENTER);
        hintPaint.setShadowLayer(dp(4), 0, dp(1), Color.parseColor("#CC000000"));
        setTag("kanta.stage.pitch-meter");
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    public void setTargetPitch(float targetPitchHz) {
        this.targetPitchHz = targetPitchHz > 0f ? targetPitchHz : 440f;
        this.currentPitchData = null;
        this.samples.clear();
        this.hasReading = false;
        this.smoothedDeviation = 0f;
        this.noteLabel = "";
        postInvalidate();
    }

    public void updatePitch(PitchData pitchData) {
        if (pitchData == null) return;
        this.currentPitchData = pitchData;
        this.hasReading = true;
        this.noteLabel = pitchData.noteName == null ? "" : pitchData.noteName;

        float reference = pitchData.targetPitchHz > 0f ? pitchData.targetPitchHz : targetPitchHz;
        float ratio = reference > 0f ? pitchData.currentPitchHz / reference : 1f;
        float cents = ratio > 0f ? 1200f * (float) (Math.log(ratio) / Math.log(2)) : 0f;
        float deviation = Math.max(-1f, Math.min(1f, cents / 100f));

        samples.add(new Sample(System.currentTimeMillis(), deviation, pitchData.accuracy));
        while (samples.size() > MAX_SAMPLES) samples.remove(0);
        postInvalidateOnAnimation();
    }

    public void setScore(int score) {
        // Game score is rendered by the overlay chip; the lane stays uncluttered.
    }

    public void setStreak(int streak) {
        // Streak is rendered by the overlay chip; the lane stays uncluttered.
    }

    public void triggerSuccess() {
        showSuccess = true;
        successStartMs = System.currentTimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        long now = System.currentTimeMillis();
        float dt = lastFrameMs == 0L ? 0f : Math.min((now - lastFrameMs) / 1000f, 0.1f);
        lastFrameMs = now;

        float centerY = height / 2f;
        float laneTop = dp(6);
        float laneBottom = height - dp(6);
        if (laneBottom - laneTop < dp(24)) {
            laneTop = dp(2);
            laneBottom = height - dp(2);
        }
        float bandHalf = Math.max(dp(9), (laneBottom - laneTop) * BAND_FRACTION);

        // Soft lane and target band: translucent so the stage background blends through.
        laneRect.set(dp(2), laneTop, width - dp(2), laneBottom);
        canvas.drawRoundRect(laneRect, (laneBottom - laneTop) / 2f, (laneBottom - laneTop) / 2f,
            lanePaint);
        bandRect.set(dp(2), centerY - bandHalf, width - dp(2), centerY + bandHalf);
        canvas.drawRoundRect(bandRect, bandHalf, bandHalf, bandPaint);
        canvas.drawLine(dp(4), centerY, width - dp(4), centerY, bandEdgePaint);

        boolean animated = false;
        if (hasReading && !samples.isEmpty()) {
            float latest = samples.get(samples.size() - 1).deviation;
            float smoothing = dt <= 0f ? 1f : Math.min(1f, dt * 14f);
            smoothedDeviation += (latest - smoothedDeviation) * smoothing;
            if (Math.abs(latest - smoothedDeviation) > 0.001f) animated = true;
            drawTrail(canvas, width, centerY, laneTop, laneBottom, now);
            drawHead(canvas, width, centerY, laneTop, laneBottom);
        }

        if (showSuccess) {
            long elapsed = now - successStartMs;
            float progress = Math.min(elapsed / 650f, 1f);
            int alpha = (int) (220 * (1f - progress));
            sparklePaint.setAlpha(alpha);
            sparklePaint.setStrokeWidth(dp(2.5f) * (1f + progress));
            float radius = dp(16) * (1f + progress * 1.6f);
            int cx = width / 2;
            canvas.drawCircle(cx, centerY, radius, sparklePaint);
            canvas.drawCircle(cx, centerY, radius * 0.6f, sparklePaint);
            sparklePaint.setAlpha(255);
            if (progress >= 1f) showSuccess = false;
            else animated = true;
        }

        if (!hasReading) {
            canvas.drawText(getResources().getString(
                ph.kanta.reborn.R.string.pitch_lane_waiting), width / 2f, centerY + dp(4), hintPaint);
        } else if (!noteLabel.isEmpty()) {
            float headX = headX(width);
            float labelY = Math.min(centerY + bandHalf + dp(16), height - dp(3));
            canvas.drawText(noteLabel, Math.max(dp(18), Math.min(headX, width - dp(18))), labelY,
                notePaint);
        }

        if (animated) postInvalidateOnAnimation();
    }

    private float headX(int width) {
        return width - dp(26);
    }

    private void drawTrail(Canvas canvas, int width, float centerY, float laneTop, float laneBottom,
        long now) {
        trailPath.reset();
        boolean started = false;
        int firstIndex = 0;
        for (int i = 0; i < samples.size(); i++) {
            if (now - samples.get(i).atMs <= TRAIL_WINDOW_MS) {
                firstIndex = i;
                break;
            }
            if (i == samples.size() - 1) firstIndex = i;
        }
        float usableWidth = width - dp(52);
        for (int i = firstIndex; i < samples.size(); i++) {
            Sample sample = samples.get(i);
            float age = Math.max(0f, now - sample.atMs);
            if (age > TRAIL_WINDOW_MS) continue;
            float x = headX(width) - (age / TRAIL_WINDOW_MS) * usableWidth;
            if (x < dp(2)) break;
            float y = centerY + sample.deviation * (laneBottom - laneTop) / 2f;
            if (!started) {
                trailPath.moveTo(x, y);
                started = true;
            } else {
                trailPath.lineTo(x, y);
            }
        }
        if (!started) {
            trailPath.moveTo(headX(width), centerY);
            trailPath.lineTo(headX(width), centerY);
        }
        canvas.drawPath(trailPath, trailGlowPaint);
        canvas.drawPath(trailPath, trailPaint);
    }

    private void drawHead(Canvas canvas, int width, float centerY, float laneTop, float laneBottom) {
        float x = headX(width);
        float y = centerY + smoothedDeviation * (laneBottom - laneTop) / 2f;
        canvas.drawCircle(x, y, dp(15), headGlowPaint);
        canvas.drawCircle(x, y, dp(6), headPaint);

        // In-tune halo: friendly, immediate feedback without percentages.
        if (currentPitchData != null && Math.abs(currentPitchData.centsOffset) <= 12) {
            sparklePaint.setAlpha(160);
            canvas.drawCircle(x, y, dp(11), sparklePaint);
            sparklePaint.setAlpha(255);
        }
    }

    /** Short, human feedback for overlays that want a caption without analyzer numbers. */
    public String friendlyStatus() {
        if (!hasReading || currentPitchData == null) return "";
        int cents = currentPitchData.centsOffset;
        if (Math.abs(cents) <= 12) return getResources().getString(ph.kanta.reborn.R.string.pitch_status_in_tune);
        if (Math.abs(cents) <= 40) {
            return getResources().getString(cents > 0
                ? ph.kanta.reborn.R.string.pitch_status_slightly_high
                : ph.kanta.reborn.R.string.pitch_status_slightly_low);
        }
        return getResources().getString(cents > 0
            ? ph.kanta.reborn.R.string.pitch_status_high
            : ph.kanta.reborn.R.string.pitch_status_low);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);
        int width = widthMode == MeasureSpec.UNSPECIFIED ? DEFAULT_WIDTH : widthSize;
        int height = heightMode == MeasureSpec.UNSPECIFIED ? DEFAULT_HEIGHT : heightSize;
        if (widthMode == MeasureSpec.AT_MOST) width = Math.min(DEFAULT_WIDTH, widthSize);
        if (heightMode == MeasureSpec.AT_MOST) height = Math.min(DEFAULT_HEIGHT, heightSize);
        setMeasuredDimension(Math.max(1, width), Math.max(1, height));
    }
}