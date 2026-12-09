package ph.kanta.reborn.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import ph.kanta.reborn.R;

/**
 * Apple iOS 27 "Liquid Glass" optical material factory for KANTA Reborn.
 * Builds multi-layered frosted translucent surfaces with top-edge specular caustics,
 * inner rim highlights, and luminous depth without XML inflation overhead.
 */
public final class KantaLiquidGlass {
  private KantaLiquidGlass() {}

  private static int dp(float density, float value) {
    return Math.round(value * density);
  }

  private static int withAlpha(int color, int alpha) {
    return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
  }

  /**
   * Sculpted optical crystal hero card (used for Next on Stage & glass panels).
   */
  public static Drawable heroCard(float density) {
    int radius = dp(density, 24);
    // 1. Frosted dark-indigo optical base
    GradientDrawable base = new GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        new int[] {0x481E2942, 0x340E1526, 0x4218243C});
    base.setCornerRadius(radius);

    // 2. Top-to-bottom specular caustic reflection
    GradientDrawable caustic = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x2EFFFFFF, 0x0AFFFFFF, 0x00FFFFFF, 0x12A5F3FC});
    caustic.setCornerRadius(radius);

    // 3. Crisp 1dp specular crystal rim
    GradientDrawable rim = new GradientDrawable();
    rim.setColor(Color.TRANSPARENT);
    rim.setCornerRadius(radius);
    rim.setStroke(Math.max(1, dp(density, 1f)), 0x52FFFFFF);

    LayerDrawable layer = new LayerDrawable(new Drawable[] {base, caustic, rim});
    int inset = Math.max(1, dp(density, 0.5f));
    layer.setLayerInset(1, inset, inset, inset, inset);
    return layer;
  }

  /**
   * Crystal digit slot for the 6-digit song code display (000000).
   */
  public static Drawable codeSlot(float density, boolean filled) {
    int radius = dp(density, 14);
    GradientDrawable base = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        filled
            ? new int[] {0x523B2E16, 0x381C1812}
            : new int[] {0x3D1A2236, 0x260D121E});
    base.setCornerRadius(radius);

    GradientDrawable sheen = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x38FFFFFF, 0x08FFFFFF, 0x00FFFFFF});
    sheen.setCornerRadius(radius);

    GradientDrawable rim = new GradientDrawable();
    rim.setColor(Color.TRANSPARENT);
    rim.setCornerRadius(radius);
    rim.setStroke(
        Math.max(1, dp(density, filled ? 1.5f : 1f)),
        filled ? 0xCCFFD875 : 0x66F7C968);

    LayerDrawable layer = new LayerDrawable(new Drawable[] {base, sheen, rim});
    int inset = Math.max(1, dp(density, 0.5f));
    layer.setLayerInset(1, inset, inset, inset, inset);
    return layer;
  }

  /**
   * Whisper-thin frosted floating capsule for Up Next ticker, Search pill, and status badges.
   */
  public static Drawable floatingPill(float density) {
    int radius = dp(density, 999);
    GradientDrawable base = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x4A162036, 0x360B111E});
    base.setCornerRadius(radius);

    GradientDrawable sheen = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x24FFFFFF, 0x00FFFFFF});
    sheen.setCornerRadius(radius);

    GradientDrawable rim = new GradientDrawable();
    rim.setColor(Color.TRANSPARENT);
    rim.setCornerRadius(radius);
    rim.setStroke(Math.max(1, dp(density, 1f)), 0x42FFFFFF);

    return new LayerDrawable(new Drawable[] {base, sheen, rim});
  }

  /**
   * Luminous cyan Liquid Glass CTA pill ("▶ Play Now").
   */
  public static Drawable primaryGlassCta(float density) {
    int radius = dp(density, 999);
    GradientDrawable normalBase = new GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        new int[] {0x8822D3EE, 0x770EA5E9, 0x8838BDF8});
    normalBase.setCornerRadius(radius);

    GradientDrawable sheen = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x55FFFFFF, 0x10FFFFFF, 0x00FFFFFF});
    sheen.setCornerRadius(radius);

    GradientDrawable rim = new GradientDrawable();
    rim.setColor(Color.TRANSPARENT);
    rim.setCornerRadius(radius);
    rim.setStroke(Math.max(1, dp(density, 1.25f)), 0x99E0F2FE);

    LayerDrawable normal = new LayerDrawable(new Drawable[] {normalBase, sheen, rim});
    return new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), normal, null);
  }

  /**
   * Glossy, translucent tinted Liquid Glass capsule for Stage Transport actions
   * (Play, Reserve, Next, Stop).
   */
  public static Drawable transportCapsule(int accentColor, float density) {
    int radius = dp(density, 20);

    GradientDrawable normalBody = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {withAlpha(accentColor, 0x4A), withAlpha(accentColor, 0x22)});
    normalBody.setCornerRadius(radius);

    GradientDrawable sheen = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x38FFFFFF, 0x08FFFFFF, 0x00FFFFFF});
    sheen.setCornerRadius(radius);

    GradientDrawable normalRim = new GradientDrawable();
    normalRim.setColor(Color.TRANSPARENT);
    normalRim.setCornerRadius(radius);
    normalRim.setStroke(Math.max(1, dp(density, 1.2f)), withAlpha(accentColor, 0xB8));

    LayerDrawable normal = new LayerDrawable(new Drawable[] {normalBody, sheen, normalRim});

    GradientDrawable pressedBody = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {withAlpha(accentColor, 0x78), withAlpha(accentColor, 0x44)});
    pressedBody.setCornerRadius(radius);
    GradientDrawable pressedRim = new GradientDrawable();
    pressedRim.setColor(Color.TRANSPARENT);
    pressedRim.setCornerRadius(radius);
    pressedRim.setStroke(Math.max(1, dp(density, 1.5f)), 0xCCFFFFFF);
    LayerDrawable pressed = new LayerDrawable(new Drawable[] {pressedBody, sheen, pressedRim});

    StateListDrawable states = new StateListDrawable();
    states.addState(new int[] {android.R.attr.state_pressed}, pressed);
    states.addState(new int[] {android.R.attr.state_focused}, pressed);
    states.addState(new int[] {}, normal);
    return states;
  }

  /**
   * Sculpted jewel-like Liquid Glass tile for the 1-9 & 0 numeric keypad.
   * Translucent tinted glass depth + glossy top specular caustic + luminous rim.
   */
  public static RippleDrawable jewelKeyTile(
      int topColor, int bottomColor, int rimColor, float density) {
    int radius = dp(density, 14);

    // 1. Translucent jewel glass body
    GradientDrawable glassBody = new GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        new int[] {
            withAlpha(topColor, 0x8C),
            withAlpha(bottomColor, 0x66),
            withAlpha(topColor, 0x7A)
        });
    glassBody.setCornerRadius(radius);

    // 2. Top-left optical specular gloss
    GradientDrawable specular = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x4DFFFFFF, 0x14FFFFFF, 0x00FFFFFF, 0x1AFFFFFF});
    specular.setCornerRadius(radius);

    // 3. Outer & inner specular crystal rim
    GradientDrawable rim = new GradientDrawable();
    rim.setColor(Color.TRANSPARENT);
    rim.setCornerRadius(radius);
    rim.setStroke(Math.max(1, dp(density, 1.25f)), withAlpha(rimColor, 0xD8));

    LayerDrawable cap = new LayerDrawable(new Drawable[] {glassBody, specular, rim});
    int inset = Math.max(1, dp(density, 1f));
    cap.setLayerInset(1, inset, inset, inset, inset);
    return new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), cap, null);
  }

  /**
   * Low-profile, whisper-thin frosted capsule for the toned-down KEY / DEL / TEMPO bar.
   */
  public static RippleDrawable slimControlPill(float density) {
    int radius = dp(density, 13);
    GradientDrawable body = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x421D273E, 0x2E101726});
    body.setCornerRadius(radius);

    GradientDrawable sheen = new GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x22FFFFFF, 0x00FFFFFF});
    sheen.setCornerRadius(radius);

    GradientDrawable rim = new GradientDrawable();
    rim.setColor(Color.TRANSPARENT);
    rim.setCornerRadius(radius);
    rim.setStroke(Math.max(1, dp(density, 1f)), 0x3DFFFFFF);

    LayerDrawable cap = new LayerDrawable(new Drawable[] {body, sheen, rim});
    return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), cap, null);
  }

  /**
   * Bottom-left iOS 27 Liquid Glass Now-Playing Song Badge (with Mic icon)
   * shared across Main Stage and Fullscreen Mode.
   */
  public static LinearLayout createNowPlayingBadge(Context context, String tagPrefix) {
    float density = context.getResources().getDisplayMetrics().density;
    LinearLayout badge = new LinearLayout(context);
    badge.setTag(tagPrefix);
    badge.setOrientation(LinearLayout.HORIZONTAL);
    badge.setGravity(Gravity.CENTER_VERTICAL);
    badge.setBackground(heroCard(density));
    badge.setPaddingRelative(dp(density, 10), dp(density, 8), dp(density, 14), dp(density, 8));
    badge.setElevation(dp(density, 6));

    // Circular glass well for the Mic icon
    FrameLayout micWell = new FrameLayout(context);
    GradientDrawable wellBg = new GradientDrawable();
    wellBg.setShape(GradientDrawable.OVAL);
    wellBg.setColor(0x24FFFFFF);
    wellBg.setStroke(Math.max(1, dp(density, 0.75f)), 0x4DFFFFFF);
    micWell.setBackground(wellBg);
    int wellSize = dp(density, 32);
    badge.addView(micWell, new LinearLayout.LayoutParams(wellSize, wellSize));

    ImageView micIcon = new ImageView(context);
    micIcon.setImageResource(R.drawable.ic_mic_badge);
    micIcon.setColorFilter(0xFFE0F7FF);
    micIcon.setContentDescription("Now singing");
    int iconSize = dp(density, 18);
    FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(iconSize, iconSize);
    iconLp.gravity = Gravity.CENTER;
    micWell.addView(micIcon, iconLp);

    // Song Title + Artist column
    LinearLayout textCol = new LinearLayout(context);
    textCol.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    colLp.setMarginStart(dp(density, 10));
    badge.addView(textCol, colLp);

    TextView titleView = new TextView(context);
    titleView.setTag(tagPrefix + ".title");
    titleView.setTextColor(Color.WHITE);
    titleView.setTextSize(14);
    titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    titleView.setSingleLine(true);
    titleView.setMaxWidth(dp(density, 210));
    titleView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
    titleView.setMarqueeRepeatLimit(-1);
    titleView.setSelected(true);
    titleView.setIncludeFontPadding(false);
    textCol.addView(titleView);

    TextView artistView = new TextView(context);
    artistView.setTag(tagPrefix + ".artist");
    artistView.setTextColor(0xB8E2E8F0);
    artistView.setTextSize(11.5f);
    artistView.setSingleLine(true);
    artistView.setMaxWidth(dp(density, 210));
    artistView.setEllipsize(TextUtils.TruncateAt.END);
    artistView.setIncludeFontPadding(false);
    LinearLayout.LayoutParams artistLp = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    artistLp.topMargin = dp(density, 1.5f);
    textCol.addView(artistView, artistLp);

    return badge;
  }
}
