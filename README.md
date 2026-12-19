## 2026-12-19 — KTV ping-pong lyrics (staggered vector-outline look)

- **Lyric alignment "Bottom" (the default) and "Pingpong"** now render the classic
  KTV look: the sung row sits left and the waiting row right in the lower third,
  both in white with a crisp vector outline; the sung prefix wipes from a black
  rim to a deep navy rim (`#0A2E75`).
- The **"Classic" pill is unchanged** (Claude's navy-sweep variant) and the
  Center/Left shadow looks are untouched; the standby interlude keeps its own
  glow/shadow styling.
- Editor live preview (Interlude editor) mirrors the staggered pair.
- Waiting-line opacity now defaults to 100% for solid white standby rows.

## 2026-12-19 — Fix Interlude editor: panel switch now clears previous panel content

- **Interlude editor** tabs now correctly show only their dedicated controls. A missing `removeAllViews()` call in `setPanel()` caused all panels' content to stack on each switch; the fix clears `interludePanelDynamic` before building the new panel.

# KANTA — Your music. Your stage.

> **Note:** The Interlude editor now uses LinearLayout (was CoordinatorLayout) for reliable rendering.

> **Note:** The Interlude editor now uses LinearLayout (was CoordinatorLayout) for reliable rendering.

## 2026-12-18 — Interlude editor layout fix; title card width clamp; countdown stickers; editor refactor

- **Interlude editor** now uses a simple LinearLayout (was CoordinatorLayout) so the
  intermission page content renders correctly — the NestedScrollView no longer
  requires a layout_behavior.
- **Title / Singer card** now clamps its font so long song titles never run past the
  stage edges in portrait or embedded mode (shrinks to 88% of width).
- **All six countdown stickers** (5…1, GO) now use the same pink-haired mascot art style
  at 2048×2048.
- **Interlude editor** completely refactored:
  - Compact inline header (back icon + title on one line)
  - Pinned upper section: live preview (16:9) + 2×4 category grid never scrolls
  - Per-tab scrollable panel with independent scroll memory for all 8 tabs
  - Dynamic bottom padding for floating nav bar + IME insets
  - Media slots: permanent Replace/Remove buttons (no temporary visibility toggles)

## 2026-12-18 — Pre-song sequence: grand title card, interlude intro, 5-second countdown

- **Title / Singer card** now clamps its font so long song titles never run past the
  stage edges in portrait or embedded mode (shrinks to 88% of width).
- **All six countdown stickers** (5…1, GO) now use the same pink-haired mascot art style
  at 2048×2048.
- **Interlude editor** completely refactored:
  - Compact inline header (back icon + title on one line)
  - Pinned upper section: live preview (16:9) + 2×4 category grid never scrolls
  - Per-tab scrollable panel with independent scroll memory for all 8 tabs
  - Dynamic bottom padding for floating nav bar + IME insets
  - Media slots: permanent Replace/Remove buttons (no temporary visibility toggles)

## 2026-12-18 — Pre-song sequence: grand title card, interlude intro, 5-second countdown

Every played song now opens the same way: a **grand title card** (song title + singer,
centred, with a decorative rule and a soft entrance) for about three seconds, then the
**interlude image** owns the intro while the backing track waits for the first sung line,
and the **vocal countdown** lands about five seconds before the lyrics begin — the
interlude is gone by the time the count starts and never lingers with it. The countdown
length is still the user's setting (default is now 5).

Also fixed: in **Classic** alignment on narrow portrait stages the staggered pair is now
capped to 90% of the stage width with the font shrunk so both rows stay on a single line
(the embedded main stage no longer wraps a row to the opposite edge).

## 2026-12-18 — Fullscreen landscape only, size slider, classic color, interlude + countdown lyrics

- **Fullscreen is landscape-only.** The fullscreen button enters landscape directly; Portrait is removed from the Display orientation setting (Auto / Landscape only), and closing fullscreen restores the app's orientation lock. The standby Stage now has two modes: embedded and fullscreen landscape.
- **Lyric size is one free slider**, 20%–200% in 5% steps, default 60%; the value label and the mini stage preview follow every drag. The preset buttons are gone.
- **Font changes apply to the current view immediately** — selecting a lyric font in any Intermission panel updates the live stage you are looking at (embedded, fullscreen or external), not only the next style change.
- **Classic alignment follows the active lyric color** for unsung text (white stays the default), and on wide fullscreen-landscape stages the staggered pair is capped and centred instead of pinned to the screen edges.
- **The interlude stays until the first sung line**, and during the vocal countdown the dim first lyric line now shows alongside it.

## 2026-12-17 — Lyric stage: new "Classic" karaoke alignment

The lyrics style editor's alignment row gains a fourth option, **Classic**:
the sung line sits on the left and the next line on the right inside the same
block, unsung text renders as a white fill with a black outline, and the
sweep paints the already-sung part navy with a white outline — the classic
karaoke look. The outline thickness follows the existing Text outline setting
(none / thin / thick), and the row gap widens with the font size. All other
alignments keep the existing shadow look, and the standby interlude is never
affected.

## 2026-12-17 — Stage: interlude clears when the song starts; icon-only match actions

Stage follow-up from a device screenshot (v1.0.0.1124). The pre-song interlude
(sticker and message, including its countdown artwork) no longer stays on the
stage after the song has started playing: the moment audio starts, the lyric
stage takes over from its first line (dim during the intro). Songs without
timed lyrics keep the interlude as their stage content, and the between-song
wait is unchanged. The three actions on each Stage search-result row above the
stage (Reserve, Play, Add to playlist) are now icon-only and centred — the
wrapping "PLAY" text label that rendered as "PLA / Y" is removed.

## 2026-12-17 — MIDI pitch safety for extreme RPN/portamento data

The Android SoundFont wrapper now protects playback from portamento and extreme pitch-control sequences such as the `Later` opening. Root cause: the E7 engine's MIDI-spec portamento renders a lead channel that sets CC65=127 with a long CC5 glide time as a sustained sliding tone (the "howl") that the reference karaoke arrangement does not have; the file's RPN-0 pitch-bend range is actually a normal 2 semitones, so clamping pitch bend alone does not remove it. KANTA therefore treats E7 portamento as intentionally unsupported at the wrapper boundary — CC65 (portamento switch) and CC84 (one-shot) are dropped before reaching the engine — restoring the pre-E7 behaviour the SHUB song corpus was authored against, while ordinary notes and pitch bend are unchanged. The RPN-0 pitch-bend data-entry clamp (±24 semitones) and the `tsf_reset_channels()` call on seek replay are retained as secondary guards. The fix is a global decision at the safety boundary, not a song-name special case. A negation-proofed native regression (`portamento_neutral_checks`) fails on the unfixed engine (the note onset glides off-pitch) and passes with the fix; a spectrogram A/B against the reference karaoke track confirms the sweeping glide is replaced by discrete notes. Focused host wiring tests, native SoundFont regression, assembleDebug, lint, ktlint and detekt pass locally. Device A/B listening remains the final acceptance step.


## 2026-12-16 — SoundFont output headroom adjustment

The Android SoundFont wrapper now starts the synth at **-3 dB global gain** instead of -9 dB. This restores 6 dB of output level for the reported minimal/quiet instruments while retaining 3 dB of peak headroom; Android `AudioTrack` still owns the user volume control. The output limiter remains user-controlled and off by default. The submitted playback capture measured approximately -30 LUFS integrated with a -10.4 dBTP peak before this adjustment, confirming the issue was objectively under-level rather than only a timbre preference. Native SoundFont regression tests remain green; device listening is required to confirm punch and avoid clipping with the user's soundfont and songs.


## 2026-12-16 — Audio controls and queue interaction release follow-up

The Android follow-up adds persisted output controls and queue interaction polish. The new SoundFont output limiter is exposed through native C, JNI, playback-worker dispatch, and the SoundFonts page; it is **off by default** and only changes audio when the user enables it. Reverb pre-delay is exposed as a persisted 0–100 ms slider and is applied on the playback worker. Existing reverb/chorus controls remain compatible. Up Next search results now provide Reserve, Play, and Add to playlist actions; result scroll position is retained across session publishes/reservations, and action icons use fixed 18dp glyph bounds and aligned 36dp action cells for consistent sizing. Countdown presentation is lyric-aware: when timed lyrics exist, the large sticker does not cover them and the lyric-stage countdown dots remain available. Local validation: focused host wiring tests, `assembleDebug`, lint, ktlint, detekt, and the native SoundFont regression pass. Device UI/audio acceptance remains separate.


## 2026-12-16 — TinySoundFont E0–E15 re-pin (`40cb7de`) + new engine highlight banner

The vendored TinySoundFont is pinned to fork `usermalik20-del/tinysoundfont` main `40cb7de6f45c994732536254f7343a05071d818b` (release `kanta-vendor-40cb7de`), moved from `ec03b9b` (42 commits): vendor packaging (E16) + A/B parity harness (E1), E7 MIDI-spec portamento, E9 same-note retrigger + FluidSynth-style weighted voice stealing, E10 per-voice effect buses with Freeverb reverb, E11 spec-correct SF2 modulators, E12 GS Tone Modify/drum NRPNs (opt-in), E13 stereo-linked output limiter (off by default), E14 zero-copy sample APIs (the app's mapped-lazy entry points are unchanged) and E15 ARM render perf (bit-identical audio). `tsf.h` and `HARDENING.md` are byte-identical to the fork revision; `PROVENANCE.json` records the revision and the SHA-256 of each vendored file; `stb_vorbis.c` is unchanged. No new engine API is wired: `tsf_set_limiter` and `tsf_set_reverb_predelay` are present but never called, so default playback changes only through E7/E9/E11 behaviour (and E10's Freeverb wet path when reverb/chorus is on). The SoundFonts-page engine highlight card now uses the new "Kanta TSF++ MIDI Engine" banner artwork. Host + native gates pass; device A/B listening is outstanding.

## 2026-12-15 — TinySoundFont E8 level-curve re-pin

The vendored TinySoundFont is pinned to fork `usermalik20-del/tinysoundfont` main `ec03b9bff848ba84114d334cb1f16eec03611aee` (release `kanta-vendor-ec03b9b`). KANTA uses the engine default: SF2/FluidSynth velocity and CC7/CC11 attenuation curves. `TSF_COMPAT_CLASSIC_CURVES` remains available in the engine but is not selected. CC7/CC11 route through the existing generic MIDI controller path. The `setKeyShift` JNI wrapper now maps to the per-channel file-part transpose (−24..+24) after the engine removed `tsf_channel_set_keyshift`. Host + native regressions: `test_android_tsf_e8_level_curves.py`, `soundfont-test.c::e8_level_curve_checks`.

## Android engineering transition

The Android launcher icon and in-app KANTA mark now use the supplied full neon
microphone artwork (full-bitmap density launcher icons so the wordmark is never
masked; the loading-screen artwork is unchanged). Stage controls include a
separate Next button again; Play/Pause is distinct, and Play from idle starts
the next reserved song. The interlude appears between songs, with a visible
countdown and Start now control; the vocal countdown number is larger and
brighter. The loop cannot share audio time with playback or scoring, a destroyed
countdown cannot strand the queue, and playback-effect selections persist across
songs and app restarts. The SoundFonts page has a one-tap karaoke-effects
toggle plus independent reverb and chorus controls; Intermission also has
quick-access buttons with short long-press explanations. The Stage shows when a
song is loading or resuming; the existing artwork countdown stays the only
countdown display, including in fullscreen.
Android's SoundFonts page includes a separate KANTA MIDI engine highlight.

MIDI playback is automatically humanized before it reaches the SoundFont
engine: a deterministic rule-based pre-pass shapes dynamics (metric accents,
chord voicing, seeded jitter), micro-timing (chord rolls, ballad pocket,
percussion life) and injects smart sustain and expression swells where the
source lacks them — no user input, no ML. Every injected controller stream
is bounded per note, and every tempo-map lookup is a binary search over
the parser's time-sorted marks, so corrupt or dense file data (an
absurdly-fast tempo, thousands of tempo marks) cannot stall the player; a
failed load is shown on the Stage and in diagnostics instead of freezing
silently.

The vendored SoundFont engine is re-pinned to fork revision `a172c54`
(tag `kanta-vendor-a172c54`), which adds FluidSynth-parity E2/E3/E5 on top
of the mapped-memory lazy loader: SF2 triangle LFOs and a voice-memory-safety
fix, GM power-on resets with a CC121 that preserves the app's setup, and
mode-aware bank select. Program change (MIDI `0xC0`) now routes to the
mode-aware `tsf_channel_program_change` instead of a raw bank-0
`set_presetnumber`, so a GS file's `CC0`/`CC32` bank select resolves to the
right preset (previously only the bank was tracked and the preset stayed
on bank 0 — GS variation tones were lost); the default bank mode is GS,
matching FluidSynth. Prefetch resolves the real preset via `tsf_resolve_preset`
(mode/fallback-aware) rather than assuming bank 0.

The Intermission editor keeps its fixed preview and panel workspace visible in
portrait and landscape; Queue is the only destination using the bounded queue
viewport. A portrait mount regression is covered by the Android host contracts.

The first Kotlin production wave migrated five presentational UI components
(`KantaMediaRow`, `KantaSectionHeader`, `KantaScreenHeader`,
`KantaIconButton`, `KantaButton`) to Kotlin with unchanged public APIs; core,
audio, and the activity shell remain Java for now. A second wave migrates five
more components one slice at a time (`KantaCard`, `KantaProgressBar`,
`KantaStepper`, `KantaTabSelector`, `KantaSearchBar`); all five are
completed with unchanged public APIs. Wave 2.5 continues with the remaining
five view primitives (`KantaImageButton`, `KantaSongArtwork`,
`KantaTransportControls`, `UpNextTicker`, `InlineKeyboard`) one slice at a
time; all five are completed with unchanged public APIs. Phase 4 continues
with feature-level presentation: `BrowserFilter` (the stage browser's
ad-block and URL-validation helper), `KantaQueueScreen` (the Up Next split
screen), and `KantaNowPlayingScreen` (the now-playing projection) are
completed with unchanged public APIs. The branch also wires the pinned
FluidSynth-parity TSF engine into the app: poly key pressure (0xAx),
channel pressure (0xDx) and Roland GS SysEx reach the engine instead of
being dropped (with a parser fix for the 0xDx data-byte desync that
shipped in the 2026-12-12 parity slice and was corrected 2026-12-14), the
SoundFonts page gained the opt-in GS reverb/chorus preset pickers with an
advanced custom-parameter panel and a one-tap karaoke-effects switch. The
pinned engine's advertised lazy API was twice found dead-on-arrival (its
"complete" Phase 3 rewrite still sourced samples from the empty eager buffer
in lazy mode — silent playback — and was rolled back on 2026-12-13). A real
mapped-memory lazy loader was then implemented in the fork (revision
`992b46b`): the bank is mapped read-only, metadata only is parsed, and the
smpl chunk is never decoded or copied — the engine reads sample bytes on
demand from the mapping, so playback is bit-identical to full-load at
metadata-only open cost. `SoundFontSource.open()` now prefers the lazy open
and falls back to the verified full-load path for banks it refuses
(SF3/Ogg, corrupt images).

New Android features are Kotlin-first while the established Java code remains
interoperable and is migrated incrementally. The version-controlled visual and
architecture contract is [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md); agent
workflow rules are in [AGENTS.md](AGENTS.md). Android validation runs the existing
lint/core gates plus Kotlin `ktlintCheck` and `detekt` checks.

KANTA is a karaoke stage for your own music — for iPhone, iPad and Android. Import
the files you already own, follow timed lyrics, take turns with a singer queue, and
keep your songbook private. No forced catalog, no subscription, no account.

These are **development previews**, not Google Play or App Store releases. Check each
download page for what a build includes and any installation requirements.

## Try KANTA

- **[Android download and installation](https://kanta-public.vercel.app/android)**
- **[iPhone / iPad download and installation](https://kanta-public.vercel.app/ios-download)**
- **[How to use KANTA](https://kanta-public.vercel.app/guide)**
- **[Help](https://kanta-public.vercel.app/support)**

The iPhone/iPad download cannot be installed directly: it needs a separate, trusted
tool to prepare it for installation using your own Apple account. KANTA's website does
not ask for your Apple password.

## What you can do

- **Bring your own songs.** Import karaoke files (MIDI/KAR) or audio files (MP3/WAV)
  from the clear, card-based Imports screen (which shows a neutral album
  placeholder rather than any prior product name). Lyrics depend on what the file contains.
  Android can also import KANTA song
  libraries (an IDX + BLOB pair): the shipped library unlocks automatically, and for
  any other library you are asked for the unlock details supplied with it, which KANTA
  does not save. Legacy-library compatibility is experimental and may not play every
  song. If none of the files you select are usable, KANTA does not leave an empty
  album behind.
- **Sing a duet.** When a MIDI/KAR file marks its two singers, KANTA shows the parts in
  separate lanes — Singer 1 and Singer 2 — or both together. You can dim the other
  part to practise your own.
- **See what’s playing.** The Main Stage and fullscreen Stage show the current song title and artist together in a centered glass-style badge, with the fullscreen badge below the fullscreen toggle. Both stages show a ready-to-sing prompt when no track is loaded; disconnected remote status is shown without an extra Offline caption. The Settings App update dialog can roll back to the previous published version.
- **Plan your session.** In Up Next, search and filter songs while keeping your search controls and the first reserved song in view; result songs and the rest of the setlist scroll independently. The navigation stays put. Search your library by title, artist or song code, line up
  songs, name who sings next and keep saved song sets. Reserved songs appear above the
  keypad, and the stage shows an Up next hint. Intermission visualizer labels stay compact
  (Scrolling, Blur BG, Bass Ring, Waveform), and its active transition timer remains visible.
- **Make the stage yours.** Choose backgrounds or use your own photos and videos, pick
  a lyric font, choose the lyric size with a 20–200% slider (default 60%; the sung
  line stays large and easy to read), and set a standby message or image between songs (a KANTA
  poster is the default standby image). An optional vocal
  countdown plays before each song.
- **Browse for backing tracks.** Tap the KANTA logo to open a browser that lands on the
  Sing King Karaoke channel, with a built-in light filter for common ads. Local
  playback is paused while you browse. It is a light filter, not a promise of
  ad-free YouTube.
- **Try optional voice tools.** Microphone input, voice effects, AI Auto-Tune, pitch
  practice and scoring are available for testing, with different support on each
  platform. AI Auto-Tune follows the song's melody when a MIDI song plays, leaves
  your vibrato and note attacks natural, and only changes what you hear in
  headphones — never scoring or saved data. You can optionally record the voice you
  sang (raw and auto-tuned) as a file you save to your own device; it is never
  uploaded.
  With scoring on, a finished song shows your score with its band's music, and a
  short celebration video plays behind the result.
- **Play with Party Pads.** Use a tactile soundboard grid to trigger applause, horns,
  and other sounds, or assign your own audio clips to the pads.

For music files that need an instrument sound library, KANTA uses files called
**SoundFonts**. The SoundFonts screen shows your active bank at a glance, lists every
bank you've imported (so you can switch or remove them), and offers downloadable
offline packs. Link your own SF2 file where it is stored, or download one in the app.
KANTA shares one on-device memory budget across the banks it loads, so large
SoundFonts are managed together rather than each claiming its own allowance.
See the guide for setup.

## Before you install

- **Back up your music and saved work.** Switching Android test versions may require
  uninstalling the old app, which can erase its saved data.
- **Download access varies by platform and build.** Each download page shows whether a
  GitHub account is required and any expiry limits; always use the current page rather
  than an old build link.
- **Android builds use a verified Gradle wrapper.** The checked-in Android wrapper is pinned to Gradle 8.14.9 with its distribution checksum.\n- **Android previews support arm64 and 32-bit ARM devices.** The Android build ships
  `arm64-v8a` and `armeabi-v7a` APKs; x86 (Intel/AMD) Android devices are not covered
  by these previews, and validation is on physical ARM devices.
- **Real-device testing is not complete.** Voice quality, microphone delay, camera use
  and external displays still need testing on physical devices. Passing automated
  tests does not guarantee they work on your device.
- **The redesigned menu screens are new.** The Party Pads, K-Book Songbooks,
  Interlude editor and Imports screens got a new card-based design in this preview.
  Recent builds fixed a crash when opening one of them, a double pad label and
  untappable assign buttons on the Party Pads soundboard, a duplicated export list
  on the K-Book screen, and a completely blank Interlude editor page (plus hidden
  media slots and an empty stage preview in it); the song countdown and the
  default between-song picture now use new KANTA sticker artwork. Up Next now keeps
  search/results and reserved songs visible together in independently scrollable panes.
  Interlude lyric styling shows a live sample in its Mini Stage preview.
- **Remote control is experimental.** Compatibility and setup differ between
  platforms; use a trusted private network and share pairing codes only with people
  you trust. The legacy iOS Bonjour remote is unencrypted and is not the same path as
  the Android companion or the newer Browser Remote.
- **YouTube streaming and ad removal are not built in.** The stage browser helps you
  reach a backing-track page, but KANTA does not stream YouTube itself.
- **Stage Controls sliders (2026-12-09):** the expanded Stage Controls tray now includes
  two chunky sliders — "Music Volume" for the master output level and "Hear my
  voice level" for microphone monitor output gain — with labels above each slider.
  Both use the KANTA adjustment slider style (48 dp minimum height, 28 dp thumb) and
  fit in the expanded tray without scrolling. The master volume slider sets
  `session.volume`/`setVolume` (the same value the Voice & Scoring music-volume slider
  controls); it replaced the earlier "Between-song music" slider that only set the
  intermission loop level. The between-song volume remains adjustable on the
  Intermission screen.
- **Imports page crash fixed (2026-12-09):** opening the Imports tab with unloaded albums
  no longer throws `IllegalStateException`; the card template is now properly detached
  from its temporary parent before being added to the page.
- **Up Next is now a split search-and-queue screen (2026-12-10):** search your library
  by title, artist, or song code, narrow it with category chips (OPM, Pop, Duets,
  90s Hits, Rock, Favorites), and reserve straight from the result cards. Below the
  divider sits your reserved setlist — drag the six dots to reorder it, and the next
  song up gets the glowing highlight. On the Stage screen, search results are now
  compact cards with Reserve, Play, and add-to-playlist right on the line.

- **MIDI sounds richer now (2026-12-12):** the built-in synthesizer got a major upgrade
  (FluidSynth-level quality). What you'll hear:
  - **Chorus & Reverb** — pads, strings, and pianos sound wide and spacious.
    Karaoke MIDI files now play with the correct effects automatically.
  - **Expressive playing** — press harder on a held note for vibrato (aftertouch),
    slide between notes (portamento), hold bass with sostenuto pedal while
    playing melody.
  - **Half the memory for SoundFonts** — large banks load in ~50% RAM, so bigger
    sound libraries work on more devices.


