Process: before substantive changes, follow [the engineering architecture contract](docs/ENGINEERING_ARCHITECTURE_CONTRACT.md) — including its mandatory session-handoff rule.

## 2027-01-02 — Fullscreen lyrics inset fires on first layout (no rotation needed)

`OnLayoutChangeListener` on `fullscreenTransport` registered **before** `overlayFrame.addView()`. Fallback `post()` ensures inset set even if pre-measured. Bottom inset = `transport.getMeasuredHeight() + dp(24)`. Fixes: lyrics invisible until rotation.

## 2026-12-30 — Fullscreen lyrics inset fixed; transport controls restored; chevron always `>`

Lyrics in fullscreen now render correctly above the transport bar. The bottom inset is calculated from the measured transport controls height (`fullscreenTransport`) plus margins, not the full screen height. `fullscreenTransport.addOnLayoutChangeListener` updates `StageSurface.setOverlayInsets` once the transport row is laid out.

## 2026-12-30 — Fullscreen transport controls restored; chevron always `>`

Fullscreen overlay now includes a `KantaTransportControls` row at the bottom (shuffle, previous/restart, play/pause, next, repeat), driven by `SessionController.isPlaying()`. The chevron is `ic_chevron_right` (`>`) in both fullscreen (`kanta.fullscreen.chevron`, exits) and Stage landscape (`kanta.stage.fullscreen.chevron`, enters) — never flips to `<`.

## 2026-12-30 — Fullscreen pivot: clean stage + global chevron toggle (owner-directed)
in both orientations. The chevron is a global toggle — tapping the `>` chevron
in fullscreen exits to the Stage, and tapping the matching `>` chevron in the
Stage landscape utility pane enters fullscreen. The internal dock is removed
from fullscreen; the HUD pills follow the INVISIBLE-never-GONE contract.

## 2026-12-29 — Fullscreen dock in both orientations (owner-directed)

Fullscreen is no longer landscape-only: it follows the app's orientation
lock, and the utility pane (search row, transport, keypad) is a layout
sibling of the stage — a 360dp right-hand column beside the stage in
landscape, a bottom row under the stage in portrait — re-docked live by
`onConfigurationChanged`. The chevron toggles the dock (open by default);
closing collapses it to GONE so the stage fills the screen, sliding
horizontally in landscape and vertically in portrait. The former bottom HUD
dock (time line, transport row, Up Next ticker) is removed. Contract pins in
`test_android_stage_modes_and_fonts.py` (forced-landscape negation, dock
sibling, rotation re-dock, no-bottom-dock),
`test_android_fullscreen_hud_autodimm.py` (pills INVISIBLE, dock may be
GONE) and `test_lyric_two_rows_and_cleanup.py` (time tag negated).
`RuntimeChecks`'s fullscreen walk is re-pinned to the dock (open by
default, four-button transport, retired tags negated), and the orphaned
`stage_restart` string is removed. Local: host suite 544/544.

## 2026-12-29 — Songbook PDF white three-column print layout (owner-directed)

The generated songbook moved from the navy single-column design to a white
print layout (reference: the Kara-Okay three-column songlist): KANTA
wordmark (flat navy on white; design master re-issued 512x236) with the
album title and song count in the header, a brand-blue divider, three equal
columns of Title | song number | singer (111 songs per page, filled
column-major), row hairlines, column gutter rules and a "KANTA Songbook /
Page N of M" footer. `SongbookPdf.java` holds the layout; `SongbookLogo.java`
embeds the white-master JPEG. `SongbookPdfRegressionTests` re-pinned with
palette negation of the retired navy tokens (local: 145 checks OK).

## 2026-12-24 — Stage inline audio panel (equalizer toggle)

The Stage search-row equalizer button now toggles an inline audio panel
(`KantaAudioPanel.kt`) in the Stage's bottom slot, replacing the keypad and
transport buttons (and the queue card) while open — owner-directed, no
dialog/sheet/window. It wraps the existing session surface (party pads 0-7,
mic/monitor/scoring, music + monitor volume, pitch practice / voice coach /
pitch settings) and refreshes on the activity tick. The equalizer no longer
binds the embedded Stage Controls tray; that trigger is removed (the tray
machinery remains for the fullscreen chevron panel). Contract file:
`test_stage_inline_audio_panel.py`.

## 2026-12-24 — Fullscreen chevron tap wired; bare glyph

The fullscreen right-edge chevron reached v1188 with no click listener (taps
did nothing; `FullscreenHud.togglePanel()` was unreachable by touch). Its
construction site now sets `setOnClickListener` → `fullscreenHud.togglePanel()`,
and the handle is a bare `ImageView` (owner: no button chrome), same 56dp
target, tag, and inset behavior. Contract pins added (wiring asserted,
framed-button construction negated).

## 2026-12-24 — Publish job release-repo env (`KANTA_RELEASE_REPO`) restored

`platform-download-publishing.yml`'s publish job never set the `KANTA_RELEASE_REPO` variable that `tools/publish-platform-download.py` and `tools/generate-android-release-notes.py` read for the release repository; both fell back to the source repository. While the source repo was public that fallback was harmless (its old pre-split release list was anonymously readable), but it also made the notes' "Previous Android preview" point at stale source-repo tags (v1170's notes cited v1160). After the source repo went private the fallback 404'd under the release-only `KANTA_RELEASE_PACKAGES_TOKEN` and the 21:58 UTC 2026-12-23 publish for 8ab97ae failed at release-notes generation. The job env now sets `KANTA_RELEASE_REPO: usermalik20-del/Kanta-release-packages` (matching what the unit tests always simulated); the release list, previous-release lineage and compare range now use the release repository as designed.

## 2026-12-24 — CI ancestor-check fetch authenticated (source repo now private)

The source repository became private on 2026-12-24. `android-validation.yml` runs
`actions/checkout` with `persist-credentials: false`, then performs a follow-up
`git fetch origin +refs/heads/main:refs/remotes/origin/main --tags` — an
unauthenticated fetch that only ever worked while the repo was public. After the
visibility flip every android-validation run failed in ~25 s with
`fatal: could not read Username for 'https://github.com'` (exit 128) before any
build step. Fix: the fetch step now carries the read-only job token as an
`Authorization: Basic` extraheader built at runtime in the step's shell
(`GIT_CONFIG_COUNT/KEY_0/VALUE_0` exports, `contents: read` permission is
sufficient for reading the `main` ref). The token is injected from the `github.token` expression via a step env (the `GITHUB_TOKEN` env var was observed empty in pull_request jobs) and GitHub's git endpoint accepts token auth
only in Basic form — a `token`/`Bearer` header is rejected with 401 (verified
against the live endpoint) — which is why the header is `x-access-token:<token>`.
The fetch command line is byte-identical (it is pinned by
`test_workflow_path_ownership`), `persist-credentials: false` is unchanged,
and no secret ever reaches the log (the base64 is computed at runtime and the
step has no secret-scoped env).

## 2026-12-16 — TinySoundFont E0–E15 re-pin (`40cb7de`) + highlight banner

Vendors fork main `40cb7de6f45c994732536254f7343a05071d818b` (release `kanta-vendor-40cb7de`) from `ec03b9b`; `tsf.h` + `HARDENING.md` byte-identical, `PROVENANCE.json` revision/hashes updated, `stb_vorbis.c` unchanged. Delta: E16+E1, E7 portamento, E9 retrigger/weighted stealing, E10 effect buses (Freeverb) + `tsf_set_reverb_predelay`, E11 spec modulators, E12 GS NRPNs (opt-in), E13 `tsf_set_limiter` (off by default), E14 zero-copy APIs (mapped-lazy path unchanged), E15 ARM perf (bit-identical). No new engine API is wired — limiter/pre-delay never called; audible delta is E7/E9/E11 (+ E10 wet path with effects on). `tools/tests/test_android_tsf_e8_level_curves.py` pin test renamed to `test_vendor_pin_is_the_merged_engine_revision` with the new sha. The SoundFonts-page highlight card now uses the new `kanta_soundfont_engine_highlight.jpg` banner (2688×1512, layout unchanged). Gates: native `soundfont-test.c` exit 0, host suite 497 OK, ktlint/detekt/assembleDebug/lint, doc-sync. Device A/B listen outstanding.

## 2026-12-15 — TinySoundFont E8 level-curve re-pin

Vendors fork main `ec03b9bff848ba84114d334cb1f16eec03611aee` (release `kanta-vendor-ec03b9b`). KANTA keeps the engine default — SF2/FluidSynth velocity attenuation `min(96,-40*log10(velocity))` and additive CC7/CC11 attenuation `min(96,-40*log10(cc/127))` dB; `TSF_COMPAT_CLASSIC_CURVES` stays an engine option, not selected. CC7/CC11 need no new JNI (existing `0xB0` route → `tsf_channel_midi_control`). The removed `tsf_channel_set_keyshift`/`get_keyshift` APIs: `kanta_sf_set_keyshift` now maps to the per-channel file-part transpose (−24..+24); the getter is gone. Host gate `tools/tests/test_android_tsf_e8_level_curves.py` + native `e8_level_curve_checks` in `soundfont-test.c`.

## 2026-11-30 — All-rejected Android imports do not leave empty albums

`LibraryRepository.importSource` must remove and persist cleanup of a newly created source when a completed batch leaves no song rows. Keep partial-success albums. Preserve exception/cancellation rollback and do not remove an existing empty Individual Imports source, which remains reusable.


## 2026-11-30 — KANTA 989 SoundFont engine pin
Vendor pin: TinySoundFont fork `usermalik20-del/tinysoundfont` moved from `99ef916` (release `kanta-vendor-99ef916`) to `b7692fe` (release `kanta-vendor-b7692fe`), now vendored with no local delta. Validate engine changes with `apps/android/tests/soundfont-test.c` and `soundfont-file-test.c` (gcc `-Wall -Wextra -Werror` plus Clang UBSan locally; CI adds ASan and the sanitizer battery) before touching playback behaviour. New engine features: parametric multi-voice chorus/reverb, LFO waveforms, poly pressure (CC25), portamento (CC65), sostenuto (CC66), GS key shift (NRPN 127/118), GS SysEx reverb/chorus macros.

## 2026-11-30 — SoundFont allocation is process-wide

A `SoundFontPlayback` owns one synthesis worker, but cancelled pending loads
finish asynchronously while a replacement may start on another worker.
Therefore the native tracked-payload ceiling must be one atomic process-wide
counter, not `_Thread_local` accounting. The cached `MemAvailable` budget is
also atomically published, and open-failure diagnostics are thread-local.
Keep the 3 GiB floor / 90%-of-`MemAvailable` policy, preserve overflow and
allocation-failure paths, and retain the barrier-based concurrent allocator,
budget-cache and open-reason regressions. KANTA CI runs `soundfont-test.c`
under `-Wall -Wextra -Werror` and ASan/UBSan; `soundfont-file-test.c` is an
optional local actual-file probe.

## 2026-11-30 — KANTA 984 Screenshot capture removed from the CI gate

Owner request: the emulator runtime gate no longer captures or requires screenshots. tools/run-android-runtime.py previously read the stage screencap, 19 required UI-walkthrough PNGs and the camera capture from app-private files and raised on any missing/empty one; that is gone — acceptance is the "KANTA runtime: ... checks passed" instrumentation result alone. The workflow artifact list keeps the APKs, lint reports, android-runtime.log, android-logcat.log, browser-remote.png (Chrome companion check, a different gate) and emulator.log. No walkthrough video existed in the Android validation. RuntimeChecks still calls capture() — that is app behavior, untouched. The runner contract (test_android_runtime_runner.py) now pins the no-capture spec. This round also fixed the three stale homeLayoutChecks assertions the UI walk hit first on the emulator (983 line-216 failure): toggle labels the offered mode, 12dp margins on the pill, row (not pill) as shared parent.

## 2026-11-30 — KANTA 983 Bundled-font URIs are the registry’s opaque form

The 968–982 "Android emulator runtime checks" red is root-caused and fixed. FontStoreChecks built bundled URIs with Uri.parse("kanta-font://<id>") — a hierarchical URI — while the registry’s Option.uri is opaque kanta-font:<id> (Uri.fromParts, which AOSP documents as always producing an OpaqueUri). The two never equals(), so BundledLyricFonts.load() matched no option and every select() timed out on every runtime (the app’s UI always used registry URIs, so real devices were fine all along). 981’s "all build levels null" probe used the parse form and therefore measured the mismatch — the "emulator rejects variable fonts" claim was a false trail; 982’s registry-form probe passed for all 26 static faces on the emulator, and the static swap is kept (proven decode, identical rendering). Rule: obtain bundled URIs only via BundledLyricFonts.optionFor(id); never hand-build kanta-font URIs. Remaining first-time-on-emulator surface in this run: the rest of FontStoreChecks (custom provider, restore/clear), Lrclib/StageLyricLayout/PdfPageView checks and the UI walk.

## 2026-11-30 — KANTA 982 bundled fonts are static instances
The "Android emulator runtime checks" gate was red from 968 to 981 on "Built-in font selection must complete". The root cause is now proven, not inferred: the CI x86_64 emulator's from-data font builder (Typeface.Builder/Font -> Skia) returns null for variable (fvar) TTFs at every weight level — weighted+variation, weight-only and plain alike — while static fonts decode fine (971-era probe: plain static under 20 ms). 981's stepwise ladder could not help because the plain level was null for the 14 variable files as well. 982 replaces the asset set with static single-weight instances (Google Fonts css2 static delivery, wght 400/600/700/800; identical design points, same OFL) and adds a full-map decode probe whose assertion lists every failing URI. Do not re-introduce variable font files into assets/lyric-fonts without a CI run proving the emulator decodes them (the contracts now reject fvar). Log-fetch lesson: the job-log blob host rotates (a4/a5/a12...); pin it via Quad9 (9.9.9.9:53 TCP) into /etc/hosts, then curl the signed redirect URL.

## 2026-11-30 — KANTA 981 bundled font decode ladder
The "Android emulator runtime checks" gate failed from 968 through 980 on "Built-in font selection must complete": on the CI x86_64/swiftshader image, Typeface.Builder builds of the bundled variable fonts with a weight design point return null even though plain decodes of the same files succeed (plain decode < 20 ms; the weighted build is the only untested delta in 971's probes, and the current synchronous select makes a timeout equivalent to load()==null). 981 degrades BundledLyricFonts.Option.load stepwise — weight+variation, weight-only, native face — and FontStoreChecks verifies the direct decode with a message naming the failing level. If the emulator font check ever fails again, read that assertion message before suspecting workers or thread dispatch: bundled select/preview are synchronous and always fire the callback.

## 2026-11-29 — CI sanitizer fixture moved (973-978 push)
The `android-validation` workflow's "Native SoundFont sanitizer regression" step now runs `/tmp/kanta-soundfont-test apps/android/tests/fixtures/kanta-tone.sf2` instead of `apps/android/app/src/main/assets/starter/kanta-tone.sf2`, because the bundled starter assets (three demo banks plus licenses) were removed from the app in 973; `kanta-tone.sf2` survives only as a test fixture (the same file also seeds `androidTest/assets/soundfont/` for the device checks). No other gate changed: doc-sync, build+lint+coreRegression, Chrome companion, owner-signing and the emulator runtime checks are unchanged, and the 973-978 feature set is documented in the six owner docs committed alongside it.

## Daily CI health sweep (2026-11-18)

`.github/workflows/daily-ci.yml` runs `KANTA Daily CI` on `schedule` (03:17 UTC /
11:17 AM Philippines, deliberately off the top of the hour) and `workflow_dispatch`.
It is a health orchestrator, not a release pipeline: it calls the existing
`website-validation`, `verified-downloads`, `android-validation` and `ios-validation`
workflows as reusable (`workflow_call`) gates, all in parallel, and any failing
deterministic gate turns the run red with no automatic rerun. The Android call
passes `daily_health: true`; the owner-signing and BLA-hardening steps require that
input to be absent, so daily runs build unsigned material only and never sign or
publish. Reusable calls execute inside the caller's run, so the
`platform-download-publishing.yml` `workflow_run` filter never matches a
`KANTA Daily CI` run: daily CI answers "is main healthy?" while publishing CI alone
answers "should users download this?". The four called workflows now embed
`github.event_name` in their concurrency groups so scheduled runs can never cancel,
or be cancelled by, push-triggered validation runs. All existing `if: always()`
diagnostic and artifact uploads are unchanged.
First-run repair (same day): a new caller's `github.run_number` starts at 1, below the Android build's bounded release range, so the first health run failed with `kantaVersionCode outside bounded release range`; the build step now floors any allocation below the documented baseline (10), guarded by a workflow-ownership regression test. Local baseline builds are unaffected.

## User-facing wording and README scope

Follow [the plain-language writing guide](docs/USER_FACING_LANGUAGE.md) for app labels,
messages, public website copy, download descriptions and the root README. Keep jargon,
implementation notes, commit/run IDs and detailed test evidence in developer docs or
diagnostics. Never hide installation, data-loss, privacy or unverified-device limitations.
Keep the root README a short user introduction (aim for at most 100 lines); do not prepend
engineering updates. Required README sync should change the affected user explanation or
contributor link, with technical evidence in the other required owner docs. The previous
README is preserved in `docs/README_HISTORY.md` as historical, not current, guidance.

## Android standby video lifecycle and truthful runtime evidence (2026-11-10)

Follow-up to the ordering repair in PR #192: `MainActivity.onStart()` now registers
its session listener (which synchronously creates the primary stage) before activating
visuals. Previously the first-launch activation saw a null presenter and left the newly
created `BackgroundStage` inactive, so it never prepared standby video. Existing
stop/start and fullscreen visibility ownership remain unchanged.

Standby live-frame evidence now advances only from `TextureView.onSurfaceTextureUpdated`
in the embedded and fullscreen renderers, not from playback or UI refresh timers.
The embedded renderer gates notification on active BGV media; the fullscreen renderer
requires an active foreground prepared player. Frozen/absent video cannot pass merely
because a timer runs. Playback, queue and media selection stay controller-owned.

Android validation no longer runs the emulator runtime step (x86_64 dropped from the release in 2026-12-09; the owner device-tests via `tools/run-android-runtime.py` in `KANTA_RUNTIME_TARGET=device` mode). The blocking CI gates are the build/lint/core-regression step and the publishing gates; failures preserve diagnostic artifacts (build log, lint reports, APKs) with `if: always()` on the upload step.

Three source-contract regression guards failed before this repair and pass afterward:
first-launch activation order, actual-texture frame evidence, and CI failure propagation.
Local static/Python checks are not emulator acceptance; exact-head CI must prove the
standby assertion and every required UI capture before claiming runtime verification.

## CI: Fix Trusted Main Branch Check (2026-11-09)

Fixed Android validation workflow to properly fetch full main branch history before ancestor check:
- Added explicit `git fetch origin main` and `git fetch origin main --tags` before the trusted_main check
- Fixes "ref outside main history" error on push to main branch
- Ensures git merge-base --is-ancestor check has access to full main branch history
## CI: Fix Trusted Main Branch Check (2026-11-09)

Fixed Android validation workflow to properly fetch main branch before ancestor check:
- Added explicit `git fetch origin main --depth=1` and `git fetch origin main --tags --depth=1` before the trusted_main check
- Fixes "ref outside main history" error on push to main branch
- Ensures git merge-base --is-ancestor check has access to up-to-date main branch history
# KANTA Reborn — Agent Configuration

## Mandatory UI, Kotlin, and Architecture Contract

Before creating or modifying UI, read [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md). For Kotlin migration work, follow [`docs/KOTLIN_MIGRATION_PLAN.md`](docs/KOTLIN_MIGRATION_PLAN.md).

- **Kotlin-first:** all new Android features, UI binders, and refactors must be written in `.kt`. Keep existing working `.java` files intact unless explicitly requested; use Java–Kotlin interoperability.
- **Design primitives:** compose new screens from `apps/android/app/src/main/java/ph/kanta/reborn/ui/components/` and `KantaLiquidGlass`. Do not introduce raw `SeekBar`, default framework `Button`, unstyled `CardView`, rectangular outlined controls, thick opaque borders, or arbitrary one-off gradients.
- **Color hygiene:** use resource/theme tokens; do not hardcode hex colors in new XML or Kotlin/Java UI code.
- **Liquid Glass:** preserve the dark canvas, layered/translucent surfaces, 20dp card target, 12dp squircle icon badges, 999dp pills, subtle 1dp hairlines, and graceful pre-Android-12 fallback described in `docs/DESIGN_SYSTEM.md`.
- **Architecture:** UI renders state and forwards events. Keep audio, network, durable file I/O, persistence, and native-engine lifecycles outside UI classes. New complex state should use a presentation boundary with immutable state and flows when appropriate; do not fabricate ViewModels or start a Hilt/Koin migration without an explicit design.
- **Behavior:** preserve single-source-of-truth controllers, FIFO queue identity, generation fences, cancellation, idempotency, accessibility, and lifecycle ownership.
- **Logging:** do not add `println` or ad-hoc logging. Follow the existing diagnostics boundary; a future Timber migration requires its own scoped change.
- **Verification:** run the narrowest relevant host/core tests, `compileDebugKotlin` for Kotlin changes, and `lintDebug` plus lint-contract checks for Android UI/resource changes. Report device, signing, deployment, and release states separately.

The repository is Java-first during this incremental transition; this contract does not authorize a wholesale rewrite.


## Model Groups

| Group | Purpose | Models |
|-------|---------|--------|
| Tier 1 · Free Main Coder | Primary coding agent | DeepSeek V4.1 Flash, DeepSeek V3.2, Qwen3-Coder, Gemini 3.6 Flash, Grok 4.7, Mistral Medium 3.5 |
| Tier 1 · Free Grunt Workers | Fast parallel sub-agents | DeepSeek V4.1 Flash, Qwen3-Coder, Gemini 3.5 Flash |
| Tier 1 · Free Overflow | Spare quota | DeepSeek V3.2, Grok 4.7, Mistral Medium 3.5 |
| Tier 2 · GPT Plus | GPT subscription models | GPT-6.1 Sol/Terra, GPT-6 Luna/Sol/Astra, GPT-5.6 Luna/Sol/Terra |
| Tier 3 · Paid Escalation & Reviewer | Highest capability | GPT-6.x, Claude Sonnet 5, GPT-5.6 |

## Agent Assignments

| Agent | Model Group | Focus |
|-------|-------------|-------|
| General Sub Agent | Tier 1 · Free Grunt Workers | Exploration, research, bulk processing |
| Migration & Architecture Agent | Tier 3 · Paid Escalation & Reviewer | Architecture, migrations, refactors |
| UI/UX & Theme Design Agent | Tier 1 · Free Main Coder | Visual design, UX, accessibility |
| Offline-First Data Agent | Tier 1 · Free Main Coder | Data persistence, sync, offline |
| QA & Build Integration Agent | Tier 1 · Free Grunt Workers | Testing, CI, build validation |

## BLA Hardening

- **Web**: `vercel-deploy.yml` runs `npx --yes bla-agents@3.1.2 harden ./apps/web --verify` before Vercel build. The CLI writes `.bla-hardened` output, but the Vercel route handler still serves the original source files; no Vite plugin or replacement step consumes the candidate.
- **Android**: the CLI runs after `:app:assembleRelease` against DEX intermediates and writes `.bla-hardened` candidates. The output is not repackaged into the APK; this step is non-blocking and is not a release security gate.
- **Credential isolation is mandatory**: third-party BLA code must not receive `VERCEL_TOKEN`, Android signing secrets, or a persisted GitHub checkout credential. Keep `actions/checkout` set to `persist-credentials: false`; scope the Vercel token to only Vercel API/CLI steps; scope signing secrets to the single release Gradle step; delete the temporary keystore with an `EXIT` trap; never write signing secrets to `GITHUB_ENV`.
- **Manual Android refs**: a main-branch release run may use signing secrets only when the checked-out commit is in `origin/main` history. Reject a non-main ref selected from a main-branch dispatch; feature-branch dispatches remain unsigned.
- **Production Vercel authority**: `vercel-deploy.yml` production deploy and `configure-is-a-dev-domain.yml` domain mutation jobs run only from `refs/heads/main`. Their validation/dispatch inputs must not grant production secrets to feature-branch runs.
- **Verification claims**: `--verify` verifies the CLI candidate, not the final deployed artifact. Vendor benchmark numbers and runtime-equivalence claims are not KANTA-verified.
- **iOS**: BLA is not integrated into iOS/IPA builds.
- **Repository controls**: do not claim branch protection, CODEOWNERS, CodeQL, Dependabot or secret scanning are enabled without current evidence. As of 2026-11-09, GitHub reports `main` as unprotected and the repository tree contains no CODEOWNERS file or CodeQL workflow; other security settings require a settings-level check.

Documentation sync: any change to BLA invocation, output integration, or release-secret scope must update `README.md`, `AGENTS.md`, `docs/ARCHITECTURE.md`, and `docs/TESTING.md` in the same commit.
During an active engineering session, completion of one task transitions to the highest-priority unblocked task.

## CI fix (2026-11-12)

Fixed trusted_main check in Android validation workflow by updating tracking branch before ancestor check.

## Android CI remote-main trust check

The ancestor check fetches `refs/heads/main` explicitly into `refs/remotes/origin/main` and checks the selected commit against that remote-tracking ref. It does not force-update a checked-out local branch. Non-main history remains ineligible for release signing; existing release and runtime gates remain blocking.

## Android Home queue and stage hint invariants

Home and the on-stage Up next strip project `SessionController.queue.snapshot()`; they
never own or mutate a second queue. Playback consumes its reservation before assigning
`current`, so do not filter the queue by current song identity: intentional repeats are
valid upcoming reservations. Ordinary session publications must preserve the Home search
view and typed entry. RES reserves only an exact, unique numeric code through the
controller, fenced against stale edits/navigation/foreground/library state; ambiguous
codes and titles require Search selection. DEL remains one-character deletion.
Native marquee must stop with host visibility and detach, remain noninteractive, and
reserve measured lyric space rather than covering lyrics. See
[Android layout validation](docs/ANDROID_HOME_LAYOUT.md) for hosted evidence and remaining device gates.

## Local Android build host: ARM64 AAPT2 override

On the Minis ARM64 Alpine PRoot host, Gradle's pinned Maven AAPT2 is x86-64. AGP
will fork it for resource transforms, but its daemon handshake fails under this host's
QEMU emulation. Use the pinned ARM64 AAPT2 wrapper already installed at
`/opt/kanta-local/aapt2`; persist `android.aapt2FromMavenOverride=/opt/kanta-local/aapt2`
in ignored `apps/android/local.properties` alongside `sdk.dir`. The wrapper forwards to
the checksum-pinned AArch64 AAPT2 installed by `/var/minis/skills/android-dev/scripts/bootstrap-android.sh`.
For fresh hosts, run the bootstrap and `doctor.sh`, verify `/opt/kanta-local/aapt2 version`,
then set the override in local.properties. This affects only local builds; do not add
machine-specific SDK paths to Git or change hosted CI tool selection. A Gradle
`-Pandroid.aapt2FromMavenOverride=/opt/kanta-local/aapt2` command-line property is a
fallback, but local.properties prevents forgetting the override on every build.

## Android lint hardening — validated and published

PR #204 merged as `802b4a37`. Exact-head PR and post-merge Android validation
passed zero-warning debug/release lint, package alignment, core and emulator
gates. The owner-signed preview passed signer continuity and immutable asset
publication; the matching website deployment succeeded. The lint allowance
remains empty; only narrowly documented design exceptions are annotated.
See [the complete lint evidence and device limits](docs/ANDROID_LINT_HARDENING.md).

**Publisher tag-race fix (2026-11-18):** `platform-download-publishing.yml` now passes
`--target ${SOURCE_SHA}` to `gh release create`. Without it, the tag defaults to the
runner's checkout head, which can be a descendant of the claimed source SHA when main
advances between build and publish — making the tag object disagree with its
`-preview-<sha>` suffix and tripping the release-notes guard.

## 2026-12-02 — Local CI-prevention harness + active-folder fallback fix + Node 24 actions

The 2026-12-02 red run (46771454704) exposed a real design conflict my change had broken: deleting an **active** album must restore the **Default Library** (`MusicSourceChecks` pins this on the emulator); the stage-UX-arc fallback instead let the first remaining folder take over. Fixed in `LibraryRepository.deleteSource`:
- The established restore-Default behavior is preserved when the Default Library still exists.
- Only when the owner has removed the Default Library does the next remaining album take over (or the catalog stays empty).
- The 64 MiB metadata cap (owner patch) is now applied on the **load** side too, so a saved 16–64 MiB library is not rejected on restart.

To stop this class of failure reaching CI: the emulator `MusicSourceChecks` lifecycle scenario is now ported to the host-side `coreRegression` JVM task (`MusicSourceLifecycleRegressionTests` under `src/hosttest/`, with `android.*` shims that are never packaged in the APK), so source-lifecycle regressions run in a local build before push. `run-android-runtime.py` gains a `KANTA_RUNTIME_TARGET=device` mode to run the identical acceptance walk on a connected phone. GitHub Actions pinned to Node 20 majors were updated (checkout v4, setup-java v5, setup-node v4, upload-artifact v4).

## 2026-12-05 — GeckoView baseline and ABI-aware updater v2

The public Android build moved to the GeckoView 153 baseline. The owner-signed release build now runs `:app:assembleRelease -PkantaAbiSplits=true`, producing standalone `app-arm64-v8a-release.apk` and `app-armeabi-v7a-release.apk` (x86_64 was dropped from the release in 2026-12-09, and android-validation no longer runs the x86_64 emulator runtime walk — the owner device-tests via `tools/run-android-runtime.py` in `KANTA_RUNTIME_TARGET=device` mode); debug stays universal. `platform-download-publishing.yml` verifies both splits (`tools/verify-ota-publication.py`), uploads them as immutable release assets under `v<version>-preview-<sha8>` and publishes a `formatVersion` 2 update feed whose root `android` field is the 1..2 artifact list. The app selects one artifact locally from `Build.SUPPORTED_ABIS` (no cross-ABI fallback, no device data sent); the APK hard cap is 400 MiB. The first v2 publication migrates the legacy v1 feed in place (monotonic versionCode + signer continuity still enforced). The durable release assets are created in the public distribution-only repository `usermalik20-del/Kanta-release-packages` (owner-provided `KANTA_RELEASE_PACKAGES_TOKEN` secret, no `--target` because that repository holds no source history, retention pruned to one previous and one latest build) — not in this repository — so the source repository's visibility never gates app updates or website downloads; the app's `UpdatePolicy` allowlist, `tools/prepare-update-feed.py` and the publisher's Android URL construction all point at the release-packages repository, while Actions-run provenance stays here; the workflow also carries a manual-only `bootstrap-release-seed` job that re-seeds the release repository from a verified packaging run (digest-checked against that run's own `apk-metadata.json`) for repository migrations and recovery. Owner docs: `apps/android/README.md`, `docs/ARCHITECTURE.md`, `docs/TESTING.md`, `docs/RECONSTRUCTION.md`, `docs/VERIFIED_DOWNLOAD_PUBLICATION.md`.

The ABI publisher is retry-safe: if a first attempt creates the source-SHA release tag and uploads some or all immutable APK assets before a later contract fails, a retry must skip `gh release create` for the existing tag and verify each asset digest instead. Never replace an existing asset with different bytes.
