package android.content;

import android.net.Uri;

/** Host-scope shim for the coreRegression JVM harness only — never packaged in the APK. */
public final class UriPermission {
  private final Uri uri;
  private final boolean readPermission;

  public UriPermission(Uri uri, boolean readPermission) {
    this.uri = uri;
    this.readPermission = readPermission;
  }

  public Uri getUri() {
    return uri;
  }

  public boolean isReadPermission() {
    return readPermission;
  }
}
