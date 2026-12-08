package ph.kanta.reborn.core;

import java.util.Arrays;

/**
 * Bounded pitch correction for the optional 48 kHz monitor, never dry analysis.
 *
 * <p>Two target modes share one grain shifter. With no melody note it snaps to the nearest
 * semitone, as it always has. With a melody note it corrects the musical centre toward that
 * note and lets the singer's vibrato ride on top: the shift follows a smoothed centre instead
 * of every instantaneous estimate, so the modulation that makes a voice human is not flattened.
 * A correction within 4 semitones of the melody uses the melody; anything further away is
 * treated as an intentional harmony and falls back to chromatic snapping. Every shift is
 * bounded, so the formant movement stays far below the chipmunk range.
 */
public final class ChromaticPitchCorrector {
  private static final int RATE = 48000, CAPACITY = 8192, SPAN = 4096, BASE = 480;
  /** 90 ms: a new voiced note starts uncorrected so the natural scoop survives. */
  private static final int ATTACK_FRAMES = RATE * 9 / 100;
  private static final double LIMIT = Math.pow(2, .6 / 12);
  private static final double MELODY_RANGE_SEMITONES = 4;
  private final float[] history = new float[CAPACITY];
  private final float[] window = new float[SPAN + 1];
  private int head;
  private double phase, ratio = 1, desiredRatio = 1, wet, desiredWet;
  private double note = Double.NaN;
  private volatile int melodyNote = -1;
  private double retuneMs = 40, limitSemitones = .6, strength = 1;
  private double center = Double.NaN, lastUpdate = -1;
  private double ratioSamples = RATE * .04;
  private int attackFrames;

  public ChromaticPitchCorrector() {
    for (int i = 0; i <= SPAN; i++)
      window[i] = (float) (.5 - .5 * Math.cos(2 * Math.PI * i / SPAN));
  }

  /**
   * Sets the melody note sounding at the current playback position, or -1 for none.
   *
   * <p>Clearing the note immediately returns to chromatic snapping; it never leaves a stale
   * target pulling breaths or talking.
   */
  public void melody(int noteNumber) {
    melodyNote = noteNumber >= 0 && noteNumber <= 127 ? noteNumber : -1;
  }

  /**
   * Applies a preset. Retune is the centre-following time in milliseconds (0 snaps), maximum
   * cents bounds every shift, and strength is the user's 0-1 correction amount.
   */
  public void configure(double retuneMilliseconds, double maximumCents, double correctionStrength) {
    retuneMs = Double.isFinite(retuneMilliseconds)
        ? Math.max(0, Math.min(200, retuneMilliseconds)) : 40;
    limitSemitones = Double.isFinite(maximumCents)
        ? Math.max(0, Math.min(400, maximumCents)) / 100 : .6;
    strength = Double.isFinite(correctionStrength)
        ? Math.max(0, Math.min(1, correctionStrength)) : 1;
    // A hard snap still glides for 2 ms so a ratio change cannot click; the gentlest preset
    // keeps a 19 ms glide instead of the legacy fixed 40 ms.
    ratioSamples =
        Math.max(RATE * .002, Math.min(RATE * .04, Math.max(retuneMs, 0) * .35 * RATE / 1000));
  }

  /** Uncertain or stale estimates relax to unshifted, equally delayed input. */
  public void update(double frequency, double confidence, double rms, long measuredAt, long now) {
    if (!Double.isFinite(frequency)
        || frequency < 70
        || frequency > 1000
        || !Double.isFinite(confidence)
        || confidence < .85
        || confidence > 1
        || !Double.isFinite(rms)
        || rms < .008
        || rms > 1
        || measuredAt < 0
        || now < measuredAt
        || now - measuredAt > 300) {
      desiredRatio = 1;
      desiredWet = 0;
      note = Double.NaN;
      center = Double.NaN;
      return;
    }
    double detected = 69 + 12 * Math.log(frequency / 440) / Math.log(2);
    if (melodyNote >= 0) {
      // Octave equivalence: a male/female singer an octave off the written melody still has a
      // nearby target. Anything beyond the range is treated as a deliberate harmony.
      double target = melodyNote + 12 * Math.rint((detected - melodyNote) / 12);
      if (Math.abs(target - detected) <= MELODY_RANGE_SEMITONES) {
        if (!Double.isFinite(center)) {
          center = detected;
          attackFrames = ATTACK_FRAMES;
        } else {
          double elapsed = lastUpdate < 0 ? 10 : Math.max(1, Math.min(100, now - lastUpdate));
          double follow = retuneMs <= 0 ? 1 : 1 - Math.exp(-elapsed / retuneMs);
          center += follow * (detected - center);
        }
        lastUpdate = now;
        double shift = Math.max(-limitSemitones, Math.min(limitSemitones, target - center));
        desiredRatio = Math.pow(2, shift / 12);
        desiredWet = strength;
        return;
      }
    }
    // Chromatic fallback: a small hysteresis band avoids oscillating adjacent semitones.
    if (!Double.isFinite(note) || Math.abs(detected - note) > .6) note = Math.rint(detected);
    desiredRatio = Math.max(1 / LIMIT, Math.min(LIMIT, Math.pow(2, (note - detected) / 12)));
    desiredWet = strength;
  }

  public boolean hasTarget() {
    return desiredWet != 0;
  }

  public double targetRatio() {
    return desiredRatio;
  }

  public void reset() {
    Arrays.fill(history, 0);
    head = 0;
    phase = 0;
    ratio = desiredRatio = 1;
    wet = desiredWet = 0;
    note = Double.NaN;
    center = Double.NaN;
    lastUpdate = -1;
    attackFrames = 0;
  }

  private float read(double delay) {
    double position = head - delay;
    if (position < 0) position += CAPACITY;
    int left = (int) position;
    double fraction = position - left;
    return (float) (history[left] + fraction * (history[(left + 1) % CAPACITY] - history[left]));
  }

  /** Two faded delay taps consume and produce the same fixed number of frames. */
  public void process(float[] samples) {
    if (samples == null || samples.length > 1440) throw new IllegalArgumentException();
    for (int i = 0; i < samples.length; i++) {
      history[head] = Float.isFinite(samples[i]) ? Math.max(-1, Math.min(1, samples[i])) : 0;
      ratio += (desiredRatio - ratio) / ratioSamples;
      double ramp = attackFrames <= 0 ? 1 : 1 - attackFrames / (double) ATTACK_FRAMES;
      if (attackFrames > 0) attackFrames--;
      wet += (desiredWet * ramp - wet) / (RATE * .01);
      double second = phase + .5;
      if (second >= 1) second -= 1;
      double index = phase * SPAN;
      int left = (int) index;
      double weight = window[left] + (index - left) * (window[left + 1] - window[left]);
      double shifted =
          read(BASE + phase * SPAN) * weight + read(BASE + second * SPAN) * (1 - weight);
      double dry = read(BASE + SPAN / 2.0);
      double value = dry + wet * (shifted - dry);
      samples[i] = (float) Math.max(-.9, Math.min(.9, value));
      phase += (1 - ratio) / SPAN;
      if (phase < 0) phase += 1;
      else if (phase >= 1) phase -= 1;
      head = (head + 1) % CAPACITY;
    }
  }
}
