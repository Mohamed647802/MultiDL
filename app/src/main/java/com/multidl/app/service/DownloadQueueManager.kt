package com.multidl.app.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.multidl.app.core.DownloadStatus
import com.multidl.app.core.DownloadTask
import com.multidl.app.core.GlobalSettings
import com.multidl.app.data.AppPreferencesRepository
import com.multidl.app.data.StorageManager
import com.multidl.app.engine.YtDlpEngine
import com.multidl.app.sites.SiteRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val manuallyPausedIds = ConcurrentHashMap.newKeySet<String>()
    private val manuallyCanceledIds = ConcurrentHashMap.newKeySet<String>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    @Volatile
    private var currentSettings: GlobalSettings = GlobalSettings()

    init {
        scope.launch {
            preferences.settingsFlow.collect { settings ->
                currentSettings = settings
                dispatchQueue()
            }
        }
        scope.launch {
            val saved = runCatching { preferences.tasksFlow.first() }.getOrDefault(emptyList())
            // Restore interrupted active/queued downloads as PAUSED so cold startup never triggers background FGS crashes
            val restored = saved.map { task ->
                if (task.status == DownloadStatus.DOWNLOADING ||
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
        }
    }

    fun enqueue(task: DownloadTask) {
        val normalizedTask = if (task.id.isBlank()) task.copy(id = UUID.randomUUID().toString()) else task
        _tasks.update { listOf(normalizedTask) + it }
        persistTasks()
        ensureServiceRunning()
        dispatchQueue()
    }

    fun enqueueBatch(newTasks: List<DownloadTask>) {
        if (newTasks.isEmpty()) return
        val normalized = newTasks.map { t ->
            if (t.id.isBlank()) t.copy(id = UUID.randomUUID().toString()) else t
        }
        _tasks.update { normalized + it }
        persistTasks()
        ensureServiceRunning()
        dispatchQueue()
    }

    fun pauseTask(taskId: String) {
        manuallyPausedIds.add(taskId)
        engine.cancelDownload(taskId)
        activeJobs.remove(taskId)?.cancel()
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
        activeJobs.remove(taskId)?.cancel()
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

    fun removeTask(taskId: String) {
        cancelTask(taskId)
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        persistTasks()
    }

    fun pauseAllActive() {
        _tasks.value
            .filter {
                it.status == DownloadStatus.QUEUED ||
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

    private fun dispatchQueue() {
        val maxConcurrent = currentSettings.maxConcurrentDownloads.coerceIn(1, 5)
        while (activeJobs.size < maxConcurrent) {
            val next = _tasks.value.lastOrNull {
                it.status == DownloadStatus.QUEUED && !activeJobs.containsKey(it.id)
            } ?: break
            startTask(next)
        }
    }

    private fun startTask(task: DownloadTask) {
        manuallyPausedIds.remove(task.id)
        manuallyCanceledIds.remove(task.id)
        ensureServiceRunning()

        updateTask(task.id) {
            it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null)
        }

        val job = scope.launch {
            try {
                val siteModule = SiteRegistry.byId(task.siteId)
                val siteSettings = currentSettings.settingsFor(
                    task.siteId,
                    siteModule.defaultQualityHeight,
                    siteModule.defaultFormat
                ).copy(preferNoWatermark = task.preferNoWatermark)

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
                    isDirectStream = task.isDirectStream
                ) { prog ->
                    if (!manuallyPausedIds.contains(task.id) && !manuallyCanceledIds.contains(task.id)) {
                        updateTask(task.id, persist = false) { current ->
                            current.copy(
                                status = if (prog.isMerging) DownloadStatus.MERGING else DownloadStatus.DOWNLOADING,
                                progress = prog.progress,
                                speedText = prog.speedText,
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

                storageManager.cleanupWorkDir(task.id)

                updateTask(task.id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 100f,
                        speedText = "",
                        etaSeconds = 0L,
                        outputFileUri = published.uriString,
                        outputFilePath = published.absolutePath,
                        targetFolderLabel = published.displayFolderLabel,
                        outputFileSizeBytes = published.sizeBytes,
                        completedAtMillis = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
            } catch (_: CancellationException) {
                // Handled by pause/cancel methods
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
                            errorMessage = "Retrying (${it.retryCount + 1}/$maxRetries)..."
                        )
                    }
                    delay(2000)
                } else {
                    updateTask(task.id) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            speedText = "",
                            etaSeconds = -1L,
                            errorMessage = (e.message ?: e.javaClass.simpleName).take(220)
                        )
                    }
                }
            } finally {
                activeJobs.remove(task.id)
                dispatchQueue()
            }
        }

        activeJobs[task.id] = job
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
