"""Batch: fixed two-row lyrics, adaptive size, sync removal, title/singer placement,
mini-stage mirror, and bundled SoundFont removal.

The stage always renders exactly two rows - the sung line and the next line - at
fixed anchors (the sung line never switches places), the block height is reserved
for the second row even when the song has no more lines, and the text size is
proportional to the viewport so phones, tablets and TV stages all read naturally
(roughly 20% smaller on a typical phone than the old fixed floor).
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')


class TwoRowLyricContractTests(unittest.TestCase):
    def test_every_renderer_keeps_two_fixed_rows(self):
        stage = src('StageView.java')
        self.assertIn('boolean showUpcoming = true;', stage)
        embedded = src('stage/LyricStage.java')
        self.assertIn('Two rows are always present', embedded)
        # The style snapshot stops consulting the retired two/multi preference.
        presenter = src('stage/StagePresenterImpl.java')
        self.assertNotIn('lyricLines()', presenter)

    def test_second_row_is_reserved_when_empty(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertIn('Two rows are always present', layout)
        self.assertIn('StaticLayout blank = create("", previewStyle, width', layout)

    def test_lyric_size_is_proportional_to_the_viewport(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertIn('widthDp / 8.3f', layout)
        self.assertIn('widthDp / 10f', layout)
        # The old flat floor is gone; a phone lands near ~49sp instead of 62sp.
        self.assertNotIn('Math.max(62f', layout)

    def test_lines_preference_is_not_rendered(self):
        # The setting stays stored (reset hygiene) but no renderer reads it.
        self.assertNotIn('lyricLines()', src('StageView.java'))
        self.assertNotIn('lyricLines()', src('stage/LyricStage.java'))
        activity = src('MainActivity.java')
        self.assertNotIn('kanta.lyrics.lines', activity)
        res = (ROOT / 'apps/android/app/src/main/res/values').joinpath(
            'lyrics_style_strings.xml').read_text(encoding='utf-8')
        self.assertNotIn('lyrics_lines', res)


class LyricSyncRemovalContractTests(unittest.TestCase):
    def test_no_sync_controls_remain(self):
        activity = src('MainActivity.java')
        for marker in ('stageSyncPill', 'stageSyncValue', 'draggingLyricSync',
                       'syncOffsetLabel', 'kanta.lyrics.sync', 'kanta.stage.sync'):
            self.assertNotIn(marker, activity)
        values = (ROOT / 'apps/android/app/src/main/res/values/strings.xml').read_text(
            encoding='utf-8')
        self.assertNotIn('lyrics_sync', values)

    def test_per_song_offset_api_stays_intact(self):
        # Only the UI was removed; the storage + accessors remain for data safety.
        store = src('settings/SettingsStore.java')
        self.assertIn('getLyricSyncOffsetMs()', store)
        session = src('SessionController.java')
        self.assertIn('lyricSyncOffsetMs()', session)


class TitleAndSingerPlacementContractTests(unittest.TestCase):
    def test_stage_header_is_the_only_song_identity_surface(self):
        activity = src('MainActivity.java')
        self.assertNotIn('kanta.fullscreen.title', activity)
        self.assertNotIn('kanta.fullscreen.artist', activity)
        # The fullscreen dock keeps the time and transport only.
        self.assertIn('kanta.fullscreen.time', activity)
        # The stage-top header keeps "Title · Singer".
        self.assertIn('StagePresenterImpl.songTitleHeader(session.current)',
                      src('StageView.java'))

    def test_artist_is_parsed_at_import(self):
        library = src('LibraryRepository.java')
        self.assertIn('SongMetadata.mp3(temp)', library)
        self.assertIn('SongMetadata.wav(temp)', library)
        self.assertIn('artistTitleFromFileName(baseName)', library)
        metadata = (JAVA / 'core/SongMetadata.java').read_text(encoding='utf-8')
        for marker in ('TIT2', 'TPE1', 'ID3v1', 'INAM', 'IART', 'ISO-8859-1',
                       'artistTitleFromFileName'):
            self.assertIn(marker, metadata)
        # Existing rows backfill on load so "Title · Singer" appears without re-import.
        self.assertIn('recovered.isEmpty()', library)


class MiniStageMirrorContractTests(unittest.TestCase):
    def test_preview_shows_the_stage_background(self):
        activity = src('MainActivity.java')
        block = activity.split('private Bitmap previewBackgroundBitmap(', 1)[1].split(
            '\n  }', 1)[0]
        self.assertIn('session.scenic', block)
        self.assertIn('kanta_stage_tv', block)
        self.assertIn('kanta_stage_phone', block)

    def test_preview_chip_carries_title_and_singer(self):
        activity = src('MainActivity.java')
        refresh = activity.split('private void refreshVisualsPreview()', 1)[1].split(
            '\n  private String', 1)[0]
        self.assertIn('preview.setChip(song == null ? "" : '
                      'ph.kanta.reborn.stage.StagePresenterImpl.songTitleHeader(song)',
                      refresh)
        self.assertIn('boolean upcomingVisible = true;', refresh)


class BundledSoundFontRemovalContractTests(unittest.TestCase):
    def test_apk_carries_no_soundfont(self):
        starter = ROOT / 'apps/android/app/src/main/assets/starter'
        self.assertFalse(list(starter.glob('**/*.sf2')),
                         'bundled SoundFonts must not ship in the APK')
        library = src('LibraryRepository.java')
        self.assertNotIn('BUNDLED_SOUNDFONTS', library)
        self.assertNotIn('starter/kanta-tone', library)
        self.assertNotIn('installBundledSoundFont', library)

    def test_bank_less_state_is_supported(self):
        library = src('LibraryRepository.java')
        # A missing bank yields null (not a phantom fallback file).
        self.assertIn('return null;', library.split('SoundFontSource soundFont()', 1)[1]
                      .split('\n  }', 1)[0])
        # Downloads become active automatically when nothing else is installed.
        self.assertIn('selectedBank.isEmpty()', library)
        session = src('SessionController.java')
        self.assertIn('No SoundFont selected', session)

    def test_ci_and_tests_use_the_external_fixture(self):
        workflow = (ROOT / '.github/workflows/android-validation.yml').read_text(
            encoding='utf-8')
        self.assertIn('apps/android/tests/fixtures/kanta-tone.sf2', workflow)
        fixture = ROOT / 'apps/android/tests/fixtures/kanta-tone.sf2'
        self.assertTrue(fixture.exists() and fixture.stat().st_size > 500)
        provider = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/'
                     'FixtureProvider.java').read_text(encoding='utf-8')
        self.assertIn('soundfont/kanta-tone.sf2', provider)
        self.assertTrue((ROOT / 'apps/android/app/src/androidTest/assets/soundfont/'
                         'kanta-tone.sf2').exists())

    def test_runtime_checks_expect_no_bundled_banks(self):
        checks = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/'
                   'RuntimeChecks.java').read_text(encoding='utf-8')
        self.assertNotIn('kanta_reborn_karaokelive_gm_v3', checks)
        self.assertNotIn('KANTA original tone', checks)
        self.assertIn('session.soundFonts.size() == 1', checks)


if __name__ == '__main__':
    unittest.main()
