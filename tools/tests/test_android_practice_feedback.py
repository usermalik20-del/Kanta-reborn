"""Contracts for real, visible practice feedback in the Stage lane."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
STAGE = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/stage'
ACTIVITY = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java'


class PracticeFeedbackTests(unittest.TestCase):
    def test_pitch_meter_continues_smoothing_after_real_sample(self):
        meter = (STAGE / 'PitchMeterView.java').read_text()
        self.assertIn('updatePitch(PitchData pitchData)', meter)
        self.assertIn('postInvalidateOnAnimation()', meter)
        self.assertIn('animatedAccuracy +=', meter)
        self.assertIn('currentPitchData == null', meter)

    def test_pitch_practice_exposes_meter_and_listening_state(self):
        overlay = (STAGE / 'PitchGameOverlay.java').read_text()
        self.assertIn('pitchMeterView.updatePitch(pitchData)', overlay)
        self.assertIn('setContentDescription("Pitch practice meter.', overlay)
        self.assertIn('label_listening_sing_the_target_note', overlay)

    def test_voice_coach_attaches_all_feedback_outputs(self):
        overlay = (STAGE / 'LearningAssistantOverlay.java').read_text()
        self.assertIn('content.addView(exerciseTextView)', overlay)
        self.assertIn('content.addView(summaryTextView)', overlay)
        self.assertIn('updateAdvice(pitchData)', overlay)
        self.assertIn('progressTextView.setText', overlay)

    def test_practice_is_a_translucent_stage_overlay(self):
        activity = ACTIVITY.read_text()
        self.assertIn('stageLayers.addView(stagePracticeHost', activity)
        self.assertIn('Gravity.BOTTOM', activity)
        self.assertIn('0xB3101B2D', activity)
        self.assertNotIn('stagePane.addView(stagePracticeHost', activity)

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
