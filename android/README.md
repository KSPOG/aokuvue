# Aokuvue Android 0.2.0 catalog preview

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
