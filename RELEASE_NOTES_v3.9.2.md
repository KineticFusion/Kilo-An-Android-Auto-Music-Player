# KILO v3.9.2 — Master SOS Hotfix

## Root Causes & Fixes
1. **Portrait Left Navigation Rail Leak & MiniPlayer Overlap Fixed (`MainActivity.kt`):**
   - Root cause: `showGlobalOrbitRail` turned ON on every non-Home screen regardless of width (`< 600 dp` phones included), stealing `50–58 dp`, while `MiniPlayer` sat outside the rail `Row` and overlapped it.
   - Fix: Enforced a strict width-only `maxWidth >= 600.dp` gate, moved `MiniPlayer` + bottom dock **inside** the content pane `Column(Modifier.weight(1f))`, and kept `LocalDensity` at system `baseDensity` unless compact density is explicitly enabled.
2. **Karaoke Vocal Model 1-Character Wrap Fixed (`MainActivity.kt`):**
   - Root cause: `RadioButton` + title/subtitle + `Built-in`/`Download` button competed in one horizontal `Row`.
   - Fix: Changed outer `Row` to `Alignment.Top`, placed title + `Built-in` chip inside a `FlowRow`, moved action buttons to a dedicated bottom row, and replaced invisible `Color.White` text with Sunpop `ink`/`mutedInk`.
3. **Mood/Theme SEO Spam & Explore Routing Fixed (`MoodTrackResolver.kt`, `MainViewModel.kt`):**
   - Added 3-hop playlist-first resolver: curated playlists (3s timeout/playlist) → cross-playlist consensus → anti-SEO spam rejection, 2-word title-stem diversity cap (max 1 per 10-track window), Jaccard `< 0.50`, and artist spacing (`KiloMood` logging).
   - Wired `MoodTrackResolver` into `openBrowseCategory(...)` with progressive batch emission.
4. **Search Intent Routing, Ranking & Dedup (`SearchRanker.kt`):**
   - Added `QueryIntentClassifier`, Unicode-safe normalization (preserving Hindi/Kannada/Tamil/Latin), officialness + `log1p(views)` + cross-source consensus scoring, junk-tag penalties, and version-safe dedup keeping `Studio`/`Live`/`Remix` distinct (`KiloSearch` logging).
5. **Anti-Recycling Cooldown (`DiscoveryAntiRecycling.kt`):**
   - Cross-source twin matching (`canonicalId` + normalized `(title, artist, versionTag)`), strict ms timestamps, `>= 30s` or `>= 50%` play qualification, rotating `seedCursor`, `shownTrackIds` ring buffer (~150), and graceful `14d -> 7d -> 3d` relaxation.
6. **Sub-5s Home Refresh & OkHttp Concurrency (`YtRepo.kt`, `MainViewModel.kt`):**
   - Raised `maxRequestsPerHost` from default `5` → `12` (`maxRequests = 32`), tightened interactive timeouts (`4s` connect / `6s` read / `8s` call), added `withTimeoutOrNull(4_500L)` guards and `KiloFeedTiming` logging.

## Verification
- Unit tests: `KiloSos392Test` (`MoodTrackResolver`, `SearchRanker`, `DiscoveryAntiRecycling`, `HomeRefreshTiming`).
- Debug APKs: `Kilo-3.9.2-arm64-v8a.apk`, `Kilo-3.9.2-armeabi-v7a.apk`, `Kilo-3.9.2-universal.apk`.
