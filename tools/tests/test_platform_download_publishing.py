import importlib.util
import json
import os
import subprocess
from datetime import datetime, timedelta, timezone
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("platform_publisher", ROOT / "publish-platform-download.py")
publisher = importlib.util.module_from_spec(spec)
spec.loader.exec_module(publisher)
notes_spec = importlib.util.spec_from_file_location("release_notes", ROOT / "generate-android-release-notes.py")
release_notes = importlib.util.module_from_spec(notes_spec)
notes_spec.loader.exec_module(release_notes)

class PlatformPublisherTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        (self.root / "apps/web").mkdir(parents=True)
        (self.root / "verified-downloads/android").mkdir(parents=True)
        (self.root / "verified-downloads/ios").mkdir(parents=True)
        self.git("init", "--quiet")
        self.git("config", "user.name", "KANTA tests")
        self.git("config", "user.email", "kanta-tests@example.invalid")
        (self.root / "history.txt").write_text("older")
        self.git("add", "history.txt")
        self.git("commit", "-m", "older source")
        self.old_source = self.git("rev-parse", "HEAD")
        (self.root / "history.txt").write_text("newer")
        self.git("commit", "-am", "newer source")
        self.new_source = self.git("rev-parse", "HEAD")
        tree = self.git("write-tree")
        self.unrelated_source = self.git("commit-tree", tree, "-m", "unrelated source")
        android_entry = {
            "source": self.old_source, "run": 10, "artifact": 11,
            "packagingRun": 800, "packagingArtifact": 801,
            "downloadUrl": "https://github.com/usermalik20-del/Kanta-reborn/actions/runs/800/artifacts/801",
            "signInRequired": True, "artifactName": "KANTA-Android-preview-download",
            "retentionDays": 30, "sha256": "a" * 64, "apkSha256": "b" * 64,
            "bytes": 123, "signed": "release",
        }
        ios_entry = {
            "source": self.old_source, "run": 20, "artifact": 21,
            "packagingRun": 800, "packagingArtifact": 802,
            "downloadUrl": "https://github.com/usermalik20-del/Kanta-reborn/actions/runs/800/artifacts/802",
            "signInRequired": True, "artifactName": "KANTA-iOS-personal-unsigned-download",
            "retentionDays": 30, "sha256": "c" * 64, "ipaSha256": "d" * 64,
            "bytes": 456, "signed": False,
        }
        (self.root / "apps/web/downloads.json").write_text(json.dumps({
            "repository": "usermalik20-del/Kanta-reborn",
            "packagingRun": 800,
            "signInRequired": True,
            "android": android_entry,
            "ios": ios_entry,
            "platforms": {
                "android": dict(android_entry),
                "ios": dict(ios_entry),
            },
        }))
        for page in ("android.html", "ios-download.html"):
            (self.root / "apps/web" / page).write_text(
                '<section class="section" id="download"><h2>Old</h2></section><p>Keep page content</p>'
            )
        self.now = datetime.now(timezone.utc).replace(microsecond=0)
        created = self.now - timedelta(hours=1)
        expires = created + timedelta(days=30)
        stamp = lambda value: value.isoformat().replace("+00:00", "Z")
        self.env = patch.dict(os.environ, {
            "PLATFORM": "android", "GITHUB_RUN_ID": "900",
            "PACKAGE_ARTIFACT_ID": "901", "PACKAGE_ARTIFACT_SHA256": "a" * 64,
            "PACKAGE_CREATED_AT": stamp(created), "PACKAGE_EXPIRES_AT": stamp(expires),
            "GITHUB_REPOSITORY": "usermalik20-del/Kanta-reborn",
            "KANTA_RELEASE_REPO": "usermalik20-del/Kanta-release-packages",
        })
        self.env.start()
        self.root_patch = patch.object(publisher, "ROOT", self.root)
        # RELEASE_REPO is read at module import; pin it the same way ROOT is.
        self.release_repo_patch = patch.object(
            publisher, "RELEASE_REPO", "usermalik20-del/Kanta-release-packages")
        self.release_repo_patch.start()
        self.root_patch.start()
        (self.root / "verified-downloads/android/build-info.json").write_text(json.dumps({
            "platform": "android", "source": self.new_source, "run": 100, "artifact": 101,
            "artifacts": [{"abi": abi, "source": self.new_source,
                           "file": "app-" + abi + "-release.apk",
                           "sha256": ("c" * 64 if abi == "arm64-v8a" else chr(ord(abi[0])) * 64),
                           "bytes": 123} for abi in ("arm64-v8a", "armeabi-v7a")],
            "signed": "release",
        }))
        (self.root / "verified-downloads/android/apk-metadata.json").write_text(json.dumps({
            "artifacts": [{"abi": abi, "source": self.new_source, "versionCode": 702,
                           "versionName": "0.10.0-reconstruction", "minSdk": 26,
                           "signerSha256": "b" * 64, "apkSha256": "d" * 64,
                           "apkBytes": 123} for abi in ("arm64-v8a", "armeabi-v7a")]
        }))

    def git(self, *args):
        result = subprocess.run(
            ["git", *args],
            cwd=self.root,
            check=True,
            capture_output=True,
            text=True,
        )
        return result.stdout.strip()

    def tearDown(self):
        self.root_patch.stop()
        self.release_repo_patch.stop()
        self.env.stop()
        self.temp.cleanup()

    def test_android_publish_preserves_existing_ios_entry_and_page(self):
        result = publisher.publish()
        self.assertEqual(result["android"]["source"], self.new_source)
        self.assertEqual(result["ios"]["source"], self.old_source)
        self.assertEqual(result["platforms"]["ios"]["source"], self.old_source)
        self.assertEqual(result["platforms"]["ios"]["run"], 20)
        self.assertEqual(result["ios"]["packagingRun"], 800)
        self.assertEqual(result["ios"]["downloadUrl"], "https://github.com/usermalik20-del/Kanta-reborn/actions/runs/800/artifacts/802")
        self.assertTrue(result["ios"]["signInRequired"])
        self.assertFalse(result["android"]["signInRequired"])
        self.assertNotIn("signInRequired", result)
        self.assertEqual(result["android"]["packagingRun"], 900)
        self.assertIn("Old", (self.root / "apps/web/ios-download.html").read_text())
        self.assertIn("releases/download", result["android"]["downloadUrl"])
        self.assertTrue(result["android"]["downloadUrl"].endswith(".apk"))
        android_page = (self.root / "apps/web/android.html").read_text()
        self.assertIn("Keep page content", android_page)
        self.assertIn("SHA256.txt covers every artifact", android_page)
        self.assertIn('href="https://github.com/usermalik20-del/Kanta-release-packages/releases/download/v0.10.0-preview-' + self.new_source[:8] + '/app-armeabi-v7a-release.apk">', android_page)

    def test_android_publish_handles_redesigned_section_reveal_class(self):
        # The website redesign renders the download section as class="section reveal".
        # The publisher must still rewrite it and preserve the extra class token.
        (self.root / "apps/web/android.html").write_text(
            '<section class="section reveal" id="download"><h2>Old redesign</h2></section><p>Keep page content</p>'
        )
        result = publisher.publish()
        page = (self.root / "apps/web/android.html").read_text()
        self.assertIn('<section class="section reveal" id="download">', page)
        self.assertIn('SHA256.txt covers every artifact', page)
        self.assertIn("Keep page content", page)
        self.assertIn("releases/download", result["android"]["downloadUrl"])
        self.assertTrue(result["android"]["downloadUrl"].endswith(".apk"))

    def test_ios_publish_requires_walkthrough_and_preserves_android(self):
        with patch.dict(os.environ, {"PLATFORM": "ios"}):
            (self.root / "verified-downloads/ios/build-info.json").write_text(json.dumps({
                "platform": "ios", "source": self.new_source, "run": 200, "artifact": 201,
                "file": "test.ipa", "sha256": "e" * 64, "bytes": 456,
                "signed": False, "walkthroughRun": 202,
            }))
            result = publisher.publish()
        self.assertEqual(result["android"]["source"], self.old_source)
        self.assertEqual(result["platforms"]["android"]["source"], self.old_source)
        self.assertEqual(result["platforms"]["android"]["run"], 10)
        self.assertEqual(result["android"]["packagingRun"], 800)
        self.assertEqual(result["ios"]["packagingRun"], 900)
        self.assertEqual(result["android"]["downloadUrl"], "https://github.com/usermalik20-del/Kanta-reborn/actions/runs/800/artifacts/801")
        self.assertTrue(result["android"]["signInRequired"])
        self.assertTrue(result["ios"]["signInRequired"])
        self.assertNotIn("signInRequired", result)
        self.assertEqual(result["ios"]["downloadUrl"], "https://github.com/usermalik20-del/Kanta-reborn/actions/runs/900/artifacts/901")
        self.assertNotIn("releaseUrl", result["ios"])
        ios_page = (self.root / "apps/web/ios-download.html").read_text()
        self.assertIn("GitHub sign-in required", ios_page)
        self.assertNotIn("No sign-in required", ios_page)
        self.assertIn("Old", (self.root / "apps/web/android.html").read_text())
        self.assertEqual(result["ios"]["source"], self.new_source)
        self.assertTrue(result["ios"]["personalSigningRequired"])

    def test_ios_without_walkthrough_is_rejected(self):
        with patch.dict(os.environ, {"PLATFORM": "ios"}):
            (self.root / "verified-downloads/ios/build-info.json").write_text(json.dumps({
                "platform": "ios", "source": self.new_source, "run": 200, "artifact": 201,
                "file": "test.ipa", "sha256": "e" * 64, "bytes": 456, "signed": False,
            }))
            with self.assertRaisesRegex(ValueError, "simulator walkthrough"):
                publisher.publish()

    def test_stale_completion_cannot_replace_newer_published_source(self):
        path = self.root / "apps/web/downloads.json"
        manifest = json.loads(path.read_text())
        manifest["android"]["source"] = self.new_source
        manifest["platforms"]["android"]["source"] = self.new_source
        path.write_text(json.dumps(manifest))
        build_info = self.root / "verified-downloads/android/build-info.json"
        stale = json.loads(build_info.read_text())
        stale["source"] = self.old_source
        build_info.write_text(json.dumps(stale))
        manifest_before = path.read_text()
        page_before = (self.root / "apps/web/android.html").read_text()

        with self.assertRaisesRegex(ValueError, "Refusing stale android publication"):
            publisher.publish()

        self.assertEqual(path.read_text(), manifest_before)
        self.assertEqual((self.root / "apps/web/android.html").read_text(), page_before)

    def test_unrelated_source_history_is_rejected(self):
        build_info = self.root / "verified-downloads/android/build-info.json"
        unrelated = json.loads(build_info.read_text())
        unrelated["source"] = self.unrelated_source
        build_info.write_text(json.dumps(unrelated))

        with self.assertRaisesRegex(ValueError, "unrelated source history"):
            publisher.publish()

    def test_older_retry_for_same_source_cannot_replace_newer_publication(self):
        path = self.root / "apps/web/downloads.json"
        manifest = json.loads(path.read_text())
        manifest["android"].update({"source": self.new_source, "run": 300})
        manifest["platforms"]["android"].update({"source": self.new_source, "run": 300})
        path.write_text(json.dumps(manifest))
        build_info = self.root / "verified-downloads/android/build-info.json"
        retry = json.loads(build_info.read_text())
        retry.update({"source": self.new_source, "run": 200})
        build_info.write_text(json.dumps(retry))
        before = path.read_text()
        page_before = (self.root / "apps/web/android.html").read_text()

        with self.assertRaisesRegex(ValueError, "Refusing older android source run"):
            publisher.publish()

        self.assertEqual(path.read_text(), before)
        self.assertEqual((self.root / "apps/web/android.html").read_text(), page_before)

    def test_newer_retry_for_same_source_can_replace_older_run(self):
        path = self.root / "apps/web/downloads.json"
        manifest = json.loads(path.read_text())
        manifest["android"].update({"source": self.new_source, "run": 100})
        manifest["platforms"]["android"].update({"source": self.new_source, "run": 100})
        path.write_text(json.dumps(manifest))
        build_info = self.root / "verified-downloads/android/build-info.json"
        retry = json.loads(build_info.read_text())
        retry.update({"source": self.new_source, "run": 200})
        build_info.write_text(json.dumps(retry))

        result = publisher.publish()

        self.assertEqual(result["android"]["source"], self.new_source)
        self.assertEqual(result["android"]["run"], 200)

class AndroidReleaseNotesTests(unittest.TestCase):
    REPO = "usermalik20-del/Kanta-reborn"
    SHA = "a" * 40
    SIGNER = "b" * 64

    def test_previous_android_release_skips_malformed_or_non_android_releases(self):
        releases = [
            {"tag_name":"v0.10.0-preview-${SOURCE", "created_at":"2026-11-05T00:00:00Z", "assets":[{"name":"KANTA-Android-preview-x.apk"}]},
            {"tag_name":"v0.10.0-preview-deadbee", "created_at":"2026-11-04T00:00:00Z", "assets":[{"name":"KANTA-Android-preview-deadbee.apk"}]},
            {"tag_name":"v0.10.0-preview-cafebabe", "created_at":"2026-11-03T00:00:00Z", "assets":[{"name":"KANTA-Android-preview-cafebabe.apk"}]},
            {"tag_name":"v0.10.0-preview-ffffffff", "created_at":"2026-11-06T00:00:00Z", "assets":[{"name":"KANTA-iOS-personal-unsigned-ffffffff.ipa"}]},
        ]
        self.assertEqual(release_notes.previous_android_release(releases,self.SHA)["tag_name"],"v0.10.0-preview-deadbee")

    def test_previous_android_release_accepts_current_pipeline_asset_names(self):
        # The 1.0.0 pipeline uploads app-{abi}-release.apk. The filter must treat
        # those as Android releases, or it falls back to the last
        # KANTA-Android-preview-* release and the commit range outgrows the
        # bounded comparison query.
        releases = [
            {"tag_name":"v1.0.0.1074-preview-76a3bedc", "created_at":"2026-12-11T00:00:00Z",
             "assets":[{"name":"app-arm64-v8a-release.apk"},{"name":"app-armeabi-v7a-release.apk"}]},
            {"tag_name":"v0.10.0.1015-preview-5a07cd43", "created_at":"2026-11-20T00:00:00Z",
             "assets":[{"name":"KANTA-Android-preview-5a07cd43.apk"}]},
            # Same source sha as the current build: must be skipped regardless of naming.
            {"tag_name":"v1.0.0.1099-preview-" + self.SHA[:8], "created_at":"2026-12-12T00:00:00Z",
             "assets":[{"name":"app-arm64-v8a-release.apk"}]},
        ]
        self.assertEqual(release_notes.previous_android_release(releases,self.SHA)["tag_name"],"v1.0.0.1074-preview-76a3bedc")

    def test_pr_body_keeps_detail_and_removes_html_trackers_and_credentials(self):
        body="## What changed\n- Better queue flow\n![pixel](https://tracker.invalid/pixel)\n<iframe src=\"x\"></iframe>\nAPI_TOKEN=ghp_abcdefghijklmnopqrstuvwxyz012345\n"
        text=release_notes.summarize_pr_body(body)
        self.assertIn("Better queue flow",text)
        self.assertNotIn("tracker.invalid",text)
        self.assertNotIn("<iframe",text)
        self.assertNotIn("ghp_abcdefghijklmnopqrstuvwxyz",text)
        self.assertIn("credential-bearing line omitted",text)

    def test_notes_are_detailed_and_source_exact(self):
        pr={"number":155,"title":"Android stage changes","html_url":"https://github.com/x/pull/155","body":"## What it adds\n- Detailed vocal-monitor controls\n- Party pads\nValidation: Earlier candidate passed"}
        base={"versionName":"0.10.0-reconstruction","versionCode":702,"minSdk":26,"apkBytes":81800964,"signerSha256":self.SIGNER,"signerTransition":False,"file":"app-arm64-v8a-release.apk"}
        meta={"artifacts":[{**base,"abi":"arm64-v8a","apkSha256":"c"*64},
                           {**base,"abi":"armeabi-v7a","apkSha256":"d"*64,"file":"app-armeabi-v7a-release.apk"}]}
        previous={"tag_name":"v0.10.0-preview-deadbee"}
        release_repo="usermalik20-del/Kanta-release-packages"
        text=release_notes.render_notes(self.REPO,release_repo,self.SHA,{"id":123,"run_number":456},"789",meta,previous,"d"*40,[pr],[])
        for value in (self.SHA,"v0.10.0-preview-deadbee","#155 — Android stage changes","Detailed vocal-monitor controls","Run #456","Run #789","81,800,964","c"*64,"d"*64,self.SIGNER,"same signing identity","not physical-device acceptance"):
            self.assertIn(value,text)
        # Durable asset links point at the release repository, provenance at source.
        self.assertIn(release_repo+"/releases/download/v0.10.0-preview-"+self.SHA[:8]+"/app-arm64-v8a-release.apk",text)
        self.assertIn(self.REPO+"/commit/"+self.SHA,text)
        self.assertLess(text.index("What changed"),text.index("Validation and limits"))
        self.assertNotIn("Earlier candidate passed",text)

    def test_signer_transition_warns_of_required_reinstall(self):
        base={"versionName":"0.10.0-reconstruction","versionCode":702,"minSdk":26,"apkSha256":"c"*64,"apkBytes":800,"signerSha256":self.SIGNER,"signerTransition":True,"file":"a.apk"}
        meta={"artifacts":[{**base,"abi":"arm64-v8a"},{**base,"abi":"armeabi-v7a","file":"b.apk"}]}
        text=release_notes.render_notes(self.REPO,self.REPO,self.SHA,{"id":1,"run_number":2},"3",meta,None,None,[],[])
        self.assertIn("new signing identity",text)
        self.assertIn("cannot update in place",text)

    def test_compare_hides_generated_download_publication_commit(self):
        commit=lambda sha,msg:{"sha":sha,"commit":{"message":msg}}
        with patch.object(release_notes,"api_json",side_effect=[
            {"status":"ahead","commits":[commit("a"*40,"chore(downloads): publish verified android build"),commit("b"*40,"fix: user-facing correction")]},
            [],[]]):
            _,_,prs,direct=release_notes.change_summary(self.REPO,self.SHA,{"tag_name":"v0.10.0-preview-ddddddd"},"token")
        self.assertEqual(prs,[])
        self.assertEqual(direct,["fix: user-facing correction"])

    def test_compare_uses_tag_source_suffix_as_provenance(self):
        # The release repository holds no source history, so the comparison
        # range is derived from the previous tag's source-SHA suffix.
        seen=[]
        def fake_api(repo,path,token):
            seen.append(path)
            return {"status":"ahead","commits":[]}
        with patch.object(release_notes,"api_json",side_effect=fake_api):
            prior,_,prs,commits=release_notes.change_summary(self.REPO,self.SHA,{"tag_name":"v0.10.0-preview-ddddddd"},"token")
        self.assertEqual(prior,"ddddddd")
        self.assertEqual(seen[0],"compare/ddddddd..."+self.SHA+"?per_page=100")

    def test_compare_refuses_truncated_commit_range(self):
        with patch.object(release_notes,"api_json",side_effect=[
            {"status":"ahead","total_commits":101,"commits":[]}]):
            with self.assertRaisesRegex(release_notes.NotesError,"bounded release-note query"):
                release_notes.change_summary(self.REPO,self.SHA,{"tag_name":"v0.10.0-preview-ddddddd"},"token")

    def test_compare_collects_and_deduplicates_merged_prs(self):
        pr={"number":9,"title":"Detailed feature","merged_at":"2026-11-01T00:00:00Z","body":"details"}
        with patch.object(release_notes,"api_json",side_effect=[{"status":"ahead","commits":[{"sha":"a"*40,"commit":{"message":"merge one"}},{"sha":"b"*40,"commit":{"message":"merge two"}}]},[pr],[pr]]):
            prior,_,prs,commits=release_notes.change_summary(self.REPO,self.SHA,{"tag_name":"v0.10.0-preview-ddddddd"},"token")
        self.assertEqual(prior,"ddddddd")
        self.assertEqual([item["number"] for item in prs],[9])
        self.assertEqual(commits,[])


if __name__ == "__main__":
    unittest.main()
