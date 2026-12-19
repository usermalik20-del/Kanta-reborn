package ph.kanta.reborn;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.text.*;
import android.view.*;
import java.util.*;
import ph.kanta.reborn.core.*;
import ph.kanta.reborn.font.FontStore;
import ph.kanta.reborn.stage.StageLyricLayout;

/** Renders controller state without owning transport or timing. */
// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class StageView extends View {
  // Classic KTV dual-state palette: white fill + black outline when waiting,
  // white fill (or the user's active color) + deep navy outline once sung.
  private static final int KTV_BASE_FILL = 0xFFFFFFFF;
  private static final int KTV_BASE_STROKE = 0xFF000000;
  private static final int KTV_ACTIVE_STROKE = 0xFF0A2E75;

  private final SessionController session;
  private final FontStore fontStore;
  private Typeface appliedTypeface;
  private boolean appliedBold;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint dimPaint;
  private String lastDescription = "";
  private final Rect source = new Rect();
  private final RectF target = new RectF();
  private final TextPaint lyricPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final TextPaint wavePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private StageLyricLayout visibleLyrics;
  private final ph.kanta.reborn.stage.DuetRenderer duetRenderer =
      new ph.kanta.reborn.stage.DuetRenderer();
  private int cachedHeight;
  private boolean cachedEcho;
  private String cachedCurrent = "", cachedNext = "";
  private int cachedWidth = -1;
  private float cachedSize;
  private int cachedColor = -1, cachedUpcomingColor = -1;
  private String cachedAlign = "center";
  private boolean cachedInterlude;
  // Cached KTV slot palettes: the draw path must not allocate (lint DrawAllocation
  // debt gate), so each slot's SlotStyle is rebuilt only when its inputs change.
  private StageLyricLayout.SlotStyle ktvTopSlot, ktvBottomSlot, ktvGhostSlot;
  private boolean ktvTopActive, ktvTopEcho, ktvBottomActive, ktvBottomEcho;
  private int ktvTopColor, ktvBottomColor, ktvGhostColor;
  private float ktvTopAlpha, ktvBottomAlpha, ktvGhostAlpha;
  private int ktvOutline = -1;
  private boolean ktvGhostDirty = true;
  private List<MidiLyrics.Cue> startsSource;
  private int[] cachedStarts = new int[0];
  private boolean externalMedia;
  private boolean fullscreenMode;
  private static final long LINE_FADE_MS = 450;
  private StageLyricLayout ghostLyrics;
  private float ghostX, ghostTop, lastX, lastTop;
  private long fadeStartMs = -1;
  private long fadeMs = LINE_FADE_MS;
  private int contentTop, contentBottom;
  private final Bitmap portraitArtwork;
  private final Bitmap landscapeArtwork;
  private final float[] stars = new float[192];
  private int safeInset;
  private int burnShiftX, burnShiftY;
  private final TextPaint titlePaint;
  private final TextPaint titleSubPaint;
  private final Paint titleRulePaint;
  private String titleCardSubKey = null;
  private String titleCardSubCache = "";
  private final android.os.Handler burnHandler =
      new android.os.Handler(android.os.Looper.getMainLooper());
  private final Runnable burnRoll = this::rollBurnShift;

  StageView(Context context, SessionController session) {
    super(context);
    this.session = session;
    fontStore = FontStore.getInstance(context);
    BitmapFactory.Options artworkOptions = new BitmapFactory.Options();
    artworkOptions.inSampleSize = 2;
    artworkOptions.inPreferredConfig = Bitmap.Config.RGB_565;
    portraitArtwork = BitmapFactory.decodeResource(
        getResources(), R.drawable.kanta_stage_phone, artworkOptions);
    landscapeArtwork = BitmapFactory.decodeResource(
        getResources(), R.drawable.kanta_stage_tv, artworkOptions);
    setMinimumHeight(dp(220));
    Random random = new Random(0x4b414e54);
    for (int i = 0; i < stars.length; i++) stars[i] = random.nextFloat();
    // Larger, legible lyrics with strong dark outline for contrast on any background
    lyricPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    lyricPaint.setShadowLayer(dp(3), 0, dp(3), 0xFF000000);
    // Gold timing highlight (no red/pink)
    wavePaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    wavePaint.setShadowLayer(dp(3), 0, 0, 0x66FFD700);
    dimPaint = new Paint();
    dimPaint.setColor(0xFF000000);
    titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    titlePaint.setFakeBoldText(true);
    titlePaint.setTextAlign(Paint.Align.CENTER);
    titleSubPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    titleSubPaint.setTextAlign(Paint.Align.CENTER);
    titleSubPaint.setLetterSpacing(0.18f);
    titleRulePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
  }

  private int dp(int v) {
    return (int) (v * getResources().getDisplayMetrics().density);
  }

  void mediaVisible(boolean visible) {
    externalMedia = visible;
    invalidate();
  }

  void setFullscreenMode(boolean enabled) {
    fullscreenMode = enabled;
    invalidate();
  }

  void setContentInsets(int top, int bottom) {
    if (contentTop == top && contentBottom == bottom) return;
    contentTop = top;
    contentBottom = bottom;
    invalidate();
  }

  void refresh() {
    // The title card's uppercase sub-line is cached here (not in the draw
    // path, which must not allocate).
    String sub = session.singer == null || session.singer.isEmpty()
        ? (session.current != null ? session.current.artist : null) : session.singer;
    String subKey = sub == null ? "" : sub;
    if (!subKey.equals(titleCardSubKey)) {
      titleCardSubKey = subKey;
      titleCardSubCache = subKey.isEmpty() ? "" : subKey.toUpperCase(java.util.Locale.ROOT);
    }
    int i = MidiLyrics.activeIndex(session.lyrics, session.lyricPositionMs());
    String description =
        ((session.current == null ? "KANTA stage" : session.current.title)
            + ". "
            + (i >= 0 ? session.lyrics.get(i).line : ""));
    if (!description.equals(lastDescription)) {
      setContentDescription(description);
      lastDescription = description;
    }
    invalidate();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    boolean wantBold = session.lyricBold();
    Typeface selected = fontStore.typeface();
    if (selected != appliedTypeface || wantBold != appliedBold) {
      appliedTypeface = selected;
      appliedBold = wantBold;
      Typeface face = selected != null ? selected : Typeface.create("sans-serif", Typeface.NORMAL);
      if (wantBold) face = Typeface.create(face, Typeface.BOLD);
      lyricPaint.setTypeface(face);
      wavePaint.setTypeface(face);
      titlePaint.setTypeface(face);
      titleSubPaint.setTypeface(face);
      cachedWidth = -1;
    }
    float w = getWidth(), h = getHeight();
    safeInset = (int) (w * session.safeZonePercent() / 100f);
    if (!externalMedia) canvas.drawColor(Color.rgb(13, 18, 42));
    Bitmap selectedScene = session.scenic;
    Bitmap scene = selectedScene != null && !selectedScene.isRecycled()
        ? selectedScene
        : (w >= h ? landscapeArtwork : portraitArtwork);
    if (!externalMedia && scene != null && !scene.isRecycled()) {
      float scale = Math.max(w / scene.getWidth(), h / scene.getHeight());
      float sw = w / scale, sh = h / scale;
      source.set(
          (int) ((scene.getWidth() - sw) / 2),
          (int) ((scene.getHeight() - sh) / 2),
          (int) ((scene.getWidth() + sw) / 2),
          (int) ((scene.getHeight() + sh) / 2));
      target.set(0, 0, w, h);
      paint.setAlpha(255);
      canvas.drawBitmap(scene, source, target, paint);
      paint.setColor(0x88000000);
      canvas.drawRect(0, 0, w, h, paint);
    }
    if (externalMedia) {
      paint.setColor(0x88000000);
      canvas.drawRect(0, 0, w, h, paint);
    }
    int dimPercent = session.stageDimAlpha();
    if (dimPercent > 0) {
      dimPaint.setAlpha(Math.round(dimPercent * 2.55f));
      canvas.drawRect(0, 0, w, h, dimPaint);
    }
    if (session.realm) realm(canvas, w, h);
    int lyricHeight = getHeight() - contentTop - contentBottom - 2 * safeInset;
    if (lyricHeight < 1) return;
    if (!standbyMode) {
      // The grand title card opens each played song: title + singer for the
      // opening seconds, before the interlude and the countdown.
      if (session.titleCardActive() && session.current != null) {
        drawTitleCard(canvas, w, h, contentTop + safeInset, contentBottom + safeInset);
        return;
      }
      // The effective position carries the singer's sync offset so cue selection,
      // word highlighting and the pitch wave all move together.
      long position = session.lyricPositionMs();
      int index = session.current == null ? -1 : MidiLyrics.activeIndex(session.lyrics, position);
      MidiLyrics.Cue cue = index >= 0 ? session.lyrics.get(index) : null;
      // interludeShownNow() also covers the between-song wait, so the interlude (not just
      // the countdown) owns the stage while the reserved song is prepared.
      boolean interlude = session.interludeShownNow();
      // The waiting interlude fades out across the vocal countdown so the stage
      // is clear where the first sung line lands.
      float interludeAlpha = interlude ? interludeFadeAlpha() : 1f;
      boolean interludeVisible = interlude && interludeAlpha > 0f;
      // During the vocal countdown the dim first line renders alongside the
      // (fading) interlude: the singer reads ahead while the count runs.
      boolean countdownActive = session.countdownRemainingMs() >= 0;
      // Ping-pong slots mirror the main stage: even lines own the top row, odd
      // lines the bottom row, the lit slot follows the sung line, and the dim
      // slot is pre-swapped to the upcoming line right before it is needed.
      // Before the first cue the first pair is preloaded dim so the singer can
      // read ahead immediately.
      LyricWordAnimation.PingPongSlots slots =
          session.current == null || session.lyrics.isEmpty()
              ? null
              : LyricWordAnimation.pingPong(lyricStarts(session.lyrics), index, position);
      boolean topActive = slots != null && index >= 0 && slots.topIndex == index;
      boolean bottomActive = slots != null && index >= 0 && slots.bottomIndex == index;
      String current = session.current == null ? "Your music. Your stage."
          : interludeVisible ? session.resolvedInterludeText()
          : slots != null ? slotLine(slots.topIndex)
          : (cue != null ? cue.line : session.current.title);
      MidiLyrics.Cue bottomCue = slots != null && slots.bottomIndex >= 0
          ? session.lyrics.get(slots.bottomIndex) : null;
      String next = session.current == null ? "Reserve your next song in CONTROL"
          : interludeVisible && !countdownActive ? ""
          : slots != null ? slotLine(slots.bottomIndex)
          : (cue != null && index + 1 < session.lyrics.size()
              ? session.lyrics.get(index + 1).line : "");
      float font = StageLyricLayout.preferredSize(
          getResources(), Math.max(0, Math.min(getWidth(), getHeight()) - 2 * safeInset), true)
          * session.lyricScale;
      if (interludeVisible && session.interludeTextSizeSp() > 0) {
        font = session.interludeTextSizeSp() * getResources().getDisplayMetrics().scaledDensity;
      }
      int lineColor = interludeVisible
          ? fadeColor(session.interludeTextColor(), interludeAlpha)
          : session.lyricActiveColor();
      String align = session.lyricAlignment();
      // Classic karaoke: staggered left/right rows, real outline, white-to-navy sweep.
      final boolean classic = "classic".equals(align) && !interludeVisible;
      // Classic KTV ping-pong: staggered lower-third rows with vector outlines;
      // the sung prefix wipes from the black rim to the deep navy rim on the fill.
      final boolean ktv = isStaggered(align) && !interludeVisible;
      // Two rows are always present: the sung line and the next line, in fixed rows.
      boolean showUpcoming = true;
      if (session.lyricAllCaps()) {
        current = oneToOneUpper(current);
        next = oneToOneUpper(next);
      }
      // KTV rows are white with vector outlines; the stroke replaces the shadow.
      int upcomingColor = ktv
          ? KTV_BASE_FILL
          : argb((int) Math.round(session.lyricUpcomingOpacity() * 255), 0xB9, 0xD8, 0xE8);
      String upcomingLine = showUpcoming ? next : "";
      boolean echo = bottomCue != null && bottomCue.echo;
      boolean topEcho = slots != null && slots.topIndex >= 0
          && session.lyrics.get(slots.topIndex).echo;
      // The staggered pair takes percentage side margins; the other looks keep 18dp.
      boolean landscape = w >= h;
      int sideMargin = ktv
          ? (landscape ? Math.max(dp(24), Math.round(w * 0.06f))
                       : Math.max(dp(18), Math.round(w * 0.05f)))
          : dp(18);
      int width = getWidth() - 2 * sideMargin - 2 * safeInset;
      // The pair block stays inset from the edges on every stage: wide stages
      // are capped by font size, narrow portrait stages by 90% of the width,
      // with the font shrunk so both rows stay on a single line.
      if (classic) {
        lyricPaint.setTextSize(font);
        int classicCap = Math.min(Math.round(width * .9f), Math.round(font * 20f));
        int longest = Math.max((int) Math.ceil(lyricPaint.measureText(current)),
            (int) Math.ceil(lyricPaint.measureText(upcomingLine)));
        if (longest > classicCap) font = font * classicCap / (float) longest;
      }
      final int pairWidth = classic
          ? Math.min(Math.round(width * .9f), Math.round(font * 20f))
          : width;
      int padding = Math.min(dp(18), lyricHeight / 10);
      int height = lyricHeight - 2 * padding;
      // Ordinary alternating lyrics keep the existing renderer with no duet work; the
      // presence check itself is memoised by list identity inside DuetState.
      DuetState duet = DuetState.hasDuetCues(session.lyrics)
          ? DuetState.resolve(session.lyrics, position) : null;
      if (duet != null && duet.duet && !interludeVisible && session.current != null) {
        lyricPaint.setTextSize(font);
        lyricPaint.setColor(lineColor);
        applyOutline(lyricPaint, session.lyricOutline());
        duetRenderer.draw(canvas, duet, position, session.duetFocus(), lyricPaint,
            dp(18) + safeInset, contentTop + safeInset + padding, width, height,
            getResources().getDisplayMetrics().density, session.lyricAllCaps(), align);
        ghostLyrics = null;
        visibleLyrics = null;
        cachedWidth = -1;
      } else if (width > 0) {
        if (!current.equals(cachedCurrent) || !upcomingLine.equals(cachedNext)
            || echo != cachedEcho || pairWidth != cachedWidth || height != cachedHeight
            || font != cachedSize || lineColor != cachedColor
            || upcomingColor != cachedUpcomingColor || !align.equals(cachedAlign)) {
          // Fixed slots: the ghost crossfade only covers the real handoff when
          // the standby interlude steps down. Normal line advances swap lit
          // slots with no text change (the incoming line was preloaded), and
          // the pre-swap rewrites only the dim slot, so neither fades.
          if (visibleLyrics != null && !interludeVisible && !cachedInterlude
              && !cachedCurrent.isEmpty()) {
            ghostLyrics = visibleLyrics;
            ghostX = lastX;
            ghostTop = lastTop;
            // The dissolve finishes inside this line's own life: on fast-paced
            // songs the previous pair would still be visible when the next pair
            // starts fading in, so the text ghosts. 60% of the remaining time,
            // clamped to the normal fade, keeps every line fully opaque at some
            // point without ever overlapping the previous one.
            long nextMs = index + 1 < session.lyrics.size()
                ? session.lyrics.get(index + 1).milliseconds : Long.MAX_VALUE;
            long remaining = nextMs - position;
            fadeMs = remaining <= 0 ? 80L : Math.min(LINE_FADE_MS, Math.max(80L, remaining * 3 / 5));
            fadeStartMs = SystemClock.elapsedRealtime();
          }
          cachedInterlude = interludeVisible;
          cachedCurrent = current;
          cachedNext = upcomingLine;
          cachedEcho = echo;
          cachedWidth = pairWidth;
          cachedHeight = height;
          cachedSize = font;
          cachedColor = lineColor;
          cachedUpcomingColor = upcomingColor;
          cachedAlign = align;
          lyricPaint.setTextSize(font);
          applyOutline(lyricPaint, session.lyricOutline());
          TextPaint preview = new TextPaint(lyricPaint);
          // Both slots render at the same size as the sung line so the two-line
          // block keeps a stable height: a sung line never grows and the rows
          // never jump as the active cue advances.
          preview.setTextSize(font);
          Layout.Alignment la = "left".equals(align)
              ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_CENTER;
          if (classic) {
            // The stroke replaces the drop shadow, and the rows get a roomier gap.
            lyricPaint.clearShadowLayer();
            preview.clearShadowLayer();
            visibleLyrics = StageLyricLayout.fit(current, lyricPaint, upcomingLine, preview,
                pairWidth, height, Math.max(dp(12), Math.round(font * .22f)), dp(18),
                Layout.Alignment.ALIGN_NORMAL, Layout.Alignment.ALIGN_OPPOSITE);
            visibleLyrics.setClassic(StageLyricLayout.Classic.forOutline(session.lyricOutline(), lineColor));
          } else if (ktv) {
            // The stroke replaces the drop shadow; the pair staggers left/right in
            // the full-width box (percentage side margins already shape `width`).
            lyricPaint.clearShadowLayer();
            preview.clearShadowLayer();
            visibleLyrics = StageLyricLayout.fit(current, lyricPaint, upcomingLine, preview,
                width, height, Math.max(dp(10), Math.min(dp(22), Math.round(font * .26f))),
                dp(18),
                Layout.Alignment.ALIGN_NORMAL, Layout.Alignment.ALIGN_OPPOSITE);
          } else {
            visibleLyrics = StageLyricLayout.fit(current, lyricPaint, upcomingLine, preview,
                width, height, dp(12), dp(18), la);
          }
        }
        // The lit slot follows the sung line. Colors are applied per frame (the
        // layouts keep the same paint references), so a slot swap never rebuilds
        // the text and the rows stay perfectly still. KTV rows carry their palette
        // in the SlotStyle, so the per-frame color is redundant there.
        if (visibleLyrics != null && !ktv) {
          visibleLyrics.current.getPaint().setColor(
              topActive || interludeVisible ? lineColor : upcomingColor);
          if (visibleLyrics.next != null) {
            visibleLyrics.next.getPaint().setColor(bottomActive ? lineColor
                : (echo ? 0x55FFFFFF : upcomingColor));
          }
        }
        if (visibleLyrics != null && classic) {
          // A slot whose line came before the sung one stays navy until it is replaced.
          visibleLyrics.setSungState(
              slots != null && slots.topIndex >= 0 && slots.topIndex < index,
              slots != null && slots.bottomIndex >= 0 && slots.bottomIndex < index);
        }
        float x = (w - pairWidth) / 2f;
        if (interludeVisible && "side".equals(session.interludeImagePlacement())
            && w > h)
          x += width * .25f;
        // The row anchor uses a fixed reference height, not the current pair's
        // measured height, so a short line never drags the rows it replaces.
        float refHeight = font * 2.4f + dp(18);
        float blockTop = contentTop + safeInset + padding
            + Math.max(0, height - refHeight) * (fullscreenMode ? .45f : .5f);
        if ("bottom".equals(align) || classic) {
          blockTop = contentTop + safeInset + padding
              + Math.max(0, height - visibleLyrics.height());
        }
        if (ktv) {
          // KTV rows sit in the lower third, breathing room below. The
          // reference height keeps the anchor stable when the pair is short.
          int ktvBottomPad = Math.min(
              landscape ? Math.max(dp(12), Math.round(lyricHeight * 0.06f))
                        : Math.max(dp(14), Math.round(lyricHeight * 0.05f)),
              Math.max(dp(6), Math.round((height - refHeight) * 0.25f)));
          blockTop = contentTop + safeInset + padding
              + Math.max(0, height - Math.max(refHeight, visibleLyrics.height())
                  - ktvBottomPad);
        }
        if ("left".equals(align)) x = dp(18) + safeInset;
        if (ktv) x = sideMargin + safeInset;
        lastX = x;
        lastTop = blockTop;
        long fadeAge = fadeStartMs >= 0 ? SystemClock.elapsedRealtime() - fadeStartMs
            : Long.MAX_VALUE;
        float fadeIn = fadeAge < fadeMs ? fadeAge / (float) fadeMs : 1f;
        final float drawX = x, drawTop = blockTop;
        canvas.save();
        canvas.clipRect(safeInset, contentTop + safeInset,
            w - safeInset, h - contentBottom - safeInset);
        if (interludeVisible) {
          // Interlude legibility: glow halo or drop shadow replace the lyric
          // outline for interlude frames (shadow layers read at draw time).
          if (session.interludeGlow())
            lyricPaint.setShadowLayer(dp(10), 0, 0, 0x8076E4FF);
          else if (session.interludeShadowDp() > 0)
            lyricPaint.setShadowLayer(
                session.interludeShadowDp()
                    * getResources().getDisplayMetrics().density, 0,
                dp(2), 0xB0000000);
          else applyOutline(lyricPaint, session.lyricOutline());
          drawInterludeImage(canvas, w, h, width, lyricHeight, interludeAlpha);
        }
        String anim = interludeVisible ? session.interludeAnimation() : "static";
        long now = SystemClock.elapsedRealtime();
        float t = now / 1000f;
        if (visibleLyrics != null && ktv) {
          float topAlpha = topEcho ? 0.5f
              : Math.max(0.2f, Math.min(1f, session.lyricUpcomingOpacity()));
          float bottomAlpha = echo ? 0.5f
              : Math.max(0.2f, Math.min(1f, session.lyricUpcomingOpacity()));
          int outlineLevel = session.lyricOutline();
          // Rebuild a slot palette only when its inputs changed (no per-frame
          // allocation - the lint DrawAllocation debt gate forbids it).
          if (ktvTopSlot == null || ktvOutline != outlineLevel
              || ktvTopActive != topActive || ktvTopEcho != topEcho
              || ktvTopColor != lineColor || ktvTopAlpha != topAlpha) {
            ktvTopSlot = buildKtvSlotStyle(topActive, topEcho,
                strokeRatioForOutline(outlineLevel), lineColor, topAlpha);
            ktvTopActive = topActive; ktvTopEcho = topEcho; ktvTopColor = lineColor;
            ktvTopAlpha = topAlpha; ktvOutline = outlineLevel;
          }
          if (ktvBottomSlot == null || ktvOutline != outlineLevel
              || ktvBottomActive != bottomActive || ktvBottomEcho != echo
              || ktvBottomColor != lineColor || ktvBottomAlpha != bottomAlpha) {
            ktvBottomSlot = buildKtvSlotStyle(bottomActive, echo,
                strokeRatioForOutline(outlineLevel), lineColor, bottomAlpha);
            ktvBottomActive = bottomActive; ktvBottomEcho = echo; ktvBottomColor = lineColor;
            ktvBottomAlpha = bottomAlpha; ktvOutline = outlineLevel;
          }
          if (ktvGhostSlot == null || ktvGhostDirty || ktvOutline != outlineLevel
              || ktvGhostColor != lineColor
              || ktvGhostAlpha != session.lyricUpcomingOpacity()) {
            ktvGhostSlot = buildKtvSlotStyle(false, false,
                strokeRatioForOutline(outlineLevel), lineColor,
                session.lyricUpcomingOpacity());
            ktvGhostColor = lineColor; ktvGhostAlpha = session.lyricUpcomingOpacity();
            ktvOutline = outlineLevel;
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
                () -> ghostLyrics.drawStroked(canvas, ghostX, ghostTop, 0f, 0f, ghost, ghost));
          } else {
            withAlpha(canvas, 1f - fadeIn,
                () -> ghostLyrics.draw(canvas, ghostX, ghostTop, 0, 0));
          }
        }
        if ("pulse".equals(anim)) {
          withAlpha(canvas, fadeIn, () -> {
            float pulse = 1f + .05f * (float) Math.sin(t * 2.4);
            float cx = drawX + width / 2f, cy = drawTop + visibleLyrics.height() / 2f;
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(pulse, pulse);
            canvas.translate(-cx, -cy);
            visibleLyrics.draw(canvas, drawX, drawTop, 0, 0);
            canvas.restore();
          });
        } else if ("marquee".equals(anim)) {
          withAlpha(canvas, fadeIn, () -> {
            float textW = visibleLyrics.current.getWidth();
            float total = width + textW;
            // Slow readable scroll: px per second scaled to the text size, with
            // seconds (not milliseconds) as the time base. The speed selector
            // scales it; direction flips the entry side.
            float densityPx = getResources().getDisplayMetrics().density;
            float speedMul = session.interludeMarqueeSpeed() == 0 ? .5f
                : session.interludeMarqueeSpeed() == 2 ? 2f : 1f;
            float speed = 40f * densityPx
                * (lyricPaint.getTextSize() / (40f * densityPx)) * speedMul;
            double progress = total <= 0 ? 0 : (now / 1000.0 * speed) % total;
            float startX = "ltr".equals(session.interludeMarqueeDir())
                ? -(float) progress
                : width - (float) progress;
            visibleLyrics.draw(canvas, startX, drawTop, 0, 0);
            visibleLyrics.draw(canvas, startX + total, drawTop, 0, 0);
          });
        } else if (ktv) {
          float topChars = topActive
              ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f;
          float bottomChars = bottomActive
              ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f;
          // Line-timed cues (no syllable fragments) light the whole active line
          // in the navy outline.
          if (topActive && !hasFragments(cue)) {
            topChars = visibleLyrics.current.getText().length();
          }
          if (bottomActive && visibleLyrics.next != null && !hasFragments(cue)) {
            bottomChars = visibleLyrics.next.getText().length();
          }
          final float finalTopChars = topChars;
          final float finalBottomChars = bottomChars;
          final StageLyricLayout.SlotStyle topSlot = ktvTopSlot;
          final StageLyricLayout.SlotStyle bottomSlot = ktvBottomSlot;
          withAlpha(canvas, fadeIn,
              () -> visibleLyrics.drawStroked(canvas, drawX, drawTop,
                  finalTopChars, finalBottomChars, topSlot, bottomSlot));
        } else {
          withAlpha(canvas, fadeIn,
              () -> visibleLyrics.draw(canvas, drawX, drawTop,
                  topActive ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f,
                  bottomActive ? LyricWordAnimation.highlightedCharacters(cue, position) : 0f,
                  highlightColor(lineColor)));
        }
        if (cue != null) {
          // The pitch wave follows the sung slot, wherever it sits.
          StaticLayout activeLayout = bottomActive ? visibleLyrics.next : visibleLyrics.current;
          float activeTop = bottomActive && visibleLyrics.next != null
              ? blockTop + visibleLyrics.current.getHeight() + visibleLyrics.gap : blockTop;
          drawPitchWave(canvas, activeLayout, x, activeTop, cue, position);
        }
        if (interludeVisible && session.interludeShowVisualizer())
          drawVisualizerBars(canvas, w, h, t);
        if ((ghostLyrics != null || (interlude && session.countdownRemainingMs() >= 0))
            && isAttachedToWindow()) {
          postInvalidateOnAnimation();
        }
        canvas.restore();
      }
      if (session.lyricShowCountdown() && session.countdownRemainingMs() >= 0) {
        drawCountdownDots(canvas, w);
      }
    }
    boolean showWatermark = session.interludeShownNow()
        ? session.interludeShowWatermark() : session.lyricShowWatermark();
    if (showWatermark) {
      paint.setTextSize(dp(11));
      paint.setTextAlign(Paint.Align.RIGHT);
      paint.setColor(0xBFF6CE77);
      canvas.drawText("KANTA", w - dp(14) - safeInset + burnShiftX,
          h - contentBottom - dp(8) - safeInset + burnShiftY, paint);
    }
    // Animated interlude states and the vocal countdown need continuous frames; the
    // session clock alone is too slow for a marquee.
    boolean interludeFrames = session.interludeShownNow()
        && (!"static".equals(session.interludeAnimation())
            || session.interludeShowVisualizer()
            || session.countdownRemainingMs() >= 0);
    if (isAttachedToWindow()
        && (interludeFrames || session.titleCardActive()
            || (session.lyricShowCountdown() && session.countdownRemainingMs() >= 0))) {
      postInvalidateOnAnimation();
    }
  }

  /** Grand title display at the opening of playback: title + singer with a
   *  decorative rule. Self-animates while its window is open. */
  private void drawTitleCard(Canvas canvas, float w, float h, float contentTop, float contentBottom) {
    long start = session.titleCardStartRealtime();
    float age = start > 0 ? Math.max(0L, SystemClock.elapsedRealtime() - start) : 3000L;
    float enter = Math.min(1f, age / 400f);
    enter = 1f - (1f - enter) * (1f - enter);
    float pulse = age >= 400f ? 1f + .008f * (float) Math.sin(age / 625.0) : 1f;
    float scale = (0.94f + 0.06f * enter) * pulse;
    float areaH = Math.max(1f, h - contentTop - contentBottom);
    float titleSize = Math.max(20f, Math.min(w, areaH) / 8f);
    // A long title must never run past the stage edges: shrink the card font (and the
    // derived singer/rule metrics with it) until the title fits the usable width.
    String cardTitle = session.current.title;
    titlePaint.setTextSize(titleSize);
    float measuredTitle = cardTitle == null ? 0f : titlePaint.measureText(cardTitle);
    float titleCap = w * .88f;
    if (measuredTitle > titleCap) titleSize = Math.max(20f, titleSize * titleCap / measuredTitle);
    boolean subPresent = !titleCardSubCache.isEmpty();
    float subSize = titleSize * .42f;
    float gap = titleSize * .55f;
    float centerY = contentTop + areaH * .48f;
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
    canvas.drawText(session.current.title, w / 2f, titleBase, titlePaint);
    if (subPresent) {
      titleSubPaint.setColor(0xE6DCE9F2);
      titleSubPaint.setAlpha(Math.round(230 * enter));
      titleSubPaint.setTextSize(subSize);
      titleSubPaint.setShadowLayer(titleSize * .18f, 0, titleSize * .04f, 0x99000000);
      canvas.drawText(titleCardSubCache, w / 2f, titleBase + gap + subSize * .8f, titleSubPaint);
    }
    canvas.restore();
    if (session.titleCardActive()) postInvalidateOnAnimation();
  }

  private void drawPitchWave(
      Canvas canvas,
      StaticLayout layout,
      float originX,
      float originY,
      MidiLyrics.Cue cue,
      long positionMilliseconds) {
    if (layout == null) return;
    float energy =
        LyricWordAnimation.pitchEnergy(
            session.currentPitchHz(), session.measuredAtMs(), SystemClock.elapsedRealtime());
    if (energy <= 0.02f) return;

    int[] fragment = LyricWordAnimation.activeFragment(cue, positionMilliseconds);
    int start = fragment[0];
    int end = fragment[1];
    if (start >= end) return;

    float density = getResources().getDisplayMetrics().density;
    float timeSeconds = SystemClock.elapsedRealtime() / 1000f;
    float amplitude = 4f * density * energy;

    wavePaint.setTextSize(layout.getPaint().getTextSize());
    wavePaint.setColor(0xFFE9FFFF);

    for (int i = start; i < end && i < cue.line.length(); i++) {
      if (Character.isWhitespace(cue.line.charAt(i))) continue;
      int line = layout.getLineForOffset(i);
      float glyphX = layout.getPrimaryHorizontal(i);
      float baseline = layout.getLineBaseline(line);
      float phase = timeSeconds * 7f + i * 1.9f;
      float dy = (float) Math.sin(phase) * amplitude;
      float scale = 1f + 0.18f * energy * (float) Math.sin(phase + 0.8f);
      canvas.save();
      canvas.translate(originX + glyphX, originY + baseline + dy);
      canvas.scale(scale, scale);
      canvas.drawText(cue.line, i, i + 1, 0f, 0f, wavePaint);
      canvas.restore();
    }
  }

  private void realm(Canvas canvas, float width, float height) {
    // Realm: animated starfield that responds to the music
    double travel = (SystemClock.elapsedRealtime() % 60000) / 60000.0;
    // Use session energy to drive particle intensity
    float energy = 1f + (session.currentPitchHz() > 0 ? 0.5f : 0f);
    for (int i = 0; i < stars.length; i += 3) {
      double z = .15 + ((stars[i + 2] + travel) % 1.0) * 2;
      float x = (float) (width / 2 + (stars[i] - .5) * width / z * energy);
      float y = (float) (height / 2 + (stars[i + 1] - .5) * height / z * energy);
      float radius = (float) Math.min(dp(5), dp(3) / z);
      int alpha = (int) (180 / z);
      paint.setColor((alpha << 24) | 0x6FE5E8);
      if (x >= 0 && y >= 0 && x <= width && y <= height) canvas.drawCircle(x, y, radius, paint);
    }
  }

  /** Interlude image: above the message, or a dimmed full-bleed background. */
  private void drawInterludeImage(Canvas canvas, float w, float h, int width, int lyricHeight,
      float alpha) {
    if (!"image".equals(session.interludeMode())) return;
    android.graphics.drawable.Drawable interlude = session.interludeImage();
    if (interlude == null) return;
    if (alpha < 1f) {
      android.graphics.Paint layer = new android.graphics.Paint();
      layer.setAlpha((int) (Math.max(0f, alpha) * 255));
      canvas.saveLayer(null, layer);
      drawInterludeImageInner(canvas, w, h, width, lyricHeight, interlude);
      canvas.restore();
      return;
    }
    drawInterludeImageInner(canvas, w, h, width, lyricHeight, interlude);
  }

  private void drawInterludeImageInner(Canvas canvas, float w, float h, int width,
      int lyricHeight, android.graphics.drawable.Drawable interlude) {
    int iw = interlude.getIntrinsicWidth();
    int ih = interlude.getIntrinsicHeight();
    if (iw <= 0 || ih <= 0) return;
    float factor = session.interludeImageScale();
    if ("background".equals(session.interludeImagePlacement())) {
      float scale = Math.max(w / iw, h / ih) * factor;
      int dw = Math.round(iw * scale), dh = Math.round(ih * scale);
      int left = Math.round((w - dw) / 2f), top = Math.round((h - dh) / 2f);
      interlude.setBounds(left, top, left + dw, top + dh);
      interlude.draw(canvas);
      paint.setColor(0x99000000);
      canvas.drawRect(0, 0, w, h, paint);
      return;
    }
    if ("side".equals(session.interludeImagePlacement()) && w > h) {
      // Side-by-side in landscape: clip in the left band, message on the right.
      float scale = Math.min(width * .4f * factor / iw, h * .8f * factor / ih);
      int dw = Math.round(iw * scale);
      int dh = Math.round(ih * scale);
      int left = Math.round(dp(18) + (width * .35f - dw) / 2f);
      int top = Math.round(contentTop + (lyricHeight - dh) / 2f);
      interlude.setBounds(left, top, left + dw, top + dh);
      interlude.draw(canvas);
      return;
    }
    float maxW = width * .8f * factor;
    float maxH = lyricHeight * .45f * factor;
    float scale = Math.min(maxW / iw, maxH / ih);
    int dw = Math.round(iw * scale);
    int dh = Math.round(ih * scale);
    int left = Math.round((w - dw) / 2f);
    int top = Math.round(contentTop + (lyricHeight - dh) / 2f - dh * .18f);
    interlude.setBounds(left, top, left + dw, top + dh);
    interlude.draw(canvas);
  }

  private static void withAlpha(Canvas canvas, float alpha, Runnable draw) {
    float clamped = Math.max(0f, Math.min(1f, alpha));
    if (clamped >= 1f) {
      draw.run();
      return;
    }
    android.graphics.Paint layer = new android.graphics.Paint();
    layer.setAlpha((int) (clamped * 255));
    canvas.saveLayer(null, layer);
    draw.run();
    canvas.restore();
  }

  private static int fadeColor(int color, float alpha) {
    int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255) & 0xFF;
    return (color & 0x00FFFFFF) | (a << 24);
  }

  /** 1 before the countdown, 0 the moment the first sung cue can land. */
  private float interludeFadeAlpha() {
    long remaining = session.countdownRemainingMs();
    long total = session.countdownTotalMs();
    if (remaining < 0 || total <= 0) return 1f;
    return Math.max(0f, remaining / (float) total);
  }

  /** Reactive interlude visualizer: bars, circular ring, or smooth waveform. */
  private void drawVisualizerBars(Canvas canvas, float w, float h, float t) {
    float energy = LyricWordAnimation.pitchEnergy(
        session.currentPitchHz(), session.measuredAtMs(), SystemClock.elapsedRealtime());
    float density = getResources().getDisplayMetrics().density;
    float gain = 0.4f + (session.interludeVisualizerSensitivity() / 100f) * 1.2f;
    energy = Math.min(1f, energy * gain);
    String mode = session.interludeVisualizerMode();
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(0xCC76E4FF);
    if ("ring".equals(mode)) {
      float cx = w / 2f, cy = h * 0.5f;
      float maxR = Math.min(w, h) * 0.28f;
      for (int r = 0; r < 3; r++) {
        float phase = t * 2.4f + r * 0.9f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(phase);
        float radius = maxR * (0.35f + 0.65f * pulse) * (0.4f + 0.6f * Math.max(0.15f, energy));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth((3f + r) * density);
        paint.setARGB((int) ((150 - r * 35) * (0.4f + 0.6f * Math.max(0.2f, energy))), 118, 228, 255);
        canvas.drawCircle(cx, cy + burnShiftY, radius, paint);
      }
      paint.setStyle(Paint.Style.FILL);
      return;
    }
    if ("wave".equals(mode)) {
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(3f * density);
      paintPath(canvas, w, h - contentBottom - dp(28), dp(30) * Math.max(0.12f, energy), t);
      paint.setStyle(Paint.Style.FILL);
      return;
    }
    int bars = 24;
    float barW = 4f * density, gap = 3f * density;
    float totalW = bars * barW + (bars - 1) * gap;
    float x0 = (w - totalW) / 2f;
    float baseY = h - contentBottom - dp(26);
    for (int b = 0; b < bars; b++) {
      float wob = .5f + .5f * (float) Math.sin(t * 3.1 + b * .83);
      float amp = (.15f + .85f * wob) * Math.max(.18f, energy);
      float barH = Math.max(3f * density, amp * dp(34));
      canvas.drawRect(x0 + b * (barW + gap), baseY - barH, x0 + b * (barW + gap) + barW, baseY, paint);
    }
  }

  private void paintPath(Canvas canvas, float w, float baseY, float amp, float t) {
    android.graphics.Path p = new android.graphics.Path();
    p.moveTo(0, baseY);
    for (int x = 0; x <= w; x += 3) {
      float y = baseY + (float) Math.sin(x * 0.02 + t * 4f) * amp
          + (float) Math.sin(x * 0.007 + t * 2.6f) * amp * 0.5f;
      p.lineTo(x, y);
    }
    canvas.drawPath(p, paint);
  }

  /** Vocal countdown dots: one per remaining second, centered above the stage. */
  private void drawCountdownDots(Canvas canvas, float w) {
    int seconds = (int) Math.ceil(session.countdownRemainingMs() / 1000.0);
    seconds = Math.max(1, Math.min(8, seconds));
    float gapX = dp(22);
    float x0 = (w - (seconds - 1) * gapX) / 2f;
    float y0 = contentTop + (session.lyricShowTitle() ? dp(52) : dp(34));
    paint.setStyle(Paint.Style.FILL);
    // Full-brightness, larger dots: the number is the user's glance cue between songs.
    paint.setColor(0xFF76E4FF);
    for (int d = 0; d < seconds; d++) canvas.drawCircle(x0 + d * gapX, y0, dp(9), paint);
  }

  /** The slot line for a ping-pong index (-1 or out of range renders empty). */
  private String slotLine(int index) {
    if (index < 0 || index >= session.lyrics.size()) return "";
    String line = session.lyrics.get(index).line;
    return session.lyricAllCaps() ? oneToOneUpper(line) : line;
  }

  /** Cue start timestamps in the lyric clock, cached against the cue list. */
  private int[] lyricStarts(List<MidiLyrics.Cue> lyrics) {
    if (lyrics != startsSource) {
      startsSource = lyrics;
      cachedStarts = new int[lyrics.size()];
      for (int i = 0; i < lyrics.size(); i++) {
        cachedStarts[i] = (int) Math.max(0L, Math.min(Integer.MAX_VALUE,
            lyrics.get(i).milliseconds));
      }
    }
    return cachedStarts;
  }

  /** Per-character upper case: preserves length so cue offsets stay valid. */
  private static String oneToOneUpper(String value) {
    if (value == null || value.isEmpty()) return value;
    char[] out = value.toCharArray();
    for (int i = 0; i < out.length; i++) out[i] = Character.toUpperCase(out[i]);
    return new String(out);
  }

  private static int argb(int alpha, int r, int g, int b) {
    return (alpha & 0xFF) << 24 | (r << 16) | (g << 8) | b;
  }

  private void applyOutline(TextPaint p, int outline) {
    switch (outline) {
      case 0: p.setShadowLayer(0, 0, 0, 0xFF000000); break;
      case 2: p.setShadowLayer(dp(5), 0, dp(5), 0xFF000000); break;
      default: p.setShadowLayer(dp(2), 0, dp(2), 0xFF000000);
    }
  }

  /**
   * Sung-portion highlight: a fixed bright amber so the reveal is visible against
   * any chosen active color (a lightened copy of the active color vanished when the
   * active color was already warm/gold).
   */
  private static int highlightColor(int lineColor) {
    return 0xFFFFD54F;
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

  private boolean standbyMode;

  /** Standby means the presence card owns the empty stage, so draw no placeholder text. */
  void setStandbyMode(boolean standby) { standbyMode = standby; }

  /** Shifts the static overlay chrome a few px for OLED protection. */
  private void rollBurnShift() {
    int max = dp(4);
    burnShiftX = (int) (Math.random() * 2 * max) - max;
    burnShiftY = (int) (Math.random() * 2 * max) - max;
    invalidate();
  }

  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    if (session.oledShift()) burnHandler.postDelayed(burnRoll, 60_000L);
  }

  @Override
  protected void onDetachedFromWindow() {
    burnHandler.removeCallbacks(burnRoll);
    super.onDetachedFromWindow();
  }

}
