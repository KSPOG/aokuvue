# Android parity acceptance ledger — 0.44.0

Scope: Windows AppConfig, source directory and Android feature inventory reviewed against main at 0.42.0. This is a scoped audit, not a claim of exhaustive parity.

| Milestone | Evidence / implementation | Remaining acceptance |
|---|---|---|
| M1 | Native app, Gradle and CI | Maintain builds |
| M2 | Dark navigation, detail cards, preferences | Desktop layout differences; physical-device accessibility and responsive UI |
| M3 | AniList non-adult catalog, search, aliases | Live API smoke |
| M4 | Native direct MP4/HLS/DASH; Anikoto discovery, configured catalog, recovery | Authorized embedded-provider integration, live source verification; fractional/special episodes |
| M5 | MangaDex reader and manual pages | Live chapter verification |
| M6 | Library, progress and activity | Regression coverage |
| M7 | Encrypted token, import, outbox, global/series preferences, watch policy | Live account validation, OAuth callback/full reconciliation |
| M8 | Shared source descriptors, anime/manga directory metadata, title matching and episode coordination | Full provider execution abstraction, embedded player, directory destination parity, Windows-only features |
| M9 | Unit and API35 emulator instrumentation | API26/physical-device matrix, accessibility, actual network playback |
| M10 | Signed GitHub prereleases | Stable release only after acceptance |

## Playback settings comparison

- Windows watched threshold defaults to 85%; Android defaults to 100% to preserve existing completion behavior. Configurable 50–100%.
- Automatic marking defaults enabled; threshold measures timeline position, not cumulative viewing time.
- Auto-next inherits autoplay until explicitly configured. When disabled, Media3 pause-at-end policy is enabled; exact transition and manual next behavior still need runtime verification.
- Seek increment configurable 5–60 seconds; default 10 seconds.
- Startup tab, compact cards and subtitle size implemented in 0.44.0. Subtitle size is 12–40sp; physical-device subtitle rendering needs validation.
- Adult content remains outside Android's current non-adult catalog scope.
- Directory entries are metadata, not individual native adapters. No unsupported provider access-control bypass is implemented.

## Acceptance checklist before stable release

Test signed upgrade from prior release, navigation and rotation on phone/tablet, authorized real streams with subtitles/audio and recovery, account import and explicit progress/status/delete reconciliation, manga reader and resume, preference persistence, error handling and source status. Record device/OS and actual outcomes; do not infer physical-device success from CI.

## Android 0.48.0 acceptance additions

- Per-title opt-in recovery between a configured AniList-ID episode catalog and an explicitly confirmed Anikoto series. Exact episode number and known compatible Sub/Dub language required for cross-provider selection.
- Direct HTTPS media only. Catalog variants with known resolution above the configured limit are excluded; unknown resolution uses player track constraints.
- Two offline eligibility regression tests added. Live cross-provider switching and resumed stream timeline alignment are not verified; no embedded player resolution added.
- Remaining release gates: native embedded-provider compatibility, live OAuth/account reconciliation, interface acceptance, physical devices, full desktop parity audit.

## Android 0.50.0 responsive interface

- Main navigation uses a rail at 720dp or wider with normal font scaling; narrow and large-text search controls stack.
- Catalog density accounts for rail space and font scaling. Main title details survive recreation; scroll restoration is best effort while catalog results reload.
- Shared system-bar and cutout padding applied to main, account, source browsers and reader. Player fullscreen behavior unchanged.
- Three layout-policy unit tests added. Actual tablet rotation, large-font accessibility and physical-device acceptance remain unverified.

## Android 0.51.0 provider parity audit

Compared Windows SourceRegistry, SourceSelection, EpisodeNormalizer, PlaybackLanguage, EpisodeLanguageSelector, PlaybackResolution and TitleMatcher with Android provider selection and playback metadata.

- Ported Roman installment recognition and edit-distance scoring while retaining explicit user confirmation and Unicode normalization.
- Preserve same-URL distinct server/audio variants; reject fractional episode numbers rather than truncate them. Full fractional/special episode playback remains outstanding.
- Preserve provider-declared default subtitle flags; native player honors them subject to track selection preferences.
- Catalog playlists and fallback require supported direct media and compatible known audio. Unknown audio requires manual selection.
- Four offline regressions added. Desktop encrypted embedded-player resolver is not ported. No new native source or live playback verification is claimed.
- Desktop saved video/subtitle index parity, full provider directory destination parity, account registration and physical-device acceptance remain outstanding.

## Android 0.52.0 compatibility gates

- Runtime CI runs API 26, 30 and 35 independently, with distinct diagnostic artifacts and fail-fast disabled.
- Source preference and fallback consent persistence tested using actual Android preferences. Expected 18 instrumentation tests per emulator and 77 unit tests.
- Matrix results must pass before merge. Physical device, tablet-specific layout, signed upgrade, live provider, fractional episode, and OAuth/account reconciliation acceptance remain outstanding.

## Android 0.53.0 provider connectivity and directory parity

- M4: Anikoto follows up to five same-origin HTTPS redirects, with loop, origin, port and missing Location validation. Cross-domain redirects are intentionally rejected until the destination is verified. Actual live HTTP 301 destination remains unknown.
- M8: Recover directory search, native/licensed filters, metadata merging and recreation state from closed PR #58 without reverting 0.52.0 compatibility work.
- M9: Restore two directory unit tests and add four redirect policy tests. Keep all API 26/30/35 runtime gates unchanged. Live provider and physical-device acceptance remain outstanding.

## Android 0.54.0 recovery and session reconciliation

- M4/M8: compare replacement duration before resuming; restart for unknown duration or differences over two seconds, clamp seeks before end, and pause playback during alignment. This is a conservative heuristic, not verified content alignment. Lifecycle interruption during alignment may restart playback.
- M7: guard queued account operations by session revision, keep explicit drain scoped to its initiating session, count pending operations atomically after import. Full cross-device conflict resolution and OAuth callback remain outstanding.
- M9: add three timeline unit tests and one outbox instrumentation test; expect 19 instrumentation tests per emulator. Retain all compatibility gates. Live playback and physical devices remain unverified.

## Android 0.55.0 directory and account/audio consistency

- M2: provider directory scrolls as a whole so filters and result rows remain reachable on short screens.
- M4/M8: normalize supported audio aliases in server ordering and resolution; preserve distinct audio variants with shared server references. Embedded provider playback remains outstanding.
- M7: reject automatic queued progress at or below a pending explicit correction; expose atomic pending count in account UI. Full cross-device conflict resolution remains outstanding.
- M9: add two provider audio unit tests and one account queue instrumentation test, expecting 20 instrumentation tests per API. Live provider and physical-device acceptance remain outstanding.

## Android 0.56.0 exact track selection parity

- M4/M8: persist explicit video, audio and subtitle selections scoped to the exact stream; restore only uniquely matching supported fingerprints. Expose video tracks in the player and clear selections on series reset or video quality override. Changing stream URL requires a fresh explicit selection; full desktop per-source index parity remains outstanding.
- M9: add two matching-policy unit tests; preserve existing 20 instrumentation tests and API 26/30/35 gates. Live playback, embedded providers, account reconciliation and physical-device acceptance remain outstanding.
