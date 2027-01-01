package com.multidl.app.ui

import kotlinx.serialization.json.Json

import kotlinx.serialization.encodeToString

import kotlinx.coroutines.Job

import kotlinx.coroutines.Dispatchers

import com.multidl.app.core.SettingsLayoutMode

import com.multidl.app.core.MultiDlBackupBundle

import com.multidl.app.core.BrowserSearchEngine

import com.multidl.app.core.BrowserHistoryEntry

import com.multidl.app.core.PlayerSettings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.multidl.app.MultiDLApp
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.BrowserBookmark
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.BrowserTabState
import com.multidl.app.core.CodecPreference
import com.multidl.app.core.DownloadTask
import com.multidl.app.core.GlobalSettings
import com.multidl.app.core.MediaAnalysisResult
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SaveMode
import com.multidl.app.core.SearchResultItem
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import com.multidl.app.core.VideoFormatOption
import com.multidl.app.data.BrowserCookieHelper
import com.multidl.app.sites.SiteRegistry
import com.multidl.app.ui.components.formatBytes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PendingSaveRequest(
    val tasksToEnqueue: List<DownloadTask>,
    val preselectedFolderUri: String?,
    val preselectedFolderLabel: String,
    val siteIdForOptionalOverride: SiteId?,
    val editableTitle: String = "",
    val isDuplicateWarning: Boolean = false
)

data class CapturedStream(
    val url: String,
    val label: String,
    val refererUrl: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class WorkspaceState(
    val selectedSiteId: SiteId = SiteId.YOUTUBE,
    val urlInput: String = "",
    val refererUrl: String? = null,
    val isAnalyzing: Boolean = false,
    val isSearching: Boolean = false,
    val analysisError: String? = null,
    val analysisResult: MediaAnalysisResult? = null,
    val searchResults: List<SearchResultItem> = emptyList(),
    val audioOnlyTabSelected: Boolean = false,
    val selectedFormatOptionId: String? = null,
    val selectedAudioTrackId: String? = null,
    val downloadSubtitles: Boolean = false,
    val trimEnabled: Boolean = false,
    val trimStartInput: String = "",
    val trimEndInput: String = "",
    val showSiteSettingsSheet: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as MultiDLApp).container
    val queueManager = container.queueManager
    val storageManager = container.storageManager

    val settings: StateFlow<GlobalSettings> = container.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, GlobalSettings())

    val browserPrefs: StateFlow<BrowserPreferences> = container.preferences.browserPrefsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserPreferences())

    val tasks: StateFlow<List<DownloadTask>> = container.queueManager.tasks

    private val _workspace = MutableStateFlow(WorkspaceState())
    val workspace: StateFlow<WorkspaceState> = _workspace.asStateFlow()

    private val _clipboardBannerUrl = MutableStateFlow<String?>(null)
    val clipboardBannerUrl: StateFlow<String?> = _clipboardBannerUrl.asStateFlow()

    private val _pendingSaveRequest = MutableStateFlow<PendingSaveRequest?>(null)
    val pendingSaveRequest: StateFlow<PendingSaveRequest?> = _pendingSaveRequest.asStateFlow()

    private val _engineUpdateStatus = MutableStateFlow<String?>(null)
    val engineUpdateStatus: StateFlow<String?> = _engineUpdateStatus.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _capturedStreams = MutableStateFlow<List<CapturedStream>>(emptyList())
    val capturedStreams: StateFlow<List<CapturedStream>> = _capturedStreams.asStateFlow()

    private val _externalOpenCounter = MutableStateFlow(0L)
    val externalOpenCounter: StateFlow<Long> = _externalOpenCounter.asStateFlow()

    private val _playingTaskId = MutableStateFlow<String?>(null)
    val playingTaskId: StateFlow<String?> = _playingTaskId.asStateFlow()

    private val confirmLock = Any()
    private var analyzeJob: Job? = null
    private val backupJson = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (settings.value.prewarmEngineOnLaunch) {
                container.engine.ensureInitialized()
            }
        }
    }

    fun cancelAnalysis() {
        analyzeJob?.cancel()
        analyzeJob = null
        _workspace.update { it.copy(isAnalyzing = false, isSearching = false) }
        emitToast(if (settings.value.language == AppLanguage.AR) "تم إلغاء التحليل" else "Analysis canceled")
    }
    private var lastClipboardSeen: String? = null

    fun openInBuiltInPlayer(taskId: String) {
        _playingTaskId.value = taskId
    }

    fun closeBuiltInPlayer() {
        _playingTaskId.value = null
    }

    fun selectSite(siteId: SiteId, prefillUrl: String? = null, refererUrl: String? = null) {
        val module = SiteRegistry.byId(siteId)
        val siteCfg = settings.value.settingsFor(siteId, module.defaultQualityHeight, module.defaultFormat)
        _workspace.value = WorkspaceState(
            selectedSiteId = siteId,
            urlInput = prefillUrl ?: "",
            refererUrl = refererUrl,
            audioOnlyTabSelected = siteCfg.defaultFormat.isAudioOnly
        )
        if (!prefillUrl.isNullOrBlank()) {
            analyzeCurrentUrl()
        }
    }

    fun openUrlAutoDetected(rawUrl: String, refererUrl: String? = null, fromExternalShare: Boolean = false) {
        val extracted = SiteRegistry.extractUrlsFromText(rawUrl).firstOrNull() ?: rawUrl.trim()
        val module = SiteRegistry.detectForUrl(extracted)
        selectSite(module.id, prefillUrl = extracted, refererUrl = refererUrl)
        if (fromExternalShare) {
            _externalOpenCounter.value = System.currentTimeMillis()
        }
    }

    fun updateUrlInput(value: String) {
        _workspace.update { it.copy(urlInput = value, analysisError = null) }
    }

    fun clearUrlInput() {
        _workspace.update {
            it.copy(
                urlInput = "",
                refererUrl = null,
                analysisResult = null,
                searchResults = emptyList(),
                analysisError = null,
                selectedFormatOptionId = null,
                selectedAudioTrackId = null,
                downloadSubtitles = false,
                trimEnabled = false,
                trimStartInput = "",
                trimEndInput = ""
            )
        }
    }

    fun clearAnalysisResult(): Boolean {
        val current = _workspace.value
        if (current.analysisResult != null) {
            _workspace.update { it.copy(analysisResult = null, selectedFormatOptionId = null, analysisError = null) }
            return true
        }
        if (current.searchResults.isNotEmpty()) {
            _workspace.update { it.copy(searchResults = emptyList(), analysisError = null) }
            return true
        }
        return false
    }

    fun setAudioOnlyTab(isAudio: Boolean) {
        _workspace.update { state ->
            val opts = if (isAudio) state.analysisResult?.audioOptions else state.analysisResult?.videoOptions
            state.copy(
                audioOnlyTabSelected = isAudio,
                selectedFormatOptionId = opts?.firstOrNull()?.formatId
            )
        }
    }

    fun selectFormatOption(formatId: String) {
        _workspace.update { it.copy(selectedFormatOptionId = formatId) }
    }

    fun selectAudioTrack(trackFormatId: String?) {
        _workspace.update { it.copy(selectedAudioTrackId = trackFormatId) }
    }

    fun setDownloadSubtitles(enabled: Boolean) {
        _workspace.update { it.copy(downloadSubtitles = enabled) }
    }

    fun setTrimEnabled(enabled: Boolean) {
        _workspace.update { it.copy(trimEnabled = enabled) }
    }

    fun setTrimStart(value: String) {
        _workspace.update { it.copy(trimStartInput = value) }
    }

    fun setTrimEnd(value: String) {
        _workspace.update { it.copy(trimEndInput = value) }
    }

    fun togglePlaylistEntry(index: Int) {
        _workspace.update { state ->
            val res = state.analysisResult ?: return@update state
            val updated = res.playlistEntries.map { entry ->
                if (entry.index == index) entry.copy(selected = !entry.selected) else entry
            }
            state.copy(analysisResult = res.copy(playlistEntries = updated))
        }
    }

    fun setAllPlaylistEntries(selected: Boolean) {
        _workspace.update { state ->
            val res = state.analysisResult ?: return@update state
            val updated = res.playlistEntries.map { it.copy(selected = selected) }
            state.copy(analysisResult = res.copy(playlistEntries = updated))
        }
    }

    fun setShowSiteSettings(show: Boolean) {
        _workspace.update { it.copy(showSiteSettingsSheet = show) }
    }

    fun onClipboardTextChecked(text: String?) {
        if (!settings.value.autoDetectClipboard || text.isNullOrBlank()) return
        val firstUrl = SiteRegistry.extractUrlsFromText(text).firstOrNull() ?: return
        if (firstUrl == lastClipboardSeen) return
        lastClipboardSeen = firstUrl
        _clipboardBannerUrl.value = firstUrl
    }

    fun dismissClipboardBanner() {
        _clipboardBannerUrl.value = null
    }

    fun selectSearchResult(item: SearchResultItem) {
        _workspace.update { it.copy(urlInput = item.url, refererUrl = null, analysisError = null) }
        analyzeCurrentUrl()
    }

    fun analyzeCurrentUrl() {
        val state = _workspace.value
        val rawInput = state.urlInput.trim()
        if (rawInput.isBlank()) {
            _workspace.update {
                it.copy(
                    analysisError = if (settings.value.language == AppLanguage.AR)
                        "من فضلك أدخل رابطاً أو كلمات بحث"
                    else
                        "Please enter a URL or search keywords"
                )
            }
            return
        }

        val extractedUrl = SiteRegistry.extractUrlsFromText(rawInput).firstOrNull()
        if (extractedUrl == null) {
            if (state.selectedSiteId == SiteId.GENERIC || state.selectedSiteId == SiteId.YOUTUBE) {
                runSmartSearch(rawInput)
                return
            }
            if (rawInput.contains(".") && !rawInput.contains(" ")) {
                val withHttps = "https://$rawInput"
                _workspace.update { it.copy(urlInput = withHttps) }
                analyzeResolvedUrl(withHttps)
                return
            }
            _workspace.update {
                it.copy(
                    analysisError = if (settings.value.language == AppLanguage.AR)
                        "من فضلك أدخل رابطاً صحيحاً يبدأ بـ http أو https (أو استخدم قسم البحث العام للبحث بالكلمات)"
                    else
                        "Please enter a valid URL starting with http:// or https:// (or use Smart Search for keywords)"
                )
            }
            return
        }

        if (extractedUrl != rawInput) {
            _workspace.update { it.copy(urlInput = extractedUrl) }
        }
        analyzeResolvedUrl(extractedUrl)
    }

    private fun runSmartSearch(query: String) {
        _workspace.update {
            it.copy(
                isSearching = true,
                isAnalyzing = false,
                analysisError = null,
                analysisResult = null,
                searchResults = emptyList()
            )
        }
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            val res = container.engine.searchVideos(query)
            res.onSuccess { items ->
                _workspace.update {
                    it.copy(
                        isSearching = false,
                        searchResults = items,
                        analysisError = if (items.isEmpty()) {
                            if (settings.value.language == AppLanguage.AR) "لم يتم العثور على نتائج لهذا البحث"
                            else "No videos found for this query"
                        } else null
                    )
                }
            }.onFailure { err ->
                _workspace.update {
                    it.copy(
                        isSearching = false,
                        analysisError = err.message?.take(220) ?: "Search failed"
                    )
                }
            }
        }
    }

    private fun analyzeResolvedUrl(rawUrl: String) {
        val state = _workspace.value
        val module = SiteRegistry.byId(state.selectedSiteId)
        val detectedModule = if (module.id == SiteId.GENERIC) SiteRegistry.detectForUrl(rawUrl) else module
        val siteCfg = settings.value.settingsFor(
            detectedModule.id,
            detectedModule.defaultQualityHeight,
            detectedModule.defaultFormat
        )

        _workspace.update {
            it.copy(
                isAnalyzing = true,
                isSearching = false,
                analysisError = null,
                analysisResult = null,
                selectedAudioTrackId = null,
                downloadSubtitles = false,
                trimEnabled = false
            )
        }

        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            val result = container.engine.analyzeUrl(
                rawUrl = rawUrl,
                siteModule = module,
                siteSettings = siteCfg,
                useBrowserCookies = settings.value.useBrowserCookies,
                refererUrl = state.refererUrl,
                fastNativeExtractorsEnabled = settings.value.fastNativeExtractorsEnabled
            )
            result.onSuccess { analysis ->
                val useAudioTab = siteCfg.defaultFormat.isAudioOnly && analysis.audioOptions.isNotEmpty()
                val preferredOpt = pickPreferredOption(
                    if (useAudioTab) analysis.audioOptions else analysis.videoOptions,
                    siteCfg
                )
                val originalTrack = analysis.audioTracks.firstOrNull { it.isOriginal }
                _workspace.update {
                    it.copy(
                        isAnalyzing = false,
                        analysisResult = analysis,
                        audioOnlyTabSelected = useAudioTab,
                        selectedFormatOptionId = preferredOpt?.formatId,
                        selectedAudioTrackId = originalTrack?.formatId
                    )
                }
            }.onFailure { err ->
                _workspace.update {
                    it.copy(
                        isAnalyzing = false,
                        analysisError = err.message?.take(260) ?: "Analysis failed"
                    )
                }
            }
        }
    }

    private fun pickPreferredOption(
        options: List<VideoFormatOption>,
        siteCfg: SiteSettings
    ): VideoFormatOption? {
        if (options.isEmpty()) return null
        if (siteCfg.defaultFormat.isAudioOnly) {
            return options.firstOrNull { it.outputFormat == siteCfg.defaultFormat } ?: options.first()
        }
        val targetH = siteCfg.defaultQualityHeight
        if (targetH <= 0) return options.first()
        return options.firstOrNull { it.height == targetH }
            ?: options.firstOrNull { it.height in 1..targetH }
            ?: options.first()
    }

    private fun parseTimeSeconds(raw: String): Long? {
        val clean = raw.trim()
        if (clean.isBlank()) return null
        val parts = clean.split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            1 -> parts[0].takeIf { it >= 0L }
            2 -> (parts[0] * 60L + parts[1]).takeIf { it >= 0L }
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]).takeIf { it >= 0L }
            else -> null
        }
    }

    fun requestStartDownloadFromAnalysis() {
        val state = _workspace.value
        val analysis = state.analysisResult ?: return
        val module = SiteRegistry.byId(analysis.siteId)
        val siteCfg = settings.value.settingsFor(module.id, module.defaultQualityHeight, module.defaultFormat)

        val optionsList = if (state.audioOnlyTabSelected) analysis.audioOptions else analysis.videoOptions
        val selectedOpt = optionsList.firstOrNull { it.formatId == state.selectedFormatOptionId }
            ?: optionsList.firstOrNull()
            ?: return

        // Only override audio track if user explicitly enabled Audio Language Selection in Settings
        val customTrack = if (settings.value.enableAudioLanguageSelection && !state.selectedAudioTrackId.isNullOrBlank()) {
            analysis.audioTracks.firstOrNull { it.formatId == state.selectedAudioTrackId && !it.isOriginal }
        } else null

        val effectiveAudioUrl = customTrack?.directUrl ?: selectedOpt.directAudioUrl
        val effectiveSelector = if (customTrack != null && !selectedOpt.isAudioOnly) {
            "${selectedOpt.formatId}+${customTrack.formatId}/${selectedOpt.formatSelector}"
        } else {
            selectedOpt.formatSelector
        }

        val trimStart = if (state.trimEnabled) parseTimeSeconds(state.trimStartInput) else null
        val trimEnd = if (state.trimEnabled) parseTimeSeconds(state.trimEndInput) else null

        val pendingTasks = if (analysis.isPlaylist && analysis.playlistEntries.isNotEmpty()) {
            analysis.playlistEntries.filter { it.selected }.map { entry ->
                DownloadTask(
                    id = UUID.randomUUID().toString(),
                    url = entry.url,
                    title = entry.title,
                    siteId = analysis.siteId,
                    thumbnailUrl = entry.thumbnailUrl ?: analysis.thumbnailUrl,
                    qualityLabel = selectedOpt.label,
                    formatSelector = effectiveSelector,
                    outputFormat = selectedOpt.outputFormat,
                    preferNoWatermark = siteCfg.preferNoWatermark,
                    isDirectStream = false,
                    downloadSubtitles = state.downloadSubtitles,
                    preferredCodec = siteCfg.effectiveCodec()
                )
            }
        } else {
            listOf(
                DownloadTask(
                    id = UUID.randomUUID().toString(),
                    url = analysis.url,
                    title = analysis.title,
                    siteId = analysis.siteId,
                    thumbnailUrl = analysis.thumbnailUrl,
                    qualityLabel = selectedOpt.label,
                    formatSelector = effectiveSelector,
                    outputFormat = selectedOpt.outputFormat,
                    preferNoWatermark = siteCfg.preferNoWatermark,
                    isDirectStream = analysis.isDirectStream,
                    directVideoUrl = selectedOpt.directVideoUrl,
                    directAudioUrl = effectiveAudioUrl,
                    expectedVideoBytes = selectedOpt.expectedVideoBytes,
                    expectedAudioBytes = customTrack?.fileSizeBytes ?: selectedOpt.expectedAudioBytes,
                    httpHeaders = selectedOpt.httpHeaders,
                    refererUrl = analysis.refererUrl ?: state.refererUrl,
                    downloadSubtitles = state.downloadSubtitles,
                    trimStartSec = trimStart,
                    trimEndSec = trimEnd,
                    audioTrackFormatId = customTrack?.formatId,
                    preferredCodec = siteCfg.effectiveCodec()
                )
            )
        }

        if (pendingTasks.isEmpty()) {
            emitToast(
                if (settings.value.language == AppLanguage.AR) "اختر مقطعاً واحداً على الأقل"
                else "Select at least one item"
            )
            return
        }

        val isDup = pendingTasks.size == 1 && queueManager.hasDuplicate(pendingTasks[0].url, pendingTasks[0].qualityLabel)
        initiateSaveFlow(pendingTasks, analysis.siteId, isDuplicate = isDup)
    }

    fun importBatchFromText(content: String) {
        val urls = SiteRegistry.extractUrlsFromText(content)
        if (urls.isEmpty()) {
            emitToast(
                if (settings.value.language == AppLanguage.AR) "لم يتم العثور على روابط صالحة في الملف"
                else "No valid URLs found in file"
            )
            return
        }

        val tasksToQueue = urls.map { url ->
            val module = SiteRegistry.detectForUrl(url)
            val siteCfg = settings.value.settingsFor(module.id, module.defaultQualityHeight, module.defaultFormat)
            val selector = module.buildFormatSelector(
                requestedHeight = siteCfg.defaultQualityHeight,
                format = siteCfg.defaultFormat,
                preferNoWatermark = siteCfg.preferNoWatermark,
                preferCompactSize = siteCfg.preferCompactSize,
                codecPreference = siteCfg.effectiveCodec()
            )
            val label = if (siteCfg.defaultFormat.isAudioOnly) {
                siteCfg.defaultFormat.extension.uppercase()
            } else if (siteCfg.defaultQualityHeight > 0) {
                "${siteCfg.defaultQualityHeight}p MP4"
            } else {
                "Best MP4"
            }
            DownloadTask(
                id = UUID.randomUUID().toString(),
                url = url,
                title = "${module.badgeText}_${url.substringAfterLast('/').take(24).ifBlank { "video" }}",
                siteId = module.id,
                qualityLabel = label,
                formatSelector = selector,
                outputFormat = siteCfg.defaultFormat,
                preferNoWatermark = siteCfg.preferNoWatermark,
                isDirectStream = SiteRegistry.isDirectMediaUrl(url),
                preferredCodec = siteCfg.effectiveCodec()
            )
        }

        initiateSaveFlow(tasksToQueue, null, isDuplicate = false)
    }

    private fun initiateSaveFlow(tasksToQueue: List<DownloadTask>, siteId: SiteId?, isDuplicate: Boolean) {
        val global = settings.value
        val siteCfg = siteId?.let {
            val mod = SiteRegistry.byId(it)
            global.settingsFor(it, mod.defaultQualityHeight, mod.defaultFormat)
        }
        val effectiveSaveMode = siteCfg?.saveModeOverride ?: global.defaultSaveMode

        if (effectiveSaveMode == SaveMode.AUTO_DEFAULT && !isDuplicate) {
            val folderUri = siteCfg?.customFolderUri ?: global.defaultFolderUri
            val folderLabel = siteCfg?.customFolderLabel ?: global.defaultFolderLabel
            val finalized = tasksToQueue.map {
                it.copy(targetFolderUri = folderUri, targetFolderLabel = folderLabel)
            }
            queueManager.enqueueBatch(finalized)
            emitToast(
                if (global.language == AppLanguage.AR)
                    "تمت إضافة ${finalized.size} مهمة إلى قائمة التحميل"
                else
                    "Added ${finalized.size} item(s) to download queue"
            )
        } else {
            val suggestedUri = siteCfg?.customFolderUri ?: global.lastUsedFolderUri ?: global.defaultFolderUri
            val suggestedLabel = siteCfg?.customFolderLabel ?: global.lastUsedFolderLabel.ifBlank { global.defaultFolderLabel }
            _pendingSaveRequest.value = PendingSaveRequest(
                tasksToEnqueue = tasksToQueue,
                preselectedFolderUri = suggestedUri,
                preselectedFolderLabel = suggestedLabel,
                siteIdForOptionalOverride = siteId,
                editableTitle = tasksToQueue.firstOrNull()?.title.orEmpty(),
                isDuplicateWarning = isDuplicate
            )
        }
    }

    fun updatePendingSaveFolder(uri: Uri) {
        storageManager.persistFolderPermission(uri)
        val label = storageManager.resolveDisplayLabel(uri)
        _pendingSaveRequest.update { req ->
            req?.copy(preselectedFolderUri = uri.toString(), preselectedFolderLabel = label)
        }
    }

    fun resetPendingSaveFolderToDefault() {
        _pendingSaveRequest.update { req ->
            req?.copy(preselectedFolderUri = null, preselectedFolderLabel = "Movies/MultiDL")
        }
    }

    fun confirmPendingSave(makeAutomatic: Boolean, customFileName: String? = null) {
        val req = synchronized(confirmLock) {
            val current = _pendingSaveRequest.value ?: return
            _pendingSaveRequest.value = null
            current
        }

        viewModelScope.launch {
            runCatching {
                container.preferences.rememberLastUsedFolder(req.preselectedFolderUri, req.preselectedFolderLabel)
                if (makeAutomatic) {
                    container.preferences.setDefaultSaveFolder(
                        uri = req.preselectedFolderUri,
                        label = req.preselectedFolderLabel,
                        setAutoMode = true
                    )
                }
            }
            val finalized = req.tasksToEnqueue.mapIndexed { idx, task ->
                val title = if (idx == 0 && !customFileName.isNullOrBlank()) customFileName else task.title
                task.copy(
                    title = title,
                    targetFolderUri = req.preselectedFolderUri,
                    targetFolderLabel = req.preselectedFolderLabel
                )
            }
            queueManager.enqueueBatch(finalized)
            emitToast(
                if (settings.value.language == AppLanguage.AR)
                    "بدأ التحميل إلى: ${req.preselectedFolderLabel}"
                else
                    "Downloading to: ${req.preselectedFolderLabel}"
            )
        }
    }

    fun dismissPendingSave() {
        _pendingSaveRequest.value = null
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { container.preferences.setLanguage(language) }
    }

    fun setGlobalSaveMode(mode: SaveMode) {
        viewModelScope.launch { container.preferences.updateSettings { it.copy(defaultSaveMode = mode) } }
    }

    fun setGlobalDefaultFolder(uri: Uri) {
        storageManager.persistFolderPermission(uri)
        val label = storageManager.resolveDisplayLabel(uri)
        viewModelScope.launch {
            container.preferences.setDefaultSaveFolder(uri.toString(), label, setAutoMode = false)
        }
    }

    fun resetGlobalDefaultFolder() {
        viewModelScope.launch {
            container.preferences.setDefaultSaveFolder(null, "Movies/MultiDL", setAutoMode = false)
        }
    }

    fun setMaxConcurrent(value: Int) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(maxConcurrentDownloads = value.coerceIn(1, 5)) }
        }
    }

    fun setAria2cEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(useAria2cAccelerator = enabled) }
        }
    }

    fun setAutoRetryCount(count: Int) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(autoRetryCount = count.coerceIn(0, 5)) }
        }
    }

    fun setClipboardDetect(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(autoDetectClipboard = enabled) }
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(wifiOnlyDownloads = enabled) }
        }
    }

    fun setUseBrowserCookies(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(useBrowserCookies = enabled) }
        }
    }

    fun updatePlayerSettings(transform: (PlayerSettings) -> PlayerSettings) {
        viewModelScope.launch {
            container.preferences.updateSettings { current ->
                current.copy(playerSettings = transform(current.playerSettings))
            }
        }
    }

    fun setEnableAudioLanguageSelection(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(enableAudioLanguageSelection = enabled) }
        }
    }

    fun updateSiteDefaultQuality(siteId: SiteId, height: Int) {
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) { it.copy(defaultQualityHeight = height) }
        }
    }

    fun updateSiteDefaultFormat(siteId: SiteId, format: OutputFormat) {
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) { it.copy(defaultFormat = format) }
        }
    }

    fun updateSiteNoWatermark(siteId: SiteId, enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) { it.copy(preferNoWatermark = enabled) }
        }
    }

    fun updateSiteCompactSize(siteId: SiteId, enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) {
                it.copy(
                    preferCompactSize = enabled,
                    codecPreference = if (enabled) CodecPreference.COMPACT_VP9 else CodecPreference.COMPATIBLE_H264
                )
            }
        }
    }

    fun updateSiteCodecPreference(siteId: SiteId, codec: CodecPreference) {
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) {
                it.copy(
                    codecPreference = codec,
                    preferCompactSize = (codec != CodecPreference.COMPATIBLE_H264)
                )
            }
        }
    }

    fun updateSiteFolder(siteId: SiteId, uri: Uri?) {
        val label = uri?.let {
            storageManager.persistFolderPermission(it)
            storageManager.resolveDisplayLabel(it)
        }
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) {
                it.copy(customFolderUri = uri?.toString(), customFolderLabel = label)
            }
        }
    }

    fun updateSiteSaveModeOverride(siteId: SiteId, mode: SaveMode?) {
        viewModelScope.launch {
            container.preferences.updateSiteSettings(siteId) { it.copy(saveModeOverride = mode) }
        }
    }

    fun saveBrowserTabs(tabs: List<BrowserTabState>, activeIndex: Int) {
        if (tabs.isEmpty()) return
        val safeIdx = activeIndex.coerceIn(0, tabs.lastIndex)
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs {
                it.copy(tabs = tabs.take(10), activeTabIndex = safeIdx)
            }
        }
    }

    fun setBrowserDesktopMode(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { it.copy(desktopMode = enabled) }
        }
    }

    fun setBrowserAdBlock(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { it.copy(adBlockEnabled = enabled) }
        }
    }

    fun setSettingsLayoutMode(mode: SettingsLayoutMode) {
        viewModelScope.launch { container.preferences.updateSettings { it.copy(settingsLayoutMode = mode) } }
    }

    fun setPrewarmEngineOnLaunch(enabled: Boolean) {
        viewModelScope.launch { container.preferences.updateSettings { it.copy(prewarmEngineOnLaunch = enabled) } }
    }

    fun setFastNativeExtractorsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.updateSettings { it.copy(fastNativeExtractorsEnabled = enabled) } }
    }

    fun setBrowserAutoHideBars(enabled: Boolean) {
        viewModelScope.launch { container.preferences.updateBrowserPrefs { it.copy(autoHideBarsOnScroll = enabled) } }
    }

    fun setBrowserSaveHistory(enabled: Boolean) {
        viewModelScope.launch { container.preferences.updateBrowserPrefs { it.copy(saveHistoryEnabled = enabled) } }
    }

    fun recordBrowserHistory(url: String, title: String) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http")) return
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { prefs ->
                if (!prefs.saveHistoryEnabled) prefs
                else {
                    val filtered = prefs.history.filterNot { it.url == cleanUrl }
                    val next = listOf(BrowserHistoryEntry(url = cleanUrl, title = title.ifBlank { cleanUrl })) + filtered
                    prefs.copy(history = next.take(150))
                }
            }
        }
    }

    fun deleteBrowserHistoryEntry(visitedAtMillis: Long) {
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { prefs ->
                prefs.copy(history = prefs.history.filterNot { it.visitedAtMillis == visitedAtMillis })
            }
        }
    }

    fun clearBrowserHistory() {
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { it.copy(history = emptyList()) }
            emitToast(if (settings.value.language == AppLanguage.AR) "تم مسح سجل المتصفح" else "Browsing history cleared")
        }
    }

    fun setBrowserSearchEngine(engine: BrowserSearchEngine) {
        viewModelScope.launch { container.preferences.updateBrowserPrefs { it.copy(searchEngine = engine) } }
    }

    fun setBrowserForceDark(enabled: Boolean) {
        viewModelScope.launch { container.preferences.updateBrowserPrefs { it.copy(forceDarkWebpages = enabled) } }
    }

    fun setBrowserTextZoom(percent: Int) {
        viewModelScope.launch { container.preferences.updateBrowserPrefs { it.copy(textZoomPercent = percent.coerceIn(80, 150)) } }
    }

    fun setBrowserHomepage(url: String) {
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { it.copy(homepageUrl = url.trim().ifBlank { "https://www.google.com" }) }
            emitToast(if (settings.value.language == AppLanguage.AR) "تم حفظ الصفحة الرئيسية" else "Homepage saved")
        }
    }

    fun setBrowserDataSaver(enabled: Boolean) {
        viewModelScope.launch { container.preferences.updateBrowserPrefs { it.copy(dataSaverBlockImages = enabled) } }
    }

    fun toggleAdBlockWhitelist(domain: String) {
        val clean = domain.trim().lowercase()
        if (clean.isBlank()) return
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { prefs ->
                val exists = prefs.adBlockWhitelist.contains(clean)
                val next = if (exists) prefs.adBlockWhitelist - clean else (listOf(clean) + prefs.adBlockWhitelist).distinct()
                prefs.copy(adBlockWhitelist = next.take(50))
            }
        }
    }

    fun resetEngineSection() {
        val def = GlobalSettings()
        viewModelScope.launch {
            container.preferences.updateSettings {
                it.copy(
                    maxConcurrentDownloads = def.maxConcurrentDownloads,
                    useAria2cAccelerator = def.useAria2cAccelerator,
                    autoRetryCount = def.autoRetryCount,
                    autoDetectClipboard = def.autoDetectClipboard,
                    wifiOnlyDownloads = def.wifiOnlyDownloads,
                    enableAudioLanguageSelection = def.enableAudioLanguageSelection,
                    prewarmEngineOnLaunch = def.prewarmEngineOnLaunch,
                    fastNativeExtractorsEnabled = def.fastNativeExtractorsEnabled
                )
            }
            emitToast(if (settings.value.language == AppLanguage.AR) "تمت إعادة ضبط إعدادات المحرك" else "Engine settings reset")
        }
    }

    fun resetPlayerSection() {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(playerSettings = PlayerSettings()) }
            emitToast(if (settings.value.language == AppLanguage.AR) "تمت إعادة ضبط إعدادات المشغّل" else "Player settings reset")
        }
    }

    fun resetBrowserSection() {
        val def = BrowserPreferences()
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { current ->
                def.copy(tabs = current.tabs, activeTabIndex = current.activeTabIndex, bookmarks = current.bookmarks)
            }
            emitToast(if (settings.value.language == AppLanguage.AR) "تمت إعادة ضبط إعدادات المتصفح" else "Browser settings reset")
        }
    }

    fun buildBackupJsonString(): String {
        val bundle = MultiDlBackupBundle(
            settings = settings.value,
            browserPrefs = browserPrefs.value
        )
        return backupJson.encodeToString(bundle)
    }

    fun importBackupJsonString(rawJson: String) {
        viewModelScope.launch {
            val res = runCatching {
                val bundle = backupJson.decodeFromString<MultiDlBackupBundle>(rawJson)
                container.preferences.updateSettings { bundle.settings }
                container.preferences.updateBrowserPrefs { bundle.browserPrefs }
            }
            if (res.isSuccess) {
                emitToast(if (settings.value.language == AppLanguage.AR) "تم استيراد النسخة الاحتياطية بنجاح ✅" else "Backup imported successfully ✅")
            } else {
                emitToast(if (settings.value.language == AppLanguage.AR) "فشل استيراد الملف (صيغة غير صالحة)" else "Invalid backup JSON file")
            }
        }
    }

    fun setBrowserPopupBlock(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { it.copy(popupBlockEnabled = enabled) }
        }
    }

    fun toggleBrowserBookmark(title: String, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        viewModelScope.launch {
            container.preferences.updateBrowserPrefs { prefs ->
                val exists = prefs.bookmarks.any { it.url == cleanUrl }
                val updated = if (exists) {
                    prefs.bookmarks.filterNot { it.url == cleanUrl }
                } else {
                    listOf(BrowserBookmark(title = title.ifBlank { cleanUrl }, url = cleanUrl)) + prefs.bookmarks
                }
                prefs.copy(bookmarks = updated.take(30))
            }
        }
    }

    fun clearBrowserCacheAndCookies() {
        BrowserCookieHelper.clearAllCookiesAndStorage()
        emitToast(
            if (settings.value.language == AppLanguage.AR) "تم مسح كاش وكوكيز المتصفح"
            else "Browser cache & cookies cleared"
        )
    }

    fun cleanTempFiles() {
        viewModelScope.launch {
            val freed = queueManager.cleanupTempFiles()
            emitToast(
                if (settings.value.language == AppLanguage.AR)
                    "تم تنظيف الملفات المؤقتة (${formatBytes(freed)})"
                else
                    "Cleaned temp files (${formatBytes(freed)})"
            )
        }
    }

    fun triggerManualEngineUpdate() {
        if (_isUpdatingEngine.value) return
        _isUpdatingEngine.value = true
        _engineUpdateStatus.value = null
        viewModelScope.launch {
            val result = container.engine.updateEngineManually()
            result.onSuccess { message ->
                val ver = container.engine.getCurrentVersion()
                container.preferences.updateSettings { it.copy(ytDlpVersion = ver) }
                _engineUpdateStatus.value = message
            }.onFailure { err ->
                _engineUpdateStatus.value = "Error: ${err.message?.take(140)}"
            }
            _isUpdatingEngine.value = false
        }
    }

    fun recordCapturedStream(url: String, refererUrl: String? = null) {
        val clean = url.trim()
        if (clean.isBlank()) return
        _capturedStreams.update { list ->
            if (list.any { it.url == clean }) list
            else {
                val lower = clean.substringBefore('?').lowercase()
                val ext = when {
                    lower.endsWith(".m3u8") -> "HLS/M3U8"
                    lower.endsWith(".mpd") -> "DASH/MPD"
                    lower.endsWith(".mp4") -> "MP4"
                    lower.endsWith(".webm") -> "WEBM"
                    lower.endsWith(".m4a") -> "M4A"
                    lower.endsWith(".mp3") -> "MP3"
                    clean.contains("videoplayback", true) -> "STREAM"
                    else -> "VIDEO"
                }
                val host = SiteRegistry.detectForUrl(clean).badgeText
                (listOf(CapturedStream(url = clean, label = "$host • $ext", refererUrl = refererUrl)) + list).take(30)
            }
        }
    }

    fun clearCapturedStreams() {
        _capturedStreams.value = emptyList()
    }

    fun emitToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
