package ph.kanta.reborn.core.legacy;

import java.io.*;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.zip.Inflater;
import ph.kanta.reborn.core.SongCodes;
import ph.kanta.reborn.core.songbook.ShubIndexProbe;

/** Bounded file-backed importer for user-supplied shubidx/shubblob pairs. */
public final class LegacyFileContainerImporter {
  private static final long MAX_BLOB_BYTES = 1024L * 1024L * 1024L;
  private static final int MAX_PAYLOAD_BYTES = 64 * 1024 * 1024;
  public static final class DecodedSong {
    public final String id, title, fileName, sourceCode, artist;
    public final File file;
    public final MkmdDecoder.Signature signature;
    public final long decodedBytes;
    public final int titleOrdinal;

    DecodedSong(String id, String title, String fileName, String sourceCode, String artist,
        File file, MkmdDecoder.Signature signature, long decodedBytes, int titleOrdinal) {
      this.id = id;
      this.title = title;
      this.fileName = fileName;
      this.sourceCode = sourceCode;
      this.artist = artist == null ? "" : artist;
      this.file = file;
      this.signature = signature;
      this.decodedBytes = decodedBytes;
      this.titleOrdinal = titleOrdinal;
    }
  }
  public static final class ImportError { public final int recordIndex; public final String message; ImportError(int recordIndex,String message){this.recordIndex=recordIndex;this.message=message;} }
  public static final class ImportResult { public final int totalSpans,decodedCount,skippedCount; public final List<DecodedSong> songs; public final List<ImportError> errors; ImportResult(int totalSpans,int decodedCount,int skippedCount,List<DecodedSong> songs,List<ImportError> errors){this.totalSpans=totalSpans;this.decodedCount=decodedCount;this.skippedCount=skippedCount;this.songs=songs;this.errors=errors;} }
  /** Caller-owned seekable source. No raw container bytes are staged on disk. */
  public interface Source {
    long length() throws IOException;
    void readFully(long offset, byte[] target) throws IOException;
  }

  public static Source channelSource(java.nio.channels.FileChannel channel) {
    return new Source() {
      public long length() throws IOException { return channel.size(); }
      public void readFully(long offset, byte[] target) throws IOException {
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(target);
        while (buffer.hasRemaining()) {
          int count = channel.read(buffer, offset + buffer.position());
          if (count <= 0) throw new EOFException("Short container read");
        }
      }
    };
  }

  private LegacyFileContainerImporter() {}

  public static ImportResult importPair(
      File index, File blob, File outputDir, LegacyImportKey credentials) throws IOException {
    return importPair(index, blob, outputDir, credentials, () -> false);
  }

  /** Imports with cooperative cancellation; credentials are consumed on every path. */
  public static ImportResult importPair(
      File index, File blob, File outputDir, LegacyImportKey credentials,
      java.util.function.BooleanSupplier cancelled) throws IOException {
    return importPair(index, blob, outputDir, credentials, cancelled, (done, total) -> { });
  }

  /** Imports with cooperative cancellation and (done, total) progress callbacks. */
  public static ImportResult importPair(
      File index, File blob, File outputDir, LegacyImportKey credentials,
      java.util.function.BooleanSupplier cancelled,
      java.util.function.BiConsumer<Integer, Integer> progress) throws IOException {
    try (FileInputStream idx = new FileInputStream(index);
         FileInputStream data = new FileInputStream(blob)) {
      return importPair(channelSource(idx.getChannel()), channelSource(data.getChannel()),
          outputDir, credentials, cancelled, progress);
    } finally {
      if (credentials != null) credentials.close();
    }
  }

  public static ImportResult importPair(Source index, Source blob, File outputDir,
      LegacyImportKey credentials, java.util.function.BooleanSupplier cancelled,
      java.util.function.BiConsumer<Integer, Integer> progress) throws IOException {
    if (credentials == null) throw new IllegalArgumentException("An import key is required.");
    if (cancelled == null) throw new IllegalArgumentException("A cancellation signal is required.");
    if (progress == null) progress = (done, total) -> { };
    try (LegacyImportKey owned = credentials) {
      return importWithKey(index, blob, outputDir, owned.key(), owned.iv(), cancelled, progress);
    }
  }

  /**
   * Checks whether credentials can unlock the first index-referenced record, without consuming
   * them. Decoding one record costs a fraction of a full import, so a key table can be tried
   * in order before committing to the multi-thousand-record pass. Returns false for any
   * unreadable pair, unsupported layout, or key that does not decode; it never throws.
   */
  public static boolean probeKey(File index, File blob, LegacyImportKey credentials) {
    try (FileInputStream idx = new FileInputStream(index);
         FileInputStream data = new FileInputStream(blob)) {
      return probeKey(channelSource(idx.getChannel()), channelSource(data.getChannel()), credentials);
    } catch (IOException unavailable) { return false; }
  }

  public static boolean probeKey(Source index, Source blob, LegacyImportKey credentials) {
    if (credentials == null) return false;
    try {
      if (blob.length() <= 0 || blob.length() > MAX_BLOB_BYTES) return false;
      byte[] indexBytes = readBounded(index, 16 * 1024 * 1024);
      List<ShubIndexProbe.TitleRecord> titles = ShubIndexProbe.decodeTitleRecords(indexBytes);
      if (titles.isEmpty()) return false;
      long[] trailing = ShubIndexProbe.trailingUInt32Values(indexBytes);
      long[] titleBlocks = new long[titles.size()];
      for (int i = 0; i < titles.size(); i++) titleBlocks[i] = titles.get(i).opaqueB;
      int[] keypadNumbers = ShubIndexProbe.keypadNumbers(titleBlocks, trailing);
      boolean numbered = keypadNumbers.length > 0;
      ArrayList<Long> records = locateRecordStarts(blob, titleBlocks,
          numbered ? new long[0] : trailing, () -> false);
      byte[] payload = decodeRecord(blob, records.get(0), credentials.key(), credentials.iv(), () -> false);
      return extension(payload) != null;
    } catch (Exception unable) {
      return false;
    }
  }

  private static ImportResult importWithKey(
      Source index, Source blob, File outputDir, byte[] key, byte[] iv,
      java.util.function.BooleanSupplier cancelled,
      java.util.function.BiConsumer<Integer, Integer> progress) throws IOException {
    checkCancelled(cancelled);
    if (blob.length() <= 0 || blob.length() > MAX_BLOB_BYTES) throw new IOException("ShubBlob exceeds 1 GiB limit");
    byte[] indexBytes = readBounded(index, 16 * 1024 * 1024);
    List<ShubIndexProbe.TitleRecord> titles = ShubIndexProbe.decodeTitleRecords(indexBytes);
    if (titles.isEmpty()) throw new IOException("The Shub index has no title records");
    // The kind-5 metadata table is the singer table; titles index into it.
    List<String> artistTable = ShubIndexProbe.decodeArtistTable(indexBytes);
    long[] trailing = ShubIndexProbe.trailingUInt32Values(indexBytes);
    long[] titleBlocks = new long[titles.size()];
    for (int i = 0; i < titles.size(); i++) titleBlocks[i] = titles.get(i).opaqueB;
    int[] keypadNumbers = ShubIndexProbe.keypadNumbers(titleBlocks, trailing);
    boolean numbered = keypadNumbers.length > 0;
    // The tagged layout uses per-title blocks for payloads, not the trailing words.
    ArrayList<Long> records = locateRecordStarts(blob, titleBlocks,
        numbered ? new long[0] : trailing, cancelled);
    if (!outputDir.isDirectory() && !outputDir.mkdirs()) throw new IOException("Cannot create legacy import directory");
    ArrayList<DecodedSong> songs = new ArrayList<>();
    ArrayList<ImportError> errors = new ArrayList<>();
    ArrayList<File> createdFiles = new ArrayList<>();
    try {
      for (int i = 0; i < titles.size(); i++) {
        checkCancelled(cancelled);
        if (i % 200 == 0) progress.accept(i, titles.size());
        try {
          byte[] payload = decodeRecord(blob, records.get(i), key, iv, cancelled);
          String title = titles.get(i).title;
          String ext = extension(payload);
          if (ext == null) throw new IOException("Decoded payload is not MIDI, WAV or MP3");
          String fileName = safe(title) + "-" + i + ext;
          File out = write(outputDir, fileName, payload);
          createdFiles.add(out);
          String sourceCode = numbered ? SongCodes.format(keypadNumbers[i]) : "";
          int artistIndex = ShubIndexProbe.artistIndex(titles.get(i).opaqueA);
          String artist = artistIndex >= 0 && artistIndex < artistTable.size()
              ? artistTable.get(artistIndex) : "";
          songs.add(new DecodedSong(UUID.randomUUID().toString(), title.isEmpty() ? "Legacy song " + i : title,
              fileName, sourceCode, artist, out, signature(payload), payload.length, i + 1));
        } catch (InterruptedIOException cancelledImport) {
          throw cancelledImport;
        } catch (Exception failure) {
          checkCancelled(cancelled);
          errors.add(new ImportError(i, failure.getMessage() == null ? "Decode failed" : failure.getMessage()));
        }
      }
      progress.accept(titles.size(), titles.size());
      int skipped = records.size() - songs.size();
      return new ImportResult(records.size(), songs.size(), skipped, songs, errors);
    } catch (IOException | RuntimeException failure) {
      for (File created : createdFiles) created.delete();
      throw failure;
    }
  }

  static ArrayList<Long> locateRecordStarts(File blob, long[] titleBlocks, long[] offsets)
      throws IOException {
    try (FileInputStream input = new FileInputStream(blob)) {
      return locateRecordStarts(channelSource(input.getChannel()), titleBlocks, offsets, () -> false);
    }
  }

  static ArrayList<Long> locateRecordStarts(
      Source blob, long[] titleBlocks, long[] offsets,
      java.util.function.BooleanSupplier cancelled) throws IOException {
    checkCancelled(cancelled);
    // This index variant stores a 2 KiB block address at title-record byte 8.
    // Validate both known layouts; never substitute physical scan order for titles.
    long[] blockOffsets = new long[titleBlocks.length];
    for (int i = 0; i < titleBlocks.length; i++) blockOffsets[i] = titleBlocks[i] * 2048L;
    boolean blocksValid = blockOffsets.length > 0
        && indexedOffsetsPointToRecords(blob, blockOffsets, cancelled);
    boolean bytesValid = offsets.length == titleBlocks.length && offsets.length > 0
        && indexedOffsetsPointToRecords(blob, offsets, cancelled);
    if (blocksValid && bytesValid && !Arrays.equals(blockOffsets, offsets)) {
      throw new IOException("The index contains conflicting song record addresses");
    }
    if (!blocksValid && !bytesValid) {
      throw new IOException("The index does not identify valid song records in this blob");
    }
    long[] selected = blocksValid ? blockOffsets : offsets;
    ArrayList<Long> records = new ArrayList<>(selected.length);
    for (long offset : selected) {
      checkCancelled(cancelled);
      records.add(offset);
    }
    return records;
  }

  private static boolean indexedOffsetsPointToRecords(
      Source blob, long[] offsets, java.util.function.BooleanSupplier cancelled)
      throws IOException {
    long length = blob.length();
    HashSet<Long> seen = new HashSet<>();
    {
      for (long offset : offsets) {
        checkCancelled(cancelled);
        if (offset < 0 || offset > length - 13 || !seen.add(offset)) return false;
        byte[] header = new byte[13];
        blob.readFully(offset, header);
        if (header[0] != 'M' || header[1] != 'K' || header[2] != 'M'
            || header[3] != 'D' || header[4] != 1) return false;
        long decoded = u32(header, 5);
        long compressed = u32(header, 9);
        if (decoded <= 0 || decoded > MAX_PAYLOAD_BYTES
            || compressed <= 0 || compressed > MAX_PAYLOAD_BYTES) return false;
        long encryptedBytes = ((compressed + 15) / 16) * 16;
        if (offset + 13 + encryptedBytes > length) return false;
      }
    }
    return true;
  }

  private static byte[] decodeRecord(
      Source blob, long start, byte[] key, byte[] iv,
      java.util.function.BooleanSupplier cancelled)
      throws IOException, GeneralSecurityException {
    checkCancelled(cancelled);
    {
      byte[] header = new byte[13];
      blob.readFully(start, header);
      if (header[0] != 'M' || header[1] != 'K' || header[2] != 'M'
          || header[3] != 'D' || header[4] != 1) {
        throw new IOException("Invalid MKMD header");
      }
      long decoded = u32(header, 5), compressed = u32(header, 9);
      if (decoded <= 0 || decoded > MAX_PAYLOAD_BYTES
          || compressed <= 0 || compressed > MAX_PAYLOAD_BYTES) {
        throw new IOException("MKMD size exceeds limit");
      }
      int encrypted = (int) (((compressed + 15) / 16) * 16);
      byte[] cipher = new byte[encrypted];
      blob.readFully(start + 13, cipher);
      checkCancelled(cancelled);
      javax.crypto.Cipher aes = javax.crypto.Cipher.getInstance("AES/CBC/NoPadding");
      aes.init(javax.crypto.Cipher.DECRYPT_MODE,
          new javax.crypto.spec.SecretKeySpec(key, "AES"),
          new javax.crypto.spec.IvParameterSpec(iv));
      byte[] plain = aes.doFinal(cipher);
      checkCancelled(cancelled);
      return inflateExact(plain, (int) compressed, decoded, new Inflater(true), cancelled);
    }
  }

  static byte[] inflateExact(byte[] plain, int compressedBytes, long decodedBytes)
      throws IOException {
    return inflateExact(plain, compressedBytes, decodedBytes, new Inflater(true), () -> false);
  }

  static byte[] inflateExact(
      byte[] plain, int compressedBytes, long decodedBytes, Inflater inflater)
      throws IOException {
    return inflateExact(plain, compressedBytes, decodedBytes, inflater, () -> false);
  }

  static byte[] inflateExact(
      byte[] plain, int compressedBytes, long decodedBytes, Inflater inflater,
      java.util.function.BooleanSupplier cancelled) throws IOException {
    try {
      if (compressedBytes <= 0 || compressedBytes > plain.length
          || decodedBytes <= 0 || decodedBytes > MAX_PAYLOAD_BYTES) {
        throw new IOException("MKMD compressed bounds are invalid");
      }
      inflater.setInput(plain, 0, compressedBytes);
      ByteArrayOutputStream out =
          new ByteArrayOutputStream((int) Math.min(decodedBytes, 1 << 20));
      byte[] buffer = new byte[8192];
      while (!inflater.finished()) {
        checkCancelled(cancelled);
        int count = inflater.inflate(buffer);
        if (count > 0) {
          out.write(buffer, 0, count);
          if (out.size() > decodedBytes) {
            throw new IOException("Inflated payload exceeds declared size");
          }
          continue;
        }
        if (inflater.needsDictionary()) {
          throw new IOException("MKMD compressed stream requires an unsupported dictionary");
        }
        if (inflater.needsInput()) {
          throw new IOException("MKMD compressed stream is truncated");
        }
        throw new IOException("MKMD inflater made no progress");
      }
      byte[] payload = out.toByteArray();
      if (payload.length != decodedBytes) {
        throw new IOException("Decoded size mismatch");
      }
      return payload;
    } catch (java.util.zip.DataFormatException malformed) {
      throw new IOException("MKMD compression failed", malformed);
    } finally {
      // Inflater owns native zlib state and must be ended on every path.
      inflater.end();
    }
  }

  private static void checkCancelled(java.util.function.BooleanSupplier cancelled)
      throws InterruptedIOException {
    if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) {
      throw new InterruptedIOException("Legacy import cancelled");
    }
  }

  private static long u32(byte[] b,int o){return (b[o]&255L)|((b[o+1]&255L)<<8)|((b[o+2]&255L)<<16)|((b[o+3]&255L)<<24);}
  private static byte[] readBounded(Source source, int max) throws IOException {
    long length = source.length();
    if (length <= 0 || length > max) throw new IOException("Index exceeds limit or is empty");
    byte[] bytes = new byte[(int) length];
    source.readFully(0, bytes);
    return bytes;
  }
  private static File write(File dir,String name,byte[] data)throws IOException{File f=new File(dir,name),t=File.createTempFile("legacy-",".tmp",dir);try(FileOutputStream o=new FileOutputStream(t)){o.write(data);o.getFD().sync();}if(!t.renameTo(f))throw new IOException("Cannot save decoded song");return f;}
  private static String safe(String s){StringBuilder b=new StringBuilder();for(char c:s.toCharArray())b.append(Character.isLetterOrDigit(c)||c==' '||c=='-'||c=='_'?c:'_');String x=b.toString().trim();return x.isEmpty()?"legacy-song":x;}
  private static String extension(byte[] p){if(p.length>=4&&p[0]=='M'&&p[1]=='T'&&p[2]=='h'&&p[3]=='d')return ".mid";if(p.length>=12&&p[0]=='R'&&p[1]=='I'&&p[2]=='F'&&p[3]=='F'&&p[8]=='W'&&p[9]=='A'&&p[10]=='V'&&p[11]=='E')return ".wav";if(p.length>=3&&p[0]=='I'&&p[1]=='D'&&p[2]=='3')return ".mp3";return null;}
  private static MkmdDecoder.Signature signature(byte[] p){String e=extension(p);return ".mid".equals(e)?MkmdDecoder.Signature.STANDARD_MIDI:".wav".equals(e)?MkmdDecoder.Signature.WAVE:".mp3".equals(e)?MkmdDecoder.Signature.MP3_ID3:MkmdDecoder.Signature.UNKNOWN;}
}
