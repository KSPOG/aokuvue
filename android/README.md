# Aokuvue Android 0.5.0 native manga preview

Native Android app, separate from the JavaFX Windows application.

## Features
- Anime and manga trending catalogs, search, pagination, cover art and title details via AniList GraphQL.
- Local library with add/remove and manual episode/chapter progress.
- Dark/violet interface, Android navigation, request errors and retry.

## Build
Install JDK 17, Android SDK Platform 35, and Gradle 8.11.1. Open this directory in Android Studio or run `gradle :app:assembleDebug` here. APK: `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions also builds the debug APK.

## Validation checklist
On Android 8+ test launch, trending catalogs, search, load more, network failure/retry, title details, library persistence across restart, progress bounds, rotation and back navigation. Verify real AniList responses on device; compilation alone does not establish runtime correctness.

## Remaining scope
Anime playback, provider integration, manga chapter reading, AniList account synchronization, advanced preferences, desktop parity, device testing, signing and public release. The debug APK is not a production release.

## Media preview
Open a catalog title and select Open video source or Open chapter pages. Supply authorized direct HTTPS URLs, one per consecutive episode or image page. The Media3 player supports MP4, HLS and DASH, playlist transitions, resume, fullscreen and preferred audio language/maximum resolution. The reader supports page navigation, bounded image decoding and saved page position. Direct links are not an automatic provider adapter; availability and rights are the responsibility of the source. Account sync, automatic source discovery and production signing remain pending.

Device validation: test a permitted MP4/HLS/DASH source, playlist transition with autoplay on/off, background/foreground resume, rotation/fullscreen, error retry, and image-page navigation and persistence. CI compilation is not runtime validation.

## Source discovery
Title details now offer Find providers and episodes. AniList-linked HTTPS provider and episode pages are listed with catalog connectivity status and retry. Links open in the registered external app or browser; catalog reachability is not a provider health check. Native playback remains available for authorized direct media URLs. MangaDex chapter retrieval and automatic native provider resolution remain pending.

## MangaDex native reader
Select a manga, choose Browse MangaDex chapters, confirm the matching edition, and select an English chapter. The app resolves hosted page URLs through MangaDex At-Home and opens the native reader. External-only chapters are excluded. Reader positions are keyed by chapter UUID; fractional and unnumbered chapters do not update integer AniList-style chapter counts. Access depends on provider availability and chapter permissions. Automatic anime stream resolution is still outstanding.
