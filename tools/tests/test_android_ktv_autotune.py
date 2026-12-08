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
        self.assertIn('currentMelodyNote()', method)
        self.assertIn('note + pitch', method)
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
