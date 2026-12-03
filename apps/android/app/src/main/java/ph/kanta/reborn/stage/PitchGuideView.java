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

import ph.kanta.reborn.core.MelodyTarget;

/**
 * Two-lane karaoke pitch guide.
 *
 * <p>The upper lane is the song's actual melody, scrolling under a fixed playhead. The lower
 * lane is the singer, drawn on the same note scale so "above the song line" visibly means high.
 * Nothing here owns playback or microphone capture: it pulls position, melody and pitch from
 * the supplied {@link Source}, which MainActivity implements over SessionController.
 */
public final class PitchGuideView extends View {

    /** How far ahead of the playhead the melody is visible, in milliseconds. */
    private static final long LOOK_AHEAD_MS = 4200L;
    /** How much already-sung melody stays visible behind the playhead. */
    private static final long LOOK_BEHIND_MS = 1400L;
    private static final int MAX_SUNG_SAMPLES = 220;

    /** Authoritative inputs; all values are read per frame, never copied into state. */
    public interface Source {
        /** Playback position in source milliseconds, or -1 when nothing is playing. */
        long positionMs();

        /** The loaded melody reference, or null when this song has none. */
        MelodyTarget melody();

        /** Semitone transpose currently applied to playback. */
        int keyOffset();

        /** The singer's current pitch in Hz, or 0 when there is no estimate. */
        float sungPitchHz();

        boolean playing();
    }

    private static final class Sung {
        final long positionMs;
        final float note;

        Sung(long positionMs, float note) {
            this.positionMs = positionMs;
            this.note = note;
        }
    }

    private final Paint songBandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint songLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint songGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sungGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sungPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sungHeadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nowBadgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF scratch = new RectF();
    private final Path contour = new Path();

    private final List<Sung> sung = new ArrayList<>();

    private Source source;
    private MelodyTarget melody;
    private boolean running;
    private boolean hasSung;
    private float lastSungNote = Float.NaN;
    private String unavailable;

    public PitchGuideView(Context context) {
        this(context, null);
    }

    public PitchGuideView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PitchGuideView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        songBandPaint.setStyle(Paint.Style.FILL);
        songBandPaint.setColor(Color.parseColor("#33F7C968"));
        songLinePaint.setStyle(Paint.Style.STROKE);
        songLinePaint.setStrokeWidth(dp(3f));
        songLinePaint.setStrokeCap(Paint.Cap.ROUND);
        songLinePaint.setStrokeJoin(Paint.Join.ROUND);
        songGlowPaint.setStyle(Paint.Style.STROKE);
        songGlowPaint.setStrokeWidth(dp(10f));
        songGlowPaint.setColor(Color.parseColor("#33F7C968"));
        songGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        headLinePaint.setStyle(Paint.Style.STROKE);
        headLinePaint.setStrokeWidth(dp(1.5f));
        headLinePaint.setColor(Color.parseColor("#66FFFFFF"));
        dividerPaint.setStyle(Paint.Style.STROKE);
        dividerPaint.setStrokeWidth(dp(1f));
        dividerPaint.setColor(Color.parseColor("#26FFFFFF"));
        sungGlowPaint.setStyle(Paint.Style.STROKE);
        sungGlowPaint.setStrokeWidth(dp(10f));
        sungGlowPaint.setColor(Color.parseColor("#4D5FD1D9"));
        sungGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        sungPaint.setStyle(Paint.Style.STROKE);
        sungPaint.setStrokeWidth(dp(3.2f));
        sungPaint.setColor(Color.parseColor("#FF7CE7F0"));
        sungPaint.setStrokeCap(Paint.Cap.ROUND);
        sungPaint.setStrokeJoin(Paint.Join.ROUND);
        sungHeadPaint.setStyle(Paint.Style.FILL);
        sungHeadPaint.setColor(Color.parseColor("#FFD9FBFF"));
        labelPaint.setColor(Color.parseColor("#B3E6ECFF"));
        labelPaint.setTextSize(dp(10f));
        labelPaint.setShadowLayer(dp(4), 0, dp(1), Color.parseColor("#CC000000"));
        hintPaint.setColor(Color.parseColor("#CCE6ECFF"));
        hintPaint.setTextSize(dp(12f));
        hintPaint.setTextAlign(Paint.Align.CENTER);
        hintPaint.setShadowLayer(dp(4), 0, dp(1), Color.parseColor("#CC000000"));
        nowBadgePaint.setStyle(Paint.Style.FILL);
        nowBadgePaint.setColor(Color.parseColor("#FF7CE7F0"));
        setTag("kanta.stage.pitch-guide");
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    /** Binds the data source and starts the frame loop. */
    public void start(Source source) {
        this.source = source;
        this.melody = source == null ? null : source.melody();
        this.unavailable = null;
        sung.clear();
        hasSung = false;
        lastSungNote = Float.NaN;
        running = true;
        postInvalidateOnAnimation();
    }

    /** Rebinds after a song change without clearing the view. */
    public void refreshMelody() {
        this.melody = source == null ? null : source.melody();
        sung.clear();
        postInvalidateOnAnimation();
    }

    /** Shows a single reason inside the lane, replacing the melody/voice hint text. */
    public void setUnavailable(int messageRes) {
        this.unavailable = getResources().getString(messageRes);
        postInvalidateOnAnimation();
    }

    public void stop() {
        running = false;
        source = null;
        melody = null;
        unavailable = null;
        hasSung = false;
        lastSungNote = Float.NaN;
        sung.clear();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (running) postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        Source current = source;
        long position = current == null ? -1 : current.positionMs();
        boolean playing = current != null && current.playing();

        float top = dp(2);
        float bottom = height - dp(2);
        float gap = dp(6);
        float laneHeight = (bottom - top - gap) / 2f;
        float songTop = top;
        float songBottom = top + laneHeight;
        float sungTop = songBottom + gap;
        float sungBottom = bottom;

        float headX = width * (float) LOOK_BEHIND_MS / (LOOK_BEHIND_MS + LOOK_AHEAD_MS);
        float pxPerMs = width / (float) (LOOK_BEHIND_MS + LOOK_AHEAD_MS);

        MelodyTarget target = melody;
        boolean hasMelody = target != null && target.available();
        if (unavailable != null) {
            canvas.drawText(unavailable, width / 2f,
                songTop + (songBottom - songTop) / 2f + dp(4), hintPaint);
            if (running) postInvalidateOnAnimation();
            return;
        }
        // The singer's lane is independent of the melody: a song with no melody reference
        // must still show live voice feedback.
        if (current != null && playing && position >= 0) {
            recordSung(current, position);
            hasSung = !sung.isEmpty();
        } else if (!playing) {
            sung.clear();
            hasSung = false;
        }

        float[] range = noteRange(target, position);
        float minNote = range[0];
        float maxNote = range[1];

        drawHead(canvas, headX, top, bottom);
        drawSongLane(canvas, target, position, headX, pxPerMs, songTop, songBottom, minNote, maxNote);
        drawSungLane(canvas, current, position, headX, pxPerMs, sungTop, sungBottom, minNote, maxNote);
        drawLabels(canvas, width, songTop, sungTop);

        if (!hasMelody) {
            String reason = target == null
                ? getResources().getString(ph.kanta.reborn.R.string.pitch_guide_no_melody)
                : target.unavailable;
            canvas.drawText(reason, width / 2f, songTop + (songBottom - songTop) / 2f + dp(4),
                hintPaint);
        } else if (!playing) {
            canvas.drawText(
                getResources().getString(ph.kanta.reborn.R.string.pitch_guide_press_play), width / 2f,
                songTop + (songBottom - songTop) / 2f + dp(4), hintPaint);
        }

        if (running) postInvalidateOnAnimation();
    }

    private void recordSung(Source current, long position) {
        float hz = current.sungPitchHz();
        if (hz <= 0f) return;
        float note = (float) (69 + 12 * Math.log(hz / 440.0) / Math.log(2));
        if (!Float.isFinite(note)) return;
        // A tracker that jumps an octave mid-note is almost always a double-detection, not
        // singing. Drop the jump so the lane does not read as false perfection.
        if (Float.isFinite(lastSungNote) && Math.abs(note - lastSungNote) >= 6.5f) return;
        if (!sung.isEmpty()) {
            Sung last = sung.get(sung.size() - 1);
            // ~25ms per sample keeps the line smooth and bounded.
            if (position - last.positionMs < 25) return;
        }
        lastSungNote = note;
        sung.add(new Sung(position, note));
        while (sung.size() > MAX_SUNG_SAMPLES) sung.remove(0);
    }

    /** Vertical note window shared by both lanes so the two lines are directly comparable. */
    private float[] noteRange(MelodyTarget target, long position) {
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        if (target != null) {
            long from = position < 0 ? 0 : position - LOOK_BEHIND_MS;
            long to = position < 0 ? LOOK_AHEAD_MS * 2 : position + LOOK_AHEAD_MS;
            for (MelodyTarget.Window window : target.windows) {
                if (window.end < from) continue;
                if (window.start > to) break;
                min = Math.min(min, window.note);
                max = Math.max(max, window.note);
            }
        }
        for (Sung sample : sung) {
            min = Math.min(min, sample.note);
            max = Math.max(max, sample.note);
        }
        if (min > max) return new float[] {55f, 67f};
        float pad = Math.max(2.5f, (max - min) * 0.35f);
        return new float[] {min - pad, max + pad};
    }

    private float noteY(float note, float laneTop, float laneBottom, float minNote, float maxNote) {
        float span = Math.max(1f, maxNote - minNote);
        float normalized = (maxNote - note) / span;
        return laneTop + Math.max(0f, Math.min(1f, normalized)) * (laneBottom - laneTop);
    }

    private void drawHead(Canvas canvas, float headX, float top, float bottom) {
        canvas.drawLine(headX, top, headX, bottom, headLinePaint);
    }

    private void drawSongLane(Canvas canvas, MelodyTarget target, long position, float headX,
        float pxPerMs, float laneTop, float laneBottom, float minNote, float maxNote) {
        if (target == null || !target.available() || position < 0) return;
        long from = position - LOOK_BEHIND_MS;
        long to = position + LOOK_AHEAD_MS;
        contour.reset();
        boolean started = false;
        long previousEnd = Long.MIN_VALUE;
        for (MelodyTarget.Window window : target.windows) {
            if (window.end < from) continue;
            if (window.start > to) break;
            long start = Math.max(window.start, from);
            long end = Math.min(window.end, to);
            if (end <= start) continue;
            float left = headX + (start - position) * pxPerMs;
            float right = headX + (end - position) * pxPerMs;
            float y = noteY(window.note, laneTop, laneBottom, minNote, maxNote);
            float thickness = Math.max(dp(4f), Math.min(dp(9f), (laneBottom - laneTop) * 0.22f));

            // Rounded note bar: the "karaoke ball" the singer follows.
            scratch.set(left, y - thickness / 2f, Math.max(left + dp(2f), right - dp(1f)),
                y + thickness / 2f);
            songBandPaint.setShader(new LinearGradient(left, y, Math.max(left + 1f, right), y,
                Color.parseColor("#CCF7C968"), Color.parseColor("#99F7C968"), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(scratch, thickness / 2f, thickness / 2f, songBandPaint);
            songBandPaint.setShader(null);

            // Contour line through the notes makes the melody read as one shape.
            float centerX = (left + right) / 2f;
            if (!started || start > previousEnd + dp(6f) / pxPerMs) {
                contour.moveTo(centerX, y);
                started = true;
            } else {
                contour.lineTo(centerX, y);
            }
            previousEnd = end;
        }
        if (started) {
            songGlowPaint.setColor(Color.parseColor("#33F7C968"));
            canvas.drawPath(contour, songGlowPaint);
            songLinePaint.setColor(Color.parseColor("#FFF7C968"));
            canvas.drawPath(contour, songLinePaint);
        }
    }

    private void drawSungLane(Canvas canvas, Source current, long position, float headX,
        float pxPerMs, float laneTop, float laneBottom, float minNote, float maxNote) {
        if (position >= 0) {
            long from = position - LOOK_BEHIND_MS;
            long to = position + LOOK_AHEAD_MS;
            contour.reset();
            boolean started = false;
            float headY = 0f;
            boolean headSet = false;
            for (Sung sample : sung) {
                if (sample.positionMs < from || sample.positionMs > to) continue;
                float x = headX + (sample.positionMs - position) * pxPerMs;
                float y = noteY(sample.note, laneTop, laneBottom, minNote, maxNote);
                if (!started) {
                    contour.moveTo(x, y);
                    started = true;
                } else {
                    contour.lineTo(x, y);
                }
                headY = y;
                headSet = true;
            }
            if (started) {
                canvas.drawPath(contour, sungGlowPaint);
                canvas.drawPath(contour, sungPaint);
            }
            if (headSet) {
                canvas.drawCircle(headX, headY, dp(5f), sungHeadPaint);
            }
        }
        if (!hasSung && current != null && current.playing()) {
            canvas.drawText(getResources().getString(ph.kanta.reborn.R.string.pitch_guide_waiting_for_voice),
                getWidth() / 2f, (laneTop + laneBottom) / 2f + dp(4), hintPaint);
        }
    }

    /** The lanes are told apart by colour; captions obscured the lyrics, so there are none. */
    private void drawLabels(Canvas canvas, int width, float songTop, float sungTop) {
        canvas.drawLine(0, (songTop + sungTop) / 2f + dp(2), width,
            (songTop + sungTop) / 2f + dp(2), dividerPaint);
    }

    /** Short human feedback comparing the singer with the current song note. */
    public String friendlyStatus() {
        Source current = source;
        if (current == null || current.sungPitchHz() <= 0f) return "";
        long position = current.positionMs();
        MelodyTarget target = melody;
        if (position < 0 || target == null || !target.available()) return "";
        int songNote = -1;
        for (MelodyTarget.Window window : target.windows) {
            if (position >= window.start && position < window.end) {
                songNote = window.note;
                break;
            }
            if (window.start > position) break;
        }
        if (songNote < 0) return "";
        float sung = (float) (69 + 12 * Math.log(current.sungPitchHz() / 440.0) / Math.log(2));
        int applied = songNote + current.keyOffset();
        float difference = sung - applied;
        if (Math.abs(difference) <= 0.5f) {
            return getResources().getString(ph.kanta.reborn.R.string.pitch_status_in_tune);
        }
        if (Math.abs(difference) <= 1.5f) {
            return getResources().getString(difference > 0
                ? ph.kanta.reborn.R.string.pitch_status_slightly_high
                : ph.kanta.reborn.R.string.pitch_status_slightly_low);
        }
        return getResources().getString(difference > 0
            ? ph.kanta.reborn.R.string.pitch_status_high
            : ph.kanta.reborn.R.string.pitch_status_low);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(
            Math.max(1, widthSize),
            Math.max(1, heightMeasureSpec == MeasureSpec.UNSPECIFIED ? (int) dp(96) : heightSize));
    }
}