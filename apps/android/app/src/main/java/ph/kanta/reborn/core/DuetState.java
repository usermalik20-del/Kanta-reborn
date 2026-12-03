package ph.kanta.reborn.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only projection of who sings what at a given lyric position.
 *
 * <p>The input position is already offset-adjusted by the caller, so the global/per-song
 * lyric sync offset is applied exactly once, by the existing owner.
 *
 * <p>Roles are derived per resolved frame: a cue with an explicit tag keeps its role, and an
 * untagged neighbour inside an explicitly duet song alternates S1/S2 by source position — the
 * same order the legacy ping-pong renderer used. Nothing is stored per song, so two different
 * songs rendered in the same frame (Stage plus realtime preview) cannot corrupt each other.
 */
public final class DuetState {
  /** How far ahead an upcoming cue becomes visible as "get ready". */
  public static final long READY_MS = 800;

  public final List<MidiLyrics.Cue> active;
  public final List<MidiLyrics.Cue> ready;
  public final boolean duet;

  private final Map<MidiLyrics.Cue, DuetTag.SingerRole> roles = new IdentityHashMap<>();

  private DuetState(List<MidiLyrics.Cue> active, List<MidiLyrics.Cue> ready, boolean duet) {
    this.active = Collections.unmodifiableList(new ArrayList<>(active));
    this.ready = Collections.unmodifiableList(new ArrayList<>(ready));
    this.duet = duet;
  }

  /**
   * The role to draw for a cue. Unison stays {@link DuetTag.SingerRole#BOTH} so it renders as
   * one unified line rather than bouncing between singers.
   */
  public DuetTag.SingerRole roleOf(MidiLyrics.Cue cue) {
    if (cue == null) return DuetTag.SingerRole.S1;
    if (cue.singerRole != null) return cue.singerRole;
    DuetTag.SingerRole inferred = roles.get(cue);
    return inferred == null ? DuetTag.SingerRole.S1 : inferred;
  }

  /** True when any cue in the song carries explicit duet metadata. */
  public static boolean hasDuetCues(List<MidiLyrics.Cue> cues) {
    if (cues == null || cues.isEmpty()) return false;
    if (cues == cachedCues) return cachedHasDuet;
    boolean found = false;
    for (int i = 0; i < cues.size() && !found; i++) found = cues.get(i).singerRole != null;
    cachedCues = cues;
    cachedHasDuet = found;
    return found;
  }

  /**
   * Last list that was scanned, so the Stage and the realtime preview share one memoised
   * answer. Resolve derives roles per frame and stores nothing per song, so concurrent
   * surfaces cannot corrupt each other.
   */
  private static volatile List<MidiLyrics.Cue> cachedCues;
  private static volatile boolean cachedHasDuet;

  /** Resolves active and get-ready cues for an already offset-adjusted lyric position. */
  public static DuetState resolve(List<MidiLyrics.Cue> cues, long lyricPositionMs) {
    if (cues == null || cues.isEmpty()) {
      return new DuetState(Collections.emptyList(), Collections.emptyList(), false);
    }
    int index = MidiLyrics.activeIndex(cues, lyricPositionMs);
    List<MidiLyrics.Cue> active = new ArrayList<>();
    List<MidiLyrics.Cue> ready = new ArrayList<>();

    // Only explicit OVERLAP extends past the next cue. SOLO and HANDOFF keep the outgoing
    // line until the incoming cue actually activates, never until its get-ready cue.
    // Walking backwards keeps this bounded: a non-OVERLAP cue before the active one always
    // ends at the next cue's start, so it cannot still be active.
    for (int i = Math.min(index, cues.size() - 1); i >= 0; i--) {
      MidiLyrics.Cue cue = cues.get(i);
      long end = cue.endMilliseconds;
      if (cue.cueType != DuetTag.CueType.OVERLAP && i + 1 < cues.size())
        end = end < 0 ? cues.get(i + 1).milliseconds : Math.min(end, cues.get(i + 1).milliseconds);
      if (end < 0 || lyricPositionMs < end) active.add(0, cue);
      else if (cue.cueType != DuetTag.CueType.OVERLAP) break;
    }
    for (int i = index + 1; i < cues.size(); i++) {
      MidiLyrics.Cue cue = cues.get(i);
      if (cue.milliseconds - lyricPositionMs > READY_MS) break;
      ready.add(cue);
    }

    DuetState state = new DuetState(active, ready, hasDuetCues(cues));
    for (MidiLyrics.Cue cue : active) state.infer(cues, cue);
    for (MidiLyrics.Cue cue : ready) state.infer(cues, cue);
    return state;
  }

  /** Records the alternating fallback role for an untagged cue. */
  private void infer(List<MidiLyrics.Cue> cues, MidiLyrics.Cue cue) {
    if (cue.singerRole != null) return;
    int index = cues.indexOf(cue);
    roles.put(cue, index >= 0 && index % 2 == 1
        ? DuetTag.SingerRole.S2 : DuetTag.SingerRole.S1);
  }

  /** Unison and mixed parts are never dimmed; only the non-focused solo role fades. */
  public static float emphasis(DuetTag.SingerRole role, DuetTag.Focus focus) {
    if (role == null || role == DuetTag.SingerRole.BOTH) return 1f;
    return (focus == DuetTag.Focus.S1_FOCUS && role == DuetTag.SingerRole.S2)
        || (focus == DuetTag.Focus.S2_FOCUS && role == DuetTag.SingerRole.S1) ? .45f : 1f;
  }

  public float emphasis(MidiLyrics.Cue cue, DuetTag.Focus focus) {
    return emphasis(roleOf(cue), focus);
  }
}