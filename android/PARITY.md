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

## Android 0.57.0 provider execution foundation

Scope: repository-backed inspection of Windows AppContext.createSourceRegistry, SourceRegistry, AnimeSource and AnikotoAnimeSource, compared with Android SourceDirectory, ProviderExecution, AnikotoSource, MangaDex and EpisodeCatalog at baseline commit cc238142b571aa705f86cbf1881016d22c4c9bc5.

### Provider capability comparison

| Integration | Windows implementation | Android implementation | Remaining acceptance |
|---|---|---|---|
| Anikoto | Sole registered native Windows anime adapter; search, episode discovery, server discovery and embedded media resolution | Native search, episode discovery, server discovery, direct HTTPS media handling and Sub/Dub server selection | Verify live connectivity and redirect destination; authorized embedded playback; fractional and special episodes; subtitle and audio metadata parity |
| MangaDex | Windows native manga execution not established by this scoped audit | Native API search, English chapter discovery and page URL retrieval | Live chapter and reader validation; broader language and numbering support |
| Configured episode catalog | Equivalent Windows adapter not established by this scoped audit | Configurable HTTPS catalog keyed by exact AniList ID, direct media variants and subtitle metadata | Validate against authorized live catalogs |
| AniList provider links | Tracking and external discovery functions are distinct from native anime execution | Catalog-only external provider links | Live catalog acceptance and destination parity |
| Manual media | Full Windows manual-media parity not established by this scoped audit | Manual direct HTTPS media and reader inputs | Live authorized media and reader validation |
| Additional directory entries | Directory metadata does not establish a registered native adapter | Not treated as native executable integrations merely because they appear in the directory | Verify each integration independently before enabling native execution |

### Implementation changes

- M4/M8: introduce an immutable native provider registry with explicit operation contracts, duplicate-ID rejection, media-kind validation, capability validation and configuration-aware eligibility.
- M4/M8: separate registration metadata from execution interfaces while retaining typed compatibility accessors for existing activity routes. Additional adapters can be registered independently, but new production routes still require explicit integration.
- M4/M8: connect per-title source eligibility to the execution registry without changing preference keys or explicit cross-provider recovery consent.
- M4/M9: add operation-specific health readings for search, episode discovery, server discovery, resolution, chapter discovery, page retrieval and configured catalog loading.
- M4/M9: preserve original provider results and exceptions while recording sanitized failure categories and timestamps. Cancellation and interruption do not overwrite existing provider outcomes. Existing catalog health readings remain compatible.
- M9: add eight provider registry unit tests, six source health unit tests and three Android instrumentation tests. Preserve all existing tests and require exactly 23 successful instrumentation tests per emulator in the runtime runner.
- No new native source, provider hostname, encrypted embedded-player resolver, authentication bypass or DRM bypass is introduced. Windows implementation remains unchanged.

### Validation and limitations

- Registration readiness means that an adapter and its configuration satisfy the local execution contract; it does not demonstrate current network availability or successful media playback.
- A successful resolution or page-discovery operation does not establish that media actually played or that a chapter image rendered successfully.
- Operation-specific diagnostics are persisted internally; expanded diagnostic UI exposure remains outstanding. Existing status indicators retain their prior behavior.
- HTTP-specific error classification, live redirect verification, generic production routing, fractional episode support and cross-stream track preference restoration require further development.
- The new regression tests require successful execution before merge. Retain Windows Build, Android Preview and independent API 26, 30 and 35 runtime checks as mandatory gates.
- M4, M8 and M9 are advanced, not complete. Live provider acceptance, full Windows parity, account reconciliation, physical-device testing and signed upgrade acceptance remain outstanding. This version is not a stable-release acceptance claim.
