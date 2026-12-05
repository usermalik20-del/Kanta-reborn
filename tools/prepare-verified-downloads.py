#!/usr/bin/env python3
"""Package exact-SHA artifacts only after all release acceptance gates pass."""
from __future__ import annotations

import hashlib
import io
import json
import os
from pathlib import Path
import plistlib
import re
import sys
import tempfile
import time
import urllib.error
import urllib.request
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
from android_release_artifacts import ABIS, release_name, native_abi, package_entries, MAX_APK_BYTES

REPO = os.environ.get("GITHUB_REPOSITORY", "usermalik20-del/Kanta-reborn")
# Bounded aggregate cap for the Android reconstruction artifact. It now carries the
# universal debug runtime APK plus the three owner-signed Gecko ABI release APKs
# (each independently bounded to MAX_APK_BYTES by the updater contract) plus the
# instrumentation APK and lint/log reports. 2 GiB is a deliberate ceiling, not
# "unbounded"; per-APK bounds and digest checks still apply to every member.
LIMIT = 2 * 1024 * 1024 * 1024
SOURCE_WAIT_SECONDS = 2700
# Peer release gates share this exact SHA; poll conservatively to limit API traffic.
POLL_INTERVAL_SECONDS = 15

REQUIRED_RUNS = {
    "android_validation": "KANTA Android validation",
    "ios_unsigned": "KANTA iOS unsigned artifacts",
    "walkthrough": "KANTA iOS visual walkthrough",
}
ARTIFACT_NAMES = {
    "android": "android-reconstruction-checks",
    "ios": "KANTA-personal-unsigned",
}


class SafeRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, fp, code, message, headers, newurl):
        redirected = super().redirect_request(request, fp, code, message, headers, newurl)
        if redirected is not None:
            redirected.remove_header("Authorization")
        return redirected


def api(path: str, *, binary=False):
    request = urllib.request.Request(
        "https://api.github.com/repos/" + REPO + "/" + path,
        headers={
            "Authorization": "Bearer " + os.environ["GITHUB_TOKEN"],
            "Accept": "application/vnd.github+json",
            "User-Agent": "KANTA-verified-downloads",
        },
    )
    try:
        with urllib.request.build_opener(SafeRedirect()).open(request, timeout=90) as response:
            data = response.read(LIMIT + 1)
    except urllib.error.HTTPError as exc:
        if exc.code == 404:
            raise ValueError(
                "GitHub resource not found for " + path
                + "; verify that the source run succeeded and its artifact has not expired"
            ) from exc
        raise
    if len(data) > LIMIT:
        raise ValueError("Artifact response exceeded bound")
    return data if binary else json.loads(data)


def runs_for_source(source_sha: str, workflow_name: str) -> list[dict]:
    payload = api("actions/runs?head_sha=" + source_sha + "&per_page=100")
    runs = [
        run for run in payload.get("workflow_runs", [])
        if run.get("name") == workflow_name
        and run.get("head_branch") == "main"
        and run.get("head_sha") == source_sha
    ]
    return sorted(
        runs,
        key=lambda run: (run.get("created_at", ""), int(run.get("id", 0))),
        reverse=True,
    )


def find_source_run(source_sha: str, workflow_name: str, *, wait_seconds=SOURCE_WAIT_SECONDS) -> dict:
    """Require the newest run for this exact main-branch SHA to have passed."""
    deadline = time.monotonic() + wait_seconds
    last_state = "no matching run is visible"
    while True:
        matches = runs_for_source(source_sha, workflow_name)
        if matches:
            latest = matches[0]
            status = latest.get("status")
            conclusion = latest.get("conclusion")
            if status == "completed":
                if conclusion != "success":
                    raise ValueError(
                        workflow_name + " did not pass for " + source_sha[:12]
                        + ": latest run " + str(latest.get("id"))
                        + " concluded " + str(conclusion)
                    )
                return latest
            last_state = (
                "latest run " + str(latest.get("id")) + " is " + str(status)
            )
        if time.monotonic() >= deadline:
            raise ValueError(
                "Timed out waiting for " + workflow_name + " on exact main SHA "
                + source_sha + ": " + last_state
            )
        time.sleep(POLL_INTERVAL_SECONDS)


def find_artifact(run: dict, artifact_name: str) -> dict:
    """Select the newest unexpired same-name artifact from the exact source run.

    GitHub Actions creates another artifact with the same name on every job
    rerun. The source SHA/run remains exact; select by artifact creation time,
    then numeric artifact ID for deterministic ties.
    """
    payload = api("actions/runs/" + str(run["id"]) + "/artifacts")
    matches = [
        artifact for artifact in payload.get("artifacts", [])
        if artifact.get("name") == artifact_name and not artifact.get("expired")
    ]
    if not matches:
        same_name = [a for a in payload.get("artifacts", []) if a.get("name") == artifact_name]
        detail = "all matching artifacts have expired" if same_name else "no matching artifact"
        raise ValueError(artifact_name + " from run " + str(run["id"]) + ": " + detail)
    def order(artifact: dict):
        created = artifact.get("created_at")
        if not isinstance(created, str) or not created:
            raise ValueError("Artifact " + str(artifact.get("id")) + " has no creation timestamp")
        try:
            artifact_id = int(artifact["id"])
        except (KeyError, TypeError, ValueError) as failure:
            raise ValueError("Artifact has invalid identity") from failure
        return created, artifact_id
    return max(matches, key=order)


def accepted(run: dict, artifact: dict, expected: dict):
    workflow_run = artifact.get("workflow_run", {})
    if (
        run.get("conclusion") != "success"
        or run.get("status") != "completed"
        or run.get("head_branch") != "main"
        or run.get("head_sha") != expected["source"]
    ):
        raise ValueError("Source run is not the successful exact main revision")
    if run.get("id") != expected["run"] or artifact.get("id") != expected["artifact"]:
        raise ValueError("Run/artifact identity mismatch")
    if (
        artifact.get("expired")
        or workflow_run.get("id") != expected["run"]
        or workflow_run.get("head_sha") != expected["source"]
        or workflow_run.get("head_branch") != "main"
    ):
        raise ValueError("Artifact expired or belongs to another source run")


def resolve_source(source_sha: str) -> tuple[dict, dict, dict]:
    if not re.fullmatch(r"[0-9a-f]{40}", source_sha):
        raise ValueError("SOURCE_SHA must be a full 40-character Git commit SHA")

    # A release bundle is not accepted until both device walkthroughs have passed
    # on this exact revision, alongside the Android validation artifact and unsigned iOS IPA.
    walkthrough = find_source_run(source_sha, REQUIRED_RUNS["walkthrough"])
    android_validation = find_source_run(source_sha, REQUIRED_RUNS["android_validation"])
    ios_run = find_source_run(source_sha, REQUIRED_RUNS["ios_unsigned"])

    android_artifact = find_artifact(android_validation, ARTIFACT_NAMES["android"])
    ios_artifact = find_artifact(ios_run, ARTIFACT_NAMES["ios"])

    android = {
        "run": android_validation["id"],
        "artifact": android_artifact["id"],
        "source": source_sha,
    }
    ios = {
        "run": ios_run["id"],
        "artifact": ios_artifact["id"],
        "source": source_sha,
    }
    accepted(android_validation, android_artifact, android)
    accepted(ios_run, ios_artifact, ios)
    return walkthrough, {"run": android_validation, "artifact": android_artifact, "expected": android}, {
        "run": ios_run, "artifact": ios_artifact, "expected": ios
    }


def one(archive, suffix):
    choices = [
        entry for entry in archive.infolist()
        if (entry.filename == suffix.lstrip("/") or entry.filename.endswith(suffix))
        and not entry.is_dir()
    ]
    if len(choices) != 1 or choices[0].file_size > LIMIT:
        raise ValueError("Missing, ambiguous or oversized artifact member: " + suffix)
    return archive.read(choices[0])


def validate_ipa(data, info, checksum, expected):
    if hashlib.sha256(data).hexdigest() != checksum.split()[0].lower():
        raise ValueError("IPA checksum differs from accepted build")
    if (
        str(info.get("run_id")) != str(expected["run"])
        or info.get("source_sha") != expected["source"]
        or info.get("platform") != "iPhoneOS"
        or info.get("signed") is not False
        or info.get("personal_signing") is not True
        or info.get("icloud_available") is not False
    ):
        raise ValueError("Unexpected IPA configuration or source identity")
    with zipfile.ZipFile(io.BytesIO(data)) as app:
        if app.testzip() is not None:
            raise ValueError("Corrupt IPA")
        names = app.namelist()
        if any(name.endswith("embedded.mobileprovision") for name in names):
            raise ValueError("Unexpected provisioning material")
        plist = plistlib.loads(app.read("Payload/KANTA.app/Info.plist"))
        if (
            plist.get("CFBundleIdentifier") != "com.gelo.karaoke"
            or "iPhoneOS" not in plist.get("CFBundleSupportedPlatforms", [])
        ):
            raise ValueError("Unexpected device app")
        if not any(name.endswith("THIRD_PARTY_AUDIO_NOTICES.txt") for name in names):
            raise ValueError("Required software notices missing")


def android_application_bytes(source: dict) -> dict[str, bytes]:
    """Extract standalone ABI APKs; never label a universal APK as a split."""
    artifact = source["artifact"]
    data = api("actions/artifacts/" + str(artifact["id"]) + "/zip", binary=True)
    digest = artifact.get("digest", "")
    if not digest.startswith("sha256:") or digest[7:] != hashlib.sha256(data).hexdigest():
        raise ValueError("Downloaded artifact digest missing or mismatched")
    result = {}
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        if sum(entry.file_size for entry in archive.infolist()) > LIMIT or archive.testzip() is not None:
            raise ValueError("Corrupt or oversized artifact archive")
        for abi in ABIS:
            application = one(archive, "/outputs/apk/release/" + release_name(abi))
            if not 1 <= len(application) <= 400 * 1024 * 1024:
                raise ValueError("APK size outside Gecko bound")
            with tempfile.TemporaryDirectory() as directory:
                temporary = Path(directory) / release_name(abi)
                temporary.write_bytes(application)
                native_abi(temporary, abi)
            result[abi] = application
    return result


def application_bytes(platform: str, source: dict) -> bytes:
    run = source["run"]
    artifact = source["artifact"]
    expected = source["expected"]
    archive_bytes = api("actions/artifacts/" + str(artifact["id"]) + "/zip", binary=True)
    digest = artifact.get("digest", "")
    if digest.startswith("sha256:") and digest[7:] != hashlib.sha256(archive_bytes).hexdigest():
        raise ValueError("Downloaded artifact digest mismatch")
    with zipfile.ZipFile(io.BytesIO(archive_bytes)) as archive:
        if sum(entry.file_size for entry in archive.infolist()) > LIMIT or archive.testzip() is not None:
            raise ValueError("Corrupt or oversized artifact archive")
        if platform == "android":
            application = one(archive, "/outputs/apk/release/app-release.apk")
            with zipfile.ZipFile(io.BytesIO(application)) as apk:
                if "AndroidManifest.xml" not in apk.namelist() or "classes.dex" not in apk.namelist():
                    raise ValueError("Not an Android application")
        else:
            application = one(archive, "/KANTA-personal-unsigned.ipa")
            info = json.loads(one(archive, "/artifact-info.json"))
            validate_ipa(
                application, info,
                one(archive, "/KANTA-personal-unsigned.sha256").decode(),
                expected,
            )
    return application


def main():
    source_sha = (os.environ.get("SOURCE_SHA") or os.environ.get("GITHUB_SHA") or "").lower()
    walkthrough, android, ios = resolve_source(source_sha)
    output = Path("verified-downloads")
    manifest = {
        "repository": REPO,
        "source_sha": source_sha,
        "packaging_run": os.environ.get("GITHUB_RUN_ID"),
        "walkthrough_run": walkthrough["id"],
        "builds": {},
    }
    for platform, source in (("android", android), ("ios", ios)):
        expected = source["expected"]
        application = application_bytes(platform, source)
        if platform == "android":
            name = "KANTA-Android-preview-" + source_sha[:8] + ".apk"
            note = "Android testing preview. The APK is byte-identical to the accepted build. The automated test APK is not included.\n"
        else:
            name = "KANTA-iOS-personal-unsigned-" + source_sha[:8] + ".ipa"
            note = "Unsigned iPhoneOS personal-signing input. Separate trusted personal signing is required before installation. iCloud Save is unavailable in this build.\n"
        destination = output / platform
        destination.mkdir(parents=True, exist_ok=True)
        (destination / name).write_bytes(application)
        checksum = hashlib.sha256(application).hexdigest()
        (destination / "SHA256.txt").write_text(checksum + "  " + name + "\n")
        (destination / "README.txt").write_text(
            note + "Source: " + source_sha
            + "\nValidated build run: " + str(expected["run"])
            + "\niPhone/iPad walkthrough run: " + str(walkthrough["id"]) + "\n"
        )
        details = dict(
            expected, file=name, sha256=checksum, bytes=len(application),
            signed=False if platform == "ios" else "debug",
        )
        (destination / "build-info.json").write_text(json.dumps(details, indent=2) + "\n")
        manifest["builds"][platform] = details
        print(
            platform + ": verified original application bytes from run "
            + str(expected["run"]) + ", " + str(len(application)) + " bytes",
            flush=True,
        )
    (output / "downloads.json").write_text(json.dumps(manifest, indent=2) + "\n")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (ValueError, KeyError, urllib.error.URLError) as exc:
        print("verified-download packaging refused: " + str(exc), file=sys.stderr)
        raise SystemExit(1)
