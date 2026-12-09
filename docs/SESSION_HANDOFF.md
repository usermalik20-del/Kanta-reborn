# Session Handoff

Updated: 2026-12-10 05:54 PH (UTC+08:00)
Source baseline: `6c2f0e2` + local UI refinement (not committed or pushed)

## Owner's current request

- Move the Main Stage title/artist badge adjacent to the KANTA logo.
- In fullscreen, place it below the fullscreen close/toggle icon.
- Compact badge height.
- Up Next: fixed search/chip header, fixed Next Up row, independently
  scrollable results and rest of setlist; navigation stays fixed and the
  page itself does not move.
- Selectively incorporate the provided `Kanta_iOS27_LiquidGlass_Stage_Refactor`
  package, without discarding stable app contracts.

## Local changes (not committed/pushed)

- `StageSongBadge` is now compact: 24 dp mic well, 4 dp vertical padding,
  13/11 sp title/artist. Main Stage uses top-left anchoring after the KANTA
  mark; fullscreen uses top-left anchoring below the close icon, both respect
  system/cutout insets. Existing current-song and idle bindings remain.
- Up Next result/search header and filter chips stay fixed over a result-only
  ScrollView. Divider and queue frame remain fixed. Next Up is in a separate
  fixed row; only later reservations scroll in the second ScrollView. Queue
  root disables nested scrolling. Drag can cross the fixed-row boundary and
  submits the full UUID order; MainActivity applies every reorder move.
- Queue tab moves its body out of the generic page NestedScrollView and into a
  bounded fixed viewport, leaving the bottom nav outside. Ordinary utility
  pages restore the body to the original stable parent.
- Integrated selective package visuals: `KantaLiquidGlass` helper; glass
  queue search/result/reserved cards, compact floating Up Next ticker,
  liquid transport capsules and jewel/slim keyboard surfaces. Removed three
  queue drawable resources made unused by the new styling. Did NOT replace
  StagePresenceOverlay wholesale or add package's idle Play Now action; those
  changes were not requested and would change tested standby behavior.
- Docs updated: README, Android README, ARCHITECTURE, TESTING and this handoff.

## Validation

- Android debug/release assemble, debug/release lint and lint-debt checks,
  `coreRegression` (73,997), debug androidTest compile/assemble — all passed
  after the main UI changes. Latest rerun after the full-order callback change:
  Java compile + androidTest compile + lintDebug + verifyDebugLintDebt +
  coreRegression passed.
- Focused UI tests most recently: 48 passed. Earlier package/Stage-focused
  set: 73 passed before the last callback expectation update.
- Full host suite: 548 passed, 3 failed. Two are known stale committed-base
  expectations (`test_android_music_sources` expects obsolete song-code text;
  `test_android_score_presets` expects old score threshold). The third,
  `test_android_transport_icons`, was updated to assert pressed/focused states
  in the new helper; rerun full suite after that change.
- `git diff --check` passes. No device/emulator visual acceptance or APK install.
  User's prior SO-51A signer mismatch caution still applies.
- Documentation sync remains to run against the exact committed final SHA;
  uncommitted `HEAD` as base and head is not valid evidence.

## Exact next action

Run full host suite, the complete Android debug/release build+lint gates,
`coreRegression`, androidTest compile, APK verification and docs-sync after
commit. Review the staged diff, then commit and push the requested refinement;
run exact-head Android CI. Owner/device acceptance still needed for badge
placement/height, logo collision, multi-song pinned Next Up, independent
scrolling, drag crossing the Next Up boundary, and fixed nav on the SO-51A.
