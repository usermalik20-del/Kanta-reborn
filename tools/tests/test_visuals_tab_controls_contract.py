"""Batch: Stage Visuals tab controls must be addressed by tab constant, not array position.

KantaVisualsScreen renders a caller-supplied subset of tabs (the Stage Visuals
panel shows BACKGROUND + VIDEOS; the intermission editors show LYRICS +
INTERLUDE). The selected tab is always a tab CONSTANT (BACKGROUND=0, VIDEOS=2,
LYRICS=3, INTERLUDE=4). addControls() must receive that constant: passing it
as an array index (tabIndices[selectedTab]) is an out-of-range read for every
constant >= the subset length — both callers pass 2-element arrays, so 7c9411e
crashed the app with ArrayIndexOutOfBoundsException on every non-background
tab (the BGV/VIDEOS tab on 2026-12-21).

Negation-proofed: the test fails against the pre-fix source (see 7c9411e).
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')


class VisualsTabControlsContractTests(unittest.TestCase):
    def test_add_controls_receives_the_tab_constant_not_an_array_index(self):
        screen = src('ui', 'KantaVisualsScreen.java')
        # The selected tab constant must be passed through unchanged...
        self.assertIn('listener.addControls(selectedTab, content);', screen)
        # ...and the tab subset array must never be indexed by a tab constant.
        self.assertNotIn('tabIndices[selectedTab]', screen)
        self.assertNotIn('tabIndices[intermissionSelectedTab]', screen)

    def test_tab_constants_are_the_call_site_ids(self):
        # The caller subset arrays and the addControls switch both speak the
        # same constant language; keep the values pinned so a future
        # re-numbering cannot silently reintroduce constant/position mixing.
        screen = src('ui', 'KantaVisualsScreen.java')
        self.assertIn('public static final int BACKGROUND = 0;', screen)
        self.assertIn('public static final int VIDEOS = 2;', screen)
        self.assertIn('public static final int LYRICS = 3;', screen)
        self.assertIn('public static final int INTERLUDE = 4;', screen)
        activity = src('MainActivity.java')
        # Stage & Visual embeds the BACKGROUND + VIDEOS subset (the BGV tab the
        # 7c9411e crash hit). The intermission LYRICS + INTERLUDE subset lived
        # in the legacy combined editors, which were retired in favor of the
        # pinned Interlude workspace; the pass-through pin above stays the
        # regression guard for every remaining caller.
        self.assertIn(
            'new int[] {KantaVisualsScreen.BACKGROUND, KantaVisualsScreen.VIDEOS}, true',
            activity)
        self.assertNotIn('tabIndices[', activity)

    def test_add_controls_switches_on_the_same_constants(self):
        activity = src('MainActivity.java')
        method = activity[activity.index('private void addStageVisualControls'):]
        method = method[:method.index('\n  }')]
        # addStageVisualControls routes on the tab constants: LYRICS and
        # INTERLUDE have dedicated branches, VIDEOS is distinguished from the
        # BACKGROUND default. All comparisons must name the constants.
        for constant in ('LYRICS', 'INTERLUDE', 'VIDEOS'):
            self.assertIn(
                f'section == KantaVisualsScreen.{constant}', method,
                f'addStageVisualControls must route on the {constant} tab constant')


if __name__ == '__main__':
    unittest.main()
