"""Execute the real diagnostics owner against narrow host Android doubles.

These checks do not simulate OS retention or prove device crash attribution.
"""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/DiagnosticEvents.java'


class DiagnosticExitTests(unittest.TestCase):
    def test_exit_history_is_bounded_private_and_optional(self):
        if not shutil.which('javac') or not shutil.which('java'):
            self.skipTest('JDK required for executable diagnostic regression')
        sources = {
            'androidx/annotation/RequiresApi.java': '''package androidx.annotation;
public @interface RequiresApi { int value(); }''',
            'android/os/Build.java': '''package android.os;
public class Build { public static class VERSION { public static int SDK_INT = 31; } }''',
            'android/os/Debug.java': '''package android.os;
public class Debug { public static long getPss() { return 1; }
public static long getNativeHeapAllocatedSize() { return 1024; } }''',
            'android/content/Context.java': '''package android.content;
public class Context {
 public static final String ACTIVITY_SERVICE = "activity";
 public Object service; public int calls; public boolean fail;
 public Context getApplicationContext() { return this; }
 public java.io.File getNoBackupFilesDir() { return new java.io.File("unused"); }
 public Object getSystemService(String name) {
  calls++; if (fail) throw new SecurityException("private-path"); return service;
 }
 public String getPackageName() { return "ph.kanta.reborn"; }
}''',
            'android/util/AtomicFile.java': '''package android.util;
public class AtomicFile {
 public AtomicFile(java.io.File file) {}
 public byte[] readFully() throws java.io.IOException { throw new java.io.IOException(); }
 public java.io.FileOutputStream startWrite() throws java.io.IOException {
  throw new java.io.IOException();
 }
 public void finishWrite(java.io.FileOutputStream stream) {}
 public void failWrite(java.io.FileOutputStream stream) {}
}''',
            'android/app/ActivityManager.java': '''package android.app;
public class ActivityManager {
 public java.util.List<ApplicationExitInfo> records = new java.util.ArrayList<>();
 public int calls; public boolean fail;
 public java.util.List<ApplicationExitInfo> getHistoricalProcessExitReasons(
     String pkg, int pid, int max) {
  calls++;
  if (!"ph.kanta.reborn".equals(pkg) || pid != 0 || max != 3)
   throw new AssertionError("Query must target own package and bound history to three");
  if (fail) throw new SecurityException("private-path");
  return records; // Deliberately ignore max to verify the output cap too.
 }
}''',
            'android/app/ApplicationExitInfo.java': '''package android.app;
public class ApplicationExitInfo {
 public int reason;
 public ApplicationExitInfo(int value) { reason = value; }
 public int getReason() { return reason; }
 public int getStatus() { return 9; }
 public long getTimestamp() { return 123456789L; }
 public long getPss() { return 1234L; }
 public long getRss() { return 5678L; }
 public String getDescription() { throw new AssertionError("Private description read"); }
 public java.io.InputStream getTraceInputStream() { throw new AssertionError("Trace read"); }
 public String getProcessName() { throw new AssertionError("Process name read"); }
 public byte[] getProcessStateSummary() { throw new AssertionError("State summary read"); }
 @Override public String toString() { throw new AssertionError("Raw exit info exported"); }
}''',
            'ph/kanta/reborn/DiagnosticExitRegression.java': '''package ph.kanta.reborn;
import android.app.*;
import android.content.Context;
import android.os.Build;
public class DiagnosticExitRegression {
 static void check(boolean value, String message) {
  if (!value) throw new AssertionError(message);
 }
 public static void main(String[] args) {
  Context context = new Context();
  ActivityManager manager = new ActivityManager(); context.service = manager;
  DiagnosticEvents events = new DiagnosticEvents(context);
  // API31: native crash, low memory, future/unknown reason; no Java crash saved.
  for (int reason : new int[] {5, 3, 999, 6, 4})
   manager.records.add(new ApplicationExitInfo(reason));
  String report = events.snapshot();
  check(report.contains("No saved app crash."), "Java crash section lost");
  check(report.contains("Android process exits"), "Missing OS exit diagnostics");
  String exits = report.substring(report.indexOf("Android process exits"));
  check(exits.contains("reason=5 status=9 timestampMs=123456789 pssKb=1234 rssKb=5678"),
      "Native exit summary missing or unexpected metadata");
  check(exits.contains("reason=3 ") && exits.contains("reason=999 "), "Reasons lost");
  check(!exits.contains("reason=6 ") && !exits.contains("reason=4 "), "Unbounded exits");
  check(!report.contains("private-path"), "Private data leaked");
  manager.records.clear();
  check(events.snapshot().contains("No Android process exits available."), "Empty history");
  manager.records = null;
  check(events.snapshot().contains("No Android process exits available."), "Null history");
  manager.fail = true;
  check(events.snapshot().contains("Android process exit history unavailable."), "Query failure");
  context.service = null;
  check(events.snapshot().contains("Android process exit history unavailable."), "Missing service");
  context.fail = true;
  report = events.snapshot();
  check(report.contains("Android process exit history unavailable.")
      && !report.contains("private-path"), "Service failure privacy");
  int calls = context.calls;
  for (int api : new int[] {26, 29}) {
   Build.VERSION.SDK_INT = api;
   check(events.snapshot().contains("Android process exit history requires Android 11"),
       "Older API fallback");
   check(context.calls == calls, "Older API queried service");
  }
  Build.VERSION.SDK_INT = 30; context.fail = false; context.service = manager;
  manager.fail = false; manager.records = java.util.List.of(new ApplicationExitInfo(5));
  check(events.snapshot().contains("reason=5 "), "API30 support missing");
  System.out.println("Diagnostic exit regression passed");
 }
}''',
        }
        with tempfile.TemporaryDirectory() as directory:
            temp = Path(directory)
            sources['ph/kanta/reborn/DiagnosticEvents.java'] = SOURCE.read_text()
            for name, contents in sources.items():
                path = temp / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(contents)
            compiled = subprocess.run(
                ['javac', '-d', str(temp), *[str(temp / name) for name in sources]],
                capture_output=True, text=True, timeout=60)
            self.assertEqual(compiled.returncode, 0, compiled.stdout + compiled.stderr)
            result = subprocess.run(
                ['java', '-cp', str(temp), 'ph.kanta.reborn.DiagnosticExitRegression'],
                capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn('Diagnostic exit regression passed', result.stdout)


if __name__ == '__main__':
    unittest.main()
