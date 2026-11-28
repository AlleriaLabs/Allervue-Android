# Allervue for Android

**Allervue** is an independent Android client for [Jellyfin](https://jellyfin.org/), developed by **Alleria Labs**. It brings your personal media library to Android phones, tablets, and Android TV, with a redesigned browsing experience and an adaptive video player.

> Allervue connects to your Jellyfin server. It does not host, supply, or include media.

**Current release:** [Allervue v3.0.1](https://github.com/AlleriaLabs/Allervue-Android/releases/tag/v3.0.1)

## What's in v3.0.1

Version 3.0.1 is a major experience update focused on navigation, discovery, playback, and larger-screen support.

- **Redesigned navigation** — dedicated experiences for Discover, Catalog, Saved, Downloads, Search, Details, and Settings.
- **Personalized discovery** — *Picked for You* recommendations informed by local Jellyfin watch history and favorites.
- **Custom video player** — landscape playback with ExoPlayer as the primary engine and LibVLC as the fallback.
- **Smarter track selection** — improved audio and subtitle matching using stream IDs, language, and track titles.
- **Adaptive interfaces** — layouts for phones and tablets, plus Android TV navigation and remote-focus support.
- **Playback refinements** — improved playback interactions and controls.
- **Release automation** — automated release validation and signed APK/AAB packaging.

Android TV remote behavior is still subject to physical-device validation.

## Playback

Allervue manages playback automatically; the player does not expose a manual engine switch.

1. Allervue attempts playback with AndroidX Media3 / ExoPlayer.
2. When required, it can retry through Jellyfin's playback/transcoding path.
3. LibVLC is available as a fallback when the primary playback path cannot handle the stream.

Actual direct-play, transcoding, codec, HDR, audio, and subtitle support depends on the media, Jellyfin server configuration, and Android device.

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

Choose from the audio and subtitle tracks supplied by your Jellyfin server. Track matching has been improved in v3.0.1 using stream identifiers, language, and track titles. Available tracks depend on the selected media and server.

## Devices and compatibility

- **Phones:** Android phone layouts and playback.
- **Tablets:** adaptive layouts for larger screens.
- **Android TV:** TV navigation and remote-focus support; physical remote validation is still pending.
- **Minimum Android version:** Android 7.0 (API 24).

## Connect to your Jellyfin server

1. Make sure your Jellyfin server is reachable from your Android device.
2. Open Allervue and use the server settings on the login screen or in the app to enter your server URL.
3. Sign in with your Jellyfin account.

Allervue is a client application. Your account permissions, libraries, media availability, remote access, and transcoding are managed by your Jellyfin server.

## Install

Visit the [Allervue v3.0.1 GitHub Release](https://github.com/AlleriaLabs/Allervue-Android/releases/tag/v3.0.1) for published release files and release notes.

For development/testing builds, open **Actions** in this repository, select a successful **Allervue Android APK** workflow run, and download the `Allervue-debug` artifact. Extract the ZIP and install the APK on your Android device. Android may require permission for the browser or file manager to install apps from that source.

Use release files published by this repository. Do not treat debug artifacts as production-signed releases.

## Build from source

### Requirements

- Android Studio or Gradle.
- Java 17.
- Android SDK platform 34.
- Gradle 8.9 (for the documented command-line build).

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

The **Allervue Android APK** GitHub Actions workflow runs the JVM regression tests, builds the debug APK, verifies the output, and uploads an artifact named `Allervue-debug`.

Production releases are handled by the **Allervue Android Release** workflow. Release tags follow the `vX.Y.Z` format and must match the Gradle `versionName`. The workflow uses the repository's protected signing secrets; see [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md) for maintainer instructions.

## Technical overview

| Component | Technology |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose and Android Views |
| Minimum Android | 7.0 (API 24) |
| Compile / target SDK | 34 |
| Java target | 17 |
| Primary playback | AndroidX Media3 / ExoPlayer |
| Fallback playback | VideoLAN LibVLC |
| Networking | OkHttp |
| Serialization | kotlinx.serialization |
| Media backend | Jellyfin |

**Application ID:** `com.allerix.app`

## Project status

Allervue is actively developed. If you report an issue, include the app version, Android version, device model, Jellyfin server version, reproduction steps, and relevant logs. Please remove passwords, access tokens, and other private information from diagnostic reports.

## License

No license has been specified in this repository. Unless a license is added, the source remains subject to the default copyright rules; do not assume permission to redistribute or reuse it.
