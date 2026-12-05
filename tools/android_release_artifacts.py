"""Shared fail-closed ABI release package contract (no network or publication)."""
import hashlib
import json
from pathlib import Path
import zipfile

ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64")
MAX_APK_BYTES = 400 * 1024 * 1024


def release_name(abi):
    return "app-" + abi + "-release.apk"


def native_abi(apk, expected):
    with zipfile.ZipFile(apk) as archive:
        if archive.testzip() is not None:
            raise ValueError("Corrupt APK")
        names = archive.namelist()
        if len(names) != len(set(names)):
            raise ValueError("Duplicate APK entries")
        if not {"AndroidManifest.xml", "classes.dex"}.issubset(names):
            raise ValueError("Not an Android application")
        abis = {name.split("/")[1] for name in names
                if name.startswith("lib/") and name.endswith(".so")}
        if abis != {expected}:
            raise ValueError("APK native ABI differs from expected " + expected)


def package_entries(info):
    entries = info.get("artifacts")
    if not isinstance(entries, list) or len(entries) != len(ABIS):
        raise ValueError("Android release requires all three ABI artifacts")
    if {entry.get("abi") for entry in entries} != set(ABIS):
        raise ValueError("Missing, duplicate or unsupported release ABI")
    for entry in entries:
        if entry.get("source") != info.get("source"):
            raise ValueError("ABI artifact source mismatch")
        if entry.get("file") != release_name(entry["abi"]):
            raise ValueError("Unexpected ABI release filename")
    return sorted(entries, key=lambda entry: ABIS.index(entry["abi"]))


def verified_entries(directory):
    """Bind metadata to every packaged byte before downstream publication."""
    info = json.loads((directory / "build-info.json").read_text())
    metadata = json.loads((directory / "apk-metadata.json").read_text())
    entries = package_entries(info)
    verified = package_entries(metadata)
    identity = None
    for entry, evidence in zip(entries, verified):
        path = directory / entry["file"]
        size = path.stat().st_size
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if not 1 <= size <= MAX_APK_BYTES:
            raise ValueError("APK size outside bound")
        if (entry.get("bytes"), entry.get("sha256")) != (size, digest):
            raise ValueError("Packaged APK size or digest mismatch")
        if (evidence.get("apkBytes"), evidence.get("apkSha256")) != (size, digest):
            raise ValueError("Verified APK size or digest mismatch")
        native_abi(path, entry["abi"])
        current = tuple(evidence.get(key) for key in
                        ("packageName", "versionCode", "versionName", "minSdk", "source", "signerSha256"))
        if current[0] != "ph.kanta.reborn" or any(value is None for value in current):
            raise ValueError("Incomplete verified APK identity")
        if identity is not None and identity != current:
            raise ValueError("ABI APKs do not share one release identity")
        identity = current
    return info, metadata, entries
