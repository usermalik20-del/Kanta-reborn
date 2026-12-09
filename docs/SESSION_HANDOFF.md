# Session Handoff

Updated: 2026-12-10 01:30 PH (UTC+08:00)
Source revision: main @ 8005503 + local Uncommitted (do not assume pushed)
Branch: main (local working tree, NOT pushed)

## Current objective

Implement the owner's "search & queue UI package v2" (zip:
kanta_search_and_queue_ui_package_v2.zip) — refactor it into the current
codebase: (1) the Up Next tab becomes the 54/46 split command center
(search capsule + 7 chips + result cards above the reserved queue with
NEXT UP spotlight and drag reorder), (2) the Stage search results become
compact karaoke cards with RESERVE / PLAY / bookmark pills.

## Completed work (local, validated)

- **KantaQueueScreen rewritten** (ui/KantaQueueScreen.java,
  programmatic-only as before): 0.54 search pane / divider bar / 0.46 queue
  pane. Search capsule `kanta.queue.search` with 200 ms debounce, seven
  single-select chips (`kanta.queue.chip.*`), result cards with code badge
  + artwork + mic + format/genre pills + bright `+ RESERVE` that flashes
  `✓ ADDED` 800 ms before committing. Reserved rows: 6-dot drag handle
  (350 ms long-press, drop commits a full id order), index-0 gets
  `bg_reserved_next_up` + `01 NEXT UP` + sing-now, `Reserved by <singer>`
  (Me when empty). Legacy `kanta.screen.queue.back` header and the
  `kanta.queue.add-songs` CTA are removed (host-pinned negation).
- **MainActivity wiring**: fields `queueEntry`/`queueFilter`/
  `queueSearchGeneration`/`queueScreenRef`; `queueLookup()` mirrors the
  Stage lookup (same `searchWorker` + numeric ranking) with token/tab/
  instance/catalog fences; chips are keyword predicates over
  title/artist/filename plus saved-playlist membership for Favorites;
  `onReordered` finds the displaced entry and calls `session.move`.
- **HomeScreen Stage cards**: `stageMatchCard()` (code badge, mic +
  uppercase title, artist + pills) with the same
  `kanta.stage.match.*` tags, content descriptions and generation guards;
  dock sized to two cards (118 dp). `R.string.stage_playlist` and
  `label_add_songs_to_queue` removed with the CTA they labelled;
  `kanta_remove_color` removed (orphaned by the old queue rows).
- **Resources**: the ten package drawables copied verbatim (names kept);
  `queue_*` strings + `queue_song_count` plural added. The package's
  colors XML is NOT referenced (programmatic build; lint would flag it
  unused) — its values are private ints in the screen.
- **Device walk updated** (RuntimeChecks.java): Queue step types the
  fixture code into `kanta.queue.search`, clicks the card RESERVE (found
  by the Stage-shared content description) and asserts the queue append,
  then removes the entry. Stage dock tab is the back path.
- **Host pins**: new `tools/tests/test_android_queue_search_screen.py`
  (7 tests, negation-proof); updated pins in test_android_home_layout,
  test_android_stage_result_actions, test_android_playlists (behavior
  still pinned; only the old row-design source strings changed).
- **Docs synced**: README.md (user note), apps/android/README.md,
  docs/ARCHITECTURE.md, docs/TESTING.md, this handoff.

## Validation (this environment: PRoot Alpine, no device/emulator)

- `:app:assembleDebug :app:lintDebug :app:coreRegression
  :app:assembleDebugAndroidTest` → BUILD SUCCESSFUL; coreRegression
  73997 checks; lint gate (verifyDebugLintDebt) 0 new findings.
- `:app:assembleRelease :app:lintRelease` → BUILD SUCCESSFUL.
- `python3 -m unittest discover -s tools/tests` → OK (466 tests).
- `check-product-branding.py` 4 checks PASS; `check-java-structure.py`
  214 files clean.

## Unverified / known risks

- **No CI run, no device/emulator**: the RuntimeChecks rewrite is
  compile-validated (`assembleDebugAndroidTest`) but not device-executed.
  The drag-reorder and chip UI have never run on a device.
- Chips are keyword predicates (no genre metadata in the library); a
  library without "rock"/"pop" text in title/artist/file will show empty
  chips — by design, not a bug.
- RESERVE feedback delays the commit 800 ms (package behavior); a publish
  within that window rebuilds the screen but the queued commit still lands
  (fenced on song id, not view).
- `test_android_music_sources.py::test_imports_keep_filename_index_and_
  source_local_duplicates` still fails on main (pre-existing, from merged
  #229) — NOT caused by this work.

## Exact next action

Owner device-acceptance on a fresh build: (1) open Up Next → type a code,
check chips, RESERVE from a card, drag-reorder, Clear All; (2) Stage
search → card layout + RESERVE/PLAY/bookmark. Then push to main and
let android-validation run (the emulator walk exercises the new Queue
device-walk code). If the owner wants a signed preview, that happens
after a green android-validation.
