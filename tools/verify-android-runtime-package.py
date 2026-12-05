#!/usr/bin/env python3
"""Check the built preview's permission and offline-notice boundaries."""
import os
from pathlib import Path
import re
import subprocess
import zipfile

apk = Path('apps/android/app/build/outputs/apk/debug/app-debug.apk')
aapt = Path(os.environ['ANDROID_HOME']) / 'build-tools/35.0.0/aapt'
report = subprocess.check_output([str(aapt), 'dump', 'permissions', str(apk)], text=True, timeout=30)
permissions = set(re.findall(r"uses-permission: name='([^']+)'", report))
platform_permissions = {name for name in permissions if name.startswith('android.permission.')}
assert platform_permissions == {
    'android.permission.CAMERA', 'android.permission.RECORD_AUDIO',
    'android.permission.MODIFY_AUDIO_SETTINGS', 'android.permission.INTERNET',
    'android.permission.REQUEST_INSTALL_PACKAGES',
    # GeckoView embedded browser engine (declared by the Gecko AAR, not KANTA code):
    #   ACCESS_NETWORK_STATE  -> connectivity awareness for navigation
    #   WAKE_LOCK             -> keep the CPU awake during media/page work
    #   HIGH_SAMPLING_RATE_SENSORS -> high-rate audio sampling for media playback
    'android.permission.ACCESS_NETWORK_STATE', 'android.permission.WAKE_LOCK',
    'android.permission.HIGH_SAMPLING_RATE_SENSORS',
}, platform_permissions
with zipfile.ZipFile(apk) as package:
    notices = package.read('assets/runtime-notices.txt').decode()
    for module in ('camera-core', 'camera-camera2', 'camera-lifecycle', 'camera-view'):
        assert 'androidx.camera:' + module + ':1.5.3' in notices, module
    assert 'com.google.ai.edge.litert:litert:1.4.0' in notices
    assert 'org.tensorflow:tensorflow-lite:2.16.1' not in notices
    # GeckoView carries no in-AAR license file; the build records its MPL-2.0
    # obligation explicitly. Fail closed if that notice is ever dropped.
    assert 'org.mozilla.geckoview:geckoview:' in notices
    assert 'Mozilla Public License 2.0 (MPL-2.0)' in notices
    assert 'Apache License' in notices and 'Version 2.0' in notices
    assert 'TERMS AND CONDITIONS' in notices
    privacy = package.read('assets/privacy.txt').decode()
    assert 'Leaving the foreground turns it off' in privacy
    assert 'Microphone input is optional' in privacy
    assert 'no microphone audio is saved or uploaded' in privacy
print('APK: Exact platform permissions and exact upstream offline runtime notices passed')
