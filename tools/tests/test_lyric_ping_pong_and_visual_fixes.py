"""Batch: classic ping-pong lyric slots with pre-swap lookahead, plus the
device visual fixes (gold CTA blob, Interlude page gap, badge ghost text,
score/presence overlay collision).

Two lyric lines are always on screen in fixed slots (top/bottom). Even-indexed
lines own the top slot, odd-indexed lines the bottom slot. The sung line owns
one slot (lit, word wipe); the other slot keeps the just-finished line and is
pre-swapped to the next upcoming line only when the sung line is nearly
finished (80% progress or 2s before the next cue). At a line boundary the text
on screen never changes - only which slot is lit - so the stage never jitters.
Before the first cue, lines 0 and 1 are preloaded dim so the singer can read
ahead. The interlude keeps its own single-line treatment and ghost crossfade.
"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')


class PingPongMathContractTests(unittest.TestCase):
    def test_pre_swap_thresholds_are_pinned(self):
        core = src('core/LyricWordAnimation.java')
        self.assertIn('public static final float PRE_SWAP_PROGRESS = 0.8f;', core)
        self.assertIn('public static final long PRE_SWAP_LEAD_MS = 2000L;', core)
        self.assertIn('public static PingPongSlots pingPong(int[] cueStartMs, int activeIndex,',
                      core)

    def test_even_lines_own_the_top_slot(self):
        core = src('core/LyricWordAnimation.java')
        body = core.split('public static PingPongSlots pingPong', 1)[1]
        # Even active line -> top slot; odd active line -> bottom slot.
        self.assertIn('slots.topIndex = active;', body)
        self.assertIn('slots.bottomIndex = active;', body)
        # Lead-in preloads the first pair so the singer can read ahead.
        self.assertIn('slots.topIndex = 0;', body)
        self.assertIn('slots.bottomIndex = n > 1 ? 1 : -1;', body)

    def test_regression_battery_covers_the_swap(self):
        tests = (ROOT / 'apps/android/app/src/test/java/ph/kanta/reborn/core/'
                 'LyricWordAnimationRegressionTests.java').read_text(encoding='utf-8')
        for marker in ('pingPong(starts, -1, -500L)',                       # lead-in preload
                       'No pre-swap before the lead window opens',
                       'pre-swaps to the upcoming line before the sung line ends',
                       "both slots' text unchanged (no jitter)",
                       'Even sung line always owns the top slot',
                       'Odd sung line always owns the bottom slot'):
            self.assertIn(marker, tests)


class PingPongRenderersContractTests(unittest.TestCase):
    def test_main_stage_uses_the_slot_model(self):
        stage = src('stage/LyricStage.java')
        self.assertIn('LyricWordAnimation.pingPong(cueStarts, index, position)', stage)
        # Per-slot wipe: the active slot gets the highlighted prefix, the idle
        # slot draws through dim.
        self.assertRegex(stage,
                         r'topActive \? LyricWordAnimation\.highlightedCharacters\(cue, position\) : 0f')
        self.assertRegex(stage,
                         r'bottomActive \? LyricWordAnimation\.highlightedCharacters\(cue, position\) : 0f')
        # Slot content changes (pre-swap) rebuild without the ghost fade; the
        # ghost only covers the interlude handoff or a position jump.
        self.assertIn('interlude != lastInterlude', stage)
        self.assertIn('Math.abs(index - currentLineIndex) > 1', stage)
        # Cue starts are cached with the cues, not rebuilt per frame.
        self.assertIn('this.cueStarts = starts;', stage)

    def test_mini_stage_mirrors_the_slot_model(self):
        view = src('StageView.java')
        self.assertIn('LyricWordAnimation.pingPong(lyricStarts(session.lyrics), index, position)',
                      view)
        # Slot colors are applied per frame (the lit slot swaps without a text
        # rebuild, so the rows stay still).
        self.assertIn('visibleLyrics.current.getPaint().setColor(', view)
        self.assertIn('visibleLyrics.next.getPaint().setColor(', view)

    def test_layout_supports_per_slot_wipes(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertRegex(layout,
                         r'public void draw\(Canvas canvas, float x, float y, float topCharacters,\n'
                         r'      float bottomCharacters, int highlightColor\)')
        # The legacy 4-arg draw delegates (androidTest compatibility).
        self.assertIn('draw(canvas, x, y, characters, 0f, highlightColor);', layout)


class DeviceVisualFixContractTests(unittest.TestCase):
    def test_primary_cta_is_a_clean_rounded_rectangle(self):
        surface = src('ui/MenuSurface.java')
        # 26dp on a ~69dp tall CTA fused the stacked buttons into pill blobs.
        self.assertIn('int radius = primary ? 14 : 12;', surface)
        self.assertNotIn('int radius = primary ? 26 : 12;', surface)

    def test_quick_message_chips_cannot_stretch_the_page(self):
        activity = src('MainActivity.java')
        chip = activity.split('private Button quickMessageChip', 1)[1]
        self.assertIn('chip.setSingleLine(true);', chip)
        self.assertIn('chip.setEllipsize(android.text.TextUtils.TruncateAt.END);', chip)
        parse = activity.split('parseQuickMessages(', 1)[1]
        # Empty saved entries render as giant invisible rows.
        self.assertIn('entry.isEmpty()', parse)

    def test_interlude_media_buttons_are_visible_beside_message(self):
        # Add/remove live on the workspace's pinned media slots, which sit
        # beside the Message panel; the activity keeps size/placement/font.
        workspace = src('ui', 'InterludeEditorWorkspace.java')
        for tag in ('kanta.visuals.interlude.image.add', 'kanta.visuals.interlude.video.add',
                    'kanta.visuals.interlude.image.remove', 'kanta.visuals.interlude.video.remove'):
            self.assertIn(tag, workspace)
        activity = src('MainActivity.java')
        editor = activity.split('private void addInterludeVisualControls(', 1)[1]
        for marker in ('kanta.visuals.interlude.image.scale', 'kanta.interlude.image.placement',
                       'kanta.visuals.interlude.font'):
            self.assertIn(marker, editor)
        self.assertNotIn('kanta.visuals.interlude.image.add', editor)
        picker = activity.split('if (request == INTERLUDE_IMAGE && data.getData() != null)', 1)[1]
        self.assertIn('if (ok) render();', picker)

    def test_countdown_uses_sticker_art_with_text_fallback(self):
        # The previous ghosting bug (interlude text showing through the badge) is
        # resolved structurally: each step is an opaque sticker cutout with its own
        # white outline, drawn over the stage, with a plain text fallback.
        countdown = src('stage/CountdownStage.java')
        self.assertIn('R.drawable.countdown_go', countdown)
        self.assertIn('R.drawable.countdown_s1', countdown)
        self.assertIn('R.drawable.countdown_s5', countdown)
        self.assertIn('BitmapFactory.decodeResource', countdown)
        self.assertIn('private int artIndexForStep(int step)', countdown)
        # No translucent badge circle left behind.
        self.assertNotIn('badgePaint', countdown)

    def test_score_card_excludes_the_standby_presence(self):
        presenter = src('stage/StagePresenterImpl.java')
        show = presenter.split('scoreOverlay.show(', 1)[1]
        # The 00000 standby prompt and the score number rendered over each
        # other; the presence now steps aside while the card owns the stage.
        self.assertIn('presenceOverlay.setVisibility(GONE);', show)
        self.assertIn('presenceOverlay.bind(session.currentSong());', show)
        self.assertIn('if (scoreOverlay.getVisibility() == VISIBLE) presenceOverlay.setVisibility(GONE);',
                      presenter)
