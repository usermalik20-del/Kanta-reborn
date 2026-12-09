package ph.kanta.reborn.core;

/**
 * Monitor-only KTV vocal presets: pitch behaviour plus the vocal channel strip.
 *
 * <p>Presets are the product-facing part of the melody-guided tuner. The pitch stage always
 * falls back to chromatic snapping when the song has no melody reference, so an MP3 or WAV
 * backing track still gets the same usable correction. Nothing here changes dry analysis,
 * scoring, playback or saved data.
 *
 * <p>Retune speed is the time the tuner takes to move its musical centre to the detected
 * pitch: {@code 0} is the hard T-Pain snap, {@code 35 ms} keeps a natural vibrato, and
 * {@code 55 ms} is the gentlest choice. The space preset reuses the existing monitor reverb
 * engine, so there is still exactly one reverb implementation.
 */
public enum KtvAutoTunePreset {
  OFF("Off / Raw Mic", 0, 1f, 0f, 0f, VocalMonitorEffects.Mode.DRY, 0f),
  KTV_AI_NATURAL("KTV AI Natural", 35, 3.5f, 3.5f, 4f, VocalMonitorEffects.Mode.HALL, .28f),
  WESING_STUDIO_POP(
      "WeSing Studio Pop", 12, 4.5f, 4.5f, 4f, VocalMonitorEffects.Mode.PLATE_REVERB, .22f),
  HARD_AUTOTUNE("Hard Auto-Tune", 0, 4.5f, 4f, 4f, VocalMonitorEffects.Mode.PLATE_REVERB, .20f),
  KTV_GRAND_HALL(
      "KTV Grand Hall", 55, 3f, 2.5f, 4f, VocalMonitorEffects.Mode.CONCERT_HALL, .42f);

  private final String label;
  private final double retuneMs;
  private final float compressorRatio;
  private final float airGainDb;
  private final float makeupGainDb;
  private final VocalMonitorEffects.Mode space;
  private final float reverbWet;

  KtvAutoTunePreset(
      String label,
      double retuneMs,
      float compressorRatio,
      float airGainDb,
      float makeupGainDb,
      VocalMonitorEffects.Mode space,
      float reverbWet) {
    this.label = label;
    this.retuneMs = retuneMs;
    this.compressorRatio = compressorRatio;
    this.airGainDb = airGainDb;
    this.makeupGainDb = makeupGainDb;
    this.space = space;
    this.reverbWet = reverbWet;
  }

  /** The only user-facing name; enum constants never reach the screen. */
  public String label() {
    return label;
  }

  public boolean enabled() {
    return this != OFF;
  }

  /** Centre-following time in milliseconds; 0 snaps immediately. */
  public double retuneMs() {
    return retuneMs;
  }

  public float compressorRatio() {
    return compressorRatio;
  }

  public float airGainDb() {
    return airGainDb;
  }

  public float makeupGainDb() {
    return makeupGainDb;
  }

  /** Voice effect the preset pairs with, so the Effects chips stay truthful. */
  public VocalMonitorEffects.Mode space() {
    return space;
  }

  public float reverbWet() {
    return reverbWet;
  }

  /** Resolves a chip label back to its preset; unknown labels are the safe bypass. */
  public static KtvAutoTunePreset forLabel(String value) {
    if (value != null) {
      String trimmed = value.trim();
      for (KtvAutoTunePreset preset : values()) if (preset.label.equals(trimmed)) return preset;
    }
    return OFF;
  }
}
