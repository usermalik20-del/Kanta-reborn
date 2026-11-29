package ph.kanta.reborn.font;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import ph.kanta.reborn.settings.SettingsStore;

/**
 * Device-side font flow checks: decoder failures fall back, bundled selections
 * resolve, cache and settle, and every bundled face decodes for the editor grid.
 */
public final class FontStoreChecks {
  private static int checks;
  private static void check(boolean valid, String message) {
    checks++; if (!valid) throw new AssertionError(message);
  }
  public static int run(Context context) throws Exception {
    checks = 0;
    File malformed = File.createTempFile("font-check-", ".ttf", context.getCacheDir());
    File oversized = File.createTempFile("font-check-", ".ttf", context.getCacheDir());
    SettingsStore settings = new SettingsStore(context);
    String previous = settings.getLyricFont();
    try {
      try (FileOutputStream output = new FileOutputStream(malformed)) { output.write(new byte[] {1,2,3,4}); }
      check(FontStore.load(context, Uri.fromFile(malformed)) == null, "Malformed font must fall back");
      try (RandomAccessFile output = new RandomAccessFile(oversized, "rw")) { output.setLength(8L * 1024 * 1024 + 1); }
      check(FontStore.load(context, Uri.fromFile(oversized)) == null, "Oversized font must fall back");
      check(FontStore.load(context, Uri.fromFile(new File(context.getCacheDir(), "missing-font-check"))) == null,
          "Missing font must fall back");
      File[] systemFonts = new File("/system/fonts").listFiles((dir, name) -> name.endsWith(".ttf"));
      check(systemFonts != null && systemFonts.length > 0, "Test device must provide a valid system font");
      check(FontStore.load(context, Uri.fromFile(systemFonts[0])) != null, "Valid font must decode");
      settings.setLyricFont("content://fixture/font.ttf");
      check(new SettingsStore(context).getLyricFont().equals("content://fixture/font.ttf"), "Font choice persists across store instances");
      settings.setLyricFont("");
      check(new SettingsStore(context).getLyricFont().isEmpty(), "Built-in font selection persists");

      // Bundled selection resolves, caches, and rapid re-selection settles on the last pick.
      // URIs come from the registry itself: Option.uri is opaque (Uri.fromParts), and a
      // hand-parsed kanta-font://... form never equals() it — that mismatch, not the
      // font decoder, is what the 968-982 "selection must complete" timeout was.
      FontStore store = FontStore.getInstance(context);
      Uri anton = BundledLyricFonts.optionFor("alegreya-regular").uri;
      Uri sora = BundledLyricFonts.optionFor("bebasneue-regular").uri;
      // Direct decode probe across every bundled option: each static instance must
      // resolve on this runtime. The message lists every failing URI, so a
      // regression names itself in the CI log instead of surfacing as a bare timeout.
      java.util.ArrayList<String> failedFaces = new java.util.ArrayList<>();
      for (BundledLyricFonts.Option option : BundledLyricFonts.OPTIONS) {
        if (BundledLyricFonts.load(context, option.uri) == null) failedFaces.add(option.uri.toString());
      }
      check(failedFaces.isEmpty(), "Bundled face must decode (all null on this runtime): " + failedFaces);
      AtomicBoolean first = new AtomicBoolean();
      store.select(anton, ok -> first.set(ok));
      awaitFont(first::get, "Built-in font selection must complete");
      check(store.typeface() != null, "Built-in font must resolve to a face");
      Typeface antonFace = store.typeface();
      store.select(anton, ok -> { });
      awaitFont(() -> store.typeface() == antonFace, "Re-selecting a loaded font must be instant");
      check(store.typeface() == antonFace, "Loaded built-in face must be cached");
      store.select(sora, ok -> { });
      awaitFont(() -> store.typeface() != null && store.typeface() != antonFace,
          "Second built-in font must resolve");
      store.select(anton, ok -> { });
      store.select(sora, ok -> { });
      store.select(anton, ok -> { });
      awaitFont(() -> store.typeface() == antonFace, "Rapid selections must settle on the last pick");
      check(new SettingsStore(context).getLyricFont().equals(anton.toString()),
          "Selection persists while resolving");
      check(store.bundledFonts().size() == BundledLyricFonts.OPTIONS.size(),
          "Picker must expose every bundled font option");

      // The lyric import is a plain file picker (no in-app list); the editor
      // grid lists the bundled faces instead. Every bundled face must decode.
      for (FontStore.FontEntry entry : store.bundledFonts()) {
        final Object[] decoded = new Object[1];
        final CountDownLatch face = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> store.preview(entry.uri, tf -> {
          decoded[0] = tf; face.countDown();
        }));
        check(face.await(15, TimeUnit.SECONDS), "Bundled face must preview: " + entry.uri);
        check(decoded[0] != null, "Bundled face must decode on device: " + entry.uri);
      }

      store.select(null, ok -> { });
      awaitFont(() -> store.typeface() == null, "Default selection must clear the face");
    } finally {
      settings.setLyricFont(previous);
      malformed.delete(); oversized.delete();
    }
    return checks;
  }

  /** Polls until the condition holds; the main looper keeps dispatching meanwhile.
   *  30 s: the CI emulator is a 2-core / 2 GB swiftshader x86_64 image where first
   *  font loads (asset copy + Skia parse) are far slower than on a real device. */
  private static void awaitFont(BooleanSupplier condition, String message)
      throws InterruptedException {
    long deadline = SystemClock.uptimeMillis() + 30000;
    while (!condition.getAsBoolean() && SystemClock.uptimeMillis() < deadline) {
      SystemClock.sleep(50);
    }
    check(condition.getAsBoolean(), message);
  }

  private static boolean onMain(BooleanSupplier probe) {
    AtomicReference<Boolean> result = new AtomicReference<>(false);
    final CountDownLatch latch = new CountDownLatch(1);
    new Handler(Looper.getMainLooper()).post(() -> {
      result.set(probe.getAsBoolean());
      latch.countDown();
    });
    try {
      latch.await(5, TimeUnit.SECONDS);
    } catch (InterruptedException ignored) {
    }
    return result.get();
  }


}
