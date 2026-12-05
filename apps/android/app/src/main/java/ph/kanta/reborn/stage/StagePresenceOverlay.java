package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Path;
import android.text.TextUtils;
import android.util.TypedValue;
import java.util.List;
import ph.kanta.reborn.R;
import ph.kanta.reborn.core.ReservationQueue;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import ph.kanta.reborn.core.Song;

/** Read-only standby projection shared by embedded and fullscreen stages.
 * Text remains accessible; only the scenic scrim and quiet accent are painted.
 * Live-frame evidence advances exclusively from the background texture callback.
 */
public final class StagePresenceOverlay extends FrameLayout {
  /** Empty-entry placeholder only; never pads or changes an entered song code. */
  public static final String CODE_PROMPT = "000000";
  private Shader scrimShader;
  private final android.graphics.Matrix goldMatrix = new android.graphics.Matrix();
  private final Shader goldShader = new LinearGradient(0, 0, 0, 1,
      new int[]{0xFF966522, 0xFFE7BC66, 0xFFFFE9AF, 0xFFB78332, 0xFFF0CF83},
      new float[]{0f, 0.35f, 0.48f, 0.58f, 1f}, Shader.TileMode.CLAMP);
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path diamond = new Path();
  private final LinearLayout textBlock;
  private final TextView brandView, headingView, nextView, titleView, artistView;
  private final TextView playView, instructionView, exploreView, codeLabelView, codeView;
  private final TextView[] rows;
  private final float[] sizes = {18, 12, 10, 25, 13, 12, 14, 12, 10, 30};
  private final float[] gaps = {0, 4, 16, 5, 3, 7, 16, 3, 16, 4};
  private final float density;
  private long liveFrames;
  private Boolean interactive;

  public StagePresenceOverlay(Context context) { this(context, null); }

  public StagePresenceOverlay(Context context, AttributeSet attrs) {
    super(context, attrs);
    setWillNotDraw(false);
    density = context.getResources().getDisplayMetrics().density;
    textBlock = new LinearLayout(context);
    textBlock.setOrientation(LinearLayout.VERTICAL);
    textBlock.setGravity(Gravity.CENTER);
    addView(textBlock, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    brandView = row(R.string.stage_idle_brand, "brand", 0xFF8EDBE5, "sans-serif-medium");
    headingView = row(R.string.stage_idle_heading, "heading", 0xFFF4EEDD, "sans-serif");
    nextView = row(R.string.stage_idle_next, "next", 0xFF8EDBE5, "sans-serif-medium");
    titleView = row(0, "title", 0xFFF4EEDD, "sans-serif-medium");
    artistView = row(0, "artist", 0xFFD3D4CE, "sans-serif");
    playView = row(R.string.stage_idle_play, "play", 0xFFD3D4CE, "sans-serif");
    instructionView = row(R.string.stage_idle_instruction, "instruction", 0xFFF4EEDD, "sans-serif");
    exploreView = row(R.string.stage_idle_explore, "explore", 0xFFD3D4CE, "sans-serif");
    codeLabelView = row(R.string.stage_idle_code, "code-label", 0xFF8EDBE5, "sans-serif-medium");
    codeView = row(0, "code", 0xFFE7BC66, "monospace");
    codeView.setText(CODE_PROMPT);
    codeView.setLetterSpacing(0.12f);
    codeView.setShadowLayer(2 * density, 0, density, 0xCC171009);
    headingView.setLetterSpacing(0.12f);
    nextView.setLetterSpacing(0.14f);
    codeLabelView.setLetterSpacing(0.14f);
    rows = new TextView[]{brandView, headingView, nextView, titleView, artistView,
        playView, instructionView, exploreView, codeLabelView, codeView};
    bindQueueSnapshot(java.util.Collections.emptyList());
  }

  private TextView row(int label, String tag, int color, String face) {
    TextView view = new TextView(getContext());
    if (label != 0) view.setText(label);
    view.setTag("kanta.stage.presence." + tag);
    view.setTypeface(Typeface.create(face, Typeface.NORMAL));
    view.setTextColor(color);
    view.setGravity(Gravity.CENTER);
    view.setSingleLine(true);
    view.setEllipsize(TextUtils.TruncateAt.END);
    view.setIncludeFontPadding(false);
    textBlock.addView(view, new LinearLayout.LayoutParams(-1, -2));
    return view;
  }

  /** Uses the controller's FIFO snapshot without keeping or mutating another queue. */
  public void bindQueueSnapshot(List<ReservationQueue.Entry> snapshot) {
    Song next = snapshot.isEmpty() ? null : snapshot.get(0).song;
    int visibility = next == null ? GONE : VISIBLE;
    nextView.setVisibility(visibility);
    titleView.setVisibility(visibility);
    playView.setVisibility(visibility);
    String title = next == null ? "" : next.title;
    String artist = next == null ? "" : next.artist;
    if (!title.contentEquals(titleView.getText())) titleView.setText(title);
    if (!artist.contentEquals(artistView.getText())) artistView.setText(artist);
    artistView.setVisibility(artist.trim().isEmpty() ? GONE : VISIBLE);
  }

  /**
   * Publishes the count of background-video frames the standby stage has rendered. Called only
   * while the moving background is actually being drawn, so a frozen or absent video cannot
   * advance it. Never resets within a session.
   */
  public void recordLiveFrame() {
    liveFrames++;
  }

  /** Monotonic count of rendered standby video frames; used by the runtime evidence check. */
  public long liveFrame() {
    return liveFrames;
  }

  /** The exact code prompt this standby stage renders. */
  public String promptText() {
    return CODE_PROMPT;
  }

  @Override
  public boolean performClick() {
    super.performClick();
    return true;
  }

  /** Keeps the decorative standby surface out of the accessibility tree when not actionable. */
  public void setInteractive(boolean interactive) {
    if (this.interactive != null && this.interactive == interactive) return;
    this.interactive = interactive;
    // The decoration is not itself a control, but the code prompt and the instruction stay
    // reachable, so a screen reader still announces how to start a song.
    int mode = interactive
        ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        : View.IMPORTANT_FOR_ACCESSIBILITY_NO;
    setImportantForAccessibility(mode);
  }

  public void setEnteredCode(String entry) {
    String code = entry != null && entry.matches("[0-9]+") ? entry : CODE_PROMPT;
    if (!code.contentEquals(codeView.getText())) codeView.setText(code);
  }

  /** Binds the standby presence to the truthful empty-playback state. */
  public void bind(Song current) {
    setVisibility(current == null ? VISIBLE : GONE);
    invalidate();
  }

  @Override
  protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec);
    int height = MeasureSpec.getSize(heightSpec);
    int innerWidth = Math.max(1, width - (int) (32 * density));
    int innerHeight = Math.max(1, height - (int) (48 * density));
    float scale = 1f;
    // Measure actual fonts (including user font scale), then fit the complete stack.
    for (int pass = 0; pass < 3; pass++) {
      for (int i = 0; i < rows.length; i++) {
        rows[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, sizes[i] * scale);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) rows[i].getLayoutParams();
        lp.topMargin = (int) (gaps[i] * density * scale);
      }
      textBlock.measure(MeasureSpec.makeMeasureSpec(innerWidth, MeasureSpec.EXACTLY),
          MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
      float fit = Math.min(1f, innerHeight / (float) Math.max(1, textBlock.getMeasuredHeight()));
      // Digits must remain complete, not ellipsized, on narrow hosts and large text settings.
      float codeWidth = codeView.getPaint().measureText(codeView.getText().toString())
          + codeView.getTextSize() * codeView.getLetterSpacing() * codeView.length();
      fit = Math.min(fit, innerWidth / Math.max(1f, codeWidth));
      if (fit >= 1f) break;
      scale *= fit * 0.98f;
    }
    setMeasuredDimension(resolveSize(width, widthSpec), resolveSize(height, heightSpec));
  }

  @Override
  protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
    int w = right - left;
    int h = bottom - top;
    layoutCentered(textBlock, w, h / 2 - (int) (6 * density));
    // TextView paints in local coordinates; rebuild after layout/font-size changes,
    // not on each video frame. The narrow champagne band supplies a static metallic sheen.
    float baseline = codeView.getBaseline();
    float size = codeView.getTextSize();
    goldMatrix.setScale(1, size);
    goldMatrix.postTranslate(0, baseline - size);
    goldShader.setLocalMatrix(goldMatrix);
    codeView.getPaint().setShader(goldShader);
  }

  private void layoutCentered(View child, int width, int centerY) {
    int cw = child.getMeasuredWidth();
    int ch = child.getMeasuredHeight();
    int childLeft = (width - cw) / 2;
    int childTop = centerY - ch / 2;
    child.layout(childLeft, childTop, childLeft + cw, childTop + ch);
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    scrimShader = h > 0 ? new LinearGradient(0f, 0f, 0f, h,
        new int[]{0x55101920, 0x99101920, 0xB3101920, 0xCC101920},
        new float[]{0f, 0.32f, 0.72f, 1f}, Shader.TileMode.CLAMP) : null;
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    int w = getWidth();
    int h = getHeight();
    if (w <= 0 || h <= 0) return;
    float cx = w / 2f;
    paint.setColor(0xFFFFFFFF);
    paint.setShader(scrimShader);
    canvas.drawRect(0, 0, w, h, paint);
    paint.setShader(null);
    float y = textBlock.getBottom() + 12 * density;
    float radius = 2.5f * density;
    float span = Math.min(48 * density, w * 0.18f);
    paint.setColor(0x998EDBE5);
    paint.setStrokeWidth(density);
    canvas.drawLine(cx - span, y, cx - 10 * density, y, paint);
    canvas.drawLine(cx + 10 * density, y, cx + span, y, paint);
    diamond.reset();
    diamond.moveTo(cx, y - radius);
    diamond.lineTo(cx + radius, y);
    diamond.lineTo(cx, y + radius);
    diamond.lineTo(cx - radius, y);
    diamond.close();
    canvas.drawPath(diamond, paint);
  }


}
