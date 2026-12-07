"""PDF Songbooks uses the owner-supplied card UI without changing its flows."""
from pathlib import Path
from xml.etree import ElementTree
import re

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "apps/android/app/src/main"
HOST = MAIN / "java/ph/kanta/reborn/pdf/PdfSongbooks.java"
LAYOUT = MAIN / "res/layout/view_pdf_songbooks_redesigned.xml"
ITEM = MAIN / "res/layout/item_pdf_songbook_card.xml"
STRINGS = MAIN / "res/values/pdf_songbook_strings.xml"


def test_packaged_layouts_and_drawables_are_installed():
    assert LAYOUT.is_file()
    assert ITEM.is_file()
    for name in (
        "bg_badge_amber", "bg_badge_emerald", "bg_badge_rose",
        "bg_dashed_pdf_import", "bg_export_action_pill", "bg_remove_icon_btn",
        "bg_songbook_card", "ic_delete_outline", "ic_export_csv", "ic_export_pdf",
        "ic_info_outline", "ic_pdf_add", "ic_pdf_book",
    ):
        assert (MAIN / f"res/drawable/{name}.xml").is_file(), name


def test_library_inflates_cards_and_preserves_screen_and_export_handlers():
    source = HOST.read_text(encoding="utf-8")
    assert 'screen.setTag("kanta.screen.pdf-songbooks")' in source
    assert '"kanta.pdf-songbooks.back"' in source
    assert "R.layout.view_pdf_songbooks_redesigned" in source
    assert "R.layout.item_pdf_songbook_card" in source
    assert "R.id.btnAddPdfSongbook" in source
    assert "R.id.rvSavedPdfSongbooks" in source
    assert "R.id.layoutEmptySongbooks" in source
    assert "R.id.btnExportPrivateSongbook" in source
    assert "R.id.btnExportSongListCsv" in source
    # MainActivity still owns export(true/false); the new cards click those exact actions.
    assert "exportSection.accept(exportActions)" in source
    assert "legacy.performClick()" in source
    assert "pick()" in source
    assert "this::confirmRemoval" in source


def test_export_cards_are_the_only_export_ui_and_bind_the_legacy_rows():
    source = HOST.read_text(encoding="utf-8")
    # The redesigned library hosts the export cards; the legacy "Export your
    # song list" sheet must not render below it (duplicate export UI, 1031
    # device report). The legacy rows still exist, detached, as the cards'
    # click targets.
    assert "exportSection.accept(content)" not in source
    # The foldable section card is [heading row, content container]; the rows
    # are children of the content container, so the binding must descend into
    # it instead of clicking the heading row (which only folds the section).
    wire = source.split("private void wireExports", 1)[1].split(
        "private void bindExport", 1)[0]
    assert "card.getChildAt(1)" in wire
    assert "bindExport(library, R.id.btnExportPrivateSongbook, section, 0)" in wire
    assert "bindExport(library, R.id.btnExportSongListCsv, section, 1)" in wire


def test_filename_is_single_line_middle_ellipsized_and_remove_is_labelled():
    root = ElementTree.parse(ITEM).getroot()
    name = root.find(".//*[@{http://schemas.android.com/apk/res/android}id='@+id/tvPdfSongbookName']")
    android = "{http://schemas.android.com/apk/res/android}"
    assert name.attrib[android + "singleLine"] == "true"
    assert name.attrib[android + "ellipsize"] == "middle"
    remove = root.find(".//*[@{http://schemas.android.com/apk/res/android}id='@+id/btnRemovePdfSongbook']")
    assert remove.attrib[android + "contentDescription"].startswith("@string/")


def test_all_layout_copy_uses_string_resources():
    android = "{http://schemas.android.com/apk/res/android}"
    labels = ElementTree.parse(STRINGS).getroot()
    strings = {node.attrib["name"] for node in labels.findall("string")}
    strings.update({node.attrib["name"] for node in labels.findall("plurals")})
    
    for path in (LAYOUT, ITEM):
        for node in ElementTree.parse(path).getroot().iter():
            for attribute in ("text", "contentDescription"):
                value = node.attrib.get(android + attribute)
                if value is not None and not value.startswith("tools:"):
                    assert value.startswith("@string/"), (path.name, attribute, value)
                    assert value.removeprefix("@string/") in strings
