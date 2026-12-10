# Aokuvue Android 0.8.0 account preview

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

## Native episode catalog contract
Select Browse native episodes in anime details and enter an authorized HTTPS JSON endpoint. Aokuvue appends the anilistId query parameter. The response must match the exact AniList season ID and contain episode numbers and stream variants. Example (illustrative, not a live endpoint):

```json
{"anilistId":123,"episodes":[{"number":1,"variants":[{"url":"https://example.com/episode1.m3u8","server":"Primary","language":"ja","height":720}]}]}
```

Language codes ja/en and maximum height preferences influence variant ordering. The user confirms the first variant. Autoplay builds a contiguous same-language playlist up to 100 episodes. The initial episode may retry alternate same-language URLs after an error. There is no bundled working anime catalog endpoint yet; official provider websites and direct-link playback remain available. No DRM or authentication bypass is implemented. Device validation must include wrong-ID rejection, missing episodes, variant ordering, initial server fallback and resume.

## Activity and fallback
The library now displays unfinished watch/reading activity and a chronological history (up to 300 records). Playback checkpoints are recorded every 15 seconds while ready and on stop; successfully loaded manga pages are recorded immediately. MangaDex resume resolves fresh URLs from the saved chapter ID. Anime resume uses the existing direct-link dialog with saved episode/URL. Manual manga entries reopen title details. Clearing activity does not erase saved titles or resume preferences. Alternate same-language server fallback now applies to every episode in a catalog playlist. A working bundled anime catalog, AniList authentication, real-device tests and production signing are still outstanding.

## AniList account
Open Settings > Connect AniList account. Authorize in the system browser using the existing desktop application client ID, paste the token, and verify Viewer. Tokens are encrypted with Android Keystore AES-GCM; disconnect removes the stored token and key. Import merges non-adult anime/manga titles and keeps the larger local progress. Opt-in completion uploads preserve existing remote status and do not intentionally reduce remote progress. Upload failures retain local progress; no durable retry queue or full two-way reconciliation is included. Account import and token flow require live device validation. The bundled anime provider and production signing remain pending.

## 0.9.0 progress reliability
Opt-in completion progress is persisted in an account-scoped outbox before upload. Pending updates retry on app resume, enabling sync, or manual retry. Acknowledgements preserve newer queued progress. Disconnect clears that account's pending updates. Global playback defaults apply unless a series overrides them; use the series reset option to inherit defaults. No background scheduling while the app is closed, full two-way reconciliation, or bundled anime provider is included.

## 0.12.0 bundled provider browser
Anime details include Browse Anikoto episodes. Search by title, confirm the exact series/season, choose an episode and server. Direct HTTPS MP4/HLS/DASH links can open in the native player. Provider player pages are opened externally; encrypted player responses and automatic expired stream recovery are not implemented. Catalog and server parsers have offline regression fixtures. Live availability and rights to stream content must be verified separately.


## 0.17.0 release and runtime validation

The Android Runtime Smoke workflow installs the debug APK on an API 35 emulator and checks launch, navigation, settings, foreground return and crash logs. It does not assert live provider playback. Diagnostics are uploaded on success or failure.

For signed releases, create and securely back up a dedicated Android release keystore. Configure repository Actions secrets ANDROID_KEYSTORE_BASE64 (base64 of the keystore bytes), ANDROID_STORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD. Never commit the keystore or passwords. Use the Android Release workflow on main; publish=false builds a signed artifact and SHA256 checksum; publish=true additionally creates an android-vVERSION GitHub prerelease. Verify the signing certificate fingerprint against your trusted key. Keep the same signing key for future updates. Debug-signed previews cannot normally be updated in place by production-signed APKs; uninstalling may erase local data. No production key or secrets are provisioned by this change.

Live embedded provider playback, full sync and physical-device validation are still outstanding.

## 0.28.0 GitHub updates

Settings > Check for updates checks the public GitHub release list for newer Android versions, including prereleases. Desktop releases and drafts are excluded. Downloads open in the browser; Android verifies the APK signing certificate during installation. No automatic installation or additional installation permissions are used. The first signed Android prerelease was published as android-v0.27.0. Live provider integration and physical-device validation remain outstanding.

## 0.29.0 foreground update checks

Settings includes an opt-in automatic update switch (off by default). Checks run on foreground entry or enabling the preference, at most once per 24 hours after success and once per hour after failure, except manual checks. Automatic failures and no-update results are silent. Skip this version suppresses automatic prompts for that release; manual checks still show it. No background service or silent installation is used. Physical-device validation remains pending.

## 0.30.0 immersive player

Fullscreen uses modern Android system-bar controls on API 30+ and legacy immersive flags on API 26–29. Fullscreen survives activity recreation; Back exits fullscreen before leaving playback. The player restores its fullscreen state after leaving picture-in-picture. Emulator coverage exercises fullscreen entry, recreation and Back exit. Physical-device PiP and system-bar behavior still require validation.

## 0.31.0 Picture-in-Picture

PiP entry uses the current video aspect ratio when valid, falls back to 16:9, supplies a visible source rectangle, and reports rejected entry. The runtime suite now tests real system PiP entry, hidden controls and retention of the paused player. PiP expansion and physical-device playback remain unvalidated.
