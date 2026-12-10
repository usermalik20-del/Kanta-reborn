"""Focused source contract for the deliberately small Android updater surface."""
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java"
MANAGER = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/update/AppUpdateManager.java"


class AndroidUpdaterUiContractTests(unittest.TestCase):
    def test_versions_and_only_user_actions_are_visible(self):
        source = MAIN.read_text(encoding="utf-8")
        panel = source.split("private void showUpdatePanel()", 1)[1].split(
            "private String installedVersionText()", 1)[0]
        self.assertIn('R.string.updater_current_version', panel)
        self.assertIn('R.string.updater_available_version', panel)
        self.assertIn('button("Check for updates"', panel)
        self.assertIn('button("Download"', panel)
        self.assertIn('button("Install"', panel)
        self.assertIn('button("Roll back to previous version"', panel)
        self.assertNotIn("UpdatePolicy.FEED_URL", panel)
        self.assertNotIn('button("Close"', panel)
        self.assertNotIn('button("Install update"', panel)

    def test_available_build_is_checked_before_download(self):
        source = MAIN.read_text(encoding="utf-8")
        self.assertIn("private UpdateManifest.AndroidBuild updateAvailableBuild;", source)
        self.assertIn("updateManager.downloadAvailableUpdate(", source)
        manager = MANAGER.read_text(encoding="utf-8")
        self.assertIn("AVAILABLE", manager)
        self.assertIn("void onAvailable(UpdateManifest.AndroidBuild build);", manager)
        self.assertIn("public void downloadAvailableUpdate(Listener listener)", manager)
        self.assertIn("listener.onAvailable(build);", manager)

    def test_abi_selection_space_and_resume_are_android_owned(self):
        manager = MANAGER.read_text(encoding="utf-8")
        self.assertIn("manifest.selectAndroid(android.os.Build.SUPPORTED_ABIS)", manager)
        self.assertIn("build == null ? null : stagedDigest(build.apkSha256())", manager)
        self.assertIn("stagingDir.getUsableSpace() < build.apkBytes() - existing", manager)
        self.assertIn("long written = resume ? existing : 0;", manager)
        self.assertIn("availableBuild = null;\n    try {", manager)

    def test_rollback_reuses_the_previous_build_and_update_gates(self):
        source = MAIN.read_text(encoding="utf-8")
        self.assertIn("private UpdateManifest.AndroidBuild updatePreviousBuild;", source)
        self.assertIn("button(\"Roll back to previous version\", this::rollbackToPreviousUpdate)", source)
        self.assertIn("onPreviousAvailable(UpdateManifest.AndroidBuild previous)", source)
        self.assertIn("updateManager.rollbackToPrevious(", source)
        manager = MANAGER.read_text(encoding="utf-8")
        self.assertIn("public void rollbackToPrevious(Listener listener)", manager)
        self.assertIn("manifest.selectPreviousAndroid(android.os.Build.SUPPORTED_ABIS)", manager)
        self.assertIn("previous.versionCode() >= installedVersionCode", manager)
        self.assertIn("listener.onPreviousAvailable(", manager)
        self.assertIn("deliver(previous, stagedSha, listener)", manager)


if __name__ == "__main__":
    unittest.main()
