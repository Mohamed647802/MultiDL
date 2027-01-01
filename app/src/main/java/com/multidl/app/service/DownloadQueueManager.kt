package com.multidl.app.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.DownloadStatus
import com.multidl.app.core.DownloadTask
import com.multidl.app.core.GlobalSettings
import com.multidl.app.data.AppPreferencesRepository
import com.multidl.app.data.StorageManager
import com.multidl.app.engine.YtDlpEngine
import com.multidl.app.sites.SiteRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadQueueManager(
    private val context: Context,
    private val engine: YtDlpEngine,
    private val storageManager: StorageManager,
    private val preferences: AppPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dispatchLock = Any()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val manuallyPausedIds = ConcurrentHashMap.newKeySet<String>()
    private val manuallyCanceledIds = ConcurrentHashMap.newKeySet<String>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    @Volatile
    private var currentSettings: GlobalSettings = GlobalSettings()

    fun isArabicLanguage(): Boolean = currentSettings.language == AppLanguage.AR

    init {
        scope.launch {
            preferences.settingsFlow.collect { settings ->
                currentSettings = settings
                if (settings.wifiOnlyDownloads && !isWifiConnected()) {
                    pauseAllActive()
                } else {
                    dispatchQueue()
                }
            }
        }
        scope.launch {
            val saved = runCatching { preferences.tasksFlow.first() }.getOrDefault(emptyList())
            val restored = saved.map { task ->
                if (task.status == DownloadStatus.DOWNLOADING ||
                    task.status == DownloadStatus.CONNECTING ||
                    task.status == DownloadStatus.MERGING ||
                    task.status == DownloadStatus.ANALYZING ||
                    task.status == DownloadStatus.QUEUED
                ) {
                    task.copy(status = DownloadStatus.PAUSED, speedText = "", etaSeconds = -1L)
                } else {
                    task
                }
            }
            _tasks.value = restored
            val keepIds = restored.filter { it.status == DownloadStatus.PAUSED }.map { it.id }.toSet()
            storageManager.cleanupOrphanWorkDirs(keepIds)
        }
    }

    fun isWifiConnected(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.type == ConnectivityManager.TYPE_WIFI
            }
        }.getOrDefault(true)
    }

    fun hasDuplicate(url: String, qualityLabel: String): Boolean {
        val clean = url.trim()
        return _tasks.value.any {
            it.url.trim() == clean &&
                it.qualityLabel == qualityLabel &&
                (it.status == DownloadStatus.COMPLETED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.CONNECTING ||
                    it.status == DownloadStatus.QUEUED)
        }
    }

    fun enqueue(task: DownloadTask) = enqueueBatch(listOf(task))

    fun enqueueBatch(newTasks: List<DownloadTask>) {
        if (newTasks.isEmpty()) return
        synchronized(dispatchLock) {
            val existingIds = _tasks.value.mapTo(HashSet()) { it.id }
            val normalized = newTasks
                .map { t -> if (t.id.isBlank()) t.copy(id = UUID.randomUUID().toString()) else t }
                .filter { existingIds.add(it.id) }
            if (normalized.isEmpty()) return
            _tasks.update { normalized + it }
        }
        persistTasks()
        ensureServiceRunning()
        dispatchQueue()
    }

    fun pauseTask(taskId: String) {
        manuallyPausedIds.add(taskId)
        engine.cancelDownload(taskId)
        synchronized(dispatchLock) {
            activeJobs.remove(taskId)?.cancel()
        }
        updateTask(taskId) {
            if (it.status == DownloadStatus.COMPLETED) it
            else it.copy(status = DownloadStatus.PAUSED, speedText = "", etaSeconds = -1L)
        }
        dispatchQueue()
    }

    fun resumeTask(taskId: String) {
        manuallyPausedIds.remove(taskId)
        manuallyCanceledIds.remove(taskId)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                errorMessage = null,
                speedText = "",
                etaSeconds = -1L
            )
        }
        ensureServiceRunning()
        dispatchQueue()
    }

    fun retryTask(taskId: String) {
        manuallyPausedIds.remove(taskId)
        manuallyCanceledIds.remove(taskId)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                errorMessage = null,
                retryCount = 0,
                speedText = "",
                etaSeconds = -1L
            )
        }
        ensureServiceRunning()
        dispatchQueue()
    }

    fun cancelTask(taskId: String) {
        manuallyCanceledIds.add(taskId)
        engine.cancelDownload(taskId)
        synchronized(dispatchLock) {
            activeJobs.remove(taskId)?.cancel()
        }
        storageManager.cleanupWorkDir(taskId)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.CANCELED,
                speedText = "",
                etaSeconds = -1L
            )
        }
        dispatchQueue()
    }

    fun removeTask(taskId: String, deleteDeviceFile: Boolean = false) {
        val target = _tasks.value.firstOrNull { it.id == taskId }
        cancelTask(taskId)
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        persistTasks()
        if (deleteDeviceFile && target != null) {
            scope.launch {
                storageManager.deletePublishedFile(target.outputFileUri, target.outputFilePath)
            }
        }
    }

    fun renameTaskFile(taskId: String, newTitle: String, onDone: (Boolean) -> Unit = {}) {
        val target = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val trimmed = newTitle.trim()
        if (trimmed.isBlank()) return
        scope.launch {
            val res = storageManager.renamePublishedFile(
                uriString = target.outputFileUri,
                absolutePath = target.outputFilePath,
                newTitle = trimmed,
                outputFormat = target.outputFormat
            )
            res.onSuccess { (newUri, newPath) ->
                updateTask(taskId) {
                    it.copy(title = trimmed, outputFileUri = newUri, outputFilePath = newPath)
                }
                onDone(true)
            }.onFailure {
                onDone(false)
            }
        }
    }

    fun cleanupTempFiles(): Long {
        val activeIds = _tasks.value
            .filter {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.CONNECTING ||
                    it.status == DownloadStatus.MERGING ||
                    it.status == DownloadStatus.PAUSED
            }
            .map { it.id }
            .toSet()
        return storageManager.cleanupOrphanWorkDirs(activeIds)
    }

    fun pauseAllActive() {
        _tasks.value
            .filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.CONNECTING ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.MERGING
            }
            .forEach { pauseTask(it.id) }
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filterNot {
                it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.CANCELED
            }
        }
        persistTasks()
    }

    /**
     * Strictly synchronized queue dispatcher: atomically transitions QUEUED -> CONNECTING
     * and inserts the Job into activeJobs BEFORE starting it, preventing any duplicate execution!
     */
    private fun dispatchQueue() {
        val jobsToStart = mutableListOf<Job>()
        synchronized(dispatchLock) {
            val maxConcurrent = currentSettings.maxConcurrentDownloads.coerceIn(1, 5)
            while (activeJobs.size < maxConcurrent) {
                val next = _tasks.value.lastOrNull {
                    it.status == DownloadStatus.QUEUED && !activeJobs.containsKey(it.id)
                } ?: break

                if (currentSettings.wifiOnlyDownloads && !isWifiConnected()) {
                    updateTask(next.id) {
                        it.copy(
                            status = DownloadStatus.PAUSED,
                            speedText = "",
                            etaSeconds = -1L,
                            errorMessage = if (isArabicLanguage())
                                "بانتظار شبكة Wi-Fi (وضع الواي فاي فقط مفعّل)"
                            else
                                "Waiting for Wi-Fi (Wi-Fi Only mode enabled)"
                        )
                    }
                    continue
                }

                manuallyPausedIds.remove(next.id)
                manuallyCanceledIds.remove(next.id)

                updateTask(next.id, persist = false) {
                    it.copy(status = DownloadStatus.CONNECTING, errorMessage = null)
                }

                val job = createTaskJob(next)
                activeJobs[next.id] = job
                jobsToStart += job
            }
        }
        if (jobsToStart.isNotEmpty()) {
            ensureServiceRunning()
            jobsToStart.forEach { it.start() }
        }
    }

    private fun createTaskJob(task: DownloadTask): Job {
        return scope.launch(start = CoroutineStart.LAZY) {
            try {
                val siteModule = SiteRegistry.byId(task.siteId)
                val siteSettings = currentSettings.settingsFor(
                    task.siteId,
                    siteModule.defaultQualityHeight,
                    siteModule.defaultFormat
                ).copy(
                    preferNoWatermark = task.preferNoWatermark,
                    codecPreference = task.preferredCodec
                )

                val workDir = storageManager.workDirForTask(task.id)
                val dlResult = engine.downloadToWorkDir(
                    taskId = task.id,
                    url = task.url,
                    outputFormat = task.outputFormat,
                    formatSelector = task.formatSelector,
                    siteModule = siteModule,
                    siteSettings = siteSettings,
                    workDir = workDir,
                    useAria2c = currentSettings.useAria2cAccelerator,
                    isDirectStream = task.isDirectStream,
                    directVideoUrl = task.directVideoUrl,
                    directAudioUrl = task.directAudioUrl,
                    expectedVideoBytes = task.expectedVideoBytes,
                    expectedAudioBytes = task.expectedAudioBytes,
                    httpHeaders = task.httpHeaders,
                    refererUrl = task.refererUrl,
                    useBrowserCookies = currentSettings.useBrowserCookies,
                    downloadSubtitles = task.downloadSubtitles,
                    trimStartSec = task.trimStartSec,
                    trimEndSec = task.trimEndSec,
                    isCancelled = { manuallyPausedIds.contains(task.id) || manuallyCanceledIds.contains(task.id) }
                ) { prog ->
                    if (!manuallyPausedIds.contains(task.id) && !manuallyCanceledIds.contains(task.id)) {
                        val nextStatus = when {
                            prog.isMerging -> DownloadStatus.MERGING
                            prog.isConnecting -> DownloadStatus.CONNECTING
                            else -> DownloadStatus.DOWNLOADING
                        }
                        updateTask(task.id, persist = false) { current ->
                            current.copy(
                                status = nextStatus,
                                progress = prog.progress,
                                downloadedBytes = if (prog.downloadedBytes > 0L) prog.downloadedBytes else current.downloadedBytes,
                                totalBytes = if (prog.totalBytes > 0L) prog.totalBytes else current.totalBytes,
                                speedText = prog.speedText,
                                statusDetail = prog.statusDetail,
                                etaSeconds = prog.etaSeconds
                            )
                        }
                    }
                }

                if (manuallyPausedIds.contains(task.id) || manuallyCanceledIds.contains(task.id)) {
                    return@launch
                }

                val file = dlResult.getOrElse { throw it }

                updateTask(task.id, persist = false) {
                    it.copy(status = DownloadStatus.MERGING, progress = 99f, speedText = "", etaSeconds = 0L)
                }

                val published = storageManager.publishFile(
                    sourceFile = file,
                    desiredTitle = task.title,
                    outputFormat = task.outputFormat,
                    targetFolderUri = task.targetFolderUri,
                    targetFolderLabel = task.targetFolderLabel
                ).getOrElse { throw it }

                if (task.downloadSubtitles) {
                    workDir.listFiles()?.filter { it.isFile && it.extension.equals("srt", true) }?.forEach { srt ->
                        storageManager.publishSubtitleFile(srt, task.title, task.targetFolderUri)
                    }
                }

                storageManager.cleanupWorkDir(task.id)

                val completedTask = task.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 100f,
                    downloadedBytes = published.sizeBytes,
                    totalBytes = published.sizeBytes,
                    speedText = "",
                    etaSeconds = 0L,
                    outputFileUri = published.uriString,
                    outputFilePath = published.absolutePath,
                    targetFolderLabel = published.displayFolderLabel,
                    outputFileSizeBytes = published.sizeBytes,
                    completedAtMillis = System.currentTimeMillis(),
                    errorMessage = null
                )
                updateTask(task.id) { completedTask }
                DownloadForegroundService.showCompletedNotification(context, completedTask, isArabicLanguage())
            } catch (_: CancellationException) {
                // Handled by pause/cancel
            } catch (e: Throwable) {
                if (manuallyPausedIds.contains(task.id) || manuallyCanceledIds.contains(task.id)) {
                    return@launch
                }
                android.util.Log.e("MultiDL.Queue", "Task ${task.id} failed", e)
                val latest = _tasks.value.firstOrNull { it.id == task.id }
                val maxRetries = currentSettings.autoRetryCount.coerceIn(0, 5)
                val isRecoverable = e is Exception
                if (isRecoverable && latest != null && latest.retryCount < maxRetries) {
                    updateTask(task.id) {
                        it.copy(
                            status = DownloadStatus.QUEUED,
                            retryCount = it.retryCount + 1,
                            speedText = "",
                            etaSeconds = -1L,
                            errorMessage = if (isArabicLanguage())
                                "إعادة المحاولة (${it.retryCount + 1}/$maxRetries)..."
                            else
                                "Retrying (${it.retryCount + 1}/$maxRetries)..."
                        )
                    }
                    delay(2000)
                } else {
                    storageManager.cleanupWorkDir(task.id)
                    updateTask(task.id) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            speedText = "",
                            etaSeconds = -1L,
                            errorMessage = (e.message ?: e.javaClass.simpleName).take(350)
                        )
                    }
                }
            } finally {
                synchronized(dispatchLock) {
                    activeJobs.remove(task.id)
                }
                dispatchQueue()
            }
        }
    }

    private fun updateTask(taskId: String, persist: Boolean = true, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
        if (persist) persistTasks()
    }

    private fun persistTasks() {
        val snapshot = _tasks.value
        scope.launch {
            runCatching { preferences.saveTasks(snapshot) }
        }
    }

    private fun ensureServiceRunning() {
        val intent = Intent(context, DownloadForegroundService::class.java)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
