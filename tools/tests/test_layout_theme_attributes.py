"""Framework-only theme guard: res XML must not use bare ?attr/ theme references.

KANTA is built on the plain framework theme (KantaTheme parent
android:style/Theme.Material.NoActionBar) — no AppCompat/Material theme. However,
androidx.appcompat *resources* are merged into the package through the camera-view
dependency chain, so a bare `?attr/selectableItemBackground` binds to the AppCompat
attr in the merged resource table instead of the framework attr — and the KantaTheme
chain never sets a value for it. Inflating such a layout on device crashes the
process with UnsupportedOperationException ("Failed to resolve attribute"). That
happened in the ported owner redesign layouts (PDF Songbooks, Party Pads, Interlude
editor, Imports); the fix replaced the references with the static
@drawable/kanta_selectable_ripple.

This guard makes the failure visible at host-test time instead of on device:
1. No attribute value or element text in any res XML may be a bare ?attr/ reference.
   ?android:attr/ (framework attrs) is fine — the framework theme defines them.
2. The redesigned layouts keep touch feedback through the static ripple drawable.
"""
from pathlib import Path
from xml.etree import ElementTree
import re

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "apps/android/app/src/main/res"

BARE_ATTR_REF = re.compile(r"\?attr/")

REDESIGNED_LAYOUTS = (
    "res/layout/view_party_pads_redesigned.xml",
    "res/layout/view_pdf_songbooks_redesigned.xml",
    "res/layout/item_pdf_songbook_card.xml",
    "res/layout/view_interlude_editor_redesigned.xml",
    "res/layout/view_imports_tab_redesigned.xml",
)

class TestLayoutThemeAttributeGuard:
    def test_no_bare_theme_attr_references_in_res(self):
        violations = []
        for path in sorted(RES.glob("**/*.xml")):
            root = ElementTree.parse(path).getroot()
            for node in root.iter():
                for key, value in node.attrib.items():
                    if BARE_ATTR_REF.search(value):
                        violations.append(f"{path.name}: {key.split('}')[-1]}={value}")
                if node.text and BARE_ATTR_REF.search(node.text):
                    violations.append(f"{path.name}: <{node.tag.split('}')[-1]}> text={node.text.strip()}")
        assert not violations, (
            "Bare ?attr/ references crash under the framework-only KantaTheme when "
            "AppCompat attrs are merged from the camera-view dependency chain. "
            "Use ?android:attr/... or a static @drawable/. Violations:\n"
            + "\n".join(violations)
        )

    def test_redesigned_layouts_keep_static_ripple_feedback(self):
        for layout in REDESIGNED_LAYOUTS:
            content = (RES.parent / layout).read_text(encoding="utf-8")
            assert "@drawable/kanta_selectable_ripple" in content, (
                f"{layout} lost its selectable-foreground ripple; touch feedback is "
                "required on the redesigned card surfaces"
            )

    def test_ripple_drawable_is_theme_independent(self):
        root = ElementTree.parse(RES / "drawable/kanta_selectable_ripple.xml").getroot()
        assert root.tag.split("}")[-1] == "ripple"
        assert root.attrib, "ripple must declare a concrete color"
        for key, value in root.attrib.items():
            assert not BARE_ATTR_REF.search(value), (
                f"ripple {key} uses a theme attr ({value}); the drawable must stay "
                "theme-independent"
            )
