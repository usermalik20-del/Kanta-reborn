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
    final String label;
    final Uri uri;
    private final String family;
    private final int weight;

    Option(String id, String label, String family, int weight) {
      this.label = label;
      this.uri = Uri.fromParts(SCHEME, id, null);
      this.family = family;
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
     * Builds the curated face, degrading the weight request stepwise. Some
     * runtimes (the software-rendered x86_64 CI emulator image in particular)
     * refuse to build a variable font with a weight design point even though the
     * same file decodes fine without one, so the builder reports null: try the
     * full weight+variation build first (what real devices resolve), then weight
     * only, then the font's native face.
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
      return "lyric-fonts/" + family + ".ttf";
    }
  }

  static final List<Option> OPTIONS = Collections.unmodifiableList(Arrays.asList(
      new Option("alegreya-regular", "Alegreya", "alegreya", 400),
      new Option("alegreya-bold", "Alegreya Bold", "alegreya", 700),
      new Option("bebasneue-regular", "Bebas Neue", "bebasneue", 0),
      new Option("bitter-regular", "Bitter", "bitter", 400),
      new Option("bitter-bold", "Bitter Bold", "bitter", 700),
      new Option("caveat-regular", "Caveat", "caveat", 400),
      new Option("caveat-bold", "Caveat Bold", "caveat", 700),
      new Option("cinzel-regular", "Cinzel", "cinzel", 400),
      new Option("cinzel-bold", "Cinzel Bold", "cinzel", 700),
      new Option("dmsans-regular", "DM Sans", "dmsans", 400),
      new Option("dmsans-bold", "DM Sans Bold", "dmsans", 700),
      new Option("fraunces-regular", "Fraunces", "fraunces", 400),
      new Option("fraunces-bold", "Fraunces Bold", "fraunces", 700),
      new Option("lexend-regular", "Lexend", "lexend", 400),
      new Option("lexend-semibold", "Lexend Semibold", "lexend", 600),
      new Option("manrope-regular", "Manrope", "manrope", 400),
      new Option("manrope-extrabold", "Manrope Extra Bold", "manrope", 800),
      new Option("nunito-regular", "Nunito", "nunito", 400),
      new Option("nunito-extrabold", "Nunito Extra Bold", "nunito", 800),
      new Option("oswald-regular", "Oswald", "oswald", 400),
      new Option("oswald-bold", "Oswald Bold", "oswald", 700),
      new Option("outfit-regular", "Outfit", "outfit", 400),
      new Option("outfit-bold", "Outfit Bold", "outfit", 700),
      new Option("playfairdisplay-regular", "Playfair Display", "playfairdisplay", 400),
      new Option("robotocondensed-regular", "Roboto Condensed", "robotocondensed", 400),
      new Option("spacegrotesk-regular", "Space Grotesk", "spacegrotesk", 400)));

  static Typeface load(Context context, Uri uri) {
    for (Option option : OPTIONS) {
      if (option.uri.equals(uri)) return option.load(context);
    }
    return null;
  }
}
