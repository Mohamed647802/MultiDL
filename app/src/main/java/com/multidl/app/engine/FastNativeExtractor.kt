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
import java.net.HttpURLConnection
import java.net.URL

object FastNativeExtractor {

    private const val TAG = "MultiDL.FastExtract"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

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

        // Collect all audio streams & detect multi-language tracks, ALWAYS preferring original audio by default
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

        // Default best audio MUST be the ORIGINAL video language (never auto-dubbed)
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
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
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
            audioOptions = defaultAudioList()
        )
    }

    private fun defaultAudioList(): List<VideoFormatOption> = listOf(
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
            estimatedTotalBytes = null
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
            estimatedTotalBytes = null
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
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", userAgent)
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun getText(endpoint: String): String? {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun headContentLength(rawUrl: String, refererUrl: String? = null): Long? {
        return runCatching {
            val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = true
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
                if (!refererUrl.isNullOrBlank()) setRequestProperty("Referer", refererUrl)
            }
            try {
                conn.contentLengthLong.takeIf { it > 0L }
            } finally {
                conn.disconnect()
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
