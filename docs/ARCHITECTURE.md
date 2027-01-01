## 2027-01-02 — Fullscreen lyrics inset fires on first layout (no rotation needed)

`OnLayoutChangeListener` registered **before** `addView(transport)` so initial measure triggers it. Fallback `transport.post(...)` handles case where view is pre-measured. Both invoke `StageSurface.setOverlayInsets(headerBottom, transportHeight + dp(24))`. Fixes lyrics missing until screen rotation.

## 2026-12-30 — Fullscreen lyrics inset fixed; transport controls restored; chevron always `>`

Lyrics bottom inset now computed from `fullscreenTransport.getMeasuredHeight() + dp(24)` via `OnLayoutChangeListener`, fed to `StageSurface.setOverlayInsets`. Previously `stageFrame.getHeight()` (full screen) was used, pushing lyrics out of view. Transport row: `KantaTransportControls` at `Gravity.BOTTOM` with shuffle, previous/restart, play/pause, next, repeat; `refreshFullscreenControls()` syncs `setPlaying(session.isPlaying())`. Chevron remains `ic_chevron_right` (`>`) both sides — `kanta.fullscreen.chevron` exits, `kanta.stage.fullscreen.chevron` enters.

## 2026-12-30 — Fullscreen transport controls restored; chevron always `>`

Fullscreen overlay now includes a `KantaTransportControls` row at the bottom (shuffle, previous/restart, play/pause, next, repeat), driven by `SessionController.isPlaying()`. The chevron is `ic_chevron_right` (`>`) in both fullscreen (`kanta.fullscreen.chevron`, exits) and Stage landscape (`kanta.stage.fullscreen.chevron`, enters) — never flips to `<`.

## 2026-12-30 — Fullscreen as a clean surface (chevron is a global toggle)

Fullscreen is no longer a "docked" experience: it is a clean stage surface
(no utility pane) in both orientations. The chevron is a global toggle —
tapping the `>` chevron in fullscreen exits to the Stage landscape view,
and tapping the matching `>` chevron in the Stage landscape utility pane
enters fullscreen. The HUD pills follow the INVISIBLE-never-GONE
contract. The retired "internal dock" and the old bottom HUD dock are
removed.

## 2026-12-29 — SongbookPdf white three-column print layout

`SongbookPdf` (platform-free PDF 1.4 writer) was re-laid out for print: a
white canvas fill (`1.000 1.000 1.000 rg`, the page's only fill), navy ink
`#080E1A` for titles and codes, brand blue `#1A9CFF` for the header divider
and the footer mark, muted grey `#6B7280` for singers, and light grey
`#E5E7EB` hairlines. The header paints the 104x48 wordmark XObject at the
top-left with the album heading (F2 15) and "N songs - date" meta (F1 8.5)
beside it; a 1.2pt brand-blue divider sits at y=716. Entries fill three
173pt columns (183pt pitch, starting x=36) column-major, 37 rows of 17pt
per column (111 songs per page); each row prints the title (F1 8, left),
the code (F2 8 bold, right-aligned in its lane) and the singer (F1 6.6).
One hairline per printed row, vertical gutter rules between the columns,
and a footer rule with "KANTA Songbook" plus the right-aligned page label.
`SongbookLogo.jpeg()` returns the white-master JPEG (512x236, base64).

## 2026-12-24 — Fullscreen chevron pane mirrors the Home landscape utility pane

`MainActivity.fullscreen()` builds the right-edge pane (`kanta.fullscreen.side-panel`)
as a flat `FrameLayout` (solid `KantaTheme.BG_MAIN`, `dp(360)` wide, `Gravity.END`,
full height) instead of a rounded `ScrollView` card. Its `panelBody` is a vertical
column: the search row (new `fullscreenRowIconButton` helper — icon-only 22dp
glyph in a 40dp hit target, mirroring `HomeScreen.addStageRowAction`; `EditText`
synced to `homeEntry`; pill + `123` mode label; fullscreen toggle), the transport
row (Play/Next/Reserve/Stop via `transportButton`), and the `InlineKeyboard`
(colorful number pad + KEY/TEM steps) as the last child with weight 1 so it fills
the remaining height. The party-pad Stage Controls section and the plain stage
`Keypad` were removed from the pane (the `fullscreenControls` instance is still
constructed and refreshed but not displayed). `navigationTabs` is set `GONE` when
fullscreen opens and `VISIBLE` in the dialog's dismiss listener.

## 2026-12-24 — Stage inline audio control panel

`HomeScreen` (the Stage tab view) gained `setAudioControlsOpen(boolean)`,
`isAudioControlsOpen()`, `audioPanel()`, and `setControlsToggleActive(boolean)`.
The search-row control button (tag `kanta.stage.controls`) is captured as
`controlsToggle`; `MainActivity.onControls` now toggles the panel instead of
binding the embedded Stage Controls tray. `KantaAudioPanel` (Kotlin) is a
programmatic `LinearLayout` card added to `HomeScreen` with weight 1 after the
keypad; opening it hides the transport scroll, keypad, and queue card so the
card occupies the pane directly below the search row. State flows one way:
`MainActivity.refreshAudioPanelState()` (called from
`refreshStageToggleIndicators()` on the activity tick while open) pushes
mic/monitor/scoring/practice/coach booleans and slider positions into
`panel.refresh(...)`, which updates dots and sliders (slider writes are
suppressed while the user drags). Panel actions route through the existing
`HomeScreen.Listener` callbacks to the session/presenter, so no new state
owners were introduced. Orientation: the panel root is a fill-viewport
`ScrollView` around the card and contains no orientation branch, so it
renders identically in portrait and landscape (fills a tall pane, scrolls in
a short one). The class carries the programmatic-view
`ViewConstructor` suppress (not inflated from XML) and assigns the two
sliders via a flag, keeping `verifyDebugLintDebt` green.

## 2026-12-24 — Fullscreen chevron tap wiring (regression fix)

The fullscreen right-edge chevron was built (view, tag, insets, rotation, auto-dim
participation) but its click listener was never attached, so `FullscreenHud`'s
`togglePanel()` was unreachable by touch. The construction site in `MainActivity`
now sets `chevron.setOnClickListener` → `fullscreenHud.togglePanel()` immediately
after the `FullscreenHud` instance exists; no other HUD state or lifecycle changed.
The chevron view itself is now a bare `ImageView` (owner decision: no button
chrome), constructed where the framed `KantaImageButton` was, with the same
56dp layout, tag, and contentDescription lifecycle.

## 2026-12-24 — Branded songbook PDF

`ph.kanta.reborn.core.SongbookPdf` remains a framework-free PDF 1.4 writer with the
same contract for callers (`public static byte[] build(String albumName, List<Song>
tracks) throws IOException`; `MainActivity` and the `pdf/` stores are unchanged), but
the page is now KANTA brand surface: navy `#080E1A` full-bleed canvas, a header panel
carrying the wordmark, cyan `#5FD1D9` album title, muted meta line and a cyan rule,
one `#232A45` hairline separator under every entry, and a footer with the KANTA mark
and `Page N of M`. Row budget is 25 on page 1 (hero band) and 32 on the following
pages, so page-count math is a first-page capacity followed by 32-row pages.

The only binary in the document is the wordmark image object: object 5 is
`/Subtype /Image /Filter /DCTDecode` and is painted with `cm` + `/Im0 Do`, so the app
never decodes an image at runtime and the writer needs no Android imports. Its bytes
live in `core/SongbookLogo.java` as base64 chunks (the writer has no Context, and
assets are not on the platform-free classpath), sourced from the design master
`apps/android/design/kanta_songbook_logo.jpg` — a 512x236 crop of
`drawable-land-nodpi/kanta_splash_image.webp` blended onto the header panel colour.
Text stays on unembedded base-14 Helvetica (`/Encoding /WinAnsiEncoding`, Latin-1
only) and column widths come from the Helvetica advance table, so titles and singers
truncate to their box instead of overflowing. New page resources (`/XObject`) and the
page content stream operators are covered by
`app/src/test/java/ph/kanta/reborn/core/songbook/SongbookPdfRegressionTests.java`.

## 2026-12-24 — Fullscreen HUD auto-dim + side panel

- New `ph.kanta.reborn.ui.FullscreenHud` (Kotlin): single owner of the
  fullscreen dialog's chrome state — right-edge chevron, side panel (song-code
  `Keypad` + the full `StageControlsPanel`), the transparent background tap
  layer, and the 3500 ms auto-dim timer. The session remains the only
  playback-state source: the ~10 Hz activity tick calls `onTick()`, real user
  events call `pulse()`. Hidden HUD views are INVISIBLE, never GONE, so the
  `StageSurface` overlay insets derived from header/dock layout do not reflow
  and the song-badge / up-next pills never move during the fade.
- `MainActivity.fullscreen()`: `fullscreenControls` is now
  `makeStageControls(true)` (full variant, `kanta.fullscreen.*` tags) mounted
  in a 300 dp right-anchored scroll panel, with the keypad feeding the same
  song-code entry path as Home (`homeEntry` → `refreshStageEntry()` →
  `submitHomeEntry()`). Back closes the open panel before exiting the dialog.
  Window flags and the landscape orientation lock are unchanged (the keypad is
  an in-view grid, no IME), so fullscreen landscape is never exited and no
  immersive state needs restoring.
- Chevron/panel placement honors `systemBars() + displayCutout()` insets so
  edge-back gestures and cutouts cannot block the touch target. Dialog dismiss
  calls `FullscreenHud.destroy()`; decor focus loss cancels the pending hide.## 2026-12-24 — CI ancestor-check fetch authenticated (source repo private)

`android-validation.yml` (the gate for verified downloads) checks out with
`persist-credentials: false` and then runs an explicit
`git fetch origin +refs/heads/main:refs/remotes/origin/main --tags` before the
trusted-main release-source check. While the repo was public that fetch was
anonymous; after the 2026-12-24 visibility flip it fails with "could not read
Username" (exit 128) on every run. The fetch step now exports
`GIT_CONFIG_COUNT/KEY_0/VALUE_0` in its own shell so git sends an
`Authorization: Basic` header (the `x-access-token:<job token>` form — GitHub's
git endpoint rejects `Bearer`/`token` headers for token auth) for the fetch
only, with the token injected from the `github.token` expression via a step env (the `GITHUB_TOKEN` env var was observed empty in pull_request jobs); the header value is computed at runtime and never written to a file. The
job's `contents: read` permission covers reading the `main` ref, the command
line and the checkout credential policy are unchanged, and the trusted-main
ancestry logic (`merge-base --is-ancestor` against the freshly fetched
`refs/remotes/origin/main`) is untouched.

## 2026-12-24 — Publish job release-repo env restored

The publish job of `platform-download-publishing.yml` sets `KANTA_RELEASE_REPO` (job env), the variable both publishing tools read to locate the distribution repository. The release-repo PAT then authenticates the release list (previous-release lineage), while the job's source-repo token (`contents: write`, `actions: write`, `pull-requests: read`) authenticates the source provenance calls (`actions/runs`, `compare`, `commits/…/pulls`). Before this fix the unset variable fell back to the source repository: harmless but inaccurate while it was public, a 404 under the release-only PAT after it became private.

## 2026-12-23 — Minimalist menu and editor pass

Owner-directed scope consolidation (Liquid Glass tokens untouched):

- `MainActivity.moreGroup()` is six rows (My Songs, Stage & Visual,
  Intermission, Voice & Scoring, Settings, Browser Remote). Party Pads is
  reached from the Intermission Music panel (`kanta.intermission.pads` row →
  `openPage(MENU_PARTY_PADS)`); the menu-row case and its `handleGroupAction`
  entries, the Sing/Performance/Experience group pages, the `groupScreen()`
  helper and the legacy `loop()` inline body were removed (unreachable —
  `editorHost` always exists, so Intermission always renders the pinned
  workspace). Legacy saved tabs `Sing`/`Performance`/`Experience` resolve to
  `More` in `canonicalPage`; `Scenic`/`Realm` still resolve to Stage & Visual
  (VIDEOS).
- `InterludeEditorWorkspace`: eight panels → five (Message, Music, Motion,
  Overlays, Lyrics); the pinned media slots ride on the Message panel
  (`updatePanelVisibility`); the `MEDIA`/`TYPE`/`TIMER` constants are gone.
  `buildPanel` routes Message to the theme preset bar (former Type tab) and
  Music to `addInterludeMusicControls` (now also hosting the between-song
  timer and the Party Pads row).
- `KantaQueueScreen`: non-All chips render hidden until
  `setGenreAvailability(library, favorites)` proves a match (identity-cached
  scan of `genreFilterMatches`, the single keyword source also used by
  `MainActivity.queueFilterMatches`); `setPlayedIds` powers the "Sang" result
  pill.
- `HomeScreen`: the listener shrinks to the live methods; the group-card,
  feature-card, section-label builders and their dispatch are removed.
- `KantaPitchTempoScreen` removed (no callers — key/tempo is the stage
  controls tray plus the pitch-game practice accessory).

## 2026-12-19 — KTV ping-pong lyrics (staggered vector-outline look)

**Rendering contract:** `StageLyricLayout` owns two fixed slots. Two draw passes
coexist: the legacy `draw(...)` (shadow highlight sweep, plus the `Classic`
navy-sweep variant) and the new `drawStroked(...)` which renders a per-slot
`SlotStyle` — a vector outline pass under the fill plus a clipped sung-prefix
wipe. `LyricStage` and `StageView` select the pass by alignment:
`bottom`/`pingpong` (and not interlude) use the stroked staggered pair
(ALIGN_NORMAL top / ALIGN_OPPOSITE bottom, percentage side margins, lower-third
bottom pad); `classic` keeps `Classic`; `center`/`left` keep the shadow look.
Slot palettes are cached fields rebuilt on input change so `onDraw` stays
allocation-free (lint DrawAllocation debt gate). `DuetRenderer`,
`StagePresenterImpl`, `StageSurface` and the fixed-row crossfade anchor are
untouched.

## 2026-12-19 — InterludeEditorWorkspace panel switch clears previous panel

**Problem:** `InterludeEditorWorkspace.setPanel()` called `listener.buildPanel()` into the shared `interludePanelDynamic` container without clearing it first. Each tab switch appended controls to the existing ones, causing all panels' content to stack.

**Fix:** `setPanel()` now calls `interludePanelDynamic.removeAllViews()` before `buildPanel()`, ensuring the active panel is the only one rendered.

## 2026-12-21 — Stage Visuals: addControls takes the tab constant (retracts 7c9411e)

`KantaVisualsScreen` is always constructed with a caller-supplied tab subset
(the Stage Visuals panel shows BACKGROUND + VIDEOS; the intermission editors
show LYRICS + INTERLUDE). The selected value is a tab constant (0/2/3/4), so
`listener.addControls(selectedTab, content)` must receive the constant itself.
7c9411e changed this to `tabIndices[selectedTab]` (array position read): both
callers pass 2-element subset arrays, so every tab constant except BACKGROUND
(0) — BGV/VIDEOS (2) on the Stage Visuals panel, LYRICS (3) and INTERLUDE (4)
on the intermission editors — read past the end and crashed the app
(`ArrayIndexOutOfBoundsException` in `KantaVisualsScreen.build`, device
2026-12-21). Reverted to the constant pass-through;
`tools/tests/test_visuals_tab_controls_contract.py` negation-proofs it.

## TinySoundFont E0–E15 re-pin — `40cb7de` (2026-12-16)

> **Note:** InterludeEditorWorkspace migrated from CoordinatorLayout to LinearLayout for reliable NestedScrollView behavior.

> **Note:** InterludeEditorWorkspace migrated from CoordinatorLayout to LinearLayout for reliable NestedScrollView behavior.

## 2026-12-18 — Interlude editor layout fix; title card width clamp; countdown stickers replaced; interlude editor refactor

### Interlude editor layout fix
`InterludeEditorWorkspace` now `extends LinearLayout` (was `CoordinatorLayout`).
The `CoordinatorLayout` required `app:layout_behavior` on the `NestedScrollView`
which was missing, causing the intermission page content to not render. Switched
to a simple `LinearLayout` with pinned upper section + `layout_weight=1`
`NestedScrollView`, which is more reliable and avoids the layout_behavior issue.

### Title card fit
`StageView.drawTitleCard` and `LyricStage.drawTitleCard` now measure the title
string (`titlePaint.measureText(title)`) against `stageWidth * 0.88f`. If it
overflows, the base `titleSize` is scaled down (`titleSize * cap / measured`)
and the derived singer/rule metrics follow. No new allocation; uses existing
paints (`titlePaint`, `titleSubPaint`, `titleRulePaint`).

### Countdown stickers
All six drawable-nodpi stickers (`countdown_s5` … `countdown_s1`, `countdown_go`)
replaced with matching 2048×2048 mascot art. `CountdownStage.ART_FOR_SECOND`
array unchanged; `test_android_countdown_stickers.py` updated to expect 2048 px.

### Interlude editor refactor
`InterludeEditorWorkspace` (now `extends LinearLayout`) and
`view_interlude_editor_redesigned.xml`:

- **Compact header**: back `ImageButton` + "Interlude editor" `TextView` on one
  horizontal line (`compactHeader`).
- **Pinned upper section**: `LinearLayout` containing 16:9 `MiniStagePreview`
  (`interludePreviewContainer`) + 2×4 category grid (`tabInterludeMessage`..`Music`).
  This section never scrolls — it is the fixed top of the `LinearLayout`.
- **Per-tab scrollable panel**: `NestedScrollView` (`scrollInterludePanel`) below
  the pinned section with `layout_weight=1`, `clipToPadding=false`, dynamic bottom
  padding from `ViewCompat.setOnApplyWindowInsetsListener` (`max(ime, nav, system) + 72dp + 12dp`).
  The active tab's controls mount into `interludePanelDynamic` (static
  `LinearLayout` in XML); `Map<String,Integer> panelScrollY` stores each tab's
  `scrollY` independently.
- **Media slots**: permanent Replace/Remove `TextView`/`ImageButton` pairs;
  no runtime `setVisibility` toggles.
- **Contract tags**: `kanta.interlude.preview.pinned` (preview),
  `kanta.interlude.panel.rail` (on first chip's parent row — NOT a dummy view),
  `kanta.interlude.panel.scroll` (on NestedScrollView),
  `kanta.visuals.interlude.image.add|remove`, `kanta.visuals.interlude.video.add|remove`.
- **MainActivity wiring**: `interludeEditorWorkspace()` constructs the workspace;
  `onPanelSelected` calls `interludeWorkspace.setPanel(panel, true)` instead of
  full `render()`; `intermissionSelectedTab` updated for `refreshVisualsPreview()`;
  back button via `Listener.onBack()`.

## 2026-12-18 — Pre-song display sequence

`SessionController` is the source of truth for the pre-song display. In the
`started()` callback (audio lands) it derives two windows from the first cue:

- `titleCardStartReal` / `titleCardEndReal`: the grand title display, up to 3 s,
  truncated so it ends no later than the countdown start.
- `interludeCutReal`: the countdown start (`t0 + melodyStart - countdownLength`);
  the interlude is hard-cut there (no fade overlap).

`interludeShownNow()` projects the sequence: pre-song → interlude; playing before
the first cue → title card, then interlude, then countdown (each owning its
window); cueless songs keep the legacy interlude. `StagePresenterImpl` pushes the
title card to `LyricStage` (embedded) on its 100 ms tick; `StageView` reads the
session directly (fullscreen/external). The vocal countdown timing itself was
already cue-anchored (`MelodyStartPlan`); only its default length moved to 5 s.
Rendering: dedicated `TextPaint`s per renderer, no draw-path allocation (the
uppercase singer line is cached outside the draw path).

## 2026-12-18 — Stage modes, lyric size, font push, classic color, countdown lyrics

- **Two stage modes only:** embedded Stage and fullscreen landscape.
  `MainActivity.fullscreen()` owns the landscape request
  (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` before `show()`), and the dialog
  dismiss listener restores the session's lock via `applyRequestedOrientation()`.
  The Display orientation pills are Auto / Landscape; `SettingsStore` maps a
  legacy stored `portrait` to `auto`.
- **Lyric size** is a single persisted scale (`SessionController.lyricScale`,
  20%–200%, default 60%) edited by one `SeekBar` in `MainActivity`
  (`addLyricsVisualControls`); every change calls `refreshVisualsPreview()` so
  `MiniStagePreview.setLyricLines(..., session.lyricScale)` mirrors it live.
  `StageStyle.lyricSizeScale` remains the single projection into `LyricStage`
  and `StageView`.
- **Font selection** lives in `FontStore`, not in `SessionController`'s publish
  snapshot, so it is pushed explicitly: `noteLyricsFontChanged()` →
  `StagePresenterImpl.fontChanged()` / `StageSurface.fontChanged()` (embedded,
  fullscreen, external) → `LyricStage.fontChanged()` resets the applied-face
  memo and invalidates; the draw-path typeface diff applies the face on the
  next frame.
- **Classic alignment** stays owned by `StageLyricLayout.Classic`; its
  `unsungFill` is supplied by the renderers from the active lyric color
  (`forOutline(level, fill)`), and both renderers cap the classic pair block at
  `font * 20` px and centre it on wide stages.
- **Interlude + countdown:** `SessionController.prepare()` makes the song
  identity and cues available (`current`, `lyrics`) as soon as the file decodes
  — before the countdown — while `started()` re-asserts them at audio start.
  The countdown window (`StageView.countdownActive`,
  `LyricStage` countdown-fade window) keeps the dim preloaded pair visible
  alongside the fading interlude; outside the countdown the interlude alone
  owns the stage, and the #244 gate still hides it the moment audio plays.

## 2026-12-17 — Classic karaoke alignment

The lyric alignment setting (`center | bottom | left`, persisted by
`SettingsStore` and exposed through `SessionController.lyricAlignment()`)
accepts a fourth value, `classic`. Ownership:

- `StageLyricLayout` is the sole owner of the classic look: a `Classic` value
  spec (stroke ratio derived from the 0/1/2 outline level), `setSungState`
  per row, and `fit(text, paint, preview, previewPaint, w, h, gap,
  minPreview, topAlign, bottomAlign)`; the legacy 7-arg `fit` delegates with
  the same alignment for both rows, so every existing render path is
  unchanged. Drawing is outline-first / fill-second (`paintClassic`), and the
  existing sweep (`drawHighlight`) routes its repainted region through
  `paintSung`, so swept glyphs keep the outline while turning navy/white.
- `LyricStage` (live stage) and `StageView` (fullscreen/PiP) each compute the
  classic flag as `"classic".equals(alignment) && !interlude` at their
  existing style-refresh points: they clear the drop shadow on their two
  lyric paints, request the staggered pair (ALIGN_NORMAL top / ALIGN_OPPOSITE
  bottom), set the per-slot sung state from the active cue index, and anchor
  the block like the bottom alignment.
- `MainActivity` exposes the option in the alignment pill group (index 3) and
  `MiniStagePreview.drawClassicPair` renders the same navy/white constants so
  the editor preview mirrors the live stage.

The interlude never goes classic, and non-classic frames pay no extra work:
the gate is a string compare on the existing alignment value, and the extra
`fit` overload is a pure delegation.

## 2026-12-17 — Stage match actions icon-only; interlude no longer shown during playback

Device screenshot (v1.0.0.1124) showed three defects on the Stage: (1) the
match-row actions above the stage (Reserve / Play / Add to playlist) were
mangled — the Play action rendered its play icon **plus** a wrapping "▶ PLAY"
text label inside the 40dp pill ("PLA / Y"), and the glyphs sat off-centre;
(2) the pre-song interlude (interlude artwork carrying the countdown "3" and
the "Get ready to sing…" line) was still owning the stage once the song had
started and the lyrics were already loaded.

Two fixes at the owning boundaries:

- `SessionController.interludeShownNow()` now returns false while the current
  song is actually playing (`playing == true`) and carries timed lyrics. Every
  interlude gate (embedded `StagePresenterImpl`, fullscreen/PiP `StageView`,
  `InterludeVideoHost`, watermark selection) therefore drops the interlude
  text, artwork and countdown art the moment audio starts; the lyric stage
  owns the stage from its first preloaded (dim) line — the standard karaoke
  intro. Cueless songs keep the interlude during playback (it is their only
  stage content); the between-song wait (nothing playing) is unchanged.
- `HomeScreen.addMatchAction` builds the three Stage match-row actions as
  icon-only `ImageView` pills: one `CENTER_INSIDE` glyph centred in the same
  40×36dp geometry, no text label. Tints, pill backgrounds, tags, content
  descriptions and the generation-fenced click dispatch are unchanged.

`tools/tests/test_android_stage_result_actions.py::test_direct_play_does_not_
change_up_next` was stale on main head (it pinned the removed "+ RESERVE"
label) and is re-pinned to the icon-only construction: ImageView +
CENTER_INSIDE, no `setText`/compound drawables in `addMatchAction`, and the
old label literals absent. Device visual acceptance is separate.

## 2026-12-17 — MIDI pitch safety for extreme RPN/portamento data

The Android SoundFont wrapper now protects playback from portamento and extreme pitch-control sequences such as the `Later` opening. Root cause: the E7 engine's MIDI-spec portamento renders a lead channel that sets CC65=127 with a long CC5 glide time as a sustained sliding tone (the "howl") that the reference karaoke arrangement does not have; the file's RPN-0 pitch-bend range is actually a normal 2 semitones, so clamping pitch bend alone does not remove it. KANTA therefore treats E7 portamento as intentionally unsupported at the wrapper boundary — CC65 (portamento switch) and CC84 (one-shot) are dropped before reaching the engine — restoring the pre-E7 behaviour the SHUB song corpus was authored against, while ordinary notes and pitch bend are unchanged. The RPN-0 pitch-bend data-entry clamp (±24 semitones) and the `tsf_reset_channels()` call on seek replay are retained as secondary guards. The fix is a global decision at the safety boundary, not a song-name special case. A negation-proofed native regression (`portamento_neutral_checks`) fails on the unfixed engine (the note onset glides off-pitch) and passes with the fix; a spectrogram A/B against the reference karaoke track confirms the sweeping glide is replaced by discrete notes. Focused host wiring tests, native SoundFont regression, assembleDebug, lint, ktlint and detekt pass locally. Device A/B listening remains the final acceptance step.


## 2026-12-16 — SoundFont output headroom adjustment

The Android SoundFont wrapper now starts the synth at **-3 dB global gain** instead of -9 dB. This restores 6 dB of output level for the reported minimal/quiet instruments while retaining 3 dB of peak headroom; Android `AudioTrack` still owns the user volume control. The output limiter remains user-controlled and off by default. The submitted playback capture measured approximately -30 LUFS integrated with a -10.4 dBTP peak before this adjustment, confirming the issue was objectively under-level rather than only a timbre preference. Native SoundFont regression tests remain green; device listening is required to confirm punch and avoid clipping with the user's soundfont and songs.


## 2026-12-16 — Audio controls and queue interaction release follow-up

The Android follow-up adds persisted output controls and queue interaction polish. The new SoundFont output limiter is exposed through native C, JNI, playback-worker dispatch, and the SoundFonts page; it is **off by default** and only changes audio when the user enables it. Reverb pre-delay is exposed as a persisted 0–100 ms slider and is applied on the playback worker. Existing reverb/chorus controls remain compatible. Up Next search results now provide Reserve, Play, and Add to playlist actions; result scroll position is retained across session publishes/reservations, and action icons use fixed bounds for consistent sizing. Countdown presentation is lyric-aware: when timed lyrics exist, the large sticker does not cover them and the lyric-stage countdown dots remain available. Local validation: focused host wiring tests, `assembleDebug`, lint, ktlint, detekt, and the native SoundFont regression pass. Device UI/audio acceptance remains separate.


KANTA's vendored TinySoundFont pin is `40cb7de6f45c994732536254f7343a05071d818b` (`kanta-vendor-40cb7de`), tracked in `vendor/PROVENANCE.json`; `tsf.h` and `HARDENING.md` are byte-identical to the fork revision and `stb_vorbis.c` is unchanged. Versus the previous `ec03b9b` pin the engine adds E7 portamento, E9 same-note retrigger + weighted voice stealing, E10 per-voice effect buses (Freeverb) + GS/XG effect macros + `tsf_set_reverb_predelay`, E11 spec-correct SF2.01/04 modulators, E12 GS Tone Modify/drum NRPNs (opt-in), E13 `tsf_set_limiter` (off by default), E14 zero-copy sample APIs and E15 ARM render-loop optimisations (bit-identical audio). The app calls none of the new APIs: the mapped-lazy load path (`tsf_load_lazy_mapped`, `tsf_prefetch_preset`, `tsf_set_lazy_cache_limit`, `tsf_find_smpl`) is untouched, the limiter stays off, and the E8 SF2/FluidSynth level-curve default is unchanged. Existing effect wiring (`setReverbParams`/`setChorus*`) stays source-compatible; with reverb/chorus enabled the wet path is now E10's per-voice Freeverb. Host/native checks do not constitute device audio acceptance.

## TinySoundFont E8 level-curve default (2026-12-15)

KANTA's vendored TinySoundFont pin is `ec03b9bff848ba84114d334cb1f16eec03611aee` (`kanta-vendor-ec03b9b`), tracked in `vendor/PROVENANCE.json`. The app uses the engine's SF2/FluidSynth default curves, not `TSF_COMPAT_CLASSIC_CURVES`: velocity attenuation is `min(96,-40*log10(velocity))`; CC7 and CC11 each add `min(96,-40*log10(value/127))` dB; initial attenuation is scaled by 0.4. `kanta_sf_midi` already forwards CC messages to `tsf_channel_midi_control`, so CC7/CC11 need no separate JNI/API path. This is a default audio-level behavior change; the compatibility flag remains an engine option but is not selected by KANTA. Host/native checks do not constitute device audio acceptance.

## Humanizer tempo-map lookup: binary search (2026-12-14)

The humanizer's metrical grid (`MidiHumanizer.Grid`) resolves each note's
tempo via `markAt`, called 2–6 times per note (accent position, jitter
hash, pocket check, swell eligibility). The parser emits tempo marks
time-sorted (all events sorted by tick+sequence before the map is built;
non-positive tempos rejected), so `markAt` is a binary search for the
rightmost mark with `milliseconds <= note.ms`: O(log marks) per lookup
instead of the linear scan that made a dense-tempo-map ballad cost
O(notes × marks) on the load worker (field freeze KANTA-9d2f38c6, v1102).
The result is bit-identical to the scan, including
duplicate-millisecond marks.

## Rule-based MIDI humanization pre-pass (Phase 4, 2026-12-13)

`ph.kanta.reborn.core.MidiHumanizer` is a single deterministic, rule-based
transformation over the parsed `MidiLyrics.Document` message list. The
playback worker (`SoundFontPlayback`) runs it once per track before the first
message reaches the native SoundFont engine, so seeking and tempo changes
never re-humanize. No ML, no new dependencies.

Rules: metric accenting (velocity, from the file's time signature — beats 1
and 3 boosted, backbeats moderate, off-grid 8th/16th notes lowered; scaled by
`min(1, 20/spread)` so wide source dynamics keep their shape), chord voicing
(3+ simultaneous notes: top +10, inner −4), hash-seeded Gaussian jitter (±7,
σ 5), chord roll (8–20 ms per ascending note on piano/guitar families, drums
excluded), ballad pocket (per-segment tempo < 120 BPM: snare 10–25 ms behind
grid, kick/bass stay on grid), percussion life (±3–8 ms on hi-hats and
secondary percussion), smart sustain pedal (CC64, injected only when the
source stream has no CC64; pedal up 15 ms before, down 3 ms after each
chord strike), and CC11 expression swells (85→115 parabolic arc with tail
taper, injected only when the source has no CC11).

Invariants held by construction: velocities clamped to 1..127, no event moves
earlier than its source time, the output timeline is non-decreasing, note
on/off pairing is preserved (releases move with their strike), and injected
controllers are rate-limited (≤ 8 CC events/second/channel; a pedal
up/down pair is one atomic gesture and can never be split by the cap). All
random offsets derive from a hash of (file fingerprint, channel, tick, key),
so the same input file always produces byte-identical output events.

Boundedness: every injected stream is capped per note — swells at 64 events
(`MAX_SWELL_EVENTS`, the step widens so the arc still spans the whole note).
The swell step comes from the file's own tempo, so a corrupt absurdly-fast
tempo meta cannot turn one sustained note into an allocation storm that
stalls the playback worker (field freeze KANTA-59965183; regression test
`absurdTempoSwellIsBounded`). Load failures are no longer silent:
`SoundFontPlayback.loadError()` carries the exception, `SessionController`
records it in diagnostics, and the Stage shows "Load failed: …".

Boundedness: every injected stream is capped per note — swells at 64 events
(`MAX_SWELL_EVENTS`, step widened so the arc still spans the note). The swell
step is derived from the file's own tempo, so a corrupt absurdly-fast tempo
meta cannot turn one sustained note into an allocation storm that stalls the
playback worker (field freeze KANTA-59965183). Load failures are no longer
silent: `SoundFontPlayback.loadError()` carries the exception,
`SessionController` records it in diagnostics and the Stage shows
"Load failed: …".

Boundedness: every injected controller list is capped per note (swells at
64 events, `MAX_SWELL_EVENTS`). The swell step is derived from the file's
own tempo, so a corrupt absurdly-fast tempo meta cannot turn one sustained
note into an allocation storm (field freeze KANTA-59965183, v1100).

Load-failure visibility: `SoundFontPlayback` captures the load exception
(`loadError()`) and `SessionController` records it in diagnostics and
surfaces "Load failed: …" on the stage, so a song that never becomes ready
can no longer fail silently.

## Idle standby ownership vs. interlude (2026-12-13)

The between-song interlude owns the stage only while a song is bound. The embedded
presenter computes `interludeShown = current != null && interludeShownNow() &&
foregroundActive()`; the `current != null` term keeps the ready-to-sing standby
prompt (`StagePresenceOverlay`: K A N T A / THE STAGE IS YOURS / `000000`) visible
at true idle, where `interludeShownNow()` is also true but no performance context
exists. The playback-feedback cue is status-only (`Loading next song…` /
`Resuming song…`) and never mirrors a countdown — the artwork countdown remains the
single countdown display. Fullscreen keeps the simpler `current == null &&
!isPlaying()` standby rule, which is unaffected.

## Lazy sample loading in the bank-open path (2026-12-12; implemented 2026-12-13)

History: the pinned `b7692fe` revision's lazy path was unsafe (zero-fill
loader, no-op prefetch), and a later commit claiming completion was also
found dead-on-arrival and rolled back (see RECONSTRUCTION.md). The defect is
fixed in fork revision `992b46b` (mapped-memory design): `tsf_load_lazy_mapped`
parses metadata only and points `fontSamples16` at caller-owned sample bytes
(an mmap'd file region); the smpl chunk is never decoded or copied and the
render path is untouched, so lazy playback is bit-identical to eager.
`tsf_prefetch_preset` warms the pages a preset will read under the advisory
`tsf_set_lazy_cache_limit` budget; `tsf_close` never frees caller-owned
bytes and unmaps only a mapping the engine created itself.

`kanta_sf_open_lazy[_fd]` maps the bank read-only, validates structure
(`sf_validate`, metadata-only), refuses SF3/Ogg banks (the lazy path is
PCM16-only; the eager fallback decodes them), locates the smpl chunk with
`tsf_find_smpl`, applies the same region-bounds guard as the eager open, and
keeps the mapping for the bank's lifetime (`kanta_sf_close` unmaps it).
`SoundFontSource.open()` prefers the lazy open — setting the 256 MiB
prefetch budget and warming the default karaoke preset (`prefetchProgram(0)`)
— and falls back to the verified eager file/descriptor loader for refused
banks. Library/download validation remains structure-only and does not
decode the bank's sample PCM.

## Mode-aware bank select and program change (2026-12-14; fork revision `a172c54`)

The pinned engine tracks the current bank select per channel (CC0 = MSB,
CC32 = LSB, already handled by the generic `0xB0` → `tsf_channel_midi_control`
route) but, before `a172c54`, applied it mode-agnostically: a program change
selected from `(CC0 << 7) | CC32`, so a GS file sending `CC0=8, CC32=0`
computed bank 1024 (absent) and `tsf_channel_set_presetnumber` silently fell
back to bank 0, dropping GS variation tones. FluidSynth defaults to
`midi-bank-select = gs` (MSB-only).

`a172c54` adds `tsf_set_bank_mode`/`tsf_lock_bank_mode` (enum `TSFBankMode`:
GS default, GM, GM2, XG, MMA), `tsf_channel_program_change` (resolves the
preset from the bank mode + CC0/CC32 + the channel's drum flag, with the
bank-0/program-0 fallbacks and a keep-current on no-match) and a pure
`tsf_resolve_preset` (the same rules, no channel side effects). `kanta_sf_midi`
routes program change (`0xC0`) to `tsf_channel_program_change`, and
`kanta_sf_prefetch_program` resolves via `tsf_resolve_preset` (mode/fallback-aware)
instead of a raw bank-0 `tsf_get_presetindex`. The default bank mode is GS,
matching FluidSynth; nothing in the app sets a different mode yet. The
prove-it-first regression (CC0=8 → bank 8) lives in the fork's `tests/bank.c`
against a multi-bank fixture (`examples/multibank.sf2`).

## TSF GS effect presets (2026-12-12)

Effect state lives in `SessionController` (reverb/chorus: mode 0 = engine
defaults, 1 = GS preset, 2 = custom params) and flows through the existing
backend boundary: `applySoundFontEffects()` targets the active playback and
`applyStoredEffects(candidate)` runs in `startReady` after
`candidate.controls(...)` for every freshly prepared `SoundFontPlayback`.
`SoundFontPlayback.effects()` enqueues one worker task per change that
switches reverb then chorus into the requested mode; the first call
captures the engine's stock parameters so "None" restores the actual
defaults. Non-SoundFont playbacks are unaffected (the calls are guarded by
`instanceof`). The UI is the SoundFonts page: `effectPresetRow` renders
the labeled chip picker and `customEffectsPanel` renders the advanced
steppers; both route through the session setters.

## Channel-pressure (0xDx) delivery and parse (2026-12-14)

`MidiLyrics` parses channel voice data counts per the SMF spec: `0xCx`
program change and `0xDx` channel pressure carry ONE data byte; 0x8x/0x9x/
0xAx/0xBx/0xEx carry two — `(status & 0xe0) == 0xc0 ? 1 : 2`.
`SoundFontPlayback.deliver` is the single dispatch point: payload →
`NativeSoundFont.sysexGs`, 0xAx → `keyPressure`, 0xDx →
`channelPressure` (engine `tsf_channel_set_pressure`, SF2 modulator source
13), default → the existing 3-byte `midi`. (The 2026-12-12 section below
describes the superseded glissando-note-on reading of 0xDx.)

## TSF FluidSynth-parity MIDI wiring (2026-12-12)

> **SUPERSEDED (2026-12-14):** the 0xDx "portamento note-on, two data
> bytes" and `noteOnGlissando` route described here were wrong; 0xDx is
> one-data-byte channel pressure. Reverted — see the 2026-12-14 section
> above. SysEx capture and 0xAx key pressure remain valid.

The MIDI event pipeline is unchanged in shape: `MidiLyrics` decodes SMF
into a timestamped `Message` list and `SoundFontPlayback` walks it while
rendering. What changed is what the message stream carries and how the
worker routes it. `Message` gains an optional `payload` (raw Roland GS
SysEx, F0/F7 stripped) and 0xDx portamento note-on now parses with two
data bytes. `SoundFontPlayback.deliver` is the single dispatch point:
payload → `NativeSoundFont.sysexGs`, 0xAx → `keyPressure`, 0xDx →
`noteOnGlissando`, default → the existing 3-byte `midi`. The engine
itself is untouched (read-only vendor code); CC66 sostenuto, NRPN GS key
shift and CC65 portamento time were already latched by the engine's CC
path and remain so.

## Kotlin phase 4 — KantaNowPlayingScreen (2026-12-12)

Phase 4 slice 3: `KantaNowPlayingScreen`, the now-playing projection, is
now Kotlin with an unchanged public API. `MainActivity` keeps its
13-method `Listener` anonymous class and `setSongInfo`/`setLyrics`/
`setProgress`/`setTimes`/`setPlaying`/`setTransportCapabilities`/`setKey`/
`setTempo` call sites verbatim. The screen remains a read-only projection:
all playback intents go back through the listener to `SessionController`.
When no stage view is supplied it renders the idle lyrics prompt; when a
stage view is supplied it is re-parented into the screen's stage slot.
The responsive Key/Tempo `onMeasure` container and the
`CompactLandscape`-driven relayout are unchanged.

## Kotlin phase 4 — KantaQueueScreen (2026-12-12)

Phase 4 slice 2: `KantaQueueScreen`, the Up Next split screen, migrated to
Kotlin with an unchanged public API. The `Listener` keeps its seven
members (including the default `onSearchEdited`); `MainActivity`
constructs it and `HomeScreen` plus `MainActivity` call the static
`formatPill`/`genrePill`/`haystack` helpers, which now live in a
`@JvmStatic` companion object. Drag reorder commits the full `UUID` order
unchanged (keyed by `R.id.kanta_queue_entry_id`); the reserved-pane header
and plural song count are unchanged. `SessionController` and the
publish/rebuild fences in `MainActivity` remain Java.

## Kotlin phase 4 — BrowserFilter (2026-12-12)

Phase 4 (feature-level presenters and screens) starts with `BrowserFilter`,
the stage browser's presentation helper, migrated to Kotlin with an
unchanged public API: `shouldBlock` (null-safe, `Locale.ROOT` lowercase,
trailing-dot strip, exact or `.`-suffix host match against the 20-host ad
list) and `isValidUrl` (http/https scheme, non-null host, no userinfo).
`StageBrowser.java` keeps its field and both call sites unchanged.
`SessionController`, the browser mount ownership in `MainActivity`, and the
remaining screens stay Java.

## Field fixes: stranded queue, between-song interlude, loop isolation (2026-12-12)

The SO-51A field report (v1.0.0.1088) found Play/Next silently dead after a song.
`CountdownStage` is a `View`; when its host detaches (rotation, PiP enter/exit,
fullscreen rebuild — all present in the report's event log) the count cancelled
without completing, so the session's `pending` start never ran and `loading`
stayed true, no-opping every later `next()`/`toggle()`. The view now completes a
running countdown on detach; `stillPending()` in the session already decides
whether to start (foregrounded) or discard (hidden) the prepared song. Silent
`next()`/`toggle()` rejections record `Next ignored`/`Play ignored` breadcrumbs.

Interlude visibility: `preSongInterludeActive()` only covers a loaded song's
intro; `interludeShownNow()` also covers the between-song wait. Both stage
renderers (embedded `StagePresenterImpl`, fullscreen/PiP `StageView`) now gate
the interlude text/image on `interludeShownNow()`, suppress the ready-to-sing
prompt under it, and animate between-song interludes. The countdown dots
(between-song number cue) are dp(9) at full brightness.

The intermission loop gate in `updateIntermission()` additionally requires
`pending == null && player == null`, closing the startReady-to-started window
where the loop could share audio time with the song and reach the microphone
during scoring. `MainActivity.render()` rebuilds the page on every session
publish; while a menu slider is dragged (`draggingMenuSlider`, attached-bar
checked) it refreshes the stage in place so the thumb never snaps back. The
playback-effect setters publish after applying, so the picker UI reflects the
selection immediately. Effect mode/preset/custom values now persist through the
existing `stage-options-v1` preferences owner and are restored with bounded,
finite-value parsing when `SessionController` is constructed. Intermission's
Music panel shares the same effect setters and preset state as SoundFonts, with
short long-press tooltips and TalkBack descriptions. A SoundFonts-page quick
toggle applies Hall 1 reverb + Chorus 2 together or returns both to engine
defaults; individual presets remain independently selectable below. The
supplied MIDI-engine image is a dedicated SoundFonts-page highlight card.

The interlude countdown/progress pill now has separate embedded and fullscreen
projections bound to the same session timer, including the Start now action.
The Stage header no longer mounts the Wi-Fi/remote-status badge. During the
vocal countdown, the interlude alpha reaches zero at the exact session countdown
endpoint; the lyric renderer does not add a second outgoing ghost fade over that
boundary.

The Stage row again includes a separate Next action after owner device feedback;
it calls `SessionController.next()` independently of Play/Pause. Play from idle
still starts the next reserved song. Fullscreen Next is unchanged. A Stage HUD
status pill projects the controller's existing `loading` state as “Loading next
song…” and its `resuming` transition as “Resuming song…”. It is presentation
feedback only: the controller still serializes loading and rejects overlapping
transport operations. The outgoing SoundFont is still released before the next
bank opens to avoid overlapping large sample allocations.

The follow-up device report found the between-song stage blank: `LyricStage`
returned immediately for idle standby before drawing the active interlude, and
no lyric cues existed to reach its pre-cue interlude branch. Idle interlude now
keeps the lyric surface active and can render with an empty cue list, without
introducing a fake cue. The default three-second legacy auto-advance now exposes
its deadline through `interludeTimerEndsAt`, so the existing Stage HUD countdown
and Start now control appear; score reveal/audio holds are unchanged.

## Up Next ticker short-metadata bounds fix (2026-12-12)

`UpNextTicker.bounded()` must return strings already within the code-point limit
before calling `offsetByCodePoints(0, max)`. The previous order computed the
truncation endpoint unconditionally, so every short title or singer (common in
normal queues) could throw `IndexOutOfBoundsException` during stage rendering.
Truncation still uses Unicode code points for values over the limit. The
`test_android_up_next_ticker.py::test_short_metadata_returns_before_codepoint_truncation`
contract pins the ordering, while the existing `RuntimeChecks.upNextTickerChecks()`
uses short title/singer values and exercises the UI projection when run on device.

## Kotlin UI component migration wave 2.5 (2026-12-11)

Wave 2.5 migrates the remaining stateless view primitives one slice at a
time: `KantaImageButton`, `KantaSongArtwork`, `KantaTransportControls`,
`UpNextTicker`, `InlineKeyboard`. Migrated so far: `KantaImageButton` (unchanged four-argument constructor,
`setIcon`, and the `View.setEnabled` override with super) and
`KantaSongArtwork` (unchanged `setColor`, `setRadiusDp`, and rounded-rect
`onDraw`), and `KantaTransportControls` (unchanged `Listener`, 264dp fixed
button layout with weighted spacers, `kanta.transport.*` tags, and
play/state setters), and `UpNextTicker` (unchanged snapshot label builder,
`kanta.stage.up-next` tags, marquee/visibility gating, and window
lifecycle hooks), and `InlineKeyboard` (unchanged `Listener`, key tags,
digit-outline span, KEY/TEM adjustments, and the no-system-IME contract;
two private helpers keep the Java signatures under a documented
`LongParameterList` suppression). The Java sources are removed and Java
callers interop without change. Controllers, repositories, audio, and
`MainActivity` remain Java.

## Kotlin UI component migration wave 2 (2026-12-11)

Wave 2 continues the component-local migration one slice at a time: `KantaCard`,
`KantaProgressBar`, `KantaStepper`, `KantaTabSelector`, `KantaSearchBar`.
Migrated so far: `KantaCard` (unchanged `FrameLayout` base, glass background,
16dp padding, `setContent`), `KantaProgressBar` (unchanged 0..1 clamped
progress, track/progress colors, and rounded-caps `onDraw`), and
`KantaStepper` (unchanged `OnChangeListener`, 48dp touch targets, and
`kanta.stepper.*` tags), `KantaTabSelector` (unchanged
`OnTabSelectedListener`, weighted tab layout, pressed/selected glass states,
and content descriptions), and `KantaSearchBar` (unchanged hint, focus,
embedded-keyboard mode, and editor-action/text-watcher forwarding). The Java
sources are removed and Java callers interop without change. Controllers,
repositories, audio, and `MainActivity` remain Java.

## Kotlin UI component migration (2026-12-11)

Five presentational components — `KantaMediaRow`, `KantaSectionHeader`,
`KantaScreenHeader`, `KantaIconButton`, `KantaButton` — now live in Kotlin
under `ui/components/`, keeping the Java `LinearLayout`/`Button` APIs so
Java callers interop without change. Controllers, repositories, audio, and
`MainActivity` remain Java; the migration is component-local and additive.

## Intermission portrait mount repair (2026-12-11)

The InterludeEditorWorkspace is a fixed sibling host in `utilityContent`; its
body must not be reparented into the Queue viewport. The portrait renderer now
leaves the body with the fixed editor host path, while Queue alone receives the
bounded queue viewport. This preserves the workspace's measured preview/rail/
panel composition across launch and configuration changes.

## Kotlin-first Android transition (2026-12-11)

The Android module now enables Kotlin 2.2.21 alongside the existing Java 17
source set. New work is Kotlin-first, but the current Activity/custom-view UI,
controller, repositories, and native audio engine remain Java-compatible and are
not wholesale-rewritten. `KotlinInteropSmoke.kt` verifies the Kotlin-to-Java seam
against `KantaLiquidGlass`. `docs/DESIGN_SYSTEM.md` defines the incremental Glass
UI and architecture contract; it does not claim that ViewModel/StateFlow or DI
has been retrofitted across legacy screens.

## Stage badge placement and fixed Up Next frame (2026-12-10)

The Stage badge remains one `StageSongBadge` bound from `SessionController`.
`MainActivity.addStageChrome` places it alongside the KANTA logo; fullscreen
anchors the same badge below its close/toggle control. The badge is compact
(24 dp mic well, 4 dp vertical padding) and respects system/cutout insets.
Up Next owns a fixed root frame: the search capsule/chips/result-list viewport,
divider/header, and reserved pane do not move with list length. Results and
remaining reservations have independent `ScrollView`s; slot 01 is a separate
fixed row above the reservation scroll area. The Queue destination is hosted
in a bounded viewport rather than the global utility `NestedScrollView`, and
bottom navigation remains outside it. Drag uses reservation IDs to reorder
across the fixed slot boundary without introducing a second queue owner.

## M3 menu, centered fullscreen badge, and feed rollback (2026-12-10)

- **M3 menu** — `MenuSurface` re-implements the M3 tokens programmatically
  (squircle tint wells, 64dp m3Row tap rows, status pills) since this app is
  dependency-free Java without Material. The hub assigns per-row accent tints.
- **Fullscreen badge** — `StageSongBadge` is mounted top-center in
  `StageSurface` and centres below the close toggle in both orientations.
  `anchorBelowFullscreenToggle` keeps the badge inset; the surface overlay
  inset is merged via `noteTopObstruction`.
- **Rollback** — `updates.json` gains an optional `previousAndroid` artifact
  list (the prior v2 release). `prepare-update-feed.py` carries it forward;
  `UpdateManifest` validates it and refuses a non-older version; the Settings
  App-update dialog adds "Roll back to previous version", and
  `AppUpdateManager.rollbackToPrevious` downloads/verifies/installs it with
  the same SHA-256 + signer + size gates as a forward update.

## Shared Stage song badge (2026-12-10)

`StageSongBadge` is a read-only projection of `SessionController.currentSong()`.
`StagePresenterImpl` mounts and binds it for embedded Main Stage; `StageSurface`
mounts and binds the same component for fullscreen and external displays. The
badge contains metadata title and artist as distinct lines, uses the provided
glass/mic resources, marquee title text, and system-bar/display-cutout insets.
It stays visible in idle with a localized-ready/select-song prompt. The title
and artist are centered on the embedded Main Stage and the fullscreen badge is
centered below the fullscreen toggle. The old centered title line has been
removed from both `StageView` and `LyricStage`; lyric-show-title no longer
creates duplicate text (its countdown spacing behavior remains). A bottom-
obstruction inset keeps the badge above the ticker or fullscreen dock. Neither
stage surface owns playback/song state.

The embedded key/tempo readout is mounted below the KANTA identity; fullscreen
mounts the same readout below the fullscreen control rather than in the header,
so it cannot obstruct stage content. The disconnected remote indicator is
icon-only and does not render the old `Offline` caption; the retired resource is removed. The Interlude editor's
2×4 panel grid uses symmetric horizontal margins for stable button alignment.
`SoundFontPlayback` prefers `ENCODING_PCM_FLOAT`; if the float AudioTrack
cannot be constructed, it falls back to PCM16 rendering/output through the
existing native synth without changing the primary float path.

The Interlude editor uses a shared two-line-safe pill geometry for wrapped
labels, and its Lyrics panel drives `MiniStagePreview` with sample current and
upcoming lines so font/style changes are visible immediately. Long visualizer
labels are intentionally compact: Scrolling, Blur BG, Bass Ring and Waveform.
Up Next is mounted without an outer page scroll; its search/results and reserved
queue panes retain independent scrolling while both remain visible. Countdown
visibility is owned by an active explicit countdown rather than a periodic style
refresh, and the embedded stage keeps logo/key/tempo at the upper-left while
centering only the song badge. The Intermission timer HUD is visible for the
active score/interlude transition even while the prior song remains current.

## Unified search & queue UI (2026-12-10)

- **Up Next split screen** — `ui/KantaQueueScreen` (programmatic-only, as
  before) now owns the whole destination: a weight-0.54 search pane
  (capsule, chips, result cards) over a weight-0.46 reserved pane with a
  divider bar between. It stays a pure projection: the authoritative queue
  is still `SessionController.queue`. Reserve commits through
  `reserveFromSearch` (→ `session.reserve` → publish → render), remove and
  move through the existing `session.remove/move`, and a drag drop commits a
  full id order via `onReordered`, where `MainActivity` finds the one
  displaced entry and calls `session.move(id, index)`. The screen carries no
  reservation state itself.
- **Rebuild-state restoration** — like `homeEntry` on Stage, `queueEntry` and
  `queueFilter` live on `MainActivity` and are re-applied by `restoreSearch`
  on every render, so a publish-driven rebuild keeps the in-progress query
  and chip (the debounced `queueLookup` then re-fires).
- **Chip semantics** — keyword predicates over normalized title/artist/
  filename (OPM, Pop, Duets, 90s Hits, Rock) and saved-playlist membership
  (Favorites); the format pill (KAR/MIDI) comes from the media extension.
  The library has no genre metadata, so chips never invent data — they
  filter what the text proves.
- **Stage match cards** — `HomeScreen.stageMatchCard` replaces the plain
  text row. The three actions keep their tags (`kanta.stage.match.*`),
  content descriptions and generation guards, so the runtime walk's
  one-reservable-view-per-row contract is unchanged; the dock is sized for
  two compact cards (118 dp). Device acceptance found the original action
  controls clipped: framework `Button` minimums exceeded the narrow row.
  The card now has an explicit 52 dp height and 36 dp text-view action pills.
- **Queue row identity tag** — reorder uses `R.id.kanta_queue_entry_id`
  declared in `values/queue_ids.xml` for both `setTag` and `getTag`. Never
  use a literal integer (especially 0) as a keyed tag: Android requires a
  valid resource ID and `setTag(0, value)` throws `IllegalArgumentException`
  on first reservation render. Reservation UUIDs remain presentation tags;
  queue ownership/order remains in `SessionController`.

## Duet lanes and vocal saving (2026-12-08)

- **Duet lanes** — `core/MelodyLanes` is a read-only, guide-only projection.
  It calls `MelodyTarget.candidates` + `MelodyTarget.scan` (refactored out of
  `extract`) so the lane resolver and the strict scorer share one candidate
  definition. Lanes are assigned by overlap of each track's note windows with
  the S1/S2 lyric-cue intervals; `firstSingsS1 == secondSingsS1` is treated as
  "no proof" and falls back to the single guide target for both roles.
  `MelodyLanes.extract` returns `s1`/`s2` `MelodyTarget`s plus `laneAware`;
  with no proven lanes both roles read the same target. The tuner consumes it
  via `SessionController.publishTuneTarget` (lane by duet focus, key-transposed
  and clamped to 0..127). Scoring is untouched.
- **Vocal saving** — `core/VocalCapture` is the only writer-owned capture: the
  monitor audio thread calls `prime` (raw, pre-tuner) and `commit` (tuned,
  post-chain), and `retire` closes the window. It is bounded in memory (10
  min). `core/WavWriter` is a framework-free 16-bit PCM mono WAV codec so the
  host suite verifies bytes. `SessionController.saveVocalCapture` runs on the
  IO worker, writes to `filesDir/vocals/<ts>`, and returns a ZIP
  (raw + tuned + note) built by `VocalCapture.exportZip`. `MainActivity`
  streams that ZIP from a `FileInputStream` through the existing SAF
  `ACTION_CREATE_DOCUMENT` export (new `VOCALS` request code) — no heap
  `byte[]` for a large clip, no network. Disclosure lives in `assets/privacy.txt`.

## KTV AI Auto-Tune (2026-12-08)

The optional headphone monitor gained a melody-guided vocal chain. It is a
DSP extension of the existing monitor owner, not a second capture or playback
path:

- **Placement** — `MicrophoneInput` stays the single capture owner and keeps
  its gain → dry-analysis/SPICE → monitor-gate → `DrySink` order. The monitor
  loop then runs `ChromaticPitchCorrector` (pitch) → `KtvVocalChannel`
  (compressor/EQ/de-esser) → `VocalMonitorEffects` (space) → `AudioTrack`.
  Scoring and SPICE still read the gained, ungated input upstream, so tuning
  cannot change a score.
- **No native dependency** — this repository's live path is Java
  (`AudioRecord` worker + `AudioTrack` write loop), not an Oboe/NDK callback.
  The new DSP is framework-free Java under `core/`, compiled by the host
  `coreRegression` task and executed on the existing worker thread. No NDK,
  CMake, Signalsmith or other third-party DSP was added; 16 KB page-size
  rules are unaffected because the APK's native set is unchanged.
- **Melody target ownership** — `MelodyTarget` already extracts one labelled,
  non-overlapping melody track with millisecond windows for scoring and the
  pitch guide. `SessionController.publishTuneTarget()` runs on the existing
  100 ms session tick, uses `currentMelodyNote()` (the guide target, so an
  ambiguous scoring track can still guide the voice) and adds the current key
  transpose. The audio loop only reads the published volatile note; playback
  position is never queried from the audio thread.
- **Target rule** — a melody note within ±4 semitones of the detected pitch,
  choosing the octave nearest the singer (octave equivalence), is the target.
  A note further away is treated as an intentional harmony and falls back to
  chromatic snapping; MP3/WAV songs have no melody reference and always use
  that fallback. Note windows are exact, so no semitone hysteresis is needed
  in melody mode; chromatic mode keeps its 0.6-semitone hysteresis.
- **Humanization** — the shift is `target − centre`, where `centre` is an
  exponential follow of the detected pitch with the preset's retune time
  (0 ms hard snap, 35 ms natural, 55 ms gentle). Subtracting the smoothed
  centre instead of the instantaneous estimate leaves the singer's vibrato
  and slow drift in the output (the shifter only moves the musical centre).
  A newly voiced segment ramps wet 0→100% over 90 ms so the note attack is
  not corrected. The granular shifter is the existing two-crossfaded-tap
  design with the same 2528-sample dry latency and bounded output.
- **Formants** — every melody-mode shift is clamped to ±100 cents, so the
  formant displacement is at most ~6%; the "chipmunk" regime is unreachable
  and no formant-shifting stage is required. The clamp is part of the
  correction contract, not a hidden EQ.
- **Channel strip** — `KtvVocalChannel` (host-tested) adds a peak
  compressor (−18 dBFS, 8 ms attack, 90 ms release, preset ratio, preset
  makeup), peak/shelf EQ (−2.5 dB at 280 Hz Q1.2, +3 dB at 3.2 kHz Q1.0,
  preset high shelf at 9.5 kHz) and a 6.4 kHz band-pass-detected de-esser
  (max −8 dB) that does not duck vowels. The coefficient set is recomputed
  only when the preset changes, so the audio loop allocates nothing.
- **Space** — `VocalMonitorEffects.space(mode, wet, preDelayMs)` applies a
  preset's wet amount and 25 ms wet-only pre-delay through the existing
  reverb; only the send is delayed, so dry monitoring stays aligned.
  Activating a preset selects its space (matching the Effects chips); a
  later manual chip selection wins, and leaving auto-tune restores the mode's
  own defaults.
- **Lifecycle** — the preset is per monitor run, like the previous pitch
  correction: enabling needs a verified output route, and stop/input
  stop/route loss/backgrounding retire it. Strength is a session preference
  and survives monitor restarts. A preset or strength change, an input gap,
  or a buffer discontinuity resets the tuner, channel and reverb state.
- **Not built** — the specification's Tier 2 offline "AI Studio Repair"
  render. The app records no vocal audio, so there is no source to render;
  recording would add storage and privacy behavior that requires owner
  approval. Duet-lane melody selection is also absent because
  `MelodyTarget.extract` intentionally refuses ambiguous multi-track
  melodies; the guide target remains the one reference.

## 1031 owner-device defect fixes (2026-12-08)

Four ownership/z-order defects in the redesigned menu batch:

- **Party Pads trigger overlay** — `partyPadsPage()` mounts a transparent
  `Button` over each pad tile (the runtime contract requires
  `kanta.party-pad.trigger.<slot>` to be a Button; the tile is a
  ConstraintLayout). The tile card owns the visible pad name, so the
  overlay must never paint a label: `refreshPartyPadControls()` calls
  `refreshPartyPadTrigger(trigger, slot, false)` (contentDescription is
  still updated for accessibility). The overlay is added last, making it
  the top-most child, so `btnAssignPad*`/`btnResetPad*` are brought to
  the front after mounting; without that the corner controls never
  receive a touch.
- **PDF Songbooks export ownership** — `PdfSongbooks` no longer renders
  the legacy `songbookExports` section on the visible page; the
  redesigned export cards are the only export UI. The cards still reuse
  MainActivity's export handlers by delegating to the legacy rows
  (`legacy.performClick()`), but the rows now live only in the detached
  `exportActions` container built by `wireExports`. `MenuSurface.section`
  returns the card's *content* container while adding the *card* to the
  parent, so the delegation must descend `card.getChildAt(1)`
  (`[heading row, content]`) to reach the rows — binding to the card's
  top-level children clicked the fold heading instead.
- **Interlude editor blank page (rail tag on a real view)** — the whole
  editor rendered blank below its header. `InterludeEditorWorkspace` is a
  vertical `LinearLayout` whose children are the header (wrap), the
  inflated `NestedScrollView` (`MATCH_PARENT, 0, weight 1`) and — in the
  broken build — a standalone placeholder `View` added in `setupChips`
  purely to carry the `kanta.interlude.panel.rail` tag. A bare child in a
  weighted column takes the framework's default layout params, which on the
  owner's device resolved to full column height; the weight pass then left
  the scroll a negative share (clamped to 0), so every element of the
  editor was laid out at zero height behind the header. Live view dump on
  device confirmed it: scroll at `0,349-1096,349` (0px) holding a 2093px
  content child, with the placeholder View at `0,349-1096,2695` (full
  height). The rule: a tag marker must never be a standalone child of a
  weighted column — `setupChips` now sets `kanta.interlude.panel.rail` on
  the first chip row (a real, laid-out view found via
  `root.findViewById(chipIds[0]).getParent()`).
- **Interlude editor panel stacking** — `view_interlude_editor_redesigned`
  declares `interludePanelContainer` as a vertical LinearLayout:
  `panelSectionMedia` (static image/video drop-zone slots) sits above
  `interludePanelDynamic` (the selected panel's controls). A FrameLayout
  stacked the two on top of each other and hid the slots on the Media
  panel. `InterludeEditorWorkspace.interludePanelContainer` is typed
  `LinearLayout` accordingly. The pinned `MiniStagePreview` is added with
  explicit `FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)` — the
  view has no intrinsic size and measures to zero with wrap_content
  params, which rendered the pinned monitor as an empty frame.
- **Stage art assets** — the owner's sticker artwork now ships as
  `drawable-nodpi/countdown_s1..s4.png` / `countdown_go.png`
  (768×768 RGBA; transparent background; content centered) and
  `assets/interlude/interlude-default.webp` (WebP with alpha). The 768×768
  RGBA shape is a pinned contract
  (`test_android_countdown_stickers.py`); `countdown_s5.png` is the
  previous artwork (no owner replacement was supplied). `CountdownStage`
  and `InterludeStore` are unchanged.

## SoundFonts UI redesign (2026-12-07)

`MainActivity.mySet()` builds the SoundFonts screen as a vertical card layout:
a gradient ACTIVE ENGINE card (`bg_active_soundfont_card`) shows the loaded bank
with an ACTIVE/Load state, a MY SOUNDFONTS section renders one pack card per
imported bank (Use to switch, Remove for removable banks), and a RECOMMENDED
section renders a pack card per bundled offline bank with its real download
action, closed by a shield-marked security note. The screen is assembled in code
rather than inflating the owner mockup layout, which is static and cannot express
the dynamic bank list or the runtime checks' exact button labels. The behavioral
surface is unchanged: `selectSoundFont`, `deleteSoundFont`, `chooseSoundFontFile`,
`downloadFluidR3GM`/`downloadMuseScoreGeneral`/`downloadSGMv201`, and the SOUNDFONT
import-progress attachment all remain; the runtime-check button text is preserved
verbatim.

## Imports tab UI redesign (2026-12-07)

The redesign's album placeholder string and one layout comment carried a legacy
product name and were corrected to neutral text (no behavior change).

`MainActivity.importsPage()` inflates the owner-supplied
`view_imports_tab_redesigned.xml` (constraint-based) instead of building the
source cards in code. The three import sources keep their distinct tagged action
tiles (`kanta.imports.folder/files/shubidx`), and each `MusicSource` renders the
layout's `cardLoadedAlbum` template — the active source reuses the inflated copy,
inactive sources re-inflate it — with name, a plural type·track-count, a loaded
`Switch`, show/hide tracks, generate-songbook, and remove. All existing
`SessionController` bindings are preserved (`activateMusicSource`,
`deleteMusicSource`, `canRemoveLibraryContent`). The owner layout's Material
`SwitchMaterial` is a plain `Switch` (no Material dependency; appcompat excluded);
the dynamic track count is a plural resource.

## Owner menu UI redesigns (2026-12-07)

(2026-12-07 device-check fix: `?attr/selectableItemBackground` in the redesigned
layouts bound to the AppCompat attr merged into the resource table by the
camera-view → appcompat dependency chain — the constraintlayout exclusion covers
only constraintlayout's own branch — and the KantaTheme chain (framework-only,
`android:Theme.Material.NoActionBar`) never sets that attr, so inflation crashed
on device ("Failed to resolve attribute"). The five layouts now use the
theme-independent `@drawable/kanta_selectable_ripple`, and
`tools/tests/test_layout_theme_attributes.py` forbids bare `?attr/` references in
all res XML.)

(2026-12-07 device-check fix 2: the ported Interlude media slots lost the
`kanta.visuals.interlude.image.add` / `video.add` runtime-contract tags — the
emulator checks look the add controls up by those exact tags — and the
redesigned Party Pads tiles are ConstraintLayouts while the runtime contract
requires `kanta.party-pad.trigger.<slot>` to be a Button. `InterludeEditorWorkspace`
now sets the four add/remove tags on the static slots, and `partyPadsPage()`
mounts a transparent full-tile Button (tagged, trigger, refresh target) over each
tile; the card keeps the visual design.)

(2026-12-07 device-check fix 3: the ported code declared several
`findViewById` results with the types of the old code-built views —
`Button` for the redesigned Party Pads Add-clip card (a LinearLayout) and
Assign chips (ImageButtons), and `TextView` for the Imports album action
rows (LinearLayouts with an icon + label + chevron). The Add-clip lookup
crashed the process with `ClassCastException: LinearLayout cannot be cast
to Button` on opening Party Pads. The declarations now match the layout's
element types (`View`/`ImageButton`), and the Show/Hide tracks label is
addressed through its own `tvAlbumTracksLabel` TextView inside the row.)

Three owner-supplied visual upgrades replace code-built menus with inflated
layouts (constraint-based):

- **Party Pads** (`view_party_pads_redesigned.xml`): `MainActivity.partyPadsPage()`
  now inflates a 2×4 color-coded pad grid. Each tile is a `partyPadTrigger()`
  button (tag `kanta.party-pad.trigger.<slot>`) with icon, title and a cyan/muted
  subtitle for custom vs default clips, plus per-tile Assign
  (`kanta.party-pad.assign.<slot>`) and Reset (`kanta.party-pad.reset.<slot>`,
  wired to `session.resetPad(slot)`) buttons. The mixer card holds the party
  volume slider (`party_volume_percent` readout), Stop-all
  (`kanta.party-stop-all`, wired to `session.stopParty()`) and the existing Add
  MP3/WAV flow (`kanta.intermission.audio`). Tap performs a scale-pulse.
  `refreshPartyPadControls()` updates the readouts; state stays in
  `SessionController`.
- **PDF Songbooks** (`view_pdf_songbooks_redesigned.xml` +
  `item_pdf_songbook_card.xml`): the library is a dashed import target, a songbook
  count and a RecyclerView of filename/size/remove cards (single-line middle
  ellipsis); export is two cards invoking the existing MainActivity export
  handlers. The reader, viewer and import/remove lifecycle are unchanged.
- **Interlude editor** (`view_interlude_editor_redesigned.xml`): the pinned
  workspace gains static media drop-zone slots (add/replace/clear image and
  video, dispatched through `onMediaAction`) plus the existing scale/placement
  fine-tuning in the selected panel's static host
  (`interludePanelDynamic`, which also keeps the container from hosting a single
  child).

`androidx.constraintlayout:constraintlayout` is the only new dependency and its
`appcompat` is excluded: AppCompat on the classpath activates AppCompat lint
checks across the whole codebase (29 pre-existing warnings appeared when it was
first included), and the constraintlayout widget classes reference no AppCompat
API. Lint notes on the owner-supplied layouts (hardcoded 65% volume, baseline
alignment, compound drawables, a single-child container) were resolved in the
layouts, not suppressed.


## Lyric readability, stage boundary and Hear-screen visuals (2026-12-07)

(2026-12-07 fix: `StageLyricLayout.fit()` sized the upcoming-line preview at the sung
line's size, which the emulator `StageLyricLayoutChecks` reject (the preview must be
smaller). The preview is now fitted at `fullSize * ratio`, `ratio = previewStyle /
style` base sizes, so it stays a smaller preview while the sung line keeps its fitted
size and is never reduced for the preview's benefit.)

`StageLyricLayout.preferredSize` converts its screen-proportional size with
DIP, not SP: the stage font is a function of the drawn screen, never of the
user's accessibility text scale (the formula itself is unchanged). `fit`
gives the sung line its full block — the old half-height preview budget and
82% shrink floor are gone — and the upcoming line takes only the remaining
height at the sung size, shrinking within it and dropping out when its 16dp
minimum would not fit. `StagePresenterImpl.updateTickerInsets` reserves the
Up-next ticker's resting height (off-layout measure) even while the strip is
GONE for an empty queue, so lyrics and the standby prompt never cross the
boundary; the GONE state itself is unchanged.

Lyric size is offered as five fixed presets (20/40/60/80/100) instead of a
continuous slider; `lyricScale` is bounded 0.2–1.0 and legacy values snap to
the nearest preset in the UI. The upcoming-dim slider and the mic input
sliders share chunky drawables (18dp track, 30dp thumb, 56dp target).

`KantaMicVoiceScreen` renders the voice output gain as `VoiceDial` — a
`SeekBar` subclass with a custom rotary drawing (tick ring, lit arc, centre
readout) so TalkBack scrubbing and the `kanta.monitor.gain` runtime contract
stay native. Section tabs carry leading icons, and the mic/monitor/scoring
toggles get a lit ON background in addition to their verb change.

`InterludeStore.load` falls back to the bundled
`assets/interlude/interlude-default.webp` poster when no custom image file
exists, and the default interlude mode is now `image`; a user-selected image
still wins, and clearing returns to the bundled default.

## Score reveal videos (2026-12-07)

The per-band reveal-video copy runs in `prepareScoreVideos()` on the idle
`preparation` executor, **not** on the serial `io` task that gates
`startupAudioPrepared`. Copying the ~29 MB of videos on the `io` path pushed cold
emulator startup past the CI 30 s readiness window ("Startup did not open Stage");
moving it off that path fixes the gate. The videos are only consumed at reveal, and
a reveal before the copy lands falls back to the band's static background.

The 50 and 65 renders were refreshed (2026-12-07) to the owner's revised
celebrations — assets only; the per-band loop and the muted-video/MP3-audio
behavior are unchanged.

`ScoreOverlay` (the post-song score card) owns an optional muted `TextureView`
video layer between the static BGP `ImageView` and the score content.
`StagePresenterImpl` stages the band video at reveal with
`setBandVideo(file, durationMs)`; the file and duration come from
`SessionController.scoreVideoFor`/`scoreVideoDurationMs` — the single owner of
the cached party assets, copied into `party-v1` at launch (size-based skip for
the multi-MB videos) and probed with the existing `probeDurationMs`. Visual
priority is custom tier image > built-in band video > static sticker; audio
priority is unchanged (custom tier sound > per-score track > built-in cue).
The video always plays at `setVolume(0f, 0f)` — the per-score track (or custom
tier sound) is the score's audio, never the video's embedded track — and its
probed duration extends the card's auto-dismiss window to
`max(celebration, videoDuration) + 900 ms`. A missing or failed video falls
back to the static sticker for that band, so a reveal can never go dark.
Bands without a bundled video keep the sticker path.

## User-facing documentation and website copy realignment (2026-12-06)

The root README was restored to a short user introduction per
[docs/USER_FACING_LANGUAGE.md](USER_FACING_LANGUAGE.md); two weeks of dated
engineering changelogs that had been prepended to it were removed — that detail
was already preserved in `ARCHITECTURE.md`, `TESTING.md`, `RECONSTRUCTION.md`
and `apps/android/README.md`. Public website pages (`index`, `features`,
`android`, `guide`) were updated to describe current preview features that
shipped after the last site pass: duet lyrics (two singer lanes and focus
dimming), the stage browser on the KANTA logo (Sing King Karaoke default, light
ad filter), and the vocal countdown. The stage browser is described as a light
filter, not a guarantee of ad-free YouTube.

## Idle Stage projection — local candidate

`StagePresenceOverlay` is a read-only shared embedded/fullscreen/external view.
Each host supplies its existing controller-owned queue snapshot before the
interlude ticker applies its display filter; only the first reservation's Song
title/artist are projected, never a second queue or singer substituted for artist.
Empty snapshots clear stale metadata and hide NEXT ON STAGE/title/artist/Play.
Home retains entry ownership and secondary surfaces receive that entry without
changing lookup validation. `000000` is an empty/non-numeric display fallback,
not a default input or padding rule. Score/performance exclusion is unchanged.

Accessible TextViews form one measured, centered hierarchy over the existing
background with a dark scrim. Font metrics and host bounds determine stack fit;
long metadata ellipsizes. The code uses one cached metallic-gold shader and a
reused matrix updated from the actual font size/baseline after layout, without
per-frame allocation or animation. The painted line–diamond–line is decorative.
Texture callbacks still exclusively own live-frame evidence; removing the idle
equalizer does not fabricate video liveness. No browser, keypad or dock redesign.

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

## ## 2026-12-04 — Countdown badge placement and bottom lyrics overlap

Two layout fixes following on-device feedback:

1. **Countdown badge repositioned.** `CountdownStage` is no longer a full-screen `MATCH_PARENT` overlay that blocked the upcoming lyrics. It is now a compact square badge (`BADGE_SIZE_DP` = 152dp) centered in the stage content, with `startCountdown()` still calling `bringToFront()` and `dismissFinalCue()`, so the cue remains visible above the stage content and clears exactly as before.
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

## 2026-12-04 — Countdown artwork lifecycle, updater progress and OS exit evidence

**Countdown artwork contract:** `CountdownStage` owns the sticker bitmaps and their decoder, and both must live no longer than the countdown. One decode per slot (`decoding[]` claims a slot while queued or running, so a second `start()` cannot re-queue it), only the steps the configured countdown can reach, and no decoding while the countdown is hidden. `artGeneration` fences completions so a decode finishing after `cancel()`/detach is recycled instead of installed. Window-hosted countdowns build a fresh view per cue, so `onDetachedFromWindow` bumps the generation, shuts the decode worker down and recycles the stickers; `onAttachedToWindow` re-decodes for a stage that keeps running. Drawing applies the fit **and** pop scale to the canvas and draws the bitmap centred — applying the fit scale to the offsets alone paints the native 768×768 art off-centre. Public surface stays `start`/`cancel`/`dismissFinalCue`/`BADGE_SIZE_DP`.

**Updater progress:** the check and download callbacks must share `MainActivity.showUpdateProgress(bytes, total)`; a callback that advances only the bar drops the downloaded/total counter from the dialog.

**Diagnostics:** the support report may list up to three recent `ApplicationExitInfo` records for this app's own package, exporting only numeric reason, status, timestamp, PSS and RSS. This is the evidence that survives native aborts and OS low-memory kills, which the Java uncaught-exception handler cannot see. Never read or export descriptions, traces, process names or process-state summaries; bound both the query and the printed output; degrade to a constant line on older API levels, missing service, empty history or service failure.

**Open:** the Next-during-song black screen with the app closing on build 1008 is **not** root-caused. No playback/native teardown defect was found; the two-bank SoundFont handoff is a proven transient multiplier that predates that build. OOM is unproven (`trim-memory level=5` is TRIM_MEMORY_RUNNING_MODERATE). Treat the OS exit reason as the decisive next datum, not the memory checkpoint.

## 2026-12-04 — Per-score background (BGP) artwork

The post-song score reveal now shows the band's celebration artwork behind the floating score.
- **Artwork:** `drawable-nodpi/score_bg_{100,90,80,65,50}.webp` — owner-supplied die-cut celebration stickers (transparent, quality-90 alpha WebP, trimmed) matched to each `ScoreResultTier` (EXCELLENT→100, GREAT→90, GOOD→80, RISING→65, KEEP PRACTICING→50).
- **Rendering:** shown whole via `FIT_CENTER` — a cover crop would clip the wavy sticker border; the stage remains visible around the sticker.
- **Override:** A user-set custom tier image (Scoring presets) takes the same decode path and supersedes the built-in art; the former small inline image slot was removed as it duplicated the BGP.
- **Ownership:** `ScoreOverlay` is the single owner. Decoding runs on a daemon `kanta-score-background` thread with a generation guard (stale decodes dropped on re-show/dismiss); user picks are sample-size capped; bitmaps are recycled on replace and dismiss. Non-reportable results show no artwork.
- **Readability:** a soft centre radial spotlight (`focusGlow`, dark→transparent) sits between the BGP and the score content. No full-screen scrim — that would flatten the stage and the sticker's outer artwork.

## 2026-12-04 — Duet Mode lyric engine

The Android lyric engine now supports explicit Duet Mode via a backward-compatible prefix tag ` {duet:ROLE;cue=TYPE;dur=MS;group=ID;lane=HINT}`.
- **Role & Timing:** Supports `S1`, `S2`, and `BOTH`. `SOLO` replaces the current line; `HANDOFF` preserves the outgoing line until the incoming activation; `OVERLAP` extends the outgoing line's life by the specified `dur` (ms).
- **Resolver:** `DuetState` provides a deterministic projection of active and "get-ready" (800ms) cues. `S1` and `S2` roles are rendered in dedicated lanes (lane 0 and 1) with `BOTH` appearing as a unified line in a separate lane (lane 2).
- **Visuals:** A new `DuetRenderer` handles the shared compact stacked layout used across `StageView` (fullscreen), `LyricStage` (embedded), and `MiniStagePreview` (editor).
- **Focus:** A persistent `duetFocus` setting (`ALL`, `S1_FOCUS`, `S2_FOCUS`) allows dimming the non-focused singer without altering timing or layout.
- **Baseline:** Untagged legacy lyrics preserve the existing ping-pong alternating behavior.
- **Verification:** Validated via `DuetRegressionTests` pinning tag stripping, fragment offsets, duration-based overlap, and role emphasis. Core regressions pass.

## 2026-12-03 — Import callback ownership

Terminal import snapshots and Activity callbacks have separate lifetimes. `SessionController.completeImportProgress` retains the source/result snapshot but detaches its Activity listener and the repository dispatcher before notifying the captured callback. This restores cleanup removed by the inline-progress change and prevents duplicate terminal notifications to the same listener. Navigation can still replay the stored outcome to a newly attached listener; Stage ownership is unchanged.

## 2026-12-03 — Interlude panel grid, universal button outlines and fullscreen cleanup

The Interlude Editor panel selector below the Mini Stage now uses two fixed rows instead of horizontal scrolling. Shared primary/secondary/menu buttons use the Imports-style blue divider outline, with the existing pressed-state emphasis retained. Fullscreen no longer mounts the redundant “Reserve a song to begin” standby TextView; the fullscreen presence overlay and normal Stage standby behavior remain intact. Local contracts, Android compilation, core regression and lint pass; emulator and physical-device visual acceptance remain pending.

## 2026-12-03 — Practice-lane runtime contract correction

Run `47111431051` at `2e3a282` failed `openStagePracticeShortcut` with “Practice lane must stay bottom-anchored inside the visible Stage”. The old assertion expected three presenter-parent hops, but `KantaWorkspace.addPersistentLayer` adds the presenter directly: presenter → workspace → stageLayers (two hops). Its fixed 32dp maximum gap also contradicted `updateStagePracticeInsets`, which uses `max(8dp, visible ticker measured height + 10dp)`. No log evidence supported the earlier compositor/top-coordinate explanation; it is withdrawn.

The runtime check now verifies the actual ownership, all four containment edges against the presenter, bottom gravity and exact measured ticker inset, with bounds/margin/hierarchy diagnostics on failure. Production layout is unchanged. `test_android_stage_practice_lane.py` pins both the assembly and runtime contract; the updated guard fails against the previous assertion. Full Python contracts, Android main/test compilation, core regression and zero-debt debug lint pass locally. Exact-head emulator acceptance must be checked separately; local compilation is not device validation.

## 2026-12-03 — Score presentation presets and song-aware pitch guidance

Android now exposes the five built-in score bands in Voice & Scoring → Scoring: Excellent Singer, Great Singer, Good Singer, Rising Star and Keep Practicing. Each band can retain its built-in label/visual/cue or persist a user text override, Android document-backed image override and sound override; reset restores the built-in presentation. Custom tier audio replaces the bundled completion celebration for that tier without reassigning shared Party Pads. Score measurements and reportability gates remain unchanged. The Stage pitch guide uses a separate visual melody candidate when scoring must remain unavailable for an ambiguous track, while Voice Coach compares input with the song's current melody note. Local contracts, core regression, compilation and lint remain required; physical-device audio/visual acceptance is separate.

## 2026-12-03 — Performance Stage and inline operation ownership

Android presentation now mounts one measured practice lane inside the persistent Stage, below the lyric presenter and outside the lyric surface itself. MainActivity remains composition-only: SessionController owns playback, microphone capture, scoring and import operations; PitchGameOverlay/LearningAssistantOverlay render existing detector state; ImportProgressPanel renders a source-keyed snapshot and sends cancellation back to SessionController. A source operation retains its terminal outcome when the user navigates back to Imports. No second queue, capture owner, fake score or modal import owner was added. Runtime geometry, stale-panel removal, scoring-state presentation and source progress contracts were added; device audio and visual acceptance remain required.

## Android preview website content

Android website descriptions follow public app entry points and distinguish local copies, linked files, private PDF generation, encrypted song lists and opt-in network calls.

## 2026-11-30 — KANTA 988 idle audio validation

Idle playback requires both the session loop switch and the persisted Interlude BGM preference. This test fixture opts in to both; production still defaults to BGM off.

## 2026-11-30 — KANTA 987 linked SoundFont access

The native SoundFont loader consumes the borrowed descriptor with fstat, mmap and bounded pread. It neither takes ownership of the descriptor nor changes its position. Path callers open once and reuse the same implementation.

## 2026-11-30 — KANTA 986 Android playback validation

The signature-protected instrumentation provider grants durable read access to the fixture bank only. The companion and folder-import checks share the same tree-document URI, preserving linked-bank deduplication.

## 2026-11-30 — KANTA 985 Android layout validation

The Home search editor is nested inside the pill, which is a direct child of the search row. The Stage lookup dock moves the results panel, not the editor. No app-side layout was changed by this repair.

## 2026-11-30 — KANTA 984 — The CI emulator gate’s acceptance criterion is now the instrumentation result alone. Screenshot capture (stage screencap, the 19 required UI-walkthrough PNGs, the camera capture) was removed from tools/run-android-runtime.py at the owner’s request; RuntimeChecks still writes its captures as app behavior, but the runner neither reads nor requires them. No walkthrough video existed in the Android validation (stage-color.mp4 is a two-second media-pipeline test fixture, not a capture).
## 2026-11-30 — KANTA 983 — Bundled-font URI contract: the registry’s Option.uri is the opaque form kanta-font:<id> (built with Uri.fromParts); selection, persistence (uri.toString()) and restore (Uri.parse of that stored string) all round-trip that exact form, and getLastPathSegment() yields the stable id. Callers must not hand-build kanta-font://<id> strings: they are hierarchical, never equals() the registry URI, and silently resolve to no face. BundledLyricFonts.optionFor(id) is the sanctioned way to obtain a bundled URI.
## 2026-11-30 — KANTA 982 — The font asset contract changed: bundled lyric fonts are static single-weight instances per option (assets/lyric-fonts/<family>-<wght>.ttf; Bebas Neue unchanged), because the CI x86_64 emulator's from-data font path (Typeface.Builder -> Font -> SkFontArguments) refuses variable (fvar) files at every weight level while real devices accept them. Option.load keeps the 981 stepwise ladder (weight+variation -> weight-only -> native face) as a safety net; it now degenerates to one plain build per source (temp-file first, stored asset second) since every option's weight is 0. Saved font ids are unchanged, so existing selections keep resolving.

## 2026-11-30 — KANTA 981 — Font decoding: the bundled loader (BundledLyricFonts) degrades the weight request stepwise instead of using one builder configuration: weight+wght variation (the face real devices resolve) -> weight only -> the font's native face, returning the first non-null result. Source order is unchanged (temp-file copy first, stored asset second). FontStore cache keys, the per-URI bundled cache and synchronous bundled select/preview are untouched; the ladder sits entirely inside Option.load.

## 2026-11-29 — KANTA 980 — No runtime architecture change: imported rows still persist their keypad code with the library row; the fix aligns the device contract with the 972-978 UI (icon-only shortcuts keep their accessible name, the search pill hosts the key-mode toggle, generated codes cover every import path).

## 2026-11-29 — KANTA 979 — no architecture change
Test-only: the CI sanitizer compatibility table was aligned with the existing 972 validator semantics (reversed key ranges are inert and therefore valid). Ownership map unchanged.

## 2026-11-29 — Ownership map for the 973-978 library and stage changes
`LibraryRepository` is the single writer for the sources model: it owns the `sources` map, `activeSourceId`, per-song `sourceId` rows, and every mutation's rollback-on-persist-failure. A newly created import source is removed and re-persisted when a completed batch leaves no song rows; partial success retains the accepted rows, and existing empty reusable sources are not deleted. `SessionController` owns presentation state and orchestrates source switching (guards, queue/played reset, stop) and the Shub+Idx tree scan, but never writes library rows itself. `MainActivity` is the renderer for the Imports page (album cards, Loaded switch, track rows with Reserve/Playlist/Remove, Generate Songbook) and for the SoundFonts page (active bank, in-place import, downloads); it holds no library state. Artist data flows one direction: `ShubIndexProbe` decodes the idx (kind-5 table + `opaqueA` low-16 index), `LegacyFileContainerImporter.DecodedSong` carries it, `LibraryRepository.importLegacyResult` stores it on the `Song`. Keypad code ownership is the row itself: a code is claimed (`SongCodes.claimGenerated`) at import or backfilled at load and then never re-derivable, which is what makes generated numbers permanent. Songbook generation is bounded and side-effect-free until stored: `SongbookPdf.render` is a pure function over `(title, artist, code)` triples, and only `PdfSongbookStore.addGenerated` touches disk (through the validated `save`). Media policy: audio songs import into app media (copy), while Shub+Idx pairs, SoundFonts, stage media and lyric fonts are read in place under persistable URI grants. The lyric engine has two renderers (`StageView` fullscreen, `LyricStage` embedded) sharing `StageLyricLayout`; both consume `StageStyle` (which now carries `lyricSizeScale`) and both enforce the two-row invariant with the adaptive fade window keyed to cue timing.

Controls enhancement (2026-12-09): the Stage Controls tray now includes two chunky sliders — "Music Volume" (master output level) and "Hear my voice level" (monitor output gain) — with labels above each slider. Both use the KANTA adjustment slider style (48 dp minimum height, 28 dp thumb) and fit in the expanded tray without scrolling. `refreshStageControls` keeps them in sync with `session.volume` and `session.monitor.gain()`. The master volume slider sets `session.volume`/`setVolume`, the same value the Voice & Scoring music-volume slider controls; it replaced the earlier "Between-song music" slider that only set the intermission loop level (`session.party.loopVolume`, still adjustable on the Intermission screen).

Bug fix (2026-12-09): the Imports page crashed with `IllegalStateException` when rendering an unloaded album because the card template was inflated from the full page while still attached to its temporary parent. Fixed in `MainActivity.importsPage()` by detaching the card before adding to the page. A stale host pin test `test_imports_keep_filename_index_and_source_local_duplicates` expecting `return importBatch(...)` was also updated to match the actual `result = importBatch(...)` pattern.

## 2026-11-28 — SoundFont import and playback validation are separate
SoundFont import uses `kanta_sf_validate_file()` through `NativeSoundFont.validateFile()`: it maps the file and runs the bounded `sf_validate()` structure/reference checks without invoking TinySoundFont or allocating decoded PCM. `kanta_sf_open()` remains the playback boundary and performs full sample decode, memory-budget enforcement, preset setup, and decoded-region safety checks. This separation is required for valid multi-gigabyte banks whose resident sample buffer exceeds available device memory.

## 2026-11-28 — Bundled font selection is synchronous (971)
`FontStore` keeps provider (content-URI) font I/O serial on a single worker, but bundled (`kanta-font://`) faces are now resolved synchronously on the calling thread by both `select()` and `preview()`. The rationale is liveness: the worker is shared, and a slow or stuck custom-font load would otherwise block all other font operations (including the default and all bundled faces, plus picker and chip previews) indefinitely. Bundled faces are small local OFL assets — a job-log probe measured decode at about 15 ms on the CI emulator — so an inline load is safe and makes bundled and default selection deterministic and immune to a stuck custom-font load.

## 2026-11-28 — Font load order is file-first (970)
`BundledLyricFonts.load` resolves a bundled face by building from a temp file first and falling back to the stored asset. File-first is deliberate: on software-rendered x86_64 emulators the stored-asset `Typeface.Builder(AssetManager, …)` path does not complete, and because `FontStore` runs all font I/O on a single thread, an asset-first order would block that thread and starve the file fallback. The loaded face is cached in `FontStore`, so the copy happens once per face.

## 2026-11-28 — Font load robustness (969)
Bundled lyric fonts resolve via a two-tier loader: the stored-asset path
(`Typeface.Builder(AssetManager, …)`, requires `noCompress "ttf"`) is primary; a
temp-file `Typeface.Builder(File)` path (API 28+) is the fallback for runtimes that
cannot map the stored asset. Both feed the single `FontStore` cache, so every consumer
still shares one decoded face. The deprecated `Typeface.createFromFile` is intentionally
not used (it does not report invalid data as null).

## 2026-11-28 — Font asset storage + two-line lyric geometry (968)
- **Font asset storage:** asset-manager-backed typefaces (bundled lyric fonts, custom
  imported fonts) load through `AssetManager` mapping, which requires the file to be
  stored uncompressed in the APK. `build.gradle` enforces `noCompress "ttf"` so the
  asset manager can mmap every bundled face; this is a build-pipeline invariant, not a
  per-font opt-in.
- **Two-line lyric geometry:** `StageLyricLayout` lays out the sung line and the next
  line at the same text size and reserves half the vertical budget for the second line,
  giving a fixed-height, non-resizing two-line block shared by the embedded
  `LyricStage` and the fullscreen/PiP `StageView`. The sung-portion reveal uses a fixed
  bright amber so it stays legible against any active lyric colour.


## 2026-11-28 - Build config boundary
Machine-specific AAPT2 paths stay in ignored `local.properties`; tracked `gradle.properties` holds only portable config.

## 2026-11-28 - Build config boundary: machine paths stay untracked
Build-environment quirks (native aarch64 aapt2, grsecurity workarounds) are host concerns. Contract: tracked `apps/android/gradle.properties` holds only portable build config (version code, AndroidX, JVM args); host-specific overrides belong in the git-ignored `local.properties`, which the CI runner never reads.
## 2026-11-28 - Search row owner, mic DSP placement, SoundFont open reasons, font store (967)
The Stage search row reuses the Home search owner (one EditText, one query source); the row is presentation only. Mic signal order is capture -> input gain -> dry analysis copies (meter, clip, pitch, SPICE, scoring) -> monitor-only noise gate -> existing monitor effects/correction, so the gate can never suppress scoring. SoundFont open failures carry a reason (unreadable / address space / bad structure / no memory) from the loader to the importer; the bounded allocator and its 3 GiB floor are unchanged. FontStore stays the single app-lifetime typeface source: serial I/O on one thread, shared cached bundled faces, a synchronous fast path for cached entries.

## 2026-11-27 - Interlude timer (966)
G4 reuses the auto-advance ownership: nextIfReserved arms one posted runnable (autoAdvance) and, when interlude.timerSeconds > 0, SessionController.interludeTimerEndsAt exposes the countdown clock for the stage HUD bar (MainActivity.refreshStageTimerPill, 100 ms tick). cancelAutoAdvance() is the single clearing point (queue change, manual start, backgrounding, timer change), so the countdown can never outlive its target. startNextNow() is the manual override (same guards as manual next()). Intermission/BGM gating is unchanged: the lounge loop keeps playing through the countdown and stops when next() prepares.

## 2026-11-27 - Interlude typography and media (964)
Interlude media/typography (964): InterludeStore owns the video slot (muted, REPEAT_MODE_ONE, backgrounded); StageSurface hosts an InterludeVideoHost TextureView (fullscreen/PiP); LyricStage/StageView draw glow/shadow, marquee speedMul, image scale, and side-by-side placement from StageStyle.965: UpNextTicker setStyle/setShowCount (presentation variants + count, inset logic unchanged); StageView.drawVisualizerBars branches bars/ring/wave with a sensitivity gain; SessionController BGM gate on updateIntermission allowed + playTransitionChime at both countdown entry points. No new media stack; reuses PartyAudio Ding pad and the standby loop.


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

## StageStyle snapshot and the dynamic SoundFont budget (2026-11-26)

`stage/StageStyle` is an immutable 14-field value snapshot (active color,
upcoming opacity, ALL CAPS, bold, outline, alignment, show-upcoming,
title+singer header, interlude color, animation, size, image scale and
placement). Every renderer consumes the same shape: `LyricStage` (embedded
stage) receives it from `StagePresenterImpl.refresh()`, `StageView`
(fullscreen/PiP) builds it from the session, and `MiniStagePreview`
(editor) builds it from the draft. `sameAs` lets renderers skip repaints.

The SoundFont tracked-allocation cap is based on the greater of a 3 GiB floor
and 90% of the kernel-reported `MemAvailable` value at first bank load.
`cached_budget` is published atomically once, and an atomic process-wide
payload counter is shared by every synthesis worker. `bounded_malloc` reserves
bytes with compare-and-swap before allocation; `bounded_realloc` reserves
growth before reallocating and releases shrinkage or failed reservations.
This prevents overlapping/cancelled bank loads from each receiving an
independent full allowance. The cap is not reserved RAM: allocator headers,
mappings, AudioTrack and unrelated app allocations remain outside the counter,
and the OS may still refuse allocations.

All Lyrics/Interlude stage style state lives in `SettingsStore` (groups
`lyric.*` / `interlude.*`, with `clearLyricStyle()` / `clearInterludeStyle()`
for the two reset actions) and reaches renderers only through the
synchronized `SessionController` accessors, which publish on change.
`StageView` is the single renderer: it applies face/bold per-frame from the
font store, maps the active-lyric color (with a lightened sung-highlight, or
classic gold over white), per-character ALL CAPS (length-preserving, so timed
cue offsets stay valid), outline shadow levels, Center/Bottom/Left layout via
the alignment-aware `StageLyricLayout.fit`, the optional song-title header,
the watermark gate, and the vocal countdown dots driven by the new
`countdownRemainingMs()` state set where countdowns start and cleared where
they end. Animated interlude states (pulse, marquee, visualizer) and a live
countdown re-arm frames with `postInvalidateOnAnimation`; everything else
stays on the session clock. The interlude image renders above the message or
as a dimmed full-bleed background per `interludeImagePlacement`, scaled by
`interludeImageScale`. `MiniStagePreview` mirrors the same state through a
`LyricStyle` snapshot plus the interlude color/animation/scale/placement so
the editor box tracks the real Stage without owning session state.
## PiP layout ownership (2026-11-26)

Picture-in-Picture layout state is owned by `MainActivity.applyPipLayout`,
with exactly two entry points: `onPictureInPictureModeChanged` (enter/exit)
and `onConfigurationChanged` (orientation rebuild while in PiP re-applies the
Stage-only surface). Exit never re-derives tab state itself — it restores the
chrome views and then calls `updatePrimaryStageVisibility()`, which remains
the single source of truth for stage-pane visibility, the header, the brand
tags and the presenter's visual-active flag. While in PiP the presenter is
forced visually active and `session.foreground` stays true (the activity is
started, not stopped), so the Stage keeps animating in the floating window.


## Stage & Visual editor ownership (2026-11-26)

`KantaVisualsScreen` remains a stateless programmatic view: the host
(`MainActivity`) supplies runtime dependencies through `Listener`, including
the new `onPreviewReady(MiniStagePreview)` hook. The preview
(`ui/MiniStagePreview`) owns no session state and performs no I/O — it is a
pure canvas renderer (background bitmap or placeholder, scrim, wordmark, song
chip, mode content) that repaints on every setter, so an editor can neither
block the UI thread with document work nor leak a session reference.

The interlude is a session concern, not a view concern: `SessionController`
exposes the text, size and image (with a loaded-drawable cache) and persists
through `SettingsStore`; `core/media/InterludeStore` owns the single
app-private image file (atomic import, decode-validated, 16 MB, PNG/JPEG/
WebP/GIF). The fullscreen `StageView` and the embedded `stage/LyricStage`
both read the interlude in the pre-song window, so one choice renders in both
stage forms.

Folder import is centralized in `SessionController.importKaraokeFolder`:
`DocumentTreeScanner.scanClassified` performs one bounded DocumentsContract
walk and returns a `Classification` (songs, videos, photos, legacy index+blob);
the controller then runs the existing per-kind importers sequentially
on the folder worker, publishing progress through the usual import listener.
The previously parallel two-step IDX/BLOB document pickers and the
activity-side `startLegacyPair` table walk are gone: the bundled key table is
read by the controller (`legacyTableCandidates`) and the manual-key fallback
reuses the URIs the scan found.

## Android v35 Stage controls and Menu (2026-11-23)

The v35 Stage and Menu follow-up lands on main as a public port of the retained
private candidate. `MainActivity` owns the inline `StageControlsPanel` and the
Menu routing. The panel is a bounded translucent container beneath the Stage:
embedded and fullscreen modes each build their own instance, all eight Party Pads
are visible without a second dialog, and the remaining controls (microphone,
monitor, scoring, queue, Browser Remote, stop party) get labeled icon rows.
The Menu uses `MenuSurface` for a shared card/header/row treatment across
top-level pages and submenus, with original Android vectors for each action.
`Stage & Visual` owns Background photos and Background videos as separate
spaces. `Party Pads` is a first-class Menu page with pad triggers, clip
assignment, reset and volume; Intermission no longer owns the pads. Settings no
longer duplicates Stage, Intermission, Party, Voice or Scoring controls.
The landscape startup artwork replaces the letterboxed portrait variant.
## Daily CI health sweep (2026-11-18)

`KANTA Daily CI` (`daily-ci.yml`; cron `17 3 * * *` = 03:17 UTC / 11:17 AM
Philippines, plus manual dispatch) is the nightly orchestrator. Rather than
duplicating commands, it reuses the four existing validators as `workflow_call`
jobs — website fast gate, download/release contract gate, Android deep gate,
iOS simulator gate — running in parallel with no chaining, so one slow native
gate never delays another. The run is red if any gate fails, and there is no
automatic rerun: a flaky failure is itself signal. The Android gate receives the
new `workflow_call` input `daily_health`, which gates owner signing and BLA
candidate generation, so the sweep proves `main` remains buildable and testable
without producing release material. Because a reusable call runs inside the
caller's workflow run, the `workflow_run` publisher
(`platform-download-publishing.yml`) never fires from the sweep; scheduled Daily
CI and release/publishing CI stay separate concerns (health vs. download
readiness). Concurrency groups of the reused workflows now include
`github.event_name`, keeping daily runs disjoint from push validation runs.
## Android legacy MKMD decompression boundary (2026-11-16)

Both direct MKMD decoding and the paired legacy-container importer use raw DEFLATE.
The legacy importer now checks every zero-output result: dictionary requests,
truncated input and any other no-progress state become bounded import errors. The
native `Inflater` is always ended in `finally`, even when output exceeds the
declared size or the compressed stream is malformed. Record-level errors remain
isolated so one bad indexed record does not prevent later valid records from importing.

## Android pinned browser transport lifecycle (2026-11-16)

The native pinned WebView client owns a single-thread executor for bridge requests.
Its JavaScript interface runs on a WebView background thread, so `closed` can become
true after the bridge's initial check but before executor submission. The submission
boundary catches only `RejectedExecutionException`, releases the busy latch and drops
the late request. Closing the transport clears the latch, disconnects active HTTPS
connections and shuts down the worker. Certificate pinning, origin/path restrictions,
session authorization and bounded payloads remain independent security gates.

## Website download manifest and status boundary (2026-11-16)

The website's download manifest is platform-owned. Each `platforms.android` and
`platforms.ios` record carries its own `signInRequired` value because one platform
uses a public GitHub Release asset for Android while iOS still uses its retained
Actions artifact. The current workflow uploads the Android APK to a Release; it does
not upload the unsigned iOS IPA there. The status bar validates the Release tag and source-derived asset
name, or the exact Actions run/artifact path, and verifies that the page link matches
the selected record. It does not fetch or re-hash the download. The publisher writes
only the selected platform entry and page; it must not rewrite the peer's provenance.
The publisher must keep iOS on its exact Actions run/artifact URL and mark it
`signInRequired: true` until a verified immutable IPA Release asset is actually uploaded.

## Release-packages distribution split (2026-12-20)

Durable Android release assets (and therefore the in-app update feed's `apkUrl`s
and the website's Android download links) live in the public distribution-only
repository `usermalik20-del/Kanta-release-packages`, not in this source
repository: `UpdatePolicy`'s allowlist, `tools/prepare-update-feed.py` and the
publisher's Android URL construction all point there, while Actions-run
provenance (runs, artifacts, walkthrough links) stays in this repository. The
publisher authenticates to the release repository with the owner-provided
`KANTA_RELEASE_PACKAGES_TOKEN` secret and prunes it to one previous and one
latest build after every publication. Consequence: the source repository's
visibility can change without affecting app updates or website downloads; the
status bar's per-ABI accepted asset set is the manifest's verified
`abis[].file` list (legacy `KANTA-Android-preview-<sha8>.apk` names also remain
accepted), which also repairs the bar's failure on current per-ABI asset names.
A manual-only `bootstrap-release-seed` job (workflow_dispatch with `source_run_id`
and `release_tag`) re-seeds the release repository from the `KANTA-Android-preview-download`
artifact of a successful main packaging run, verifying every APK digest against
that run's own `apk-metadata.json` before the same immutability refusal and
retention pruning as the publish job; it exists for repository migrations and
recovery and is never called by the automatic publish path.

First-run repair (same day): a new caller's `github.run_number` starts at 1, below the Android build's bounded release range, so the first health run failed with `kantaVersionCode outside bounded release range`; the build step now floors any allocation below the documented baseline (10), guarded by a workflow-ownership regression test. Local baseline builds are unaffected.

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
## Landscape mode support and rotation lifecycle (2026-11-16)

- **AndroidManifest.xml**: `android:configChanges` keeps the Activity alive across supported
  orientation/window-size changes.
- **MainActivity.java**: `onCreate()` seeds `lastOrientation` from the initial resources
  configuration, so the first rotation is not skipped. `onConfigurationChanged()` passes
  the incoming orientation into `buildWindow(int)` rather than rereading stale resources.
- The stage remains horizontal in landscape (55% stage / 45% content) and vertical in
  portrait (42% stage / 58% content).
- Camera rebind uses exact target identity (`CameraStage.ownsSurface`), not fullscreen-dialog
  visibility as a proxy. Only the old primary `StagePresenterImpl` is rebound; fullscreen or
  external-display `StageSurface` targets remain attached through primary orientation changes.
- `RuntimeChecks` covers primary rebind, non-primary target preservation, and preview release
  from superseded stages. The persistent-stage baseline refreshes only after an orientation
  change, so ordinary navigation must still preserve the same view instance. This is emulator
  lifecycle evidence; physical-device rotation acceptance remains separate.

---
## Keypad sounds, interlude once, BGV access, SoundFont progress (2026-11-14)

- **Keypad sounds**: Fixed `SoundPool.OnLoadCompleteListener` to use anonymous class for D8 desugaring compatibility; keypad tones now load on IO thread for faster readiness.
- **Standby interlude**: Bundled welcome track now plays once on startup (not looping); custom intermission tracks still loop via `PartyAudio.loop()`.
- **Background Video (BGV)**: Added prominent entry in More ▸ Background Video for managing stage background videos.
- **SoundFont downloads**: Added progress dialog with live percentage for FluidR3 GM, MuseScore General, and SGM-v2.01 downloads via `SessionController.DownloadProgressListener`.

---
## Now Playing divider removed & scroll fade (2026-11-13)

The stray `|` divider between Key and Tempo columns in `KantaNowPlayingScreen` was removed. `MainActivity` adds a vertical fading edge (24 dp) via `ScrollView.setVerticalFadingEdgeEnabled(true)` and `setFadingEdgeLength(24dp)` so the main content fades into the floating bottom dock.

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

## Monitor preset distinction (K1)

`VocalMonitorEffects` retains its existing single monitor processor and ten enum values.
Room and Hall keep their previous tuning. Small Room uses feedback/damping/wet mix
`0.62/0.62/0.16` with no predelay; Concert Hall uses `0.89/0.28/0.33` with 1,440 frames
(30 ms at 48 kHz) of predelay. These replace duplicate settings without changing state
ownership, capture, scoring input, allocations in `process()`, dependencies or permissions.
The framework-free regression compares rendered impulse responses for all 45 preset
pairs rather than relying on different labels to imply different processing.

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
- `InlineKeyboard`: the Delete key renders the ⌫ glyph in compact (landscape) row heights, where the DEL text cannot stay legible; normal rows keep the DEL label. The content description ("Delete one character") is unchanged in both modes (2026-11-24; the runtime acceptance check for this landed with the consolidation and first executed on the CI emulator at that time).
HomeScreen hides the duplicate Up next queue card in landscape **from construction**, not only from the first `onMeasure` onward, so a freshly laid-out compact landscape Home never shows the Stage ticker twice (2026-11-24; found by the CI emulator runtime acceptance).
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
## CI: Fix Trusted Main Branch Check (2026-11-09)

Fixed Android validation workflow to properly fetch full main branch history before ancestor check:
- Added explicit `git fetch origin main` and `git fetch origin main --tags` before the trusted_main check
- Fixes "ref outside main history" error on push to main branch
- Ensures git merge-base --is-ancestor check has access to full main branch history
## CI: Fix Trusted Main Branch Check (2026-11-09)

Fixed Android validation workflow to properly fetch main branch before ancestor check:
- Added explicit `git fetch origin main --depth=1` and `git fetch origin main --tags --depth=1` before the trusted_main check
- Fixes "ref outside main history" error on push to main branch
- Ensures git merge-base --is-ancestor check has access to up-to-date main branch history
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

### Android home hero removed

The Home dashboard drops its 142dp hero banner (greeting + `Music brings people together.`), which duplicated the header tagline. The search row becomes the first content element below the header. No destination or navigation change.

The duplicate bottom dock is also removed: HomeScreen's internal 5-tab dock duplicated the persistent MainActivity dock on the Home tab; the persistent dock is now the single navigation surface.

The same pass removed two redundant Home elements: the quick-cards row (all three cards = the My Set destination) and the header Settings gear (duplicate of the dock's More tab).

Persistent in-app search on Home routes live query changes directly to `StagePresenterImpl.searchOverlay.setQuery()`, displaying real-time search overlays on the karaoke stage.

### Android premium icon system

Android navigation and goal-menu icons are a single coherent outline family (`res/drawable/kanta_*_color.xml`, 24x24 viewBox, 1.8dp stroke, cyan `#29D9FF` + one violet `#7657FF` detail). The five tabs render as one continuous `BG_ELEVATED` floating dock with muted-inactive and cyan-active glow states; the More page gives Settings/Companion/Diagnostics/Help distinct identities (Diagnostics no longer reuses the Settings glyph); Sing/Performance/Experience menus share the geometry via `GroupScreen`; cards use `KantaTheme.edgeLitCard` (subdued cyan edge, soft top highlight) while primary actions keep the vivid gradient.

# KANTA Reborn architecture

## Android persistent-stage composition — 2026-11-06 local candidate

`MainActivity` owns navigation and one persistent primary `StagePresenterImpl`. The stage is not hidden or replaced for Home or reference destinations. Utility menus render below the stage; Now Playing is utility content, not a second primary renderer. Visual controls mutate existing session presentation state and the primary renderer projects that state. Fullscreen/external displays remain read-only projections, never playback/FIFO owners. The primary camera target is restored after explicit fullscreen dismissal. Existing `SessionController`, `LibraryRepository`, media-byte preservation and explicit microphone/DSP opt-in boundaries are unchanged. No iOS or website runtime changes accompany this candidate. Fresh Android compilation and runtime acceptance are still required.

`KantaControlDeck` is a special lower-panel projection toggled by the header logo. It preserves the mounted header, `kanta.stage.primary` and five-tab bottom navigation. `MainActivity` routes every deck command to existing owners (`SessionController`, camera/stage methods or accessory destinations); the deck owns no authoritative state. Long-pressing the bottom **More** action expands Search, Queue, Visuals, Controls, Pitch and Coach, replacing the redundant global workspace row. Android Back closes the deck before destination navigation.

## Android native SoundFont allocation ceiling

`soundfont.c` bounds TinySoundFont payload allocations with one process-wide
budget: 90% of `MemAvailable` at first load, with a 3 GiB floor. The atomic
counter includes payload allocations from every synthesis worker, so an old
cancelled load remains accounted until its worker closes the bank. The pinned
SF2 engine retains samples as PCM16; SF3/Ogg may decode to float. Allocator
headers, file mappings, AudioTrack buffers and unrelated app allocations are
not included, and the cap is not a device-memory reservation. Structural and
decoded-region checks, the 128-voice bound, import/storage policy and
single-worker ownership within each synth remain unchanged. Allocation
failure, device memory pressure, bank compatibility and sustained physical
playback are still separate acceptance concerns. No large bank is bundled.

## Website privacy and third-party integrations

The public website keeps Google Analytics and Google AdSense behind explicit optional consent. `apps/web/api/page.js` owns request-time HTML delivery, per-response nonce generation and the matching CSP; `apps/web/site-consent.js` owns the visitor choice and loads `analytics.js` plus AdSense only after acceptance. The persistent choice can be changed or revoked. The private `/songbook` route is deliberately excluded from the consent injection and third-party integrations. Native iOS and Android builds remain isolated from website scripts and ad SDKs. Actual ad delivery depends on Google publisher approval, account-side Auto Ads configuration and applicable consent-platform requirements. Do not treat code deployment as proof of account approval or live ads.

## Website visual system

### Android splash screen
The Android theme's `windowBackground` draws a full-bleed splash from `kanta_splash_screen.xml`: portrait `drawable-nodpi/kanta_splash_image.webp` by default, landscape `drawable-land-nodpi/kanta_splash_image.webp` for tablets in landscape and Android TV.

All ten website routes share the dark KANTA visual system from `apps/web/style.css`. Its CSS custom properties own the palette, content width, page gutters and card radius; the primary header, navigation, brand mark and download action are kept consistent across routes. Route-specific content can vary, but should use the shared theme and reusable components. The Songbook's rendered paper pages are an intentional content-specific treatment, not a second site shell; its controls and surrounding layout remain within the shared theme.

## Website crawler and scraping boundary

The public site owns one crawler policy expressed at three enforcement points, and the three must stay consistent: `apps/web/robots.txt` declares the policy in prose and in `User-agent` groups (canonical `Sitemap:` line, `Content-Signal` preference, an allow group for search engines and live-user AI fetchers, a `Disallow: /` group for AI training and data-mining), `apps/web/vercel.json` refuses the declared user agents with a `routes` entry carrying a `has` user-agent condition and `status: 403` before the page rewrites, and `apps/web/api/page.js` applies the same classification at request time before reading the page from disk.

The layering is deliberate, not redundant. The edge rule is the only layer that covers static assets, which Vercel serves without invoking the function; the function gate is the only layer whose behavior is executable in this repository's tests. Neither layer can rate-limit, because the renderer is stateless and holds no counters.

Three invariants constrain the policy and are enforced, not merely documented. Ordinary search-engine crawling must remain possible, so no search-engine user agent may be blocked in any layer and the fallback group must not disallow all crawling. The `X-Robots-Tag` response header may carry `noai`/`noimageai` but never `noindex`, because `noindex` would remove the site from organic search. A refusal rule must always carry a user-agent condition, because a `status` rule without one would refuse every visitor.

The `X-Robots-Tag` preference is deliberately set in two places, and they are not interchangeable: the `vercel.json` headers rule reaches static responses, while a `routes` rewrite replaces the response for the ten HTML routes, so `api/page.js` sets the header on its own response. Production measurement on 2026-11-01 confirmed exactly that split, which is why both places exist and why the verifier fails if either is removed.

The classification is fail-open by design: an absent or unparsable user agent is never refused, and a classification error allows the request. `robots.txt` is a declared preference that only constrains compliant crawlers, so neither the file nor this architecture removes the possibility of scraping by a browser-impersonating client. See `docs/WEBSITE_SCRAPING_DEFENSE.md` for the effectiveness limits and the deferred edge/WAF layer.

## Documentation and workflow ownership

the `documentation-sync` job in `website-validation.yml` runs one lightweight check for every pull request. `tools/check-documentation-sync.py` compares the PR's changed paths with the required documentation matrix: web changes require the root and web README plus architecture/testing; Android changes require the root and Android README plus architecture/testing/reconstruction; iOS changes require the root README, iOS engineering instructions and the same engineering docs; workflow edits require the root README, `AGENTS.md`, architecture and testing; tooling changes require testing documentation. Privacy-sensitive edits also require the relevant platform disclosure. Missing required docs fail the check. The same guard is executed inside existing main-branch build/deploy workflows, so release checks do not need a second documentation runner.

The publisher constructs the durable tag in shell from the exact source SHA (`v<version>-preview-<sha8>`); keep that tag identical to the URL generated by `prepare-update-feed.py`. Do not interpolate shell variables inside single-quoted Python snippets. It generates the release description from merged PR bodies and direct commits in the exact previous-preview-to-current-source range, with exact-source CI and APK checksum/signer evidence. PR HTML, image trackers and credential-bearing lines are omitted; missing provenance blocks note generation rather than producing generic or speculative notes. The publisher runs on a bare runner and verifies the APK with the Android build tools (`aapt`, `apksigner`), so it exposes `$ANDROID_HOME/build-tools` on `PATH` before verification and fails loudly when the runner has none; without that the whole publication, and therefore the site's download page and update feed, stops advancing. AAPT2 resolution is part of the build contract: CI uses the AAPT2 that AGP resolves from Maven, and no machine-specific tool path may be committed in `gradle.properties` (a 2026-11-24 incident where a committed local AAPT2 path broke runner resource compilation); local builds that pin a tool pass `-Pandroid.aapt2FromMavenOverride=...` on the command line. Android validation explicitly runs both `:app:assembleDebug` and `:app:assembleRelease`: release is the publication candidate, while debug is reserved for emulator/runtime checks and instrumentation. The packager selects the release APK explicitly, and the Android validation artifact must include both release and debug APK output directories.

Failure triage is automated: `automated-failure-triage.yml` records a failing run in one investigation issue per workflow and title. It queries GitHub once per answer, so a red build cannot leave the failure untriaged because a piped list failed.

`python3 tools/preflight.py` is the local entry point for both halves of the contract: it selects the guards a change needs from its changed paths and prints the owner documents that must change with it, using `tools/check-documentation-sync.py` itself as the source of the matrix. Workflow definitions carry invariants that a change must not break — triggers stay ownership boundaries, actions stay pinned to commit SHAs, workflow-level permissions stay least privilege, every job keeps a timeout, `cancel-in-progress` stays `true` for validation and `false` for the publisher and the deploy, and no gate gains `continue-on-error`. The full matrix, the invariant list and the cloud-only gates are recorded in [testing](TESTING.md).

## Repository boundaries

`apps/ios` retains the original Swift app structure, project.yml, Package.swift, Sources, Resources and Tests. The original stage-ui snapshot is the selected baseline because it includes the latest recovered stage implementation; missing paths have been restored individually and absent infrastructure reconstructed; hosted Swift tests and unsigned simulator compilation have passed; device/release acceptance remains open. Original Apple bundle identities and iOS 17 minimum remain subject to the recovered project configuration.

`apps/android` contains a new native Java/Android Views reconstruction, explicitly distinct from original source, with its own Gradle build and signing boundary. See its README for implemented and missing features.

The Android karaoke stage follows the core timing APIs rather than duplicating them: `MidiLyrics.Cue.line` holds lyric text and `Cue.milliseconds` holds the cue timestamp; `RenderedPlaybackClock.position(playedFrames)` maps rendered output frames to milliseconds. The stage host must feed monotonically increasing rendered-frame counts to `LyricStage.setPlayedFrames`. Score and intro overlay payloads are the nested `StagePresenter.ScoreResult` and `StagePresenter.IntroCardData` contracts. The presentation layer remains a read-only consumer; `SessionController` retains playback and reservation ownership.

`recovery/ios/snapshots` contains other original snapshots without nested Git databases. They are evidence, not dependencies. Complete recovery ZIPs remain preserved separately. Historical source variants must be reconciled file by file.

`docs/evidence/website/2026-10-15` stores exact public-site bytes, extracted readable text and URL/SHA-256 manifest. It remains immutable evidence; the active restored website is maintained separately under apps/web. No public song catalog may be added.

## Public website navigation and responsive layout contract

The active website uses a shared, wrapping primary navigation rather than a JavaScript mobile drawer. All ten public pages must retain the same brand link and six primary destinations. The global navigation flex layout wraps, the site header can wrap at narrow widths, and the primary navigation must remain visible instead of being hidden without an accessible replacement. Feature cards must render one heading per card. `tools/verify-website.py` and `tools/tests/test_website_security_contract.py` enforce route parity, responsive-layout declarations and heading uniqueness. A successful Vercel deployment is not proof of route-level correctness; verify the public alias and key routes after production deployment.

Verified download provenance is a public contract. `apps/web/downloads.json` records each platform's own exact source SHA, build run, artifact ID, packaging ZIP digest, signing state and retention; the iOS entry additionally records the walkthrough run for that same iOS source. The active platform-specific publishers validate and write only the selected platform entry/page while preserving peer metadata. The website verifier checks each page against its own platform source and packaging run, and labels the ZIP checksum separately from the inner APK/IPA checksum. The iOS page must reflect a walkthrough that passed on its own source SHA, not a stale historical failure. The Android validation artifact retains the signed release APK for publication, the debug APK for emulator/runtime checks, the debug instrumentation APK, and diagnostics. The packager selects the release APK; the release signer is owner-controlled and is never included in the repository. `verified-downloads.yml` is contract-only: its older `prepare-verified-downloads.py` and `publish-verified-downloads.py` tests still cover a legacy combined same-SHA packaging model, but that model is not the active publication path. Do not use those legacy same-SHA assumptions to re-couple platform releases. Keep artifact contents and retention claims factual, and never infer signing or public release from a green build.

## Runtime contracts

Each platform has one playback controller and FIFO reservation queue. UI, lyrics, fullscreen/TV stage and companion control project that owner's state. Import and persistence run away from latency-sensitive playback/UI work. Multi-file imports stage catalog and SoundFont metadata in memory, persist once after the complete batch succeeds, and discard staged media plus restore the prior in-memory state on cancellation or commit failure; a cancelled batch must never leave durable rows pointing at deleted files. Commits are atomic and stale async results cannot replace newer state. Retry suppression applies to the same operation ID, never separate intentional reservations.
The iOS fullscreen stage is a UIKit-owned modal: its presenter must be attached to present, but must still dismiss its owned player when UIKit detaches the presenter view. The shared gate releases fullscreen ownership only after UIKit confirms dismissal. Embedded Stage Search/Queue presentation failures must emit bounded `KANTA_STAGE_PRESENTATION` lifecycle diagnostics, and the simulator runner must retain filtered unified logs plus a compact iPad evidence artifact; do not infer a UIKit root cause from a missing keypad alone.

Scoring is default off and observes dry microphone input without storing audio. Completion scores belong to immutable playback identities and are emitted only once. Monitoring and pitch processing are separate opt-in services and must mute on unsafe output routes. Source media and user SF2 are byte-preserved.

Companion commands require explicit pairing, authorization, bounded replay protection and revocation. Website descriptions conflict between older plaintext PIN control and newer encrypted Android pairing; do not implement or advertise cross-platform transport compatibility without an explicit reviewed protocol and tests.

Android companion host discovery considers active non-loopback interfaces, including virtual interfaces exposed by emulators or network adapters. Every candidate still passes the strict RFC1918 IPv4 validator, and host startup confirms the selected address belongs to a local interface before binding to that exact address; never broaden this to a wildcard bind.

## Planned built-in and browser Companion Remote

The owner-approved [Companion Remote roadmap](COMPANION_REMOTE_ROADMAP.md) defines the supplied remote design as a built-in role in both native apps, with host-address browser access for guests without KANTA. Pairing and host authorization are mandatory; both interfaces project the existing host/source owners and never create a queue. Native iOS hosting, browser transport/trust bootstrap and expanded controls remain planned. The reference is preserved in docs/design-references/companion-remote-reference.jpeg. The owner moved this implementation into PR #51 on October 18. The initial planning-only status is superseded by the candidate described below.

## iOS app navigation, Queue projection, and online-player retirement

The app-level `KantaTabBar` is presentation-only: it emits a destination and owns no navigation or playback state. `RootView` owns selected-tab and route presentation state, and routes Library, Queue, and More through the existing `KantaPresentationGate`. The bottom bar uses `.safeAreaInset`, not an overlay, so it does not cover Host controls or become a competing interaction owner.

`KantaQueueView` is a read-only projection of `services.controller.snapshot()`. Its local queue and now-playing fields are view cache only; reservation identity, FIFO ordering, playback state, and every queue mutation remain owned by the existing controller. Keep this boundary when adding sorting, refresh, or queue actions; any mutation must be a typed intent to the controller, never a local authoritative edit.

The embedded Stage navigation chevron uses `stage.more`; the fullscreen-only More control uses `stage.controls.more`. These identifiers are distinct because the controls belong to different, mutually exclusive presentations. Keep the stable IDs and their source-contract/XCTest coverage aligned.

When closing an online YouTube preview, clear lifecycle presentation state and retire the player owner. Retirement must invalidate callbacks and detach/hide the native `WKWebView` synchronously before deferring media suspension and blank-page cleanup. WebKit cleanup must not hold the presentation transition, and retired coordinators must remain terminal. The native lifecycle regression asserts synchronous detachment; simulator walkthroughs separately verify the user-visible transition.


## Build isolation

Root workflows are independently owned by platform and task. `android-validation.yml` builds/tests Android for Android source and Android-owned tools/tests on pull requests and main; platform release packaging is owned by the Android release flow, not by cross-platform trigger paths. It must not use a broad `tools/**` filter: website verifiers and website contract tests are not Android inputs. `ios-validation.yml` validates iOS source on pull requests and main pushes; feature branches are validated by the pull-request event only, avoiding duplicate push-plus-PR runs. `ios-smoke.yml` adds focused iPhone simulator navigation acceptance on relevant iOS pull requests; it is not a replacement for the full device walkthrough. The smoke workflow is limited to KANTA-owned source guards, native lifecycle tests, named simulator tests, and evidence uploads; it must not install unrelated external CLIs or mislabel them as audio analysis. Audio-quality and latency acceptance require a separate KANTA-specific measurement contract. `website-validation.yml` owns website source/tooling and the lightweight legal/privacy-copy checks for iOS PublicSite plus native privacy disclosures; these content changes do not allocate native build runners. `verified-downloads.yml` runs the lightweight workflow-ownership contract alongside release-contract tests whenever workflow definitions change. `vercel-deploy.yml` deploys production from main or an explicit dispatch and does not duplicate pull-request validation. `verified-downloads.yml` owns exact-SHA release-contract checks and packaging.

Unsigned iOS personal-signing IPA packaging is a separate `ios-runtime-artifacts.yml` workflow. Its automatic push and pull-request filters contain only iOS application/build inputs (excluding iOS documentation); Android paths and generic release-packaging scripts are not triggers. `ios-visual-walkthrough.yml` runs full iPhone/iPad acceptance only for iOS source and iOS-owned capture tooling, plus its explicit manual dispatch, weekly schedule, and `ios-rc-*` tag entry points. Android source, Android companion-interface tooling, and shared download-packaging scripts never allocate Xcode archive or simulator runners. `android-validation.yml` owns Android source and Android-specific tools/tests only; Android APK build/deployment is an Android release responsibility and must not depend on an iOS workflow completing. The iOS validation job may compile the shared Android companion protocol host only when that exact cross-platform protocol source changes; this is the sole documented Android-source exception and does not trigger Android CI. Website-only paths such as `tools/verify-website.py` and `tools/tests/test_website_security_contract.py` are deliberately excluded from Android and iOS build/runtime workflows; those files belong to website validation and release-contract checks. iOS privacy/marketing documentation (`PRIVACY.md`, `PublicSite/**`, `Docs/**`, README and AGENTS) is also excluded from native build/runtime triggers because it is not part of the Xcode app target. A web-only or iOS-documentation-only change therefore cannot allocate Android, Xcode archive or iPhone/iPad simulator runners; Android's bundled `privacy.txt` remains a legitimate Android build input. Release acceptance still requires evidence for the exact candidate SHA; neither simulator checks nor unsigned archives establish signing, device audio quality, or deployment. `automated-failure-triage.yml` is dispatched with a failed run ID rather than launching after every successful run. Workflow permissions, bounded timeouts, action pinning and no signing credentials in Git remain mandatory. See `docs/TESTING.md` for authoritative triggers and gates.

## Shared material

Shared future files are limited to independently verified first-party assets and documented interoperability formats. Native playback state and UI code remain platform specific. The captured Songbook JavaScript may inform a compatibility specification; a claim of compatibility requires cross-platform fixture tests.

## Reconstructed storage and export boundaries

On iOS, SavedKaraokeSetStore performs synchronous atomic write-before-publication transactions inside its actor, retaining durable Save operation keys. SQLiteSongCatalog is owned solely by BookmarkedKaraokeLibrary; validated metadata replaces atomically and query terms are bound. CSV is metadata-only with quoting/formula neutralization. Private Songbooks derive an AES-GCM key from a random per-export 128-bit code using the captured browser format. The SFX actor owns at most four independent AVAudioPlayer voices and bounded private clip copies. The C codec uses bounded streaming buffers and private exclusive temporary files; Apple compilation passed; legacy licensing acceptance remains open. Older LAN pagination and singer APIs were reconciled; its transport remains plaintext.

## Android ownership and media

KantaApplication owns one SessionController. MediaPlayer creation, commands and callbacks stay on the main Looper. ReservationQueue gives intentional reservations distinct UUIDs with bounded replay tracking. A serial IO executor owns LibraryRepository writes and heavy file work. Search uses cached normalized song keys, immutable snapshots, a separate executor and stale-result fencing. Visible song results and reservation rows are paginated.

SAF imports create hash-identified, byte-preserved private files; AtomicFile commits metadata, queue references, saved sets, starter tombstones and a bounded SoundFont inventory. Batch results report imported, duplicate and failed counts with bounded per-file reasons; cancellation or commit failure restores the prior catalog and removes staged media. My Set projects imported songs from the same SessionController catalog and sends Reserve intents to its existing FIFO owner; it does not create a second library. SoundFont inventory and active bank are persisted together, and a bank selection updates the next-playback preparation input without interrupting the current song. Atomic rollback restores the prior bank inventory as well as its active selection. SMF 0/1 lyric parsing enforces structural bounds (format 0/1, 256 tracks, per-text-event size) with no fixed file-size, event-count or duration caps, detects KAR lyric text encoding (UTF-8, Shift_JIS, GBK, Big5, CP949, windows-1252 fallback), honours @T/@A/@C metadata, @P lyric pauses and \ echo lines, and merges tempo across tracks. Large files are decoded file-mapped so multi-hundred-megabyte MIDI imports stay heap-light. MIDI channel events feed a dedicated TinySoundFont/AudioTrack worker; imported SF2 banks appear in My Set and can be explicitly selected; the active bank is persisted and applies to the next song. MP3/WAV retain main-Looper MediaPlayer. Explicit backend start acknowledgement commits the reservation. RenderedPlaybackClock tracks audible frames through buffered tempo changes. Playback preparation and SAF tree scanning have separate workers from serial catalog IO. Failed prepare retains the reservation; stale or removed reservations cannot start. Native StageView, fullscreen and TV Presentation project the same playback time without a second queue or progress bar.

Explicit Android exports use the shared CSV/AES-GCM browser format. The manifest declares INTERNET (companion hosting and pairing, and the OTA update feed and APK download), CAMERA, RECORD_AUDIO and REQUEST_INSTALL_PACKAGES, plus a non-exported FileProvider scoped to update packages; optional CAMERA use is described below for the accepted 0.5.0 source, and the 0.6.0 input batch adds explicitly requested RECORD_AUDIO. Device-provider speech is user initiated and disclosed. SAF folder import and persisted custom-bank inventory/selection are implemented in the Android source; camera/video are implemented as described below; monitored audio and calibrated scoring remain unfinished, and the encrypted KCP1 companion path is implemented in source with wire-level evidence but has no physical two-device acceptance or independent security review. See CODEBASE_CONTEXT_PACKET.md for bounds and validation status. The official YouTube integration is queued in docs/YOUTUBE_PLAYBACK_PLAN.md.


The recovered iOS LAN connection now suppresses duplicate command envelope IDs through a bounded 512-entry cache on the main actor. Completed results may be evicted; in-flight commands stay pinned. This is connection-scoped, not durable replay protection across reconnects, and does not encrypt the recovered plaintext protocol.

Final scoring uses the complete target timeline, including unheard ending windows; live scoring uses elapsed windows. Latency changes invalidate accumulated observations. Host completion applies RoomScoreReliability before publishing a final estimate. These recovered scoring contracts are reconciled from the scoring snapshot without replacing stage UI.

The validation pipeline compiles all Swift package test targets before running them and attempts the iOS app build independently of package failures. Test layout verification prevents orphaned suites; compiler and runtime checks remain authoritative. See TESTING.md for module contracts and acceptance boundaries. Indexed metadata fallback supplies stable non-playable songs when container offsets cannot be verified.


## Online runtime and packaging evidence

PR #36 passed final-head reconstruction and full iPhone/iPad walkthrough validation, with unsigned IPA evidence, before merging as `59258ee`. PR #42 added a separate focused iPhone simulator smoke test and merged as `714bfd6`. PR #43 separated costly packaging and eliminated duplicate branch push/PR runs, merging as `ad95e8b`; post-merge reconstruction run 39051661330 passed. These results establish hosted CI behavior only, not physical-device, signing, or production release acceptance.

## Android stage and auxiliary sound

MIDI lyric cues retain original fragment timestamps and character boundaries. StageView uses those source events for highlighting, the existing audible clock for position, and cached StaticLayout objects for stable text. No word timings are invented. Adjustable lyric size and optional first-party perspective lights are projections of SessionController state; animation owns no playback clock.
The candidate stage animation keeps those source events authoritative while changing only how they are painted. `core/LyricWordAnimation.java` interpolates between fragment boundaries so the active line fills continuously instead of flipping a whole word, returns the currently sung fragment range, and derives a bounded pitch-energy value from the existing `PitchSource` estimate with freshness decay. `LyricStage` and the fullscreen `StageView` keep their existing scrolling window and cached `StaticLayout` text, then clip a highlight layout across the interpolated source span and add the per-letter wave only to the active fragment. Pitch remains presentation-only: it never changes the cue timeline, `RenderedPlaybackClock`, the FIFO owner or scoring, and the stage renders identically with the microphone off. `CountdownStage` is a presentation-only sticker burst (`5 LODS … 1 ASTIG, then the GO burst`) with a reduced-motion path; the countdown length is a `SettingsStore` value (default four) and `MainActivity.playWithCountdown()` still starts playback through `SessionController.toggle()`, preserving the single transport owner.

Countdown artwork ownership stays inside the view and inside the countdown's own lifetime. The six stickers are `drawable-nodpi` bitmaps decoded off the main thread, one decode per slot (`decoding[]` claims a queued slot so a second `start()` cannot re-queue it) and only for the steps the configured countdown can reach; nothing is decoded while the countdown is hidden. `artGeneration` fences completions, so a decode that finishes after `cancel()`/detach is recycled instead of installed. Because a window-hosted cue is a fresh `CountdownStage` per countdown, `onDetachedFromWindow` bumps the generation, shuts the decode worker down and recycles the retained stickers; `onAttachedToWindow` re-decodes for a stage that keeps running. The drawing path applies the fit and pop scale to the canvas and draws the bitmap centred — the byte-size fit is never applied to the offsets alone, which would paint the native 768×768 art off-centre. `start`/`cancel`/`dismissFinalCue`/`BADGE_SIZE_DP` remain the public surface.


PartyAudio; KeypadSounds (SoundPool, 1 stream, sonification) for keypad key feedback gated on !isPlaying() owns at most four SoundPool voices and one separate MediaPlayer for explicitly enabled idle intermission music. SessionController alone decides eligibility using foreground, audio focus, current song, loading state and the existing FIFO. It stops auxiliary audio on focus loss/background and never consumes reservations for SFX. Builtin synthesis runs after the main library becomes ready. Custom pad validation runs on IO; per-slot generations retire stale validation/load results, and preference changes commit only after decode acknowledgement. Original media is reused byte-identically from My Set.

## Android personal stage media

StageMediaStore is owned by the serial IO executor. It copies selected files into hash-named private storage, validates content and bounds before committing versioned AtomicFile selection metadata, preserves original bytes and rolls back failed/cancelled imports. Photos are limited to 32 MiB and 100 megapixels/16,384 pixels per dimension; display decode samples to at most 2,048 pixels and honors EXIF orientation without rewriting the source. Videos are limited to 512 MiB, 8,192 pixels per dimension and six hours. Only the replaced same-kind private copy is removed after commit; unknown files are not swept.

SessionController remains the sole queue/transport owner and publishes the selected visual through independent operation and display generations. StageSurface owns only a lifecycle-bound muted looping MediaPlayer, its TextureView surface and the existing lyric projection. It starts visual video only in the foreground, releases it when inactive/detached, retains Scenic behind failed/unrendered video and fences stale preparation callbacks. Fullscreen suppresses the redundant primary video renderer; a separate external-display projection may own another decoder. No camera, audio monitoring, network permission or second karaoke queue is introduced.

MainActivity retains its stage/transport/navigation tree across controller publication and rebuilds only the selected control panel. Home and legacy utility destinations use that persistent layer; reference-led destination screens own their headers and actions, so MainActivity hides the persistent stage, transport, workspace toolbar and navigation row while they are active. Five weighted navigation tabs remain available on the persistent-layer screens. The app icon reuses the original recovered iOS artwork byte-for-byte. The test-only solid-color silent MP4 is procedurally generated and has documented provenance; no third-party clip is bundled. Cloud run 38825170997 passed source 2ced06c5c6063e15e227cc094b2462a36a03e7f2: APK/instrumentation assembly, lint, native sanitizer checks, all 201 domain checks, browser interoperability and 47 actual API 35 runtime checks. Physical-device acceptance remains open.

## Optional Android front-camera preview

The 0.5.0 source adds pinned AndroidX Activity 1.10.1 and CameraX 1.5.3. MainActivity becomes a ComponentActivity so CameraX binds to the actual host lifecycle. CameraStage binds only Preview with DEFAULT_FRONT_CAMERA and COMPATIBLE PreviewView rendering; no ImageCapture, ImageAnalysis or VideoCapture use case exists.

Activation requires an explicit user action and CAMERA grant. A transient request flag and generation reject late permission/provider callbacks. The one active preview moves between the primary/fullscreen projection; external display uses a still fallback. Leaving the foreground explicitly unbinds, removes observers/views, cancels the readiness deadline and disables activation. Returning or recreating the activity does not opt in again. Missing/busy/failed cameras leave saved media unchanged, with no retry loop. Camera hardware is optional, and microphone/internet/shared-storage permissions remain absent.

Build-generated runtime notices retain dependency coordinates and the exact embedded upstream LICENSE/NOTICE text, accessible offline in My Set. APK validation inspects merged permissions and the generated asset. Run 38826875086 passed on source 4da765035dd3cbeec6e69f38581138225b706e6d: APK/instrumentation assembly, lint, permission/notices gate, native sanitizers, 201 domain assertions, browser interoperability and all 60 emulator checks; emulator results cannot establish physical orientation, camera quality or thermal behavior.

## Android dry microphone input

MicrophoneInput is composed by SessionController and owns no output, queue, playback clock or file writer. Explicit permission/foreground activation creates a transient run identity. Nonblocking mono PCM16 capture at 48 kHz runs on its own worker with bounded input buffers, a five-second no-data bound and privacy-sensitive capture on API 30+. API 29+ silenced-client state disables the run. UNPROCESSED is selected when advertised, otherwise VOICE_RECOGNITION; vendor preprocessing remains possible.

At most one 4,096-sample dry frame is analyzed at a time on a separate worker, no more often than every 125 ms. A bounded YIN difference workspace estimates 70–1,000 Hz periods after silence/nonfinite/aperiodic rejection, searching shorter periods to reject high-frequency fundamentals rather than labeling subharmonics. Immutable measurement snapshots expire after 750 ms and are read by the existing UI tick without rebuilding the stage or control panel per frame. Run-local data and identity checks retire late analysis; stop immediately removes public readings and the capture worker releases AudioRecord independently. Backgrounding, focus loss and noisy-route interruption disable input; returning requires a new explicit action.

This batch has no microphone AudioTrack, effects, recording, completed-song score or singer identification. Input estimates can contain backing music. Hardware input compatibility, acoustic quality and latency remain acceptance items. Monitoring/output route enforcement and calibrated dry scoring remain follow-ups; this input service must not become another playback owner.

## Android optional monitored output (0.7.0 candidate)

MicrophoneMonitor owns one independent AudioTrack and receives copies of the existing AudioRecord PCM blocks. It never modifies dry analysis, opens another input or owns karaoke reservations. Explicit foreground/input-active selection accepts only wired headphones/headsets, USB device/headset and analog line-out. Enumeration alone is insufficient: AudioTrack starts with zeroes and zero volume, and actual routed output must match the selection within 1.5 seconds. API 36 checks the complete routed-device list and rejects multiple outputs. A closed MonitorRouteGuard cannot resume after route loss; a new explicit action creates a new guard. Routing notifications, selected-device removal, worker checks and parent lifecycle/focus cancellation mute and retire the activation. Callback/native/hardware latency means transient physical feedback cannot be categorically excluded without equipment testing.

A bounded 8,192-frame MonitorBuffer starts at a 1,440-frame input floor and uses linear interpolation with occupancy feedback bounded to +/-0.5% consumption adjustment for independent nominal-48-kHz clocks. Overrun drops stale buffered input; underrun emits silence and re-primes. Discontinuities reset effect tails. One output worker owns reusable 480-frame blocks and fixed delay-network memory; input offers run separately with bounded synchronized copies. Nonblocking output writes have a 500 ms no-progress bound. No audio is saved or networked.

Dry/Room/Hall/Echo are first-party monitor-only effects with finite input sanitization and a +/-0.9 sample ceiling. Output volume starts at 10% per activation and clamps at 35%; these software bounds do not control external amplifier gain. Effect/volume changes cannot opt in to output. Stop immediately mutes, invalidates the run and clears queued input; the worker pauses, flushes and releases the track and its callbacks. No automated success claim is made for physical wired/USB playback, acoustic safety or low latency. Pitch correction, calibrated melody scoring, companion and official YouTube remain follow-ups.

Routing limit: before API 36, AudioRouting exposes only getRoutedDevice; this implementation can verify that single reported route but cannot categorically exclude an additional unreported output. API 36 uses the complete AudioTrack.getRoutedDevices list. The privacy/UI text discloses this limit and the monitor remains experimental/default-off. Preferred-device selection is never treated as proof of actual routing.

## Android Bluetooth headset monitoring candidate

Bluetooth SCO and BLE headsets are accepted as monitored outputs next to wired headphones, USB audio and analog/aux line-out, because the microphone belongs to the same worn device. Speaker-class routes (built-in speaker, Bluetooth A2DP speakers, HDMI/ARC) stay rejected: the microphone hears them, so monitoring there is a feedback loop.

A Bluetooth activation asks the platform for the communication route (`AudioManager.setMode(MODE_IN_COMMUNICATION)` plus `AudioManager.setCommunicationDevice`, API 31 and newer) and then plays with `USAGE_VOICE_COMMUNICATION`; without that request a media track keeps playing from the built-in speaker. The activation owns the request only while it runs and clears it, restoring `MODE_NORMAL`, when it stops. Communication routing replaced the SCO broadcasts in API 31, so platforms below API 31 are not offered a Bluetooth output at all.

The link negotiates in one to three seconds, so a Bluetooth activation uses a six-second readiness bound and a 2.5-second write no-progress bound instead of the wired 1.5 s and 500 ms bounds; route identity, mute-before-verify, retirement and re-opt-in rules are otherwise unchanged. Bluetooth SCO carries mono call-quality audio with more delay than a wired route, so no acoustic-safety, quality or latency claim is made for it. Capturing the Bluetooth device's own microphone into the app is not implemented: `MicrophoneInput` still opens the built-in microphone with `UNPROCESSED`/`VOICE_RECOGNITION` at 48 kHz.

## Android optional pitch-following scoring (0.8.0 accepted source)

The existing bounded SMF parser now retains track index, note-channel masks, bounded track/instrument labels and real lyric evidence without changing event timing, MIDI rendering or imported bytes. MelodyTarget requires exactly one lyric-bearing or explicitly vocal/melody-labelled track with one non-drum note-bearing channel. It rejects ambiguous candidates, overlapping or incomplete note lifetimes and noncentral channel pitch bends (including bends from another track). No target is invented for MP3/WAV or unlabelled high notes. Extraction runs with MIDI preparation off-main.

SessionController remains the single owner. Each started reservation installs its distinct UUID as the playback identity and its complete immutable target. A separate opt-in creates MelodyScoreSession off-main with stale-request and identity fencing. Natural completion finalizes at most once; manual stop, replacement or preparation failure cannot publish a score. A last result retains title/singer/identity and a bounded numerical summary in session memory only. Insufficient/silent input shows no reportable numerical score.

Scoring observes the existing dry pitch estimate on the 100 ms foreground tick regardless of whether voice controls are expanded. Whole-frame/epoch fences reject data spanning start/resume/calibration/control changes. Timing uses the estimated dry-frame center, its arrival age, audible source position, source tempo and a manually adjustable -500..1,500 ms offset. This is an estimate requiring physical calibration, not measured input latency. Source-end-clamped playback rejects later frames, including the MIDI release tail. Key/tempo/calibration changes cancel and rebuild the accumulator; pause/resume and foreground transitions retire crossing frames.

SoundFontPlayback exposes an audible control fence: main-thread key/tempo requests receive identities, the audio worker records the first newly rendered frame, and only the actual playback head can acknowledge it. An old acknowledgement cannot settle a newer request. Scoring waits for that fence and a subsequent complete dry frame, rather than comparing new targets against buffered old-key/old-tempo audio. Volume alone does not reset scoring. Existing rendered source-clock ownership is unchanged.

The scorer uses binary target lookup and constant-size incremental best-confidence slot aggregation, without a growing observation array. Source slots scale with tempo (200 ms at normal pace). Half-open note windows avoid double counting boundaries; final expected coverage always includes the complete target, including unobserved endings. At least 20 matched slots and 10% coverage are needed before reporting a finite estimate. Invalid/nonfinite, low-confidence, silent, out-of-order and foreign-identity samples are rejected. Pitch accuracy and timing coverage form an informal estimate; backing music can be mistaken for a singer and no ability assessment or physical scoring accuracy is claimed. Monitoring/effects remain separate, with no recording or networking. Pitch correction, secure companion and official YouTube remain follow-ups.

Oversized optional track/instrument labels are skipped without rejecting otherwise playable MIDI. Overlong decoded labels are not truncated into explicit vocal-name evidence. Lyric/event bounds and original media bytes remain unchanged. Regression fixtures cover both oversized metadata and misleading name truncation.


Accepted Android 0.8 source `57dc0611cb54435802a4bd7d226e00983dd3c8f6` passed run [38845590252](https://github.com/kanta-gelo/Kanta-reborn/actions/runs/38845590252): APK/instrumentation assembly, lint, native sanitizers, all 328 domain assertions, browser interoperability, permission/notices gate and 110 actual API 35 emulator checks. PR #21 merged as `5e6d5dc09f4bbfed25566d6dc17dfc20fe0cf25b`. No prior assertions were removed. Physical timing/scoring accuracy remains unverified; verified download packaging is separate. See ANDROID_SCORING_CHECKPOINT.md.


## Android optional chromatic correction (0.9.0 candidate)

MicrophoneMonitor composes ChromaticPitchCorrector before its existing Dry/Room/Hall/Echo processor on the one output worker. No second capture, song queue, playback clock, file writer, native library or dependency is introduced. Off bypasses the corrector completely. The existing dry AudioRecord analysis and scoring path are unchanged. Each monitor run owns an immutable correction selection/epoch; activation requires an already verified allowed output and separate explicit user action. Stop, input loss, route loss and backgrounding retire that run and its correction selection. A fresh run starts off. A single generation-fenced readiness publication enables the UI after actual routing is verified.

The first-party processor uses two complementary Hann-weighted fractional delay taps, an 8,192-float history and a precomputed 4,097-float window at 48 kHz. Input/output block lengths remain equal, with no growing buffer or audio-worker allocation. The 4,096-frame sweep plus 480-frame minimum creates roughly 10–95.3 ms of algorithmic tap delay; unshifted fallback has a fixed 2,528-frame (52.7 ms) delay. These are mathematical buffer lengths, not measured device or total round-trip latency. Ratio and wet transitions smooth over nominal 40 ms and 10 ms time constants. Output is finite and limited to +/-0.9 before existing effects. On discontinuity or selection replacement, histories/effect tails are reset; final cleanup clears them.

Stable existing dry estimates in 70–1,000 Hz, confidence at least .85 and RMS at least .008 select a nearby equal-tempered semitone. A .6-semitone hysteresis threshold prevents boundary chatter and bounds shifts to +/-60 cents. Estimates must be no older than 300 ms and their complete 86 ms frame must follow the activation/discontinuity epoch. Invalid, stale, silent or uncertain estimates relax to equally delayed unshifted input. Correction is chromatic, not song-melody/scale guidance or formant-preserving processing; it can color the voice and produce artifacts. Physical voice quality, latency and feedback remain unverified. No audio is saved or uploaded.

Algorithm references (concepts only; no third-party source copied): Miller Puckette, The Theory and Technique of Electronic Music, pitch-shifter section, https://msp.ucsd.edu/techniques/v0.05/book-html/node115.html ; Android low-latency guidance, https://developer.android.com/games/sdk/oboe/low-latency-audio and https://developer.android.com/ndk/guides/audio/audio-latency . This change retains the existing AudioTrack worker; it does not claim Oboe/AAudio implementation or measured low latency.


## Hosted Android 0.9 acceptance

Source `4f48e051dcd815e878205eda43bf9331591e279d` passed run [38881735518](https://github.com/kanta-gelo/Kanta-reborn/actions/runs/38881735518): all 364 domain assertions and 116 actual API 35 emulator checks, APK/instrumentation assembly, lint, native ASan/UBSan checks, browser interoperability and merged permission/offline-notices checks. PR #25 merged as `2851a0b81f43698a99b036b8dd28aa25c0d495eb`. Existing assertions remain enabled. The accepted output is artifact `12038226827`; checksum-verified packaging must preserve these APK bytes before changing public downloads. Physical corrected voice quality, artifacts, feedback and total latency remain unverified. Secure companion and official YouTube remain queued. This entry supersedes candidate hosted-pending statements above.


## Production Android 0.9 verified

Website source `95855ff18e9c1758e53a4315bf460b9f29ee876b` passed static run `38882633589` and READY preview `dpl_ESS6EucV9dVBs8x7y9tKzjGSqxK8`. All 15 preview pages/assets matched source with CSP, and real browser inspection confirmed Android 0.9, the 364/116 checks, source/download identity and setup navigation. PR #27 merged as `4c8e8066dc9f480de1922410628990eb788df4d5`. Production deployment `dpl_4xB8tKDdT61KhkSMnTRLx21HS4de` is READY on https://kanta-public.vercel.app; all 15 production pages/assets match validated bytes with CSP. The browser independently confirmed the public Android 0.9 page and bundle `12038451005` from packaging run `38882359866`. Original private reader/styles/notices and unsigned iOS application bytes are unchanged.

Post-deploy verification caught a competing production deployment returning 404. The public alias was restored to the verified deployment, and the persistent Vercel project settings now explicitly use root `apps/web`, output `.`, no framework, and empty install/build commands. The corrected public alias and all 15 responses were verified after restoration. Deployment READY alone is insufficient: check the public alias, content and security headers before declaring completion.

Pitch correction implementation, acceptance, verified packaging and website publication are complete. The next software task is secure companion control, followed by official YouTube playback. Physical voice quality/timbre/artifacts/feedback/latency, scoring calibration, camera/external-display acceptance and iOS production signing remain open. This checkpoint changes Markdown only and requires no additional native build.


## Android optional companion boundary

Android 0.10 adds foreground-only, explicit private-IPv4 companion hosting/client control through the existing SessionController/FIFO. The actual Java 17/Views, storage, imports, audio engines, CameraX and platform separation remain unchanged. INTERNET is added for private Java sockets; no new dependency, cloud service, discovery broadcast or iOS protocol change is introduced. KCP1 uses a 128-bit random expiring pairing secret, mutually authenticated HMAC handshake, HKDF direction keys and ordered AES-GCM records. Commands are limited to bounded search/queue metadata, reserve/cancel and Play/Pause/Next; sensors and file access are excluded. A single worker owns socket work; main-Looper mutations check active foreground run and cancellation. Background/Stop revokes immediately, with no automatic reconnect. See ANDROID_COMPANION_CHECKPOINT.md for exact framing, bounds, replay scope, no-forward-secrecy limitation and acceptance.

Candidate core compilation and all 443 domain assertions passed (79 new companion checks); browser interoperability and Swift layout guards pass. Hosted build/lint and actual emulator socket/queue/lifecycle checks remain pending. Physical two-device networking, iOS compatibility and independent security review remain open. Public downloads remain accepted 0.9 until separately verified packaging/publication.


### Kanta-Connect pairing-code logging boundary

`KantaConnectHost` creates a single-session 128-bit pairing code and exposes it only through the owner-facing pairing UI/QR route. The code is credential material, not diagnostic data: Logcat and host status callbacks must not receive it. Startup logs may report the listening port and lifecycle state only. The encrypted protocol and pairing lifetime are unchanged.

## Android OTA self-update (branch feat/android-ota-update)

The Android app includes a framework-free OTA update subsystem with a strict core/app boundary:

### Core contract (`ph.kanta.reborn.core.update`)

Pure JDK package compiled by the existing empty-classpath `compileCoreRegression`/`coreRegression` tasks (no Android imports):

- **UpdateJson**: strict bounded JSON parser — rejects duplicate keys, raw control characters, unpaired surrogates, leading zeros, over-nesting; max 256 KiB feed.
- **UpdateManifest**: validates `kanta-update-feed` version 2 (legacy v1 rejected), channel "stable-reconstruction", publishedAt ISO-8601 UTC, root sourceCommit 40-hex SHA, and a 1..2 artifact `android` list keyed by `abi` (`arm64-v8a`, `armeabi-v7a`). Every artifact requires `versionCode >= 1`, `versionName` shape, `minSdk >= 26`, `apkUrl` policy, `apkBytes` 1..400 MiB, `apkSha256` 64-hex, `signingCertSha256` 64-hex, a string `notes` of at most 1024 chars, and boolean `mandatory`. Artifacts must share versionCode/versionName, and unknown/duplicate/per-artifact source fields are rejected.
- **UpdatePolicy**: pinned feed URL `https://kanta-public.vercel.app/updates.json`; HTTPS-only durable-artifact host allowlist: `https://github.com/usermalik20-del/Kanta-reborn/releases/download/<tag>/<file>` canonical URLs plus redirect targets `release-assets.githubusercontent.com` and `objects.githubusercontent.com`; refuses GitHub Actions artifact URLs, `http`, `userinfo`, query/fragment on the canonical host; path case-sensitive.
- **UpdateDigest**: SHA-256 hex + ".part" staging file naming.
- **UpdateDecision**: pure decision matrix — `NOTHING_PUBLISHED`, `DEVICE_TOO_OLD`, `ARTIFACT_NOT_DURABLE`, `OLDER_OR_SAME_VERSION_PUBLISHED`, `DIGEST_MISMATCH`, `DOWNLOAD_REFUSED`, `APPLY`.

### App layer (`ph.kanta.reborn.update`)

- **AppUpdateManager**: single-worker executor; feed check via `HttpURLConnection` with strict UTF-8 decode; `manifest.selectAndroid(Build.SUPPORTED_ABIS)` chooses the device artifact with no cross-ABI fallback; resumable Range download into app-private `files/update/` staging dir reusing `.part` files with HTTP 200/206/416 handling, zero-based restart accounting, free-space check, and a 400 MiB ceiling; SHA-256 verification; atomic rename to `kanta-update-<sha12>.apk`; `cancel()` and `close()`; Listener protocol `onState`/`onProgress`/`onReady`.
- **UpdatePackageInspector**: installed `versionCode` via `androidx.core` `PackageInfoCompat`, optional signing-cert SHA-256 extraction, `canRequestPackageInstalls()`, `ACTION_MANAGE_UNKNOWN_APP_SOURCES` intent, `FileProvider`-based `ACTION_VIEW` install intent.

### AndroidManifest.xml

Added `android.permission.REQUEST_INSTALL_PACKAGES` and a non-exported `androidx.core.content.FileProvider` (authority `${applicationId}.fileprovider`, `grantUriPermissions`, service `res/xml/update_paths.xml` exposing only `files-path update/`).

### app/build.gradle

Added `implementation 'androidx.core:core:1.13.1'`.

### MainActivity integration

New Controls > "App update" entry (`controlsAccessory`) opening a programmatic dialog (check button, status text, horizontal progress bar, install button); manager created lazily with installed version code and platform API level; `onStop` cancels in-flight work, `onDestroy` closes worker; diagnostics report gained an "update" line with last status.

The check and download callbacks share one `MainActivity.showUpdateProgress(bytes, total)` renderer: it sets the "Downloading update… %d%% · x of y MB" text and a percentage (`setMax(100)`) bar, and falls back to "x.x MB" with an indeterminate bar when the feed carries no total. Do not let a callback set only the bar — the downloaded/total counter is part of the dialog contract.

### Feed generation (`tools/prepare-update-feed.py`)

Generates `apps/web/updates.json` as `formatVersion` 2 from `apps/web/downloads.json` (published android source SHA), `verified-downloads/android/build-info.json` (three `abi`/`source`/`file`/`sha256`/`bytes` artifact records) and per-ABI `apk-metadata.json` identity (`versionCode`, `versionName`, `minSdk`, `signerSha256`). Each durable `apkUrl` is `v<version>-preview-<sha8>/app-<abi>-release.apk`. Missing or duplicate ABI evidence, inconsistent release identity, unsupported ABIs, oversized APKs, an unverified signer, and an existing v1 feed are all `FeedError` refusals; the tool never writes on refusal and exits 1.

### Tests

- `tools/tests/test_android_update_contract.py`: 9 unittest cases (schema, deterministic URL, URL policy mirror, source selection, malformed-input refusal, build identity, atomic write, no-write-on-refusal).
- JVM suite `apps/android/app/src/test/java/ph/kanta/reborn/core/update/UpdateContractRegressionTests.java` registered in `CoreRegressionTests` (runs in `coreRegression` task).

### CI integration (`.github/workflows/platform-download-publishing.yml`)

Android validation builds owner-signed standalone splits with `-PkantaAbiSplits=true`. The release produces two device ABIs — `arm64-v8a` and `armeabi-v7a` (x86_64 was dropped from the release in 2026-12-09; android-validation no longer runs an x86_64 emulator runtime walk — the owner device-tests instead). The publishing step verifies both ABIs, creates release tag `v<version>-preview-<sha8>`, and uploads `app-arm64-v8a-release.apk` and `app-armeabi-v7a-release.apk` as immutable assets; an existing asset with a different digest is refused. The publish step then runs `tools/prepare-update-feed.py` for Android and stages `apps/web/updates.json` into the downloads commit.

### Privacy

"Optional Android self-update" disclosure added to all four privacy files (`apps/android/app/src/main/assets/privacy.txt`, `apps/web/privacy.html`, `apps/ios/PRIVACY.md`, `apps/ios/PublicSite/privacy.html`).

### Boundary rules

- **Durable hosts**: only the canonical GitHub Releases download host and its documented redirect targets; no Actions artifacts, no `http`, no userinfo, no query/fragment on canonical host.
- **HTTPS only**: feed URL and artifact URL must be HTTPS.
- **Exact permission set**: APK platform permissions are exactly `{CAMERA, RECORD_AUDIO, INTERNET, REQUEST_INSTALL_PACKAGES}` (verified by `tools/verify-android-runtime-package.py`).
- **Staging directory**: app-private `files/update/` only; `.part` staging files; atomic rename on success.
- **Cancellation**: `AppUpdateManager.cancel()` cancels in-flight work; `onStop` cancels, `onDestroy` closes worker.

### Honesty notes

- The feed is committed in `apps/web/updates.json` and served through the `vercel.json` routing table. The current checked-in entry is still legacy v1 and therefore rejected by the v2 parser. The v2 publisher only regenerates it after a successful two-ABI signed build supplies complete artifact evidence; the v1-to-v2 live-feed migration is still open.
- `signingCertSha256` is emitted from `apksigner` metadata for the exact signed APK and is checked against the app manifest contract.
- No local JVM/Gradle build was possible in this environment (JVM cannot start on iSH: `getcpu(2)` unsupported) and no APK, emulator, runtime or physical-device acceptance ran. Java correctness is guarded by CI (`coreRegression` + `android-validation`) only.
- The GitHub Release asset creation makes every post-merge Android build a public release asset automatically; this is a publication side effect, not a release claim.
- App update is user-initiated (off by default), HTTPS-only, SHA-256 verified, staging is app-private; install needs the separate Android "Install unknown apps" permission.


## Hosted Android 0.10 acceptance

Final source `d777334eec73996116fdf2c01d97ac73a3a53958` passed run `38885716463`: all 448 domain assertions (84 companion cases), 139 actual API 35 emulator checks, APK/instrumentation assembly, lint, native ASan/UBSan, captured browser interoperability and the CAMERA/RECORD_AUDIO/INTERNET permission/notices gate. Initial source also passed the complete suite; the final source adds bounded peer JSON nesting and strict UTF-8 checks. An independent Python cryptography client verified the JCA handshake, HKDF, framing and both direction keys. PR #28 merged as `51b57e0052c8f01d08fac04f12cccae06b189ad5`. Accepted original artifact is `12039807731`. No existing assertion was disabled. Physical two-device networking, iOS interoperability, forward secrecy and independent security review remain open; Android acceptance does not establish those properties. Public downloads remain verified 0.9 until checksum-verified packaging and website publication.


## Production Android 0.10 verified

Website source `f2bd2b517f0a9059084b2604cddcdc9b2cf1e66c` passed hosted run `38886674120`; preview `dpl_2bG6QWnkFVbkT7YLVuwyxBgLAr13` is READY. All fifteen preview routes/assets returned 200 and retained CSP. Fourteen responses matched source exactly; the homepage matched source plus Vercel's appended preview feedback-script tag, which is blocked by the unchanged CSP. Browser navigation confirmed Android 0.10 source d777334e, the 448/139 counts, accepted download identity and companion setup guide.

PR #30 merged as `0a11058b2d70182b2956d57b2f320edbe19762ee`. Production deployment `dpl_H9fF42EU9QobF613s7Y4d7Rvfkbt` is READY on https://kanta-public.vercel.app, using explicit `apps/web` root, `.` output and empty install/build commands. All fifteen public responses returned 200, matched validated source exactly and retained CSP; production has no appended feedback tag. Browser inspection of canonical `/android` independently confirmed version 0.10.0, source d777334e, run 38885716463 and Android bundle 12040160062. Both platform download pages use successful packaging run 38886416353; iOS bundle 12038684955 preserves the unchanged unsigned IPA. The 26,974,938-byte Android APK SHA-256 is 7743d1994c500b472f86829ea041307303f0f908d0e5505b788c35ca76026d3d. The downloaded packaging manifest archive digest was checked independently.

Android companion implementation, automated acceptance, original-byte packaging and website publication are complete. This is an experimental Android-to-Android milestone, not cross-platform or independently audited security acceptance. The recovered iOS plaintext protocol remains incompatible; encrypted iOS interoperability is the next companion milestone, followed by the queued official YouTube integration. Physical two-device networking, audio quality/feedback/latency, scoring calibration, camera/external displays and production app signing remain open. Final handover updates are Markdown only and introduce no runtime, workflow, dependency or asset change.

## iOS encrypted Android-host controller candidate

`CompanionProtocol` uses system CryptoKit to implement the accepted KCP1 client handshake, HKDF-SHA256 labels and AES-256-GCM ordered records. `EncryptedCompanionClient` uses Network.framework for explicit RFC1918 IPv4/45731 connections, serial request/response ownership on MainActor, generation fencing after every network suspension, 5-second connect/handshake and 15-second exchange deadlines, 5-second polling, 512-request and 10-minute limits. Stop, closing the screen or scene inactivity cancels the socket, clears snapshots/channel state and requires explicit new pairing. No background operation, DNS/discovery, reconnect or plaintext fallback is added. The 128-bit host code is entered through SecureField, cleared after submission and never persisted. `CompanionProtocol.isValidPairingInput(address:code:)` is the single source of truth for Connect enablement; its private-IPv4 and exact 32-character hexadecimal policy is shared with the handshake's secret validator and exercised by package tests. CryptoKit manages key storage; best-effort variable release is not a claim of guaranteed memory zeroization.

`EncryptedCompanionView`, reached from Control's remote screen, controls an Android host's existing SessionController/FIFO with search (10 results), reserve, cancellation and Play/Pause/Next. It never owns another queue or requests sensors, files, SFX, effects or full catalogs. Typed replies are capped before JSON decoding (32 KiB and eight levels), correlated to request UUID and validated for field/list bounds and distinct row IDs. Reservation UUIDs come from the host. Busy taps are ignored instead of racing exchanges; repeated deliberate reservations get different request identities. A lost response is not retried across sessions.

This milestone is iPhone/iPad controller → Android host only. The recovered Bonjour/PIN iOS host remains separate, plaintext, explicitly labeled legacy and incompatible. It is not upgraded by this client. Android public 0.10 bytes/website and current unsigned iOS download remain unchanged pending changed-source acceptance and separately verified packaging. Protocol lacks forward secrecy and independent review; physical cross-device behavior remains unverified. Tests include independent fixed Python vectors, adversarial records and a real TCP Swift client exchange with the unmodified production Java codec and a synthetic peer queue. That peer is not Android runtime/device acceptance.

### Legacy Bonjour host admission hardening (2026-11-16)

The native Bonjour host now admits at most four concurrent sessions, including
unpaired peers. A connection that has not completed the six-digit PIN exchange is
closed after 20 seconds; successful pairing cancels the deadline. Stop and PIN
rotation cancel sessions and reset admission state. This bounds unauthenticated idle
socket retention, but it does not add confidentiality or a global failed-PIN rate
limit. Keep the native protocol on trusted LANs only.



## Fullscreen stage presentation-gate wiring (PR #36 repair)

The Host-owned `KantaPresentationGate` must be passed through `SingingFullscreenPresentation` and `FullscreenKaraokePlayerView` into the fullscreen `KantaMainPlayerView`. Both stage projections share the same modal owner; neither creates a replacement gate. The iOS source guard checks this complete dependency path to prevent missing-argument simulator compilation regressions. The earlier PR #36 run 39022026489 failed simulator compilation because fullscreen omitted the new required dependency; this patch is a build repair candidate, not runtime acceptance. Both iPhone and iPad navigation walkthroughs remain required before merge or release.

## Fullscreen modal ownership repair

The background SingingModalPresenter now retains a weak identity for only the karaoke player it creates and dismisses that player directly. UIKit's presentedViewController may refer to an ancestor's presentation, so it must never be used as permission to dismiss unrelated SwiftUI menus or sheets. The active-playback walkthrough verifies that More remains visible across redraws, then enters/exits the library without changing playback. UI harness waits for rendered controls and observed menu presentation, with bounded retries only for the idempotent open-menu action. This repair changes app presentation only; package/core source, FIFO ownership and audio semantics remain unchanged. Changed-source simulator execution remains required. Reference: https://developer.apple.com/documentation/uikit/uiviewcontroller/presentedviewcontroller .

### Persistent KANTA route presentation (iOS PR #31)

The root stage and sheet destination routes share one state-owned SwiftUI sheet. The More menu is a persistent native list instead of a transient confirmation dialog, so frequent now-playing updates cannot tear down route presentation or collide with a second sheet presenter. Dedicated fullscreen UIKit still dismisses only its own player. The encrypted Android companion form places IP/code inputs before setup prose and validates private-address and 32-hex-character requirements in the UI and again at the network client boundary. This UI state does not own transport, queue, media or secrets persisted outside the in-memory form; invalid public addresses are rejected before socket allocation. Device/UI acceptance remains pending for this candidate.

### PR #31 sheet and remote navigation ownership repair

After [iOS run 38923007543](https://github.com/kanta-gelo/Kanta-reborn/actions/runs/38923007543), the prior route-as-optional sheet binding was replaced by two explicit root presentation states: a stable `isSheetPresented` Boolean that owns sheet lifetime and a `sheetRoute` that selects its content. The More stage action opens the sheet; switching between destinations does not dismiss it; Done closes it; onDismiss resets the selected destination. This isolates playback-driven HostView refreshes from sheet dismissal.

RemoteView's encrypted `NavigationLink` now uses the native navigation tap without a competing simultaneous gesture. Its existing onDisappear cleans up the legacy Bonjour/PIN connection (and clears the typed PIN); `EncryptedCompanionView` retains independent foreground-only KCP1 session revocation. The Android FIFO/session authority and media playback are unaffected. iPhone/iPad simulator acceptance is required before the change is considered verified.


> **Design authority:** [Engineering architecture contract](ENGINEERING_ARCHITECTURE_CONTRACT.md) defines mandatory ownership, presentation-state and planned-feature boundaries. Historical status sections below are not proof of current release acceptance.


## iOS presentation ownership — candidate repair (2026-10-17)

Root, Host and Stage now route SwiftUI sheet requests through one main-actor gate. Requests are retained by owner while another sheet is transitioning and activated only after its `onDismiss` callback; duplicate queued requests from the same owner are coalesced. This addresses the one-tap Search race after Library dismissal without changing the playback controller or FIFO. UIKit fullscreen now acquires and releases through the shared gate in the PR #36 candidate; current-head simulator walkthroughs remain required. Simulator walkthroughs on this source head are required before this candidate is considered verified.


## iOS presentation-gate candidate (2026-10-17)

The shared main-actor gate now serializes navigation, Host and Stage sheets, and UIKit fullscreen requests. Fullscreen Search/Queue are modeled as a child stage owner: dismissing the child restores fullscreen ownership, while dismissing the UIKit player releases ownership only from its actual completion callback. Requests arriving during dismissal remain queued by owner. The presenter dismisses only the player controller it created. This is still a candidate until changed-source compilation and complete iPhone/iPad walkthroughs pass.

### Noninterruptive session-save handoff (iOS PR #36 candidate)

Natural completion may leave an optional pending favorites save while Library is presented. The stage must not automatically replace Library dismissal with the session-save sheet: an explicit `Save session` action opens that Host-owned sheet. A pending save must not suppress observation of subsequent playback; later finished sessions are accumulated until Save/Don't Save resolves the decision. The Host presentation gate still serializes the explicit sheet request. Both iPhone and iPad runtime walkthroughs must verify the first Search tap and the deferred save action before this is accepted.


### Fullscreen entry from CONTROL

The CONTROL sheet keeps its fullscreen action in a bottom safe-area inset outside the scrolling List, where it remains reachable while detailed controls are expanded. The stage-preview affordance and CONTROL inset action both call the Host-owned transition, which marks the Host sheet as dismissing and queues fullscreen through the shared presentation gate. UI walkthroughs target the stable CONTROL identifier, wait for the fullscreen child sheet and player to leave the accessibility tree, then verify stage Search is hittable after exit.

## CONTROL fullscreen accessibility (PR #36)

CONTROL presents its fullscreen action in a bottom safe-area inset outside the scrolling `List`. The action retains accessibility identifier `controls.openFullscreen` and delegates to `HostView.openFullscreenPlayer()`, preserving the shared presentation gate and UIKit dismissal callback. Keep this entry point persistent on iPhone and iPad; do not put the only fullscreen action in a conditional list section or navigation toolbar. This change requires fresh iPhone/iPad walkthrough evidence and does not by itself establish that fullscreen dismissal or subsequent Search is correct.

Fullscreen lifecycle hardening (PR #36): the UIKit presenter completes gate dismissal before updating the SwiftUI presentation binding, allowing the underlying Stage to request Search without inheriting stale fullscreen ownership. A cancelled queued acquisition must enter dismissal instead of presenting an obsolete fullscreen player. Both behaviors require iPhone/iPad runtime validation; source changes alone are not acceptance evidence.


### Fullscreen teardown waits for its child sheet

When a fullscreen Search or Queue sheet is open, its HostViewController remains the fullscreen player's presented controller until UIKit completes the sheet dismissal. A fullscreen Exit request is held by the shared presentation gate while the child owns the stage. The Exit action updates the binding and directly calls `SingingModalPresenter.requestDismissal()`. The presenter must not dismiss or release its player until the gate's stage `onDismiss` restores fullscreen ownership; it observes that gate handoff and resumes teardown only then. This prevents the child-sheet dismissal callback from being mistaken for completion of the parent fullscreen dismissal. The iPhone/iPad walkthrough closes the child, exits fullscreen, waits for the unique exit control to disappear, and then verifies the Host Search can open.


## PR #51 foreground player lifetime repair — October 18, 2026

Online preview lifetime is separate from local transport/FIFO. Each selection has a distinct UUID; native owners retire the previous WebView before replacement and on foreground loss. Teardown is terminal and errors cannot affect a newer preview. iOS uses a per-sheet MainActor owner; Android MainActivity synchronously releases before Dialog replacement and blocks inactive opens. Audio-focus arbitration remains open. See `YOUTUBE_LIFECYCLE_CHECKPOINT.md` for code, tests and unvalidated gates.

## Planned KANTA Library Folder auto-recognition (owner approved 2026-10-18)

**Status: requirement only; implementation and tests pending.** This is queued behind the active PR #51 independent YouTube player reliability batch; PR #52 remains the separate UI restoration effort. Do not claim this is shipped or silently introduce it into the playback PR.

When a user explicitly chooses a parent folder (named KANTA or otherwise), recognize known child directory names case-insensitively: `songs/` (.mid, .midi, .kar and supported karaoke audio), `sound/` (.sf2), `videos/` (ordinary media videos), `mp3s/` (ordinary audio), `bgv/` (stage background videos), `bgphoto/` (stage background images), `assets/` (optional user-provided visuals), and `idx/` (optional legacy index files). Missing folders are allowed; unrecognized directories must not cause failure. Do not treat index files as trusted executable content or as authoritative over validated metadata.

Use each platform's permissioned document/folder access APIs, with no assumption of unrestricted filesystem paths. Reuse existing import, media validation, catalog, and atomic persistence owners rather than creating a second library or queue. Classify by recognized folder plus verified supported media type; reject mismatches safely, skip unsupported items, preserve original bytes, and avoid duplicates through stable content identity. Provide progress, bounded traversal, cancellation, partial-failure reporting and idempotent retry. Keep single-file and ordinary-folder imports working. User media is not bundled or uploaded. iOS/Android parity is the acceptance target, subject to platform permission restrictions.

Before implementation, inspect current Android SAF tree traversal and iOS bookmarked library imports; write tests for partial folder layouts, mixed-case names, duplicate files, unsupported media, symlink/provider cycles, cancellation, interrupted import, and reimport. Update user-facing Library instructions and storage documentation when actual code lands. No CI or runtime acceptance is implied by this specification.

### Unified KANTA library with SongHub-compatible import (owner revision 2026-10-18)

Use **one KANTA-managed library and catalog**, not separate SongHub and KANTA libraries. The importer accepts both the native KANTA folder layout and compatible legacy SongHub folder trees (including a parent folder called SongHub) through a normalization layer. Legacy names are **input aliases only**; the user-facing brand, internal storage ownership, database and exports remain KANTA. No SongHub code, branding or proprietary media is bundled.

Normalize `songs` to karaoke-song candidates, `sound` to SF2 candidates, `videos` and `mp3s` to general media, `bgv` to stage video, `bgphoto` to stage photos, `assets` to optional visuals, and `idx` to untrusted optional legacy index input. Directory naming alone never establishes playable media or trust. Preserve source provenance as metadata, deduplicate bytes without collapsing intentional queue reservations, and leave original files untouched. Importing a SongHub tree must never overwrite existing KANTA selections, sound bank, queue, or backgrounds without explicit user choice. Folder structures can be incomplete and filenames may have mixed case.

The single import pipeline must scan with provider-safe limits, preview categorized results, allow explicit confirmation, validate formats and licensing expectations, commit atomically where practical, and report skipped/failed items. Keep existing one-file and arbitrary-folder imports. Test identical media imported from both layouts, invalid/mismatched extensions, duplicate catalog identities, and legacy `idx` files that are missing, corrupt, or contain unsafe paths. Platform storage APIs and existing catalog ownership remain authoritative. The separate paired indexed-container path is implemented on Android as a read-only, user-initiated import: it resolves validated per-title 2 KiB block references or validated trailing byte-offset layouts and rejects ambiguous mappings rather than guessing physical order. It validates payload bounds before decryption/inflation and never treats a standalone blob as a song. The broader normalized SongHub folder-tree importer described above remains a **planned feature**, not a claim of general working SongHub compatibility.

## Audio synthesis engine decision (owner approved 2026-10-18, revised 2026-10-28)

**Build tooling:** Android validation uses the checked-in Gradle 8.14.9 wrapper with its verified distribution checksum; the wrapper version is kept current enough that the lint-debt gate does not report a new Gradle version finding.\n\n**TinySoundFont is the MIDI/SoundFont synthesis engine for KANTA on Android.** It is integrated under MIT via `app/src/main/cpp/soundfont.c` with a JNI wrapper (`NativeSoundFont`), declared in `apps/android/THIRD_PARTY_NOTICES.md`, and satisfies dim-10 (old KANTA native deps: TinySoundFont + CameraX only). The vendored header is the fork `usermalik20-del/tinysoundfont` at pinned revision `b7692fe14ad9de8c467f788b02ac39bb8e1ef834` (release `kanta-vendor-b7692fe`): the hardening patch, quality engine defaults (Catmull-Rom interpolation, ramped low-pass, SF2 modulators, chorus/reverb stages, SF3 pad fix, `tsf_playback.h` wrapper), native PCM16 SF2 sample storage (half the sample RAM of the float path, byte-exact rendering), bounded sample-tail reads, controller reset/sustain fixes, `sampleTotal` post-decode frame count — plus FluidSynth-parity features: multi-voice parametric chorus (up to 8 voices, sine/square LFO, configurable speed/depth), parametric reverb (roomsize/damping/width/level), LFO waveforms (random sample-and-hold, sine, triangle per SF2 spec), poly/key pressure (CC25) as modulator source, portamento (CC65 time + note-on flag glissando), sostenuto pedal (CC66 latches/releases notes), GS key shift (NRPN 127/118 + data entry), GS SysEx (Roland DT1) reverb/chorus macros. New public API: `tsf_set_chorus`, `tsf_set_reverb_params`, `tsf_set_reverb_preset`, `tsf_set_chorus_preset`, `tsf_sysex_gs`, `tsf_channel_key_pressure`, `tsf_channel_set_sostenuto`, `tsf_channel_set_keyshift`, `tsf_channel_note_on_glissando`. The app still calls the same JNI surface from one worker; none of the new engine APIs is wired into KANTA code yet, so behaviour changes for loaded MIDI/SoundFont playback are the new interpolation and modulator/filter defaults, not new app behaviour. iOS retains its existing synthesis stack (AudioKit/Tonic/SoundpipeAudioKit); no FluidSynth integration is introduced on either platform. Do not integrate or license Un4seen BASS/BASSMIDI/BASS_FX as part of the planned SongHub compatibility work. Keep the synthesis adapter isolated behind the platform playback contract; retain native audio decoders for non-MIDI formats and the separate YouTube player. FluidSynth is not a KANTA dependency; do not report it as integrated. Verify SF2 loading, MIDI/KAR events, lyrics synchronization, tempo and key controls, audio focus/session ownership, resource cleanup, and parity in platform tests. SongHub shubidx/shubblob parsing is an independent read-only interoperability task and does not require BASS. No proprietary SongHub APK libraries or bundled media may be copied into KANTA.


## Pitch estimation decision - SPICE on TensorFlow Lite (owner approved 2026-10-30)

**SPICE is the pitch estimator for the pitch-practice and learning features on Android.** It is a
self-supervised pitch-extraction model, integrated as an optional DSP adapter behind the
framework-free `core.PitchSource` port. It is not a second capture path and it does not replace
the synthesis engine.

This is a deliberate exception to dim-10 ("TinySoundFont + CameraX only") and to the repeated
"no new dependency" statement in the milestone records. The reasoning is recorded here so the
exception is not mistaken for a general loosening of the rule:

- The exception covers exactly **one** dependency, `org.tensorflow:tensorflow-lite:2.16.1`, and
  exactly **one** model asset, `app/src/main/assets/spice.tflite`. Nothing else about the
  dependency set changes.
- TensorFlow Lite declares no permissions and pulls in no Google Play services, so the APK keeps
  its exact CAMERA/RECORD_AUDIO/INTERNET permission set.
- The AAR carries its Apache 2.0 LICENSE, which the build copies unchanged into the generated
  offline `runtime-notices.txt`. The model and the runtime are declared in
  `apps/android/THIRD_PARTY_NOTICES.md`.
- The microphone keeps exactly one owner. `MicrophoneInput` remains the only `AudioRecord`
  holder; the SPICE adapter is fed the same captured block the monitor already receives and never
  opens a capture of its own.
- The adapter is optional. If the model cannot be loaded it is not created, and the pitch features
  fall back to the existing frame detector instead of failing.
- The existing frame detector still runs and still drives scoring. SPICE replaces the estimate the
  pitch features read through `PitchSource`, not the scoring path.

The model's output is not a frequency. It is a normalised value that requires the published
calibration `semitones = 24.37 + 62.51 * pitch` before it means anything. The capture runs at
48 kHz and the model consumes 16 kHz, so `core/SpicePitch` resamples with a 33-tap
Hann-windowed sinc low-pass at 4.5 kHz before inference; without that low-pass, content above
8 kHz folds into the model's band and the model reports a fundamental that is not in the audio.

The practice target is the song's own key. `core/MidiLyrics` reads the key-signature meta event
and `core/MidiKey` converts the signed sharps/flats count into the tonic pitch class and a
target note in the octave of middle C, so practice follows the song instead of a constant. A
file without a key event falls back to A4, and the learning assistant is given the real key
name instead of a fixed "C major".

The cost is size, and the owner accepted it on 2026-10-30: the model is 8.7 MB and the runtime
adds its native library per packaged ABI, so the installable grows by roughly 20 MB. That is
recorded here as an accepted tradeoff rather than an open question, so it is not re-raised. The
alternative considered and not taken was a smaller model at lower pitch accuracy.

Device acceptance is still required: the confidence threshold, inference latency on real

### Pitch Settings UI (Controls accessory)



The **Controls** accessory now exposes pitch configuration via three buttons:



- **Pitch Settings** — Opens a dialog with:

  - **Voice Coach Sensitivity** (SeekBar 0.1–3.0, presets Beginner/Normal/Pro)

  - **Default Target Pitch** (Note spinner C4–B5, custom Hz 20–2000 Hz)

  - Values persist via `SettingsStore`: `pitch.assistantSensitivity`, `pitch.targetHz`, `pitch.targetName`

- **Pitch Practice** → `ACCESSORY_PITCH_GAME` (existing Pitch Meter Game)

- **Voice Coach** → `ACCESSORY_LEARNING_ASSISTANT` (existing Learning Assistant)



`LearningAssistant.setSensitivity()` scales the perfect/good/close thresholds.
`PitchGameOverlay` uses stored `targetHz` as fallback when no song key signature is present.
`SessionController.practiceTargetHz()` still provides song-aware target from MIDI key signature (`0x59` meta).

Ownership: `SettingsStore` (`ph.kanta.reborn.settings`) is the single persisted store for the pitch keys. `MainActivity` owns the dialog and writes through it, `PitchGameOverlay` reads the fallback target, and `LearningAssistant` holds no persistence of its own. `AchievementSystem` moved to `ph.kanta.reborn.feature.achievement` so the framework-free `core/` boundary and its empty-classpath `coreRegression` compile stay intact.
hardware, the calibrated accuracy of the estimate, and that the target actually follows a song
with a key signature have not been measured on a device.

## Android online preview follows authoritative playback publication — October 18, 2026

Baseline: PR #51 `5c1b0f4`, whose reconstruction and focused iPhone smoke checks passed. The online/local overlap guard previously ran only after primary Play/Next button callbacks. Encrypted companion commands bypass those callbacks, and backend start acknowledgement is asynchronous, so those paths could leave a visible online player alive after local playback started.

MainActivity now reconciles the preview at the start of the existing SessionController listener's render callback. All published local starts/resumes retire the online instance; primary buttons again issue only controller commands. The preview owner does not pause local transport, consume reservations or introduce a playback queue. Replacement/dismissal guards remain unchanged. This closes a controller-observation gap, not general OS audio-focus arbitration or a guarantee of zero overlapping audio frames. SFX/intermission, iOS native runtime and physical audio/session acceptance remain separate.

The Android instrumentation uses real KCP1 socket commands to reserve/start a local starter while a preview is open, waits for backend start acknowledgement, verifies native preview retirement, pauses, explicitly reopens the preview, resumes remotely and verifies retirement again. Reservation alone must preserve the preview, normal FIFO consumption remains checked, and local Stop must not reopen online playback. New-head APK/lint/emulator acceptance is pending. No website, dependency, permission, persistence or remote-protocol change.


## Android local/online audio coordination candidate — October 18, 2026

SessionController owns a transient online-audio UUID and native-retirement callback; MainActivity owns the matching visible WebView. There is no second queue, decoder or local transport command. Claim rejects active/preparing karaoke or enabled microphone/monitoring, stops auxiliary effects/intermission, disables automatic intermission restart and abandons idle native audio focus. Every native audio-focus acquisition retires the online player synchronously first. Automatic intermission evaluation is suppressed while online owns audio; explicit effects, microphone, local start/resume and intermission actions yield online ownership. Matched release ignores stale lifetimes; background revokes before cleanup. The native player keeps its own official playback controls and user-gesture requirement.

This Android candidate does not establish iOS audio-session parity, WebView media/OS interruption behavior or acoustic silence timing. See YOUTUBE_LIFECYCLE_CHECKPOINT.md for regression coverage and pending hosted/device gates.


## iOS native online-player component test boundary — October 18, 2026

`KantaNativeTests` is an iOS simulator application-hosted XCTest bundle. It compiles the unchanged `YouTubeEmbeddedPlayerView.swift` directly into its own test module, with the existing core package dependency, so production release apps do not need testability enabled or public testing hooks. It exercises real WKWebView/owner/coordinator lifetimes without loading remote media. This is component-native coverage, not SwiftUI presentation, real video/audio, consent, account or advertisement acceptance. The existing smoke workflow selects these three tests plus the unchanged focused navigation test; explicit named-pass verification rejects missing execution or restarted-run false greens.


## iOS audio handoff candidate — October 18, 2026

Based on PR #51 head `5d25f62993c8b003099c345b5387172a1fdf5af7`. AppServices constructs one MainActor KaraokeAudioOwnership alongside the existing LocalKaraokeController and a shared intermission owner. The coordinator owns only an ephemeral online UUID/retirement callback and foreground/microphone eligibility; it owns no queue, local transport, persistence or YouTube commands.

Online claims acquire the controller's existing cancellation-aware operation gate, reject actual playing state, stop SFX, suspend both idle rendering engines without Pause/Stop or position changes, then atomically recheck microphone/foreground/monitor eligibility on MainActor before stopping intermission and configuring the shared playback session. Local load/resume/playing seek and SFX retire the online native owner before native output. Remote commands and natural advance use these same controller paths. Capture announces activity synchronously before its permission await and releases it on denial/failure/stop; native output preserves capture's playAndRecord category. Session errors fail visibly. Foreground loss retires online ownership; returning does not reopen it.

The sheet cancels pending claims on close and rechecks its request UUID/foreground/ownership after suspension. The representable also checks ownership before attachment/load, preventing a revoked pre-mount session from constructing an active player. Stale release cannot clear a replacement. Intermission stops immediately, invalidates fades, and requires explicit re-enabling; automatic snapshot updates cannot reclaim online audio. Source files and reservation/playback identities are unchanged.

Regression coverage adds controller preparation/cancellation/microphone races, paused song/FIFO identity, explicit Next/SFX handoff, stale release, foreground, session failure and both rendering routes. Native smoke adds real WKWebView retirement-before-session configuration and synthetic AVAudioPlayer intermission handoff/restart; the named-pass verifier now requires all five native cases plus navigation. The test target compiles the two production components directly; no app testability, dependency or permission change.

Local layout, presentation, starter resources/generation and whitespace checks passed. Hosted Swift compilation, package execution, unsigned simulator app build and expanded native/navigation smoke are pending on the resulting source. Physical audio timing, real embeds/ads, interruptions, privacy and full iPhone/iPad release acceptance remain open. No zero-overlap timing, signing, merge, deployment or release is claimed.


### Accepted hosted iOS audio coordination — October 18

Source `6f7a0ece9e42cc500ce4f52cc414c58e5e11b58e` passed reconstruction 39112387766 (178 Swift tests, 54 tooling tests, unsigned simulator app build and Android validation) and smoke 39112387680 (all five native cases plus focused navigation, explicit named-pass gate). The iOS session/auxiliary implementation and hosted regression gap is closed. Actual SwiftUI online-sheet/media flow and physical embed/interruption/privacy/ads acceptance remain open; no zero-overlap timing, merge, signing or release is implied. See docs/YOUTUBE_LIFECYCLE_CHECKPOINT.md for evidence and next steps.


The PR #51 online-sheet UI candidate adds two actual host-navigation/foreground/paused-starter flows, retaining separate native/component coverage. Stable control identifiers and explicit link-keyboard dismissal do not change audio/FIFO ownership. Smoke requires eight named passes; full release walkthrough requires all seven UI cases. See YOUTUBE_LIFECYCLE_CHECKPOINT.md for scope, source and pending hosted/device evidence.


## PR #51 HTTPS companion candidate — October 18, 2026

Both platforms now have explicit Host / Companion Remote entry. BrowserRemoteHost (iOS) and BrowserCompanion → BrowserRemoteServer (Android) serve independent bundled copies of the same first-party HTML/CSS/JS on the selected private interface, HTTPS port 45732. The browser interface is also embedded inside each app. Assets are checked byte-for-byte across platforms, without a native cross-platform build/runtime dependency.

TLS uses a fresh, one-day, self-signed RSA-2048/SHA-256 certificate with an IP subject alternative name per hosting session. No private key or certificate is bundled or uploaded. iOS uses Security/Network.framework and device-only Keychain entries cleaned on stop/next initialization; Android uses in-memory JCA/JSSE. Native clients require an exact host SHA-256 certificate fingerprint: iOS WebKit server-trust delegate, Android per-request HttpsURLConnection trust manager for both resources and a bounded WebView command bridge. No accept-all SSL handler or plaintext downgrade is installed. Browser guests must verify the actual certificate fingerprint out of band against the host before entering its pairing code; browser warning acceptance alone proves no identity. Real Safari/Chrome trust/bootstrap usability and independent security review remain gates.

The separate KBR1 capability contract uses HTTPS POST with bounded KCP1-style binary command fields; it does not change KCP1 framing or make the old iOS plaintext host encrypted. A five-minute random 128-bit pairing code grants a random 256-bit per-guest bearer token. Up to four guests, ten-minute sessions, three incorrect pairing-code attempts (capacity-only denials do not consume this budget), thirty-minute foreground hosting, strict Host/Origin checks, no CORS, 8 KiB headers, 1 KiB request bodies, 16 KiB replies and no-store/CSP/frame/sensor restrictions bound the surface. Each guest pins completed operation identities and input bytes without eviction, capped at 512 replies/1 MiB; conflicting identity reuse is rejected. Disconnect/revocation never stops host playback. Backgrounding revokes hosting and clients; neither automatically reconnects.

Adapters dispatch into the existing LocalKaraokeController and SessionController. Search returns at most ten metadata results; queue projections include at most ten reservations, with stable distinct identities. Play/Pause/Next/Stop, reserve and cancellation target only the local engine. No media/files, microphone/camera access, online transport or second FIFO is exposed. Unsupported YouTube, Previous/seek, Favorites, Host Cam and FX controls remain labelled unavailable. See COMPANION_BROWSER_CHECKPOINT.md for source/tests and acceptance limits.


## Native Keychain test access boundary — October 18, 2026

`LocalNetworkControl` owns ephemeral browser-host session identity installation/removal. The Release-configured iOS app-hosted `KantaNativeTests` target accesses only the existing identity operations through the module's `@_spi(Testing)` surface; ordinary clients must use the host protocol, not the test SPI. This does not change session identity lifetime, transport security, Keychain accessibility or application signing. The native certificate/private-key round trip and deletion remain mandatory simulator execution gates, separate from Swift package compilation and physical-device acceptance.

## iOS embedded Stage presentation — candidate (2026-10-24)

Main `ca23b87871feb5b384c1613d8ba9d75457575456` still fails iPad embedded Search/keypad acceptance after the Host SwiftUI sheet was consolidated; [walkthrough #40081230815](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40081230815) shows the Host stage and Search control but no accessible `stage.keypad.0` after the tap. The internal presentation failure path is not logged, so the low-level cause remains unconfirmed.

The current repair candidate gives embedded Stage Search/Queue a stable UIKit presenter (`KantaEmbeddedStageSheetPresentation`) mounted in HostView's background. Host CONTROL/session-save/Favorites retain their SwiftUI sheet; fullscreen Search/Queue retain their own child sheet. All requests continue through `KantaPresentationGate` and reuse the existing `HostViewModel`; no playback, queue, media or persistence ownership changes. The candidate is not accepted until the source guard, reconstruction and full iPhone/iPad walkthrough pass on the exact same PR head.


## Embedded Stage presenter lifecycle contract (2026-10-24)

Embedded Search/Queue are owned by `KantaStageSheetModalPresenter`, not a competing SwiftUI `.sheet`. Its UIKit representable must occupy the Host bounds while remaining non-interactive, retry presentation when layout/attachment changes, and recover a stale owned controller instead of silently leaving the shared presentation gate held. Blocked presentation states are logged with the `KANTA_STAGE_PRESENTATION` prefix. The exact-head iPhone and iPad walkthroughs are required before acceptance; source checks alone do not prove runtime behavior.


## Window-level iPad tap diagnostics — October 25, 2026

The temporary Stage action-row probe is diagnostic instrumentation only: its recognizer must not cancel application touches, its logged touch point and hit rectangle must both be expressed in window coordinates, and its recognizer must be detached with the representable lifecycle. Keep this probe separate from presentation ownership; it reports where a touch lands but does not dispatch Search/Queue requests or change the shared presentation gate. The compiler-compatibility and cleanup contract is enforced by tools/check-ios-presentation-contract.py. See docs/TESTING.md and docs/CI_FAILURE_REPAIR_LEDGER.md for the failed-run evidence and exact-SHA acceptance requirements.

## Stage visual hit-testing invariant — October 25, 2026

The stage scene and camera preview are decorative surfaces, not interaction owners. In candidate walkthrough [#40122872536](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40122872536), the window tap probe recorded a touch at the center of the accessibility-reported Search button ({668, 148.5}) resolving to an oversized `_UIGraphicsView` frame ({32, 117}, 770 × 433) that overlapped the action row. The keypad never appeared. The same stage-background source is present in main commit [`c63116e`](https://github.com/usermalik20-del/Kanta-reborn/commit/c63116e6c2fc39e1e8971b4da89f4befcfab7b0b), whose current walkthrough [#40126621040](https://github.com/usermalik20-del/Kanta-reborn/actions/runs/40126621040) reproduces the four iPad keypad failures. Keep both the scenic/video and camera-preview branches non-interactive with `.allowsHitTesting(false)`; the stage controls and shared presentation gate remain the only owners of their respective actions. The source-contract checker enforces this invariant.

## iOS walkthrough test-budget and device-job boundaries — October 25, 2026

The six More destinations (Song Library, KANTA Songbook, Settings, Companion Remote, iCloud Save, and Legal & Privacy) are separate XCTest cases. Each case launches once, opens one destination, verifies its expected navigation title, captures evidence, dismisses through `navigation.done`, and verifies that Stage More returns. This keeps each destination within XCTest's per-case execution budget without removing navigation coverage or increasing the global timeout.

`tools/capture-ios-runtime.py` must require every named case, and `tools/check-ios-presentation-contract.py` guards the relationship between the test methods and the runner manifest. The visual workflow uses independent iPhone and iPad jobs, each with its own compile/run/evidence result. Stale runs on the same branch may be cancelled; sibling device jobs within a run remain independent. These changes partition test work only and do not change production navigation or presentation ownership. Release acceptance still requires every case to pass on both devices on one exact candidate SHA.


## iOS source-target completeness gate — October 27, 2026

Every Swift file under `apps/ios/Sources` is part of the generated application target unless the project configuration explicitly excludes it. A file is not a harmless design sketch merely because no screen instantiates it: unresolved types, modifiers, property-wrapper requirements, or lifecycle contracts in that directory can break the entire simulator build and device archive.

A workspace redesign must therefore be implemented at the real composition boundary before its new view is added to the app target. All referenced views, presentation models, modifiers, and enums must exist and compile; the integrated view must preserve the current single playback owner and the existing Host/presentation coordinator. Do not land an unintegrated scaffold or add placeholder types simply to silence compilation. If a planned workspace is not ready, keep it out of the compiled source target and document it as planned.

The October 27 regression in `KantaWorkspace.swift` violated this gate: the file was not instantiated by `HostView` and referenced undefined workspace types/modifiers. PR #98 removed that unused scaffold, and PR #96 shipped the compact workspace at the real composition boundary instead. The scaffold file does not exist in the shipped source tree and must not be reintroduced. See `docs/CI_FAILURE_REPAIR_LEDGER.md` for the failing run IDs, compiler diagnostics and repair commit.

## KANTA Host branding and edge-to-edge player — 2026-10-26

The iOS Host's public-facing name is **KANTA Karaoke**. The visible KANTA brand mark appears in the Host greeting and player header; the navigation title, fullscreen header, external-stage standby copy, Bonjour service display name, and user-facing legacy-playback errors use KANTA branding. Internal Swift module and target identifiers such as `GeloKaraokeCore` remain unchanged for compatibility.

The embedded stage/player intentionally bleeds to the device's horizontal edges on compact devices and no longer draws a decorative hairline border around either the stage surface or persistent player strip. The existing fullscreen stage background already ignores safe areas. Keep the stage background non-interactive and preserve existing presentation/controller ownership. Static source guards cover the visible logo/title, network label, playback error wording, and borderless stage/player composition; simulator walkthroughs remain the acceptance gate.
## Compact workspace accessibility identity invariant — 2026-10-27

The persistent transport row is interactive, so its parent `HStack` must not carry an accessibility identifier. On the compact-workspace candidate, the parent identifier `stage.persistentPlayer` was propagated to its descendants. The captured iPhone hierarchy shows the Play/Pause, Next and Queue buttons carrying that parent identifier instead of `stage.playPause`, `stage.next` and `stage.queue`, hiding the controls' own stable identifiers from XCTest and assistive-technology queries. Keep the visual row ungrouped and put identifiers on each actionable child. The toolbar action that opens Host controls must be labelled **More controls**, not **Settings**, because Settings is also a real navigation destination. The presentation-contract guard protects both rules.

Both rules are now shipped on iOS in `KantaMainPlayerView.swift` and mirrored on Android in `KantaWorkspace.java` and `MainActivity.java`. On Android the equivalent of the iOS propagation failure is a container `contentDescription` that collapses its children into a single accessibility node, so the workspace container is `IMPORTANT_FOR_ACCESSIBILITY_NO` and each actionable child carries its own `contentDescription`. The Android **More** popup's control-opening entry is labelled **Controls**, never **Settings**, matching the iOS rule.

## Compact Workspace architecture — 2026-10-27 (shipped)

The Compact Workspace is the shipped composition on both platforms. It implements the **Always on Stage** principle: the karaoke stage is the persistent base layer and utilities are transient accessories presented above it, so the player is never lost and playback, lyrics and camera survive every accessory transition.

| Concern | iOS | Android |
| --- | --- | --- |
| Persistent base layer | `KantaMainPlayerView.embeddedPlayer` stage surface (`stage.persistentSurface`) | `KantaWorkspace.addPersistentLayer` hosting `StageSurface` |
| Transient accessories | `requestStageSheet(.search)` / `requestStageSheet(.queue)` | `KantaWorkspace.activateAccessory(id)` over `accessoryContent()` |
| Single-active enforcement | One stage sheet at a time | `activateAccessory` replaces the active accessory; re-activating closes it |
| Workspace toolbar | Search, Camera, More controls, Expand, More | **More** popup: Search, Queue, Visuals, Controls, Pitch, Coach |
| Device-specific presentation | iPhone partial-height sheet, iPad anchored popover | Handset bottom sheet, large-screen anchored side panel |
| Identity containment | `.accessibilityElement(children: .contain)` on container surfaces | Container `IMPORTANT_FOR_ACCESSIBILITY_NO`; children keep their own `contentDescription` |
| Control-entry label | **More controls** | **Controls** |

Android owns its workspace container in `apps/android/app/src/main/java/ph/kanta/reborn/KantaWorkspace.java` and mounts it from `MainActivity.buildWindow()`. The stage is added as the persistent layer first, so every accessory is drawn above it and the stage subtree is never detached. The Android implementation is additive: the existing tab navigation, panels, YouTube entry, camera, companion, voice, scenic, loop, realm and export paths are unchanged.

**Back navigation is utility-scoped.** `MainActivity` registers an AndroidX `OnBackPressedCallback` with the activity lifecycle and enables it for the logo-triggered Control Deck, a lower utility destination, or a non-Home destination. A system/predictive-back gesture closes the deck or utility first while preserving the persistent stage; when Home is stage-only, the callback is disabled and normal activity navigation proceeds through the dispatcher. Do not restore an `Activity.onBackPressed()` override or suppress `GestureBackNavigation` lint: API 36 predictive-back gestures do not invoke that legacy handler.

A workspace redesign must be implemented at the real composition boundary before its new view is added to the app target. All referenced views, presentation models, modifiers, and enums must exist and compile; the integrated view must preserve the current single playback owner and the existing Host/presentation coordinator. Do not land an unintegrated scaffold or add placeholder types simply to silence compilation. If a planned workspace is not ready, keep it out of the compiled source target and document it as planned.


## PR branch freshness and exact-SHA acceptance — 2026-10-27

A pull request is not eligible for acceptance while GitHub reports a dirty/unmergeable state or its latest head has no validation runs. First reconcile the branch with current main while preserving candidate-only implementation and documentation. Then require reconstruction, focused iOS smoke, unsigned archive, and independent iPhone/iPad walkthrough results for the same resulting code SHA. A prior green run on an older head is historical evidence only; never infer validation from a commit that has no attached run or from a branch that cannot merge cleanly.

<!-- party-sounds-assets-committed -->
## Android legacy songbook interoperability

The Android app now carries the read-only counterpart of the iOS `LegacyCompatibility`
layer in `ph.kanta.reborn.core.songbook`. The classes mirror the iOS interpretation
one-for-one — index probe, offset correlator, span index, payload prefix probe and a
neutral `IndexedContainerCompatibility` facade — so both platforms describe the legacy
indexed container identically and the format details stay confined to one package per
platform. The layer is framework-free so the existing `coreRegression` task exercises it
on a server JVM, it is covered by synthetic fixtures only, and no song catalogue is
committed. It never decodes or executes a protected payload, never becomes a second
playback or queue owner, and it does not change the `docs/ARCHITECTURE.md` engine
decision: KANTA keeps its own synthesis and scoring path, does not integrate BASS, and
does not copy proprietary APK libraries or bundled media. `tools/check-product-branding.py`
fails CI when legacy product branding reappears under `apps/` or the Android application
id changes. Evidence, open items and the rejected alternatives were recorded in
`replica/meg-format.md`, a design-history directory removed on 2026-11-30 as
superseded dead design notes; the decision rationale stands in this document.

## AdSense nonce and consent security contract

The old static-site limitation is addressed by the request-time Vercel renderer described above. Every public HTML response receives a fresh nonce and a matching strict CSP; every inline or dynamically injected script must carry that response nonce. Do not replace this with a fixed nonce or a rolling host allowlist. Analytics and AdSense remain optional and load only after affirmative visitor consent. Rejection and later revocation must prevent or stop third-party loading. The private Songbook remains outside the consent injection and never executes third-party advertising JavaScript. The implementation is a candidate until preview routing, nonce/CSP matching, consent behavior and Songbook isolation pass on the exact PR head; publisher approval and Auto Ads account configuration remain separate external gates.

## Dim-3 catalog ownership (Option 3b, accepted 2026-10-28)

Folder scan (`songs/`) is the single authoritative catalog source for KANTA Karaoke.
The legacy Meg container (`kantidx`/`kantablob`, MKMD payloads) is an optional
user-initiated importer — it materializes decoded `.mid`/`.mp3`/`.wav` into the KANTA
library through a separate flow, never through `SqliteSongCatalog.rebuild()`.

Constraints preserved:
- One catalog, one playback path.
- The decoder never touches `ReservationQueue` or `RenderedPlaybackClock` owners.
- Key material is needed only at import time, supplied at runtime — never committed to repo/CI (Option B).
- MKMD decode port stays framework-free in `core/legacy/MkmdDecoder.java`, fixture-tested via `coreRegression`.

Shipped (2026-10-28):
- `MkmdDecoder` (AES-256-CBC + raw DEFLATE, 64 MB caps both directions, post-decode
  signature re-validation) and `MegContainerImporter` (user-initiated importer,
  `O_EXCL|O_NOFOLLOW` 0600 temp files, delete-on-failure) live in `core/legacy/`.
  `MegContainerImporter` is excluded from the framework-free `coreRegression` task
  because it uses `android.net.Uri`; `MkmdDecoder` stays in it.
- `SqliteSongCatalog.importFromLegacyContainer(...)` is the public entry point; it is
  never called from `rebuild()`.
- `apps/android/THIRD_PARTY_NOTICES.md` records the ported decoder (runtime key only).
- `MkmdDecoderRegressionTests` covers round-trip (MIDI/WAVE/MP3) and adversarial
  inputs (block alignment, bad magic, unsupported version, wrong key, 64 MB cap).

Open items:
- Device acceptance of the importer against a real Meg container (hosted CI runs the
  JVM fixtures only; a green build is not device acceptance).
- The importer has no UI surface yet; it is reachable only through the catalog API.


## iOS cloud signing and device installation

Cloud iOS compilation, simulator acceptance, unsigned device packaging, Apple signing, and physical-device installation are separate release states. The current unsigned artifact workflow does not create an installable IPA. A free Apple Personal Team does not authorize Safari OTA distribution; do not expose an unsigned IPA as an iPhone installer. The approved constraints, supported testing paths, and exact Safari OTA release gate are maintained in [IOS_CLOUD_SIGNING_AND_DEVICE_TESTING.md](IOS_CLOUD_SIGNING_AND_DEVICE_TESTING.md). The historical Ad Hoc workflow under `apps/ios/.github/workflows/` is not discoverable by GitHub Actions because workflows must live under the repository-root `.github/workflows/`; do not claim it is active or move/enable it until its action pins and release gates are reviewed.


## iOS cloud validation evidence boundary

The hosted iPhone/iPad walkthrough jobs run Apple simulators, selected with `xcrun simctl`, and execute XCTest using the iOS Simulator destination. Report these as simulator acceptance only. They do not represent physical iPhone/iPad testing, signed installation, hardware audio, camera, or device-performance acceptance. Keep cloud compilation, simulator UI acceptance, unsigned device packaging, Apple signing and physical-device acceptance as distinct states.


## Verified download workflow identity

The exact-SHA packaging contract resolves the Android preview APK from `KANTA Android validation`, the unsigned iOS IPA from `KANTA iOS unsigned artifacts`, and the simulator acceptance evidence from `KANTA iOS visual walkthrough`. These workflow names are part of the release contract and must match the root workflow definitions and regression fixtures. Packaging must refuse missing, failed, stale or mismatched source runs; it must never substitute an older artifact.


## Exact-SHA download publication automation

Android and iOS download publication are independent release paths. Android publication resolves only the successful Android validation artifact from its exact main-branch SHA. iOS publication resolves only the unsigned iPhoneOS IPA from its exact main-branch SHA and additionally requires the iPhone and iPad simulator walkthrough on that same SHA. Neither platform waits for or rewrites the peer platform's provenance.

Android and iOS packaging are independent: Android publication requires only the accepted Android validation artifact for its exact main-branch SHA; iOS publication requires only its exact main-branch unsigned IPA plus the matching iPhone/iPad simulator walkthrough. The publisher validates the selected platform's signing state and provenance, writes only that platform's page and manifest entry while preserving peer metadata, and dispatches the existing Vercel production deployment only after website verification. The two platform artifacts are not required to share a source SHA.

The iOS download remains an unsigned personal-signing input; this automation does not create Apple signing identities, provisioning profiles, Safari OTA installation or physical-device acceptance. A failed or missing exact-SHA gate fails closed and leaves the previous website downloads untouched. A rejected non-fast-forward publication push also fails safely rather than overwriting newer main-branch work.

**CI execution detail (2026-10-31):** Pull requests receive one independent five-minute Ubuntu documentation-sync run, regardless of platform. The script compares the PR base with the PR head, so docs may be updated in any commit in the PR but must be present before the PR passes. On `main`, the same check is a step inside the already-triggered platform/release/deploy job; it does not create a second runner. The two iOS simulator device jobs each execute the guard before Xcode work. This keeps documentation correctness mandatory without coupling web changes to native build triggers.


The request-time renderer also removes any legacy static `/analytics.js` script element from recovered page source before nonce decoration. A nonce only authorizes execution under CSP; it is not a consent decision. `site-consent.js` remains the sole runtime loader for Analytics and AdSense after explicit acceptance. Preserve this separation in future page/template changes.

## Android validation runner ownership — 2026-11-01

`android-validation.yml` owns the Android source/build/runtime gate. Its manual-dispatch input selects only the Git ref; the full acceptance suite remains mandatory and cannot be replaced by a screenshot-only mode. Push and pull-request triggers remain separate top-level workflow events. `tools/run-android-runtime.py` owns emulator provisioning, private-network readiness, APK installation, instrumentation execution and evidence collection. The private-IPv4 guard is a prerequisite boundary: only its missing-network failure is conditional; installation and instrumentation execute after the guard succeeds. UI screenshots are copied to the workspace's `files/` directory, matching the artifact upload paths. The workflow and runner do not own application playback, queue, persistence or sensor state.

Every named UI walkthrough screenshot is required evidence: all nine reference-led destinations plus the My Set imported-library and active-SoundFont captures. The runner copies each from app-private storage into `files/` and fails closed when retrieval is unsuccessful or the file is empty; the artifact path and runtime destination must remain identical.

## Android stage presenter and camera target contract — 2026-11-01

`MainActivity` owns the primary stage as `StagePresenterImpl`; `StageSurface` is a separate lifecycle-bound renderer used for fullscreen and external-display surfaces. These are not interchangeable types. `CameraStage` binds its preview to the primary presenter's `BackgroundStage` preview when the primary stage is active, and mounts a dedicated preview into `StageSurface` for fullscreen/external output. On fullscreen transitions, camera ownership moves to the new target and returns to the primary presenter on dismissal (not to a cached PreviewView that teardown may already have detached). The target owns presentation cleanup: stopping CameraX unbinds the use case, clears observers and the surface provider, then explicitly detaches the preview from `StageSurface` or asks `StagePresenterImpl` to restore the background that was active before camera opt-in. `BackgroundStage` reports camera visibility only when its active source is CAMERA and its preview is attached and STREAMING, so stale CameraX stream observations cannot masquerade as a visible preview. Instrumentation resolves the concrete stage target rather than casting the primary presenter to the fullscreen surface.


### KANTA design-system UI — 2026-11-01

The Android application uses a dedicated presentation layer under `ph.kanta.reborn.ui` that implements
the KANTA dark entertainment design system. This layer is purely presentational; all playback, queue,
persistence, sensor, companion and playback logic remains owned by `SessionController` and
`StagePresenterImpl`, which are unchanged.

### Design tokens (`KantaTheme`)

A single token source defines the KANTA visual language:

- Background `#050B18`, elevated `#081426`, surface `#0D1930`, surface elevated `#12203A`, border `#203459`
- Primary cyan `#29D9FF`, primary blue `#2589FF`, primary purple `#7657FF`, accent magenta `#D946EF`
- Text primary `#F7F9FF`, secondary `#A7B1C7`, muted `#6F7990`
- Success `#36E394`, warning `#F5C451`, danger `#FF5277`
- Radii: small controls 10-12dp, buttons 12-14dp, cards 16-20dp, hero containers 22-26dp, circular controls fully round
- Gradients (cyan -> blue -> violet -> magenta) reserved for emphasis only

### Reusable components (`ph.kanta.reborn.ui.components`)

`KantaCard`, `KantaButton`, `KantaIconButton`, `KantaImageButton`, `KantaScreenHeader`,
`KantaSearchBar`, `KantaProgressBar`, `KantaStepper`, `KantaSectionHeader`, `KantaTabSelector`,
`KantaSongArtwork`, `KantaMediaRow`, `KantaTransportControls`.

All non-home page destinations share the same 48dp icon back affordance and typography through
`KantaScreenHeader`. Goal menus use accessible icon-led cards, and search tabs, media actions,
queue/playback controls and legacy `MainActivity` buttons use the same KantaTheme palette and
pressed/disabled states. These remain view-only changes; authoritative queue, playback and stage
ownership is unchanged.

### Screens (`ph.kanta.reborn.ui`)

`HomeScreen`, `KantaNowPlayingScreen`, `KantaSearchScreen`, `KantaQueueScreen`,
`KantaPitchTempoScreen`, `KantaMicVoiceScreen`, `KantaVisualsScreen`, `KantaFullscreenStage`.
Each screen exposes a `Listener` interface that callbacks into `MainActivity`, which in turn calls
the existing `SessionController` / `StagePresenterImpl` backend methods. No backend behavior is
duplicated or replaced.

### Browser remote

The browser companion (`apps/android/app/src/main/assets/companion/`) is restyled with the same KANTA
design system: `#050B18` background, `#0D1930`/`#12203A` surfaces, `#203459` borders, cyan active
states, responsive 3-column desktop layout collapsing to a single column below 1000px. The wire
protocol, action allowlist, pairing flow and fingerprint verification are unchanged; controls not in
the protocol allowlist (Key -, Key +, Slower, Faster, Fullscreen, Previous) are rendered as honestly
disabled with explanatory tooltips.

The iOS `BrowserRemoteHost` follows the same four-guest admission rule as Android: a correct code
rejected only for capacity does not consume the three-incorrect-code lockout. Incorrect codes still
count, and the five-minute pairing window still closes independently.

## Camera preview ownership across stage transitions

`MainActivity` owns the primary camera preview through `StagePresenterImpl` and creates a dedicated `StageSurface` for fullscreen/external presentation. `CameraStage.moveTo(...)` must bind the preview to the currently visible stage owner, and the CameraX `PreviewView.StreamState.STREAMING` callback must update that owner's visible-camera state. Emulator acceptance covers primary → fullscreen → primary transitions, then explicit disable and foreground-loss cleanup. A successful transfer is proven by the fullscreen `StageSurface.isCameraVisible()` signal, not by the absence of that signal.


## Independent platform artifact publication

Android APK publication is owned by the successful `KANTA Android validation` workflow completion. It accepts only the APK artifact from that exact successful main-branch SHA; it does not wait for or require iOS archive, iPhone/iPad simulator walkthrough, or iOS signing state.

iOS IPA publication is owned by the successful `KANTA iOS unsigned artifacts` workflow completion. It accepts only the unsigned IPA artifact from that exact successful main-branch SHA and additionally requires the iPhone and iPad simulator walkthrough to pass on that same SHA. It never rebuilds or republishes the Android APK.

Both publishers write only their own platform download page and platform entry in `apps/web/downloads.json`. The publisher reads the latest main branch after acquiring a shared publication concurrency group. Before changing the selected platform entry, it checks Git ancestry against that platform's currently published source: the same SHA may publish only when its source workflow run ID is not older than the currently published run; a descendant may publish, while an older ancestor, older same-SHA retry or unrelated history is rejected. This prevents late completions and retries from rolling back a newer download; the concurrency group serializes writes but does not guarantee workflow completion order. The publisher preserves the peer platform's metadata. The `workflow_run` trigger includes `branches: [main]` so feature-branch pull-request completions do not create skipped publisher runs; job-level success, branch and workflow-name guards remain defense in depth. It then validates the website and dispatches the existing Vercel production deployment. A failed validation or rejected non-fast-forward push leaves the previous live download unchanged.

The combined `verified-downloads.yml` workflow is now a contract-only workflow; it must not package or publish either platform. Shared website deployment is downstream of a successful platform-specific metadata publication, not a reason to run both native build pipelines.


## Android library import progress lifecycle — 2026-11-02

The repository performs file-provider I/O on its import workers, but it does not own Activity presentation. `SessionController` now dispatches repository progress and completion through its main-Looper handler and resolves the current Activity listener at delivery time. The listener is cleared on completion, cancellation, folder-scan failure and Activity stop; a returning Activity reattaches only while a library import remains active. This avoids worker-thread View/Toast access and prevents the application-scoped repository from retaining a destroyed Activity.


## Android SoundFont storage budget — 2026-11-02

SoundFont import uses the provider-reported size for a preflight check when available, then rechecks free space during streaming because document providers may omit or under-report size. Every write must preserve a 64 MiB free-space reserve; the final check verifies the reserve itself rather than double-counting the copied file. No fixed 32 MiB file-size ceiling is imposed; native structural validation and bounded loader allocation remain authoritative.


## iOS cancellation-safe playback transactions — 2026-11-02

The iOS `LocalKaraokeController` operation gate serializes commands across actor reentrancy, but every user-initiated transaction must recheck cancellation after awaited library lookups and native preparation. Queue/history/playback identity commits only after successful preparation. If cancellation or audio-session setup failure occurs before `engine.load` begins, leave the current backend untouched. Once native loading starts, stop the uncommitted asset and mark the still-committed current song for reload on the next Play; the current item and FIFO reservation remain unchanged. Natural-completion auto-advance is controller-owned and must not be canceled by a view snapshot poll.


## Android reference-led presentation integration — 2026-11-02

`MainActivity` owns native destination composition and routes Home, Search, Queue, Pitch & Tempo, Mic & Voice, Visuals and Now Playing into the existing Android Views presentation layer under `ph.kanta.reborn.ui`. The screens emit intents to `SessionController` or existing stage/media owners; they must not own a competing playback clock, queue, import catalog or microphone session. Now Playing embeds the existing live `StageSurface`; fullscreen uses the same stage owner. Keep My Set's imported-song visibility and persisted SoundFont inventory/select action intact when evolving the navigation. Browser companion markup and its iOS mirror remain a separate shared-protocol change and are intentionally excluded from this Android-native UI batch.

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


## Independent platform download provenance

The website download manifest has separate Android and iOS release records. Each record owns its source validation run, packaging workflow run, artifact ID, download URL, checksum and retention metadata. The top-level packaging run is retained as a strictly validated legacy fallback only for entries without a scoped value; the artifact URL must match it. Every new publication writes a scoped value and migrates the untouched peer's run from its existing artifact URL. Publishing one platform may update only its page and release record; legacy peer provenance is migrated from that peer's existing artifact URL before the shared compatibility pointer advances. The website verifier requires a platform-scoped packaging run so one platform's publication cannot silently rewrite the other platform's artifact link.


The platform-specific download publisher commits only the manifest and the matching platform page, then explicitly dispatches the Vercel production workflow. Its job-scoped `actions: write` permission is required for that dispatch because GitHub suppresses downstream workflow triggers from ordinary `GITHUB_TOKEN`-originated pushes. Do not broaden the permission to unrelated jobs or platform workflows.

## PR #134 merge reconciliation — 2026-11-02

The Android reference-led UI and shared companion changes were reconciled onto current `main`. Android presentation delegates to `SessionController` and existing stage owners, while iOS/browser companion surfaces remain independently validated. The saved-state fallback opens the Home dashboard when no tab is persisted.

The reconciled reference-led UI uses the current-main `SessionController` API surface, including SoundFont inventory/selection and main-Looper import progress; no second state owner is introduced.

The merged karaoke-stage implementation keeps Home as the launch composition boundary before applying saved accessory/navigation state, matching the runtime walkthrough contract.

## Android user-goal navigation candidate — 2026-11-03

The Android reference-led presentation is being grouped into five user-facing destinations: Home, Sing, Performance, Experience and More. Sing is the entry point for Search, KANTA/YouTube/Local sources, Favorites, Recent, My Set/playlists and Queue. Performance groups Now Playing/lyrics, Key & Tempo, Voice and Singing Coach. Experience groups backgrounds, camera, effects, Scenic/Realm presentation, Party Mode and display/fullscreen. More owns advanced settings, companion, diagnostics and help.

This is a presentation boundary only. `MainActivity` owns the destination and its Back history; `GroupScreen` renders group actions. The screen header and Android's dispatcher use the same Back handler. A child returns to the page that opened it (for example, Search → Queue → Sing), while tapping a bottom tab starts a new top-level path. Dialogs and the control deck close before the underlying page, and destination changes do not replace the mounted stage. Screens continue to issue commands to the authoritative `SessionController`, stage presenter, catalog and microphone/monitor owners. Search uses a bounded embedded keypad with numeric and letter layouts; it suppresses the system IME and does not change search ownership or persistence.

## Android downloadable SoundFonts

`SessionController` serializes the three My Set downloads. `SoundFontDownload`
stages files in app-private media storage, checks response and ZIP integrity,
and verifies that the native synth opens the bank before publication.
For older Android system trust stores, only `ftp.osuosl.org` additionally trusts
SSL.com TLS RSA Root CA 2022. The bundled public certificate is from the Alpine
CA bundle (DER SHA-256 `8faf7d2e2cb4709bb8e0b33666bf75a5dd45b5de480f8ea8d4bfe6bebc17f2ed`).
HTTPS hostname and certificate validation remain enabled; all other hosts keep system trust.
`LibraryRepository` owns registration; downloading does not change the active bank.
Validated PCM banks use the in-place converter even when Vorbis support is enabled;
SF3 retains its separate decode path.

## Android supplied UI and SoundFont assets — 2026-11-03

The Android UI candidate consumes the supplied multicolor VectorDrawables directly; tinting is intentionally avoided because it destroys per-path colors. `LibraryRepository` remains the single SoundFont inventory owner and now installs the two supplied procedural banks (`KANTA KaraokeLive GM v3` and `KANTA LiveStage GM v2`) into its existing app-private media directory and persisted inventory. Playback still opens only the selected bank through the existing SessionController/native adapter. The KANTA-created procedural portion is a runtime asset under the restricted project license; the pinned third-party sample candidates remain excluded until per-file audio licensing is verified.

## Paired ShubBlob import candidate — 2026-11-03

The Android legacy importer resolves title-record byte 8 as an unsigned 2 KiB block reference for the validated index variant. It separately validates trailing byte-offset layouts and rejects conflicting valid layouts, duplicate references, unsupported headers and payloads outside the file. It never pairs titles by scanned physical order. Output creation occurs only after mapping validation. Decoding and `LibraryRepository` ownership are unchanged. Private real-pair verification confirms all title references resolve distinct MKMD records; no media or key is added to the repository. Exact-head mapping CI is pending; paired-file emulator import, runtime-only key handling, storage/cancellation tests and device playback remain open.

## OTA publication safeguards (Android)

Android version identity is taken from the exact APK produced by CI, not from Gradle source. CI passes a bounded `kantaVersionCode` allocation (the workflow run number). `tools/verify-ota-publication.py` extracts package/version/minSdk and the signer SHA-256 from the exact release APK, then downloads and re-verifies the prior feed APK digest. The owner-approved new signer is pinned to SHA-256 `04488bab3deaf6c9702605e27b7e5469e5f1b6bcf2d440b0bd2b507202d385fc`; only a candidate matching that exact pin may cross the historical signer boundary. This deliberate transition breaks in-place updates from older APKs; subsequent releases use normal same-signer continuity. Release signing credentials are main-only Actions secrets and never enter Git or PR jobs. The feed requires verified APK metadata, strictly increasing versionCode and descendant source history. GitHub release assets are immutable.

The persistent owner-controlled release key and its certificate pin are required in CI. The prior APK must remain URL- and digest-verified even during the explicitly approved signer transition. APKs signed by the old identity cannot update in place; start upgrade acceptance from the first release signed by the new identity.
### Android search input ownership
Search input owns an app-local keyboard projection (number and letter layouts) and suppresses the platform IME; keyboard edits flow through the search field.

## Website redesign — 2026-11-07

The public website receives a new design-system layer and page-specific visual features.

### Theme system (`apps/web/theme.css`, `apps/web/theme.js`)
Shared CSS custom properties for palette, spacing, motion tokens, component styles. `theme.js` provides dark/light/system toggle with `localStorage` persistence, smooth 300ms cross-fade via `.theme-transitioning`, and respects `prefers-color-scheme`.

### Micro-interactions (`apps/web/micro-interactions.js`)
- Button ripple (CSS custom properties `--ripple-x/--ripple-y`)
- Magnetic pull on `.button.primary` (cursor attraction, 18% strength)
- 3D perspective tilt on `.feature-card` (`--tilt-x/--tilt-y` up to ±6°)
- IntersectionObserver scroll reveals (`.reveal`, `.reveal-stagger` with staggered delays)
- Count-up animated stats (`data-count-to`)

### Command palette (`apps/web/command-palette.js`)
⌘K/⌃K fuzzy search over 25+ entries (pages, features, guide steps, download anchors). Keyboard navigation, floating FAB hint on desktop.

### Hero animation (`apps/web/hero-animation.js`)
Replaces static `device-showcase` with:
- Canvas gradient blobs + waveform strip driven by simulated FFT bands
- Animated stage mockup: typing lyric sweep, live queue, pitch meter
- Single static frame under `prefers-reduced-motion: reduce`

### Download progress bar (`apps/web/download-progress.js`)
Sticky top bar on `/android` + `/ios-download` fetches `/downloads.json` with a no-store request, validates the selected platform record, exact GitHub Actions artifact URL and checksum metadata, and confirms the page's visible download link matches the manifest. It reports publication-record readiness only; it does not fetch or hash the artifact bytes. Dismissible, session-scoped.

### Stage preview (`apps/web/stage-preview.js`)
Fixed phone frame on `/features` (`data-stage-preview` on `<html>`) that updates scene per scrolled section. Scene types: queue, lyrics (highlight sweep), stage (bars), pads, meter, score.

### Guide parallax (`apps/web/guide-parallax.js`)
Pinned phone illustration on `/guide` (`data-guide-parallax`) with per-step screen animation and palette shift (`--guide-hue`).

### Songbook FX (`apps/web/songbook-fx.js`)
- 3D CSS page flip (prev/next keys, buttons)
- Ambient gold/cyan dust particles over `.book-card`
- Search highlight pulse on `.song-list li.highlight`
- Lock/unlock cross-fade transitions

### Theme toggle UI
Three-button group (☀️/🌙/💻) in header on all pages (`data-theme-toggle`).

### Reduced motion
All animations disabled under `prefers-reduced-motion: reduce` via CSS (`animation-duration: 0.01ms`, `transition-duration: 0.01ms`) and JS guards (instant reveals, no canvas loops, no scroll animations).

### Website redesign JS modules (2026-11-07)
The redesign is implemented as modular JS files loaded by all pages:
- `theme.js` — theme toggle (dark/light/system) with localStorage persistence
- `micro-interactions.js` — button ripple, magnetic pull, 3D card tilt, scroll reveals, count-up stats
- `command-palette.js` — ⌘K/⌃K fuzzy search over pages, features, guide steps
- `hero-animation.js` — audio-reactive gradient canvas + animated stage mockup
- `download-progress.js` — sticky artifact status bar on `/android` + `/ios-download`
- `stage-preview.js` — fixed phone frame on `/features` mirroring scrolled section
- `guide-parallax.js` — pinned phone illustration + palette shift per guide step
- `songbook-fx.js` — 3D page flip, ambient particles, search highlight, lock transitions
<!-- nav removal doc sync -->
<!-- nav removal doc sync v2 -->

## Release artifact hardening and credential boundary (2026-11-09)

The Android and Vercel workflows invoke `bla-agents@3.1.2` to generate candidate output. The current outputs are not integrated into the release artifacts:

- The web CLI writes candidates under `apps/web/.bla-hardened`, but the Vercel route handler and page map still read the original source files. No build or route step consumes the candidates.
- The Android CLI runs after `:app:assembleRelease`, writes candidates under the DEX intermediate `.bla-hardened` directory, and does not repackage them into the APK.
- The CLI's `--verify` validates its own candidate output only. It is not proof that the deployed website or published APK contains the hardened bytes, and vendor benchmark claims are not KANTA runtime verification.

Because BLA is third-party npm code, it runs without deployment or signing credentials. The Vercel token is scoped only to Vercel API/CLI steps. Android signing secrets are scoped only to the release Gradle step; the PKCS#12 file is created under the runner temp directory and removed by an `EXIT` trap. Neither signing secret is written to `GITHUB_ENV`. Both workflows disable checkout credential persistence so the BLA process cannot read a stored GitHub token from `.git/config.

The Android workflow accepts an optional manual checkout ref. Release signing is allowed only when the checked-out commit is an ancestor of `origin/main`; an unmerged ref selected from a main-branch dispatch fails before any signing secret is exposed. Dispatching the workflow from a feature branch remains an unsigned validation path.

The Vercel production deploy and domain-attachment jobs are restricted to `refs/heads/main`. Their production token is step-scoped and never exposed to BLA candidate generation.

Repository-level security controls are separate from this workflow boundary. On 2026-11-09 GitHub reported `main` as unprotected, and no CODEOWNERS file or CodeQL workflow was present in the repository tree. Dependabot and secret-scanning settings were not verified by this audit. Enabling branch protection or configuring repository security settings requires repository-admin action.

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

## Android bundled legacy key library

Owner decision (2026-11-24): the distributed `shubidx`/`shubblob` container files
are already in public circulation and KANTA is the player for them, so the unlock
material ships with the app. Every build packages `legacy-import-keys.txt` from
main assets — a labeled, versioned table of 64-hex-digit AES-256 keys with
32-hex-digit IVs, plus `key=PLACEHOLDER` reserved slots for future container
versions (limits: 64 KiB, 32 entries). After pair selection, `MainActivity`
submits every real entry in table order. The controller probes each candidate
against the first index-referenced record with `LegacyFileContainerImporter.probeKey`
(one decode, never consumes) before the full import, consumes the matching key,
clears the others, and offers the masked manual-entry dialog when no entry unlocks
the pair. Manually entered key material remains runtime-only.

Consequence, accepted with the decision: the container's AES layer is obfuscation,
not a gate — anyone holding a distributed blob and the public table can decode it.
The only remaining secret is that the container files themselves are not in the
repository. This is recorded as an explicit owner decision, not an agent choice.

The opt-in `privateLegacy` build keeps its separate application ID, launcher-label
override, disabled public updater, and its external asset-directory override
(`kantaPrivateLegacyAssets`), which Gradle still rejects in CI; the default private
build no longer requires the override and imports from the same bundled table as
the public build. Adding a key for a future container version is a table edit plus
rebuild, not a new provisioning pipeline. Other imports and iOS are unchanged. The
attached pair resolved 47,998 records in a read-only JVM probe: 47,997 MIDI
signatures and one unsupported signature. This does not prove title/audio identity,
device import or playback. D2/D4 remain open.

`LegacyImportKey` owns defensive copies and supports idempotent clearing. The
controller owns every candidate even for busy/invalid requests and executor
rejection; the worker clears the unused candidates and the synchronous paired
importer consumes the chosen one with try-with-resources, including mapping
failures and success. The manual entry dialog is masked, excluded from saved state
and autofill, requests no personalized keyboard learning or extract UI, and uses a
secure window. Dismissal, cancel and backgrounding clear its fields. The app does
not write manually entered keys to settings, logs, intents or saved instance state.
Byte/field clearing is best effort: Java, cryptographic providers and keyboards can
retain internal copies.

The synthetic importer suite supplies unrelated fixture material and tests
valid/wrong keys, strict hex/length validation, defensive copying, idempotent
clearing, closed-key reuse, cleanup after failed input validation, and probe
non-consumption on a synthetic pair. `LegacyKeyTableRegressionTests` pins the table
grammar: field shape, both hex cases, placeholder semantics, missing/duplicate/
unknown fields, label length, the 32-entry limit and the 64 KiB limit. Python source
contracts assert the bundled table (real entries plus at least one placeholder
slot), controller candidate ownership, the activity fallback to the manual dialog,
and that the committed key appears in no test source. These source checks do not
execute Android. Direct JDK 17 regression checks ran in the ARM64 sandbox. Gradle
APK packaging, Android lint and emulator/device UI acceptance still need the
pinned Android toolchain.

## Local Android B1/B2/D5/D8 boundaries

See [local candidate scope](ANDROID_LOCAL_B1_B2_D5_D8.md). B1 must consume only a
copy of existing opt-in dry microphone PCM on the analysis worker, without a
second capture or output owner. B2 changes lyric presentation and persisted font
choice, not playback or lyric timing. D5 retains platform `MediaPlayer` background
adapters per the [owner decision](D5-video-backend.md); the Media3 plan is
superseded. D8 removes unsupported per-part controls and their listener contract,
while preserving controller-owned key/tempo and master-volume behavior.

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

Fixed verify-website.py entry-point guard and link/sitemap/CSP validation for blog routes. No architecture changes.

## CI fix (2026-11-12)

Fixed trusted_main check in Android validation workflow by updating tracking branch before ancestor check.

## Lyric-font persisted permission lint repair

The lyric-font SAF result remains owned by `MainActivity`: validate the returned read bit, persist only the explicit read permission constant, then store the content root and open font selection. No write grant is requested or persisted by this result handler.

## Android CI remote-main trust check

The ancestor check fetches `refs/heads/main` explicitly into `refs/remotes/origin/main` and checks the selected commit against that remote-tracking ref. It does not force-update a checked-out local branch. Non-main history remains ineligible for release signing; existing release and runtime gates remain blocking.

The first repair run (43237289035) passed build/lint but exposed malformed-font acceptance in the emulator: `Typeface.createFromFile` silently returned a default face. Font loading now uses API-26 `Typeface.Builder(File).build()`, which returns null for decode failure, preserving the existing malformed-font fallback assertion and selection-clearing behavior. Hosted revalidation is required.

## Android Home, playback spacing and stage queue hint — historical candidate notes

Home projects a bounded three-row preview from `SessionController.queue.snapshot()`;
its weighted, minimum-content-height panel sits above the inline keypad in the existing
fill-viewport ScrollView. Queue actions route to the existing Queue destination. Home
retains its view tree across ordinary session publications so queue updates do not
replace an in-progress search entry or its focus. Search instructions are a hint, not
editable query content. Now Playing adds responsive separation between controls, without
changing transport intents. A shared Up next strip projects the same FIFO on stage and
hides for an empty queue; it is not a second queue or playback owner. The persistent
primary stage, explicit fullscreen and external-display ownership remain unchanged.
Runtime geometry, font scaling and ticker lifecycle still require Android acceptance.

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
<!-- keypad-sounds+interlude: 2026-11-14 -->

**Publisher tag-race fix (2026-11-18):** `platform-download-publishing.yml` now passes
`--target ${SOURCE_SHA}` to `gh release create`. Without it, the tag defaults to the
runner's checkout head, which can be a descendant of the claimed source SHA when main
advances between build and publish — making the tag object disagree with its
`-preview-<sha>` suffix and tripping the release-notes guard.



## Android legacy MKMD decoder failure contract (2026-11-16)

The encrypted MKMD envelope is size-checked before raw-DEFLATE expansion. During
expansion, `MkmdDecoder` now treats exhausted input as truncation, preset-dictionary
requests as unsupported, and any other zero-output/no-progress result as malformed.
`Inflater.end()` is guaranteed through `finally`, so invalid input and decoded-size
cap failures release native zlib state. Valid MIDI/WAVE/MP3 payload classification and
the existing decoded-output ceiling are unchanged.

## Private Songbook CSV trust boundary (2026-11-16)

Authenticated Songbook plaintext is still untrusted catalog data. Browser CSV export
must serialize parsed fields rather than return the decrypted source string, quote all
cells, double embedded quotes and neutralize spreadsheet formula sigils after leading
whitespace/control characters. The four exported columns are all untrusted. The
browser's AES-GCM envelope, domain-separated SHA-256 key derivation and decrypt
routine remain byte-identical to the archived reader reference; parser/export changes
are covered separately by the website regression suite.

### Search-results dock overlaps Stage (2026-11-24)
- The search-results panel (`kanta.stage.search-results`) is docked as a persistent overlay on the Stage, so it intentionally overlaps rather than sits below it. `RuntimeChecks.assertPersistentStage` therefore exempts this panel from the below-the-Stage geometry invariant.
## Private Songbook interaction ownership (2026-11-16)

The private browser Songbook has one state owner: `songbook.js`. It controls unlock
success/failure, locking and plaintext cleanup, filtering, page indexes, keyboard
navigation, print and CSV export. `songbook-fx.js` is decorative-only; duplicate
click/keyboard handlers or list DOM swaps there can reveal the reader before AES-GCM
decryption succeeds and can desynchronize page contents from page numbers. The core
script toggles `.physical-book.next` / `.prev`; `songbook.css` owns the corresponding
flip-sheet animation. `theme.css` must not hide the flip sheet.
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

## Website: 16-bit SF2 sample memory note (2026-11-30)

The Android download page, the guide’s SoundFonts section and the feature comparison state that SF2 samples now stay in native 16-bit form (about half the sample memory of the previous float path, byte-exact audio). The wording is capability, not a per-bank guarantee: memory still depends on the bank’s sample data and available RAM, and bank acceptance is unchanged.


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


## 2026-12-02 — Alternating lyric slots and direct dock destinations (local candidate)

`LyricWordAnimation.pingPong` assigns even cues to the top lyric slot and odd cues to the bottom in both `LyricStage` and the embedded `StageView`. The inactive slot holds the finished cue until the next cue is near (80% of the active interval or 2 seconds before the next start); it then preloads the next cue, leaving both row positions unchanged across the handoff. The interlude retains its separate single-message rendering. `StageLyricLayout` supports a wipe independently on either slot. The score card hides the standby presence until dismissal; Interlude image/video controls appear beside the message, ahead of the longer styling options.

`MainActivity`'s persistent bottom dock now routes Stage, Imports, K-Book (`PDF_SONGBOOKS`), Up Next (`Queue`), and Menu; the Menu's PDF and queue rows were removed. Dock navigation clears the current history and remembers the Menu route when leaving it. The PDF reader and queue retain their existing content/state owners and direct Stage shortcuts; no duplicate dock or playback owner was introduced. Source contracts and host tests passed locally; emulator/physical-device layout and interactions still need acceptance.

## 2026-12-02 — Stage Practice, visible overlays, and keypad/transport clarity (local candidate)

`MainActivity.makeStageControls` adds the labelled Practice row—Pitch Practice, Voice Coach, and Pitch Settings—directly below the microphone, monitor, and scoring toggles so the expanded embedded panel shows it without scrolling. The first two keep `lowerUtilityAccessory` on Home while `showsPrimaryStage()` now treats those two practice accessories as primary-stage layouts, so the stage remains visible above the existing interactive overlay; the panel gains a `kanta.practice.close` control. `stopPractice()` dismisses the matching overlay before navigation, page changes, fullscreen/PiP transitions, rotation, background transitions, or destruction, while Pitch Settings remains a dialog. The duplicate Practice buttons on the Voice page were removed and replaced with a pointer to the Stage surface.

The numeric keypad now treats Space as a proportional action rather than a dominant center key and slightly enlarges digit labels. The fullscreen Key/Tempo readout balances its leading close control with a trailing spacer to center the text. Home transport buttons carry distinct play/pause, reserve, next, and stop symbols with palette-specific outlines and press/focus state, while preserving their text labels and content descriptions. Interlude image/video controls are now in an explicit “Image & video” section above the music lists; quick-message “+ Add” pairs with the third built-in. Local source, host, compile, APK, and lint gates passed; phone and emulator interaction acceptance remain pending. The practice acceptance verifies the panel the same way `openStageQueueShortcut` does (present, visible, clickable, scroll at top) because the inline embedded panel reports an empty global-visible rect in the CI emulator even when its rows are mounted and shown.

## 2026-12-03 — Defensive Stage layout mutation

`MainActivity.pinStageForControls` mutates Stage weight only when `stagePane` is currently a direct `LinearLayout` child with `LinearLayout.LayoutParams`. This keeps the presentation mutation safe across window rebuilds and does not affect controller, media, or microphone ownership.

## 2026-12-03 — Practice lane geometry

The presentation-only practice host is a bottom-gravity child of `stageLayers`; `StagePresenterImpl` continues filling the same layer. Runtime geometry checks use this shared-parent model and do not infer a second Stage or audio owner.


## 2026-12-21 — Website design-lint pass

The website cleared its in-scope design-lint findings (ux-skill linter, score
47 → 92): keyboard focus visibility, reduced-motion guards, `noopener`
outbound links, `100dvh` fallbacks, transform/opacity-only motion, named
transitions, single-elevation surfaces, sentence-case display headings,
inline SVG icons (no emoji), explicit button types, and inline styles moved
into token classes. Motion is now compositor-only (transform/alpha) and hidden
states use `visibility` alongside `opacity`.

Two contracts cap the remaining findings (left at baseline, by design):
- The songbook reader is frozen — `verify-website.py` asserts
  `apps/web/songbook.css` is byte-identical to
  `docs/evidence/website/2026-10-15/songbook.css` and that the `decrypt`
  function in `songbook.js` is unchanged (3 findings untouched).
- `check-documentation-sync.py` requires cross-platform privacy doc updates
  for *any* change to a path containing "privacy". `apps/web/privacy.html`
  and the blog article `blog/karaoke-songbook-export-sharing-privacy.html`
  are such paths; their findings are cosmetic (decorative brand glyph;
  theme-toggle icons/sizing) with no privacy-policy content change, so
  updating the 3 platform privacy docs for them would be dishonest. Both
  stay at baseline (15 findings).

## 2026-12-24 — Fullscreen chevron panel layout restoration

The fullscreen chevron panel construction in MainActivity.fullscreen() was updated from a minimal Keypad + StageControlsPanel layout to a full replica of the Home landscape utility pane. It now compositions:
1. A search row containing an EditText (synced with homeEntry), a KantaTheme background, and a search-mode toggle.
2. A transport row with the four primary action buttons.
3. An InlineKeyboard (Kotlin) providing the colorful number pad and KEY/TEM adjustment controls.
4. The StageControlsPanel (Party Pads + Sliders) at the bottom.
The panel background is now a solid navy KantaTheme.backgroundDrawable(0xDB101B2D, ...) to ensure legibility over the stage video. Input events (onText, onBackspace, onSubmit) now wire directly to MainActivity's homeEntry management and submitHomeEntry call, and the lauch-controls toggle now invokes setAudioControlsOpen.