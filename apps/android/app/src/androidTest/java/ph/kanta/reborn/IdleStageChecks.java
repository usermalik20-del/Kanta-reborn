package ph.kanta.reborn;

import android.content.Context;
import android.view.View;
import android.widget.TextView;
import java.util.Collections;
import java.util.UUID;
import ph.kanta.reborn.core.ReservationQueue;
import ph.kanta.reborn.core.Song;
import ph.kanta.reborn.stage.StagePresenceOverlay;

/** Detached production view checks; never alters the running session's queue or entry. */
final class IdleStageChecks {
  static void run(Context context) {
    StagePresenceOverlay overlay = new StagePresenceOverlay(context);
    TextView code = text(overlay, "code");
    check("000000".contentEquals(code.getText()), "Six-zero empty placeholder");
    for (String entry : new String[]{"0", "00123", "123456", "1234567"}) {
      overlay.setEnteredCode(entry);
      check(entry.contentEquals(code.getText()), "Entry must not be padded or truncated");
    }
    overlay.setEnteredCode("artist search");
    check("000000".contentEquals(code.getText()), "Search is not a numeric code");
    overlay.setEnteredCode(null);
    check("000000".contentEquals(code.getText()), "Null entry placeholder");
    ReservationQueue queue = new ReservationQueue();
    Song song = new Song("idle-test", "A different queued title", "Known artist", "00123", "idle.mid", false);
    queue.reserve(UUID.randomUUID(), song, "Singer is not artist");
    overlay.bindQueueSnapshot(queue.snapshot());
    check(song.title.contentEquals(text(overlay, "title").getText()), "Queue title projection");
    check(song.artist.contentEquals(text(overlay, "artist").getText()), "Queue artist projection");
    check(text(overlay, "next").getVisibility() == View.VISIBLE, "Queued heading shown");
    check(text(overlay, "play").getVisibility() == View.VISIBLE, "Queued Play hint shown");
    overlay.setEnteredCode("00123");
    overlay.bindQueueSnapshot(queue.snapshot());
    check("00123".contentEquals(code.getText()), "Queue publication preserves typed entry");
    float density = context.getResources().getDisplayMetrics().density;
    for (int[] bounds : new int[][]{{320, 220}, {360, 480}, {800, 240}, {800, 600}}) {
      int width = (int) (bounds[0] * density), height = (int) (bounds[1] * density);
      overlay.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
      overlay.layout(0, 0, width, height);
      View block = overlay.getChildAt(0);
      check(block.getTop() >= 0 && block.getBottom() <= height, "Idle stack fits height");
      check(block.getLeft() >= 0 && block.getRight() <= width, "Idle stack fits width");
      int previousBottom = 0;
      for (String tag : new String[]{"brand", "heading", "next", "title", "artist", "play",
          "instruction", "explore", "code-label", "code"}) {
        TextView row = text(overlay, tag);
        check(row.getTop() >= previousBottom, "Idle rows must not overlap");
        previousBottom = row.getBottom();
      }
      check(code.getPaint().getShader() != null, "Gold sheen rebuilt at measured text size");
      check(code.getLayout().getEllipsisCount(0) == 0, "Actual code remains complete");
    }
    overlay.bind(song);
    check(overlay.getVisibility() == View.GONE, "Performance hides idle surface");
    overlay.bind(null);
    queue.clear();
    queue.reserve(UUID.randomUUID(), new Song("unknown", "Unknown artist song", "", "3", "other.mid", false), "");
    overlay.bindQueueSnapshot(queue.snapshot());
    check(text(overlay, "artist").getVisibility() == View.GONE, "Unknown artist hidden");
    overlay.bindQueueSnapshot(Collections.emptyList());
    for (String tag : new String[]{"next", "title", "artist", "play"})
      check(text(overlay, tag).getVisibility() == View.GONE, "Empty queue hides " + tag);
    check(text(overlay, "title").length() == 0 && text(overlay, "artist").length() == 0,
        "Empty queue clears stale metadata");
    overlay.setEnteredCode("");
    check("000000".contentEquals(code.getText()), "Clearing entry restores six zeros");
  }

  private static TextView text(StagePresenceOverlay overlay, String tag) {
    return (TextView) overlay.findViewWithTag("kanta.stage.presence." + tag);
  }

  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
}
