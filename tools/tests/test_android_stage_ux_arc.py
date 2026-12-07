"""Contracts for the stage UX arc: keypad default, removable Default Library,
foldable menu sections, merged utility features, equalizer re-attach, and the
website look of the Menu/Imports surfaces.
"""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def read(path):
    return (JAVA / path).read_text()


class StageUxArcTests(unittest.TestCase):
    def test_stage_defaults_to_persisted_number_keypad(self):
        screen = read('ui/HomeScreen.java')
        self.assertIn('default boolean keypadNumbers() { return true; }', screen)
        self.assertIn('default void onKeyModeChanged(boolean numbers) {}', screen)
        self.assertIn('setKeyModeNumbers(listener != null ? listener.keypadNumbers() : true)', screen)
        activity = read('MainActivity.java')
        self.assertIn('new SettingsStore(MainActivity.this).getKeypadNumbers()', activity)
        self.assertIn('new SettingsStore(MainActivity.this).setKeypadNumbers(numbers)', activity)
        settings = read('settings/SettingsStore.java')
        self.assertIn('KEY_KEYPAD_NUMBERS = "ui.keypad.numbers"', settings)
        self.assertIn('getBoolean(KEY_KEYPAD_NUMBERS, true)', settings)

    def test_default_library_is_removable_and_stays_removed(self):
        repo = read('LibraryRepository.java')
        self.assertIn('if (MusicSource.DEFAULT.equals(id)) defaultLibraryRemoved = true;', repo)
        self.assertIn('root.put("defaultLibraryRemoved", defaultLibraryRemoved)', repo)
        self.assertIn('root.optBoolean("defaultLibraryRemoved", false)', repo)
        self.assertIn('if (!defaultLibraryRemoved)', repo)
        self.assertNotIn('Default Library cannot be removed', repo)
        activity = read('MainActivity.java')
        self.assertIn('boolean isDefault = source.sourceType == MusicSource.SourceType.DEFAULT;', activity)
        self.assertIn('This removes every song in your Default Library from KANTA.', activity)

    def test_menu_sections_fold_on_heading_tap(self):
        surface = read('ui/MenuSurface.java')
        self.assertIn('foldedSections.contains(key)', surface)
        self.assertIn('content.setVisibility(folded ? View.GONE : View.VISIBLE)', surface)
        self.assertIn('headingRow.setOnClickListener(v -> {', surface)
        self.assertIn('(folded ? "Expand " : "Collapse ") + title', surface)
        # Tapping a heading folds the card; it re-expands for the next session.
        self.assertIn('if (nowFolded) foldedSections.add(key)', surface)
        self.assertIn('chevron.setRotation(nowFolded ? 0f : 90f)', surface)

    def test_website_look_on_menu_and_imports(self):
        theme = read('ui/KantaTheme.java')
        self.assertIn('BRAND_PINK = 0xFFFF3D7F', theme)
        self.assertIn('ACCENT_GOLD = 0xFFF7C968', theme)
        self.assertIn('TEXT_PERIWINKLE = 0xFF9BA4D4', theme)
        self.assertIn('public static TextView gradientTitle(Context context, String text, float sizeSp)', theme)
        self.assertIn('new android.graphics.LinearGradient(', theme)
        surface = read('ui/MenuSurface.java')
        self.assertIn('KantaTheme.gradientTitle(context, title, sp)', surface)
        self.assertIn('KantaTheme.edgeLitCard(', surface)
        self.assertIn('KantaTheme.TEXT_PERIWINKLE, false', surface)
        self.assertIn('KantaTheme.ACCENT_GOLD, 0xFFF0B352', surface)
        activity = read('MainActivity.java')
        # The redesigned Imports tab carries the website look through the theme
        # above; it inflates the owner layout and keeps the distinct tagged sources.
        page = activity.split('private void importsPage()', 1)[1].split(
            'private void showSourceTracks', 1)[0]
        self.assertIn('R.layout.view_imports_tab_redesigned', page)
        for tag in ('kanta.imports.page', 'kanta.imports.folder',
                    'kanta.imports.files', 'kanta.imports.shubidx'):
            self.assertIn('"' + tag + '"', page)
        # The album action rows in the redesigned layout are LinearLayouts
        # (icon + label + chevron); declaring them TextView in code throws a
        # ClassCastException when an album is imported. The Show/Hide label is
        # its own TextView (tvAlbumTracksLabel) inside the row.
        self.assertIn('View tracks = card.findViewById(R.id.btnShowAlbumTracks)', page)
        self.assertIn('TextView tracksLabel = card.findViewById(R.id.tvAlbumTracksLabel)', page)
        self.assertIn('View songbook = card.findViewById(R.id.btnGenerateAlbumSongbook)', page)
        self.assertIn('View remove = card.findViewById(R.id.btnRemoveAlbum)', page)

    def test_utility_features_moved_into_their_menus(self):
        activity = read('MainActivity.java')
        # The long-press utility popup on the nav buttons is gone (other views
        # keep their own long-press menus, e.g. the theme preset chips)...
        self.assertNotIn('showWorkspaceActions', activity)
        nav = activity.split('for (String name : new String[] {"Home", "Imports", PDF_SONGBOOKS, "Queue", "More"})', 1)[1]
        self.assertNotIn('setOnLongClickListener', nav.split('navigationButtons.put', 1)[0])
        self.assertNotIn('controlsAccessory', activity)
        workspace = read('KantaWorkspace.java')
        self.assertNotIn('ACCESSORY_MORE', workspace)
        # ...and each hidden feature now lives where it belongs.
        self.assertIn('"Queue".equals(name) ? R.string.nav_up_next', activity)
        self.assertNotIn('addMenuRow(core, "display", "Fullscreen stage"', activity)
        practice = activity.split('private StageControlsPanel makeStageControls(', 1)[1].split(
            'private Button addStageControl(', 1)[0]
        for action in ('pitch-practice', 'voice-coach', 'pitch-settings'):
            self.assertIn('"' + action + '"', practice)
        self.assertIn('presentAccessory(KantaWorkspace.ACCESSORY_PITCH_GAME)', practice)
        self.assertIn('presentAccessory(KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT)', practice)
        self.assertIn('showPitchSettings()', practice)

    def test_equalizer_preset_survives_song_transition(self):
        controller = read('SessionController.java')
        retry = controller.split('private void tickEqualizerRetry(', 1)[1].split('public long position()', 1)[0]
        # The re-attach window is a full minute, not the six seconds that let
        # the stored preset drop when the next song's session bound late.
        self.assertIn('if (++equalizerRetries >= 120)', retry)
        runtime = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('kanta.settings.eq.preset.vocal-clarity', runtime)
        self.assertIn('Equalizer preset reverted after the song transition', runtime)
        self.assertIn('Equalizer did not re-attach to the successor song\'s session', runtime)

    def test_runtime_covers_keypad_default_and_eq_preset(self):
        compact = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/ui/CompactLandscapeChecks.java').read_text()
        self.assertIn('The stage must default to the number keypad', compact)
        self.assertIn('One toggle press must switch the keypad to letters', compact)
        runtime = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('keyboard_keypad_letters_label', runtime)
        self.assertIn('Vocal clarity preset did not respond', runtime)


if __name__ == '__main__':
    unittest.main()
