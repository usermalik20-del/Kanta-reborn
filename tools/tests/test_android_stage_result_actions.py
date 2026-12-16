from pathlib import Path
import re
import unittest
from xml.etree import ElementTree

MAIN = Path(__file__).resolve().parents[2] / 'apps/android/app/src/main'
JAVA = MAIN / 'java/ph/kanta/reborn'


class StageResultActionsTest(unittest.TestCase):
    def test_direct_play_does_not_change_up_next(self):
        controller = (JAVA / 'SessionController.java').read_text()
        direct = controller.split('void playSearchResult(', 1)[1].split('\n  }', 1)[0]
        self.assertIn('startLocal(new ReservationQueue.Entry(UUID.randomUUID(), song, singer), false);', direct)
        self.assertNotIn('queue.', direct)
        prepare = controller.split('private void prepare(', 1)[1]
        self.assertIn('if (queued) queue.remove(entry.id);', prepare)
        self.assertIn('if (queued) saveQueue();', prepare)
        home = (JAVA / 'ui/HomeScreen.java').read_text()
        # The Stage result card dispatches reserve, play and playlist through
        # separate icon-only pills; a wrapping text label is a regression.
        self.assertIn('"reserve", true, () ->', home)
        self.assertIn('"play", false, () ->', home)
        self.assertIn('"playlist", false,', home)
        self.assertNotIn('"▶ PLAY"', home)
        self.assertNotIn('"+ RESERVE"', home)
        # Icon-only affordance: the glyph is centered in the pill, no text at all.
        match_action = home.split('private void addMatchAction(', 1)[1].split('\n  /**', 1)[0]
        self.assertIn('ImageView button = new ImageView(context);', match_action)
        self.assertIn('ImageView.ScaleType.CENTER_INSIDE', match_action)
        self.assertNotIn('setText', match_action)
        self.assertNotIn('setCompoundDrawables', match_action)

    def test_inline_keyboard_keeps_space_and_adjustment_actions(self):
        keyboard_path = JAVA / 'ui/components/InlineKeyboard.java'
        if not keyboard_path.exists():
            keyboard_path = JAVA / 'ui/components/InlineKeyboard.kt'
        # Whitespace-insensitive: the Kotlin migration wraps the same calls across lines.
        keyboard = re.sub(r'\s+', '', keyboard_path.read_text())
        for literal in ('addAdjustments(actions, R.string.stage_key_short',
                        'R.string.stage_tempo_short', 'R.string.keyboard_space',
                        'addKey(row, "−"', 'addKey(row, "+"',
                        'R.string.keyboard_delete_short'):
            self.assertIn(re.sub(r'\s+', '', literal), keyboard)
        home = (JAVA / 'ui/HomeScreen.java').read_text()
        reserve = home.split('addSongAction(actions, R.string.stage_reserve', 1)[1].split(');', 1)[0]
        self.assertIn('this::submitEntry', reserve)

    def test_stage_result_deadline_rejects_stale_generations(self):
        home = (JAVA / 'ui/HomeScreen.java').read_text()
        self.assertIn('SONG_LOOKUP_TIMEOUT_MS = 8_000L', home)
        self.assertIn('lookupHandler.postAtTime(expireSongLookup, songLookupDeadline)', home)
        self.assertIn('SystemClock.uptimeMillis() >= songLookupDeadline', home)
        dismiss = home.split('public void dismissSongLookup()', 1)[1].split('\n  }', 1)[0]
        self.assertIn('lookupHandler.removeCallbacks(expireSongLookup)', dismiss)
        self.assertIn('setLiveMatchesVisible(false)', dismiss)
        self.assertIn('reservedSongs.removeAllViews()', dismiss)
        self.assertNotIn('SearchText(', dismiss)
        show = home.split('public void showMatches(', 1)[1]
        self.assertLess(show.index('generation != activeSongLookupGeneration()'),
                        show.index('reservedSongs.removeAllViews()'))

    def test_stage_controls_have_text_and_distinct_accessibility_labels(self):
        home = (JAVA / 'ui/HomeScreen.java').read_text()
        self.assertIn('button.setText(label);', home)
        self.assertNotIn('ImageButton', home)
        self.assertNotIn('playSearch =', home)
        self.assertIn('playing ? R.string.stage_pause : R.string.stage_play', home)
        self.assertIn('button.setContentDescription(context.getString(description))', home)
        self.assertIn('R.string.stage_pause_playback', home)
        self.assertIn('R.string.stage_resume_playback', home)
        self.assertIn('R.string.stage_search_description', home)
        self.assertIn('searchInput.setShowSoftInputOnFocus(false)', home)
        self.assertIn('searchInput.setOnClickListener(v -> reopenSearchFromEditor())', home)
        self.assertIn('searchInput.getText().delete(start - 1, start)', home)
        # The in-pill clear button restores an erased query without losing focus ownership.
        build = home.split('private void build()', 1)[1].split('@Override protected void onMeasure', 1)[0]
        self.assertIn('searchPill.addView(clearSearch', build)
        self.assertIn('"kanta.stage.song-action.clear-search"', build)
        self.assertIn('clearSearch.setVisibility(typed.isEmpty() ? GONE : VISIBLE)', home)
        labels = ElementTree.parse(MAIN / 'res/values/stage_transport_strings.xml').getroot()
        self.assertEqual('Pause playback', labels.find("string[@name='stage_pause_playback']").text)
        self.assertEqual('Resume playback', labels.find("string[@name='stage_resume_playback']").text)
