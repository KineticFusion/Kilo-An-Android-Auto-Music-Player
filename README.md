<div align="center">

<img src="docs/assets/kilo-logo.jpg" alt="KILO Logo" width="84" style="border-radius: 18px;" />

# KILO

### Your music. Your vibe.

**A modern Android & Android Auto music player with native C++ crossfade, Spotify import, and YouTube Music hybrid playback.**

[**Live Website**](https://kineticfusion.github.io/Kilo-An-Android-Auto-Music-Player/) · [**Download Latest APK**](https://github.com/KineticFusion/Kilo-An-Android-Auto-Music-Player/releases/latest) · [**Source & Issues**](https://github.com/KineticFusion/Kilo-An-Android-Auto-Music-Player/issues)

[![Latest Release](https://img.shields.io/github/v/release/KineticFusion/Kilo-An-Android-Auto-Music-Player?label=Latest%20Release&color=8fb9e0&style=for-the-badge)](https://github.com/KineticFusion/Kilo-An-Android-Auto-Music-Player/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-8fb9e0?style=for-the-badge)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android-3ddc84?style=for-the-badge&logo=android)](https://developer.android.com/)
[![Min SDK 24](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-green?style=for-the-badge)](https://developer.android.com/about/versions)
[![Target SDK 37](https://img.shields.io/badge/Target%20SDK-37%20(Android%2015)-blue?style=for-the-badge)](https://developer.android.com/about/versions)
[![Kotlin 2.2](https://img.shields.io/badge/Kotlin-2.2.10-7f52ff?style=for-the-badge&logo=kotlin)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material3-4285f4?style=for-the-badge&logo=jetpackcompose)](https://developer.android.com/jetpack/compose)
[![NDK r27](https://img.shields.io/badge/NDK-r27%20(C%2B%2B20)-ff6b35?style=for-the-badge)](https://developer.android.com/ndk)

<img src="docs/assets/screenshots/main/home_quickpicks.png" alt="Kilo Android music player showcase" width="90%" />

</div>

---

## ✨ Features

### 🌞 **v3.9.0 Sunpop Design System & Inverted Orbit Layout**
- **15 Official Sunpop Themes** (`01 · Sunpop Classic` through `15 · Paper Sticker`), light-first default with optional `12 · Twilight Pop` night/headlights mode
- **Inverted Orbit Layout (New Default)** — Thumb-first hierarchy with an expandable/minimizable **Spine Rail** (`Home · Explore · Library · You`), fanned `01–06` Mix Deck, **Spark (4+1)** Discovery Bento, **Speed Dial 2×2**, merged **Now Spinning** stage, and bottom Floor Omnibox (`KILO` Quick Hub · Search · `SPARK`)
- **3 Selectable App Layouts** — Switch anytime in **Appearance** between `Inverted Orbit`, `Classic Sunpop`, and `Original KILO`
- **Sunpop Player Styles Studio** — 5 signature Sunpop player styles, 15 theme-matched decks, custom HEX accents, **Sing Mode**, **Sunpop Lyrics**, and restored **⋮** three-dot song actions
- **15 Sunpop Android Auto Themes** — Off-screen `SunpopAaArtworkBaker`, Auto-Night `TWILIGHT_POP` switch, and widescreen `CarModeCockpitScreen`
- **Layout-Aware Navigation Tour** — Fast `175 ms` spotlight tour matching your active layout preset

### 🔊 **C++20 Split-Plane Engine, 24-Bit/96kHz Upscaler & Streaming FLAC**
Media3 `1.11.2` control plane paired with an **Oboe `1.11.2`** (16 KB ELF aligned) C++20 MixBus:
- **Canonical `kilo://track/{id}` URIs** + `PlaybackIntentGuard` + fast Android Auto `onPlaybackResumption()`
- **Bit-accurate default car audio** — Transparent bypass active by default; toggle the FatLlama-inspired 2x sinc + IST DSP upscaler on anytime for 24-bit/96kHz enhancement
- **Zero-Idle stream shutdown** — Cleanly stops and closes Oboe when paused or when the app is swiped away
- **Playlist & Queue Batch Preloading** — 3-worker parallel pipeline to preload entire playlists or queues as 24-bit FLAC for `0ms` offline Android Auto playback
- **Audio Lab & Live Art** — 10-band Parametric EQ + AutoEQ `.txt` import, Slowed+Reverb, Bad-Verse Trimmer, Mashup Deck, and 60/120fps animated Live Art canvas

### 🎵 **Native Crossfade Engine** (BitChord-Style)
True gapless transitions with a **C++/NDK native mixer** using Oboe 1.9.3.
- **Equal-power curves** — `cos/sin` for constant perceived loudness
- **Configurable 0–12s** — Off, 1s, 2s, 3s, 5s, 8s, 10s, 12s
- **Automix EQ sweep** — HPF 20Hz→350Hz on outgoing + LPF on incoming
- **Soft clipping** — `tanh()` prevents digital clipping at blend peaks
- **Lock-free ring buffers** — SPSC with atomic indices, zero allocations in hot path
- **16KB ELF aligned** — Ready for Android 15+ (`-Wl,-z,max-page-size=16384`)

### 🎧 **Hybrid Source Modes**
Choose your music source globally from **Settings → Music Discovery**:
| Mode | Behavior |
|------|----------|
| **Both (Hybrid)** | Spotify metadata + YouTube Music audio (default) |
| **Spotify Only** | Spotify catalog only — requires Premium |
| **YouTube Music Only** | YouTube Music catalog only |

Persisted in `SharedPreferences`, filtered at `HybridSourceRegistry` level.

### 🔍 **Native Spotify Browsing** (Yuma-Style)
Full Spotify catalog browsing **inside the app** — no external browser needed.
- **Home**: New Releases, Featured Playlists, Browse Categories (Genres & Moods)
- **Library**: Your Spotify Playlists with track counts, covers, expand-to-view
- **Search**: Unified search across Spotify + YouTube Music
- **Playback**: `sp_dc` cookie auth with auto token refresh

### 🌍 **Lyrics Translation**
Translate lyrics from **any language → English** via MyMemory API (free, no key).
- Toggle in **Settings → Lyrics & Karaoke**
- Automatic language detection
- Cached locally for offline viewing

### 🎨 **Modern UI/UX**
- **Glass-inspired Material3** — Dark surfaces, soft accents, artwork-led visuals
- **Animated category grid** — `LazyVerticalGrid` with smooth transitions
- **Spotify green accent** theming for native sections
- **Expand/collapse playlists** with animated track lists
- **Persistent mini-player** with queue, equalizer, sleep timer

### 🚗 **Android Auto**
Full Media3 session integration — browse, play, control from your car display.

---

## 📱 Screenshots

### Main App UI

<div align="center">

| Home | Explore Hub | Search | Library |
|:---:|:---:|:---:|:---:|
| <img src="docs/assets/screenshots/main/home_quickpicks.png" width="200" /> | <img src="docs/assets/screenshots/main/explore_hub.png" width="200" /> | <img src="docs/assets/screenshots/main/search_withfiters.png" width="200" /> | <img src="docs/assets/screenshots/main/library_unified.png" width="200" /> |

| You Page | Sing Mode | Now Playing | Settings |
|:---:|:---:|:---:|:---:|
| <img src="docs/assets/screenshots/main/you_page.png" width="200" /> | <img src="docs/assets/screenshots/main/sing_mode.png" width="200" /> | <img src="docs/assets/screenshots/main/now_playing.png" width="200" /> | <img src="docs/assets/screenshots/main/you_settings.png" width="200" /> |

</div>

### Android Auto

<div align="center">

| Home | Browse | Library | Radio |
|:---:|:---:|:---:|:---:|
| <img src="docs/assets/screenshots/auto/home.png" width="200" /> | <img src="docs/assets/screenshots/auto/browse.png" width="200" /> | <img src="docs/assets/screenshots/auto/library.png" width="200" /> | <img src="docs/assets/screenshots/auto/radio.png" width="200" /> |

| Now Playing | Split View |
|:---:|:---:|
| <img src="docs/assets/screenshots/auto/now_playing.png" width="200" /> | <img src="docs/assets/screenshots/auto/split__view.png" width="200" /> |

</div>

---

## 🏗 Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                        KILO App                              │
├─────────────────────────────────────────────────────────────┤
│  UI Layer (Compose Material3)                               │
│  ├── Home / Explore / Search / Library / Settings           │
│  └── ViewModels + StateFlow                                 │
├─────────────────────────────────────────────────────────────┤
│  Domain Layer                                               │
│  ├── Spotify (auth/, net/, models/, parser/, mapping/,      │
│  │          matching/) — CQRS-lite, GraphQL persisted       │
│  ├── HybridSourceRegistry — Provider registry + source mode │
│  └── CrossfadeOrchestrator — Transition scheduler           │
├─────────────────────────────────────────────────────────────┤
│  Playback Layer (Media3 1.6.1)                              │
│  ├── NativeCrossfadeController — Dual ExoPlayer + NDK mixer │
│  ├── BackgroundPlaybackCoordinator — Command ledger         │
│  └── MediaSessionCoordinator — Android Auto / Notifications │
├─────────────────────────────────────────────────────────────┤
│  Native Layer (C++20, NDK r27)                              │
│  ├── native_mixer.cpp — Oboe audio output + crossfade       │
│  ├── ring_buffer.h — SPSC lock-free ring buffer             │
│  ├── biquad_filter.h — HPF/LPF for Automix EQ               │
│  └── jni_bridge.cpp — JNI bindings                          │
└─────────────────────────────────────────────────────────────┘
```

---

## 🛠 Tech Stack

| Layer | Technology |
|-------|------------|
| **Language** | Kotlin 2.2.10, C++20 |
| **UI** | Jetpack Compose Material3, StateFlow |
| **Architecture** | MVVM + Clean Architecture, CQRS-lite |
| **Audio** | Media3 ExoPlayer 1.6.1, Oboe 1.9.3 (NDK) |
| **Network** | Ktor + kotlinx.serialization |
| **Auth** | Tink AES-256-GCM + Android Keystore |
| **GraphQL** | Persisted queries with auto hash invalidation |
| **DI** | Manual (no Dagger/Hilt) |
| **Build** | Gradle Kotlin DSL, AGP 9.4.1, NDK r27 |

---

## 🚀 Getting Started

### Prerequisites
- Android Studio **Ladybug | 2024.2.1+**
- JDK **21** (for AGP 9.4+)
- NDK **r27** (27.0.12077973)
- Android SDK **37** (Android 15)

### Build
```bash
# Clone
git clone https://github.com/KineticFusion/Kilo-An-Android-Auto-Music-Player.git
cd Kilo-An-Android-Auto-Music-Player

# Build debug APK
./gradlew assembleDebug

# Build release APK (requires signing config)
./gradlew assembleRelease
```

### Configuration
1. **Spotify**: Add `sp_dc` cookie via in-app login (WebView)
2. **YouTube Music**: No config needed (public endpoints)
3. **Source Mode**: Settings → Music Discovery → choose Hybrid/Spotify/YT Music

---

## 📦 Releases

Download the latest APK from [GitHub Releases](https://github.com/KineticFusion/Kilo-An-Android-Auto-Music-Player/releases/latest).

| Version | Highlights | APK Size |
|---------|------------|----------|
| **v3.5.0** | Native crossfade, Spotify browsing, source modes, 16KB aligned | ~34 MB |
| v3.4.x | Hybrid playback, lyrics, equalizer, Android Auto | ~28 MB |

---

## 🗺 Roadmap

See [ROADMAP.md](ROADMAP.md) for planned features.

### v3.6 (Next)
- [ ] **Qobuz/FLAC via QBDX** — Lossless streaming support
- [ ] **Daily Mixes / Discovery Weekly** — Auto-generated from history
- [ ] **Cross-source Smart Queue** — Manual match override
- [ ] **Equalizer DSP in Native Mixer** — Parametric EQ, limiter, compressor

### v3.7
- [ ] **Local file scanning** — MediaStore integration
- [ ] **Last.fm scrobbling** — Now playing + history sync
- [ ] **Chromecast support** — Cast to speakers/TV
- [ ] **Widget** — Glance-based home screen controls

### v4.0
- [ ] **Multi-account Spotify** — Switch accounts in-app
- [ ] **Playlist collaboration** — Shared queue editing
- [ ] **AI-powered recommendations** — Mood/activity based
- [ ] **Wear OS companion** — Wrist controls

---

## 💖 Support KILO

Kilo is 100% free and open source with zero ads or paywalls. If you enjoy using it, you can support ongoing development directly via UPI:

- **UPI ID:** `8217406252@fam`
- **Quick Pay (Mobile):** [Pay via UPI App](upi://pay?pa=8217406252@fam&pn=KILO%20Music%20Player&cu=INR)
- **Website Support Page:** [Support KILO](https://kineticfusion.github.io/Kilo-An-Android-Auto-Music-Player/#support)

---

## 🤝 Contributing

Kilo is an **educational project** shared for learning and experimentation.

1. Fork the repo
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

### Reporting Issues
Include:
- Kilo version
- Android version + device model
- Steps to reproduce
- Logcat (if crash)

**Do not post** private account details, access tokens, or copyrighted media.

---

## ⚖️ License

Kilo is released under the [GNU General Public License v3.0](LICENSE).

> **Disclaimer**: This is an independent educational project. Names and marks belonging to Spotify, YouTube, YouTube Music, Qobuz, and other services remain the property of their respective owners. Kilo is not a music hosting service and does not grant rights to third-party content. Users are responsible for ensuring they have permission to access or play any content they configure.

---

## 🙏 Acknowledgments

- **BitChord** — Crossfade algorithm reference (equal-power curve, Automix EQ)
- **Yuma Player** — Native Spotify browsing UX inspiration
- **Oboe Team** — Low-latency audio library with 16KB page support
- **MyMemory API** — Free translation service for lyrics
- **Media3 Team** — ExoPlayer & MediaSession APIs
- **Kotlin & Compose Teams** — Modern Android development

---

<div align="center">

**KILO — Your music, your vibe.**

[⬆ Back to top](#kilo)

</div>