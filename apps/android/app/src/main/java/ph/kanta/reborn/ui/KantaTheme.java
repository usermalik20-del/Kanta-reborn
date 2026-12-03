package ph.kanta.reborn.ui;

import ph.kanta.reborn.R;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public final class KantaTheme {
  public static final int BG_MAIN = 0xFF050B18;
  public static final int BG_ELEVATED = 0xFF081426;
  public static final int SURFACE = 0xFF0D1930;
  public static final int SURFACE_ELEVATED = 0xFF12203A;
  public static final int BORDER = 0xFF203459;
  public static final int PRIMARY_CYAN = 0xFF29D9FF;
  public static final int PRIMARY_BLUE = 0xFF2589FF;
  public static final int PRIMARY_PURPLE = 0xFF7657FF;
  public static final int ACCENT_MAGENTA = 0xFFD946EF;
  public static final int TEXT_PRIMARY = 0xFFF7F9FF;
  public static final int TEXT_SECONDARY = 0xFFA7B1C7;
  public static final int TEXT_MUTED = 0xFF6F7990;
  public static final int SUCCESS = 0xFF36E394;
  public static final int WARNING = 0xFFF5C451;
  public static final int DANGER = 0xFFFF5277;
  // Website identity ramp: Kanta wordmark pink, CTA gold, and the periwinkle body copy
  // tone the public site uses on its night stage.
  public static final int BRAND_PINK = 0xFFFF3D7F;
  public static final int ACCENT_GOLD = 0xFFF7C968;
  public static final int TEXT_PERIWINKLE = 0xFF9BA4D4;
  private KantaTheme() {}

  /**
   * Bold multi-color title painted across the measured text with the Kanta wordmark ramp
   * (brand pink, CTA gold, stage cyan) — the website's heading identity for menu titles.
   */
  public static TextView gradientTitle(Context context, String text, float sizeSp) {
    TextView tv = titleText(context, text, sizeSp);
    float width = Math.max(1f, tv.getPaint().measureText(text));
    android.graphics.Paint.FontMetrics metrics = tv.getPaint().getFontMetrics();
    int height = Math.max(1, Math.round(metrics.descent - metrics.ascent));
    tv.getPaint().setShader(new android.graphics.LinearGradient(
        0, 0, width, height,
        new int[] {BRAND_PINK, ACCENT_GOLD, PRIMARY_CYAN},
        new float[] {0f, 0.5f, 1f},
        android.graphics.Shader.TileMode.CLAMP));
    return tv;
  }
  public static Drawable stageBackground(Context context, boolean wide) {
    int artwork = wide ? R.drawable.kanta_stage_tv : R.drawable.kanta_stage_phone;
    Drawable image = context.getDrawable(artwork).mutate();
    return new LayerDrawable(new Drawable[] {image, new ColorDrawable(0x55050B18)});
  }
  public static GradientDrawable backgroundDrawable(int color, int radiusDp, int strokeColor, int strokeWidthDp, float density) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(radiusDp * density);
    if (strokeColor != 0 && strokeWidthDp > 0) d.setStroke((int)(strokeWidthDp * density), strokeColor);
    return d;
  }
  public static android.widget.SeekBar adjustmentSlider(Context context) {
    float density = context.getResources().getDisplayMetrics().density;
    android.widget.SeekBar slider = new android.widget.SeekBar(context, null, 0, R.style.KantaAdjustmentSlider);
    GradientDrawable track = backgroundDrawable(BORDER, 6, 0, 0, density);
    GradientDrawable fill = backgroundDrawable(PRIMARY_CYAN, 6, 0, 0, density);
    LayerDrawable progress = new LayerDrawable(new Drawable[] {track,
        new android.graphics.drawable.ClipDrawable(fill, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL)});
    progress.setId(0, android.R.id.background);
    progress.setId(1, android.R.id.progress);
    slider.setProgressDrawable(progress);
    GradientDrawable thumb = backgroundDrawable(TEXT_PRIMARY, 14, PRIMARY_CYAN, 2, density);
    thumb.setShape(GradientDrawable.OVAL);
    int size = Math.round(28 * density);
    thumb.setSize(size, size);
    slider.setThumb(thumb);
    slider.setThumbOffset(size / 2);
    slider.setSplitTrack(false);
    slider.setMinimumHeight(Math.round(48 * density));
    slider.setPaddingRelative(size / 2, 0, size / 2, 0);
    return slider;
  }

  public static GradientDrawable gradientDrawable(int startColor, int endColor, int radiusDp, float density) {
    GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{startColor, endColor});
    d.setCornerRadius(radiusDp * density);
    return d;
  }

  /**
   * Premium deep-navy card: translucent elevated fill, a faint top highlight and a very subtle
   * cyan edge light. Reserved for group/menu cards; primary actions keep the vivid gradient.
   */
  public static Drawable edgeLitCard(float density) {
    int radius = (int) (16 * density);
    GradientDrawable base = new GradientDrawable();
    base.setColor(0xCC13233F);
    base.setCornerRadius(radius);
    base.setStroke((int) (1 * density), 0x2E29D9FF);
    // soft top highlight
    GradientDrawable highlight =
        new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x1A29D9FF, 0x0033E4FF});
    highlight.setCornerRadius(radius);
    return new LayerDrawable(new Drawable[]{highlight, base});
  }
  public static Button primaryButton(Context context, String label, android.view.View.OnClickListener action) {
    float density = context.getResources().getDisplayMetrics().density;
    Button b = new Button(context);
    b.setText(label); b.setTextColor(TEXT_PRIMARY); b.setTextSize(14);
    b.setTypeface(null, Typeface.BOLD); b.setGravity(Gravity.CENTER);
    b.setPadding((int)(16*density),(int)(12*density),(int)(16*density),(int)(12*density));
    GradientDrawable normal = gradientDrawable(PRIMARY_CYAN, PRIMARY_BLUE, 12, density);
    normal.setStroke((int) density, 0xFF2B4776);
    GradientDrawable pressed = backgroundDrawable(PRIMARY_BLUE, 12, PRIMARY_CYAN, 2, density);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[]{android.R.attr.state_pressed}, pressed);
    states.addState(new int[]{}, normal);
    b.setBackground(states);
    if (action != null) b.setOnClickListener(action);
    return b;
  }
  public static Button secondaryButton(Context context, String label, android.view.View.OnClickListener action) {
    float density = context.getResources().getDisplayMetrics().density;
    Button b = new Button(context);
    b.setText(label); b.setTextColor(TEXT_PRIMARY); b.setTextSize(14);
    b.setGravity(Gravity.CENTER);
    b.setPadding((int)(16*density),(int)(12*density),(int)(16*density),(int)(12*density));
    // Match the Imports source cards: cool blue divider outline, restrained fill, and a
    // stronger cyan outline only while pressed.
    GradientDrawable normal = backgroundDrawable(SURFACE_ELEVATED, 14, 0xFF2B4776, 1, density);
    GradientDrawable pressed = backgroundDrawable(SURFACE, 14, PRIMARY_CYAN, 2, density);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[]{android.R.attr.state_pressed}, pressed);
    states.addState(new int[]{}, normal);
    b.setBackground(states);
    if (action != null) b.setOnClickListener(action);
    return b;
  }
  public static TextView titleText(Context context, String text, float sizeSp) {
    TextView tv = new TextView(context);
    tv.setText(text); tv.setTextSize(sizeSp); tv.setTextColor(TEXT_PRIMARY);
    tv.setTypeface(null, Typeface.BOLD);
    return tv;
  }
  public static TextView bodyText(Context context, String text, float sizeSp) {
    TextView tv = new TextView(context);
    tv.setText(text); tv.setTextSize(sizeSp); tv.setTextColor(TEXT_SECONDARY);
    return tv;
  }

  /** Gboard-like key background with rounded corners and press state. */
  public static StateListDrawable keyBackground(float density, boolean wide) {
    int radius = Math.round(6 * density);
    int strokeWidth = Math.round(0.5f * density);

    GradientDrawable normal = new GradientDrawable();
    normal.setColor(0xFF1E1E1E);
    normal.setCornerRadius(radius);
    normal.setStroke(strokeWidth, 0xFF333333);

    GradientDrawable pressed = new GradientDrawable();
    pressed.setColor(0xFF333333);
    pressed.setCornerRadius(radius);
    pressed.setStroke(strokeWidth, 0xFF444444);

    StateListDrawable states = new StateListDrawable();
    states.addState(new int[]{android.R.attr.state_pressed}, pressed);
    states.addState(new int[]{android.R.attr.state_focused}, pressed);
    states.addState(new int[]{}, normal);
    return states;
  }
}
