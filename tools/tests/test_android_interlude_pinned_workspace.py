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
            'private void addInterludeMusicControls(', 1)[0]
        self.assertIn('new InterludeEditorWorkspace', workspace)
        self.assertNotIn('new MiniStagePreview', workspace)

    def test_explicit_panels_preserve_existing_control_actions(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        controls = activity.split('private void addInterludeVisualControls(LinearLayout root,', 1)[1].split(
            'private String interludeSizeLabel', 1)[0]
        # Five panels: the former Media/Type tabs live on MESSAGE and the
        # former Timer tab on MUSIC.
        for panel in ('MESSAGE', 'MOTION', 'OVERLAYS', 'MUSIC'):
            self.assertIn('InterludeEditorWorkspace.' + panel, controls)
        for panel in ('MEDIA', 'TYPE', 'TIMER'):
            self.assertNotIn('InterludeEditorWorkspace.' + panel, controls)
        for marker in ('session.setInterludeText(edited.toString())',
                       'addQuickMessageChips(target, message)',
                       'chooseLyricFont()',
                       'session.setInterludeTimerSeconds('):
            self.assertIn(marker, controls)
        # Image/video add+remove tags moved to the workspace's pinned slots.
        workspace = (JAVA / 'ui/InterludeEditorWorkspace.java').read_text()
        for marker in ('kanta.visuals.interlude.image.add', 'kanta.visuals.interlude.video.add',
                       'kanta.visuals.interlude.image.remove', 'kanta.visuals.interlude.video.remove'):
            self.assertIn(marker, workspace)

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

    def test_panel_switch_clears_previous_panel_content(self):
        # Regression: every tab must show only its own controls. buildPanel()
        # appends into the shared interludePanelDynamic container, so setPanel()
        # must clear it before building the next panel; without the clear the
        # previously built panels stayed stacked (all tabs showed one panel).
        source = (JAVA / 'ui/InterludeEditorWorkspace.java').read_text()
        set_panel = source.split('public void setPanel(', 1)[1].split(
            'private void saveCurrentScrollPosition()', 1)[0]
        self.assertIn('interludePanelDynamic.removeAllViews()', set_panel)
        self.assertLess(set_panel.index('interludePanelDynamic.removeAllViews()'),
                        set_panel.index('listener.buildPanel(normalized, interludePanelDynamic)'))
        # The clear must hit only the dynamic panel host: panelSectionMedia holds
        # the static media slot cards inflated from XML, so it must never be emptied.
        visibility = source.split('private void updatePanelVisibility(', 1)[1].split(
            'private void updateChipStyles(', 1)[0]
        self.assertNotIn('removeAllViews', visibility)


if __name__ == '__main__':
    unittest.main()
