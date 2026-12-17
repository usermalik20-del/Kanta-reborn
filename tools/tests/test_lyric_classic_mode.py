"""Batch: classic karaoke alignment (staggered rows, outlined sweep).

The "classic" alignment is an opt-in fourth layout option: the sung row is left
and the upcoming row right inside the same block, unsung text is white with a
black outline, and swept (sung) text turns navy with a white outline. The stroke
replaces the drop shadow only inside classic mode; every other alignment keeps
the shadow look and the existing fit() behaviour bit-for-bit, and the standby
interlude never goes classic.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')


class ClassicAlignmentContractTests(unittest.TestCase):
    def test_alignment_offers_classic_as_a_fourth_option(self):
        res = (ROOT / 'apps/android/app/src/main/res/values').joinpath(
            'lyrics_style_strings.xml').read_text(encoding='utf-8')
        self.assertIn('<string name="lyrics_align_classic">Classic</string>', res)
        activity = src('MainActivity.java')
        self.assertIn('lyrics_align_classic', activity)
        # Index 3 maps to classic; the legacy three options keep their slots.
        self.assertIn('"classic".equals(alignment) ? 3', activity)
        self.assertIn('index == 2 ? "left" : "classic"', activity)

    def test_classic_look_constants(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertIn('public static final int UNSUNG_FILL = 0xFFFFFFFF;', layout)
        self.assertIn('public static final int UNSUNG_STROKE = 0xFF000000;', layout)
        self.assertIn('public static final int SUNG_FILL = 0xFF0A2864;', layout)
        self.assertIn('public static final int SUNG_STROKE = 0xFFFFFFFF;', layout)
        # Outline levels 0/1/2 map to no stroke / thin / thick.
        self.assertIn('level <= 0 ? 0f : level == 1 ? .10f : .15f', layout)

    def test_classic_is_opt_in_and_never_applied_to_the_interlude(self):
        stage = src('stage/LyricStage.java')
        self.assertIn('"classic".equals(style.alignment) && !interlude', stage)
        # The shadow is cleared on the classic path without draw-path
        # allocation (lint DrawAllocation debt gate): unrolled calls, no array.
        self.assertIn('activePaint.clearShadowLayer();', stage)
        self.assertIn('upcomingPaint.clearShadowLayer();', stage)
        self.assertIn('echoPaint.clearShadowLayer();', stage)
        self.assertNotIn('new TextPaint[] {', stage)
        preview = src('StageView.java')
        self.assertIn('"classic".equals(align) && !interludeVisible', preview)
        # The classic layout reuses the same fit(), so two fixed rows stay reserved.
        # Unsung text follows the user's active lyric color.
        self.assertIn('StageLyricLayout.Classic.forOutline(style.outline, activeColor)', stage)
        view = src('StageView.java')
        self.assertIn(
            'StageLyricLayout.Classic.forOutline(session.lyricOutline(), lineColor)', view)

    def test_staggered_rows_use_opposite_alignments(self):
        stage = src('stage/LyricStage.java')
        self.assertIn('android.text.Layout.Alignment.ALIGN_NORMAL', stage)
        self.assertIn('android.text.Layout.Alignment.ALIGN_OPPOSITE', stage)
        layout = src('stage/StageLyricLayout.java')
        # The 8-arg overload exists and the legacy 7-arg form delegates unchanged.
        self.assertIn('Layout.Alignment topAlignment, Layout.Alignment bottomAlignment', layout)
        self.assertIn('alignment, alignment);', layout)

    def test_sung_sweep_marks_swept_text_navy(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertIn('public void setSungState(boolean topDone, boolean bottomDone)', layout)
        # Outline first, fill on top.
        self.assertIn('paint.setStyle(Paint.Style.STROKE);', layout)
        self.assertIn('paint.setStyle(Paint.Style.FILL);', layout)
        # The swept region is repainted through the classic pass, not a raw draw.
        self.assertIn('paintSung(canvas, layout, color);', layout)
        stage = src('stage/LyricStage.java')
        # A slot whose cue is behind the sung one stays navy until replaced.
        self.assertIn('topIndex >= 0 && topIndex < index', stage)

    def test_mini_preview_mirrors_the_classic_pair(self):
        preview = src('ui/MiniStagePreview.java')
        self.assertIn('"classic".equals(style.alignment)', preview)
        self.assertIn('drawClassicPair(canvas, primary, secondary, w, h);', preview)
        # Preview uses the same navy/white constants as the live stage, and its
        # unsung row follows the user's active lyric color.
        self.assertIn('0xFF0A2864', preview)
        self.assertIn('0xFF000000', preview)
        self.assertIn('style.activeColor, 0xFF000000', preview)

    def test_classic_pair_is_capped_and_centred_on_wide_stages(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertIn('public static Classic forOutline(int level, int unsungFill)', layout)
        self.assertIn('classic.unsungFill', layout)
        stage = src('stage/LyricStage.java')
        self.assertIn(
            'int classicWidth = Math.min(Math.round(width * .9f), Math.round(size * 20f));',
            stage)
        view = src('StageView.java')
        self.assertIn('final int pairWidth = classic', view)
        self.assertIn('Math.min(Math.round(width * .9f), Math.round(font * 20f))', view)


if __name__ == '__main__':
    unittest.main()
