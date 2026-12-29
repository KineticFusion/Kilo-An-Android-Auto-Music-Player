# KILO v3.9.0 — Sunpop Remodel & Split-Plane Engine

## Highlights

### New Sunpop Design System & Inverted Orbit Layout
- **15 Official Sunpop Themes** (`01 · Sunpop Classic` through `15 · Paper Sticker`), light-first default with optional `12 · Twilight Pop` night/headlights mode.
- **Inverted Orbit Layout (New Default):** Thumb-first reverse hierarchy with a collapsible/expandable **Spine Rail** (`Home · Explore · Library · You`) mirrored Left/Right across every tab and settings sub-page, fanned `01–06` Mix Deck, **Spark (4+1)** Discovery Bento, **Speed Dial 2×2**, merged **Now Spinning** stage, and bottom Floor Omnibox (`KILO` Quick Hub · Search · `SPARK`).
- **3 Selectable App Layouts** in **Appearance**: `Inverted Orbit`, `Classic Sunpop`, and `Original KILO`.
- **Scrollable Home Shelves:** Jump Back In carousel, Top Picks `01`–`08` numbered poster row, Artists in Rotation strip, and Keep Exploring cartridges.
- **Quick Tools Tray:** Unclipped 2×3 tools card in the Home ceiling (`Trip Builder`, `Mix Creator`, `Share Profile`, `15 Themes`, `Refresh`, `Settings`).
- **New Official App Logo:** Glossy steering-wheel × radial equalizer icon applied as the adaptive launcher icon, README header, and GitHub Pages site logo.
- **12 New Explore Discovery Categories:** Replaced old top shortcuts with genre and vibe cartridge tiles.
- **Mario-Pop Motion & Fluid Transitions:** Spring-driven screen transitions with subtle scale/slide physics and tactile bounce feedback across buttons, tiles, and settings rows.

### Sunpop Player Styles, ⋮ Actions & Lyrics
- **Sunpop Player Styles Studio:** 5 signature Sunpop player styles (`Sunpop Toyetic`, `Acrylic Glass`, `Vinyl Deck`, `Editorial Poster`, `Drive Focus` + `Classic Studio`), a **Match Deck to Active Theme** toggle, all **15 theme-matched Sunpop decks**, and a Sunpop **Custom Accent HEX** picker.
- **Three-Dot (`⋮`) Song Action Menu Restored:** Available on Now Spinning, Up Next rows, and the expanded Sunpop player top bar (Speed, Save, Download, Upscale).
- **Sing Mode & Sunpop Lyrics:** Real-time vocal isolation entry + full-height Sunpop `ModalBottomSheet` synced lyrics.
- **Layout-Aware Navigation Tour:** Fast `175 ms` spotlight tour with real **Inverted Orbit** anchors and dynamic step content matching whichever layout preset you selected.

### Split-Plane Playback Engine & Android Auto
- **Control Plane:** Single authoritative Media3 `1.11.2` `MediaLibraryService` with canonical `kilo://track/{id}` URIs, `PlaybackIntentGuard`, and fast `onPlaybackResumption()`.
- **Render Plane:** Continuous C++20 MixBus on Oboe `1.11.2` (16 KB ELF aligned) with safe stream shutdown (`#2446`) and Zero-Idle pause close.
- **Crystal-Clear Car Audio:** Bit-accurate transparent bypass enabled by default (`FatLlamaUpscaler` OFF by default, toggleable anytime for 24-bit/96kHz upscaling).
- **15 Official Sunpop Android Auto Themes:** Off-screen `SunpopAaArtworkBaker`, head-unit browse hints, Auto-Night `TWILIGHT_POP` switch, and widescreen `CarModeCockpitScreen`.
- **Clean Full-Close Stop:** Swiping the app away stops playback, closes the Oboe stream, and removes the notification cleanly.

## Debug APK Downloads (Per-ABI Splits)
- `Kilo-3.9.0-arm64-v8a.apk` — Modern 64-bit Android phones (recommended)
- `Kilo-3.9.0-armeabi-v7a.apk` — Older 32-bit Android devices
- `Kilo-3.9.0-universal.apk` — Works on all architectures
