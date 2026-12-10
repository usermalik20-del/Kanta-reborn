from pathlib import Path
import unittest


JAVA = (Path(__file__).resolve().parents[2]
        / 'apps/android/app/src/main/java/ph/kanta/reborn')


class StageReadoutsAndLegacyFolderTest(unittest.TestCase):
    def test_stage_readout_is_mounted_on_stage_and_both_modes_refresh(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        self.assertIn('stageIdentity.addView(stageAdjustments, new LinearLayout.LayoutParams(-2, -2));', activity)
        self.assertIn('overlayFrame.addView(fullscreenAdjustments, fullscreenAdjustmentParams);', activity)
        self.assertNotIn('stagePane.addView(stageAdjustments,', activity)
        self.assertIn('refreshStageAdjustments(stageAdjustments);', activity)
        self.assertIn('refreshStageAdjustments(fullscreenAdjustments);', activity)
        readout = activity.split('private void refreshStageAdjustments(', 1)[1].split('\n  }', 1)[0]
        self.assertIn('session.effectivePitch()', readout)
        self.assertIn('session.effectiveTempo()', readout)
        self.assertNotIn('View.GONE', readout)

    def test_folder_scan_is_bounded_and_routes_through_paired_import(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        scanner = (JAVA / 'DocumentTreeScanner.java').read_text()
        controller = (JAVA / 'SessionController.java').read_text()
        repo = (JAVA / 'LibraryRepository.java').read_text()
        # The Imports tab's Shub+Idx CTA replaces the old Presets folder import; the
        # pair is read in place from the granted tree into its own album.
        self.assertIn('new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)', activity)
        self.assertIn('IMPORT_SOURCE_SHUBIDX', activity)
        self.assertIn('session.importShubIdxSource(data.getData());', activity)
        action = activity.split('if (request == IMPORT_SOURCE_SHUBIDX', 1)[1].split('}', 1)[0]
        self.assertIn('session.importShubIdxSource(data.getData());', action)
        # The classifier bounds the walk and the controller routes the pair through the importer.
        self.assertIn('buildChildDocumentsUriUsingTree(', scanner)
        self.assertIn('MIME_TYPE_DIR.equals', scanner)
        self.assertIn('++count > 10000', scanner)
        self.assertIn('void importShubIdxSource(Uri tree)', controller)
        self.assertIn('importLegacyPair(found.legacyIndex, found.legacyBlob,\n              legacyTableCandidates(), null, name);',
                      controller)
        # Rows join the album created for the import; the singer is carried per song.
        self.assertIn('repository.importLegacyResult(result, target)', controller)
        self.assertIn('createLegacyAlbum(sourceName)', controller)
        self.assertIn('String createSource(String name, MusicSource.SourceType type)', repo)
        # Manual key fallback uses the pair the folder scan found, not a second picker.
        self.assertIn('session.pendingLegacyIndexUri()', activity)
        self.assertIn('session.pendingLegacyBlobUri()', activity)
        self.assertIn('offerManualLegacyKey()', activity)
        self.assertNotIn('LegacyFolderPicker', activity)
        self.assertNotIn('importLegacyFolder', activity)
