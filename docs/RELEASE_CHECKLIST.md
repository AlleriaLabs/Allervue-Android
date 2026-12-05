# Allervue v3.1.0 release readiness checklist

This checklist tracks the v3.1.0 production release. A successful debug CI build is necessary, but it does not replace hands-on device acceptance and signed release verification.

## Build and source quality

- [x] JVM regression tests run before APK compilation in GitHub Actions.
- [x] Debug APK output is checked for existence and non-zero size.
- [x] CI artifact is uploaded as `Allervue-debug`.
- [x] Playback track selection has regression tests for stream ID, language, title, and unmatched tracks.
- [x] Adaptive device classification and recommendation ranking have JVM regression coverage.
- [x] Parental rating/category policy has JVM regression coverage.
- [x] Phase 5 final debug build and regression tests passed on commit `4bc1e43bfd20a2a194cf160c6c7a19784eb6ae557`.
- [ ] Run a clean signed release build from the exact v3.1.0 main commit.
- [ ] Review the complete release diff and resolve known release-blocking defects.

## Functional acceptance

- [ ] Sign in, sign out, server URL editing, and account switching.
- [ ] Browse Movies, Series, Anime, Library, Search, and My List.
- [ ] Verify Continue Watching and playback progress synchronization.
- [ ] Verify personalized recommendations with populated watch history and with a new account.
- [ ] Verify audio and subtitle selection against files with multiple tracks.
- [ ] Verify subtitle appearance: white text with subtle dark shadow.
- [ ] Verify ExoPlayer playback, server transcoding behavior, and recovery after playback errors.
- [ ] Verify parental PIN setup/change, Kids profile, category restrictions, and rating limits.
- [ ] Verify downloads, PiP, playback resume, and network interruption recovery.
- [ ] Verify update notification behavior and diagnostic logging.
- [ ] Verify restrictions across Home, catalog, search, recommendations, details, downloads, and playback.

## Device acceptance

### Phone
- [ ] Install and launch on a supported Android phone.
- [ ] Test portrait/landscape navigation and player controls.
- [ ] Complete a sustained 1080p playback test.

### Tablet
- [x] Huawei MatePad AGS6-W09 / Android 10 launch and basic app test reported successful.
- [ ] Complete adaptive layout, split-screen/resize, and sustained playback checks.

### Android TV
- [ ] Install and launch from the TV launcher.
- [ ] Navigate every primary screen with D-pad only.
- [ ] Verify visible focus, selection, Back behavior, and playback controls with a remote.
- [ ] Verify safe margins and text readability at normal viewing distance.

## Distribution and signing

- [x] Debug APK is available from GitHub Actions for testing.
- [ ] Confirm `ALLERVUE_KEYSTORE_BASE64`, `ALLERVUE_STORE_PASSWORD`, and `ALLERVUE_KEY_ALIAS` are configured as protected Actions secrets.
- [ ] Build and verify the signed v3.1.0 release APK and AAB.
- [ ] Verify package ID, version code/name, signing certificate, and upgrade path.
- [ ] Publish GitHub release notes and production assets.
- [ ] Keep signing keys and passwords out of source control and build logs.

## Release decision

**Status: v3.1.0 release candidate — debug CI passed; production publication is pending.**

The Android version is configured as versionCode 39 / versionName 3.1.0. The release workflow must run from the merged main commit with the `v3.1.0` tag, complete all regression tests, find the protected signing secrets, verify the signed APK/AAB, and publish the GitHub Release. Physical Android TV remote acceptance remains outstanding.
