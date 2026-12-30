"""Batch: fullscreen mirrors the Stage landscape layout in both orientations,
font selection reaches the live stage, and the interlude keeps the dim first
lyric line during the countdown.

Owner request (2026-12-17, superseded 2026-12-29 for the landscape-only part):
- Fullscreen follows the app's orientation (no forced landscape): landscape
  docks the utility pane to the right beside the stage, portrait docks it to
  the bottom under the stage. Either way the pane is a layout sibling of the
  stage, there is no bottom menu dock, and a chevron toggles the pane on/off.
  The Display setting still offers Auto / Landscape only.
- Selecting a lyric font must persist in the current view: FontStore lives
  outside the session publish flow, so every live stage surface is pushed the
  new face (the draw-path typeface diff then applies it).
- The interlude stays on stage until the first sung line, and across the vocal
  countdown the preloaded dim first line renders alongside it instead of the
  stage going blank of lyrics.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')


class FullscreenModeToggleTests(unittest.TestCase):
    def test_fullscreen_is_a_clean_stage_surface(self):
        activity = src('MainActivity.java')
        block = activity.split('void fullscreen() {', 1)[1].split('private Button transportButton', 1)[0]
        # Negation: the 2026-12-29 docked pane design is retired.
        self.assertNotIn('"kanta.fullscreen.side-panel"', block)
        self.assertNotIn('InlineKeyboard', block)
        self.assertNotIn('applyFullscreenDockOrientation', block)
        # The chevron is the global toggle: clicking it exits fullscreen.
        self.assertIn('chevron.setOnClickListener(v -> closeFullscreen());', block)
        self.assertIn('"kanta.fullscreen.chevron"', block)
        # The stored orientation lock comes back when the dialog closes.
        dismiss = block.split('fullscreen.setOnDismissListener(', 1)[1]
        self.assertIn('applyRequestedOrientation();', dismiss.split('fullscreenChevron = null;', 1)[0])

    def test_stage_landscape_chevron_enters_fullscreen(self):
        activity = src('MainActivity.java')
        # In Stage landscape, a matching chevron toggle exists at the right edge.
        self.assertIn('"kanta.stage.fullscreen.chevron"', activity)
        self.assertIn('stageFullscreenChevron.setOnClickListener(v -> fullscreen());', activity)

    def test_fullscreen_has_no_bottom_menu_dock(self):
        activity = src('MainActivity.java')
        block = activity.split('void fullscreen() {', 1)[1]
        # Negation: the old bottom dock (time line + transport row + Up Next ticker)
        # is gone; the chevron is the only surviving control surface.
        self.assertNotIn('"kanta.fullscreen.dock"', activity)
        self.assertNotIn('"kanta.fullscreen.time"', activity)
        self.assertNotIn('"kanta.fullscreen.restart"', activity)
        self.assertNotIn('"kanta.fullscreen.play-pause"', activity)
        self.assertNotIn('"kanta.fullscreen.next"', activity)
        self.assertNotIn('details.addView(timeline)', activity)
        self.assertIn('"kanta.fullscreen.chevron"', block)

    def test_portrait_option_is_retired(self):
        activity = src('MainActivity.java')
        # The orientation pills offer Auto and Landscape only.
        pills = activity.split('pillGroup("kanta.display.orientation"', 1)[1].split('}));', 1)[0]
        self.assertNotIn('display_portrait', pills)
        self.assertIn('"landscape".equals(orientation) ? 1 : 0', pills)
        self.assertIn('index == 0 ? "auto" : "landscape"', pills)
        # No portrait lock anywhere in the orientation applier.
        applier = activity.split('private void applyRequestedOrientation()', 1)[1].split('\n  }', 1)[0]
        self.assertNotIn('SCREEN_ORIENTATION_PORTRAIT', applier)
        # The retired string is gone from resources.
        strings = (ROOT / 'apps/android/app/src/main/res/values/strings.xml').read_text(encoding='utf-8')
        self.assertNotIn('name="display_portrait"', strings)

    def test_legacy_stored_portrait_normalizes_to_auto(self):
        store = src('settings/SettingsStore.java')
        getter = store.split('public String getDisplayOrientation()', 1)[1].split('\n  }', 1)[0]
        self.assertNotIn('"portrait".equals(o)', getter)
        self.assertIn('return "landscape".equals(o) ? o : "auto";', getter)


class FontSelectionReachesLiveStageTests(unittest.TestCase):
    def test_font_change_invalidates_every_live_stage_surface(self):
        activity = src('MainActivity.java')
        note = activity.split('private void noteLyricsFontChanged()', 1)[1].split('\n  }', 1)[0]
        self.assertIn('stagePresenter.fontChanged();', note)
        self.assertIn('fullscreenStage.fontChanged();', note)
        self.assertIn('externalStage.fontChanged();', note)
        # Every surface exposes the push.
        self.assertIn('public void fontChanged()', src('stage/LyricStage.java'))
        self.assertIn('public void fontChanged()', src('stage/StagePresenterImpl.java'))
        self.assertIn('void fontChanged()', src('StageSurface.java'))
        # LyricStage resets the applied-face memo so the draw-path diff re-runs.
        stage = src('stage/LyricStage.java')
        block = stage.split('public void fontChanged()', 1)[1].split('}', 1)[0]
        self.assertIn('appliedTypeface = null;', block)
        self.assertIn('invalidate();', block)


class InterludeCountdownLyricsTests(unittest.TestCase):
    def test_prepare_exposes_identity_and_cues_before_the_countdown(self):
        session = src('SessionController.java')
        prepare = session.split('private void prepare(ReservationQueue.Entry entry, boolean queued, int countdownSeconds)',
                               1)[1]
        post = prepare.split('main.post(', 1)[1].split('PlaybackBackend.Callback callbacks =', 1)[0]
        self.assertIn('current = entry.song;', post)
        self.assertIn('lyrics = cues;', post)
        # started() still re-asserts both when audio lands.
        started = session.split('public void started(PlaybackBackend candidate)', 1)[1].split('public void completed(', 1)[0]
        self.assertIn('lyrics = cues;', started)
        self.assertIn('current = entry.song;', started)

    def test_fullscreen_stage_keeps_the_dim_pair_during_the_countdown(self):
        view = src('StageView.java')
        self.assertIn('boolean countdownActive = session.countdownRemainingMs() >= 0;', view)
        # Slots are no longer dropped just because the interlude is visible.
        self.assertNotIn('session.current == null || session.lyrics.isEmpty() || interludeVisible', view)
        self.assertIn('interludeVisible && !countdownActive ? ""', view)

    def test_embedded_stage_keeps_the_dim_pair_during_the_countdown(self):
        stage = src('stage/LyricStage.java')
        self.assertIn('boolean countdownActive = countdownFadeDurationMs > 0 && countdownFadeStartMs >= 0;', stage)
        self.assertIn('(interlude && !countdownActive) || cues.length == 0', stage)
        self.assertIn('(interlude && !countdownActive) ? "" : slotLine(slots, bottomIndex);', stage)


if __name__ == '__main__':
    unittest.main()
