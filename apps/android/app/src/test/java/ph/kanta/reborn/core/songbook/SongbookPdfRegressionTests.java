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
 * minutes. Songs are synthetic, so no catalogue ever enters the repository.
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
      tracks.add(new Song("id" + i, "Song title number " + i + " (Live at the barangay hall)",
          "Artist " + i + " and the band", "K-100" + i, "track" + i + ".mp3", false));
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
    check(single.contains("KANTA"), "the footer must carry the KANTA wordmark");
    check(single.contains("Page 1 of 1"), "the footer must print Page 1 of 1");
    check(single.contains("K-1001"), "the entry code must be printed");
    check(single.contains("Artist 1 and the band"), "the singer must be printed");
    check(single.contains("0.031 0.055 0.102 rg"), "the navy canvas must be filled");
    check(single.contains(" re f\n"), "the canvas must be a filled rectangle");
    check(single.contains(" l S\n"), "entries must be separated by stroked hairlines");
    check(single.contains("0.5 w"), "entry separators must be 0.5pt");
    check(single.contains("0.373 0.820 0.851"), "the cyan brand accent must be used");
    check(single.contains("0.949 0.957 1.000"), "titles must use the primary text color");
    check(single.contains("0.667 0.698 0.835"), "singers must use the muted text color");
    check(single.contains("0.137 0.165 0.271"), "hairlines must use the blue-grey rule color");

    // Page math: 25 rows on page 1, 32 on every following page.
    check(pages(build("A", songs(25))) == 1, "25 songs must fit page 1 exactly");
    check(pages(build("A", songs(26))) == 2, "26 songs must spill onto page 2");
    check(pages(build("A", songs(57))) == 2, "57 songs must fit two pages");
    check(pages(build("A", songs(58))) == 3, "58 songs must spill onto page 3");
    check(pages(build("A", songs(61))) == 3, "61 songs must fit three pages");

    // A multi-page songbook: every page branded, every row separated, footer numbered.
    byte[] full = build("Maligayang Pasko: Kapamilya Favorites Collection", songs(61));
    checkLogo(full);
    checkXref(full);
    List<String> streamList = contentStreams(full);
    check(streamList.size() == 3, "three pages must yield three content streams");
    int[] rows = {25, 32, 4};
    for (int page = 0; page < streamList.size(); page++) {
      String content = streamList.get(page);
      check(content.contains("KANTA"), "page " + (page + 1) + " must carry the KANTA footer");
      check(content.contains("Page " + (page + 1) + " of 3"),
          "page " + (page + 1) + " must print its own page number");
      check(content.contains("cm\n/Im0 Do"), "page " + (page + 1) + " must paint the logo");
      check(count(content, " l S\n") == rows[page] + 2,
          "page " + (page + 1) + " must draw one hairline per entry plus the header/footer rules");
      check(count(content, " re f\n") == 2 + (rows[page] / 2),
          "page " + (page + 1) + " must fill the canvas, the header panel and every other row");
    }
    check(streamList.get(0).contains("Maligayang Pasko"), "page 1 must print the album title");
    check(streamList.get(2).contains("K-10061"), "the last page must print the last entry");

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
      byte[] pdf = SongbookPdf.build("Maligayang Pasko: Kapamilya Favorites Collection", songs(61));
      Files.write(Paths.get(args[0]), pdf);
      System.out.println("wrote " + args[0] + " (" + pdf.length + " bytes)");
    }
    System.out.println("SongbookPdfRegressionTests: " + checks + " checks OK");
  }
}

