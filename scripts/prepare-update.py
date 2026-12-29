"""Build update.json from the two signed APKs without touching the signing key."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

parser = argparse.ArgumentParser()
parser.add_argument("apk", type=Path)
parser.add_argument("--previous", type=Path, required=True)
parser.add_argument("--tag", required=True)
parser.add_argument("--notes", type=Path, required=True)
args = parser.parse_args()

tools = Path(os.environ["ANDROID_HOME"]) / "build-tools"
sdk = max(
    (path for path in tools.iterdir() if re.fullmatch(r"\d+\.\d+\.\d+", path.name)),
    key=lambda path: tuple(map(int, path.name.split("."))),
)


def inspect(apk):
    certs = subprocess.check_output([sdk / "apksigner", "verify", "--print-certs", apk], text=True)
    signers = set(re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)", certs, re.M))
    badging = subprocess.check_output([sdk / "aapt", "dump", "badging", apk], text=True)
    info = dict(re.findall(r"(\w+)='([^']*)'", badging.splitlines()[0]))
    if not signers or info["name"] != "com.popcorn.live":
        raise SystemExit("Expected a signed Popcorn APK")
    return int(info["versionCode"]), info["versionName"], signers


code, version, certificates = inspect(args.apk)
previous_code, _, previous_certificates = inspect(args.previous)
if code <= previous_code or certificates != previous_certificates:
    raise SystemExit("Use a higher versionCode and the same signing certificate")
if not re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_.-]*", args.tag):
    raise SystemExit("Invalid tag")
if not re.fullmatch(r"[A-Za-z0-9_.-]+\.apk", args.apk.name):
    raise SystemExit("Invalid APK name")
notes = args.notes.read_text(encoding="utf-8").strip()
if not notes or not version or not 0 < args.apk.stat().st_size <= 256 * 1024 * 1024:
    raise SystemExit("Missing release notes, version or unsupported size")

manifest = json.dumps({
    "versionCode": code,
    "versionName": version,
    "apkUrl": f"https://github.com/fbaudry/popcorn/releases/download/{args.tag}/{args.apk.name}",
    "sizeBytes": args.apk.stat().st_size,
    "sha256": hashlib.sha256(args.apk.read_bytes()).hexdigest(),
    "notes": notes,
}, ensure_ascii=False, indent=2) + "\n"
if len(manifest.encode()) > 64 * 1024:
    raise SystemExit("Release notes too long")
args.apk.with_name("update.json").write_text(manifest, encoding="utf-8")
