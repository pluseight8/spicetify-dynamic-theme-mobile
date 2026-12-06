# Android acceptance matrix

The source and host-side tests do not establish that Spotify's APK uses the same view paths, or
that Skia accepts the shader on a specific GPU. Do not mark the port stable until this matrix is run.

| Area | Procedure | Required result |
| --- | --- | --- |
| Bundle | Run mobile/build.sh and upstream verify-artifact.py --theme | Tests and lint pass; signed patched APK matches selected bundle and stock resources |
| Device | Run mobile/device-check.sh with a connected test device | Supported Android/API, ARM64 and exact Spotify version |
| Appearance | Select each of the four presets, then return to Spotify preset | Correct light/dark roles; static modes have no motion; disabling restores stock |
| Playback | Switch between colorful, monochrome and red covers; skip rapidly | Newest track wins, no frozen/stale covers, stable fallback |
| Kawarp | Compare 0 s, 12 s and transitions against the pinned desktop renderer on matching artwork | Same warping, tint, vignette and two-second cosine easing; no visible banding or clipping |
| Compose | Keep Home, Search, Library and Now Playing open while track changes | Recomposition occurs; inspect DefaultDynamic diagnostic for observable revision binding |
| Native views | Scroll lists, recycle rows, navigate away and switch modes | Correct contrast, no recolor on album artwork, stateful buttons remain functional |
| Lyrics | Open native lyrics, play/pause, seek, scroll and switch tracks | Active/inactive lines readable; native lyric timing intact; no stale color |
| Light theme | Check player, menus, sheets, navigation, dialogs and settings | No white-on-white text or black-on-black icons |
| Performance | Profile animation on Android 13+ and fallback on Android 11–12 | Stable scrolling; bounded texture memory; no frame tasks after pause |
| Lifecycle | Rotate, background, reopen, enable battery saver and reduced motion | No leaks, stale artwork, crashes or animation in background |
| Audio | Test playback, seeking and external-device controls | No impact on playback or account entitlements |

A missing Compose state binding is an explicit test failure for live recomposition parity, even
if the old Encore hooks update newly opened screens. If lyrics are rendered by obfuscated Compose
rather than identifiable native views, inspect that exact APK and extend its checked role map.
No guessed fingerprints, root access, account credentials or Spotify binaries are required in this
repository. Device diagnostics and screenshots should remain local and redact personal information.
