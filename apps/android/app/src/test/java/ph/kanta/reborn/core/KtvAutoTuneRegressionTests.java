package ph.kanta.reborn.core;

import java.util.Arrays;

/**
 * Host-JVM regressions for the KTV vocal chain: melody-guided correction, vibrato preservation,
 * chromatic fallback, attack bypass, the channel strip and preset wiring.
 *
 * <p>Every check uses synthetic tones, so it proves the DSP arithmetic and the safety bounds.
 * It cannot prove how a voice sounds on a device; that remains a device-acceptance item.
 */
public final class KtvAutoTuneRegressionTests {
  private static final int RATE = 48000;
  private static int checks;

  private static void check(boolean condition, String label) {
    checks++;
    if (!condition) throw new AssertionError(label);
  }

  private static float[] tone(int frames, double centerHz, double vibratoCents, double vibratoHz) {
    float[] out = new float[frames];
    double phase = 0;
    for (int i = 0; i < frames; i++) {
      double hz =
          centerHz
              * Math.pow(
                  2, vibratoCents * Math.sin(2 * Math.PI * vibratoHz * i / RATE) / 1200.0);
      out[i] = (float) (.2 * Math.sin(phase));
      phase = (phase + 2 * Math.PI * hz / RATE) % (2 * Math.PI);
    }
    return out;
  }

  /** Renders through the tuner, feeding the estimate the real capture path would provide. */
  private static float[] render(
      float[] input,
      ChromaticPitchCorrector tuner,
      double centerHz,
      double vibratoCents,
      double vibratoHz) {
    float[] out = input.clone();
    float[] block = new float[480];
    for (int start = 0; start + block.length <= out.length; start += block.length) {
      double seconds = (start + block.length / 2) / (double) RATE;
      double hz =
          centerHz
              * Math.pow(
                  2, vibratoCents * Math.sin(2 * Math.PI * vibratoHz * seconds) / 1200.0);
      long now = start * 1000L / RATE;
      tuner.update(hz, .99, .1, now, now);
      System.arraycopy(out, start, block, 0, block.length);
      tuner.process(block);
      System.arraycopy(block, 0, out, start, block.length);
    }
    return out;
  }

  private static double[] cents(float[] signal, int start, int windows, int hop, double reference) {
    DryPitchDetector detector = new DryPitchDetector();
    double[] values = new double[windows];
    for (int i = 0; i < windows; i++) {
      float[] frame =
          Arrays.copyOfRange(
              signal, start + i * hop, start + i * hop + DryPitchDetector.FRAME_SIZE);
      DryPitchDetector.Pitch pitch = detector.detect(frame, RATE);
      values[i] =
          pitch == null
              ? Double.NaN
              : 1200 * Math.log(pitch.frequencyHz / reference) / Math.log(2);
    }
    return values;
  }

  private static double mean(double[] values) {
    double sum = 0;
    int count = 0;
    for (double value : values) {
      if (!Double.isFinite(value)) continue;
      sum += value;
      count++;
    }
    return count == 0 ? Double.NaN : sum / count;
  }

  private static double deviation(double[] values) {
    double average = mean(values);
    double sum = 0;
    int count = 0;
    for (double value : values) {
      if (!Double.isFinite(value)) continue;
      sum += (value - average) * (value - average);
      count++;
    }
    return count == 0 ? Double.NaN : Math.sqrt(sum / count);
  }

  private static float[] biquadTone(KtvAutoTunePreset preset, double hz, double amplitude) {
    KtvVocalChannel channel = new KtvVocalChannel();
    channel.configure(preset);
    float[] block = new float[480];
    double phase = 0;
    for (int blockIndex = 0; blockIndex < 200; blockIndex++) {
      for (int i = 0; i < block.length; i++) {
        block[i] = (float) (amplitude * Math.sin(phase));
        phase = (phase + 2 * Math.PI * hz / RATE) % (2 * Math.PI);
      }
      channel.process(block);
    }
    float[] last = new float[4800];
    for (int blockIndex = 0; blockIndex < 10; blockIndex++) {
      for (int i = 0; i < block.length; i++) {
        block[i] = (float) (amplitude * Math.sin(phase));
        phase = (phase + 2 * Math.PI * hz / RATE) % (2 * Math.PI);
      }
      channel.process(block);
      System.arraycopy(block, 0, last, blockIndex * block.length, block.length);
    }
    return last;
  }

  /** Autocorrelation pitch over a short window; short enough to see the attack ramp. */
  private static double pitchHz(float[] samples, int start, int length) {
    int minLag = RATE / 1000, maxLag = RATE / 70;
    double best = -1;
    int bestLag = minLag;
    double[] correlation = new double[maxLag + 2];
    for (int lag = minLag; lag <= maxLag; lag++) {
      double sum = 0;
      for (int i = 0; i < length - maxLag; i++)
        sum += samples[start + i] * samples[start + i + lag];
      correlation[lag] = sum;
      if (sum > best) {
        best = sum;
        bestLag = lag;
      }
    }
    double left = correlation[bestLag - 1], centre = correlation[bestLag];
    double right = correlation[bestLag + 1];
    double denominator = left - 2 * centre + right;
    double offset = denominator == 0 ? 0 : .5 * (left - right) / denominator;
    return RATE / (bestLag + offset);
  }

  private static double rms(float[] samples) {
    double energy = 0;
    for (float value : samples) energy += value * value;
    return Math.sqrt(energy / samples.length);
  }

  private static double gainDb(float[] samples, double amplitude) {
    return 20 * Math.log10(rms(samples) / (amplitude / Math.sqrt(2)));
  }

  public static int run() {
    checks = 0;

    // The preset table is product data: names, retune speeds, space identities and wet amounts.
    check(KtvAutoTunePreset.KTV_AI_NATURAL.label().equals("KTV AI Natural"), "preset label");
    check(KtvAutoTunePreset.KTV_AI_NATURAL.retuneMs() == 35, "natural retune");
    check(KtvAutoTunePreset.HARD_AUTOTUNE.retuneMs() == 0, "hard retune is instant");
    check(KtvAutoTunePreset.KTV_GRAND_HALL.retuneMs() == 55, "hall retune is gentlest");
    check(!KtvAutoTunePreset.OFF.enabled(), "off preset bypasses");
    check(
        KtvAutoTunePreset.KTV_AI_NATURAL.space() == VocalMonitorEffects.Mode.HALL
            && Math.abs(KtvAutoTunePreset.KTV_AI_NATURAL.reverbWet() - .28f) < 1e-6,
        "natural preset space");
    check(
        KtvAutoTunePreset.WESING_STUDIO_POP.space() == VocalMonitorEffects.Mode.PLATE_REVERB,
        "studio pop space");
    check(
        KtvAutoTunePreset.forLabel("  Hard Auto-Tune ") == KtvAutoTunePreset.HARD_AUTOTUNE,
        "preset label round trip");
    check(KtvAutoTunePreset.forLabel("nonsense") == KtvAutoTunePreset.OFF, "unknown label is off");

    // A melody note 45 cents above a flat singer must pull the centre to the note and leave the
    // 5.5 Hz vibrato riding on top, rather than flattening the voice.
    int frames = RATE * 4;
    double flat = 440 * Math.pow(2, -45 / 1200.0);
    ChromaticPitchCorrector tuner = new ChromaticPitchCorrector();
    tuner.configure(KtvAutoTunePreset.KTV_AI_NATURAL.retuneMs(), 100, 1);
    tuner.melody(69);
    float[] vibrato = tone(frames, flat, 40, 5.5);
    double[] inputCents = cents(vibrato, 0, 24, 1024, 440);
    float[] corrected = render(vibrato, tuner, flat, 40, 5.5);
    double[] outputCents = cents(corrected, RATE * 2, 24, 1024, 440);
    check(Math.abs(mean(outputCents)) < 12, "melody lock reached the note: " + mean(outputCents));
    check(
        deviation(outputCents) > deviation(inputCents) * .45,
        "vibrato was preserved: in " + deviation(inputCents) + " out " + deviation(outputCents));
    check(Math.abs(mean(inputCents) + 45) < 12, "fixture centre stayed flat");

    // No melody reference: chromatic snapping, unchanged from the legacy corrector.
    tuner = new ChromaticPitchCorrector();
    tuner.configure(40, 60, 1);
    tuner.melody(-1);
    float[] steady = render(tone(RATE * 3, flat, 0, 0), tuner, flat, 0, 0);
    double chromatic = mean(cents(steady, RATE * 2, 8, 1024, 440));
    check(Math.abs(chromatic) < 8, "chromatic fallback snapped to 440: " + chromatic);

    // An intentional harmony outside the melody range must not be dragged to the melody.
    tuner = new ChromaticPitchCorrector();
    tuner.configure(35, 100, 1);
    tuner.melody(76); // E5, seven semitones above A4
    float[] harmony = render(tone(RATE * 3, flat, 0, 0), tuner, flat, 0, 0);
    double harmonyCents = mean(cents(harmony, RATE * 2, 8, 1024, 440));
    check(Math.abs(harmonyCents) < 8, "far harmony fell back to chromatic: " + harmonyCents);

    // Octave equivalence: an A3 melody note still corrects a singer an octave above.
    tuner = new ChromaticPitchCorrector();
    tuner.configure(35, 100, 1);
    tuner.melody(57); // A3
    float[] octave = render(tone(RATE * 3, flat, 0, 0), tuner, flat, 0, 0);
    double octaveCents = mean(cents(octave, RATE * 2, 8, 1024, 440));
    check(Math.abs(octaveCents) < 8, "octave-equivalent target corrected to 440: " + octaveCents);

    // Strength 0 is a bypass: the voice keeps its own pitch (the fixed delay only).
    tuner = new ChromaticPitchCorrector();
    tuner.configure(35, 100, 0);
    tuner.melody(69);
    float[] bypass = render(tone(RATE * 3, flat, 0, 0), tuner, flat, 0, 0);
    double bypassCents = mean(cents(bypass, RATE * 2, 8, 1024, 440));
    check(Math.abs(bypassCents + 45) < 8, "zero strength left the pitch alone: " + bypassCents);

    // A new voiced note starts nearly uncorrected and reaches the target within a few hundred
    // milliseconds; the attack bypass must not leave the note permanently off.
    tuner = new ChromaticPitchCorrector();
    tuner.configure(35, 100, 1);
    tuner.melody(69);
    float[] attack = render(tone(RATE, flat, 0, 0), tuner, flat, 0, 0);
    double early = 1200 * Math.log(pitchHz(attack, 2600, 2048) / 440) / Math.log(2);
    double settled = 1200 * Math.log(pitchHz(attack, RATE * 3 / 4, 4096) / 440) / Math.log(2);
    check(Math.abs(settled) < 15, "attack settled on the note: " + settled);
    check(
        Math.abs(early) > Math.abs(settled) + 5,
        "attack bypass left the onset less corrected: early " + early + " settled " + settled);

    // A cleared melody note returns to chromatic snapping instead of a stale target.
    tuner = new ChromaticPitchCorrector();
    tuner.configure(0, 100, 1);
    tuner.melody(69);
    render(tone(4800, flat, 0, 0), tuner, flat, 0, 0);
    tuner.melody(-1);
    float[] cleared = render(tone(RATE * 3, flat, 0, 0), tuner, flat, 0, 0);
    double clearedCents = mean(cents(cleared, RATE * 2, 8, 1024, 440));
    check(Math.abs(clearedCents) < 8, "cleared melody note returned to chromatic: " + clearedCents);

    // Channel strip: the compressor pulls loud input down, and quiet input gets only makeup.
    float[] loud = biquadTone(KtvAutoTunePreset.KTV_AI_NATURAL, 200, .5);
    float[] quiet = biquadTone(KtvAutoTunePreset.KTV_AI_NATURAL, 200, .0316);
    double loudGain = gainDb(loud, .5), quietGain = gainDb(quiet, .0316);
    check(loudGain < -2, "compressor reduced loud input: " + loudGain);
    check(Math.abs(quietGain - 1.5) < 1.5, "quiet input stayed near makeup gain: " + quietGain);
    check(loudGain < quietGain - 3, "loud and quiet voices were levelled");

    // Presence EQ: low-level tones see the shelf/peak curve without compressor movement.
    double mud = gainDb(biquadTone(KtvAutoTunePreset.KTV_AI_NATURAL, 280, .01), .01);
    double presence = gainDb(biquadTone(KtvAutoTunePreset.KTV_AI_NATURAL, 3200, .01), .01);
    double air = gainDb(biquadTone(KtvAutoTunePreset.KTV_AI_NATURAL, 12000, .01), .01);
    check(Math.abs(mud - 1.5) < 1.5, "mud cut kept its expected level: " + mud);
    check(presence > 5.5 && presence < 8.5, "presence lift: " + presence);
    check(air > 6 && air < 9, "air shelf lift: " + air);

    // De-esser listens to the sibilance band only.
    KtvVocalChannel channel = new KtvVocalChannel();
    channel.configure(KtvAutoTunePreset.HARD_AUTOTUNE);
    float[] hiss = new float[480];
    for (int block = 0; block < 120; block++) {
      double phase = block * 480 * 2 * Math.PI * 6500 / RATE;
      for (int i = 0; i < hiss.length; i++)
        hiss[i] = (float) (.4 * Math.sin(phase + 2 * Math.PI * 6500 * i / RATE));
      channel.process(hiss);
    }
    check(channel.deEsserReductionDb() > 2, "de-esser reacted to sibilance");
    channel.reset();
    float[] vowel = new float[480];
    for (int block = 0; block < 120; block++) {
      double phase = block * 480 * 2 * Math.PI * 200 / RATE;
      for (int i = 0; i < vowel.length; i++)
        vowel[i] = (float) (.4 * Math.sin(phase + 2 * Math.PI * 200 * i / RATE));
      channel.process(vowel);
    }
    check(channel.deEsserReductionDb() == 0, "de-esser ignored a vowel band");

    // Hostile blocks never escape bounded, and reset clears every detector.
    float[] hostile = new float[480];
    Arrays.fill(hostile, Float.POSITIVE_INFINITY);
    hostile[1] = Float.NaN;
    hostile[2] = Float.MAX_VALUE;
    hostile[3] = -Float.MAX_VALUE;
    channel.process(hostile);
    for (float value : hostile) check(Float.isFinite(value) && Math.abs(value) <= .9f,
        "channel emitted a nonfinite or unbounded sample");
    channel.reset();
    check(channel.compressorReductionDb() == 0 && channel.deEsserReductionDb() == 0,
        "channel reset cleared detectors");

    // Space control keeps one reverb engine but applies preset wet and pre-delay.
    VocalMonitorEffects effects = new VocalMonitorEffects();
    effects.space(VocalMonitorEffects.Mode.PLATE_REVERB, .22f, 25f);
    check(Math.abs(effects.wetMix() - .22f) < 1e-6, "preset wet applied");
    float[] impulse = new float[480];
    impulse[0] = .5f;
    effects.process(impulse);
    check(Math.abs(impulse[0] - .5f) < 1e-6, "pre-delay left the dry voice aligned");
    float[] tail = new float[480];
    effects.process(tail);
    double energy = 0;
    for (float value : tail) energy += value * value;
    check(energy > 0, "reverb tail exists after the impulse");

    return checks;
  }

  public static void main(String[] args) {
    System.out.println("KTV auto-tune regressions: " + run() + " checks passed");
  }
}
