# Stage browser (embedded GeckoView)

Tapping the KANTA logo opens the embedded GeckoView browser. It occupies the full app content
surface while the KANTA navigation dock remains available. It is not a dialog and it does not
share the karaoke Stage surface with local transport controls.

The default page is Sing King Karaoke:
`https://m.youtube.com/@singkingkaraoke`

Source: `apps/android/app/src/main/java/ph/kanta/reborn/ui/StageBrowser.java`, wired from
`MainActivity.toggleBrowser`, `mountBrowser`, and `closeBrowser`.

## Browser session

- GeckoView uses a process-scoped `GeckoRuntime` and a nonprivate `GeckoSession`.
- Gecko profile cookies and site storage are persistent. Google/YouTube login may persist when
  the website permits embedded Gecko OAuth; KANTA never exports credentials or bypasses OAuth
  restrictions.
- The last validated HTTP(S) URL is stored separately and restored on the next browser open.
- Rotation reparents the same Gecko view/session instead of closing it. Backgrounding marks the
  session inactive; final activity destruction closes it.
- Local KANTA playback remains fenced by `SessionController.stageBrowserActive`; closing the
  browser never auto-resumes a song.

## Browser UI

The toolbar uses a KANTA dark surface with a rounded address pill, HTTPS security indicator,
back/forward controls, reload, and close. Web page fullscreen hides the toolbar and Android
system bars; the same Gecko session remains active. The KANTA dock remains the app navigation
surface outside web fullscreen.

## Navigation and security

- Top-level and subframe navigation is restricted to validated HTTP(S) URLs.
- New browser windows are denied; there is currently one embedded tab.
- Gecko tracking protection is enabled.
- File/content access and JavaScript bridges are not exposed by KANTA.
- Gecko remote debugging is not enabled.
- Web fullscreen is handled by Gecko `ContentDelegate.onFullScreen`; it is separate from KANTA's
  karaoke fullscreen dialog.

## Built-in YouTube-lite blocker

`app/src/main/assets/stage-filter/` is a KANTA-owned WebExtension installed with
`GeckoRuntime.getWebExtensionController().ensureBuiltIn(...)` before the first external load.
It is enabled by default and contains a bounded static host filter for common advertising and
tracking endpoints. It has no remote rule download, `eval`, native messaging, or user-installed
code path.

This is deliberately a **lite** blocker: it reduces common ad/tracker requests but does not
promise permanent ad-free YouTube playback or first-party ad removal. YouTube changes frequently.

## Local playback ownership

While the browser is open, local transport, reservations, BGM/intermission, prepared starts, and
companion transport commands remain blocked. Closing the browser restores the normal KANTA layout
but does not start local playback automatically.

## Validation status

Host contracts pin Gecko runtime creation, persistent nonprivate session, URL validation,
fullscreen lifecycle, rotation reparenting, built-in extension installation, static blocker rules,
local playback fencing, and teardown ordering. ABI debug and release prototypes build on the
current host; measured release sizes are approximately 182 MiB arm64, 179 MiB armeabi-v7a, and
187 MiB x86_64. Physical-device browser rendering, Google sign-in persistence, web fullscreen,
and real YouTube media remain device acceptance items.
