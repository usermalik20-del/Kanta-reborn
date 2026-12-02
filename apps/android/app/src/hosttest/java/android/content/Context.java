package android.content;

import java.io.File;

/**
 * Host-scope shim for the coreRegression JVM harness only — never packaged in the APK.
 * Provides exactly the Context surface LibraryRepository exercises on the host
 * (files directory + a resolver that reads real files through file:// style URIs).
 */
public class Context {
  private final File filesDir;
  private final ContentResolver resolver;

  public Context(File filesDir) {
    this.filesDir = filesDir;
    this.resolver = new ContentResolver();
  }

  public File getFilesDir() {
    return filesDir;
  }

  public ContentResolver getContentResolver() {
    return resolver;
  }
}
