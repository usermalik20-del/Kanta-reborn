package ph.kanta.reborn.core;

/**
 * 16-bit PCM mono WAV encoding for optional local vocal clips.
 *
 * <p>Framework-free so the host regression suite can encode, parse and compare byte-for-byte.
 * The writer never touches the network or storage: it returns the exact file bytes.
 */
public final class WavWriter {
  private WavWriter() {
    throw new AssertionError();
  }

  /** Encodes samples as a 44-byte RIFF/WAVE PCM file (mono, 16-bit little-endian). */
  public static byte[] encode(int sampleRate, short[] samples, int count) {
    if (sampleRate <= 0 || sampleRate > 1_920_000)
      throw new IllegalArgumentException("Invalid sample rate");
    if (samples == null || count < 0 || count > samples.length)
      throw new IllegalArgumentException("Invalid sample count");
    int dataSize = count * 2;
    byte[] file = new byte[44 + dataSize];
    putAscii(file, 0, "RIFF");
    putInt(file, 4, 36 + dataSize);
    putAscii(file, 8, "WAVE");
    putAscii(file, 12, "fmt ");
    putInt(file, 16, 16);
    putShort(file, 20, (short) 1); // PCM
    putShort(file, 22, (short) 1); // mono
    putInt(file, 24, sampleRate);
    putInt(file, 28, sampleRate * 2); // byte rate
    putShort(file, 32, (short) 2); // block align
    putShort(file, 34, (short) 16); // bits per sample
    putAscii(file, 36, "data");
    putInt(file, 40, dataSize);
    for (int i = 0; i < count; i++) {
      int value = Math.max(-32768, Math.min(32767, samples[i]));
      file[44 + i * 2] = (byte) (value & 0xff);
      file[44 + i * 2 + 1] = (byte) ((value >>> 8) & 0xff);
    }
    return file;
  }

  /**
   * Parses a clip encoded by {@link #encode}. Returns null when the bytes are not a
   * matching PCM mono WAV, so a caller can verify a written file.
   */
  public static short[] decode(byte[] file) {
    if (file == null || file.length < 44) return null;
    if (!isAscii(file, 0, "RIFF") || !isAscii(file, 8, "WAVE")) return null;
    int dataSize = getInt(file, 40);
    if (dataSize < 0 || file.length != 44 + dataSize) return null;
    int sampleRate = getInt(file, 24);
    if (sampleRate <= 0 || getInt(file, 28) != sampleRate * 2) return null;
    if (getShort(file, 20) != 1 || getShort(file, 22) != 1
        || getShort(file, 32) != 2 || getShort(file, 34) != 16) return null;
    if (!isAscii(file, 36, "data")) return null;
    short[] samples = new short[dataSize / 2];
    for (int i = 0; i < samples.length; i++)
      samples[i] = (short) ((file[44 + i * 2] & 0xff) | (file[45 + i * 2] & 0xff) << 8);
    return samples;
  }

  private static void putAscii(byte[] data, int offset, String value) {
    for (int i = 0; i < value.length(); i++) data[offset + i] = (byte) value.charAt(i);
  }

  private static boolean isAscii(byte[] data, int offset, String value) {
    for (int i = 0; i < value.length(); i++) if (data[offset + i] != value.charAt(i)) return false;
    return true;
  }

  private static void putInt(byte[] data, int offset, int value) {
    data[offset] = (byte) value;
    data[offset + 1] = (byte) (value >>> 8);
    data[offset + 2] = (byte) (value >>> 16);
    data[offset + 3] = (byte) (value >>> 24);
  }

  private static int getInt(byte[] data, int offset) {
    return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8
        | (data[offset + 2] & 0xff) << 16 | (data[offset + 3] & 0xff) << 24;
  }

  private static void putShort(byte[] data, int offset, short value) {
    data[offset] = (byte) value;
    data[offset + 1] = (byte) (value >>> 8);
  }

  private static int getShort(byte[] data, int offset) {
    return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
  }
}
