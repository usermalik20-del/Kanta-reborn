package ph.kanta.reborn;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import ph.kanta.reborn.core.*;
import ph.kanta.reborn.core.companion.KantaConnectHost;
import ph.kanta.reborn.score.ScoreSink;
import ph.kanta.reborn.settings.KantaThemePreset;
import ph.kanta.reborn.settings.SettingsStore;
import ph.kanta.reborn.score.ScoreSink.CompletedScore;
import ph.kanta.reborn.core.RenderedPlaybackClock;
import ph.kanta.reborn.core.bgv.ScenicCatalog;
import ph.kanta.reborn.core.score.ScoreResultTier;
import ph.kanta.reborn.core.score.ScoreRevealPlan;
import ph.kanta.reborn.BundledBgvCatalog;
import ph.kanta.reborn.core.bgv.ScenicClip;
import ph.kanta.reborn.BgvLibrary;

/** One app-lifetime state owner. All MediaPlayer access stays on the main Looper. */
public final class SessionController implements ph.kanta.reborn.core.PitchSource {
  interface Listener {
    void changed();
  }

  interface CompanionSearchListener {
    void onCompanionSearchQuery(String query);
  }

  interface DownloadProgressListener {
    void onProgress(String message);
    void onComplete(boolean success, String message);
  }

  private DownloadProgressListener downloadProgressListener;
  CompanionSearchListener companionSearchListener;

  void setDownloadProgressListener(DownloadProgressListener l) {
    downloadProgressListener = l;
  }

  void setCompanionSearchListener(CompanionSearchListener l) {
    companionSearchListener = l;
  }

  final CompanionControl companion;
  final BrowserCompanion browserCompanion;
  public final KantaConnectHost kantaConnectHost;
  final ReservationQueue queue = new ReservationQueue();
  final ExecutorService io = Executors.newSingleThreadExecutor();
  final ExecutorService preparation = Executors.newSingleThreadExecutor();
  final ExecutorService folderWorker = Executors.newSingleThreadExecutor();
  final java.util.concurrent.atomic.AtomicBoolean importCancelled =
      new java.util.concurrent.atomic.AtomicBoolean();
  private SoundFontSource selectedSoundFont;
  final Handler main = new Handler(Looper.getMainLooper());
  final Context context;
  android.graphics.Bitmap scenic;
  String scenicName = "bayanDawn";
  private boolean savingSet = false;
  private LibraryRepository repository;
  private LibraryRepository.ImportProgressListener importProgressListener;
  private String importProgressOrigin;
  private long importProgressTotal;
  private long importProgressCopied;
  private String importProgressStatus;
  private boolean importProgressActive;
  private boolean importProgressCancelling;
  private boolean importProgressSuccess;
  private String importProgressResult;
  private volatile boolean legacyManualKeyOffer;
  private final LibraryRepository.ImportProgressListener importProgressDispatcher =
      new LibraryRepository.ImportProgressListener() {
        @Override
        public void onProgress(long total, long copied, String status) {
          main.post(
              () -> {
                recordImportProgress(total, copied, status);
              });
        }

        @Override
        public void onComplete(boolean success, String message) {
          main.post(() -> completeImportProgress(success, message));
        }
      };
  private StageMediaStore stageStore;
  StageMediaStore.Selection stageSelection;
  boolean stageReady, startupAudioPrepared, startupLibraryFailed;
  boolean cameraPreviewEnabled;
  String stageKind = "scenic";
  StageMediaSource stageVideo;
  long visualGeneration;
  private long stageRequest;
  private boolean choosingStage;
  private final StageVisualShuffle<PreparedStageVisual> visualShuffle = new StageVisualShuffle<>();
  private final Random visualRandom = new Random();
  private PreparedStageVisual shuffledVisual;
  private android.graphics.Bitmap manualStagePhoto;

  private static final class PreparedStageVisual {
    final StageMediaSource file;
    final android.graphics.Bitmap photo;

    PreparedStageVisual(StageMediaSource file, android.graphics.Bitmap photo) {
      this.file = file;
      this.photo = photo;
    }
  }
  long visualEpoch = android.os.SystemClock.elapsedRealtime();
  public List<Song> songs = Collections.emptyList();
  private boolean switchingSource;

  List<ph.kanta.reborn.core.MusicSource> musicSources() {
    return repository == null ? Collections.emptyList() : repository.musicSources();
  }

  String songFormat(Song song) { return repository.songFormat(song); }

  boolean defaultSourceActive() {
    for (ph.kanta.reborn.core.MusicSource source : musicSources())
      if (source.isActive) return ph.kanta.reborn.core.MusicSource.DEFAULT.equals(source.id);
    return true;
  }

  void activateMusicSource(String id) { changeMusicSource(id, false); }
  void deleteMusicSource(String id) { changeMusicSource(id, true); }

  private void changeMusicSource(String id, boolean remove) {
    if (!canRemoveLibraryContent() || assigningPad) return;
    ph.kanta.reborn.core.MusicSource target = null;
    for (ph.kanta.reborn.core.MusicSource source : musicSources())
      if (source.id.equals(id)) target = source;
    if (target == null || !remove && target.isActive) return;
    boolean reset = !remove || target.isActive;
    if (remove) {
      for (Song track : target.tracks) {
        if (track.id.equals(loopSongId) || java.util.Arrays.asList(customPads).contains(track.id)) {
          message = "Clear this folder's songs from Intermission and the party pads before removing it.";
          publish(); return;
        }
      }
    }
    switchingSource = true;
    if (reset) {
      queue.clear();
      played.clear();
      stop(); // Invalidates pending decode/countdown as well as current playback.
    }
    publish();
    io.execute(() -> {
      String result;
      try {
        if (remove) repository.deleteSource(id); else repository.activateSource(id);
        result = remove
            ? (ph.kanta.reborn.core.MusicSource.DEFAULT.equals(id)
                ? "Default Library removed." : "Folder removed.")
            : "Library loaded. Reserve queue cleared.";
      } catch (Exception failure) {
        result = "Could not change the library. Try again.";
        // The in-memory queue was intentionally cleared; do not resurrect it on restart.
        if (reset) try { repository.saveQueue(Collections.emptyList()); }
        catch (Exception ignored) { diagnostics.record("Could not save cleared queue", ignored); }
      }
      List<Song> loaded = repository.songs();
      List<LibraryRepository.SavedSet> sets = repository.sets();
      String status = result;
      main.post(() -> {
        songs = loaded; savedSets = sets; switchingSource = false;
        message = status; publish();
      });
    });
  }

  void importMusicSource(List<Uri> files, Uri tree) {
    if (!canRemoveLibraryContent()) return;
    importing = true; libraryImporting = true; importCancelled.set(false);
    message = tree == null ? "Importing selected music…" : "Finding music in your folder…";
    publish();
    io.execute(() -> {
      String status;
      boolean success = false;
      try {
        List<Uri> selected = tree == null ? files
            : DocumentTreeScanner.scan(context.getContentResolver(), tree, importCancelled::get);
        String name = "Individual Imports";
        if (tree != null) {
          Uri document = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,
              android.provider.DocumentsContract.getTreeDocumentId(tree));
          name = repository.sourceDisplayName(document);
        }
        List<Uri> music = new ArrayList<>();
        for (Uri uri : selected) {
          if (repository.sourceDisplayName(uri).toLowerCase(java.util.Locale.ROOT)
              .matches(".*\\.(mid|midi|kar|mp3)$")) music.add(uri);
        }
        if (music.isEmpty()) throw new java.io.IOException("No MIDI, KAR or MP3 files found.");
        LibraryRepository.ImportBatchResult result = repository.importSource(music, name,
            tree != null, importCancelled::get);
        status = "Imported " + result.imported + " track(s), " + result.duplicates
            + " already in this album, " + result.failed + " skipped. Select Loaded to use the album.";
        success = result.failed == 0;
      } catch (Exception failure) {
        status = importCancelled.get() ? "Import cancelled." : "Import failed: " + failure.getMessage();
      }
      List<Song> loaded = repository.songs();
      String resultMessage = status;
      boolean completed = success;
      main.post(() -> {
        songs = loaded; importing = false; libraryImporting = false; message = resultMessage;
        completeImportProgress(completed, resultMessage); publish();
      });
    });
  }

  void importSoundFontFile(Uri uri) {
    if (!canRemoveLibraryContent()) return;
    importing = true; importCancelled.set(false);
    message = "Linking SoundFont…";
    publish();
    io.execute(() -> {
      String status;
      boolean success;
      try {
        LibraryRepository.ImportOutcome outcome = repository.importSoundFontFile(uri);
        status = outcome.duplicate
            ? "SoundFont already linked. It is now active."
            : "SoundFont linked without copying. Playback depends on available memory.";
        success = true;
      } catch (Exception failure) {
        status = importCancelled.get() ? "Import cancelled."
            : "Could not link SoundFont: " + failure.getMessage();
        success = false;
      }
      SoundFontSource bank = repository.soundFont();
      String label = repository.soundFontName();
      List<LibraryRepository.SoundFontEntry> banks = repository.soundFonts();
      String resultMessage = status;
      boolean completed = success;
      main.post(() -> {
        selectedSoundFont = bank; soundFontName = label; soundFonts = banks;
        importing = false; message = resultMessage;
        completeImportProgress(completed, resultMessage); publish();
      });
    });
  }

  List<LibraryRepository.SavedSet> savedSets = Collections.emptyList();
  List<LibraryRepository.SoundFontEntry> soundFonts = Collections.emptyList();
  public List<MidiLyrics.Cue> lyrics = Collections.emptyList();
  final ArrayList<Song> played = new ArrayList<>();
  Song current;
  UUID playbackIdentity;
  boolean scoringEnabled;
  int scoreLatency;
  long currentMelodyStart;
  MelodyScoreSession score;
  private MelodyTarget currentTarget;
  private MelodyTarget currentGuideTarget;
  private MelodyLanes currentLanes;
  private long currentDuration;
  private long currentMelodyStartMillis;
  private boolean currentKeyPresent, currentKeyMinor;
  private int currentKeySharpsFlats;
  private volatile long scoreRequest;
  private long scoreFrameFloor, lastScoreReading = -1;
  private boolean scoreWaitingForControls = true;

  public static final class CompletedScore {
    final UUID playbackIdentity;
    final String title, singer;
    final MelodyScoreSession.Estimate estimate;

    CompletedScore(
        UUID identity, String title, String singer, MelodyScoreSession.Estimate estimate) {
      playbackIdentity = identity;
      this.title = title;
      this.singer = singer;
      this.estimate = estimate;
    }
  }

  CompletedScore lastScore;

  public String singer = "", message = "Opening your library…";
  boolean ready = false, loading = false, playing = false, importing = false;
  private boolean resuming;

  synchronized boolean isResumingPlayback() { return resuming; }

  /** Read-only stage state for the presenter in the stage subpackage. */
  public synchronized String stageKind() { return stageKind; }
  public synchronized int stageDimAlpha() { return settings.getStageDimAlpha(); }
  public synchronized void setStageDimAlpha(int percent) {
    settings.setStageDimAlpha(Math.max(0, Math.min(85, percent)));
    publish();
  }
  public synchronized int stageBlurDp() { return settings.getStageBlurDp(); }
  public synchronized void setStageBlurDp(int dp) {
    settings.setStageBlurDp(Math.max(0, Math.min(20, dp)));
    publish();
  }
  public synchronized boolean stageSlideshow() { return settings.getStageSlideshow(); }
  public synchronized void setStageSlideshow(boolean on) {
    settings.setStageSlideshow(on);
    publish();
  }
  /** Slideshow interval snapped to the supported 5/10/20 second steps. */
  public synchronized int slideshowIntervalSec() {
    int v = settings.getSlideshowIntervalSec();
    return v == 5 || v == 20 ? v : 10;
  }
  public synchronized void setSlideshowIntervalSec(int v) {
    settings.setSlideshowIntervalSec(v == 5 || v == 20 ? v : 10);
    publish();
  }
  // ----- Theme presets -----

  /** Built-ins first, then user presets in saved order. */
  public synchronized java.util.List<KantaThemePreset> themePresets() {
    java.util.List<KantaThemePreset> all = new java.util.ArrayList<>(KantaThemePreset.builtIns());
    String raw = settings.getThemePresetsRaw();
    if (raw != null && !raw.isEmpty()) {
      try {
        org.json.JSONArray arr = new org.json.JSONArray(raw);
        for (int i = 0; i < arr.length(); i++) {
          org.json.JSONObject obj = arr.getJSONObject(i);
          all.add(new KantaThemePreset(obj.optString("name"), false,
              obj.optJSONObject("data")));
        }
      } catch (Exception unavailable) {
      }
    }
    return all;
  }

  /** Returns null on success, otherwise the user-facing reason. */
  public synchronized String saveThemePreset(String name) {
    if (name == null || name.trim().isEmpty()) return "Name the preset first.";
    name = name.trim();
    for (KantaThemePreset preset : themePresets())
      if (preset.name.equals(name)) return "A preset named " + name + " already exists.";
    try {
      org.json.JSONArray arr = userPresetArray();
      org.json.JSONObject obj = new org.json.JSONObject();
      obj.put("name", name);
      obj.put("data", KantaThemePreset.capture(settings));
      arr.put(obj);
      settings.setThemePresetsRaw(arr.toString());
      publish();
      return null;
    } catch (Exception unavailable) {
      return "Could not save the preset.";
    }
  }

  public synchronized String renameThemePreset(String oldName, String newName) {
    if (newName == null || newName.trim().isEmpty()) return "Keep the preset name.";
    newName = newName.trim();
    for (KantaThemePreset preset : themePresets())
      if (!preset.builtin && !preset.name.equals(oldName) && preset.name.equals(newName))
        return "A preset named " + newName + " already exists.";
    return rewriteUserPresets(oldName, newName, null, false);
  }

  public synchronized String overwriteThemePreset(String name) {
    return rewriteUserPresets(name, null, KantaThemePreset.capture(settings), false);
  }

  public synchronized String deleteThemePreset(String name) {
    return rewriteUserPresets(name, null, null, true);
  }

  private org.json.JSONArray userPresetArray() throws org.json.JSONException {
    String raw = settings.getThemePresetsRaw();
    return raw == null || raw.isEmpty() ? new org.json.JSONArray() : new org.json.JSONArray(raw);
  }

  private String rewriteUserPresets(String targetName, String newName,
      org.json.JSONObject newData, boolean remove) {
    try {
      org.json.JSONArray arr = userPresetArray();
      org.json.JSONArray out = new org.json.JSONArray();
      boolean found = false;
      for (int i = 0; i < arr.length(); i++) {
        org.json.JSONObject obj = arr.getJSONObject(i);
        if (obj.optString("name").equals(targetName)) {
          found = true;
          if (remove) continue;
          if (newName != null) obj.put("name", newName);
          if (newData != null) obj.put("data", newData);
        }
        out.put(obj);
      }
      if (!found) return "That preset no longer exists.";
      settings.setThemePresetsRaw(out.toString());
      publish();
      return null;
    } catch (Exception unavailable) {
      return "Could not update the preset.";
    }
  }

  /** Applies a preset snapshot and publishes once. */
  public synchronized void applyThemePreset(KantaThemePreset preset) {
    if (preset == null) return;
    preset.applyTo(settings);
    publish();
  }

  /** Imported photo files eligible for the slideshow, in import order. */
  public synchronized java.util.List<StageMediaSource> slideshowPhotoFiles() {
    java.util.List<StageMediaSource> files = new java.util.ArrayList<>();
    if (stageSelection != null)
      for (StageMediaStore.Entry entry : stageSelection.imports)
        if (!entry.video && entry.file != null && entry.file.exists()) files.add(entry.file);
    return files;
  }
  public synchronized boolean cameraPreviewEnabled() { return cameraPreviewEnabled; }
  public synchronized android.graphics.Bitmap scenicBitmap() { return scenic; }
  public synchronized StageMediaSource stageVideo() {
    return "video".equals(stageKind) && shuffledVisual != null ? shuffledVisual.file : stageVideo;
  }

  StageMediaSource stagePhotoFile() {
    return "photo".equals(stageKind)
        ? (shuffledVisual != null ? shuffledVisual.file : stageSelection.photo) : null;
  }

  boolean stageShuffleEnabled(boolean video) {
    return video ? settings.getBgvAutoShuffle() : settings.getBgpAutoShuffle();
  }

  void setStageShuffle(boolean video, boolean enabled) {
    if (stageShuffleEnabled(video) == enabled) return;
    if (video) settings.setBgvAutoShuffle(enabled);
    else settings.setBgpAutoShuffle(enabled);
    if ((video ? "video" : "photo").equals(stageKind)) {
      visualShuffle.invalidate();
      if (current == null && !loading) applyStageShuffleBoundary(false);
    }
    publish();
  }
  public synchronized boolean isPlaying() { return playing; }
  /** Current song, or null when nothing is loaded. Read-only, for the stage subpackage. */
  public synchronized Song currentSong() { return current; }

  /** Standby message shown on the Stage while the reserved song waits for its first cue. */
  public synchronized String interludeText() {
    String stored = settings.getInterludeText();
    return stored.isEmpty() ? context.getString(R.string.interlude_default) : stored;
  }

  public synchronized boolean interludeGlow() { return settings.getInterludeGlow(); }
  public synchronized void setInterludeGlow(boolean v) { settings.setInterludeGlow(v); publish(); }
  public synchronized int interludeShadowDp() { return settings.getInterludeShadowDp(); }
  public synchronized void setInterludeShadowDp(int v) { settings.setInterludeShadowDp(v); publish(); }
  public synchronized int interludeMarqueeSpeed() { return settings.getInterludeMarqueeSpeed(); }
  public synchronized void setInterludeMarqueeSpeed(int v) { settings.setInterludeMarqueeSpeed(v); publish(); }
  public synchronized String interludeMarqueeDir() { return settings.getInterludeMarqueeDir(); }
  public synchronized void setInterludeMarqueeDir(String v) { settings.setInterludeMarqueeDir(v); publish(); }

  /** True while the interlude owns the waiting stage (no sung cue active).
   *
   *  <p>Pre-song: while the reserved song is prepared. During playback before the
   *  first cue the grand title card opens, then the interlude owns the intro
   *  until the vocal countdown takes over - the interlude never lingers with the
   *  count. Cueless songs keep the interlude for the whole playback.
   */
  public synchronized boolean interludeShownNow() {
    String message = interludeText();
    if (message == null || message.isEmpty()) return false;
    int idx = current == null ? -1 : MidiLyrics.activeIndex(lyrics, position());
    if (idx >= 0) return false;
    if (!playing) return idx < 0;
    // Playing, before the first cue:
    if (lyrics.isEmpty()) return true;
    long now = SystemClock.elapsedRealtime();
    if (now < titleCardEndReal) return false;
    if (interludeCutReal > 0 && now >= interludeCutReal) return false;
    return true;
  }

  /** The installed looping interlude clip, or null for image-only interludes. */
  public synchronized java.io.File interludeVideoFile() {
    return ph.kanta.reborn.core.media.InterludeStore.videoFile(context);
  }

  /** Whether the stage surface should render live (activity in foreground). */
  public synchronized boolean foregroundActive() { return foreground; }

  /** Installs (or clears, with a null uri) the looping interlude clip. */
  public synchronized boolean setInterludeVideo(android.net.Uri uri) {
    boolean ok;
    if (uri == null) {
      ph.kanta.reborn.core.media.InterludeStore.deleteVideo(context);
      ok = true;
    } else {
      ok = ph.kanta.reborn.core.media.InterludeStore.installVideo(context, uri);
    }
    if (ok) publish();
    return ok;
  }

  public synchronized boolean preSongInterludeActive() {
    return current != null && !lyrics.isEmpty()
        && MidiLyrics.activeIndex(lyrics, position()) < 0;
  }

  public synchronized int interludeTextSizeSp() { return settings.getInterludeTextSize(); }

  public synchronized void setInterludeTextSize(int sp) {
    settings.setInterludeTextSize(Math.max(0, Math.min(120, sp)));
    publish();
  }

  public synchronized String interludeMode() { return settings.getInterludeMode(); }

  public synchronized android.graphics.drawable.Drawable interludeImage() {
    if (!"image".equals(interludeMode()) || interludeImageCache != null) {
      return interludeImageCache;
    }
    interludeImageCache = ph.kanta.reborn.core.media.InterludeStore.load(context);
    return interludeImageCache;
  }

  public synchronized void setInterludeText(String value) {
    settings.setInterludeText(value == null ? "" : value.trim());
    publish();
  }

  public synchronized boolean setInterludeImage(Uri source) {
    if (!ph.kanta.reborn.core.media.InterludeStore.install(context, source)) return false;
    settings.setInterludeImage(ph.kanta.reborn.core.media.InterludeStore.FILE_NAME);
    settings.setInterludeMode("image");
    interludeImageCache = ph.kanta.reborn.core.media.InterludeStore.load(context);
    publish();
    return true;
  }

  public synchronized void clearInterludeImage() {
    ph.kanta.reborn.core.media.InterludeStore.delete(context);
    settings.setInterludeImage("");
    settings.setInterludeMode("text");
    interludeImageCache = null;
    publish();
  }

  public synchronized void resetInterlude() {
    settings.setInterludeText("");
    settings.setInterludeTextSize(0);
    settings.setInterludeMode("text");
    settings.clearInterludeStyle();
    interludeImageCache = null;
    publish();
  }

  /** Milliseconds remaining on the vocal countdown, or -1 when none is running. */
  public synchronized long countdownRemainingMs() {
    if (countdownEndsAt < 0) return -1;
    return Math.max(0, countdownEndsAt - SystemClock.elapsedRealtime());
  }

  /** Milliseconds the running vocal countdown was given; 0 when none is running.
   *  Renderers fade the pre-song interlude across this window so the stage is
   *  clear where the first sung line lands. */
  public synchronized long countdownTotalMs() { return countdownTotalMs; }

  /** Grand title display: the opening seconds of each played song. */
  public synchronized boolean titleCardActive() {
    long now = SystemClock.elapsedRealtime();
    return titleCardStartReal > 0 && now >= titleCardStartReal && now < titleCardEndReal;
  }

  public synchronized long titleCardStartRealtime() { return titleCardStartReal; }

  public synchronized long titleCardEndRealtime() { return titleCardEndReal; }

  /** Milliseconds remaining on the interlude timer countdown, or -1 when none is running. */
  public synchronized long interludeTimerRemainingMs() {
    if (interludeTimerEndsAt < 0) return -1;
    return Math.max(0, interludeTimerEndsAt - SystemClock.elapsedRealtime());
  }

  /** Armed interlude timer seconds (0 = off, the legacy 3 s auto-advance). */
  public synchronized int interludeTimerSeconds() { return settings.getInterludeTimerSeconds(); }

  public synchronized void setInterludeTimerSeconds(int seconds) {
    int value = 0;
    if (seconds == 5 || seconds == 10 || seconds == 15 || seconds == 30) value = seconds;
    settings.setInterludeTimerSeconds(value);
    // A changed armed duration invalidates any running auto-advance/countdown.
    cancelAutoAdvance();
    publish();
  }

  /** Manual override: skip the interlude timer (or the wait) and start the next reserved song. */
  public synchronized void startNextNow() {
    if (stageBrowserActive) return;
    if (!foreground || loading || current != null || queue.peek() == null) return;
    next();
  }

  // ---- Lyric stage style (persisted in SettingsStore, applied by StageView) ----
  public synchronized boolean lyricAllCaps() { return settings.getLyricAllCaps(); }
  public synchronized void setLyricAllCaps(boolean value) { settings.setLyricAllCaps(value); publish(); }
  public synchronized boolean lyricBold() { return settings.getLyricBold(); }
  public synchronized void setLyricBold(boolean value) { settings.setLyricBold(value); publish(); }
  public synchronized int lyricOutline() { return settings.getLyricOutline(); }
  public synchronized void setLyricOutline(int value) { settings.setLyricOutline(value); publish(); }
  public synchronized int lyricActiveColor() { return settings.getLyricActiveColor(); }
  public synchronized void setLyricActiveColor(int value) { settings.setLyricActiveColor(value); publish(); }
  public synchronized float lyricUpcomingOpacity() { return settings.getLyricUpcomingOpacity(); }
  public synchronized void setLyricUpcomingOpacity(float value) {
    settings.setLyricUpcomingOpacity(value);
    publish();
  }
  public synchronized boolean lyricShowUpcoming() { return settings.getLyricShowUpcoming(); }
  public synchronized void setLyricShowUpcoming(boolean value) {
    settings.setLyricShowUpcoming(value);
    publish();
  }
  public synchronized String lyricAlignment() { return settings.getLyricAlignment(); }
  public synchronized void setLyricAlignment(String value) {
    settings.setLyricAlignment(value);
    publish();
  }
  public synchronized String lyricLines() { return settings.getLyricLines(); }
  public synchronized void setLyricLines(String value) { settings.setLyricLines(value); publish(); }
  public synchronized boolean lyricShowTitle() { return settings.getLyricShowTitle(); }
  public synchronized void setLyricShowTitle(boolean value) {
    settings.setLyricShowTitle(value);
    publish();
  }
  public synchronized DuetTag.Focus duetFocus() { return settings.getDuetFocus(); }
  public synchronized void setDuetFocus(DuetTag.Focus focus) {
    settings.setDuetFocus(focus == null ? DuetTag.Focus.ALL : focus);
    publish();
  }

  /** Global lyric sync offset in milliseconds (persisted default). */
  public synchronized int lyricSyncOffsetMs() { return settings.getLyricSyncOffsetMs(); }
  public synchronized void setLyricSyncOffsetMs(int ms) {
    settings.setLyricSyncOffsetMs(Math.max(-2000, Math.min(2000, ms)));
    publish();
  }
  /** The offset that applies to the current song: per-song override, else the global default. */
  public synchronized int lyricOffsetForCurrentSong() {
    Song song = currentSong();
    if (song != null) {
      Integer override = settings.getLyricSyncOffsetOverride(song.id);
      if (override != null) return Math.max(-2000, Math.min(2000, override));
    }
    return lyricSyncOffsetMs();
  }
  /** Mid-song adjustment: stored as a per-song override; 0 clears it back to the default. */
  public synchronized void setSongLyricOffsetMs(int ms) {
    Song song = currentSong();
    int clamped = Math.max(-2000, Math.min(2000, ms));
    if (song == null) {
      setLyricSyncOffsetMs(clamped);
      return;
    }
    settings.setLyricSyncOffsetOverride(song.id, clamped);
    publish();
  }
  /** Playback position with the effective sync offset applied; lyric lookups only. */
  public synchronized long lyricPositionMs() {
    return position() + lyricOffsetForCurrentSong();
  }

  public synchronized String displayOrientation() { return settings.getDisplayOrientation(); }
  public synchronized void setDisplayOrientation(String v) { settings.setDisplayOrientation(v); }
  public synchronized boolean keepScreenOn() { return settings.getKeepScreenOn(); }
  public synchronized void setKeepScreenOn(boolean v) { settings.setKeepScreenOn(v); }
  public synchronized boolean oledShift() { return settings.getOledShift(); }
  public synchronized void setOledShift(boolean v) { settings.setOledShift(v); }
  public synchronized int safeZonePercent() { return settings.getSafeZonePercent(); }
  public synchronized void setSafeZonePercent(int v) { settings.setSafeZonePercent(v); }

  public synchronized String interludeQuickMessagesRaw() {
    return settings.getInterludeQuickMessagesRaw();
  }
  public synchronized void setInterludeQuickMessagesRaw(String raw) {
    settings.setInterludeQuickMessagesRaw(raw);
  }

  /** Resolves live placeholders in an interlude message for display. */
  public synchronized String resolveInterludeTokens(String raw) {
    if (raw == null) return null;
    String out = raw;
    ReservationQueue.Entry next = queue.peek();
    out = out.replace("{next_song}", next != null && next.song != null && next.song.title != null
        ? next.song.title : "");
    out = out.replace("{next_artist}", next != null && next.singer != null ? next.singer : "");
    out = out.replace("{queue_count}", String.valueOf(queue.snapshot().size()));
    out = out.replace("{time}", new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        .format(new java.util.Date()));
    return out;
  }

  /** The stored interlude message with live placeholders resolved. */
  public synchronized String resolvedInterludeText() {
    return resolveInterludeTokens(settings.getInterludeText());
  }
  public synchronized boolean lyricShowWatermark() { return settings.getLyricShowWatermark(); }
  public synchronized void setLyricShowWatermark(boolean value) {
    settings.setLyricShowWatermark(value);
    publish();
  }
  public synchronized boolean lyricShowCountdown() { return settings.getLyricShowCountdown(); }
  public synchronized void setLyricShowCountdown(boolean value) {
    settings.setLyricShowCountdown(value);
    publish();
  }
  public synchronized void resetLyricStyle() { settings.clearLyricStyle(); publish(); }

  // ---- Interlude style ----
  public synchronized int interludeTextColor() { return settings.getInterludeTextColor(); }
  public synchronized void setInterludeTextColor(int value) {
    settings.setInterludeTextColor(value);
    publish();
  }
  public synchronized String interludeAnimation() { return settings.getInterludeAnimation(); }
  public synchronized void setInterludeAnimation(String value) {
    settings.setInterludeAnimation(value);
    publish();
  }
  public synchronized float interludeImageScale() { return settings.getInterludeImageScale(); }
  public synchronized void setInterludeImageScale(float value) {
    settings.setInterludeImageScale(value);
    publish();
  }
  public synchronized String interludeImagePlacement() { return settings.getInterludeImagePlacement(); }
  public synchronized void setInterludeImagePlacement(String value) {
    settings.setInterludeImagePlacement(value);
    publish();
  }
  public synchronized boolean interludeShowUpNext() { return settings.getInterludeShowUpNext(); }
  public synchronized void setInterludeShowUpNext(boolean value) {
    settings.setInterludeShowUpNext(value);
    publish();
  }
  public synchronized boolean interludeShowVisualizer() { return settings.getInterludeShowVisualizer(); }
  public synchronized String interludeVisualizerMode() { return settings.getInterludeVisualizerMode(); }
  public synchronized int interludeVisualizerSensitivity() { return settings.getInterludeVisualizerSensitivity(); }
  public synchronized String interludeUpNextStyle() { return settings.getInterludeUpNextStyle(); }
  public synchronized boolean interludeUpNextCount() { return settings.getInterludeUpNextCount(); }
  public synchronized boolean interludeBgmEnabled() { return settings.getInterludeBgm(); }
  public synchronized boolean interludeChimeEnabled() { return settings.getInterludeChime(); }
  public synchronized void setInterludeVisualizerMode(String v) { settings.setInterludeVisualizerMode(v); publish(); }
  public synchronized void setInterludeVisualizerSensitivity(int v) { settings.setInterludeVisualizerSensitivity(v); publish(); }
  public synchronized void setInterludeUpNextStyle(String v) { settings.setInterludeUpNextStyle(v); publish(); }
  public synchronized void setInterludeUpNextCount(boolean v) { settings.setInterludeUpNextCount(v); publish(); }
  public synchronized void setInterludeBgm(boolean v) { settings.setInterludeBgm(v); updateIntermission(); }
  public synchronized void setInterludeChime(boolean v) { settings.setInterludeChime(v); }
  public synchronized void setInterludeShowVisualizer(boolean value) {
    settings.setInterludeShowVisualizer(value);
    publish();
  }
  public synchronized boolean interludeShowWatermark() { return settings.getInterludeShowWatermark(); }
  public synchronized void setInterludeShowWatermark(boolean value) {
    settings.setInterludeShowWatermark(value);
    publish();
  }

  /** The legacy pair the last folder scan found, or null. */
  public synchronized Uri pendingLegacyIndexUri() { return pendingLegacyIndexUri; }

  public synchronized Uri pendingLegacyBlobUri() { return pendingLegacyBlobUri; }

  /** Retries the scanned legacy pair with a key the user typed (never persisted). */
  boolean importPendingLegacyKey(
      ph.kanta.reborn.core.legacy.LegacyImportKey key) {
    return key != null && pendingLegacyIndexUri != null && pendingLegacyBlobUri != null
        && importLegacyPair(pendingLegacyIndexUri, pendingLegacyBlobUri, key);
  }

  boolean libraryImporting = false;
  private Listener listener;
  private ScoreSink scoreSink;
  public PlaybackBackend player, pending;
  public RenderedPlaybackClock currentClock;
  float volume = 1, tempo = 1;
  int pitch;
  float lyricScale = .6f;
  /** Cached decoded interlude image; cleared whenever the stored image changes. */
  private android.graphics.drawable.Drawable interludeImageCache;
  private final SettingsStore settings;
  /** Music-session equalizer; attached to each playback backend's media session. */
  private final MusicEqualizer equalizer;
  /** Backend a pending equalizer retry targets; null while no retry is scheduled. */
  private PlaybackBackend equalizerRetryFor;
  private int equalizerRetries;
  boolean realm;
  final PartyAudio party;
  private android.media.MediaPlayer scorePresetPlayer;
  /** Cached reveal video per result band, indexed by {@link #scoreTrackIndex}; null when the band has no video yet. */
  private volatile File[] scoreVideos = new File[5];
  /** Probed reveal-video duration in ms in the same index space; 0 when unavailable. */
  private volatile int[] scoreVideoDurations = new int[5];
  final KeypadSounds keypadSounds;
  final MicrophoneInput microphone;
  /** Scenic video library; null when its private storage cannot be opened. */
  final BgvLibrary bgvLibrary;
  final MicrophoneMonitor monitor;
  /** Optional local vocal clip: the voice the monitor would play, raw and with the preset. */
  private final ph.kanta.reborn.core.VocalCapture vocalCapture =
      new ph.kanta.reborn.core.VocalCapture(48000, 480, 10 * 60_000);
  String microphoneNotice, monitorNotice;
  public final android.content.SharedPreferences options;
  boolean foreground, loopEnabled = true, auxiliaryInterrupted, assigningPad;
  private boolean stageBrowserActive;

  boolean isStageBrowserActive() { return stageBrowserActive; }

  /** The embedded browser owns playback until explicitly closed; closing never resumes a song. */
  void setStageBrowserActive(boolean active) {
    if (stageBrowserActive == active) return;
    stageBrowserActive = active;
    if (active) {
      cancelAutoAdvance();
      discardPendingStart();
      pause();
      stopScorePresetSound();
      party.stopAll();
    }
    publish();
  }

  private boolean hostLoopStateSaved, loopEnabledBeforeHidden = true;
  private Runnable autoAdvance;
  private UUID autoAdvanceEntryId;
  /** elapsedRealtime millis at which the running interlude timer countdown ends; -1 when none. */
  private long interludeTimerEndsAt = -1;
  /** Audible length of the score-celebration track; auto-advance waits until it has played. */
  static final long CELEBRATION_HOLD_MS = 12_000L;
  /**
   * How long a song handoff waits for the outgoing playback to free its SoundFont bank before the
   * successor's bank is opened. The free itself is fast (queued on an idle worker); the bound only
   * exists so a wedged worker cannot hang the handoff.
   */
  static final long HANDOFF_RELEASE_TIMEOUT_MS = 4_000L;
  /** The score song plays its full length before auto-advance may continue; -1 when none. */
  private long celebrationEndsAt = -1;
  /**
   * Real playback time until which score audio owns the output; -1 when silent.
   *
   * <p>A finished song clears {@code current}, so without this guard the between-song loop
   * would start immediately and play on top of the score celebration or a custom score
   * sound. Score audio and the interlude BGM are mutually exclusive.
   */
  private long scoreAudioUntil = -1;

  /** True while score audio (celebration, custom tier sound) is still audible. */
  private boolean scoreAudioPlaying() {
    return scoreAudioUntil > 0 && SystemClock.elapsedRealtime() < scoreAudioUntil;
  }

  /**
   * Claims the audio boundary for score audio and silences the interlude BGM at once.
   * The interlude decision re-runs when the claim expires, so BGM resumes afterwards.
   */
  private void holdScoreAudio(long millis) {
    if (millis <= 0) return;
    long until = SystemClock.elapsedRealtime() + millis;
    if (until > scoreAudioUntil) scoreAudioUntil = until;
    updateIntermission(); // allowed is now false: stops the loop immediately
    main.removeCallbacks(resumeInterlude);
    main.postDelayed(resumeInterlude, millis + 60);
  }

  /** Re-evaluates the interlude once score audio has finished. */
  private final Runnable resumeInterlude = () -> {
    if (scoreAudioPlaying()) return;
    scoreAudioUntil = -1;
    publish();
  };
  private Runnable scheduledMelodyCountdown;
  String loopSongId = "";
  /** Cached copy of the bundled standby interlude; null until prepared on startup. */
  private File bundledInterludeFile;
  /** URIs of the legacy pair found by the last "Add Karaoke Folder" scan. */
  private Uri pendingLegacyIndexUri, pendingLegacyBlobUri;
  /** Album created for the in-progress Shub+Idx import; null for the Default Library path. */
  private String pendingLegacySourceId;
  /** Display name used when the Shub+Idx import creates its album (and on key re-entry). */
  private String pendingLegacySourceName;
  final String[] customPads = new String[8];
  private final long[] padGeneration = new long[8];
  String soundFontName = "";
  private long generation = 0;
  interface CountdownHost {
    Runnable show(int seconds, boolean lyricsAvailable, Runnable complete);
  }
  private CountdownHost countdownHost;
  private Runnable cancelCountdownView;
  private ReservationQueue.Entry countingEntry;
  /** elapsedRealtime millis at which the running vocal countdown ends; -1 when none. */
  private long countdownEndsAt = -1;
  private long countdownTotalMs = 0;
  /** Grand title display window in elapsedRealtime: [start, end). */
  private long titleCardStartReal = -1;
  private long titleCardEndReal = -1;
  /** The moment the interlude must be gone (countdown start); -1 = no cut. */
  private long interludeCutReal = -1;
  private boolean countingQueued;
  private boolean pendingHasFocus;

  void setCountdownHost(CountdownHost host) {
    cancelCountdown();
    countdownHost = host;
  }

  void cancelCountdown() {
    cancelScheduledMelodyCountdown();
    if (countingEntry != null) discardPendingStart();
    else clearCountdown();
  }

  private void cancelScheduledMelodyCountdown() {
    if (scheduledMelodyCountdown != null) main.removeCallbacks(scheduledMelodyCountdown);
    scheduledMelodyCountdown = null;
  }

  private void cancelAutoAdvance() {
    if (autoAdvance != null) main.removeCallbacks(autoAdvance);
    autoAdvance = null;
    autoAdvanceEntryId = null;
    interludeTimerEndsAt = -1;
    celebrationEndsAt = -1;
  }

  private void discardPendingStart() {
    cancelScheduledMelodyCountdown();
    cancelEqualizerRetry();
    ++generation;
    PlaybackBackend discarded = pending;
    pending = null;
    loading = false;
    clearCountdown();
    if (discarded != null) discarded.release();
    if (pendingHasFocus && player == null && !microphone.enabled() && !monitor.enabled()) {
      audio.abandonAudioFocusRequest(focus);
    }
    pendingHasFocus = false;
  }

  private void clearCountdown() {
    countingEntry = null;
    countdownEndsAt = -1;
    countdownTotalMs = 0;
    Runnable cancel = cancelCountdownView;
    cancelCountdownView = null;
    if (cancel != null) cancel.run();
  }

  private void startLocal(ReservationQueue.Entry entry, boolean queued) {
    if (stageBrowserActive) return;
    if (switchingSource || !songs.contains(entry.song)) return;
    cancelAutoAdvance();
    // The score celebration runs to natural completion across the song boundary;
    // only Stop, focus loss or leaving the app silences it.
    int seconds = countdownHost == null ? 0 : settings.getCountdownLength();
    if (seconds > 0) {
      // Track cancellation during decoding too; the view is only created in ready().
      countingEntry = entry;
      countingQueued = queued;
    }
    prepare(entry, queued, seconds);
  }
  private final ExecutorService lyricWorker = Executors.newSingleThreadExecutor();
  private boolean lyricSearchBusy;
  private boolean autoLyricSearchBusy;
  
  private long autoLyricSearchAt;
  long lyricLookupGeneration;
  
  private long nextLyricSearchAt;

  private final AudioManager audio;
  private final AudioFocusRequest focus;

  final DiagnosticEvents diagnostics;

  SessionController(Context context, DiagnosticEvents diagnostics) {
    this.context = context;
    this.diagnostics = diagnostics;
    BgvLibrary library = null;
    try {
      library = new BgvLibrary(context);
    } catch (IOException failure) {
      // The scenic video picker is an optional surface. Losing its private directory must not
      // take the whole session — and the user's music — down with it.
      library = null;
    }
    bgvLibrary = library;
    companion = new CompanionControl(this);
    browserCompanion = new BrowserCompanion(this);
    kantaConnectHost = new KantaConnectHost(context, new KantaConnectHost.HostAdapter() {
      @Override public String handleRequest(String action, String argument, String singer) {
        return handleKantaConnectRequest(action, argument, singer);
      }
      @Override public boolean isReady() {
        return ready && !loading && !importing;
      }
    });
    monitor =
        new MicrophoneMonitor(
            context, this::publish, this::setMonitorNotice, this::inputReading, vocalCapture);
    microphone =
        new MicrophoneInput(context, this::publish, this::setMicrophoneNotice, monitor::offer);
    options = context.getSharedPreferences("stage-options-v1", Context.MODE_PRIVATE);
    reverbEffectMode = boundedIntOption("soundfont.reverb.mode", 0, 0, 2);
    reverbPreset = boundedIntOption("soundfont.reverb.preset", 0, 0, 7);
    chorusEffectMode = boundedIntOption("soundfont.chorus.mode", 0, 0, 2);
    chorusPreset = boundedIntOption("soundfont.chorus.preset", 0, 0, 7);
    reverbPredelay = boundedFloatOption("soundfont.reverb.predelay", 0f, 0f, 100f);
    limiterEnabled = options.getBoolean("soundfont.limiter.enabled", false);
    limiterThresholdDb = boundedFloatOption("soundfont.limiter.thresholdDb", -1f, -60f, 0f);
    readEffectParameters("soundfont.reverb.custom", reverbCustom,
        new float[] {0f, 0f, 0f, 0f}, new float[] {1f, 1f, 100f, 1f});
    readEffectParameters("soundfont.chorus.custom", chorusCustom,
        new float[] {1f, 0f, 0.05f, 0f, 0f}, new float[] {8f, 1f, 10f, 50f, 1f});
    // Only scalar DSP settings survive recreation; hardware IDs and activation never do.
    int inputGain = 0, inputGate = ph.kanta.reborn.core.MicrophoneInputDsp.GATE_OFF;
    try { inputGain = options.getInt("micInputGainDb", 0); }
    catch (ClassCastException invalid) { /* Malformed/imported preference: neutral fallback. */ }
    try { inputGate = options.getInt("micInputGateDb", inputGate); }
    catch (ClassCastException invalid) { /* Malformed/imported preference: gate remains off. */ }
    microphone.parameters(inputGain, inputGate);
    settings = new SettingsStore(context);
    equalizer = new MusicEqualizer(settings);
    volume = Math.min(1f, Math.max(0f, settings.getMasterVolume()));
    tempo = Math.min(2f, Math.max(0.5f, settings.getTempo()));
    pitch = Math.min(12, Math.max(-12, settings.getPitch()));
    // Lyric size presets: 20/40/60/80/100 percent. Values outside the offered
    // range (older continuous slider saved 0.75-1.5) snap into it on load.
    lyricScale = Math.max(.2f, Math.min(2f, options.getFloat("lyricScale", .6f)));
    loopSongId = options.getString("loopSong", "");
    keypadSounds = new KeypadSounds();
    party =
        new PartyAudio(
            this::publish,
            notice -> {
              loopEnabled = false;
              message = notice;
              publish();
            });
    party.volumes(options.getFloat("sfxVolume", .6f), options.getFloat("loopVolume", .35f));
    for (int i = 0; i < 8; i++) customPads[i] = options.getString("pad." + i, "");
    audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    focus =
        new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build())
            .setOnAudioFocusChangeListener(
                change -> {
                  if (change < 0) {
                    auxiliaryInterrupted = true;
                    loopEnabled = false;
                    stopScorePresetSound();
                    party.stopAll();
                    interruptMonitor("Voice playback stopped because another app took over audio.");
                    pause();
                    publish();
                  }
                },
                main)
            .build();
    BroadcastReceiver noisy =
        new BroadcastReceiver() {
          @Override
          public void onReceive(Context c, Intent i) {
            // Selecting a Bluetooth call route can itself retire A2DP. The muted monitor's
            // exact-device guard, not this media-route broadcast, decides whether it can start.
            if (!monitor.negotiatingCommunication()) {
              interruptMonitor("Audio output changed. Choose your headphones again.");
            }
            pause();
            publish();
          }
        };
    if (Build.VERSION.SDK_INT >= 33)
      context.registerReceiver(
          noisy,
          new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
          Context.RECEIVER_NOT_EXPORTED);
    else
      context.registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    io.execute(
        () -> {
          try {
            repository = new LibraryRepository(context);
            repository.load();
            SoundFontSource bank = repository.soundFont();
            String bankLabel = repository.soundFontName();
            List<Song> loaded = repository.songs();
            List<LibraryRepository.SavedSet> sets = repository.sets();
            List<LibraryRepository.SoundFontEntry> banks = repository.soundFonts();
            List<ReservationQueue.Entry> restored = repository.queue();
            main.post(
                () -> {
                  songs = loaded;
                  savedSets = sets;
                  soundFonts = banks;
                  queue.restore(restored);
                  selectedSoundFont = bank;
                  soundFontName = bankLabel;
                  ready = true;
                  if (importProgressListener != null)
                    repository.setImportProgressListener(importProgressDispatcher);
                  preparePads();
                  prepareInterlude();
                  prepareKeypadSounds();
                  // This marker runs after the three startup audio I/O tasks on the serial executor.
                  io.execute(() -> main.post(() -> {
                    startupAudioPrepared = true;
                    publish();
                  }));
                  restoreStage();
                  message = "Your music. Your stage.";
                  publish();
                });
          } catch (Exception e) {
            main.post(
                () -> {
                  startupLibraryFailed = true;
                  message =
                      "Could not open saved library. Your original files have not been changed.";
                  publish();
                });
          }
        });
  }

  void listen(Listener l) {
    listener = l;
    if (l != null) l.changed();
  }

  void setScoreSink(ScoreSink sink) {
    scoreSink = sink;
  }

  void publish() {
    if (autoAdvanceEntryId != null
        && (queue.peek() == null || !autoAdvanceEntryId.equals(queue.peek().id)))
      cancelAutoAdvance();
    if (countingEntry != null && countingQueued && countingEntry != queue.peek()) cancelCountdown();
    if (!microphone.enabled()) monitor.stop();
    updateIntermission();
    prepareStageShuffle();
    if (listener != null) listener.changed();
  }

  public void selectScenicClip(String clipId) {
    BundledBgvCatalog.Clip clip = BundledBgvCatalog.byId(clipId);
    if (clip == null || !canChangeStageMedia() || stageStore == null) return;
    long request = ++stageRequest;
    choosingStage = true;
    visualShuffle.invalidate();
    message = "Preparing " + clip.title + "…";
    publish();
    io.execute(() -> {
      File destination = new File(stageStore.getRoot(), clip.id + ".video");
      StageMediaStore.Selection saved = null;
      if (prepareBundledStageVideo(destination, clip)) {
        try { saved = stageStore.selectBundledVideo(destination.getName()); }
        catch (Exception unavailable) { }
      }
      StageMediaStore.Selection selection = saved;
      main.post(() -> {
        if (request != stageRequest) return;
        choosingStage = false;
        message = selection == null ? "Could not load " + clip.title : "Background: " + clip.title;
        if (selection == null) publish();
        else applyStage(selection);
      });
    });
  }

  /** IO only; caching a bundled shuffle candidate never changes selection.json. */
  private boolean prepareBundledStageVideo(File destination, BundledBgvCatalog.Clip clip) {
    if (destination.length() == clip.sizeBytes) return true;
    try {
      File temp = File.createTempFile("bgv-", ".tmp", destination.getParentFile());
      try {
        return BundledBgvCatalog.copyTo(context, clip, temp)
            && temp.length() == clip.sizeBytes && temp.renameTo(destination);
      } finally {
        temp.delete();
      }
    } catch (IOException unavailable) {
      return false;
    }
  }

  private void prepareStageShuffle() {
    if (!foreground || !canChangeStageMedia() || choosingStage || stageSelection == null
        || stageStore == null || !visualShuffle.needsPreparation()) return;
    boolean video = "video".equals(stageKind);
    if ((!video && !"photo".equals(stageKind)) || !stageShuffleEnabled(video)) return;
    List<StageMediaSource> pool = new ArrayList<>();
    Map<StageMediaSource, BundledBgvCatalog.Clip> bundled = new HashMap<>();
    for (StageMediaStore.Entry entry : stageSelection.imports) {
      if (entry.video == video) pool.add(entry.file);
    }
    if (video) {
      for (BundledBgvCatalog.Clip clip : BundledBgvCatalog.BUILT_IN) {
        StageMediaSource file = new StageMediaSource(new File(stageStore.getRoot(), clip.id + ".video"));
        bundled.put(file, clip);
        pool.add(file);
      }
    }
    long request = visualShuffle.beginPreparation();
    List<StageMediaSource> alternatives = StageVisualShuffle.alternatives(
        pool, video ? stageVideo() : stagePhotoFile(), visualRandom);
    if (alternatives.isEmpty()) return;
    io.execute(() -> {
      for (StageMediaSource candidate : alternatives) {
        try {
          BundledBgvCatalog.Clip clip = bundled.get(candidate);
          if (clip != null ? !prepareBundledStageVideo(candidate.ownedFile, clip) : !candidate.isFile()) continue;
          android.graphics.Bitmap photo = video ? null : StageMediaStore.displayPhoto(context, candidate);
          PreparedStageVisual prepared = new PreparedStageVisual(candidate, photo);
          main.post(() -> {
            if (visualShuffle.isCurrent(request)) visualShuffle.prepared(request, prepared);
            else if (photo != null) photo.recycle();
          });
          return;
        } catch (Exception | OutOfMemoryError unavailable) {
          // A missing or unreadable candidate must not displace the displayed one.
        }
      }
    });
  }

  /** Only the successful new-song/standby transitions may project an automatic change. */
  private void applyStageShuffleBoundary(boolean startingSong) {
    if (!foreground) return;
    boolean video = "video".equals(stageKind);
    if (!video && !"photo".equals(stageKind)) return;
    if (!stageShuffleEnabled(video)) {
      if (shuffledVisual != null) {
        shuffledVisual = null;
        if (!video) scenic = manualStagePhoto;
        visualGeneration++;
        visualEpoch = SystemClock.elapsedRealtime();
      }
    } else if (startingSong && canChangeStageMedia() && !choosingStage && !cameraPreviewEnabled) {
      PreparedStageVisual prepared = visualShuffle.takeAtSongBoundary();
      if (prepared != null) {
        shuffledVisual = prepared;
        if (!video) scenic = prepared.photo;
        visualGeneration++;
        visualEpoch = SystemClock.elapsedRealtime();
      }
    }
  }

  private void restoreStage() {
    io.execute(
        () -> {
          try {
            stageStore = new StageMediaStore(context);
            StageMediaStore.Selection selection = stageStore.load();

            // If no saved stage (default scenic with no video), initialize default BGV
            final StageMediaStore.Selection finalSelection;
            if (!stageStore.hasSavedSelection() && !settings.getBgvDefaultSelected()) {
              BundledBgvCatalog.Clip defaultClip = BundledBgvCatalog.defaultClip();
              if (defaultClip != null) {
                File dest = new File(stageStore.getRoot(), defaultClip.id + ".video");
                if (BundledBgvCatalog.copyTo(context, defaultClip, dest)) {
                  finalSelection = stageStore.selectBundledVideo(dest.getName());
                  settings.setBgvDefaultSelected(true);
                } else {
                  finalSelection = selection;
                }
              } else {
                finalSelection = selection;
              }
            } else {
              finalSelection = selection;
            }

            main.post(
                () -> {
                  applyStage(finalSelection);
                  // Photo decoding, if needed, is queued by applyStage before this marker.
                  io.execute(() -> main.post(() -> {
                    stageReady = true;
                    publish();
                  }));
                });
          } catch (Exception failure) {
            main.post(
                () -> {
                  stageStore = null;
                  stageReady = true;
                  message =
                      "Saved stage media is unavailable. Scenic backgrounds remain available.";
                  publish();
                });
          }
        });
  }

  void importStage(android.net.Uri uri, boolean video) {
    if (!ready || !canChangeStageMedia() || stageStore == null) return;
    importing = true;
    importCancelled.set(false);
    choosingStage = false;
    visualShuffle.invalidate();
    long token = ++stageRequest;
    message = video ? "Opening your background video…" : "Opening your background photo…";
    publish();
    io.execute(
        () -> {
          try {
            StageMediaStore.Selection selection =
                stageStore.importMedia(uri, video, importCancelled::get);
            main.post(
                () -> {
                  importing = false;
                  message = "Your background is ready. The original file is unchanged.";
                  if (token == stageRequest) applyStage(selection);
                  else {
                    stageSelection = selection;
                    publish();
                  }
                });
          } catch (Exception failure) {
            main.post(
                () -> {
                  importing = false;
                  message =
                      "Stage import stopped or the media is unsupported. Your previous background"
                          + " is retained.";
                  publish();
                });
          }
        });
  }

  void importStageBatch(List<Uri> uris, boolean video) {
    if (!ready || !canChangeStageMedia() || stageStore == null || uris.isEmpty()) return;
    List<Uri> sources = new ArrayList<>(uris);
    importing = true;
    importCancelled.set(false);
    message = context.getString(R.string.media_library_copying);
    publish();
    io.execute(() -> {
      try {
        StageMediaStore.ImportResult result = stageStore.importBatch(sources, video, importCancelled::get);
        StageMediaStore.Selection selection = stageStore.selection();
        android.content.res.Resources resources = context.getResources();
        StringBuilder status = new StringBuilder(resources.getQuantityString(
            R.plurals.media_library_import_added, result.added, result.added));
        if (result.duplicates > 0) status.append(' ').append(resources.getQuantityString(
            R.plurals.media_library_import_duplicates, result.duplicates, result.duplicates));
        if (result.skipped > 0) status.append(' ').append(resources.getQuantityString(
            R.plurals.media_library_import_skipped, result.skipped, result.skipped));
        if (result.cancelled) status.append(' ').append(context.getString(R.string.media_library_import_cancelled));
        main.post(() -> {
          stageSelection = selection;
          visualShuffle.invalidate();
          importing = false;
          message = status.toString();
          publish();
        });
      } catch (Exception failure) {
        main.post(() -> {
          importing = false;
          message = context.getString(R.string.media_library_import_failed);
          publish();
        });
      }
    });
  }

  private boolean removingVisual;

  boolean canChangeStageMedia() {
    return stageReady && !importing && !removingVisual;
  }

  void removeStageImport(StageMediaSource file, boolean video, java.util.function.Consumer<String> completed) {
    if (!canChangeStageMedia() || stageStore == null) {
      completed.accept("Wait for Stage Visuals to finish, then try again.");
      return;
    }
    if (file.equals(video ? stageVideo() : stagePhotoFile())) {
      completed.accept(context.getString(R.string.media_library_visual_remove_blocked));
      return;
    }
    // The store also protects the exact manual fallback, including a queued Use.
    visualShuffle.invalidate();
    removingVisual = true;
    publish();
    io.execute(() -> {
      try {
        boolean deleted = stageStore.removeImport(file.getName(), video);
        StageMediaStore.Selection selection = stageStore.selection();
        main.post(() -> {
          stageSelection = selection;
          visualShuffle.invalidate();
          removingVisual = false;
          publish();
          completed.accept(deleted ? "Saved background removed."
              : "Background removed from the list, but its stored copy could not be erased.");
        });
      } catch (Exception failure) {
        main.post(() -> {
          removingVisual = false;
          publish();
          completed.accept("Could not remove this background. Choose a different background and try again.");
        });
      }
    });
  }

  void chooseStage(String kind) {
    chooseStageMedia(() -> stageStore.select(kind));
  }

  void chooseStageImport(StageMediaSource file, boolean video) {
    chooseStageMedia(() -> stageStore.selectImport(file.getName(), video));
  }

  private void chooseStageMedia(java.util.concurrent.Callable<StageMediaStore.Selection> select) {
    if (!canChangeStageMedia() || stageStore == null) return;
    long token = ++stageRequest;
    choosingStage = true;
    visualShuffle.invalidate();
    io.execute(
        () -> {
          try {
            StageMediaStore.Selection selection = select.call();
            main.post(
                () -> {
                  if (token == stageRequest) {
                    choosingStage = false;
                    applyStage(selection);
                  }
                });
          } catch (Exception failure) {
            main.post(
                () -> {
                  if (token == stageRequest) {
                    choosingStage = false;
                    message = "Could not use this background.";
                    publish();
                  }
                });
          }
        });
  }

  private void applyStage(StageMediaStore.Selection selection) {
    visualShuffle.invalidate();
    if (shuffledVisual != null && "photo".equals(stageKind)) scenic = manualStagePhoto;
    shuffledVisual = null;
    manualStagePhoto = null;
    stageSelection = selection;
    stageKind = selection.kind;
    stageVideo = stageKind.equals("video") ? selection.video : null;
    visualEpoch = android.os.SystemClock.elapsedRealtime();
    long token = ++visualGeneration;
    if (stageKind.equals("photo") && selection.photo != null) {
      io.execute(
          () -> {
            try {
              android.graphics.Bitmap photo = StageMediaStore.displayPhoto(context, selection.photo);
              main.post(
                  () -> {
                    if (token == visualGeneration && stageKind.equals("photo")) {
                      manualStagePhoto = photo;
                      if (shuffledVisual == null) scenic = photo;
                      publish();
                    } else photo.recycle();
                  });
            } catch (Exception | OutOfMemoryError failure) {
              main.post(
                  () -> {
                    if (token == visualGeneration) {
                      message =
                          "This photo cannot be displayed. Choose another or a Scenic background.";
                      publish();
                    }
                  });
            }
          });
    }
    publish();
  }

  private void prepareInterlude() {
    io.execute(
        () -> {
          try {
            File root = new File(context.getCacheDir(), "interlude-v1");
            if (!root.isDirectory() && !root.mkdirs())
              throw new IOException("Cannot create interlude cache");
            File file = new File(root, "standby-loop.mp3");
            if (BundledInterlude.copyTo(context, file)) {
              main.post(
                  () -> {
                    bundledInterludeFile = file;
                    publish();
                  });
            }
          } catch (Exception failure) {
            // The bundled welcome is optional: a failed cache write leaves the
            // intermission silent; a user import can still be used.
          }
        });
  }


  /** Copies keypad tone assets to cache and loads them into the SoundPool. */
  private void prepareKeypadSounds() {
    // Load keypad sounds on IO thread to avoid blocking UI
    io.execute(
        () -> {
          try {
            File root = new File(context.getCacheDir(), "keypad-v1");
            if (!root.isDirectory() && !root.mkdirs())
              throw new IOException("Cannot create keypad cache");
            String[] names = {"Zero","One","Two","Three","Four","Five","Six","Seven","Eight","Nine","Delete","Reserve"};
            for (String name : names) {
              File file = new File(root, name + ".mp3");
              try (java.io.InputStream in = context.getAssets().open("keypad/" + name + ".mp3");
                   java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
              }
            }
            // Load into SoundPool on IO thread (load() is async but returns immediately)
            keypadSounds.load(root);
          } catch (Exception ignored) {}
        });
  }

  /**
   * Plays a keypad tone if no song is currently playing.
   *
   * <p>Key feedback must never mask or interrupt karaoke audio, so the tone is gated on
   * {@code !isPlaying()}. Accepts "0"–"9", "delete", "reserve".
   */
  public void playKeypadSound(String key) {
    if (playing) return;
    keypadSounds.play(key);
  }

  private void preparePads() {

    io.execute(
        () -> {
          try {
            ArrayList<File> padFiles = new ArrayList<>();
            File padRoot = new File(context.getCacheDir(), "party-v1");
            if (!padRoot.isDirectory() && !padRoot.mkdirs())
              throw new IOException("Cannot create party cache");
            for (int i = 0; i < 8; i++) {
              File file = new File(padRoot, "pad-" + i + ".wav");
              android.util.AtomicFile output = new android.util.AtomicFile(file);
              FileOutputStream stream = output.startWrite();
              try {
                try (InputStream input = context.getAssets().open("party/pad-" + i + ".wav")) {
                  byte[] buffer = new byte[8192];
                  int count;
                  while ((count = input.read(buffer)) != -1) stream.write(buffer, 0, count);
                }
                output.finishWrite(stream);
              } catch (Exception failure) {
                output.failWrite(stream);
                throw failure;
              }
              padFiles.add(file);
            }
            File[] scoreTracks = new File[5];
            int[] scoreTrackDurations = new int[5];
            for (int i = 0; i < TIER_TRACK_ASSETS.length; i++) {
              File file = new File(padRoot, TIER_TRACK_ASSETS[i]);
              try (InputStream input = context.getAssets().open("party/" + TIER_TRACK_ASSETS[i]);
                  FileOutputStream output = new FileOutputStream(file)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
              }
              scoreTracks[i] = file;
              scoreTrackDurations[i] = probeDurationMs(file);
            }
            main.post(
                () -> {
                  party.loadBuiltins(padFiles);
                  party.loadScoreTracks(scoreTracks, scoreTrackDurations);
                  for (int i = 0; i < 8; i++) {
                    final int slot = i;
                    Song clip =
                        songs.stream()
                            .filter(song -> song.id.equals(customPads[slot]))
                            .findFirst()
                            .orElse(null);
                    if (clip != null && isAudio(clip)) validatePad(slot, clip, false);
                  }
                });
          } catch (Exception failure) {
            main.post(
                () -> {
                  message = "Party sounds could not be loaded. Karaoke remains available.";
                  publish();
                });
          }
        });
    // The reveal videos are only shown at score-reveal time, never on the startup path.
    // Copying them on the serial `io` executor would delay `startupAudioPrepared`, so they
    // warm up on the idle `preparation` executor instead; a score shown before the copy lands
    // falls back to the band's static background.
    prepareScoreVideos();
  }

  /** Warms the per-band reveal videos in the background; optional, off the startup path. */
  private void prepareScoreVideos() {
    preparation.execute(
        () -> {
          File padRoot = new File(context.getCacheDir(), "party-v1");
          if (!padRoot.isDirectory() && !padRoot.mkdirs()) return;
          File[] videoFiles = new File[TIER_TRACK_ASSETS.length];
          int[] videoDurations = new int[TIER_TRACK_ASSETS.length];
          for (int i = 0; i < TIER_TRACK_ASSETS.length; i++) {
            String videoAsset =
                TIER_TRACK_ASSETS[i].substring(0, TIER_TRACK_ASSETS[i].length() - 4) + ".mp4";
            File file = new File(padRoot, videoAsset);
            try {
              copyAssetUnlessCurrent("party/" + videoAsset, file);
              videoFiles[i] = file;
              videoDurations[i] = probeDurationMs(file);
            } catch (Exception missing) {
              // This band has no reveal video; its static background stays.
            }
          }
          main.post(
              () -> {
                scoreVideos = videoFiles;
                scoreVideoDurations = videoDurations;
              });
        });
  }

  // PitchSource: the single microphone owner lends its estimate to pitch-based features so
  // they never open a second capture.

  /**
   * The note the pitch game measures against: the tonic of the playing song's key, or A4 when
   * no key is known. A song in A minor therefore targets 440 Hz, and one in C major targets
   * middle C.
   */
  public float practiceTargetHz() {
    if (!currentKeyPresent) return 440f;
    float hz = MidiKey.practiceTargetHz(currentKeySharpsFlats, currentKeyMinor);
    return hz > 0f ? hz : 440f;
  }

  /**
   * The melody note sounding at the current playback position (0-127), or -1 when the song has
   * no melody reference or nothing is sounding right now. Read-only, used so coaching is about
   * the song being sung rather than a fixed reference note.
   */
  public int currentMelodyNote() {
    MelodyTarget target = currentGuideTarget;
    if (target == null || !target.available() || current == null) return -1;
    long at = position();
    for (MelodyTarget.Window window : target.windows) {
      if (at < window.start) return -1;
      if (at < window.end) return window.note;
    }
    return -1;
  }

  /**
   * The loaded song's melody reference, or null when playback has none. Read-only: the pitch
   * guide renders these windows but never edits or re-extracts them.
   */
  public MelodyTarget melodyTarget() {
    return currentTarget;
  }

  /** Melody selected for the visual guide; may exist even when scoring stays unavailable. */
  public MelodyTarget melodyGuideTarget() {
    return currentGuideTarget;
  }

  /** Semitone transpose currently applied to playback, so the guide can align to it. */
  public int keyOffset() {
    return pitch;
  }

  /** The playing song's key name, for the learning assistant. */
  public String practiceKeyName() {
    if (!currentKeyPresent) return "C major";
    String name = MidiKey.name(currentKeySharpsFlats, currentKeyMinor);
    return name == null ? "C major" : name;
  }

  @Override
  public float currentPitchHz() {
    // SPICE is the calibrated estimate and is preferred when it is available; the frame
    // detector is the fallback so the pitch features keep working without the model.
    float calibrated = microphone.calibratedPitchHz();
    if (calibrated > 0f) return calibrated;
    MicrophoneInput.Reading reading = inputReading();
    if (reading == null || reading.pitch == null || reading.pitch.confidence <= 0) return 0f;
    return (float) reading.pitch.frequencyHz;
  }

  @Override
  public long measuredAtMs() {
    if (microphone.calibratedPitchHz() > 0f) return microphone.calibratedMeasuredAt();
    MicrophoneInput.Reading reading = inputReading();
    return reading == null ? 0L : reading.measuredAt;
  }

  private MicrophoneInput.Reading inputReading() {
    return microphone.reading();
  }

  static boolean isAudio(Song song) {
    return song.fileName.endsWith(".mp3") || song.fileName.endsWith(".wav");
  }

  void setScoring(boolean enabled) {
    if (scoringEnabled == enabled) return;
    scoringEnabled = enabled;
    resetScore();
    publish();
  }

  void scoreLatency(int milliseconds) {
    int value = Math.max(-500, Math.min(1500, milliseconds));
    if (scoreLatency == value) return;
    scoreLatency = value;
    resetScore();
    publish();
  }

  boolean scoreReady() {
    return score != null && player != null && player.controlsSettled();
  }

  String scoreStatus() {
    if (!scoringEnabled) return "Song scoring off";
    if (current == null) return "Scoring ready for the next song";
    if (currentTarget == null || !currentTarget.available())
      return currentTarget == null ? "Melody reference unavailable" : currentTarget.unavailable;
    if (!microphone.enabled()) return "Turn on microphone input for a pitch-following estimate";
    if (!scoreReady()) return "Waiting for song playback…";
    MelodyScoreSession.Estimate value = score.estimate();
    return value.reportable
        ? String.format(
            java.util.Locale.ROOT,
            "Live estimate %.0f · coverage %.0f%%",
            value.overall,
            value.coverage)
        : "Listening for enough stable voice input";
  }

  private void resetScore() {
    long request = ++scoreRequest;
    if (score != null) score.cancel();
    score = null;
    lastScoreReading = -1;
    scoreFrameFloor = SystemClock.elapsedRealtime();
    scoreWaitingForControls = true;
    if (!scoringEnabled
        || playbackIdentity == null
        || currentTarget == null
        || !currentTarget.available()) return;
    UUID identity = playbackIdentity;
    MelodyTarget target = currentTarget;
    int key = pitch;
    float rate = tempo;
    preparation.execute(
        () -> {
          if (request != scoreRequest) return;
          MelodyScoreSession prepared = new MelodyScoreSession(identity, target, key, rate);
          main.post(
              () -> {
                if (request != scoreRequest
                    || !scoringEnabled
                    || !identity.equals(playbackIdentity)) {
                  prepared.cancel();
                  return;
                }
                score = prepared;
                scoreFrameFloor = SystemClock.elapsedRealtime();
                publish();
              });
        });
  }

  void observeMicrophone() {
    publishTuneTarget();
    if (!foreground || !playing || !scoringEnabled || score == null || playbackIdentity == null)
      return;
    if (!player.controlsSettled()) {
      scoreWaitingForControls = true;
      scoreFrameFloor = SystemClock.elapsedRealtime();
      return;
    }
    if (scoreWaitingForControls) {
      scoreWaitingForControls = false;
      scoreFrameFloor = SystemClock.elapsedRealtime();
      return;
    }
    long sourcePosition = position();
    if (sourcePosition >= currentDuration) return;
    MicrophoneInput.Reading reading = microphone.reading();
    if (reading == null || reading.measuredAt <= lastScoreReading) return;
    lastScoreReading = reading.measuredAt;
    // A complete dry frame must belong to this transport/calibration epoch.
    long earliest = reading.measuredAt - 86 - Math.max(0, scoreLatency);
    if (earliest < scoreFrameFloor || reading.pitch == null) return;
    long aligned =
        MelodyScoreSession.align(
            reading.measuredAt - 43,
            SystemClock.elapsedRealtime(),
            sourcePosition,
            tempo,
            scoreLatency);
    score.observe(
        playbackIdentity,
        aligned,
        reading.pitch.frequencyHz,
        reading.pitch.confidence,
        reading.pitch.rms);
  }

  private ScoreResultTier finishScore(boolean applausePlayed) {
    if (!scoringEnabled || current == null || playbackIdentity == null) return null;
    if (score != null) observeMicrophone();
    MelodyScoreSession.Completion completed =
        score == null ? null : score.finish(playbackIdentity);
    MelodyScoreSession.Estimate estimate =
        completed == null ? MelodyScoreSession.Estimate.noSinging() : completed.estimate;
    lastScore = new CompletedScore(playbackIdentity, current.title, singer, estimate);
    if (scoreSink != null) {
      ph.kanta.reborn.score.ScoreSink.CompletedScore sinkScore =
          new ph.kanta.reborn.score.ScoreSink.CompletedScore(
              lastScore.playbackIdentity, lastScore.title, lastScore.singer, lastScore.estimate,
              applausePlayed);
      scoreSink.onScoreCompleted(sinkScore);
    }
    return ScoreResultTier.fromScore(ScoreResultTier.present(estimate.overall));
  }

  void setMicrophoneNotice(String notice) {
    microphoneNotice = notice;
    if (notice != null) message = notice;
  }

  void setMonitorNotice(String notice) {
    monitorNotice = notice;
    if (notice != null) message = notice;
  }

  /**
   * Publishes the key-transposed melody note the live tuner should lock to. Runs on the session
   * tick (main thread) so the monitor's audio loop reads a volatile note instead of querying
   * playback position from the audio thread.
   */
  private void publishTuneTarget() {
    if (!playing || !monitor.autoTunePreset().enabled()) {
      monitor.tuneTarget(-1);
      return;
    }
    MelodyLanes lanes = currentLanes;
    DuetTag.Focus focus = duetFocus();
    DuetTag.SingerRole role =
        focus == DuetTag.Focus.S1_FOCUS ? DuetTag.SingerRole.S1
            : focus == DuetTag.Focus.S2_FOCUS ? DuetTag.SingerRole.S2
                : DuetTag.SingerRole.BOTH;
    int note = lanes == null ? -1 : lanes.noteAt(role, position());
    monitor.tuneTarget(note < 0 ? -1 : Math.max(0, Math.min(127, note + pitch)));
  }

  /** Selects a KTV vocal preset; OFF bypasses. Enabling needs a verified monitor route. */
  void autoTunePreset(KtvAutoTunePreset preset) {
    if (monitor.autoTune(preset)) publish();
  }

  KtvAutoTunePreset autoTunePreset() {
    return monitor.autoTunePreset();
  }

  void autoTuneStrength(float value) {
    monitor.autoTuneStrength(value);
  }

  float autoTuneStrength() {
    return monitor.autoTuneStrength();
  }

  /**
   * Arms or closes the optional vocal clip. Armed means: record from the first real audio block
   * while the monitor is live. Closing keeps what was captured so the user can still save it.
   */
  void setVocalSaveEnabled(boolean enabled) {
    if (enabled) vocalCapture.arm();
    else vocalCapture.end();
    publish();
  }

  boolean vocalSaveArmed() {
    int state = vocalCapture.state();
    return state == ph.kanta.reborn.core.VocalCapture.ARMED
        || state == ph.kanta.reborn.core.VocalCapture.RECORDING;
  }

  int vocalCaptureState() {
    return vocalCapture.state();
  }

  /**
   * Writes the closed clip to app-private storage as a shareable ZIP (raw + tuned + note) and
   * reports the file. Runs on the IO worker; the consumer runs on the main thread. A capture
   * that never closed, or one with no audible singing, reports a null file.
   */
  void saveVocalCapture(java.util.function.Consumer<java.io.File> completed) {
    io.execute(
        () -> {
          final File[] result = new File[1];
          try {
            // The audio loop stops feeding within one block of end(); two blocks is a safe
            // read barrier before the worker touches the buffers.
            Thread.sleep(60);
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
          }
          try {
            File directory =
                new File(context.getFilesDir(), "vocals/" + System.currentTimeMillis());
            if (vocalCapture.save(directory) != null) result[0] = vocalCapture.exportZip(directory);
          } catch (java.io.IOException | RuntimeException unavailable) {
            result[0] = null;
          }
          main.post(() -> {
            if (completed != null) completed.accept(result[0]);
            publish();
          });
        });
  }

  /** Removes every saved vocal clip from app-private storage. */
  void deleteSavedVocals() {
    io.execute(
        () -> {
          File directory = new File(context.getFilesDir(), "vocals");
          File[] files = directory.listFiles();
          if (files != null)
            for (File child : files) {
              File[] nested = child.listFiles();
              if (nested != null)
                for (File leaf : nested)
                  if (!leaf.delete()) leaf.deleteOnExit();
              if (!child.delete()) child.deleteOnExit();
            }
          main.post(this::publish);
        });
  }

  void microphoneParameters(int gain, int gate) {
    microphone.parameters(gain, gate);
    options.edit().putInt("micInputGainDb", microphone.gainDb())
        .putInt("micInputGateDb", microphone.gateDb()).apply();
    publish();
  }

  void selectMicrophone(AudioDeviceInfo device) {
    if (!foreground) return;
    // Hardware changes retire monitoring/correction and require a fresh explicit input start.
    stopMicrophone();
    if (!microphone.selectInput(device))
      setMicrophoneNotice("That microphone is no longer connected. Choose an input again.");
    else setMicrophoneNotice("Input selected. Turn on the microphone when ready.");
    resetScore();
    publish();
  }

  void startMicrophone() {
    if (!foreground
        || context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
    // Audio focus is for audible output. Android governs input sharing via AudioRecord.
    setMicrophoneNotice(null);
    microphone.start();
  }

  void startMonitor(AudioDeviceInfo output) {
    if (!foreground || !microphone.capturing()) {
      setMonitorNotice("Turn on the microphone before starting voice playback.");
      publish();
      return;
    }
    if (MicrophoneMonitor.communication(output) && !allowsBluetoothMonitoring()) {
      setMonitorNotice("Bluetooth voice playback is only available between songs. Use wired or "
          + "USB headphones during songs.");
      publish();
      return;
    }
    if (monitor.enabled()) return;
    if (!MicrophoneMonitor.supported(output)) {
      setMonitorNotice("Choose wired or USB headphones or a supported Bluetooth headset.");
      publish();
      return;
    }
    if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
      setMonitorNotice("Audio is busy. Try your headphones again when other audio stops.");
      publish();
      return;
    }
    setMonitorNotice(null);
    if (!monitor.start(output)) {
      setMonitorNotice("Your headphones are no longer available. Reconnect them and choose the "
          + "output again.");
      publish();
    }
  }

  private void interruptMonitor(String notice) {
    if (!monitor.enabled()) return;
    monitor.stop();
    setMonitorNotice(notice);
  }

  boolean allowsBluetoothMonitoring() {
    return !loading && current == null;
  }

  void stopMonitor() {
    setMonitorNotice(null);
    monitor.stop();
    publish();
  }

  void stopMicrophone() {
    setMicrophoneNotice(null);
    setMonitorNotice(null);
    monitor.stop();
    microphone.stop();
    if (current == null && !loopEnabled) audio.abandonAudioFocusRequest(focus);
    publish();
  }

  void hostVisible(boolean visible) {
    scoreWaitingForControls = true;
    scoreFrameFloor = SystemClock.elapsedRealtime();
    if (!visible && foreground) {
      loopEnabledBeforeHidden = loopEnabled;
      hostLoopStateSaved = true;
    }
    foreground = visible;
    if (!visible) {
      visualShuffle.invalidate();
      cancelAutoAdvance();
      cancelScheduledMelodyCountdown();
      cancelCountdown();
      ++lyricLookupGeneration;
      companion.stop();
      browserCompanion.stop();
      monitor.stop();
      microphone.stop();
      stopScorePresetSound();
      party.stopAll();
      loopEnabled = false;
    } else if (hostLoopStateSaved) {
      loopEnabled = loopEnabledBeforeHidden;
      hostLoopStateSaved = false;
    }
    if (visible) {
      if (current == null && !loading) applyStageShuffleBoundary(false);
      prepareStageShuffle();
    }
    updateIntermission();
  }

  private void playTransitionChime() {
    if (settings.getInterludeChime()) party.trigger(PartySounds.DING);
  }

  private void updateIntermission() {
    Song selected =
        songs.stream()
            .filter(song -> song.id.equals(loopSongId) && isAudio(song))
            .findFirst()
            .orElse(null);
    boolean allowed =
        foreground
            && !stageBrowserActive
            && loopEnabled
            && !auxiliaryInterrupted
            && current == null
            && !loading
            && countingEntry == null
            // The loop must never share audio time with song playback, including the
            // startReady-to-started window before current/playing are set: the microphone
            // would pick the loop off the speaker and score it against the vocals.
            && pending == null
            && player == null
            && !scoreAudioPlaying()
            && settings.getInterludeBgm();
    if (allowed && audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
      allowed = false;
    if (selected != null && repository != null) {
      File customFile = new File(repository.media, selected.fileName);
      party.loop(customFile, allowed); // custom intermission track loops
    } else {
      party.welcome(bundledInterludeFile, allowed);
    }
  }

  /** Clears the selected loop track without replaying an already played welcome. */
  void useBundledInterlude() {
    loopSongId = "";
    options.edit().remove("loopSong").apply();
    publish();
  }

  void chooseIntermission(Song song) {
    if (!isAudio(song) || song.id.equals(removingSong) || !songs.contains(song)) return;
    loopSongId = song.id;
    options.edit().putString("loopSong", loopSongId).apply();
    publish();
  }

  void toggleIntermission() {
    auxiliaryInterrupted = false;
    loopEnabled = !loopEnabled;
    publish();
  }

  void triggerPad(int slot) {
    if (!foreground || audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
      return;
    auxiliaryInterrupted = false;
    if (!party.trigger(slot)) {
      message = "This party pad is still loading or unavailable.";
      publish();
    }
  }

  void stopParty() {
    loopEnabled = false;
    stopScorePresetSound();
    party.stopAll();
    publish();
  }

  /** Downloads a built-in scenic clip. Returns true if the download was started. */
  public boolean downloadScenic(String clipId, Runnable finished) {
    if (bgvLibrary == null) return false;
    ScenicClip clip = ScenicCatalog.byId(clipId);
    if (clip == null) return false;
    return bgvLibrary.download(clip, (id, ok, status) -> main.post(() -> {
      publish();
      finished.run();
    }));
  }

  /** Deletes a previously downloaded clip from the library. */
  public boolean deleteScenic(String clipId) {
    return bgvLibrary != null && bgvLibrary.delete(clipId);
  }

  /** Returns the current download status line, or empty when the library is unavailable. */
  boolean scenicDownloadInProgress() {
    return bgvLibrary != null && bgvLibrary.busy();
  }

  public String scenicDownloadStatus() {
    return bgvLibrary == null ? "" : bgvLibrary.progressLine();
  }

  /** Returns the downloaded scenic clip entries for the library UI, oldest library first. */
  public synchronized List<BgvLibrary.Entry> scenicEntries() {
    return bgvLibrary == null ? Collections.emptyList() : bgvLibrary.entries();
  }

  /** Whether the scenic video library is available on this device. */
  public boolean scenicLibraryAvailable() {
    return bgvLibrary != null;
  }

  /**
   * Plays one party effect slot for a stage cue such as the score reveal.
   *
   * <p>The stage owns presentation but not audio, so it asks the single audio owner instead of
   * reaching for the pads itself. A negative slot is ignored, and an unavailable pad is silent
   * rather than an error: a missing cue must never block the score card.
   */
  public void playEffectCue(int slot) {
    if (slot < 0 || slot >= PartySounds.TITLES.size()) return;
    triggerPad(slot);
  }

  /** Whether a custom tier sound is configured, so bundled celebration can be suppressed. */
  public boolean hasScorePresetSound(ph.kanta.reborn.core.score.ScoreResultTier tier) {
    return tier != null && !settings.getScorePresetSound(tier.name()).isEmpty();
  }

  /** Asset file name per result band, indexed by {@link #scoreTrackIndex}. */
  private static final String[] TIER_TRACK_ASSETS = {
      "score-100.mp3", "score-90.mp3", "score-80.mp3", "score-65.mp3", "score-50.mp3"
  };

  private static int scoreTrackIndex(ph.kanta.reborn.core.score.ScoreResultTier tier) {
    switch (tier) {
      case EXCELLENT_SINGER: return 0;
      case GREAT_SINGER: return 1;
      case GOOD_SINGER: return 2;
      case RISING_STAR: return 3;
      case KEEP_PRACTICING: return 4;
      default: return -1;
    }
  }

  /**
   * Plays the owner-supplied track for the finished score's band. When it starts, the score
   * audio owns the boundary: the interlude BGM stays silent and auto-advance waits for it.
   */
  public boolean playTierSound(ph.kanta.reborn.core.score.ScoreResultTier tier) {
    int index = scoreTrackIndex(tier);
    if (index < 0 || !party.playScoreTrack(index)) return false;
    int durationMs = party.scoreTrackDurationMs(index);
    if (durationMs > 0) {
      holdScoreAudio(durationMs);
      celebrationEndsAt = SystemClock.elapsedRealtime() + durationMs;
    }
    return true;
  }

  /**
   * Copies a bundled asset into the party cache unless an equal-length copy is already there.
   * The reveal videos are the largest party assets, so startups never re-write them
   * needlessly; a wiped or stale copy is refreshed on the next launch.
   */
  private void copyAssetUnlessCurrent(String assetPath, File destination) throws IOException {
    try (android.content.res.AssetFileDescriptor afd = context.getAssets().openFd(assetPath)) {
      long assetLength = afd.getLength();
      if (destination.isFile() && destination.length() == assetLength) return;
      try (FileOutputStream output = new FileOutputStream(destination)) {
        InputStream input = new FileInputStream(afd.getFileDescriptor());
        byte[] buffer = new byte[65536];
        long remaining = assetLength;
        int count;
        while (remaining > 0
            && (count =
                    input.read(buffer, 0, (int) Math.min(buffer.length, remaining)))
                != -1) {
          output.write(buffer, 0, count);
        }
      }
    }
  }

  /** The cached reveal video for a result band, or null when the band has no video yet. */
  public File scoreVideoFor(ScoreResultTier tier) {
    int index = scoreTrackIndex(tier);
    return index >= 0 && index < scoreVideos.length ? scoreVideos[index] : null;
  }

  /** Probed reveal-video duration in ms for a band; 0 when the band has no video. */
  public int scoreVideoDurationMs(ScoreResultTier tier) {
    int index = scoreTrackIndex(tier);
    return index >= 0 && index < scoreVideoDurations.length ? scoreVideoDurations[index] : 0;
  }

  /** A bounded duration probe used on the copy thread; 0 when unreadable. */
  private static int probeDurationMs(File file) {
    android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
    String value = null;
    try {
      retriever.setDataSource(file.getAbsolutePath());
      value = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
    } catch (Exception ignored) {
    } finally {
      try {
        retriever.release();
      } catch (Exception ignored) {
      }
    }
    if (value == null) return 0;
    try {
      return (int) Long.parseLong(value);
    } catch (NumberFormatException unreadable) {
      return 0;
    }
  }

  /** Plays a user score-tier sound, returning false so the built-in cue can be used. */
  public boolean playScorePresetSound(ph.kanta.reborn.core.score.ScoreResultTier tier) {
    if (tier == null) return false;
    String raw = settings.getScorePresetSound(tier.name());
    if (raw == null || raw.isEmpty()) return false;
    try {
      if (scorePresetPlayer != null) scorePresetPlayer.release();
      scorePresetPlayer = android.media.MediaPlayer.create(context, android.net.Uri.parse(raw));
      if (scorePresetPlayer == null) return false;
      scorePresetPlayer.setOnCompletionListener(player -> { player.release(); if (scorePresetPlayer == player) scorePresetPlayer = null; });
      int duration = scorePresetPlayer.getDuration();
      scorePresetPlayer.start();
      long heldMs = duration > 0 ? Math.min(duration, CELEBRATION_HOLD_MS) : 3_000L;
      holdScoreAudio(heldMs);
      celebrationEndsAt = SystemClock.elapsedRealtime() + heldMs;
      return true;
    } catch (RuntimeException failure) { if (scorePresetPlayer != null) scorePresetPlayer.release(); scorePresetPlayer = null; return false; }
  }

  private void stopScorePresetSound() {
    main.removeCallbacks(resumeInterlude);
    scoreAudioUntil = -1;
    if (scorePresetPlayer != null) {
      scorePresetPlayer.stop();
      scorePresetPlayer.release();
      scorePresetPlayer = null;
    }
  }

  void partyVolumes(float sfx, float intermission) {
    party.volumes(sfx, intermission);
    options
        .edit()
        .putFloat("sfxVolume", party.sfxVolume)
        .putFloat("loopVolume", party.loopVolume)
        .apply();
  }

  void lyricSize(float scale) {
    if (!Float.isFinite(scale)) return;
    lyricScale = Math.max(.2f, Math.min(2f, scale));
    options.edit().putFloat("lyricScale", lyricScale).apply();
    publish();
  }

  public synchronized float lyricSizeScale() { return lyricScale; }

  void assignPad(int slot, Song song) {
    if (assigningPad || !isAudio(song) || slot < 0 || slot >= 8
        || song.id.equals(removingSong) || !songs.contains(song)) return;
    assigningPad = true;
    validatePad(slot, song, true);
  }

  private void validatePad(int slot, Song song, boolean persist) {
    long token = ++padGeneration[slot];
    io.execute(
        () -> {
          File file = new File(repository.media, song.fileName);
          boolean valid = false;
          try {
            if (file.length() <= 0 || file.length() > 8 * 1024 * 1024) throw new IOException();
            MediaMetadataRetriever metadata = new MediaMetadataRetriever();
            try {
              metadata.setDataSource(file.getAbsolutePath());
              long duration =
                  Long.parseLong(
                      metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
              MediaExtractor extractor = new MediaExtractor();
              try {
                extractor.setDataSource(file.getAbsolutePath());
                if (extractor.getTrackCount() > 64) throw new IOException();
                for (int track = 0; track < extractor.getTrackCount(); track++) {
                  MediaFormat format = extractor.getTrackFormat(track);
                  String mime = format.getString(MediaFormat.KEY_MIME);
                  if (mime == null || !mime.startsWith("audio/")) continue;
                  valid =
                      ShortClipBounds.accepts(
                          duration,
                          format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                          format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                  break;
                }
              } finally {
                extractor.release();
              }
            } finally {
              metadata.release();
            }
          } catch (Exception ignored) {
            valid = false;
          }
          final boolean accepted = valid;
          main.post(
              () -> {
                if (token != padGeneration[slot]) return;
                if (!accepted) {
                  if (persist) {
                    assigningPad = false;
                    message =
                        "Use a shorter mono or stereo MP3/WAV clip (at most 8 MB / 30 seconds).";
                    publish();
                  }
                  return;
                }
                party.assign(
                    slot,
                    file,
                    success -> {
                      if (persist) {
                        assigningPad = false;
                        if (success) {
                          customPads[slot] = song.id;
                          options.edit().putString("pad." + slot, song.id).apply();
                          message = "Party clip assigned.";
                        } else
                          message =
                              "This clip could not be decoded. Your previous pad is retained.";
                        publish();
                      }
                    });
              });
        });
  }

  void resetPad(int slot) {
    if (assigningPad || slot < 0 || slot >= 8) return;
    padGeneration[slot]++;
    party.reset(slot);
    customPads[slot] = "";
    options.edit().remove("pad." + slot).apply();
    publish();
  }

  void reserve(Song song, String singer) {
    if (!ready || switchingSource || song.id.equals(removingSong) || !songs.contains(song)) return;
    try {
      queue.reserve(UUID.randomUUID(), song, singer);
      message = "Reserved " + song.title;
      saveQueue();
      publish();
    } catch (Exception e) {
      message = "Up Next is full";
      publish();
    }
  }

  void remove(UUID id) {
    queue.remove(id);
    saveQueue();
    publish();
  }

  void move(UUID id, int destination) {
    queue.move(id, destination);
    saveQueue();
    publish();
  }

  public void saveQueue() {
    if (repository == null) return;
    List<ReservationQueue.Entry> saved = queue.snapshot();
    io.execute(
        () -> {
          try {
            repository.saveQueue(saved);
          } catch (Exception e) {
            main.post(
                () -> {
                  message = "The queue could not be saved. It remains available for this session.";
                  publish();
                });
          }
        });
  }

  void next() {
    if (stageBrowserActive) return;
    cancelAutoAdvance();
    if (loading || !ready) {
      diagnostics.record("Next ignored: loading=" + loading + " ready=" + ready, null);
      return;
    }
    if (removingSong != null || removingBank) {
      advanceAfterRemoval = true;
      return;
    }
    ReservationQueue.Entry entry = queue.peek();
    if (entry == null) {
      message = "Reserve a song first";
      publish();
      return;
    }
    startLocal(entry, true);
  }

  void playSearchResult(Song song, String singer) {
    if (stageBrowserActive) return;
    if (loading || !ready || !foreground || removingSong != null || removingBank
        || !songs.contains(song)) return;
    startLocal(new ReservationQueue.Entry(UUID.randomUUID(), song, singer), false);
  }

  /**
   * Frees the outgoing song before the successor's SoundFont bank is opened.
   *
   * <p>The vendored engine reads a SoundFont's whole sample chunk into one allocation when the
   * bank opens, so opening the successor while the outgoing bank is still resident holds two
   * sample banks at once — the OS then kills the app on multi-gigabyte banks (verified on a
   * Sony SO-51A, Android 12, ~4.2 GB bank; a ~1 GB bank survives). Releasing here keeps one bank
   * resident. The audible successor still starts exactly where its countdown/first cue says:
   * nothing below schedules an earlier start, it only frees memory sooner.
   *
   * @return the released backend (the caller waits off the main thread for its native free), or
   *     null when nothing was playing.
   */
  private PlaybackBackend releaseForHandoff() {
    PlaybackBackend outgoing = player;
    if (outgoing == null && current == null) return null;
    releaseCurrent();
    // Nothing is audible for the handoff window, so the stage must not keep showing the outgoing
    // song at position zero; an empty stage plus the "Opening ..." message is the truthful state.
    // Score audio (celebration tier sound) is untouched: it is party-owned and gated by
    // scoreAudioUntil, so it still runs to natural completion across this boundary.
    current = null;
    lyrics = Collections.emptyList();
    return outgoing;
  }

  private void prepare(ReservationQueue.Entry entry, boolean queued, int countdownSeconds) {
    loading = true;
    long token = ++generation;
    // Claim the outgoing bank before this handoff allocates the successor's: the release is
    // queued on the outgoing worker, so the memory peak stays at one bank instead of two.
    final PlaybackBackend outgoing = releaseForHandoff();
    message = "Opening " + entry.song.title;
    publish();
    SoundFontSource selectedBank = selectedSoundFont;
    preparation.execute(
        () -> {
          // The release above runs on the outgoing worker; wait for the native free here, on a
          // preparation thread, so the successor's bank is never opened on top of it. Bounded:
          // a wedged outgoing worker records a breadcrumb and the handoff continues.
          if (outgoing != null && !outgoing.awaitRelease(HANDOFF_RELEASE_TIMEOUT_MS))
            diagnostics.record("Handoff release timed out", null);
          try {
            File file = new File(repository.media, entry.song.fileName);
            MidiLyrics.Document midi =
                entry.song.fileName.endsWith(".mid")
                    ? MidiLyrics.decode(file)
                    : null;
            MelodyTarget melody = MelodyTarget.extract(midi);
            MelodyTarget guideMelody = MelodyTarget.extractGuide(midi);
            MelodyLanes lanes = MelodyLanes.extract(midi);
            boolean keyPresent = midi != null && midi.keyPresent;
            int keySharpsFlats = keyPresent ? midi.keySharpsFlats : 0;
            boolean keyMinor = keyPresent && midi.keyMinor;
            SoundFontSource bank = selectedBank;
            List<MidiLyrics.Cue> cues = midi == null ? Collections.emptyList() : midi.cues;
            long melodyStart = cues.isEmpty() ? 0 : cues.get(0).milliseconds;
            main.post(
                () -> {
                  if (token != generation) return;
                  // The song's identity and timed cues are known the moment the file
                  // decodes: expose them before the countdown runs so the stage can
                  // preload the dim first line while the count runs (the interlude
                  // keeps its fade). started() re-sets both when audio actually lands.
                  current = entry.song;
                  lyrics = cues;
                  publish();
                  PlaybackBackend.Callback callbacks =
                      new PlaybackBackend.Callback() {
                        public void ready(PlaybackBackend candidate) {
                          if (token != generation || pending != candidate) {
                            candidate.release();
                            return;
                          }
                          Runnable afterRoute = () -> showReady(candidate);
                          if (!monitor.stopCommunicationForMusic(afterRoute)) afterRoute.run();
                          else {
                            setMonitorNotice("Bluetooth voice playback stopped so the song can play.");
                            publish();
                          }
                        }

                        private boolean stillPending(PlaybackBackend candidate) {
                          if (token != generation || pending != candidate) return false;
                          if (foreground && !stageBrowserActive && (!queued || queue.peek() == entry)) return true;
                          discardPendingStart();
                          publish();
                          return false;
                        }

                        private void showReady(PlaybackBackend candidate) {
                          if (!stillPending(candidate)) return;
                          MelodyStartPlan.Schedule startPlan =
                              MelodyStartPlan.at(melodyStart, countdownSeconds,
                                  SystemClock.elapsedRealtime());
                          if (countdownSeconds <= 0 || countdownHost == null) {
                            startReady(candidate);
                            return;
                          }
                          if (!startPlan.startAudioImmediately) {
                            // Unknown melody (non-MIDI or no cues): legacy behavior counts
                            // first and starts the audio when the count ends.
                            playTransitionChime();
                          Runnable dismiss = countdownHost.show(countdownSeconds, !cues.isEmpty(),
                                () -> startReady(candidate));
                            countdownEndsAt = SystemClock.elapsedRealtime()
                                + countdownSeconds * 1000L;
                            countdownTotalMs = countdownSeconds * 1000L;
                            if (token == generation && pending == candidate)
                              cancelCountdownView = dismiss;
                            else dismiss.run();
                            return;
                          }
                          // A known intro plays immediately; GO must land on the first sung cue.
                          startReady(candidate);
                          if (startPlan.showCountdown) {
                            long delay =
                                Math.max(
                                    0,
                                    startPlan.countdownAtMillis - SystemClock.elapsedRealtime());
                            long startToken = token;
                            scheduledMelodyCountdown =
                                () -> {
                                  scheduledMelodyCountdown = null;
                                  if (startToken != generation || !foreground
                                      || (player != candidate && pending != candidate)) return;
                                  playTransitionChime();
                                  Runnable showDismiss = countdownHost.show(countdownSeconds, !cues.isEmpty(),
                                      () -> {});
                                  countdownEndsAt = SystemClock.elapsedRealtime()
                                      + countdownSeconds * 1000L;
                                  countdownTotalMs = countdownSeconds * 1000L;
                                  if (startToken == generation) cancelCountdownView = showDismiss;
                                  else showDismiss.run();
                                };
                            main.removeCallbacks(scheduledMelodyCountdown);
                            main.postDelayed(scheduledMelodyCountdown, delay);
                          }
                        }

                        private void startReady(PlaybackBackend candidate) {
                          countdownEndsAt = -1;
                          countdownTotalMs = 0;
                          if (!stillPending(candidate)) return;
                          if (audio.requestAudioFocus(focus)
                              != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                            discardPendingStart();
                            message = "Audio is busy. Try Play again.";
                            publish();
                            return;
                          }
                          pendingHasFocus = true;
                          try {
                            float applyTempo = tempo;
                            int applyPitch = pitch;
                            if (settings.hasSongOverride(entry.song.id)) {
                              applyTempo = settings.getSongTempo(entry.song.id, tempo);
                              applyPitch = settings.getSongPitch(entry.song.id, pitch);
                            }
                            candidate.controls(volume, applyTempo, applyPitch);
                            applyStoredEffects(candidate);
                            candidate.start();
                            scheduleEqualizerRetry(candidate);
                          } catch (Exception e) {
                            failed(candidate);
                          }
                        }

                        public void started(PlaybackBackend candidate) {
                          if (player == candidate) {
                            if (!resuming || !foreground) return;
                            resuming = false;
                            scoreWaitingForControls = true;
                            scoreFrameFloor = SystemClock.elapsedRealtime();
                            playing = true;
                            publish();
                            return;
                          }
                          if (!stillPending(candidate)) return;
                          // The successor session already owns the equalizer (startReady
                          // attached it), so releasing the old player must not detach it.
                          releaseCurrent(true);
                          player = candidate;
                          if (!equalizer.isAttached()) scheduleEqualizerRetry(candidate);
                          currentClock = candidate.getClock();
                          pending = null;
                          pendingHasFocus = false;
                          clearCountdown();
                          if (queued) queue.remove(entry.id);
                          current = entry.song;
                          playbackIdentity = entry.id;
                          currentTarget = melody;
                          currentGuideTarget = guideMelody;
                          currentLanes = lanes;
                          currentDuration = midi == null ? 0 : midi.durationMilliseconds;
                          currentMelodyStart = melodyStart;
                          // Pre-song display: the grand title card opens the song,
                          // then the interlude owns the intro until the countdown
                          // begins (countdownLength before the first cue).
                          long t0 = SystemClock.elapsedRealtime();
                          long countdownLenMs = countdownHost != null
                              ? settings.getCountdownLength() * 1000L : 0L;
                          if (!cues.isEmpty() && countdownLenMs > 0 && melodyStart > countdownLenMs) {
                            titleCardStartReal = t0;
                            titleCardEndReal = t0 + Math.min(3000L, melodyStart - countdownLenMs);
                            interludeCutReal = t0 + melodyStart - countdownLenMs;
                          } else {
                            titleCardStartReal = t0;
                            titleCardEndReal = t0 + 3000L;
                            interludeCutReal = -1;
                          }
                          currentKeyPresent = keyPresent;
                          currentKeySharpsFlats = keySharpsFlats;
                          currentKeyMinor = keyMinor;
                          resetScore();
                          singer = entry.singer;
                          lyrics = cues;
                          playing = true;
                          loading = false;
                          applyStageShuffleBoundary(true);
                          message = entry.song.title;
                          maybeAutoSearchLyrics();
                          if (queued) saveQueue();
                          publish();
                        }

                        public void completed(PlaybackBackend completed) {
                          if (player != completed) return;
                          boolean applausePlayed = foreground && !auxiliaryInterrupted
                              && party.customReady(PartySounds.APPLAUSE)
                              && audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                              && party.trigger(PartySounds.APPLAUSE);
                          ScoreResultTier completedTier = finishScore(applausePlayed);
                          played.add(current);
                          if (played.size() > 10000) played.remove(0);
                          releaseCurrent();
                          current = null;
                          applyStageShuffleBoundary(false);
                          lyrics = Collections.emptyList();
                          publish();
                          if (!loading) nextIfReserved(completedTier);
                        }

                        public void failed(PlaybackBackend failed) {
                          String loadError =
                              failed instanceof SoundFontPlayback
                                  ? ((SoundFontPlayback) failed).loadError()
                                  : null;
                          if (loadError != null) {
                            diagnostics.record("Song load failed: " + loadError, null);
                          }
                          if (pending == failed) {
                            discardPendingStart();
                            message =
                                "This song or SoundFont could not be played. The reservation"
                                    + " remains in Up Next.";
                          } else if (player == failed) {
                            releaseCurrent();
                            message = "Playback stopped because the media could not be decoded.";
                          } else {
                            failed.release();
                            return;
                          }
                          publish();
                        }
                      };
                  if (midi != null && bank == null) {
                    // No bank bundled anymore: MIDI playback needs a downloaded bank.
                    clearCountdown();
                    loading = false;
                    message = "No SoundFont selected. Download one from Presets \u2192 "
                        + "SoundFonts, then play again. Your reservation remains in Up Next.";
                    publish();
                    return;
                  }
                  try {
                    PlaybackBackend created =
                        midi == null
                            ? new FileAudioPlayback(file, callbacks)
                            : new SoundFontPlayback(bank, midi, callbacks);
                    pending = created;
                  } catch (Exception | LinkageError e) {
                    clearCountdown();
                    loading = false;
                    diagnostics.record("Prepare song failed", e);
                    message = "Could not prepare this song. Your reservation remains in Up Next.";
                    publish();
                  }
                });
          } catch (Exception e) {
            // Decode/extraction failure on the prepare thread: record it (exception
            // class only, per the diagnostics privacy contract) so a stuck load shows
            // its reason in Recent app events instead of failing silently.
            diagnostics.record("Prepare song decode failed", e);
            main.post(
                () -> {
                  if (token != generation) return;
                  clearCountdown();
                  loading = false;
                  message = "This music file is unreadable or exceeds supported MIDI limits.";
                  publish();
                });
          }
        });
  }

  void setVolume(float value) {
    if (!Float.isFinite(value)) return;
    float adjusted = Math.max(0, Math.min(1, value));
    if (volume == adjusted) return;
    volume = adjusted;
    settings.setMasterVolume(volume);
    try {
      if (player != null) player.controls(volume, effectiveTempo(), effectivePitch());
    } catch (Exception e) {
      message = "Could not apply volume";
    }
  }

  void controls(float volume, float tempo, int pitch) {
    if (!Float.isFinite(volume) || !Float.isFinite(tempo)) return;
    float oldTempo = this.tempo;
    int oldPitch = this.pitch;
    this.volume = Math.min(1, Math.max(0, volume));
    this.tempo = Math.min(2, Math.max(0.5f, tempo));
    this.pitch = Math.min(12, Math.max(-12, pitch));
    if (oldTempo != this.tempo || oldPitch != this.pitch) resetScore();
    // Adjustments made during an active song are remembered for that song.
    if ((oldTempo != this.tempo || oldPitch != this.pitch)
        && current != null && player != null) {
      try {
        settings.setSongOverride(current.id, this.pitch, this.tempo);
      } catch (Exception ignored) {
        // Override persistence is best effort and must never block playback.
      }
    }
    try {
      if (player != null) player.controls(this.volume, this.tempo, this.pitch);
    } catch (Exception e) {
      message = "This audio decoder cannot apply that playback setting.";
    }
    try {
      settings.setMasterVolume(this.volume);
      settings.setTempo(this.tempo);
      settings.setPitch(this.pitch);
    } catch (Exception ignored) {
      // Settings persistence is best effort and must never block playback.
    }
    publish();
  }

  public void setPitch(int pitch) {
    controls(volume, tempo, Math.min(12, Math.max(-12, pitch)));
  }

  public void setTempo(float tempo) {
    controls(volume, Math.min(2, Math.max(0.5f, tempo)), pitch);
  }

  // GS playback effects (FluidSynth-parity TSF). Choices persist across songs
  // and process restarts; modes: 0 = engine defaults, 1 = GS preset, 2 = custom.
  private int reverbEffectMode;
  private int reverbPreset;
  private final float[] reverbCustom = {0.5f, 0.5f, 100f, 0.5f}; // room, damp, width, level
  private int chorusEffectMode;
  private int chorusPreset;
  private final float[] chorusCustom = {2f, 0.5f, 1f, 10f, 0f}; // voices, level, speed, depth, type
  private float reverbPredelay;
  private boolean limiterEnabled;
  private float limiterThresholdDb;

  public synchronized float reverbPredelay() { return reverbPredelay; }
  public synchronized boolean limiterEnabled() { return limiterEnabled; }
  public synchronized float limiterThresholdDb() { return limiterThresholdDb; }

  public synchronized int reverbEffectMode() { return reverbEffectMode; }

  public synchronized int reverbPreset() { return reverbEffectMode == 1 ? reverbPreset : -1; }

  public synchronized float[] reverbCustom() { return reverbCustom.clone(); }

  public synchronized int chorusEffectMode() { return chorusEffectMode; }

  public synchronized int chorusPreset() { return chorusEffectMode == 1 ? chorusPreset : -1; }

  public synchronized float[] chorusCustom() { return chorusCustom.clone(); }

  private int boundedIntOption(String key, int fallback, int min, int max) {
    try {
      int value = options.getInt(key, fallback);
      return Math.max(min, Math.min(max, value));
    } catch (ClassCastException invalid) {
      return fallback;
    }
  }

  private float boundedFloatOption(String key, float fallback, float min, float max) {
    try {
      float value = options.getFloat(key, fallback);
      return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    } catch (ClassCastException invalid) {
      return fallback;
    }
  }

  private void readEffectParameters(String key, float[] target,
      float[] minimums, float[] maximums) {
    String raw;
    try {
      raw = options.getString(key, null);
    } catch (ClassCastException invalid) {
      return;
    }
    if (raw == null) return;
    String[] parts = raw.split(",", -1);
    if (parts.length != target.length) return;
    float[] parsed = new float[target.length];
    try {
      for (int i = 0; i < parsed.length; i++) {
        float value = Float.parseFloat(parts[i]);
        if (!Float.isFinite(value)) return;
        parsed[i] = Math.max(minimums[i], Math.min(maximums[i], value));
      }
      System.arraycopy(parsed, 0, target, 0, target.length);
    } catch (NumberFormatException invalid) {
      // Keep the neutral engine-safe defaults for malformed preference text.
    }
  }

  private void persistEffectState(String key, int mode, int preset, float[] custom) {
    android.content.SharedPreferences.Editor editor = options.edit().putInt(key + ".mode", mode)
        .putInt(key + ".preset", preset);
    StringBuilder values = new StringBuilder();
    for (float value : custom) {
      if (values.length() > 0) values.append(',');
      values.append(value);
    }
    editor.putString(key + ".custom", values.toString()).apply();
  }

  public synchronized void setReverbPreset(int preset) {
    if (preset < -1 || preset > 7) return;
    reverbPreset = Math.max(0, preset);
    reverbEffectMode = preset < 0 ? 0 : 1;
    persistEffectState("soundfont.reverb", reverbEffectMode, reverbPreset, reverbCustom);
    applySoundFontEffects();
    publish();
  }

  public synchronized void setReverbCustom(float room, float damp, float width, float level) {
    reverbCustom[0] = clamp01(room);
    reverbCustom[1] = clamp01(damp);
    reverbCustom[2] = Math.min(100f, Math.max(0f, width));
    reverbCustom[3] = clamp01(level);
    reverbEffectMode = 2;
    persistEffectState("soundfont.reverb", reverbEffectMode, reverbPreset, reverbCustom);
    applySoundFontEffects();
    publish();
  }

  public synchronized void setReverbPredelay(float milliseconds) {
    if (!Float.isFinite(milliseconds)) return;
    reverbPredelay = Math.min(100f, Math.max(0f, milliseconds));
    options.edit().putFloat("soundfont.reverb.predelay", reverbPredelay).apply();
    applySoundFontEffects();
    publish();
  }

  public synchronized void setLimiterEnabled(boolean enabled) {
    limiterEnabled = enabled;
    options.edit().putBoolean("soundfont.limiter.enabled", enabled).apply();
    applySoundFontEffects();
    publish();
  }

  public synchronized void setLimiterThresholdDb(float thresholdDb) {
    if (!Float.isFinite(thresholdDb)) return;
    limiterThresholdDb = Math.min(0f, Math.max(-60f, thresholdDb));
    options.edit().putFloat("soundfont.limiter.thresholdDb", limiterThresholdDb).apply();
    applySoundFontEffects();
    publish();
  }

  public synchronized void setChorusPreset(int preset) {
    if (preset < -1 || preset > 7) return;
    chorusPreset = Math.max(0, preset);
    chorusEffectMode = preset < 0 ? 0 : 1;
    persistEffectState("soundfont.chorus", chorusEffectMode, chorusPreset, chorusCustom);
    applySoundFontEffects();
    publish();
  }

  public synchronized void setChorusCustom(int voices, float level, float speed, float depth, int type) {
    chorusCustom[0] = Math.min(8, Math.max(1, voices));
    chorusCustom[1] = clamp01(level);
    chorusCustom[2] = Math.min(10f, Math.max(0.05f, speed));
    chorusCustom[3] = Math.min(50f, Math.max(0f, depth));
    chorusCustom[4] = type == 1 ? 1 : 0;
    chorusEffectMode = 2;
    persistEffectState("soundfont.chorus", chorusEffectMode, chorusPreset, chorusCustom);
    applySoundFontEffects();
    publish();
  }

  private static float clamp01(float v) {
    return Float.isFinite(v) ? Math.min(1f, Math.max(0f, v)) : 0f;
  }

  /** Applies the stored effect state to the active MIDI playback, if any. */
  private void applySoundFontEffects() {
    PlaybackBackend p = player;
    if (p instanceof SoundFontPlayback) {
      ((SoundFontPlayback) p).effects(
          reverbEffectMode, reverbPreset, reverbCustom.clone(),
          chorusEffectMode, chorusPreset, chorusCustom.clone(),
          reverbPredelay, limiterEnabled, limiterThresholdDb);
    }
  }

  /** Applies the stored effect state to a freshly prepared MIDI playback. */
  void applyStoredEffects(PlaybackBackend candidate) {
    if (candidate instanceof SoundFontPlayback) {
      synchronized (this) {
        ((SoundFontPlayback) candidate).effects(
            reverbEffectMode, reverbPreset, reverbCustom.clone(),
            chorusEffectMode, chorusPreset, chorusCustom.clone(),
            reverbPredelay, limiterEnabled, limiterThresholdDb);
      }
    }
  }

  PlaybackSettingsBackup snapshotPlaybackSettings() {
    return new PlaybackSettingsBackup(volume, tempo, pitch);
  }

  boolean canRestorePlaybackSettings() {
    return !playing && !loading && !resuming && current == null && player == null
        && pending == null && countingEntry == null;
  }

  /** Main-thread only; never calls controls(), which can write per-song overrides. */
  boolean restorePlaybackSettings(PlaybackSettingsBackup backup) {
    if (!foreground || !canRestorePlaybackSettings()) return false;
    settings.restorePlaybackDefaults(backup);
    volume = backup.volume;
    tempo = backup.tempo;
    pitch = backup.pitch;
    publish();
    return true;
  }

  private void nextIfReserved(ScoreResultTier tier) {
    if (stageBrowserActive) return;
    ReservationQueue.Entry entry = queue.peek();
    if (entry == null) {
      message = "Set finished. Save your played songs as Favorites in the Imports tab.";
      if (!microphone.enabled()) audio.abandonAudioFocusRequest(focus);
      publish();
      return;
    }
    long celebrationEnds = celebrationEndsAt; // captured before cancelAutoAdvance() clears it
    cancelAutoAdvance();
    autoAdvanceEntryId = entry.id;
    long reveal = tier == null ? 0L : ScoreRevealPlan.totalMillis(tier);
    int timerSeconds = settings.getInterludeTimerSeconds();
    // The score song owns the boundary: hold auto-advance until its full length has played.
    long celebrationHold =
        celebrationEnds > 0 ? celebrationEnds - SystemClock.elapsedRealtime() + 250L : 0L;
    if (timerSeconds > 0) {
      // Interlude timer: the reserved song starts after a visible stage countdown
      // (the stage HUD bar); the brief grace keeps the count clear of the score reveal.
      long delay = Math.max(reveal + 500L + timerSeconds * 1000L, celebrationHold);
      interludeTimerEndsAt = SystemClock.elapsedRealtime() + delay;
      autoAdvance =
          () -> {
            autoAdvance = null;
            autoAdvanceEntryId = null;
            interludeTimerEndsAt = -1;
            if (!foreground || loading || current != null || queue.peek() != entry) return;
            next(); // The manual path, including prepare(), countdown, lyrics and scoring.
          };
      main.postDelayed(autoAdvance, delay);
      publish();
    } else {
      int countdownSeconds = timerSeconds > 0 ? timerSeconds : 3;
      long delay = Math.max(tier == null ? countdownSeconds * 1000L : reveal + 5000L,
          celebrationHold);
      // Keep the legacy wait, but expose its clock to the Stage HUD as well.
      interludeTimerEndsAt = SystemClock.elapsedRealtime() + delay;
      autoAdvance =
          () -> {
            autoAdvance = null;
            autoAdvanceEntryId = null;
            interludeTimerEndsAt = -1;
            if (!foreground || loading || current != null || queue.peek() != entry) return;
            next(); // The manual path, including prepare(), countdown, lyrics and scoring.
          };
      main.postDelayed(autoAdvance, delay);
    }
  }

  /** The music-session equalizer owner; UI reads bands from here. */
  public MusicEqualizer equalizer() {
    return equalizer;
  }

  /** Tempo the active song actually plays at (per-song override wins). */
  public float effectiveTempo() {
    return current != null && settings.hasSongOverride(current.id)
        ? settings.getSongTempo(current.id, tempo)
        : tempo;
  }

  /** Pitch shift the active song actually plays at (per-song override wins). */
  public int effectivePitch() {
    return current != null && settings.hasSongOverride(current.id)
        ? settings.getSongPitch(current.id, pitch)
        : pitch;
  }

  /** Offset of the first sung cue of the current song, 0 when unknown or nothing plays. */
  public long melodyStartMillis() {
    return current != null ? currentMelodyStart : 0;
  }

  boolean currentSongHasOverride() {
    return current != null && settings.hasSongOverride(current.id);
  }

  /** Forgets the active song override and re-applies the app-wide defaults. */
  void clearCurrentSongOverride() {
    if (current == null) return;
    settings.clearSongOverride(current.id);
    if (player != null) {
      try {
        player.controls(volume, tempo, pitch);
      } catch (Exception ignored) {
      }
    }
    message = "Per-song key/tempo reset to your defaults.";
    publish();
  }

  void seekTo(long milliseconds) {
    if (stageBrowserActive) return;
    if (player != null) player.seekTo(milliseconds);
  }

  /** Restarts the current song from the top (transport Previous). */
  void restartCurrent() {
    if (stageBrowserActive) return;
    cancelAutoAdvance();
    if (player == null || current == null) return;
    seekTo(0);
    if (!playing && !loading) toggle();
    else publish();
  }

  void toggle() {
    if (stageBrowserActive) return;
    cancelAutoAdvance();
    if (!foreground || loading || countingEntry != null) {
      diagnostics.record("Play ignored: foreground=" + foreground
          + " loading=" + loading + " counting=" + (countingEntry != null), null);
      return;
    }
    if (player == null) {
      next();
      return;
    }
    if (playing || resuming) pause();
    else if (audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
      try {
        resuming = true;
        publish();
        player.start();
      } catch (IllegalStateException e) {
        resuming = false;
        message = "Please choose Next to reopen this song";
        publish();
      }
    }
  }

  void pause() {
    cancelAutoAdvance();
    cancelScheduledMelodyCountdown();
    scoreWaitingForControls = true;
    scoreFrameFloor = SystemClock.elapsedRealtime();
    if (loading || pending != null) {
      discardPendingStart(); // Also retire work still parsing on IO.
      publish();
    }
    if (player != null && (playing || resuming)) {
      resuming = false;
      try {
        player.pause();
      } catch (IllegalStateException ignored) {
      }
      playing = false;
      publish();
    }
  }

  private void maybeAutoSearchLyrics() {
    if (!settings.getAutoLyrics() || !foreground || current == null || playbackIdentity == null
        || lyrics.isEmpty() || currentDuration <= 0) return;
    long now = SystemClock.elapsedRealtime();
    if (autoLyricSearchBusy || now < autoLyricSearchAt) return;
    autoLyricSearchBusy = true;
    autoLyricSearchAt = now + 8000;
    long request = ++lyricLookupGeneration;
    String title = current.title;
    String artist = current.artist;
    if (title.isEmpty()) { autoLyricSearchBusy = false; return; }
    ph.kanta.reborn.lyrics.LrclibClient client = new ph.kanta.reborn.lyrics.LrclibClient(context);
    java.util.List<MidiLyrics.Cue> cached = client.getCached(title, artist, currentDuration);
    if (cached != null && !cached.isEmpty()) {
      autoLyricSearchBusy = false;
      lyrics = cached;
      message = "Loaded lyrics from local cache."; publish();
      return;
    }
    message = "Searching LRCLIB…"; publish();
    lyricWorker.execute(() -> {
      java.util.List<ph.kanta.reborn.lyrics.LrclibClient.Result> results = Collections.emptyList();
      String error = null;
      try { results = new ph.kanta.reborn.lyrics.LrclibClient(context).search(title, artist); }
      catch (IOException | RuntimeException unavailable) { error = "LRCLIB unavailable"; }
      final java.util.List<ph.kanta.reborn.lyrics.LrclibClient.Result> found = results;
      final String failure = error;
      main.post(() -> {
        autoLyricSearchBusy = false;
        if (!foreground || request != lyricLookupGeneration || current == null
            || !playbackIdentity.equals(request) || !lyrics.isEmpty()) return;
        if (failure != null || found.isEmpty()) { message = "No lyrics found on LRCLIB."; publish(); return; }
        ph.kanta.reborn.lyrics.LrclibClient.Result best = null;
        for (ph.kanta.reborn.lyrics.LrclibClient.Result r : found) {
          if (r.instrumental || r.timedCues.isEmpty()) continue;
          if (r.duration > 0 && Math.abs(r.duration * 1000 - currentDuration) > 8000) continue;
          if (r.artist.length() > 0 && !r.artist.toLowerCase(java.util.Locale.ROOT).contains(current.artist.toLowerCase(java.util.Locale.ROOT))
              && !current.artist.toLowerCase(java.util.Locale.ROOT).contains(r.artist.toLowerCase(java.util.Locale.ROOT))) continue;
          best = r; break;
        }
        if (best == null) { message = "No confident LRCLIB match."; publish(); return; }
        java.util.List<MidiLyrics.Cue> timed = best.timedCues;
        if (timed.isEmpty()) { message = "No usable lyrics in this version."; publish(); return; }
        lyrics = timed;
        client.cacheIfConfident(best, currentDuration);
        message = "Auto-selected line-timed lyrics from LRCLIB."; publish();
      });
    });
  }

  /** Explicit search only. Does not scan/upload a library or replace embedded lyrics. */
  void searchOnlineLyrics(UUID identity, String title, String artist,
      java.util.function.Consumer<java.util.List<ph.kanta.reborn.lyrics.LrclibClient.Result>> completed) {
    if (!foreground || current == null || identity == null || !identity.equals(playbackIdentity)
        || !lyrics.isEmpty()) return;
    long now = SystemClock.elapsedRealtime();
    if (lyricSearchBusy || now < nextLyricSearchAt) {
      message = "A lyric search is already running, or was just sent. Please wait.";
      publish();
      return;
    }
    lyricSearchBusy = true;
    nextLyricSearchAt = now + 1000;
    long request = ++lyricLookupGeneration;
    message = "Searching LRCLIB…";
    publish();
    lyricWorker.execute(() -> {
      java.util.List<ph.kanta.reborn.lyrics.LrclibClient.Result> results = Collections.emptyList();
      String error = null;
      try { results = new ph.kanta.reborn.lyrics.LrclibClient(context).search(title, artist); }
      catch (IOException | RuntimeException unavailable) {
        error = "Could not fetch lyrics from LRCLIB. Check your connection and try again later.";
      }
      final java.util.List<ph.kanta.reborn.lyrics.LrclibClient.Result> found = results;
      final String failure = error;
      main.post(() -> {
        lyricSearchBusy = false;
        if (!foreground || request != lyricLookupGeneration || !identity.equals(playbackIdentity)) return;
        message = failure != null ? failure : found.isEmpty()
            ? "No matching lyrics found on LRCLIB." : "Choose the correct LRCLIB version.";
        publish();
        completed.accept(failure == null ? found : Collections.emptyList());
      });
    });
  }

  boolean applyOnlineLyrics(UUID identity, long request,
      ph.kanta.reborn.lyrics.LrclibClient.Result result) {
    if (!foreground || request != lyricLookupGeneration || identity == null
        || !identity.equals(playbackIdentity) || !lyrics.isEmpty() || result.instrumental) return false;
    java.util.List<MidiLyrics.Cue> timed = result.timedCues;
    if (timed.isEmpty()) return false;
    lyrics = timed;
    new ph.kanta.reborn.lyrics.LrclibClient(context).cacheIfConfident(result, currentDuration);
    message = "Line-timed lyrics from LRCLIB · cached locally.";
    publish();
    return true;
  }

  void stop() {
    cancelAutoAdvance();
    ++lyricLookupGeneration;
    discardPendingStart();
    releaseCurrent();
    current = null;
    applyStageShuffleBoundary(false);
    lyrics = Collections.emptyList();
    if (!microphone.enabled()) audio.abandonAudioFocusRequest(focus);
    publish();
  }

  void startKantaConnectHost() {
    kantaConnectHost.start();
  }

  void stopKantaConnectHost() {
    kantaConnectHost.stop();
  }

  String handleKantaConnectRequest(String action, String argument, String singer) {
    try {
      switch (action) {
        case "snapshot":
          return snapshotJson();
        case "search":
          return searchJson(argument);
        case "reserve":
          return reserveJson(argument, singer);
        case "cancel":
          return cancelJson(argument);
        case "play":
          return playJson();
        case "pause":
          return pauseJson();
        case "next":
          return nextJson();
        default:
          return smartError("Unknown action: " + action);
      }
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String smartError(String message) {
    try {
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "error");
      response.put("error", message == null ? "" : message);
      return response.toString();
    } catch (Exception nested) {
      return "{}";
    }
  }

  private String smartOk() {
    try {
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "ok");
      return response.toString();
    } catch (Exception e) {
      return "{}";
    }
  }

  private String snapshotJson() {
    try {
      org.json.JSONArray array = new org.json.JSONArray();
      for (ReservationQueue.Entry e : queue.snapshot()) {
        org.json.JSONObject item = new org.json.JSONObject();
        item.put("id", String.valueOf(e.id));
        item.put("title", e.song.title == null ? "" : e.song.title);
        item.put("artist", e.song.artist == null ? "" : e.song.artist);
        item.put("singer", e.singer == null ? "" : e.singer);
        array.put(item);
      }
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "ok");
      response.put("queue", array);
      response.put("current", current == null ? "" : current.title);
      response.put("playing", playing);
      return response.toString();
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String searchJson(String query) {
    try {
      java.util.List<Song> found = new java.util.ArrayList<>();
      for (Song s : songs) {
        if (s.matches(query)) found.add(s);
        if (found.size() >= 50) break;
      }
      org.json.JSONArray array = new org.json.JSONArray();
      for (Song s : found) {
        org.json.JSONObject item = new org.json.JSONObject();
        item.put("id", s.id);
        item.put("title", s.title == null ? "" : s.title);
        item.put("artist", s.artist == null ? "" : s.artist);
        item.put("code", s.code == null ? "" : s.code);
        array.put(item);
      }
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "ok");
      response.put("songs", array);
      return response.toString();
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String reserveJson(String argument, String singer) {
    try {
      for (Song s : songs) {
        if (s.id.equals(argument)) {
          reserve(s, singer);
          org.json.JSONObject response = new org.json.JSONObject();
          response.put("status", "ok");
          response.put("reserved", s.title == null ? "" : s.title);
          return response.toString();
        }
      }
      return smartError("Song not found");
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String cancelJson(String argument) {
    try {
      cancelAutoAdvance();
      queue.remove(java.util.UUID.fromString(argument));
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "ok");
      response.put("cancelled", argument);
      return response.toString();
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String playJson() {
    if (stageBrowserActive) return smartError("Close the stage browser to use local playback.");
    try {
      if (player == null) {
        next();
      } else if (!playing) {
        toggle();
      }
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "ok");
      response.put("playing", playing);
      return response.toString();
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String pauseJson() {
    if (stageBrowserActive) return smartError("Use the website’s playback controls in the stage browser.");
    try {
      pause();
      org.json.JSONObject response = new org.json.JSONObject();
      response.put("status", "ok");
      response.put("playing", playing);
      return response.toString();
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
  }

  private String nextJson() {
    if (stageBrowserActive) return smartError("Close the stage browser to use local playback.");
    try {
      next();
    } catch (Exception e) {
      return smartError(String.valueOf(e.getMessage()));
    }
    return smartOk();
  }

  private void releaseCurrent() {
    releaseCurrent(false);
  }

  /**
   * Releases the current player and returns it, or null when nothing was playing. With
   * {@code keepEqualizer} the equalizer stays bound — the start acknowledgement of a successor
   * song whose session already owns it.
   */
  private PlaybackBackend releaseCurrent(boolean keepEqualizer) {
    resuming = false;
    titleCardStartReal = -1;
    titleCardEndReal = -1;
    interludeCutReal = -1;
    ++scoreRequest;
    if (score != null) score.cancel();
    score = null;
    playbackIdentity = null;
    currentTarget = null;
    currentGuideTarget = null;
    currentLanes = null;
    currentDuration = 0;
    currentKeyPresent = false;
    currentKeySharpsFlats = 0;
    currentKeyMinor = false;
    lastScoreReading = -1;
    currentClock = null;

    cancelEqualizerRetry();
    if (!keepEqualizer) equalizer.detach();
    PlaybackBackend released = player;
    if (player != null) {
      player.release();
      player = null;
    }
    playing = false;
    return released;
  }

  /**
   * Attaches the equalizer to the backend's media session now, and keeps retrying while the
   * backend stays live: some devices only accept a session effect once audio is audible, which
   * happens a moment after {@link PlaybackBackend#start()} — on the next song that delay can be
   * tens of seconds, so the window runs nearly a minute instead of the six seconds that let
   * the stored preset silently drop when the following song's session bound late.
   */
  private void scheduleEqualizerRetry(PlaybackBackend candidate) {
    main.removeCallbacks(equalizerRetry);
    equalizerRetries = 0;
    if (equalizer.attach(candidate.getAudioSessionId())) {
      equalizerRetryFor = null;
      return;
    }
    equalizerRetryFor = candidate;
    main.postDelayed(equalizerRetry, 400);
  }

  private void cancelEqualizerRetry() {
    equalizerRetryFor = null;
    main.removeCallbacks(equalizerRetry);
  }

  private final Runnable equalizerRetry = this::tickEqualizerRetry;

  private void tickEqualizerRetry() {
    PlaybackBackend candidate = equalizerRetryFor;
    if (candidate == null || (candidate != player && candidate != pending)
        || equalizer.isAttached()) {
      equalizerRetryFor = null;
      return;
    }
    if (equalizer.attach(candidate.getAudioSessionId())) {
      equalizerRetryFor = null;
      return;
    }
    // ~48 s of 400 ms attempts: long enough for a late-binding session on the next song,
    // short enough to stop hammering a device that has no media equalizer at all.
    if (++equalizerRetries >= 120) {
      equalizerRetryFor = null;
      return;
    }
    main.postDelayed(equalizerRetry, 400);
  }

  public long position() {
    try {
      return player == null ? 0 : player.position();
    } catch (IllegalStateException e) {
      return 0;
    }
  }

  public long duration() {
    try {
      return Math.max(0, player == null ? currentDuration : player.duration());
    } catch (IllegalStateException e) {
      return Math.max(0, currentDuration);
    }
  }

  public RenderedPlaybackClock getClock() {
    if (player != null) return player.getClock();
    return currentClock;
  }

  void importSongs(List<Uri> files) {
    if (!ready || importing) return;
    importCancelled.set(false);
    importing = true;
    libraryImporting = true;
    message = "Importing your selected songs…";
    publish();
    io.execute(
        () -> {
          int imported = 0, duplicates = 0, failed = 0;
          List<String> reasons = java.util.Collections.emptyList();
          try {
            LibraryRepository.ImportBatchResult outcome =
                repository.importBatch(files, importCancelled::get);
            imported = outcome.imported;
            duplicates = outcome.duplicates;
            failed = outcome.failed;
            reasons = outcome.reasons;
          } catch (Exception e) {
            diagnostics.record("Import music failed", e);
            failed = files.size();
          }
          if (failed > 0 && !importCancelled.get()) {
            diagnostics.record("Music import: " + failed + " file(s) skipped", null);
          }
          List<Song> loaded = repository.songs();
          SoundFontSource bank = repository.soundFont();
          String bankLabel = repository.soundFontName();
          List<LibraryRepository.SoundFontEntry> banks = repository.soundFonts();
          StringBuilder result = new StringBuilder("Imported ").append(imported).append(" file(s)");
          if (duplicates > 0) result.append(", ").append(duplicates).append(" already in your library");
          if (failed > 0) {
            result.append(". ").append(failed).append(" file(s) skipped");
            int shown = Math.min(3, reasons.size());
            for (int i = 0; i < shown; i++) result.append(" \u2022 ").append(reasons.get(i));
          }
          result.append(".");
          final String importSummary = result.toString();
          final boolean importSucceeded = failed == 0;
          main.post(
              () -> {
                songs = loaded;
                selectedSoundFont = bank;
                soundFontName = bankLabel;
                soundFonts = banks;
                importing = false;
                libraryImporting = false;
                message = importSummary;
                completeImportProgress(importSucceeded, importSummary);
                publish();
              });
        });
  }

  /** True once, when a table import failed because no bundled key unlocked the pair. */
  boolean drainLegacyManualKeyOffer() {
    boolean offered = legacyManualKeyOffer;
    legacyManualKeyOffer = false;
    return offered;
  }

  boolean importLegacyPair(android.net.Uri indexUri, android.net.Uri blobUri,
      ph.kanta.reborn.core.legacy.LegacyImportKey credentials) {
    return importLegacyPair(indexUri, blobUri, credentials == null
        ? java.util.Collections.<ph.kanta.reborn.core.legacy.LegacyImportKey>emptyList()
        : java.util.Collections.singletonList(credentials),
        null, pendingLegacySourceName);
  }

  // Takes ownership of every credential, including rejected/busy requests. The candidate that
  // passes LegacyFileContainerImporter.probeKey is consumed by the import itself; all others
  // are cleared here.
  boolean importLegacyPair(android.net.Uri indexUri, android.net.Uri blobUri,
      java.util.List<ph.kanta.reborn.core.legacy.LegacyImportKey> candidates) {
    return importLegacyPair(indexUri, blobUri, candidates, null, null);
  }

  /**
   * Imports a legacy Shub+Idx pair. When sourceName is non-null the rows join a new
   * Imports album of that name (created on the import thread); otherwise the legacy
   * Default Library path is used. An album that ends up empty is removed again so a
   * failed import never leaves a dead card behind.
   */
  boolean importLegacyPair(android.net.Uri indexUri, android.net.Uri blobUri,
      java.util.List<ph.kanta.reborn.core.legacy.LegacyImportKey> candidates,
      String sourceId, String sourceName) {
    if (candidates == null || candidates.isEmpty()) return false;
    if (!ready || importing || indexUri == null || blobUri == null) {
      for (ph.kanta.reborn.core.legacy.LegacyImportKey credential : candidates) credential.close();
      return false;
    }
    pendingLegacyIndexUri = indexUri;
    pendingLegacyBlobUri = blobUri;
    importCancelled.set(false); importing = true; libraryImporting = true; message = "Importing legacy song library…"; publish();
    try {
      io.execute(() -> {
        final String target = sourceId != null ? sourceId
            : sourceName == null ? ph.kanta.reborn.core.MusicSource.DEFAULT
            : createLegacyAlbum(sourceName);
        pendingLegacySourceId = target;
        int good = 0; String resultMessage;
        ph.kanta.reborn.core.legacy.LegacyImportKey chosen = null;
        try (LegacyUriSource index = new LegacyUriSource(context, indexUri);
             LegacyUriSource blob = new LegacyUriSource(context, blobUri)) {
          importProgressDispatcher.onProgress(0, 0, "Checking the song library files…");
          for (ph.kanta.reborn.core.legacy.LegacyImportKey candidate : candidates) {
            if (ph.kanta.reborn.core.legacy.LegacyFileContainerImporter.probeKey(index, blob, candidate)) {
              chosen = candidate;
              break;
            }
          }
          if (chosen == null) {
            legacyManualKeyOffer = candidates.size() > 1;
            resultMessage = "These files could not be unlocked. You can enter a key manually.";
          } else {
            ph.kanta.reborn.core.legacy.LegacyFileContainerImporter.ImportResult result =
                ph.kanta.reborn.core.legacy.LegacyFileContainerImporter.importPair(
                    index, blob, new File(repository.media, "legacy-import"), chosen, importCancelled::get,
                    (done, total) -> importProgressDispatcher.onProgress(total, done,
                        "Reading legacy songs: " + done + "/" + total + "…"));
            if (!result.songs.isEmpty()) {
              importProgressDispatcher.onProgress(0, 0, "Adding songs to your library…");
              good = repository.importLegacyResult(result, target);
            }
            if (good == 0 && !ph.kanta.reborn.core.MusicSource.DEFAULT.equals(target)) {
              try { repository.deleteSource(target); } catch (Exception ignored) { }
              pendingLegacySourceId = null;
            }
            resultMessage = "Imported " + good + " legacy song(s); " + result.skippedCount + " record(s) skipped.";
            if (good > 0 && !ph.kanta.reborn.core.MusicSource.DEFAULT.equals(target))
              resultMessage += " It is now an album in Imports - switch it on with its Loaded control.";
          }
        } catch (Exception failure) {
          if (importCancelled.get() || failure instanceof java.io.InterruptedIOException) {
            resultMessage = "Legacy import cancelled.";
          } else {
            resultMessage = "Legacy import failed: " + (failure.getMessage() == null ? "unsupported container" : failure.getMessage());
          }
        } finally {
          for (ph.kanta.reborn.core.legacy.LegacyImportKey credential : candidates) {
            if (credential != chosen) credential.close();
          }
        }
        final int imported = good; final String messageValue = resultMessage;
        main.post(() -> { songs = repository.songs(); importing = false; libraryImporting = false; message = messageValue; completeImportProgress(imported > 0, messageValue); publish(); });
      });
      return true;
    } catch (java.util.concurrent.RejectedExecutionException rejected) {
      for (ph.kanta.reborn.core.legacy.LegacyImportKey credential : candidates) credential.close();
      importing = false;
      libraryImporting = false;
      message = "Import could not start. Please try again.";
      publish();
      return false;
    }
  }

  private String displayNameOfTree(android.net.Uri document) {
    try {
      return repository.sourceDisplayName(document);
    } catch (Exception naming) {
      return "Community library";
    }
  }

  private String createLegacyAlbum(String name) {
    try {
      return repository.createSource(name, ph.kanta.reborn.core.MusicSource.SourceType.FOLDER);
    } catch (Exception createFailure) {
      return ph.kanta.reborn.core.MusicSource.DEFAULT;
    }
  }

  /**
   * Imports a community Shub+Idx folder as its own Imports album. The pair is read in
   * place from the granted tree (no container copy); rows join the new album and play
   * when its Loaded switch is on.
   */
  void importShubIdxSource(Uri tree) {
    if (tree == null || !canRemoveLibraryContent()) return;
    if (!ready || importing) { message = "Another import is still running."; publish(); return; }
    importing = true; libraryImporting = true; importCancelled.set(false);
    message = "Finding your Shub+Idx library…"; publish();
    io.execute(() -> {
      try {
        DocumentTreeScanner.Classification found = DocumentTreeScanner.scanClassified(
            context.getContentResolver(), tree, importCancelled::get);
        if (found == null || found.legacyIndex == null || found.legacyBlob == null) {
          String reason = importCancelled.get() ? "Import cancelled."
              : "No Shub+Idx (index + blob) pair was found in that folder.";
          main.post(() -> {
            importing = false; libraryImporting = false; message = reason;
            completeImportProgress(false, reason); publish();
          });
          return;
        }
        android.net.Uri document = android.provider.DocumentsContract.buildDocumentUriUsingTree(
            tree, android.provider.DocumentsContract.getTreeDocumentId(tree));
        final String name = displayNameOfTree(document);
        main.post(() -> {
          pendingLegacySourceName = name;
          // Hand the import flags to the pair import; it sets them again immediately.
          importing = false; libraryImporting = false;
          importLegacyPair(found.legacyIndex, found.legacyBlob,
              legacyTableCandidates(), null, name);
        });
      } catch (Exception failure) {
        String detail = importCancelled.get() ? "Import cancelled."
            : (failure.getMessage() == null ? "The folder could not be read." : failure.getMessage());
        main.post(() -> {
          importing = false; libraryImporting = false; message = detail;
          completeImportProgress(false, detail); publish();
        });
      }
    });
  }

  void downloadFluidR3GM() {
    downloadSoundFont(SoundFontDownload.Bank.FLUID);
  }

  void downloadMuseScoreGeneral() {
    downloadSoundFont(SoundFontDownload.Bank.MUSESCORE);
  }

  void downloadSGMv201() {
    downloadSoundFont(SoundFontDownload.Bank.SGM);
  }

  private void downloadSoundFont(SoundFontDownload.Bank bank) {
    DownloadProgressListener listener = downloadProgressListener;
    downloadProgressListener = null;
    if (importing || repository == null) {
      if (listener != null) listener.onComplete(false, "Music library is busy. Please try again.");
      return;
    }
    importing = true;
    libraryImporting = true;
    message = "Preparing " + bank.label + " download...";
    publish();
    try {
      io.execute(() -> {
        try (InputStream license = context.getAssets().open(bank.licenseName)) {
          boolean installed = SoundFontDownload.install(repository.media, bank, license,
              (phase, copied, expected) -> main.post(() -> {
                message = phase + " " + bank.label + "...";
                if (phase.equals("Downloading")) {
                  message += expected > 0
                      ? String.format(Locale.ROOT, " %d%% (%.1f / %.1f MiB)",
                          copied * 100 / expected, copied / 1048576.0, expected / 1048576.0)
                      : String.format(Locale.ROOT, " %.1f MiB", copied / 1048576.0);
                }
                publish();
                if (listener != null) listener.onProgress(message);
              }), SessionController::validateDownloadedSoundFont);
          File destination = new File(repository.media, bank.fileName);
          if (!installed && repository.soundFonts().stream()
              .noneMatch(entry -> entry.fileName.equals(bank.fileName))) {
            // Recover a completed download from old builds that never registered it.
            validateDownloadedSoundFont(destination);
          }
          repository.registerDownloadedSoundFont(bank);
          SoundFontSource bankSource = repository.soundFont();
          String bankLabel = repository.soundFontName();
          List<LibraryRepository.SoundFontEntry> banks = repository.soundFonts();
          boolean nowActive = bankSource != null
              && bank.fileName.equals(bankSource.getName());
          main.post(() -> {
            selectedSoundFont = bankSource;
            soundFontName = bankLabel;
            soundFonts = banks;
            finishSoundFontDownload(listener, true, bank.label + (installed
                ? " downloaded successfully." : " is already available.")
                + (nowActive ? " It is now active." : " Select it from SoundFonts."));
          });
        } catch (Exception failure) {
          String detail = failure.getMessage();
          main.post(() -> finishSoundFontDownload(listener, false, "Download failed: "
              + (detail == null ? "Could not install " + bank.label : detail)));
        }
      });
    } catch (RejectedExecutionException failure) {
      finishSoundFontDownload(listener, false, "Download could not start. Please try again.");
    }
  }

  private static void validateDownloadedSoundFont(File file) throws IOException {
    if (!NativeSoundFont.validateFile(file.getAbsolutePath()))
      throw new IOException("SoundFont could not be opened on this device");
  }

  private void finishSoundFontDownload(DownloadProgressListener listener, boolean success, String status) {
    importing = false;
    libraryImporting = false;
    message = status;
    publish();
    if (listener != null) listener.onComplete(success, status);
  }


  String activeSoundFontFileName() {
    return selectedSoundFont == null ? "" : selectedSoundFont.getName();
  }


  private String removingSong;
  private boolean removingBank;
  private boolean advanceAfterRemoval;

  boolean canRemoveLibraryContent() {
    return ready && !importing && !switchingSource && removingSong == null && !removingBank;
  }

  void deleteSong(String id, java.util.function.Consumer<String> completed) {
    if (!canRemoveLibraryContent()) {
      completed.accept("Wait for the library to finish, then try again.");
      return;
    }
    if (loading || (current != null && current.id.equals(id))) {
      completed.accept("Finish or stop the song before removing it.");
      return;
    }
    if (assigningPad || id.equals(loopSongId) || java.util.Arrays.asList(customPads).contains(id)) {
      completed.accept("Finish any pad setup and clear this song from Intermission and the party pads before removing it.");
      return;
    }
    removingSong = id;
    io.execute(() -> {
      try {
        boolean deleted = repository.deleteSong(id);
        List<Song> updated = repository.songs();
        List<LibraryRepository.SavedSet> sets = repository.sets();
        main.post(() -> {
          songs = updated;
          savedSets = sets;
          for (ReservationQueue.Entry entry : queue.snapshot())
            if (entry.song.id.equals(id)) queue.remove(entry.id);
          played.removeIf(song -> song.id.equals(id));
          finishSongRemoval(completed, deleted ? "Song removed from your library."
              : "Song removed from your library, but its stored copy could not be erased.");
        });
      } catch (Exception failure) {
        main.post(() -> finishSongRemoval(completed, "Could not remove that song."));
      }
    });
  }

  private void finishSongRemoval(java.util.function.Consumer<String> completed, String status) {
    removingSong = null;
    boolean advance = advanceAfterRemoval;
    advanceAfterRemoval = false;
    publish();
    completed.accept(status);
    if (advance && foreground && current == null && !loading) nextIfReserved(null);
  }

  void deleteSoundFont(String fileName, java.util.function.Consumer<String> completed) {
    if (!canRemoveLibraryContent()) {
      completed.accept("Wait for the library to finish, then try again.");
      return;
    }
    // A previous bank can still belong to the loaded MIDI backend after the user switches banks.
    if (loading || player instanceof SoundFontPlayback) {
      completed.accept("Finish or stop the MIDI song before removing a SoundFont.");
      return;
    }
    removingBank = true;
    io.execute(() -> {
      try {
        boolean deleted = repository.deleteSoundFont(fileName);
        SoundFontSource bank = repository.soundFont();
        String label = repository.soundFontName();
        List<LibraryRepository.SoundFontEntry> banks = repository.soundFonts();
        main.post(() -> {
          selectedSoundFont = bank;
          soundFontName = label;
          soundFonts = banks;
          finishBankRemoval(completed, deleted ? "SoundFont removed."
              : "SoundFont removed from your library, but its stored copy could not be erased.");
        });
      } catch (Exception failure) {
        main.post(() -> finishBankRemoval(completed, "Could not remove that SoundFont."));
      }
    });
  }

  private void finishBankRemoval(java.util.function.Consumer<String> completed, String status) {
    removingBank = false;
    finishSongRemoval(completed, status);
  }

  void selectSoundFont(String fileName) {
    if (!ready || importing) return;
    io.execute(
        () -> {
          try {
            repository.selectSoundFont(fileName);
            SoundFontSource bank = repository.soundFont();
            String label = repository.soundFontName();
            List<LibraryRepository.SoundFontEntry> banks = repository.soundFonts();
            main.post(() -> {
              selectedSoundFont = bank;
              soundFontName = label;
              soundFonts = banks;
              message = "Active SoundFont: " + label + ". Changes apply to the next song.";
              publish();
            });
          } catch (Exception failure) {
            main.post(() -> { message = "Could not activate that SoundFont. " + failure.getMessage(); publish(); });
          }
        });
  }

  void setImportProgressListener(LibraryRepository.ImportProgressListener listener) {
    importProgressListener = listener;
    if (repository != null)
      repository.setImportProgressListener(
          listener == null ? null : importProgressDispatcher);
    if (listener != null && importProgressOrigin != null) {
      if (importProgressActive) {
        listener.onProgress(importProgressTotal, importProgressCopied, importProgressStatus);
      } else {
        listener.onComplete(importProgressSuccess, importProgressResult);
      }
    }
  }

  void beginImportProgress(String origin) {
    importProgressOrigin = origin;
    importProgressTotal = 0;
    importProgressCopied = 0;
    importProgressStatus = "Preparing import…";
    importProgressActive = true;
    importProgressCancelling = false;
    importProgressSuccess = false;
    importProgressResult = null;
  }

  String importProgressOrigin() { return importProgressOrigin; }
  boolean importProgressActive() { return importProgressActive; }
  boolean importProgressCancelling() { return importProgressCancelling; }
  long importProgressTotal() { return importProgressTotal; }
  long importProgressCopied() { return importProgressCopied; }
  String importProgressStatus() { return importProgressStatus; }
  boolean importProgressSuccess() { return importProgressSuccess; }
  String importProgressResult() { return importProgressResult; }

  private void recordImportProgress(long total, long copied, String status) {
    importProgressTotal = Math.max(0, total);
    importProgressCopied = Math.max(0, copied);
    if (status != null && !status.isEmpty()) importProgressStatus = status;
    LibraryRepository.ImportProgressListener listener = importProgressListener;
    if (listener != null) listener.onProgress(importProgressTotal, importProgressCopied, importProgressStatus);
  }

  private void completeImportProgress(boolean success, String message) {
    importProgressActive = false;
    importProgressCancelling = false;
    importProgressSuccess = success;
    importProgressResult = message;
    LibraryRepository.ImportProgressListener listener = importProgressListener;
    importProgressListener = null;
    if (repository != null) repository.setImportProgressListener(null);
    if (listener != null) listener.onComplete(success, message);
  }

  void cancelImports() {
    importProgressCancelling = true;
    importCancelled.set(true);
    recordImportProgress(importProgressTotal, importProgressCopied, "Cancelling import…");
  }

  void importFolder(Uri tree) {
    if (!ready || importing) return;
    importing = true;
    libraryImporting = true;
    importCancelled.set(false);
    message = "Finding music in your selected folder…";
    publish();
    folderWorker.execute(
        () -> {
          try {
            List<Uri> files =
                DocumentTreeScanner.scan(context.getContentResolver(), tree, importCancelled::get);
            main.post(
                () -> {
                  importing = false;
                  if (importCancelled.get()) {
                    libraryImporting = false;
                    message = "Folder import cancelled.";
                    completeImportProgress(false, message);
                    publish();
                    return;
                  }
                  libraryImporting = false;
                  importSongs(files);
                });
          } catch (Exception e) {
            main.post(
                () -> {
                  importing = false;
                  libraryImporting = false;
                  message = "The folder is unavailable, cancelled or exceeds the scan limit.";
                  completeImportProgress(false, message);
                  publish();
                });
          }
        });
  }

  /**
   * The single "Add Karaoke Folder" entry point: one folder may hold songs, background videos
   * and photos, and a legacy index/blob pair. Each group is routed to the destination KANTA
   * already owns, in that order, one group at a time.
   */
  void importKaraokeFolder(Uri tree) {
    if (!ready || importing) return;
    importing = true;
    importCancelled.set(false);
    message = "Reading your selected folder…";
    publish();
    folderWorker.execute(
        () -> {
          try {
            DocumentTreeScanner.Classification found =
                DocumentTreeScanner.scanClassified(
                    context.getContentResolver(), tree, importCancelled::get);
            main.post(() -> {
              importing = false;
              karaokeNextStep(found, 0);
            });
          } catch (Exception e) {
            main.post(() -> {
              importing = false;
              message = "The folder is unavailable, cancelled or exceeds the scan limit.";
              completeImportProgress(false, message);
              publish();
            });
          }
        });
  }

  private void karaokeNextStep(DocumentTreeScanner.Classification found, int step) {
    if (importCancelled.get()) return;
    boolean started = false;
    switch (step) {
      case 0:
        if (found.legacyIndex != null && found.legacyBlob != null) {
          pendingLegacyIndexUri = found.legacyIndex;
          pendingLegacyBlobUri = found.legacyBlob;
          pendingLegacySourceId = null;
          pendingLegacySourceName = null;
          started = importLegacyPair(found.legacyIndex, found.legacyBlob, legacyTableCandidates());
        }
        break;
      case 1:
        if (!found.songs.isEmpty()) {
          importSongs(found.songs);
          started = importing;
        }
        break;
      case 2:
        if (!found.videos.isEmpty()) {
          importStageBatch(found.videos, true);
          started = importing;
        }
        break;
      case 3:
        if (!found.photos.isEmpty()) {
          importStageBatch(found.photos, false);
          started = importing;
        }
        break;
      default:
        karaokeFinished(found);
        return;
    }
    if (started) karaokePoll(found, step + 1, SystemClock.uptimeMillis());
    else karaokeNextStep(found, step + 1);
  }

  /** Waits for the running group to clear the import flag, then starts the next group. */
  private void karaokePoll(DocumentTreeScanner.Classification found, int step, long startedAt) {
    main.postDelayed(
        () -> {
          if (!importing) {
            karaokeNextStep(found, step);
          } else if (SystemClock.uptimeMillis() - startedAt > 30L * 60L * 1000L) {
            importing = false;
            karaokeFinished(found);
          } else {
            karaokePoll(found, step, startedAt);
          }
        },
        300);
  }

  /** Reads the bundled key table exactly like the manual legacy picker does. */
  private List<ph.kanta.reborn.core.legacy.LegacyImportKey> legacyTableCandidates() {
    List<ph.kanta.reborn.core.legacy.LegacyImportKey> candidates = new ArrayList<>();
    try (java.io.InputStream asset =
        context.getAssets().open("legacy-import-keys.txt")) {
      for (ph.kanta.reborn.core.legacy.LegacyKeyTable.Entry entry
          : ph.kanta.reborn.core.legacy.LegacyKeyTable.fromStream(asset)) {
        if (!entry.placeholder) {
          candidates.add(
              ph.kanta.reborn.core.legacy.LegacyImportKey.fromHex(entry.keyHex, entry.ivHex));
        }
      }
    } catch (Exception unusableTable) {
      for (ph.kanta.reborn.core.legacy.LegacyImportKey credential : candidates)
        credential.close();
      candidates.clear();
    }
    return candidates;
  }

  private void karaokeFinished(DocumentTreeScanner.Classification found) {
    StringBuilder summary = new StringBuilder("Folder import finished");
    if (found.legacyIndex != null && found.legacyBlob != null) summary.append(" · legacy pair");
    if (!found.songs.isEmpty()) summary.append(" · ").append(found.songs.size()).append(" song(s)");
    if (!found.videos.isEmpty()) summary.append(" · ").append(found.videos.size()).append(" video(s)");
    if (!found.photos.isEmpty()) summary.append(" · ").append(found.photos.size()).append(" photo(s)");
    message = summary.append('.').toString();
    completeImportProgress(true, message);
    publish();
  }

  void saveSet(String name, List<Song> values) {
    if (!ready || savingSet) return;
    savingSet = true;
    List<Song> captured = new ArrayList<>(values);
    io.execute(
        () -> {
          try {
            repository.saveSet(name, captured);
            List<LibraryRepository.SavedSet> sets = repository.sets();
            main.post(
                () -> {
                  savingSet = false;
                  savedSets = sets;
                  message = "Saved your set";
                  publish();
                });
          } catch (Exception e) {
            main.post(
                () -> {
                  savingSet = false;
                  message = "Could not save the set. Use a name under 120 characters.";
                  publish();
                });
          }
        });
  }

  void createPlaylist(String name, Song firstSong, java.util.function.Consumer<String> completed) {
    editPlaylist(() -> {
      repository.createPlaylist(name, firstSong == null ? null : firstSong.id);
      return firstSong == null ? R.string.playlist_created : R.string.playlist_created_with_song;
    }, completed);
  }

  void addToPlaylist(String playlistId, Song song, java.util.function.Consumer<String> completed) {
    editPlaylist(() -> repository.addToPlaylist(playlistId, song.id)
        ? R.string.playlist_song_added : R.string.playlist_song_already_added, completed);
  }

  private interface PlaylistEdit {
    int apply() throws Exception;
  }

  /** Playlist changes publish the library view only, not transport/intermission side effects. */
  private void editPlaylist(PlaylistEdit edit, java.util.function.Consumer<String> completed) {
    if (!ready) {
      completed.accept(context.getString(R.string.playlist_library_loading));
      return;
    }
    io.execute(() -> {
      try {
        int status = edit.apply();
        List<LibraryRepository.SavedSet> updated = repository.sets();
        main.post(() -> {
          savedSets = updated;
          if (listener != null) listener.changed();
          completed.accept(context.getString(status));
        });
      } catch (Exception failure) {
        diagnostics.record("Saving playlist", failure);
        main.post(() -> completed.accept(context.getString(R.string.playlist_save_failed)));
      }
    });
  }

  private void retireStageShuffleForScenic() {
    visualShuffle.invalidate();
    choosingStage = false;
    if (shuffledVisual != null && "photo".equals(stageKind)) scenic = manualStagePhoto;
    shuffledVisual = null;
    manualStagePhoto = null;
  }

  void scene(String name) {
    retireStageShuffleForScenic();
    scenicName = name;
    stageKind = "scenic";
    stageVideo = null;
    stageRequest++;
    visualGeneration++;
    if (ready && stageStore != null)
      io.execute(
          () -> {
            try {
              stageStore.select("scenic");
            } catch (Exception ignored) {
            }
          });
    io.execute(
        () -> {
          try {
            android.graphics.BitmapFactory.Options options =
                new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = context.getAssets().open("scenic/" + name + ".png")) {
              android.graphics.BitmapFactory.decodeStream(in, null, options);
            }
            options.inSampleSize = 1;
            while (options.outWidth / options.inSampleSize > 1600
                || options.outHeight / options.inSampleSize > 1600) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            android.graphics.Bitmap bitmap;
            try (InputStream in = context.getAssets().open("scenic/" + name + ".png")) {
              bitmap = android.graphics.BitmapFactory.decodeStream(in, null, options);
            }
            main.post(
                () -> {
                  if (scenicName.equals(name) && stageKind.equals("scenic")) {
                    scenic = bitmap;
                    publish();
                  }
                });
          } catch (IOException e) {
            main.post(
                () -> {
                  message = "Could not open scenic background";
                  publish();
                });
          }
        });
  }

  void sceneResource(String name, int drawableResource) {
    if (name == null || name.isEmpty() || drawableResource == 0) return;
    retireStageShuffleForScenic();
    scenicName = name;
    stageKind = "scenic";
    stageVideo = null;
    long request = ++stageRequest;
    visualGeneration++;
    if (ready && stageStore != null)
      io.execute(
          () -> {
            try {
              stageStore.select("scenic");
            } catch (Exception ignored) {
            }
          });
    io.execute(
        () -> {
          android.graphics.Bitmap bitmap = null;
          try {
            android.graphics.BitmapFactory.Options options =
                new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeResource(
                context.getResources(), drawableResource, options);
            if (options.outWidth <= 0 || options.outHeight <= 0)
              throw new IOException("Invalid bundled scene artwork");
            options.inSampleSize = 1;
            while (options.outWidth / options.inSampleSize > 1600
                || options.outHeight / options.inSampleSize > 1600) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            bitmap = android.graphics.BitmapFactory.decodeResource(
                context.getResources(), drawableResource, options);
            if (bitmap == null) throw new IOException("Could not decode bundled scene artwork");
            android.graphics.Bitmap result = bitmap;
            main.post(
                () -> {
                  if (request == stageRequest && scenicName.equals(name) && stageKind.equals("scenic")) {
                    scenic = result;
                    publish();
                  } else if (!result.isRecycled()) {
                    result.recycle();
                  }
                });
          } catch (Exception error) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            main.post(
                () -> {
                  if (request == stageRequest && scenicName.equals(name)) {
                    message = "Could not open scenic background";
                    publish();
                  }
                });
          }
        });
  }

  void loadSet(LibraryRepository.SavedSet set) {
    if (switchingSource) return;
    Map<String, Song> catalog = new HashMap<>();
    for (Song s : songs) catalog.put(s.id, s);
    int added = 0;
    for (String id : set.songs) {
      Song song = catalog.get(id);
      if (song != null && queue.snapshot().size() < 1000) {
        queue.reserve(UUID.randomUUID(), song, "");
        added++;
      }
    }
    message = "Added " + added + " available song(s) to Up Next";
    saveQueue();
    publish();
  }
}
