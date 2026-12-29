package ph.kanta.reborn.core.songbook;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import ph.kanta.reborn.core.Song;
import ph.kanta.reborn.core.SongbookPdf;

/**
 * Domain regression checks for the branded songbook PDF writer.
 *
 * <p>No framework dependency: the checks run on a server JVM before cloud CI spends emulator
 * minutes. Songs are synthetic, so no catalogue ever enters the repository. The writer is the
 * white, three-column print layout (Title | Song number | Singer per row, KANTA wordmark and a
 * brand-blue rule in the header); the old full-bleed navy design is negated, not just absent.
 */
public final class SongbookPdfRegressionTests {
  private static int checks;

  private static void check(boolean yes, String message) {
    checks++;
    if (!yes) throw new AssertionError(message);
  }

  private static List<Song> songs(int count) {
    List<Song> tracks = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      tracks.add(new Song("id" + i, "Track number " + i, "Artist " + i, "K-" + (1000 + i),
          "track" + i + ".mp3", false));
    }
    return tracks;
  }

  private static String text(byte[] pdf) {
    return new String(pdf, StandardCharsets.ISO_8859_1);
  }

  private static int count(String haystack, String needle) {
    int found = 0;
    int at = 0;
    while ((at = haystack.indexOf(needle, at)) >= 0) {
      found++;
      at += needle.length();
    }
    return found;
  }

  /** Page count as declared by the /Pages node. */
  private static int pages(byte[] pdf) {
    String pdfText = text(pdf);
    int pagesAt = pdfText.indexOf("/Type /Pages");
    check(pagesAt > 0, "the songbook PDF must carry a /Pages node");
    int countAt = pdfText.indexOf("/Count ", pagesAt);
    int end = countAt + 7;
    while (end < pdfText.length() && pdfText.charAt(end) >= '0' && pdfText.charAt(end) <= '9') {
      end++;
    }
    return Integer.parseInt(pdfText.substring(countAt + 7, end));
  }

  /** Verifies the xref table: every offset must land on its own "N 0 obj" header. */
  private static void checkXref(byte[] pdf) {
    String pdfText = text(pdf);
    int startAt = pdfText.lastIndexOf("startxref\n");
    check(startAt > 0, "the PDF must end with a startxref section");
    int end = startAt + "startxref\n".length();
    while (pdfText.charAt(end) >= '0' && pdfText.charAt(end) <= '9') end++;
    long xrefAt = Long.parseLong(pdfText.substring(startAt + "startxref\n".length(), end));
    check(pdfText.startsWith("xref\n", (int) xrefAt), "startxref must point at the xref table");
    int sizeAt = pdfText.indexOf("trailer\n<< /Size ", (int) xrefAt);
    check(sizeAt > 0, "the trailer must declare /Size");
    int sizeEnd = sizeAt + "trailer\n<< /Size ".length();
    while (pdfText.charAt(sizeEnd) >= '0' && pdfText.charAt(sizeEnd) <= '9') sizeEnd++;
    int size = Integer.parseInt(pdfText.substring(sizeAt + "trailer\n<< /Size ".length(), sizeEnd));
    String[] rows = pdfText.substring((int) xrefAt).split("\n");
    check(rows[0].equals("xref"), "xref table must start with the xref keyword");
    check(rows[2].equals("0000000000 65535 f "), "first xref entry must be the free object");
    int objects = size - 1;
    check(rows.length > objects + 2, "xref table must list every object");
    for (int i = 1; i <= objects; i++) {
      String row = rows[2 + i];
      check(row.endsWith(" 00000 n "), "xref entry " + i + " must be an in-use entry");
      long offset = Long.parseLong(row.substring(0, 10));
      String header = i + " 0 obj";
      check(pdfText.startsWith(header, (int) offset),
          "xref entry " + i + " must point at \"" + header + "\" but points at \""
              + pdfText.substring((int) offset, Math.min((int) offset + header.length(),
                  pdfText.length())) + "\"");
    }
    // Object 1 is the catalog, 2 the pages node, 3/4 the base-14 fonts, 5 the logo image.
    for (int i = 1; i <= 5; i++) {
      long offset = Long.parseLong(rows[2 + i].substring(0, 10));
      check(pdfText.startsWith(i + " 0 obj", (int) offset), "core object " + i + " must be intact");
    }
    check(pdfText.substring(pdfText.indexOf("5 0 obj\n")).startsWith("5 0 obj\n<< /Type /XObject"),
        "object 5 must be the logo XObject");
  }
  private static int intAfter(String text, int from) {
    int i = from;
    while (i < text.length() && !Character.isDigit(text.charAt(i))) i++;
    int start = i;
    while (i < text.length() && Character.isDigit(text.charAt(i))) i++;
    return Integer.parseInt(text.substring(start, i));
  }

  /**
   * Returns every page content stream, checking /Length against the real byte gap to
   * "endstream" on the way. The DCTDecode logo stream is verified separately by checkLogo.
   */
  private static List<String> contentStreams(byte[] pdf) {
    String pdfText = text(pdf);
    List<String> streams = new ArrayList<>();
    int at = 0;
    while (true) {
      int marker = pdfText.indexOf(">>\nstream\n", at);
      if (marker < 0) break;
      int bodyStart = marker + ">>\nstream\n".length();
      String dict = pdfText.substring(Math.max(0, marker - 400), marker);
      at = bodyStart;
      if (dict.contains("/DCTDecode")) continue;
      int length = intAfter(dict, dict.lastIndexOf("/Length "));
      check(pdfText.startsWith("endstream", bodyStart + length),
          "content stream /Length " + length + " must end exactly at endstream");
      streams.add(pdfText.substring(bodyStart, bodyStart + length));
    }
    return streams;
  }

  private static void checkLogo(byte[] pdf) {
    String pdfText = text(pdf);
    int object = pdfText.indexOf("5 0 obj\n");
    check(object > 0, "object 5 must exist");
    String header = pdfText.substring(object, object + 260);
    check(header.contains("/Subtype /Image"), "the logo must be an image XObject");
    check(header.contains("/Filter /DCTDecode"), "the logo must stay a DCTDecode JPEG");
    check(header.contains("/Width 512") && header.contains("/Height 236"),
        "the logo XObject must declare the shipped wordmark size");
    int length = intAfter(header, header.lastIndexOf("/Length "));
    int bodyStart = pdfText.indexOf(">>\nstream\n", object) + ">>\nstream\n".length();
    check(pdfText.startsWith("endstream", bodyStart + length),
        "logo /Length must match the embedded JPEG byte count");
    check((pdf[bodyStart] & 0xFF) == 0xFF && (pdf[bodyStart + 1] & 0xFF) == 0xD8,
        "the embedded logo must be raw JPEG bytes (SOI marker)");
    check(pdfText.contains("/XObject << /Im0 5 0 R >>"), "pages must reference the logo XObject");
    check(pdfText.contains("/Im0 Do"), "the logo must be painted with a cm + Do pair");
  }

  /** The white 3-column print tokens: white canvas, navy ink, brand blue, muted grey, hairline. */
  private static void checkWhitePalette(String content) {
    check(content.contains("1.000 1.000 1.000 rg\n0 0 612 792 re f\n"),
        "the page must be an explicit white canvas fill");
    check(content.contains("0.031 0.055 0.102 rg\nBT"), "titles must use navy KANTA ink");
    check(content.contains("0.102 0.612 1.000"), "the brand-blue divider must be used");
    check(content.contains("0.420 0.447 0.502"), "singers must use the muted grey");
    check(content.contains("0.898 0.906 0.922"), "hairlines must use the light grey rule");
    // Negation: none of the retired navy-canvas design may resurface.
    check(!content.contains("0.031 0.055 0.102 rg\n0 0"), "the canvas must not be navy again");
    check(!content.contains("0.055 0.082 0.149"), "the navy header panel must stay removed");
    check(!content.contains("0.949 0.957 1.000"), "no near-white text on the white page");
    check(!content.contains("0.373 0.820 0.851"), "the old cyan accent must stay removed");
  }

  public static int run() {
    checks = 0;
    // One song: a single page, still fully branded.
    byte[] one = build("Solo Recordings", songs(1));
    check(text(one).startsWith("%PDF-1.4\n"), "the PDF header must be 1.4");
    check(text(one).endsWith("%%EOF\n"), "the PDF must end with %%EOF");
    check(pages(one) == 1, "one song must fit a single page");
    check(count(text(one), "/Type /Page ") == 1, "one page object for one song");
    checkLogo(one);
    checkXref(one);
    String single = contentStreams(one).get(0);
    checkWhitePalette(single);
    check(single.contains("KANTA Songbook"), "the footer must carry the KANTA mark");
    check(single.contains("Page 1 of 1"), "the footer must print Page 1 of 1");
    check(single.contains("K-1001"), "the entry code must be printed");
    check(single.contains("Artist 1"), "the singer must be printed");
    check(single.contains("Solo Recordings"), "the header must print the album title");
    check(count(single, " re f\n") == 1, "the only fill is the white canvas");
    check(count(single, " l S\n") == 5, "one row hairline plus divider, two column rules, footer");
    check(single.contains("cm\n/Im0 Do"), "the page must paint the logo");

    // Page math: 111 songs (3 columns x 37 rows) per page.
    check(pages(build("A", songs(111))) == 1, "111 songs must fit page 1 exactly");
    check(pages(build("A", songs(112))) == 2, "112 songs must spill onto page 2");
    check(pages(build("A", songs(222))) == 2, "222 songs must fit two pages");
    check(pages(build("A", songs(223))) == 3, "223 songs must spill onto page 3");

    // A multi-page songbook: every page branded, rows in three columns, footer numbered.
    byte[] full = build("Maligayang Pasko: Kapamilya Favorites Collection", songs(115));
    checkLogo(full);
    checkXref(full);
    List<String> streamList = contentStreams(full);
    check(streamList.size() == 2, "two pages must yield two content streams");
    int[] rows = {111, 4};
    for (int page = 0; page < streamList.size(); page++) {
      String content = streamList.get(page);
      checkWhitePalette(content);
      check(content.contains("KANTA Songbook"), "page " + (page + 1) + " must carry the KANTA footer");
      check(content.contains("Page " + (page + 1) + " of 2"),
          "page " + (page + 1) + " must print its own page number");
      check(content.contains("cm\n/Im0 Do"), "page " + (page + 1) + " must paint the logo");
      check(content.contains("Maligayang Pasko"),
          "page " + (page + 1) + " must print the album title");
      check(count(content, " l S\n") == rows[page] + 4,
          "page " + (page + 1) + " must draw one hairline per entry plus the divider, "
              + "two column rules and the footer rule");
      check(count(content, " re f\n") == 1,
          "page " + (page + 1) + " must fill only the white canvas");
    }
    // Column-major order: song 1 top-left, song 38 tops the middle column, song 75 the third.
    check(streamList.get(0).contains("1 0 0 1 40 690 Tm (Track number 1) Tj\n"),
        "song 1 must open the first column");
    check(streamList.get(0).contains("1 0 0 1 223 690 Tm (Track number 38) Tj\n"),
        "song 38 must open the second column");
    check(streamList.get(0).contains("1 0 0 1 406 690 Tm (Track number 75) Tj\n"),
        "song 75 must open the third column");
    check(!streamList.get(0).contains("1 0 0 1 406 690 Tm (Track number 1)"),
        "song 1 must not appear in the third column");
    // Row anatomy in column 1: title at x=40, code right-aligned ending at x=154, singer at x=158.
    check(streamList.get(0).contains("1 0 0 1 127 690 Tm (K-1001) Tj\n"),
        "the song number must be bold and right-aligned in its lane");
    check(streamList.get(0).contains("1 0 0 1 158 690 Tm (Artist 1) Tj\n"),
        "the singer must sit in its own lane");
    check(streamList.get(1).contains("K-1115"), "the last page must print the last entry");

    // Escaping and empty input keep their documented behavior.
    List<Song> tricky = new ArrayList<>();
    tricky.add(new Song("id1", "Kanta (Live) \\ Duet", "Artist", "K-1", "a.mp3", false));
    byte[] escaped = build("Escapes", tricky);
    check(text(escaped).contains("\\(Live\\)"), "parentheses must be escaped for PDF strings");
    boolean threw = false;
    try {
      SongbookPdf.build("Empty", new ArrayList<>());
    } catch (java.io.IOException expected) {
      threw = true;
    }
    check(threw, "an empty songbook must still raise IOException");
    return checks;
  }

  private static byte[] build(String album, List<Song> tracks) {
    try {
      return SongbookPdf.build(album, tracks);
    } catch (java.io.IOException failure) {
      throw new AssertionError("songbook build failed: " + failure.getMessage());
    }
  }

  /** Writes a sample songbook for the visual proof (pdftoppm render). */
  public static void main(String[] args) throws Exception {
    run();
    if (args.length > 0) {
      byte[] pdf = SongbookPdf.build("Maligayang Pasko: Kapamilya Favorites Collection", songs(130));
      Files.write(Paths.get(args[0]), pdf);
      System.out.println("wrote " + args[0] + " (" + pdf.length + " bytes)");
    }
    System.out.println("SongbookPdfRegressionTests: " + checks + " checks OK");
  }
}
