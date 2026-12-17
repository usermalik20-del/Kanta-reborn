"""Owner batch (2026-12-18): the pre-song display sequence and the classic pair
gap on narrow stages.

Every played song opens with a grand title card (title + singer, centred) for
about three seconds, then the interlude image owns the intro until the vocal
countdown begins (countdownLength before the first cue) - the interlude must
not linger with the countdown. On narrow portrait stages the classic pair
block is capped at 90% of the width and the font shrinks so both rows stay on
a single line.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / 'apps/android/app/src/main'
J = APP / 'java/ph/kanta/reborn'


def src(*parts):
    return (J / Path(*parts)).read_text(encoding='utf-8')


class PreSongSequenceContractTests(unittest.TestCase):
    def test_title_card_opens_the_song(self):
        session = src('SessionController.java')
        # The windows are computed at audio start, from the melody start and
        # the configured countdown length.
        self.assertIn('titleCardEndReal = t0 + Math.min(3000L, melodyStart - countdownLenMs);',
                      session)
        self.assertIn('interludeCutReal = t0 + melodyStart - countdownLenMs;', session)
        self.assertIn('titleCardStartReal > 0 && now >= titleCardStartReal && now < titleCardEndReal',
                      session)
        # The windows reset with the player.
        self.assertIn('interludeCutReal = -1;\n    ++scoreRequest;', session)

    def test_interlude_window_title_then_interlude_then_countdown(self):
        session = src('SessionController.java')
        # The old "never during playback" gate is gone: the interlude owns the
        # intro, until the title card and the countdown own their windows.
        self.assertNotIn('if (playing && !lyrics.isEmpty()) return false;', session)
        self.assertIn('if (now < titleCardEndReal) return false;', session)
        self.assertIn('if (interludeCutReal > 0 && now >= interludeCutReal) return false;',
                      session)

    def test_default_countdown_lands_about_five_seconds_before_the_lyrics(self):
        store = src('settings/SettingsStore.java')
        self.assertIn('prefs.getInt(KEY_COUNTDOWN_LENGTH, 5)', store)


class TitleCardContractTests(unittest.TestCase):
    def test_embedded_stage_renders_the_title_card(self):
        presenter = src('stage/StagePresenterImpl.java')
        self.assertIn('boolean titleCard = session.titleCardActive();', presenter)
        self.assertIn('lyricStage.setTitleCard(titleCard,', presenter)
        stage = src('stage/LyricStage.java')
        self.assertIn('public void setTitleCard(boolean active, String title, String singer, long endRealtimeMs)',
                      stage)
        self.assertIn('drawTitleCard(canvas)', stage)
        self.assertIn('postInvalidateOnAnimation()', stage)
        # The card never allocates: dedicated paints, no per-frame strings.
        self.assertIn('titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);', stage)
        self.assertNotIn('titleCardSinger.toUpperCase', stage.split('private void drawTitleCard')[1].split('\n  }')[0])

    def test_fullscreen_stage_renders_the_title_card(self):
        view = src('StageView.java')
        self.assertIn('if (session.titleCardActive() && session.current != null) {', view)
        self.assertIn('drawTitleCard(canvas, w, h, contentTop + safeInset, contentBottom + safeInset);',
                      view)
        self.assertIn('|| session.titleCardActive()', view)

    def test_singer_name_with_artist_fallback(self):
        presenter = src('stage/StagePresenterImpl.java')
        block = presenter.split('lyricStage.setTitleCard(titleCard,', 1)[1].split(');', 1)[0]
        self.assertIn('session.singer', block)
        self.assertIn('current.artist', block)


class ClassicNarrowStageContractTests(unittest.TestCase):
    def test_pair_block_is_capped_and_fits_single_line(self):
        stage = src('stage/LyricStage.java')
        self.assertIn('int classicCap = Math.min(Math.round(width * .9f), Math.round(size * 20f));',
                      stage)
        self.assertIn('if (longest > classicCap) {', stage)
        self.assertIn('size = size * classicCap / (float) longest;', stage)
        view = src('StageView.java')
        self.assertIn('int classicCap = Math.min(Math.round(width * .9f), Math.round(font * 20f));',
                      view)
        self.assertIn('if (longest > classicCap) font = font * classicCap / (float) longest;',
                      view)


if __name__ == '__main__':
    unittest.main()
