package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;

import ph.kanta.reborn.core.LyricWordAnimation;
import ph.kanta.reborn.core.MidiLyrics;
import ph.kanta.reborn.core.PitchSource;
import ph.kanta.reborn.core.RenderedPlaybackClock;
import ph.kanta.reborn.font.FontStore;

import java.util.Arrays;

/** Draws the active cue and optional next cue, synced to the rendered playback clock. */
public final class LyricStage extends View {

  private static final int PITCH_SPARKS = 8;
  private static final MidiLyrics.Cue[] EMPTY_CUES = new MidiLyrics.Cue[0];

  // Classic KTV dual-state palette: white fill + black outline when waiting,
  // white fill (or the user's active color) + deep navy outline once sung.
  private static final int KTV_BASE_FILL = 0xFFFFFFFF;
  private static final int KTV_BASE_STROKE = 0xFF000000;
  private static final int KTV_ACTIVE_STROKE = 0xFF0A2E75;

  private final TextPaint activePaint;
  private final TextPaint upcomingPaint;
  private final TextPaint echoPaint;
  private final TextPaint pitchWavePaint;
  private final Paint sparkPaint;
  private final TextPaint placeholderPaint;
  private final FontStore fontStore;
  private Typeface appliedTypeface;
  private boolean appliedBold = true;
  private final Paint scrimPaint;
  private StageStyle style = new StageStyle(0xFFFFFFFF, 1.0f, false, true, 1, "bottom", true,
      false, "", 0xFFFFFFFF, "static", 0, 1f, "above", 0,
      false, 0, 1, "rtl", 1f);
  private static final long LINE_FADE_MS = 450;
  private StageLyricLayout ghostLyrics;
  private float ghostX, ghostY, lastX, lastY;
  private long fadeStartMs = -1;
  private long fadeMs = LINE_FADE_MS;
  private long countdownFadeStartMs = -1;
  private long countdownFadeDurationMs = 0;
  private boolean titleCard;
  private String titleCardText;
  private String titleCardSinger;
  private long titleCardEndReal = -1;
  private long titleCardStartReal = -1;
  private final TextPaint titlePaint;
  private final TextPaint titleSubPaint;
  private final Paint titleRulePaint;

  private MidiLyrics.Cue[] cues = EMPTY_CUES;
  /** Cache identity for the duet projection; null for ordinary ping-pong lyrics. */
  private MidiLyrics.Cue[] duetCues;
  private java.util.List<MidiLyrics.Cue> duetList;
  /** Cue start timestamps in the lyric clock; rebuilt with the cues. */
  private int[] cueStarts = new int[0];
  private RenderedPlaybackClock clock;
  private PitchSource pitchSource;
  private int currentLineIndex = -1;
  private boolean lastInterlude;
  private int lastTopIndex = -1;
  private int lastBottomIndex = -1;
  private long playedFrames;
  private StageLyricLayout visibleLyrics;
  // Cached KTV slot palettes: the draw path must not allocate (lint DrawAllocation
  // debt gate), so each slot's SlotStyle is rebuilt only when its inputs change.
  private StageLyricLayout.SlotStyle ktvTopSlot, ktvBottomSlot, ktvGhostSlot;
  private boolean ktvTopActive, ktvTopEcho, ktvBottomActive, ktvBottomEcho, ktvGhostDirty = true;
  private int ktvTopColor, ktvBottomColor, ktvGhostColor;
  private float ktvTopAlpha, ktvBottomAlpha, ktvGhostAlpha;
  private final DuetRenderer duetRenderer = new DuetRenderer();
  private ph.kanta.reborn.core.DuetTag.Focus duetFocus = ph.kanta.reborn.core.DuetTag.Focus.ALL;
  public void setDuetFocus(ph.kanta.reborn.core.DuetTag.Focus focus) {
    if (duetFocus == focus) return;
    duetFocus = focus;
    invalidate();
  }
  private float pitchEnergy = 0f;
  private int safeZonePercent;
  private int safeInset;
  private int bottomInset;
  private int burnShiftX, burnShiftY;

  public void setBottomInset(int inset) {
    if (this.bottomInset == inset) return;
    this.bottomInset = inset;
    invalidate();
  }

  public LyricStage(Context context) {
    this(context, null);
  }

  public LyricStage(Context context, AttributeSet attrs) {
    super(context, attrs);
    fontStore = FontStore.getInstance(context);
    setWillNotDraw(false);

    float density = context.getResources().getDisplayMetrics().density;
    activePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    activePaint.setColor(0xFFFFFFFF);
    activePaint.setFakeBoldText(true);
    activePaint.setShadowLayer(3 * density, 0, density, 0xFF000000);

    upcomingPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    upcomingPaint.setColor(0xFFE8EEF4);
    upcomingPaint.setShadowLayer(3 * density, 0, density, 0xFF000000);

    echoPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    echoPaint.setColor(0x55FFFFFF); // dimmed KAR echo/backing line

    pitchWavePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    pitchWavePaint.setColor(0xCCE9FFFF);
    pitchWavePaint.setFakeBoldText(true);


    placeholderPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    placeholderPaint.setTextSize(16 * density);
    placeholderPaint.setColor(0xFF999999);
    placeholderPaint.setTextAlign(Paint.Align.CENTER);
    titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    titlePaint.setFakeBoldText(true);
    titlePaint.setTextAlign(Paint.Align.CENTER);
    titleSubPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    titleSubPaint.setTextAlign(Paint.Align.CENTER);
    titleSubPaint.setLetterSpacing(0.18f);
    titleRulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    sparkPaint.setStyle(Paint.Style.FILL);
    scrimPaint = new Paint();
    scrimPaint.setColor(0x9904070C);
  }

  /** Pushes the persisted stage style; value-equal snapshots are ignored. */
  public void setStyle(StageStyle style) {
    if (style == null || this.style.sameAs(style)) return;
    this.style = style;
    visibleLyrics = null;
    ktvTopSlot = ktvBottomSlot = ktvGhostSlot = null;
    ktvGhostDirty = true;
    invalidate();
  }

  /** True while the presence overlay owns the empty stage. */
  private boolean standby;

  /** Standby means the presence overlay owns the empty stage, so draw nothing here. */
  public void setStandby(boolean standby) {
    if (this.standby == standby) return;
    this.standby = standby;
    invalidate();
  }

  /** Sets the lyrics cues and clock. */
  public void setLyrics(MidiLyrics.Cue[] cues, RenderedPlaybackClock clock) {
    MidiLyrics.Cue[] updated = cues != null ? cues : EMPTY_CUES;
    if (this.clock == clock && Arrays.equals(this.cues, updated)) return;
    this.cues = updated;
    int[] starts = new int[updated.length];
    for (int i = 0; i < updated.length; i++) {
      starts[i] = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, updated[i].milliseconds));
    }
    this.cueStarts = starts;
    // Duet resolution reuses one list wrapper; legacy songs keep a null projection.
    duetCues = updated;
    duetList = updated.length > 0 ? Arrays.asList(updated) : null;
    if (duetList == null || !ph.kanta.reborn.core.DuetState.hasDuetCues(duetList)) duetCues = null;
    this.clock = clock;
    visibleLyrics = null;
    invalidate();
  }

  /** Supplies the single microphone owner's pitch estimate for visual energy only. */
  public void setPitchSource(PitchSource pitchSource) {
    this.pitchSource = pitchSource;
  }

  /**
   * Supplies the monotonically increasing count of rendered output frames.
   * The playback owner must call this from the same output clock used to append
   * spans to RenderedPlaybackClock; wall-clock time is not a playback source.
   */
  public void setPlayedFrames(long playedFrames) {
    if (playedFrames < 0) throw new IllegalArgumentException("Played frames cannot be negative");
    if (this.playedFrames == playedFrames) return;
    this.playedFrames = playedFrames;
    invalidate();
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    visibleLyrics = null;
  }

  /** Standby message shown while the reserved song waits for its first cue. */
  private String interludeText;
  /** Optional image above the standby message; null for text-only interludes. */
  private Bitmap interludeImage;
  private final android.graphics.RectF interludeRect = new android.graphics.RectF();
  private boolean interludeDirty;

  public void setInterludeText(String text) {
    if (java.util.Objects.equals(interludeText, text)) return;
    interludeText = text;
    interludeDirty = true;
    invalidate();
  }

  public void setInterludeImage(Bitmap image) {
    if (interludeImage == image) return;
    interludeImage = image;
    interludeDirty = true;
    invalidate();
  }

  /** Font selection lives in FontStore, outside the StageStyle snapshot: force the
   *  draw-path typeface diff to re-run so an idle stage picks up the new face. */
  public void fontChanged() {
    appliedTypeface = null;
    invalidate();
  }

  /** Grand title display at the opening of playback: title + singer with a
   *  decorative rule. Self-animates while its window is open. */
  private void drawTitleCard(Canvas canvas) {
    float w = getWidth(), h = getHeight();
    long now = SystemClock.elapsedRealtime();
    float age = titleCardStartReal > 0 ? Math.max(0L, now - titleCardStartReal) : 3000L;
    float enter = Math.min(1f, age / 400f);
    enter = 1f - (1f - enter) * (1f - enter);
    float pulse = age >= 400f ? 1f + .008f * (float) Math.sin(now / 625.0) : 1f;
    float scale = (0.94f + 0.06f * enter) * pulse;
    float titleSize = Math.max(20f, Math.min(w, h) / 8f);
    // A long title must never run past the stage edges: shrink the card font (and the
    // derived singer/rule metrics with it) until the title fits the usable width.
    titlePaint.setTextSize(titleSize);
    float measuredTitle = titleCardText == null ? 0f : titlePaint.measureText(titleCardText);
    float titleCap = w * .88f;
    if (measuredTitle > titleCap) titleSize = Math.max(20f, titleSize * titleCap / measuredTitle);
    boolean subPresent = titleCardSinger != null && !titleCardSinger.isEmpty();
    float subSize = titleSize * .42f;
    float gap = titleSize * .55f;
    float centerY = h * .48f;
    float top = centerY - (titleSize + gap + (subPresent ? subSize : 0f)) / 2f;
    float titleBase = top + titleSize * .8f;
    titlePaint.setAlpha(Math.round(255 * enter));
    titlePaint.setColor(0xFFFFFFFF);
    titlePaint.setTextSize(titleSize);
    titlePaint.setShadowLayer(titleSize * .3f, 0, titleSize * .05f, 0xB3000000);
    titleRulePaint.setColor(0xE6BFE9FF);
    titleRulePaint.setAlpha(Math.round(200 * enter));
    titleRulePaint.setStrokeWidth(Math.max(1f, titleSize * .03f));
    titleRulePaint.setStrokeCap(Paint.Cap.ROUND);
    canvas.save();
    canvas.translate(w / 2f, centerY);
    canvas.scale(scale, scale);
    canvas.translate(-w / 2f, -centerY);
    float ruleY = top - titleSize * .32f;
    float ruleW = Math.min(w * .5f, titleSize * 5f);
    float gapHalf = titleSize * .16f;
    canvas.drawLine(w / 2f - ruleW / 2f, ruleY, w / 2f - gapHalf, ruleY, titleRulePaint);
    canvas.drawLine(w / 2f + gapHalf, ruleY, w / 2f + ruleW / 2f, ruleY, titleRulePaint);
    float d = titleSize * .09f;
    canvas.save();
    canvas.translate(w / 2f, ruleY);
    canvas.rotate(45f);
    titleRulePaint.setStyle(Paint.Style.FILL);
    canvas.drawRect(-d, -d, d, d, titleRulePaint);
    canvas.restore();
    canvas.drawText(titleCardText, w / 2f, titleBase, titlePaint);
    if (subPresent) {
      titleSubPaint.setColor(0xE6DCE9F2);
      titleSubPaint.setAlpha(Math.round(230 * enter));
      titleSubPaint.setTextSize(subSize);
      titleSubPaint.setShadowLayer(titleSize * .18f, 0, titleSize * .04f, 0x99000000);
      canvas.drawText(titleCardSinger, w / 2f, titleBase + gap + subSize * .8f, titleSubPaint);
    }
    canvas.restore();
    if (now < titleCardEndReal) postInvalidateOnAnimation();
  }

  /** Grand title display: active window, title, singer; endRealtimeMs drives the animation. */
  public void setTitleCard(boolean active, String title, String singer, long endRealtimeMs) {
    if (active && !titleCard) titleCardStartReal = SystemClock.elapsedRealtime();
    titleCard = active;
    titleCardText = active ? title : null;
    titleCardSinger = active && singer != null ? singer.toUpperCase(java.util.Locale.ROOT) : null;
    titleCardEndReal = endRealtimeMs;
    invalidate();
  }

  /** Countdown window for the interlude fade; (-1, 0) resets to fully visible. */
  public void setSafeZonePercent(int percent) {
    int clamped = Math.max(0, Math.min(10, percent));
    if (safeZonePercent == clamped) return;
    safeZonePercent = clamped;
    visibleLyrics = null; // the fit depends on the inset; force a refit next frame
    invalidate();
  }
  public void setBurnShift(int dxPx, int dyPx) { burnShiftX = dxPx; burnShiftY = dyPx; }

  public void setCountdownFade(long startMs, long durationMs) {
    countdownFadeStartMs = startMs;
    countdownFadeDurationMs = durationMs;
    invalidate();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    boolean idleInterlude = standby && interludeText != null && !interludeText.isEmpty();
    if (standby && !idleInterlude) return;
    if (titleCard && titleCardText != null && !titleCardText.isEmpty()) {
      drawTitleCard(canvas);
      return;
    }
    if (cues.length == 0 && !idleInterlude) {
      canvas.drawText("No timed lyrics for this song", getWidth() / 2f, getHeight() / 2f,
          placeholderPaint);
      return;
    }
    Typeface selected = fontStore.typeface();
    if (selected != appliedTypeface || style.bold != appliedBold) {
      appliedTypeface = selected;
      appliedBold = style.bold;
      Typeface base = selected != null
          ? selected : Typeface.create("sans-serif", Typeface.NORMAL);
      Typeface face = style.bold ? Typeface.create(base, Typeface.BOLD) : base;
      activePaint.setTypeface(face);
      upcomingPaint.setTypeface(face);
      echoPaint.setTypeface(face);
      pitchWavePaint.setTypeface(face);
      titlePaint.setTypeface(face);
      titleSubPaint.setTypeface(face);
      visibleLyrics = null;
    }
    float density = getResources().getDisplayMetrics().density;
    long now = SystemClock.elapsedRealtime();
    int index = findCurrentLine(clock != null
        ? clock.position(playedFrames) + style.syncOffsetMs : 0L);
    boolean interlude = idleInterlude
        || (index < 0 && interludeText != null && !interludeText.isEmpty());
    // The waiting interlude fades out across the vocal countdown (the presenter
    // pushes the countdown window), clearing the stage for the first sung line.
    float interludeAlpha = 1f;
    if (countdownFadeDurationMs > 0 && countdownFadeStartMs >= 0) {
      long remaining = countdownFadeStartMs + countdownFadeDurationMs - now;
      interludeAlpha = Math.max(0f, Math.min(1f, remaining / (float) countdownFadeDurationMs));
    }
    if (interlude && interludeAlpha <= 0f) return;
    // Classic KTV ping-pong: staggered lower-third rows with vector outlines; the
    // sung prefix wipes from the black rim to the deep navy rim on the white fill.
    final boolean ktv = isStaggered(style.alignment) && !interlude;
    safeInset = (int) (getWidth() * safeZonePercent / 100f);
    // The staggered pair takes percentage side margins; the other looks keep 20dp.
    int sideMargin = Math.max((int) (18 * density), Math.round(getWidth() * 0.045f));
    int width = getWidth() - 2 * (ktv ? sideMargin : (int) (20 * density)) - 2 * safeInset;
    int padding = Math.min((int) (12 * density), getHeight() / 12);
    int height = getHeight() - 2 * padding - 2 * safeInset;
    if (width < 1 || height < 1) return;
    long position = clock != null ? clock.position(playedFrames) + style.syncOffsetMs : 0L;
    MidiLyrics.Cue cue = cues.length == 0 ? null : cues[Math.max(0, index)];
    // Ping-pong slots: even lines always own the top row, odd lines the bottom
    // row. The sung line owns one slot; the other keeps the just-finished line,
    // replaced by the next upcoming line only when the sung line is nearly done.
    // At a line boundary the text on screen therefore never changes - only the
    // lit slot swaps. Before the first cue the first pair is preloaded (dim) so
    // the singer can read ahead.
    // During the countdown fade the dim first line renders alongside the
    // interlude: the singer reads ahead while the count runs.
    boolean countdownActive = countdownFadeDurationMs > 0 && countdownFadeStartMs >= 0;
    LyricWordAnimation.PingPongSlots slots = (interlude && !countdownActive) || cues.length == 0
        ? null
        : LyricWordAnimation.pingPong(cueStarts, index, position);
    boolean topActive = slots != null && index >= 0 && slots.topIndex == index;
    boolean bottomActive = slots != null && index >= 0 && slots.bottomIndex == index;
    // Before the first cue the reserved song's standby interlude owns the primary line.
    String primary = interlude ? interludeText
        : slotLine(slots, slots == null ? -1 : slots.topIndex);
    int activeColor = interlude ? fadeColor(style.interludeColor, interludeAlpha)
        : style.activeColor;
    activePaint.setColor(activeColor);
    // KTV rows are white with vector outlines; the stroke replaces the drop
    // shadow so the lit and waiting slots keep identical glyph widths.
    upcomingPaint.setColor(ktv
        ? KTV_BASE_FILL
        : argb(Math.round(style.upcomingAlpha * 255), 0xB9, 0xD8, 0xE8));
    // Classic karaoke: staggered left/right rows with a real outline and a
    // white-to-navy sweep. The stroke replaces the drop shadow; the standby
    // interlude keeps its own look.
    final boolean classic = "classic".equals(style.alignment) && !interlude;
    if (classic || ktv) {
      // Unrolled: the draw path must not allocate (lint DrawAllocation debt gate).
      activePaint.clearShadowLayer();
      upcomingPaint.clearShadowLayer();
      echoPaint.clearShadowLayer();
    } else {
      applyOutline(activePaint, style.outline, density);
      applyOutline(upcomingPaint, style.outline, density);
    }
    // Only songs carrying explicit duet tags take the duet path; legacy lyrics keep
    // the existing ping-pong slots and pay no extra per-frame work.
    ph.kanta.reborn.core.DuetState duet = duetCues == cues
        ? ph.kanta.reborn.core.DuetState.resolve(duetList, position) : null;
    if (duet != null && duet.duet && !interlude) {
      activePaint.setTextSize(StageLyricLayout.preferredSize(getResources(), Math.max(0, Math.min(getWidth(), getHeight())), true)
          * style.lyricSizeScale);
      duetRenderer.draw(canvas, duet, position, duetFocus, activePaint,
          20 * density + safeInset, padding + safeInset + 20 * density, width,
          Math.max(1, height - (int) (20 * density)), density, style.allCaps, style.alignment);
      ghostLyrics = null;
      visibleLyrics = null;
      return;
    }
    int topIndex = slots == null ? -1 : slots.topIndex;
    int bottomIndex = slots == null ? -1 : slots.bottomIndex;
    if (visibleLyrics == null || index != currentLineIndex || interludeDirty
        || topIndex != lastTopIndex || bottomIndex != lastBottomIndex) {
      // Fixed slots: the ghost crossfade only covers real handoffs - the standby
      // interlude stepping down, or a position jump of more than one line. Normal
      // line advances swap lit slots without any text change (the incoming line
      // was preloaded), and the pre-swap rewrites only the dim slot, so neither
      // fades: the stage text stays perfectly still.
      if (visibleLyrics != null && !interlude && (interlude != lastInterlude
          || Math.abs(index - currentLineIndex) > 1)) {
        ghostLyrics = visibleLyrics;
        ghostX = lastX;
        ghostY = lastY;
        // The dissolve finishes inside this line's own life: on fast-paced
        // songs the previous pair would still be visible when the next pair
        // starts fading in, so the text ghosts. 60% of the remaining time,
        // clamped to the normal fade, keeps every line fully opaque at some
        // point without ever overlapping the previous one.
        long nextMs = index + 1 < cues.length ? cues[index + 1].milliseconds : Long.MAX_VALUE;
        long remaining = nextMs - position;
        fadeMs = remaining <= 0 ? 80L : Math.min(LINE_FADE_MS, Math.max(80L, remaining * 3 / 5));
        fadeStartMs = now;
      }
      interludeDirty = false;
      currentLineIndex = index;
      lastInterlude = interlude;
      lastTopIndex = topIndex;
      lastBottomIndex = bottomIndex;
      // Two rows are always present in their fixed slots. While the standby
      // interlude owns the stage it is the only display: no lyric line (current
      // or upcoming) shares the screen with it. The lyrics take over from the
      // first cue (the first pair is already preloaded dim in both slots).
      float size = interlude && style.interludeSizeSp > 0
          ? style.interludeSizeSp * getResources().getDisplayMetrics().scaledDensity
          : StageLyricLayout.preferredSize(getResources(), Math.max(0, Math.min(getWidth(), getHeight())), true) * style.lyricSizeScale;
      int rowGap = Math.round(Math.max(8 * density, Math.min(20 * density, size * 0.26f)));
      activePaint.setTextSize(size);
      // Each line takes its full-size turn in a fixed slot, so a sung line never
      // changes size or position when it becomes active. The inactive slot keeps
      // its dim style (or the source-timed echo style when the line carries it).
      TextPaint topStyle = topActive || interlude
          ? activePaint
          : (topIndex >= 0 && cues[topIndex].echo ? echoPaint : upcomingPaint);
      TextPaint bottomStyle = bottomActive
          ? activePaint
          : (bottomIndex >= 0 && cues[bottomIndex].echo ? echoPaint : upcomingPaint);
      topStyle.setTextSize(size);
      bottomStyle.setTextSize(size);
      String topLine = interlude ? primary : slotLine(slots, topIndex);
      String bottomLine = (interlude && !countdownActive) ? "" : slotLine(slots, bottomIndex);
      android.text.Layout.Alignment align = "left".equals(style.alignment)
          ? android.text.Layout.Alignment.ALIGN_NORMAL : android.text.Layout.Alignment.ALIGN_CENTER;
      if (classic) {
        int classicGap = Math.max((int) (8 * density), Math.round(size * .22f));
        // The pair block stays inset from the edges on every stage: wide stages
        // are capped by font size, narrow portrait stages by 90% of the width,
        // with the font shrunk so both rows stay on a single line.
        int classicCap = Math.min(Math.round(width * .9f), Math.round(size * 20f));
        int longest = Math.max((int) Math.ceil(activePaint.measureText(topLine)),
            (int) Math.ceil(activePaint.measureText(bottomLine)));
        if (longest > classicCap) {
          size = size * classicCap / (float) longest;
          activePaint.setTextSize(size);
          topStyle.setTextSize(size);
          bottomStyle.setTextSize(size);
        }
        int classicWidth = Math.min(Math.round(width * .9f), Math.round(size * 20f));
        visibleLyrics = StageLyricLayout.fit(topLine, topStyle, bottomLine, bottomStyle,
            classicWidth, height, classicGap, 16 * density,
            android.text.Layout.Alignment.ALIGN_NORMAL,
            android.text.Layout.Alignment.ALIGN_OPPOSITE);
        visibleLyrics.setClassic(StageLyricLayout.Classic.forOutline(style.outline, activeColor));
      } else if (ktv) {
        // Staggered KTV pair: sung row left, waiting row right, in the full-width
        // box with the percentage side margins already applied to `width`.
        visibleLyrics = StageLyricLayout.fit(topLine, topStyle, bottomLine, bottomStyle,
            width, height, rowGap, 16 * density,
            android.text.Layout.Alignment.ALIGN_NORMAL,
            android.text.Layout.Alignment.ALIGN_OPPOSITE);
      } else {
        visibleLyrics = StageLyricLayout.fit(interlude ? primary : topLine, topStyle,
            bottomLine, bottomStyle, width, height, (int) (8 * density), 16 * density, align);
      }
    }
    // A line boundary normally changes only the active slot, not its text.
    // StaticLayout copies its paint at creation, so refresh slot colors on every
    // frame without rebuilding or shifting the two-line layout.
    visibleLyrics.current.getPaint().setColor(topActive || interlude ? activeColor
        : topIndex >= 0 && cues[topIndex].echo ? echoPaint.getColor() : upcomingPaint.getColor());
    if (visibleLyrics.next != null) visibleLyrics.next.getPaint().setColor(bottomActive
        ? activeColor : bottomIndex >= 0 && cues[bottomIndex].echo
            ? echoPaint.getColor() : upcomingPaint.getColor());
    if (classic) {
      // A slot whose line came before the sung one stays navy until it is replaced.
      visibleLyrics.setSungState(topIndex >= 0 && topIndex < index,
          bottomIndex >= 0 && bottomIndex < index);
    }
    float x;
    if (ktv) {
      // The staggered pair is left-flushed inside the full-width box: the
      // percentage side margins already shape `width`, the rows themselves
      // stagger to the edges via their per-row alignment.
      x = sideMargin + safeInset;
    } else if ("left".equals(style.alignment)) {
      x = 20 * density;
    } else {
      x = (getWidth() - (classic ? Math.min(Math.round(width * .9f),
          Math.round(activePaint.getTextSize() * 20f)) : width)) / 2f;
    }
    if (interlude && "side".equals(style.imagePlacement) && getWidth() > getHeight())
      x += width * .25f;
    // The row anchor uses a fixed reference height, not the current pair's
    // measured height, so a short line never drags the rows it replaces.
    float refHeight = activePaint.getTextSize() * 2.4f + 16 * density;
    // KTV rows sit in the lower third, breathing room below (the presenter
    // applies bottomMargin == bottomInset, so this pad is the only extra gap).
    int ktvBottomPad = ktv
        ? Math.max((int) (10 * density), Math.round(height * 0.06f)) : 0;
    // KTV keeps a stable anchor even when the pair is shorter than the
    // reference two-row height (the standby slot may collapse).
    float pairHeight = ktv ? Math.max(refHeight, visibleLyrics.height())
        : visibleLyrics.height();
    float y = ("bottom".equals(style.alignment) || classic || ktv)
        ? padding + Math.max(0, height - pairHeight - ktvBottomPad - bottomInset)
        : padding + Math.max(0, height - refHeight) / 2f;
    lastX = x;
    lastY = y;
    final float drawX = x, drawY = y;
    long fadeAge = fadeStartMs >= 0 ? now - fadeStartMs : Long.MAX_VALUE;
    float fadeIn = fadeAge < fadeMs ? fadeAge / (float) fadeMs : 1f;
    if (interlude && interludeImage != null && !interludeImage.isRecycled()) {
      withAlpha(canvas, interludeAlpha, () -> {
        if ("background".equals(style.imagePlacement)) {
          float s = Math.max((float) getWidth() / interludeImage.getWidth(),
              (float) getHeight() / interludeImage.getHeight()) * style.imageScale;
          int dw = Math.max(1, Math.round(interludeImage.getWidth() * s));
          int dh = Math.max(1, Math.round(interludeImage.getHeight() * s));
          interludeRect.set((getWidth() - dw) / 2f, (getHeight() - dh) / 2f,
              (getWidth() + dw) / 2f, (getHeight() + dh) / 2f);
          canvas.drawBitmap(interludeImage, null, interludeRect, null);
          canvas.drawRect(0, 0, getWidth(), getHeight(), scrimPaint);
        } else if ("side".equals(style.imagePlacement) && getWidth() > getHeight()) {
          // Side-by-side in landscape: clip in the left band, message on the right.
          float scale = Math.min((width * .4f * style.imageScale)
              / interludeImage.getWidth(),
              (height * .8f * style.imageScale) / interludeImage.getHeight());
          int dw = Math.max(1, Math.round(interludeImage.getWidth() * scale));
          int dh = Math.max(1, Math.round(interludeImage.getHeight() * scale));
          int left = Math.round(20 * density + (width * .35f - dw) / 2f);
          int top = Math.round(padding + (height - dh) / 2f);
          interludeRect.set(left, top, left + dw, top + dh);
          canvas.drawBitmap(interludeImage, null, interludeRect, null);
        } else {
          float scale = Math.min((width * .8f * style.imageScale) / interludeImage.getWidth(),
              (height * .45f * style.imageScale) / interludeImage.getHeight());
          int dw = Math.max(1, Math.round(interludeImage.getWidth() * scale));
          int dh = Math.max(1, Math.round(interludeImage.getHeight() * scale));
          int left = Math.round((getWidth() - dw) / 2f);
          int top = Math.round(padding + (height - dh) / 2f - dh * .18f);
          interludeRect.set(left, top, left + dw, top + dh);
          canvas.drawBitmap(interludeImage, null, interludeRect, null);
        }
      });
    }
    if (ktv) {
      boolean topEcho = topIndex >= 0 && cues[topIndex].echo;
      boolean bottomEcho = bottomIndex >= 0 && cues[bottomIndex].echo;
      float topAlpha = interlude ? interludeAlpha
          : (topIndex >= 0 && topEcho ? 0.5f : Math.max(0.2f, Math.min(1f, style.upcomingAlpha)));
      float bottomAlpha = bottomIndex >= 0 && bottomEcho ? 0.5f
          : Math.max(0.2f, Math.min(1f, style.upcomingAlpha));
      // Rebuild a slot palette only when its inputs changed (no per-frame allocation).
      if (ktvTopSlot == null || ktvTopActive != topActive || ktvTopEcho != topEcho
          || ktvTopColor != activeColor || ktvTopAlpha != topAlpha) {
        ktvTopSlot = buildKtvSlotStyle(topActive || interlude, topEcho,
            strokeRatioForOutline(style.outline), activeColor, topAlpha);
        ktvTopActive = topActive; ktvTopEcho = topEcho; ktvTopColor = activeColor;
        ktvTopAlpha = topAlpha;
      }
      if (ktvBottomSlot == null || bottomActive != ktvBottomActive || bottomEcho != ktvBottomEcho
          || activeColor != ktvBottomColor || ktvBottomAlpha != bottomAlpha) {
        ktvBottomSlot = buildKtvSlotStyle(bottomActive, bottomEcho,
            strokeRatioForOutline(style.outline), activeColor, bottomAlpha);
        ktvBottomActive = bottomActive; ktvBottomEcho = bottomEcho; ktvBottomColor = activeColor;
        ktvBottomAlpha = bottomAlpha;
      }
      if (ktvGhostSlot == null || activeColor != ktvGhostColor || ktvGhostDirty
          || ktvGhostAlpha != style.upcomingAlpha) {
        ktvGhostSlot = buildKtvSlotStyle(false, false,
            strokeRatioForOutline(style.outline), activeColor, style.upcomingAlpha);
        ktvGhostColor = activeColor; ktvGhostAlpha = style.upcomingAlpha;
      }
      ktvGhostDirty = false;
    }
    if (ghostLyrics != null) {
      if (fadeAge >= fadeMs) {
        ghostLyrics = null;
        fadeStartMs = -1;
      } else if (ktv) {
        final StageLyricLayout.SlotStyle ghost = ktvGhostSlot;
        withAlpha(canvas, 1f - fadeIn,
            () -> ghostLyrics.drawStroked(canvas, ghostX, ghostY, 0f, 0f, ghost, ghost));
      } else {
        withAlpha(canvas, 1f - fadeIn,
            () -> ghostLyrics.draw(canvas, ghostX, ghostY, 0f, 0));
      }
    }
    // Interlude legibility: the glow halo and drop shadow replace the plain
    // lyric outline on the same paint for interlude frames only.
    if (interlude) {
      if (style.interludeGlow) activePaint.setShadowLayer(10 * density, 0, 0, 0x8076E4FF);
      else if (style.interludeShadowDp > 0)
        activePaint.setShadowLayer(style.interludeShadowDp * density, 0, 2 * density,
            0xB0000000);
      else applyOutline(activePaint, style.outline, density);
    }
    // Interlude motion: pulse breathes around the block center; the marquee scrolls
    // at a text-size-proportional speed so large text is not rushed off screen.
    String animation = interlude ? style.animation : "static";
    if ("pulse".equals(animation)) {
      withAlpha(canvas, fadeIn, () -> {
        float amplitude = 1f + 0.04f * (float) Math.sin(now / 260.0);
        float cx = drawX + visibleLyrics.current.getWidth() / 2f;
        float cy = drawY + visibleLyrics.height() / 2f;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(amplitude, amplitude);
        canvas.translate(-cx, -cy);
        visibleLyrics.draw(canvas, drawX, drawY, 0f, highlightColor(activeColor));
        canvas.restore();
      });
    } else if ("marquee".equals(animation)) {
      withAlpha(canvas, fadeIn, () -> {
        float textWidth = visibleLyrics.current.getWidth() + 16 * density;
        float speedMul = style.marqueeSpeed == 0 ? .5f
            : style.marqueeSpeed == 2 ? 2f : 1f;
        float speed = 30f * density
            * (activePaint.getTextSize() / (40f * density)) * speedMul;
        float span = Math.max(1f, textWidth + width);
        float progress = (float) (((now / 1000.0) * speed) % span);
        float offset = "ltr".equals(style.marqueeDir)
            ? -textWidth + progress : textWidth - progress;
        canvas.save();
        canvas.clipRect(20 * density + safeInset, padding + safeInset,
            getWidth() - 20 * density - safeInset, height + padding - safeInset);
        visibleLyrics.draw(canvas, drawX + offset, drawY, 0f, highlightColor(activeColor));
        canvas.restore();
      });
    } else if (ktv) {
      float topChars = topActive ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f;
      float bottomChars = bottomActive
          ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f;
      // Line-timed cues (no syllable fragments) light the whole active line in
      // the navy outline.
      if (topActive && !hasFragments(cue)) topChars = visibleLyrics.current.getText().length();
      if (bottomActive && visibleLyrics.next != null && !hasFragments(cue)) {
        bottomChars = visibleLyrics.next.getText().length();
      }
      final float finalTopChars = topChars;
      final float finalBottomChars = bottomChars;
      final StageLyricLayout.SlotStyle ktvTop = ktvTopSlot;
      final StageLyricLayout.SlotStyle ktvBottom = ktvBottomSlot;
      withAlpha(canvas, fadeIn,
          () -> visibleLyrics.drawStroked(canvas, drawX, drawY,
              finalTopChars, finalBottomChars, ktvTop, ktvBottom));
    } else {
      withAlpha(canvas, fadeIn,
          () -> visibleLyrics.draw(canvas, drawX, drawY,
              topActive ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f,
              bottomActive ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f,
              highlightColor(activeColor)));
    }
    if (isAttachedToWindow() && (ghostLyrics != null
        || (interlude && (countdownFadeDurationMs > 0 || !"static".equals(animation))))) {
      postInvalidateOnAnimation();
    }
    pitchEnergy = currentPitchEnergy();
    if (index >= 0 && cue != null && pitchEnergy > .02f) {
      // The wave and sparks follow the sung slot, wherever it sits.
      StaticLayout layout = bottomActive ? visibleLyrics.next : visibleLyrics.current;
      float slotTop = bottomActive && visibleLyrics.next != null
          ? y + visibleLyrics.current.getHeight() + visibleLyrics.gap : y;
      if (layout != null) {
        pitchWavePaint.setTextSize(layout.getPaint().getTextSize());
        drawPitchWave(canvas, layout, x, slotTop, cue, position, density);
        drawPitchSparks(canvas, layout, x, slotTop, density);
      }
    }
  }

  private void drawPitchWave(
      Canvas canvas,
      StaticLayout layout,
      float originX,
      float originY,
      MidiLyrics.Cue cue,
      long positionMilliseconds,
      float density) {
    int[] fragment = LyricWordAnimation.activeFragment(cue, positionMilliseconds);
    int start = fragment[0];
    int end = fragment[1];
    if (start >= end || cue.line.isEmpty()) return;

    long now = SystemClock.elapsedRealtime();
    float timeSeconds = now / 1000f;
    float amplitude = 3.5f * density * pitchEnergy;

    for (int index = start; index < end && index < cue.line.length(); index++) {
      if (Character.isWhitespace(cue.line.charAt(index))) continue;
      int line = layout.getLineForOffset(index);
      float glyphX = layout.getPrimaryHorizontal(index);
      float baseline = layout.getLineBaseline(line);
      float phase = timeSeconds * 7f + index * 1.9f;
      float dy = (float) Math.sin(phase) * amplitude;
      float scale = 1f + 0.18f * pitchEnergy * (float) Math.sin(phase + 0.8f);
      float pivotX = originX + glyphX;
      float pivotY = originY + baseline + dy;

      canvas.save();
      canvas.translate(pivotX, pivotY);
      canvas.scale(scale, scale);
      canvas.drawText(cue.line, index, index + 1, 0f, 0f, pitchWavePaint);
      canvas.restore();
    }
  }

  private void drawPitchSparks(
      Canvas canvas, StaticLayout layout, float originX, float originY, float density) {
    long now = SystemClock.elapsedRealtime();
    // Center the orbit on the inked lines, not the layout box: a right-aligned
    // (staggered) row keeps its box left edge empty.
    float lineLeft = layout.getWidth();
    float lineRight = 0f;
    for (int i = 0; i < layout.getLineCount(); i++) {
      lineLeft = Math.min(lineLeft, layout.getLineLeft(i));
      lineRight = Math.max(lineRight, layout.getLineRight(i));
    }
    if (lineRight <= lineLeft) {
      lineLeft = 0f;
      lineRight = layout.getWidth();
    }
    float spanW = lineRight - lineLeft;
    float centerX = originX + lineLeft + spanW / 2f;
    float centerY = originY + layout.getHeight() / 2f;
    float orbitX = spanW / 2f + 14f * density;
    float orbitY = Math.max(10f * density, layout.getHeight() / 2f + 6f * density);
    int alpha = (int) (170f * pitchEnergy);
    sparkPaint.setARGB(alpha, 0, 240, 255);
    for (int i = 0; i < PITCH_SPARKS; i++) {
      double angle = (now / 620.0) + i * (Math.PI * 2 / PITCH_SPARKS);
      float sx = centerX + (float) Math.cos(angle) * orbitX;
      float sy = centerY + (float) Math.sin(angle) * orbitY;
      float radius = 1.6f * density + 2.4f * density * pitchEnergy;
      canvas.drawCircle(sx, sy, radius, sparkPaint);
    }
  }

  private float currentPitchEnergy() {
    if (pitchSource == null) return 0f;
    return LyricWordAnimation.pitchEnergy(
        pitchSource.currentPitchHz(), pitchSource.measuredAtMs(), SystemClock.elapsedRealtime());
  }

  /** The slot line for a ping-pong index (-1 or out of range renders empty). */
  private String slotLine(LyricWordAnimation.PingPongSlots slots, int index) {
    if (slots == null || index < 0 || index >= cues.length) return "";
    String line = cues[index].line;
    return style.allCaps ? oneToOneUpper(line) : line;
  }

  private static String oneToOneUpper(String input) {
    StringBuilder out = new StringBuilder(input.length());
    for (int i = 0; i < input.length(); i++)
      out.append(Character.toUpperCase(input.charAt(i)));
    return out.toString();
  }

  private static int argb(int alpha, int red, int green, int blue) {
    return (alpha << 24) | (red << 16) | (green << 8) | blue;
  }

  private static void withAlpha(Canvas canvas, float alpha, Runnable draw) {
    float clamped = Math.max(0f, Math.min(1f, alpha));
    if (clamped >= 1f) {
      draw.run();
      return;
    }
    Paint layer = new Paint();
    layer.setAlpha((int) (clamped * 255));
    canvas.saveLayer(null, layer);
    draw.run();
    canvas.restore();
  }

  private static int fadeColor(int color, float alpha) {
    int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255) & 0xFF;
    return (color & 0x00FFFFFF) | (a << 24);
  }

  /** Bottom / ping-pong alignments render the staggered KTV pair. */
  private static boolean isStaggered(String alignment) {
    return "bottom".equals(alignment) || "pingpong".equals(alignment);
  }

  private static boolean hasFragments(MidiLyrics.Cue cue) {
    return cue != null && cue.fragments != null && !cue.fragments.isEmpty();
  }

  private static float strokeRatioForOutline(int outline) {
    switch (outline) {
      case 0: return 0f;
      case 2: return 0.22f;
      default: return 0.16f;
    }
  }

  /** Per-slot KTV palette: the sung slot wipes to the deep navy rim on white. */
  private static StageLyricLayout.SlotStyle buildKtvSlotStyle(boolean active, boolean echo,
      float strokeRatio, int activeColor, float upcomingAlpha) {
    if (active) {
      int sungFill = strokeRatio > 0f
          ? (activeColor == 0xFFFFFFFF ? KTV_BASE_FILL : activeColor)
          : highlightColor(activeColor);
      return new StageLyricLayout.SlotStyle(
          strokeRatio, KTV_BASE_FILL, KTV_BASE_STROKE, sungFill, KTV_ACTIVE_STROKE, 1f);
    }
    if (echo) {
      return new StageLyricLayout.SlotStyle(
          strokeRatio, KTV_BASE_FILL, KTV_BASE_STROKE, KTV_BASE_FILL, KTV_BASE_STROKE, 0.5f);
    }
    if (strokeRatio > 0f) {
      return new StageLyricLayout.SlotStyle(
          strokeRatio, KTV_BASE_FILL, KTV_BASE_STROKE, KTV_BASE_FILL, KTV_BASE_STROKE,
          Math.max(0.2f, Math.min(1f, upcomingAlpha)));
    }
    return new StageLyricLayout.SlotStyle(
        0f, 0xFFB9D8E8, KTV_BASE_STROKE, 0xFFB9D8E8, KTV_BASE_STROKE,
        Math.max(0.2f, Math.min(1f, upcomingAlpha)));
  }

  private static void applyOutline(Paint paint, int level, float density) {
    switch (level) {
      case 0:
        paint.setShadowLayer(0, 0, 0, 0);
        break;
      case 2:
        paint.setShadowLayer(5 * density, 0, 5 * density, 0xFF000000);
        break;
      default:
        paint.setShadowLayer(2 * density, 0, 2 * density, 0xFF000000);
    }
  }

  /**
 * Sung-portion highlight: a fixed bright amber so the reveal is visible against
 * any chosen active color (a lightened copy of the active color vanished when the
 * active color was already warm/gold).
 */
  private static int highlightColor(int activeColor) {
    int alpha = (activeColor >>> 24) & 0xFF;
    return (alpha << 24) | 0xFFD54F;
  }

  private int findCurrentLine(long positionMilliseconds) {
    int low = 0, high = cues.length;
    while (low < high) {
      int middle = (low + high) >>> 1;
      if (cues[middle].milliseconds <= positionMilliseconds) low = middle + 1;
      else high = middle;
    }
    return low - 1;
  }
}
