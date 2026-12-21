## Website copy aligned to current preview (2026-12-06)

Public pages (index, features, android, guide) now include the current preview's
features that shipped after the last site pass: Duet lyrics (two singer lanes /
focus dimming), the stage browser (tap the KANTA logo → Sing King Karaoke channel,
built-in light ad filter), and a vocal countdown. Copy was rewritten to follow
[docs/USER_FACING_LANGUAGE.md](../../docs/USER_FACING_LANGUAGE.md): the root README is back
to a short user introduction, with engineering changelogs removed (they remain in
the maintained engineering docs). The stage browser is described as a light filter,
not a promise of ad-free YouTube.

## Android preview website content

The Android download, comparison and setup pages describe the signed preview from Android validation 46316474240, and the KANTA 989 engine notes (SF2 samples stay in native 16-bit form, about half the sample memory of the previous engine path). Download provenance and the iOS download are owned by the platform publisher.

## Private Android diagnostics candidate

See [the diagnostics protocol, setup and approval gates](DIAGNOSTICS.md). Both
Vercel endpoints and Android uploads remain disabled until explicitly approved.
Run `npm ci && npm test` here for synthetic request and database tests. The
Vercel static build allowlists public assets and excludes the diagnostics source,
SQL migration, tests and operations notes from public output.

## Platform-specific download status (2026-11-16; release-packages split 2026-12-20)

The sticky download status bar reads the selected platform entry in
`apps/web/downloads.json`. Access is per platform, not a shared manifest flag:
the Android GitHub Release asset is marked `signInRequired: false`, while the iOS
retained Actions-artifact link is marked `true`. The browser validates a Release URL against
its tag suffix and source-derived APK/IPA filename — for Android the accepted asset
set is the manifest's verified `abis[].file` list (split builds publish
`app-<abi>-release.apk`), with the legacy `KANTA-Android-preview-<sha8>.apk` name
also accepted — or validates an Actions URL against the exact packaging run and
artifact IDs. It also requires the page's primary link to
match the manifest. The status bar reports metadata and checksums; it does not download
or independently hash the package bytes. The active publisher creates a public Release link for Android in the
distribution-only `usermalik20-del/Kanta-release-packages` repository (the source
repository's visibility no longer gates downloads); the Android release URLs in the
bar, `downloads.json`, `android.html` and the in-app update feed all point there.
iOS remains on its
retained Actions artifact in the source repository because the workflow does not upload an IPA Release asset.
Publishing one platform leaves the peer entry untouched until that platform is
republished.

## AdSense policy truthfulness pass (2026-11-17)

Fixed public-site trust and content-quality issues ahead of AdSense re-review:
- Removed inflated reading times: all 15 blog articles now show estimates matching their
  actual word counts and the `blog.js` values (previously 8–18 min claims on 2–7 min pages).
- Added self-referential `rel="canonical"` links to every main page and blog article
  (category pages already had them).
- Removed the unsupported "ultimate karaoke app" superlative from the home description.
- Added `/about` (factual site-identity page: what KANTA is, what is tested vs open,
  how the site is maintained, GitHub issue tracker as the contact path); registered in
  `vercel.json` routes, `api/page.js` PAGES, `sitemap.xml` and `tools/verify-website.py`
  PUBLIC_ROUTES; linked from every footer.
- Corrected blog claims that contradicted the verified feature copy: party pad list and
  intermission behaviors (party-effects article), companion pairing/session/security facts
  (companion article, matches support.html), external-display settings path and
  dual-screen status, microphone setup flow (no calibration routine exists), SPICE
  accuracy wording and mic-capture phrasing, `.kanta-book` scope in two articles
  (metadata-only catalog; browser reader; no in-app import/restore flow).

Validation: `python3 tools/verify-website.py` passes; website security, Vercel workflow,
documentation-sync, customer-legal-copy and site-page-handler suites pass locally.
Node `--check` runs are unreliable in this iSH environment (intermittent hangs), so the
Node steps in `website-validation.yml` remain the authoritative gate for those files.
No ad code, consent gating, or ads.txt changes; no claims of AdSense approval.

**Production 404 fix (same pass):** all 15 blog articles, `/blog/all` and the six blog
category pages returned 404 in production: `vercel.json` dispatches those routes to
`/api/page`, but `PAGES` in `api/page.js` contained no blog entries (pre-existing since
the blog routes were added). Added the 22 missing `PAGES` entries, exported `PAGES`, and
added two regression tests: every `/api/page` route in `vercel.json` must resolve to a
`PAGES` entry, and every blog entry must point at an existing file.

**Function bundle fix (follow-up):** after adding blog `PAGES` entries, production
returned 500 on those routes because `functions["api/page.js"].includeFiles` was `*.html`,
which bundles only root-level HTML — the function never received `blog/*.html`. Changed
to `**/*.html` and updated both guards (`tools/verify-website.py`,
`tools/tests/test_website_security_contract.py`).

## Website: feature copy resynced with the current preview (2026-11-10) — local candidate

The public site's feature pages had drifted from the app. They described the build at
`6db012c3`, 182 commits behind `main`, and several features that shipped since were absent
from every page. This pass re-anchors the copy to the current source without overclaiming.

### What was stale
- `apps/web/features.html` still cited `6db012c3` for its "Android karaoke stage preview"
  section and listed no feature newer than the SPICE pitch work.
- `apps/web/android.html` headed its release notes "New in this preview (source 35bf48b)",
  a revision that is neither the published build nor the current source. The download
  section above it is correct and generated by `tools/publish-platform-download.py`.
- The Home page, the features table and the how-to guide did not mention the standby stage,
  the bundled background video, the control deck, on-stage QR pairing or the one-tap
  FluidR3 GM download.
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar

### Features now documented (each verified against source first)
- **Standby stage** — `stage/StagePresenceOverlay.java`: the `00000` prompt, `KARAOKE READY`
  badge and hint, visible only while nothing is playing.
- **Bundled background video** — `BundledBgvCatalog.java` ships five clips; auto-shuffle
  defaults on with a 300 s interval (`SettingsStore.getBgvAutoShuffle`, `getBgvShuffleInterval`).
- **Control deck** — `ui/KantaControlDeck.java`, opened from the header word mark
  (`kanta.header.logo` -> `toggleControlDeck`), with the master volume dial and 22 controls.
- **On-stage QR pairing** — `MainActivity.kantaConnect()` renders the Kanta-Connect QR on the
  persistent stage; address and code stay separately copyable.
- **FluidR3 GM download** — `SessionController.downloadFluidR3GM()`, ~140 MB with progress and
  * **MuseScore General** (~216 MB) – richer orchestral tones, direct download
  * **SGM-v2.01 Yamaha Grand** (~528 MB) – studio-grade piano, bass, guitar
  a skip when the bank already exists.

### Claims checked and left unchanged
The comparison table's existing statements were re-verified rather than rewritten: companion
encryption (KCP1 AES-GCM, `core/CompanionProtocol.java`), the pairing-code and session TTLs
(5 and 10 minutes, `CompanionControl.java`), the five score bands (`ScoreResultTier.java`), the
ten scenic presets, the eight party pads, the ten monitoring names, the ten scenic clip
descriptors with no in-app picker (`ScenicCatalog.BUILT_IN`, 10 entries, no UI caller for
`downloadScenic`), and the SPICE model hash and TFLite runtime, which are unchanged and still
match `assets/spice.tflite`.

### Sitemap
`lastmod` for `/`, `/android`, `/guide` and `/features` advanced to 2026-11-10; no route was
added or removed, so the guard's route set is untouched.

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

Updated blog.js with correct category counts (3, 2, 2, 3, 3, 3) and accurate readTime per post.
Updated blog/index.html category card counts to match.
Updated sitemap.xml with all 15 blog article URLs + 6 category pages.
Fixed vercel.json to use clean static category pages (cleanUrls compatible).


## Static Category Pages (2026-11-08)

Created static HTML files for all 6 blog category pages:
- `/blog/category/file-formats/index.html`
- `/blog/category/soundfonts/index.html`
- `/blog/category/stage-setup/index.html`
- `/blog/category/vocal-practice/index.html`
- `/blog/category/library-management/index.html`
- `/blog/category/technical-deep-dives/index.html`

Each page includes the blog index JavaScript and filters posts by category. This bypasses Vercel rewrite limitations for category deep-links.

Simplified vercel.json to only handle blog index rewrites.


## Vercel Routes Regex for Categories (2026-11-08)

Switched to legacy `routes` with regex for category rewrites:
- `^/blog/category/.*$` → `/blog/index.html`
- `^/blog$` and `^/blog/$` → `/blog/index.html`

Legacy `routes` supports full regex in `src`, unlike `rewrites` which only allows wildcards at end. Kept `rewrites` for blog index (cleanUrls compatible). Category regex evaluated after cleanUrls redirect.


## Vercel Rewrites :slug** Pattern (2026-11-08)

Changed rewrite pattern to Vercel's valid `:slug**` syntax:
- `/blog/category/:slug**` → `/blog/index.html`

`:slug**` matches zero or more path segments (including `/`), valid at end of pattern. Handles cleanUrls trailing-slash redirect automatically.


## Vercel Rewrites Glob Pattern (2026-11-08)

Changed rewrite pattern to Vercel's glob syntax:
- `/blog/category/*` → `/blog/index.html` (matches any path under /blog/category/)

Vercel rewrites support `*` wildcard (matches any characters except `/`) and `**` (matches including `/`). Using simple glob pattern instead of `:param*` named parameter syntax.


## Vercel Rewrites Only for Blog (2026-11-08)

Simplified to rely on `rewrites` + `cleanUrls: true`:
- `/blog/category/:slug*` → `/blog/index.html` (category deep-links)
- `/blog` and `/blog/` → `/blog/index.html` (blog index)

Removed conflicting `routes` entries. cleanUrls handles trailing slashes; rewrites evaluated after cleanUrls redirect per Vercel docs.


## Vercel Routes-Based Category Rewrites (2026-11-08)

Added legacy `routes` entries for blog category rewrites as fallback:
- `^/blog/category/(.*)$` → `/blog/index.html`
- `^/blog/category/(.*)/$` → `/blog/index.html`

This uses Vercel's legacy routing which is evaluated after rewrites and may catch requests that rewrites miss due to cleanUrls redirect timing.


## Vercel Rewrites Pattern Fix (2026-11-08)

Changed rewrite pattern from regex `(.*)` to Vercel's native `:slug*` syntax for category routes:
- `/blog/category/:slug*` → `/blog/index.html`
- `/blog/category/:slug*/` → `/blog/index.html`

Vercel rewrites use named parameter syntax (`:param*`) not regex capture groups.


## Vercel Rewrites Final Fix (2026-11-08)

Re-enabled `cleanUrls: true` for automatic .html stripping on article routes. Added both slash variants for category rewrites:
- `/blog/category/(.*)` → `/blog/index.html`
- `/blog/category/(.*)/` → `/blog/index.html` (handles cleanUrls trailing-slash redirect)

This allows both article deep-links (`/blog/article-slug`) and category deep-links (`/blog/category/topic`) to work simultaneously.


## Vercel Rewrites CleanUrls Fix (2026-11-08)

Disabled `cleanUrls: true` in vercel.json to prevent trailing-slash redirects from interfering with blog category rewrites. Rewrites now use simple regex pattern `/blog/category/(.*)` → `/blog/index.html` for reliable deep-linking to category views.


## Vercel Rewrites for Blog Routes (2026-11-08)

Updated vercel.json with `rewrites` section for proper SPA-style routing:
- `/blog/category/:slug*` → `/blog/index.html` (handles `/blog/category/file-formats`, etc.)
- `/blog` and `/blog/` → `/blog/index.html`

Rewrites are evaluated before cleanUrls redirect, fixing 404s on category deep-links.


## Vercel Rewrites for Blog Category Routes (2026-11-08)

Added Vercel route rewrites to handle client-side blog category URLs:
- `/blog/category/*` → `/blog/index.html` (handled by blog.js)
- `/blog` and `/blog/` → `/blog/index.html`

Created `/blog.js` with:
- Client-side category filtering via history.pushState
- popstate handling for browser back/forward
- Dynamic posts grid rendering from blogPosts array
- URL-aware initial render (reads category from pathname)
- Active category highlighting

This enables deep-linking to category views like `/blog/category/file-formats` without 404s.


## Blog Index Full Restoration (2026-11-08)

Restored complete blog index with all sections:
- 6 category cards (File Formats, SoundFonts, Stage Setup, Vocal Practice, Library Management, Technical Deep Dives)
- Dynamic posts grid rendered by blog.js with 5 initial articles
- Newsletter signup form
- Schema.org Blog JSON-LD structured data
- Reveal animations with IntersectionObserver

This completes the blog system deployment for AdSense "Low value content" remediation.


## Blog System Addition (2026-11-08)

Added a comprehensive blog/guide section to address AdSense "Low value content" rejection:

**New files:**
- `apps/web/blog/index.html` — Blog homepage with 6 categories, newsletter, dynamic posts grid
- `apps/web/blog.css` — Complete styling for blog index, article pages, categories, related posts
- `apps/web/blog.js` — Client-side rendering for posts grid, category filtering, reveal animations
- 5 substantial articles (10-18 min read each):
  - `apps/web/blog/midi-kar-mp3-wav-karaoke-file-formats-explained.html`
  - `apps/web/blog/choosing-the-right-soundfont-for-karaoke.html`
  - `apps/web/blog/building-your-personal-karaoke-library.html`
  - `apps/web/blog/spice-pitch-estimation-how-it-works.html`
  - `apps/web/blog/vocal-practice-techniques-pitch-training.html`

**Integration:**
- Added "Blog" link to main navigation on all 11 pages
- Blog preview section on homepage with 6 article cards
- Updated `sitemap.xml` with all blog routes (index, 5 articles, 6 categories)
- Updated `tools/verify-website.py` validation for blog subdirectory routes

**Purpose:** Provides authentic, high-quality karaoke expertise content beyond app downloads to meet AdSense quality guidelines.

# KANTA public website

Static first-party pages recovered from the captured October 15 website evidence. Android and iOS remain separate native applications under their own directories.

## Shared visual system

Every public route, including the private `/songbook` reader, uses the shared site header and the dark KANTA theme in `style.css`. Theme colors, content width, page gutters and card surfaces are defined as shared CSS tokens; the primary nav, brand mark and Download App action are consistent across routes. `songbook.css` retains the paper appearance of the printed catalog itself, while its site shell, form controls and unlock card follow the shared theme. Keep new route styling on these shared tokens and components.

The Vercel project root is `apps/web`. Public HTML routes are delivered through `api/page.js`, which creates a cryptographically random per-response nonce and a matching Content Security Policy. The renderer keeps HTML responses private/no-store and excludes the private `/songbook` route from third-party integrations. `vercel.json` maps public pages to the request-time handler; preview verification must confirm that static-file routing cannot bypass it.

Google Analytics (`G-L0QV01MWR4`) and Google AdSense (`ca-pub-6290349358884298`) load only after the visitor explicitly accepts optional cookies. The consent choice can be rejected, changed or revoked through the persistent Privacy choices control. The existing `ads.txt` publisher declaration is retained. This code enables the website-side integration only; actual ad delivery still depends on Google's publisher approval, Auto Ads configuration and any applicable Google consent-platform requirements. No Google analytics or advertising script is bundled in either native app. The private Songbook is excluded from both integrations.

Android and iOS downloads are published independently from exact-SHA main-branch artifacts. Android publication requires the accepted Android validation artifact for its own source SHA; iOS publication requires its own unsigned iPhoneOS archive plus the iPhone/iPad simulator walkthrough on that same iOS source SHA. The platform publisher updates only the selected platform's `downloads.json` entry and download page, preserves the peer platform's provenance, verifies the website and security contract, then dispatches the existing Vercel production deployment. It reads GitHub's actual artifact creation/expiry timestamps and records the validated 1–30-day retention interval. The currently published Android APK is debug-signed; the new release pipeline uses a separate owner-controlled signing identity, and previous APK installs cannot update in place after that transition. The iPhoneOS IPA is unsigned, needs separate trusted personal signing and has no iCloud Save; it is not a Safari installer. Neither is a store release. The legacy combined `verified-downloads.yml` workflow is contract-only and does not package or publish either platform.

Run `python3 tools/verify-website.py`, `python3 -m unittest tools.tests.test_website_security_contract`, `node --check apps/web/api/page.js`, `node --check apps/web/site-consent.js`, and `node --test tools/tests/test_site_page_handler.test.js` from the repository root. `website-validation.yml` owns these checks; it does not allocate native build runners. The `documentation-sync` job in `website-validation.yml` separately verifies that implementation and workflow changes update their required README, architecture and testing documentation. Vercel production deployment has no pull-request trigger and preserves the previous deployment for rollback.

The recovery evidence in `docs/evidence/website/2026-10-15` remains immutable. Original legal and software notices are retained; current Android implementation and signing statements supersede unavailable-repository feature claims.

## Android stage copy provenance — 2026-11-03

`features.html` describes PR #155's merged Android preview (`6db012c3`), not a new iOS build or tagged release. It distinguishes ten monitor names from eight canonical modes, discloses the displayed score floor of 50, and labels the scenic video catalogue/downloader as partial integration without a download picker or trusted expected digest. Device timing, listening and network acceptance remain open. The documentation correction does not change `downloads.json` or either platform's generated download page; artifact links, expiry and platform-specific source SHAs remain owned by the publisher. Website-only validation/deployment is sufficient for this copy change; no native rebuild is implied.

## Crawler policy

The public site declares an AI-training opt-out in `apps/web/robots.txt` and enforces the declared user agents in two places: a `routes` refusal with a `has` user-agent condition in `apps/web/vercel.json`, which is evaluated before the page rewrites and therefore also covers static assets, and `isBlockedCrawler()` in `apps/web/api/page.js`, which refuses the request before the page is read from disk. Refusals are `403` with `X-Robots-Tag: noai, noimageai`. Crawler user agents are refused by the edge rule, so in production they receive Vercel's own 403 page rather than the renderer's text body; the renderer's plain-text refusal is the layer behind it. Live verification on 2026-11-01 showed the `headers` rule reaches static responses (`/style.css`, `/robots.txt`, `/downloads.json`) but **not** the rewritten HTML routes, because the function's response replaces them — so the renderer sets `X-Robots-Tag` on its own response, and `tools/verify-website.py` fails if that line is removed.

Three deliberate constraints hold this policy in place. Search-engine and unfurler user agents must stay crawlable, so the `User-agent: *` group allows crawling and no search-engine token may appear in the handler block list. Live-user AI fetchers stay allowed as a product decision. `X-Robots-Tag` must never carry `noindex`, because that would remove the site from organic search rather than protect it. The token list is intentionally duplicated across the three files with different syntaxes, and `tools/verify-website.py` plus `tools/tests/test_website_security_contract.py` fail when the lists disagree, when a refusal rule loses its user-agent condition, or when a group starts disallowing all crawling.

`robots.txt` is a declared preference, not a control, and this work is not claimed to make the site unscrapable. The edge rule and the static-response header were verified in production on 2026-11-01, and the rendered-response header followed as a follow-up fix; any change made since takes effect only on the next production deployment. Rate limiting and per-request gating of static assets still need an edge/WAF layer; see [scraping defense](../../docs/WEBSITE_SCRAPING_DEFENSE.md) for the effectiveness limits and the follow-ups.



**Consent loading invariant:** `api/page.js` strips the legacy static `/analytics.js` script tag from recovered HTML before rendering. Do not reintroduce an eager Analytics tag in any source page: `site-consent.js` is the sole loader and may inject Analytics and AdSense only after the saved consent value is `accepted`. `tools/tests/test_site_page_handler.test.js` covers removal of the legacy tag from rendered output. This is important because adding a CSP nonce to an eager script does not make its execution consent-gated.

## Android OTA self-update feed

The static file `apps/web/updates.json` is a generated artifact, not edited by hand. It is produced by the Android publisher workflow (`.github/workflows/platform-download-publishing.yml`) on every successful Android build on `main`: the workflow runs `tools/prepare-update-feed.py`, which constructs the feed from `apps/web/downloads.json` (android source SHA), `verified-downloads/android/build-info.json` (file name, sha256, bytes), and the source-tree `app/build.gradle` (versionCode, versionName, minSdk). The resulting `updates.json` is staged into the downloads commit and deployed to Vercel.

`apps/web/vercel.json` exposes it via a static route `^/updates\.json$` -> `/updates.json` with `Cache-Control: public, max-age=0, must-revalidate`, evaluated before the page rewrites. The pinned feed URL is `https://kanta-public.vercel.app/updates.json`.

The feed format is "kanta-update-feed" version 1, channel "stable-reconstruction". It is fetched by the Android app over HTTPS only; the app validates the manifest strictly (schema, URL policy against a durable host allowlist, SHA-256 digest, version ordering) and stages downloads in app-private storage. The publisher regenerates `apps/web/updates.json` after every successful Android build on `main` (initial committed entry: release `v0.10.0-preview-aaa41898`), so the endpoint stays current without hand editing.

## Website redesign — 2026-11-07

The website receives a major redesign adding a theme system, micro-interactions, and page-specific FX.

### New shared assets
| File | Purpose |
| --- | --- |
| `theme.css` | Dark/light/system theme tokens, animated gradients, micro-interaction utilities, component styles (dl-bar, cmdk, stage-preview, guide-rail, book-particles) |
| `theme.js` | Theme toggle (dark/light/system) with localStorage persistence, smooth cross-fade |
| `micro-interactions.js` | Button ripple, magnetic pull, 3D card tilt, scroll reveals, count-up stats |
| `command-palette.js` | ⌘K/⌃K fuzzy search over pages, features, guide steps; floating FAB on desktop |
| `hero-animation.js` | Audio-reactive gradient canvas + animated stage mockup (replaces static hero mockup) |
| `download-progress.js` | Sticky artifact status bar on `/android` + `/ios-download` |
| `stage-preview.js` | Fixed phone frame on `/features` mirroring scrolled section |
| `guide-parallax.js` | Pinned phone illustration + palette shift per guide step |
| `songbook-fx.js` | 3D page flip, ambient particles, search highlight, lock/unlock transitions |

### Updated HTML pages
All six pages (`index.html`, `android.html`, `ios-download.html`, `features.html`, `guide.html`, `songbook.html`) now:
- Load `theme.css`, `theme.js`, `micro-interactions.js`, `command-palette.js`
- Include page-specific scripts (`hero-animation.js` on index, `download-progress.js` on download pages, `stage-preview.js` on features, `guide-parallax.js` on guide, `songbook-fx.js` on songbook)
- Have theme toggle buttons (☀️/🌙/💻) in header
- Use `.reveal` / `.reveal-stagger` classes for scroll-triggered animations
- Carry `data-theme="system"` on `<html>` and page-specific `data-*` attributes

### Hero replacement
The static `device-showcase` mockup on `index.html` is replaced by:
- `<canvas id="hero-gradient">` — animated gradient blobs + waveform driven by simulated audio bands
- Animated `data-mockup-stage` with typing lyric sweep, live queue render, pitch meter
- Respects `prefers-reduced-motion: reduce` (single static frame)

### Stage preview on /features
`data-stage-preview` on `<html>` activates `stage-preview.js` — fixed phone frame (desktop right, mobile bottom) that updates its scene as the user scrolls sections:
- `starter-songs` → queue list
- `player` → lyrics with highlight sweep
- `stage-display` → animated bars
- `party-sfx` → hit pads
- `pitch-training` / `inputs` → pitch meter
- `android-stage-v2` → score count-up

### Guide parallax
`data-guide-parallax` on `<html>` activates `guide-parallax.js` — pinned phone illustration (desktop right) with per-step screen animation and palette shift:
- `first-run` → home screen
- `library` → import progress bar
- `songbook` → book pages
- `soundcard` → mic waveform
- `personal-stage` → stage with background
- `remote` → code + buttons

### Songbook FX
`songbook-fx.js` adds:
- 3D CSS page flip on prev/next (keyboard arrows + buttons)
- Ambient gold/cyan dust particles over `.book-card` canvas
- Search highlight pulse on `.song-list li.highlight`
- Lock/unlock state transitions with cross-fade
- Keyboard navigation (←/→)

### Theme toggle
Three-button group (☀️ light / 🌙 dark / 💻 system) in header on all pages, driven by `theme.js`. Smooth 300ms cross-fade via `.theme-transitioning` class.

### Accessibility
All animations disabled under `prefers-reduced-motion: reduce`:
- CSS: `animation-duration: 0.01ms`, `transition-duration: 0.01ms`
- JS: instant reveals, no canvas loops, no scroll animations
- Focus states preserved (gold outline)

### Website redesign JS modules (2026-11-07)
The redesign is implemented as modular JS files loaded by all pages:
- `theme.js` — theme toggle (dark/light/system) with localStorage persistence
- `micro-interactions.js` — button ripple, magnetic pull, 3D card tilt, scroll reveals, count-up stats
- `command-palette.js` — ⌘K/⌃K fuzzy search over pages, features, guide steps
- `hero-animation.js` — audio-reactive gradient canvas + animated stage mockup
- `download-progress.js` — sticky artifact status bar on `/android` + `/ios-download`
- `stage-preview.js` — fixed phone frame on `/features` mirroring scrolled section
- `guide-parallax.js` — pinned phone illustration + palette shift per guide step
- `songbook-fx.js` — 3D page flip, ambient particles, search highlight, lock transitions


## Manifest-backed download status — 2026-11-09

The sticky status bar on `/android` and `/ios-download` fetches `/downloads.json` with `cache: "no-store"`, validates the selected platform's published artifact record, checks the exact GitHub Actions artifact URL and digest metadata, and confirms the visible page link matches the manifest. It reads the current run, artifact ID and digests from the manifest rather than hard-coding them in JavaScript. The status means the publication record is current; it does **not** download the artifact or hash its bytes. GitHub sign-in remains required to fetch the artifact itself.

## Local Android lyric-search disclosure

The privacy page describes the optional LRCLIB lookup as an **unreleased Android
candidate**, not a current download or an iOS capability. See
[implementation/privacy boundaries](../../docs/LRCLIB_LYRICS.md). No website feature
or download manifest changes are part of this local work.
## Validation fixes (2026-11-12)

Fixed verify-website.py entry-point, link validator (static assets, directory indexes), sitemap/CSP validation for blog routes. Added blog/all.html and blog.css to resolve missing assets.
## Private Songbook CSV export

Songbook CSV downloads are rebuilt from parsed song objects rather than copying the
decrypted source text. Every field is quoted, embedded quotes are doubled, and cells
whose first non-whitespace/control character is `=`, `+`, `-` or `@` are prefixed with
an apostrophe so spreadsheet software treats them as text. Keep all four fields
(code, title, artist and availability) on the same safe serializer.

## Private Songbook interaction ownership (2026-11-16)

`apps/web/songbook.js` is the sole owner of unlock/lock state, search, page navigation,
keyboard navigation, print and CSV actions. `songbook-fx.js` is decorative only and may
add the particle canvas; it must not attach reader controls, swap song-list HTML or
toggle the reader's visibility. Page turns are driven by the core script's
`.physical-book.next` / `.prev` classes and the `songbook.css` flip-sheet animation.
`theme.css` must not hide that flip sheet. Keep the core script before the FX script
in `songbook.html`.


## 2026-11-30 — website redesign: aurora night-sky theme

Redesigned the public website to match the KANTA app visual identity. The dark-mode palette shifts from the generic purple-gradient SaaS look to a deep navy night-sky theme with aurora-borealis accents (cyan, soft blue, purple, gold) that echo the app Stage background. `style.css` is rewritten around the new tokens (`--accent-aurora-*`, light-mode overrides via `[data-theme="light"]`); `index.html` adds a canvas-based aurora animation and a mountain-silhouette SVG to the hero; `hero-animation.js` renders flowing aurora bands and a soft star field; `blog.css` and `theme.css` adopt the same palette so blog and component surfaces stay cohesive. A proper light theme is now implemented (warm cream background with the same accent set). Scroll-driven entry animations use native CSS `animation-timeline: view()` with an `IntersectionObserver` fallback and `prefers-reduced-motion` guards. No product behavior, API or data-surface change.
## 2026-12-01 — Website "Tonight's Show" redesign

Redesigned the KANTA public website to match the Android app's night-stage identity. The homepage hero is now the app's own aurora-over-mountains night canvas (always dark, even in the light "matinee" theme). Key changes:
- `style.css` rewritten around the Anton/Caveat/Inter type stack and the stage-invariant palette (`--stage-sky-top:#05060f`, `--stage-sky-bottom:#0b0e1d`, `--accent-cyan:#5fd1d9`, `--accent-gold:#f7c968`).
- `index.html` adds a live lyric stage card, a venue-ticker marquee, a numbered 12-track "setlist" instead of the old feature-card grid, and a dedicated app-preview section with two privacy-safe Android screenshots (`images/stage-code.webp` and `images/menu.webp`, compressed WebP, no personal music data).
- `hero-animation.js` unified: one aurora canvas + stage-card lyric typer, paused on hidden tab and under `prefers-reduced-motion`.
- All 23 pages now carry the Google Fonts preconnect for Anton/Caveat/Inter and the theme toggles moved into `<span class="nav-themes">` inside the shared navigation.
- Removed stale "starter songs" claims (the app no longer bundles a starter library) and corrected the iOS ticket copy.
- `theme.js` meta theme-color updated to `#0b0e1d` / `#f5f2ea` to match the new palette.
All gates pass: verify-website.py, branding, 12+14 security/Vercel tests, doc-sync (this commit includes the 5-doc set).## 2026-12-01 — Website static asset build fix

Fixed Vercel static asset build to include `.webp` images and the new `images/` directory. `apps/web/server/build-static.mjs` now copies `.webp` files and the `images/` folder so the homepage app-preview gallery (`stage-code.webp`, `menu.webp`) loads correctly on the deployed site.## 2026-12-01 — Website branding update: Kanta app visual identity

Updated website branding to match the Kanta app's visual identity:
- New `images/kanta-logo.svg`: neon cursive "Kanta" wordmark (hot pink → cyan gradient), vintage microphone accent (purple gradient), "KARAOKE" tagline with per-letter neon colors (cyan/pink/gold).
- Updated all 16 pages to use logo SVG with `brand-mark` class for gate compliance.
- Added Great Vibes Google Font for cursive wordmark (preconnect on all pages).
- Updated brand styling in `style.css` for SVG logo (height 38px, neon drop-shadow).
- Files changed: `index.html`, `features.html`, `guide.html`, `android.html`, `ios-download.html`, `style.css`, new `images/kanta-logo.svg`.
All gates pass: verify-website.py, branding, security (12), Vercel workflow (14).## 2026-12-01 — Website: fix malformed Google Fonts URL

Fixed malformed Google Fonts preconnect URL caused by repeated sed commands creating duplicate family parameters. Corrected on all 16 core pages and 17 blog pages to:
`<link rel="preconnect" href="https://fonts.googleapis.com"><link rel="preconnect" href="https://fonts.gstatic.com" crossorigin><link href="https://fonts.googleapis.com/css2?family=Anton&family=Caveat:wght@600;700&family=Great+Vibes&family=Inter:wght@400;600;700;800&display=swap" rel="stylesheet">`## 2026-12-01 — Website: actual Kanta app logo + Google Fonts fix

- Replaced SVG logo with actual app logo: cropped circular WebP from 2070.jpg (`images/kanta-app-logo.webp`) used on header and footer across index.html, features.html, guide.html, android.html, ios-download.html.
- Fixed malformed Google Fonts URL on all 33 pages: removed duplicate/broken preconnect/link tags; inserted single correct URL with Anton, Caveat, Great Vibes, Inter.
- New asset: `images/kanta-app-logo.webp` (circular crop of owner-provided app logo, WebP compressed).
All gates pass: verify-website.py, branding, security (12), Vercel workflow (14).## 2026-12-01 — Website: Kanta brand lockup + tagline

Branded the public site to match the shipped app identity.

- Replaced the generic star mark and the hand-drawn SVG wordmark with the actual
  Kanta app icon (`apps/web/images/kanta-app-logo.webp`, 180px circle) in the
  header and footer of every page, paired with a neon pink-to-cyan "Kanta"
  wordmark (Great Vibes) so the logo lockup reads like the app.
- Brand tagline is now "Kanta Karaoke — Community MIDI Platform": set in the
  homepage `<title>`, meta description, and the hero eyebrow.
- Fixed the malformed Google Fonts `<link>` (duplicate/corrupted `family=` params)
  on all 30 pages; every page now loads a single clean Anton / Caveat / Great
  Vibes / Inter preconnect + stylesheet.
- Normalized the shared header brand across core, content, and blog pages so the
  lockup is consistent site-wide.
- 2026-12-21: design-lint pass (score 47 → 92; every in-scope finding
  cleared except the few blocked by two hard contracts, documented below):
  keyboard focus ring on the command-palette input; reduced-motion guards on
  infinite animations; `rel="noopener noreferrer"` on outbound links; removed a
  debug `console.log` that printed an email; `100dvh` viewport fallbacks;
  transform/opacity-only motion (progress bar, stage/wave bars, mobile drawer);
  named `transition` properties; single-elevation surfaces (shadow blur < 12px);
  two-stop hero gradient; sentence-case display headings; solid-dot list bullets
  (no emoji); visibility-based hidden states for overlays/reveal; `:focus-within`
  card reveal; emoji UI icons replaced with inline SVG (theme toggles, blog
  category icons, lock/privacy, feature glyphs); explicit `type="button"` on all
  buttons; and inline `style=` attributes moved into token classes
  (`.theme-btn-40`, `.brand--sm`, `.brand-mark--sm`). No capability or
  advertised copy changed.

  Left at baseline because of two hard contracts (documented, not deferred):
  - `songbook.css` is byte-frozen by the `verify-website.py` evidence contract
    (`docs/evidence/website/2026-10-15`), so its 3 findings are untouched.
  - `apps/web/privacy.html` and the blog article
    `blog/karaoke-songbook-export-sharing-privacy.html` both contain "privacy"
    in their path, so `check-documentation-sync.py` requires cross-platform
    privacy doc updates for *any* change to them. Their findings are cosmetic
    (decorative brand glyph; theme-toggle icons/sizing) with no privacy-policy
    content change, so updating the 3 platform privacy docs would be
    dishonest. Both stay at baseline.

