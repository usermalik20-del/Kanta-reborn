package ph.kanta.reborn.stage;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import ph.kanta.reborn.core.score.ScoreResultTier;
import ph.kanta.reborn.core.score.ScoreRevealPlan;
import ph.kanta.reborn.R;
import java.util.Locale;
import ph.kanta.reborn.settings.SettingsStore;

/**
 * Post-song score breakdown overlay.
 *
 * <p>Per the KANTA design system (ScoreOverlay behavior is defined by this overlay; the former replica/design/components.md spec was removed as dead design history on 2026-11-30).
 * Shows the presented score and measured pitch/coverage only when input is reportable.
 */
public final class ScoreOverlay extends FrameLayout {

  private static final int ANIM_DURATION_MS = 300;

  /** Extra time after the celebration where the card stays up before fading out on its own. */
  private static final long AUTO_DISMISS_BUFFER_MS = 900;

  private final int rowGapPx;

  private TextView scoreValueView;
  private TextView tierLabelView;
  private android.widget.ImageView presetImageView;
  private LinearLayout breakdownContainer;
  private final SettingsStore presetSettings;
  private TextView closeButton;
  private Runnable onDismiss;

  private boolean isVisible = false;
  private ValueAnimator counter;
  private boolean reducedMotion;
  private final android.os.Handler autoDismissHandler =
      new android.os.Handler(android.os.Looper.getMainLooper());
  private Runnable autoDismiss;

  public ScoreOverlay(Context context) {
    this(context, null);
  }

  public ScoreOverlay(Context context, AttributeSet attrs) {
    super(context, attrs);
    setClipChildren(false);
    setClipToPadding(false);

    float density = context.getResources().getDisplayMetrics().density;
    rowGapPx = (int) (12 * density);

    reducedMotion = isReducedMotion(context);
    presetSettings = new SettingsStore(context);
    initViews(context);
  }

  private void initViews(Context context) {
    float density = context.getResources().getDisplayMetrics().density;
    // No card: the number floats over the stage with a soft shadow, karaoke style.
    LinearLayout container = new LinearLayout(context);
    container.setOrientation(LinearLayout.VERTICAL);
    container.setPadding((int) (8 * density), (int) (8 * density), (int) (8 * density), (int) (8 * density));
    container.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
    FrameLayout.LayoutParams containerParams = new FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
    containerParams.gravity = android.view.Gravity.CENTER;
    addView(container, containerParams);

    // Score value — the hero of the card, big enough to read from the back row.
    scoreValueView = new TextView(context);
    scoreValueView.setTextSize(96);
    scoreValueView.setTextColor(0xFFFFFFFF);
    scoreValueView.setTypeface(null, android.graphics.Typeface.BOLD);
    scoreValueView.setGravity(android.view.Gravity.CENTER);
    scoreValueView.setShadowLayer(12 * density, 0f, 6 * density, 0xCC000000);
    scoreValueView.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null);
    container.addView(scoreValueView);

    // Optional user image for this score tier. It remains hidden when the built-in visual is used.
    presetImageView = new android.widget.ImageView(context);
    presetImageView.setAdjustViewBounds(true);
    presetImageView.setMaxHeight((int) (180 * density));
    container.addView(presetImageView, new LinearLayout.LayoutParams(-1, (int) (120 * density)));

    // Tier label
    tierLabelView = new TextView(context);
    tierLabelView.setTextSize(18);
    tierLabelView.setTypeface(null, android.graphics.Typeface.BOLD);
    tierLabelView.setGravity(android.view.Gravity.CENTER);
    tierLabelView.setPadding(0, (int)(4 * context.getResources().getDisplayMetrics().density), 0, 0);
    container.addView(tierLabelView);

    // Divider
    View divider = new View(context);
    divider.setLayoutParams(new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, (int)(1 * context.getResources().getDisplayMetrics().density)));
    divider.setBackgroundColor(0x66FFFFFF);
    container.addView(divider);

    // Breakdown container
    breakdownContainer = new LinearLayout(context);
    breakdownContainer.setOrientation(LinearLayout.VERTICAL);
    breakdownContainer.setPadding(0, rowGapPx, 0, 0);
    container.addView(breakdownContainer);

    // Close button
    closeButton = new TextView(context);
    closeButton.setText(ph.kanta.reborn.R.string.label_dismiss);
    closeButton.setTextSize(13);
    closeButton.setTextColor(0xFFCCCCCC);
    closeButton.setMinHeight((int) (48 * density));
    closeButton.setPadding((int) (16 * density), (int) (12 * density),
        (int) (16 * density), (int) (12 * density));
    closeButton.setContentDescription(context.getString(R.string.score_result_dismiss));
    closeButton.setGravity(android.view.Gravity.CENTER);
    closeButton.setOnClickListener(v -> dismiss());
    container.addView(closeButton);
  }

  /**
   * Shows the score result: the number counts up, then the band lands under it.
   *
   * <p>Karaoke behaviour: after the celebration runs, the card fades out on its own;
   * the Dismiss tap remains as an early exit.
   *
   * @param celebrationMillis how long the celebration for this score runs
   */
  public void show(StagePresenter.ScoreResult result, long celebrationMillis, Runnable onDismiss) {
    animate().cancel();
    tierLabelView.animate().cancel();
    cancelCounter();
    this.onDismiss = onDismiss;
    this.isVisible = true;
    cancelAutoDismiss();
    autoDismiss = this::dismiss;
    long minVisible =
        Math.max(celebrationMillis, (long) ScoreRevealPlan.COUNT_UP_MILLIS + ScoreRevealPlan.LABEL_MILLIS);
    autoDismissHandler.postDelayed(autoDismiss, minVisible + AUTO_DISMISS_BUFFER_MS);

    final int target = result.overallScore;
    final int tierColor = getTierColor(result.tier);
    // ScoreSink maps matchedSlots into bonusScore and coverage (0..100) * 100
    // into timingScore. These are NOT bonus/timing scores. The source's reportability
    // requires >=20 matched slots and >=10% coverage; use exactly those mapped units.
    // The presenter does not carry the original reportable flag, so this cannot replace
    // source-side eligibility or prevent its already-triggered sound effects.
    boolean reportable = result.bonusScore >= 20 && result.timingScore >= 10 * 100;
    String presetKey = result.tier.name();
    String customLabel = presetSettings.getScorePresetText(presetKey);
    tierLabelView.setText(reportable
        ? (customLabel.isEmpty() ? result.tier.label() : customLabel)
        : getContext().getString(R.string.score_result_unavailable));
    tierLabelView.setTextColor(reportable ? tierColor : 0xFFFFFFFF);
    String imageUri = presetSettings.getScorePresetImage(presetKey);
    presetImageView.setVisibility(reportable && !imageUri.isEmpty() ? VISIBLE : GONE);
    if (reportable && !imageUri.isEmpty()) {
      try (java.io.InputStream input = getContext().getContentResolver().openInputStream(Uri.parse(imageUri))) {
        Bitmap image = input == null ? null : BitmapFactory.decodeStream(input);
        presetImageView.setImageBitmap(image);
      } catch (Exception ignored) { presetImageView.setVisibility(GONE); }
    }
    breakdownContainer.removeAllViews();
    if (reportable) {
      addBreakdownRow(getContext().getString(R.string.score_result_pitch_accuracy),
          Math.round(result.pitchScore / 100f), tierColor, "%");
      addBreakdownRow(getContext().getString(R.string.score_result_melody_coverage),
          Math.round(result.timingScore / 100f), tierColor, "%");
      TextView explanation = new TextView(getContext());
      explanation.setText(R.string.score_result_estimate_note);
      explanation.setTextColor(0xFFE8E8E8);
      explanation.setTextSize(14);
      breakdownContainer.addView(explanation);
    } else {
      TextView explanation = new TextView(getContext());
      explanation.setText(R.string.score_result_unavailable_note);
      explanation.setTextColor(0xFFE8E8E8);
      explanation.setTextSize(14);
      breakdownContainer.addView(explanation);
    }
    scoreValueView.setVisibility(reportable ? VISIBLE : GONE);

    // Animate in
    setAlpha(reducedMotion ? 1f : 0f);
    setScaleX(reducedMotion ? 1f : 0.95f);
    setScaleY(reducedMotion ? 1f : 0.95f);
    setVisibility(VISIBLE);
    animate().cancel();
    animate()
        .alpha(1f)
        .scaleX(1f)
        .scaleY(1f)
        .setDuration(reducedMotion ? 0 : ANIM_DURATION_MS)
        .setListener(null)
        .start();

    cancelCounter();
    if (!reportable) {
      scoreValueView.setText("");
      tierLabelView.setAlpha(1f);
      return;
    }
    if (reducedMotion) {
      // Honour "Reduce Motion": show the finished state without the count-up.
      scoreValueView.setText(String.format(Locale.getDefault(), "%d", target));
      tierLabelView.setAlpha(1f);
      return;
    }
    scoreValueView.setText(String.format(Locale.getDefault(), "%d", ScoreResultTier.FLOOR));
    tierLabelView.setAlpha(0f);
    counter = ValueAnimator.ofFloat(0f, 1f);
    counter.setDuration(ScoreRevealPlan.COUNT_UP_MILLIS);
    counter.addUpdateListener(animation -> {
      if (counter != animation || !isVisible) return;
      float fraction = (float) animation.getAnimatedValue();
      int value = ScoreRevealPlan.value(ScoreResultTier.FLOOR, target, fraction);
      scoreValueView.setText(String.format(Locale.getDefault(), "%d", value));
    });
    counter.addListener(
        new AnimatorListenerAdapter() {
          @Override
          public void onAnimationEnd(Animator animation) {
            if (counter != animation || !isVisible) return;
            counter = null;
            scoreValueView.setText(String.format(Locale.getDefault(), "%d", target));
            tierLabelView
                .animate()
                .alpha(1f)
                .setDuration(ScoreRevealPlan.LABEL_MILLIS)
                .setListener(null)
                .start();
          }
        });
    counter.start();
  }

  private void cancelCounter() {
    if (counter != null) {
      counter.cancel();
      counter = null;
    }
  }

  private void cancelAutoDismiss() {
    if (autoDismiss != null) {
      autoDismissHandler.removeCallbacks(autoDismiss);
      autoDismiss = null;
    }
  }

  private static boolean isReducedMotion(Context context) {
    float scale;
    try {
      scale =
          android.provider.Settings.Global.getFloat(
              context.getContentResolver(),
              android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
              1f);
    } catch (RuntimeException failure) {
      return false;
    }
    return scale == 0f;
  }

  private void addBreakdownRow(String label, int value, int color, String unit) {
    Context ctx = getContext();
    float density = ctx.getResources().getDisplayMetrics().density;

    LinearLayout row = new LinearLayout(ctx);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL);

    TextView labelView = new TextView(ctx);
    labelView.setText(label);
    labelView.setTextSize(16);
    labelView.setTextColor(0xFFE8E8E8);
    labelView.setShadowLayer(8 * density, 0f, 4 * density, 0xCC000000);
    labelView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    labelView.setLayoutParams(new LinearLayout.LayoutParams(
        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

    TextView valueView = new TextView(ctx);
    valueView.setText(String.format(Locale.getDefault(), "%d%s", value, unit));
    valueView.setTextSize(16);
    valueView.setTextColor(color);
    valueView.setTypeface(null, android.graphics.Typeface.BOLD);
    valueView.setShadowLayer(8 * density, 0f, 4 * density, 0xCC000000);
    valueView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    valueView.setGravity(android.view.Gravity.END);
    valueView.setLayoutParams(new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    valueView.setPadding((int)(16 * density), 0, 0, 0);

    row.addView(labelView);
    row.addView(valueView);
    breakdownContainer.addView(row);
  }

  private int getTierColor(ScoreResultTier tier) {
    if (tier == null) return 0xFFCCCCCC;
    switch (tier) {
      case EXCELLENT_SINGER: return 0xFFF6CE77; // brand gold
      case GREAT_SINGER: return 0xFF4DE3F0; // cyan
      case GOOD_SINGER: return 0xFF3DE0A8; // success
      case RISING_STAR: return 0xFFFFB03A; // warning
      default: return 0xFFFF5A6E; // destructive
    }
  }

  /** Dismisses the overlay. */
  public void dismiss() {
    if (!isVisible) return;
    isVisible = false;
    cancelAutoDismiss();
    cancelCounter();
    tierLabelView.animate().cancel();
    animate().cancel();
    if (reducedMotion) {
      setVisibility(GONE);
      if (onDismiss != null) onDismiss.run();
      return;
    }

    animate()
        .alpha(0f)
        .scaleX(0.95f)
        .scaleY(0.95f)
        .setDuration(ANIM_DURATION_MS)
        .setListener(new AnimatorListenerAdapter() {
          @Override
          public void onAnimationEnd(Animator animation) {
            setVisibility(GONE);
            if (onDismiss != null) onDismiss.run();
          }
        })
        .start();
  }

}
