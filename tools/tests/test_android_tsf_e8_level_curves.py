"""KANTA uses the fork's SF2/FluidSynth CC7 and CC11 defaults."""
import hashlib
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CPP = ROOT / "apps/android/app/src/main/cpp"
C = (CPP / "soundfont.c").read_text()
HEADER = CPP / "vendor/tsf.h"


class TsfE8LevelCurveTests(unittest.TestCase):
    def test_vendor_pin_is_the_merged_engine_revision(self):
        provenance = json.loads((CPP / "vendor/PROVENANCE.json").read_text())
        self.assertEqual(provenance["revision"], "40cb7de6f45c994732536254f7343a05071d818b")
        self.assertEqual(
            provenance["files"]["tsf.h"], hashlib.sha256(HEADER.read_bytes()).hexdigest()
        )
        self.assertEqual(
            provenance["files"]["HARDENING.md"],
            hashlib.sha256((CPP / "vendor/HARDENING.md").read_bytes()).hexdigest(),
        )
        self.assertEqual(
            provenance["files"]["stb_vorbis.c"],
            hashlib.sha256((CPP / "stb_vorbis.c").read_bytes()).hexdigest(),
        )
        self.assertIn("TSF_COMPAT_CLASSIC_CURVES", HEADER.read_text())

    def test_app_default_is_sf2_curve_and_midi_cc_path_is_generic(self):
        self.assertIn("tsf_channel_midi_control(bank->synth, channel, a, b);", C)
        self.assertNotIn("tsf_set_compat", C)
        self.assertIn("TSF_POWF", HEADER.read_text())
        # CC7/CC11 and their reset path must use E8's gain-in-dB primitive,
        # not the pre-E8 cubic volume path.
        self.assertIn("tsf_channel_gaindb_from_cc(f, c->midiVolume, c->midiExpression)", HEADER.read_text())
        self.assertNotIn("TSF_POWF((c->midiVolume / 16383.0f) * (c->midiExpression / 16383.0f), 3.0f)", HEADER.read_text())

    def test_native_soundfont_regression_exercises_cc7_and_cc11(self):
        test = (ROOT / "apps/android/tests/soundfont-test.c").read_text()
        self.assertIn("e8_level_curve_checks(argv[1]);", test)
        self.assertIn("tsf_set_compat(synth, TSF_COMPAT_CLASSIC_CURVES)", test)
        self.assertIn("tsf_channel_midi_control(synth, 0, 7, 64)", test)
        self.assertIn("tsf_channel_midi_control(synth, 0, 11, 127)", test)
        self.assertIn("tsf_channel_midi_control(synth, 0, 11, 64)", test)
        self.assertIn("const float cc7_db_expected = -40.0f * log10f(64.0f / 127.0f);", test)
        self.assertIn("const float cc11_db_expected = -40.0f * log10f(8319.0f / 16383.0f);", test)
        self.assertIn("const float classic_db_expected = -60.0f * log10f((8192.0f / 16383.0f) * (8319.0f / 16383.0f)) + 40.0f * log10f(16256.0f / 16383.0f);", test)
        self.assertIn("fabsf(sf_db - cc7_db_expected) < 0.02f", test)
        self.assertIn("fabsf(sf_db - cc11_db_expected) < 0.02f", test)
        self.assertIn("fabsf(classic_db - classic_db_expected) < 0.02f", test)


if __name__ == "__main__":
    unittest.main()
