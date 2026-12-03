"""Executes the production decode pipeline against a blocking fake executor.

Dropping a CountdownStage removes it from its window, so its 13.5 MiB of decoded
stickers and its decode worker must go with it. Repeated starts must not queue a
second decode for a slot that already has one in flight, and a decode that
finishes after the owner released the view must never be installed.
"""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/stage/CountdownStage.java'

METHODS = (
    'private void decodeCountdownArt()',
    'private void decodeArt(final int index)',
    'private void decodeArtwork(int index, int generation)',
    'private void release()',
)

HARNESS = r'''
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class CountdownLifecycle {
  static final int[] ART_FOR_SECOND = {0, 1, 2, 3, 4, 5};
  static final int VISIBLE = 0, GONE = 8;

  volatile ExecutorService decodeExecutor;
  final Bitmap[] art = new Bitmap[ART_FOR_SECOND.length];
  final boolean[] decoding = new boolean[ART_FOR_SECOND.length];
  int artGeneration;
  boolean visualsEnabled = true;
  int visibility = VISIBLE;
  int maxSeconds = 4;

  static final AtomicInteger decoded = new AtomicInteger();
  static final AtomicInteger recycled = new AtomicInteger();
  static volatile CountDownLatch gate = new CountDownLatch(0);

  static class Bitmap {
    void recycle() { recycled.incrementAndGet(); }
  }

  static class BitmapFactory {
    static Bitmap decodeResource(Object resources, int id, Object options) {
      try {
        gate.await();
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        return null;
      }
      decoded.incrementAndGet();
      return new Bitmap();
    }
  }

  Object getResources() { return this; }
  boolean isAttachedToWindow() { return true; }
  void post(Runnable runnable) { runnable.run(); }
  void invalidate() {}
  int getVisibility() { return visibility; }
  void setVisibility(int value) { visibility = value; }

  static void check(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }

  /** Blocks every decode that has not started yet. */
  static void closeGate() { gate = new CountDownLatch(1); }

  static void openGate() { gate.countDown(); }

  static int decodes() { return decoded.get(); }

  static int installed(Bitmap[] art) {
    int count = 0;
    for (Bitmap bitmap : art) if (bitmap != null) count++;
    return count;
  }

  /** Runs every task already queued on the single-thread executor to completion. */
  void drain() throws Exception {
    openGate();
    if (decodeExecutor == null) return;
    decodeExecutor.submit(() -> {}).get();
  }

  /** A visible start asks for the steps this countdown can reach. */
  void startFour() {
    visibility = VISIBLE;
    decodeCountdownArt();
  }

  /** Mirrors setVisualsEnabled: disabling drops the art, enabling re-decodes. */
  void setVisual(boolean enabled) {
    if (visualsEnabled == enabled) return;
    visualsEnabled = enabled;
    if (!enabled) release();
    else decodeCountdownArt();
  }
'''


def production_methods(source):
    extracted = []
    for signature in METHODS:
        start = source.index(signature)
        opening = source.index('{', start)
        depth, end = 1, opening + 1
        while depth:
            depth += (source[end] == '{') - (source[end] == '}')
            end += 1
        extracted.append(source[start:end])
    return '\n'.join(extracted)


class CountdownLifecycleTests(unittest.TestCase):
    def test_decodes_are_single_flight_and_installed_once(self):
        self._run(r'''
  public static void main(String[] args) throws Exception {
    closeGate();
    CountdownLifecycle view = new CountdownLifecycle();
    view.startFour();
    view.startFour();
    view.startFour();
    check(decodes() == 0, "A queued decode must own its slot");
    view.drain();
    check(decodes() == 5, "Three overlapping starts must decode each sticker once, got " + decodes());
    check(installed(view.art) == 5, "Reachable stickers must install exactly once");
    System.out.println("single-flight checks passed");
  }
''')

    def test_release_fences_blocked_decodes_and_drops_retained_art(self):
        self._run(r'''
  public static void main(String[] args) throws Exception {
    closeGate();
    CountdownLifecycle dropped = new CountdownLifecycle();
    dropped.startFour();
    check(dropped.decodeExecutor != null, "A visible start must own a decode worker");
    dropped.release();
    check(dropped.decodeExecutor == null, "Release must drop the decode worker");
    check(installed(dropped.art) == 0, "Release must drop retained stickers");
    openGate();
    Thread.sleep(300);
    check(installed(dropped.art) == 0, "A stale completion must not install after release");
    check(decodes() == 0, "Queued decodes must not reach the decoder after release, got " + decodes());

    closeGate();
    CountdownLifecycle detached = new CountdownLifecycle();
    detached.startFour();
    openGate();
    detached.drain();
    check(installed(detached.art) == 5, "A live countdown must install its stickers");
    detached.release();
    check(installed(detached.art) == 0 && recycled.get() >= 5,
        "Release must recycle the stickers it drops");
    System.out.println("release checks passed");
  }
''')

    def test_hidden_visuals_skip_decoding_and_reattach_redecodes(self):
        self._run(r'''
  public static void main(String[] args) throws Exception {
    openGate();
    CountdownLifecycle hidden = new CountdownLifecycle();
    hidden.setVisual(false);
    hidden.startFour();
    hidden.drain();
    check(decodes() == 0, "Editor-disabled stickers must never decode");
    check(hidden.decodeExecutor == null, "Disabled stickers must not start a worker");

    // A settings refresh that re-enables the stickers while the stage is hidden
    // must stay cheap until the stage is actually shown.
    hidden.visibility = GONE;
    hidden.setVisual(true);
    check(hidden.decodeExecutor == null, "A hidden countdown must not decode");

    hidden.startFour();
    hidden.drain();
    check(installed(hidden.art) == 5, "A re-shown countdown must decode its stickers");
    hidden.release();
    hidden.startFour();
    hidden.drain();
    check(installed(hidden.art) == 5, "A reattached countdown must decode again");
    System.out.println("visibility checks passed");
  }
''')

    def test_detach_releases_and_cancel_keeps_the_view_reusable(self):
        source = SOURCE.read_text()
        detach = source.split('protected void onDetachedFromWindow()', 1)[1]
        self.assertIn('release();', detach)
        cancel = source.split('public void cancel()', 1)[1].split('/**', 1)[0]
        self.assertNotIn('release();', cancel)
        self.assertIn('if (!enabled) release();', source)
        self.assertIn(
            'if (!visualsEnabled || getVisibility() != VISIBLE || !isAttachedToWindow()) return;', source)
        self.assertIn('if (running) decodeCountdownArt();', source)
        self.assertIn('catch (java.util.concurrent.RejectedExecutionException released)', source)
        self.assertIn('if (index < 0 || art[index] != null || decoding[index]) return;', source)
        self.assertIn('if (artGeneration == generation && art[index] == null)', source)

    def _run(self, body):
        source = SOURCE.read_text()
        with tempfile.TemporaryDirectory() as temp:
            java = Path(temp) / 'CountdownLifecycle.java'
            java.write_text(HARNESS + production_methods(source) + body + '\n}\n')
            compiled = subprocess.run(
                ['javac', '-d', temp, str(java)], capture_output=True, text=True)
            self.assertEqual(compiled.returncode, 0, compiled.stderr)
            result = subprocess.run(
                ['java', '-cp', temp, 'CountdownLifecycle'], capture_output=True, text=True, timeout=120)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()