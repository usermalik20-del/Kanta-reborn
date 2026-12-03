"""Execute the controller's actual progress methods with a minimal repository double."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/SessionController.java'


def method(source, signature):
    start = source.index(signature)
    opening = source.index('{', start)
    depth = 1
    end = opening + 1
    while depth:
        depth += (source[end] == '{') - (source[end] == '}')
        end += 1
    return source[start:end]


class ImportListenerLifecycleTest(unittest.TestCase):
    @unittest.skipUnless(shutil.which('javac') and shutil.which('java'), 'JDK required')
    def test_completion_detaches_before_callback_and_preserves_snapshot(self):
        source = SOURCE.read_text()
        methods = '\n'.join(method(source, signature) for signature in (
            'void setImportProgressListener(', 'void beginImportProgress(',
            'private void completeImportProgress('))
        harness = '''
public class ImportListenerCheck {
  static class LibraryRepository {
    interface ImportProgressListener {
      void onProgress(long total, long copied, String status);
      void onComplete(boolean success, String message);
    }
    ImportProgressListener progressListener;
    void setImportProgressListener(ImportProgressListener value) { progressListener = value; }
  }
  LibraryRepository repository = new LibraryRepository();
  LibraryRepository.ImportProgressListener importProgressListener;
  LibraryRepository.ImportProgressListener importProgressDispatcher = new Listener();
  String importProgressOrigin, importProgressStatus, importProgressResult;
  long importProgressTotal, importProgressCopied;
  boolean importProgressActive, importProgressCancelling, importProgressSuccess;
  static class Listener implements LibraryRepository.ImportProgressListener {
    int completions;
    public void onProgress(long total, long copied, String status) {}
    public void onComplete(boolean success, String message) { completions++; }
  }
  static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
  public static void main(String[] args) {
    for (boolean success : new boolean[] {true, false}) {
      ImportListenerCheck owner = new ImportListenerCheck();
      owner.beginImportProgress("files");
      Listener first = new Listener() {
        public void onComplete(boolean ok, String message) {
          check(owner.repository.progressListener == null,
              "Completed import retained its Activity-scoped progress listener");
          check(owner.importProgressListener == null, "Controller retained Activity listener");
          super.onComplete(ok, message);
        }
      };
      owner.setImportProgressListener(first);
      owner.completeImportProgress(success, "finished");
      owner.completeImportProgress(success, "finished");
      check(first.completions == 1, "Duplicate terminal callback");
      check(!owner.importProgressActive && !owner.importProgressCancelling
          && owner.importProgressSuccess == success
          && "finished".equals(owner.importProgressResult), "Lost terminal snapshot");
      Listener restored = new Listener();
      owner.setImportProgressListener(restored);
      check(restored.completions == 1, "Navigation did not replay terminal snapshot");
      owner.setImportProgressListener(null);
      owner.beginImportProgress("folder");
      owner.setImportProgressListener(restored);
      owner.completeImportProgress(false, "folder unavailable");
      check(restored.completions == 2 && owner.repository.progressListener == null,
          "Next import failed to complete and detach");
    }
  }
'''
        with tempfile.TemporaryDirectory() as temp:
            java = Path(temp) / 'ImportListenerCheck.java'
            java.write_text(harness + methods + '\n}\n')
            subprocess.run(['javac', '-d', temp, str(java)], check=True)
            result = subprocess.run(['java', '-cp', temp, 'ImportListenerCheck'],
                                    capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
