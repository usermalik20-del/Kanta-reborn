# Android KTV AI Auto-Tune checkpoint — 2026-12-08

Local branch `feature/ktv-ai-autotune` (not pushed). Implements the melody-guided
live vocal chain from `KTV_AI_Auto-Tune_Implementation_Guide.md` for the existing
Android headphone monitor.

## What landed

- `core/KtvAutoTunePreset` — OFF plus KTV AI Natural (35 ms), WeSing Studio Pop
  (12 ms), Hard Auto-Tune (0 ms) and KTV Grand Hall (55 ms); each carries the
  channel-strip values and the existing reverb space/wet amount.
- `core/ChromaticPitchCorrector` — melody mode (`melody(note)`,
  `configure(retuneMs, maxCents, strength)`), vibrato-preserving
  `target − smoothed centre` shift, 90 ms attack bypass, ±100-cent clamp.
  Chromatic mode is behaviourally unchanged.
- `core/KtvVocalChannel` — compressor, mud/presence/air biquads and a
  sibilance-band de-esser. No allocation on the audio loop.
- `core/VocalMonitorEffects` — `space(mode, wet, preDelayMs)` (wet-only 25 ms
  pre-delay) and `modeDefaults()`.
- `MicrophoneMonitor` — per-run preset state, route-gated activation, melody note
  published by the session tick, tuner → channel → space order, resets on
  preset/strength/gap/discontinuity, preset retired with the run.
- `SessionController` — `publishTuneTarget()` on the 100 ms tick (key-transposed
  melody guide note, only while playing), plus preset/strength accessors.
- `KantaMicVoiceScreen` / `MainActivity` — AI Auto-Tune toggle, four preset chips,
  strength slider, headphone hint, status. The legacy Advanced
  `kanta.pitchcorrection.toggle` keeps its pinned label and now selects KTV AI
  Natural.

## Deviations from the guide (deliberate)

- **Java DSP, not C++/NDK.** The repository's live path is a Java AudioRecord
  worker + AudioTrack write loop, not Oboe/AAudio. The DSP lives in the
  framework-free `core/` package, which keeps host-JVM regression coverage and
  avoids a new native dependency (Signalsmith was not vendored; 16 KB page
  alignment of the existing native libraries is untouched).
- **No formant-shift stage.** Every melody-mode shift is clamped to ±100 cents,
  so formant displacement is ≤6% and the chipmunk regime is unreachable.
- **Tier 2 offline "AI Studio Repair" is not implemented.** KANTA does not record
  vocals (nothing is written), so there is no source to render. Recording would
  add storage/privacy behavior and needs owner approval.
- **Duet-lane melody selection is absent.** `MelodyTarget.extract` refuses
  ambiguous multi-track melodies by design; the guide target is the one reference.
- **Single noise gate.** The existing `MicrophoneInputDsp.applyMonitorGate` stays
  the only gate; the tuner adds the 85 Hz high-pass but not a second gate.
- **UI strings** (`autotune_strength`) live in `strings.xml` so the Android lint
  hardcoded-text gate stays at zero.

## Validation (local, this session)

- `./gradlew --offline compileCoreRegression coreRegression` → 73,951 checks
  passed (new class contributes 511).
- `./gradlew --offline compileDebugJavaWithJavac` → BUILD SUCCESSFUL.
- `./gradlew --offline lint` + `tools/verify-android-lint.py` → 0 findings.
- `tools/tests` discovery → 448 tests pass (8 pre-existing
  `check-android-workspace-contract.py` failures are identical on base `9a9f1ae`
  and belong to the in-progress Interlude/menu work on main).
- New host pin file: `tools/tests/test_android_ktv_autotune.py` (6 tests).

## Unverified

- No device or emulator listening test: voice quality, latency, feedback, KTV
  character and preset differences are unheard. The emulator cannot render the
  monitor chain.
- No CI run: branch is local only. `docs/SESSION_HANDOFF.md` was intentionally not
  edited to avoid conflicting with the owner's in-progress Interlude fix on main.

## Next action

Owner review of the branch, then rebase/merge after the Interlude fix lands, push,
watch `android-validation`, and device-test with headphones before any website claim.
