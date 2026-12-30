from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def test_fullscreen_hud_controller():
    hud = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/ui/FullscreenHud.kt").read_text()
    assert "class FullscreenHud" in hud
    assert "const val HIDE_DELAY_MS = 3500L" in hud
    # Hidden controls go INVISIBLE, never GONE: layout space - and the stage
    # overlay insets derived from it - must not reflow while the pills stay put.
    assert "View.INVISIBLE" in hud
    assert "View.GONE" not in hud
    assert "fun onTick()" in hud
    assert "fun pulse()" in hud
    assert "fun onBackgroundTap()" in hud
    assert "fun onFocusChanged(hasFocus: Boolean)" in hud
    assert "fun destroy()" in hud
    assert "fun setOrientation(landscape: Boolean)" in hud
    # The chevron and the HUD pills stay clear of cutout and edge-gesture insets.
    assert "WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()" in hud
    # The auto-dim is a single tick-driven schedule.
    assert "handler.postDelayed(hideRunnable, HIDE_DELAY_MS)" in hud
    assert "chevron.rotation" not in hud

def test_fullscreen_is_clean_stage_and_chevron_toggle():
    activity = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
    block = activity.split('void fullscreen() {', 1)[1].split('private Button transportButton', 1)[0]
    # Negation: the 2026-12-29 docked pane design is retired.
    self.assertNotIn('"kanta.fullscreen.side-panel"', block)
    self.assertNotIn('InlineKeyboard', block)
    self.assertNotIn('applyFullscreenDockOrientation', block)
    self.assertNotIn('fullscreenHud.setPanelOpen', block)
    self.assertNotIn('fullscreenHud.togglePanel', block)
    # The chevron is the fullscreen toggle itself.
    self.assertIn('chevron.setOnClickListener(v -> closeFullscreen());', block)
    self.assertIn('"kanta.fullscreen.chevron"', block)
    self.assertIn('new FullscreenHud(session, this,', block)
    # The Stage's landscape view now carries a matching entry chevron.
    self.assertIn('"kanta.stage.fullscreen.chevron"', activity)
    self.assertIn('stageFullscreenChevron.setOnClickListener(v -> fullscreen());', activity)

def test_fullscreen_hud_timer_wiring():
    activity = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
    # The ~10 Hz activity tick is the single auto-dim scheduler.
    assert "if (fullscreenHud != null) fullscreenHud.onTick();" in activity
    # Backgrounding drops the pending hide on window focus loss.
    assert "fullscreenHud.onFocusChanged(hasFocus)" in activity
    # The tap layer reveals the HUD and restarts the timer.
    assert "fullscreenHud.onBackgroundTap()" in activity
    # Teardown: nothing may fire after the dialog dismisses.
    assert "fullscreenHud.destroy();" in activity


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
