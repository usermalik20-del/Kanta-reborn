package android.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Host-scope shim for the coreRegression JVM harness only — never packaged in the APK.
 * Mirrors the platform contract LibraryRepository relies on: write to a .tmp side file,
 * then atomically rename over the base file on {@link #finishWrite(OutputStream)}.
 */
public final class AtomicFile {
  private final File baseFile;
  private final File deleteOnExit;

  public AtomicFile(File file) {
    this.baseFile = file;
    this.deleteOnExit = new File(file.getPath() + ".tmp");
  }

  public File getBaseFile() {
    return baseFile;
  }

  public InputStream openRead() throws java.io.FileNotFoundException {
    return new FileInputStream(baseFile);
  }

  /** Reads the base file, falling back to the .bak like the platform class. */
  public byte[] readFully() throws IOException {
    File source = baseFile.exists() ? baseFile
        : new File(baseFile.getPath() + ".bak").exists()
            ? new File(baseFile.getPath() + ".bak")
            : baseFile;
    return java.nio.file.Files.readAllBytes(source.toPath());
  }

  public FileOutputStream startWrite() throws java.io.FileNotFoundException {
    deleteOnExit.delete();
    return new FileOutputStream(deleteOnExit);
  }

  public void finishWrite(OutputStream os) throws IOException {
    os.close();
    File pending = new File(deleteOnExit.getPath() + ".pending");
    deleteOnExit.renameTo(pending);
    if (baseFile.exists() && !baseFile.delete()) throw new IOException("Failed to delete " + baseFile);
    if (!pending.renameTo(baseFile)) throw new IOException("Failed to rename " + pending);
  }

  public void failWrite(OutputStream os) throws IOException {
    os.close();
    deleteOnExit.delete();
  }

  public void delete() {
    baseFile.delete();
    deleteOnExit.delete();
  }
}
