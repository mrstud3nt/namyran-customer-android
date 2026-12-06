#!/usr/bin/env python3
"""Check an APK against a trusted, previously distributed single-signer APK.

This conservatively permits only the same package and current certificate
with a strictly higher versionCode. Signing-key rotation, split packages,
Play signing, and installed-device acceptance need separate verification.
This check never signs, installs or publishes either input.
"""
import argparse
from pathlib import Path
import re
import subprocess
import sys


def run(tool, *args):
    result = subprocess.run([str(tool), *map(str, args)], check=False,
                            capture_output=True, text=True, timeout=60)
    if result.returncode:
        raise ValueError(f"{Path(tool).name} could not verify APK (exit {result.returncode})")
    return result.stdout


def metadata(sdk, apk):
    badging = run(sdk / "aapt2", "dump", "badging", apk)
    lines = [line for line in badging.splitlines() if line.startswith("package: ")]
    if len(lines) != 1:
        raise ValueError("could not identify exactly one package")
    fields = dict(re.findall(r"([a-zA-Z]+)='([^']*)'", lines[0]))
    package, version = fields.get("name", ""), fields.get("versionCode", "")
    if "split" in fields or "versionCodeMajor" in fields:
        raise ValueError("split APKs and extended version codes require separate validation")
    if not package or not re.fullmatch(r"[1-9][0-9]{0,9}", version):
        raise ValueError("invalid package name or version code")
    report = run(sdk / "apksigner", "verify", "--print-certs", apk)
    certs = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-f]{64})$",
                       report, re.MULTILINE | re.IGNORECASE)
    if len(certs) != 1:
        raise ValueError("expected exactly one verified signer certificate")
    return package, int(version), certs[0].lower()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--package", required=True, help="expected Android application ID")
    parser.add_argument("baseline", type=Path, help="trusted previously distributed APK")
    parser.add_argument("candidate", type=Path, help="new APK to verify")
    args = parser.parse_args()
    try:
        base = metadata(args.build_tools.resolve(), args.baseline.resolve())
        new = metadata(args.build_tools.resolve(), args.candidate.resolve())
        if base[0] != args.package or new[0] != args.package:
            raise ValueError("APK package does not match the expected application ID")
        if base[2] != new[2]:
            raise ValueError("signer certificate is different from the trusted baseline")
        if new[1] <= base[1]:
            raise ValueError("candidate versionCode must be greater than the baseline")
    except (ValueError, OSError, subprocess.SubprocessError) as err:
        print(f"BLOCKED: {err}", file=sys.stderr)
        return 1
    print(f"PASS: {args.package} versionCode {base[1]} -> {new[1]}, same verified certificate")
    return 0


if __name__ == "__main__":
    sys.exit(main())
