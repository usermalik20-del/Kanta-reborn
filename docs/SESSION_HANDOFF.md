# Session Handoff — 2026-12-29 (white songbook + fullscreen dock, both merged)

## State

`main` is green. Both owner-directed redesigns of 2026-12-29 are merged and
live through the publish pipeline:

- **PR #267** (squash `ddf7cdd`) — white three-column print songbook.
- **PR #266** (squash, merged 2026-12-29) — fullscreen dock in both
  orientations. Main-push validation for it was still running when this
  handoff was written; the publish pipeline then ships the combined build.

`/tmp/kanta-sb` (feat/songbook-white-3col worktree) is stale — the branch
was deleted server-side by the squash merge; the worktree can be removed.

## What changed

1. **Songbook (`SongbookPdf.java`, `SongbookLogo.java`)** — white print
   document: navy-on-white wordmark (design master re-issued 512x236) with
   album title + song count, brand-blue divider, three equal columns of
   Title | song number | singer (111 songs/page, column-major), row
   hairlines, gutter rules, "KANTA Songbook / Page N of M" footer.
   Regression re-pinned with palette negation of the retired navy tokens.
2. **Fullscreen (`MainActivity.java`, `FullscreenHud.kt`)** — no forced
   landscape; the utility pane (search, transport, keypad) is a layout
   sibling of the stage (right column landscape / bottom row portrait,
   re-docked on rotation); chevron toggles it, open by default, closed =
   GONE so the stage fills the screen; old bottom HUD dock (time/transport/
   Up Next) removed. `RuntimeChecks` fullscreen walk re-pinned to the dock;
   orphaned `stage_restart` string removed (caught by the CI lint-debt
   gate — see Ledger below).

## CI ledger for this session

- #266 first run RED: `verifyReleaseLintDebt` flagged `R.string.stage_restart`
  newly unused (only consumer = retired bottom dock). Fixed in `2b8473a`
  (string removal + RuntimeChecks re-pin) — local androidTest compile
  caught a ViewGroup cast before the push.
- #266 then stopped triggering CI: after #267 merged first, the PR went
  CONFLICTING (both PRs prepended entries to the same docs files) and
  GitHub skipped the paths-filtered workflow. Resolved by merging main
  into the branch, keeping both 2026-12-29 doc entries (fullscreen above
  songbook) and rewriting the README note line. Run on `3956e5a`:
  documentation-sync PASS, android PASS (7m3s), website correctly skipped.
- Lesson bank: run ktlint/detekt/compileDebug + androidTest compile locally
  before pushing; expect doc-entry conflicts when two PRs share a docs
  journal and one merges first.

## Validation (local, pre-merge)

- Host suite: 544/544 OK (both worktrees).
- `SongbookPdfRegressionTests`: 145 checks OK; rendered sample pages
  visually verified (page 1 full 3 columns, page 2 partial).
- Gradle local: ktlintCheck + detekt + compileDebugJavaWithJavac +
  compileDebugKotlin + compileDebugAndroidTestJavaWithJavac all PASS.
  (Sandbox CMake/NDK configure is broken — x86_64 clang missing; CI is
  the authority for native.)

## Next action

1. Confirm the main-push validation run for the #266 merge is green, then
   the `Platform-specific verified download publishing` run (it must build
   the combined build, publish to Kanta-release-packages, and refresh
   updates.json / downloads.json / Vercel).
2. Verify the live OTA feed (`https://kanta-public.vercel.app/updates.json`)
   serves the combined commit and the release repo tag matches the merge
   commit exactly.
3. Owner device check (not agent-verifiable): fullscreen in portrait and
   landscape (dock beside/below stage, chevron toggles, stage fills screen
   when dock closed) and a generated songbook PDF in the app.
4. Remove the stale `/tmp/kanta-sb` worktree when convenient.
