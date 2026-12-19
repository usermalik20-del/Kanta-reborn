"""Batch: classic KTV ping-pong look (Gemini version).

The "bottom" (default) and "pingpong" alignments render the staggered KTV
pair: sung row left, waiting row right, white fill with a vector stroke
outline, and the sung prefix wiping from a black rim to a deep navy rim.
The "classic" pill (Claude's navy-sweep look), the center/left shadow look,
the duet renderer and the standby interlude must all stay untouched.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'

def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')

KTV_NAVY = '0xFF0A2E75'

class KtvPingPongLookTests(unittest.TestCase):
    def test_slot_style_palette_and_stroked_wipe_exist(self):
        layout = src('stage/StageLyricLayout.java')
        # The per-slot palette carries base fill/stroke and sung fill/stroke.
        self.assertIn('public static final class SlotStyle {', layout)
        self.assertIn('public final float strokeRatio;', layout)
        self.assertIn('public final int baseFill;', layout)
        self.assertIn('public final int baseStroke;', layout)
        self.assertIn('public final int sungFill;', layout)
        self.assertIn('public final int sungStroke;', layout)
        # The stroked draw entry renders both slots with independent palettes.
        self.assertIn(
            'public void drawStroked(Canvas canvas, float x, float y, float topCharacters,\n'
            '      float bottomCharacters, SlotStyle topStyle, SlotStyle bottomStyle) {',
            layout)
        # The wipe re-paints through the outline pass so the sweep edge keeps
        # its rim; completed rows are a clipped band above the active row.
        self.assertIn('private void drawClippedHighlight(Canvas canvas, StaticLayout layout', layout)
        self.assertIn('canvas.clipRect(-strokePad, top, layout.getWidth() + strokePad, bottom);', layout)
        # Outline pass first, fill on top, paint state fully restored.
        self.assertIn('private static void drawLayoutPass(Canvas canvas, StaticLayout layout', layout)
        self.assertIn('paint.setStrokeCap(Paint.Cap.ROUND);', layout)
        self.assertIn('paint.setStrokeCap(origCap);', layout)
        # The legacy shadow look and the classic look survive untouched.
        self.assertIn('public void draw(Canvas canvas, float x, float y, float topCharacters,\n'
                      '      float bottomCharacters, int highlightColor) {', layout)
        self.assertIn('public static final class Classic {', layout)

    def test_staggered_alignment_triggers_ktv_in_both_stages(self):
        stage = src('stage/LyricStage.java')
        view = src('StageView.java')
        for source in (stage, view):
            self.assertIn('"bottom".equals(alignment) || "pingpong".equals(alignment)', source)
        self.assertIn('final boolean ktv = isStaggered(style.alignment) && !interlude;', stage)
        self.assertIn('final boolean ktv = isStaggered(align) && !interludeVisible;', view)

    def test_ktv_palette_constants_match_across_renderers(self):
        stage = src('stage/LyricStage.java')
        view = src('StageView.java')
        preview = src('ui/MiniStagePreview.java')
        for source in (stage, view, preview):
            self.assertIn('private static final int KTV_BASE_FILL = 0xFFFFFFFF;', source)
            self.assertIn('private static final int KTV_BASE_STROKE = 0xFF000000;', source)
            self.assertIn(f'private static final int KTV_ACTIVE_STROKE = {KTV_NAVY};', source)
        # Outline levels map 0/1/2 to none / thin / thick (Gemini ratios).
        for source in (stage, view, preview):
            self.assertIn('case 2: return 0.22f;', source)
            self.assertIn('default: return 0.16f;', source)
        # The editor preview mirrors the live staggered pair.
        self.assertIn('isStaggeredAlignment(style.alignment)', preview)
        self.assertIn('drawKtvPair(canvas, primary, secondary, w, h);', preview)

    def test_ktv_uses_stroked_draw_and_lower_third_anchor(self):
        stage = src('stage/LyricStage.java')
        view = src('StageView.java')
        for source in (stage, view):
            # The static frame routes through the stroked pair, with per-slot
            # palettes captured final for the draw lambda.
            self.assertIn('drawStroked(canvas,', source)
            # Line-timed cues (no fragments) light the whole active line.
            self.assertIn('!hasFragments(cue)', source)
        # Percentage side margins and lower-third bottom pad (Gemini numbers).
        self.assertIn('Math.max((int) (18 * density), Math.round(getWidth() * 0.045f))', stage)
        self.assertIn('Math.max((int) (10 * density), Math.round(height * 0.06f))', stage)
        self.assertIn('landscape ? Math.max(dp(24), Math.round(w * 0.06f))', view)
        self.assertIn('Math.max(dp(14), Math.round(lyricHeight * 0.05f))', view)

    def test_ktv_draw_path_stays_allocation_free(self):
        # The slot palettes are cached fields rebuilt only on input change:
        # constructing a SlotStyle inside onDraw would trip the lint
        # DrawAllocation debt gate the same way the classic path was caught.
        for path in ('stage/LyricStage.java', 'StageView.java'):
            source = src(path)
            on_draw = source.split('protected void onDraw(', 1)[1].split(
                '\n  }', 1)[0]
            self.assertNotIn('new StageLyricLayout.SlotStyle(', on_draw)
            self.assertNotIn('new SlotStyle(', on_draw)
            # Cached fields, not per-frame locals.
            self.assertIn('private StageLyricLayout.SlotStyle ktvTopSlot, ktvBottomSlot, ktvGhostSlot;', source)
        # The ghost crossfade also uses the stroked path (no shadow ghost of a
        # stroked pair).
        stage = src('stage/LyricStage.java')
        self.assertIn('ghostLyrics.drawStroked(canvas, ghostX, ghostY, 0f, 0f, ghost, ghost)', stage)
        view = src('StageView.java')
        self.assertIn('ghostLyrics.drawStroked(canvas, ghostX, ghostTop, 0f, 0f, ghost, ghost)', view)

    def test_classic_and_center_looks_are_untouched(self):
        stage = src('stage/LyricStage.java')
        view = src('StageView.java')
        preview = src('ui/MiniStagePreview.java')
        # Classic pill still renders the navy-sweep look.
        self.assertIn('visibleLyrics.setClassic(StageLyricLayout.Classic.forOutline(style.outline, activeColor));', stage)
        self.assertIn('StageLyricLayout.Classic.forOutline(session.lyricOutline(), lineColor)', view)
        self.assertIn('drawClassicPair(canvas, primary, secondary, w, h);', preview)
        # The center shadow look keeps its light-blue waiting rows and shadows.
        self.assertIn('argb(Math.round(style.upcomingAlpha * 255), 0xB9, 0xD8, 0xE8)', stage)
        self.assertIn('argb((int) Math.round(session.lyricUpcomingOpacity() * 255), 0xB9, 0xD8, 0xE8)', view)
        self.assertIn('applyOutline(activePaint, style.outline, density);', stage)
        # The legacy fixed-row reference height is unchanged (bit-for-bit).
        self.assertIn('float refHeight = activePaint.getTextSize() * 2.4f + 16 * density;', stage)
        self.assertIn('float refHeight = font * 2.4f + dp(18);', view)

    def test_upcoming_opacity_default_is_solid(self):
        settings = src('settings/SettingsStore.java')
        self.assertIn(
            'public float getLyricUpcomingOpacity() { return prefs.getFloat(KEY_LYRIC_UPCOMING_OPACITY, 1.0f); }',
            settings)
        preview = src('ui/MiniStagePreview.java')
        self.assertIn('public float upcomingAlpha = 1.0f;', preview)


if __name__ == '__main__':
    unittest.main()
