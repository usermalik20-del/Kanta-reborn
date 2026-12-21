#!/usr/bin/env python3
"""Merge one verified platform release without changing the other platform."""
from __future__ import annotations
import json
import os
from datetime import datetime, timezone
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
REPO = os.environ.get("GITHUB_REPOSITORY", "usermalik20-del/Kanta-reborn")
# Durable Android release assets live in the public distribution-only
# release-packages repository. Actions-run provenance (runs, artifacts) stays
# in the source repository REPO; only asset and release URLs move.
RELEASE_REPO = os.environ.get("KANTA_RELEASE_REPO", REPO)

def positive(name):
    value = os.environ.get(name, "")
    if not re.fullmatch(r"[1-9][0-9]*", value):
        raise ValueError(name + " must be a positive integer")
    return int(value)

def is_ancestor(older: str, newer: str) -> bool:
    """Return whether older is an ancestor of newer in the checked-out history."""
    result = subprocess.run(
        ["git", "merge-base", "--is-ancestor", older, newer],
        cwd=ROOT,
        capture_output=True,
        text=True,
        check=False,
    )
    if result.returncode == 0:
        return True
    if result.returncode == 1:
        return False
    detail = result.stderr.strip() or "git merge-base could not resolve both revisions"
    raise ValueError("Unable to verify platform publication ancestry: " + detail)

def require_forward_source(platform: str, candidate: str, candidate_run: int, manifest: dict) -> None:
    """Reject delayed older source commits, retries and unrelated histories."""
    platform_entries = manifest.get("platforms", {})
    if not isinstance(platform_entries, dict):
        raise ValueError("Invalid published platform provenance map")
    current_entry = platform_entries.get(platform)
    if current_entry is None:
        current_entry = manifest.get(platform)
    if current_entry is None:
        return
    if not isinstance(current_entry, dict):
        raise ValueError("Invalid currently published platform entry")
    current = current_entry.get("source")
    if not isinstance(current, str) or not re.fullmatch(r"[0-9a-f]{40}", current):
        raise ValueError("Invalid currently published source SHA")
    if current == candidate:
        current_run = current_entry.get("run")
        if current_run is None:
            legacy_entry = manifest.get(platform)
            if isinstance(legacy_entry, dict):
                current_run = legacy_entry.get("run")
        if current_run is not None:
            if isinstance(current_run, bool) or not isinstance(current_run, int) or current_run < 1:
                raise ValueError("Invalid currently published source run ID")
            if candidate_run < current_run:
                raise ValueError(
                    f"Refusing older {platform} source run {candidate_run}; "
                    f"run {current_run} is already published for this source"
                )
        return
    if is_ancestor(candidate, current):
        raise ValueError(
            f"Refusing stale {platform} publication for {candidate[:12]}; "
            f"the published source {current[:12]} is newer"
        )
    if not is_ancestor(current, candidate):
        raise ValueError(
            f"Refusing {platform} publication from unrelated source history "
            f"({current[:12]} -> {candidate[:12]})"
        )

def publish():
    platform = os.environ.get("PLATFORM", "")
    if platform not in ("android", "ios"):
        raise ValueError("PLATFORM must be android or ios")
    info = json.loads((ROOT / "verified-downloads" / platform / "build-info.json").read_text())
    source = info.get("source", "")
    if not re.fullmatch(r"[0-9a-f]{40}", source) or info.get("platform") != platform:
        raise ValueError("Invalid platform package provenance")
    if platform == "ios" and (info.get("signed") is not False or not info.get("walkthroughRun")):
        raise ValueError("iOS publication requires an unsigned IPA and same-SHA simulator walkthrough")
    if platform == "android" and info.get("signed") != "release":
        raise ValueError("Android publication requires the owner-signed release APK")
    source_run = info.get("run")
    if isinstance(source_run, bool) or not isinstance(source_run, int) or source_run < 1:
        raise ValueError("Invalid source workflow run ID")
    run_id = positive("GITHUB_RUN_ID")
    package_id = positive("PACKAGE_ARTIFACT_ID")
    digest = os.environ.get("PACKAGE_ARTIFACT_SHA256", "").removeprefix("sha256:")
    if not re.fullmatch(r"[0-9a-f]{64}", digest):
        raise ValueError("PACKAGE_ARTIFACT_SHA256 must be a SHA-256 digest")
    created = datetime.fromisoformat(os.environ["PACKAGE_CREATED_AT"].replace("Z", "+00:00"))
    expires = datetime.fromisoformat(os.environ["PACKAGE_EXPIRES_AT"].replace("Z", "+00:00"))
    now = datetime.now(timezone.utc)
    if created.tzinfo is None or expires.tzinfo is None or created > now or expires <= now:
        raise ValueError("Package artifact is outside its valid retention window")
    days = round((expires-created).total_seconds()/86400)
    if not 1 <= days <= 30:
        raise ValueError("Package artifact retention must be 1-30 days")
    
    # Android uploads a durable Release asset in the workflow above. The iOS
    # publisher currently retains its verified IPA as a GitHub Actions artifact;
    # do not point the public page at a Release asset that was never uploaded.
    release_url = None
    if platform == "android":
        import json as _json
        apk_meta_path = ROOT / "verified-downloads" / "android" / "apk-metadata.json"
        entries = info.get("artifacts")
        if not isinstance(entries, list) or len(entries) != 2 or {x.get("abi") for x in entries if isinstance(x, dict)} != {"arm64-v8a", "armeabi-v7a"}:
            raise ValueError("Android publication requires verified arm64-v8a and armeabi-v7a artifacts")
        if apk_meta_path.exists():
            apk_meta = _json.loads(apk_meta_path.read_text())
            if isinstance(apk_meta.get("artifacts"), list):
                version = apk_meta["artifacts"][0].get("versionName", "").split("-")[0]
            else:
                version = apk_meta.get("versionName", "").split("-")[0]
            version = version if version else "unknown"
        else:
            raise ValueError("Android publication requires verified APK metadata")
        tag = f"v{version}-preview-{source[:8]}"
        selected = next((x for x in entries if x.get("abi") == "arm64-v8a"), None)
        if not selected:
            raise ValueError("Android publication requires a verified arm64-v8a APK")
        asset_name = selected["file"]
        url = f"https://github.com/{RELEASE_REPO}/releases/download/{tag}/{asset_name}"
        release_url = f"https://github.com/{RELEASE_REPO}/releases/tag/{tag}"
        sign_in_required = False
    else:
        url = f"https://github.com/{REPO}/actions/runs/{run_id}/artifacts/{package_id}"
        sign_in_required = True
    
    path = ROOT / "apps/web/downloads.json"
    manifest = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    require_forward_source(platform, source, source_run, manifest)
    # Older manifests stored one shared packagingRun. Recover each peer platform's
    # actual run from its immutable artifact URL before advancing the shared pointer.
    # This keeps Android and iOS provenance independent across later publications.
    for peer in ("android", "ios"):
        peer_entry = manifest.get(peer)
        if peer != platform and isinstance(peer_entry, dict) and "packagingRun" not in peer_entry:
            peer_url = peer_entry.get("downloadUrl", "")
            match = re.fullmatch(
                r"https://github\.com/" + re.escape(REPO)
                + r"/actions/runs/([1-9][0-9]*)/artifacts/[1-9][0-9]*",
                peer_url,
            )
            if not match:
                raise ValueError(
                    f"Cannot recover the existing {peer} packaging run from its artifact URL"
                )
            peer_entry["packagingRun"] = int(match.group(1))
    manifest.setdefault("repository", REPO)
    manifest["verifiedAt"] = now.date().isoformat()
    # Access requirements belong to each platform entry; the shared manifest
    # can legitimately contain a public release and a legacy Actions artifact.
    manifest.pop("signInRequired", None)
    manifest.setdefault("platforms", {})
    entry = {"source": source, "run": source_run, "artifact": int(info["artifact"]),
             "packagingRun": run_id, "packagingArtifact": package_id, "downloadUrl": url,
             "retentionDays": days, "signInRequired": sign_in_required,
             "artifactName": "KANTA-" + ("Android-preview-download" if platform == "android" else "iOS-personal-unsigned-download"),
             "signed": info["signed"], "sha256": digest,
         **({"apkSha256": selected["sha256"], "apkBytes": selected["bytes"],
             "abis": sorted(entries, key=lambda x: x["abi"])} if platform == "android" else {"ipaSha256": info["sha256"], "bytes": info["bytes"]})}
    if release_url is not None:
        entry["releaseUrl"] = release_url
    if platform == "ios":
        entry.update({"personalSigningRequired": True, "icloudAvailable": False,
                      "walkthroughRun": int(info["walkthroughRun"])})
    manifest["platforms"][platform] = entry
    # Keep the historical top-level keys readable for existing consumers.
    manifest[platform] = entry
    # Platform releases are independent: never rewrite the peer platform's
    # source revision or provenance when publishing only this platform.
    manifest["source"] = source
    manifest["packagingRun"] = run_id
    manifest["packagingRunUrl"] = f"https://github.com/{REPO}/actions/runs/{run_id}"
    manifest["retentionDays"] = days
    path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    page_path = ROOT / ("apps/web/android.html" if platform == "android" else "apps/web/ios-download.html")
    page = page_path.read_text(encoding="utf-8")
    access_note = (
        "Verified CI release · Public download · No sign-in required"
        if platform == "android"
        else "Verified CI artifact · GitHub sign-in required"
    )
    if platform == "android":
        split_rows = "".join(
            f'<li><a href="https://github.com/{RELEASE_REPO}/releases/download/{tag}/{entry["file"]}">'
            f'{entry["abi"]} APK</a></li>'
            for entry in entries)
        android_note = (
            '<p>Owner-signed Android release; not a Google Play release. '
            'Choose the APK for one supported device ABI; SHA256.txt covers every artifact.</p>'
            f'<ul class="download-options">{split_rows}</ul>'
            f'<p>Artifact ZIP SHA-256: <code>{digest}</code>. arm64-v8a APK SHA-256: <code>{selected["sha256"]}</code>.</p>')
    else:
        android_note = (
            '<p><strong>Separate trusted personal signing is required before installation.</strong> '
            'This is not a Safari installer, App Store app or TestFlight invitation. iCloud Save is unavailable.</p>'
            f'<p>Both iPhone and iPad simulator walkthroughs passed on this exact source in '
            f'<a href="https://github.com/{REPO}/actions/runs/{int(info["walkthroughRun"])}">'
            f'run #{info["walkthroughRun"]}</a>. Simulator results do not establish physical-device acceptance.</p>'
            f'<p>Artifact ZIP SHA-256: <code>{digest}</code>. IPA SHA-256: <code>{info["sha256"]}</code>.</p>')
    section = (f'<section class="section" id="download"><h2>{"Android release download" if platform == "android" else "Unsigned iPhone / iPad package"}</h2>'
      f'<p><a class="button primary" href="{url}">Download {"verified Android bundle" if platform == "android" else "unsigned iOS bundle"} \u2197</a></p>'
      f'<p class="release-note">{access_note}.</p>'
      f'<p>Source <code>{source[:8]}</code> \u00b7 Validated build run <a href="https://github.com/{REPO}/actions/runs/{source_run}">#{source_run}</a>.</p>'
      + android_note + '</section>')
    import re as regex
    # Match the download section regardless of extra class tokens (e.g. the
    # website redesign's "reveal") and preserve those tokens on rewrite so the
    # generated section keeps the current page's styling hooks.
    def _replace_download_section(match):
        extra_classes = match.group(1)
        return section.replace('class="section"', 'class="section%s"' % extra_classes, 1)
    pattern = re.compile(r'<section class="section([^"]*)" id="download">.*?</section>', regex.S)
    updated, count = pattern.subn(_replace_download_section, page, count=1)
    if count != 1:
        raise ValueError("Expected exactly one download section in " + str(page_path))
    page_path.write_text(updated, encoding="utf-8")
    return manifest
if __name__ == "__main__":
    try:
        result = publish()
        print("Published " + os.environ["PLATFORM"] + " artifact for " + result["source"])
    except (ValueError, KeyError, OSError, json.JSONDecodeError) as exc:
        print("platform publication refused: " + str(exc), file=sys.stderr)
        raise SystemExit(1)
