# Session Handoff

Updated: 2026-12-08 11:15 PH (UTC+08:00)
Source revision: 9a9f1ae pushed (v1.0.0.1032) + local railTag fix
Branch: main (railTag fix + docs local, not yet pushed)

## Current objective

Fix the owner's v1.0.0.1031 owner-device defect report (Sony SO-51A,
Android 12): Party Pads UI/function defects, K-Book duplicated export UI,
Interlude editor regressions — plus the owner's new countdown and
interlude artwork (black background removed, transparent cutouts) pointed
at the existing asset locations. Drive the pushed fixes to green CI, then
owner device re-verification.

## Completed work

- **Party Pads (1031 device report)** — the transparent full-tile trigger
  Button (contract `kanta.party-pad.trigger.<slot>` must be a Button)
  inherited the legacy "label on the trigger" refresh, drawing the pad
  name a second time in grey over the tile card's own title, and as the
  top-most child it swallowed the touches of the per-pad Assign/Reset
  chips. `refreshPartyPadControls()` now refreshes the triggers with
  `showCustomLabel=false` (contentDescription still updates) and
  `assign`/`reset` are `bringToFront()` after the overlay mount.
- **PDF Songbooks (1031 device report)** — the library page still rendered
  the legacy "Export your song list" section below the redesigned export
  cards (duplicate export UI), and the card→legacy-row delegation bound to
  the section card's *heading row* (fold toggle!) and *content container*
  instead of the two export rows, so the PDF card folded a detached
  section and the CSV card did nothing. `refresh()` no longer calls
  `exportSection.accept(content)`; `wireExports` descends
  `card.getChildAt(1)` (`[heading row, content]`) before binding rows.
- **Interlude editor blank page (1031/1032 device reports) — ROOT CAUSE
  FOUND AND FIXED.** The page rendered entirely black below its header.
  Bisected to `a7ba5db` (the redesign that ported the editor to the
  inflated layout — the build right after the owner's 20-100 font-button
  change `cc0eaf9`). `setupChips` had added a standalone placeholder
  `View` to the workspace's weighted column purely to carry the
  `kanta.interlude.panel.rail` tag. Live `dumpsys activity top` on the
  owner's phone (via Shizuku, fresh process, deterministic) showed the
  placeholder measured FULL column height (e.g. `0,349-1096,2695`) while
  the weighted `NestedScrollView` was clamped to zero
  (`0,349-1096,349`) holding its 2093px content — so every editor element
  (preview card, chip rail, media slots, panel controls) laid out at zero
  height behind the header. The marker now lives on the first chip row
  (`root.findViewById(chipIds[0]).getParent()`), a real laid-out view; the
  dummy view is deleted. Secondary fixes in the same area (real defects,
  kept): `interludePanelContainer` was a FrameLayout that stacked the
  Media drop-zone slots under the panel controls → vertical LinearLayout;
  the pinned `MiniStagePreview` was added with default wrap_content params
  and measured to zero → explicit
  `FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)`.
- **Stage art (owner swap)** — owner's sticker artwork replaces
  `drawable-nodpi/countdown_s1..s4.png` and `countdown_go.png`
  (768×768 RGBA, transparent cutouts, content centered; the pinned
  768×768 RGBA shape is preserved) and
  `assets/interlude/interlude-default.webp` (WebP with alpha). The dark
  studio background of the supplied JPGs was removed as a
  border-connected dark-pixel flood (max channel < 90,
  scipy.ndimage.label) with a 2px feathered edge, so interior dark art
  (microphone, navy outlines) survives. `countdown_s5.png` unchanged (no
  owner replacement supplied; it only shows for a 5-second countdown).
  `INTERLUDE_LICENSE.txt` remains accurate (owner-supplied art).
- **Host pins** — five new negation-proven contracts:
  `test_menu_ui_redesigns.py::test_rail_marker_lives_on_the_chip_row_not_a_dummy_view`
  (no standalone `new View(context)`; rail tag on the first chip row —
  the blank-page regression),
  `test_menu_ui_redesigns.py::test_overlay_trigger_paints_no_label_and_corner_controls_reach_touch`,
  `test_menu_ui_redesigns.py::test_panel_container_stacks_media_and_dynamic_vertically`,
  `test_menu_ui_redesigns.py::test_pinned_preview_fills_its_container`,
  `test_pdf_songbooks_ui_upgrade.py::test_export_cards_are_the_only_export_ui_and_bind_the_legacy_rows`.
  Each fails on the broken code (git stash negation check) and passes on
  the fixes.

## Active decisions and invariants

- The Party Pads trigger overlay stays a transparent full-tile Button
  (emulator contract) and paints **no** label; the tile card owns the
  visible pad name. Corner controls must stay above the overlay in z-order.
- The legacy K-Book export section is **not** rendered on the page; the
  redesigned cards are the only export UI and delegate to the legacy rows
  (which live only in the detached `exportActions` container;
  `performClick` works on detached views).
- **A tag marker must never be a standalone child of a weighted
  LinearLayout column.** A bare `View` added for a tag takes the
  framework's default layout params; on the owner's device it resolved to
  FULL column height while the weighted scroll sibling was left zero
  (both measured in the live dump, fresh process, deterministic). Rule:
  attach markers to a real, laid-out view. `kanta.interlude.panel.rail`
  now sits on the first chip row.
- `interludePanelContainer` is a vertical stack: static media slots above
  the selected panel's dynamic controls. The pinned preview must be given
  explicit size (it has no intrinsic size).
- Countdown stickers are pinned to 768×768 RGBA PNGs
  (`test_android_countdown_stickers.py`); the interlude default is a
  RIFF/WEBP asset > 20 KB (`test_interlude_default_image.py`).
- Reveal videos stay muted; lyric presets; theme-attr rule
  (no bare `?attr/` in res) — all unchanged from the previous handoff.

## Working-tree and revision state

- Branch: `main`. Pushed tip: `9a9f1ae` (v1.0.0.1032-preview-9a9f1aed;
  android-validation + publishing + Vercel all green).
- Local commits this session (newest last, on top of 9a9f1ae): the
  Interlude blank-page root-cause fix (rail tag placeholder view removed,
  tag moved to the first chip row + new host pin); owner doc updates for
  that fix; this handoff.

## Validation evidence

- `python3 -m pytest tools/tests/ -q` → **530 passed** (was 529; +1 new
  pin). Each new pin negation-proven: `git stash` of the fixes makes them
  fail, unstashing makes them pass.
- **Live device proof of the root cause** (Shizuku `dumpsys activity
  top`, Sony SO-51A, Android 12, deterministic in a fresh process):
  `InterludeEditorWorkspace` 1096×2346 with three children — header
  1096×349, the weighted `scrollInterludeEditor` at `0,349-1096,349`
  (ZERO height, holding a 1012×2093 content child), and the placeholder
  rail View at `0,349-1096,2695` (FULL height). The weight pass gives the
  scroll a negative share → clamped to 0.
- Local `./gradlew assembleDebug coreRegression lintDebug
  verifyDebugLintDebt` → **BUILD SUCCESSFUL**; lint debt: 0 existing
  findings, no new lint debt.
- Cutout quality visually verified (read_image): no leftover background
  patches, interior art intact, countdown content centered in the square,
  interlude WebP clean at full 2304×1728.

## CI state

Pushed range so far: ae5cd5d..9a9f1ae (1032) — android-validation,
publishing (v1.0.0.1032-preview-9a9f1aed) and Vercel all green. The
railTag fix + doc updates are local and NOT yet pushed; this push must
pass doc-sync (all five owner docs changed in-range) and
android-validation. Residual risk: the Intermission runtime checks
locate views by `findViewWithTag`/`performClick`, which succeed on
GONE/zero-size views — they cannot catch this class of layout defect
(learned the hard way this session), so owner device re-verification is
the acceptance for the Interlude page.

## Blockers and unverified areas

- The Interlude blank page is root-caused and fixed (rail tag placeholder
  view in the weighted column), with the live device dump as evidence.
  Owner re-verification on the NEW build is still pending — if it is
  still empty, the next move is a fresh `dumpsys activity top` via
  Shizuku (the working recipe is in the 2026-12-08 daily memory), NOT
  another round of guessing.
- No emulator or device visual/playback acceptance yet of: Party Pads
  (label + assign/reset touch), K-Book export cards (both exports),
  Interlude editor (preview + chips + media slots + panel controls), or
  the new countdown/interlude art on stage.

## Exact next action

Push the railTag fix + doc commits to main, watch android-validation to
green (the fc2b77a-era "Controlled playback stopped advancing" failure is
a known emulator audio-clock flake — rerun once before investigating),
then hand the owner the new preview build. Device pass: Interlude page
must now show the stage preview, chip rail, media slots and panel
controls (this is the critical check); Party Pads single label + working
assign chips; K-Book single export list with working exports; new
countdown/interlude art on stage.
