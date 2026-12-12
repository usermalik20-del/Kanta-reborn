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
   * The pinned TSF lazy API currently zero-fills samples rather than reading the
   * bank. Keep the verified eager path until a complete upstream implementation
   * is pinned and covered by native audio tests.
   */
  long open() throws IOException {
    if (uri == null) return NativeSoundFont.open(file.getAbsolutePath());
    try (ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r")) {
      if (descriptor == null) throw new IOException("SoundFont is unavailable. Select the file again.");
      return NativeSoundFont.openDescriptor(descriptor);
    }
  }
}
