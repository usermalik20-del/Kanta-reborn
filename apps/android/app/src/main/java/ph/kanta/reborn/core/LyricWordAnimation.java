package ph.kanta.reborn.core;

import java.util.List;

/**
 * Pure lyric-animation math shared by the Android stage views.
 *
 * <p>Highlight progression is derived from the source MIDI lyric fragments (no word timing is
 * invented): a fragment boundary is a hard step, and the span between two boundaries is
 * interpolated so a long syllable fills smoothly instead of popping as a whole word.
 *
 * <p>Pitch energy is only a visual energy signal. It never changes the lyric timeline, the
 * playback clock, or scoring; an absent/stale estimate decays to zero so the stage still renders
 * exactly on the source cues when the microphone is off.
 */
public final class LyricWordAnimation {

  private LyricWordAnimation() {}

  /** Number of source-timed characters highlighted at {@code positionMilliseconds}. */
  public static float highlightedCharacters(MidiLyrics.Cue cue, long positionMilliseconds) {
    if (cue == null) return 0f;
    List<MidiLyrics.Fragment> fragments = cue.fragments;
    if (fragments == null || fragments.isEmpty()) return 0f;
    int total = cue.line.length();
    int lastCharacters = 0;
    long lastMilliseconds = cue.milliseconds;
    for (int index = 0; index < fragments.size(); index++) {
      MidiLyrics.Fragment fragment = fragments.get(index);
      int endCharacters = clamp(fragment.endCharacters, 0, total);
      if (fragment.milliseconds <= positionMilliseconds) {
        lastCharacters = endCharacters;
        lastMilliseconds = fragment.milliseconds;
        continue;
      }
      long span = fragment.milliseconds - lastMilliseconds;
      if (span <= 0) return lastCharacters;
      float fraction =
          Math.max(0f, Math.min(1f, (positionMilliseconds - lastMilliseconds) / (float) span));
      return lastCharacters + fraction * (endCharacters - lastCharacters);
    }
    return lastCharacters;
  }

  /**
   * The inactive slot receives the next upcoming line this far into the active
   * line (80%: the finished line stays visible until the singer is nearly done).
   */
  public static final float PRE_SWAP_PROGRESS = 0.8f;
  /** ...or this long before the next line's start timestamp, whichever comes first. */
  public static final long PRE_SWAP_LEAD_MS = 2000L;

  /** Fixed two-slot (ping-pong) assignment for one rendered frame. */
  public static final class PingPongSlots {
    /** Line index in the top slot, -1 when the slot is empty. */
    public int topIndex;
    /** Line index in the bottom slot, -1 when the slot is empty. */
    public int bottomIndex;
    /** Line currently being sung, -1 before the first cue (lead-in). */
    public int activeIndex;
  }

  /**
   * Classic two-line karaoke assignment: even lines always occupy the top slot,
   * odd lines the bottom slot. The sung line owns one slot; the other slot keeps
   * the just-finished line and is pre-swapped to the next upcoming line only
   * when the sung line is nearly finished ({@link #PRE_SWAP_PROGRESS} or
   * {@link #PRE_SWAP_LEAD_MS} before the next cue), so at a line boundary the
   * text on screen never changes - only which slot is lit. Before the first
   * cue, line 0 and line 1 are preloaded dim so the singer can read ahead.
   *
   * @param cueStartMs each cue's start timestamp in the lyric clock
   * @param activeIndex result of the caller's current-cue search (-1 pre-cue)
   * @param positionMs playback position in the same clock
   */
  public static PingPongSlots pingPong(int[] cueStartMs, int activeIndex, long positionMs) {
    PingPongSlots slots = new PingPongSlots();
    slots.activeIndex = activeIndex;
    int n = cueStartMs == null ? 0 : cueStartMs.length;
    if (n == 0) return slots;
    if (activeIndex < 0) {
      // Lead-in: preload the first pair dim; no line is singing yet.
      slots.topIndex = 0;
      slots.bottomIndex = n > 1 ? 1 : -1;
      return slots;
    }
    int active = Math.min(activeIndex, n - 1);
    int next = active + 1 < n ? active + 1 : -1;
    int finished = active - 1;
    boolean preSwap = next >= 0 && nearlyFinished(cueStartMs, active, next, positionMs);
    if (active % 2 == 0) {
      // Even line sings in the top slot; the bottom slot holds the finished
      // line until the pre-swap, then the next upcoming line.
      slots.topIndex = active;
      slots.bottomIndex =
          preSwap ? next : (finished >= 0 ? finished : next);
    } else {
      slots.bottomIndex = active;
      slots.topIndex = preSwap ? next : finished;
    }
    return slots;
  }

  /** True once the active line is close enough to its end to preload the next line. */
  private static boolean nearlyFinished(int[] start, int active, int next, long positionMs) {
    long lineStart = start[active];
    long nextStart = start[next];
    long span = Math.max(1L, nextStart - lineStart);
    if ((positionMs - lineStart) >= (long) (span * PRE_SWAP_PROGRESS)) return true;
    return nextStart - positionMs <= PRE_SWAP_LEAD_MS;
  }

  /**
   * Character range of the fragment currently being sung, as {start, endExclusive}.
   * Returns an empty range when there is no fragment at or before the position.
   */
  public static int[] activeFragment(MidiLyrics.Cue cue, long positionMilliseconds) {
    if (cue == null) return new int[] {0, 0};
    List<MidiLyrics.Fragment> fragments = cue.fragments;
    if (fragments == null || fragments.isEmpty()) return new int[] {0, 0};
    int total = cue.line.length();
    int start = 0;
    int end = 0;
    for (int index = 0; index < fragments.size(); index++) {
      MidiLyrics.Fragment fragment = fragments.get(index);
      if (fragment.milliseconds > positionMilliseconds) break;
      start = end;
      end = clamp(fragment.endCharacters, 0, total);
    }
    return new int[] {start, end};
  }

  /**
   * Visual pitch energy in [0, 1] for a recent microphone estimate.
   *
   * @param pitchHz current estimate, 0 when unavailable
   * @param measuredAtMs elapsed-realtime timestamp of the estimate, 0 when unknown
   * @param nowMs elapsed-realtime now
   */
  public static float pitchEnergy(float pitchHz, long measuredAtMs, long nowMs) {
    if (pitchHz <= 40f || pitchHz > 1500f || measuredAtMs <= 0L) return 0f;
    long age = nowMs - measuredAtMs;
    if (age < 0L || age > 900L) return 0f;
    float freshness = 1f - Math.min(1f, age / 900f);
    float band =
        (float) (Math.log(pitchHz / 80.0) / Math.log(1000.0 / 80.0));
    return Math.max(0f, Math.min(1f, band)) * freshness;
  }

  private static int clamp(int value, int min, int max) {
    return value < min ? min : Math.min(value, max);
  }
}
