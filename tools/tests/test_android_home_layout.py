"""Home queue projection and focus-preserving layout source contracts.

These guards complement RuntimeChecks; they do not prove on-device geometry.
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


class HomeLayoutTests(unittest.TestCase):
    def test_queue_fills_space_before_keypad(self):
        source = (JAVA / 'ui/HomeScreen.java').read_text()
        self.assertLess(source.index('addView(queuePanel, queueParams)'), source.index('addView(keyboard,'))
        self.assertIn('LayoutParams.WRAP_CONTENT, 1)', source)
        # Batch F (959): compact queue card; transport row + keypad are fixed
        # at the bottom, so the queue keeps its min height small.
        self.assertIn('queuePanel.setMinimumHeight(dp(90))', source)
        self.assertIn('keyboardParams.weight = 0', source)
        self.assertIn('kanta.home.queue.empty', source)
        self.assertIn('listener.onQueue()', source)

    def test_keypad_pinned_to_pane_viewport(self):
        source = (JAVA / 'ui/HomeScreen.java').read_text()
        activity = (JAVA / 'MainActivity.java').read_text()
        # HomeScreen clamps itself to the pane viewport so the keypad never scrolls off.
        self.assertIn('private int paneClamp = 0;', source)
        self.assertIn('public void setPaneClamp(int heightPx)', source)
        self.assertIn(
            'if (paneClamp > 0) heightMeasureSpec = MeasureSpec.makeMeasureSpec(paneClamp, MeasureSpec.AT_MOST);',
            source)
        # The scroll pane reports its viewport to the Home tab.
        self.assertIn('homeScreen.setPaneClamp(', activity)
        self.assertIn('v.getHeight() - v.getPaddingTop() - v.getPaddingBottom()', activity)

    def test_home_lookup_does_not_require_reserve(self):
        source = (JAVA / 'MainActivity.java').read_text()
        lookup = source.split('private void refreshStageEntry()', 1)[1].split('private void reserveFromSearch(', 1)[0]
        self.assertIn('song.numericPreviewRank(requested)', lookup)
        self.assertIn('song.matchesTerms(terms)', lookup)
        self.assertIn('target.showMatches(lookupGeneration, matches, song -> {', lookup)
        for fence in ('token != referenceSearchGeneration', '!isHomeLookupOpen()',
                      'homeScreen != target', 'library != session.songs'):
            self.assertIn(fence, lookup)
        self.assertNotIn('kanta.stage.search-preview', source)
        self.assertNotIn('session.reserve(', lookup)
        self.assertIn('homeScreen.showSongLookup(stagePane)', source)

    def test_publication_preserves_entry_and_focus(self):
        source = (JAVA / 'MainActivity.java').read_text()
        start = source.index('// Refresh the Home queue')
        refresh = source[start:source.index('// Now Playing is a live projection.', start)]
        self.assertIn('homeScreen.getParent() == body', refresh)
        self.assertIn('return;', refresh)
        self.assertNotIn('removeAllViews', refresh)

    def test_placeholder_is_not_submitted_as_query(self):
        source = (JAVA / 'ui/HomeScreen.java').read_text()
        self.assertIn('searchInput.setHint(R.string.stage_search_hint)', source)
        self.assertNotIn('searchInput.setText(R.string.stage_search_hint)', source)
        strings = (ROOT / 'apps/android/app/src/main/res/values/strings.xml').read_text()
        self.assertIn('<string name="stage_search_hint">Search song…</string>', strings)

    def test_home_keyboard_rows_and_pill_mode_toggle(self):
        source = (JAVA / 'ui/HomeScreen.java').read_text()
        keyboard_path = JAVA / 'ui/components/InlineKeyboard.java'
        if not keyboard_path.exists():
            keyboard_path = JAVA / 'ui/components/InlineKeyboard.kt'
        # Whitespace-insensitive: the Kotlin migration wraps the same calls across lines.
        keyboard = re.sub(r'\s+', '', keyboard_path.read_text())

        def flat(literal):
            return re.sub(r'\s+', '', literal)

        for row in ('12345', '67890', 'qwertyuiop', 'asdfghjkl', 'zxcvbnm'):
            self.assertIn(f'"{row}"', keyboard)
        # The ABC/123 toggle in the search pill swaps the key sets: 123 keeps
        # the number pad only, ABC shows the letters without the pad, so each
        # key gets back the width the mixed layout took from it.
        self.assertIn('keyModeToggle.setTag("kanta.home.search.mode")', source)
        self.assertIn('searchPill.addView(keyModeToggle', source)
        self.assertIn('setKeyModeNumbers(!keyModeNumbers)', source)
        # The Stage defaults to the number keypad, and the user's toggle is
        # persisted so re-renders keep it (a true default, not a reset).
        self.assertIn('setKeyModeNumbers(listener != null ? listener.keypadNumbers() : true)', source)
        self.assertIn('listener.onKeyModeChanged(keyModeNumbers)', source)
        settings = (JAVA / 'settings/SettingsStore.java').read_text()
        self.assertIn('KEY_KEYPAD_NUMBERS = "ui.keypad.numbers"', settings)
        self.assertIn('getBoolean(KEY_KEYPAD_NUMBERS, true)', settings)
        if keyboard_path.suffix == '.kt':
            self.assertIn(flat('digit.visibility = if (numbers) VISIBLE else GONE'), keyboard)
            self.assertIn(flat('letters.visibility = if (numbers) GONE else VISIBLE'), keyboard)
        else:
            self.assertIn('digit.setVisibility(numbers ? VISIBLE : GONE)', keyboard)
            self.assertIn('letters.setVisibility(numbers ? GONE : VISIBLE)', keyboard)
        strings = ROOT / 'apps/android/app/src/main/res/values/inline_keyboard_strings.xml'
        self.assertIn('<string name="keyboard_space">Space</string>', strings.read_text())
        for action in ('PLAY', 'RES', 'CLR'):
            self.assertNotIn(f'"{action}"', keyboard)
        for label in ('stage_play', 'stage_reserve', 'stage_stop'):
            self.assertIn(f'addSongAction(actions, R.string.{label}', source)
        # The dedicated Next left the Stage row; Play starts the next reserved song
        # from the idle stage instead.
        self.assertNotIn('addSongAction(actions, R.string.stage_next', source)
        self.assertIn('searchRow.addView(searchPill, searchParams)', source)
        self.assertIn('searchPill.addView(clearSearch', source)
        self.assertIn('"kanta.stage.song-action.clear-search"', source)
        self.assertNotIn('searchRow.setVisibility(GONE)', source)
        self.assertEqual(1, source.count('new EditText(context)'))
        self.assertLess(source.index('addView(searchRow,'), source.index('addView(actionScroll,'))
        self.assertIn('searchRow.setPaddingRelative(dp(16), dp(4), dp(16), dp(4))', source)
        self.assertIn('new LayoutParams(0, dp(40), 1f)', source)
        self.assertIn('searchParams.setMarginStart(dp(12))', source)
        self.assertIn('searchParams.setMarginEnd(dp(12))', source)
        self.assertLess(source.index('addView(actionScroll,'), source.index('addView(keyboard,'))
        for literal in ('addAdjustments(actions, R.string.stage_key_short',
                        'R.string.stage_tempo_short',
                        'context.getString(R.string.keyboard_space)',
                        'listener.onText(" ")',
                        'addKey(row, "−"', 'addKey(row, "+"',
                        'listener.onBackspace()'):
            self.assertIn(flat(literal), keyboard)
        self.assertIn('searchInput.getText().delete(start - 1, start)', source)
        self.assertNotIn('stageSearchClearTask', (JAVA / 'MainActivity.java').read_text())

    def test_results_are_docked_above_stage_without_a_panel_background(self):
        screen = (JAVA / 'ui/HomeScreen.java').read_text()
        self.assertIn('stagePane.addView(queuePanel, 0,', screen)
        self.assertIn('queuePanel.setBackground(null)', screen)
        # Two compact result cards fit above the Key/Tempo strip (search package v2).
        self.assertIn('lookupDocked ? dp(118)', screen)
        self.assertIn('reservedSongs.addView(stageMatchCard(song, generation, reserve, play, addToPlaylist))', screen)
        # Batch F (959): the keypad is fixed (weight 0) in every configuration;
        # the queue absorbs spare height instead of the keyboard growing.
        self.assertIn('keyboardParams.weight = 0', screen)
        self.assertIn('LANDSCAPE_KEYBOARD_MAX_WIDTH_DP = 500', screen)
        self.assertIn('landscape && paneWidth > widthCap ? widthCap : LayoutParams.MATCH_PARENT', screen)

    def test_reserve_is_async_exact_and_stale_fenced(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        start = activity.index('  private void submitHomeEntry(')
        submit = activity[start:activity.index('  private ph.kanta.reborn.ui.GroupScreen', start)]
        self.assertIn('searchWorker.execute(', submit)
        self.assertIn('Song.uniqueCodeMatch(library, requested)', submit)
        self.assertIn('source != homeScreen', submit)
        self.assertIn('token != homeSubmitGeneration', submit)
        self.assertIn('!session.foreground', submit)
        self.assertIn('library == session.songs', submit)
        self.assertIn('!entered.equals(source.getSearchText())', submit)
        self.assertIn('session.reserve(match, singer)', submit)
        self.assertNotIn('playSearchResult(', submit)
        self.assertIn('refreshStageEntry();', submit)
        self.assertIn('source.revealSongMatches();', submit)
        self.assertNotIn('openPage(', submit)
        song = (JAVA / 'core/Song.java').read_text()
        self.assertIn('song.matchesExactCode(code)', song)
        self.assertIn('!found.id.equals(song.id)', song)

    def test_stage_transport_and_spacebar_safety(self):
        screen = (JAVA / 'ui/HomeScreen.java').read_text()
        for callback in ('onPauseResumeSong', 'onStopSong'):
            self.assertIn(f'listener.{callback}()', screen)
        # The dedicated Next left the Stage row; Play starts the next reserved song.
        self.assertNotIn('listener.onNextSong()', screen)
        activity = (JAVA / 'MainActivity.java').read_text()
        transport = activity.split('void onPauseResumeSong()', 1)[1].split('}', 1)[0]
        self.assertIn('playWithCountdown();', transport)
        self.assertIn('homeSubmitGeneration++;\n                session.stop();', activity)
        keyboard_path = JAVA / 'ui/components/InlineKeyboard.java'
        if not keyboard_path.exists():
            keyboard_path = JAVA / 'ui/components/InlineKeyboard.kt'
        # Whitespace-insensitive: the Kotlin migration wraps the same calls across lines.
        keyboard = re.sub(r'\s+', '', keyboard_path.read_text())
        self.assertIn('"key",true', keyboard)
        self.assertIn('"tempo",false', keyboard)

    def test_home_window_cannot_auto_show_system_keyboard_on_launch(self):
        manifest = (ROOT / 'apps/android/app/src/main/AndroidManifest.xml').read_text()
        self.assertIn('android:windowSoftInputMode="stateAlwaysHidden|adjustResize"', manifest)
        runtime = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('Home inline keyboard unexpectedly opened the system IME', runtime)
        self.assertIn('!insets.isVisible(android.view.WindowInsets.Type.ime())', runtime)

    def test_stage_search_reuses_the_existing_input_and_query(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        screen = (JAVA / 'ui/HomeScreen.java').read_text()
        route = activity.split('private void openStageSearch()', 1)[1].split('\n  }', 1)[0]
        self.assertIn('selectMainMenu("Home");', route)
        self.assertIn('homeScreen.focusSongSearch();', route)
        self.assertNotIn('homeEntry =', route)
        self.assertIn('homeScreen.restoreSearchText(homeEntry);', activity)
        self.assertIn('homeEntry = typed;', activity)
        self.assertIn('searchInput.setTag("kanta.home.search")', screen)
        focus = screen.split('public void focusSongSearch()', 1)[1].split('\n  }', 1)[0]
        self.assertIn('searchInput.requestFocus();', focus)
        self.assertNotIn('setText(', focus)
        self.assertIn('reservedSongs.setTag("kanta.stage.search-results")', screen)

    def test_first_rotation_rebuilds_layout_and_rebinds_primary_camera(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        on_create = activity[activity.index('  public void onCreate('):activity.index('  @Override', activity.index('  public void onCreate('))]
        self.assertIn('lastOrientation = getResources().getConfiguration().orientation;', on_create)
        callback_start = activity.index('  public void onConfigurationChanged(')
        callback = activity[callback_start:activity.index('  @Override', callback_start)]
        self.assertIn('buildWindow(newOrient)', callback)
        self.assertIn('camera.ownsSurface(stagePresenter)', callback)
        self.assertIn('cameraWasOnPrimaryStage', callback)
        self.assertIn('if (cameraWasOnPrimaryStage && stagePresenter != null) camera.moveTo(stagePresenter);', callback)
        build_start = activity.index('  private void buildWindow(int orientation)')
        build_window = activity[build_start:activity.index('  private void addStageChrome(', build_start)]
        self.assertIn('orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE', build_window)

        runtime = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('First orientation change did not rebuild the primary stage', runtime)
        self.assertIn('Primary camera preview was not rebound after orientation change', runtime)
        self.assertIn('Superseded primary stage retained the camera preview', runtime)
        self.assertIn('persistentStageOrientation', runtime)
        self.assertIn('Primary rotation stole the camera preview from a non-primary stage', runtime)
        self.assertIn('cameraStage().ownsSurface(nonPrimaryStage)', runtime)

    def test_stage_controls_sit_below_stage_never_on_it_or_in_keyboard(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        build = activity.split('private void constructWindow(', 1)[1].split('private void addStageChrome(', 1)[0]
        # Portrait: the tray is a sibling of the Stage (directly beneath it in main), so it
        # pushes the lower utility buttons rather than squeezing the Stage — and it stays out
        # of the stage surface and the keyboard scroll.
        self.assertIn('main.addView(embeddedControls', build)
        self.assertNotIn('stagePane.addView(embeddedControls', build)
        self.assertNotIn('stageLayers.addView(embeddedControls', build)
        self.assertNotIn('utilities.addView(embeddedControls', build)
        # Landscape controls live in a sibling utility column, never in the Stage.
        self.assertIn('if (!landscape) {', build)
        self.assertIn('utilityPane.addView(embeddedControls', build)
        self.assertIn('main.addView(utilityPane, contentParams)', build)
        expanded = activity.split('private void setStageControlsExpanded(', 1)[1].split('\n  }', 1)[0]
        self.assertNotIn('pageScroll.scrollTo', expanded)
        self.assertIn('pinStageForControls(expanded)', expanded)

    def test_pip_restore_does_not_cast_nested_scroll_layout_params(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        pip = activity.split('private void applyPipLayout(', 1)[1].split(
            'private void updatePrimaryStageVisibility', 1)[0]
        self.assertNotIn('scrollParams =\\n        (LinearLayout.LayoutParams) pageScroll.getLayoutParams()', pip)
        self.assertIn('pageScroll.setVisibility(View.VISIBLE)', pip)

    def test_stage_control_pinning_does_not_cast_nested_scroll_layout_params(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        pinning = activity.split('private void pinStageForControls(', 1)[1].split(
            'private void closeInlineStageControls', 1)[0]
        # pageScroll is hosted by a FrameLayout utility container in the pinned editor layout,
        # so it must not be treated as a LinearLayout child when the Stage tray opens.
        self.assertNotIn('scrollParams =\\n            (LinearLayout.LayoutParams) pageScroll.getLayoutParams()', pinning)
        self.assertIn('stagePane.getParent() instanceof LinearLayout', pinning)
        self.assertIn('current instanceof LinearLayout.LayoutParams', pinning)
        self.assertNotIn('(LinearLayout.LayoutParams) stagePane.getLayoutParams()', pinning)
        self.assertIn('stagePane.setLayoutParams(stageParams)', pinning)

    def test_landscape_hides_duplicate_queue_and_fullscreen_keyboard(self):
        screen = (JAVA / 'ui/HomeScreen.java').read_text()
        self.assertIn('if (!lookupDocked) queuePanel.setVisibility(landscape ? GONE : VISIBLE)', screen)
        self.assertIn('public void setFullscreenLandscape(boolean enabled)', screen)
        # The keypad is hidden in landscape fullscreen and while the controls tray is open.
        self.assertIn('void applyKeyboardVisibility()', screen)
        self.assertIn(
            'keyboard.setVisibility(controlsOpen || (fullscreenLandscape && landscape) ? GONE : VISIBLE)',
            screen)
        self.assertIn('homeScreen.setControlsOpen(' , (JAVA / 'MainActivity.java').read_text())
        activity = (JAVA / 'MainActivity.java').read_text()
        fullscreen = activity.split('void fullscreen()', 1)[1].split('private Button transportButton', 1)[0]
        self.assertIn('homeScreen.setFullscreenLandscape(isLandscape())', fullscreen)
        self.assertIn('homeScreen.setFullscreenLandscape(false)', fullscreen)

    def test_runtime_covers_sizes_and_typed_entry(self):
        source = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('homeLayoutChecks();', source)
        self.assertIn('new int[] {320, 411, 720}', source)
        self.assertIn('new int[] {320, 620}', source)
        self.assertIn('Queue refresh discarded in-progress Home entry', source)


if __name__ == '__main__':
    unittest.main()
