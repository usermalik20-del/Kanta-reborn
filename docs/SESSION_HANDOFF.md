# Session Handoff — 2026-12-13 (SoundFont effects and Stage UX)

## Working tree

Changes are uncommitted on local `main`, based on `818186d`; no push or CI run for this batch yet. Owner requested push after completion and CI monitoring through green.

## Changes in this batch

- SoundFonts page: supplied KANTA MIDI engine artwork is a dedicated feature card. Added one-tap karaoke effects (Hall 1 reverb + Chorus 2; toggles both off to engine defaults), individual preset chips with accessible short descriptions/tooltips, and persistent preset/custom values in existing `stage-options-v1` preferences. Intermission Music panel exposes the same quick preset pickers.
- Stage feedback: centered loading/resuming status; countdown status included while starting.
- Fullscreen: timer/progress + Start now projects the same SessionController interlude timer on fullscreen in portrait and landscape.
- Main Stage: Wi-Fi/remote-status badge removed from the Stage header only; remote features are otherwise unchanged.
- Interlude fade: alpha reaches zero at countdown endpoint; no separate outgoing lyric ghost dissolve overlays countdown start. Ordinary lyric transitions remain.
- Lazy engine path: disabled `openLazy/openLazyFd` in `SoundFontSource`. The pinned TSF lazy reader uses eager buffers, its sample loader zero-fills, and its preset prefetch has a TODO. Playback is restored to verified eager open. Download validation is `validateFile` structure-only, not eager PCM decoding. Lazy loading is not claimed as active pending complete upstream implementation and native audio tests.

## Validation

- Android gates passed: `compileDebugKotlin`, Java and androidTest compilation, ktlint, detekt, `assembleDebug`, zero lint debt, coreRegression 73,997, `assembleDebugAndroidTest`.
- APK verified: `ph.kanta.reborn`, 401,876,248 bytes, SHA-256 `f1845d57e157ebd90b38d775526540ba94136078f586124f4cc102636e9b037b`.
- Focused host tests: 84 passed; additional broad host group: 46 passed. Full host suite: 578 passed, with the same two known unrelated stale failures (`music_sources`, `score_presets`).
- Native SoundFont test passed `-Wall -Wextra -Werror` with fixture playback (~439.3 Hz, transposed ~880.3 Hz). ASan/UBSan local link unavailable: Alpine GCC sanitizer runtimes are missing; hosted CI remains required.
- Documentation sync paths covered; `git diff --check` clean.
- No device install, visual acceptance, or audio audition. Fullscreen orientation RuntimeChecks compile but have not been emulator/device-executed here.

## Next action

Finish the exact final checks, commit the whole scoped batch, push `main`, and monitor exact-head GitHub Android validation and resulting publish/deploy workflows until completion. Diagnose and fix only failures from this batch. Report green status separately from device acceptance.


---

# Session Handoff — 2026-12-11 (Kotlin UI component migration wave 2)

Draft PR #232 (`feature/kotlin-first-ui-wave`) carries the first wave: `KantaMediaRow`, `KantaSectionHeader`, `KantaScreenHeader`, `KantaIconButton`, `KantaButton` migrated from Java to Kotlin with unchanged public APIs and lint suppression contracts. CI on the draft is green. The `coreRegression` host harness remains Java-only for now.

Wave 2 migrates five more presentational components one slice at a time with the same per-slice gate (`compileDebugKotlin`, `compileDebugJavaWithJavac`, `ktlintCheck`, `detekt`, `assembleDebug`, `coreRegression`, full Android host suite, doc-sync): `KantaCard`, `KantaProgressBar`, `KantaStepper`, `KantaTabSelector`, and `KantaSearchBar` (all done).

Wave 2.5 (remaining view primitives) is COMPLETE: `KantaImageButton`, `KantaSongArtwork`, `KantaTransportControls`, `UpNextTicker`, and `InlineKeyboard` are all Kotlin (slices 1-5). All 15 presentational components under `ui/components/` are now Kotlin; the screen classes and `MainActivity` remain Java. Note: another agent has uncommitted M3 menu restructure work in the primary checkout (MainActivity/MenuSurface), so wave-2.5 validation runs in a clean worktree at the branch tip to keep that lint gate honest; commits use explicit pathspecs. Push to the draft PR happens only after the full wave is validated.

Phase 4 (feature-level presenters and screens) is in progress: `BrowserFilter`
(slice 1), `KantaQueueScreen` (slice 2, the 686-line Up Next split screen),
and `KantaNowPlayingScreen` (slice 3, the now-playing projection) are
migrated with unchanged public APIs; the only remaining phase-4 item is
the intermission workspace, which stays blocked until the
portrait/landscape parent-ownership regression is device-accepted. The branch also carries the TSF FluidSynth-parity MIDI wiring: 0xAx poly pressure, 0xDx glissando note-on and Roland GS SysEx now reach the engine via `SoundFontPlayback.deliver`, and `MidiLyrics` gained the 0xDx data-byte fix (the old 0xe0 mask desynced the stream after the first glissando note) plus bounded F0-41 payload capture on `Message.payload`. Note: TSF lazy loading is being implemented in a separate workspace; The SoundFonts page now carries the opt-in GS effect pickers (reverb/chorus
presets + advanced custom panel) driven by `SessionController` effect state
applied through `SoundFontPlayback.effects()`. Lazy sample loading (originally
landed on main from a separate workspace) is now wired into `SoundFontSource.open()`
as the default bank load with a 256 MB cache ceiling and a full-load fallback;
audible device acceptance of a large lazy bank is still pending. Before slice 1 the branch merged with main to take
in the TinySoundFont FluidSynth-parity commits (76a37e7, 6518527, 6852d0c);
doc conflicts resolved newest-first. `testDebugUnitTest` does not compile in
this environment (pre-existing `src/test` issues), so the 21
`BrowserFilterTest` JVM assertions are executed per slice by compiling the
Kotlin output and running the test against `BrowserFilter.class` (21/21).
`test_android_queue_search_screen.py` and `test_android_lint_security.py`
resolve `KantaQueueScreen` as `.java` or `.kt`.

## Previous — Intermission portrait mount repair

Owner reported the Intermission editor blank in portrait on Sony SO-51A Android 12;
landscape rotation made it appear, and diagnostics showed an earlier
`MainActivity.render:858` IllegalStateException during configuration rebuild.

Root cause traced to `MainActivity.render()`: Intermission's fixed
`InterludeEditorWorkspace` is mounted in sibling `editorHost`, but the shared
`body` was also reparented into `queueViewport` for every pinned destination.
That Queue-only viewport path could steal the body/measurement from the fixed
Intermission host. The fix leaves body ownership with `editorHost` for
Intermission and reparents into `queueViewport` only for Queue.

Local changes are uncommitted. Host Android suite: 227 passed; focused Java
compile and lint passed. Device portrait rendering and exact-SHA CI remain open.


Owner requested restored countdown visibility, centered embedded stage identity,
key/tempo overlay repositioning, removal of the Offline caption, Interlude grid
alignment fixes, and PCM_FLOAT-first playback with PCM16 fallback. Changes are
local and not yet pushed.

Validation: focused stage/countdown/audio/UI contracts 65 passed; the later local
UI repair batch passed 99 focused tests; Java/native compile, debug lint debt and
73,997 core checks passed. Full host suite previously passed 551 with 2 known
unrelated stale failures (music_sources label and score_presets threshold).
Physical-device visual/listening acceptance remains open. The current batch is
local and pending owner review/push.

The previous M3/rollback context follows.

Implements the Kanta Menu M3 Redesign package (programmatic Java port), fixes
the fullscreen song-badge not showing in landscape by mounting it top-centre
below the close toggle, and adds a feed-carried "Roll back to previous
version" (previousAndroid) with full OTA verification. Committed locally;
pushed to main for validation. Device visual/rollback acceptance remains open.

# Session Handoff

Updated: 2026-12-10 05:54 PH (UTC+08:00)
Source: `2d1cdc9` on local `main`, based on pushed `6c2f0e2`
Remote status: **not pushed**, `main` ahead by one commit

## Owner request

- Put compact song title + artist badge beside the KANTA logo on Main Stage;
  in fullscreen put it below the close/toggle control.
- Refactor Up Next from references `67005.png` and `67006.png`: search/chips
  fixed, result list scrolls, Next Up stays pinned as more songs are reserved,
  the rest of reserved items scroll independently, and navigation stays fixed.
- Selectively use `Kanta_iOS27_LiquidGlass_Stage_Refactor.zip`.

## Local implementation in `2d1cdc9`

- `StageSongBadge` compacted (24 dp mic well, 4 dp vertical padding, 13/11 sp
  title/artist) and has top-anchor APIs respecting system/cutout insets.
  MainActivity places the badge adjacent to the KANTA mark; fullscreen places
  it under the close/toggle. The old fullscreen bottom-left mount was removed.
- Up Next is fixed to a non-nested-scrolling frame; its result ScrollView is
  below fixed search/chips, and the queue pane has a fixed Next Up row above
  the independent remaining-items ScrollView. Queue tab body moves out of the
  generic page NestedScrollView into a fixed utility viewport; bottom nav stays
  outside. Drag handles can cross the fixed Next Up boundary and emit the full
  combined reservation UUID order; MainActivity applies all ID moves.
- Selectively integrated provided `KantaLiquidGlass` factories for queue
  search/result/reserved cards, Stage transport buttons, compact keypad action
  row/jewel buttons and Up Next ticker. Three unused legacy queue drawables
  removed. Did not wholesale replace `StagePresenceOverlay` or add package's
  unrequested standby Play Now action; kept existing standby APIs/behavior.

## Validation and blockers

- `:app:assembleDebug`, `:app:assembleRelease`, `:app:lintDebug`,
  `:app:lintRelease`, debug/release lint-debt checks, `:app:coreRegression`
  (73,997), and `:app:assembleDebugAndroidTest` all passed before checkpoint.
  Latest debug compile + androidTest compile + lint debt + coreRegression
  passed. No device/emulator rendering or installation was performed.
- Focused UI suite: 73 passed. Full host suite: 549 passed, 2 known stale
  expectations remain: imports test expects retired song-code expression;
  score-presets test expects old threshold. Both are present against pushed
  base and unrelated.
- `git diff --check` passed. **Documentation sync result is not reliable:**
  the checker received short base `6c2f0e2`, which is not present as a local
  commit object, and likely resolved it to HEAD; rerun with fetched full
  `origin/main` SHA (after `git fetch origin main`) versus `2d1cdc9`.
- Local commit: `2d1cdc9 fix(android): pin Stage badge and Up Next lists`.
  Repo status after commit: clean, `main...origin/main [ahead 1]`.
  No push, no CI run on this commit.

## Acceptance still open

No device check on the SO-51A. Verify queue screen geometry, whether the
reference's single fixed Next Up row or multi-visible queue composition is
preferred (the supplied images show different states), independent scrolling,
drag across the pinned row, badge alignment by the KANTA mark, compact height,
fullscreen position under close, and long title. Do not describe this UI as
accepted until device review. Next: fetch `origin/main`, run docs sync using
full SHAs, review final diff, then push only after owner accepts the view;
run Android CI on the exact pushed SHA.
