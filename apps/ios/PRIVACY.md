## Legacy key table privacy note (2026-11-24)

Documented the bundled legacy key table: the Android build ships labeled AES-256 key/IV entries (plus placeholder slots for future container versions) so the distributed song library imports without a key dialog. Decryption is on-device; because the key material ships with the app, the container encryption is obfuscation rather than an access gate and the library files are the asset. No key material is transmitted. A manual key/IV pair for other libraries is used for that one import only and never saved.

## AdSense policy truthfulness pass (2026-11-17)

Corrected public blog claims that contradicted verified product behavior, including the
Songbook export article: .kanta-book is a metadata-only catalog export (no audio, no
playlists/settings restore flow), it opens in the browser Songbook reader with the
separate 32-character code, and there is no in-app import/restore of a .kanta-book.
Privacy-relevant statements in the article now match this file: local browser decryption,
no upload of file/code/searches, code does not expire, CSV/print copies are plaintext.
No data collection, consent, or advertising behavior changed.

## Blog Expansion: 15 Substantial Articles + Fixed 404 (2026-11-08)

Fixed 404 on `/blog/converting-karaoke-files-ffmpeg-tools` — the article was defined in blog.js but the HTML file was never created. Now all 15 blog posts have actual HTML files.

Updated all readTime values from inflated "10-18 min read" claims to accurate estimates (2-7 min read) based on actual word counts.

Expanded all 5 original stub articles (200-300 words) to substantial pieces (600-1100 words) with tables, code examples, and actionable guidance.

Created 9 missing articles referenced in blog.js:
- soundfont-bank-size-vs-quality
- karaoke-songbook-export-sharing-privacy
- external-display-hdmi-airplay-karaoke
- microphone-selection-karaoke-recording
- tinysoundfont-android-midi-engine
- karaoke-party-effects-intermission-music
- organizing-karaoke-files-metadata-tagging
- pitch-correction-vs-pitch-training
- encrypted-companion-control-android

Updated blog.js with correct category counts (3,2,2,3,3,3) and accurate readTime per post.
Updated blog/index.html category card counts to match.
Updated sitemap.xml with all 15 blog article URLs + 6 category pages.
Fixed vercel.json to use clean static category pages (cleanUrls compatible).

# KANTA Privacy Policy

**Effective:** October 10, 2026. KANTA is preparing for internal testing.

KANTA is designed for karaoke with songs you add yourself. This policy explains what the app and website use, what stays on your device, and what you can choose. The customer-facing version is at https://kanta-public.vercel.app/privacy.

## Your information at a glance

- You do not need a KANTA account to play your local karaoke files.
- The current app has no advertising or user-tracking software. KANTA does not sell your app data.
- Your music is not uploaded to KANTA. You decide which folders, exports, backups, and sharing destinations to use.
- Microphone scoring, live vocal effects, voice search, companion remote, and iCloud are optional.

## Included demo songs and saved removal choices

KANTA bundles three short original KAR demonstrations and a generated instrument tone. It installs private managed copies of the demo files. Removing an included song saves a local removal preference and deletes only that managed demo copy; Restore copies the original from the app bundle offline. It does **not** remove imported songs, selected SoundFonts, user folders, or cloud-provider content. The bundled demos are not a KANTA-hosted account, tracking feature, or user library upload.

## Your library and saved songs

KANTA reads music from folders you choose through Apple's Files app. To remember your library, it can save file names and details, folder access, song titles, codes, known artists, your preferences, Favorites, playlists and singer labels on the device. It may make temporary local playback copies. Removing a library entry does not delete the original folder. Some recovery records and temporary files may remain until cleaned up by the app or operating system.

If you export a Songbook CSV or a saved setlist, it contains song information rather than audio files. You decide where to send it.

## Legacy library import and key material

Legacy song libraries import as an index plus container file pair, and decryption happens only on the device. KANTA Android bundles a labeled legacy key table for the distributed song library and unlocks it automatically at import. The key material ships with the app, so the container's encryption is not an access gate; the library files themselves are the asset that is shared. KANTA iOS does not bundle key material. KANTA never transmits key material. If you import a legacy library the app cannot unlock, KANTA can ask for a key/IV hex pair; that pair is used for that one import only, is never saved, and is never transmitted.

## Microphone, scores and voice search

Optional scoring and live vocal effects process microphone sound on the device. KANTA does not store recordings of singing or upload that audio to a KANTA server. Vocal monitoring starts off and is intended for compatible wired/USB or Bluetooth headset audio equipment.

The optional Filipino/Taglish voice pack is downloaded from an external provider only on request; the provider can see normal download request information. A temporary, short recording is used on the device to turn speech into search text, then deleted. You can remove the downloaded pack. The separate English voice option uses Apple's speech service and may send speech to Apple for recognition when on-device recognition is unavailable. Voice search does not automatically reserve or play a song. Real-device language accuracy is still under evaluation.

## Private website Songbook

The public page does not hold your song list. You explicitly select an encrypted Songbook file and type its code in your own browser; KANTA does not upload the file, code or searches to its servers. The reader does not save your song list in cookies or browser storage. Anyone with both the file and code may open it, and the code does not expire automatically. Exported CSV and print/PDF copies are not encrypted. Browser or device downloads and print history may persist.

## Companion Remote and iCloud

A paired Remote sends song metadata, searches, singer names, queue state and commands over a trusted local network. A PIN is required, but **the connection is not encrypted**. Do not use it on public or untrusted networks.

Optional iCloud Save prepares selected settings and files for your Apple iCloud account. Apple and third-party Files providers manage transfers, backup, logs and storage under their terms. Uploads and deletions may take time. Deleting KANTA's iCloud backup does not delete your original library files, unrelated device backups or provider-managed copies.

## Android self-update (Android build only)

The separate Android preview offers an optional self-update check under Control > App update. It is off by default: nothing is fetched until the user chooses Check for updates. On request, the Android app reads a small bounded JSON feed over HTTPS from kanta-public.vercel.app and selects locally the artifact matching one of the device's supported ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`). It does not send that ABI list or a device identifier to the feed. When a newer build exists, it downloads the matching APK from the project's public GitHub release assets into app-private storage, verifies it against its published SHA-256, and hands it to the system installer (which requires the separate Android Install unknown apps permission). The check downloads and uploads no media, library, singer, reservation or usage data. The iOS build does not use this feature.

## Save my vocal (Android build only)

The separate Android preview offers an optional "Save my vocal" capture inside the KTV AI Auto-Tune voice chain. It is off by default and separate from scoring and from live monitoring. When enabled while monitoring is live, it records the voice the Android app is sending to the headphones — the raw voice and the voice with the selected vocal preset — in bounded in-memory storage while singing. It is written to a file only when the user chooses Save to Files through the system picker (a single `my-vocal.zip` containing the raw and tuned clips plus a short note), and the app keeps a copy in its own private storage until the user deletes it or records a new clip. Nothing is uploaded, synced or automatically shared. The iOS build does not use this feature; iOS monitoring does not record or upload singing audio.

The website is served by Vercel, which may receive IP, browser and request information to operate and secure the website. The public website (not either native app) offers Google Analytics (G-L0QV01MWR4) and Google AdSense (publisher ca-pub-6290349358884298) only after a visitor accepts optional website technologies. Rejecting prevents both from loading. If accepted, Google may receive IP address, browser/device identifiers, page and interaction events, cookie or similar-technology data and ad-request information for measurement and advertising. Google processes this information under its own privacy terms. The private website Songbook excludes both integrations. The iOS app does not bundle or run these website scripts; this website disclosure does not describe app tracking. Website access records are distinct from the app's local songs and microphone use.

If you submit feedback through TestFlight, Apple may share your comments and related testing information with the developer. Please avoid sharing private songs, codes or passwords.

## Your choices, rights and updates

You can turn off scoring and voice search, disconnect the Remote, remove downloaded speech models and local saved lists, remove library entries, and change microphone, speech or local-network permissions in iOS Settings. For copies you exported to other services or devices, use those services' controls.

Find help and privacy information at https://kanta-public.vercel.app/support. Public contact details are being finalized before wider distribution. Applicable privacy and consumer rights remain in effect. We will update this policy and the effective date if how data is handled changes.

For content ownership and copyright permissions, see https://kanta-public.vercel.app/legal.

**Release review:** This is plain-language product copy. The detailed engineering/data audit remains in `Docs/PRIVACY_REVIEW.md`; Apple privacy disclosures, publisher identity, and a verified public contact remain release-review requirements.

## Experimental microphone DSP source update (PR #46)

The SoundpipeAudioKit `PitchCorrect` path works locally on the existing
optional microphone monitor engine. No singing audio is saved or
transmitted to KANTA servers by the tuner. The processed mic sound may
be sent to the user-connected wired/USB/line-out amplifier or headphones;
dry scoring remains upstream. The user controls microphone permission,
monitoring, tuner backend and disable/stop. This branch is pending
real-device testing and is not a claim that all audio hardware works.

## Optional local support diagnostics — October 10, 2026 (draft)

KANTA offers an opt-in local event log in Settings > Support & Diagnostic
Reports. It is **off by default**. When enabled, KANTA records only fixed
technical codes for app sessions, Host/scoring start and stop, microphone
permission/status, safety-gated audio output, and experimental DSP backend
selection. It stores **no microphone audio**, lyrics, song titles, folder
paths, singers, PINs, passwords, IP addresses, device IDs or raw error
messages. History is limited to **200 events or seven days**, stored
within app-private, backup-excluded, device-protected files.

The user may prepare a diagnostic report with app/build version, broad
device type (iPhone/iPad), iOS version, audio sample rate/buffer and
nonidentifying microphone/DSP configuration. KANTA **never automatically
uploads** this report. It leaves the device **only if the user reviews
and chooses to share** via iOS Share Sheet; recipients may keep copies.
Turning off diagnostics or choosing Erase removes local history and the
prepared local export. Previously shared copies cannot be revoked.
An interrupted app-session marker is not a confirmed crash. Apple
system crash reports, which may contain more private data, require a
separate intentional user share. No crash analytics SDK is included.

The legal signing and privacy checklist is recorded in
`Docs/BETA_SIGNING_AND_SUPPORT_DIAGNOSTICS.md`. If future support
inboxes retain submissions, their provider, access rights, retention,
user deletion process and applicable App Store privacy disclosures
must be finalized separately. This is not a claim of legal immunity.


## Live camera BGV (October 11, 2026 source update)

Camera BGV is off at every fresh launch and requires explicit camera permission.
The front camera is a mirrored live preview behind the lyrics on the device.
KANTA creates no camera recording, photo, video file, upload or backup and does
not attach a microphone input to the camera session. Stop Camera restores the
previous selected visual; entering the background, opening More/CONTROL, or
leaving the stage stops capture. Revoking permission is supported through iOS
Settings. Extended TV output retains its selected scenic background; ordinary
system screen mirroring may display the camera preview. Camera rotation,
interruptions and resource use require physical-device acceptance before release.

## Optional LRCLIB lyric search

Manual lookup sends the reviewed song title and optional artist to lrclib.net.
The Android preview also has Auto lyrics, off by default. If you enable it,
KANTA can send the current title and available artist during playback without
a separate Search tap. LRCLIB can see the IP address and ordinary client
information. KANTA does not upload song audio, recordings, singer names, queue
or library files. Timed results may be cached privately. This is not an iOS
feature.
