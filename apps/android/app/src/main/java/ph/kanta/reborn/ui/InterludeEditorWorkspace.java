package ph.kanta.reborn.ui;

import android.content.Context;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * Presentation-only shell for the Interlude editor. The preview and panel rail
 * remain mounted while the selected panel is the only vertically scrolling area.
 * Playback, media and settings ownership stay with the activity/session callback.
 */
@android.annotation.SuppressLint("ViewConstructor")
public final class InterludeEditorWorkspace extends LinearLayout {
  public interface Listener {
    void onBack();
    void onPanelSelected(String panel);
    void buildPanel(String panel, LinearLayout target);
    void onPreviewReady(MiniStagePreview preview);
  }

  public static final String MESSAGE = "message";
  public static final String MEDIA = "media";
  public static final String TYPE = "type";
  public static final String MOTION = "motion";
  public static final String OVERLAYS = "overlays";
  public static final String TIMER = "timer";
  public static final String LYRICS = "lyrics";
  public static final String MUSIC = "music";

  private static final String[][] PANELS = {
      {MESSAGE, "Message"}, {MEDIA, "Media"}, {TYPE, "Type"},
      {MOTION, "Motion"}, {OVERLAYS, "Overlays"}, {TIMER, "Timer"},
      {LYRICS, "Lyrics"}, {MUSIC, "Music"}
  };

  private final Context context;
  private final Listener listener;
  private final float density;
  private final String selectedPanel;

  public InterludeEditorWorkspace(Context context, String selectedPanel, Listener listener) {
    super(context);
    this.context = context;
    this.listener = listener;
    this.density = context.getResources().getDisplayMetrics().density;
    this.selectedPanel = normalize(selectedPanel);
    setOrientation(VERTICAL);
    setTag("kanta.screen.interlude-workspace");
    setBackgroundColor(KantaTheme.BG_MAIN);
    build();
  }

  private int dp(int value) { return Math.round(value * density); }

  private void build() {
    addView(MenuSurface.header(context, "Interlude editor",
        context.getString(ph.kanta.reborn.R.string.menu_back),
        "kanta.legacy.intermission.back", listener::onBack));

    MiniStagePreview preview = new MiniStagePreview(context);
    preview.setTag("kanta.interlude.preview.pinned");
    LayoutParams previewParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(160));
    previewParams.setMargins(dp(16), dp(2), dp(16), dp(6));
    addView(preview, previewParams);

    HorizontalScrollView railScroll = new HorizontalScrollView(context);
    railScroll.setTag("kanta.interlude.panel.rail");
    railScroll.setHorizontalScrollBarEnabled(false);
    LinearLayout rail = new LinearLayout(context);
    rail.setOrientation(HORIZONTAL);
    rail.setPadding(dp(12), 0, dp(12), dp(6));
    for (String[] item : PANELS) {
      String key = item[0];
      Button button = KantaTheme.secondaryButton(context, item[1], view -> {
        if (!key.equals(this.selectedPanel)) listener.onPanelSelected(key);
      });
      boolean selected = key.equals(selectedPanel);
      button.setTag("kanta.interlude.panel." + key);
      button.setSelected(selected);
      button.setAllCaps(false);
      button.setTextSize(12);
      button.setMinHeight(dp(48));
      button.setContentDescription(item[1] + (selected ? ", selected" : ""));
      if (selected) button.setTextColor(KantaTheme.PRIMARY_CYAN);
      LayoutParams buttonParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
      buttonParams.setMargins(dp(3), 0, dp(3), 0);
      rail.addView(button, buttonParams);
    }
    railScroll.addView(rail);
    addView(railScroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    ScrollView panelScroll = new ScrollView(context);
    panelScroll.setTag("kanta.interlude.panel.scroll");
    panelScroll.setFillViewport(true);
    LinearLayout panel = new LinearLayout(context);
    panel.setOrientation(VERTICAL);
    panel.setTag("kanta.interlude.panel.visible." + selectedPanel);
    panel.setPadding(dp(16), dp(4), dp(16), dp(20));
    listener.buildPanel(selectedPanel, panel);
    panelScroll.addView(panel);
    addView(panelScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    listener.onPreviewReady(preview);
  }

  private static String normalize(String panel) {
    if (panel != null) {
      for (String[] item : PANELS) if (item[0].equals(panel)) return panel;
    }
    return MESSAGE;
  }
}
