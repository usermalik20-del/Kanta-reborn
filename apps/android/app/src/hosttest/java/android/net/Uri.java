package android.net;

/**
 * Host-scope shim for the coreRegression JVM harness only — never packaged in the APK.
 * {@link #getPath()} returns the absolute path after the scheme, so URIs are built as
 * {@code "file://" + absolutePath} by the host tests.
 */
public final class Uri {
  private final String value;

  private Uri(String value) {
    this.value = value;
  }

  public static Uri parse(String value) {
    return value == null || value.isEmpty() ? null : new Uri(value);
  }

  public static boolean isEmpty(String value) {
    return value == null || value.isEmpty();
  }

  public String getScheme() {
    int scheme = value.indexOf("://");
    return scheme < 0 ? "" : value.substring(0, scheme);
  }

  public String getPath() {
    int scheme = value.indexOf("://");
    return scheme < 0 ? value : value.substring(scheme + 3);
  }

  @Override public String toString() {
    return value;
  }

  @Override public boolean equals(Object other) {
    return other instanceof Uri && value.equals(((Uri) other).value);
  }

  @Override public int hashCode() {
    return value.hashCode();
  }
}
