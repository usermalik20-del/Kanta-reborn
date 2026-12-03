"""Execute the production drawing methods against a recording Canvas on the host.

This checks geometry, not Android bitmap decoding/rasterization. In particular a
left/top drawBitmap call does not resize its bitmap just because its offset was
scaled. Small window-hosted countdowns must show the same centered, fitted art as
the embedded stage.
"""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/stage/CountdownStage.java'


class CountdownGeometryTests(unittest.TestCase):
    def test_production_draw_fits_and_centers_decoded_stickers(self):
        self.assertIsNotNone(shutil.which('javac'), 'JDK required for countdown regression')
        source = SOURCE.read_text()
        draw = source.split('  @Override\n  protected void onDraw(Canvas canvas)', 1)[1]
        draw = '  protected void onDraw(Canvas canvas)' + draw.split('  /** Cancels', 1)[0]
        index = source.split('  private int artIndexForStep(int step)', 1)[1]
        index = ('  private int artIndexForStep(int step)'
                 + index.split('  /** Decodes the artwork', 1)[0])
        harness = r'''
class Base { protected void onDraw(CountdownGeometry.Canvas c) {} }
public class CountdownGeometry extends Base {
  static final int[] ART_FOR_SECOND = new int[6];
  static class Bitmap { int getWidth() { return 768; } int getHeight() { return 768; } }
  static class Typeface {}
  static class Paint {
    static class FontMetrics { float ascent = -1, descent = 1; }
    void setTypeface(Typeface t) {} void setTextSize(float n) {} void setColor(int n) {}
    FontMetrics getFontMetrics() { return new FontMetrics(); }
  }
  static class Metrics { float density = 1; }
  static class Resources { Metrics getDisplayMetrics() { return new Metrics(); } }
  static class Canvas {
    double tx, ty, angle, sx = 1, sy = 1;
    double centerX, centerY, drawnWidth, drawnHeight;
    boolean drew;
    void save() {} void restore() {}
    void translate(float x, float y) { tx = x; ty = y; }
    void rotate(float degrees) { angle = Math.toRadians(degrees); }
    void scale(float x, float y) { sx *= x; sy *= y; }
    void drawBitmap(Bitmap b, float x, float y, Paint p) {
      double localX = (x + b.getWidth() / 2.0) * sx;
      double localY = (y + b.getHeight() / 2.0) * sy;
      centerX = tx + localX * Math.cos(angle) - localY * Math.sin(angle);
      centerY = ty + localX * Math.sin(angle) + localY * Math.cos(angle);
      drawnWidth = b.getWidth() * sx;
      drawnHeight = b.getHeight() * sy;
      drew = true;
    }
    void drawText(String s, float x, float y, Paint p) {}
    void drawCircle(float x, float y, float radius, Paint p) {}
  }
  final Paint fallbackTextPaint = new Paint(), confettiPaint = new Paint(), artPaint = new Paint();
  final Typeface numberTypeface = new Typeface();
  final Bitmap[] art = {new Bitmap(), new Bitmap(), new Bitmap(), new Bitmap(), new Bitmap(), new Bitmap()};
  boolean visualsEnabled = true, reducedMotion;
  int currentStep, width, height;
  float stepProgress;
  int getWidth() { return width; } int getHeight() { return height; }
  Resources getResources() { return new Resources(); }
  static void near(double expected, double actual, String message) {
    if (Math.abs(expected - actual) > 0.02) {
      throw new AssertionError(message + ": expected " + expected + ", got " + actual);
    }
  }
  public static void main(String[] args) {
    CountdownGeometry view = new CountdownGeometry();
    int[][] sizes = {{152, 152}, {456, 456}, {1080, 1920}, {1920, 1080}, {640, 240}};
    for (int[] size : sizes) for (boolean reduced : new boolean[] {false, true}) {
      for (int step = -1; step <= 5; step++) for (float progress : new float[] {0f, .25f, .5f, 1f}) {
        view.width = size[0]; view.height = size[1]; view.currentStep = step;
        view.reducedMotion = reduced; view.stepProgress = progress;
        Canvas canvas = new Canvas();
        view.onDraw(canvas);
        if (!canvas.drew) throw new AssertionError("Decoded countdown sticker missing");
        String context = size[0] + "x" + size[1] + " step=" + step + " reduced=" + reduced;
        near(size[0] / 2.0, canvas.centerX, "Sticker must remain centered: " + context);
        near(size[1] / 2.0, canvas.centerY, "Sticker must remain centered: " + context);
        float settle = reduced ? 1f : Math.min(1f, progress / .5f);
        float eased = settle * settle * (3f - 2f * settle);
        float pop = step <= 0 ? .85f + .23f * eased : 1.18f - .18f * eased;
        double expected = Math.min(size[0], size[1]) * .78f * pop;
        near(expected, canvas.drawnWidth, "Sticker must fit stage: " + context);
        near(expected, canvas.drawnHeight, "Sticker must preserve aspect: " + context);
        double extent = canvas.drawnWidth * (Math.abs(Math.cos(canvas.angle)) + Math.abs(Math.sin(canvas.angle)));
        if (extent > Math.min(size[0], size[1])) throw new AssertionError("Pop clips sticker: " + context);
      }
    }
    System.out.println("280 countdown geometry cases passed");
  }
'''
        with tempfile.TemporaryDirectory() as temp:
            java = Path(temp) / 'CountdownGeometry.java'
            java.write_text(harness + index + draw + '\n}\n')
            subprocess.run(['javac', '-d', temp, str(java)], check=True, capture_output=True, text=True)
            result = subprocess.run(['java', '-cp', temp, 'CountdownGeometry'], capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
