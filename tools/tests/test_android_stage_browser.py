"""Browser ownership contracts: real production source plus executable URL policy."""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"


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
    for signature in ("String playJson()", "String pauseJson()", "String nextJson()"):
        assert "smartError(" in body(source, signature)
        assert "stageBrowserActive" in body(source, signature)
    companion = (JAVA / "CompanionControl.java").read_text()
    apply = body(companion, "JSONObject apply(CompanionProtocol.Request request,Search search)")
    assert apply.index("session.isStageBrowserActive()") < apply.index("switch(request.action)")
    assert 'throw new IOException("Close the stage browser' in apply
    browser_companion = (JAVA / "BrowserCompanion.java").read_text()
    stop_branch = browser_companion[browser_companion.index('request.action.equals("stop")'):]
    assert "isStageBrowserActive()" in stop_branch[:200]
    pending = body(source, "void discardPendingStart()")
    for invalidation in ("++generation", "pending = null", "clearCountdown()", "discarded.release()"):
        assert invalidation in pending
    started = body(source, "void started(PlaybackBackend candidate)")
    assert started.index("stillPending(candidate)") < started.index("queue.remove(entry.id)")


def test_browser_close_detaches_before_destroy_and_never_resumes():
    source = (JAVA / "MainActivity.java").read_text()
    close = body(source, "void closeBrowser()")
    assert close.index("removeView(browser)") < close.index("browser.release()")
    assert "session.setStageBrowserActive(false)" in close
    assert "session.toggle()" not in close
    for signature in ("void onStop()", "void onDestroy()", "void onConfigurationChanged("):
        assert "closeBrowser()" in body(source, signature)
    opening = body(source, "void toggleBrowser()")
    assert opening.index("setStageBrowserActive(true)") < opening.index("new ph.kanta.reborn.ui.StageBrowser")
    assert "toggleBrowser()" not in body(source, "void fullscreen()")
    queue_click = body(source, "void onItemClicked(int position)")
    assert queue_click.index("isBrowserActive()") < queue_click.index("session.move(")


def test_browser_webview_boundaries_and_teardown():
    source = (JAVA / "ui/StageBrowser.java").read_text()
    for expected in ('https://m.youtube.com/@singkingkaraoke', 'setAllowFileAccess(false)',
                     'setAllowContentAccess(false)', 'MIXED_CONTENT_NEVER_ALLOW',
                     'shouldOverrideUrlLoading(WebView view, String url)',
                     'if (!isValidUrl(request.getUrl().toString()))'):
        assert expected in source
    assert 'addJavascriptInterface' not in source
    release = body(source, "void release()")
    assert release.index("removeView(webView)") < release.index("webView.destroy()")
    assert "webView = null" in release


def test_browser_filter_runs_production_java(tmp_path):
    test = ROOT / "apps/android/app/src/test/java/ph/kanta/reborn/ui/BrowserFilterTest.java"
    subprocess.run(["javac", "-d", str(tmp_path), str(JAVA / "ui/BrowserFilter.java"), str(test)], check=True)
    subprocess.run(["java", "-cp", str(tmp_path), "ph.kanta.reborn.ui.BrowserFilterTest"], check=True)
