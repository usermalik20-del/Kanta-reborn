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
 * <p>Every page is a full-bleed navy canvas with the KANTA wordmark in the header, a cyan
 * rule under it, one hairline between entries (plus subtle alternating row shading) and a
 * footer carrying the KANTA mark and "Page N of M".
 *
 * <p>Text stays on the base-14 Helvetica faces (no font embedding) and the only binary in
 * the file is the DCTDecode wordmark XObject, so even tens of thousands of songs stay
 * small. The writer is byte-exact: each xref entry is the byte offset of its object.
 */
public final class SongbookPdf {
  private static final int PAGE_WIDTH = 612;
  private static final int PAGE_HEIGHT = 792;
  // Page 1 trades rows for a taller logo/album-title hero.
  private static final int ROWS_FIRST_PAGE = 25;
  private static final int ROWS_PER_PAGE = 32;
  private static final int ROW_HEIGHT = 19;
  private static final int MARGIN = 48;
  private static final int COL_CODE = 52;
  private static final int COL_TITLE = 112;
  private static final int COL_ARTIST = 372;
  private static final int COL_RIGHT = 564;
  private static final int CODE_MAX = 9;
  private static final int TITLE_MAX = 46;
  private static final int SINGER_MAX = 34;

  // KANTA brand tokens (docs/DESIGN_SYSTEM.md; ui/KantaTheme.java): navy canvas, cyan accent,
  // near-white primary text, muted periwinkle text, blue-grey hairline; dark is the brand.
  private static final String CANVAS = "0.031 0.055 0.102"; // #080E1A
  private static final String PANEL = "0.055 0.082 0.149"; // #0E1526 header panel / row shading
  private static final String CYAN = "0.373 0.820 0.851"; // #5FD1D9
  private static final String TEXT = "0.949 0.957 1.000"; // #F2F4FF
  private static final String MUTED = "0.667 0.698 0.835"; // #AAB2D5
  private static final String RULE = "0.137 0.165 0.271"; // #232A45 hairline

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
    int pageCount = 1;
    for (int capacity = ROWS_FIRST_PAGE; capacity < tracks.size(); capacity += ROWS_PER_PAGE) {
      pageCount++;
    }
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
    String meta = "KANTA Songbook - " + tracks.size() + (tracks.size() == 1 ? " song" : " songs");
    String issued = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US));
    for (int page = 0; page < pageCount; page++) {
      int from = page == 0 ? 0 : ROWS_FIRST_PAGE + (page - 1) * ROWS_PER_PAGE;
      int rows = page == 0 ? ROWS_FIRST_PAGE : ROWS_PER_PAGE;
      int to = Math.min(tracks.size(), from + rows);
      int pageObj = 6 + 2 * page;
      int contentObj = 7 + 2 * page;
      offsets[pageObj] = put(out, pageObj + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "
          + PAGE_WIDTH + " " + PAGE_HEIGHT + "]\n/Contents " + contentObj + " 0 R\n/Resources <<"
          + " /Font << /F1 3 0 R /F2 4 0 R >> /XObject << /Im0 5 0 R >> >> >>\nendobj\n");
      byte[] body = pageContent(page, pageCount, heading, meta, issued, tracks, from, to - from)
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
  /** Emits the content stream for one page: brand chrome, entries and footer. */
  private static String pageContent(int page, int pageCount, String heading, String meta,
      String issued, List<Song> tracks, int from, int count) {
    boolean hero = page == 0;
    int panelY = hero ? 642 : 700;
    int contentTop = hero ? 560 : 688;
    StringBuilder sb = new StringBuilder(8192);
    // Full-bleed navy canvas, then the header panel.
    sb.append(CANVAS).append(" rg\n0 0 ").append(PAGE_WIDTH).append(' ').append(PAGE_HEIGHT)
        .append(" re f\n");
    sb.append(PANEL).append(" rg\n0 ").append(panelY).append(' ').append(PAGE_WIDTH).append(' ')
        .append(PAGE_HEIGHT - panelY).append(" re f\n");
    // Subtle alternating row shading (#0E1526 over the canvas) on every second entry.
    for (int i = 1; i < count; i += 2) {
      sb.append("0 ").append(contentTop - ROW_HEIGHT * (i + 1)).append(' ').append(PAGE_WIDTH)
          .append(' ').append(ROW_HEIGHT).append(" re f\n");
    }
    // A hairline under every entry keeps rows readable at print size.
    sb.append(RULE).append(" RG\n0.5 w\n");
    for (int i = 0; i < count; i++) {
      int y = contentTop - ROW_HEIGHT * (i + 1);
      sb.append(MARGIN).append(' ').append(y).append(" m ").append(COL_RIGHT).append(' ')
          .append(y).append(" l S\n");
    }
    // Cyan rule under the header panel.
    sb.append(CYAN).append(" RG\n0.8 w\n0 ").append(panelY).append(" m ").append(PAGE_WIDTH)
        .append(' ').append(panelY).append(" l S\n");
    // Footer hairline.
    sb.append(RULE).append(" RG\n0.5 w\n").append(MARGIN).append(" 54 m ").append(COL_RIGHT)
        .append(" 54 l S\n");
    // KANTA wordmark: hero size on page 1, a compact mark on the running pages.
    int logoW = hero ? 200 : 100;
    int logoH = Math.round(logoW * SongbookLogo.HEIGHT / (float) SongbookLogo.WIDTH);
    int logoY = PAGE_HEIGHT - (hero ? 29 : 24) - logoH;
    sb.append("q\n").append(logoW).append(" 0 0 ").append(logoH).append(' ').append(MARGIN)
        .append(' ').append(logoY).append(" cm\n/Im0 Do\nQ\n");
    // Album title + document meta.
    if (hero) {
      text(sb, "F2", 20, CYAN, MARGIN, 600, fit(heading, 20, true, COL_RIGHT - MARGIN));
      text(sb, "F1", 9, MUTED, MARGIN, 578, fit(meta, 9, false, COL_RIGHT - MARGIN));
      // The issuing date balances the hero band next to the oversized wordmark.
      text(sb, "F1", 9.5, MUTED, COL_RIGHT - advance(issued, 9.5, false), 674, issued);
    } else {
      int x = MARGIN + logoW + 16;
      String running = meta + " - " + issued;
      text(sb, "F2", 13, CYAN, x, 748, fit(heading, 13, true, COL_RIGHT - x));
      text(sb, "F1", 8.5, MUTED, x, 730, fit(running, 8.5, false, COL_RIGHT - x));
    }
    // Entry rows: code in bold cyan, title in primary text, singer in muted text.
    rowcolumn(sb, tracks, from, count, contentTop, COL_CODE, "F2", 9.5, CYAN, true, CODE_MAX,
        COL_TITLE - COL_CODE - 8, 0);
    rowcolumn(sb, tracks, from, count, contentTop, COL_TITLE, "F1", 10, TEXT, false, TITLE_MAX,
        COL_ARTIST - COL_TITLE - 10, 1);
    rowcolumn(sb, tracks, from, count, contentTop, COL_ARTIST, "F1", 9, MUTED, false, SINGER_MAX,
        COL_RIGHT - COL_ARTIST, 2);
    // Footer: KANTA mark on the left, "Page N of M" right-aligned.
    text(sb, "F2", 8.5, CYAN, MARGIN, 38, "KANTA");
    String pageLabel = "Page " + (page + 1) + " of " + pageCount;
    text(sb, "F1", 8, MUTED, COL_RIGHT - advance(pageLabel, 8, false), 38, pageLabel);
    return sb.toString();
  }

  /**
   * Draws one text column of the entry table. {@code column} selects which {@link Song} field
   * is printed: 0 is {@code song.code}, 1 is {@code song.title}, 2 is {@code song.artist}.
   */
  private static void rowcolumn(StringBuilder sb, List<Song> tracks, int from, int count,
      int contentTop, int x, String font, double size, String color, boolean bold, int charMax,
      int maxWidth, int column) {
    if (count <= 0) return;
    sb.append(color).append(" rg\nBT\n/").append(font).append(' ').append(num(size)).append(" Tf\n");
    for (int i = 0; i < count; i++) {
      Song song = tracks.get(from + i);
      String value = column == 0 ? song.code : column == 1 ? song.title : song.artist;
      int y = contentTop - ROW_HEIGHT * (i + 1) + 6;
      sb.append("1 0 0 1 ").append(x).append(' ').append(y).append(" Tm (")
          .append(esc(fit(truncate(value, charMax), size, bold, maxWidth))).append(") Tj\n");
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
