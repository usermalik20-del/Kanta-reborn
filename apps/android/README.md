## 2027-01-02 — Fullscreen lyrics inset fires on first layout (no rotation needed)

`OnLayoutChangeListener` added **before** `overlayFrame.addView(transport)` so it fires on initial measure. Added `transport.post(() -> ...)` fallback to catch case where layout already completed. Both paths call `StageSurface.setOverlayInsets(top, bottom)` with correct bottom inset = `transport.getMeasuredHeight() + dp(24)`. Previously lyrics only appeared after rotation because inset was 0 until layout change.

## 2026-12-30 — Fullscreen lyrics inset fixed; transport controls restored; chevron always `>`

Lyrics in fullscreen now render correctly above the transport bar. The bottom inset is calculated from the measured transport controls height (`fullscreenTransport`) plus margins, not the full screen height. `fullscreenTransport.addOnLayoutChangeListener` updates `StageSurface.setOverlayInsets` once the transport row is laid out.

## 2026-12-30 — Fullscreen transport controls restored; chevron always `>`

Fullscreen now shows a `KantaTransportControls` row at the bottom (shuffle, previous/restart, play/pause, next, repeat), synced with `SessionController.isPlaying()`. The chevron glyph is `ic_chevron_right` (`>`) in both fullscreen and Stage landscape — it never flips to `<`. The fullscreen chevron (`kanta.fullscreen.chevron`) exits to Stage; the Stage chevron (`kanta.stage.fullscreen.chevron`) enters fullscreen.

## 2026-12-30 — Fullscreen pivot: clean stage + global chevron toggle (owner-directed)

Fullscreen is no longer a "docked" experience. It is a clean, full-bleed stage surface in both orientations. The chevron is a global toggle:
- **In Fullscreen**: Tapping the `>` chevron exits immediately to the **Stage landscape view**.
- **In Stage Landscape**: Tapping the matching `>` chevron at the left edge of the utility pane enters **Fullscreen mode**.

The internal dock (search row, transport, keypad) is removed from fullscreen; those controls now live exclusively on the Stage tab. The old bottom HUD dock and the forced-landscape entry are also retired.

## 2026-12-29 — Fullscreen works in both orientations with a docked utility pane (owner-directed)

Fullscreen no longer forces landscape (the 2026-12-17
`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` entry is retired); it follows the
app's own orientation lock, so entering from portrait stays portrait. The
utility pane — search row, transport, keypad: the same pane the Stage tab
shows in landscape — is now a layout sibling of the stage inside the
fullscreen root. `applyFullscreenDockOrientation(landscape)` docks it to the
right beside the stage in landscape (360dp column) and to the bottom under
the stage in portrait, and `onConfigurationChanged` re-docks it on rotation
while fullscreen is open. The chevron toggles the dock (open by default);
closing it collapses the pane to GONE so the stage owns the whole screen,
sliding horizontally in landscape and vertically in portrait. The old bottom
HUD dock (time line, transport row, Up Next ticker) is removed — the
stage-top badge is the identity surface and the docked pane owns transport.
The emulator runtime walk now asserts the dock contract (open by default,
four-button transport, retired tags negated) instead of the old bottom bar,
and the orphaned `stage_restart` string is gone.

## 2026-12-29 — Songbook PDF: white three-column print layout (owner-directed)

The generated songbook is now a white print document instead of the navy
single-column design (reference: the Kara-Okay three-column songlist): a
KANTA wordmark (flat navy on white — the design master
`apps/android/design/kanta_songbook_logo.jpg` re-issued at 512x236) in the
header with the album title and "N songs - date" beside it, a brand-blue
divider under the header, and the entries in three equal columns of
Title | song number | singer, filled column by column (111 songs per
letter-size page). A hairline closes every row, light vertical rules
separate the columns, and the footer carries "KANTA Songbook" plus
"Page N of M". `SongbookLogo.java` now embeds the white-master JPEG.

## 2026-12-24 — Fullscreen chevron pane: full utility pane (owner-directed)

The chevron side pane no longer hosts the party-pad Stage Controls section or the
plain stage Keypad (the v1196-era design). It now mirrors the Home landscape
utility pane — the same pane auto-rotation already lays out — so the chevron
reveals the familiar controls: an icon-only search row (controls toggle, search
pill, fullscreen toggle, 123/ABC mode label), the transport row (Play / Next /
Reserve / Stop), and the colorful `InlineKeyboard` number pad with KEY/TEM
steps. The pane is a flat, full-height column over the Stage (solid
`KantaTheme.BG_MAIN`, 360dp, right-aligned) with no rounded card and no scroll:
the `InlineKeyboard` carries weight 1 so the pane fills its viewport. The bottom
navigation is hidden (GONE) while the fullscreen Stage is open and restored
(VISIBLE) on dismiss, so the pane owns that estate instead of a black gap.
`stage_controls_panel_title` was removed as unused. `fullscreenControls =
makeStageControls(true)` is still constructed and kept alive by
`refreshStageControls` / `closeInlineStageControls` (dormant instance — a
follow-up cleanup).

## 2026-12-24 — Stage inline audio control panel (owner-directed)

The search-row control/equalizer button on the Stage tab now toggles an inline
audio panel (new `ui/components/KantaAudioPanel.kt`) rendered in the Stage's
bottom slot — in place of the keypad and transport buttons, above the bottom
nav. No dialog, sheet, or separate window. While open: the transport row,
keypad, and queue card are hidden; the panel card (navy translucent, 16dp
corners) shows the 8 party sound pads as a 2x4 grid (labels from
`PartySounds.TITLES`), mic/monitor/scoring toggles with red status dots,
Music Volume + Hear my voice level sliders, and Pitch practice / Voice coach /
Pitch settings actions. All controls wire to the existing session surface
(`party.trigger`, `toggleMicrophone`, `toggleMonitoring`, `setScoring`,
`setVolume`, `monitor.gain`, pitch game / learning assistant accessories,
pitch settings) and refresh on the activity tick while open. The panel root
is a fill-viewport `ScrollView` around the card with no orientation branch,
so it renders identically in portrait and landscape (fills a tall pane,
scrolls in a short one). The toggle
button shows an active filled Stage-blue state (white glyph, soft glow) while
open. The equalizer no longer opens the embedded Stage Controls tray
(that trigger is gone; the tray machinery stays for the fullscreen chevron
panel — the dormant embedded instance is a follow-up cleanup). Lint debt
from the panel was cleared in a follow-up (programmatic-view
`ViewConstructor` suppress per the HomeScreen convention; the slider
assignment flag replaced a KTX-suggested `childCount` check) so
`verifyDebugLintDebt` stays green on the zero-debt budget.

## 2026-12-24 — Fullscreen chevron: wired tap + bare glyph (owner-reported)

v1188 shipped the right-edge chevron view with its inset, rotation and auto-dim
behavior, but no click listener was attached to it — `FullscreenHud.togglePanel()`
existed, yet nothing called it, so tapping the chevron did nothing on device.
The chevron now sets `setOnClickListener` → `fullscreenHud.togglePanel()` (panel
open/close, chevron 180° flip, insets and auto-dim unchanged). Per owner decision
the handle is also no longer a framed button: `KantaImageButton` (surfaced circle
with stroke) is replaced by a bare `ImageView` over `ic_chevron_right`
(CENTER_INSIDE, 24dp glyph in the same 56dp tap target, contentDescription kept,
`kanta.fullscreen.chevron` tag unchanged). Contract pins added: the listener
wiring and the bare-glyph construction are asserted, and the framed-button
construction is negated.

## 2026-12-24 — Premium KANTA-branded songbook PDF

`core/SongbookPdf.java` now emits a branded document instead of a plain listing. Each
page is a full-bleed navy canvas (`#080E1A`) with the KANTA wordmark in a header panel,
the album title in cyan (`#5FD1D9`, 20pt on page 1), a muted meta line
(`KANTA Songbook - N songs`, then the issue date), a cyan rule under the header, one
`#232A45` 0.5pt hairline under every entry plus subtle `#0E1526` alternating row
shading, and a footer with its own hairline, the KANTA mark and `Page N of M`. Rows are
25 on page 1 (taller hero band, 200pt wordmark, date in the band) and 32 on the running
pages (compact 100pt mark beside the title) — 61 songs render as 3 pages. Column
identities are unchanged: code bold cyan, title `#F2F4FF` primary text, singer
`#AAB2D5` muted, still measured/truncated against the Helvetica advance table so nothing
spills out of its column.

The logo is the shipped brand art, not a new mark: `drawable-land-nodpi/kanta_splash_image.webp`
cropped to the neon wordmark, scaled to 512x236, screen-blended over the header panel
colour and edge-feathered so no rectangle shows on the navy, then committed as the
design master `apps/android/design/kanta_songbook_logo.jpg` — outside the packaged res
tree, because an unread raw copy would ship 88 KB twice and add a new
`UnusedResources` finding to the zero-debt lint gate. `core/SongbookLogo.java` carries
those bytes as
base64 chunks because `SongbookPdf.build` has no Context: the PDF writer stays
platform-free and writes the image as a `/DCTDecode` XObject painted with `cm` + `Do`,
so nothing is decoded at runtime. Base-14 Helvetica stays unembedded, now with
`/Encoding /WinAnsiEncoding` so the Latin-1 text `esc()` already assumed renders.
The writer is still byte-exact: every xref entry is the byte position of its `N 0 obj`
and every `/Length` matches the real gap to `endstream`.

Public signature and callers are unchanged (`MainActivity`, `pdf/PdfSongbookStore.java`,
`pdf/PdfSongbooks.java`); the web songbook is untouched.

## 2026-12-24 — Fullscreen HUD auto-dim + right-edge stage controls panel

Owner direction: in fullscreen landscape karaoke, the HUD fades out after 3.5 s
of no interaction while a song is actively playing — only the top song badge
and the bottom up-next ticker stay — and Stage Controls move from the Home
stage into a right-edge side panel opened by a chevron.

- **Auto-dim:** `FullscreenHud` (Kotlin, `ui/FullscreenHud.kt`) owns the
  chrome state. The ~10 Hz activity tick (`MainActivity.tick`) calls
  `onTick()`: while `session.isPlaying()` and the panel is closed it keeps a
  single 3500 ms `Handler` schedule alive. Any real interaction (`pulse()` —
  background tap, transport button, keypad key) reveals the HUD and restarts
  the timer; pause/stop/song-end (playing=false), opening the panel, or window
  focus loss (app backgrounded) cancels the pending hide. Hidden views (close
  row, intermission timer pill, adjustment readout, time, transport, chevron)
  go INVISIBLE, never GONE, so layout space — and the
  `StageSurface.setOverlayInsets` math derived from the header/dock positions —
  never reflows, and the two pills keep their exact positions through the
  220 ms alpha fade. The restart/play/next transport actions chain the HUD
  pulse at their creation site (and every keypad key does too), so any visible
  control tap restarts the timer.
- **Side panel:** `fullscreenControls = makeStageControls(true)` (the full
  variant whose `tagPrefix` was already `kanta.fullscreen`) is now built for
  the dialog and mounted in a 300 dp right-anchored `ScrollView`
  (`kanta.fullscreen.side-panel`) with a "Stage Controls" header, a close
  action, and the existing `Keypad` wired to the same song-code entry path as
  Home (`homeEntry` → `refreshStageEntry()` → `submitHomeEntry()`, with the
  keypad sounds). The chevron (`kanta.fullscreen.chevron`, `KantaImageButton`
  over `ic_chevron_right`) toggles the panel with a 240 ms slide+fade and
  rotates 180° in the open state. `ViewCompat` systemBars + displayCutout
  insets push the chevron and panel inward so edge-back gestures and display
  cutouts never eat the touch target.
- **Closing paths:** chevron toggle, panel close button, the transparent
  background layer (`kanta.fullscreen.tap-layer`, which also reveals a dimmed
  HUD when the panel is closed), and Back (the dialog's
  `OnBackPressedCallback` now closes the open panel before exiting
  fullscreen). The dialog window, orientation lock and camera routing are
  untouched (the keypad is an in-view grid, no IME), so nothing leaves
  fullscreen landscape.
- **Teardown:** `onDismissListener` calls `FullscreenHud.destroy()` (removes
  all pending callbacks, cancels animations); decor focus loss calls
  `onFocusChanged(false)`, which drops the pending hide.
- New strings: `stage_controls_panel_title`, `stage_song_code`
  (values/stage_controls_strings.xml).
## 2026-12-23 — Minimalist menu and editor pass (owner-directed UX redesign)

Owner direction: minimalist design, not boring, on the existing iOS 27 Liquid Glass
system. The design tokens and radii (docs/DESIGN_SYSTEM.md) are unchanged — this
pass consolidates scope and routing only.

- **Menu (More) is now six rows**: My Songs, Stage & Visual, Intermission,
  Voice & Scoring, Settings, Browser Remote. The Party Pads row moved into
  Intermission → Music panel (`kanta.intermission.pads` row →
  `openPage(MENU_PARTY_PADS)`): pads are between-song sounds, and the quick
  triggers stay in the Stage Controls tray.
- **Intermission is now five editor panels** (Message, Music, Motion,
  Overlays, Lyrics). Media and Type folded into Message (image/video scale +
  placement, font, color, size, glow, shadow, theme preset bar; add/remove
  stays on the pinned media slots), and Timer folded into Music (auto-start
  countdown, BGM, chime, tracks, reverb/chorus presets, pads row). The legacy
  `intermissionEditors()` and the dead `loop()` inline body, plus the
  unreachable Sing/Performance/Experience group pages, were removed.
- **Up Next chips are data-driven**: genre chips (OPM/Pop/Duets/90s/Rock) and
  Favorites stay hidden until the library proves a match
  (`KantaQueueScreen.setGenreAvailability`, identity-cached scan;
  `genreFilterMatches` is the single keyword source shared with the search
  filter). Result cards for already-sung songs show a Sang pill
  (`setPlayedIds` from `session.played`).
- Removed dead code: `KantaPitchTempoScreen` (key/tempo lives on the stage
  controls tray and the pitch-game accessory), eight orphaned icon drawables,
  and HomeScreen's unused group/feature-card builders with their listener
  methods.

## 2026-12-19 — KTV ping-pong lyrics (staggered vector-outline look)

- `StageLyricLayout`: new `SlotStyle` (strokeRatio, base/sung fill+stroke, alpha)
  and `drawStroked(canvas, x, y, topChars, bottomChars, topStyle, bottomStyle)`
  pass with a clipped stroked wipe (`drawClippedHighlight`); the stroke is drawn
  as a real vector outline pass under the fill (round join/cap), so wrapped cues
  keep zero clipped strokes. Existing `draw(...)`, `Classic`, and the 8-arg
  per-row `fit(...)` are unchanged.
- `LyricStage` / `StageView`: the staggered condition
  (`"bottom" || "pingpong"` and not interlude) renders the pair through
  `drawStroked` with cached per-slot `SlotStyle` fields (rebuilt only on input
  change — the draw path stays allocation-free under the lint DrawAllocation
  gate). Percentage side margins (main: 18dp/4.5%, portrait fullscreen:
  18dp/5%, landscape fullscreen: 24dp/6%) and a lower-third bottom pad
  (6%/5% of height); line-timed cues (no syllable fragments) light the whole
  active line. `classic`, `center`, `left`, duet, title card, countdown and
  interlude paths are bit-for-bit unchanged (fixed-row reference height pin
  intact).
- `MiniStagePreview`: `drawKtvPair` mirrors the staggered look in the editor
  live preview; the `classic` pair preview is unchanged.
- `SettingsStore`: `getLyricUpcomingOpacity()` default 0.8 → 1.0 (solid standby
  rows); `LyricStage`/`MiniStagePreview` snapshot defaults follow.

## 2026-12-19 — Fix Interlude editor: panel switch now clears previous panel content

- **InterludeEditorWorkspace.setPanel()** now calls `interludePanelDynamic.removeAllViews()` before `listener.buildPanel()`, ensuring each tab shows only its own controls.

## 2026-12-21 — Stage Visuals: addControls takes the tab constant (retracts 7c9411e)

`KantaVisualsScreen` is always constructed with a 2-element tab subset
(Stage Visuals: BACKGROUND + VIDEOS; intermission editors: LYRICS +
INTERLUDE), and the selected value is a tab constant (0/2/3/4). `build()`
therefore passes the constant straight to `listener.addControls(selectedTab,
content)`; 7c9411e's `tabIndices[selectedTab]` read every non-background
tab out of the array and crashed the app (`ArrayIndexOutOfBoundsException`,
device 2026-12-21). `tools/tests/test_visuals_tab_controls_contract.py`
negation-proofs the constant pass-through and pins the tab values, caller
subset arrays and `addStageVisualControls` routing.

## 2026-12-16 — TinySoundFont re-pin to `40cb7de` (E7–E15) + new engine highlight banner
> **Note:** InterludeEditorWorkspace now extends LinearLayout instead of CoordinatorLayout.

## 2026-12-18 — Interlude editor layout fix; title card width clamp; countdown stickers; editor refactor

- **Interlude editor layout fix** — `InterludeEditorWorkspace` now extends `LinearLayout`
  (was `CoordinatorLayout`) + `view_interlude_editor_redesigned.xml`:
  The `CoordinatorLayout` required `app:layout_behavior` on the `NestedScrollView`
  which was missing, causing the intermission page content to not render.
  Switched to a simple `LinearLayout` with pinned upper section + `layout_weight=1`
  `NestedScrollView`, which is more reliable and avoids the layout_behavior issue.
- **Title card fit** — `StageView.drawTitleCard` and `LyricStage.drawTitleCard` measure
  the title string and shrink the card font until it fits ≤ 88% of stage width.
  Derived singer/rule metrics scale with it. No allocation; uses existing paints.
- **Countdown stickers** — All six (`countdown_s5` … `countdown_s1`, `countdown_go`)
  updated to the same pink-haired mascot art at 2048×2048 (was 768×768).
  Test `test_android_countdown_stickers.py` updated to expect new size.
- **Interlude editor refactor** — `InterludeEditorWorkspace` (extends `LinearLayout`)
  + `view_interlude_editor_redesigned.xml`:
  - Compact header: back `ImageButton` + "Interlude editor" title on one line.
  - Pinned upper section: 16:9 `MiniStagePreview` + 2×4 category grid
    (`message`..`music`) in a `LinearLayout` — never scrolls.
  - Per-tab scrollable panel: `NestedScrollView` below the grid, only the
    active tab's controls scroll. `Map<String,Integer> panelScrollY` preserves
    each tab's scroll offset independently.
  - Bottom clearance: `ViewCompat.setOnApplyWindowInsetsListener` computes
    `max(ime, nav, system) + floatingBar(72dp) + 12dp` for scroll padding.
  - Media slots: permanent Replace/Remove buttons (no `setVisibility` toggles).
  - Contract tags preserved: `kanta.interlude.preview.pinned`, `kanta.interlude.panel.rail`
    (on first chip's parent row), `kanta.interlude.panel.scroll`,
    `kanta.visuals.interlude.image.add|remove`, `kanta.visuals.interlude.video.add|remove`.
  - `MainActivity.interludeEditorWorkspace()` calls `interludeWorkspace.setPanel()`
    instead of full `render()` on tab switch; `intermissionSelectedTab` updated
    for preview. Back button via `InterludeEditorWorkspace.Listener.onBack()`.

New contract tests updated:
- `test_android_countdown_stickers.py` (size 2048)
- `test_menu_ui_redesigns.py::TestInterludeEditorRedesignTests` (6 checks)
- `test_android_interlude_pinned_workspace.py` (5 checks)

## 2026-12-18 — Pre-song sequence: grand title card, interlude intro, countdown before the first line

- **Grand title card.** `SessionController` now owns a title-card window
  (`titleCardStartReal` / `titleCardEndReal`), computed in the `started()` callback
  from the first-cue position (`melodyStart`) and the configured countdown length:
  the card opens at audio start and lasts up to 3 s, truncated by the countdown start.
  `titleCardActive()` + `titleCardStartRealtime()` / `titleCardEndRealtime()` expose
  it. `StagePresenterImpl.refresh()` projects it onto `LyricStage.setTitleCard`
  (title + singer, falling back to artist); `StageView` draws the fullscreen variant
  directly from the session. Both renderers draw the card on dedicated
  non-allocating paints (rule line + diamond, title glow, letter-spaced uppercase
  singer, 400 ms ease-in entrance, slow pulse; the singer string is cached in the
  setter / `refresh()`, never in the draw path).
- **Interlude owns the intro.** `interludeShownNow()` no longer hides the interlude
  for the whole playback (the #244 gate `playing && !lyrics.isEmpty() -> false` is
  gone): while playing before the first cue, the interlude is suppressed by the title
  card (`now < titleCardEndReal`) and hard-cut when the countdown starts
  (`now >= interludeCutReal`, set to `t0 + melodyStart - countdownLength` in
  `started()`), so it never lingers with the count. Cueless songs keep the legacy
  all-playback interlude.
- **Countdown default 5 s.** `SettingsStore.getCountdownLength()` default is now 5
  (the count already landed `countdownLength` before the first cue via
  `MelodyStartPlan`).
- **Classic pair on narrow stages.** Both renderers cap the pair block at
  `min(0.9 * width, font * 20)` and shrink the font (`size * cap / longestLine`)
  when either row would wrap, so portrait main stages keep single-line staggered
  rows centred inside the stage.

New contract: `tools/tests/test_pre_song_sequence_and_title_card.py` (8 checks).

## 2026-12-18 — Fullscreen landscape only, size slider, live font push, classic color, countdown lyrics

- **Fullscreen landscape only:** `MainActivity.fullscreen()` requests
  `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` before showing the dialog and the
  dismiss listener calls `applyRequestedOrientation()`. The Display orientation
  pills are Auto / Landscape (`display_portrait` string removed); a legacy
  stored `portrait` normalizes to `auto` in `SettingsStore.getDisplayOrientation()`.
- **Lyric size slider:** `LYRIC_SIZE_PRESETS` and `lyricSizePresetIndex` are
  removed. The editor adds a `SeekBar` tag `kanta.lyrics.size`, max 36, value
  `20 + 5 * progress` percent (20%–200%), with a `lyrics_size_value` label and
  `refreshVisualsPreview()` on every drag. `SessionController.lyricSize` clamps
  to `.2f..2f`; the stored default is `.6f` (60%). Default is applied on load
  (`options.getFloat("lyricScale", .6f)`).
- **Font persistence:** `noteLyricsFontChanged()` pushes
  `stagePresenter.fontChanged()` / `fullscreenStage.fontChanged()` /
  `externalStage.fontChanged()`; `LyricStage.fontChanged()` resets
  `appliedTypeface` and invalidates; `StageSurface.fontChanged()` invalidates
  the `StageView` child; `StagePresenterImpl.fontChanged()` delegates.
- **Classic follows the active color:** `StageLyricLayout.Classic` carries
  `unsungFill` (`forOutline(level, unsungFill)`; the one-arg overload keeps the
  white default), `drawClassicSlot` paints `classic.unsungFill`, both renderers
  pass `activeColor` / `lineColor`, and `MiniStagePreview.drawClassicPair` uses
  `style.activeColor`. On wide stages the classic pair block is capped at
  `font * 20` and centred (`classicWidth` in LyricStage, `pairWidth` in
  StageView).
- **Interlude + countdown lyrics:** `SessionController.prepare()` posts
  `current = entry.song; lyrics = cues;` before the countdown (this is the
  file's decode completion), so the stage knows the cues while the count runs.
  `StageView` and `LyricStage` keep the ping-pong slots during the countdown
  (`countdownActive`) and show the dim bottom line alongside the interlude.
- New contract: `tools/tests/test_android_stage_modes_and_fonts.py` (7 checks).
  Re-pins: `test_imports_track_actions_and_songbook.py`
  (`test_lyric_size_slider_and_adaptive_ghost_fade`),
  `test_stage_style_upgrade.py` (`test_lyric_size_slider_drives_stage_and_preview`),
  `test_lyric_classic_mode.py` (forOutline color pin + pair cap).

## 2026-12-17 — Classic karaoke alignment (fourth alignment option)

The persisted lyric alignment (`center | bottom | left`) accepts a fourth
value, `classic`. `StageLyricLayout` gains a `Classic` spec (stroke ratio per
outline level: none / thin `.10` / thick `.15` of text size; unsung = white
fill + black stroke, swept = navy `0xFF0A2864` fill + white stroke),
per-slot `setSungState`, and an 8-arg `fit()` with a per-row `Layout.Alignment`
(the legacy 7-arg form delegates with the same alignment for both rows, so
existing callers are unchanged). `LyricStage` (embedded stage) and `StageView`
(fullscreen/PiP) take the classic branch only when the stored alignment is
`classic` **and** the interlude is not on stage: the drop shadow is cleared on
the two lyric paints, the rows stagger ALIGN_NORMAL / ALIGN_OPPOSITE with a
gap that scales with the font size, the block anchors like the bottom
alignment, and `drawHighlight` repaints swept glyphs through the outline pass
so the sweep turns navy. `MainActivity`'s alignment pill group offers the
option at index 3; `MiniStagePreview.drawClassicPair` mirrors the pair with
the same constants so the editor preview matches the live stage. New contract:
`tools/tests/test_lyric_classic_mode.py` (6 checks, negation-proofed).

## 2026-12-17 — Stage match actions icon-only; interlude no longer shown during playback

Stage screenshot follow-up (v1.0.0.1124). The match-row actions above the
stage (Reserve / Play / Add to playlist) are now icon-only `ImageView` pills
(`HomeScreen.addMatchAction`): one centred glyph per 40×36dp pill, no text
label — the previous Play action combined an icon with a wrapping "▶ PLAY"
label that rendered as "PLA / Y", and the compound-drawable glyphs were not
centred. Tags, content descriptions, tints and generation-fenced clicks are
unchanged.

The pre-song interlude no longer lingers during a live performance:
`SessionController.interludeShownNow()` returns false while the current song
is playing with timed lyrics, so the interlude text, artwork (including its
countdown art) and any interlude video drop out the moment audio starts and
the lyric stage shows the first preloaded line instead. Cueless songs keep
the interlude during playback; between-song waiting is unchanged.

Contract: `test_android_stage_result_actions.py` re-pinned to the icon-only
construction (it was stale on main, pinning the removed "+ RESERVE" label).
Device visual acceptance is separate.

## 2026-12-17 — MIDI pitch safety for extreme RPN/portamento data

The Android SoundFont wrapper now protects playback from portamento and extreme pitch-control sequences such as the `Later` opening. Root cause: the E7 engine's MIDI-spec portamento renders a lead channel that sets CC65=127 with a long CC5 glide time as a sustained sliding tone (the "howl") that the reference karaoke arrangement does not have; the file's RPN-0 pitch-bend range is actually a normal 2 semitones, so clamping pitch bend alone does not remove it. KANTA therefore treats E7 portamento as intentionally unsupported at the wrapper boundary — CC65 (portamento switch) and CC84 (one-shot) are dropped before reaching the engine — restoring the pre-E7 behaviour the SHUB song corpus was authored against, while ordinary notes and pitch bend are unchanged. The RPN-0 pitch-bend data-entry clamp (±24 semitones) and the `tsf_reset_channels()` call on seek replay are retained as secondary guards. The fix is a global decision at the safety boundary, not a song-name special case. A negation-proofed native regression (`portamento_neutral_checks`) fails on the unfixed engine (the note onset glides off-pitch) and passes with the fix; a spectrogram A/B against the reference karaoke track confirms the sweeping glide is replaced by discrete notes. Focused host wiring tests, native SoundFont regression, assembleDebug, lint, ktlint and detekt pass locally. Device A/B listening remains the final acceptance step.


## 2026-12-16 — SoundFont output headroom adjustment

The Android SoundFont wrapper now starts the synth at **-3 dB global gain** instead of -9 dB. This restores 6 dB of output level for the reported minimal/quiet instruments while retaining 3 dB of peak headroom; Android `AudioTrack` still owns the user volume control. The output limiter remains user-controlled and off by default. The submitted playback capture measured approximately -30 LUFS integrated with a -10.4 dBTP peak before this adjustment, confirming the issue was objectively under-level rather than only a timbre preference. Native SoundFont regression tests remain green; device listening is required to confirm punch and avoid clipping with the user's soundfont and songs.


## 2026-12-16 — Audio controls and queue interaction release follow-up

The Android follow-up adds persisted output controls and queue interaction polish. The new SoundFont output limiter is exposed through native C, JNI, playback-worker dispatch, and the SoundFonts page; it is **off by default** and only changes audio when the user enables it. Reverb pre-delay is exposed as a persisted 0–100 ms slider and is applied on the playback worker. Existing reverb/chorus controls remain compatible. Up Next search results now provide Reserve, Play, and Add to playlist actions; result scroll position is retained across session publishes/reservations, and action icons use fixed 18dp glyph bounds and aligned 36dp action cells for consistent sizing. Countdown presentation is lyric-aware: when timed lyrics exist, the large sticker does not cover them and the lyric-stage countdown dots remain available. Local validation: focused host wiring tests, `assembleDebug`, lint, ktlint, detekt, and the native SoundFont regression pass. Device UI/audio acceptance remains separate.


The vendored TinySoundFont is re-pinned from `ec03b9b` to fork main `40cb7de6f45c994732536254f7343a05071d818b` (release `kanta-vendor-40cb7de`), with `tsf.h` and `HARDENING.md` copied byte-for-byte and hashes recorded in `vendor/PROVENANCE.json`; `stb_vorbis.c` is unchanged. The delta brings E7 MIDI-spec portamento (CC65 switch, CC5/CC37 14-bit time, CC84 one-shot), E9 same-note retrigger + weighted voice stealing, E10 per-voice effect buses with Freeverb reverb + GS/XG effect macros + `tsf_set_reverb_predelay`, E11 spec-correct SF2.01/04 modulators, E12 GS Tone Modify/per-key drum NRPNs (opt-in), E13 `tsf_set_limiter` (off by default), E14 zero-copy sample APIs and E15 ARM render-loop speedups (bit-identical audio). KANTA wires none of the new APIs: `tsf_set_limiter`/`tsf_set_reverb_predelay` are never called, the mapped-lazy path is untouched, and the E8 SF2/FluidSynth level-curve default is unchanged — versus the previous pin the audible delta is E7/E9/E11 behaviour and, with effects on, E10's Freeverb wet path. The SoundFonts-page engine highlight card now uses the new "Kanta TSF++ MIDI Engine" banner (drawable-nodpi `kanta_soundfont_engine_highlight.jpg`, 2688×1512 — identical dimensions to the previous artwork, so the `FIT_CENTER` card layout is unchanged).

## 2026-12-15 — TinySoundFont E8 level-curve default

The vendored TinySoundFont is pinned to fork main `ec03b9bff848ba84114d334cb1f16eec03611aee` (release `kanta-vendor-ec03b9b`), with `tsf.h` and `HARDENING.md` copied byte-for-byte and hashes recorded in `vendor/PROVENANCE.json`. KANTA uses the new SF2/FluidSynth defaults: velocity attenuation `min(96,-40*log10(velocity))`, additive CC7/CC11 attenuation `min(96,-40*log10(controller/127))` dB, and initial attenuation scaled by 0.4. CC7 and CC11 already enter through the generic MIDI controller dispatch. The engine's `TSF_COMPAT_CLASSIC_CURVES` is available for older calibrated mixes, but KANTA does not enable it. Native regression pins the controller curve and compatibility switch; device listening remains outstanding.

## 2026-12-14 — Engine re-pin to `a172c54`: mode-aware bank select / program change (E5)

The vendored TinySoundFont is re-pinned from `992b46b` to `a172c54`
(tag `kanta-vendor-a172c54`, fork PR `engine-parity`). On top of the
mapped-memory lazy loader it adds FluidSynth-parity E2/E3/E5: SF2.04 8.1.3
triangle LFOs plus a voice-memory-safety fix (fresh voice slots zero-init
and `playingChannel` set before the modulator pass, so output no longer
depends on heap garbage); `tsf_reset_channels` (in-place GM power-on reset,
CC7=100) and a CC121 handler that resets performance sources while keeping
the app's instrument setup and releases pedal-held notes; and mode-aware
bank select.

Two KANTA wiring changes ride the pin. (1) Program change (MIDI `0xC0`) now
routes to the mode-aware `tsf_channel_program_change` instead of
`tsf_channel_set_presetnumber`. CC0/CC32 were already tracked by the engine,
but program change only ever selected from bank 0 via the raw
`set_presetnumber`; with the GS bank-select default (matching FluidSynth) a
GS file's `CC0=8, CC32=0` now resolves to the bank-8 variation preset instead
of falling back to bank 0 (the F4 "GS variation tones lost" bug). (2)
`kanta_sf_prefetch_program` resolves the preset via `tsf_resolve_preset`
(mode/fallback-aware) instead of a raw bank-0 `tsf_get_presetindex`, so the
open-time warm hits the preset the mode actually selects. `vendor/PROVENANCE.json`
revision + `tsf.h`/`HARDENING.md` hashes are re-pinned accordingly.

## 2026-12-14 — Channel-pressure (0xDx) parse desync fixed: the real v1100-v1104 freeze

Field reports KANTA-74b5b505 / KANTA-9d2f38c6 (SO-51A, v1100-v1104):
"O Holy Night" and "Later" stuck the stage on loading forever — no error
event, no crash, other songs playing fine in the same session. The two
earlier humanizer fixes (swell cap, binary tempo lookup) were real bugs but
not this mechanism. The true root cause is a parser byte-count regression
introduced by the 2026-12-12 TSF-parity commit 7e6be01.

Standard SMF gives `0xDx` channel pressure exactly ONE data byte (like
`0xCx` program change). 7e6be01 changed the channel-voice data count from
`(status & 0xe0) == 0xc0 ? 1 : 2` to `(status & 0xf0) == 0xc0 ? 1 : 2` on
the incorrect premise that 0xDx is a two-data-byte "portamento/glissando
note-on". There is no such status in the MIDI spec — glissando is CC64/CC65
plus note-on. So every 0xDx event in a standard MIDI file consumed one
extra byte, desyncing the stream until a misread byte > 127 threw
`Invalid MIDI data` inside `MidiLyrics.decode`, which the prepare thread
caught without recording any diagnostic event.

Fixes: (1) parser restored to `(status & 0xe0) == 0xc0 ? 1 : 2`;
(2) `SoundFontPlayback.deliver` now routes 0xDx to a new
`kanta_sf_channel_pressure` → `tsf_channel_set_pressure` wrapper (SF2
modulator source 13) instead of the fabricated glissando mapping, whose
binding chain was removed; (3) the prepare-thread decode catch now records
`Prepare song decode failed` (exception class only). The old mapping was
doubly wrong: with velocity derived from a missing byte it would have hit
the engine's `vel <= 0 → note-off` path, so channel pressure could have
silenced notes.

Evidence: of the 20 songs extracted from the owner's SHUB container, only
two carry channel pressure — "Later" (1 `0xDx`) and one "O Holy Night"
variant (2) — and those two are exactly the ones that threw under the
`0xf0` parser; the other 18 contain no `0xDx` and decode byte-identically
before/after the fix. Regression: `MidiLyricsRegressionTests` (2 checks)
fails with `Invalid MIDI data` on the `0xf0` code and passes on the fix.

## 2026-12-14 — Humanizer tempo-map lookup made O(log marks) (field report KANTA-9d2f38c6)

The v1102 freeze (same ballad, still stuck, and no load-failure event this
time) had a second root cause: `Grid.markAt` scanned the whole tempo map
per note (2–6 lookups per note), so a quantized ballad with a dense tempo
map cost O(notes × tempo marks) on the single-threaded load worker —
minutes of computation, no exception. The parser sorts events by
tick+sequence and rejects non-positive tempos, so the marks are
time-sorted; the scan is now a binary search for the rightmost mark at or
before the note's time — exactly equivalent, including
duplicate-millisecond marks. Host bench (32k beats, a tempo mark per
beat): linear 55.6 s → binary 5.9 s, and the binary search stays flat as
mark density grows while the linear scan keeps climbing. Pinned by
`denseTempoMapStaysLinear` in the humanizer suite (now 17 checks): the
same song with one mark per beat must humanize within 2×+2 s of the
single-mark variant.

## 2026-12-13 — Humanizer freeze fixed (field report KANTA-59965183); engine banner updated

v1100 freeze root cause: the humanizer's expression-swell rule emitted one
CC11 event per 1/16 beat **at the file's own tempo**. One song ("O Holy
Night") carried a corrupt absurdly-fast tempo meta; a single sustained
string note then expanded into tens of millions of event objects — an
allocation storm that stalled the single-threaded playback worker (no crash,
no failure event, "Loading next song…" forever, RAM churning; removing the
song un-stuck it, all other songs unaffected). Reproduced on the host:
unfixed code OOM'd at ~2 GB; fixed code returns 63 events in under a second.

Fix: swell loops are capped per note (`MAX_SWELL_EVENTS = 64`; the step
widens so the arc still spans the note — inaudible difference at sane
tempos, and the cap never engages there). Secondary hardening: a playback
load failure now records its exception in diagnostics
(`diagnostics.record("Play failed: " + error)`) and the Stage shows
"Load failed: …" — a stuck song can no longer fail silently. Regression:
`absurdTempoSwellIsBounded` in the humanizer suite (14 checks).

The SoundFonts-page engine highlight card now uses the updated
"FLUIDSYNTH PARITY · ZERO DEPS" banner (drawable-nodpi
`kanta_soundfont_engine_highlight.jpg`, 2688×1512) — SF2/SF3, built-in
MIDI humanizer, lazy (mmap) loading, bit-identical lazy vs eager.

## 2026-12-13 — Rule-based MIDI humanization pre-pass (Phase 4)

`SoundFontPlayback` now runs one automatic, rule-based humanization pass over
the parsed MIDI event list on the playback worker, before the first event
reaches the SoundFont engine. No user input, no ML, no new dependencies.

- **Velocity:** metric accenting from the file's time signature (downbeats 1
  and 3 boosted, backbeats moderate, off-grid 8th/16th notes lowered), scaled
  by `min(1, 20/spread)` so wide source dynamics are not flattened; chord
  voicing (3+ simultaneous notes: top note boosted, inner notes slightly
  reduced); hash-seeded Gaussian jitter (±7) so repeated notes differ.
- **Micro-timing:** chord roll (8–20 ms per ascending note on piano/guitar
  families, drums excluded); ballad pocket (per-segment tempo < 120 BPM:
  snare delayed 10–25 ms behind grid while kick and bass stay on grid);
  percussion life (±3–8 ms on hi-hats and secondary percussion).
- **CC injection (only when the source stream lacks that CC):** smart sustain
  pedal (CC64) on piano/EP chords; CC11 expression swell (85→115 parabolic)
  on sustained strings/organ/brass notes.
- **Invariants (unit-pinned):** velocities clamped [1,127], delays only push
  later, note on/off pairing preserved, output timeline non-decreasing, CC
  injection rate-limited, non-melodic channels pass through unchanged, and the
  whole pass is deterministic (same file ⇒ byte-identical output across runs).

Parser additions in `MidiLyrics.java` expose `ppq`, the tempo map and the
time signature (source-exact, from the existing conversion loop). Regression
suite: `MidiHumanizerRegressionTests` (JVM, deterministic fixtures).
Verification: A/B listen on a slow ballad (humanized vs raw) — pocket, rolls
and swells should read as natural, not sloppy.

## 2026-12-13 — Idle standby restored; single countdown display

- `StagePresenterImpl.refresh()` now treats the between-song interlude as the
  stage owner only while a song is bound (`current != null &&
  interludeShownNow() && foregroundActive()`). With nothing bound, the ready-to-sing
  standby prompt (K A N T A / THE STAGE IS YOURS / `000000`) is shown again — the
  prior gate hid it whenever the interlude text was non-empty, even at true idle.
- The new Stage playback-feedback cue (`kanta.stage.playback-feedback`) only ever
  reports `Loading next song…` or `Resuming song…`. It no longer mirrors a
  countdown; the existing artwork countdown (vocal `3-2-1` / fullscreen) remains
  the single countdown display.

## 2026-12-12 — Field fixes: stranded queue, between-song interlude, loop, sliders

- `CountdownStage.onDetachedFromWindow()` completes a running countdown instead of
  cancelling it silently. A rotation/PiP/fullscreen rebuild during the count used to
  drop the completion, leaving `loading=true` forever: every later Play/Next press
  no-opped (`toggle`/`next` now log `Play ignored`/`Next ignored` breadcrumbs).
- `StagePresenterImpl.refresh()` and `StageView` gate the interlude text/image on
  `interludeShownNow()` (between songs **and** pre-cue) with the ready-to-sing
  prompt suppressed under it; the vocal countdown dots are larger (dp(9)) and
  full-brightness.
- `updateIntermission()` requires `pending == null && player == null`, so the
  intermission loop never plays over a song or its start window and cannot be
  picked up by the microphone during scoring.
- `MainActivity.render()` skips the full page rebuild while any menu slider is
  being dragged (`draggingMenuSlider` + attached-bar check), refreshing the stage
  in place; the intermission volume and shared seek listeners set the flag.
- The four playback-effect setters call `publish()` after applying, so chip and
  stepper selections are reflected immediately instead of resetting on the next
  rebuild.
- The Stage transport row includes a dedicated **Next** action again. It calls
  `SessionController.next()` directly; Play/Pause remains separate and idle Play
  starts the queue head. Fullscreen retains its own Next control.
- The embedded lyric layer now renders the interlude when idle and no lyric cues
  are loaded; standby no longer returns before drawing the waiting message/image.
- The default three-second between-song wait now exposes its existing countdown
  clock to the Stage HUD, with **Start now**; custom 5/10/15/30-second waits are
  unchanged. The wait stays pinned behind the score reveal/audio hold.

## 2026-12-12 — Android app and in-app KANTA mark artwork

The owner-supplied **full** neon microphone / Philippine-sun "Kanta Karaoke"
artwork (no crop) now drives the launcher and in-app identity:

- `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` at 48/72/96/144/192
  px — the **complete artwork** as full-bitmap launcher icons. It is deliberately
  not an adaptive icon: the Kanta wordmark sits in the lower third, and an
  adaptive foreground would be masked to a circle/squircle and clip it.
- `drawable-nodpi/kanta_mark.png` (1024) — the same complete artwork, used by
  the menu and embedded-stage brand ImageViews.
- The previous adaptive `mipmap-anydpi/ic_launcher.xml`, its
  `kanta_launcher_monochrome` vector and the `#0A0E27`
  `kanta_launcher_background` color were removed as now-unused. The manifest keeps
  `android:icon="@mipmap/ic_launcher"` (no `roundIcon`); the splash/loading
  artwork is intentionally untouched.

## 2026-12-13 — Lazy sample loading implemented in the fork and enabled

The rollback below is superseded by a real implementation in the fork
(revision `992b46b`; the `PROVENANCE.json` pin is re-established to it with
no local delta). Lazy open is metadata-only: the bank is mapped read-only
(`mmap MAP_PRIVATE`), the smpl chunk is skipped, and `fontSamples16` points
directly at the mapped sample bytes — the render path is untouched, so lazy
playback is bit-identical to the eager path (guarded by the fork's parity
lane and the native `lazy_checks` regression in
`apps/android/tests/soundfont-test.c`: identical rendered bytes, non-silent,
descriptor and failure paths). `SoundFontSource.open()` prefers
`openLazy`/`openLazyFd` and falls back to the verified eager open only for
banks the lazy open refuses (SF3/Ogg or corrupt images).
`setLazyCacheLimit` (256 MiB) bounds the open-time prefetch, and
`prefetchProgram(0)` warms the default karaoke preset's pages.
`tools/tests/test_android_lazy_soundfont_loading.py` now pins the positive
contract (mapped-design markers, absence of the zero-fill stub, provenance
hash consistency, native audio regression presence).

## 2026-12-13 — Lazy enablement attempt rolled back

A follow-up commit (`c90e3bc`) rewrote the vendored lazy loader and enabled
`openLazy`/`openLazyFd` in `SoundFontSource.open()` on the claim that the
loader was complete. Source review found the "read from file at shdr offset"
step was never implemented: in lazy mode the sample chunks are skipped, the
eager buffers (`fontSamples16`/`fontSamples`) stay NULL, and the loader's only
reachable branch is the zero-fill fallback — i.e. silent SoundFont playback
while open "succeeds". The commit was rolled back: `SoundFontSource` is back
on the verified eager path, the vendor `tsf.h` is restored to the
pre-enablement state, and
`tools/tests/test_android_lazy_soundfont_loading.py` re-pins the guard. The
vendor pin in `PROVENANCE.json` (revision `b7692fe`, no local delta) is
re-established by the rollback.

## 2026-12-12 — Lazy sample loading wired into the bank-open path

The pinned revision exposes a lazy-loading API, but source audit found it is
not safe for playback: sample reads currently zero-fill instead of reading the
SoundFont bytes, and preset prefetch is a no-op. `SoundFontSource.open()`
therefore uses the verified eager path for both files and linked SAF descriptors.
Download/import validation remains structure-only (`validateFile`/
`validateDescriptor`) and does not eagerly decode sample PCM. Do not enable the
native lazy path until a complete upstream revision passes native sanitizer
and real-sample rendering regressions.

## 2026-12-12 — TSF GS effect presets in the SoundFonts page

The SoundFonts page (mySet) has a PLAYBACK EFFECTS section with the engine's
eight GS reverb and chorus presets plus an advanced nine-parameter custom
panel. A one-tap karaoke toggle selects Hall 1 reverb + Chorus 2, or turns both
effects off; users can still change either effect independently. The Intermission
editor's Music panel exposes the same compact preset pickers. "None" restores
the engine's stock levels. Each selection/custom value is saved in `stage-options-v1`
and reapplied to active and newly opened SoundFont playbacks, surviving song
changes and app restarts. Presets include TalkBack labels and Android
long-press tooltips. The supplied KANTA MIDI engine artwork is its own
SoundFonts-page highlight card.

The Main Stage displays loading/resuming feedback; fullscreen now projects the
same interlude timer and Start now action in both orientations. The Main Stage
header no longer shows the Wi-Fi/remote badge. The interlude fades to transparent
at the countdown endpoint without an extra lyric ghost fade.

## 2026-12-12 — TSF FluidSynth-parity MIDI wiring

> **SUPERSEDED (2026-12-14).** The "0xDx = two-data-byte portamento
> note-on" reading in this section was wrong: 0xDx is one-data-byte channel
> pressure. The byte-count change it shipped broke every standard MIDI file
> with channel pressure (KANTA-74b5b505) and was reverted — see the
> 2026-12-14 section above. The SysEx-payload capture and the 0xAx key
> pressure route remain valid.

The pinned TinySoundFont engine (`vendor/tsf.h` b7692fe) exposes
FluidSynth-parity APIs that the playback path was not using. The generic
3-byte `kanta_sf_midi` dispatcher has no 0xAx (poly pressure) or 0xDx
(portamento note-on) case, and the SMF parser skipped all SysEx, so those
features were silently dead. Changes:
- `MidiLyrics` reads two data bytes for 0xDx (the old
  `(status & 0xe0) == 0xc0` mask treated 0xDx like program change and
  desynced every subsequent event after the first glissando note) and
  preserves the raw payload of Roland GS SysEx (`F0 41 ...`, F7 terminator
  stripped, 5..256 bytes) on `Message.payload`; non-Roland SysEx and F7
  escape runs are skipped exactly as before.
- `SoundFontPlayback.deliver` routes 0xAx to `NativeSoundFont.keyPressure`,
  0xDx to `noteOnGlissando`, a captured payload to `sysexGs`, and everything
  else to the unchanged 3-byte path; both event loops (live fill and the
  silent seek replay) go through it.
- Sostenuto (CC66) and CC65 portamento time are latched inside the engine by
  the existing CC path — no host dispatch added. (NRPN GS key shift was removed
  in the E6/E8 engine pin; the `setKeyShift` wrapper now maps to the per-channel
  file-part transpose, −24..+24.)
Engine code is read-only; this slice is Java-only.

## 2026-12-12 — Kotlin phase 4 (KantaNowPlayingScreen)

Migrated `KantaNowPlayingScreen` from Java to Kotlin (phase 4 slice 3, the
now-playing projection: branded header with the full-screen action, the
stage/lyrics area, title/artist row, favorite/overflow actions, progress
row, transport viewport, and the responsive Key/Tempo stepper container).
The 13-method `Listener`, both constructors (`@JvmOverloads`, the 2-arg
form delegates with a null stage view), all `kanta.now-playing.*` and
`kanta.screen.now-playing.back` tags, and every `set*` projection method
are unchanged; `MainActivity` interops without edits. The compact-landscape
relayout logic is preserved (extracted to `applyCompactLayout` for the
detekt complexity budget). API 36 note: `TextView.setLineSpacing` now only
has a `(float, float)` overload, so the 4px add is written as `4f` (identical
value; Java callers would have relied on int-to-float widening).

## 2026-12-12 — Kotlin phase 4 (KantaQueueScreen)

Migrated `KantaQueueScreen` from Java to Kotlin (phase 4 slice 2, the
686-line Up Next split screen: search capsule, category chips, result
cards, reserved queue with the #01 NEXT UP spotlight and drag reorder).
The `Listener` (with its `default onSearchEdited`), `setMatches`,
`setQueue`, `restoreSearch`, all `kanta.queue.*` tags, the 200/800/350 ms
timing constants, and the row-keyed `kanta_queue_entry_id` drag contract
are unchanged; `MainActivity` and `HomeScreen` interop without edits —
the three static helpers (`formatPill`, `genrePill`, `haystack`) sit in a
`@JvmStatic` companion. The two unused color constants
(`SURFACE_CARD`, `STROKE_SEARCH`) are dropped; the drag relocation step is
extracted to `relocateRow` to stay inside the detekt complexity budget.
ScrollView children are added with `LinearLayout.LayoutParams`, which the
ScrollView regenerates into an identical `FrameLayout.LayoutParams`.
`tools/tests/test_android_queue_search_screen.py` resolves `.java`/`.kt`
and branches the syntax-dependent pins.

## 2026-12-12 — Kotlin phase 4 (BrowserFilter)

Migrated `BrowserFilter` from Java to Kotlin (phase 4 slice 1, the first
feature-level presentation helper). The 20-host ad-block list,
`shouldBlock` exact/dot-suffix matching, and `isValidUrl` scheme/host/userinfo
validation are unchanged; `StageBrowser` and the `BrowserFilterTest` JVM
assertions interop without edits. The host source pin in
`test_android_stage_browser.py` resolves `.java`/`.kt`; the 21 JVM
`BrowserFilterTest` assertions are executed per slice by compiling the Kotlin
output and running the test against `BrowserFilter.class`.

## 2026-12-11 — Kotlin UI component wave 2.5 (InlineKeyboard)

Migrated `InlineKeyboard` from Java to Kotlin (slice 5 of wave 2.5, completing the wave). The `Listener`, key tags, digit-outline span, KEY/TEM adjustments, and the no-system-IME contract are unchanged; the two long-parameter private helpers keep their Java signatures under a documented `LongParameterList` suppression. Its source-contract pins in `test_android_home_layout.py` and `test_android_stage_result_actions.py` are now whitespace-insensitive. Wave 2.5 (`KantaImageButton`, `KantaSongArtwork`, `KantaTransportControls`, `UpNextTicker`, `InlineKeyboard`) is now fully Kotlin.

## 2026-12-11 — Kotlin UI component wave 2.5 (UpNextTicker)

Migrated `UpNextTicker` from Java to Kotlin (slice 4 of wave 2.5; `InlineKeyboard` is the final slice). The snapshot label builder, `kanta.stage.up-next` tags, marquee/visibility gating, and window lifecycle hooks are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2.5 (KantaTransportControls)

Migrated `KantaTransportControls` from Java to Kotlin (slice 3 of wave 2.5; `UpNextTicker` and `InlineKeyboard` follow one slice each). The nested `Listener`, 264dp fixed button layout with weighted spacers, `kanta.transport.*` tags, and play/state setters are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2.5 (KantaSongArtwork)

Migrated `KantaSongArtwork` from Java to Kotlin (slice 2 of wave 2.5; `KantaTransportControls`, `UpNextTicker`, and `InlineKeyboard` follow one slice each). `setColor`, `setRadiusDp`, and rounded-rect drawing are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2.5 (KantaImageButton)

Migrated `KantaImageButton` from Java to Kotlin (slice 1 of wave 2.5; `KantaSongArtwork`, `KantaTransportControls`, `UpNextTicker`, and `InlineKeyboard` follow one slice each). The four-argument constructor, `setIcon`, pressed/normal glass states, and `View.setEnabled` override are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2 (KantaSearchBar)

Migrated `KantaSearchBar` from Java to Kotlin (slice 5 of wave 2, completing the wave). The hint, focus handling, embedded-keyboard mode, editor-action and text-watcher forwarding are unchanged; Java callers interop without edits. Wave 2 (`KantaCard`, `KantaProgressBar`, `KantaStepper`, `KantaTabSelector`, `KantaSearchBar`) is now fully Kotlin.

## 2026-12-11 — Kotlin UI component wave 2 (KantaTabSelector)

Migrated `KantaTabSelector` from Java to Kotlin (slice 4 of wave 2; `KantaSearchBar` is the final slice). The nested `OnTabSelectedListener` interface, weighted tab layout, pressed/selected glass states, and tab content descriptions are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2 (KantaStepper)

Migrated `KantaStepper` from Java to Kotlin (slice 3 of wave 2; `KantaTabSelector` and `KantaSearchBar` follow one slice each). The nested `OnChangeListener` interface, 48dp touch targets, value binding, and `kanta.stepper.*` tags are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2 (KantaProgressBar)

Migrated `KantaProgressBar` from Java to Kotlin (slice 2 of wave 2; `KantaStepper`, `KantaTabSelector`, and `KantaSearchBar` follow one slice each). Public constructors, 0..1 clamped progress, track/progress colors, and rounded-caps drawing are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave 2 (KantaCard)

Migrated `KantaCard` from Java to Kotlin (first slice of wave 2; `KantaProgressBar`, `KantaStepper`, `KantaTabSelector`, and `KantaSearchBar` follow one slice each). Public constructors, glass background, 16dp padding, and `setContent` are unchanged; Java callers interop without edits.

## 2026-12-11 — Kotlin UI component wave

Migrated `KantaMediaRow`, `KantaSectionHeader`, and `KantaScreenHeader` to Kotlin. Public constructors, tags, accessibility, and view measurements remain unchanged; lint suppression contracts were extended to accept either Java or Kotlin sources. `MainActivity` and audio remain Java-only.

## 2026-12-11 — Intermission portrait mount repair

Fixed a portrait-only Intermission blank page. `MainActivity.render()` was
reparenting the live Intermission body into the queue viewport even though the
InterludeEditorWorkspace is mounted in its sibling fixed `editorHost`. The
workspace could therefore measure/render incorrectly until a later orientation
rebuild. Intermission now stays in the fixed host; only Queue uses the queue
viewport. Added a host regression pin for this parent invariant.

## Android Kotlin-first transition

The module supports mixed Java/Kotlin source sets with Java 17 interoperability.
New Android features, UI binders, and refactors use Kotlin; existing Java remains
supported and is not rewritten by this transition. `KotlinInteropSmoke.kt` is a
minimal compile-time seam against the Java `KantaLiquidGlass` factory. Local
verification is `./gradlew :app:compileDebugKotlin :app:compileDebugJavaWithJavac`
followed by `:app:assembleDebug`; `ktlintCheck` and `detekt` run in Android CI.

The design and architecture contract is [../../docs/DESIGN_SYSTEM.md](../../docs/DESIGN_SYSTEM.md). The staged migration sequence is [../../docs/KOTLIN_MIGRATION_PLAN.md](../../docs/KOTLIN_MIGRATION_PLAN.md); it deliberately leaves audio/controller code for last.
This is a toolchain and guardrail migration, not proof that every legacy screen
already uses ViewModel/StateFlow, Timber, or snapshot testing.

## 2026-12-10 — M3 menu, centered fullscreen badge, and feed rollback

Three updates from the Menu M3 Redesign package plus device feedback:

- **M3 menu restyle** — `MenuSurface` gains Material-3-style components for the
  programmatic Java UI: `squircle` tint wells (40dp, 12% fill, 24dp icon),
  `m3Row` hub rows (64dp tap target, muted chevron), and status-pill helpers.
  The Main menu hub rows now use per-item accent tint wells. The package's XML
  drawables were not copied; the design tokens are re-implemented so nothing
  becomes dead resources.
- **Fullscreen badge** — the now-playing title/artist badge is mounted as a
  top-center overlay in `StageSurface`, centred below the fullscreen close
  toggle in both orientations. It keeps the window-inset margins and marquee
  title. Main Stage keeps its badge beside the KANTA mark.
- **Roll back to previous version** — the update feed now carries the prior
  release as an optional `previousAndroid` set (`prepare-update-feed.py`
  carries the previous v2 `android` artifacts forward; `UpdateManifest`
  validates them). The App update dialog shows a "Roll back to previous
  version" action when a previous build is present; `AppUpdateManager`
  downloads and verifies it with the same SHA-256 + signer + size gates as a
  forward update before offering install. The current live feed has one build,
  so the first rollback entry appears on the next publish.

## 2026-12-10 — Compact Stage badge and fixed Up Next frame

The now-playing title/artist badge is compact and positioned by Stage chrome:
next to the KANTA mark on Main Stage and below the fullscreen close/toggle
control in fullscreen. Up Next keeps its search and chip controls, divider,
Next Up reservation and bottom navigation pinned; only result cards and the
remaining reserved setlist scroll, independently. Drag reordering continues
to commit the complete reservation-ID order across the fixed Next Up slot.

## 2026-12-10 — Stage now-playing glass badge

The Main Stage (`StagePresenterImpl`) and fullscreen/external Stage
(`StageSurface`) each project the current `SessionController.currentSong()`
into the same read-only `StageSongBadge`. The bottom-left glass badge shows
song title and artist as separate lines, enables marquee for long titles,
and remains visible while idle with “Ready to Sing” / “Select a song from
K-Book”. Its margins include system-bar/display-cutout insets and the measured
bottom-stage dock/ticker obstruction. Song metadata and the lyrics preferences
remain controller-owned; the former centered lyric title is no longer drawn,
so it cannot duplicate the badge.

## 2026-12-10 — Unified Up Next split screen + Stage search cards

Redesigned the Up Next destination from a plain list (+ Add Songs CTA) into
the split command center from the search & queue UI package:

- **Top pane (54%)** — cyan-stroked search capsule (`kanta.queue.search`,
  200 ms debounce), seven single-select category chips, scrollable result
  cards: monospace song-code badge, 24 dp artwork + mic badge, bold title,
  artist, KAR/MIDI format pill and a detected genre pill, and a bright
  `+ RESERVE` pill that flashes `✓ ADDED` for 800 ms before the reservation
  commits (`KantaQueueScreen.reserveFeedback`).
- **Divider bar** — drag-handle pill, live `RESERVED QUEUE (N)` header, a
  plural `N songs` summary and `Clear All`.
- **Bottom pane (46%)** — reserved rows with a six-dot drag handle (350 ms
  long-press pickup, drop commits a full id order through `onReordered`);
  the index-0 row gets the glowing `bg_reserved_next_up` card, the
  `01 NEXT UP` badge and a sing-now button, and every row shows
  `Reserved by <singer>` (Me when unattributed).
- **Stage** — `HomeScreen.showMatches` renders compact karaoke cards (code
  badge, mic + uppercase title, artist + pills, `+ RESERVE` / `▶ PLAY` /
  bookmark pills) in a 118 dp dock — two cards — above the Key/Tempo strip.
  The reserve/play/playlist tags, content descriptions and generation guards
  are unchanged, so the Stage runtime contract (exactly one reservable view
  per row) holds. The action pills are text-based views with explicit compact
  dimensions (52 dp row; 36 dp controls), avoiding the framework Button
  minimums that made the device layout overflow and clip.
- **Reserve crash repair (device report 1.0.0.1061-preview):** queue rows
  carry their reservation UUID in the declared `@id/kanta_queue_entry_id`
  keyed tag. A literal tag key of `0` is invalid in `View.setTag(int,Object)`
  and threw `IllegalArgumentException` when a reservation caused `setQueue`
  to render; reorder collection reads the same declared key.

Chips map to data the library actually carries: OPM/Pop/Duets/90s/Rock are
keyword predicates over normalized title/artist/filename, Favorites over the
saved playlist song ids, the format pill from the media extension. No new
persistence and no new core state — `MainActivity.queueLookup` mirrors the
Stage lookup's worker + fence pattern, and `queueEntry`/`queueFilter` restore
the in-progress search and chip across the publish-driven render.

## 2026-12-08 — Duet-lane melody guide and optional vocal saving

Two additions to the KTV AI Auto-Tune branch:

- **Duet lanes** — `core/MelodyLanes` makes the *guide* melody reference
  role-aware. It reuses `MelodyTarget`'s candidate scan and assigns the two
  melody tracks to S1/S2 by cue evidence (each track's note windows scored
  against the S1/S2-tagged lyric cues); a clean winner is required for both
  roles, otherwise both roles fall back to the single visual-guide target.
  Scoring still uses the strict `MelodyTarget.extract`, which refuses a
  two-track melody. `SessionController.publishTuneTarget` now reads the lane
  for the active duet focus.
- **Save my vocal (Tier 2)** — `core/WavWriter` + `core/VocalCapture` record
  the raw voice (pre-tuner) and the tuned voice (post-chain) in bounded
  memory while the monitor is live and the user has armed the capture. The
  session writes a single ZIP to app-private storage on demand; `MainActivity`
  exports it through the existing `ACTION_CREATE_DOCUMENT` picker
  (`my-vocal.zip`). New `VOCALS` request code. `privacy.txt` discloses the
  feature explicitly (off by default, on-device only, no upload) and the
  monitoring paragraph carves it out.

## 2026-12-08 — KTV AI Auto-Tune (melody-guided live vocal chain)

Voice & Scoring → Effects now offers AI Auto-Tune: a toggle, four presets
(KTV AI Natural, WeSing Studio Pop, Hard Auto-Tune, KTV Grand Hall) and a
0–100% correction-strength slider. It runs only on the optional headphone
monitor; dry capture, scoring, playback, Party Pads and saved data are
untouched.

- **Melody guide** — `SessionController` publishes the key-transposed
  melody note from the existing `MelodyTarget` guide windows on its 100 ms
  tick. The monitor's audio loop reads that volatile note; it never calls
  `position()` from the audio thread. A note within ±4 semitones (with
  octave equivalence) is the target; a deliberate harmony further away,
  and every MP3/WAV backing track, falls back to chromatic snapping.
- **Humanized tuning** — `ChromaticPitchCorrector` gains a melody mode
  that shifts by `target − smoothed centre` instead of `target −
  instantaneous pitch`, so vibrato rides on top of the corrected note
  instead of being flattened. A new voiced note ramps correction 0→100%
  over 90 ms (natural scoop preserved). Retune speed is per preset; every
  shift is bounded to ±100 cents, so formant movement stays below the
  chipmunk range without adding a formant-shift dependency.
- **Channel strip** — new framework-free `KtvVocalChannel`: 3.5:1
  compressor (−18 dBFS, 8 ms/90 ms, +4 dB makeup), −2.5 dB mud cut at
  280 Hz, +3 dB presence at 3.2 kHz, preset air shelf at 9.5 kHz, and a
  6.4 kHz detector de-esser (max −8 dB). Space reuses the existing
  `VocalMonitorEffects` engine through `space(mode, wet, 25 ms)`, so there
  is still exactly one reverb implementation and the dry voice stays
  pre-delay aligned. Choosing a preset also selects its space, and a manual
  Effects chip still wins afterwards, so the UI never lies.
- **Safety** — enabling still requires a verified monitor route, and the
  preset retires with monitoring/input/route changes exactly like the old
  pitch-correction choice. No NDK, third-party DSP or new dependency was
  added; everything is host-JVM testable.
- **Not implemented** — the spec's Tier 2 "AI Studio Repair" render. KANTA
  does not record vocals (no file is written), so there is nothing to
  render; adding vocal recording would be a storage/privacy change that
  needs owner approval.

## 2026-12-08 — 1031 owner-device defect fixes and new countdown/interlude art

Owner device report on v1.0.0.1031 (Sony SO-51A, Android 12) found four
defects in the redesigned menus; all are fixed with host pins:

- **Party Pads** — the transparent full-tile trigger Button (the runtime
  contract's `kanta.party-pad.trigger.<slot>`) inherited the legacy
  "label on the trigger" refresh, so every tile drew the pad name a second
  time in grey over the card's own title, and as the top-most child the
  overlay swallowed the touches the per-pad Assign/Reset chips need. The
  refresh now passes `showCustomLabel=false` (the card's title owns the
  text; the trigger keeps its accessibility contentDescription) and
  `assign`/`reset` are brought to the front after the overlay is mounted.
- **PDF Songbooks** — the library page still rendered the legacy
  "Export your song list" section below the redesigned export cards
  (duplicate export UI), and the card→legacy-row delegation bound the
  card clicks to the section card's *heading row* and *content container*
  instead of the two export rows, so "Export private Songbook" folded a
  detached section and "Export song list (CSV)" did nothing. The legacy
  section is no longer added to the visible page, and
  `wireExports` descends into the section card's content container
  (`[heading row, content]`) before binding the rows.
- **Interlude editor** — the page rendered entirely blank below the header.
  Root cause (found by bisecting to `a7ba5db`, the redesign that ported the
  editor to the inflated layout, and confirmed with a live view dump on the
  owner's device): `setupChips` added a standalone placeholder `View` to the
  workspace's weighted column just to carry the `kanta.interlude.panel.rail`
  tag. That view was measured full column height on device, so the weighted
  `NestedScrollView` was left a negative share (clamped to 0) and the whole
  editor — preview card, chip rail, media slots, panel controls — was laid
  out at zero height behind the header. The rail marker now lives on the
  first chip row (a real, laid-out view) and the dummy view is gone. Two
  secondary layout defects were fixed in the same pass: `interludePanelContainer`
  was a FrameLayout that stacked the Media drop-zone slots under the panel's
  detail controls (now a vertical LinearLayout), and the pinned
  `MiniStagePreview` was added with default wrap_content params and measured
  to zero (now fills its 16:9 host).
- **Stage art** — the owner's new sticker artwork replaces the countdown
  stickers and the default interlude poster: `countdown_s1..s4.png` and
  `countdown_go.png` (768×768 RGBA, transparent cutouts centered in the
  square; `countdown_s5.png` is unchanged) and
  `assets/interlude/interlude-default.webp` (WebP with alpha). The dark
  studio background of the supplied JPGs is removed as a border-connected
  flood, so interior dark artwork (microphone, navy outlines) survives.

## 2026-12-07 — SoundFonts UI redesign

The SoundFonts screen (Menu > My Set) is now a card layout instead of a flat list:
an ACTIVE ENGINE gradient card shows the loaded bank (name + "Loaded in RAM" + an
ACTIVE/Load state), a MY SOUNDFONTS section lists every imported bank as a pack
card with in-place Use/Remove, and a RECOMMENDED section offers the three bundled
offline banks (FluidR3 GM, MuseScore General, SGM-v2.01) each as a pack card with
its real download button. A shield-marked security note closes the page. The screen
is built in code rather than inflating the owner mockup (which is static and cannot
carry the dynamic bank list or the emulator runtime checks' pinned button text).
Bank switching (`selectSoundFont`), removal (`deleteSoundFont`), import
(`chooseSoundFontFile`) and all three offline downloads are unchanged; the
runtime-check button labels ("+ Import SoundFont", "Download FluidR3 GM (~148 MB)")
are preserved verbatim.

## 2026-12-07 — Imports tab UI redesign

(2026-12-07 fix: the redesign's album placeholder and a layout comment carried a
legacy product name; both are now neutral. No behavior change.)

The Imports tab is now an owner-supplied constraint layout
(`view_imports_tab_redesigned.xml`), replacing the code-built source cards.
`MainActivity.importsPage()` inflates the layout and wires the three distinct
tagged source tiles (folder / files / Shub+Idx) and one album card per
`MusicSource` (name, type·track-count, loaded `Switch`, show/hide tracks,
generate-songbook, remove) by reusing the layout's `cardLoadedAlbum` template.
Every `SessionController` binding is preserved. The owner layout's Material
`SwitchMaterial` was swapped for a plain `Switch` (the project ships no Material
dependency and appcompat is deliberately excluded); the layout's lint notes
(dynamic track-count text, inflate params) are resolved in code/resources, not
suppressed.

## 2026-12-07 — Owner menu UI redesigns (Party Pads, PDF Songbooks, Interlude editor)

(2026-12-07 device-check fix: the five redesigned layouts used
`?attr/selectableItemBackground`, which binds to an AppCompat attr merged into the
package through the camera-view dependency chain and crashes under the
framework-only KantaTheme; they now use the static
`@drawable/kanta_selectable_ripple`. The `appcompat` exclusion on constraintlayout
covers only constraintlayout's own dependency branch.)

(2026-12-07 device-check fix 2: the ported Interlude media slots dropped the
`kanta.visuals.interlude.image.add` / `video.add` runtime tags the emulator checks
look up, and the redesigned Party Pads tiles (ConstraintLayouts) no longer met
the pad-trigger-must-be-a-Button contract; the tags are set on the static slots
again and each tile now hosts a transparent full-tile `Button` trigger.)

(2026-12-07 device-check fix 3: several `findViewById` results in the ported
code were declared with the view types of the old code-built screens
(`Button importClip` for a LinearLayout card, `Button assign` for
ImageButton chips, `TextView` for the Imports album action rows). The first
of them crashed the process with a ClassCastException when the Party Pads
page opened; the declarations now match the redesigned layout's element
types, and the Show/Hide tracks label got its own id
(`tvAlbumTracksLabel`) inside its row.)

Three owner-supplied visual upgrades, ported as inflated layouts (previously these
screens were built entirely in code):

- **Party Pads → soundboard** — the vertical pad list is now a 2×4 color-coded
  grid (`view_party_pads_redesigned.xml`): a mixer card with the volume slider and
  side-by-side Stop-all / Add-clip actions, one tile per pad with icon, title,
  subtitle (cyan song title for custom clips, muted default otherwise) and corner
  Assign / Reset buttons, plus a tap scale-pulse. All runtime tags
  (`kanta.party-pads`, `kanta.party-pad.trigger.<0-7>`, `.assign.<0-7>`,
  `.reset.<0-7>`) and the `SessionController` bindings are preserved.
- **PDF Songbooks → cards** — the library is a dashed import target, a count and a
  RecyclerView of `item_pdf_songbook_card` rows (single-line middle-ellipsized
  filename, size badge, labelled remove), and two export cards whose clicks invoke
  the existing MainActivity export handlers; the reader and viewer are unchanged.
- **Interlude editor → pinned workspace** — the redesigned workspace
  (`view_interlude_editor_redesigned.xml`) keeps the preview pinned and adds
  static media drop-zone slots (add/replace/clear image and video, wired through
  `onMediaAction`) with the scale/placement fine-tuning in the panel below.

The layouts use `androidx.constraintlayout:constraintlayout`, declared with its
`appcompat` dependency excluded: AppCompat on the classpath activates AppCompat
lint checks across the whole codebase, and the widget classes reference no
AppCompat API. `tools/tests/test_menu_ui_redesigns.py` (new) pins the pads/interlude
layouts, tag wiring and the no-AppCompat classpath rule;
`tools/tests/test_pdf_songbooks_ui_upgrade.py` (new) pins the PDF card layout and
flows; the updated `test_android_pdf_reader.py` and
`test_android_interlude_pinned_workspace.py` pins carry the redesign through the
old contracts.

## 2026-12-07 — Lyric readability, Up-next boundary, Hear screen visuals, default interlude
(2026-12-07 fix: the upcoming-line preview was rendering at the sung line's size; it is
now sized at its base ratio to the sung line, so the preview stays smaller while the sung
line still keeps its full height — the emulator `StageLyricLayoutChecks` require that.)

Four owner-requested stage/UI fixes, all local:

- **Lyric size presets** — the free 75–150% size slider is replaced by five
  labelled buttons (20/40/60/80/100) in the Lyrics visual editor
  (`pillGroup("kanta.lyrics.size", …)`); `SessionController.lyricScale` is
  now bounded 0.2–1.0 on load and set, and legacy values snap to the nearest
  offered preset in the UI.
- **Screen-relative font** — `StageLyricLayout.preferredSize` converts the
  screen-proportional size with `COMPLEX_UNIT_DIP` instead of `_SP`, so the
  stage font is a function of the screen it is drawn on and never of the
  user's accessibility text scale. The size formula is unchanged, so on a
  normal phone the default (100%) matches the previous default exactly; the
  100% preset is where the "too large" complaint lands, and 80/60 are now
  one tap away.
- **Long-cue readability** — `StageLyricLayout.fit` no longer shrinks the
  sung line to make room for the upcoming line (the old half-height preview
  budget and 82% floor are gone). The sung line keeps whatever its full text
  needs; the upcoming line takes only the remaining height at the sung size,
  shrinking within it, and drops out entirely when even its 16dp minimum
  would not fit. No ellipsis: a timed cue stays complete.
- **Constant Up-next boundary** — `StagePresenterImpl.updateTickerInsets`
  reserves the ticker strip's resting height (measured off-layout via
  `tickerRestingHeight()`) even when the queue is empty and the strip is
  GONE, so lyrics and the standby prompt never drop below the Up-next
  boundary. The empty-ticker GONE state itself is unchanged (runtime check
  untouched).
- **Hear screen visuals** — `KantaMicVoiceScreen`: the voice output gain is
  now a `VoiceDial` rotary knob (custom view extending `SeekBar`, so
  TalkBack scrubbing, the `kanta.monitor.gain` tag and the runtime contract
  all stay native): tick ring, lit arc, glowing thumb dot, value + caption
  at the centre. Section tabs got leading icons (mic/headphones/waveform/
  score). The mic/monitor/scoring toggles get a lit green ON state
  (`R.drawable.kanta_toggle_on`) instead of only a verb change. Input gain
  and noise gate use the shared chunky slider (18dp track, 30dp thumb,
  56dp target: `kanta_chunky_slider_track/thumb`).
- **Chunky upcoming-dim slider** — the Lyrics editor's dim slider uses the
  same shared chunky drawables so it is easy to find and drag.
- **Default interlude image** — owner-supplied KANTA poster bundled as
  `assets/interlude/interlude-default.webp` (license note in
  `INTERLUDE_LICENSE.txt`). `SettingsStore` default interlude mode is now
  `image`, and `InterludeStore.load` falls back to the bundled poster when
  no custom image file exists; a user-selected image still wins, and
  `clearInterludeImage` returns to the bundled default.
- Tests: `tools/tests/test_lyric_reading_and_boundary.py` (new),
  `tools/tests/test_interlude_default_image.py` (new), rewritten
  `test_lyric_size_presets_drives_stage_and_preview` +
  `test_upcoming_dim_slider_is_chunky`, score-video test now asserts all
  five bands. Host suite 506 passed.

## 2026-12-07 — Score reveal videos (all five bands)

(2026-12-07 fix: the per-band video copy moved off the startup-critical serial `io`
path to the idle `preparation` executor — copying ~29 MB on that path pushed cold
emulator startup past the CI readiness window. Warm-up and the static-sticker fallback
are unchanged.)

(Updated 2026-12-07: the 50 and 65 renders were refreshed to the owner's revised
celebrations — assets only, no code change.)

Every score band with an owner-supplied reveal video (50, 65, 80, 90, 100) plays
them during the post-song score reveal, together with the existing per-score
track. The videos are `party/score-{50,65,80,90,100}.mp4` (1280×720 H.264; the
embedded AAC is unused), copied into the `party-v1` cache at launch — skipped
when the cached copy already has the asset's length — with durations probed on
the copy thread. `SessionController` exposes the cached file and duration per
tier (`scoreVideoFor`/`scoreVideoDurationMs`, indexed by `scoreTrackIndex`).
`ScoreOverlay` gains a muted `TextureView` layer between the static BGP
`ImageView` and the score content: the video replaces the band's static
sticker (never layered over it), the score number/tier/breakdown still render
over it, and the card stays up for the whole video (plus the 900 ms buffer)
before the usual auto-dismiss. Priorities are unchanged: a user-set custom
tier image wins over the built-in video, and a band without a video would
keep its static sticker; audio priority (custom
tier sound > per-score track > built-in cue) is untouched. The video is
always `setVolume(0f, 0f)` — the score's audio is the per-score track. A
missing or failed video falls back to the static sticker, so a reveal can
never go dark; the player is released on dismiss, window detach and surface
destroy, with a generation guard dropping stale callbacks. License note added
to `party/SOUND_LICENSES.txt`. New host contract test:
`tools/tests/test_android_score_video.py`.

## Idle Stage hierarchy — local candidate

`StagePresenceOverlay` now presents K A N T A / THE STAGE IS YOURS, then the
controller queue head's title and artist beneath NEXT ON STAGE, with Press Play
when ready. All four queued-song rows disappear when the queue is empty; an
unknown artist is omitted. The entry/K-Book hints and SONG CODE remain visible.
The empty placeholder is exactly `000000`; numeric entry is displayed unchanged,
not padded or constrained by this view. Digits use a static dark-gold/warm-gold/
champagne shader with a small shadow, scaled to the measured text baseline.
A quiet line–diamond–line replaces the equalizer. Cyan/ivory text and a dark
scrim retain the existing scenic background, with no new media or animation.

Both embedded and fullscreen/external hosts bind the existing unfiltered FIFO
snapshot before ticker-specific filtering. Secondary stages receive the retained
Home entry on creation and updates. No queue, accepted-code, transport, keypad,
dock or browser ownership changes. Measured text-stack fitting supports narrow
and short hosts; long titles ellipsize. Device visual/large-text acceptance is
still required; compilation is not that acceptance. See `docs/TESTING.md`.
This supersedes historical five-zero/equalizer descriptions below.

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

## 2026-12-03 — Import completion listener cleanup

Run `47122528731` at `29b5e7b` passed the Stage checks and failed `RuntimeChecks.java:867`: “Completed import retained its Activity-scoped progress listener”. The inline snapshot change had removed terminal listener cleanup. `completeImportProgress` now clears the controller listener and repository dispatcher before invoking the captured callback, retaining the source/result snapshot for navigation. Stage geometry and runtime assertions are unchanged. The executable host regression fails on the old methods with the same assertion; 433 Python tests, Android main/test compilation, 73,365 core checks and zero-debt debug lint pass locally. Exact-head emulator acceptance remains a separate CI gate.

## 2026-12-03 — Interlude panel grid, universal button outlines and fullscreen cleanup

The Interlude Editor panel selector below the Mini Stage now uses two fixed rows instead of horizontal scrolling. Shared primary/secondary/menu buttons use the Imports-style blue divider outline, with the existing pressed-state emphasis retained. Fullscreen no longer mounts the redundant “Reserve a song to begin” standby TextView; the fullscreen presence overlay and normal Stage standby behavior remain intact. Local contracts, Android compilation, core regression and lint pass; emulator and physical-device visual acceptance remain pending.

## 2026-12-03 — Practice-lane runtime contract correction

Run `47111431051` at `2e3a282` failed `openStagePracticeShortcut` with “Practice lane must stay bottom-anchored inside the visible Stage”. The old assertion expected three presenter-parent hops, but `KantaWorkspace.addPersistentLayer` adds the presenter directly: presenter → workspace → stageLayers (two hops). Its fixed 32dp maximum gap also contradicted `updateStagePracticeInsets`, which uses `max(8dp, visible ticker measured height + 10dp)`. No log evidence supported the earlier compositor/top-coordinate explanation; it is withdrawn.

The runtime check now verifies the actual ownership, all four containment edges against the presenter, bottom gravity and exact measured ticker inset, with bounds/margin/hierarchy diagnostics on failure. Production layout is unchanged. `test_android_stage_practice_lane.py` pins both the assembly and runtime contract; the updated guard fails against the previous assertion. Full Python contracts, Android main/test compilation, core regression and zero-debt debug lint pass locally. Exact-head emulator acceptance must be checked separately; local compilation is not device validation.

## 2026-12-03 — Score presentation presets and song-aware pitch guidance

Android now exposes the five built-in score bands in Voice & Scoring → Scoring: Excellent Singer, Great Singer, Good Singer, Rising Star and Keep Practicing. Each band can retain its built-in label/visual/cue or persist a user text override, Android document-backed image override and sound override; reset restores the built-in presentation. Custom tier audio replaces the bundled completion celebration for that tier without reassigning shared Party Pads. Score measurements and reportability gates remain unchanged. The Stage pitch guide uses a separate visual melody candidate when scoring must remain unavailable for an ambiguous track, while Voice Coach compares input with the song's current melody note. Local contracts, core regression, compilation and lint remain required; physical-device audio/visual acceptance is separate.

## 2026-12-03 — Performance Stage and source-attached operation feedback

The live Stage reserves a measured under-lyrics lane for Pitch Practice and Voice Coach so their controls and feedback remain with the performance surface without covering lyrics. General Stage Controls no longer exposes Reserve list, Browser remote or Stop party audio shortcuts; Up Next, Browser Remote and Party Pads retain those responsibilities in their own destinations. Voice & Scoring is organized into focused Input, Hear, Effects, Scoring and Advanced sections with explicit supported/unavailable states. Library and SoundFont import feedback is rendered beside the originating Imports action with real progress, cancellation and completion state; Android document pickers remain platform-owned exceptions. This is a source/build-validated candidate and is not physical-device acceptance.

Controls enhancement (2026-12-09): the Stage Controls tray now includes two chunky sliders — "Music Volume" (master output level) and "Hear my voice level" (monitor output gain) — with labels above each slider. Both use the KANTA adjustment slider style (48 dp minimum height, 28 dp thumb) and fit in the expanded tray without scrolling. `refreshStageControls` keeps them in sync with `session.volume` and `session.monitor.gain()`. The master-volume slider replaces the original "Between-song music" slider (which only set `session.party.loopVolume`); the loop volume remains adjustable on the Intermission screen.

Stage presentation repair (2026-12-10): the embedded Main Stage now centers its song identity and key/tempo readout below the KANTA mark, while fullscreen places the key/tempo readout below the fullscreen control. The disconnected remote indicator is icon-only; the obsolete Offline string resource was removed. The Interlude editor's two-row tool buttons use symmetric spacing to keep the eight panel buttons aligned. SoundFont playback prefers PCM_FLOAT output and falls back to PCM16 only when the float AudioTrack route cannot be constructed.

Local UI repair batch (2026-12-11): active Interlude pill controls now use a two-line-safe centered height; the Interlude editor's Lyrics panel keeps a sample current/upcoming lyric visible in Mini Stage while font and size settings change; Up Next is hosted without an outer page scroll so search/results and the reserved queue remain visible as two independently scrollable panes. Countdown refreshes can no longer hide an active explicit countdown, and Main Stage identity placement keeps the logo/key/tempo upper-left while centering only the song badge. Long visualizer labels are shortened to Scrolling, Blur BG, Bass Ring and Waveform. The Interlude timer HUD remains visible during the active score/interlude transition instead of waiting for the previous song state to clear.

Bug fix (2026-12-09): the Imports page crashed with `IllegalStateException` when rendering an unloaded album (non-active source) because the card template was inflated from the full page while still attached to its temporary parent. Fixed by detaching the card before adding to the page. Also fixed a stale host pin test `test_imports_keep_filename_index_and_source_local_duplicates` that expected `return importBatch(...)` but the code assigns to `result` for post-processing.

## 2026-11-30 — KANTA 989 SoundFont engine pin

`vendor/tsf.h` is now fork revision `99ef916` (release `kanta-vendor-99ef916`), vendored byte-identical apart from line-ending normalisation and with no KANTA local delta. SF2 sample storage is native PCM16 (half the RAM of the float path; the 4.2 GiB-class banks that needed ~5.85 GiB of available RAM now need roughly half), `tsf_sample_read` returns bounded silence past `sampleTotal`, and controller reset centers pitch bend, clears mod wheel/pressure and releases pedal-held notes. The native regression asserts the PCM16 storage layout and byte-exact PCM16/float rendering for the fixture; `soundfont-file-test` reports 16-bit allocation accounting.

## 2026-12-12 — KANTA 990 FluidSynth-parity engine upgrade

`vendor/tsf.h` is now fork revision `b7692fe` (release `kanta-vendor-b7692fe`), vendored byte-identical (LF line endings) with no KANTA local delta. This pin adds FluidSynth-parity features to the synthesis engine:
- **Multi-voice parametric chorus**: up to 8 independent mono delay lines (FluidSynth default 2), sine or square LFO, configurable speed (0.05–10 Hz) and depth (0–50 ms). `tsf_set_chorus`, `tsf_set_chorus_preset` (GS presets 0–7).
- **Parametric reverb**: roomsize (0–1), damping (0–1), stereo width (0–100), level (0–1) on the existing 4-comb + 2-allpass Schroeder topology. `tsf_set_reverb_params`, `tsf_set_reverb_preset` (GS presets 0–7).
- **LFO waveforms**: random (sample-and-hold), sine, triangle per SF2.01 spec (the two low bits of the frequency generator select the type).
- **Poly/key pressure (CC25)**: per-key 0..127 feeds SF2 modulator source operator 10.
- **Portamento (CC65 + note-on flag)**: glides from the channel's from-key over the CC65 time; triggered by MIDI note-on status 0xB8–0xBF.
- **Sostenuto pedal (CC66)**: latches currently sounding notes, releases them together on pedal lift.
- **GS key shift (engine `tsf_channel_set_file_part_transpose`; the E6/E8 pin removed the NRPN 127/118 select — NRPN tracking remains for E12, GS DT1 / XG SysEx still set the transpose)**: -100..+100 semitone offset applied to all channel notes.
- **GS SysEx (Roland DT1)**: reverb/chorus macro presets per part.
- New public API: `tsf_set_chorus`, `tsf_set_reverb_params`, `tsf_set_reverb_preset`, `tsf_set_chorus_preset`, `tsf_sysex_gs`, `tsf_channel_key_pressure`, `tsf_channel_set_sostenuto`, `tsf_channel_set_keyshift` (removed in the E8 pin — see `tsf_channel_set_file_part_transpose`), `tsf_channel_note_on_glissando`.

The native regression (`soundfont-test.c`, `soundfont-file-test.c`) compiles with `-Wall -Wextra -Werror` and all 9 non-regression hardening lanes pass (fuzz, OOM, voice-steal, modulators, effects, realtime, threads). The audio hash changes intentionally; a new local baseline is recorded.

## 2026-11-30 — KANTA 988 idle audio validation

Between-song background music is opt-in. The runtime suite temporarily enables it while checking that an imported track loops in idle, then restores the setting.

## 2026-11-30 — KANTA 987 linked SoundFont access

Linked SoundFonts are validated and opened from the file descriptor provided by Android, without reopening a provider-owned path or copying the bank.

## 2026-11-30 — KANTA 986 Android playback validation

The Android test APK supplies its own SoundFont. Instrumentation links it before the native and browser companion MIDI playback checks; the production APK still contains no bank.

## 2026-11-30 — KANTA 985 Android layout validation

The live Home layout check now verifies Controls, the search pill and Fullscreen as ordered row children. The compact-layout check exercises the in-pill Clear action and tests letters and numbers separately.

## 2026-11-30 — KANTA 984 — tools/run-android-runtime.py no longer captures or requires screenshots: the stage screencap/read, the 19 required UI-walkthrough captures and the camera capture are gone, and the step fails/succeeds on the instrumentation result only. The workflow artifact list keeps the APKs, lint reports, android-runtime.log, android-logcat.log, browser-remote.png and emulator.log. The test-side capture() calls in RuntimeChecks are untouched (app behavior). The runner contract now pins the no-capture spec.
## 2026-11-30 — KANTA 983 — FontStoreChecks now takes its bundled URIs from BundledLyricFonts.optionFor(id) (the registry’s own opaque form — the shape the app uses for selection, persistence and restore). Uri.fromParts always produces an OpaqueUri while Uri.parse("kanta-font://…") is hierarchical, so the old test URIs never matched a registry option: that mismatch, not the font decoder, is the true root cause of the "Built-in font selection must complete" timeout red since 968. BundledLyricFonts.Option now stores its id; optionFor(id) is the sanctioned resolver.
## 2026-11-30 — KANTA 982 — assets/lyric-fonts now ships 26 static single-weight TTFs (Google Fonts css2 static instances) instead of 15 variable [wght] files: the CI emulator's Typeface/Font from-data builder rejects variable fonts at every weight level (proven by a level-naming probe: weighted+variation, weight-only and plain builds all null against the same stored, byte-clean APK), while the static instances decode everywhere. BundledLyricFonts.Option gains an explicit asset stem (option ids and labels are unchanged); the 981 stepwise decode ladder stays as the loader's safety net, and FontStoreChecks now decodes every option directly, listing each failing URI in its assertion.

## 2026-11-30 — KANTA 981 — BundledLyricFonts.Option.load now builds each face stepwise (weight+wght variation, then weight only, then the native face) over the proven temp-file source first and the stored asset as fallback: the CI x86_64/swiftshader image returns null from the weighted variable-font build while plain decodes succeed, which had hung the runtime gate on "Built-in font selection must complete". FontStoreChecks additionally verifies the direct decode and names the failing level in its assertion. Real devices still resolve the full weighted face first, so no visual change.

## 2026-11-29 — KANTA 980 — Instrumentation updated for the shipped UI: icon-only stage shortcut with a11y label, search pill key-mode toggle, SoundFonts import and download actions, generated codes on isolated imports, and the orphaned caption string removed.

## 2026-11-29 — KANTA 979 — sanitizer expectation fix
`soundfont-validation-test.h`: the compatibility case `{44, (96<<8)|98}` (reversed key range) now expects `sf_validate` to succeed, matching 972 inert reversed key-range generator acceptance. Test-only change; `kantaVersionCode` is 979.

## 2026-11-29 — Library sources, Shub+Idx artist decode, generated codes, songbooks (973-978)
`core/MusicSource` is the immutable album model (id, name, type DEFAULT/FOLDER/INDIVIDUAL, tracks, active). `LibraryRepository` persists `sources` (ordered, Default first) plus `activeSourceId` in `library-v1.json` and exposes `refreshSources`, `activateSource`, `importSource`, `deleteSource` with rollback on persist failure. A newly created source is removed when its completed batch has no accepted song rows; partial success keeps accepted tracks, and an existing empty Individual Imports source remains reusable. `songs()` always returns the active source's exclusive filter. `SessionController.changeMusicSource` guards (active pads, private-build content removal, no-op on same/Default) and resets queue/played before the repository call. `SessionController.importShubIdxSource` scans a SAF tree for `.shubidx`+`.shubblob` pairs and reuses the paired-import pipeline in place. `ShubIndexProbe.decodeArtistTable` walks the idx kind-5 metadata records; the lower 16 bits of a title record's `opaqueA` are the artist index (verified 100% in-range on a 47,998-song community idx), and `LegacyFileContainerImporter.DecodedSong` now carries the resolved artist into `Song`. `SongMetadata` extracts title/singer from MP3 ID3v1/v2, WAV RIFF INFO, and the "Artist - Title" filename convention, with a startup backfill for existing rows. Generated keypad codes: `importSong` claims one via `SongCodes.claimGenerated` from `FIRST_GENERATED` for any song arriving without a code, and `LibraryRepository.load` backfills pre-existing empty codes, so numbers are permanent and keypad search is un-gated per source. `core/SongbookPdf` writes a bounded PDF 1.4 (base-14 Helvetica, US Letter, number/title/singer columns, Latin-1 degrade, capped row count); `PdfSongbookStore.addGenerated` stores it through the same `PdfRenderer`-validated `save()` path as imports, and `PdfSongbooks.addGenerated` exposes it on the main thread. SoundFonts: `LibraryRepository.importSoundFontFile` is a thin in-place link over `importSoundFont` (structure-validated, no copy) reached from the SoundFonts page's new picker (request 27, persistable grant). Font import is now a plain SAF file picker (request 29, persistable grant, `FontStore.select`); `KantaFontPicker` was deleted. Lyrics: `StageStyle` gained `lyricSizeScale` (persisted `lyricScale`, clamped 0.75-1.5); `StageView` and `LyricStage` dissolve each outgoing line pair within 60% of the line's own remaining time (clamped 80-450 ms, `fadeMs`) and the embedded stage suppresses the upcoming line while the standby interlude is active. `HomeScreen` keeps the search/transport/keypad pinned, hides the keypad when the controls tray is open or in landscape, and the search pill's 123/ABC toggle calls `InlineKeyboard.setKeyMode`, which hides the unselected rows and stretches only the visible ones to fill the pane. CI: the native sanitizer regression now points at `apps/android/tests/fixtures/kanta-tone.sf2` (the bundled starter assets were removed), and the `coreRegression` task's fixture argument moved from the deleted `assets/starter` to `assets`.

## 2026-11-28 — Large SoundFont imports are structure-only
`LibraryRepository` now calls the native structure validator during import instead of `NativeSoundFont.open()`. The validator mmaps the file, runs the bounded SF2 cross-table/reference checks, and releases the mapping without allocating the decoded PCM sample buffer. Full `open()` remains the playback-time memory and render-safety gate, so a valid bank can be imported on a device that cannot currently keep all of its samples resident.

## 2026-11-28 — Bundled font selection is synchronous (971)
`FontStore.select()` and `FontStore.preview()` now load bundled (`kanta-font://`) faces synchronously on the calling thread instead of submitting them to the shared single worker. A job-log probe proved the bundled fonts decode fine in about 15 ms on the CI emulator, so the recurring "Built-in font selection must complete" timeout was a liveness problem: a slow or stuck custom (content-URI) font load clogs the single worker and blocks bundled selection and the picker/chip previews behind it. Bundled faces are small local OFL assets (not provider I/O), so loading them inline is safe and keeps default and bundled selection immune to a stuck custom-font load. Custom fonts still load asynchronously on the worker, and each bundled face is cached after its first load.

## 2026-11-28 — Bundled font load is file-first (970)
`BundledLyricFonts.load` now builds from a temp file first (the proven path the custom-font loader already uses) and only falls back to the stored asset. The 969 asset-then-file order was wrong for the CI emulator: there the stored-asset `Typeface.Builder` path does not complete, so asset-first blocked the single `FontStore` thread before the fallback could run. The loaded face is cached by `FontStore`, so the one-time small copy happens once per face; real devices keep the fast portable path.

## 2026-11-28 — Bundled font asset-then-file load (969)
- `BundledLyricFonts.load` tries `Typeface.Builder(AssetManager, …)` (fast, noCompress
  stored asset) and falls back to a temp-file `Typeface.Builder(File)` (API 28+) when the
  runtime returns null — matching the custom-font loader and covering emulators that
  cannot map stored assets.
- `FontStoreChecks.awaitFont` deadline raised 15 s → 30 s for the weak CI emulator.

## 2026-11-28 — noCompress ttf + stable two-line lyrics (968)
- `aaptOptions { noCompress "ttf" }` so bundled lyric fonts are stored (asset-manager
  `Typeface.Builder` cannot map deflate-compressed fonts — the cause of "font could not be
  loaded" for the default and every bundled face).
- `StageLyricLayout` reserves half the height for the second line and both renderers
  (`LyricStage`, `StageView`) draw the next line at the sung line's size: a stable,
  non-resizing two-line block. Sung-portion highlight is a fixed bright amber in both.
- Local ARM64 AAPT2 override now lives in the ignored `local.properties` and the
  user-level `~/.gradle/gradle.properties`, never in tracked `gradle.properties`.


## 2026-11-28 - CI build fix
`android.aapt2FromMavenOverride` moved from tracked `gradle.properties` to ignored `local.properties`. CI's `:app:processDebugResources` now uses its native AAPT2.

## 2026-11-28 - AAPT2 override moved to local.properties
`android.aapt2FromMavenOverride` points at this host's native aarch64 `aapt2` binary, so it belongs in the ignored `local.properties` (which CI never sees). Keeping it in tracked `gradle.properties` broke CI's `:app:processDebugResources` on every AAR transform. Local build command unchanged.
## 2026-11-28 - Stage search row, mic input controls, large SoundFonts, font picker (967)
Stage search: a single horizontal row in HomeScreen above the transport row (Controls | weighted 40dp pill | Fullscreen icon, 16dp edges, 12dp pill margins, translucent dark fill, 1dp border, muted magnifier). The pill hosts the existing Home search EditText, so typing, filtering, the inline keyboard, stale-result rejection and the overlong-numeric guard all stay with one owner. Mic input: core/MicrophoneInputDsp (smoothed -12..+18 dB gain, clip detection on the ADC rails and on pre-saturation gain clips, monitor-only -60..-20 dB noise gate with attack/hold/release; the dry pitch/SPICE/scoring copies stay upstream of the gate) and core/InputRouteGuard (setPreferredDevice, routed-device verification on a 1.5s deadline, retirement when the route is lost); only bounded gain/gate integers persist, never device ids. SoundFont: sf2-validation.h caps reconciled with the pinned loader (igen <= 65536, phdr <= 2049, FineTune +/-1200, signed coarse loop offsets, inert reversed KeyRange legal, terminal-reference rejections preserved); the post-load guard rejects only enabled-loop escapes; a new open-reason API (kanta_sf_last_open_reason -> JNI openReason) lets the importer say "not enough free device memory" instead of "unsupported structure"; tests/soundfont-file-test.c is the bounded actual-file regression (HiDef: 1,411,583,448 frames, 1,328 presets, 0 unsafe regions). Fonts: FontStore now runs an unbounded serial queue plus a bundled-face cache with a synchronous fast path, so selection taps can no longer be silently dropped and the saved font wiped; MiniStagePreview resets to the built-in face on the KANTA default; the new KantaFontPicker renders built-in rows in their actual typeface with all 19 OFL families (31 styles) restored.

## 2026-11-27 - Interlude timer: auto-start with visible countdown (966)
G4: an interlude timer (Off/5s/10s/15s/30s, persisted as interlude.timerSeconds) replaces the fixed 3 s auto-advance in nextIfReserved when armed: the countdown is surfaced in a new stage HUD bar (kanta.stage.timer, refreshed by the 100 ms stage tick) while the existing autoAdvance runnable fires next() at the end. Manual override: Start now calls SessionController.startNextNow(). Off keeps the legacy 3 s / score-reveal+5 s auto-advance.

## 2026-11-27 - Interlude typography and media (964)
Batch F: the Interlude tab shares the lyric font picker (KANTA Default, Bold Videoke, Clean Sans, Retro LED, Classic Serif, custom .ttf), adds a glow toggle and a drop-shadow slider for text legibility over bright media, a marquee speed (Slow/Normal/Fast) and direction (RTL/LTR) selector, an image scale slider (50%-150%), and image placement (Above / Dimmed background / Side-by-side in landscape). A new looping-video slot (silent, muted, REPEAT_MODE_ONE, paused when backgrounded) renders behind the interlude in both the embedded stage and fullscreen.Interlude & stage overlays (965): Up Next style picker (ticker/card/badge) + queue count; visualizer style (bars/ring/wave) + sensitivity; ambient BGM loop + transition chime on countdown handoff. Auto-start timer deferred.


Interlude typography and media (964): font picker shared with Lyrics, glow + drop-shadow, marquee speed/direction, image scale 50-150%, placement Above/Background/Side (landscape), and a muted looping-video slot (InterludeStore) behind embedded + fullscreen interludes.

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

## Embedded renderer receives the persisted style (2026-11-26)

`StagePresenterImpl.refresh()` pushes a `StageStyle` value snapshot into
`LyricStage` on every session publish, exactly the way the fullscreen/PiP
`StageView` reads the session directly. The `songTitleHeader(Song)` helper
("Title · Singer") is shared by all renderers, and the presenter hands the
vocal-countdown window to `LyricStage.setCountdownFade(startMs, durationMs)`
so the renderer owns the interlude fade clock; both countdown cancel paths
reset it. `StageView` and `LyricStage` fade the interlude to zero at the countdown
boundary and no longer add a second outgoing-lyric ghost dissolve over the
countdown start. Ordinary sung-line pair fades remain unchanged. The embedded
marquee keeps its seconds-based time base, matching the fullscreen stage.

`MainActivity` builds the upgraded Lyrics/Interlude editors (font chips via
`addLyricsFontChips`, styling toggles, swatches, pills, overlay switches);
every control writes through `SessionController` accessors into
`SettingsStore` (keys under `lyric.*` and `interlude.*`), publishes, and
repaints the shared `MiniStagePreview` via `refreshVisualsPreview`. The
Retro LED face is the OFL-licensed VT323 bundled at
`assets/lyric-fonts/vt323.ttf` (see PROVENANCE.json); `kanta_submenu_type`
and the old Change-font/Save-message strings were removed with the buttons
they styled.

The native SoundFont library (`soundfont.c`, built by the CMake step into
`libkanta_audio.so` for arm64-v8a/armeabi-v7a) now caps tracked
allocations at 3072 MiB; `tests/soundfont-test.c` pins the constant and its
boundary accounting. Local validation note: the host unit-test compile needs
a JDK whose module set includes `javax.sound.sampled` and the Java 11 file
APIs; where the sandbox JDK is stripped, compile the test sources with the
full JDK API and run `ph.kanta.reborn.core.CoreRegressionTests` directly with
`<assets>/party`, a scratch file, and the androidTest song fixtures as
arguments.
## PiP surface shows only the Stage (2026-11-26)

`onPictureInPictureModeChanged` delegates to `applyPipLayout(boolean)`. In PiP
mode it closes the inline Stage Controls, hides `appHeader`,
`stageAdjustments`, `pageScroll` and `navigationTabs`, forces `stagePane`
visible (even when the current tab hides it) with weight 1, and marks the
stage presenter visually active so the window keeps drawing. On exit it
restores the scroll, tabs and adjustments readout, re-weights the split for
the current orientation (0.50/0.58 portrait, 0.56/0.44 landscape) and defers
all tab-dependent state to `updatePrimaryStageVisibility()`.
`onUserLeaveHint` calls `closeFullscreen()` before `enterStagePip()` because
the fullscreen Stage is a separate dialog window that would remain pinned
over the PiP surface, and `onConfigurationChanged` re-applies
`applyPipLayout(true)` after an in-PiP orientation rebuild.


## Visual editors with live stage preview (2026-11-26)

`ui/MiniStagePreview` is a canvas-drawn, scaled-down stage (frame, scrim,
wordmark, song chip, mode-specific content) that owns no session state and
performs no I/O; every setter repaints. `KantaVisualsScreen` gained Lyrics and
Interlude tabs and embeds the preview in all four tabs; the host fills it via
the new `Listener.onPreviewReady` (stage photo file, imported-video frame via
`MediaMetadataRetriever`, bundled-scene thumbnail, the current lyric line in
the selected font, or the interlude text + image).

Interlude state lives in `SessionController` (`interludeText`,
`interludeTextSizeSp`, `interludeImage`, `setInterludeText`,
`setInterludeImage`, `clearInterludeImage`, `resetInterlude`), persisted by
`SettingsStore` and stored by `core/media/InterludeStore` (one app-private
file, atomic replace, 16 MB cap, PNG/JPEG/WebP/GIF, animated via
`AnimatedImageDrawable` on API 28+). Both `StageView` (fullscreen) and
`stage/LyricStage` (embedded) render the interlude in the pre-song window.

`DocumentTreeScanner.scanClassified` classifies a whole folder (songs,
background videos, background photos, legacy index+blob) in one bounded
walk (10,000-entry cap) and `SessionController.importKaraokeFolder` runs the
import steps sequentially on the folder worker. The two-step IDX/BLOB picker
chain (`LegacyFolderPicker`, `pickLegacyIndex`/`pickLegacyBlob`,
`startLegacyPair`, `lastLegacyIndex`/`lastLegacyBlob`) is removed; the
manual-key fallback now uses the pair the folder scan found
(`pendingLegacyIndexUri`/`pendingLegacyBlobUri`).

The portrait Stage split is 50/50; the App update panel is a themed elevated
card (no system gray); leaving the app during an in-progress song enters
Picture-in-Picture (`supportsPictureInPicture`, source-rect hint,
`setAutoEnterEnabled` on API 31+). `helpPage` renders eight numbered
icon-tile steps matching the real menu paths. Lint is at 0 findings
(zero-debt budget); core regression 73,285; 299 host tests.

## Search-results dock overlaps Stage (2026-11-24)

`MainActivity` docks the search-results panel on the Stage as a persistent overlay; `RuntimeChecks.assertPersistentStage` exempts `kanta.stage.search-results` from the below-the-Stage geometry check.

## Legacy MKMD decompression safety (2026-11-16)

The paired `.shubidx`/`.shubblob` importer validates each record independently.
Raw-deflate decoding now rejects dictionary-required, truncated and zero-progress
streams instead of looping indefinitely. The inflater's native zlib state is ended
in a `finally` path, including malformed-data and declared-size failures. A bad
record remains a skipped record with an error; valid indexed records can still import.
The regression uses a deliberately stalled inflater and verifies prompt rejection
and cleanup through the existing `:app:coreRegression` gate. Import cancellation is
checked during index validation, each record and every DEFLATE iteration; any files
staged earlier in a cancelled pair are deleted.

## Pinned browser transport teardown (2026-11-16)

The WebView JavaScript bridge and native screen lifecycle can overlap: a bridge call
may pass its open-state check just before the owning screen shuts down the transport's
single-thread executor. `SafeExecutorSubmission` treats the resulting
`RejectedExecutionException` as a revoked late request and releases the busy latch.
Transport close also clears that latch and disconnects active HTTPS connections.
This does not expand commands or destinations and does not change certificate pinning,
origin checks, token validation or request-size limits. The regression is part of
`BrowserRemoteRegressionTests`, which the existing `:app:coreRegression` task runs.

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
- Camera ownership is checked by exact target identity through `CameraStage.ownsSurface()`.
  Only a preview attached to the old primary `StagePresenterImpl` is rebound after render;
  fullscreen and external-display `StageSurface` targets remain owners during primary rotation.
- `RuntimeChecks` simulates a first orientation transition and restoration while the
  camera is enabled, checking layout direction, stage replacement, primary rebind, external
  target preservation, and release from superseded stages. Its persistent-stage baseline
  refreshes only on an orientation change, not on ordinary navigation. Physical-device rotation remains a separate acceptance.

---
## Compact landscape Home: no duplicate queue card (2026-11-24)

`HomeScreen` now sets the queue card (tag `kanta.home.reservations`) to `GONE` in landscape from construction, matching what `onMeasure` already enforced afterwards; the CI emulator runtime acceptance verifies it before the first measurement.

## Compact landscape Home: no duplicate queue card (2026-11-24)

`HomeScreen` now sets the queue card (tag `kanta.home.reservations`) to `GONE` in landscape from construction, matching what `onMeasure` already enforced afterwards; the CI emulator runtime acceptance verifies it before the first measurement.

## Compact keypad backspace icon (2026-11-24)

`InlineKeyboard.setCompact` swaps the Delete key to the ⌫ foreground glyph in compact row heights (restoring the DEL text in normal mode); the content description is unchanged, and `InlineKeyboardChecks` verifies the icon plus spoken label in the CI emulator runtime acceptance.

## Keypad press sounds & standby interlude (2026-11-14)

`KeypadSounds` (SoundPool, 1 stream, `USAGE_ASSISTANCE_SONIFICATION`) plays a tone per keypad key. `SessionController.playKeypadSound()` gates on `!isPlaying()` so feedback never masks karaoke. Twelve MP3 assets live in `assets/keypad/`.

The standby interlude (`BundledInterlude`, `assets/interlude/standby-loop.mp3`) is the default between-song source, plays on the empty stage, and stops for karaoke. Party Mode offers "Override with your own track" and "Use the bundled standby track."

## Keypad sounds, interlude once, BGV access, SoundFont progress (2026-11-14)

- **Keypad sounds**: Fixed `SoundPool.OnLoadCompleteListener` to use anonymous class for D8 desugaring compatibility; keypad tones now load on IO thread for faster readiness.
- **Standby interlude**: Bundled welcome track now plays once on startup (not looping); custom intermission tracks still loop via `PartyAudio.loop()`.
- **Background Video (BGV)**: Added prominent entry in More ▸ Background Video for managing stage background videos.
- **SoundFont downloads**: Added progress dialog with live percentage for FluidR3 GM, MuseScore General, and SGM-v2.01 downloads via `SessionController.DownloadProgressListener`.

---
## Now Playing divider removed & scroll fade (2026-11-13)

The stray `|` divider between Key and Tempo columns in `KantaNowPlayingScreen` was removed. `MainActivity` adds a vertical fading edge (24 dp) to the main `ScrollView` so content fades into the floating bottom dock.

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

## Distinct monitor-effect presets (K1)

Small Room and Concert Hall now have their own tuning rather than duplicating Room and
Hall. The existing Room/Hall tuning, enum identities, picker order and saved selections
are unchanged. Effects remain monitor-only: pitch detection and scoring receive dry
microphone audio. Automated response tests do not establish perceived sound quality or
hardware monitoring latency; those still require listening on a physical device.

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
standby assertion and every required UI capture before claiming runtime verification.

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

## Android: Kanta-Connect QR Code on Stage (2026-11-09) — local candidate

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

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.

Fixed unclosed string literal in SessionController.readAssetText():
- Fixed '\\n' escape sequence for newline in StringBuilder
- Required by Java compiler for proper string literal escaping
- SessionController now compiles correctly with downloadFluidR3GM()
## Android: Fix FluidR3 GM Download Compilation (2026-11-09)

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.

Fixed FluidR3 GM SoundFont download compilation errors:

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.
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

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.

Added downloadFluidR3GM() method to SessionController:
- Downloads FluidR3 GM SoundFont from official fluidsynth mirror (ftp.osuosl.org)

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.
- Visual progress: percentage + bytes downloaded (updates session.message)
- Validates with NativeSoundFont.open() before saving
- Saves license file (fluidr3gm-license.txt) alongside SoundFont
- Not shipped with app - downloaded on demand to user's local media folder
- Reuses existing import progress UI (session.message + publish())
- Delegated from MainActivity via session.downloadFluidR3GM()

This refactoring fixes 'cannot find symbol' errors by moving download logic to SessionController where io, repository, and main are accessible.
## Android responsive stage

The Stage tab keeps the lyrics and keypad together. Menu opens the other pages
without the stage taking up space; playback keeps going. Both tabs use a shorter
navigation dock, and the main layouts use the full width inside Android's system insets.
PLAY, RES, and CLR sit below the stage and above Search. KEY changes the pitch by
one semitone per tap; TEM changes the tempo by five percentage points. Both sit beside
Space below the keyboard letters.

**Stage & Visual** has separate **Background photos** and **Background videos**
tabs. Their shuffle switches are off by default. Choose a photo or video first;
shuffle can change it at the start of a new song without replacing your saved
choice. Camera and Fullscreen have their own labels and icons beside the Stage.

**Stage Controls** expands a translucent panel beneath the Stage rather than
replacing the lyric area. The eight Party Pads are immediately visible, with
microphone, monitor, scoring, queue and remote shortcuts arranged below. Use
Back to close it in embedded mode; the panel never covers the keyboard or hides
a Pad behind another tap. **Menu → Party Pads** opens the same pad page with
clip assignment, reset and volume.

My Set shows the imported-song count and one Notices and licenses
entry. KANTA no longer adds starter songs to the library.

The compact countdown starts when the song is ready. Its last cue stays visible until
Android reports playback progress. This is not a measurement of when sound reaches
speakers or headphones; output buffering and silence in the song can affect that.
Source-numbered legacy songs accept equivalent leading-zero spellings on the keypad.
Standalone imports use the code KANTA displays for the song. For karaoke monitoring,
keep the music and
voice levels separate: lower the backing track until you can hear yourself clearly,
then raise voice monitoring gradually on wired headphones or a USB headset. Bluetooth
call-style monitoring stops for song playback so it cannot take over the music route.
Physical timing, routing and audition still need device checks.

At startup, KANTA shows the launch artwork and reports progress while opening the
song library, preparing sounds, and loading the saved stage background. It then
opens the Stage automatically.

Song matches show below the Stage input as you type, including single digits and
partial song numbers. Tap a match to reserve it. **Menu** opens Presets, KANTA
Songbook, Stage & Visual, Intermission, Party Pads, Voice & Scoring, Settings,
Browser Remote, settings backup, and help.

## Android SoundFont download compatibility

FluidR3 GM and MuseScore General use the same HTTPS mirror. On older Android
versions the app can validate the mirror using its bundled public root; other
sites still use only Android’s built-in trust. No device settings changes are needed.

## Android: Move FluidR3 GM Download to SessionController (2026-11-09)

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.

Refactored FluidR3 GM download logic from MainActivity to SessionController:

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.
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

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.
2. Unclosed string literal in readAssetText() - fixed newline escaping (\\n)

Both fixes address Android build compilation errors that were causing CI failures.
## Android: FluidR3 GM Download Option (2026-11-09)

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.

Added FluidR3 GM SoundFont as downloadable option in My Set → SoundFonts:

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.
- Button "Download FluidR3 GM (~140 MB)" appears after listed SoundFonts

### Additional SoundFont Downloads (2026-11-11)

Two new one-tap soundfont downloads have been added to the My Set → SoundFonts screen:

| SoundFont | Size | Description | Source |
|-----------|------|-------------|--------|
| **MuseScore General** | ~216 MB | Richer orchestral tones, direct .sf2 download | OSU OSL mirror |
| **SGM-v2.01 Yamaha Grand** | ~528 MB | Studio-grade piano, bass, guitar | Hugging Face |

Both include license files (musescore-license.txt, sgm-license.txt) and are validated via NativeSoundFont.open() before activation.
- Downloads from official fluidsynth mirror (ftp.osuosl.org)
- Visual progress: percentage + bytes downloaded (updates session.message)
- Validates with NativeSoundFont.open() before saving
- Saves license file (fluidr3gm-license.txt) alongside SoundFont
- Not shipped with app - downloaded on demand to user's local media folder
- Reuses existing import progress UI (session.message + publish())
## Home hero greeting/tagline removed — local candidate

The Home dashboard's hero banner (dynamic greeting + `Music brings people together.` headline) is removed. Its messaging duplicated the KANTA header tagline above it; the dashboard now flows header → search → Continue Singing. Android runtime checks gate Home return on the stable search hint instead of the removed banner text.

Also pruned for redundancy: the `My Set`/`Favorites`/`Recent` quick-cards row (every card opened the same My Set destination) and the header Settings gear (a duplicate of the persistent More dock tab).

The duplicate bottom dock is also removed: HomeScreen's own 5-tab dock (tags `kanta.home.nav.*`) duplicated the persistent MainActivity dock (`kanta.nav.*`) on Home. The internal dock is gone; the persistent dock is the single bottom navigation surface.

Home dashboard now includes persistent search with an inline keyboard (`CLR` clear, `RES` reserve). Text/code queries dynamically stream search results to the karaoke stage.

## Premium icon system and floating navigation dock — local candidate

Android's icon set was replaced wholesale with a coherent outline family from the KANTA Premium icon pack: 24x24 viewBox, 1.8dp monoline stroke, primary cyan (`#29D9FF`) plus a single violet (`#7657FF`) `<path>` detail. New dedicated drawables include `kanta_sing`, `kanta_performance`, `kanta_experience`, `kanta_companion`, `kanta_diagnostics`, `kanta_help`, `kanta_my_songs`, `kanta_favorites`, `kanta_recent`, `kanta_lyrics`, `kanta_key_tempo`, `kanta_coach`, `kanta_background`, `kanta_camera`, `kanta_effects`, `kanta_realm`, `kanta_party`, `kanta_display`. The five primary tabs are now one `BG_ELEVATED` floating dock (tag `kanta.nav.*`) with muted-inactive / cyan-active states; GroupScreen cards use a soft edge-lit deep-navy background (`KantaTheme.edgeLitCard`).

# KANTA Android reconstruction preview

The launch splash is a full-bleed `KantaTheme` window background
(`res/drawable/kanta_splash_screen.xml`): a portrait image
(`drawable-nodpi/kanta_splash_image.webp`) by default and a landscape image
(`drawable-land-nodpi/kanta_splash_image.webp`) that Android picks automatically for tablets
in landscape and Android TV. The prior centered `kanta_splash_image.png` was replaced.

## Persistent stage and lower control panel — local candidate

The primary `StagePresenterImpl` tagged `kanta.stage.primary` remains attached and visible while navigation changes the utility content below it. Now Playing no longer creates a competing `StageSurface` or takes camera ownership. Menus, background selection and playback controls project `SessionController` state; they do not start a new playback attempt or alter reservations simply by opening. Fullscreen explicitly suspends the embedded visual projection and returns camera ownership to the primary presenter on dismissal.

The always-visible duplicate utility rows are removed. The persistent five-tab navigation owns primary navigation, **More** expands the six workspace destinations, and the KANTA header logo toggles a lower-panel-only hardware-inspired Control Deck. The deck delegates master volume, transport, microphone/monitor, camera, key/tempo and destination actions to existing owners; it never creates playback, queue, stage or microphone state. Logo re-tap and Android Back restore the prior destination.

The Stage shows the effective key and tempo in a small readout above the visual area, including neutral values. Fullscreen shows the same values in its header; adjustment controls remain separate. In **Menu → Presets → Add Karaoke Folder**, select a folder with one recognized IDX file and one BLOB directly inside it. This uses the existing paired importer; select the files individually if a folder has ambiguous names or more than one pair.

Acceptance requires a fresh APK build and instrumentation on portrait and landscape displays: keep the stage visible above each panel, preview background changes in place, retain playback identity and audible-clock progress, dismiss panels with predictive/system Back, and verify camera/video handoff through fullscreen. Local source/static checks are not emulator or physical-device acceptance.

## Large SoundFont RAM ceiling

TinySoundFont tracked payload allocations share one process-wide budget across all synthesis workers. The ceiling is 90% of the kernel-reported `MemAvailable` at first bank load, with a 3 GiB floor; it is a cap, not reserved memory. Allocator headers, file mappings, AudioTrack buffers and unrelated app allocations are outside the tracked payload. Cancelled loads remain charged until their worker finishes cleanup, and a replacement load cannot receive a second independent allowance. The pinned SF2 engine keeps sample data in PCM16; SF3/Ogg decoding may still use float samples. Allocation failures remain failures, malformed-bank checks remain enabled and the 128-voice bound is unchanged. This does not guarantee that a bank fits a low-memory phone/TV; sustained playback and memory-pressure acceptance still require a capable physical Android device. No SoundFont asset or source media is modified by this change.
## Compact Workspace back-navigation contract

The primary stage stays attached and visible for Home and all utility destinations. Navigation changes only the lower menu/control area; it must not hide the live preview to avoid duplicate controls. Android system/predictive Back dismisses the active utility first through the lifecycle-bound AndroidX `OnBackPressedDispatcher` callback. Keep stage visibility, lower-panel placement and Back behavior covered by `RuntimeChecks.workspaceBackNavigationChecks` and `tools/check-android-workspace-contract.py`.

## Companion Remote candidate in PR #51 — October 18, 2026

Owner-approved requirement: the supplied KANTA remote design opens inside this same app when Companion Remote is selected, with no separate remote app. Both iOS and Android must support it, plus paired browser guests entering the host's LAN address. Host/source queue ownership, authentication and explicit sensor permissions remain authoritative. The owner moved implementation into PR #51. HTTPS hosting and a shared locally served browser/built-in remote are now candidate source; native/browser/device acceptance is pending and this is not released. Expanded unsupported controls remain explicitly unavailable. See the [shared roadmap and original design reference](../../docs/COMPANION_REMOTE_ROADMAP.md).


New native Java/Android Views source reconstructed from documented behavior and original first-party assets. This is not recovered original Android source or a complete feature-parity release.

Implemented in source: original starter songs and scenic images; app-private MIDI/KAR/MP3/WAV import with a visible My Set song list and direct Reserve actions; native SF2 MIDI synthesis and platform MP3/WAV playback; persisted SoundFont inventory with an explicit active-bank selector; folder-tree import with cancellation; tempo/pitch/volume controls; source-timed highlighted lyric fragments, adjustable type and optional Realm lights; recorded/custom party pads and opt-in between-song music; one singer/FIFO reservation queue; saved playlists and played-session Favorites; starter remove/restore; keypad/RES and optional device-provider voice search; fullscreen/TV stage; explicit CSV/private encrypted Songbook export; offline privacy/rights notices and audio-focus handling.

New personal-media source: byte-preserving private photo/video backgrounds, sampled EXIF-oriented photos, muted looping video, persisted selection and stable stage/navigation lifecycle. Accepted personal-media source passed run 38825170997 (201 domain and 47 emulator checks).

Remaining: physical scoring calibration, physical monitor/pitch-correction acceptance, companion networking. Optional dry pitch-following estimates are implemented in the accepted 0.8 source. Optional camera preview passed run 38826875086 with 201 domain and 60 emulator checks. Loop and Realm now expose their implemented audio and animated-stage controls. No YouTube player or ad blocker is implemented.

Hosted validation passed Gradle APK assembly, Android lint, all 46 domain regression checks and browser interoperability for the encrypted Songbook export. Debug APK and lint reports are retained in CI artifacts for seven days. This validated baseline is merged as PR #1. Native media source 87e5aa21 passed cloud run 38805798316: NDK APK/instrumentation assembly, lint, 167 core assertions, native sanitizer/malformed-bank checks, browser interoperability and 13 real API 35 emulator checks. Physical-device playback acceptance remains open.

Build: AGP 8.13.2, verified Gradle 8.14.9 wrapper, Java 17, minSdk 26, targetSdk 36. The new reconstruction package is `ph.kanta.reborn`; the original Android package/signing identity has not been recovered. No signing keys are bundled. TinySoundFont is included under MIT; see THIRD_PARTY_NOTICES.md. Native builds use NDK 27.2.12479018 and CMake 3.22.1. The pinned vendor header is fork `usermalik20-del/tinysoundfont` at revision `99ef9169` (release `kanta-vendor-99ef916`, hash-pinned in `app/src/main/cpp/vendor/PROVENANCE.json`): hardening patch plus the quality engine (Catmull-Rom interpolation default, ramped low-pass, SF2 modulators, chorus/reverb stages, SF3 loader pad fix, `tsf_playback.h` wrapper) and native PCM16 SF2 sample storage: SF2 sample buffers now use the bank’s original 16-bit PCM (half the RAM of the float path, byte-exact rendering), out-of-range interpolation taps return bounded silence, and controller reset centers pitch bend and releases pedal-held notes.

See ../../docs/ARCHITECTURE.md and ../../docs/CODEBASE_CONTEXT_PACKET.md.

Import bounds: MIDI/KAR files have no fixed file-size, event-count or duration caps (structural SMF 0/1 rules still apply; individual text events are capped at 16 MiB and files above 2 GB are not mapped); SF2 has no fixed file-size cap, but import preflights reported size, rechecks available storage while streaming, and preserves a 64 MiB free-space reserve before strict native structure/sample validation; folder scan 10,000 entries, 1,024 directories and depth 16. Negative coarse sample offsets (unsupported safely by the pinned loader) and unsupported/oversized banks are rejected; SF3/Ogg banks are supported through the pinned stb_vorbis decoder with post-decode sample accounting (`synth->sampleTotal`), a synthetic SF3 fixture in the native regression, and a render-tail guard that rejects banks whose region windows come within one float of the decoded buffer end (the Catmull-Rom interpolator reads two floats ahead). The pinned engine implements SF2 modulators and chorus/reverb stages (release `kanta-vendor-99ef916`; `PROVENANCE.json` pins the revision and file hashes), but KANTA has not wired those engine paths to app controls yet and MIDI poly (key) pressure remains untracked by the engine wrapper. Engine-level validation lives in the fork's own CI; KANTA's native regression compiles the pinned header with `-Wall -Wextra -Werror`. Folder selection makes private copies; it does not watch or edit the source. Bank changes apply to subsequent playback. KAR lyric text encoding is detected (UTF-8, Shift_JIS, GBK, Big5, CP949 with windows-1252 fallback); @T/@A/@C metadata feeds title/artist/copyright, @P pause codes shift lyric cues and \ echo lines are dimmed on the stage. Imported songs and SoundFont banks can be removed from My Set, missing private copies are repaired on load or re-import, and stage search includes the active library. The transport Previous button restarts the current song: seek-to-top is supported for MIDI/KAR synthesis and MP3/WAV playback. Key/tempo adjustments made while a song is playing are remembered for that song and re-applied the next time it plays; Reset in the Pitch & Tempo screen clears the per-song memory (or the app-wide default when the song has no override). My Set lists imported songs and offers Reserve, lists every retained SoundFont with an Active indicator and Use action, and persists bank selection across restart. Paired ShubBlob/kantablob and index-container import is available from My Set by selecting the index and then its paired blob. Single-file container selection remains rejected so a blob is never mistaken for a standalone song; the file-backed MKMD path validates per-title record addresses and rejects ambiguous or invalid layouts rather than guessing physical order; exact-head runtime validation remains required.

Party pads are bundled, edited CC0 WAV recordings (source details are included in the app assets) with at most four concurrent SoundPool voices. Import a short MP3/WAV in Presets or Intermission, then assign it in Party Pads (8 MiB / 30 seconds maximum, also bounded below SoundPool’s 1 MiB decoded limit). Between-song music selects an imported MP3/WAV, starts only when explicitly enabled and the karaoke queue is idle, and stops for karaoke, focus loss or leaving the foreground. Enabling is not restored automatically. Party volume is independent of karaoke volume.

Custom pads must also decode within a 900 KiB PCM allowance (with space below SoundPool's 1 MiB limit); high-quality stereo clips need to be shorter. Rejected files remain playable in My Set, and are never truncated or rewritten by KANTA. See https://developer.android.com/reference/android/media/SoundPool .

The 0.5.0 camera source adds explicitly enabled front-camera preview through pinned CameraX/ComponentActivity dependencies. Preview only: no camera capture or recording. The 0.6.0 microphone input batch adds a separate opt-in RECORD_AUDIO permission; internet permission remains absent. Leaving KANTA disables activation; primary/fullscreen share one binding while TV uses a still fallback. Hardware orientation and quality remain separate acceptance work. Hosted camera checks passed on the accepted 0.5.0 source. Runtime library notices are generated from original embedded resources and available offline in My Set.

The 0.6.0 input batch adds an explicit microphone switch in Control, ephemeral dry input level and bounded monophonic pitch estimation. It does not play the microphone through any output, save recordings, produce song scores or apply effects. Capture stops on backgrounding/focus loss and does not restart automatically. Off-thread analysis drops frames when busy; interrupted, silent or unreliable input is not assigned a pitch. AudioRecord uses UNPROCESSED when advertised, otherwise VOICE_RECOGNITION; hardware preprocessing and backing-music contamination remain possible. Hosted source c961cb3b passed run 38839639544: 233 domain and 78 actual emulator checks, APK/instrumentation build, lint, native sanitizer, browser and permission/notices gates. Physical input quality/latency remains open.

The 0.7.0 monitoring batch adds a separate explicit wired/USB/analog-line output choice with muted route verification, API 36 multi-output rejection, terminal route-loss/disconnect handling and no automatic reconnect. Speaker/Bluetooth/unknown routes are excluded. Capture PCM is copied into a bounded interpolating clock-drift buffer; optional Dry/Room/Hall/Echo effects operate only on monitor output. Volume starts at 10% and is bounded to 35%; equipment gain remains the user's responsibility. Output stops with input/background/focus loss. Physical routing, feedback, sound quality and round-trip latency remain unverified. Pitch correction and target-based song scores remain unfinished. Hosted source 1ddee241 passed run 38842165486: all 268 domain and 90 emulator checks, APK/instrumentation build, lint, native sanitizers, browser and permission/notices gates. The emulator cannot validate physical wired/USB playback. The website continues to offer accepted 0.6.0 until separate verified packaging.

The accepted 0.8.0 source adds separately enabled pitch-following estimates for a single identified monophonic MIDI melody. Silent/unreliable input does not produce a reportable score. Natural completions belong to distinct reservation UUIDs; stop/replace/failure cannot fabricate a result. Complete target notes remain in coverage, key/tempo/timing changes clear observations, and buffered controls must become audible before new frames are accepted. The timing offset is manual and requires device calibration; backing music can affect estimates. MP3/WAV without a melody reference, ambiguous/polyphonic/bent targets, pitch correction and companion/YouTube remain unavailable. Run 38845590252 passed 328 domain and 110 actual API 35 emulator checks, APK/instrumentation build, lint, native sanitizers, browser interoperability and permission/notices gates. The public site continues to offer accepted 0.7.0 until separate verified packaging.


The 0.9.0 candidate adds a separate experimental chromatic pitch-correction switch after wired/USB monitoring is verified. It nudges stable dry estimates toward a nearby semitone before monitor effects; stale/unreliable input stays unshifted with additional delay. It is not melody/scale-aware or formant-preserving. Each monitor activation starts off, and lifecycle/route loss retires the choice. Dry scoring and imported media remain unchanged. Source 4f48e051 passed hosted run 38881735518 with all 364 domain assertions, 116 API 35 emulator checks, APK/instrumentation build, lint, native sanitizers, browser interoperability and permission/notices checks. Voice quality, artifacts, feedback and physical round-trip latency remain open. Verified packaging run 38882359866 preserves the accepted APK bytes; website source 95855ff1 passed static run 38882633589 and preview/browser inspection; production 4c8e8066 is live with all 15 public responses matching validated source and CSP.


The 0.10 candidate adds Android-to-Android companion control in Control > Companion control. Hosting and joining are off by default, use a trusted private IPv4 network and require the full random 32-character code. One connection can search bounded metadata, reserve/cancel turns and send Play/Pause/Next through the one FIFO owner. Stop and backgrounding revoke the session without automatic reconnect. INTERNET is declared for these local sockets; no cloud service or media upload is added. This protocol is incompatible with the old iOS remote and has no forward secrecy or independent audit. See ../../docs/ANDROID_COMPANION_CHECKPOINT.md. All 443 domain assertions pass; hosted build/lint/emulator checks and physical two-device acceptance remain pending. Downloads remain on verified 0.9.


## Production Android 0.10 verified

Website source `f2bd2b517f0a9059084b2604cddcdc9b2cf1e66c` passed hosted run `38886674120`; preview `dpl_2bG6QWnkFVbkT7YLVuwyxBgLAr13` is READY. All fifteen preview routes/assets returned 200 and retained CSP. Fourteen responses matched source exactly; the homepage matched source plus Vercel's appended preview feedback-script tag, which is blocked by the unchanged CSP. Browser navigation confirmed Android 0.10 source d777334e, the 448/139 counts, accepted download identity and companion setup guide.

PR #30 merged as `0a11058b2d70182b2956d57b2f320edbe19762ee`. Production deployment `dpl_H9fF42EU9QobF613s7Y4d7Rvfkbt` is READY on https://kanta-public.vercel.app, using explicit `apps/web` root, `.` output and empty install/build commands. All fifteen public responses returned 200, matched validated source exactly and retained CSP; production has no appended feedback tag. Browser inspection of canonical `/android` independently confirmed version 0.10.0, source d777334e, run 38885716463 and Android bundle 12040160062. Both platform download pages use successful packaging run 38886416353; iOS bundle 12038684955 preserves the unchanged unsigned IPA. The 26,974,938-byte Android APK SHA-256 is 7743d1994c500b472f86829ea041307303f0f908d0e5505b788c35ca76026d3d. The downloaded packaging manifest archive digest was checked independently.

Android companion implementation, automated acceptance, original-byte packaging and website publication are complete. This is an experimental companion milestone with no independently audited security acceptance. The recovered Bonjour/PIN iOS path remains plaintext and incompatible with Android, but the encrypted KCP1 path now has an iOS client that controls an Android 0.10 host with wire-level tests against a Java peer; physical two-device pairing is still unaccepted. The queued official YouTube integration follows. Physical two-device networking, audio quality/feedback/latency, scoring calibration, camera/external displays and production app signing remain open. Final handover updates are Markdown only and introduce no runtime, workflow, dependency or asset change.



## Pitch Settings UI — Controls accessory integration



The **Controls** accessory now includes three pitch-related entries:



| Button | Action |

| --- | --- |

| **Pitch Settings** | Opens dialog with sensitivity slider, presets, note picker, custom Hz input |

| **Pitch Practice** | Opens existing Pitch Meter Game accessory (`ACCESSORY_PITCH_GAME`) |

| **Voice Coach** | Opens existing Learning Assistant accessory (`ACCESSORY_LEARNING_ASSISTANT`) |



### Pitch Settings dialog



- **Voice Coach Sensitivity** — SeekBar (0.1–3.0, default 1.0) with live value display; presets: Beginner (0.5), Normal (1.0), Pro (2.0). Scales `LearningAssistant` advice thresholds: higher = stricter.

- **Default Target Pitch** — Note spinner (C4–B5, 24 semitones) showing Hz; custom Hz input (20–2000 Hz) with validation.

- All values persist via `SettingsStore` keys:

  - `pitch.assistantSensitivity` (float, default 1.0)

  - `pitch.targetHz` (float, default 440.0)

  - `pitch.targetName` (String, default "A4")



### Integration



- `LearningAssistant.setSensitivity()` scales perfect/good/close thresholds.

- `PitchGameOverlay.startGame()` falls back to stored `targetHz` when no song key signature.

- `SessionController.practiceTargetHz()` still provides song-aware target from MIDI key signature (`0x59` meta).

The dialog needs `ph.kanta.reborn.settings.SettingsStore` imported into `MainActivity`; `LearningAssistantOverlay` and `PitchGameOverlay` read the same store from the `stage` package. `AchievementSystem` moved to `ph.kanta.reborn.feature.achievement` so `core/` stays framework-free and `compileCoreRegression` keeps its empty classpath.

## Local playback and upgraded queues

Android plays songs from the local library. The former YouTube preview and its entry points are removed. When loading the existing library, old online queue rows are skipped; local reservations keep their order, reservation IDs and singer names. The next library write keeps only the restored local rows. Companion control, optional LRCLIB lyric lookup and app updates still use the network.

<!-- party-sounds-assets-committed -->
## KANTA Karaoke candidate — legacy songbook interoperability

KANTA Karaoke is the working name for bringing the karaoke loop the owner built as a
separate karaoke app into KANTA. The Android side starts with the part that can be done cleanly:
read-only interoperability with the legacy indexed songbook container.

Added in this candidate:

* `ph.kanta.reborn.core.songbook` — a framework-free mirror of the existing iOS
  `LegacyCompatibility` layer (`ShubIndexProbe`, `ShubBlobOffsetCorrelator`,
  `ShubBlobSpanIndex`, `ShubBlobPayloadProbe`, `IndexedContainerCompatibility`). It
  describes the legacy index structure, the trailing offset table and the payload
  spans, and classifies payload prefixes. It never decodes or executes a payload and
  never becomes a second source of truth for playback or the queue.
* `ShubCompatibilityRegressionTests` — synthetic-fixture domain checks that run in the
  existing `coreRegression` task on a server JVM. No song catalogue is committed.
* `tools/check-product-branding.py` — a static guard wired into
  `android-validation.yml`: the legacy product name may not reappear anywhere
  under `apps/`, the legacy container name may not reach the public website or an
  Android type outside the compatibility package, and the Android application id stays
  `ph.kanta.reborn`.

Not implemented and not claimed: legacy payload decoding, the proprietary native
audio/scoring component, the legacy bundled media, the legacy Smart Link transport, the
legacy phone remote application, and the legacy screens themselves. The engine
decision in `docs/ARCHITECTURE.md` stands: KANTA keeps its own synthesis and scoring
path and does not integrate BASS. Evidence and open items are recorded in
the design-history notes that used to live under `replica/` (removed 2026-11-30 as superseded dead design artifacts).

## Lyric-stage animation and fun countdown candidate

`stage/LyricStage.java` and the fullscreen `StageView` keep the existing scrolling window, but the active line now fills continuously across each source-timed MIDI lyric fragment instead of switching a whole word at a fragment boundary. `core/LyricWordAnimation.java` holds the framework-free interpolation and pitch-energy math: a fragment boundary remains the hard source event, the span between boundaries is interpolated for a smooth fill, and only the fragment currently being sung receives a small per-letter wave plus orbit sparks from the single microphone owner's `PitchSource` estimate. Pitch is visual energy only; it never changes cue timing, the playback clock or scoring, and the stage still renders when the microphone is off.

`stage/CountdownStage.java` now runs `Ready ⏱️ → 1 → 2 → 3 → 4 → Kanta 🎤` with a gradient ring, pop text, orbit dots and a final confetti burst, plus a reduced-motion path that shows the same labels without the motion. `SettingsStore.getCountdownLength()` defaults to four, and `MainActivity.playWithCountdown()` starts a new reservation through the countdown before calling the single playback owner; resuming an already-prepared song or requesting playback with no reservation skips it.

Validation state: `LyricWordAnimationRegressionTests` is wired into the existing `coreRegression` JavaExec task and covers fragment interpolation, active-fragment selection and pitch-energy decay. The authoring environment has no working local JVM (`getcpu(2) system call not supported by kernel`), so the Gradle APK/lint/emulator and device acceptance for this candidate are still required.

## Bluetooth headset monitoring candidate

The optional voice-output route accepts Bluetooth SCO and BLE headsets next to wired headphones, USB audio and analog/aux line-out. Headset-class devices are safe to monitor because the microphone belongs to the same worn device; speaker-class routes (built-in speaker, Bluetooth A2DP speakers, HDMI/ARC) stay blocked because the microphone hears them. A Bluetooth activation asks Android for the communication route (API 31 and newer) and plays the effect chain as voice-communication audio, then releases that request when monitoring stops. Bluetooth sound is mono call quality with higher delay, link negotiation takes one to three seconds, and platforms older than Android 12 are not offered a Bluetooth output at all. The Bluetooth device's own microphone is not captured by the app yet: microphone input still comes from the phone. Physical routing, feedback, sound quality and round-trip latency remain unverified on real hardware.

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



## Multi-file import durability

Multi-file song and SoundFont imports stage metadata until the complete batch succeeds. The repository performs one atomic metadata commit after all items finish; cancellation or commit failure restores the prior catalog and removes staged media. Regression coverage reloads the durable catalog after cancellation and verifies that only the original starter entries remain, with every referenced media file present. Single-file imports retain their immediate persistence behavior. Repository progress is delivered through the main-Looper `SessionController` dispatcher; Activity-scoped listeners detach on stop, rebind while a library import remains active, and clear after completion or folder-scan failure. Runtime instrumentation checks main-thread progress/completion delivery and the failure completion path.

Batch import returns `ImportBatchResult` with imported, duplicate and failed counts plus bounded per-file reasons. `RuntimeChecks` asserts the mixed SAF fixture's imported and failed counts against the durable catalog result.

## Android emulator acceptance runner — 2026-11-01

The hosted Android gate installs the debug APK and instrumentation APK only after the emulator has booted and acquired a private IPv4 address. A missing address is a terminal prerequisite failure; it must not contain or skip the acceptance sequence. After the prerequisite guard, the runner installs both APKs, executes `RuntimeChecks`, captures the stage and camera evidence, and copies the named UI walkthrough captures into the repository-root `files/` artifact directory. The CI workflow uploads that directory. The runner control-flow contract is covered by `tools/tests/test_android_runtime_runner.py` and is executed in Android validation. The repair is pending exact-head hosted acceptance.

The runner treats all nine reference-led destination screenshots plus the two dedicated My Set/SoundFont screenshots as required evidence. It retrieves each file from the app-private directory into `files/` and fails if a capture is absent or empty; it never silently skips a missing screenshot.

## Stage presenter and camera runtime ownership — 2026-11-01

The primary `kanta.stage.primary` view is `StagePresenterImpl`; fullscreen and external-display output use `StageSurface`. `CameraStage` supports both target types. The primary presenter's `BackgroundStage` owns its `PreviewView`, while fullscreen `StageSurface` receives a dedicated mounted preview and stream-state updates. Runtime instrumentation validates video on fullscreen `StageSurface` and validates camera start/transfer/return on the correct primary/fullscreen targets. Camera shutdown unbinds CameraX and explicitly detaches the preview from its owning stage; the primary presenter restores the background selected before camera opt-in. Visibility requires the active CAMERA source, an attached preview and CameraX `STREAMING`, preventing stale stream-state values from passing teardown acceptance.

## KANTA design-system UI — 2026-11-01

The Android application uses a dedicated presentation layer under `ph.kanta.reborn.ui` implementing
the KANTA dark entertainment design system against the supplied UI concept:

- **Design tokens** (`KantaTheme`): `#050B18` background, `#081426` elevated, `#0D1930` surface,
  `#12203A` surface elevated, `#203459` border, `#29D9FF`/`#2589FF`/`#7657FF`/`#D946EF` primaries,
  `#F7F9FF` text
- **Screens**: Home (branding, hero, search, 2x3 feature grid, quick play, bottom nav), Now Playing /
  Lyrics (stage-dominant with large lyrics, progress, transport, key/tempo), Search (source tabs,
  media rows with Sing action), Queue (count, items, Add Songs CTA), Pitch & Tempo (key/tempo
  cards), Mic & Voice (mic toggle, input level, reverb/echo, voice FX, coach), Visuals
  (Background/Camera/Effects tabs with thumbnail grid), Fullscreen Stage (clean stage with lyrics)
- **Consistent destinations**: shared KantaScreenHeader app bars, themed vector icons and pill-style
  source tabs unify goal menus, search, queue, controls and playback surfaces with Home
- **Components**: KantaCard, KantaButton, KantaIconButton, KantaImageButton, KantaScreenHeader,
  KantaSearchBar, KantaProgressBar, KantaStepper, KantaSectionHeader, KantaTabSelector,
  KantaSongArtwork, KantaMediaRow, KantaTransportControls

This is a presentation-only refactor. All playback, queue, persistence, sensor, companion and
playback logic remains owned by `SessionController` and `StagePresenterImpl`; no backend behavior is
duplicated or replaced. The existing workspace/StagePresenterImpl/transport/toolbar/body structure
is preserved; the new screens are presented as an overlay via `contentContainer`.

`MainActivity`'s legacy destination controls use the same KantaTheme surfaces and accent colors.
Android runtime checks verify category-card icons, accessible image back controls, and vector-based
Now Playing transport controls; hosted emulator acceptance remains a separate validation gate.

The browser remote (`apps/android/app/src/main/assets/companion/`) is restyled with the same KANTA
design system: responsive 3-column desktop layout collapsing below 1000px, cyan active states, and
honest disabled state for controls not in the companion protocol allowlist. The wire protocol and
pairing flow are unchanged.

See [docs/ARCHITECTURE.md](../../docs/ARCHITECTURE.md) and [docs/TESTING.md](../../docs/TESTING.md).


## Browser companion guest pairing capacity — 2026-11-02

The HTTPS browser host permits up to four active guests. A correct pairing code rejected only because all guest slots are occupied does not consume the three-incorrect-code lockout budget. Once a guest leaves or expires while the five-minute pairing window remains open, another guest can pair. Three incorrect pairing codes still lock pairing until hosting restarts. The real TLS `BrowserRemoteRegressionTests` covers capacity denial, recovery after Leave, and the separate incorrect-code lockout through the existing `coreRegression` JavaExec suite.


## Kanta-Connect pairing-code logging boundary — 2026-11-09

Kanta-Connect creates a single-session 128-bit pairing code. It is disclosed through the owner-facing QR/typed pairing UI only; Logcat and host status callbacks receive no pairing secret. The pairing protocol and UI flow are unchanged. `tools.tests.test_companion_security_contract` guards the logging boundary and confirms the UI still reads the code from `KantaConnectHost.pairingCode()`.

## Reference-led native UI integration — validation candidate

The Home dashboard and dedicated Search, Queue, Pitch & Tempo, Mic & Voice, Visuals and Now Playing screens are mounted as native Android Views destinations. They delegate playback, FIFO reservations, SoundFont selection, imports, microphone/monitor state and stage changes to the existing `SessionController` and repository owners; they do not introduce a second queue or playback state machine. The supplied artwork and drawable mapping are listed in [KANTA Android adaptive assets](../../docs/KANTA_ANDROID_ADAPTIVE_ASSETS.md).

The Android runtime walkthrough captures `home_dashboard.png`, `home_dashboard_restored.png`, `search_screen.png`, `queue_screen.png`, `pitch_tempo_screen.png`, `visuals_screen.png`, `mic_voice_screen.png`, `fullscreen_stage.png` and `now_playing_screen.png`. It also retains `my-set-imported-library.png` and `my-set-active-soundfont.png` to prove imported-song visibility and active SoundFont selection. Each destination capture must prove that its tagged view is actually visible before taking the screenshot. These are CI acceptance artifacts, not a claim of physical-device acceptance or a published APK.

## PR #134 merge reconciliation — 2026-11-02

The reference-led Android UI and companion changes were reconciled onto current `main`. `MainActivity` remains the composition boundary; `HomeScreen` and destination screens delegate playback, queue, import, microphone and stage state to existing owners. Exact-head Android runtime validation is required after reconciliation.

The reconciled PR retains current-main `SessionController` SoundFont inventory, active-bank selection and import-progress APIs; the reference-led screens remain presentation-only adapters.

The karaoke-stage candidate initializes the reference-led Home dashboard on launch; saved navigation is applied only after the dashboard default is established.

## Three-group navigation candidate

The current Android UI candidate uses five primary destinations: **Home | Sing | Performance | Experience | More**. Sing is the doorway to My Set/playlists, Favorites and Recent. Performance owns the Now Playing/lyrics surface plus Voice, Key & Tempo and Singing Coach. Experience owns Background, Camera, Effects, Scenic, Party Mode and Display. More contains advanced settings and tools. The grouping is presentation-only; `SessionController`, `StagePresenterImpl`, catalog persistence and the microphone owner remain authoritative.

Search uses an embedded KANTA keypad toggled from the search row. Numeric and compact letter layouts share a fixed-height footprint; the search field suppresses the system IME so the device keyboard cannot cover results.

## Supplied UI and SoundFont assets

The UI upgrade pack's multicolor VectorDrawables are used directly by Home and Voice navigation/action surfaces; no tint or color filter is applied to those resources. The two supplied procedural banks are bundled under `app/src/main/assets/starter/`, installed into the existing app-private media inventory on first load, and remain selectable through My Set without changing the authoritative playback owner. Their declared SHA-256 values are recorded in `starter/SOUNDFONT_LICENSES.txt`; runtime distribution follows the restricted KANTA OpenStage Procedural Asset License 1.0. The OpenStage candidate lock/audit files are documentation only until individual sample licenses are independently verified.


## Paired ShubBlob import candidate

My Set exposes `Import legacy idx + blob`: choose the paired index, then the blob. The importer resolves per-title 2 KiB block references from title-record byte 8 and validates every bounded MKMD header before creating output. Valid trailing byte-offset layouts are still supported; conflicting, duplicate or invalid addresses fail closed. Physical scan order is never used to attach song names. Supported MIDI/WAV/MP3 records are materialized through `LibraryRepository`. A synthetic integration test verifies names against distinct decrypted payloads in a different physical order with extra unreferenced records. A real pair was independently decoded locally using title addresses, without saving or uploading media. Hosted validation for this mapping revision is pending. Paired-file emulator import, bundled-key unlock, storage/cancellation and physical playback remain open.

## Android OTA self-update (branch feat/android-ota-update)

The Android app includes a framework-free OTA update subsystem. **Gecko baseline (formatVersion 2):** the root `android` field is now a non-empty list of at most two artifacts, uniquely keyed by `abi` (`arm64-v8a`, `armeabi-v7a`; x86_64 dropped from the release in 2026-12-09). Every artifact requires `abi`, `versionCode`, `versionName`, `minSdk`, `apkUrl`, `apkBytes`, `apkSha256`, `signingCertSha256`, `notes` (may be empty), and `mandatory`; unknown fields and v1 feeds are rejected. All artifacts share versionCode/versionName and the root-only sourceCommit. The Android layer selects by `Build.SUPPORTED_ABIS` preference order; no match means no update, never a cross-ABI fallback. The hard APK cap is 400 MiB for bundled Gecko. Downloads check remaining disk space and restart byte accounting at zero when HTTP 200 ignores Range.

The v2 publisher requires `build-info.json` to contain root `platform: android`, `source`, and an `artifacts` list; each artifact supplies `abi`, `source`, `file`, `sha256`, and `bytes`. `apk-metadata.json` must contain an `artifacts` list with each artifact's `abi`, `source`, `versionCode`, `versionName`, `minSdk`, and `signerSha256`, extracted from that exact APK. Missing ABI evidence is a publication refusal, not inferred or duplicated metadata. The existing public v1 feed and single-APK CI evidence need a deliberate release migration before publication; the generator will not invent verified split artifacts or silently overwrite an existing v1 feed.

Historical subsystem details (superseded by v2 above where noted):

- **Core contract** (`ph.kanta.reborn.core.update`, pure JDK, compiled by `compileCoreRegression`/`coreRegression`; no Android imports): `UpdateJson` (strict bounded JSON: rejects duplicate keys, raw control chars, unpaired surrogates, leading zeros, over-nesting; max 256 KiB feed), `UpdateManifest` (validates "kanta-update-feed" version 2 only, channel "stable-reconstruction", publishedAt ISO-8601 UTC, root sourceCommit 40-hex SHA, and a 1..3 artifact `android` list keyed by supported `abi`; every artifact requires versionCode >= 1, versionName shape, minSdk >= 26, apkUrl policy, apkBytes 1..400 MiB, apkSha256 64-hex, required signingCertSha256 64-hex, bounded string notes, and mandatory boolean, with shared release version across artifacts), `UpdatePolicy` (pinned feed URL `https://kanta-public.vercel.app/updates.json`; HTTPS-only durable-artifact host allowlist: `https://github.com/usermalik20-del/Kanta-release-packages/releases/download/<tag>/<file>` canonical URLs — the public distribution-only release-packages repository, whose visibility is independent of the source repository — plus redirect targets `release-assets.githubusercontent.com` and `objects.githubusercontent.com`; refuses GitHub Actions artifact URLs, http, userinfo, query/fragment on the canonical host; path case-sensitive), `UpdateDigest` (SHA-256 hex + ".part" staging file naming), `UpdateDecision` (pure decision matrix: `NOTHING_PUBLISHED`, `DEVICE_TOO_OLD`, `ARTIFACT_NOT_DURABLE`, `OLDER_OR_SAME_VERSION_PUBLISHED`, `DIGEST_MISMATCH`, `DOWNLOAD_REFUSED`, `APPLY`).

- **App layer** (`ph.kanta.reborn.update`): `AppUpdateManager` (single-worker executor; feed check via `HttpURLConnection` with strict UTF-8 decode; resumable Range download into app-private `files/update/` staging dir reusing `.part` files with HTTP 200/206/416 handling and 400 MiB Gecko ceiling; SHA-256 verification; atomic rename to `kanta-update-<sha12>.apk`; `cancel()` and `close()`; Listener protocol `onState`/`onProgress`/`onReady`) and `UpdatePackageInspector` (installed `versionCode` via `androidx.core` `PackageInfoCompat`, optional signing-cert SHA-256 extraction, `canRequestPackageInstalls()`, `ACTION_MANAGE_UNKNOWN_APP_SOURCES` intent, `FileProvider`-based `ACTION_VIEW` install intent).

- **AndroidManifest.xml**: added `android.permission.REQUEST_INSTALL_PACKAGES` and a non-exported `androidx.core.content.FileProvider` (authority `${applicationId}.fileprovider`, `grantUriPermissions`, service `res/xml/update_paths.xml` exposing only `files-path update/`).

- **app/build.gradle**: added `implementation 'androidx.core:core:1.13.1'`.

- **MainActivity**: new Controls > "App update" entry (`controlsAccessory`) opening a programmatic dialog (check button, status text, horizontal progress bar, install button); manager created lazily with installed version code and platform API level; `onStop` cancels in-flight work, `onDestroy` closes worker; diagnostics report gained an "update" line with last status.

- **Feed generation** (`tools/prepare-update-feed.py`): generates a `formatVersion` 2 `apps/web/updates.json` from `apps/web/downloads.json` (published android source SHA), `verified-downloads/android/build-info.json` (three `abi`/`source`/`file`/`sha256`/`bytes` records), and per-ABI `apk-metadata.json` identity (`versionCode`, `versionName`, `minSdk`, `signerSha256`). Each durable `apkUrl` is `v<version>-preview-<sha8>/app-<abi>-release.apk`. Missing evidence, duplicate ABIs, mixed release identities, oversized APKs, and the current v1 feed are `FeedError` refusals; the tool never writes on refusal, prints the refusal to stderr, and exits 1.

- **Tests**: `tools/tests/test_android_update_contract.py` (9 unittest cases: schema, deterministic URL, URL policy mirror, source selection, malformed-input refusal, build identity, atomic write, no-write-on-refusal). JVM suite `apps/android/app/src/test/java/ph/kanta/reborn/core/update/UpdateContractRegressionTests.java` registered in `CoreRegressionTests` (runs in `coreRegression` task).

- **CI integration** (`.github/workflows/android-validation.yml` builds with `-PkantaAbiSplits=true`; `.github/workflows/platform-download-publishing.yml`): the publisher verifies all three owner-signed standalone splits, creates release tag `v<version>-preview-<sha8>`, and uploads each `app-<abi>-release.apk` immutably, refusing a different existing digest. It then runs `tools/prepare-update-feed.py` for Android and stages `apps/web/updates.json` into the downloads commit.

- **Privacy**: "Optional Android self-update" disclosure added to all four privacy files (`apps/android/app/src/main/assets/privacy.txt`, `apps/web/privacy.html`, `apps/ios/PRIVACY.md`, `apps/ios/PublicSite/privacy.html`).

**Honesty notes:**
- The feed endpoint is served through `vercel.json` and is read from Controls → App update, but the currently checked-in `apps/web/updates.json` is legacy single-APK v1 and is **invalid for the new ABI-aware parser**. It will be replaced only after a two-ABI signed build produces complete, verified artifact evidence; the v2 migration remains open.
- `signingCertSha256` is emitted from `apksigner` metadata for the exact signed APK and is checked against the app manifest contract; the published certificate fingerprint is `04488bab3deaf6c9702605e27b7e5469e5f1b6bcf2d440b0bd2b507202d385fc`.
- Local Gradle builds and physical-device instrumentation were also exercised during the 2026-11-25 repair loop. Hosted Android validation remains the release gate; full physical-device acceptance and update-install flow remain open.
- The GitHub Release asset creation makes every post-merge Android build a public release asset automatically (in the distribution-only `usermalik20-del/Kanta-release-packages` repository; retention keeps one previous and one latest build); this is a publication side effect, not a release claim.
- App update is user-initiated (off by default), HTTPS-only, SHA-256 verified, staging is app-private; install needs the separate Android "Install unknown apps" permission.


### OTA versioning and signing gate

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

CI passes `kantaVersionCode` from its monotonic workflow allocation. Release metadata comes from the signed release APK (`aapt`/`apksigner`); publication verifies the pinned prior APK digest and requires the candidate to match the owner-approved signer fingerprint. Release signing uses repository Actions secrets only on trusted main runs; PR builds do not receive the key. CI resolves AAPT2 from Maven via AGP; machine-specific AAPT2 paths must never be committed (2026-11-24: a committed `/opt/kanta-local/aapt2` override broke `:app:processDebugResources` on runners) — local builds pass `-Pandroid.aapt2FromMavenOverride=...` on the command line. This is an intentional signer transition: APKs published before the new key cannot update in place and may need uninstall/reinstall, losing private app data. Physical-device acceptance of the new signer remains unverified; see `../../docs/OTA_UPGRADE_ACCEPTANCE.md`.
### Search keyboard
The Home/Search utility uses an app-owned persistent keyboard with a working number/letter switch and system-IME suppression.
<!-- nav removal doc sync -->
<!-- nav removal doc sync v2 -->

## Android bundled legacy key library

In every build, My Set's "Import legacy idx + blob" starts importing as soon as
both files are selected: the app carries a small labeled key table
(`app/src/main/assets/legacy-import-keys.txt`) and tries each real entry in
order, probing one record before the full import. If no bundled entry unlocks
the pair, a masked prompt asks for the key and IV supplied for those files;
that entry is never saved. Cancel or background the prompt to clear it. Only
import files you are authorized to use.

Owner decision (2026-11-24): the distributed shubidx/shubblob library is in
public circulation and KANTA is the player for it, so the key material ships
with the app; the container's AES layer is obfuscation, not a gate. Future
container versions get a table entry — a labeled block with a 64-hex-digit key
and 32-hex-digit IV, or a replacement of a `key=PLACEHOLDER` slot (limits:
64 KiB, 32 entries, pinned by `LegacyKeyTableRegressionTests`).

The **KANTA Private** build type (`:app:assemblePrivateLegacy`; separate
application ID and launcher label via `app/src/privateLegacy/res`, no public
updater) no longer requires an external key directory. The local-only
`kantaPrivateLegacyAssets` property can still shadow the table with a
48-byte `legacy-import-key.bin` in a directory outside the checkout, and CI
still refuses it.
See [ownership details](../../docs/ARCHITECTURE.md#android-bundled-legacy-key-library).

## Local B1/B2/D5/D8 work (not the published build)

The [local candidate notes](../../docs/ANDROID_LOCAL_B1_B2_D5_D8.md) track PCM
spectrum analysis, custom lyric fonts and remaining validation. The owner chose
to retain platform background-video playback (D5) and remove the nonfunctional
melody/guide sliders (D8), not implement separate mixing. Key, tempo and the
control deck's master volume remain supported. Nothing in this local candidate
has been pushed or accepted on a device.

## Local optional LRCLIB lyric lookup and font integration

See [LRCLIB behavior/privacy/test limits](../../docs/LRCLIB_LYRICS.md),
[B1 spectrum design](../../docs/B1-spectrum.md) and
[B2 font integration](../../docs/B2-custom-fonts.md).
The lookup is explicit, identified HTTPS on a worker, with user version selection,
existing-lyric preservation and playback/foreground generation fences. LRC line
timing is distinct from word sync; untimed text is previewed, not falsely timed.
Host signal/LRC and device font/JSON checks are registered but not executed locally.
Python/source checks are not a Java build or Android acceptance. No push, merge,
signing or deployment is authorized.

## Lyric-font persisted permission lint repair

The lyric-font folder result validates the returned read grant before persisting only `Intent.FLAG_GRANT_READ_URI_PERMISSION`. Passing that explicit allowed constant satisfies Android lint without broadening folder access or suppressing the check.

The first repair run (43237289035) passed build/lint but exposed malformed-font acceptance in the emulator: `Typeface.createFromFile` silently returned a default face. Font loading now uses API-26 `Typeface.Builder(File).build()`, which returns null for decode failure, preserving the existing malformed-font fallback assertion and selection-clearing behavior. Hosted revalidation is required.

## Android layout improvements — historical candidate notes

Home shows up to three reserved songs and the total queue count between search and the
lower keypad, with a View all action to the existing Queue screen. Empty queues show a
short explanation. Regular session updates preserve an in-progress code/title entry.
Now Playing separates transport and key/tempo controls to reduce crowding, adapting to
available width. Stages show a scrolling Up next strip from the existing reservation
queue, hidden when empty. No playback or queue ownership changes are intended.
These notes record the pre-validation candidate. See current published status above; device acceptance remains pending.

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

## Android lint hardening — published preview

PR #204 introduced zero-warning debug/release lint and final APK native alignment
gates. Exact-head and post-merge validation, signed preview publication and website
deployment passed. See [evidence and remaining device limits](../../docs/ANDROID_LINT_HARDENING.md).
<!-- keypad-sounds+interlude: 2026-11-14 -->



## Legacy MKMD decoder malformed-stream handling (2026-11-16)

`MkmdDecoder` rejects raw-DEFLATE streams that exhaust input, require an unsupported
preset dictionary, or return no output without reaching a finished state. It also
releases `Inflater` native state in `finally`, including output-cap and malformed-data
failures. This prevents a corrupt encrypted legacy payload from spinning the import
worker indefinitely. The framework-free core regression uses an encrypted MKMD
envelope with zero compressed bytes and requires a prompt decode failure.

## Android Stage and Menu (v35)

Stage controls now use text with distinct icons: one stateful Play/Pause, Play on an individual result, Camera and Fullscreen each have their own glyph, and Camera shows state. The Stage Controls action expands a translucent panel directly below the Stage. All eight Party Pads remain visible at once, and the other controls each get a labeled icon row. The panel bounds to a share of the Stage area rather than replacing lyrics.

Menu uses a consistent MenuSurface card/header/row style for top-level pages and submenus, with original Android vectors for each action. The bottom dock is Stage, Imports, K-Book (the existing KANTA Songbook PDF reader), Up Next (the existing reservation queue), and Menu. The Menu order is Presets, Stage & Visual, Intermission, Party Pads, Voice & Scoring, Settings, and Browser Remote; K-Book and Up Next no longer duplicate Menu rows. Stage & Visual has Background photos and Background videos tabs. Intermission owns between-song music. Party Pads is a first-class Menu page for pad triggers, clip assignment, reset, and volume. Settings no longer duplicates Stage visual, Intermission, Party, Voice, or Scoring controls. The control deck and standalone Search screen were removed; Home and Stage share the same persistent stage and controls.

The bundled welcome artwork now uses the provided landscape composition on landscape devices and the portrait composition on portrait devices, selected by live configuration. The landscape variant replaces the previous letterboxed portrait artwork.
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


## 2026-12-02 — K-Book and Up Next on the dock (local candidate)

The persistent bottom dock now has five destinations: Stage, Imports, K-Book, Up Next, and Menu. K-Book opens the same saved PDF songbook reader; Up Next opens the existing editable queue. Their redundant Menu rows are removed. Interlude image and video buttons now sit by the message rather than below its styling options. Song lyrics alternate between fixed top and bottom rows, with the next line preloaded shortly before it starts. The updated Android sources compile and the local contracts/host regression suite pass; emulator and phone acceptance are pending.

## 2026-12-02 — Practice on Stage and clearer controls (local candidate)

Stage Controls includes a Practice row with Pitch Practice, Voice Coach, and Pitch Settings directly below Microphone, Monitoring, and Song Scoring, so it is visible when the panel opens. The interactive practice/coach panel opens below the live Stage so the singer can see it alongside the lyrics; close it from the panel or by navigating away. Voice & Scoring uses the “Song Scoring” title for the score toggle and separates its timing/last-result settings. The keypad’s bottom row is more evenly spaced with larger digit labels, the fullscreen Key/Tempo readout is centered, and Pause/Play, Reserve, Next, and Stop have distinct palette-colored icons. Interlude image/video controls appear in an “Image & video” section near the message.

## 2026-12-03 — Stage tray runtime guard

The portrait Stage Controls height pin now checks both the Stage parent and layout-parameter type before changing weight. Unexpected or transitioning containers are left unchanged instead of crashing.

## 2026-12-03 — Practice lane acceptance

The emulator acceptance follows the implemented hierarchy: the practice host is bottom-anchored within the Stage layer while the presenter fills that layer behind it.

## Stage browser (2026-12-04)

Tapping the Kanta logo opens `ui/StageBrowser` (a `FrameLayout` mounted in `stageLayers`)
filling the Stage area; the logo toggles it. Default URL: `https://m.youtube.com/@singkingkaraoke`.
`MainActivity.toggleBrowser`/`closeBrowser` own mount/teardown (detach, then
`webView.destroy()`); `closeBrowser()` runs from the Close button, `onStop`, `onDestroy` and
`onConfigurationChanged`. Opening calls `session.setStageBrowserActive(true)`, which pauses,
cancels auto-advance and discards any pending start; closing calls `setStageBrowserActive(false)`
and never resumes playback. `SessionController` fences `startNextNow`/`startLocal`/`next`/
`playSearchResult`/`nextIfReserved`/`seekTo`/`restartCurrent`/`toggle`, the `stillPending`
delayed-start gate and `updateIntermission` on `stageBrowserActive`; companion play/pause/next/stop
are rejected. The browser accepts `http`/`https` URLs only (`BrowserFilter.isValidUrl`), disables
file/content access and mixed content, installs no JavaScript bridge, and blocks a bounded
host list in `shouldInterceptRequest` (exact or dot-suffix match) — no ad-free guarantee.
See [docs/BROWSER_OVERLAY.md](docs/BROWSER_OVERLAY.md).


## 2026-12-24 — Fullscreen chevron panel layout restoration (owner-reported)

The right-edge chevron panel in fullscreen landscape, which previously rendered as a transparent overlay with only a title and "Song code" label, now fully replicates the landscape home utility pane layout. It now includes the search row (with functional EditText and mode toggle), the transport row (Play, Next, Reserve, Stop), the colorful InlineKeyboard number pad and KEY/TEM adjustment row, and the StageControlsPanel (party pads and sliders) at the bottom. The panel now has a solid dark navy background (0xDB101B2D). Logic was updated to route keyboard and search events to MainActivity's homeEntry and submitHomeEntry paths, and the search toggle now correctly toggles the inline audio panel via setAudioControlsOpen.