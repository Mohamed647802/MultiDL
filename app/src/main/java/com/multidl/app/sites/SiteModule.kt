package com.multidl.app.sites

import com.multidl.app.core.CodecPreference
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import java.net.URI

/**
 * Independent contract for every website module.
 * Each platform owns its own UI theme accents, URL matcher, defaults,
 * yt-dlp extractor flags, and fallback strategies.
 */
interface SiteModule {
    val id: SiteId
    val nameAr: String
    val nameEn: String
    val descriptionAr: String
    val descriptionEn: String
    val badgeText: String
    val accentColorHex: Long
    val secondaryColorHex: Long
    val supportedExamples: List<String>
    val supportsWatermarkFreeOption: Boolean
    val supportsCompactSizeOption: Boolean get() = false
    val supportsPlaylists: Boolean
    val defaultQualityHeight: Int
    val defaultFormat: OutputFormat
    val hostKeywords: List<String>

    fun matchesUrl(url: String): Boolean {
        val host = extractHost(url) ?: return false
        return hostKeywords.any { keyword ->
            host == keyword || host.endsWith(".$keyword") || host.contains(keyword)
        }
    }

    /** Optional URL normalization (e.g., resolving mobile or share URLs). */
    fun normalizeUrl(url: String): String = url.trim()

    /** Site-specific yt-dlp CLI flags applied during both analysis and download. */
    fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = emptyList()

    /** Optional fallback option sets tried in order if the primary attempt fails. */
    fun buildFallbackOptionSets(settings: SiteSettings): List<List<Pair<String, String>>> = emptyList()

    /** Builds the exact yt-dlp -f selector guaranteeing original audio for MP4 video. */
    fun buildFormatSelector(
        requestedHeight: Int,
        format: OutputFormat,
        preferNoWatermark: Boolean,
        preferCompactSize: Boolean = true,
        codecPreference: CodecPreference = CodecPreference.COMPACT_VP9
    ): String {
        return when (format) {
            OutputFormat.M4A -> "bestaudio[ext=m4a]/bestaudio/best"
            OutputFormat.MP3 -> "bestaudio/best"
            OutputFormat.MP4 -> {
                if (requestedHeight > 0) {
                    "bestvideo[height<=$requestedHeight]+bestaudio/best[height<=$requestedHeight]/bestvideo+bestaudio/best"
                } else {
                    "bestvideo+bestaudio/best"
                }
            }
        }
    }

    fun title(isArabic: Boolean): String = if (isArabic) nameAr else nameEn
    fun description(isArabic: Boolean): String = if (isArabic) descriptionAr else descriptionEn

    companion object {
        fun extractHost(rawUrl: String): String? {
            return runCatching {
                val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl.trim()
                } else {
                    "https://${rawUrl.trim()}"
                }
                URI(normalized).host?.lowercase()?.removePrefix("www.")
            }.getOrNull()
        }
    }
}
