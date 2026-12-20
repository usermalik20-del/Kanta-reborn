#!/usr/bin/env python3
"""Generate the OTA update feed from the most recently published Android build.

The feed is the single source of truth the Android app's self-updater polls at
https://kanta-public.vercel.app/updates.json. It is produced only after a
verified Android build exists, and every value in it is taken from evidence
already in the repository or in the publishing job:

  * apps/web/downloads.json                -- which source SHA is published
  * verified-downloads/android/build-info.json -- APK file, SHA-256 and size
  * verified-downloads/android/apk-metadata.json -- versionCode / versionName /
    minSdk / signerSha256, read from the exact APK rather than from Gradle source

The durable apkUrl is a GitHub release-asset URL under the repo's existing
naming scheme (v<version>-preview-<sha8>), never an Actions artifact URL:
artifacts require sign-in and expire, so a feed pointing at one could never
update a device.

Output shape mirrors the framework-free UpdateManifest contract in
apps/android/app/src/main/java/ph/kanta/reborn/core/update/; the URL rules
duplicate UpdatePolicy.isAcceptedApkUrl so the tool cannot generate a feed the
app would refuse.
"""
from __future__ import annotations

import json
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# Durable release assets live in the public distribution-only release-packages
# repository; the source repository's visibility never gates device updates.
REPOSITORY = "usermalik20-del/Kanta-release-packages"
RELEASES = "https://github.com/" + REPOSITORY + "/releases/download/"
CHANNEL = "stable-reconstruction"
FORMAT = "kanta-update-feed"
FORMAT_VERSION = 2
SUPPORTED_ABIS = ("arm64-v8a", "armeabi-v7a")
MAX_APK_BYTES = 400 * 1024 * 1024
ANDROID_MIN_SDK = 26
HEX40 = re.compile(r"[0-9a-f]{40}")
HEX64 = re.compile(r"[0-9a-f]{64}")


class FeedError(ValueError):
    """Refusal to emit an update feed (never silent, never partial)."""


def load_json(path: Path) -> dict:
    if not path.is_file():
        raise FeedError("missing " + str(path))
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, UnicodeDecodeError) as failure:
        raise FeedError("unreadable JSON " + str(path) + ": " + str(failure))
    if not isinstance(value, dict):
        raise FeedError("not a JSON object: " + str(path))
    return value


def published_android_source(downloads: dict) -> str:
    """Full lowercase SHA of the currently published Android build."""
    platforms = downloads.get("platforms")
    candidate = None
    if isinstance(platforms, dict) and isinstance(platforms.get("android"), dict):
        candidate = platforms["android"].get("source")
    if not isinstance(candidate, str) or not HEX40.fullmatch(candidate):
        legacy = downloads.get("android")
        if isinstance(legacy, dict) and isinstance(legacy.get("source"), str):
            candidate = legacy["source"]
    if not isinstance(candidate, str) or not HEX40.fullmatch(candidate):
        raise FeedError("downloads.json has no published android source SHA")
    return candidate


def build_identity(source_sha: str, root: Path = ROOT, abi: str | None = None) -> dict:
    """Read identity extracted from the exact APK, never Gradle source."""
    metadata = load_json(root / "verified-downloads/android/apk-metadata.json")
    if abi is not None:
        entries = metadata.get("artifacts")
        if not isinstance(entries, list):
            raise FeedError("verified APK metadata requires ABI artifacts")
        matches = [entry for entry in entries if isinstance(entry, dict) and entry.get("abi") == abi]
        if len(matches) != 1:
            raise FeedError("missing or duplicate verified metadata for ABI " + abi)
        metadata = matches[0]
    if metadata.get("source") != source_sha:
        raise FeedError("APK metadata source does not match published source")
    required = ("versionCode", "versionName", "minSdk", "signerSha256")
    if any(key not in metadata for key in required):
        raise FeedError("verified APK metadata is incomplete")
    if (isinstance(metadata["versionCode"], bool) or not isinstance(metadata["versionCode"], int)
            or metadata["versionCode"] < 1 or metadata["versionCode"] > 2100000000):
        raise FeedError("verified APK versionCode is outside the bounded range")
    if not isinstance(metadata["versionName"], str) or not re.fullmatch(r"[A-Za-z0-9.+-]{1,64}", metadata["versionName"]):
        raise FeedError("verified APK versionName is outside the allowed shape")
    if (isinstance(metadata["minSdk"], bool) or not isinstance(metadata["minSdk"], int)
            or metadata["minSdk"] < ANDROID_MIN_SDK):
        raise FeedError("verified APK minSdk is below the supported minimum")
    if not isinstance(metadata["signerSha256"], str) or not HEX64.fullmatch(metadata["signerSha256"]):
        raise FeedError("verified APK signer certificate is missing")
    return {key: metadata[key] for key in required}

def release_tag(source_sha: str, version_name: str) -> str:
    return "v" + version_name.split("-")[0] + "-preview-" + source_sha[:8]


def release_apk_url(source_sha: str, version_name: str, file_name: str) -> str:
    """Canonical durable URL; mirrors UpdatePolicy.isAcceptedApkUrl's allowlist."""
    return RELEASES + release_tag(source_sha, version_name) + "/" + file_name


def is_accepted_apk_url(url: str) -> bool:
    """Mirror of UpdatePolicy.isAcceptedApkUrl: canonical or CDN redirect URLs."""
    lower = url.lower()
    if not lower.startswith("https://"):
        return False
    # Hosts are case-insensitive, but the GitHub path is case-sensitive: keep
    # the path in its original case so only the exact repository spelling is
    # accepted under github.com.
    rest = url[len("https://"):]
    lower_rest = lower[len("https://"):]
    host, _, path = rest.partition("/")
    host = host.lower()
    path = "/" + path
    if host == "github.com":
        prefix = "/" + REPOSITORY + "/releases/download/"
        if not path.startswith(prefix):
            return False
        suffix = path[len(prefix):]
        segments = suffix.split("/")
        if len(segments) != 2 or not all(segments):
            return False
        return "@" not in url and "?" not in url and "#" not in url
    if host in ("release-assets.githubusercontent.com", "objects.githubusercontent.com"):
        return "@" not in url and path.startswith("/")
    return False


def render_feed(downloads: dict, build_info: dict, source_sha: str,
                now: datetime, root: Path | None = None) -> dict:
    if root is None:
        root = ROOT
    if build_info.get("platform") != "android":
        raise FeedError("build-info.json is not an android build")
    if (not isinstance(source_sha, str) or not HEX40.fullmatch(source_sha)
            or build_info.get("source") != source_sha):
        raise FeedError("build-info source does not match published source")
    entries = build_info.get("artifacts")
    if not isinstance(entries, list) or not 1 <= len(entries) <= len(SUPPORTED_ABIS):
        raise FeedError("build-info.json requires 1..3 ABI artifacts")
    artifacts = []
    seen = set()
    for entry in entries:
        if not isinstance(entry, dict):
            raise FeedError("build-info artifact must be an object")
        abi = entry.get("abi")
        if not isinstance(abi, str) or abi not in SUPPORTED_ABIS or abi in seen:
            raise FeedError("unsupported or duplicate ABI")
        seen.add(abi)
        if entry.get("source") != source_sha:
            raise FeedError("artifact source does not match published source")
        file_name = entry.get("file")
        if not isinstance(file_name, str) or not re.fullmatch(r"[A-Za-z0-9._+-]+\.apk", file_name):
            raise FeedError("artifact has no safe APK file name")
        apk_sha256 = entry.get("sha256")
        if not isinstance(apk_sha256, str) or not HEX64.fullmatch(apk_sha256):
            raise FeedError("artifact has no lowercase 64-hex apk SHA-256")
        apk_bytes = entry.get("bytes")
        if type(apk_bytes) is not int or not 1 <= apk_bytes <= MAX_APK_BYTES:
            raise FeedError("artifact apk bytes out of range")
        identity = build_identity(source_sha, root, abi)
        if artifacts and (identity["versionCode"], identity["versionName"]) != (
                artifacts[0]["versionCode"], artifacts[0]["versionName"]):
            raise FeedError("ABI artifacts must share the same release version")
        apk_url = release_apk_url(source_sha, identity["versionName"], file_name)
        if not is_accepted_apk_url(apk_url):
            raise FeedError("derived apkUrl fails the app URL policy")
        artifacts.append({
            "abi": abi, "versionCode": identity["versionCode"],
            "versionName": identity["versionName"], "minSdk": identity["minSdk"],
            "apkUrl": apk_url, "apkBytes": apk_bytes, "apkSha256": apk_sha256,
            "signingCertSha256": identity["signerSha256"],
            "notes": "KANTA built from " + source_sha[:8], "mandatory": False,
        })
    previous_artifacts = []
    previous_path = root / "apps/web/updates.json"
    if previous_path.is_file():
        previous = load_json(previous_path)
        previous_android = previous.get("android")
        previous_is_v1 = previous.get("formatVersion") == 1 and isinstance(previous_android, dict) and isinstance(previous_android.get("versionCode"), int)
        if previous.get("formatVersion") != FORMAT_VERSION and not previous_is_v1:
            raise FeedError("existing update feed is neither v1-legacy nor v2; refusing to publish")
        if previous_is_v1:
            # One-time new-baseline migration (owner-approved 2026-12-05): the next
            # GeckoView build starts the v2 updater line, so legacy v1 clients are
            # intentionally not required to understand the feed. The migration is
            # still bounded: the baseline version must strictly exceed the last v1
            # versionCode and the signer gate in verify-ota-publication.py enforces
            # owner-key continuity against the pinned v1 APK.
            old_code = previous_android["versionCode"]
            if type(old_code) is not int or artifacts[0]["versionCode"] <= old_code:
                raise FeedError("baseline v2 versionCode must increase strictly over the last v1 versionCode")
        else:
            if not isinstance(previous_android, list) or not previous_android:
                raise FeedError("existing v2 update feed has no artifacts")
            old_codes = [entry.get("versionCode") for entry in previous_android if isinstance(entry, dict)]
            if len(old_codes) != len(previous_android) or any(type(code) is not int for code in old_codes):
                raise FeedError("existing update feed has invalid version codes")
            old_code = max(old_codes)
            if artifacts[0]["versionCode"] <= old_code:
                raise FeedError("versionCode must increase strictly over the published feed")
            old_source = previous.get("sourceCommit")
            if not isinstance(old_source, str) or not HEX40.fullmatch(old_source):
                raise FeedError("existing feed has no valid sourceCommit")
            try:
                ancestry = subprocess.run(["git", "merge-base", "--is-ancestor", old_source, source_sha], cwd=root, check=False)
            except OSError as failure:
                raise FeedError("cannot verify update source ancestry") from failure
            if ancestry.returncode != 0:
                raise FeedError("update source is not a descendant of the published source")
            # Rollback support: carry the previously published v2 android artifacts as
            # the previousAndroid set (the app re-installs it, gated by the same SHA-256
            # + signer checks as a forward update). A v1 baseline has no v2 prior.
            previous_artifacts = [entry for entry in previous_android
                                  if isinstance(entry, dict) and entry.get("versionCode") is not None]
            if previous_artifacts and artifacts[0]["versionCode"] <= max(
                    entry["versionCode"] for entry in previous_artifacts):
                raise FeedError("previousAndroid must be strictly older than the new feed")
    feed = {
        "format": FORMAT,
        "formatVersion": FORMAT_VERSION,
        "channel": CHANNEL,
        "publishedAt": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "sourceCommit": source_sha,
        "android": artifacts,
    }
    if previous_artifacts:
        feed["previousAndroid"] = previous_artifacts
    return feed


def main() -> None:
    downloads = load_json(ROOT / "apps/web/downloads.json")
    build_info = load_json(ROOT / "verified-downloads/android/build-info.json")
    source_sha = published_android_source(downloads)
    feed = render_feed(downloads, build_info, source_sha, datetime.now(timezone.utc))
    output = ROOT / "apps/web/updates.json"
    rendered = json.dumps(feed, indent=2, sort_keys=False) + "\n"
    temporary = output.with_suffix(".json.tmp")
    temporary.write_text(rendered, encoding="utf-8")
    temporary.replace(output)
    print("wrote " + str(output.relative_to(ROOT)) + " for " + source_sha[:12])


if __name__ == "__main__":
    try:
        main()
    except (FeedError, OSError, subprocess.SubprocessError) as failure:
        print("update feed refused: " + str(failure), file=sys.stderr)
        raise SystemExit(1)