"""TSF FluidSynth-parity MIDI wiring (host dispatch).

The vendored engine (tsf.h b7692fe) gained per-key pressure, glissando
note-on, GS SysEx and preset/param effects. The generic 3-byte
`kanta_sf_midi` dispatcher cannot express the first two (it has no 0xAx/0xDx
case) and MIDI SysEx was skipped entirely by the parser, so:

* `MidiLyrics` now preserves the raw payload of Roland GS SysEx (F0 41 ...,
  F7 terminator stripped, bounded to 256 bytes) on the message stream, and
  reads two data bytes for portamento note-on (0xDx) — the old
  `(status & 0xe0) == 0xc0` mask treated 0xDx like program change and
  desynced every event after the first glissando note.
* `SoundFontPlayback.deliver` routes 0xAx to `keyPressure`, 0xDx to
  `noteOnGlissando`, a captured payload to `sysexGs`, and everything else to
  the unchanged 3-byte path. Both event loops (live fill and silent seek
  replay) go through it, so a seek re-plays the same parity events.

Sostenuto (CC66), NRPN GS key shift and CC65 portamento time are latched
inside the engine by the existing CC path and need no host dispatch.
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
P = (JAVA / "SoundFontPlayback.java").read_text()
M = (JAVA / "core/MidiLyrics.java").read_text()


class TsfParityMidiWiringTests(unittest.TestCase):
    def test_parser_reads_two_data_bytes_for_portamento(self):
        self.assertIn("int n = (status & 0xf0) == 0xc0 ? 1 : 2;", M)
        # The 0xe0 mask desynced the stream after every 0xDx event.
        self.assertNotIn("(status & 0xe0) == 0xc0", M)

    def test_parser_preserves_roland_gs_sysex(self):
        self.assertIn("} else if (status == 0xf0) {", M)
        self.assertIn("n >= 5 && n <= 256 && t.b.get(t.b.position()) == 0x41", M)
        # The F7 terminator is stripped before the payload leaves the parser.
        self.assertIn("raw[raw.length - 1] == (byte) 0xf7", M)
        self.assertIn("sysex.payload = raw", M)
        # The payload rides the message stream to the playback dispatcher.
        self.assertIn("public final byte[] payload;", M)
        self.assertIn(
            "new Message((long) (micros / 1000), e.status, e.a, e.b, e.track, e.payload)", M
        )
        # Non-Roland SysEx and F7 escape runs are skipped, as before.
        self.assertIn("} else if (status == 0xf7) {", M)

    def test_playback_routes_parity_events_explicitly(self):
        for needle in (
            "if (message.payload != null) {",
            "NativeSoundFont.sysexGs(bank, message.payload, message.payload.length);",
            "int base = message.status & 0xf0;",
            "if (base == 0xa0) {",
            "NativeSoundFont.keyPressure(bank, message.status & 15, message.a, message.b);",
            "} else if (base == 0xd0) {",
            "NativeSoundFont.noteOnGlissando(bank, message.status & 15, message.a, message.b / 127f);",
        ):
            self.assertIn(needle, P)

    def test_both_event_loops_use_the_dispatcher(self):
        # Live fill and the silent seek replay must deliver identical events.
        self.assertEqual(P.count("deliver(document.messages.get(event++));"), 2)
        # The generic 3-byte call survives only as the dispatcher's default route
        # (allNotesOff() uses explicit 0xb0|channel literals, not this form).
        self.assertEqual(
            P.count("NativeSoundFont.midi(bank, message.status, message.a, message.b);"), 1
        )

    def test_pressure_and_glissando_bypass_the_generic_path(self):
        # The generic 3-byte call would silently drop 0xAx/0xDx, so it may appear in
        # deliver() only as the else-branch default route.
        body = P.split("private void deliver(MidiLyrics.Message message) {", 1)[1]
        body = body.split("\n  }", 1)[0]
        self.assertEqual(body.count("NativeSoundFont.midi("), 1)
        self.assertIn(
            "    } else {\n"
            "      NativeSoundFont.midi(bank, message.status, message.a, message.b);\n"
            "    }",
            body,
        )


if __name__ == "__main__":
    unittest.main()
