package ph.kanta.reborn.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Minimal PDF 1.4 writer for generated songbooks: number, title and singer per line.
 *
 * <p>Uses the base-14 Helvetica faces (no font embedding), so even tens of thousands of
 * songs stay small. The output is deliberately plain: fixed columns on US Letter pages.
 */
public final class SongbookPdf {
  private static final int PAGE_WIDTH = 612;
  private static final int PAGE_HEIGHT = 792;
  private static final int LINES_PER_PAGE = 44;
  private static final int TITLE_MAX = 48;
  private static final int SINGER_MAX = 36;

  private SongbookPdf() {}

  public static byte[] build(String albumName, List<Song> tracks) throws IOException {
    if (tracks == null || tracks.isEmpty()) throw new IOException("No songs to put in the songbook");
    int pageCount = (tracks.size() + LINES_PER_PAGE - 1) / LINES_PER_PAGE;
    int objectCount = 4 + 2 * pageCount;
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
    long[] offsets = new long[objectCount + 1];
    offsets[1] = put(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
    StringBuilder kids = new StringBuilder();
    for (int i = 0; i < pageCount; i++) kids.append(5 + 2 * i).append(" 0 R ");
    offsets[2] = put(out, "2 0 obj\n<< /Type /Pages /Kids [" + kids + "] /Count " + pageCount
        + " >>\nendobj\n");
    offsets[3] = put(out, "3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n");
    offsets[4] = put(out, "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n");
    String heading = albumName == null || albumName.trim().isEmpty()
        ? "KANTA Songbook" : albumName.trim();
    String meta = "KANTA Songbook - " + tracks.size() + (tracks.size() == 1 ? " song" : " songs");
    for (int page = 0; page < pageCount; page++) {
      int from = page * LINES_PER_PAGE;
      int to = Math.min(tracks.size(), from + LINES_PER_PAGE);
      offsets[5 + 2 * page] = put(out,
          (5 + 2 * page) + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_WIDTH
              + " " + PAGE_HEIGHT + "]\n/Contents " + (6 + 2 * page) + " 0 R\n/Resources << /Font"
              + " << /F1 3 0 R /F2 4 0 R >> >> >>\nendobj\n");
      StringBuilder content = new StringBuilder();
      content.append("BT\n/F2 14 Tf\n1 0 0 1 40 752 Tm (").append(esc(heading)).append(") Tj\nET\n");
      content.append("BT\n/F1 9 Tf\n1 0 0 1 40 734 Tm (").append(esc(meta)).append(") Tj\nET\n");
      content.append("BT\n/F1 10 Tf\n");
      for (int i = from; i < to; i++) {
        Song song = tracks.get(i);
        int y = 712 - (i - from) * 15;
        content.append("1 0 0 1 40 ").append(y).append(" Tm (")
            .append(esc(song.code)).append(") Tj\n");
        content.append("1 0 0 1 104 ").append(y).append(" Tm (")
            .append(esc(truncate(song.title, TITLE_MAX))).append(") Tj\n");
        content.append("1 0 0 1 352 ").append(y).append(" Tm (")
            .append(esc(truncate(song.artist, SINGER_MAX))).append(") Tj\n");
      }
      content.append("ET\n");
      byte[] body = content.toString().getBytes(StandardCharsets.ISO_8859_1);
      offsets[6 + 2 * page] = put(out, (6 + 2 * page) + " 0 obj\n<< /Length " + body.length
          + " >>\nstream\n");
      out.write(body);
      out.write("endstream\nendobj\n".getBytes(StandardCharsets.US_ASCII));
    }
    long xref = out.size();
    StringBuilder table = new StringBuilder("xref\n0 ").append(objectCount + 1).append('\n');
    table.append("0000000000 65535 f \n");
    for (int i = 1; i <= objectCount; i++)
      table.append(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
    table.append("trailer\n<< /Size ").append(objectCount + 1).append(" /Root 1 0 R >>\n");
    table.append("startxref\n").append(xref).append('\n');
    table.append("%%EOF\n");
    out.write(table.toString().getBytes(StandardCharsets.US_ASCII));
    return out.toByteArray();
  }

  private static long put(ByteArrayOutputStream out, String piece) {
    long offset = out.size();
    byte[] bytes = piece.getBytes(StandardCharsets.US_ASCII);
    out.write(bytes, 0, bytes.length);
    return offset;
  }

  private static String truncate(String value, int max) {
    if (value == null) return "";
    String flat = value.replace('\n', ' ').replace('\r', ' ').trim();
    if (flat.length() <= max) return flat;
    return flat.substring(0, max - 3) + "...";
  }

  /** Helvetica's base-14 encoding only carries Latin-1; keep the text honest. */
  private static String esc(String value) {
    if (value == null) return "";
    StringBuilder out = new StringBuilder(value.length() + 8);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == '(') out.append("\\(");
      else if (c == ')') out.append("\\)");
      else if (c == '\\') out.append("\\\\");
      else if (c >= 0x20 && c <= 0xFF) out.append(c);
      else out.append('?');
    }
    return out.toString();
  }
}
