package com.multidl.app.sites

import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings

object YouTubeModule : SiteModule {
    override val id = SiteId.YOUTUBE
    override val nameAr = "يوتيوب"
    override val nameEn = "YouTube"
    override val descriptionAr = "فيديوهات، شورتس، وقوائم تشغيل كاملة بأصغر حجم حقيقي وجودة أصلية"
    override val descriptionEn = "Videos, Shorts, and playlists with true compact sizes & original quality"
    override val badgeText = "YT"
    override val accentColorHex = 0xFFFF3B30
    override val secondaryColorHex = 0xFF7F1D1D
    override val supportedExamples = listOf("youtube.com", "youtu.be", "youtube.com/shorts", "music.youtube.com")
    override val supportsWatermarkFreeOption = false
    override val supportsCompactSizeOption = true
    override val supportsPlaylists = true
    override val defaultQualityHeight = 1080
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("youtube.com", "youtu.be", "youtube-nocookie.com")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--geo-bypass" to "",
        "--no-check-certificates" to "",
        "--extractor-args" to "youtube:skip=hls,translated_subs"
    )

    override fun buildFormatSelector(
        requestedHeight: Int,
        format: OutputFormat,
        preferNoWatermark: Boolean,
        preferCompactSize: Boolean
    ): String {
        if (format != OutputFormat.MP4) {
            return super.buildFormatSelector(requestedHeight, format, preferNoWatermark, preferCompactSize)
        }
        return if (requestedHeight > 0) {
            if (preferCompactSize) {
                // Prefer efficient modern codecs (AV1/VP9 over HTTPS) + AAC m4a audio: 50-65% smaller real size with identical resolution & crisp quality
                "bestvideo[height=$requestedHeight][vcodec^=av01][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[height=$requestedHeight][vcodec^=vp9][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[height=$requestedHeight][vcodec^=vp09][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[height=$requestedHeight][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[height=$requestedHeight]+bestaudio/" +
                    "bestvideo[height<=$requestedHeight]+bestaudio/best[height<=$requestedHeight]/bestvideo+bestaudio/best"
            } else {
                // Legacy H.264 compatibility mode
                "bestvideo[height=$requestedHeight][vcodec^=avc1][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[height=$requestedHeight][vcodec^=avc1]+bestaudio[acodec^=mp4a]/" +
                    "bestvideo[height=$requestedHeight][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[height=$requestedHeight]+bestaudio/" +
                    "bestvideo[height<=$requestedHeight]+bestaudio/best[height<=$requestedHeight]/bestvideo+bestaudio/best"
            }
        } else {
            if (preferCompactSize) {
                "bestvideo[vcodec^=av01][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[vcodec^=vp9][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/bestvideo+bestaudio/best"
            } else {
                "bestvideo[vcodec^=avc1][protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/" +
                    "bestvideo[protocol^=https]+bestaudio[acodec^=mp4a][protocol^=https]/bestvideo+bestaudio/best"
            }
        }
    }

    override fun buildFallbackOptionSets(settings: SiteSettings): List<List<Pair<String, String>>> = listOf(
        listOf("--extractor-args" to "youtube:player_client=android,web"),
        listOf("--extractor-args" to "youtube:player_client=ios,mweb"),
        listOf("--extractor-args" to "youtube:player_client=tv_embedded,web")
    )
}

object TikTokModule : SiteModule {
    override val id = SiteId.TIKTOK
    override val nameAr = "تيك توك"
    override val nameEn = "TikTok"
    override val descriptionAr = "مقاطع وحسابات مع تفضيل التحميل بدون علامة مائية"
    override val descriptionEn = "Clips and profiles with watermark-free preference"
    override val badgeText = "TT"
    override val accentColorHex = 0xFF00F2EA
    override val secondaryColorHex = 0xFFFF0050
    override val supportedExamples = listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com")
    override val supportsWatermarkFreeOption = true
    override val supportsPlaylists = true
    override val defaultQualityHeight = 0
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> {
        val opts = mutableListOf(
            "--no-check-certificates" to ""
        )
        if (settings.preferNoWatermark) {
            opts += "--format-sort" to "res,ext:mp4:m4a,+codec:h264"
        }
        return opts
    }

    override fun buildFormatSelector(
        requestedHeight: Int,
        format: OutputFormat,
        preferNoWatermark: Boolean,
        preferCompactSize: Boolean
    ): String {
        if (format != OutputFormat.MP4) {
            return super.buildFormatSelector(requestedHeight, format, preferNoWatermark, preferCompactSize)
        }
        return if (preferNoWatermark) {
            "best[format_note!*='watermark'][vcodec!=none][acodec!=none]/bestvideo[format_note!*='watermark']+bestaudio/best[vcodec!=none][acodec!=none]/bestvideo+bestaudio/best"
        } else {
            super.buildFormatSelector(requestedHeight, format, preferNoWatermark, preferCompactSize)
        }
    }

    override fun buildFallbackOptionSets(settings: SiteSettings): List<List<Pair<String, String>>> = listOf(
        listOf("--extractor-args" to "tiktok:api_hostname=api22-normal-c-useast2a.tiktokv.com"),
        listOf("--extractor-args" to "tiktok:api_hostname=api16-normal-c-useast1a.tiktokv.com")
    )
}

object InstagramModule : SiteModule {
    override val id = SiteId.INSTAGRAM
    override val nameAr = "إنستجرام"
    override val nameEn = "Instagram"
    override val descriptionAr = "ريلز، منشورات عامة، ومقاطع IGTV بجودة كاملة"
    override val descriptionEn = "Reels, public posts, and videos in full quality"
    override val badgeText = "IG"
    override val accentColorHex = 0xFFE1306C
    override val secondaryColorHex = 0xFF833AB4
    override val supportedExamples = listOf("instagram.com/reel", "instagram.com/p", "instagr.am")
    override val supportsWatermarkFreeOption = false
    override val supportsPlaylists = false
    override val defaultQualityHeight = 0
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("instagram.com", "instagr.am", "ddinstagram.com")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--no-check-certificates" to ""
    )
}

object FacebookModule : SiteModule {
    override val id = SiteId.FACEBOOK
    override val nameAr = "فيسبوك"
    override val nameEn = "Facebook"
    override val descriptionAr = "فيديوهات عامة، ريلز، وروابط Watch و Share"
    override val descriptionEn = "Public videos, Reels, Watch and Share links"
    override val badgeText = "FB"
    override val accentColorHex = 0xFF1877F2
    override val secondaryColorHex = 0xFF0C4A9E
    override val supportedExamples = listOf("facebook.com", "fb.watch", "fb.com/share")
    override val supportsWatermarkFreeOption = false
    override val supportsPlaylists = false
    override val defaultQualityHeight = 1080
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("facebook.com", "fb.watch", "fb.com", "m.facebook.com")

    override fun normalizeUrl(url: String): String {
        return url.trim().replace("://m.facebook.com", "://www.facebook.com")
    }

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--no-check-certificates" to ""
    )
}

object XTwitterModule : SiteModule {
    override val id = SiteId.X_TWITTER
    override val nameAr = "إكس / تويتر"
    override val nameEn = "X / Twitter"
    override val descriptionAr = "فيديوهات التغريدات وGIF بجودة MP4 عالية"
    override val descriptionEn = "Tweet videos and GIFs in high quality MP4"
    override val badgeText = "X"
    override val accentColorHex = 0xFFE2E8F0
    override val secondaryColorHex = 0xFF334155
    override val supportedExamples = listOf("x.com", "twitter.com", "fxtwitter.com")
    override val supportsWatermarkFreeOption = false
    override val supportsPlaylists = false
    override val defaultQualityHeight = 1080
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("x.com", "twitter.com", "mobile.twitter.com", "t.co", "fxtwitter.com", "vxtwitter.com")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--no-check-certificates" to ""
    )
}

object RedditPinterestModule : SiteModule {
    override val id = SiteId.REDDIT_PINTEREST
    override val nameAr = "ريديت وبينترست"
    override val nameEn = "Reddit & Pinterest"
    override val descriptionAr = "دمج فيديو وصوت Reddit DASH وفيديوهات Pinterest"
    override val descriptionEn = "Reddit DASH video+audio merge and Pinterest video pins"
    override val badgeText = "RP"
    override val accentColorHex = 0xFFFF6B2B
    override val secondaryColorHex = 0xFFE60023
    override val supportedExamples = listOf("reddit.com", "v.redd.it", "pinterest.com", "pin.it")
    override val supportsWatermarkFreeOption = false
    override val supportsPlaylists = false
    override val defaultQualityHeight = 1080
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("reddit.com", "redd.it", "v.redd.it", "pinterest.com", "pin.it")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--no-check-certificates" to "",
        "--add-header" to "Accept-Language:en-US,en;q=0.9"
    )
}

object StreamingPlatformsModule : SiteModule {
    override val id = SiteId.TWITCH_VIMEO_DAILYMOTION
    override val nameAr = "تويتش وفييميو"
    override val nameEn = "Twitch, Vimeo & DM"
    override val descriptionAr = "مقاطع Twitch وVimeo وDailymotion العامة"
    override val descriptionEn = "Public Twitch clips/VODs, Vimeo, and Dailymotion"
    override val badgeText = "TV"
    override val accentColorHex = 0xFF9146FF
    override val secondaryColorHex = 0xFF1AB7EA
    override val supportedExamples = listOf("twitch.tv", "clips.twitch.tv", "vimeo.com", "dailymotion.com")
    override val supportsWatermarkFreeOption = false
    override val supportsPlaylists = true
    override val defaultQualityHeight = 1080
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords = listOf("twitch.tv", "vimeo.com", "dailymotion.com", "dai.ly")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--no-check-certificates" to ""
    )
}

object GenericDirectModule : SiteModule {
    override val id = SiteId.GENERIC
    override val nameAr = "البحث العام / أي موقع"
    override val nameEn = "Smart Search / Any Site"
    override val descriptionAr = "بحث بالكلمات أو أي رابط من +1000 موقع + استخراج ذكي للـ MP4/M3U8/MPD"
    override val descriptionEn = "Keyword search, 1000+ sites, and smart HTML/HLS/DASH video detection"
    override val badgeText = "ALL"
    override val accentColorHex = 0xFF10B981
    override val secondaryColorHex = 0xFF0EA5E9
    override val supportedExamples = listOf("ابحث بالكلمات أو الصق أي رابط", "MP4 / M3U8 / MPD / WebM")
    override val supportsWatermarkFreeOption = false
    override val supportsCompactSizeOption = true
    override val supportsPlaylists = true
    override val defaultQualityHeight = 0
    override val defaultFormat = OutputFormat.MP4
    override val hostKeywords: List<String> = emptyList()

    override fun matchesUrl(url: String): Boolean = url.startsWith("http://") || url.startsWith("https://")

    override fun buildBaseOptions(settings: SiteSettings): List<Pair<String, String>> = listOf(
        "--no-check-certificates" to ""
    )
}

object SiteRegistry {
    val allModules: List<SiteModule> = listOf(
        YouTubeModule,
        TikTokModule,
        InstagramModule,
        FacebookModule,
        XTwitterModule,
        RedditPinterestModule,
        StreamingPlatformsModule,
        GenericDirectModule
    )

    fun byId(id: SiteId): SiteModule = allModules.first { it.id == id }

    fun detectForUrl(rawUrl: String): SiteModule {
        val url = rawUrl.trim()
        return allModules
            .filter { it.id != SiteId.GENERIC }
            .firstOrNull { it.matchesUrl(url) }
            ?: GenericDirectModule
    }

    fun isDirectMediaUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return clean.endsWith(".mp4") ||
            clean.endsWith(".m3u8") ||
            clean.endsWith(".mpd") ||
            clean.endsWith(".webm") ||
            clean.endsWith(".mkv") ||
            clean.endsWith(".mov") ||
            clean.endsWith(".mp3") ||
            clean.endsWith(".m4a")
    }

    fun isLikelyPlaylistUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("list=") ||
            lower.contains("/playlist") ||
            lower.contains("/sets/") ||
            lower.contains("/channel/") ||
            lower.contains("/videos") ||
            (lower.contains("tiktok.com/@") && !lower.contains("/video/"))
    }

    fun extractUrlsFromText(text: String): List<String> {
        val regex = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+")
        return regex.findAll(text)
            .map { it.value.trimEnd('.', ',', ')', ']', ';', '"', '\'') }
            .distinct()
            .toList()
    }
}
