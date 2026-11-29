package ph.kanta.reborn;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.IOException;
import ph.kanta.reborn.core.legacy.LegacyFileContainerImporter;

/** Owns one provider descriptor; pread never copies a raw container to private storage. */
final class LegacyUriSource implements LegacyFileContainerImporter.Source, AutoCloseable {
  private final ParcelFileDescriptor descriptor;
  private final long size;

  LegacyUriSource(Context context, Uri uri) throws IOException {
    descriptor = context.getContentResolver().openFileDescriptor(uri, "r");
    if (descriptor == null) throw new IOException("Cannot open selected library document");
    try {
      size = Os.lseek(descriptor.getFileDescriptor(), 0, OsConstants.SEEK_END);
      if (size <= 0) throw new IOException("Selected library document is empty");
    } catch (ErrnoException | IOException failure) {
      descriptor.close();
      throw new IOException("This provider cannot read library ranges in place. Choose a local, seekable document.", failure);
    }
  }

  @Override public long length() { return size; }
  @Override public void readFully(long offset, byte[] target) throws IOException {
    if (offset < 0 || offset > size - target.length) throw new IOException("Container range is outside document");
    try {
      int done = 0;
      while (done < target.length) {
        if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
        int count = Os.pread(descriptor.getFileDescriptor(), target, done, target.length - done, offset + done);
        if (count <= 0) throw new IOException("Short container read");
        done += count;
      }
    } catch (ErrnoException failure) { throw new IOException("Cannot read selected library document", failure); }
  }
  @Override public void close() throws IOException { descriptor.close(); }
}
