"""TSF FluidSynth-parity MIDI wiring (host dispatch).

The vendored engine (tsf.h b7692fe) gained per-key pressure, channel
pressure, GS SysEx and preset/param effects. The generic 3-byte
`kanta_sf_midi` dispatcher cannot express the pressure families (it has no
0xAx/0xDx case) and MIDI SysEx was skipped entirely by the parser, so:

* `MidiLyrics` preserves the raw payload of Roland GS SysEx (F0 41 ...,
  F7 terminator stripped, bounded to 256 bytes) on the message stream.
  Channel voice byte counts follow the SMF spec: 0xCx program change and
  0xDx channel pressure carry ONE data byte; 0x8x/0x9x/0xAx/0xBx/0xEx
  carry two. (7e6be01 briefly read two bytes for 0xDx under a mistaken
  "glissando note-on" reading; that desynced every standard MIDI file with
  channel pressure — the KANTA-74b5b505 field freeze — and was reverted.)
* `SoundFontPlayback.deliver` routes 0xAx to `keyPressure`, 0xDx to
  `channelPressure`, a captured payload to `sysexGs`, and everything else
  to the unchanged 3-byte path. Both event loops (live fill and silent
  seek replay) go through it, so a seek re-plays the same parity events.

Sostenuto (CC66), NRPN GS key shift and CC65 portamento time are latched
inside the engine by the existing CC path and need no host dispatch.
"""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
P = (JAVA / "SoundFontPlayback.java").read_text()
M = (JAVA / "core/MidiLyrics.java").read_text()
S = (JAVA / "SessionController.java").read_text()
A = (JAVA / "MainActivity.java").read_text()
C = (ROOT / "apps/android/app/src/main/cpp/soundfont.c").read_text()


class TsfParityMidiWiringTests(unittest.TestCase):
    def test_parser_reads_one_data_byte_for_pressure_families(self):
        # 0xCx program change and 0xDx channel pressure carry ONE data byte each.
        # The 0xe0 mask groups exactly those two; a 0xf0 mask would read two bytes
        # for 0xDx and desync every standard MIDI file with channel pressure
        # (KANTA-74b5b505 field freeze).
        self.assertIn("int n = (status & 0xe0) == 0xc0 ? 1 : 2;", M)
        self.assertNotIn("int n = (status & 0xf0) == 0xc0 ? 1 : 2;", M)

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

    def test_later_howl_guards_pitch_range_and_seek_state(self):
        self.assertIn("NativeSoundFont.resetChannels(bank);", P)
        self.assertIn("void kanta_sf_reset_channels", C)
        self.assertIn("if (a == 6 || a == 38)", C)
        self.assertIn("b > 24", C)
        self.assertIn("tsf_reset_channels(bank->synth)", C)

    def test_playback_routes_parity_events_explicitly(self):
        for needle in (
            "if (message.payload != null) {",
            "NativeSoundFont.sysexGs(bank, message.payload, message.payload.length);",
            "int base = message.status & 0xf0;",
            "if (base == 0xa0) {",
            "NativeSoundFont.keyPressure(bank, message.status & 15, message.a, message.b);",
            "} else if (base == 0xd0) {",
            "NativeSoundFont.channelPressure(bank, message.status & 15, message.a);",
        ):
            self.assertIn(needle, P)
        # 0xDx must never be interpreted as a note-on (the 7e6be01 regression).
        self.assertNotIn("noteOnGlissando", P)

    def test_both_event_loops_use_the_dispatcher(self):
        # Live fill and the silent seek replay must deliver identical events.
        self.assertEqual(P.count("deliver(document.messages.get(event++));"), 2)
        # The generic 3-byte call survives only as the dispatcher's default route
        # (allNotesOff() uses explicit 0xb0|channel literals, not this form).
        self.assertEqual(
            P.count("NativeSoundFont.midi(bank, message.status, message.a, message.b);"), 1
        )

    def test_decode_failure_is_recorded_in_diagnostics(self):
        # The prepare-thread decode catch must record a diagnostic (exception class
        # only, per the diagnostics privacy contract): before KANTA-74b5b505 a decode
        # failure set a stage message and logged nothing, so the stuck load had zero
        # events in "Recent app events".
        self.assertIn('diagnostics.record("Prepare song decode failed", e);', S)

    def test_pressure_families_bypass_the_generic_path(self):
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

    # --- Playback effect state (GS presets / custom params) ---

    def test_effect_state_drives_the_active_playback(self):
        for setter in (
            "public synchronized void setReverbPreset(int preset)",
            "public synchronized void setReverbCustom(float room, float damp, float width, float level)",
            "public synchronized void setChorusPreset(int preset)",
            "public synchronized void setChorusCustom(int voices, float level, float speed, float depth, int type)",
        ):
            self.assertIn(setter, S)
            body = S.split(setter, 1)[1].split("\n  }", 1)[0]
            self.assertIn("applySoundFontEffects()", body)
        # Preset values are range-guarded; -1 means "back to the engine defaults".
        self.assertIn("if (preset < -1 || preset > 7) return;", S)
        self.assertIn("reverbEffectMode = preset < 0 ? 0 : 1;", S)
        self.assertIn("chorusEffectMode = preset < 0 ? 0 : 1;", S)
        self.assertIn("if (p instanceof SoundFontPlayback)", S)
        # The selected GS effect and custom values survive song and app restarts.
        for marker in (
            '"soundfont.reverb.mode"', '"soundfont.reverb.preset"',
            '"soundfont.chorus.mode"', '"soundfont.chorus.preset"',
            '"soundfont.reverb.custom"', '"soundfont.chorus.custom"',
            'persistEffectState("soundfont.reverb"',
            'persistEffectState("soundfont.chorus"',
        ):
            self.assertIn(marker, S)
        self.assertIn("options.edit()", S)
        self.assertIn("Float.isFinite(value)", S)

    def test_fresh_playback_receives_stored_effects(self):
        # A freshly prepared SoundFontPlayback must get the stored state before start.
        self.assertRegex(S, r"candidate\.controls\(volume, applyTempo, applyPitch\);\s*\n\s*applyStoredEffects\(candidate\);")
        body = S.split("void applyStoredEffects(PlaybackBackend candidate)", 1)[1]
        self.assertIn("instanceof SoundFontPlayback", body)
        self.assertIn(".effects(", body)

    def test_limiter_and_predelay_dispatch(self):
        self.assertIn("setReverbPredelay(long handle, float milliseconds)", (JAVA / "NativeSoundFont.java").read_text())
        self.assertIn("setLimiter(long handle, boolean enabled, float thresholdDb)", (JAVA / "NativeSoundFont.java").read_text())
        self.assertIn("kanta_sf_set_reverb_predelay", C)
        self.assertIn("kanta_sf_set_limiter", C)
        self.assertIn("NativeSoundFont.setReverbPredelay(bank, reverbPredelay);", P)
        self.assertIn("NativeSoundFont.setLimiter(bank, limiterEnabled, limiterThresholdDb);", P)
        self.assertIn("reverbPredelay", S)
        self.assertIn("limiterEnabled", S)
        self.assertIn("session.setReverbPredelay(bar.getProgress());", A)
        self.assertIn("session.setLimiterEnabled(checked)", A)

    def test_effect_presets_are_non_scrolling_grid(self):
        body = A.split("private View effectPresetRow(", 1)[1].split("private String effectTooltip", 1)[0]
        self.assertIn("GridLayout chips", body)
        self.assertNotIn("HorizontalScrollView scroll", body)
        self.assertIn("chips.setColumnCount(3)", body)

    def test_playback_effect_dispatch(self):
        body = P.split("public void effects(", 1)[1].split("\n  }", 1)[0]
        self.assertIn("captureEffectDefaults();", body)
        self.assertIn("NativeSoundFont.setReverbPreset(bank, reverbPreset);", body)
        self.assertIn("NativeSoundFont.setChorusPreset(bank, chorusPreset);", body)
        self.assertIn("NativeSoundFont.setReverbParams(\n"
                      "                  bank, reverbCustom[0], reverbCustom[1], reverbCustom[2], reverbCustom[3]);", body)
        # "None" restores the captured engine defaults, not hardcoded zeros.
        self.assertIn("defReverbRoom[0], defReverbDamp[0], defReverbWidth[0], defReverbLevel[0]", body)
        self.assertIn("defChorusNr[0]", body)
        capture = P.split("private void captureEffectDefaults()", 1)[1]
        self.assertIn("if (effectDefaultsCaptured) return;", capture)
        self.assertIn("NativeSoundFont.getChorusParams(", capture)
        self.assertIn("NativeSoundFont.getReverbParams(", capture)

    def test_transport_feedback_tracks_loading_and_resume_state(self):
        self.assertIn('kanta.stage.playback-feedback', A)
        self.assertIn('"Loading next song…"', A)
        self.assertIn('"Resuming song…"', A)
        self.assertNotIn('"Song ready · starts in "', A)
        self.assertIn('boolean opening = session.loading;', A)
        self.assertIn('boolean resuming = !opening && session.isResumingPlayback();', A)
        self.assertIn('synchronized boolean isResumingPlayback()', S)
        self.assertIn('resuming = true;\n        publish();\n        player.start();', S)

    def test_soundfonts_page_carries_the_effect_controls(self):
        self.assertIn('soundFontSectionLabel("PLAYBACK EFFECTS")', A)
        self.assertIn('effectPresetRow("REVERB", EFFECTS_REVERB_LABELS,', A)
        self.assertIn('effectPresetRow("CHORUS", EFFECTS_CHORUS_LABELS,', A)
        self.assertIn('effectSelection(session.reverbEffectMode(), session.reverbPreset())', A)
        self.assertIn('effectSelection(session.chorusEffectMode(), session.chorusPreset())', A)
        self.assertIn('session.setReverbPreset(i == 0 ? -1 : i - 1);', A)
        self.assertIn('session.setChorusPreset(i == 0 ? -1 : i - 1);', A)
        self.assertIn('"kanta.soundfont.engine-highlight"', A)
        self.assertIn('R.drawable.kanta_soundfont_engine_highlight', A)
        self.assertIn('"kanta.soundfont.effects.quick-toggle"', A)
        self.assertIn('session.setReverbPreset(enabled ? -1 : 3);', A)
        self.assertIn('session.setChorusPreset(enabled ? -1 : 1);', A)
        self.assertIn('chip.setTooltipText(description);', A)
        self.assertIn('private String effectTooltip(String name, String label)', A)
        self.assertIn('target.addView(effectPresetRow("REVERB",', A)
        self.assertIn('target.addView(effectPresetRow("CHORUS",', A)
        self.assertIn('"Quick playback effects"', A)
        # The advanced panel steps the nine custom parameters.
        for label in ("Chorus voices", "Chorus level", "Chorus speed", "Chorus depth",
                      "Chorus type", "Reverb room", "Reverb damp", "Reverb width", "Reverb level"):
            self.assertIn('effectStepper("' + label + '"', A)
        self.assertIn("session.setChorusCustom(", A)
        self.assertIn("session.setReverbCustom(", A)
        # The picker labels follow the engine's documented preset tables.
        self.assertIn('{"None", "Room 1", "Room 2", "Room 3", "Hall 1", "Hall 2", "Plate", "Delay", "Panning"};', A)
        self.assertIn('{"None", "Chorus 1", "Chorus 2", "Chorus 3", "Chorus 4", "Feedback", "Flanger", "Short Delay", "Short Delay FB"};', A)

    def test_program_change_uses_mode_aware_resolution(self):
        # F4: a GS file's CC0/CC32 bank select used to fall back to bank 0 because
        # program change only resolved from the raw mode-agnostic bank. The 0xC0
        # route now calls the mode-aware tsf_channel_program_change, and prefetch
        # resolves via tsf_resolve_preset instead of a raw bank-0 get_presetindex.
        self.assertIn("case 0xc0: tsf_channel_program_change(bank->synth, channel, a);", C)
        # The old mode-agnostic route (raw set_presetnumber from the (MSB<<7)|LSB
        # bank) must not be the 0xC0 handler anymore.
        self.assertNotIn("case 0xc0: tsf_channel_set_presetnumber(", C)
        self.assertIn("int index = tsf_resolve_preset(bank->synth, 0, 0, program, 0);", C)
        # Bank select (CC0/CC32) is carried by the engine's generic CC route.
        self.assertIn("case 0xb0:", C)
        self.assertIn("tsf_channel_midi_control(bank->synth, channel, a, b);", C)


if __name__ == "__main__":
    unittest.main()


class QueueInteractionTests(unittest.TestCase):
    QUEUE = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/ui/KantaQueueScreen.kt").read_text()
    ACTIVITY = (JAVA / "MainActivity.java").read_text()
    HOME = (JAVA / "ui/HomeScreen.java").read_text()
    COUNTDOWN = (JAVA / "stage/CountdownStage.java").read_text()
    PRESENTER = (JAVA / "stage/StagePresenterImpl.java").read_text()

    def test_queue_has_playlist_play_and_stable_result_scroll(self):
        self.assertIn("fun onAddToPlaylist(song: Song)", self.QUEUE)
        self.assertIn('kanta.queue.play-result', self.QUEUE)
        self.assertIn('kanta.queue.playlist', self.QUEUE)
        self.assertIn('pendingResultScrollY = resultScroll.scrollY', self.QUEUE)
        self.assertIn('resultScroll.scrollTo(0, pendingResultScrollY)', self.QUEUE)
        self.assertIn('choosePlaylistForSong(song)', self.ACTIVITY)
        self.assertIn('session.playSearchResult(song, session.singer)', self.ACTIVITY)

    def test_search_result_actions_use_uniform_icon_bounds(self):
        # Icon-only pills: one CENTER_INSIDE glyph centred in a fixed 40x36dp
        # cell per action. The replaced compound-drawable setBounds approach
        # left the glyphs off-centre and still allowed wrapping text labels.
        body = self.HOME.split('private void addMatchAction', 1)[1].split('\n  /**', 1)[0]
        self.assertIn('ImageView button = new ImageView(context);', body)
        self.assertIn('ImageView.ScaleType.CENTER_INSIDE', body)
        self.assertIn('LayoutParams(dp(40), dp(36))', body)
        self.assertNotIn('setBounds', body)
        self.assertNotIn('setText', body)

    def test_countdown_suppresses_large_sticker_when_lyrics_exist(self):
        self.assertIn('start(int countdownSeconds, CountdownListener listener, boolean showVisuals)', self.COUNTDOWN)
        self.assertIn('boolean lyricsVisible = session.lyrics != null && !session.lyrics.isEmpty();', self.PRESENTER)
        self.assertIn('}, !lyricsVisible);', self.PRESENTER)

if __name__ == "__main__":
    unittest.main()
