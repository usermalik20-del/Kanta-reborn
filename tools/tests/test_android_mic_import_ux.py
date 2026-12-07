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
        # The owner-redesigned Imports tab inflates a constraint layout; the three
        # import sources keep their own distinct, tagged action tiles.
        activity = (JAVA / 'MainActivity.java').read_text()
        page = activity.split('private void importsPage()', 1)[1].split(
            'private void showSourceTracks', 1)[0]
        self.assertIn('R.layout.view_imports_tab_redesigned', page)
        for tag in ('kanta.imports.page', 'kanta.imports.folder',
                    'kanta.imports.files', 'kanta.imports.shubidx'):
            self.assertIn('"' + tag + '"', page)
        # The distinct source tiles are still wired to their own buttons.
        for button in ('btnImportFolder', 'btnImportFiles', 'btnImportShubIdx'):
            self.assertIn('R.id.' + button, page)
        # The redesigned layout ships its own string resources (no hardcoded text).
        self.assertTrue((ROOT / 'apps/android/app/src/main/res/values/imports_strings.xml').is_file())


if __name__ == '__main__':
    unittest.main()
