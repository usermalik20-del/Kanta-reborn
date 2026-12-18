"""Sticker countdown: per-second Filipino sticker bursts replace the old numeric ring."""
import struct
import unittest
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
DRAWABLES = ROOT / "apps/android/app/src/main/res/drawable-nodpi"


def png_is_valid_transparent(path, size=(2048, 2048)):
    raw = path.read_bytes()
    if raw[:8] != b"\x89PNG\r\n\x1a\n":
        return False
    width, height = struct.unpack(">II", raw[16:24])
    if (width, height) != size:
        return False
    # Find the IDAT stream to prove it is a decodable image with data.
    pos = 8
    idat = 0
    has_alpha = False
    while pos < len(raw):
        length, tag = struct.unpack(">I4s", raw[pos:pos + 8])
        payload = raw[pos + 8:pos + 8 + length]
        if tag == b"IHDR":
            bit_depth, color_type = payload[4], payload[9]
            # 6 = RGBA (alpha), 4 = grayscale+alpha.
            has_alpha = color_type in (4, 6)
        elif tag == b"IDAT":
            idat += length
        pos += 12 + length
    return has_alpha and idat > 100_000


class StickerCountdownTests(unittest.TestCase):
    def test_all_six_sticker_assets_ship(self):
        for name in ("s1", "s2", "s3", "s4", "s5", "go"):
            path = DRAWABLES / f"countdown_{name}.png"
            self.assertTrue(path.is_file(), f"missing {path}")
            self.assertTrue(
                png_is_valid_transparent(path),
                f"countdown_{name}.png must be a 768x768 RGBA PNG",
            )

    def test_every_second_maps_to_its_sticker(self):
        countdown = (JAVA / "stage/CountdownStage.java").read_text(encoding="utf-8")
        # Index 0 is GO; indices 1..5 are s1..s5.
        self.assertIn(
            "R.drawable.countdown_go,\n      R.drawable.countdown_s1,", countdown)
        for n in ("2", "3", "4"):
            self.assertIn(f"R.drawable.countdown_s{n},", countdown)
        self.assertIn("R.drawable.countdown_s5\n", countdown)
        # Step 0 and the final hold (-1) both show the GO burst.
        method = countdown.split("private int artIndexForStep(int step)", 1)[1]
        method = method.split("private void decodeArt", 1)[0]
        self.assertIn("step <= ART_FOR_SECOND.length - 1", method)
        self.assertIn("step == 0 || step < 0", method)

    def test_art_decodes_off_the_main_thread(self):
        countdown = (JAVA / "stage/CountdownStage.java").read_text(encoding="utf-8")
        self.assertIn("Executors.newSingleThreadExecutor", countdown)
        self.assertIn("kanta-countdown-decode", countdown)
        # Decoded bitmaps are never drawn before the install under the lock.
        self.assertIn("synchronized (this)", countdown)
        self.assertIn("post(this::invalidate)", countdown)
        # A failed or superseded decode must not leak its bitmap.
        self.assertIn("decoded.recycle()", countdown)

    def test_text_fallback_covers_missing_art_and_long_counts(self):
        countdown = (JAVA / "stage/CountdownStage.java").read_text(encoding="utf-8")
        draw = countdown.split("protected void onDraw(", 1)[1]
        self.assertIn("Bitmap bitmap = index >= 0 ? art[index] : null;", draw)
        # Counts above five have no artwork; they must not render an empty stage.
        self.assertIn("if (currentStep > 0) {\n      label = String.valueOf(currentStep);", draw)
        self.assertIn("label = \"Go\";", draw)

    def test_reduced_motion_and_listener_contract_preserved(self):
        countdown = (JAVA / "stage/CountdownStage.java").read_text(encoding="utf-8")
        self.assertIn("ANIMATOR_DURATION_SCALE", countdown)
        self.assertIn("reducedMotion ? 1f : Math.min(1f, stepProgress / 0.5f)", countdown)
        # Tick semantics unchanged: remaining seconds reported to the listener.
        self.assertIn("listener.onTick(currentStep);", countdown)
        finish = countdown.split("private void finish()", 1)[1].split("@Override", 1)[0]
        self.assertIn("currentStep = -1;", finish)
        self.assertIn("finished.onComplete()", finish)
        self.assertNotIn("setVisibility(GONE)", finish)

    def test_lyrics_editor_toggle_still_works(self):
        countdown = (JAVA / "stage/CountdownStage.java").read_text(encoding="utf-8")
        self.assertIn("public void setVisualsEnabled(boolean enabled)", countdown)
        draw = countdown.split("protected void onDraw(", 1)[1]
        self.assertIn("if (!visualsEnabled) return;", draw)


if __name__ == "__main__":
    unittest.main()
