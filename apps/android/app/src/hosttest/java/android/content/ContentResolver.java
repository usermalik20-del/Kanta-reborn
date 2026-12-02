package android.content;

import android.database.Cursor;
import android.net.Uri;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

/**
 * Host-scope shim for the coreRegression JVM harness only — never packaged in the APK.
 * Resolves URIs to real files on disk, so the library import / persistence paths
 * run identically to the emulator checks without a ContentProvider.
 */
public class ContentResolver {
  /** Test-only: display names the way the emulator's FixtureProvider serves them. */
  private final java.util.Map<String, String> displayNames = new java.util.HashMap<>();

  public void setDisplayName(String path, String displayName) {
    displayNames.put(path, displayName);
  }

  public InputStream openInputStream(Uri uri) throws FileNotFoundException {
    if (uri == null) return null;
    return new FileInputStream(uri.getPath());
  }

  public android.os.ParcelFileDescriptor openFileDescriptor(Uri uri, String mode)
      throws FileNotFoundException {
    return android.os.ParcelFileDescriptor.fromFile(new FileInputStream(uri.getPath()));
  }

  public Cursor query(Uri uri, String[] projection, String selection,
      String[] selectionArgs, String sortOrder) {
    String path = uri.getPath();
    return new Cursor(new java.io.File(path), displayNames.get(path));
  }

  public List<UriPermission> getPersistedUriPermissions() {
    return Collections.emptyList();
  }

  public boolean takePersistableUriPermission(Uri uri, int flags) {
    return true;
  }

  public boolean releasePersistableUriPermission(Uri uri, int flags) {
    return true;
  }
}
