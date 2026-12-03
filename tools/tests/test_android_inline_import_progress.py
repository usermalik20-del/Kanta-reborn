"""Source-level guards for source-attached, nonmodal import feedback."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
ACTIVITY = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java'
PANEL = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/ui/ImportProgressPanel.java'


class InlineImportProgressTest(unittest.TestCase):
    def test_progress_is_rendered_at_the_source_not_in_a_dialog(self):
        source = ACTIVITY.read_text()
        self.assertNotIn('importProgressDialog', source)
        self.assertNotIn('showImportProgress()', source)
        for origin in ('FOLDER', 'FILES', 'SHUBIDX', 'SOUNDFONT'):
            self.assertIn('ImportProgressPanel.' + origin, source)
        self.assertIn('importProgress.addTo(', source)
        self.assertIn('importProgress.addTo(this, soundFonts, ImportProgressPanel.SOUNDFONT', source)
        self.assertIn('session.cancelImports()', source)

    def test_snapshot_has_real_indeterminate_and_completion_states(self):
        source = PANEL.read_text()
        for marker in ('total <= 0', 'if (total > 0)', 'void complete(boolean completed',
                       'if (!cancelling)', 'kanta.imports.progress.status.',
                       'kanta.imports.progress.cancel.'):
            self.assertIn(marker, source)
        self.assertNotIn('Toast.', source)


if __name__ == '__main__':
    unittest.main()
