package ph.kanta.reborn;

import android.media.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.File;
import java.util.concurrent.*;
import ph.kanta.reborn.core.MidiHumanizer;
import ph.kanta.reborn.core.MidiLyrics;
import ph.kanta.reborn.core.RenderedPlaybackClock;

/** One worker owns synthesis, AudioTrack, MIDI scheduling and the audible clock. */
final class SoundFontPlayback implements PlaybackBackend {
  private static final int RATE = 44100, FRAMES = 512;
  private static final int BUFFER_BLOCKS = 8, MAX_WRITES_PER_PUMP = BUFFER_BLOCKS + 1;
  private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Callback callback;
  /**
   * Humanized once on the worker before the bank opens; {@code volatile} because the main
   * thread reads the duration while the worker swaps in the humanized timeline.
   */
  private volatile MidiLyrics.Document document;
  /** Last load failure, if any, so diagnostics can show why a song never became ready. */
  private volatile String loadError;
  private final RenderedPlaybackClock clock = new RenderedPlaybackClock(RATE);
  private final float[] buffer = new float[FRAMES * 2];
  private final short[] shortBuffer = new short[FRAMES * 2];
  private boolean pcmFloat = true;
  /** Counts down when the worker has finished freeing the native bank and the track. */
  private final java.util.concurrent.CountDownLatch releaseFinished =
      new java.util.concurrent.CountDownLatch(1);
  private AudioTrack output;
  private long bank, framesWritten, framesRendered;
  private int event, buffered = buffer.length;
  private double sourceTime;
  private float tempo = 1;
  private boolean playing, completed, pumpQueued, seekRequested, awaitingStart;
  private long seekTarget, headBias, startHead, startDeadline, workerStart;
  private volatile long startRequest;
  private volatile boolean disposed;
  private volatile long audiblePosition;
  private final ph.kanta.reborn.core.AudibleControlFence controlFence =
      new ph.kanta.reborn.core.AudibleControlFence();
  private float requestedRate = 1;
  private int requestedPitch;

  SoundFontPlayback(SoundFontSource file, MidiLyrics.Document document, Callback callback) {
    this.document = document;
    this.callback = callback;
    worker.execute(
        () -> {
          try {
            // Phase 4: rule-based humanization runs exactly once per track, on this worker,
            // over the parsed message list and before the first message reaches the engine.
            MidiLyrics.Document humanized = MidiHumanizer.humanize(this.document);
            this.document = humanized;
            bank = file.open();
            if (bank == 0) throw new IllegalArgumentException("Unsupported SoundFont");
            if (disposed) return; // release is already queued on the owner thread.
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
            output = buildOutput(AudioFormat.ENCODING_PCM_FLOAT);
            if (output == null) {
              // Float PCM is the default. Some device audio routes reject it; only
              // then use the 16-bit output path as a compatibility fallback.
              pcmFloat = false;
              output = buildOutput(AudioFormat.ENCODING_PCM_16BIT);
            }
            if (output == null) throw new IllegalStateException("Audio output unavailable");
            main.post(
                () -> {
                  if (!disposed) callback.ready(this);
                });
          } catch (Exception | LinkageError e) {
            loadError = e.toString();
            fail();
          }
        });
  }

  private AudioTrack buildOutput(int encoding) {
    int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, encoding);
    if (min <= 0) return null;
    try {
      AudioTrack track = new AudioTrack.Builder()
          .setAudioAttributes(new AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build())
          .setAudioFormat(new AudioFormat.Builder()
              .setSampleRate(RATE)
              .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
              .setEncoding(encoding)
              .build())
          .setBufferSizeInBytes(Math.max(min,
              FRAMES * 2 * (encoding == AudioFormat.ENCODING_PCM_FLOAT
                  ? Float.BYTES : Short.BYTES) * BUFFER_BLOCKS))
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build();
      if (track.getState() != AudioTrack.STATE_INITIALIZED) {
        track.release();
        return null;
      }
      return track;
    } catch (RuntimeException unavailable) {
      return null;
    }
  }

  private void enqueue(Runnable work) {
    if (!disposed) {
      try {
        worker.execute(
            () -> {
              if (!disposed) work.run();
            });
      } catch (RejectedExecutionException ignored) {
      }
    }
  }

  public void start() {
    long request = ++startRequest;
    enqueue(
        () -> {
          if (playing || request != startRequest) return;
          workerStart = request;
          try {
            startHead = audibleHead();
            fillOutput();
            if (disposed || request != startRequest) return;
            output.play();
            playing = true;
            awaitingStart = true;
            startDeadline = SystemClock.uptimeMillis() + START_ACK_TIMEOUT_MS;
            schedule();
          } catch (Exception e) {
            fail();
          }
        });
  }

  public void pause() {
    ++startRequest;
    enqueue(
        () -> {
          playing = false;
          awaitingStart = false;
          if (output != null) {
            output.pause();
            audiblePosition = clock.position(audibleHead());
          }
        });
  }

  @Override
  public int getAudioSessionId() {
    AudioTrack track = output;
    return track != null && track.getState() == AudioTrack.STATE_INITIALIZED
        ? track.getAudioSessionId()
        : -1;
  }

  public void controls(float volume, float rate, int pitch) {
    boolean changed = requestedRate != rate || requestedPitch != pitch;
    requestedRate = rate;
    requestedPitch = pitch;
    long request = changed ? controlFence.request() : 0;
    enqueue(
        () -> {
          tempo = rate;
          if (output != null) output.setVolume(volume);
          if (bank != 0) NativeSoundFont.tune(bank, pitch);
          if (changed) controlFence.rendered(request, framesRendered);
        });
  }

  public boolean controlsSettled() {
    return controlFence.settled();
  }

  /**
   * Applies the playback effect state to this bank: reverb and chorus each take
   * mode 0 (engine defaults), 1 (GS preset) or 2 (custom parameters). Runs on the
   * worker after the bank is open; the engine defaults are captured once on the
   * first call so "None" can restore the stock levels no matter how the bank
   * loading sequence evolves.
   */
  public void effects(
      int reverbMode, int reverbPreset, float[] reverbCustom,
      int chorusMode, int chorusPreset, float[] chorusCustom,
      float reverbPredelay, boolean limiterEnabled, float limiterThresholdDb) {
    enqueue(
        () -> {
          if (bank == 0) return;
          captureEffectDefaults();
          switch (reverbMode) {
            case 1:
              NativeSoundFont.setReverbPreset(bank, reverbPreset);
              break;
            case 2:
              NativeSoundFont.setReverbParams(
                  bank, reverbCustom[0], reverbCustom[1], reverbCustom[2], reverbCustom[3]);
              break;
            default:
              NativeSoundFont.setReverbParams(
                  bank, defReverbRoom[0], defReverbDamp[0], defReverbWidth[0], defReverbLevel[0]);
          }
          NativeSoundFont.setReverbPredelay(bank, reverbPredelay);
          NativeSoundFont.setLimiter(bank, limiterEnabled, limiterThresholdDb);
          switch (chorusMode) {
            case 1:
              NativeSoundFont.setChorusPreset(bank, chorusPreset);
              break;
            case 2:
              NativeSoundFont.setChorus(
                  bank,
                  (int) chorusCustom[0],
                  chorusCustom[1],
                  chorusCustom[2],
                  chorusCustom[3],
                  (int) chorusCustom[4]);
              break;
            default:
              NativeSoundFont.setChorus(
                  bank,
                  defChorusNr[0],
                  defChorusLevel[0],
                  defChorusSpeed[0],
                  defChorusDepth[0],
                  defChorusType[0]);
          }
        });
  }

  private void captureEffectDefaults() {
    if (effectDefaultsCaptured) return;
    NativeSoundFont.getChorusParams(
        bank, defChorusNr, defChorusLevel, defChorusSpeed, defChorusDepth, defChorusType);
    NativeSoundFont.getReverbParams(
        bank, defReverbRoom, defReverbDamp, defReverbWidth, defReverbLevel);
    effectDefaultsCaptured = true;
  }

  private boolean effectDefaultsCaptured;
  private final int[] defChorusNr = {2};
  private final float[] defChorusLevel = {0f};
  private final float[] defChorusSpeed = {0f};
  private final float[] defChorusDepth = {0f};
  private final int[] defChorusType = {0};
  private final float[] defReverbRoom = {0f};
  private final float[] defReverbDamp = {0f};
  private final float[] defReverbWidth = {0f};
  private final float[] defReverbLevel = {0f};

  @Override
  public void seekTo(long milliseconds) {
    enqueue(
        () -> {
          if (output == null || disposed) return;
          long target = Math.min(Math.max(0, milliseconds), document.durationMilliseconds);
          if (!playing) {
            applySeek(target);
            return;
          }
          seekRequested = true;
          seekTarget = target;
          schedule();
        });
  }

  /**
   * Resets synthesis state to the target source time: all voices are silenced, buffered
   * audio is flushed, and the events before the target are re-rendered silently so the
   * synth state (notes, controllers, effects) matches the target exactly. Costs CPU for
   * long jumps; a typical three-minute song seeks in well under a second on a phone.
   */
  private void applySeek(long target) {
    if (output == null) return;
    output.flush();
    headBias = Integer.toUnsignedLong(output.getPlaybackHeadPosition());
    allNotesOff();
    NativeSoundFont.resetChannels(bank);
    event = 0;
    sourceTime = 0;
    while (sourceTime < target) {
      while (event < document.messages.size()
          && document.messages.get(event).milliseconds <= sourceTime) {
        deliver(document.messages.get(event++));
      }
      NativeSoundFont.render(bank, buffer, 0, FRAMES);
      sourceTime += FRAMES * 1000.0 * tempo / RATE;
    }
    sourceTime = target;
    framesRendered = 0;
    framesWritten = 0;
    controlFence.rebased();
    buffered = buffer.length; // The scratch block from silent seek replay is not song output.
    completed = false;
    clock.reset(); // The first new PCM block anchors frame zero at the seek target.
    audiblePosition = target;
  }

  /** Silences every channel (all-notes-off plus sustain clear). */
  private void allNotesOff() {
    if (bank == 0) return;
    for (int channel = 0; channel < 16; channel++) {
      NativeSoundFont.midi(bank, 0xb0 | channel, 123, 0);
      NativeSoundFont.midi(bank, 0xb0 | channel, 64, 0);
    }
  }

  /**
   * Delivers one document message to the engine. The generic 3-byte dispatcher
   * cannot express the FluidSynth-parity extensions, so those routes are explicit:
   * poly (key) pressure is status 0xAx, portamento note-on (glissando) is 0xDx,
   * and a captured Roland GS SysEx payload goes straight to the GS handler.
   * Everything else keeps the standard path.
   */
  private void deliver(MidiLyrics.Message message) {
    if (message.payload != null) {
      NativeSoundFont.sysexGs(bank, message.payload, message.payload.length);
      return;
    }
    int base = message.status & 0xf0;
    if (base == 0xa0) {
      NativeSoundFont.keyPressure(bank, message.status & 15, message.a, message.b);
    } else if (base == 0xd0) {
      // 0xDx is one-data-byte channel pressure, not a note-on: the engine feeds it to
      // SF2 modulator source 13 (tsf_channel_set_pressure).
      NativeSoundFont.channelPressure(bank, message.status & 15, message.a);
    } else {
      NativeSoundFont.midi(bank, message.status, message.a, message.b);
    }
  }

  /** Audible head relative to the last seek reset, so the clock stays linear. */
  private long audibleHead() {
    long head = Integer.toUnsignedLong(output.getPlaybackHeadPosition());
    return head >= headBias ? head - headBias : 0;
  }


  public long position() { return Math.min(document.durationMilliseconds, audiblePosition); }
  public long duration() { return document.durationMilliseconds; }
  public String loadError() { return loadError; }

  /** Returns the audible clock for lyric synchronization. */
  public RenderedPlaybackClock getClock() {
    return clock;
  }

  public void release() {
    if (disposed) return;
    disposed = true;
    try {
      worker.execute(
          () -> {
            try {
              close();
            } finally {
              releaseFinished.countDown();
            }
            worker.shutdown();
          });
    } catch (RejectedExecutionException alreadyStopped) {
      // The worker is gone, so nothing of this bank is still resident.
      releaseFinished.countDown();
    }
  }

  /**
   * Blocks the caller (a handoff thread, never main) until the bank is freed, so the successor's
   * bank is never opened on top of this one.
   */
  @Override
  public boolean awaitRelease(long timeoutMillis) {
    try {
      return releaseFinished.await(timeoutMillis, TimeUnit.MILLISECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  private void close() {
    playing = false;
    if (output != null) {
      output.release();
      output = null;
    }
    if (bank != 0) {
      NativeSoundFont.close(bank);
      bank = 0;
    }
  }

  private void fail() {
    if (disposed) return;
    close();
    main.post(
        () -> {
          if (!disposed) callback.failed(this);
        });
  }

  private void schedule() {
    if (pumpQueued || disposed || !playing) return;
    pumpQueued = true;
    worker.schedule(
        () -> {
          pumpQueued = false;
          pump();
        },
        3,
        TimeUnit.MILLISECONDS);
  }

  private void pump() {
    if (disposed || !playing || output == null) return;
    try {
      if (seekRequested) {
        seekRequested = false;
        output.pause(); // flush() does not discard a playing AudioTrack's PCM.
        applySeek(seekTarget);
        fillOutput();
        output.play();
      }
      long head = audibleHead();
      audiblePosition = clock.position(head);
      controlFence.heard(head);
      if (awaitingStart) {
        if (head > startHead) {
          awaitingStart = false;
          long acknowledged = workerStart;
          main.post(() -> {
            if (!disposed && acknowledged == startRequest) callback.started(this);
          });
        } else if (SystemClock.uptimeMillis() >= startDeadline) {
          fail();
          return;
        }
      }
      if (sourceTime >= document.durationMilliseconds + 800 && buffered == buffer.length) {
        if (head >= framesWritten && !completed) {
          completed = true;
          playing = false;
          output.pause();
          main.post(
              () -> {
                if (!disposed) callback.completed(this);
              });
          return;
        }
        schedule();
        return;
      }
      fillOutput();
      schedule();
    } catch (Exception e) {
      fail();
    }
  }

  private void fillOutput() {
    // Refill multiple blocks when there is space. The old one-block-per-poll policy
    // took several scheduling turns to rebuild headroom after a long worker wake-up.
    for (int writes = 0; writes < MAX_WRITES_PER_PUMP && !disposed; writes++) {
      if (buffered == buffer.length) {
        if (sourceTime >= document.durationMilliseconds + 800) return;
        clock.append(framesRendered, sourceTime, tempo);
        int offset = 0;
        while (offset < FRAMES) {
          while (event < document.messages.size()
              && document.messages.get(event).milliseconds <= sourceTime) {
            deliver(document.messages.get(event++));
          }
          int count = FRAMES - offset;
          if (event < document.messages.size()) {
            double until =
                (document.messages.get(event).milliseconds - sourceTime) * RATE / (1000.0 * tempo);
            count = Math.min(count, Math.max(1, (int) Math.ceil(until)));
          }
          if (pcmFloat) {
            NativeSoundFont.render(bank, buffer, offset * 2, count);
          } else {
            NativeSoundFont.renderShort(bank, shortBuffer, offset * 2, count);
            for (int sample = 0; sample < count * 2; sample++) {
              buffer[offset * 2 + sample] = shortBuffer[offset * 2 + sample] / 32768f;
            }
          }
          sourceTime += count * 1000.0 * tempo / RATE;
          offset += count;
        }
        framesRendered += FRAMES;
        buffered = 0;
      }
      int available = buffer.length - buffered;
      int written;
      if (pcmFloat) {
        written = output.write(buffer, buffered, available, AudioTrack.WRITE_NON_BLOCKING);
      } else {
        for (int sample = buffered; sample < buffer.length; sample++) {
          float value = Math.max(-1f, Math.min(1f, buffer[sample]));
          shortBuffer[sample] = (short) Math.round(value * 32767f);
        }
        written = output.write(shortBuffer, buffered, available, AudioTrack.WRITE_NON_BLOCKING);
      }
      if (written < 0) throw new IllegalStateException("Audio output stopped");
      if (written == 0) return;
      buffered += written;
      framesWritten += written / 2;
    }
  }
}
