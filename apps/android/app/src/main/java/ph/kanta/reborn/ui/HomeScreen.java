package ph.kanta.reborn.ui;

import ph.kanta.reborn.R;
import ph.kanta.reborn.ui.components.InlineKeyboard;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
public class HomeScreen extends LinearLayout {
  public interface Listener {
    /** Initial stage keypad mode: true = number keypad (the default), false = letter rows. */
    default boolean keypadNumbers() { return true; }
    /** The user toggled the stage keypad mode; persist it. */
    default void onKeyModeChanged(boolean numbers) {}
    /** Editing invalidates a pending submission without navigating away from Home. */
    void onSearchQueryChanged(String query);
    void onSearchSubmitted(String query);
    default void onControls(View anchor) {}
    default void onFullscreen() {}
    default void onPauseResumeSong() {}
    default void onNextSong() {}
    default void onStopSong() {}
    default void onKeyStep(int amount) {}
    default void onTempoStep(int amount) {}
    default void onKeySound(String key) {}
    /** Inline audio panel: a party sound pad fired (slot 0-7). */
    default void onAudioPad(int slot) {}
    default void onAudioMic() {}
    default void onAudioMonitor() {}
    default void onAudioScoring() {}
    default void onAudioMusicVolume(int progress) {}
    default void onAudioMonitorVolume(int progress) {}
    default void onAudioPitchPractice() {}
    default void onAudioVoiceCoach() {}
    default void onAudioPitchSettings() {}
    void onQueue();
  }

  private static final int LANDSCAPE_KEYBOARD_MAX_WIDTH_DP = 500;
  private static final long SONG_LOOKUP_TIMEOUT_MS = 8_000L;

  private final Context context;
  private final float density;
  private final Listener listener;
  private final Handler lookupHandler = new Handler(Looper.getMainLooper());
  private final Runnable expireSongLookup = this::dismissSongLookup;
  private LinearLayout searchRow, queuePanel, reservedSongs;
  private android.widget.ScrollView matchesScroll;
  private Button pauseResume;
  /** Search-row control toggle: opens the inline audio panel. */
  private Button controlsToggle;
  private android.graphics.drawable.Drawable controlsToggleIdleBackground;
  private boolean controlsActive;
  private android.widget.HorizontalScrollView actionScroll;
  private ph.kanta.reborn.ui.components.KantaAudioPanel audioPanel;
  private boolean audioOpen;
  private boolean liveMatchesVisible, lookupDocked, restoringSearchText, fullscreenLandscape;
  private long songLookupDeadline, songLookupGeneration;
  private String previousSearchText = "";
  private InlineKeyboard keyboard;
  // While the Stage Controls / Party Pads tray is open the keypad is redundant
  // (no search is being typed), so the tray takes that space instead.
  private boolean controlsOpen;
  private java.util.function.Consumer<String> keyFeedback = ignored -> {};
  private boolean compact;
  /** Pane viewport height; when set, Home never scrolls (the queue absorbs the slack). */
  private int paneClamp = 0;
  private TextView queueHeading;
  private Button viewQueue;
  private EditText searchInput;
  private TextView clearSearch;
  private TextView keyModeToggle;
  private boolean keyModeNumbers;
  private java.util.List<String> visibleReservations = java.util.Collections.emptyList();
  private int reservationCount = -1;

  public HomeScreen(Context context, Listener listener) {
    super(context);
    this.context = context;
    this.density = context.getResources().getDisplayMetrics().density;
    this.listener = listener;
    setOrientation(VERTICAL);
    setBackgroundColor(KantaTheme.BG_MAIN);
    build();
  }

  private int dp(float value) {
    return (int) (value * density + 0.5f);
  }

  private void build() {
    // The KANTA brand block lives in the app header (MainActivity) so the dashboard
    // does not stack a second logo and tagline above the search bar.

    // One editor and one query owner for touch, hardware keys and the inline keyboard.
    searchRow = new LinearLayout(context);
    searchRow.setTag("kanta.stage.search");
    searchRow.setOrientation(HORIZONTAL);
    searchRow.setGravity(Gravity.CENTER_VERTICAL);
    searchRow.setPaddingRelative(dp(16), dp(4), dp(16), dp(4));
    controlsToggle = addStageRowAction(searchRow, R.string.stage_controls_expand,
        R.drawable.kanta_stage_action_controls, "kanta.stage.controls",
        v -> { if (listener != null) listener.onControls(v); });

    searchInput = new EditText(context);
    searchInput.setTag("kanta.home.search");
    searchInput.setSingleLine(true);
    searchInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    searchInput.setShowSoftInputOnFocus(false);
    searchInput.setFilters(new android.text.InputFilter[] {
        (source, start, end, dest, dstart, dend) -> {
          String next = dest.subSequence(0, dstart).toString() + source.subSequence(start, end)
              + dest.subSequence(dend, dest.length());
          // Reject an overlong numeric replacement; truncating a pasted code could play another song.
          return ph.kanta.reborn.core.SongCodes.isOverlongNumericQuery(next)
              ? dest.subSequence(dstart, dend) : null;
        }
    });
    searchInput.setTextColor(android.graphics.Color.WHITE);
    searchInput.setHintTextColor(0xFF94A3B8);
    searchInput.setHint(R.string.stage_search_hint);
    searchInput.setContentDescription(context.getString(R.string.stage_search_description));
    searchInput.setTextSize(14);
    searchInput.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    searchInput.setPaddingRelative(dp(12), 0, dp(12), 0);
    Drawable searchIcon = context.getDrawable(R.drawable.kanta_stage_search).mutate();
    searchIcon.setBounds(0, 0, dp(18), dp(18));
    searchInput.setCompoundDrawablesRelative(searchIcon, null, null, null);
    searchInput.setCompoundDrawablePadding(dp(8));
    searchInput.setBackground(KantaTheme.backgroundDrawable(
        0x8C0F172A, 22, 0x2EFFFFFF, 1, density));
    searchInput.setMinWidth(0);
    searchInput.setMinimumWidth(0);
    searchInput.setMinHeight(0);
    searchInput.setMinimumHeight(0);
    LayoutParams searchParams = new LayoutParams(0, dp(40), 1f);
    searchParams.setMarginStart(dp(12));
    searchParams.setMarginEnd(dp(12));
    LinearLayout searchPill = new LinearLayout(context);
    searchPill.setGravity(Gravity.CENTER_VERTICAL);
    searchPill.setBackground(searchInput.getBackground());
    searchInput.setBackgroundColor(android.graphics.Color.TRANSPARENT);
    searchPill.addView(searchInput, new LayoutParams(0, -1, 1));
    clearSearch = new TextView(context);
    clearSearch.setText("×");
    clearSearch.setTextSize(22);
    clearSearch.setTextColor(KantaTheme.TEXT_PRIMARY);
    clearSearch.setGravity(Gravity.CENTER);
    clearSearch.setMinWidth(0);
    clearSearch.setMinimumWidth(0);
    clearSearch.setMinHeight(0);
    clearSearch.setMinimumHeight(0);
    clearSearch.setFocusable(true);
    clearSearch.setContentDescription(context.getString(R.string.stage_search_description).replace("Search", "Clear"));
    clearSearch.setTag("kanta.stage.song-action.clear-search");
    clearSearch.setOnClickListener(v -> {
      clearSearchText();
      searchInput.requestFocus();
    });
    clearSearch.setVisibility(searchInput.getText().length() == 0 ? GONE : VISIBLE);
    searchPill.addView(clearSearch, new LayoutParams(dp(40), -1));
    keyModeToggle = new TextView(context);
    keyModeToggle.setText(context.getString(R.string.keyboard_keypad_digits_label));
    keyModeToggle.setTextSize(13);
    keyModeToggle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    keyModeToggle.setTextColor(KantaTheme.TEXT_PRIMARY);
    keyModeToggle.setGravity(Gravity.CENTER);
    keyModeToggle.setMinWidth(0);
    keyModeToggle.setMinimumWidth(0);
    keyModeToggle.setMinHeight(0);
    keyModeToggle.setMinimumHeight(0);
    keyModeToggle.setFocusable(true);
    keyModeToggle.setContentDescription(
        context.getString(R.string.keyboard_keypad_digits_description));
    keyModeToggle.setTag("kanta.home.search.mode");
    keyModeToggle.setOnClickListener(v -> {
      setKeyModeNumbers(!keyModeNumbers);
      if (listener != null) listener.onKeyModeChanged(keyModeNumbers);
    });
    searchPill.addView(keyModeToggle, new LayoutParams(dp(40), -1));
    searchRow.addView(searchPill, searchParams);
    // Reopen expired results on an explicit tap/focus, never by replacing editor text.
    searchInput.setOnClickListener(v -> reopenSearchFromEditor());
    searchInput.setOnFocusChangeListener((v, focused) -> {
      if (focused) reopenSearchFromEditor();
    });
    addStageRowAction(searchRow, R.string.stage_fullscreen,
        R.drawable.kanta_stage_action_fullscreen, "kanta.stage.fullscreen",
        v -> { if (listener != null) listener.onFullscreen(); });

    LinearLayout actions = new LinearLayout(context);
    actions.setTag("kanta.stage.transport");
    pauseResume = addSongAction(actions, R.string.stage_play, R.string.stage_play, "pause-resume",
        R.drawable.kanta_play_color, KantaTheme.PRIMARY_CYAN,
        () -> { if (listener != null) listener.onPauseResumeSong(); });
    pauseResume.setEnabled(false);
    pauseResume.setAlpha(0.45f);
    addSongAction(actions, R.string.stage_next, R.string.stage_next_song, "next",
        R.drawable.kanta_next_color, KantaTheme.PRIMARY_BLUE,
        () -> { if (listener != null) listener.onNextSong(); });
    addSongAction(actions, R.string.stage_reserve, R.string.stage_reserve_match, "submit",
        R.drawable.kanta_transport_reserve, KantaTheme.ACCENT_GOLD, this::submitEntry);
    addSongAction(actions, R.string.stage_stop, R.string.stage_stop_song, "stop",
        R.drawable.kanta_submenu_stop, KantaTheme.DANGER, () -> {
      if (listener != null) listener.onStopSong();
    });
    // Intrinsic widths prevent labels from being squeezed in split-screen or at large font sizes.
    actionScroll = new android.widget.HorizontalScrollView(context);
    actionScroll.setFillViewport(true);
    actionScroll.addView(actions, new android.widget.FrameLayout.LayoutParams(-2, -2));

    // Use spare height for the queue, leaving the keypad at the bottom.
    // queuePanel gets weight 1 to take remaining space; actionScroll and keyboard are fixed at bottom.
    queuePanel = new LinearLayout(context);
    queuePanel.setOrientation(VERTICAL);
    queuePanel.setMinimumHeight(dp(90));
    queuePanel.setPadding(dp(12), dp(4), dp(12), dp(8));
    queuePanel.setTag("kanta.home.reservations");
    queuePanel.setBackground(KantaTheme.backgroundDrawable(
        KantaTheme.SURFACE, 14, KantaTheme.BORDER, 1, density));
    LinearLayout queueHeader = new LinearLayout(context);
    queueHeader.setGravity(Gravity.CENTER_VERTICAL);
    queueHeading = new TextView(context);
    queueHeading.setTextSize(15);
    queueHeading.setTypeface(null, Typeface.BOLD);
    queueHeading.setTextColor(KantaTheme.TEXT_PRIMARY);
    queueHeader.addView(queueHeading, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    viewQueue = new Button(context);
    viewQueue.setText(ph.kanta.reborn.R.string.label_view_all);
    viewQueue.setAllCaps(false);
    viewQueue.setTextSize(12);
    viewQueue.setTextColor(KantaTheme.PRIMARY_CYAN);
    viewQueue.setBackgroundColor(android.graphics.Color.TRANSPARENT);
    viewQueue.setContentDescription("View all reserved songs");
    viewQueue.setTag("kanta.home.queue");
    viewQueue.setOnClickListener(v -> { if (listener != null) listener.onQueue(); });
    queueHeader.addView(viewQueue, new LayoutParams(dp(88), dp(48)));
    queuePanel.addView(queueHeader);
    reservedSongs = new LinearLayout(context);
    reservedSongs.setBackgroundColor(0);
    reservedSongs.setOrientation(VERTICAL);
    matchesScroll = new android.widget.ScrollView(context);
    matchesScroll.setBackgroundColor(0);
    matchesScroll.setVerticalScrollBarEnabled(false);
    matchesScroll.setVerticalScrollBarEnabled(true);
    matchesScroll.addView(reservedSongs, new android.widget.ScrollView.LayoutParams(-1, -2));
    queuePanel.addView(matchesScroll, new LayoutParams(-1, -2));
    LayoutParams queueParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
    queueParams.setMargins(0, dp(8), 0, dp(8));
    addView(queuePanel, queueParams);
    setReservedSongs(java.util.Collections.emptyList(), 0);
    // Landscape already shows the Stage's Up next ticker, so the duplicate queue card is
    // hidden from construction, not only from the first onMeasure onward.
    if (!lookupDocked) {
      boolean landscape = context.getResources().getConfiguration().orientation
          == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
      queuePanel.setVisibility(landscape ? GONE : VISIBLE);
    }

    // Fixed chrome row directly above transport in portrait and the landscape utility pane.
    addView(searchRow, new LayoutParams(-1, dp(48)));
    addView(actionScroll, new LayoutParams(-1, -2));

    // Inline keyboard - FIXED at bottom
    keyboard = new InlineKeyboard(context, new InlineKeyboard.Listener() {
      @Override public void onText(String value) {
        if (listener != null && value.length() == 1 && Character.isDigit(value.charAt(0))) {
          listener.onKeySound(value);
        }
        int start = Math.max(0, searchInput.getSelectionStart());
        int end = Math.max(start, searchInput.getSelectionEnd());
        int retainedLength = searchInput.length() - (end - start);
        searchInput.getText().replace(start, end, value);
        searchInput.setSelection(start + searchInput.length() - retainedLength);
        searchInput.requestFocus();
      }
      @Override public void onBackspace() {
        if (listener != null) listener.onKeySound("delete");
        int start = Math.max(0, searchInput.getSelectionStart());
        int end = Math.max(start, searchInput.getSelectionEnd());
        if (start != end) searchInput.getText().delete(start, end);
        else if (start > 0) searchInput.getText().delete(start - 1, start);
        searchInput.requestFocus();
      }
      @Override public void onSubmit() {
        submitEntry();
      }
      @Override public void onKeyStep(int amount) {
        if (listener != null) listener.onKeyStep(amount);
      }
      @Override public void onTempoStep(int amount) {
        if (listener != null) listener.onTempoStep(amount);
      }
    });
    keyboard.setTag("kanta.home.keyboard");
    addView(keyboard, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    // Inline audio panel: same slot as the keypad, never a dialog or sheet.
    audioPanel = new ph.kanta.reborn.ui.components.KantaAudioPanel(context,
        new ph.kanta.reborn.ui.components.KantaAudioPanel.Listener() {
          @Override public void onPad(int slot) { if (listener != null) listener.onAudioPad(slot); }
          @Override public void onMic() { if (listener != null) listener.onAudioMic(); }
          @Override public void onMonitor() { if (listener != null) listener.onAudioMonitor(); }
          @Override public void onScoring() { if (listener != null) listener.onAudioScoring(); }
          @Override public void onMusicVolume(int progress) {
            if (listener != null) listener.onAudioMusicVolume(progress);
          }
          @Override public void onMonitorVolume(int progress) {
            if (listener != null) listener.onAudioMonitorVolume(progress);
          }
          @Override public void onPitchPractice() { if (listener != null) listener.onAudioPitchPractice(); }
          @Override public void onVoiceCoach() { if (listener != null) listener.onAudioVoiceCoach(); }
          @Override public void onPitchSettings() { if (listener != null) listener.onAudioPitchSettings(); }
        });
    audioPanel.setVisibility(GONE);
    addView(audioPanel, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    setKeyModeNumbers(listener != null ? listener.keypadNumbers() : true);

    searchInput.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {}
      public void afterTextChanged(android.text.Editable e) {
        String typed = e.toString();
        boolean changed = !typed.equals(previousSearchText);
        previousSearchText = typed;
        clearSearch.setVisibility(typed.isEmpty() ? GONE : VISIBLE);
        if (changed && !restoringSearchText) {
          beginSongLookup();
          if (listener != null) listener.onSearchQueryChanged(typed);
        }
      }
    });
    searchInput.setOnEditorActionListener((v, actionId, event) -> {
      submitEntry();
      return true;
    });
    searchInput.requestFocus();
  }

  /** Switches the keypad between the number pad and the letter rows. */
  public void setKeyModeNumbers(boolean numbers) {
    if (keyboard == null) return;
    keyModeNumbers = numbers;
    keyboard.setKeyMode(numbers);
    keyModeToggle.setText(context.getString(numbers
        ? R.string.keyboard_keypad_letters_label : R.string.keyboard_keypad_digits_label));
    keyModeToggle.setContentDescription(context.getString(numbers
        ? R.string.keyboard_keypad_letters_description
        : R.string.keyboard_keypad_digits_description));
  }

  /** Pin the search, transport and keypad in the pane so the keypad never scrolls off. */
  public void setPaneClamp(int heightPx) {
    if (heightPx != paneClamp) { paneClamp = Math.max(0, heightPx); requestLayout(); }
  }

  /**
   * Hides the keypad while the Stage Controls / Party Pads tray is open so the
   * tray and its contents own the pane; the search and transport rows stay.
   */
  public void setControlsOpen(boolean open) {
    if (controlsOpen == open) return;
    controlsOpen = open;
    applyKeyboardVisibility();
  }

  private void applyKeyboardVisibility() {
    boolean landscape = getResources().getConfiguration().orientation
        == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    keyboard.setVisibility(controlsOpen || audioOpen || (fullscreenLandscape && landscape)
        ? GONE : VISIBLE);
  }

  /**
   * Toggles the inline audio control panel into the Stage's bottom slot, in place of
   * the keypad and transport buttons. No dialog, sheet or separate window is involved.
   */
  public void setAudioControlsOpen(boolean open) {
    if (audioOpen == open) return;
    audioOpen = open;
    actionScroll.setVisibility(open ? GONE : VISIBLE);
    audioPanel.setVisibility(open ? VISIBLE : GONE);
    applyKeyboardVisibility();
    requestLayout();
  }

  public boolean isAudioControlsOpen() {
    return audioOpen;
  }

  public ph.kanta.reborn.ui.components.KantaAudioPanel audioPanel() {
    return audioPanel;
  }

  /**
   * Active state for the search-row control toggle: filled Stage-blue with a soft
   * glow and a white glyph; neutral (transparent ripple, cyan glyph) otherwise.
   */
  public void setControlsToggleActive(boolean active) {
    if (controlsToggle == null || controlsActive == active) return;
    controlsActive = active;
    android.graphics.drawable.Drawable icon = controlsToggle.getCompoundDrawablesRelative()[0];
    if (active) {
      if (controlsToggleIdleBackground == null) {
        android.graphics.drawable.Drawable idle = controlsToggle.getBackground();
        if (idle != null && idle.getConstantState() != null) {
          controlsToggleIdleBackground = idle.getConstantState().newDrawable().mutate();
        }
      }
      // The repo's gradient helper (same as the transport buttons) so the active
      // state reads as the Stage's filled blue with the spec's #1A9CFF anchor.
      android.graphics.drawable.GradientDrawable fill = ph.kanta.reborn.ui.KantaTheme
          .gradientDrawable(0xFF3EC1FF, 0xFF1A9CFF, 12, density);
      fill.setStroke(1, 0x80A8E1FF);
      controlsToggle.setBackground(fill);
      // Subtle glow: honored on API 28+; a no-op before, the stroke carries the look.
      controlsToggle.setShadowLayer(dp(9f), 0, dp(2f), 0x801A9CFF);
      icon.setTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE));
      controlsToggle.setContentDescription(
          context.getString(R.string.stage_controls_collapse));
    } else {
      if (controlsToggleIdleBackground != null) {
        controlsToggle.setBackground(controlsToggleIdleBackground);
      }
      controlsToggle.setShadowLayer(0, 0, 0, 0);
      icon.setTintList(null);
      controlsToggle.setContentDescription(
          context.getString(R.string.stage_controls_expand));
    }
  }

  @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    if (paneClamp > 0) heightMeasureSpec = MeasureSpec.makeMeasureSpec(paneClamp, MeasureSpec.AT_MOST);
    boolean landscape = getResources().getConfiguration().orientation
        == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    // Landscape already presents the Stage's Up next ticker; omit the duplicate queue card.
    // The open audio panel owns the pane too, so the queue yields as well.
    if (!lookupDocked) queuePanel.setVisibility(audioOpen || landscape ? GONE : VISIBLE);
    // keyboard is now FIXED at bottom (weight 0), queuePanel has weight 1
    LayoutParams keyboardParams = (LayoutParams) keyboard.getLayoutParams();
    keyboardParams.weight = 0;
    keyboardParams.gravity = Gravity.CENTER_HORIZONTAL;
    int paneWidth = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
    int widthCap = dp(LANDSCAPE_KEYBOARD_MAX_WIDTH_DP);
    keyboardParams.width = landscape && paneWidth > widthCap ? widthCap : LayoutParams.MATCH_PARENT;
    applyKeyboardVisibility();
    // queuePanel already has weight 1 in layout params

    boolean shortLandscape = CompactLandscape.applies(this, heightMeasureSpec);
    boolean changed = shortLandscape != compact;
    if (changed) {
      compact = shortLandscape;
      keyboard.setCompact(compact);
      queuePanel.setMinimumHeight(lookupDocked ? 0 : compact ? 0 : dp(90));
      if (!lookupDocked) queuePanel.setPadding(dp(12), dp(compact ? 2 : 4), dp(12), dp(compact ? 3 : 8));
      LayoutParams queueParams = (LayoutParams) queuePanel.getLayoutParams();
      queueParams.setMargins(0, dp(compact ? 3 : 8), 0, dp(compact ? 3 : 8));
      // Keep the editor and keyboard instances (and their focus/selection) during resize.
      arrangeMatchPanel();
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
  }

  private Button stageAction(int label, int description, String tag, boolean fieldAction, Runnable action) {
    Button button = new Button(context);
    button.setText(label);
    button.setTextSize(14);
    button.setAllCaps(false);
    button.setTextColor(fieldAction ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_PRIMARY);
    button.setPaddingRelative(dp(8), 0, dp(8), 0);
    button.setMinWidth(dp(48));
    button.setMinimumWidth(dp(48));
    button.setMinHeight(dp(48));
    button.setFocusable(true);
    button.setContentDescription(context.getString(description));
    button.setTag("kanta.stage.song-action." + tag);
    button.setBackground(fieldAction ? new android.graphics.drawable.ColorDrawable(0)
        : KantaLiquidGlass.slimControlPill(density));
    button.setOnClickListener(v -> { if (v.isEnabled()) action.run(); });
    return button;
  }

  private Button addStageRowAction(LinearLayout row, int description, int icon, String tag,
      View.OnClickListener action) {
    Button button = new Button(context);
    boolean controls = "kanta.stage.controls".equals(tag);
    // Icon-only: the word cost width the search pill needs for the mode toggle.
    button.setText("");
    button.setAllCaps(false);
    button.setTextSize(14);
    button.setTextColor(KantaTheme.TEXT_PRIMARY);
    android.util.TypedValue ripple = new android.util.TypedValue();
    context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,
        ripple, true);
    button.setBackgroundResource(ripple.resourceId != 0 ? ripple.resourceId
        : android.graphics.Color.TRANSPARENT);
    button.setPadding(0, 0, 0, 0);
    button.setMinWidth(dp(40));
    button.setMinimumWidth(dp(40));
    button.setMinHeight(0);
    button.setMinimumHeight(0);
    Drawable iconDrawable = context.getDrawable(icon).mutate();
    int size = dp(22);
    iconDrawable.setBounds(0, 0, size, size);
    button.setCompoundDrawablesRelative(iconDrawable, null, null, null);
    button.setCompoundDrawablePadding(0);
    if (!controls) button.setPaddingRelative(dp(9), 0, dp(9), 0);
    button.setContentDescription(context.getString(description));
    button.setTag(tag);
    button.setOnClickListener(v -> { if (v.isEnabled()) action.onClick(v); });
    row.addView(button, new LayoutParams(-2, dp(40)));
    return button;
  }

  private Button addSongAction(LinearLayout row, int label, int description, String tag,
      int icon, int accent, Runnable action) {
    Button button = stageAction(label, description, tag, false, action);
    setTransportIcon(button, icon, accent);
    // Keep readable labels; color supplements the distinct symbols, never replaces them.
    button.setCompoundDrawablePadding(dp(6));
    button.setMinimumHeight(dp(48));
    button.setBackgroundTintList(null);
    button.setBackground(KantaLiquidGlass.transportCapsule(accent, density));
    LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 1);
    params.setMargins(dp(1), 0, dp(1), 0);
    row.addView(button, params);
    return button;
  }

  private void setTransportIcon(Button button, int resource, int accent) {
    // These transport assets are monochrome; mutate so other uses retain their colors.
    Drawable icon = context.getDrawable(resource).mutate();
    icon.setTint(accent);
    icon.setBounds(0, 0, dp(20), dp(20));
    button.setCompoundDrawablesRelative(icon, null, null, null);
  }

  /** The transport controls current playback or the queue; typed search is separate. */
  public void setPauseResumeState(boolean available, boolean playing, boolean prepared) {
    int label = playing ? R.string.stage_pause : R.string.stage_play;
    int description = playing ? R.string.stage_pause_playback
        : prepared ? R.string.stage_resume_playback : R.string.stage_play;
    String spoken = context.getString(description);
    if (!spoken.contentEquals(pauseResume.getContentDescription())) {
      pauseResume.setText(label);
      pauseResume.setContentDescription(spoken);
      setTransportIcon(pauseResume, playing ? R.drawable.kanta_pause_color : R.drawable.kanta_play_color,
          KantaTheme.PRIMARY_CYAN);
    }
    pauseResume.setEnabled(available);
    pauseResume.setAlpha(available ? 1f : 0.45f);
  }

  private void submitEntry() {
    searchInput.requestFocus();
    if (listener != null) listener.onSearchSubmitted(getSearchText());
  }

  public String getSearchText() { return searchInput.getText().toString(); }
  public void setSearchText(String value) { searchInput.setText(value); }
  public void clearSearchText() { searchInput.setText(""); }

  /** Restoring an editor after a rebuild is not a new search. */
  public void restoreSearchText(String value) {
    dismissSongLookup();
    restoringSearchText = true;
    try {
      setSearchText(value);
    } finally {
      restoringSearchText = false;
    }
  }

  private void beginSongLookup() {
    dismissSongLookup();
    if (!lookupDocked || getSearchText().trim().isEmpty()) return;
    songLookupDeadline = SystemClock.uptimeMillis() + SONG_LOOKUP_TIMEOUT_MS;
    lookupHandler.postAtTime(expireSongLookup, songLookupDeadline);
    showMatchStatus(R.string.stage_search_preview_loading);
    setLiveMatchesVisible(true);
  }

  /** A zero generation means publications and outstanding worker results must stay hidden. */
  public long activeSongLookupGeneration() {
    if (songLookupDeadline != 0 && SystemClock.uptimeMillis() >= songLookupDeadline) {
      dismissSongLookup();
    }
    return songLookupDeadline == 0 ? 0 : songLookupGeneration;
  }

  public void dismissSongLookup() {
    lookupHandler.removeCallbacks(expireSongLookup);
    songLookupDeadline = 0;
    songLookupGeneration++;
    setLiveMatchesVisible(false);
    if (lookupDocked) reservedSongs.removeAllViews();
  }

  private void setLiveMatchesVisible(boolean visible) {
    if (liveMatchesVisible == visible) return;
    liveMatchesVisible = visible;
    if (lookupDocked) queuePanel.setVisibility(visible ? VISIBLE : GONE);
    arrangeMatchPanel();
    if (visible) searchInput.post(() -> {
      if (activeSongLookupGeneration() != 0) searchInput.requestRectangleOnScreen(
          new android.graphics.Rect(0, 0, searchInput.getWidth(), searchInput.getHeight()), true);
    });
  }

  private void arrangeMatchPanel() {
    if (!lookupDocked) bringChildToFront(compact && !liveMatchesVisible ? queuePanel : keyboard);
    // Docked on Stage: two compact result cards above the Key/Tempo strip.
    matchesScroll.getLayoutParams().height = lookupDocked ? dp(118)
        : liveMatchesVisible ? dp(compact ? 68 : 120) : LayoutParams.WRAP_CONTENT;
    matchesScroll.requestLayout();
  }

  public void setFullscreenLandscape(boolean enabled) {
    fullscreenLandscape = enabled;
    requestLayout();
  }

  public void focusSongSearch() {
    searchInput.requestFocus();
  }

  /** Explicit Stage Search can open retained text again; ordinary refreshes cannot. */
  public void reopenSongLookup() {
    if (activeSongLookupGeneration() == 0) beginSongLookup();
  }

  public void reopenSearchFromEditor() {
    if (activeSongLookupGeneration() != 0) return;
    reopenSongLookup();
    if (activeSongLookupGeneration() != 0 && listener != null) {
      listener.onSearchQueryChanged(getSearchText());
    }
  }

  @Override protected void onDetachedFromWindow() {
    dismissSongLookup();
    super.onDetachedFromWindow();
  }

  public void detachSearchDock() {
    dismissSongLookup();
    if (lookupDocked && queuePanel.getParent() instanceof LinearLayout) {
      ((LinearLayout) queuePanel.getParent()).removeView(queuePanel);
    }
  }

  public void revealSongMatches() {
    if (lookupDocked) return;
    queuePanel.post(() -> queuePanel.requestRectangleOnScreen(
        new android.graphics.Rect(0, 0, queuePanel.getWidth(), queueHeading.getHeight()), false));
  }

  public void showMatchStatus(int message) {
    if (activeSongLookupGeneration() == 0) return;
    reservedSongs.removeAllViews();
    reservedSongs.addView(reservationText(context.getString(message)));
  }

  public void showSongLookup(LinearLayout stagePane) {
    lookupDocked = true;
    removeView(queuePanel);
    queuePanel.setTag("kanta.stage.search-dock");
    queuePanel.setMinimumHeight(0);
    queuePanel.setVisibility(GONE);
    ((View) queueHeading.getParent()).setVisibility(GONE);
    queuePanel.setBackground(null);
    queuePanel.setPadding(dp(8), 0, dp(8), 0);
    stagePane.addView(queuePanel, 0, new LayoutParams(-1, -2));
    arrangeMatchPanel();
    reservedSongs.setTag("kanta.stage.search-results");
    queueHeading.setText(R.string.stage_search_preview_title);
    viewQueue.setVisibility(GONE);
    reservedSongs.removeAllViews();
  }

  public void showMatches(long generation, java.util.List<ph.kanta.reborn.core.Song> songs,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> reserve,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> play,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> addToPlaylist) {
    if (generation == 0 || generation != activeSongLookupGeneration()) return;
    int previousScrollY = matchesScroll.getScrollY();
    reservedSongs.removeAllViews();
    if (songs.isEmpty()) {
      reservedSongs.addView(reservationText(context.getString(R.string.stage_search_preview_empty)));
      return;
    }
    for (ph.kanta.reborn.core.Song song : songs) {
      reservedSongs.addView(stageMatchCard(song, generation, reserve, play, addToPlaylist));
    }
    matchesScroll.post(() -> matchesScroll.scrollTo(0, previousScrollY));
  }

  /** Compact karaoke card: code badge, title, artist + format pills, instant actions. */
  private LinearLayout stageMatchCard(ph.kanta.reborn.core.Song song, long generation,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> reserve,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> play,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> addToPlaylist) {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(HORIZONTAL);
    card.setGravity(Gravity.CENTER_VERTICAL);
    card.setPadding(dp(8), 0, dp(8), 0);
    card.setBackground(KantaTheme.backgroundDrawable(0xFF101B33, 10, 0xFF1E293B, 1, density));
    card.setTag("kanta.stage.match.card");
    LayoutParams cardParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(52));
    cardParams.setMargins(0, dp(3), 0, dp(3));
    card.setLayoutParams(cardParams);

    TextView code = new TextView(context);
    code.setText(song.code.isEmpty() ? "· · ·" : song.code);
    code.setTextSize(11);
    code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    code.setTextColor(0xFF38BDF8);
    code.setGravity(Gravity.CENTER);
    code.setMinWidth(dp(56));
    code.setMinimumWidth(dp(56));
    code.setBackgroundResource(R.drawable.bg_song_code_badge);
    card.addView(code, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)));

    LinearLayout info = new LinearLayout(context);
    info.setOrientation(VERTICAL);
    LinearLayout titleRow = new LinearLayout(context);
    titleRow.setOrientation(HORIZONTAL);
    titleRow.setGravity(Gravity.CENTER_VERTICAL);
    ImageView mic = new ImageView(context);
    mic.setImageResource(R.drawable.ic_mic_badge);
    mic.setContentDescription("");
    titleRow.addView(mic, new LayoutParams(dp(12), dp(12)));
    TextView title = new TextView(context);
    title.setText(song.title.toUpperCase(java.util.Locale.ROOT));
    title.setTextSize(12.5f);
    title.setTypeface(null, Typeface.BOLD);
    title.setTextColor(KantaTheme.TEXT_PRIMARY);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    titleRow.addView(title, new LayoutParams(0, -2, 1));
    info.addView(titleRow, new LayoutParams(-1, -2));
    LinearLayout subRow = new LinearLayout(context);
    subRow.setOrientation(HORIZONTAL);
    subRow.setGravity(Gravity.CENTER_VERTICAL);
    if (!song.artist.isEmpty()) {
      TextView artist = new TextView(context);
      artist.setText(song.artist);
      artist.setTextSize(10.5f);
      artist.setTextColor(KantaTheme.TEXT_SECONDARY);
      artist.setSingleLine(true);
      artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
      artist.setMaxWidth(dp(105));
      subRow.addView(artist, new LayoutParams(-2, -2));
    }
    addMatchPill(subRow, ph.kanta.reborn.ui.KantaQueueScreen.formatPill(song), dp(5));
    String genre = ph.kanta.reborn.ui.KantaQueueScreen.genrePill(song);
    if (genre != null) addMatchPill(subRow, genre, dp(4));
    LinearLayout.LayoutParams subParams = new LayoutParams(-2, -2);
    subParams.setMargins(0, dp(2), 0, 0);
    info.addView(subRow, subParams);
    card.addView(info, new LayoutParams(0, -2, 1f));

    addMatchAction(card,
        context.getString(R.string.stage_reserve_result, song.title, song.code),
        "reserve", true, () -> { if (generation == activeSongLookupGeneration()) reserve.accept(song); });
    addMatchAction(card,
        context.getString(R.string.stage_play_result, song.title, song.code),
        "play", false, () -> { if (generation == activeSongLookupGeneration()) play.accept(song); });
    if (addToPlaylist != null) {
      addMatchAction(card,
          context.getString(R.string.playlist_add_result, song.title, song.code),
          "playlist", false,
          () -> { if (generation == activeSongLookupGeneration()) addToPlaylist.accept(song); });
    }
    return card;
  }

  private void addMatchPill(LinearLayout row, String label, int leftMargin) {
    TextView pill = new TextView(context);
    pill.setText(label);
    pill.setTextSize(8.5f);
    pill.setTypeface(null, Typeface.BOLD);
    pill.setTextColor(0xFFCBD5E1);
    pill.setGravity(Gravity.CENTER);
    pill.setPadding(dp(5), dp(1), dp(5), dp(1));
    pill.setBackgroundResource(R.drawable.bg_tag_pill);
    LinearLayout.LayoutParams params = new LayoutParams(-2, -2);
    params.setMargins(leftMargin, 0, 0, 0);
    row.addView(pill, params);
  }

  public void showMatches(long generation, java.util.List<ph.kanta.reborn.core.Song> songs,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> reserve,
      java.util.function.Consumer<ph.kanta.reborn.core.Song> play) {
    showMatches(generation, songs, reserve, play, null);
  }

  /**
   * Icon-only row action (reserve / play / playlist). The icon is the whole
   * affordance - no text label, which used to wrap and mangle at 40dp width -
   * and CENTER_INSIDE keeps every glyph centered in the same pill geometry, so
   * the three buttons stay aligned regardless of action.
   */
  private void addMatchAction(LinearLayout row, String description, String action,
      boolean bright, Runnable click) {
    int iconRes;
    if ("reserve".equals(action)) {
      iconRes = R.drawable.kanta_transport_reserve;
    } else if ("play".equals(action)) {
      iconRes = R.drawable.kanta_play_color;
    } else if ("playlist".equals(action)) {
      iconRes = R.drawable.ic_bookmark_playlist;
    } else {
      return;
    }
    ImageView button = new ImageView(context);
    button.setImageResource(iconRes);
    button.setColorFilter(bright ? 0xFF041024 : 0xFF38BDF8);
    button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    button.setPadding(dp(8), dp(8), dp(8), dp(8));
    button.setContentDescription(description);
    button.setTag("kanta.stage.match." + action);
    if (bright) {
      button.setBackground(KantaTheme.backgroundDrawable(0xFF67E8F9, 14, 0, 0, density));
    } else {
      button.setBackgroundResource(R.drawable.bg_stage_secondary_pill);
    }
    button.setOnClickListener(v -> { if (v.isEnabled()) click.run(); });
    LayoutParams params = new LayoutParams(dp(40), dp(36));
    params.setMarginStart(dp(4));
    row.addView(button, params);
  }

  /** Read-only, bounded projection; reservation identities and ordering remain controller-owned. */
  public void setReservedSongs(java.util.List<String> songs, int total) {
    if (reservationCount == total && visibleReservations.equals(songs)) return;
    visibleReservations = new java.util.ArrayList<>(songs);
    reservationCount = total;
    queueHeading.setText(queueHeading.getContext().getString(ph.kanta.reborn.R.string.reserved_song_count, total));
    reservedSongs.removeAllViews();
    if (songs.isEmpty()) {
      TextView empty = reservationText("No songs reserved yet. Find a song to add it here.");
      empty.setTag("kanta.home.queue.empty");
      reservedSongs.addView(empty);
    } else {
      for (int i = 0; i < Math.min(3, songs.size()); i++) {
        TextView row = reservationText((i + 1) + ". " + songs.get(i));
        row.setSingleLine(true);
        row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        reservedSongs.addView(row);
      }
    }
  }

  private TextView reservationText(String value) {
    TextView row = new TextView(context);
    row.setText(value);
    row.setTextSize(15);
    row.setTextColor(KantaTheme.TEXT_SECONDARY);
    row.setPadding(0, dp(3), 0, dp(3));
    return row;
  }
}
