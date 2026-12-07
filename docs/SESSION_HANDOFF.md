# Session Handoff

Updated: 2026-12-07 18:05 PH (UTC+08:00)
Source revision: c9465d1
Branch: main (local only — NOT pushed; owner asked to keep this local)

## Current objective

Owner-requested KANTA stage and menu work, all local:
1. Score reveal videos (all five bands) that play muted with the per-score track.
2. Lyric size presets, screen-relative font, longer-cue readability, and a
   constant Up-next boundary.
3. A more visual "Hear My Voice" screen (rotary dial, section icons, lit ON
   toggles, chunky sliders).
4. The owner's uploaded KANTA poster as the default interlude image.
5. Three owner-supplied menu UI redesigns (Party Pads, PDF Songbooks, Interlude
   editor) ported to inflated constraint layouts.

## Completed work

- **Score reveal videos (50/65/80/90/100)** — `party/score-{50,65,80,90,100}.mp4`
  (1280×720 H.264, ~10 s each) bundled in `assets/party`; muted `TextureView`
  layer in `ScoreOverlay` (custom tier image > band video > static sticker),
  card auto-dismiss extended to the video duration, static-sticker fallback on
  a broken video. 80/90 added later as assets-only; the 50 and 65 renders were
  then refreshed to the owner's revised celebrations (assets-only swap, commit
  c9465d1).
- **Lyrics** — size control is five preset buttons (20/40/60/80/100) instead of
  a slider; `StageLyricLayout.preferredSize` converts the screen-proportional
  size with DIP (density, not font) scaling; the sung line owns its full height
  and is never shrunk for the upcoming line (long cues read fully before the
  next line advances).
- **Up-next boundary** — `StagePresenterImpl.updateTickerInsets()` always
  reserves the ticker's height, so lyrics and the standby prompt never cross the
  Up-next line when no song is queued.
- **Hear My Voice** — new `ui/VoiceDial` rotary knob replaces the gain slider;
  section nav buttons get leading icons; mic/monitor/scoring toggles light up
  green when ON; the input gain/gate sliders and the lyrics dim slider use a
  shared chunky track/thumb (`kanta_chunky_slider_*`).
- **Default interlude** — owner's `65114.png` bundled as
  `interlude/interlude-default.webp` (~315 KB); `InterludeStore.load` falls back
  to it when no custom image is set, and the interlude mode defaults to `image`.
- **Menu UI redesigns** — Party Pads (2×4 soundboard grid + mixer card), PDF
  Songbooks (import target + RecyclerView cards + two export cards), and the
  Interlude editor (pinned preview + static media drop-zone slots) are now
  inflated `ConstraintLayout` XMLs. All runtime tags and `SessionController`
  bindings preserved. `androidx.constraintlayout` added with its `appcompat`
  excluded.

## Active decisions and invariants

- Reveal videos always play **muted**; the per-score track (or custom tier
  sound) is the score's audio. The video's embedded AAC (a different mix) never
  plays. Flipping to the video's own audio is a deliberate one-line change.
- Custom tier image still wins over the built-in video.
- Reveal video is aspect-fit (letterbox on non-16:9) — the band text art is
  never cropped.
- Lyric size presets are the only offered sizes; out-of-range saved values
  (the old 0.75–1.5 slider) snap into 0.2–1.0 on load.
- AppCompat must stay OFF the classpath: it activates AppCompat lint checks
  across the codebase (29 pre-existing warnings) and the constraintlayout
  widgets use no AppCompat API. The dependency exclusion is pinned by a host
  test.
- Owner-supplied layout lint notes are resolved in the layouts, never by
  suppressing or adding lint debt.

## Working-tree and revision state

- Branch: `main`. Working tree clean after the handoff commit.
- Source revision: `a7ba5db` (HEAD, local). **NOT pushed to origin/main.**
- Local unpushed commits since the last pushed handoff (`163982a`):
  - `6105776` — score reveal videos (50/65/100)
  - `37eef4d` — session handoff (score videos)
  - `cc0eaf9` — lyric presets/readability, constant Up-next boundary, Hear
    visuals, default interlude, and the 80/90 score videos
  - `a7ba5db` — Party Pads / PDF Songbooks / Interlude editor menu redesigns

## Files changed (this session, by area)

- Score videos: `assets/party/score-{50,65,80,90,100}.mp4`,
  `SessionController.java`, `stage/ScoreOverlay.java`,
  `stage/StagePresenterImpl.java`, `test_android_score_video.py`.
- Lyrics/Up-next: `stage/StageLyricLayout.java`, `MainActivity.java` (presets +
  dim slider), `stage/StagePresenterImpl.java` (ticker inset),
  `SessionController.java` (scale clamp), `test_lyric_reading_and_boundary.py`,
  `test_stage_style_upgrade.py`, `test_imports_track_actions_and_songbook.py`.
- Hear screen: `ui/VoiceDial.java` (new), `ui/KantaMicVoiceScreen.java`,
  `res/drawable/kanta_chunky_slider_{track,thumb}.xml` (new),
  `res/drawable/kanta_toggle_on.xml` (new).
- Default interlude: `assets/interlude/interlude-default.webp` (new),
  `core/media/InterludeStore.java`, `settings/SettingsStore.java`,
  `test_interlude_default_image.py`.
- Menu redesigns: `res/layout/view_{party_pads,pdf_songbooks,
  interlude_editor}_redesigned.xml`, `res/layout/item_pdf_songbook_card.xml`,
  many `res/drawable/{bg_*,ic_*}.xml`, `MainActivity.java` (pads + interlude
  mount), `pdf/PdfSongbooks.java`, `ui/InterludeEditorWorkspace.java`,
  `app/build.gradle` (constraintlayout), `test_menu_ui_redesigns.py`,
  `test_pdf_songbooks_ui_upgrade.py`, `test_android_pdf_reader.py`,
  `test_android_interlude_pinned_workspace.py`.
- Owner docs updated in every commit for doc-sync (README, apps/android/README,
  ARCHITECTURE, TESTING, RECONSTRUCTION).

## Validation evidence

- `python3 -m pytest tools/tests/ -q` → **520 passed** (up from 489 at session
  start; new contracts in `test_android_score_video.py`,
  `test_lyric_reading_and_boundary.py`, `test_interlude_default_image.py`,
  `test_menu_ui_redesigns.py`, `test_pdf_songbooks_ui_upgrade.py`).
- Local `./gradlew assembleDebug coreRegression lint` → **BUILD SUCCESSFUL**;
  `verifyDebugLintDebt` reports **0 existing findings; no new lint debt**
  (a few lint iterations: unbraced player identity check, `setMinHeight` →
  `setMinimumHeight`, method reference to a non-`Runnable`, and resolving the
  owner layouts' HardcodedText / UseCompoundDrawables / UselessParent /
  DisableBaselineAlignment notes).
- Debug APK contains all five score videos (exact byte sizes) and
  `interlude-default.webp`.
- doc-sync: **PASS** on both `cc0eaf9` and `a7ba5db` (HEAD^..HEAD).
- Note: APK size — the universal debug APK is ~411 MB, dominated by the
  pre-existing GeckoView baseline (three `libxul.so`). Published release splits
  for 1024 are ~178–187 MB; +29 MB of videos + ~0.3 MB of the poster keeps
  every split far under the 400 MiB cap.

## Blockers and unverified areas

- **Nothing is pushed or published.** The CI `android-validation` gate has not
  run on any of these commits; no physical-device or emulator playback/visual
  acceptance of the reveal video, the lyric changes, the Hear dial, the default
  interlude, or the five redesigned menus has happened.
- `interlude-default.webp` asset path is verified (code opens
  `interlude/interlude-default.webp`, the file is in the source tree and the
  APK); only Android-side WebP decode/acceptance remains on-device.
- The three redesigned menus are visually faithful ports of the owner's
  constraint layouts, but layout metrics (grids, card heights) were not
  eyeballed on a real screen.
- AppCompat exclusion is verified by `grep` of the debug classpath and a host
  test, not by a runtime lint-mode check.

## Exact next action

Push `6105776` → `37eef4d` → `cc0eaf9` → `a7ba5db` → `470622e` → `1258e36` →
`c9465d1` (plus this handoff) to `main` (owner authorized 2026-12-07 for CI
validation), watch the `android-validation` runs and fix until green. Then verify
on a device — reveal video plays muted with the score track for all five bands;
lyrics preset buttons + long-cue readability; Hear dial and lit toggles; the
default interlude poster shows when no custom image is set; and Party Pads /
PDF Songbooks / Interlude editor / Imports / SoundFonts render the new layouts
with working triggers, import/export, and media slots.
