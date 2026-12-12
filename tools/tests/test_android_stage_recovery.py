"""Regression contracts for the 2026-12-12 field reports on the SO-51A.

The reports covered: (1) Play/Next silently no-op after a song because a detached
countdown never completed its pending start; (2) the interlude only showed the
countdown between songs; (3) the loop could share audio time with playback;
(4) menu sliders snapped back when a page rebuild detached them mid-drag;
(5) playback-effect chip selections had no immediate UI feedback.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'
COUNTDOWN = (MAIN / 'stage' / 'CountdownStage.java').read_text()
PRESENTER = (MAIN / 'stage' / 'StagePresenterImpl.java').read_text()
STAGEVIEW = (MAIN / 'StageView.java').read_text()
SESSION = (MAIN / 'SessionController.java').read_text()
ACTIVITY = (MAIN / 'MainActivity.java').read_text()


def method_body(source, start_marker, stop_markers):
    start = source.index(start_marker)
    stop = len(source)
    for marker in stop_markers:
        index = source.find(marker, start + len(start_marker))
        if index != -1:
            stop = min(stop, index)
    return source[start:stop]


class StageRecoveryContractTest(unittest.TestCase):
    def test_detached_countdown_completes_the_pending_start(self):
        body = method_body(
            COUNTDOWN, 'protected void onDetachedFromWindow()', ['@Override'])
        self.assertIn('running && listener != null', body)
        self.assertIn('finished.onComplete()', body)
        # The completion must fire only for a running count, and the normal
        # cancel path must stay silent so explicit cancels are not duplicated.
        self.assertIn('} else {\n      cancel();', body)

    def test_between_song_interlude_owns_the_stage(self):
        # Embedded stage: text and image follow interludeShownNow (between songs),
        # not only preSongInterludeActive (first cue onward). A song must be bound for
        # the interlude to own the stage; with nothing bound, the idle standby prompt
        # (K A N T A / THE STAGE IS YOURS / 000000) must stay visible.
        self.assertIn('current != null && session.interludeShownNow()', PRESENTER)
        self.assertIn('session.foregroundActive()', PRESENTER)
        self.assertIn('lyricStage.setInterludeText(interludeText)', PRESENTER)
        self.assertIn('interludeShown ? session.interludeImage() : null', PRESENTER)
        # The ready-to-sing prompt must not stack over the interlude.
        self.assertIn('presenceOverlay.setVisibility(android.view.View.GONE)', PRESENTER)
        # Fullscreen/PiP renderer draws the same interlude and animates it.
        self.assertIn('boolean interlude = session.interludeShownNow();', STAGEVIEW)
        self.assertIn('boolean interludeFrames = session.interludeShownNow()', STAGEVIEW)
        # The number between songs is a glance cue: bright and large.
        dots = method_body(STAGEVIEW, 'private void drawCountdownDots(Canvas canvas, float w)',
                           ['  private void', '  private static'])
        self.assertIn('dp(9)', dots)
        self.assertIn('0xFF76E4FF', dots)

    def test_idle_interlude_is_not_hidden_by_standby_early_return(self):
        lyric = (MAIN / 'stage' / 'LyricStage.java').read_text()
        draw = method_body(lyric, 'protected void onDraw(Canvas canvas)', ['  private '])
        self.assertNotIn('if (standby) return;', draw)
        self.assertIn('if (standby && !idleInterlude) return;', draw)
        self.assertIn('boolean interlude = idleInterlude', draw)
        self.assertIn('cues.length == 0 ? null : cues[Math.max(0, index)]', draw)
        presenter = method_body(PRESENTER, 'public void refresh()', ['  private '])
        self.assertIn('lyricStage.setStandby(standby && !interludeShown)', PRESENTER)

    def test_stage_next_is_present_and_uses_controller_intent(self):
        home = (MAIN / 'ui' / 'HomeScreen.java').read_text()
        self.assertIn('listener.onNextSong()', home)
        self.assertIn('R.string.stage_next', home)
        self.assertIn('R.drawable.kanta_next_color', home)
        self.assertIn('onNextSong() { if (!isBrowserActive()) session.next(); }', ACTIVITY)
        self.assertIn('"kanta.stage.song-action.next",', ACTIVITY)

    def test_default_interlude_wait_has_a_visible_countdown(self):
        session = method_body(SESSION, 'private void nextIfReserved(ScoreResultTier tier)',
                              ['  /** The music-session equalizer owner;'])
        self.assertIn('int timerSeconds = settings.getInterludeTimerSeconds();', session)
        self.assertIn('int countdownSeconds = timerSeconds > 0 ? timerSeconds : 3;', session)
        self.assertIn('interludeTimerEndsAt = SystemClock.elapsedRealtime() + delay;', session)
        self.assertIn('if (timerSeconds > 0) {', session)
        main = method_body(ACTIVITY, 'private void refreshStageTimerPill()',
                           ['  private void refreshFullscreenControls()'])
        self.assertIn('remaining >= 0', main)
        self.assertIn('session.queue.peek() != null', main)

    def test_loop_never_shares_audio_with_playback(self):
        body = method_body(SESSION, 'private void updateIntermission()', ['  void useBundledInterlude'])
        self.assertIn('pending == null', body)
        self.assertIn('player == null', body)

    def test_play_noops_are_diagnosable(self):
        toggle = method_body(SESSION, 'void toggle() {', ['  void pause()'])
        self.assertIn('Play ignored', toggle)
        self.assertIn('diagnostics.record', toggle)
        nxt = method_body(SESSION, 'void next() {', ['  void playSearchResult'])
        self.assertIn('Next ignored', nxt)

    def test_menu_slider_drag_survives_page_publish(self):
        self.assertIn('private boolean draggingMenuSlider;', ACTIVITY)
        self.assertIn('private android.widget.SeekBar draggingMenuSliderBar;', ACTIVITY)
        # Every generic menu slider and the shared seek listener flag the drag.
        self.assertGreaterEqual(ACTIVITY.count('draggingMenuSlider = true;'), 2)
        # A page publish while the bar is attached refreshes the stage in place
        # instead of rebuilding the page from under the finger.
        guard = method_body(ACTIVITY, 'if (draggingMenuSlider && lowerUtilityAccessory == null)',
                            ['    musicVolumeSlider = null;'])
        self.assertIn('draggingMenuSliderBar.getParent() == null', guard)
        self.assertIn('stagePresenter.refresh()', guard)
        self.assertIn('return;', guard)

    def test_effect_state_changes_publish_immediately(self):
        for setter in ('public synchronized void setReverbPreset(int preset)',
                       'public synchronized void setChorusPreset(int preset)',
                       'public synchronized void setReverbCustom(float room, float damp, float width, float level)',
                       'public synchronized void setChorusCustom(int voices, float level, float speed, float depth, int type)'):
            body = method_body(SESSION, setter, ['  }'])
            self.assertIn('applySoundFontEffects();', body, setter)
            self.assertIn('publish();', body, setter)
            # The feedback publish must come after the effect is applied, so the
            # rebuilt page shows the new selection, not the old one.
            self.assertLess(body.index('applySoundFontEffects();'), body.index('publish();'))


if __name__ == '__main__':
    unittest.main()
