# KANTA Android Kotlin Migration Plan

**Status:** waves 1–2.5 complete (all 15 `ui/components/` primitives are
Kotlin); phase 4 in progress.

This plan intentionally does not change runtime code. It records sequencing and
acceptance criteria for future owner-approved slices.

## Baseline

- Android module: AGP 8.13.2, Kotlin 2.2.21, Java 17, compile/target SDK 36.
- Source today: 187 Java files and 1 Kotlin interop smoke file.
- UI: Activity/custom-view Java composition; 32 Java UI files and existing `ui/components/` primitives.
- Domain/core: 74 Java files, including audio, playback, scoring, library, MIDI, and update contracts.
- Tests: JVM unit tests, host regression tests, Android instrumentation/runtime checks, and source-level Python contracts.
- Quality gates: Android Lint, core regression, host contracts, ktlint, detekt, documentation sync, and Android CI.

## Non-negotiable migration rules

1. Migrate by bounded slice, not by file-count target or big-bang rewrite.
2. Existing Java behavior and public contracts remain authoritative until the Kotlin replacement has equivalent tests.
3. New production code is Kotlin-first; Java remains interoperable and is not rewritten merely for style.
4. Keep domain code free of Android UI imports. Keep audio, persistence, network, and lifecycle ownership out of views/activities.
5. Every slice must have a small diff, a focused regression test, compile/lint evidence, and a reversible commit.
6. Do not introduce Hilt/Koin, Compose, Room, DataStore, Timber, or a snapshot framework solely as migration ceremony. Adopt each only when a feature slice needs it and its operational cost is justified.

## Phases

### 0. Toolchain baseline — complete

Keep the Kotlin plugin, Java 17 target, interop smoke file, ktlint, detekt, `.editorconfig`, and design/architecture contract stable. CI must run Kotlin checks even while the Kotlin surface is small.

### 1. Pure core/value seams — first migration wave

Target small, framework-free classes with clear inputs/outputs and strong existing tests:

- `SongMetadata`, `SongCodes`, `PitchData`, `DuetTag`, `SoundFontStoragePolicy`;
- small policy/value types in `core/update` and `core/songbook`;
- test-only helpers where Kotlin improves readability without changing production behavior.

Method: translate one class at a time, preserve Java-facing getters/constructors where callers remain Java, and run `coreRegression` plus the focused unit tests. Prefer immutable `data class`/sealed representations only where they preserve serialization and equality behavior.

Do **not** start with `SessionController`, native audio, import/indexing, or update manifest parsing. Also inspect custom build tasks before moving core classes: `coreRegression` currently compiles a deliberately Java-only source subset, so a core migration needs a coordinated host-task change or a Java compatibility boundary rather than simply deleting the `.java` file.

### 2. Pure domain services and algorithms

Migrate isolated algorithmic units next: lyric timing/word animation, MIDI planning, melody-lane selection, score math, and bounded DSP helpers. Keep audio-thread allocation and timing behavior unchanged. Compare Kotlin outputs against existing Java regression vectors before replacing the Java implementation.

For each replacement:

- retain golden vectors and negation-proofed edge cases;
- benchmark or allocation-check audio/DSP paths where relevant;
- compile both Kotlin callers and remaining Java callers;
- remove the Java source only after the exact tests pass.

### 3. Existing UI primitives

Migrate one low-risk reusable component at a time, starting with stateless components:

1. `KantaProgressBar` / slider presentation;
2. `KantaSectionHeader`, `KantaScreenHeader`, `KantaCard`;
3. `KantaIconButton` / `KantaImageButton`;
4. `KantaTabSelector`, `KantaMediaRow`, `KantaSearchBar`.

Preserve constructors used by XML/reflection and Java call sites. Keep the current View/custom-view architecture; do not mix a Compose rewrite into this phase. Add visual/source contract tests before changing geometry, tags, accessibility descriptions, or touch behavior. Use design tokens and `KantaLiquidGlass` rather than copying drawable logic.

### 4. Feature-level presenters and screens

Migrate complete, bounded screens rather than fragments of `MainActivity`:

- `BrowserFilter`/browser presentation helpers;
- queue search/result presentation;
- now-playing projection;
- intermission workspace presentation, only after the portrait/landscape parent-ownership regression is device-accepted.

Use Kotlin classes with explicit listener interfaces or immutable state holders first. Introduce `ViewModel` + `StateFlow` only for a screen that demonstrably needs lifecycle-safe asynchronous state. Keep `SessionController` as the single source of truth and dispatch typed intents to it.

### 5. Activity shell extraction — late migration

Do not convert all of `MainActivity.java` directly. First extract and test ownership boundaries in Java/Kotlin-neutral interfaces:

- navigation destination model;
- render/mount ownership;
- stage/utility layout coordinator;
- session publication adapter.

Then move one coordinator at a time into Kotlin while `MainActivity` remains a thin Java-compatible host. This is where configuration-change bugs are most likely; require portrait/landscape device checks and parent/visibility contracts for every slice.

### 6. High-risk engine/controller migration — last or never

`SessionController`, `PlaybackBackend`, `MicrophoneInput`, `MicrophoneMonitor`, JNI wrappers, import/indexing, and persistence should remain Java until there is a specific reliability or API reason to migrate. Their current risks are lifecycle, threading, native interop, file compatibility, and audio timing—not language syntax.

If migrated, use a dedicated branch and parity harness, preserve synchronized/volatile semantics explicitly, and require device audio tests. Never migrate native/audio code as a drive-by cleanup.

## Per-slice workflow

1. Read local contracts and current tests; record the owning boundary and invariants.
2. Add or strengthen a regression test against current Java behavior.
3. Add the Kotlin implementation beside Java, keeping the Java API stable.
4. Compile `compileDebugKotlin` and `compileDebugJavaWithJavac`.
5. Run focused tests, `coreRegression` or `testDebugUnitTest`, `ktlintCheck`, `detekt`, and `lintDebug` when UI/resources change.
6. Run the full Android host suite and documentation sync for implementation changes.
7. Review generated bytecode/API and diff size; remove the old Java only when no callers remain.
8. Commit one slice with explicit validation; push only after owner review.

## Definition of done for the migration

There is no required percentage of Kotlin. The migration is successful when new work consistently follows the contract, high-risk behavior remains covered, Java/Kotlin boundaries are intentional, CI stays green, and each migrated slice improves ownership or testability without changing product behavior. A future decision can then choose whether to continue with UI presenters or leave stable engine code in Java.

## First production wave — completed

Migrated `KantaMediaRow`, `KantaSectionHeader`, and `KantaScreenHeader` from Java to Kotlin. The components preserve public constructors, bindings, tags, accessibility descriptions, dimensions, and lint suppression contracts. `KantaScreenHeader` keeps its `Context, title, back description, tag, callback` constructor; `KantaSectionHeader` remains constructor-only; `KantaMediaRow` keeps both `bind` overloads.

The earlier `SoundFontStoragePolicy` candidate was rejected because `coreRegression` compiles a Java-only source subset directly. A second experiment showed that `KotlinJvmCompile` cannot be instantiated directly from this Android app’s Groovy script, so core Java classes remain until the host harness is reviewed as a standalone tooling change.

## Waves 2 and 2.5 — completed

Migrated `KantaCard`, `KantaProgressBar`, `KantaStepper`, `KantaTabSelector`,
and `KantaSearchBar` (wave 2), then `KantaImageButton`, `KantaSongArtwork`,
`KantaTransportControls`, `UpNextTicker`, and `InlineKeyboard` (wave 2.5),
one slice at a time with the per-slice gate. All 15 presentational
components under `ui/components/` are Kotlin; the four host source-pinning
tests that referenced them resolve `.java` or `.kt`.

## Phase 4 — in progress

`BrowserFilter` (stage browser ad-block/URL-validation helper) is slice 1,
`KantaQueueScreen` (the Up Next split screen) is slice 2, and
`KantaNowPlayingScreen` (the now-playing projection) is slice 3, all
completed with unchanged public APIs — `@JvmStatic` companion statics and
`@JvmOverloads` constructors preserve the `MainActivity`/`HomeScreen`
call sites. The only remaining phase-4 item is the intermission workspace,
which stays Java until the portrait/landscape parent-ownership regression
is device-accepted.
