# DefaultDynamic Mobile — experimental native port

This module overlays DefaultDynamic onto a pinned revision of
[Spicetify Android / Morphe patches](https://github.com/spicetify/morphe-patches).
It is not a desktop CSS theme, an APK, or a separately loadable Marketplace extension.

## Optional companion

See [STUDIO.md](STUDIO.md) for the independent native Lyrics, Ambience and Visualizer screen, sources and limitations.

## Target and implementation

- Spotify 9.2.4.2644 ARM64; Android 11+.
- Dark/light and animated/static presets in Spicetify Appearance.
- Foreground Spotify MediaBrowser observer and bounded cover decoding with stale-request cancellation.
- Local swatch quantization, HSL palette rules and contrast correction.
- Actual Kawarp domain-warp and output shader math ported from the pinned MIT source
  [better-lyrics/kawarp](https://github.com/better-lyrics/kawarp/tree/f4a4b29464d2d045d73748fe3c94aa7e311bc09d).
  Includes 128x128 tint, eight Kawase blur passes, two-second cosine crossfades, vignette,
  saturation and dithering. AGSL on Android 13+; bounded asynchronous CPU renderer on older devices.
  GPU/CPU frame caps are 30/10 FPS, respectively. Static modes and reduced motion stop the loop.
  Pixel-level equivalence is not yet verified (Android color-space, texture quantization and
  layer crossfade differ from the desktop WebGL pipeline).
- Existing Encore palette/resource updates plus an optional Compose snapshot revision binding
  discovered from retained DEX signatures. Ambiguity disables live invalidation instead of guessing
  obfuscated names. No activity recreation or forced process restart for track changes.
- Native View recoloring on palette changes and layout, including identifiable lyrics subtrees,
  preservation of stateful controls and dark artwork, restoration on detach.
- Targeted light-mode fixes for Spicetify settings, sheets, Marketplace and system-bar contrast.
- No changes to playback entitlements, authentication, subscription logic or network permissions.

## Validation status

Standalone JDK 21 smoke tests passed against exact Git source blobs:
20,000 seeded dark/light palette cases, plus Kawarp tint, eight-pass blur, deterministic animated
frames, alpha and invalid dimensions. Integration anchors have been checked against the pinned
upstream source. Android Gradle/JUnit/Robolectric tests, AGSL compilation on a device, APK patching
and live Compose/lyrics coverage still require actual Android build and device validation.
The native lyrics adapter intentionally does not modify lyric data/timing; fully custom Compose
lyrics, all hardcoded colors, the desktop album/release-year row and exact visual parity remain
unverified or incomplete. Do not publish this as a stable release before [QA](QA.md).

## Build from Linux

Install JDK 21, Android SDK, Git, Python 3 and GitHub CLI. Set JAVA_HOME and ANDROID_HOME,
and authenticate for Morphe's GitHub Packages as described in upstream CONTRIBUTING.md.
From the theme repository root:

```sh
gh auth refresh -h github.com -s read:packages
GITHUB_ACTOR="$(gh api user --jq .login)" GITHUB_TOKEN="$(gh auth token)" bash mobile/build.sh
```

The script creates an isolated checkout of the exact upstream commit, validates integration
anchors, copies Java sources/tests and license notices, runs tests/lint/build and rejects MPP
archives without a DEX at the root. Successful bundles and SHA-256 checksums go into
.mobile-build/dist (override with OUTPUT_DIR). Never commit tokens.

For a dry source integration check:

```sh
python3 mobile/prepare.py /path/to/clean/upstream --check
```

Use a successfully built and verified bundle with Morphe, select Theme colors and supply your own
compatible Spotify APK/APKM. Select a DefaultDynamic preset in Spicetify → Appearance; follow the
initial restart prompt until initial application is device-tested. Select Spotify to disable it.

For a connected test device:

```sh
bash mobile/device-check.sh
```

This checks version, ABI and Android version without changing the device. Follow [QA.md](QA.md) and
upstream verify-artifact.py for signed APK verification.

## Attribution and licensing

Original theme: [JulienMaille/spicetify-dynamic-theme](https://github.com/JulienMaille/spicetify-dynamic-theme),
MIT, Copyright (c) 2021 Julien; the original LICENSE stays intact.
Kawarp: [better-lyrics/kawarp](https://github.com/better-lyrics/kawarp),
MIT, Copyright (c) 2026 Better Lyrics; see [KAWARP-MIT-LICENSE](licenses/KAWARP-MIT-LICENSE).
Both notices are copied into the prepared Morphe source tree. The prepared Morphe source/build is
subject to GPL-3.0 and upstream NOTICE and third-party terms; preserve those notices and provide
corresponding source when distributing a modified bundle. No remote JavaScript is loaded.
