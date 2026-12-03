"""Quick-message storage must be bounded by explicit user management."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
ACTIVITY = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java'


class QuickMessageTests(unittest.TestCase):
    def test_saved_messages_have_visible_manage_and_delete_paths(self):
        source = ACTIVITY.read_text()
        section = source.split('private void addQuickMessageChips', 1)[1].split(
            'private Button quickMessageChip', 1)[0]
        self.assertIn('Manage saved messages', section)
        self.assertIn('kanta.interlude.preset.manage', section)
        self.assertIn('interlude_message_delete', source)
        self.assertIn('customs.remove(index)', source)
        self.assertIn('setInterludeQuickMessagesRaw(quickMessagesRaw(customs))', source)

    def test_interlude_media_has_visible_preview_copy(self):
        source = (ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java').read_text()
        self.assertIn('Interlude image preview', source)
        self.assertIn('Interlude video selected', source)
        self.assertIn('live motion appears on Stage', source)

    def test_quick_messages_use_two_column_rows_not_horizontal_scrolling(self):
        source = ACTIVITY.read_text()
        quick = source.split('private void addQuickMessageChips', 1)[1].split(
            'private Button quickMessageChip', 1)[0]
        self.assertIn('LinearLayout grid = column();', quick)
        self.assertIn('for (int i = 0; i < chips.size(); i += 2)', quick)
        self.assertIn('new LinearLayout.LayoutParams(0, -2, 1)', quick)
        self.assertNotIn('HorizontalScrollView', quick)

    def test_empty_saved_messages_do_not_render_as_chips(self):
        source = ACTIVITY.read_text()
        parser = source.split('private java.util.List<String> parseQuickMessages', 1)[1].split(
            'private String quickMessagesRaw', 1)[0]
        self.assertIn('if (!entry.isEmpty()) out.add(entry);', parser)


if __name__ == '__main__':
    unittest.main()
