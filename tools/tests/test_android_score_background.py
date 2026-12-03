"""Per-score background (BGP) artwork for the score reveal.

Each result band shows its owner-supplied celebration artwork — a transparent die-cut
sticker shown whole (FIT_CENTER) over the stage, never cover-cropped — behind the
floating score. A user-set custom tier image overrides the built-in. Decoding must stay
off the main thread and stale decodes must be dropped (generation guard). No full-screen
scrim: the artwork is transparent and a scrim would darken the whole stage.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "apps/android/app/src/main/res/drawable-nodpi"
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"


def read(path):
    return (JAVA / path).read_text(encoding="utf-8")


def test_all_five_bands_have_background_artwork():
    for name in ("score_bg_100", "score_bg_90", "score_bg_80", "score_bg_65", "score_bg_50"):
        asset = RES / f"{name}.webp"
        assert asset.is_file(), f"missing BGP asset {name}"
        assert asset.stat().st_size > 20_000, f"{name} implausibly small"
        # WebP RIFF container.
        assert asset.read_bytes()[:4] == b"RIFF"
        assert b"WEBP" in asset.read_bytes()[:12]


def test_bgp_maps_each_tier_to_its_artwork():
    overlay = read("stage/ScoreOverlay.java")
    for tier, res in (
        ("EXCELLENT_SINGER", "score_bg_100"),
        ("GREAT_SINGER", "score_bg_90"),
        ("GOOD_SINGER", "score_bg_80"),
        ("RISING_STAR", "score_bg_65"),
    ):
        assert f"case {tier}: return R.drawable.{res};" in overlay
    assert "default: return R.drawable.score_bg_50;" in overlay


def test_bgp_decodes_off_main_thread_with_generation_guard():
    overlay = read("stage/ScoreOverlay.java")
    assert "backgroundDecode.execute" in overlay
    assert "kanta-score-background" in overlay
    assert "post(() -> {" in overlay
    assert "if (generation == backgroundGeneration)" in overlay
    # No decode may run on the main thread inside show().
    show = overlay.split("public void show(", 1)[1].split("private void cancelCounter", 1)[0]
    assert "BitmapFactory.decodeStream(input)" not in show.split("backgroundDecode.execute", 1)[0]
    assert "backgroundDecode.execute(() -> {" in show


def test_bgp_respects_custom_override_and_reportability():
    overlay = read("stage/ScoreOverlay.java")
    # Custom tier image still reads through the preset store and wins over the built-in.
    assert "getScorePresetImage(presetKey)" in overlay
    assert "else if (imageUri != null && !imageUri.isEmpty())" in overlay
    # Non-reportable results show no artwork (no fabricated score visual).
    assert "if (!reportable) {" in overlay
    assert "showBackground(null)" in overlay


def test_bgp_releases_bitmaps():
    overlay = read("stage/ScoreOverlay.java")
    assert "backgroundBitmap.recycle()" in overlay
    assert "hideBackground()" in overlay
    dismiss = overlay.split("public void dismiss()", 1)[1].split("\n  }", 1)[0]
    assert "hideBackground()" in dismiss


def test_bgp_shows_whole_sticker_with_soft_spotlight():
    overlay = read("stage/ScoreOverlay.java")
    # The die-cut sticker must be shown whole, never cover-cropped into the border.
    assert "ScaleType.FIT_CENTER" in overlay
    assert "ScaleType.CENTER_CROP" not in overlay
    # Readability comes from a soft radial spotlight at the centre (dark -> transparent),
    # never a hard full-screen linear scrim that would flatten the stage.
    assert "RADIAL_GRADIENT" in overlay
    assert "focusGlow" in overlay
    assert "scrimView" not in overlay
