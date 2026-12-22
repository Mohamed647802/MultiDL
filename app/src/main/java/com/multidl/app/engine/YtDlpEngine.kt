package com.multidl.app.engine

import android.content.Context
import android.util.Log
import com.multidl.app.core.MediaAnalysisResult
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.PlaylistEntry
import com.multidl.app.core.SiteSettings
import com.multidl.app.core.VideoFormatOption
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
import kotlin.math.roundToLong

data class DownloadProgressUpdate(
    val progress: Float,
    val etaSeconds: Long,
    val speedText: String,
    val isMerging: Boolean
)

class YtDlpEngine(private val context: Context) {

    private val tag = "MultiDL.Engine"
    private val initMutex = Mutex()
    @Volatile
    private var initialized = false
    @Volatile
    private var aria2cAvailable = false
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        if (initialized) return@withContext Result.success(Unit)
        initMutex.withLock {
            if (initialized) return@withContext Result.success(Unit)
            runCatching {
                YoutubeDL.getInstance().init(context)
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
            }
        }
    }

    fun getCurrentVersion(): String {
        return runCatching {
            YoutubeDL.getInstance().version(context) ?: "0.18.1"
        }.getOrDefault("0.18.1")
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

    suspend fun analyzeUrl(
        rawUrl: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings
    ): Result<MediaAnalysisResult> = withContext(Dispatchers.IO) {
        ensureInitialized().getOrElse { return@withContext Result.failure(it) }

        val url = siteModule.normalizeUrl(rawUrl)
        val isDirect = SiteRegistry.isDirectMediaUrl(url)

        val optionAttempts = mutableListOf<List<Pair<String, String>>>()
        val baseOpts = siteModule.buildBaseOptions(siteSettings)
        optionAttempts += baseOpts
        siteModule.buildFallbackOptionSets(siteSettings).forEach { extra ->
            optionAttempts += (baseOpts + extra)
        }

        var lastError: Throwable? = null
        for (opts in optionAttempts) {
            val attempt = runCatching {
                val request = YoutubeDLRequest(url)
                request.addOption("--dump-single-json")
                request.addOption("--flat-playlist")
                request.addOption("--no-warnings")
                request.addOption("--geo-bypass")
                request.addOption("--socket-timeout", "20")
                opts.forEach { (flag, value) ->
                    if (value.isEmpty()) request.addOption(flag) else request.addOption(flag, value)
                }

                val response = YoutubeDL.getInstance().execute(request, "analyze_${System.nanoTime()}")
                val payload = response.out.trim()
                if (payload.isEmpty()) {
                    throw IllegalStateException("Empty metadata response from engine")
                }
                parseAnalysisJson(payload, url, siteModule, siteSettings, isDirect)
            }

            if (attempt.isSuccess) {
                return@withContext attempt
            } else {
                lastError = attempt.exceptionOrNull()
                Log.w(tag, "Analysis attempt failed for ${siteModule.id}: ${lastError?.message}")
            }
        }

        // Fallback for direct media URLs when yt-dlp metadata inspection fails
        if (isDirect) {
            val fileName = url.substringBefore('?').substringAfterLast('/').ifBlank { "direct_video" }
            val ext = fileName.substringAfterLast('.', "mp4").lowercase()
            val isAudio = ext in setOf("mp3", "m4a", "aac", "ogg", "opus")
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
                estimatedTotalBytes = null
            )
            return@withContext Result.success(
                MediaAnalysisResult(
                    url = url,
                    siteId = siteModule.id,
                    title = fileName.substringBeforeLast('.'),
                    uploader = SiteModule.extractHost(url),
                    durationSeconds = null,
                    thumbnailUrl = null,
                    isDirectStream = true,
                    videoOptions = if (isAudio) emptyList() else listOf(directVideoOpt),
                    audioOptions = buildStandardAudioOptions(null)
                )
            )
        }

        Result.failure(lastError ?: IllegalStateException("Failed to analyze URL"))
    }

    private fun parseAnalysisJson(
        payload: String,
        url: String,
        siteModule: SiteModule,
        siteSettings: SiteSettings,
        isDirect: Boolean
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
                    siteModule.id == com.multidl.app.core.SiteId.YOUTUBE -> "https://www.youtube.com/watch?v=$rawEntryUrl"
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
                    videoOptions = buildFallbackVideoOptions(siteModule, siteSettings),
                    audioOptions = buildStandardAudioOptions(null),
                    playlistEntries = playlistEntries
                )
            }
        }

        val formats = root["formats"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }

        // Find best audio size to estimate merged video+audio size accurately
        val audioCandidates = formats.filter { f ->
            val vcodec = f["vcodec"]?.jsonPrimitive?.contentOrNull ?: "none"
            val acodec = f["acodec"]?.jsonPrimitive?.contentOrNull ?: "none"
            vcodec == "none" && acodec != "none"
        }
        val bestAudioObj = audioCandidates.maxByOrNull { f ->
            val extBonus = if (f["ext"]?.jsonPrimitive?.contentOrNull == "m4a") 1000.0 else 0.0
            (f["abr"]?.jsonPrimitive?.doubleOrNull ?: f["tbr"]?.jsonPrimitive?.doubleOrNull ?: 0.0) + extBonus
        }
        val bestAudioSize = estimateSizeBytes(bestAudioObj, duration)

        // Collect all distinct video heights with best stream info per height
        val videoByHeight = linkedMapOf<Int, JsonObject>()
        for (f in formats) {
            val vcodec = f["vcodec"]?.jsonPrimitive?.contentOrNull ?: "none"
            if (vcodec == "none") continue
            val height = f["height"]?.jsonPrimitive?.intOrNull ?: 0
            if (height <= 0) continue

            val existing = videoByHeight[height]
            if (existing == null || scoreVideoFormat(f) > scoreVideoFormat(existing)) {
                videoByHeight[height] = f
            }
        }

        val videoOptions = videoByHeight.entries
            .sortedByDescending { it.key }
            .map { (height, f) ->
                val vcodec = cleanCodec(f["vcodec"]?.jsonPrimitive?.contentOrNull)
                val acodec = cleanCodec(f["acodec"]?.jsonPrimitive?.contentOrNull)
                val fps = f["fps"]?.jsonPrimitive?.doubleOrNull?.toInt()
                val hasAudio = (f["acodec"]?.jsonPrimitive?.contentOrNull ?: "none") != "none"
                val videoBytes = estimateSizeBytes(f, duration)
                val totalBytes = when {
                    videoBytes == null -> null
                    hasAudio -> videoBytes
                    bestAudioSize != null -> videoBytes + bestAudioSize
                    else -> videoBytes
                }
                val resLabel = when {
                    height >= 2160 -> "4K (${height}p)"
                    height >= 1440 -> "2K (${height}p)"
                    height >= 1080 -> "Full HD (${height}p)"
                    height >= 720 -> "HD (${height}p)"
                    else -> "${height}p"
                }
                val fpsPart = if (fps != null && fps > 30) " • ${fps}fps" else ""
                val selector = siteModule.buildFormatSelector(
                    requestedHeight = height,
                    format = OutputFormat.MP4,
                    preferNoWatermark = siteSettings.preferNoWatermark
                )

                VideoFormatOption(
                    formatId = f["format_id"]?.jsonPrimitive?.contentOrNull ?: "${height}p",
                    label = "$resLabel$fpsPart",
                    height = height,
                    fps = fps,
                    vcodec = vcodec,
                    acodec = if (hasAudio) acodec else "original",
                    ext = "mp4",
                    fileSizeBytes = videoBytes,
                    isAudioOnly = false,
                    hasEmbeddedAudio = true, // Always merged with original audio by engine
                    outputFormat = OutputFormat.MP4,
                    formatSelector = selector,
                    estimatedTotalBytes = totalBytes
                )
            }
            .ifEmpty { buildFallbackVideoOptions(siteModule, siteSettings) }

        val audioOptions = buildStandardAudioOptions(bestAudioSize)

        return MediaAnalysisResult(
            url = url,
            siteId = siteModule.id,
            title = title,
            uploader = uploader,
            durationSeconds = duration,
            thumbnailUrl = thumbnail,
            isPlaylist = false,
            isDirectStream = isDirect,
            videoOptions = videoOptions,
            audioOptions = audioOptions
        )
    }

    private fun buildFallbackVideoOptions(
        siteModule: SiteModule,
        siteSettings: SiteSettings
    ): List<VideoFormatOption> {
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
                vcodec = "h264",
                acodec = "original",
                ext = "mp4",
                fileSizeBytes = null,
                isAudioOnly = false,
                hasEmbeddedAudio = true,
                outputFormat = OutputFormat.MP4,
                formatSelector = siteModule.buildFormatSelector(
                    requestedHeight = height,
                    format = OutputFormat.MP4,
                    preferNoWatermark = siteSettings.preferNoWatermark
                ),
                estimatedTotalBytes = null
            )
        }
    }

    private fun buildStandardAudioOptions(bestAudioBytes: Long?): List<VideoFormatOption> {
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
                formatSelector = "bestaudio[ext=m4a]/bestaudio/best",
                estimatedTotalBytes = bestAudioBytes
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
                formatSelector = "bestaudio/best",
                estimatedTotalBytes = bestAudioBytes?.let { (it * 1.15).toLong() }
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
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        ensureInitialized().getOrElse { return@withContext Result.failure(it) }

        if (!workDir.exists()) workDir.mkdirs()
        // Keep partial files for resume, remove stale marker files only on completion
        val template = File(workDir, "%(title).120B [%(id)s].%(ext)s").absolutePath
        val normalizedUrl = siteModule.normalizeUrl(url)

        val optionAttempts = mutableListOf<List<Pair<String, String>>>()
        val baseOpts = siteModule.buildBaseOptions(siteSettings)
        optionAttempts += baseOpts
        siteModule.buildFallbackOptionSets(siteSettings).forEach { extra ->
            optionAttempts += (baseOpts + extra)
        }

        val speedRegex = Regex("at\\s+([\\d.]+\\s*[KMGTP]?i?B/s)")
        val beforeFiles = workDir.listFiles()?.associateBy { it.name } ?: emptyMap()

        var lastError: Throwable? = null
        for (opts in optionAttempts) {
            val result = runCatching {
                val request = YoutubeDLRequest(normalizedUrl)
                request.addOption("-o", template)
                request.addOption("--restrict-filenames")
                request.addOption("--no-playlist")
                request.addOption("--continue")
                request.addOption("--retries", "3")
                request.addOption("--fragment-retries", "3")
                request.addOption("--newline")
                request.addOption("--no-warnings")
                request.addOption("--geo-bypass")

                when (outputFormat) {
                    OutputFormat.MP4 -> {
                        request.addOption("-f", formatSelector.ifBlank { "bestvideo+bestaudio/best" })
                        // Always merge video + original audio into a widely compatible MP4 container
                        request.addOption("--merge-output-format", "mp4")
                        request.addOption("--remux-video", "mp4")
                    }
                    OutputFormat.M4A -> {
                        request.addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                        request.addOption("-x")
                        request.addOption("--audio-format", "m4a")
                        request.addOption("--audio-quality", "0")
                    }
                    OutputFormat.MP3 -> {
                        request.addOption("-f", "bestaudio/best")
                        request.addOption("-x")
                        request.addOption("--audio-format", "mp3")
                        request.addOption("--audio-quality", "0")
                    }
                }

                if (useAria2c && aria2cAvailable && !isDirectStream && !normalizedUrl.contains(".m3u8")) {
                    request.addOption("--downloader", "aria2c")
                    request.addOption("--downloader-args", "aria2c:-x 8 -s 8 -k 1M --file-allocation=none")
                }

                opts.forEach { (flag, value) ->
                    if (value.isEmpty()) request.addOption(flag) else request.addOption(flag, value)
                }

                val response = YoutubeDL.getInstance().execute(request, taskId) { progress, etaInSeconds, line ->
                    val speedMatch = speedRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                    val merging = line.contains("[Merger]", ignoreCase = true) ||
                        line.contains("[ExtractAudio]", ignoreCase = true) ||
                        line.contains("[VideoRemuxer]", ignoreCase = true) ||
                        progress >= 99.9f
                    onProgress(
                        DownloadProgressUpdate(
                            progress = progress.coerceIn(0f, 100f),
                            etaSeconds = etaInSeconds,
                            speedText = speedMatch,
                            isMerging = merging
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
                            !f.name.endsWith(".temp")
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
                                !f.name.endsWith(".aria2")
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

    private fun scoreVideoFormat(f: JsonObject): Double {
        val ext = f["ext"]?.jsonPrimitive?.contentOrNull?.lowercase()
        val vcodec = f["vcodec"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val hasAudio = (f["acodec"]?.jsonPrimitive?.contentOrNull ?: "none") != "none"
        val tbr = f["tbr"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        var score = tbr
        if (ext == "mp4") score += 200.0
        if (vcodec.startsWith("avc1") || vcodec.contains("h264")) score += 300.0
        if (hasAudio) score += 100.0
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
