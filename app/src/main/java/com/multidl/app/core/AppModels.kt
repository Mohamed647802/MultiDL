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
    val preferCompactSize: Boolean = true, // Prefers efficient AV1/VP9 codecs (50-65% smaller real size)
    val customFolderUri: String? = null,
    val customFolderLabel: String? = null,
    val saveModeOverride: SaveMode? = null
)

@Serializable
data class BrowserTabState(
    val id: String,
    val url: String = "https://www.google.com",
    val title: String = "Google"
)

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
    val bookmarks: List<BrowserBookmark> = listOf(
        BrowserBookmark("YouTube", "https://m.youtube.com"),
        BrowserBookmark("TikTok", "https://www.tiktok.com"),
        BrowserBookmark("Instagram", "https://www.instagram.com"),
        BrowserBookmark("Facebook", "https://m.facebook.com"),
        BrowserBookmark("Dailymotion", "https://www.dailymotion.com")
    )
)

@Serializable
data class GlobalSettings(
    val language: AppLanguage = AppLanguage.AR,
    val defaultSaveMode: SaveMode = SaveMode.ASK_EVERY_TIME,
    val defaultFolderUri: String? = null,
    val defaultFolderLabel: String = "Download/MultiDL",
    val lastUsedFolderUri: String? = null,
    val lastUsedFolderLabel: String = "Download/MultiDL",
    val maxConcurrentDownloads: Int = 3,
    val useAria2cAccelerator: Boolean = true,
    val autoRetryCount: Int = 2,
    val autoDetectClipboard: Boolean = true,
    val ytDlpVersion: String = "2026.12.12 (bundled)",
    val perSiteSettings: Map<SiteId, SiteSettings> = emptyMap()
) {
    fun settingsFor(siteId: SiteId, defaultQuality: Int, defaultFormat: OutputFormat): SiteSettings {
        return perSiteSettings[siteId] ?: SiteSettings(
            defaultQualityHeight = defaultQuality,
            defaultFormat = defaultFormat,
            preferNoWatermark = (siteId == SiteId.TIKTOK),
            preferCompactSize = true
        )
    }
}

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
    val isExactSize: Boolean = false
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
    val targetFolderLabel: String = "Download/MultiDL",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f, // 0f..100f
    val speedText: String = "",
    val etaSeconds: Long = -1L,
    val outputFileUri: String? = null,
    val outputFilePath: String? = null,
    val outputFileSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null,
    val preferNoWatermark: Boolean = true,
    val isDirectStream: Boolean = false
)
