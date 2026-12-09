from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def test_sources_persist_as_exclusive_partition():
    source = (JAVA / 'LibraryRepository.java').read_text()
    assert 'root.put("activeSourceId", activeSourceId)' in source
    assert '.put("sourceId", sourceOf(s))' in source
    assert 'root.optString("activeSourceId", MusicSource.DEFAULT)' in source
    assert 'if (sourceOf(song).equals(activeSourceId)) active.add(song)' in source
    assert 'sourceOf(s).equals(activeSourceId)' in source
    assert 'if (sourceOf(song).equals(activeSourceId)) available.add(song.id)' in source
    # The Default Library is removable like any album: removing it sets the
    # removal flag (its card stays gone).
    assert 'if (!MusicSource.DEFAULT.equals(id) && !sources.containsKey(id))' in source
    assert 'if (MusicSource.DEFAULT.equals(id)) defaultLibraryRemoved = true;' in source
    assert 'root.put("defaultLibraryRemoved", defaultLibraryRemoved)' in source
    assert 'root.optBoolean("defaultLibraryRemoved", false)' in source
    # Established behavior (MusicSourceChecks pins this on the emulator): removing an
    # ACTIVE album restores the Default Library; only when the owner removed the
    # Default Library does the next remaining album take over.
    assert 'if (!defaultLibraryRemoved) {\n        activeSourceId = MusicSource.DEFAULT;' in source
    # The user's metadata cap raised the persisted library ceiling from 16 to 64 MiB
    # — on BOTH sides, so a saved 16-64 MiB library still loads.
    assert 'if (encoded.length > 64 * 1024 * 1024)' in source
    assert '> 64 * 1024 * 1024) throw new IOException("Saved library is too large");' in source


def test_default_library_is_removable_from_imports_page():
    source = (JAVA / 'MainActivity.java').read_text()
    page = source.split('private void importsPage()', 1)[1].split('private void selectMainMenu', 1)[0]
    # Every album card — including the Default Library — offers Remove.
    assert 'boolean isDefault = source.sourceType == MusicSource.SourceType.DEFAULT;' in page
    assert 'This removes every song in your Default Library from KANTA.' in page
    controller = (JAVA / 'SessionController.java').read_text()
    switch = controller.split('private void changeMusicSource(', 1)[1].split('void importMusicSource(', 1)[0]
    assert 'MusicSource.DEFAULT.equals(id)) return' not in switch
    assert 'Default Library removed.' in switch


def test_imports_keep_filename_index_and_source_local_duplicates():
    source = (JAVA / 'LibraryRepository.java').read_text()
    assert 'String id = isolated ? hash + "-" + importingSourceId : hash;' in source
    # Every imported song carries a keypad number: a numbered song keeps its
    # own code, everything else claims the next generated one (persisted).
    assert 'SongCodes.claimGenerated(codes, SongCodes.FIRST_GENERATED)' in source
    assert 'int generated = SongCodes.claimGenerated(codeBits, nextCode)' in source
    assert 'if (isolated) { title = baseName; artist = ""; }' in source
    assert '!MusicSource.DEFAULT.equals(sourceOf(song))) continue' in source
    assert 'folder ? UUID.randomUUID().toString() : "INDIVIDUAL"' in source
    assert 'result = importBatch(files, cancellation)' in source
    assert 'oldSources = new HashMap<>(songSources)' in source
    assert 'songSources.putAll(oldSources)' in source


def test_switch_invalidates_playback_and_blocks_stale_reservations():
    source = (JAVA / 'SessionController.java').read_text()
    switch = source.split('private void changeMusicSource(', 1)[1].split('void importMusicSource(', 1)[0]
    assert switch.index('switchingSource = true') < switch.index('queue.clear()') < switch.index('stop();')
    assert 'played.clear()' in switch
    assert 'repository.activateSource(id)' in switch
    assert 'songs = loaded; savedSets = sets; switchingSource = false' in switch
    assert 'if (switchingSource || !songs.contains(entry.song)) return;' in source
    assert 'switchingSource || song.id.equals(removingSong)' in source


def test_imports_dock_and_picker_contract():
    source = (JAVA / 'MainActivity.java').read_text()
    assert 'new String[] {"Home", "Imports", PDF_SONGBOOKS, "Queue", "More"}' in source
    assert 'case "Imports":\n        importsPage();' in source
    assert 'R.string.nav_imports' in source
    for tag in ['kanta.imports.page', 'kanta.imports.folder', 'kanta.imports.files',
                'kanta.imports.card.', 'kanta.imports.loaded.', 'kanta.imports.tracks.',
                'kanta.imports.remove.', 'kanta.imports.remove-track.']:
        assert tag in source
    page = source.split('private void importsPage()', 1)[1].split('private void selectMainMenu', 1)[0]
    assert 'Intent.ACTION_OPEN_DOCUMENT_TREE' in page
    assert 'Intent.ACTION_OPEN_DOCUMENT' in page
    assert 'Intent.EXTRA_ALLOW_MULTIPLE, true' in page
    assert 'else view.setChecked(true)' in page
    # Imported albums carry generated keypad numbers, so code search works on
    # every source; the pool is already the active album.
    assert 'boolean numeric = SongCodes.isDigits(requested);' in source
    home = (JAVA / 'ui/HomeScreen.java').read_text()
    assert 'song.code.isEmpty() ? "" : song.code + " · "' in home


def test_runtime_gate_covers_source_lifecycle():
    tests = ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn'
    runtime = (tests / 'RuntimeChecks.java').read_text()
    assert 'MusicSourceChecks.run(getTargetContext())' in runtime
    assert 'new String[] {"Home", "Imports", "PDF Songbooks", "Queue", "More"}' in runtime
    checks = (tests / 'MusicSourceChecks.java').read_text()
    for operation in ['repository.load()', 'repository.activateSource(folder.id)',
                      'repository.deleteSource(folder.id)', 'repository.deleteSong(',
                      '"Cancelled", true, () -> true']:
        assert operation in checks



def test_all_rejected_new_source_import_is_removed_but_partial_success_is_kept():
    source = (JAVA / "LibraryRepository.java").read_text()
    block = source.split("ImportBatchResult importSource(", 1)[1].split("void deleteSource(", 1)[0]
    assert "result = importBatch(files, cancellation);" in block
    assert "if (created && !hasSongsInSource(id))" in block
    assert "MusicSource empty = sources.remove(id);" in block
    assert "persist();" in block
    assert "if (empty != null) sources.put(id, empty);" in block
    assert "private boolean hasSongsInSource(String id)" in source

    checks = (ROOT / "apps/android/app/src/androidTest/java/ph/kanta/reborn/MusicSourceChecks.java").read_text()
    assert 'FixtureProvider.file("bad")' in checks
    assert "All-rejected folder import left an empty source" in checks
    assert "Partial import must retain the album with its imported track" in checks
