"""Regression contracts for microphone recovery and compact Imports UX."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


class MicImportUxTests(unittest.TestCase):
    def test_route_guard_allows_bounded_temporary_gap(self):
        guard = (JAVA / 'core/InputRouteGuard.java').read_text()
        self.assertIn('routeLostAt', guard)
        self.assertIn('3000L', guard)
        self.assertIn('state = State.REJECTED', guard)

    def test_capture_explains_real_stop_reasons(self):
        mic = (JAVA / 'MicrophoneInput.java').read_text()
        self.assertIn('Microphone route was lost for too long', mic)
        self.assertIn('No microphone samples arrived for five seconds', mic)

    def test_import_sources_are_distinct_compact_cards(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        page = activity.split('private void importsPage()', 1)[1].split(
            'private void showSourceTracks', 1)[0]
        for label in ('Folder\\nScan a music folder', 'Files\\nChoose MIDI, KAR or MP3',
                      'Shub+Idx\\nLink a community library'):
            self.assertIn(label, page)
        self.assertIn('styleImportSource(folder', page)
        self.assertIn('styleImportSource(files', page)
        self.assertIn('styleImportSource(shubidx', page)
        self.assertIn('setMinHeight(dp(58))', activity)


if __name__ == '__main__':
    unittest.main()
