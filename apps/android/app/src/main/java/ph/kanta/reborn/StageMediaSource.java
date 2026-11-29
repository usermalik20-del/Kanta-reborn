package ph.kanta.reborn;

import android.net.Uri;
import java.io.File;

/** A stable reference, never a copy of a selected document. */
public final class StageMediaSource {
  public final Uri uri;
  private final String key;
  final File ownedFile;

  StageMediaSource(File file) {
    this(Uri.fromFile(file), file.getName(), file);
  }

  StageMediaSource(Uri uri, String key) { this(uri, key, null); }

  private StageMediaSource(Uri uri, String key, File ownedFile) {
    this.uri = uri;
    this.key = key;
    this.ownedFile = ownedFile;
  }

  public String getName() { return key; }
  public boolean isFile() { return ownedFile == null || ownedFile.isFile(); }
  public boolean exists() { return isFile(); }
  @Override public boolean equals(Object other) {
    return other instanceof StageMediaSource && uri.equals(((StageMediaSource) other).uri);
  }
  @Override public int hashCode() { return uri.hashCode(); }
}
