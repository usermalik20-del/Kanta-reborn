# Session Handoff

Updated: 2026-12-08 02:02 PH (UTC+08:00)
Source revision: a0e5721
Branch: main (pushed to origin)

## Current objective

Owner-requested KANTA stage and menu work, now pushed and being driven through
CI validation to green (owner authorized 2026-12-07: "monitor the ci if issues
occur fix it until green"), followed by physical-device acceptance.

## Completed work

- **Score reveal videos (50/65/80/90/100)** — `party/score-{50,65,80,90,100}.mp4`
  (1280×720 H.264, ~10 s each) bundled in `assets/party`; muted `TextureView`
  layer in `ScoreOverlay` (custom tier image > band video > static sticker),
  card auto-dismiss extended to the video duration, static-sticker fallback on
  a broken video. 80/90 added as assets-only; the 50 and 65 renders were
  refreshed to the owner's revised celebrations (assets-only swap, c9465d1).
- **Lyrics** — five preset size buttons (20/40/60/80/100) instead of a slider;
  `StageLyricLayout.preferredSize` converts the screen-proportional size with
  DIP (density, not font) scaling; the sung line owns its full height and is
  never shrunk for the upcoming line; the upcoming-line preview is fitted at
  `fullSize * ratio` so it stays smaller than the cue (8757d14).
- **Up-next boundary** — `StagePresenterImpl.updateTickerInsets()` always
  reserves the ticker's height, so lyrics and the standby prompt never cross the
  Up-next line when no song is queued.
- **Hear My Voice** — `ui/VoiceDial` rotary knob replaces the gain slider;
  section nav buttons get leading icons; toggles light up green when ON;
  gain/gate and dim sliders use the shared chunky track/thumb
  (`kanta_chunky_slider_*`).
- **Default interlude** — owner's poster bundled as
  `interlude/interlude-default.webp`; `InterludeStore.load` falls back to it and
  the interlude mode defaults to `image`.
- **Menu UI redesigns** — Party Pads (2×4 soundboard grid + mixer card), PDF
  Songbooks (import target + RecyclerView cards + two export cards), Interlude
  editor (pinned preview + static media drop-zone slots), Imports tab
  (card-based sources), SoundFonts (code-built pack cards) — inflated
  `ConstraintLayout` XMLs (SoundFonts in code). All runtime tags and
  `SessionController` bindings preserved.
- **CI fix 1 — branding (7b97ca5)** — the redesigned Imports layout's album
  placeholder string and a comment carried the legacy product name; neutralized.
- **CI fix 2 — startup readiness (5981ff3)** — the ~29 MB reveal-video copy ran
  in `preparePads()` on the serial `io` executor that also queues the
  `startupAudioPrepared` marker, pushing cold-emulator startup past the 30 s
  readiness window; the copy now warms up on the idle `preparation` executor
  (`prepareScoreVideos`).
- **CI fix 3 — lyric preview size (8757d14)** — the readability rework sized the
  upcoming-line preview at the sung line's size; the emulator-only
  `StageLyricLayoutChecks` require it smaller (see Completed work, Lyrics).
- **CI fix 4 — theme-attr crash (a0e5721)** — the five redesigned layouts'
  `?attr/selectableItemBackground` bound to the AppCompat attr merged from the
  camera-view → appcompat dependency chain (the constraintlayout exclusion
  covers only constraintlayout's own branch); the framework-only KantaTheme
  never sets that attr, so inflation crashed on device ("Failed to resolve
  attribute"). The layouts now use the static `@drawable/kanta_selectable_ripple`
  and `tools/tests/test_layout_theme_attributes.py` forbids bare `?attr/`
  references in all res XML.

- **CI fix 5 — interlude media tags (0667695)** — the ported Interlude media
  slots lost the `kanta.visuals.interlude.{image,video}.{add,remove}` runtime
  tags (the host pin only covered the legacy code path); `InterludeEditorWorkspace`
  sets them on the static slots again.
- **CI fix 6 — Party Pads trigger type (0667695)** — redesigned pad tiles are
  ConstraintLayouts but the runtime contract requires the
  `kanta.party-pad.trigger.<slot>` view to be a Button; each tile now hosts a
  transparent full-tile Button (tag + trigger + refresh target).

## Active decisions and invariants

- Reveal videos always play **muted**; the per-score track (or custom tier
  sound) is the score's audio. The video's embedded AAC (a different mix) never
  plays. Flipping to the video's own audio is a deliberate one-line change.
- Custom tier image still wins over the built-in video; the reveal video is
  aspect-fit (letterbox on non-16:9) — the band text art is never cropped.
- Lyric size presets are the only offered sizes; out-of-range saved values
  (the old 0.75–1.5 slider) snap into 0.2–1.0 on load.
- **Theme attributes in res XML:** bare `?attr/...` is forbidden — the merged
  resource table contains AppCompat attrs via camera-view, and a bare reference
  silently binds to them instead of the framework attr. `?android:attr/...` is
  fine. Guard: `test_layout_theme_attributes.py`.
- Owner-supplied layout lint notes are resolved in the layouts, never by
  suppressing or adding lint debt (lint baseline is zero debt).

## Working-tree and revision state

- Branch: `main`, pushed to origin. Working tree clean after this handoff.
- Pushed this session: `163982a` (previous tip) → `6105776` (score videos
  50/65/100) → `37eef4d` (handoff) → `cc0eaf9` (lyric presets/readability,
  Up-next boundary, Hear visuals, default interlude, score 80/90) → `a7ba5db`
  (Party Pads / PDF Songbooks / Interlude redesigns) → `693af53` (handoff) →
  `470622e` (Imports) → `1258e36` (SoundFonts) → `c9465d1` (50/65 video
  refresh) → `7480201` (handoff) → `7b97ca5` (branding) → `5981ff3` (startup) →
  `8757d14` (lyric preview) → `a0e5721` (theme-attr fix) → `3644e20` (handoff)
  → `0667695` (interlude tags + pad trigger) → this handoff.

## Validation evidence

- `python3 -m pytest tools/tests/ -q` → **525 passed** (includes the new
  theme-attr guard, the live-workspace interlude tag pin and the pad Button
  trigger pin; was 489 at the start of the owner batch).
- Local `./gradlew assembleDebug coreRegression lint` → **BUILD SUCCESSFUL**;
  `verifyDebugLintDebt` → **0 existing findings; no new lint debt**.
- doc-sync and product-branding gates PASS on each pushed fix commit.
- CI `android-validation` results so far: 47800810957 FAIL (branding → fixed
  7b97ca5), 47821708939 FAIL (startup readiness → fixed 5981ff3), 47833861343
  FAIL (theme-attr crash → fixed a0e5721), 47852151434 FAIL (interlude media
  tags → fixed 0667695, which also proactively fixed the Party Pads trigger
  type before that check could run); the run for 0667695 is pending.

## CI state (2026-12-07 end of session)

`main` @ `73941eb` is **green**: run 47877493445 (KANTA Android validation)
succeeded on all steps, including `Android emulator runtime checks`. The
publishing workflow it triggered (47883854425) also succeeded. One transient
flake was observed along the way: the first run of fc2b77a failed with
"Controlled playback stopped advancing" (a 30 s position-advance await during
the camera/mic/audio concurrency section); an immediate rerun of the same
code on a fresh emulator passed, so it was treated as an emulator audio-clock
flake, not a code regression. If it recurs on the same line, investigate the
audio pipeline rather than the redesign code.

## Blockers and unverified areas

- The a0e5721 CI run is not yet green — this fix is inferred correct from the
  resource-table decode (0x7f0201c7 = AppCompat `attr/selectableItemBackground`
  in the built APK) and the emulator log, not yet proven by a passing run.
- No physical-device or emulator visual/playback acceptance yet of: the reveal
  videos (muted + score track, all five bands), lyric presets and long-cue
  readability, the Hear dial and lit toggles, the default interlude poster, or
  the five redesigned menus.
- `interlude-default.webp`: path verified in source and APK; on-device WebP
  decode/acceptance still outstanding.
- AppCompat is still **merged as resources** via camera-view (classes and
  resources); only the constraintlayout branch excludes it. A full classpath
  exclusion was not attempted because camera-view's runtime usage of AppCompat
  classes is unverified and a global exclusion would be an untested
  classpath change; the theme-attr guard contains the failure mode in the
  meantime.

## Exact next action

CI is green (73941eb). Device-verify next: reveal video
plays muted with the score track for all five bands; lyric preset buttons and
long-cue readabilitbuilds. Then device-verify: reveal video
plays muted with the score track for all five bands; lyric preset buttons and
long-cue readability; Hear dial and lit toggles; default interlude poster when
no custom image is set; and Party Pads / PDF Songbooks / Interlude editor /
Imports / SoundFonts render the new layouts with working triggers,
import/export, and media slots.
five bands; lyric preset buttons and
long-cue readability; Hear dial and lit toggles; default interlude poster when
no custom image is set; and Party Pads / PDF Songbooks / Interlude editor /
Imports / SoundFonts render the new layouts with working triggers,
import/export, and media slots.
/export, and media slots.
five bands; lyric preset buttons and
long-cue readability; Hear dial and lit toggles; default interlude poster when
no custom image is set; and Party Pads / PDF Songbooks / Interlude editor /
Imports / SoundFonts render the new layouts with working triggers,
import/export, and media slots.
