package ph.kanta.reborn.ui;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.FrameLayout.LayoutParams;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import ph.kanta.reborn.R;

import java.util.HashMap;
import java.util.Map;

/**
 * Refactored Interlude editor: compact inline header, pinned upper section (live preview + 2x4 grid),
 * and a per-tab scrollable controls panel with independent scroll memory.
 */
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

  // Pinned upper section
  private LinearLayout pinnedUpperSection;
  private LinearLayout compactHeader;
  private ImageButton btnBack;
  private FrameLayout interludePreviewContainer;
  private LinearLayout[] tabChips = new LinearLayout[8];
  private ImageView[] tabIcons = new ImageView[8];
  private TextView[] tabLabels = new TextView[8];

  // Scrollable bottom section
  private NestedScrollView scrollInterludePanel;
  private LinearLayout interludePanelContainer;
  private LinearLayout panelSectionMedia;
  private LinearLayout interludePanelDynamic;

  // Media slots
  private TextView tvMediaImageTitle;
  private TextView tvMediaVideoTitle;
  private TextView btnActionMediaImage;
  private TextView btnActionMediaVideo;
  private View btnClearMediaImage;
  private View btnClearMediaVideo;

  // Per-tab scroll memory
  private final Map<String, Integer> panelScrollY = new HashMap<>();
  private String currentPanelKey;

  public InterludeEditorWorkspace(@NonNull Context context, @Nullable AttributeSet attrs) {
    super(context, attrs);
    this.context = context;
    this.listener = null;
    this.selectedPanel = normalize(attrs != null ? attrs.getAttributeValue(null, "selectedPanel") : null);
    init(null);
  }

  public InterludeEditorWorkspace(@NonNull Context context, String selectedPanel, @Nullable Listener listener) {
    super(context);
    this.context = context;
    this.listener = listener;
    this.selectedPanel = normalize(selectedPanel);
    init(listener);
  }

  private void init(Listener listener) {
    setOrientation(VERTICAL);
    setTag("kanta.screen.interlude-workspace");
    setBackgroundColor(KantaTheme.BG_MAIN);

    View root = LayoutInflater.from(context).inflate(R.layout.view_interlude_editor_redesigned, this, true);

    // Ensure panel container is clean on initial build
    if (interludePanelDynamic != null) interludePanelDynamic.removeAllViews();

    // Pinned upper section
    pinnedUpperSection = root.findViewById(R.id.pinnedUpperSection);
    compactHeader = root.findViewById(R.id.compactHeader);
    btnBack = root.findViewById(R.id.btnInterludeBack);
    interludePreviewContainer = root.findViewById(R.id.interludePreviewContainer);

    // Mini stage preview
    MiniStagePreview preview = new MiniStagePreview(context);
    preview.setTag("kanta.interlude.preview.pinned");
    interludePreviewContainer.addView(preview, new FrameLayout.LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    if (listener != null) listener.onPreviewReady(preview);

    // Tab chips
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
      LinearLayout chip = root.findViewById(chipIds[i]);
      tabChips[i] = chip;
      tabIcons[i] = root.findViewById(iconIds[i]);
      tabLabels[i] = root.findViewById(labelIds[i]);

      chip.setTag("kanta.interlude.panel." + key);
      chip.setOnClickListener(v -> {
        if (!key.equals(currentPanelKey) && listener != null) {
          saveCurrentScrollPosition();
          listener.onPanelSelected(key);
          updateChipStyles(key);
        }
      });
    }
    updateChipStyles(selectedPanel);

    // Rail marker on the first chip's parent (the chip row) - NOT a standalone dummy view.
    // This satisfies the contract: the marker lives on a real laid-out view.
    View firstChip = root.findViewById(chipIds[0]);
    View rail = firstChip.getParent() instanceof View ? (View) firstChip.getParent() : firstChip;
    rail.setTag("kanta.interlude.panel.rail");

    // Scrollable panel section
    scrollInterludePanel = root.findViewById(R.id.scrollInterludePanel);
    scrollInterludePanel.setTag("kanta.interlude.panel.scroll");
    interludePanelContainer = root.findViewById(R.id.interludePanelContainer);
    panelSectionMedia = root.findViewById(R.id.panelSectionMedia);
    interludePanelDynamic = root.findViewById(R.id.interludePanelDynamic);

    interludePanelDynamic.setPadding(dp(16), dp(4), dp(16), dp(20));

    // Setup media slot wiring
    setupMediaSlotWiring(root);

    // Inset handling for keyboard and bottom nav
    ViewCompat.setOnApplyWindowInsetsListener(this, (v, insets) -> {
      int imeInset = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
      int navInset = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
      int systemInset = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
      int bottomPadding = Math.max(imeInset, Math.max(navInset, systemInset));
      // Add extra for the floating bottom bar (~60dp)
      int floatingBarHeight = dp(72);
      int totalBottomPadding = Math.max(bottomPadding, floatingBarHeight) + dp(12);
      scrollInterludePanel.setPadding(0, 0, 0, totalBottomPadding);
      return insets.consumeSystemWindowInsets();
    });

    // Build initial panel
    currentPanelKey = selectedPanel;
    updatePanelVisibility(selectedPanel);
    if (listener != null) listener.buildPanel(selectedPanel, interludePanelDynamic);
  }

  private void setupMediaSlotWiring(View root) {
    tvMediaImageTitle = root.findViewById(R.id.tvMediaImageTitle);
    tvMediaVideoTitle = root.findViewById(R.id.tvMediaVideoTitle);
    btnActionMediaImage = root.findViewById(R.id.btnActionMediaImage);
    btnActionMediaVideo = root.findViewById(R.id.btnActionMediaVideo);
    btnClearMediaImage = root.findViewById(R.id.btnClearMediaImage);
    btnClearMediaVideo = root.findViewById(R.id.btnClearMediaVideo);

    btnActionMediaImage.setTag("kanta.visuals.interlude.image.add");
    btnClearMediaImage.setTag("kanta.visuals.interlude.image.remove");
    btnActionMediaVideo.setTag("kanta.visuals.interlude.video.add");
    btnClearMediaVideo.setTag("kanta.visuals.interlude.video.remove");

    if (listener != null) {
      btnActionMediaImage.setOnClickListener(v -> listener.onMediaAction(ACTION_ADD_IMAGE));
      btnClearMediaImage.setOnClickListener(v -> listener.onMediaAction(ACTION_REMOVE_IMAGE));
      btnActionMediaVideo.setOnClickListener(v -> listener.onMediaAction(ACTION_ADD_VIDEO));
      btnClearMediaVideo.setOnClickListener(v -> listener.onMediaAction(ACTION_REMOVE_VIDEO));
    }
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

  /** Switch to a new panel, preserving/restoring per-tab scroll position. */
  public void setPanel(String panel, boolean fromListener) {
    String normalized = normalize(panel);
    if (normalized.equals(currentPanelKey)) return;

    // Save outgoing panel's scroll position
    saveCurrentScrollPosition();

    // Swap panel content: clear container before building new panel
    currentPanelKey = normalized;
    updatePanelVisibility(normalized);
    if (interludePanelDynamic != null) interludePanelDynamic.removeAllViews();
    if (listener != null) listener.buildPanel(normalized, interludePanelDynamic);
    updateChipStyles(normalized);

    // Restore incoming panel's scroll position
    restoreScrollPosition();

    // Scroll to top if no saved position (first visit)
    if (!panelScrollY.containsKey(normalized)) {
      scrollInterludePanel.post(() -> scrollInterludePanel.scrollTo(0, 0));
    }
  }

  private void saveCurrentScrollPosition() {
    if (currentPanelKey != null && scrollInterludePanel != null) {
      panelScrollY.put(currentPanelKey, scrollInterludePanel.getScrollY());
    }
  }

  private void restoreScrollPosition() {
    Integer savedY = panelScrollY.get(currentPanelKey);
    if (savedY != null && scrollInterludePanel != null) {
      scrollInterludePanel.post(() -> scrollInterludePanel.scrollTo(0, savedY));
    }
  }

  private void updatePanelVisibility(String panel) {
    // Clear media slot contents when switching away from MEDIA panel
    if (!MEDIA.equals(panel) && panelSectionMedia != null) {
      panelSectionMedia.removeAllViews();
    }
    panelSectionMedia.setVisibility(MEDIA.equals(panel) ? View.VISIBLE : View.GONE);
    interludePanelDynamic.setTag("kanta.interlude.panel.visible." + panel);
  }

  private void updateChipStyles(String selectedKey) {
    for (int i = 0; i < PANELS.length; i++) {
      String key = PANELS[i][0];
      View chip = tabChips[i];
      ImageView icon = tabIcons[i];
      TextView label = tabLabels[i];
      if (chip == null) continue;

      boolean isSelected = key.equals(selectedKey);
      chip.setBackgroundResource(isSelected ? R.drawable.bg_tool_chip_selected : R.drawable.bg_tool_chip_unselected);
      icon.setColorFilter(isSelected ? Color.parseColor("#38BDF8") : Color.parseColor("#94A3B8"));
      label.setTextColor(isSelected ? Color.parseColor("#38BDF8") : Color.parseColor("#CBD5E1"));
      chip.setSelected(isSelected);
    }
  }

  private static String normalize(String panel) {
    if (panel != null) {
      for (String[] item : PANELS) if (item[0].equals(panel)) return panel;
    }
    return MESSAGE;
  }

  private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}