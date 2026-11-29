package ph.kanta.reborn.font;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Stable saved IDs for curated styles of the unchanged fonts in assets/lyric-fonts. */
final class BundledLyricFonts {
  static final String SCHEME = "kanta-font";

  static final class Option {
    final String id;
    final String label;
    final Uri uri;
    private final String family;
    // Static single-weight instance file (assets/lyric-fonts/<asset>.ttf). Static
    // instances of the same design points (wght 400/600/700/800) render identically
    // to the variable instances and decode on every runtime, including the CI
    // x86_64 emulator (proven by the full-map probe in FontStoreChecks).
    private final String asset;
    private final int weight;

    Option(String id, String label, String family, String asset, int weight) {
      this.id = id;
      this.label = label;
      this.uri = Uri.fromParts(SCHEME, id, null);
      this.family = family;
      this.asset = asset;
      this.weight = weight;
    }

    Typeface load(Context context) {
      // A temp-file copy is the proven portable path (the same one the custom-font
      // loader uses); the stored-asset build stays as the fallback. FontStore
      // caches the result, so this happens once per face per process.
      File temporary = null;
      try {
        // Typeface.Builder(File) is API 28+; below it the stored-asset path is the
        // only supported route, so there is no file fallback to offer.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          temporary = File.createTempFile("kanta-bundled-font-", ".ttf", context.getCacheDir());
          try (InputStream input = context.getAssets().open(assetPath());
               FileOutputStream output = new FileOutputStream(temporary)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
          }
          Typeface face = build(temporary, null);
          if (face != null) return face;
        }
        return build(null, context);
      } catch (IOException | RuntimeException failed) {
        return null;
      } finally {
        if (temporary != null) temporary.delete();
      }
    }

    /**
     * Builds the curated face, degrading the weight request stepwise
     * (weight+variation → weight-only → native face; first non-null wins). With
     * the current all-static set every option's weight is 0, so this degenerates
     * to a single plain build; the ladder stays as the safety net for a future
     * variable-font option on runtimes that refuse weighted builds.
     */
    private Typeface build(File from, Context forAsset) {
      for (int level = weight == 0 ? 0 : 2; level >= 0; level--) {
        Typeface face = safeBuild(from, forAsset, level);
        if (face != null) return face;
      }
      return null;
    }

    private Typeface safeBuild(File from, Context forAsset, int level) {
      try {
        Typeface.Builder builder = from != null
            ? new Typeface.Builder(from)
            : new Typeface.Builder(forAsset.getAssets(), assetPath());
        if (weight != 0 && level >= 1) builder.setWeight(weight);
        if (weight != 0 && level == 2) builder.setFontVariationSettings("'wght' " + weight);
        return builder.build();
      } catch (RuntimeException malformedOrUnsupported) {
        return null;
      }
    }

    private String assetPath() {
      return "lyric-fonts/" + asset + ".ttf";
    }
  }

  static final List<Option> OPTIONS = Collections.unmodifiableList(Arrays.asList(
      new Option("alegreya-regular", "Alegreya", "alegreya", "alegreya-400", 0),
      new Option("alegreya-bold", "Alegreya Bold", "alegreya", "alegreya-700", 0),
      new Option("bebasneue-regular", "Bebas Neue", "bebasneue", "bebasneue", 0),
      new Option("bitter-regular", "Bitter", "bitter", "bitter-400", 0),
      new Option("bitter-bold", "Bitter Bold", "bitter", "bitter-700", 0),
      new Option("caveat-regular", "Caveat", "caveat", "caveat-400", 0),
      new Option("caveat-bold", "Caveat Bold", "caveat", "caveat-700", 0),
      new Option("cinzel-regular", "Cinzel", "cinzel", "cinzel-400", 0),
      new Option("cinzel-bold", "Cinzel Bold", "cinzel", "cinzel-700", 0),
      new Option("dmsans-regular", "DM Sans", "dmsans", "dmsans-400", 0),
      new Option("dmsans-bold", "DM Sans Bold", "dmsans", "dmsans-700", 0),
      new Option("fraunces-regular", "Fraunces", "fraunces", "fraunces-400", 0),
      new Option("fraunces-bold", "Fraunces Bold", "fraunces", "fraunces-700", 0),
      new Option("lexend-regular", "Lexend", "lexend", "lexend-400", 0),
      new Option("lexend-semibold", "Lexend Semibold", "lexend", "lexend-600", 0),
      new Option("manrope-regular", "Manrope", "manrope", "manrope-400", 0),
      new Option("manrope-extrabold", "Manrope Extra Bold", "manrope", "manrope-800", 0),
      new Option("nunito-regular", "Nunito", "nunito", "nunito-400", 0),
      new Option("nunito-extrabold", "Nunito Extra Bold", "nunito", "nunito-800", 0),
      new Option("oswald-regular", "Oswald", "oswald", "oswald-400", 0),
      new Option("oswald-bold", "Oswald Bold", "oswald", "oswald-700", 0),
      new Option("outfit-regular", "Outfit", "outfit", "outfit-400", 0),
      new Option("outfit-bold", "Outfit Bold", "outfit", "outfit-700", 0),
      new Option("playfairdisplay-regular", "Playfair Display", "playfairdisplay", "playfairdisplay-400", 0),
      new Option("robotocondensed-regular", "Roboto Condensed", "robotocondensed", "robotocondensed-400", 0),
      new Option("spacegrotesk-regular", "Space Grotesk", "spacegrotesk", "spacegrotesk-400", 0)));

  static Typeface load(Context context, Uri uri) {
    for (Option option : OPTIONS) {
      if (option.uri.equals(uri)) return option.load(context);
    }
    return null;
  }

  /**
   * Resolves a registry option by its stable id. Callers must use the registry's
   * own URI (an opaque kanta-font:&lt;id&gt; via Uri.fromParts): a hand-parsed
   * kanta-font://&lt;id&gt; is hierarchical and never equals() the registry form,
   * so it would silently resolve to no face.
   */
  static Option optionFor(String id) {
    for (Option option : OPTIONS) {
      if (option.id.equals(id)) return option;
    }
    throw new IllegalArgumentException("Unknown bundled font: " + id);
  }
}
