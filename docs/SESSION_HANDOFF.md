# Session Handoff

Updated: 2026-12-06 09:20 PH (UTC+08:00)
Source revision: 5c60a75
Branch: main

## Current objective

The root README and the public website were drifted from the plain-language rule:
the README had two weeks of dated engineering changelogs prepended to it (853
lines), and the website's public pages still described the product before the
December features (duet lyrics, stage browser, vocal countdown) shipped. This
session restored the README to a short user introduction and aligned the
website copy with the current preview, then pushed and verified CI.

## Completed work

- **Root README restored** (`README.md`) to a ~89-line plain-language user
  introduction per `docs/USER_FACING_LANGUAGE.md`: Try KANTA, What you can do,
  Before you install, Privacy, For contributors. All removed engineering
  changelogs were verified to already exist in `docs/ARCHITECTURE.md`,
  `docs/TESTING.md`, `docs/RECONSTRUCTION.md` and `apps/android/README.md`
  (spot-checked PiP, visual editors, theme presets, search-dock, mobile-first,
  landscape/camera, Tonight's Show, stage UX arc, aurora, SoundFont bank,
  countdown stickers, duet, stage browser — all present).
- **Website copy updated** (`apps/web/index.html`, `features.html`,
  `android.html`, `guide.html`): added Duet lyrics and the Stage browser to the
  homepage setlist (now 14 rows, "The whole set"), added a Duet-lyrics matrix
  row plus Stage browser and clarified "YouTube streaming or ad filtering"
  matrix rows, added a Stage browser feature card and duet notes on the Android
  download page, and added duet + stage browser guidance to the guide. The
  stage browser is consistently described as a light built-in filter, not a
  promise of ad-free YouTube; KANTA still does not stream YouTube itself.
- **Owner docs updated** for doc-sync: `apps/web/README.md`,
  `docs/ARCHITECTURE.md`, `docs/TESTING.md`, `docs/RECONSTRUCTION.md` each got
  a short realignment entry.
- **Committed and pushed**: single commit `5c60a75`.

## Active decisions and invariants

- The stage browser is a light ad filter, never advertised as ad-free YouTube.
- The homepage setlist is 14 items ("The whole set. No fillers.").
- The root README stays a user introduction; engineering detail lives in the
  maintained owner docs, not the front page.
- Duet lyrics are Android-only in this build; iOS "Not in this build".

## Working-tree and revision state

- Branch: `main`.
- Source revision: `5c60a75` (HEAD, `origin/main`).
- Working tree is **clean**.

## Files changed

Committed in `5c60a75`:

- `README.md`
- `apps/web/README.md`
- `apps/web/android.html`
- `apps/web/features.html`
- `apps/web/guide.html`
- `apps/web/index.html`
- `docs/ARCHITECTURE.md`
- `docs/RECONSTRUCTION.md`
- `docs/TESTING.md`

## Validation evidence

- `python3 tools/verify-website.py` → PASS.
- `python3 -m pytest tools/tests/test_website_security_contract.py
  tools/tests/test_vercel_deploy_workflow.py -q` → 26 passed.
- `python3 tools/check-product-branding.py` → 4 checks passed.
- `python3 tools/check-documentation-sync.py HEAD^ HEAD` → PASS (all five
  required owner docs updated).
- `python3 -m pytest tools/tests/ -q` → 489 passed.
- `python3 -m pytest tools/tests/test_documentation_sync.py
  tools/tests/test_preflight.py -q` → 23 passed.
- GitHub Actions: website validation `47592098704` success; Vercel deploy
  `47592098730` success. No Android build triggered (docs/website-only diff).

## Blockers and unverified areas

- The website is deployed to Vercel; visual rendering of the new copy was not
  manually reviewed on a device (relies on the passed website-validation gate).
- The `apps/web` diagnostics Node test needs `npm ci` (not run locally);
  it is unrelated to this change and passes in CI.
- Duet/stage-browser wording reflects the shipped Android preview (1024);
  a future build could change those behaviors and the copy would need a re-check.

## Exact next action

None required. Owner should review the deployed site and the new root README
for wording, and the Vercel deploy result confirms the site is live.
