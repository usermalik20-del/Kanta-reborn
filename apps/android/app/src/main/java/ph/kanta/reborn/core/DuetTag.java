package ph.kanta.reborn.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Opt-in prefix, deliberately distinct from KAR @ metadata and LRC timestamps. */
public final class DuetTag {
  public enum SingerRole { S1, S2, BOTH }
  public enum CueType { SOLO, HANDOFF, OVERLAP }
  public enum Focus { ALL, S1_FOCUS, S2_FOCUS;
    public static Focus parse(String value) {
      try { return valueOf(value); } catch (IllegalArgumentException | NullPointerException e) { return ALL; }
    }
  }
  private static final Pattern PREFIX = Pattern.compile(
      "^\\{duet:(S1|S2|BOTH)(?:;cue=(SOLO|HANDOFF|OVERLAP))?"
      + "(?:;dur=([1-9][0-9]{0,7}))?(?:;group=([A-Za-z0-9_-]{1,64}))?"
      + "(?:;lane=(S1|S2))?\\}");
  public final SingerRole singerRole;
  public final CueType cueType;
  public final long durationMs;
  public final String partGroupId;
  public final String laneHint;
  public final int prefixLength;

  private DuetTag(Matcher match) {
    singerRole = SingerRole.valueOf(match.group(1));
    cueType = match.group(2) == null ? CueType.SOLO : CueType.valueOf(match.group(2));
    durationMs = match.group(3) == null ? -1 : Long.parseLong(match.group(3));
    partGroupId = match.group(4);
    laneHint = match.group(5);
    prefixLength = match.end();
  }

  /** Invalid/unknown prefixes remain ordinary visible lyrics, never partially stripped. */
  public static DuetTag parse(String line) {
    Matcher match = PREFIX.matcher(line);
    if (!match.find()) return null;
    DuetTag tag = new DuetTag(match);
    if (tag.cueType == CueType.OVERLAP && tag.durationMs < 0) return null;
    if (line.substring(tag.prefixLength).trim().isEmpty()) return null;
    return tag;
  }
  private DuetTag() { throw new AssertionError(); }
}
