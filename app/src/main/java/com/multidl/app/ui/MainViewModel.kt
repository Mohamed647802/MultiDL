package com.multidl.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.multidl.app.MultiDLApp
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.BrowserBookmark
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.BrowserTabState
import com.multidl.app.core.DownloadTask
import com.multidl.app.core.GlobalSettings
import com.multidl.app.core.MediaAnalysisResult
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SaveMode
import com.multidl.app.core.SearchResultItem
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import com.multidl.app.core.VideoFormatOption
import com.multidl.app.sites.SiteRegistry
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
    val siteIdForOptionalOverride: SiteId?
)

data class CapturedStream(
    val url: String,
    val label: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class WorkspaceState(
    val selectedSiteId: SiteId = SiteId.YOUTUBE,
    val urlInput: String = "",
    val isAnalyzing: Boolean = false,
    val isSearching: Boolean = false,
    val analysisError: String? = null,
    val analysisResult: MediaAnalysisResult? = null,
    val searchResults: List<SearchResultItem> = emptyList(),
    val audioOnlyTabSelected: Boolean = false,
    val selectedFormatOptionId: String? = null,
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

    private var lastClipboardSeen: String? = null

    fun selectSite(siteId: SiteId, prefillUrl: String? = null) {
        val module = SiteRegistry.byId(siteId)
        val siteCfg = settings.value.settingsFor(siteId, module.defaultQualityHeight, module.defaultFormat)
        _workspace.value = WorkspaceState(
            selectedSiteId = siteId,
            urlInput = prefillUrl ?: "",
            audioOnlyTabSelected = siteCfg.defaultFormat.isAudioOnly
        )
        if (!prefillUrl.isNullOrBlank()) {
            analyzeCurrentUrl()
        }
    }

    fun openUrlAutoDetected(rawUrl: String) {
        val extracted = SiteRegistry.extractUrlsFromText(rawUrl).firstOrNull() ?: rawUrl.trim()
        val module = SiteRegistry.detectForUrl(extracted)
        selectSite(module.id, prefillUrl = extracted)
    }

    fun updateUrlInput(value: String) {
        _workspace.update { it.copy(urlInput = value, analysisError = null) }
    }

    fun clearUrlInput() {
        _workspace.update {
            it.copy(
                urlInput = "",
                analysisResult = null,
                searchResults = emptyList(),
                analysisError = null,
                selectedFormatOptionId = null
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
        _workspace.update { it.copy(urlInput = item.url, analysisError = null) }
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

        // Extract clean URL even if user pasted share text like "Check out this video https://..."
        val extractedUrl = SiteRegistry.extractUrlsFromText(rawInput).firstOrNull()
        if (extractedUrl == null) {
            // If user typed keywords (not a URL) in Generic or YouTube, perform Smart Video Search!
            if (state.selectedSiteId == SiteId.GENERIC || state.selectedSiteId == SiteId.YOUTUBE) {
                runSmartSearch(rawInput)
                return
            }
            // Also check if user typed a bare domain like "vimeo.com/123"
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
        viewModelScope.launch {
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

        _workspace.update { it.copy(isAnalyzing = true, isSearching = false, analysisError = null, analysisResult = null) }

        viewModelScope.launch {
            val result = container.engine.analyzeUrl(rawUrl, module, siteCfg)
            result.onSuccess { analysis ->
                val useAudioTab = siteCfg.defaultFormat.isAudioOnly && analysis.audioOptions.isNotEmpty()
                val preferredOpt = pickPreferredOption(
                    if (useAudioTab) analysis.audioOptions else analysis.videoOptions,
                    siteCfg
                )
                _workspace.update {
                    it.copy(
                        isAnalyzing = false,
                        analysisResult = analysis,
                        audioOnlyTabSelected = useAudioTab,
                        selectedFormatOptionId = preferredOpt?.formatId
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

    fun requestStartDownloadFromAnalysis() {
        val state = _workspace.value
        val analysis = state.analysisResult ?: return
        val module = SiteRegistry.byId(analysis.siteId)
        val siteCfg = settings.value.settingsFor(module.id, module.defaultQualityHeight, module.defaultFormat)

        val optionsList = if (state.audioOnlyTabSelected) analysis.audioOptions else analysis.videoOptions
        val selectedOpt = optionsList.firstOrNull { it.formatId == state.selectedFormatOptionId }
            ?: optionsList.firstOrNull()
            ?: return

        val pendingTasks = if (analysis.isPlaylist && analysis.playlistEntries.isNotEmpty()) {
            analysis.playlistEntries.filter { it.selected }.map { entry ->
                DownloadTask(
                    id = UUID.randomUUID().toString(),
                    url = entry.url,
                    title = entry.title,
                    siteId = analysis.siteId,
                    thumbnailUrl = entry.thumbnailUrl ?: analysis.thumbnailUrl,
                    qualityLabel = selectedOpt.label,
                    formatSelector = selectedOpt.formatSelector,
                    outputFormat = selectedOpt.outputFormat,
                    preferNoWatermark = siteCfg.preferNoWatermark,
                    isDirectStream = false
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
                    formatSelector = selectedOpt.formatSelector,
                    outputFormat = selectedOpt.outputFormat,
                    preferNoWatermark = siteCfg.preferNoWatermark,
                    isDirectStream = analysis.isDirectStream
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

        initiateSaveFlow(pendingTasks, analysis.siteId)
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
                preferCompactSize = siteCfg.preferCompactSize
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
                isDirectStream = SiteRegistry.isDirectMediaUrl(url)
            )
        }

        initiateSaveFlow(tasksToQueue, null)
    }

    private fun initiateSaveFlow(tasksToQueue: List<DownloadTask>, siteId: SiteId?) {
        val global = settings.value
        val siteCfg = siteId?.let {
            val mod = SiteRegistry.byId(it)
            global.settingsFor(it, mod.defaultQualityHeight, mod.defaultFormat)
        }
        val effectiveSaveMode = siteCfg?.saveModeOverride ?: global.defaultSaveMode

        if (effectiveSaveMode == SaveMode.AUTO_DEFAULT) {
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
                siteIdForOptionalOverride = siteId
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
            req?.copy(preselectedFolderUri = null, preselectedFolderLabel = "Download/MultiDL")
        }
    }

    fun confirmPendingSave(makeAutomatic: Boolean) {
        val req = _pendingSaveRequest.value ?: return
        _pendingSaveRequest.value = null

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
            val finalized = req.tasksToEnqueue.map {
                it.copy(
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
            container.preferences.setDefaultSaveFolder(null, "Download/MultiDL", setAutoMode = false)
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
            container.preferences.updateSiteSettings(siteId) { it.copy(preferCompactSize = enabled) }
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

    // Persistent Smart Multi-Tab Browser Actions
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

    fun recordCapturedStream(url: String) {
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
                (listOf(CapturedStream(url = clean, label = "$host • $ext")) + list).take(30)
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
