package ph.kanta.reborn;

import android.content.Context;
import android.content.ContextWrapper;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import ph.kanta.reborn.core.MusicSource;
import ph.kanta.reborn.core.ReservationQueue;
import ph.kanta.reborn.core.Song;

/** Isolated repository checks, invoked by the existing emulator runtime gate. */
final class MusicSourceChecks {
  private MusicSourceChecks() {}

  static void run(Context app) throws Exception {
    File sandbox = Files.createTempDirectory(app.getCacheDir().toPath(), "music-sources").toFile();
    Context context = new ContextWrapper(app) {
      @Override public File getFilesDir() { return sandbox; }
    };
    try {
      LibraryRepository repository = new LibraryRepository(context);
      repository.load();
      repository.importBatch(Collections.singletonList(FixtureProvider.file("song")), () -> false);
      Song original = repository.songs().get(0);
      check(!original.code.isEmpty(), "Default import lost its keypad code");
      repository.saveQueue(Collections.singletonList(new ReservationQueue.Entry(UUID.randomUUID(), original, "")));
      repository.importSource(Collections.singletonList(FixtureProvider.file("song")), "My folder", true, () -> false);
      check(repository.songs().size() == 1 && repository.songs().get(0).id.equals(original.id),
          "Import changed or merged the active catalog");
      MusicSource folder = repository.musicSources().get(1);
      Song imported = folder.tracks.get(0);
      check(imported.code.length() == 6 && imported.code.matches("[0-9]+")
          && !imported.code.equals(original.code)
          && imported.artist.isEmpty() && imported.title.equals("Original KAR"),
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
      repository.importSource(Collections.singletonList(FixtureProvider.file("song")), "Individual Imports", false, () -> false);
      repository.importSource(Collections.singletonList(FixtureProvider.file("song")), "Individual Imports", false, () -> false);
      check(repository.musicSources().size() == 3 && repository.musicSources().get(2).tracks.size() == 1,
          "Individual imports did not remain isolated or deduplicate within album");
      repository.deleteSource(folder.id);
      check(repository.musicSources().get(0).isActive && repository.songs().get(0).id.equals(original.id),
          "Deleting active folder did not restore Default Library");
      check(new File(repository.media, original.fileName).isFile(), "Folder deletion erased another source copy");
      repository.activateSource("INDIVIDUAL");
      repository.deleteSong(repository.songs().get(0).id);
      check(repository.songs().isEmpty() && repository.musicSources().get(1).isActive,
          "Deleting individual track changed the active source");
      try {
        repository.importSource(Collections.singletonList(FixtureProvider.file("song")), "Cancelled", true, () -> true);
        throw new AssertionError("Cancelled source import unexpectedly succeeded");
      } catch (java.io.InterruptedIOException expected) {
        check(repository.musicSources().size() == 2, "Cancelled import left a ghost source");
      }
      repository = new LibraryRepository(context);
      repository.load();
      check(repository.musicSources().size() == 2 && repository.songs().isEmpty(),
          "Source deletion or empty active album failed to persist");

      int beforeRejectedImport = repository.musicSources().size();
      LibraryRepository.ImportBatchResult rejected = repository.importSource(
          Collections.singletonList(FixtureProvider.file("bad")),
          "Damaged album", true, () -> false);
      check(rejected.imported == 0 && rejected.failed == 1,
          "Malformed folder fixture should be reported as a skipped track");
      check(repository.musicSources().size() == beforeRejectedImport,
          "All-rejected folder import left an empty source");
      repository = new LibraryRepository(context);
      repository.load();
      check(repository.musicSources().size() == beforeRejectedImport,
          "All-rejected folder import persisted an empty source");

      LibraryRepository.ImportBatchResult partial = repository.importSource(
          Arrays.asList(FixtureProvider.file("song"), FixtureProvider.file("bad")),
          "Partial album", true, () -> false);
      check(partial.imported == 1 && partial.failed == 1,
          "Partial import should retain its successful track");
      check(repository.musicSources().get(repository.musicSources().size() - 1).tracks.size() == 1,
          "Partial import must retain the album with its imported track");
      repository = new LibraryRepository(context);
      repository.load();
      check(repository.musicSources().get(repository.musicSources().size() - 1).tracks.size() == 1,
          "Partial import should persist the accepted track");
    } finally {
      erase(sandbox);
    }
  }

  private static void check(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }

  private static void erase(File file) {
    File[] children = file.listFiles();
    if (children != null) for (File child : children) erase(child);
    file.delete();
  }
}
