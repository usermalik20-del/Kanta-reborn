"""Batch 976: imports track actions (Reserve / Playlist / Remove), generated
keypad codes for every imported song, songbook PDF generation, the SoundFonts
page rename + SF2 import, and the lyric size slider with adaptive ghost fade.
"""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA / Path(*parts)).read_text(encoding='utf-8')


def test_import_track_rows_offer_reserve_playlist_remove():
    activity = src('MainActivity.java')
    page = activity.split('private void importsPage()', 1)[1].split('private void showSourceTracks(', 1)[0]
    for tag in ('kanta.imports.reserve-track.', 'kanta.imports.playlist-track.',
                'kanta.imports.remove-track.'):
        assert tag in page
    assert 'session.reserve(track, session.singer)' in page
    assert 'offerAddToPlaylist(track)' in page
    # The row shows the keypad number so the sung and dialed identity agree.
    assert 'track.code + "  " + track.title' in page
    # Playlist menu: default playlist, existing customs, or a fresh named one.
    helper = activity.split('private void offerAddToPlaylist(Song song)', 1)[1].split('\n  }', 1)[0]
    assert 'Default playlist' in helper
    assert 'New playlist…' in helper
    assert 'namePlaylist(song)' in helper
    assert 'session.addToPlaylist(setId, song, this::showPlaylistResult)' in helper


def test_generated_codes_are_permanent_and_keypad_works_everywhere():
    repo = src('LibraryRepository.java')
    # New isolated imports claim a generated code instead of shipping code-less.
    block = repo.split(
        'int previousNumber = existing == null ? -1 : SongCodes.number(existing.code);', 1)[1] \
        .split('if (isolated)', 1)[0]
    assert 'SongCodes.claimGenerated(codes, SongCodes.FIRST_GENERATED)' in block
    assert 'isolated ? ""' not in repo
    # Rows imported by older builds are backfilled on load and persist.
    load = repo.split('JSONArray collections = root.optJSONArray("sets");', 1)[0]
    assert 'int generated = SongCodes.claimGenerated(codeBits, nextCode)' in load
    # Numeric keypad search is no longer gated to the Default Library.
    activity = src('MainActivity.java')
    assert 'boolean numeric = SongCodes.isDigits(requested);' in activity
    assert 'defaultSourceActive() && SongCodes.isDigits' not in activity


def test_songbook_pdf_generation_flow():
    activity = src('MainActivity.java')
    assert 'kanta.imports.songbook.' in activity
    assert 'offerGenerateSongbook(source)' in activity
    assert 'Add to KANTA Songbook' in activity
    assert 'Download PDF' in activity
    assert 'ph.kanta.reborn.core.SongbookPdf.build(source.name, source.tracks)' in activity
    assert 'pdfSongbooks.addGenerated(source.name, captured' in activity
    assert 'startActivityForResult(intent, SONGBOOK_PDF)' in activity
    result = activity.split('if (request == SONGBOOK_PDF)', 1)[1].split('}', 1)[0]
    assert 'writeSongbookPdf(data.getData());' in result
    writer = src('core/SongbookPdf.java')
    for marker in ('song.code', 'song.title', 'song.artist', '/Type /Page',
                   'Helvetica-Bold', '%%EOF'):
        assert marker in writer
    store = src('pdf/PdfSongbookStore.java')
    assert 'File addGenerated(String displayName, byte[] bytes)' in store
    host = src('pdf/PdfSongbooks.java')
    assert 'public void addGenerated(String name, byte[] bytes' in host


def test_soundfonts_page_rename_and_import():
    strings = (ROOT / 'apps/android/app/src/main/res/values/menu_strings.xml').read_text()
    assert '<string name="menu_presets">SoundFonts</string>' in strings
    activity = src('MainActivity.java')
    # The page offers an in-place SF2 import, not just downloads.
    page = activity.split('private void mySet()', 1)[1].split('private void songbookExports(', 1)[0]
    assert '+ Import SoundFont' in page
    assert 'chooseSoundFontFile()' in page
    assert 'IMPORT_SOURCE_SOUNDFONT' in activity
    assert 'session.importSoundFontFile(data.getData());' in activity
    controller = src('SessionController.java')
    assert 'void importSoundFontFile(Uri uri)' in controller
    assert 'repository.importSoundFontFile(uri)' in controller
    repo = src('LibraryRepository.java')
    assert 'ImportOutcome importSoundFontFile(Uri uri)' in repo
    # No user-facing "Presets" label remains.
    for res in (ROOT / 'apps/android/app/src/main/res/values').glob('*.xml'):
        assert 'Presets' not in res.read_text(encoding='utf-8'), res.name


def test_lyric_size_slider_and_adaptive_ghost_fade():
    activity = src('MainActivity.java')
    # Owner request (2026-12-17): presets are replaced by one free slider,
    # 20%..200% in 5% steps, default 60%, with a live mini stage preview.
    assert 'pillGroup("kanta.lyrics.size"' not in activity
    assert 'LYRIC_SIZE_PRESETS' not in activity
    slider = activity.split('size.setTag("kanta.lyrics.size")', 1)[1].split('target.addView(size);', 1)[0]
    assert 'size.setMax(36)' in slider
    assert 'int percent = 20 + 5 * value;' in slider
    assert 'session.lyricSize(percent / 100f);' in slider
    assert 'refreshVisualsPreview()' in slider
    # The mini stage preview mirrors the same user scale.
    assert 'preview.setLyricLines(currentLine, nextLine, fonts.typeface(), session.lyricScale);' in activity
    # Both renderers end the ghost dissolve inside the line's own life, so
    # fast songs never show two pairs at once.
    for name in ('StageView.java', 'stage/LyricStage.java'):
        source = src(name)
        assert 'fadeMs = remaining <= 0 ? 80L : Math.min(LINE_FADE_MS, Math.max(80L, remaining * 3 / 5));' in source, name
        assert 'if (fadeAge >= fadeMs) {' in source, name
        assert 'float fadeIn = fadeAge < fadeMs ? fadeAge / (float) fadeMs : 1f;' in source, name


def test_font_grid_replaces_named_chips():
    activity = src('MainActivity.java')
    chips = activity.split('private void addLyricsFontChips(', 1)[1].split('\n  }', 1)[0]
    assert 'kanta.lyrics.font.default' in chips
    assert 'kanta.lyrics.font.grid.' in chips
    assert 'fonts.bundledFonts()' in chips
    assert 'chip.setTypeface(face)' in chips
    # Every previously named chip face is gone from the UI id table.
    for removed in ('anton-regular', 'sora-regular', 'vt323-regular', 'lora-regular'):
        assert 'kanta-font://' + removed not in activity
    bundled = src('font/BundledLyricFonts.java')
    for removed in ('anton', 'sora', 'vt323', 'lora'):
        assert f'"{removed}-' not in bundled
