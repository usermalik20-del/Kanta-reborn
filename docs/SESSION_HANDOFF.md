# Session Handoff

Updated: 2026-12-06 07:05 PH (UTC+08:00)
Source revision: 704bcef44eafc78b58654f752c46830d2fae610c
Branch: main

## Current objective

Confirm the refined Android "Idle Stage" — next queued title/artist, play hint,
entry prompts, and the metallic gold SONG CODE digits — in the published preview
build on the owner's device, and obtain owner review of the pending session-handoff
documentation change.

## Completed work

- Idle stage UI (`apps/android`): `StagePresenceOverlay` renders the song code with a
  cached gold/champagne gradient and shadow; the equalizer was removed from the idle
  view; queue metadata (title/artist/next song) is projected from the controller; the
  queue group hides when empty; embedded and fullscreen input share one path;
  `MainActivity` coordinates the transition; prompts/hints live in `strings.xml`.
- Hosts: `StagePresenterImpl` and `StageSurface` bind the unfiltered controller queue
  snapshot to the presence overlay.
- Tests: `apps/android/app/src/androidTest/java/ph/kanta/reborn/IdleStageChecks.java`
  (plus `RuntimeChecks.java` wiring) and host-side
  `tools/tests/test_android_idle_stage.py`.
- Validation and publication: Android validation run `47575540048` succeeded and
  publishing run `47576601833` succeeded for `704bcef4`; the live v2 feed reports
  `versionCode` 1024, `versionName` `1.0.0.1024-preview`, `sourceCommit`
  `704bcef44...`, and three ABI artifacts (arm64-v8a, armeabi-v7a, x86_64).
- Session handoff system (this session, uncommitted): `docs/SESSION_HANDOFF.md`
  created as the compact current-state view, and the "Mandatory engineering process"
  section of `docs/ENGINEERING_ARCHITECTURE_CONTRACT.md` now requires an unconditional
  handoff read at the start of every coding session, treats it as a starting point
  rather than unquestioned truth, requires verifying its claims against `git status`,
  `git history` and the source, and requires update-or-replace at session end.
  `AGENTS.md` points at the contract so the agent-instruction chain reaches that rule.

## Active decisions and invariants

- Gold visuals use a static cached gradient plus shadow; no real-time shader work.
- Queue metadata is controller-owned; the stage only projects a snapshot (one queue).
- Fullscreen input must propagate through the same path as embedded input.
- `000000` is the empty-state song-code placeholder.
- The handoff is a compact current view and is replaced, never appended to; historical
  records (daily memory logs, CI ledgers, `docs/README_HISTORY.md`, checkpoints) stay
  the historical evidence and are not duplicated here.

## Working-tree and revision state

- Branch: `main`.
- Source revision: `704bcef44eafc78b58654f752c46830d2fae610c` — the last pushed and
  published commit.
- Working tree is **not** clean: `M docs/ENGINEERING_ARCHITECTURE_CONTRACT.md`,
  `M AGENTS.md` and `?? docs/SESSION_HANDOFF.md`. These handoff-system doc edits are
  intentionally uncommitted pending owner review; no other paths are modified.

## Files changed

Committed in `704bcef4`:

- `README.md`
- `apps/android/README.md`
- `apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java`
- `apps/android/app/src/main/java/ph/kanta/reborn/StageSurface.java`
- `apps/android/app/src/main/java/ph/kanta/reborn/stage/StagePresenceOverlay.java`
- `apps/android/app/src/main/java/ph/kanta/reborn/stage/StagePresenterImpl.java`
- `apps/android/app/src/main/res/values/strings.xml`
- `apps/android/app/src/androidTest/java/ph/kanta/reborn/IdleStageChecks.java`
- `apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java`
- `docs/ARCHITECTURE.md`
- `docs/RECONSTRUCTION.md`
- `docs/TESTING.md`
- `tools/tests/test_android_idle_stage.py`

Uncommitted (pending owner review):

- `docs/SESSION_HANDOFF.md` (new)
- `docs/ENGINEERING_ARCHITECTURE_CONTRACT.md`
- `AGENTS.md`

## Validation evidence

- `git status --short` → `M docs/ENGINEERING_ARCHITECTURE_CONTRACT.md`,
  `M AGENTS.md`, `?? docs/SESSION_HANDOFF.md`; nothing else.
- `git diff --check` → PASS (no whitespace errors).
- `python3 -m pytest tools/tests/test_android_idle_stage.py -q` → `4 passed`.
- `python3 tools/check-documentation-sync.py HEAD^ HEAD` → `Documentation sync: PASS.`
- `rg -n '^## ' docs/SESSION_HANDOFF.md` → the eight sections above.
- GitHub Actions run `47575540048` ("KANTA Android validation", head_sha `704bcef44`,
  event push) → `conclusion: success`.
- GitHub Actions run `47576601833` ("Platform-specific verified download publishing",
  head_sha `704bcef44`, event workflow_run) → `conclusion: success`.
- `curl https://kanta-public.vercel.app/updates.json` → `formatVersion` 2,
  `channel` `stable-reconstruction`, `versionCode` 1024, `versionName`
  `1.0.0.1024-preview`, `sourceCommit` `704bcef44...`, three ABI entries.

## Blockers and unverified areas

- No physical-device visual check of the gold SONG CODE digits yet; the rendered
  appearance on real hardware is unverified.
- The host-side test (`test_production_idle_binding_on_host_jvm`) executes the real
  binding method bodies against tiny `TextView` doubles, so it verifies binding logic,
  not Android text rendering or layout.
- The strongest runtime evidence is the CI emulator runtime walk (x86_64/swiftshader),
  not an owner device.
- The handoff-system doc edits remain uncommitted by owner request.

## Exact next action

The owner installs the published build `1.0.0.1024-preview` (sourceCommit `704bcef`)
through the in-app updater and verifies the gold SONG CODE digits on the idle stage in
portrait and landscape, with a long queued title/artist, and with accessibility font
scaling enabled.
