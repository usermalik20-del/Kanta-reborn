package ph.kanta.reborn.stage;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.TypedValue;

/** Fits the visible karaoke cues without changing their text or character offsets. */
public final class StageLyricLayout {
  public final StaticLayout current;
  public final StaticLayout next;
  public final int gap;

  private StageLyricLayout(StaticLayout current, StaticLayout next, int gap) {
    this.current = current;
    this.next = next;
    this.gap = next == null ? 0 : gap;
  }

  /**
   * Classic karaoke look: a real outline (stroke pass under the fill pass) and a
   * white-to-navy sweep. Unsung text is white with a black outline; text that
   * has been sung is navy with a white outline. Null keeps the shadow look.
   */
  public static final class Classic {
    public static final int UNSUNG_FILL = 0xFFFFFFFF;
    public static final int UNSUNG_STROKE = 0xFF000000;
    public static final int SUNG_FILL = 0xFF0A2864;
    public static final int SUNG_STROKE = 0xFFFFFFFF;
    /** Stroke width as a fraction of the text size (half of it shows outside the glyph). */
    public final float strokeRatio;
    /** Fill for text that has not been swept yet; follows the user's active lyric color. */
    public final int unsungFill;

    private Classic(float strokeRatio, int unsungFill) {
      this.strokeRatio = strokeRatio;
      this.unsungFill = unsungFill;
    }

    /** outline level: 0 none, 1 thin (default), 2 thick - same meaning as the Text outline setting. */
    public static Classic forOutline(int level) {
      return forOutline(level, UNSUNG_FILL);
    }

    /** Unsung text takes the user's active lyric color instead of plain white. */
    public static Classic forOutline(int level, int unsungFill) {
      return new Classic(level <= 0 ? 0f : level == 1 ? .10f : .15f, unsungFill);
    }
  }

  /**
   * Per-slot KTV stroke and wipe palette: a crisp rounded vector outline behind
   * the fill, and a clean sung-prefix wipe from the base fill/stroke (e.g. white
   * with a black outline) to the sung fill/stroke (e.g. white with a deep navy
   * outline). A zero strokeRatio disables the vector outline and falls back to a
   * plain dim fill.
   */
  public static final class SlotStyle {
    public final float strokeRatio;
    public final int baseFill;
    public final int baseStroke;
    public final int sungFill;
    public final int sungStroke;
    public final float alpha;

    public SlotStyle(float strokeRatio, int baseFill, int baseStroke,
        int sungFill, int sungStroke, float alpha) {
      this.strokeRatio = Math.max(0f, strokeRatio);
      this.baseFill = baseFill;
      this.baseStroke = baseStroke;
      this.sungFill = sungFill;
      this.sungStroke = sungStroke;
      this.alpha = Math.max(0f, Math.min(1f, alpha));
    }
  }

  private Classic classic;
  private boolean topDone, bottomDone;

  /** Switch this layout to the classic outline + sweep look. */
  public void setClassic(Classic classic) { this.classic = classic; }

  /** Slots whose line is already fully sung stay navy until the line is replaced. */
  public void setSungState(boolean topDone, boolean bottomDone) {
    this.topDone = topDone;
    this.bottomDone = bottomDone;
  }

  public int height() {
    return current.getHeight() + (next == null ? 0 : gap + next.getHeight());
  }

  public static float preferredSize(Resources resources, int viewportWidth, boolean largeStage) {
    float widthDp = viewportWidth / resources.getDisplayMetrics().density;
    // Screen-proportional base: the size grows smoothly with the viewport instead of
    // sitting on a flat floor, so a phone, tablet and TV stage all read naturally.
    // A typical ~411dp phone lands near 49sp, roughly 20% below the old fixed 62sp.
    float sp = largeStage ? widthDp / 8.3f : widthDp / 10f;
    sp = Math.max(largeStage ? 24f : 16f, Math.min(largeStage ? 88f : 52f, sp));
    // Density, not the system font scale: the stage font is a function of the screen
    // it is drawn on, never of the user's accessibility text size, so the same
    // viewport reads the same on every device.
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, sp, resources.getDisplayMetrics());
  }

  public static StageLyricLayout fit(String text, TextPaint style, String preview,
      TextPaint previewStyle, int width, int height, int gap, float minimumPreviewSize) {
    return fit(text, style, preview, previewStyle, width, height, gap, minimumPreviewSize,
        Layout.Alignment.ALIGN_CENTER);
  }

  public static StageLyricLayout fit(String text, TextPaint style, String preview,
      TextPaint previewStyle, int width, int height, int gap, float minimumPreviewSize,
      Layout.Alignment alignment) {
    return fit(text, style, preview, previewStyle, width, height, gap, minimumPreviewSize,
        alignment, alignment);
  }

  /**
   * Same as above with a separate alignment per row. The classic layout uses
   * ALIGN_NORMAL for the top row and ALIGN_OPPOSITE for the bottom row, so the
   * pair staggers left / right inside the same full-width box.
   */
  public static StageLyricLayout fit(String text, TextPaint style, String preview,
      TextPaint previewStyle, int width, int height, int gap, float minimumPreviewSize,
      Layout.Alignment topAlignment, Layout.Alignment bottomAlignment) {
    Layout.Alignment alignment = bottomAlignment;
    StaticLayout full = fitLine(text, style, style.getTextSize(), width, height, topAlignment);
    if (preview.isEmpty()) {
      // Two rows are always present: reserve the second row at the same size so the
      // block keeps a constant height and the row anchor never drifts when the song
      // runs out of upcoming lines.
      StaticLayout blank = create("", previewStyle, width, previewStyle.getTextSize(), alignment);
      if (full.getHeight() + gap + blank.getHeight() <= height)
        return new StageLyricLayout(full, blank, gap);
      return new StageLyricLayout(full, null, 0);
    }

    // The sung line keeps its fitted size and is never reduced to make room for
    // the upcoming line: a long cue stays fully readable while it is sung. The
    // upcoming line is the smaller preview — sized at its base ratio to the sung
    // line — and takes only the space left in the pane, shrinking to its readable
    // minimum or dropping out entirely when even that would not fit.
    float ratio = previewStyle.getTextSize() / style.getTextSize();
    float fullSize = full.getPaint().getTextSize();
    if (fullSize * ratio < minimumPreviewSize) return new StageLyricLayout(full, null, 0);
    StaticLayout minimum = create(preview, previewStyle, width, minimumPreviewSize, alignment);
    int remaining = height - full.getHeight() - gap;
    if (remaining < gap || !fits(minimum, width, remaining)) return new StageLyricLayout(full, null, 0);
    StaticLayout next = fitLine(preview, previewStyle, fullSize * ratio, width, remaining, alignment);
    if (next.getPaint().getTextSize() < minimumPreviewSize) next = minimum;
    return new StageLyricLayout(full, next, gap);
  }

  private static StaticLayout fitLine(
      String text, TextPaint paint, float preferred, int width, int height,
      Layout.Alignment alignment) {
    StaticLayout best = create(text, paint, width, preferred, alignment);
    if (fits(best, width, height)) return best;

    // StaticLayout wraps at natural break opportunities. No maxLines/ellipsis: a timed
    // cue must remain complete. Search actual glyph metrics, including custom fonts.
    float low = Math.min(1f, preferred), high = preferred;
    best = create(text, paint, width, low, alignment);
    for (int i = 0; i < 9 && high - low > .25f; i++) {
      float size = (low + high) / 2f;
      StaticLayout candidate = create(text, paint, width, size, alignment);
      if (fits(candidate, width, height)) {
        low = size;
        best = candidate;
      } else {
        high = size;
      }
    }
    return best;
  }

  private static boolean fits(StaticLayout layout, int width, int height) {
    if (layout.getHeight() > height) return false;
    for (int i = 0; i < layout.getLineCount(); i++) {
      if (layout.getLineMax(i) > width + .5f) return false;
    }
    return true;
  }

  private static StaticLayout create(String text, TextPaint prototype, int width, float size,
      Layout.Alignment alignment) {
    TextPaint paint = new TextPaint(prototype);
    paint.setTextSize(size);
    StaticLayout.Builder builder = StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
        .setAlignment(alignment)
        .setIncludePad(true);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) builder.setUseLineSpacingFromFallbacks(true);
    return builder.build();
  }

  /** Draw the pair at a shared left/top origin, using the same glyphs for the timed prefix. */
  public void draw(Canvas canvas, float x, float y, float characters, int highlightColor) {
    draw(canvas, x, y, characters, 0f, highlightColor);
  }

  /**
   * Two fixed slots (ping-pong): per-slot wipe characters at a shared
   * left/top origin. Pass 0 for the slot that is not being sung; it draws
   * through in its own dim paint while the active slot's sung prefix is
   * re-painted in the highlight color.
   */
  public void draw(Canvas canvas, float x, float y, float topCharacters,
      float bottomCharacters, int highlightColor) {
    canvas.save();
    canvas.translate(x, y);
    if (classic != null) {
      drawClassicSlot(canvas, current, topCharacters, topDone);
      if (next != null) {
        canvas.translate(0, current.getHeight() + gap);
        drawClassicSlot(canvas, next, bottomCharacters, bottomDone);
      }
      canvas.restore();
      return;
    }
    current.draw(canvas);
    if (topCharacters > 0f) drawHighlight(canvas, current, topCharacters, highlightColor);
    if (next != null) {
      canvas.translate(0, current.getHeight() + gap);
      next.draw(canvas);
      if (bottomCharacters > 0f) drawHighlight(canvas, next, bottomCharacters, highlightColor);
    }
    canvas.restore();
  }

  /**
   * KTV ping-pong draw pass: renders a crisp rounded vector outline behind each
   * slot's fill and wipes the sung prefix cleanly from the base fill/stroke to
   * the sung fill/stroke. Per-slot styles let the lit and standby rows carry
   * different palettes (active vs waiting vs echo).
   */
  public void drawStroked(Canvas canvas, float x, float y, float topCharacters,
      float bottomCharacters, SlotStyle topStyle, SlotStyle bottomStyle) {
    canvas.save();
    canvas.translate(x, y);
    drawSlot(canvas, current, topCharacters, topStyle);
    if (next != null) {
      canvas.translate(0, current.getHeight() + gap);
      drawSlot(canvas, next, bottomCharacters, bottomStyle);
    }
    canvas.restore();
  }

  private void drawSlot(Canvas canvas, StaticLayout layout, float characters, SlotStyle slot) {
    if (slot == null || slot.alpha <= 0f) return;
    int savedLayer = -1;
    if (slot.alpha < 1f) {
      float pad = layout.getPaint().getTextSize() * Math.max(0.25f, slot.strokeRatio) + 4f;
      savedLayer = canvas.saveLayerAlpha(-pad, -pad,
          layout.getWidth() + pad, layout.getHeight() + pad,
          Math.round(slot.alpha * 255f));
    }
    drawLayoutPass(canvas, layout, slot.strokeRatio, slot.baseFill, slot.baseStroke);
    if (characters > 0f) {
      drawClippedHighlight(canvas, layout, characters, slot.strokeRatio,
          slot.sungFill, slot.sungStroke);
    }
    if (savedLayer != -1) canvas.restoreToCount(savedLayer);
  }

  /** Outline pass first, fill on top: the inner half of the stroke is hidden, the outer half shows. */
  private static void drawLayoutPass(Canvas canvas, StaticLayout layout, float strokeRatio,
      int fillColor, int strokeColor) {
    TextPaint paint = layout.getPaint();
    int origColor = paint.getColor();
    Paint.Style origStyle = paint.getStyle();
    float origStrokeWidth = paint.getStrokeWidth();
    Paint.Join origJoin = paint.getStrokeJoin();
    Paint.Cap origCap = paint.getStrokeCap();

    if (strokeRatio > 0f) {
      paint.clearShadowLayer();
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(paint.getTextSize() * strokeRatio);
      paint.setStrokeJoin(Paint.Join.ROUND);
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setColor(strokeColor);
      layout.draw(canvas);
    }

    paint.setStyle(Paint.Style.FILL);
    paint.setColor(fillColor);
    layout.draw(canvas);

    paint.setColor(origColor);
    paint.setStyle(origStyle);
    paint.setStrokeWidth(origStrokeWidth);
    paint.setStrokeJoin(origJoin);
    paint.setStrokeCap(origCap);
  }

  private void drawClassicSlot(Canvas canvas, StaticLayout layout, float characters, boolean done) {
    if (done) {
      paintClassic(canvas, layout, Classic.SUNG_FILL, Classic.SUNG_STROKE);
      return;
    }
    paintClassic(canvas, layout, classic.unsungFill, Classic.UNSUNG_STROKE);
    if (characters > 0f) drawHighlight(canvas, layout, characters, Classic.SUNG_FILL);
  }

  /** Outline first, fill on top: the inner half of the stroke is hidden, the outer half shows. */
  private void paintClassic(Canvas canvas, StaticLayout layout, int fill, int stroke) {
    TextPaint paint = layout.getPaint();
    int color = paint.getColor();
    Paint.Style style = paint.getStyle();
    float width = paint.getStrokeWidth();
    Paint.Join join = paint.getStrokeJoin();
    float strokeWidth = classic.strokeRatio * paint.getTextSize();
    if (strokeWidth > 0f) {
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(strokeWidth);
      paint.setStrokeJoin(Paint.Join.ROUND);
      paint.setColor(stroke);
      layout.draw(canvas);
    }
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(fill);
    layout.draw(canvas);
    paint.setStyle(style);
    paint.setStrokeWidth(width);
    paint.setStrokeJoin(join);
    paint.setColor(color);
  }

  private final Path selection = new Path();
  private final Path glyph = new Path();
  private final Path lineBounds = new Path();
  private final RectF glyphBounds = new RectF();

  private void paintSung(Canvas canvas, StaticLayout layout, int color) {
    if (classic != null) paintClassic(canvas, layout, color, Classic.SUNG_STROKE);
    else layout.draw(canvas);
  }

  private void drawHighlight(Canvas canvas, StaticLayout layout, float characters, int color) {
    int line = 0;
    // Paint completed rows as a band. At a wrap the end offset belongs to the
    // next row, so treating it as the old row's horizontal position is incorrect.
    while (line < layout.getLineCount() && characters >= layout.getLineVisibleEnd(line)) line++;
    TextPaint paint = layout.getPaint();
    int originalColor = paint.getColor();
    paint.setColor(color);
    if (line > 0) {
      canvas.save();
      if (line < layout.getLineCount()) {
        canvas.clipRect(-layout.getWidth(), 0, 2f * layout.getWidth(), layout.getLineTop(line));
      }
      paintSung(canvas, layout, color);
      canvas.restore();
    }
    if (line < layout.getLineCount() && characters > layout.getLineStart(line)) {
      CharSequence text = layout.getText();
      int whole = (int) characters;
      if (whole > 0 && Character.isLowSurrogate(text.charAt(whole))
          && Character.isHighSurrogate(text.charAt(whole - 1))) whole--;
      layout.getSelectionPath(layout.getLineStart(line), whole, selection);
      if (characters > whole) {
        int end = whole + Character.charCount(Character.codePointAt(text, whole));
        layout.getSelectionPath(whole, end, glyph);
        if (end == layout.getLineEnd(line) && line + 1 < layout.getLineCount()) {
          // Drop the extra selection rectangles Android adds for a cross-row selection.
          lineBounds.rewind();
          lineBounds.addRect(layout.getLineLeft(line), layout.getLineTop(line),
              layout.getLineRight(line), layout.getLineBottom(line), Path.Direction.CW);
          glyph.op(lineBounds, Path.Op.INTERSECT);
        }
        glyph.computeBounds(glyphBounds, true);
        float advance = glyphBounds.width() * (characters - whole) / (end - whole);
        if (advance > 0f) {
          boolean rtl = layout.isRtlCharAt(whole);
          float left = rtl ? glyphBounds.right - advance : glyphBounds.left;
          selection.addRect(left, glyphBounds.top, left + advance, glyphBounds.bottom,
              Path.Direction.CW);
        }
      }
      canvas.save();
      canvas.clipPath(selection);
      paintSung(canvas, layout, color);
      canvas.restore();
    }
    paint.setColor(originalColor);
  }

  /**
   * Stroked sung-prefix wipe for the KTV path: completed rows are re-painted
   * with the sung fill/stroke as a band, then the active row is wiped
   * mid-glyph. Unlike drawHighlight the whole re-paint carries the outline, so
   * the sweep edge stays a clean navy rim on the white fill.
   */
  private void drawClippedHighlight(Canvas canvas, StaticLayout layout, float characters,
      float strokeRatio, int fillColor, int strokeColor) {
    int lineCount = layout.getLineCount();
    if (lineCount == 0 || characters <= 0f) return;
    float strokePad = strokeRatio > 0f
        ? layout.getPaint().getTextSize() * strokeRatio * 0.65f + 2f : 0f;
    int line = 0;
    while (line < lineCount && characters >= layout.getLineVisibleEnd(line)) line++;

    // Completed rows above the active wipe row.
    if (line > 0) {
      float top = layout.getLineTop(0) - strokePad;
      float bottom = line < lineCount
          ? layout.getLineTop(line)
          : layout.getLineBottom(line - 1) + strokePad;
      canvas.save();
      canvas.clipRect(-strokePad, top, layout.getWidth() + strokePad, bottom);
      drawLayoutPass(canvas, layout, strokeRatio, fillColor, strokeColor);
      canvas.restore();
    }

    // Partial wipe on the active row, supporting left-, center-, and right-aligned text.
    if (line < lineCount && characters > layout.getLineStart(line)) {
      CharSequence text = layout.getText();
      int lineStart = layout.getLineStart(line);
      int lineEnd = layout.getLineEnd(line);
      int lineVisibleEnd = layout.getLineVisibleEnd(line);
      int whole = Math.min(lineVisibleEnd, (int) characters);
      if (whole > lineStart && whole < text.length()
          && Character.isLowSurrogate(text.charAt(whole))
          && Character.isHighSurrogate(text.charAt(whole - 1))) {
        whole--;
      }
      float top = line == 0 ? layout.getLineTop(0) - strokePad : layout.getLineTop(line);
      float bottom = line == lineCount - 1
          ? layout.getLineBottom(line) + strokePad
          : layout.getLineBottom(line);

      boolean rtl = layout.isRtlCharAt(Math.min(whole, Math.max(0, text.length() - 1)));
      if (characters >= lineVisibleEnd) {
        canvas.save();
        canvas.clipRect(-strokePad, top, layout.getWidth() + strokePad, bottom);
        drawLayoutPass(canvas, layout, strokeRatio, fillColor, strokeColor);
        canvas.restore();
      } else {
        float wipeX;
        if (characters > whole && whole < lineEnd && whole < text.length()) {
          int end = Math.min(text.length(),
              whole + Character.charCount(Character.codePointAt(text, whole)));
          layout.getSelectionPath(whole, end, glyph);
          if (end == lineEnd && line + 1 < lineCount) {
            lineBounds.rewind();
            lineBounds.addRect(layout.getLineLeft(line), layout.getLineTop(line),
                layout.getLineRight(line), layout.getLineBottom(line), Path.Direction.CW);
            glyph.op(lineBounds, Path.Op.INTERSECT);
          }
          glyph.computeBounds(glyphBounds, true);
          float fraction = (characters - whole) / Math.max(1, end - whole);
          wipeX = rtl
              ? glyphBounds.right - glyphBounds.width() * fraction
              : glyphBounds.left + glyphBounds.width() * fraction;
        } else {
          wipeX = layout.getPrimaryHorizontal(whole);
        }
        canvas.save();
        if (rtl) {
          canvas.clipRect(wipeX, top, layout.getWidth() + strokePad, bottom);
        } else {
          canvas.clipRect(-strokePad, top, wipeX, bottom);
        }
        drawLayoutPass(canvas, layout, strokeRatio, fillColor, strokeColor);
        canvas.restore();
      }
    }
  }
}
