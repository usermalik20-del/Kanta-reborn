package ph.kanta.reborn.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * KANTA-branded PDF 1.4 writer for generated songbooks.
 *
 * <p>Every page is a white canvas with the KANTA wordmark in the header (album title and
 * song count beside it), a brand-blue rule under the header, and the entries laid out as
 * three equal columns of {@code Title | Song number | Singer}, filled column by column.
 * A hairline closes every row, light vertical rules separate the columns, and the footer
 * carries the KANTA mark and "Page N of M".
 *
 * <p>Text stays on the base-14 Helvetica faces (no font embedding) and the only binary in
 * the file is the DCTDecode wordmark XObject, so even tens of thousands of songs stay
 * small. The writer is byte-exact: each xref entry is the byte offset of its object.
 */
public final class SongbookPdf {
  private static final int PAGE_WIDTH = 612;
  private static final int PAGE_HEIGHT = 792;
  private static final int MARGIN = 36;
  private static final int CONTENT_RIGHT = 576;
  // Three equal columns (173pt) separated by 10pt gutters: 36..576 across the page.
  private static final int COLUMN_WIDTH = 173;
  private static final int COLUMN_PITCH = 183;
  private static final int HEADER_DIVIDER_Y = 716;
  private static final int BODY_TOP = 702;
  private static final int ROW_HEIGHT = 17;
  private static final int ROWS_PER_COLUMN = 37;
  private static final int SONGS_PER_PAGE = 3 * ROWS_PER_COLUMN;
  private static final int FOOTER_RULE_Y = 48;
  private static final int FOOTER_BASELINE = 34;
  private static final int LOGO_W = 104;
  private static final int LOGO_H = 48;
  private static final int CODE_MAX = 9;
  private static final int TITLE_MAX = 40;
  private static final int SINGER_MAX = 30;

  // Print palette on white: navy KANTA ink for titles and codes, the app's brand blue for
  // the divider and footer mark, muted grey for singers, light grey hairlines.
  private static final String CANVAS = "1.000 1.000 1.000"; // #FFFFFF
  private static final String NAVY = "0.031 0.055 0.102"; // #080E1A
  private static final String ACCENT = "0.102 0.612 1.000"; // #1A9CFF
  private static final String MUTED = "0.420 0.447 0.502"; // #6B7280
  private static final String RULE = "0.898 0.906 0.922"; // #E5E7EB

  // Helvetica AFM advance widths (1/1000 em) for ASCII 32..126, four digits each. Used only
  // to right-align the footer page label and to keep columns inside their boxes.
  private static final String WIDTH_TABLE =
      "02780278035505560556088906670191033303330389058402780333027802780556055605560556" +
      "05560556055605560556055602780278058405840584055610150667066707220722066706110778" +
      "07220278050006670556083307220778066707780722066706110722066709440667066706110278" +
      "02780278046905560333055605560500055605560278055605560222022205000222083305560556" +
      "055605560333050002780556050007220500050005000334026003340584";
  private static final int[] WIDTHS = widths();

  private SongbookPdf() {}

  /** Builds the branded songbook PDF for one library source. */
  public static byte[] build(String albumName, List<Song> tracks) throws IOException {
    if (tracks == null || tracks.isEmpty()) throw new IOException("No songs to put in the songbook");
    int pageCount = (tracks.size() + SONGS_PER_PAGE - 1) / SONGS_PER_PAGE;
    int objectCount = 5 + 2 * pageCount;
    byte[] logo = SongbookLogo.jpeg();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
    long[] offsets = new long[objectCount + 1];
    offsets[1] = put(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
    StringBuilder kids = new StringBuilder();
    for (int i = 0; i < pageCount; i++) kids.append(6 + 2 * i).append(" 0 R ");
    offsets[2] = put(out, "2 0 obj\n<< /Type /Pages /Kids [" + kids + "] /Count " + pageCount
        + " >>\nendobj\n");
    offsets[3] = put(out,
        "3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica"
            + " /Encoding /WinAnsiEncoding >>\nendobj\n");
    offsets[4] = put(out,
        "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold"
            + " /Encoding /WinAnsiEncoding >>\nendobj\n");
    // The wordmark ships as a pre-encoded JPEG: no runtime decoding, /DCTDecode passthrough.
    offsets[5] = put(out, "5 0 obj\n<< /Type /XObject /Subtype /Image /Width " + SongbookLogo.WIDTH
        + " /Height " + SongbookLogo.HEIGHT + " /ColorSpace /DeviceRGB /BitsPerComponent 8"
        + " /Filter /DCTDecode /Length " + logo.length + " >>\nstream\n");
    out.write(logo, 0, logo.length);
    out.write("endstream\nendobj\n".getBytes(StandardCharsets.US_ASCII));
    String heading = albumName == null || albumName.trim().isEmpty()
        ? "KANTA Songbook" : albumName.trim();
    String meta = tracks.size() + (tracks.size() == 1 ? " song" : " songs") + " - "
        + LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US));
    for (int page = 0; page < pageCount; page++) {
      int from = page * SONGS_PER_PAGE;
      int to = Math.min(tracks.size(), from + SONGS_PER_PAGE);
      int pageObj = 6 + 2 * page;
      int contentObj = 7 + 2 * page;
      offsets[pageObj] = put(out, pageObj + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "
          + PAGE_WIDTH + " " + PAGE_HEIGHT + "]\n/Contents " + contentObj + " 0 R\n/Resources <<"
          + " /Font << /F1 3 0 R /F2 4 0 R >> /XObject << /Im0 5 0 R >> >> >>\nendobj\n");
      byte[] body = pageContent(page, pageCount, heading, meta, tracks, from, to - from)
          .getBytes(StandardCharsets.ISO_8859_1);
      offsets[contentObj] = put(out, contentObj + " 0 obj\n<< /Length " + body.length
          + " >>\nstream\n");
      out.write(body, 0, body.length);
      out.write("endstream\nendobj\n".getBytes(StandardCharsets.US_ASCII));
    }
    long xref = out.size();
    StringBuilder table = new StringBuilder("xref\n0 ").append(objectCount + 1).append('\n');
    table.append("0000000000 65535 f \n");
    for (int i = 1; i <= objectCount; i++) {
      table.append(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
    }
    table.append("trailer\n<< /Size ").append(objectCount + 1).append(" /Root 1 0 R >>\n");
    table.append("startxref\n").append(xref).append('\n');
    table.append("%%EOF\n");
    out.write(table.toString().getBytes(StandardCharsets.US_ASCII));
    return out.toByteArray();
  }

  /** Emits the content stream for one page: white canvas, header, three columns, footer. */
  private static String pageContent(int page, int pageCount, String heading, String meta,
      List<Song> tracks, int from, int count) {
    int rowsPerColumn = (count + 2) / 3;
    int bodyBottom = BODY_TOP - ROW_HEIGHT * rowsPerColumn;
    StringBuilder sb = new StringBuilder(8192);
    // White page canvas; the KANTA wordmark sits in the header top-left.
    sb.append(CANVAS).append(" rg\n0 0 ").append(PAGE_WIDTH).append(' ').append(PAGE_HEIGHT)
        .append(" re f\n");
    sb.append("q\n").append(LOGO_W).append(" 0 0 ").append(LOGO_H).append(' ').append(MARGIN)
        .append(' ').append(PAGE_HEIGHT - 24 - LOGO_H).append(" cm\n/Im0 Do\nQ\n");
    int headerX = MARGIN + LOGO_W + 14;
    text(sb, "F2", 15, NAVY, headerX, 752, fit(heading, 15, true, CONTENT_RIGHT - headerX));
    text(sb, "F1", 8.5, MUTED, headerX, 735, fit(meta, 8.5, false, CONTENT_RIGHT - headerX));
    // Brand-blue rule dividing the header from the song list.
    sb.append(ACCENT).append(" RG\n1.2 w\n").append(MARGIN).append(' ').append(HEADER_DIVIDER_Y)
        .append(" m ").append(CONTENT_RIGHT).append(' ').append(HEADER_DIVIDER_Y).append(" l S\n");
    // Light vertical rules between the three columns.
    sb.append(RULE).append(" RG\n0.5 w\n");
    for (int c = 1; c < 3; c++) {
      int x = MARGIN + c * COLUMN_PITCH - 5;
      sb.append(x).append(' ').append(bodyBottom).append(" m ").append(x).append(' ')
          .append(BODY_TOP).append(" l S\n");
    }
    // Row hairlines: one under every printed row, per column.
    sb.append(RULE).append(" RG\n0.4 w\n");
    for (int c = 0; c < 3; c++) {
      int colX = MARGIN + c * COLUMN_PITCH;
      for (int i = 0; i < rowsPerColumn; i++) {
        if (c * rowsPerColumn + i >= count) break;
        int y = BODY_TOP - ROW_HEIGHT * (i + 1);
        sb.append(colX).append(' ').append(y).append(" m ").append(colX + COLUMN_WIDTH).append(' ')
            .append(y).append(" l S\n");
      }
    }
    // Entry text per column: title left, song number bold and right-aligned, singer muted.
    for (int c = 0; c < 3; c++) {
      int colX = MARGIN + c * COLUMN_PITCH;
      int start = from + c * rowsPerColumn;
      int rows = Math.min(rowsPerColumn, Math.max(0, from + count - start));
      if (rows <= 0) continue;
      column(sb, tracks, start, rows, colX + 4, -1, "F1", 8, NAVY, false, TITLE_MAX, 76, 1);
      column(sb, tracks, start, rows, 0, colX + 118, "F2", 8, NAVY, true, CODE_MAX, 34, 0);
      column(sb, tracks, start, rows, colX + 122, -1, "F1", 6.6, MUTED, false, SINGER_MAX, 48, 2);
    }
    // Footer: KANTA mark left, "Page N of M" right-aligned.
    sb.append(RULE).append(" RG\n0.5 w\n").append(MARGIN).append(' ').append(FOOTER_RULE_Y)
        .append(" m ").append(CONTENT_RIGHT).append(' ').append(FOOTER_RULE_Y).append(" l S\n");
    text(sb, "F2", 8, ACCENT, MARGIN, FOOTER_BASELINE, "KANTA Songbook");
    String pageLabel = "Page " + (page + 1) + " of " + pageCount;
    text(sb, "F1", 8, MUTED, CONTENT_RIGHT - advance(pageLabel, 8, false), FOOTER_BASELINE,
        pageLabel);
    return sb.toString();
  }

  /**
   * Draws one text column of the entry table for {@code count} rows starting at {@code from}.
   * {@code field} selects the {@link Song} value: 0 is {@code song.code}, 1 is
   * {@code song.title}, 2 is {@code song.artist}. When {@code rightEdge} is non-negative the
   * value is right-aligned so it ends at that x coordinate.
   */
  private static void column(StringBuilder sb, List<Song> tracks, int from, int count, int x,
      int rightEdge, String font, double size, String color, boolean bold, int charMax,
      int maxWidth, int field) {
    if (count <= 0) return;
    sb.append(color).append(" rg\nBT\n/").append(font).append(' ').append(num(size))
        .append(" Tf\n");
    for (int i = 0; i < count; i++) {
      Song song = tracks.get(from + i);
      String value = field == 0 ? song.code : field == 1 ? song.title : song.artist;
      String shown = fit(truncate(value, charMax), size, bold, maxWidth);
      int at = rightEdge >= 0 ? rightEdge - advance(shown, size, bold) : x;
      int y = BODY_TOP - ROW_HEIGHT * (i + 1) + 5;
      sb.append("1 0 0 1 ").append(at).append(' ').append(y).append(" Tm (").append(esc(shown))
          .append(") Tj\n");
    }
    sb.append("ET\n");
  }

  private static void text(StringBuilder sb, String font, double size, String color, int x, int y,
      String value) {
    sb.append(color).append(" rg\nBT\n/").append(font).append(' ').append(num(size))
        .append(" Tf\n1 0 0 1 ").append(x).append(' ').append(y).append(" Tm (")
        .append(esc(value)).append(") Tj\nET\n");
  }

  private static long put(ByteArrayOutputStream out, String piece) {
    long offset = out.size();
    byte[] bytes = piece.getBytes(StandardCharsets.US_ASCII);
    out.write(bytes, 0, bytes.length);
    return offset;
  }

  private static String num(double value) {
    return String.format(Locale.ROOT, "%.1f", value);
  }

  private static int[] widths() {
    int[] table = new int[WIDTH_TABLE.length() / 4];
    for (int i = 0; i < table.length; i++) {
      table[i] = Integer.parseInt(WIDTH_TABLE.substring(i * 4, i * 4 + 4));
    }
    return table;
  }

  /** Rough rendered width in points; bold faces run about 6% wider than their widths table. */
  private static int advance(String value, double size, boolean bold) {
    long units = 0;
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      units += c >= 32 && c <= 126 ? WIDTHS[c - 32] : 556;
    }
    return (int) Math.round(units * size / 1000.0 * (bold ? 1.06 : 1.0));
  }

  /** Shortens {@code value} with a trailing ellipsis until it fits {@code maxWidth} points. */
  private static String fit(String value, double size, boolean bold, int maxWidth) {
    if (value == null || value.isEmpty()) return "";
    if (advance(value, size, bold) <= maxWidth) return value;
    int keep = value.length();
    while (keep > 1 && advance(value.substring(0, keep) + "...", size, bold) > maxWidth) keep--;
    return value.substring(0, keep) + "...";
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
