# Stage browser (embedded)

Tapping the Kanta logo (the app header or the stage header) toggles a WebView browser that
occupies the **same area as the karaoke stage**, inside the existing stage layers. It is a
`FrameLayout` view added to `stageLayers` — not a full-screen dialog — so the shared stage
chrome stays visible. It lands on **Sing King Karaoke** (`https://m.youtube.com/@singkingkaraoke`)
and has an address bar for other sites.

Source: `apps/android/app/src/main/java/ph/kanta/reborn/ui/StageBrowser.java` (`StageBrowser`,
`BrowserFilter`), wired from `MainActivity` (`toggleBrowser`, `closeBrowser`, `isBrowserActive`).

## How it behaves

- **Open:** the logo toggles the browser. Opening closes any fullscreen stage first, then marks
  the session browser-owned.
- **Close:** the header **Close** button, or leaving the app (onStop/onDestroy/rotation), closes it.
  Closing **never resumes** a song: a song that was playing stays paused.
- **Address bar:** accepts `http`/`https` only; other schemes are rejected with a field error.

## Ownership while the browser is open

The browser takes ownership of local playback so the two cannot run at once. `SessionController`
fences every local transport entry point (`next`, `toggle`, `restartCurrent`, `startLocal`,
`playSearchResult`, `startNextNow`, `nextIfReserved`, `seekTo`) behind `stageBrowserActive`, and the
delayed-start gate `stillPending()` refuses a prepared/countdown song, so a queued song cannot start
and its reservation is not consumed. Intermission/BGM is gated too. Opening the browser cancels
auto-advance, discards a pending start and pauses.

- **Unsupported controls are disabled and explained, not silently ignored.** Home/Now-Playing
  transport, the stage song actions and fullscreen show disabled, and a notice in the browser says
  the KANTA transport and fullscreen are unavailable there.
- **Remote/companion:** play/pause/next/stop from the companion are rejected while the browser is open.

## Security posture

- `http`/`https` only (validated with `java.net.URI`; no user-info), applied to address-bar loads,
  redirects and sub-resource interception.
- `setAllowFileAccess(false)`, `setAllowContentAccess(false)`, `MIXED_CONTENT_NEVER_ALLOW`,
  `setWebContentsDebuggingEnabled(false)`, **no** `addJavascriptInterface`, no URL logging.
- JavaScript is enabled because mobile YouTube requires it. Remote untrusted content is loaded, but
  there is no JavaScript bridge, so page script has no app-side object to call.

## Ad filter (limited)

Host-based filtering in `shouldInterceptRequest`: a bounded blocklist matched by exact host or
dot-suffix (`doubleclick.net` and `cdn.doubleclick.net` both match; `notdoubleclick.net` does not).
It returns an empty response for matches.

**Limits:** no element hiding (CSS injection) and no first-party ad blocking, so it does **not**
guarantee ad-free YouTube. It is a lightweight filter, not a full ad-blocking engine.

## Not supported (and not claimed)

- KANTA play/pause/next/fullscreen do **not** drive the web page's media; a WebView cannot control
  the site's media session, so there is no real shared transport. Use the site's own controls.
- No browser playback resume after close.
- System Back navigates KANTA; it does not walk the WebView history — use the Close button.
- Background/PiP browsing is not supported; the browser closes when the app leaves the foreground.

## Validation status

Host contracts (`tools/tests/test_android_stage_browser.py`) pin the ownership fences, the close
ordering and the URL/filter policy, and execute `BrowserFilter` against a Java test.
`RuntimeChecks` adds CI **emulator runtime acceptance**: it asserts the Kanta logo is the
clickable launcher, opens the embedded `kanta.stage.browser` view (session goes
`stageBrowserActive`), and toggles it closed again (view detached, flag cleared).
Physical-device acceptance on a phone is still untested, and the web page itself is not
automated — only the mount/ownership/close behaviour is.
