"""Ticker source contracts; measured behavior belongs to Android RuntimeChecks.

The ticker was migrated to Kotlin in the wave 2.5 component migration; the
source path resolves to ``.java`` or ``.kt`` and each marker pins the same
behavior in the syntax of the language that is present.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def ticker_source():
    path = JAVA / 'ui/components/UpNextTicker.java'
    if not path.exists():
        path = JAVA / 'ui/components/UpNextTicker.kt'
    return path, path.read_text()


class UpNextTickerTests(unittest.TestCase):
    def test_bounded_native_marquee_with_accessible_text(self):
        path, source = ticker_source()
        if path.suffix == '.kt':
            markers = ('TextUtils.TruncateAt.MARQUEE', 'marqueeRepeatLimit = -1',
                       'minOf(MAX_ITEMS, entries.size)', 'bounded(entry.song.title, 60)',
                       'bounded(entry.singer, 30)', 'entries.size - MAX_ITEMS',
                       'Up next · ', 'isFocusable = false', 'isClickable = false')
            guard = 'TextUtils.equals(text.text.toString(), next)'
        else:
            markers = ('TextUtils.TruncateAt.MARQUEE', 'setMarqueeRepeatLimit(-1)',
                       'Math.min(MAX_ITEMS, entries.size())', 'bounded(entry.song.title, 60)',
                       'bounded(entry.singer, 30)', 'entries.size() - MAX_ITEMS',
                       'Up next · ', 'setFocusable(false)', 'setClickable(false)')
            guard = 'TextUtils.equals(text.getText(), next)'
        for marker in markers:
            self.assertIn(marker, source)
        self.assertIn(guard, source)
        for forbidden in ('Handler', 'Timer', 'postDelayed', 'requestFocus'):
            self.assertNotIn(forbidden, source)

    def test_short_metadata_returns_before_codepoint_truncation(self):
        path, source = ticker_source()
        if path.suffix == '.kt':
            short_return = 'if (count <= max) return clean'
            offset = 'clean.offsetByCodePoints(0, max)'
        else:
            short_return = 'if (count <= max) return clean;'
            offset = 'clean.offsetByCodePoints(0, max)'
        self.assertIn(short_return, source)
        self.assertIn(offset, source)
        self.assertLess(source.index(short_return), source.index(offset))

    def test_stops_for_host_visibility_and_detach(self):
        path, source = ticker_source()
        if path.suffix == '.kt':
            markers = ('fun setVisualActive(active: Boolean)',
                       'style == "ticker"', 'visualActive &&',
                       'isAttachedToWindow()', 'isShown',
                       'windowVisibility == VISIBLE',
                       'override fun onDetachedFromWindow()', 'text.isSelected = false',
                       'override fun onVisibilityChanged(',
                       'override fun onWindowVisibilityChanged(')
            card, badge = '"card" ->', '"badge" ->'
            count = 'append(entries.size).append(" in queue")'
        else:
            markers = ('setVisualActive(boolean active)',
                       'style.equals("ticker") && visualActive',
                       'isAttachedToWindow() && isShown()',
                       'onDetachedFromWindow()', 'text.setSelected(false)',
                       'onVisibilityChanged(View changedView, int visibility)',
                       'onWindowVisibilityChanged(int visibility)')
            card, badge = 'style.equals("card")', 'style.equals("badge")'
            count = 'entries.size()).append(" in queue")'
        for marker in markers:
            self.assertIn(marker, source)
        # Batch G: only the ticker style scrolls; card/badge are static.
        self.assertIn(card, source)
        self.assertIn(badge, source)
        self.assertIn(count, source)

    def test_stage_renderers_project_fifo_without_removing_repeats(self):
        for filename, snapshot in [('stage/StagePresenterImpl.java', 'queue.snapshot()'),
                                   ('StageSurface.java', 'session.queue.snapshot()')]:
            with self.subTest(filename=filename):
                source = (JAVA / filename).read_text()
                # Both renderers may blank the projection via the interlude's
                # "Show Up Next" toggle, but the source is always the unmodified
                # queue snapshot.
                self.assertIn(snapshot, source)
                self.assertIn('upNextTicker.updateFromSnapshot(', source)
                if filename == 'StagePresenterImpl.java':
                    self.assertNotIn('.distinct()', source)
                self.assertIn('tickerParams.gravity = ', source)
                self.assertIn('Gravity.BOTTOM', source)
                if filename == 'StageSurface.java':
                    self.assertIn('lyrics.setContentInsets(topOverlayInset, bottomOverlayInset + ticker)', source)
                else:
                    self.assertIn('params.bottomMargin = inset', source)
                self.assertIn('upNextTicker.setVisualActive(', source)
                self.assertNotIn('queueSnapshot.subList(1', source)
                self.assertNotIn('first.song.equals(session.current', source)
        primary = (JAVA / 'stage/StagePresenterImpl.java').read_text()
        self.assertLess(primary.index('addView(upNextTicker,'), primary.index('addView(countdownStage,'))
        fullscreen = (JAVA / 'StageSurface.java').read_text()
        self.assertIn('boolean standby = session.current == null && !session.isPlaying();', fullscreen)
        self.assertNotIn('standby && upNextTicker.getVisibility() != VISIBLE', fullscreen)
        self.assertNotIn('standbyPrompt', fullscreen)

    def test_runtime_checks_ticker_updates_and_lifecycle(self):
        source = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('upNextTickerChecks();', source)
        self.assertIn('Intentional repeated song disappeared', source)
        self.assertIn('Ticker did not stop for inactive host', source)
        self.assertIn('Ticker empty queue is still visible', source)


if __name__ == '__main__':
    unittest.main()
