# Aokuvue Android (early foundation)

This directory contains a **native Android foundation**, not a functional port of the desktop application.

The existing Aokuvue desktop app uses JavaFX 21 (including JavaFX WebView and MediaPlayer); Android cannot run that UI unchanged. The Android app must migrate catalog browsing, saved lists, manga reader, playback, persistence, and provider integration into native Android components.

## Build locally

1. Install Android Studio (or Android SDK command-line tools), Android SDK Platform 35 and JDK 17.
2. Open the `android/` directory in Android Studio and let it synchronize Gradle.
3. Build the `app` module, or run `gradle :app:assembleDebug` from `android/` with Gradle 8.11.1+ and the Android SDK configured.
4. Debug APK: `android/app/build/outputs/apk/debug/app-debug.apk`.

A GitHub Actions workflow builds the **unsigned-for-publication debug APK**, marks it as an **Android foundation preview**, and uploads it as an Actions artifact. An APK signed with the Android debug key is suitable for internal device testing only, not for Google Play release distribution.

No user account secrets, signing keys or proprietary APIs are embedded.

## Migration priorities

1. Native navigation, dark/violet styling, catalog and details.
2. AniList API and persistence shared through Android-compatible models.
3. Manga reader and per-series settings.
4. Media playback using Android Media3 and compatible embedded-browser flows.
5. Tests, release signing and stable GitHub Releases publication only after feature parity and validation.
