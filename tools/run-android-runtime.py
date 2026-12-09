#!/usr/bin/env python3
"""Run clean-install Android acceptance with bounded startup and retained diagnostics.

By default this spins up a throwaway x86_64 emulator. Set
KANTA_RUNTIME_TARGET=device to run the identical acceptance walk on an
already-connected, unlocked phone (adb pair / wireless debugging) instead —
useful to validate against a real device without the emulator boot overhead.
"""
from __future__ import annotations
import os
import ipaddress
from pathlib import Path
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]

def run(*args, **kwargs):
    print("+", " ".join(map(str, args)), flush=True)
    return subprocess.run(list(map(str, args)), check=True, **kwargs)

def main() -> int:
    device_mode = "--device" in os.environ.get("KANTA_RUNTIME_TARGET", "emulator").lower()
    sdk = Path(os.environ["ANDROID_HOME"])
    adb = sdk / "platform-tools/adb"
    env = dict(os.environ)
    env["ANDROID_AVD_HOME"] = tempfile.mkdtemp(prefix="kanta-avd-")
    env["QT_QPA_PLATFORM"] = "offscreen"
    # Keep guest audio backend live with QEMU's internal dummy sink.
    # This lets AudioTrack.getPlaybackHeadPosition() advance without needing a host speaker.
    env["QEMU_AUDIO_DRV"] = "none"
    emulator = None
    try:
        if not device_mode:
            run(sdk / "cmdline-tools/latest/bin/sdkmanager", "platform-tools", "emulator",
                "system-images;android-35;google_apis;x86_64", timeout=300)
            run(sdk / "cmdline-tools/latest/bin/avdmanager", "create", "avd", "--force", "-n", "kanta-test",
                "-k", "system-images;android-35;google_apis;x86_64", "--device", "pixel_6",
                env=env, input="no\n", text=True, timeout=60)
            run("sudo", "chmod", "666", "/dev/kvm", timeout=10)
            with (ROOT / "emulator.log").open("wb") as log:
                emulator = subprocess.Popen([str(sdk / "emulator/emulator"), "-avd", "kanta-test", "-no-window",
                    # Audio enabled with QEMU dummy backend so AudioTrack clock advances.
                    # "-no-audio" removed; -qemu -audiodev none,id=snd0 forces QEMU dummy backend.
                    "-qemu", "-audiodev", "none,id=snd0",
                    "-no-snapshot", "-no-boot-anim", "-gpu", "swiftshader", "-accel", "on",
                    # 4 GiB guest RAM: the GeckoView x86_64 engine (libxul + content
                    # process) needs real headroom on top of the app and the system,
                    # and the 2 GiB default let the emulator OOM the app process.
                    "-cores", "2", "-memory", "4096", "-camera-front", "emulated", "-camera-back", "emulated"], env=env, stdout=log, stderr=subprocess.STDOUT)
                deadline = time.monotonic() + 600  # 10 minutes for emulator boot
                booted = False
                while time.monotonic() < deadline:
                    if emulator.poll() is not None: raise RuntimeError(f"Emulator exited before boot ({emulator.returncode})")
                    try:
                        state = subprocess.run([str(adb), "shell", "getprop", "sys.boot_completed"],
                            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, timeout=8)
                        if state.returncode == 0 and state.stdout.strip() == "1": booted = True; break
                    except subprocess.TimeoutExpired: pass
                    time.sleep(2)
                if not booted: raise RuntimeError("Emulator did not boot within ten minutes")
            time.sleep(10)
            run(adb, "shell", "svc", "wifi", "enable", timeout=15)
        else:
            # Device mode: run the identical acceptance walk on an already-connected,
            # already-unlocked phone (adb pair / wireless debugging). The install step
            # below is a clean reinstall, matching the emulator flow.
            state = subprocess.run([str(adb), "shell", "getprop", "sys.boot_completed"],
                stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, timeout=8)
            if state.returncode != 0 or state.stdout.strip() != "1":
                raise RuntimeError("Connected device is not booted (unlock it and re-run)")
            run(adb, "shell", "wm", "dismiss-keyboard", timeout=10)

        private_ranges = tuple(map(ipaddress.ip_network, ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")))
        network_ok = False
        for attempt in range(3):
            network_deadline = time.monotonic() + 180
            while time.monotonic() < network_deadline:
                try:
                    addresses = subprocess.run([str(adb), "shell", "ip", "-4", "-o", "addr", "show"],
                        stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, timeout=8)
                except subprocess.TimeoutExpired:
                    time.sleep(2)
                    continue
                if any(ipaddress.ip_interface(token).ip in private_ranges[0]
                       or any(ipaddress.ip_interface(token).ip in network for network in private_ranges[1:])
                       for token in addresses.stdout.split()
                       if "/" in token):
                    network_ok = True
                    break
                time.sleep(2)
            if network_ok:
                break
            print(f"Network not ready, attempt {attempt+1}/3", flush=True)
            run(adb, "shell", "svc", "wifi", "disable", timeout=10)
            time.sleep(2)
            run(adb, "shell", "svc", "wifi", "enable", timeout=15)
        if not network_ok:
            raise RuntimeError("No private IPv4 available after Wi-Fi retries (emulator or device)")
        run(adb, "shell", "input", "keyevent", "82", timeout=15)
        run(adb, "install", ROOT / "apps/android/app/build/outputs/apk/debug/app-debug.apk", timeout=60)
        run(adb, "install", ROOT / "apps/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk", timeout=60)
        with (ROOT / "android-runtime.log").open("wb") as output:
            run(adb, "shell", "am", "instrument", "-w", "ph.kanta.reborn.test/ph.kanta.reborn.RuntimeChecks",
                stdout=output, stderr=subprocess.STDOUT, timeout=600)
        result = (ROOT / "android-runtime.log").read_text(errors="replace")
        print(result, flush=True)
        if "KANTA runtime:" not in result or "checks passed" not in result:
            raise RuntimeError("Runtime instrumentation did not report acceptance")
        return 0
    except (OSError, RuntimeError, subprocess.SubprocessError) as error:
        print(f"Android runtime acceptance failed: {error}", flush=True)
        for name in ("emulator.log", "android-runtime.log"):
            path = ROOT / name
            if path.exists(): print(name + ":\n" + "\n".join(path.read_text(errors="replace").splitlines()[-50:]), flush=True)
        if adb.exists():
            # The emulator's logcat buffer is still in RAM here (the finally block
            # persists the full dump afterwards); surface the crash excerpt now so the
            # CI log shows the fatal signal / Java stack without a 900 MB download.
            try:
                logcat = subprocess.run([str(adb), "logcat", "-d"], stdout=subprocess.PIPE,
                    stderr=subprocess.DEVNULL, text=True, timeout=30).stdout
                if logcat:
                    lines = logcat.splitlines()
                    markers = ("FATAL", "AndroidRuntime", "DEBUG   :", "Fatal signal",
                               "SIGSEGV", "SIGABRT", "abort message", ">>> ", "E libEGL")
                    excerpt = []
                    for i, line in enumerate(lines):
                        if any(marker in line for marker in markers):
                            excerpt.extend(lines[max(0, i - 2): i + 6])
                    print("android-logcat.log (crash excerpt):\n" +
                          "\n".join(excerpt[-200:] if excerpt else lines[-40:]), flush=True)
            except (OSError, subprocess.TimeoutExpired):
                pass
        return 1
    finally:
        if adb.exists():
            try:
                with (ROOT / "android-logcat.log").open("wb") as output:
                    subprocess.run([str(adb), "logcat", "-d"], stdout=output, stderr=subprocess.STDOUT, timeout=20)
            except (OSError, subprocess.TimeoutExpired): pass
        if emulator is not None and emulator.poll() is None:
            emulator.terminate()
            try: emulator.wait(timeout=15)
            except subprocess.TimeoutExpired: emulator.kill(); emulator.wait()

if __name__ == "__main__": raise SystemExit(main())
