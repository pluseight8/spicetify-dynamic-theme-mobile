# Now Playing Studio (experimental)

An independent native companion inside the DefaultDynamic Mobile Morphe bundle.
Open Spotify → Spicetify → Appearance → Now Playing Studio. Install both **Theme colors**
and **Spicetify extensions** so the existing PlayerBridge can identify the current track.

## Modes

- **Lyrics:** virtualized scrolling list, line highlighting, progressive per-word highlighting
  when genuine absolute TTML span timings exist, optional auto-follow, tap-to-seek when the
  media session advertises seeking. Paste TTML, LRC or plain text and save locally per track.
  Remove imports via the same dialog. Spotify line/unsynced lyrics can be requested through
  the existing Spotify transport. No lyric timing is fabricated.
- **Ambience:** actual current cover art with two blurred, saturated/contrast-enhanced layers
  and a fading radial mask, with a glow switch. Cover art is decoded through the existing
  bounded Spotify-CDN allowlist.
- **Visualizer:** analysis-driven ring/particles and 12 pitch-class bars, synchronized to
  the Android MediaSession playback position and segment loudness curve. Uses the same
  Spotify audio-analysis route as the desktop visualizer. This is not a microphone FFT,
  nor an exact port of its WebGL particle engine. Missing analysis displays a message,
  not a fabricated spectrum.
- Common play/pause, previous/next and seek use the existing MediaSession capabilities only.

Manual data requests are the default. Auto-load is opt-in and requests at most once per
track/tab visit while the companion is active. No microphone permission, external service,
Spotify token export, ad/entitlement changes or hidden network calls are added. Spotify can
refuse lyrics or audio-analysis requests; no access restriction or rate limit is bypassed.
Local lyric imports are not uploaded and take priority in auto mode.

## Scope and compatibility

The screen is separate from the stock Now Playing and Lyrics screens, not an injection into
their obfuscated Compose layout. This preserves existing native playback and the successful
DefaultDynamic build. A full desktop parity port still needs verified APK-specific hooks,
including custom lyrics rendering, secondary vocals, romanization, popup/fullscreen layouts,
and exact NCS/Spectrum/rhythm-string rendering. TTML supports absolute p/span begin/end,
not all TTML profiles. No third-party lyrics are bundled.

## Sources and licenses

Independent native implementations inspired by:

- [Spicy Lyrics](https://github.com/Spikerko/spicy-lyrics/tree/710ce3fdce6954acb14423b613cbd900e567ecf8) (AGPL-3.0).
  Its hosted services are not licensed by the code license; the official extension terms restrict
  backend access to official builds or authorized clients. Studio does not call those services.
- [npvAmbience](https://github.com/ohitstom/spicetify-extensions/tree/bfbaf623708b3c2274a95bdcc74e169b07397346/npvAmbience)
  (GPL-3.0), visual inspiration for the two glow layers.
- [Spicetify Visualizer](https://github.com/Konsl/spicetify-visualizer/tree/5f2c41a55506fb54768467ca28269f8c8d999796)
  (MIT), source of the audio-analysis route and visual inspiration.
- [Spicetify CLI lyrics-plus](https://github.com/spicetify/cli/blob/main/CustomApps/lyrics-plus/Providers.js),
  source of the Spotify lyrics route.

No original JavaScript, CSS, proprietary lyrics, tokens or third-party server code is copied.
No affiliation with these projects is claimed. Preserve the existing project's licenses.

## Testing

The source integration is pinned to Spotify 9.2.4.2644 ARM64, Android 11+. Added tests cover
LRC/TTML parsing, external entity rejection, real lyric timestamps, Spotify JSON and
audio-analysis interpolation, malformed data and track ID validation.
A green GitHub Actions build checks compilation, unit tests, Lint and MPP DEX; it does not
prove that the mobile transport supports these data routes or that every screen works on-device.

Device acceptance: open/close Studio, switch tracks during a fetch, seek backwards and forwards,
test pause/resume, rotate/background the app, import local timed lyrics, enable/disable glow,
load actual track analysis and confirm it follows seek, verify missing lyrics and unsupported
analysis show clear errors. Use a test device and keep the last successful base MPP available.
