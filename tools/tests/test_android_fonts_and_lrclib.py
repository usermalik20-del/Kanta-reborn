"""Source guards only. Decoder, JSON and LRC execution require Android/Java runners."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


class FontContractTests(unittest.TestCase):
    def test_loading_is_bounded_and_falls_back(self):
        source = (JAVA / 'font/FontStore.java').read_text()
        # One serial worker keeps provider I/O ordered; the queue must be
        # unbounded so a user select() is never rejected while previews are
        # pending (a rejected select silently reset the saved font and left
        # the stage preview unchanged).
        self.assertIn('new LinkedBlockingQueue<Runnable>()', source)
        self.assertNotIn('ArrayBlockingQueue', source)
        self.assertIn('new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,', source)
        # Bundled faces are cached so chips, picker rows and the renderers
        # share one decoded instance instead of re-reading assets.
        self.assertIn('BUNDLED_CACHE', source)
        self.assertIn('synchronized (BUNDLED_CACHE)', source)
        self.assertEqual(source.count('Typeface cached = cachedBundled(uri)'), 2)
        self.assertIn('copied > MAX_FONT_BYTES', source)
        self.assertIn('java.io.IOException | RuntimeException', source)
        self.assertIn('if (temporary != null) temporary.delete()', source)
        self.assertIn('generation != selectionGeneration', source)
        self.assertIn('String saved = settings.getLyricFont()', source)
        self.assertIn('new Typeface.Builder(temporary).build()', source)
        self.assertNotIn('Typeface.createFromFile(', source)
        self.assertIn('settings.setLyricFont(', source)

    def test_both_lyric_renderers_consume_cached_face(self):
        for name in ('StageView.java', 'stage/LyricStage.java'):
            source = (JAVA / name).read_text()
            with self.subTest(name=name):
                self.assertIn('Typeface selected = fontStore.typeface()', source)
                self.assertNotIn('createFromFile', source)
                self.assertNotIn('openInputStream', source)
        self.assertIn('cachedWidth = -1', (JAVA / 'StageView.java').read_text())
        source = (JAVA / 'stage/LyricStage.java').read_text()
        # The renderer derives every face from the single FontStore-cached
        # typeface (bold via create), never a per-line file decode.
        self.assertIn('Typeface selected = fontStore.typeface();', source)
        self.assertIn('activePaint.setTypeface(face)', source)
        self.assertIn('upcomingPaint.setTypeface(face)', source)

    def test_font_import_is_plain_file_picker(self):
        import json
        import re
        activity = (JAVA / 'MainActivity.java').read_text()
        # The bundled grid already lists every built-in face, so the import
        # path is a plain file picker: no in-app font list on it.
        chooser = activity.split('private void chooseLyricFont()', 1)[1].split('\n  }', 1)[0]
        self.assertIn('Intent.ACTION_OPEN_DOCUMENT', chooser)
        self.assertIn('FLAG_GRANT_PERSISTABLE_URI_PERMISSION', chooser)
        self.assertIn('startActivityForResult(picker, IMPORT_LYRIC_FONT)', chooser)
        self.assertNotIn('KantaFontPicker', activity)
        self.assertNotIn('showLyricFontOptions', activity)
        self.assertNotIn('chooseCustomLyricFont', activity)
        # The picked file keeps its grant (the saved font must survive a
        # restart) and is applied through the shared FontStore on the spot.
        result = activity.split('else if (request == IMPORT_LYRIC_FONT', 1)[1].split('else if (request == VOICE)', 1)[0]
        self.assertIn('takePersistableUriPermission(font', result)
        self.assertIn('fonts.select(font, success ->', result)
        self.assertIn('noteLyricsFontChanged()', result)
        self.assertNotIn('FLAG_GRANT_WRITE_URI_PERMISSION', result)
        # The grid's import chip and the interlude font button reach the same import.
        self.assertIn('() -> chooseLyricFont()', activity)
        self.assertIn('kanta.visuals.interlude.font', activity)
        # Selecting a font refreshes the shared stage preview immediately.
        note = activity.split('private void noteLyricsFontChanged()', 1)[1].split('\n  }', 1)[0]
        self.assertIn('refreshVisualsPreview()', note)
        # The mini preview must reset to the built-in face on a default
        # selection instead of keeping the previous font (stale preview).
        preview = (JAVA / 'ui/MiniStagePreview.java').read_text()
        self.assertEqual(
            preview.count('baseFace = typeface == null ? Typeface.DEFAULT_BOLD : typeface'), 2)
        # Restoration guard: every PROVENANCE.json family ships its ttf + OFL
        # license, and every bundled option in code resolves to a real asset.
        provenance = json.loads(
            (ROOT / 'apps/android/app/src/main/assets/lyric-fonts/PROVENANCE.json').read_text())
        bundled = (JAVA / 'font/BundledLyricFonts.java').read_text()
        families = re.findall(r'new Option\("[a-z0-9-]+", "[^"]+", "([a-z0-9]+)"', bundled)
        self.assertTrue(families, "Bundled options must list font families")
        # The four redundant quick-pick faces (Anton, Sora, VT323, Lora) were
        # removed at the owner's request; the rest of the set stays selectable.
        for gone in ('anton', 'sora', 'vt323', 'lora'):
            self.assertNotIn(gone, families, gone + ' must stay removed')
        self.assertGreaterEqual(len(families), 25,
            "Every remaining bundled option must stay selectable")
        # Static single-weight instances: each option names its asset file
        # (assets/lyric-fonts/<asset>.ttf); variable files were rejected by the
        # CI emulator's from-data font builder, so the set stays static.
        options = re.findall(
            r'new Option\("[a-z0-9-]+", "[^"]+", "([a-z0-9]+)", "([a-z0-9-]+)"', bundled)
        for family, asset in options:
            assets = provenance['families'].get(family, {})
            self.assertIn(asset + '.ttf', assets, asset + '.ttf missing from provenance')
            self.assertIn(family + '.OFL.txt', assets, family + ' missing its OFL license')
            self.assertTrue(
                (ROOT / 'apps/android/app/src/main/assets/lyric-fonts' / (asset + '.ttf'))
                .exists(), asset + '.ttf missing from assets')

    def test_saf_traversal_and_picker_permission(self):
        scanner = (JAVA / 'content/ContentScanner.java').read_text()
        self.assertIn('public List<Uri> scanFonts(', scanner)
        self.assertIn('DocumentsContract.getDocumentId(parentUri)', scanner)
        self.assertIn('DocumentsContract.getDocumentId(dirUri)', scanner)
        activity = (JAVA / 'MainActivity.java').read_text()
        # The import keeps the read grant so the persisted font uri survives a
        # restart; it never asks for write access to the user's font file.
        permission = activity.split('else if (request == IMPORT_LYRIC_FONT', 1)[1].split('else if (request == VOICE)', 1)[0]
        self.assertIn('takePersistableUriPermission(font, Intent.FLAG_GRANT_READ_URI_PERMISSION)', permission)
        self.assertNotIn('FLAG_GRANT_WRITE_URI_PERMISSION', permission)
        # FontStore still decodes provider fonts through the bounded temp-file path.
        font_store = (JAVA / 'font/FontStore.java').read_text()
        self.assertIn('public void discover(Uri root,', font_store)
        self.assertIn('new Typeface.Builder(temporary).build()', font_store)
        my_set = activity.split('private void mySet()', 1)[1].split('\n  }', 1)[0]
        visuals = activity.split('private void addStageVisualControls(', 1)[1].split('\n  }', 1)[0]
        settings = activity.split('private void control()', 1)[1].split('\n  }', 1)[0]
        lyrics_editor = activity.split('private void addLyricsVisualControls(', 1)[1].split('\n  }', 1)[0]
        font_chips = activity.split('private void addLyricsFontChips(', 1)[1].split('\n  }', 1)[0]
        # The font picker moved from Settings to the Intermission lyrics editor,
        # where the chip row's custom-import action drives the SAF discovery chain.
        self.assertIn('addLyricsFontChips(target)', lyrics_editor)
        self.assertIn('chooseLyricFont', font_chips)
        self.assertNotIn('this::chooseLyricFont', settings)
        self.assertNotIn('this::chooseLyricFont', visuals)
        self.assertNotIn('this::chooseLyricFont', my_set)


class LrclibContractTests(unittest.TestCase):
    def test_all_requests_are_identified_bounded_and_https(self):
        client = (JAVA / 'lyrics/LrclibClient.java').read_text()
        self.assertEqual(client.count('.openConnection()'), 1)
        self.assertIn('"https://lrclib.net/api/search?"', client)
        self.assertIn('setRequestProperty("Lrclib-App-Id", APPLICATION_ID)', client)
        self.assertIn('setRequestProperty("User-Agent", userAgent)', client)
        self.assertIn('setInstanceFollowRedirects(false)', client)
        self.assertIn('setConnectTimeout(8000)', client)
        self.assertIn('setReadTimeout(12000)', client)
        self.assertIn('bytes.size() + count > MAX_RESPONSE_BYTES', client)
        self.assertIn('connection.disconnect()', client)
        self.assertNotIn('Lrclib-Api-Key', client)

    def test_fetch_is_user_initiated_and_playback_fenced(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        self.assertIn('button("Find lyrics on LRCLIB", this::findOnlineLyrics)', activity)
        self.assertIn('.setPositiveButton("Search"', activity)
        self.assertIn('to lrclib.net. No audio, singer names or library files', activity)
        session = (JAVA / 'SessionController.java').read_text()
        self.assertIn('request != lyricLookupGeneration', session)
        self.assertIn('!identity.equals(playbackIdentity) || !lyrics.isEmpty()', session)
        self.assertRegex(session, r'if \(!visible\) \{(?:\n      [^{}\n]+)*\n      \+\+lyricLookupGeneration;')
        self.assertIn('lyrics = timed;', session)
        self.assertIn('timed = result.timedCues', session)
        self.assertIn('LrcLyrics.parse(syncedLyrics)', (JAVA / 'lyrics/LrclibClient.java').read_text())
        self.assertIn('if (status == 429)', (JAVA / 'lyrics/LrclibClient.java').read_text())

    def test_java_and_device_checks_are_registered(self):
        runner = (ROOT / 'apps/android/app/src/test/java/ph/kanta/reborn/core/CoreRegressionTests.java').read_text()
        self.assertIn('checks += LrcLyricsRegressionTests.run();', runner)
        runtime = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java').read_text()
        self.assertIn('FontStoreChecks.run(getTargetContext())', runtime)
        self.assertIn('LrclibClientChecks.run()', runtime)


if __name__ == '__main__':
    unittest.main()
