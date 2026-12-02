package ph.kanta.reborn;

import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.UUID;
import ph.kanta.reborn.core.MusicSource;
import ph.kanta.reborn.core.ReservationQueue;
import ph.kanta.reborn.core.Song;

/**
 * Host-side port of the emulator {@code MusicSourceChecks} lifecycle scenario, run by the
 * coreRegression JVM task so source-lifecycle regressions (active-album fallback on
 * deletion, Default Library removal persistence, cancelled imports) surface in a local
 * build before they reach CI.
 *
 * <p>The {@code android.*} symbols resolved here are host-scope shims under
 * {@code src/test/java} — never packaged in the APK. Every exercised path
 * (load / persist / import / deleteSource / activateSource) is pure Java plus file I/O;
 * the shims only stand in for file access that a ContentProvider provides on device.
 */
public final class MusicSourceLifecycleRegressionTests {
  private MusicSourceLifecycleRegressionTests() {}

  private static int checks;

  public static int run(String fixturesDir) throws Exception {
    checks = 0;
    File fixture = new File(fixturesDir, "morning-light.kar");
    if (!fixture.isFile()) throw new IllegalStateException("Missing fixture: " + fixture);
    android.net.Uri song = android.net.Uri.parse("file://" + fixture.getAbsolutePath());
    File sandbox = Files.createTempDirectory("music-sources-host").toFile();
    try {
      runLifecycleScenario(new File(sandbox, "lifecycle"), song);
      runDefaultLibraryRemovalScenario(new File(sandbox, "default-removal"), song);
      runMetadataCapScenario(new File(sandbox, "cap"));
    } finally {
      erase(sandbox);
    }
    return checks;
  }

  /** The exact scenario the emulator gate runs (MusicSourceChecks), host-side. */
  private static void runLifecycleScenario(File dir, android.net.Uri song) throws Exception {
    android.content.Context context = new android.content.Context(dir);
    context.getContentResolver().setDisplayName(song.getPath(), "Original KAR.kar");
    LibraryRepository repository = new LibraryRepository(context);
    repository.load();
    repository.importBatch(Collections.singletonList(song), () -> false);
    Song original = repository.songs().get(0);
    check(!original.code.isEmpty(), "Default import lost its keypad code");
    repository.saveQueue(Collections.singletonList(new ReservationQueue.Entry(UUID.randomUUID(), original, "")));
    repository.importSource(Collections.singletonList(song), "My folder", true, () -> false);
    check(repository.songs().size() == 1 && repository.songs().get(0).id.equals(original.id),
        "Import changed or merged the active catalog");
    MusicSource folder = repository.musicSources().get(1);
    Song imported = folder.tracks.get(0);
    check(imported.code.length() == 6 && imported.code.matches("[0-9]+")
        && !imported.code.equals(original.code) && imported.artist.isEmpty()
        && imported.title.equals("Original KAR"),
        "Folder track must keep filename indexing with its own generated code");
    check("KAR".equals(repository.songFormat(imported)), "KAR format badge was lost");
    check(!imported.id.equals(original.id), "Cross-source duplicate stole the original track");
    repository.activateSource(folder.id);
    check(repository.queue().isEmpty() && repository.songs().size() == 1
        && repository.songs().get(0).id.equals(imported.id), "Switch did not isolate catalog and queue");
    repository.saveQueue(Collections.singletonList(new ReservationQueue.Entry(UUID.randomUUID(), original, "")));
    check(repository.queue().isEmpty(), "Stale queue save crossed source boundary");
    repository = new LibraryRepository(context);
    repository.load();
    check(repository.musicSources().stream().filter(source -> source.isActive).count() == 1
        && repository.musicSources().get(1).isActive, "Exclusive active source did not survive restart");
    repository.importSource(Collections.singletonList(song), "Individual Imports", false, () -> false);
    repository.importSource(Collections.singletonList(song), "Individual Imports", false, () -> false);
    check(repository.musicSources().size() == 3 && repository.musicSources().get(2).tracks.size() == 1,
        "Individual imports did not remain isolated or deduplicate within album");
    // Pinned invariant (the one the 2026-12-02 CI run caught): removing the ACTIVE
    // album restores the Default Library — the first remaining folder must not take
    // over while the Default Library still exists.
    repository.deleteSource(folder.id);
    check(repository.musicSources().get(0).isActive && repository.songs().get(0).id.equals(original.id),
        "Deleting active folder did not restore Default Library");
    check(new File(repository.media, original.fileName).isFile(), "Folder deletion erased another source copy");
    repository.activateSource("INDIVIDUAL");
    repository.deleteSong(repository.songs().get(0).id);
    check(repository.songs().isEmpty() && repository.musicSources().get(1).isActive,
        "Deleting individual track changed the active source");
    boolean cancelled = false;
    try {
      repository.importSource(Collections.singletonList(song), "Cancelled", true, () -> true);
    } catch (java.io.InterruptedIOException expected) {
      cancelled = true;
    }
    check(cancelled, "Cancelled source import unexpectedly succeeded");
    check(repository.musicSources().size() == 2, "Cancelled import left a ghost source");
    repository = new LibraryRepository(context);
    repository.load();
    check(repository.musicSources().size() == 2 && repository.songs().isEmpty(),
        "Source deletion or empty active album failed to persist");
  }

  /** Coverage for the new owner-requested behavior: a removable Default Library. */
  private static void runDefaultLibraryRemovalScenario(File dir, android.net.Uri song) throws Exception {
    android.content.Context context = new android.content.Context(dir);
    context.getContentResolver().setDisplayName(song.getPath(), "Original KAR.kar");
    LibraryRepository repository = new LibraryRepository(context);
    repository.load();
    repository.importBatch(Collections.singletonList(song), () -> false);
    repository.importSource(Collections.singletonList(song), "Folder A", true, () -> false);
    repository.importSource(Collections.singletonList(song), "Folder B", true, () -> false);
    MusicSource folderA = repository.musicSources().get(1);
    MusicSource folderB = repository.musicSources().get(2);
    repository.activateSource(folderA.id);
    check(repository.musicSources().get(0).id.equals(MusicSource.DEFAULT)
        && !repository.musicSources().get(0).isActive, "Default Library unexpectedly active");
    // Removing the Default Library itself: the card must stay gone across restarts,
    // and the active folder must be undisturbed.
    repository.deleteSource(MusicSource.DEFAULT);
    check(!repository.musicSources().stream().anyMatch(source -> source.id.equals(MusicSource.DEFAULT)),
        "Default Library card reappeared after removal");
    check(repository.musicSources().get(0).id.equals(folderA.id)
        && repository.musicSources().get(0).isActive,
        "Removing the Default Library disturbed the active folder");
    repository = new LibraryRepository(context);
    repository.load();
    check(!repository.musicSources().stream().anyMatch(source -> source.id.equals(MusicSource.DEFAULT)),
        "Default Library removal did not persist across restart");
    check(repository.musicSources().get(0).id.equals(folderA.id),
        "Restart did not restore the active folder after Default Library removal");
    // With the Default Library gone, removing the active album falls back to the next
    // remaining album instead of the removed Default.
    repository.deleteSource(folderA.id);
    check(repository.musicSources().size() == 1
        && repository.musicSources().get(0).id.equals(folderB.id)
        && repository.musicSources().get(0).isActive,
        "With the Default Library removed, active folder deletion must fall back to the next album");
    // Removing the last album leaves an empty catalog without crashing.
    repository.deleteSource(folderB.id);
    check(repository.songs().isEmpty(), "Removing the last album left songs behind");
  }

  /**
   * The owner raised the persisted-library ceiling from 16 to 64 MiB — on both the
   * persist and the load side. A saved library between those two limits must still
   * load; the load path previously rejected anything over 16 MiB. A 17 MiB metadata
   * document (valid JSON padded with legal whitespace) proves the raised load cap.
   */
  private static void runMetadataCapScenario(File dir) throws Exception {
    android.content.Context context = new android.content.Context(dir);
    LibraryRepository repository = new LibraryRepository(context); // creates the media dir
    File state = new File(dir, "library-v1.json");
    long target = 17L * 1024 * 1024;
    try (java.io.OutputStream out = Files.newOutputStream(state.toPath())) {
      byte[] header = "{\"version\":1,\"songs\":[],\"activeSourceId\":\"DEFAULT\",\"defaultLibraryRemoved\":false"
          .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
      byte[] pad = new byte[65536];
      java.util.Arrays.fill(pad, (byte) ' ');
      out.write(header);
      long written = header.length;
      while (written < target - 1) {
        int chunk = (int) Math.min(pad.length, target - 1 - written);
        out.write(pad, 0, chunk);
        written += chunk;
      }
      out.write('}');
    }
    repository = new LibraryRepository(context);
    repository.load();
    check(repository.songs().isEmpty()
        && repository.musicSources().size() == 1
        && repository.musicSources().get(0).id.equals(MusicSource.DEFAULT),
        "A 16-64 MiB saved library must load under the raised metadata cap");
  }

  private static void check(boolean condition, String message) {
    ++checks;
    if (!condition) throw new AssertionError(message);
  }

  private static void erase(File file) {
    File[] children = file.listFiles();
    if (children != null) for (File child : children) erase(child);
    file.delete();
  }
}
