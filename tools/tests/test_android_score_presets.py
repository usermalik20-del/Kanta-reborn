from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"


def read(path):
    return (JAVA / path).read_text()


def test_builtin_score_bands_are_displayed_and_editable():
    screen = read("ui/KantaMicVoiceScreen.java")
    assert 'kanta.score.preset.' in screen
    assert "ScoreResultTier.values()" in screen
    tiers = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/core/score/ScoreResultTier.java").read_text()
    for tier in ("EXCELLENT_SINGER", "GREAT_SINGER", "GOOD_SINGER", "RISING_STAR", "KEEP_PRACTICING"):
        assert tier in tiers
    assert "Custom text" in screen
    assert "Choose image" in screen
    assert "Choose sound" in screen
    assert "Use built-in preset" in screen
    assert "No example scores are displayed" not in screen


def test_score_preset_values_persist_with_empty_builtin_fallback():
    settings = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/settings/SettingsStore.java").read_text()
    assert "KEY_SCORE_PRESET_TEXT_PREFIX" in settings
    assert "KEY_SCORE_PRESET_IMAGE_PREFIX" in settings
    assert "KEY_SCORE_PRESET_SOUND_PREFIX" in settings
    assert 'getScorePresetText(String tier)' in settings
    assert 'return prefs.getString(KEY_SCORE_PRESET_TEXT_PREFIX + tier, "")' in settings
    assert "clearScorePreset(String tier)" in settings


def test_score_overlay_applies_custom_label_and_image_without_fabricating_score():
    overlay = read("stage/ScoreOverlay.java")
    assert "new SettingsStore(context)" in overlay
    assert "getScorePresetText(presetKey)" in overlay
    assert "getScorePresetImage(presetKey)" in overlay
    assert "boolean reportable = result.bonusScore >= 20 && result.timingScore >= 10 * 100" in overlay
    assert "scoreValueView.setVisibility(reportable ? VISIBLE : GONE)" in overlay


def test_custom_score_sound_replaces_only_tier_cue():
    presenter = read("stage/StagePresenterImpl.java")
    session = read("SessionController.java")
    assert "boolean customSound = session.playScorePresetSound(result.tier);" in presenter
    assert "if (!customSound && !tierSound && (!applausePlayed" in presenter
    assert "getScorePresetSound(tier.name())" in session
    assert "MediaPlayer.create(context, android.net.Uri.parse(raw))" in session
    # Shared party-pad slots remain the fallback path; custom score sounds do not reassign them.
    assert "party.assign" not in session.split("playScorePresetSound", 1)[1].split("partyVolumes", 1)[0]


def test_score_preset_media_pickers_keep_read_access():
    activity = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
    assert "SCORE_PRESET_IMAGE" in activity
    assert "SCORE_PRESET_SOUND" in activity
    assert "takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)" in activity
    assert 'setType("image/*")' in activity
    assert 'setType("audio/*")' in activity


if __name__ == "__main__":
    import pytest

    raise SystemExit(pytest.main([__file__, "-q"]))
