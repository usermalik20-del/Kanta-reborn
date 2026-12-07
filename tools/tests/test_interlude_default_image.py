"""The bundled KANTA poster is the default interlude image.

A user-selected image still replaces it, and clearing returns to the default
rather than an empty text interlude.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"


def src(*parts):
    return (JAVA.joinpath(*parts)).read_text(encoding="utf-8")


def test_default_asset_exists_and_is_valid_webp():
    asset = ROOT / "apps/android/app/src/main/assets/interlude/interlude-default.webp"
    assert asset.is_file()
    assert asset.stat().st_size > 20_000
    head = asset.read_bytes()[:12]
    assert head[:4] == b"RIFF" and b"WEBP" in head


def test_image_mode_is_default_and_store_falls_back_to_bundle():
    settings = src("settings/SettingsStore.java")
    assert 'prefs.getString("interlude.mode", "image")' in settings
    store = src("core/media/InterludeStore.java")
    load = store.split("public static Drawable load(Context context)", 1)[1].split("\n  }", 1)[0]
    assert "bundledDefault(context)" in load
    default = store.split("public static Drawable bundledDefault(Context context)", 1)[1].split("\n  }", 1)[0]
    assert "interlude/" in default
    assert "BUNDLED_DEFAULT" in default


def test_all_five_score_bands_now_have_videos():
    assets = ROOT / "apps/android/app/src/main/assets/party"
    for band in ("50", "65", "80", "90", "100"):
        asset = assets / f"score-{band}.mp4"
        assert asset.is_file()
        assert asset.read_bytes()[4:8] == b"ftyp"
    licenses = (assets / "SOUND_LICENSES.txt").read_text()
    for band in ("50", "65", "80", "90", "100"):
        assert f"score-{band}.mp4" in licenses
