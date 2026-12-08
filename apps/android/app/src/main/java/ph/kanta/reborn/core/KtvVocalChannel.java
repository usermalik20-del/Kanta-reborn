package ph.kanta.reborn.core;

/**
 * The KTV vocal channel strip that follows the pitch stage: compressor, presence EQ, de-esser.
 * Space (reverb) stays in {@link VocalMonitorEffects}, so exactly one reverb engine exists.
 *
 * <p>Framework-free and allocation-free: it is constructed on the monitor worker, configured
 * only through immutable preset values, and processed on the monitor's audio loop. Every filter
 * state is bounded, and sanitising happens before the first gain stage.
 */
public final class KtvVocalChannel {
  static final int RATE = 48000;

  /** Thresholds and times from the KTV channel-strip specification. */
  private static final double COMPRESSOR_THRESHOLD_DB = -18;

  private static final double COMPRESSOR_ATTACK = 1 - Math.exp(-1 / (RATE * .008));
  private static final double COMPRESSOR_RELEASE = 1 - Math.exp(-1 / (RATE * .090));
  private static final double DE_ESSER_THRESHOLD_DB = -30;
  private static final double DE_ESSER_ATTACK = 1 - Math.exp(-1 / (RATE * .001));
  private static final double DE_ESSER_RELEASE = 1 - Math.exp(-1 / (RATE * .040));
  private static final double DE_ESSER_MAX_REDUCTION_DB = 8;

  private final Biquad mud = new Biquad();
  private final Biquad presence = new Biquad();
  private final Biquad air = new Biquad();
  private final Biquad sibilance = new Biquad();

  private double compressorRatio = 3.5f, makeupGain = Math.pow(10, 4 / 20.0);
  private KtvAutoTunePreset configured;
  private double envelope, reductionDb;
  private double sibilanceEnvelope, deEsserReductionDb;

  public KtvVocalChannel() {
    mud.peak(280, 1.2, -2.5);
    presence.peak(3200, 1.0, 3.0);
    sibilance.bandPass(6400, 1.4);
  }

  /** Applies a preset. Repeated calls with the same preset are cheap and idempotent. */
  public void configure(KtvAutoTunePreset preset) {
    if (preset == null) throw new IllegalArgumentException();
    if (preset == configured) return;
    configured = preset;
    compressorRatio = Math.max(1, preset.compressorRatio());
    makeupGain = Math.pow(10, preset.makeupGainDb() / 20.0);
    air.highShelf(9500, preset.airGainDb());
  }

  /** Clears every filter and level detector; a monitor restart never inherits a tail or duck. */
  public void reset() {
    configured = null;
    mud.reset();
    presence.reset();
    air.reset();
    sibilance.reset();
    envelope = 0;
    reductionDb = 0;
    sibilanceEnvelope = 0;
    deEsserReductionDb = 0;
  }

  /** Last compressor gain reduction in dB (0 = no reduction), for diagnostics and tests. */
  public double compressorReductionDb() {
    return reductionDb;
  }

  /** Last de-esser gain reduction in dB (0 = no reduction), for diagnostics and tests. */
  public double deEsserReductionDb() {
    return deEsserReductionDb;
  }

  /** Processes one block in place; callers must not share the array with another thread. */
  public void process(float[] samples) {
    if (samples == null) throw new IllegalArgumentException();
    for (int i = 0; i < samples.length; i++) samples[i] = sample(samples[i]);
  }

  private float sample(float raw) {
    double input = Float.isFinite(raw) ? Math.max(-1, Math.min(1, raw)) : 0;

    // Compressor: peak detector, hard knee, bounded gain reduction.
    double level = Math.abs(input);
    double coefficient = level > envelope ? COMPRESSOR_ATTACK : COMPRESSOR_RELEASE;
    envelope += coefficient * (level - envelope);
    double envelopeDb = 20 * Math.log10(Math.max(envelope, 1e-9));
    double reduction =
        envelopeDb > COMPRESSOR_THRESHOLD_DB
            ? (envelopeDb - COMPRESSOR_THRESHOLD_DB) * (1 - 1 / compressorRatio)
            : 0;
    reductionDb = reduction;
    double compressed = input * Math.pow(10, -reductionDb / 20.0) * makeupGain;

    // Presence chain: mud cut, 3.2 kHz lift, preset air shelf.
    double shaped = air.process(3, presence.process(2, mud.process(1, compressed)));

    // De-esser: the detector listens only to the sibilance band, so vowels are untouched.
    double band = sibilance.process(4, shaped);
    double bandLevel = Math.abs(band);
    double bandCoefficient = bandLevel > sibilanceEnvelope ? DE_ESSER_ATTACK : DE_ESSER_RELEASE;
    sibilanceEnvelope += bandCoefficient * (bandLevel - sibilanceEnvelope);
    double bandDb = 20 * Math.log10(Math.max(sibilanceEnvelope, 1e-9));
    double deEsser =
        bandDb > DE_ESSER_THRESHOLD_DB
            ? Math.min(DE_ESSER_MAX_REDUCTION_DB, (bandDb - DE_ESSER_THRESHOLD_DB) * .75)
            : 0;
    deEsserReductionDb = deEsser;
    shaped *= Math.pow(10, -deEsserReductionDb / 20.0);

    if (!Double.isFinite(shaped)) {
      reset();
      shaped = input;
    }
    return (float) Math.max(-.9, Math.min(.9, shaped));
  }

  /**
   * A direct-form II transposed biquad. Stages are numbered so each one keeps its own state
   * inside the channel.
   */
  private static final class Biquad {
    private double b0 = 1, b1, b2, a1, a2;
    private final double[] z1 = new double[5], z2 = new double[5];

    void peak(double frequency, double q, double gainDb) {
      double a = Math.pow(10, gainDb / 40), w = 2 * Math.PI * frequency / RATE;
      double alpha = Math.sin(w) / (2 * q), cosine = Math.cos(w);
      normalise(1 + alpha * a, -2 * cosine, 1 - alpha * a, 1 + alpha / a, -2 * cosine,
          1 - alpha / a);
    }

    void highShelf(double frequency, double gainDb) {
      double a = Math.pow(10, gainDb / 40), w = 2 * Math.PI * frequency / RATE;
      double cosine = Math.cos(w), sine = Math.sin(w);
      double alpha = sine / 2 * Math.sqrt(2), root = 2 * Math.sqrt(a) * alpha;
      normalise(
          a * ((a + 1) + (a - 1) * cosine + root),
          -2 * a * ((a - 1) + (a + 1) * cosine),
          a * ((a + 1) + (a - 1) * cosine - root),
          (a + 1) - (a - 1) * cosine + root,
          2 * ((a - 1) - (a + 1) * cosine),
          (a + 1) - (a - 1) * cosine - root);
    }

    void bandPass(double frequency, double q) {
      double w = 2 * Math.PI * frequency / RATE, alpha = Math.sin(w) / (2 * q);
      normalise(alpha, 0, -alpha, 1 + alpha, -2 * Math.cos(w), 1 - alpha);
    }

    private void normalise(
        double nb0, double nb1, double nb2, double a0, double a1Value, double a2Value) {
      b0 = nb0 / a0;
      b1 = nb1 / a0;
      b2 = nb2 / a0;
      a1 = a1Value / a0;
      a2 = a2Value / a0;
    }

    double process(int stage, double input) {
      double output = b0 * input + z1[stage];
      z1[stage] = b1 * input - a1 * output + z2[stage];
      z2[stage] = b2 * input - a2 * output;
      return output;
    }

    void reset() {
      java.util.Arrays.fill(z1, 0);
      java.util.Arrays.fill(z2, 0);
    }
  }
}
