# Session Handoff — 2026-12-16 (TinySoundFont re-pin `40cb7de` + highlight banner)

## State

Branch `feature/tsf-pin-40cb7de` (2 commits on `e4e63dd` = current `origin/main`):

- `ca2b429` — new SoundFonts-page engine highlight banner.
- `19c159e` — vendor re-pin to fork `40cb7de` + PROVENANCE + pin test + owner docs.

Fork `usermalik20-del/tinysoundfont` main is `40cb7de6f45c994732536254f7343a05071d818b`
(fetched and confirmed); release tag `kanta-vendor-40cb7de` was created and
pushed to the fork.

**Handover correction:** the 2026-12-16 handover brief said the vendor pin was
`992b46b` (66-commit delta). The repo said otherwise: `origin/main` was
`e4e63dd` (the local checkout was two pins stale) and the actual previous pin
was `ec03b9b` (42 commits behind `40cb7de`). Repo truth was used. The local
checkout was fast-forwarded to `origin/main` before work started.

## Changes in this batch

- Vendor re-pin: `vendor/tsf.h` + `vendor/HARDENING.md` copied byte-for-byte
  from fork `40cb7de` (LF, `cmp`-verified); `LICENSE`, `tsf_playback.h`,
  `stb_vorbis.c` unchanged. `vendor/PROVENANCE.json`: revision = full sha,
  per-file SHA-256 of the vendored bytes (all re-verified against disk),
  description extended with the E7–E15 feature list, `localDelta` still "None".
- Delta `ec03b9b → 40cb7de`: E16 vendor packaging, E1 A/B parity harness,
  E7 MIDI-spec portamento, E9 same-note retrigger + weighted voice stealing,
  E10 per-voice effect buses (Freeverb) + GS/XG macros + `tsf_set_reverb_predelay`,
  E11 spec-correct SF2.01/04 modulators, E12 GS Tone Modify/drum NRPNs (opt-in),
  E13 `tsf_set_limiter` (off by default), E14 zero-copy APIs, E15 ARM render perf
  (bit-identical), plus the fork CI policy (x86 baselines informational,
  ARM64/ARMv7 hard gate).
- **No app wiring changes.** None of the new engine APIs are called
  (`tsf_set_limiter` / `tsf_set_reverb_predelay` present but unused → limiter
  stays off). Mapped-lazy entry points (`tsf_load_lazy_mapped`,
  `tsf_prefetch_preset`, `tsf_set_lazy_cache_limit`, `tsf_find_smpl`,
  `tsf_load_filename_lazy`, `tsf_load_memory_lazy`, `tsf_load_internal_ex`)
  all still exist in the new `tsf.h` — `soundfont.c` call sites untouched.
  E8 SF2/FluidSynth level-curve default untouched. JNI surface untouched
  (26 `Java_ph_kanta_*` exports in `soundfont-jni.c`, file not modified).
- Pin test updated: `tools/tests/test_android_tsf_e8_level_curves.py`
  `test_vendor_pin_is_the_merged_engine_revision` asserts `40cb7de…` (renamed
  from `..._merged_e8_revision`, which hard-coded the old sha).
- Banner: `drawable-nodpi/kanta_soundfont_engine_highlight.jpg` replaced with
  the supplied "Kanta TSF++ MIDI Engine" artwork — 2688×1512 (same as before),
  `FIT_CENTER` card, drawable id and `MainActivity` reference unchanged.
- Owner docs updated in the same branch: `README.md`, `apps/android/README.md`,
  `docs/ARCHITECTURE.md`, `docs/CODEBASE_CONTEXT_PACKET.md`,
  `docs/TESTING.md`, `docs/RECONSTRUCTION.md`, `AGENTS.md` (and this file).

## Validation (all local, this session)

- Native: `cc -D_POSIX_C_SOURCE=200809L -std=c11 -Wall -Wextra -Werror -pthread
  apps/android/tests/soundfont-test.c -lm` → build clean, run exit 0 on
  `apps/android/tests/fixtures/kanta-tone.sf2` (incl. `e8_level_curve_checks`,
  lazy bit-identity, SF3/HiDef paths).
- Host: `python3 -m unittest discover -s tools/tests` → **497 tests OK**.
  Re-run after doc edits: pin + doc-sync + lazy tests → 22 OK.
- Android: `./gradlew assembleDebug` **BUILD SUCCESSFUL** (8m30s, all ABIs
  rebuilt with the new `tsf.h`, APK packaged with the new banner);
  `:app:ktlintCheck` + `:app:detekt` BUILD SUCCESSFUL (up-to-date);
  `:app:lint` BUILD SUCCESSFUL.
- Doc-sync: `python3 tools/check-documentation-sync.py e4e63dd HEAD` → PASS
  (all five required owner docs changed).
- Fork: tag `kanta-vendor-40cb7de` pushed (verified via `git ls-remote`).
- **Not done:** CI (runs on the PR), publish, physical-device A/B listen.

## Exact next action

1. Push `feature/tsf-pin-40cb7de` and open the PR; watch CI (Android
   validation + contracts + doc-sync; ASan/UBSan run in CI only).
2. Owner merges → publish → install on SO-51A → **A/B listen**:
   reverb/chorus ON (E10 Freeverb timbre), a dense/polyphonic song (E9
   stealing), a portamento passage if one exists (E7); E12 must be silent on
   stock files and the E13 limiter must stay off (no wiring exists to enable it).
3. Optional separate package (owner's call): wire `tsf_set_limiter(f, on,
   threshold_db)` → JNI + UI toggle (default OFF) and
   `tsf_set_reverb_predelay(f, ms)` 0–100 ms → UI slider. Both are single-call
   APIs; note `tsf_set_limiter` takes three arguments (enabled + threshold_db),
   not two.
