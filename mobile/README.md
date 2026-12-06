# DefaultDynamic Mobile — experimental native port

This module overlays the original DefaultDynamic visual behavior onto a pinned revision of
[Spicetify Android / Morphe patches](https://github.com/spicetify/morphe-patches).
It is not a desktop CSS theme, an APK, or a separately loadable Marketplace extension.

## Target and status

- Spotify 9.2.4.2644 ARM64, matching the pinned upstream.
- Android 11+; Android 13+ uses an AGSL warp on a hardware-accelerated Canvas.
- Four built-in Appearance presets: dark, light, and static variants of each.
- Observes the existing Spotify MediaBrowser session only while the UI is resumed.
- Decodes embedded cover art first, with bounded HTTPS fallback to Spotify artwork hosts.
- Local swatch quantization, HSL color rules and readability adjustments.
- Blurred album artwork, native animated warp and crossfade; 30 FPS cap, reduced motion
  and battery saver respected. The shader approximates Kawarp; it is not its exact implementation.
- Resource overlay and Encore palette updates on new artwork without saving each track as a preference.
  Existing cached Compose or View colors may not update until navigation or restart.
- Light mode is experimental: hardcoded white text and other stock colors need further APK-specific hooks.
- Album release-year row, full lyrics/player/modal parity, exact desktop Kawarp shader and global live
  Compose recomposition are not yet implemented.
- No changes to playback entitlements, authentication, subscription logic, or network permissions.

**Source prototype only.** A standalone javac smoke harness passed basic assertions and 20,000
seeded dark/light palette cases using the exact Git blobs of DynamicPalette and upstream ArgbColors.
No Android Gradle build, patched APK or device run has been verified here.
Do not publish this as a working release until the build and device checks pass.

## Build from Linux

Install JDK 21, the Android SDK, Git, Python 3 and GitHub CLI. Authenticate for
Morphe's GitHub Packages as described in upstream CONTRIBUTING.md.
From the theme repository root:

```sh
gh auth refresh -h github.com -s read:packages
GITHUB_ACTOR="$(gh api user --jq .login)" GITHUB_TOKEN="$(gh auth token)" bash mobile/build.sh
```

Set JAVA_HOME and ANDROID_HOME before running. The script creates an isolated checkout of
the exact upstream commit in .mobile-build, validates each integration anchor, adds the
Java sources and tests, then invokes upstream's Gradle test/build tasks. Never commit tokens.
The checkout and MPP stay on your machine. Use the resulting patch bundle in Morphe,
select Theme colors and the necessary settings dependencies, and supply your own compatible
Spotify APK/APKM. Do not select unrelated patches merely to use this theme.

To inspect the overlay without building, clone the upstream repository at the revision
in upstream.json, then run:

```sh
python3 mobile/prepare.py /path/to/clean/upstream --check
python3 mobile/prepare.py /path/to/clean/upstream
```

After installing a successfully built patched app, open Spicetify → Appearance and select a
DefaultDynamic preset. Restart once as prompted by upstream. Use Spotify (stock) to disable it.

## Acceptance checks before release

1. Build the bundle and run upstream tests plus DynamicPaletteTest and DynamicArtworkTest.
2. Run upstream's verify-artifact.py --theme against the stock and patched APKs.
3. On Android 11/12 and Android 13+, verify that the media session exposes cover metadata,
   a cover change updates the background, and late responses cannot overwrite a newer track.
4. Test no art, local files, podcasts, rapid skips, offline playback, rotation, multiwindow,
   sleep/wake, light mode, stock themes and disabling/re-enabling the port.
5. Inspect Home, Search, Library, Now Playing, Lyrics, dialogs and settings for unreadable or
   unchanged colors. Add exact-version fingerprints where necessary; never guess obfuscated classes.
6. Profile rendering, memory, battery and resource reloads. Confirm that animations stop when
   paused, static mode is selected, or battery saver / reduced motion is enabled.

## Attribution and licensing

Original theme: [JulienMaille/spicetify-dynamic-theme](https://github.com/JulienMaille/spicetify-dynamic-theme),
MIT, Copyright (c) 2021 Julien. The original LICENSE stays intact and is copied into the prepared tree.
The prepared Morphe source/build is subject to upstream GPL-3.0 and its NOTICE and third-party terms;
preserve those notices and provide corresponding source when distributing a modified bundle.
The native warp is an independent approximation; no remote JavaScript or Kawarp source is bundled.
