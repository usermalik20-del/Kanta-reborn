package ph.kanta.reborn.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.ToIntFunction;

import ph.kanta.reborn.R;
import ph.kanta.reborn.ui.KantaLiquidGlass;
import ph.kanta.reborn.core.ReservationQueue;
import ph.kanta.reborn.core.Song;

// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
// Unified Up Next split screen: top search pane (capsule + category chips + result
// cards) over the reserved queue pane with the #01 NEXT UP spotlight and drag reorder.
@android.annotation.SuppressLint("ViewConstructor")
public class KantaQueueScreen extends LinearLayout {
  public interface Listener {
    void onClear();
    void onRemove(int position);
    void onItemClicked(int position);
    void onReserve(Song song);
    /** Committed row order after a drag; the controller re-applies it to the queue. */
    void onReordered(List<UUID> order);
    /** Immediate on every keystroke/chip change so a publish rebuild restores the entry. */
    default void onSearchEdited(String query, String filter) {}
    /** Debounced (200 ms) search + active chip filter. */
    void onQueryChanged(String query, String filter);
  }

  private static final long SEARCH_DEBOUNCE_MS = 200L;
  private static final long RESERVE_FEEDBACK_MS = 800L;
  private static final long DRAG_PICKUP_MS = 350L;
  // Midnight-navy queue tokens (res/values/colors_kanta_queue.xml); kept as ints so the
  // programmatic build matches the KantaTheme pattern instead of resolving per view.
  private static final int BG_RESERVED_PANE = 0xFF080F20;
  private static final int BG_DIVIDER_BAR = 0xFF0A1226;
  private static final int SURFACE_CARD = 0xFF101B33;
  private static final int STROKE_SUBTLE = 0xFF1E293B;
  private static final int STROKE_SEARCH = 0xFF253659;
  private static final int ACCENT_CYAN = 0xFF38BDF8;
  private static final int ACCENT_CYAN_BRIGHT = 0xFF67E8F9;
  private static final int CHIP_FILL = 0xFF0E172A;
  private static final int CHIP_FILL_ACTIVE = 0xFF16325C;
  private static final int TEXT_SECONDARY = 0xFF94A3B8;
  private static final int TEXT_MUTED = 0xFF64748B;
  private static final int TEXT_CHIP = 0xFFCBD5E1;
  private static final int RESERVE_TEXT = 0xFF041024;
  private static final int ADDED_GREEN = 0xFF22C55E;

  private final Context context;
  private final float density;
  private final Listener listener;
  private final ToIntFunction<Song> artworkFor;
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final List<String> filterIds = new ArrayList<>();

  private EditText searchInput;
  private TextView clearSearch;
  private final List<Button> chips = new ArrayList<>();
  private LinearLayout chipRow;
  private LinearLayout resultCards;
  private TextView reservedHeader;
  private TextView queueSummary;
  private LinearLayout nextUpRows;
  private LinearLayout queueRows;
  private String activeFilter = "all";
  private String lastEmitted = null;
  private Runnable pendingSearch;
  private Runnable pendingDrag;
  private boolean dragArmed;

  public KantaQueueScreen(Context context, Listener listener, ToIntFunction<Song> artworkFor) {
    super(context);
    this.context = context;
    this.density = context.getResources().getDisplayMetrics().density;
    this.listener = listener;
    this.artworkFor = artworkFor;
    setOrientation(VERTICAL);
    setBackgroundColor(KantaTheme.BG_MAIN);
    build();
  }

  private int dp(float value) {
    return (int) (value * density + 0.5f);
  }

  private void build() {
    // Top pane: search capsule, category chips and the live result cards (~54%).
    LinearLayout topPane = new LinearLayout(context);
    topPane.setOrientation(VERTICAL);
    topPane.setPadding(dp(16), dp(10), dp(16), dp(6));

    LinearLayout capsule = new LinearLayout(context);
    capsule.setOrientation(HORIZONTAL);
    capsule.setGravity(Gravity.CENTER_VERTICAL);
    capsule.setPadding(dp(14), 0, dp(8), 0);
    capsule.setBackground(KantaLiquidGlass.floatingPill(density));
    capsule.setTag("kanta.queue.search-capsule");
    ImageView searchIcon = new ImageView(context);
    searchIcon.setImageResource(R.drawable.kanta_stage_search);
    searchIcon.setContentDescription("");
    searchIcon.setColorFilter(ACCENT_CYAN);
    capsule.addView(searchIcon, new LayoutParams(dp(20), dp(20)));
    searchInput = new EditText(context);
    searchInput.setTag("kanta.queue.search");
    searchInput.setSingleLine(true);
    searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    searchInput.setHint(R.string.queue_search_hint);
    searchInput.setTextColor(KantaTheme.TEXT_PRIMARY);
    searchInput.setHintTextColor(TEXT_MUTED);
    searchInput.setTextSize(13.5f);
    searchInput.setGravity(Gravity.CENTER_VERTICAL);
    searchInput.setPadding(dp(10), 0, dp(4), 0);
    searchInput.setBackground(null);
    searchInput.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {}
      public void afterTextChanged(android.text.Editable e) {
        clearSearch.setVisibility(e.length() == 0 ? GONE : VISIBLE);
        if (listener != null) listener.onSearchEdited(e.toString(), activeFilter);
        emitSearchSoon();
      }
    });
    capsule.addView(searchInput, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
    clearSearch = new TextView(context);
    clearSearch.setText("×");
    clearSearch.setTextSize(20);
    clearSearch.setTextColor(TEXT_SECONDARY);
    clearSearch.setGravity(Gravity.CENTER);
    clearSearch.setTag("kanta.queue.clear-search");
    clearSearch.setContentDescription(context.getString(R.string.queue_clear_search));
    clearSearch.setOnClickListener(v -> {
      searchInput.setText("");
      searchInput.requestFocus();
    });
    clearSearch.setVisibility(GONE);
    capsule.addView(clearSearch, new LayoutParams(dp(32), LayoutParams.MATCH_PARENT));
    topPane.addView(capsule, new LayoutParams(LayoutParams.MATCH_PARENT, dp(46)));

    HorizontalScrollView chipScroll = new HorizontalScrollView(context);
    chipScroll.setScrollbarFadingEnabled(false);
    chipScroll.setHorizontalScrollBarEnabled(false);
    chipScroll.setTag("kanta.queue.chips");
    chipRow = new LinearLayout(context);
    chipRow.setOrientation(HORIZONTAL);
    chipScroll.addView(chipRow, new HorizontalScrollView.LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    addChip(R.string.queue_filter_all, "all");
    addChip(R.string.queue_filter_opm, "opm");
    addChip(R.string.queue_filter_pop, "pop");
    addChip(R.string.queue_filter_duets, "duets");
    addChip(R.string.queue_filter_90s, "90s");
    addChip(R.string.queue_filter_rock, "rock");
    addChip(R.string.queue_filter_favorites, "favorites");
    topPane.addView(chipScroll, chipScrollParams());

    ScrollView resultScroll = new ScrollView(context);
    resultScroll.setFillViewport(true);
    resultScroll.setOverScrollMode(OVER_SCROLL_NEVER);
    resultScroll.setVerticalScrollBarEnabled(false);
    resultScroll.setTag("kanta.queue.results");
    resultCards = new LinearLayout(context);
    resultCards.setOrientation(VERTICAL);
    resultCards.setPadding(0, 0, 0, dp(6));
    resultScroll.addView(resultCards, new ScrollView.LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    topPane.addView(resultScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

    LayoutParams topParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.54f);
    topParams.setMargins(0, 0, 0, 0);
    addView(topPane, topParams);

    // Split divider: drag handle pill, live header and Clear All.
    LinearLayout divider = new LinearLayout(context);
    divider.setOrientation(VERTICAL);
    divider.setGravity(Gravity.CENTER_HORIZONTAL);
    divider.setBackgroundColor(BG_DIVIDER_BAR);
    divider.setPadding(dp(16), dp(6), dp(16), dp(6));
    divider.setTag("kanta.queue.divider");
    View handle = new View(context);
    handle.setBackgroundResource(R.drawable.bg_split_handle);
    divider.addView(handle, dividerParams(dp(36), dp(4), 0, dp(6)));
    LinearLayout dividerRow = new LinearLayout(context);
    dividerRow.setOrientation(HORIZONTAL);
    dividerRow.setGravity(Gravity.CENTER_VERTICAL);
    reservedHeader = new TextView(context);
    reservedHeader.setTextSize(13.5f);
    reservedHeader.setTypeface(null, Typeface.BOLD);
    reservedHeader.setTextColor(KantaTheme.TEXT_PRIMARY);
    reservedHeader.setLetterSpacing(0.03f);
    reservedHeader.setTag("kanta.queue.header");
    dividerRow.addView(reservedHeader, new LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    queueSummary = new TextView(context);
    queueSummary.setTextSize(11.5f);
    queueSummary.setTextColor(ACCENT_CYAN);
    queueSummary.setGravity(Gravity.CENTER_VERTICAL);
    queueSummary.setTag("kanta.queue.duration");
    dividerRow.addView(queueSummary, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
    Button clearAll = new Button(context);
    clearAll.setText(R.string.queue_clear_all);
    clearAll.setAllCaps(false);
    clearAll.setTextSize(11.5f);
    clearAll.setTextColor(TEXT_SECONDARY);
    clearAll.setBackground(null);
    clearAll.setPadding(dp(8), 0, dp(8), 0);
    clearAll.setTag("kanta.queue.clear");
    clearAll.setOnClickListener(v -> { if (listener != null) listener.onClear(); });
    dividerRow.addView(clearAll, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)));
    divider.addView(dividerRow, dividerParams(0, 0, 0, 0));
    addView(divider, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    // Bottom pane: the reserved setlist (~46%).
    LinearLayout queuePane = new LinearLayout(context);
    queuePane.setOrientation(VERTICAL);
    queuePane.setBackgroundColor(BG_RESERVED_PANE);
    queuePane.setPadding(dp(16), dp(8), dp(16), 0);
    queuePane.setTag("kanta.queue.list");
    nextUpRows = new LinearLayout(context);
    nextUpRows.setOrientation(VERTICAL);
    nextUpRows.setTag("kanta.queue.next-up");
    queuePane.addView(nextUpRows, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    ScrollView queueScroll = new ScrollView(context);
    queueScroll.setFillViewport(true);
    queueScroll.setOverScrollMode(OVER_SCROLL_NEVER);
    queueScroll.setVerticalScrollBarEnabled(false);
    queueScroll.setTag("kanta.queue.items.scroll");
    queueRows = new LinearLayout(context);
    queueRows.setOrientation(VERTICAL);
    queueRows.setTag("kanta.queue.items");
    queueScroll.addView(queueRows, new ScrollView.LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    queuePane.addView(queueScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    LayoutParams queueParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.46f);
    addView(queuePane, queueParams);
    setNestedScrollingEnabled(false);

    showEmptyResults();
  }

  private LayoutParams chipScrollParams() {
    LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    params.setMargins(0, dp(8), 0, dp(6));
    return params;
  }

  private LinearLayout.LayoutParams dividerParams(int width, int height, int left, int top) {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
    params.setMargins(left, top, 0, 0);
    return params;
  }

  private void addChip(int label, String id) {
    Button chip = new Button(context);
    chip.setText(context.getString(label));
    chip.setAllCaps(false);
    chip.setTextSize(11.5f);
    chip.setTypeface(null, Typeface.BOLD);
    chip.setTextColor(TEXT_CHIP);
    chip.setGravity(Gravity.CENTER);
    chip.setPadding(dp(14), 0, dp(14), 0);
    chip.setTag("kanta.queue.chip." + id);
    chip.setOnClickListener(v -> setFilter(id));
    final String chipId = id;
    chips.add(chip);
    filterIds.add(chipId);
    LayoutParams chipParams = new LayoutParams(LayoutParams.WRAP_CONTENT, dp(32));
    chipParams.setMargins(0, 0, dp(6), 0);
    chipRow.addView(chip, chipParams);
  }

  private void setFilter(String id) {
    if (!filterIds.contains(id) || activeFilter.equals(id)) return;
    activeFilter = id;
    restyleChips();
    if (listener != null) listener.onSearchEdited(searchInput.getText().toString(), activeFilter);
    emitSearchSoon();
  }

  private void restyleChips() {
    for (int i = 0; i < chips.size(); i++) {
      boolean active = filterIds.get(i).equals(activeFilter);
      Button chip = chips.get(i);
      chip.setBackground(KantaTheme.backgroundDrawable(
          active ? CHIP_FILL_ACTIVE : CHIP_FILL, 16,
          active ? ACCENT_CYAN : STROKE_SUBTLE, 1, density));
      chip.setTextColor(active ? KantaTheme.TEXT_PRIMARY : TEXT_CHIP);
      chip.setSelected(active);
    }
  }

  public void restoreSearch(String query, String filter) {
    if (filter != null) activeFilter = filterIds.contains(filter) ? filter : "all";
    restyleChips();
    searchInput.setText(query == null ? "" : query);
  }

  private void emitSearchSoon() {
    String key = searchInput.getText().toString() + "|" + activeFilter;
    if (key.equals(lastEmitted)) return;
    if (pendingSearch != null) mainHandler.removeCallbacks(pendingSearch);
    pendingSearch = () -> {
      pendingSearch = null;
      lastEmitted = searchInput.getText().toString() + "|" + activeFilter;
      if (listener != null) listener.onQueryChanged(searchInput.getText().toString(), activeFilter);
    };
    mainHandler.postDelayed(pendingSearch, SEARCH_DEBOUNCE_MS);
  }

  // Result cards ---------------------------------------------------------------

  public void setMatches(List<Song> songs) {
    resultCards.removeAllViews();
    if (songs.isEmpty()) {
      showEmptyResults();
      return;
    }
    for (Song song : songs) resultCards.addView(resultCard(song));
    if (getParent() != null) ((ScrollView) resultCards.getParent()).post(
        () -> ((ScrollView) resultCards.getParent()).scrollTo(0, 0));
  }

  private void showEmptyResults() {
    TextView empty = new TextView(context);
    empty.setText(R.string.stage_search_preview_empty);
    empty.setTextSize(12.5f);
    empty.setTextColor(TEXT_MUTED);
    empty.setGravity(Gravity.CENTER);
    empty.setTag("kanta.queue.results.empty");
    empty.setPadding(0, dp(24), 0, dp(24));
    resultCards.addView(empty);
  }

  private LinearLayout resultCard(Song song) {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(HORIZONTAL);
    card.setGravity(Gravity.CENTER_VERTICAL);
    card.setPadding(dp(10), dp(10), dp(10), dp(10));
    card.setBackground(KantaLiquidGlass.heroCard(density));
    card.setTag("kanta.queue.result");
    LayoutParams cardParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    cardParams.setMargins(0, dp(4), 0, dp(4));
    card.setLayoutParams(cardParams);

    LinearLayout codeColumn = new LinearLayout(context);
    codeColumn.setOrientation(VERTICAL);
    codeColumn.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView code = new TextView(context);
    code.setText(song.code.isEmpty() ? "· · ·" : song.code);
    code.setTextSize(11);
    code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    code.setTextColor(ACCENT_CYAN);
    code.setGravity(Gravity.CENTER);
    code.setBackgroundResource(R.drawable.bg_song_code_badge);
    codeColumn.addView(code, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(22)));
    LinearLayout thumbRow = new LinearLayout(context);
    thumbRow.setOrientation(HORIZONTAL);
    thumbRow.setGravity(Gravity.CENTER);
    ImageView thumb = new ImageView(context);
    int art = artworkFor == null ? 0 : artworkFor.applyAsInt(song);
    if (art != 0) thumb.setImageResource(art);
    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    thumb.setBackgroundResource(R.drawable.bg_tag_pill);
    thumb.setClipToOutline(true);
    thumb.setContentDescription("");
    thumbRow.addView(thumb, new LinearLayout.LayoutParams(dp(24), dp(24)));
    ImageView mic = new ImageView(context);
    mic.setImageResource(R.drawable.ic_mic_badge);
    mic.setContentDescription("");
    LinearLayout.LayoutParams micParams = new LinearLayout.LayoutParams(dp(14), dp(14));
    micParams.setMargins(dp(4), 0, 0, 0);
    thumbRow.addView(mic, micParams);
    LinearLayout.LayoutParams thumbParams = new LinearLayout.LayoutParams(
        LayoutParams.WRAP_CONTENT, dp(26));
    thumbParams.setMargins(0, dp(4), 0, 0);
    codeColumn.addView(thumbRow, thumbParams);
    card.addView(codeColumn, new LayoutParams(dp(56), LayoutParams.WRAP_CONTENT));

    LinearLayout info = new LinearLayout(context);
    info.setOrientation(VERTICAL);
    TextView title = new TextView(context);
    title.setText(song.title);
    title.setTextSize(13.5f);
    title.setTypeface(null, Typeface.BOLD);
    title.setTextColor(KantaTheme.TEXT_PRIMARY);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    info.addView(title);
    TextView artist = new TextView(context);
    artist.setText(song.artist.isEmpty() ? "—" : song.artist);
    artist.setTextSize(11.5f);
    artist.setTextColor(TEXT_SECONDARY);
    artist.setSingleLine(true);
    artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
    info.addView(artist);
    LinearLayout pills = new LinearLayout(context);
    pills.setOrientation(HORIZONTAL);
    pills.setGravity(Gravity.CENTER_VERTICAL);
    addPill(pills, formatPill(song), 0, dp(5));
    String genre = genrePill(song);
    if (genre != null) addPill(pills, genre, dp(5), dp(5));
    LinearLayout.LayoutParams pillParams = new LinearLayout.LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    pillParams.setMargins(0, dp(5), 0, 0);
    info.addView(pills, pillParams);
    card.addView(info, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

    Button reserve = new Button(context);
    reserve.setText(R.string.queue_reserve_button);
    reserve.setAllCaps(false);
    reserve.setTextSize(10.5f);
    reserve.setTypeface(null, Typeface.BOLD);
    reserve.setTextColor(RESERVE_TEXT);
    reserve.setGravity(Gravity.CENTER);
    reserve.setPadding(dp(12), 0, dp(12), 0);
    reserve.setMinWidth(dp(92));
    reserve.setMinimumWidth(dp(92));
    reserve.setBackground(KantaTheme.backgroundDrawable(ACCENT_CYAN_BRIGHT, 17, 0, 0, density));
    reserve.setTag("kanta.queue.reserve");
    reserve.setContentDescription(context.getString(R.string.stage_reserve_result, song.title, song.code));
    reserve.setOnClickListener(v -> reserveFeedback(reserve, song));
    card.addView(reserve, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(34)));
    return card;
  }

  /** Tactile confirmation: the button shows ADDED, then the reservation commits. */
  private void reserveFeedback(Button reserve, Song song) {
    if (!reserve.isEnabled()) return;
    reserve.setEnabled(false);
    reserve.setText(R.string.queue_added);
    reserve.setBackground(KantaTheme.backgroundDrawable(ADDED_GREEN, 17, 0, 0, density));
    mainHandler.postDelayed(() -> {
      if (listener != null) listener.onReserve(song);
    }, RESERVE_FEEDBACK_MS);
  }

  private void addPill(LinearLayout row, String label, int leftMargin, int topMargin) {
    TextView pill = new TextView(context);
    pill.setText(label);
    pill.setTextSize(9.5f);
    pill.setTypeface(null, Typeface.BOLD);
    pill.setTextColor(TEXT_CHIP);
    pill.setGravity(Gravity.CENTER);
    pill.setPadding(dp(6), dp(1), dp(6), dp(1));
    pill.setBackgroundResource(R.drawable.bg_tag_pill);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    params.setMargins(leftMargin, topMargin, 0, 0);
    row.addView(pill, params);
  }

  /** KAR vs MIDI from the media extension — the only format fact the library carries. */
  public static String formatPill(Song song) {
    String name = song.fileName.toLowerCase(Locale.ROOT);
    return name.endsWith(".mid") || name.endsWith(".midi") ? "MIDI" : "KAR";
  }

  /** Best-effort genre from title/artist/file text; null when nothing is detected. */
  public static String genrePill(Song song) {
    String hay = haystack(song);
    if (hay.contains("duet") || hay.contains("duo")) return "DUET";
    if (hay.contains("opm") || hay.contains("filipino")) return "OPM";
    if (hay.contains("pop")) return "POP";
    if (hay.contains("90s") || hay.contains("nineties") || hay.contains("1990")) return "90s";
    if (hay.contains("rock")) return "ROCK";
    return null;
  }

  /** Normalized searchable text for the Up Next chips. */
  public static String haystack(Song song) {
    String title = song.title + " " + song.artist;
    return java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .toLowerCase(Locale.ROOT)
        + " " + song.fileName.toLowerCase(Locale.ROOT);
  }

  // Reserved queue rows ---------------------------------------------------------

  public void setQueue(List<ReservationQueue.Entry> entries) {
    reservedHeader.setText(context.getString(R.string.queue_reserved_header, entries.size()));
    queueSummary.setText(context.getResources().getQuantityString(
        R.plurals.queue_song_count, entries.size(), entries.size()));
    nextUpRows.removeAllViews();
    queueRows.removeAllViews();
    if (entries.isEmpty()) {
      TextView empty = new TextView(context);
      empty.setText(R.string.queue_empty_queue);
      empty.setTextSize(12.5f);
      empty.setTextColor(TEXT_MUTED);
      empty.setGravity(Gravity.CENTER);
      empty.setTag("kanta.queue.items.empty");
      empty.setPadding(0, dp(12), 0, dp(12));
      nextUpRows.addView(empty);
      return;
    }
    nextUpRows.addView(queueRow(entries.get(0), 0));
    for (int i = 1; i < entries.size(); i++) queueRows.addView(queueRow(entries.get(i), i));
  }

  @SuppressLint("ClickableViewAccessibility") // Long-press pickup is a drag, not a click.
  private LinearLayout queueRow(ReservationQueue.Entry entry, int index) {
    boolean nextUp = index == 0;
    LinearLayout row = new LinearLayout(context);
    row.setOrientation(HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(10), dp(10), dp(10), dp(10));
    row.setBackground(KantaLiquidGlass.heroCard(density));
    row.setTag("kanta.queue.item");
    row.setTag(R.id.kanta_queue_entry_id, entry.id);
    row.setClickable(true);
    final int position = index;
    row.setOnClickListener(v -> { if (listener != null) listener.onItemClicked(position); });
    LayoutParams rowParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    rowParams.setMargins(0, dp(4), 0, dp(4));
    row.setLayoutParams(rowParams);

    ImageView drag = new ImageView(context);
    drag.setImageResource(R.drawable.ic_drag_dots);
    drag.setContentDescription(context.getString(R.string.queue_drag_handle));
    drag.setTag("kanta.queue.drag");
    drag.setOnTouchListener((view, event) -> {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          dragArmed = true;
          final View armedRow = row;
          pendingDrag = () -> {
            pendingDrag = null;
            if (dragArmed) startDrag(armedRow);
          };
          mainHandler.postDelayed(pendingDrag, DRAG_PICKUP_MS);
          return false;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          dragArmed = false;
          if (pendingDrag != null) mainHandler.removeCallbacks(pendingDrag);
          return false;
        default:
          return false;
      }
    });
    row.addView(drag, new LayoutParams(dp(20), dp(24)));

    TextView positionBadge = new TextView(context);
    positionBadge.setText(nextUp ? "01 " + context.getString(R.string.queue_next_up)
        : String.format(Locale.ROOT, "%02d", index + 1));
    positionBadge.setTextSize(10.5f);
    positionBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
    positionBadge.setTextColor(ACCENT_CYAN);
    positionBadge.setGravity(Gravity.CENTER);
    positionBadge.setMinWidth(dp(32));
    positionBadge.setMinimumWidth(dp(32));
    positionBadge.setPadding(dp(8), 0, dp(8), 0);
    positionBadge.setBackgroundResource(R.drawable.bg_song_code_badge);
    positionBadge.setTag("kanta.queue.position");
    LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
        LayoutParams.WRAP_CONTENT, dp(24));
    badgeParams.setMargins(dp(6), 0, 0, 0);
    row.addView(positionBadge, badgeParams);

    LinearLayout info = new LinearLayout(context);
    info.setOrientation(VERTICAL);
    TextView title = new TextView(context);
    title.setText(entry.song.title);
    title.setTextSize(13);
    title.setTypeface(null, Typeface.BOLD);
    title.setTextColor(KantaTheme.TEXT_PRIMARY);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    info.addView(title);
    TextView subtitle = new TextView(context);
    String by = entry.singer.isEmpty() ? "Me" : entry.singer;
    subtitle.setText(context.getString(R.string.queue_reserved_subtitle, entry.song.artist, by));
    subtitle.setTextSize(11);
    subtitle.setTextColor(TEXT_SECONDARY);
    subtitle.setSingleLine(true);
    subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
    info.addView(subtitle);
    row.addView(info, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

    if (nextUp) {
      ImageView play = new ImageView(context);
      play.setImageResource(R.drawable.kanta_play_color);
      play.setContentDescription(context.getString(R.string.queue_sing_now));
      play.setTag("kanta.queue.play");
      play.setOnClickListener(v -> { if (listener != null) listener.onItemClicked(0); });
      row.addView(play, new LayoutParams(dp(28), dp(28)));
    }

    ImageView remove = new ImageView(context);
    remove.setImageResource(R.drawable.ic_close_small);
    remove.setColorFilter(TEXT_SECONDARY);
    remove.setContentDescription(context.getString(R.string.queue_remove_song, entry.song.title));
    remove.setTag("kanta.queue.remove");
    remove.setOnClickListener(v -> { if (listener != null) listener.onRemove(position); });
    row.addView(remove, new LayoutParams(dp(28), dp(28)));
    return row;
  }

  // Drag reorder: long-press the 6-dot handle, then drag the row to a new slot. --

  private ArrayList<View> orderedQueueRows() {
    ArrayList<View> ordered = new ArrayList<>();
    for (int i = 0; i < nextUpRows.getChildCount(); i++) ordered.add(nextUpRows.getChildAt(i));
    for (int i = 0; i < queueRows.getChildCount(); i++) ordered.add(queueRows.getChildAt(i));
    return ordered;
  }

  @SuppressLint("ClickableViewAccessibility") // A drop commits order; it must not fire the row click.
  private void startDrag(final View row) {
    dragArmed = false;
    final ViewGroup scroll = (ViewGroup) queueRows.getParent();
    row.setElevation(dp(12));
    row.setAlpha(0.92f);
    row.setOnTouchListener((view, event) -> {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          scroll.requestDisallowInterceptTouchEvent(true);
          return true;
        case MotionEvent.ACTION_MOVE: {
          int target = 0;
          ArrayList<View> orderedRows = orderedQueueRows();
          for (View child : orderedRows) {
            if (child == row) continue;
            int[] childLocation = new int[2];
            child.getLocationOnScreen(childLocation);
            if (event.getRawY() >= childLocation[1] + child.getHeight() / 2f) target++;
          }
          int current = orderedRows.indexOf(row);
          if (target != current) {
            ViewGroup oldParent = (ViewGroup) row.getParent();
            oldParent.removeView(row);
            if (target == 0) nextUpRows.addView(row, 0);
            else queueRows.addView(row, Math.min(target - 1, queueRows.getChildCount()));
          }
          return true;
        }
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL: {
          row.setOnTouchListener(null);
          row.setElevation(0);
          row.setAlpha(1f);
          scroll.requestDisallowInterceptTouchEvent(false);
          ArrayList<UUID> order = new ArrayList<>();
          for (View item : orderedQueueRows()) {
            Object id = item.getTag(R.id.kanta_queue_entry_id);
            if (id instanceof UUID) order.add((UUID) id);
          }
          if (listener != null && order.size() == orderedQueueRows().size())
            listener.onReordered(order);
          return true;
        }
        default:
          return false;
      }
    });
  }

  @Override protected void onDetachedFromWindow() {
    if (pendingSearch != null) mainHandler.removeCallbacks(pendingSearch);
    pendingSearch = null;
    if (pendingDrag != null) mainHandler.removeCallbacks(pendingDrag);
    pendingDrag = null;
    super.onDetachedFromWindow();
  }
}
