# Vicro IPTV Android (mobile first)

This is the first Android packaging milestone for the existing mobile web interface.

## Current scope
- Native Android application shell using WebViewAssetLoader (no remote page dependency for the UI).
- Existing Vicro web interface bundled at `app/src/main/assets/index.html`.
- AndroidX Media3 ExoPlayer, HLS and UI dependencies are declared for the upcoming native playback bridge.
- Debug APK build is automated by `.github/workflows/android-build.yml` on the `redesign-mobile` branch.

## Build locally
Requires JDK 17 and Gradle 8.9 or newer:

```sh
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Important limitations of this milestone
- The WebView playback path remains the current HTML/HLS.js implementation.
- Media3 is included as a dependency but is not yet connected to JavaScript playback controls.
- IPTV server compatibility, real streams, quality/audio/subtitle switching, performance and long-session behavior still require device testing.
- Do not commit provider credentials, M3U URLs, API tokens, signing keys or keystores.
- HTTP IPTV endpoints are allowed by Android network policy for compatibility; prefer HTTPS providers and user-owned HTTPS bridges wherever possible.
