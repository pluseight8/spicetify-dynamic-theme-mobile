#!/usr/bin/env bash
# Read-only preflight for a user-supplied device. Does not install, patch, uninstall or upload anything.
set -euo pipefail
ADB=(adb)
if [[ -n "${ANDROID_SERIAL:-}" ]]; then ADB+=(-s "$ANDROID_SERIAL"); fi
"${ADB[@]}" get-state >/dev/null
sdk="$("${ADB[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
abis="$("${ADB[@]}" shell getprop ro.product.cpu.abilist | tr -d '\r')"
version="$("${ADB[@]}" shell dumpsys package com.spotify.music | tr -d '\r' | awk '/versionName=/{print $1; exit}' || true)"
[[ "$sdk" =~ ^[0-9]+$ && "$sdk" -ge 30 ]] || { echo "Android 11+ required"; exit 1; }
[[ ",$abis," == *",arm64-v8a,"* ]] || { echo "ARM64 required"; exit 1; }
[[ "$version" == "versionName=9.2.4.2644" ]] || { echo "Expected Spotify 9.2.4.2644, found ${version:-not installed}"; exit 1; }
echo "PASS: Android API $sdk, ARM64, Spotify 9.2.4.2644"
echo "Open Spotify > Spicetify > Appearance, select DefaultDynamic and follow the QA matrix."
echo "To view only this port's runtime diagnostics locally:"
echo '  adb logcat -s DefaultDynamic:D Spicetify:W'
