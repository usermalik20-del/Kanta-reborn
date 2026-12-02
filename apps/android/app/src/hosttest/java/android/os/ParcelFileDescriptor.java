package android.os;

import java.io.FileInputStream;
import java.io.IOException;

/**
 * Host-scope shim for the coreRegression JVM harness only — never packaged in the APK.
 * Wraps a real stream; the SoundFont descriptor validation path is not exercised by
 * the host lifecycle checks, so no fd is faked.
 */
public final class ParcelFileDescriptor implements AutoCloseable {
  private final FileInputStream stream;

  private ParcelFileDescriptor(FileInputStream stream) {
    this.stream = stream;
  }

  public static ParcelFileDescriptor fromFile(FileInputStream stream) {
    return new ParcelFileDescriptor(stream);
  }

  public int getFd() {
    try {
      return stream.getFD().valid() ? 0 : -1;
    } catch (Exception impossible) {
      return -1;
    }
  }

  @Override public void close() throws IOException {
    stream.close();
  }
}
