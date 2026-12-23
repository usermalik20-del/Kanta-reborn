"""Owner-supplied menu redesigns: Party Pads, Interlude editor, and SoundFonts.

Party Pads and the Interlude editor inflate the owner layouts verbatim; the
SoundFonts redesign is reproduced in code (its mockup layout is static and cannot
carry the dynamic bank list or the runtime-pinned button text). The PDF Songbooks
redesign is pinned by test_pdf_songbooks_ui_upgrade.py. This file also pins the
shared wiring fact both layout ports depend on: ConstraintLayout is available and
AppCompat is deliberately excluded from the classpath.
"""
from pathlib import Path
from xml.etree import ElementTree
import re

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "apps/android/app/src/main"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def parse(path):
    return ElementTree.parse(MAIN / path).getroot()


def ids(root):
    out = set()
    for node in root.iter():
        raw = node.attrib.get(ANDROID + "id", "")
        for prefix in ("@+id/", "@id/", "?id/"):
            if raw.startswith(prefix):
                raw = raw[len(prefix):]
        if raw:
            out.add(raw)
    return out


class TestPartyPadsRedesignTests:
    def test_grid_layout_and_drawables_installed(self):
        layout = MAIN / "res/layout/view_party_pads_redesigned.xml"
        assert layout.is_file()
        root = parse("res/layout/view_party_pads_redesigned.xml")
        found = ids(root)
        for token in (
            "seekPartyVolume", "tvPartyVolumePercent", "btnStopAllPartyAudio",
            "btnAddPartyClip", "padTilePadApplause", "btnAssignPadApplause",
            "tvSubPadApplause", "btnResetPadApplause", "padTilePadSadTrombone",
            "btnResetPadSadTrombone",
        ):
            assert any(token in i for i in found), token
        for name in (
            "bg_mixer_card", "bg_pad_tile_cyan", "bg_pad_tile_slate",
            "bg_stop_all_button", "bg_add_clip_button", "bg_pad_corner_chip",
            "ic_pad_applause", "ic_pad_trombone",
            "ic_tune_assign", "ic_stop_square", "ic_playlist_add", "ic_info_outline",
        ):
            assert (MAIN / f"res/drawable/{name}.xml").is_file(), name

    def test_all_pad_tiles_have_trigger_assign_reset(self):
        root = parse("res/layout/view_party_pads_redesigned.xml")
        found = {i for i in ids(root) if i}
        for suffix in ("Applause", "Cheering", "DrumRoll", "AirHorn",
                       "Laughter", "TaDa", "Ding", "SadTrombone"):
            assert f"padTilePad{suffix}" in found, suffix
            assert f"btnAssignPad{suffix}" in found, suffix
            assert f"btnResetPad{suffix}" in found, suffix
            assert f"tvSubPad{suffix}" in found, suffix

    def test_pad_trigger_is_button_mounted_over_tile(self):
        # The emulator runtime checks assert the pad trigger is an
        # android.widget.Button; the redesigned tile is a ConstraintLayout, so
        # the trigger must be a Button added over the tile and carry the
        # contract tag (tagging the tile itself fails the runtime check).
        activity = (MAIN / "java/ph/kanta/reborn/MainActivity.java").read_text()
        pads = activity.split("private void partyPadsPage()", 1)[1].split(
            "private Button partyPadTrigger", 1)[0]
        assert 'trigger.setTag("kanta.party-pad.trigger." + slot)' in pads
        assert ".addView(trigger, new ConstraintLayout.LayoutParams(" in pads
        assert "session.triggerPad(slot)" in pads
        # The redesigned mixer controls are not Buttons: the Add-clip control is
        # a LinearLayout card and the per-pad Assign chips are ImageButtons.
        # Declaring them Button throws a ClassCastException when the page opens.
        assert "View importClip = layout.findViewById(R.id.btnAddPartyClip);" in pads
        assert "ImageButton assign = layout.findViewById(assignIds[i]);" in pads
        assert "List<ImageButton> partyPadAssign" in activity

    def test_overlay_trigger_paints_no_label_and_corner_controls_reach_touch(self):
        # The full-tile trigger is a transparent overlay. The legacy
        # "label on the trigger" behavior drew the pad name a second time in
        # the tile center, and as the top-most child the trigger also swallowed
        # the touches the per-pad Assign/Reset chips need (1031 device report).
        activity = (MAIN / "java/ph/kanta/reborn/MainActivity.java").read_text()
        pads = activity.split("private void partyPadsPage()", 1)[1].split(
            "private Button partyPadTrigger", 1)[0]
        refresh = activity.split("private void refreshPartyPadControls()", 1)[1].split(
            "private void showIntermissionGuide", 1)[0]
        assert "refreshPartyPadTrigger(partyPadTriggers.get(slot), slot, false)" in refresh
        assert "assign.bringToFront()" in pads
        assert "reset.bringToFront()" in pads

    def test_activity_wires_grid_and_preserves_tags(self):
        activity = (MAIN / "java/ph/kanta/reborn/MainActivity.java").read_text()
        pads = activity.split("private void partyPadsPage()", 1)[1].split(
            "private Button partyPadTrigger", 1)[0]
        assert "R.layout.view_party_pads_redesigned" in pads
        for call in ("session.triggerPad(slot)", "session.assignPad(slot, song)",
                     "session.resetPad(slot)", "session.partyVolumes("):
            assert call in pads, call
        for tag in ('setTag("kanta.party-pads")', '"kanta.party-pad.trigger."',
                    '"kanta.party-pad.assign."', '"kanta.party-pad.reset."'):
            assert tag in pads, tag


class TestInterludeEditorRedesignTests:
    def test_redesigned_layout_and_media_slots(self):
        layout = MAIN / "res/layout/view_interlude_editor_redesigned.xml"
        assert layout.is_file()
        root = parse("res/layout/view_interlude_editor_redesigned.xml")
        found = {i for i in ids(root) if i}
        for token in (
            "interludePreviewContainer", "interludePanelContainer",
            "panelSectionMedia", "interludePanelDynamic",
            "tvMediaImageTitle", "btnActionMediaImage", "btnClearMediaImage",
            "tvMediaVideoTitle", "btnActionMediaVideo", "btnClearMediaVideo",
        ):
            assert any(token in i for i in found), token
        # Every rail tab has an icon and a label. Five tabs: Media/Type folded
        # into Message, Timer into Music.
        for tab in ("Message", "Music", "Motion", "Overlays", "Lyrics"):
            assert f"tabInterlude{tab}" in found, tab
        for tab in ("Media", "Type", "Timer"):
            assert f"tabInterlude{tab}" not in found, tab

    def test_workspace_mounts_preview_and_static_dynamic_host(self):
        source = (MAIN / "java/ph/kanta/reborn/ui/InterludeEditorWorkspace.java").read_text()
        assert 'setTag("kanta.screen.interlude-workspace")' in source
        assert 'setTag("kanta.interlude.preview.pinned")' in source
        assert 'setTag("kanta.interlude.panel.rail")' in source
        assert 'setTag("kanta.interlude.panel.scroll")' in source
        assert "R.layout.view_interlude_editor_redesigned" in source
        assert "R.id.interludePanelDynamic" in source
        assert "listener.onMediaAction(" in source
        for action in ("ACTION_ADD_IMAGE", "ACTION_REMOVE_IMAGE",
                       "ACTION_ADD_VIDEO", "ACTION_REMOVE_VIDEO"):
            assert action in source, action

    def test_rail_marker_lives_on_the_chip_row_not_a_dummy_view(self):
        # A standalone placeholder View was added to the workspace's weighted
        # column to carry the "panel.rail" tag. On the owner's device it
        # measured full column height, the weighted scroll was left a negative
        # share (clamped to 0), and the whole Interlude page rendered blank
        # behind the header (1031/1032 reports, confirmed via live view dump:
        # scroll 0,349-1096,349 with its 2093px content, dummy View
        # 0,349-1096,2695). The marker must stay on a real laid-out view.
        source = (MAIN / "java/ph/kanta/reborn/ui/InterludeEditorWorkspace.java").read_text()
        assert "new View(context)" not in source
        assert "rail.setTag(\"kanta.interlude.panel.rail\")" in source
        assert "firstChip.getParent()" in source

    def test_panel_container_stacks_media_and_dynamic_vertically(self):
        # The Media panel keeps the static drop-zone slots visible above the
        # detail controls: a FrameLayout container stacked the two on top of
        # each other and hid the slots (1031 device report).
        root = parse("res/layout/view_interlude_editor_redesigned.xml")
        panel = root.find(".//*[@{http://schemas.android.com/apk/res/android}id='@+id/interludePanelContainer']")
        assert panel is not None
        assert panel.tag == "LinearLayout", panel.tag
        assert panel.attrib[ANDROID + "orientation"] == "vertical"

    def test_pinned_preview_fills_its_container(self):
        # MiniStagePreview has no intrinsic size: without explicit match_parent
        # params it measures to zero and the pinned monitor renders as an empty
        # frame (the old code-built workspace passed an explicit 160dp height).
        source = (MAIN / "java/ph/kanta/reborn/ui/InterludeEditorWorkspace.java").read_text()
        assert "interludePreviewContainer.addView(preview, new FrameLayout.LayoutParams(" in source
        assert "LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT" in source

    def test_activity_handles_media_actions_and_detail_controls(self):
        activity = (MAIN / "java/ph/kanta/reborn/MainActivity.java").read_text()
        workspace = activity.split("private void interludeEditorWorkspace()", 1)[1].split(
            "private void addInterludeMusicControls(", 1)[0]
        assert "onMediaAction" in workspace
        assert "InterludeEditorWorkspace.MESSAGE.equals(panel)) addThemePresetBar" in workspace
        assert "INTERLUDE_IMAGE" in workspace and "INTERLUDE_VIDEO" in workspace
        assert "refreshInterludeWorkspaceMedia" in activity


class TestClasspathContract:
    def test_constraintlayout_present_without_appcompat(self):
        gradle = (ROOT / "apps/android/app/build.gradle").read_text()
        assert "androidx.constraintlayout:constraintlayout" in gradle
        block = gradle.split("androidx.constraintlayout:constraintlayout", 1)[1].split("}", 1)[0]
        assert "exclude group: 'androidx.appcompat'" in block, (
            "AppCompat on the classpath activates AppCompat lint checks across the "
            "codebase; the redesign layouts must not reintroduce it")

    def test_no_appcompat_references(self):
        java = MAIN / "java"
        for path in java.rglob("*.java"):
            text = path.read_text()
            assert "androidx.appcompat" not in text, path.name
        styles = (MAIN / "res/values/styles.xml").read_text()
        assert "Theme.AppCompat" not in styles


class TestSoundFontsRedesignTests:
    def _my_set(self):
        activity = (MAIN / "java/ph/kanta/reborn/MainActivity.java").read_text()
        return activity.split("private void mySet()", 1)[1].split(
            "private void chooseSoundFontFile", 1)[0]

    def test_redesigned_active_engine_and_pack_cards(self):
        block = self._my_set()
        assert "R.drawable.bg_active_soundfont_card" in block
        assert 'soundFontSectionLabel("MY SOUNDFONTS")' in block
        assert 'soundFontSectionLabel("RECOMMENDED")' in block
        assert "soundFontPackCard(" in block
        assert "R.drawable.ic_shield_check" in block
        # The owner redesign is reproduced in code; the static mockup layout
        # cannot carry the dynamic bank list or the runtime-pinned button text.
        assert not (MAIN / "res/layout/view_soundfonts_redesigned.xml").is_file()

    def test_contract_buttons_and_behavior_preserved(self):
        block = self._my_set()
        assert '"+ Import SoundFont"' in block
        assert '"Download FluidR3 GM (~148 MB)"' in block
        assert 'menuAction("Use"' in block
        assert 'menuAction("Remove"' in block
        for m in ("session.selectSoundFont", "session.deleteSoundFont",
                  "downloadFluidR3GM", "downloadMuseScoreGeneral", "downloadSGMv201"):
            assert m in block, m


if __name__ == "__main__":
    import sys
    import unittest
    suite = unittest.defaultTestLoader.loadTestsFromModule(
        __import__("test_menu_ui_redesigns"))
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    sys.exit(0 if result.wasSuccessful() else 1)
