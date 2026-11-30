package ph.kanta.reborn.stage;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import ph.kanta.reborn.core.Song;
import ph.kanta.reborn.core.ReservationQueue;
import ph.kanta.reborn.core.catalog.SongCatalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Type-ahead search overlay with reserve action.
 *
 * <p>Per the KANTA design system (SearchOverlay behavior is defined by this overlay; the former replica/design/components.md spec was removed as dead design history on 2026-11-30).
 * Bottom sheet on handset, center modal on TV.
 */
public final class SearchOverlay extends FrameLayout {

  private static final int ANIM_DURATION_MS = 250;
  private static final int SHEET_HEIGHT_PERCENT = 70;
  private static final long AUTO_HIDE_MILLIS = 8000L;

  private final Handler autoHideHandler = new Handler(Looper.getMainLooper());
  private final Runnable autoHideRunnable = this::hide;
  private final EditText searchField;
  private final RecyclerView resultsList;
  private final ProgressBar loadingSpinner;
  private final TextView emptyView;
  private final SongAdapter adapter;

  private SongCatalog catalog;
  private ReservationQueue queue;
  private SearchListener listener;
  private boolean isVisible = false;

  public SearchOverlay(Context context) {
    this(context, null);
  }

  public SearchOverlay(Context context, AttributeSet attrs) {
    super(context, attrs);
    setWillNotDraw(false);
    setClipChildren(false);
    setClipToPadding(false);

    float density = context.getResources().getDisplayMetrics().density;

    LinearLayout container = new LinearLayout(context);
    container.setOrientation(LinearLayout.VERTICAL);
    container.setBackgroundResource(ph.kanta.reborn.R.drawable.karaoke_search_field_bg); // reuse as sheet bg
    container.setPadding((int)(20 * density), (int)(20 * density), (int)(20 * density), (int)(20 * density));
    LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    params.gravity = android.view.Gravity.BOTTOM;
    addView(container, params);

    // Search field
    searchField = new EditText(context);
    searchField.setBackgroundResource(ph.kanta.reborn.R.drawable.karaoke_search_field_bg);
    searchField.setTextColor(0xFFFFFFFF);
    searchField.setHintTextColor(0xFF999999);
    searchField.setHint("Search songs...");
    searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    searchField.setSingleLine(true);
    searchField.setOnEditorActionListener((v, actionId, event) -> {
      if (actionId == EditorInfo.IME_ACTION_SEARCH) {
        resetAutoHide();
        performSearch(searchField.getText().toString());
        return true;
      }
      return false;
    });
    searchField.addTextChangedListener(new android.text.TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
        if (s.length() == 0) autoHideHandler.removeCallbacks(autoHideRunnable);
        else resetAutoHide();
        performSearch(s.toString());
      }
      @Override public void afterTextChanged(android.text.Editable s) {}
    });
    LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    fieldParams.bottomMargin = (int)(16 * density);
    container.addView(searchField, fieldParams);

    // Loading spinner
    loadingSpinner = new ProgressBar(context, null, android.R.attr.progressBarStyle);
    loadingSpinner.setIndeterminate(true);
    loadingSpinner.setVisibility(GONE);
    LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    spinnerParams.gravity = android.view.Gravity.CENTER_HORIZONTAL;
    container.addView(loadingSpinner, spinnerParams);

    // Results list
    resultsList = new RecyclerView(context);
    resultsList.setLayoutManager(new LinearLayoutManager(context));
    adapter = new SongAdapter();
    resultsList.setAdapter(adapter);
    LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, 0);
    listParams.weight = 1;
    container.addView(resultsList, listParams);

    // Empty view
    emptyView = new TextView(context);
    emptyView.setText(ph.kanta.reborn.R.string.label_no_songs_found);
    emptyView.setTextColor(0xFF999999);
    emptyView.setGravity(android.view.Gravity.CENTER);
    emptyView.setVisibility(GONE);
    LinearLayout.LayoutParams emptyParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, 0);
    emptyParams.weight = 1;
    container.addView(emptyView, emptyParams);
  }

  /** Sets the song catalog and queue. */
  public void setCatalog(SongCatalog catalog, ReservationQueue queue) {
    this.catalog = catalog;
    this.queue = queue;
  }

  /** Sets the search listener. */
  public void setListener(SearchListener listener) {
    this.listener = listener;
  }

  /** Shows the overlay. */
  public void show() {
    if (isVisible) return;
    isVisible = true;
    setTranslationY(getHeight());
    setVisibility(VISIBLE);
    animate().translationY(0).setDuration(ANIM_DURATION_MS).start();
    searchField.requestFocus();
    showKeyboard();
    resetAutoHide();
  }

  /** Hides the overlay. */
  public void hide() {
    autoHideHandler.removeCallbacks(autoHideRunnable);
    if (!isVisible) return;
    isVisible = false;
    hideKeyboard();
    animate().translationY(getHeight()).setDuration(ANIM_DURATION_MS)
        .withEndAction(() -> setVisibility(GONE))
        .start();
  }

  private void resetAutoHide() {
    autoHideHandler.removeCallbacks(autoHideRunnable);
    if (isVisible) autoHideHandler.postDelayed(autoHideRunnable, AUTO_HIDE_MILLIS);
  }

  private void performSearch(String query) {
    if (catalog == null) return;

    loadingSpinner.setVisibility(VISIBLE);
    resultsList.setVisibility(GONE);
    emptyView.setVisibility(GONE);

    // Debounce: simple post-delayed
    removeCallbacks(searchRunnable);
    searchRunnable = () -> {
      loadingSpinner.setVisibility(GONE);
      List<Song> results = catalog.search(query, 50);
      adapter.setSongs(results);
      if (results.isEmpty()) {
        emptyView.setVisibility(VISIBLE);
      } else {
        resultsList.setVisibility(VISIBLE);
      }
    };
    postDelayed(searchRunnable, 150);
  }
  /** Sets the query programmatically and shows results (for persistent search). */
  public void setQuery(String query) {
    if (query == null) query = "";
    searchField.setText(query);
    performSearch(query);
    if (!isVisible) show();
  }


  private Runnable searchRunnable = () -> {};

  private void showKeyboard() {
    android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
        getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    if (imm != null) imm.showSoftInput(searchField, 0);
  }

  private void hideKeyboard() {
    android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
        getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    if (imm != null) imm.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
  }

  /** Adapter for song results. */
  private final class SongAdapter extends RecyclerView.Adapter<SongViewHolder> {
    private List<Song> songs = new ArrayList<>();
    private java.util.Set<String> queuedIds = new java.util.HashSet<>();

    void setSongs(List<Song> songs) {
      List<Song> previous = this.songs;
      List<Song> next = songs != null ? new ArrayList<>(songs) : new ArrayList<>();
      java.util.Set<String> previousQueued = queuedIds;
      java.util.Set<String> nextQueued = new java.util.HashSet<>();
      if (queue != null) for (ReservationQueue.Entry entry : queue.snapshot()) nextQueued.add(entry.song.id);
      androidx.recyclerview.widget.DiffUtil.DiffResult diff =
          androidx.recyclerview.widget.DiffUtil.calculateDiff(new androidx.recyclerview.widget.DiffUtil.Callback() {
            @Override public int getOldListSize() { return previous.size(); }
            @Override public int getNewListSize() { return next.size(); }
            @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
              return previous.get(oldPosition).id.equals(next.get(newPosition).id);
            }
            @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
              Song oldSong = previous.get(oldPosition), newSong = next.get(newPosition);
              return oldSong == newSong && previousQueued.contains(oldSong.id) == nextQueued.contains(newSong.id);
            }
          });
      this.songs = next;
      queuedIds = nextQueued;
      diff.dispatchUpdatesTo(this);
    }

    @Override
    public SongViewHolder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
      View view = new SongItemView(getContext());
      return new SongViewHolder(view);
    }

    @Override
    public void onBindViewHolder(SongViewHolder holder, int position) {
      holder.bind(songs.get(position));
    }

    @Override
    public int getItemCount() {
      return songs.size();
    }
  }

  /** ViewHolder for song items. */
  private final class SongViewHolder extends RecyclerView.ViewHolder {
    private final SongItemView itemView;

    SongViewHolder(View view) {
      super(view);
      this.itemView = (SongItemView) view;
    }

    void bind(Song song) {
      itemView.bind(song, adapter.queuedIds.contains(song.id),
          (v) -> {
            if (listener != null) listener.onReserve(song);
          });
    }
  }

  /** Custom view for a song item. */
  private static final class SongItemView extends LinearLayout {
    private final TextView titleView;
    private final TextView artistView;
    private final TextView metaView;
    private final TextView reserveButton;

    SongItemView(Context context) {
      super(context);
      setOrientation(VERTICAL);
      setPadding((int)(16 * getResources().getDisplayMetrics().density),
          (int)(12 * getResources().getDisplayMetrics().density),
          (int)(16 * getResources().getDisplayMetrics().density),
          (int)(12 * getResources().getDisplayMetrics().density));

      titleView = new TextView(context);
      titleView.setTextSize(15);
      titleView.setTextColor(0xFFFFFFFF);
      titleView.setTypeface(null, android.graphics.Typeface.BOLD);

      artistView = new TextView(context);
      artistView.setTextSize(13);
      artistView.setTextColor(0xFFCCCCCC);

      metaView = new TextView(context);
      metaView.setTextSize(12);
      metaView.setTextColor(0xFF999999);

      reserveButton = new TextView(context);
      reserveButton.setText(ph.kanta.reborn.R.string.label_reserve);
      reserveButton.setTextSize(13);
      reserveButton.setTextColor(0xFFFFFFFF);
      reserveButton.setTypeface(null, android.graphics.Typeface.BOLD);
      reserveButton.setBackgroundResource(ph.kanta.reborn.R.drawable.karaoke_reserve_btn_bg);
      reserveButton.setGravity(android.view.Gravity.CENTER);
      reserveButton.setPadding((int)(20 * getResources().getDisplayMetrics().density),
          (int)(8 * getResources().getDisplayMetrics().density),
          (int)(20 * getResources().getDisplayMetrics().density),
          (int)(8 * getResources().getDisplayMetrics().density));
      // Add leading icon (kanta_submenu_play)
      android.graphics.drawable.Drawable playIcon = context.getDrawable(ph.kanta.reborn.R.drawable.kanta_submenu_play);
      if (playIcon != null) {
        playIcon.setBounds(0, 0, (int)(20 * getResources().getDisplayMetrics().density), (int)(20 * getResources().getDisplayMetrics().density));
        reserveButton.setCompoundDrawablesRelative(playIcon, null, null, null);
        reserveButton.setCompoundDrawablePadding((int)(8 * getResources().getDisplayMetrics().density));
      }
      LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
      btnParams.gravity = android.view.Gravity.END;
      btnParams.topMargin = (int)(8 * getResources().getDisplayMetrics().density);

      addView(titleView);
      addView(artistView);
      addView(metaView);
      addView(reserveButton, btnParams);
    }

    void bind(Song song, boolean alreadyQueued, OnClickListener reserveListener) {
      titleView.setText(song.title);
      artistView.setText(song.artist.isEmpty() ? "Unknown Artist" : song.artist);
      metaView.setText(String.format(Locale.getDefault(), "Code: %s", song.code));

      if (alreadyQueued) {
        reserveButton.setText(ph.kanta.reborn.R.string.label_queued);
        reserveButton.setEnabled(false);
        reserveButton.setBackgroundColor(0xFF241540); // surfaceHigh
        reserveButton.setTextColor(0xFF999999);
        reserveButton.setOnClickListener(null);
      } else {
        reserveButton.setText(ph.kanta.reborn.R.string.label_reserve);
        reserveButton.setEnabled(true);
        reserveButton.setBackgroundResource(ph.kanta.reborn.R.drawable.karaoke_reserve_btn_bg);
        reserveButton.setTextColor(0xFFFFFFFF);
        reserveButton.setOnClickListener(reserveListener);
      }
    }
  }

  /** Search listener interface. */
  public interface SearchListener {
    void onReserve(Song song);
  }
}
