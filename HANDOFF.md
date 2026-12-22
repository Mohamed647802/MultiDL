# MultiDL (حمّل الكل) — Project Handoff (`v1.0.6`)

> **Status:** **CLEAN KOTLIN BUILD, SIGNING, VERIFICATION, DRIVE UPLOAD & GITHUB PUSH COMPLETE ✅**  
> **GitHub Repository:** `https://github.com/Mohamed647802/MultiDL` (Private)  
> **Google Drive Folder:** `https://drive.google.com/drive/folders/1VpTfdCMJPYkXX7aQyRIayZ7mwyOVtID_`

---

## 1. Final Deliverable (`v1.0.6`)
- **APK Filename:** `MultiDL-v1.0.6-universal.apk`
- **Local Path:** `/home/antigravity/MultiDL/MultiDL-v1.0.6-universal.apk`
- **Size:** `222 MB` (Universal APK)
- **SHA-256:** `a642f861ee6554780ccb7a5d3c8849a639671d2f6827ed00b7e42dae99057a3a`
- **Package / Version (`aapt2 dump badging`):** `com.multidl.app` (`versionCode='6'`, `versionName='1.0.6'`, `minSdk='24'`, `targetSdk='35'`)
- **App Label:** `حمّل الكل`
- **ABIs Bundled:** `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` (`extractNativeLibs=true`)
- **Embedded `yt-dlp` (`app/src/main/res/raw/ytdlp`):** `2026.12.12` (`3,080,686` bytes) with automatic one-time upgrade marker (`yt-dlp.bundled_20261212`) in `YtDlpEngine.ensureInitialized()`.
- **Signing Key:** Signed with VM's Android Debug keystore (cert SHA-256: `c5ba33acbac3d12b06b7d646843a077fa4827ebf9edd84c4b2196758be1ccc1a`).
  - **Note:** If upgrading from `v1.0.5` (which was signed with a different VM's keystore), uninstall `v1.0.5` once before installing `v1.0.6`. Future builds from this repo/VM will install directly over `v1.0.6`.

---

## 2. What Changed in `v1.0.6` (Clean Kotlin Source Build)

### 1) Step-by-Step Android Back Button (`MainActivity.kt`)
- Added Compose `BackHandler` backed by a real navigation history stack (`backStack`).
- Pressing Android Back steps back in priority order instead of exiting the app:
  1. Closes open Save Location dialog.
  2. Closes Site Settings dialog.
  3. Inside the Smart Browser: closes open Captured Streams / Bookmarks panel, then steps back inside the active tab's `WebView` (`canGoBack()`).
  4. Inside a Site Workspace: steps back from quality results → search results / URL input.
  5. Pops previous screen from `backStack` back toward Home (`Sites`).
  6. On Home (`Sites`): requires a double-press within 2 seconds ("اضغط رجوع مرة أخرى للخروج" / "Press back again to exit").

### 2) Smaller & Exact Real YouTube File Sizes (`YtDlpEngine.kt`, `SiteModules.kt`)
- **Root Cause Fixed:** Previously `scoreVideoFormat` ranked formats by highest bitrate (`tbr`), which caused inflated `m3u8` burst-bitrate estimates (e.g., `~119 MB` displayed for a 3.5-min 1080p clip) and forced bulky `H.264` (`77 MB`).
- **Fix:**
  - Strongly prioritizes direct `HTTPS` streams with exact `Content-Length` (`filesize`) over `m3u8`.
  - Enables **Smart Compact Size (`preferCompactSize = true` by default)** selecting efficient `AV1 (av01)` / `VP9` + `mp4a` (`AAC`) over HTTPS — reducing real file size by **50%–65%** while keeping **100% genuine resolution & crisp quality** (e.g., 1080p drops from `~122 MB displayed / 80.5 MB downloaded` to **`32.3 MB` exact** `399+140`).
  - Binds exact `format_id + bestAudioId` into `formatSelector` so displayed MB == downloaded MB.
  - Added per-site toggle in YouTube/Generic Settings to switch between Compact (`AV1/VP9`) and Legacy Compatibility (`H.264`).

### 3) Smarter Universal Search & Any-Site Video Detection (`YtDlpEngine.kt`, `MainViewModel.kt`, `SiteWorkspaceScreen.kt`)
- **Smart Keyword Search:** Typing keywords (instead of a URL) in the Universal (`ALL`) or YouTube workspace runs `ytsearch10` and shows rich clickable video result cards (thumbnail, uploader, duration) for 1-tap analysis & download.
- **Smart Auto-Routing:** Pasting mixed share text or a known site URL into the Universal section automatically extracts the URL and applies that site's optimized module.
- **Deep Webpage Video Extractor Fallback:** If `yt-dlp` cannot natively extract a custom site, `YtDlpEngine` fetches the page HTML and scans `<meta og:video>`, `twitter:player:stream`, JSON-LD `contentUrl`, `<video>`/`<source>`, escaped `.m3u8`/`.mpd`/`.mp4`/`.webm` URLs, and embedded video `<iframe>` players — plus parses HLS `#EXT-X-STREAM-INF` master playlists into selectable resolutions!

### 4) Faster Analysis & Downloads Across All Sites (`YtDlpEngine.kt`)
- Analysis adds `--no-check-formats` (skips slow per-format HTTP HEAD probes) and smart `--no-playlist` for single video links.
- Downloads upgrade `aria2c` to **16 parallel connections** (`-x 16 -s 16 -k 1M --min-split-size=1M --file-allocation=none`), add **`--concurrent-fragments 8`** for HLS/M3U8/DASH/Instagram/Reddit/Twitch, add `--http-chunk-size 10M` for native downloader speed, and remove redundant double-pass `--remux-video mp4` (single-pass `--merge-output-format mp4`).
- Default max concurrent downloads bumped from `2` to `3`.

### 5) Smart Multi-Tab Persistent Browser (`BrowserSnifferScreen.kt`, `AppPreferencesRepository.kt`)
- **Top Multi-Tab Bar:** Open up to 10 live tabs (`+` button, close `×` per tab, each tab retains its own live `WebView` state without reloading on tab switch).
- **Persistent Session:** Automatically saves open tabs, URLs, titles, active tab index, Desktop Mode, Ad Blocker, and Bookmarks in DataStore — reopening the app restores the exact last page(s) you were browsing!
- **Smarter Toolbar & Video Sniffer:** Back, Forward, Refresh/Stop, Bookmarks & Quick Sites drawer, Desktop Mode toggle, Built-in Ad/Tracker Blocker toggle, 1-tap Page DOM Video Scanner (`<video>`/`<source>` JS scan), enhanced network sniffer (`.mp4`, `.m3u8`, `.mpd`, `.webm`, `.mov`, `.m4a`, `.mp3`, `mime=video`), Copy URL, and 1-tap Send to Downloader.

---

## 3. Version History (`v1.0.0` → `v1.0.6`)
| Version | APK Filename | Key Change |
|---|---|---|
| `v1.0.0` | `MultiDL-v1.0.0-universal.apk` | Initial Gradle build (`yt-dlp 2025.11.12`) |
| `v1.0.1`–`v1.0.4` | `MultiDL-v1.0.1..4-universal.apk` | Upgraded `yt-dlp` to `2026.12.12`, removed hardcoded User-Agents |
| `v1.0.5` | `MultiDL-v1.0.5-universal.apk` | Fixed YouTube 360p-only bug (144p–4K) + Browser Back/Refresh |
| **`v1.0.6`** | **`MultiDL-v1.0.6-universal.apk`** | **Step-by-step Android Back, 50–65% smaller real YouTube sizes (AV1/VP9 HTTPS), smarter keyword search + HTML/HLS extractor, 16x aria2c + 8x fragment speedups, multi-tab persistent browser with bookmarks/desktop/ad-block** |
