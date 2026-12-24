package ph.kanta.reborn;

import androidx.activity.OnBackPressedCallback;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import androidx.constraintlayout.widget.ConstraintLayout;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.widget.*;
import ph.kanta.reborn.ui.components.UpNextTicker;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import ph.kanta.reborn.core.*;
import ph.kanta.reborn.settings.KantaThemePreset;
import ph.kanta.reborn.content.ContentRoot;
import ph.kanta.reborn.content.ContentScanner;
import ph.kanta.reborn.core.catalog.SongCatalog;
import ph.kanta.reborn.core.ReservationQueue;
import ph.kanta.reborn.score.ScoreSink;
import ph.kanta.reborn.stage.StagePresenter;
import ph.kanta.reborn.stage.StagePresenterImpl;
import ph.kanta.reborn.core.update.UpdateManifest;
import ph.kanta.reborn.update.AppUpdateManager;
import ph.kanta.reborn.update.UpdatePackageInspector;
import ph.kanta.reborn.pdf.PdfSongbooks;
import ph.kanta.reborn.settings.SettingsStore;
import ph.kanta.reborn.ui.KantaTheme;
import ph.kanta.reborn.ui.MenuSurface;
import ph.kanta.reborn.ui.KantaVisualsScreen;
import ph.kanta.reborn.ui.ImportProgressPanel;
import ph.kanta.reborn.ui.InterludeEditorWorkspace;
import ph.kanta.reborn.ui.MiniStagePreview;
import ph.kanta.reborn.ui.FullscreenHud;
import ph.kanta.reborn.ui.components.KantaImageButton;
import ph.kanta.reborn.ui.components.KantaProgressBar;
import ph.kanta.reborn.stage.Keypad;

public final class MainActivity extends androidx.activity.ComponentActivity {
  private static final int IMPORT_PDF = 99;
  private static final String PDF_SONGBOOKS = "PDF Songbooks";
  private static final String MENU_STAGE_VISUAL = "Stage & Visual";
  private static final String MENU_VOICE_SCORING = "Voice & Scoring";
  private static final String MENU_INTERMISSION = "Intermission";
  private static final String MENU_PARTY_PADS = "Party Pads";
  private static final String MENU_LEGAL = "Legal";
  private static final String MENU_HELP = "Help";
  private PdfSongbooks pdfSongbooks;
  private static final int MUSIC = 10;
  private static final int IMPORT_SOURCE_FOLDER = 24;
  private static final int IMPORT_SOURCE_FILES = 25;
  private static final int IMPORT_SOURCE_SHUBIDX = 26;
  private static final int IMPORT_SOURCE_SOUNDFONT = 27;
  private static final int SONGBOOK_PDF = 28;
  private final Set<String> expandedSources = new HashSet<>();
  private static final int IMPORT_LYRIC_FONT = 29;
  private static final int VOICE = 11;
  private static final int EXPORT = 12;
  private static final int VOCALS = 13;
  private static final int PHOTO = 14;
  private static final int VIDEO = 15;
  private static final int CAMERA = 16;
  private static final int MICROPHONE = 17;
  private static final int INTERLUDE_IMAGE = 22;
  private static final int INTERLUDE_VIDEO = 23;
  private static final int SCORE_PRESET_IMAGE = 30;
  private static final int SCORE_PRESET_SOUND = 31;
  private String pendingScorePresetTier;
  private static final int NAVY = KantaTheme.BG_MAIN;
  private static final int PANEL = KantaTheme.SURFACE_ELEVATED;
  private static final int CYAN = KantaTheme.PRIMARY_CYAN;
  private static final int ACCENT = KantaTheme.PRIMARY_CYAN;

  private static final String FLUIDR3_GM_NAME = "FluidR3 GM.sf2";

  private SessionController session;
  private SettingsBackupActions settingsBackup;
  private LinearLayout root, body, stagePane, navigationTabs, mainContent;
  private NestedScrollView pageScroll;
  private LinearLayout pageBodyHost;
  private FrameLayout utilityContent;
  private NestedScrollView queueViewport;
  private LinearLayout editorHost;
  private String interludeEditorPanel = InterludeEditorWorkspace.MESSAGE;
  private View appHeader;
    private boolean intermissionMessageFocused;
    private boolean draggingVisualsControl;
    private boolean draggingMenuSlider;
    private android.widget.SeekBar draggingMenuSliderBar;
    private LinearLayout stageTimerPill, fullscreenTimerPill;
    private TextView stageTimerValue, fullscreenTimerValue;
    private ProgressBar stageTimerBar, fullscreenTimerBar;
    private LinearLayout stagePlaybackFeedback;
    private TextView stagePlaybackFeedbackText;
  private StagePresenterImpl stagePresenter;
  private StageSurface fullscreenStage, externalStage;
  private KantaWorkspace workspace;
  private OnBackPressedCallback workspaceBackCallback;
  private TextView nowPlaying;
  private Button playButton, nextButton;
  private final Map<String, Button> navigationButtons = new HashMap<>();
  private Dialog fullscreen, companionDialog, browserRemoteDialog;
  private ph.kanta.reborn.ui.StageBrowser browserOverlay;
  private ph.kanta.reborn.ui.StageBrowser retainedBrowser;
  // Real visibility of each mainContent child captured when the browser first mounts, so
  // closeBrowser restores the app to exactly that state. Null while no browser is open. Kept
  // stable across rotation re-mounts so the original app state (not the hidden state) is restored.
  private int[] browserHiddenVisibilities;
  private TextView fullscreenTime;
  private TextView stagePlaybackTime, stageAdjustments, fullscreenAdjustments;
  private Button fullscreenPlayButton, fullscreenNextButton, fullscreenRestartButton;
  private CameraStage camera;
  private boolean cameraPermissionPending, microphonePermissionPending;
  private android.media.AudioDeviceInfo pendingMonitorOutput;
  private AlertDialog monitorOutputDialog, microphoneInputDialog;
  private Presentation presentation;
  private DisplayManager displays;
  private String tab = "Home", singer = "";
  private String menuDestination = "More";
  private final ArrayList<String> menuParents = new ArrayList<>();
  private final Map<String, Integer> pageScrollPositions = new HashMap<>();
  private int pageChangeGeneration;
  private AlertDialog legacyKeyDialog;
  private int queueLimit = 20;
  private final Handler handler = new Handler(Looper.getMainLooper());

  private final ImportProgressPanel importProgress = new ImportProgressPanel();
  private final ExecutorService searchWorker = Executors.newSingleThreadExecutor();
  private AppUpdateManager updateManager;
  private AlertDialog updateDialog;
  private boolean updateBusy;
  private String updateStatusText;
  private TextView updateStatus;
  private TextView updateAvailableVersion;
  private ProgressBar updateProgress;
  private Button updateDownloadButton, updateInstallButton;
  private UpdateManifest.AndroidBuild updateAvailableBuild;
  private UpdateManifest.AndroidBuild updatePreviousBuild;
  private File updateReadyApk;
  private Button updateRollbackButton;
  private int workspaceSearchGeneration = 0;
  private int referenceSearchGeneration = 0;
  private String homeEntry = "";
  // Up Next pane state: restored into the rebuilt split screen on every render.
  private String queueEntry = "";
  private String queueFilter = "all";
  private int queueSearchGeneration = 0;
  private ph.kanta.reborn.ui.KantaQueueScreen queueScreenRef;
  private Future<?> homeLookup;
  private String lastHomeLookup = "";
  private long lastHomeLookupGeneration;
  private List<Song> lastHomeCatalog;
  private ph.kanta.reborn.ui.HomeScreen lastHomeScreen;
  private View stageBrand, menuBrand;
  private StageControlsPanel embeddedControls, fullscreenControls;
  private FullscreenHud fullscreenHud;
  private LinearLayout stagePracticeHost;
  private FrameLayout stageLayers;
  private String renderedPracticeAccessory;
  private Dialog startupDialog;
  private KantaProgressBar startupProgress;
  private TextView startupStatus;
  private View partyPadsPage;
  private SeekBar partyPadVolume;
  private final List<View> partyPadTriggers = new ArrayList<>();
  private final List<ImageButton> partyPadAssign = new ArrayList<>();
  private final List<View> partyPadReset = new ArrayList<>();
  private final List<TextView> partyPadSubs = new ArrayList<>();
  private Button stageCameraToggle;
  private int lastOrientation = -1;
  private ph.kanta.reborn.ui.KantaNowPlayingScreen nowPlayingScreen;
  private ph.kanta.reborn.ui.KantaMicVoiceScreen micVoiceScreen;
  private Button micCorrection;
  private SeekBar micScoreTiming;
  private TextView micScoreTimingLabel, micLastScore;
  // Equalizer UI on the Voice & Scoring page.
  private TextView eqStatus;
  private LinearLayout eqBands;
  private final java.util.Map<String, Button> eqPresetButtons = new java.util.HashMap<>();
  private int eqAttachedBandCount = -1;
  private Button onlineLyricsButton;
  private int lyricDialogGeneration;
  private int visualsSelectedTab;
  private int intermissionSelectedTab = KantaVisualsScreen.LYRICS;
  private boolean pipSurfaceActive;
  private MiniStagePreview visualsPreview;
  private Bitmap previewFallbackArtwork;
  private boolean previewFallbackLandscape;
  private TextView visualsFontLabel;
  private LinearLayout lyricsFontChipRow;
  private final java.util.ArrayList<java.util.AbstractMap.SimpleEntry<String, Button>> fontGridChips =
      new java.util.ArrayList<>();
  private final Map<String, Integer> mediaListPositions = new HashMap<>();
  private final android.util.LruCache<StageMediaSource, android.graphics.Bitmap> visualThumbnails =
      new android.util.LruCache<>(32);
  private final android.util.LruCache<StageMediaSource, Boolean> failedVisualThumbnails =
      new android.util.LruCache<>(32);
  private final ExecutorService thumbnailWorker = new ThreadPoolExecutor(1, 1, 0,
      TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(24));
  private AlertDialog intermissionGuide;
  private TextView intermissionState, intermissionGuideState;
  private String lowerUtilityAccessory;
  private final ArrayList<String> navigationParents = new ArrayList<>();
  private boolean preparingExport = false;
  private byte[] exportBytes;
  private File vocalsExportFile;
  private boolean vocalsExportPending;
  private String exportCode;
  private final Runnable tick =
      new Runnable() {
        public void run() {
          session.observeMicrophone();
          finishMonitorSetup();
          refreshMicrophoneReading();
          refreshNowPlayingScreen();
          refreshIntermissionState();
          if (stagePresenter != null) stagePresenter.refresh();
          if (fullscreenStage != null) fullscreenStage.refresh();
          refreshStagePlaybackTime();
          refreshStagePlaybackFeedback();
          refreshStageTimerPill();
          refreshFullscreenTimerPill();
          refreshFullscreenControls();
          if (fullscreenHud != null) fullscreenHud.onTick();
          if (externalStage != null) externalStage.refresh();
          handler.postDelayed(this, 100);
        }
      };
  private final DisplayManager.DisplayListener displayListener =
      new DisplayManager.DisplayListener() {
        public void onDisplayAdded(int id) {
          refreshDisplay();
        }

        public void onDisplayChanged(int id) {
          refreshDisplay();
        }

        public void onDisplayRemoved(int id) {
          refreshDisplay();
        }
      };

  @Override protected void attachBaseContext(Context base) {
    android.content.res.Configuration readable = new android.content.res.Configuration();
    readable.fontScale = base.getResources().getConfiguration().fontScale * 1.12f;
    super.attachBaseContext(base.createConfigurationContext(readable));
  }

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    // Configuration changes are handled in-place, so seed the comparison before the first rotation.
    lastOrientation = getResources().getConfiguration().orientation;
    workspaceBackCallback =
        new OnBackPressedCallback(false) {
          @Override
          public void handleOnBackPressed() {
            navigateBack();
          }
        };
    getOnBackPressedDispatcher().addCallback(this, workspaceBackCallback);
    session = ((KantaApplication) getApplication()).session;
    applyRequestedOrientation();
    settingsBackup = new SettingsBackupActions(this, session);
    pdfSongbooks = new PdfSongbooks(this, saved, IMPORT_PDF, session.diagnostics::record);
    camera = new CameraStage(this, session);
    if (saved != null) {
      tab = saved.getString("tab", "Home");
      int restoredTab = saved.getInt("visualsSelectedTab", KantaVisualsScreen.BACKGROUND);
      visualsSelectedTab = restoredTab == KantaVisualsScreen.VIDEOS ? restoredTab : KantaVisualsScreen.BACKGROUND;
      int restoredIntermissionTab = saved.getInt("intermissionSelectedTab", KantaVisualsScreen.LYRICS);
      intermissionSelectedTab = restoredIntermissionTab == KantaVisualsScreen.INTERLUDE
          ? restoredIntermissionTab : KantaVisualsScreen.LYRICS;
      interludeEditorPanel = saved.getString("interludeEditorPanel", InterludeEditorWorkspace.MESSAGE);
      tab = resolvePageRoute(tab);
      ArrayList<String> parents = saved.getStringArrayList("navigationParents");
      restorePageParents(tab, parents, navigationParents);
      menuDestination = canonicalPage(saved.getString("menuDestination", "More"));
      ArrayList<String> savedMenuParents = saved.getStringArrayList("menuParents");
      restorePageParents(menuDestination, savedMenuParents, menuParents);
      lowerUtilityAccessory = saved.getString("lowerUtilityAccessory");
      boolean legacySearch = "Search".equals(tab)
          || KantaWorkspace.ACCESSORY_SEARCH.equals(lowerUtilityAccessory);
      if (legacySearch) {
        tab = "Home";
        lowerUtilityAccessory = null;
        navigationParents.clear();
      }
      homeEntry = legacySearch ? saved.getString("query", saved.getString("homeEntry", ""))
          : saved.getString("homeEntry", "");
      singer = saved.getString("singer", "");
    }
    refreshScreenWakeLock();
    displays = (DisplayManager) getSystemService(DISPLAY_SERVICE);
    if (session.scenic == null && "scenic".equals(session.stageKind()))
      session.scene(session.scenicName);
  }

  @Override
  protected void onResume() {
    super.onResume();
    ((KantaApplication) getApplication()).automaticDiagnostics.setVisible(true);
  }

  @Override
  protected void onPause() {
    ((KantaApplication) getApplication()).automaticDiagnostics.setVisible(false);
    super.onPause();
  }

  @Override
  protected void onStart() {
    super.onStart();
    if (browserOverlay != null) browserOverlay.setSessionActive(true);
    session.hostVisible(true);
    if (session.importProgressOrigin() != null && session.importProgressActive()) {
      importProgress.begin(session.importProgressOrigin());
      importProgress.progress(session.importProgressTotal(), session.importProgressCopied(),
          session.importProgressStatus());
      if (session.importProgressCancelling()) importProgress.cancelling();
    } else if (session.importProgressOrigin() != null) {
      importProgress.begin(session.importProgressOrigin());
      importProgress.complete(session.importProgressSuccess(), session.importProgressResult());
    }
    session.setImportProgressListener(new LibraryRepository.ImportProgressListener() {
      @Override public void onProgress(long total, long copied, String status) {
        importProgress.progress(total, copied, status);
        handler.post(MainActivity.this::render);
      }
      @Override public void onComplete(boolean success, String message) {
        importProgress.complete(success, message);
        handler.post(MainActivity.this::render);
        if (!success && session.drainLegacyManualKeyOffer()
            && session.pendingLegacyIndexUri() != null && session.pendingLegacyBlobUri() != null) {
          offerManualLegacyKey();
        }
      }
    });
    session.setCountdownHost(this::showCountdown);
    // listen() renders synchronously and creates the primary stage on first launch.
    session.listen(this::render);
    // Forward companion search queries to the Stage search overlay so the host
    // sees what the remote typed.
    session.setCompanionSearchListener(query -> {
      if (stagePresenter != null) {
        stagePresenter.showSearch();
        stagePresenter.setSearchQuery(query);
      }
    });
    if (stagePresenter != null)
      updatePrimaryStageVisibility();
    if (fullscreenStage != null) fullscreenStage.setVisualActive(true);
    handler.post(tick);
    displays.registerDisplayListener(displayListener, handler);
    refreshDisplay();
  }

  @Override
  protected void onStop() {
    if (browserOverlay != null && !isChangingConfigurations()) {
      browserOverlay.setSessionActive(false);
    }
    // Some platforms deliver onStop for a Picture-in-Picture transition. The PiP
    // window must keep playing and stay lit, so the shutdown path is skipped while
    // the PiP surface is active; onStart restores everything on the way back.
    if (pipSurfaceActive) {
      session.diagnostics.record("onStop while PiP active: playback and stage kept alive", null);
      super.onStop();
      return;
    }
    if (intermissionGuide != null) intermissionGuide.dismiss();
    stopPractice();
    closeInlineStageControls();
    if (homeScreen != null) homeScreen.dismissSongLookup();
    if (homeLookup != null) homeLookup.cancel(true);
    lastHomeLookup = "";
    homeSubmitGeneration++;
    if (legacyKeyDialog != null) legacyKeyDialog.dismiss();
    handler.removeCallbacksAndMessages(null);
    if (companionDialog != null) companionDialog.dismiss();
    companionDialog = null;
    if (browserRemoteDialog != null) browserRemoteDialog.dismiss();
    browserRemoteDialog = null;
    displays.unregisterDisplayListener(displayListener);
    cameraPermissionPending = false;
    microphonePermissionPending = false;
    clearMonitorSetup();
    if (microphoneInputDialog != null) microphoneInputDialog.dismiss();
    camera.stop();
    session.listen(null);
    session.setImportProgressListener(null);
    session.setCountdownHost(null);
    session.hostVisible(false);
    if (stagePresenter != null) stagePresenter.setVisualActive(false);
    if (fullscreenStage != null) fullscreenStage.setVisualActive(false);
    if (!isChangingConfigurations()) session.pause();
    if (presentation != null) presentation.dismiss();
    presentation = null;
    externalStage = null;
    super.onStop();
  }

  @Override
  public void onUserLeaveHint() {
    // Leaving the app while a song is in progress must not stop the stage:
    // enter Picture-in-Picture so playback continues.
    if (!isBrowserActive() && stagePane != null && session.current != null
        && (session.isPlaying() || session.position() > 0)) {
      // The fullscreen Stage is a separate dialog window and would stay pinned
      // over the PiP surface; fall back to the embedded Stage before leaving.
      closeFullscreen();
      enterStagePip();
      return;
    }
    super.onUserLeaveHint();
  }

  private void enterStagePip() {
    if (isBrowserActive() || isInPictureInPictureMode() || stagePane == null) return;
    int[] location = new int[2];
    stagePane.getLocationInWindow(location);
    android.graphics.Rect source = new android.graphics.Rect(
        location[0], location[1],
        location[0] + stagePane.getWidth(), location[1] + stagePane.getHeight());
    android.app.PictureInPictureParams.Builder pipBuilder =
        new android.app.PictureInPictureParams.Builder().setSourceRectHint(source);
    if (Build.VERSION.SDK_INT >= 31) pipBuilder.setAutoEnterEnabled(true);
    android.app.PictureInPictureParams params = pipBuilder.build();
    pipSurfaceActive = true;
    session.diagnostics.record("PiP enter requested: tab=" + tab
        + " orient=" + lastOrientation
        + " playing=" + session.isPlaying()
        + " pos=" + session.position(), null);
    try {
      enterPictureInPictureMode(params);
    } catch (IllegalStateException already) {
      // Mode transition already in flight; nothing to do.
    }
  }

  @Override
  public void onPictureInPictureModeChanged(boolean isInPipMode, android.content.res.Configuration config) {
    applyPipLayout(isInPipMode);
    super.onPictureInPictureModeChanged(isInPipMode, config);
  }

  /**
   * The Picture-in-Picture surface shows only the Stage. The brand header, the
   * adjustments readout, the utility scroll and the navigation dock are hidden
   * while the app is in PiP, and the full window (restored from the current tab
   * state) returns when the activity leaves PiP.
   */
  private void applyPipLayout(boolean inPip) {
    if (stagePane == null || pageScroll == null
        || !(stagePane.getParent() instanceof ViewGroup)) return;
    LinearLayout.LayoutParams stageParams =
        (LinearLayout.LayoutParams) stagePane.getLayoutParams();
    if (inPip) {
      stopPractice();
      closeInlineStageControls();
      if (appHeader != null) appHeader.setVisibility(View.GONE);
      if (stageAdjustments != null) stageAdjustments.setVisibility(View.GONE);
      pageScroll.setVisibility(View.GONE);
      if (navigationTabs != null) navigationTabs.setVisibility(View.GONE);
      // The Stage may be hidden for the current tab; the PiP surface shows it anyway.
      stagePane.setVisibility(View.VISIBLE);
      stageParams.height = 0;
      stageParams.weight = 1f;
      stagePane.setLayoutParams(stageParams);
      if (stagePresenter != null) stagePresenter.setVisualActive(true);
      session.diagnostics.record("PiP layout applied: tab=" + tab + " orient=" + lastOrientation
          + " foreground=" + session.foreground, null);
    } else {
      pipSurfaceActive = false;
      if (stageAdjustments != null) stageAdjustments.setVisibility(View.VISIBLE);
      pageScroll.setVisibility(View.VISIBLE);
      if (navigationTabs != null) navigationTabs.setVisibility(View.VISIBLE);
      stageParams.height = 0;
      stageParams.weight = 0.60f;
      stagePane.setLayoutParams(stageParams);
      updatePrimaryStageVisibility();
      session.diagnostics.record("PiP layout restored: tab=" + tab + " orient=" + lastOrientation, null);
    }
  }

  @Override
  public void onTrimMemory(int level) {
    super.onTrimMemory(level);
    session.diagnostics.record("Android trim-memory level=" + level, null);
  }

  @Override
  public void onLowMemory() {
    super.onLowMemory();
    session.diagnostics.record("Android low-memory callback", null);
  }

  @Override
  protected void onDestroy() {
    closeBrowser();
    if (retainedBrowser != null) {
      retainedBrowser.release();
      retainedBrowser = null;
    }
    stopPractice();
    settingsBackup.close();
    pdfSongbooks.close();
    searchWorker.shutdownNow();
    thumbnailWorker.shutdownNow();
    if (updateManager != null) updateManager.close();
    if (startupDialog != null) startupDialog.dismiss();
    if (fullscreen != null) fullscreen.dismiss();
    super.onDestroy();
  }

  @Override
  public void onConfigurationChanged(android.content.res.Configuration newConfig) {
    super.onConfigurationChanged(newConfig);
    boolean browserWasActive = browserOverlay != null;
    ph.kanta.reborn.ui.StageBrowser browserToRestore = browserOverlay;
    if (browserToRestore != null && browserToRestore.getParent() instanceof ViewGroup) {
      ((ViewGroup) browserToRestore.getParent()).removeView(browserToRestore);
    }
    browserOverlay = null;
    // Track the detached session so onDestroy can release it if destroy lands before the
    // posted re-attach (mountBrowser clears this once it becomes browserOverlay again).
    retainedBrowser = browserToRestore;
    int newOrient = newConfig.orientation;
    boolean cameraWasOnPrimaryStage =
        camera != null && stagePresenter != null && camera.ownsSurface(stagePresenter);
    if (newOrient != lastOrientation) {
      session.diagnostics.record("Window rebuild: orient " + lastOrientation + " -> " + newOrient
          + " pip=" + isInPictureInPictureMode(), null);
      if (fullscreen == null || !fullscreen.isShowing()) session.cancelCountdown();
      stopPractice();
      closeInlineStageControls();
      // Rebuild from the incoming configuration. Resources can still reflect the old
      // orientation while this callback is executing in synthetic/runtime checks.
      root = null;
      body = null;
      stagePane = null;
      navigationTabs = null;
      appHeader = null;
      stageTimerPill = null;
      stageTimerValue = null;
      stageTimerBar = null;
      intermissionMessageFocused = false;
      buildWindow(newOrient);
      render();
      // An orientation change while in Picture-in-Picture rebuilds the full window;
      // re-apply the Stage-only surface so the PiP window keeps showing the Stage.
      if (isInPictureInPictureMode()) applyPipLayout(true);
      // The welcome dialog pins one artwork for the orientation it was created in; rebuild
      // it so a first-launch rotation still shows the matching composition.
      if (startupDialog != null) {
        startupDialog.dismiss();
        startupDialog = null;
        refreshStartup();
      }
      // buildWindow creates a new StagePresenterImpl. Rebind only when the old primary
      // presenter owned the camera; fullscreen/external StageSurface targets stay put.
      if (cameraWasOnPrimaryStage && stagePresenter != null) camera.moveTo(stagePresenter);
    }
    lastOrientation = newOrient;
    // Handset/tablet changes re-lay out the presented accessory so it stays a
    // bottom sheet on a handset and an anchored panel on a large screen.
    if (workspace != null) workspace.requestLayout();
    if (browserWasActive && browserToRestore != null) {
      handler.post(() -> mountBrowser(browserToRestore));
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putString("tab", tab);
    out.putInt("visualsSelectedTab", visualsSelectedTab);
    out.putInt("intermissionSelectedTab", intermissionSelectedTab);
    out.putString("interludeEditorPanel", interludeEditorPanel);
    out.putStringArrayList("navigationParents", new ArrayList<>(navigationParents));
    out.putString("menuDestination", menuDestination);
    out.putStringArrayList("menuParents", new ArrayList<>(menuParents));
    out.putString("lowerUtilityAccessory", lowerUtilityAccessory);
    out.putString("homeEntry", homeEntry);
    out.putString("singer", singer);
    pdfSongbooks.saveState(out);
  }

  private int dp(int n) {
    return (int) (n * getResources().getDisplayMetrics().density);
  }

  private AlertDialog constrainDialog(AlertDialog dialog) {
    Window window = dialog.getWindow();
    if (window == null) return dialog;
    android.util.DisplayMetrics display = getResources().getDisplayMetrics();
    window.setLayout(Math.min(Math.round(display.widthPixels * 0.86f), dp(560)),
        WindowManager.LayoutParams.WRAP_CONTENT);
    window.setGravity(Gravity.CENTER);
    View list = dialog.getListView();
    if (list == null) list = findDialogList(window.getDecorView());
    if (list == null) return dialog;
    list.setVerticalScrollBarEnabled(true);
    int maxHeight = Math.round(display.heightPixels * 0.60f);
    View constrainedList = list;
    list.post(() -> {
      if (constrainedList.getHeight() <= maxHeight) return;
      ViewGroup.LayoutParams params = constrainedList.getLayoutParams();
      params.height = maxHeight;
      constrainedList.setLayoutParams(params);
    });
    return dialog;
  }

  private View findDialogList(View view) {
    if (view instanceof ListView || view instanceof androidx.recyclerview.widget.RecyclerView) return view;
    if (!(view instanceof ViewGroup)) return null;
    ViewGroup group = (ViewGroup) view;
    for (int i = 0; i < group.getChildCount(); i++) {
      View list = findDialogList(group.getChildAt(i));
      if (list != null) return list;
    }
    return null;
  }

  private View sectionHeader(String title) {
    LinearLayout section = column();
    View top = new View(this);
    top.setBackgroundColor(KantaTheme.BORDER);
    section.addView(top, new LinearLayout.LayoutParams(-1, dp(1)));
    TextView label = text(title, 17, ACCENT);
    androidx.core.view.ViewCompat.setAccessibilityHeading(label, true);
    label.setTypeface(null, android.graphics.Typeface.BOLD);
    label.setPadding(dp(6), dp(14), dp(6), dp(14));
    section.addView(label);
    View bottom = new View(this);
    bottom.setBackgroundColor(KantaTheme.BORDER);
    section.addView(bottom, new LinearLayout.LayoutParams(-1, dp(1)));
    return section;
  }

  private TextView text(String label, int size, int color) {
    TextView v = new TextView(this);
    v.setText(label);
    v.setTextColor(color);
    v.setTextSize(size);
    v.setPadding(dp(6), dp(6), dp(6), dp(6));
    return v;
  }

  private LinearLayout column() {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(LinearLayout.VERTICAL);
    return v;
  }

  private LinearLayout row() {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(LinearLayout.HORIZONTAL);
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  private Button button(String label, Runnable action) {
    Button b = KantaTheme.secondaryButton(this, label, v -> action.run());
    b.setAllCaps(false);
    b.setMinHeight(dp(48));
    return b;
  }

  private Button actionButton(String label, @androidx.annotation.DrawableRes int icon, Runnable action) {
    Button b = button(label, action);
    android.graphics.drawable.Drawable glyph = getDrawable(icon);
    glyph.setBounds(0, 0, dp(18), dp(18));
    b.setCompoundDrawablesRelative(glyph, null, null, null);
    b.setCompoundDrawablePadding(dp(8));
    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    b.setPadding(dp(10), dp(10), dp(10), dp(10));
    return b;
  }

  private void addWeighted(LinearLayout row, View view) {
    row.addView(view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
  }

  private void playWithCountdown() {
    if (!isBrowserActive()) session.toggle();
  }

  private Runnable showCountdown(int seconds, boolean lyricsAvailable, Runnable complete) {
    StagePresenter.CountdownListener listener = new StagePresenter.CountdownListener() {
      @Override public void onTick(int remaining) {}
      @Override public void onComplete() { complete.run(); }
    };
    boolean inFullscreen = fullscreen != null && fullscreen.isShowing();
    if (!inFullscreen && showsPrimaryStage() && stagePresenter != null) {
      StagePresenterImpl presenter = stagePresenter;
      presenter.startCountdown(seconds, listener);
      return presenter::cancelCountdown;
    }
    Window window = inFullscreen ? fullscreen.getWindow() : getWindow();
    if (window == null) window = getWindow();
    ph.kanta.reborn.stage.CountdownStage cue = new ph.kanta.reborn.stage.CountdownStage(this);
    int size = dp(ph.kanta.reborn.stage.CountdownStage.BADGE_SIZE_DP);
    window.addContentView(cue, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
    // The window-hosted cue has no presenter to dismiss it, so fade the final "Go"
    // out on its own the way the embedded stage does.
    cue.start(seconds, new StagePresenter.CountdownListener() {
      @Override public void onTick(int remaining) {}
      @Override public void onComplete() {
        complete.run();
        handler.postDelayed(() -> {
          cue.dismissFinalCue();
          if (cue.getParent() instanceof ViewGroup) ((ViewGroup) cue.getParent()).removeView(cue);
        }, 700);
      }
    }, !lyricsAvailable);
    return () -> {
      cue.cancel();
      if (cue.getParent() instanceof ViewGroup) ((ViewGroup) cue.getParent()).removeView(cue);
    };
  }

  private ph.kanta.reborn.ui.HomeScreen homeScreen;
  private int homeSubmitGeneration;
  private boolean buildingWindow;

  private void render() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
      handler.post(this::render);
      return;
    }
    if (buildingWindow || isFinishing() || isDestroyed()) return;
    if (root == null || body == null) buildWindow();
    refreshStageToggleIndicators();
    refreshPartyPadControls();
    refreshStagePlaybackTime();
    refreshStartup();
    refreshStageEntry();
    refreshLowerUtilityState();
    boolean destination = !navigationParents.isEmpty()
        || !"Home".equals(tab) || lowerUtilityAccessory != null || controlsOpen(embeddedControls);
    if (workspaceBackCallback != null
        && (workspace == null || workspace.activeAccessory() == null))
      workspaceBackCallback.setEnabled(destination);
    // Keep the renderer mounted, but let utility pages use the whole viewport.
    updatePrimaryStageVisibility();
    refreshScreenWakeLock();
    if (navigationTabs != null) navigationTabs.setVisibility(View.VISIBLE);
    for (Map.Entry<String, Button> entry : navigationButtons.entrySet()) {
      Button nav = entry.getValue();
      boolean active = entry.getKey().equals(tab)
          || ("More".equals(entry.getKey()) && !showsPrimaryStage()
              && !"Imports".equals(tab) && !PDF_SONGBOOKS.equals(tab)
              && !"Queue".equals(tab));
      nav.setSelected(active);
      nav.setTextColor(active ? ACCENT : KantaTheme.TEXT_MUTED);
      final float navDensity = getResources().getDisplayMetrics().density;
      nav.setBackground(active
          ? KantaTheme.backgroundDrawable(KantaTheme.PRIMARY_BLUE, 16, ACCENT, 1, navDensity)
          : null);
      if (nav.getText() instanceof android.text.Spanned) {
        android.text.Spanned label = (android.text.Spanned) nav.getText();
        for (android.text.style.ImageSpan span : label.getSpans(0, label.length(), android.text.style.ImageSpan.class))
          span.getDrawable().setAlpha(active ? 255 : 96);
      }
    }
    // Refresh the Home queue without losing the user's in-progress keypad entry.
    if ("Home".equals(tab) && (lowerUtilityAccessory == null || isPracticeAccessory(lowerUtilityAccessory))
        && homeScreen != null && homeScreen.getParent() == body) {
      // Lookup is refreshed above without replacing the keypad. Practice owns a
      // separate measured lane, so reconcile it only when the accessory changes;
      // never rebuild the live overlay on every session publication.
      if (isPracticeAccessory(lowerUtilityAccessory)
          && !java.util.Objects.equals(renderedPracticeAccessory, lowerUtilityAccessory)) {
        renderStagePractice();
      } else if (!isPracticeAccessory(lowerUtilityAccessory) && renderedPracticeAccessory != null) {
        renderStagePractice();
      }
      if (stagePresenter != null) stagePresenter.refresh();
      return;
    }
    // Now Playing is a live projection. Keep its view tree stable while the
    // clock/session publishes; rebuilding it every 100ms drops focus and is
    // needlessly expensive. Navigation into it still builds once below.
    if ("Now Playing".equals(tab) && lowerUtilityAccessory == null
        && nowPlayingScreen != null && nowPlayingScreen.getParent() == body) {
      refreshNowPlayingScreen();
      if (stagePresenter != null) stagePresenter.refresh();
      return;
    }
    if ("Queue".equals(tab) && lowerUtilityAccessory == null
        && queueScreenRef != null && queueScreenRef.getParent() == body) {
      queueScreenRef.setQueue(session.queue.snapshot());
      queueScreenRef.setGenreAvailability(session.songs, queuePlaylistIds());
      queueScreenRef.setPlayedIds(playedIdSet());
      if (stagePresenter != null) stagePresenter.refresh();
      return;
    }
    if (PDF_SONGBOOKS.equals(tab) && lowerUtilityAccessory == null
        && pdfSongbooks.isMountedIn(body)) {
      if (stagePresenter != null) stagePresenter.refresh();
      return;
    }
    if (MENU_VOICE_SCORING.equals(tab) && lowerUtilityAccessory == null
        && micVoiceScreen != null && micVoiceScreen.getParent() == body) {
      refreshMicrophoneReading();
      refreshMicVoiceOptions();
      return;
    }
    // Intermission editors: the interlude message field publishes the session on
    // every keystroke. Rebuilding the page would detach the focused field and drop
    // the IME session mid-word, so while that field holds focus refresh only the
    // live stage preview.
    boolean editorPageLive = (MENU_INTERMISSION.equals(tab)
            && ((editorHost != null && editorHost.findViewWithTag("kanta.screen.interlude-workspace") != null)
                || body.findViewWithTag("kanta.screen.intermission-editors") != null))
        || (MENU_STAGE_VISUAL.equals(tab)
            && body.findViewWithTag("kanta.screen.visuals") != null);
    if (editorPageLive && lowerUtilityAccessory == null
        && (intermissionMessageFocused || draggingVisualsControl)) {
      refreshVisualsPreview();
      if (stagePresenter != null) stagePresenter.refresh();
      return;
    }
    if ("Control".equals(tab) && lowerUtilityAccessory == null
        && musicVolumeSlider != null
        && body.findViewWithTag("kanta.settings.music-volume") == musicVolumeSlider) {
      if (!draggingMusicVolume) musicVolumeSlider.setProgress(Math.round(session.volume * 100));
      if (stagePresenter != null) stagePresenter.refresh();
      return;
    }
    // While the user drags any menu slider (intermission volume, image scale, effect
    // steppers, ...), a full page rebuild would detach the bar from under their finger and
    // make the value snap back. Refresh the stage in place instead of the page.
    if (draggingMenuSlider && lowerUtilityAccessory == null) {
      if (draggingMenuSliderBar == null || draggingMenuSliderBar.getParent() == null) {
        draggingMenuSlider = false;
        draggingMenuSliderBar = null;
      } else {
        if (stagePresenter != null) stagePresenter.refresh();
        return;
      }
    }
    if (MENU_PARTY_PADS.equals(tab) && lowerUtilityAccessory == null
        && partyPadsPage != null && partyPadsPage.getParent() == body) return;
    musicVolumeSlider = null;
    draggingMusicVolume = false;
    pdfSongbooks.unmount();
    partyPadsPage = null;
    partyPadVolume = null;
    partyPadTriggers.clear();
    partyPadAssign.clear();
    partyPadReset.clear();
    body.removeAllViews();
    body.setBackground(usesMenuSurface() ? MenuSurface.background() : null);
    if (editorHost != null) {
      editorHost.removeAllViews();
      boolean pinnedInterlude = MENU_INTERMISSION.equals(tab) && lowerUtilityAccessory == null;
      boolean pinnedQueue = "Queue".equals(tab) && lowerUtilityAccessory == null;
      editorHost.setVisibility(pinnedInterlude ? View.VISIBLE : View.GONE);
      if (pinnedInterlude || pinnedQueue) {
        pageScroll.setVisibility(View.GONE);
        if (pinnedQueue) {
          // Up Next owns its two internal ScrollViews. Do not wrap it in the
          // page NestedScrollView: that makes the reserved pane disappear below
          // the result list until the user scrolls the whole destination.
          if (body.getParent() instanceof ViewGroup) ((ViewGroup) body.getParent()).removeView(body);
          if (queueViewport != null) queueViewport.setVisibility(View.GONE);
          utilityContent.addView(body, new FrameLayout.LayoutParams(-1, -1));
        } else {
          // Intermission is rendered in editorHost above utilityContent. Its
          // body is intentionally not reparented into queueViewport: doing so
          // gives an unrelated body a second parent during portrait rebuilds
          // and can leave the fixed editor measured at zero until rotation.
          if (queueViewport != null) queueViewport.setVisibility(View.GONE);
        }
      } else {
        if (body.getParent() instanceof ViewGroup) ((ViewGroup) body.getParent()).removeView(body);
        pageBodyHost.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        pageScroll.setVisibility(View.VISIBLE);
        if (queueViewport != null) queueViewport.setVisibility(View.GONE);
      }
    }
    intermissionState = null;
    micVoiceScreen = null;
    micCorrection = null;
    micScoreTiming = null;
    micScoreTimingLabel = null;
    micLastScore = null;
    if (homeScreen != null) homeScreen.detachSearchDock();
    homeScreen = null;
    nowPlayingScreen = null;
    renderStagePractice();
    renderLowerUtility();
    refreshLowerUtilityState();
    if (lowerUtilityAccessory == null || isPracticeAccessory(lowerUtilityAccessory)) renderPanel();
    if (stagePresenter != null) stagePresenter.refresh();
  }

  private boolean showsPrimaryStage() {
    return "Home".equals(tab) && (lowerUtilityAccessory == null
        || KantaWorkspace.ACCESSORY_PITCH_GAME.equals(lowerUtilityAccessory)
        || KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT.equals(lowerUtilityAccessory));
  }

  private void updatePrimaryStageVisibility() {
    if (stagePane == null || stagePresenter == null) return;
    boolean visible = showsPrimaryStage();
    if (!visible && stagePane.getVisibility() == View.VISIBLE
        && (fullscreen == null || !fullscreen.isShowing())) session.cancelCountdown();
    if (stagePane.getVisibility() != (visible ? View.VISIBLE : View.GONE)) {
      stagePane.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
    appHeader.setVisibility(visible || usesMenuSurface() ? View.GONE : View.VISIBLE);
    stageBrand.setTag(visible ? "kanta.header.logo" : null);
    menuBrand.setTag(visible || usesMenuSurface() ? null : "kanta.header.logo");
    if (!visible) setStageControlsExpanded(embeddedControls, false);
    stagePresenter.setVisualActive(visible && session.foreground
        && (fullscreen == null || !fullscreen.isShowing()));
  }

  private void buildWindow() {
    buildWindow(getResources().getConfiguration().orientation);
  }

  private void buildWindow(int orientation) {
    buildingWindow = true;
    try {
      constructWindow(orientation);
    } finally {
      buildingWindow = false;
    }
  }

  private void constructWindow(int orientation) {
    root = column();
    root.setBackgroundColor(ph.kanta.reborn.ui.KantaTheme.BG_MAIN);
    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          v.setPadding(
              insets.getSystemWindowInsetLeft(),
              insets.getSystemWindowInsetTop(),
              insets.getSystemWindowInsetRight(),
              insets.getSystemWindowInsetBottom());
          return insets.consumeSystemWindowInsets();
        });
    LinearLayout header = row();
    appHeader = header;
    header.setGravity(Gravity.CENTER_VERTICAL);
    ImageView mark = new ImageView(this);
    mark.setImageResource(ph.kanta.reborn.R.drawable.kanta_mark);
    mark.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    menuBrand = mark;
    mark.setOnClickListener(v -> toggleBrowser());
    header.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));
    LinearLayout brandBlock = column();
    brandBlock.setPadding(dp(10), 0, 0, 0);
    TextView brand = text("KANTA", 24, ph.kanta.reborn.ui.KantaTheme.TEXT_PRIMARY);
    brand.setTypeface(null, android.graphics.Typeface.BOLD);
    brandBlock.addView(brand);
    TextView brandTagline = text("SING MORE. TOGETHER.", 9, ph.kanta.reborn.ui.KantaTheme.TEXT_SECONDARY);
    brandTagline.setLetterSpacing(0.16f);
    brandBlock.addView(brandTagline);
    header.addView(brandBlock, new LinearLayout.LayoutParams(0, -2, 1));
    header.addView(button(getString(R.string.menu_help), () -> openPage(MENU_HELP)));
    boolean landscape =
        orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    if (landscape) {
      brandTagline.setVisibility(View.GONE);
      brand.setTextSize(20);
      brand.setPadding(dp(4), 0, dp(4), 0);
    }
    root.addView(header);
    LinearLayout main = new LinearLayout(this);
    mainContent = main;
    // Portrait: stage on top, utilities below.
    // Landscape: stage on the left, utilities on the right (wider stage area).
    main.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    root.addView(main, new LinearLayout.LayoutParams(-1, 0, 1));
    stagePane = column();
    // The workspace owns the persistent presenter; the practice lane reserves Stage space.
    workspace = new KantaWorkspace(this, null);
    workspace.setListener(
        new KantaWorkspace.Listener() {
          @Override
          public void onAccessoryActivated(String accessoryId) {
            if (workspaceBackCallback != null) workspaceBackCallback.setEnabled(true);
          }

          @Override
          public void onAccessoryDeactivated(String accessoryId) {
            if (workspaceBackCallback != null) workspaceBackCallback.setEnabled(false);
            if (stagePresenter != null) {
              if (KantaWorkspace.ACCESSORY_SEARCH.equals(accessoryId)) {
                stagePresenter.hideSearch();
              } else if (KantaWorkspace.ACCESSORY_QUEUE.equals(accessoryId)) {
                stagePresenter.hideQueue();
              }
            }
          }
        });
    // Create StagePresenterImpl with all stage overlays. Stage search must find the songs the
    // active player can actually play, so the catalog merges the (dormant) SQLite index with
    // the live library snapshot.
    ContentRoot contentRoot = new ContentRoot(this);
    ContentScanner scanner = new ContentScanner(getContentResolver(), contentRoot);
    SongCatalog catalog =
        new ph.kanta.reborn.core.catalog.MergedSongCatalog(
            new ph.kanta.reborn.core.catalog.SqliteSongCatalog(this, contentRoot, scanner),
            new ph.kanta.reborn.core.catalog.LibrarySongCatalog(() -> session.songs));
    stagePresenter = new StagePresenterImpl(this, session, catalog, session.queue);
    stagePresenter.setTag("kanta.stage.primary");
    stagePresenter.setContentDescription("Karaoke stage");
    workspace.addPersistentLayer(stagePresenter);
    // Register as ScoreSink
    session.setScoreSink(stagePresenter);
    stageLayers = new FrameLayout(this);
    stageLayers.addView(workspace, new FrameLayout.LayoutParams(-1, -1));
    stagePracticeHost = column();
    stagePracticeHost.setTag("kanta.stage.practice.host");
    stagePracticeHost.setVisibility(View.GONE);
    stagePracticeHost.setClickable(false);
    stagePracticeHost.setFocusable(false);
    stagePracticeHost.setPadding(dp(10), dp(2), dp(10), dp(2));
    stagePracticeHost.setBackgroundColor(Color.TRANSPARENT);
    // Stage identity/readouts live on the stage surface so they remain aligned with
    // the logo in every orientation instead of consuming a separate layout row.
    stagePane.addView(stageLayers, new LinearLayout.LayoutParams(-1, 0, 1));
    FrameLayout.LayoutParams practiceParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    practiceParams.setMargins(dp(8), 0, dp(8), dp(8));
    stageLayers.addView(stagePracticeHost, practiceParams);
    embeddedControls = makeStageControls(false);
    addStageChrome(stageLayers);
    // Portrait: the expanded controls sit between the Stage and the utility scroll (a sibling
    // of stagePane), so opening them pushes the lower buttons instead of squeezing the Stage.
    embeddedControls.limitTo(stagePane);
    // Split the available main area instead of reserving a fixed landscape height;
    // compact displays must leave usable space for the lower utility destination.
    stagePane.setMinimumHeight(dp(140));
    // The practice lane is a translucent bottom overlay inside the Stage; it does not
    // change the lyric surface's measured height. Landscape keeps the existing split.
    boolean practiceOpen = isPracticeAccessory(lowerUtilityAccessory);
    LinearLayout.LayoutParams stageParams = landscape
        ? new LinearLayout.LayoutParams(0, -1, .60f)
        : new LinearLayout.LayoutParams(-1, 0, practiceOpen ? .76f : .60f);
    main.addView(stagePane, stageParams);
    if (!landscape) {
      main.addView(embeddedControls, new LinearLayout.LayoutParams(-1, -2));
    }
    NestedScrollView scroll = new NestedScrollView(this);
    pageScroll = scroll;
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(landscape);
    scroll.setVerticalFadingEdgeEnabled(!landscape);
    scroll.setFadingEdgeLength(dp(24));
    body = column();
    body.setPadding(0, 0, 0, dp(landscape ? 4 : 14));
    LinearLayout utilities = column();
    pageBodyHost = utilities;
    utilities.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
    scroll.addView(utilities);
    // The Home tab pins its search row, transport and keypad: the pane viewport clamps the
    // screen so the keypad is always fully visible and only the queue scrolls.
    scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or2, ob) -> {
      if (homeScreen != null) {
        homeScreen.setPaneClamp(Math.max(0, v.getHeight() - v.getPaddingTop() - v.getPaddingBottom()));
      }
    });
    LinearLayout.LayoutParams contentParams = landscape
        ? new LinearLayout.LayoutParams(0, -1, .40f)
        : new LinearLayout.LayoutParams(-1, 0, .40f);
    editorHost = column();
    editorHost.setTag("kanta.editor.fixed-host");
    editorHost.setVisibility(View.GONE);
    if (landscape) {
      LinearLayout utilityPane = column();
      utilityPane.addView(embeddedControls, new LinearLayout.LayoutParams(-1, -2));
      FrameLayout utilityContent = new FrameLayout(this);
      this.utilityContent = utilityContent;
      utilityContent.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
      utilityContent.addView(editorHost, new FrameLayout.LayoutParams(-1, -1));
      utilityPane.addView(utilityContent, new LinearLayout.LayoutParams(-1, 0, 1));
      main.addView(utilityPane, contentParams);
    } else {
      FrameLayout utilityContent = new FrameLayout(this);
      this.utilityContent = utilityContent;
      utilityContent.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
      utilityContent.addView(editorHost, new FrameLayout.LayoutParams(-1, -1));
      main.addView(utilityContent, contentParams);
    }
    // Bottom navigation is one continuous floating dock with text labels,
    // muted when inactive, cyan + a subtle glow pill when the destination is active.
    LinearLayout tabs = row();
    navigationTabs = tabs;
    tabs.setPadding(0, dp(1), 0, dp(1));
    tabs.setBackground(KantaTheme.backgroundDrawable(
        KantaTheme.BG_ELEVATED, 22, KantaTheme.BORDER, 1,
        getResources().getDisplayMetrics().density));
    LinearLayout.LayoutParams dockParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    dockParams.setMargins(0, 0, 0, dp(2));
    tabs.setLayoutParams(dockParams);
    navigationButtons.clear();
    for (String name : new String[] {"Home", "Imports", PDF_SONGBOOKS, "Queue", "More"}) {
      boolean stageTab = "Home".equals(name);
      int labelId = stageTab ? R.string.nav_stage
          : "Imports".equals(name) ? R.string.nav_imports
          : PDF_SONGBOOKS.equals(name) ? R.string.nav_k_book
          : "Queue".equals(name) ? R.string.nav_up_next : R.string.nav_menu;
      int iconId = stageTab ? R.drawable.kanta_home_color
          : "Imports".equals(name) ? R.drawable.kanta_menu_music_list
          : PDF_SONGBOOKS.equals(name) ? R.drawable.kanta_menu_books
          : "Queue".equals(name) ? R.drawable.kanta_menu_queue : R.drawable.kanta_more_color;
      Button b = button(getString(labelId),
          () -> selectMainMenu(name));
      b.setMinWidth(0);
      b.setMinimumWidth(0);
      b.setMinHeight(dp(48));
      b.setMinimumHeight(0);
      b.setPadding(dp(2), dp(2), dp(2), dp(2));
      b.setTextSize(11);
      b.setMaxLines(1);
      b.setSelected(name.equals(tab));
      b.setTag("kanta.nav." + name);
      Drawable icon = getDrawable(iconId).mutate();
      icon.setAlpha(name.equals(tab) ? 255 : 96);
      icon.setBounds(0, 0, dp(20), dp(20));
      android.text.SpannableString dockLabel = new android.text.SpannableString("  " + b.getText());
      dockLabel.setSpan(new android.text.style.ImageSpan(icon, android.text.style.ImageSpan.ALIGN_BOTTOM),
          0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      b.setText(dockLabel);
      b.setContentDescription(getString(labelId));
      b.setTextColor(name.equals(tab) ? ACCENT : KantaTheme.TEXT_MUTED);
      b.setBackground(name.equals(tab)
          ? KantaTheme.backgroundDrawable(KantaTheme.PRIMARY_BLUE, 16, ACCENT, 1,
              getResources().getDisplayMetrics().density)
          : null);
      if ("More".equals(name)) {
        b.setContentDescription(getString(R.string.nav_menu));
      }
      navigationButtons.put(name, b);
      b.setGravity(Gravity.CENTER);
      tabs.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }
    root.addView(tabs);
    setContentView(root);
    root.requestApplyInsets();
    if (stagePresenter != null) stagePresenter.refresh();
  }

  private void addStageChrome(FrameLayout stageLayers) {
    ImageView mark = new ImageView(this);
    mark.setImageResource(R.drawable.kanta_mark);
    mark.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    mark.setPadding(dp(8), dp(8), dp(8), dp(8));
    stageBrand = mark;
    mark.setOnClickListener(v -> toggleBrowser());
    LinearLayout stageIdentity = column();
    stageIdentity.setGravity(Gravity.TOP | Gravity.START);
    stageIdentity.addView(mark, new LinearLayout.LayoutParams(dp(48), dp(48)));
    stageAdjustments = makeStageAdjustments("kanta.stage.adjustments");
    stageAdjustments.setGravity(Gravity.START);
    stageAdjustments.setPadding(0, dp(2), 0, dp(2));
    stageIdentity.addView(stageAdjustments, new LinearLayout.LayoutParams(-2, -2));

    // Main Stage identity stays at the upper-left. Only the song badge is centered;
    // key/tempo belongs directly below the KANTA mark rather than moving with it.
    FrameLayout stageHeader = new FrameLayout(this);
    stageHeader.setPadding(dp(12), dp(8), dp(12), 0);
    stageHeader.addView(stageIdentity, new FrameLayout.LayoutParams(-2, -2,
        Gravity.TOP | Gravity.START));
    ph.kanta.reborn.stage.StageSongBadge songBadge = stagePresenter.songBadge();
    songBadge.setTag("kanta.stage.song-badge");
    songBadge.anchorBesideStageLogo(0);
    FrameLayout.LayoutParams songBadgeParams = new FrameLayout.LayoutParams(-2, -2,
        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    songBadgeParams.topMargin = dp(4);
    stageHeader.addView(songBadge, songBadgeParams);
    stageLayers.addView(stageHeader, new FrameLayout.LayoutParams(-1, -2,
        Gravity.TOP | Gravity.START));

    stagePlaybackFeedback = row();
    stagePlaybackFeedback.setTag("kanta.stage.playback-feedback");
    stagePlaybackFeedback.setGravity(Gravity.CENTER);
    stagePlaybackFeedback.setPadding(dp(14), dp(8), dp(14), dp(8));
    stagePlaybackFeedback.setBackground(KantaTheme.backgroundDrawable(
        0xCC101A2D, 999, KantaTheme.BORDER, 1,
        getResources().getDisplayMetrics().density));
    ProgressBar feedbackSpinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
    feedbackSpinner.setIndeterminate(true);
    stagePlaybackFeedback.addView(feedbackSpinner, new LinearLayout.LayoutParams(dp(18), dp(18)));
    stagePlaybackFeedbackText = text("", 13, KantaTheme.TEXT_PRIMARY);
    stagePlaybackFeedbackText.setTag("kanta.stage.playback-feedback.label");
    LinearLayout.LayoutParams feedbackTextParams = new LinearLayout.LayoutParams(-2, -2);
    feedbackTextParams.leftMargin = dp(8);
    stagePlaybackFeedback.addView(stagePlaybackFeedbackText, feedbackTextParams);
    stagePlaybackFeedback.setVisibility(View.GONE);
    FrameLayout.LayoutParams feedbackParams = new FrameLayout.LayoutParams(-2, -2,
        Gravity.CENTER);
    stageLayers.addView(stagePlaybackFeedback, feedbackParams);
    refreshStagePlaybackFeedback();

    // Controls/search/fullscreen are mounted together above Home's transport row.
    // Keep this surface for video/lyrics and noninteractive playback readouts.

    // Interlude timer bar on the embedded Stage; fullscreen has its own overlay host.
    stageTimerPill = createStageTimerPill(false);
    FrameLayout.LayoutParams timerPillParams =
        new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    timerPillParams.topMargin = dp(12);
    stageLayers.addView(stageTimerPill, timerPillParams);

    // Icon-only camera action at the top right; the status dot stays, the caption goes.
    stageCameraToggle = stageChromeButton(R.string.stage_camera, R.drawable.kanta_stage_action_camera,
        "kanta.stage.camera", this::toggleCamera);
    stageCameraToggle.setText("");
    stageCameraToggle.setPaddingRelative(0, 0, 0, 0);
    stageCameraToggle.setMinWidth(dp(40));
    stageCameraToggle.setMinimumWidth(dp(40));
    FrameLayout.LayoutParams cameraParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
    cameraParams.setMarginEnd(dp(2));
    cameraParams.topMargin = dp(2);
    stageLayers.addView(stageCameraToggle, cameraParams);
    refreshStageToggleIndicators();

    stagePlaybackTime = text("", 14, KantaTheme.TEXT_PRIMARY);
    stagePlaybackTime.setTag("kanta.stage.time");
    stagePlaybackTime.setShadowLayer(dp(3), 0, dp(1), 0xFF000000);
    // Flush with the right corner, the way the fullscreen dock sits; it never
    // overlaps the search editor because that row is outside the stage layer.
    FrameLayout.LayoutParams timerParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
    timerParams.setMarginEnd(dp(12));
    timerParams.bottomMargin = dp(12);
    stageLayers.addView(stagePlaybackTime, timerParams);
    View upNext = stagePresenter.findViewWithTag("kanta.stage.up-next");
    if (upNext != null) {
      upNext.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
          updateStagePlaybackTimeInsets(upNext));
      upNext.post(() -> updateStagePlaybackTimeInsets(upNext));
      upNext.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
          updateStagePracticeInsets(upNext));
    }
    refreshStagePlaybackTime();
  }

  private LinearLayout createStageTimerPill(boolean fullscreenHost) {
    LinearLayout pill = row();
    pill.setTag(fullscreenHost ? "kanta.fullscreen.timer" : "kanta.stage.timer");
    pill.setBackground(KantaTheme.backgroundDrawable(0xCC101A2D, 999,
        KantaTheme.BORDER, 1, getResources().getDisplayMetrics().density));
    pill.setPaddingRelative(dp(10), dp(4), dp(6), dp(4));
    pill.setVisibility(View.GONE);
    TextView value = text("", 13, KantaTheme.PRIMARY_CYAN);
    value.setTag(fullscreenHost ? "kanta.fullscreen.timer.value" : "kanta.stage.timer.value");
    value.setPaddingRelative(0, 0, dp(10), 0);
    pill.addView(value, new LinearLayout.LayoutParams(-2, -2));
    ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    bar.setTag(fullscreenHost ? "kanta.fullscreen.timer.bar" : "kanta.stage.timer.bar");
    bar.setIndeterminate(false);
    bar.setMax(100);
    bar.setProgress(100);
    LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(0, dp(4), 1f);
    barParams.setMargins(dp(2), 0, dp(8), 0);
    pill.addView(bar, barParams);
    Button startNow = KantaTheme.secondaryButton(this, getString(R.string.stage_timer_start_now),
        v -> { if (!isBrowserActive()) session.startNextNow(); });
    startNow.setTag(fullscreenHost ? "kanta.fullscreen.timer.start" : "kanta.stage.timer.start");
    startNow.setAllCaps(false);
    startNow.setTextSize(12);
    startNow.setMinWidth(0);
    startNow.setMinimumWidth(0);
    startNow.setMinHeight(dp(32));
    startNow.setPaddingRelative(dp(10), dp(2), dp(10), dp(2));
    pill.addView(startNow, new LinearLayout.LayoutParams(-2, -2));
    if (fullscreenHost) {
      fullscreenTimerValue = value;
      fullscreenTimerBar = bar;
    } else {
      stageTimerValue = value;
      stageTimerBar = bar;
    }
    return pill;
  }

  private boolean isCompactLandscape() {
    return isLandscape() && getResources().getConfiguration().screenWidthDp < 600;
  }

  private Button stageChromeButton(int label, int icon, String tag, Runnable action) {
    Button button = stageIconButton(label, icon, tag, action);
    button.setTextSize(12);
    button.setMinWidth(dp(48));
    button.setMinimumWidth(dp(48));
    button.setPaddingRelative(dp(6), 0, dp(6), 0);
    android.util.TypedValue ripple = new android.util.TypedValue();
    getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
    if (ripple.resourceId != 0) button.setBackgroundResource(ripple.resourceId);
    else button.setBackgroundColor(Color.TRANSPARENT);
    button.setTag(tag);
    return button;
  }

  private void refreshStageToggleIndicators() {
    if (stageCameraToggle != null && camera != null) {
      refreshCameraIndicator();
    }
    refreshStageControls(embeddedControls);
    refreshStageControls(fullscreenControls);
    if (homeScreen != null && homeScreen.isAudioControlsOpen()) refreshAudioPanelState();
  }

  /** Toggles the Stage's inline audio control panel (search-row control button). */
  private void setAudioControlsOpen(boolean open) {
    if (homeScreen == null) return;
    homeScreen.setAudioControlsOpen(open);
    homeScreen.setControlsToggleActive(open);
    refreshAudioPanelState();
  }

  /** Syncs the open audio panel's dots and sliders with the live session. */
  private void refreshAudioPanelState() {
    ph.kanta.reborn.ui.components.KantaAudioPanel panel =
        homeScreen == null ? null : homeScreen.audioPanel();
    if (panel == null) return;
    panel.refresh(
        session.microphone.capturing(),
        session.monitor.audible(),
        session.scoringEnabled,
        stagePresenter != null && stagePresenter.isPitchPracticeActive(),
        stagePresenter != null && stagePresenter.isVoiceCoachActive(),
        Math.round(session.volume * 100f),
        Math.round(session.monitor.gain() * 100f));
  }

  /** Icon-only camera action: the status dot stays, the caption text does not. */
  private void refreshCameraIndicator() {
    boolean on = camera.enabled();
    String state = getString(R.string.stage_control_state, getString(R.string.stage_camera),
        getString(on ? R.string.stage_state_on : R.string.stage_state_off));
    if (!state.contentEquals(stageCameraToggle.getContentDescription() == null ? ""
        : stageCameraToggle.getContentDescription())) {
      stageCameraToggle.setContentDescription(state);
      stageCameraToggle.setSelected(on);
      android.graphics.drawable.GradientDrawable dot = stageStatusDot(on);
      dot.setBounds(0, 0, dp(8), dp(8));
      SpannableString caption = new SpannableString(" \uFFFC");
      caption.setSpan(new android.text.style.ImageSpan(dot, android.text.style.DynamicDrawableSpan.ALIGN_BASELINE),
          1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      stageCameraToggle.setText(caption);
    }
  }

  private android.graphics.drawable.GradientDrawable stageStatusDot(boolean on) {
    android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
    dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
    dot.setColor(on ? 0xFF41DF91 : 0xFFF16D79);
    dot.setSize(dp(10), dp(10));
    return dot;
  }

  private Button stageIconButton(int label, int icon, String tag, Runnable action) {
    Button control = menuAction(getString(label), icon, action == null ? () -> {} : action);
    control.setTag(tag);
    control.setCompoundDrawablePadding(dp(5));
    control.setPaddingRelative(dp(8), dp(4), dp(8), dp(4));
    return control;
  }

  /** A bounded inline scroller in landscape/fullscreen, so the lyric viewport keeps its space. */
  @android.annotation.SuppressLint("ViewConstructor")
  private final class StageControlsPanel extends ScrollView {
    final List<Button> pads = new ArrayList<>();
    final String tagPrefix;
    Button anchor, microphone, monitor, scoring, pitchPractice, voiceCoach;
    SeekBar intermissionVolume, monitorGain;
    TextView intermissionVolumeLabel, monitorGainLabel;
    int maxHeight = Integer.MAX_VALUE;

    StageControlsPanel(boolean full) {
      super(MainActivity.this);
      tagPrefix = full ? "kanta.fullscreen" : "kanta.stage";
      setTag(tagPrefix + ".controls.panel");
      setVisibility(View.GONE);
      setBackground(KantaTheme.backgroundDrawable(0xDB101B2D, 12, KantaTheme.BORDER, 1,
          getResources().getDisplayMetrics().density));
    }

    void limitTo(View owner) {
      owner.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
        int limit = (b - t) * 52 / 100;
        if (limit > 0 && limit != maxHeight) {
          maxHeight = limit;
          if (getVisibility() == View.VISIBLE) requestLayout();
        }
      });
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
      if (maxHeight != Integer.MAX_VALUE) {
        int bounded = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED ? maxHeight
            : Math.min(MeasureSpec.getSize(heightSpec), maxHeight);
        heightSpec = MeasureSpec.makeMeasureSpec(bounded, MeasureSpec.AT_MOST);
      }
      super.onMeasure(widthSpec, heightSpec);
    }
  }

  private StageControlsPanel makeStageControls(boolean full) {
    StageControlsPanel result = new StageControlsPanel(full);
    LinearLayout panel = column();
    panel.setPadding(dp(6), dp(3), dp(6), dp(6));
    result.addView(panel);
    // No section titles: they cost vertical space and covered the Stage beneath the lyrics.
    // Each row keeps its accessible labels, so the panel is still navigable by TalkBack.
    LinearLayout pads = null;
    for (int slot = 0; slot < PartySounds.TITLES.size(); slot++) {
      if (slot % 4 == 0) {
        pads = row();
        panel.addView(pads);
      }
      Button trigger = partyPadTrigger(slot, result.tagPrefix + ".pad.");
      trigger.setTextSize(12);
      trigger.setPadding(dp(3), dp(2), dp(3), dp(2));
      addStageControlCell(pads, trigger);
      result.pads.add(trigger);
    }
    LinearLayout toggles = row();
    panel.addView(toggles);
    result.microphone = addStageControl(toggles, result, "mic", R.string.stage_mic,
        R.drawable.kanta_stage_action_mic, this::toggleMicrophone);
    result.monitor = addStageControl(toggles, result, "monitor", R.string.stage_monitor,
        R.drawable.kanta_stage_action_monitor, this::toggleMonitoring);
    result.scoring = addStageControl(toggles, result, "scoring", R.string.stage_scoring,
        R.drawable.kanta_stage_action_scoring, () -> {
          boolean turningOn = !session.scoringEnabled;
          session.setScoring(turningOn);
          if (turningOn && !session.microphone.enabled()) {
            startMicrophoneWithPermission();
            Toast.makeText(this,
                "Microphone turned on so scoring can hear your singing.",
                Toast.LENGTH_LONG).show();
            // Reflect the capture state on the open panel once the input has started.
            handler.postDelayed(() -> refreshStageControls(result), 400);
          }
        });
    // Volume sliders row (works for both fullscreen and embedded)
    LinearLayout volumeRow = row();
    volumeRow.setOrientation(LinearLayout.HORIZONTAL);
    panel.addView(volumeRow);

    // Intermission music volume slider
    LinearLayout intermissionCell = column();
    intermissionCell.setGravity(Gravity.CENTER_HORIZONTAL);
    result.intermissionVolumeLabel = text(getString(R.string.controls_intermission_volume), 11, KantaTheme.TEXT_SECONDARY);
    result.intermissionVolumeLabel.setGravity(Gravity.CENTER);
    intermissionCell.addView(result.intermissionVolumeLabel);
    result.intermissionVolume = KantaTheme.adjustmentSlider(this);
    result.intermissionVolume.setTag(result.tagPrefix + ".control.music-volume");
    result.intermissionVolume.setMax(100);
    result.intermissionVolume.setProgress(Math.round(session.volume * 100f));
    result.intermissionVolume.setContentDescription(getString(R.string.controls_intermission_volume));
    result.intermissionVolume.setOnSeekBarChangeListener(seekListener(progress -> {
      session.setVolume(progress / 100f);
      refreshStageControls(result);
    }));
    intermissionCell.addView(result.intermissionVolume, new LinearLayout.LayoutParams(-1, dp(40)));
    volumeRow.addView(intermissionCell, new LinearLayout.LayoutParams(0, -1, 1));

    // Monitor / voice output level slider
    LinearLayout monitorCell = column();
    monitorCell.setGravity(Gravity.CENTER_HORIZONTAL);
    result.monitorGainLabel = text(getString(R.string.controls_monitor_gain), 11, KantaTheme.TEXT_SECONDARY);
    result.monitorGainLabel.setGravity(Gravity.CENTER);
    monitorCell.addView(result.monitorGainLabel);
    result.monitorGain = KantaTheme.adjustmentSlider(this);
    result.monitorGain.setTag(result.tagPrefix + ".control.monitor-gain");
    result.monitorGain.setMax(100);
    int monitorPercent = Math.round(session.monitor.gain() * 100f);
    result.monitorGain.setProgress(monitorPercent);
    result.monitorGain.setContentDescription(getString(R.string.controls_monitor_gain));
    result.monitorGain.setOnSeekBarChangeListener(seekListener(progress -> {
      float v = progress / 100f;
      session.monitor.gain(v);
      refreshStageControls(result);
    }));
    monitorCell.addView(result.monitorGain, new LinearLayout.LayoutParams(-1, dp(40)));
    volumeRow.addView(monitorCell, new LinearLayout.LayoutParams(0, -1, 1));

    if (!full) {
      LinearLayout practiceActions = row();
      panel.addView(practiceActions);
      result.pitchPractice = addStageControl(practiceActions, result, "pitch-practice", R.string.stage_pitch_practice,
          R.drawable.kanta_submenu_score, () -> presentAccessory(KantaWorkspace.ACCESSORY_PITCH_GAME));
      result.voiceCoach = addStageControl(practiceActions, result, "voice-coach", R.string.stage_voice_coach,
          R.drawable.kanta_stage_action_mic,
          () -> presentAccessory(KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT));
      addStageControl(practiceActions, result, "pitch-settings", R.string.stage_pitch_settings,
          R.drawable.kanta_menu_gear, () -> {
            setStageControlsExpanded(result, false);
            showPitchSettings();
          });
    }
    return result;
  }

  private Button addStageControl(LinearLayout row, StageControlsPanel panel, String tag,
      int label, int icon, Runnable action) {
    Button control = stageIconButton(label, icon, panel.tagPrefix + ".control." + tag, action);
    control.setTextSize(12);
    control.setPaddingRelative(dp(5), dp(4), dp(5), dp(4));
    addStageControlCell(row, control);
    return control;
  }

  private void addStageControlCell(LinearLayout row, Button control) {
    control.setMinimumWidth(0);
    control.setMinWidth(0);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
    params.setMargins(dp(2), dp(2), dp(2), dp(2));
    row.addView(control, params);
  }

  private void bindStageControls(StageControlsPanel panel, Button anchor) {
    panel.anchor = anchor;
    anchor.setContentDescription(getString(R.string.stage_controls_expand));
    anchor.setOnClickListener(v -> setStageControlsExpanded(panel, !controlsOpen(panel)));
  }

  private boolean controlsOpen(StageControlsPanel panel) {
    return panel != null && panel.getVisibility() == View.VISIBLE;
  }

  private void setStageControlsExpanded(StageControlsPanel panel, boolean expanded) {
    if (panel == null || controlsOpen(panel) == expanded) return;
    panel.setVisibility(expanded ? View.VISIBLE : View.GONE);
    panel.anchor.setSelected(expanded);
    panel.anchor.setContentDescription(getString(expanded ? R.string.stage_controls_collapse
        : R.string.stage_controls_expand));
    if (expanded) {
      panel.scrollTo(0, 0);
      refreshStageControls(panel);
    }
    // The portrait tray is a sibling of the stage: pin the stage to its current size so the
    // expanded tray pushes the lower utility buttons, never the stage itself.
    if (panel == embeddedControls && !isLandscape()) pinStageForControls(expanded);
    // The open tray owns the pane: drop the keypad so only the search,
    // transport and the tray contents remain.
    if (panel == embeddedControls && homeScreen != null) homeScreen.setControlsOpen(expanded);
    if (panel == embeddedControls && workspaceBackCallback != null
        && (workspace == null || workspace.activeAccessory() == null))
      workspaceBackCallback.setEnabled(expanded || !navigationParents.isEmpty()
          || !"Home".equals(tab) || lowerUtilityAccessory != null);
  }

  /**
   * While the portrait Stage Controls tray is open, pin the Stage to its current height so the
   * tray pushes the lower utility buttons instead of shrinking the Stage. Restores the weighted
   * split when the tray collapses.
   */
  private void pinStageForControls(boolean pinned) {
    if (stagePane == null || !(stagePane.getParent() instanceof LinearLayout)) return;
    LinearLayout main = (LinearLayout) stagePane.getParent();
    ViewGroup.LayoutParams current = stagePane.getLayoutParams();
    if (!(current instanceof LinearLayout.LayoutParams)) return;
    LinearLayout.LayoutParams stageParams = (LinearLayout.LayoutParams) current;
    if (pinned) {
      int currentHeight = stagePane.getHeight();
      if (currentHeight > 0) {
        stageParams.height = currentHeight;
        stageParams.weight = 0f;
      }
      stagePane.setLayoutParams(stageParams);
    } else {
      stageParams.height = 0;
      stageParams.weight = 0.60f;
      stagePane.setLayoutParams(stageParams);
    }
    main.requestLayout();
  }

  private void closeInlineStageControls() {
    setStageControlsExpanded(embeddedControls, false);
    setStageControlsExpanded(fullscreenControls, false);
  }

  private void refreshStageControls(StageControlsPanel panel) {
    if (!controlsOpen(panel)) return;
    setStageControlState(panel.microphone, R.string.stage_mic, session.microphone.capturing());
    setStageControlState(panel.monitor, R.string.stage_monitor, session.monitor.audible());
    setStageControlState(panel.scoring, R.string.stage_scoring, session.scoringEnabled);
    setStageControlState(panel.pitchPractice, R.string.stage_pitch_practice,
        stagePresenter != null && stagePresenter.isPitchPracticeActive());
    setStageControlState(panel.voiceCoach, R.string.stage_voice_coach,
        stagePresenter != null && stagePresenter.isVoiceCoachActive());
    // Sync master music volume slider
    if (panel.intermissionVolume != null) {
      panel.intermissionVolume.setProgress(Math.round(session.volume * 100f));
      panel.intermissionVolumeLabel.setText(getString(R.string.controls_intermission_volume));
    }
    // Sync monitor / voice output level slider
    if (panel.monitorGain != null) {
      panel.monitorGain.setProgress(Math.round(session.monitor.gain() * 100f));
      panel.monitorGainLabel.setText(getString(R.string.controls_monitor_gain));
    }
    for (int slot = 0; slot < panel.pads.size(); slot++) {
      refreshPartyPadTrigger(panel.pads.get(slot), slot, false);
    }
  }

  private void setStageControlState(Button button, int label, boolean on) {
    if (button == null) return;
    String labelText = getString(label);
    // The On/Off state stays in the accessible name only: the visible label is the
    // control name plus its status dot, so the row never shows an On/Off caption.
    button.setContentDescription(getString(R.string.stage_control_state, labelText,
        getString(on ? R.string.stage_state_on : R.string.stage_state_off)));
    button.setSelected(on);

    float density = getResources().getDisplayMetrics().density;
    GradientDrawable normal = KantaTheme.backgroundDrawable(KantaTheme.SURFACE_ELEVATED, 14, 0xFF2B4776, 1, density);
    GradientDrawable pressed = KantaTheme.backgroundDrawable(KantaTheme.SURFACE, 14, KantaTheme.PRIMARY_CYAN, 2, density);
    GradientDrawable selected = KantaTheme.backgroundDrawable(KantaTheme.SURFACE_ELEVATED, 14, KantaTheme.PRIMARY_CYAN, 2, density);
    StateListDrawable states = new StateListDrawable();
    states.addState(new int[]{android.R.attr.state_pressed}, pressed);
    states.addState(new int[]{android.R.attr.state_selected}, selected);
    states.addState(new int[]{}, normal);
    button.setBackground(states);

    android.graphics.drawable.GradientDrawable dot = stageStatusDot(on);
    dot.setBounds(0, 0, dp(8), dp(8));
    SpannableString caption = new SpannableString(labelText + " \uFFFC");
    caption.setSpan(new android.text.style.ImageSpan(dot, android.text.style.DynamicDrawableSpan.ALIGN_BASELINE),
        caption.length() - 1, caption.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    button.setText(caption);
  }

  private void refreshStartup() {
    if (session.startupLibraryFailed) {
      if (startupDialog != null) {
        startupDialog.dismiss();
        startupDialog = null;
        constrainDialog(new AlertDialog.Builder(this).setMessage(session.message)
            .setPositiveButton(android.R.string.ok, null).create()).show();
      }
      return;
    }
    if (session.ready && session.startupAudioPrepared && session.stageReady) {
      if (startupDialog != null) startupDialog.dismiss();
      startupDialog = null;
      return;
    }
    if (startupDialog == null) {
      startupDialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
      startupDialog.setCancelable(false);
      attachStartupContent();
      startupDialog.show();
      startupDialog.getWindow().setLayout(-1, -1);
    }
    startupProgress.setProgress(!session.ready ? 0 : !session.startupAudioPrepared ? 1 : 2);
    startupStatus.setText(!session.ready ? R.string.startup_library
        : !session.startupAudioPrepared ? R.string.startup_audio : R.string.startup_stage);
  }

  /** Reads the live display orientation; dialog resource configurations can be stale. */
  private boolean isLandscape() {
    return getResources().getConfiguration().orientation
        == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
  }

  private void attachStartupContent() {
    LinearLayout content = column();
    content.setBackgroundColor(0xFF07051C);
    ImageView art = new ImageView(this);
    // Pick the composition from the live configuration instead of relying on the
    // drawable-land-nodpi qualifier: this dialog is created from attachWindow, whose
    // resource configuration can still describe the previous orientation.
    art.setImageResource(isLandscape()
        ? R.drawable.kanta_startup_art
        : R.drawable.kanta_startup_art);
    art.setScaleType(ImageView.ScaleType.CENTER_CROP);
    art.setContentDescription("KANTA Karaoke");
    content.addView(art, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout information = column();
    information.setPadding(dp(24), dp(8), dp(24), dp(20));
    startupStatus = text("", 16, Color.WHITE);
    startupStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    startupStatus.setGravity(Gravity.CENTER);
    information.addView(startupStatus);
    startupProgress = new KantaProgressBar(this);
    startupProgress.setTag("kanta.startup.progress");
    startupProgress.setContentDescription(getString(R.string.startup_progress));
    startupProgress.setProgress(1.0f);
    information.addView(startupProgress, new LinearLayout.LayoutParams(-1, dp(12)));
    content.addView(information, new LinearLayout.LayoutParams(-1, -2));
    startupDialog.setContentView(content);
    startStartupAnimation();
  }

  private void startStartupAnimation() {
    handler.removeCallbacks(startupAnimator);
    handler.post(startupAnimator);
  }

  private final Runnable startupAnimator = new Runnable() {
    int step = 0;
    @Override public void run() {
      if (startupDialog == null || !startupDialog.isShowing()) return;
      step = (step + 1) % 100;
      startupProgress.setProgress(step / 100.0f);
      if (!session.ready) {
        startupStatus.setText(R.string.startup_library);
      } else if (!session.startupAudioPrepared) {
        startupStatus.setText(R.string.startup_audio);
      } else if (!session.stageReady) {
        startupStatus.setText(R.string.startup_stage);
      } else {
        startupStatus.setText(R.string.startup_complete);
        startupProgress.setProgress(100);
        startupDialog.dismiss();
        startupDialog = null;
        return;
      }
      handler.postDelayed(this, 80);
    }
  };

  /** Practice stays in the Stage lane; other utility destinations keep their route. */
  private void presentAccessory(String accessoryId) {
    if (accessoryId == null) return;
    boolean practice = isPracticeAccessory(accessoryId);
    if (practice && !"Home".equals(tab)) selectMainMenu("Home");
    if (accessoryId.equals(lowerUtilityAccessory)) {
      dismissAccessory();
      return;
    }
    stopPractice();
    if (workspace != null && workspace.activeAccessory() != null) workspace.deactivateAccessory();
    if (KantaWorkspace.ACCESSORY_VISUALS.equals(accessoryId)) {
      visualsSelectedTab = KantaVisualsScreen.BACKGROUND;
    }
    lowerUtilityAccessory = accessoryId;
    if (practice) setStageControlsExpanded(embeddedControls, false);
    updatePracticeStageWeight();
    render();
  }

  private void stopPractice() {
    if (stagePresenter == null) return;
    if (KantaWorkspace.ACCESSORY_PITCH_GAME.equals(lowerUtilityAccessory))
      stagePresenter.hidePitchGame();
    else if (KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT.equals(lowerUtilityAccessory))
      stagePresenter.hideLearningAssistant();
  }

  /** Dismisses the active accessory, leaving the stage untouched. */
  private void dismissAccessory() {
    workspaceSearchGeneration++;
    stopPractice();
    lowerUtilityAccessory = null;
    updatePracticeStageWeight();
    if (workspace != null) workspace.deactivateAccessory();
    render();
  }

  /** Search accessory: a compact read of the library with reservation. */
  private void queueAccessory(LinearLayout target) {
    target.addView(text("Up Next \u00b7 " + session.queue.snapshot().size(), 18, ACCENT));
    List<ReservationQueue.Entry> entries = session.queue.snapshot();
    if (entries.isEmpty()) {
      target.addView(text("Reserve a song, then choose Play to begin.", 14, 0xFFAFB8D0));
      return;
    }
    int n = 0;
    for (ReservationQueue.Entry e : entries) {
      if (n >= queueLimit) break;
      final int position = n++;
      LinearLayout item = row();
      item.addView(
          text(
              (position + 1) + ". " + e.song.title + (e.singer.isEmpty() ? "" : " \u00b7 " + e.singer),
              15,
              Color.WHITE),
          new LinearLayout.LayoutParams(0, -2, 1));
      if (position > 0) item.addView(button("\u2191", () -> session.move(e.id, position - 1)));
      item.addView(button("Remove", () -> session.remove(e.id)));
      target.addView(item);
    }
  }

  private void openAndroidCompanion() {
    companionDialog = CompanionDialog.show(this, session);
  }

  private void openBrowserRemote() {
    browserRemoteDialog = BrowserCompanionDialog.show(this, session);
  }

  /** Copies a value to the clipboard without ever logging it. */
  private void copyToClipboard(String label, String value) {
    ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
        .setPrimaryClip(ClipData.newPlainText(label, value));
    Toast.makeText(this, label + " copied", Toast.LENGTH_SHORT).show();
  }

  /** Shows pitch settings dialog (sensitivity, target pitch). */
  private void showPitchSettings() {
    SettingsStore store = new SettingsStore(this);
    LinearLayout content = column();
    content.setPadding(dp(24), dp(16), dp(24), dp(16));

    TextView title = text("Pitch Settings", 20, ACCENT);
    title.setTypeface(null, android.graphics.Typeface.BOLD);
    title.setGravity(android.view.Gravity.CENTER);
    content.addView(title);
    content.addView(text("These settings change how practice reads your voice; they do not change the song. "
        + "Start with Normal sensitivity and a comfortable target note. Sing one steady note "
        + "about an arm's length from the microphone, then adjust one setting at a time. "
        + "The live meter shows your detected note, distance from the target, and accuracy.",
        14, KantaTheme.TEXT_SECONDARY));
    content.addView(text("Quick start", 16, Color.WHITE));
    content.addView(text("Beginner is more forgiving. Normal is recommended. Pro reacts more strictly "
        + "to small pitch differences once the meter feels stable.", 12, KantaTheme.TEXT_PERIWINKLE));

    // Sensitivity
    TextView sensLabel = text("How strict should feedback be?", 16, Color.WHITE);
    sensLabel.setPadding(0, dp(16), 0, dp(4));
    content.addView(sensLabel);

    TextView sensDesc = text("Higher = stricter pitch evaluation. Lower = more forgiving.", 12, 0xFFAFB8D0);
    content.addView(sensDesc);

    SeekBar sensSeek = ph.kanta.reborn.ui.KantaTheme.adjustmentSlider(this);
    sensSeek.setMax(200);
    float currentSens = store.getAssistantSensitivity();
    sensSeek.setProgress((int) ((currentSens - 0.1f) / 2.9f * 200));
    content.addView(sensSeek);

    TextView sensValue = text(String.format(java.util.Locale.ROOT, "%.2f", currentSens), 18, ACCENT);
    sensValue.setGravity(android.view.Gravity.CENTER);
    content.addView(sensValue);

    sensSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        if (fromUser) {
          float val = 0.1f + (progress / 200f) * 2.9f;
          sensValue.setText(String.format(java.util.Locale.getDefault(), "%.2f", val));
        }
      }
      @Override public void onStartTrackingTouch(SeekBar seekBar) {}
      @Override public void onStopTrackingTouch(SeekBar seekBar) {
        float val = 0.1f + (seekBar.getProgress() / 200f) * 2.9f;
        store.setAssistantSensitivity(val);
        sensValue.setText(String.format(java.util.Locale.getDefault(), "%.2f", val));
        Toast.makeText(MainActivity.this, "Sensitivity saved: " + String.format(java.util.Locale.getDefault(), "%.2f", val), Toast.LENGTH_SHORT).show();
      }
    });

    // Preset buttons
    LinearLayout presets = row();
    presets.setOrientation(LinearLayout.HORIZONTAL);
    presets.setPadding(0, dp(8), 0, dp(8));
    for (String preset : new String[] {"Beginner (0.5)", "Normal (1.0)", "Pro (2.0)"}) {
      String[] parts = preset.split(" \\(");
      float val = Float.parseFloat(parts[1].replace(")", ""));
      Button b = button(parts[0], () -> {
        store.setAssistantSensitivity(val);
        int prog = (int) ((val - 0.1f) / 2.9f * 200);
        sensSeek.setProgress(prog);
        sensValue.setText(String.format(java.util.Locale.getDefault(), "%.2f", val));
        Toast.makeText(MainActivity.this, "Sensitivity: " + String.format(java.util.Locale.getDefault(), "%.2f", val), Toast.LENGTH_SHORT).show();
      });
      b.setTextSize(12);
      presets.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }
    content.addView(presets);

    // Target Pitch
    TextView targetLabel = text("Which note should practice target?", 16, Color.WHITE);
    targetLabel.setPadding(0, dp(16), 0, dp(4));
    content.addView(targetLabel);

    TextView targetDesc = text("Choose a comfortable note for Pitch Practice. This is used when "
        + "practice starts without a song target; it does not transpose playback. Use Custom Hz "
        + "only when you know the frequency you want.", 12, KantaTheme.TEXT_PERIWINKLE);
    content.addView(targetDesc);

    final String[] notes = {"C4", "C#4", "D4", "D#4", "E4", "F4", "F#4", "G4", "G#4", "A4", "A#4", "B4",
                            "C5", "C#5", "D5", "D#5", "E5", "F5", "F#5", "G5", "G#5", "A5", "A#5", "B5"};
    final float[] noteHz = {261.63f, 277.18f, 293.66f, 311.13f, 329.63f, 349.23f, 369.99f, 392.00f, 415.30f, 440.00f, 466.16f, 493.88f,
                            523.25f, 554.37f, 587.33f, 622.25f, 659.25f, 698.46f, 739.99f, 783.99f, 830.61f, 880.00f, 932.33f, 987.77f};

    String currentName = store.getPitchTargetName();
    int currentIdx = 9;
    for (int i = 0; i < notes.length; i++) {
      if (notes[i].equals(currentName)) { currentIdx = i; break; }
    }

    Spinner noteSpinner = new Spinner(this);
    ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, notes);
    noteSpinner.setAdapter(adapter);
    noteSpinner.setSelection(currentIdx);
    content.addView(noteSpinner);

    noteSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
      @Override
      public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        store.setPitchTargetHz(noteHz[position]);
        store.setPitchTargetName(notes[position]);
        Toast.makeText(MainActivity.this, "Target pitch: " + notes[position] + " (" + String.format(java.util.Locale.getDefault(), "%.1f", noteHz[position]) + " Hz)", Toast.LENGTH_SHORT).show();
      }
      @Override
      public void onNothingSelected(AdapterView<?> parent) {}
    });

    // Manual Hz input
    LinearLayout hzRow = row();
    hzRow.setOrientation(LinearLayout.HORIZONTAL);
    hzRow.setPadding(0, dp(8), 0, dp(8));
    TextView hzLabel = text("Custom Hz:", 14, Color.WHITE);
    EditText hzInput = new EditText(this);
    hzInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    hzInput.setHint("e.g. 440.0");
    hzInput.setTextColor(Color.WHITE);
    hzInput.setHintTextColor(0xFF888888);
    hzInput.setText(String.format(java.util.Locale.ROOT, "%.1f", store.getPitchTargetHz()));
    hzRow.addView(hzLabel, new LinearLayout.LayoutParams(dp(100), -2));
    hzRow.addView(hzInput, new LinearLayout.LayoutParams(0, -2, 1));
    content.addView(hzRow);

    Button applyHz = button("Apply Custom Hz", () -> {
      try {
        float hz = Float.parseFloat(hzInput.getText().toString());
        if (hz > 20 && hz < 2000) {
          store.setPitchTargetHz(hz);
          store.setPitchTargetName("Custom");
          Toast.makeText(MainActivity.this, "Target pitch: " + String.format(java.util.Locale.getDefault(), "%.1f", hz) + " Hz", Toast.LENGTH_SHORT).show();
        } else {
          Toast.makeText(MainActivity.this, "Please enter 20-2000 Hz", Toast.LENGTH_SHORT).show();
        }
      } catch (NumberFormatException e) {
        Toast.makeText(MainActivity.this, "Invalid number", Toast.LENGTH_SHORT).show();
      }
    });
    content.addView(applyHz);

    ScrollView scroll = new ScrollView(this);
    scroll.addView(content);

    constrainDialog(new AlertDialog.Builder(this)
        .setView(scroll)
        .setPositiveButton("Close", null)
        .show());
  }

  private boolean usesMenuSurface() {
    if (lowerUtilityAccessory != null) return false;
    switch (tab) {
      case "Imports":
      case "More":
      case "Presets":
      case "Control":
      case MENU_INTERMISSION:
      case MENU_PARTY_PADS:
      case MENU_STAGE_VISUAL:
      case MENU_VOICE_SCORING:
      case PDF_SONGBOOKS:
      case MENU_LEGAL:
      case MENU_HELP:
        return true;
      default:
        return false;
    }
  }

  private void refreshLowerUtilityState() {
    if (nowPlaying == null || playButton == null || nextButton == null) return;
    nowPlaying.setText(
        session.current == null
            ? "Ready for your next song"
            : session.current.title + (session.singer.isEmpty() ? "" : " · " + session.singer));
    playButton.setText(session.playing ? "Pause" : "Play");
    playButton.setEnabled(!isBrowserActive() && session.ready && !session.loading);
    nextButton.setEnabled(!isBrowserActive() && session.ready && !session.loading);
  }

  private static boolean isPracticeAccessory(String accessory) {
    return KantaWorkspace.ACCESSORY_PITCH_GAME.equals(accessory)
        || KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT.equals(accessory);
  }

  private void updatePracticeStageWeight() {
    if (stagePane == null || isLandscape()) return;
    LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) stagePane.getLayoutParams();
    if (params == null) return;
    float weight = .60f;
    if (params.weight != weight) {
      params.weight = weight;
      stagePane.setLayoutParams(params);
    }
  }

  /** Mount the single live feedback lane inside the Stage, below the lyrics viewport. */
  private void renderStagePractice() {
    if (stagePracticeHost == null || stagePresenter == null) return;
    stagePracticeHost.removeAllViews();
    if (!isPracticeAccessory(lowerUtilityAccessory)) {
      stagePracticeHost.setVisibility(View.GONE);
      renderedPracticeAccessory = null;
      return;
    }
    renderedPracticeAccessory = lowerUtilityAccessory;
    boolean pitch = KantaWorkspace.ACCESSORY_PITCH_GAME.equals(lowerUtilityAccessory);
    // Presenting the accessory IS the enable step; there is no separate start control.
    startMicrophoneWithPermission();
    if (pitch) {
      ph.kanta.reborn.stage.PitchGameOverlay overlay = stagePresenter.detachPitchGameOverlay();
      overlay.showPanel();
      overlay.bindGuide(pitchGuideSource());
      overlay.enable();
      stagePracticeHost.addView(overlay,
          new LinearLayout.LayoutParams(-1, dp(isLandscape() ? 54 : 64)));
    } else {
      ph.kanta.reborn.stage.LearningAssistantOverlay overlay =
          stagePresenter.detachLearningAssistantOverlay();
      overlay.showPanel();
      overlay.enable();
      stagePracticeHost.addView(overlay,
          new LinearLayout.LayoutParams(-1, dp(isLandscape() ? 42 : 48)));
    }
    stagePracticeHost.setVisibility(View.VISIBLE);
    View upNext = stagePresenter.findViewWithTag("kanta.stage.up-next");
    if (upNext != null) updateStagePracticeInsets(upNext);
  }

  /** Read-only view of the authoritative playback and pitch state for the pitch guide. */
  private ph.kanta.reborn.stage.PitchGuideView.Source pitchGuideSource() {
    return new ph.kanta.reborn.stage.PitchGuideView.Source() {
      @Override public long positionMs() {
        return session.current == null ? -1 : session.position();
      }

      @Override public ph.kanta.reborn.core.MelodyTarget melody() {
        return session.melodyGuideTarget();
      }

      @Override public int keyOffset() { return session.keyOffset(); }

      @Override public float sungPitchHz() { return session.currentPitchHz(); }

      @Override public boolean playing() { return session.playing && !session.loading; }
    };
  }

  /**
   * Keeps the practice lane above the Up Next ticker so its text is never covered, and
   * lets the Stage stay visible behind the translucent lane.
   */
  private void updateStagePracticeInsets(View upNext) {
    if (stagePracticeHost == null || upNext == null) return;
    if (!(stagePracticeHost.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
    FrameLayout.LayoutParams params =
        (FrameLayout.LayoutParams) stagePracticeHost.getLayoutParams();
    int gap = dp(10);
    int tickerHeight = upNext.getVisibility() == View.VISIBLE ? upNext.getMeasuredHeight() : 0;
    int margin = Math.max(dp(8), tickerHeight + gap);
    if (params.bottomMargin != margin) {
      params.bottomMargin = margin;
      stagePracticeHost.setLayoutParams(params);
    }
  }

  /** Lower utility strip remains separate from the live Stage. */
  private void renderLowerUtility() {
    nowPlaying = null;
    playButton = null;
    nextButton = null;
    if (lowerUtilityAccessory != null && !KantaWorkspace.ACCESSORY_VISUALS.equals(lowerUtilityAccessory)
        && !isPracticeAccessory(lowerUtilityAccessory)) {
      Button close = button("Close practice", this::dismissAccessory);
      close.setTag("kanta.practice.close");
      body.addView(close);
    }
    if (KantaWorkspace.ACCESSORY_QUEUE.equals(lowerUtilityAccessory)) {
      body.addView(text("Queue", 18, ACCENT));
      queueAccessory(body);
    } else if (KantaWorkspace.ACCESSORY_VISUALS.equals(lowerUtilityAccessory)) {
      visualsScreen();
    }
  }

  private void renderPanel() {
    nowPlayingScreen = null;
    String legacyTitle = legacyDestinationTitle();
    if (legacyTitle != null) {
      String tag = "kanta.legacy." + tab.toLowerCase(Locale.ROOT).replace(' ', '-') + ".back";
      body.addView(MenuSurface.header(this, legacyTitle, getString(R.string.menu_back), tag,
          this::navigateBack));
    }
    if (!"Home".equals(tab) && !isReferenceDestination(tab)) {
      if (usesMenuSurface()) {
        TextView status = MenuSurface.detail(this, session.message);
        status.setPadding(dp(18), 0, dp(18), dp(10));
        body.addView(status);
      } else {
        body.addView(text(session.message, 13, CYAN));
      }
    }

    switch (tab) {
      case "Home":
        homeDashboard();
        break;
      case "Imports":
        importsPage();
        break;
      case "More":
        moreGroup();
        break;
      case "Queue":
        queueScreen();
        break;
      case MENU_VOICE_SCORING:
        micVoiceScreen();
        break;
      case MENU_STAGE_VISUAL:
        visualsScreen();
        break;
      case "Now Playing":
        nowPlayingScreen();
        break;
      case "Presets":
        mySet();
        break;
      case PDF_SONGBOOKS:
        pdfSongbooks.mount(body, this::navigateBack, this::songbookExports);
        break;
      case MENU_INTERMISSION:
        loop();
        break;
      case MENU_PARTY_PADS:
        partyPadsPage();
        break;
      case MENU_LEGAL:
        libraryNoticesPage();
        break;
      case MENU_HELP:
        helpPage();
        break;
      default:
        control();
    }
  }

  private String legacyDestinationTitle() {
    switch (tab) {
      case "Presets": return getString(R.string.menu_presets);
      case "Control": return getString(R.string.menu_settings);
      case MENU_INTERMISSION: return getString(R.string.menu_intermission);
      case MENU_PARTY_PADS: return getString(R.string.intermission_pads_heading);
      case MENU_LEGAL: return getString(R.string.menu_legal);
      case MENU_HELP: return getString(R.string.menu_help);
      default: return null;
    }
  }


  private void openHomeAccessory(String accessoryId) {
    presentAccessory(accessoryId);
  }

  private boolean isGroupDestination(String destination) {
    return "More".equals(destination);
  }

  private boolean isReferenceDestination(String destination) {
    return "Imports".equals(destination)
        || "More".equals(destination)
        || "Queue".equals(destination)
        || MENU_VOICE_SCORING.equals(destination)
        || MENU_STAGE_VISUAL.equals(destination)
        || "Now Playing".equals(destination)
        || "Presets".equals(destination)
        || PDF_SONGBOOKS.equals(destination)
        || "Control".equals(destination)
        || MENU_INTERMISSION.equals(destination)
        || MENU_PARTY_PADS.equals(destination)
        || MENU_LEGAL.equals(destination)
        || MENU_HELP.equals(destination);
  }

  private void styleImportSource(Button button, String tag, int accent) {
    button.setTag(tag);
    button.setAllCaps(false);
    button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    button.setTextSize(15);
    button.setMinHeight(dp(58));
    button.setMinimumHeight(dp(58));
    button.setPaddingRelative(dp(14), dp(6), dp(14), dp(6));
    button.setCompoundDrawablePadding(dp(12));
    button.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(accent));
    button.setTextColor(Color.WHITE);
    button.setContentDescription(button.getText().toString().replace('\n', ' '));
    button.setBackground(KantaTheme.backgroundDrawable(KantaTheme.SURFACE_ELEVATED, 14,
        accent, 1, getResources().getDisplayMetrics().density));
  }

  private void importsPage() {
    NestedScrollView root = (NestedScrollView) getLayoutInflater().inflate(
        R.layout.view_imports_tab_redesigned, body, false);
    root.setTag("kanta.imports.page");
    LinearLayout actions = root.findViewById(R.id.importsContent);

    ConstraintLayout btnFolder = root.findViewById(R.id.btnImportFolder);
    btnFolder.setTag("kanta.imports.folder");
    btnFolder.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),
        IMPORT_SOURCE_FOLDER));
    btnFolder.setEnabled(session.canRemoveLibraryContent());

    ConstraintLayout btnFiles = root.findViewById(R.id.btnImportFiles);
    btnFiles.setTag("kanta.imports.files");
    btnFiles.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),
        IMPORT_SOURCE_FILES));
    btnFiles.setEnabled(session.canRemoveLibraryContent());

    ConstraintLayout btnShub = root.findViewById(R.id.btnImportShubIdx);
    btnShub.setTag("kanta.imports.shubidx");
    btnShub.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),
        IMPORT_SOURCE_SHUBIDX));
    btnShub.setEnabled(session.canRemoveLibraryContent());

    syncImportProgressPanel();
    importProgress.addTo(this, actions, ImportProgressPanel.FOLDER, this::cancelInlineImport);
    importProgress.addTo(this, actions, ImportProgressPanel.FILES, this::cancelInlineImport);
    importProgress.addTo(this, actions, ImportProgressPanel.SHUBIDX, this::cancelInlineImport);

    TextView sessionMsg = MenuSurface.detail(this, session.message);
    actions.addView(sessionMsg, 1);

    ConstraintLayout playlistsNav = root.findViewById(R.id.cardPlaylistsNav);
    LinearLayout playlists = MenuSurface.section(body, getString(R.string.playlists_title));
    Button createPlaylist = menuAction(getString(R.string.playlist_create),
        R.drawable.kanta_submenu_add_list, () -> namePlaylist(null));
    createPlaylist.setEnabled(session.ready);
    playlists.addView(createPlaylist);
    for (LibraryRepository.SavedSet set : session.savedSets) {
      playlists.addView(menuAction(playlistLabel(set), R.drawable.kanta_submenu_document,
          () -> showPlaylist(set)));
    }
    playlists.addView(menuAction("Save Up Next as a playlist", R.drawable.kanta_submenu_add_list, () -> nameSet(false)));
    playlists.addView(menuAction("Save played songs as Favorites", R.drawable.kanta_submenu_check, () -> nameSet(true)));

    playlistsNav.setOnClickListener(v -> {
      body.post(() -> {
        if (pageScroll != null) pageScroll.smoothScrollTo(0, playlists.getTop());
      });
    });

    ConstraintLayout albumTemplate = root.findViewById(R.id.cardLoadedAlbum);
    ((android.view.ViewGroup) albumTemplate.getParent()).removeView(albumTemplate);

    for (MusicSource source : session.musicSources()) {
      ConstraintLayout card = source.isActive
          ? albumTemplate : (ConstraintLayout) getLayoutInflater().inflate(
              R.layout.view_imports_tab_redesigned, actions, false).findViewById(R.id.cardLoadedAlbum);
      // For inactive sources, the card is attached to the temporary inflated container;
      // detach it so actions.addView() doesn't throw IllegalStateException.
      if (!source.isActive) {
        ((android.view.ViewGroup) card.getParent()).removeView(card);
      }
      
      card.setTag("kanta.imports.card." + source.id);
      TextView tvName = card.findViewById(R.id.tvLoadedAlbumName);
      tvName.setText(source.name);
      
      String type = source.sourceType == MusicSource.SourceType.DEFAULT ? "Default"
          : source.sourceType == MusicSource.SourceType.FOLDER ? "Folder" : "Individual";
      TextView tvMeta = card.findViewById(R.id.tvLoadedAlbumMeta);
      int trackCount = source.tracks.size();
      String trackWord = getResources().getQuantityString(
          R.plurals.imports_tracks_word, trackCount, trackCount);
      tvMeta.setText(getString(R.string.imports_album_meta, type, trackWord));

      TextView tvStatus = card.findViewById(R.id.tvAlbumLoadedStatus);
      tvStatus.setText(source.isActive ? getString(R.string.imports_loaded) : getString(R.string.imports_unloaded));

      Switch loaded = card.findViewById(R.id.switchAlbumLoaded);
      loaded.setTag("kanta.imports.loaded." + source.id);
      loaded.setChecked(source.isActive);
      loaded.setOnCheckedChangeListener((view, checked) -> {
        if (checked) session.activateMusicSource(source.id);
        else view.setChecked(true);
      });
      loaded.setEnabled(session.canRemoveLibraryContent());
      loaded.setTextColor(source.isActive ? CYAN : KantaTheme.TEXT_PRIMARY);

      View tracks = card.findViewById(R.id.btnShowAlbumTracks);
      tracks.setTag("kanta.imports.tracks." + source.id);
      TextView tracksLabel = card.findViewById(R.id.tvAlbumTracksLabel);
      tracksLabel.setText(expandedSources.contains(source.id) ? getString(R.string.imports_hide_tracks) : getString(R.string.imports_show_tracks));
      tracks.setOnClickListener(v -> {
        if (!expandedSources.remove(source.id)) expandedSources.add(source.id);
        render();
      });

      View songbook = card.findViewById(R.id.btnGenerateAlbumSongbook);
      songbook.setTag("kanta.imports.songbook." + source.id);
      songbook.setOnClickListener(v -> offerGenerateSongbook(source));
      songbook.setEnabled(session.ready && !source.tracks.isEmpty());

      View remove = card.findViewById(R.id.btnRemoveAlbum);
      remove.setTag("kanta.imports.remove." + source.id);
      remove.setOnClickListener(v -> {
        boolean isDefault = source.sourceType == MusicSource.SourceType.DEFAULT;
        StringBuilder removalMessage = new StringBuilder(isDefault
            ? "This removes every song in your Default Library from KANTA. "
            : "This removes all app copies in this album. ");
        removalMessage.append("Original files are kept.");
        if (source.isActive) removalMessage.append(session.musicSources().size() > 1
            ? " The next album is loaded instead."
            : " Your library will be empty until you import songs.");
        new AlertDialog.Builder(this).setTitle("Remove " + source.name + "?")
            .setMessage(removalMessage.toString())
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove", (dialog, which) -> session.deleteMusicSource(source.id)).show();
      });
      remove.setEnabled(session.canRemoveLibraryContent());

      card.setOnClickListener(v -> tracks.performClick());

      if (expandedSources.contains(source.id)) {
        LinearLayout trackList = card.findViewById(R.id.trackContainer);
        trackList.removeAllViews();
        if (source.tracks.isEmpty()) trackList.addView(MenuSurface.detail(this, "No tracks in this album."));
        for (Song track : source.tracks.subList(0, Math.min(source.tracks.size(), 100))) {
          LinearLayout line = row();
          line.addView(MenuSurface.detail(this,
              track.code + "  " + track.title + "  [" + session.songFormat(track) + "]"),
              new LinearLayout.LayoutParams(0, -2, 1));
          Button reserve = button(getString(R.string.stage_reserve),
              () -> {
                if (isBrowserActive()) {
                  Toast.makeText(this, "Close the browser to reserve songs.", Toast.LENGTH_SHORT).show();
                  return;
                }
                session.reserve(track, session.singer);
              });
          reserve.setTag("kanta.imports.reserve-track." + track.id);
          reserve.setEnabled(session.ready);
          line.addView(reserve);
          Button toSet = button("Playlist", () -> offerAddToPlaylist(track));
          toSet.setTag("kanta.imports.playlist-track." + track.id);
          toSet.setEnabled(session.ready);
          line.addView(toSet);
          Button remTrack = button("Remove", () -> new AlertDialog.Builder(this)
                .setTitle("Remove " + track.title + "?")
                .setMessage("This removes the song from KANTA. Your original file is never touched.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> session.deleteSong(track.id,
                    status -> Toast.makeText(this, status, Toast.LENGTH_LONG).show())).show());
          remTrack.setTag("kanta.imports.remove-track." + track.id);
          remTrack.setEnabled(session.canRemoveLibraryContent());
          line.addView(remTrack);
          trackList.addView(line);
        }
        if (source.tracks.size() > 100) {
            Button viewAll = menuAction("View all tracks", R.drawable.kanta_menu_music_list, () -> showSourceTracks(source));
            trackList.addView(viewAll);
        }
      }
      actions.addView(card);
    }
    body.addView(root);
  }

  private void showSourceTracks(MusicSource source) {
    String[] labels = new String[source.tracks.size()];
    for (int i = 0; i < labels.length; i++) {
      Song song = source.tracks.get(i);
      labels[i] = song.title + "  [" + session.songFormat(song) + "]";
    }
    new AlertDialog.Builder(this).setTitle(source.name)
        .setItems(labels, (dialog, which) -> {
          if (source.sourceType == MusicSource.SourceType.DEFAULT) return;
          Song song = source.tracks.get(which);
          new AlertDialog.Builder(this).setTitle("Remove " + song.title + "?")
              .setMessage("Original files are kept.").setNegativeButton("Cancel", null)
              .setPositiveButton("Remove", (confirmation, action) -> session.deleteSong(song.id,
                  status -> Toast.makeText(this, status, Toast.LENGTH_LONG).show())).show();
        }).setNegativeButton("Close", null).show();
  }

  private void selectMainMenu(String destination) {
    boolean inMenu = "More".equals(tab) || navigationParents.contains("More");
    if (!"More".equals(destination)) {
      if (inMenu) rememberMenuRoute();
      navigationParents.clear();
    } else if ("More".equals(destination)) {
      if (inMenu) {
        if (lowerUtilityAccessory != null) showPage(tab);
        return;
      }
      destination = menuDestination;
      navigationParents.clear();
      navigationParents.addAll(menuParents);
    }
    showPage(destination);
  }

  private void rememberMenuRoute() {
    menuDestination = tab;
    menuParents.clear();
    // If Menu was opened from a Stage shortcut, don't restore its old Stage parent.
    int menuRoot = navigationParents.indexOf("More");
    if (menuRoot >= 0) menuParents.addAll(navigationParents.subList(menuRoot, navigationParents.size()));
  }

  private void openStageSearch() {
    selectMainMenu("Home");
    if (homeScreen != null) {
      homeScreen.focusSongSearch();
      homeScreen.reopenSearchFromEditor();
      refreshStageEntry();
    }
  }

  private void openPage(String destination) {
    destination = resolvePageRoute(destination);
    if (!tab.equals(destination)) navigationParents.add(tab);
    showPage(destination);
  }

  private void navigateBack() {
    if (isPracticeAccessory(lowerUtilityAccessory)) {
      dismissAccessory();
    } else if (controlsOpen(embeddedControls)) {
      setStageControlsExpanded(embeddedControls, false);
    } else if (lowerUtilityAccessory != null
        || (workspace != null && workspace.activeAccessory() != null)) {
      dismissAccessory();
    } else if (PDF_SONGBOOKS.equals(tab) && pdfSongbooks.backToLibrary()) {
      return;
    } else if (!navigationParents.isEmpty()) {
      if ("More".equals(tab)) rememberMenuRoute();
      String parent = navigationParents.remove(navigationParents.size() - 1);
      showPage(parent.startsWith("deck:") ? parent.substring(5) : parent);
    } else if (!"Home".equals(tab)) {
      if ("More".equals(tab)) rememberMenuRoute();
      showPage("Home");
    }
  }

  /** Old page IDs are accepted for saved navigation and existing shortcuts. */
  private String resolvePageRoute(String destination) {
    if ("Scenic".equals(destination) || "Realm".equals(destination)) {
      visualsSelectedTab = KantaVisualsScreen.VIDEOS;
    }
    return canonicalPage(destination);
  }

  private static String canonicalPage(String destination) {
    switch (destination) {
      case "Scenic":
      case "Realm":
      case "Stage":
      case "Visuals": return MENU_STAGE_VISUAL;
      case "Sing":
      case "Performance":
      case "Experience": return "More";
      case "Voice":
      case "Scoring":
      case "Mic & Voice": return MENU_VOICE_SCORING;
      case "Loop": return MENU_INTERMISSION;
      default: return destination;
    }
  }

  private static void restorePageParents(String destination, List<String> saved, List<String> restored) {
    if (saved == null) return;
    for (String parent : saved) {
      String page = canonicalPage(parent.startsWith("deck:") ? parent.substring(5) : parent);
      if (restored.isEmpty() || !restored.get(restored.size() - 1).equals(page)) restored.add(page);
    }
    // v33 showed some destinations through an intermediary alias of that same page.
    if (!restored.isEmpty() && destination.equals(restored.get(restored.size() - 1))) {
      restored.remove(restored.size() - 1);
    }
  }

  private void showPage(String destination) {
    destination = resolvePageRoute(destination);
    boolean changed = !tab.equals(destination) || lowerUtilityAccessory != null;
    NestedScrollView outgoing = pageScroll;
    if (changed) setStageControlsExpanded(embeddedControls, false);
    if (changed && lowerUtilityAccessory == null && outgoing != null && !PDF_SONGBOOKS.equals(tab)) {
      pageScrollPositions.put(tab, outgoing.getScrollY());
    }
    stopPractice();
    lowerUtilityAccessory = null;
    updatePracticeStageWeight();
    if (workspace != null && workspace.activeAccessory() != null) workspace.deactivateAccessory();
    tab = destination;
    if (changed && outgoing != null) outgoing.scrollTo(0, 0);
    render();
    if (!changed) return;
    int generation = ++pageChangeGeneration;
    int restoredY = pageScrollPositions.getOrDefault(tab, 0);
    if (restoredY > 0 && body != null && pageScroll != null) {
      NestedScrollView scroll = pageScroll;
      LinearLayout pageBody = body;
      scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
        @Override public void onLayoutChange(View v, int l, int t, int r, int b,
            int oldL, int oldT, int oldR, int oldB) {
          scroll.removeOnLayoutChangeListener(this);
          if (generation == pageChangeGeneration && body == pageBody && lowerUtilityAccessory == null) {
            scroll.scrollTo(0, restoredY);
          }
        }
      });
    }
  }

  /** Now Playing is a utility projection below the persistent live stage. */
  private void nowPlayingScreen() {
    nowPlayingScreen=new ph.kanta.reborn.ui.KantaNowPlayingScreen(this,new ph.kanta.reborn.ui.KantaNowPlayingScreen.Listener(){
      @Override public void onBack(){navigateBack();}
      @Override public void onFullscreen(){fullscreen();}
      @Override public void onPlayPause(){ if (!isBrowserActive()) session.toggle(); }
      @Override public void onPrevious(){ if (!isBrowserActive()) session.restartCurrent(); }
      @Override public void onNext(){ if (!isBrowserActive()) session.next(); }
      @Override public void onShuffle(){}
      @Override public void onRepeat(){}
      @Override public void onKeyDown(){session.controls(session.volume,session.tempo,Math.max(-12,session.pitch-1));}
      @Override public void onKeyUp(){session.controls(session.volume,session.tempo,Math.min(12,session.pitch+1));}
      @Override public void onTempoDown(){session.controls(session.volume,Math.max(.5f,session.tempo-.05f),session.pitch);}
      @Override public void onTempoUp(){session.controls(session.volume,Math.min(2f,session.tempo+.05f),session.pitch);}
      @Override public void onFavorite(){}
      @Override public void onOverflow(){findOnlineLyrics();}
    });

    nowPlayingScreen.setTag("kanta.screen.now-playing");
    body.addView(nowPlayingScreen,new LinearLayout.LayoutParams(-1,-2));
    onlineLyricsButton = button("Find lyrics on LRCLIB", this::findOnlineLyrics);
    LinearLayout.LayoutParams lyricsActionParams = new LinearLayout.LayoutParams(-1, -2);
    lyricsActionParams.setMargins(0, dp(16), 0, dp(8));
    body.addView(onlineLyricsButton, lyricsActionParams);
    refreshNowPlayingScreen();
  }
  private void refreshNowPlayingScreen() {
    if(nowPlayingScreen==null||!"Now Playing".equals(tab))return;
    Song current=session.current;
    if (onlineLyricsButton != null) onlineLyricsButton.setEnabled(current != null && session.lyrics.isEmpty());
    // Truthful empty state: the headline stays the exact phrase the runtime check asserts,
    // and the only empty-state instruction is repeated once, under it.
    nowPlayingScreen.setSongInfo(current==null?"Nothing playing":current.title,
        current==null?"Reserve a song to begin":(session.singer.isEmpty()?current.artist:session.singer));
    long position=Math.max(0,session.position()),duration=Math.max(0,session.duration());
    nowPlayingScreen.setTimes(formatPlaybackTime(position),duration>0?formatPlaybackTime(duration):"—");
    nowPlayingScreen.setProgress(duration>0?Math.min(1f,position/(float)duration):0f);
    nowPlayingScreen.setPlaying(session.playing);
    nowPlayingScreen.setKey(session.effectivePitch());
    nowPlayingScreen.setTempo(session.effectiveTempo());
    nowPlayingScreen.setTransportCapabilities(!isBrowserActive() && session.queue.peek()!=null);
    for (String tag : new String[] {"kanta.transport.play-pause", "kanta.now-playing.fullscreen"}) {
      View control = nowPlayingScreen.findViewWithTag(tag);
      if (control != null) {
        control.setEnabled(!isBrowserActive());
        control.setAlpha(isBrowserActive() ? 0.45f : 1f);
      }
    }
    java.util.List<ph.kanta.reborn.core.MidiLyrics.Cue> cues=session.lyrics;
    if(current==null)nowPlayingScreen.setLyrics("","No song is playing","Reserve a song to begin","");
    else if(cues==null||cues.isEmpty())nowPlayingScreen.setLyrics("","No timed lyrics available","","");
    else {
      int active = ph.kanta.reborn.core.MidiLyrics.activeIndex(cues, position);
      if (active < 0) {
        String first = cues.get(0).line;
        String second = cues.size() > 1 ? cues.get(1).line : "";
        nowPlayingScreen.setLyrics("", "Get ready to sing…", first, second, 0);
      } else {
        String previous = active > 0 ? cues.get(active - 1).line : "";
        String line = cues.get(active).line;
        String next = active + 1 < cues.size() ? cues.get(active + 1).line : "";
        String following = active + 2 < cues.size() ? cues.get(active + 2).line : "";
        nowPlayingScreen.setLyrics(
            previous, line, next, following,
            ph.kanta.reborn.core.LyricWordAnimation.highlightedCharacters(cues.get(active), position));
      }
    }
  }
  private void findOnlineLyrics() {
    Song song = session.current;
    if (song == null || session.playbackIdentity == null) {
      Toast.makeText(this, "Play a song before finding lyrics.", Toast.LENGTH_LONG).show(); return;
    }
    if (!session.lyrics.isEmpty()) {
      Toast.makeText(this, "This song already has timed lyrics. They will not be replaced.", Toast.LENGTH_LONG).show(); return;
    }
    UUID identity = session.playbackIdentity;
    int dialogRequest = ++lyricDialogGeneration;
    LinearLayout fields = column();
    fields.setPadding(dp(20), dp(8), dp(20), dp(8));
    fields.addView(text("Search sends the title and artist below, plus your IP address and app identification, "
        + "to lrclib.net. No audio, singer names or library files are sent. Choose a matching version yourself. "
        + "Lyrics stay in memory for this playback; embedded lyrics are kept.", 14, Color.WHITE));
    EditText title = new EditText(this); title.setHint("Song title"); title.setText(song.title);
    title.setContentDescription("Song title for LRCLIB search"); fields.addView(title);
    EditText artist = new EditText(this); artist.setHint("Artist (optional)"); artist.setText(song.artist);
    artist.setContentDescription("Artist for LRCLIB search"); fields.addView(artist);
    constrainDialog(new AlertDialog.Builder(this).setTitle("Find lyrics on LRCLIB")
        .setView(fields).setNegativeButton("Cancel", null)
        .setPositiveButton("Search", (dialog, which) ->
          session.searchOnlineLyrics(identity, title.getText().toString(), artist.getText().toString(), results -> {
            if (isFinishing() || isDestroyed() || dialogRequest != lyricDialogGeneration
                || !getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return;
            if (results.isEmpty()) {
              Toast.makeText(this, session.message, Toast.LENGTH_LONG).show(); return;
            }
            long request = session.lyricLookupGeneration;
            String[] choices = new String[results.size()];
            for (int i = 0; i < results.size(); i++) {
              ph.kanta.reborn.lyrics.LrclibClient.Result match = results.get(i);
              choices[i] = match.title + " · " + match.artist + " · " + match.album
                  + " · " + formatPlaybackTime((long) (match.duration * 1000))
                  + (match.instrumental ? " · Instrumental" : match.timedCues.isEmpty()
                      ? " · Untimed" : " · Line-timed");
            }
            constrainDialog(new AlertDialog.Builder(this).setTitle("Choose the matching version · LRCLIB")
                .setItems(choices, (matches, index) -> {
                  if (!identity.equals(session.playbackIdentity) || request != session.lyricLookupGeneration) return;
                  ph.kanta.reborn.lyrics.LrclibClient.Result match = results.get(index);
                  if (session.applyOnlineLyrics(identity, request, match)) return;
                  if (!match.plainLyrics.isEmpty() && !match.instrumental) {
                    String plain = match.plainLyrics.length() > 65536
                        ? match.plainLyrics.substring(0, 65536) + "\n[Preview truncated]" : match.plainLyrics;
                    TextView lyrics = text(plain, 18, Color.WHITE);
                    lyrics.setTextIsSelectable(true);
                    ScrollView scroll = new ScrollView(this); scroll.setPadding(dp(20), dp(12), dp(20), dp(12));
                    scroll.addView(lyrics);
                    constrainDialog(new AlertDialog.Builder(this).setTitle("Untimed lyrics · LRCLIB")
                        .setView(scroll).setPositiveButton("Done", null).show());
                  } else Toast.makeText(this, "No usable lyrics in this version. Your song is unchanged.", Toast.LENGTH_LONG).show();
                }).setNegativeButton("Cancel", null).show());
          }))
        .show());
  }

  private String formatPlaybackTime(long ms){long seconds=Math.max(0,ms/1000);return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}

  /** Shared by Stage & Visual and the Stage shortcut. */
  private void visualsScreen() {
    boolean savedMediaActive = !camera.enabled();
    StageMediaSource activeVideo = savedMediaActive && "video".equals(session.stageKind()) ? session.stageVideo() : null;
    String activeScene = savedMediaActive && "scenic".equals(session.stageKind()) ? session.scenicName : null;
    KantaVisualsScreen screen = new KantaVisualsScreen(this, new KantaVisualsScreen.Listener() {
      @Override public void onBack() { navigateBack(); }
      @Override public void onTabSelected(int index) {
        if (visualsSelectedTab == index) return;
        visualsSelectedTab = index;
        if (pageScroll != null) pageScroll.scrollTo(0, 0);
        render();
      }
      @Override public void onBackgroundSelected(String id, int drawableResource) {
        if (!session.canChangeStageMedia()) return;
        camera.stop();
        if (drawableResource == 0) session.scene(id);
        else session.sceneResource(id, drawableResource);
      }
      @Override public void onVideoSelected(String id) {
        if (!session.canChangeStageMedia()) return;
        camera.stop();
        session.selectScenicClip(id);
      }
      @Override public void addControls(int index, LinearLayout target) {
        addStageVisualControls(index, target);
      }
      @Override public void onPreviewReady(MiniStagePreview preview) {
        visualsPreview = preview;
        refreshVisualsPreview();
      }
    }, visualsSelectedTab, activeScene, activeVideo == null ? null : activeVideo.getName(),
        session.canChangeStageMedia(), usesMenuSurface(),
        new int[] {KantaVisualsScreen.BACKGROUND, KantaVisualsScreen.VIDEOS}, true);
    screen.setTag("kanta.screen.visuals");
    body.addView(screen, new LinearLayout.LayoutParams(-1, -2));
  }

  private InterludeEditorWorkspace interludeWorkspace;

  /** Fixed Interlude-first editor: one preview, compact rail, one visible panel. */
  private void interludeEditorWorkspace() {
    if (editorHost == null) return;
    InterludeEditorWorkspace screen = new InterludeEditorWorkspace(this, interludeEditorPanel,
        new InterludeEditorWorkspace.Listener() {
          @Override public void onBack() { navigateBack(); }
          @Override public void onPanelSelected(String panel) {
            interludeEditorPanel = panel;
            if (interludeWorkspace != null) {
              interludeWorkspace.setPanel(panel, true);
            }
            // The Interlude editor's Lyrics panel edits the lyric sample, while
            // the other panels edit the interlude presentation itself.
            intermissionSelectedTab = InterludeEditorWorkspace.LYRICS.equals(panel)
                ? KantaVisualsScreen.LYRICS : KantaVisualsScreen.INTERLUDE;
            refreshVisualsPreview();
          }
          @Override public void buildPanel(String panel, LinearLayout target) {
            if (InterludeEditorWorkspace.LYRICS.equals(panel)) addLyricsVisualControls(target);
            else if (InterludeEditorWorkspace.MUSIC.equals(panel)) addInterludeMusicControls(target);
            else {
              // Theme presets anchor the Message panel (the former Type tab).
              if (InterludeEditorWorkspace.MESSAGE.equals(panel)) addThemePresetBar(target);
              addInterludeVisualControls(target, panel);
            }
          }
          @Override public void onPreviewReady(MiniStagePreview preview) {
            visualsPreview = preview;
            refreshVisualsPreview();
          }
          @Override public void onMediaAction(int action) {
            if (action == InterludeEditorWorkspace.ACTION_ADD_IMAGE) {
              startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                  .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), INTERLUDE_IMAGE);
            } else if (action == InterludeEditorWorkspace.ACTION_REMOVE_IMAGE) {
              session.clearInterludeImage();
              refreshInterludeWorkspaceMedia();
            } else if (action == InterludeEditorWorkspace.ACTION_ADD_VIDEO) {
              startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                  .addCategory(Intent.CATEGORY_OPENABLE).setType("video/*"), INTERLUDE_VIDEO);
            } else if (action == InterludeEditorWorkspace.ACTION_REMOVE_VIDEO) {
              session.setInterludeVideo(null);
              refreshInterludeWorkspaceMedia();
            }
          }
        });
    interludeWorkspace = screen;
    editorHost.addView(screen, new LinearLayout.LayoutParams(-1, -1));
    refreshInterludeWorkspaceMedia();
  }

  /** Keeps the pinned media slots in step with the session after adds and removals. */
  private void refreshInterludeWorkspaceMedia() {
    if (interludeWorkspace == null) return;
    interludeWorkspace.updateMediaSlots(
        session.interludeImage() != null ? "Custom image" : null,
        session.interludeVideoFile() != null ? "Custom video" : null);
  }

  private void addInterludeMusicControls(LinearLayout target) {
    addInterludeVisualControls(target, InterludeEditorWorkspace.MUSIC);
    target.addView(sectionHeader("Quick playback effects"));
    target.addView(effectPresetRow("REVERB", EFFECTS_REVERB_LABELS,
        effectSelection(session.reverbEffectMode(), session.reverbPreset()), i -> {
          session.setReverbPreset(i == 0 ? -1 : i - 1);
          render();
        }));
    target.addView(effectPresetRow("CHORUS", EFFECTS_CHORUS_LABELS,
        effectSelection(session.chorusEffectMode(), session.chorusPreset()), i -> {
          session.setChorusPreset(i == 0 ? -1 : i - 1);
          render();
        }));
    target.addView(sectionHeader(getString(R.string.intermission_music_heading)));
    intermissionState = text("", 15, ACCENT);
    intermissionState.setTag("kanta.intermissions.status");
    target.addView(intermissionState);
    refreshIntermissionState();
    Button guide = menuAction(getString(R.string.intermission_guide_button),
        R.drawable.kanta_submenu_lyrics, this::showIntermissionGuide);
    guide.setTag("kanta.intermissions.guide");
    target.addView(guide);
    target.addView(menuButton(getString(session.loopEnabled ? R.string.intermission_turn_off
        : R.string.intermission_turn_on), session::toggleIntermission));
    if (!session.loopSongId.isEmpty()) {
      target.addView(menuButton(getString(R.string.intermission_use_bundled), session::useBundledInterlude));
    }
    volumeControl(target, getString(R.string.intermission_music_volume), session.party.loopVolume,
        value -> session.partyVolumes(session.party.sfxVolume, value));
    Button add = menuAction(getString(R.string.intermission_add_music),
        R.drawable.kanta_submenu_add_list, () -> chooseMusic(true));
    add.setTag("kanta.intermissions.add");
    add.setEnabled(session.ready && session.canRemoveLibraryContent());
    target.addView(add);
    List<Song> tracks = new ArrayList<>();
    for (Song song : session.songs) if (!song.starter && SessionController.isAudio(song)) tracks.add(song);
    if (tracks.isEmpty()) {
      target.addView(text(getString(R.string.intermission_tracks_empty), 14, KantaTheme.TEXT_SECONDARY));
    } else {
      addCompactMediaList(target, "kanta.intermissions.tracks", tracks.size(), position -> {
        Song track = tracks.get(position);
        boolean active = track.id.equals(session.loopSongId);
        String format = track.fileName.endsWith(".wav") ? "WAV" : "MP3";
        View item = compactMediaRow(track.title, format, null, active,
            !active && session.canRemoveLibraryContent(), () -> session.chooseIntermission(track),
            session.canRemoveLibraryContent(), () -> {
              if (active || Arrays.asList(session.customPads).contains(track.id)) {
                showRemovalResult(getString(R.string.intermission_remove_blocked));
                return;
              }
              confirmImportedRemoval(getString(R.string.media_library_remove_confirm, track.title),
                  getString(R.string.library_controls_song_remove_details),
                  () -> session.deleteSong(track.id, this::showRemovalResult));
            });
        item.setTag("kanta.intermissions.track." + track.id);
        return item;
      });
    }
    // Party Pads moved in from the Menu hub: pads are between-song sounds, so
    // the Music panel is their home. The Stage Controls tray keeps the quick
    // triggers; this row opens the full pad management page.
    target.addView(MenuSurface.row(this, getString(R.string.intermission_pads_heading),
        getString(R.string.menu_party_pads_summary), R.drawable.kanta_menu_party_pads,
        "kanta.intermission.pads", () -> openPage(MENU_PARTY_PADS)));
  }

  /** Horizontal preset bar above the intermission editors: save current + chips. */
  private void addThemePresetBar() { addThemePresetBar(body); }

  private void addThemePresetBar(LinearLayout host) {
    HorizontalScrollView presetScroll = new HorizontalScrollView(this);
    presetScroll.setTag("kanta.themes.bar");
    presetScroll.setHorizontalScrollBarEnabled(false);
    presetScroll.setPaddingRelative(dp(8), dp(8), dp(8), 0);
    LinearLayout presetRow = new LinearLayout(this);
    presetRow.setOrientation(LinearLayout.HORIZONTAL);
    Button savePreset = KantaTheme.secondaryButton(this,
        getString(R.string.themes_save_current),
        button -> showSaveThemePresetDialog());
    savePreset.setTag("kanta.themes.save");
    savePreset.setAllCaps(false);
    savePreset.setTextSize(12);
    savePreset.setMinWidth(0);
    presetRow.addView(savePreset, themeChipParams());
    for (KantaThemePreset preset : session.themePresets()) {
      final KantaThemePreset picked = preset;
      Button chip = KantaTheme.secondaryButton(this, picked.name,
          button -> session.applyThemePreset(picked));
      chip.setTag("kanta.themes.preset." + picked.name);
      chip.setAllCaps(false);
      chip.setTextSize(12);
      chip.setMinWidth(0);
      if (!picked.builtin) {
        chip.setOnLongClickListener(v -> { showThemePresetMenu(picked); return true; });
      }
      presetRow.addView(chip, themeChipParams());
    }
    presetScroll.addView(presetRow);
    host.addView(presetScroll, new LinearLayout.LayoutParams(-1, -2));
  }

  private LinearLayout.LayoutParams themeChipParams() {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
    params.setMargins(dp(4), 0, dp(4), 0);
    return params;
  }

  private void showSaveThemePresetDialog() {
    EditText input = new EditText(this);
    input.setHint(R.string.themes_preset_name_hint);
    input.setSingleLine(true);
    AlertDialog dialog = constrainDialog(new AlertDialog.Builder(this)
        .setTitle(R.string.themes_save_current)
        .setView(input)
        .setPositiveButton(android.R.string.ok, (d, w) -> {
          String error = session.saveThemePreset(input.getText().toString());
          if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            d.cancel();
            return;
          }
          render();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .create());
    dialog.show();
  }

  private void showThemePresetMenu(KantaThemePreset preset) {
    new AlertDialog.Builder(this)
        .setTitle(preset.name)
        .setItems(new String[] {
            getString(R.string.themes_preset_rename),
            getString(R.string.themes_preset_overwrite),
            getString(R.string.themes_preset_delete) },
            (d, which) -> {
              if (which == 0) showRenameThemePresetDialog(preset);
              else if (which == 1) {
                String error = session.overwriteThemePreset(preset.name);
                if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                render();
              } else {
                String error = session.deleteThemePreset(preset.name);
                if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                render();
              }
            })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void showRenameThemePresetDialog(KantaThemePreset preset) {
    EditText input = new EditText(this);
    input.setText(preset.name);
    input.setSingleLine(true);
    AlertDialog dialog = constrainDialog(new AlertDialog.Builder(this)
        .setTitle(R.string.themes_preset_rename)
        .setView(input)
        .setPositiveButton(android.R.string.ok, (d, w) -> {
          String error = session.renameThemePreset(preset.name, input.getText().toString());
          if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            d.cancel();
            return;
          }
          render();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .create());
    dialog.show();
  }

  private void addStageVisualControls(int section, LinearLayout target) {
    if (section == KantaVisualsScreen.LYRICS) { addLyricsVisualControls(target); return; }
    if (section == KantaVisualsScreen.INTERLUDE) { addInterludeVisualControls(target); return; }
    boolean video = section == KantaVisualsScreen.VIDEOS;
    int icon = video ? R.drawable.kanta_submenu_video : R.drawable.kanta_submenu_photo;
    Switch shuffle = new Switch(this);
    shuffle.setTag(video ? "kanta.visuals.shuffle.videos" : "kanta.visuals.shuffle.photos");
    shuffle.setText(video ? R.string.media_library_shuffle_videos : R.string.media_library_shuffle_photos);
    shuffle.setTextColor(KantaTheme.TEXT_PRIMARY);
    shuffle.setMinHeight(dp(48));
    MenuSurface.setLeadingIcon(shuffle, R.drawable.kanta_submenu_shuffle);
    shuffle.setChecked(session.stageShuffleEnabled(video));
    shuffle.setOnCheckedChangeListener((button, checked) -> session.setStageShuffle(video, checked));
    target.addView(shuffle);
    target.addView(text(getString(video ? R.string.media_library_shuffle_videos_help
        : R.string.media_library_shuffle_photos_help), 14, KantaTheme.TEXT_SECONDARY));
    if (video) {
      target.addView(sectionHeader("Scenic library"));
      Button library = actionButton(getString(R.string.scenic_browse_library), icon, this::showScenicVideoLibrary);
      library.setEnabled(session.ready && session.scenicLibraryAvailable() && session.canChangeStageMedia());
      target.addView(library);
    }
    target.addView(sectionHeader(getString(video ? R.string.media_library_videos : R.string.media_library_photos)));
    Button importMedia = actionButton(getString(video ? R.string.media_library_import_videos
        : R.string.media_library_import_photos), R.drawable.kanta_submenu_folder_plus, () -> chooseStageMedia(video));
    importMedia.setTag(video ? "kanta.visuals.video-import" : "kanta.visuals.custom-import");
    importMedia.setEnabled(session.ready && session.canChangeStageMedia());
    target.addView(importMedia);
    target.addView(text(getString(video ? R.string.media_library_videos_help
        : R.string.media_library_photos_help), 14, KantaTheme.TEXT_SECONDARY));
    StageMediaStore.Selection selected = session.stageSelection;
    List<StageMediaStore.Entry> entries = new ArrayList<>();
    if (selected != null) {
      for (StageMediaStore.Entry entry : selected.imports) if (entry.video == video) entries.add(entry);
    }
    if (entries.isEmpty()) {
      target.addView(text(getString(video ? R.string.media_library_videos_empty
          : R.string.media_library_photos_empty), 14, KantaTheme.TEXT_SECONDARY));
    } else {
      StageMediaSource selectedFile = video ? session.stageVideo() : session.stagePhotoFile();
      StageMediaSource fallback = (video ? "video" : "photo").equals(session.stageKind())
          ? (video ? selected.video : selected.photo) : null;
      String key = video ? "kanta.visuals.imported.videos" : "kanta.visuals.imported.photos";
      addCompactMediaList(target, key, entries.size(), position -> {
        StageMediaStore.Entry entry = entries.get(position);
        boolean active = entry.file.equals(selectedFile);
        String type = getString(video ? R.string.media_library_video_details : R.string.media_library_photo_details);
        String title = entry.displayName.isEmpty()
            ? getString(video ? R.string.media_library_video : R.string.media_library_photo)
            : entry.displayName;
        ImageView thumbnail = new ImageView(this);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setImageResource(icon);
        thumbnail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        loadVisualThumbnail(entry, thumbnail);
        View item = compactMediaRow(title, type, thumbnail, active,
            session.canChangeStageMedia() && (!active || camera.enabled()), () -> {
              camera.stop();
              session.chooseStageImport(entry.file, video);
            }, session.canChangeStageMedia(), () -> {
              if (active || entry.file.equals(fallback)) {
                showRemovalResult(getString(R.string.media_library_visual_remove_blocked));
                return;
              }
              confirmImportedRemoval(getString(R.string.media_library_remove_confirm, title),
                  getString(R.string.media_library_original_safe),
                  () -> session.removeStageImport(entry.file, video, this::showRemovalResult));
            });
        item.setTag((video ? "kanta.visuals.imported.video." : "kanta.visuals.imported.photo.")
            + entry.file.getName());
        return item;
      });
    }
    if (!video) {
      target.addView(sectionHeader(getString(R.string.stage_readability_heading)));
      TextView dimLabel = text(getString(R.string.stage_dim_value,
          session.stageDimAlpha()), 15, KantaTheme.TEXT_PRIMARY);
      dimLabel.setTag("kanta.visuals.dim");
      SeekBar dimSeek = new SeekBar(this);
      dimSeek.setTag("kanta.visuals.dim.slider");
      dimSeek.setMax(85);
      dimSeek.setProgress(session.stageDimAlpha());
      dimSeek.setOnSeekBarChangeListener(seekListener(v -> {
        session.setStageDimAlpha(v);
        dimLabel.setText(getString(R.string.stage_dim_value, v));
      }));
      target.addView(dimLabel);
      target.addView(dimSeek);
      TextView blurLabel = text(getString(R.string.stage_blur_value,
          session.stageBlurDp()), 15, KantaTheme.TEXT_PRIMARY);
      blurLabel.setTag("kanta.visuals.blur");
      SeekBar blurSeek = new SeekBar(this);
      blurSeek.setTag("kanta.visuals.blur.slider");
      blurSeek.setMax(20);
      blurSeek.setProgress(session.stageBlurDp());
      blurSeek.setOnSeekBarChangeListener(seekListener(v -> {
        session.setStageBlurDp(v);
        blurLabel.setText(getString(R.string.stage_blur_value, v));
      }));
      target.addView(blurLabel);
      target.addView(blurSeek);
      boolean canSlideshow = entries.size() >= 2;
      Switch slideshow = new Switch(this);
      slideshow.setTag("kanta.visuals.slideshow");
      slideshow.setText(R.string.stage_slideshow);
      slideshow.setTextColor(KantaTheme.TEXT_PRIMARY);
      slideshow.setMinHeight(dp(48));
      MenuSurface.setLeadingIcon(slideshow, R.drawable.kanta_submenu_photo);
      slideshow.setEnabled(canSlideshow);
      slideshow.setChecked(canSlideshow && session.stageSlideshow());
      slideshow.setOnCheckedChangeListener((button, checked) -> session.setStageSlideshow(checked));
      target.addView(slideshow);
      target.addView(text(getString(R.string.stage_slideshow_help), 14, KantaTheme.TEXT_SECONDARY));
      if (canSlideshow && session.stageSlideshow()) {
        int seconds = session.slideshowIntervalSec();
        target.addView(sectionHeader(getString(R.string.stage_slideshow_interval)));
        target.addView(pillGroup("kanta.visuals.slideshow.interval",
            new String[] { "5s", "10s", "20s" },
            seconds == 5 ? 0 : seconds == 20 ? 2 : 1,
            index -> session.setSlideshowIntervalSec(new int[] { 5, 10, 20 }[index])));
      }
    }
    if (session.importing) {
      target.addView(actionButton("Cancel import", R.drawable.kanta_submenu_cancel, session::cancelImports));
    }
    if (video || session.importing || !session.message.isEmpty()) {
      target.addView(text(session.message, 14, KantaTheme.TEXT_SECONDARY));
    }
  }

  private void addLyricsVisualControls(LinearLayout target) {
    target.addView(sectionHeader(getString(R.string.visuals_tab_lyrics)));
    target.addView(text(getString(R.string.visuals_lyrics_intro), 14, KantaTheme.TEXT_SECONDARY));
    target.addView(sectionHeader(getString(R.string.lyrics_active_color)));
    addColorSwatches(target, "kanta.lyrics.color", session.lyricActiveColor(), color -> {
      session.setLyricActiveColor(color);
      refreshVisualsPreview();
    });
    target.addView(text(getString(R.string.lyrics_upcoming_dim), 15, KantaTheme.TEXT_PRIMARY));
    SeekBar dim = new SeekBar(this);
    dim.setTag("kanta.lyrics.upcoming.dim");
    dim.setMax(80);
    dim.setProgress(Math.round((session.lyricUpcomingOpacity() - 0.2f) * 100));
    // Chunky 18dp track with a 30dp thumb on a 56dp target: the default thin
    // slider is hard to find and drag on the stage.
    dim.setProgressDrawable(getDrawable(R.drawable.kanta_chunky_slider_track));
    dim.setThumb(getDrawable(R.drawable.kanta_chunky_slider_thumb));
    dim.setMinimumHeight(dp(56));
    dim.setOnSeekBarChangeListener(seekListener(value -> {
      session.setLyricUpcomingOpacity(0.2f + value / 100f);
      refreshVisualsPreview();
    }));
    target.addView(dim);
    // Free slider, 20%..200% in 5% steps, with a live value label; the mini
    // stage preview follows every drag.
    target.addView(text(getString(R.string.lyrics_size), 15, KantaTheme.TEXT_PRIMARY));
    TextView sizeLabel = text(getString(R.string.lyrics_size_value,
        Math.round(session.lyricScale * 100)), 15, KantaTheme.TEXT_PRIMARY);
    sizeLabel.setTag("kanta.lyrics.size.value");
    SeekBar size = new SeekBar(this);
    size.setTag("kanta.lyrics.size");
    size.setMax(36); // 20% + 5% per step -> 20%..200%
    size.setProgress(Math.max(0, Math.min(36,
        (Math.round(session.lyricScale * 100) - 20) / 5)));
    size.setProgressDrawable(getDrawable(R.drawable.kanta_chunky_slider_track));
    size.setThumb(getDrawable(R.drawable.kanta_chunky_slider_thumb));
    size.setMinimumHeight(dp(56));
    size.setOnSeekBarChangeListener(seekListener(value -> {
      int percent = 20 + 5 * value;
      sizeLabel.setText(getString(R.string.lyrics_size_value, percent));
      session.lyricSize(percent / 100f);
      refreshVisualsPreview();
    }));
    target.addView(size);


    // Auto-lyrics moved here from the old Settings page.
    SettingsStore lyricStore = new SettingsStore(this);
    Button[] autoLyrics = new Button[1];
    autoLyrics[0] = menuButton(getString(lyricStore.getAutoLyrics()
        ? R.string.auto_lyrics_disable : R.string.auto_lyrics_enable), () -> {
      lyricStore.setAutoLyrics(!lyricStore.getAutoLyrics());
      autoLyrics[0].setText(lyricStore.getAutoLyrics()
          ? R.string.auto_lyrics_disable : R.string.auto_lyrics_enable);
    });
    autoLyrics[0].setTag("kanta.settings.auto-lyrics");
    MenuSurface.setLeadingIcon(autoLyrics[0], R.drawable.kanta_submenu_lyrics);
    target.addView(autoLyrics[0]);
    target.addView(MenuSurface.detail(this, getString(R.string.auto_lyrics_details)));

    target.addView(sectionHeader(getString(R.string.visuals_lyrics_font)));
    addLyricsFontChips(target);
    visualsFontLabel = text(getString(R.string.visuals_lyrics_font_value,
        getString(R.string.visuals_lyrics_font), currentLyricsFontName()), 15, KantaTheme.TEXT_PRIMARY);
    visualsFontLabel.setTag("kanta.visuals.lyrics.font");
    visualsFontLabel.setMinHeight(dp(48));
    target.addView(visualsFontLabel);

    target.addView(sectionHeader(getString(R.string.lyrics_styling_heading)));
    target.addView(styleToggle("kanta.lyrics.allcaps", getString(R.string.lyrics_all_caps),
        session.lyricAllCaps(), (button, checked) -> {
          session.setLyricAllCaps(checked);
          refreshVisualsPreview();
        }));
    target.addView(styleToggle("kanta.lyrics.bold", getString(R.string.lyrics_bold),
        session.lyricBold(), (button, checked) -> {
          session.setLyricBold(checked);
          refreshVisualsPreview();
        }));
    target.addView(text(getString(R.string.lyrics_outline), 15, KantaTheme.TEXT_PRIMARY));
    target.addView(pillGroup("kanta.lyrics.outline",
        new String[] {getString(R.string.lyrics_outline_none), getString(R.string.lyrics_outline_thin),
            getString(R.string.lyrics_outline_thick)},
        session.lyricOutline(), index -> {
          session.setLyricOutline(index);
          refreshVisualsPreview();
        }));

    target.addView(sectionHeader(getString(R.string.duet_focus_heading)));
    target.addView(pillGroup("kanta.lyrics.duetFocus",
        new String[] {getString(R.string.duet_focus_all), getString(R.string.duet_focus_s1),
            getString(R.string.duet_focus_s2)}, session.duetFocus().ordinal(), index -> {
          session.setDuetFocus(ph.kanta.reborn.core.DuetTag.Focus.values()[index]);
          refreshVisualsPreview();
        }));
    target.addView(sectionHeader(getString(R.string.lyrics_layout_heading)));
    target.addView(text(getString(R.string.lyrics_alignment), 15, KantaTheme.TEXT_PRIMARY));
    String alignment = session.lyricAlignment();
    target.addView(pillGroup("kanta.lyrics.alignment",
        new String[] {getString(R.string.lyrics_align_center), getString(R.string.lyrics_align_bottom),
            getString(R.string.lyrics_align_left), getString(R.string.lyrics_align_classic)},
        "classic".equals(alignment) ? 3 : "bottom".equals(alignment) ? 1
            : "left".equals(alignment) ? 2 : 0, index -> {
          session.setLyricAlignment(index == 0 ? "center" : index == 1 ? "bottom"
              : index == 2 ? "left" : "classic");
          refreshVisualsPreview();
        }));
    target.addView(sectionHeader(getString(R.string.lyrics_overlays_heading)));
    target.addView(styleToggle("kanta.lyrics.title", getString(R.string.lyrics_show_title),
        session.lyricShowTitle(), (button, checked) -> {
          session.setLyricShowTitle(checked);
          refreshVisualsPreview();
        }));
    target.addView(styleToggle("kanta.lyrics.watermark", getString(R.string.lyrics_show_watermark),
        session.lyricShowWatermark(), (button, checked) -> {
          session.setLyricShowWatermark(checked);
          refreshVisualsPreview();
        }));
    target.addView(styleToggle("kanta.lyrics.countdown", getString(R.string.lyrics_show_countdown),
        session.lyricShowCountdown(), (button, checked) -> {
          session.setLyricShowCountdown(checked);
          refreshVisualsPreview();
        }));

    Button reset = actionButton(getString(R.string.lyrics_reset), R.drawable.kanta_submenu_reset,
        () -> { session.resetLyricStyle(); render(); });
    reset.setTag("kanta.lyrics.reset");
    target.addView(reset);
  }

  /**
   * Default + custom import on top, then every bundled face in a two-column grid.
   * Each grid cell renders its own label in its own design, so the faces are
   * visually distinguishable when selecting.
   */
  private void addLyricsFontChips(LinearLayout target) {
    ph.kanta.reborn.font.FontStore fonts = ph.kanta.reborn.font.FontStore.getInstance(this);
    String saved = new SettingsStore(this).getLyricFont();
    HorizontalScrollView scroller = new HorizontalScrollView(this);
    scroller.setFillViewport(true);
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    lyricsFontChipRow = row;
    fontChip(row, "kanta.lyrics.font.default", getString(R.string.lyrics_font_default),
        null, saved, fonts);
    Button importChip = KantaTheme.secondaryButton(this, getString(R.string.lyrics_font_import),
        v -> chooseLyricFont());
    importChip.setTag("kanta.lyrics.font.import");
    importChip.setAllCaps(false);
    importChip.setTextSize(12);
    importChip.setMinWidth(0);
    importChip.setMinHeight(dp(44));
    importChip.setPadding(dp(10), dp(8), dp(10), dp(8));
    LinearLayout.LayoutParams importParams = new LinearLayout.LayoutParams(-2, -2);
    importParams.setMargins(dp(4), 0, dp(4), 0);
    row.addView(importChip, importParams);
    scroller.addView(row, new HorizontalScrollView.LayoutParams(-2, -2));
    target.addView(scroller, new LinearLayout.LayoutParams(-1, -2));
    fontGridChips.clear();
    LinearLayout grid = column();
    LinearLayout gridRow = null;
    for (ph.kanta.reborn.font.FontStore.FontEntry entry : fonts.bundledFonts()) {
      if (gridRow == null || gridRow.getChildCount() >= 2) {
        gridRow = row();
        grid.addView(gridRow);
      }
      Button chip = KantaTheme.secondaryButton(this, entry.name, v -> {
        fonts.select(entry.uri, ok -> {
          if (isFinishing() || isDestroyed()) return;
          if (!ok) Toast.makeText(this, "This font could not be loaded. Using the default font.",
              Toast.LENGTH_LONG).show();
          noteLyricsFontChanged();
        });
      });
      chip.setTag("kanta.lyrics.font.grid." + entry.uri.getLastPathSegment());
      chip.setAllCaps(false);
      chip.setTextSize(13);
      chip.setMinWidth(0);
      chip.setMinHeight(dp(48));
      chip.setGravity(Gravity.CENTER);
      if (entry.uri.toString().equals(saved)) {
        chip.setSelected(true);
        chip.setTextColor(KantaTheme.PRIMARY_CYAN);
      }
      // The cell's text is set in the face itself: each design demonstrates itself.
      fonts.preview(entry.uri, face -> {
        if (face != null) chip.setTypeface(face);
      });
      LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(0, -2, 1);
      cellParams.setMargins(dp(4), 0, dp(4), 0);
      gridRow.addView(chip, cellParams);
      fontGridChips.add(new java.util.AbstractMap.SimpleEntry<>(entry.uri.toString(), chip));
    }
    target.addView(grid, new LinearLayout.LayoutParams(-1, -2));
  }

  private void fontChip(LinearLayout row, String tag, String label, String fontId,
      String saved, ph.kanta.reborn.font.FontStore fonts) {
    Button chip = KantaTheme.secondaryButton(this, label, v -> {
      fonts.select(fontId == null ? null : Uri.parse(fontId), ok -> {
        if (isFinishing() || isDestroyed()) return;
        if (ok) {
          noteLyricsFontChanged();
        } else {
          Toast.makeText(this, "This font could not be loaded. Using the default font.",
              Toast.LENGTH_LONG).show();
          noteLyricsFontChanged();
        }
        if (row.isAttachedToWindow()) {
          restyleFontChips(row, new SettingsStore(this).getLyricFont());
        }
      });
    });
    chip.setTag(tag);
    chip.setAllCaps(false);
    chip.setTextSize(13);
    chip.setMinWidth(0);
    chip.setMinHeight(dp(44));
    chip.setPadding(dp(10), dp(8), dp(10), dp(8));
    if (fontId != null) {
      boolean selected = fontId.equals(saved);
      chip.setSelected(selected);
      if (selected) chip.setTextColor(KantaTheme.PRIMARY_CYAN);
      fonts.preview(Uri.parse(fontId), face -> {
        if (face != null) chip.setTypeface(face);
      });
    }
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
    params.setMargins(dp(4), 0, dp(4), 0);
    row.addView(chip, params);
  }

  private void restyleFontChips(LinearLayout row, String saved) {
    if (row.getChildCount() > 0) {
      Button defaultChip = (Button) row.getChildAt(0);
      boolean selected = saved.isEmpty();
      defaultChip.setSelected(selected);
      defaultChip.setTextColor(selected ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_PRIMARY);
    }
    for (java.util.Map.Entry<String, Button> cell : fontGridChips) {
      boolean selected = cell.getKey().equals(saved);
      cell.getValue().setSelected(selected);
      cell.getValue().setTextColor(selected ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_PRIMARY);
    }
  }

  private Switch styleToggle(String tag, String label, boolean checked,
      Switch.OnCheckedChangeListener change) {
    Switch toggle = new Switch(this);
    toggle.setTag(tag);
    toggle.setText(label);
    toggle.setTextColor(KantaTheme.TEXT_PRIMARY);
    toggle.setMinHeight(dp(48));
    toggle.setChecked(checked);
    toggle.setOnCheckedChangeListener(change);
    return toggle;
  }

  private LinearLayout pillGroup(String tagPrefix, String[] labels, int selected,
      java.util.function.IntConsumer onPick) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    for (int i = 0; i < labels.length; i++) {
      final int index = i;
      Button pill = KantaTheme.secondaryButton(this, labels[i], v -> {
        onPick.accept(index);
        restylePills(row, index);
      });
      pill.setTag(tagPrefix + "." + index);
      pill.setAllCaps(false);
      pill.setTextSize(12);
      pill.setMinWidth(0);
      pill.setMinimumWidth(0);
      // Several Interlude labels wrap to two lines. A fixed, shared height keeps
      // those pills aligned with single-line siblings instead of clipping at the row.
      pill.setMinHeight(dp(56));
      pill.setMinimumHeight(dp(56));
      pill.setGravity(Gravity.CENTER);
      pill.setMaxLines(2);
      pill.setEllipsize(null);
      pill.setPadding(dp(6), dp(4), dp(6), dp(4));
      pill.setSelected(index == selected);
      if (index == selected) pill.setTextColor(KantaTheme.PRIMARY_CYAN);
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
      params.setMargins(dp(3), 0, dp(3), 0);
      row.addView(pill, params);
    }
    return row;
  }

  private void restylePills(LinearLayout row, int selected) {
    for (int i = 0; i < row.getChildCount(); i++) {
      Button pill = (Button) row.getChildAt(i);
      pill.setSelected(i == selected);
      pill.setTextColor(i == selected ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_PRIMARY);
    }
  }

  private static final String[] STAGE_SWATCH_NAMES = {"yellow", "cyan", "neon", "pink", "white"};
  private static final int[] STAGE_SWATCH_COLORS = {0xFFFFEB3B, 0xFF00E5FF, 0xFF39FF14,
      0xFFFF3D8B, 0xFFFFFFFF};

  private void addColorSwatches(LinearLayout target, String tagPrefix, int stored,
      java.util.function.IntConsumer onPick) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    for (int i = 0; i < STAGE_SWATCH_COLORS.length; i++) {
      final int color = STAGE_SWATCH_COLORS[i];
      View swatch = new View(this);
      swatch.setTag(tagPrefix + "." + STAGE_SWATCH_NAMES[i]);
      swatch.setMinimumWidth(dp(30));
      swatch.setMinimumHeight(dp(30));
      boolean selected = stored == color;
      swatch.setBackground(KantaTheme.backgroundDrawable(color, 15,
          selected ? KantaTheme.PRIMARY_CYAN : KantaTheme.BORDER, selected ? 3 : 1,
          getResources().getDisplayMetrics().density));
      swatch.setContentDescription(STAGE_SWATCH_NAMES[i]);
      swatch.setOnClickListener(v -> {
        onPick.accept(color);
        restyleSwatches(row, color);
      });
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(30), 1f);
      params.setMargins(dp(4), dp(2), dp(4), dp(2));
      row.addView(swatch, params);
    }
    target.addView(row);
  }

  private void restyleSwatches(LinearLayout row, int selected) {
    for (int i = 0; i < row.getChildCount() && i < STAGE_SWATCH_COLORS.length; i++) {
      View swatch = row.getChildAt(i);
      boolean is = STAGE_SWATCH_COLORS[i] == selected;
      swatch.setBackground(KantaTheme.backgroundDrawable(STAGE_SWATCH_COLORS[i], 15,
          is ? KantaTheme.PRIMARY_CYAN : KantaTheme.BORDER, is ? 3 : 1,
          getResources().getDisplayMetrics().density));
    }
  }

  private SeekBar.OnSeekBarChangeListener seekListener(java.util.function.IntConsumer onChange) {
    return new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
        onChange.accept(value);
      }
      @Override public void onStartTrackingTouch(SeekBar bar) {
        draggingVisualsControl = true;
        draggingMenuSlider = true;
        draggingMenuSliderBar = bar;
      }
      @Override public void onStopTrackingTouch(SeekBar bar) {
        draggingVisualsControl = false;
        draggingMenuSlider = false;
        draggingMenuSliderBar = null;
        render();
      }
    };
  }

  private String currentLyricsFontName() {
    String saved = new SettingsStore(this).getLyricFont();
    if (saved.isEmpty()) return getString(R.string.visuals_lyrics_font_default);
    try {
      String segment = android.net.Uri.parse(saved).getLastPathSegment();
      return segment == null || segment.isEmpty() ? getString(R.string.visuals_lyrics_font_default) : segment;
    } catch (Exception unavailable) {
      return getString(R.string.visuals_lyrics_font_default);
    }
  }

  private void noteLyricsFontChanged() {
    if (visualsFontLabel != null) {
      visualsFontLabel.setText(getString(R.string.visuals_lyrics_font_value,
          getString(R.string.visuals_lyrics_font), currentLyricsFontName()));
    }
    if (lyricsFontChipRow != null && lyricsFontChipRow.isAttachedToWindow()) {
      restyleFontChips(lyricsFontChipRow, new SettingsStore(this).getLyricFont());
    }
    // Font selection lives in FontStore, outside the session publish flow: push the
    // new face to every live stage surface so the current view updates in place.
    if (stagePresenter != null) stagePresenter.fontChanged();
    if (fullscreenStage != null) fullscreenStage.fontChanged();
    if (externalStage != null) externalStage.fontChanged();
    refreshVisualsPreview();
  }

  /** Horizontal quick-message chips: 3 built-ins + custom (editable) + Add. */
  private void addQuickMessageChips(LinearLayout target, final EditText message) {
    // Two equal columns per row: a single horizontal row squeezes the last
    // chip into a sliver, its label wraps into many lines and the whole row
    // inflates into a dead gap above the next section.
    String[] builtIns = {getString(R.string.interlude_preset_ready),
        getString(R.string.interlude_preset_birthday), getString(R.string.interlude_preset_singer)};
    java.util.List<String> customs = parseQuickMessages(session.interludeQuickMessagesRaw());
    java.util.List<Button> chips = new java.util.ArrayList<>();
    for (int i = 0; i < builtIns.length; i++) {
      final String preset = builtIns[i];
      chips.add(quickMessageChip(preset, v -> {
        message.setText(preset);
        session.setInterludeText(preset);
        refreshVisualsPreview();
      }));
    }
    for (int i = 0; i < customs.size(); i++) {
      final int index = i;
      final String custom = customs.get(i);
      Button chip = quickMessageChip(custom, v -> {
        message.setText(custom);
        session.setInterludeText(custom);
        refreshVisualsPreview();
      });
      chip.setOnLongClickListener(view -> {
        new AlertDialog.Builder(this)
            .setTitle(custom)
            .setItems(new String[] {getString(R.string.interlude_message_rename),
                getString(R.string.interlude_message_delete)},
                (dialog, which) -> {
                  if (which == 0) promptQuickMessageEdit(index, customs, message);
                  else removeQuickMessage(index, customs);
                })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
        return true;
      });
      chips.add(chip);
    }
    Button add = quickMessageChip(getString(R.string.interlude_message_add),
        v -> promptQuickMessageAdd(customs, message));
    add.setTag("kanta.interlude.preset.add");
    // Three built-ins leave one free cell in the second row. Place Add there
    // rather than on a later row after any custom messages.
    chips.add(3, add);
    LinearLayout grid = column();
    for (int i = 0; i < chips.size(); i += 2) {
      LinearLayout line = row();
      line.setWeightSum(2);
      grid.addView(line, new LinearLayout.LayoutParams(-1, -2));
      for (int j = i; j < i + 2; j++) {
        if (j >= chips.size()) {
          View spacer = new View(this);
          line.addView(spacer, new LinearLayout.LayoutParams(0, -2, 1));
          continue;
        }
        Button chip = chips.get(j);
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
        cell.setMargins(dp(3), dp(3), dp(3), dp(3));
        line.addView(chip, cell);
      }
    }
    target.addView(grid);
    if (!customs.isEmpty()) {
      Button manage = KantaTheme.secondaryButton(this, "Manage saved messages", v -> manageQuickMessages(customs));
      manage.setTag("kanta.interlude.preset.manage");
      manage.setAllCaps(false);
      manage.setContentDescription("Rename or delete saved quick messages");
      target.addView(manage, new LinearLayout.LayoutParams(-1, -2));
    }
  }

  private void manageQuickMessages(final java.util.List<String> customs) {
    String[] labels = new String[customs.size()];
    for (int i = 0; i < customs.size(); i++) labels[i] = customs.get(i);
    new AlertDialog.Builder(this)
        .setTitle("Saved quick messages")
        .setItems(labels, (dialog, which) -> {
          final int index = which;
          new AlertDialog.Builder(this)
              .setTitle(customs.get(index))
              .setItems(new String[] {getString(R.string.interlude_message_rename),
                  getString(R.string.interlude_message_delete)}, (choice, action) -> {
                    if (action == 0) {
                      EditText input = new EditText(this);
                      input.setSingleLine(true);
                      input.setText(customs.get(index));
                      new AlertDialog.Builder(this).setTitle("Rename saved message")
                          .setView(input).setPositiveButton(android.R.string.ok, (d, w) -> {
                            String value = input.getText().toString().trim();
                            if (!value.isEmpty()) {
                              customs.set(index, value);
                              session.setInterludeQuickMessagesRaw(quickMessagesRaw(customs));
                              render();
                            }
                          }).setNegativeButton(android.R.string.cancel, null).show();
                    } else {
                      customs.remove(index);
                      session.setInterludeQuickMessagesRaw(quickMessagesRaw(customs));
                      render();
                    }
                  }).setNegativeButton(android.R.string.cancel, null).show();
        }).setNegativeButton(android.R.string.cancel, null).show();
  }

  private Button quickMessageChip(String label, android.view.View.OnClickListener click) {
    Button chip = KantaTheme.secondaryButton(this, label, click);
    chip.setTag("kanta.interlude.preset");
    chip.setAllCaps(false);
    chip.setTextSize(11);
    chip.setMinWidth(0);
    chip.setMinHeight(dp(44));
    chip.setPadding(dp(6), dp(8), dp(6), dp(8));
    // A saved message with many lines or a long run of characters must not
    // stretch the chip (and with it the whole Interlude page): one line, ellipsized.
    chip.setSingleLine(true);
    chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
    return chip;
  }

  private java.util.List<String> parseQuickMessages(String raw) {
    java.util.List<String> out = new java.util.ArrayList<>();
    try {
      org.json.JSONArray arr = new org.json.JSONArray(raw == null || raw.isEmpty() ? "[]" : raw);
      for (int i = 0; i < arr.length(); i++) {
        String entry = arr.getString(i).trim();
        // Empty saved entries used to render as giant invisible rows that
        // stretched the Interlude page.
        if (!entry.isEmpty()) out.add(entry);
      }
    } catch (Exception ignored) { }
    return out;
  }

  private String quickMessagesRaw(java.util.List<String> list) {
    org.json.JSONArray arr = new org.json.JSONArray();
    for (String s : list) { try { arr.put(s); } catch (Exception ignored) { } }
    return arr.toString();
  }

  private void promptQuickMessageAdd(final java.util.List<String> customs, final EditText message) {
    EditText input = new EditText(this);
    input.setHint(R.string.interlude_message_hint);
    input.setSingleLine(true);
    input.setMinHeight(dp(48));
    new AlertDialog.Builder(this)
        .setTitle(getString(R.string.interlude_message_add))
        .setView(input)
        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
          String value = input.getText().toString().trim();
          if (value.isEmpty()) return;
          customs.add(value);
          session.setInterludeQuickMessagesRaw(quickMessagesRaw(customs));
          message.setText(value);
          session.setInterludeText(value);
          render();
          refreshVisualsPreview();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void promptQuickMessageEdit(int index, final java.util.List<String> customs,
      final EditText message) {
    EditText input = new EditText(this);
    input.setText(customs.get(index));
    input.setSingleLine(true);
    input.setMinHeight(dp(48));
    new AlertDialog.Builder(this)
        .setTitle(getString(R.string.interlude_message_rename))
        .setView(input)
        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
          String value = input.getText().toString().trim();
          if (value.isEmpty()) return;
          customs.set(index, value);
          session.setInterludeQuickMessagesRaw(quickMessagesRaw(customs));
          render();
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void removeQuickMessage(int index, final java.util.List<String> customs) {
    customs.remove(index);
    session.setInterludeQuickMessagesRaw(quickMessagesRaw(customs));
    render();
  }

  private LinearLayout interludePanelTarget(LinearLayout root, String selected, String panel) {
    LinearLayout group = column();
    group.setTag("kanta.interlude.controls." + panel);
    if (selected == null || panel.equals(selected)) root.addView(group, new LinearLayout.LayoutParams(-1, -2));
    return group;
  }

  private void addInterludeVisualControls(LinearLayout target) {
    addInterludeVisualControls(target, null);
  }

  private void addInterludeVisualControls(LinearLayout root, String selectedPanel) {
    LinearLayout target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.MESSAGE);
    target.addView(sectionHeader(getString(R.string.interlude_heading)));
    target.addView(text(getString(R.string.interlude_intro), 14, KantaTheme.TEXT_SECONDARY));
    target.addView(text(getString(R.string.interlude_message), 15, KantaTheme.TEXT_PRIMARY));
    EditText message = new EditText(this);
    message.setTag("kanta.visuals.interlude.message");
    message.setOnFocusChangeListener((v, has) -> intermissionMessageFocused = has);
    message.setHint(R.string.interlude_message_hint);
    message.setMinLines(2);
    message.setSingleLine(false);
    message.setText(new SettingsStore(this).getInterludeText());
    message.setTextColor(KantaTheme.TEXT_PRIMARY);
    message.setHintTextColor(KantaTheme.TEXT_SECONDARY);
    message.setBackground(KantaTheme.backgroundDrawable(KantaTheme.SURFACE, 13, KantaTheme.BORDER, 1,
        getResources().getDisplayMetrics().density));
    message.setPadding(dp(12), dp(10), dp(12), dp(10));
    // Live: every keystroke lands in the session and repaints the stage preview.
    message.addTextChangedListener(new TextWatcher() {
      @Override public void afterTextChanged(Editable edited) {
        session.setInterludeText(edited.toString());
        refreshVisualsPreview();
      }
      @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
      @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
    });
    target.addView(message, new LinearLayout.LayoutParams(-1, -2));

    target.addView(text(getString(R.string.interlude_presets), 15, KantaTheme.TEXT_PRIMARY));
    addQuickMessageChips(target, message);

    // The former Media/Type tabs are folded into Message. Adding and removing
    // media stays with the pinned media slots above the panel; this block keeps
    // only what those slots cannot express: size, placement and message style.
    target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.MESSAGE);
    target.addView(sectionHeader("Image & video"));
    if (session.interludeImage() != null) {
      TextView imageSet = text(getString(R.string.visuals_interlude_image_set), 15, KantaTheme.TEXT_PRIMARY);
      imageSet.setTag("kanta.visuals.interlude.image");
      imageSet.setMinHeight(dp(48));
      target.addView(imageSet);
      target.addView(text(getString(R.string.interlude_image_size), 15, KantaTheme.TEXT_PRIMARY));
      SeekBar imageSize = new SeekBar(this);
      imageSize.setTag("kanta.visuals.interlude.image.scale");
      imageSize.setMax(100);
      imageSize.setProgress(Math.max(0, Math.min(100,
          Math.round((session.interludeImageScale() - 0.5f) * 100))));
      imageSize.setOnSeekBarChangeListener(seekListener(value -> {
        session.setInterludeImageScale(0.5f + value / 100f);
        refreshVisualsPreview();
      }));
      target.addView(imageSize);
      target.addView(text(getString(R.string.interlude_placement), 15, KantaTheme.TEXT_PRIMARY));
      String placement = session.interludeImagePlacement();
      target.addView(pillGroup("kanta.interlude.image.placement",
          new String[] {getString(R.string.interlude_placement_above),
              getString(R.string.interlude_placement_background),
              getString(R.string.interlude_placement_side)},
          "background".equals(placement) ? 1 : "side".equals(placement) ? 2 : 0, index -> {
            session.setInterludeImagePlacement(
                index == 1 ? "background" : index == 2 ? "side" : "above");
            refreshVisualsPreview();
          }));
    } else {
      target.addView(text(getString(R.string.interlude_image_summary), 14, KantaTheme.TEXT_SECONDARY));
    }

    if (session.interludeVideoFile() != null) {
      target.addView(text(getString(R.string.visuals_interlude_video_set), 15, KantaTheme.TEXT_PRIMARY));
    } else {
      target.addView(text(getString(R.string.interlude_video_summary), 14,
          KantaTheme.TEXT_SECONDARY));
    }

    target.addView(sectionHeader("Message style"));
    target.addView(text(getString(R.string.interlude_font), 15, KantaTheme.TEXT_PRIMARY));
    Button font = actionButton(getString(R.string.interlude_font_button),
        R.drawable.kanta_submenu_lyrics, () -> chooseLyricFont());
    font.setTag("kanta.visuals.interlude.font");
    target.addView(font);

    target.addView(sectionHeader(getString(R.string.interlude_color)));
    addColorSwatches(target, "kanta.interlude.color", session.interludeTextColor(), color -> {
      session.setInterludeTextColor(color);
      refreshVisualsPreview();
    });

    target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.MOTION);
    target.addView(sectionHeader("Message motion"));
    target.addView(text(getString(R.string.interlude_animation), 15, KantaTheme.TEXT_PRIMARY));
    String animation = session.interludeAnimation();
    target.addView(pillGroup("kanta.interlude.animation",
        new String[] {getString(R.string.interlude_anim_static),
            getString(R.string.interlude_anim_pulse), getString(R.string.interlude_anim_marquee)},
        "pulse".equals(animation) ? 1 : "marquee".equals(animation) ? 2 : 0, index -> {
          session.setInterludeAnimation(index == 0 ? "static" : index == 1 ? "pulse" : "marquee");
          refreshVisualsPreview();
        }));

    target.addView(text(getString(R.string.interlude_marquee_speed), 15, KantaTheme.TEXT_PRIMARY));
    target.addView(pillGroup("kanta.interlude.marquee.speed",
        new String[] {getString(R.string.interlude_speed_slow),
            getString(R.string.interlude_speed_normal),
            getString(R.string.interlude_speed_fast)},
        session.interludeMarqueeSpeed(), index -> {
          session.setInterludeMarqueeSpeed(index);
          refreshVisualsPreview();
        }));
    target.addView(text(getString(R.string.interlude_marquee_dir), 15, KantaTheme.TEXT_PRIMARY));
    target.addView(pillGroup("kanta.interlude.marquee.dir",
        new String[] {getString(R.string.interlude_dir_rtl),
            getString(R.string.interlude_dir_ltr)},
        "ltr".equals(session.interludeMarqueeDir()) ? 1 : 0, index -> {
          session.setInterludeMarqueeDir(index == 1 ? "ltr" : "rtl");
          refreshVisualsPreview();
        }));

    target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.MESSAGE);
    target.addView(text(getString(R.string.interlude_size), 15, KantaTheme.TEXT_PRIMARY));
    TextView sizeLabel = text(interludeSizeLabel(session.interludeTextSizeSp()), 15, KantaTheme.TEXT_PRIMARY);
    sizeLabel.setTag("kanta.visuals.interlude.size");
    target.addView(sizeLabel);
    SeekBar size = new SeekBar(this);
    size.setTag("kanta.visuals.interlude.size.slider");
    size.setMax(72);
    size.setProgress(Math.min(72, session.interludeTextSizeSp()));
    size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
        session.setInterludeTextSize(value);
        sizeLabel.setText(interludeSizeLabel(value));
        refreshVisualsPreview();
      }
      @Override public void onStartTrackingTouch(SeekBar bar) { }
      @Override public void onStopTrackingTouch(SeekBar bar) { }
    });
    target.addView(size);

    target.addView(styleToggle("kanta.interlude.glow", getString(R.string.interlude_glow),
        session.interludeGlow(), (button, checked) -> {
          session.setInterludeGlow(checked);
          refreshVisualsPreview();
        }));
    target.addView(text(getString(R.string.interlude_shadow), 15, KantaTheme.TEXT_PRIMARY));
    SeekBar shadow = new SeekBar(this);
    shadow.setTag("kanta.visuals.interlude.shadow");
    shadow.setMax(24);
    shadow.setProgress(Math.max(0, Math.min(24, session.interludeShadowDp())));
    shadow.setOnSeekBarChangeListener(seekListener(value -> {
      session.setInterludeShadowDp(value);
      refreshVisualsPreview();
    }));
    target.addView(shadow);
    target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.OVERLAYS);
    target.addView(sectionHeader(getString(R.string.lyrics_overlays_heading)));
    target.addView(styleToggle("kanta.interlude.up_next", getString(R.string.interlude_show_up_next),
        session.interludeShowUpNext(), (button, checked) -> {
          session.setInterludeShowUpNext(checked);
          refreshVisualsPreview();
        }));
    target.addView(styleToggle("kanta.interlude.visualizer",
        getString(R.string.interlude_show_visualizer),
        session.interludeShowVisualizer(), (button, checked) -> {
          session.setInterludeShowVisualizer(checked);
          refreshVisualsPreview();
        }));
    target.addView(styleToggle("kanta.interlude.watermark",
        getString(R.string.interlude_show_watermark),
        session.interludeShowWatermark(), (button, checked) -> {
          session.setInterludeShowWatermark(checked);
          refreshVisualsPreview();
        }));
    // Up Next banner style + queue count (Batch G)
    if (session.interludeShowUpNext()) {
      target.addView(sectionHeader(getString(R.string.upnext_style_heading)));
      String upStyle = session.interludeUpNextStyle();
      target.addView(pillGroup("kanta.interlude.upnext.style",
          new String[] { getString(R.string.upnext_style_ticker),
              getString(R.string.upnext_style_card), getString(R.string.upnext_style_badge) },
          "card".equals(upStyle) ? 1 : "badge".equals(upStyle) ? 2 : 0,
          index -> { session.setInterludeUpNextStyle(
              new String[] { "ticker", "card", "badge" }[index]); refreshVisualsPreview(); }));
      target.addView(styleToggle("kanta.interlude.upnext.count",
          getString(R.string.upnext_show_count), session.interludeUpNextCount(),
          (button, checked) -> { session.setInterludeUpNextCount(checked); refreshVisualsPreview(); }));
    }
    // Visualizer mode + sensitivity (Batch G)
    if (session.interludeShowVisualizer()) {
      target.addView(sectionHeader(getString(R.string.visualizer_style_heading)));
      String viz = session.interludeVisualizerMode();
      target.addView(pillGroup("kanta.interlude.visualizer.mode",
          new String[] { getString(R.string.visualizer_mode_bars),
              getString(R.string.visualizer_mode_ring), getString(R.string.visualizer_mode_wave) },
          "ring".equals(viz) ? 1 : "wave".equals(viz) ? 2 : 0,
          index -> { session.setInterludeVisualizerMode(
              new String[] { "bars", "ring", "wave" }[index]); refreshVisualsPreview(); }));
      TextView sensLabel = text(getString(R.string.visualizer_sensitivity_value,
          session.interludeVisualizerSensitivity()), 15, KantaTheme.TEXT_PRIMARY);
      sensLabel.setTag("kanta.interlude.visualizer.sens");
      SeekBar sensSeek = new SeekBar(this);
      sensSeek.setTag("kanta.interlude.visualizer.sens.slider");
      sensSeek.setMax(100);
      sensSeek.setProgress(session.interludeVisualizerSensitivity());
      sensSeek.setOnSeekBarChangeListener(seekListener(v -> {
        session.setInterludeVisualizerSensitivity(v);
        sensLabel.setText(getString(R.string.visualizer_sensitivity_value, v));
        refreshVisualsPreview();
      }));
      target.addView(sensLabel);
      target.addView(sensSeek);
    }
    // Ambient interlude audio (Batch G)
    target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.MUSIC);
    target.addView(sectionHeader(getString(R.string.party_audio_heading)));
    target.addView(styleToggle("kanta.interlude.bgm", getString(R.string.interlude_bgm),
        session.interludeBgmEnabled(), (button, checked) -> session.setInterludeBgm(checked)));
    target.addView(styleToggle("kanta.interlude.chime", getString(R.string.interlude_chime),
        session.interludeChimeEnabled(), (button, checked) -> session.setInterludeChime(checked)));
    target.addView(text(getString(R.string.interlude_bgm_help), 14, KantaTheme.TEXT_SECONDARY));

    // Interlude timer (G4): auto-start the next reserved song after a visible countdown.
    target = interludePanelTarget(root, selectedPanel, InterludeEditorWorkspace.MUSIC);
    target.addView(sectionHeader(getString(R.string.interlude_timer_heading)));
    int timerSeconds = session.interludeTimerSeconds();
    target.addView(pillGroup("kanta.interlude.timer",
        new String[] { getString(R.string.interlude_timer_off),
            getString(R.string.interlude_timer_5s), getString(R.string.interlude_timer_10s),
            getString(R.string.interlude_timer_15s), getString(R.string.interlude_timer_30s) },
        timerSeconds == 5 ? 1 : timerSeconds == 10 ? 2
            : timerSeconds == 15 ? 3 : timerSeconds == 30 ? 4 : 0,
        index -> session.setInterludeTimerSeconds(
            new int[] { 0, 5, 10, 15, 30 }[index])));
    target.addView(text(getString(R.string.interlude_timer_help), 14, KantaTheme.TEXT_SECONDARY));

    Button reset = actionButton(getString(R.string.visuals_interlude_reset),
        R.drawable.kanta_submenu_reset, () -> { session.resetInterlude(); render(); });
    reset.setTag("kanta.visuals.interlude.reset");
    target.addView(reset);
  }

  private String interludeSizeLabel(int sp) {
    return sp <= 0 ? getString(R.string.visuals_interlude_size_default)
        : getString(R.string.visuals_interlude_size_value, sp);
  }

  private void refreshVisualsPreview() {
    MiniStagePreview preview = visualsPreview;
    if (preview == null) return;
    Song song = session.currentSong();
    preview.setChip(song == null ? "" : ph.kanta.reborn.stage.StagePresenterImpl.songTitleHeader(song));
    // The Intermission page keeps its own editor tab selection.
    int tab = MENU_INTERMISSION.equals(this.tab) ? intermissionSelectedTab : visualsSelectedTab;
    ph.kanta.reborn.font.FontStore fonts = ph.kanta.reborn.font.FontStore.getInstance(this);
    if (tab == KantaVisualsScreen.INTERLUDE) {
      boolean hasImage = session.interludeImage() != null;
      boolean hasVideo = session.interludeVideoFile() != null;
      preview.setPlaceholder(hasImage ? "Interlude image preview" : hasVideo
          ? "Interlude video selected · live motion appears on Stage" : "Interlude preview");
      preview.setBackground(previewBackgroundBitmap(tab));
      preview.setInterlude(session.resolvedInterludeText(), session.interludeImage(), fonts.typeface(),
          session.interludeTextColor(), session.interludeAnimation(),
          session.interludeImageScale(), session.interludeImagePlacement(),
          session.interludeShowWatermark());
      return;
    }
    if (tab == KantaVisualsScreen.VIDEOS) {
      preview.setMode(MiniStagePreview.MODE_VIDEO);
      preview.setPlaceholder(getString(R.string.visuals_preview_video));
    } else if (tab == KantaVisualsScreen.LYRICS) {
      preview.setMode(MiniStagePreview.MODE_LYRICS);
      preview.setPlaceholder("Lyrics");
    } else {
      preview.setMode(MiniStagePreview.MODE_PHOTO);
      preview.setPlaceholder(getString(R.string.visuals_preview_photo));
    }
    preview.setBackground(previewBackgroundBitmap(tab));
    // The stage always renders two rows (sung + next), so the preview mirrors that.
    boolean upcomingVisible = true;
    MiniStagePreview.LyricStyle style = new MiniStagePreview.LyricStyle();
    style.activeColor = session.lyricActiveColor();
    style.upcomingAlpha = session.lyricUpcomingOpacity();
    style.allCaps = session.lyricAllCaps();
    style.bold = session.lyricBold();
    style.outline = session.lyricOutline();
    style.alignment = session.lyricAlignment();
    style.showUpcoming = upcomingVisible;
    style.showTitle = session.lyricShowTitle();
    style.title = ph.kanta.reborn.stage.StagePresenterImpl.songTitleHeader(song);
    style.showWatermark = session.lyricShowWatermark();
    preview.applyLyricStyle(style);
    String currentLine = sampleLyricLine();
    if (session.lyricAllCaps()) currentLine = currentLine.toUpperCase(java.util.Locale.ROOT);
    String nextLine = upcomingVisible ? nextSampleLine() : "";
    if (session.lyricAllCaps() && !nextLine.isEmpty())
      nextLine = nextLine.toUpperCase(java.util.Locale.ROOT);
    preview.setLyricLines(currentLine, nextLine, fonts.typeface(), session.lyricScale);
    long lyricPosition = session.lyricPositionMs();
    preview.setDuetState(ph.kanta.reborn.core.DuetState.resolve(session.lyrics, lyricPosition),
        lyricPosition, session.duetFocus());
  }

  private String sampleLyricLine() {
    Song song = session.currentSong();
    if (song == null) return "Sing more, together.";
    int index = MidiLyrics.activeIndex(session.lyrics, session.position());
    if (index >= 0 && index < session.lyrics.size()) return session.lyrics.get(index).line;
    if (!session.lyrics.isEmpty()) return session.lyrics.get(0).line;
    return song.title;
  }

  private String nextSampleLine() {
    Song song = session.currentSong();
    if (song == null) return "The room is waiting.";
    int index = MidiLyrics.activeIndex(session.lyrics, session.position());
    if (index + 1 < session.lyrics.size()) return session.lyrics.get(index + 1).line;
    if (!session.lyrics.isEmpty()) return session.lyrics.get(Math.max(0, index)).line;
    return "";
  }

  private Bitmap previewBackgroundBitmap(int tab) {
    try {
      String kind = session.stageKind();
      if (tab == KantaVisualsScreen.VIDEOS) {
        if ("scenic".equals(kind) || "video".equals(kind)) {
          StageMediaSource file = session.stageVideo();
          if (file != null && file.exists()) {
            Bitmap frame = decodeVideoFrame(file);
            if (frame != null) return frame;
          }
          String scene = session.scenicName;
          if (scene != null) {
            for (BundledBgvCatalog.Clip clip : BundledBgvCatalog.BUILT_IN) {
              if ((clip.id + ".video").equals(scene)) {
                return android.graphics.BitmapFactory.decodeResource(getResources(), clip.thumbnail);
              }
            }
          }
        }
        return null;
      }
      if (tab == KantaVisualsScreen.BACKGROUND && "photo".equals(kind)) {
        StageMediaSource file = session.stagePhotoFile();
        if (file != null && file.exists()) return decodeStill(file, 720);
      }
      // Lyrics and Interlude previews mirror the main stage's live background so the
      // mini stage shows what the audience sees instead of an empty black box.
      Bitmap scenic = session.scenic;
      if (scenic != null && !scenic.isRecycled()) return scenic;
      boolean landscape = getResources().getConfiguration().orientation
          == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
      if (previewFallbackArtwork == null || previewFallbackLandscape != landscape) {
        previewFallbackLandscape = landscape;
        android.graphics.BitmapFactory.Options options =
            new android.graphics.BitmapFactory.Options();
        options.inSampleSize = 4;
        options.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
        previewFallbackArtwork = android.graphics.BitmapFactory.decodeResource(
            getResources(),
            landscape ? R.drawable.kanta_stage_tv : R.drawable.kanta_stage_phone, options);
      }
      return previewFallbackArtwork;
    } catch (Exception unavailable) {
      return null;
    }
  }

  private Bitmap decodeStill(StageMediaSource file, int maxSide) throws IOException {
    return StageMediaStore.displayPhoto(this, file, maxSide);
  }

  private Bitmap decodeVideoFrame(StageMediaSource file) {
    android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
    try {
      retriever.setDataSource(this, file.uri);
      return retriever.getFrameAtTime(1000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
    } catch (Exception unavailable) {
      return null;
    } finally {
      try {
        retriever.release();
      } catch (IOException ignored) { }
    }
  }
  private void chooseStageMedia(boolean video) {
    if (!session.ready || !session.canChangeStageMedia()) return;
    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(video ? "video/*" : "image/*")
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    startActivityForResult(picker, video ? VIDEO : PHOTO);
  }

  private void addCompactMediaList(LinearLayout target, String tag, int count,
      java.util.function.IntFunction<View> makeRow) {
    RecyclerView list = new RecyclerView(this);
    LinearLayoutManager layout = new LinearLayoutManager(this);
    list.setLayoutManager(layout);
    list.setVerticalScrollBarEnabled(true);
    list.setItemAnimator(null);
    list.setTag(tag);
    int scaledHeight = Math.round(android.util.TypedValue.applyDimension(
        android.util.TypedValue.COMPLEX_UNIT_SP, 38, getResources().getDisplayMetrics()));
    int rowHeight = Math.max(dp(68), scaledHeight);
    list.setAdapter(new RecyclerView.Adapter<CompactMediaHolder>() {
      @Override public int getItemCount() { return count; }
      @Override public CompactMediaHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        FrameLayout frame = new FrameLayout(parent.getContext());
        frame.setLayoutParams(new RecyclerView.LayoutParams(-1, rowHeight));
        return new CompactMediaHolder(frame);
      }
      @Override public void onBindViewHolder(CompactMediaHolder holder, int position) {
        holder.row.removeAllViews();
        holder.row.addView(makeRow.apply(position), new FrameLayout.LayoutParams(-1, -1));
      }
    });
    target.addView(list, new LinearLayout.LayoutParams(-1, rowHeight * Math.min(3, count)));
    int first = mediaListPositions.getOrDefault(tag, 0);
    layout.scrollToPositionWithOffset(Math.min(first, Math.max(0, count - 3)), 0);
    list.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override public void onScrolled(RecyclerView source, int dx, int dy) {
        if (dy != 0) {
          int position = layout.findFirstVisibleItemPosition();
          if (position >= 0) mediaListPositions.put(tag, position);
        }
      }
    });
  }

  private static final class CompactMediaHolder extends RecyclerView.ViewHolder {
    final FrameLayout row;
    CompactMediaHolder(FrameLayout row) {
      super(row);
      this.row = row;
    }
  }

  private View compactMediaRow(String title, String type, ImageView thumbnail, boolean active,
      boolean canUse, Runnable use, boolean canRemove, Runnable remove) {
    LinearLayout item = row();
    item.setPadding(dp(4), 0, dp(4), 0);
    item.setBackground(KantaTheme.backgroundDrawable(KantaTheme.SURFACE, 8,
        active ? ACCENT : KantaTheme.BORDER, 1, getResources().getDisplayMetrics().density));
    if (thumbnail != null) item.addView(thumbnail, new LinearLayout.LayoutParams(dp(44), dp(44)));
    LinearLayout labels = column();
    labels.setPadding(dp(6), 0, dp(4), 0);
    TextView name = KantaTheme.titleText(this, title, 14);
    name.setSingleLine();
    name.setEllipsize(TextUtils.TruncateAt.END);
    labels.addView(name);
    TextView description = KantaTheme.bodyText(this,
        active ? getString(R.string.media_library_active_type, type) : type, 12);
    if (active) description.setTextColor(ACCENT);
    description.setSingleLine();
    description.setEllipsize(TextUtils.TruncateAt.END);
    labels.addView(description);
    item.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    if (!active || canUse) {
      Button useButton = compactMediaButton(getString(R.string.media_library_use),
          getString(R.string.media_library_use_item, title), use);
      useButton.setEnabled(canUse);
      item.addView(useButton);
    }
    Button removeButton = compactMediaButton(getString(R.string.label_remove),
        getString(R.string.media_library_remove_item, title), remove);
    removeButton.setEnabled(canRemove);
    item.addView(removeButton);
    return item;
  }

  private Button compactMediaButton(String title, String description, Runnable action) {
    return compactMediaButton(title, description, action, 0);
  }

  private Button compactMediaButton(String title, String description, Runnable action, @androidx.annotation.DrawableRes int icon) {
    Button control = button(title, action);
    if (icon != 0) {
      MenuSurface.setLeadingIcon(control, icon);
      control.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
      control.setPaddingRelative(dp(14), dp(8), dp(14), dp(8));
    } else {
      control.setTextSize(12);
      control.setMinWidth(dp(48));
      control.setMinimumWidth(dp(48));
      control.setPadding(dp(8), 0, dp(8), 0);
    }
    control.setContentDescription(description);
    return control;
  }

  private void loadVisualThumbnail(StageMediaStore.Entry entry, ImageView target) {
    // Only bound rows request previews. Keep a bounded cache across ordinary screen refreshes.
    StageMediaSource key = entry.file;
    android.graphics.Bitmap known = visualThumbnails.get(key);
    if (known != null) {
      target.setImageBitmap(known);
      return;
    }
    if (failedVisualThumbnails.get(key) != null || thumbnailWorker.isShutdown()) return;
    // Decode on a separate worker so scrolling doesn't block library or playback work. Avoid
    // queuing an unbounded number of obsolete rows while the user scrolls through a large list.
    java.lang.ref.WeakReference<ImageView> row = new java.lang.ref.WeakReference<>(target);
    try {
      thumbnailWorker.execute(() -> {
        android.graphics.Bitmap bitmap = visualThumbnails.get(key);
        if (bitmap == null && row.get() != null && failedVisualThumbnails.get(key) == null) {
          try { bitmap = StageMediaStore.thumbnail(this, entry); }
          catch (IOException | RuntimeException | OutOfMemoryError unavailable) { /* Show type icon. */ }
          if (bitmap != null) visualThumbnails.put(key, bitmap);
          else failedVisualThumbnails.put(key, true);
        }
        android.graphics.Bitmap preview = bitmap;
        if (preview != null) handler.post(() -> {
          ImageView image = row.get();
          if (!isDestroyed() && image != null) image.setImageBitmap(preview);
        });
      });
    } catch (RejectedExecutionException busy) {
      // The type icon stays visible; the next row bind can request its preview again.
    }
  }

  /** The UI exposes only controls backed by the existing microphone and monitor owners. */
  private void micVoiceScreen() {
    micVoiceScreen =
        new ph.kanta.reborn.ui.KantaMicVoiceScreen(
            this,
            new ph.kanta.reborn.ui.KantaMicVoiceScreen.Listener() {
              @Override public void onBack() { navigateBack(); }
              @Override public void onMicToggle() { toggleMicrophone(); }
              @Override public void onInputDevicePicker() { chooseMicrophoneInput(); }
              @Override public void onInputGainChanged(int decibels) {
                session.microphoneParameters(decibels, session.microphone.gateDb());
              }
              @Override public void onInputGateChanged(int decibels) {
                session.microphoneParameters(session.microphone.gainDb(), decibels);
              }
              @Override public void onMonitorToggle() { toggleMonitoring(); }
              @Override public void onMonitorGainChanged(float value) {
                session.monitor.gain(value);
              }
              @Override public void onMonitorModeSelected(String mode) {
                session.monitor.mode(monitorModeFor(mode));
                session.publish();
              }
              @Override public void onAutoTuneToggle() {
                session.autoTunePreset(session.monitor.correctionEnabled()
                    ? ph.kanta.reborn.core.KtvAutoTunePreset.OFF
                    : ph.kanta.reborn.core.KtvAutoTunePreset.KTV_AI_NATURAL);
              }
              @Override public void onAutoTunePreset(String preset) {
                session.autoTunePreset(ph.kanta.reborn.core.KtvAutoTunePreset.forLabel(preset));
              }
              @Override public void onAutoTuneStrength(float value) {
                session.autoTuneStrength(value);
              }
              @Override public void onVocalSaveToggle() {
                session.setVocalSaveEnabled(!session.vocalSaveArmed());
              }
              @Override public void onVocalExport() {
                exportVocalCapture();
              }
              @Override public void onVocalDelete() {
                session.deleteSavedVocals();
                Toast.makeText(MainActivity.this, "Saved vocal clips deleted", Toast.LENGTH_SHORT).show();
              }
              @Override public void onScoringToggle(boolean enabled) {
                session.setScoring(enabled);
              }
              @Override public void onScorePresetText(String tier, String ignored) {
                final EditText input = new EditText(MainActivity.this);
                input.setSingleLine(true);
                input.setText(new SettingsStore(MainActivity.this).getScorePresetText(tier));
                new AlertDialog.Builder(MainActivity.this).setTitle("Custom score text")
                    .setMessage("Leave empty to use the built-in label.").setView(input)
                    .setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
                      new SettingsStore(MainActivity.this).setScorePresetText(tier, input.getText().toString().trim());
                      Toast.makeText(MainActivity.this, "Score text saved", Toast.LENGTH_SHORT).show();
                    }).show();
              }
              @Override public void onScorePresetImage(String tier) {
                pendingScorePresetTier = tier;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), SCORE_PRESET_IMAGE);
              }
              @Override public void onScorePresetSound(String tier) {
                pendingScorePresetTier = tier;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), SCORE_PRESET_SOUND);
              }
              @Override public void onScorePresetReset(String tier) {
                new SettingsStore(MainActivity.this).clearScorePreset(tier);
                Toast.makeText(MainActivity.this, "Built-in score preset restored", Toast.LENGTH_SHORT).show();
              }
            }, usesMenuSurface());
    micVoiceScreen.setTag("kanta.screen.mic-voice");
    addMicVoiceOptions();
    refreshMicrophoneReading();
    refreshMicVoiceOptions();
    body.addView(micVoiceScreen, new LinearLayout.LayoutParams(-1, -1));
  }

  /** Adds the settings-only controls to the same scrolling page as the shortcut. */
  private void addMicVoiceOptions() {
    // KantaMicVoiceScreen owns section visibility; host controls belong to its
    // actual Advanced section rather than being appended below every tab.
    LinearLayout options = micVoiceScreen.advancedSection();

    // Music volume (moved from the removed Sound & Mix section)
    options.addView(KantaTheme.titleText(this, "Music volume", 16));
    SeekBar volume = ph.kanta.reborn.ui.KantaTheme.adjustmentSlider(this);
    volume.setTag("kanta.settings.music-volume");
    volume.setContentDescription("Music volume");
    volume.setMax(100);
    volume.setProgress(Math.round(session.volume * 100));
    musicVolumeSlider = volume;
    volume.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) { draggingMusicVolume = true; }
          public void onStopTrackingTouch(SeekBar b) { draggingMusicVolume = false; }
          public void onProgressChanged(SeekBar b, int value, boolean user) {
            if (user) session.setVolume(value / 100f);
          }
        });
    options.addView(volume);

    micCorrection = button("Turn on pitch correction",
        () -> session.monitor.correction(!session.monitor.correctionEnabled()));
    micCorrection.setTag("kanta.pitchcorrection.toggle");
    options.addView(micCorrection);
    options.addView(text(
        "AI Auto-Tune becomes available after the headphone output is verified. It follows the"
            + " song's melody when a MIDI song is playing, and the nearest note otherwise, while"
            + " leaving vibrato and note attacks natural. It may add delay or change your voice"
            + " tone. It does not affect scoring and turns off with monitoring. Your singing is"
            + " not saved unless you turn on “Save my vocal”, and any clip stays on this device.",
        13, KantaTheme.TEXT_SECONDARY));

    options.addView(KantaTheme.titleText(this, "Song Scoring · Timing & last result", 16));
    micScoreTimingLabel = text("", 13, KantaTheme.TEXT_PRIMARY);
    options.addView(micScoreTimingLabel);
    micScoreTiming = ph.kanta.reborn.ui.KantaTheme.adjustmentSlider(this);
    micScoreTiming.setTag("kanta.score.timing");
    micScoreTiming.setContentDescription("Score timing offset, minus 500 to 1500 milliseconds");
    micScoreTiming.setMax(200);
    micScoreTiming.setKeyProgressIncrement(1);
    micScoreTiming.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      private boolean dragging;

      @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }

      @Override public void onStopTrackingTouch(SeekBar bar) {
        dragging = false;
        session.scoreLatency(bar.getProgress() * 10 - 500);
      }

      @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
        if (!fromUser) return;
        int offset = value * 10 - 500;
        micScoreTimingLabel.setText(getString(R.string.score_timing_offset, offset));
        if (!dragging) session.scoreLatency(offset); // Keyboard and accessibility changes.
      }
    });
    options.addView(micScoreTiming);
    options.addView(text(
        "Check timing on your device before adjusting this. Changing the timing, key or tempo"
            + " clears the current estimate. Backing music can affect the estimate.",
        13, KantaTheme.TEXT_SECONDARY));
    micLastScore = text("", 15, KantaTheme.PRIMARY_CYAN);
    micLastScore.setTag("kanta.score.last");
    options.addView(micLastScore);

    addEqualizerSection(options);
    options.addView(text("Pitch practice and Voice coach are in Stage Controls, beside the live lyrics.",
        13, KantaTheme.TEXT_SECONDARY));
  }

  /**
   * Builds the Equalizer card. Presets are always available (stored and re-applied to the next
   * song); the per-band sliders appear only while the owner is attached to a live music session,
   * because the device decides how many bands exist.
   */
  private void addEqualizerSection(LinearLayout options) {
    options.addView(KantaTheme.titleText(this, "Equalizer", 16));
    eqStatus = text("Waiting for the music session…", 13, KantaTheme.TEXT_SECONDARY);
    eqStatus.setTag("kanta.settings.eq.status");
    options.addView(eqStatus);

    LinearLayout presets = row();
    presets.setPadding(dp(2), dp(6), dp(2), dp(2));
    String[][] presetDefs = {
      {MusicEqualizer.PRESET_OFF, "Off"},
      {MusicEqualizer.PRESET_VOCAL, "Vocal clarity"},
      {MusicEqualizer.PRESET_WARM, "Warm"},
    };
    for (String[] def : presetDefs) {
      Button preset = button(def[1], () -> {
        session.equalizer().applyPreset(def[0]);
        refreshEqualizer();
      });
      preset.setTag("kanta.settings.eq.preset." + def[0]);
      eqPresetButtons.put(def[0], preset);
      presets.addView(preset, new LinearLayout.LayoutParams(0, -2, 1));
    }
    options.addView(presets);

    eqBands = column();
    eqBands.setTag("kanta.settings.eq.bands");
    eqAttachedBandCount = -1;
    options.addView(eqBands);
    options.addView(text(
        "Shapes the backing music only — your microphone, scoring and party audio are untouched."
            + " Your settings are saved and re-applied to every song.",
        13, KantaTheme.TEXT_SECONDARY));
  }

  /**
   * Rebuilds the band sliders when the attachment state or band count changes, then keeps the
   * slider positions, status and preset highlight in sync with the live equalizer.
   */
  private void refreshEqualizer() {
    if (eqStatus == null || eqBands == null) return;
    MusicEqualizer eq = session.equalizer();
    int[] bandHz = eq.bandHz();
    int bandCount = bandHz.length;
    eqStatus.setText(
        eq.isAttached()
            ? "Active · " + bandCount + " bands on this device"
            : eq.attachRefused()
                ? "The media equalizer isn't available on this device"
                : "Waiting for the music session…");

    String preset = eq.preset();
    for (java.util.Map.Entry<String, Button> entry : eqPresetButtons.entrySet()) {
      boolean active = entry.getKey().equals(preset);
      entry.getValue().setSelected(active);
      entry.getValue().setTextColor(active ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_PRIMARY);
      entry.getValue().setTypeface(null, active ? android.graphics.Typeface.BOLD
          : android.graphics.Typeface.NORMAL);
    }

    if (bandCount != eqAttachedBandCount) {
      rebuildEqualizerBands(eq, bandHz);
      eqAttachedBandCount = bandCount;
    }
    short[] range = eq.bandRange();
    short[] gains = eq.gains();
    for (int i = 0; i < bandCount; i++) {
      SeekBar slider = (SeekBar) eqBands.getChildAt(i * 2 + 1);
      TextView label = (TextView) eqBands.getChildAt(i * 2);
      short gain = gains[i];
      label.setText(freqLabel(bandHz[i], range, gain));
      if (!slider.isPressed()) slider.setProgress(gainToProgress(range, gain));
    }
  }

  /** Replaces the band slider rows with one label + slider per device band. */
  private void rebuildEqualizerBands(MusicEqualizer eq, int[] bandHz) {
    eqBands.removeAllViews();
    short[] range = eq.bandRange();
    short[] gains = eq.gains();
    for (int i = 0; i < bandHz.length; i++) {
      TextView label = text(freqLabel(bandHz[i], range, gains[i]), 12,
          KantaTheme.TEXT_SECONDARY);
      label.setPadding(dp(2), dp(6), dp(2), dp(0));
      eqBands.addView(label);
      SeekBar slider = KantaTheme.adjustmentSlider(this);
      slider.setMax(100);
      slider.setProgress(gainToProgress(range, gains[i]));
      final int band = i;
      slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override public void onStartTrackingTouch(SeekBar bar) {}
        @Override public void onStopTrackingTouch(SeekBar bar) {}
        @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
          if (!fromUser) return;
          short gain = (short) (range[0] + (long) progress * (range[1] - range[0]) / 100);
          eq.setBandLevel(band, gain);
        }
      });
      eqBands.addView(slider);
    }
  }

  /** Maps a band gain (hundredths of a dB) to a 0–100 slider progress. */
  private static int gainToProgress(short[] range, short gain) {
    if (range[1] <= range[0]) return 50;
    return (int) ((long) (gain - range[0]) * 100 / (range[1] - range[0]));
  }

  /** Formats a band row caption, e.g. "1.0 kHz · +3.0 dB". */
  private static String freqLabel(int hz, short[] range, short gain) {
    String freq = hz >= 1000 ? String.format(Locale.ROOT, "%.1f kHz", hz / 1000f)
        : hz + " Hz";
    return freq + " · " + String.format(Locale.ROOT, "%+.1f dB", gain / 10f);
  }

  private void refreshMicVoiceOptions() {
    micCorrection.setText(session.monitor.correctionEnabled()
        ? "Turn off pitch correction" : "Turn on pitch correction");
    micCorrection.setEnabled(session.monitor.correctionAvailable());
    if (!micScoreTiming.isPressed()) {
      micScoreTiming.setProgress((session.scoreLatency + 500) / 10);
      micScoreTimingLabel.setText(getString(R.string.score_timing_offset, session.scoreLatency));
    }
    SessionController.CompletedScore completed = session.lastScore;
    if (completed == null || !session.scoringEnabled) {
      micLastScore.setVisibility(View.GONE);
      return;
    }
    String result = completed.estimate.reportable
        ? String.format(Locale.ROOT, "Estimate %.0f/100 · coverage %.0f%%",
            completed.estimate.overall, completed.estimate.coverage)
        : "Not enough stable voice input for a score";
    micLastScore.setText((CharSequence) (completed.singer.isEmpty()
        ? getString(R.string.mic_last_song, completed.title, result)
        : getString(R.string.mic_last_song_with_singer, completed.title, completed.singer, result)));
    micLastScore.setVisibility(View.VISIBLE);
    refreshEqualizer();
  }

  /**
   * Resolves a monitor-effect label to its engine preset.
   *
   * <p>The label is the chip text, not an enum name, so the mapping is explicit and a renamed
   * label can never silently select the wrong reverb. Unknown labels fall back to dry output
   * rather than failing.
   */
  private static ph.kanta.reborn.core.VocalMonitorEffects.Mode monitorModeFor(String label) {
    if (label == null) return ph.kanta.reborn.core.VocalMonitorEffects.Mode.DRY;
    switch (label.trim().toLowerCase(java.util.Locale.ROOT)) {
      case "small room": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.SMALL_ROOM;
      case "room": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.ROOM;
      case "studio": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.STUDIO;
      case "concert hall": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.CONCERT_HALL;
      case "hall": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.HALL;
      case "cathedral": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.CATHEDRAL;
      case "plate reverb": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.PLATE_REVERB;
      case "slap echo": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.SLAP_ECHO;
      case "warm tape": return ph.kanta.reborn.core.VocalMonitorEffects.Mode.WARM_TAPE;
      default: return ph.kanta.reborn.core.VocalMonitorEffects.Mode.DRY;
    }
  }

  private int artworkResourceForSong(Song song) {
    int index = Math.floorMod(song.id.hashCode(), 8);
    switch (index) {
      case 0: return ph.kanta.reborn.R.drawable.kanta_art_01;
      case 1: return ph.kanta.reborn.R.drawable.kanta_art_02;
      case 2: return ph.kanta.reborn.R.drawable.kanta_art_03;
      case 3: return ph.kanta.reborn.R.drawable.kanta_art_04;
      case 4: return ph.kanta.reborn.R.drawable.kanta_art_05;
      case 5: return ph.kanta.reborn.R.drawable.kanta_art_06;
      case 6: return ph.kanta.reborn.R.drawable.kanta_art_07;
      default: return ph.kanta.reborn.R.drawable.kanta_art_08;
    }
  }

  private void queueScreen() {
    java.util.List<ReservationQueue.Entry> entries = session.queue.snapshot();
    java.util.Set<String> playlistIds = queuePlaylistIds();
    ph.kanta.reborn.ui.KantaQueueScreen screen =
        new ph.kanta.reborn.ui.KantaQueueScreen(
            this,
            new ph.kanta.reborn.ui.KantaQueueScreen.Listener() {
              @Override public void onClear() {
                session.queue.clear();
                session.saveQueue();
                session.publish();
                render();
              }
              @Override public void onRemove(int position) {
                java.util.List<ReservationQueue.Entry> current = session.queue.snapshot();
                if (position < 0 || position >= current.size()) return;
                session.remove(current.get(position).id);
                render();
              }
              @Override public void onItemClicked(int position) {
                if (isBrowserActive()) {
                  Toast.makeText(MainActivity.this, "Close the browser to play from Up Next.", Toast.LENGTH_SHORT).show();
                  return;
                }
                java.util.List<ReservationQueue.Entry> current = session.queue.snapshot();
                if (position < 0 || position >= current.size()) return;
                ReservationQueue.Entry selected = current.get(position);
                session.move(selected.id, 0);
                session.next();
              }
              @Override public void onReserve(Song song) {
                if (isBrowserActive()) return;
                reserveFromSearch(song);
              }
              @Override public void onPlay(Song song) {
                if (isBrowserActive()) return;
                if (!session.queue.containsSong(song.id)) session.reserve(song, session.singer);
                session.playSearchResult(song, session.singer);
              }
              @Override public void onAddToPlaylist(Song song) {
                if (isBrowserActive()) return;
                choosePlaylistForSong(song);
              }
              @Override public void onReordered(java.util.List<java.util.UUID> order) {
                java.util.List<ReservationQueue.Entry> current = session.queue.snapshot();
                if (order.size() != current.size()) return;
                for (int i = 0; i < order.size(); i++) {
                  ReservationQueue.Entry entry = current.get(i);
                  if (!entry.id.equals(order.get(i))) session.move(order.get(i), i);
                }
                render();
              }
              @Override public void onSearchEdited(String query, String filter) {
                queueEntry = query == null ? "" : query;
                queueFilter = filter == null ? "all" : filter;
              }
              @Override public void onQueryChanged(String query, String filter) {
                onSearchEdited(query, filter);
                queueLookup(query, filter, playlistIds);
              }
            }, this::artworkResourceForSong);
    screen.setTag("kanta.screen.queue");
    queueScreenRef = screen;
    screen.setQueue(entries);
    screen.restoreSearch(queueEntry, queueFilter);
    screen.setGenreAvailability(session.songs, playlistIds);
    screen.setPlayedIds(playedIdSet());
    body.addView(screen, new LinearLayout.LayoutParams(-1, -1));
  }

  /** Up Next pane search: same catalog and ranking as the Stage lookup, plus the chip filter. */
  private void queueLookup(String query, String filter, java.util.Set<String> playlistIds) {
    final ph.kanta.reborn.ui.KantaQueueScreen target = queueScreenRef;
    if (target == null) return;
    final String requested = query == null ? "" : query.trim();
    final int token = ++queueSearchGeneration;
    final List<Song> library = session.songs;
    searchWorker.execute(() -> {
      boolean numeric = !requested.isEmpty() && SongCodes.isDigits(requested);
      String[] terms = numeric ? null : Song.searchTerms(requested);
      ArrayList<Song> matches = new ArrayList<>();
      for (Song song : library) {
        if (Thread.currentThread().isInterrupted()) return;
        int rank = numeric
            ? song.numericPreviewRank(requested)
            : (requested.isEmpty() || song.matchesTerms(terms) ? 0 : -1);
        if (rank < 0 || !queueFilterMatches(song, filter, playlistIds)) continue;
        int index = matches.size();
        if (numeric)
          while (index > 0 && matches.get(index - 1).numericPreviewRank(requested) > rank) index--;
        matches.add(index, song);
        if (matches.size() > 60) matches.remove(matches.size() - 1);
      }
      handler.post(() -> {
        if (token != queueSearchGeneration || !"Queue".equals(tab)
            || queueScreenRef != target || library != session.songs) return;
        target.setMatches(matches);
      });
    });
  }

  private boolean queueFilterMatches(Song song, String filter, java.util.Set<String> playlistIds) {
    if (filter == null || "all".equals(filter)) return true;
    if ("favorites".equals(filter)) return playlistIds.contains(song.id);
    return ph.kanta.reborn.ui.KantaQueueScreen.genreFilterMatches(song, filter);
  }

  /** Song ids across all saved sets — the Favorites chip's source. */
  private java.util.Set<String> queuePlaylistIds() {
    java.util.Set<String> playlistIds = new java.util.HashSet<>();
    for (LibraryRepository.SavedSet set : session.savedSets) playlistIds.addAll(set.songs);
    return playlistIds;
  }

  private java.util.Set<String> playedIdsCache = java.util.Collections.emptySet();
  private int playedIdsCacheCount = 0;

  /** Played-song ids, rebuilt only when a new song is added to the history. */
  private java.util.Set<String> playedIdSet() {
    if (session.played.size() != playedIdsCacheCount) {
      java.util.Set<String> ids = new java.util.HashSet<>();
      for (Song song : session.played) ids.add(song.id);
      playedIdsCache = ids;
      playedIdsCacheCount = session.played.size();
    }
    return playedIdsCache;
  }



  /** Reference-led home dashboard. Existing playback and workspace owners remain authoritative. */
  private void homeDashboard() {
    homeScreen = new ph.kanta.reborn.ui.HomeScreen(
            this,
            new ph.kanta.reborn.ui.HomeScreen.Listener() {
              @Override public boolean keypadNumbers() {
                return new SettingsStore(MainActivity.this).getKeypadNumbers();
              }

              @Override public void onKeyModeChanged(boolean numbers) {
                new SettingsStore(MainActivity.this).setKeypadNumbers(numbers);
              }

              @Override public void onSearchQueryChanged(String typed) {
                // The editor is the single source; cancel stale RES work and refresh
                // the lookup projection without adding a delayed second write.
                homeSubmitGeneration++;
                homeEntry = typed;
                refreshStageEntry();
              }
              @Override public void onSearchSubmitted(String typed) { submitHomeEntry(typed); }
              @Override public void onControls(View anchor) {
                setAudioControlsOpen(!(homeScreen != null && homeScreen.isAudioControlsOpen()));
              }
              @Override public void onFullscreen() { fullscreen(); }
              @Override public void onKeySound(String key) { session.playKeypadSound(key); }
              @Override public void onQueue() { openPage("Queue"); }
              @Override public void onNextSong() { if (!isBrowserActive()) session.next(); }
              @Override public void onPauseResumeSong() {
                if (!isBrowserActive() && session.ready && session.foreground && !session.loading) playWithCountdown();
              }
              @Override public void onStopSong() {
                if (isBrowserActive()) return;
                homeSubmitGeneration++;
                session.stop();
              }
              @Override public void onKeyStep(int amount) {
                session.controls(session.volume, session.effectiveTempo(), session.effectivePitch() + amount);
              }
              @Override public void onTempoStep(int amount) {
                float tempo = session.effectiveTempo() + amount * 0.05f;
                session.controls(session.volume, Math.max(.5f, Math.min(2f, tempo)), session.effectivePitch());
              }
              @Override public void onAudioPad(int slot) {
                session.party.trigger(slot);
              }
              @Override public void onAudioMic() { toggleMicrophone(); }
              @Override public void onAudioMonitor() { toggleMonitoring(); }
              @Override public void onAudioScoring() {
                boolean turningOn = !session.scoringEnabled;
                session.setScoring(turningOn);
                if (turningOn && !session.microphone.enabled()) {
                  startMicrophoneWithPermission();
                  Toast.makeText(MainActivity.this,
                      "Microphone turned on so scoring can hear your singing.",
                      Toast.LENGTH_LONG).show();
                  // Reflect the capture state on the open panel once the input has started.
                  handler.postDelayed(MainActivity.this::refreshAudioPanelState, 400);
                }
              }
              @Override public void onAudioMusicVolume(int progress) {
                session.setVolume(progress / 100f);
              }
              @Override public void onAudioMonitorVolume(int progress) {
                session.monitor.gain(progress / 100f);
              }
              @Override public void onAudioPitchPractice() {
                presentAccessory(KantaWorkspace.ACCESSORY_PITCH_GAME);
              }
              @Override public void onAudioVoiceCoach() {
                presentAccessory(KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT);
              }
              @Override public void onAudioPitchSettings() {
                showPitchSettings();
              }
            });
    homeScreen.showSongLookup(stagePane);
    homeScreen.restoreSearchText(homeEntry);
    refreshStageEntry();
    body.addView(homeScreen, new LinearLayout.LayoutParams(-1, 0, 1));
  }

  private boolean isHomeLookupOpen() {
    return "Home".equals(tab) && lowerUtilityAccessory == null;
  }

  private void refreshStageEntry() {
    if (stagePresenter == null) return;
    boolean home = isHomeLookupOpen();
    stagePresenter.presenceOverlay().setEnteredCode(home ? homeEntry : "");
    if (fullscreenStage != null) fullscreenStage.setEnteredCode(home ? homeEntry : "");
    if (externalStage != null) externalStage.setEnteredCode(home ? homeEntry : "");
    String requested = home ? homeEntry.trim() : "";
    final ph.kanta.reborn.ui.HomeScreen target = homeScreen;
    if (home && target != null) {
      target.setPauseResumeState(
          !isBrowserActive() && session.ready && session.foreground && !session.loading,
          session.playing, session.player != null);
      for (String tag : new String[] {"kanta.stage.song-action.next",
          "kanta.stage.song-action.submit", "kanta.stage.song-action.stop",
          "kanta.stage.fullscreen"}) {
        View control = target.findViewWithTag(tag);
        if (control != null) {
          control.setEnabled(!isBrowserActive());
          control.setAlpha(isBrowserActive() ? 0.45f : 1f);
        }
      }
    }
    final long lookupGeneration =
        home && target != null ? target.activeSongLookupGeneration() : 0;
    if (lookupGeneration == 0 || requested.isEmpty() || !session.ready || !session.foreground) {
      if (homeLookup != null) {
        homeLookup.cancel(true);
        homeLookup = null;
        referenceSearchGeneration++;
      }
      lastHomeLookup = "";
      return;
    }
    List<Song> library = session.songs;
    if (requested.equals(lastHomeLookup) && library == lastHomeCatalog
        && target == lastHomeScreen && lookupGeneration == lastHomeLookupGeneration) return;
    if (homeLookup != null) homeLookup.cancel(true);
    target.showMatchStatus(R.string.stage_search_preview_loading);
    lastHomeLookup = requested;
    lastHomeCatalog = library;
    lastHomeScreen = target;
    lastHomeLookupGeneration = lookupGeneration;
    final int token = ++referenceSearchGeneration;
    homeLookup = searchWorker.submit(() -> {
      ArrayList<Song> matches = new ArrayList<>();
      // Imported albums carry generated keypad numbers, so code search is not
      // limited to the Default Library; the pool is already the active source.
      boolean numeric = SongCodes.isDigits(requested);
      String[] terms = numeric ? null : Song.searchTerms(requested);
      for (Song song : library) {
        if (Thread.currentThread().isInterrupted()) return;
        int rank = numeric ? song.numericPreviewRank(requested) : (song.matchesTerms(terms) ? 0 : -1);
        if (rank < 0) continue;
        int index = matches.size();
        if (numeric) while (index > 0 && matches.get(index - 1).numericPreviewRank(requested) > rank) index--;
        if (index < 3) matches.add(index, song);
        if (matches.size() > 3) matches.remove(3);
        if (matches.size() == 3 && (!numeric || matches.get(2).numericPreviewRank(requested) == 0)) break;
      }
      handler.post(() -> {
        if (token != referenceSearchGeneration || !isHomeLookupOpen() || !session.foreground
            || !requested.equals(homeEntry.trim()) || homeScreen != target || library != session.songs
            || lookupGeneration != target.activeSongLookupGeneration()) return;
        target.showMatches(lookupGeneration, matches, song -> {
          if (isHomeLookupOpen() && session.foreground && target == homeScreen
              && requested.equals(homeEntry.trim()) && library == session.songs) reserveFromSearch(song);
        }, song -> {
          if (isHomeLookupOpen() && session.foreground && target == homeScreen
              && requested.equals(homeEntry.trim()) && library == session.songs)
            session.playSearchResult(song, singer);
        }, song -> {
          if (isHomeLookupOpen() && session.foreground && target == homeScreen
              && requested.equals(homeEntry.trim()) && library == session.songs)
            choosePlaylistForSong(song);
        });
        if (numeric) {
          int digitCount = requested.length();
          session.diagnostics.record("Stage keypad: " + digitCount + " digit(s), "
              + matches.size() + " shown, " + library.size() + " in library", null);
        }
      });
    });
  }

  private void reserveFromSearch(Song song) {
    if (isBrowserActive()) return;
    session.reserve(song, singer);
    Toast.makeText(this, session.message, Toast.LENGTH_SHORT).show();
  }

  private void submitHomeEntry(String typed) {
    final String requested = typed == null ? "" : typed.trim();
    if (homeScreen == null || requested.isEmpty()) return;
    if (!session.ready) {
      Toast.makeText(this, "Your library is still loading. Try again shortly.", Toast.LENGTH_SHORT).show();
      return;
    }
    final int token = ++homeSubmitGeneration;
    final ph.kanta.reborn.ui.HomeScreen source = homeScreen;
    final String entered = source.getSearchText();
    final List<Song> library = session.songs;
    searchWorker.execute(() -> {
      final Song match = Song.uniqueCodeMatch(library, requested);
      handler.post(() -> {
        if (token != homeSubmitGeneration || source != homeScreen || !isHomeLookupOpen()
            || !session.foreground || isFinishing() || isDestroyed()
            || !entered.equals(source.getSearchText())) return;
        if (match != null && library == session.songs) {
          int previousCount = session.queue.snapshot().size();
          if (isBrowserActive()) return;
          session.reserve(match, singer);
          Toast.makeText(this, session.message, Toast.LENGTH_SHORT).show();
          if (session.queue.snapshot().size() > previousCount) source.clearSearchText();
        } else {
          refreshStageEntry();
          source.revealSongMatches();
        }
      });
    });
  }




  private void handleGroupAction(String action) {
    switch (action) {
      case "my-songs":
        openPage("Presets");
        break;
      case "voice-scoring":
        openPage(MENU_VOICE_SCORING);
        break;
      case "stage-visual":
        visualsSelectedTab = KantaVisualsScreen.BACKGROUND;
        openPage(MENU_STAGE_VISUAL);
        break;
      case "intermission":
        openPage(MENU_INTERMISSION);
        break;
      case "browser-remote":
        openBrowserRemote();
        break;
      case "settings":
        openPage("Control");
        break;
      case "backup":
        settingsBackup.show();
        break;
      case "app-update":
        showUpdatePanel();
        break;
      case "legal":
        openPage(MENU_LEGAL);
        break;
      case "help":
        openPage(MENU_HELP);
        break;
      default:
        break;
    }
  }

  private void moreGroup() {
    body.addView(MenuSurface.header(this, getString(R.string.nav_menu), getString(R.string.menu_back),
        "kanta.group.back", this::navigateBack));
    LinearLayout core = MenuSurface.section(body, "KANTA");
    addMenuRow(core, "my-songs", getString(R.string.menu_presets), getString(R.string.menu_presets_summary),
        R.drawable.kanta_menu_presets, MenuSurface.M3_CYAN);
    addMenuRow(core, "stage-visual", getString(R.string.menu_stage_visual), getString(R.string.menu_visuals_summary),
        R.drawable.kanta_menu_visual, MenuSurface.M3_EMERALD);
    // Party Pads moved into Intermission (Music panel) — the menu no longer
    // carries two rows for one between-songs domain.
    addMenuRow(core, "intermission", getString(R.string.menu_intermission), getString(R.string.menu_intermission_summary),
        R.drawable.kanta_menu_music_list, MenuSurface.M3_VIOLET);
    addMenuRow(core, "voice-scoring", getString(R.string.menu_voice_scoring), getString(R.string.menu_voice_summary),
        R.drawable.kanta_menu_music_mic, MenuSurface.M3_BLUE);
    addMenuRow(core, "settings", getString(R.string.menu_settings), getString(R.string.menu_settings_summary),
        R.drawable.kanta_menu_gear, MenuSurface.M3_CYAN);
    LinearLayout remotes = MenuSurface.section(body, getString(R.string.menu_remotes));
    addMenuRow(remotes, "browser-remote", getString(R.string.browser_remote_title),
        getString(R.string.browser_remote_summary), R.drawable.kanta_menu_phone_radio, MenuSurface.M3_EMERALD);
  }

  private void addMenuRow(LinearLayout section, String id, String title, String detail, int icon) {
    addMenuRow(section, id, title, detail, icon, MenuSurface.M3_CYAN);
  }

  private void addMenuRow(LinearLayout section, String id, String title, String detail, int icon,
      int tint) {
    section.addView(MenuSurface.m3Row(this, title, detail, icon, tint, "kanta.group." + id,
        () -> handleGroupAction(id)));
  }

  private Button menuAction(String label, int icon, Runnable action) {
    return menuAction(label, icon, action, false);
  }

  private Button menuAction(String label, int icon, Runnable action, boolean primary) {
    Button result = actionButton(label, icon, action);
    MenuSurface.actionStyle(result, primary);
    return result;
  }

  private Button menuButton(String label, Runnable action) {
    Button result = button(label, action);
    MenuSurface.actionStyle(result, false);
    return result;
  }

  private SeekBar musicVolumeSlider;
  private boolean draggingMusicVolume;

  /** Applies the user's orientation lock; auto keeps free rotation. Portrait is
   *  no longer offered - the fullscreen Stage owns landscape. */
  private void applyRequestedOrientation() {
    setRequestedOrientation("landscape".equals(session.displayOrientation())
        ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
  }

  /** Holds the wake lock while the toggle is on and a song is active. */
  private void refreshScreenWakeLock() {
    boolean keep = session.keepScreenOn()
        && (session.isPlaying() || session.currentSong() != null);
    if (keep) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  }

  private void control() {
    // Music volume moved to Voice & Scoring; lyrics and interlude moved to Intermission.
    LinearLayout display = MenuSurface.section(body, getString(R.string.menu_display));
    display.addView(text(getString(R.string.display_orientation), 15, KantaTheme.TEXT_PRIMARY));
    String orientation = session.displayOrientation();
    display.addView(pillGroup("kanta.display.orientation",
        new String[] {getString(R.string.display_auto),
            getString(R.string.display_landscape)},
        "landscape".equals(orientation) ? 1 : 0, index -> {
          session.setDisplayOrientation(index == 0 ? "auto" : "landscape");
          applyRequestedOrientation();
        }));
    display.addView(styleToggle("kanta.display.keep_screen_on",
        getString(R.string.display_keep_screen_on), session.keepScreenOn(), (button, checked) -> {
          session.setKeepScreenOn(checked);
          refreshScreenWakeLock();
        }));
    display.addView(styleToggle("kanta.display.oled_shift",
        getString(R.string.display_oled_shift), session.oledShift(), (button, checked) -> {
          session.setOledShift(checked);
        }));
    display.addView(text(getString(R.string.display_safe_zone), 15, KantaTheme.TEXT_PRIMARY));
    TextView safeZoneLabel = text(
        getString(R.string.display_safe_zone_value, session.safeZonePercent()),
        15, KantaTheme.TEXT_PRIMARY);
    display.addView(safeZoneLabel);
    SeekBar safeZoneSeek = new SeekBar(this);
    safeZoneSeek.setMax(10);
    safeZoneSeek.setProgress(session.safeZonePercent());
    safeZoneSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        if (fromUser) {
          session.setSafeZonePercent(progress);
          safeZoneLabel.setText(getString(R.string.display_safe_zone_value, progress));
          if (stagePresenter != null) stagePresenter.refresh();
        }
      }
      @Override public void onStartTrackingTouch(SeekBar seekBar) {}
      @Override public void onStopTrackingTouch(SeekBar seekBar) {}
    });
    display.addView(safeZoneSeek);
    LinearLayout diagnosticsSection = MenuSurface.section(body, getString(R.string.menu_diagnostics));
    diagnosticsSection.addView(menuAction("Diagnostics", R.drawable.kanta_submenu_check,
        () -> diagnostics(true)));
    LinearLayout support = MenuSurface.section(body, getString(R.string.menu_support));
    addMenuRow(support, "backup", getString(R.string.settings_backup_title),
        getString(R.string.menu_backup_summary), R.drawable.kanta_menu_cloud_upload);
    addMenuRow(support, "app-update", "App update", "Check for a newer KANTA version",
        R.drawable.kanta_menu_update);
    addMenuRow(support, "legal", getString(R.string.menu_legal), getString(R.string.menu_legal_summary),
        R.drawable.kanta_menu_shield_check);
    addMenuRow(support, "help", getString(R.string.menu_help), getString(R.string.menu_help_summary),
        R.drawable.kanta_menu_help);
  }

  private void queue() {
    body.addView(text("Up Next · " + session.queue.snapshot().size(), 20, ACCENT));
    int n = 0;
    for (ReservationQueue.Entry e : session.queue.snapshot()) {
      if (n >= queueLimit) break;
      final int position = n++;
      LinearLayout item = row();
      item.addView(
          text(
              (position + 1) + ". " + e.song.title + (e.singer.isEmpty() ? "" : " · " + e.singer),
              15,
              Color.WHITE),
          new LinearLayout.LayoutParams(0, -2, 1));
      if (position > 0) item.addView(button("↑", () -> session.move(e.id, position - 1)));
      item.addView(button("Remove", () -> session.remove(e.id)));
      body.addView(item);
    }
    if (session.queue.snapshot().size() > queueLimit)
      body.addView(
          button(
              "Show more reservations",
              () -> {
                queueLimit += 20;
                render();
              }));
    if (n == 0) body.addView(text("Reserve a song, then choose Play to begin.", 14, 0xFFAFB8D0));
  }

  private void mySet() {
    // The page is SoundFonts only: music imports and playlists live in the
    // Imports tab, and the song library itself is managed there per album.
    LinearLayout soundFonts = MenuSurface.section(body, "SoundFonts");
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), dp(12), dp(16), dp(24));
    soundFonts.addView(root, LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT);

    // ACTIVE ENGINE card — the loaded bank at a glance.
    boolean anyActive = !session.soundFontName.isEmpty();
    LinearLayout engine = row();
    engine.setBackground(getDrawable(R.drawable.bg_active_soundfont_card));
    engine.setPadding(dp(16), dp(14), dp(16), dp(14));
    View dot = new View(this);
    android.graphics.drawable.GradientDrawable dotBackground =
        new android.graphics.drawable.GradientDrawable();
    dotBackground.setShape(android.graphics.drawable.GradientDrawable.OVAL);
    dotBackground.setColor(anyActive ? 0xFF34D399 : 0xFF64748B);
    dot.setBackground(dotBackground);
    engine.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
    LinearLayout engineText = column();
    LinearLayout.LayoutParams engineTextParams =
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    engineTextParams.leftMargin = dp(12);
    engine.addView(engineText, engineTextParams);
    TextView engineName = text(anyActive ? session.soundFontName : "No active bank",
        16, KantaTheme.TEXT_PRIMARY);
    engineName.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_music_clef, 0, 0, 0);
    engineName.setCompoundDrawablePadding(dp(6));
    engineText.addView(engineName);
    engineText.addView(text("Loaded in RAM", 12, KantaTheme.TEXT_SECONDARY));
    if (anyActive) {
      engine.addView(text("ACTIVE", 12, KantaTheme.TEXT_PRIMARY));
    } else {
      Button load = menuAction("Load", R.drawable.kanta_submenu_check, () -> chooseSoundFontFile());
      load.setEnabled(session.ready && !session.importing);
      engine.addView(load);
    }
    root.addView(engine);

    // The supplied engine-update artwork gets its own feature card on this page.
    root.addView(soundFontSectionLabel("KANTA MIDI ENGINE"));
    ImageView engineHighlight = new ImageView(this);
    engineHighlight.setTag("kanta.soundfont.engine-highlight");
    engineHighlight.setImageResource(R.drawable.kanta_soundfont_engine_highlight);
    engineHighlight.setScaleType(ImageView.ScaleType.FIT_CENTER);
    engineHighlight.setAdjustViewBounds(true);
    engineHighlight.setContentDescription(
        "KANTA SoundFont engine highlights: multi-voice chorus, parametric reverb, "
            + "MIDI expression and Roland GS support.");
    engineHighlight.setBackground(getDrawable(R.drawable.bg_pack_card));
    engineHighlight.setPadding(dp(6), dp(6), dp(6), dp(6));
    LinearLayout.LayoutParams highlightParams = new LinearLayout.LayoutParams(-1, dp(204));
    highlightParams.bottomMargin = dp(10);
    root.addView(engineHighlight, highlightParams);

    // PLAYBACK EFFECTS — GS reverb/chorus presets (opt-in over the engine's
    // stock levels) with the advanced custom-parameter panel under the pickers.
    root.addView(soundFontSectionLabel("PLAYBACK EFFECTS"));
    Button karaokeEffects = menuAction(
        session.reverbPreset() == 3 && session.chorusPreset() == 1
            ? "Karaoke effects: On" : "Enable karaoke effects",
        R.drawable.kanta_submenu_check, () -> {
          boolean enabled = session.reverbPreset() == 3 && session.chorusPreset() == 1;
          session.setReverbPreset(enabled ? -1 : 3);
          session.setChorusPreset(enabled ? -1 : 1);
          render();
        });
    karaokeEffects.setTag("kanta.soundfont.effects.quick-toggle");
    karaokeEffects.setContentDescription(
        "Enable or turn off Hall 1 reverb and Chorus 2 for a fuller karaoke sound.");
    karaokeEffects.setTooltipText(
        "Turns Hall 1 reverb and Chorus 2 on or off. Choose your own presets below anytime.");
    root.addView(karaokeEffects);
    root.addView(effectPresetRow("REVERB", EFFECTS_REVERB_LABELS,
        effectSelection(session.reverbEffectMode(), session.reverbPreset()), i -> {
          session.setReverbPreset(i == 0 ? -1 : i - 1);
          render();
        }));
    root.addView(effectPresetRow("CHORUS", EFFECTS_CHORUS_LABELS,
        effectSelection(session.chorusEffectMode(), session.chorusPreset()), i -> {
          session.setChorusPreset(i == 0 ? -1 : i - 1);
          render();
        }));
    root.addView(customEffectsPanel());

    // MY SOUNDFONTS — every imported bank, switchable in place.
    root.addView(soundFontSectionLabel("MY SOUNDFONTS"));
    if (session.soundFonts.isEmpty()) {
      root.addView(text("No custom banks yet. Import one below.", 13, KantaTheme.TEXT_MUTED));
    }
    for (LibraryRepository.SoundFontEntry bank : session.soundFonts) {
      LinearLayout item = row();
      item.setBackground(getDrawable(R.drawable.bg_pack_card));
      item.setPadding(dp(14), dp(12), dp(14), dp(12));
      LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
      itemParams.bottomMargin = dp(10);
      item.addView(
          text(bank.name, 14, KantaTheme.TEXT_PRIMARY),
          new LinearLayout.LayoutParams(0, -2, 1));
      boolean active = bank.fileName.equals(session.activeSoundFontFileName());
      if (active) item.addView(text("ACTIVE", 12, CYAN));
      else item.addView(menuAction("Use", R.drawable.kanta_submenu_check, () -> session.selectSoundFont(bank.fileName)));
      if (LibraryRepository.removableSoundFont(bank.fileName)) {
        Button remove = menuAction("Remove", R.drawable.kanta_submenu_remove, () ->
            confirmImportedRemoval("Remove " + bank.name + "?", "Your original file stays unchanged."
                + (active ? " The next available SoundFont becomes active." : ""),
                () -> session.deleteSoundFont(bank.fileName, this::showRemovalResult)));
        remove.setContentDescription("Remove SoundFont " + bank.name);
        remove.setEnabled(session.canRemoveLibraryContent());
        item.addView(remove);
      }
      root.addView(item, itemParams);
    }

    // IMPORT
    Button sfImport = menuAction("+ Import SoundFont", R.drawable.kanta_submenu_add_list,
        () -> chooseSoundFontFile());
    sfImport.setEnabled(session.ready && !session.importing);
    root.addView(sfImport);
    importProgress.addTo(this, soundFonts, ImportProgressPanel.SOUNDFONT, this::cancelInlineImport);

    // RECOMMENDED — the bundled offline banks.
    root.addView(soundFontSectionLabel("RECOMMENDED"));
    root.addView(soundFontPackCard("FluidR3 GM", "~148 MB",
        "Download FluidR3 GM (~148 MB)", () -> downloadFluidR3GM()));
    root.addView(soundFontPackCard("MuseScore General", "~216 MB",
        "Download MuseScore General (~216 MB)", () -> downloadMuseScoreGeneral()));
    root.addView(soundFontPackCard("SGM-v2.01 Yamaha Grand", "~528 MB",
        "Download SGM-v2.01 Yamaha Grand (~528 MB)", () -> downloadSGMv201()));

    // SECURITY / details footer — local-only note with a shield cue.
    TextView footer = text(getString(R.string.menu_soundfont_details), 12, KantaTheme.TEXT_SECONDARY);
    footer.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_shield_check, 0, 0, 0);
    footer.setCompoundDrawablePadding(dp(8));
    footer.setPadding(dp(14), dp(12), dp(14), dp(12));
    footer.setBackground(getDrawable(R.drawable.bg_pack_card));
    LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    footerParams.topMargin = dp(16);
    footer.setLayoutParams(footerParams);
    root.addView(footer);

  }

  private TextView soundFontSectionLabel(String label) {
    TextView t = text(label, 11, CYAN);
    t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    t.setLetterSpacing(0.12f);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    p.topMargin = dp(16);
    t.setLayoutParams(p);
    return t;
  }

  private static final String[] EFFECTS_REVERB_LABELS =
      {"None", "Room 1", "Room 2", "Room 3", "Hall 1", "Hall 2", "Plate", "Delay", "Panning"};
  private static final String[] EFFECTS_CHORUS_LABELS =
      {"None", "Chorus 1", "Chorus 2", "Chorus 3", "Chorus 4", "Feedback", "Flanger", "Short Delay", "Short Delay FB"};

  /** One GS preset picker: "None" (engine defaults) plus the engine's eight preset slots. */
  private int effectSelection(int mode, int preset) {
    if (mode == 0) return 0;
    return mode == 1 && preset >= 0 ? preset + 1 : -1;
  }

  private View effectPresetRow(String name, String[] labels, int selected, java.util.function.IntConsumer pick) {
    LinearLayout card = row();
    card.setBackground(getDrawable(R.drawable.bg_pack_card));
    card.setPadding(dp(14), dp(12), dp(14), dp(12));
    LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    cardParams.bottomMargin = dp(10);
    card.setLayoutParams(cardParams);
    TextView title = text(name, 13, KantaTheme.TEXT_PRIMARY);
    title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    card.addView(title);
    GridLayout chips = new GridLayout(this);
    chips.setColumnCount(3);
    chips.setUseDefaultMargins(false);
    final float density = getResources().getDisplayMetrics().density;
    for (int i = 0; i < labels.length; i++) {
      final int index = i;
      TextView chip = text(labels[i], 11, i == selected ? 0xFF041024 : KantaTheme.TEXT_SECONDARY);
      chip.setGravity(Gravity.CENTER);
      chip.setPadding(dp(4), dp(7), dp(4), dp(7));
      chip.setMinHeight(dp(36));
      chip.setBackground(KantaTheme.backgroundDrawable(
          i == selected ? 0xFF67E8F9 : 0xFF16325C, 999, 0xFF253659, 1, density));
      chip.setClickable(true);
      chip.setFocusable(true);
      String description = effectTooltip(name, labels[i]);
      chip.setContentDescription(name + " " + labels[i] + ". " + description);
      chip.setTooltipText(description);
      chip.setOnClickListener(v -> pick.accept(index));
      GridLayout.Spec column = GridLayout.spec(i % 3, 1f);
      GridLayout.Spec row = GridLayout.spec(i / 3);
      GridLayout.LayoutParams p = new GridLayout.LayoutParams(row, column);
      p.width = 0;
      p.setMargins(dp(3), dp(3), dp(3), dp(3));
      chips.addView(chip, p);
    }
    card.addView(chips, new LinearLayout.LayoutParams(-1, -2));
    return card;
  }

  private String effectTooltip(String name, String label) {
    if ("REVERB".equals(name)) {
      switch (label) {
        case "None": return "No added room echo.";
        case "Room 1": return "A light, natural room sound.";
        case "Room 2": return "A warmer, fuller room sound.";
        case "Room 3": return "A deeper room ambience.";
        case "Hall 1": return "A spacious concert-hall feel.";
        case "Hall 2": return "A larger, longer hall echo.";
        case "Plate": return "A bright, smooth studio shimmer.";
        case "Delay": return "A clear, rhythmic echo.";
        default: return "A stereo echo that moves across the sound.";
      }
    }
    switch (label) {
      case "None": return "No added chorus or doubling.";
      case "Chorus 1": return "A gentle, warm vocal doubling.";
      case "Chorus 2": return "A wider, richer vocal doubling.";
      case "Chorus 3": return "A deeper, more shimmering chorus.";
      case "Chorus 4": return "A quicker, brighter chorus.";
      case "Feedback": return "A more resonant, repeating effect.";
      case "Flanger": return "A sweeping, jet-like tone.";
      case "Short Delay": return "A subtle, close doubled sound.";
      default: return "A short doubled sound with extra repeats.";
    }
  }

  /** Custom (advanced) effect parameters; a step switches that effect into custom mode. */
  private View customEffectsPanel() {
    LinearLayout card = column();
    card.setBackground(getDrawable(R.drawable.bg_pack_card));
    card.setPadding(dp(14), dp(12), dp(14), dp(12));
    LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    cardParams.bottomMargin = dp(10);
    card.setLayoutParams(cardParams);
    TextView header = text("CUSTOM (ADVANCED)", 11, CYAN);
    header.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    header.setLetterSpacing(0.12f);
    card.addView(header);

    LinearLayout limiterRow = row();
    limiterRow.addView(text("Output limiter", 13, KantaTheme.TEXT_PRIMARY),
        new LinearLayout.LayoutParams(0, -2, 1));
    Switch limiter = new Switch(this);
    limiter.setText(R.string.soundfont_limiter_on);
    limiter.setTextSize(12);
    limiter.setChecked(session.limiterEnabled());
    limiter.setContentDescription("Output limiter, off by default");
    limiter.setOnCheckedChangeListener((button, checked) -> session.setLimiterEnabled(checked));
    limiterRow.addView(limiter);
    card.addView(limiterRow);

    LinearLayout predelayRow = row();
    TextView predelayLabel = text("Reverb pre-delay", 13, KantaTheme.TEXT_PRIMARY);
    predelayRow.addView(predelayLabel, new LinearLayout.LayoutParams(dp(116), -2));
    SeekBar predelay = new SeekBar(this);
    predelay.setMax(100);
    predelay.setProgress(Math.round(session.reverbPredelay()));
    predelay.setContentDescription("Reverb pre-delay in milliseconds");
    predelay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
        predelayLabel.setText(getString(R.string.soundfont_reverb_predelay, value));
      }
      @Override public void onStartTrackingTouch(SeekBar bar) { }
      @Override public void onStopTrackingTouch(SeekBar bar) {
        session.setReverbPredelay(bar.getProgress());
      }
    });
    predelayRow.addView(predelay, new LinearLayout.LayoutParams(0, -2, 1));
    card.addView(predelayRow);

    final float[] c = session.chorusCustom();
    final float[] r = session.reverbCustom();
    card.addView(effectStepper("Chorus voices", fmtEffect(c[0], true), d ->
        session.setChorusCustom((int) (c[0] + d), c[1], c[2], c[3], (int) c[4])));
    card.addView(effectStepper("Chorus level", fmtEffect(c[1], false), d ->
        session.setChorusCustom((int) c[0], c[1] + d * 0.05f, c[2], c[3], (int) c[4])));
    card.addView(effectStepper("Chorus speed", fmtEffect(c[2], false), d ->
        session.setChorusCustom((int) c[0], c[1], c[2] + d * 0.1f, c[3], (int) c[4])));
    card.addView(effectStepper("Chorus depth", fmtEffect(c[3], true), d ->
        session.setChorusCustom((int) c[0], c[1], c[2], c[3] + d, (int) c[4])));
    card.addView(effectStepper("Chorus type", fmtEffect(c[4], true), d ->
        session.setChorusCustom((int) c[0], c[1], c[2], c[3], (int) (c[4] + d))));
    card.addView(effectStepper("Reverb room", fmtEffect(r[0], false), d ->
        session.setReverbCustom(r[0] + d * 0.05f, r[1], r[2], r[3])));
    card.addView(effectStepper("Reverb damp", fmtEffect(r[1], false), d ->
        session.setReverbCustom(r[0], r[1] + d * 0.05f, r[2], r[3])));
    card.addView(effectStepper("Reverb width", fmtEffect(r[2], true), d ->
        session.setReverbCustom(r[0], r[1], r[2] + d * 5f, r[3])));
    card.addView(effectStepper("Reverb level", fmtEffect(r[3], false), d ->
        session.setReverbCustom(r[0], r[1], r[2], r[3] + d * 0.05f)));
    return card;
  }

  private String fmtEffect(float v, boolean whole) {
    return whole
        ? String.format(java.util.Locale.ROOT, "%.0f", v)
        : String.format(java.util.Locale.ROOT, "%.2f", v);
  }

  private View effectStepper(String label, String value, java.util.function.Consumer<Integer> onStep) {
    LinearLayout line = row();
    line.addView(text(label, 13, KantaTheme.TEXT_PRIMARY), new LinearLayout.LayoutParams(0, -2, 1));
    ph.kanta.reborn.ui.components.KantaStepper stepper =
        new ph.kanta.reborn.ui.components.KantaStepper(this);
    stepper.setValue(value);
    stepper.setOnChangeListener(new ph.kanta.reborn.ui.components.KantaStepper.OnChangeListener() {
      @Override public void onDecrement() {
        onStep.accept(-1);
        render();
      }
      @Override public void onIncrement() {
        onStep.accept(1);
        render();
      }
    });
    line.addView(stepper);
    return line;
  }

  private LinearLayout soundFontPackCard(String name, String size, String downloadLabel, Runnable download) {
    LinearLayout card = column();
    card.setBackground(getDrawable(R.drawable.bg_pack_card));
    card.setPadding(dp(14), dp(12), dp(14), dp(12));
    card.addView(text(name, 15, KantaTheme.TEXT_PRIMARY));
    card.addView(text(size, 12, KantaTheme.TEXT_SECONDARY));
    card.addView(menuAction(downloadLabel, R.drawable.ic_download, download));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    p.bottomMargin = dp(10);
    card.setLayoutParams(p);
    return card;
  }

  private void chooseSoundFontFile() {
    if (!session.canRemoveLibraryContent()) return;
    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        .setType("*/*");
    startActivityForResult(picker, IMPORT_SOURCE_SOUNDFONT);
  }

  private void songbookExports(LinearLayout parent) {
    LinearLayout exports = MenuSurface.section(parent, getString(R.string.menu_songbook_exports));
    exports.addView(menuAction("Export private Songbook", R.drawable.kanta_submenu_share, () -> export(true)));
    exports.addView(menuAction("Export song list (CSV)", R.drawable.kanta_submenu_copy, () -> export(false)));
  }

  private String playlistLabel(LibraryRepository.SavedSet set) {
    int size = set.songs.size();
    return getString(R.string.playlist_summary, set.name,
        getResources().getQuantityString(R.plurals.playlist_song_count, size, size));
  }

  private void choosePlaylistForSong(Song song) {
    List<LibraryRepository.SavedSet> sets = session.savedSets;
    AlertDialog.Builder picker = new AlertDialog.Builder(this)
        .setTitle(R.string.playlist_add)
        .setPositiveButton(R.string.playlist_create_new, (dialog, which) -> namePlaylist(song))
        .setNegativeButton(android.R.string.cancel, null);
    if (sets.isEmpty()) {
      picker.setMessage(R.string.playlist_none);
    } else {
      String[] labels = new String[sets.size()];
      for (int i = 0; i < labels.length; i++) labels[i] = playlistLabel(sets.get(i));
      picker.setItems(labels, (dialog, which) -> addPlaylistSong(sets.get(which).id, song));
    }
    constrainDialog(picker.show());
  }

  /** Adds a track to the Default playlist, a custom playlist, or a new named one. */
  private void offerAddToPlaylist(Song song) {
    if (!session.ready) return;
    List<LibraryRepository.SavedSet> sets = session.savedSets;
    LibraryRepository.SavedSet defaultSet = null;
    for (LibraryRepository.SavedSet set : sets)
      if ("default".equalsIgnoreCase(set.name)) { defaultSet = set; break; }
    final LibraryRepository.SavedSet defaultRef = defaultSet;
    ArrayList<String> labels = new ArrayList<>();
    ArrayList<Runnable> actions = new ArrayList<>();
    labels.add("Default playlist");
    actions.add(() -> {
      if (defaultRef == null) session.createPlaylist("Default", song, this::showPlaylistResult);
      else session.addToPlaylist(defaultRef.id, song, this::showPlaylistResult);
    });
    for (LibraryRepository.SavedSet set : sets) {
      if (defaultSet != null && set.id.equals(defaultSet.id)) continue;
      final String setId = set.id;
      labels.add(set.name);
      actions.add(() -> session.addToPlaylist(setId, song, this::showPlaylistResult));
    }
    labels.add("New playlist…");
    actions.add(() -> namePlaylist(song));
    String[] shown = labels.toArray(new String[0]);
    constrainDialog(new AlertDialog.Builder(this)
        .setTitle("Add " + song.title + " to")
        .setItems(shown, (dialog, which) -> actions.get(which).run())
        .setNegativeButton(android.R.string.cancel, null)
        .show());
  }

  private byte[] pendingSongbookBytes;

  /** Number, title and singer for every track, as a PDF the songbook screen can host. */
  private void offerGenerateSongbook(MusicSource source) {
    if (!session.ready || source.tracks.isEmpty()) return;
    AlertDialog dialog = constrainDialog(new AlertDialog.Builder(this)
        .setTitle("Generate songbook · " + source.name)
        .setMessage(source.tracks.size() + (source.tracks.size() == 1 ? " song" : " songs")
            + " — number, title and singer on each line.")
        .setNeutralButton("Download PDF", null)
        .setPositiveButton("Add to KANTA Songbook", null)
        .setNegativeButton(android.R.string.cancel, null)
        .show());
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      dialog.dismiss();
      generateSongbook(source, false);
    });
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
      dialog.dismiss();
      generateSongbook(source, true);
    });
  }

  private void generateSongbook(MusicSource source, boolean download) {
    if (!session.ready || source.tracks.isEmpty()) return;
    session.io.execute(() -> {
      try {
        byte[] bytes = ph.kanta.reborn.core.SongbookPdf.build(source.name, source.tracks);
        final byte[] captured = bytes;
        handler.post(() -> {
          if (isDestroyed()) return;
          if (download) {
            pendingSongbookBytes = captured;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_TITLE,
                    songbookFileName(source.name) + ".pdf");
            startActivityForResult(intent, SONGBOOK_PDF);
          } else {
            pdfSongbooks.addGenerated(source.name, captured,
                status -> Toast.makeText(this, status, Toast.LENGTH_LONG).show());
          }
        });
      } catch (Exception failure) {
        handler.post(() -> {
          if (!isDestroyed())
            Toast.makeText(this, "Could not generate the songbook.", Toast.LENGTH_LONG).show();
        });
      }
    });
  }

  private static String songbookFileName(String name) {
    String clean = name.replaceAll("[^A-Za-z0-9 _-]", "").trim();
    return clean.isEmpty() ? "KANTA-Songbook" : clean.replace(' ', '-');
  }

  private void writeSongbookPdf(Uri uri) {
    byte[] bytes = pendingSongbookBytes;
    pendingSongbookBytes = null;
    if (bytes == null || uri == null) return;
    session.io.execute(() -> {
      try (java.io.OutputStream output = getContentResolver().openOutputStream(uri)) {
        if (output == null) throw new java.io.IOException("No stream");
        output.write(bytes);
        handler.post(() -> {
          if (!isDestroyed())
            Toast.makeText(this, "Songbook PDF saved.", Toast.LENGTH_LONG).show();
        });
      } catch (Exception failure) {
        handler.post(() -> {
          if (!isDestroyed())
            Toast.makeText(this, "Could not save the songbook PDF.", Toast.LENGTH_LONG).show();
        });
      }
    });
  }

  private void namePlaylist(Song firstSong) {
    if (!session.foreground) return;
    EditText name = new EditText(this);
    name.setHint(R.string.playlist_name);
    name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    name.setSingleLine(true);
    name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(LibraryRepository.PLAYLIST_NAME_LIMIT)});
    LinearLayout fields = column();
    fields.setPadding(dp(24), 0, dp(24), 0);
    fields.addView(name);
    AlertDialog dialog = constrainDialog(new AlertDialog.Builder(this)
        .setTitle(R.string.playlist_create)
        .setView(fields)
        .setPositiveButton(R.string.playlist_create_action, null)
        .setNegativeButton(android.R.string.cancel, null)
        .show());
    Runnable create = () -> {
      String entered = name.getText().toString().trim();
      if (entered.isEmpty()) {
        name.setError(getString(R.string.playlist_name_required));
        return;
      }
      if (!session.foreground) return;
      dialog.dismiss();
      session.createPlaylist(entered, firstSong, this::showPlaylistResult);
    };
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> create.run());
    name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    name.setOnEditorActionListener((view, action, event) -> {
      if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
      create.run();
      return true;
    });
    name.requestFocus();
  }

  private String playlistSongLabel(Song song) {
    return song.code.isEmpty() ? song.title
        : getString(R.string.library_controls_song_picker_row, song.code, song.title);
  }

  private void showPlaylist(LibraryRepository.SavedSet set) {
    Set<String> wanted = new HashSet<>(set.songs);
    Map<String, Song> available = new HashMap<>();
    for (Song song : session.songs) if (wanted.contains(song.id)) available.put(song.id, song);
    List<String> titles = new ArrayList<>();
    for (String id : set.songs) {
      Song song = available.get(id);
      if (song != null) titles.add(playlistSongLabel(song));
    }
    AlertDialog.Builder details = new AlertDialog.Builder(this)
        .setTitle(set.name)
        .setPositiveButton(R.string.playlist_add_songs, (dialog, which) -> searchPlaylistSongs(set))
        .setNegativeButton(android.R.string.cancel, null);
    if (titles.isEmpty()) {
      details.setMessage(set.songs.isEmpty() ? R.string.playlist_empty : R.string.playlist_unavailable);
    } else {
      details.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, titles), null)
          .setNeutralButton(R.string.playlist_reserve_all, (dialog, which) -> {
            if (session.foreground) {
              session.loadSet(set);
              showPlaylistResult(session.message);
            }
          });
    }
    constrainDialog(details.show());
  }

  private void searchPlaylistSongs(LibraryRepository.SavedSet set) {
    EditText query = new EditText(this);
    query.setHint(R.string.playlist_search_hint);
    query.setInputType(InputType.TYPE_CLASS_TEXT);
    query.setSingleLine(true);
    TextView status = text(getString(R.string.playlist_search_hint), 14, KantaTheme.TEXT_SECONDARY);
    ListView results = new ListView(this);
    ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
    results.setAdapter(adapter);
    LinearLayout fields = column();
    fields.setPadding(dp(16), 0, dp(16), 0);
    fields.addView(query);
    fields.addView(status);
    fields.addView(results, new LinearLayout.LayoutParams(-1, Math.min(dp(280),
        Math.round(getResources().getDisplayMetrics().heightPixels * .42f))));
    AlertDialog dialog = constrainDialog(new AlertDialog.Builder(this)
        .setTitle(getString(R.string.playlist_search_title, set.name))
        .setView(fields)
        .setNegativeButton(android.R.string.cancel, null)
        .show());
    List<Song> shown = new ArrayList<>();
    results.setOnItemClickListener((parent, view, position, id) -> addPlaylistSong(set.id, shown.get(position)));
    class PlaylistSearch implements TextWatcher {
      private static final int RESULT_LIMIT = 50;
      private Future<?> lookup;
      private int generation;

      private void cancel() {
        generation++;
        if (lookup != null) lookup.cancel(true);
      }

      @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
      @Override public void afterTextChanged(Editable input) {
        cancel();
        int token = generation;
        String requested = input.toString().trim();
        shown.clear();
        adapter.clear();
        status.setVisibility(View.VISIBLE);
        status.setText(requested.isEmpty() ? R.string.playlist_search_hint : R.string.stage_search_preview_loading);
        if (requested.isEmpty()) return;
        List<Song> catalog = session.songs;
        lookup = searchWorker.submit(() -> {
          List<Song> found = new ArrayList<>();
          boolean numeric = SongCodes.isDigits(requested);
          String[] terms = numeric ? null : Song.searchTerms(requested);
          for (Song song : catalog) {
            if (Thread.currentThread().isInterrupted()) return;
            if (numeric ? song.numericPreviewRank(requested) < 0 : !song.matchesTerms(terms)) continue;
            found.add(song);
            if (found.size() > RESULT_LIMIT) break;
          }
          handler.post(() -> {
            if (token != generation || !dialog.isShowing()) return;
            boolean more = found.size() > RESULT_LIMIT;
            if (more) found.remove(RESULT_LIMIT);
            shown.addAll(found);
            List<String> labels = new ArrayList<>(found.size());
            for (Song song : found) labels.add(playlistSongLabel(song));
            adapter.addAll(labels);
            status.setVisibility(found.isEmpty() || more ? View.VISIBLE : View.GONE);
            status.setText(more ? R.string.playlist_search_more : R.string.stage_search_preview_empty);
          });
        });
      }
    }
    PlaylistSearch search = new PlaylistSearch();
    query.addTextChangedListener(search);
    dialog.setOnDismissListener(closed -> {
      query.removeTextChangedListener(search);
      search.cancel();
    });
    query.requestFocus();
  }

  private void addPlaylistSong(String playlistId, Song song) {
    if (session.foreground) session.addToPlaylist(playlistId, song, this::showPlaylistResult);
  }

  private void showPlaylistResult(String status) {
    if (session.foreground && !isFinishing() && !isDestroyed())
      Toast.makeText(this, status, Toast.LENGTH_SHORT).show();
  }

  private void confirmImportedRemoval(String title, String detail, Runnable confirmed) {
    constrainDialog(new AlertDialog.Builder(this).setTitle(title).setMessage(detail)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.label_remove, (dialog, which) -> confirmed.run()).show());
  }

  private void showRemovalResult(String status) {
    if (!isFinishing() && !isDestroyed()) Toast.makeText(this, status, Toast.LENGTH_LONG).show();
  }

  private void downloadFluidR3GM() {
    showDownloadProgress("FluidR3 GM", session::downloadFluidR3GM);
  }

  private void downloadMuseScoreGeneral() {
    showDownloadProgress("MuseScore General", session::downloadMuseScoreGeneral);
  }

  private void downloadSGMv201() {
    showDownloadProgress("SGM-v2.01 Yamaha Grand", session::downloadSGMv201);
  }

  private String formatBytes(long bytes) {
    if (bytes < 1024) return bytes + " B";
    if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
    if (bytes < 1024 * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    return String.format(Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
  }

  private String readAssetText(String assetName) {
    try (java.io.InputStream is = getAssets().open(assetName);
         java.io.InputStreamReader isr = new java.io.InputStreamReader(is, java.nio.charset.StandardCharsets.UTF_8);
         java.io.BufferedReader br = new java.io.BufferedReader(isr)) {
      StringBuilder sb = new StringBuilder();
      String line;
      while ((line = br.readLine()) != null) {
        sb.append(line).append("\n");
      }
      return sb.toString();
    } catch (Exception e) {
      return "License file not found: " + assetName;
    }
  }

  private void showDownloadProgress(String name, Runnable downloadAction) {
    android.app.ProgressDialog dialog = new android.app.ProgressDialog(this);
    dialog.setTitle("Downloading " + name);
    dialog.setMessage("Preparing download...");
    dialog.setIndeterminate(true);
    dialog.setCancelable(false);
    dialog.show();
    session.setDownloadProgressListener(new SessionController.DownloadProgressListener() {
      @Override public void onProgress(String message) {
        runOnUiThread(() -> {
          if (dialog.isShowing()) dialog.setMessage(message);
        });
      }
      @Override public void onComplete(boolean success, String message) {
        runOnUiThread(() -> {
          dialog.dismiss();
          constrainDialog(new android.app.AlertDialog.Builder(MainActivity.this)
              .setTitle(success ? "Download Complete" : "Download Failed")
              .setMessage(message)
              .setPositiveButton("OK", null)
              .show());
        });
      }
    });
    downloadAction.run();
  }
  private void nameSet(boolean played) {
    ArrayList<Song> songs = new ArrayList<>();
    if (played) songs.addAll(session.played);
    else for (ReservationQueue.Entry e : session.queue.snapshot()) songs.add(e.song);
    if (songs.isEmpty()) {
      constrainDialog(new AlertDialog.Builder(this)
          .setMessage(
              played
                  ? "Finish a song first to save the songs you sang."
                  : "Reserve songs first to save a playlist.")
          .setPositiveButton("OK", null)
          .show());
      return;
    }
    EditText name = new EditText(this);
    name.setHint("Set name");
    constrainDialog(new AlertDialog.Builder(this)
        .setTitle(played ? "Save Favorites" : "Save playlist")
        .setView(name)
        .setPositiveButton("Save", (d, w) -> session.saveSet(name.getText().toString(), songs))
        .setNegativeButton("Cancel", null)
        .show());
  }

  void toggleMonitoring() {
    if (session.monitor.enabled()) {
      session.stopMonitor();
      return;
    }
    if (pendingMonitorOutput != null) {
      clearMonitorSetup();
      refreshMicrophoneReading();
      return;
    }
    if (!session.foreground || microphonePermissionPending || monitorOutputDialog != null) return;
    List<android.media.AudioDeviceInfo> outputs = session.monitor.outputs();
    if (outputs.isEmpty()) {
      showVoiceNotice(true, "Connect wired or USB headphones, an audio interface or a Bluetooth"
          + " headset. Phone and Bluetooth speakers are not supported.");
      return;
    }
    String[] labels = new String[outputs.size()];
    for (int i = 0; i < labels.length; i++) {
      String label =
          outputs.get(i).getProductName().toString().replaceAll("[\\p{Cntrl}]", " ").trim();
      labels[i] =
          label.isEmpty()
              ? "Wired / USB / Bluetooth output"
              : label.substring(0, Math.min(80, label.length()));
    }
    monitorOutputDialog = new AlertDialog.Builder(this)
        .setTitle("Choose your headphones")
        .setItems(labels, (dialog, selected) -> {
          if (!session.foreground) return;
          android.media.AudioDeviceInfo output = outputs.get(selected);
          if (MicrophoneMonitor.communication(output) && !session.allowsBluetoothMonitoring()) {
            showVoiceNotice(true, "Bluetooth voice playback is available between songs. Use wired"
                + " or USB headphones during songs.");
            return;
          }
          if (session.microphone.capturing()) {
            session.startMonitor(output);
          } else {
            pendingMonitorOutput = output;
            session.setMonitorNotice(null);
            if (!session.microphone.enabled()) startMicrophoneWithPermission();
            refreshMicrophoneReading();
          }
        })
        .setNegativeButton("Cancel", null)
        .create();
    monitorOutputDialog.setOnDismissListener(dialog -> monitorOutputDialog = null);
    monitorOutputDialog.show();
    constrainDialog(monitorOutputDialog);
  }

  private void clearMonitorSetup() {
    pendingMonitorOutput = null;
    if (monitorOutputDialog != null) monitorOutputDialog.dismiss();
  }

  private void finishMonitorSetup() {
    if (pendingMonitorOutput == null || microphonePermissionPending || !session.foreground) return;
    if (session.microphone.capturing()) {
      android.media.AudioDeviceInfo output = pendingMonitorOutput;
      pendingMonitorOutput = null; // startMonitor can publish synchronously.
      session.startMonitor(output);
    } else if (!session.microphone.enabled()) {
      pendingMonitorOutput = null;
      session.setMonitorNotice("Microphone did not start. Check microphone access and try again.");
    }
  }

  private void showVoiceNotice(boolean monitor, String notice) {
    if (monitor) session.setMonitorNotice(notice);
    else session.setMicrophoneNotice(notice);
    session.publish();
    if (micVoiceScreen == null) Toast.makeText(this, notice, Toast.LENGTH_LONG).show();
  }

  private void chooseMicrophoneInput() {
    if (!session.foreground || microphonePermissionPending || microphoneInputDialog != null) return;
    List<android.media.AudioDeviceInfo> inputs = session.microphone.inputs();
    String[] labels = new String[inputs.size() + 1];
    labels[0] = "Automatic (Android chooses)";
    for (int i = 0; i < inputs.size(); i++) labels[i + 1] = MicrophoneInput.deviceLabel(inputs.get(i));
    microphoneInputDialog = new AlertDialog.Builder(this)
        .setTitle("Choose microphone")
        .setItems(labels, (dialog, selected) -> {
          if (!session.foreground) return;
          clearMonitorSetup();
          session.selectMicrophone(selected == 0 ? null : inputs.get(selected - 1));
        })
        .setNegativeButton("Cancel", null).create();
    microphoneInputDialog.setOnDismissListener(dialog -> microphoneInputDialog = null);
    microphoneInputDialog.show();
    constrainDialog(microphoneInputDialog);
  }

  void toggleMicrophone() {
    if (session.microphone.enabled()) {
      clearMonitorSetup();
      session.stopMicrophone();
      return;
    }
    startMicrophoneWithPermission();
  }

  private void startMicrophoneWithPermission() {
    if (!session.foreground || microphonePermissionPending) return;
    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      microphonePermissionPending = true;
      refreshMicrophoneReading();
      requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, MICROPHONE);
      return;
    }
    session.startMicrophone();
  }

  private void refreshMicrophoneReading() {
    if (micVoiceScreen != null && MENU_VOICE_SCORING.equals(tab)) {
      MicrophoneInput.Reading reading = session.microphone.reading();
      micVoiceScreen.setInputControls(session.microphone.gainDb(), session.microphone.gateDb(),
          session.microphone.inputStatus(), session.microphone.clipping());
      micVoiceScreen.setInputLevel(
          (float) session.microphone.inputRms(),
          !session.microphone.enabled()
              ? "Microphone off"
              : !session.microphone.capturing()
                  ? "Starting microphone…"
                  : reading == null ? "Listening for input…" : "Microphone active");
      micVoiceScreen.setMicrophoneState(session.microphone.enabled(), session.microphone.capturing(),
          microphonePermissionPending, session.microphoneNotice);
      micVoiceScreen.setMonitorState(pendingMonitorOutput != null, session.monitor.enabled(),
          session.monitor.routeVerified(),
          session.monitor.audible(), session.monitor.gain(), session.monitor.maxGain(),
          session.monitor.mode().name(),
          session.monitorNotice);
      micVoiceScreen.setScoreState(session.scoringEnabled, session.scoreStatus());
      micVoiceScreen.setAutoTuneState(
          session.monitor.correctionEnabled(),
          session.monitor.correctionAvailable(),
          session.autoTunePreset().label(),
          session.autoTuneStrength());
      micVoiceScreen.setVocalState(session.vocalCaptureState());
    }
  }

  void toggleCamera() {
    if (camera.enabled()) {
      camera.stop();
      session.publish();
      return;
    }
    if (!session.foreground || cameraPermissionPending) return;
    if (checkSelfPermission(android.Manifest.permission.CAMERA)
        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      cameraPermissionPending = true;
      requestPermissions(new String[] {android.Manifest.permission.CAMERA}, CAMERA);
      return;
    }
    camera.start(fullscreen != null && fullscreen.isShowing() ? fullscreenStage : stagePresenter);
    session.publish();
  }

  boolean cameraStreaming() {
    return camera.streaming();
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
    super.onRequestPermissionsResult(request, permissions, grants);
    if (request == MICROPHONE) {
      if (!microphonePermissionPending) return;
      microphonePermissionPending = false;
      if (session.foreground
          && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
              == android.content.pm.PackageManager.PERMISSION_GRANTED) session.startMicrophone();
      else {
        boolean settingUpMonitor = pendingMonitorOutput != null;
        clearMonitorSetup();
        String notice = "Microphone permission was not granted. Local playback still works.";
        if (settingUpMonitor) session.setMonitorNotice(notice);
        showVoiceNotice(false, notice);
      }
      return;
    }
    if (request != CAMERA || !cameraPermissionPending) return;
    cameraPermissionPending = false;
    if (session.foreground
        && checkSelfPermission(android.Manifest.permission.CAMERA)
            == android.content.pm.PackageManager.PERMISSION_GRANTED) toggleCamera();
    else {
      session.message = "Camera permission was not granted. Your saved background is unchanged.";
      session.publish();
    }
  }

  private void showScenicVideoLibrary() {
    if (!session.ready || session.importing || !session.scenicLibraryAvailable()) return;
    LinearLayout list = column();
    list.setPadding(dp(12), dp(8), dp(12), dp(8));
    ScrollView scroll = new ScrollView(this);
    scroll.addView(list);
    AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.scenic_library_title)
        .setView(scroll).setNegativeButton(R.string.button_close, null).create();
    renderScenicVideoLibrary(list, dialog);
    dialog.show();
    constrainDialog(dialog);
  }

  private void renderScenicVideoLibrary(LinearLayout list, AlertDialog dialog) {
    list.removeAllViews();
    list.addView(sectionHeader("Scenic download"));
    list.addView(text(getString(R.string.scenic_library_intro), 14, KantaTheme.TEXT_SECONDARY));
    String status = session.scenicDownloadStatus();
    if (!status.isEmpty()) list.addView(text(status, 14, CYAN));
    Map<String, BgvLibrary.Entry> downloaded = new HashMap<>();
    for (BgvLibrary.Entry entry : session.scenicEntries()) downloaded.put(entry.id, entry);
    for (ph.kanta.reborn.core.bgv.ScenicClip clip : ph.kanta.reborn.core.bgv.ScenicCatalog.BUILT_IN) {
      BgvLibrary.Entry entry = downloaded.get(clip.id);
      list.addView(text(getString(R.string.scenic_library_details, clip.title, clip.credit,
          clip.licence, formatBytes(clip.expectedBytes)), 14, Color.WHITE));
      LinearLayout buttons = row();
      if (entry == null) {
        Button download = actionButton(getString(R.string.scenic_download), R.drawable.kanta_submenu_download, () -> {
          if (session.downloadScenic(clip.id, () -> {
            if (dialog.isShowing()) renderScenicVideoLibrary(list, dialog);
          })) renderScenicVideoLibrary(list, dialog);
        });
        download.setEnabled(!session.scenicDownloadInProgress());
        addWeighted(buttons, download);
      } else {
        addWeighted(buttons, actionButton(getString(R.string.scenic_use_video), R.drawable.kanta_submenu_video, () -> {
          camera.stop();
          session.importStage(Uri.fromFile(entry.file), true);
          dialog.dismiss();
        }));
        addWeighted(buttons, actionButton(getString(R.string.label_remove), R.drawable.kanta_submenu_remove, () -> {
          session.deleteScenic(entry.id);
          renderScenicVideoLibrary(list, dialog);
        }));
      }
      list.addView(buttons);
    }
  }

  private void loop() {
    // MENU_INTERMISSION owns a sibling fixed host instead of the global pageScroll.
    // The preview and rail stay put; only the selected panel scrolls.
    interludeEditorWorkspace();
  }

  private void partyPadsPage() {
    LinearLayout content = MenuSurface.section(body, getString(R.string.menu_sound_mix), R.drawable.kanta_submenu_volume);
    partyPadsPage = content;
    content.setTag("kanta.party-pads");

    View layout = LayoutInflater.from(this).inflate(R.layout.view_party_pads_redesigned, content, false);
    content.addView(layout);

    partyPadVolume = layout.findViewById(R.id.seekPartyVolume);
    partyPadVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar seek, int progress, boolean user) {
        if (user) session.partyVolumes(progress / 100f, session.party.loopVolume);
        TextView tv = layout.findViewById(R.id.tvPartyVolumePercent);
        tv.setText(getString(R.string.party_volume_percent, progress));
      }
      public void onStartTrackingTouch(SeekBar seek) {}
      public void onStopTrackingTouch(SeekBar seek) {}
    });

    final Runnable stopAllPartyAudio = session::stopParty;
    layout.findViewById(R.id.btnStopAllPartyAudio).setOnClickListener(ignored -> stopAllPartyAudio.run());
    View importClip = layout.findViewById(R.id.btnAddPartyClip);
    importClip.setTag("kanta.party-pads.import");
    importClip.setOnClickListener(v -> chooseMusic(true));
    importClip.setEnabled(session.ready && session.canRemoveLibraryContent());

    partyPadTriggers.clear();
    partyPadAssign.clear();
    partyPadReset.clear();
    partyPadSubs.clear();

    int[] tileIds = {R.id.padTilePadApplause, R.id.padTilePadCheering, R.id.padTilePadDrumRoll, R.id.padTilePadAirHorn, 
                    R.id.padTilePadLaughter, R.id.padTilePadTaDa, R.id.padTilePadDing, R.id.padTilePadSadTrombone};
    int[] assignIds = {R.id.btnAssignPadApplause, R.id.btnAssignPadCheering, R.id.btnAssignPadDrumRoll, R.id.btnAssignPadAirHorn, 
                      R.id.btnAssignPadLaughter, R.id.btnAssignPadTaDa, R.id.btnAssignPadDing, R.id.btnAssignPadSadTrombone};
    int[] subIds = {R.id.tvSubPadApplause, R.id.tvSubPadCheering, R.id.tvSubPadDrumRoll, R.id.tvSubPadAirHorn, 
                    R.id.tvSubPadLaughter, R.id.tvSubPadTaDa, R.id.tvSubPadDing, R.id.tvSubPadSadTrombone};
    int[] resetIds = {R.id.btnResetPadApplause, R.id.btnResetPadCheering, R.id.btnResetPadDrumRoll, R.id.btnResetPadAirHorn, 
                      R.id.btnResetPadLaughter, R.id.btnResetPadTaDa, R.id.btnResetPadDing, R.id.btnResetPadSadTrombone};

    for (int i = 0; i < 8; i++) {
      final int slot = i;
      View tile = layout.findViewById(tileIds[i]);
      // The runtime contract requires the pad trigger to be a Button; the
      // redesigned tile is a ConstraintLayout, so the trigger is a transparent
      // Button covering the whole tile (the card keeps the visual design).
      Button trigger = new Button(this);
      trigger.setAllCaps(false);
      trigger.setText("");
      trigger.setBackgroundColor(Color.TRANSPARENT);
      trigger.setMinWidth(0);
      trigger.setMinHeight(0);
      trigger.setPadding(0, 0, 0, 0);
      trigger.setTag("kanta.party-pad.trigger." + slot);
      trigger.setOnClickListener(v -> {
        tile.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70).withEndAction(() ->
            tile.animate().scaleX(1.0f).scaleY(1.0f).setDuration(70).start()).start();
        session.triggerPad(slot);
      });
      ((android.view.ViewGroup) tile).addView(trigger, new ConstraintLayout.LayoutParams(
          ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.MATCH_PARENT));

      ImageButton assign = layout.findViewById(assignIds[i]);
      assign.setTag("kanta.party-pad.assign." + slot);
      String title = PartySounds.TITLES.get(slot);
      assign.setOnClickListener(v -> chooseAudio(title, song -> session.assignPad(slot, song)));

      View reset = layout.findViewById(resetIds[i]);
      reset.setTag("kanta.party-pad.reset." + slot);
      reset.setOnClickListener(v -> session.resetPad(slot));
      // The trigger overlay is the tile's top-most child; keep the corner
      // controls above it or they never receive a touch.
      assign.bringToFront();
      reset.bringToFront();

      partyPadTriggers.add(trigger);
      partyPadAssign.add(assign);
      partyPadReset.add(reset);
      partyPadSubs.add((TextView) layout.findViewById(subIds[i]));
    }
    refreshPartyPadControls();
    content.addView(MenuSurface.detail(this, getString(R.string.intermission_pads_guide)));
  }


  /** One touchpad trigger: a tap plays the pad; refresh fills the label. */
  private Button partyPadTrigger(int slot, String tagPrefix) {
    Button trigger = menuButton(PartySounds.TITLES.get(slot), () -> session.triggerPad(slot));
    trigger.setTag(tagPrefix + slot);
    return trigger;
  }

  private void refreshPartyPadTrigger(View trigger, int slot, boolean showCustomLabel) {
    String title = PartySounds.TITLES.get(slot);
    String label = session.customPads[slot].isEmpty() ? title
        : getString(R.string.intermission_pad_custom, title);
    if (!TextUtils.equals(label, trigger.getContentDescription())) trigger.setContentDescription(label);
    if (trigger instanceof TextView && showCustomLabel && !TextUtils.equals(label, ((TextView) trigger).getText())) {
      ((TextView) trigger).setText(label);
    }
    trigger.setEnabled(session.party.ready(slot));
  }

  private void refreshPartyPadControls() {
    if (partyPadVolume != null) {
      partyPadVolume.setProgress(Math.round(session.party.sfxVolume * 100));
    }
    for (int slot = 0; slot < partyPadTriggers.size(); slot++) {
      // The redesigned trigger is a transparent full-tile overlay: the tile card
      // shows the pad name, so the overlay must never paint its own label on top.
      refreshPartyPadTrigger(partyPadTriggers.get(slot), slot, false);
      partyPadAssign.get(slot).setEnabled(!session.assigningPad);
      partyPadReset.get(slot).setVisibility(session.customPads[slot].isEmpty()
          ? View.GONE : View.VISIBLE);

      TextView sub = partyPadSubs.get(slot);
      if (session.customPads[slot].isEmpty()) {
        sub.setText(R.string.intermission_pad_default);
        sub.setTextColor(Color.parseColor("#94A3B8"));
      } else {
        String songTitle = "Custom Clip";
        for (Song s : session.songs) {
          if (s.id.equals(session.customPads[slot])) {
            songTitle = s.title;
            break;
          }
        }
        sub.setText(songTitle);
        sub.setTextColor(Color.parseColor("#38BDF8"));
      }
    }
  }

  private void showIntermissionGuide() {
    ScrollView scroll = new ScrollView(this);
    LinearLayout content = column();
    content.setPadding(dp(16), 0, dp(16), dp(8));
    scroll.addView(content);
    TextView live = text("", 15, ACCENT);
    live.setTag("kanta.intermissions.guide.status");
    content.addView(live);
    content.addView(sectionHeader(getString(R.string.intermission_music_heading)));
    content.addView(text(getString(R.string.intermission_music_guide), 15, KantaTheme.TEXT_PRIMARY));
    content.addView(sectionHeader(getString(R.string.intermission_removal_heading)));
    content.addView(text(getString(R.string.intermission_remove_guide), 15, KantaTheme.TEXT_PRIMARY));
    intermissionGuideState = live;
    refreshIntermissionState();
    AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.intermission_guide_button)
        .setView(scroll).setPositiveButton(R.string.button_close, null).create();
    intermissionGuide = dialog;
    dialog.setOnDismissListener(ignored -> {
      if (intermissionGuide == dialog) {
        intermissionGuide = null;
        intermissionGuideState = null;
      }
    });
    dialog.show();
    constrainDialog(dialog);
    scroll.post(() -> {
      int limit = Math.round(getResources().getDisplayMetrics().heightPixels * .60f);
      if (scroll.getHeight() > limit) {
        ViewGroup.LayoutParams params = scroll.getLayoutParams();
        params.height = limit;
        scroll.setLayoutParams(params);
      }
    });
  }

  private void refreshIntermissionState() {
    if (intermissionState == null && intermissionGuideState == null) return;
    String title = getString(R.string.intermission_bundled);
    if (!session.loopSongId.isEmpty()) {
      for (Song song : session.songs) {
        if (song.id.equals(session.loopSongId) && SessionController.isAudio(song)) {
          title = song.title;
          break;
        }
      }
    }
    int state = !session.loopEnabled ? R.string.intermission_music_off
        : session.party.loopPlaying() ? R.string.intermission_music_playing
        : !session.canRestorePlaybackSettings() ? R.string.intermission_music_waiting
        : session.auxiliaryInterrupted ? R.string.intermission_music_interrupted
        : R.string.intermission_music_idle;
    String status = getString(R.string.intermission_active_track, title) + "\n" + getString(state);
    if (intermissionState != null && !TextUtils.equals(intermissionState.getText(), status)) {
      intermissionState.setText(status);
    }
    if (intermissionGuideState != null && !TextUtils.equals(intermissionGuideState.getText(), status)) {
      intermissionGuideState.setText(status);
    }
  }

  private void chooseLyricFont() {
    // The bundled grid already shows every built-in face, so import is a plain
    // file picker: pick a TTF/OTF, it is linked in place and applied on the spot.
    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("*/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    startActivityForResult(picker, IMPORT_LYRIC_FONT);
  }

  private EditText legacyKeyInput(String hint, int digits) {
    EditText input = new EditText(this);
    input.setHint(hint);
    input.setContentDescription(hint);
    input.setSingleLine(true);
    input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
    input.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(digits)});
    input.setSaveEnabled(false);
    input.setSaveFromParentEnabled(false);
    input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    return input;
  }

  private static void clearLegacyKeyInput(EditText input) {
    android.text.Editable text = input.getText();
    text.replace(0, text.length(), new String(new char[text.length()]));
    text.clear();
  }

  /**
   * Tries every real entry of the bundled key table in order; the importer probes each
   * candidate against one record before the full import. Without a usable table (missing
   * asset, every entry still a placeholder) the user falls back to entering a key manually.
   */
  private void submitLegacyPair(Uri index, Uri blob,
      java.util.List<ph.kanta.reborn.core.legacy.LegacyImportKey> credentials) {
    if (session.importLegacyPair(index, blob, credentials)) {
      beginImportProgress(ImportProgressPanel.SHUBIDX);
      attachImportProgressListener();
    } else {
      Toast.makeText(this, "Import could not start. Please try again.", Toast.LENGTH_LONG).show();
    }
  }

  private void requestLegacyKey(Uri index, Uri blob) {
    if (legacyKeyDialog != null) legacyKeyDialog.dismiss();
    EditText keyInput = legacyKeyInput("Key: 64 hexadecimal digits", 64);
    EditText ivInput = legacyKeyInput("IV: 32 hexadecimal digits", 32);
    LinearLayout panel = column();
    panel.setPadding(dp(20), dp(8), dp(20), dp(8));
    panel.setSaveEnabled(false);
    panel.addView(text("Use only files you have permission to import. Enter the key and IV supplied "
        + "for your files. They are used for this import only and are not saved. "
        + "You will need to enter them again for another import.", 14, Color.WHITE));
    panel.addView(keyInput);
    panel.addView(ivInput);
    AlertDialog dialog = new AlertDialog.Builder(this)
        .setTitle("Unlock legacy files")
        .setView(panel)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Import", null)
        .create();
    legacyKeyDialog = dialog;
    dialog.setOnDismissListener(ignored -> {
      clearLegacyKeyInput(keyInput);
      clearLegacyKeyInput(ivInput);
      if (legacyKeyDialog == dialog) legacyKeyDialog = null;
    });
    if (dialog.getWindow() != null) {
      dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
    }
    dialog.show();
    constrainDialog(dialog);
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(ignored -> {
      ph.kanta.reborn.core.legacy.LegacyImportKey credentials;
      try {
        credentials = ph.kanta.reborn.core.legacy.LegacyImportKey.fromHex(
            keyInput.getText(), ivInput.getText());
      } catch (IllegalArgumentException invalid) {
        ivInput.setError("Enter a 64-digit key and a 32-digit IV using 0-9 and A-F.");
        return;
      }
      clearLegacyKeyInput(keyInput);
      clearLegacyKeyInput(ivInput);
      dialog.dismiss();
      submitLegacyPair(index, blob, java.util.Collections.singletonList(credentials));
    });
  }

  private void chooseMusic(boolean audioOnly) {
    if (!session.canRemoveLibraryContent()) return;
    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        .setType(audioOnly ? "audio/*" : "*/*")
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    startActivityForResult(picker, MUSIC);
  }

  private void chooseAudio(String title, java.util.function.Consumer<Song> selected) {
    List<Song> audio = new ArrayList<>();
    for (Song song : session.songs) if (SessionController.isAudio(song)) audio.add(song);
    if (audio.isEmpty()) {
      constrainDialog(new AlertDialog.Builder(this)
          .setTitle(title)
          .setMessage(R.string.intermission_pad_add_first)
          .setPositiveButton("OK", null)
          .show());
      return;
    }
    String[] names = audio.stream().map(song -> song.title).toArray(String[]::new);
    constrainDialog(new AlertDialog.Builder(this)
        .setTitle(title)
        .setItems(names, (dialog, index) -> selected.accept(audio.get(index)))
        .setNegativeButton("Cancel", null)
        .show());
  }

  private SeekBar volumeControl(
      LinearLayout target, String title, float initial, java.util.function.Consumer<Float> apply) {
    target.addView(MenuSurface.label(this, title, 16, Color.WHITE, false));
    SeekBar bar = ph.kanta.reborn.ui.KantaTheme.adjustmentSlider(this);
    bar.setMax(100);
    bar.setProgress(Math.round(initial * 100));
    bar.setContentDescription(title);
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar seek, int progress, boolean user) {
            if (user) apply.accept(progress / 100f);
          }

          public void onStartTrackingTouch(SeekBar seek) {
            draggingMenuSlider = true;
            draggingMenuSliderBar = seek;
          }

          public void onStopTrackingTouch(SeekBar seek) {
            draggingMenuSlider = false;
            draggingMenuSliderBar = null;
          }
        });
    target.addView(bar);
    return bar;
  }

  private boolean isBrowserActive() {
    return browserOverlay != null;
  }

  private void mountBrowser(ph.kanta.reborn.ui.StageBrowser browser) {
    if (browser == null || mainContent == null) return;
    closeFullscreen();
    browserOverlay = browser;
    retainedBrowser = null;
    browser.setOnCloseListener(this::closeBrowser);
    if (browser.getParent() instanceof ViewGroup) {
      ((ViewGroup) browser.getParent()).removeView(browser);
    }
    // Capture the app's real child visibility right before hiding it, so closeBrowser restores
    // the app to exactly this state. At mount time the children are always in their correct
    // state — the normal app state on first open, or the freshly-rendered state after a rotation
    // rebuild. This preserves per-widget state, most importantly that embeddedControls stays GONE
    // until the user expands it (forcing it VISIBLE would leave it visible with an unbound anchor
    // and crash the next setStageControlsExpanded).
    int childCount = mainContent.getChildCount();
    browserHiddenVisibilities = new int[childCount];
    for (int i = 0; i < childCount; i++) {
      browserHiddenVisibilities[i] = mainContent.getChildAt(i).getVisibility();
      mainContent.getChildAt(i).setVisibility(View.GONE);
    }
    // All siblings are hidden; fill both axes regardless of the parent's orientation.
    mainContent.addView(browser, new LinearLayout.LayoutParams(-1, -1));
    if (appHeader != null) appHeader.setVisibility(View.GONE);
    if (navigationTabs != null) navigationTabs.setVisibility(View.VISIBLE);
    session.setStageBrowserActive(true);
    session.publish();
  }

  private void closeBrowser() {
    ph.kanta.reborn.ui.StageBrowser browser = browserOverlay;
    if (browser == null) return;
    browserOverlay = null;
    if (browser.getParent() instanceof android.view.ViewGroup) {
      ((android.view.ViewGroup) browser.getParent()).removeView(browser);
    }
    browser.release();
    session.setStageBrowserActive(false);
    if (appHeader != null) appHeader.setVisibility(View.VISIBLE);
    // Restore each child to the visibility it actually had before the browser opened. Never
    // force VISIBLE: embeddedControls must return to GONE (its state while the user has not
    // expanded it), otherwise it is left visible with an unbound anchor and the next
    // setStageControlsExpanded dereferences a null anchor.
    if (browserHiddenVisibilities != null) {
      for (int i = 0; i < browserHiddenVisibilities.length && i < mainContent.getChildCount(); i++) {
        mainContent.getChildAt(i).setVisibility(browserHiddenVisibilities[i]);
      }
      browserHiddenVisibilities = null;
    }
    if (navigationTabs != null) navigationTabs.setVisibility(View.VISIBLE);
    updatePrimaryStageVisibility();
    handler.post(this::render);
  }

  void toggleBrowser() {
    if (isBrowserActive()) {
      closeBrowser();
      return;
    }
    if (mainContent == null) return;
    closeFullscreen();
    try {
      mountBrowser(new ph.kanta.reborn.ui.StageBrowser(this));
    } catch (RuntimeException failure) {
      closeBrowser();
      Toast.makeText(this, "The browser could not open on this device.", Toast.LENGTH_LONG).show();
    }
  }

  void closeFullscreen() {
    if (fullscreen != null) fullscreen.dismiss();
  }

  private String stageTime(long milliseconds) {
    long seconds = Math.max(0, milliseconds / 1000);
    return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
  }

  /** Refreshes only the stage's live projection; transport and timing stay in SessionController. */
  private String playbackTimeLabel() {
    long duration = session.duration();
    return getString(R.string.playback_times, stageTime(session.position()),
        duration > 0 ? stageTime(duration) : "--:--");
  }

  private TextView makeStageAdjustments(String tag) {
    TextView label = text("", 11, KantaTheme.TEXT_SECONDARY);
    label.setTag(tag);
    label.setGravity(Gravity.CENTER);
    label.setPadding(dp(6), dp(2), dp(6), dp(2));
    refreshStageAdjustments(label);
    return label;
  }

  private void refreshStageAdjustments(TextView label) {
    if (label == null) return;
    int pitch = session.effectivePitch();
    String signedPitch = pitch > 0 ? "+" + pitch : Integer.toString(pitch);
    String values = getString(R.string.stage_adjustment_readout, signedPitch, session.effectiveTempo());
    if (!values.contentEquals(label.getText())) label.setText(values);
  }

  private void updateStagePlaybackTimeInsets(View upNext) {
    if (stagePlaybackTime == null || upNext == null || upNext.getVisibility() != View.VISIBLE) return;
    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) stagePlaybackTime.getLayoutParams();
    int gap = dp(8);
    int tickerHeight = upNext.getMeasuredHeight();
    if (params.bottomMargin != tickerHeight + gap) {
      params.bottomMargin = tickerHeight + gap;
      stagePlaybackTime.setLayoutParams(params);
    }
  }

  private void refreshStagePlaybackTime() {
    refreshStageAdjustments(stageAdjustments);
    if (stagePlaybackTime == null) return;
    stagePlaybackTime.setVisibility(session.current == null ? View.GONE : View.VISIBLE);
    if (session.current != null) stagePlaybackTime.setText(playbackTimeLabel());
  }

  private void refreshStagePlaybackFeedback() {
    if (stagePlaybackFeedback == null || stagePlaybackFeedbackText == null) return;
    boolean opening = session.loading;
    boolean resuming = !opening && session.isResumingPlayback();
    boolean visible = opening || resuming;
    stagePlaybackFeedback.setVisibility(visible ? View.VISIBLE : View.GONE);
    if (visible) {
      String label = opening ? "Loading next song…" : "Resuming song…";
      stagePlaybackFeedbackText.setText(label);
      stagePlaybackFeedback.setContentDescription(stagePlaybackFeedbackText.getText());
      stagePlaybackFeedback.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    } else {
      stagePlaybackFeedback.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
  }

  private void refreshStageTimerPill() {
    refreshInterludeTimerPill(stageTimerPill, stageTimerValue, stageTimerBar);
  }

  private void refreshFullscreenTimerPill() {
    refreshInterludeTimerPill(fullscreenTimerPill, fullscreenTimerValue, fullscreenTimerBar);
  }

  private void refreshInterludeTimerPill(LinearLayout pill, TextView value, ProgressBar bar) {
    if (pill == null || value == null || bar == null) return;
    long remaining = session.interludeTimerRemainingMs();
    // Timer is owned by the session; project identical state to either stage surface.
    boolean visible = remaining >= 0 && session.foreground && session.queue.peek() != null;
    if (!visible) {
      if (pill.getVisibility() != View.GONE) pill.setVisibility(View.GONE);
      return;
    }
    if (pill.getVisibility() != View.VISIBLE) pill.setVisibility(View.VISIBLE);
    long total = Math.max(session.interludeTimerSeconds() * 1000L, remaining);
    bar.setProgress(total > 0 ? (int) (100 * remaining / total) : 0);
    long secs = (remaining + 999) / 1000;
    value.setText(getString(R.string.stage_timer_label,
        String.format(java.util.Locale.ROOT, "%d:%02d", secs / 60, secs % 60)));
  }

  private void refreshFullscreenControls() {
    if (fullscreen == null || !fullscreen.isShowing()) return;
    if (fullscreenTime != null) fullscreenTime.setText(playbackTimeLabel());
    refreshStageAdjustments(fullscreenAdjustments);
    if (fullscreenPlayButton != null) {
      boolean enabled = session.ready && session.foreground && !session.loading;
      String label = getString(session.playing ? R.string.stage_pause : R.string.stage_play);
      if (!TextUtils.equals(label, fullscreenPlayButton.getText())) fullscreenPlayButton.setText(label);
      String description = getString(session.playing ? R.string.stage_pause_playback
          : session.player != null ? R.string.stage_resume_playback : R.string.stage_play);
      if (!TextUtils.equals(description, fullscreenPlayButton.getContentDescription()))
        fullscreenPlayButton.setContentDescription(description);
      fullscreenPlayButton.setEnabled(enabled);
      fullscreenNextButton.setEnabled(enabled);
      fullscreenRestartButton.setEnabled(enabled && session.player != null);
    }
  }

  void fullscreen() {
    if (isBrowserActive()) {
      Toast.makeText(this, "Fullscreen is unavailable in the stage browser.", Toast.LENGTH_SHORT).show();
      return;
    }
    if (fullscreen != null && fullscreen.isShowing()) return;
    if (homeScreen != null) homeScreen.setFullscreenLandscape(isLandscape());
    // The fullscreen chevron pane owns the estate the bottom nav would take: hide it.
    if (navigationTabs != null) navigationTabs.setVisibility(View.GONE);
    setStageControlsExpanded(embeddedControls, false);
    session.cancelCountdown();
    androidx.activity.ComponentDialog stageDialog = new androidx.activity.ComponentDialog(
        this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
    fullscreen = stageDialog;
    LinearLayout stageLayout = column();
    stageLayout.setBackgroundColor(KantaTheme.BG_MAIN);
    fullscreen.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
    FrameLayout stageFrame = new FrameLayout(this);
    stageFrame.setTag("kanta.fullscreen.stage");
    UpNextTicker fullscreenUpNext = new UpNextTicker(this);
    fullscreenStage = new StageSurface(this, session, fullscreenUpNext);
    fullscreenStage.setFullscreenMode(true);
    fullscreenStage.setEnteredCode(isHomeLookupOpen() ? homeEntry : "");
    stageFrame.addView(fullscreenStage, new FrameLayout.LayoutParams(-1, -1));

    LinearLayout overlay = column();
    overlay.setPadding(dp(16), dp(12), dp(16), dp(16));
    overlay.setFocusable(false);
    overlay.setBackgroundColor(Color.TRANSPARENT);
    LinearLayout header = row();
    Button close = transportButton(R.string.stage_controls_close, this::closeFullscreen);
    close.setContentDescription(getString(R.string.stage_exit_fullscreen));
    close.setTag("kanta.fullscreen.close");
    MenuSurface.setLeadingIcon(close, R.drawable.kanta_stage_action_exit_fullscreen);
    header.addView(close);
    fullscreenStage.songBadge().anchorBelowFullscreenToggle(dp(12) + dp(48) + dp(6));
    fullscreenStage.songBadge().setTag("kanta.fullscreen.song-badge");
    fullscreenAdjustments = makeStageAdjustments("kanta.fullscreen.adjustments");
    fullscreenAdjustments.setShadowLayer(dp(3), 0, dp(1), 0xFF000000);
    fullscreenAdjustments.setGravity(Gravity.CENTER);
    fullscreenAdjustments.setPadding(dp(6), dp(4), dp(6), dp(4));
    // Balance the close button so the readout centers on the screen, not on
    // the remaining width to its right.
    View headerBalance = new View(this);
    header.addView(headerBalance, new LinearLayout.LayoutParams(0, 1));
    header.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight,
        oldBottom) -> {
      int closeWidth = close.getWidth();
      if (closeWidth > 0 && headerBalance.getLayoutParams().width != closeWidth) {
        headerBalance.getLayoutParams().width = closeWidth;
        headerBalance.requestLayout();
      }
    });
    header.setGravity(Gravity.CENTER_VERTICAL);
    // Stage Controls move into the right-edge side panel, opened by the chevron.
    // Back closes the open panel first, then the dialog.
    fullscreenControls = makeStageControls(true);
    stageDialog.getOnBackPressedDispatcher().addCallback(new OnBackPressedCallback(true) {
      @Override public void handleOnBackPressed() {
        if (fullscreenHud != null && fullscreenHud.interceptBack()) return;
        closeFullscreen();
      }
    });

    LinearLayout details = column();
    details.setTag("kanta.fullscreen.dock");
    details.setPadding(dp(8), 0, dp(8), 0);

    // The stage-top title header is the only song-identity surface, so the dock
    // carries the transport and the time only.
    LinearLayout timeline = row();
    timeline.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    fullscreenTime = text("0:00 / --:--", 12, KantaTheme.TEXT_SECONDARY);
    fullscreenTime.setTag("kanta.fullscreen.time");
    fullscreenTime.setShadowLayer(dp(3), 0, dp(1), 0xFF000000);
    timeline.addView(fullscreenTime);

    LinearLayout transport = row();
    // The Up Next ticker below already shows the queue, so the dock carries no
    // redundant "Queue (N)" line.
    // Every visible transport tap also restarts the HUD auto-dim timer.
    fullscreenRestartButton = transportButton(R.string.stage_restart, () -> {
      session.restartCurrent();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    fullscreenRestartButton.setTag("kanta.fullscreen.restart");
    fullscreenPlayButton = transportButton(R.string.stage_play, () -> {
      session.toggle();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    fullscreenPlayButton.setTag("kanta.fullscreen.play-pause");
    fullscreenNextButton = transportButton(R.string.stage_next, () -> {
      session.next();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    fullscreenNextButton.setTag("kanta.fullscreen.next");
    fullscreenNextButton.setContentDescription(getString(R.string.stage_next_song));
    addWeighted(transport, fullscreenRestartButton);
    addWeighted(transport, fullscreenPlayButton);
    addWeighted(transport, fullscreenNextButton);

    details.addView(timeline);
    details.addView(transport);
    details.addView(fullscreenUpNext, new LinearLayout.LayoutParams(-1, -2));
    StageSurface dialogStage = fullscreenStage;
    FrameLayout overlayFrame = new FrameLayout(this);
    overlayFrame.setBackgroundColor(Color.TRANSPARENT);
    overlayFrame.addView(header, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
    fullscreenTimerPill = createStageTimerPill(true);
    FrameLayout.LayoutParams fullscreenTimerParams = new FrameLayout.LayoutParams(-2, -2,
        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    fullscreenTimerParams.topMargin = dp(12 + 48 + 8);
    overlayFrame.addView(fullscreenTimerPill, fullscreenTimerParams);
    refreshFullscreenTimerPill();
    FrameLayout.LayoutParams fullscreenAdjustmentParams = new FrameLayout.LayoutParams(-2, -2,
        Gravity.TOP | Gravity.START);
    fullscreenAdjustmentParams.leftMargin = dp(16);
    fullscreenAdjustmentParams.topMargin = dp(12 + 48 + 4);
    overlayFrame.addView(fullscreenAdjustments, fullscreenAdjustmentParams);
    overlayFrame.addView(details, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    View.OnLayoutChangeListener updateStageInsets = (v, l, t, r, b, ol, ot, or, ob) ->
        dialogStage.setOverlayInsets(header.getBottom() + overlayFrame.getTop(),
            stageFrame.getHeight() - details.getTop() - overlayFrame.getTop());
    header.addOnLayoutChangeListener(updateStageInsets);
    details.addOnLayoutChangeListener(updateStageInsets);

    // Transparent background layer: reveals the dimmed HUD, or closes the open side panel.
    View tapLayer = new View(this);
    tapLayer.setTag("kanta.fullscreen.tap-layer");
    tapLayer.setBackgroundColor(Color.TRANSPARENT);
    tapLayer.setClickable(true);
    tapLayer.setOnClickListener(v -> {
      if (fullscreenHud != null) fullscreenHud.onBackgroundTap();
    });
    overlayFrame.addView(tapLayer, 0, new FrameLayout.LayoutParams(-1, -1));

    float density = getResources().getDisplayMetrics().density;
    // Right-edge utility pane: mirrors the Home landscape pane (search, transport, keypad)
    // that auto-rotation already lays out, so the chevron reveals the same controls.
    // A flat, full-height column that fills the estate the bottom nav yields.
    FrameLayout sidePanel = new FrameLayout(this);
    sidePanel.setTag("kanta.fullscreen.side-panel");
    sidePanel.setVisibility(View.INVISIBLE);
    sidePanel.setAlpha(0f);
    sidePanel.setTranslationX(dp(24));
    sidePanel.setBackgroundColor(KantaTheme.BG_MAIN);

    LinearLayout panelBody = column();
    panelBody.setPadding(dp(12), dp(10), dp(12), dp(12));

    // Search row: icon-only toggles + search pill (identical to the Home landscape pane).
    LinearLayout searchRow = row();
    searchRow.setGravity(Gravity.CENTER_VERTICAL);
    searchRow.addView(fullscreenRowIconButton(R.string.stage_controls_expand,
        R.drawable.kanta_stage_action_controls, "kanta.fullscreen.search.toggle", v -> {
          if (homeScreen != null) setAudioControlsOpen(!homeScreen.isAudioControlsOpen());
        }), new LinearLayout.LayoutParams(-2, dp(40)));

    EditText searchInput = new EditText(this);
    searchInput.setSingleLine(true);
    searchInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    searchInput.setShowSoftInputOnFocus(false);
    searchInput.setTextColor(android.graphics.Color.WHITE);
    searchInput.setHint(R.string.stage_search_hint);
    searchInput.setTextSize(14);
    searchInput.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    searchInput.setPaddingRelative(dp(12), 0, dp(12), 0);
    searchInput.setBackground(KantaTheme.backgroundDrawable(0x8C0F172A, 22, 0x2EFFFFFF, 1, density));
    searchInput.setText(homeEntry);
    searchInput.addTextChangedListener(new android.text.TextWatcher() {
      @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      @Override public void onTextChanged(CharSequence s, int start, int before, int after) {
        homeEntry = s.toString();
        refreshStageEntry();
        if (fullscreenHud != null) fullscreenHud.pulse();
      }
      @Override public void afterTextChanged(android.text.Editable s) {}
    });
    searchInput.setOnClickListener(v -> {
      searchInput.requestFocus();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });

    LinearLayout searchPill = new LinearLayout(this);
    searchPill.setGravity(Gravity.CENTER_VERTICAL);
    searchPill.setBackground(searchInput.getBackground());
    searchInput.setBackgroundColor(Color.TRANSPARENT);
    searchPill.addView(searchInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
    TextView modeToggle = new TextView(this);
    modeToggle.setText(R.string.keyboard_keypad_digits_label);
    modeToggle.setTextSize(13);
    modeToggle.setTypeface(null, android.graphics.Typeface.BOLD);
    modeToggle.setTextColor(KantaTheme.TEXT_PRIMARY);
    modeToggle.setGravity(Gravity.CENTER);
    modeToggle.setSingleLine(true);
    modeToggle.setIncludeFontPadding(false);
    searchPill.addView(modeToggle, new LinearLayout.LayoutParams(dp(44), -1));
    searchRow.addView(searchPill, new LinearLayout.LayoutParams(0, dp(40), 1f));
    searchRow.addView(fullscreenRowIconButton(R.string.stage_fullscreen,
        R.drawable.kanta_stage_action_fullscreen, "kanta.fullscreen.search.fullscreen", v -> {}),
        new LinearLayout.LayoutParams(-2, dp(40)));
    panelBody.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));

    // Transport row
    LinearLayout transportRow = row();
    transportRow.setGravity(Gravity.CENTER);
    Button playBtn = transportButton(R.string.stage_play, () -> {
      session.toggle();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    Button nextBtn = transportButton(R.string.stage_next, () -> {
      session.next();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    Button reserveBtn = transportButton(R.string.stage_reserve, () -> {
      submitHomeEntry(homeEntry);
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    Button stopBtn = transportButton(R.string.stage_stop, () -> {
      session.stop();
      if (fullscreenHud != null) fullscreenHud.pulse();
    });
    transportRow.addView(playBtn, new LinearLayout.LayoutParams(0, -2, 1f));
    transportRow.addView(nextBtn, new LinearLayout.LayoutParams(0, -2, 1f));
    transportRow.addView(reserveBtn, new LinearLayout.LayoutParams(0, -2, 1f));
    transportRow.addView(stopBtn, new LinearLayout.LayoutParams(0, -2, 1f));
    panelBody.addView(transportRow, new LinearLayout.LayoutParams(-1, -2));

    // Colorful keypad: weight 1 so it fills the estate the bottom nav yields.
    ph.kanta.reborn.ui.components.InlineKeyboard inlineKeyboard =
        new ph.kanta.reborn.ui.components.InlineKeyboard(this,
            new ph.kanta.reborn.ui.components.InlineKeyboard.Listener() {
              @Override public void onText(String value) {
                session.playKeypadSound(value);
                homeEntry = homeEntry + value;
                refreshStageEntry();
                searchInput.setText(homeEntry);
                searchInput.setSelection(homeEntry.length());
                if (fullscreenHud != null) fullscreenHud.pulse();
              }
              @Override public void onBackspace() {
                session.playKeypadSound("delete");
                if (homeEntry.length() > 0) {
                  homeEntry = homeEntry.substring(0, homeEntry.length() - 1);
                  refreshStageEntry();
                }
                searchInput.setText(homeEntry);
                if (fullscreenHud != null) fullscreenHud.pulse();
              }
              @Override public void onSubmit() {
                session.playKeypadSound("reserve");
                submitHomeEntry(homeEntry);
                if (fullscreenHud != null) fullscreenHud.pulse();
              }
              @Override public void onKeyStep(int amount) {
                session.controls(session.volume, session.effectiveTempo(),
                    session.effectivePitch() + amount);
              }
              @Override public void onTempoStep(int amount) {
                float tempo = session.effectiveTempo() + amount * 0.05f;
                session.controls(session.volume, Math.max(.5f, Math.min(2f, tempo)),
                    session.effectivePitch());
              }
            });
    inlineKeyboard.setKeyMode(true); // numbers
    panelBody.addView(inlineKeyboard, new LinearLayout.LayoutParams(-1, 0, 1f));

    sidePanel.addView(panelBody, new FrameLayout.LayoutParams(-1, -1));
    overlayFrame.addView(sidePanel, new FrameLayout.LayoutParams(dp(360), -1, Gravity.END));

    // Bare glyph, no button chrome: the panel handle reads as a chevron only.
    ImageView chevron = new ImageView(this);
    chevron.setImageResource(R.drawable.ic_chevron_right);
    chevron.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    chevron.setContentDescription(getString(R.string.stage_controls_expand));
    chevron.setTag("kanta.fullscreen.chevron");
    FrameLayout.LayoutParams chevronParams = new FrameLayout.LayoutParams(
        dp(56), dp(56), Gravity.END | Gravity.CENTER_VERTICAL);
    chevronParams.setMargins(0, 0, dp(20), 0);
    overlayFrame.addView(chevron, chevronParams);

    fullscreenHud = new FullscreenHud(session, this,
        Arrays.asList(header, fullscreenTimerPill, fullscreenAdjustments, timeline, transport, chevron),
        chevron, sidePanel);
    chevron.setOnClickListener(v -> {
      if (fullscreenHud != null) fullscreenHud.togglePanel();
    });
    stageFrame.addView(overlayFrame, new FrameLayout.LayoutParams(-1, -1));
    fullscreenStage.refresh();
    stageLayout.addView(stageFrame, new LinearLayout.LayoutParams(-1, 0, 1));
    fullscreen.setContentView(stageLayout);
    fullscreen.setOnDismissListener(
        d -> {
          if (fullscreen != d) return;
          applyRequestedOrientation();
          if (navigationTabs != null) navigationTabs.setVisibility(View.VISIBLE);
          fullscreenControls = null;
          if (fullscreenHud != null) {
            fullscreenHud.destroy();
            fullscreenHud = null;
          }
          fullscreen = null;
          fullscreenStage = null;
          if (homeScreen != null) homeScreen.setFullscreenLandscape(false);
          fullscreenAdjustments = null;
          fullscreenTime = null;
          fullscreenPlayButton = fullscreenNextButton = fullscreenRestartButton = null;
          session.cancelCountdown();
          if (!isFinishing() && !isDestroyed()) {
            updatePrimaryStageVisibility();
            camera.moveTo(stagePresenter);
          }
        });
    if (stagePresenter != null) stagePresenter.setVisualActive(false);
    // Fullscreen Stage is landscape-only: enter it rotated, restore the app's
    // orientation lock when it closes.
    setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    fullscreen.show();
    if (fullscreen.getWindow() != null) {
      fullscreen.getWindow().setLayout(-1, -1);
      fullscreen.getWindow().getDecorView().setOnFocusChangeListener((v, hasFocus) -> {
        if (fullscreenHud != null) fullscreenHud.onFocusChanged(hasFocus);
      });
    }
    camera.moveTo(fullscreenStage);
    refreshFullscreenControls();
  }

  private Button fullscreenRowIconButton(int description, int icon, String tag,
      View.OnClickListener action) {
    // Icon-only: the word cost width the search pill needs for the mode toggle.
    Button button = new Button(this);
    button.setText("");
    button.setAllCaps(false);
    button.setTextSize(14);
    button.setTextColor(KantaTheme.TEXT_PRIMARY);
    button.setPadding(0, 0, 0, 0);
    button.setMinWidth(dp(40));
    button.setMinimumWidth(dp(40));
    button.setMinHeight(0);
    button.setMinimumHeight(0);
    android.graphics.drawable.Drawable iconDrawable = getDrawable(icon).mutate();
    int size = dp(22);
    iconDrawable.setBounds(0, 0, size, size);
    button.setCompoundDrawablesRelative(iconDrawable, null, null, null);
    button.setCompoundDrawablePadding(0);
    button.setPaddingRelative(dp(9), 0, dp(9), 0);
    button.setContentDescription(getString(description));
    button.setTag(tag);
    button.setOnClickListener(v -> { if (v.isEnabled()) action.onClick(v); });
    return button;
  }

  private Button transportButton(int label, Runnable action) {
    Button control = KantaTheme.secondaryButton(this, getString(label),
        action == null ? null : v -> action.run());

    control.setAllCaps(false);
    control.setTextSize(15);
    control.setMinHeight(dp(48));
    control.setMinWidth(0);
    control.setMinimumWidth(0);
    control.setPadding(dp(2), 0, dp(2), 0);
    control.setTextColor(KantaTheme.TEXT_PRIMARY);
    control.setShadowLayer(dp(4), 0, dp(1), 0xFF000000);
    control.setBackground(androidx.core.content.ContextCompat.getDrawable(this,
        android.R.drawable.list_selector_background));
    return control;
  }

  private void refreshDisplay() {
    if (presentation != null) {
      presentation.dismiss();
      presentation = null;
      externalStage = null;
    }
    for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
      if (display.getDisplayId() == getWindowManager().getDefaultDisplay().getDisplayId()) continue;
      try {
        presentation = new Presentation(this, display);
        externalStage = new StageSurface(presentation.getContext(), session);
        externalStage.setEnteredCode(isHomeLookupOpen() ? homeEntry : "");
        presentation.setContentView(externalStage);
        presentation.show();
        break;
      } catch (WindowManager.InvalidDisplayException e) {
        presentation = null;
        externalStage = null;
      }
    }
  }

  private void voiceSearch() {
    constrainDialog(new AlertDialog.Builder(this)
        .setTitle("Voice search")
        .setMessage(
            "Your device's speech provider may process your voice online. KANTA uses the result"
                + " only to search; it will not reserve a song automatically.")
        .setPositiveButton(
            "Continue",
            (d, w) -> {
              Intent i =
                  new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                      .putExtra(
                          RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                          RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                      .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a song title or artist");
              try {
                startActivityForResult(i, VOICE);
              } catch (ActivityNotFoundException e) {
                Toast.makeText(
                        this, "Voice search is not available on this device", Toast.LENGTH_LONG)
                    .show();
              }
            })
        .setNegativeButton("Cancel", null)
        .show());
  }

  private void exportVocalCapture() {
    if (vocalsExportPending) return;
    vocalsExportPending = true;
    session.saveVocalCapture(
        file -> {
          vocalsExportPending = false;
          if (file == null) {
            Toast.makeText(
                    this,
                    "No singing was captured. Keep monitoring on, sing, then turn vocal saving off.",
                    Toast.LENGTH_LONG)
                .show();
            return;
          }
          vocalsExportFile = file;
          Intent intent =
              new Intent(Intent.ACTION_CREATE_DOCUMENT)
                  .addCategory(Intent.CATEGORY_OPENABLE)
                  .setType("application/zip")
                  .putExtra(Intent.EXTRA_TITLE, "my-vocal.zip");
          startActivityForResult(intent, VOCALS);
        });
  }

  private void export(boolean encrypted) {
    if (exportBytes != null || preparingExport) return;
    preparingExport = true;
    List<Song> captured = session.songs;
    session.io.execute(
        () -> {
          try {
            String csv = PrivateSongbook.csv(captured);
            PrivateSongbook.Export book = encrypted ? PrivateSongbook.seal(csv) : null;
            byte[] bytes =
                (encrypted ? book.envelope : csv).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            handler.post(
                () -> {
                  preparingExport = false;
                  if (isDestroyed()) return;
                  exportBytes = bytes;
                  exportCode = encrypted ? book.accessCode : null;
                  Intent intent =
                      new Intent(Intent.ACTION_CREATE_DOCUMENT)
                          .addCategory(Intent.CATEGORY_OPENABLE)
                          .setType(encrypted ? "application/octet-stream" : "text/csv")
                          .putExtra(
                              Intent.EXTRA_TITLE,
                              encrypted ? "KANTA-My-Songbook.kanta-book" : "KANTA-My-Songbook.csv");
                  startActivityForResult(intent, EXPORT);
                });
          } catch (Exception e) {
            handler.post(
                () -> {
                  preparingExport = false;
                  if (!isDestroyed())
                    Toast.makeText(this, "Could not prepare your Songbook", Toast.LENGTH_LONG)
                        .show();
                });
          }
        });
  }

  private static List<Uri> pickedDocuments(Intent data, int limit) {
    Set<Uri> found = new LinkedHashSet<>();
    ClipData clip = data.getClipData();
    if (clip != null) {
      for (int i = 0; i < Math.min(clip.getItemCount(), limit); i++) {
        Uri uri = clip.getItemAt(i).getUri();
        if (uri != null) found.add(uri);
      }
    }
    if (data.getData() != null && found.size() < limit) found.add(data.getData());
    return new ArrayList<>(found);
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == IMPORT_PDF) {
      pdfSongbooks.acceptResult(result, data);
      return;
    }
    if (request == SONGBOOK_PDF) {
      if (result == RESULT_OK && data != null && data.getData() != null)
        writeSongbookPdf(data.getData());
      else
        pendingSongbookBytes = null;
      return;
    }
    if (result != RESULT_OK || data == null) {
      if (request == EXPORT) {
        exportBytes = null;
        exportCode = null;
      }
      return;
    }
    if (request == PHOTO || request == VIDEO
        || request == IMPORT_SOURCE_FOLDER || request == IMPORT_SOURCE_FILES
        || request == IMPORT_SOURCE_SHUBIDX || request == IMPORT_SOURCE_SOUNDFONT) {
      try {
        for (Uri uri : pickedDocuments(data, 1000))
          getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
      } catch (SecurityException | IllegalArgumentException unavailable) {
        Toast.makeText(this, "This location cannot be kept. Choose a folder or document with lasting read access.", Toast.LENGTH_LONG).show();
        return;
      }
    }
    if (request == IMPORT_SOURCE_FOLDER || request == IMPORT_SOURCE_FILES) {
      if (!session.canRemoveLibraryContent()) return;
      List<Uri> files = pickedDocuments(data, 1000);
      if (files.isEmpty()) return;
      beginImportProgress(request == IMPORT_SOURCE_FOLDER
          ? ImportProgressPanel.FOLDER : ImportProgressPanel.FILES);
      attachImportProgressListener();
      session.importMusicSource(files, request == IMPORT_SOURCE_FOLDER ? data.getData() : null);
      return;
    }
    if (request == IMPORT_SOURCE_SHUBIDX && data.getData() != null) {
      if (!session.canRemoveLibraryContent()) return;
      beginImportProgress(ImportProgressPanel.SHUBIDX);
      attachImportProgressListener();
      session.importShubIdxSource(data.getData());
      return;
    }
    if (request == IMPORT_SOURCE_SOUNDFONT && data.getData() != null) {
      if (!session.canRemoveLibraryContent()) return;
      beginImportProgress(ImportProgressPanel.SOUNDFONT);
      attachImportProgressListener();
      session.importSoundFontFile(data.getData());
      return;
    }
    if (request == PHOTO || request == VIDEO) {
      if (!session.ready || !session.canChangeStageMedia()) return;
      List<Uri> sources = pickedDocuments(data, StageMediaStore.MAX_IMPORTS);
      if (!sources.isEmpty()) session.importStageBatch(sources, request == VIDEO);
      return;
    }
    if ((request == SCORE_PRESET_IMAGE || request == SCORE_PRESET_SOUND) && data.getData() != null) {
      Uri uri = data.getData();
      try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (SecurityException | IllegalArgumentException ignored) {}
      SettingsStore store = new SettingsStore(this);
      if (pendingScorePresetTier != null) {
        if (request == SCORE_PRESET_IMAGE) store.setScorePresetImage(pendingScorePresetTier, uri.toString());
        else store.setScorePresetSound(pendingScorePresetTier, uri.toString());
      }
      pendingScorePresetTier = null;
      Toast.makeText(this, "Score preset updated", Toast.LENGTH_SHORT).show();
      render();
      return;
    }
    if (request == INTERLUDE_IMAGE && data.getData() != null) {
      boolean ok = session.setInterludeImage(data.getData());
      Toast.makeText(this, ok ? R.string.visuals_interlude_image_added
          : R.string.interlude_image_failed, Toast.LENGTH_LONG).show();
      if (ok) render(); // Replace Add with Remove/size controls on the current editor.
      else refreshVisualsPreview();
      return;
    }
    if (request == INTERLUDE_VIDEO && data.getData() != null) {
      boolean ok = session.setInterludeVideo(data.getData());
      Toast.makeText(this, ok ? R.string.interlude_video_added
          : R.string.interlude_video_failed, Toast.LENGTH_LONG).show();
      render();
      return;
    }
    if (request == MUSIC) {
      List<Uri> uris = pickedDocuments(data, 1000);
      if (uris.isEmpty() || !session.canRemoveLibraryContent()) return;
      beginImportProgress(ImportProgressPanel.FILES);
      attachImportProgressListener();
      session.importSongs(uris);
    }
    else if (request == IMPORT_LYRIC_FONT && data.getData() != null) {
      Uri font = data.getData();
      try {
        // The saved lyric font must survive an app restart, so keep the grant.
        getContentResolver().takePersistableUriPermission(font, Intent.FLAG_GRANT_READ_URI_PERMISSION);
      } catch (SecurityException | IllegalArgumentException unavailable) {
        Toast.makeText(this, "This file could not be kept. Choose a font file with read access.",
            Toast.LENGTH_LONG).show();
        return;
      }
      ph.kanta.reborn.font.FontStore fonts = ph.kanta.reborn.font.FontStore.getInstance(this);
      fonts.select(font, success -> {
        if (isFinishing() || isDestroyed()) return;
        Toast.makeText(this, success ? "Custom font applied."
            : "This font could not be loaded. Using the default font.", Toast.LENGTH_LONG).show();
        noteLyricsFontChanged();
      });
    }
    else if (request == VOICE) {
      ArrayList<String> values = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (values != null && !values.isEmpty()) {
        homeEntry = values.get(0);
        openStageSearch();
        if (homeScreen != null) homeScreen.setSearchText(homeEntry);
      }
    } else if (request == VOCALS) {
      Uri uri = data.getData();
      File file = vocalsExportFile;
      vocalsExportFile = null;
      if (uri == null || file == null || !file.isFile()) return;
      session.io.execute(
          () -> {
            try (InputStream in = new FileInputStream(file);
                OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null) throw new IOException();
              byte[] buffer = new byte[65536];
              int count;
              while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
              handler.post(
                  () -> {
                    if (!isDestroyed())
                      Toast.makeText(this, "Vocal clips saved", Toast.LENGTH_LONG).show();
                  });
            } catch (Exception e) {
              handler.post(
                  () -> {
                    if (!isDestroyed())
                      Toast.makeText(
                              this, "Could not save the vocal clips", Toast.LENGTH_LONG)
                          .show();
                  });
            }
          });
    } else if (request == EXPORT) {
      Uri uri = data.getData();
      byte[] bytes = exportBytes;
      String code = exportCode;
      exportBytes = null;
      exportCode = null;
      if (uri == null || bytes == null) return;
      session.io.execute(
          () -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null) throw new IOException();
              out.write(bytes);
              handler.post(
                  () -> {
                    if (isDestroyed()) return;
                    if (code != null)
                      constrainDialog(new AlertDialog.Builder(this)
                          .setTitle("Keep this code separate from your file")
                          .setMessage(
                              code
                                  + "\n\n"
                                  + "Open the Songbook page on the KANTA website and choose your"
                                  + " saved file. Anyone with both the file and this code can read"
                                  + " the list.")
                          .setPositiveButton(
                              "Copy code",
                              (d, w) ->
                                  ((android.content.ClipboardManager)
                                          getSystemService(CLIPBOARD_SERVICE))
                                      .setPrimaryClip(
                                          ClipData.newPlainText("KANTA Songbook code", code)))
                          .setNegativeButton("Done", null)
                          .show());
                    else Toast.makeText(this, "Song list saved", Toast.LENGTH_LONG).show();
                  });
            } catch (Exception e) {
              handler.post(
                  () ->
                      Toast.makeText(this, "Could not save the export", Toast.LENGTH_LONG).show());
            }
          });
    }
  }

  /** Starts source-attached progress; render() keeps it visible during navigation. */
  private void beginImportProgress(String origin) {
    session.beginImportProgress(origin);
    importProgress.begin(origin);
    render();
  }

  private void cancelInlineImport() {
    session.cancelImports();
    syncImportProgressPanel();
    render();
  }

  private void syncImportProgressPanel() {
    String origin = session.importProgressOrigin();
    if (origin == null) return;
    if (session.importProgressActive()) {
      if (!origin.equals(importProgress.source())) importProgress.begin(origin);
      importProgress.progress(session.importProgressTotal(), session.importProgressCopied(),
          session.importProgressStatus());
      if (session.importProgressCancelling()) importProgress.cancelling();
    } else {
      if (!origin.equals(importProgress.source())) importProgress.begin(origin);
      importProgress.complete(session.importProgressSuccess(), session.importProgressResult());
    }
  }

  private void attachImportProgressListener() {
    session.setImportProgressListener(new LibraryRepository.ImportProgressListener() {
      @Override
      public void onProgress(long total, long copied, String status) {
        importProgress.progress(total, copied, status);
        handler.post(MainActivity.this::render);
      }

      @Override
      public void onComplete(boolean success, String message) {
        importProgress.complete(success, message);
        render();
        if (!success && session.drainLegacyManualKeyOffer()
            && session.pendingLegacyIndexUri() != null && session.pendingLegacyBlobUri() != null) {
          offerManualLegacyKey();
        }
      }
    });
  }

  private void offerManualLegacyKey() {
    constrainDialog(new AlertDialog.Builder(this)
        .setTitle("Enter a key")
        .setMessage("These files could not be unlocked with the bundled keys. "
            + "If you were given a key and IV for them, you can enter them now.")
        .setPositiveButton("Enter key",
            (dialog, which) -> requestLegacyKey(
                session.pendingLegacyIndexUri(), session.pendingLegacyBlobUri()))
        .setNegativeButton("Cancel", null)
        .show());
  }

  private void libraryNoticesPage() {
    LinearLayout notices = MenuSurface.section(body, getString(R.string.library_notices));
    int[] labels = {R.string.library_runtime_notices, R.string.library_soundfont_license,
        R.string.library_privacy, R.string.library_music_rights};
    String[] assets = {"runtime-notices.txt", "tinysoundfont-license.txt", "privacy.txt", "legal.txt"};
    for (int i = 0; i < labels.length; i++) {
      String asset = assets[i];
      String title = getString(labels[i]);
      notices.addView(menuAction(title, R.drawable.kanta_submenu_lyrics, () -> policy(asset, title)));
    }
  }

  private void policy(String asset, String title) {
    try (InputStream in = getAssets().open(asset)) {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int n;
      while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
      ScrollView scroll = new ScrollView(this);
      LinearLayout page = column();
      page.setBackground(MenuSurface.background());
      page.setPadding(0, dp(12), 0, 0);
      LinearLayout document = MenuSurface.section(page, title);
      TextView content = MenuSurface.detail(this, bytes.toString("UTF-8"));
      content.setTextIsSelectable(true);
      document.addView(content);
      scroll.addView(page);
      constrainDialog(new AlertDialog.Builder(this)
          .setView(scroll)
          .setPositiveButton(R.string.button_close, null)
          .show());
    } catch (IOException e) {
      Toast.makeText(this, "Policy could not be opened", Toast.LENGTH_LONG).show();
    }
  }

  /**
   * Diagnostics (S14): a read-only report of runtime state.
   *
   * Never includes pairing codes, tokens or key material — only whether a feature is
   * active — so the report is safe to copy and share.
   */
  private void showUpdatePanel() {
    if (BuildConfig.PRIVATE_LEGACY_IMPORT) {
      constrainDialog(new AlertDialog.Builder(this).setTitle("Private build")
          .setMessage("Install a newer private build to update this app.")
          .setPositiveButton("OK", null).show());
      return;
    }
    if (updateManager == null) {
      File staging = new File(getFilesDir(), "update");
      updateManager =
          new AppUpdateManager(
              staging,
              UpdatePackageInspector.installedVersionCode(
                  getPackageManager(), getPackageName()),
              android.os.Build.VERSION.SDK_INT);
    }
    LinearLayout content = column();
    int pad = dp(20);
    content.setPadding(pad, pad, pad, pad);
    TextView heading = text("App update", 20, ACCENT);
    heading.setTypeface(null, android.graphics.Typeface.BOLD);
    content.addView(heading);
    content.addView(text(getString(R.string.updater_current_version, installedVersionText()), 12, 0xFFAFB8D0));
    updateAvailableVersion = text(
        getString(R.string.updater_available_version, availableVersionText()), 12, 0xFFAFB8D0);
    content.addView(updateAvailableVersion);
    updateStatus = text(
        updateStatusText == null ? "" : updateStatusText, 13, Color.WHITE);
    content.addView(updateStatus);
    updateProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    updateProgress.setMax(1);
    updateProgress.getProgressDrawable().setTintList(
        android.content.res.ColorStateList.valueOf(KantaTheme.PRIMARY_CYAN));
    updateProgress.setVisibility(updateBusy ? View.VISIBLE : View.GONE);
    content.addView(updateProgress);
    Button check = button("Check for updates", this::checkForUpdate);
    updateDownloadButton = button("Download", this::downloadAvailableUpdate);
    updateDownloadButton.setEnabled(updateAvailableBuild != null && !updateBusy);
    updateInstallButton = button("Install", this::installReadyUpdate);
    updateInstallButton.setEnabled(updateReadyApk != null);
    content.addView(check);
    content.addView(updateDownloadButton);
    content.addView(updateInstallButton);
    updateRollbackButton = button("Roll back to previous version", this::rollbackToPreviousUpdate);
    updateRollbackButton.setEnabled(updatePreviousBuild != null && !updateBusy);
    content.addView(updateRollbackButton);
    updateDialog = new AlertDialog.Builder(this).setView(content).create();
    if (updateDialog.getWindow() != null) {
      updateDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
    }
    content.setBackground(KantaTheme.backgroundDrawable(
        KantaTheme.BG_ELEVATED, 20, KantaTheme.BORDER, 1, getResources().getDisplayMetrics().density));
    updateDialog.show();
  }

  private String installedVersionText() {
    try {
      android.content.pm.PackageInfo info =
          getPackageManager().getPackageInfo(getPackageName(), 0);
      return "Version " + info.versionName;
    } catch (Exception unavailable) {
      return "Version unavailable";
    }
  }

  private String availableVersionText() {
    return updateAvailableBuild == null
        ? "Not checked yet"
        : "Version " + updateAvailableBuild.versionName();
  }

  private void refreshUpdateControls() {
    if (updateAvailableVersion != null) updateAvailableVersion.setText(
        getString(R.string.updater_available_version, availableVersionText()));
    if (updateDownloadButton != null) updateDownloadButton.setEnabled(
        updateAvailableBuild != null && !updateBusy);
    if (updateInstallButton != null) updateInstallButton.setEnabled(updateReadyApk != null);
    if (updateRollbackButton != null) updateRollbackButton.setEnabled(
        updatePreviousBuild != null && !updateBusy);
  }

  private void checkForUpdate() {
    if (updateManager == null || updateBusy) {
      return;
    }
    updateBusy = true;
    updateAvailableBuild = null;
    updatePreviousBuild = null;
    updateReadyApk = null;
    updateStatusText = "Checking for updates…";
    if (updateStatus != null) updateStatus.setText(updateStatusText);
    if (updateProgress != null) updateProgress.setVisibility(View.VISIBLE);
    refreshUpdateControls();
    updateManager.checkForUpdate(
        new AppUpdateManager.Listener() {
          @Override
          public void onPreviousAvailable(UpdateManifest.AndroidBuild previous) {
            handler.post(() -> updatePreviousBuild = previous);
          }

          @Override
          public void onAvailable(UpdateManifest.AndroidBuild build) {
            handler.post(() -> {
              updateBusy = false;
              updateAvailableBuild = build;
              updateStatusText = "Update available.";
              if (updateProgress != null) updateProgress.setVisibility(View.GONE);
              if (updateStatus != null) updateStatus.setText(updateStatusText);
              refreshUpdateControls();
            });
          }

          @Override
          public void onState(AppUpdateManager.State state, String detail) {
            handler.post(
                () -> {
                  updateBusy =
                      state == AppUpdateManager.State.CHECKING
                          || state == AppUpdateManager.State.DOWNLOADING
                          || state == AppUpdateManager.State.VERIFYING;
                  switch (state) {
                    case IDLE:
                      updateStatusText = "Up to date (" + (detail == null ? "no update" : detail) + ").";
                      break;
                    case DOWNLOADING:
                      updateStatusText = "Downloading update…";
                      break;
                    case VERIFYING:
                      updateStatusText = "Verifying the downloaded update…";
                      break;
                    case READY:
                      updateStatusText = "Update downloaded and verified.";
                      break;
                    case CANCELLED:
                      updateStatusText = "Update check cancelled.";
                      break;
                    case FAILED:
                      updateStatusText =
                          "Update failed: " + (detail == null ? "unknown reason" : detail);
                      break;
                    default:
                      updateStatusText = "…";
                  }
                  if (updateProgress != null) {
                    updateProgress.setVisibility(updateBusy ? View.VISIBLE : View.GONE);
                  }
                  if (updateStatus != null) updateStatus.setText(updateStatusText);
                  refreshUpdateControls();
                });
          }

          @Override
          public void onProgress(long bytes, long total) {
            handler.post(() -> showUpdateProgress(bytes, total));
          }

          @Override
          public void onReady(UpdateManifest.AndroidBuild build, File apk) {
            handler.post(
                () -> {
                  updateBusy = false;
                  updateReadyApk = apk;
                  updateStatusText =
                      "Update ready: " + build.versionName() + " (code " + build.versionCode() + ")";
                  if (updateProgress != null) updateProgress.setVisibility(View.GONE);
                  if (updateStatus != null) updateStatus.setText(updateStatusText);
                  refreshUpdateControls();
                });
          }
        });
  }

  private void downloadAvailableUpdate() {
    if (updateManager == null || updateAvailableBuild == null || updateBusy) return;
    updateBusy = true;
    updateStatusText = "Downloading update…";
    if (updateStatus != null) updateStatus.setText(updateStatusText);
    if (updateProgress != null) updateProgress.setVisibility(View.VISIBLE);
    refreshUpdateControls();
    updateManager.downloadAvailableUpdate(new AppUpdateManager.Listener() {
      @Override public void onAvailable(UpdateManifest.AndroidBuild build) { }
      @Override public void onState(AppUpdateManager.State state, String detail) {
        handler.post(() -> {
          updateBusy = state == AppUpdateManager.State.DOWNLOADING
              || state == AppUpdateManager.State.VERIFYING;
          if (state == AppUpdateManager.State.VERIFYING) updateStatusText = "Verifying the download…";
          else if (state == AppUpdateManager.State.CANCELLED) updateStatusText = "Download cancelled.";
          else if (state == AppUpdateManager.State.FAILED)
            updateStatusText = "Download failed: " + (detail == null ? "unknown reason" : detail);
          if (updateProgress != null) updateProgress.setVisibility(updateBusy ? View.VISIBLE : View.GONE);
          if (updateStatus != null) updateStatus.setText(updateStatusText);
          refreshUpdateControls();
        });
      }
      @Override public void onProgress(long bytes, long total) {
        handler.post(() -> showUpdateProgress(bytes, total));
      }
      @Override public void onReady(UpdateManifest.AndroidBuild build, File apk) {
        handler.post(() -> {
          updateBusy = false;
          updateReadyApk = apk;
          updateStatusText = "Download verified. Ready to install.";
          if (updateProgress != null) updateProgress.setVisibility(View.GONE);
          if (updateStatus != null) updateStatus.setText(updateStatusText);
          refreshUpdateControls();
        });
      }
    });
  }

  private void rollbackToPreviousUpdate() {
    if (updateManager == null || updatePreviousBuild == null || updateBusy) return;
    updateBusy = true;
    updateStatusText = "Rolling back to the previous version…";
    if (updateStatus != null) updateStatus.setText(updateStatusText);
    if (updateProgress != null) updateProgress.setVisibility(View.VISIBLE);
    refreshUpdateControls();
    updateManager.rollbackToPrevious(new AppUpdateManager.Listener() {
      @Override public void onAvailable(UpdateManifest.AndroidBuild build) { }
      @Override public void onState(AppUpdateManager.State state, String detail) {
        handler.post(() -> {
          updateBusy = state == AppUpdateManager.State.DOWNLOADING
              || state == AppUpdateManager.State.VERIFYING;
          if (state == AppUpdateManager.State.VERIFYING) updateStatusText = "Verifying the previous build…";
          else if (state == AppUpdateManager.State.CANCELLED) updateStatusText = "Rollback cancelled.";
          else if (state == AppUpdateManager.State.FAILED)
            updateStatusText = "Rollback failed: " + (detail == null ? "unknown reason" : detail);
          if (updateProgress != null) updateProgress.setVisibility(updateBusy ? View.VISIBLE : View.GONE);
          if (updateStatus != null) updateStatus.setText(updateStatusText);
          refreshUpdateControls();
        });
      }
      @Override public void onProgress(long bytes, long total) {
        handler.post(() -> showUpdateProgress(bytes, total));
      }
      @Override public void onReady(UpdateManifest.AndroidBuild build, File apk) {
        handler.post(() -> {
          updateBusy = false;
          updateReadyApk = apk;
          updateStatusText = "Previous build verified. Ready to roll back.";
          if (updateProgress != null) updateProgress.setVisibility(View.GONE);
          if (updateStatus != null) updateStatus.setText(updateStatusText);
          refreshUpdateControls();
        });
      }
    });
  }

  private void showUpdateProgress(long bytes, long total) {
    int percent = total > 0 ? (int) Math.min(100d, Math.max(0d, bytes * 100d / total)) : 0;
    if (updateProgress != null) {
      updateProgress.setIndeterminate(total <= 0);
      updateProgress.setMax(100);
      updateProgress.setProgress(percent);
    }
    String count = total > 0
        ? String.format(java.util.Locale.ROOT, "%d%% · %.1f of %.1f MB",
            percent, bytes / 1048576f, total / 1048576f)
        : String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576f);
    updateStatusText = "Downloading update… " + count;
    if (updateStatus != null) updateStatus.setText(updateStatusText);
  }

  private void installReadyUpdate() {
    if (updateReadyApk == null) {
      return;
    }
    if (UpdatePackageInspector.canRequestPackageInstalls(this)) {
      try {
        startActivity(UpdatePackageInspector.installIntent(this, updateReadyApk));
      } catch (Exception refused) {
        updateStatusText = "Installer could not start: " + refused.getMessage();
      }
    } else {
      updateStatusText =
          "KANTA needs the \"Install unknown apps\" permission before it can update itself.";
      try {
        startActivity(UpdatePackageInspector.manageUnknownSourcesIntent(this));
      } catch (Exception refused) {
        updateStatusText =
            "Could not open the install-permission screen: " + refused.getMessage();
      }
    }
    if (updateStatus != null) updateStatus.setText(updateStatusText);
  }

  private void diagnostics(boolean inMenu) {
    StringBuilder report = new StringBuilder();
    report.append("KANTA Karaoke · diagnostics\n");
    report.append("Report tag   : KANTA-")
        .append(java.util.UUID.randomUUID().toString().substring(0, 8)).append('\n');
    report.append("Captured     : ").append(java.time.Instant.now()).append("\n\n");
    try {
      android.content.pm.PackageInfo info =
          getPackageManager().getPackageInfo(getPackageName(), 0);
      report.append("version      : ").append(info.versionName).append('\n');
    } catch (Exception unavailable) {
      report.append("version      : unavailable\n");
    }
    report.append("device       : ")
        .append(android.os.Build.MANUFACTURER)
        .append(' ')
        .append(android.os.Build.MODEL)
        .append(" · Android ")
        .append(android.os.Build.VERSION.RELEASE)
        .append(" (API ")
        .append(android.os.Build.VERSION.SDK_INT)
        .append(")\n");

    report.append("\nlibrary\n");
    report.append("ready        : ").append(session.ready).append('\n');
    report.append("loading      : ").append(session.loading).append('\n');
    report.append("importing    : ").append(session.importing).append('\n');
    report.append("songs        : ").append(session.songs.size()).append('\n');
    report.append("up next      : ").append(session.queue.snapshot().size()).append('\n');

    report.append("\nplayback\n");
    report.append("playing      : ").append(session.playing).append('\n');
    report.append("song loaded  : ").append(session.current != null).append('\n');
    report.append("position     : ").append(session.position()).append(" ms\n");

    report.append("\naudio\n");
    report.append("volume       : ").append(session.volume).append('\n');
    report.append("tempo        : ").append(session.tempo).append('\n');
    report.append("pitch        : ").append(session.pitch).append(" semitones\n");
    report.append("microphone   : ").append(session.microphone.enabled()).append('\n');
    report.append("monitor      : ").append(session.monitor.enabled()).append('\n');
    report.append("scoring      : ").append(session.scoringEnabled).append('\n');

    report.append("\nstage\n");
    report.append("background   : ").append(session.stageKind).append('\n');
    report.append("camera       : ").append(session.cameraPreviewEnabled).append('\n');
    report.append("visual epoch : ").append(session.visualGeneration).append('\n');

    report.append("\ncompanion\n");
    report.append("android      : ").append(session.companion.enabled()).append('\n');
    report.append("browser      : ").append(session.browserCompanion.active()).append('\n');
    report.append("smart link   : ")
        .append(session.kantaConnectHost.isHosting() ? "hosting (code withheld)" : "off")
        .append('\n');

    report.append(session.diagnostics.snapshot());

    final String reportText = report.toString();
    TextView content = text(getString(R.string.manual_diagnostics_details) + "\n\n"
        + reportText, 12, Color.WHITE);
    content.setPadding(dp(20), dp(12), dp(20), dp(12));
    content.setTypeface(android.graphics.Typeface.MONOSPACE);
    content.setTextIsSelectable(true);
    ScrollView scroll = new ScrollView(this);
    if (inMenu) {
      LinearLayout page = column();
      page.setBackground(MenuSurface.background());
      page.setPadding(0, dp(12), 0, 0);
      LinearLayout automatic = MenuSurface.section(page, getString(R.string.automatic_diagnostics));
      AutomaticDiagnostics reporting = ((KantaApplication) getApplication()).automaticDiagnostics;
      if (reporting.available()) {
        automatic.addView(MenuSurface.detail(this, getString(R.string.automatic_diagnostics_details)));
        android.widget.Switch consent = new android.widget.Switch(this);
        consent.setText(R.string.automatic_diagnostics);
        consent.setTextColor(Color.WHITE);
        consent.setMinHeight(dp(48));
        consent.setChecked(reporting.enabled());
        consent.setOnCheckedChangeListener((button, checked) -> {
          if (reporting.setEnabled(checked) != checked) {
            consent.setChecked(false);
            Toast.makeText(this, R.string.automatic_diagnostics_save_failed, Toast.LENGTH_SHORT).show();
          }
        });
        automatic.addView(consent);
      } else {
        automatic.addView(MenuSurface.detail(this,
            getString(R.string.automatic_diagnostics_unavailable)));
      }
      LinearLayout card = MenuSurface.section(page, getString(R.string.menu_issue_report));
      card.addView(content);
      scroll.addView(page);
    } else {
      scroll.addView(content);
    }
    AlertDialog.Builder reportDialog = new AlertDialog.Builder(this)
        .setView(scroll)
        .setPositiveButton(
            "Copy report",
            (dialog, which) ->
                ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("KANTA diagnostics", reportText)))
        .setNeutralButton("Share", (d, w) -> {
          Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
              .putExtra(Intent.EXTRA_TEXT, reportText)
              .putExtra(Intent.EXTRA_SUBJECT, "KANTA diagnostics");
          startActivity(Intent.createChooser(i, "Share diagnostics"));
        })
        .setNegativeButton(R.string.button_close, null);
    if (!inMenu) reportDialog.setTitle(R.string.menu_issue_report);
    AlertDialog shown = reportDialog.show();
    if (inMenu) constrainDialog(shown);
  }

  private void helpPage() {
    body.addView(MenuSurface.detail(this, getString(R.string.help_guide_intro)));
    addHelpStep(1, R.drawable.kanta_submenu_folder, R.string.help_step_add_title, R.string.help_step_add_details);
    addHelpStep(2, R.drawable.kanta_submenu_scan, R.string.help_step_find_title, R.string.help_step_find_details);
    addHelpStep(3, R.drawable.kanta_menu_music_mic, R.string.menu_help_singing, R.string.menu_help_singing_details);
    addHelpStep(4, R.drawable.kanta_menu_visual, R.string.help_step_visual_title, R.string.help_step_visual_details);
    addHelpStep(5, R.drawable.kanta_menu_party_pads, R.string.help_step_party_title, R.string.help_step_party_details);
    addHelpStep(6, R.drawable.kanta_submenu_headphones, R.string.menu_help_voice, R.string.menu_help_voice_details);
    addHelpStep(7, R.drawable.kanta_menu_phone_radio, R.string.menu_help_remote, R.string.menu_help_remote_details);
    addHelpStep(8, R.drawable.kanta_menu_music_list, R.string.help_step_intermission_title, R.string.help_step_intermission_details);
  }

  private void addHelpStep(int number, int icon, int titleRes, int detailRes) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(dp(16), dp(14), dp(16), dp(14));
    row.setTag("kanta.help.step." + number);
    ImageView iconView = MenuSurface.icon(this, icon, 11);
    LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(52), dp(52));
    iconParams.setMarginEnd(dp(12));
    iconParams.gravity = Gravity.CENTER_VERTICAL;
    row.addView(iconView, iconParams);
    LinearLayout labels = column();
    labels.addView(MenuSurface.label(this, number + ". " + getString(titleRes), 16, Color.WHITE, true));
    labels.addView(MenuSurface.detail(this, getString(detailRes)));
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    body.addView(row);
  }
}
