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

## Android 0.51.0 directory comparison

Compared Windows SourceRegistry, SourceDescriptor, SourceSelection, EverythingMoeProviderDirectory, EverythingMoeMangaDirectory and ProviderSite against Android directory code. Directory listings remain metadata; Windows destination links and embedded resolution are not ported. Android now preserves licensing tags, combines duplicate entry metadata, and supports searchable native/licensed filters without renumbering original ranks. Two unit tests added. This is not a complete Windows feature audit or live provider acceptance.
