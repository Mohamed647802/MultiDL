# MultiDL (حمّل الكل) — Final Project Handoff (`v1.0.5`)

> **Document:** `HANDOFF-v1.0.5-FINAL.md` (updated standalone handoff reflecting the completed & verified `v1.0.5` build)  
> **Previous Handoffs in Drive (`MultiDL` folder `1VpTfdCMJPYkXX7aQyRIayZ7mwyOVtID_`):**
> - `HANDOFF.md` (`1KlWnIgYYhqhIxAGUiq0CnQ128OkP6Kc6`) — original `v1.0.0` spec + `v1.0.1`–`v1.0.3` patch notes
> - `HANDOFF-v1.0.4.md` (`1ySzG9icA4vgu6t6jY9P71SqX9Nvp19gf`) — pre-build `v1.0.4` plan
> - `HANDOFF-v1.0.4-FINAL.md` (`1lyQXa3oVSiRt3Cy5fut-2kSS4hH9NioR`) — completed `v1.0.4` handoff  
> **Status:** **BUILD, SIGNING, VERIFICATION, AND DRIVE UPLOAD COMPLETE ✅**

---

## 1. Final Deliverable (`v1.0.5`)
- **APK Filename:** `MultiDL-v1.0.5-universal.apk`
- **Google Drive ID:** `1R_-s-7UdJE9pdZzTK_eKxFR-_lQkjswz` (folder: `MultiDL` / `1VpTfdCMJPYkXX7aQyRIayZ7mwyOVtID_`)
- **Local Path:** `/home/antigravity/MultiDL/MultiDL-v1.0.5-universal.apk`
- **Size:** `222 MB` (Universal APK)
- **SHA-256:** `89215be6e5648ffc328511dad03460d2e2e5e3bb5bf300480257958d8d9e3441`
- **Package / Version (`aapt2 dump badging`):** `com.multidl.app` (`versionCode='5'`, `versionName='1.0.5'`, `targetSdkVersion='35'`)
- **App Label:** `حمّل الكل`
- **ABIs Bundled:** `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`
- **Embedded `yt-dlp` (`res/raw/ytdlp`):** `2026.12.12` (`3,080,686` bytes, auto-upgrade marker `yt-dlp.bundled_20261212` preserved from `v1.0.4`)
- **Signing Key Note:** Signed with a newly generated debug keystore (`/home/antigravity/MultiDL/debug.keystore`, cert SHA-256: `53e7e6e3aa414480bd4f329a28b122285caf49d5c2770e7f6152c8352173e170`). Because the prior VM's `debug.keystore` (`e7013e...`) was not stored on Drive, **uninstall `v1.0.4` (or older) once before installing `v1.0.5`**.

---

## 2. What Changed in `v1.0.5`

### A. Real YouTube Qualities (144p → 4K) & Real Downloads
- **Root Cause of 360p-only:** `v1.0.1`–`v1.0.4` hardcoded `--extractor-args "youtube:player_client=android_vr,android,web_safari,ios"` in both `YtDlpEngine$analyzeUrl$2` and `YtDlpEngine$downloadToWorkDir$2`. With `yt-dlp 2026.12.12` on Android (no JS runtime, no PO Token):
  - `android_vr` and `ios` formats were skipped (missing GVS PO Token).
  - `android` formats were skipped (missing URL / SABR experiment).
  - `web_safari` signature/n challenge failed without JS runtime.
  - Result: **only format `18` (640×360)** remained!
- **Fix 1 — Remove Forced `player_client` Override:**
  - `smali_classes3/com/multidl/app/engine/YtDlpEngine$analyzeUrl$2.smali`: removed `--extractor-args "youtube:player_client=android_vr,android,web_safari,ios"`. Kept `--geo-bypass`.
  - `smali_classes3/com/multidl/app/engine/YtDlpEngine$downloadToWorkDir$2.smali`: removed `--extractor-args "youtube:player_client=android_vr,android,web_safari,ios"`. Kept `--geo-bypass` and `v0` register preservation.
  - `yt-dlp 2026.12.12` now uses its working default client (`visionos`), returning ALL real qualities (**144p, 240p, 360p, 480p, 720p, 1080p, 1440p, 2160p / 4K**) with direct HTTPS URLs and NO JS runtime or PO Token needed.
  - `YouTubeModule.buildFallbackOptionSets` remains as fallback if Attempt 1 ever fails.
- **Fix 2 — Exact-Height YouTube Format Selector (`YouTubeModule.smali`):**
  - Overrode `buildFormatSelector(ILcom/multidl/app/core/OutputFormat;Z)Ljava/lang/String;` in `smali_classes3/com/multidl/app/sites/YouTubeModule.smali`.
  - For `MP4` with `height > 0`, selects exact `height=H`:
    ```
    bestvideo[height=H][vcodec^=avc1][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/
    bestvideo[height=H][vcodec^=avc1]+bestaudio[acodec^=mp4a]/
    bestvideo[height=H][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/
    bestvideo[height=H]+bestaudio/
    bestvideo[height<=H]+bestaudio/best[height<=H]/bestvideo+bestaudio/best
    ```
  - For `MP4` with `height <= 0` ("Best Quality"):
    ```
    bestvideo[protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/bestvideo+bestaudio/best
    ```
  - Ensures 144p–1080p prefer universal **H.264 + AAC (`mp4a`) over HTTPS**, 1440p/2160p (4K) download **real 2K/4K + AAC over HTTPS** (never silently downgraded to 1080p), and audio-only (`M4A`/`MP3`) delegates to `SiteModule$DefaultImpls`.

### B. Built-in Browser Navigation Buttons (`Back` & `Refresh`)
- Added two `36.dp` Material 3 `IconButton`s directly into Row 2 of the built-in browser header (`BrowserSnifferScreenKt$BrowserSnifferScreen$2$1.smali`) before the hint text and captured streams badge:
  - **Back** (`Icons.AutoMirrored.Rounded.ArrowBack` — auto-mirrors for Arabic RTL / English LTR) → calls `if (webView.canGoBack()) webView.goBack()`.
  - **Refresh** (`Icons.Rounded.Refresh`) → calls `webView.reload()`.
- Added 4 small helper classes in `smali_classes3/com/multidl/app/ui/screens/`:
  - `BrowserBackClickLambda.smali`
  - `BrowserBackIconLambda.smali`
  - `BrowserRefreshClickLambda.smali`
  - `BrowserRefreshIconLambda.smali`
- All `v1.0.4` fixes (no hardcoded `user-agent` in `TikTokModule`/`InstagramModule`/`FacebookModule`, `yt-dlp 2026.12.12`, `yt-dlp.bundled_20261212` marker) are preserved intact.

---

## 3. Version History (`v1.0.0` → `v1.0.5`)

| Version | APK Filename | Drive ID | Key Change |
|---|---|---|---|
| `v1.0.0` | `MultiDL-v1.0.0-universal.apk` | `1bXTOYSCgshctMukj10gOzqTPWDVwrk7Y` | Initial Gradle build (`yt-dlp 2025.11.12`) |
| `v1.0.1` | `MultiDL-v1.0.1-universal.apk` | `1XANMgYmJGp5XnQkTLLVPE2zZLjwXsLg1` | Added `player_client=android_vr,android,web_safari,ios`, `--geo-bypass`, mobile UA |
| `v1.0.2` | `MultiDL-v1.0.2-universal.apk` | `17kfbgQZYnULNU0F1LRdofEsKSBZfUlTr` | Fixed `v0` clobber; upgraded `yt-dlp` to `2026.12.12` |
| `v1.0.3` | `MultiDL-v1.0.3-universal.apk` | `1XurnmuTS41o4IcXzdz66haku3r18HnpG` | Removed hardcoded UA from `YtDlpEngine` |
| `v1.0.4` | `MultiDL-v1.0.4-universal.apk` | `18TY3EuVf8EVx8R0ZCjB6vzive-31rTDW` | Removed hardcoded UA from `TikTokModule`/`InstagramModule`/`FacebookModule`; added `yt-dlp.bundled_20261212` marker |
| `v1.0.5` | `MultiDL-v1.0.5-universal.apk` | `1R_-s-7UdJE9pdZzTK_eKxFR-_lQkjswz` | **Fixed YouTube 360p-only bug (all real qualities 144p–4K via default `visionos` client + exact-height HTTPS/AAC selector); added Browser Back & Refresh buttons** |

---

## 4. Verification Summary
- **YouTube formats (`yt-dlp 2026.12.12`, `--no-js-runtimes --geo-bypass --no-check-certificates`):**
  - *Before (`v1.0.4` args):* ONLY `18` (`640x360`).
  - *After (`v1.0.5` default `visionos` + exact-height selector):*
    - `2160p (4K)`: `401+140` (`3840x2160`, `av01` + `mp4a.40.2`, `https+https`) — real byte download verified (`--test`).
    - `1440p (2K)`: `400+140` (`2560x1440`, `av01` + `mp4a.40.2`, `https+https`).
    - `1080p (FHD)`: `137+140` (`1920x1080`, `avc1.640028` + `mp4a.40.2`, `https+https`) — real byte download verified (`--test`).
    - `720p (HD)`: `136+140` (`1280x720`, `avc1.4D401F` + `mp4a.40.2`, `https+https`) — real byte download verified (`--test`).
    - `480p`, `360p`, `240p`, `144p` (`160+140`, `256x144`, `avc1.4D400C` + `mp4a.40.2`, `https+https`) — all verified.
  - **YouTube Shorts** (`youtube.com/shorts/dQw4w9WgXcQ`): full 144p–2160p formats verified.
- **TikTok & Instagram regression check (`yt-dlp 2026.12.12`, no UA):**
  - Hardcoded `user-agent` audit across `smali_classes3/com/multidl/app/`: **0 matches (CLEAN)**.
  - TikTok (`7721460595979013383`): **PASS** (`bytevc1_720p_142919-1`, `720x1280`).
  - Instagram (`DhHy8NUOn58`): **PASS**.
- **APK build & integrity checks:**
  - `PATH="/opt/android-sdk/build-tools/35.0.0:$PATH" apktool b --use-aapt2` → exit `0`.
  - `zipalign -p -f 4` → exit `0`.
  - `apksigner sign` + `apksigner verify` → exit `0`.
  - `aapt2 dump badging` → `versionCode='5'`, `versionName='1.0.5'`, `targetSdkVersion='35'`.
  - `dexdump` check → all new classes (`BrowserBackClickLambda`, `BrowserBackIconLambda`, `BrowserRefreshClickLambda`, `BrowserRefreshIconLambda`) and `YouTubeModule` present in `classes3.dex`.
  - Embedded `res/raw/ytdlp --version` → `2026.12.12`.

---

## 5. On-Device Testing Checklist
1. Uninstall the previous version (`v1.0.4` or earlier) once because `v1.0.5` is signed with a new debug keystore.
2. Install `MultiDL-v1.0.5-universal.apk` and confirm App Info shows **`1.0.5`**.
3. Test YouTube analysis on a 1080p/4K video → verify all available qualities (`4K`, `2K`, `1080p`, `720p`, `480p`, `360p`, `240p`, `144p`) appear and download/merge cleanly with audio.
4. Test the built-in browser: open a site, navigate to a second page, tap **Back** (goes back one page inside the browser), tap **Refresh** (reloads current page).
5. If YouTube ever hits a 403/aria2c error on a specific ISP, toggle off `aria2c` acceleration in Settings to test native `yt-dlp` downloader.
