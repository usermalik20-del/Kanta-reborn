"""Source contracts for voice sections and non-fabricated score presentation.

These guard the presentation seam; they are not device-audio acceptance tests.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


class VoiceScoringPresentationTests(unittest.TestCase):
    def test_score_result_uses_source_evidence_units(self):
        sink = (JAVA / 'score/ScoreSink.java').read_text()
        estimate = (JAVA / 'core/MelodyScoreSession.java').read_text()
        view = (JAVA / 'stage/ScoreOverlay.java').read_text()
        self.assertIn('estimate.matchedSlots', sink)
        self.assertIn('estimate.coverage * 100', sink)
        self.assertIn('matchedSlots >= 20 && coverage >= 10', estimate)
        self.assertIn('result.bonusScore >= 20 && result.timingScore >= 10 * 100', view)
        self.assertIn('scoreValueView.setVisibility(reportable ? VISIBLE : GONE)', view)
        self.assertNotIn('addBreakdownRow("Timing"', view)
        self.assertNotIn('addBreakdownRow("Bonus"', view)
        self.assertIn('ScoreRevealPlan.value(', view)
        self.assertIn('counter.addUpdateListener', view)
        self.assertIn('score_result_pitch_accuracy', view)
        self.assertIn('score_result_melody_coverage', view)

    def test_sections_keep_host_advanced_options_and_callback_ownership(self):
        voice = (JAVA / 'ui/KantaMicVoiceScreen.java').read_text()
        self.assertIn('SECTION_NAMES = {"Input", "Hear", "Effects", "Scoring", "Advanced"}', voice)
        self.assertIn('private final LinearLayout[] sections = new LinearLayout[5]', voice)
        self.assertIn('public LinearLayout advancedSection()', voice)
        self.assertIn('addSection(0, micCard)', voice)
        self.assertIn('addSection(1, monitorCard)', voice)
        self.assertIn('addSection(2, effectsCard)', voice)
        self.assertIn('addSection(3, scoringCard)', voice)
        self.assertNotIn('content.post(', voice)
        self.assertNotIn('removeViewAt(', voice)
        self.assertIn('onScoringToggle(!scoringEnabled)', voice)
        self.assertNotIn('selectMode(name);', voice)
        self.assertIn('capturingInput && Float.isFinite(rms)', voice)
        self.assertIn('clipIndicator.setVisibility(GONE)', voice)


if __name__ == '__main__':
    unittest.main()
