# Allervue for Android

**Allervue** is an independent Android client for [Jellyfin](https://jellyfin.org/), developed by **Alleria Labs**. It brings your personal media library to Android phones, tablets, and Android TV, with a redesigned browsing experience and an adaptive video player.

> Allervue connects to your Jellyfin server. It does not host, supply, or include media.

**Current release:** v3.1.1 (release candidate; signed production package pending)

## What's new in v3.1.1

Version 3.1.1 improves Android TV remote navigation focus handling.

- **TV navigation focus fix** — navigation destinations are explicit D-pad focus targets, with the navigation rail and content pane grouped for more predictable remote traversal.
- **Version update** — Android application versionCode 40 / versionName 3.1.1.

Android TV physical remote acceptance and signed production release verification remain pending.

## What's new in v3.1.0

Version 3.1.0 builds on the redesigned v3.0.1 experience with Android TV improvements, player simplification, and parental controls.

- **Android TV experience** — dedicated cinematic TV home, resume-first shelves, remote navigation, and improved TV device detection.
- **Parental controls** — PIN-protected controls, Kids profile, age-rating limits, and Movies/Series/Anime category restrictions across Allervue browsing and playback surfaces.
- **Simplified playback** — AndroidX Media3 / ExoPlayer as the current playback engine; experimental LibVLC and libmpv engines removed.
- **Personalized discovery** — recommendations informed by watch history and favorites.
- **Adaptive interfaces** — layouts for phones and tablets, plus Android TV navigation and remote-focus support.
- **Regression coverage** — JVM tests for parental policy and adaptive device classification.

Android TV physical remote acceptance and signed production release verification remain pending.

## Playback

Allervue manages playback automatically; the player does not expose a manual engine switch.

1. Allervue uses AndroidX Media3 / ExoPlayer for playback.
2. When supported by the server and selected media, playback can use the server's direct-play or transcoding path.
3. Experimental LibVLC and libmpv engines are not part of the current player build.

Actual direct-play, transcoding, codec, HDR, audio, and subtitle support depends on the media, server configuration, and Android device.

### Player interactions

The player supports playback controls and gestures, including:

- Tap to show or hide controls.
- Double-tap to seek or pause/resume.
- Horizontal swipe to seek.
- Vertical swipe to adjust brightness or media volume.
- Pinch to change fit/crop behavior.
- Long-press for temporary 2× playback.
- Picture-in-picture on supported Android devices.

Available controls and gestures can vary by device and playback state.

### Audio and subtitles

Choose from the audio and subtitle tracks supplied by your media server. Track matching uses stream identifiers, language, and track titles. Available tracks depend on the selected media and server.

## Devices and compatibility

- **Phones:** Android phone layouts and playback.
- **Tablets:** adaptive layouts for larger screens.
- **Android TV:** dedicated TV home and remote-focus support; physical remote validation is still pending.
- **Minimum Android version:** Android 7.0 (API 24).

## Connect to your media server

1. Make sure your server is reachable from your Android device.
2. Open Allervue and enter your server URL.
3. Sign in with your server account.

Allervue is a client application. Your account permissions, libraries, media availability, remote access, and transcoding are managed by your server.

## Install

The official v3.1.1 release will be published here after the signed release workflow succeeds:

https://github.com/AlleriaLabs/Allervue-Android/releases

For development/testing builds, open **Actions** in this repository, select a successful **Allervue Android APK** workflow run, and download the `Allervue-debug` artifact. Extract the ZIP and install the APK on your Android device. Android may require permission for the browser or file manager to install apps from that source.

Use release files published by this repository. Do not treat debug artifacts as production-signed releases.

## Build from source

### Requirements

- Android Studio or Gradle.
- Java 17.
- Android SDK platform 36.
- Gradle 8.11.1.

### Build a debug APK

```bash
git clone https://github.com/AlleriaLabs/Allervue-Android.git
cd Allervue-Android
gradle assembleDebug
```

The debug APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

The **Allervue Android APK** GitHub Actions workflow runs JVM regression tests, builds the debug APK, verifies the output, and uploads an artifact named `Allervue-debug`.

Production releases are handled by the **Allervue Android Release** workflow. Release tags follow the `vX.Y.Z` format and must match the Gradle `versionName`. The workflow uses protected signing secrets; see [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) for maintainer instructions.

## Technical overview

| Component | Technology |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose and Android Views |
| Minimum Android | 7.0 (API 24) |
| Compile / target SDK | 36 / 34 |
| Java target | 17 |
| Playback | AndroidX Media3 / ExoPlayer |
| Networking | OkHttp |
| Serialization | kotlinx.serialization |
| Media backend | Jellyfin |

**Application ID:** `com.allerix.app`

## Project status

Allervue is actively developed. If you report an issue, include the app version, Android version, device model, server version, reproduction steps, and relevant logs. Please remove passwords, access tokens, and other private information from diagnostic reports.

## License

No license has been specified in this repository. Unless a license is added, the source remains subject to the default copyright rules; do not assume permission to redistribute or reuse it.
