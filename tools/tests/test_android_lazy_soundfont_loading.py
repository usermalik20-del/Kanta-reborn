"""Incomplete pinned TSF lazy APIs must not be used for playback.

The current vendor implementation zero-fills samples and its preset prefetch
is a no-op. Playback therefore remains on the verified eager loader until a
complete vendor revision and native audio regression are available.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
SRC = (JAVA / "SoundFontSource.java").read_text()
NSF = (JAVA / "NativeSoundFont.java").read_text()


class LazySoundFontLoadingTests(unittest.TestCase):
    def test_playback_uses_verified_eager_loader_until_lazy_is_correct(self):
        self.assertIn("NativeSoundFont.open(file.getAbsolutePath())", SRC)
        self.assertIn("NativeSoundFont.openDescriptor(descriptor)", SRC)
        self.assertIn("zero-fills samples", SRC)
        self.assertNotIn("NativeSoundFont.openLazy(", SRC)
        self.assertNotIn("NativeSoundFont.openLazyFd(", SRC)
        self.assertNotIn("NativeSoundFont.setLazyCacheLimit(", SRC)

    def test_native_lazy_path_is_known_to_be_stubbed(self):
        vendor = (ROOT / "apps/android/app/src/main/cpp/vendor/tsf.h").read_text()
        self.assertIn("TODO: Read from mmap/fd at the correct offset", vendor)
        self.assertIn("For now, zero-fill as placeholder", vendor)
        self.assertIn("TODO: Map region to sample index", vendor)
        # Do not mistake exported declarations for implemented prefetch support.
        self.assertIn("static native void prefetchPreset(long handle, int presetIndex);", NSF)

    def test_download_validation_does_not_eagerly_decode_samples(self):
        session = (JAVA / "SessionController.java").read_text()
        self.assertIn("NativeSoundFont.validateFile(file.getAbsolutePath())", session)
        self.assertNotIn("NativeSoundFont.open(file.getAbsolutePath())", session)


if __name__ == "__main__":
    unittest.main()
