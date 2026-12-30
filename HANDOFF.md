# حمّل الكل — MultiDL (`v1.0.9`) — Comprehensive Project Handoff

> **Last Updated:** 2026-12-22  
> **Latest Version:** `v1.0.9` (`versionCode = 9`, `versionName = "1.0.9"`)  
> **Current Status:** **DOWNLOAD CRASH FIX (R8 `commons-compress` + Android 14/15 FGS + Throwable Catch) BUILT, VERIFIED, UPLOADED TO DRIVE & PUSHED TO GITHUB ✅ — Awaiting user on-device testing feedback on `v1.0.9`**

---

## 1. Key Locations, Links & Credentials Reference

### Local VM Workspace
- **Project Root:** `/home/antigravity/MultiDL`
- **Latest Slim APKs (local):**
  - `/home/antigravity/MultiDL/MultiDL-v1.0.9-arm64-v8a.apk` (**59 MB** — modern 64-bit Android phones)
  - `/home/antigravity/MultiDL/MultiDL-v1.0.9-armeabi-v7a.apk` (**52 MB** — older 32-bit Android phones)
- **Android SDK:** `/opt/android-sdk` (platforms 34/35/36, build-tools 33.0.2/34.0.0/35.0.0)
- **Toolchain:** OpenJDK 21, Gradle 8.8, AGP 8.5.2, Kotlin 2.0.21, Jetpack Compose BOM `2024.10.01`

### GitHub Repository (Private)
- **Account:** `Mohamed647802`
- **Repository:** `https://github.com/Mohamed647802/MultiDL` (Private, attached to Antigravity project `MultiDL` / `14275490-69ad-4913-a004-665611be0fe8`)
- **Default Branch:** `main`
- **Published Releases:**
  - `v1.0.5`: `https://github.com/Mohamed647802/MultiDL/releases/tag/v1.0.5`
  - `v1.0.6`: `https://github.com/Mohamed647802/MultiDL/releases/tag/v1.0.6`
  - `v1.0.7`: `https://github.com/Mohamed647802/MultiDL/releases/tag/v1.0.7`
  - `v1.0.8`: `https://github.com/Mohamed647802/MultiDL/releases/tag/v1.0.8`
  - `v1.0.9`: `https://github.com/Mohamed647802/MultiDL/releases/tag/v1.0.9`
- **Known GitHub Proxy Note:** `github.com` and `api.github.com` work cleanly for `git push` and `gh release create`, but binary asset uploads to `uploads.github.com` return `HTTP 401` in this remote environment. Therefore, APK binaries are hosted in the user's private Google Drive folder and linked inside each GitHub Release description.

### Google Drive (`MultiDL` Folder)
- **Folder Name / ID:** `MultiDL` / `1VpTfdCMJPYkXX7aQyRIayZ7mwyOVtID_`
- **Folder URL:** `https://drive.google.com/drive/folders/1VpTfdCMJPYkXX7aQyRIayZ7mwyOVtID_`
- **Latest APK (Recommended — 64-bit, `59 MB`):** `MultiDL-v1.0.9-arm64-v8a.apk` — ID: `16npshjNt_kAxF03I3PGHBD5C3HTE_6vL`  
  URL: `https://drive.google.com/file/d/16npshjNt_kAxF03I3PGHBD5C3HTE_6vL/view?usp=drivesdk`
- **Latest APK (Older 32-bit phones, `52 MB`):** `MultiDL-v1.0.9-armeabi-v7a.apk` — ID: `1j80ZT4JpVMpepWPr6roOZ8SZi7_ii4in`  
  URL: `https://drive.google.com/file/d/1j80ZT4JpVMpepWPr6roOZ8SZi7_ii4in/view?usp=drivesdk`
- **Latest Handoff (`v1.0.9`):** `HANDOFF-v1.0.9-FINAL.md` (in `MultiDL` folder)

---

## 2. Full Agreed User Specification (All Requirements)

1. **App Name & Package:** حمّل الكل (`MultiDL`), `com.multidl.app`.
2. **Architecture & Engine (On-Device, Zero External Server):**
   - Native Android (Kotlin + Jetpack Compose + Material 3).
   - `io.github.junkfood02.youtubedl-android:0.18.1` (`library`, `ffmpeg`, `aria2c`).
   - Bundled `yt-dlp`: **`2026.12.12`** (`app/src/main/res/raw/ytdlp`, `3,080,686` bytes) with one-time upgrade marker `yt-dlp.bundled_20261212` in `YtDlpEngine.ensureInitialized()`.
   - **Manual Engine Update ONLY:** Button in Settings (`YoutubeDL.getInstance().updateYoutubeDL`), no automatic background updates.
   - **APK Target:** Universal APK (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), `extractNativeLibs="true"`, `useLegacyPackaging = true`.
   - **Content Scope:** Public, non-DRM videos only (does not bypass DRM or paywalls).
3. **8 Independent Modular Site Sections (Each with its own UI accent, settings & extractor logic):**
   - `YOUTUBE`: Videos, Shorts, Playlists; compact real sizes (`AV1`/`VP9` over HTTPS + `mp4a` AAC, with optional `H.264` compatibility switch).
   - `TIKTOK`: Clips & profiles; toggle to prefer watermark-free streams; no hardcoded User-Agent.
   - `INSTAGRAM`: Public Reels & posts; no hardcoded User-Agent.
   - `FACEBOOK`: Public videos, Reels, Watch & Share URLs; `m.facebook.com` normalization; no hardcoded User-Agent.
   - `X_TWITTER`: Tweet videos & GIFs.
   - `REDDIT_PINTEREST`: Reddit DASH video+audio merge & Pinterest video pins.
   - `TWITCH_VIMEO_DAILYMOTION`: Public Twitch clips/VODs, Vimeo, Dailymotion.
   - `GENERIC` ("البحث العام / أي موقع"): Smart keyword search (`ytsearch10`), auto-routing to specialized site modules when a known URL is pasted, direct `MP4`/`M3U8`/`MPD`/`WebM`/`MOV` streams, and deep HTML/HLS/iframe webpage extractor fallback for 1000+ & custom sites.
4. **All 8 Supported Download Methods:**
   1. Manual URL paste with full quality/FPS/codec/exact-size analysis.
   2. Android Share Sheet (`ACTION_SEND`, `text/plain`) auto-detecting platform.
   3. Automatic Clipboard URL detection banner (toggleable in Settings).
   4. Playlists / batches with per-item checkboxes + Select All / None.
   5. Multi-connection acceleration (`aria2c` 16 connections) + `--concurrent-fragments 8` + `--continue` resume.
   6. Batch `.txt` file URL import.
   7. Smart built-in Multi-Tab Persistent Browser with network + DOM video sniffer.
   8. Direct stream URLs (`MP4` / `M3U8` / `HLS` / `MPD` / `WebM`).
5. **Formats & Quality:**
   - Displays all available real resolutions (`144p` → `4K`) with codec, FPS, and real/estimated file size.
   - **Video:** `MP4` ALWAYS merged with original audio (`--merge-output-format mp4`).
   - **Audio Only:** `M4A` (original audio) and `MP3` (V0 high quality).
   - Per-site settings: default quality, default format, watermark-free toggle (TikTok), smart compact size toggle (YouTube/Generic), dedicated custom folder, per-site save mode override.
6. **Save Location:**
   - Default: **Ask every time before starting download**, pre-selecting the **last used folder**.
   - Checkbox inside the Save Location dialog: **"Set as automatic folder"**.
   - Dedicated **Save Location** section in Settings (Ask Every Time vs Auto-Save, SAF `OpenDocumentTree` folder picker, reset to `Download/MultiDL`, MediaStore Downloads on API 29+, legacy Downloads + FileProvider on API 24–28).
7. **Queue & Background Service:**
   - Foreground Service (`DownloadForegroundService`, `dataSync`) with live notification (progress, speed, ETA, Pause/Cancel buttons).
   - Configurable concurrent downloads (1–5, default 3), Pause/Resume/Retry/Cancel/Remove/Open/Share, auto-retry on disconnect (0–5), DataStore persistence.
8. **Language, Theme & Navigation:**
   - Arabic (**RTL**) default with instant English (**LTR**) switcher in Settings.
   - Dark Material 3 theme with distinct accent colors per platform.
   - Step-by-step Android system Back navigation (`BackHandler` + navigation stack + double-back exit guard on Home).

---

## 3. Complete File Map (`/home/antigravity/MultiDL/`)

| Path | Responsibility |
|---|---|
| `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties` | Root Gradle 8.8 / AGP 8.5.2 / Kotlin 2.0.21 config |
| `app/build.gradle.kts`, `app/proguard-rules.pro` | `versionCode=6`, `versionName="1.0.6"`, Universal ABIs, `useLegacyPackaging=true`, dependencies (`youtubedl-android:0.18.1`, Compose, DataStore, Coil) |
| `app/src/main/AndroidManifest.xml` | Permissions, `extractNativeLibs="true"`, `ACTION_SEND` Share Sheet filter, `DownloadForegroundService` (`dataSync`), `FileProvider` |
| `app/src/main/res/raw/ytdlp` | Bundled `yt-dlp 2026.12.12` (`3,080,686` bytes) overriding library's older binary |
| `app/src/main/res/{values,values-en,drawable,mipmap-anydpi-v26,xml}/` | Arabic/English app labels, dark base theme, adaptive vector launcher icon, `file_paths.xml`, `locales_config.xml` |
| `app/src/main/java/com/multidl/app/MultiDLApp.kt` | `Application` & manual DI `AppContainer` |
| `app/src/main/java/com/multidl/app/MainActivity.kt` | Root Compose scaffold, `BackHandler` step-by-step navigation stack + 2s double-back exit guard, Share Sheet & Clipboard handlers, SAF folder & `.txt` pickers |
| `app/src/main/java/com/multidl/app/core/AppModels.kt` | Serializable models: `SiteId`, `OutputFormat`, `GlobalSettings`, `SiteSettings` (incl. `preferCompactSize`), `BrowserTabState`, `BrowserBookmark`, `BrowserPreferences`, `VideoFormatOption` (incl. `isExactSize`), `PlaylistEntry`, `SearchResultItem`, `MediaAnalysisResult`, `DownloadTask` |
| `app/src/main/java/com/multidl/app/sites/SiteModule.kt` | Modular `SiteModule` interface & default format selector |
| `app/src/main/java/com/multidl/app/sites/SiteModules.kt` | All 8 independent modules + `SiteRegistry` (`detectForUrl`, `isDirectMediaUrl`, `isLikelyPlaylistUrl`, `extractUrlsFromText`) |
| `app/src/main/java/com/multidl/app/engine/YtDlpEngine.kt` | Core engine: auto-upgrade bundled `yt-dlp` marker, `searchVideos` (`ytsearch10`), `analyzeUrl` (`--no-check-formats`, smart `--no-playlist`, compact exact-filesize ranking + exact `format_id+audioId` binding), `deepExtractFromWebpage` (HTML/meta/JSON-LD/`<video>`/HLS/iframe), `parseHlsMasterPlaylist`, `downloadToWorkDir` (16x `aria2c`, 8 concurrent fragments, 10M chunk size, single-pass MP4 merge), manual update |
| `app/src/main/java/com/multidl/app/data/StorageManager.kt` | SAF custom folders, MediaStore Downloads (API 29+), legacy Downloads (API 24–28), Open/Share file intents |
| `app/src/main/java/com/multidl/app/data/AppPreferencesRepository.kt` | DataStore persistence for `GlobalSettings`, per-site `SiteSettings`, `BrowserPreferences` (tabs/activeTabIndex/desktopMode/adBlock/bookmarks), and `DownloadTask` history |
| `app/src/main/java/com/multidl/app/service/DownloadQueueManager.kt` | Concurrent queue scheduler (1–5), pause/resume/retry/cancel, auto-retry, task persistence |
| `app/src/main/java/com/multidl/app/service/DownloadForegroundService.kt` | Foreground `dataSync` service with live progress/speed/ETA notification & Pause/Cancel actions |
| `app/src/main/java/com/multidl/app/ui/MainViewModel.kt` | State holder for workspace, smart keyword search, analysis, playlist selection, save flow, browser persistence, captured streams, manual engine update |
| `app/src/main/java/com/multidl/app/ui/theme/Theme.kt` | Dark Material 3 color scheme & typography |
| `app/src/main/java/com/multidl/app/ui/components/Strings.kt` | Full Arabic (RTL) & English (LTR) string bundle + `formatBytes` (exact vs `~` approx) & `formatDuration` |
| `app/src/main/java/com/multidl/app/ui/components/SaveLocationDialog.kt` | Pre-download folder chooser with last-used suggestion & "make automatic" toggle |
| `app/src/main/java/com/multidl/app/ui/screens/HomeScreen.kt` | 8-platform modular card grid, clipboard auto-detect banner, `.txt` batch & Smart Browser shortcuts |
| `app/src/main/java/com/multidl/app/ui/screens/SiteWorkspaceScreen.kt` | Per-site branded workspace, URL & smart keyword search results, quality/audio-only tabs, playlist selector, `SiteSettingsDialog` (incl. Compact Size toggle) |
| `app/src/main/java/com/multidl/app/ui/screens/BrowserSnifferScreen.kt` | Smart Multi-Tab Persistent Browser (top tab strip up to 10 live WebViews, auto-saved last page/tabs, Back/Forward/Refresh/Stop, Bookmarks, Desktop Mode, Ad Blocker, JS DOM video scanner, enhanced network sniffer, `BrowserBackController`) |
| `app/src/main/java/com/multidl/app/ui/screens/DownloadsScreen.kt` | Queue & history screen with All/Active/Completed/Failed filters, progress/speed/ETA, Pause/Resume/Retry/Open/Share/Delete |
| `app/src/main/java/com/multidl/app/ui/screens/SettingsScreen.kt` | Dedicated Save Location section, AR/EN language switcher, manual `yt-dlp` update, queue/aria2c/retry/clipboard controls, per-site quick settings |

---

## 4. Complete Version History & Verification Log (`v1.0.0` → `v1.0.9`)

| Version | APK Filename | Drive ID | Key Changes |
|---|---|---|---|
| `v1.0.0` | `MultiDL-v1.0.0-universal.apk` | `1bXTOYSCgshctMukj10gOzqTPWDVwrk7Y` | Initial clean Kotlin Gradle build (`yt-dlp 2025.11.12`) |
| `v1.0.1` | `MultiDL-v1.0.1-universal.apk` | `1XANMgYmJGp5XnQkTLLVPE2zZLjwXsLg1` | Smali patch (other session): `--geo-bypass`, `player_client`, UA |
| `v1.0.2` | `MultiDL-v1.0.2-universal.apk` | `17kfbgQZYnULNU0F1LRdofEsKSBZfUlTr` | Smali patch: upgraded `yt-dlp` to `2026.12.12`, fixed register clobber |
| `v1.0.3` | `MultiDL-v1.0.3-universal.apk` | `1XurnmuTS41o4IcXzdz66haku3r18HnpG` | Smali patch: removed hardcoded UA from `YtDlpEngine` |
| `v1.0.4` | `MultiDL-v1.0.4-universal.apk` | `18TY3EuVf8EVx8R0ZCjB6vzive-31rTDW` | Smali patch: removed hardcoded UA from TikTok/Instagram/Facebook + bundled upgrade marker |
| `v1.0.5` | `MultiDL-v1.0.5-universal.apk` | `1R_-s-7UdJE9pdZzTK_eKxFR-_lQkjswz` | Smali patch: fixed YouTube 360p-only bug (144p–4K via default `visionos` client) + Browser Back/Refresh |
| `v1.0.6` | `MultiDL-v1.0.6-universal.apk` (`222 MB`) | `1DvsGHfNe6BqSKWH5mLc0LdzJ-zLpt38P` | Step-by-step Android Back, 50–65% smaller real YouTube sizes (`AV1`/`VP9` HTTPS), smart keyword search + HTML/HLS extractor, 16x `aria2c` + 8x fragment speedups, multi-tab persistent browser |
| `v1.0.7` | `MultiDL-v1.0.7-arm64-v8a.apk` (`59 MB`) & `armeabi-v7a` (`52 MB`) | `1uFNvsbgPL9KA1jFCKO38opN8-m5x2Nob` / `16SL8V8VHyGS4ITL02slZeN-DNozYbKzF` | 73.4% APK size reduction (`222 MB` → `59 MB` / `52 MB`), R8 shrinking, ABI splits |
| `v1.0.8` | `MultiDL-v1.0.8-arm64-v8a.apk` (`59 MB`) & `armeabi-v7a` (`52 MB`) | `1DxXXVobDic6bqmS0y7StlMXEXBi2JmbT` / `1oZ8YucAtEihOZKU4UgSb4MvTFUsO2ion` | Ultra-fast pure-Kotlin `FastNativeExtractor.kt` (YouTube InnerTube `ANDROID_VR`/`IOS` ~74–400ms, native search, Direct/Reddit/Dailymotion), background engine pre-warm, 5-min cache |
| **`v1.0.9`** | **`MultiDL-v1.0.9-arm64-v8a.apk` (`59 MB`) & `armeabi-v7a` (`52 MB`)** | **`16npshjNt_kAxF03I3PGHBD5C3HTE_6vL` / `1j80ZT4JpVMpepWPr6roOZ8SZi7_ii4in`** | **CRITICAL CRASH FIX: Fixed instant crash on pressing Download! Root cause: R8 had stripped no-arg constructors of `org.apache.commons.compress.archivers.zip.*` (`AsiExtraField`, etc.), causing `ExtraFieldUtils.<clinit>()` to throw `ExceptionInInitializerError` when `youtubedl-android` unzipped `libpython.zip.so`, which escaped `catch (e: Exception)` in `DownloadQueueManager`. Fixed by adding `-keep class org.apache.commons.** { *; }` to `proguard-rules.pro`, catching `Throwable` in `DownloadQueueManager`, hardening `DownloadForegroundService` for Android 14/15 (`startForeground` in both `onCreate` and `onStartCommand` + safe guards), restoring `QUEUED` tasks as `PAUSED` on cold boot, and guarding `DownloadsScreen` against `NaN` progress & duplicate keys.** |

### Verified `v1.0.9` Build Artifacts & Checks
- **Gradle Build:** `gradle assembleRelease --no-daemon` → `BUILD SUCCESSFUL in 3m 29s`, zero Kotlin warnings, R8 + `shrinkReleaseRes` + `lintVitalRelease` passed.
- **`MultiDL-v1.0.9-arm64-v8a.apk`:** **`59 MB`** — SHA-256: `dc05825813b19b938b7f2d4fc803b2056ece2cbaa9785667a55a472d847ca261`
- **`MultiDL-v1.0.9-armeabi-v7a.apk`:** **`52 MB`** — SHA-256: `0c937db482960332157c72cdafe83def1812e8b5ad14a165375991f7c186965b`
- **R8 Mapping Verified:** `org.apache.commons.compress.archivers.zip.{AsiExtraField,ExtraFieldUtils,X5455_ExtendedTimestamp,X7875_NewUnix,ZipArchiveInputStream}` all preserved un-obfuscated with constructors intact.
- **Embedded `yt-dlp`:** verified intact in both APKs (`res/Nc`, `3,080,686` bytes → `2026.12.12`).
- **Signing Cert SHA-256:** `c5ba33acbac3d12b06b7d646843a077fa4827ebf9edd84c4b2196758be1ccc1a` (same as `v1.0.6`–`v1.0.8` — installs directly as an update without uninstalling!).

---

## 5. Exact Stopping Point
- Everything for **`v1.0.9`** is **complete, compiled, verified, uploaded to Google Drive (`59 MB` arm64 + `52 MB` armv7), and pushed/released on GitHub** (`Mohamed647802/MultiDL`, branch `main`, tag `v1.0.9`).
- **Automated Cloud Builder (Live):** Added Gradle 8.8 wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`) and `.github/workflows/build-android-apk.yml` on `ubuntu-latest`. Pushing to `main`, pushing a `v*` tag, or triggering `workflow_dispatch` automatically compiles both slim release APKs (`MultiDL-v<VERSION>-arm64-v8a.apk` and `MultiDL-v<VERSION>-armeabi-v7a.apk`), uploads Actions Artifacts (90 days), and attaches both APKs directly to GitHub Release `v<VERSION>`.
- **For Gemini / Next AI (How to Trigger a New Android Release):** Always bump **both** `versionCode` and `versionName` in `app/build.gradle.kts` when making updates, then upload/commit changed files to `main` (or push tag `vX.Y.Z`). GitHub Actions automatically builds and attaches the updated APKs to GitHub Releases. If secret `ANDROID_DEBUG_KEYSTORE_B64` is configured, builds share the exact same signing cert (`c5ba33ac...c1a`) for seamless in-place upgrades.
- Also answered the user's iOS `SideStore` question: Apple removed `LocalDevVPN` from the App Store (~Dec 10, 2026); the official free replacement is **WireGuard** (`https://apps.apple.com/app/wireguard/id1441195209`) paired with SideStore's built-in WireGuard proxy mode, or **Sideloadly** (`https://sideloadly.io`) from PC.
- Waiting for the user to install `MultiDL-v1.0.9-arm64-v8a.apk` and confirm downloads work smoothly with zero crashes!

---

## 6. Next Steps / On-Device Testing Checklist & Future Backlog

### Immediate On-Device Testing Checklist (for User)
1. Install `MultiDL-v1.0.9-arm64-v8a.apk` directly over `v1.0.6`–`v1.0.8` (or uninstall `v1.0.5` once first; verify App Info shows **`1.0.9`**).
2. **Back Button Test:** Open a Site → Analyze a video → open Browser → navigate 2 pages → open Bookmarks/Captured drawer → press Android Back repeatedly; confirm it steps back cleanly one step at a time and only exits on Home after pressing Back twice within 2 seconds.
3. **YouTube Size & Quality Test:** Analyze a 1080p/4K video → verify displayed MBs are realistic and compact (e.g., ~8–10 MB/min at 1080p instead of 25–35 MB/min) → download & play in Gallery/VLC to confirm smooth playback and audio sync. (If an older phone struggles with `AV1` hardware decode, test toggling OFF "حجم أصغر ذكي (AV1 / VP9)" inside YouTube Settings to switch to `H.264`.)
4. **Smart Search & Generic Sites Test:**
   - Open **"البحث العام / أي موقع"** → type Arabic or English keywords (no URL) → verify thumbnail search results appear and 1-tap opens quality analysis.
   - Paste a direct `.mp4` / `.m3u8` URL or a custom webpage embedding a video → verify deep extractor detects and downloads it.
5. **Speed & Crash-Free Download Test:** Download from YouTube, TikTok, Instagram, and an HLS/M3U8 stream → verify sub-second analysis, zero crash on Download press, and fast multi-connection (`aria2c` 16x + 8 concurrent fragments) downloads.
6. **Smart Multi-Tab Browser Test:**
   - Open 2–3 tabs via `+` in the top tab strip, switch between them, close one with `×`.
   - Force-close the app completely and reopen → open Browser tab → verify your exact last tabs & last visited page are restored automatically.
   - Test Desktop Mode, Ad Blocker, Bookmarks, and the Radar "Scan Page" video capture button.

### Optional Future Enhancements (`v1.0.10+` Backlog)
- **Codec Preference Refinement:** If any user device has issues playing `av01` in stock Gallery, offer a 3-way codec picker in YouTube settings: `VP9 (Compact + Universal Android HW Decode)` / `AV1 (Smallest)` / `H.264 (Legacy)`.
- **Browser Enhancements:** Long-press link → "Open in new tab", download manager interception (`setDownloadListener`) for direct `.apk`/`.mp4` browser links, private/incognito tab mode, clear browsing cache/cookies button.
- ~~**GitHub Actions CI/CD Workflow:**~~ **DONE ✅** (`.github/workflows/build-android-apk.yml` + Gradle 8.8 wrapper builds & attaches `arm64-v8a` and `armeabi-v7a` APKs directly to GitHub Releases on every push/tag/dispatch).
- **Cleanup Minor Warnings:** Remove deprecated `settings.databaseEnabled = true` in `BrowserSnifferScreen.kt:829` and optionally move `extractNativeLibs` solely to `packaging.jniLibs.useLegacyPackaging = true`.
- **Production Signing:** Generate & securely store a dedicated release keystore if planning public distribution.
