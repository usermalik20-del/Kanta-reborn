package ph.kanta.reborn;

/** Native handles and their allocations belong to the calling synthesis worker. */
final class NativeSoundFont {
  /** Reasons for a failed {@link #open(String)}; 0 after a successful open. */
  static final int OPEN_OK = 0;
  static final int OPEN_UNREADABLE = 1;
  static final int OPEN_ADDRESS_SPACE = 2;
  static final int OPEN_BAD_STRUCTURE = 3;
  static final int OPEN_NO_MEMORY = 4;

  static {
    System.loadLibrary("kanta_audio");
  }

  static native long open(String path);

  // The caller keeps the granted descriptor open for this synchronous read.
  // Native code reads that descriptor directly; it never reopens a provider path.
  static long openDescriptor(android.os.ParcelFileDescriptor descriptor) {
    return openFd(descriptor.getFd());
  }

  static boolean validateDescriptor(android.os.ParcelFileDescriptor descriptor) {
    return validateFd(descriptor.getFd());
  }

  private static native long openFd(int descriptor);

  private static native boolean validateFd(int descriptor);

  /** Validates the bank structure without decoding its sample data. */
  static native boolean validateFile(String path);

  /** Reason for the most recent failed open on this thread's bank loader. */
  static native int openReason();

  static native void close(long handle);

  /** Reset per-channel performance state to GM power-on values. */
  static native void resetChannels(long handle);

  static native void midi(long handle, int status, int a, int b);

  static native void tune(long handle, float semitones);

  static native void render(long handle, float[] output, int offset, int frames);

  /** Fallback only when the device cannot construct the preferred float output path. */
  static native void renderShort(long handle, short[] output, int offset, int frames);

  /** Configure the multi-voice chorus effect stage.
   * @param nrVoices number of mono delay lines (1..8, default 2)
   * @param level send level 0..1
   * @param speedHz LFO rate 0.05..10
   * @param depthMs LFO depth 0..50
   * @param type 0=sine, 1=square */
  static native void setChorus(long handle, int nrVoices, float level, float speedHz, float depthMs, int type);

  /** Configure the parametric reverb stage.
   * @param roomsize 0..1
   * @param damping 0..1
   * @param width 0..100
   * @param level 0..1 */
  static native void setReverbParams(long handle, float roomsize, float damping, float width, float level);

  /** Select a GS reverb preset (0..7: Room1/2/3, Hall1/2, Plate, Delay, PanningDelay). */
  static native void setReverbPreset(long handle, int preset);

  /** Set reverb pre-delay in milliseconds (0..100). */
  static native void setReverbPredelay(long handle, float milliseconds);

  /** Enable the stereo-linked output limiter; threshold is clamped to -60..0 dBFS. */
  static native void setLimiter(long handle, boolean enabled, float thresholdDb);

  /** Select a GS chorus preset (0..7: Chorus1/2/3/4, Feedback, Flanger, ShortDelay, ShortDelayFB). */
  static native void setChorusPreset(long handle, int preset);

  /** Process a Roland GS DT1 SysEx message (raw payload, no 0xF0/0xF7). Returns 1 if handled. */
  static native int sysexGs(long handle, byte[] data, int length);

  /** Poly/key pressure (status 0xA0): per-key 0..127 for SF2 modulator source 10. */
  static native void keyPressure(long handle, int channel, int key, int pressure);

  /** Sostenuto pedal (CC66): latch/release held notes on the channel. */
  static native void setSostenuto(long handle, int channel, boolean on);

  /** GS key shift: per-channel file-part transpose, -24..+24 semitones (E8 pin). */
  static native void setKeyShift(long handle, int channel, int semitones);

  /** Channel pressure (status 0xD0): per-channel 0..127 for SF2 modulator source 13. */
  static native void channelPressure(long handle, int channel, int pressure);

  /** Query current chorus configuration. */
  static native void getChorusParams(long handle, int[] nrVoices, float[] level, float[] speedHz, float[] depthMs, int[] type);

  /** Query current reverb configuration. */
  static native void getReverbParams(long handle, float[] roomsize, float[] damping, float[] width, float[] level);

  /** Lazy loading flags for {@link #openLazy} (reserved; the lazy open is
   * always sample-lazy). */
  static final int LOAD_LAZY_SAMPLES = 0x01;   // metadata-only open, mmap file
  static final int LOAD_PREFETCH_NEXT = 0x02;  // reserved

  /** Open a SoundFont with lazy sample loading: the bank is mapped read-only
   * and its smpl chunk is never decoded — sample bytes are read on demand
   * from the mapping, so playback is bit-identical to {@link #open}. PCM16
   * banks only; SF3/Ogg and corrupt images fail (check openReason()).
   * @param path file path
   * @param flags reserved
   * @return native handle, or 0 on failure (check openReason()) */
  static native long openLazy(String path, int flags);

  /** Lazy open from an already-opened descriptor (not retained; the private
   * mapping outlives it). Same guarantees as {@link #openLazy}.
   * @param descriptor file descriptor of the SoundFont
   * @param flags reserved
   * @return native handle, or 0 on failure (check openReason()) */
  static native long openLazyFd(int descriptor, int flags);

  /** Set the advisory prefetch budget for lazy sample pages.
   * @param maxBytes budget in bytes (0 = unlimited) */
  static native void setLazyCacheLimit(long handle, long maxBytes);

  /** Warm the sample pages a preset will read (no-op on eager banks). */
  static native void prefetchPreset(long handle, int presetIndex);

  /** Warm the sample pages for one bank-0 program (resolves the preset). */
  static native void prefetchProgram(long handle, int program);
}
