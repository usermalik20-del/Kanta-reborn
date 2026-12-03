package ph.kanta.reborn;

import android.media.*;
import android.os.Handler;
import java.io.File;
import java.util.*;
import java.util.function.Consumer;

/** Main-Looper auxiliary audio. It never consumes karaoke reservations. */
final class PartyAudio {
  private final SoundPool pads =
      new SoundPool.Builder()
          .setMaxStreams(4)
          .setAudioAttributes(
              new AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                  .build())
          .build();
  private final int[] builtins = new int[8], selected = new int[8];
  private final Set<Integer> ready = new HashSet<>();
  private final Map<Integer, Consumer<Boolean>> pending = new HashMap<>();
  private final ArrayDeque<Integer> voices = new ArrayDeque<>();
  private final Consumer<String> failed;
  private final Handler mainHandler = new Handler(android.os.Looper.getMainLooper());
  private int builtinLoads;
  private final long[] versions = new long[8];
  private MediaPlayer loop;
  private File loopFile;
  private boolean loopStarted;
  /** One reveal track per result band, indexed by {@link #scoreTrackIndex}. */
  private final int[] scoreTrackIds = new int[5];
  private final int[] scoreTrackDurationMs = new int[5];
  float sfxVolume = .6f, loopVolume = .35f;

  PartyAudio(Runnable changed, Consumer<String> failed) {
    this.failed = failed;
    pads.setOnLoadCompleteListener(
        (pool, id, status) -> {
          if (status == 0) ready.add(id);
          Consumer<Boolean> callback = pending.remove(id);
          if (callback != null) callback.accept(status == 0);
          for (int builtin : builtins) if (builtin == id && ++builtinLoads == 8) changed.run();
        });
  }

  void loadBuiltins(List<File> files) {
    for (int i = 0; i < 8; i++) {
      builtins[i] = pads.load(files.get(i).getAbsolutePath(), 1);
      selected[i] = builtins[i];
    }
  }

  boolean ready(int slot) {
    return slot >= 0 && slot < selected.length && ready.contains(selected[slot]);
  }

  boolean customReady(int slot) {
    return ready(slot) && selected[slot] != builtins[slot];
  }

  boolean trigger(int slot) {
    if (!ready(slot)) return false;
    if (voices.size() == 4) pads.stop(voices.removeFirst());
    int stream = pads.play(selected[slot], sfxVolume, sfxVolume, 1, 0, 1);
    if (stream == 0) return false;
    voices.addLast(stream);
    return true;
  }

  void assign(int slot, File file, Consumer<Boolean> done) {
    if (slot < 0 || slot >= 8) {
      done.accept(false);
      return;
    }
    long version = ++versions[slot];
    int id = pads.load(file.getAbsolutePath(), 1);
    if (id == 0) {
      done.accept(false);
      return;
    }
    pending.put(
        id,
        success -> {
          if (version != versions[slot]) {
            pads.unload(id);
            ready.remove(id);
            done.accept(false);
            return;
          }
          if (success) {
            if (selected[slot] != builtins[slot]) {
              pads.unload(selected[slot]);
              ready.remove(selected[slot]);
            }
            selected[slot] = id;
          } else pads.unload(id);
          done.accept(success);
        });
  }

  void reset(int slot) {
    if (slot < 0 || slot >= 8) return;
    versions[slot]++;
    if (selected[slot] != builtins[slot]) {
      pads.unload(selected[slot]);
      ready.remove(selected[slot]);
    }
    selected[slot] = builtins[slot];
  }

  void volumes(float sfx, float intermission) {
    sfxVolume = Math.max(0, Math.min(1, Float.isFinite(sfx) ? sfx : 0));
    loopVolume = Math.max(0, Math.min(1, Float.isFinite(intermission) ? intermission : 0));
    for (int voice : voices) pads.setVolume(voice, sfxVolume, sfxVolume);
    if (loop != null) loop.setVolume(loopVolume, loopVolume);
  }

  /**
   * Loads one per-score reveal track per result band into the same pool as the party cues.
   * Files and durations are prepared off the main thread by the caller.
   */
  void loadScoreTracks(File[] files, int[] durations) {
    for (int i = 0; i < scoreTrackIds.length && i < files.length; i++) {
      if (scoreTrackIds[i] != 0) {
        pads.unload(scoreTrackIds[i]);
        ready.remove(scoreTrackIds[i]);
      }
      scoreTrackIds[i] = pads.load(files[i].getAbsolutePath(), 1);
      scoreTrackDurationMs[i] = durations != null && i < durations.length ? durations[i] : 0;
    }
  }

  /** Plays the reveal track for a band index; false stays silent, never an error. */
  boolean playScoreTrack(int index) {
    if (index < 0 || index >= scoreTrackIds.length) return false;
    int id = scoreTrackIds[index];
    if (id == 0 || !ready.contains(id)) return false;
    int stream = pads.play(id, sfxVolume, sfxVolume, 0, 0, 1);
    return stream != 0;
  }

  int scoreTrackDurationMs(int index) {
    return index >= 0 && index < scoreTrackIds.length ? scoreTrackDurationMs[index] : 0;
  }

  private boolean welcomeAttempted;

  void welcome(File file, boolean allowed) {
    playStandby(file, allowed, false);
  }

  void loop(File file, boolean allowed) {
    playStandby(file, allowed, true);
  }

  private void playStandby(File file, boolean allowed, boolean repeat) {
    if (!allowed || file == null) {
      stopLoop();
      return;
    }
    if (loop != null && file.equals(loopFile)) return;
    stopLoop();
    if (!repeat) {
      if (welcomeAttempted) return;
      welcomeAttempted = true;
    }
    MediaPlayer candidate = new MediaPlayer();
    loop = candidate;
    loopFile = file;
    try {
      candidate.setAudioAttributes(
          new AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build());
      candidate.setDataSource(file.getAbsolutePath());
      candidate.setLooping(repeat);
      if (!repeat) candidate.setOnCompletionListener(player -> {
        if (loop == player) stopLoop();
      });
      candidate.setVolume(loopVolume, loopVolume);
      candidate.setOnPreparedListener(
          player -> {
            if (loop == player) {
              try {
                player.start();
                loopStarted = true;
              } catch (RuntimeException error) {
                stopLoop();
                failed.accept("Between-song audio output is unavailable.");
              }
            }
          });
      candidate.setOnErrorListener(
          (player, what, extra) -> {
            if (loop == player) {
              stopLoop();
              failed.accept("Between-song music could not be played.");
            }
            return true;
          });
      candidate.prepareAsync();
    } catch (Exception error) {
      stopLoop();
      failed.accept("Between-song music is unavailable.");
    }
  }

  boolean loopPlaying() {
    return loopStarted;
  }

  int activeVoices() {
    return voices.size();
  }

  void stopLoop() {
    loopStarted = false;
    if (loop != null) {
      loop.release();
      loop = null;
      loopFile = null;
    }
  }

  void stopAll() {
    for (int voice : voices) pads.stop(voice);
    voices.clear();
    stopLoop();
  }
}
