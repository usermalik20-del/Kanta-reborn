import hashlib
import importlib.util
import io
import pathlib
import plistlib
import re
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location(
    "prepare",
    pathlib.Path(__file__).parents[1] / "prepare-verified-downloads.py",
)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

SOURCE = "a" * 40


def run_record(run_id=41, name="KANTA Android validation", source=SOURCE,
               conclusion="success", created="2026-10-24T00:00:00Z", branch="main"):
    return {
        "id": run_id,
        "name": name,
        "head_sha": source,
        "head_branch": branch,
        "status": "completed",
        "conclusion": conclusion,
        "created_at": created,
    }


def artifact_record(artifact_id=81, run_id=41, name="android-reconstruction-checks",
                    source=SOURCE, expired=False, created="2026-10-24T00:00:00Z"):
    return {
        "id": artifact_id,
        "name": name,
        "expired": expired,
        "created_at": created,
        "digest": "",
        "workflow_run": {
            "id": run_id,
            "head_sha": source,
            "head_branch": "main",
        },
    }


class DownloadContracts(unittest.TestCase):
    def test_latest_exact_main_run_must_succeed(self):
        good = run_record()
        newer_failure = run_record(
            run_id=42, conclusion="failure", created="2026-10-24T00:01:00Z"
        )
        with patch.object(
            module, "api", return_value={"workflow_runs": [good, newer_failure]}
        ):
            with self.assertRaisesRegex(ValueError, "latest run 42 concluded failure"):
                module.find_source_run(SOURCE, "KANTA Android validation", wait_seconds=0)

    def test_wrong_sha_and_feature_branch_are_not_accepted(self):
        wrong_sha = run_record(run_id=50, source="b" * 40)
        feature = run_record(run_id=51, branch="feature/test")
        with patch.object(
            module, "api", return_value={"workflow_runs": [wrong_sha, feature]}
        ):
            with self.assertRaisesRegex(ValueError, "no matching run is visible"):
                module.find_source_run(SOURCE, "KANTA Android validation", wait_seconds=0)

    def test_waits_for_a_run_to_become_visible(self):
        with patch.object(
            module, "api",
            side_effect=[
                {"workflow_runs": []},
                {"workflow_runs": [run_record()]},
            ],
        ), patch.object(module.time, "sleep"):
            found = module.find_source_run(
                SOURCE, "KANTA Android validation",
                wait_seconds=2,
            )
        self.assertEqual(found["id"], 41)

    def test_artifact_is_discovered_from_its_exact_successful_run(self):
        run = run_record()
        artifact = artifact_record()
        with patch.object(module, "api", return_value={"artifacts": [artifact]}):
            found = module.find_artifact(run, "android-reconstruction-checks")
        expected = {"run": 41, "artifact": 81, "source": SOURCE}
        module.accepted(run, found, expected)

    def test_expired_artifacts_are_ignored_and_newest_retry_is_selected(self):
        run = run_record()
        with patch.object(
            module, "api",
            return_value={"artifacts": [artifact_record(expired=True)]},
        ):
            with self.assertRaisesRegex(ValueError, "all matching artifacts have expired"):
                module.find_artifact(run, "android-reconstruction-checks")
        older=artifact_record(81,created="2026-10-24T00:00:00Z")
        newer=artifact_record(82,created="2026-10-24T00:05:00Z")
        with patch.object(module,"api",return_value={"artifacts":[newer,older]}):
            self.assertEqual(module.find_artifact(run,"android-reconstruction-checks")["id"],82)
        tied_low=artifact_record(81,created="2026-10-24T00:05:00Z")
        with patch.object(module,"api",return_value={"artifacts":[tied_low,newer]}):
            self.assertEqual(module.find_artifact(run,"android-reconstruction-checks")["id"],82)

    def test_resolver_requires_walkthrough_and_both_builds_for_same_sha(self):
        walkthrough = run_record(61, "KANTA iOS visual walkthrough")
        reconstruction = run_record(62, "KANTA Android validation")
        ios = run_record(63, "KANTA iOS unsigned artifacts")
        android_artifact = artifact_record(82, 62, "android-reconstruction-checks")
        ios_artifact = artifact_record(83, 63, "KANTA-personal-unsigned")
        with patch.object(
            module, "find_source_run",
            side_effect=[walkthrough, reconstruction, ios],
        ) as find_run, patch.object(
            module, "find_artifact",
            side_effect=[android_artifact, ios_artifact],
        ):
            found_walkthrough, android, device = module.resolve_source(SOURCE)
        self.assertEqual(found_walkthrough["id"], 61)
        self.assertEqual(android["expected"], {
            "run": 62, "artifact": 82, "source": SOURCE
        })
        self.assertEqual(device["expected"], {
            "run": 63, "artifact": 83, "source": SOURCE
        })
        self.assertEqual(find_run.call_count, 3)

    def test_invalid_source_sha_is_rejected_before_api_access(self):
        with patch.object(module, "api") as api_call:
            with self.assertRaisesRegex(ValueError, "full 40-character"):
                module.resolve_source("not-a-sha")
        api_call.assert_not_called()

    def test_wrong_run_or_source_identity_is_rejected(self):
        expected = {"run": 41, "artifact": 81, "source": SOURCE}
        with self.assertRaisesRegex(ValueError, "exact main revision"):
            module.accepted(
                run_record(source="b" * 40), artifact_record(), expected
            )
        with self.assertRaisesRegex(ValueError, "identity mismatch"):
            module.accepted(
                run_record(), artifact_record(82), expected
            )

    def test_unique_artifact_member_and_redirect_credentials(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w") as archive:
            archive.writestr("KANTA-personal-unsigned.ipa", b"device app")
        with zipfile.ZipFile(io.BytesIO(data.getvalue())) as archive:
            self.assertEqual(
                module.one(archive, "/KANTA-personal-unsigned.ipa"),
                b"device app",
            )
        request = module.urllib.request.Request(
            "https://api.github.com/artifact",
            headers={"Authorization": "Bearer fixture"},
        )
        redirected = module.SafeRedirect().redirect_request(
            request, None, 302, "Found", {},
            "https://storage.example/artifact.zip",
        )
        self.assertIsNone(redirected.get_header("Authorization"))

    def test_ambiguous_application_is_rejected(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w") as archive:
            archive.writestr("one/app-debug.apk", b"one")
            archive.writestr("two/app-debug.apk", b"two")
        with zipfile.ZipFile(io.BytesIO(data.getvalue())) as archive:
            with self.assertRaisesRegex(ValueError, "ambiguous"):
                module.one(archive, "/app-debug.apk")

    def test_unsigned_device_identity_and_checksum(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w") as archive:
            archive.writestr(
                "Payload/KANTA.app/Info.plist",
                plistlib.dumps({
                    "CFBundleIdentifier": "com.gelo.karaoke",
                    "CFBundleSupportedPlatforms": ["iPhoneOS"],
                }),
            )
            archive.writestr(
                "Payload/KANTA.app/THIRD_PARTY_AUDIO_NOTICES.txt",
                "fixture notices",
            )
        app = data.getvalue()
        expected = {"run": 63, "source": SOURCE}
        info = {
            "run_id": "63",
            "source_sha": SOURCE,
            "platform": "iPhoneOS",
            "signed": False,
            "personal_signing": True,
            "icloud_available": False,
        }
        checksum = hashlib.sha256(app).hexdigest()
        module.validate_ipa(app, info, checksum, expected)
        with self.assertRaisesRegex(ValueError, "checksum"):
            module.validate_ipa(app + b"changed", info, checksum, expected)
        with self.assertRaisesRegex(ValueError, "source identity"):
            module.validate_ipa(app, dict(info, source_sha="b" * 40), checksum, expected)
        with self.assertRaisesRegex(ValueError, "source identity"):
            module.validate_ipa(app, dict(info, signed=True), checksum, expected)

def workflow_event_section(source, event):
    triggers = source.split("\njobs:", 1)[0]
    match = re.search(
        rf"(?ms)^  {re.escape(event)}:\n(.*?)(?=^  [A-Za-z0-9_-]+:\n|^permissions:|\Z)",
        triggers,
    )
    if match is None:
        raise AssertionError(f"Missing {event} trigger in workflow")
    return match.group(1)


class ExactShaWorkflowTriggerContracts(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        root = pathlib.Path(__file__).resolve().parents[2]
        cls.walkthrough = (root / ".github/workflows/ios-visual-walkthrough.yml").read_text(encoding="utf-8")
        cls.archive = (root / ".github/workflows/ios-runtime-artifacts.yml").read_text(encoding="utf-8")

    def test_android_source_changes_never_trigger_ios_release_gates(self):
        for workflow_name, source in (("walkthrough", self.walkthrough), ("archive", self.archive)):
            for event in ("push", "pull_request"):
                with self.subTest(workflow=workflow_name, event=event):
                    section = workflow_event_section(source, event)
                    self.assertNotIn("'apps/android/**'", section)
                    self.assertNotIn("'tools/verify-android-companion-interface.py'", section)

    def test_android_companion_guard_is_owned_by_android_validation(self):
        root = pathlib.Path(__file__).resolve().parents[2]
        android = (root / ".github/workflows/android-validation.yml").read_text(encoding="utf-8")
        for event in ("push", "pull_request"):
            with self.subTest(event=event):
                section = workflow_event_section(android, event)
                self.assertIn("'tools/verify-android-companion-interface.py'", section)



class IOSSimulatorAcceptanceNamingTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        root = pathlib.Path(__file__).resolve().parents[2]
        cls.workflow = (root / ".github/workflows/ios-visual-walkthrough.yml").read_text(encoding="utf-8")
        cls.runner = (root / "tools/capture-ios-runtime.py").read_text(encoding="utf-8")
        cls.testing = (root / "docs/TESTING.md").read_text(encoding="utf-8")


    def test_required_run_names_match_root_workflow_definitions(self):
        root = pathlib.Path(__file__).resolve().parents[2]
        workflows = {
            "android_validation": ".github/workflows/android-validation.yml",
            "ios_unsigned": ".github/workflows/ios-runtime-artifacts.yml",
            "walkthrough": ".github/workflows/ios-visual-walkthrough.yml",
        }
        for key, relative_path in workflows.items():
            with self.subTest(workflow=key):
                source = (root / relative_path).read_text(encoding="utf-8")
                match = re.search(r"(?m)^name:\s*(.+)$", source)
                self.assertIsNotNone(match, relative_path)
                self.assertEqual(module.REQUIRED_RUNS[key], match.group(1).strip())

    def test_workflow_names_both_jobs_as_simulator_acceptance(self):
        self.assertIn("name: iPhone simulator acceptance", self.workflow)
        self.assertIn("name: iPad simulator acceptance", self.workflow)
        self.assertIn("- name: iPhone simulator walkthrough", self.workflow)
        self.assertIn("- name: iPad simulator walkthrough", self.workflow)
        self.assertNotRegex(self.workflow, r"(?i)real iPhone|real iPad")

    def test_runner_records_simulator_not_physical_device_evidence(self):
        self.assertIn("Capture iPhone/iPad simulator interactions", self.runner)
        self.assertIn("platform=iOS Simulator", self.runner)
        self.assertIn("do not prove physical-device behavior", self.runner)
        self.assertNotIn("Capture real iPhone/iPad interactions", self.runner)

    def test_testing_policy_separates_simulator_and_physical_device_acceptance(self):
        self.assertIn("simulator UI acceptance", self.testing)
        self.assertIn("physical-device acceptance", self.testing)


class AutomaticVerifiedDownloadPublishingContracts(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        root = pathlib.Path(__file__).resolve().parents[2]
        cls.android = (root / ".github/workflows/android-validation.yml").read_text(encoding="utf-8")
        cls.archive = (root / ".github/workflows/ios-runtime-artifacts.yml").read_text(encoding="utf-8")
        cls.visual = (root / ".github/workflows/ios-visual-walkthrough.yml").read_text(encoding="utf-8")
        cls.publisher = (root / ".github/workflows/platform-download-publishing.yml").read_text(encoding="utf-8")
        cls.contracts = (root / ".github/workflows/verified-downloads.yml").read_text(encoding="utf-8")

    def test_artifact_response_limit_covers_gecko_release_artifact(self):
        self.assertEqual(module.LIMIT, 2 * 1024 * 1024 * 1024)

    def test_android_artifact_retains_release_candidate_and_debug_runtime_apks(self):
        self.assertIn("apps/android/app/build/outputs/apk/release/*.apk", self.android)
        self.assertIn("apps/android/app/build/outputs/apk/debug/*.apk", self.android)
        prepare = (pathlib.Path(__file__).resolve().parents[1] / "prepare-verified-downloads.py").read_text()
        self.assertIn('one(archive, "/outputs/apk/release/app-release.apk")', prepare)

    def test_android_release_notes_are_detailed_and_evidence_backed(self):
        self.assertIn("tools/generate-android-release-notes.py", self.publisher)
        self.assertIn("--notes-file", self.publisher)
        self.assertIn("pull-requests: read", self.publisher)
        self.assertIn("SOURCE_RUN_ID: ${{ github.event.workflow_run.id }}", self.publisher)
        self.assertNotIn("Verified CI build ${SOURCE_SHA:0:8}. Durable OTA artifact.", self.publisher)
        self.assertLess(self.publisher.index("generate-android-release-notes.py"),
                        self.publisher.index("gh release create"))
        self.assertNotIn("gh release edit", self.publisher)

    def test_android_and_ios_publishing_are_separate_completion_paths(self):
        self.assertIn("KANTA Android validation", self.publisher)
        self.assertIn("KANTA iOS unsigned artifacts", self.publisher)
        self.assertIn("github.event.workflow_run.name == 'KANTA Android validation'", self.publisher)
        self.assertIn("github.event.workflow_run.name == 'KANTA iOS unsigned artifacts'", self.publisher)
        self.assertIn("PLATFORM:", self.publisher)
        self.assertIn("tools/prepare-platform-download.py", self.publisher)
        self.assertIn("tools/publish-platform-download.py", self.publisher)
        self.assertNotIn('workflows: ["KANTA iOS unsigned artifacts"]', self.contracts)

    def test_ios_requires_walkthrough_but_android_does_not(self):
        prepare = (pathlib.Path(__file__).resolve().parents[1] / "prepare-platform-download.py").read_text()
        android_branch = prepare.split('if platform == "android":', 1)[1].split("else:", 1)[0]
        ios_branch = prepare.split("else:", 1)[1]
        self.assertNotIn('REQUIRED_RUNS["walkthrough"]', android_branch)
        self.assertIn('REQUIRED_RUNS["walkthrough"]', ios_branch)

    def test_platform_publisher_preserves_other_platform_and_serializes_writes(self):
        publisher = (pathlib.Path(__file__).resolve().parents[1] / "publish-platform-download.py").read_text()
        self.assertIn('manifest["platforms"][platform] = entry', publisher)
        self.assertIn('manifest[platform] = entry', publisher)
        self.assertIn("PLATFORM", publisher)
        self.assertIn("platform-download-publishing", self.publisher)
        self.assertIn("ref: main", self.publisher)
        self.assertIn("git push origin HEAD:main", self.publisher)
        self.assertIn("sort_by(.created_at)", self.publisher)
        self.assertIn("last // error(\"no matching platform package artifact\")", self.publisher)

    def test_release_tooling_does_not_trigger_native_platform_builds(self):
        release_paths = (
            "'tools/prepare-verified-downloads.py'",
            "'tools/publish-verified-downloads.py'",
            "'tools/prepare-platform-download.py'",
            "'tools/publish-platform-download.py'",
        )
        for source in (self.android, self.archive, self.visual):
            for event in ("push", "pull_request"):
                section = workflow_event_section(source, event)
                for path in release_paths:
                    self.assertNotIn(path, section)


if __name__ == "__main__":
    unittest.main()
