# Session Handoff — 2026-12-15 (TinySoundFont E8 app wiring)

## State

Branch `feature/tsf-parity-e5-wiring` (unchanged branch name; content is now the
E8 wiring package). All changes are **uncommitted** on top of
`b90c456` (TSF parity E5 wiring). Fork `usermalik20-del/tinysoundfont` main is
`ec03b9bff848ba84114d334cb1f16eec03611aee` (PR #10 merge) and is **already
merged upstream**; release tag `kanta-vendor-ec03b9b` was created and pushed.

## Changes in this batch

- Vendor re-pin: `vendor/tsf.h` + `vendor/HARDENING.md` copied byte-for-byte
  from fork `ec03b9b`; `vendor/PROVENANCE.json` updated (revision + tsf.h,
  HARDENING.md hashes). `stb_vorbis.c` unchanged (hash already correct).
- App default decision: KANTA keeps the engine default (SF2/FluidSynth level
  curves). No `tsf_set_compat` call anywhere in the app; `TSF_COMPAT_CLASSIC_CURVES`
  remains an engine option only. CC7/CC11 need no new JNI — they already travel
  through `kanta_sf_midi` → `tsf_channel_midi_control`, and E8's additive
  gain-dB path is automatic inside the engine.
- API reconciliation: E8 removed `tsf_channel_set_keyshift`/`tsf_channel_get_keyshift`
  (E4's transpose layers subsumed them). `kanta_sf_set_keyshift` now maps to
  `tsf_channel_set_file_part_transpose` (clamp −24..+24, the engine range);
  `kanta_sf_get_keyshift` was removed from the C API, the JNI and
  `NativeSoundFont.java` (no Java caller existed). The JNI name
  `setKeyShift` is kept for ABI/stability of the native binding surface.
- Native regression: new `e8_level_curve_checks` in
  `apps/android/tests/soundfont-test.c` — opens the tone fixture, pins CC7
  half-scale, CC11 half-scale, combined additivity, and the
  `TSF_COMPAT_CLASSIC_CURVES` delta. Host parity test
  `tools/tests/test_android_tsf_e8_level_curves.py` (3 checks) pins the vendor
  revision/hashes, the default-curve decision, and the native regression
  presence.
- CI: `android-validation.yml` gained a "Verify TinySoundFont E8 level-curve
  wiring" step running the E8 + parity host tests.
- Five owner docs updated (2026-12-15 entries): `docs/ARCHITECTURE.md`,
  `docs/CODEBASE_CONTEXT_PACKET.md`, `apps/android/README.md`,
  `vendor/HARDENING.md` (from fork, includes E8 section), `docs/RECONSTRUCTION.md`,
  plus `docs/TESTING.md` E8 run instructions and the keyshift-semantics fix
  in all docs that referenced the removed `tsf_channel_set_keyshift`.

## Validation (as of this handoff)

- Native regression: PASS on host (gcc, `-Wall -Wextra -Werror`), full
  `soundfont-test.c` suite green including E8 checks, lazy, HiDef, tone.
- E8 host parity test: 3/3 PASS.
- Parity MIDI wiring host test: 12/12 PASS.
- Vendor pin host test: 5/5 PASS.
- Full `tools/tests` discovery: **2 known stale failures**
  (`test_music_sources`, `test_score_presets`) — pre-existing, unrelated to
  this batch (present in the base commit as well).
- ktlint / detekt / assembleDebug: **not yet run** (gradle environment);
  must run before push.
- Device listening: **not done** — E8 changes default render levels; this is
  the outstanding owner acceptance item.

## Next action

1. Run `./gradlew ktlintCheck detekt assembleDebug` in `apps/android/` and fix
   any findings (expected clean — no Java/Kotlin behavior change, only a
   Javadoc line and one removed native method declaration).
2. Commit the batch (explicit pathspecs for vendor/, soundfont.c/.h, JNI,
   NativeSoundFont.java, soundfont-test.c, the new host test, the workflow
   step, and the six docs). Push `feature/tsf-parity-e5-wiring`.
3. Open/refresh the PR to Kanta-reborn and monitor `android-validation` +
   `doc-sync` to green. ASan/UBSan native gate runs in CI (Alpine local has
   no sanitizer runtimes).
4. Report: host/native/CI green vs device listening as separate states.

## Known unresolved

- `e8_level_curve_checks` CC7/CC11 half-scale assertions: the engine applies
  the 0.4 initial-attenuation scale on top of the CC curves; the exact dB
  constant is derived from the fixture's GM default volume. If the tone
  fixture or engine default volume changes, the assertion tolerance may need
  re-derivation — the regression is the pin, not a magic number to "fix"
  without a fixture/engine change.
- E1 A/B parity harness is still broken (see 2026-12-14 daily log); not in
  scope for this batch.
