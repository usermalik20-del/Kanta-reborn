from __future__ import annotations

import ast
from pathlib import Path
import unittest
import re

ROOT = Path(__file__).resolve().parents[1]
REPO_ROOT = ROOT.parent


class AndroidLocalPreventionContractTests(unittest.TestCase):
    def test_host_harness_is_wired_and_covers_lifecycle(self) -> None:
        # 1. Harness wiring: build.gradle must expose a JVM-compatible coreRegression task
        # that includes the hosttest sources and the org.json implementation.
        gradle = (REPO_ROOT / "apps/android/app/build.gradle").read_text()
        self.assertIn('configurations { coreRegressionClasspath }', gradle)
        self.assertIn("coreRegressionClasspath 'org.json:json:20240303'", gradle)
        self.assertIn("source += fileTree('src/hosttest/java')", gradle)
        self.assertTrue(re.search(r"source \+=\s*files\(['\"]src/main/java/ph/kanta/reborn/LibraryRepository\.java['\"]", gradle))
        self.assertIn("destinationDirectory = coreClasses", gradle)

        # 2. The core runner must actually invoke the lifecycle regression test.
        runner = (REPO_ROOT / "apps/android/app/src/test/java/ph/kanta/reborn/core/CoreRegressionTests.java").read_text()
        self.assertIn('ph.kanta.reborn.MusicSourceLifecycleRegressionTests.run(args[2])', runner)

        # 3. The lifecycle test must actually exercise the critical failure cases:
        # la. The Default-Library-removal loop (delete DEFAULT, verify gone, verify fallback)
        # lb. The Active-restore invariant (delete active, verify restore Default)
        test = (REPO_ROOT / "apps/android/app/src/hosttest/java/ph/kanta/reborn/MusicSourceLifecycleRegressionTests.java").read_text()
        self.assertIn('runDefaultLibraryRemovalScenario', test)
        self.assertIn('Deleting active folder did not restore Default Library', test)
        # The cap scenario proves a 16-64 MiB saved library loads under the raised ceiling.
        self.assertIn('runMetadataCapScenario', test)
        self.assertIn('17L * 1024 * 1024', test)
        self.assertIn('runMetadataCapScenario', test)


if __name__ == "__main__":
    unittest.main()
