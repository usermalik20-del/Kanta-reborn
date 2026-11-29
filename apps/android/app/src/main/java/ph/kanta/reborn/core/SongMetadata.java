package ph.kanta.reborn.core;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Best-effort title/artist metadata for imported song files.
 *
 * <p>Every method is bounded (fixed read windows, no full-file scans) and fails soft
 * with empty strings: recovering a singer name must never block or fail an import.
 */
public final class SongMetadata {

  /** Title and/or artist; either field may be empty when the file does not carry it. */
  public static final class Parsed {
    public final String title;
    public final String artist;

    Parsed(String title, String artist) {
      this.title = title;
      this.artist = artist;
    }
  }

  private SongMetadata() {}

  /**
   * MP3: ID3v2.3/2.4 text frames (TIT2 title, TPE1 lead artist, TPE2 band) with an
   * ID3v1 fallback. Raw MP3s without tags yield empty strings.
   */
  public static Parsed mp3(File file) {
    try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
      long length = in.length();
      if (length < 10) return new Parsed("", "");
      String id3Title = "", id3Artist = "";
      byte[] head = new byte[10];
      in.seek(0);
      in.readFully(head);
      if (head[0] == 'I' && head[1] == 'D' && head[2] == '3') {
        int version = head[3] & 0xFF;
        boolean v3 = version == 3, v4 = version == 4;
        if ((v3 || v4) && (head[5] & 0x40) == 0) {
          // No extended header to step over.
          int size = ((head[6] & 0x7F) << 21) | ((head[7] & 0x7F) << 14)
              | ((head[8] & 0x7F) << 7) | (head[9] & 0x7F);
          if (size > 0 && size <= 1_048_576) {
            byte[] tag = new byte[size];
            in.readFully(tag);
            int pos = 0;
            while (pos + 10 <= tag.length) {
              int first = tag[pos] & 0xFF;
              if (first == 0 || (first < 0x30 || first > 0x39) && (first < 0x41 || first > 0x5A))
                break; // padding or not an A-Z0-9 frame id
              String id = new String(tag, pos, 4, StandardCharsets.US_ASCII);
              long frameSize = v4
                  ? ((tag[pos + 4] & 0x7F) << 21) | ((tag[pos + 5] & 0x7F) << 14)
                      | ((tag[pos + 6] & 0x7F) << 7) | (tag[pos + 7] & 0x7F)
                  : ((tag[pos + 4] & 0xFF) << 24) | ((tag[pos + 5] & 0xFF) << 16)
                      | ((tag[pos + 6] & 0xFF) << 8) | (tag[pos + 7] & 0xFF);
              if (frameSize <= 1 || pos + 10 + frameSize > tag.length) break;
              String value = decodeTextFrame(tag, pos + 10, (int) frameSize);
              if (id.equals("TIT2") && id3Title.isEmpty()) id3Title = value;
              else if (id.equals("TPE1") && id3Artist.isEmpty()) id3Artist = value;
              else if (id.equals("TPE2") && id3Artist.isEmpty()) id3Artist = value;
              pos += 10 + (int) frameSize;
            }
          }
        }
      }
      if (length >= 128) {
        byte[] tail = new byte[128];
        in.seek(length - 128);
        in.readFully(tail);
        if (tail[0] == 'T' && tail[1] == 'A' && tail[2] == 'G') {
          Charset legacy = Charset.forName("ISO-8859-1");
          if (id3Title.isEmpty())
            id3Title = clean(new String(tail, 3, 30, legacy));
          if (id3Artist.isEmpty())
            id3Artist = clean(new String(tail, 33, 30, legacy));
        }
      }
      return new Parsed(id3Title, id3Artist);
    } catch (IOException | RuntimeException unavailable) {
      return new Parsed("", "");
    }
  }

  /** WAV: RIFF LIST/INFO chunks (INAM title, IART then IPRD artist). */
  public static Parsed wav(File file) {
    try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
      long length = in.length();
      if (length < 44) return new Parsed("", "");
      byte[] head = new byte[12];
      in.seek(0);
      in.readFully(head);
      if (!"RIFF".equals(new String(head, 0, 4, StandardCharsets.US_ASCII))
          || !"WAVE".equals(new String(head, 8, 4, StandardCharsets.US_ASCII)))
        return new Parsed("", "");
      String title = "", artist = "";
      byte[] tag = new byte[8];
      int pos = 12;
      long bound = Math.min(length, 1_048_576L);
      while (pos + 8 <= bound) {
        in.seek(pos);
        in.readFully(tag);
        int chunkSize = (tag[4] & 0xFF) | ((tag[5] & 0xFF) << 8)
            | ((tag[6] & 0xFF) << 16) | ((tag[7] & 0xFF) << 24);
        String id = new String(tag, 0, 4, StandardCharsets.US_ASCII);
        if (chunkSize < 0) break;
        if (id.equals("data")) break;
        if (id.equals("LIST") && chunkSize >= 8 && pos + 8 + (long) chunkSize <= bound) {
          byte[] listType = new byte[4];
          in.seek(pos + 8);
          in.readFully(listType);
          if ("INFO".equals(new String(listType, StandardCharsets.US_ASCII))) {
            int lpos = pos + 12;
            int listEnd = pos + 8 + chunkSize;
            while (lpos + 8 <= listEnd) {
              in.seek(lpos);
              in.readFully(tag);
              int subSize = (tag[4] & 0xFF) | ((tag[5] & 0xFF) << 8)
                  | ((tag[6] & 0xFF) << 16) | ((tag[7] & 0xFF) << 24);
              String sid = new String(tag, 0, 4, StandardCharsets.US_ASCII);
              if (subSize <= 0 || lpos + 8 + (long) subSize > listEnd) break;
              if (subSize <= 256) {
                byte[] payload = new byte[subSize];
                in.seek(lpos + 8);
                in.readFully(payload);
                String value = clean(new String(payload, StandardCharsets.ISO_8859_1));
                if (sid.equals("INAM") && title.isEmpty()) title = value;
                else if (sid.equals("IART") && artist.isEmpty()) artist = value;
                else if (sid.equals("IPRD") && artist.isEmpty()) artist = value;
              }
              lpos += 8 + subSize + (subSize & 1);
            }
          }
        }
        pos += 8 + chunkSize + (chunkSize & 1);
      }
      return new Parsed(title, artist);
    } catch (IOException | RuntimeException unavailable) {
      return new Parsed("", "");
    }
  }

  /**
   * "Artist - Title" filename convention: both sides non-empty, artist bounded.
   * Returns {artist, title} or null when the name does not follow the convention.
   */
  public static String[] artistTitleFromFileName(String baseName) {
    if (baseName == null) return null;
    int dash = baseName.indexOf(" - ");
    if (dash <= 0) return null;
    String artist = baseName.substring(0, dash).trim();
    String title = baseName.substring(dash + 3).trim();
    if (artist.isEmpty() || title.isEmpty() || artist.length() > 60) return null;
    return new String[] {artist, title};
  }

  private static String decodeTextFrame(byte[] tag, int offset, int size) {
    if (size < 1) return "";
    int encoding = tag[offset] & 0xFF;
    int textLength = size - 1;
    int start = offset + 1;
    Charset charset;
    switch (encoding) {
      case 1: // UTF-16 with BOM
        if (textLength < 2) return "";
        boolean bigEndian = (tag[start] & 0xFF) == 0xFE;
        charset = bigEndian ? Charset.forName("UTF-16BE") : StandardCharsets.UTF_16LE;
        start += 2;
        textLength -= 2;
        break;
      case 2:
        charset = Charset.forName("UTF-16BE");
        break;
      case 3:
        charset = StandardCharsets.UTF_8;
        break;
      default:
        charset = Charset.forName("ISO-8859-1");
        break;
    }
    if (textLength <= 0) return "";
    byte[] text = Arrays.copyOfRange(tag, start, start + textLength);
    return clean(new String(text, charset));
  }

  /** Drops null separators, trims, and folds to a single plain string. */
  static String clean(String raw) {
    if (raw == null) return "";
    return raw.replace('\0', ' ').trim();
  }
}
