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
- **Plan your session.** Search your library by title, artist or song code, line up
  songs, name who sings next and keep saved song sets. Reserved songs appear above the
  keypad, and the stage shows an Up next hint.
- **Make the stage yours.** Choose backgrounds or use your own photos and videos, pick
  a lyric font, choose the lyric size with clear 20–100% buttons (the sung line stays
  large and easy to read), and set a standby message or image between songs (a KANTA
  poster is the default standby image). An optional vocal
  countdown plays before each song.
- **Browse for backing tracks.** Tap the KANTA logo to open a browser that lands on the
  Sing King Karaoke channel, with a built-in light filter for common ads. Local
  playback is paused while you browse. It is a light filter, not a promise of
  ad-free YouTube.
- **Try optional voice tools.** Microphone input, voice effects, pitch practice and
  scoring are available for testing, with different support on each platform.
  With scoring on, a finished song shows your score with its band's music, and a
  short celebration video plays behind the result.
- **Play with Party Pads.** Use a tactile soundboard grid to trigger applause, horns,
  and other sounds, or assign your own audio clips to the pads.

For music files that need an instrument sound library, KANTA uses files called
**SoundFonts**. The SoundFonts screen shows your active bank at a glance, lists every
bank you've imported (so you can switch or remove them), and offers downloadable
offline packs. Link your own SF2 file where it is stored, or download one in the app.
See the guide for setup.

## Before you install

- **Back up your music and saved work.** Switching Android test versions may require
  uninstalling the old app, which can erase its saved data.
- **Download access varies by platform and build.** Each download page shows whether a
  GitHub account is required and any expiry limits; always use the current page rather
  than an old build link.
- **Real-device testing is not complete.** Voice quality, microphone delay, camera use
  and external displays still need testing on physical devices. Passing automated
  tests does not guarantee they work on your device.
- **The redesigned menu screens are new.** The Party Pads, K-Book Songbooks,
  Interlude editor and Imports screens got a new card-based design in this preview.
  Recent builds fixed a crash when opening one of them, a double pad label and
  untappable assign buttons on the Party Pads soundboard, a duplicated export list
  on the K-Book screen, and a completely blank Interlude editor page (plus hidden
  media slots and an empty stage preview in it); the song countdown and the
  default between-song picture now use new KANTA sticker artwork.
- **Remote control is experimental.** Compatibility and setup differ between
  platforms; use a trusted private network and share pairing codes only with people
  you trust. The legacy iOS Bonjour remote is unencrypted and is not the same path as
  the Android companion or the newer Browser Remote.
- **YouTube streaming and ad removal are not built in.** The stage browser helps you
  reach a backing-track page, but KANTA does not stream YouTube itself.

## Privacy

Camera and microphone features are optional. The website asks before enabling optional
analytics and advertising; those website scripts and ads are not included in the native
apps.

Read the [privacy information](https://kanta-public.vercel.app/privacy) before using
KANTA.

## For contributors

- [Current Android setup and controls](https://kanta-public.vercel.app/guide)
- [Testing and release requirements](docs/TESTING.md)

Build instructions, test results and engineering details live in the developer
documentation, not on this front page. A daily automated check re-verifies the website,
download contracts, and Android/iOS builds; see [testing and release
requirements](docs/TESTING.md).

- [Android development](apps/android/README.md) · [iOS development](apps/ios/AGENTS.md) · [Website development](apps/web/README.md)
- [Architecture](docs/ARCHITECTURE.md) · [Engineering rules](docs/ENGINEERING_ARCHITECTURE_CONTRACT.md)
- [Testing and release requirements](docs/TESTING.md) · [Download verification](docs/VERIFIED_DOWNLOADS.md)
- [Outstanding work](docs/UNFINISHED_WORK.md) · [Plain-language writing guide](docs/USER_FACING_LANGUAGE.md)
- [Archived engineering notes from the previous README](docs/README_HISTORY.md) — historical records, not current download or feature guidance.
