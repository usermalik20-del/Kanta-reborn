package ph.kanta.reborn;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;

/** App-only breadcrumbs. Callers supply fixed operation names and non-personal counters. */
final class DiagnosticEvents {
  private static final int LIMIT = 32;
  private static final int EXIT_LIMIT = 3;
  private final Context applicationContext;
  private final ArrayDeque<String> recent = new ArrayDeque<>();
  private final AtomicFile lastCrash;
  private final AtomicFile lastCheckpoint;

  DiagnosticEvents(Context context) {
    applicationContext = context.getApplicationContext();
    File directory = context.getNoBackupFilesDir();
    lastCrash = new AtomicFile(new File(directory, "last-app-crash.txt"));
    lastCheckpoint = new AtomicFile(new File(directory, "last-diagnostic-checkpoint.txt"));
  }

  void installCrashCapture(Runnable markAutomaticCrash) {
    Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
    if (previous == null) return;
    Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
      try {
        markAutomaticCrash.run();
      } finally {
        try {
          saveCrash(failure);
        } finally {
          previous.uncaughtException(thread, failure);
        }
      }
    });
  }

  synchronized void record(String operation, Throwable failure) {
    String item = event(operation, failure);
    if (recent.size() == LIMIT) recent.removeFirst();
    recent.addLast(item);
    saveCheckpoint(item);
  }

  synchronized String snapshot() {
    StringBuilder out = new StringBuilder("\nRecent app events (this launch)\n");
    if (recent.isEmpty()) out.append("No events recorded.\n");
    for (String item : recent) out.append(item).append('\n');
    try {
      String crash = new String(lastCrash.readFully(), StandardCharsets.UTF_8);
      out.append("\nLast app crash (may be from an earlier launch)\n").append(crash);
    } catch (IOException unavailable) {
      out.append("\nNo saved app crash.\n");
    }
    try {
      String checkpoint = new String(lastCheckpoint.readFully(), StandardCharsets.UTF_8);
      out.append("\nLast persisted checkpoint\n").append(checkpoint);
    } catch (IOException unavailable) {
      out.append("\nNo persisted checkpoint.\n");
    }
    out.append("\nAndroid process exits (up to 3 recent records; may be from earlier launches)\n");
    if (android.os.Build.VERSION.SDK_INT < 30) {
      out.append("Android process exit history requires Android 11 (API 30).\n");
    } else {
      try {
        out.append(ExitHistory.summary(applicationContext));
      } catch (RuntimeException unavailable) {
        // Service/OEM failures must not break the report or expose exception text.
        out.append("Android process exit history unavailable.\n");
      }
    }
    return out.toString();
  }

  /** Isolate API 30 types from older runtimes. Never read descriptions or traces. */
  @androidx.annotation.RequiresApi(30)
  private static final class ExitHistory {
    static String summary(Context context) {
      android.app.ActivityManager manager = (android.app.ActivityManager)
          context.getSystemService(Context.ACTIVITY_SERVICE);
      if (manager == null) return "Android process exit history unavailable.\n";
      java.util.List<android.app.ApplicationExitInfo> exits =
          manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, EXIT_LIMIT);
      if (exits == null || exits.isEmpty()) return "No Android process exits available.\n";
      StringBuilder out = new StringBuilder();
      // Bound both the OS query and output; only numeric allowlisted fields leave here.
      for (int i = 0; i < Math.min(EXIT_LIMIT, exits.size()); i++) {
        android.app.ApplicationExitInfo exit = exits.get(i);
        out.append("reason=").append(exit.getReason())
            .append(" status=").append(exit.getStatus())
            .append(" timestampMs=").append(exit.getTimestamp())
            .append(" pssKb=").append(exit.getPss())
            .append(" rssKb=").append(exit.getRss()).append('\n');
      }
      return out.toString();
    }
  }

  private synchronized void saveCheckpoint(String item) {
    FileOutputStream stream = null;
    try {
      stream = lastCheckpoint.startWrite();
      String memory = "memoryPssKb=" + (android.os.Debug.getPss())
          + " nativeHeapKb=" + (android.os.Debug.getNativeHeapAllocatedSize() / 1024);
      stream.write((item + "\n" + memory + "\n").getBytes(StandardCharsets.UTF_8));
      lastCheckpoint.finishWrite(stream);
    } catch (IOException | RuntimeException unavailable) {
      lastCheckpoint.failWrite(stream);
    }
  }

  private synchronized void saveCrash(Throwable failure) {
    FileOutputStream stream = null;
    try {
      stream = lastCrash.startWrite();
      stream.write((event("Uncaught app error", failure) + '\n').getBytes(StandardCharsets.UTF_8));
      lastCrash.finishWrite(stream);
    } catch (IOException | RuntimeException unavailable) {
      lastCrash.failWrite(stream);
    }
  }

  private static String event(String operation, Throwable failure) {
    StringBuilder line = new StringBuilder(java.time.Instant.now().toString())
        .append(" · ").append(operation);
    // Do not export exception messages, URIs, file paths, search text, or raw logcat.
    if (failure != null) {
      line.append(" · ").append(failure.getClass().getName());
      int frames = 0;
      for (StackTraceElement frame : failure.getStackTrace()) {
        if (frame.getClassName().startsWith("ph.kanta.reborn.")) {
          line.append("\n  ").append(frame.getClassName()).append('.').append(frame.getMethodName())
              .append(':').append(frame.getLineNumber());
          if (++frames == 5) break;
        }
      }
    }
    return line.toString();
  }
}
