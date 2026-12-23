# PixelCue

![PixelCue Hero Banner](docs/images/pixelcue-hero.jpg)

A Material You Android bridge built in **Kotlin** and **Jetpack Compose** that connects **Google Pixel's ambient Now Playing** directly to **Amazon Music** (`com.amazon.mp3`) — with automatic background capture, lock-screen one-tap playback, a Quick Settings tile, Share Sheet &amp; multi-select history import, and a 3-tier Amazon Music playback engine. No root or custom ROM required.

---

## Why PixelCue Exists

Google Pixel's **Now Playing** automatically identifies music playing around you, but native one-tap streaming links are restricted to a hardcoded list of partners (such as YouTube Music, Spotify, and Apple Music) — **Amazon Music is not supported**.

1. **Closed Now Playing Ecosystem**: Pixel's Now Playing package (`com.google.android.apps.pixel.nowplaying`) hardcodes its `<queries>` streaming app allowlist and isolates its local recognition database inside Android's Private Compute Core, preventing third-party apps from adding themselves as native default players or reading the history database directly.
2. **Broken Generic Search Intents in Amazon Music**: Sending a standard Android `MEDIA_PLAY_FROM_SEARCH` activity intent directly to `com.amazon.mp3` fails silently — Amazon Music's `MusicHomeActivity` declares the intent filter in its manifest without implementing a query handler in its DEX bytecode, causing it to open the home screen and drop the song query.

**PixelCue solves both problems cleanly without root**: it listens locally via Android's `NotificationListenerService`, integrates with Pixel Now Playing History via Android's Share Sheet &amp; `WEB_SEARCH` intents, pre-resolves album artwork and Amazon ASINs, and drives real playback inside `com.amazon.mp3` through a resilient 3-tier playback engine.

---

## Screenshots & UI

![PixelCue Screens — App History, Lock Screen & Quick Tile, and Playback Engine](docs/images/pixelcue-screens.svg)

1. **App & Captured History**: Material You companion dashboard showing live listener/Amazon Music status pills, a **Pixel History** shortcut, the **Latest Now Playing** hero card with artwork, an inline **Quick Play / Test Bridge** bar, search, Favorites filtering, and play-count tracking backed by local SQLite.
2. **Lock Screen & Quick Settings Tile**: Silent, zero-chime companion notification with album cover art and direct **`▶ Play Now`** / **`🔍 Search`** actions, paired with the **`PixelCue Play`** Quick Settings tile displaying the most recently detected song in its subtitle.
3. **Playback Engine & History Import**: Choose between **Instant Auto-Play** and **Amazon Music Search**, toggle notifications/artwork enrichment, configure deduplication cooldown (`1 min`–`30 min`), and play or bulk-import songs directly from Pixel's Now Playing History.

---

## How It Works (Once Now Playing Detects a Track)

![PixelCue End-to-End Architecture](docs/images/pixelcue-workflow.svg)

1. **Ambient Detection (`NowPlayingListenerService`)**: Whenever Pixel Now Playing posts a recognition notification from `com.google.android.as` (Android System Intelligence), `com.google.intelligence.sense`, `com.google.android.apps.pixel.nowplaying`, or `com.kieronquinn.app.ambientmusicmod`, PixelCue filters out non-music channels (such as Live Caption, Smartspace, Clipboard, and database downloads) and parses the track metadata.
2. **Smart Parsing & Deduplication (`NowPlayingParser` & `TrackRepository`)**: Extracts song title and artist across single-line (`"Song by Artist"`, `"Song • Artist"`, `"Song — Artist"`), two-line, and multi-track share formats while stripping URLs, hashtags, and generic prompts. Repeated detections of the same song within your configured cooldown window (default: `5 min`) are deduplicated.
3. **Background Artwork & ASIN Pre-Caching (`MetadataEnricher` & `AmazonAsinResolver`)**: Looks up high-resolution album cover art and canonical metadata via Deezer Search (with iTunes Search fallback) and chains through `song.link` to extract and cache the Amazon Music `trackAsin` and `albumAsin` in SQLite.
4. **One-Tap Surfaces (`CompanionNotificationHelper` & `PlayLatestTileService`)**: Updates the **`PixelCue Play`** Quick Settings tile with the latest track and optionally posts a silent (`IMPORTANCE_LOW`) notification with **`▶ Play Now`** and **`🔍 Search`** buttons that launch the zero-UI `AmazonPlayTrampolineActivity`.
5. **3-Tier Amazon Music Playback Engine (`AmazonMusicLauncher`)**:
   - **Tier 1 — `MediaSession.playFromSearch`**: Uses `MediaSessionManager` (enabled by Notification Access) to locate `com.amazon.mp3`'s `MediaController` and invoke `transportControls.playFromSearch(query, extras)` with `MediaStore` audio focus, title, and artist extras. If Amazon Music is not yet running, PixelCue launches it and polls every `250 ms` (up to `6 s`) for its `MediaSession` to initialize, then fires `playFromSearch` automatically.
   - **Tier 2 — Exact Track ASIN Deep Link**: If `MediaSession` is unavailable, PixelCue resolves (or reads from cache) the track's Amazon ASIN and opens `https://music.amazon.com/tracks/<ASIN>?do=playfull` directly in `com.amazon.mp3`.
   - **Tier 3 — In-App / Web Search Fallback**: Falls back cleanly to `https://music.amazon.com/search/<query>` inside the Amazon Music app, or in your default browser if Amazon Music is not installed.

---

## Key Features

- **Automatic Background Capture**: Passively logs Pixel Now Playing identifications across Android 12–16+ (`API 31+`) without draining battery or requiring accessibility services.
- **Zero-UI Share Sheet & Search Bridge**: Tap **Share → Play on Amazon Music** (or **Search → Play on Amazon Music**) from Pixel's Now Playing History for instant playback with zero intermediate screens.
- **Multi-Select History Bulk Import**: Long-press multiple past songs in Pixel Now Playing History and share them to **Play on Amazon Music** to import your backlog with artwork and Amazon ASINs.
- **Quick Settings Tile (`PixelCue Play`)**: Displays the latest identified song in the tile subtitle and launches playback in one tap from anywhere.
- **Material You Companion App**: Full local SQLite track history, Favorites tab, instant search, play counters, Quick Play test bar, and plain-text history export.
- **Dual Playback Modes**: Switch between **Instant Auto-Play** (3-tier engine) and **Amazon Music Search** at any time.

---

## How to Build from Source

### Prerequisites
- **JDK 17** (`JAVA_HOME` pointing to OpenJDK 17 or Android Studio's embedded JBR)
- **Android SDK Platform 34** (`ANDROID_HOME` configured, or `sdk.dir` set in an untracked `local.properties`)
- **Android Studio Jellyfish+** (for GUI builds) or **Git + Gradle Wrapper** (for CLI builds)

### Option A — Android Studio
1. Clone the repository:
   ```bash
   git clone https://github.com/dibya-pati/pixel-cue.git
   ```
2. Open the `pixel-cue` folder in **Android Studio**.
3. Wait for **Gradle Sync** to finish.
4. Connect your Google Pixel (USB or Wireless Debugging) and click **Run (`app`)**.

### Option B — Command Line (macOS / Linux / Windows)
1. Clone and build the project + run unit tests:
   ```bash
   git clone https://github.com/dibya-pati/pixel-cue.git
   cd pixel-cue
   ./gradlew testDebugUnitTest assembleDebug
   ```
   *(On Windows PowerShell/CMD, run `.\gradlew.bat testDebugUnitTest assembleDebug`.)*

2. The compiled APK is output to:
   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```

3. Install onto your Pixel over **USB ADB** or **Wireless ADB**:
   - **USB ADB**:
     ```bash
     adb install -r app/build/outputs/apk/debug/app-debug.apk
     ```
   - **Wireless ADB** (Android 11+ *Developer options → Wireless debugging*):
     ```bash
     adb pair <ip>:<port> <code>
     adb connect <ip>:<port>
     adb install -r app/build/outputs/apk/debug/app-debug.apk
     ```

---

## How to Use on Google Pixel

### 1. One-Time Setup
1. Install and sign into **Amazon Music** (`com.amazon.mp3`) on your Pixel.
2. Open **PixelCue** and tap **Enable Notification Access** → toggle **PixelCue** ON.
3. *(Optional, Android 13+)* Tap **Allow Instant Play Notifications** so PixelCue can post lock-screen **`▶ Play Now`** alerts whenever a song is detected nearby.
4. *(Optional)* Swipe down twice on your Pixel Quick Settings shade, tap the edit pencil icon, and drag the **`PixelCue Play`** tile into your active tiles.

> [!TIP]
> **Android 13–16 Restricted Settings**: If you sideloaded the APK via a browser or file manager instead of `adb install`, Android blocks Notification Access by default. Open **Settings → Apps → PixelCue → `⋮` (top right) → Allow restricted settings**, then return to PixelCue to toggle Notification Access ON.

### 2. Playing Newly Identified Ambient Songs
Whenever Pixel Now Playing identifies a song nearby, you can play it on Amazon Music in 3 ways:
- **Lock-Screen / Notification Shade**: Tap **`▶ Play Now`** on the silent PixelCue notification (or **`🔍 Search`** to view search results).
- **Quick Settings Tile**: Pull down Quick Settings and tap **`PixelCue Play`**.
- **Inside PixelCue**: Tap **Play on Amazon** on the **Latest Now Playing** hero card or any row in your captured history.

### 3. Playing or Bulk-Importing Existing Songs from Pixel's Now Playing History
1. Tap the **Pixel History** chip at the top of PixelCue (or open **Settings → Sound & vibration → Now Playing → Now Playing history**).
2. **Play a single past song**: Tap any song → **Share → Play on Amazon Music** (or tap the **Search** icon on a song and choose **Play on Amazon Music**) — playback starts immediately with zero intermediate UI.
3. **Bulk-import past songs**: Long-press songs in Pixel Now Playing History to multi-select → **Share → Play on Amazon Music** — PixelCue imports all selected tracks into your local library and pre-caches their artwork and Amazon ASINs.

### 4. Testing & Customizing
- **Test without waiting for ambient music**: Type `"Midnight City by M83"` into the inline **Quick Play / Test Bridge** bar and tap **Play** to test your Amazon Music playback pipeline immediately.
- **Customize behavior**: Tap the **Settings (`⚙`)** icon in the top bar to switch between **Instant Auto-Play** and **Amazon Music Search**, toggle silent action notifications or artwork enrichment, and adjust the deduplication cooldown (**`1 min`**, **`5 min`**, **`15 min`**, or **`30 min`**).

---

## Project Structure

```text
app/src/main/java/com/pixelcue/app/
├── amazon/
│   ├── AmazonAsinResolver.kt          # Deezer/iTunes seed lookup + song.link HTML ASIN extractor & LRU cache
│   └── AmazonMusicLauncher.kt         # 3-tier playback engine (MediaSession, ASIN deep link, search/web)
├── data/
│   ├── MetadataEnricher.kt            # Cover art bitmap loader & metadata enrichment coordinator
│   ├── PreferencesManager.kt          # SharedPreferences-backed reactive AppSettings store
│   ├── TrackDatabaseHelper.kt         # Local SQLite schema (tracks, ASINs, favorites, play counts)
│   └── TrackRepository.kt             # Deduplication, metadata/ASIN enrichment, StateFlow repository
├── model/
│   ├── AppSettings.kt                 # Playback mode, notification, artwork & cooldown settings
│   ├── IdentifiedTrack.kt             # Track entity model
│   └── PlaybackMode.kt                # AUTO_PLAY and IN_APP_SEARCH modes
├── parser/
│   └── NowPlayingParser.kt            # Channel filtering, single/multi-track parsing & noise rejection
├── service/
│   ├── CompanionNotificationHelper.kt # Silent IMPORTANCE_LOW notification with Play/Search actions
│   ├── NowPlayingListenerService.kt   # NotificationListenerService for Pixel Now Playing providers
│   └── PlayLatestTileService.kt       # Quick Settings tile displaying & launching the latest track
└── ui/
    ├── AmazonPlayTrampolineActivity.kt # Zero-UI trampoline for Share, Web Search, Media Search, Tile & Alerts
    ├── MainActivity.kt                # Edge-to-edge Material 3 host activity
    ├── MainViewModel.kt               # UI state, filtering, quick play & history export
    ├── components/
    │   └── ArtworkThumbnail.kt        # Async album artwork loader with placeholder fallback
    ├── screens/
    │   └── PixelCueScreen.kt          # Companion app UI, hero card, Quick Play, history & settings sheet
    └── theme/
        └── Theme.kt                   # Material You dynamic color & Amazon cyan accent tokens
```

---

## Privacy & Permissions

PixelCue is designed to be completely private — **all track history, play counts, and preferences stay 100% local in on-device SQLite**. There are zero analytics, zero crash telemetry SDKs, and zero user accounts.

- **`BIND_NOTIFICATION_LISTENER_SERVICE`** (`NowPlayingListenerService`): Used solely to detect track identification notifications from Pixel Now Playing packages (`com.google.android.as`, `com.google.intelligence.sense`, `com.google.android.apps.pixel.nowplaying`, `com.kieronquinn.app.ambientmusicmod`). Notifications from all other apps and non-music system channels are ignored immediately in memory.
- **`POST_NOTIFICATIONS`** *(optional)*: Used only to display the silent **`▶ Play Now`** / **`🔍 Search`** companion notification when a new song is detected.
- **`INTERNET`**: Used solely when **Auto-fetch Album Artwork** or **Instant Auto-Play** ASIN resolution is active to query public track metadata from Deezer/iTunes and resolve Amazon Music ASINs via `song.link`.

---

## License

Released under the [MIT License](LICENSE).
