package android.os;

/** Host-scope shim for the coreRegression JVM harness only — never packaged in the APK. */
public final class StatFs {
  public StatFs(String path) {}

  public long getAvailableBytes() {
    return Long.MAX_VALUE / 2;
  }
}
