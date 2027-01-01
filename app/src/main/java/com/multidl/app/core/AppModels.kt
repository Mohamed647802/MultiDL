package com.multidl.app.core

import kotlinx.serialization.Serializable

@Serializable
enum class SiteId {
    YOUTUBE,
    TIKTOK,
    INSTAGRAM,
    FACEBOOK,
    X_TWITTER,
    REDDIT_PINTEREST,
    TWITCH_VIMEO_DAILYMOTION,
    GENERIC
}

@Serializable
enum class OutputFormat(val extension: String, val isAudioOnly: Boolean, val labelAr: String, val labelEn: String) {
    MP4("mp4", false, "فيديو MP4 (مع الصوت الأصلي)", "Video MP4 (with original audio)"),
    M4A("m4a", true, "صوت فقط M4A (الجودة الأصلية)", "Audio only M4A (original)"),
    MP3("mp3", true, "صوت فقط MP3 (متوافق)", "Audio only MP3 (compatible)")
}

@Serializable
enum class CodecPreference {
    COMPACT_VP9,
    SMALLEST_AV1,
    COMPATIBLE_H264
}

@Serializable
enum class AppLanguage(val code: String) {
    AR("ar"),
    EN("en")
}

@Serializable
enum class SaveMode {
    ASK_EVERY_TIME,
    AUTO_DEFAULT
}

@Serializable
enum class DownloadStatus {
    QUEUED,
    ANALYZING,
    CONNECTING,
    DOWNLOADING,
    MERGING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED
}

@Serializable
data class SiteSettings(
    val defaultQualityHeight: Int = 1080, // 0 = best available
    val defaultFormat: OutputFormat = OutputFormat.MP4,
    val preferNoWatermark: Boolean = true,
    val preferCompactSize: Boolean = true,
    val codecPreference: CodecPreference = CodecPreference.COMPACT_VP9,
    val customFolderUri: String? = null,
    val customFolderLabel: String? = null,
    val saveModeOverride: SaveMode? = null
) {
    fun effectiveCodec(): CodecPreference {
        return if (!preferCompactSize && codecPreference != CodecPreference.COMPATIBLE_H264) {
            CodecPreference.COMPATIBLE_H264
        } else {
            codecPreference
        }
    }
}

@Serializable
data class BrowserTabState(
    val id: String,
    val url: String = "https://www.google.com",
    val title: String = "Google",
    val isIncognito: Boolean = false
)

@Serializable
data class BrowserHistoryEntry(
    val url: String,
    val title: String,
    val visitedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
enum class BrowserSearchEngine(val label: String, val queryUrlPrefix: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("Bing", "https://www.bing.com/search?q="),
    YOUTUBE("YouTube", "https://m.youtube.com/results?search_query=")
}

@Serializable
enum class SettingsLayoutMode {
    ACCORDION,
    TABS
}

@Serializable
data class BrowserBookmark(
    val title: String,
    val url: String
)

@Serializable
data class BrowserPreferences(
    val tabs: List<BrowserTabState> = listOf(
        BrowserTabState(id = "tab_default", url = "https://www.google.com", title = "Google")
    ),
    val activeTabIndex: Int = 0,
    val desktopMode: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val popupBlockEnabled: Boolean = true,
    val autoHideBarsOnScroll: Boolean = true,
    val saveHistoryEnabled: Boolean = true,
    val history: List<BrowserHistoryEntry> = emptyList(),
    val searchEngine: BrowserSearchEngine = BrowserSearchEngine.GOOGLE,
    val forceDarkWebpages: Boolean = false,
    val textZoomPercent: Int = 100,
    val homepageUrl: String = "https://www.google.com",
    val adBlockWhitelist: List<String> = emptyList(),
    val dataSaverBlockImages: Boolean = false,
    val bookmarks: List<BrowserBookmark> = listOf(
        BrowserBookmark("YouTube", "https://m.youtube.com"),
        BrowserBookmark("TikTok", "https://www.tiktok.com"),
        BrowserBookmark("Instagram", "https://www.instagram.com"),
        BrowserBookmark("Facebook", "https://m.facebook.com"),
        BrowserBookmark("Dailymotion", "https://www.dailymotion.com")
    )
)

@Serializable
data class PlayerSettings(
    val forceLtrPlayerLayout: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val longPressSpeedEnabled: Boolean = true,
    val longPressAnywhereOnScreen: Boolean = true,
    val longPressSpeed: Float = 2.0f,
    val seekStepSeconds: Int = 10,
    val doubleTapSeekEnabled: Boolean = true,
    val gesturesOnlyInVideoArea: Boolean = true,
    val enableBrightnessVolumeGestures: Boolean = true,
    val enableHorizontalSeekGesture: Boolean = true,
    val pipEnabled: Boolean = true,
    val autoPipOnLeave: Boolean = true,
    val defaultResizeMode: Int = 0,
    val autoLandscapeWideVideos: Boolean = false,
    val controlsTimeoutSeconds: Int = 3,
    val rememberPlaybackPosition: Boolean = true,
    val autoPlayNext: Boolean = true,
    val backgroundAudioPlayback: Boolean = false,
    val defaultAudioBoostPercent: Int = 100,
    val pinchToZoomEnabled: Boolean = true,
    val subtitleFontSizeSp: Int = 18,
    val showSnapshotButton: Boolean = true
)

@Serializable
data class MultiDlBackupBundle(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val settings: GlobalSettings = GlobalSettings(),
    val browserPrefs: BrowserPreferences = BrowserPreferences()
)

@Serializable
data class GlobalSettings(
    val language: AppLanguage = AppLanguage.AR,
    val defaultSaveMode: SaveMode = SaveMode.ASK_EVERY_TIME,
    val defaultFolderUri: String? = null,
    val defaultFolderLabel: String = "Movies/MultiDL",
    val lastUsedFolderUri: String? = null,
    val lastUsedFolderLabel: String = "Movies/MultiDL",
    val maxConcurrentDownloads: Int = 3,
    val useAria2cAccelerator: Boolean = true,
    val autoRetryCount: Int = 2,
    val autoDetectClipboard: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    val useBrowserCookies: Boolean = true,
    val enableAudioLanguageSelection: Boolean = false,
    val ytDlpVersion: String = "2026.12.12 (bundled)",
    val settingsLayoutMode: SettingsLayoutMode = SettingsLayoutMode.ACCORDION,
    val prewarmEngineOnLaunch: Boolean = true,
    val fastNativeExtractorsEnabled: Boolean = true,
    val playerSettings: PlayerSettings = PlayerSettings(),
    val perSiteSettings: Map<SiteId, SiteSettings> = emptyMap()
) {
    fun settingsFor(siteId: SiteId, defaultQuality: Int, defaultFormat: OutputFormat): SiteSettings {
        return perSiteSettings[siteId] ?: SiteSettings(
            defaultQualityHeight = defaultQuality,
            defaultFormat = defaultFormat,
            preferNoWatermark = (siteId == SiteId.TIKTOK),
            preferCompactSize = true,
            codecPreference = CodecPreference.COMPACT_VP9
        )
    }
}

data class AudioTrackOption(
    val formatId: String,
    val languageCode: String,
    val label: String,
    val isOriginal: Boolean = false,
    val directUrl: String? = null,
    val fileSizeBytes: Long? = null
)

data class VideoFormatOption(
    val formatId: String,
    val label: String,
    val height: Int,
    val fps: Int?,
    val vcodec: String?,
    val acodec: String?,
    val ext: String,
    val fileSizeBytes: Long?,
    val isAudioOnly: Boolean,
    val hasEmbeddedAudio: Boolean,
    val outputFormat: OutputFormat,
    val formatSelector: String,
    val estimatedTotalBytes: Long?,
    val isExactSize: Boolean = false,
    val directVideoUrl: String? = null,
    val directAudioUrl: String? = null,
    val expectedVideoBytes: Long = 0L,
    val expectedAudioBytes: Long = 0L,
    val httpHeaders: Map<String, String> = emptyMap()
)

data class PlaylistEntry(
    val index: Int,
    val id: String,
    val title: String,
    val url: String,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val selected: Boolean = true
)

data class SearchResultItem(
    val id: String,
    val title: String,
    val url: String,
    val uploader: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?
)

data class MediaAnalysisResult(
    val url: String,
    val siteId: SiteId,
    val title: String,
    val uploader: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val isPlaylist: Boolean = false,
    val isDirectStream: Boolean = false,
    val videoOptions: List<VideoFormatOption> = emptyList(),
    val audioOptions: List<VideoFormatOption> = emptyList(),
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val hasSubtitles: Boolean = false,
    val refererUrl: String? = null,
    val playlistEntries: List<PlaylistEntry> = emptyList(),
    val warningMessage: String? = null
)

@Serializable
data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val siteId: SiteId,
    val thumbnailUrl: String? = null,
    val qualityLabel: String,
    val formatSelector: String,
    val outputFormat: OutputFormat,
    val targetFolderUri: String? = null,
    val targetFolderLabel: String = "Movies/MultiDL",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f, // 0f..100f
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedText: String = "",
    val statusDetail: String = "",
    val etaSeconds: Long = -1L,
    val outputFileUri: String? = null,
    val outputFilePath: String? = null,
    val outputFileSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null,
    val preferNoWatermark: Boolean = true,
    val isDirectStream: Boolean = false,
    val directVideoUrl: String? = null,
    val directAudioUrl: String? = null,
    val expectedVideoBytes: Long = 0L,
    val expectedAudioBytes: Long = 0L,
    val httpHeaders: Map<String, String> = emptyMap(),
    val refererUrl: String? = null,
    val downloadSubtitles: Boolean = false,
    val trimStartSec: Long? = null,
    val trimEndSec: Long? = null,
    val audioTrackFormatId: String? = null,
    val preferredCodec: CodecPreference = CodecPreference.COMPACT_VP9
)
