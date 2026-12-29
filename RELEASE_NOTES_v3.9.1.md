# KILO v3.9.1 — Stability, Player Studio, Spotify Playlist Search & Bar-Phone Polish

## Fixes & Improvements
- **Player Studio Fixed (Never Restores Old v3.8.1 UI):**
  - Picking any style inside **Player Studio** now stays cleanly inside the Sunpop player deck (`useSunpopOverlay = true`).
  - Renamed legacy `Classic Studio` → **Sunpop Clean** (`kilo_player_style_v3` rescues any device previously stuck on the old player).
  - Added a clear **Match Active Theme (Recommended)** option at the top of `SunpopPlayerStylePickerSheet` and made `ACTIVE` badges unambiguous (only one mode active at a time).
- **Spotify Playlist Search Fixed:**
  - Tracked & cancelled `spotifyPlaylistSearchJob` on every new query in `MainViewModel` so stale responses can no longer overwrite fresh results.
  - Added failure logging, proper `URLEncoder.encode(query, "UTF-8")` encoding in `SpotifyPlaylistQueryApi.kt`, and included `spotifyPlaylistSearchResults` in `SearchScreen.hasPlaylistResults`.
  - Fixed premature `"No Spotify playlists found"` flashing while Spotify search is still loading, and updated empty/loading states to Sunpop readable ink.
- **Bar-Phone (`360–440 dp`) Responsiveness:**
  - Wired `rememberSunpopAdaptiveMetrics()` throughout `InvertedOrbitHome.kt` so the fanned `01–06` Mix Deck, **Jump Back In**, **Top Picks**, **Artists in Rotation**, and **Now Spinning** stage scale cleanly for standard bar phones as well as tablets.
- **Global Sunpop Settings & Navigation:**
  - Includes all 117 swept legacy `skin.*` references across every settings panel, full Sunpop gradient backdrops, expandable **Spine Rail** on every sub-page, and the layout-aware **Navigation Tour**.

## Debug APK Downloads (Per-ABI Splits)
- `Kilo-3.9.1-arm64-v8a.apk` — Modern 64-bit Android phones (recommended)
- `Kilo-3.9.1-armeabi-v7a.apk` — Older 32-bit Android devices
- `Kilo-3.9.1-universal.apk` — Works on all architectures
