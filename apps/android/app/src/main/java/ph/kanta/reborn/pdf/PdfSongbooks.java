package ph.kanta.reborn.pdf;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import ph.kanta.reborn.R;
import ph.kanta.reborn.ui.KantaTheme;
import ph.kanta.reborn.ui.MenuSurface;

/** Activity-owned PDF destination. Provider reads and native rendering stay off the UI thread. */
public final class PdfSongbooks {
  private static final String STATE_FILE = "pdfSongbooks.file";
  private static final String STATE_PAGE = "pdfSongbooks.page";
  private static final String STATE_ZOOM = "pdfSongbooks.zoom";
  private static final String STATE_IMPORT = "pdfSongbooks.importing";
  private static final float ZOOM_STEP = 1.25f;
  private final Activity activity;
  private final int requestCode;
  private final BiConsumer<String, Throwable> diagnostics;
  private final PdfSongbookStore store;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private LinearLayout screen;
  private TextView heading;
  private java.util.function.Consumer<LinearLayout> exportSection;
  private LinearLayout content;
  private String selected;
  private int pageIndex;
  private float zoom = PdfPageBounds.FIT_WIDTH;
  private int importMessage;
  private boolean importing;
  private boolean closed;
  private int readGeneration;
  private Future<?> readTask;

  public PdfSongbooks(Activity activity, Bundle saved, int requestCode,
      BiConsumer<String, Throwable> diagnostics) {
    this.activity = activity;
    this.requestCode = requestCode;
    this.diagnostics = diagnostics;
    store = new PdfSongbookStore(new File(activity.getFilesDir(), "pdf-songbooks"));
    if (saved != null) {
      selected = saved.getString(STATE_FILE);
      pageIndex = saved.getInt(STATE_PAGE);
      zoom = PdfPageBounds.savedZoom(saved.getFloat(STATE_ZOOM, PdfPageBounds.FIT_WIDTH));
      if (saved.getBoolean(STATE_IMPORT)) importMessage = R.string.pdf_songbooks_import_interrupted;
    }
  }

  public void saveState(Bundle state) {
    state.putString(STATE_FILE, selected);
    state.putInt(STATE_PAGE, pageIndex);
    state.putFloat(STATE_ZOOM, zoom);
    state.putBoolean(STATE_IMPORT, importing);
  }

  public boolean isMountedIn(LinearLayout parent) {
    return screen != null && screen.getParent() == parent;
  }

  public void mount(LinearLayout parent, Runnable back, java.util.function.Consumer<LinearLayout> exports) {
    exportSection = exports;
    screen = column();
    screen.setTag("kanta.screen.pdf-songbooks");
    LinearLayout bar = new LinearLayout(activity);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPaddingRelative(dp(14), dp(8), dp(14), dp(8));
    bar.addView(MenuSurface.backButton(activity, activity.getString(R.string.pdf_songbooks_back),
        "kanta.pdf-songbooks.back", back), new LinearLayout.LayoutParams(dp(48), dp(48)));
    heading = MenuSurface.heading(activity, activity.getString(R.string.pdf_songbooks_title), 20, 0);
    heading.setSingleLine(true);
    heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1);
    titleParams.setMarginStart(dp(12));
    bar.addView(heading, titleParams);
    screen.addView(bar);
    content = column();
    screen.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    // The host ScrollView fills its viewport. Use that measured height, without screen-size guesses,
    // while still allowing a long library (or an exceptionally short window) to scroll.
    parent.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));
    // View-only reads are reissued on reattach or configuration change. There is no open renderer
    // to transfer between views, and a picker result never needs to take a persistent URI grant.
    refresh();
  }

  public void unmount() {
    cancelRead();
    screen = null;
    heading = null;
    exportSection = null;
    content = null;
  }

  public void close() {
    closed = true;
    unmount();
    worker.shutdownNow();
  }

  /** Back from a page goes to its library; Back from the library returns to the originating page. */
  public boolean backToLibrary() {
    if (screen == null || selected == null) return false;
    selected = null;
    pageIndex = 0;
    scrollTop();
    refresh();
    return true;
  }

  private void pick() {
    if (importing) return;
    try {
      Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
          .addCategory(Intent.CATEGORY_OPENABLE)
          .setType("application/pdf")
          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      activity.startActivityForResult(intent, requestCode);
    } catch (ActivityNotFoundException | SecurityException unavailable) {
      diagnostics.accept("Open PDF picker", unavailable);
      importMessage = R.string.pdf_songbooks_picker_unavailable;
      refresh();
    }
  }

  public void acceptResult(int result, Intent data) {
    if (closed || importing || removing || result != Activity.RESULT_OK) return;
    Uri uri = data == null ? null : data.getData();
    if (uri == null) {
      importMessage = R.string.pdf_songbooks_no_document;
      refresh();
      return;
    }
    importing = true;
    importMessage = 0;
    refresh();
    worker.execute(() -> {
      File saved = null;
      int error = 0;
      try {
        saved = store.importDocument(activity.getContentResolver(), uri);
      } catch (PdfSongbookStore.TooLarge tooLarge) {
        error = R.string.pdf_songbooks_too_large;
      } catch (PdfSongbookStore.Unreadable unreadable) {
        error = R.string.pdf_songbooks_unreadable;
      } catch (IOException | RuntimeException | OutOfMemoryError failed) {
        error = R.string.pdf_songbooks_import_failed;
      }
      File book = saved;
      int message = error;
      main.post(() -> {
        if (closed) return;
        importing = false;
        importMessage = message;
        if (book != null) selectBook(book);
        refresh();
      });
    });
  }

  /**
   * Adds an app-generated songbook to the library. Called on the main thread; the store
   * validates the bytes through the same PdfRenderer pass as imported PDFs.
   */
  public void addGenerated(String name, byte[] bytes, java.util.function.Consumer<String> completed) {
    if (closed) return;
    if (importing || removing) {
      completed.accept(activity.getString(R.string.pdf_songbooks_importing));
      return;
    }
    importing = true;
    importMessage = 0;
    refresh();
    worker.execute(() -> {
      int error = 0;
      try {
        store.addGenerated(name, bytes);
      } catch (IOException | RuntimeException failed) {
        diagnostics.accept("Add generated songbook", failed);
        error = R.string.pdf_songbooks_import_failed;
      }
      int message = error;
      main.post(() -> {
        if (closed) return;
        importing = false;
        importMessage = message;
        refresh();
        if (message == 0) completed.accept(activity.getString(R.string.pdf_songbooks_added));
      });
    });
  }

  private void refresh() {
    cancelRead();
    if (content == null) return;
    content.removeAllViews();
    File book = importing ? null : store.selected(selected);
    heading.setText(book == null ? activity.getString(R.string.pdf_songbooks_title) : book.getName());
    int padding = book == null && (importing || removing) ? dp(16) : 0;
    content.setPadding(padding, 0, padding, padding);
    if (importing) {
      note(content, R.string.pdf_songbooks_importing);
    } else if (removing) {
      note(content, importMessage);
    } else if (book == null) {
      selected = null;
      // The redesigned library hosts the export cards; showLibrary wires them to
      // the legacy export rows. The legacy sheet is no longer shown on this page.
      showLibrary();
    } else {
      showPage(book);
    }
  }

  private void showLibrary() {
    View library = activity.getLayoutInflater().inflate(R.layout.view_pdf_songbooks_redesigned, content, false);
    content.addView(library, new LinearLayout.LayoutParams(-1, 0, 1));

    View btnAdd = library.findViewById(R.id.btnAddPdfSongbook);
    btnAdd.setOnClickListener(v -> pick());

    RecyclerView rv = library.findViewById(R.id.rvSavedPdfSongbooks);
    rv.setLayoutManager(new LinearLayoutManager(activity));

    TextView countTv = library.findViewById(R.id.tvSavedSongbookCount);
    LinearLayout emptyLayout = library.findViewById(R.id.layoutEmptySongbooks);
    LinearLayout statusLayout = library.findViewById(R.id.layoutPdfSongbookStatus);

    wireExports(library);

    int generation = readGeneration;
    readTask = worker.submit(() -> {
      File[] books;
      try {
        books = store.list();
      } catch (IOException | RuntimeException failed) {
        books = null;
      }
      File[] result = books;
      main.post(() -> {
        if (generation != readGeneration) return;
        statusLayout.removeAllViews();
        if (result == null) {
          note(statusLayout, R.string.pdf_songbooks_list_failed);
          statusLayout.addView(button(R.string.pdf_songbooks_retry, this::refresh));
          countTv.setVisibility(View.INVISIBLE);
          rv.setVisibility(View.GONE);
          emptyLayout.setVisibility(View.GONE);
        } else {
          countTv.setText(activity.getResources().getQuantityString(R.plurals.pdf_songbooks_file_count, result.length, result.length));
          countTv.setVisibility(View.VISIBLE);
          emptyLayout.setVisibility(result.length == 0 ? View.VISIBLE : View.GONE);
          rv.setVisibility(result.length == 0 ? View.GONE : View.VISIBLE);
          if (result.length > 0) {
            rv.setAdapter(new SongbookAdapter(result, book -> {
              selectBook(book);
              refresh();
            }, this::confirmRemoval));
          }
        }
      });
    });
  }

  private void wireExports(View library) {
    LinearLayout exportActions = column();
    exportSection.accept(exportActions);
    if (exportActions.getChildCount() == 0) return;
    // The export section is a foldable card: [heading row, content container].
    // The export rows live in the content container, not at the card's top level.
    ViewGroup card = exportActions.getChildAt(0) instanceof ViewGroup
        ? (ViewGroup) exportActions.getChildAt(0) : null;
    if (card == null || card.getChildCount() < 2
        || !(card.getChildAt(1) instanceof ViewGroup)) return;
    ViewGroup section = (ViewGroup) card.getChildAt(1);
    bindExport(library, R.id.btnExportPrivateSongbook, section, 0);
    bindExport(library, R.id.btnExportSongListCsv, section, 1);
  }

  private void bindExport(View library, int cardId, ViewGroup section, int index) {
    View card = library.findViewById(cardId);
    if (index >= section.getChildCount()) return;
    View legacy = section.getChildAt(index);
    card.setOnClickListener(v -> legacy.performClick());
  }

  private final class SongbookAdapter extends RecyclerView.Adapter<SongbookAdapter.Holder> {
    private final File[] books;
    private final java.util.function.Consumer<File> onOpen;
    private final java.util.function.Consumer<File> onRemove;
    SongbookAdapter(File[] books, java.util.function.Consumer<File> onOpen, java.util.function.Consumer<File> onRemove) {
      this.books = books;
      this.onOpen = onOpen;
      this.onRemove = onRemove;
    }
    @Override public int getItemCount() { return books.length; }
    @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
      View v = activity.getLayoutInflater().inflate(R.layout.item_pdf_songbook_card, parent, false);
      return new Holder(v);
    }
    @Override public void onBindViewHolder(Holder h, int position) {
      File book = books[position];
      h.name.setText(book.getName());
      h.meta.setText(activity.getString(R.string.pdf_songbooks_file_meta, book.length() / (1024f * 1024f)));
      h.itemView.setOnClickListener(v -> onOpen.accept(book));
      h.remove.setOnClickListener(v -> onRemove.accept(book));
      h.remove.setContentDescription(activity.getString(R.string.pdf_songbooks_remove_name, book.getName()));
    }
    private final class Holder extends RecyclerView.ViewHolder {
      final TextView name, meta;
      final ImageButton remove;
      Holder(View v) {
        super(v);
        name = v.findViewById(R.id.tvPdfSongbookName);
        meta = v.findViewById(R.id.tvPdfSongbookMeta);
        remove = v.findViewById(R.id.btnRemovePdfSongbook);
      }
    }
  }


  private boolean removing;

  private void confirmRemoval(File book) {
    if (closed || importing || removing || selected != null) return;
    new android.app.AlertDialog.Builder(activity)
        .setTitle(R.string.pdf_songbooks_remove_title)
        .setMessage(activity.getString(R.string.pdf_songbooks_remove_detail, book.getName()))
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.label_remove, (dialog, which) -> removeBook(book))
        .show();
  }

  private void removeBook(File book) {
    if (closed || importing || removing || selected != null) return;
    removing = true;
    importMessage = R.string.pdf_songbooks_removing;
    refresh();
    worker.execute(() -> {
      int result = R.string.pdf_songbooks_removed;
      try {
        store.delete(book.getName());
      } catch (IOException | RuntimeException failed) {
        diagnostics.accept("Remove private PDF copy", failed);
        result = R.string.pdf_songbooks_remove_failed;
      }
      int message = result;
      main.post(() -> {
        if (closed) return;
        removing = false;
        importMessage = message;
        refresh();
      });
    });
  }

  private void showPage(File book) {
    LinearLayout page = column();
    content.addView(page, new LinearLayout.LayoutParams(-1, 0, 1));
    note(page, R.string.pdf_songbooks_opening);
    int generation = readGeneration;
    int requested = pageIndex;
    readTask = worker.submit(() -> {
      PdfSongbookStore.RenderedPage result;
      try {
        result = PdfSongbookStore.render(book, requested);
      } catch (IOException | RuntimeException | OutOfMemoryError failed) {
        result = null;
      }
      PdfSongbookStore.RenderedPage rendered = result;
      main.post(() -> {
        if (generation != readGeneration) {
          if (rendered != null) rendered.image.recycle();
          return;
        }
        page.removeAllViews();
        if (rendered == null) {
          note(page, R.string.pdf_songbooks_page_failed);
          page.addView(button(R.string.pdf_songbooks_retry, this::refresh));
          return;
        }
        pageIndex = rendered.index;
        showRenderedPage(page, rendered);
      });
    });
  }

  private void showRenderedPage(LinearLayout page, PdfSongbookStore.RenderedPage rendered) {
    String label = activity.getString(R.string.pdf_songbooks_page, pageIndex + 1, rendered.total);
    LinearLayout controls = new LinearLayout(activity);
    controls.setGravity(Gravity.CENTER_VERTICAL);
    ImageButton previous = toolbarIcon(controls, R.drawable.kanta_menu_back,
        R.string.pdf_songbooks_previous);
    previous.setEnabled(pageIndex > 0);
    previous.setOnClickListener(v -> changePage(-1, rendered.total));
    TextView count = KantaTheme.bodyText(activity,
        activity.getString(R.string.pdf_songbooks_page_short, pageIndex + 1, rendered.total), 12);
    count.setContentDescription(label);
    count.setGravity(Gravity.CENTER);
    controls.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
    ImageButton next = toolbarIcon(controls, R.drawable.kanta_submenu_next,
        R.string.pdf_songbooks_next);
    next.setEnabled(pageIndex < rendered.total - 1);
    next.setOnClickListener(v -> changePage(1, rendered.total));
    ImageButton out = toolbarIcon(controls, R.drawable.kanta_submenu_zoom_out,
        R.string.pdf_songbooks_zoom_out);
    Button fit = toolbarButton(controls, R.string.pdf_songbooks_zoom_fit,
        R.string.pdf_songbooks_zoom_fit_page);
    ImageButton in = toolbarIcon(controls, R.drawable.kanta_submenu_zoom_in,
        R.string.pdf_songbooks_zoom_in);
    PdfPageView preview = new PdfPageView(activity, rendered.image, zoom,
        view -> {
          zoom = view.zoom();
          out.setEnabled(view.canZoomOut());
          in.setEnabled(view.canZoomIn());
        },
        delta -> changePage(delta, rendered.total));
    preview.setContentDescription(label);
    // Keep some room to read even if chrome exceeds an unusually short window.
    preview.setMinimumHeight(dp(72));
    out.setOnClickListener(v -> preview.scaleBy(1f / ZOOM_STEP));
    fit.setOnClickListener(v -> preview.setZoom(PdfPageBounds.FIT_PAGE));
    in.setOnClickListener(v -> preview.scaleBy(ZOOM_STEP));
    page.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
    page.addView(controls, new LinearLayout.LayoutParams(-1, -2));
  }

  private ImageButton toolbarIcon(LinearLayout controls, int icon, int description) {
    ImageButton control = MenuSurface.iconAction(activity, icon, activity.getString(description));
    controls.addView(control, new LinearLayout.LayoutParams(0, -2, 1));
    return control;
  }

  private Button toolbarButton(LinearLayout controls, int label, int description) {
    Button control = KantaTheme.secondaryButton(activity, activity.getString(label), null);
    control.setContentDescription(activity.getString(description));
    control.setAllCaps(false);
    control.setMinWidth(0);
    control.setMinimumWidth(0);
    MenuSurface.actionStyle(control, false);
    control.setPadding(0, dp(4), 0, dp(4));
    controls.addView(control, new LinearLayout.LayoutParams(0, -2, 1));
    return control;
  }

  private void selectBook(File book) {
    selected = book.getName();
    pageIndex = 0;
    zoom = PdfPageBounds.FIT_WIDTH;
    scrollTop();
  }

  private void changePage(int delta, int pageCount) {
    int next = pageIndex + delta;
    if (next < 0 || next >= pageCount) return;
    pageIndex = next;
    refresh();
  }

  private void cancelRead() {
    readGeneration++;
    if (readTask != null) readTask.cancel(true);
    readTask = null;
  }

  private void scrollTop() {
    if (screen != null && screen.getParent() instanceof LinearLayout
        && ((LinearLayout) screen.getParent()).getParent() instanceof ScrollView) {
      ((ScrollView) ((LinearLayout) screen.getParent()).getParent()).scrollTo(0, 0);
    }
  }

  private int dp(int value) {
    return Math.round(value * activity.getResources().getDisplayMetrics().density);
  }

  private LinearLayout column() {
    LinearLayout layout = new LinearLayout(activity);
    layout.setOrientation(LinearLayout.VERTICAL);
    return layout;
  }

  private void note(LinearLayout parent, int message) {
    TextView text = KantaTheme.bodyText(activity, activity.getString(message), 14);
    text.setPadding(0, dp(8), 0, dp(8));
    text.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
    parent.addView(text);
  }

  private Button button(int label, Runnable action) {
    Button button = KantaTheme.secondaryButton(activity, activity.getString(label), v -> action.run());
    button.setAllCaps(false);
    MenuSurface.actionStyle(button, false);
    return button;
  }
}
