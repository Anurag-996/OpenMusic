# AGENTS.md — OpenMusic

Comprehensive single-read engineering reference for **OpenMusic** (`com.openmusic.app`), written so a developer or AI coding agent can understand the entire repository, architecture, conventions, state stores, networking invariants, and release workflow in one pass.

Keep this document accurate whenever modules, dependencies, storage keys, InnerTube behavior, or CI/release workflows change.

---

## 1. Quick Facts & Tech Stack

- **App / Package:** OpenMusic — `com.openmusic.app` (`:app`), `com.openmusic.innertube` (`:innertube`)
- **Current version:** `versionName = "1.0.3"`, `versionCode = 4` (`app/build.gradle.kts`)
- **SDKs:** `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`
- **Bytecode / JDK:** `sourceCompatibility = targetCompatibility = JavaVersion.VERSION_11`; CI runs Temurin **JDK 21**
- **Gradle / AGP / Kotlin:** Gradle `9.6.0` (configuration cache enabled, `-Xmx2048m`), AGP `9.4.0`, Kotlin `2.2.10`
- **Gradle repositories** (`settings.gradle.kts`, `FAIL_ON_PROJECT_REPOS`): `google()`, `mavenCentral()`, `https://jitpack.io`
- **Architecture:** Single-activity Jetpack Compose app (`MainActivity` → `OpenMusicApp`), manual lazy service locator in `OpenMusicApplication` (**no Hilt, Koin, or Dagger**), MVVM-style `ViewModel`s where needed, `StateFlow` everywhere, dark-only custom palette (`OpenMusicTheme.colors`).
- **Release shrinking:** `isMinifyEnabled = true`, `isShrinkResources = true` on `:app` release (`isMinifyEnabled = false` on `:innertube`, exported via `consumer-rules.pro`).
- **Repository:** `https://github.com/Anurag-996/OpenMusic` (public, **SHA-256 Git object format** — see Section 14).

### Version Catalog (`gradle/libs.versions.toml` — single source of truth)

| Area | Library / Plugin | Version |
| --- | --- | --- |
| Build | AGP (`android-application`, `android-library`) | `9.4.0` |
| Build | Kotlin (`kotlin-compose`, `kotlin-serialization`) | `2.2.10` |
| Core | `androidx.core:core-ktx` | `1.19.0` |
| Lifecycle | `androidx.lifecycle:lifecycle-runtime-ktx`, `lifecycle-viewmodel-compose` | `2.11.0` |
| Activity | `androidx.activity:activity-compose` | `1.13.0` |
| Compose | `androidx.compose:compose-bom` (Material 3, UI, `material-icons-extended`) | `2026.02.01` |
| Navigation | `androidx.navigation:navigation-compose` | `2.8.8` |
| Audio | Media3 (`exoplayer`, `session`, `ui`, `datasource-okhttp`) | `1.5.1` |
| Networking | `com.squareup.okhttp3:okhttp`, `logging-interceptor` | `4.12.0` |
| JSON | `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.7.3` |
| Async | `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-android` | `1.9.0` |
| Images | `io.coil-kt:coil-compose` | `2.7.0` |
| Glass dock | `dev.chrisbanes.haze:haze` | `1.6.10` |
| Logging | `com.jakewharton.timber:timber` | `5.0.1` |
| Cipher | `com.github.ZemerTeam:zemer-cipher` (in `app/build.gradle.kts`, JitPack) | `55ef918b75d4dc3caaaaba7dfbc5b313c90e29a6` (**full 40-char SHA required**) |
| Testing | `junit:junit` `4.13.2`, `androidx.test.ext:junit` `1.3.0`, `espresso-core` `3.7.0` | — |

---

## 2. High-Level Architecture

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Screens, MiniPlayer, NowPlayingSheet)"]
    Nav["OpenMusicApp + Screen NavHost"]
    App["OpenMusicApplication (Lazy Service Locator)"]
    Repo["DefaultMusicRepository + ModelMapper"]
    IT["InnerTubeClient (:innertube)"]
    Net["NetworkClientProvider + ResilientDns"]
    Play["PlaybackManager + ExoPlayer + MonoAudioProcessor"]
    Svc["OpenMusicPlaybackService (MediaLibraryService + AndroidAutoLibrary)"]
    Stream["StreamResolver + YouTubeChunkedDataSource (512 KiB Range)"]
    Cipher["ZemerCipherService (ZemerCipher + PoTokenGenerator)"]
    DL["OfflineDownloadManager (filesDir/offline_downloads)"]
    Lyrics["LyricsRepository (LRCLIB, YouTube Music, SimpMusic, KuGou)"]
    Stores["SharedPreferences & Disk Caches (AppSettings, Theme, Player, Likes, History, HomeFeedCache)"]
    Upd["AppUpdateChecker (GitHub Releases API)"]

    UI --> Nav
    Nav --> App
    UI --> Repo
    UI --> Play
    UI --> DL
    UI --> Lyrics
    UI --> Stores
    UI --> Upd
    Repo --> IT
    IT --> Net
    Play --> Stream
    Play --> DL
    Play --> Svc
    Svc --> Play
    Stream --> IT
    Stream --> Cipher
    Stream --> Net
    DL --> Stream
    DL --> Net
    Lyrics --> IT
    Lyrics --> Net
    Upd --> Net
```

### Core Design Principles
1. **Decoupled InnerTube layer:** `:innertube` owns YouTube Music HTTP/JSON DTOs and parsers. `:app` maps DTOs to `@Serializable` domain models (`Song`, `Album`, `Artist`, `Playlist`, `HomeSection`, `HomeChip`, `MoodGenreItem`) via `ModelMapper.kt`.
2. **Manual DI:** All singletons live as `by lazy` properties on `OpenMusicApplication`. Do not introduce Hilt/Koin unless explicitly requested.
3. **Resilient anonymous playback:** Playback isolates its own `visitorData` from browse/search, tries multiple client personas (`VISIONOS` first to avoid web cipher/PoToken overhead), probes candidate URLs with byte-range requests before handing them to ExoPlayer, and slices unbounded reads into 512 KiB HTTP `Range` chunks.
4. **Offline separation:** Downloaded audio lives under `filesDir/offline_downloads` and cached lyrics under `filesDir/lyrics_cache` — completely separate from `cacheDir` so "Clear Cache" never deletes downloads or saved lyrics.
5. **Recomposition discipline:** `OpenMusicApp` observes only `currentSong?.id` rather than the full `PlaybackStatus` (which ticks twice a second) so scroll containers never recompose unnecessarily.
6. **Dark-only cohesive styling:** Always read colors from `OpenMusicTheme.colors` instead of hardcoding accent colors or light backgrounds.

---

## 3. Complete Repository & Source File Map

```text
OpenMusic/
├── AGENTS.md                                  # This guide
├── README.md                                  # Feature-focused public overview
├── THIRD_PARTY_NOTICES.md                     # Dependency & license attributions
├── build.gradle.kts                           # Root Gradle file
├── settings.gradle.kts                        # Declares :app and :innertube, JitPack repo
├── gradle.properties                          # -Xmx2048m, configuration cache, official style
├── gradlew / gradlew.bat
├── .gitignore                                 # Ignores build/, .gradle/, local.properties, keystore.properties, *.jks/*.keystore/*.p12
├── .github/workflows/build-and-release.yml    # SHA-256 checkout, tests, signing, APK + mapping artifacts, GH Release
├── gradle/
│   ├── libs.versions.toml                     # Version catalog
│   ├── gradle-daemon-jvm.properties
│   └── wrapper/gradle-wrapper.properties      # Gradle 9.6.0
├── innertube/
│   ├── build.gradle.kts                       # Android library, minSdk 26, compileSdk 37, buildConfig=true
│   ├── consumer-rules.pro                     # Exports kotlinx.serialization keep rules to :app
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/AndroidManifest.xml
│       ├── main/kotlin/com/openmusic/innertube/
│       │   ├── client/
│       │   │   ├── InnerTubeClient.kt         # HTTP POST endpoints, sw.js_data bootstrap, visitorData, search retry
│       │   │   └── YouTubeClientConfig.kt     # 12 client personas (WEB_REMIX, VISIONOS, ANDROID_VR, etc.)
│       │   ├── model/
│       │   │   ├── BrowseModel.kt             # Browse/home/mood/chip DTOs
│       │   │   ├── ContextModel.kt            # InnerTubeContext, ClientInfo, UserInfo
│       │   │   ├── MediaEntities.kt           # Song/Album/Artist/Playlist/Lyrics/Search DTOs
│       │   │   ├── PlayerModel.kt             # PlayerRequestBody & PlayerResponse DTOs
│       │   │   └── SearchFilter.kt            # @JvmInline value class of InnerTube search filter params
│       │   ├── network/
│       │   │   ├── NetworkClientProvider.kt   # Shared OkHttpClient, ConnectionPool, debug-only logging interceptor
│       │   │   └── dns/
│       │   │       ├── DnsCache.kt            # Thread-safe TTL DNS cache
│       │   │       ├── DnsResolver.kt         # Resolver interface
│       │   │       ├── DohDnsResolver.kt      # IP-only Cloudflare/Google DoH fallback
│       │   │       ├── ResilientDns.kt        # Single-flight cache -> System -> UDP -> DoH chain
│       │   │       ├── SystemDnsResolver.kt   # Android getaddrinfo
│       │   │       └── UdpDnsResolver.kt      # RFC 1035 UDP to 1.1.1.1, 8.8.8.8, 9.9.9.9
│       │   └── parser/
│       │       ├── BrowseParser.kt            # Home shelves, chips, mood/genre categories, album/artist/playlist
│       │       ├── JsonParsing.kt             # Null-safe JSON helpers (safe casts, text/thumbnail extraction)
│       │       ├── MediaItemParser.kt         # List/card item renderers into typed media items
│       │       ├── PlaybackParser.kt          # /next queue and lyrics browseId / timedLyricsData
│       │       ├── ResponseParser.kt          # Facade delegating to Browse/Search/Playback parsers
│       │       └── SearchParser.kt            # Search summary, filtered tabs, continuations, top cards
│       └── test/kotlin/com/openmusic/innertube/
│           ├── client/InnerTubeClientTest.kt
│           └── parser/{BrowseParserTest,PlaybackParserTest,ResponseParserSearchTest}.kt
└── app/
    ├── build.gradle.kts                       # Signing config loader, versionCode/versionName, R8, deps
    ├── proguard-rules.pro                     # Keep rules for serialization, Zemer, JavascriptInterface, Media3 service
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml            # Permissions, MainActivity, OpenMusicPlaybackService, Auto metadata
        │   ├── ic_launcher-playstore.png      # 512x512 store icon
        │   ├── res/
        │   │   ├── drawable-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_stat_openmusic.png  # Pure-white transparent notification icon
        │   │   ├── drawable-nodpi/openmusic_logo_mark.png                           # Logo mark for About & Update dialog
        │   │   ├── mipmap-*/                  # Adaptive launcher icon (#101012 bg, transparent foreground, monochrome)
        │   │   └── xml/{automotive_app_desc,backup_rules,data_extraction_rules}.xml
        │   └── java/com/openmusic/app/
        │       ├── OpenMusicApplication.kt    # Manual lazy DI root, Timber (debug), Zemer prewarm, Coil ImageLoader
        │       ├── MainActivity.kt            # Edge-to-edge dark bars, phone-only portrait lock, POST_NOTIFICATIONS, onStop pause
        │       ├── navigation/Screen.kt       # Sealed routes for all destinations + createRoute helpers
        │       ├── network/
        │       │   ├── NetworkAliases.kt      # Type aliases / bridges to :innertube network layer
        │       │   └── NetworkStateMonitor.kt # Connectivity callback flushing ResilientDns cache on switch
        │       ├── domain/model/DomainModels.kt
        │       ├── repository/MusicRepository.kt
        │       ├── util/ImageUtils.kt         # Thumbnail resizing helpers (.resize)
        │       ├── data/
        │       │   ├── mapper/ModelMapper.kt  # :innertube DTO -> domain model mapper
        │       │   ├── download/OfflineDownloadManager.kt
        │       │   ├── lyrics/LyricsRepository.kt
        │       │   ├── history/{LikedSongsManager,ListeningHistoryManager,SearchHistoryManager}.kt
        │       │   ├── settings/{AppSettings,DownloadSettings,NowPlayingArtworkStyle,PlayerSettings,ThemeSettings}.kt
        │       │   └── update/AppUpdateChecker.kt
        │       ├── playback/
        │       │   ├── MonoAudioProcessor.kt  # AudioProcessor downmixing stereo -> mono when enabled
        │       │   ├── PlaybackManager.kt     # ExoPlayer owner, queue, shuffle/repeat, crossfade/EQ/loudness, stream error recovery
        │       │   ├── cipher/{CipherService,ZemerCipherService}.kt
        │       │   ├── stream/{StreamInfo,StreamResolver,YouTubeChunkedDataSource}.kt
        │       │   └── service/{OpenMusicPlaybackService,AndroidAutoLibrary}.kt
        │       └── ui/
        │           ├── OpenMusicApp.kt        # Root scaffold, NavHost, BottomNavBar, MiniPlayer, NowPlayingSheet, SongMenuSheet
        │           ├── theme/{DesignTokens,Palettes,Theme,ThemePalette,Type}.kt
        │           ├── component/{ArtistPicker,BottomNavBar,ExplicitBadge,LoadingSkeleton,MediaCard,MiniPlayer,MoodGenreCard,SongItemRow,SongMenuSheet}.kt
        │           └── screen/
        │               ├── home/{HomeFeedBuilder,HomeFeedCache,HomeFeedModels,HomeRecommendationEngine,HomeRecommendations,HomeScreen,HomeShelves,HomeSpeedDial,HomeViewModel}.kt
        │               ├── search/{SearchResultViews,SearchScreen,SearchViewModel}.kt
        │               ├── player/{AlbumArtworkView,NowPlayingScreen,NowPlayingSheet,QueueScreen,VinylRecordView}.kt
        │               ├── content/{AlbumScreen,ArtistScreen,DetailComponents,LyricsScreen,PlaylistScreen}.kt
        │               ├── library/{DownloadsScreen,LibraryComponents,LibraryModels,LibraryScreen,LikedSongsScreen}.kt
        │               ├── mood/{GenresScreen,MoodCategoryScreen,MoodsAndGenresScreen,MoodsScreen}.kt
        │               └── settings/{SettingsAppearanceScreen,SettingsAudioScreens,SettingsComponents,SettingsDetailScreens,SettingsScreen,SettingsSheets}.kt
        └── test/java/com/openmusic/app/       # 18 JVM unit test suites (see Section 12)
```

---

## 4. Dependency Wiring (`OpenMusicApplication.kt`)

No DI framework is used. Access singletons via `OpenMusicApplication.instance` (or `(application as OpenMusicApplication)` inside `MainActivity` / `OpenMusicPlaybackService`):

| Property | Type | Construction / Notes |
| --- | --- | --- |
| `networkStateMonitor` | `NetworkStateMonitor` | Monitors Wi-Fi ↔ Cellular transitions, invalidates `ResilientDns` cache |
| `innerTubeClient` | `InnerTubeClient` | Uses `NetworkClientProvider.sharedOkHttpClient` and lenient `Json` |
| `cipherService` | `CipherService` | `ZemerCipherService()` wrapping `ZemerCipher` + `PoTokenGenerator` |
| `streamResolver` | `StreamResolver` | `(innerTubeClient, cipherService)` |
| `musicRepository` | `MusicRepository` | `DefaultMusicRepository(innerTubeClient, cacheDir/artist_preview_cache_v1.json)` |
| `homeFeedCache` | `HomeFeedCache` | `internal val`, backed by `cacheDir/home_feed_cache_v1.json` (30-min TTL) |
| `downloadSettings` | `DownloadSettings` | Prefs `download_settings` |
| `appSettings` | `AppSettings` | Prefs `openmusic_app_settings` |
| `offlineDownloadManager` | `OfflineDownloadManager` | Uses `streamResolver`, `innerTubeClient.okHttpClient`, `appSettings`, `downloadSettings` |
| `playbackManager` | `PlaybackManager` | Uses `context`, `streamResolver`, `innerTubeClient.okHttpClient`, `musicRepository`, `offlineDownloadManager` |
| `listeningHistoryManager` | `ListeningHistoryManager` | Prefs `openmusic_listening_history` |
| `likedSongsManager` | `LikedSongsManager` | Prefs `openmusic_likes_prefs` |
| `searchHistoryManager` | `SearchHistoryManager` | Prefs `openmusic_search_history` |
| `themeSettings` | `ThemeSettings` | Prefs `appearance_settings` |
| `lyricsRepository` | `LyricsRepository` | Uses `context`, `innerTubeClient.okHttpClient`, `innerTubeClient`, `appSettings` |

### `onCreate()` Startup Sequence
1. Stores `instance = this`.
2. Plants `Timber.DebugTree()` **only if `BuildConfig.DEBUG` is true**.
3. Launches on `Dispatchers.IO`: `ZemerCipher.initialize(this, debugLogging = BuildConfig.DEBUG)` followed by `cipherService.prewarm()` (catches and logs errors without crashing startup).
4. Calls `listeningHistoryManager.startObserving(playbackManager, CoroutineScope(Dispatchers.IO + SupervisorJob()))`.
5. Calls `networkStateMonitor.start()`.

### Shared Coil `ImageLoader` (`newImageLoader()`)
- Shares `NetworkClientProvider.sharedOkHttpClient` (inherits `ResilientDns` and connection pool).
- Disk cache at `cacheDir/image_cache`, max size from `appSettings.cacheLimitBytes()`.
- `respectCacheHeaders(false)` and `crossfade(true)`.

---

## 5. `:innertube` Module Deep Dive

### 5.1 Client Personas (`YouTubeClientConfig.kt`)

| Config | `clientName` | `clientId` | `clientVersion` | `clientScreen` | `platform` | `apiBaseUrl` | PoToken | PlaybackCtx | Web Transforms | Login Supported |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `WEB_REMIX` | `WEB_REMIX` | `67` | `1.20261213.16.00` (updated live via `sw.js_data`) | `WATCH` (sent on `player()` only) | `DESKTOP` | `music.youtube.com/youtubei/v1` | yes | yes | yes | yes |
| `WEB` | `WEB` | `1` | `2.20260210.01.00` | `WATCH` | `DESKTOP` | `www.youtube.com/youtubei/v1` | yes | yes | yes | yes |
| `MWEB` | `MWEB` | `2` | `2.20260210.01.00` | `WATCH` | `MOBILE` | `m.youtube.com/youtubei/v1` | yes | yes | yes | yes |
| `ANDROID_MUSIC` | `ANDROID_MUSIC` | `21` | `7.21.50` | `null` | `MOBILE` | `music.youtube.com/youtubei/v1` | no | no | no | no |
| `ANDROID_VR` | `ANDROID_VR` | `28` | `1.71.26` | `null` | `MOBILE` | `www.youtube.com/youtubei/v1` | no | no | no | no |
| `IOS` | `IOS` | `5` | `21.26.4` | `null` | `MOBILE` | `www.youtube.com/youtubei/v1` | no | no | no | no |
| `TVHTML5` | `TVHTML5` | `7` | `7.20250319.10.00` | `WATCH` | `TV` | `www.youtube.com/youtubei/v1` | yes | yes | yes | yes |
| `VISIONOS` | `VISIONOS` | `101` | `1.02` | `null` | `DESKTOP` | `www.youtube.com/youtubei/v1` | no | no | no | no |
| `VISIONOS_1_03` | `VISIONOS` | `101` | `1.03` | `null` | `DESKTOP` | `www.youtube.com/youtubei/v1` | no | no | no | no |
| `VISIONOS_1_01` | `VISIONOS` | `101` | `1.01` | `null` | `DESKTOP` | `www.youtube.com/youtubei/v1` | no | no | no | no |
| `WEB_CREATOR` | `WEB_CREATOR` | `62` | `1.20260210.01.00` | `null` | `DESKTOP` | `studio.youtube.com/youtubei/v1` | yes | yes | yes | yes (`loginRequired = true`) |
| `TVHTML5_SIMPLY` | `TVHTML5_SIMPLY` | `75` | `1.0` | `null` | `TV` | `www.youtube.com/youtubei/v1` | yes | yes | yes | no |

### 5.2 `InnerTubeClient.kt` Behavior & Invariants
- Base URL: `https://music.youtube.com/youtubei/v1` (`$baseUrl/$endpoint?prettyPrint=false`), `User-Agent`, `Content-Type: application/json`, `X-YouTube-Client-Name`, `X-YouTube-Client-Version`, `X-Goog-Api-Format-Version: 1`, `Accept-Language`, optional `Referer`, `Origin` + `X-Origin`, `X-Goog-Visitor-Id`, and `Cookie` (only when `clientConfig.loginSupported`).
- Locale defaults automatically from `Locale.getDefault()` (`localeCountry` 2-letter uppercase fallback `"US"`, `localeLanguage` lowercase fallback `"en"`).
- **`sw.js_data` bootstrap (`fetchVisitorDataFromSwJs`):**
  - Sends `GET https://music.youtube.com/sw.js_data` with `WEB_REMIX` `User-Agent`, `Accept-Language`, and `Referer: https://music.youtube.com/`.
  - `parseSwJsData(rawBody)` strips the XSSI `)]}'` prefix, parses the JSON array structurally (no fragile regex):
    - `payload = root[0][2]`
    - `clientInfo = payload[0][0]`
    - `visitorData = clientInfo[13]` (fallback `payload[6]`)
    - `webRemixClientVersion = clientInfo[16]` (if starting with `"1."`)
  - Both `buildContext()` and `buildRequest()` use `effectiveClientVersion()` so the JSON context and `X-YouTube-Client-Version` header always match.
  - If `sw.js_data` fails, `fetchFreshVisitorData()` falls back to `POST visitor_id`.
- **`visitorData` isolation:** `fetchFreshVisitorData()` only sets `this.visitorData` if it was previously `null`. That way `StreamResolver` can rotate/fetch playback tokens without clobbering active browse/search sessions.
- **`clientScreen = "WATCH"` rule:** `buildContext(..., includeClientScreen: Boolean = false)` defaults to `false`. Only `player()` passes `includeClientScreen = true`. Non-player calls (`search`, `searchSuggestions`, `browse`, `album`, `artist`, `playlist`, `next`, `homeChips`, `homeWithChips`, `moodsAndGenres`, `lyrics`, `visitor_id`) omit `clientScreen`.
- **`search()` `HTTP 403` single retry:**
  1. Calls `ensureVisitorData()`.
  2. Executes `executeSearchPost(..., visitorDataOverride = initialVisitor)`.
  3. On `IOException` whose message starts with `"HTTP 403 on search"`, calls `fetchFreshVisitorData()`. If a different non-null token is returned, retries `executeSearchPost` once with `visitorDataOverride = freshVisitor`. Only updates `this.visitorData = freshVisitor` if the retry succeeds.
- **Endpoints:**
  - `player(videoId, playlistId, clientConfig, signatureTimestamp, webPlayerPot, visitorDataOverride)` — skips `visitorData` on native mobile clients (`!usePlaybackContext && platform == "MOBILE"`).
  - `search(query, params, continuation)` — `parseSearch` or `parseSearchContinuation`.
  - `searchSuggestions(input)` — `music/get_search_suggestions` (extracts distinct `"query"` strings).
  - `browse(browseId = "FEmusic_home", params)`, `homeChips()`, `homeWithChips()` (preferred: single `FEmusic_home` call returning sections + chips).
  - `album(browseId)`, `artist(browseId)`, `playlist(browseId)` (maps `parseAlbumOrPlaylist`).
  - `next(videoId, playlistId)` — defaults `playlistId` to `"RDAMVM$videoId"`.
  - `lyrics(browseId)` — tries `ANDROID_MUSIC` first (returns time-synced `timedLyricsData` without `visitorData`), then falls back to `WEB_REMIX`, preferring whichever returns synced lyrics.
  - `lyricsForVideo(videoId)` — resolves `MPLYt_...` browse ID from `/next` then calls `lyrics(browseId)`.
  - `moodsAndGenres()` — `FEmusic_moods_and_genres`.
- **Exception handling:** Always rethrow `CancellationException` inside `runCatching { ... }.onFailure` blocks when catching broad exceptions.
- **Null-safe parsing rule:** In `JsonParsing.kt`, `SearchParser.kt`, and sibling parsers, always use safe casts (`as? JsonObject`, `as? JsonArray`, `as? JsonPrimitive`) rather than throwing `.jsonObject` / `.jsonArray` / `.jsonPrimitive`.

### 5.3 `SearchFilter` Params (`model/SearchFilter.kt`)

| Constant | InnerTube `params` token | Used by UI Chip |
| --- | --- | --- |
| `FILTER_SONG` | `EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D` | `Songs` |
| `FILTER_VIDEO` | `EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D` | `Videos` |
| `FILTER_ALBUM` | `EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D` | `Albums` |
| `FILTER_ARTIST` | `EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D` | `Artists` |
| `FILTER_COMMUNITY_PLAYLIST` | `EgeKAQQoAEABagoQAxAEEAoQCRAF` | `Playlists` |
| `FILTER_FEATURED_PLAYLIST` | `EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D` | — |
| `FILTER_PODCAST` | `EgWKAQJQAWoKEAkQChAFEAMQBA%3D%3D` | — |
| `FILTER_EPISODE` | `EgWKAQJYAWoKEAkQChAFEAMQBA%3D%3D` | — |

*(The `All` chip passes `params = null`.)*

### 5.4 Networking & Resilient DNS (`network/`)
- `NetworkClientProvider.sharedConnectionPool`: `ConnectionPool(10, 5, TimeUnit.MINUTES)`
- `NetworkClientProvider.sharedOkHttpClient`: `connectTimeout = 15s`, `readTimeout = 20s`, `writeTimeout = 15s`, `retryOnConnectionFailure(true)`, default `User-Agent` injector (`USER_AGENT_WEB` if absent).
- `HttpLoggingInterceptor(Level.BASIC)` attached **only when `com.openmusic.innertube.BuildConfig.DEBUG` is true** and `Timber.treeCount > 0` (completely stripped by R8 in release).
- `ResilientDns.lookup(hostname)` execution order:
  1. Thread-safe memory `DnsCache` lookup.
  2. Single-flight deduplication (`inFlight: ConcurrentHashMap<String, CompletableFuture<...>>`) to prevent lookup storms.
  3. `SystemDnsResolver` (Android `getaddrinfo`).
  4. `UdpDnsResolver` (RFC 1035 UDP to `1.1.1.1`, `8.8.8.8`, `9.9.9.9`).
  5. `DohDnsResolver` (IP-only Cloudflare/Google DoH — never bypasses TLS validation, never hardcodes YouTube IPs).
  6. Flushed on network transitions by `NetworkStateMonitor`.

---

## 6. Playback, Cipher, Streaming & Android Auto

### 6.1 `StreamResolver.kt`
- **Candidate client order:**
  1. `VISIONOS` (`1.02`)
  2. `VISIONOS_1_03` (`1.03`)
  3. `VISIONOS_1_01` (`1.01`)
  4. `WEB_REMIX`
  5. `ANDROID_VR`
  6. `WEB_CREATOR` (skipped unless `innerTubeClient.authCookie` is non-blank)
  7. `TVHTML5_SIMPLY`
- Tracks `preferredWorkingClient` and per-`videoId` `streamClientFailures` with a **5-minute TTL** (`STREAM_CLIENT_FAILURE_TTL_MS`).
- Sorts eligible clients: `(0)` preferred & unfailed → `(1)` unfailed → `(2)` previously failed (or excluded when `excludeFailed = true`).
- **Constants:**
  - `DEFAULT_STREAM_TTL_SECONDS = 21600` (6 hours)
  - `FREE_WINDOW_PROBE_OFFSET = 1_048_576L` (1 MiB GoogleVideo PoToken cutoff probe, 1 KB read)
  - `DEEP_WINDOW_PROBE_OFFSET = 1_572_864L` (1.5 MiB probe, 1 KB read)
  - `VISITOR_ROTATION_COOLDOWN_MS = 15_000L`
  - Dedicated `probeHttpClient` with `callTimeout = 6s`.
- **Isolated `visitorData`:** `getOrFetchPlaybackVisitorData()` calls `innerTubeClient.fetchFreshVisitorData()` and stores it in `playbackVisitorData` (never overwrites browse/search tokens). `rotatePlaybackVisitorData(staleValue)` serializes rotation with a `Mutex`, respects the 15s cooldown, clears client failures, and resets `preferredWorkingClient`.
- **Self-healing:** Uses `CipherService` only for clients needing STS/PoTokens/transforms (`usePlaybackContext`, `useWebPoTokens`, `useWebUrlTransforms`). Probes stream URLs with byte-range `GET` before ExoPlayer sees them, and triggers `refreshAfterStreamRejection()` + retry once if all clients fail.

### 6.2 `ZemerCipherService.kt` (`CipherService`)
- Wraps `com.zemer.cipher.CipherDeobfuscator`, `PlayerConfigStore`, and `PoTokenGenerator`.
- Methods: `getSignatureTimestamp()`, `deobfuscateStreamUrl(signatureCipher, videoId)`, `transformNParam(streamUrl)`, `getPoTokens(videoId, sessionId)`, `prewarm()`, `refreshAfterStreamRejection()`, `lastUsedPlayerHash`.
- Always keeps `CancellationException` propagating.

### 6.3 `YouTubeChunkedDataSource.kt`
- Wraps upstream Media3 `DataSource` and slices unbounded reads into **`DEFAULT_CHUNK_SIZE_BYTES = 512 KiB`** HTTP `Range: bytes=start-end` requests.
- Avoids GoogleVideo CDN `HTTP 403 Forbidden` responses on un-ranged full-file `GET`s for web clients (`WEB_REMIX` / `WEB`).
- Reused by `OfflineDownloadManager` so downloads behave identically to streaming.

### 6.4 `OpenMusicPlaybackService.kt` & `AndroidAutoLibrary.kt`
- Foreground `MediaLibraryService` (`foregroundServiceType="mediaPlayback"`, `stopWithTask="false"`).
- Notification channel: `CHANNEL_ID = "openmusic_playback_channel"`, fixed `NOTIFICATION_ID = 1001`.
- Service actions: `ACTION_START_FOREGROUND`, `ACTION_REFRESH_LOCK_SCREEN`.
- Custom `SessionCommand`s (Android Auto / media controls): `ACTION_TOGGLE_LIKE`, `ACTION_TOGGLE_SHUFFLE`, `ACTION_CYCLE_REPEAT`.
- Wraps `playbackManager.exoPlayer` in a `ForwardingPlayer` so `seekToNext`, `seekToPrevious`, `setRepeatMode`, and `setShuffleModeEnabled` route directly through `PlaybackManager`'s custom queue logic.
- `AndroidAutoLibrary`:
  - Root ID: `"aa_root"`.
  - Song media IDs: `"song:<tab>:<songId>"`; collections: `"album:<browseId>"` / `"playlist:<browseId>"`.
  - Filters out non-music sections (`episode`, `podcast`, `music video`, `video chart`) and provides centered-square crop helpers for 16:9 `i.ytimg.com` thumbnails.
- Manifest auto metadata: `res/xml/automotive_app_desc.xml`.

### 6.5 `MainActivity.kt` Lifecycle Rules
- Calls `requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT` **only when `resources.configuration.smallestScreenWidthDp < 600`**; otherwise `SCREEN_ORIENTATION_UNSPECIFIED` (tablets/unfolded foldables rotate freely per Android 16+ / `targetSdk = 37`).
- Calls `enableEdgeToEdge` with `SystemBarStyle.dark(TRANSPARENT)` for both status and navigation bars.
- Requests `POST_NOTIFICATIONS` on API 33+ (`Build.VERSION_CODES.TIRAMISU`).
- In `onStop()`: pauses playback when `!isChangingConfigurations && !AppSettings.isBackgroundPlaybackEnabled(this)`.

---

## 7. Domain Models, Repository & Caching

### 7.1 `DomainModels.kt`
All catalog entities are `@Serializable`:
- `Song(id, title, artists, album, durationSeconds, durationText, artworkUrl, isLiked, isExplicit)` — computed `artistNames` joins valid names or parses `" - "` / `" by "` from `title`, falling back to `"Various Artists"`.
- `ArtistRef(id, name)`, `AlbumRef(id, title)`.
- `Album(id, title, artists, year, artworkUrl, trackCount, songs)`.
- `Artist(id, name, artworkUrl, subscribers, description, monthlyListeners, sections, topSongs, albums)`.
- `Playlist(id, title, author, trackCount, artworkUrl, songs)`.
- `HomeSection(title, songs, albums, playlists, artists)`, `HomeChip(title, params)`, `MoodGenreItem(title, stripeColor, browseId, params)`.
- Playback enums & snapshot: `RepeatMode { OFF, ALL, ONE }`, `PlayerState { IDLE, BUFFERING, READY, ENDED }`, `PlaybackStatus(..., streamQualityBadge, playbackSource)`.

### 7.2 `MusicRepository.kt` (`DefaultMusicRepository`)
- Key methods: `getHomeSections(params)`, `getHomeChips()`, `getHomeSectionsAndChips()` (single `FEmusic_home` call), `getMoodAndGenres()`, `getMoodCategorySections(params)`, `getPodcastsSections()`, `search(query)`, `searchAll(query)`, `searchWithFilter(query, filter)`, `searchMore(query, filter, continuation)`, `resolveArtistId(artistName)`, `resolveArtistPreview(artist)`, `cachedArtistPreview(artist)`, `resolveSongDuration(videoId)`, `getSearchSuggestions(input)`, plus album/artist/playlist/related methods.
- Artist preview cache stored at `cacheDir/artist_preview_cache_v1.json`.
- `SearchResultData` carries `query`, `songs`, `videos`, `albums`, `artists`, `playlists`, `topSong`, `topArtist`, `topAlbum`, `topPlaylist`, `continuation`.

### 7.3 Home Feed & Caching (`ui/screen/home/`)
- `HomeFeedCache`: JSON file at `cacheDir/home_feed_cache_v1.json`, **`HOME_FEED_CACHE_TTL_MS = 30 min`**. Stores `chips`, `catalogSections`, `recommendedShelves`, `relatedSongs`, `contrastSongs`, `secondaryRelatedSongs`, and `lastSeedSongId` for instant cold-start rendering.
- `HomeRecommendations.kt` / `HomeRecommendationEngine.kt`: builds personalized shelves ("Because You Listened To", "Because You Love", etc.) from recent seed tracks, artist searches, and fallback charts (respects explicit/unplayable filters).

### 7.4 Search (`ui/screen/search/SearchViewModel.kt`)
- Chips: `ALL` (`null`), `SONGS` (`FILTER_SONG`), `VIDEOS` (`FILTER_VIDEO`), `ALBUMS` (`FILTER_ALBUM`), `ARTISTS` (`FILTER_ARTIST`), `PLAYLISTS` (`FILTER_COMMUNITY_PLAYLIST`).
- Debounced suggestions (300 ms; immediate on `insertQuery`).
- Each non-`ALL` chip triggers its own filtered API call and caches the result in `filterPages`; `loadMore()` paginates via `continuation`.
- Respects `offlineMode`, `allowExplicit`, and `hideUnplayable`.
- `formatSearchError(error)`: if message starts with `"HTTP "` and contains `":"`, returns only the substring before `":"` (e.g. `"HTTP 403 on search"`) so HTML bodies are never shown in the UI; otherwise truncates to 120 chars.

---

## 8. Offline Downloads, Lyrics & App Updates

### 8.1 `OfflineDownloadManager.kt`
- Audio files saved under `filesDir/offline_downloads` (index prefs: `openmusic_downloads_prefs`).
- Uses 512 KiB chunked `Range` downloads mirroring `YouTubeChunkedDataSource` to avoid CDN 403s.
- Extensions from MIME: `m4a` (`mp4`/`m4a`/`aac`), `webm` (`webm`/`opus`), else `audio`.
- Cellular guard: `shouldBlockDownloadForCellular(downloadUsingCellular, isMetered)`.
- Sort modes (`DownloadsSort`): `RECENT`, `TITLE`, `ARTIST`, `SIZE`.
- Pure testable helpers: `sanitizeDownloadFileId`, `audioExtensionForMime`, `shouldBlockDownloadForCellular`, `applyDownloadSave`, `applyDownloadRemove`, `sortDownloadedRecords`.

### 8.2 `LyricsRepository.kt`
- Disk cache: `filesDir/lyrics_cache` (plus in-memory `ConcurrentHashMap<String, LyricsResult>`).
- Dedicated `OkHttpClient` derived from `baseHttpClient` with tighter timeouts (`6s` connect / `8s` read).
- Providers (`LyricsProvider`): `LRCLIB` (`"lrclib"`, default), `SIMP_MUSIC` (`"simpmusic"`), `KUGOU` (`"kugou"`), `YOUTUBE_MUSIC` (`"youtube_music"`).
- Default fallback order after user's preferred provider: `LRCLIB → YOUTUBE_MUSIC → SIMP_MUSIC → KUGOU` (deduplicated).
- Pure testable helpers: `sanitizeLyricsCacheKey`, `cleanTrackTitleForLyrics`, `providerAttemptOrder`, `parseLrcLyrics` (supports `[mm:ss.xx]`, `[mm:ss:xxx]`, `[offset:N]`, ignores metadata tags), `findActiveLyricIndex` (binary search).

### 8.3 `AppUpdateChecker.kt`
- Queries `GET https://api.github.com/repos/Anurag-996/OpenMusic/releases/latest` with `Accept: application/vnd.github+json` and `User-Agent: OpenMusic/$currentVersion`.
- `UpdateCheckResult`: `UpToDate`, `UpdateAvailable(AppUpdateInfo)`, `NoReleasesYet`, `Error`.
- Ignores `draft`, `prerelease`, and blank tags; returns `NoReleasesYet` on `HTTP 404`.
- `selectApkAsset()` prefers signed `.apk` assets (excluding filenames containing `"unsigned"`), falling back to any `.apk` and then `html_url` (`RELEASES_PAGE_URL`).
- Semantic version comparison strips leading `v`/`V` and ignores `-prerelease`/`+build` suffixes.
- Zero extra install permissions — **Download** opens the APK asset URL and **Changelog** opens the GitHub release page in the user's browser.

---

## 9. Persistence, `SharedPreferences` & Disk Storage Map

### `SharedPreferences` Files
| File Name | Owner Class | Key Highlights |
| --- | --- | --- |
| `openmusic_app_settings` | `AppSettings` | Data Saver (`ds_*`), Playback/EQ (`pb_*`, `eq_preset`, `eq_bands`), Lyrics (`pb_lyrics_provider`, `ly_keep_awake`, `ly_font_percent` 80–120 step 5), Quality (`aq_wifi`, `aq_cell`, `aq_auto`, `aq_dl_cell`), Storage (`st_limit_idx_v2`, legacy `st_limit_idx`, `st_offline`), Explicit (`ex_allow`, `ex_hide`), Devices (`dev_name`, `dev_local`, `dev_bg`, `dev_lock`), Car Mode (`car_auto`, `car_awake`, `car_touch`), Notifications (`no_*`), Privacy (`pr_private`, `pr_personalized`) |
| `appearance_settings` | `ThemeSettings` | `selected_theme`, `now_playing_artwork_style`, `pure_oled_black`, `subtle_artwork_glow`, `compact_library_rows`, `vinyl_rpm_45`, `spin_inertia_physics`, `show_audio_quality_badges`, `main_player_artwork_percent` (85–115 step 5, default 100) |
| `player_settings` | `PlayerSettings` | `autoplay_enabled`, `playback_speed` (0.5–2.0), `remember_modes`, `stop_on_task_clear`, `shuffle_enabled`, `repeat_mode` |
| `download_settings` | `DownloadSettings` | `download_quality` (`HIGH` / `MEDIUM` / `LOW`, default `HIGH`) |
| `openmusic_likes_prefs` | `LikedSongsManager` | Liked songs (separate from listening history) |
| `openmusic_listening_history` | `ListeningHistoryManager` | Play recency/frequency |
| `openmusic_search_history` | `SearchHistoryManager` | Recent search terms |
| `openmusic_downloads_prefs` | `OfflineDownloadManager` | Download index metadata (**excluded from Auto Backup** so metadata isn't restored without audio files) |

### Key `AppSettings` Calibrations
- **Cache limits (7 steps, `DEFAULT_CACHE_LIMIT_INDEX = 4` = `2 GB`):** `128 MB`, `256 MB`, `512 MB`, `1 GB`, `2 GB`, `4 GB`, `8 GB` (migrated via `st_limit_idx_v2`).
- **Stream quality tiers (`StreamQualityTier`):** `AUTOMATIC`, `LOW` (AAC ~48–96k), `NORMAL` (AAC ~128k), `HIGH` (Opus ~160k), `VERY_HIGH` (default on Wi-Fi; highest adaptive CDN bitrate).
- **Volume normalization (`VolumeLevel`):** `QUIET` (`-300 mB`), `NORMAL` (`0 mB`), `LOUD` (`+450 mB`).
- **5-band EQ centers:** `60Hz`, `230Hz`, `910Hz`, `3.6kHz`, `14kHz` (`-6..+6 dB`). Presets: `Flat`, `Bass Boost`, `Vocal`, `Acoustic`, `Late Night`, `Electronic`.
- **Stream badge formatting:** `formatStreamBadge(mimeType, bitrateBps)` → e.g. `"OPUS · 142 kbps"`.

### Disk Directories & Backup Rules
- `cacheDir/image_cache` — Coil artwork cache (capped by `cacheLimitBytes()`).
- `cacheDir/home_feed_cache_v1.json` — Home feed disk cache (30-min TTL).
- `cacheDir/artist_preview_cache_v1.json` — Artist preview cache.
- `filesDir/offline_downloads` — Downloaded audio tracks & local artwork (never cleared by Clear Cache).
- `filesDir/lyrics_cache` — Cached lyrics JSON files.
- `res/xml/backup_rules.xml` & `data_extraction_rules.xml` — Include **only** `<include domain="sharedpref" path="." />` with `<exclude domain="sharedpref" path="openmusic_downloads_prefs.xml" />`. Do **not** add `<exclude domain="file" .../>` without a matching `<include>` (`lintVitalRelease` fails `FullBackupContent`).

---

## 10. Navigation Routes & Settings Screens

All routes live in `app/src/main/java/com/openmusic/app/navigation/Screen.kt`:
- Primary tabs: `Home` (`"home"`), `Search` (`"search"`), `Library` (`"library"`).
- Library sub-pages: `LikedSongs` (`"liked_songs"`), `Downloads` (`"downloads"`).
- Player: `NowPlaying` (`"now_playing"`, also hosted via `NowPlayingSheet`), `Queue` (`"queue"`).
- Content details: `Album` (`"album/{albumId}"`), `Artist` (`"artist/{artistId}"`), `Playlist` (`"playlist/{playlistId}"`), `Lyrics` (`"lyrics/{songId}"`).
- Discovery: `Moods` (`"moods"`), `Genres` (`"genres"`), `MoodsAndGenres` (`"moods_and_genres"`), `MoodCategory` (`"mood_category/{categoryTitle}?params={params}"`, URL-encoded).
- Settings root (`"settings"`) + 13 sub-routes (all accept optional `?focusKey={focusKey}` for search-jump highlight pulsing):
  - `SettingsDataSaver`, `SettingsPlayback`, `SettingsLyrics`, `SettingsQuality` (`SettingsAudioScreens.kt`)
  - `SettingsAppearance` (`SettingsAppearanceScreen.kt`)
  - `SettingsStorage`, `SettingsExplicit`, `SettingsDevices`, `SettingsCarMode`, `SettingsNotifications`, `SettingsPrivacy`, `SettingsAbout`, `SettingsLicenses` (`SettingsDetailScreens.kt`)

---

## 11. Design System, Themes & UI Assets

### Dark-Only Theme Palettes (`ui/theme/Palettes.kt`, `ThemePalette.kt`)
All three themes share neutral dark surfaces (`background = #101012`, `surface/surfaceCard = #19191C`, `surfaceElevated/surfaceSelected = #222226`, `textPrimary = #F5F5F7`, `textSecondary = #9A9AA4`, `textMuted = #63636D`, `divider/border = 0x0FFFFFFF`).

| Enum (`storageKey`) | Display Name | `accent` | `accentBright` | `accentPressed` | `onAccent` | `onAccentContainer` | `error` |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `EMERALD` (`"emerald"`) | Emerald | `#10B981` | `#34D399` | `#059669` | `#03150F` | `#6EE7B7` | `#F43F5E` |
| `OCEAN` (`"ocean"`) | **Midnight** | `#3B82F6` | `#60A5FA` | `#2563EB` | `#041024` | `#93C5FD` | `#F43F5E` |
| `RUBY` (`"ruby"`) | Ruby | `#F43F5E` | `#FB7185` | `#E11D48` | `#1E040A` | `#FDA4AF` | `#FF6B6B` |

- **`pureOled = true` overrides:** `background = #000000`, `surface/surfaceCard = #0D0D10`, `surfaceElevated/surfaceSelected = #16161A`, `navSurface = #000000`, `chipSurface = #101013`, `glassSurface = #0F0F12`.
- Each theme also defines calibrated `VinylColors` (`backdrop`, `baseStops`, `labelStops`, `spindleStops`, `pinStops`, `accent`, `sheenAccent`).

### Modal, Dialog & Icon Conventions
- Modal panel fill (`SettingsSheets.kt`): `#18181B` default, `#121214` when `pureOled = true`, hairline border `1.dp` `Color.White.copy(alpha = 0.10f)`.
- **App update prompt:** Always use the minimal Apple-style centered **`UpdateAvailableDialog`** (`max = 300.dp`, `RoundedCornerShape(20.dp)`, `#1C1C1E` / `#121214` OLED panel, `0.5.dp` hairlines, title + `OpenMusic <version> · <size>`, split `Changelog` | `Download` row) — not a bottom sheet.
- **Settings confirmations / pickers:** Use `FlatConfirmBottomSheet` and `FlatPickerBottomSheet`; licenses sheet uses `FlatLicensesBottomSheet` (and full page `SettingsLicensesScreen`).
- **Notification icon:** Density-bucket pure-white transparent PNGs at `app/src/main/res/drawable-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_stat_openmusic.png`. **Do not** re-add `res/drawable/ic_stat_openmusic.xml` (conflicts with the PNG buckets).
- **About & update mark:** `app/src/main/res/drawable-nodpi/openmusic_logo_mark.png`.
- **Launcher icon:** Adaptive icon under `mipmap-*/` (`#101012` background, transparent foreground, `<monochrome>` enabled) + `app/src/main/ic_launcher-playstore.png`.

---

## 12. Unit Test Suites (JVM Baseline: 22 Suites, 84 Tests, 0 Failures)

- **`:innertube/src/test/kotlin/com/openmusic/innertube/` (4 suites, 14 tests):**
  - `client/InnerTubeClientTest.kt` (`sw.js_data` parsing, fallback slot, malformed payload, `includeClientScreen`)
  - `parser/BrowseParserTest.kt`
  - `parser/PlaybackParserTest.kt`
  - `parser/ResponseParserSearchTest.kt`
- **`:app/src/test/java/com/openmusic/app/` (18 suites, 70 tests):**
  - `ExampleUnitTest.kt`
  - `data/download/OfflineDownloadLogicTest.kt`
  - `data/history/LikedSongsLogicTest.kt`
  - `data/lyrics/LyricsLogicTest.kt`
  - `data/settings/{NowPlayingArtworkStyleTest,SettingsEnumsAndHelpersTest,SettingsLogicTest}.kt`
  - `data/update/AppUpdateCheckerTest.kt`
  - `playback/PlaybackQueueHelpersTest.kt`
  - `playback/service/AndroidAutoLibraryTest.kt`
  - `playback/stream/StreamResolverTest.kt`
  - `ui/component/ArtistPickerHelperTest.kt`
  - `ui/screen/home/{HomeArtistPoolTest,HomeOptimizationTest,HomePodcastFilterTest,HomeRecommendationEngineTest}.kt`
  - `ui/screen/search/SearchUiHelpersTest.kt`
  - `ui/theme/ThemePaletteTest.kt`

---

## 13. Build, Test, Install & Debugging Commands

**Critical RAM rule:** Run unit tests and release builds in **separate** Gradle commands. Running `:app:testDebugUnitTest` and `:app:minifyReleaseWithR8` together can cause a 120-second test-executor timeout on low-RAM machines.

```bash
# 1. Unit tests (always run separately from assembleRelease)
./gradlew :innertube:testDebugUnitTest :app:testDebugUnitTest

# 2. Debug APK (enables Timber DebugTree and OkHttp BASIC logging)
./gradlew :app:assembleDebug

# 3. Signed release APK (uses keystore.properties if present; unsigned otherwise)
./gradlew :app:assembleRelease
```

### Connected Device Installation & Debugging
- **Always upgrade in place with `adb install -r`** — never uninstall `com.openmusic.app` (uninstalling wipes history, likes, settings, and offline downloads). Local and GitHub Release APKs share the same signing key, so `-r` preserves all user data:
  ```bash
  adb install -r app/build/outputs/apk/release/app-release.apk
  ```
- **Verify APK freshness:** After edits, compare `stat` timestamps of modified source files against `app/build/outputs/apk/release/app-release.apk`. Incremental `:app:assembleRelease` has occasionally reported `compileReleaseKotlin UP-TO-DATE` after edits; if stale, re-run with `--rerun-tasks`.
- **Debug vs release logging:** Release builds strip OkHttp logging and do not plant `Timber.DebugTree()`. To inspect `OM-Network`, `OM-InnerTube`, `OM-Stream`, `OM-Zemer`, `OM-DNS`, or `OM-PlaybackService` logs, reproduce on a debug build.
- **Triage `HTTP 403 on search`:** Anonymous `/search` calls from flagged residential/shared Wi-Fi IPs (or curl probes) can return `HTTP 403` while mobile data/hotspot works fine. Always compare Wi-Fi vs mobile data before modifying search parsers.

---

## 14. Signing, Secrets, Git & CI/CD Release Workflow

### Signing & Secrets Safety
**Never read, print, log, modify, or commit signing credentials.**
- Gitignored: `keystore.properties`, `*.jks`, `*.keystore`, `*.p12`.
- `app/build.gradle.kts` reads `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) only if present; otherwise local release builds emit an unsigned APK.
- Never commit APKs or `mapping.txt` (`build/` is gitignored; CI retains `mapping.txt` as an artifact for 90 days).

### Git SHA-256 Format & Release Workflow (`.github/workflows/build-and-release.yml`)
- **This repository uses Git SHA-256 object format (not SHA-1).**
  - `actions/checkout@v4` fails on SHA-256 repos (`fatal: couldn't find remote ref <64-char-sha>`). Keep the explicit `git init --object-format=sha256` + `git fetch --depth=1 origin "$REF"` + `git checkout FETCH_HEAD` + URL scrub step.
- **Triggers:** `push` on `tags: ['v*']` and `workflow_dispatch` (intentionally no `push: main` or `pull_request` trigger).
- **Actions (Node 24-safe, zero deprecation warnings):**
  - `actions/setup-java@v6` (Temurin JDK 21)
  - Direct SDK license acceptance: `yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null || true` (do **not** re-add `android-actions/setup-android@v3`, which fails looking for legacy package `tools`).
  - `gradle/actions/setup-gradle@v6`
  - `actions/upload-artifact@v7` (`OpenMusic-<ref>-apk` 30d retention, `OpenMusic-<ref>-mapping` 90d retention)
  - `softprops/action-gh-release@v3` (`generate_release_notes: true`, publishes only on `refs/tags/v*` when `signed == 'true'`)
- **CI signing secrets:** `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Tag builds **fail loudly** if any secret is missing. Temp signing files (`keystore.properties`, `$RUNNER_TEMP/openmusic-release.jks`) are always deleted in the final `if: always()` step.
- **Release naming & version bump convention:**
  1. Increment both `versionCode` (+1 integer) and `versionName` (`MAJOR.MINOR.PATCH`) in `app/build.gradle.kts`.
  2. Commit and push `main` (avoid force-pushing `main` or moving published tags).
  3. Push matching tag `v<versionName>` (e.g. `v1.0.2`). CI outputs `OpenMusic-v1.0.2.apk` and attaches it to the GitHub Release.

---

## 15. Known Pitfalls & Pre-Finish Checklist

### Known Pitfalls (do not reintroduce)
1. **JitPack short SHA `404`:** `com.github.ZemerTeam:zemer-cipher:55ef918b75` returns `HTTP 404` even when JitPack shows green; always keep the full 40-char SHA `55ef918b75d4dc3caaaaba7dfbc5b313c90e29a6`.
2. **R8 / serialization stripping:** Keep `@kotlinx.serialization.Serializable` classes under `com.openmusic.*`, `com.zemer.**`, `@JavascriptInterface` methods, and `OpenMusicPlaybackService` covered by `app/proguard-rules.pro` and `innertube/consumer-rules.pro`.
3. **Android 16+ orientation:** Do not add `android:screenOrientation="portrait"` to `AndroidManifest.xml`; keep orientation gating in `MainActivity.kt` (`smallestScreenWidthDp < 600`).
4. **Backup XML lint:** Keep `backup_rules.xml` and `data_extraction_rules.xml` restricted to `sharedpref` (minus `openmusic_downloads_prefs.xml`).
5. **Deprecated Compose/Material APIs:** Use `androidx.lifecycle.compose.LocalLifecycleOwner` (not `androidx.compose.ui.platform.LocalLifecycleOwner`) and `Icons.AutoMirrored.*` for directional icons.
6. **Do not probe Google `/search` via curl:** Automated probes trigger Google's `HTTP 403` Sorry page and can temporarily flag the local IP.
7. **Un-ranged CDN requests:** Streaming or downloading YouTube web audio without HTTP byte-range chunking triggers `HTTP 403`. Always go through `YouTubeChunkedDataSource` / `OfflineDownloadManager`'s 512 KiB chunk loop.
8. **Notice updates:** When adding or bumping dependencies in `gradle/libs.versions.toml`, update `THIRD_PARTY_NOTICES.md` and `SettingsLicensesScreen` / `FlatLicensesBottomSheet` if appropriate.

### Before Finishing Any Change
1. Keep diffs focused — do not reformat unrelated files or alter signing/CI configs unless asked.
2. Add or update JVM unit tests in `:innertube/src/test` or `:app/src/test` for logic/parser changes.
3. Run `./gradlew :innertube:testDebugUnitTest :app:testDebugUnitTest` and verify `0` failures.
4. For runtime, UI, or R8-sensitive changes, run `./gradlew :app:assembleRelease` **separately**, verify APK `stat` freshness, and install with `adb install -r`.
5. Confirm `git status` contains no secrets (`keystore.properties`, `*.jks`), APKs, or `mapping.txt`.
