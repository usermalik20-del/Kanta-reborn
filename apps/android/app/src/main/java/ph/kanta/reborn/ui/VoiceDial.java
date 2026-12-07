package ph.kanta.reborn.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.widget.SeekBar;

/**
 * Rotary knob for voice output level. It extends SeekBar so TalkBack scrubbing,
 * value announcements and the runtime control contract all stay native; only
 * the drawing is custom — a tick ring, a lit arc, a glowing thumb dot and the
 * value at the knob's centre, so the gain reads like a mixer knob instead of a
 * bare slider line.
 */
public final class VoiceDial extends SeekBar {
  private static final int START_ANGLE = 135;
  private static final int SWEEP = 270;
  private static final int TICK_COUNT = 27;

  private final Paint tickLit = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint tickDim = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint readoutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint captionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF arcBounds = new RectF();
  private RadialGradient discGradient;
  private float discGradientRadius;

  private String readout = "0%";
  private String caption = "";

  public VoiceDial(Context context) {
    super(context);
    init();
  }

  public VoiceDial(Context context, AttributeSet attrs) {
    super(context, attrs);
    init();
  }

  private void init() {
    float density = getResources().getDisplayMetrics().density;
    tickLit.setColor(KantaTheme.PRIMARY_CYAN);
    tickDim.setColor(0x59FFFFFF);
    tickLit.setStrokeWidth(3 * density);
    tickDim.setStrokeWidth(3 * density);
    tickLit.setStrokeCap(Paint.Cap.ROUND);
    tickDim.setStrokeCap(Paint.Cap.ROUND);
    arcPaint.setStyle(Paint.Style.STROKE);
    arcPaint.setStrokeCap(Paint.Cap.ROUND);
    arcPaint.setStrokeWidth(5 * density);
    arcPaint.setColor(KantaTheme.PRIMARY_CYAN);
    arcPaint.setShadowLayer(10 * density, 0, 0, KantaTheme.PRIMARY_CYAN);
    groovePaint.setStyle(Paint.Style.STROKE);
    groovePaint.setStrokeWidth(density);
    groovePaint.setColor(0x1FFFFFFF);
    thumbPaint.setColor(0xFFFFFFFF);
    thumbPaint.setShadowLayer(6 * density, 0, 2 * density, 0xAA29D9FF);
    readoutPaint.setColor(0xFFFFFFFF);
    readoutPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    readoutPaint.setTextAlign(Paint.Align.CENTER);
    captionPaint.setColor(0x99FFFFFF);
    captionPaint.setTextAlign(Paint.Align.CENTER);
  }

  /** The value shown at the knob's centre, e.g. "10%". */
  public void setReadout(String value) {
    this.readout = value == null ? "" : value;
    readoutPaint.setTextSize(readoutPaint.getTextSize() > 0
        ? readoutPaint.getTextSize() : 26 * getResources().getDisplayMetrics().density);
    invalidate();
  }

  /** Small label under the centre readout, e.g. "Voice output level". */
  public void setCaption(String text) {
    this.caption = text == null ? "" : text;
    invalidate();
  }

  @Override
  protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    // The knob is always square; the smaller of the two constraints wins.
    int size = Math.max(1, Math.min(getMeasuredWidth(), getMeasuredHeight()));
    setMeasuredDimension(size, size);
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    int size = Math.min(getWidth(), getHeight());
    float density = getResources().getDisplayMetrics().density;
    float cx = getWidth() / 2f;
    float cy = getHeight() / 2f;
    float radius = size / 2f;
    float tickLength = 8 * density;
    float tickOuter = radius - 4 * density;
    float tickInner = tickOuter - tickLength;
    float arcRadius = tickInner - 5 * density;
    float fraction = getMax() > 0 ? (float) getProgress() / getMax() : 0f;
    fraction = Math.max(0f, Math.min(1f, fraction));

    // Tick ring: lit up to the current value, dim beyond it.
    int litCount = (int) Math.round(fraction * (TICK_COUNT - 1));
    for (int i = 0; i < TICK_COUNT; i++) {
      float angle = START_ANGLE + SWEEP * i / (float) (TICK_COUNT - 1);
      float radians = (float) Math.toRadians(angle);
      Paint tick = i <= litCount ? tickLit : tickDim;
      canvas.drawLine(
          cx + tickOuter * (float) Math.cos(radians),
          cy + tickOuter * (float) Math.sin(radians),
          cx + tickInner * (float) Math.cos(radians),
          cy + tickInner * (float) Math.sin(radians),
          tick);
    }

    // Lit arc from the start to the current value, with a soft glow.
    arcBounds.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius);
    if (fraction <= 0f) {
      // A zero-length sweep paints nothing; mark the start with the thumb alone.
    } else {
      canvas.drawArc(arcBounds, START_ANGLE, SWEEP * fraction, false, arcPaint);
    }

    // Knob face: a dark disc with faint grooves, like the dial in a mixer.
    // The gradient is preallocated and only refreshed when the knob size changes.
    float discRadius = (arcRadius - 2 * density) * 0.92f;
    if (discGradient == null || discGradientRadius != discRadius) {
      discGradient = new RadialGradient(cx, cy, discRadius,
          KantaTheme.SURFACE_ELEVATED, 0xFF070D1A, android.graphics.Shader.TileMode.CLAMP);
      discGradientRadius = discRadius;
    }
    discPaint.setShader(discGradient);
    canvas.drawCircle(cx, cy, discRadius, discPaint);
    for (int groove = 1; groove <= 3; groove++) {
      canvas.drawCircle(cx, cy, discRadius * groove / 4f, groovePaint);
    }

    // Thumb dot on the arc at the current value.
    float thumbRadians = (float) Math.toRadians(START_ANGLE + SWEEP * fraction);
    canvas.drawCircle(
        cx + arcRadius * (float) Math.cos(thumbRadians),
        cy + arcRadius * (float) Math.sin(thumbRadians),
        5.5f * density,
        thumbPaint);

    // Centre readout and caption.
    readoutPaint.setTextSize(26 * density);
    canvas.drawText(readout, cx, cy + 8 * density, readoutPaint);
    if (!caption.isEmpty()) {
      captionPaint.setTextSize(10 * density);
      canvas.drawText(caption, cx, cy + 26 * density, captionPaint);
    }
  }
}
