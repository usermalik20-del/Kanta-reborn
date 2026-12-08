package ph.kanta.reborn.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Role-aware melody reference for duet songs. Read-only and guide-only: scoring still uses
 * {@link MelodyTarget#extract}, which deliberately refuses an ambiguous multi-track melody.
 *
 * <p>A duet MIDI can carry two melody tracks (one per singer) while its lyric lines are tagged
 * S1/S2. Track names are not reliable, so the lanes are assigned by evidence: whichever track's
 * notes overlap the S1 lyric cues is Singer 1, and the same for Singer 2. When the file cannot
 * prove the assignment — no duet cues, more than two candidates, or a tie — both lanes fall back
 * to the ordinary visual-guide target, so tuning is never worse than before.
 */
public final class MelodyLanes {
  /** Singer 1's melody, or the shared guide target when no lanes exist. */
  public final MelodyTarget s1;
  /** Singer 2's melody, or the same shared guide target. */
  public final MelodyTarget s2;
  /** True only when two distinct melody tracks were proven to belong to the two lyric roles. */
  public final boolean laneAware;
  public final String unavailable;

  private MelodyLanes(MelodyTarget s1, MelodyTarget s2, boolean laneAware, String unavailable) {
    this.s1 = s1;
    this.s2 = s2;
    this.laneAware = laneAware;
    this.unavailable = unavailable;
  }

  public boolean available() {
    return s1 != null && s1.available() || s2 != null && s2.available();
  }

  /**
   * The melody note for a role at a source position, or -1 when that role has nothing sounding.
   *
   * <p>{@link DuetTag.SingerRole#BOTH} accepts either lane. With no proven lanes, both roles read
   * the same guide target.
   */
  public int noteAt(DuetTag.SingerRole role, long positionMs) {
    DuetTag.SingerRole target = role == null ? DuetTag.SingerRole.BOTH : role;
    if (target != DuetTag.SingerRole.S2) {
      int note = noteAt(s1, positionMs);
      if (note >= 0) return note;
    }
    if (target != DuetTag.SingerRole.S1) {
      int note = noteAt(s2, positionMs);
      if (note >= 0) return note;
    }
    return -1;
  }

  private static int noteAt(MelodyTarget target, long positionMs) {
    if (target == null) return -1;
    for (MelodyTarget.Window window : target.windows) {
      if (positionMs < window.start) return -1;
      if (positionMs < window.end) return window.note;
    }
    return -1;
  }

  public static MelodyLanes extract(MidiLyrics.Document document) {
    if (document == null) return unavailable("No melody reference for this audio file");
    List<MidiLyrics.Track> candidates = MelodyTarget.candidates(document);
    if (candidates.isEmpty()) return unavailable("No single labelled melody in this MIDI");
    List<MelodyTarget.Scan> scans = new ArrayList<>();
    List<MidiLyrics.Track> tracks = new ArrayList<>();
    String reason = "";
    for (MidiLyrics.Track candidate : candidates) {
      MelodyTarget.Scan scan = MelodyTarget.scan(document, candidate);
      if (scan.available()) {
        scans.add(scan);
        tracks.add(candidate);
      } else if (reason.isEmpty()) {
        reason = scan.unavailable;
      }
    }
    if (scans.isEmpty()) return unavailable(reason);
    if (scans.size() == 1) {
      MelodyTarget only = target(tracks.get(0), scans.get(0));
      return new MelodyLanes(only, only, false, "");
    }
    MelodyTarget guide = MelodyTarget.extractGuide(document);
    if (scans.size() != 2 || !guide.available() || document.cues.isEmpty())
      return new MelodyLanes(guide, guide, false, guide.unavailable);
    List<long[]> s1Cues = roleIntervals(document.cues, DuetTag.SingerRole.S1);
    List<long[]> s2Cues = roleIntervals(document.cues, DuetTag.SingerRole.S2);
    double aS1 = overlap(scans.get(0).windows, s1Cues);
    double aS2 = overlap(scans.get(0).windows, s2Cues);
    double bS1 = overlap(scans.get(1).windows, s1Cues);
    double bS2 = overlap(scans.get(1).windows, s2Cues);
    // Each role's best track must be the other role's weaker one; equal evidence is not proof.
    boolean firstSingsS1 = aS1 > aS2 && bS2 > bS1;
    boolean secondSingsS1 = bS1 > bS2 && aS2 > aS1;
    if (firstSingsS1 == secondSingsS1)
      return new MelodyLanes(guide, guide, false, guide.unavailable);
    MelodyTarget first = target(tracks.get(0), scans.get(0));
    MelodyTarget second = target(tracks.get(1), scans.get(1));
    return firstSingsS1
        ? new MelodyLanes(first, second, true, "")
        : new MelodyLanes(second, first, true, "");
  }

  private static MelodyTarget target(MidiLyrics.Track track, MelodyTarget.Scan scan) {
    return MelodyTarget.fromScan(track, scan);
  }

  private static List<long[]> roleIntervals(
      List<MidiLyrics.Cue> cues, DuetTag.SingerRole role) {
    List<long[]> result = new ArrayList<>();
    for (int index = 0; index < cues.size(); index++) {
      MidiLyrics.Cue cue = cues.get(index);
      if (cue.singerRole != role) continue;
      long end =
          cue.endMilliseconds > cue.milliseconds
              ? cue.endMilliseconds
              : index + 1 < cues.size() ? cues.get(index + 1).milliseconds
                  : cue.milliseconds + 30_000;
      if (end > cue.milliseconds) result.add(new long[] {cue.milliseconds, end});
    }
    return result;
  }

  private static double overlap(List<MelodyTarget.Window> windows, List<long[]> intervals) {
    double total = 0;
    for (MelodyTarget.Window window : windows) {
      for (long[] interval : intervals) {
        long start = Math.max(window.start, interval[0]);
        long end = Math.min(window.end, interval[1]);
        if (end > start) total += end - start;
      }
    }
    return total;
  }

  private static MelodyLanes unavailable(String reason) {
    return new MelodyLanes(null, null, false, reason);
  }
}
