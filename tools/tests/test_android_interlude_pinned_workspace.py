"""Contracts for the Interlude-first pinned preview workspace."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


class InterludePinnedWorkspaceTests(unittest.TestCase):
    def test_workspace_pins_preview_rail_and_single_scroller(self):
        source = (JAVA / 'ui/InterludeEditorWorkspace.java').read_text()
        self.assertIn('kanta.interlude.preview.pinned', source)
        self.assertIn('kanta.interlude.panel.rail', source)
        self.assertNotIn('HorizontalScrollView', source)
        self.assertIn('kanta.interlude.panel.scroll', source)
        self.assertIn('listener.buildPanel(selectedPanel,', source)
        self.assertIn('listener.onPreviewReady(preview)', source)
        self.assertIn('chip.setTag("kanta.interlude.panel." + key)', source)
        self.assertEqual(source.count('new MiniStagePreview(context)'), 1)

    def test_intermission_uses_sibling_host_not_global_page_scroll(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        window = activity.split('private void constructWindow', 1)[1].split(
            'private void addStageChrome', 1)[0]
        self.assertIn('editorHost.setTag("kanta.editor.fixed-host")', window)
        self.assertIn('utilityContent.addView(editorHost', window)
        render = activity.split('private void render()', 1)[1].split(
            'private boolean showsPrimaryStage()', 1)[0]
        intermission_branch = render.split('if (pinnedInterlude || pinnedQueue)', 1)[1].split(
            '} else {', 1)[0]
        self.assertNotIn('queueViewport.addView(body', intermission_branch)
        self.assertIn('Intermission is rendered in editorHost', render)
        loop = activity.split('private void loop()', 1)[1].split(
            'private void partyPadsPage()', 1)[0]
        self.assertIn('interludeEditorWorkspace();', loop)
        workspace = activity.split('private void interludeEditorWorkspace()', 1)[1].split(
            'private void intermissionEditors()', 1)[0]
        self.assertIn('new InterludeEditorWorkspace', workspace)
        self.assertNotIn('new MiniStagePreview', workspace)

    def test_explicit_panels_preserve_existing_control_actions(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        controls = activity.split('private void addInterludeVisualControls(LinearLayout root,', 1)[1].split(
            'private String interludeSizeLabel', 1)[0]
        for panel in ('MESSAGE', 'MEDIA', 'TYPE', 'MOTION', 'OVERLAYS', 'TIMER', 'MUSIC'):
            self.assertIn('InterludeEditorWorkspace.' + panel, controls)
        for marker in ('session.setInterludeText(edited.toString())',
                       'addQuickMessageChips(target, message)',
                       'kanta.visuals.interlude.image.add',
                       'kanta.visuals.interlude.video.add',
                       'chooseLyricFont()',
                       'session.setInterludeTimerSeconds('):
            self.assertIn(marker, controls)

    def test_redesigned_media_slots_keep_runtime_contract_tags(self):
        # The ported media slots replaced the code-built add/remove buttons; the
        # emulator runtime checks look the controls up by the original tags, so
        # the live workspace (not just the legacy path) must carry them.
        workspace = (JAVA / 'ui/InterludeEditorWorkspace.java').read_text()
        for line in (
                'btnActionMediaImage.setTag("kanta.visuals.interlude.image.add")',
                'btnClearMediaImage.setTag("kanta.visuals.interlude.image.remove")',
                'btnActionMediaVideo.setTag("kanta.visuals.interlude.video.add")',
                'btnClearMediaVideo.setTag("kanta.visuals.interlude.video.remove")'):
            self.assertIn(line, workspace)

    def test_workspace_is_presentation_only(self):
        source = (JAVA / 'ui/InterludeEditorWorkspace.java').read_text()
        self.assertNotIn('SessionController', source)
        self.assertNotIn('MicrophoneInput', source)
        self.assertNotIn('StagePresenter', source)


if __name__ == '__main__':
    unittest.main()
