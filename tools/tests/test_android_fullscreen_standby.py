from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def test_fullscreen_has_no_redundant_standby_instruction():
    source = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/StageSurface.java").read_text()
    assert "standbyPrompt" not in source
    assert 'label_reserve_a_song_to_begin' not in source
    assert 'kanta.fullscreen.presence' in source
    assert 'presence.setVisibility(standby ? VISIBLE : GONE)' in source


if __name__ == "__main__":
    import pytest
    raise SystemExit(pytest.main([__file__, "-q"]))
