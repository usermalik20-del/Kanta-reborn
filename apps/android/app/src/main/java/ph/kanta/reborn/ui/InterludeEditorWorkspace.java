package ph.kanta.reborn.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageButton;
import androidx.core.widget.NestedScrollView;
import ph.kanta.reborn.R;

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
    void onMediaAction(int action);
  }

  public static final String MESSAGE = "message";
  public static final String MEDIA = "media";
  public static final String TYPE = "type";
  public static final String MOTION = "motion";
  public static final String OVERLAYS = "overlays";
  public static final String TIMER = "timer";
  public static final String LYRICS = "lyrics";
  public static final String MUSIC = "music";

  public static final int ACTION_ADD_IMAGE = 0;
  public static final int ACTION_REMOVE_IMAGE = 1;
  public static final int ACTION_ADD_VIDEO = 2;
  public static final int ACTION_REMOVE_VIDEO = 3;

  private static final String[][] PANELS = {
      {MESSAGE, "Message"}, {MEDIA, "Media"}, {TYPE, "Type"},
      {MOTION, "Motion"}, {OVERLAYS, "Overlays"}, {TIMER, "Timer"},
      {LYRICS, "Lyrics"}, {MUSIC, "Music"}
  };

  private final Context context;
  private final Listener listener;
  private final String selectedPanel;

  private NestedScrollView scrollInterludeEditor;
  private FrameLayout interludePreviewContainer;
  private LinearLayout interludePanelContainer;
  private LinearLayout panelSectionMedia;
  
  private TextView tvMediaImageTitle;
  private TextView tvMediaVideoTitle;
  private TextView btnActionMediaImage;
  private TextView btnActionMediaVideo;
  private View btnClearMediaImage;
  private View btnClearMediaVideo;

  public InterludeEditorWorkspace(Context context, String selectedPanel, Listener listener) {
    super(context);
    this.context = context;
    this.listener = listener;
    this.selectedPanel = normalize(selectedPanel);
    setOrientation(VERTICAL);
    setTag("kanta.screen.interlude-workspace");
    setBackgroundColor(KantaTheme.BG_MAIN);
    build();
  }

  private void build() {
    addView(MenuSurface.header(context, "Interlude editor",
        context.getString(R.string.menu_back),
        "kanta.legacy.intermission.back", listener::onBack));

    View root = LayoutInflater.from(context).inflate(R.layout.view_interlude_editor_redesigned, this, false);
    addView(root, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

    scrollInterludeEditor = root.findViewById(R.id.scrollInterludeEditor);
    scrollInterludeEditor.setTag("kanta.interlude.panel.scroll");

    interludePreviewContainer = root.findViewById(R.id.interludePreviewContainer);
    MiniStagePreview preview = new MiniStagePreview(context);
    preview.setTag("kanta.interlude.preview.pinned");
    // Match the 16:9 host: with default wrap_content params the preview
    // measures to zero and the pinned monitor renders empty.
    interludePreviewContainer.addView(preview, new FrameLayout.LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

    interludePanelContainer = root.findViewById(R.id.interludePanelContainer);
    panelSectionMedia = root.findViewById(R.id.panelSectionMedia);

    setupChips(root);
    setupMediaSlotWiring(root);

    // The selected panel's controls mount into a static host in the layout, so the
    // panel container always has both its media section and its dynamic child.
    LinearLayout dynamicPanelHost = root.findViewById(R.id.interludePanelDynamic);
    dynamicPanelHost.setPadding(dp(16), dp(4), dp(16), dp(20));

    updatePanelVisibility(selectedPanel, dynamicPanelHost);
    listener.buildPanel(selectedPanel, dynamicPanelHost);
    listener.onPreviewReady(preview);
  }

  private void setupChips(View root) {
    int[] chipIds = {
        R.id.tabInterludeMessage, R.id.tabInterludeMedia, R.id.tabInterludeType, R.id.tabInterludeMotion,
        R.id.tabInterludeOverlays, R.id.tabInterludeTimer, R.id.tabInterludeLyrics, R.id.tabInterludeMusic
    };
    int[] iconIds = {
        R.id.ivTabMessage, R.id.ivTabMedia, R.id.ivTabType, R.id.ivTabMotion,
        R.id.ivTabOverlays, R.id.ivTabTimer, R.id.ivTabLyrics, R.id.ivTabMusic
    };
    int[] labelIds = {
        R.id.tvTabMessage, R.id.tvTabMedia, R.id.tvTabType, R.id.tvTabMotion,
        R.id.tvTabOverlays, R.id.tvTabTimer, R.id.tvTabLyrics, R.id.tvTabMusic
    };

    for (int i = 0; i < PANELS.length; i++) {
      String key = PANELS[i][0];
      View chip = root.findViewById(chipIds[i]);
      ImageView icon = root.findViewById(iconIds[i]);
      TextView label = root.findViewById(labelIds[i]);

      chip.setTag("kanta.interlude.panel." + key);
      chip.setOnClickListener(v -> {
        if (!key.equals(this.selectedPanel)) {
          listener.onPanelSelected(key);
          updateChipStyles(key);
        }
      });
    }
    // The panel rail marker lives on the first chip row itself. It must NOT be
    // a standalone view added to this weighted column: a bare placeholder View
    // there was measured full-height on device, leaving the weighted scroll
    // nothing to distribute (the blank Interlude page in 1031/1032).
    View firstChip = root.findViewById(chipIds[0]);
    View rail = firstChip.getParent() instanceof View ? (View) firstChip.getParent() : firstChip;
    rail.setTag("kanta.interlude.panel.rail");
    updateChipStyles(selectedPanel);
  }

  private void updateChipStyles(String selectedKey) {
    int[] chipIds = {
        R.id.tabInterludeMessage, R.id.tabInterludeMedia, R.id.tabInterludeType, R.id.tabInterludeMotion,
        R.id.tabInterludeOverlays, R.id.tabInterludeTimer, R.id.tabInterludeLyrics, R.id.tabInterludeMusic
    };
    int[] iconIds = {
        R.id.ivTabMessage, R.id.ivTabMedia, R.id.ivTabType, R.id.ivTabMotion,
        R.id.ivTabOverlays, R.id.ivTabTimer, R.id.ivTabLyrics, R.id.ivTabMusic
    };
    int[] labelIds = {
        R.id.tvTabMessage, R.id.tvTabMedia, R.id.tvTabType, R.id.tvTabMotion,
        R.id.tvTabOverlays, R.id.tvTabTimer, R.id.tvTabLyrics, R.id.tvTabMusic
    };

    for (int i = 0; i < PANELS.length; i++) {
      String key = PANELS[i][0];
      View chip = findViewById(chipIds[i]);
      ImageView icon = findViewById(iconIds[i]);
      TextView label = findViewById(labelIds[i]);
      if (chip == null) continue;

      boolean isSelected = key.equals(selectedKey);
      chip.setBackgroundResource(isSelected ? R.drawable.bg_tool_chip_selected : R.drawable.bg_tool_chip_unselected);
      icon.setColorFilter(isSelected ? Color.parseColor("#38BDF8") : Color.parseColor("#94A3B8"));
      label.setTextColor(isSelected ? Color.parseColor("#38BDF8") : Color.parseColor("#CBD5E1"));
      chip.setSelected(isSelected);
    }
  }

  private void setupMediaSlotWiring(View root) {
    tvMediaImageTitle = root.findViewById(R.id.tvMediaImageTitle);
    tvMediaVideoTitle = root.findViewById(R.id.tvMediaVideoTitle);
    btnActionMediaImage = root.findViewById(R.id.btnActionMediaImage);
    btnActionMediaVideo = root.findViewById(R.id.btnActionMediaVideo);
    btnClearMediaImage = root.findViewById(R.id.btnClearMediaImage);
    btnClearMediaVideo = root.findViewById(R.id.btnClearMediaVideo);

    // Runtime-contract tags carried over from the code-built media panel: the
    // emulator runtime checks look the add controls up by these exact tags.
    btnActionMediaImage.setTag("kanta.visuals.interlude.image.add");
    btnClearMediaImage.setTag("kanta.visuals.interlude.image.remove");
    btnActionMediaVideo.setTag("kanta.visuals.interlude.video.add");
    btnClearMediaVideo.setTag("kanta.visuals.interlude.video.remove");

    btnActionMediaImage.setOnClickListener(v -> listener.onMediaAction(ACTION_ADD_IMAGE));
    btnClearMediaImage.setOnClickListener(v -> listener.onMediaAction(ACTION_REMOVE_IMAGE));
    btnActionMediaVideo.setOnClickListener(v -> listener.onMediaAction(ACTION_ADD_VIDEO));
    btnClearMediaVideo.setOnClickListener(v -> listener.onMediaAction(ACTION_REMOVE_VIDEO));
  }

  public void updateMediaSlots(String imageFile, String videoFile) {
    if (tvMediaImageTitle == null) return;

    if (imageFile != null) {
      tvMediaImageTitle.setText(imageFile);
      btnActionMediaImage.setText(R.string.interlude_action_replace);
      btnClearMediaImage.setVisibility(View.VISIBLE);
    } else {
      tvMediaImageTitle.setText(R.string.interlude_media_image_title);
      btnActionMediaImage.setText(R.string.interlude_message_add);
      btnClearMediaImage.setVisibility(View.GONE);
    }

    if (videoFile != null) {
      tvMediaVideoTitle.setText(videoFile);
      btnActionMediaVideo.setText(R.string.interlude_action_replace);
      btnClearMediaVideo.setVisibility(View.VISIBLE);
    } else {
      tvMediaVideoTitle.setText(R.string.interlude_media_video_title);
      btnActionMediaVideo.setText(R.string.interlude_message_add);
      btnClearMediaVideo.setVisibility(View.GONE);
    }
  }

  private void updatePanelVisibility(String panel, LinearLayout dynamicPanelHost) {
    panelSectionMedia.setVisibility(MEDIA.equals(panel) ? View.VISIBLE : View.GONE);
    dynamicPanelHost.setTag("kanta.interlude.panel.visible." + panel);
  }

  private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }

  private static String normalize(String panel) {
    if (panel != null) {
      for (String[] item : PANELS) if (item[0].equals(panel)) return panel;
    }
    return MESSAGE;
  }
}
