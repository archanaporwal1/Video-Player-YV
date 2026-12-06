#!/usr/bin/env python3
"""
Video Player-YV Keystore Base64 Extractor & CI Signing Injector.

Modes:
  --extract     Read existing debug.keystore.base64 (or a .keystore/.jks file),
                verify certificate fingerprints via keytool, and print/export
                Base64 secrets for GitHub Actions without modifying tracked files.
  --inject-ci   Decode Base64 keystore (from KEYSTORE_BASE64 env or repo
                debug.keystore.base64), create an alias-bridged release JKS
                in temp storage (preserving exact same signing key/cert),
                bump versionCode/versionName from GITHUB_RUN_NUMBER in the
                CI workspace, and export signing env vars to GITHUB_ENV.
"""

from __future__ import annotations

import argparse
import base64
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path


DEFAULT_BASE64_FILE = "debug.keystore.base64"
DEFAULT_DEBUG_KEYSTORE = "debug.keystore"
DEFAULT_DEBUG_ALIAS = "androiddebugkey"
DEFAULT_RELEASE_ALIAS = "upload"
DEFAULT_DEBUG_PASS = "android"
EXPECTED_CERT_SHA256 = "F6:83:1B:63:7B:0D:10:A3:65:2D:7C:FC:A1:C2:72:23:88:B7:6C:6D:31:F3:2B:9E:81:39:40:D7:5E:1B:52:45"
GRADLE_APP_FILE = Path("app/build.gradle.kts")


def run_cmd(cmd: list[str]) -> str:
    proc = subprocess.run(cmd, capture_output=True, text=True)
    if proc.returncode != 0:
        raise RuntimeError(
            f"Command failed ({proc.returncode}): {' '.join(cmd)}\n"
            f"STDOUT: {proc.stdout}\nSTDERR: {proc.stderr}"
        )
    return proc.stdout


def extract_fingerprints(keystore_path: Path, store_pass: str) -> dict[str, str]:
    output = run_cmd([
        "keytool", "-list", "-v",
        "-keystore", str(keystore_path),
        "-storepass", store_pass,
    ])
    info: dict[str, str] = {}
    for key, pattern in {
        "alias": r"Alias name:\s*(.+)",
        "owner": r"Owner:\s*(.+)",
        "sha1": r"SHA1:\s*([0-9A-Fa-f:]+)",
        "sha256": r"SHA256:\s*([0-9A-Fa-f:]+)",
    }.items():
        match = re.search(pattern, output)
        if match:
            info[key] = match.group(1).strip()
    return info


def read_base64_payload(repo_root: Path, explicit_file: str | None = None) -> tuple[str, str]:
    env_b64 = os.environ.get("KEYSTORE_BASE64", "").strip()
    if env_b64:
        return "".join(env_b64.split()), "GitHub Secret (KEYSTORE_BASE64)"

    b64_path = Path(explicit_file) if explicit_file else (repo_root / DEFAULT_BASE64_FILE)
    if not b64_path.exists():
        raise FileNotFoundError(
            f"Neither KEYSTORE_BASE64 env var nor {b64_path} was found."
        )
    content = "".join(b64_path.read_text(encoding="utf-8").split())
    if not content:
        raise ValueError(f"Base64 keystore file {b64_path} is empty.")
    return content, str(b64_path)


def decode_base64_to_file(b64_text: str, target_path: Path) -> None:
    raw_bytes = base64.b64decode(b64_text, validate=True)
    target_path.parent.mkdir(parents=True, exist_ok=True)
    target_path.write_bytes(raw_bytes)


def bump_gradle_version(
    gradle_file: Path,
    run_number: int,
    version_offset: int,
    version_prefix: str,
) -> tuple[int, str]:
    if not gradle_file.exists():
        raise FileNotFoundError(f"Missing Gradle file: {gradle_file}")

    text = gradle_file.read_text(encoding="utf-8")
    new_version_code = version_offset + run_number
    new_version_name = f"{version_prefix}.{run_number}"

    vc_pattern = re.compile(r"(^\s*versionCode\s*=\s*)\d+", re.MULTILINE)
    vn_pattern = re.compile(r'(^\s*versionName\s*=\s*)"[^"]*"', re.MULTILINE)

    if not vc_pattern.search(text) or not vn_pattern.search(text):
        raise RuntimeError(
            f"Could not locate versionCode / versionName inside {gradle_file}"
        )

    updated = vc_pattern.sub(rf"\g<1>{new_version_code}", text, count=1)
    updated = vn_pattern.sub(rf'\g<1>"{new_version_name}"', updated, count=1)
    gradle_file.write_text(updated, encoding="utf-8")
    return new_version_code, new_version_name


def append_github_file(env_var_name: str, values: dict[str, str]) -> None:
    target = os.environ.get(env_var_name)
    if not target:
        return
    with open(target, "a", encoding="utf-8") as fh:
        for k, v in values.items():
            fh.write(f"{k}={v}\n")


def cmd_extract(args: argparse.Namespace) -> int:
    repo_root = Path(args.repo_root).resolve()

    if args.from_keystore:
        ks_path = Path(args.from_keystore).resolve()
        if not ks_path.exists():
            raise FileNotFoundError(f"Keystore not found: {ks_path}")
        b64_text = base64.b64encode(ks_path.read_bytes()).decode("ascii")
        source_label = str(ks_path)
        fingerprints = extract_fingerprints(ks_path, args.store_pass)
    else:
        b64_text, source_label = read_base64_payload(repo_root, args.base64_file)
        with tempfile.TemporaryDirectory() as tmp_dir:
            tmp_ks = Path(tmp_dir) / "verify.keystore"
            decode_base64_to_file(b64_text, tmp_ks)
            fingerprints = extract_fingerprints(tmp_ks, args.store_pass)

    print("=== Video Player-YV Base64 Keystore Extraction ===")
    print(f"Source       : {source_label}")
    print(f"Alias        : {fingerprints.get('alias', 'unknown')}")
    print(f"Owner        : {fingerprints.get('owner', 'unknown')}")
    print(f"SHA-1        : {fingerprints.get('sha1', 'unknown')}")
    print(f"SHA-256      : {fingerprints.get('sha256', 'unknown')}")
    print(f"Base64 Length: {len(b64_text)} chars")

    if args.out_file:
        out_path = Path(args.out_file).resolve()
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(b64_text + "\n", encoding="utf-8")
        print(f"Wrote Base64 : {out_path}")

    if args.print_secret:
        print("\n--- KEYSTORE_BASE64 ---")
        print(b64_text)
        print("--- END KEYSTORE_BASE64 ---")

    return 0


def cmd_inject_ci(args: argparse.Namespace) -> int:
    repo_root = Path(args.repo_root).resolve()
    b64_text, source_label = read_base64_payload(repo_root, args.base64_file)

    # 1. Decode debug.keystore to repo root for debugConfig compatibility
    debug_ks = repo_root / DEFAULT_DEBUG_KEYSTORE
    decode_base64_to_file(b64_text, debug_ks)
    debug_fp = extract_fingerprints(debug_ks, DEFAULT_DEBUG_PASS)

    # 2. Build alias-bridged release keystore in runner temp directory
    #    (keeps app/build.gradle.kts signingConfigs untouched while matching keyAlias="upload")
    temp_root = Path(os.environ.get("RUNNER_TEMP", tempfile.gettempdir()))
    temp_root.mkdir(parents=True, exist_ok=True)
    ci_release_ks = temp_root / "ci-release-upload.jks"
    if ci_release_ks.exists():
        ci_release_ks.unlink()
    shutil.copy2(debug_ks, ci_release_ks)

    run_cmd([
        "keytool", "-changealias",
        "-alias", DEFAULT_DEBUG_ALIAS,
        "-destalias", DEFAULT_RELEASE_ALIAS,
        "-keystore", str(ci_release_ks),
        "-storepass", DEFAULT_DEBUG_PASS,
        "-keypass", DEFAULT_DEBUG_PASS,
    ])
    release_fp = extract_fingerprints(ci_release_ks, DEFAULT_DEBUG_PASS)

    if debug_fp.get("sha256") != release_fp.get("sha256"):
        raise RuntimeError(
            "Certificate SHA-256 mismatch after alias bridge! Aborting."
        )
    if release_fp.get("sha256", "").upper() != EXPECTED_CERT_SHA256:
        raise RuntimeError(
            f"Signing certificate SHA-256 ({release_fp.get('sha256')}) does not match "
            f"canonical project certificate ({EXPECTED_CERT_SHA256}). Refusing to build "
            "to prevent APK signature update conflicts."
        )

    # 3. Increment versionCode & versionName from GitHub run number
    run_number = int(os.environ.get("GITHUB_RUN_NUMBER", str(args.run_number)))
    version_code, version_name = bump_gradle_version(
        gradle_file=repo_root / GRADLE_APP_FILE,
        run_number=run_number,
        version_offset=args.version_offset,
        version_prefix=args.version_prefix,
    )

    env_exports = {
        "KEYSTORE_PATH": str(ci_release_ks),
        "STORE_PASSWORD": DEFAULT_DEBUG_PASS,
        "KEY_PASSWORD": DEFAULT_DEBUG_PASS,
        "APP_VERSION_CODE": str(version_code),
        "APP_VERSION_NAME": version_name,
        "CERT_SHA1": release_fp.get("sha1", ""),
        "CERT_SHA256": release_fp.get("sha256", ""),
    }
    append_github_file("GITHUB_ENV", env_exports)
    append_github_file("GITHUB_OUTPUT", env_exports)

    print("=== Video Player-YV CI Signing & Version Injection ===")
    print(f"Keystore Source : {source_label}")
    print(f"Release Keystore: {ci_release_ks} (alias={DEFAULT_RELEASE_ALIAS})")
    print(f"Cert SHA-256    : {release_fp.get('sha256', '')}")
    print(f"Injected Version: {version_name} (versionCode={version_code})")
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Extract Base64 keystore and inject CI signing + version metadata."
    )
    parser.add_argument(
        "--repo-root",
        default=".",
        help="Path to repository root (default: current directory)",
    )
    parser.add_argument(
        "--base64-file",
        default=None,
        help="Optional explicit path to .base64 keystore file",
    )

    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument(
        "--extract",
        action="store_true",
        help="Extract & verify Base64 keystore and print SHA-1/SHA-256 fingerprints",
    )
    mode.add_argument(
        "--inject-ci",
        action="store_true",
        help="Decode keystore, bridge release alias, bump versionCode, and export GITHUB_ENV",
    )

    # Extract options
    parser.add_argument("--from-keystore", default=None, help="Extract Base64 from a binary .keystore/.jks file")
    parser.add_argument("--store-pass", default=DEFAULT_DEBUG_PASS, help="Keystore password (default: android)")
    parser.add_argument("--out-file", default=None, help="Write extracted Base64 string to a file")
    parser.add_argument("--print-secret", action="store_true", help="Print full Base64 payload to stdout")

    # CI injection options
    parser.add_argument("--run-number", type=int, default=1, help="Fallback run number if GITHUB_RUN_NUMBER unset")
    parser.add_argument("--version-offset", type=int, default=100, help="Base versionCode offset (default: 100)")
    parser.add_argument("--version-prefix", default="1.0", help="versionName major.minor prefix (default: 1.0)")
    return parser


def main() -> int:
    parser = build_parser()
    args = parser.parse_args()
    try:
        if args.extract:
            return cmd_extract(args)
        if args.inject_ci:
            return cmd_inject_ci(args)
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
