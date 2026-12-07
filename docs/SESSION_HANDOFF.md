# Session Handoff

Updated: 2026-12-08 06:00 PH (UTC+08:00)
Source revision: pending (this handoff)
Branch: main (local; prior tip ae5cd5d pushed to origin)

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
- **Interlude editor (1031 device report)** — `interludePanelContainer`
  was a FrameLayout: on the Media panel the static image/video drop-zone
  slots and the panel's detail controls stacked on top of each other
  (slots hidden). Now a vertical LinearLayout (slots above controls);
  the workspace field type matches. The pinned `MiniStagePreview` was
  added with default wrap_content params and measured to zero (empty
  preview frame); it now fills its 16:9 host with explicit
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
- **Host pins** — four new negation-proven contracts:
  `test_menu_ui_redesigns.py::test_overlay_trigger_paints_no_label_and_corner_controls_reach_touch`,
  `test_menu_ui_redesigns.py::test_panel_container_stacks_media_and_dynamic_vertically`,
  `test_menu_ui_redesigns.py::test_pinned_preview_fills_its_container`,
  `test_pdf_songbooks_ui_upgrade.py::test_export_cards_are_the_only_export_ui_and_bind_the_legacy_rows`.
  All four fail on the 1031 code and pass on the fixes.

## Active decisions and invariants

- The Party Pads trigger overlay stays a transparent full-tile Button
  (emulator contract) and paints **no** label; the tile card owns the
  visible pad name. Corner controls must stay above the overlay in z-order.
- The legacy K-Book export section is **not** rendered on the page; the
  redesigned cards are the only export UI and delegate to the legacy rows
  (which live only in the detached `exportActions` container;
  `performClick` works on detached views).
- `interludePanelContainer` is a vertical stack: static media slots above
  the selected panel's dynamic controls. The pinned preview must be given
  explicit size (it has no intrinsic size).
- Countdown stickers are pinned to 768×768 RGBA PNGs
  (`test_android_countdown_stickers.py`); the interlude default is a
  RIFF/WEBP asset > 20 KB (`test_interlude_default_image.py`).
- Reveal videos stay muted; lyric presets; theme-attr rule
  (no bare `?attr/` in res) — all unchanged from the previous handoff.

## Working-tree and revision state

- Branch: `main`. Prior pushed tip: `ae5cd5d` (v1.0.0.1031-preview-73941eb7).
- Local commits this session (newest last): Party Pads + K-Book +
  Interlude device-defect fixes (one commit, all three screens + both
  test files); stage art swap (six binary assets); owner docs
  (README.md, apps/android/README.md, docs/ARCHITECTURE.md,
  docs/TESTING.md, docs/RECONSTRUCTION.md); this handoff.

## Validation evidence

- `python3 -m pytest tools/tests/ -q` → **529 passed** (was 525; +4 new
  pins). Each new pin negation-proven: `git stash` of the fixes makes all
  four fail, unstashing makes them pass.
- Local `./gradlew assembleDebug coreRegression lintDebug
  verifyDebugLintDebt` → **BUILD SUCCESSFUL**; lint debt: 0 existing
  findings, no new lint debt.
- Cutout quality visually verified (read_image): no leftover background
  patches, interior art intact, countdown content centered in the square,
  interlude WebP clean at full 2304×1728.

## CI state

Pending: push not yet made at the time of writing. The push range
ae5cd5d..head must pass doc-sync (all five owner docs changed in-range)
and the android-validation gate. Known residual risk: the Intermission
runtime checks locate views by `findViewWithTag`/`performClick`, which
succeed on GONE/zero-size views — the 1031 "empty Interlude" report could
not be fully reproduced host-side (no emulator in the sandbox), so the
owner's re-verification on device is the acceptance for that screen.

## Blockers and unverified areas

- **Interlude "nothing inside" report** — the owner described the
  Interlude menu as empty/"all back". The proven defects above (zero-size
  preview, hidden media slots under the overlapping controls) are fixed,
  but no host-side reproduction of a fully blank page was possible
  (emulator-only surface; sandbox has no emulator). The owner is asked to
  re-open the Interlude page on the new build and send a screenshot if it
  is still empty, to confirm whether anything beyond the two proven
  defects is missing.
- No emulator or device visual/playback acceptance yet of: Party Pads
  (label + assign/reset touch), K-Book export cards (both exports),
  Interlude editor (preview + media panel), or the new countdown/interlude
  art on stage.

## Exact next action

Push the four commits to main and watch android-validation to green
(owner standing instruction: fix until green; the fc2b77a-era
"Controlled playback stopped advancing" failure is a known emulator
audio-clock flake — rerun once before investigating). Then hand the owner
the new preview build for device re-verification: Party Pads single label
+ working assign chips, K-Book single export list with working exports,
Interlude editor with visible preview and media slots, and the new
countdown/interlude art on stage.
