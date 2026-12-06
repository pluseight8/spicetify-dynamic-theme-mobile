#!/usr/bin/env bash
set -euo pipefail

HERE="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(dirname -- "$HERE")"
: "${JAVA_HOME:?Set JAVA_HOME to JDK 21}"
: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK}"
: "${GITHUB_ACTOR:?Set GITHUB_ACTOR for upstream GitHub Packages}"
: "${GITHUB_TOKEN:?Set a read:packages token for this build only}"
command -v git >/dev/null
command -v python3 >/dev/null
mkdir -p "$ROOT/.mobile-build"
WORK="$(mktemp -d "$ROOT/.mobile-build/upstream.XXXXXXXX")"
PIN="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["revision"])' "$HERE/upstream.json")"
git -C "$WORK" init -q
git -C "$WORK" remote add upstream https://github.com/spicetify/morphe-patches.git
git -C "$WORK" fetch --depth=1 upstream "$PIN"
git -C "$WORK" checkout --detach FETCH_HEAD
python3 "$HERE/prepare.py" "$WORK"
(
    cd "$WORK"
    ./gradlew --init-script "$HERE/test-logging.gradle" :extensions:extension:testDebugUnitTest :extensions:extension:lintDebug :patches:test buildAndroid --no-daemon
)
echo "Validating and collecting Morphe Android bundles"
python3 "$HERE/collect-bundles.py" "$WORK/patches/build/libs" "${OUTPUT_DIR:-$ROOT/.mobile-build/dist}"
