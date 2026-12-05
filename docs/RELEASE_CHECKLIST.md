# Allervue release readiness checklist

This checklist is the release gate for the 3.0.1 line. A successful CI build is necessary, but it does not replace hands-on playback and device validation.

## Build and source quality

- [x] JVM regression tests run before APK compilation in GitHub Actions.
- [x] Debug APK output is checked for existence and non-zero size.
- [x] CI artifact is uploaded as `Allervue-debug`.
- [x] Playback track selection has regression tests for stream ID, language, title, and unmatched tracks.
- [x] Adaptive device classification and recommendation ranking have JVM regression coverage.\n- [x] Parental rating/category policy has JVM regression coverage.
- [ ] Run a final clean build from the exact release commit.
- [ ] Review the complete diff and resolve all known release-blocking defects.

## Functional acceptance

- [ ] Sign in, sign out, server URL editing, and account switching.
- [ ] Browse Movies, Series, Anime, Library, Search, and My List.
- [ ] Verify Continue Watching and playback progress synchronization.
- [ ] Verify personalized recommendations with a populated watch history and with a new account.
- [ ] Verify audio and subtitle selection against files with multiple tracks.
- [ ] Verify subtitle appearance: white text with subtle dark shadow.
- [ ] Verify ExoPlayer playback, server transcoding behavior, and recovery after playback errors.\n- [ ] Verify parental PIN setup/change, Kids profile, category restrictions, and rating limits.
- [ ] Verify downloads, PiP, playback resume, and network interruption recovery.
- [ ] Verify update notification behavior and diagnostic logging.\n- [ ] Verify restrictions consistently across Home, catalog, search, recommendations, details, downloads, and playback.

## Phase 5 regression and release-readiness gate\n\n- [x] Extract parental content policy into a pure, JVM-testable evaluator.\n- [x] Add regression cases for rating equivalence, unknown/unrated content, Kids mode, category switches, and anime classification.\n- [x] Remove unused legacy playback-engine Maven repositories.\n- [x] Correct public documentation to describe the current ExoPlayer-only player.\n- [ ] Complete real-device acceptance on phone, Huawei tablet, and Android TV hardware.\n\n## Device acceptance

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
- [ ] Configure `ALLERVUE_KEYSTORE_BASE64`, `ALLERVUE_STORE_PASSWORD`, and `ALLERVUE_KEY_ALIAS` as protected Actions secrets.
- [ ] Build and verify the signed v3.0.1 release APK and AAB.
- [ ] Verify package ID, version code/name, signing certificate, and upgrade path.
- [ ] Decide distribution channel and publish notes.
- [ ] Keep signing keys and passwords out of source control and build logs.

## Current release decision

**Status: Release candidate not yet approved.** Phase 5 code-level regression coverage and documentation cleanup are in progress; real-device acceptance and signed release verification remain required.

The v3.0.1 candidate is configured as versionCode 38. The tag-triggered release workflow is prepared, but production release remains blocked until the rebuild pull request is approved and merged, signing secrets are configured, and the signed APK/AAB workflow succeeds. Android TV physical remote validation remains outstanding.
