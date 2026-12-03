package ph.kanta.reborn.ui;

import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Visible import status attached to its source option, not a modal progress dialog. */
public final class ImportProgressPanel {
  public static final String FOLDER = "folder";
  public static final String FILES = "files";
  public static final String SHUBIDX = "shubidx";
  public static final String SOUNDFONT = "soundfont";

  private String source;
  private String message;
  private long total;
  private long copied;
  private boolean active;
  private boolean cancelling;
  private boolean success;

  public void begin(String origin) {
    source = origin;
    message = "Preparing import…";
    total = 0;
    copied = 0;
    active = true;
    cancelling = false;
  }

  public void progress(long bytesTotal, long bytesCopied, String status) {
    if (!active) return;
    total = Math.max(0, bytesTotal);
    copied = Math.max(0, bytesCopied);
    if (status != null && !status.isEmpty()) message = status;
  }

  public void cancelling() {
    if (!active) return;
    cancelling = true;
    message = "Cancelling import…";
  }

  public void complete(boolean completed, String outcome) {
    if (!active) return;
    active = false;
    cancelling = false;
    success = completed;
    message = outcome == null || outcome.isEmpty()
        ? (completed ? "Import complete." : "Import could not finish.") : outcome;
  }

  public boolean active() { return active; }
  public String source() { return source; }

  public void addTo(Context context, LinearLayout parent, String origin, Runnable cancel) {
    if (!origin.equals(source)) return;
    float density = context.getResources().getDisplayMetrics().density;
    LinearLayout panel = new LinearLayout(context);
    panel.setTag("kanta.imports.progress." + origin);
    panel.setOrientation(LinearLayout.VERTICAL);
    int inset = Math.round(12 * density);
    panel.setPadding(inset, inset, inset, inset);
    panel.setBackground(KantaTheme.backgroundDrawable(KantaTheme.SURFACE_ELEVATED, 12,
        success && !active ? KantaTheme.SUCCESS : KantaTheme.BORDER, 1, density));
    TextView label = KantaTheme.bodyText(context, message, 14);
    label.setTag("kanta.imports.progress.status." + origin);
    label.setTextColor(success && !active ? KantaTheme.SUCCESS : KantaTheme.TEXT_PRIMARY);
    panel.addView(label);
    if (active) {
      ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
      bar.setTag("kanta.imports.progress.bar." + origin);
      bar.setIndeterminate(total <= 0);
      if (total > 0) {
        bar.setMax(1000);
        bar.setProgress((int) Math.min(1000, Math.max(0, copied * (1000.0 / total))));
      }
      panel.addView(bar, new LinearLayout.LayoutParams(-1, Math.round(12 * density)));
      if (!cancelling) {
        Button stop = KantaTheme.secondaryButton(context, "Cancel import", view -> cancel.run());
        stop.setTag("kanta.imports.progress.cancel." + origin);
        panel.addView(stop);
      }
    }
    LinearLayout.LayoutParams margin = new LinearLayout.LayoutParams(-1, -2);
    margin.setMargins(0, inset / 2, 0, inset);
    parent.addView(panel, margin);
  }
}
