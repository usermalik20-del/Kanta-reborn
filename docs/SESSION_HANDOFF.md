# Session Handoff

Updated: 2026-12-10 04:58 PH (UTC+08:00)
Source revision: `566cab0` + uncommitted queue/layout repair and Stage badge
Branch: `main` (local working tree; no post-566cab0 changes pushed)

## Owner reports and objectives

1. Sony SO-51A / Android 12, KANTA 1.0.0.1061-preview: Up Next crashed on
   Reserve with `IllegalArgumentException` at `KantaQueueScreen.queueRow:516`.
   Stage search result rows are clipped/oversized vs the supplied mockup.
2. Before pushing, add the supplied `Kanta_iOS27_Stage_Song_Badge_Package`
   to display the current song title and artist on both Main Stage and
   fullscreen Stage.

## Changes in the local tree (not committed/pushed)

- **Reserve crash:** added `@id/kanta_queue_entry_id` to
  `res/values/queue_ids.xml`; queue row `setTag` and drag reorder `getTag`
  both use `R.id.kanta_queue_entry_id`. The old `setTag(0, entry.id)` keyed
  tag call caused Android's invalid resource-ID exception.
- **Stage search layout:** compact Stage match cards use fixed 52 dp row
  height and clickable/focusable TextViews (not framework-sized Buttons) for
  36 dp action pills; 4 dp spacing, 64 dp minimum reserve width, short
  `+ RESERVE` and `▶ PLAY` labels.
- **New StageSongBadge:** shared read-only Android view under
  `stage/StageSongBadge.java` with supplied glass background/mic well/vector;
  separate title/artist labels; long-title marquee; persistent idle text
  (“Ready to Sing” / “Select a song from K-Book”); 20dp start/24dp bottom
  safe margins plus system-bars/cutout and bottom ticker/dock obstruction.
- `StagePresenterImpl` embeds/binds the badge from current `Song`.
  `StageSurface` does the same in fullscreen and external-display projection.
  Removed the old centered title drawing in `StageView` and `LyricStage`;
  countdown spacing still honors the lyric-show-title setting.
- Added resources/strings and updated host regression pins. Updated
  apps/android README, architecture/testing docs and this handoff.

## Validation

- Successful: `:app:compileDebugJavaWithJavac`,
  `:app:compileDebugAndroidTestJavaWithJavac`, `:app:lintDebug`,
  `:app:verifyDebugLintDebt` (0 new findings). `:app:coreRegression` passes
  73,997 checks.
- Targeted Stage/badge/queue host tests: 26 passed; earlier relevant focus
  group 28 passed before badge addition.
- Before badge addition, full host suite: 547 passed, 2 stale unrelated
  expectations failed (`test_android_music_sources` old code-label string;
  `test_android_score_presets` old score threshold). Both mismatch current
  committed `HEAD`, not these edits. Re-run full suite after combined changes.
- Debug APK previously built/verified after the queue/layout-only fix;
  rebuild/verify it again after badge changes.
- SO-51A reachable through Shizuku. Existing installed signer is not yet
  verified against the debug APK signer; no install/uninstall attempted.
  Device visual, Reserve crash, fullscreen and idle acceptance not run.
- Documentation sync must use base `566cab0` and the new implementation
  commit SHA; an earlier uncommitted-tree check passed HEAD as both endpoints
  and therefore did not test the diff.

## Exact next action

Run full host suite, complete Android debug/release build + lint gates,
`git diff --check`, and documentation sync once the local changes are
committed (or use a temporary tree object/appropriate diff endpoint). Review
whether the configured badge should also overlay an active interlude/score
surface, then build and verify APK. Device acceptance: reserve in Up Next;
check Stage card clipping; play a song and verify title + artist on Main Stage;
open fullscreen and verify the same song identity, long-title marquee and
safe bottom-left placement; return to stage and verify idle state. Do not push
until owner is satisfied with device appearance; never uninstall to bypass
signer mismatch.
