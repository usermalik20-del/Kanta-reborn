from __future__ import annotations

import ast
import re
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
REPO_ROOT = ROOT.parent


class AndroidRuntimeRunnerContractTests(unittest.TestCase):
    def test_runtime_runner_parses_and_reaches_acceptance_steps(self) -> None:
        source_path = ROOT / "run-android-runtime.py"
        source = source_path.read_text(encoding="utf-8")
        module = ast.parse(source, filename=str(source_path))
        main = next(
            node for node in module.body
            if isinstance(node, ast.FunctionDef) and node.name == "main"
        )

        network_guard = next(
            node for node in ast.walk(main)
            if isinstance(node, ast.If)
            and isinstance(node.test, ast.UnaryOp)
            and isinstance(node.test.op, ast.Not)
            and isinstance(node.test.operand, ast.Name)
            and node.test.operand.id == "network_ok"
        )
        self.assertTrue(
            any(isinstance(node, ast.Raise) for node in network_guard.body),
            "missing private IPv4 must fail explicitly",
        )

        guarded_nodes = set()
        for statement in network_guard.body:
            guarded_nodes.update(ast.walk(statement))

        acceptance_calls = [
            node for node in ast.walk(main)
            if isinstance(node, ast.Call)
            and isinstance(node.func, ast.Name)
            and node.func.id == "run"
            and node.args
            and isinstance(node.args[0], ast.Name)
            and node.args[0].id == "adb"
            and len(node.args) > 1
            and isinstance(node.args[1], ast.Constant)
            and node.args[1].value == "install"
        ]
        self.assertEqual(len(acceptance_calls), 2, "both APKs must be installed")
        self.assertTrue(
            all(call not in guarded_nodes for call in acceptance_calls),
            "APK installation must run after the network guard, not inside its failure branch",
        )

        self.assertIn('"am", "instrument"', source)
        # Screenshot capture was removed from the runtime gate (owner request, 2026-11-30):
        # acceptance is the instrumentation result alone, so no capture code may remain.
        self.assertNotIn("screencap", source)
        self.assertNotIn("screenshot", source)
        self.assertNotIn("runtime-stage.png", source)
        self.assertNotIn("runtime-camera.png", source)

    def test_bundled_video_names_survive_media_store_reload(self) -> None:
        base = REPO_ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
        store = (base / "StageMediaStore.java").read_text()
        safe = store.split("private String safe(", 1)[1].split("Selection selection()", 1)[0]
        self.assertIn('".video".equals(suffix)', safe)
        self.assertIn("BundledBgvCatalog.BUILT_IN", safe)
        self.assertIn('(clip.id + ".video").equals(name)', safe)
        self.assertIn("new File(root, name).isFile()", safe)
        activity = (base / "MainActivity.java").read_text()
        self.assertIn('session.scenic == null && "scenic".equals(session.stageKind())', activity)

    def test_first_launch_activates_the_newly_created_stage(self) -> None:
        source = (REPO_ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java").read_text()
        start = source.index("protected void onStart()")
        body = source[start:source.index("protected void onStop()", start)]
        self.assertLess(body.index("session.listen(this::render);"),
                        body.index("updatePrimaryStageVisibility();"))
        visibility = source.split("private void updatePrimaryStageVisibility()", 1)[1].split(
            "private void buildWindow()", 1)[0]
        self.assertIn("stagePresenter.setVisualActive(visible && session.foreground", visibility)

    def test_live_video_evidence_comes_from_texture_updates(self) -> None:
        base = REPO_ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"
        background = (base / "stage/BackgroundStage.java").read_text()
        callback = background.split("void onSurfaceTextureUpdated(", 1)[1].split("});", 1)[0]
        self.assertIn("videoFrameListener.run();", callback)
        self.assertIn("visualActive", callback)
        self.assertIn("currentSource == Source.BGV", callback)
        presenter = (base / "stage/StagePresenterImpl.java").read_text()
        self.assertIn("backgroundStage.setVideoFrameListener(", presenter)
        ticker = presenter.split("frameTicker = new Runnable()", 1)[1].split("// Initially hide", 1)[0]
        self.assertNotIn("recordLiveFrame", ticker)
        fullscreen = (base / "StageSurface.java").read_text()
        refresh = fullscreen.split("void refresh()", 1)[1].split("void mountCamera", 1)[0]
        self.assertNotIn("recordLiveFrame", refresh)
        callback = fullscreen.split("void onSurfaceTextureUpdated(", 1)[1]
        self.assertIn("presence.recordLiveFrame();", callback)
        self.assertIn("active", callback)

    def test_runtime_failure_fails_ci_but_diagnostics_are_preserved(self) -> None:
        workflow = (REPO_ROOT / ".github/workflows/android-validation.yml").read_text()
        runtime = workflow.split("- name: Android emulator runtime checks", 1)[1].split("- name:", 1)[0]
        self.assertNotIn("continue-on-error: true", runtime)
        diagnostics = workflow.split("- name: Preserve Android runtime diagnostics", 1)[1]
        self.assertIn("if: always()", diagnostics)
        self.assertIn("name: android-reconstruction-checks", diagnostics)

    def test_standby_checks_run_after_the_stage_view_is_resolved(self) -> None:
        """The standby checks read persistentPrimaryStage, so it must already be assigned.

        Regression: stageStandbyChecks() was once called above the assignment, so its first
        assertion failed, the instrumentation process crashed before any capture() ran, and
        the emulator step still reported success because it is continue-on-error.
        """
        source_path = (
            REPO_ROOT / "apps/android/app/src/androidTest/java/ph/kanta/reborn/RuntimeChecks.java"
        )
        source = source_path.read_text(encoding="utf-8")
        start = source.index("public void onStart()")
        # onStart() is bounded by the javadoc of the first helper it calls.
        body = source[start:source.index("Proves the empty stage", start)]

        assignment = body.index("persistentPrimaryStage = activity.getWindow()")
        standby = body.index("stageStandbyChecks();")
        self.assertLess(
            assignment,
            standby,
            "stageStandbyChecks() runs before persistentPrimaryStage is assigned, so its "
            "first check throws before any screenshot is captured",
        )

        # The helpers behind the standby assertions must not silently tolerate a null stage.
        for helper in ("stageStandbyChecks", "standbyLiveFrame"):
            match = re.search(
                r"private [\w<>.\[\]]+ " + helper + r"\([^)]*\)\s*\{",
                source,
            )
            self.assertIsNotNone(match, helper + " helper disappeared; update this guard")
            self.assertIn(
                "persistentPrimaryStage",
                source[match.end():match.end() + 700],
                helper + " no longer reads persistentPrimaryStage; update this guard",
            )


    def test_emulator_has_gecko_engine_memory_headroom(self) -> None:
        source = (ROOT / "run-android-runtime.py").read_text(encoding="utf-8")
        # The x86_64 CI emulator must give the GeckoView engine real headroom:
        # the 2 GiB default let the app process OOM during the browser check.
        self.assertIn('"-memory", "4096"', source)
        self.assertNotIn('"-memory", "2048"', source)


if __name__ == "__main__":
    def test_emulator_audio_clock_not_frozen(self) -> None:
        # The audible playback clock is driven by AudioTrack.getPlaybackHeadPosition().
        # The headless emulator must keep its guest audio backend alive so the playhead
        # advances. "-no-audio" disables the audio backend entirely and freezes the
        # playback head; QEMU_AUDIO_DRV=none uses QEMU's internal timer-driven dummy
        # sink which keeps the clock advancing without any host audio hardware.
        source = (ROOT / "run-android-runtime.py").read_text(encoding="utf-8")
        launch = source.split("subprocess.Popen([", 1)[1].split("], env=env", 1)[0]
        # Strip comments so explanatory text is not mistaken for flags.
        launch_args = "\n".join(line.split("#", 1)[0] for line in launch.splitlines())
        self.assertNotIn('"-no-audio"', launch_args)
        # QEMU_AUDIO_DRV=none selects QEMU's internal timer-driven dummy audio backend
        # which keeps the guest audio clock advancing without any host audio device.
        self.assertIn('env["QEMU_AUDIO_DRV"] = "none"', source)

    unittest.main()
