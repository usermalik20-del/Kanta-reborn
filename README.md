# KANTA — Your music. Your stage.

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
  from the Imports screen. Lyrics depend on what the file contains. Android can also
  import KANTA song libraries (an IDX + BLOB pair): the shipped library unlocks
  automatically, and for any other library you are asked for the unlock details
  supplied with it, which KANTA does not save. Legacy-library compatibility is
  experimental and may not play every song. If none of the files you select are
  usable, KANTA does not leave an empty album behind.
- **Sing a duet.** When a MIDI/KAR file marks its two singers, KANTA shows the parts
  in separate lanes — Singer 1 and Singer 2 — or both together. You can dim the other
  part to practise your own.
- **See what's playing.** The Main Stage and fullscreen Stage show the current song
  title and artist together, with a ready-to-sing prompt when no track is loaded.
  The Settings update dialog can roll back to the previous published version.
- **Plan your session.** In Up Next, search your library by title, artist or song
  code, line up songs, name who sings next and keep saved song sets. Reserved songs
  appear above the keypad, and the stage shows an Up next hint.
- **Make the stage yours.** Choose backgrounds or use your own photos and videos,
  pick a lyric font, choose the lyric size with a 20–200% slider (default 60%), and
  set a standby message or image between songs (a KANTA poster is the default
  standby image). An optional vocal countdown plays before each song.
- **Browse for backing tracks.** Tap the KANTA logo to open a browser that lands on
  the Sing King Karaoke channel, with a built-in light filter for common ads. Local
  playback is paused while you browse. It is a light filter, not a promise of
  ad-free YouTube.
- **Try optional voice tools.** Microphone input, voice effects, AI Auto-Tune, pitch
  practice and scoring are available for testing, with different support on each
  platform. AI Auto-Tune follows the song's melody when a MIDI song plays, leaves
  your vibrato and note attacks natural, and only changes what you hear in
  headphones — never scoring or saved data. You can optionally record the voice you
  sang (raw and auto-tuned) as a file you save to your own device; it is never
  uploaded. With scoring on, a finished song shows your score with its band's music,
  and a short celebration video plays behind the result.
- **Play with Party Pads.** Use a tactile soundboard grid to trigger applause, horns,
  and other sounds, or assign your own audio clips to the pads.

For music files that need an instrument sound library, KANTA uses files called
**SoundFonts**. MIDI playback is synthesized on-device with chorus, reverb and
expressive dynamics, and large banks load in reduced memory so bigger libraries work
on more devices. The SoundFonts screen shows your active bank at a glance, lists
every bank you've imported (so you can switch or remove them), and offers
downloadable offline packs. Link your own SF2 file where it is stored, or download
one in the app. KANTA shares one on-device memory budget across the banks it loads,
so large SoundFonts are managed together rather than each claiming its own
allowance. See the guide for setup.

## Before you install

- **Back up your music and saved work.** Switching Android test versions may require
  uninstalling the old app, which can erase its saved data.
- **Download access varies by platform and build.** Each download page shows whether
  a GitHub account is required and any expiry limits; always use the current page
  rather than an old build link.
- **Android previews support arm64 and 32-bit ARM devices.** The Android build ships
  `arm64-v8a` and `armeabi-v7a` APKs; x86 (Intel/AMD) Android devices are not covered
  by these previews, and validation is on physical ARM devices.
- **Real-device testing is not complete.** Voice quality, microphone delay, camera
  use and external displays still need testing on physical devices. Passing
  automated tests does not guarantee they work on your device.
- **Remote control is experimental.** Compatibility and setup differ between
  platforms; use a trusted private network and share pairing codes only with people
  you trust. The legacy iOS Bonjour remote is unencrypted and is not the same path
  as the Android companion or the newer Browser Remote.
- **YouTube streaming and ad removal are not built in.** The stage browser helps you
  reach a backing-track page, but KANTA does not stream YouTube itself.

## Contributors

New Android features are Kotlin-first while the established Java code is migrated
incrementally. The visual and architecture contract is
[docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md); agent workflow rules are in
[AGENTS.md](AGENTS.md). Architecture and testing details live in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/TESTING.md](docs/TESTING.md).
Android validation runs the existing lint/core gates plus Kotlin `ktlintCheck` and
`detekt` checks. Android release packages are published to the separate public
distribution repository [usermalik20-del/Kanta-release-packages](https://github.com/usermalik20-del/Kanta-release-packages)
which the in-app update feed and the download pages point at (a manual CI bootstrap
re-seeds it when needed), so this repository's visibility never gates device updates. As of 2026-12-24
the source repository is private by design; all release publishing and the update feed target the public distribution repository, so downloads and in-app updates are unaffected.
Note (2026-12-23): the app menu is down to six rows — Party Pads now lives under Intermission → Music, and Up Next hides genre chips your library can't match while marking already-sung songs with a "Sang" tag. The website uses crisp inline icons, clear keyboard focus, and honors reduced-motion settings. Note (2026-12-24): a songbook you generate for download (Android) is a branded KANTA document. Note (2026-12-29): the songbook is now a clean white print layout — the KANTA logo up top with your album title, and three columns of title, song number and singer with a line under every row and page numbers at the bottom. Note (2026-12-24): in fullscreen karaoke the controls now auto-hide while a song is playing (tap the stage to bring them back). Note (2026-12-30): the fullscreen is a clean stage — a chevron on the right edge toggles it: tap it to exit back to the Stage, where the same chevron at the left edge of the controls re-enters fullscreen. Note (2026-12-30): transport controls (shuffle, restart, play/pause, next, repeat) are now visible at the bottom of the fullscreen stage. Note (2026-12-30): lyrics now render correctly above the transport bar in fullscreen. Note (2027-01-02): lyrics now appear immediately on entering fullscreen (listener fires on first layout, with post fallback). Note (2026-12-24): on the Stage tab the control button left of the search bar now toggles an inline audio panel — party sounds, mic, monitor, scoring, volumes, and pitch tools — right where the keypad used to be, and it looks the same in landscape as in portrait.
