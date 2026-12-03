"""A song handoff opens at most one SoundFont sample bank.

The vendored engine (apps/android/app/src/main/cpp/vendor/tsf.h, tsf_load_pcm_samples)
reads a SoundFont's whole `smpl` chunk into one allocation when the bank opens, so it is
not cheap and it is not lazy. Opening the successor's bank while the outgoing bank is
still resident therefore doubles the resident sample set: on a Sony SO-51A / Android 12
with a ~4.2 GB bank, tapping Next during playback made the OS kill the app (a ~1 GB bank
survived). These contracts pin the repair: on the Next path the outgoing playback is
released BEFORE the successor's bank opens, without moving the audible start, without
weakening queue/reservation semantics and without touching score audio.

Engine code is read-only here; this change is Java-only (see AGENTS.md).
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
SESSION = (JAVA / "SessionController.java").read_text()

HANDOFF = "final PlaybackBackend outgoing = releaseForHandoff();"
AWAIT = "outgoing.awaitRelease(HANDOFF_RELEASE_TIMEOUT_MS)"
CONSTRUCT_MIDI = "new SoundFontPlayback(bank, midi, callbacks)"
CONSTRUCT_FILE = "new FileAudioPlayback(file, callbacks)"


def _find(text, needle, why):
    """Index of `needle`, failing with a readable reason instead of a bare ValueError."""
    index = text.find(needle)
    assert index >= 0, f"{why} — expected `{needle}` to be present"
    return index


def _section(text, marker, why, end="\n  }"):
    assert marker in text, f"{why} — expected `{marker}` to be present"
    return text.split(marker, 1)[1].split(end, 1)[0]


def _prepare_body():
    return _section(SESSION, "private void prepare(", "prepare() is the single open path",
                    end="\n  private")


def _handoff_body():
    return _section(SESSION, "private PlaybackBackend releaseForHandoff()",
                    "prepare() must release the outgoing playback through one helper")


def test_handoff_releases_the_outgoing_bank_before_the_successor_opens():
    body = _prepare_body()
    released = _find(body, HANDOFF, "prepare() must release the outgoing playback for a handoff")
    opened = min(
        _find(body, CONSTRUCT_MIDI, "prepare() must still build the MIDI backend"),
        _find(body, CONSTRUCT_FILE, "prepare() must still build the media backend"))
    assert released < opened, (
        "a Next must release the current playback before the successor's SoundFont bank opens; "
        "otherwise both sample banks are resident at once and the OS kills the app on "
        "multi-gigabyte banks (Sony SO-51A, Android 12, ~4.2 GB SoundFont)")


def test_handoff_claims_the_outgoing_bank_before_any_successor_work():
    body = _prepare_body()
    released = _find(body, HANDOFF, "prepare() must release the outgoing playback for a handoff")
    dispatched = _find(body, "preparation.execute(", "prepare() dispatches its decode off-thread")
    assert released < dispatched, (
        "the release must be claimed synchronously in the caller (main) thread, before the "
        "successor's decode/open work is dispatched")


def test_handoff_waits_for_the_native_free_off_the_main_thread():
    body = _prepare_body()
    waited = _find(body, AWAIT, "the handoff must wait for the outgoing bank's native free")
    opened = min(
        _find(body, CONSTRUCT_MIDI, "prepare() must still build the MIDI backend"),
        _find(body, CONSTRUCT_FILE, "prepare() must still build the media backend"))
    assert waited > _find(body, "preparation.execute(", "prepare() dispatches its decode off-thread"), (
        "the wait for the native bank free must run on the preparation thread, never on main")
    assert waited < opened, (
        "the handoff must wait for the outgoing bank free before the successor's bank opens")
    assert "HANDOFF_RELEASE_TIMEOUT_MS = 4_000L" in SESSION, (
        "the handoff wait must stay bounded, or a wedged outgoing worker would hang playback")
    assert 'diagnostics.record("Handoff release timed out", null)' in body, (
        "a wedged outgoing worker must leave a breadcrumb instead of silently skipping the wait")


def test_synthesised_backend_reports_when_its_bank_is_free():
    synth = (JAVA / "SoundFontPlayback.java").read_text()
    assert "new java.util.concurrent.CountDownLatch(1)" in synth, (
        "SoundFontPlayback.release() is queued on its worker, so it must expose when the native "
        "bank free actually completed")
    release = _section(synth, "public void release() {",
                       "SoundFontPlayback must release through its single worker")
    _find(release, "close();", "the queued release must close the track and the native bank")
    assert 0 <= release.find("finally {") < release.find("releaseFinished.countDown();"), (
        "the latch must count down even when close() throws, or a handoff would wait the full bound")
    await_body = _section(synth, "public boolean awaitRelease(long timeoutMillis) {",
                          "SoundFontPlayback must expose its release completion")
    assert "releaseFinished.await(timeoutMillis, TimeUnit.MILLISECONDS)" in await_body, (
        "awaitRelease must wait on the worker's completion signal, bounded by the caller's timeout")
    backend = (JAVA / "PlaybackBackend.java").read_text()
    assert "default boolean awaitRelease(long timeoutMillis) {" in backend, (
        "media backends release synchronously; the handoff hook defaults to an immediate true")


def test_handoff_clears_the_stage_state_it_emptied():
    body = _handoff_body()
    assert "releaseCurrent();" in body, (
        "the handoff must release through the one transport owner (releaseCurrent)")
    assert "current = null;" in body and "lyrics = Collections.emptyList();" in body, (
        "the released song must leave the stage: keeping it would render it at position zero "
        "during the load, and the standby presence overlay binds the truthful empty state")
    code = "\n".join(line for line in body.splitlines() if not line.strip().startswith("//"))
    assert "scoreAudioUntil" not in code, (
        "the handoff must not touch the score-audio claim: celebration audio keeps running "
        "across the song boundary")
    assert "party." not in code, (
        "the handoff must not play or stop party/score audio; the boundary stays score-owned")


def test_handoff_keeps_queue_and_reservation_semantics():
    body = _prepare_body()
    fence = _find(body, "long token = ++generation;", "prepare() must fence this handoff")
    released = _find(body, HANDOFF, "prepare() must release the outgoing playback for a handoff")
    assert fence < released, (
        "the generation fence must be taken before the release so a cancelled handoff is discarded")
    failed = _section(SESSION, "public void failed(PlaybackBackend failed) {",
                      "a failed backend must be handled", end="\n                        }")
    assert "if (pending == failed) {" in failed and "discardPendingStart();" in failed, (
        "a successor that fails to open must still be discarded")
    assert "remains in Up Next" in failed, "the reservation must stay in Up Next when a handoff fails"
    still_pending = _section(SESSION, "private boolean stillPending(PlaybackBackend candidate) {",
                             "the successor must still be fenced against cancellation",
                             end="\n                        }")
    assert "token != generation || pending != candidate" in still_pending, (
        "Stop/cancel during load must still discard the pending candidate through the fence")
    started = _section(SESSION, "public void started(PlaybackBackend candidate) {",
                       "the reservation must be consumed when the successor is audible",
                       end="\n                        }")
    assert "queue.remove(entry.id);" in started, (
        "the reservation is consumed only after the successor is audible, in started()")
    assert "queue.remove" not in _handoff_body(), (
        "the handoff must not consume the reservation: it stays in Up Next until audible")


def test_handoff_does_not_move_the_successor_start_or_steal_the_boundary():
    body = _prepare_body()
    # The successor still starts through the same ready() -> showReady() -> startReady() path;
    # the handoff only frees memory earlier, so no start can happen sooner than before.
    assert "Runnable afterRoute = () -> showReady(candidate);" in body, (
        "the successor must still arrive through ready() -> showReady()")
    assert "MelodyStartPlan.at(melodyStart, countdownSeconds," in body, (
        "the successor's start must still be scheduled by MelodyStartPlan")
    assert "releaseForHandoff" not in _section(body, "private void showReady", "ready() routes here"), (
        "the audio start path must not release anything: the handoff happens in prepare()")
    focus = _section(SESSION, "private void startReady(PlaybackBackend candidate) {",
                     "the successor start must still request focus", end="\n                        }")
    assert focus.find("requestAudioFocus(focus)") < focus.find("candidate.start();"), (
        "audio focus is still requested before the successor starts")
    allowed = _section(SESSION, "private void updateIntermission()", "the interlude gate is unchanged")
    for gate in ("&& current == null", "&& !loading", "&& countingEntry == null", "!scoreAudioPlaying()"):
        assert gate in allowed, f"updateIntermission must keep its `{gate}` gate"
    start_local = _section(SESSION, "private void startLocal(",
                           "manual Next still funnels through startLocal()",
                           end="private final ExecutorService")
    assert "prepare(entry, queued, seconds);" in start_local, (
        "the handoff must stay inside prepare(); the manual-Next/countdown wiring is unchanged")


if __name__ == "__main__":
    import pytest

    raise SystemExit(pytest.main([__file__, "-q"]))
