"""K-Book and Up Next are direct tabs, not duplicate Menu actions."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
ACTIVITY = (ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java').read_text()
RUNTIME = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
STRINGS = (ROOT / 'apps/android/app/src/main/res/values/strings.xml').read_text()


class KBookUpNextDockTests(unittest.TestCase):
    def test_five_direct_destinations_have_labels_and_own_icons(self):
        dock = ACTIVITY.split('Bottom navigation is one continuous floating dock', 1)[1].split('root.addView(tabs)', 1)[0]
        self.assertIn('new String[] {"Home", "Imports", PDF_SONGBOOKS, "Queue", "More"}', dock)
        for key, icon in [('PDF_SONGBOOKS', 'kanta_menu_books'), ('"Queue"', 'kanta_menu_queue')]:
            self.assertIn(f'{key}.equals(name) ? R.drawable.{icon}', dock)
        self.assertIn('<string name="nav_k_book">K-Book</string>', STRINGS)
        self.assertIn('<string name="nav_up_next">Up Next</string>', STRINGS)
        self.assertIn('b.setContentDescription(getString(labelId));', dock)
        self.assertIn('b.setMinHeight(dp(48));', dock)

    def test_dock_history_and_one_active_selection(self):
        select = ACTIVITY.split('private void selectMainMenu(', 1)[1].split('private void rememberMenuRoute(', 1)[0]
        self.assertIn('if (!"More".equals(destination))', select)
        self.assertIn('if (inMenu) rememberMenuRoute();', select)
        self.assertIn('navigationParents.clear();', select)
        self.assertIn('navigationParents.addAll(menuParents);', select)
        active = ACTIVITY.split('for (Map.Entry<String, Button> entry : navigationButtons.entrySet())', 1)[1].split('nav.setSelected(active);', 1)[0]
        self.assertIn('entry.getKey().equals(tab)', active)
        self.assertIn('!PDF_SONGBOOKS.equals(tab)', active)
        self.assertIn('!"Queue".equals(tab)', active)

    def test_existing_screens_remain_owned_by_their_pages(self):
        self.assertIn('case PDF_SONGBOOKS:\n        pdfSongbooks.mount(body, this::navigateBack, this::songbookExports);', ACTIVITY)
        self.assertIn('case "Queue":\n        queueScreen();', ACTIVITY)
        menu = ACTIVITY.split('private void moreGroup()', 1)[1].split('private void addMenuRow(', 1)[0]
        self.assertNotIn('addMenuRow(core, "import-pdf"', menu)
        self.assertNotIn('addMenuRow(core, "queue"', menu)

    def test_runtime_probes_dock_taps_selection_and_phone_bounds(self):
        for text in ('kanta.nav.PDF Songbooks', 'kanta.nav.Queue',
                     'Up Next dock was not selected', 'Menu dock did not restore after K-Book',
                     'new String[] {"Home", "Imports", "PDF Songbooks", "Queue", "More"}'):
            self.assertIn(text, RUNTIME)


if __name__ == '__main__':
    unittest.main()
