package ph.kanta.reborn.stage;

import ph.kanta.reborn.stage.StagePresenter.CountdownListener;
import ph.kanta.reborn.R;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sticker countdown: a Filipino sticker burst per second (1 ASTIG!, 2 SULT!, 3 CHAROT!,
 * 4 PETMALU!, 5 LODS!) followed by the SUGOD! GO! burst.
 *
 * <p>Replaces the previous numeric-ring badge. The artwork is decoded off the main thread
 * on first use; until a step's bitmap is ready (or for counts above five, which have no art)
 * the step falls back to a plain text glyph so the countdown never shows an empty stage.
 *
 * <p>Completion requests playback; the final cue stays visible until the owner dismisses it
 * on start acknowledgement, failure, or cancellation.
 */
public final class CountdownStage extends View {

  /** Square window size for the window-hosted (PiP) cue; the embedded stage uses full layers. */
  public static final int BADGE_SIZE_DP = 152;

  /** Sticker art per countdown second, 5 down to 1. Index 0 is the GO burst. */
  private static final int[] ART_FOR_SECOND = {
      R.drawable.countdown_go,
      R.drawable.countdown_s1,
      R.drawable.countdown_s2,
      R.drawable.countdown_s3,
      R.drawable.countdown_s4,
      R.drawable.countdown_s5
  };

  private static final String[] STEP_DESCRIPTIONS = {
      "Go, sugod", "1, astig", "2, sult", "3, charot", "4, petmalu", "5, lods"
  };

  private static final int STEP_DURATION_MS = 800;
  private static final int REDUCED_STEP_MS = 500;

  private final Paint fallbackTextPaint;
  private final Paint confettiPaint;
  private final Paint artPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
  private final Typeface numberTypeface = Typeface.create("sans-serif-black", Typeface.BOLD);

  /** Off-main decode pipeline. Lazily created; released when the view detaches. */
  private volatile ExecutorService decodeExecutor;
  /** Decoded art keyed by ART_FOR_SECOND index; null slot = not decoded yet. */
  private final Bitmap[] art = new Bitmap[ART_FOR_SECOND.length];
  /** True while a decode for that slot is queued or running (one decode per slot). */
  private final boolean[] decoding = new boolean[ART_FOR_SECOND.length];
  /** Bumped by release(); a completion from an older generation is never installed. */
  private int artGeneration;

  private ValueAnimator currentAnimator;
  private CountdownListener listener;
  private boolean reducedMotion = false;
  private boolean running = false;
  /** The sticker countdown can be switched off from the lyrics editor; the
   *  countdown itself (animator and listener) always keeps running. */
  private boolean visualsEnabled = true;

  public void setVisualsEnabled(boolean enabled) {
    // A countdown is an explicit playback cue. Do not let the periodic stage
    // refresh hide it after start(); cancellation owns its lifetime.
    if (!enabled && running) return;
    if (visualsEnabled == enabled) return;
    visualsEnabled = enabled;
    if (!enabled) release();
    else decodeCountdownArt();
    invalidate();
  }

  /** True while a countdown cue is active, including its final GO hold. */
  public boolean isRunning() {
    return running || getVisibility() == VISIBLE;
  }

  private int maxSeconds = 4;
  private int currentStep = 0; // counts down: maxSeconds..1, then 0 = "Go", -1 = final hold
  private float stepProgress = 0f;

  private final Runnable reducedStep =
      new Runnable() {
        @Override
        public void run() {
          if (!running) return;
          currentStep--;
          stepProgress = 0f;
          scheduleStep();
        }
      };

  public CountdownStage(Context context) {
    this(context, null);
  }

  public CountdownStage(Context context, AttributeSet attrs) {
    super(context, attrs);
    setWillNotDraw(false);
    reducedMotion = isReducedMotionEnabled(context);

    fallbackTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    fallbackTextPaint.setTextAlign(Paint.Align.CENTER);
    fallbackTextPaint.setFakeBoldText(true);
    fallbackTextPaint.setColor(0xFFFFFFFF);

    confettiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    confettiPaint.setStyle(Paint.Style.FILL);
  }

  private boolean isReducedMotionEnabled(Context context) {
    float scale =
        android.provider.Settings.Global.getFloat(
            context.getContentResolver(),
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f);
    return scale == 0f;
  }

  private int artIndexForStep(int step) {
    if (step >= 1 && step <= ART_FOR_SECOND.length - 1) return step; // s1..s5
    if (step == 0 || step < 0) return 0;                              // go burst
    return -1;                                                         // above five: text fallback
  }

  /** Decodes the artwork the running countdown can reach, never while it is hidden. */
  private void decodeCountdownArt() {
    if (!visualsEnabled || getVisibility() != VISIBLE || !isAttachedToWindow()) return;
    for (int index = 0; index <= Math.min(maxSeconds, ART_FOR_SECOND.length - 1); index++) {
      decodeArt(index);
    }
  }

  private void decodeArt(final int index) {
    int generation;
    ExecutorService executor;
    synchronized (this) {
      // One decode per slot: a queued or running job owns it until it completes.
      if (index < 0 || art[index] != null || decoding[index]) return;
      if (decodeExecutor == null) {
        decodeExecutor = Executors.newSingleThreadExecutor(runnable -> {
          Thread thread = new Thread(runnable, "kanta-countdown-decode");
          thread.setDaemon(true);
          return thread;
        });
      }
      decoding[index] = true;
      generation = artGeneration;
      executor = decodeExecutor;
    }
    try {
      executor.execute(() -> decodeArtwork(index, generation));
    } catch (java.util.concurrent.RejectedExecutionException released) {
      // Detach released the worker between the claim and the submit.
      synchronized (this) {
        decoding[index] = false;
      }
    }
  }

  private void decodeArtwork(int index, int generation) {
    Bitmap decoded = null;
    try {
      decoded = BitmapFactory.decodeResource(getResources(), ART_FOR_SECOND[index], null);
      if (decoded == null) return;
      boolean install = false;
      synchronized (this) {
        if (artGeneration == generation && art[index] == null) {
          art[index] = decoded;
          install = true;
        }
      }
      if (install) {
        if (isAttachedToWindow()) post(this::invalidate);
      } else {
        decoded.recycle();
      }
    } catch (RuntimeException decodeFailure) {
      // Broken artwork must not take the stage down with it.
      if (decoded != null) decoded.recycle();
    } finally {
      synchronized (this) {
        decoding[index] = false;
      }
    }
  }

  /**
   * Fences queued or completed work and releases the retained artwork. Views are
   * discarded when they detach; a later view builds its own executor lazily.
   */
  private void release() {
    ExecutorService executor;
    Bitmap[] retained;
    synchronized (this) {
      artGeneration++;
      executor = decodeExecutor;
      decodeExecutor = null;
      java.util.Arrays.fill(decoding, false);
      retained = art.clone();
      java.util.Arrays.fill(art, null);
    }
    if (executor != null) executor.shutdownNow();
    for (Bitmap bitmap : retained) {
      if (bitmap != null) bitmap.recycle();
    }
  }

  /** Starts the countdown. A non-positive request falls back to the KANTA default of four. */
  public void start(int countdownSeconds, CountdownListener listener) {
    start(countdownSeconds, listener, true);
  }

  /** Starts the timer, optionally suppressing the large sticker when lyrics are visible. */
  public void start(int countdownSeconds, CountdownListener listener, boolean showVisuals) {
    cancel();
    this.listener = listener;
    // When timed lyrics are present, LyricStage owns the small countdown dots. The large
    // sticker remains as a timer-only overlay so it cannot cover the lyric lines.
    visualsEnabled = showVisuals;
    this.maxSeconds =
        countdownSeconds <= 0 ? 4 : Math.min(9, Math.max(1, countdownSeconds));
    this.currentStep = this.maxSeconds;
    this.stepProgress = 0f;
    this.running = true;
    setVisibility(VISIBLE);
    // Only the steps this countdown can reach; never decode while hidden.
    decodeCountdownArt();
    updateDescription();
    invalidate();
    scheduleStep();
  }

  private void updateDescription() {
    int index = artIndexForStep(currentStep);
    setContentDescription(index >= 0 ? STEP_DESCRIPTIONS[index] : String.valueOf(currentStep));
  }

  private void scheduleStep() {
    if (!running) return;
    if (currentStep < 0) {
      finish();
      return;
    }
    if (currentStep >= 1 && currentStep <= maxSeconds && listener != null) {
      // Contract keeps "remaining" semantics: countdown ticks report remaining seconds.
      listener.onTick(currentStep);
    }
    updateDescription();
    if (reducedMotion) {
      invalidate();
      postDelayed(reducedStep, REDUCED_STEP_MS);
      return;
    }

    if (currentAnimator != null) {
      currentAnimator.cancel();
      currentAnimator = null;
    }
    currentAnimator = ValueAnimator.ofFloat(0f, 1f);
    currentAnimator.setDuration(STEP_DURATION_MS);
    currentAnimator.setInterpolator(new DecelerateInterpolator());
    currentAnimator.addUpdateListener(
        animation -> {
          stepProgress = (float) animation.getAnimatedValue();
          invalidate();
        });
    currentAnimator.addListener(
        new AnimatorListenerAdapter() {
          @Override
          public void onAnimationEnd(Animator animation) {
            if (!running) return;
            currentAnimator = null;
            currentStep--;
            stepProgress = 0f;
            scheduleStep();
          }
        });
    currentAnimator.start();
  }

  private void finish() {
    running = false;
    currentStep = -1; // final "Go" hold
    stepProgress = 1f;
    updateDescription();
    invalidate();
    CountdownListener finished = listener;
    listener = null;
    if (finished != null) finished.onComplete();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (!visualsEnabled) return;

    int w = getWidth();
    int h = getHeight();
    if (w <= 0 || h <= 0) return;

    float cx = w / 2f;
    float cy = h / 2f;
    int index = artIndexForStep(currentStep);

    Bitmap bitmap = index >= 0 ? art[index] : null;
    if (bitmap != null) {
      float size = Math.min(w, h) * 0.78f;
      float scale = size / bitmap.getWidth();
      // Pop-in: the burst lands at 118% and settles to 100% over the first half of the step.
      float settle = reducedMotion ? 1f : Math.min(1f, stepProgress / 0.5f);
      float eased = settle * settle * (3f - 2f * settle);
      float pop = 1.18f - 0.18f * eased;
      float tilt = reducedMotion ? 0f : (1f - eased) * -4f;
      if (index == 0) {
        // The GO burst overshoots slightly for a stronger finish.
        pop = 0.85f + 0.23f * eased;
        tilt = (1f - eased) * 3f;
      }
      canvas.save();
      canvas.translate(cx, cy);
      canvas.rotate(tilt);
      // drawBitmap(left, top) keeps the bitmap's native size: scale the canvas,
      // not just its offset, so all hosts show the whole centered sticker.
      canvas.scale(scale * pop, scale * pop);
      canvas.drawBitmap(bitmap, -bitmap.getWidth() / 2f, -bitmap.getHeight() / 2f,
          artPaint);
      canvas.restore();
      if (index == 0 && !reducedMotion) {
        drawConfetti(canvas, cx, cy, Math.min(w, h) * 0.40f, stepProgress);
      }
      return;
    }

    // Fallback: no art for this step yet (first decode) or a count above five.
    String label;
    int color;
    if (currentStep > 0) {
      label = String.valueOf(currentStep);
      color = 0xFFFFFFFF;
    } else if (currentStep == 0) {
      label = "Go";
      color = 0xFF00F0FF;
    } else {
      label = "Kanta \uD83C\uDFA4";
      color = 0xFF00F0FF;
    }
    float density = getResources().getDisplayMetrics().density;
    fallbackTextPaint.setTypeface(numberTypeface);
    fallbackTextPaint.setTextSize(64f * density);
    fallbackTextPaint.setColor(color);
    Paint.FontMetrics metrics = fallbackTextPaint.getFontMetrics();
    float baseline = cy - (metrics.ascent + metrics.descent) / 2f;
    canvas.drawText(label, cx, baseline, fallbackTextPaint);
  }

  private void drawConfetti(Canvas canvas, float cx, float cy, float radius, float progress) {
    int[] colors = {0xFFFF3D8B, 0xFF00F0FF, 0xFFFFD24A, 0xFFA24BFF};
    float density = getResources().getDisplayMetrics().density;
    float eased = (float) Math.sin(progress * Math.PI / 2f);
    for (int i = 0; i < 24; i++) {
      double angle = i * (Math.PI * 2 / 24);
      float distance = radius * (0.35f + 1.15f * eased);
      float x = cx + (float) Math.cos(angle) * distance;
      float y = cy + (float) Math.sin(angle) * distance;
      int alpha = (int) (235 * (1f - progress));
      int color = colors[i % colors.length];
      confettiPaint.setColor((alpha << 24) | (color & 0x00FFFFFF));
      canvas.drawCircle(x, y, (2.5f + 2.5f * (1f - progress)) * density, confettiPaint);
    }
  }

  /** Cancels any running animation. */
  public void cancel() {
    running = false;
    listener = null;
    removeCallbacks(reducedStep);
    if (currentAnimator != null) {
      currentAnimator.cancel();
      currentAnimator = null;
    }
    setVisibility(GONE);
  }

  /**
   * The window-hosted and fullscreen cues are added to a window view hierarchy and
   * removed again; dropping the worker and the 13.5 MiB of retained stickers here
   * keeps a repeated countdown from stacking decodes or leaking a decode thread.
   */
  @Override
  protected void onDetachedFromWindow() {
    super.onDetachedFromWindow();
    // Detaching the stage (rotation, PiP enter/exit, fullscreen rebuild) must not strand the
    // pending start: complete the count so the session starts the prepared song when the host
    // is still foregrounded, or discards it cleanly when it is not. Without this the session's
    // loading flag stays set and every later Play/Next press silently no-ops.
    if (running && listener != null) {
      CountdownListener finished = listener;
      running = false;
      listener = null;
      cancel();
      // Complete after this detach dispatch unwinds: the session's startReady path
      // publishes a render, which must not re-enter mid-detach. Fall back to a
      // synchronous completion if the view is already detached from its handler.
      if (!post(finished::onComplete)) finished.onComplete();
    } else {
      cancel();
    }
    release();
  }

  /** A stage that keeps running across a re-attach gets its stickers back. */
  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    if (running) decodeCountdownArt();
  }

  /** Hides the final cue when the count finished but the owner has not dismissed it yet. */
  public void dismissFinalCue() {
    if (!running && getVisibility() == VISIBLE) setVisibility(GONE);
  }
}
