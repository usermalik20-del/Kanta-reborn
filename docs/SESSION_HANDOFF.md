# Session Handoff — 2026-12-17 (Stage interlude + match-action fixes)

## State

Branch `fix/stage-interlude-and-match-actions` on top of `origin/main`
(`a28c076`, which includes the merged PR #243 portamento fix). Fix is
implemented and validated locally; device visual acceptance is the owner's
next step after merge/publish.

## Problem (device screenshot, v1.0.0.1124)

Three defects on the Stage:

1. **Interlude lingered during playback** — with the song already playing
   (0:01 / 2:39) and lyrics loaded, the pre-song interlude (interlude artwork
   carrying the countdown "3" + the "Get ready to sing…" line) still owned the
   stage. `interludeShownNow()` was true for any position before the first
   sung cue, so the waiting interlude survived the whole intro.
2. **Countdown "3" visible during playback** — the "3" is baked into the
   user's interlude artwork, so it disappears with the interlude (item 1).
3. **Match-row actions mangled** — the Reserve / Play / Add-to-playlist
   buttons above the stage: the Play action combined a compound-drawable play
   icon with the text label "▶ PLAY", which wrapped to "PLA / Y" in the 40dp
   pill (double play glyph + wrapped text); compound-drawable glyphs were not
   centred in the pills.

## Changes

- `SessionController.interludeShownNow()` returns false while the current
  song is actually playing (`playing == true`) and carries timed lyrics.
  All interlude gates (embedded `StagePresenterImpl`, fullscreen/PiP
  `StageView`, `InterludeVideoHost`, watermark) drop interlude text/artwork/
  video the moment audio starts; the lyric stage owns the stage from its
  first preloaded (dim) line. Cueless songs keep the interlude during
  playback (their only stage content); between-song wait (nothing playing)
  is unchanged.
- `HomeScreen.addMatchAction` (label parameter removed) builds the three
  Stage match-row actions as icon-only `ImageView` pills: one
  `CENTER_INSIDE` glyph centred in the same 40×36dp geometry. Tints, pill
  backgrounds, tags (`kanta.stage.match.*`), content descriptions and the
  generation-fenced click dispatch are unchanged.
- Contract pins re-pinned (stale on base `a28c076`):
  - `test_android_stage_result_actions.py::test_direct_play_does_not_change_
    up_next` — was pinning the removed "+ RESERVE" label (pre-existing red on
    base); now pins icon-only construction and the absence of the old label
    literals.
  - `test_android_tsf_parity_midi_wiring.py::QueueInteractionTests::
    test_search_result_actions_use_uniform_icon_bounds` — was pinning the
    off-centre `setBounds(18dp)` compound-drawable approach; now pins
    ImageView + CENTER_INSIDE + fixed 40×36dp cell.
- Docs: dated 2026-12-17 entries in `docs/ARCHITECTURE.md` and
  `apps/android/README.md`.

## Validation (local, base `a28c076`)

- Baseline on base before edits: `tools/tests` = 3 failed / 591 passed
  (`test_android_music_sources`, `test_android_score_presets` — unrelated,
  pre-existing; `test_android_stage_result_actions` — stale pin in this
  change's area).
- After changes: `tools/tests` = **2 failed / 592 passed** — only the two
  unrelated pre-existing failures remain; the stale result-actions pin now
  passes.
- `./gradlew assembleDebug ktlintCheck detekt`: **BUILD SUCCESSFUL**
  (compileDebugJavaWithJavac executed; lintDebug ran; app-debug.apk
  produced, all ABIs).
- NOT done: device visual acceptance (Stage screenshot check: interlude gone
  during playback with dim first lyric line; three centred icon pills in the
  match rows above the stage).

## Next action

1. Push branch, open PR on `usermalik20-del/Kanta-reborn` (CI: android
   validation + contracts + doc-sync).
2. Owner merges on green, publishes, installs on device and verifies:
   - Start a MIDI song → at 0:00 the interlude shows; the moment audio
     starts the interlude (sticker + "3" + text) is gone and the first lyric
     line is visible (dim) during the intro.
   - Search a song on the Stage → the three row actions are icon-only and
     centred (no "PLA / Y" wrapping).
3. The two pre-existing contract failures (`test_android_music_sources`,
   `test_android_score_presets`) are unrelated drift on main and should get
   their own focused re-pin if the owner wants them green.
