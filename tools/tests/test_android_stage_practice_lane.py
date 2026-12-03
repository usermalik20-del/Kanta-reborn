"""Source-level Stage lane contracts; device geometry is checked by RuntimeChecks."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


class StagePracticeLaneTests(unittest.TestCase):
    def test_shortcuts_removed_only_from_stage_controls(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        controls = activity.split('private StageControlsPanel makeStageControls(', 1)[1].split(
            'private Button addStageControl(', 1)[0]
        for tag in ('"queue"', '"browser-remote"', '"stop-party"'):
            self.assertNotIn(tag, controls)
        self.assertIn('R.string.stage_pitch_practice', controls)
        self.assertIn('R.string.stage_voice_coach', controls)
        self.assertIn('onQueue() { openPage("Queue"); }', activity)
        self.assertIn('private void openBrowserRemote()', activity)
        self.assertIn('session::stopParty', activity)

    def test_practice_reserves_stage_space_and_preserves_home_transport(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        assembly = activity.split('private void constructWindow(', 1)[1].split(
            'private void addStageChrome(', 1)[0]
        self.assertIn('stagePane.addView(stageLayers', assembly)
        self.assertIn('stageLayers.addView(stagePracticeHost', assembly)
        self.assertIn('stagePracticeHost.setTag("kanta.stage.practice.host")', assembly)
        self.assertIn('renderStagePractice()', activity.split('if ("Home".equals(tab)', 1)[1])
        practice = activity.split('private void renderStagePractice()', 1)[1].split(
            'private void renderLowerUtility()', 1)[0]
        self.assertIn('stagePracticeHost.addView(overlay', practice)
        meter = (JAVA / 'stage/PitchMeterView.java').read_text()
        self.assertIn('MeasureSpec.AT_MOST', meter)
        self.assertNotIn('Math.max(width, METER_WIDTH)', meter)
        self.assertIn('stagePresenter.detachPitchGameOverlay()', practice)
        self.assertIn('stagePresenter.detachLearningAssistantOverlay()', practice)
        self.assertNotIn('body.addView(overlay', practice)
        self.assertIn('isPracticeAccessory(lowerUtilityAccessory)) renderPanel()', activity)
        self.assertIn('if (isPracticeAccessory(lowerUtilityAccessory)) {\n      dismissAccessory();', activity)
        self.assertIn('homeScreen != null && homeScreen.getParent() == body', activity)
        self.assertNotIn('dp(300)', activity.split('private void renderLowerUtility()', 1)[1].split(
            'private void renderPanel()', 1)[0])

    def test_playback_timer_is_inset_above_up_next(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        self.assertIn('updateStagePlaybackTimeInsets(upNext)', activity)
        self.assertIn('params.bottomMargin = tickerHeight + gap', activity)
        self.assertIn('kanta.stage.up-next', activity)

    def test_practice_lane_blends_with_lyrics_without_opaque_card(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        self.assertIn('stagePracticeHost.setBackgroundColor(Color.TRANSPARENT)', activity)
        pitch = (JAVA / 'stage/PitchGameOverlay.java').read_text()
        coach = (JAVA / 'stage/LearningAssistantOverlay.java').read_text()
        self.assertIn('setBackgroundColor(Color.TRANSPARENT)', pitch)
        self.assertIn('setBackgroundColor(Color.TRANSPARENT)', coach)
        self.assertIn('setEllipsize(android.text.TextUtils.TruncateAt.END)', activity)

    def test_feedback_is_not_covered_by_dismiss_scrim(self):
        pitch = (JAVA / 'stage/PitchGameOverlay.java').read_text()
        coach = (JAVA / 'stage/LearningAssistantOverlay.java').read_text()
        for overlay in (pitch, coach):
            self.assertNotIn('closeButton.setOnClickListener', overlay)
            self.assertNotIn('topMargin = 400', overlay)
        runtime = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('hostBottom <= parentBottom', runtime)
        self.assertIn('hostLocation[1] >= lyricLocation[1]', runtime)
        self.assertIn('hostLocation[0] >= lyricLocation[0]', runtime)
        self.assertIn('hostRight <= lyricLocation[0] + lyrics.getWidth()', runtime)
        self.assertIn('hostBottom <= lyricLocation[1] + lyrics.getHeight()', runtime)
        self.assertIn('parentBottom - hostBottom == expectedInset', runtime)
        self.assertIn('params.bottomMargin == expectedInset', runtime)
        self.assertIn('Math.max((int) (density * 8), tickerHeight + (int) (density * 10))', runtime)
        self.assertIn('upNext.getMeasuredHeight()', runtime)
        self.assertIn('host.getParent() == lyrics.getParent().getParent()', runtime)
        self.assertNotIn('lyrics.getParent().getParent().getParent()', runtime)
        self.assertNotIn('density * 32', runtime)
        self.assertIn('Practice lane must stay bottom-anchored inside the visible Stage', runtime)
        self.assertIn('geometry.get()', runtime)

    def test_runtime_hierarchy_matches_persistent_layer_assembly(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        workspace = (JAVA / 'KantaWorkspace.java').read_text()
        self.assertIn('workspace.addPersistentLayer(stagePresenter)', activity)
        self.assertIn('stageLayers.addView(workspace,', activity)
        self.assertIn('stageLayers.addView(stagePracticeHost,', activity)
        persistent = workspace.split('public void addPersistentLayer(View persistent)', 1)[1].split(
            '/**', 1)[0]
        self.assertIn('addView(persistent, 0, params)', persistent)


if __name__ == '__main__':
    unittest.main()
