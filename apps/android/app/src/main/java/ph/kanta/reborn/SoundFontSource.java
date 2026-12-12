package ph.kanta.reborn;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.IOException;

/** Immutable playback snapshot. Never retains a descriptor across worker tasks. */
final class SoundFontSource {
  final String id;
  final File file;
  final Uri uri;
  final ContentResolver resolver;

  SoundFontSource(String id, File file, Uri uri, ContentResolver resolver) {
    this.id = id;
    this.file = file;
    this.uri = uri;
    this.resolver = resolver;
  }

  String getName() { return id; }

  /** Lazy sample cache ceiling: 256 MB of faulted-in samples before LRU eviction. */
  private static final long LAZY_CACHE_LIMIT_BYTES = 256L * 1024 * 1024;

  long open() throws IOException {
    final int flags = NativeSoundFont.LOAD_LAZY_SAMPLES | NativeSoundFont.LOAD_PREFETCH_NEXT;
    if (uri == null) {
      String path = file.getAbsolutePath();
      // Lazy first (metadata only, samples fault on first note-on); a full load is
      // the fallback if the lazy open rejects the bank on this device.
      long handle = NativeSoundFont.openLazy(path, flags);
      if (handle == 0) handle = NativeSoundFont.open(path);
      applyLazyLimit(handle);
      return handle;
    }
    try (ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r")) {
      if (descriptor == null) throw new IOException("SoundFont is unavailable. Select the file again.");
      long handle = NativeSoundFont.openLazyFd(descriptor.getFd(), flags);
      if (handle == 0) {
        // The lazy attempt may have advanced this descriptor; reopen fresh for a full load.
        try (ParcelFileDescriptor fresh = resolver.openFileDescriptor(uri, "r")) {
          if (fresh == null) throw new IOException("SoundFont is unavailable. Select the file again.");
          handle = NativeSoundFont.openDescriptor(fresh);
        }
      }
      applyLazyLimit(handle);
      return handle;
    }
  }

  /** Sets the lazy sample cache ceiling; a no-op on a fully-loaded (fallback) bank. */
  private static void applyLazyLimit(long handle) {
    if (handle != 0) NativeSoundFont.setLazyCacheLimit(handle, LAZY_CACHE_LIMIT_BYTES);
  }
}
