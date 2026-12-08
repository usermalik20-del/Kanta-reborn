package ph.kanta.reborn.core;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Host-JVM regressions for role-aware duet melody lanes. The fixtures are synthetic MIDI files,
 * so the checks prove the assignment rule rather than a particular song.
 */
public final class MelodyLanesRegressionTests {
  private static int checks;

  private static void check(boolean condition, String label) {
    checks++;
    if (!condition) throw new AssertionError("Melody lanes: " + label);
  }

  /** Minimal MIDI writer: 1000 ticks per quarter at 120 bpm, so 2 ticks = 1 ms. */
  private static final class TrackWriter {
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private long last;

    TrackWriter name(String value) {
      byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
      event(0, 0xff, 0x03, bytes.length);
      body.write(bytes, 0, bytes.length);
      return this;
    }

    TrackWriter text(long tick, String value) {
      byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
      event(tick, 0xff, 0x01, bytes.length);
      body.write(bytes, 0, bytes.length);
      return this;
    }

    TrackWriter note(long startTick, long endTick, int channel, int note) {
      event(startTick, 0x90 | channel, note, 100);
      event(endTick, 0x80 | channel, note, 0);
      return this;
    }

    private void event(long tick, int... bytes) {
      long delta = tick - last;
      int value = (int) delta;
      int buffer = value & 0x7f;
      while ((value >>>= 7) != 0) buffer = (buffer << 8) | 0x80 | (value & 0x7f);
      for (;;) {
        body.write(buffer & 0xff);
        if ((buffer & 0x80) == 0) break;
        buffer >>>= 8;
      }
      for (int b : bytes) body.write(b);
      last = tick;
    }

    byte[] finish() {
      event(last, 0xff, 0x2f, 0x00);
      return body.toByteArray();
    }
  }

  private static byte[] midi(TrackWriter... tracks) throws Exception {
    ByteArrayOutputStream file = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(file);
    out.writeBytes("MThd");
    out.writeInt(6);
    out.writeShort(1);
    out.writeShort(tracks.length);
    out.writeShort(1000);
    for (TrackWriter track : tracks) {
      byte[] body = track.finish();
      out.writeBytes("MTrk");
      out.writeInt(body.length);
      out.write(body);
    }
    return file.toByteArray();
  }

  public static int run() throws Exception {
    checks = 0;

    // Track order must not decide the role: S1's notes live on the second track, S2's on the
    // first. The cue timing, not the file order, must assign the lanes.
    MidiLyrics.Document swapped =
        MidiLyrics.decode(
            midi(
                new TrackWriter().name("Melody").note(2000, 4000, 0, 62),
                new TrackWriter().name("Melody").note(0, 2000, 1, 60),
                new TrackWriter()
                    .name("Words")
                    .text(0, "{duet:S1}First")
                    .text(2000, "{duet:S2}Second")));
    MelodyLanes lanes = MelodyLanes.extract(swapped);
    check(lanes.laneAware, "cue evidence assigned two melody tracks");
    check(lanes.noteAt(DuetTag.SingerRole.S1, 500) == 60, "S1 lane follows the S1 track");
    check(lanes.noteAt(DuetTag.SingerRole.S2, 1500) == 62, "S2 lane follows the S2 track");
    check(lanes.noteAt(DuetTag.SingerRole.S1, 1500) == -1, "S1 lane is silent while S2 sings");
    check(lanes.noteAt(DuetTag.SingerRole.S2, 500) == -1, "S2 lane is silent while S1 sings");
    check(lanes.noteAt(DuetTag.SingerRole.BOTH, 500) == 60, "unison focus reads the S1 lane");
    // Scoring keeps its existing refusal: no second melody target is invented for a duet.
    check(!MelodyTarget.extract(swapped).available(), "scoring still refuses two candidates");
    check(MelodyTarget.extractGuide(swapped).available(), "visual guide still has a target");

    // Files without duet cues cannot prove the mapping; both lanes share the guide target.
    MidiLyrics.Document untagged =
        MidiLyrics.decode(
            midi(
                new TrackWriter().name("Melody").note(0, 2000, 0, 60),
                new TrackWriter().name("Melody").note(2000, 4000, 1, 72),
                new TrackWriter().name("Words").text(0, "First").text(2000, "Second")));
    lanes = MelodyLanes.extract(untagged);
    check(!lanes.laneAware, "no duet cues means no lane claim");
    check(lanes.noteAt(DuetTag.SingerRole.S1, 500) == 60, "fallback guide note");
    check(lanes.noteAt(DuetTag.SingerRole.S2, 500) == 60, "both roles share the fallback");

    // A normal single-melody song keeps exactly one target for every role.
    MidiLyrics.Document single =
        MidiLyrics.decode(
            midi(
                new TrackWriter().name("Melody").note(0, 2000, 0, 60),
                new TrackWriter().name("Words").text(0, "{duet:S1}First")));
    lanes = MelodyLanes.extract(single);
    check(!lanes.laneAware && lanes.available(), "single melody is a shared lane");
    check(lanes.noteAt(DuetTag.SingerRole.S2, 500) == 60, "shared lane serves both roles");

    // Equal evidence on both tracks is not proof: fall back instead of guessing.
    MidiLyrics.Document tie =
        MidiLyrics.decode(
            midi(
                new TrackWriter().name("Melody").note(0, 2000, 0, 60).note(2000, 4000, 0, 62),
                new TrackWriter().name("Melody").note(0, 2000, 1, 72).note(2000, 4000, 1, 74),
                new TrackWriter()
                    .name("Words")
                    .text(0, "{duet:S1;cue=OVERLAP;dur=4000}Both")
                    .text(0, "{duet:S2;cue=OVERLAP;dur=4000}Both")));
    lanes = MelodyLanes.extract(tie);
    check(!lanes.laneAware, "ambiguous evidence does not invent lanes");

    // No document or no candidates stays unavailable, never throwing.
    check(!MelodyLanes.extract(null).available(), "null document is unavailable");
    MidiLyrics.Document empty = MidiLyrics.decode(midi(new TrackWriter().name("Words").text(0, "Hi")));
    check(!MelodyLanes.extract(empty).available(), "no melody candidate is unavailable");
    check(
        MelodyLanes.extract(empty).unavailable.equals("No single labelled melody in this MIDI"),
        "reason names the missing melody");

    return checks;
  }

  public static void main(String[] args) throws Exception {
    System.out.println("Melody lanes regressions: " + run() + " checks passed");
  }
}
