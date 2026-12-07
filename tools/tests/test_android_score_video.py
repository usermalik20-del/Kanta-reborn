"""Score reveal videos play muted behind the score card, with the score track as audio.

Every result band ships a video (50/65/80/90/100) and plays it full-bleed in place of
the static background sticker; the score number, tier label and breakdown still render
over it, and the card stays up for the whole video before the usual auto-dismiss. The
per-band copy stays optional so a band without a video keeps the static path (the
reveal can never go dark, even if an asset is missing or broken). A user-set custom
tier image wins over the built-in video. The video is always muted — the per-score
track (or the user's custom tier sound) is the score's audio.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "apps/android/app/src/main/assets/party"
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"


def read(path):
    return (JAVA / path).read_text(encoding="utf-8")


def test_bundled_score_videos_are_valid_mp4():
    # One reveal video per result band, named by the band's minimum presented score.
    for band in ("50", "65", "80", "90", "100"):
        asset = ASSETS / f"score-{band}.mp4"
        assert asset.is_file(), f"missing score video {band}"
        assert asset.stat().st_size > 1_000_000, f"score-{band}.mp4 implausibly small"
        # MP4 boxes: the first box must be 'ftyp'.
        assert asset.read_bytes()[4:8] == b"ftyp", f"score-{band}.mp4 is not an MP4 box file"


def test_videos_copy_per_band_are_optional_and_off_startup_path():
    session = read("SessionController.java")
    # Named like their track, one per band, copied into the same party cache.
    assert (
        'TIER_TRACK_ASSETS[i].substring(0, TIER_TRACK_ASSETS[i].length() - 4) + ".mp4"'
        in session
    )
    assert 'copyAssetUnlessCurrent("party/" + videoAsset, file);' in session
    assert "videoFiles[i] = file;" in session
    assert "videoDurations[i] = probeDurationMs(file);" in session
    # One missing video never fails the load: the per-band catch keeps the others.
    method = session.split("private void prepareScoreVideos()", 1)[1].split("\n  }", 1)[0]
    assert "catch (Exception missing) {" in method
    assert method.count("videoFiles[i] = file;") == 1
    # The staged arrays reach the main thread once the copy lands.
    assert "scoreVideos = videoFiles;" in method
    assert "scoreVideoDurations = videoDurations;" in method
    # Regression guard (2026-12-07): the video copy must run on the idle `preparation`
    # executor, NOT on the serial `io` task that gates `startupAudioPrepared`. Copying the
    # ~29 MB of videos on that path pushed cold emulator startup past the 30 s readiness
    # window and failed the CI "Startup did not open Stage" check.
    assert "preparation.execute" in method
    pads = session.split("private void preparePads()", 1)[1].split("\n  }", 1)[0]
    assert "prepareScoreVideos();" in pads
    assert "copyAssetUnlessCurrent" not in pads


def test_copy_skips_an_equal_length_cache():
    session = read("SessionController.java")
    helper = session.split("private void copyAssetUnlessCurrent(", 1)[1].split("\n  }", 1)[0]
    assert "afd.getLength()" in helper
    assert "destination.isFile() && destination.length() == assetLength" in helper
    assert "new FileInputStream(afd.getFileDescriptor())" in helper


def test_video_exposure_is_tier_indexed():
    session = read("SessionController.java")
    for accessor in ("scoreVideoFor(ScoreResultTier tier)", "scoreVideoDurationMs(ScoreResultTier tier)"):
        assert accessor in session, f"missing {accessor}"
        body = session.split(accessor, 1)[1].split("\n  }", 1)[0]
        assert "scoreTrackIndex(tier)" in body


def test_presenter_stages_the_band_video_at_reveal():
    presenter = read("stage/StagePresenterImpl.java")
    reveal = presenter.split("celebration.celebrate(result.overallScore, seed);", 1)[1]
    reveal = reveal.split("scoreOverlay.show(result, celebrationMillis", 1)[0]
    assert "scoreOverlay.setBandVideo(session.scoreVideoFor(result.tier)," in reveal
    assert "session.scoreVideoDurationMs(result.tier)" in reveal


def test_overlay_branches_video_between_image_and_sticker():
    overlay = read("stage/ScoreOverlay.java")
    show = overlay.split("public void show(", 1)[1].split("private void cancelCounter", 1)[0]
    # Custom tier image keeps winning over the built-in video; the video only takes the
    # slot the sticker would otherwise take.
    assert show.index("else if (imageUri != null && !imageUri.isEmpty())") < show.index(
        "else if (bandVideo != null)"
    )
    assert "startBandVideo(bandVideo)" in show
    # Only a reportable result with no custom image plays the video.
    assert "reportable && bandVideo != null && (imageUri == null || imageUri.isEmpty())" in show


def test_video_extends_card_visibility_by_its_duration():
    overlay = read("stage/ScoreOverlay.java")
    show = overlay.split("public void show(", 1)[1].split("private void cancelCounter", 1)[0]
    assert "Math.max(minVisible, bandVideoMs)" in show
    assert "autoDismissHandler.postDelayed(autoDismiss, minVisible + AUTO_DISMISS_BUFFER_MS);" in show
    # The staged video is consumed exactly once per show.
    assert "pendingBandVideo = null;" in show
    assert "pendingBandVideoMs = 0;" in show


def test_video_is_muted_and_released():
    overlay = read("stage/ScoreOverlay.java")
    attach = overlay.split("private void attachVideoPlayer(", 1)[1].split("\n  }", 1)[0]
    # The per-score track (or custom tier sound) is the score's audio.
    assert "player.setVolume(0f, 0f)" in attach
    assert "player.prepareAsync()" in attach
    # Every path that ends the video releases the player.
    stop = overlay.split("private void stopVideo()", 1)[1].split("\n  }", 1)[0]
    assert "videoPlayer.release()" in stop
    assert "videoGeneration++;" in stop
    dismiss = overlay.split("public void dismiss()", 1)[1].split("\n  }", 1)[0]
    assert "stopVideo()" in dismiss
    detach = overlay.split("protected void onDetachedFromWindow()", 1)[1].split("\n  }", 1)[0]
    assert "stopVideo()" in detach


def test_broken_video_falls_back_to_static_background():
    overlay = read("stage/ScoreOverlay.java")
    fallback = overlay.split("private void showBandFallback()", 1)[1].split("\n  }", 1)[0]
    assert "backgroundResForTier(currentBandTier)" in fallback
    assert "backgroundDecode.execute" in fallback
    # The error and prepare-failure paths hand back to the static sticker.
    attach = overlay.split("private void attachVideoPlayer(", 1)[1].split("\n  }", 1)[0]
    assert attach.count("showBandFallback()") >= 3


def test_license_notes_cover_the_videos():
    licenses = (ASSETS / "SOUND_LICENSES.txt").read_text(encoding="utf-8")
    assert "score-100.mp4" in licenses
    assert "score-65.mp4" in licenses
    assert "score-50.mp4" in licenses
    assert "play muted" in licenses
