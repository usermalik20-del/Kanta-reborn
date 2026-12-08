package ph.kanta.reborn.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Conservative note reference. Unknown melody identity is never inferred from note height. */
public final class MelodyTarget {
  public static final class Window {
    public final long start, end;
    public final int note;

    public Window(long start, long end, int note) {
      if (start < 0 || end <= start || end > 21600000 || note < 0 || note > 127)
        throw new IllegalArgumentException();
      this.start = start;
      this.end = end;
      this.note = note;
    }
  }

  public final List<Window> windows;
  public final int track, channel;
  public final String unavailable;
  private static final Set<String> NAMES =
      new HashSet<>(
          java.util.Arrays.asList(
              "melody",
              "vocal",
              "vocals",
              "voice",
              "guide vocal",
              "guide vocals",
              "guide melody",
              "melody guide",
              "lead vocal",
              "lead vocals"));

  private MelodyTarget(List<Window> windows, int track, int channel, String unavailable) {
    this.windows = Collections.unmodifiableList(new ArrayList<>(windows));
    this.track = track;
    this.channel = channel;
    this.unavailable = unavailable;
  }

  private static MelodyTarget unavailable(String reason) {
    return new MelodyTarget(Collections.emptyList(), -1, -1, reason);
  }

  private static boolean named(String name) {
    String value =
        java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT)
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
            .replaceAll("\\s+", " ");
    return NAMES.contains(value);
  }

  public boolean available() {
    return !windows.isEmpty();
  }

  public static MelodyTarget extract(MidiLyrics.Document document) {
    return extract(document, false);
  }

  /** Visual guide extraction may choose the strongest labelled candidate; scoring does not. */
  public static MelodyTarget extractGuide(MidiLyrics.Document document) {
    return extract(document, true);
  }

  private static MelodyTarget extract(MidiLyrics.Document document, boolean guideMode) {
    if (document == null) return unavailable("No melody reference for this audio file");
    java.util.List<MidiLyrics.Track> candidates = candidates(document);
    if (candidates.isEmpty()) return unavailable("No single labelled melody in this MIDI");
    if (candidates.size() > 1 && !guideMode)
      return unavailable("More than one melody candidate");
    MidiLyrics.Track candidate = candidates.get(0);
    if (guideMode) {
      int best = candidateScore(candidate);
      for (int index = 1; index < candidates.size(); index++) {
        int score = candidateScore(candidates.get(index));
        if (score > best) {
          candidate = candidates.get(index);
          best = score;
        }
      }
    }
    Scan scan = scan(document, candidate);
    if (!scan.available()) return unavailable(scan.unavailable);
    return new MelodyTarget(scan.windows, candidate.index, channelOf(candidate), "");
  }

  /** Every track that can carry the melody: one non-drum channel, labelled or lyric-bearing. */
  static java.util.List<MidiLyrics.Track> candidates(MidiLyrics.Document document) {
    ArrayList<MidiLyrics.Track> result = new ArrayList<>();
    if (document == null) return result;
    for (MidiLyrics.Track track : document.tracks) {
      int mask = track.noteChannelMask & ~(1 << 9);
      if (Integer.bitCount(mask) != 1
          || !(track.hasLyrics || named(track.name) || named(track.instrumentName))) continue;
      result.add(track);
    }
    return result;
  }

  /** A labelled melody outranks a track that only happened to carry lyrics. */
  static int candidateScore(MidiLyrics.Track track) {
    return named(track.name) || named(track.instrumentName) ? 2 : 1;
  }

  static int channelOf(MidiLyrics.Track track) {
    return Integer.numberOfTrailingZeros(track.noteChannelMask & ~(1 << 9));
  }

  /** Wraps a successful scan as a target for its source track. */
  static MelodyTarget fromScan(MidiLyrics.Track track, Scan scan) {
    return new MelodyTarget(scan.windows, track.index, channelOf(track), "");
  }

  /** One candidate's note windows, or the reason they are unusable. */
  static final class Scan {
    final ArrayList<Window> windows;
    final String unavailable;

    Scan(ArrayList<Window> windows, String unavailable) {
      this.windows = windows;
      this.unavailable = unavailable;
    }

    boolean available() {
      return windows != null;
    }
  }

  /** Shared note-window scan; the melody must be monophonic and bend-free. */
  static Scan scan(MidiLyrics.Document document, MidiLyrics.Track candidate) {
    int channel = channelOf(candidate);
    int active = -1;
    long start = 0;
    ArrayList<Window> windows = new ArrayList<>();
    for (MidiLyrics.Message event : document.messages) {
      if ((event.status & 15) != channel) continue;
      int kind = event.status & 0xf0;
      // Channel bend affects the instrument even when emitted by another track.
      if (kind == 0xe0 && (event.a | event.b << 7) != 8192)
        return new Scan(null, "The melody uses pitch bend");
      if (event.track != candidate.index) continue;
      if (kind == 0x90 && event.b > 0) {
        if (active != -1) return new Scan(null, "The melody has overlapping notes");
        active = event.a;
        start = event.milliseconds;
      } else if (kind == 0x80 || kind == 0x90 && event.b == 0) {
        if (active != event.a || event.milliseconds <= start)
          return new Scan(null, "The melody has an incomplete note lifetime");
        windows.add(new Window(start, event.milliseconds, active));
        active = -1;
      }
    }
    if (active != -1) return new Scan(null, "The melody has an incomplete note lifetime");
    if (windows.isEmpty()) return new Scan(null, "No melody notes are available");
    return new Scan(windows, "");
  }
}
