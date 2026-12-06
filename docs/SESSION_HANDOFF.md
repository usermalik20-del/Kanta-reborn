# Session Handoff

Updated: 2026-12-07 07:35 PH (UTC+08:00)
Source revision: 6105776
Branch: main (local only — NOT pushed; owner asked to keep this local)

## Current objective

Owner request: add the three uploaded score videos (50.mp4, 65.mp4, 100.mp4,
named by score band) as score videos that play together with the already
bundled per-score tracks. The remaining two score videos (80, 90) arrive
later. Implemented locally; deliberately not pushed or published.

## Completed work

- **Score reveal videos (50/65/100)** — `party/score-{50,65,100}.mp4`
  (1280×720 H.264, ~8.6/9.8/10.6 MB, ~10 s each, embedded AAC present but
  unused) bundled in `assets/party`; `SOUND_LICENSES.txt` notes owner
  licensing and the muted playback.
- **SessionController**: `preparePads` copies the videos into the `party-v1`
  cache per band (each band optional — one missing video never fails the
  party load), with an equal-length skip so startups don't re-write 29 MB;
  durations probed on the copy thread; `scoreVideoFor(tier)` /
  `scoreVideoDurationMs(tier)` expose them, indexed by `scoreTrackIndex`.
- **ScoreOverlay**: new muted `TextureView` layer between the static BGP
  `ImageView` and the score content. Branch order: custom tier image >
  built-in band video > static sticker. The video plays at
  `setVolume(0f, 0f)` (the per-score track is the score's audio), its
  probed duration extends the card's auto-dismiss to
  `max(celebration, videoDuration) + 900 ms`, a broken/missing video falls
  back to the static sticker (the reveal never goes dark), and the player
  is released on dismiss, window detach and surface destroy with a
  generation guard dropping stale callbacks.
- **StagePresenterImpl**: stages the band video at reveal
  (`setBandVideo(session.scoreVideoFor(tier), session.scoreVideoDurationMs(tier))`)
  — audio priority (custom tier sound > per-score track > built-in cue) is
  untouched.
- **New host contract test** `tools/tests/test_android_score_video.py`
  (10 tests); **owner docs** updated for doc-sync (README, android README,
  ARCHITECTURE, TESTING, RECONSTRUCTION).

## Active decisions and invariants

- The reveal video is always MUTED: the per-score track (or custom tier
  sound) is the score's audio. The video's embedded AAC (a different mix
  from the MP3s, verified uncorrelated) never plays. If the owner wants the
  video's own audio instead, that is a deliberate one-line change, not a
  default.
- Bands without a video (80, 90) keep the static BGP sticker; adding the
  two later videos is assets-only (the copy loop is generic and optional
  per band).
- Custom tier image still wins over the built-in video (explicit user
  choice > built-in).
- The video is aspect-fit (letterbox with clean black bars on non-16:9
  stages) — the band text art is never cropped; same scaling behaviour as
  the interlude video.
- The score number/tier/breakdown still render over the video (same as over
  the sticker today).

## Working-tree and revision state

- Branch: `main`.
- Source revision: `6105776` (HEAD, local). **NOT pushed to origin/main**
  (owner asked to keep it local for now).
- Working tree is clean after the handoff commit.

## Files changed

Committed in `6105776`:

- `apps/android/app/src/main/assets/party/score-50.mp4` (new)
- `apps/android/app/src/main/assets/party/score-65.mp4` (new)
- `apps/android/app/src/main/assets/party/score-100.mp4` (new)
- `apps/android/app/src/main/assets/party/SOUND_LICENSES.txt`
- `apps/android/app/src/main/java/ph/kanta/reborn/SessionController.java`
- `apps/android/app/src/main/java/ph/kanta/reborn/stage/ScoreOverlay.java`
- `apps/android/app/src/main/java/ph/kanta/reborn/stage/StagePresenterImpl.java`
- `tools/tests/test_android_score_video.py` (new)
- `README.md`, `apps/android/README.md`, `docs/ARCHITECTURE.md`,
  `docs/TESTING.md`, `docs/RECONSTRUCTION.md`

## Validation evidence

- `python3 -m pytest tools/tests/ -q` → 499 passed (was 489 before this
  change; +10 new).
- Local `./gradlew assembleDebug coreRegression lint` → BUILD SUCCESSFUL
  (one lint iteration: SuspiciousIndentation on an unbraced player-identity
  check, fixed with braces).
- Debug APK contains all three videos at exact source byte sizes, stored
  uncompressed; `ftypmp42` header verified in the packaged bytes.
- APK size: the universal debug APK is ~389 MB, dominated by the
  pre-existing GeckoView baseline (three `libxul.so`, ~435 MB total) — not
  this change. Published release splits for 1024 are ~178–187 MB each;
  +29 MB of videos keeps every split far under the 400 MiB cap.

## Blockers and unverified areas

- **Nothing is pushed or published.** The emulator runtime gate
  (CI `android-validation`) has NOT exercised the video reveal; no
  physical-device or emulator playback of the reveal video has happened.
  The videos are standard H.264/AAC MP4s that decode in ffprobe, but
  Android-side playback acceptance is open.
- Visual fit of the score number over the video (busy centre frame) is
  unverified on a real screen.
- Video playback was designed muted per the owner's "backing sound already
  added" phrasing; if the owner actually wants the video's own audio,
  flip `setVolume(0f, 0f)` to normal party volume in
  `ScoreOverlay.attachVideoPlayer` (and update the pinned test).

## Exact next action

When the owner is ready: push `6105776` (plus this handoff) to main,
watch the `android-validation` run, and verify the reveal on a device
(video plays muted with the score track for 50/65/100; 80/90 unchanged).
Then repeat the asset-only step when the 80/90 videos arrive
(rename to `score-80.mp4` / `score-90.mp4` in `assets/party`; no code
change needed).
