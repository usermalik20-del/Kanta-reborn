package ph.kanta.reborn.core;

import java.io.File;
import java.nio.file.Files;

/** Host-JVM regressions for the optional vocal capture and WAV encoding. */
public final class VocalCaptureRegressionTests {
  private static int checks;
  private static final int RATE = 48000, BLOCK = 480;

  private static void check(boolean condition, String label) {
    checks++;
    if (!condition) throw new AssertionError("Vocal capture: " + label);
  }

  private static float[] tone(double hz, double amplitude) {
    float[] block = new float[BLOCK];
    for (int i = 0; i < BLOCK; i++)
      block[i] = (float) (Math.sin(2 * Math.PI * hz * i / RATE) * amplitude);
    return block;
  }

  public static int run() throws Exception {
    checks = 0;

    // WAV round trip: header fields and every sample byte must survive.
    short[] samples = new short[1000];
    for (int i = 0; i < samples.length; i++)
      samples[i] = (short) (i == 0 ? -32768 : i % 2 == 0 ? 32767 : (short) (i * 13));
    byte[] wav = WavWriter.encode(48000, samples, samples.length);
    check(wav.length == 44 + samples.length * 2, "file length is header plus data");
    check(new String(wav, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF"),
        "RIFF marker");
    check(new String(wav, 36, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("data"),
        "data marker");
    short[] decoded = WavWriter.decode(wav);
    check(decoded != null && java.util.Arrays.equals(decoded, samples), "sample round trip");
    byte[] corrupted = wav.clone();
    corrupted[24] = 0; // corrupt the sample rate
    check(WavWriter.decode(corrupted) == null, "corrupted header rejected");
    check(WavWriter.decode(new byte[] {1}) == null, "truncated file rejected");
    try {
      WavWriter.encode(0, samples, 0);
      check(false, "invalid rate accepted");
    } catch (IllegalArgumentException e) {
      check(true, "invalid rate rejected");
    }

    // Capture: raw and tuned versions are recorded in order, in parallel.
    File dir = Files.createTempDirectory("vocal-capture").toFile();
    VocalCapture capture = new VocalCapture(RATE, BLOCK, 10 * 60_000);
    check(capture.state() == VocalCapture.OFF && !capture.recording(), "capture starts off");
    capture.prime(tone(440, .2)); // feeding before begin is ignored
    capture.commit(tone(440, .2));
    capture.begin();
    for (int i = 0; i < 50; i++) {
      capture.prime(tone(440, .2));
      capture.commit(tone(880, .1)); // "tuned" version is deliberately different
    }
    check(capture.durationMs() == 50 * BLOCK * 1000 / RATE, "duration follows captured blocks");
    capture.end();
    check(capture.state() == VocalCapture.ENDING, "end closes the window");
    capture.prime(tone(440, .2)); // late feed after end is ignored
    check(capture.durationMs() == 50 * BLOCK * 1000 / RATE, "late feed ignored after end");
    File[] saved = capture.save(dir);
    check(saved != null && saved.length == 2 && saved[0].isFile() && saved[1].isFile(),
        "save writes both clips");
    check(capture.state() == VocalCapture.SAVED, "save reports the clip");
    short[] rawSaved = WavWriter.decode(readAll(saved[0]));
    short[] tunedSaved = WavWriter.decode(readAll(saved[1]));
    check(rawSaved != null && tunedSaved != null, "clips parse as WAV");
    check(rawSaved.length == tunedSaved.length && rawSaved.length == 50 * BLOCK,
        "clips hold the full window");
    check(Math.abs(rawSaved[400] - (short) (Math.sin(2 * Math.PI * 440 * 400 / RATE) * .2
        * 32767)) < 2, "raw clip carries the raw voice");
    check(Math.abs(tunedSaved[400] - (short) (Math.sin(2 * Math.PI * 880 * 400 / RATE) * .1
        * 32767)) < 2, "tuned clip carries the tuned voice");
    File zip = capture.exportZip(dir);
    check(zip != null && zip.isFile() && zip.length() > 300, "shareable zip exists");
    java.util.zip.ZipFile opened = new java.util.zip.ZipFile(zip);
    check(opened.getEntry("my-vocal-raw.wav") != null
        && opened.getEntry("my-vocal-tuned.wav") != null
        && opened.getEntry("README.txt") != null, "zip carries both clips and the note");
    opened.close();
    capture.discard(dir);
    check(capture.state() == VocalCapture.DISCARDED, "discard reports the reset");
    check(!saved[0].isFile() && !saved[1].isFile() && !zip.isFile(),
        "discard removes every clip file");

    // A shorter-than-one-tenth-of-a-second window is not worth a file.
    capture = new VocalCapture(RATE, BLOCK, 10 * 60_000);
    capture.begin();
    capture.prime(tone(440, .2));
    capture.commit(tone(440, .2));
    capture.end();
    check(capture.save(dir) == null, "tiny window discards instead of writing");
    check(capture.state() == VocalCapture.DISCARDED, "tiny window reports discard");

    // The cap stops appending instead of growing without limit.
    capture = new VocalCapture(RATE, BLOCK, 200); // cap = 9600 frames = 20 blocks
    capture.begin();
    for (int i = 0; i < 50; i++) {
      capture.prime(tone(440, .2));
      capture.commit(tone(440, .2));
    }
    check(capture.durationMs() == 20 * BLOCK * 1000 / RATE, "cap bounds the clip");
    capture.end();
    capture.save(dir);
    capture.discard(dir);

    // begin() after save restarts cleanly with no leftover data.
    capture = new VocalCapture(RATE, BLOCK, 10 * 60_000);
    capture.begin();
    for (int i = 0; i < 10; i++) {
      capture.prime(tone(440, .2));
      capture.commit(tone(440, .2));
    }
    capture.end();
    check(capture.save(dir) != null, "first clip saved");
    capture.begin();
    check(capture.durationMs() == 0, "restart clears the previous window");
    capture.end();
    check(capture.save(dir) == null, "empty restart is not a file");
    capture.discard(dir);

    // Nonfinite input cannot poison a clip.
    capture = new VocalCapture(RATE, BLOCK, 10 * 60_000);
    capture.begin();
    for (int i = 0; i < 10; i++) {
      float[] block = tone(440, .2);
      block[10] = Float.NaN;
      block[20] = Float.POSITIVE_INFINITY;
      block[30] = -Float.MAX_VALUE;
      capture.prime(block);
      capture.commit(block);
    }
    capture.end();
    File[] nonfinite = capture.save(dir);
    check(nonfinite != null, "nonfinite input still saves");
    short[] result = WavWriter.decode(readAll(nonfinite[0]));
    boolean bounded = true;
    for (short value : result) if (value < -32768 || value > 32767) bounded = false;
    check(bounded, "nonfinite samples clamp to the PCM range");
    capture.discard(dir);

    return checks;
  }

  private static byte[] readAll(File file) throws java.io.IOException {
    return Files.readAllBytes(file.toPath());
  }

  public static void main(String[] args) throws Exception {
    System.out.println("Vocal capture regressions: " + run() + " checks passed");
  }
}
