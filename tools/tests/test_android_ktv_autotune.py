"""KTV AI Auto-Tune contracts: preset table, safe DSP wiring and executable host regressions."""
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'
CORE = JAVA / 'core'


class KtvAutoTuneTests(unittest.TestCase):
    def test_preset_table_matches_the_product_spec(self):
        preset = (CORE / 'KtvAutoTunePreset.java').read_text()
        for label in ('KTV AI Natural', 'WeSing Studio Pop', 'Hard Auto-Tune', 'KTV Grand Hall'):
            self.assertIn(f'"{label}"', preset)
        # Retune speed per preset: natural 35 ms, studio pop 12 ms, hard 0 ms, hall 55 ms.
        for name, retune in (('KTV_AI_NATURAL', '35'), ('WESING_STUDIO_POP', '12'),
                             ('HARD_AUTOTUNE', '0'), ('KTV_GRAND_HALL', '55')):
            entry = preset.split(f'{name}(', 1)[1].split('),', 1)[0]
            values = [value.strip() for value in entry.split(',')]
            self.assertEqual(values[1], retune, f'{name} retune speed')
        # Space is reused from the one reverb engine, never a second implementation.
        self.assertIn('VocalMonitorEffects.Mode.HALL, .28f', preset)
        self.assertIn('VocalMonitorEffects.Mode.PLATE_REVERB, .22f', preset)
        self.assertIn('VocalMonitorEffects.Mode.PLATE_REVERB, .20f', preset)
        self.assertIn('VocalMonitorEffects.Mode.CONCERT_HALL, .42f', preset)
        self.assertNotIn('Signalsmith', preset)

    def test_audio_path_allocates_nothing_and_uses_the_single_gate(self):
        channel = (CORE / 'KtvVocalChannel.java').read_text()
        sample = channel.split('private float sample(float raw)', 1)[1].split('private static final class Biquad', 1)[0]
        self.assertNotIn('new ', sample)
        self.assertNotIn('Arrays.copyOf', sample)
        self.assertNotIn('String', sample)
        # The microphone gate stays the one gate owner; the tuner must not add a second control.
        self.assertNotIn('gate', (CORE / 'ChromaticPitchCorrector.java').read_text().lower())
        self.assertNotIn('AudioRecord', channel)

    def test_monitor_wires_melody_tuner_channel_and_preset_space(self):
        monitor = (JAVA / 'MicrophoneMonitor.java').read_text()
        self.assertIn('corrector.melody(tuneNote)', monitor)
        self.assertIn('corrector.configure(tune.retuneMs(), 100, strength)', monitor)
        self.assertIn('channel.configure(tune);', monitor)
        self.assertIn('channel.process(block);', monitor)
        self.assertIn('effects.space(mode, tune.reverbWet(), 25f);', monitor)
        # Bypass keeps the legacy path exactly.
        self.assertIn('} else {\n              effects.mode(mode);', monitor)
        # A preset change, a discontinuity or a gap clears every tail and detector.
        self.assertIn('channel.reset();', monitor)
        # The audio loop never queries playback position: the session tick publishes the note.
        self.assertNotIn('position()', monitor)
        self.assertNotIn('currentMelodyNote()', monitor)
        self.assertIn('void tuneTarget(int note)', monitor)

    def test_session_publishes_a_key_transposed_note_only_while_tuning(self):
        session = (JAVA / 'SessionController.java').read_text()
        method = session.split('private void publishTuneTarget()', 1)[1].split('void autoTunePreset(', 1)[0]
        self.assertIn('monitor.tuneTarget(-1)', method)
        self.assertIn('lanes.noteAt(role, position())', method)
        self.assertIn('note + pitch', method)
        self.assertIn('currentLanes', method)
        observe = session.split('void observeMicrophone()', 1)[1].split('if (!foreground', 1)[0]
        self.assertIn('publishTuneTarget();', observe)

    def test_ui_exposes_toggle_presets_strength_and_headphone_hint(self):
        screen = (JAVA / 'ui/KantaMicVoiceScreen.java').read_text()
        for tag in ('kanta.autotune.toggle', 'kanta.autotune.status', 'kanta.autotune.strength'):
            self.assertIn(f'"{tag}"', screen)
        self.assertIn('kanta.autotune.preset.', screen)
        self.assertIn('void onAutoTuneToggle();', screen)
        self.assertIn('void onAutoTunePreset(String preset);', screen)
        self.assertIn('void onAutoTuneStrength(float value);', screen)
        self.assertIn('Use wired headphones for zero-echo live monitoring.', screen)
        self.assertIn('public void setAutoTuneState(', screen)
        activity = (JAVA / 'MainActivity.java').read_text()
        self.assertIn('setAutoTuneState(', activity)
        self.assertIn('session.autoTunePreset(', activity)
        # The existing control keeps its pinned label and route gate.
        self.assertIn('kanta.pitchcorrection.toggle', activity)
        self.assertIn('"Turn on pitch correction"', activity)

    def test_duet_lanes_are_proven_by_cues_not_track_order(self):
        lanes = (CORE / 'MelodyLanes.java').read_text()
        # The rule: a lane is assigned only when cue overlap proves the mapping; a tie or a
        # missing cue falls back to the visual-guide target, so nothing is invented.
        self.assertIn('aS1 > aS2 && bS2 > bS1', lanes)
        self.assertIn('bS1 > bS2 && aS2 > aS1', lanes)
        self.assertIn('MelodyTarget.extractGuide(document)', lanes)
        self.assertIn('firstSingsS1 == secondSingsS1', lanes)
        # The shared candidate scan is what lets lanes and scoring agree on a usable melody.
        self.assertIn('static java.util.List<MidiLyrics.Track> candidates(',
                      (CORE / 'MelodyTarget.java').read_text())
        self.assertIn('static MelodyTarget fromScan(', (CORE / 'MelodyTarget.java').read_text())
        # Scoring is deliberately unchanged and still refuses a two-track melody.
        self.assertIn('More than one melody candidate', (CORE / 'MelodyTarget.java').read_text())
        # The session publishes the lane note for the focused role.
        session = (JAVA / 'SessionController.java').read_text()
        self.assertIn('MelodyLanes lanes = MelodyLanes.extract(midi);', session)
        self.assertIn('currentLanes = lanes;', session)
        self.assertIn('lanes.noteAt(role, position())', session)

    def test_duet_lanes_regressions_execute(self):
        self.assertIsNotNone(shutil.which('javac'), 'Java compiler required')
        sources = ['MidiLyrics.java', 'MelodyTarget.java', 'MelodyLanes.java', 'DuetTag.java',
                   'DuetState.java']
        with tempfile.TemporaryDirectory() as output:
            subprocess.run(
                ['javac', '-d', output] + [str(CORE / name) for name in sources]
                + [str(ROOT / 'apps/android/app/src/test/java/ph/kanta/reborn/core/MelodyLanesRegressionTests.java')],
                check=True, capture_output=True, text=True)
            result = subprocess.run(
                ['java', '-cp', output, 'ph.kanta.reborn.core.MelodyLanesRegressionTests'],
                check=True, capture_output=True, text=True)
            match = re.search(r'Melody lanes regressions: (\d+) checks passed', result.stdout)
            self.assertIsNotNone(match, result.stdout + result.stderr)
            self.assertGreater(int(match.group(1)), 10)

    def test_vocal_capture_records_raw_and_tuned_and_stays_local(self):
        monitor = (JAVA / 'MicrophoneMonitor.java').read_text()
        # The raw voice is captured before the tuner, the tuned voice after the full chain.
        prime = monitor.index('vocal.prime(block)')
        commit = monitor.index('vocal.commit(block)')
        self.assertLess(prime, monitor.index('corrector.process(block)'),
                        'raw capture must precede the tuner')
        self.assertLess(commit, monitor.index('offset = 0'), 'tuned capture before drain advance')
        self.assertLess(monitor.index('effects.process(block)'), commit,
                        'tuned capture must follow the monitor effects')
        # A run loss always closes the window, so a clip is never left dangling.
        self.assertIn('if (vocalCapture != null) vocalCapture.end();', monitor)
        session = (JAVA / 'SessionController.java').read_text()
        self.assertIn('vocalCapture.arm()', session)
        self.assertIn('vocalCapture.end()', session)
        self.assertIn('new File(context.getFilesDir(), "vocals/" + System.currentTimeMillis())',
                      session)
        self.assertIn('vocalCapture.exportZip(directory)', session)
        # Capture is bounded in memory and never writes before an explicit save.
        self.assertIn('new ph.kanta.reborn.core.VocalCapture(48000, 480, 10 * 60_000)', session)
        # No network on the capture path: it only ever reads/writes the private directory.
        self.assertNotIn('HttpURLConnection', session.split('void saveVocalCapture(', 1)[1]
                         .split('void deleteSavedVocals', 1)[0])

    def test_vocal_capture_ui_and_privacy_wording(self):
        screen = (JAVA / 'ui/KantaMicVoiceScreen.java').read_text()
        for tag in ('kanta.vocal.save.toggle', 'kanta.vocal.status',
                    'kanta.vocal.export', 'kanta.vocal.delete'):
            self.assertIn(f'"{tag}"', screen)
        self.assertIn('void onVocalSaveToggle();', screen)
        self.assertIn('void onVocalExport();', screen)
        self.assertIn('void onVocalDelete();', screen)
        self.assertIn('public void setVocalState(', screen)
        activity = (JAVA / 'MainActivity.java').read_text()
        self.assertIn('session.setVocalSaveEnabled(', activity)
        self.assertIn('session.saveVocalCapture(', activity)
        self.assertIn('session.deleteSavedVocals(', activity)
        self.assertIn('private static final int VOCALS = 13;', activity)
        self.assertIn('"my-vocal.zip"', activity)
        # The disclosure must stay truthful: on-device only, explicit save, no upload.
        privacy = (ROOT / 'apps/android/app/src/main/assets/privacy.txt').read_text()
        self.assertIn('## Optional vocal saving', privacy)
        self.assertIn('Nothing is sent to the network', privacy)
        self.assertIn('raw voice and the voice with the selected vocal preset', privacy)
        self.assertIn('Until you choose “Save to Files”', privacy)
        readme = re.sub(r'\s+', ' ', (ROOT / 'README.md').read_text())
        self.assertRegex(readme, r'record the voice you\s+sang\s+\(raw and auto-tuned\)')
        self.assertRegex(readme, r'it is never\s+uploaded')

    def test_vocal_capture_regressions_execute(self):
        self.assertIsNotNone(shutil.which('javac'), 'Java compiler required')
        sources = ['WavWriter.java', 'VocalCapture.java']
        with tempfile.TemporaryDirectory() as output:
            subprocess.run(
                ['javac', '-d', output] + [str(CORE / name) for name in sources]
                + [str(ROOT / 'apps/android/app/src/test/java/ph/kanta/reborn/core/VocalCaptureRegressionTests.java')],
                check=True, capture_output=True, text=True)
            result = subprocess.run(
                ['java', '-cp', output, 'ph.kanta.reborn.core.VocalCaptureRegressionTests'],
                check=True, capture_output=True, text=True)
            match = re.search(r'Vocal capture regressions: (\d+) checks passed', result.stdout)
            self.assertIsNotNone(match, result.stdout + result.stderr)
            self.assertGreater(int(match.group(1)), 25)

    def test_host_regressions_execute(self):
        self.assertIsNotNone(shutil.which('javac'), 'Java compiler required for DSP regression')
        sources = ['KtvAutoTunePreset.java', 'KtvVocalChannel.java', 'ChromaticPitchCorrector.java',
                   'VocalMonitorEffects.java', 'DryPitchDetector.java']
        with tempfile.TemporaryDirectory() as output:
            subprocess.run(
                ['javac', '-d', output] + [str(CORE / name) for name in sources]
                + [str(ROOT / 'apps/android/app/src/test/java/ph/kanta/reborn/core/KtvAutoTuneRegressionTests.java')],
                check=True, capture_output=True, text=True)
            result = subprocess.run(
                ['java', '-cp', output, 'ph.kanta.reborn.core.KtvAutoTuneRegressionTests'],
                check=True, capture_output=True, text=True)
            match = re.search(r'KTV auto-tune regressions: (\d+) checks passed', result.stdout)
            self.assertIsNotNone(match, result.stdout + result.stderr)
            self.assertGreater(int(match.group(1)), 500)


if __name__ == '__main__':
    unittest.main()
