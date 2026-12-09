package ph.kanta.reborn.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Bounded in-memory capture of the voice the monitor would play, for the optional
 * "save my vocal" flow. The monitor audio thread is the only writer between
 * {@link #begin()} and {@link #end()}; everything else runs on the session's IO worker.
 *
 * <p>Two versions are kept so the user can compare them: the raw voice exactly as it reached
 * the monitor chain, and the tuned voice after the selected preset. Both are mono 16-bit PCM
 * at the monitor's rate. Nothing is written to disk here; {@link #save} and {@link #exportZip}
 * are the only storage paths, and both target app-private storage.
 *
 * <p>Memory is bounded: when either version reaches the cap the capture stops appending, so a
 * forgotten recording cannot grow without limit.
 */
public final class VocalCapture {
  public static final int OFF = 0, ARMED = 1, RECORDING = 2, ENDING = 3, SAVED = 4, DISCARDED = 5;
  private static final long DEFAULT_CAP_MS = 10 * 60_000;

  private final int sampleRate, blockSize;
  private final long capFrames;
  private volatile int state = OFF;
  private long rawFrames, tunedFrames;
  private final List<short[]> rawBlocks = new ArrayList<>();
  private final List<short[]> tunedBlocks = new ArrayList<>();

  public VocalCapture(int sampleRate, int blockSize, long capMs) {
    if (sampleRate <= 0 || blockSize <= 0 || capMs <= 0)
      throw new IllegalArgumentException();
    this.sampleRate = sampleRate;
    this.blockSize = blockSize;
    this.capFrames = sampleRate * capMs / 1000;
  }

  /** Arms a capture so the monitor starts it on the first real audio block. */
  public synchronized void arm() {
    state = ARMED;
    rawFrames = 0;
    tunedFrames = 0;
    rawBlocks.clear();
    tunedBlocks.clear();
  }

  /** True while armed: the monitor has not seen singing yet. */
  public boolean armed() {
    return state == ARMED;
  }

  /** Starts (or restarts) a capture; earlier unended data is replaced. Audio thread calls begin. */
  public synchronized void begin() {
    state = RECORDING;
    rawFrames = 0;
    tunedFrames = 0;
    rawBlocks.clear();
    tunedBlocks.clear();
  }

  /** True while the monitor may feed blocks. */
  public boolean recording() {
    return state == RECORDING;
  }

  public synchronized int state() {
    return state;
  }


  /** The raw voice, before the tuner and channel; only valid between begin and end. */
  public synchronized void prime(float[] samples) {
    if (state != RECORDING) return;
    append(rawBlocks, samples);
  }

  /** The tuned voice, after the monitor chain. Pairs one-to-one with {@link #prime}. */
  public synchronized void commit(float[] samples) {
    if (state != RECORDING) return;
    append(tunedBlocks, samples);
  }

  private void append(List<short[]> blocks, float[] samples) {
    if (samples == null || samples.length != blockSize) return;
    if (rawBlocks.size() == tunedBlocks.size()
        && (rawFrames + blockSize > capFrames || tunedFrames + blockSize > capFrames))
      return; // cap reached: stop appending, keep what is there
    short[] block = new short[blockSize];
    for (int i = 0; i < blockSize; i++) {
      double value = Float.isFinite(samples[i]) ? Math.max(-1, Math.min(1, samples[i])) : 0;
      block[i] = (short) (value * 32767f);
    }
    blocks.add(block);
    if (blocks == rawBlocks) rawFrames += blockSize;
    else tunedFrames += blockSize;
  }

  /**
   * Requests the end of the window. The audio thread stops feeding within one block; callers on
   * other threads should wait at least two block times before reading results, then call
   * {@link #save} or {@link #discard}.
   */
  public synchronized void end() {
    if (state == RECORDING || state == ARMED) state = ENDING;
  }

  /** True once the window is closed and no writer can remain inside it. */
  public synchronized boolean ended() {
    return state == ENDING;
  }

  /** Captured duration in milliseconds (the shorter version wins, so the pair is never ragged). */
  public synchronized long durationMs() {
    return Math.min(rawFrames, tunedFrames) * 1000 / sampleRate;
  }

  private short[] flatten(List<short[]> blocks, long frames) {
    short[] out = new short[(int) frames];
    int offset = 0;
    for (int i = 0; i < blocks.size() && offset < out.length; i++) {
      System.arraycopy(blocks.get(i), 0, out, offset, blockSize);
      offset += blockSize;
    }
    return out;
  }

  /**
   * Writes the raw and tuned clips to the private directory and returns [raw, tuned], or null
   * when nothing audible was captured. Only callable after {@link #ended()}.
   */
  public synchronized File[] save(File directory) {
    if (state != ENDING) return null;
    long frames = Math.min(rawFrames, tunedFrames);
    if (frames < sampleRate / 10) {
      state = DISCARDED;
      clear();
      return null;
    }
    try {
      if (!directory.isDirectory() && !directory.mkdirs()) return null;
      File raw = new File(directory, "ktv-vocal-raw.wav");
      File tuned = new File(directory, "ktv-vocal-tuned.wav");
      write(raw, WavWriter.encode(sampleRate, flatten(rawBlocks, frames), (int) frames));
      write(tuned, WavWriter.encode(sampleRate, flatten(tunedBlocks, frames), (int) frames));
      state = SAVED;
      clear();
      return new File[] {raw, tuned};
    } catch (IOException | RuntimeException e) {
      state = DISCARDED;
      clear();
      return null;
    }
  }

  /**
   * Builds one shareable ZIP (raw + tuned + a short note) in the private directory and returns
   * it, or null when there is no saved clip. Only callable after a successful {@link #save}.
   */
  public synchronized File exportZip(File directory) throws IOException {
    if (state != SAVED || directory == null) return null;
    File raw = new File(directory, "ktv-vocal-raw.wav");
    File tuned = new File(directory, "ktv-vocal-tuned.wav");
    if (!raw.isFile() || !tuned.isFile()) return null;
    File zip = new File(directory, "ktv-vocal.zip");
    java.util.zip.ZipOutputStream out =
        new java.util.zip.ZipOutputStream(new FileOutputStream(zip));
    try {
      addEntry(out, raw, "my-vocal-raw.wav");
      addEntry(out, tuned, "my-vocal-tuned.wav");
      out.putNextEntry(new java.util.zip.ZipEntry("README.txt"));
      out.write(
          ("Both clips are yours, captured on this device only.\n"
              + "my-vocal-raw.wav is the voice exactly as it reached the headphones.\n"
              + "my-vocal-tuned.wav is the same voice with the selected vocal preset applied.\n")
              .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    } finally {
      out.close();
    }
    return zip;
  }

  private static void addEntry(java.util.zip.ZipOutputStream out, File file, String name)
      throws IOException {
    out.putNextEntry(new java.util.zip.ZipEntry(name));
    byte[] buffer = new byte[65536];
    try (java.io.InputStream in = new java.io.FileInputStream(file)) {
      int count;
      while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
    }
    out.closeEntry();
  }

  /** Removes the clip files and forgets the capture. */
  public synchronized void discard(File directory) {
    if (directory != null) {
      for (File file : new File[] {
          new File(directory, "ktv-vocal-raw.wav"),
          new File(directory, "ktv-vocal-tuned.wav"),
          new File(directory, "ktv-vocal.zip")})
        if (file.isFile() && !file.delete()) file.deleteOnExit();
    }
    state = DISCARDED;
    clear();
  }

  private void clear() {
    rawBlocks.clear();
    tunedBlocks.clear();
    rawFrames = tunedFrames = 0;
  }

  private static void write(File file, byte[] bytes) throws IOException {
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(bytes);
    }
  }
}
