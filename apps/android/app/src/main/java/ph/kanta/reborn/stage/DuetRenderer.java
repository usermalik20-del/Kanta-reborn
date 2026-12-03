package ph.kanta.reborn.stage;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.TextPaint;
import java.util.ArrayList;
import java.util.List;
import ph.kanta.reborn.core.DuetState;
import ph.kanta.reborn.core.DuetTag;
import ph.kanta.reborn.core.LyricWordAnimation;
import ph.kanta.reborn.core.MidiLyrics;

/** Shared compact stacked lanes: no extra playback owner and no lyric-color override. */
public final class DuetRenderer {
  private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final List<StageLyricLayout> layouts = new ArrayList<>();
  /** Reused row scratch so the draw path does not allocate per frame. */
  private final List<MidiLyrics.Cue> rows = new ArrayList<>();
  private final StringBuilder key = new StringBuilder();
  private String cacheKey = "";

  public void draw(Canvas canvas, DuetState state, long position, DuetTag.Focus focus,
      TextPaint prototype, float x, float y, int width, int height, float density,
      boolean caps, String alignment) {
    if (width < 1 || height < 1) return;
    rows.clear();
    rows.addAll(state.active);
    rows.addAll(state.ready);
    // Stable role lanes, with each BOTH cue appearing once, never once per singer.
    final DuetState resolved = state;
    rows.sort((a, b) -> Integer.compare(lane(resolved, a), lane(resolved, b)));
    if (rows.isEmpty()) return;
    int rowHeight = Math.max(1, height / rows.size());
    float badgeHeight = Math.min(22 * density, rowHeight * .24f);
    int textHeight = Math.max(1, (int) (rowHeight - badgeHeight - 4 * density));
    key.setLength(0);
    key.append(width).append(':').append(textHeight).append(':').append(prototype.getTextSize())
        .append(':').append(prototype.getTypeface()).append(':').append(prototype.getColor())
        .append(':').append(caps).append(':').append(alignment);
    for (MidiLyrics.Cue cue : rows) key.append('\n').append(cue.line);
    // contentEquals avoids building a String every frame.
    if (cacheKey == null || !cacheKey.contentEquals(key)) {
      cacheKey = key.toString();
      layouts.clear();
      for (MidiLyrics.Cue cue : rows) {
        String text = cue.line;
        if (caps) {
          StringBuilder upper = new StringBuilder(text.length());
          for (int i = 0; i < text.length(); i++) upper.append(Character.toUpperCase(text.charAt(i)));
          text = upper.toString();
        }
        layouts.add(StageLyricLayout.fit(text, prototype, "", prototype, width,
            textHeight, 0, 1f, "left".equals(alignment)
                ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_CENTER));
      }
    }
    label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    label.setTextSize(Math.max(1, badgeHeight * .62f));
    label.setTextAlign(Paint.Align.LEFT);
    for (int i = 0; i < rows.size(); i++) {
      MidiLyrics.Cue cue = rows.get(i);
      boolean ready = state.ready.contains(cue);
      DuetTag.SingerRole role = state.roleOf(cue);
      float alpha = state.emphasis(cue, focus) * (ready ? .65f : 1f);
      int save = canvas.saveLayerAlpha(x, y, x + width, y + rowHeight, Math.round(alpha * 255));
      String text = ready ? role.name() + " · Get ready" : role.name();
      // Reset per row: a narrow badge must not shrink every later row's label.
      label.setTextSize(Math.max(1, badgeHeight * .62f));
      float badgeWidth = Math.min(width, label.measureText(text) + 14 * density);
      // Shrink the badge label as well as the lyrics on narrow/large-font surfaces.
      if (label.measureText(text) > badgeWidth - 4 * density)
        label.setTextSize(label.getTextSize() * Math.max(1, badgeWidth - 4 * density)
            / Math.max(1, label.measureText(text)));
      badge.setColor(role == DuetTag.SingerRole.S1 ? 0xFF9CE8FF
          : role == DuetTag.SingerRole.S2 ? 0xFFFFD49C : 0xFFE2D6FF);
      float bx = "left".equals(alignment) ? x : x + (width - badgeWidth) / 2;
      canvas.drawRoundRect(bx, y, bx + badgeWidth, y + badgeHeight,
          badgeHeight / 2, badgeHeight / 2, badge);
      label.setColor(0xFF101820);
      canvas.drawText(text, bx + Math.min(7 * density, badgeWidth * .1f),
          y + (badgeHeight - label.ascent() - label.descent()) / 2, label);
      StageLyricLayout layout = layouts.get(i);
      layout.draw(canvas, x, y + badgeHeight + 2 * density,
          ready ? 0 : LyricWordAnimation.highlightedCharacters(cue, position), 0xFFFFD54F);
      canvas.restoreToCount(save);
      y += rowHeight;
    }
  }

  private static int lane(DuetState state, MidiLyrics.Cue cue) {
    DuetTag.SingerRole role = state.roleOf(cue);
    if (role == DuetTag.SingerRole.BOTH) return 2;
    if (cue.laneHint != null) return "S1".equals(cue.laneHint) ? 0 : 1;
    return role == DuetTag.SingerRole.S2 ? 1 : 0;
  }
}
