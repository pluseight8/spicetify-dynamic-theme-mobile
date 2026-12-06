#!/usr/bin/env python3
"""Overlay the Android theme onto exactly the reviewed Morphe source revision."""
import argparse
import json
import shutil
import subprocess
from pathlib import Path

HERE = Path(__file__).resolve().parent
MODULE = Path("extensions/extension")


def git(path, *args):
    return subprocess.check_output(["git", "-C", str(path), *args], text=True).strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("checkout", type=Path, help="Clean checkout of pinned morphe-patches")
    parser.add_argument("--check", action="store_true", help="Validate without writing files")
    args = parser.parse_args()
    checkout = args.checkout.resolve()
    upstream = json.loads((HERE / "upstream.json").read_text())
    if git(checkout, "rev-parse", "HEAD") != upstream["revision"]:
        raise SystemExit("Wrong upstream revision; use mobile/upstream.json.")
    if git(checkout, "status", "--porcelain"):
        raise SystemExit("Checkout must be clean; use a fresh disposable checkout.")
    changes = {}
    for rel, replacements in json.loads((HERE / "integration.json").read_text()).items():
        target = checkout / rel
        source = target.read_text(encoding="utf-8")
        for before, after in replacements:
            if source.count(before) != 1:
                raise SystemExit(f"Upstream hook changed in {rel}: {before[:80]}")
            source = source.replace(before, after, 1)
        changes[target] = source
    copies = []
    for source in (HERE / "src").rglob("*.java"):
        target = checkout / MODULE / "src" / source.relative_to(HERE / "src")
        if target.exists():
            raise SystemExit(f"Refusing to overwrite {target}")
        copies.append((source, target))
    notices = [(HERE.parent / "LICENSE", checkout / "DEFAULTDYNAMIC-MIT-LICENSE")]
    notices += [(source, checkout / source.name) for source in (HERE / "licenses").glob("*-LICENSE")]
    for source, notice in notices:
        if notice.exists():
            raise SystemExit(f"Refusing to overwrite {notice}")
    print(f"Validated {len(changes)} upstream integrations and {len(copies)} new Java files.")
    if args.check:
        return
    for target, source in changes.items():
        target.write_text(source, encoding="utf-8")
    for source, target in copies:
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(source, target)
    for source, notice in notices:
        shutil.copy2(source, notice)
    print("Android port prepared. Preserve upstream GPL-3.0, NOTICE and third-party notices when distributing.")


if __name__ == "__main__":
    main()
