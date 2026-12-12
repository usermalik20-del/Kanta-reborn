"""Source contracts for the accessible Home transport symbols."""
from pathlib import Path
import re
import unittest
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'apps/android/app/src/main'
HOME = MAIN / 'java/ph/kanta/reborn/ui/HomeScreen.java'


class TransportIconsTest(unittest.TestCase):
    def test_each_action_has_a_distinct_symbol_and_palette_accent(self):
        source = HOME.read_text()
        actions = re.findall(
            r'addSongAction\(actions, R\.string\.(\w+), R\.string\.(\w+), "([^"]+)",\s*'
            r'R\.drawable\.(\w+), KantaTheme\.(\w+)', source)
        # The Stage row is Play/Pause + Reserve + Stop only; the dedicated Next was
        # removed in favor of Play starting the next reserved song from the idle stage.
        self.assertEqual(actions, [
            ('stage_play', 'stage_play', 'pause-resume', 'kanta_play_color', 'PRIMARY_CYAN'),
            ('stage_reserve', 'stage_reserve_match', 'submit', 'kanta_transport_reserve', 'ACCENT_GOLD'),
            ('stage_stop', 'stage_stop_song', 'stop', 'kanta_submenu_stop', 'DANGER'),
        ])
        symbols = {}
        for _, _, _, resource, _ in actions:
            root = ElementTree.parse(MAIN / 'res/drawable' / f'{resource}.xml').getroot()
            paths = tuple(path.attrib['{http://schemas.android.com/apk/res/android}pathData']
                          for path in root.findall('path'))
            self.assertTrue(paths, resource)
            self.assertNotIn(paths, symbols, f'{resource} duplicates {symbols.get(paths)}')
            symbols[paths] = resource

    def test_symbols_do_not_replace_accessible_labels_or_intents(self):
        source = HOME.read_text()
        for callback in ('onPauseResumeSong()', 'onSearchSubmitted(getSearchText())',
                         'onStopSong()'):
            self.assertIn(callback, source)
        # The Next button is gone: no call site remains (the interface keeps its
        # default no-op so existing Java implementers compile).
        self.assertNotIn('listener.onNextSong()', source)
        self.assertIn('button.setText(label);', source)
        self.assertIn('button.setContentDescription(context.getString(description))', source)
        self.assertNotIn('setContentDescription(null)', source)
        for color in ('PRIMARY_CYAN', 'ACCENT_GOLD', 'PRIMARY_BLUE', 'DANGER'):
            self.assertIn(f'public static final int {color} = 0xFF',
                          (MAIN / 'java/ph/kanta/reborn/ui/KantaTheme.java').read_text())
        glass = (MAIN / 'java/ph/kanta/reborn/ui/KantaLiquidGlass.java').read_text()
        for state in ('state_pressed', 'state_focused'):
            self.assertIn(state, glass)
        self.assertIn('KantaLiquidGlass.transportCapsule(accent, density)', source)

    def test_play_pause_artwork_tracks_the_existing_state(self):
        source = HOME.read_text()
        state = source.split('public void setPauseResumeState(', 1)[1].split('\n  }', 1)[0]
        self.assertIn('playing ? R.string.stage_pause : R.string.stage_play', state)
        self.assertIn('playing ? R.drawable.kanta_pause_color : R.drawable.kanta_play_color', state)
        self.assertIn('pauseResume.setContentDescription(spoken)', state)
        self.assertIn('pauseResume.setAlpha(available ? 1f : 0.45f)', state)


if __name__ == '__main__':
    unittest.main()
