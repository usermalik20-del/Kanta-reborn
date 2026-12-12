"""Lazy sample loading is wired into the bank-open path.

`SoundFontSource.open()` is the single choke point for every bank (file-based
downloaded banks and URI-based imported banks). It must open lazily
(metadata only, samples faulted in on first note-on) with a bounded cache,
and fall back to the full load when the lazy open rejects the bank.
"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
SRC = (JAVA / "SoundFontSource.java").read_text()
NSF = (JAVA / "NativeSoundFont.java").read_text()


class LazySoundFontLoadingTests(unittest.TestCase):
    def test_java_binding_matches_the_jni(self):
        # The JNI exports Java_ph_kanta_reborn_NativeSoundFont_openLazyFd(jint, jint).
        self.assertIn("static native long openLazyFd(int descriptor, int flags);", NSF)
        self.assertIn("static native long openLazy(String path, int flags);", NSF)
        self.assertIn("static native void setLazyCacheLimit(long handle, long maxBytes);", NSF)
        self.assertIn("static final int LOAD_LAZY_SAMPLES = 0x01;", NSF)
        self.assertIn("static final int LOAD_PREFETCH_NEXT = 0x02;", NSF)

    def test_bank_open_prefers_lazy_with_full_load_fallback(self):
        self.assertIn(
            "NativeSoundFont.LOAD_LAZY_SAMPLES | NativeSoundFont.LOAD_PREFETCH_NEXT", SRC)
        # File path: lazy open, then the full open when the handle is 0.
        self.assertIn(
            "long handle = NativeSoundFont.openLazy(path, flags);\n"
            "      if (handle == 0) handle = NativeSoundFont.open(path);",
            SRC,
        )
        # Descriptor path: lazy fd open, then a fresh descriptor for the full load —
        # the lazy attempt may have advanced the first descriptor.
        self.assertIn("long handle = NativeSoundFont.openLazyFd(descriptor.getFd(), flags);", SRC)
        fallback = SRC.split("if (handle == 0) {", 1)[1].split("}", 1)[0]
        self.assertIn("resolver.openFileDescriptor(uri, \"r\")", fallback)
        self.assertIn("NativeSoundFont.openDescriptor(fresh)", fallback)

    def test_lazy_cache_is_bounded(self):
        self.assertIn("private static final long LAZY_CACHE_LIMIT_BYTES = 256L * 1024 * 1024;", SRC)
        limit = SRC.split("private static void applyLazyLimit(long handle) {", 1)[1]
        limit = limit.split("}", 1)[0]
        self.assertIn("if (handle != 0) NativeSoundFont.setLazyCacheLimit(handle, LAZY_CACHE_LIMIT_BYTES);", limit)
        # Both open routes apply the limit (guard: a no-op on fallback banks).
        self.assertEqual(SRC.count("applyLazyLimit(handle);"), 2)


if __name__ == "__main__":
    unittest.main()
