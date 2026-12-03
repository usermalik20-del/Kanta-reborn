"""The explicit Download action must retain the live byte counter."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java'


class UpdateProgressTests(unittest.TestCase):
    def test_both_listeners_render_progress_on_ui_thread(self):
        source = MAIN.read_text()
        for start, end in [('private void checkForUpdate()', 'private void downloadAvailableUpdate()'),
                           ('private void downloadAvailableUpdate()', 'private void installReadyUpdate()')]:
            method = source.split(start, 1)[1].split(end, 1)[0]
            callback = method.split('void onProgress(long bytes, long total)', 1)[1].split('@Override', 1)[0]
            self.assertIn('handler.post(() -> showUpdateProgress(bytes, total));', callback)

    def test_live_counter_and_proportional_bar(self):
        source = MAIN.read_text()
        self.assertIn('private void showUpdateProgress(long bytes, long total)', source)
        method = 'private void showUpdateProgress(long bytes, long total)' + source.split(
            'private void showUpdateProgress(long bytes, long total)', 1)[1].split(
                '  private void installReadyUpdate()', 1)[0]
        harness = '''
public class UpdateProgressRegression {
  static class Bar {
    int max, progress; boolean indeterminate;
    void setMax(int n) { max = n; } void setProgress(int n) { progress = n; }
    void setIndeterminate(boolean value) { indeterminate = value; }
  }
  static class Label { String value; void setText(String text) { value = text; } }
  Bar updateProgress = new Bar(); Label updateStatus = new Label(); String updateStatusText;
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
  public static void main(String[] args) {
    UpdateProgressRegression ui = new UpdateProgressRegression();
    ui.showUpdateProgress(25L * 1048576, 100L * 1048576);
    check(ui.updateStatusText.equals("Downloading update… 25% · 25.0 of 100.0 MB"), "Missing downloaded/total counter");
    check(ui.updateStatus.value.equals(ui.updateStatusText), "Counter not rendered");
    check(ui.updateProgress.max == 100 && ui.updateProgress.progress == 25, "APK bar saturates before completion");
    ui.showUpdateProgress(2L * 1048576, -1);
    check(ui.updateStatusText.equals("Downloading update… 2.0 MB"), "Unknown-size count missing");
    check(ui.updateProgress.indeterminate, "Unknown-size bar must be indeterminate");
    ui.showUpdateProgress(100L * 1048576, 100L * 1048576);
    check(!ui.updateProgress.indeterminate && ui.updateProgress.progress == 100, "Known total must restore determinate bar");
    ui.updateProgress = null;
    ui.showUpdateProgress(50L * 1048576, 100L * 1048576);
    check(ui.updateStatusText.contains("50%"), "Counter state must survive absent view");
  }
'''
        with tempfile.TemporaryDirectory() as temp:
            java = Path(temp) / 'UpdateProgressRegression.java'
            java.write_text(harness + method + '\n}\n')
            subprocess.run(['javac', '-d', temp, str(java)], check=True)
            subprocess.run(['java', '-cp', temp, 'UpdateProgressRegression'], check=True)


if __name__ == '__main__':
    unittest.main()
