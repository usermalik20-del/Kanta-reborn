"""Pinned TSF lazy sample loading: the mapped-memory contract.

The vendored TSF (see vendor/PROVENANCE.json) implements lazy loading as a
metadata-only open: the smpl chunk is never decoded or copied, fontSamples16
points at caller-owned sample bytes, and playback is bit-identical to the
eager path. Playback prefers the lazy open and falls back to eager only for
banks the lazy open refuses (SF3/Ogg, corrupt images). The native regression
lane in apps/android/tests/soundfont-test.c (lazy_checks) is the audio
evidence: identical rendered bytes, non-silent, plus descriptor and failure
paths.
"""

import hashlib
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
CPP = ROOT / "apps/android/app/src/main/cpp"
SRC = (JAVA / "SoundFontSource.java").read_text()
NSF = (JAVA / "NativeSoundFont.java").read_text()
VENDOR = CPP / "vendor/tsf.h"
NATIVE_TEST = ROOT / "apps/android/tests/soundfont-test.c"


class LazySoundFontLoadingTests(unittest.TestCase):
    def test_playback_prefers_lazy_open_with_eager_fallback(self):
        self.assertIn("NativeSoundFont.openLazy(file.getAbsolutePath(), 0)", SRC)
        self.assertIn("NativeSoundFont.openLazyFd(descriptor.getFd(), 0)", SRC)
        self.assertIn("NativeSoundFont.setLazyCacheLimit(handle,", SRC)
        self.assertIn("NativeSoundFont.prefetchProgram(handle, 0)", SRC)
        self.assertIn("LAZY_CACHE_LIMIT_BYTES = 256L * 1024 * 1024", SRC)
        # The verified eager path stays as the fallback, never the default.
        self.assertIn("return NativeSoundFont.open(file.getAbsolutePath());", SRC)
        self.assertIn("return NativeSoundFont.openDescriptor(descriptor);", SRC)

    def test_vendor_implements_mapped_lazy_loading_not_the_zero_fill_stub(self):
        vendor = VENDOR.read_text()
        # The old dead-on-arrival stub (and its zero-fill fallback) is gone.
        self.assertNotIn("zero-fill as placeholder", vendor)
        self.assertNotIn("TODO: Read from mmap/fd at the correct offset", vendor)
        self.assertNotIn("frames = shdr->end - shdr->start", vendor)
        # The mapped-memory design: external sample source + on-demand reads.
        self.assertIn("tsf_load_lazy_mapped", vendor)
        self.assertIn("tsf_find_smpl", vendor)
        self.assertIn("struct tsf_lazy_source", vendor)
        self.assertIn("smplBase", vendor)
        self.assertIn("tsf_load_filename_lazy", vendor)
        self.assertIn("tsf_load_memory_lazy", vendor)
        self.assertIn("tsf_lazy_warm", vendor)
        # The renderer taps fontSamples16 directly; lazy output is bit-exact.
        self.assertIn("TSF_FREE(f->fontSamples16)", vendor)

    def test_native_lazy_api_surface(self):
        self.assertIn("static native long openLazy(String path, int flags);", NSF)
        self.assertIn("static native long openLazyFd(int descriptor, int flags);", NSF)
        self.assertIn("static native void setLazyCacheLimit(long handle, long maxBytes);", NSF)
        self.assertIn("static native void prefetchPreset(long handle, int presetIndex);", NSF)
        self.assertIn("static native void prefetchProgram(long handle, int program);", NSF)

    def test_provenance_pin_matches_the_vendored_header(self):
        provenance = json.loads((CPP / "vendor/PROVENANCE.json").read_text())
        actual = hashlib.sha256(VENDOR.read_bytes()).hexdigest()
        self.assertEqual(provenance["files"]["tsf.h"], actual)
        self.assertEqual(len(provenance["revision"]), 40)

    def test_native_audio_regression_covers_lazy_playback(self):
        test = NATIVE_TEST.read_text()
        self.assertIn("lazy_checks(argv[1]);", test)
        self.assertIn("kanta_sf_open_lazy(path, 0)", test)
        self.assertIn("kanta_sf_open_lazy_fd(fd, 0)", test)
        # Bit-identical, non-silent evidence, not just symbol presence.
        self.assertIn("memcmp(a, b, 1024 * sizeof(float))", test)
        self.assertIn("nonzero > 512", test)
        self.assertIn("KANTA_SF_OPEN_BAD_STRUCTURE", test)

    def test_download_validation_does_not_eagerly_decode_samples(self):
        session = (JAVA / "SessionController.java").read_text()
        self.assertIn("NativeSoundFont.validateFile(file.getAbsolutePath())", session)
        self.assertNotIn("NativeSoundFont.open(file.getAbsolutePath())", session)


if __name__ == "__main__":
    unittest.main()
