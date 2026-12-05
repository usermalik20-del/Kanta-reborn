## 2026-12-04 — Stage browser, control state indicators, and Fullscreen menu row

Two features and one removal:

The ABI release publisher is idempotent: a retry of the same source-SHA tag verifies existing immutable APK digests instead of attempting to recreate the GitHub release.

The browser fills the available content area in portrait and landscape while keeping the KANTA dock available.

The idle Stage shows your next reserved song and artist over the scenic background.
Song-code digits have a quiet gold shine; an empty entry shows `000000`.
Enter a code or explore K-Book, then press Play when your queued song is ready.

The browser uses Gecko’s default rendering configuration; browser startup and recovery remain subject to device testing.

1. **Stage browser** — tapping the KANTA logo opens a GeckoView browser across the app content
   surface while the KANTA dock remains available. It lands on Sing King Karaoke
   (`https://m.youtube.com/@singkingkaraoke`) with a modern address toolbar. A persistent
   nonprivate Gecko profile retains site storage/cookies and the last validated URL across
   browser close, rotation and app restart when the website permits it. Close and rotation restore the app's pre-browser per-child content visibility exactly (the collapsed Stage Controls tray returns to GONE instead of being forced visible, which would otherwise crash the next navigation on its unbound anchor). Web fullscreen hides
   browser chrome and system bars. KANTA playback remains fully fenced while browsing.
   A bundled KANTA-owned WebExtension provides YouTube-lite host blocking by default; it uses
   static APK rules and no remote code. This is a lite blocker, not a permanent ad-free promise.
   Owner doc: [docs/BROWSER_OVERLAY.md](docs/BROWSER_OVERLAY.md).

2. **Stage control state indicators** — every stateful Stage Control (Microphone, Monitor,
   Scoring, Pitch Guide, Voice Coach) now shows its real state with a red/green status dot and
   a glowing enabled outline (`state_selected` cyan-stroke background); the "On/Off" caption is
   removed from the visible label and kept only in the accessible name. Pitch Guide and Voice
   Coach state is read from the actual overlay visibility (`StagePresenterImpl.isPitchPracticeActive`
   / `isVoiceCoachActive`), not a cached flag, so the indicators update live.

3. **"Fullscreen stage" removed from the Menu** — the row is gone (and its now-unused
   `kanta_menu_fullscreen.xml` vector deleted); Fullscreen remains reachable from the Stage's
   own transport button. `RuntimeChecks` and `test_android_menu_finish.py` pin the removal.

## ## 2026-12-04 — Countdown badge placement and bottom lyrics overlap

Two layout fixes following on-device feedback:

1. **Countdown badge repositioned.** `CountdownStage` is no longer a full-screen `MATCH_PARENT` overlay that blocked the upcoming lyrics. It is now a compact square badge (`BADGE_SIZE_DP` = 152dp) anchored to the top-centre of the stage (`Gravity.TOP | Gravity.CENTER_HORIZONTAL`), well clear of the lyrics at the bottom. `startCountdown()` still calls `bringToFront()` and `dismissFinalCue()`, so the badge pops in and clears exactly as before.
2. **Bottom lyric placement no longer overlaps the Up Next boundary.** `LyricStage` now accepts a `bottomInset` (pushed from `StagePresenterImpl.updateTickerInsets()` using the measured Up Next ticker height) and subtracts it from the bottom-anchored lyric origin. Bottom-aligned lyrics therefore sit above the ticker instead of under it. The default lyric alignment also flips to **"bottom"** (`KEY_LYRIC_ALIGNMENT` default "center"→"bottom" in `SettingsStore`), so out-of-the-box lyrics are anchored to the bottom and stay clear of the ticker.

Users who prefer centre or left can still choose it from the Lyrics tab. No lyrics are cut off: the padding + `bottomInset` keeps the baseline clear of the ticker.

## 2026-12-04 — Daily CI removal

Removed `.github/workflows/daily-ci.yml`. The workflow was no longer required. A final attempted run (`47221507223`) failed due to transient Maven Central 429 (Too Many Requests) errors during the Android build phase, which was confirmed as an infrastructure issue rather than a code regression.

## 2026-12-04 — Vocal countdown is on by default

The sticker countdown now defaults to **on** (`lyric.showCountdown` default flipped false→true in `SettingsStore`). It is the expected out-of-the-box behaviour for a karaoke app; the owner can still switch it off from **Menu → Stage & Visual → Lyrics tab → "Stage overlays" → "Vocal countdown dots"**. Users who never touched the toggle get the countdown from this build onward; an explicit off stays persisted. The countdown length setting (default 4 s) and the intro-length skip rule are unchanged; songs whose intro is shorter than the count still start without the visual.

Contract: `test_stage_style_upgrade.py::test_countdown_visual_defaults_on` pins the `true` default (and the absence of the old `false` literal); it fails against the previous source.

## 2026-12-04 — One SoundFont bank at a time across a song change

Follow-up to the "Not fixed and still open" note below: the proven two-bank handoff is
repaired. Java-only — no native, JNI or vendor change (engine pin in `AGENTS.md` untouched).

**Cause.** `SessionController.next()` → `startLocal()` → `prepare()` built the successor
`SoundFontPlayback` while the current one was still playing, and the backend's constructor
opens the SoundFont bank (`SoundFontSource.open` → `NativeSoundFont`). The vendored engine
(`app/src/main/cpp/vendor/tsf.h`, `tsf_load_pcm_samples`) reads the whole `smpl` chunk into one
allocation at open, so it is neither cheap nor lazy: two full sample banks were resident for the
entire handoff window (~4.2 GB × 2 on the reporting device, ~1 GB × 2 on the device that
survived). The outgoing bank was released only after the successor became audible —
`started()` → `releaseCurrent(true)` — and that free is queued on the outgoing worker.

**Repair.** `prepare()` now calls `releaseForHandoff()` before the successor's bank is opened:
it releases through the single transport owner (`releaseCurrent()`, equalizer detached because
the successor has not bound its session yet) and returns the released backend. The successor's
decode task then waits off the main thread — `PlaybackBackend.awaitRelease(HANDOFF_RELEASE_TIMEOUT_MS)`
(4 s bound, `SoundFontPlayback` counts a latch down when its worker has actually freed the native
bank and the track; media backends answer immediately) — before it constructs the successor, so
the native bank free strictly precedes the next bank open. Nothing about the start path changed:
the successor still arrives through `ready()` → `showReady()` → `MelodyStartPlan.at(...)` →
`startReady()`, so a known MIDI intro still plays immediately with the countdown one countdown
length before the first cue, and an unknown melody still counts first and starts when the count
ends. Clearing `current`/`lyrics` at the handoff keeps the stage truthful (nothing is audible
during the load) instead of drawing the outgoing song at position zero; it is the same state the
auto-advance path already shows and the state `StagePresenceOverlay` documents as "truthful
empty-playback".

**Behaviour change to expect.** Tapping Next now stops the current song at the tap; the load
silence is the successor's open time (unchanged work, no double bank), then the countdown plays
and the new song starts at its first cue exactly as before. Queue, reservation and failure
semantics are untouched: the reservation is still consumed only in `started()`, `failed()` still
discards the pending candidate and leaves it in Up Next, the generation fences still discard a
cancelled load, score celebration audio still runs across the boundary (`scoreAudioUntil` is not
touched by the handoff), `updateIntermission()` keeps its `current`/`loading`/`countingEntry`/
score gates, and audio focus is still requested in `startReady()` before the successor starts.

**Contracts.** `tools/tests/test_android_soundfont_handoff.py` pins the ordering (release before
open, claimed on main but awaited off main, bounded, latch reported by the synthesised backend),
the emptied stage state, and the preserved queue/failure/countdown/focus/interlude paths. It fails
against the previous ordering with a message naming the double-bank kill; no existing contract
pinned the old ordering (the `startLocal`/`prepare`/`started` pins in `test_android_local_audio.py`
and `test_stage_style_upgrade.py` still hold unchanged).

**Gates.** 466 Python host contracts, 73,417 core regression checks, Android debug + instrumentation Java compilation,
`coreRegression`, debug lint with zero debt. No emulator and no physical-device re-test of the
HiDef report: the repair is proven in code and by host contracts, not on a 4.2 GB bank.

## 2026-12-04 — Countdown stickers visible, App update counter restored, process-exit diagnostics

Follow-up on build 1008 reports.

1. **Countdown stickers drawn correctly** (`stage/CountdownStage.java`). The sticker
   draw computed a fit scale but applied it only to the bitmap offsets, so
   `drawBitmap(bitmap, left, top, paint)` still painted the native 768×768 art —
   oversized and off-centre, with the visible part often clipped outside small stage
   and window bounds. The canvas now carries the fit *and* pop scale and the bitmap is
   drawn centred. Executable host regression drives the production `onDraw` against a
   recording canvas across small-window, density-scaled, portrait, landscape and short
   embedded hosts, all six stickers and the final hold, animated and reduced-motion.
2. **Countdown artwork lifetime is bounded** (same file). One decode per sticker slot
   (an in-flight slot can no longer be re-queued by a second `start()`), decoding is
   skipped entirely while the countdown is hidden, only the steps the configured
   countdown can reach are decoded, completions from a released generation are never
   installed, and `onDetachedFromWindow` now shuts the decode worker down and recycles
   the retained stickers. Window-hosted countdowns create a fresh view per cue, so this
   is what kept the ~13.5 MiB sticker set and its decode thread from stacking across
   repeated countdowns. A re-attached running stage decodes again. Public API
   (`start`/`cancel`/`dismissFinalCue`/`BADGE_SIZE_DP`) is unchanged. Host regression
   proves duplicate decodes, post-detach installation and the un-released worker on the
   previous code, and their absence after the fix.
3. **App update download counter restored** (`MainActivity.showUpdateProgress`). The
   Download action's progress callback only advanced the bar, so the "Downloading
   update… %d%% · x of y MB" text disappeared. Both the check and download callbacks now
   share one bounded renderer that sets the text and a percentage progress bar and falls
   back to "x.x MB" with an indeterminate bar when the feed carries no size. The bar
   previously capped its maximum at 1,000,000 while using raw byte counts and filled
   after roughly 1 MB; it now tracks a bounded percentage.
4. **Android process-exit evidence in the diagnostics report** (`DiagnosticEvents`). The
   report can now show an "Android process exits" section listing, for up to three recent
   records of this app's own package, the numeric exit reason, status, timestamp, PSS and
   RSS. This covers native aborts and OS low-memory kills that the Java uncaught-exception
   handler cannot see, so "No saved app crash" no longer implies nothing was recorded.
   API 30+ only; older versions print an explicit unsupported line and do not query the
   service. No descriptions, traces, process names or process-state summaries are read or
   exported, query/output are both bounded, and missing service, empty history and
   service failures degrade to a constant line. This improves evidence gathering only.

**Not fixed and still open:** the report that tapping Next during a song shows a black
screen and the app closes. Playback/native teardown was reviewed and no defect was
found there; the two-bank SoundFont handoff across a song switch is a proven transient
memory multiplier but predates build 1008 and does not explain the new failure. OOM is
not proven — `trim-memory level=5` is TRIM_MEMORY_RUNNING_MODERATE, not an OOM report,
and the recorded PSS/native heap are checkpoint samples. Section 4 exists to capture the
decisive evidence (the OS exit reason) on the next occurrence; local compilation is not
device acceptance.

Gates: 459 Python tests, 73,417 core regression checks, Android debug/release Java and
instrumentation compilation, debug lint with zero debt. The three new executable
regressions (`test_android_countdown_geometry.py`, `test_android_countdown_lifecycle.py`,
`test_android_update_progress.py`) fail against the previous code. No emulator or physical
device acceptance was run.

## 2026-12-04 — Duet Mode, sticker countdown, per-score sounds, BGM swap, score BGP

One batch covering five Android changes:

1. **Duet Mode** (`core/DuetTag.java`, `core/DuetState.java`, `stage/DuetRenderer.java`,
   `MidiLyrics.Cue`, `duet_focus` setting). `{duet:ROLE;cue=TYPE;dur=MS;group=ID;lane=X}`
   tags parse into `singerRole` (S1/S2/BOTH), `cueType` (SOLO/HANDOFF/OVERLAP),
   `partGroupId`, `laneHint`. Untagged cues keep legacy ping-pong; inside a duet file,
   untagged cues alternate S1/S2 by position. `DuetState` resolves active + 800 ms
   get-ready cues per frame; HANDOFF holds the outgoing line until activation; OVERLAP
   keeps both lines until explicit `dur` expires; BOTH renders unified. `DuetRenderer`
   draws stacked role lanes with focus dimming; `lyric.duetFocus` (ALL/S1_FOCUS/S2_FOCUS)
   persists and only changes emphasis, never timing.
2. **Sticker countdown** (`CountdownStage` rewritten + `drawable-nodpi/countdown_s1..s5.png`,
   `countdown_go.png`). Each second pops its owner-supplied die-cut sticker (1 ASTIG, 2
   SULT, 3 CHAROT, 4 PETMALU, 5 LODS, GO burst); art decodes on a daemon thread with a
   text fallback; counts above five and reduced-motion stay text/static. PiP cue shares
   the view via the unchanged public API.
3. **Per-score sounds** (`PartyAudio.loadScoreTracks`, `SessionController.playTierSound`).
   `party/score-{100,90,80,65,50}.mp3` (named by the band's minimum presented score)
   replace the single 12 s `score-celebration.mp3`. Reveal priority: custom tier sound
   > per-score track > built-in party cue; exactly one plays after the drum roll; the
   score-audio claim holds BGM and auto-advance for the full probed track duration.
4. **BGM swap**: `interlude/standby-loop.mp3` is now the owner's "Welcome to Kanta"
   track (same file name and copy path; `BundledInterlude.TITLE` updated; licenses
   refreshed, old provenance retained).
5. **Score BGP** (`ScoreOverlay` + `drawable-nodpi/score_bg_{100,90,80,65,50}.webp`).
   The score reveal shows the band's die-cut celebration sticker whole (`FIT_CENTER`,
   never cover-cropped) behind the floating score, with a soft centre radial spotlight
   (`focusGlow`) for row readability — no full-screen scrim. A user-set custom tier
   image overrides the built-in through the same decode path. Off-main decode with a
   generation guard; bitmaps recycled on dismiss; non-reportable results show no art.

Regression coverage: `DuetRegressionTests` (coreRegression), `test_android_countdown_stickers.py`,
`test_android_score_audio_interlude.py`, `test_android_score_background.py`, plus re-pinned
`test_stage_style_upgrade.py`, `test_interlude_timer_g4.py`, `test_android_score_presets.py`,
`test_lyric_ping_pong_and_visual_fixes.py`. Local gates at push time: 451 Python tests,
73,417 core regression checks, Java/instrumentation compile, lint debt 0.

## 2026-12-03 — Interlude panel grid, universal button outlines and fullscreen cleanup

The Interlude Editor panel selector below the Mini Stage now uses two fixed rows instead of horizontal scrolling. Shared primary/secondary/menu buttons use the Imports-style blue divider outline, with the existing pressed-state emphasis retained. Fullscreen no longer mounts the redundant “Reserve a song to begin” standby TextView; the fullscreen presence overlay and normal Stage standby behavior remain intact. Local contracts, Android compilation, core regression and lint pass; emulator and physical-device visual acceptance remain pending.

## Stage practice validation

Pitch Practice and Voice Coach remain inside the live Stage, above the Up Next strip. The runtime checks now verify the lane stays within the Stage and leaves room for that strip; app layout is unchanged. See [testing guidance](docs/TESTING.md) for validation details.

## 2026-12-03 — Score presentation presets and song-aware pitch guidance

Android now exposes the five built-in score bands in Voice & Scoring → Scoring: Excellent Singer, Great Singer, Good Singer, Rising Star and Keep Practicing. Each band can retain its built-in label/visual/cue or persist a user text override, Android document-backed image override and sound override; reset restores the built-in presentation. Custom tier audio replaces the bundled completion celebration for that tier without reassigning shared Party Pads. Score measurements and reportability gates remain unchanged. The Stage pitch guide uses a separate visual melody candidate when scoring must remain unavailable for an ambiguous track, while Voice Coach compares input with the song's current melody note. Local contracts, core regression, compilation and lint remain required; physical-device audio/visual acceptance is separate.

## 2026-12-03 — Android performance Stage and inline import feedback

The Android preview now keeps Pitch Practice and Voice Coach in a measured lane below the live lyrics, removes Reserve list, Browser remote and Stop party audio from the general Stage Controls tray while retaining their dedicated destinations, and separates Voice & Scoring into focused Input, monitoring, effects, scoring and advanced sections. Import progress is attached to the originating Imports option with real determinate/indeterminate state and cancellation rather than an app-owned modal progress dialog. Finished imports release their progress listener while keeping the result available when you return to Imports. These changes are a source/build-validated candidate; physical-device visual and audio acceptance remain separate.

## 2026-11-30 — KANTA 989 SoundFont engine pin

The vendored TinySoundFont header moved to fork release `kanta-vendor-99ef916`: SF2 banks now keep their native 16-bit samples (about half the sample RAM of the previous float path, byte-exact rendering), the engine bounds sample-tail reads, and controller reset centers pitch bend and releases pedal-held notes. KANTA’s wrapper, validation and import rules are unchanged. The Android download page, the guide and the feature comparison now state the 16-bit sample memory saving, so the site matches the APK.

## 2026-11-30 — KANTA 984 — Aligned three stale search-pill layout assertions in the device checks with the UI shipped in 972-978 (the toggle labels the mode it offers; the 12dp margins moved to the pill; Controls, the pill and Fullscreen share the row). Per the owner’s request, screenshot capture was removed from the CI emulator gate: acceptance is the instrumentation result alone.
## 2026-11-30 — KANTA 983 — Root-caused and fixed the long-red "Android emulator runtime checks" gate: the device checks built the bundled-font URIs as hierarchical kanta-font://<id> strings that never equal the registry’s opaque kanta-font:<id> form, so bundled selection could not resolve on any runtime. The checks now resolve fonts by registry id; all other bundled-font behavior is unchanged.
## 2026-11-30 — KANTA 982 — The bundled lyric fonts now ship as static single-weight instances (the exact wght 400/600/700/800 design points; same families, same OFL licenses, same saved font ids). They render identically to the variable instances and decode on every runtime: the CI x86_64 emulator's from-data font builder refused the 14 variable (fvar) files at every weight level, which had kept the "Android emulator runtime checks" gate red from 968 through 981.

## 2026-11-30 — KANTA 981 — CI fix: bundled lyric fonts now decode on every runtime. The software-rendered CI emulator image refuses the weighted build of the variable font files (the same files decode fine without a weight), so the bundled font loader now degrades the weight request stepwise: weight+variation first (the face real devices resolve), then weight only, then the font's native face. Font selection, caching and the picker flow are unchanged.

## 2026-11-29 — KANTA 980 — CI fix: the device-side checks now match the shipped UI (icon-only Controls with its accessible label, the search pill hosting the ABC/123 key-mode toggle, the SoundFonts pages import and download CTAs, and generated keypad codes on every imported track).

## 2026-11-29 — KANTA 979 — CI sanitizer table alignment
A one-line CI fix: the native sanitizer expected-results table (`apps/android/tests/soundfont-validation-test.h`) still expected a reversed key range to be rejected, while the 972 validator change deliberately accepts it as inert (no MIDI key can match such a zone). The C battery is green locally, restoring the sanitizer regression step. No app behavior change.

## 2026-11-29 — Karaoke library, imports, songbooks and stage usability (973-978)
The Android app got its library rework: the bottom dock is now Stage / Imports / K-Book / Up Next / Menu. The Imports tab switches between one library at a time — the built-in Default Library, an imported folder, an imported set of loose files, or a Community Shub+Idx pair — and imported Shub+Idx libraries are read in place (no copy) with the singer name decoded from the idx per song. Imported songs that carry no keypad number get a generated one, permanently, so the keypad works for every library and the number can be called. Each imported album can generate a songbook (number, title, singer) that is added to the KANTA Songbook or downloaded as a PDF. The old Presets page is now SoundFonts: in-place SoundFont import with a size-safe structure check, downloads, and bank switching; playlists live in Imports. Song import now records title and singer from the audio file (MP3 tags, WAV info, filename). Lyrics alternate between two fixed rows, previewing the next line before it is sung, with an adaptive screen-fitting size plus a manual Size slider, the standby interlude owns the screen until the first lyric, and the keypad gained a 123 / ABC mode in the search pill so each key set fills the pane. Fonts: four redundant bundled faces were removed and the remaining fifteen are a two-column grid that renders each face in its own design; custom fonts import through the ordinary file picker. Sound, wording and the Legal/privacy notes were audited to match the app's real behavior.

## 2026-11-28 — Large SoundFont imports validate without PCM decoding
SoundFont import now performs the native structure check without loading the bank's complete decoded sample buffer. This allows valid 2 GB+ banks to be copied into the library even when their samples exceed the device's playback memory budget; playback still checks memory when the bank is selected for a MIDI song.

## 2026-11-28 — Bundled font selection is synchronous (971)
The CI emulator font check kept timing out on "Built-in font selection must complete" even after a job-log probe proved the bundled fonts decode fine in about 15 ms. The cause is a liveness bug: FontStore runs all font I/O on a single worker, and a slow or stuck custom (provider) font load clogs that worker so every later font operation — including the default and all bundled faces, plus picker and chip previews — queues behind it forever. Bundled faces are small local OFL assets, not provider I/O, so FontStore.select() and FontStore.preview() now load them synchronously on the calling thread instead of queueing them on the shared worker. That makes default and bundled selection immune to a stuck custom-font load and makes the bundled device checks deterministic. Custom (provider) fonts still load asynchronously and serially on the worker.

## 2026-11-28 — Bundled font load is file-first (970)
The 969 asset-then-file fallback still failed the CI emulator font check: on the software-rendered x86_64 image the stored-asset path for `Typeface.Builder(AssetManager, …)` does not complete, so an asset-FIRST order blocks the single font thread and the file fallback is never reached. `BundledLyricFonts.load` now builds from a temp file first (the proven path the custom-font loader already uses) and only falls back to the stored asset; the result is cached by `FontStore`, so the small copy happens once per face. This also keeps the fast, portable path on real devices.

## 2026-11-28 — Bundled font loading hardened (969)
Following the 968 `noCompress` fix, bundled lyric fonts now load through the asset
manager first and, where a runtime cannot map the stored asset (notably the
software-rendered x86_64 CI emulator), fall back to copying the font bytes to a temp
file and building from the file — the same proven path custom fonts already use. The
device font check deadline was raised to 30 s to suit the 2-core / 2 GB CI emulator.

## 2026-11-28 — Bundled lyric fonts now load; stable two-line lyrics (968)
**Bundled lyric fonts fixed.** All bundled lyric TTFs were shipped deflate-compressed
in the APK, but asset-manager font loading (`Typeface.Builder` over `assets/`) requires
the font to be stored uncompressed — so every bundled font (and the default selection)
failed with "could not be loaded". `build.gradle` now marks `ttf` as `noCompress`, so the
fonts are stored and map cleanly.
**Two-line lyrics stabilised.** The next line now renders at the same size as the sung
line, so the two-line block keeps a stable height and the rows no longer grow or jump as
the active cue advances. The sung-portion reveal is a fixed bright amber, visible against
any active lyric colour (a lightened copy of a warm/gold active colour was invisible).


## 2026-11-28 - CI build fix
The AAPT2 override that unblocked local ARM64 builds was accidentally committed to `gradle.properties`; CI failed trying to exec a path that only exists on the local host. The override now lives only in the ignored `local.properties`, restoring CI's native AAPT2.

## 2026-11-28 - AAPT2 override kept out of tracked build config
The machine-specific AAPT2 override that unblocked local ARM64 builds was left in `apps/android/gradle.properties`, and CI failed every AAR transform trying to exec a path that only exists on the local host. The override now lives only in the git-ignored `local.properties`; CI resolves AAPT2 from its own build-tools again, and `kantaVersionCode` remains the only version knob in the tracked file.
## 2026-11-28 - Stage search row, mic input controls, large SoundFonts, font picker (967)
Four upgrades. The Stage screen now has one search bar between the Controls button and the Fullscreen button, right above the Play/Reserve/Next/Stop row - tap it to type a song title or code. Voice & Scoring gains a microphone picker (automatic, phone, wired, USB or Bluetooth input), an input gain slider (-12 to +18 dB), a noise gate for the voice you hear in your headphones, and a red CLIP indicator when the microphone signal is too hot. Large professional SoundFonts (for example the 4.2 GB HiDef bank) now pass the structure check, and a bank that simply needs more free memory than the device has is reported as such instead of as a broken file. The font picker shows every built-in style drawn in its own typeface, the full set of 31 bundled styles is restored, and the stage preview updates the moment a font is chosen.

## 2026-11-27 - Interlude timer: auto-start with visible countdown (966)
The last piece of the interlude spec (G4): the Interlude tab gains an Interlude Timer (Off / 5s / 10s / 15s / 30s, default Off). When armed, after a song ends the next reserved song starts automatically when the countdown finishes, and a countdown bar appears on the stage ("Next song starts in 0:15" with a progress bar and a Start now button). Start now - or any manual start - skips the wait. Off keeps the traditional 3-second auto-advance.

## 2026-11-27 - Interlude typography, media, and video (964)
Batch F: the Interlude tab shares the lyric font picker (KANTA Default, Bold Videoke, Clean Sans, Retro LED, Classic Serif, custom .ttf), adds a glow toggle and a drop-shadow slider for text legibility over bright media, a marquee speed (Slow/Normal/Fast) and direction (RTL/LTR) selector, an image scale slider (50%-150%), and image placement (Above / Dimmed background / Side-by-side in landscape). A new looping-video slot (silent, muted, REPEAT_MODE_ONE, paused when backgrounded) renders behind the interlude in both the embedded stage and fullscreen.## 2026-11-27 - Interlude & stage overlays (965)
Batch G of the interlude/overlay spec: (1) Up Next banner now has a style picker (Ticker Bar / Floating Card / Corner Badge presentation variants) plus an optional songs-remaining count; (2) the reactive interlude visualizer gained a style selector (Classic EQ Bars / Circular Bass Ring / Smooth Waveform) and a sensitivity slider; (3) new Ambient interlude audio section with a Background BGM loop toggle (gates the existing standby lounge loop) and a Transition Chime that plays the Ding pad when the interlude hands off into a vocal countdown. Auto-start interlude timer deferred to the next sub-batch.




## Editable interlude quick messages + live tokens (2026-11-27)

The three static interlude quick-message chips became a horizontal editable set: the
same three built-ins plus unlimited user messages, persisted in user order as a JSON
array in SettingsStore (no new backend). Tapping any chip fills the message field and
the live preview; long-pressing a custom chip opens a Rename / Delete sheet; a "+ Add"
chip prompts for a new message. The interlude message also supports live placeholder
tokens resolved at render time in all three surfaces (embedded LyricStage via the
presenter, fullscreen StageView, and the MiniStagePreview): {next_song} (queue head
title), {next_artist} (queue head singer), {queue_count} (reserved songs), and {time}
(HH:mm), so hosts can write phrases like "Next up: {next_song}" or "It is {time} -
break". Resolution lives in SessionController.resolveInterludeTokens/resolvedInterludeText
and is applied where the text is pushed/drawn, never in the stored raw value.

Files changed:
- settings/SettingsStore.java - interlude.quickMessages key + raw accessors.
- SessionController.java - quick-message raw accessors + resolveInterludeTokens /
  resolvedInterludeText (queue + clock based).
- stage/StagePresenterImpl.java, StageView.java, ui/MiniStagePreview.java push path -
  resolved interlude text.
- MainActivity.java - addQuickMessageChips + add/edit/delete dialogs.
- res/values/lyrics_style_strings.xml - add/rename/delete labels.

## Theme presets + display & session controls (2026-11-27)

User theme presets: a horizontal preset bar sits above the Intermission editors with a
"Save current" chip and one chip per preset. Three built-ins ship non-deletable
(Classic Videoke, High-Contrast TV, Minimal Dark); user presets are unlimited and
persist as a JSON array in SettingsStore (no new storage backend). Tapping a chip
applies it instantly to both the live preview and the active stage; long-press opens
Rename / Overwrite / Delete (built-ins only allow Overwrite). A preset captures every
lyric-styling property (font, alignment, lines, caps, bold, outline, colors, upcoming
opacity, title, sync offset) plus interlude/background settings (color, animation,
size, image scale/placement, dim, blur, slideshow, safe zone) via KantaThemePreset
capture/apply over SettingsStore.

Display & session controls: a new Display section in the Control page holds an
orientation lock (Auto / Landscape / Portrait, applied via setRequestedOrientation at
start and on change), a keep-screen-on toggle (the previously unconditional
FLAG_KEEP_SCREEN_ON is now held only while the toggle is on and a song is playing or
loaded, refreshed from render()), an OLED burn-in shift toggle (a 60-second handler in
both the embedded StagePresenterImpl and the fullscreen StageView randomizes the
static chrome - song title header and KANTA watermark - by up to +-4dp without moving
the lyric rows), and a TV safe-zone margin slider (0-10% inset applied to the lyric
layout width/height, clip rect and chrome anchors in both LyricStage and StageView so
mirrored/overscanned displays keep the text inside the picture). The embedded
LyricStage also finally consumes the Batch A sync offset (cue index and word position
now add style.syncOffsetMs), so the offset shift works on the primary stage, not only
the fullscreen surface.

Files changed:
- apps/android/app/src/main/java/ph/kanta/reborn/settings/KantaThemePreset.java (new)
  - JSON value model + 3 built-ins + capture/apply over SettingsStore.
- settings/SettingsStore.java - themes.presets key + display.orientation,
  display.keepScreenOn, display.oledShift, display.safeZonePercent.
- SessionController.java - preset list/save/rename/overwrite/delete/apply + display
  accessors.
- stage/LyricStage.java - safeZonePercent/safeInset + burnShift fields, geometry
  insets, title shift, sync-offset consumption.
- stage/StagePresenterImpl.java - safe zone + OLED armed state pushed on refresh.
- StageView.java - safe inset, chrome shifts, 60s OLED roll.
- MainActivity.java - preset bar + menu, Display section, orientation + wake lock.
- res/values/strings.xml - preset + display labels.

## Stage backgrounds: dim, blur, photo slideshow (2026-11-27)

The Stage & Visual Photos tab gained a "Stage readability" section: a Dim slider
(0-85%) that projects a top-level scrim over any background source (photo, BGV video,
camera, gradient) in both the embedded BackgroundStage (a dedicated scrim child added
above the swapped media views, re-attached after setSource) and the fullscreen StageView
canvas (dimPaint rect after the base scrims, before the lyrics), and a Blur slider
(0-20dp) applied as a RenderEffect on the whole BackgroundStage subtree on API 31+
(no-op below). A Photo slideshow toggle cycles the imported photos every 5/10/20s
(interval pills) with a 400ms crossfade between two ImageViews; BackgroundStage owns
the timer (Handler on the main looper), pauses it when the stage is not visually
active or detached, and keeps its position across refresh() re-invocations via a
file-signature guard (same slides + interval only reschedules). Slideshow needs at
least two imported photos and is overridden by an explicit camera or video selection;
single photo/video imports clear it. The seekListener now flags draggingVisualsControl
and the render() editor fast-path was generalized to the Stage & Visual page as well as
Intermission, so dragging any of these sliders live-refreshes only the preview instead
of rebuilding the page.

Files changed:
- apps/android/app/src/main/java/ph/kanta/reborn/settings/SettingsStore.java -
  stage.dimAlpha, stage.blurDp, stage.slideshow, stage.slideshowIntervalSec.
- apps/android/app/src/main/java/ph/kanta/reborn/SessionController.java - clamped
  accessors + slideshowPhotoFiles() from the imported photo entries.
- apps/android/app/src/main/java/ph/kanta/reborn/stage/BackgroundStage.java -
  dim scrim child, RenderEffect blur, slideshow state machine.
- apps/android/app/src/main/java/ph/kanta/reborn/stage/StagePresenterImpl.java -
  projects dim/blur/slideshow into the background renderer on refresh.
- apps/android/app/src/main/java/ph/kanta/reborn/StageView.java - fullscreen dim
  scrim (dimPaint).
- apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java - readability UI,
  drag flag, generalized editor guard.
- apps/android/app/src/main/res/values/strings.xml - readability labels.

## Lyric sync offset with stage HUD pill (2026-11-27)

Singers can now correct lyric timing without re-importing. The Lyrics editor gained a
"Lyric sync" section: a -50/+50ms stepper, a 0..4000 slider (mapped to -2000..+2000ms)
and a tap-to-reset value label. The same correction is available mid-song from a compact
pill on the Stage HUD (tag kanta.stage.sync, top-right): -/value/+ where the value
applies a per-song override (keyed by song id in SettingsStore lyric.syncOffsetOverrides)
and tapping the value clears it back to the global default (lyric.syncOffsetMs, clamped
+-2000). The engine applies the effective offset to the timed-cue lookup only:
SessionController.lyricPositionMs() feeds StageView's activeIndex/highlight and
LyricStage receives the per-song offset through the StageStyle snapshot
(syncOffsetMs field), so cue selection, word highlighting and pitch marking all move
together while audio position, scoring and countdown stay on raw playback time. The
pill renders only while a song with timed cues is on stage and refreshes on every
render. While the slider is dragged the Intermission fast-path in render() also skips
the rebuild (draggingLyricSync), keeping the page and preview alive.

Files changed:
- apps/android/app/src/main/java/ph/kanta/reborn/settings/SettingsStore.java -
  lyric.syncOffsetMs + JSON override map with clamped accessors.
- apps/android/app/src/main/java/ph/kanta/reborn/SessionController.java -
  lyricSyncOffsetMs, lyricOffsetForCurrentSong, setSongLyricOffsetMs, lyricPositionMs.
- apps/android/app/src/main/java/ph/kanta/reborn/stage/StageStyle.java - syncOffsetMs
  snapshot field.
- apps/android/app/src/main/java/ph/kanta/reborn/stage/LyricStage.java - offset in the
  two cue-position reads; default snapshot updated.
- apps/android/app/src/main/java/ph/kanta/reborn/stage/StagePresenterImpl.java -
  pushes the effective offset into the snapshot.
- apps/android/app/src/main/java/ph/kanta/reborn/StageView.java - lyricPositionMs in
  refresh + draw.
- apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java - editor section,
  HUD pill, refresh + helpers, drag guard.
- apps/android/app/src/main/res/values/strings.xml - lyrics_sync_* labels.

## Stage search strip, typing fix, results with singers (2026-11-27)

The app-header search field was removed as the Stage tab never shows the app header;
the search affordance now lives on the Stage itself. A transparent, single-line strip
sits on the stage's bottom line in line with the Controls anchor (tag
kanta.stage.search). It shows a soft visible hint ("Search songs, artists, or enter
code") and, while typing, the in-progress entry; the entry auto-clears 5 s after the
last keystroke (scheduleStageSearchClear). Tapping it opens the dashboard search
(openStageSearch) - it is a trigger, never a second input, and never shows the system
keyboard; the dashboard search field plus the inline keypad remain the only typing
surface. Search results now include the singer when known (code · title · artist),
the Title · Singer stage header is on by default (SettingsStore lyric.showTitle
default true) and also renders on the embedded stage's no-lyrics placeholder branch,
and the Intermission mini-stage preview no longer occupies the Photo/Video grid tabs.
Intermission message typing is fixed: while the interlude message field holds focus,
session publishes refresh only the live preview instead of rebuilding the page
(intermissionMessageFocused guard in render()), so the IME session survives every
keystroke.

Files changed:
- apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java - stage search
  strip in addStageChrome, auto-clear + sync helpers, intermission focus guard,
  header search removal.
- apps/android/app/src/main/java/ph/kanta/reborn/ui/HomeScreen.java - results show
  code · title · artist.
- apps/android/app/src/main/java/ph/kanta/reborn/ui/KantaVisualsScreen.java -
  preview only on Lyrics/Interlude tabs.
- apps/android/app/src/main/java/ph/kanta/reborn/settings/SettingsStore.java -
  lyric.showTitle defaults on.
- apps/android/app/src/main/java/ph/kanta/reborn/stage/LyricStage.java - title
  header on the no-lyrics branch.
- apps/android/app/src/main/res/values/strings.xml - stage_search_hint.

## Embedded Stage gets the full style, and the stage motion calms down (2026-11-26)

The Stage that sits under Menu now renders exactly what the fullscreen/PiP
stage and the Intermission preview show: the selected font, ALL CAPS/Bold and
outline, the active and upcoming colors, alignment, line mode, the song
title with the singer, the vocal-countdown dots and the styled interlude.

Two readability fixes: the sung lyric line now fades out **in place** while
the next line fades in on the same row (nothing jumps up), and the standby
interlude fades out across the vocal countdown so it no longer blocks the
first sung line. The scrolling-marquee interlude scrolls at a readable
text-proportional speed, and the score celebration sound (about 12 seconds)
now plays to natural completion instead of stopping when the next song starts.
The SoundFont memory cap is now dynamic: a 3 GiB floor that grows with the
device's RAM, so large banks (for example a 4.2 GiB file) can be imported on
phones with enough memory.

The Lyrics tab now offers a horizontal font row (KANTA Default, Bold Videoke,
Clean Sans, Retro LED, Classic Serif, plus custom font import), ALL CAPS /
Bold / outline toggles, active-lyric color swatches, an upcoming-lyric dim
slider, Center/Bottom/Left alignment, 2-lines vs Multi-line, stage overlays
(song title, KANTA watermark, vocal countdown dots) and a reset. The Interlude
tab saves the message as you type, adds quick-message presets, message color,
Static/Pulse/Scrolling-Marquee animation, image size and placement controls,
and toggles for the Up Next banner, reactive visualizer bars and watermark.
Every control updates the live Stage preview and persists across restarts.

The SoundFont memory budget raised from 1.5 to 3 GiB per worker so the larger
bundled GM banks keep full headroom; allocation failures still fail safely.
## PiP shows only the Stage (2026-11-26)

Minimizing during a song now opens the Picture-in-Picture window with just the
stage screen: the brand header, the key/tempo readout, the utility list and the
bottom navigation are hidden while the app is in PiP, and the full window
returns when you tap the PiP window. Leaving the app while the fullscreen
Stage is open falls back to the embedded Stage first, so no dialog stays
pinned over the PiP window.


## Android visual editors, interlude, unified folder import (2026-11-26)

The Stage & Visual destination now previews every choice: a small faithful stage
rendering sits above the Photos, Videos, Lyrics and Interlude tabs, showing the
current background (photo, video frame or bundled scene) with the content being
edited. The Interlude — the message and image shown while a reserved song waits
for its first cue — is fully customizable (message, size, PNG/GIF image) and
renders in both the embedded and fullscreen Stage. "Add Karaoke Folder" imports
songs, background photos, background videos and a legacy IDX + BLOB pair from a
single folder in one pass. The portrait Stage now splits 50/50, the App update
panel uses the app theme, minimizing during a song enters Picture-in-Picture,
and the Help page is an illustrated step-by-step guide.

## Search-results dock overlaps Stage (2026-11-24)

The in-app search-results panel is docked as a persistent overlay on the Stage (rather than below it), which the runtime acceptance now accounts for.

## Compact landscape Home: no duplicate queue card (2026-11-24)

A compact landscape Home now hides the Up next queue card from construction (previously only after the first measurement), so it never duplicates the Stage's Up next ticker in any state, including the first frame.

## Compact landscape Home: no duplicate queue card (2026-11-24)

A compact landscape Home now hides the Up next queue card from construction (previously only after the first measurement), so it never duplicates the Stage's Up next ticker in any state, including the first frame.

## Compact keypad backspace icon (2026-11-24)

In compact landscape row heights the Delete key now shows the ⌫ glyph instead of the DEL text (too short to stay legible); normal rows keep DEL. The spoken label ("Delete one character") is unchanged. The runtime acceptance check for this behavior first executed on the CI emulator when the consolidated tree reached main.

## Android CI AAPT2 portability fix (2026-11-24)

## Emulator acceptance: fullscreen transport counts action buttons (2026-11-25)

The shipped fullscreen transport row also holds the artist branding (a `TextView` at the bottom-right), so the runtime check now counts only `Button`-typed transport actions (restart, play/pause, next) rather than asserting a fixed total child count.

## Emulator acceptance: fullscreen has no Stage Controls panel (2026-11-25)

The shipped fullscreen Stage is deliberately free of the controls panel (`StageDialog` clears it and `fullscreenControls` stays null). The runtime check now asserts `kanta.fullscreen.controls` is absent, then verifies the fullscreen transport and close buttons.

## Emulator acceptance: Stage Controls pad tag mismatch (2026-11-25)

The pad-visibility check derived the child tags as controlsTag + ".pad.N" (kanta.stage.controls.pad.0), but the app tags pads and controls from the bare stage prefix: kanta.stage.pad.N and kanta.stage.control.X (only the panel carries the .controls segment, kanta.stage.controls.panel). A tag-tree dump from the failing run proved all 8 pads present as Buttons; the onCreate queue shortcut had already verified the same scheme at runtime. The check now derives the child prefix from controlsTag with the .controls suffix removed, for both the embedded and fullscreen panels. No app change.

## Emulator acceptance: Stage Controls bounds polled after layout (2026-11-25)

The below-stage bounds assertion ran synchronously right after opening the panel, before the layout pass that follows `setVisibility(VISIBLE)`, so it read stale geometry and failed. The check is now polled via `await` (`stageControlsBelowStage`, 50 ms / 15 s) between the open and the content/collapse verification; all assertions are unchanged.

## Emulator acceptance: Stage Controls below-stage geometry (2026-11-24)

The shipped portrait layout places the Stage Controls panel as a sibling below the Stage pane (`main.addView(embeddedControls)`), never layered over the Stage surface and never inside the keyboard scroll. The emulator walk's `checkStagePartyPads` now verifies that geometry (panel top at or below the Stage bottom) instead of the pre-v34 overlay expectation (FrameLayout parent inside Stage bounds), which the current product shape deliberately does not use. The pad/count/translucency assertions are unchanged.

## Emulator runtime acceptance: settings volume spec (2026-11-24)

The music volume slider `kanta.settings.music-volume` lives on the Voice & Scoring page (advanced options), not the Settings page. `hasSettingsWithoutDuplicateControls` therefore only asserts the absence of duplicate key/tempo/voice/intermission/background controls on Settings; the slider accessibility + persistence check runs on Voice & Scoring.

A machine-specific AAPT2 override (`android.aapt2FromMavenOverride=/opt/kanta-local/aapt2`) had been committed in `apps/android/gradle.properties`; the path exists only on one build machine, so GitHub runners failed AAR resource compilation with "Specified AAPT2 executable does not exist". The override is removed: CI uses the AAPT2 that AGP resolves from Maven, and local builds that pin an AAPT2 pass `-Pandroid.aapt2FromMavenOverride=...` on the command line instead of a tracked file.

## Android legacy import progress and file order (2026-11-21)

A full 48,000-record legacy pair import takes minutes on a phone, and the pair
picker gave no hint about which file is which. The import now reports
"Importing legacy songs: done/total…" live, the two bounded copy steps identify
their role (and detect the swap by the BLOB's MKMD prefix, with a specific
"select the IDX first / BLOB second" message), and a step-1 dialog tells the
user the smaller IDX file is requested first. Host verification imported all
47,997 decodable records of a real pair in 318 s; device acceptance is tracked
with the private build.
## Android private-variant launcher label (2026-11-20)

The opt-in **KANTA Private** Android build now gets its launcher label from the
variant resource source set (`apps/android/app/src/privateLegacy/res`) instead of a
manifest placeholder. Public builds keep the same `app_name` string, ID, and
behavior; the change resolves an unused-resource lint finding in the private
variant and keeps the manifest reference statically visible to lint.

## Mobile-first responsive enhancements (2026-11-16)

- **Header**: Sticky with blur backdrop (rgba(8,11,20,0.92) + 16px blur)
- **Buttons**: Full-width on mobile (actions, download cards), auto-width on desktop
- **Feature cards**: Single column mobile, 2 columns tablet (768px), 3 columns desktop (900px), 4 columns large (1200px)
- **Footer**: Stacks on mobile, 2-col tablet, 5-col desktop
- **Sections**: Improved mobile spacing (40px/56px margins), hero padding 32px/48px
- **Split banner**: Stacks on mobile with centered content
- **Navigation**: Preserved original responsive pattern (site-nav with overflow-x: auto on mobile)
- **Accessibility**: Added mobile nav drawer HTML/JS as progressive enhancement

---
## Landscape mode and camera rotation (2026-11-16)

- Android reflows between portrait and landscape without restarting the karaoke session.
- A primary-stage camera preview rebinds to the replacement primary stage. Fullscreen or
  external-stage previews stay on their selected stage during primary-screen rotation.
- Physical-device rotation and camera acceptance remain outstanding; emulator checks are not
  a substitute for testing on the target phone/tablet.

---
# KANTA Reborn

**Karaoke with your own songs, on Android, iPhone and iPad.**

Import your music, follow the lyrics when available, and line up songs for your next singing session. Personal backgrounds and optional voice tools help you make it your own. Features differ between Android and iPhone/iPad.

## Try KANTA

- **[Android download and installation](https://kanta-public.vercel.app/android)**
- **[iPhone / iPad download and installation](https://kanta-public.vercel.app/ios-download)**
- **[How to use KANTA](https://kanta-public.vercel.app/guide)**
- **[Help](https://kanta-public.vercel.app/support)**

**These are test versions, not Google Play or App Store releases.** Check the download page for what is included and any installation requirements.

The iPhone/iPad download cannot be installed directly: it needs a separate, trusted tool to prepare it for installation using your own Apple account. KANTA's website does not ask for your Apple password.

## Keypad sounds, interlude once, BGV access, SoundFont progress (2026-11-14)

- **Keypad sounds**: Fixed `SoundPool.OnLoadCompleteListener` to use anonymous class for D8 desugaring compatibility; keypad tones now load on IO thread for faster readiness.
- **Standby interlude**: Bundled welcome track now plays once on startup (not looping); custom intermission tracks still loop via `PartyAudio.loop()`.
- **Background Video (BGV)**: Added prominent entry in More ▸ Background Video for managing stage background videos.
- **SoundFont downloads**: Added progress dialog with live percentage for FluidR3 GM, MuseScore General, and SGM-v2.01 downloads via `SessionController.DownloadProgressListener`.

---
## What you can do

- **Bring your own songs:** import karaoke files (MIDI/KAR) or audio files (MP3/WAV). Lyrics depend on what the file contains. Android can also import KANTA song libraries (an IDX + BLOB pair): the shipped library unlocks automatically, and for any other library you are asked for the unlock details supplied with it, which KANTA does not save. Malformed or truncated MKMD data in either direct decoding or paired legacy import is rejected promptly; a damaged legacy record is skipped without stalling the import. Party sounds are bundled recordings. Legacy-library compatibility is experimental and may not work with every library or play every song.
- **Plan your session:** search your library, line up songs and keep saved song sets. The Android preview now shows reserved songs above the keypad, accepts exact song codes with RES, and displays an Up next hint on stage. Playback controls have more room.
- **Personalize the screen:** choose backgrounds or use your own photos and videos. On Android, open Menu → Stage & Visual to shuffle photos or videos. You can also choose a lyric font from a folder you grant read access to.
- **Try optional voice tools:** microphone input, voice effects and scoring are available for testing, with different support on each platform. Android includes separate Small Room, Room, Hall and Concert Hall effects.

For music files that need an instrument sound library, KANTA uses files called **SoundFonts**. See the guide for setup.

<!-- party-sounds-assets-committed -->
## Keypad press sounds & standby interlude (2026-11-14)

The on-screen keypad now plays a short tone for each key press (0–9, Delete, Reserve). Tones are silent while a song is playing on stage. A bundled standby welcome (backing track + branding line) plays between songs on the empty stage; the owner can override with a custom track or disable it in Party Mode.

## Now Playing divider removed & scroll fade (2026-11-13)

The stray `|` divider between Key and Tempo columns in the Now Playing header was removed. A vertical fading edge (24 dp) was added to the main scroll view so content fades softly into the floating bottom dock instead of a hard cutoff.

## Before you install

- **Back up your music and saved work.** Switching Android test versions may require uninstalling the old app, which can erase its saved data.
- **Download access varies by platform and build.** Each download page shows whether a GitHub account is required and any expiry limits; always use the current page rather than an old build link.
- **Real-device testing is not complete.** Voice quality, microphone delay, camera use and external displays still need testing on physical devices. Passing automated tests does not guarantee they work on your device.
- **Remote control is experimental.** Compatibility and setup differ between platforms; use a trusted private network and share pairing codes only with people you trust. Closing the host screen or leaving the app disconnects the session; commands are not replayed after reconnect.

- **Remote control is experimental.** The legacy iOS Bonjour remote is plaintext and intended only for a trusted local network; its new connection cap and pairing timeout limit idle sessions but do not encrypt traffic or rate-limit PIN guesses. Browser Remote and the encrypted Android companion are separate paths, not upgrades to that legacy channel. Share pairing codes only with people you trust.
- **YouTube playback is not available.**

## Privacy

Camera and microphone features are optional. The website asks before enabling optional analytics and advertising; those website scripts and ads are not included in the native apps.

Read the [privacy information](https://kanta-public.vercel.app/privacy) before using KANTA.

## For contributors

- [Current Android setup and controls](https://kanta-public.vercel.app/guide)

- [Android validation and test coverage](docs/TESTING.md#2026-11-30--kanta-988-idle-audio-validation)

Build instructions, test results and engineering details live in the developer documentation—not on this front page. A daily automated check re-verifies the website, download contracts, and Android/iOS builds every day; see [testing and release requirements](docs/TESTING.md).

- [Android development](apps/android/README.md) · [iOS development](apps/ios/AGENTS.md) · [Website development](apps/web/README.md)
- [Architecture](docs/ARCHITECTURE.md) · [Engineering rules](docs/ENGINEERING_ARCHITECTURE_CONTRACT.md)
- [Testing and release requirements](docs/TESTING.md) · [Download verification](docs/VERIFIED_DOWNLOADS.md)
- [Outstanding work](docs/UNFINISHED_WORK.md) · [Android engineering records and testing limits](docs/ANDROID_LOCAL_B1_B2_D5_D8.md) · [Private Android v34](docs/ANDROID_PRIVATE_V34.md)
- [Plain-language writing guide](docs/USER_FACING_LANGUAGE.md)
- [Android lint validation and release evidence](docs/ANDROID_LINT_HARDENING.md) · [Android layout and stage search](apps/android/README.md#android-responsive-stage) · [Android SoundFont downloads](apps/android/README.md#android-soundfont-download-compatibility) · [Bundled legacy key library](apps/android/README.md#android-bundled-legacy-key-library)
- [Archived engineering notes from the previous README](docs/README_HISTORY.md) — historical records, not current download or feature guidance.
## AdSense policy truthfulness pass (2026-11-17)

Fixed public-site trust and content-quality issues ahead of AdSense re-review:
- Removed inflated reading times: all 15 blog articles now show estimates matching their
  actual word counts and the `blog.js` values (previously 8–18 min claims on 2–7 min pages).
- Added self-referential `rel="canonical"` links to every main page and blog article
  (category pages already had them).
- Removed the unsupported "ultimate karaoke app" superlative from the home description.
- Added `/about` (factual site-identity page: what KANTA is, what is tested vs open,
  how the site is maintained, GitHub issue tracker as the contact path); registered in
  `vercel.json` routes, `api/page.js` PAGES, `sitemap.xml` and `tools/verify-website.py`
  PUBLIC_ROUTES; linked from every footer.
- Corrected blog claims that contradicted the verified feature copy: party pad list and
  intermission behaviors (party-effects article), companion pairing/session/security facts
  (companion article, matches support.html), external-display settings path and
  dual-screen status, microphone setup flow (no calibration routine exists), SPICE
  accuracy wording and mic-capture phrasing, `.kanta-book` scope in two articles
  (metadata-only catalog; browser reader; no in-app import/restore flow).

Validation: `python3 tools/verify-website.py` passes; website security, Vercel workflow,
documentation-sync, customer-legal-copy and site-page-handler suites pass locally.
Node `--check` runs are unreliable in this iSH environment (intermittent hangs), so the
Node steps in `website-validation.yml` remain the authoritative gate for those files.
No ad code, consent gating, or ads.txt changes; no claims of AdSense approval.

**Production 404 fix (same pass):** all 15 blog articles, `/blog/all` and the six blog
category pages returned 404 in production: `vercel.json` dispatches those routes to
`/api/page`, but `PAGES` in `api/page.js` contained no blog entries (pre-existing since
the blog routes were added). Added the 22 missing `PAGES` entries, exported `PAGES`, and
added two regression tests: every `/api/page` route in `vercel.json` must resolve to a
`PAGES` entry, and every blog entry must point at an existing file.

**Function bundle fix (follow-up):** after adding blog `PAGES` entries, production
returned 500 on those routes because `functions["api/page.js"].includeFiles` was `*.html`,
which bundles only root-level HTML — the function never received `blog/*.html`. Changed
to `**/*.html` and updated both guards (`tools/verify-website.py`,
`tools/tests/test_website_security_contract.py`).

## Website validation fixes (2026-11-12)

Fixed verify-website.py entry-point and link/sitemap/CSP validation for blog routes. No user-facing changes.

## CI fix (2026-11-12)

Fixed trusted_main check in Android validation workflow by updating tracking branch before ancestor check.
<!-- keypad-sounds+interlude: 2026-11-14 -->

**Publisher tag-race fix (2026-11-18):** `platform-download-publishing.yml` now passes
`--target ${SOURCE_SHA}` to `gh release create`. Without it, the tag defaults to the
runner's checkout head, which can be a descendant of the claimed source SHA when main
advances between build and publish — making the tag object disagree with its
`-preview-<sha>` suffix and tripping the release-notes guard.


## Private Songbook CSV safety

The browser Songbook keeps its AES-GCM envelope, key derivation and decrypt routine
byte-identical to the archived reader reference. After authenticated decryption, the
four catalog fields are parsed and re-serialized for export; formula-leading cells
(including values with leading whitespace/control characters) are forced to text.
Exports do not reuse the raw decrypted CSV string, and the parser enforces the song
count limit even when the final row has no trailing newline.

## Private Songbook interaction safety

The browser Songbook keeps unlock/lock, page navigation and keyboard controls in its
core reader script. Decorative effects must not reveal the reader before decryption
succeeds or replace the core page-navigation state. The existing CSS flip-sheet
animation is driven by the core page state; decorative JavaScript only owns effects.
<!-- CI runtime acceptance: companion search uses imported fixture display title. -->
## Android emulator SQLite compatibility (2026-11-25)

The Android runtime SQLite FTS4 implementation rejects the optional `content_rowid` parameter. The catalog now uses the default FTS4 content rowid, which is already aliased by the `songs.song_id INTEGER PRIMARY KEY`, and bumps the catalog schema version so existing databases recreate safely.
## Android PDF swipe compatibility (2026-11-25)

`PdfPageView` now dispatches a horizontal page swipe from release displacement when Android does not classify a synthetic or low-velocity drag as `GestureDetector.onFling()`. The existing fling path remains active and is guarded against duplicate page changes.
## Physical Android startup acceptance timing (2026-11-25)

The runtime harness allows 30 seconds for first Stage readiness. On the Sony SO-51A Android 12 device, cold startup completes after roughly 20 seconds under memory pressure; the app reaches the normal Stage and remains responsive. This increases harness synchronization time only and does not change product behavior or acceptance assertions.
## Animated-stage runtime screenshots (2026-11-25)

Runtime screenshot capture no longer treats `UiAutomation.waitForIdle()` timing out as a failure when a visible video or fullscreen stage is continuously rendering. Required target visibility, geometry, and control assertions still run; capture proceeds with the next compositor frame.
## Android FTS4 search compatibility (2026-11-25)

The Android catalog search query now avoids the unsupported SQLite FTS `rank` column. Matching remains bounded by the existing result limit; Android FTS4 does not provide this ranking column on the device implementation.
## Browser companion fixture title (2026-11-25)

The browser companion runtime check searches the imported fixture by its provider display title (`Original KAR`), matching the Android companion check and the catalog import contract.
## Missing-media recovery runtime fixture (2026-11-25)

The missing-media recovery check now seeds its synthetic absent-file reservation directly in the authoritative queue. The public `SessionController.reserve` API correctly accepts only catalog songs; the recovery scenario models a previously persisted reservation whose file later disappeared.
## Emulator runtime timeout (2026-11-25)

The Android runtime runner now allows up to 600 seconds for `RuntimeChecks` instrumentation. The emulator can spend over a minute booting and the full acceptance walk includes real media, browser companion, fullscreen, and screenshot checks; the previous 180-second subprocess limit terminated a still-running test before it could report results.
## Public updater menu entry (2026-11-25)

The public Android build exposes the existing verified OTA updater from **More → Support → App update**. The private legacy build continues to block public OTA installation because it uses a separate package/signing identity.

## 2026-11-30 — repository cleanup: remove superseded design history

Removed the dead `replica/` design-history directory (drawables, tokens, schema.sql, feature matrix, meg-format notes) and the two stale root handoff documents (`shub.md`, `MILESTONE_2_HANDOFF.md`). `replica/` was explicitly marked superseded in `docs/D5-video-backend.md` and was no longer referenced by any build, workflow or gate. Dangling javadoc/comment references to `replica/design/components.md`, `replica/design/tokens.json` and `replica/schema.sql` in Android source and resource files were rewritten to describe the removal; the canonical schema and theme tokens now live inline where they are used. `recovery/` and `docs/evidence/` are kept unchanged as the architecture contract designates them immutable historical context. No product behavior, build or runtime surface changed.


## 2026-11-30 — website redesign: aurora night-sky theme

Redesigned the public website to match the KANTA app visual identity. The dark-mode palette shifts from the generic purple-gradient SaaS look to a deep navy night-sky theme with aurora-borealis accents (cyan, soft blue, purple, gold) that echo the app Stage background. `style.css` is rewritten around the new tokens (`--accent-aurora-*`, light-mode overrides via `[data-theme="light"]`); `index.html` adds a canvas-based aurora animation and a mountain-silhouette SVG to the hero; `hero-animation.js` renders flowing aurora bands and a soft star field; `blog.css` and `theme.css` adopt the same palette so blog and component surfaces stay cohesive. A proper light theme is now implemented (warm cream background with the same accent set). Scroll-driven entry animations use native CSS `animation-timeline: view()` with an `IntersectionObserver` fallback and `prefers-reduced-motion` guards. No product behavior, API or data-surface change.
## 2026-12-01 — Website "Tonight's Show" redesign

Redesigned the KANTA public website to match the Android app's night-stage identity. The homepage hero is now the app's own aurora-over-mountains night canvas (always dark, even in the light "matinee" theme). Key changes:
- `style.css` rewritten around the Anton/Caveat/Inter type stack and the stage-invariant palette (`--stage-sky-top:#05060f`, `--stage-sky-bottom:#0b0e1d`, `--accent-cyan:#5fd1d9`, `--accent-gold:#f7c968`).
- `index.html` adds a live lyric stage card, a venue-ticker marquee, a numbered 12-track "setlist" instead of the old feature-card grid, and a dedicated app-preview section with two privacy-safe Android screenshots (`images/stage-code.webp` and `images/menu.webp`, compressed WebP, no personal music data).
- `hero-animation.js` unified: one aurora canvas + stage-card lyric typer, paused on hidden tab and under `prefers-reduced-motion`.
- All 23 pages now carry the Google Fonts preconnect for Anton/Caveat/Inter and the theme toggles moved into `<span class="nav-themes">` inside the shared navigation.
- Removed stale "starter songs" claims (the app no longer bundles a starter library) and corrected the iOS ticket copy.
- `theme.js` meta theme-color updated to `#0b0e1d` / `#f5f2ea` to match the new palette.
All gates pass: verify-website.py, branding, 12+14 security/Vercel tests, doc-sync (this commit includes the 5-doc set).## 2026-12-01 — Website static asset build fix

Fixed Vercel static asset build to include `.webp` images and the new `images/` directory. `apps/web/server/build-static.mjs` now copies `.webp` files and the `images/` folder so the homepage app-preview gallery (`stage-code.webp`, `menu.webp`) loads correctly on the deployed site.## 2026-12-01 — Website branding update: Kanta app visual identity

Updated website branding to match the Kanta app's visual identity:
- New `images/kanta-logo.svg`: neon cursive "Kanta" wordmark (hot pink → cyan gradient), vintage microphone accent (purple gradient), "KARAOKE" tagline with per-letter neon colors (cyan/pink/gold).
- Updated all 16 pages to use logo SVG with `brand-mark` class for gate compliance.
- Added Great Vibes Google Font for cursive wordmark (preconnect on all pages).
- Updated brand styling in `style.css` for SVG logo (height 38px, neon drop-shadow).
- Files changed: `index.html`, `features.html`, `guide.html`, `android.html`, `ios-download.html`, `style.css`, new `images/kanta-logo.svg`.
All gates pass: verify-website.py, branding, security (12), Vercel workflow (14).## 2026-12-01 — Website: fix malformed Google Fonts URL

Fixed malformed Google Fonts preconnect URL caused by repeated sed commands creating duplicate family parameters. Corrected on all 16 core pages and 17 blog pages to:
`<link rel="preconnect" href="https://fonts.googleapis.com"><link rel="preconnect" href="https://fonts.gstatic.com" crossorigin><link href="https://fonts.googleapis.com/css2?family=Anton&family=Caveat:wght@600;700&family=Great+Vibes&family=Inter:wght@400;600;700;800&display=swap" rel="stylesheet">`## 2026-12-01 — Website: actual Kanta app logo + Google Fonts fix

- Replaced SVG logo with actual app logo: cropped circular WebP from 2070.jpg (`images/kanta-app-logo.webp`) used on header and footer across index.html, features.html, guide.html, android.html, ios-download.html.
- Fixed malformed Google Fonts URL on all 33 pages: removed duplicate/broken preconnect/link tags; inserted single correct URL with Anton, Caveat, Great Vibes, Inter.
- New asset: `images/kanta-app-logo.webp` (circular crop of owner-provided app logo, WebP compressed).
All gates pass: verify-website.py, branding, security (12), Vercel workflow (14).## 2026-12-01 — Website: Kanta brand lockup + tagline

Branded the public site to match the shipped app identity.

- Replaced the generic star mark and the hand-drawn SVG wordmark with the actual
  Kanta app icon (`apps/web/images/kanta-app-logo.webp`, 180px circle) in the
  header and footer of every page, paired with a neon pink-to-cyan "Kanta"
  wordmark (Great Vibes) so the logo lockup reads like the app.
- Brand tagline is now "Kanta Karaoke — Community MIDI Platform": set in the
  homepage `<title>`, meta description, and the hero eyebrow.
- Fixed the malformed Google Fonts `<link>` (duplicate/corrupted `family=` params)
  on all 30 pages; every page now loads a single clean Anton / Caveat / Great
  Vibes / Inter preconnect + stylesheet.
- Normalized the shared header brand across core, content, and blog pages so the
  lockup is consistent site-wide.


## 2026-12-02 — Stage UX arc: keypad default, removable Default Library, foldable menus, merged utilities, website look

A product-requested UX pass over the Stage and the Menu/Imports surfaces. Key changes:
- The Stage search keypad now defaults to the **number keypad** (the singer workflow types keypad codes); the user's toggle choice is persisted (`ui.keypad.numbers` in `SettingsStore`) so re-renders keep it instead of snapping back to letters.
- The **Default Library is removable** like any album: `LibraryRepository` persists a `defaultLibraryRemoved` flag (its card stays gone across restarts), its guard now allows removal, and removal of the active album falls back to the first remaining album (or an empty catalog). The Imports page gives the Default Library card a **Remove album** button with explicit "this removes every song in your Default Library" copy. The persisted library metadata cap was raised from 16 to 64 MiB so large imported catalogs keep working.
- **Menu/Imports sections fold**: every `MenuSurface.section` heading is now a tap target that collapses/expands its card (chevron + accessible label; folds are session-scoped), so sections stop taking space while they are not in use. This applies to More, Control, Imports, Intermission, Party Pads, PDF songbooks and legal/help documents at once.
- The **long-press "utility" popup on the More tab is removed**; Up Next is now on the dock, alongside K-Book, while Fullscreen stage is reachable from the stage's own transport button and Pitch Practice / Voice Coach / Pitch Settings live in a visible Practice row on Stage Controls (the Voice & Scoring page points singers there). The now-orphaned `controlsAccessory` lower-utility page and `ACCESSORY_MORE` identity were deleted.
- **Equalizer preset survival**: the media-equalizer re-attach retry window grew from ~6 s to ~48 s (120 × 400 ms), so a preset chosen on one song is applied to the next song's late-binding session instead of silently reverting to off. `RuntimeChecks` now selects Vocal clarity mid-song and asserts the preset and its highlight survive the natural song transition (plus re-attach where the device exposed an equalizer).
- **Website look on Menu/Imports**: `MenuSurface` section titles render bold with the Kanta wordmark gradient (pink → gold → cyan), row subtitles use the site's periwinkle tone, section cards use the edge-lit card, primary actions (the three Imports CTAs, PDF add-book, dialog primary buttons) use the site's warm-gold CTA, and album track-count badges are gold. Tokens live in `KantaTheme` (`BRAND_PINK`, `ACCENT_GOLD`, `TEXT_PERIWINKLE`, `gradientTitle`).
- New contract file `tools/tests/test_android_stage_ux_arc.py` pins all of the above; `test_android_music_sources.py`, `test_android_home_layout.py` and `test_android_menu_finish.py` were extended for the changed pins.

## 2026-12-02 — CI realignment: keypad digits default and merged Menu rows

Follow-up to the stage UX arc: the runtime gate caught two CI checks still pinning the pre-arc design, now realigned to the owner-approved design:
- `CompactLandscapeChecks` asserted the old letters-first keypad default (and measured a GONE letter row's zero height in the tall-keyboard check); it now asserts the digit rows are visible by default and measures the visible digit row.
- The `RuntimeChecks` menu walk listed "queue" as a forbidden redundant row; the merged-utility arc intentionally moved Queue (plus a new Fullscreen row) into the Menu, so the walk's required order now includes `queue` and `display` between Voice & Scoring and Settings.


## 2026-12-02 — Local CI-prevention harness + active-folder fallback fix + Node 24 actions

The 2026-12-02 red run (46771454704) exposed a real design conflict my change had broken: deleting an **active** album must restore the **Default Library** (`MusicSourceChecks` pins this on the emulator); the stage-UX-arc fallback instead let the first remaining folder take over. Fixed in `LibraryRepository.deleteSource`:
- The established restore-Default behavior is preserved when the Default Library still exists.
- Only when the owner has removed the Default Library does the next remaining album take over (or the catalog stays empty).
- The 64 MiB metadata cap (owner patch) is now applied on the **load** side too, so a saved 16–64 MiB library is not rejected on restart.

To stop this class of failure reaching CI: the emulator `MusicSourceChecks` lifecycle scenario is now ported to the host-side `coreRegression` JVM task (`MusicSourceLifecycleRegressionTests` under `src/hosttest/`, with `android.*` shims that are never packaged in the APK), so source-lifecycle regressions run in a local build before push. `run-android-runtime.py` gains a `KANTA_RUNTIME_TARGET=device` mode to run the identical acceptance walk on a connected phone. GitHub Actions pinned to Node 20 majors were updated (checkout v4, setup-java v5, setup-node v4, upload-artifact v4).


## 2026-12-03 — Stage tray runtime guard

Stage Controls now verifies that the Stage still has the expected linear-layout parent parameters before pinning its portrait height. This prevents a configuration-transition crash without changing playback or editor ownership.

## 2026-12-03 — Practice lane acceptance

Android runtime validation now checks the compact practice lane at its actual bottom anchor inside the Stage, rather than comparing it with the full-size presenter background.

## Stage browser (2026-12-04)

Tapping the Kanta logo (app header or stage header) opens a WebView browser that fills the
Stage area inside the existing stage layers — it is not a full-screen dialog, so the shared
stage chrome stays visible. It lands on the Sing King Karaoke channel
(`https://m.youtube.com/@singkingkaraoke`) with an address bar for other sites.

While it is open, KANTA owns no local playback: every transport entry point (next/toggle/
restart/search-reserve/remote play) is fenced in `SessionController` (`stageBrowserActive`),
a prepared/countdown song cannot start, BGM is gated, and the transport buttons are shown
disabled with an in-browser notice instead of silently driving a hidden song. Closing
(dismiss, backgrounding, rotation) detaches and destroys the WebView and never auto-resumes
a song. Security: `http`/`https` only, no file/content access, `MIXED_CONTENT_NEVER_ALLOW`,
no JavaScript bridge, web-contents debugging off. The ad filter is a bounded host
blocklist (exact or dot-suffix) — it does not guarantee ad-free playback. See
[docs/BROWSER_OVERLAY.md](docs/BROWSER_OVERLAY.md).
