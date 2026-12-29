from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def test_fullscreen_hud_controller():
    hud = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/ui/FullscreenHud.kt").read_text()
    assert "class FullscreenHud" in hud
    assert "const val HIDE_DELAY_MS = 3500L" in hud
    # Hidden controls go INVISIBLE, never GONE: layout space - and the stage
    # overlay insets derived from it - must not reflow while the pills stay put.
    assert "View.INVISIBLE" in hud
    # The docked utility pane is collapsed with GONE so the stage expands; the
    # HUD pills themselves stay INVISIBLE, never GONE.
    assert "View.GONE" in hud
    assert "fun onTick()" in hud
    assert "fun pulse()" in hud
    assert "fun interceptBack()" in hud
    assert "fun onBackgroundTap()" in hud
    assert "fun onFocusChanged(hasFocus: Boolean)" in hud
    assert "fun destroy()" in hud
    # The chevron and the panel stay clear of cutout and edge-gesture insets.
    assert "WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()" in hud
    # The auto-dim is a single tick-driven schedule, and the chevron flips state.
    assert "handler.postDelayed(hideRunnable, HIDE_DELAY_MS)" in hud
    assert "chevron.rotation = if (open) 180f else 0f" in hud

def test_fullscreen_side_panel_and_chevron():
    activity = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
    # Negation: the old "fullscreen has no controls at all" state is gone.
    assert "Stage Controls lives on the" not in activity
    assert "fullscreenControls = makeStageControls(true);" in activity
    # The panel uses the colorful InlineKeyboard (the same keypad the Home
    # landscape pane shows), not the plain stage Keypad.
    assert "new ph.kanta.reborn.ui.components.InlineKeyboard(this," in activity
    assert "new Keypad(this, null, new Keypad.KeypadListener()" not in activity
    assert '"kanta.fullscreen.side-panel"' in activity
    assert '"kanta.fullscreen.chevron"' in activity
    assert '"kanta.fullscreen.tap-layer"' in activity
    assert "new FullscreenHud(session, this," in activity
    # Keypad digits feed the same song-code entry path as the home screen.
    assert "homeEntry = homeEntry + value;" in activity
    # The keypad fills the estate the bottom nav yields: weight 1 in the pane.
    assert "panelBody.addView(inlineKeyboard, new LinearLayout.LayoutParams(-1, 0, 1f))" in activity
    # The bottom navigation is hidden while the chevron pane owns the estate.
    assert "navigationTabs.setVisibility(View.GONE)" in activity
    # The pane is a flat full-height column (solid BG_MAIN), not the old
    # rounded translucent card; the party-pad section caption is gone.
    assert "sidePanel.setBackgroundColor(KantaTheme.BG_MAIN)" in activity
    assert "stage_song_code" not in activity
    # The chevron actually toggles the panel (regression: it once shipped with
    # the view built but no click listener, so taps did nothing).
    assert "chevron.setOnClickListener" in activity
    assert "fullscreenHud.togglePanel()" in activity
    # The handle is a bare glyph (owner decision 2026-12-24), not a framed button.
    assert "ImageView chevron = new ImageView(this);" in activity
    assert "KantaImageButton chevron" not in activity

def test_fullscreen_hud_timer_wiring():
    activity = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
    # The ~10 Hz activity tick is the single auto-dim scheduler.
    assert "if (fullscreenHud != null) fullscreenHud.onTick();" in activity
    # Back closes the open panel before exiting fullscreen.
    assert "fullscreenHud.interceptBack()" in activity
    # Every visible transport tap (and every keypad key) restarts the timer.
    assert "trackHudControl" not in activity
    assert activity.count("fullscreenHud.pulse()") >= 6
    # Teardown: nothing may fire after the dialog dismisses.
    assert "fullscreenHud.destroy();" in activity
    # Backgrounding drops the pending hide on window focus loss.
    assert "fullscreenHud.onFocusChanged(hasFocus)" in activity

def test_side_panel_strings():
    strings = (ROOT / "apps/android/app/src/main/res/values/stage_controls_strings.xml").read_text()
    # The chevron / audio-panel toggle labels remain; the removed panel
    # captions (party-pad section title, song-code label) are gone.
    assert 'name="stage_controls_expand"' in strings
    assert 'name="stage_controls_collapse"' in strings
    assert 'name="stage_controls_panel_title"' not in strings
    assert 'name="stage_song_code"' not in strings

if __name__ == "__main__":
    import pytest
    raise SystemExit(pytest.main([__file__, "-q"]))
