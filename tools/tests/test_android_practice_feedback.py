"""Contracts for real, visible practice feedback in the Stage lane."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
STAGE = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/stage'
ACTIVITY = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java'


class PracticeFeedbackTests(unittest.TestCase):
    def test_pitch_guide_renders_song_and_singer_lanes(self):
        guide = (STAGE / 'PitchGuideView.java').read_text()
        # Two lanes: song melody above, singer below, on one shared note scale.
        self.assertIn('drawSongLane(', guide)
        self.assertIn('drawSungLane(', guide)
        # Lane captions were removed: they covered the lyrics.
        self.assertNotIn('"SONG"', guide)
        self.assertNotIn('"YOU"', guide)
        self.assertIn('noteRange(', guide)
        # Melody comes from the loaded song, never a fixed target note.
        self.assertIn('MelodyTarget', guide)
        self.assertIn('window.note', guide)
        for forbidden in ('TARGET: ', 'YOU: ', '¢', 'Accuracy'):
            self.assertNotIn(forbidden, guide)

    def test_voice_lane_records_without_a_melody_reference(self):
        guide = (STAGE / 'PitchGuideView.java').read_text()
        record = guide.split('if (current != null && playing && position >= 0) {', 1)[1]
        self.assertIn('recordSung(current, position);', record)
        # The singer's lane must not be gated on the song having a melody.
        self.assertNotIn('hasMelody && current', guide)
        self.assertIn('hasSung', guide)
        # Tracker octave jumps are dropped instead of drawn as a perfect line.
        self.assertIn('Math.abs(note - lastSungNote) >= 6.5f', guide)

    def test_voice_coach_coaches_against_the_current_song_note(self):
        overlay = (STAGE / 'LearningAssistantOverlay.java').read_text()
        self.assertIn('SongNoteSource', overlay)
        self.assertIn('currentMelodyNote()', overlay)
        self.assertIn('new PitchData(pitchData.currentPitchHz, referenceHz', overlay)
        controller = (ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/SessionController.java').read_text()
        self.assertIn('public int currentMelodyNote()', controller)
        presenter = (STAGE / 'StagePresenterImpl.java').read_text()
        self.assertIn('setSongNoteSource(session::currentMelodyNote)', presenter)

    def test_practice_lane_has_no_headline_covering_the_stage(self):
        overlay = (STAGE / 'PitchGameOverlay.java').read_text()
        self.assertNotIn('statusTextView', overlay)
        activity = ACTIVITY.read_text()
        controls = activity.split('private StageControlsPanel makeStageControls(', 1)[1].split(
            'private Button addStageControl(', 1)[0]
        self.assertNotIn('"Practice"', controls)
        self.assertNotIn('intermission_pads_heading', controls)

    def test_pitch_guide_is_enabled_by_presentation_not_start_button(self):
        activity = ACTIVITY.read_text()
        practice = activity.split('private void renderStagePractice()', 1)[1].split(
            'private void renderLowerUtility()', 1)[0]
        self.assertIn('startMicrophoneWithPermission()', practice)
        self.assertIn('overlay.enable()', practice)
        self.assertIn('overlay.bindGuide(pitchGuideSource())', practice)
        for removed in ('kanta.stage.pitch-game.start', 'compactPracticeButton', '"Start"'):
            self.assertNotIn(removed, practice)
        overlay = (STAGE / 'PitchGameOverlay.java').read_text()
        self.assertIn('public void enable()', overlay)
        self.assertIn('public void bindGuide(PitchGuideView.Source source)', overlay)

    def test_voice_coach_is_enabled_by_presentation(self):
        overlay = (STAGE / 'LearningAssistantOverlay.java').read_text()
        self.assertIn('public void enable()', overlay)
        self.assertIn('startSession();', overlay.split('public void enable()', 1)[1])

    def test_pitch_meter_continues_animating_after_real_sample(self):
        meter = (STAGE / 'PitchMeterView.java').read_text()
        self.assertIn('public void updatePitch(PitchData pitchData)', meter)
        self.assertIn('postInvalidateOnAnimation()', meter)
        self.assertIn('smoothedDeviation +=', meter)
        self.assertIn('hasReading', meter)
        # The meter is a karaoke note lane, not an analyzer readout.
        self.assertIn('drawTrail(', meter)
        self.assertIn('TRAIL_WINDOW_MS', meter)
        self.assertNotIn('TARGET: ', meter)
        self.assertNotIn('YOU: ', meter)
        self.assertNotIn('¢', meter)

    def test_pitch_guide_overlay_binds_shared_pitch_and_friendly_copy(self):
        overlay = (STAGE / 'PitchGameOverlay.java').read_text()
        # One pitch owner: the guide reads the shared estimate, never its own capture.
        self.assertIn('PitchSource', overlay)
        self.assertIn('new AudioServiceImpl(pitchSource)', overlay)
        self.assertIn('pitch_guide_description', overlay)
        self.assertIn('pitch_guide_unavailable', overlay)
        self.assertIn('updateGuidance()', overlay)
        self.assertIn('friendlyStatus()', overlay)
        self.assertNotIn('AudioRecord', overlay)

    def test_voice_coach_attaches_all_feedback_outputs(self):
        overlay = (STAGE / 'LearningAssistantOverlay.java').read_text()
        self.assertIn('content.addView(exerciseTextView, new android.widget.LinearLayout.LayoutParams', overlay)
        self.assertIn('content.addView(summaryTextView, new android.widget.LinearLayout.LayoutParams', overlay)
        self.assertIn('updateAdvice(pitchData)', overlay)
        self.assertIn('progressTextView.setText', overlay)

    def test_practice_is_a_translucent_stage_overlay(self):
        activity = ACTIVITY.read_text()
        self.assertIn('stageLayers.addView(stagePracticeHost', activity)
        self.assertIn('Gravity.BOTTOM', activity)
        self.assertIn('stagePracticeHost.setBackgroundColor(Color.TRANSPARENT)', activity)

    def test_practice_lane_stays_clear_of_up_next_and_text_is_bounded(self):
        activity = ACTIVITY.read_text()
        self.assertIn('updateStagePracticeInsets', activity)
        self.assertIn('params.bottomMargin = margin', activity)
        self.assertIn('setEllipsize(android.text.TextUtils.TruncateAt.END)', activity)
        for name in ('PitchGameOverlay.java', 'LearningAssistantOverlay.java'):
            overlay = (STAGE / name).read_text()
            self.assertIn('setBackgroundColor(Color.TRANSPARENT)', overlay)
            self.assertIn('setClipChildren(false)', overlay)

    def test_pitch_settings_explains_controls_and_safe_presets(self):
        activity = ACTIVITY.read_text()
        settings = activity.split('private void showPitchSettings()', 1)[1].split(
            'private boolean usesMenuSurface()', 1)[0]
        for text in ('These settings change how practice reads your voice',
                     'Quick start', 'Beginner is more forgiving',
                     'Which note should practice target?', 'Custom Hz'):
            self.assertIn(text, settings)


if __name__ == '__main__':
    unittest.main()