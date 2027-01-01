## 2027-01-02 — Fullscreen lyrics inset fires on first layout (no rotation needed)

`OnLayoutChangeListener` on `fullscreenTransport` registered **before** `overlayFrame.addView()`. Fallback `post()` ensures inset set even if pre-measured. Bottom inset = `transport.getMeasuredHeight() + dp(24)`. Fixes: lyrics invisible until rotation.

## 2026-12-30 — Fullscreen lyrics inset fixed; transport controls restored; chevron always `>`

Lyrics bottom inset now computed from `fullscreenTransport.getMeasuredHeight() + dp(24)` via `OnLayoutChangeListener`, fed to `StageSurface.setOverlayInsets`. Previously `stageFrame.getHeight()` (full screen) was used, pushing lyrics out of view. Transport row: `KantaTransportControls` at `Gravity.BOTTOM` with shuffle, previous/restart, play/pause, next, repeat; `refreshFullscreenControls()` syncs `setPlaying(session.isPlaying())`. Chevron remains `ic_chevron_right` (`>`) both sides — `kanta.fullscreen.chevron` exits, `kanta.stage.fullscreen.chevron` enters.

## 2026-12-30 — Fullscreen transport controls restored; chevron always `>`

Added `fullscreenTransport` (`KantaTransportControls`) to the fullscreen overlay at `Gravity.BOTTOM` with shuffle, previous/restart, play/pause, next, repeat. Listeners forward to `SessionController` (`restartCurrent`, `toggle`, `next`) and pulse the HUD. `refreshFullscreenControls()` syncs `setPlaying(session.isPlaying())`. The chevron remains `ic_chevron_right` (`>`) on both sides — `kanta.fullscreen.chevron` exits, `kanta.stage.fullscreen.chevron` enters.

## 2026-12-30 — Reconstructing the fullscreen toggle

The fullscreen is a clean stage surface. In `fullscreen()`, the `sidePanel`
construction block and `applyFullscreenDockOrientation` are removed. The
chevron is a bare `ImageView` with tag `kanta.fullscreen.chevron` that calls
`closeFullscreen()` on click. In the Stage landscape layout, a matching
`stageFullscreenChevron` (tag `kanta.stage.fullscreen.chevron`) is added to
the `stageLayers` at `Gravity.END | Gravity.CENTER_VERTICAL` and calls
`fullscreen()` on click.

## 2026-12-29 — Reconstructing the fullscreen dock

Build the fullscreen root as a `LinearLayout` (`stageLayout`) with two
direct children: the stage frame first and the utility pane second. The
pane is the existing `kanta.fullscreen.side-panel` column (search row,
transport row, `InlineKeyboard`). `applyFullscreenDockOrientation(boolean
landscape)` sets: root orientation HORIZONTAL/VERTICAL; stage frame
`LinearLayout.LayoutParams(landscape ? 0 : -1, landscape ? -1 : 0, 1f)`;
dock `(landscape ? dp(360) : -1, landscape ? -1 : -2)`; keypad
`(-1, landscape ? 0 : -2, landscape ? 1f : 0f)`; chevron (bare
`ic_chevron_right`, no chrome) gravity `END|CENTER_VERTICAL` / `END|BOTTOM`.
Call it after `fullscreenHud.setPanelOpen(true)` and from
`onConfigurationChanged` whenever the dialog is showing. The chevron click
toggles `fullscreenHud.togglePanel()`. On dismiss null the four dock fields
and restore orientation with `applyRequestedOrientation()` — never call
`setRequestedOrientation` for landscape inside `fullscreen()`.

## 2026-12-29 — Reconstructing the white songbook page

White canvas rectangle (612x792) as the page's only fill. Header: 104x48
wordmark XObject at (36, 720); album title F2 15 navy at x=154, y=752; meta
"N songs - <Month d, yyyy>" F1 8.5 grey at y=735; brand-blue 1.2pt rule at
y=716 from x=36 to 576. Body: three columns 173pt wide, 183pt apart
(starting x=36); 17pt rows from y=702 down, 37 per column; column c holds
songs starting at `from + c*rowsPerColumn` with
`rowsPerColumn = (count + 2) / 3`. Per row: title F1 8 navy at colX+4
(fit 76pt), code F2 8 bold navy right-aligned to colX+118, singer F1 6.6
grey at colX+122 (fit 48pt); a hairline under the row spans colX..colX+173.
Vertical gutter rules at x=214 and x=397 span the body. Footer: rule at
y=48, "KANTA Songbook" F2 8 brand blue at (36, 34), "Page N of M" F1 8 grey
right-aligned to 576.

## 2026-12-24 — Fullscreen chevron pane mirrors the Home landscape utility pane

Reconstructing the fullscreen right-edge pane (`kanta.fullscreen.side-panel`): a
flat `FrameLayout` with `KantaTheme.BG_MAIN`, 360dp wide, right-aligned, full
height (no rounded card, no scroll). Inside is a vertical column: search row
(icon-only controls toggle `kanta.fullscreen.search.toggle`, an `EditText` bound to
`homeEntry`, a pill with the 123/ABC mode label, and the icon-only fullscreen
toggle `kanta.fullscreen.search.fullscreen`), a transport row (Play/Next/Reserve/
Stop), and `ph.kanta.reborn.ui.components.InlineKeyboard` in numbers mode with
`LinearLayout.LayoutParams(-1, 0, 1f)` so it fills the rest of the height. Key
digits append to `homeEntry` (`searchInput` mirrors it); `✓` calls
`submitHomeEntry`; KEY/TEM call `session.controls(...)`. The bottom navigation
(`navigationTabs`) is `GONE` while fullscreen is open and restored to `VISIBLE` in
the dialog's dismiss listener.

## 2026-12-24 — Stage inline audio control panel

Reconstructing the Stage tab: the control button in the search row (tag
`kanta.stage.controls`, drawn from `kanta_stage_action_controls`) toggles
`homeScreen.setAudioControlsOpen(...)` via `MainActivity.onControls`. The
panel is `KantaAudioPanel` (Kotlin, `ui/components/`), added to `HomeScreen`
with weight 1 after the inline keyboard; while open, `actionScroll` (transport),
the keyboard, and the queue card are GONE and the panel card is VISIBLE. Its
rows: 2x4 party-pad grid (slots 0-7, titles from `PartySounds.TITLES`),
mic/monitor/scoring toggles with trailing 7dp red dots, two labeled sliders
(`controls_intermission_volume` / `controls_monitor_gain`), and the
pitch practice / voice coach / pitch settings action row. Refresh is
`MainActivity.refreshAudioPanelState()` from the tick; actions route through
`HomeScreen.Listener` (`onAudioPad` ... `onAudioPitchSettings`). The class
root is a fill-viewport `ScrollView` (no orientation branch — identical
rendering in portrait and landscape), carries the programmatic-view
`ViewConstructor` suppress, and sets `musicSlider`/`monitorSlider` from a
`firstSliderAssigned` flag.

## 2026-12-24 — Fullscreen chevron tap wiring

Reconstructing the fullscreen landscape HUD: the right-edge chevron is a bare
`ImageView` (24dp `ic_chevron_right`, CENTER_INSIDE, 56dp target, tag
`kanta.fullscreen.chevron`) whose `setOnClickListener` (set at the
`MainActivity` construction site, right after the `FullscreenHud` instance is
created) calls `fullscreenHud.togglePanel()`. Without that listener the chevron
is visible but inert — a regression that reached v1188.

## 2026-12-24 — Branded songbook PDF

The generated songbook (`core/SongbookPdf.java`) is now a KANTA-branded document rather
than a plain listing: navy `#080E1A` full-bleed page, header panel with the wordmark,
cyan `#5FD1D9` album title, muted meta line, cyan header rule, one `#232A45` 0.5pt
hairline under every entry, subtle `#0E1526` alternating row shading, and a footer with
a hairline, the KANTA mark and `Page N of M`. Page 1 is a hero (200pt wordmark, 20pt
title, date in the band, 25 rows); following pages run a compact 100pt mark beside the
title and 32 rows. Code stays bold cyan, title `#F2F4FF`, singer `#AAB2D5`, measured
against the Helvetica advance table so long values truncate instead of overflowing.

To rebuild the logo exactly: crop `drawable-land-nodpi/kanta_splash_image.webp` at
(110, 380)-(1370, 962), resize to 512x236 with LANCZOS, screen-blend it over `#0E1526`
(`1-(1-bg)*(1-src)`), feather the outer 16% (vertical) / 10% (horizontal) edges to plain
`#0E1526`, save as JPEG quality 98 / subsampling 0 into
`apps/android/design/kanta_songbook_logo.jpg`, then base64-chunk those bytes into
`core/SongbookLogo.java` (the writer has no Context, so the image cannot come from
resources at runtime). The PDF embeds it as a `/DCTDecode` XObject in object 5 and
paints it with `cm` + `/Im0 Do`; nothing is decoded on device. Text stays on unembedded
base-14 Helvetica with `/Encoding /WinAnsiEncoding` (Latin-1 only) and the writer stays
byte-exact: every xref offset is the byte position of its `N 0 obj`, and each `/Length`
matches the real gap to `endstream` (`SongbookPdfRegressionTests` parses both).
`MainActivity`, `pdf/PdfSongbookStore.java`, `pdf/PdfSongbooks.java` and the web
songbook are unchanged.

## 2026-12-24 — Fullscreen HUD auto-dim + side panel

Fullscreen landscape karaoke carries its controls in a right-edge side panel
(song-code keypad + full Stage Controls, `kanta.fullscreen.side-panel`) opened
by a chevron handle, and the rest of the HUD (close row, timer pill,
adjustment readout, time, transport) auto-fades 3.5 s after the last
interaction while a song is actively playing — leaving only the top song badge
and the bottom up-next ticker. Tapping the stage reveals the HUD; the panel
closes via the chevron, its close button, tapping outside, or Back (panel
first, then fullscreen). State lives in `FullscreenHud` (activity tick + user
events, session as the playback-state source); hidden views go INVISIBLE so
the stage overlay insets and pill positions never reflow. See
apps/android/README.md for the full mapping.
## 2026-12-23 — Minimalist menu and editor pass

Owner-directed scope consolidation (Liquid Glass tokens untouched). Menu is
six rows; Party Pads is reached via Intermission → Music panel
(`kanta.intermission.pads`). The Interlude editor is five panels — Message
(message text, quick chips, image/video scale+placement, message style, theme
presets; the pinned media slots ride on this panel), Music (intermission
track, effects, BGM/chime, auto-start timer, Party Pads row), Motion,
Overlays, Lyrics — see apps/android/README.md for the full mapping. Up Next
chips are data-driven (hidden until the library matches) and sung songs show
a Sang pill. Dead code removed: the Sing/Performance/Experience group pages,
the legacy `loop()` body, `intermissionEditors()`, `KantaPitchTempoScreen`,
and HomeScreen's unused card builders.

## 2026-12-19 — KTV ping-pong lyrics (Gemini look, additive port)

**Problem:** the owner wanted the classic KTV dual-state look (white fill,
black outline → navy sweep) on the default bottom/pingpong alignments instead
of the flat shadow look, without losing the Classic pill, center/left looks,
duet, title card, countdown or the standby interlude.

**Fix:** the Gemini patch (base `3358ffc`) was ported additively onto main
(7146050+, which had since gained the classic pill, title cards, live font
push and the DrawAllocation gate):
- `StageLyricLayout` gained `SlotStyle` + `drawStroked` + `drawClippedHighlight`
  (vector outline pass under fill; round join/cap; clipped band for completed
  rows; mid-glyph wipe with RTL and wrap support). `Classic` and the legacy
  `draw` are unchanged.
- `LyricStage`/`StageView` route `bottom`/`pingpong` (and not interlude)
  through the stroked pair with cached slot palettes (no per-frame allocation),
  percentage side margins and a lower-third bottom pad. The fixed-row
  reference height (2.4× + 16dp/18dp) and all other alignment paths are
  bit-for-bit unchanged (pinned).
- `MiniStagePreview` mirrors the staggered pair in the editor preview.
- `SettingsStore.getLyricUpcomingOpacity()` default 0.8 → 1.0.
- `KantaFullscreenStage` intentionally skipped (never instantiated; the patch
  marked it optional).

## 2026-12-19 — InterludeEditorWorkspace panel switch bug

**Problem:** `setPanel()` built new panel content into `interludePanelDynamic` without clearing. All tabs stacked.

**Fix:** `setPanel()` calls `interludePanelDynamic.removeAllViews()` before `buildPanel()`.

## 2026-12-21 — Stage Visuals: addControls takes the tab constant (retracts 7c9411e)

`KantaVisualsScreen.build` calls `listener.addControls(selectedTab, content)`
with the tab constant directly; the 7c9411e form (`tabIndices[selectedTab]`,
indexing the 2-element caller subset with a tab constant) crashed every
non-background tab with `ArrayIndexOutOfBoundsException`. Negation-proofed by
`tools/tests/test_visuals_tab_controls_contract.py`.

## TinySoundFont E0–E15 re-pin — `40cb7de` (2026-12-16)

> **Note:** InterludeEditorWorkspace now uses LinearLayout root with layout_weight=1 NestedScrollView.

> **Note:** InterludeEditorWorkspace now uses LinearLayout root with layout_weight=1 NestedScrollView.

## 2026-12-18 — Interlude editor layout fix; title card width clamp; countdown stickers replaced; interlude editor refactor

Owner batch (device screenshots + owner direction):

### 0. Interlude editor layout fix
**Problem:** the `CoordinatorLayout` root required `app:layout_behavior` on the
`NestedScrollView` which was missing, causing the intermission page content to
not render at all.
**Fix:** switched to a simple `LinearLayout` root with pinned upper section +
`layout_weight=1` `NestedScrollView`. This avoids the layout_behavior issue
entirely and is more reliable.

### 1. Title card width clamp
**Problem:** long song titles ran past the left/right stage edges in portrait/
embedded mode — the title card used a fixed `min(w, areaH)/8` font with no
horizontal fit.
**Fix:** both `StageView.drawTitleCard` and `LyricStage.drawTitleCard` now
measure `titlePaint.measureText(title)` against `width * 0.88f` and scale the
base `titleSize` down (`titleSize * cap / measured`). Derived singer size,
gap, and rule metrics follow automatically. No new paints or allocations.

### 2. Countdown stickers — all six match
**Problem:** `countdown_s5.png` was a different art style from s1–s4 and GO.
**Fix:** replaced all six drawable-nodpi stickers with the same pink-haired
mascot art at 2048×2048 (was 768×768). `CountdownStage.ART_FOR_SECOND` order
unchanged; `test_android_countdown_stickers.py` updated to expect 2048 px.

### 3. Interlude editor refactor (compact header, pinned rail, per-tab scroll)
**Problem:** the editor used a single outer `NestedScrollView`; the header,
preview, and category grid all scrolled together. Switching tabs reset scroll
position. The header was a separate row above everything, wasting vertical
space. Media slot Remove buttons appeared/disappeared via `setVisibility`.
**Refactor:**
- **Layout** (`view_interlude_editor_redesigned.xml`): `LinearLayout` root;
  pinned upper `LinearLayout` (compact header → 16:9 preview → 2×4 grid);
  `NestedScrollView` below with `layout_weight=1`, `clipToPadding=false`
  and dynamic bottom padding (`max(ime, nav, system) + 72dp + 12dp`).
- **Workspace** (`InterludeEditorWorkspace` extends `LinearLayout`):
  - Compact header: back `ImageButton` + "Interlude editor" on one line.
  - Pinned upper: preview + 8 category chips never scroll.
  - Per-tab scroll: `Map<String,Integer> panelScrollY` stores each tab's
    `scrollY`; `setPanel()` saves outgoing, restores incoming.
  - Media slots: permanent Replace/Remove buttons (no visibility toggles).
  - Contract tags preserved: `kanta.interlude.preview.pinned`,
    `kanta.interlude.panel.rail` (on first chip's parent row — NOT a dummy),
    `kanta.interlude.panel.scroll`, media action tags.
- **MainActivity**: `interludeEditorWorkspace()` constructs workspace;
  `onPanelSelected` → `interludeWorkspace.setPanel(panel, true)` instead of
  full `render()`; `intermissionSelectedTab` updated for preview; back via
  `Listener.onBack()`.

**Verification:** `test_menu_ui_redesigns.py::TestInterludeEditorRedesignTests`
(6 checks), `test_android_interlude_pinned_workspace.py` (5 checks),
`test_android_countdown_stickers.py` (6 checks), all pass.

## 2026-12-18 — Grand title card, interlude intro, countdown cut (owner batch)

Owner request (device screenshots 2026-12-18): the pre-song sequence was wrong —
the interlude image appeared inconsistently and then the countdown started with
nothing on stage. The requested sequence: every song first shows its title and
singer (grand, centred) for ~3 s, then the interlude image while waiting for the
lyrics in the MIDI, then the countdown ~5 s before the first sung line — with
the interlude gone by the time the count runs.

- **Title card.** New window in `SessionController` (`titleCardStartReal` /
  `titleCardEndReal`), set in `started()` from the first-cue position and the
  countdown length (3 s, truncated by the countdown start). Rendered by both
  stage surfaces (embedded `LyricStage`, fullscreen `StageView`): centred title
  with a glow, a decorative rule + diamond, and an uppercase letter-spaced singer
  (reserved singer, artist fallback) with a 400 ms ease-in and a slow pulse.
  Allocation-free draw path (dedicated paints; the uppercase string is cached in
  the setter / 100 ms refresh).
- **Interlude intro.** The #244 gate (interlude hidden for the whole playback)
  was replaced by windows: during playback before the first cue the interlude is
  suppressed only by the title card, and hard-cut at the countdown start
  (`interludeCutReal`). It therefore shows exactly between the title card and the
  countdown. Cueless songs are untouched.
- **Countdown default 5 s.** The count was already cue-anchored (MelodyStartPlan);
  the default length moved 4 → 5 to match the spec.
- **Classic portrait gap.** Screenshot: in the embedded portrait main stage the
  classic pair spanned the full width and the top row wrapped onto the opposite
  edge (landscape was fine because the `font * 20` cap applied there). Fix in both
  renderers: cap the pair block at `min(0.9 * width, font * 20)` and shrink the
  font so both rows stay single-line.

New contract: `tools/tests/test_pre_song_sequence_and_title_card.py` (8 checks).

## 2026-12-18 — Stage modes, size slider, font persistence, classic color, interlude countdown

Owner batch (device screenshots 2026-12-17):

- **Portrait Fullscreen dropped.** `fullscreen()` now sets
  `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` before `show()` and the dismiss
  listener re-applies the stored lock (`applyRequestedOrientation()`), so the
  fullscreen button goes straight to landscape fullscreen. The Display
  orientation pills lose Portrait (Auto / Landscape only); a legacy stored
  `portrait` normalizes to `auto` in `SettingsStore.getDisplayOrientation()`.
- **Lyric size: default 60%, slider up to 200%.** The preset buttons
  (`LYRIC_SIZE_PRESETS`, `lyricSizePresetIndex`) are removed and replaced by a
  `SeekBar` (20%–200%, 5% steps) with a live label; every change calls
  `refreshVisualsPreview()` so the mini stage preview follows the drag.
  `SessionController.lyricSize` clamps to `20%..200%` and the stored default is
  `0.6`.
- **Font selection did not persist in the current view.** The font lives in
  `FontStore`, outside the `SessionController` publish snapshot, and the
  draw-path typeface diff only runs on redraw — an idle stage never redrew, so
  the new face never appeared until an unrelated style change. Fix:
  `noteLyricsFontChanged()` pushes `fontChanged()` to every live stage surface
  (`stagePresenter`, `fullscreenStage`, `externalStage`); `LyricStage` resets
  its applied-face memo and invalidates. This covers all Intermission panels
  because they share the same label/chip helpers.
- **Classic lyrics ignored the active color.** `Classic` gained an
  `unsungFill` (supplied by the renderers from the active lyric color); the
  classic draw uses it for unsung text, so the chosen color shows in classic
  mode too. The mini preview mirrors it (`style.activeColor`).
- **Classic pair too far apart in fullscreen landscape.** The pair block was
  the full stage width; it is now capped at `font * 20` px and centred, so
  the staggered rows sit inset from the edges on wide screens.
- **Interlude went blank of lyrics during the countdown.** During the
  pre-song vocal countdown the interlude faded, but the dim first lyric line
  did not appear because `current`/`lyrics` were only assigned in
  `started()` (after the countdown) and the slots were nulled while the
  interlude was visible. Fix: `prepare()` exposes `current` and `lyrics` once
  the file decodes (before the countdown), and both renderers keep the
  ping-pong slots during the countdown (`countdownActive`) so the dim bottom
  line renders alongside the interlude. The #244 gate still hides the
  interlude the moment audio plays.

New contract: `tools/tests/test_android_stage_modes_and_fonts.py` (7 checks).
Re-pins for the owner's spec change: the two size-preset tests and the classic
color pin.

## 2026-12-17 — Classic karaoke alignment

Owner request from a design pass: the stage lyrics should be able to render
in the classic karaoke style — staggered left/right rows, a real text outline
instead of the drop shadow, and a sweep that turns the sung part navy while
the upcoming text stays white.

What the look required, and where each piece lives:

- A stroke under the fill. `StaticLayout.draw` honors the layout paint's
  style, so `StageLyricLayout.paintClassic` draws the layout twice — STROKE
  (round join, width = outline-level ratio × text size) then FILL — and the
  existing sweep in `drawHighlight` now repaints through `paintSung`, so the
  swept region keeps the outline while changing to navy/white.
- Per-row alignment inside one fixed box: the new 8-arg `fit` takes separate
  top/bottom `Layout.Alignment` values (the legacy 7-arg form delegates with
  the same value for both rows), letting the sung row sit left and the next
  row right without a second layout.
- "Sung" state per slot: `setSungState` flags the rows whose cue index is
  behind the active cue; they render navy until the pair is replaced.
- Gating: both renderers enable the look only when the stored alignment is
  `classic` **and** the interlude is not on stage, so the standby message
  keeps its own design; the alignment pill group gains a fourth option
  (index 3) and the Mini Stage preview mirrors the pair with the same
  constants.

Validation: contract test `test_lyric_classic_mode.py` (6 checks,
negation-proofed — restoring the pre-change `StageLyricLayout` takes 3 of the
6 red), ktlint/detekt, Java + androidTest compilation, coreRegression, and
the full host suite (no new failures vs base).

## 2026-12-17 — Stage match actions icon-only; interlude no longer shown during playback

Device screenshot (v1.0.0.1124) reconstruction: (1) the pre-song interlude —
interlude artwork carrying the countdown "3" plus the "Get ready to sing…"
line — was still owning the stage with the song already playing (0:01/2:39)
and the lyrics loaded, because `interludeShownNow()` is true at every
position before the first sung cue; (2) the match-row actions above the stage
rendered mangled — the Play action was a TextView with a compound-drawable
play icon plus the text label "▶ PLAY", which wrapped to "PLA / Y" inside the
40dp pill (double play glyph), and the compound-drawable glyphs were not
centred.

Fixes at the owning boundaries: `SessionController.interludeShownNow()` now
returns false while the current song is actually playing (`playing == true`)
and carries timed lyrics, so every interlude gate (embedded
`StagePresenterImpl`, fullscreen/PiP `StageView`, `InterludeVideoHost`,
watermark selection) drops the interlude the moment audio starts and the
lyric stage shows the first preloaded (dim) line; cueless songs keep the
interlude, and the between-song wait (nothing playing) is unchanged.
`HomeScreen.addMatchAction` (label parameter removed) builds reserve/play/
playlist as icon-only `ImageView` pills — one `CENTER_INSIDE` glyph centred
in the same 40×36dp geometry, same tags, content descriptions, tints and
generation-fenced click dispatch.

Evidence: re-pinned contracts `test_android_stage_result_actions` (was red on
base `a28c076`, pinning the removed "+ RESERVE" label) and
`test_android_tsf_parity_midi_wiring::test_search_result_actions_use_uniform_
icon_bounds` (pinning the off-centre `setBounds(18dp)` approach);
`tools/tests` 592 passed / 2 pre-existing unrelated failures
(`test_android_music_sources`, `test_android_score_presets`);
`assembleDebug` + `ktlintCheck` + `detekt` BUILD SUCCESSFUL (all ABIs).
Device visual acceptance is separate.

## 2026-12-17 — MIDI pitch safety for extreme RPN/portamento data

The Android SoundFont wrapper now protects playback from portamento and extreme pitch-control sequences such as the `Later` opening. Root cause: the E7 engine's MIDI-spec portamento renders a lead channel that sets CC65=127 with a long CC5 glide time as a sustained sliding tone (the "howl") that the reference karaoke arrangement does not have; the file's RPN-0 pitch-bend range is actually a normal 2 semitones, so clamping pitch bend alone does not remove it. KANTA therefore treats E7 portamento as intentionally unsupported at the wrapper boundary — CC65 (portamento switch) and CC84 (one-shot) are dropped before reaching the engine — restoring the pre-E7 behaviour the SHUB song corpus was authored against, while ordinary notes and pitch bend are unchanged. The RPN-0 pitch-bend data-entry clamp (±24 semitones) and the `tsf_reset_channels()` call on seek replay are retained as secondary guards. The fix is a global decision at the safety boundary, not a song-name special case. A negation-proofed native regression (`portamento_neutral_checks`) fails on the unfixed engine (the note onset glides off-pitch) and passes with the fix; a spectrogram A/B against the reference karaoke track confirms the sweeping glide is replaced by discrete notes. Focused host wiring tests, native SoundFont regression, assembleDebug, lint, ktlint and detekt pass locally. Device A/B listening remains the final acceptance step.


## 2026-12-16 — SoundFont output headroom adjustment

The Android SoundFont wrapper now starts the synth at **-3 dB global gain** instead of -9 dB. This restores 6 dB of output level for the reported minimal/quiet instruments while retaining 3 dB of peak headroom; Android `AudioTrack` still owns the user volume control. The output limiter remains user-controlled and off by default. The submitted playback capture measured approximately -30 LUFS integrated with a -10.4 dBTP peak before this adjustment, confirming the issue was objectively under-level rather than only a timbre preference. Native SoundFont regression tests remain green; device listening is required to confirm punch and avoid clipping with the user's soundfont and songs.


## 2026-12-16 — Audio controls and queue interaction release follow-up

The Android follow-up adds persisted output controls and queue interaction polish. The new SoundFont output limiter is exposed through native C, JNI, playback-worker dispatch, and the SoundFonts page; it is **off by default** and only changes audio when the user enables it. Reverb pre-delay is exposed as a persisted 0–100 ms slider and is applied on the playback worker. Existing reverb/chorus controls remain compatible. Up Next search results now provide Reserve, Play, and Add to playlist actions; result scroll position is retained across session publishes/reservations, and action icons use fixed bounds for consistent sizing. Countdown presentation is lyric-aware: when timed lyrics exist, the large sticker does not cover them and the lyric-stage countdown dots remain available. Local validation: focused host wiring tests, `assembleDebug`, lint, ktlint, detekt, and the native SoundFont regression pass. Device UI/audio acceptance remains separate.


KANTA now vendors fork main at `40cb7de6f45c994732536254f7343a05071d818b` (tag `kanta-vendor-40cb7de`), moved from `ec03b9b` (42 commits: E16 vendor packaging, E1 A/B parity harness, E7 portamento, E9 retrigger/weighted stealing, E10 effect buses + Freeverb, E11 spec modulators, E12 GS Tone Modify/drum NRPNs, E13 output limiter, E14 zero-copy APIs, E15 ARM render perf, and the fork CI policy that demotes x86 baseline checks to informational while ARM64/ARMv7 keep the hard baseline gate). `tsf.h` and `HARDENING.md` are byte-identical to that fork revision (LF); `PROVENANCE.json` records the revision and SHA-256 of every vendored file; `LICENSE`, `tsf_playback.h` and `stb_vorbis.c` are unchanged. No app code changed for the pin: none of the new engine APIs are called (`tsf_set_limiter` stays off, `tsf_set_reverb_predelay` unused), the mapped-lazy entry points (`tsf_load_lazy_mapped`, `tsf_prefetch_preset`, `tsf_set_lazy_cache_limit`, `tsf_find_smpl`) are unchanged in the new header, and the E8 SF2/FluidSynth level-curve default is untouched. The only non-vendor change in this batch is the SoundFonts-page engine highlight banner swap to the new `kanta_soundfont_engine_highlight.jpg` artwork (2688×1512, same dimensions, `FIT_CENTER` card unchanged). Evidence: native `soundfont-test.c` exit 0 under `-Wall -Wextra -Werror`, `tools/tests` 497 OK, ktlint/detekt/assembleDebug/lint, doc-sync against the merge base. Device listening (E7/E9/E11 behaviour, E10 wet path with effects on) is separate and outstanding.

## TinySoundFont E8 app wiring — merged pin `ec03b9b` (2026-12-15)

KANTA now vendors fork main at `ec03b9bff848ba84114d334cb1f16eec03611aee` (tag `kanta-vendor-ec03b9b`). `tsf.h` and `HARDENING.md` are byte-identical to that fork revision; `PROVENANCE.json` records the revision and hashes. The app deliberately keeps the engine default (`tsf_set_compat` is not called): SF2/FluidSynth velocity attenuation, additive CC7/CC11 attenuation, and 0.4 initial-attenuation scaling. This changes default render levels from the previous cubed CC curve. Existing CC7/CC11 events already travel through `kanta_sf_midi` → `tsf_channel_midi_control`; no special-case routing or UI setting is needed. `TSF_COMPAT_CLASSIC_CURVES` remains available in the engine for clients with legacy-calibrated mixes but is not selected by KANTA. The native regression asserts each controller independently at half scale, additivity, and the compatibility flag behavior. This is host/native evidence only; device listening is separate.

## TinySoundFont vendor re-pin to `a172c54` (2026-12-14)

The vendored engine moved from `992b46b` to `a172c54` (tag
`kanta-vendor-a172c54`, fork branch `engine-parity`). The re-pin is a
straight byte-for-byte copy of the fork's `tsf.h` and `HARDENING.md` (LF line
endings), so `localDelta` stays "None". `PROVENANCE.json` records the new
`revision` (`a172c54…`) and the new `tsf.h`/`HARDENING.md` SHA-256; the
`LICENSE`/`tsf_playback.h`/`stb_vorbis.c` hashes are unchanged. The revision
covers E2/E3/E5 on top of the mapped-memory lazy loader (`992b46b` is an
ancestor, so lazy loading is preserved). Two app-side wiring changes ride the
pin: program change (`0xC0`) routes to `tsf_channel_program_change` (mode-aware,
fixes the GS CC0/CC32 bank-select fallback) and `kanta_sf_prefetch_program`
resolves via `tsf_resolve_preset`. See ARCHITECTURE.md ("Mode-aware bank
select and program change") and TESTING.md for the design and coverage.

## Channel-pressure parse desync — the real v1100-v1104 freeze (2026-12-14)

Field reports KANTA-74b5b505 / KANTA-9d2f38c6 (SO-51A, v1100-v1104):
"O Holy Night" (and "Later") stuck the stage on loading forever — no error
event, no crash, other songs playing fine in the same session. The two
earlier humanizer fixes (swell cap, binary tempo lookup) were real bugs but
not this mechanism; the true root cause is a parser byte-count regression
from the 2026-12-12 TSF-parity commit 7e6be01.

**The bug.** Standard SMF gives `0xDx` channel pressure exactly ONE data
byte (as `0xCx` program change). Commit 7e6be01 changed the channel-voice
data count from `(status & 0xe0) == 0xc0 ? 1 : 2` to
`(status & 0xf0) == 0xc0 ? 1 : 2` on the (incorrect) premise that 0xDx is a
two-data-byte "portamento/glissando note-on" feeding a new engine route.
There is no such status in the MIDI spec — glissando is CC64/CC65 +
note-on — and the engine's `tsf_note_on_glissando` takes the same
(preset, key, vel) as a plain note-on. So every 0xDx event in a standard
MIDI file consumed one extra byte, desyncing the stream until a misread
byte > 127 threw `Invalid MIDI data` inside `MidiLyrics.decode`.

**Why it looked silent.** `decode` runs on the prepare thread in
`SessionController.prepare`; the outer catch set the stage message and
published but recorded **no diagnostic event** — so the report showed
up-next=1, playing=false, loaded=false, zero app events. Expressive
ballads are exactly the songs with channel pressure: of the 20 songs
extracted from the owner's SHUB container, only two carry any channel
pressure — "Later" (1 `0xDx` event) and one "O Holy Night" variant (2) —
and those two are precisely the ones that throw `Invalid MIDI data` under
the `0xf0` parser. The other 18 songs (including the other five O Holy
Night variants and Later Tonight) contain zero `0xDx` events and decode
byte-identically before and after the fix.

**The fix.** (1) Parser restored to `(status & 0xe0) == 0xc0 ? 1 : 2` —
0xCx and 0xDx share one data byte, everything else two. (2) Delivery
corrected: `deliver()` now routes 0xDx to a new
`kanta_sf_channel_pressure` → `tsf_channel_set_pressure` wrapper (SF2
modulator source 13) instead of the fabricated glissando mapping, whose
binding chain was removed. (3) The prepare-thread decode catch now records
`Prepare song decode failed` (exception class only, per the diagnostics
privacy contract). The old 0xDx mapping was doubly wrong: with velocity
derived from a missing byte it would have hit the engine's
`vel <= 0 → note-off` path, i.e. channel pressure events could have killed
notes.

**Evidence.** A/B on the owner's actual 20 extracted songs (SHUB container,
decoded with the bundled KANTA v1 key): with the `0xf0` parser, exactly the
two reported songs throw `Invalid MIDI data`; with the `0xe0` parser all 20
decode and the 18 unaffected songs produce byte-identical parse results
(notes/tempos/duration unchanged). Regression: `MidiLyricsRegressionTests`
(2 checks, explicit + running-status 0xD0 with an alignment probe note)
fails with `Invalid MIDI data` on the `0xf0` code and passes on the fix.

## Humanizer tempo-map stall — second field freeze fixed (2026-12-14)

Field report KANTA-9d2f38c6 (SO-51A, v1102): the same ballad still hung on
"Loading next song…", now with no load-failure diagnostic — the swell cap
had removed the allocation storm, but `Grid.markAt` still scanned the
whole tempo map for every note (2–6 lookups per note). A quantized ballad
carries many tempo marks (rubato), so the humanizer ran at O(notes ×
marks): hundreds of millions of loop iterations, minutes of single-thread
worker time, no exception — exactly the observed symptom. Host bench at
32k beats with a tempo mark per beat: linear scan 55.6 s, binary search
5.9 s; the binary search stays flat as mark density grows. The parser's
tick+sequence sort order and its `tempo <= 0` rejection make the marks
time-sorted, so the rightmost-mark binary search is exactly equivalent to
the scan (including duplicate-millisecond marks). Pinned by
`denseTempoMapStaysLinear` (dense vs sparse mark density, relative
wall-clock — machine-independent).

## Humanizer swell allocation storm — field freeze fixed (2026-12-13)

Field report KANTA-59965183 (SO-51A, v1100): one song ("O Holy Night") hung
forever on "Loading next song…" — no crash, no failure event, other songs
played fine; removing the song un-stuck the app. The expression-swell rule
generates one CC11 event per 1/16 beat **at the file's own tempo**, so a
corrupt absurdly-fast tempo meta (e.g. `FF 51 03 00 00 01` = 1 µs/quarter)
turned a single sustained note into tens of millions of event objects — an
allocation storm that stalled the single-threaded playback worker under GC
while RAM churned (memory grew to ~350 MB PSS). Reproduced deterministically
on the host: the unfixed code OOM'd at ~2 GB; the fixed code returns 63
events in under a second. Fix: the swell loop is capped at 64 events per
note (`MAX_SWELL_EVENTS`) with the step widened accordingly; at any sane
tempo the cap never engages. Secondary hardening: playback load failures now
record the exception in diagnostics and surface it to the stage ("Load
failed: …"), so a stuck song can never be silent again. Regression:
`absurdTempoSwellIsBounded` in the humanizer suite.

## MIDI humanizer: parser exposure plus one pre-playback pass (Phase 4, 2026-12-13)

`MidiLyrics.java` exposes the facts the rule pass needs — `ppq`, the tempo
map and the time signature — read from the existing conversion loop, with no
change to the parsed message structure. `MidiHumanizer` (Kotlin) then runs
exactly once per track on the playback worker, before the first message is
handed to the native engine, so a seek or tempo change replays the already
humanized list.

The pass is deliberately rule-based and hash-seeded, not ML: metric accents
from the parsed time signature, chord voicing, Gaussian velocity jitter,
8–20 ms chord rolls on keyboard/guitar families, a 10–25 ms snare pocket when
the local tempo is under 120 BPM, ±3–8 ms percussion life, and — only when the
source stream does not already use the controller — a smart sustain pedal
(CC64) around chord changes and a parabolic CC11 swell under sustained
strings/organ/brass notes. Velocities clamp to 1..127, events only move later,
releases move with their strikes, and injected controllers are capped at eight
per second per channel with the pedal up/down pair treated as one atomic
gesture. The same file therefore always renders the same humanized events.

## Idle standby prompt hidden by the interlude gate (2026-12-13)

`interludeShownNow()` is true whenever no sung cue is active — which includes the
true-idle state where nothing is bound (`current == null` ⇒ active index −1). Since
`interludeText()` always falls back to `R.string.interlude_default`, the
between-song interlude gate added in the field fix also matched true idle and hid
the ready-to-sing standby prompt (K A N T A / THE STAGE IS YOURS / `000000`),
replacing it with the default interlude line. The embedded presenter now requires a
bound song for the interlude to own the stage (`current != null &&`), restoring the
standby prompt at idle while keeping it suppressed between songs and pre-cue.
The new Stage playback-feedback cue is status-only and no longer mirrors the
countdown, which belongs to the existing artwork countdown.

## SO-51A field report: queue stall, interlude, loop, controls (2026-12-12)

Why the queue stalled: `SessionController` prepares the successor off-thread,
then the countdown host owns the moment `startReady` runs. `CountdownStage`
cancels (listener dropped) in `onDetachedFromWindow`, so any stage rebuild
during the count — rotation, PiP, fullscreen — orphaned the prepared start with
`loading=true`; `next()` and `toggle()` then reject silently. The view completes
a running count on detach; the session's existing `stillPending()` fence decides
start-vs-discard. No new session state was introduced.

Why the interlude "didn't show": the standby prompt and the between-song
countdown used `preSongInterludeActive()` (requires a loaded song), while the
video host used `interludeShownNow()` (also true between songs). Aligning the
text/image on `interludeShownNow()` makes all interlude modes (text/image/video)
consistent between songs, with the ready-to-sing prompt suppressed under them.

Why the loop could touch scoring: the loop's allow-list checked `current`/
`loading`, but the startReady→started window has neither set; adding
`pending == null && player == null` makes the loop strictly idle-only.

Why controls "reset": `render()` rebuilds the page on every publish; the drag
guard (`draggingMenuSlider` + parent-checked bar) keeps the page alive under the
finger, and the effect setters now publish so the picker reflects the choice
immediately. The Stage row's dedicated Next action is restored after owner device feedback
reported it missing. Play/Pause remains separate; the idle Play action still
starts the queue head. A regression contract pins the restored accessible Next
intent and icon.

The same follow-up found that `LyricStage.onDraw()` returned for idle standby
before drawing the between-song interlude. Idle standby now permits an active
interlude to render even with no lyric cues loaded, while ordinary empty standby
still returns. The default legacy three-second auto-advance now publishes its
countdown deadline to the Stage HUD, matching custom interlude waits and retaining
score-reveal/audio holds.

## SoundFont effects quick access and playback feedback (2026-12-13)

Reverb/chorus selection is saved in the existing `stage-options-v1`
preferences, including bounded custom parameter values, so new songs and app
restarts restore the owner's last choice. The SoundFonts page and Intermission
editor Music panel use the same controller state; each preset provides a short
long-press tooltip and accessible description. The owner-provided FluidSynth-
parity engine graphic is shown as its own SoundFonts feature card. A centered
Stage status chip projects the controller's actual bank/song `loading` state,
resume transition, and pre-song countdown. It does not shorten the serialized
SoundFont handoff, which releases the outgoing bank before opening the next to
avoid a two-bank memory spike.

Host contracts cover preference persistence and bounds, the Hall 1 + Chorus 2
quick toggle, quick-access wiring, tooltips/accessibility, image resource
ownership, and loading/resume feedback. The fullscreen interlude pill and Start
now action project the same timer in portrait and landscape; the Main Stage
Wi-Fi/remote badge is removed. Both lyric renderers now end interlude fade at
the countdown boundary without stacking a lyric cross-fade on top.

Physical-device layout, tooltip reachability, audio quality and measured tap-to-
audible latency remain unverified. (Superseded for lazy: see the 2026-12-13
"Lazy sample loading implemented in the fork" section — `SoundFontSource.open()`
is now lazy-first with the verified eager fallback.)

## Up Next short-text crash and Android KANTA artwork (2026-12-12)

`UpNextTicker.bounded()` previously computed `offsetByCodePoints(0, max)`
before testing whether a title or singer name was already within the limit.
Common short queue metadata therefore threw `IndexOutOfBoundsException` while
rendering Stage. Return short text first; only long values take the code-point
truncation path. `test_android_up_next_ticker.py` pins this ordering and the
existing `RuntimeChecks.upNextTickerChecks()` exercises short values on device.

The owner-provided full neon "Kanta Karaoke" artwork (sun, mic and the Kanta
wordmark) drives both the launcher and the in-app mark. Because the wordmark sits
in the lower third, the launcher ships it as full-bitmap density icons
(`mipmap-{mdpi..xxxhdpi}/ic_launcher.png`); an adaptive foreground would be masked
to a circle/squircle and clip the text. `drawable-nodpi/kanta_mark.png` (1024) is
the same full artwork used by both MainActivity brand ImageViews. The previous
adaptive `ic_launcher.xml`, its monochrome vector and the `#0A0E27` background
color were removed as now-unused; the splash/loading artwork is untouched.

## Lazy sample loading implemented in the fork (2026-12-13; supersedes the blocked status)

The two dead-on-arrival lazy attempts on pinned TSF `b7692fe` (the zero-fill
loader, and the "Phase 3 complete" commit `c90e3bc`, which still copied from
the empty eager buffers in lazy mode — silent playback, rolled back) are
superseded by a real implementation in fork revision `992b46b`. Design
(mapped memory, no decode): `tsf_load_lazy_mapped` parses metadata only and
points `fontSamples16` at caller-owned sample bytes; the smpl chunk is never
decoded or copied; the renderer taps those bytes directly, so lazy output is
bit-identical to eager (fork parity lane: eager vs lazy-memory vs lazy-file,
identical audio, sanitizer-built). `tsf_load_filename_lazy` owns its mmap and
unmaps on close; `tsf_prefetch_preset` warms the pages a preset will read
under the advisory `tsf_set_lazy_cache_limit` budget.

KANTA side: `kanta_sf_open_lazy[_fd]` maps the bank read-only (structure
validation against the mapping), refuses SF3/Ogg and corrupt images
(PCM16-only; the eager fallback decodes SF3), applies the same region-bounds
guard as the eager open, and keeps the mapping until `kanta_sf_close`.
`SoundFontSource.open()` is lazy-first with the verified eager fallback,
256 MiB prefetch budget, and a warm of the default karaoke preset at open.
Evidence: the fork's `lazy.c` parity lane (ASan/UBSan) and the native
`lazy_checks` regression in `apps/android/tests/soundfont-test.c`
(bit-identical + non-silent render, descriptor outlives the bank, corrupt
image rejected with a reason, no allocation leaks).

## TSF GS effect presets (2026-12-12)

No new subsystem — the existing controls pipeline pattern (state in
SessionController, clamped setters, worker-routed application to the active
backend, freshly-prepared playback re-applied at start) is reused for the
effect state, so behavior is reconstructible from one code path. The
deliberate choices, pinned by the host test: effect state is session state
(no `settings.setReverb*`/`settings.setChorus*` writes), preset setters
guard the 0..7 range with -1 meaning "back to defaults", and the
"None" path restores the captured engine defaults rather than hardcoded
zeros.

## TSF FluidSynth-parity MIDI wiring (2026-12-12)

> **SUPERSEDED (2026-12-14):** item 1 below (the `0xe0 → 0xf0` data-count
> change) was a regression, not a repair — 0xDx is one-data-byte channel
> pressure, so `0xe0` was already correct. It caused the KANTA-74b5b505
> field freeze and was reverted; see the 2026-12-14 section at the top.
> Items 2-3 (SysEx capture, deliver dispatch) remain valid except the 0xDx
> route is now `channelPressure`, not `noteOnGlissando`.

Two reconstruction-level repairs plus a dispatch:
1. `MidiLyrics` channel-voice data count: `(status & 0xe0) == 0xc0` was
   wrong for 0xDx (0xD0 & 0xE0 == 0xC0), so a portamento note-on consumed
   one data byte and desynchronized every later event until a stray status
   byte re-anchored the stream. The check is now `(status & 0xf0) == 0xc0`
   (program change only) and 0xDx carries two data bytes.
2. SysEx was `t.skip(t.vlq())` for both F0 and F7. F0 events whose first
   payload byte is 0x41 (Roland GS) and whose length is 5..256 are now
   captured as a raw `byte[]` (trailing F7 stripped) and ride
   `Message.payload` to the playback worker; all other SysEx/escape runs
   are skipped as before.
3. `SoundFontPlayback.deliver` routes the parity events to the dedicated
   native APIs (`keyPressure` 0xAx, `noteOnGlissando` 0xDx, `sysexGs`
   payload) and keeps the default 3-byte path; both the live fill loop and
   the silent seek-replay loop call it, so seeks re-play the same events.
Verified with a synthetic SMF (note-on, 0xA0, 0xD0, CC66, Roland DT1)
decoded on the JVM: all five messages arrive with correct bytes.

## Kotlin phase 4 — KantaNowPlayingScreen (2026-12-12)

Phase 4 slice 3: `KantaNowPlayingScreen` (341 lines) reconstructed in
Kotlin. Unchanged: the 13-method listener contract, both constructors,
the header full-screen action and all `kanta.now-playing.*` tags, the
48dp favorite/overflow buttons, the 6dp progress row, the transport
viewport, the Key/Tempo steppers with their responsive side-by-side
container, and the compact-landscape geometry (56/48dp play button under
264dp, 72dp otherwise). The `setLineSpacing` call moves to `4f` because
the API 36 stubs expose only the `(float, float)` overload. Core, audio,
JNI, and `MainActivity` remain Java.

## Kotlin phase 4 — KantaQueueScreen (2026-12-12)

Phase 4 slice 2: `KantaQueueScreen` (686-line Up Next split screen)
reconstructed in Kotlin. Unchanged: the 54/46 weighted panes, search
capsule and 200 ms debounce, seven category chips, result cards with
code badge/artwork/mic/format+genre pills and the 800 ms ADDED reserve
feedback, reserved queue with the 01 NEXT UP row, long-press drag reorder
committing the full id order, and every `kanta.queue.*` tag and content
description. Dropped: the two unused color constants (`SURFACE_CARD`,
`STROKE_SEARCH`). The static pill/haystack helpers move to a `@JvmStatic`
companion so the Java call sites keep compiling verbatim. Core, audio,
JNI, and `MainActivity` remain Java.

## Kotlin phase 4 — BrowserFilter (2026-12-12)

Phase 4 begins with `BrowserFilter` (stage browser presentation helper):
reconstructed in Kotlin with the unchanged 20-host ad-block list,
`shouldBlock` exact/dot-suffix matching with `Locale.ROOT` lowercase and
trailing-dot strip, and `isValidUrl` http/https + host + no-userinfo
validation. `StageBrowser` and the `BrowserFilterTest` JVM assertions are
unchanged. Core, audio, JNI, and `MainActivity` remain Java.

## Android TinySoundFont vendor sync — pinned fork release b7692fe (2026-12-12)

`apps/android/app/src/main/cpp/vendor/tsf.h` moved from fork revision `99ef916`
(release `kanta-vendor-99ef916`) to `b7692fe14ad9de8c467f788b02ac39bb8e1ef834`
(release `kanta-vendor-b7692fe`), vendored byte-identical (LF line endings) with
no KANTA local delta. This pin adds FluidSynth-parity features to the synthesis
engine:

- **Multi-voice parametric chorus**: up to 8 independent mono delay lines
  (FluidSynth default 2), sine or square LFO, configurable speed (0.05–10 Hz)
  and depth (0–50 ms). `tsf_set_chorus`, `tsf_set_chorus_preset` (GS presets 0–7).
- **Parametric reverb**: roomsize (0–1), damping (0–1), stereo width (0–100),
  level (0–1) on the existing 4-comb + 2-allpass Schroeder topology.
  `tsf_set_reverb_params`, `tsf_set_reverb_preset` (GS presets 0–7).
- **LFO waveforms**: random (sample-and-hold), sine, triangle per SF2.01 spec
  (the two low bits of the frequency generator select the type).
- **Poly/key pressure (CC25)**: per-key 0..127 feeds SF2 modulator source operator 10.
- **Portamento (CC65 + note-on flag 0xB8–0xBF)**: glides from the channel's
  from-key over the CC65 time.
- **Sostenuto pedal (CC66)**: latches currently sounding notes, releases them
  together on pedal lift.
- **GS key shift (engine `tsf_channel_set_file_part_transpose`; the E6/E8 pin removed the NRPN 127/118 select — NRPN tracking remains for E12, GS DT1 / XG SysEx still set the transpose)**: −100..+100 semitone offset
  applied to all channel notes.
- **GS SysEx (Roland DT1)**: reverb/chorus macro presets per part.
- New public API: `tsf_set_chorus`, `tsf_set_reverb_params`,
  `tsf_set_reverb_preset`, `tsf_set_chorus_preset`, `tsf_sysex_gs`,
  `tsf_channel_key_pressure`, `tsf_channel_set_sostenuto`,
  `tsf_channel_set_file_part_transpose` (replaces `tsf_channel_set_keyshift`),
  `tsf_channel_note_on_glissando`.

All 9 non-regression hardening tests pass (fuzz, OOM, voice-steal, modulators,
effects, realtime, threads, PCM16 equivalence, controller reset). Audio
regression test hash updated (local baseline recorded). KANTA JNI layer
(`soundfont.c/h`, `soundfont-jni.c`, `NativeSoundFont.java`) wired with
`setChorus`, `setReverbParams`, `setChorusPreset`, `setReverbPreset`,
`keyPressure`, `setSostenuto`, `setKeyShift` (E8 pin: per-channel
file-part transpose, −24..+24), `sysexGs`, and their query counterparts.
## Kotlin UI component migration wave 2.5 (2026-12-11)

Wave 2.5 migrates the remaining stateless view primitives one slice at a
time: `KantaImageButton`, `KantaSongArtwork`, `KantaTransportControls`,
`UpNextTicker`, `InlineKeyboard`. Migrated so far: `KantaImageButton` (unchanged public constructor, `setIcon`,
pressed/normal glass states, and `View.setEnabled` override) and
`KantaSongArtwork` (unchanged `setColor`, `setRadiusDp`, and rounded-rect
drawing), and `KantaTransportControls` (unchanged `Listener`, 264dp fixed
button layout with weighted spacers, `kanta.transport.*` tags, and
play/state setters), and `UpNextTicker` (unchanged snapshot label builder,
`kanta.stage.up-next` tags, marquee/visibility gating, and window lifecycle
hooks), and `InlineKeyboard` (unchanged `Listener`, key tags, digit-outline
span, KEY/TEM adjustments, and the no-system-IME contract; the dead private
`keyBackground` helper from the Java source was dropped). Core, audio, JNI,
and `MainActivity` remain Java.

## Kotlin UI component migration wave 2 (2026-12-11)

Wave 2 migrates five presentational components one slice at a time: `KantaCard`,
`KantaProgressBar`, `KantaStepper`, `KantaTabSelector`, `KantaSearchBar`.
Migrated so far: `KantaCard` (unchanged public constructors, background,
padding, and `setContent`), `KantaProgressBar` (unchanged 0..1 clamped
progress, track/progress colors, and rounded-caps drawing), and `KantaStepper`
(unchanged `OnChangeListener`, 48dp touch targets, value binding, and
`kanta.stepper.*` tags), `KantaTabSelector` (unchanged
`OnTabSelectedListener`, weighted tab layout, pressed/selected glass states,
and content descriptions), and `KantaSearchBar` (unchanged hint, focus,
embedded-keyboard mode, and editor-action/text-watcher forwarding). Core,
audio, JNI, and `MainActivity` remain Java. Sequencing is documented in
`docs/KOTLIN_MIGRATION_PLAN.md`.

## Kotlin UI component migration (2026-12-11)

First Kotlin production wave: `KantaMediaRow`, `KantaSectionHeader`,
`KantaScreenHeader`, `KantaIconButton`, and `KantaButton` reconstructed in Kotlin
with unchanged public constructors, tags, accessibility, and layout dimensions.
Core, audio, JNI, and `MainActivity` remain Java. Sequencing is documented in
`docs/KOTLIN_MIGRATION_PLAN.md`.

## Intermission portrait mount repair (2026-12-11)

The portrait blank Intermission page was traced to `MainActivity.render()`
reparenting `body` into `queueViewport` while the fixed Interlude editor was
mounted in `editorHost`. The Queue-only reparenting path is now explicit, and a
host contract prevents the regression.

## Kotlin-first Android transition (2026-12-11)

Enabled Kotlin 2.2.21 with Java 17 interoperability, added a minimal
`KotlinInteropSmoke.kt` seam against the existing Java glass factory, and recorded
the design/architecture rules in `docs/DESIGN_SYSTEM.md` and `AGENTS.md`.
The transition intentionally preserves the Java-first runtime architecture; it
is not evidence of a completed MVVM, DI, logging, or snapshot-testing migration.

## M3 menu, centered fullscreen badge, and feed rollback (2026-12-10)

- Ported the M3 menu design into the programmatic Java `MenuSurface`
  (squircle tint wells, m3Row, status pills) instead of copying the package's
  Material3/XML resources, which would have been dead code in this
  dependency-free UI.
- `StageSongBadge` is mounted top-center in `StageSurface`; fullscreen centres
  it below the close toggle in both orientations (was bottom-left and
  previously unmounted in landscape). `noteTopObstruction` merges the overlay
  and anchor insets.
- Rollback: `prepare-update-feed.py` carries the prior v2 android artifacts
  into an optional `previousAndroid`; `UpdateManifest` validates it strictly;
  `AppUpdateManager.rollbackToPrevious` re-downloads and verifies it with the
  same SHA-256 + signer + size gates; the Settings dialog exposes
  "Roll back to previous version". The current live feed has a single build, so
  the first rollback entry appears on the next publish.

## Compact badge, pinned Up Next frame, and selected Liquid Glass refactor (2026-12-10)

- Main Stage `StageSongBadge` is moved beside the KANTA logo in the Stage
  header; fullscreen places the same badge immediately beneath the close/toggle
  control. Both anchors use the same controller-owned current-song projection
  and window/system inset accounting. Badge inner height reduced to a 24 dp
  mic well, 4 dp vertical padding, and 13/11 sp title/artist.
- Up Next root is a bounded fixed frame: search capsule and horizontal chips
  remain at the top, result cards alone scroll in their pane, the divider/header
  stays fixed, and the fixed `kanta.queue.next-up` first item sits above its
  independent `kanta.queue.items.scroll`. The app's page `NestedScrollView` is
  detached from Queue and body mounts in `kanta.queue.fixed-viewport`; bottom
  navigation stays a sibling.
- Reservations remain one FIFO in `SessionController`. Drag reorder computes
  across the pinned first row and scrollable remaining list, and sends the full
  ID order. `MainActivity` applies each requested identity move in sequence.
- Reused selected visual factories from the supplied Stage refactor package:
  `KantaLiquidGlass` now paints queue search/result/reserved cards, Stage
  transport capsules, keyboard jewel/slim buttons, and floating Up Next ticker.
  Did not wholesale replace StagePresenceOverlay or change its standby/play
  behavior; this package's large standby card/action was not part of the asked
  layout.

## Device-reported Reserve crash, compact Stage cards, and shared song badge (2026-12-10)

- **Up Next Reserve crash:** device diagnostics showed
  `IllegalArgumentException` in `KantaQueueScreen.queueRow` at `row.setTag(0,
  entry.id)`. Android keyed view tags require a declared resource ID; added
  `values/queue_ids.xml` (`kanta_queue_entry_id`) and use that same ID for
  writing each reservation UUID and reading it back during drag reorder.
- **Stage search card clipping:** the original card combined three
  framework `Button`s and their enforced minimum sizes into the narrow results
  dock. It now uses a 52 dp fixed row and compact clickable/focusable TextView
  action pills (36 dp height, shorter labels, small margins) to retain room for
  song code, title, artist and metadata.
- **Shared now-playing badge:** new `stage/StageSongBadge` is mounted above
  lyrics on `StagePresenterImpl` (Main Stage) and `StageSurface` (fullscreen
  and external display), each binding from the authoritative
  `SessionController.currentSong()`. It uses the supplied glass/microphone
  resources, separate title/artist labels, long-title marquee, persistent
  “Ready to Sing” idle state and safe-area margins. A measured lower-dock
  obstruction keeps it clear of the Up Next ticker or fullscreen dock.
  Centered title rendering was removed from `StageView` and `LyricStage`;
  countdown-dot spacing still follows the existing lyric-show-title setting.
- Added host pins for the keyed queue ID, compact card dimensions, both badge
  bindings and absence of duplicate centered song-title text. This is source
  and compile evidence only; device visual/Reserve acceptance has not yet run.

## Unified search & queue UI (2026-12-10)

- Start from `ui/KantaQueueScreen` (programmatic-only, no XML): a vertical
  root with three children — a weight-0.54 top pane (search capsule row:
  search icon + single-line `EditText` tagged `kanta.queue.search` + clear
  `×`; a horizontal row of seven 32 dp chip pills, active state cyan
  stroke on `#16325C`; a `ScrollView` of result cards), a divider bar
  (36×4 handle pill, header `kanta.queue.header`, plural song summary,
  `Clear All`), and a weight-0.46 `ScrollView` of reserved rows
  (`kanta.queue.items`). The palette tokens live as private ints in the
  screen (the package's colors file is deliberately not referenced — the
  repo builds views programmatically and the lint gate forbids unused
  resources).
- Result card: 56 dp code column (monospace badge over 24 dp artwork +
  mic badge), weighted title/artist/pill column, 34 dp `+ RESERVE` pill
  tagged `kanta.queue.reserve`. Reserve click disables the button, shows
  `✓ ADDED` in green and posts the commit to the listener after 800 ms.
- Reserved row: 20×24 drag dots; 350 ms long-press schedules
  `startDrag`, the row listens for moves, recomputes the target index
  from row midpoints, re-inserts live, and on drop emits the full id
  order (keyed `R.id.kanta_queue_entry_id` tag carries the entry `UUID`). Index-0 row uses
  `bg_reserved_next_up`, `01 NEXT UP` and a sing-now button.
- `MainActivity`: fields `queueEntry`/`queueFilter`/`queueSearchGeneration`/
  `queueScreenRef`; `queueScreen()` builds the screen with the artwork
  resolver method reference and calls `restoreSearch`; `queueLookup` runs
  on `searchWorker` with the same numeric-ranking logic as
  `refreshStageEntry`, applies the chip predicate
  (`queueFilterMatches`) and posts `setMatches` behind the
  token/tab/instance/catalog fences.
- Stage: `HomeScreen.stageMatchCard` + `addMatchPill` + the rewritten
  `addMatchAction(label, description, action, bright, click)` (bright
  cyan pill for reserve, `bg_stage_secondary_pill` for play/bookmark with
  compound-drawable icons). Dock height 118 dp in `arrangeMatchPanel`.
- Resources: the ten package drawables are copied verbatim (names kept);
  strings under the `queue_*` namespace plus the `queue_song_count`
  plural; `stage_playlist` and `label_add_songs_to_queue` removed with
  the CTA they labelled; `kanta_remove_color` removed (orphaned by the
  old queue rows).

## Duet lanes and vocal saving (2026-12-08)

Reconstructing the two additions:

- **Duet lanes** — refactor `MelodyTarget` so the candidate selection and the
  note-window scan are shared, package-visible methods (`candidates`, `scan`,
  `channelOf`, `fromScan`, `candidateScore`); `extract`/`extractGuide` keep
  their existing public behavior (scoring still refuses two candidates).
  `core/MelodyLanes` calls `candidates`, then `scan` per candidate, keeps the
  usable ones, and for exactly two usable tracks scores each against the S1 and
  S2 lyric-cue intervals (`roleIntervals` + `overlap`). A lane is assigned only
  when `firstSingsS1 != secondSingsS1` (a strict winner for both roles).
  Otherwise, or with one/zero/three-plus usable tracks, both roles get
  `MelodyTarget.extractGuide`. `SessionController` stores `currentLanes` and
  `publishTuneTarget` reads `currentLanes.noteAt(focusRole, position())`.
- **Vocal saving** — `core/WavWriter` (44-byte RIFF header, 16-bit mono LE,
  plus a `decode` for byte verification). `core/VocalCapture` holds two
  `List<short[]>` (raw, tuned), a cap in frames, and a `volatile` state machine
  (OFF/ARMED/RECORDING/ENDING/SAVED/DISCARDED); the monitor audio thread is the
  only writer (`prime`/`commit`) and `retire` calls `end`. `save` flattens to
  `short[]`, encodes via `WavWriter`, and writes `ktv-vocal-raw.wav` /
  `ktv-vocal-tuned.wav`; `exportZip` zips those plus a `README.txt`.
  `SessionController` owns one capture, passes it to `MicrophoneMonitor`, and
  exposes `setVocalSaveEnabled`/`vocalCaptureState`/`saveVocalCapture`/
  `deleteSavedVocals`. `MainActivity` adds the `VOCALS` request, streams the
  ZIP from a `FileInputStream` via `ACTION_CREATE_DOCUMENT`, and wires the
  Effects-card toggle/save/delete to the session.

## KTV AI Auto-Tune (2026-12-08)

Reconstructing the melody-guided monitor chain:

- **Presets** — `core/KtvAutoTunePreset.java`: OFF plus KTV AI Natural
  (35 ms), WeSing Studio Pop (12 ms), Hard Auto-Tune (0 ms), KTV Grand Hall
  (55 ms); each carries its compressor ratio/makeup, air shelf, the existing
  `VocalMonitorEffects.Mode` space and wet amount. `forLabel` is the chip
  round-trip; unknown labels are OFF.
- **Pitch** — `core/ChromaticPitchCorrector.java` keeps its chromatic mode
  byte-for-byte and adds `melody(int)`, `configure(retuneMs, maxCents,
  strength)` and a 90 ms attack ramp. Melody mode folds the target by octave
  (`target + 12*rint((detected-target)/12)`), requires ±4 semitones, and
  shifts by `clamp(target − centre)` where `centre` follows the detected
  pitch with the retune time. Ratio smoothing is derived from retune
  (2 ms floor, 40 ms ceiling). No melody note → the original path.
- **Channel** — `core/KtvVocalChannel.java`: soft input clamp → peak
  compressor → mud/presence/air biquads (RBJ) → band-pass-detected
  de-esser; `configure` caches the preset so no coefficient arrays are
  allocated on the audio loop; `reset` clears all state.
- **Space** — `core/VocalMonitorEffects.java`: `space(mode, wet,
  preDelayMs)` sets the existing wet mix and delays only the reverb send;
  `modeDefaults()` restores the mode's own values when tuning is retired.
  `wetMix()` is read-only diagnostics.
- **Wiring** — `MicrophoneMonitor`: `Run.autoTune`/`autoTuneEpoch`, a
  monitor-level volatile `tuneNote` and `autoTuneStrength`; `autoTune()`
  requires a ready route, selects the preset's space, and retires with the
  run. The audio loop resets tuner/channel/effects on tune or strength
  change and on gaps/discontinuities. `SessionController.publishTuneTarget()`
  runs before the scoring early-return in `observeMicrophone()`, so the note
  is published even when scoring is off.
- **UI** — `KantaMicVoiceScreen` Effects card adds the toggle, four preset
  chips, strength slider and headphone hint; `MainActivity` wires the
  listener to `session.autoTunePreset`/`autoTuneStrength` and refreshes
  `setAutoTuneState` with the live route state. The legacy Advanced
  `kanta.pitchcorrection.toggle` keeps its pinned label and now enables the
  KTV AI Natural preset.
- **Tests** — `KtvAutoTuneRegressionTests` (host DSP) and
  `tools/tests/test_android_ktv_autotune.py` (pins + execution).

## 1031 owner-device defect fixes (2026-12-08)

Reconstructing the four fixes:

- **Party Pads** — in `MainActivity.partyPadsPage()`, after mounting the
  transparent full-tile trigger Button on each tile, call
  `assign.bringToFront()` and `reset.bringToFront()` (the overlay is the
  top-most child and would otherwise eat their touches). In
  `refreshPartyPadControls()`, refresh the triggers with
  `refreshPartyPadTrigger(trigger, slot, false)` — the redesigned tile
  card owns the visible pad name; the overlay keeps only its
  contentDescription.
- **PDF Songbooks** — in `PdfSongbooks.refresh()`, the `book == null`
  branch calls only `showLibrary()` (no `exportSection.accept(content)`;
  the legacy "Export your song list" sheet must not render under the
  redesigned cards). In `wireExports`, the rows are
  `exportActions.getChildAt(0).getChildAt(1).getChildAt(0|1)` —
  `MenuSurface.section(parent, title)` adds the card to `parent` and
  returns the card's content container, so the card's top-level children
  are `[heading row, content]`.
- **Interlude editor (blank page)** — in
  `InterludeEditorWorkspace.setupChips`, do NOT add a standalone
  `new View(context)` to the workspace to carry the rail tag: as a child
  of the weighted column it takes framework-default layout params and was
  measured full column height on the owner's device, leaving the weighted
  `NestedScrollView` (`MATCH_PARENT, 0, weight 1`) a negative share that
  clamps to 0, so the whole editor laid out at zero height behind the
  header. Instead tag the first chip row:
  `root.findViewById(chipIds[0]).getParent()` (guarded with
  `instanceof View`) and `setTag("kanta.interlude.panel.rail")` on it.
  The secondary fixes: `view_interlude_editor_redesigned.xml` declares
  `interludePanelContainer` as a vertical LinearLayout (media slots
  `panelSectionMedia` above `interludePanelDynamic`);
  `InterludeEditorWorkspace` types it `LinearLayout` and adds the pinned
  `MiniStagePreview` to `interludePreviewContainer` with
  `FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)` (the preview has
  no intrinsic size).
- **Stage art** — replace the six owner-supplied JPGs by processing: dark
  border-connected background flood (max channel < 90,
  `scipy.ndimage.label`), 2px feathered alpha edge; countdown stickers
  cropped to the content bbox and centered in 768×768 RGBA PNGs
  (`countdown_s1..s4`, `countdown_go`; `s5` kept from the previous
  artwork); the interlude poster saved as lossy WebP with alpha to
  `assets/interlude/interlude-default.webp`. `INTERLUDE_LICENSE.txt`
  stays accurate (owner-supplied art).

## SoundFonts UI redesign (2026-12-07)

The SoundFonts screen moved from a flat menu list to a card layout: an ACTIVE
ENGINE gradient card, a MY SOUNDFONTS pack-card list (Use/Remove per bank), and a
RECOMMENDED pack-card grid for the three bundled offline banks, closed by a
shield-marked security note. It is built in code — the owner mockup layout is
static and references drawables/strings not present in the package, so it cannot
compile or carry the dynamic bank list — and the reusable package drawables
(`bg_active_soundfont_card`, `bg_pack_card`, `ic_download`, `ic_music_clef`,
`ic_shield_check`) were kept. Behavior, tags, and the runtime-check button labels
are unchanged.

## Imports tab UI redesign (2026-12-07)

(2026-12-07 fix: a legacy product name that shipped in the album placeholder and
a layout comment was corrected to neutral text — no behavior change.)

The Imports tab moved from code-built source cards to the owner-supplied
`view_imports_tab_redesigned.xml` (constraint-based). `MainActivity.importsPage()`
inflates it, wires the three distinct tagged source tiles and the per-`MusicSource`
album cards (reusing the layout's `cardLoadedAlbum` template), and keeps every
`SessionController` binding. The layout's `SwitchMaterial` is a plain `Switch`
(no Material dependency; appcompat excluded); the track count is a plural
resource.

## Owner menu UI redesigns (2026-12-07)

Three owner-supplied menu visual upgrades, each ported to an inflated
constraint-based layout that keeps the existing runtime tags and
`SessionController` bindings:
- **Party Pads** (`view_party_pads_redesigned.xml`): 2×4 color-coded grid; mixer
  card groups volume + Stop-all + Add-clip; per-pad Assign/Reset; scale-pulse on
  tap; dynamic cyan/slate subtitle for custom vs default clips.
- **PDF Songbooks** (`view_pdf_songbooks_redesigned.xml` + `item_pdf_songbook_card.xml`):
  dashed import target, RecyclerView of filename/size/remove cards, two export
  cards reusing the existing export handlers.
- **Interlude editor** (`view_interlude_editor_redesigned.xml`): pinned preview +
  static media drop-zone slots (add/replace/clear image and video via
  `onMediaAction`) with the scale/placement fine-tuning in the panel host.
- **Selectable ripple** — the five redesign layouts' `android:foreground` uses the
  static `@drawable/kanta_selectable_ripple` (white at 12%, matching the Material
  dark highlight). Do not restore `?attr/selectableItemBackground`: it binds to
  the AppCompat attr merged via the camera-view chain and crashes under the
  framework-only theme.
- **Interlude media slot tags** — `InterludeEditorWorkspace.setupMediaSlotWiring`
  must set `kanta.visuals.interlude.image.add` / `image.remove` on the image slot
  pill/clear and `kanta.visuals.interlude.video.add` / `video.remove` on the video
  slot; the emulator runtime checks find the add controls by those exact tags.
- **Party Pads Button trigger** — each redesigned pad tile is a ConstraintLayout,
  so `partyPadsPage()` creates a transparent full-tile `Button`
  (`ConstraintLayout.LayoutParams` MATCH_PARENT × MATCH_PARENT, no text,
  `setTag("kanta.party-pad.trigger." + slot)`, scale-pulse + `session.triggerPad`),
  adds it over the tile, and tracks the Button in `partyPadTriggers` so
  `refreshPartyPadTrigger` can set its label/enabled state.
- **Layout element types** — when wiring a redesigned layout, declare
  `findViewById` results with the layout's actual element type: Party Pads
  `btnAddPartyClip` is a LinearLayout (`View`), `btnAssignPad*` are
  ImageButtons (`List<ImageButton> partyPadAssign`), and the Imports album
  action rows (`btnShowAlbumTracks` / `btnGenerateAlbumSongbook` /
  `btnRemoveAlbum`) are LinearLayouts (`View`); the Show/Hide tracks label
  text is set on the row's inner `tvAlbumTracksLabel` TextView. Mismatched
  declarations throw `ClassCastException` on first use.

`androidx.constraintlayout:constraintlayout` is added with `appcompat` excluded
(AppCompat on the classpath would activate AppCompat lint checks across the
codebase; the constraintlayout widgets use no AppCompat API). Host contract tests
`tools/tests/test_menu_ui_redesigns.py` and `tools/tests/test_pdf_songbooks_ui_upgrade.py`
pin the layouts, tag wiring and the no-AppCompat classpath rule.


## Score reveal videos (2026-12-07)

The video copy was moved from the serial `io` startup task (`preparePads`) to a
separate `prepareScoreVideos()` on the idle `preparation` executor, so the ~29 MB of
videos no longer gate `startupAudioPrepared` (which broke the CI cold-start
readiness check). A reveal shown before the copy lands keeps the static background.

The 50 and 65 renders were refreshed (2026-12-07) to the owner's revised
celebrations — a straight asset swap; the generic per-band video loop is unchanged.

Bundled `party/score-{50,65,80,90,100}.mp4` (owner-supplied celebration renders,
1280×720, embedded AAC unused) into `assets/party`; `preparePads` copies them
into the `party-v1` cache at launch (skipping an equal-length cached copy) and
probes their durations on the copy thread; `SessionController` exposes file +
duration per tier; `StagePresenterImpl` stages the band video at reveal;
`ScoreOverlay` plays it muted on a `TextureView` behind the score card (custom
tier image still wins; a band without a video would keep its static sticker);
the card stays up for the whole video. License note in
`party/SOUND_LICENSES.txt`; new host test
`tools/tests/test_android_score_video.py`.

## Root README and website copy realignment (2026-12-06)

Restored the root README to a short, plain-language user introduction per
[USER_FACING_LANGUAGE.md](USER_FACING_LANGUAGE.md); removed the dated
engineering changelogs that had accumulated at its top (already preserved in
the maintained engineering docs). Updated `apps/web` public pages to describe
current preview features: duet lyrics, the stage browser (light ad filter, not
ad-free YouTube), and the vocal countdown. This is a documentation change only.

## Idle Stage redesign — uncommitted local candidate

Replaced the shared standby equalizer/large cyan code with the selected brand,
heading, real queued title/artist, Play hint, entry/K-Book hints, SONG CODE and a
restrained diamond divider. Code digits (placeholder and actual entry) use a
static metallic-gold highlight, not cyan or a flashing animation. Empty entry
shows six zeros; numeric codes and lookup rules remain untouched. Queue content
comes from the controller snapshot in both presenter and StageSurface, with no
second owner. Empty queues hide and clear queued metadata; unknown artist hides.

Local implementation and tests do not establish device visual acceptance.
Check portrait/short landscape, fullscreen, large text, long titles, queue
reorder/clear and retained numeric input over actual scenic media before release.
No signing, publication, commit, push, browser-engine or playback changes are
part of this candidate. Validation evidence is recorded in `docs/TESTING.md`.

## 2026-12-04 — Stage browser, control state indicators, and Fullscreen menu row

Two features and one removal:

CI publication repair (2026-12-05): retries of the same source-SHA release tag now skip `gh release create` when the immutable release already exists, then verify each ABI asset digest. This prevents a first attempt that uploaded assets before a later contract failure from making the retry fail with HTTP 422 tag-already-exists.

Landscape browser hotfix (2026-12-05): mountBrowser uses MATCH_PARENT for both dimensions, not portrait-only height-zero weight. The horizontal landscape parent otherwise leaves the browser at zero height. test_browser_landscape_bounds.py fails against the old mount and passes with the fix. Host suite (485 tests), debug/instrumentation compilation and debug lint passed; physical-device landscape acceptance remains pending.

CI repair (2026-12-05): removed inaccessible Gecko RuntimeSettings.Pref/addPref calls. The pinned engine uses its public runtime creation API without speculative emulator rendering overrides. Crash recovery text is localized; runtime failures retain a bounded logcat excerpt. Java compilation and host tests do not establish emulator acceptance.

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

## 2026-12-11 — Android CI wrapper maintenance\n\nThe Android wrapper is pinned to Gradle 8.14.9 with the official distribution SHA-256 so `verifyDebugLintDebt` does not fail on a newly advertised wrapper version. The wrapper upgrade is build-tool maintenance only; Java/native behavior is unchanged.\n\n## 2026-12-11 — Local UI repair batch\n\nThe local batch repairs wrapped Interlude pill alignment, keeps sample current/upcoming lyrics visible in the Mini Stage while font/style settings change, mounts Up Next without an outer page scroll so search/results and reserved queue remain visible together, prevents refresh ticks from hiding an active countdown, and restores the embedded Main Stage logo/key/tempo to the upper-left while keeping only the song badge centered. A follow-up shortens visualizer labels to Scrolling, Blur BG, Bass Ring and Waveform and keeps the timer HUD visible during the active score/interlude transition. Focused host tests (99 plus 35 follow-up tests), Java compilation, debug lint-debt validation and 73,997 core checks passed. Changes are local pending owner review and push.\n\n## 2026-12-10 — Stage presentation and PCM fallback repair

The embedded Main Stage now centers the song badge and mounts the key/tempo readout below the KANTA identity; fullscreen mounts that readout below the fullscreen control. The disconnected remote status is icon-only, with the visible Offline caption and obsolete string resource removed. The Interlude editor 2×4 tool grid uses symmetric margins so edge buttons align with the interior buttons. `CountdownStage` is centered in the stage content and remains above the stage layers when started. SoundFont playback attempts PCM_FLOAT first and uses the native PCM16 renderer only if the float AudioTrack cannot be constructed. Focused stage/countdown/audio/UI contracts, Java/native compilation and lint passed; physical-device rendering and listening remain unverified.

## ## 2026-12-04 — Countdown badge placement and bottom lyrics overlap

Two layout fixes following on-device feedback:

1. **Countdown badge repositioned.** `CountdownStage` is no longer a full-screen `MATCH_PARENT` overlay that blocked the upcoming lyrics. It is now a compact square badge (`BADGE_SIZE_DP` = 152dp) anchored to the top-centre of the stage (`Gravity.TOP | Gravity.CENTER_HORIZONTAL`), well clear of the lyrics at the bottom. `startCountdown()` still calls `bringToFront()` and `dismissFinalCue()`, so the badge pops in and clears exactly as before.
2. **Bottom lyric placement no longer overlaps the Up Next boundary.** `LyricStage` now accepts a `bottomInset` (pushed from `StagePresenterImpl.updateTickerInsets()` using the measured Up Next ticker height) and subtracts it from the bottom-anchored lyric origin. Bottom-aligned lyrics therefore sit above the ticker instead of under it. The default lyric alignment also flips to **"bottom"** (`KEY_LYRIC_ALIGNMENT` default "center"→"bottom" in `SettingsStore`), so out-of-the-box lyrics are anchored to the bottom and stay clear of the ticker.

Users who prefer centre or left can still choose it from the Lyrics tab. No lyrics are cut off: the padding + `bottomInset` keeps the baseline clear of the ticker.

**2026-12-07 — upcoming-line preview is a fraction of the sung line.** `StageLyricLayout.fit()` initially reworked the sung line to keep its fitted size (never shrunk for the preview's benefit) but sized the preview at the sung line's size. The emulator-only `StageLyricLayoutChecks` require the preview to be smaller than the cue it previews, so the preview is now fitted at `fullSize * ratio` where `ratio` is the base `previewStyle`/`style` size ratio. The sung line still keeps its fitted size.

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

## 2026-12-03 — Import cleanup CI repair

The exact `29b5e7b` Android run `47122528731` reached import completion and failed the retained-listener assertion at `RuntimeChecks.java:867`. Restored the two cleanup statements removed from `SessionController.completeImportProgress` by the inline snapshot change, without discarding its retained result. An executable host regression reproduces the old failure and covers failure completion, repeat notification, snapshot replay and a subsequent import. All 433 Python tests and required local Android compilation/core/lint gates pass. No Stage assertions, layout, signing or publishing configuration changed; hosted emulator acceptance is separately required.

## 2026-12-03 — Interlude panel grid, universal button outlines and fullscreen cleanup

The Interlude Editor panel selector below the Mini Stage now uses two fixed rows instead of horizontal scrolling. Shared primary/secondary/menu buttons use the Imports-style blue divider outline, with the existing pressed-state emphasis retained. Fullscreen no longer mounts the redundant “Reserve a song to begin” standby TextView; the fullscreen presence overlay and normal Stage standby behavior remain intact. Local contracts, Android compilation, core regression and lint pass; emulator and physical-device visual acceptance remain pending.

Bug fix (2026-12-09): the Imports page crashed with `IllegalStateException` when rendering an unloaded album because the card template was inflated from the full page while still attached to its temporary parent. Fixed in `MainActivity.importsPage()` by detaching the card before adding to the page. A stale host pin test `test_imports_keep_filename_index_and_source_local_duplicates` expecting `return importBatch(...)` was also updated to match the actual `result = importBatch(...)` pattern.

Controls enhancement (2026-12-09): the Stage Controls tray now includes two chunky sliders — "Music Volume" for the master music volume and "Hear my voice level" (monitor output gain) — with labels above each slider. Both use the KANTA adjustment slider style (48 dp minimum height, 28 dp thumb) and fit in the expanded tray without scrolling. `refreshStageControls` keeps them in sync with `session.volume` (the same master value the Voice & Scoring music-volume slider sets) and `session.monitor.gain()`. The first slider originally set only the intermission loop level (`session.party.loopVolume`); it was relabelled to "Music Volume" and rebound to the master volume on 2026-12-10. The between-song loop volume remains adjustable on the Intermission screen.

## 2026-12-03 — Practice-lane runtime contract correction

Run `47111431051` at `2e3a282` failed `openStagePracticeShortcut` with “Practice lane must stay bottom-anchored inside the visible Stage”. The old assertion expected three presenter-parent hops, but `KantaWorkspace.addPersistentLayer` adds the presenter directly: presenter → workspace → stageLayers (two hops). Its fixed 32dp maximum gap also contradicted `updateStagePracticeInsets`, which uses `max(8dp, visible ticker measured height + 10dp)`. No log evidence supported the earlier compositor/top-coordinate explanation; it is withdrawn.

The runtime check now verifies the actual ownership, all four containment edges against the presenter, bottom gravity and exact measured ticker inset, with bounds/margin/hierarchy diagnostics on failure. Production layout is unchanged. `test_android_stage_practice_lane.py` pins both the assembly and runtime contract; the updated guard fails against the previous assertion. Full Python contracts, Android main/test compilation, core regression and zero-debt debug lint pass locally. Exact-head emulator acceptance must be checked separately; local compilation is not device validation.

## 2026-12-03 — Score presentation presets and song-aware pitch guidance

Android now exposes the five built-in score bands in Voice & Scoring → Scoring: Excellent Singer, Great Singer, Good Singer, Rising Star and Keep Practicing. Each band can retain its built-in label/visual/cue or persist a user text override, Android document-backed image override and sound override; reset restores the built-in presentation. Custom tier audio replaces the bundled completion celebration for that tier without reassigning shared Party Pads. Score measurements and reportability gates remain unchanged. The Stage pitch guide uses a separate visual melody candidate when scoring must remain unavailable for an ambiguous track, while Voice Coach compares input with the song's current melody note. Local contracts, core regression, compilation and lint remain required; physical-device audio/visual acceptance is separate.

## 2026-12-03 — Performance Stage and inline operation candidate

The Android candidate replaces the detached practice utility with a measured under-lyrics lane inside the persistent Stage. Reserve list, Browser remote and Stop party audio are absent from the general Stage Controls tray while their dedicated destinations remain. Voice & Scoring uses focused Input, Hear, Effects, Scoring and Advanced sections, and score presentation distinguishes reportable measured results from insufficient input. Imports use source-attached progress snapshots with cancellation and terminal outcomes instead of an app-owned progress dialog. Python contracts and Android Java/instrumentation compilation pass; emulator, physical-device audio, visual and APK publication acceptance are not claimed.

## 2026-11-30 — Android empty-album cleanup after rejected imports

`LibraryRepository.importSource` previously removed a new source only when the batch threw. Per-file decode failures are accumulated in `ImportBatchResult`, so a folder containing only malformed files returned normally and persisted an empty album card. The import path now checks whether the new source owns any song rows after a completed batch; it removes and persists the source when none were accepted. Partial success keeps the album, while cancellation/exception rollback and an existing empty Individual Imports album remain unchanged. `MusicSourceChecks` covers the all-rejected and mixed valid/invalid cases. Exact-head CI is pending.

## 2026-11-30 — SoundFont loads share one process-wide budget

The per-worker counter was unsafe when a pending MIDI load was cancelled and a
replacement started: `SessionController.discardPendingStart()` retires the old
backend asynchronously, while each `SoundFontPlayback` owns a distinct
synthesis worker. Both native opens could therefore consume an independent
90%-of-`MemAvailable` allowance, and the lazily initialized cached budget plus
the global open-reason value had unsynchronized cross-thread access.

## 2026-11-30 — iOS Browser Remote capacity-lockout parity

henever the
combined pairing guard rejected a request. That included a correct code denied
only because all four guest slots were occupied. Three temporary capacity
responses could therefore lock pairing until the host restarted, even though a
guest leaving or expiring should free a slot during the five-minute pairing
window. The new `BrowserRemotePairingGate` separates expired/locked,
incorrect-code and capacity decisions; only incorrect codes consume the
lockout. Swift regression tests cover repeated capacity denials, the separate
three-wrong-code lockout and an expired window. Exact-head iOS validation is
pending; no device or signed-release acceptance is claimed.

droid playback validation

The 985 emulator failure, `Remote local playback did not start`, came after the Home and landscape checks. The instrumentation now imports and verifies its SoundFont before the first MIDI playback, without changing production playback or the CI acceptance gate.

## 2026-11-30 — KANTA 985 Android layout validation

KANTA 984 passed the earlier sample layout checks and then failed the live search-row assertion. The correction applies to Android instrumentation only; the runtime acceptance gate and capture policy are unchanged.

The native allocator now publishes its cached ceiling atomically, reserves
payload bytes against one process-wide atomic counter before malloc/realloc,
and releases reservations on free, shrink and failed realloc. Open-failure
reasons are thread-local to the calling loader. The C regression uses two
barrier-synchronized workers to prove that only one six-byte allocation fits a
ten-byte shared budget, a coordinated success/failure pair to verify per-thread
diagnostics, and concurrent first reads to verify atomic budget publication.
The CI sanitizer compile links pthreads. This changes only tracked native
payload accounting; it does not reserve OS RAM or change the 3 GiB floor /
90%-of-`MemAvailable` policy.

ssertion. The correction applies to Android instrumentation only; the runtime acceptance gate and capture policy are unchanged.

ifact PNG list.
## 2026-11-30 — KANTA 983 — Corrected evidence trail for the 968–982 gate red: (1) 980/981/982 all failed the same 30-second select deadline; (2) 981’s level-naming probe used a parse-form URI, so its "all levels null" result measured the registry-match failure — the "emulator rejects variable fonts" hypothesis was a false trail (981/982 docs corrected); (3) 982’s probe used the registry’s own URIs and passed for all 26 static faces on the same emulator, proving from-data decoding works there; (4) AOSP Uri.fromParts source (always OpaqueUri) plus the 982 run’s line numbers (probe passed, first select timed out) identified the test’s hierarchical URI form as the root cause; (5) the app’s UI always used registry URIs, which is why bundled fonts worked on real devices all along. The 982 static-font swap is kept: proven decode, identical rendering, provenance/contracts aligned. Whether the emulator decodes the old variable files is now unknown and moot.
## 2026-11-30 — KANTA 982 — Evidence trail for the 968-981 emulator font failure: (1) the assertion could only fire because the synchronous bundled select returned a null face; (2) the CI-APK assets verified byte-identical to git and stored uncompressed (corruption and missing entries excluded); (3) the 971-era probe proved a plain static font (Anton) decodes in under 20 ms on the same emulator class; (4) the 981 level-naming probe showed every level — weighted+variation, weight-only, plain — null for a variable face; (5) the system-font decode check passed in the same 981 run. Conclusion: the emulator's from-data builder rejects variable fonts; 982 swaps the asset set to static instances at the identical design points, keeping the full decode assertion meaningful on every runtime.

## 2026-11-30 — KANTA 981 — Production change is confined to the bundled font decode path (BundledLyricFonts.Option.load): it now tries weight+variation, weight-only and then the native face in order, because the software-rendered CI emulator image refuses weighted variable-font builds that real devices accept. The rest of the font architecture (FontStore singleton, per-URI bundled cache, synchronous bundled select/preview, custom-font worker) is unchanged.

## 2026-11-29 — KANTA 980 — The 980 commit is test and string hygiene only: no production behavior change beyond removing the orphaned Controls caption resource, so the 972-978 recovery notes remain valid.

## 2026-11-29 — KANTA 979 — why the table changed
The expectation table encodes intended validator semantics: when 972 relaxed reversed key ranges to inert, this case had to follow or CI rejects banks 972 deliberately allows.

## 2026-11-29 — Why the library became sources, and the other 973-978 calls
Presets became SoundFonts because the page's only remaining job is banks: songs, folders and imports all moved to a dedicated Imports tab, and playlists live there too — one owner per kind of thing instead of a catch-all. The four removed lyric faces (Anton "Bold Videoke", Sora "Clean Sans", VT323 "Retro LED", Lora "Classic Serif") duplicated designs already in the grid, and the grid now renders each face in its own typeface so the selection is visually distinguishable; custom font selection is a plain file picker because the bundled faces never belong in an import dialog. Shub+Idx import reads in place because a 600 MB+ blob was previously copied for no functional reason, and the singer name had to come from the idx: probing a real 47,998-song community file showed the kind-5 metadata table holds the artist list and each title record's `opaqueA` low-16 bits index it (100% in-range), which is how songbooks could always show singers. Generated keypad codes are claimed once and persisted on the row because the keypad is the calling system: a number that changes between sessions breaks the songbook and the performance flow, so import/backfill claim from `FIRST_GENERATED` and never re-derive. The interlude fix existed because `Math.max(0, index) + 1` leaked the first lyric line into the upcoming row during standby — the interlude must own the screen until the first cue. The ghosting fix existed because a fixed 450 ms dissolve outlived short lines on fast songs, so the fade window is now 60% of the line's own remaining time (80-450 ms). The 123/ABC toggle and icon-only Controls exist because the mixed 8-row keypad made every key too small; each mode now stretches only its rows to fill the pane, and an open tray takes the keypad's space rather than sharing it with the tray.

## 2026-11-28 — Why 2 GB+ SoundFont imports failed
The importer previously called the full playback loader immediately after copying a SoundFont. TinySoundFont decoded the entire PCM sample bank into a resident float buffer, so structurally valid multi-gigabyte banks failed import when that buffer exceeded the native memory budget. Import now uses the existing mmap-backed bounded structure validator only; decoding and playback-memory failure remain deferred to song playback, where the app can report that the selected bank cannot fit on the device.

## 2026-11-28 — Why bundled font selection is synchronous (971)
968–970 fixed decoding (noCompress) and load order (file-first), but the CI emulator check still timed out. A diagnostic run surfaced in the job log proved the bundled fonts decode fine and fast on the emulator (the asset stream opens; both `Builder(File)` and `Builder(AssetManager)` return a typeface in about 15 ms) and that a fresh `ThreadPoolExecutor` runs while `FontStore`'s real `select()` listener does not fire within 8 s. The failure was therefore a liveness bug, not a decode failure: `FontStore` funnels all font I/O through one worker, and a slow or stuck custom (content-URI) font load clogs that worker so every later font operation — including the default and all bundled faces, plus picker and chip previews — queues behind it forever. The fix is architectural rather than another load tweak: bundled faces are small local OFL assets, not provider I/O, so `select()` and `preview()` load them synchronously on the calling thread, keeping default and bundled selection deterministic and immune to a stuck custom-font load. Custom (provider) fonts still load asynchronously and serially on the worker.

## 2026-11-28 — Why the bundled font fallback became file-first (970)
The 968 `noCompress "ttf"` fix stores the fonts so the asset manager can map them — this
fixed the real-device symptom. 969 added a file fallback after the asset path, but ordered
asset-FIRST. On the CI swiftshader x86_64 emulator the asset `Typeface.Builder` path does not
return, and since `FontStore` uses a single-threaded pool, the fallback was never reached and
the bundled-font device check timed out. 970 reverses the order: build from a temp file first
(the proven custom-font path), fall back to the stored asset only if that fails. The loaded
face is cached, so the copy is once per face.

## 2026-11-28 — Why bundled fonts needed a file fallback (969)
The 968 `noCompress "ttf"` fix stores the fonts so the asset manager can map them — this
works on real devices. The CI emulator (API 35, x86_64, 2 cores, 2 GB, swiftshader)
still returned null from `Typeface.Builder(AssetManager, …)`, so the device check timed
out. The fix adds the same temp-file load the custom-font path already uses, and raises
the check deadline to 30 s. The font files themselves were verified valid (sfnt header)
— this was an environment/mapping limitation, not corruption.

## 2026-11-28 — Why bundled fonts failed, and the stable two-line block (968)
- **Font load root cause:** the bundled lyric TTFs were packaged deflate-compressed.
  `Typeface.Builder(assets, path)` mmaps the asset in place; a compressed entry cannot be
  mapped and the builder returns null, so `FontStore` reset to the default and the UI
  reported "could not be loaded" — for the default selection and every bundled face. The
  fix is packaging, not code: store TTFs uncompressed (`noCompress "ttf"`).
- **Two-line stability:** previously the next line drew at 0.65x, so when it became the
  sung line it grew to full size and the block re-anchored — the lines appeared to move.
  Both lines now draw at the same size with a fixed reference height, so only the
  sung-portion highlight and the cross-fade change as cues advance.
- **AAPT2 boundary:** the machine-specific AAPT2 override (ARM64 host) is kept out of
  tracked `gradle.properties` (CI failed trying to exec a local-only path); it lives in
  the ignored `local.properties` and the user-level Gradle properties.


## 2026-11-28 - AAPT2 override relocation
The override was accidentally re-committed to `gradle.properties`; moved back to `local.properties` to restore CI.

## 2026-11-28 - AAPT2 override relocation
The 958 environment fix had written the aapt2 override into tracked `gradle.properties`; commit c9c34911 had previously done the reverse for the same reason. Relocated it to `local.properties` (ignored) with the same native path, restoring the CI-hosted aapt2 for GitHub Actions while local ARM64 builds keep working.
## 2026-11-28 - Search row, mic DSP, SoundFont caps, font store (967)
The search pill was reconstructed as the Home EditText inside a presentation row rather than a mirror field, so every query safeguard stays with its owner. The mic increment keeps the existing capture owner and inserts bounded DSP in the documented order; Bluetooth input selection is best-effort and fails visibly when the platform does not honour it. The SoundFont validator was reconciled with the pinned loader's real invariants - each relaxation is paired with a loader proof and a regression fixture - and the over-strict loop guards were split from the genuine out-of-bounds rejection. The font store fix removes the aborting 1-slot queue that silently dropped selections; the failure path now toasts and resets, matching the monitor's behaviour.

## 2026-11-27 - Interlude timer (966)
G4 replaced the fixed 3 s post-song auto-advance (nextIfReserved) with a configurable interlude timer (Off/5s/10s/15s/30s). No new scheduling stack: the same autoAdvance runnable and publish() guards (queue peek, foreground, loading, current) apply, the countdown clock is one elapsedRealtime field cleared by cancelAutoAdvance(), and the UI is one HUD bar view in stageLayers (embedded stage) mirroring the sync-pill pattern.

## 2026-11-27 - Interlude typography and media (964)
Batch F reconstructed the interlude editor UI (font button, glow/shadow, marquee speed+dir, image scale, placement, video slot) and the video slot in InterludeStore + an InterludeVideoHost in StageSurface.965 (Batch G): overlays are additive configuration over the existing interlude owners (UpNextTicker, StageView visualizer, PartyAudio). Chime reuses party.trigger(DING); BGM reuses the standby loop gate. Auto-start countdown intentionally deferred.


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

## What the local test round exposed in the stage renderers (2026-11-26)

Testing on the device showed three rendering gaps the host suites could not
see. First, the **embedded** stage (the one visible under Menu) is a separate
renderer (`StagePresenterImpl` + `LyricStage`) from the fullscreen/PiP
`StageView`, and it still hardcoded the old white/gold look, so the style
editors only appeared in fullscreen. Second, the active/inactive lyric rows
**swapped vertical positions** on every line change, which the owner reported
as an eye-sear: the fix is a fixed row anchor (a reference height, not the
measured pair height) plus a cross-fade where the sung line dissolves in
place and the successor fades in. Third, the standby interlude sat over the
first sung line during the countdown; it now fades out across the countdown
window (the presenter pushes the window, the renderer owns the clock). Also
fixed in the round: the marquee used milliseconds where seconds were intended
(1000x too fast), the score celebration was stopped at the song boundary
(`startLocal` called `stopCelebration`), and the Song Title header now
includes the singer.

The Retro LED option of the font row is VT323 (peter.hull@oikoi.com), taken
from the google/fonts repository `ofl/vt323/VT323-Regular.ttf` (git blob
afa69098f15bf64849d397f133d9467486904053, OFL-1.1) into
`assets/lyric-fonts/vt323.ttf` (sha256 cf4de751ada78ceac033dbe16a687742939995
b77bc2a052ae17a4957958594d), recorded in PROVENANCE.json like every other
bundled face. The font list grows by one bundled id (`vt323-regular`); custom
SAF import is unchanged.

`soundfont.c`'s tracked-allocation budget moved from 1536 MiB to a 3 GiB
floor shared process-wide across synthesis workers. The ceiling grows to 90%
of `MemAvailable` when that is larger; it allocates nothing up front, never
changes Android heap/process limits, and every over-budget allocation remains
a failure. Large-bank memory-pressure acceptance still requires a capable
physical device.
## PiP surface showed the menu chrome (2026-11-26)

The first PiP pass only hid the utility scroll and the navigation dock, so the
floating window still contained the brand header, the key/tempo readout row
and (in portrait) the stage controls tray — the window read as a list of menu
labels around a squashed Stage. Two related gaps: entering PiP from a tab that
hides the Stage (More, Presets, ...) produced an empty window, and leaving the
app from the fullscreen Stage left the dialog pinned over the PiP window
because a Dialog is a separate window that PiP cannot host. The fix is the
`applyPipLayout` Stage-only surface described in apps/android/README.md, the
tab-forced-visible Stage pane, and `closeFullscreen()` before
`enterStagePip()` in `onUserLeaveHint`.


## Feature batch: visual editors, interlude, unified folder import (2026-11-26)

Reconstruction batch delivered on main in four commits (68060b7a, 4733ecc4,
7a3cf1d7, 66ce9492): 50/50 portrait Stage split, themed App update panel,
Picture-in-Picture keep-playing, customizable pre-song interlude (message,
size, PNG/GIF image) rendered by both stage forms, one-folder import of songs
+ background video + background photo + legacy pair, four-tab Stage & Visual
editors with a live `MiniStagePreview`, and an illustrated eight-step Help
guide. The superseded two-step IDX/BLOB picker chain was removed and its
host-test contracts moved to the unified-scan architecture. Validation:
73,285 core checks, 299 host tests, 0 lint findings, androidTest compiles;
emulator acceptance rides the next green CI run.

## Emulator acceptance: fullscreen transport counts action buttons (2026-11-25)

Tenth emulator runtime acceptance failure. The walk cleared the "no controls panel" assertion and advanced to the transport-bar check, which failed: "Fullscreen has redundant transport actions". Root cause: the check asserted the `kanta.fullscreen.play-pause` button's parent row had exactly 3 children, but the shipped fullscreen transport row also appends the artist branding as a 4th child (a `TextView`, added at the bottom-right per the "Branding sits at the bottom-right corner of the fullscreen dock" comment in `MainActivity`). The assertion's intent is "no redundant transport *actions*", and the branding label is not an action. Fix (test-side): count only `Button`-typed children (restart, play/pause, next) and assert that equals 3, rather than asserting a fixed total child count. App unchanged (73,285 core; androidTest compiles; 299 Python green).

## Emulator acceptance: fullscreen has no Stage Controls panel (2026-11-25)

Ninth emulator runtime acceptance failure. The walk had cleared the embedded Stage Controls (the pad tag fix worked) and advanced to the fullscreen path, which failed: the fullscreen Stage Controls anchor was not a visible "Controls" button. Root cause: the shipped fullscreen design has no controls panel — `StageDialog` calls `setStageControlsExpanded(null)` (commented "the fullscreen Stage stays free of the persistent controls") and the `MainActivity` constructor sets `fullscreenControls = null`. The emulator check, written against the private line, still expected `kanta.fullscreen.controls` to be a visible "Controls" button, contradicting the shipped implementation. Fix (test-side): replace the `stageChromeButton` anchor assertion with an explicit negative check that `kanta.fullscreen.controls` is absent from the fullscreen dialog, then keep the existing transport and close-button assertions. Removed the now-unused `stageChromeButton` helper. App unchanged (73,285 core; androidTest compiles; 299 Python green).

## Emulator acceptance: Stage Controls pad tag mismatch (2026-11-25)

Eighth emulator runtime acceptance failure: "Stage Controls did not expose pad 0". A diagnostic run (f403ddc4) dumped the panel tag tree to logcat (KANTA_RUNTIME): all 8 pads were present as Buttons under kanta.stage.pad.0..7, so the app was correct. Root cause: the check derived child tags as controlsTag + ".pad.N" = kanta.stage.controls.pad.0, but the app tags from the bare stage prefix (kanta.stage.pad.N, kanta.stage.control.X; only the panel carries .controls). The onCreate queue shortcut had already proven the app scheme at runtime (kanta.stage.control.queue). Fix: derive the child prefix from controlsTag with the .controls suffix removed (embedded and fullscreen). No app change; the diagnostic dump stays for future failures.

## Emulator acceptance: Stage Controls bounds check polled after layout (2026-11-25)

Seventh emulator runtime acceptance failure: the below-stage bounds assertion executed synchronously inside the same main-thread runnable that opened the panel, i.e. before the layout pass that `setVisibility(VISIBLE)` schedules, so `getGlobalVisibleRect` returned stale geometry. The assertion is unchanged but is now polled with `await` (`stageControlsBelowStage`, 50 ms / 15 s) between open and collapse; `checkStagePartyPads` was split into open / verify-content / collapse helpers so the instrumentation thread can interpose the poll. The fullscreen-panel path is unchanged.

## Emulator acceptance: Stage Controls geometry aligned with shipped layout (2026-11-24)

Sixth emulator runtime acceptance failure: `checkStagePartyPads` still encoded the pre-v34 expectation that the embedded Stage Controls panel is a FrameLayout child inside the Stage bounds. Both shipped lines (private and public) place the panel as a sibling below the Stage pane (`main.addView(embeddedControls)`) — enforced by the host test `test_stage_controls_sit_below_stage_never_on_it_or_in_keyboard` — so the emulator check was stale, not the app. The check now asserts the shipped geometry (panel below the Stage, never covering it) while keeping the pad exposure, labeled-control, and translucency assertions. App layout unchanged.

## Emulator runtime acceptance: settings volume spec (2026-11-24)

The emulator walk (first full execution of the v35+ line) reached the settings check and found stale test expectations: the music volume slider moved to Voice & Scoring (removed Sound & Mix section), so `hasSettingsWithoutDuplicateControls` no longer requires `kanta.settings.music-volume` on the Settings page; the slider accessibility/persistence check now opens Voice & Scoring, runs the check, and returns to the settings group. The duplicate-control assertions (no key/tempo/voice/intermission/background controls on Settings) are unchanged. This matches the shipped product shape; the test had never executed before (instrumentation was compile-only until CI emulator acceptance started running).

## Search-results dock overlaps Stage (2026-11-24)

Third emulator runtime acceptance failure. `assertPersistentStage` requires every lower panel to sit below the Stage, but the search-results dock is a persistent overlay on the Stage, so the geometry check failed. The app design is correct (the dock is intentionally layered over the Stage); the test now exempts `kanta.stage.search-results` from the overlap invariant.

## Compact landscape Home: queue card hidden from construction (2026-11-24)

Second emulator runtime acceptance failure. `CompactLandscapeChecks.testHome` requires the
queue card (`kanta.home.reservations`) to be `GONE` on a compact landscape Home **before the
first measurement** — but `HomeScreen` only applied the landscape `GONE` inside `onMeasure`,
and the test constructs the screen and checks visibility before laying it out. The app fix:
the constructor now applies the same rule (`!lookupDocked && landscape => GONE`), so the view
never shows the duplicate card in any state. The docked lookup mode (which intentionally shows
the card) is untouched because it sets its own visibility when docking.

## Compact landscape Home: queue card hidden from construction (2026-11-24)

Second emulator runtime acceptance failure. `CompactLandscapeChecks.testHome` requires the
queue card (`kanta.home.reservations`) to be `GONE` on a compact landscape Home **before the
first measurement** — but `HomeScreen` only applied the landscape `GONE` inside `onMeasure`,
and the test constructs the screen and checks visibility before laying it out. The app fix:
the constructor now applies the same rule (`!lookupDocked && landscape => GONE`), so the view
never shows the duplicate card in any state. The docked lookup mode (which intentionally shows
the card) is untouched because it sets its own visibility when docking.

## Compact keypad backspace icon — first CI emulator execution (2026-11-24)

The consolidated tree reached a point where the Android validation workflow could run its
emulator runtime acceptance for the first time on v35+ code (all earlier main runs died at the
doc-sync gate). The run crashed on `InlineKeyboardChecks`: "Backspace must have a visible
icon and a spoken label". The private-line `InlineKeyboard` rendered Delete as text-only
(`icon=0`), while the same-line check requires the compact row to show an icon plus the spoken
label — a pair that had never been executed (no emulator in the local environment, and the
private line never went through CI). Fix: `setCompact(true)` now sets the `kanta_menu_back`
glyph as the Delete key's foreground and clears the DEL text; `setCompact(false)` restores
the text and clears the foreground. The content description ("Delete one character") is set
once at construction and is unchanged. The test was not weakened; the app now satisfies its
accessibility intent. Diagnosis path: the job log only records "Process crashed"; the exact
assertion comes from `android-logcat.log` inside the run's `android-reconstruction-checks`
artifact (FATAL EXCEPTION section).

## Android CI AAPT2 portability fix (2026-11-24)

After the consolidation moved the working v38 tree to `main`, the Android validation run
failed in `:app:processDebugResources` on the runner with "Specified AAPT2 executable does
not exist: /opt/kanta-local/aapt2". The cause was a machine-specific workaround committed in
`apps/android/gradle.properties` (`android.aapt2FromMavenOverride=/opt/kanta-local/aapt2`),
added for one local build environment; the path does not exist on GitHub runners, and every
AAR resource transform failed. The override line is removed from the tracked file; CI now
uses the AAPT2 that AGP resolves from Maven (the historical CI behavior), and local builds
that need a pinned AAPT2 pass `-Pandroid.aapt2FromMavenOverride=...` on the command line
(`build-private-apk.sh` already does). Rule going forward: no machine-specific tool paths in
tracked build files; `local.properties` stays untracked and gitignored as before.

## Android bundled legacy key library — owner decision (2026-11-24)

Supersedes the runtime-only import key candidate. The owner distributes the
`shubidx`/`shubblob` pair publicly and treats KANTA as the player for it, so the
app now carries the unlock material: `legacy-import-keys.txt` in main assets holds
the real v1 key/IV plus a labeled `PLACEHOLDER` slot for a future container
version. `MainActivity` submits every real table entry in order; the controller
probes each candidate with `LegacyFileContainerImporter.probeKey` (one record
decode, non-consuming) before the full import, consumes the match, clears the rest,
and offers the masked manual-entry dialog when nothing matches. Manually entered
keys remain runtime-only. The `privateLegacy` variant keeps its label/updater
behavior and optional external asset override; the local build script no longer
passes the override. Recorded consequence: the container AES layer is obfuscation,
not a gate — the only remaining secret is that the container files stay out of the
repository. See [ownership contract](ARCHITECTURE.md#android-bundled-legacy-key-library)
and [validation scope](TESTING.md#android-bundled-legacy-key-library).

## Android v35 public Stage and Menu port (2026-11-23)

Public main previously still had the `KantaControlDeck` and a separate Search
screen, plus the older popup-style Stage Controls. v35 ports the retained
private v34 candidate to public main: the deck and standalone Search screen are
removed, the persistent Stage presenter is the single owner, and `MainActivity`
uses `MenuSurface` for top-level and submenu pages. The new `StageControlsPanel`
expands below the Stage with all Party Pads visible and labeled icon rows for
the other actions. `Party Pads` is a Menu page; `Stage & Visual` owns the
separate photo and video tabs; the welcome artwork now has the landscape
composition in `drawable-land-nodpi`.
The private `legacy-import-key.bin` asset is not part of this public port; the
`privateLegacy` Gradle variant and its CI guards are unchanged and remain
local-only. The owner-supplied `score-celebration.mp3` is recorded in
`party/SOUND_LICENSES.txt` and `apps/android/THIRD_PARTY_NOTICES.md` as
owner-licensed for public distribution.
## Android paired legacy importer inflater repair — 2026-11-16

The paired-container path had a second inline raw-DEFLATE loop separate from
`MkmdDecoder`. It broke only when `needsInput()` became true. A stream that
requested a preset dictionary or otherwise returned zero without needing input could
loop forever; exceptions and size-overrun failures also skipped `Inflater.end()`.
The path now rejects every no-progress state and releases native inflater state in
`finally`. The regression injects a dictionary-required stalled inflater, enforces a
two-second completion bound, and checks that cleanup ran. No accepted format, index
mapping, key handling or valid payload behavior changed.

## Android pinned browser transport close-race repair — 2026-11-16

A bridge request could pass the initial `closed` check, then race with screen teardown
calling `shutdownNow()`. The executor could reject the later submission. The repair
centralizes submission in a pure-Java helper, catches the expected rejection, releases
the busy latch and discards the late request. Teardown also clears the latch while
disconnecting active connections. Regression coverage exercises both rejected and
accepted executor submissions through the framework-free core runner. No pairing
protocol, TLS trust, permission or public command behavior changed.

## Website download status contract repair — 2026-11-16

The previous status-bar validator still required the legacy global
`signInRequired: true` flag and Actions-artifact URLs. The active publisher had moved
new downloads to public GitHub Release assets and set the shared flag false, while the
older iOS entry still used an Actions artifact. Both status bars therefore failed
closed even though the visible page links were valid. The contract is now per platform:
Release URLs must match the record's source-SHA tag suffix and expected APK/IPA
filename; Actions URLs must match that platform's packaging run and artifact IDs.
The current manifest records Android as public and the iOS Actions artifact as
sign-in protected. The publisher must keep the iOS URL on the exact packaging run and
artifact ID; the workflow does not upload an IPA Release asset. No package bytes or
production release were changed by this repair.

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
## Landscape mode and camera rotation lifecycle (2026-11-16)

- `MainActivity.onCreate()` initializes `lastOrientation`, so the first configuration
  change is not skipped.
- `onConfigurationChanged()` passes `newConfig.orientation` to `buildWindow(int)`
  instead of reading potentially stale resource configuration.
- Camera rebind checks the exact previous target with `CameraStage.ownsSurface`. Only the
  primary `StagePresenterImpl` is moved to its replacement; fullscreen/external
  `StageSurface` targets remain owners during primary rotation.
- `RuntimeChecks` also verifies non-primary target preservation and refreshes its persistent
  stage identity baseline only when `lastOrientation` changes. Navigation within an
  orientation still requires the same stage view. Physical-device rotation remains separate.

---
## Now Playing divider removed & scroll fade (2026-11-13)

Removed the stray `|` divider between Key and Tempo columns in `KantaNowPlayingScreen`. Added a 24 dp vertical fading edge to the main `ScrollView` in `MainActivity` so content fades into the floating bottom dock.

## Current Android layout status — published preview

PR [#202](https://github.com/usermalik20-del/Kanta-reborn/pull/202) merged as `df87c03a4c11d6fee6ba514334bb940e651b2d92`. Exact-head
[PR validation](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/43328747178) and post-merge
[Android validation](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/43331249690) passed build/lint, 55,735 core checks
and 555 emulator checks. Home and playback screenshots were reviewed after the fixes.
The code-introduction/first-publication evidence below is immutable; later docs-only
rebuilds may have a newer packaging source. Use the [download page](https://kanta-public.vercel.app/android)
for the latest package rather than treating this evidence tag as a moving latest link.
The [publisher](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/43332183448) verified the signed APK and published
[`v0.10.0.845-preview-df87c03a`](https://github.com/usermalik20-del/Kanta-reborn/releases/tag/v0.10.0.845-preview-df87c03a);
[website deployment](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/43332262432) succeeded.
This supersedes the local/pending status in the dated candidate notes below.
Physical-device, large-text/rotation, long-session and actual external-display acceptance
remain open; independent review workers did not return a usable review.

## K1 closed — distinct monitor effects (2026-11-11)

Small Room and Concert Hall have distinct tuning; legacy Room and Hall values remain
unchanged. Added all-pairs impulse-response regression coverage in the existing
framework-free core runner, preserving its reset and bounded-output checks. This is a
verified code/test repair on `dead199a1c31839fe955c5b6445a8e3a2c72a854`: [Android validation](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/42994654674) passed build/lint, 55,262 core regression checks and 430 emulator checks. No physical listening, signing, publication or device acceptance is implied.

## Bundled standby selection reload repair (2026-11-10)

Run `42797615517` compiled the lifecycle/frame-callback repair but correctly failed
runtime acceptance. Further tracing found that `restoreStage()` wrote
`bgv_default.video`, then `StageMediaStore.load()` rejected it because its validation
accepted only SHA-256-named imports. The store now also accepts exact bundled catalog
IDs with the `.video` suffix and requires the file to exist; arbitrary filenames,
unknown IDs and path traversal remain rejected. Startup scenic initialization no longer
replaces an already-restored non-scenic selection.

Runtime checks now explicitly reload the persisted video selection and check the BGV
source/texture before waiting for actual frame updates, giving actionable failures.
The new source-contract regression fails against the old filename validator and passes
with this repair. Exact-head emulator acceptance is still required; no release or merge
has been performed.

## Android standby video lifecycle and truthful runtime evidence (2026-11-10)

Follow-up to the ordering repair in PR #192: `MainActivity.onStart()` now registers
its session listener (which synchronously creates the primary stage) before activating
visuals. Previously the first-launch activation saw a null presenter and left the newly
created `BackgroundStage` inactive, so it never prepared standby video. Existing
stop/start and fullscreen visibility ownership remain unchanged.

Standby live-frame evidence now advances only from `TextureView.onSurfaceTextureUpdated`
in the embedded and fullscreen renderers, not from playback or UI refresh timers.
The embedded renderer gates notification on active BGV media; the fullscreen renderer
requires an active foreground prepared player. Frozen/absent video cannot pass merely
because a timer runs. Playback, queue and media selection stay controller-owned.

The Android emulator runtime step is now blocking: instrumentation failure fails the
job. Diagnostic collection and artifact upload retain `if: always()` so failures still
preserve logs and available artifacts. This supersedes the historical non-blocking
runtime-step description below; no signing, merge or publication authority is changed.

Three source-contract regression guards failed before this repair and pass afterward:
first-launch activation order, actual-texture frame evidence, and CI failure propagation.
Local static/Python checks are not emulator acceptance; exact-head CI must prove the
standby assertion and all nineteen UI captures before claiming runtime verification.

## Runtime evidence regression: standby checks ran before the stage was resolved (2026-11-10) — fixed

The Android emulator run attached to merge commit `818a73f` produced **one screenshot**
(`browser-remote.png`) instead of the nineteen UI captures the artifact list declares. It
happened because a check introduced in that same commit ran before the view it inspects was
assigned, so the instrumentation process crashed on its first assertion — before the first
`capture()` call — and every acceptance step downstream was skipped.

### Root cause

`RuntimeChecks.onStart()` called `stageStandbyChecks()` three lines **above** the statement
that assigns `persistentPrimaryStage`. That helper reads the field directly:

    View stage = persistentPrimaryStage;
    check(stage != null, "Standby check needs the persistent stage");

so it threw `AssertionError: Standby check needs the persistent stage` on the main thread.
Logcat confirms the failure and the stack:

    E AndroidRuntime: FATAL EXCEPTION: main
    E AndroidRuntime: Process: ph.kanta.reborn, PID: 3001
    E AndroidRuntime: java.lang.AssertionError: Standby check needs the persistent stage
    E AndroidRuntime:   at ph.kanta.reborn.RuntimeChecks.check(RuntimeChecks.java:34)
    E AndroidRuntime:   at ph.kanta.reborn.RuntimeChecks.lambda$stageStandbyChecks$252(RuntimeChecks.java:1280)

`adb shell am instrument` then reported `INSTRUMENTATION_RESULT: shortMsg=Process crashed.`,
`tools/run-android-runtime.py` raised *"Runtime instrumentation did not report acceptance"*,
and the screenshot loop after it never ran.

### Why CI still showed green

The step *"Android emulator runtime checks"* carries `continue-on-error: true`
(`.github/workflows/android-validation.yml:167`), so the job and the run still concluded
`success`, and the artifact step uses `if: always()`. The evidence directory therefore
uploaded with the log, the two APKs, lint reports and `browser-remote.png` while silently
missing every UI screenshot. For comparison, run `798` on `6fd4b0a8` (before this work)
logged `KANTA runtime: 416 checks passed` and read all nineteen captures.

### Fix

`RuntimeChecks.onStart()` now resolves `persistentPrimaryStage` and calls
`assertPersistentStage(null)` **first**, then runs `stageStandbyChecks()`, then
`capture("home_dashboard.png")`. Order matters because the standby assertions inspect the
resolved view rather than looking the stage up themselves. The redundant
`await(() -> session.stageReady, ...)` that preceded the call was removed; `stageReady` is
already awaited at line 108.

### Regression guard

`tools/tests/test_android_runtime_runner.py` gains
`test_standby_checks_run_after_the_stage_view_is_resolved`, which asserts that the
`persistentPrimaryStage` assignment appears before `stageStandbyChecks();` inside `onStart()`,
and that both standby helpers still read the field. Verified by reintroducing the original
ordering: the test fails, and passes again once the fix is restored.

### Consequence for the release page

The `00000` standby stage, the live-BGV frame counter and the control deck are still only
*statically* verified on this source. The emulator evidence for them must be re-collected from
a green run after this fix; until then the website must not present those captures as
existing. The site copy already states that the standby stage and control deck are asserted by
emulator checks without claiming screenshots, which remains accurate.

## Website: feature copy resynced with the current preview (2026-11-10) — local candidate

The public site's feature pages had drifted from the app. They described the build at
`6db012c3`, 182 commits behind `main`, and several features that shipped since were absent
from every page. This pass re-anchors the copy to the current source without overclaiming.

### What was stale
- `apps/web/features.html` still cited `6db012c3` for its "Android karaoke stage preview"
  section and listed no feature newer than the SPICE pitch work.
- `apps/web/android.html` headed its release notes "New in this preview (source 35bf48b)",
  a revision that is neither the published build nor the current source. The download
  section above it is correct and generated by `tools/publish-platform-download.py`.
- The Home page, the features table and the how-to guide did not mention the standby stage,
  the bundled background video, the control deck, on-stage QR pairing or the one-tap
  FluidR3 GM download.
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

### Features now documented (each verified against source first)
- **Standby stage** — `stage/StagePresenceOverlay.java`: the `00000` prompt, `KARAOKE READY`
  badge and hint, visible only while nothing is playing.
- **Bundled background video** — `BundledBgvCatalog.java` ships five clips; auto-shuffle
  defaults on with a 300 s interval (`SettingsStore.getBgvAutoShuffle`, `getBgvShuffleInterval`).
- **Control deck** — `ui/KantaControlDeck.java`, opened from the header word mark
  (`kanta.header.logo` -> `toggleControlDeck`), with the master volume dial and 22 controls.
- **On-stage QR pairing** — `MainActivity.kantaConnect()` renders the Kanta-Connect QR on the
  persistent stage; address and code stay separately copyable.
- **FluidR3 GM download** — `SessionController.downloadFluidR3GM()`, ~140 MB with progress and
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
  a skip when the bank already exists.

### Claims checked and left unchanged
The comparison table's existing statements were re-verified rather than rewritten: companion
encryption (KCP1 AES-GCM, `core/CompanionProtocol.java`), the pairing-code and session TTLs
(5 and 10 minutes, `CompanionControl.java`), the five score bands (`ScoreResultTier.java`), the
ten scenic presets, the eight party pads, the ten monitoring names, the ten scenic clip
descriptors with no in-app picker (`ScenicCatalog.BUILT_IN`, 10 entries, no UI caller for
`downloadScenic`), and the SPICE model hash and TFLite runtime, which are unchanged and still
match `assets/spice.tflite`.

### Sitemap
`lastmod` for `/`, `/android`, `/guide` and `/features` advanced to 2026-11-10; no route was
added or removed, so the guard's route set is untouched.

## Android: karaoke-rooted UI, stage standby, and incremental versions (2026-11-09) — local candidate

Fixes real-world UI ambiguity across the Android app, keeps the product unmistakably a karaoke
app, makes the empty stage look like a karaoke machine waiting for a selection, and stops every
preview release from sharing one version.

### Stage standby is karaoke, not wallpaper
- New `stage/StagePresenceOverlay.java`: when no song is on the stage it draws a hardware-remote
  style `00000` song-code prompt, a pulsing `KARAOKE READY` badge, an animated equaliser, and the
  single instruction "Enter a song code to sing / or find a song in Sing".
- `StagePresenterImpl` adds it directly above `BackgroundStage` and below every functional overlay,
  and binds it from the truthful empty-playback state (`session.current == null && !isPlaying`), so
  live lyrics, countdown, score and search always win.
- The background is the bundled BGV video, so the standby stage is moving video rather than a
  frozen still. `StagePresenceOverlay.liveFrame()` publishes a monotonic counter that only advances
  while a BGV `TextureView` is attached, available and the visual layer is active — the runtime
  check proves the standby stage is showing captured video, not a wallpaper.
- `stage/LyricStage.java` gained `setStandby(boolean)` and no longer paints a placeholder over the
  standby card. Its own placeholder is now the truthful "No timed lyrics for this song" (only
  reached when a song IS loaded but has no timed cues).
- `StageSurface` (fullscreen/external stage) shows the same standby card and reports live frames.
  `StageView` gained `setStandbyMode(boolean)` so the legacy "Your music. Your stage." /
  "Reserve your next song in CONTROL" copy cannot stack over the standby card.

### The app says karaoke
- Top app header now carries the brand block that used to sit on the dashboard: the KANTA wordmark
  with the `SING MORE. TOGETHER.` tagline, plus Help. The baybayin subtitle (`KANTA · ᜃᜈ᜔ᜆ`) and the
  second in-dashboard logo/tagline were removed, so there is exactly one brand lockup on screen.
- The header logo (`kanta.header.logo`) still toggles the control deck.

### Ambiguity and consistency fixes
- `InlineKeyboard`: `CLR`/`RES` became the standard ⌫ (backspace) and `OK`, on both the numeric and
  letter layouts.
- Search/keyboard toggles read `Letters` / `Numbers` instead of the cryptic `ABC` / `123`
  (Home and the Search destination). The decorative magnifier no longer advertises itself as an
  unlabelled image; it is described as "Search".
- Home typing now opens the real Search destination with the term applied (`pendingSearchQuery`)
  instead of silently driving a stage overlay. Search is a proper destination with back navigation,
  and nothing is layered over the karaoke standby stage.
- Mic & Voice: status and action can no longer contradict. A requested-but-unconfirmed capture
  reads "Starting microphone…" with a "Starting…" button, not "Microphone off" above "Turn on
  microphone".
- Queue: the empty state reads "Queue is empty. Add a song to start your karaoke set." and the
  action is "+ Add Songs to Queue".
- Now Playing: one truthful empty state — the `Nothing playing` headline plus `Reserve a song to
  begin`, with the lyric area showing "KANTA Karaoke · your stage is ready" instead of a competing
  "No timed lyrics loaded".
- Pitch & Tempo: the non-interactive monospace `♭♭ ♭ 0 ♯ ♯♯` row became a readable semitone legend
  ("Semitone scale · ♭♭ lower · 0 original · ♯♯ higher") so it no longer reads as tiny controls.

### Incremental versions
- `apps/android/app/build.gradle` no longer freezes `versionName` at `0.10.0-reconstruction`.
  `versionCode` keeps the CI allocation (bounded `kantaVersionCode`, workflow run number) and
  `versionName` is now derived from the same allocation:
  `<kantaVersionBase>.<versionCode>-preview` (base stays on the current line, default `1.0.0`), with
  `-PkantaVersionName` available to pin an exact name. Shape stays inside the published
  `[A-Za-z0-9.+-]{1,64}` rule enforced by `UpdateManifest` and `tools/prepare-update-feed.py`.
- Result: every published preview now has a distinct `versionName` and therefore a distinct
  durable release tag (`v<version>-preview-<sha8>`), instead of all sharing `v0.10.0-preview-*`.
- `tools/verify-ota-publication.py` is unchanged: it still pins `versionCode` to the CI allocation
  and requires strictly increasing versions and descendant source history.

### Validation
- Local guards: java-structure (146 files), android workspace contract 55/55, product branding 4/4,
  companion interface, ios presentation contract, verify-website, verify-test-layout, and the
  161-test Python suite — all PASS.
- Not run here: Android compile/lint, emulator `RuntimeChecks`, iOS build, signing, deployment.

## Android: Kanta-Connect QR Code on Stage (2026-11-09)

Moved Kanta-Connect pairing QR code from an AlertDialog to the persistent karaoke stage overlay:
- `StagePresenter` interface gains `showKantaConnectQR`/`hideKantaConnectQR` with `KantaConnectQRInfo` data class
- `StagePresenterImpl` adds a `QrCodeView` overlay on the stage with host address, QR code, and grouped pairing code
- `MainActivity.kantaConnect()` now calls `stagePresenter.showKantaConnectQR()` instead of showing an AlertDialog
- Tap the stage overlay to dismiss; hosting continues until "Stop Kanta-Connect"
- Auto-hides on playback start (`prepare()`/`stopPlayback()`) and when Kanta-Connect is stopped
- `RemoteStatusView` on stage reflects ADVERTISING/CONNECTED/DISCONNECTED state
- Uses existing `QrEncoder` (byte mode, ECC level M, versions 1-10) and `QrCodeView` (4-module quiet zone, integer module scaling)
- Enables scan-to-pair workflow with Kanta-Connect phone app — no manual 32-char code entry needed

<!-- Documentation sync: 2026-11-09 -->
## Android: Fix FluidR3 GM Download String Literal (2026-11-09)
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

Fixed unclosed string literal in SessionController.readAssetText():
- Fixed '\\n' escape sequence for newline in StringBuilder
- Required by Java compiler for proper string literal escaping
- SessionController now compiles correctly with downloadFluidR3GM()
## Android: Fix FluidR3 GM Download Compilation (2026-11-09)
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

Fixed FluidR3 GM SoundFont download compilation errors:
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
- Moved full downloadFluidR3GM() logic from MainActivity to SessionController
- MainActivity now delegates via session.downloadFluidR3GM()
- Added formatBytes() and readAssetText() helper methods to SessionController
- Kept FLUIDR3_GM_NAME constant in MainActivity for UI display
- Fixes 'cannot find symbol' errors for io, repository, main, FLUIDR3_GM_SIZE, FLUIDR3_GM_URL, FLUIDR3_GM_LICENSE
- Download logic uses session's io executor, repository, and main handler
- Progress updates via session.message and publish()
- Validation with NativeSoundFont.open() before saving
- License file (fluidr3gm-license.txt) saved alongside SoundFont
## Android: Add FluidR3 GM Download to SessionController (2026-11-09)
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

Added downloadFluidR3GM() method to SessionController:
- Downloads FluidR3 GM SoundFont from official fluidsynth mirror (ftp.osuosl.org)
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
- Visual progress: percentage + bytes downloaded (updates session.message)
- Validates with NativeSoundFont.open() before saving
- Saves license file (fluidr3gm-license.txt) alongside SoundFont
- Not shipped with app - downloaded on demand to user's local media folder
- Reuses existing import progress UI (session.message + publish())
- Delegated from MainActivity via session.downloadFluidR3GM()

This refactoring fixes 'cannot find symbol' errors by moving download logic to SessionController where io, repository, and main are accessible.
The Android 12 download report showed a certificate trust failure before either
OSUOSL file could be read. The candidate adds only the OSUOSL chain’s public root
for that exact host, without changing download sources or weakening HTTPS.

## Android: Move FluidR3 GM Download to SessionController (2026-11-09)
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

Refactored FluidR3 GM download logic from MainActivity to SessionController:
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
- Fixes 'cannot find symbol' errors for io, repository, main variables
- MainActivity now delegates to session.downloadFluidR3GM()
- Keeps FLUIDR3_GM_NAME constant in MainActivity for UI display
- Download logic uses session's io executor, repository, and main handler
- Progress updates via session.message and publish()
- Validation with NativeSoundFont.open() before saving
- License file (fluidr3gm-license.txt) saved alongside SoundFont
## Android: Fix MainActivity Syntax Errors (2026-11-09)

Fixed two compilation errors in MainActivity.java:
1. 'else' without 'if' - moved "Download FluidR3 GM" button outside the for loop in mySet()
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
2. Unclosed string literal in readAssetText() - fixed newline escaping (\\n)

Both fixes address Android build compilation errors that were causing CI failures.
## Android: FluidR3 GM Download Option (2026-11-09)
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

Added FluidR3 GM SoundFont as downloadable option in My Set → SoundFonts:
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
- Button "Download FluidR3 GM (~140 MB)" appears after listed SoundFonts
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
- Downloads from official fluidsynth mirror (ftp.osuosl.org)
- Visual progress: percentage + bytes downloaded (updates session.message)
- Validates with NativeSoundFont.open() before saving
- Saves license file (fluidr3gm-license.txt) alongside SoundFont
- Not shipped with app - downloaded on demand to user's local media folder
- Reuses existing import progress UI (session.message + publish())
## Blog Expansion: 15 Substantial Articles + Fixed 404 (2026-11-08)

Fixed 404 on `/blog/converting-karaoke-files-ffmpeg-tools` — the article was defined in blog.js but the HTML file was never created. Now all 15 blog posts have actual HTML files.

Updated all readTime values from inflated "10-18 min read" claims to accurate estimates (2-7 min read) based on actual word counts.

Expanded all 5 original stub articles (200-300 words) to substantial pieces (600-1100 words) with tables, code examples, and actionable guidance.

Created 9 missing articles referenced in blog.js:
- soundfont-bank-size-vs-quality
- karaoke-songbook-export-sharing-privacy
- external-display-hdmi-airplay-karaoke
- microphone-selection-karaoke-recording
- tinysoundfont-android-midi-engine
- karaoke-party-effects-intermission-music
- organizing-karaoke-files-metadata-tagging
- pitch-correction-vs-pitch-training
- encrypted-companion-control-android

Updated blog.js with correct category counts (3, 2, 2, 3, 3, 3) and accurate readTime per post.
Updated blog/index.html category card counts to match.
Updated sitemap.xml with all 15 blog article URLs + 6 category pages.
Fixed vercel.json to use clean static category pages (cleanUrls compatible).


## Static Category Pages (2026-11-08)

Created static HTML files for all 6 blog category pages:
- `/blog/category/file-formats/index.html`
- `/blog/category/soundfonts/index.html`
- `/blog/category/stage-setup/index.html`
- `/blog/category/vocal-practice/index.html`
- `/blog/category/library-management/index.html`
- `/blog/category/technical-deep-dives/index.html`

Each page includes the blog index JavaScript and filters posts by category. This bypasses Vercel rewrite limitations for category deep-links.

Simplified vercel.json to only handle blog index rewrites.


## Vercel Routes Regex for Categories (2026-11-08)

Switched to legacy `routes` with regex for category rewrites:
- `^/blog/category/.*$` → `/blog/index.html`
- `^/blog$` and `^/blog/$` → `/blog/index.html`

Legacy `routes` supports full regex in `src`, unlike `rewrites` which only allows wildcards at end. Kept `rewrites` for blog index (cleanUrls compatible). Category regex evaluated after cleanUrls redirect.


## Vercel Rewrites :slug** Pattern (2026-11-08)

Changed rewrite pattern to Vercel's valid `:slug**` syntax:
- `/blog/category/:slug**` → `/blog/index.html`

`:slug**` matches zero or more path segments (including `/`), valid at end of pattern. Handles cleanUrls trailing-slash redirect automatically.


## Vercel Rewrites Glob Pattern (2026-11-08)

Changed rewrite pattern to Vercel's glob syntax:
- `/blog/category/*` → `/blog/index.html` (matches any path under /blog/category/)

Vercel rewrites support `*` wildcard (matches any characters except `/`) and `**` (matches including `/`). Using simple glob pattern instead of `:param*` named parameter syntax.


## Vercel Rewrites Only for Blog (2026-11-08)

Simplified to rely on `rewrites` + `cleanUrls: true`:
- `/blog/category/:slug*` → `/blog/index.html` (category deep-links)
- `/blog` and `/blog/` → `/blog/index.html` (blog index)

Removed conflicting `routes` entries. cleanUrls handles trailing slashes; rewrites evaluated after cleanUrls redirect per Vercel docs.


## Vercel Routes-Based Category Rewrites (2026-11-08)

Added legacy `routes` entries for blog category rewrites as fallback:
- `^/blog/category/(.*)$` → `/blog/index.html`
- `^/blog/category/(.*)/$` → `/blog/index.html`

This uses Vercel's legacy routing which is evaluated after rewrites and may catch requests that rewrites miss due to cleanUrls redirect timing.


## Vercel Rewrites Pattern Fix (2026-11-08)

Changed rewrite pattern from regex `(.*)` to Vercel's native `:slug*` syntax for category routes:
- `/blog/category/:slug*` → `/blog/index.html`
- `/blog/category/:slug*/` → `/blog/index.html`

Vercel rewrites use named parameter syntax (`:param*`) not regex capture groups.


## Vercel Rewrites Final Fix (2026-11-08)

Re-enabled `cleanUrls: true` for automatic .html stripping on article routes. Added both slash variants for category rewrites:
- `/blog/category/(.*)` → `/blog/index.html`
- `/blog/category/(.*)/` → `/blog/index.html` (handles cleanUrls trailing-slash redirect)

This allows both article deep-links (`/blog/article-slug`) and category deep-links (`/blog/category/topic`) to work simultaneously.


## Vercel Rewrites CleanUrls Fix (2026-11-08)

Disabled `cleanUrls: true` in vercel.json to prevent trailing-slash redirects from interfering with blog category rewrites. Rewrites now use simple regex pattern `/blog/category/(.*)` → `/blog/index.html` for reliable deep-linking to category views.


## Vercel Rewrites for Blog Routes (2026-11-08)

Updated vercel.json with `rewrites` section for proper SPA-style routing:
- `/blog/category/:slug*` → `/blog/index.html` (handles `/blog/category/file-formats`, etc.)
- `/blog` and `/blog/` → `/blog/index.html`

Rewrites are evaluated before cleanUrls redirect, fixing 404s on category deep-links.


## Vercel Rewrites for Blog Category Routes (2026-11-08)

Added Vercel route rewrites to handle client-side blog category URLs:
- `/blog/category/*` → `/blog/index.html` (handled by blog.js)
- `/blog` and `/blog/` → `/blog/index.html`

Created `/blog.js` with:
- Client-side category filtering via history.pushState
- popstate handling for browser back/forward
- Dynamic posts grid rendering from blogPosts array
- URL-aware initial render (reads category from pathname)
- Active category highlighting

This enables deep-linking to category views like `/blog/category/file-formats` without 404s.


## Blog Index Full Restoration (2026-11-08)

Restored complete blog index with all sections:
- 6 category cards (File Formats, SoundFonts, Stage Setup, Vocal Practice, Library Management, Technical Deep Dives)
- Dynamic posts grid rendered by blog.js with 5 initial articles
- Newsletter signup form
- Schema.org Blog JSON-LD structured data
- Reveal animations with IntersectionObserver

This completes the blog system deployment for AdSense "Low value content" remediation.


## Blog System Addition (2026-11-08)

Added a comprehensive blog/guide section to address AdSense "Low value content" rejection:

**New files:**
- `apps/web/blog/index.html` — Blog homepage with 6 categories, newsletter, dynamic posts grid
- `apps/web/blog.css` — Complete styling for blog index, article pages, categories, related posts
- `apps/web/blog.js` — Client-side rendering for posts grid, category filtering, reveal animations
- 5 substantial articles (10-18 min read each):
  - `apps/web/blog/midi-kar-mp3-wav-karaoke-file-formats-explained.html`
  - `apps/web/blog/choosing-the-right-soundfont-for-karaoke.html`
  - `apps/web/blog/building-your-personal-karaoke-library.html`
  - `apps/web/blog/spice-pitch-estimation-how-it-works.html`
  - `apps/web/blog/vocal-practice-techniques-pitch-training.html`

**Integration:**
- Added "Blog" link to main navigation on all 11 pages
- Blog preview section on homepage with 6 article cards
- Updated `sitemap.xml` with all blog routes (index, 5 articles, 6 categories)
- Updated `tools/verify-website.py` validation for blog subdirectory routes

**Purpose:** Provides authentic, high-quality karaoke expertise content beyond app downloads to meet AdSense quality guidelines.

## Android home hero greeting/tagline removed (2026-11-07)

The Home hero (dynamic greeting + `Music brings people together.` tagline banner) was an awkward duplicate of the KANTA header `SING MORE. TOGETHER.` shown directly above it. It is removed, leaving header → search as the dashboard start; the 142dp vertical space is reclaimed. Runtime tests updated to assert the stable search hint.

The duplicate-dock issue (HomeScreen's own bottom nav vs the persistent MainActivity dock) was resolved by removing the HomeScreen dock, leaving the persistent dock as the single nav bar.

The duplicate-dock issue (HomeScreen's own bottom nav vs the persistent MainActivity dock) was resolved by removing the HomeScreen dock, leaving the persistent dock as the single nav bar.

Also removed on the same pass: the quick-cards row (My Set/Favorites/Recent -> one destination) and the header Settings gear (already covered by the dock's More tab).

Persistent Home search with numeric/alpha inline keyboard replaces the static search placeholder button and hidden workspace search menu, projecting live search results directly onto the stage.

## Android premium icon system — local candidate (2026-11-07)

The icon layer was rebuilt as one coherent outline family derived from the KANTA Premium icon pack (24x24 viewBox, 1.8 stroke, cyan `#29D9FF`, one violet `#7657FF` detail). It replaced the mixed filled/gradient glyphs and the shared Settings icon reused by Diagnostics. New `res/drawable/kanta_*_color.xml` vectors (18 new + semantic rewrites) cover the five-tab dock (home/sing/performance/experience/more), the More page (settings sliders, companion phone+wireless, diagnostics waveform, help circled-?), and Sing/Performance/Experience destinations. Navigation is one floating dock; GroupScreen cards gained the soft edge-lit treatment.

# Reconstruction evidence and work ledger

## Android persistent-stage navigation — 2026-11-06 local candidate

Owner requested Android-only persistent karaoke playback above all menu/control content, including realtime background previews. Source inspection found `MainActivity.render()` hid the persistent stage for Home/reference destinations and Now Playing constructed another `StageSurface`. This candidate retains the primary stage and moves menu utilities below it, removing the duplicate Now Playing renderer and its camera handoff. Instrumentation is extended to check presenter identity, visible lower-panel placement and continued playback/backend/reservation identity during navigation. No iOS code, workflow, website, signing or publishing changes are part of this work. Local Android doctor reports missing Java 17, platform, AAPT2, D8 and apksigner; no APK build or emulator/device acceptance is claimed.

The owner clarified that the physical-party-speaker mock is a special screen, not the main UI, and that its reference labels are placeholders. The candidate therefore keeps existing destinations and opens a hardware-inspired lower-panel Control Deck only when the KANTA logo is tapped. The same primary stage and five-tab navigation remain visible. The center dial controls existing master volume; surrounding and asymmetric controls route to KANTA Search, Queue, Visuals, Controls, Pitch, Coach, playback, microphone/monitor, camera and key/tempo behavior. The redundant global utility rows and Now Playing sub-navigation are removed.

## Android large SoundFont RAM ceiling — local candidate

Owner requested a larger budget for full-tail SoundFonts. Changed only the native tracked-allocation ceiling from 128 MiB to 1536 MiB, with existing validation, overflow rejection and allocation-failure cleanup retained. Added lightweight exact-cap, over-cap, grow/shrink realloc and SIZE_MAX accounting cases to the existing native harness; they simulate live allocation totals rather than allocating gigabytes. Local C11 compilation with strict warnings passed; starter-tone pitch/transposition, truncation rejection, six malformed-table cases and 2000 mutation checks passed, and allocation accounting returned to zero. Layout preflight passed. Local Android doctor reports missing Java 17/platform/AAPT2/D8/apksigner; APK/lint/emulator and ASan/UBSan are not established by this run. The large external piano remains unbundled and playback/device acceptance is open. Raising a software cap cannot fix the local iSH malloc/mmap capacity limitation or guarantee low-memory Android TV operation. This is not deployed or released.

## Karaoke Stage v2 — merged Android preview

PR [#155](https://github.com/usermalik20-del/Kanta-reborn/pull/155) merged as `6db012c34f97b64b4692e09ee709fe4e439e2a71` on 2026-11-03, superseding PR #153. This is Android preview functionality, not a new tagged/store release or physical-device acceptance. It preserves the existing Home destinations, camera lifecycle and SoundFont inventory.

### Vocal monitor effects

`VocalMonitorEffects.Mode` exposes ten selectable names: Dry, Small Room, Room, Studio, Concert Hall, Hall, Cathedral, Plate Reverb, Slap Echo and Warm Tape. Room/Small Room and Hall/Concert Hall share tuning: there are eight canonical modes including Dry, not ten distinct acoustic presets. Dry bypasses the wet effects and clamps output; do not describe every mode as passing through tanh processing. Monitoring remains opt-in and experimental; physical sound quality and latency are unverified. Effects alter monitored output, not dry scoring input.

### Party sounds and scoring

The eight bundled recorded pads are Applause, Cheering, Drum Roll, Air Horn, Laughter, Ta-Da, Ding and Sad Trombone. The five presented score bands are Excellent Singer (100), Great Singer (90–99), Good Singer (80–89), Rising Star (65–79) and Keep Practicing (50–64). `ScoreSink.overall()` floors the displayed result at 50; `rawOverall()` retains the underlying 0–100 estimate. This is a presentation floor, not a measured minimum performance or a guarantee that every song receives a score.

`ScoreRevealPlan` defines a 1900 ms drumroll, 900 ms count-up and 420 ms label fade. `StagePresenterImpl` schedules the reveal; `ScoreOverlay` implements count-up and an instant-final-score reduced-motion path. Device timing, cue audibility and reduced-motion acceptance remain open.

### Scenic video library — partial integration

`ScenicCatalog` contains ten remote clip descriptors with source and licence attribution; these are separate from the bundled scenic still images. `ScenicClip` records HTTPS URLs, expected size and container, but no trusted expected SHA-256. `BgvLibrary` bounds downloads and records a computed SHA-256 in its private index; recording that digest is **not** verification against a trusted source checksum.

`SessionController` exposes download/status/list/delete APIs. The Scenic dialog lists already-downloaded entries with attribution and use/remove actions, but does not expose a catalogue download picker. Selection requests `SessionController.importStage(..., video=true)`; successful import/playback has not been device-accepted. Do not advertise ten ready-to-download videos, streaming backgrounds or verified network downloads. See `docs/UNFINISHED_WORK.md` section K for the remaining acceptance work.


---

## Android OTA self-update — active candidate (2026-11-04)

The framework-free OTA update subsystem (`ph.kanta.reborn.core.update` + `ph.kanta.reborn.update`) is integrated into the Android app. It is user-initiated, off by default, HTTPS-only, SHA-256 verified, app-private staging, and installation requires the separate "Install unknown apps" permission.

### Core contract (framework-free Java)

- Package `ph.kanta.reborn.core.update`: `UpdateJson` (strict bounded JSON; 256 KiB ceiling; rejects duplicate keys, raw control chars, unpaired surrogates, leading zeros, over-deep nesting), `UpdateManifest` (feed format "kanta-update-feed" version 2 only, channel "stable-reconstruction", publishedAt ISO-8601 UTC, root sourceCommit 40-hex, 1..3-artifact `android` list keyed by `abi` with arm64-v8a/armeabi-v7a/x86_64, shared release version, and each artifact requiring versionCode>=1, versionName shape, minSdk>=26, apkUrl policy, apkBytes 1..400 MiB, apkSha256 64-hex, signingCertSha256 64-hex, bounded string notes, mandatory boolean), `UpdatePolicy` (pinned feed https://kanta-public.vercel.app/updates.json; HTTPS-only; durable host allowlist: github.com/usermalik20-del/Kanta-release-packages/releases/download/<tag>/<file> — the public distribution-only release-packages repository — plus redirect targets release-assets.githubusercontent.com and objects.githubusercontent.com; refuses Actions artifact URLs, http, userinfo, query/fragment on canonical; GitHub path case-sensitive), `UpdateDigest` (SHA-256 hex; .part staging names), `UpdateDecision` (NOTHING_PUBLISHED / DEVICE_TOO_OLD / ARTIFACT_NOT_DURABLE / OLDER_OR_SAME_VERSION_PUBLISHED / DIGEST_MISMATCH / DOWNLOAD_REFUSED / APPLY).
- Compiled by empty-classpath `compileCoreRegression` / `coreRegression` Gradle tasks.
- Validated by `UpdateContractRegressionTests` (registered in `CoreRegressionTests`, runs in `coreRegression` task) and `tools/tests/test_android_update_contract.py` (9 unittest cases).

### Android runtime integration

- `AppUpdateManager`: single-worker executor; HttpURLConnection feed fetch with strict UTF-8; `manifest.selectAndroid(Build.SUPPORTED_ABIS)` selects the device artifact; resumable Range download into app-private files/update/ with .part files, HTTP 200/206/416 handling, zero-based restart accounting, free-space check, and 400 MiB ceiling; SHA-256 verify; atomic rename to kanta-update-<sha12>.apk; cancel() and close(); Listener onState/onProgress/onReady.
- `UpdatePackageInspector`: PackageInfoCompat installedVersionCode, optional signer SHA-256, canRequestPackageInstalls, ACTION_MANAGE_UNKNOWN_APP_SOURCES, FileProvider ACTION_VIEW install intent.
- AndroidManifest.xml: + android.permission.REQUEST_INSTALL_PACKAGES; non-exported androidx.core.content.FileProvider (authority ${applicationId}.fileprovider, grantUriPermissions, res/xml/update_paths.xml exposing only files-path update/).
- app/build.gradle: + implementation 'androidx.core:core:1.13.1'.
- MainActivity: Controls > "App update" dialog (check/status/progress/install); manager lazily created; onStop cancels; onDestroy closes; diagnostics gained an "update" status line.

### Publisher tooling

- tools/prepare-update-feed.py: generates a `formatVersion` 2 `apps/web/updates.json` from `apps/web/downloads.json` (android source SHA), `verified-downloads/android/build-info.json` (three `abi`/`source`/`file`/`sha256`/`bytes` records), and per-ABI `apk-metadata.json` identity (`versionCode`/`versionName`/`minSdk`/`signerSha256`). Durable `apkUrl` values are `v<version>-preview-<sha8>/app-<abi>-release.apk`; incomplete evidence, mixed release identities, an existing v1 feed, oversized APKs or unverified signer continuity are `FeedError` refusals, and no feed is written on refusal.
- tools/verify-android-runtime-package.py: permission assertion is now the exact set {CAMERA, RECORD_AUDIO, INTERNET, REQUEST_INSTALL_PACKAGES}.
- apps/web/vercel.json: static route ^/updates\.json$ -> /updates.json, Cache-Control public, max-age=0, must-revalidate, before page rewrites.
- .github/workflows/platform-download-publishing.yml: Android-only step creating the GitHub Release tag v<version>-preview-<sha8> with the APKs as durable assets in the public distribution-only usermalik20-del/Kanta-release-packages repository (owner-provided KANTA_RELEASE_PACKAGES_TOKEN secret; no --target, because that repository holds no source history; retention prunes to one previous and one latest build); Android runs tools/prepare-update-feed.py and stages apps/web/updates.json into the downloads commit. A manual-only bootstrap-release-seed job (workflow_dispatch) seeds that repository from the verified packaging artifact of a named successful main run — first bootstrap dispatch 50705075345 failed closed against a validation run (correct: the packaging workflow, not validation, uploads the verified package), and the source check now pins the packaging run.

### Explicit non-claims

- Feed state: the current `apps/web/updates.json` entry `v0.10.0.947-preview-bac94877` (source `bac94877`) is legacy single-APK v1 and rejected by the new parser. The endpoint is served through `vercel.json`, but the v2 live-feed migration remains open until a two-ABI signed build and verified artifact evidence publish a valid replacement.
- `signingCertSha256` is emitted and verified for the exact signed APK; the published certificate fingerprint is `04488bab3deaf6c9702605e27b7e5469e5f1b6bcf2d440b0bd2b507202d385fc`.
- Local Gradle builds, APK validation, and physical-device instrumentation were exercised during the 2026-11-25 repair loop. Hosted Android validation is the release gate; full physical-device acceptance and update-install flow remain open.
- The GitHub Release asset creation makes every post-merge Android build a public release asset automatically (in the release-packages repository, so the source repository's visibility never gates device updates).
- Update is user-initiated, off by default, HTTPS-only, SHA-256 verified, app-private staging, install needs separate "Install unknown apps" permission.

Pending CI: the feature will be validated by the next main-branch Android validation run after merge.

## Android TinySoundFont vendor sync — pinned fork release 99ef916 (2026-11-30)

`apps/android/app/src/main/cpp/vendor/tsf.h` moved from fork revision `a272fe30` (with KANTA local deltas: sampleTotal field and a validated-PCM in-place float conversion path) to revision `99ef91697feeb1e3c35668bd0b607fea8bdfe3c8` (GitHub release `kanta-vendor-99ef916`), vendored byte-identical apart from CRLF-to-LF normalisation and now carrying **no local delta**: the fork absorbed both KANTA features. The fork’s new engine work: native PCM16 SF2 sample storage (the `smpl` chunk streams directly into its final 16-bit allocation with one pad frame, halving SF2 sample RAM versus the float path; `tsf_sample_read` converts per tap with the original `/ 32767.0` normalisation, so rendering is byte-exact with the float path — the fork’s CI proves the equivalence over all 65,536 PCM16 values and rendered stereo/mono blocks including effects and loops); bounded sample-tail reads (`tsf_sample_read` returns silence for `pos >= sampleTotal`, replacing a reliance on the single pad frame for the Catmull-Rom two-tap-ahead read); controller reset fixes (centers pitch bend, clears mod wheel/pressure, releases pedal-held notes); and `sampleTotal` set on every load path. The fork’s CI run 46253387629 (hardening checks incl. fuzz, OOM injection, ASan/UBSan, 32-bit and SF3 lanes) is green at that revision.

KANTA integration effects: SF2 banks need roughly half the sample RAM on load — the 4.2 GiB-class banks that required ~5.85 GiB of available RAM with float samples drop to about half that; the wrapper’s existing post-load region guard (`region->end + 2 > sampleTotal` rejects) and the validated-PCM fast-path selection (`tsf_load_internal(&stream, sample_count > 1)`) are unchanged, so bank acceptance is identical and the memory-safety guard remains defence in depth in front of the engine’s bounded reads. `soundfont-file-test` reports the PCM allocation in 16-bit terms; `soundfont-test` gains SF2 PCM16 storage checks (16-bit buffer present, float buffer absent, sampleTotal equal to the validated frame count, byte-exact PCM16/float render comparison) while the SF3 fixture keeps its float path (the fork keeps SF3/Ogg decoded samples as floats).

## Android TinySoundFont vendor sync — pinned fork release a272fe30 (2026-11-03)

`apps/android/app/src/main/cpp/vendor/tsf.h` moved from the bare upstream v0.9 header to fork `usermalik20-del/tinysoundfont` revision `a272fe30` (GitHub release `kanta-vendor-a272fe30`): hardening patch, Catmull-Rom interpolation (default; the linear path is still selectable at compile time), ramped low-pass, the full SF2 modulator model, chorus/reverb effect stages, the SF3 odd-chunk pad fix and the published `tsf_playback.h` single-owner wrapper. `PROVENANCE.json` pins the fork revision and sha256 of all four shipped files; no CMake or JNI edit was required because the new app-facing engine APIs are present but unwired. The stale boundary line in `apps/android/README.md` "modulators and effects are not implemented by the selected renderer" was rewritten: the engine implements them, KANTA has not exposed them, and poly (key) pressure remains untracked. Engine-level suites live in the fork CI (all seven lanes green on the pinned commit, audio-hash baselines strictly compared); KANTA re-runs the pinned header through its existing `-Werror` native regression. Not claimed: no user-listened audio comparison on a real device and no new KANTA app controls.

## Legacy MKMD malformed DEFLATE handling (2026-11-16)

`MkmdDecoder` now fails closed when raw DEFLATE cannot make progress: exhausted
input is reported as truncated, preset-dictionary streams are rejected, and any other
zero-output/no-state-change result is rejected instead of spinning. `Inflater.end()`
runs in `finally` so malformed payloads and output-cap failures also release native
zlib state. The framework-free Android regression builds an encrypted MKMD envelope
with an empty compressed section and bounds the decode attempt; it must return a
`DecodeException` promptly. Existing MIDI/WAVE/MP3 round trips remain required.

## Android library import discoverability — active repair candidate (2026-11-02)

User testing of the latest preview found that SF2 copy progress reaches 100% but the UI offers no discoverable way to apply the bank; the same post-import visibility concern applies to MIDI/KAR and legacy ShubBlob files. Source review confirmed that LibraryRepository already persisted songs and only one active SF2 reference, while My Set rendered neither imported-song rows nor a SoundFont inventory/selector. The legacy Meg/ShubBlob path is separate from the active LibraryRepository and SessionController: SqliteSongCatalog.importFromLegacyContainer(...) is not wired into the UI, and its decoder has only synthetic-fixture evidence. This repair adds a persisted SoundFont inventory and explicit next-song bank selection, exposes imported catalog songs with Reserve actions in My Set, and explained, at the time of that repair, that legacy containers were not supported by the preview rather than misclassifying a raw copy as a successful import. Paired `kantidx`/`kantablob` import landed afterwards (`MainActivity.java:2110`, `SessionController.importLegacyPair`); real-container decoding on a device is still unverified. The safe branch is fix/android-library-import-discoverability-20261102; The first exact-head Android run passed build, lint, core regressions, native sanitizers, Chrome and browser interoperability. The emulator then passed the new My Set/SoundFont UI interactions and failed a later pre-existing audio-import assertion because its expected catalog count did not include the two new imported test fixtures; the first correction to six still over-counted because the fixture folder already contains the same WAV later imported by the controller test; the expected total is now five, matching the three starters plus the imported KAR and WAV. The final count correction is five (three starters, one KAR and one WAV). The next emulator run then exposed a separate test-harness state leak: the My Set navigation test left the activity on My Set, so a later voice-settings assertion dereferenced a missing Control-only view. The instrumentation now restores Control immediately after the My Set assertions, and the Android validation artifact retains dedicated My Set/import and active-SoundFont screenshots. Both fixture-count and tab-state failures are recorded in the CI repair ledger. Re-run exact-head Android emulator checks and documentation validation before merge or preview publication.


## Website crawler and scraping defense — merged and deployed (2026-11-01)

Branch `feat/website-scraping-defense`, PR [#125](https://github.com/usermalik20-del/Kanta-reborn/pull/125),
**merge commit `ccd09fd`** on `main`. Website validation [run 41262424926](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41262424926),
verified-download packaging [run 41262424946](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41262424946)
and the production Vercel deploy [run 41262424955](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41262424955)
all succeeded on that SHA. The pull-request head `1d85d73` passed the full website job, which
includes `node --test tools/tests/test_site_page_handler.test.js` — the JavaScript assertions
that could not be executed in the authoring environment did run in CI and passed.

Three enforcement points express one crawler policy. `apps/web/robots.txt` declares it: an
allow group for search engines and unfurlers, a `Disallow: /` group for AI training and
data-mining crawlers, a separate allow group for live-user AI fetchers, an allow-by-default
fallback group that disallows only `/api/`, the canonical `Sitemap:` line and a
`Content-Signal: search=yes, ai-train=no, ai-input=no` preference. `apps/web/vercel.json`
publishes `X-Robots-Tag: noai, noimageai` and a `routes` entry that refuses the declared user
agents with `403` before the page rewrites. `apps/web/api/page.js` adds `isBlockedCrawler()`,
exported for tests, plus a fail-open `crawlerGate()` applied before `fs.readFile`.

**Production verification measured on that deployment.** `/robots.txt` returns `200` with the
policy, the `Content-Signal` line and the canonical sitemap. A `GPTBot` user agent receives
`403` on `/`, on `/style.css` and on `/downloads.json`; `Googlebot` and an iPhone Safari user
agent receive `200` with rendered HTML. `X-Robots-Tag: noai, noimageai` is present on static
responses and was **absent on the ten HTML routes**, because a `routes` rewrite replaces the
response and the `headers` rule does not reach it. That gap is repaired on branch
`fix/website-robots-tag-rendered-pages` (the renderer now sets the header itself) and both the
verifier and the contract test fail if the line is removed; the verifier scopes its search to
the handler body because the refusal path sets the same header text and an unscoped search
passed with the rendered-page header deleted.

**Deployed and verified: the declared-agent refusal, the policy file and the static-asset
header. Not verified: the rendered-page header on a production response after the follow-up
fix, and anything about a browser-impersonating client.** Rate limiting and rate-based
protection remain unimplemented; see [docs/WEBSITE_SCRAPING_DEFENSE.md](WEBSITE_SCRAPING_DEFENSE.md)
and section J of `docs/UNFINISHED_WORK.md`.

## KANTA design-system UI refactor — 2026-11-01

Android UI refactor implementing the KANTA dark entertainment design system faithfully against the
supplied concept. Presentation-only change; all backend logic (playback, queue, persistence, sensor,
companion) remains owned by `SessionController` and `StagePresenterImpl`.

### Files added

- `apps/android/app/src/main/java/ph/kanta/reborn/ui/KantaTheme.java` — design tokens (colors, radii,
  gradient policy, helper factories)
- `apps/android/app/src/main/java/ph/kanta/reborn/ui/components/` — 11 reusable components
  (KantaCard, KantaButton, KantaIconButton, KantaSearchBar, KantaProgressBar, KantaStepper,
  KantaSectionHeader, KantaTabSelector, KantaSongArtwork, KantaMediaRow, KantaTransportControls)
- `apps/android/app/src/main/java/ph/kanta/reborn/ui/` — 8 screens
  (HomeScreen, KantaNowPlayingScreen, KantaSearchScreen, KantaQueueScreen, KantaPitchTempoScreen,
  KantaMicVoiceScreen, KantaVisualsScreen, KantaFullscreenStage)

### Files modified

- `apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java` — buildWindow uses KantaTheme
  colors and adds a contentContainer overlay for design-system screens; screen management methods
  wire each screen's Listener into existing SessionController / StagePresenterImpl methods; render()
  updated to reflect current session state on active screens
- `apps/android/app/src/main/assets/companion/index.html` — restyled to KANTA design system
  (3-column desktop layout, sidebar, now-playing panel, bottom remote bar)
- `apps/android/app/src/main/assets/companion/remote.css` — KANTA design system colors, radii,
  responsive breakpoints at 1000px and 640px

### Files NOT modified

- All SessionController, StagePresenterImpl, playback, queue, microphone, camera, YouTube,
  local-file, visuals and companion backend logic — unchanged, no behavior duplicated or replaced

### Backward compatibility

The existing workspace/StagePresenterImpl/transport/toolbar/body structure remains the owner
for Home and legacy utility destinations. Reference-led design-system screens own their destination
controls; MainActivity hides the persistent stage and navigation layer while those screens are active
so the same actions are not rendered twice.

### Verification

- All new Java files parse (braces/parens/brackets balanced)
- MainActivity.java braces/parens/brackets balanced
- Browser remote: all 22 element IDs queried by remote.js exist in index.html; remote.js byte-identical
  (no wire/protocol changes); HTML tags balanced; node --check passes on remote.js

## Current checkpoint — 2026-10-29 (main `2a01654`; public release source `41c8ddde`)

Main head is [`2a01654`](https://github.com/usermalik20-del/Kanta-reborn/commit/2a01654).
Android validation [run #40760610063](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40760610063)
passes the complete acceptance suite on that exact SHA: the product-branding sweep, the
native SoundFont sanitizer regression, Gradle `assembleDebug` + `lintDebug` + the
framework-free `coreRegression` task + `assembleDebugAndroidTest`, the APK
permission/runtime-notice package check, the real-Chrome companion flow, captured-browser
interoperability, private IPv4 interface selection, and the Android emulator runtime checks
with fresh stage and camera captures. The unsigned iOS archive is green and the iPhone/iPad
walkthrough runs on the same SHA.

**Fail-closed CI (fixed on main, `c784fe5`).** `android-validation.yml` piped Gradle through
`tee` without `set -o pipefail`, so a failed build returned `tee`'s exit status and the job
could report success on a broken build. Android runs that reported green earlier in the
stage-composition work were therefore **not** trustworthy evidence. The build step now sets
`pipefail`; `branches: ['*']` was corrected to `['**']` (slash-containing branches were
never validated); concurrency groups are keyed by `github.run_attempt` so re-running an
older SHA cannot cancel the current acceptance run.

**Defects the fail-closed change exposed, all fixed on main:**
- `MkmdDecoder`'s magic constant was written `0x444B4D4D`, which little-endian decodes to
  `MMKD`, not `MKMD`. It rejected every real payload, so the importer could never decode
  anything. The constant is now derived from the ASCII bytes and guarded by a regression
  assertion.
- `MkmdDecoder` required the decrypted plaintext length to equal the declared compressed
  length exactly, but the format's ciphertext is `roundUp16(13 + compressedBytes)`, so a
  legal 0–15 bytes of trailing block padding made it reject valid payloads.
- Merging PR #112 re-introduced the legacy product name into eight public web pages through
  SEO meta/title strings. The pages are rebranded and `tools/check-product-branding.py`
  is 4/4 again.

**Pull requests (2026-10-29).** #112 (AdSense deferred until a nonce-capable CSP existed) was
merged to main; that historical restriction is now superseded by the nonce-capable,
consent-gated candidate in open PR #121, which remains unmerged and requires preview acceptance. #113 (iOS More-menu destinations pushed through the `NavigationStack` path)
was merged and then **reverted**: the iOS visual walkthrough was green on `d3e34f95`,
`24e091b1` and `37f7ace1`, and failed on both devices on the `80ae286` merge and on
`2a01654f`. The revert restores a `RootView.swift` byte-identical to the green builds;
the original Song Library transition failure was intermittent, and the candidate made it
deterministic. After the revert, the iOS visual walkthrough
[run #40787766952](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40787766952)
passed both device jobs on `b7d69f2`, with Android validation, iOS validation and the
unsigned iOS archive also green on that SHA. #104, #111, #114 and #115 are closed as superseded: their diagnoses were
accurate for the commits they were raised against, but every listed defect is fixed and
validated on main, and #114/#115 would have reverted validated work. The CI hardening they
described was adopted directly rather than through those branches.

**Milestone 3 implemented and validated on main.** `KantaConnectHost` (NSD `_kanta._tcp`
advertisement plus a WebSocket server on port 45731, pairing-code display, request dispatch
for snapshot/search/reserve/cancel/play/pause/next), `SessionController` audio-settings
persistence through `SettingsStore` (master volume, tempo, pitch), and the
`MegContainerImporter` user-initiated legacy-container import behind
`SqliteSongCatalog.importFromLegacyContainer(...)`.

**Not established.** No new release, no signed production IPA, no physical-device
acceptance, and no device run of the Meg importer against a real container. The public
download manifest and the durable [v0.1.0 release](https://github.com/usermalik20-del/Kanta-reborn/releases/tag/v0.1.0-workspace-redesign)
remain pinned to native source `41c8ddde`.

## Superseded checkpoint — 2026-10-26 (main `9ad68d4`; accepted native source `0867134`)

Main head is merge commit [`9a2a0fc`](https://github.com/usermalik20-del/Kanta-reborn/commit/9a2a0fca3778ff10eb549c319d7f400f33661b28), which merged [PR #101](https://github.com/usermalik20-del/Kanta-reborn/pull/101). The Android Compact Workspace now uses an AndroidX `OnBackPressedCallback` that is enabled only while a transient accessory is active. This replaces the deprecated `Activity.onBackPressed()` override that caused API 36 `GestureBackNavigation` lint failure on `b8e2822`.

**Exact-SHA post-merge acceptance on `9a2a0fc`:**
- Reconstruction [run #40499591316](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591316) passed Android and iOS jobs. Android build/lint/domain regression, real-Chrome companion flow, captured-browser interoperability, private-interface guard and emulator runtime passed; Swift package tests and unsigned simulator build passed.
- Unsigned iOS archive [run #40499591326](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591326) passed and produced [artifact #12732093588](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591326/artifacts/12732093588), 25,137,220 bytes, ZIP SHA-256 `603d70d71f3eb320152b20c65be4e06629f1e6f1d37da2bcbf9cdb2ac592f219`.
- Full iPhone/iPad walkthrough [run #40499591484](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591484) passed both device jobs. iPhone runtime [artifact #12733327427](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591484/artifacts/12733327427); iPad runtime [artifact #12733063065](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591484/artifacts/12733063065). Both device jobs also uploaded presentation diagnostics.
- Android reconstruction bundle [artifact #12731834290](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40499591316/artifacts/12731834290), 28,565,463 bytes, ZIP SHA-256 `4fa347bcfdad8cfcc7d2063323ce4e48a9951100273efedf6eb4f01be9a32f55`.

The predictive-back regression is resolved and the required native acceptance gates are green on the same merge SHA. The earlier failure remains documented as historical; do not erase it.


## Android legacy songbook interoperability — Milestone 1 (October 28, 2026)

**Milestone 0 (rebrand foundation):** App label `KANTA Karaoke`, content root `KANTA/` (was `SongHub/`), index files `kantidx`/`kantablob` (was `shubidx`/`shubblob`), prefs `kanta_settings`/`kanta_prefs` (was `songhub_settings`/`songhub_prefs`), NSD `_kanta._tcp`, lock names `KANTA:MulticastLock`/`KANTA:WifiLock`, log tag `KANTA_SERVER:`. `tools/check-product-branding.py` passes 4/4 checks with legacy fallback allowances for `content/` and `settings/` packages. Merged to main as commit `8d14c91`.

**Milestone 1 (vertical slice — content/catalog/stage):**
- **Content layer:** `ContentRoot` (SAF tree resolution with legacy SongHub/ fallback), `ContentScanner` (SAF scanning with 10k entry / 1k dir / 16 depth limits)
- **Catalog layer:** `SongCatalog` interface, `SqliteSongCatalog` with FTS4 search schema (volumes, songs, artists, song_search, index_meta tables + triggers)
- **Stage overlays (10 components):** `LyricStage`, `CountdownStage`, `ScoreOverlay`, `BackgroundStage`, `AdjustmentOverlay`, `IntroCard`, `SearchOverlay`, `QueueOverlay`, `RemoteStatusView`, `Keypad`
- **Contracts:** `StagePresenter`, `SettingsStore` (6 groups: audio, lyric, mic, score, behavior, bgv), `ScoreSink`
- **Resources:** Design system drawables/colors/dimens/styles copied to app `res/`

All Android build, lint, domain regression and instrumentation tests pass on main (`3a81dd6`). CI workflows split into separate `android-validation.yml` and `ios-validation.yml` with independent concurrency groups.

## Milestone status (2026-10-29)

The authoritative list of what is **not** done — with acceptance criteria and evidence for each
item — is [`docs/UNFINISHED_WORK.md`](UNFINISHED_WORK.md). This file records what shipped;
that one records what has not.

| Milestone | Scope | State |
| --- | --- | --- |
| 0 | Rebrand foundation | **Done** — merged `8d14c91`; branding sweep 4/4 |
| 1 | Vertical slice: content / catalog / stage overlays | **Done** — merged `fa37794` |
| 2 | StagePresenter binding, score sink, legacy MKMD decode + Meg importer | **Done** — merged; MKMD padding + magic defects fixed in `1dfecd7` / `2a01654` |
| 3 | Kanta-Connect host (NSD + WebSocket), settings persistence | **Done** — `KantaConnectHost` + `SettingsStore` wiring on main, Android validation green on `2a01654` |
| 4 | Kanta-Connect phone app, voice search, spectrum analyser, score celebration, custom fonts, diagnostics, help/about | **Started** — score celebration + diagnostics shipped; rest not started |
| 5 | Kanta-Connect naming + seamless pairing (QR and typed address); public-review mining | **Started** — naming and pairing shipped; review mining not started |

### Milestone 3 detail (implemented, validated on `2a01654`)

- `core/companion/KantaConnectHost.java` — advertises `_kanta._tcp` through Android NSD,
  serves WebSocket clients on port 45731 (HTTP upgrade handshake, masked text frames,
  extended 126/127 lengths, ping/pong), mints a 32-hex-character pairing code per hosting
  session, and dispatches `snapshot`, `search`, `reserve`, `cancel`, `play`, `pause` and
  `next` to `SessionController` as JSON. Hosting is explicitly user-initiated from the
  Controls accessory and shows the pairing code.
- `SessionController` — audio settings persist through `SettingsStore`
  (`kanta_settings`): master volume, tempo and pitch are loaded at construction and written
  on every `controls()` change. Persistence is best-effort and never blocks playback.
- `core/legacy/MegContainerImporter.java` + `core/legacy/MkmdDecoder.java` — the
  user-initiated legacy-container import behind
  `SqliteSongCatalog.importFromLegacyContainer(...)`, separate from `rebuild()` (dim-3
  Option 3b). Key material is supplied at runtime only.
- `stage/StagePresenterImpl.java` — owns the persistent stage layer
  (tag `kanta.stage.primary`) and binds the ten stage overlays to `SessionController`.

### Milestone 4 detail — lyric-stage animation and fun countdown (2026-10-31)

Candidate source on `feature/fun-lyrics-and-countdown` (local commit `3379caa`) adds
`core/LyricWordAnimation.java`, a framework-free helper for source-fragment interpolation,
active-fragment selection and pitch-energy decay. `stage/LyricStage.java` and the fullscreen
`StageView` keep their existing scrolling window and cached `StaticLayout` text, but the active
line now fills continuously across a source fragment instead of flipping a whole word, and the
fragment being sung receives a per-letter wave driven by the existing `PitchSource` estimate.
`stage/CountdownStage.java` becomes `Ready ⏱️ → 1 → 2 → 3 → 4 → Kanta 🎤` with a gradient ring,
orbit dots and confetti, and `SettingsStore.getCountdownLength()` defaults to four.
`MainActivity.playWithCountdown()` starts a new reservation through the countdown and still
reaches playback only through `SessionController.toggle()`; prepared songs and empty queues skip
the countdown. No word timings are invented, pitch cannot change cue timing or scoring, and the
stage still renders with the microphone off.

`LyricWordAnimationRegressionTests` is wired into the existing `coreRegression` task. The
authoring environment has no working local JVM (`getcpu(2) system call not supported by
kernel`), so this candidate is reconstructed and statically checked only; Gradle compilation,
lint, emulator runtime and device acceptance remain open.

### Milestone 4 detail — score celebration (2026-10-29)

`core/score/ScoreCelebrationPlan.java` holds the whole choreography as framework-free,
deterministic data: a tier derived from the overall score (Perfect ≥ 95, Great ≥ 85,
Good ≥ 70, else Miss), a confetti/balloon/star budget and duration per tier, a bounded
particle list derived from `(overall, seed)`, and `positionX`/`positionY`/`rotationDegrees`
helpers with gravity. Nothing reads a clock or a view, so the same input always produces
the same plan and the host-JVM `coreRegression` task verifies it
(`ScoreCelebrationRegressionTests`: tier boundaries, clamping, Miss never celebrating,
monotonic budgets by tier, seed reproducibility, seed sensitivity, radius/hue/origin bounds
across a 21-score × 25-seed sweep, star burst at the score-card centre, motion determinism,
the rotation bound, the particle budget ceiling, and list immutability).

`stage/ScoreCelebrationView.java` only converts normalised positions into pixels. It is
decoration: it never consumes a touch (`setClickable(false)`,
`IMPORTANT_FOR_ACCESSIBILITY_NO`) and it honours the system animation scale by drawing the
resolved end state instead of animating when "Reduce Motion" is on.
`StagePresenterImpl.showScore` starts it with a seed derived from the score and the song
identity, and cancels it when the score card is dismissed or playback stops.

`MainActivity.diagnostics()` adds the S14 diagnostics surface to the Controls accessory. It
builds a read-only report from existing session state — app version, device/API, library
counts, playback state, audio settings, microphone/monitor/scoring flags, stage background
and camera, companion and Kanta-Connect status, and the current message — and offers Copy.
It deliberately reports only *whether* Kanta-Connect is hosting, never the pairing code, so
the report is safe to share. It changes no audio, playback or lifecycle path.

`MicrophoneMonitor` now also accepts Bluetooth SCO and BLE headsets as monitored outputs and
routes them through the Android communication path on API 31 and newer, with a longer readiness
bound for the slower link. The microphone input itself is unchanged: it still comes from the
phone's own built-in microphone, so a Bluetooth headset's microphone is not yet captured by the
app and the Bluetooth route carries the processed voice out only.


**Pitch Settings UI (Controls accessory) — implemented and validated**



The Controls accessory now exposes pitch configuration:

- **Pitch Settings** dialog: sensitivity slider (0.1–3.0) with presets, note picker (C4–B5), custom Hz input (20–2000 Hz)

- **Pitch Practice** button → `ACCESSORY_PITCH_GAME`

- **Voice Coach** button → `ACCESSORY_LEARNING_ASSISTANT`



Settings persist via `SettingsStore`: `pitch.assistantSensitivity`, `pitch.targetHz`, `pitch.targetName`.
`LearningAssistant.setSensitivity()` scales thresholds; `PitchGameOverlay` uses stored `targetHz` as fallback.

**Compile repair after the first landing.** The Android build rejected this source: `showPitchSettings()` had been inserted over the body of `copyToClipboard(String, String)`, four section comments used `#` instead of `//`, and `SettingsStore` was used without an import. The missing import stayed hidden because `javac` reports parse errors first and never reaches symbol resolution. All three are repaired, and the diff against the last validated baseline now contains only the intended additions.

Still outstanding for Milestone 4: the Kanta-Connect phone app, voice search, the spectrum
analyser, custom fonts, diagnostics mode and help/about.

### Milestone 5 detail — Kanta-Connect naming and seamless pairing (2026-10-29)

The host feature is named **Kanta-Connect** throughout: `KantaConnectHost`, its `HostAdapter`
contract, `SessionController.startKantaConnect()` / `stopKantaConnect()`, the Controls
accessory entry, and the diagnostics report. No user-visible "Smart Link" string remains
(the one surviving mention in `apps/android/README.md` refers to the *legacy* third-party
transport and is historical context).

Pairing is now one action. Tapping **Start Kanta-Connect** mints a single-session code,
picks the device's reachable LAN address and presents both routes at once:

- a **QR code** encoding `kanta-connect://<host>:<port>?code=<32 hex>&v=1`, and
- the **typed route**: the address plus the code grouped into four blocks of eight.

`core/connect/QrEncoder.java` is an in-tree QR encoder (byte mode, error-correction level M,
versions 1–10, up to 216 payload bytes). It is in-tree rather than a dependency because the
project keeps its dependency surface small, the encoding is fully specified by ISO/IEC
18004, and it is small enough to test exhaustively. Correctness was established by rendering
the reference output to PNG and decoding every vector with an independent scanner (Apple
Vision) across versions 1, 5, 6, 7, 8, 9 and 10; `QrEncoderGoldenVectors` pins those exact
matrices so the Java encoder cannot drift from the verified reference.

`core/connect/KantaConnectInfo.java` is the link model: link construction and parsing, code
normalisation for typing, private-address detection, host ranking (a `192.168/16` Wi-Fi
address is preferred over VPN `10/8` and `172.16/12` ranges, which is what makes the
suggested address actually reachable) and the on-screen steps.

Privacy choices that are enforced by the contract guard: the QR's content description does
not repeat the link, the diagnostics report states the code is withheld rather than printing
it, and the pairing sheet copies the code and the address *separately* so a single
clipboard entry never carries both.

**Verified.** Android validation [run #40826684007](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40826684007)
passes on `dc03bf8`, which runs the new `coreRegression` suites on a real JVM: the golden
matrices for versions 1, 5, 6 and 8 match the externally decoded reference byte-for-byte,
format and version information round-trip, the structural patterns hold, and the link
model's parsing, normalisation, address ranking and privacy assertions all pass.

Two test-only bugs were caught by that run and fixed in `dc03bf8`: the version-information
check used the 15-bit format polynomial instead of the 18-bit version polynomial, and the
capacity boundary asserted a payload equal to the nominal capacity (which the mode and
length headers make unusable).

Still outstanding for Milestone 5: the Kanta-Connect phone app itself, and the
public-review mining pass.

#### Kanta-Connect pairing-code Logcat redaction — 2026-11-09

`KantaConnectHost.start()` previously included the live 128-bit pairing code in its startup log and an unused status-callback argument. Both paths now receive status/port information only. The owner-facing pairing dialog continues to read the code from `pairingCode()` for its QR and typed routes. A dedicated Android validation test guards the boundary; wire protocol and pairing behavior are unchanged.

### Not part of any milestone yet

- The Meg importer has no UI surface; it is reachable only through the catalog API.
- Media3 is not a dependency; BGV video currently renders through the existing
  `StageSurface`/`StageView` path, and the `BackgroundStage` overlay carries photo/camera
  presentation.

### Open risks

- `MkmdDecoder` is validated by JVM fixtures only. No real Meg container has been decoded
  on a device, so the port is not device-accepted.
- `KantaConnectHost` has no on-device two-host test; only the request/response contract is
  unit-shaped.

## Website consent and AdSense nonce candidate — 2026-10-31

PR #121 is an open draft candidate on `feat/website-consent-adsense-nonce-20261031`. It preserves the existing Google Analytics measurement ID and adds consent-gated AdSense using a request-time Vercel renderer with a fresh per-response CSP nonce. The visitor can accept, reject or later change/revoke optional consent. The private browser Songbook is excluded, and the native app binaries remain isolated from website analytics/ads. The website README, root README, architecture, testing, privacy disclosures and this reconstruction ledger are updated in the same PR.

**CI topology:** one lightweight documentation-sync job is embedded in `website-validation.yml` and runs on every PR; it compares the complete PR base/head diff, requires substantive changes in owner docs, and classifies website paths so website tests run only when website/privacy paths changed. Android and iOS build workflows retain independent source filters. Android privacy asset changes still trigger Android validation because the disclosure ships inside the APK. iOS PublicSite/privacy documentation does not allocate Xcode runners. The main-branch release/deploy workflows run the same documentation guard inside their existing jobs, without creating another platform runner. No production deployment or merge is authorized by this candidate.

**Status on PR head `c7564c3d73de8c6aaf3425dda6a693154b0a8dc8`:** documentation synchronization and the complete website validation suite passed [run #41165515126](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41165515126); workflow/release contract tests passed [run #41165515053](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41165515053). Android validation is still pending [run #41165515041](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41165515041) because its bundled privacy asset changed. Preview routing/nonce acceptance and Google's publisher approval, Auto Ads account settings and applicable consent-platform requirements remain separate gates; code is not proof of live ads.


### PR #121 — preview acceptance finding (2026-10-31)

The Vercel API was used to create a preview deployment for exact candidate SHA `f8aa9daaf89769b45752acc2ab870f0fec86702b` after no matching preview was returned by the deployment listing. The preview returned HTTP 200, a fresh response nonce matching the CSP, and `Cache-Control: private, no-store`. Remote inspection then found that the recovered homepage still contained a static `/analytics.js` tag: nonce decoration made it CSP-authorized, but it bypassed the consent manager and initialized Analytics before consent. The request-time renderer now strips that legacy tag, and a regression test protects the invariant. This repair is on the open PR branch; it is not yet validated by CI or a rebuilt preview. The Songbook preview returned HTTP 200 with its separate restrictive CSP and no Analytics/AdSense integration in its HTML. Do not merge until the new candidate is green and the rebuilt preview passes browser-level consent acceptance, rejection and revocation.

## Android CI runner repair candidate — 2026-11-01

The November 1 Android validation changes exposed two deterministic runner defects at source SHA `2e0cc5c6d60ab175937c372d9ef9b244f52e8b64`: malformed workflow YAML joined the optional manual-ref input to the `push` event declaration, and the runtime script placed APK installation/instrumentation after an unconditional network-failure raise inside the `if not network_ok` branch. The camera capture statement was also concatenated to a comment, and screenshot retrieval did not match the workflow's `files/*.png` artifact paths. A forward-only repair branch corrects the event structure, checks out the requested event/ref SHA, restores the acceptance sequence after the prerequisite guard, and aligns screenshot output with artifact paths. `tools/tests/test_android_runtime_runner.py` protects the runner's AST/control-flow contract. This is a source repair candidate only: no hosted run on the repaired PR head has yet established compilation, instrumentation or emulator acceptance.

A follow-up source review found that the initial candidate still checked whether each screenshot already existed in the host workspace before attempting to copy it from the emulator. Since the files exist only in app-private storage at that point, the check would silently skip all eight captures. The runner now retrieves every named screenshot unconditionally and fails on missing/empty evidence; the regression test protects against restoring the skip condition. This remains pending hosted validation.

## Android run #400 — primary stage presenter ClassCastException — 2026-11-01

The exact-head Android validation reached the emulator runtime gate after all earlier gates passed. Instrumentation crashed at `RuntimeChecks.java:255` with `ClassCastException: ph.kanta.reborn.stage.StagePresenterImpl cannot be cast to ph.kanta.reborn.StageSurface`. The cause was a stale runtime test assumption: `MainActivity` now installs `StagePresenterImpl` as the primary `kanta.stage.primary` view, while `StageSurface` exists only for fullscreen/external presentation. The test cast the primary view to the old class when asserting BGV visibility. The same ownership mismatch existed in camera handling: `CameraStage.start()` accepted `PreviewView` and `StageSurface`, but `MainActivity` passed the primary `StagePresenterImpl`, causing the camera start path to return without binding a preview. The candidate fix exercises video lifecycle through a real fullscreen `StageSurface`, adds primary-presenter camera-preview preparation/stream-state inspection, supports `StagePresenterImpl` as a camera target, and publishes camera stream state to fullscreen surfaces. The runtime test now checks primary camera streaming, movement to fullscreen, and return to the primary preview. This source repair is pending a fresh hosted Android validation run; do not mark it verified until emulator acceptance passes.


## Android camera preview teardown repair candidate — 2026-11-01

PR #130 exposed a second camera lifecycle defect after primary/fullscreen target support was added. CameraX unbinding and observer removal did not detach the PreviewView from the owning stage. The primary BackgroundStage also retained its CAMERA source and preview object, while the old fullscreen path did not call StageSurface.unmountCamera(). In addition, the primary visibility predicate trusted the PreviewView stream value without checking that the camera source was active and the view remained attached; that value can outlive the visible preview.

The repair candidate makes stage ownership explicit during teardown: CameraStage.stop() invalidates callbacks, removes observers, unbinds the preview, clears its surface provider, and calls the owning stage's release method. StagePresenterImpl preserves and restores the previously selected background, while BackgroundStage drops the old preview reference and reports visible only for an attached, actively streaming camera source. Emulator instrumentation now waits for camera visibility to clear after fullscreen ownership moves and after explicit disable. No delay or weakened assertion is used to hide a lifecycle defect.

**Status:** source and documentation candidate on fix/android-camera-preview-release-pr130, based on PR #130 head accfa77fc3a1cdd3a72cfbc354b17675e204f608. Android hosted build, lint, domain regression and emulator acceptance are pending on the resulting candidate SHA. No physical-device camera quality or lifecycle claim is made.


## Android library import progress lifecycle — 2026-11-02

Source review found that `LibraryRepository.importBatch` emits progress on the app-owned I/O executor while `MainActivity` directly updated `ProgressDialog` and `Toast`. A folder-scan exception/cancellation also bypassed the listener completion callback. The repair moves callback delivery to `SessionController`'s main Looper, keeps the current listener replaceable across Activity stop/start, clears it at every terminal path, and makes the folder scan report failure/cancellation completion. `RuntimeChecks` now protects main-thread delivery, listener release and scan-failure completion. The corrected PR #136 code head `ac5e393cff3d1dcee09b4ae424c634b6243bb6f3` passed hosted Android validation run [#41370798485](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41370798485), including build/lint, domain regression, Chrome/companion interoperability, private IPv4 and 228 emulator runtime checks; diagnostics artifact [#13109625430](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41370798485) was uploaded. Website validation [#41370798446](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41370798446) passed documentation synchronization. This is emulator acceptance only, not physical-device testing.


**PR #136 validation follow-up (2026-11-02):** the first hosted Android run, [#41370531275](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41370531275), caught a mutable-counter lambda capture before tests ran. The follow-up snapshots the success result before posting to the main Looper. Corrected code head `ac5e393cff3d1dcee09b4ae424c634b6243bb6f3` passed [Android validation #41370798485](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41370798485) with 65,402 core regression checks and 228 emulator runtime checks, and [website validation #41370798446](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41370798446) passed documentation synchronization. The compile failure and repair are retained in the CI failure ledger.


## Android browser companion pairing-capacity recovery — 2026-11-02

A current-main review confirmed that the browser host incremented its incorrect-pairing counter whenever a pairing request was rejected, including a correct code presented while all four guest slots were occupied. Three temporary capacity denials could therefore lock pairing for the remainder of the host session even after a guest left. The repair separates session/window lockout, incorrect-code accounting, and guest-capacity rejection: only an incorrect code increments the three-attempt budget. The real TLS `BrowserRemoteRegressionTests` now exercises three capacity denials, guest Leave, successful replacement pairing, and the existing three-wrong-code lockout. Hosted Android build, lint, core regression and emulator validation are required before this candidate is accepted; this note does not claim device or independent security acceptance.


## Android SoundFont storage safety — 2026-11-02

Current-main audit found that the SF2 post-copy check compared the copied file size against the remaining free space, effectively requiring roughly twice the file size plus a 64 MiB reserve. This rejected valid large banks even when sufficient space remained. The importer also had no preflight for known file sizes, so an unknown/oversized provider stream could temporarily exhaust app storage before the post-copy check. The repair preflights reported sizes, rechecks free space while streaming unknown/under-reported sources, and preserves a 64 MiB reserve without imposing a fixed file-size ceiling. CoreRegressionTests cover both the large-bank acceptance case and reserve enforcement. Exact-head Android CI/runtime validation is tracked by the dedicated PR; no emulator acceptance is claimed until those checks finish.


## iOS playback cancellation hardening — 2026-11-02

Current-main review found that user-initiated controller commands could resume after cancellation of an awaited library lookup or native preparation and still start/commit the next song. The controller now rechecks cancellation at those suspension boundaries, retires an uncommitted backend asset only after loading begins, and preserves the previous current song and FIFO reservation for recovery. Audio-session configuration failure before `engine.load` leaves current playback untouched. Natural-completion auto-advance remains independent of view-poll cancellation. Deterministic Swift regressions cover canceled enqueue, canceled Next during library resolution, canceled Next during native load/recovery, canceled snapshot polling during natural auto-advance, pre-load cancellation preserving the current playing asset, and audio-session setup failure preserving playback. The reconciled candidate requires fresh hosted package, smoke, unsigned archive and iPhone/iPad acceptance on its exact SHA.


## iOS legacy Bonjour remote session bounds — 2026-11-16

The native Bonjour host previously retained every accepted TCP connection without a
concurrent-session cap or a deadline for completing PIN pairing. A local-network peer
could open idle connections and hold sockets/session objects indefinitely. The host
now admits at most four sessions and closes unpaired connections after 20 seconds.
Pairing cancels the deadline; disconnect, host stop and PIN rotation release admission
slots. The legacy protocol remains plaintext and still has no global failed-PIN rate
limit, so these resource bounds do not change its trusted-LAN-only security boundary.

## Android reference-led UI integration — 2026-11-02

The reference-led Android UI work is being reconciled from draft PR #134 onto a branch based on current `main`, rather than merging its 94-commit mixed-platform history. The native presentation slice mounts Home, Search, Queue, Pitch & Tempo, Mic & Voice, Visuals and Now Playing while retaining the latest main-branch `SessionController`, `LibraryRepository`, My Set import discoverability and SoundFont inventory/storage safety. The current PR #134 branch's latest source head `c039c1d` had a successful Android validation run (`41369103980`); the screenshot-capture compiler error recorded for earlier head `9255c24` was already corrected there. That historical green run does not validate the new reconciled branch. The browser companion markup, mirrored iOS resources and iOS host changes are deliberately held for a separate shared-contract review so this native UI PR does not trigger unrelated iOS workflows. Fresh exact-head Android runtime, screenshots, documentation sync and APK packaging checks are required before merge or publication.

The first reconciled PR #149 Android compile exposed one missing adapter: the new Visuals screen called `SessionController.sceneResource(String, int)`, which existed only on the old draft branch. The repair ports that single adapter into the current main-branch controller, preserving its latest import/SoundFont/storage changes and routing bitmap decode through the existing stage generation and publication owner. The original compile failure is recorded in `docs/CI_FAILURE_REPAIR_LEDGER.md`; exact-head Android validation must pass again after the repair.

**PR #149 screenshot artifact reconciliation (2026-11-02):** Exact-head emulator instrumentation generated `my-set-imported-library.png` and `my-set-active-soundfont.png`, but the reconciled collector and Android workflow artifact allowlist initially omitted them. The runner now retrieves both as required captures and the artifact allowlist retains them alongside the nine reference-led destination screenshots. Fresh exact-head Android validation must confirm all eleven files in the uploaded artifact; the earlier green run on `a5af972` predates this repair.

## PR #134 merge reconciliation — 2026-11-02

PR #134 remains a validation candidate, not a release claim. Its reference-led Android destinations and companion changes were merged with current `main`; the fixed Home default (`bfa605d`) and exact-head Android runtime result remain part of the evidence before merge.

The PR reconciliation restored current-main `SessionController` APIs after resolving the branch divergence. Android compile and runtime evidence must be collected on the resulting exact head.

The exact-head karaoke-stage candidate includes the Home-launch default repair; Android runtime validation must prove the dashboard is mounted before destination walkthroughs.

## Android three-group UI candidate — 2026-11-03

Physical-device screenshots showed that the previous Home dashboard and six-tab technical navigation exposed too many implementation concepts at once. The candidate replaces that structure with Home | Sing | Performance | Experience | More. Group landing cards are goal-oriented and route into the existing Search, Queue, My Set, Now Playing, Voice, Pitch & Tempo, Visuals, Loop/Party and advanced-control destinations without duplicating playback or queue state. The Home viewport now fills available height so its compact navigation does not leave an avoidable black tail.

The Search destination adds an in-app keypad toggle. Numeric and letter keys use the same compact bounded area, while the Android soft keyboard is suppressed; this is a UI candidate until exact-head Android build and emulator/physical-device acceptance pass.

## Supplied UI and SoundFont asset candidate — 2026-11-03

The supplied UI upgrade archive contributes multicolor Android VectorDrawables and gradient button selectors. Home and Voice use them directly without tinting. The two supplied procedural SF2 banks are bundled as starter assets and surfaced in the existing SoundFont inventory; they are not silently selected over the current bank. The OpenStage audit pack's lock file and license requirements are preserved under `docs/audio-candidates/openstage/`; the KANTA-created procedural bank is included under the restricted project asset license, while unverified third-party audio candidates are not copied into the application.


## Legacy ShubBlob paired import candidate — 2026-11-03

Real-pair investigation established that the index trailer is not a byte-offset table for this variant. Each title record instead identifies its payload using the unsigned word at byte 8 multiplied by 2048. All title references resolved unique MKMD records and an independent local reference decoded every referenced payload without persisting or uploading media. The importer now uses validated per-title addresses, retains support for validated byte-offset layouts, rejects ambiguity, and removes physical-scan pairing. Synthetic integration coverage preserves title/payload identity despite reversed title order and extra unreferenced records. Earlier scan-fallback CI does not validate this mapping revision; exact-head mapping CI is pending. Runtime-only key handling, paired-file emulator acceptance and physical playback remain open.

## 2026-11-04 — Android MIDI/KAR import rework (local, unmerged)

On `feat/midi-kar-import-rework` (no merge/push/deploy): removed fixed MIDI/KAR caps, added file-mapped decode, KAR metadata/pause/echo parsing, lyric charset detection, per-file import diagnostics with duplicate counting, imported song/bank deletion with tombstone rollback, missing-media repair on load and re-import, library-backed stage search, explicit archive rejection, a cancelable import dialog, and SF2 INFO/INAM bank re-labelling. Host-JVM checks live in `CoreRegressionTests`. Android validation run [#41806652704](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41806652704) failed because `compileCoreRegression` excluded the whole catalog package, including new pure-Java classes; remote commit `cab2e43` narrows the exclusion to Android-backed `SqliteSongCatalog`. Local execution then exposed two malformed KAR fixtures (missing line delimiters and a file test containing track bytes without an SMF header), corrected in the current candidate. Manual Java 21 compilation with `--release 17` and execution of all 55,217 core checks pass. This does not establish a Gradle app build, lint, APK/test-APK build or emulator acceptance. Exact-head hosted Android validation remains pending; local Gradle configuration is blocked by the missing Android SDK. See the CI failure ledger for the recorded failure and repair status.

**Android validation follow-up:** run [#41813457564](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41813457564) passed APK assembly and all 55,217 framework-free core checks after commit `cab2e43`, then failed instrumentation compilation because `RuntimeChecks` still expected the old `int[]` import result. The test now asserts the named imported/failed `ImportBatchResult` fields. Full Android validation passed on exact head [`5752532`](https://github.com/usermalik20-del/Kanta-reborn/commit/57525326069908bf19da3328d57260862283dea1) in run [#41814538861](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/41814538861); see the failure-ledger validation follow-up.

## 2026-11-04 — Android seek/restart (local, unmerged)

Follow-up on the same branch: PlaybackBackend gains seekTo(); SoundFontPlayback seeks by flushing AudioTrack, silencing voices, re-rendering silently to the target source time and resetting the audible clock (head bias keeps the timeline linear); FileAudioPlayback wraps MediaPlayer.seekTo; the transport Previous button restarts the current song. Not JVM-testable locally; emulator instrumentation validates it in CI.

## 2026-11-04 — Android per-song key/tempo (local, unmerged)

Same branch: SettingsStore gains per-song override keys (song.pitch.&lt;id&gt; / song.tempo.&lt;id&gt;); SessionController applies the override at preparation, auto-remembers adjustments made during an active song (controls path), and exposes effectiveTempo/effectivePitch, currentSongHasOverride and clearCurrentSongOverride; Pitch & Tempo and Now Playing surfaces display and reset the effective values. Emulator instrumentation validates it in CI.

## 2026-11-04 — Android SF3/Ogg SoundFont support (local, unmerged)

Same branch: pinned `stb_vorbis.c` (nothings/stb v1.22, d14d46f6b) compiled inside the native wrapper; vendored `tsf.h` gains a documented local delta (`synth->sampleTotal`, the post-decode frame count) so regions are bounded against the real decoded buffer; `sf2-validation.h` validates compressed banks (container byte offsets, compressed sample types, loop ordering; no static decoded length exists) and `soundfont.c` arms the SF3 path behind STB_VORBIS_INCLUDE_STB_VORBIS_H with the vendor-silencing pragmas. Locally verified: gcc -Wall -Wextra -Werror clean, synthetic 440 Hz tone.sf3 opens, decodes 26,461 frames, renders audibly (RMS 0.049), truncations rejected, SF2 banks unchanged. Native CI (ASan/UBSan soundfont-test with the new fixture) validates on push.

## 2026-11-04 — SF3 render-tail guard (local, unmerged)

CI ASan found a heap-buffer-overflow in tsf_voice_interpolate: the Catmull-Rom interpolator reads input[pos+2] while the loader keeps one pad float; the 2000-mutation render loop produced a mutant whose combined-SF3 decode sized the sample buffer to the region end, and the render read one float past the allocation (deterministic 436-byte block, diag confirmed the SF3 fixture itself is fine: sampleTotal=28786 voices=128/128). kanta_sf_open now requires every region to keep its end and loop window at least two frames inside synth->sampleTotal; unsafe mutants are rejected instead of rendered. Verified locally: -Wall -Wextra -Werror clean, full soundfont-test.c CI-shape run passes (SF3 open/render + truncation + 2000 mutations), tone.sf3/SF2 unchanged. Pending the CI rerun.

## OTA/versioning reconstruction boundary

The Android OTA feed is a release-provenance surface. `tools/verify-ota-publication.py` is authoritative for APK metadata and signer continuity; `tools/prepare-update-feed.py` emits the contract field `signingCertSha256` from the exact APK metadata. The owner-approved signer pin permits only the new certificate fingerprint while still verifying the prior APK digest. This intentionally starts a new install identity: old-signer APKs cannot update in place. Release secrets are restricted to trusted main CI. Do not restore Gradle-source scraping or mutable release-asset behavior.
### Android search keyboard
The reconstructed Android search flow includes a persistent KANTA keypad, an ABC/123 layout switch, cursor-aware editing, and no phone keyboard invocation.

### Android splash screen (full-bleed, orientation-aware)
The launch window background `res/drawable/kanta_splash_screen.xml` now renders a full-bleed splash instead of a centered mark. Assets: `drawable-nodpi/kanta_splash_image.webp` (portrait) and `drawable-land-nodpi/kanta_splash_image.webp` (landscape, used automatically by tablets in landscape and Android TV). The old `drawable/kanta_splash_image.png` was removed.

## Website redesign — 2026-11-07

Major website redesign adding a design-system theme layer, micro-interactions, and page-specific visual features. Owner approved all changes except the interactive feature comparison table (item 4).

### New shared assets
| File | Purpose |
| --- | --- |
| `theme.css` | Dark/light/system theme tokens, animated gradients, micro-interaction utilities, component styles |
| `theme.js` | Theme toggle (dark/light/system) with localStorage persistence, smooth cross-fade |
| `micro-interactions.js` | Button ripple, magnetic pull, 3D card tilt, scroll reveals, count-up stats |
| `command-palette.js` | ⌘K/⌃K fuzzy search over pages, features, guide steps; floating FAB on desktop |
| `hero-animation.js` | Audio-reactive gradient canvas + animated stage mockup |
| `download-progress.js` | Sticky artifact status bar on `/android` + `/ios-download` |
| `stage-preview.js` | Fixed phone frame on `/features` mirroring scrolled section |
| `guide-parallax.js` | Pinned phone illustration + palette shift per guide step |
| `songbook-fx.js` | 3D page flip, ambient particles, search highlight, lock/unlock transitions |

### Updated HTML pages
All six pages (`index.html`, `android.html`, `ios-download.html`, `features.html`, `guide.html`, `songbook.html`) now:
- Load `theme.css`, `theme.js`, `micro-interactions.js`, `command-palette.js`
- Include page-specific scripts
- Have theme toggle buttons (☀️/🌙/💻) in header
- Use `.reveal` / `.reveal-stagger` for scroll animations
- Carry `data-theme="system"` and page-specific `data-*` attributes

### Hero replacement
Static `device-showcase` replaced by animated canvas + stage mockup (`hero-animation.js`). Respects `prefers-reduced-motion`.

### Stage preview on /features
`data-stage-preview` activates `stage-preview.js` — fixed phone frame updating scene per scrolled section.

### Guide parallax
`data-guide-parallax` activates `guide-parallax.js` — pinned phone with per-step animation and palette shift.

### Songbook FX
`songbook-fx.js` — 3D page flip, ambient particles, search highlight, lock/unlock transitions.

### Theme toggle UI
Three-button group (☀️/🌙/💻) in header on all pages.

### Accessibility
All animations disabled under `prefers-reduced-motion: reduce` via CSS and JS guards.

### Documentation updates
- `README.md` — website redesign section added
- `apps/web/README.md` — detailed asset inventory and integration notes added
- `docs/ARCHITECTURE.md` — theme system, micro-interactions, components documented

### Website redesign JS modules (2026-11-07)
The redesign is implemented as modular JS files loaded by all pages:
- `theme.js` — theme toggle (dark/light/system) with localStorage persistence
- `micro-interactions.js` — button ripple, magnetic pull, 3D card tilt, scroll reveals, count-up stats
- `command-palette.js` — ⌘K/⌃K fuzzy search over pages, features, guide steps
- `hero-animation.js` — audio-reactive gradient canvas + animated stage mockup
- `download-progress.js` — manifest-backed status bar on `/android` + `/ios-download`; validates current publication metadata and page-link parity without claiming to hash downloaded bytes
- `stage-preview.js` — fixed phone frame on `/features` mirroring scrolled section
- `guide-parallax.js` — pinned phone illustration + palette shift per guide step
- `songbook-fx.js` — 3D page flip, ambient particles, search highlight, lock transitions
<!-- nav removal doc sync -->
<!-- nav removal doc sync v2 -->

<!-- party-sounds-assets-committed -->
## Android runtime-only legacy import key — local candidate (superseded 2026-11-24)

See the [bundled key library entry](#android-bundled-legacy-key-library--owner-decision-2026-11-24) —
the owner decided the key material ships with the app. Historical record:
Public Android builds did not bundle key/IV material; the caller supplied it for one
import. An opt-in private build loads a local build asset after pair selection,
overrides the launcher label from its own resource source set, and transfers
ownership to the same controller and synchronous importer. This is
provisioning, not key derivation from the files. The attached pair resolved 47,998
records in a read-only JVM probe: 47,997 MIDI signatures and one unsupported
signature. This does not prove title/audio identity, device import or playback.
D2/D4 remain open; iOS is unchanged.
See the [ownership contract](ARCHITECTURE.md#android-bundled-legacy-key-library)
and [validation scope](TESTING.md#android-bundled-legacy-key-library).

## Local Android B1/B2/D5/D8 candidate

Work is based on `00d97f0` and remains local and uncommitted; see
[candidate notes](ANDROID_LOCAL_B1_B2_D5_D8.md). The owner explicitly retained
the existing background-video backend (D5) and chose removal of unsupported
melody/guide volume controls (D8). The architecture/component plans now reflect
those decisions. Neither change claims per-part mixing or device soak acceptance.
B1/B2 implementation and validation remain subject to the same named-commit
evidence requirements as the other unfinished work. No push/merge/release is
authorized; host-only checks do not close real-device gates.

## Local optional LRCLIB lyric lookup and font integration

See [LRCLIB behavior/privacy/test limits](LRCLIB_LYRICS.md),
[B1 spectrum design](B1-spectrum.md) and
[B2 font integration](B2-custom-fonts.md).
The lookup is explicit, identified HTTPS on a worker, with user version selection,
existing-lyric preservation and playback/foreground generation fences. LRC line
timing is distinct from word sync; untimed text is previewed, not falsely timed.
Host signal/LRC and device font/JSON checks are registered but not executed locally.
Python/source checks are not a Java build or Android acceptance. No push, merge,
signing or deployment is authorized.
## Website validation fixes (2026-11-12)

Fixed verify-website.py entry-point and link/sitemap/CSP validation for blog routes. No reconstruction impact.

## Lyric-font persisted permission lint repair

Android validation run 43211938789 failed `lintDebug` with `WrongConstant` at the lyric-font persisted grant call. The candidate passes the explicit read constant after the existing nonzero read-bit check; it does not disable lint or change release gates. Exact-head hosted validation remains required.

The first repair run (43237289035) passed build/lint but exposed malformed-font acceptance in the emulator: `Typeface.createFromFile` silently returned a default face. Font loading now uses API-26 `Typeface.Builder(File).build()`, which returns null for decode failure, preserving the existing malformed-font fallback assertion and selection-clearing behavior. Hosted revalidation is required.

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

## Keypad sounds, interlude once, BGV access, SoundFont progress (2026-11-14)

- **Keypad sounds**: Fixed `SoundPool.OnLoadCompleteListener` to use anonymous class for D8 desugaring compatibility; keypad tones now load on IO thread for faster readiness.
- **Standby interlude**: Bundled welcome track now plays once on startup (not looping); custom intermission tracks still loop via `PartyAudio.loop()`.
- **Background Video (BGV)**: Added prominent entry in More ▸ Background Video for managing stage background videos.
- **SoundFont downloads**: Added progress dialog with live percentage for FluidR3 GM, MuseScore General, and SGM-v2.01 downloads via `SessionController.DownloadProgressListener`.

---
## Android layout and singer queue hints — historical candidate notes

User screenshot feedback identified unused Home height and touching/cramped playback
controls. The local branch adds a bounded reserved-song preview above the lower keypad,
preserves typed input during queue refresh, separates Now Playing controls and adds a
scrolling next-song hint to the existing stage projections. Playback/FIFO remain owned
by `SessionController`; no iOS/web behavior, persistence, signing or release changes.
This was not in the public APK when these candidate notes were written. Source guards and instrumentation are separate from physical
Android runtime/device acceptance, which remains pending.

Home now has one Letters/Numbers toggle instead of a duplicate code icon. The shared
keyboard shows DEL for one-character deletion; Home labels its submit key RES. Exact,
unambiguous numeric codes reserve through the existing controller without starting
playback. Blank input is ignored; titles, unknown codes and duplicate codes open Search
for selection. Numeric lookup runs on the existing worker and is fenced against edits,
navigation, foreground loss and library replacement. Leading zeros remain significant.
The Java core runner covers exact, partial, missing, duplicate and zero-prefixed codes;
added instrumentation covers DEL/RES labels and deletion. These Java/runtime checks
remain unexecuted locally because the iSH JVM cannot start.


### Screenshot review correction before merge

The first PR run [43324277350](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/43324277350)
passed build/lint, 55,735 core checks and 548 emulator checks. Screenshot review still
found unnecessary phone key/tempo stacking and default full-width adjustment columns.
Columns now use intrinsic widths and sit side by side when they actually fit, otherwise
stacking. Stronger instrumentation checks their horizontal bounds and normal-phone fit.
Home explicitly disables system IME after configuring input type; instrumentation also
checks that the system keyboard remains hidden after inline-keyboard interaction.
This correction requires a new exact-head CI run; the first run is not its acceptance.


### Window auto-IME regression

Run [43327147562](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/43327147562)
passed build/lint/core and the stronger geometry assertions but failed the new system-IME
visibility assertion. Logcat records `SHOW_AUTO_EDITOR_FORWARD_NAV` from the server on
initial activity focus: field-level `setShowSoftInputOnFocus(false)` alone does not govern
that window policy. MainActivity now declares `stateAlwaysHidden|adjustResize`, preventing
window auto-show while preserving explicit editor/dialog requests. The failing emulator
assertion stays blocking; a new source guard pins the manifest policy. Revalidation is
required before merge, not a blind rerun of the failing commit.

## Android lint hardening — validated and published

PR #204 merged as `802b4a37`. Exact-head PR and post-merge Android validation
passed zero-warning debug/release lint, package alignment, core and emulator
gates. The owner-signed preview passed signer continuity and immutable asset
publication; the matching website deployment succeeded. The lint allowance
remains empty; only narrowly documented design exceptions are annotated.
See [the complete lint evidence and device limits](ANDROID_LINT_HARDENING.md).


### Keypad sounds & standby interlude (2026-11-14)

Keypad key-press tones: 12 MP3 assets in `assets/keypad/`, played via `KeypadSounds` (SoundPool) gated on `!isPlaying()`. Standby interlude: `BundledInterlude` catalog copies `assets/interlude/standby-loop.mp3` to cache; `SessionController` uses it as default between-song source (loopEnabled=true), with user override in Party Mode.
<!-- keypad-sounds+interlude: 2026-11-14 -->


## Private Songbook CSV export hardening (2026-11-16)

The browser reader continues to use the same AES-GCM envelope and key derivation.
Export now reconstructs CSV from parsed catalog rows, quotes every cell, doubles
embedded quotes and prefixes formula-leading values (including whitespace/control
prefixed values) so spreadsheet applications import them as text. The parser also
enforces its 150,000-song bound on the final row when the source has no trailing
newline. The archived reader snapshot remains unchanged; verification pins the
authenticated decrypt function byte-for-byte rather than freezing safe export logic.

## Private Songbook interaction ownership (2026-11-16)

The Songbook reader had duplicate event handlers in its decorative effects script.
The unlock handler could reveal the reader before authenticated decryption completed,
and the second page-flip handler could swap song lists without updating page labels.
The FX script is now decorative-only; the core reader owns unlock/lock, search,
navigation and keyboard state. The core CSS flip-sheet is visible again and provides
the page animation. The AES-GCM reader and encrypted file format were not changed.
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

## Website: engine pin 99ef916 reflected in public copy (2026-11-30)

The Android download page, the guide and the feature comparison state the 16-bit SF2 sample memory saving so the public site matches the KANTA 989 build. Owner docs were updated in the same change, as the website doc-sync gate requires for apps/web content.

## Repository cleanup — 2026-11-30

Deleted the superseded `replica/` design-history directory and the stale root handoffs `shub.md` and `MILESTONE_2_HANDOFF.md`. Android source javadoc/comments that referenced the removed `replica/` spec and schema files were rewritten inline; resource token comments now mark the removed source. `recovery/` and `docs/evidence/` are unchanged per the architecture contract (immutable historical context). No runtime or build behavior changed.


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
- The **long-press "utility" popup on the More tab is removed**; its hidden features moved to where they belong: Up Next row in the Menu, and Pitch practice / Voice coach / Voice coach settings in a Practice section on the Voice & Scoring page. The now-orphaned `controlsAccessory` lower-utility page and `ACCESSORY_MORE` identity were deleted.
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


## 2026-12-02 — Two-line lyric handoff, visual fixes, and dock move (local candidate)

The primary and embedded Android stages use the same pure ping-pong slot planner: even/odd lyric cues alternate top/bottom, with a finished-line hold and a timed pre-swap so only highlighting changes at the line boundary. The Imports gold primary CTA has a tighter corner radius; quick-message chips are single-line and empty saved entries are skipped; the countdown badge is opaque; the standby code is hidden while the score card is showing. The existing Interlude image/video import controls were moved beside the message instead of below all style sliders, and a successful image import refreshes its remove/size controls. The main dock now exposes K-Book and Up Next using the existing PDF/queue pages, with their duplicate Menu rows removed and Menu history retained across dock switches. Local source/host tests and Android Java compilation passed; no emulator or connected physical device was available for visual acceptance. No signing, push, or release was performed.

## 2026-12-02 — Visible Stage Practice and clarity fixes (local candidate)

Stage Controls hosts Pitch Practice, Voice Coach, and Pitch Settings as a labelled three-item row directly below the mic/monitor/scoring toggles after the emulator proved that placing it after the shortcuts pushed it below the scroll fold. The practice views are not a new audio or scoring engine: they reuse the existing `PitchGameOverlay` and `LearningAssistantOverlay`, attach beneath the visible primary Stage, and stop their listeners on dismiss, navigation, configuration changes, backgrounding, PiP, and destruction. Voice & Scoring is renamed from “Vocal Coach” to “Song Scoring” for the scoring card and separates timing/last-result copy. Keypad Space/DEL, digit size, fullscreen header centering, transport symbols, Interlude media placement, and quick-message layout were corrected. Local contract, host regression, compilation, APK, and lint validation passed; emulator acceptance for the practice row is the remaining gate. An emulator `KANTA_RUNTIME` tree dump proved the three buttons mount in order with VISIBLE flags while the inline embedded panel reports an empty `getGlobalVisibleRect` in the CI environment; the acceptance therefore verifies the panel the way `openStageQueueShortcut` always has (present, visible, clickable, scroll at top) instead of requiring a global-visible rect.

## 2026-12-03 — Stage tray crash repair

Emulator validation exposed a `FrameLayout.LayoutParams` to `LinearLayout.LayoutParams` cast during Stage Controls expansion. The pin path now validates the live parent and parameter type and otherwise leaves layout unchanged.

## 2026-12-03 — Practice runtime assertion correction

Source assembly places the compact practice host inside stageLayers alongside workspace, whose direct child is the presenter. Runtime acceptance checks containment and the measured ticker inset; the prior failed runs did not establish correct device geometry.

## Stage browser (2026-12-04)

Built `ui/StageBrowser` + `ui/BrowserFilter`: a WebView mounted in `stageLayers` (same
footprint as the Stage, not a dialog), default URL `https://m.youtube.com/@singkingkaraoke`,
HTTP(S)-only navigation, no file/content access, no JS bridge, bounded host ad list.
`MainActivity` guards (`isBrowserActive`, `closeBrowser`) plus `SessionController.stageBrowserActive`
fences keep local playback, reservations, BGM and remote commands from acting while the
browser is open; unsupported transport controls are disabled with an in-browser notice.
Close/background/rotation detach then destroy the WebView; closing never resumes a song.


- 2026-12-21 — website lint pass. No reconstruction impact.

## 2026-12-24 — Fullscreen chevron panel layout restoration

Reconstructing the fullscreen landscape side panel: the right-edge chevron triggers a ScrollView (tag kanta.fullscreen.side-panel) with a solid navy #101B2D background. The layout is a vertical column:
- Search Row: A pill-shaped search bar with EditText (synced to homeEntry), a mode toggle, and the audio panel trigger.
- Transport Row: Play, Next, Reserve, and Stop buttons using transportButton style.
- Keypad: An InlineKeyboard instance in numbers-mode, providing the multi-colored numeric keys and the bottom adjustment row (KEY / TEM).
- Stage Controls: A StageControlsPanel containing the 2x4 party pad grid and audio sliders.
All inputs route to MainActivity's homeEntry management and submitHomeEntry call.