package ph.kanta.reborn.core;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.List;

/** Synthetic text only: validates behavior, not literal implementation strings. */
public final class DuetRegressionTests {
  private static int checks;
  private static void check(boolean value, String message) {
    checks++;
    if (!value) throw new AssertionError("Duet: " + message);
  }
  public static int run() throws Exception {
    checks = 0;
    List<MidiLyrics.Cue> legacy = LrcLyrics.parse("[00:01]First\n[00:02]Second");
    check(legacy.get(0).singerRole == null, "legacy has no inferred role");
    check(legacy.get(0).cueType == DuetTag.CueType.SOLO, "legacy defaults SOLO");
    check(!DuetState.resolve(legacy, 1500).duet, "legacy keeps ping pong route");
    for (String invalid : new String[] {"{duet:S3}", "{duet:S1;unknown=x}",
        "{duet:S1;cue=OVERLAP}", "{duet:S1;dur=0}", "{duet:S1;dur=-5}",
        "{duet:S1;group=a/b}", "{duet:S1;lane=BOTH}", "{duet:S1;cue=foo}"}) {
      MidiLyrics.Cue cue = LrcLyrics.parse("[00:01]" + invalid + "Text").get(0);
      check(cue.singerRole == null && cue.line.equals(invalid + "Text"), "invalid prefix retained " + invalid);
    }
    check(DuetTag.parse("{duet:S1}  ") == null, "tag without lyric retained");
    List<MidiLyrics.Cue> verses = LrcLyrics.parse(
        "[00:01]{duet:S1;group=verse_1;lane=S1} First\n"
        + "[00:03]{duet:S2;cue=HANDOFF} Second\n"
        + "[00:04]{duet:BOTH;dur=500} Together");
    MidiLyrics.Cue first = verses.get(0);
    check(first.line.equals("First") && first.singerRole == DuetTag.SingerRole.S1, "strip recognized tag");
    check("verse_1".equals(first.partGroupId) && "S1".equals(first.laneHint), "optional metadata");
    check(first.fragments.get(0).endCharacters == 5, "fragment character adjustment");
    check(DuetState.resolve(verses, 2199).ready.isEmpty(), "ready not early");
    DuetState ready = DuetState.resolve(verses, 2200);
    check(ready.ready.size() == 1 && ready.ready.get(0) == verses.get(1), "800 ms ready");
    check(ready.active.size() == 1 && ready.active.get(0) == first, "ready retains outgoing");
    check(DuetState.resolve(verses, 2999).active.get(0) == first, "handoff boundary minus one");
    check(DuetState.resolve(verses, 3000).active.get(0) == verses.get(1), "handoff activation");
    check(DuetState.resolve(verses, 4000).active.size() == 1, "BOTH unified single cue");
    check(DuetState.resolve(verses, 4500).active.isEmpty(), "exclusive explicit end");
    check(DuetState.resolve(verses, 4500).duet, "ended duet does not revive legacy display");
    check(DuetState.resolve(verses, 3000 + 200).active.get(0) == verses.get(1), "positive effective offset");
    check(DuetState.resolve(verses, 3000 - 200).active.get(0) == first, "negative effective offset");
    check(DuetState.resolve(verses, 1000).active.get(0) == first, "backward seek recomputes");
    List<MidiLyrics.Cue> overlap = LrcLyrics.parse(
        "[00:01]{duet:S1;cue=OVERLAP;dur=3000} One\n"
        + "[00:02]{duet:S2;cue=OVERLAP;dur=3000} Two\n"
        + "[00:06]{duet:BOTH} All");
    check(DuetState.resolve(overlap, 2000).active.size() == 2, "overlap retains both active lines");
    check(DuetState.resolve(overlap, 3999).active.size() == 2, "overlap exact duration");
    check(DuetState.resolve(overlap, 4000).active.size() == 1, "first overlap expires independently");
    check(DuetState.resolve(overlap, 5000).active.isEmpty(), "both overlap ends honored");
    List<MidiLyrics.Cue> simultaneous = LrcLyrics.parse(
        "[00:01]{duet:S1;cue=OVERLAP;dur=500} A\n[00:01]{duet:S2;cue=OVERLAP;dur=500} B");
    check(DuetState.resolve(simultaneous, 1000).active.size() == 2, "equal timestamps retain explicit overlap");
    check(DuetState.emphasis(first.singerRole, DuetTag.Focus.S1_FOCUS) == 1, "focused role full");
    check(DuetState.emphasis(first.singerRole, DuetTag.Focus.S2_FOCUS) < 1, "other role dims");
    check(DuetState.emphasis(verses.get(2).singerRole, DuetTag.Focus.S1_FOCUS) == 1,
        "BOTH never dims");
    check(DuetTag.Focus.parse("invalid") == DuetTag.Focus.ALL, "invalid persisted focus defaults ALL");
    check(DuetTag.Focus.parse(null) == DuetTag.Focus.ALL, "missing focus defaults ALL");
    List<MidiLyrics.Cue> offset = LrcLyrics.parse("[offset:500]\n[00:01]{duet:S1;cue=OVERLAP;dur=300} A");
    check(offset.get(0).milliseconds == 1500 && offset.get(0).endMilliseconds == 1800,
        "source offset moves start and explicit end once");
    List<MidiLyrics.Cue> rapid = LrcLyrics.parse("[00:01]{duet:S1} A\n[00:01.1]{duet:S2;cue=HANDOFF} B");
    check(DuetState.resolve(rapid, 1099).active.get(0).line.equals("A"), "rapid handoff no early retirement");
    check(DuetState.resolve(rapid, 1100).active.get(0).line.equals("B"), "rapid activation");
    // Mixed files: an untagged line inside a duet song keeps alternating roles.
    List<MidiLyrics.Cue> mixed = LrcLyrics.parse(
        "[00:01]{duet:S1} Tagged\n[00:02]Untagged\n[00:03]{duet:BOTH} All");
    check(DuetState.hasDuetCues(mixed), "tagged song detected");
    DuetState mixedDuet = DuetState.resolve(mixed, 2000);
    check(mixedDuet.roleOf(mixed.get(1)) == DuetTag.SingerRole.S2, "untagged line alternates");
    // At 1500 ms the untagged line at 2000 is inside the 800 ms get-ready window.
    DuetState mixedReady = DuetState.resolve(mixed, 1500);
    check(mixedReady.ready.size() == 1 && mixedReady.ready.get(0) == mixed.get(1),
        "untagged next line is a get-ready cue");
    check(!DuetState.hasDuetCues(legacy), "legacy song stays off the duet path");
    check(mixedDuet.emphasis(mixed.get(1), DuetTag.Focus.S1_FOCUS) < 1, "inferred role dims");
    midiCheck(5);
    midiCheck(1);
    return checks;
  }

  private static void midiCheck(int type) throws Exception {
    ByteArrayOutputStream track = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(track);
    for (String text : new String[] {"/{duet:S1;cue=OVERLAP;dur=1000}Hel", "lo", "/{duet:BOTH}Together"}) {
      byte[] bytes = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
      out.writeByte(0); out.writeByte(255); out.writeByte(type); out.writeByte(bytes.length); out.write(bytes);
    }
    out.write(new byte[] {0, (byte) 255, 47, 0});
    ByteArrayOutputStream file = new ByteArrayOutputStream();
    out = new DataOutputStream(file);
    out.writeInt(0x4d546864); out.writeInt(6); out.writeShort(0); out.writeShort(1); out.writeShort(480);
    out.writeInt(0x4d54726b); out.writeInt(track.size()); out.write(track.toByteArray());
    MidiLyrics.Document document = MidiLyrics.decode(file.toByteArray());
    check(document.cues.get(0).line.equals("Hello"), "MIDI/KAR assembled text prefix " + type);
    check(document.cues.get(0).fragments.get(0).endCharacters == 3, "MIDI fragment timing preserved " + type);
    check(document.cues.get(0).fragments.get(1).endCharacters == 5, "MIDI second fragment preserved " + type);
    check(document.cues.get(1).singerRole == DuetTag.SingerRole.BOTH, "MIDI unison metadata " + type);
  }
  public static void main(String[] args) throws Exception {
    System.out.println("Duet regression: " + run() + " checks passed");
  }
}
