# OpenMusic

**OpenMusic** is a fast, distraction-free music streaming app for Android that blends modern streaming convenience with a classic vinyl listening experience.

Everything is built for comfortable dark-mode listening, instant playback, synced lyrics, offline downloads, and local privacy — with no accounts required.

---

## ✨ Features

### 🎵 Now Playing & Vinyl Experience
- **Spinning Vinyl Disc:** A realistic animated turntable with micro-grooves, light reflections, adjustable speed (`33⅓ RPM` or `45 RPM`), and optional play/pause inertia physics.
- **Album Artwork Mode:** Switch anytime between the spinning Vinyl Disc and a clean full-size album cover with subtle ambient glow.
- **Smart Source Header:** Shows where your music is playing from (your playlist, album, artist, radio mix, or queue).
- **Compact Mini-Player:** Floating mini-player above the bottom bar with quick controls and smooth open/close transitions.
- **Fluid Panel Transitions:** Switch effortlessly between the disc, synced lyrics, and Up Next queue with matching animations.

### 📝 Synced Lyrics
- **4 Lyrics Providers:** Choose your preferred source — **LRCLIB**, **YouTube Music**, **SimpMusic**, or **KuGou** — with automatic fallback if a track isn't found.
- **Quick Provider Switcher:** Change lyrics providers directly from the Now Playing lyrics panel without leaving your song.
- **Smooth Line-by-Line Sync:** Crisp, real-time line highlighting with zero lag and instant **tap any line to jump** seeking.
- **Full-Screen Lyrics Mode:** Distraction-free reading with sliding long titles/artists, adjustable **font size (`80%–120%`)**, and **Keep Screen Awake** (on by default).
- **Offline Lyrics Cache:** Previously loaded lyrics are cached locally for instant replay.

### 📥 Offline Downloads & Storage
- **Offline Downloads:** Save tracks with high-resolution artwork (`1080×1080`) for listening without a connection.
- **Offline Mode:** One toggle to disable streaming and play only your downloaded library.
- **Flexible Cache Control:** Adjust the cache limit from **`128 MB` up to `8 GB`** (`128 MB`, `256 MB`, `512 MB`, `1 GB`, `2 GB`, `4 GB`, `8 GB`), with clear storage breakdowns for downloads, audio cache, artwork, and app data.
- **Safe Cache Clearing:** Clear temporary cache anytime without touching your offline downloads.

### 🧭 Home, Search & Discovery
- **Home Feed:** Time-based greeting, 1-tap **Speed Dial** grid (music only — podcasts filtered out), **Quick Picks**, **Lucky Shuffle**, **Daily Discovery**, and **Mood & Activity** filters.
- **Instant Search:** Real-time autocomplete suggestions with category filters (*All*, *Songs*, *Albums*, *Artists*, *Playlists*) and recent search history controls.
- **Moods & Genres:** Dedicated browse pages for discovering music by vibe or genre.
- **Rich Artist, Album & Playlist Pages:** Full-bleed artist banners, Artist Radio, album/single carousels, and clean track menus (*Play Next*, *Add to Queue*, *Go to Artist / Album*).

### 📚 Library & Personalization
- **On-Device Library:** Keep your liked songs, listening history, stats, and downloads directly on your phone.
- **Smart Organization:** Filter by *All*, *Playlists*, *Songs*, *Albums*, *Artists*, and *Downloads*, and sort by *Recently played*, *Most played*, or *A–Z*.
- **Quick Track Actions:** Tap the menu on any song to play next, queue it, jump to the artist or album, or inspect track info.

### 🎛️ Playback & Audio Controls
- **Background Playback:** Full lock-screen and notification controls, plus **Android Auto** support.
- **Queue Management:** Drag to reorder, swipe to remove, or tap any track to jump straight to it.
- **Smooth Transitions:** **Gapless Playback**, **Automix**, and configurable **Crossfade**.
- **Audio Shaping:** **5-band Equalizer** with presets (*Flat*, *Bass Boost*, *Vocal*, *Acoustic*, *Late Night*, *Electronic*), **Normalize Volume**, and **Mono Audio**.
- **Everyday Conveniences:** **Autoplay Radio**, **Variable Speed (`0.5×–2.0×`)**, **Sleep Timer**, and persistent shuffle/repeat modes.

### 🔒 Privacy & Data Controls
- **Private Session:** Temporarily pauses personalized listening recommendations and hides personal shelves (*Your Mix*, *Heavy Rotation*, *Similar to…*, *Daily Discovery*, and *Continue Listening*) from Home.
- **Local History Controls:** Pause or clear listening and search history anytime.
- **Content & Data Filters:** **Explicit Content** toggle, **Hide Unplayable Songs**, and **Data Saver** options for cellular streaming and downloads.
- **No Accounts, No Tracking:** Your likes, history, and settings stay on your device.

### 🎨 Themes & Appearance
Dark-only design built on a calm **`#101012` charcoal** base (plus an optional **Pure OLED `#000000`** mode), with three accent themes:

| Theme | Accent | Background |
| :--- | :--- | :--- |
| **Emerald** *(Default)* | `#10B981` | `#101012` (or `#000000` OLED) |
| **Ocean** | `#3B82F6` | `#101012` (or `#000000` OLED) |
| **Ruby** | `#F43F5E` | `#101012` (or `#000000` OLED) |

Also includes adaptive & Android 13+ monochrome launcher icons, adjustable Now Playing artwork size, compact library rows, and optional audio quality badges.

---

## 🛠️ Requirements & Building

- **Android Version:** Android 8.0 (API 26) or newer
- **Build Tools:** Android Studio, JDK 17+, Android SDK 37

```bash
# Build Debug APK
./gradlew :app:assembleDebug

# Run Unit Tests
./gradlew :innertube:testDebugUnitTest :app:testDebugUnitTest

# Build Release APK (unsigned unless keystore.properties is configured)
./gradlew :app:assembleRelease
```

---

## 📄 Open Source & Licensing

OpenMusic's original source code is licensed under the **Apache License 2.0**.
Because the app integrates `zemer-cipher` (licensed under **GPL-3.0**), distributed binaries incorporating it are subject to the terms of the **GNU General Public License v3.0**.

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full library attributions, versions, license notices, and external service disclaimers.
