"""Lazy SoundFont loading must use the pinned TSF lazy API.

The vendor TSF now implements lazy sample loading with LRU cache and
background prefetch. Playback should use the lazy path with eager fallback.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
SRC = (JAVA / "SoundFontSource.java").read_text()
NSF = (JAVA / "NativeSoundFont.java").read_text()


class LazySoundFontLoadingTests(unittest.TestCase):
    def test_playback_uses_lazy_loader_with_eager_fallback(self):
        self.assertIn("NativeSoundFont.openLazy(", SRC)
        self.assertIn("NativeSoundFont.openLazyFd(", SRC)
        self.assertIn("NativeSoundFont.setLazyCacheLimit(", SRC)
        self.assertIn("LOAD_LAZY_SAMPLES", SRC)
        self.assertIn("LOAD_PREFETCH_NEXT", SRC)
        # Eager fallback still present
        self.assertIn("NativeSoundFont.open(path)", SRC)
        self.assertIn("NativeSoundFont.openDescriptor(fresh)", SRC)

    def test_native_lazy_path_is_implemented(self):
        vendor = (ROOT / "apps/android/app/src/main/cpp/vendor/tsf.h").read_text()
        self.assertNotIn("TODO: Read from mmap/fd at the correct offset", vendor)
        self.assertNotIn("For now, zero-fill as placeholder", vendor)
        self.assertNotIn("TODO: Map region to sample index", vendor)
        # Prefetch is implemented
        self.assertIn("tsf_lazy_load_sample(f, i)", vendor)

    def test_download_validation_does_not_eagerly_decode_samples(self):
        session = (JAVA / "SessionController.java").read_text()
        self.assertIn("NativeSoundFont.validateFile(file.getAbsolutePath())", session)
        self.assertNotIn("NativeSoundFont.open(file.getAbsolutePath())", session)


if __name__ == "__main__":
    unittest.main()
