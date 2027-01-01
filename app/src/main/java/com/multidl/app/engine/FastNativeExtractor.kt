package com.multidl.app.engine

import android.util.Log
import com.multidl.app.core.AudioTrackOption
import com.multidl.app.core.CodecPreference
import com.multidl.app.core.MediaAnalysisResult
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SearchResultItem
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import com.multidl.app.core.VideoFormatOption
import com.multidl.app.sites.SiteModule
import com.multidl.app.sites.SiteRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object FastNativeExtractor {

    private const val TAG = "MultiDL.FastExtract"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val YT_VIDEO_ID_PATTERNS = listOf(
        Regex("[?&]v=([a-zA-Z0-9_-]{11})"),
        Regex("youtu\\.be/([a-zA-Z0-9_-]{11})"),
        Regex("youtube\\.com/shorts/([a-zA-Z0-9_-]{11})"),
        Regex("youtube\\.com/embed/([a-zA-Z0-9_-]{11})"),
        Regex("youtube\\.com/live/([a-zA-Z0-9_-]{11})")
    )

    fun extractYouTubeVideoId(url: String): String? {
        if (url.contains("/playlist", ignoreCase = true)) return null
        for (p in YT_VIDEO_ID_PATTERNS) {
            val id = p.find(url)?.groupValues?.getOrNull(1)
            if (id != null) return id
        }
        return null
    }

    // =========================================================================
    // 1. YOUTUBE INSTANT EXTRACTOR (InnerTube HTTP/2)
    // =========================================================================
    fun analyzeYouTubeFast(
        rawUrl: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings
    ): MediaAnalysisResult? {
        val videoId = extractYouTubeVideoId(rawUrl) ?: return null

        val clients = listOf(
            InnerTubeClient(
                name = "ANDROID_VR",
                version = "1.65.10",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                extraFields = """"deviceMake":"Oculus","deviceModel":"Quest 3","osName":"Android","osVersion":"12L","androidSdkVersion":32"""
            ),
            InnerTubeClient(
                name = "IOS",
                version = "20.10.4",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                extraFields = """"deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82""""
            )
        )

        for (client in clients) {
            val result = runCatching {
                val payload = """
                    {
                      "videoId": "$videoId",
                      "context": {
                        "client": {
                          "clientName": "${client.name}",
                          "clientVersion": "${client.version}",
                          ${client.extraFields},
                          "hl": "en",
                          "gl": "US"
                        }
                      },
                      "contentCheckOk": true,
                      "racyCheckOk": true
                    }
                """.trimIndent()

                val responseText = postJson(
                    "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                    payload,
                    client.userAgent
                ) ?: return@runCatching null

                parseInnerTubePlayer(responseText, rawUrl, videoId, siteModule, siteSettings, client.userAgent)
            }.onFailure {
                Log.w(TAG, "Fast YouTube (${client.name}) failed: ${it.message}")
            }.getOrNull()

            if (result != null && result.videoOptions.isNotEmpty()) {
                return result
            }
        }
        return null
    }

    // =========================================================================
    // 2. TIKTOK INSTANT EXTRACTOR (< 1.2s, HD No-Watermark + Audio)
    // =========================================================================
    fun analyzeTikTokFast(
        rawUrl: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings
    ): MediaAnalysisResult? {
        return runCatching {
            val encoded = URLEncoder.encode(rawUrl.trim(), "UTF-8")
            val body = getText(
                "https://www.tikwm.com/api/?url=$encoded&hd=1",
                extraHeaders = mapOf("Accept" to "application/json")
            ) ?: return@runCatching null

            val root = json.parseToJsonElement(body).jsonObject
            val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
            if (code != 0) return@runCatching null
            val data = root["data"]?.jsonObject ?: return@runCatching null

            val title = data["title"]?.jsonPrimitive?.contentOrNull?.trim()?.ifBlank { null } ?: "TikTok Video"
            val author = data["author"]?.jsonObject?.get("nickname")?.jsonPrimitive?.contentOrNull
                ?: data["author"]?.jsonObject?.get("unique_id")?.jsonPrimitive?.contentOrNull
            val duration = data["duration"]?.jsonPrimitive?.longOrNull
            val cover = data["origin_cover"]?.jsonPrimitive?.contentOrNull
                ?: data["cover"]?.jsonPrimitive?.contentOrNull

            val hdUrl = data["hdplay"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val sdNoWmUrl = data["play"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val wmUrl = data["wmplay"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val musicUrl = data["music"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                ?: data["music_info"]?.jsonObject?.get("play")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }

            val hdSize = data["hd_size"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }
            val sdSize = data["size"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }
            val wmSize = data["wm_size"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }

            val videoOptions = mutableListOf<VideoFormatOption>()
            val headers = mapOf("User-Agent" to MOBILE_UA, "Referer" to "https://www.tiktok.com/")

            if (!hdUrl.isNullOrBlank()) {
                videoOptions += VideoFormatOption(
                    formatId = "tt_hd",
                    label = "HD (1080p • No Watermark)",
                    height = 1080,
                    fps = null,
                    vcodec = "h264",
                    acodec = "aac",
                    ext = "mp4",
                    fileSizeBytes = hdSize,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = siteModule.buildFormatSelector(1080, OutputFormat.MP4, true),
                    estimatedTotalBytes = hdSize,
                    isExactSize = hdSize != null,
                    directVideoUrl = hdUrl,
                    directAudioUrl = null,
                    expectedVideoBytes = hdSize ?: 0L,
                    httpHeaders = headers
                )
            }
            if (!sdNoWmUrl.isNullOrBlank() && sdNoWmUrl != hdUrl) {
                videoOptions += VideoFormatOption(
                    formatId = "tt_sd",
                    label = "HD (720p • No Watermark)",
                    height = 720,
                    fps = null,
                    vcodec = "h264",
                    acodec = "aac",
                    ext = "mp4",
                    fileSizeBytes = sdSize,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = siteModule.buildFormatSelector(720, OutputFormat.MP4, true),
                    estimatedTotalBytes = sdSize,
                    isExactSize = sdSize != null,
                    directVideoUrl = sdNoWmUrl,
                    directAudioUrl = null,
                    expectedVideoBytes = sdSize ?: 0L,
                    httpHeaders = headers
                )
            }
            if (!wmUrl.isNullOrBlank() && (!siteSettings.preferNoWatermark || videoOptions.isEmpty())) {
                videoOptions += VideoFormatOption(
                    formatId = "tt_wm",
                    label = "Standard (Watermark)",
                    height = 576,
                    fps = null,
                    vcodec = "h264",
                    acodec = "aac",
                    ext = "mp4",
                    fileSizeBytes = wmSize,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = "best",
                    estimatedTotalBytes = wmSize,
                    isExactSize = wmSize != null,
                    directVideoUrl = wmUrl,
                    directAudioUrl = null,
                    expectedVideoBytes = wmSize ?: 0L,
                    httpHeaders = headers
                )
            }

            if (videoOptions.isEmpty()) return@runCatching null

            val audioOptions = listOf(
                VideoFormatOption(
                    formatId = "tt_m4a",
                    label = "M4A • Original Audio",
                    height = 0,
                    fps = null,
                    vcodec = null,
                    acodec = "aac",
                    ext = "m4a",
                    fileSizeBytes = null,
                    isAudioOnly = true,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.M4A,
                    formatSelector = "bestaudio/best",
                    estimatedTotalBytes = null,
                    directAudioUrl = musicUrl ?: sdNoWmUrl ?: hdUrl,
                    httpHeaders = headers
                ),
                VideoFormatOption(
                    formatId = "tt_mp3",
                    label = "MP3 • High Quality",
                    height = 0,
                    fps = null,
                    vcodec = null,
                    acodec = "mp3",
                    ext = "mp3",
                    fileSizeBytes = null,
                    isAudioOnly = true,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP3,
                    formatSelector = "bestaudio/best",
                    estimatedTotalBytes = null,
                    directAudioUrl = musicUrl ?: sdNoWmUrl ?: hdUrl,
                    httpHeaders = headers
                )
            )

            MediaAnalysisResult(
                url = rawUrl,
                siteId = SiteId.TIKTOK,
                title = title,
                uploader = author,
                durationSeconds = duration,
                thumbnailUrl = cover,
                isPlaylist = false,
                isDirectStream = false,
                videoOptions = videoOptions,
                audioOptions = audioOptions
            )
        }.onFailure {
            Log.w(TAG, "Fast TikTok failed: ${it.message}")
        }.getOrNull()
    }

    // =========================================================================
    // 3. X / TWITTER INSTANT EXTRACTOR (< 0.9s via FxTwitter / VxTwitter API)
    // =========================================================================
    fun analyzeTwitterFast(rawUrl: String, siteModule: SiteModule): MediaAnalysisResult? {
        val statusMatch = Regex("(?:twitter\\.com|x\\.com)/([^/]+)/status/(\\d+)", RegexOption.IGNORE_CASE)
            .find(rawUrl) ?: return null
        val user = statusMatch.groupValues[1]
        val tweetId = statusMatch.groupValues[2]

        return runCatching {
            val body = getText("https://api.fxtwitter.com/$user/status/$tweetId", mapOf("Accept" to "application/json"))
                ?: getText("https://api.vxtwitter.com/$user/status/$tweetId", mapOf("Accept" to "application/json"))
                ?: return@runCatching null

            val root = json.parseToJsonElement(body).jsonObject
            val tweet = root["tweet"]?.jsonObject ?: root
            val text = tweet["text"]?.jsonPrimitive?.contentOrNull?.trim()?.ifBlank { null }
                ?: "X Video #$tweetId"
            val author = tweet["author"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: tweet["user_name"]?.jsonPrimitive?.contentOrNull
                ?: "@$user"

            val videoOptions = mutableListOf<VideoFormatOption>()
            var duration: Long? = null
            var thumb: String? = null
            val seenHeights = mutableSetOf<Int>()

            // FxTwitter structure
            val fxVideos = tweet["media"]?.jsonObject?.get("videos")?.jsonArray.orEmpty()
            val firstVideo = fxVideos.firstOrNull()?.jsonObject
            if (firstVideo != null) {
                duration = firstVideo["duration"]?.jsonPrimitive?.doubleOrNull?.toLong()
                thumb = firstVideo["thumbnail_url"]?.jsonPrimitive?.contentOrNull
                val variants = firstVideo["variants"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
                variants.filter {
                    it["content_type"]?.jsonPrimitive?.contentOrNull?.contains("mp4", true) == true
                }.sortedByDescending {
                    it["bitrate"]?.jsonPrimitive?.longOrNull ?: 0L
                }.forEachIndexed { idx, v ->
                    val vUrl = v["url"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    val resMatch = Regex("/(\\d+)x(\\d+)/").find(vUrl)
                    val h = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: (1080 - idx * 240).coerceAtLeast(360)
                    if (seenHeights.add(h)) {
                        val label = when {
                            h >= 1080 -> "Full HD (${h}p)"
                            h >= 720 -> "HD (${h}p)"
                            else -> "${h}p"
                        }
                        videoOptions += VideoFormatOption(
                            formatId = "x_${h}p",
                            label = label,
                            height = h,
                            fps = null,
                            vcodec = "h264",
                            acodec = "aac",
                            ext = "mp4",
                            fileSizeBytes = null,
                            isAudioOnly = false,
                            hasEmbeddedAudio = true,
                            outputFormat = OutputFormat.MP4,
                            formatSelector = "best[height<=$h]/best",
                            estimatedTotalBytes = null,
                            directVideoUrl = vUrl,
                            httpHeaders = mapOf("User-Agent" to MOBILE_UA)
                        )
                    }
                }
                if (videoOptions.isEmpty()) {
                    val fallbackUrl = firstVideo["url"]?.jsonPrimitive?.contentOrNull
                    if (!fallbackUrl.isNullOrBlank()) {
                        val h = firstVideo["height"]?.jsonPrimitive?.intOrNull ?: 720
                        videoOptions += VideoFormatOption(
                            formatId = "x_best",
                            label = "HD (${h}p)",
                            height = h,
                            fps = null,
                            vcodec = "h264",
                            acodec = "aac",
                            ext = "mp4",
                            fileSizeBytes = null,
                            isAudioOnly = false,
                            hasEmbeddedAudio = true,
                            outputFormat = OutputFormat.MP4,
                            formatSelector = "best",
                            estimatedTotalBytes = null,
                            directVideoUrl = fallbackUrl,
                            httpHeaders = mapOf("User-Agent" to MOBILE_UA)
                        )
                    }
                }
            }

            // VxTwitter fallback structure
            if (videoOptions.isEmpty()) {
                val vxMedia = tweet["media_extended"]?.jsonArray.orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .firstOrNull { it["type"]?.jsonPrimitive?.contentOrNull == "video" }
                val vxUrl = vxMedia?.get("url")?.jsonPrimitive?.contentOrNull
                if (!vxUrl.isNullOrBlank()) {
                    thumb = vxMedia["thumbnail_url"]?.jsonPrimitive?.contentOrNull
                    duration = (vxMedia["duration_millis"]?.jsonPrimitive?.longOrNull ?: 0L) / 1000L
                    videoOptions += VideoFormatOption(
                        formatId = "x_vx",
                        label = "Best MP4",
                        height = 720,
                        fps = null,
                        vcodec = "h264",
                        acodec = "aac",
                        ext = "mp4",
                        fileSizeBytes = null,
                        isAudioOnly = false,
                        hasEmbeddedAudio = true,
                        outputFormat = OutputFormat.MP4,
                        formatSelector = "best",
                        estimatedTotalBytes = null,
                        directVideoUrl = vxUrl,
                        httpHeaders = mapOf("User-Agent" to MOBILE_UA)
                    )
                }
            }

            if (videoOptions.isEmpty()) return@runCatching null
            val firstDirect = videoOptions.first().directVideoUrl

            MediaAnalysisResult(
                url = rawUrl,
                siteId = siteModule.id,
                title = text.take(100),
                uploader = author,
                durationSeconds = duration,
                thumbnailUrl = thumb,
                isPlaylist = false,
                isDirectStream = false,
                videoOptions = videoOptions.sortedByDescending { it.height },
                audioOptions = defaultAudioList(directAudioUrl = firstDirect)
            )
        }.onFailure {
            Log.w(TAG, "Fast Twitter failed: ${it.message}")
        }.getOrNull()
    }

    // =========================================================================
    // 4. FACEBOOK INSTANT EXTRACTOR (< 1.5s Direct HTML HD/SD Stream Parser)
    // =========================================================================
    fun analyzeFacebookFast(
        rawUrl: String,
        siteModule: SiteModule,
        cookieHeader: String? = null
    ): MediaAnalysisResult? {
        return runCatching {
            val headers = linkedMapOf(
                "User-Agent" to DESKTOP_UA,
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Accept-Language" to "en-US,en;q=0.9",
                "Sec-Fetch-Mode" to "navigate"
            )
            if (!cookieHeader.isNullOrBlank()) headers["Cookie"] = cookieHeader

            val html = getText(rawUrl, headers, maxBytes = 1_600_000) ?: return@runCatching null

            fun unescapeFb(s: String): String = s
                .replace("\\/", "/")
                .replace("\\u0025", "%")
                .replace("\\u0026", "&")
                .replace("&amp;", "&")
                .trim()

            val hdUrl = listOf(
                Regex("\"browser_native_hd_url\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"playable_url_quality_hd\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"hd_src_no_ratelimit\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"hd_src\"\\s*:\\s*\"([^\"]+)\"")
            ).firstNotNullOfOrNull { it.find(html)?.groupValues?.getOrNull(1) }
                ?.let(::unescapeFb)?.takeIf { it.startsWith("http") }

            val sdUrl = listOf(
                Regex("\"browser_native_sd_url\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"playable_url\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"sd_src_no_ratelimit\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"sd_src\"\\s*:\\s*\"([^\"]+)\"")
            ).firstNotNullOfOrNull { it.find(html)?.groupValues?.getOrNull(1) }
                ?.let(::unescapeFb)?.takeIf { it.startsWith("http") }

            if (hdUrl == null && sdUrl == null) return@runCatching null

            val title = Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.trim()
                ?: Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.trim()
                ?: "Facebook Video"

            val thumb = Regex("<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")

            val dlHeaders = buildMap {
                put("User-Agent", DESKTOP_UA)
                if (!cookieHeader.isNullOrBlank()) put("Cookie", cookieHeader)
            }

            val options = mutableListOf<VideoFormatOption>()
            if (!hdUrl.isNullOrBlank()) {
                val sz = headContentLength(hdUrl)
                options += VideoFormatOption(
                    formatId = "fb_hd",
                    label = "HD (720p/1080p)",
                    height = 1080,
                    fps = null,
                    vcodec = "h264",
                    acodec = "aac",
                    ext = "mp4",
                    fileSizeBytes = sz,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = "best[height<=1080]/best",
                    estimatedTotalBytes = sz,
                    isExactSize = sz != null,
                    directVideoUrl = hdUrl,
                    expectedVideoBytes = sz ?: 0L,
                    httpHeaders = dlHeaders
                )
            }
            if (!sdUrl.isNullOrBlank() && sdUrl != hdUrl) {
                val sz = headContentLength(sdUrl)
                options += VideoFormatOption(
                    formatId = "fb_sd",
                    label = "SD (480p)",
                    height = 480,
                    fps = null,
                    vcodec = "h264",
                    acodec = "aac",
                    ext = "mp4",
                    fileSizeBytes = sz,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = "best[height<=480]/best",
                    estimatedTotalBytes = sz,
                    isExactSize = sz != null,
                    directVideoUrl = sdUrl,
                    expectedVideoBytes = sz ?: 0L,
                    httpHeaders = dlHeaders
                )
            }

            MediaAnalysisResult(
                url = rawUrl,
                siteId = siteModule.id,
                title = title.take(110),
                uploader = "Facebook",
                durationSeconds = null,
                thumbnailUrl = thumb,
                isPlaylist = false,
                isDirectStream = false,
                videoOptions = options,
                audioOptions = defaultAudioList(directAudioUrl = hdUrl ?: sdUrl)
            )
        }.onFailure {
            Log.w(TAG, "Fast Facebook failed: ${it.message}")
        }.getOrNull()
    }

    // =========================================================================
    // 5. INSTAGRAM INSTANT EXTRACTOR (< 1.5s Embed/Reel Direct Parser)
    // =========================================================================
    fun analyzeInstagramFast(
        rawUrl: String,
        siteModule: SiteModule,
        cookieHeader: String? = null
    ): MediaAnalysisResult? {
        val code = Regex("instagram\\.com/(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
            .find(rawUrl)?.groupValues?.getOrNull(1) ?: return null

        return runCatching {
            val headers = linkedMapOf(
                "User-Agent" to DESKTOP_UA,
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            )
            if (!cookieHeader.isNullOrBlank()) headers["Cookie"] = cookieHeader

            val html = getText("https://www.instagram.com/p/$code/embed/captioned/", headers, maxBytes = 900_000)
                ?: return@runCatching null

            fun unescapeIg(s: String): String = s
                .replace("\\/", "/")
                .replace("\\u0026", "&")
                .replace("&amp;", "&")
                .trim()

            val videoUrl = listOf(
                Regex("\"video_url\"\\s*:\\s*\"([^\"]+)\""),
                Regex("\"contentUrl\"\\s*:\\s*\"([^\"]+\\.mp4[^\"]*)\""),
                Regex("<video[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            ).firstNotNullOfOrNull { it.find(html)?.groupValues?.getOrNull(1) }
                ?.let(::unescapeIg)?.takeIf { it.startsWith("http") }
                ?: return@runCatching null

            val thumb = Regex("\"display_url\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                ?.let(::unescapeIg)
                ?: Regex("class=\"EmbeddedMediaImage\"[^>]+src=\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                    ?.replace("&amp;", "&")

            val author = Regex("\"username\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
                ?.let { "@$it" } ?: "Instagram"
            val title = Regex("class=\"Caption\"[^>]*>.*?<br\\s*/?>\\s*([^<]{3,120})", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }
                ?: "Instagram Reel ($code)"

            val sz = headContentLength(videoUrl)
            val dlHeaders = mapOf("User-Agent" to DESKTOP_UA, "Referer" to "https://www.instagram.com/")

            val opt = VideoFormatOption(
                formatId = "ig_hd",
                label = "HD MP4 (Original)",
                height = 1080,
                fps = null,
                vcodec = "h264",
                acodec = "aac",
                ext = "mp4",
                fileSizeBytes = sz,
                isAudioOnly = false,
                hasEmbeddedAudio = true,
                outputFormat = OutputFormat.MP4,
                formatSelector = "best",
                estimatedTotalBytes = sz,
                isExactSize = sz != null,
                directVideoUrl = videoUrl,
                expectedVideoBytes = sz ?: 0L,
                httpHeaders = dlHeaders
            )

            MediaAnalysisResult(
                url = rawUrl,
                siteId = siteModule.id,
                title = title,
                uploader = author,
                durationSeconds = null,
                thumbnailUrl = thumb,
                isPlaylist = false,
                isDirectStream = false,
                videoOptions = listOf(opt),
                audioOptions = defaultAudioList(directAudioUrl = videoUrl)
            )
        }.onFailure {
            Log.w(TAG, "Fast Instagram failed: ${it.message}")
        }.getOrNull()
    }

    private fun parseInnerTubePlayer(
        responseText: String,
        rawUrl: String,
        videoId: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings,
        clientUa: String
    ): MediaAnalysisResult? {
        val root = json.parseToJsonElement(responseText).jsonObject
        val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") return null

        val details = root["videoDetails"]?.jsonObject ?: return null
        val title = details["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: "YouTube Video"
        val author = details["author"]?.jsonPrimitive?.contentOrNull
        val duration = details["lengthSeconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
        val thumb = details["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
            ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        val hasCaptions = root["captions"]?.jsonObject
            ?.get("playerCaptionsTracklistRenderer")?.jsonObject
            ?.get("captionTracks")?.jsonArray?.isNotEmpty() == true

        val streamingData = root["streamingData"]?.jsonObject ?: return null
        val combined = mutableListOf<JsonObject>()
        streamingData["formats"]?.jsonArray?.mapNotNull { it as? JsonObject }?.let { combined.addAll(it) }
        streamingData["adaptiveFormats"]?.jsonArray?.mapNotNull { it as? JsonObject }?.let { combined.addAll(it) }
        if (combined.isEmpty()) return null

        val codecPref = siteSettings.effectiveCodec()
        val headers = mapOf("User-Agent" to clientUa)

        val audioStreams = combined.filter { obj ->
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            mime.startsWith("audio/") && obj["url"]?.jsonPrimitive?.contentOrNull != null
        }

        val audioTracksByLang = linkedMapOf<String, AudioTrackOption>()
        for (obj in audioStreams) {
            val audioTrack = obj["audioTrack"]?.jsonObject
            val displayName = audioTrack?.get("displayName")?.jsonPrimitive?.contentOrNull
            val trackId = audioTrack?.get("id")?.jsonPrimitive?.contentOrNull
            val isDefault = audioTrack?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull == true
            val isOriginal = isDefault || displayName?.contains("original", ignoreCase = true) == true
            val langKey = trackId?.substringBefore('.')?.lowercase() ?: if (isOriginal) "orig" else continue
            val itag = obj["itag"]?.jsonPrimitive?.intOrNull?.toString() ?: continue
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val directUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: continue
            val bytes = extractContentLength(obj, duration)

            val existing = audioTracksByLang[langKey]
            val isBetter = existing == null || mime.contains("mp4a")
            if (isBetter) {
                audioTracksByLang[langKey] = AudioTrackOption(
                    formatId = itag,
                    languageCode = langKey,
                    label = displayName ?: langKey.uppercase(),
                    isOriginal = isOriginal,
                    directUrl = directUrl,
                    fileSizeBytes = bytes
                )
            }
        }
        val audioTracks = audioTracksByLang.values.sortedByDescending { it.isOriginal }

        val bestAudio = audioStreams.maxByOrNull { obj ->
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val bitrate = (obj["bitrate"]?.jsonPrimitive?.longOrNull ?: 0L).coerceAtMost(192_000L)
            val audioTrack = obj["audioTrack"]?.jsonObject
            val displayName = audioTrack?.get("displayName")?.jsonPrimitive?.contentOrNull.orEmpty()
            val isDefault = audioTrack?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull
            var score = bitrate.toDouble()
            if (audioTrack == null || isDefault == true || displayName.contains("original", ignoreCase = true)) {
                score += 10_000_000.0
            }
            if (mime.contains("mp4a") || mime.contains("audio/mp4")) score += 1_000_000.0
            if ((obj["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L) > 0L) score += 200_000.0
            score
        }
        val bestAudioItag = bestAudio?.get("itag")?.jsonPrimitive?.intOrNull?.toString()
        val bestAudioUrl = bestAudio?.get("url")?.jsonPrimitive?.contentOrNull
        val bestAudioBytes = extractContentLength(bestAudio, duration)
        val bestAudioExact = (bestAudio?.get("contentLength")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L) > 0L

        val bestByHeight = linkedMapOf<Int, JsonObject>()
        for (obj in combined) {
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            if (!mime.startsWith("video/")) continue
            if (obj["url"]?.jsonPrimitive?.contentOrNull == null) continue
            val height = obj["height"]?.jsonPrimitive?.intOrNull ?: continue
            if (height <= 0) continue

            val existing = bestByHeight[height]
            if (existing == null ||
                scoreInnerTubeVideo(obj, duration, codecPref) >
                scoreInnerTubeVideo(existing, duration, codecPref)
            ) {
                bestByHeight[height] = obj
            }
        }

        if (bestByHeight.isEmpty()) return null

        val videoOptions = bestByHeight.entries
            .sortedByDescending { it.key }
            .map { (height, obj) ->
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull?.toString() ?: "${height}p"
                val directVideoUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val codecRaw = Regex("codecs=\"([^\"]+)\"").find(mime)?.groupValues?.getOrNull(1).orEmpty()
                val hasAudio = codecRaw.contains(",")
                val vcodec = codecRaw.substringBefore(',').substringBefore('.').trim().lowercase().ifBlank { "mp4" }
                val fps = obj["fps"]?.jsonPrimitive?.intOrNull
                val exactVideoBytes = obj["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()?.takeIf { it > 0L }
                val videoBytes = exactVideoBytes ?: extractContentLength(obj, duration)
                val totalBytes = when {
                    videoBytes == null -> null
                    hasAudio -> videoBytes
                    bestAudioBytes != null -> videoBytes + bestAudioBytes
                    else -> videoBytes
                }
                val isExact = exactVideoBytes != null && (hasAudio || bestAudioExact)

                val resLabel = when {
                    height >= 2160 -> "4K (${height}p)"
                    height >= 1440 -> "2K (${height}p)"
                    height >= 1080 -> "Full HD (${height}p)"
                    height >= 720 -> "HD (${height}p)"
                    else -> "${height}p"
                }
                val fpsPart = if (fps != null && fps > 30) " • ${fps}fps" else ""
                val fallbackSelector = siteModule.buildFormatSelector(
                    requestedHeight = height,
                    format = OutputFormat.MP4,
                    preferNoWatermark = siteSettings.preferNoWatermark,
                    preferCompactSize = siteSettings.preferCompactSize,
                    codecPreference = codecPref
                )
                val exactSelector = when {
                    hasAudio -> "$itag/$fallbackSelector"
                    !bestAudioItag.isNullOrBlank() -> "$itag+$bestAudioItag/$fallbackSelector"
                    else -> "$itag+bestaudio[acodec^=mp4a]/$fallbackSelector"
                }

                VideoFormatOption(
                    formatId = itag,
                    label = "$resLabel$fpsPart",
                    height = height,
                    fps = fps,
                    vcodec = vcodec,
                    acodec = "mp4a",
                    ext = "mp4",
                    fileSizeBytes = videoBytes,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = exactSelector,
                    estimatedTotalBytes = totalBytes,
                    isExactSize = isExact,
                    directVideoUrl = directVideoUrl,
                    directAudioUrl = if (hasAudio) null else bestAudioUrl,
                    expectedVideoBytes = videoBytes ?: 0L,
                    expectedAudioBytes = if (hasAudio) 0L else (bestAudioBytes ?: 0L),
                    httpHeaders = headers
                )
            }

        val audioOptions = listOf(
            VideoFormatOption(
                formatId = bestAudioItag ?: "audio_m4a",
                label = "M4A • Original Audio",
                height = 0,
                fps = null,
                vcodec = null,
                acodec = "m4a/aac",
                ext = "m4a",
                fileSizeBytes = bestAudioBytes,
                isAudioOnly = true,
                hasEmbeddedAudio = true,
                outputFormat = OutputFormat.M4A,
                formatSelector = if (!bestAudioItag.isNullOrBlank()) {
                    "$bestAudioItag/bestaudio[ext=m4a][protocol^=https]/bestaudio/best"
                } else {
                    "bestaudio[ext=m4a][protocol^=https]/bestaudio/best"
                },
                estimatedTotalBytes = bestAudioBytes,
                isExactSize = bestAudioExact,
                directVideoUrl = null,
                directAudioUrl = bestAudioUrl,
                expectedAudioBytes = bestAudioBytes ?: 0L,
                httpHeaders = headers
            ),
            VideoFormatOption(
                formatId = "audio_mp3",
                label = "MP3 • High Quality (V0)",
                height = 0,
                fps = null,
                vcodec = null,
                acodec = "mp3",
                ext = "mp3",
                fileSizeBytes = bestAudioBytes?.let { (it * 1.15).toLong() },
                isAudioOnly = true,
                hasEmbeddedAudio = true,
                outputFormat = OutputFormat.MP3,
                formatSelector = "bestaudio[protocol^=https]/bestaudio/best",
                estimatedTotalBytes = bestAudioBytes?.let { (it * 1.15).toLong() },
                isExactSize = false,
                directVideoUrl = null,
                directAudioUrl = bestAudioUrl,
                expectedAudioBytes = bestAudioBytes ?: 0L,
                httpHeaders = headers
            )
        )

        return MediaAnalysisResult(
            url = rawUrl,
            siteId = SiteId.YOUTUBE,
            title = title,
            uploader = author,
            durationSeconds = duration,
            thumbnailUrl = thumb,
            isPlaylist = false,
            isDirectStream = false,
            videoOptions = videoOptions,
            audioOptions = audioOptions,
            audioTracks = if (audioTracks.size > 1) audioTracks else emptyList(),
            hasSubtitles = hasCaptions
        )
    }

    private fun scoreInnerTubeVideo(
        obj: JsonObject,
        durationSeconds: Long?,
        codecPref: CodecPreference
    ): Double {
        val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val exactLen = obj["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val estBytes = extractContentLength(obj, durationSeconds)
        var score = if (exactLen > 0L) 5_000.0 else 0.0

        when (codecPref) {
            CodecPreference.COMPACT_VP9 -> {
                when {
                    mime.contains("vp9") || mime.contains("vp09") -> score += 2_600.0
                    mime.contains("av01") -> score += 2_100.0
                    mime.contains("avc1") -> score += 1_100.0
                }
                if (estBytes != null && estBytes > 0L) {
                    score -= (estBytes / (1024.0 * 1024.0)).coerceAtMost(1500.0)
                }
            }
            CodecPreference.SMALLEST_AV1 -> {
                when {
                    mime.contains("av01") -> score += 2_600.0
                    mime.contains("vp9") || mime.contains("vp09") -> score += 2_100.0
                    mime.contains("avc1") -> score += 800.0
                }
                if (mime.startsWith("video/mp4")) score += 250.0
                if (estBytes != null && estBytes > 0L) {
                    score -= (estBytes / (1024.0 * 1024.0)).coerceAtMost(1500.0)
                }
            }
            CodecPreference.COMPATIBLE_H264 -> {
                when {
                    mime.contains("avc1") -> score += 2_800.0
                    mime.contains("vp9") || mime.contains("vp09") -> score += 1_200.0
                    mime.contains("av01") -> score += 900.0
                }
                if (mime.startsWith("video/mp4")) score += 500.0
            }
        }
        return score
    }

    private fun extractContentLength(obj: JsonObject?, durationSeconds: Long?): Long? {
        if (obj == null) return null
        obj["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()?.let { if (it > 0L) return it }
        val bitrate = obj["averageBitrate"]?.jsonPrimitive?.longOrNull
            ?: obj["bitrate"]?.jsonPrimitive?.longOrNull
            ?: return null
        val dur = durationSeconds ?: return null
        return (bitrate / 8L) * dur
    }

    fun searchYouTubeFast(query: String): List<SearchResultItem>? {
        return runCatching {
            val escaped = query.trim().replace("\\", "\\\\").replace("\"", "\\\"")
            val payload = """
                {
                  "query": "$escaped",
                  "context": {
                    "client": {
                      "clientName": "WEB",
                      "clientVersion": "2.20250310.01.00",
                      "hl": "ar",
                      "gl": "EG"
                    }
                  }
                }
            """.trimIndent()
            val body = postJson(
                "https://www.youtube.com/youtubei/v1/search?prettyPrint=false",
                payload,
                DESKTOP_UA
            ) ?: return@runCatching null

            val root = json.parseToJsonElement(body)
            val results = mutableListOf<SearchResultItem>()
            val seenIds = mutableSetOf<String>()

            fun walk(elem: JsonElement) {
                if (results.size >= 15) return
                when (elem) {
                    is JsonObject -> {
                        val vr = elem["videoRenderer"] as? JsonObject
                        if (vr != null) {
                            val vid = vr["videoId"]?.jsonPrimitive?.contentOrNull
                            if (!vid.isNullOrBlank() && seenIds.add(vid)) {
                                val title = extractRunsText(vr["title"])
                                if (title.isNotBlank()) {
                                    val channel = extractRunsText(vr["ownerText"]).ifBlank {
                                        extractRunsText(vr["longBylineText"])
                                    }
                                    val lenStr = vr["lengthText"]?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull
                                    val thumb = vr["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray
                                        ?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                                        ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
                                    results += SearchResultItem(
                                        id = vid,
                                        title = title,
                                        url = "https://www.youtube.com/watch?v=$vid",
                                        uploader = channel.ifBlank { null },
                                        durationSeconds = parseDurationLabel(lenStr),
                                        thumbnailUrl = thumb
                                    )
                                }
                            }
                        } else {
                            elem.values.forEach { walk(it) }
                        }
                    }
                    is JsonArray -> elem.forEach { walk(it) }
                    else -> Unit
                }
            }

            walk(root)
            results.takeIf { it.isNotEmpty() }
        }.onFailure {
            Log.w(TAG, "Fast YouTube search failed: ${it.message}")
        }.getOrNull()
    }

    fun analyzeDailymotionFast(rawUrl: String, siteModule: SiteModule): MediaAnalysisResult? {
        val dmId = Regex("(?:dailymotion\\.com/video/|dai\\.ly/)([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
            .find(rawUrl)?.groupValues?.getOrNull(1) ?: return null
        return runCatching {
            val body = getText("https://www.dailymotion.com/player/metadata/video/$dmId") ?: return@runCatching null
            val root = json.parseToJsonElement(body).jsonObject
            if (root["error"] != null) return@runCatching null
            val title = root["title"]?.jsonPrimitive?.contentOrNull ?: "Dailymotion Video"
            val duration = root["duration"]?.jsonPrimitive?.doubleOrNull?.toLong()
            val owner = root["owner"]?.jsonObject?.get("screenname")?.jsonPrimitive?.contentOrNull
            val thumb = root["posters"]?.jsonObject?.values?.lastOrNull()?.jsonPrimitive?.contentOrNull
            val qualities = root["qualities"]?.jsonObject ?: return@runCatching null

            val options = mutableListOf<VideoFormatOption>()
            val autoUrl = qualities["auto"]?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            if (!autoUrl.isNullOrBlank()) {
                val m3u8 = getText(autoUrl)
                if (m3u8 != null && m3u8.contains("#EXT-X-STREAM-INF")) {
                    val seen = mutableSetOf<Int>()
                    m3u8.lines().forEach { line ->
                        if (line.startsWith("#EXT-X-STREAM-INF")) {
                            val h = Regex("RESOLUTION=(\\d+)x(\\d+)").find(line)?.groupValues?.getOrNull(2)?.toIntOrNull()
                            if (h != null && seen.add(h)) {
                                options += VideoFormatOption(
                                    formatId = "dm_${h}p",
                                    label = if (h >= 1080) "Full HD (${h}p)" else if (h >= 720) "HD (${h}p)" else "${h}p",
                                    height = h,
                                    fps = null,
                                    vcodec = "hls",
                                    acodec = "original",
                                    ext = "mp4",
                                    fileSizeBytes = null,
                                    isAudioOnly = false,
                                    hasEmbeddedAudio = true,
                                    outputFormat = OutputFormat.MP4,
                                    formatSelector = "best[height<=$h]/bestvideo[height<=$h]+bestaudio/best",
                                    estimatedTotalBytes = null
                                )
                            }
                        }
                    }
                }
            }
            if (options.isEmpty()) return@runCatching null
            MediaAnalysisResult(
                url = rawUrl,
                siteId = siteModule.id,
                title = title,
                uploader = owner,
                durationSeconds = duration,
                thumbnailUrl = thumb,
                isPlaylist = false,
                isDirectStream = false,
                videoOptions = options.sortedByDescending { it.height },
                audioOptions = defaultAudioList()
            )
        }.getOrNull()
    }

    fun analyzeRedditFast(rawUrl: String, siteModule: SiteModule): MediaAnalysisResult? {
        if (!rawUrl.contains("reddit.com/r/", ignoreCase = true) || !rawUrl.contains("/comments/", ignoreCase = true)) {
            return null
        }
        return runCatching {
            val clean = rawUrl.substringBefore('?').trimEnd('/')
            val body = getText("$clean.json?raw_json=1") ?: return@runCatching null
            val arr = json.parseToJsonElement(body).jsonArray
            val postData = arr.firstOrNull()?.jsonObject
                ?.get("data")?.jsonObject
                ?.get("children")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("data")?.jsonObject ?: return@runCatching null

            val redditVideo = postData["secure_media"]?.jsonObject?.get("reddit_video")?.jsonObject
                ?: postData["media"]?.jsonObject?.get("reddit_video")?.jsonObject
                ?: postData["crosspost_parent_list"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("secure_media")?.jsonObject?.get("reddit_video")?.jsonObject
                ?: return@runCatching null

            val title = postData["title"]?.jsonPrimitive?.contentOrNull ?: "Reddit Video"
            val author = postData["author"]?.jsonPrimitive?.contentOrNull?.let { "u/$it" }
            val duration = redditVideo["duration"]?.jsonPrimitive?.longOrNull
            val maxH = redditVideo["height"]?.jsonPrimitive?.intOrNull ?: 720
            val thumb = postData["thumbnail"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }

            val heights = listOf(1080, 720, 480, 360, 240).filter { it <= maxH }.ifEmpty { listOf(maxH) }
            val videoOptions = heights.map { h ->
                VideoFormatOption(
                    formatId = "reddit_${h}p",
                    label = if (h >= 1080) "Full HD (${h}p)" else if (h >= 720) "HD (${h}p)" else "${h}p",
                    height = h,
                    fps = null,
                    vcodec = "h264",
                    acodec = "original",
                    ext = "mp4",
                    fileSizeBytes = null,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = "bestvideo[height<=$h]+bestaudio/best[height<=$h]/bestvideo+bestaudio/best",
                    estimatedTotalBytes = null
                )
            }

            MediaAnalysisResult(
                url = rawUrl,
                siteId = siteModule.id,
                title = title,
                uploader = author,
                durationSeconds = duration,
                thumbnailUrl = thumb,
                isPlaylist = false,
                isDirectStream = false,
                videoOptions = videoOptions,
                audioOptions = defaultAudioList()
            )
        }.getOrNull()
    }

    fun analyzeDirectMediaFast(
        rawUrl: String,
        siteModule: SiteModule,
        refererUrl: String? = null
    ): MediaAnalysisResult? {
        if (!SiteRegistry.isDirectMediaUrl(rawUrl)) return null
        val path = rawUrl.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "mp4").lowercase()
        if (ext == "m3u8" || ext == "mpd") return null

        val headers = buildMap {
            if (!refererUrl.isNullOrBlank()) put("Referer", refererUrl)
        }
        val contentLength = headContentLength(rawUrl, refererUrl)
        val fileName = path.substringAfterLast('/').ifBlank { "direct_video.$ext" }
        val isAudio = ext in setOf("mp3", "m4a", "aac", "ogg", "opus")
        val opt = VideoFormatOption(
            formatId = "direct",
            label = "Direct ${ext.uppercase()}",
            height = 0,
            fps = null,
            vcodec = if (isAudio) null else ext,
            acodec = "original",
            ext = ext,
            fileSizeBytes = contentLength,
            isAudioOnly = isAudio,
            hasEmbeddedAudio = true,
            outputFormat = if (isAudio) OutputFormat.M4A else OutputFormat.MP4,
            formatSelector = "best",
            estimatedTotalBytes = contentLength,
            isExactSize = contentLength != null && contentLength > 0L,
            directVideoUrl = if (isAudio) null else rawUrl,
            directAudioUrl = if (isAudio) rawUrl else null,
            expectedVideoBytes = if (isAudio) 0L else (contentLength ?: 0L),
            expectedAudioBytes = if (isAudio) (contentLength ?: 0L) else 0L,
            httpHeaders = headers
        )
        return MediaAnalysisResult(
            url = rawUrl,
            siteId = siteModule.id,
            title = fileName.substringBeforeLast('.'),
            uploader = SiteModule.extractHost(rawUrl),
            durationSeconds = null,
            thumbnailUrl = null,
            isDirectStream = true,
            refererUrl = refererUrl,
            videoOptions = if (isAudio) emptyList() else listOf(opt),
            audioOptions = defaultAudioList(directAudioUrl = rawUrl)
        )
    }

    private fun defaultAudioList(directAudioUrl: String? = null): List<VideoFormatOption> = listOf(
        VideoFormatOption(
            formatId = "audio_m4a",
            label = "M4A • Original Audio",
            height = 0,
            fps = null,
            vcodec = null,
            acodec = "m4a/aac",
            ext = "m4a",
            fileSizeBytes = null,
            isAudioOnly = true,
            hasEmbeddedAudio = true,
            outputFormat = OutputFormat.M4A,
            formatSelector = "bestaudio[ext=m4a][protocol^=https]/bestaudio/best",
            estimatedTotalBytes = null,
            directAudioUrl = directAudioUrl
        ),
        VideoFormatOption(
            formatId = "audio_mp3",
            label = "MP3 • High Quality (V0)",
            height = 0,
            fps = null,
            vcodec = null,
            acodec = "mp3",
            ext = "mp3",
            fileSizeBytes = null,
            isAudioOnly = true,
            hasEmbeddedAudio = true,
            outputFormat = OutputFormat.MP3,
            formatSelector = "bestaudio[protocol^=https]/bestaudio/best",
            estimatedTotalBytes = null,
            directAudioUrl = directAudioUrl
        )
    )

    private fun extractRunsText(elem: JsonElement?): String {
        val obj = elem as? JsonObject ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        return obj["runs"]?.jsonArray.orEmpty()
            .mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("")
    }

    private fun parseDurationLabel(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun postJson(endpoint: String, jsonBody: String, userAgent: String): String? {
        val req = Request.Builder()
            .url(endpoint)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()
        return sharedHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }

    private fun getText(
        endpoint: String,
        extraHeaders: Map<String, String> = emptyMap(),
        maxBytes: Int = 2_000_000
    ): String? {
        val builder = Request.Builder()
            .url(endpoint)
            .header("User-Agent", extraHeaders["User-Agent"] ?: MOBILE_UA)
        extraHeaders.forEach { (k, v) ->
            if (!k.equals("User-Agent", true) && v.isNotBlank()) builder.header(k, v)
        }
        return sharedHttpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body ?: return null
            body.byteStream().use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (total < maxBytes) {
                    val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
                out.toString("UTF-8")
            }
        }
    }

    private fun headContentLength(rawUrl: String, refererUrl: String? = null): Long? {
        return runCatching {
            val builder = Request.Builder()
                .url(rawUrl)
                .head()
                .header("User-Agent", MOBILE_UA)
            if (!refererUrl.isNullOrBlank()) builder.header("Referer", refererUrl)
            sharedHttpClient.newCall(builder.build()).execute().use { resp ->
                resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
            }
        }.getOrNull()
    }

    private data class InnerTubeClient(
        val name: String,
        val version: String,
        val userAgent: String,
        val extraFields: String
    )
}
