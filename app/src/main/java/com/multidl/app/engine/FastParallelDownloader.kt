package com.multidl.app.engine

import android.content.Context
import android.util.Log
import com.multidl.app.core.OutputFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

class FastParallelDownloader(private val context: Context) {

    private val tag = "MultiDL.FastDL"
    private val defaultUa =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun downloadAndAssemble(
        videoUrl: String?,
        audioUrl: String?,
        expectedVideoBytes: Long,
        expectedAudioBytes: Long,
        outputFormat: OutputFormat,
        headers: Map<String, String>,
        workDir: File,
        trimStartSec: Long?,
        trimEndSec: Long?,
        isCancelled: () -> Boolean,
        ensureFfmpegReady: suspend () -> Unit,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val videoFile = File(workDir, "fast_video.part")
        val audioFile = File(workDir, "fast_audio.part")
        runCatching {
            if (!workDir.exists()) workDir.mkdirs()

            val needsVideo = !outputFormat.isAudioOnly && !videoUrl.isNullOrBlank()
            val needsAudio = when {
                outputFormat.isAudioOnly -> !audioUrl.isNullOrBlank() || !videoUrl.isNullOrBlank()
                else -> !audioUrl.isNullOrBlank() && audioUrl != videoUrl
            }
            val effectiveAudioUrl = if (outputFormat.isAudioOnly) (audioUrl ?: videoUrl) else audioUrl

            if (!needsVideo && effectiveAudioUrl.isNullOrBlank()) {
                throw IllegalStateException("No direct stream URLs available")
            }

            onProgress(
                DownloadProgressUpdate(
                    progress = 0f,
                    etaSeconds = -1L,
                    speedText = "",
                    isMerging = false,
                    isConnecting = true,
                    downloadedBytes = 0L,
                    totalBytes = expectedVideoBytes.coerceAtLeast(0L) + expectedAudioBytes.coerceAtLeast(0L),
                    statusDetail = "HTTP/2 Direct"
                )
            )

            // Probe in parallel ONLY if expected bytes are unknown
            val (videoProbe, audioProbe) = coroutineScope {
                val vp = async(Dispatchers.IO) {
                    when {
                        !needsVideo -> StreamProbe(0L, false)
                        expectedVideoBytes > 0L -> StreamProbe(expectedVideoBytes, true)
                        else -> probeStream(videoUrl!!, sanitizeHeadersForUrl(videoUrl, headers))
                    }
                }
                val ap = async(Dispatchers.IO) {
                    when {
                        !needsAudio || effectiveAudioUrl.isNullOrBlank() -> StreamProbe(0L, false)
                        expectedAudioBytes > 0L -> StreamProbe(expectedAudioBytes, true)
                        else -> probeStream(effectiveAudioUrl, sanitizeHeadersForUrl(effectiveAudioUrl, headers))
                    }
                }
                vp.await() to ap.await()
            }

            val totalExpected = videoProbe.contentLength.coerceAtLeast(0L) + audioProbe.contentLength.coerceAtLeast(0L)

            val downloadedCounter = AtomicLong(0L)
            val startTimeMs = System.currentTimeMillis()
            val lastEmitMs = AtomicLong(0L)
            val lastSpeedBytes = AtomicLong(0L)
            val lastSpeedTimeMs = AtomicLong(startTimeMs)
            val cachedSpeedBps = AtomicLong(0L)
            val maxPctTenths = AtomicLong(0L)

            fun emitProgress(force: Boolean = false) {
                val now = System.currentTimeMillis()
                val prev = lastEmitMs.get()
                if (!force && now - prev < 180L) return
                if (!lastEmitMs.compareAndSet(prev, now) && !force) return

                val done = downloadedCounter.get()
                val dt = (now - lastSpeedTimeMs.get()).coerceAtLeast(1L)
                var speedBps = cachedSpeedBps.get().toDouble()
                if (dt >= 400L) {
                    val dBytes = (done - lastSpeedBytes.get()).coerceAtLeast(0L)
                    val inst = dBytes * 1000.0 / dt
                    speedBps = if (speedBps <= 0.0) inst else (speedBps * 0.6 + inst * 0.4)
                    cachedSpeedBps.set(speedBps.toLong())
                    lastSpeedBytes.set(done)
                    lastSpeedTimeMs.set(now)
                }

                val rawPct = if (totalExpected > 0L) {
                    ((done.toDouble() / totalExpected.toDouble()) * 98.0).toFloat().coerceIn(0f, 98f)
                } else 0f
                val tenths = (rawPct * 10f).toLong()
                val prevMax = maxPctTenths.get()
                val monoPct = if (tenths >= prevMax) {
                    maxPctTenths.set(tenths)
                    rawPct
                } else prevMax / 10f

                val eta = if (totalExpected > 0L && speedBps > 1024.0) {
                    ((totalExpected - done).coerceAtLeast(0L) / speedBps).toLong()
                } else -1L

                onProgress(
                    DownloadProgressUpdate(
                        progress = monoPct,
                        etaSeconds = eta,
                        speedText = formatSpeed(speedBps),
                        isMerging = false,
                        isConnecting = false,
                        downloadedBytes = done,
                        totalBytes = totalExpected,
                        statusDetail = ""
                    )
                )
            }

            coroutineScope {
                val jobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()
                if (needsVideo) {
                    jobs += async(Dispatchers.IO) {
                        downloadStreamSmart(
                            url = videoUrl!!,
                            destFile = videoFile,
                            probe = videoProbe,
                            headers = sanitizeHeadersForUrl(videoUrl, headers),
                            downloadedCounter = downloadedCounter,
                            isCancelled = isCancelled,
                            onChunk = { emitProgress(false) }
                        )
                    }
                }
                if (needsAudio && !effectiveAudioUrl.isNullOrBlank()) {
                    jobs += async(Dispatchers.IO) {
                        downloadStreamSmart(
                            url = effectiveAudioUrl,
                            destFile = audioFile,
                            probe = audioProbe,
                            headers = sanitizeHeadersForUrl(effectiveAudioUrl, headers),
                            downloadedCounter = downloadedCounter,
                            isCancelled = isCancelled,
                            onChunk = { emitProgress(false) }
                        )
                    }
                }
                jobs.awaitAll()
            }

            if (isCancelled()) throw CancellationException("Canceled")
            emitProgress(force = true)

            val hasTrim = (trimStartSec != null && trimStartSec > 0L) || (trimEndSec != null && trimEndSec > 0L)

            if (outputFormat == OutputFormat.MP4 && needsVideo && !needsAudio && !hasTrim) {
                val finalMp4 = File(workDir, "output_final.mp4")
                if (finalMp4.exists()) finalMp4.delete()
                if (!videoFile.renameTo(finalMp4)) {
                    videoFile.copyTo(finalMp4, overwrite = true)
                    videoFile.delete()
                }
                return@runCatching finalMp4
            }

            onProgress(
                DownloadProgressUpdate(
                    progress = 99f,
                    etaSeconds = 0L,
                    speedText = "",
                    isMerging = true,
                    isConnecting = false,
                    downloadedBytes = downloadedCounter.get(),
                    totalBytes = totalExpected,
                    statusDetail = "FFmpeg Fast Mux"
                )
            )

            ensureFfmpegReady()
            val ffmpegPath = locateFfmpegBinary()
                ?: throw IllegalStateException("FFmpeg binary not available")

            val outFile = File(workDir, "output_final.${outputFormat.extension}")
            if (outFile.exists()) outFile.delete()

            val args = buildFfmpegArgs(
                ffmpegPath = ffmpegPath,
                videoFile = if (needsVideo) videoFile else null,
                audioFile = if (needsAudio) audioFile else null,
                outputFile = outFile,
                outputFormat = outputFormat,
                trimStartSec = trimStartSec,
                trimEndSec = trimEndSec
            )

            runFfmpeg(args, isCancelled)

            if (!outFile.exists() || outFile.length() <= 0L) {
                throw IllegalStateException("FFmpeg produced empty output file")
            }
            cleanupPartFiles(workDir)
            outFile
        }.onFailure { err ->
            if (err !is CancellationException) {
                Log.w(tag, "FastParallelDownloader failed: ${err.message}", err)
                cleanupPartFiles(workDir)
            }
        }
    }

    private fun cleanupPartFiles(workDir: File) {
        runCatching {
            workDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("fast_") || f.name.endsWith(".done")) f.delete()
            }
        }
    }

    private fun isGoogleVideoUrl(url: String): Boolean =
        url.contains("googlevideo.com", ignoreCase = true)

    private fun sanitizeHeadersForUrl(url: String, headers: Map<String, String>): Map<String, String> {
        if (!isGoogleVideoUrl(url)) return headers
        val clean = LinkedHashMap<String, String>()
        headers["User-Agent"]?.let { clean["User-Agent"] = it }
        return clean
    }

    private suspend fun downloadStreamSmart(
        url: String,
        destFile: File,
        probe: StreamProbe,
        headers: Map<String, String>,
        downloadedCounter: AtomicLong,
        isCancelled: () -> Boolean,
        onChunk: () -> Unit
    ) {
        val totalLen = probe.contentLength
        val markerFile = File(destFile.parentFile, "${destFile.name}.done")
        val existingLen = if (destFile.exists()) destFile.length() else 0L

        if (markerFile.exists() && destFile.exists() && (totalLen <= 0L || existingLen == totalLen)) {
            downloadedCounter.addAndGet(existingLen)
            onChunk()
            return
        }

        val isYtCdn = isGoogleVideoUrl(url)

        if (existingLen == 0L && totalLen >= 2L * 1024L * 1024L && (probe.acceptsRanges || isYtCdn)) {
            val beforeBytes = downloadedCounter.get()
            val parallelRes = runCatching {
                downloadSegmented(
                    url = url,
                    destFile = destFile,
                    totalLen = totalLen,
                    useQueryRange = isYtCdn,
                    headers = headers,
                    downloadedCounter = downloadedCounter,
                    isCancelled = isCancelled,
                    onChunk = onChunk
                )
            }
            if (parallelRes.isSuccess) {
                markerFile.createNewFile()
                return
            }
            if (isCancelled() || parallelRes.exceptionOrNull() is CancellationException) {
                throw CancellationException("Canceled")
            }
            val msg = parallelRes.exceptionOrNull()?.message.orEmpty()
            // Fail fast on 403/410 so caller can refresh expired URL immediately instead of wasting time
            if (msg.contains("HTTP 403") || msg.contains("HTTP 410") || msg.contains("HTTP 404")) {
                throw IllegalStateException(msg)
            }
            Log.w(tag, "Segmented fallback to single stream: $msg")
            if (destFile.exists()) destFile.delete()
            downloadedCounter.set(beforeBytes)
        }

        var resumeFrom = if (destFile.exists()) destFile.length() else 0L
        if (totalLen > 0L && resumeFrom >= totalLen) {
            downloadedCounter.addAndGet(resumeFrom)
            markerFile.createNewFile()
            onChunk()
            return
        }

        val reqUrl = if (isYtCdn && resumeFrom > 0L && totalLen > 0L) {
            appendQueryRange(url, resumeFrom, totalLen - 1)
        } else url

        val req = buildRequest(
            rawUrl = reqUrl,
            headers = headers,
            rangeStart = if (!isYtCdn && resumeFrom > 0L) resumeFrom else null,
            rangeEnd = null
        )

        client.newCall(req).execute().use { resp ->
            val code = resp.code
            if (code == 416 && resumeFrom > 0L) {
                downloadedCounter.addAndGet(resumeFrom)
                markerFile.createNewFile()
                onChunk()
                return
            }
            if (!resp.isSuccessful) throw IllegalStateException("HTTP $code for stream")
            val append = (resumeFrom > 0L && (code == 206 || isYtCdn))
            if (append) {
                downloadedCounter.addAndGet(resumeFrom)
                onChunk()
            }
            val body = resp.body ?: throw IllegalStateException("Empty stream body")
            body.byteStream().use { input ->
                FileOutputStream(destFile, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        if (isCancelled()) throw CancellationException("Canceled")
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        downloadedCounter.addAndGet(read.toLong())
                        onChunk()
                    }
                    out.flush()
                }
            }
            markerFile.createNewFile()
        }
    }

    private suspend fun downloadSegmented(
        url: String,
        destFile: File,
        totalLen: Long,
        useQueryRange: Boolean,
        headers: Map<String, String>,
        downloadedCounter: AtomicLong,
        isCancelled: () -> Boolean,
        onChunk: () -> Unit
    ) {
        RandomAccessFile(destFile, "rw").use { it.setLength(totalLen) }

        val workers = 4
        val maxSubChunk = 4L * 1024L * 1024L
        val sliceSize = (totalLen + workers - 1) / workers

        coroutineScope {
            val jobs = (0 until workers).mapNotNull { i ->
                val start = i * sliceSize
                val end = minOf(totalLen - 1, (i + 1) * sliceSize - 1)
                if (start > end) return@mapNotNull null

                async(Dispatchers.IO) {
                    var cursor = start
                    RandomAccessFile(destFile, "rw").use { raf ->
                        while (cursor <= end) {
                            coroutineContext.ensureActive()
                            if (isCancelled()) throw CancellationException("Canceled")
                            val chunkEnd = minOf(end, cursor + maxSubChunk - 1)

                            val chunkUrl = if (useQueryRange) appendQueryRange(url, cursor, chunkEnd) else url
                            val req = buildRequest(
                                rawUrl = chunkUrl,
                                headers = headers,
                                rangeStart = if (useQueryRange) null else cursor,
                                rangeEnd = if (useQueryRange) null else chunkEnd
                            )
                            client.newCall(req).execute().use { resp ->
                                val code = resp.code
                                val ok = if (useQueryRange) resp.isSuccessful
                                else code == 206 || (code == 200 && cursor == 0L && chunkEnd == totalLen - 1)
                                if (!ok) throw IllegalStateException("Chunk HTTP $code")

                                val body = resp.body ?: throw IllegalStateException("Empty chunk body")
                                raf.seek(cursor)
                                body.byteStream().use { input ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        coroutineContext.ensureActive()
                                        if (isCancelled()) throw CancellationException("Canceled")
                                        val read = input.read(buf)
                                        if (read <= 0) break
                                        raf.write(buf, 0, read)
                                        cursor += read
                                        downloadedCounter.addAndGet(read.toLong())
                                        onChunk()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
        }
    }

    private fun appendQueryRange(url: String, start: Long, end: Long): String {
        val clean = url.replace(Regex("[&?]range=[^&]*"), "")
        val sep = if (clean.contains("?")) "&" else "?"
        return "${clean}${sep}range=$start-$end"
    }

    private fun probeStream(url: String, headers: Map<String, String>): StreamProbe {
        return runCatching {
            val req = buildRequest(url, headers, rangeStart = 0L, rangeEnd = 0L)
            client.newCall(req).execute().use { resp ->
                val code = resp.code
                val acceptRanges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange?.substringAfter('/')?.toLongOrNull()
                val contentLen = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val len = when {
                    totalFromRange != null && totalFromRange > 0L -> totalFromRange
                    code == 200 && contentLen > 0L -> contentLen
                    else -> -1L
                }
                StreamProbe(len, code == 206 || acceptRanges)
            }
        }.getOrDefault(StreamProbe(-1L, false))
    }

    private fun buildRequest(
        rawUrl: String,
        headers: Map<String, String>,
        rangeStart: Long?,
        rangeEnd: Long?
    ): Request {
        val b = Request.Builder()
            .url(rawUrl)
            .header("User-Agent", headers["User-Agent"] ?: defaultUa)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        headers.forEach { (k, v) ->
            if (!k.equals("User-Agent", ignoreCase = true) && v.isNotBlank()) {
                b.header(k, v)
            }
        }
        if (rangeStart != null) {
            val rangeVal = if (rangeEnd != null) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-"
            b.header("Range", rangeVal)
        }
        return b.build()
    }

    private fun locateFfmpegBinary(): String? {
        val nativeLib = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (nativeLib.exists()) return nativeLib.absolutePath
        val baseDir = File(context.noBackupFilesDir, "youtubedl-android")
        if (baseDir.exists()) {
            val found = baseDir.walkTopDown().firstOrNull { f ->
                f.isFile && (f.name == "ffmpeg" || f.name == "libffmpeg.so")
            }
            if (found != null) {
                runCatching { found.setExecutable(true) }
                return found.absolutePath
            }
        }
        return null
    }

    private fun buildFfmpegArgs(
        ffmpegPath: String,
        videoFile: File?,
        audioFile: File?,
        outputFile: File,
        outputFormat: OutputFormat,
        trimStartSec: Long?,
        trimEndSec: Long?
    ): List<String> {
        val args = mutableListOf(ffmpegPath, "-y", "-hide_banner", "-loglevel", "error")
        val hasStart = trimStartSec != null && trimStartSec > 0L
        val hasEnd = trimEndSec != null && trimEndSec > 0L

        if (hasStart) args += listOf("-ss", trimStartSec.toString())
        if (videoFile != null) args += listOf("-i", videoFile.absolutePath)
        if (audioFile != null) {
            if (hasStart && videoFile != null) args += listOf("-ss", trimStartSec.toString())
            args += listOf("-i", audioFile.absolutePath)
        }
        if (hasEnd) {
            val duration = if (hasStart) (trimEndSec!! - trimStartSec!!).coerceAtLeast(1L) else trimEndSec!!
            args += listOf("-t", duration.toString())
        }

        when (outputFormat) {
            OutputFormat.MP4 -> {
                if (videoFile != null && audioFile != null) {
                    args += listOf("-map", "0:v:0", "-map", "1:a:0", "-c", "copy", "-movflags", "+faststart")
                } else {
                    args += listOf("-c", "copy", "-movflags", "+faststart")
                }
            }
            OutputFormat.M4A -> {
                args += listOf("-vn", "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart")
            }
            OutputFormat.MP3 -> {
                args += listOf("-vn", "-codec:a", "libmp3lame", "-qscale:a", "0")
            }
        }
        args += outputFile.absolutePath
        return args
    }

    private fun runFfmpeg(args: List<String>, isCancelled: () -> Boolean) {
        val pb = ProcessBuilder(args).redirectErrorStream(true)
        val env = pb.environment()
        val libPaths = mutableListOf<String>()
        val ytdlRoot = File(context.noBackupFilesDir, "youtubedl-android")
        if (ytdlRoot.exists()) {
            ytdlRoot.walkTopDown().filter { it.isDirectory && (it.name == "lib" || it.name == "lib64") }.forEach {
                libPaths += it.absolutePath
            }
        }
        libPaths += context.applicationInfo.nativeLibraryDir
        env["LD_LIBRARY_PATH"] = libPaths.distinct().joinToString(":")

        val process = pb.start()
        val outputBuf = StringBuilder()
        try {
            process.inputStream.bufferedReader().use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (isCancelled()) {
                        process.destroyForcibly()
                        throw CancellationException("Canceled during FFmpeg merge")
                    }
                    if (outputBuf.length < 1000) outputBuf.appendLine(line)
                }
            }
            val exit = process.waitFor()
            if (exit != 0) {
                throw IllegalStateException("FFmpeg exit $exit: ${outputBuf.toString().trim()}")
            }
        } finally {
            runCatching { process.destroy() }
        }
    }

    private fun formatSpeed(bps: Double): String {
        if (bps <= 0.0) return ""
        val kbps = bps / 1024.0
        val mbps = kbps / 1024.0
        return when {
            mbps >= 1.0 -> String.format(Locale.US, "%.2f MB/s", mbps)
            else -> String.format(Locale.US, "%.0f KB/s", kbps)
        }
    }

    private data class StreamProbe(val contentLength: Long, val acceptsRanges: Boolean)
}
