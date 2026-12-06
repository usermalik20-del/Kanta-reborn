package ph.kanta.reborn.stage;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import ph.kanta.reborn.core.score.ScoreResultTier;
import ph.kanta.reborn.core.score.ScoreRevealPlan;
import ph.kanta.reborn.R;
import java.io.File;
import java.util.Locale;
import ph.kanta.reborn.settings.SettingsStore;

/**
 * Post-song score breakdown overlay.
 *
 * <p>Per the KANTA design system (ScoreOverlay behavior is defined by this overlay; the former replica/design/components.md spec was removed as dead design history on 2026-11-30).
 * Shows the presented score and measured pitch/coverage only when input is reportable.
 */
public final class ScoreOverlay extends FrameLayout implements TextureView.SurfaceTextureListener {

  private static final int ANIM_DURATION_MS = 300;

  /** Extra time after the celebration where the card stays up before fading out on its own. */
  private static final long AUTO_DISMISS_BUFFER_MS = 900;

  private final int rowGapPx;

  /**
   * Score background (BGP): the owner-supplied artwork for the finished score's band, or the
   * user's custom tier image when one is set. Decodes off the main thread; the generation
   * guard drops stale results after a quick re-show or dismiss.
   */
  private android.widget.ImageView backgroundView;
  /**
   * Muted band reveal video: the owner-supplied celebration animation for the finished
   * score's band, shown in place of the static BGP. The per-score track (or the user's
   * tier sound) stays the score's audio — the video's own track never plays.
   */
  private TextureView videoView;
  private MediaPlayer videoPlayer;
  /** The video a still-current generation may attach once the surface is ready. */
  private File plannedVideo;
  private int plannedVideoGeneration;
  private int videoGeneration;
  /** Staged by the presenter for the next {@link #show}; consumed there. */
  private File pendingBandVideo;
  private int pendingBandVideoMs;
  private ScoreResultTier currentBandTier;
  private View focusGlow;
  private Bitmap backgroundBitmap;
  private int backgroundGeneration;
  private final java.util.concurrent.Executor backgroundDecode =
      java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "kanta-score-background");
        thread.setDaemon(true);
        return thread;
      });

  private TextView scoreValueView;
  private TextView tierLabelView;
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
    // Score BGP: the owner-supplied band artwork is a transparent die-cut sticker, so it is
    // shown whole (FIT_CENTER) over the stage — a cover crop would clip the wavy border. The
    // sticker's white outline plus the score text's shadows keep the rows readable; no scrim,
    // which would darken the entire stage.
    backgroundView = new android.widget.ImageView(context);
    backgroundView.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
    backgroundView.setVisibility(GONE);
    addView(backgroundView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

    // The reveal video is a full-bleed 16:9 animation; it sits where the static sticker
    // sits and is replaced by (not layered over) it for its band.
    videoView = new TextureView(context);
    videoView.setOpaque(false);
    videoView.setSurfaceTextureListener(this);
    videoView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    videoView.setVisibility(GONE);
    addView(videoView, 1, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

    // The score block floats over the band artwork. The artwork is busy and bright at its
    // centre (the singer), so a soft radial spotlight — dark only at the centre where the
    // rows sit, fading to transparent — keeps them readable. It avoids the hard band edges a
    // container-sized panel leaves across the sticker, and unlike a full-screen scrim it does
    // not flatten the stage or the sticker's outer artwork.
    focusGlow = new View(context);
    android.graphics.drawable.GradientDrawable glow =
        new android.graphics.drawable.GradientDrawable();
    glow.setColors(new int[] {0x66000000, 0x00000000});
    glow.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
    glow.setGradientCenter(0.5f, 0.5f);
    glow.setGradientRadius((int) (340 * density));
    focusGlow.setBackground(glow);
    focusGlow.setVisibility(GONE);
    addView(focusGlow, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

    // No card: the number floats over the stage with a soft shadow, karaoke style.
    LinearLayout container = new LinearLayout(context);
    container.setOrientation(LinearLayout.VERTICAL);
    container.setPadding(
        (int) (16 * density), (int) (16 * density), (int) (16 * density), (int) (16 * density));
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
    stopVideo();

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
    // Score BGP: the user's custom tier image overrides the built-in band artwork. It takes
    // the full background, so the small inline slot no longer duplicates it.
    final String imageUri = presetSettings.getScorePresetImage(presetKey);
    final int generation = ++backgroundGeneration;
    final File bandVideo = pendingBandVideo;
    final int bandVideoMs = pendingBandVideoMs;
    pendingBandVideo = null;
    pendingBandVideoMs = 0;
    currentBandTier = result.tier;
    // The reveal video is full-bleed celebration art, so when it plays the card stays up
    // for the whole video instead of the shorter celebration choreography. A custom tier
    // image or a band without a video keeps the shorter timing.
    boolean videoPlanned =
        reportable && bandVideo != null && (imageUri == null || imageUri.isEmpty());
    long minVisible =
        Math.max(celebrationMillis, (long) ScoreRevealPlan.COUNT_UP_MILLIS + ScoreRevealPlan.LABEL_MILLIS);
    if (videoPlanned && bandVideoMs > 0) minVisible = Math.max(minVisible, bandVideoMs);
    autoDismissHandler.postDelayed(autoDismiss, minVisible + AUTO_DISMISS_BUFFER_MS);
    if (!reportable) {
      showBackground(null);
    } else if (imageUri != null && !imageUri.isEmpty()) {
      backgroundDecode.execute(() -> {
        Bitmap decoded = decodeBgpFromUri(imageUri);
        post(() -> {
          if (generation == backgroundGeneration) showBackground(decoded);
        });
      });
    } else if (bandVideo != null) {
      startBandVideo(bandVideo);
    } else {
      final int res = backgroundResForTier(result.tier);
      backgroundDecode.execute(() -> {
        Bitmap decoded = BitmapFactory.decodeResource(getResources(), res);
        post(() -> {
          if (generation == backgroundGeneration) showBackground(decoded);
        });
      });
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
    focusGlow.setVisibility(VISIBLE);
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

  /**
   * Decodes a user-selected tier image on the decode thread. The result is capped so an
   * oversized pick can't OOM when stretched full-bleed.
   */
  private Bitmap decodeBgpFromUri(String uri) {
    try (java.io.InputStream input =
        getContext().getContentResolver().openInputStream(Uri.parse(uri))) {
      if (input == null) return null;
      BitmapFactory.Options bounds = new BitmapFactory.Options();
      bounds.inJustDecodeBounds = true;
      BitmapFactory.decodeStream(input, null, bounds);
      int targetPx = Math.max(getWidth(), getHeight());
      if (targetPx <= 0) targetPx = 1080;
      int sample = 1;
      while (Math.max(bounds.outWidth, bounds.outHeight) / sample > targetPx * 2) sample *= 2;
      try (java.io.InputStream full =
          getContext().getContentResolver().openInputStream(Uri.parse(uri))) {
        if (full == null) return null;
        BitmapFactory.Options scaled = new BitmapFactory.Options();
        scaled.inSampleSize = sample;
        return BitmapFactory.decodeStream(full, null, scaled);
      }
    } catch (Exception ignored) {
      return null;
    }
  }

  /** Built-in BGP artwork per result band, matched to the owner-supplied score set. */
  private static int backgroundResForTier(ScoreResultTier tier) {
    switch (tier) {
      case EXCELLENT_SINGER: return R.drawable.score_bg_100;
      case GREAT_SINGER: return R.drawable.score_bg_90;
      case GOOD_SINGER: return R.drawable.score_bg_80;
      case RISING_STAR: return R.drawable.score_bg_65;
      default: return R.drawable.score_bg_50;
    }
  }

  /** Applies a decoded BGP (main thread only); the previous bitmap is released. */
  private void showBackground(Bitmap bitmap) {
    if (backgroundBitmap != null && backgroundBitmap != bitmap) backgroundBitmap.recycle();
    backgroundBitmap = bitmap;
    backgroundView.setVisibility(bitmap == null ? GONE : VISIBLE);
    if (bitmap != null) backgroundView.setImageBitmap(bitmap);
  }

  /** Drops any pending decode and clears the BGP. */
  private void hideBackground() {
    backgroundGeneration++;
    if (backgroundBitmap != null) {
      backgroundBitmap.recycle();
      backgroundBitmap = null;
    }
    backgroundView.setVisibility(GONE);
  }

  /**
   * Stages the band reveal video for the next {@link #show}; a null file (band without a
   * video) keeps the static background. The video always plays muted — the per-score
   * track or the user's tier sound is the score's audio.
   */
  public void setBandVideo(File file, int durationMs) {
    pendingBandVideo = file;
    pendingBandVideoMs = Math.max(0, durationMs);
  }

  private void startBandVideo(File file) {
    plannedVideo = file;
    plannedVideoGeneration = ++videoGeneration;
    // The art is full-bleed 16:9; on a non-16:9 stage the aspect fit letterboxes it, so
    // the bars stay clean black instead of showing the lyrics behind the overlay.
    setBackgroundColor(0xFF000000);
    backgroundView.setVisibility(GONE);
    videoView.setVisibility(VISIBLE);
    if (videoView.isAvailable() && videoView.getSurfaceTexture() != null)
      attachVideoPlayer(file, plannedVideoGeneration, videoView.getSurfaceTexture());
  }

  private void attachVideoPlayer(File file, int generation, SurfaceTexture surfaceTexture) {
    MediaPlayer player = new MediaPlayer();
    // The per-score track (or the user's tier sound) is the score's audio; the reveal
    // video's embedded track must never double it.
    player.setVolume(0f, 0f);
    player.setSurface(new Surface(surfaceTexture));
    player.setOnPreparedListener(
        p -> {
          if (generation != videoGeneration) return;
          try {
            p.start();
          } catch (RuntimeException failure) {
            p.release();
            if (videoPlayer == p) {
              videoPlayer = null;
            }
            showBandFallback();
          }
        });
    player.setOnErrorListener(
        (p, what, extra) -> {
          if (generation != videoGeneration) return true;
          p.release();
          if (videoPlayer == p) {
            videoPlayer = null;
          }
          showBandFallback();
          return true;
        });
    player.setOnCompletionListener(
        p -> {
          // The card holds the last frame until it dismisses; the player is released now.
          p.release();
          if (videoPlayer == p) {
            videoPlayer = null;
          }
        });
    try {
      player.setDataSource(file.getAbsolutePath());
      player.prepareAsync();
    } catch (Exception failure) {
      player.release();
      if (generation == videoGeneration) showBandFallback();
      return;
    }
    videoPlayer = player;
  }

  /** A band whose video failed still gets its static background — the reveal never goes dark. */
  private void showBandFallback() {
    videoView.setVisibility(GONE);
    if (currentBandTier == null) return;
    final int generation = ++backgroundGeneration;
    final int res = backgroundResForTier(currentBandTier);
    backgroundDecode.execute(() -> {
      Bitmap decoded = BitmapFactory.decodeResource(getResources(), res);
      post(() -> {
        if (generation == backgroundGeneration) showBackground(decoded);
      });
    });
  }

  private void stopVideo() {
    videoGeneration++;
    plannedVideo = null;
    if (videoPlayer != null) {
      try {
        videoPlayer.release();
      } catch (RuntimeException ignored) {
      }
      videoPlayer = null;
    }
    if (videoView.getVisibility() != GONE) videoView.setVisibility(GONE);
    setBackgroundColor(0);
  }

  @Override
  protected void onDetachedFromWindow() {
    super.onDetachedFromWindow();
    stopVideo();
  }

  @Override
  public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
    // The surface becomes ready when the view turns visible; start if a video is still
    // planned for this generation (it may have been requested before the first layout).
    if (plannedVideo != null && plannedVideoGeneration == videoGeneration
        && videoView.getVisibility() == VISIBLE) {
      attachVideoPlayer(plannedVideo, videoGeneration, st);
    }
  }

  @Override
  public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {
  }

  @Override
  public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
    stopVideo();
    return true;
  }

  @Override
  public void onSurfaceTextureUpdated(SurfaceTexture st) {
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
    hideBackground();
    stopVideo();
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
