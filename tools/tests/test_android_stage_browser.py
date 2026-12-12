"""Browser ownership contracts for the GeckoView stage browser."""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
ASSETS = ROOT / "apps/android/app/src/main/assets/stage-filter"


def body(source, signature):
    start = source.index("{", source.index(signature))
    depth = 1
    end = start + 1
    while depth:
        depth += (source[end] == "{") - (source[end] == "}")
        end += 1
    return source[start:end]


def test_browser_session_transport_is_fenced_at_owner():
    source = (JAVA / "SessionController.java").read_text()
    for signature in ("void next()", "void toggle()", "void restartCurrent()",
                      "void startLocal(", "void playSearchResult(",
                      "void startNextNow()", "void nextIfReserved(", "void seekTo("):
        assert "if (stageBrowserActive) return;" in body(source, signature), signature
    transition = body(source, "void setStageBrowserActive(")
    assert transition.index("stageBrowserActive = active") < transition.index("pause()")
    assert "discardPendingStart()" in transition
    assert "cancelAutoAdvance()" in transition
    assert "!stageBrowserActive" in body(source, "boolean stillPending(")
    assert "!stageBrowserActive" in body(source, "void updateIntermission()")


def test_browser_mount_keeps_session_through_stop_and_rotation():
    source = (JAVA / "MainActivity.java").read_text()
    assert "browserOverlay.setSessionActive(false)" in body(source, "void onStop()")
    assert "closeBrowser();" in body(source, "void onDestroy()")
    rotation = body(source, "void onConfigurationChanged(")
    assert "browserToRestore" in rotation
    assert "removeView(browserToRestore)" in rotation
    assert "mountBrowser(browserToRestore)" in rotation
    mount = body(source, "void mountBrowser(")
    assert "mainContent.addView(browser" in mount
    assert "mainContent.getChildAt(i).setVisibility(View.GONE)" in mount
    assert "navigationTabs.setVisibility(View.VISIBLE)" in mount
    close = body(source, "void closeBrowser()")
    assert close.index("removeView(browser)") < close.index("browser.release()")
    assert "session.setStageBrowserActive(false)" in close


def test_gecko_browser_persistent_profile_fullscreen_and_safe_navigation():
    source = (JAVA / "ui/StageBrowser.java").read_text()
    for expected in (
        "GeckoRuntime.create", "new GeckoSession", "usePrivateMode(false)",
        "useTrackingProtection(true)", "ensureBuiltIn",
        "resource://android/assets/stage-filter/", "setSessionActive",
        "onFullScreen", "exitFullScreen", "releaseSession", "geckoSession.close()",
        "safeRestoredUrl", "state.edit().putString(LAST_URL", "onSubframeLoadRequest",
        "AllowOrDeny.DENY", "BACKEND_TEXTURE_VIEW",
        # Content crashes surface through the public delegate and a localized message.
        "onCrash", "R.string.stage_browser_crashed"):
        assert expected in source, expected
    assert "setAcceptThirdPartyCookies" not in source
    assert "addJavascriptInterface" not in source

def test_runtime_failure_surfaces_logcat_crash_excerpt():
    runner = (ROOT / "tools/run-android-runtime.py").read_text()
    assert "android-logcat.log (crash excerpt):" in runner
    assert 'logcat", "-d' in runner
    for marker in ("FATAL", "AndroidRuntime", "Fatal signal", "abort message"):
        assert marker in runner, marker


def test_bundled_youtube_filter_is_static_and_scoped():
    manifest = (ASSETS / "manifest.json").read_text()
    script = (ASSETS / "background.js").read_text()
    assert '"manifest_version": 2' in manifest
    assert 'kanta-youtube-lite-filter@kanta.local' in manifest
    assert "webRequestBlocking" in manifest
    assert "new URL(details.url)" in script
    assert "fetch(" not in script
    assert "eval(" not in script


def test_browser_filter_source_contract(tmp_path):
    """Filter logic contract; the class is Kotlin since the phase 4 migration.

    While the source is ``.java`` the production class is compiled with
    ``javac`` and its ``main``-based test runs on the JVM. After the Kotlin
    migration the same behavior is pinned by language-aware source markers;
    the 21 ``BrowserFilterTest`` assertions remain the behavioral contract,
    executed per slice against the compiled Kotlin class.
    """
    java = JAVA / "ui/BrowserFilter.java"
    kotlin = JAVA / "ui/BrowserFilter.kt"
    assert java.exists() != kotlin.exists(), "exactly one BrowserFilter source"
    if java.exists():
        test = ROOT / "apps/android/app/src/test/java/ph/kanta/reborn/ui/BrowserFilterTest.java"
        subprocess.run(["javac", "-d", str(tmp_path), str(java), str(test)], check=True)
        subprocess.run(["java", "-cp", str(tmp_path), "ph.kanta.reborn.ui.BrowserFilterTest"], check=True)
        return
    source = kotlin.read_text()
    for host in (
            "doubleclick.net", "googleadservices.com", "googlesyndication.com",
            "adservice.google.com", "adnxs.com", "adsystem.com", "amazon-adsystem.com",
            "adform.net", "criteo.com", "taboola.com", "outbrain.com",
            "scorecardresearch.com", "quantserve.com", "appnexus.com", "rubiconproject.com",
            "openx.net", "adroll.com", "media.net", "adtech.com", "advertising.com"):
        assert f'"{host}"' in source, host
    for marker in (
            "if (host == null) return false",
            'lowercase(Locale.ROOT).removeSuffix(".")',
            'normalized == pattern || normalized.endsWith(".$pattern")',
            '"http".equals(uri.scheme, ignoreCase = true)',
            '"https".equals(uri.scheme, ignoreCase = true)',
            "uri.host != null && uri.rawUserInfo == null",
            "catch (invalid: URISyntaxException)",
    ):
        assert marker in source, marker
    assert "startsWith" not in source, "prefix matching would break dot-suffix semantics"
