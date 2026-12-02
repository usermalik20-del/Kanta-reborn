package ph.kanta.reborn.core;

import java.util.ArrayList;
import java.util.List;

/** Host-JVM checks for the shared lyric-animation math. No Android framework dependency. */
public final class LyricWordAnimationRegressionTests {

  private LyricWordAnimationRegressionTests() {}

  private static void check(boolean yes, String message) {
    if (!yes) throw new AssertionError(message);
  }

  public static int run() {
    int checks = 0;

    List<MidiLyrics.Fragment> fragments = new ArrayList<>();
    fragments.add(new MidiLyrics.Fragment(0L, 2));
    fragments.add(new MidiLyrics.Fragment(1000L, 5));
    MidiLyrics.Cue cue = new MidiLyrics.Cue(0L, "Hello", fragments);

    check(LyricWordAnimation.highlightedCharacters(null, 0L) == 0f, "Null cue highlight");
    checks++;
    check(
        Math.abs(LyricWordAnimation.highlightedCharacters(cue, -10L) - 0f) < 1e-4f,
        "Pre-cue highlight");
    checks++;
    check(
        Math.abs(LyricWordAnimation.highlightedCharacters(cue, 0L) - 2f) < 1e-4f,
        "First fragment is source-timed");
    checks++;
    check(
        Math.abs(LyricWordAnimation.highlightedCharacters(cue, 500L) - 3.5f) < 1e-4f,
        "Long fragment fills smoothly instead of popping");
    checks++;
    check(
        Math.abs(LyricWordAnimation.highlightedCharacters(cue, 1000L) - 5f) < 1e-4f,
        "Second fragment completes");
    checks++;
    check(
        Math.abs(LyricWordAnimation.highlightedCharacters(cue, 6000L) - 5f) < 1e-4f,
        "Highlight cannot exceed the line");
    checks++;

    int[] first = LyricWordAnimation.activeFragment(cue, 500L);
    check(first[0] == 0 && first[1] == 2, "Active fragment is the first source fragment");
    checks++;
    int[] second = LyricWordAnimation.activeFragment(cue, 1500L);
    check(second[0] == 2 && second[1] == 5, "Active fragment advances at the source boundary");
    checks++;
    int[] none = LyricWordAnimation.activeFragment(cue, -5L);
    check(none[0] == 0 && none[1] == 0, "No active fragment before the line");
    checks++;

    MidiLyrics.Cue plain = new MidiLyrics.Cue(0L, "No fragments", new ArrayList<>());
    check(LyricWordAnimation.highlightedCharacters(plain, 0L) == 0f, "No-fragment line");
    checks++;

    long now = 1_000_000L;
    check(LyricWordAnimation.pitchEnergy(0f, now, now) == 0f, "No pitch estimate");
    checks++;
    check(
        LyricWordAnimation.pitchEnergy(440f, now - 2000L, now) == 0f,
        "Stale pitch estimate decays to zero");
    checks++;
    check(
        LyricWordAnimation.pitchEnergy(5000f, now, now) == 0f,
        "Out-of-band pitch cannot drive energy");
    checks++;
    check(
        LyricWordAnimation.pitchEnergy(440f, now, now) > 0.5f,
        "Recent vocal pitch produces energy");
    checks++;

    // Ping-pong slots: two fixed rows, alternating assignment, pre-swap lookahead.
    int[] starts = {0, 10_000, 20_000, 30_000, 40_000};

    LyricWordAnimation.PingPongSlots leadIn = LyricWordAnimation.pingPong(starts, -1, -500L);
    check(leadIn.topIndex == 0 && leadIn.bottomIndex == 1 && leadIn.activeIndex == -1,
        "Lead-in preloads the first pair dim so the singer can read ahead");
    checks++;

    LyricWordAnimation.PingPongSlots line0 = LyricWordAnimation.pingPong(starts, 0, 100L);
    check(line0.topIndex == 0 && line0.bottomIndex == 1,
        "Even line 0 sings in the top slot with line 1 preloaded below");
    checks++;

    LyricWordAnimation.PingPongSlots line1Early = LyricWordAnimation.pingPong(starts, 1, 10_500L);
    check(line1Early.topIndex == 0 && line1Early.bottomIndex == 1,
        "Just-finished line stays in the top slot while the next line sings");
    checks++;

    LyricWordAnimation.PingPongSlots line1Hold = LyricWordAnimation.pingPong(starts, 1, 17_900L);
    check(line1Hold.topIndex == 0, "No pre-swap before the lead window opens");
    checks++;

    LyricWordAnimation.PingPongSlots line1Swap = LyricWordAnimation.pingPong(starts, 1, 18_100L);
    check(line1Swap.topIndex == 2 && line1Swap.bottomIndex == 1,
        "Inactive slot pre-swaps to the upcoming line before the sung line ends");
    checks++;

    LyricWordAnimation.PingPongSlots line2Early = LyricWordAnimation.pingPong(starts, 2, 20_500L);
    check(line2Early.topIndex == 2 && line2Early.bottomIndex == 1,
        "Line-boundary swap keeps both slots' text unchanged (no jitter)");
    checks++;

    // Long line: the progress threshold, not the lead window, decides.
    int[] longStarts = {0, 10_000, 30_000};
    LyricWordAnimation.PingPongSlots longHold = LyricWordAnimation.pingPong(longStarts, 1, 25_000L);
    check(longHold.topIndex == 0, "Long line holds the finished line past the 2s lead window");
    checks++;
    LyricWordAnimation.PingPongSlots longSwap = LyricWordAnimation.pingPong(longStarts, 1, 26_100L);
    check(longSwap.topIndex == 2, "Long line pre-swaps at 80% progress");
    checks++;

    LyricWordAnimation.PingPongSlots lastLine = LyricWordAnimation.pingPong(starts, 4, 40_500L);
    check(lastLine.topIndex == 4 && lastLine.bottomIndex == 3,
        "Final line keeps the finished line beside it (no next to preload)");
    checks++;

    int[] twoLines = {0, 10_000};
    check(LyricWordAnimation.pingPong(twoLines, 1, 10_500L).topIndex == 0,
        "Odd final line without a next keeps the finished line");
    checks++;
    check(LyricWordAnimation.pingPong(new int[] {0}, 0, 100L).bottomIndex == -1,
        "Single-line song leaves the bottom slot empty");
    checks++;

    // Alternating-assignment invariant across a full song sweep.
    for (long pos = -2_000L; pos <= 60_000L; pos += 500L) {
      int idx = 0;
      while (idx + 1 < starts.length && pos >= starts[idx + 1]) idx++;
      LyricWordAnimation.PingPongSlots s = LyricWordAnimation.pingPong(starts, idx, pos);
      if (idx % 2 == 0)
        check(s.topIndex == idx, "Even sung line always owns the top slot");
      if (idx % 2 == 1)
        check(s.bottomIndex == idx, "Odd sung line always owns the bottom slot");
      if (s.topIndex >= 0) check(s.topIndex % 2 == 0, "Top slot holds an even line");
      if (s.bottomIndex >= 0) check(s.bottomIndex % 2 == 1, "Bottom slot holds an odd line");
    }
    checks++;

    return checks;
  }
}
