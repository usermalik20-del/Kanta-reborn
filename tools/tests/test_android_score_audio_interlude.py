"""Score audio owns the output; the between-song loop must not play over it.

A finished song clears `current`, so the interlude decision run by every publish() would
otherwise start the BGM loop on top of the score celebration or a custom tier sound.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SESSION = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/SessionController.java").read_text()


def test_interlude_is_gated_on_score_audio():
    allowed = SESSION.split("private void updateIntermission()", 1)[1].split("\n  }", 1)[0]
    assert "!scoreAudioPlaying()" in allowed
    assert "&& settings.getInterludeBgm();" in allowed


def test_tier_track_claims_the_audio_boundary():
    tier = SESSION.split("public boolean playTierSound(", 1)[1].split("\n  }", 1)[0]
    assert "party.playScoreTrack(index)" in tier
    assert "holdScoreAudio(durationMs);" in tier
    assert "celebrationEndsAt = SystemClock.elapsedRealtime() + durationMs;" in tier

def test_reveal_sound_priority_is_user_then_track_then_cue():
    presenter = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/stage/StagePresenterImpl.java").read_text()
    reveal = presenter.split("int slot = ScoreRevealPlan.revealSlot", 1)[1]
    assert "boolean tierSound = !customSound && session.playTierSound(result.tier);" in reveal
    assert "if (!customSound && !tierSound && (!applausePlayed" in reveal


def test_custom_tier_sound_claims_the_audio_boundary():
    preset = SESSION.split("public boolean playScorePresetSound(", 1)[1].split("\n  }", 1)[0]
    assert "getDuration()" in preset
    assert "holdScoreAudio(" in preset
    # The claim must happen after start(), not before.
    assert preset.index("scorePresetPlayer.start();") < preset.index("holdScoreAudio(")


def test_claim_stops_the_loop_and_resumes_afterwards():
    hold = SESSION.split("private void holdScoreAudio(", 1)[1].split("\n  }", 1)[0]
    assert "updateIntermission();" in hold
    assert "postDelayed(resumeInterlude" in hold
    resume = SESSION.split("private final Runnable resumeInterlude", 1)[1].split("};", 1)[0]
    assert "scoreAudioPlaying()" in resume
    assert "publish();" in resume


def test_stopping_score_audio_clears_the_claim():
    stop = SESSION.split("private void stopScorePresetSound()", 1)[1].split("\n  }", 1)[0]
    assert "scoreAudioUntil = -1;" in stop
    assert "removeCallbacks(resumeInterlude)" in stop


if __name__ == "__main__":
    import pytest

    raise SystemExit(pytest.main([__file__, "-q"]))