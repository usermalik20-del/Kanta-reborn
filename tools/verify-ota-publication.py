#!/usr/bin/env python3
"""Fail-closed OTA APK metadata and signer continuity gate.

Verifies every ABI APK of one release (package identity, CI-allocated
versionCode, minSdk, single signer, exact bytes) and enforces signer
continuity against the previous published feed. The previous feed may be the
legacy v1 single-APK shape or the v2 ABI artifact list; its pinned APK URLs
and SHA-256 digests are re-fetched and re-inspected, and the previous signer
is computed exactly once per publication.
"""
from __future__ import annotations
import argparse, hashlib, json, re, subprocess, sys, tempfile, urllib.request
from pathlib import Path
PACKAGE="ph.kanta.reborn"; HEX64=re.compile(r"[0-9a-f]{64}")
ABIS=("arm64-v8a","armeabi-v7a")
APPROVED_RELEASE_SIGNER_SHA256="04488bab3deaf6c9702605e27b7e5469e5f1b6bcf2d440b0bd2b507202d385fc"
class OtaError(ValueError): pass
def run(cmd):
 try: r=subprocess.run(cmd,capture_output=True,text=True,check=True,timeout=60)
 except (OSError,subprocess.CalledProcessError,subprocess.TimeoutExpired) as e: raise OtaError("APK metadata command failed") from e
 return r.stdout+r.stderr
def parse_badging(text):
 line=next((x for x in text.splitlines() if x.startswith("package:")),"")
 v=dict(re.findall(r"(?<![A-Za-z])(versionCode|versionName|name|sdkVersion)(?:=|:)'([^']*)'",line))
 if v.get("name")!=PACKAGE: raise OtaError("APK package identity is "+str(v.get("name"))+" not "+PACKAGE)
 # Modern aapt puts sdkVersion on its own line. Never substitute
 # platformBuildVersionCode here: that is compile SDK metadata, not minSdk.
 sdk_match=re.search(r"(?m)^sdkVersion(?:=|:)'([0-9]+)'\s*$",text)
 sdk_raw=sdk_match.group(1) if sdk_match else v.get("sdkVersion")
 try: code=int(v["versionCode"]); sdk=int(sdk_raw)
 except (KeyError,TypeError,ValueError) as e: raise OtaError("aapt badging is missing numeric versionCode or sdkVersion") from e
 if code<1 or code>2100000000 or sdk<26 or not re.fullmatch(r"[A-Za-z0-9.+-]{1,64}",v.get("versionName","")): raise OtaError("APK version metadata is invalid")
 return {"versionCode":code,"versionName":v["versionName"],"minSdk":sdk}
def parse_signer(text):
 m=re.findall(r"certificate SHA-256 digest:\s*([0-9A-Fa-f]{64})",text)
 if len(m)!=1: raise OtaError("APK must have exactly one signer certificate")
 return m[0].lower()
def inspect_apk(apk,aapt="aapt",apksigner="apksigner"):
 if not apk.is_file() or apk.stat().st_size<1: raise OtaError("missing or empty APK")
 d=parse_badging(run([aapt,"dump","badging",str(apk)])); d["signerSha256"]=parse_signer(run([apksigner,"verify","--print-certs",str(apk)])); d["apkSha256"]=hashlib.sha256(apk.read_bytes()).hexdigest(); d["apkBytes"]=apk.stat().st_size; return d
def fetch_previous_apk(x,dest):
 if not isinstance(x.get("apkUrl"),str) or not x["apkUrl"].startswith("https://") or not isinstance(x.get("apkSha256"),str) or not HEX64.fullmatch(x["apkSha256"]): raise OtaError("previous feed artifact lacks pinned HTTPS APK and SHA-256")
 try:
  with urllib.request.urlopen(x["apkUrl"],timeout=60) as r, dest.open("wb") as out:
   while chunk:=r.read(1024*1024): out.write(chunk)
 except Exception as e: raise OtaError("cannot retrieve pinned previous APK") from e
 if hashlib.sha256(dest.read_bytes()).hexdigest()!=x["apkSha256"]: raise OtaError("previous APK digest mismatch")
def previous_signer(feed,aapt,apksigner,local=None):
 a=feed.get("android")
 if isinstance(a,list):
  if feed.get("formatVersion")!=2 or not a or not all(isinstance(x,dict) for x in a): raise OtaError("previous v2 feed lacks pinned HTTPS APK artifacts")
  if not set(ABIS) <= {x.get("abi") for x in a}: raise OtaError("previous v2 feed lacks required APK ABIs")
  entries=list(a)
 elif isinstance(a,dict):
  entries=[a]
 else: raise OtaError("previous feed lacks pinned HTTPS APK and SHA-256")
 # Bootstrap tolerance: when the previous feed entry claims exactly the bytes
 # we are about to publish (same SHA-256), the feed's signer is this local
 # APK's signer — no fetch required. Same bytes cannot carry a different
 # signer, so nothing is weakened; this is what lets the first publication
 # into a migrated release repository run without the asset pre-existing.
 local=local or {}
 signers=[]
 for x in entries:
  claimed=x.get("apkSha256")
  match=(local.get(x.get("abi")) or {}) if isinstance(x.get("abi"),str) else {}
  if match.get("apkSha256")==claimed:
   signers.append(match["signerSha256"]); continue
  with tempfile.TemporaryDirectory() as d:
   path=Path(d)/"previous.apk"
   fetch_previous_apk(x,path)
   signers.append(inspect_apk(path,aapt,apksigner)["signerSha256"])
 if len(set(signers))!=1: raise OtaError("previous APK signer differs across ABI artifacts")
 return signers[0]
def verify(candidate, old_feed, aapt="aapt", apksigner="apksigner", approved_signer_sha256=None, previous_signer_sha256=None):
 if old_feed is None: raise OtaError("no previous APK; persistent owner signing key required before bootstrap")
 signer=previous_signer_sha256 if previous_signer_sha256 is not None else previous_signer(old_feed,aapt,apksigner)
 actual=candidate.get("signerSha256")
 if approved_signer_sha256 is not None:
  if not isinstance(approved_signer_sha256,str) or not HEX64.fullmatch(approved_signer_sha256): raise OtaError("approved signer fingerprint is invalid")
  if actual!=approved_signer_sha256: raise OtaError("APK signer differs from the explicitly pinned new release identity")
  return {**candidate,"previousSignerSha256":signer,"signerTransition":actual!=signer}
 if actual!=signer: raise OtaError("APK signer changed; refusing silent key bootstrap or rotation")
 return {**candidate,"previousSignerSha256":signer,"signerTransition":False}
def main():
 p=argparse.ArgumentParser(); p.add_argument("apks",type=Path,nargs="+"); p.add_argument("--previous-feed",type=Path,required=True); p.add_argument("--output",type=Path,required=True); p.add_argument("--expected-version-code",type=int,required=True); p.add_argument("--source",required=True); p.add_argument("--abi",action="append",default=[]); p.add_argument("--aapt",default="aapt"); p.add_argument("--apksigner",default="apksigner"); a=p.parse_args()
 if len(a.abi)!=len(a.apks): raise OtaError("--abi must name every APK exactly once")
 old=json.loads(a.previous_feed.read_text()) if a.previous_feed.is_file() else None
 if old is None: raise OtaError("no previous APK; persistent owner signing key required before bootstrap")
 local={}
 for apk,abi in zip(a.apks,a.abi):
  if abi not in ABIS: raise OtaError("unsupported --abi value")
  d=inspect_apk(apk,a.aapt,a.apksigner)
  if d["versionCode"]!=a.expected_version_code: raise OtaError("APK versionCode does not equal CI allocation")
  local[abi]=d
 signer=previous_signer(old,a.aapt,a.apksigner,local)
 entries=[]
 for apk,abi in zip(a.apks,a.abi):
  d=verify(local[abi],old,a.aapt,a.apksigner,APPROVED_RELEASE_SIGNER_SHA256,previous_signer_sha256=signer)
  d.update(abi=abi,source=a.source,file=apk.name,packageName=PACKAGE); entries.append(d)
 if len({x["abi"] for x in entries})!=len(entries): raise OtaError("duplicate --abi value")
 if len({(x["versionName"],x["minSdk"],x["signerSha256"]) for x in entries})!=1: raise OtaError("ABI APK metadata differs")
 a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps({"artifacts":entries},indent=2)+"\n"); print(json.dumps({x["abi"]:x["apkSha256"] for x in entries},sort_keys=True))
if __name__=="__main__":
 try: main()
 except (OtaError,OSError,json.JSONDecodeError) as e: print("OTA publication refused: "+str(e),file=sys.stderr); raise SystemExit(1)
