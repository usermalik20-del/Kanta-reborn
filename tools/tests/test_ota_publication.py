"""Test that publishing workflows and artifacts follow the expected contract."""
import importlib.util
import unittest
from unittest.mock import patch
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location("ota",ROOT/"verify-ota-publication.py")
ota=importlib.util.module_from_spec(spec); spec.loader.exec_module(ota)
class OtaPublicationTests(unittest.TestCase):
 def test_aapt_metadata_is_strict(self):
  d=ota.parse_badging("package: name='ph.kanta.reborn' versionCode='12' versionName='0.12-preview' platformBuildVersionCode='36'\nsdkVersion:'26'\n")
  self.assertEqual(d,{"versionCode":12,"versionName":"0.12-preview","minSdk":26})
 def test_compile_sdk_is_not_used_as_min_sdk(self):
  with self.assertRaises(ota.OtaError):
   ota.parse_badging("package: name='ph.kanta.reborn' versionCode='12' versionName='x' platformBuildVersionCode='36'\n")
 def test_wrong_package_refused(self):
  with self.assertRaises(ota.OtaError): ota.parse_badging("package: name='other' versionCode='12' versionName='x' sdkVersion:'26'\n")
 def test_multiple_signers_refused(self):
  line="Signer #1 certificate SHA-256 digest: "+"a"*64+"\nSigner #2 certificate SHA-256 digest: "+"b"*64
  with self.assertRaises(ota.OtaError): ota.parse_signer(line)
 def test_invalid_signer_refused(self):
  with self.assertRaises(ota.OtaError): ota.parse_signer("Signer #1 certificate SHA-256 digest: nope")
 def test_missing_history_refuses_bootstrap(self):
  with self.assertRaises(ota.OtaError): ota.verify({"signerSha256": "a" * 64}, None, "aapt", "apksigner")
 def test_unapproved_signer_transition_still_refused(self):
  candidate={"signerSha256":ota.APPROVED_RELEASE_SIGNER_SHA256}
  old={"android":{}}
  with patch.object(ota,"previous_signer",return_value="a"*64):
   with self.assertRaises(ota.OtaError): ota.verify(candidate,old,"aapt","apksigner")
 def test_explicitly_pinned_new_signer_allows_only_that_transition(self):
  candidate={"signerSha256":ota.APPROVED_RELEASE_SIGNER_SHA256}
  old={"android":{}}
  with patch.object(ota,"previous_signer",return_value="a"*64):
   result=ota.verify(candidate,old,"aapt","apksigner",ota.APPROVED_RELEASE_SIGNER_SHA256)
  self.assertEqual(result["previousSignerSha256"],"a"*64)
  self.assertTrue(result["signerTransition"])
 def test_invalid_transition_pin_refused(self):
  with patch.object(ota,"previous_signer",return_value="a"*64):
   with self.assertRaises(ota.OtaError):
    ota.verify({"signerSha256":"a"*64},{"android":{}},"aapt","apksigner","not-a-fingerprint")
 def test_wrong_candidate_cannot_use_pinned_transition(self):
  old={"android":{}}
  with patch.object(ota,"previous_signer",return_value="a"*64):
   with self.assertRaises(ota.OtaError):
    ota.verify({"signerSha256":"b"*64},old,"aapt","apksigner",ota.APPROVED_RELEASE_SIGNER_SHA256)
 def test_matching_approved_signer_is_not_a_transition(self):
  old={"android":{}}
  with patch.object(ota,"previous_signer",return_value=ota.APPROVED_RELEASE_SIGNER_SHA256):
   result=ota.verify({"signerSha256":ota.APPROVED_RELEASE_SIGNER_SHA256},old,"aapt","apksigner",ota.APPROVED_RELEASE_SIGNER_SHA256)
  self.assertFalse(result["signerTransition"])
class PreviousSignerIdentitySkipTests(unittest.TestCase):
 def _feed(self,digest):
  return {"formatVersion":2,"android":[{"abi":"arm64-v8a","apkUrl":"https://github.com/x/y/releases/download/t/a.apk","apkSha256":digest},
                                        {"abi":"armeabi-v7a","apkUrl":"https://github.com/x/y/releases/download/t/b.apk","apkSha256":digest}]}
 def test_identity_local_bytes_skip_the_fetch(self):
  digest="c"*64; signer="d"*64
  feed=self._feed(digest)
  local={"arm64-v8a":{"apkSha256":digest,"signerSha256":signer},
         "armeabi-v7a":{"apkSha256":digest,"signerSha256":signer}}
  def boom(*a,**k): raise AssertionError("fetch must be skipped for identical local bytes")
  with patch.object(ota,"fetch_previous_apk",side_effect=boom):
   self.assertEqual(ota.previous_signer(feed,"aapt","apksigner",local),signer)
 def test_different_local_bytes_still_fetch(self):
  feed=self._feed("c"*64)
  local={"arm64-v8a":{"apkSha256":"e"*64,"signerSha256":"d"*64},
         "armeabi-v7a":{"apkSha256":"e"*64,"signerSha256":"d"*64}}
  with patch.object(ota,"fetch_previous_apk",return_value=None) as fetch, \
       patch.object(ota,"inspect_apk",return_value={"signerSha256":"f"*64}):
   self.assertEqual(ota.previous_signer(feed,"aapt","apksigner",local),"f"*64)
  self.assertEqual(fetch.call_count,2)
 def test_legacy_v1_feed_never_skips(self):
  feed={"android":{"apkUrl":"https://github.com/x/y/releases/download/t/a.apk","apkSha256":"c"*64}}
  local={"arm64-v8a":{"apkSha256":"c"*64,"signerSha256":"d"*64}}
  with patch.object(ota,"fetch_previous_apk",return_value=None) as fetch, \
       patch.object(ota,"inspect_apk",return_value={"signerSha256":"f"*64}):
   self.assertEqual(ota.previous_signer(feed,"aapt","apksigner",local),"f"*64)
  self.assertEqual(fetch.call_count,1)
class PublisherToolchainContractTests(unittest.TestCase):
 """The publisher verifies the APK with aapt and apksigner, which are not on a bare runner's PATH."""

 WORKFLOW = ROOT.parent / ".github/workflows/platform-download-publishing.yml"

 def setUp(self):
  self.workflow = self.WORKFLOW.read_text()

 def test_build_tools_are_exposed_before_the_apk_verification(self):
  expose = self.workflow.index("GITHUB_PATH")
  verify = self.workflow.index("Verify APK metadata and signer continuity")
  self.assertLess(expose, verify, "build-tools must be on PATH before verify-ota-publication.py runs")
  self.assertIn("build-tools", self.workflow)

 def test_missing_build_tools_fail_loudly(self):
  segment = self.workflow[self.workflow.index("Put the Android build tools on PATH"):
                         self.workflow.index("Verify APK metadata and signer continuity")]
  self.assertIn("::error::", segment)
  self.assertIn("exit 1", segment)
  for binary in ("aapt", "apksigner"):
   self.assertIn(binary, segment)

 def test_the_verification_step_stays_android_only(self):
  verify = self.workflow.index("Verify APK metadata and signer continuity")
  segment = self.workflow[verify:verify + 500]
  self.assertIn("if: env.PLATFORM == 'android'", segment)
  self.assertIn("tools/verify-ota-publication.py", segment)

 def test_release_tag_uses_shell_source_sha_not_python_literal(self):
  start=self.workflow.index('tag="$(python3') if 'tag="$(python3' in self.workflow else -1
  self.assertEqual(start,-1,"Do not interpolate shell variables inside single-quoted Python code")
  self.assertIn('tag="v${version}-preview-${SOURCE_SHA:0:8}"',self.workflow)
  self.assertIn('version="$(python3 -c',self.workflow)
 def test_signing_secret_step_is_main_only_and_not_for_pull_requests(self):
  android=(ROOT.parent/".github/workflows/android-validation.yml").read_text()
  # Find the "Build owner-signed release APK" step block
  start_marker = "      - name: Build owner-signed release APK"
  start = android.index(start_marker)
  # Find next step after this one
  next_step = android.find("\n      - name: ", start + len(start_marker))
  if next_step == -1:
    step = android[start:]
  else:
    step = android[start:next_step]
  self.assertIn("steps.release-source.outputs.trusted_main == 'true'", step)
  self.assertIn("github.event_name != 'pull_request'", step)
  self.assertIn("secrets.KANTA_ANDROID_SIGNING_KEYSTORE_BASE64", step)
  self.assertIn("secrets.KANTA_ANDROID_SIGNING_PASSWORD", step)
  self.assertIn("RUNNER_TEMP", step)
  build=(ROOT.parent/"apps/android/app/build.gradle").read_text()
  self.assertIn("KANTA_ANDROID_SIGNING_STORE_FILE",build)
  self.assertIn("KANTA_ANDROID_SIGNING_PASSWORD",build)
  self.assertIn("keyAlias 'kanta-release'",build)

class BootstrapSeedContractTests(unittest.TestCase):
 """The release-repo bootstrap is manual-only, evidence-verified and retention-bound."""

 WORKFLOW = ROOT.parent / ".github/workflows/platform-download-publishing.yml"

 def setUp(self):
  self.workflow = self.WORKFLOW.read_text()

 def test_bootstrap_runs_only_on_manual_dispatch(self):
  self.assertIn("workflow_dispatch:", self.workflow)
  start = self.workflow.index("bootstrap-release-seed:")
  segment = self.workflow[start:start + 400]
  self.assertIn("if: github.event_name == 'workflow_dispatch'", segment)

 def test_bootstrap_requires_a_successful_main_packaging_run(self):
  start = self.workflow.index("bootstrap-release-seed:")
  segment = self.workflow[start:]
  self.assertIn('.conclusion=="success"', segment)
  self.assertIn('.head_branch=="main"', segment)
  self.assertIn('.name=="Platform-specific verified download publishing"', segment)
  self.assertIn("KANTA-Android-preview-download", segment)

 def test_bootstrap_verifies_digests_before_upload(self):
  start = self.workflow.index("bootstrap-release-seed:")
  digest = self.workflow.index("digest mismatch", start)
  upload = self.workflow.index("gh release upload", start)
  self.assertLess(digest, upload, "digests must be verified against the run's metadata before any upload")

 def test_bootstrap_is_immutability_and_retention_bound(self):
  start = self.workflow.index("bootstrap-release-seed:")
  segment = self.workflow[start:]
  self.assertIn("bootstrap refused", segment)
  self.assertIn("release delete", segment)
  self.assertIn("KANTA_RELEASE_PACKAGES_TOKEN", segment)

if __name__=="__main__": unittest.main()
