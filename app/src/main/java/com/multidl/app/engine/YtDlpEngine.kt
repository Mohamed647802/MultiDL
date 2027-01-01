package com.multidl.app.engine

import android.content.Context
import android.util.Log
import com.multidl.app.core.CodecPreference
import com.multidl.app.core.MediaAnalysisResult
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.PlaylistEntry
import com.multidl.app.core.SearchResultItem
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import com.multidl.app.core.VideoFormatOption
import com.multidl.app.data.BrowserCookieHelper
import com.multidl.app.sites.SiteModule
import com.multidl.app.sites.SiteRegistry
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToLong

data class DownloadProgressUpdate(
    val progress: Float,
    val etaSeconds: Long,
    val speedText: String,
    val isMerging: Boolean,
    val isConnecting: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val statusDetail: String = ""
)

private data class CachedAnalysis(
    val result: MediaAnalysisResult,
    val cachedAtMillis: Long
)

class YtDlpEngine(private val context: Context) {

    private val tag = "MultiDL.Engine"
    private val initMutex = Mutex()
    @Volatile
    private var initialized = false
    @Volatile
    private var aria2cAvailable = false
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val analysisCache = ConcurrentHashMap<String, CachedAnalysis>()
    private val fastDownloader = FastParallelDownloader(context)

    companion object {
        private const val BUNDLED_YTDLP_MARKER = "yt-dlp.bundled_20261212"
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
    }

    suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        if (initialized) return@withContext Result.success(Unit)
        initMutex.withLock {
            if (initialized) return@withContext Result.success(Unit)
            runCatching {
                val ytdlpDir = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp")
                val markerFile = File(ytdlpDir, BUNDLED_YTDLP_MARKER)
                val ytdlpBin = File(ytdlpDir, "yt-dlp")
                if (!markerFile.exists() && ytdlpBin.exists()) {
                    runCatching { ytdlpBin.delete() }
                }

                YoutubeDL.getInstance().init(context)
                if (!markerFile.exists()) {
                    runCatching {
                        if (!ytdlpDir.exists()) ytdlpDir.mkdirs()
                        markerFile.createNewFile()
                    }
                }

                FFmpeg.getInstance().init(context)
                aria2cAvailable = runCatching {
                    Aria2c.getInstance().init(context)
                    true
                }.onFailure {
                    Log.w(tag, "aria2c init unavailable, using native downloader", it)
                }.getOrDefault(false)
                initialized = true
                Log.i(tag, "Engine initialized (aria2c=$aria2cAvailable)")
                Unit
            }.onFailure {
                Log.e(tag, "Engine initialization failed", it)
            }
        }
    }

    fun getCurrentVersion(): String {
        return runCatching {
            YoutubeDL.getInstance().version(context) ?: "2026.12.12"
        }.getOrDefault("2026.12.12")
    }

    suspend fun updateEngineManually(): Result<String> = withContext(Dispatchers.IO) {
        ensureInitialized().getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context,
                YoutubeDL.UpdateChannel._STABLE
            )
            val version = YoutubeDL.getInstance().version(context) ?: "latest"
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Updated: $version"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Up to date: $version"
                else -> version
            }
        }
    }

    fun cancelDownload(taskId: String) {
        runCatching {
            YoutubeDL.getInstance().destroyProcessById(taskId)
        }
    }

    suspend fun searchVideos(query: String): Result<List<SearchResultItem>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        FastNativeExtractor.searchYouTubeFast(cleanQuery)?.let { fastItems ->
            return@withContext Result.success(fastItems)
        }

        ensureInitialized().getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val request = YoutubeDLRequest("ytsearch10:$cleanQuery")
            request.addOption("--dump-single-json")
            request.addOption("--flat-playlist")
            request.addOption("--no-warnings")
            request.addOption("--geo-bypass")
            request.addOption("--no-check-certificates")
            request.addOption("--socket-timeout", "10")

            val response = YoutubeDL.getInstance().execute(request, "search_${System.nanoTime()}")
            val payload = response.out.trim()
            val jsonLine = payload.lineSequence().lastOrNull { it.trim().startsWith("{") } ?: payload
            val root = json.parseToJsonElement(jsonLine).jsonObject
            val entries = root["entries"]?.jsonArray.orEmpty()

            entries.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Video"
                val rawUrl = obj["webpage_url"]?.jsonPrimitive?.contentOrNull
                    ?: obj["url"]?.jsonPrimitive?.contentOrNull
                    ?: "https://www.youtube.com/watch?v=$id"
                val finalUrl = if (rawUrl.startsWith("http")) rawUrl else "https://www.youtube.com/watch?v=$rawUrl"
                val uploader = obj["uploader"]?.jsonPrimitive?.contentOrNull
                    ?: obj["channel"]?.jsonPrimitive?.contentOrNull
                val duration = obj["duration"]?.jsonPrimitive?.doubleOrNull?.roundToLong()
                val thumb = obj["thumbnail"]?.jsonPrimitive?.contentOrNull
                    ?: obj["thumbnails"]?.let {
                        (it as? JsonArray)?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    }
                    ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                SearchResultItem(
                    id = id,
                    title = title,
                    url = finalUrl,
                    uploader = uploader,
                    durationSeconds = duration,
                    thumbnailUrl = thumb
                )
            }
        }
    }

    suspend fun analyzeUrl(
        rawUrl: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings,
        useBrowserCookies: Boolean = true,
        refererUrl: String? = null,
        fastNativeExtractorsEnabled: Boolean = true
    ): Result<MediaAnalysisResult> = withContext(Dispatchers.IO) {
        val effectiveModule = if (siteModule.id == SiteId.GENERIC) {
            SiteRegistry.detectForUrl(rawUrl)
        } else {
            siteModule
        }

        val url = effectiveModule.normalizeUrl(rawUrl)
        val codecPref = siteSettings.effectiveCodec()
        val cacheKey = "${url}|${codecPref}|${siteSettings.preferNoWatermark}|${refererUrl.orEmpty()}"
        val now = System.currentTimeMillis()
        analysisCache[cacheKey]?.let { cached ->
            if (now - cached.cachedAtMillis < CACHE_TTL_MS) {
                return@withContext Result.success(cached.result)
            }
        }

        val isDirect = SiteRegistry.isDirectMediaUrl(url)

        val cookieHeaderForFast = if (useBrowserCookies) BrowserCookieHelper.getCookieHeaderForUrl(url) else null
        val fastResult: MediaAnalysisResult? = if (!fastNativeExtractorsEnabled) {
            null
        } else when {
            effectiveModule.id == SiteId.YOUTUBE ->
                FastNativeExtractor.analyzeYouTubeFast(url, effectiveModule, siteSettings)
            effectiveModule.id == SiteId.TIKTOK ->
                FastNativeExtractor.analyzeTikTokFast(url, effectiveModule, siteSettings)
            effectiveModule.id == SiteId.X_TWITTER ->
                FastNativeExtractor.analyzeTwitterFast(url, effectiveModule)
            effectiveModule.id == SiteId.FACEBOOK ->
                FastNativeExtractor.analyzeFacebookFast(url, effectiveModule, cookieHeaderForFast)
            effectiveModule.id == SiteId.INSTAGRAM ->
                FastNativeExtractor.analyzeInstagramFast(url, effectiveModule, cookieHeaderForFast)
            isDirect && url.substringBefore('?').lowercase().endsWith(".m3u8") ->
                parseHlsMasterPlaylist(url, effectiveModule, null, null, refererUrl)
            isDirect ->
                FastNativeExtractor.analyzeDirectMediaFast(url, effectiveModule, refererUrl)
            effectiveModule.id == SiteId.TWITCH_VIMEO_DAILYMOTION ->
                FastNativeExtractor.analyzeDailymotionFast(url, effectiveModule)
            effectiveModule.id == SiteId.REDDIT_PINTEREST ->
                FastNativeExtractor.analyzeRedditFast(url, effectiveModule)
            else -> null
        }

        if (fastResult != null) {
            analysisCache[cacheKey] = CachedAnalysis(fastResult, now)
            return@withContext Result.success(fastResult)
        }

        ensureInitialized().getOrElse { return@withContext Result.failure(it) }

        val likelyPlaylist = SiteRegistry.isLikelyPlaylistUrl(url)
        val cookiesFile = if (useBrowserCookies && effectiveModule.id != SiteId.YOUTUBE) {
            BrowserCookieHelper.exportNetscapeCookiesFile(context, url)
        } else null

        val optionAttempts = mutableListOf<List<Pair<String, String>>>()
        val baseOpts = effectiveModule.buildBaseOptions(siteSettings)
        optionAttempts += baseOpts
        effectiveModule.buildFallbackOptionSets(siteSettings).forEach { extra ->
            optionAttempts += (baseOpts + extra)
        }

        var lastError: Throwable? = null
        for (opts in optionAttempts) {
            val attempt = runCatching {
                val request = YoutubeDLRequest(url)
                request.addOption("--dump-single-json")
                if (likelyPlaylist) {
                    request.addOption("--flat-playlist")
                } else {
                    request.addOption("--no-playlist")
                }
                request.addOption("--no-warnings")
                request.addOption("--no-check-formats")
                request.addOption("--no-write-subs")
                request.addOption("--no-write-auto-subs")
                request.addOption("--geo-bypass")
                request.addOption("--socket-timeout", "10")
                if (!refererUrl.isNullOrBlank()) {
                    request.addOption("--referer", refererUrl)
                }
                if (cookiesFile != null && cookiesFile.exists()) {
                    request.addOption("--cookies", cookiesFile.absolutePath)
                }
                opts.forEach { (flag, value) ->
                    if (value.isEmpty()) request.addOption(flag) else request.addOption(flag, value)
                }

                val response = YoutubeDL.getInstance().execute(request, "analyze_${System.nanoTime()}")
                val payload = response.out.trim()
                if (payload.isEmpty()) {
                    throw IllegalStateException("Empty metadata response from engine")
                }
                parseAnalysisJson(payload, url, effectiveModule, siteSettings, isDirect, refererUrl)
            }

            if (attempt.isSuccess) {
                attempt.getOrNull()?.let { analysisCache[cacheKey] = CachedAnalysis(it, System.currentTimeMillis()) }
                return@withContext attempt
            } else {
                lastError = attempt.exceptionOrNull()
                Log.w(tag, "Analysis attempt failed for ${effectiveModule.id}: ${lastError?.message}")
            }
        }

        if (isDirect) {
            val hlsResult = if (url.substringBefore('?').lowercase().endsWith(".m3u8")) {
                parseHlsMasterPlaylist(url, effectiveModule, null, null, refererUrl)
            } else null
            if (hlsResult != null) {
                analysisCache[cacheKey] = CachedAnalysis(hlsResult, System.currentTimeMillis())
                return@withContext Result.success(hlsResult)
            }
            val directRes = buildDirectStreamAnalysis(url, effectiveModule, null, null, refererUrl)
            analysisCache[cacheKey] = CachedAnalysis(directRes, System.currentTimeMillis())
            return@withContext Result.success(directRes)
        }

        val deepResult = deepExtractFromWebpage(url, effectiveModule, siteSettings)
        if (deepResult != null) {
            analysisCache[cacheKey] = CachedAnalysis(deepResult, System.currentTimeMillis())
            return@withContext Result.success(deepResult)
        }

        Result.failure(lastError ?: IllegalStateException("Failed to analyze URL"))
    }

    private fun buildDirectStreamAnalysis(
        url: String,
        siteModule: SiteModule,
        overrideTitle: String?,
        overrideThumb: String?,
        refererUrl: String?
    ): MediaAnalysisResult {
        val fileName = url.substringBefore('?').substringBefore('#').substringAfterLast('/').ifBlank { "direct_video" }
        val ext = fileName.substringAfterLast('.', "mp4").lowercase()
        val isAudio = ext in setOf("mp3", "m4a", "aac", "ogg", "opus")
        val headers = buildMap {
            if (!refererUrl.isNullOrBlank()) put("Referer", refererUrl)
        }
        val directVideoOpt = VideoFormatOption(
            formatId = "direct",
            label = "Direct Stream (${ext.uppercase()})",
            height = 0,
            fps = null,
            vcodec = if (isAudio) null else ext,
            acodec = "original",
            ext = ext,
            fileSizeBytes = null,
            isAudioOnly = isAudio,
            hasEmbeddedAudio = true,
            outputFormat = if (isAudio) OutputFormat.M4A else OutputFormat.MP4,
            formatSelector = "best",
            estimatedTotalBytes = null,
            directVideoUrl = if (isAudio || ext == "m3u8" || ext == "mpd") null else url,
            directAudioUrl = if (isAudio) url else null,
            httpHeaders = headers
        )
        return MediaAnalysisResult(
            url = url,
            siteId = siteModule.id,
            title = overrideTitle?.ifBlank { null } ?: fileName.substringBeforeLast('.'),
            uploader = SiteModule.extractHost(url),
            durationSeconds = null,
            thumbnailUrl = overrideThumb,
            isDirectStream = true,
            refererUrl = refererUrl,
            videoOptions = if (isAudio) emptyList() else listOf(directVideoOpt),
            audioOptions = buildStandardAudioOptions(null)
        )
    }

    private fun deepExtractFromWebpage(
        pageUrl: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings
    ): MediaAnalysisResult? {
        return runCatching {
            val html = fetchTextUrl(pageUrl, maxBytes = 1_500_000) ?: return@runCatching null

            val title = Regex("<meta[^>]+(?:property|name)=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)
                ?: Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.trim()

            val thumb = Regex("<meta[^>]+(?:property|name)=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)

            val candidateUrls = linkedSetOf<String>()
            val metaPatterns = listOf(
                Regex("<meta[^>]+(?:property|name)=[\"']og:video(?::secure_url|:url)?[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
                Regex("<meta[^>]+(?:property|name)=[\"']twitter:player:stream[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
                Regex("\"contentUrl\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE),
                Regex("<(?:video|source)[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            )
            for (pattern in metaPatterns) {
                pattern.findAll(html).forEach { m ->
                    val found = decodeEscapedUrl(m.groupValues[1], pageUrl)
                    if (found != null) candidateUrls += found
                }
            }

            val normalizedHtml = html.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&")
            val mediaRegex = Regex("https?://[^\\s\"'<>\\\\]+\\.(?:m3u8|mpd|mp4|webm|mov)(?:\\?[^\\s\"'<>\\\\]*)?", RegexOption.IGNORE_CASE)
            mediaRegex.findAll(normalizedHtml).forEach { m -> candidateUrls += m.value }

            val bestDirect = candidateUrls.firstOrNull { it.substringBefore('?').endsWith(".m3u8", true) }
                ?: candidateUrls.firstOrNull { it.substringBefore('?').endsWith(".mp4", true) }
                ?: candidateUrls.firstOrNull { it.substringBefore('?').endsWith(".mpd", true) }
                ?: candidateUrls.firstOrNull { SiteRegistry.isDirectMediaUrl(it) }

            if (bestDirect != null) {
                if (bestDirect.substringBefore('?').endsWith(".m3u8", true)) {
                    parseHlsMasterPlaylist(bestDirect, siteModule, title, thumb, pageUrl)?.let { return@runCatching it }
                }
                return@runCatching buildDirectStreamAnalysis(bestDirect, siteModule, title, thumb, pageUrl)
            }

            val iframeRegex = Regex("<iframe[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            val iframeUrl = iframeRegex.findAll(html)
                .mapNotNull { decodeEscapedUrl(it.groupValues[1], pageUrl) }
                .firstOrNull { u ->
                    val l = u.lowercase()
                    l.contains("youtube") || l.contains("vimeo") || l.contains("dailymotion") ||
                        l.contains("player") || l.contains("embed") || l.contains("video") || l.contains("ok.ru")
                }

            if (iframeUrl != null && iframeUrl != pageUrl) {
                val request = YoutubeDLRequest(iframeUrl)
                request.addOption("--dump-single-json")
                request.addOption("--no-playlist")
                request.addOption("--no-warnings")
                request.addOption("--no-check-formats")
                request.addOption("--geo-bypass")
                request.addOption("--no-check-certificates")
                request.addOption("--referer", pageUrl)
                request.addOption("--socket-timeout", "12")
                val resp = YoutubeDL.getInstance().execute(request, "iframe_${System.nanoTime()}")
                val payload = resp.out.trim()
                if (payload.isNotEmpty()) {
                    return@runCatching parseAnalysisJson(payload, iframeUrl, siteModule, siteSettings, false, pageUrl)
                }
            }

            null
        }.getOrNull()
    }

    private fun parseHlsMasterPlaylist(
        m3u8Url: String,
        siteModule: SiteModule,
        overrideTitle: String?,
        overrideThumb: String?,
        refererUrl: String?
    ): MediaAnalysisResult? {
        val text = fetchTextUrl(m3u8Url, maxBytes = 256_000, refererUrl = refererUrl) ?: return null
        if (!text.contains("#EXT-X-STREAM-INF")) return null

        val lines = text.lines()
        val options = mutableListOf<VideoFormatOption>()
        val seenHeights = mutableSetOf<Int>()

        for (i in lines.indices) {
            val line = lines[i].trim()
            if (!line.startsWith("#EXT-X-STREAM-INF")) continue
            val resMatch = Regex("RESOLUTION=(\\d+)x(\\d+)").find(line)
            val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: continue
            if (!seenHeights.add(height)) continue
            val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
            val bwLabel = bw?.let { " • ${it / 1000}kbps" }.orEmpty()
            val label = when {
                height >= 2160 -> "4K (${height}p)$bwLabel"
                height >= 1440 -> "2K (${height}p)$bwLabel"
                height >= 1080 -> "Full HD (${height}p)$bwLabel"
                height >= 720 -> "HD (${height}p)$bwLabel"
                else -> "${height}p$bwLabel"
            }
            options += VideoFormatOption(
                formatId = "hls_${height}p",
                label = label,
                height = height,
                fps = null,
                vcodec = "hls",
                acodec = "original",
                ext = "mp4",
                fileSizeBytes = null,
                isAudioOnly = false,
                hasEmbeddedAudio = true,
                outputFormat = OutputFormat.MP4,
                formatSelector = "best[height<=$height]/bestvideo[height<=$height]+bestaudio/best",
                estimatedTotalBytes = null
            )
        }

        if (options.isEmpty()) return null
        return MediaAnalysisResult(
            url = m3u8Url,
            siteId = siteModule.id,
            title = overrideTitle?.ifBlank { null } ?: "HLS Video",
            uploader = SiteModule.extractHost(m3u8Url),
            durationSeconds = null,
            thumbnailUrl = overrideThumb,
            isDirectStream = true,
            refererUrl = refererUrl,
            videoOptions = options.sortedByDescending { it.height },
            audioOptions = buildStandardAudioOptions(null)
        )
    }

    private fun fetchTextUrl(rawUrl: String, maxBytes: Int, refererUrl: String? = null): String? {
        return runCatching {
            val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.9")
                if (!refererUrl.isNullOrBlank()) setRequestProperty("Referer", refererUrl)
            }
            try {
                if (conn.responseCode !in 200..399) return@runCatching null
                conn.inputStream.use { input ->
                    val buffer = ByteArray(maxBytes)
                    var total = 0
                    while (total < maxBytes) {
                        val read = input.read(buffer, total, maxBytes - total)
                        if (read <= 0) break
                        total += read
                    }
                    String(buffer, 0, total, Charsets.UTF_8)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun decodeEscapedUrl(raw: String, baseUrl: String): String? {
        val cleaned = raw.trim().replace("\\/", "/").replace("&amp;", "&").trim()
        if (cleaned.isBlank() || cleaned.startsWith("javascript:") || cleaned.startsWith("data:")) return null
        return runCatching {
            when {
                cleaned.startsWith("http://") || cleaned.startsWith("https://") -> cleaned
                cleaned.startsWith("//") -> "https:$cleaned"
                else -> URI(baseUrl).resolve(cleaned).toString()
            }
        }.getOrNull()
    }

    private fun extractHttpHeaders(obj: JsonObject?, refererUrl: String?): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val hObj = obj?.get("http_headers") as? JsonObject
        hObj?.forEach { (k, v) ->
            v.jsonPrimitive.contentOrNull?.let { if (it.isNotBlank()) map[k] = it }
        }
        if (!refererUrl.isNullOrBlank() && !map.containsKey("Referer")) {
            map["Referer"] = refererUrl
        }
        return map
    }

    private fun isDirectHttpProtocol(f: JsonObject?): Boolean {
        val proto = f?.get("protocol")?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        return proto == "https" || proto == "http"
    }

    private fun parseAnalysisJson(
        payload: String,
        url: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings,
        isDirect: Boolean,
        refererUrl: String?
    ): MediaAnalysisResult {
        val jsonLine = payload.lineSequence().lastOrNull { it.trim().startsWith("{") } ?: payload
        val root = json.parseToJsonElement(jsonLine).jsonObject
        val type = root["_type"]?.jsonPrimitive?.contentOrNull
        val title = root["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: "Video"
        val uploader = root["uploader"]?.jsonPrimitive?.contentOrNull
            ?: root["channel"]?.jsonPrimitive?.contentOrNull
            ?: SiteModule.extractHost(url)
        val duration = root["duration"]?.jsonPrimitive?.doubleOrNull?.roundToLong()
        val thumbnail = root["thumbnail"]?.jsonPrimitive?.contentOrNull
            ?: root["thumbnails"]?.let { elem ->
                (elem as? JsonArray)?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            }
        val hasSubs = (root["subtitles"] as? JsonObject)?.isNotEmpty() == true ||
            (root["automatic_captions"] as? JsonObject)?.isNotEmpty() == true

        val entriesArray = root["entries"]?.jsonArray
        if (type == "playlist" && entriesArray != null && entriesArray.isNotEmpty()) {
            val playlistEntries = entriesArray.mapIndexedNotNull { idx, element ->
                val obj = element as? JsonObject ?: return@mapIndexedNotNull null
                val entryId = obj["id"]?.jsonPrimitive?.contentOrNull ?: "item_$idx"
                val entryTitle = obj["title"]?.jsonPrimitive?.contentOrNull ?: "Video ${idx + 1}"
                val rawEntryUrl = obj["webpage_url"]?.jsonPrimitive?.contentOrNull
                    ?: obj["url"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapIndexedNotNull null
                val entryUrl = when {
                    rawEntryUrl.startsWith("http://") || rawEntryUrl.startsWith("https://") -> rawEntryUrl
                    siteModule.id == SiteId.YOUTUBE -> "https://www.youtube.com/watch?v=$rawEntryUrl"
                    else -> rawEntryUrl
                }
                val entryDuration = obj["duration"]?.jsonPrimitive?.doubleOrNull?.roundToLong()
                val entryThumb = obj["thumbnail"]?.jsonPrimitive?.contentOrNull
                    ?: obj["thumbnails"]?.let {
                        (it as? JsonArray)?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    }
                PlaylistEntry(
                    index = idx + 1,
                    id = entryId,
                    title = entryTitle,
                    url = entryUrl,
                    durationSeconds = entryDuration,
                    thumbnailUrl = entryThumb,
                    selected = true
                )
            }

            if (playlistEntries.isNotEmpty()) {
                return MediaAnalysisResult(
                    url = url,
                    siteId = siteModule.id,
                    title = title,
                    uploader = uploader,
                    durationSeconds = duration,
                    thumbnailUrl = thumbnail ?: playlistEntries.firstOrNull()?.thumbnailUrl,
                    isPlaylist = true,
                    isDirectStream = false,
                    hasSubtitles = hasSubs,
                    refererUrl = refererUrl,
                    videoOptions = buildFallbackVideoOptions(siteModule, siteSettings),
                    audioOptions = buildStandardAudioOptions(null),
                    playlistEntries = playlistEntries
                )
            }
        }

        val formats = root["formats"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val codecPref = siteSettings.effectiveCodec()

        val audioCandidates = formats.filter { f ->
            val vcodec = f["vcodec"]?.jsonPrimitive?.contentOrNull ?: "none"
            val acodec = f["acodec"]?.jsonPrimitive?.contentOrNull ?: "none"
            val proto = f["protocol"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            vcodec == "none" && acodec != "none" && !proto.startsWith("mhtml")
        }
        val bestAudioObj = audioCandidates.maxByOrNull { f ->
            val ext = f["ext"]?.jsonPrimitive?.contentOrNull?.lowercase()
            val acodec = f["acodec"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val isHttps = isDirectHttpProtocol(f)
            val hasExact = (f["filesize"]?.jsonPrimitive?.longOrNull ?: 0L) > 0L
            val abr = f["abr"]?.jsonPrimitive?.doubleOrNull ?: f["tbr"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            var score = abr.coerceAtMost(192.0)
            if (isHttps) score += 2000.0
            if (hasExact) score += 500.0
            if (ext == "m4a" || acodec.startsWith("mp4a")) score += 1000.0
            score
        }
        val bestAudioId = bestAudioObj?.get("format_id")?.jsonPrimitive?.contentOrNull
        val bestAudioDirectUrl = if (isDirectHttpProtocol(bestAudioObj)) {
            bestAudioObj?.get("url")?.jsonPrimitive?.contentOrNull
        } else null
        val bestAudioSize = estimateSizeBytes(bestAudioObj, duration)
        val bestAudioExact = (bestAudioObj?.get("filesize")?.jsonPrimitive?.longOrNull ?: 0L) > 0L

        val videoByHeight = linkedMapOf<Int, JsonObject>()
        for (f in formats) {
            val ext = f["ext"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            if (ext == "mhtml") continue
            val vcodec = f["vcodec"]?.jsonPrimitive?.contentOrNull ?: "none"
            if (vcodec == "none") continue
            val height = f["height"]?.jsonPrimitive?.intOrNull ?: 0
            if (height <= 0) continue

            val existing = videoByHeight[height]
            if (existing == null || scoreVideoFormat(f, duration, codecPref) >
                scoreVideoFormat(existing, duration, codecPref)
            ) {
                videoByHeight[height] = f
            }
        }

        val videoOptions = videoByHeight.entries
            .sortedByDescending { it.key }
            .map { (height, f) ->
                val fId = f["format_id"]?.jsonPrimitive?.contentOrNull ?: "${height}p"
                val vcodec = cleanCodec(f["vcodec"]?.jsonPrimitive?.contentOrNull)
                val acodec = cleanCodec(f["acodec"]?.jsonPrimitive?.contentOrNull)
                val fps = f["fps"]?.jsonPrimitive?.doubleOrNull?.toInt()
                val hasAudio = (f["acodec"]?.jsonPrimitive?.contentOrNull ?: "none") != "none"
                val videoExactBytes = f["filesize"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }
                val videoBytes = videoExactBytes ?: estimateSizeBytes(f, duration)
                val totalBytes = when {
                    videoBytes == null -> null
                    hasAudio -> videoBytes
                    bestAudioSize != null -> videoBytes + bestAudioSize
                    else -> videoBytes
                }
                val isExact = videoExactBytes != null && (hasAudio || bestAudioExact)

                val directVideoUrl = if (isDirectHttpProtocol(f)) f["url"]?.jsonPrimitive?.contentOrNull else null
                val directAudioUrl = if (hasAudio) null else bestAudioDirectUrl
                val headers = extractHttpHeaders(f, refererUrl)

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
                    hasAudio -> "$fId/$fallbackSelector"
                    !bestAudioId.isNullOrBlank() -> "$fId+$bestAudioId/$fallbackSelector"
                    else -> "$fId+bestaudio[acodec^=mp4a]/$fId+bestaudio/$fallbackSelector"
                }

                VideoFormatOption(
                    formatId = fId,
                    label = "$resLabel$fpsPart",
                    height = height,
                    fps = fps,
                    vcodec = vcodec,
                    acodec = if (hasAudio) acodec else "mp4a",
                    ext = "mp4",
                    fileSizeBytes = videoBytes,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true,
                    outputFormat = OutputFormat.MP4,
                    formatSelector = exactSelector,
                    estimatedTotalBytes = totalBytes,
                    isExactSize = isExact,
                    directVideoUrl = directVideoUrl,
                    directAudioUrl = directAudioUrl,
                    expectedVideoBytes = videoBytes ?: 0L,
                    expectedAudioBytes = if (hasAudio) 0L else (bestAudioSize ?: 0L),
                    httpHeaders = headers
                )
            }
            .ifEmpty { buildFallbackVideoOptions(siteModule, siteSettings) }

        val audioHeaders = extractHttpHeaders(bestAudioObj, refererUrl)
        val audioOptions = buildStandardAudioOptions(bestAudioSize, bestAudioExact, bestAudioDirectUrl, audioHeaders)

        return MediaAnalysisResult(
            url = url,
            siteId = siteModule.id,
            title = title,
            uploader = uploader,
            durationSeconds = duration,
            thumbnailUrl = thumbnail,
            isPlaylist = false,
            isDirectStream = isDirect,
            hasSubtitles = hasSubs,
            refererUrl = refererUrl,
            videoOptions = videoOptions,
            audioOptions = audioOptions
        )
    }

    private fun buildFallbackVideoOptions(
        siteModule: SiteModule,
        siteSettings: SiteSettings
    ): List<VideoFormatOption> {
        val codecPref = siteSettings.effectiveCodec()
        return listOf(
            0 to "Best Quality (MP4)",
            1080 to "Full HD (1080p)",
            720 to "HD (720p)",
            480 to "SD (480p)"
        ).map { (height, label) ->
            VideoFormatOption(
                formatId = if (height == 0) "best" else "${height}p",
                label = label,
                height = height,
                fps = null,
                vcodec = when (codecPref) {
                    CodecPreference.COMPACT_VP9 -> "vp9"
                    CodecPreference.SMALLEST_AV1 -> "av01"
                    CodecPreference.COMPATIBLE_H264 -> "h264"
                },
                acodec = "mp4a",
                ext = "mp4",
                fileSizeBytes = null,
                isAudioOnly = false,
                hasEmbeddedAudio = true,
                outputFormat = OutputFormat.MP4,
                formatSelector = siteModule.buildFormatSelector(
                    requestedHeight = height,
                    format = OutputFormat.MP4,
                    preferNoWatermark = siteSettings.preferNoWatermark,
                    preferCompactSize = siteSettings.preferCompactSize,
                    codecPreference = codecPref
                ),
                estimatedTotalBytes = null
            )
        }
    }

    private fun buildStandardAudioOptions(
        bestAudioBytes: Long?,
        isExact: Boolean = false,
        directAudioUrl: String? = null,
        headers: Map<String, String> = emptyMap()
    ): List<VideoFormatOption> {
        return listOf(
            VideoFormatOption(
                formatId = "audio_m4a",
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
                formatSelector = "bestaudio[ext=m4a][protocol^=https]/bestaudio[ext=m4a]/bestaudio/best",
                estimatedTotalBytes = bestAudioBytes,
                isExactSize = isExact,
                directAudioUrl = directAudioUrl,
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
                directAudioUrl = directAudioUrl,
                expectedAudioBytes = bestAudioBytes ?: 0L,
                httpHeaders = headers
            )
        )
    }

    suspend fun downloadToWorkDir(
        taskId: String,
        url: String,
        outputFormat: OutputFormat,
        formatSelector: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings,
        workDir: File,
        useAria2c: Boolean,
        isDirectStream: Boolean,
        directVideoUrl: String? = null,
        directAudioUrl: String? = null,
        expectedVideoBytes: Long = 0L,
        expectedAudioBytes: Long = 0L,
        httpHeaders: Map<String, String> = emptyMap(),
        refererUrl: String? = null,
        useBrowserCookies: Boolean = true,
        downloadSubtitles: Boolean = false,
        trimStartSec: Long? = null,
        trimEndSec: Long? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!workDir.exists()) workDir.mkdirs()

        // 1. INSTANT PURE-KOTLIN PARALLEL DOWNLOADER FOR ALL PLATFORMS
        var curVideoUrl = directVideoUrl
        var curAudioUrl = directAudioUrl
        var curVideoBytes = expectedVideoBytes
        var curAudioBytes = expectedAudioBytes
        var curHeaders = LinkedHashMap(httpHeaders)

        // If YouTube task has no direct URLs yet (e.g. playlist item or retry), fetch fresh URLs in ~250ms!
        if (siteModule.id == SiteId.YOUTUBE && curVideoUrl.isNullOrBlank() && curAudioUrl.isNullOrBlank() && !downloadSubtitles) {
            val fresh = FastNativeExtractor.analyzeYouTubeFast(url, siteModule, siteSettings)
            val matchOpt = if (outputFormat.isAudioOnly) {
                fresh?.audioOptions?.firstOrNull { it.outputFormat == outputFormat } ?: fresh?.audioOptions?.firstOrNull()
            } else {
                val targetId = formatSelector.substringBefore('+').substringBefore('/')
                fresh?.videoOptions?.firstOrNull { it.formatId == targetId } ?: fresh?.videoOptions?.firstOrNull()
            }
            if (matchOpt != null) {
                curVideoUrl = matchOpt.directVideoUrl
                curAudioUrl = matchOpt.directAudioUrl
                curVideoBytes = matchOpt.expectedVideoBytes
                curAudioBytes = matchOpt.expectedAudioBytes
                curHeaders = LinkedHashMap(matchOpt.httpHeaders)
            }
        }

        val canUseFastParallel = (!curVideoUrl.isNullOrBlank() || !curAudioUrl.isNullOrBlank()) &&
            !downloadSubtitles &&
            !(curVideoUrl?.contains(".m3u8", true) == true) &&
            !(curVideoUrl?.contains(".mpd", true) == true)

        if (canUseFastParallel) {
            val isYoutube = siteModule.id == SiteId.YOUTUBE
            if (!isYoutube) {
                if (!refererUrl.isNullOrBlank() && !curHeaders.containsKey("Referer")) {
                    curHeaders["Referer"] = refererUrl
                }
                if (useBrowserCookies && !curHeaders.containsKey("Cookie")) {
                    BrowserCookieHelper.getCookieHeaderForUrl(url)?.let { curHeaders["Cookie"] = it }
                }
            }

            val fastRes = fastDownloader.downloadAndAssemble(
                videoUrl = curVideoUrl,
                audioUrl = curAudioUrl,
                expectedVideoBytes = curVideoBytes,
                expectedAudioBytes = curAudioBytes,
                outputFormat = outputFormat,
                headers = curHeaders,
                workDir = workDir,
                trimStartSec = trimStartSec,
                trimEndSec = trimEndSec,
                isCancelled = isCancelled,
                ensureFfmpegReady = { ensureInitialized() },
                onProgress = onProgress
            )
            if (fastRes.isSuccess) return@withContext fastRes
            if (isCancelled()) return@withContext Result.failure(InterruptedException("Canceled"))
            Log.w(tag, "Fast parallel downloader attempt 1 failed for $taskId: ${fastRes.exceptionOrNull()?.message}")
            if (siteModule.id == SiteId.YOUTUBE && !isCancelled()) {
                onProgress(
                    DownloadProgressUpdate(
                        progress = 0f,
                        etaSeconds = -1L,
                        speedText = "",
                        isMerging = false,
                        isConnecting = true,
                        statusDetail = "Refreshing direct link..."
                    )
                )
                val fresh = FastNativeExtractor.analyzeYouTubeFast(url, siteModule, siteSettings)
                val matchOpt = if (outputFormat.isAudioOnly) {
                    fresh?.audioOptions?.firstOrNull { it.outputFormat == outputFormat } ?: fresh?.audioOptions?.firstOrNull()
                } else {
                    val targetId = formatSelector.substringBefore('+').substringBefore('/')
                    fresh?.videoOptions?.firstOrNull { it.formatId == targetId } ?: fresh?.videoOptions?.firstOrNull()
                }
                if (matchOpt != null && (!matchOpt.directVideoUrl.isNullOrBlank() || !matchOpt.directAudioUrl.isNullOrBlank())) {
                    val retryFast = fastDownloader.downloadAndAssemble(
                        videoUrl = matchOpt.directVideoUrl,
                        audioUrl = matchOpt.directAudioUrl,
                        expectedVideoBytes = matchOpt.expectedVideoBytes,
                        expectedAudioBytes = matchOpt.expectedAudioBytes,
                        outputFormat = outputFormat,
                        headers = LinkedHashMap(matchOpt.httpHeaders),
                        workDir = workDir,
                        trimStartSec = trimStartSec,
                        trimEndSec = trimEndSec,
                        isCancelled = isCancelled,
                        ensureFfmpegReady = { ensureInitialized() },
                        onProgress = onProgress
                    )
                    if (retryFast.isSuccess) return@withContext retryFast
                    if (isCancelled()) return@withContext Result.failure(InterruptedException("Canceled"))
                }
            }
        }

        // 2. YT-DLP FALLBACK / HLS / SUBTITLES PATH (Unified Monotonic Progress + Fast Client)
        onProgress(
            DownloadProgressUpdate(
                progress = 0f,
                etaSeconds = -1L,
                speedText = "",
                isMerging = false,
                isConnecting = true,
                statusDetail = "yt-dlp Engine"
            )
        )
        ensureInitialized().getOrElse { return@withContext Result.failure(it) }

        val template = File(workDir, "%(title).120B [%(id)s].%(ext)s").absolutePath
        val normalizedUrl = siteModule.normalizeUrl(url)
        val cookiesFile = if (useBrowserCookies) BrowserCookieHelper.exportNetscapeCookiesFile(context, normalizedUrl) else null

        val optionAttempts = mutableListOf<List<Pair<String, String>>>()
        val baseOpts = siteModule.buildBaseOptions(siteSettings)
        optionAttempts += baseOpts
        siteModule.buildFallbackOptionSets(siteSettings).forEach { extra ->
            optionAttempts += (baseOpts + extra)
        }

        val speedRegex = Regex("at\\s+([\\d.]+\\s*[KMGTP]?i?B/s)")
        val totalSizeRegex = Regex("of\\s+~?\\s*([\\d.]+)\\s*([KMGTP]?i?B)", RegexOption.IGNORE_CASE)
        val beforeFiles = workDir.listFiles()?.associateBy { it.name } ?: emptyMap()
        val expectsTwoStreams = outputFormat == OutputFormat.MP4 && formatSelector.contains("+")

        var lastError: Throwable? = null
        for ((attemptIdx, opts) in optionAttempts.withIndex()) {
            val result = runCatching {
                val request = YoutubeDLRequest(normalizedUrl)
                request.addOption("-o", template)
                request.addOption("--restrict-filenames")
                request.addOption("--no-playlist")
                request.addOption("--continue")
                request.addOption("--retries", "4")
                request.addOption("--fragment-retries", "4")
                request.addOption("--concurrent-fragments", "8")
                request.addOption("--http-chunk-size", "10M")
                request.addOption("--no-mtime")
                request.addOption("--newline")
                request.addOption("--no-warnings")
                request.addOption("--geo-bypass")

                if (!refererUrl.isNullOrBlank()) {
                    request.addOption("--referer", refererUrl)
                }
                // For YouTube, skip cookies on attempt 0 so android_vr runs at instant speed without JS decryption
                val useCookiesThisAttempt = cookiesFile != null && cookiesFile.exists() &&
                    (siteModule.id != SiteId.YOUTUBE || attemptIdx > 0)
                if (useCookiesThisAttempt) {
                    request.addOption("--cookies", cookiesFile!!.absolutePath)
                }

                if (downloadSubtitles) {
                    request.addOption("--write-subs")
                    request.addOption("--write-auto-subs")
                    request.addOption("--sub-langs", "ar,en")
                    request.addOption("--convert-subs", "srt")
                }

                if ((trimStartSec != null && trimStartSec > 0L) || (trimEndSec != null && trimEndSec > 0L)) {
                    val startStr = formatFfmpegTime(trimStartSec ?: 0L)
                    val endStr = if (trimEndSec != null && trimEndSec > 0L) formatFfmpegTime(trimEndSec) else "inf"
                    request.addOption("--download-sections", "*$startStr-$endStr")
                }

                when (outputFormat) {
                    OutputFormat.MP4 -> {
                        request.addOption("-f", formatSelector.ifBlank { "bestvideo+bestaudio/best" })
                        request.addOption("--merge-output-format", "mp4")
                    }
                    OutputFormat.M4A -> {
                        request.addOption("-f", "bestaudio[ext=m4a][protocol^=https]/bestaudio[ext=m4a]/bestaudio/best")
                        request.addOption("-x")
                        request.addOption("--audio-format", "m4a")
                        request.addOption("--audio-quality", "0")
                    }
                    OutputFormat.MP3 -> {
                        request.addOption("-f", "bestaudio[protocol^=https]/bestaudio/best")
                        request.addOption("-x")
                        request.addOption("--audio-format", "mp3")
                        request.addOption("--audio-quality", "0")
                    }
                }

                val safeForAria2c = useAria2c && aria2cAvailable &&
                    siteModule.id != SiteId.YOUTUBE &&
                    !isDirectStream &&
                    !normalizedUrl.contains(".m3u8") &&
                    !normalizedUrl.contains(".mpd") &&
                    trimStartSec == null && trimEndSec == null

                if (safeForAria2c) {
                    request.addOption("--downloader", "aria2c")
                    request.addOption(
                        "--downloader-args",
                        "aria2c:-x 8 -s 8 -k 1M --min-split-size=1M --file-allocation=none --max-tries=4 --retry-wait=1"
                    )
                }

                opts.forEach { (flag, value) ->
                    if (value.isEmpty()) request.addOption(flag) else request.addOption(flag, value)
                }

                // Track stream phase so progress is ALWAYS unified & monotonic (0->85 video, 85->98 audio, 99 merge)
                var streamCount = 0
                var maxOverallPct = 0f
                var currentStreamTotal = 0L

                val response = YoutubeDL.getInstance().execute(request, taskId) { progress, etaInSeconds, line ->
                    if (line.contains("[download] Destination:", ignoreCase = true)) {
                        streamCount++
                        currentStreamTotal = 0L
                    }
                    val speedRaw = speedRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                    val speedClean = speedRaw.replace("MiB/s", "MB/s").replace("KiB/s", "KB/s").replace("GiB/s", "GB/s")
                    totalSizeRegex.find(line)?.let { m ->
                        val v = m.groupValues[1].toDoubleOrNull()
                        val unit = m.groupValues[2].uppercase(Locale.US)
                        if (v != null && v > 0.0) {
                            currentStreamTotal = when {
                                unit.startsWith("G") -> (v * 1024.0 * 1024.0 * 1024.0).toLong()
                                unit.startsWith("M") -> (v * 1024.0 * 1024.0).toLong()
                                unit.startsWith("K") -> (v * 1024.0).toLong()
                                else -> v.toLong()
                            }
                        }
                    }

                    val merging = line.contains("[Merger]", ignoreCase = true) ||
                        line.contains("[ExtractAudio]", ignoreCase = true) ||
                        line.contains("[VideoRemuxer]", ignoreCase = true) ||
                        line.contains("Merging formats", ignoreCase = true)

                    val safePct = if (progress.isFinite()) progress.coerceIn(0f, 100f) else 0f
                    val mappedPct = when {
                        merging -> 99f
                        expectsTwoStreams && streamCount <= 1 -> safePct * 0.85f
                        expectsTwoStreams && streamCount >= 2 -> 85f + (safePct * 0.13f)
                        else -> safePct * 0.98f
                    }
                    if (mappedPct > maxOverallPct) maxOverallPct = mappedPct

                    val estTotal = (expectedVideoBytes + expectedAudioBytes).takeIf { it > 0L } ?: currentStreamTotal
                    val estDone = if (estTotal > 0L) ((maxOverallPct / 100f) * estTotal).toLong() else 0L

                    onProgress(
                        DownloadProgressUpdate(
                            progress = maxOverallPct,
                            etaSeconds = etaInSeconds,
                            speedText = speedClean,
                            isMerging = merging,
                            isConnecting = (maxOverallPct <= 0f && !merging && speedClean.isBlank()),
                            downloadedBytes = estDone,
                            totalBytes = estTotal
                        )
                    )
                }

                if (response.exitCode != 0) {
                    throw IllegalStateException(
                        response.err.lineSequence().lastOrNull { it.isNotBlank() }
                            ?: "Download failed (exit code ${response.exitCode})"
                    )
                }

                val expectedExt = outputFormat.extension
                val outputFile = workDir.listFiles()
                    ?.filter { f ->
                        f.isFile &&
                            !f.name.endsWith(".part") &&
                            !f.name.endsWith(".ytdl") &&
                            !f.name.endsWith(".aria2") &&
                            !f.name.endsWith(".temp") &&
                            !f.name.endsWith(".srt") &&
                            !f.name.endsWith(".vtt")
                    }
                    ?.sortedByDescending { it.lastModified() }
                    ?.firstOrNull { f ->
                        val prev = beforeFiles[f.name]
                        (prev == null || f.lastModified() > prev.lastModified()) &&
                            f.extension.equals(expectedExt, ignoreCase = true)
                    }
                    ?: workDir.listFiles()
                        ?.filter { f ->
                            f.isFile &&
                                !f.name.endsWith(".part") &&
                                !f.name.endsWith(".ytdl") &&
                                !f.name.endsWith(".aria2") &&
                                !f.name.endsWith(".srt") &&
                                !f.name.endsWith(".vtt")
                        }
                        ?.maxByOrNull { it.lastModified() }
                    ?: throw IllegalStateException("Downloaded file not found in work directory")

                outputFile
            }

            if (result.isSuccess) {
                return@withContext result
            } else {
                lastError = result.exceptionOrNull()
                if (lastError is InterruptedException || lastError?.message?.contains("canceled", true) == true) {
                    return@withContext Result.failure(lastError)
                }
                Log.w(tag, "Download attempt failed for $taskId: ${lastError?.message}")
            }
        }

        Result.failure(lastError ?: IllegalStateException("Download failed"))
    }

    private fun formatFfmpegTime(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    private fun scoreVideoFormat(
        f: JsonObject,
        durationSeconds: Long?,
        codecPref: CodecPreference
    ): Double {
        val ext = f["ext"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val vcodec = f["vcodec"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val proto = f["protocol"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val isHttps = proto == "https" || proto == "http"
        val isM3u8 = proto.contains("m3u8")
        val exactSize = f["filesize"]?.jsonPrimitive?.longOrNull ?: 0L
        val estBytes = estimateSizeBytes(f, durationSeconds)
        val hasAudio = (f["acodec"]?.jsonPrimitive?.contentOrNull ?: "none") != "none"

        var score = 0.0
        if (isHttps) score += 10_000.0
        if (exactSize > 0L) score += 4_000.0
        if (isM3u8) score -= 8_000.0

        when (codecPref) {
            CodecPreference.COMPACT_VP9 -> {
                when {
                    vcodec.startsWith("vp9") || vcodec.startsWith("vp09") -> score += 2_500.0
                    vcodec.startsWith("av01") -> score += 2_000.0
                    vcodec.startsWith("avc1") || vcodec.contains("h264") -> score += 1_000.0
                }
                if (estBytes != null && estBytes > 0L) {
                    score -= (estBytes / (1024.0 * 1024.0)).coerceAtMost(1500.0)
                }
            }
            CodecPreference.SMALLEST_AV1 -> {
                when {
                    vcodec.startsWith("av01") -> score += 2_500.0
                    vcodec.startsWith("vp9") || vcodec.startsWith("vp09") -> score += 2_000.0
                    vcodec.startsWith("avc1") || vcodec.contains("h264") -> score += 800.0
                }
                if (ext == "mp4") score += 250.0
                if (estBytes != null && estBytes > 0L) {
                    score -= (estBytes / (1024.0 * 1024.0)).coerceAtMost(1500.0)
                }
            }
            CodecPreference.COMPATIBLE_H264 -> {
                when {
                    vcodec.startsWith("avc1") || vcodec.contains("h264") -> score += 2_700.0
                    vcodec.startsWith("vp9") || vcodec.startsWith("vp09") -> score += 1_200.0
                    vcodec.startsWith("av01") -> score += 900.0
                }
                if (ext == "mp4") score += 600.0
                if (hasAudio) score += 150.0
            }
        }
        return score
    }

    private fun estimateSizeBytes(f: JsonObject?, durationSeconds: Long?): Long? {
        if (f == null) return null
        f["filesize"]?.jsonPrimitive?.longOrNull?.let { if (it > 0) return it }
        f["filesize_approx"]?.jsonPrimitive?.longOrNull?.let { if (it > 0) return it }
        val tbrKbps = f["tbr"]?.jsonPrimitive?.doubleOrNull ?: return null
        val duration = durationSeconds ?: return null
        return ((tbrKbps * 1000.0 / 8.0) * duration).roundToLong()
    }

    private fun cleanCodec(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "none") return null
        return raw.substringBefore('.').lowercase()
    }
}
