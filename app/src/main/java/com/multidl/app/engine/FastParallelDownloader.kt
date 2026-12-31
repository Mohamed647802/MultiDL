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
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * Pure-Kotlin high-speed parallel HTTP downloader for ALL platforms.
 * Eliminates the 20-35s Python/yt-dlp startup stall & "download-then-download" double progress bar
 * by downloading direct video & audio streams simultaneously with multi-chunk Range requests,
 * HTTP Range Resume support, unified 0-100% progress reporting, and fast single-pass FFmpeg remux/trim.
 */
class FastParallelDownloader(private val context: Context) {

    private val tag = "MultiDL.FastDL"
    private val defaultUa =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun downloadAndAssemble(
        videoUrl: String?,
        audioUrl: String?,
        outputFormat: OutputFormat,
        headers: Map<String, String>,
        workDir: File,
        trimStartSec: Long?,
        trimEndSec: Long?,
        isCancelled: () -> Boolean,
        ensureFfmpegReady: suspend () -> Unit,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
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

            // Signal "Connecting..." immediately so the UI never freezes on 0%
            onProgress(
                DownloadProgressUpdate(
                    progress = 0f,
                    etaSeconds = -1L,
                    speedText = "",
                    isMerging = false,
                    isConnecting = true,
                    downloadedBytes = 0L,
                    totalBytes = 0L
                )
            )

            // Probe exact sizes in parallel
            val videoProbe = if (needsVideo) probeStream(videoUrl!!, headers) else StreamProbe(-1L, false)
            val audioProbe = if (needsAudio && !effectiveAudioUrl.isNullOrBlank()) {
                probeStream(effectiveAudioUrl, headers)
            } else {
                StreamProbe(0L, false)
            }

            val totalExpected = (videoProbe.contentLength.coerceAtLeast(0L)) +
                (audioProbe.contentLength.coerceAtLeast(0L))

            val downloadedCounter = AtomicLong(0L)
            val startTimeMs = System.currentTimeMillis()
            val lastEmitMs = AtomicLong(0L)
            val lastSpeedBytes = AtomicLong(0L)
            val lastSpeedTimeMs = AtomicLong(startTimeMs)
            val cachedSpeedBps = AtomicLong(0L)

            fun emitProgress(force: Boolean = false) {
                val now = System.currentTimeMillis()
                val prev = lastEmitMs.get()
                if (!force && now - prev < 220L) return
                if (!lastEmitMs.compareAndSet(prev, now) && !force) return

                val done = downloadedCounter.get()
                val dt = (now - lastSpeedTimeMs.get()).coerceAtLeast(1L)
                var speedBps = cachedSpeedBps.get().toDouble()
                if (dt >= 500L) {
                    val dBytes = (done - lastSpeedBytes.get()).coerceAtLeast(0L)
                    val inst = dBytes * 1000.0 / dt
                    speedBps = if (speedBps <= 0.0) inst else (speedBps * 0.6 + inst * 0.4)
                    cachedSpeedBps.set(speedBps.toLong())
                    lastSpeedBytes.set(done)
                    lastSpeedTimeMs.set(now)
                }

                val pct = if (totalExpected > 0L) {
                    ((done.toDouble() / totalExpected.toDouble()) * 99.0).toFloat().coerceIn(0f, 99f)
                } else {
                    0f
                }
                val eta = if (totalExpected > 0L && speedBps > 1024.0) {
                    ((totalExpected - done).coerceAtLeast(0L) / speedBps).toLong()
                } else {
                    -1L
                }
                onProgress(
                    DownloadProgressUpdate(
                        progress = pct,
                        etaSeconds = eta,
                        speedText = formatSpeed(speedBps),
                        isMerging = false,
                        isConnecting = false,
                        downloadedBytes = done,
                        totalBytes = totalExpected
                    )
                )
            }

            val videoFile = File(workDir, "fast_video.part")
            val audioFile = File(workDir, "fast_audio.part")

            // Download video & audio simultaneously in parallel coroutines!
            coroutineScope {
                val jobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()
                if (needsVideo) {
                    jobs += async(Dispatchers.IO) {
                        downloadSingleOrSegmented(
                            url = videoUrl!!,
                            destFile = videoFile,
                            probe = videoProbe,
                            headers = headers,
                            downloadedCounter = downloadedCounter,
                            isCancelled = isCancelled,
                            onChunk = { emitProgress(false) }
                        )
                    }
                }
                if (needsAudio && !effectiveAudioUrl.isNullOrBlank()) {
                    jobs += async(Dispatchers.IO) {
                        downloadSingleOrSegmented(
                            url = effectiveAudioUrl,
                            destFile = audioFile,
                            probe = audioProbe,
                            headers = headers,
                            downloadedCounter = downloadedCounter,
                            isCancelled = isCancelled,
                            onChunk = { emitProgress(false) }
                        )
                    }
                }
                jobs.awaitAll()
            }

            if (isCancelled()) throw CancellationException("Download canceled")
            emitProgress(force = true)

            val hasTrim = (trimStartSec != null && trimStartSec > 0L) || (trimEndSec != null && trimEndSec > 0L)

            // Fast zero-copy path: already muxed MP4 with no separate audio and no trim
            if (outputFormat == OutputFormat.MP4 && needsVideo && !needsAudio && !hasTrim) {
                val finalMp4 = File(workDir, "output_final.mp4")
                if (finalMp4.exists()) finalMp4.delete()
                if (!videoFile.renameTo(finalMp4)) {
                    videoFile.copyTo(finalMp4, overwrite = true)
                    videoFile.delete()
                }
                return@runCatching finalMp4
            }

            // Enter REAL Merging / Post-processing stage (FFmpeg)
            onProgress(
                DownloadProgressUpdate(
                    progress = 99f,
                    etaSeconds = 0L,
                    speedText = "",
                    isMerging = true,
                    isConnecting = false,
                    downloadedBytes = downloadedCounter.get(),
                    totalBytes = totalExpected
                )
            )

            ensureFfmpegReady()
            val ffmpegPath = locateFfmpegBinary()
                ?: throw IllegalStateException("FFmpeg binary not available for muxing")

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
            videoFile.delete()
            audioFile.delete()
            outFile
        }
    }

    private suspend fun downloadSingleOrSegmented(
        url: String,
        destFile: File,
        probe: StreamProbe,
        headers: Map<String, String>,
        downloadedCounter: AtomicLong,
        isCancelled: () -> Boolean,
        onChunk: () -> Unit
    ) {
        val totalLen = probe.contentLength
        val existingLen = if (destFile.exists()) destFile.length() else 0L
        val markerFile = File(destFile.parentFile, "${destFile.name}.done")

        if (markerFile.exists() && destFile.exists() && (totalLen <= 0L || existingLen == totalLen)) {
            downloadedCounter.addAndGet(existingLen)
            onChunk()
            return
        }

        // Use parallel 4-connection chunked Range download when starting fresh & size >= 3 MB & Range supported
        val canUseParallel = existingLen == 0L && totalLen >= 3L * 1024L * 1024L &&
            (probe.acceptsRanges || url.contains("googlevideo.com", ignoreCase = true))

        if (canUseParallel) {
            val parallelOk = runCatching {
                downloadSegmented(
                    url = url,
                    destFile = destFile,
                    totalLen = totalLen,
                    headers = headers,
                    downloadedCounter = downloadedCounter,
                    isCancelled = isCancelled,
                    onChunk = onChunk
                )
            }
            if (parallelOk.isSuccess) {
                markerFile.createNewFile()
                return
            }
            if (isCancelled() || parallelOk.exceptionOrNull() is CancellationException) {
                throw CancellationException("Canceled")
            }
            // Fallback cleanly to single stream if Range segmented download failed
            Log.w(tag, "Segmented fallback to single stream: ${parallelOk.exceptionOrNull()?.message}")
            if (destFile.exists()) destFile.delete()
            downloadedCounter.set(0L)
        }

        // Single-stream download with HTTP Range Resume support
        var resumeFrom = if (destFile.exists()) destFile.length() else 0L
        if (totalLen > 0L && resumeFrom >= totalLen) {
            downloadedCounter.addAndGet(resumeFrom)
            markerFile.createNewFile()
            onChunk()
            return
        }

        val conn = openConnection(url, headers, rangeStart = if (resumeFrom > 0L) resumeFrom else null, rangeEnd = null)
        try {
            val code = conn.responseCode
            if (code == 416 && resumeFrom > 0L) {
                downloadedCounter.addAndGet(resumeFrom)
                markerFile.createNewFile()
                onChunk()
                return
            }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code for stream")
            }
            val append = (code == 206 && resumeFrom > 0L)
            if (append) {
                downloadedCounter.addAndGet(resumeFrom)
                onChunk()
            } else {
                resumeFrom = 0L
            }

            conn.inputStream.use { input ->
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
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadSegmented(
        url: String,
        destFile: File,
        totalLen: Long,
        headers: Map<String, String>,
        downloadedCounter: AtomicLong,
        isCancelled: () -> Boolean,
        onChunk: () -> Unit
    ) {
        // Pre-allocate target file size
        RandomAccessFile(destFile, "rw").use { it.setLength(totalLen) }

        val workers = 4
        // Keep chunk sizes <= 8 MB so YouTube googlevideo never throttles per-request bandwidth
        val maxSubChunk = 8L * 1024L * 1024L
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
                            val conn = openConnection(url, headers, rangeStart = cursor, rangeEnd = chunkEnd)
                            try {
                                val code = conn.responseCode
                                if (code != 206 && !(code == 200 && cursor == 0L && chunkEnd == totalLen - 1)) {
                                    throw IllegalStateException("Range HTTP $code")
                                }
                                raf.seek(cursor)
                                conn.inputStream.use { input ->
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
                            } finally {
                                conn.disconnect()
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
        }
    }

    private fun probeStream(url: String, headers: Map<String, String>): StreamProbe {
        return runCatching {
            val conn = openConnection(url, headers, rangeStart = 0L, rangeEnd = 0L)
            try {
                val code = conn.responseCode
                val acceptRanges = conn.getHeaderField("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                val contentRange = conn.getHeaderField("Content-Range")
                val totalFromRange = contentRange?.substringAfter('/')?.toLongOrNull()
                val len = when {
                    totalFromRange != null && totalFromRange > 0L -> totalFromRange
                    code == 200 && conn.contentLengthLong > 0L -> conn.contentLengthLong
                    else -> -1L
                }
                StreamProbe(len, code == 206 || acceptRanges)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(StreamProbe(-1L, false))
    }

    private fun openConnection(
        rawUrl: String,
        headers: Map<String, String>,
        rangeStart: Long?,
        rangeEnd: Long?
    ): HttpURLConnection {
        val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", headers["User-Agent"] ?: defaultUa)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Connection", "keep-alive")
            headers.forEach { (k, v) ->
                if (!k.equals("User-Agent", ignoreCase = true) && v.isNotBlank()) {
                    setRequestProperty(k, v)
                }
            }
            if (rangeStart != null) {
                val rangeVal = if (rangeEnd != null) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-"
                setRequestProperty("Range", rangeVal)
            }
        }
        return conn
    }

    private fun locateFfmpegBinary(): String? {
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
        val nativeLib = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (nativeLib.exists()) return nativeLib.absolutePath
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

        if (hasStart) {
            args += listOf("-ss", trimStartSec.toString())
        }
        if (videoFile != null) {
            args += listOf("-i", videoFile.absolutePath)
        }
        if (audioFile != null) {
            if (hasStart && videoFile != null) {
                args += listOf("-ss", trimStartSec.toString())
            }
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
        val pkgDir = File(context.noBackupFilesDir, "youtubedl-android/packages")
        if (pkgDir.exists()) {
            pkgDir.walkTopDown().maxDepth(3).filter { it.isDirectory && it.name == "lib" }.forEach {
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
