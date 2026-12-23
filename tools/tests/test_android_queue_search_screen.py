"""Up Next split screen (search pane + reserved queue) and Stage match card contracts.

These guards complement RuntimeChecks; they do not prove on-device geometry.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'
ANDROID_TEST = ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn'


def block(source, start, end):
    return source.split(start, 1)[1].split(end, 1)[0]


def queue_source():
    path = JAVA / 'ui/KantaQueueScreen.java'
    if not path.exists():
        path = JAVA / 'ui/KantaQueueScreen.kt'
    return path, path.read_text()


class QueueSearchScreenTests(unittest.TestCase):
    def test_split_screen_pane_structure(self):
        path, source = queue_source()
        for tag in ('kanta.queue.search', 'kanta.queue.chips', 'kanta.queue.results',
                    'kanta.queue.header', 'kanta.queue.clear', 'kanta.queue.list',
                    'kanta.queue.items', 'kanta.queue.drag', 'kanta.queue.reserve'):
            self.assertIn('setTag("' + tag + '"', source)
        # 54/46 split: weighted top search pane and bottom queue pane.
        self.assertIn('LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.54f)', source)
        self.assertIn('LayoutParams(LayoutParams.MATCH_PARENT, 0, 0.46f)', source)
        self.assertIn('queuePane.addView(nextUpRows,', source)
        self.assertIn('setNestedScrollingEnabled(false)', source)
        self.assertIn('queuePane.addView(queueScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))', source)
        if path.suffix == '.kt':
            self.assertIn('nextUpRows.addView(queueRow(entries[0], 0))', source)
            self.assertIn('queueRows.addView(queueRow(entries[i], i))', source)
            self.assertIn('private fun orderedQueueRows()', source)
            self.assertIn('mainHandler.postDelayed(search, SEARCH_DEBOUNCE_MS)', source)
        else:
            self.assertIn('nextUpRows.addView(queueRow(entries.get(0), 0));', source)
            self.assertIn('queueRows.addView(queueRow(entries.get(i), i));', source)
            self.assertIn('private ArrayList<View> orderedQueueRows()', source)
            self.assertIn('mainHandler.postDelayed(pendingSearch, SEARCH_DEBOUNCE_MS)', source)
        self.assertIn('if (target != current)', source)
        self.assertIn('nextUpRows.addView(row, 0)', source)
        self.assertIn('kanta.queue.items.scroll', source)
        self.assertIn('KantaLiquidGlass.heroCard(density)', source)
        self.assertNotIn('R.drawable.bg_reserved_next_up', source)
        self.assertNotIn('R.drawable.bg_reserved_standard', source)
        self.assertNotIn('R.drawable.bg_search_capsule', source)
        # Category chips are built once and hidden until the library proves it
        # can satisfy them (a filter nobody's library can match is noise).
        for chip in ('queue_filter_all', 'queue_filter_opm', 'queue_filter_pop',
                     'queue_filter_duets', 'queue_filter_90s', 'queue_filter_rock',
                     'queue_filter_favorites'):
            self.assertIn(chip, source)
        self.assertIn('chip.visibility = if (id == "all") View.VISIBLE else View.GONE', source)
        self.assertIn('fun setGenreAvailability(', source)
        self.assertIn('library: List<Song>,', source)
        self.assertIn('favorites: Collection<String>,', source)
        self.assertIn('fun setPlayedIds(ids: Set<String>)', source)
        self.assertIn('fun setPlayedIds(ids: Set<String>)', source)
        # Debounced search with the package-specified delay (the postDelayed call
        # itself is language-branched above: `search` in Kotlin, `pendingSearch` in Java).
        self.assertIn('SEARCH_DEBOUNCE_MS = 200L', source)

    def test_next_up_spotlight_and_drag_commit(self):
        path, source = queue_source()
        # Index 0 gets the glowing NEXT UP card; the rest use the standard fill.
        self.assertIn('row.setBackground(KantaLiquidGlass.heroCard(density))', source)
        self.assertIn('R.string.queue_next_up', source)
        if path.suffix == '.kt':
            self.assertIn('nextUpRows.addView(queueRow(entries[0], 0))', source)
            self.assertIn('private fun orderedQueueRows()', source)
        else:
            self.assertIn('nextUpRows.addView(queueRow(entries.get(0), 0));', source)
            self.assertIn('private ArrayList<View> orderedQueueRows()', source)
        # Drag commits a full id order; the controller re-applies it to the queue.
        self.assertIn('listener.onReordered(order)', source)
        self.assertIn('row.setTag(R.id.kanta_queue_entry_id, entry.id)', source)
        self.assertIn('item.getTag(R.id.kanta_queue_entry_id)', source)
        self.assertNotIn('setTag(0, entry.id)', source)
        ids = (ROOT / 'apps/android/app/src/main/res/values/queue_ids.xml').read_text()
        self.assertIn('<item name="kanta_queue_entry_id" type="id" />', ids)
        # Long-press pickup is a scheduled callback that detach cancels.
        self.assertIn('DRAG_PICKUP_MS = 350L', source)
        detached = block(source, 'onDetachedFromWindow()', '}')
        if path.suffix == '.kt':
            self.assertIn('pendingSearch?.let(mainHandler::removeCallbacks)', detached)
            self.assertIn('pendingDrag?.let(mainHandler::removeCallbacks)', detached)
        else:
            self.assertIn('mainHandler.removeCallbacks(pendingDrag)', detached)

    def test_reserve_feedback_then_commit(self):
        path, source = queue_source()
        if path.suffix == '.kt':
            # The signature wraps one-arg-per-line under ktlint android style, so the
            # block is anchored on the guard line; the function itself is pinned on source.
            self.assertIn('private fun reserveFeedback(', source)
            feedback = block(source, 'if (!reserve.isEnabled) return', '}')
            self.assertIn('mainHandler.postDelayed({', feedback)
        else:
            feedback = block(source, 'private void reserveFeedback(Button reserve, Song song)', '}')
            self.assertIn('mainHandler.postDelayed(() -> {', feedback)
        self.assertIn('R.string.queue_added', feedback)
        # The lambda brace ends the extracted block in Kotlin, so the commit is pinned on source.
        self.assertIn('onReserve(song)', source)
        # The card shares the Stage accessibility contract for its reserve action.
        self.assertIn('R.string.stage_reserve_result, song.title, song.code', source)
        # The legacy bottom CTA is gone from the redesign.
        self.assertNotIn('kanta.queue.add-songs', source)
        self.assertNotIn('showAddSongsCTA', source)

    def test_main_activity_wires_queue_screen(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        screen = block(activity, 'private void queueScreen()', 'private void queueLookup(')
        self.assertIn('new ph.kanta.reborn.ui.KantaQueueScreen(', screen)
        self.assertIn('this::artworkResourceForSong', screen)
        self.assertIn('screen.restoreSearch(queueEntry, queueFilter);', screen)
        self.assertIn('queueScreenRef = screen;', screen)
        self.assertIn('session.move(order.get(i), i)', screen)
        self.assertNotIn('break;\n                }\n                render();', screen)
        self.assertIn('reserveFromSearch(song);', screen)
        lookup = block(activity, 'private void queueLookup(', 'private boolean queueFilterMatches(')
        for fence in ('token != queueSearchGeneration', '"Queue".equals(tab)',
                      'queueScreenRef != target', 'library != session.songs'):
            self.assertIn(fence, lookup)
        self.assertIn('target.setMatches(matches);', lookup)
        # The removed CTA string must not resurface in the activity.
        self.assertNotIn('label_add_songs_to_queue', activity)

    def test_stage_match_cards_keep_runtime_contract(self):
        source = (JAVA / 'ui/HomeScreen.java').read_text()
        card = block(source, 'private LinearLayout stageMatchCard(', 'private void addMatchAction(')
        for marker in ('kanta.stage.match.card', 'R.drawable.bg_song_code_badge',
                       'R.drawable.ic_mic_badge', 'new LayoutParams(LayoutParams.MATCH_PARENT, dp(52))',
                       'R.drawable.bg_tag_pill',
                       'R.string.stage_reserve_result, song.title, song.code',
                       'R.string.stage_play_result, song.title, song.code',
                       'R.string.playlist_add_result, song.title, song.code'):
            self.assertIn(marker, card)
        actions = block(source, 'private void addMatchAction(LinearLayout row,', 'private void setReservedSongs(')
        self.assertIn('button.setTag("kanta.stage.match." + action);', actions)
        self.assertIn('0xFF67E8F9', actions)
        self.assertIn('R.drawable.bg_stage_secondary_pill', actions)
        # RuntimeChecks finds exactly one view per row with the reserve description;
        # the generation guard and the results tag stay pinned.
        self.assertIn('reservedSongs.setTag("kanta.stage.search-results")', source)
        self.assertIn('generation == activeSongLookupGeneration()) reserve.accept(song)', source)
        # Docked on Stage the list holds two compact cards.
        self.assertIn('lookupDocked ? dp(118)', source)

    def test_device_walk_exercises_new_queue_contract(self):
        runtime = (ANDROID_TEST / 'RuntimeChecks.java').read_text()
        self.assertIn('kanta.queue.search', runtime)
        self.assertIn('queueReserveControl(upNextFixture)', runtime)
        self.assertIn('Up Next RESERVE did not append the fixture to the queue', runtime)
        self.assertIn('session.remove(session.queue.snapshot().get(queueBefore).id)', runtime)
        # Legacy contract removed with the redesign: no header back, no bottom CTA.
        self.assertNotIn('kanta.queue.add-songs', runtime)
        self.assertNotIn('kanta.screen.queue.back', runtime)

    def test_queue_strings_and_removed_cta_string(self):
        strings = (ROOT / 'apps/android/app/src/main/res/values/strings.xml').read_text()
        for name in ('queue_search_hint', 'queue_reserved_header',
                     'queue_clear_all', 'queue_reserve_button', 'queue_added',
                     'queue_next_up', 'queue_reserved_subtitle', 'queue_sing_now',
                     'queue_remove_song', 'queue_drag_handle', 'queue_empty_queue'):
            self.assertIn('name="' + name + '"', strings)
        # The song count is a proper plural (lint PluralsCandidate).
        plurals = (ROOT / 'apps/android/app/src/main/res/values/plurals.xml').read_text()
        self.assertIn('<plurals name="queue_song_count">', plurals)
        self.assertNotIn('label_add_songs_to_queue', strings)
        actions = (ROOT / 'apps/android/app/src/main/res/values/stage_actions_strings.xml').read_text()
        self.assertNotIn('name="stage_playlist"', actions)

class QueueScreenFixedFrameTests(unittest.TestCase):
    def test_queue_root_fills_viewport_and_only_lists_own_vertical_scrolling(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        screen = block(activity, 'private void queueScreen()', 'private void queueLookup(')
        self.assertIn('new LinearLayout.LayoutParams(-1, -1)', screen)
        path, queue = queue_source()
        self.assertIn('resultScroll.setTag("kanta.queue.results")', queue)
        self.assertIn('queueScroll.setTag("kanta.queue.items.scroll")', queue)
        self.assertIn('topPane.addView(resultScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))', queue)
        self.assertIn('queuePane.addView(nextUpRows,', queue)
        self.assertIn('queuePane.addView(queueScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))', queue)
        if path.suffix == '.kt':
            self.assertIn('nextUpRows.addView(queueRow(entries[0], 0))', queue)
            self.assertIn('queueRows.addView(queueRow(entries[i], i))', queue)
        else:
            self.assertIn('nextUpRows.addView(queueRow(entries.get(0), 0));', queue)
            self.assertIn('for (int i = 1; i < entries.size(); i++) queueRows.addView(queueRow(entries.get(i), i));', queue)

    def test_main_and_fullscreen_badge_anchors_and_compact_dimensions(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        chrome = block(activity, 'private void addStageChrome(', 'private void refreshStagePlaybackTime(')
        self.assertIn('songBadge.anchorBesideStageLogo(0);', chrome)
        self.assertIn('stageHeader.addView(stageIdentity, new FrameLayout.LayoutParams(-2, -2,', chrome)
        self.assertIn('Gravity.TOP | Gravity.CENTER_HORIZONTAL', chrome)
        self.assertIn('stageHeader.addView(songBadge, songBadgeParams);', chrome)
        fullscreen = block(activity, 'void fullscreen()', 'private Button transportButton(')
        self.assertIn('anchorBelowFullscreenToggle(dp(12) + dp(48) + dp(6))', fullscreen)
        badge = (JAVA / 'stage/StageSongBadge.java').read_text()
        self.assertIn('setPadding(dp(8), dp(4), dp(10), dp(4))', badge)
        self.assertIn('new LayoutParams(dp(24), dp(24))', badge)
        self.assertIn('title.setTextSize(13)', badge)
        self.assertIn('artist.setTextSize(11)', badge)
