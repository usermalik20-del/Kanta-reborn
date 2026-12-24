from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def test_audio_panel_is_inline_not_modal():
    panel = (
        ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/ui/components/KantaAudioPanel.kt"
    ).read_text()
    assert "class KantaAudioPanel" in panel
    assert '"kanta.stage.audio-panel"' in panel
    # SFX labels come from the single source of truth (the party pad titles).
    assert "PartySounds.TITLES[slot]" in panel
    # No dialog, sheet, or separate window: the panel is a plain layout section.
    assert "AlertDialog" not in panel
    assert "BottomSheetDialog" not in panel
    assert "Dialog(" not in panel
    # Landscape: the card fills a tall pane and scrolls in a short one, and the
    # panel never branches on orientation, so both orientations read the same.
    assert "isFillViewport = true" in panel
    assert "ORIENTATION" not in panel

def test_stage_toggle_replaces_keypad_and_transport():
    home = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/ui/HomeScreen.java").read_text()
    # The search-row control button is captured so it can restyle to its active state.
    assert "controlsToggle = addStageRowAction(" in home
    assert "public void setAudioControlsOpen(boolean open)" in home
    assert "public void setControlsToggleActive(boolean active)" in home
    # Opening the panel hides the transport row and the keypad (the panel owns the slot).
    assert "actionScroll.setVisibility(open ? GONE : VISIBLE);" in home
    assert "audioOpen || (fullscreenLandscape && landscape)" in home
    # The queue card yields to the open panel too, so the panel sits above the nav bar.
    assert "audioOpen || landscape ? GONE : VISIBLE" in home
    # Active icon: filled Stage-blue with a white glyph; neutral otherwise.
    assert "0xFF1A9CFF" in home
    # setTintList (nullable) rather than setTint: the neutral state clears the tint.
    assert "setTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE))" in home
    assert "icon.setTintList(null);" in home

def test_main_wiring_and_session_state():
    activity = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
    # The equalizer toggles the inline panel (negation: the old embedded tray trigger is gone).
    assert "setAudioControlsOpen(!(homeScreen != null && homeScreen.isAudioControlsOpen()));" in activity
    assert "bindStageControls(embeddedControls" not in activity
    # Party pads are the SFX source; state refresh runs on the activity tick while open.
    assert "session.party.trigger(slot);" in activity
    assert "if (homeScreen != null && homeScreen.isAudioControlsOpen()) refreshAudioPanelState();" in activity
    # Dots and sliders track the live session.
    assert "session.microphone.capturing()," in activity
    assert "session.monitor.audible()," in activity
    assert "Math.round(session.monitor.gain() * 100f));" in activity
    # Practice features route to the existing stage accessories.
    assert "presentAccessory(KantaWorkspace.ACCESSORY_PITCH_GAME);" in activity
    assert "presentAccessory(KantaWorkspace.ACCESSORY_LEARNING_ASSISTANT);" in activity
    assert "showPitchSettings();" in activity

if __name__ == "__main__":
    import pytest
    raise SystemExit(pytest.main([__file__, "-q"]))
