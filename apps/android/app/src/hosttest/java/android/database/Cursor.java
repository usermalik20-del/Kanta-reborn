package android.database;

import java.io.Closeable;
import java.io.File;

/**
 * Host-scope shim for the coreRegression JVM harness only — never packaged in the APK.
 * Answers the OpenableColumns SIZE / DISPLAY_NAME lookups: column 0 carries the
 * registered display name (or the file name) and the file length.
 */
public final class Cursor implements Closeable {
  private final File file;
  private final String displayName;

  public Cursor(File file) {
    this(file, file.getName());
  }

  public Cursor(File file, String displayName) {
    this.file = file;
    this.displayName = displayName;
  }

  public boolean moveToFirst() {
    return file != null && file.exists();
  }

  public boolean isNull(int column) {
    return !moveToFirst();
  }

  public long getLong(int column) {
    return file.length();
  }

  public String getString(int column) {
    return displayName;
  }

  @Override public void close() {}
}
