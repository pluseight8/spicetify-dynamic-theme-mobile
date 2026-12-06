#!/usr/bin/env python3
"""Reject desktop-only archives; collect verified Android patch bundles with SHA-256."""
import hashlib
import shutil
import sys
import zipfile
from pathlib import Path


def main():
    source, output = (Path(arg).resolve() for arg in sys.argv[1:])
    bundles = sorted(source.glob("patches-*.mpp"))
    if not bundles:
        raise SystemExit("No Morphe Android bundle was produced")
    output.mkdir(parents=True, exist_ok=True)
    for bundle in bundles:
        with zipfile.ZipFile(bundle) as archive:
            if "classes.dex" not in archive.namelist():
                raise SystemExit(f"{bundle.name}: root classes.dex is missing")
            if not archive.read("classes.dex")[:8].startswith(b"dex\n"):
                raise SystemExit(f"{bundle.name}: invalid DEX header")
        dest = output / bundle.name
        shutil.copy2(bundle, dest)
        digest = hashlib.sha256(dest.read_bytes()).hexdigest()
        dest.with_suffix(dest.suffix + ".sha256").write_text(f"{digest}  {dest.name}\n")
        print(dest)


if __name__ == "__main__":
    main()
