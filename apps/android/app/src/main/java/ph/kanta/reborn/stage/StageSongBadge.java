package ph.kanta.reborn.stage;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import ph.kanta.reborn.R;
import ph.kanta.reborn.core.Song;

/** Read-only now-playing title and artist badge shared by embedded and fullscreen stages. */
@android.annotation.SuppressLint("ViewConstructor")
public final class StageSongBadge extends LinearLayout {
  private final TextView title;
  private final TextView artist;
  private final float density;
  private final int baseStart;
  private final int baseBottom;
  private int bottomObstruction;
  private int topObstruction;
  private int horizontalInset;
  private boolean fullscreenTopAnchor;
  private boolean mainStageAnchor;

  public StageSongBadge(Context context) {
    super(context);
    density = context.getResources().getDisplayMetrics().density;
    baseStart = dp(16);
    baseBottom = dp(16);
    setOrientation(HORIZONTAL);
    setGravity(Gravity.CENTER_VERTICAL);
    setPadding(dp(8), dp(4), dp(10), dp(4));
    setBackgroundResource(R.drawable.bg_ios27_liquid_glass_pill);
    setElevation(dp(8));
    setTag("kanta.stage.song-badge");
    setContentDescription(getResources().getString(R.string.stage_badge_description));
    setClickable(false);
    setFocusable(false);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

    FrameLayout micWell = new FrameLayout(context);
    micWell.setBackgroundResource(R.drawable.bg_ios27_mic_well);
    ImageView mic = new ImageView(context);
    mic.setImageResource(R.drawable.ic_stage_mic_glass);
    mic.setContentDescription(null);
    micWell.addView(mic, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
    addView(micWell, new LayoutParams(dp(24), dp(24)));

    LinearLayout labels = new LinearLayout(context);
    labels.setOrientation(VERTICAL);
    LayoutParams labelsParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    labelsParams.setMarginStart(dp(7));
    addView(labels, labelsParams);

    title = new TextView(context);
    title.setTextColor(0xFFFFFFFF);
    title.setTextSize(13);
    title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
    title.setMarqueeRepeatLimit(-1);
    title.setHorizontallyScrolling(true);
    title.setSelected(true);
    title.setMaxWidth(dp(220));
    title.setShadowLayer(dp(2), 0, dp(1), 0x66000000);
    title.setTag("kanta.stage.song-badge.title");
    labels.addView(title, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

    artist = new TextView(context);
    artist.setTextColor(0xB8FFFFFF);
    artist.setTextSize(11);
    artist.setSingleLine(true);
    artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
    artist.setMaxWidth(dp(220));
    artist.setTag("kanta.stage.song-badge.artist");
    labels.addView(artist, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

    ViewCompat.setOnApplyWindowInsetsListener(this, (view, insets) -> {
      androidx.core.graphics.Insets safe = insets.getInsets(
          WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
      android.view.ViewGroup.LayoutParams raw = view.getLayoutParams();
      if (raw instanceof FrameLayout.LayoutParams) {
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) raw;
        int gravity;
        int start;
        if (fullscreenTopAnchor) {
          // Fullscreen: dead-centre below the close/toggle row, both orientations.
          gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
          start = 0;
        } else if (mainStageAnchor) {
          gravity = Gravity.TOP | Gravity.START;
          start = baseStart + safe.left + horizontalInset;
        } else {
          gravity = Gravity.BOTTOM | Gravity.START;
          start = baseStart + safe.left;
        }
        int top = safe.top + topObstruction;
        int bottom = baseBottom + safe.bottom + bottomObstruction;
        int end = fullscreenTopAnchor ? 0 : -1;
        if (params.getMarginStart() != start || params.topMargin != top
            || params.bottomMargin != bottom || params.gravity != gravity
            || (end != -1 && params.getMarginEnd() != end)) {
          params.setMarginStart(start);
          if (end != -1) params.setMarginEnd(end);
          params.topMargin = top;
          params.bottomMargin = bottom;
          params.gravity = gravity;
          view.setLayoutParams(params);
        }
      }
      return insets;
    });
    bind(null);
  }

  public void bind(Song song) {
    String nextTitle = song == null || song.title == null || song.title.trim().isEmpty()
        ? getResources().getString(R.string.stage_badge_ready)
        : song.title.trim();
    String nextArtist = song == null || song.artist == null || song.artist.trim().isEmpty()
        ? getResources().getString(R.string.stage_badge_idle_artist)
        : song.artist.trim();
    if (!nextTitle.contentEquals(title.getText())) title.setText(nextTitle);
    if (!nextArtist.contentEquals(artist.getText())) artist.setText(nextArtist);
    title.setSelected(false);
    title.setSelected(true);
    setVisibility(VISIBLE);
  }

  public void anchorBesideStageLogo(int startInsetPixels) {
    mainStageAnchor = true;
    fullscreenTopAnchor = false;
    horizontalInset = Math.max(0, startInsetPixels);
    topObstruction = dp(10);
    bottomObstruction = 0;
    ViewCompat.requestApplyInsets(this);
  }

  public void anchorBelowFullscreenToggle(int topInsetPixels) {
    fullscreenTopAnchor = true;
    mainStageAnchor = false;
    horizontalInset = 0;
    topObstruction = Math.max(0, topInsetPixels);
    bottomObstruction = 0;
    ViewCompat.requestApplyInsets(this);
  }

  public void anchorDefaultBottomLeft() {
    fullscreenTopAnchor = false;
    mainStageAnchor = false;
    horizontalInset = 0;
    topObstruction = 0;
    ViewCompat.requestApplyInsets(this);
  }

  public void setTopObstruction(int pixels) {
    int next = Math.max(0, pixels);
    if (topObstruction == next) return;
    topObstruction = next;
    ViewCompat.requestApplyInsets(this);
  }

  /** Keeps the larger of the anchor inset and a surface overlay inset. */
  public void noteTopObstruction(int pixels) {
    setTopObstruction(Math.max(topObstruction, Math.max(0, pixels)));
  }

  public void setBottomObstruction(int pixels) {
    int next = Math.max(0, pixels);
    if (bottomObstruction == next) return;
    bottomObstruction = next;
    ViewCompat.requestApplyInsets(this);
  }

  private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
