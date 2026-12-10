package ph.kanta.reborn.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import ph.kanta.reborn.R;

import java.util.HashSet;
import java.util.Set;

/** The inset KANTA surfaces used by Menu and its grouped destinations, not by Stage. */
public final class MenuSurface {
  public static final int SECONDARY = KantaTheme.TEXT_SECONDARY;
  private static final int ACCENT = KantaTheme.PRIMARY_CYAN;
  private static final int RIPPLE = 0x4029D9FF;
  // Material 3 (M3) tokens ported from the Kanta Menu M3 Redesign package.
  public static final int M3_BG = 0xFF080E1A;
  public static final int M3_CARD = 0xFF0B1424;
  public static final int M3_HAIRLINE = 0x1AFFFFFF;
  public static final int M3_DIVIDER = 0xFF1E293B;
  public static final int M3_HEADLINE = 0xFFF1F5F9;
  public static final int M3_SECONDARY = 0xFF94A3B8;
  public static final int M3_MUTED = 0xFF64748B;
  public static final int M3_CYAN = 0xFF22D3EE;
  public static final int M3_EMERALD = 0xFF34D399;
  public static final int M3_AMBER = 0xFFFBBF24;
  public static final int M3_BLUE = 0xFF60A5FA;
  public static final int M3_VIOLET = 0xFFA78BFA;

  private MenuSurface() {}

  public static GradientDrawable background() {
    return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[]{KantaTheme.BG_ELEVATED, KantaTheme.BG_MAIN, KantaTheme.SURFACE});
  }

  public static LinearLayout header(Context context, String title, String backLabel, String backTag,
      Runnable onBack) {
    LinearLayout header = column(context);
    header.setPadding(dp(context, 18), dp(context, 8), dp(context, 18), dp(context, 16));
    header.addView(backButton(context, backLabel, backTag, onBack),
        new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.topMargin = dp(context, 10);
    header.addView(heading(context, title, 34, 0), params);
    return header;
  }

  public static ImageButton backButton(Context context, String label, String tag, Runnable onBack) {
    ImageButton back = iconAction(context, R.drawable.kanta_menu_back, label);
    back.setTag(tag);
    back.setOnClickListener(v -> onBack.run());
    return back;
  }

  public static LinearLayout section(LinearLayout parent, String title) {
    return section(parent, title, 0);
  }

  /**
   * Foldable menu section: tapping the heading folds or unfolds the whole card so sections
   * stop taking space while they are not in use. Sections open expanded, and a fold lasts
   * for this app session only. Callers add their rows to the returned content container.
   */
  public static LinearLayout section(LinearLayout parent, String title, int iconResource) {
    Context context = parent.getContext();
    LinearLayout card = column(context);
    card.setBackground(KantaTheme.edgeLitCard(context.getResources().getDisplayMetrics().density));
    int padding = dp(context, 16);
    card.setPadding(padding, padding, padding, padding);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.setMargins(dp(context, 14), 0, dp(context, 14), dp(context, 16));
    parent.addView(card, params);
    TextView heading = heading(context, title, 19, iconResource);
    LinearLayout headingRow = new LinearLayout(context);
    headingRow.setOrientation(LinearLayout.HORIZONTAL);
    headingRow.setGravity(Gravity.CENTER_VERTICAL);
    headingRow.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView chevron = new ImageView(context);
    chevron.setImageResource(R.drawable.kanta_submenu_next);
    chevron.setColorFilter(KantaTheme.TEXT_SECONDARY);
    chevron.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    headingRow.addView(chevron, new LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)));
    card.addView(headingRow);
    LinearLayout content = column(context);
    card.addView(content);
    foldState(headingRow, content, chevron, context, title);
    return content;
  }

  /** Sections the user has folded this session; a fold re-expands on the next launch. */
  private static final Set<String> foldedSections = new HashSet<>();

  private static void foldState(LinearLayout headingRow, LinearLayout content, ImageView chevron,
      Context context, String title) {
    String key = "kanta.fold." + title;
    boolean folded = foldedSections.contains(key);
    content.setVisibility(folded ? View.GONE : View.VISIBLE);
    chevron.setRotation(folded ? 0f : 90f);
    headingRow.setMinimumHeight(dp(context, 48));
    headingRow.setClickable(true);
    headingRow.setFocusable(true);
    headingRow.setContentDescription((folded ? "Expand " : "Collapse ") + title);
    headingRow.setOnClickListener(v -> {
      boolean nowFolded = content.getVisibility() == View.VISIBLE;
      if (nowFolded) foldedSections.add(key);
      else foldedSections.remove(key);
      content.setVisibility(nowFolded ? View.GONE : View.VISIBLE);
      chevron.setRotation(nowFolded ? 0f : 90f);
      headingRow.setContentDescription((nowFolded ? "Expand " : "Collapse ") + title);
    });
  }

  public static TextView heading(Context context, String title, int sp, int iconResource) {
    TextView heading = KantaTheme.gradientTitle(context, title, sp);
    setLeadingIcon(heading, iconResource);
    heading.setCompoundDrawableTintList(ColorStateList.valueOf(ACCENT));
    ViewCompat.setAccessibilityHeading(heading, true);
    return heading;
  }

  public static TextView detail(Context context, String text) {
    TextView detail = label(context, text, 14, KantaTheme.TEXT_PERIWINKLE, false);
    detail.setPadding(0, dp(context, 4), 0, dp(context, 8));
    return detail;
  }

  public static View row(Context context, String title, String detail, int iconResource, String tag,
      Runnable action) {
    LinearLayout row = new LinearLayout(context);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(context, 56));
    row.setPaddingRelative(dp(context, 6), dp(context, 8), dp(context, 6), dp(context, 8));
    row.setBackground(ripple(surface(context, 12, Color.TRANSPARENT, 0),
        shape(context, Color.WHITE, 12, 0)));
    row.setTag(tag);
    row.setContentDescription(title + ". " + detail);
    row.setFocusable(true);
    row.setOnClickListener(v -> action.run());
    ImageView icon = icon(context, iconResource, 7);
    LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(context, 36), dp(context, 36));
    iconParams.setMarginEnd(dp(context, 12));
    row.addView(icon, iconParams);
    LinearLayout labels = column(context);
    labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    labels.addView(label(context, title, 16, Color.WHITE, true));
    labels.addView(label(context, detail, 13, KantaTheme.TEXT_PERIWINKLE, false));
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView chevron = new ImageView(context);
    chevron.setImageResource(R.drawable.kanta_submenu_next);
    chevron.setColorFilter(SECONDARY);
    chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    row.addView(chevron, new LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)));
    return row;
  }

  /** M3 squircle tint well (40dp, 12% tint) around a 24dp monochrome icon. */
  public static LinearLayout squircle(Context context, int iconResource, int tint) {
    LinearLayout well = new LinearLayout(context);
    well.setGravity(Gravity.CENTER);
    GradientDrawable fill = new GradientDrawable();
    fill.setColor(((int) (0.12f * 255) << 24) | (tint & 0x00FFFFFF));
    fill.setCornerRadius(dp(context, 12));
    well.setBackground(fill);
    ImageView icon = icon(context, iconResource, 0);
    icon.setColorFilter(tint);
    icon.setPadding(0, 0, 0, 0);
    well.addView(icon, new LinearLayout.LayoutParams(dp(context, 24), dp(context, 24)));
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(context, 40), dp(context, 40));
    params.setMarginEnd(dp(context, 12));
    well.setLayoutParams(params);
    return well;
  }

  /** M3 emerald/cyan status pill (dot + label) used on hub value rows. */
  public static LinearLayout statusPill(Context context, int dotColor, int pillResource, String label) {
    LinearLayout pill = new LinearLayout(context);
    pill.setGravity(Gravity.CENTER_VERTICAL);
    pill.setPadding(dp(context, 8), dp(context, 4), dp(context, 10), dp(context, 4));
    pill.setBackgroundResource(pillResource);
    View dot = new View(context);
    GradientDrawable dotShape = new GradientDrawable();
    dotShape.setColor(dotColor);
    dotShape.setShape(GradientDrawable.OVAL);
    pill.addView(dot, new LinearLayout.LayoutParams(dp(context, 6), dp(context, 6)));
    TextView text = new TextView(context);
    text.setText(label);
    text.setTextSize(10.5f);
    text.setTextColor(0xFFD1D5DB);
    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
    tp.leftMargin = dp(context, 6);
    pill.addView(text, tp);
    return pill;
  }

  public static ImageView icon(Context context, int resource, int inset) {
    ImageView icon = new ImageView(context);
    icon.setImageResource(resource);
    icon.setColorFilter(ACCENT);
    icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    int padding = dp(context, inset);
    icon.setPadding(padding, padding, padding, padding);
    icon.setBackground(shape(context, KantaTheme.SURFACE_ELEVATED, 10, 0));
    return icon;
  }

  /** M3 hub row: squircle tint well + title/detail + muted chevron, 64dp tap target. */
  public static LinearLayout m3Row(Context context, String title, String detail, int iconResource,
      int tint, String tag, Runnable action) {
    LinearLayout row = new LinearLayout(context);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(context, 64));
    row.setPaddingRelative(dp(context, 4), dp(context, 10), dp(context, 6), dp(context, 10));
    row.setBackground(ripple(surface(context, 12, Color.TRANSPARENT, 0),
        shape(context, Color.WHITE, 12, 0)));
    row.setTag(tag);
    row.setContentDescription(title + ". " + detail);
    row.setFocusable(true);
    row.setOnClickListener(v -> action.run());
    row.addView(squircle(context, iconResource, tint));
    LinearLayout labels = column(context);
    labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    labels.addView(label(context, title, 16, M3_HEADLINE, true));
    labels.addView(label(context, detail, 13, M3_SECONDARY, false));
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView chevron = new ImageView(context);
    chevron.setImageResource(R.drawable.kanta_submenu_next);
    chevron.setColorFilter(M3_MUTED);
    chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    row.addView(chevron, new LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)));
    return row;
  }

  /** Optional compound glyph: the existing label remains the only spoken label. */
  public static void setLeadingIcon(TextView view, int iconResource) {
    Context context = view.getContext();
    Drawable glyph = glyph(context, iconResource);
    view.setCompoundDrawablesRelative(glyph, null, null, null);
    view.setCompoundDrawablePadding(dp(context, 8));
  }

  public static void actionStyle(Button button, boolean primary) {
    Context context = button.getContext();
    // 26dp made tall stacked CTAs into fused pill blobs (radius > half the
    // button height on dense displays); 14dp keeps a clean rounded rectangle.
    int radius = primary ? 14 : 12;
    GradientDrawable normal = primary ? primarySurface(context, radius, 0)
        : shape(context, KantaTheme.SURFACE_ELEVATED, radius, 0xFF2B4776);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[]{-android.R.attr.state_enabled},
        shape(context, KantaTheme.SURFACE_ELEVATED, radius, KantaTheme.BORDER));
    states.addState(new int[]{android.R.attr.state_focused}, primary
        ? primarySurface(context, radius, KantaTheme.TEXT_PRIMARY)
        : focusShape(context, KantaTheme.SURFACE_ELEVATED, radius));
    states.addState(new int[]{android.R.attr.state_selected},
        shape(context, KantaTheme.SURFACE, radius, ACCENT));
    states.addState(new int[]{}, normal);
    button.setBackgroundTintList(null);
    button.setBackground(new RippleDrawable(ColorStateList.valueOf(primary ? 0x33050B18 : RIPPLE), states, null));
    button.setTextColor(actionColors(primary ? KantaTheme.BG_MAIN : KantaTheme.TEXT_PRIMARY,
        primary ? KantaTheme.BG_MAIN : ACCENT));
    button.setCompoundDrawableTintList(actionColors(primary ? KantaTheme.BG_MAIN : ACCENT,
        primary ? KantaTheme.BG_MAIN : ACCENT));
    button.setMinHeight(dp(context, 48));
    button.setMinimumHeight(dp(context, 48));
    button.setFocusable(true);
    if (primary) button.setGravity(Gravity.CENTER);
  }

  /** Existing icon-only controls (e.g. PDF page and zoom); callers supply the spoken label. */
  public static ImageButton iconAction(Context context, int iconResource, String description) {
    ImageButton button = new ImageButton(context);
    button.setImageDrawable(glyph(context, iconResource));
    button.setImageTintList(actionColors(ACCENT, ACCENT));
    button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    button.setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));
    button.setBackground(ripple(surface(context, 12, KantaTheme.SURFACE_ELEVATED, KantaTheme.BORDER), null));
    button.setMinimumHeight(dp(context, 48));
    button.setContentDescription(description);
    button.setFocusable(true);
    return button;
  }

  /** Selected artwork keeps its border; the brighter focus ring is a separate state. */
  static void tileStyle(View tile, boolean selected) {
    Context context = tile.getContext();
    tile.setBackground(ripple(surface(context, 13, selected ? KantaTheme.SURFACE_ELEVATED : KantaTheme.SURFACE,
        selected ? ACCENT : KantaTheme.BORDER), null));
  }

  private static Drawable glyph(Context context, int iconResource) {
    if (iconResource == 0) return null;
    Drawable glyph = context.getDrawable(iconResource).mutate();
    int size = dp(context, 20);
    glyph.setBounds(0, 0, size, size);
    return glyph;
  }

  private static ColorStateList actionColors(int normal, int selected) {
    return new ColorStateList(new int[][]{{-android.R.attr.state_enabled},
        {android.R.attr.state_selected}, {}}, new int[]{SECONDARY, selected, normal});
  }

  private static GradientDrawable primarySurface(Context context, int radius, int stroke) {
    // The website's CTA: warm gold pill with dark text.
    GradientDrawable drawable = KantaTheme.gradientDrawable(KantaTheme.ACCENT_GOLD, 0xFFF0B352,
        radius, context.getResources().getDisplayMetrics().density);
    if (stroke != 0) drawable.setStroke(dp(context, 2), stroke);
    return drawable;
  }

  private static GradientDrawable focusShape(Context context, int color, int radius) {
    return KantaTheme.backgroundDrawable(color, radius, KantaTheme.TEXT_PRIMARY, 2,
        context.getResources().getDisplayMetrics().density);
  }

  private static StateListDrawable surface(Context context, int radius, int fill, int stroke) {
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[]{-android.R.attr.state_enabled},
        shape(context, KantaTheme.SURFACE, radius, KantaTheme.BORDER));
    states.addState(new int[]{android.R.attr.state_focused},
        focusShape(context, fill == Color.TRANSPARENT ? KantaTheme.SURFACE_ELEVATED : fill, radius));
    states.addState(new int[]{}, shape(context, fill, radius, stroke));
    return states;
  }

  public static TextView label(Context context, String text, int sp, int color, boolean bold) {
    TextView label = new TextView(context);
    label.setText(text);
    label.setTextSize(sp);
    label.setTextColor(color);
    if (bold) label.setTypeface(null, Typeface.BOLD);
    return label;
  }

  private static LinearLayout column(Context context) {
    LinearLayout layout = new LinearLayout(context);
    layout.setOrientation(LinearLayout.VERTICAL);
    return layout;
  }

  private static GradientDrawable shape(Context context, int color, int radius, int stroke) {
    return KantaTheme.backgroundDrawable(color, radius, stroke, stroke == 0 ? 0 : 1,
        context.getResources().getDisplayMetrics().density);
  }

  private static RippleDrawable ripple(Drawable content, Drawable mask) {
    return new RippleDrawable(ColorStateList.valueOf(RIPPLE), content, mask);
  }

  private static int dp(Context context, int dp) {
    return Math.round(dp * context.getResources().getDisplayMetrics().density);
  }
}
