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

  /**
   * Advisory prefetch budget for lazy sample pages. It bounds the open-time
   * prefetch, not playback: the kernel faults pages in on demand while notes
   * play.
   */
  static final long LAZY_CACHE_LIMIT_BYTES = 256L * 1024 * 1024;

  /**
   * Prefers the lazy open: the bank is mapped read-only, metadata is parsed
   * and the smpl chunk is never decoded or copied — sample bytes are read on
   * demand from the mapping, so playback is bit-identical to the eager path
   * without its full decode and memory cost. The eager path stays as the
   * fallback for banks the lazy open refuses (SF3/Ogg or corrupt images).
   */
  long open() throws IOException {
    if (uri == null) {
      long handle = NativeSoundFont.openLazy(file.getAbsolutePath(), 0);
      if (handle != 0) {
        configureLazy(handle);
        return handle;
      }
      return NativeSoundFont.open(file.getAbsolutePath());
    }
    try (ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r")) {
      if (descriptor == null) throw new IOException("SoundFont is unavailable. Select the file again.");
      long handle = NativeSoundFont.openLazyFd(descriptor.getFd(), 0);
      if (handle != 0) {
        configureLazy(handle);
        return handle;
      }
      return NativeSoundFont.openDescriptor(descriptor);
    }
  }

  /** Sets the prefetch budget and warms the default karaoke preset (bank 0,
   * program 0) so the first note does not pay the file reads. */
  private static void configureLazy(long handle) {
    NativeSoundFont.setLazyCacheLimit(handle, LAZY_CACHE_LIMIT_BYTES);
    NativeSoundFont.prefetchProgram(handle, 0);
  }
}
