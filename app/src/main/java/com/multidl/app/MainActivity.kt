package com.multidl.app

import android.util.Rational

import android.content.res.Configuration

import android.app.PictureInPictureParams

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.DownloadStatus
import com.multidl.app.core.SiteId
import com.multidl.app.sites.SiteRegistry
import com.multidl.app.ui.MainViewModel
import com.multidl.app.ui.components.SaveLocationDialog
import com.multidl.app.ui.components.stringsFor
import com.multidl.app.ui.screens.BrowserBackController
import com.multidl.app.ui.screens.BrowserSnifferScreen
import com.multidl.app.ui.screens.DownloadsScreen
import com.multidl.app.ui.screens.VideoPlayerScreen
import com.multidl.app.ui.screens.HomeScreen
import com.multidl.app.ui.screens.SettingsScreen
import com.multidl.app.ui.screens.SiteWorkspaceScreen
import com.multidl.app.ui.theme.AppBg
import com.multidl.app.ui.theme.AppPrimary
import com.multidl.app.ui.theme.AppSurface
import com.multidl.app.ui.theme.AppTextPrimary
import com.multidl.app.ui.theme.AppTextSecondary
import com.multidl.app.ui.theme.MultiDLTheme

private enum class AppTab {
    SITES, WORKSPACE, BROWSER, DOWNLOADS, SETTINGS
}

private enum class FolderPickTarget {
    PENDING_SAVE, GLOBAL_DEFAULT, SITE_CUSTOM
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional notification permission */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val sharedUrl = handleIncomingShareIntent(intent)

        setContent {
            MultiDLTheme {
                MultiDLRoot(
                    viewModel = viewModel,
                    initialSharedUrl = sharedUrl
                )
            }
        }
    }

    val isInPipModeState = mutableStateOf(false)
    @Volatile var isPlayerActivelyPlaying: Boolean = false
    @Volatile var lastVideoAspectWidth: Int = 16
    @Volatile var lastVideoAspectHeight: Int = 9

    fun enterVideoPipMode(aspectWidth: Int = lastVideoAspectWidth, aspectHeight: Int = lastVideoAspectHeight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val safeW = aspectWidth.coerceAtLeast(1)
                val safeH = aspectHeight.coerceAtLeast(1)
                val ratio = safeW.toFloat() / safeH.toFloat()
                val rational = when {
                    ratio > 2.35f -> Rational(235, 100)
                    ratio < 0.43f -> Rational(100, 235)
                    else -> Rational(safeW, safeH)
                }
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(rational)
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val cfg = viewModel.settings.value.playerSettings
        val playingId = viewModel.playingTaskId.value
        val activeTask = playingId?.let { id -> viewModel.tasks.value.firstOrNull { it.id == id } }
        if (isPlayerActivelyPlaying && activeTask != null && !activeTask.outputFormat.isAudioOnly && cfg.pipEnabled && cfg.autoPipOnLeave) {
            enterVideoPipMode(lastVideoAspectWidth, lastVideoAspectHeight)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)?.let { url ->
            viewModel.openUrlAutoDetected(url, fromExternalShare = true)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = cb?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            viewModel.onClipboardTextChecked(clipText)
        }
    }

    private fun handleIncomingShareIntent(intent: Intent?): String? {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            return SiteRegistry.extractUrlsFromText(sharedText).firstOrNull()
        }
        return null
    }
}

@Composable
private fun MultiDLRoot(
    viewModel: MainViewModel,
    initialSharedUrl: String?
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val browserPrefs by viewModel.browserPrefs.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val workspace by viewModel.workspace.collectAsState()
    val clipboardUrl by viewModel.clipboardBannerUrl.collectAsState()
    val pendingSave by viewModel.pendingSaveRequest.collectAsState()
    val toastMsg by viewModel.toastMessage.collectAsState()
    val isUpdatingEngine by viewModel.isUpdatingEngine.collectAsState()
    val engineUpdateStatus by viewModel.engineUpdateStatus.collectAsState()
    val capturedStreams by viewModel.capturedStreams.collectAsState()

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildBackupJsonString().toByteArray(Charsets.UTF_8))
                }
                viewModel.emitToast(if (viewModel.settings.value.language == com.multidl.app.core.AppLanguage.AR) "تم حفظ النسخة الاحتياطية بنجاح ✅" else "Backup saved successfully ✅")
            }.onFailure {
                viewModel.emitToast(if (viewModel.settings.value.language == com.multidl.app.core.AppLanguage.AR) "تعذر حفظ الملف" else "Failed to save backup")
            }
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                viewModel.importBackupJsonString(text)
            }.onFailure {
                viewModel.emitToast(if (viewModel.settings.value.language == com.multidl.app.core.AppLanguage.AR) "تعذر قراءة الملف" else "Failed to read backup")
            }
        }
    }
    val externalOpenCounter by viewModel.externalOpenCounter.collectAsState()
    val playingTaskId by viewModel.playingTaskId.collectAsState()

    val strings = remember(settings.language) { stringsFor(settings.language) }
    val layoutDir = if (settings.language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr

    // Hierarchical 1-step Back Navigation (any tab -> SITES home in 1 step -> double-back exit)
    var currentTab by remember {
        mutableStateOf(if (!initialSharedUrl.isNullOrBlank()) AppTab.WORKSPACE else AppTab.SITES)
    }
    var browserEverOpened by remember { mutableStateOf(false) }
    val browserBackController = remember { BrowserBackController() }
    var lastBackPressedAt by remember { mutableLongStateOf(0L) }

    fun navigateTo(target: AppTab) {
        if (target == AppTab.BROWSER) browserEverOpened = true
        currentTab = target
    }

    fun stepBack() {
        when {
            playingTaskId != null -> viewModel.closeBuiltInPlayer()
            pendingSave != null -> viewModel.dismissPendingSave()
            workspace.showSiteSettingsSheet -> viewModel.setShowSiteSettings(false)
            currentTab == AppTab.BROWSER && browserBackController.handleBack() -> Unit
            currentTab == AppTab.WORKSPACE && viewModel.clearAnalysisResult() -> Unit
            currentTab != AppTab.SITES -> currentTab = AppTab.SITES
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressedAt < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressedAt = now
                    viewModel.emitToast(strings.pressBackAgainToExit)
                }
            }
        }
    }

    LaunchedEffect(externalOpenCounter) {
        if (externalOpenCounter > 0L) {
            navigateTo(AppTab.WORKSPACE)
        }
    }

    // Intercept Android hardware / gesture back button for step-by-step navigation
    BackHandler(enabled = true) {
        stepBack()
    }

    var folderPickTarget by remember { mutableStateOf(FolderPickTarget.GLOBAL_DEFAULT) }
    var siteIdForFolderPick by remember { mutableStateOf<SiteId?>(null) }

    LaunchedEffect(initialSharedUrl) {
        if (!initialSharedUrl.isNullOrBlank()) {
            viewModel.openUrlAutoDetected(initialSharedUrl)
            navigateTo(AppTab.WORKSPACE)
        }
    }

    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            when (folderPickTarget) {
                FolderPickTarget.PENDING_SAVE -> viewModel.updatePendingSaveFolder(uri)
                FolderPickTarget.GLOBAL_DEFAULT -> viewModel.setGlobalDefaultFolder(uri)
                FolderPickTarget.SITE_CUSTOM -> siteIdForFolderPick?.let { viewModel.updateSiteFolder(it, uri) }
            }
        }
    }

    val txtBatchPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            viewModel.importBatchFromText(content)
            navigateTo(AppTab.DOWNLOADS)
        }
    }

    val activeDownloadCount = remember(tasks) {
        tasks.count {
            it.status == DownloadStatus.CONNECTING ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING ||
                it.status == DownloadStatus.QUEUED
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Scaffold(
            containerColor = AppBg,
            bottomBar = {
                NavigationBar(containerColor = AppSurface) {
                    val itemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AppPrimary,
                        selectedTextColor = AppPrimary,
                        unselectedIconColor = AppTextSecondary,
                        unselectedTextColor = AppTextSecondary,
                        indicatorColor = AppPrimary.copy(alpha = 0.16f)
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.SITES || currentTab == AppTab.WORKSPACE,
                        onClick = { navigateTo(AppTab.SITES) },
                        icon = { Icon(Icons.Rounded.Apps, contentDescription = strings.navSites) },
                        label = { Text(strings.navSites) },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.BROWSER,
                        onClick = { navigateTo(AppTab.BROWSER) },
                        icon = { Icon(Icons.Rounded.Public, contentDescription = strings.navBrowser) },
                        label = { Text(strings.navBrowser) },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.DOWNLOADS,
                        onClick = { navigateTo(AppTab.DOWNLOADS) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (activeDownloadCount > 0) {
                                        Badge(containerColor = AppPrimary, contentColor = AppTextPrimary) {
                                            Text("$activeDownloadCount")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = strings.navDownloads)
                            }
                        },
                        label = { Text(strings.navDownloads) },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = currentTab == AppTab.SETTINGS,
                        onClick = { navigateTo(AppTab.SETTINGS) },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = strings.navSettings) },
                        label = { Text(strings.navSettings) },
                        colors = itemColors
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    AppTab.SITES -> HomeScreen(
                        settings = settings,
                        strings = strings,
                        clipboardUrl = clipboardUrl,
                        onOpenClipboardUrl = { url ->
                            viewModel.dismissClipboardBanner()
                            viewModel.openUrlAutoDetected(url)
                            navigateTo(AppTab.WORKSPACE)
                        },
                        onDismissClipboard = { viewModel.dismissClipboardBanner() },
                        onSelectSite = { siteId ->
                            viewModel.selectSite(siteId)
                            navigateTo(AppTab.WORKSPACE)
                        },
                        onImportBatchTxt = { txtBatchPicker.launch(arrayOf("text/plain")) },
                        onOpenBrowserSniffer = { navigateTo(AppTab.BROWSER) }
                    )

                    AppTab.WORKSPACE -> SiteWorkspaceScreen(
                        state = workspace,
                        settings = settings,
                        strings = strings,
                        onBack = { stepBack() },
                        onUrlChanged = viewModel::updateUrlInput,
                        onClearUrl = viewModel::clearUrlInput,
                        onAnalyze = viewModel::analyzeCurrentUrl,
                        onCancelAnalysis = viewModel::cancelAnalysis,
                        onSelectSearchResult = viewModel::selectSearchResult,
                        onImportBatchTxt = { txtBatchPicker.launch(arrayOf("text/plain")) },
                        onOpenBrowserSniffer = { navigateTo(AppTab.BROWSER) },
                        onSelectAudioTab = viewModel::setAudioOnlyTab,
                        onSelectFormat = viewModel::selectFormatOption,
                        onSelectAudioTrack = viewModel::selectAudioTrack,
                        onSetDownloadSubtitles = viewModel::setDownloadSubtitles,
                        onSetTrimEnabled = viewModel::setTrimEnabled,
                        onSetTrimStart = viewModel::setTrimStart,
                        onSetTrimEnd = viewModel::setTrimEnd,
                        onTogglePlaylistEntry = viewModel::togglePlaylistEntry,
                        onSelectAllPlaylist = viewModel::setAllPlaylistEntries,
                        onStartDownload = viewModel::requestStartDownloadFromAnalysis,
                        onOpenSiteSettings = { viewModel.setShowSiteSettings(true) },
                        onDismissSiteSettings = { viewModel.setShowSiteSettings(false) },
                        onUpdateSiteQuality = viewModel::updateSiteDefaultQuality,
                        onUpdateSiteFormat = viewModel::updateSiteDefaultFormat,
                        onUpdateSiteNoWatermark = viewModel::updateSiteNoWatermark,
                        onUpdateSiteCompactSize = viewModel::updateSiteCompactSize,
                        onUpdateSiteCodec = viewModel::updateSiteCodecPreference,
                        onPickSiteFolder = { siteId ->
                            folderPickTarget = FolderPickTarget.SITE_CUSTOM
                            siteIdForFolderPick = siteId
                            folderPicker.launch(null)
                        },
                        onResetSiteFolder = { siteId -> viewModel.updateSiteFolder(siteId, null) },
                        onUpdateSiteSaveMode = viewModel::updateSiteSaveModeOverride
                    )

                    AppTab.BROWSER -> Unit // Rendered persistently below so WebViews stay alive across tab switches!

                    AppTab.DOWNLOADS -> DownloadsScreen(
                        tasks = tasks,
                        strings = strings,
                        onPause = viewModel.queueManager::pauseTask,
                        onResume = viewModel.queueManager::resumeTask,
                        onRetry = viewModel.queueManager::retryTask,
                        onCancel = viewModel.queueManager::cancelTask,
                        onRemove = viewModel.queueManager::removeTask,
                        onRename = { id, newName -> viewModel.queueManager.renameTaskFile(id, newName) },
                        onPlayInApp = { task -> viewModel.openInBuiltInPlayer(task.id) },
                        onOpen = { task -> viewModel.storageManager.openFile(task.outputFileUri, task.outputFormat) },
                        onShare = { task -> viewModel.storageManager.shareFile(task.outputFileUri, task.outputFormat) },
                        onClearFinished = viewModel.queueManager::clearFinished,
                        onToast = viewModel::emitToast
                    )

                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        browserPrefs = browserPrefs,
                        strings = strings,
                        isUpdatingEngine = isUpdatingEngine,
                        engineUpdateStatus = engineUpdateStatus,
                        onSetLanguage = viewModel::setLanguage,
                        onSetSettingsLayoutMode = viewModel::setSettingsLayoutMode,
                        onSetSaveMode = viewModel::setGlobalSaveMode,
                        onPickDefaultFolder = {
                            folderPickTarget = FolderPickTarget.GLOBAL_DEFAULT
                            folderPicker.launch(null)
                        },
                        onResetDefaultFolder = viewModel::resetGlobalDefaultFolder,
                        onManualUpdateEngine = viewModel::triggerManualEngineUpdate,
                        onSetMaxConcurrent = viewModel::setMaxConcurrent,
                        onSetAria2c = viewModel::setAria2cEnabled,
                        onSetAutoRetry = viewModel::setAutoRetryCount,
                        onSetClipboardDetect = viewModel::setClipboardDetect,
                        onSetWifiOnly = viewModel::setWifiOnly,
                        onSetUseBrowserCookies = viewModel::setUseBrowserCookies,
                        onSetEnableAudioLang = viewModel::setEnableAudioLanguageSelection,
                        onSetPrewarmEngine = viewModel::setPrewarmEngineOnLaunch,
                        onSetFastNativeExtractors = viewModel::setFastNativeExtractorsEnabled,
                        onSetBrowserAdBlock = viewModel::setBrowserAdBlock,
                        onSetBrowserPopupBlock = viewModel::setBrowserPopupBlock,
                        onSetBrowserAutoHideBars = viewModel::setBrowserAutoHideBars,
                        onSetBrowserSaveHistory = viewModel::setBrowserSaveHistory,
                        onClearBrowserHistory = viewModel::clearBrowserHistory,
                        onSetBrowserSearchEngine = viewModel::setBrowserSearchEngine,
                        onSetBrowserForceDark = viewModel::setBrowserForceDark,
                        onSetBrowserTextZoom = viewModel::setBrowserTextZoom,
                        onSetBrowserHomepage = viewModel::setBrowserHomepage,
                        onSetBrowserDataSaver = viewModel::setBrowserDataSaver,
                        onToggleAdBlockWhitelist = viewModel::toggleAdBlockWhitelist,
                        onClearBrowserData = viewModel::clearBrowserCacheAndCookies,
                        onCleanTempFiles = viewModel::cleanTempFiles,
                        onUpdatePlayerSettings = viewModel::updatePlayerSettings,
                        onResetEngineSection = viewModel::resetEngineSection,
                        onResetPlayerSection = viewModel::resetPlayerSection,
                        onResetBrowserSection = viewModel::resetBrowserSection,
                        onExportBackupJson = { backupExportLauncher.launch("MultiDL_Backup_v1.0.13.json") },
                        onImportBackupJson = { backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onUpdateSiteQuality = viewModel::updateSiteDefaultQuality,
                        onUpdateSiteFormat = viewModel::updateSiteDefaultFormat,
                        onUpdateSiteNoWatermark = viewModel::updateSiteNoWatermark,
                        onUpdateSiteCompactSize = viewModel::updateSiteCompactSize,
                        onUpdateSiteCodec = viewModel::updateSiteCodecPreference,
                        onPickSiteFolder = { siteId ->
                            folderPickTarget = FolderPickTarget.SITE_CUSTOM
                            siteIdForFolderPick = siteId
                            folderPicker.launch(null)
                        },
                        onResetSiteFolder = { siteId -> viewModel.updateSiteFolder(siteId, null) },
                        onUpdateSiteSaveMode = viewModel::updateSiteSaveModeOverride
                    )
                }

                // Keep BrowserSnifferScreen alive once opened so WebView tabs never reload when switching tabs
                if (browserEverOpened) {
                    Box(
                        modifier = if (currentTab == AppTab.BROWSER) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier.size(0.dp)
                        }
                    ) {
                        BrowserSnifferScreen(
                            browserPrefs = browserPrefs,
                            capturedStreams = capturedStreams,
                            strings = strings,
                            backController = browserBackController,
                            onSaveTabs = viewModel::saveBrowserTabs,
                            onSetDesktopMode = viewModel::setBrowserDesktopMode,
                            onSetAdBlock = viewModel::setBrowserAdBlock,
                            onSetPopupBlock = viewModel::setBrowserPopupBlock,
                            onSetForceDarkWebpages = viewModel::setBrowserForceDark,
                            onSetDataSaverImages = viewModel::setBrowserDataSaver,
                            onToggleAdBlockWhitelist = viewModel::toggleAdBlockWhitelist,
                            onRecordHistory = viewModel::recordBrowserHistory,
                            onDeleteHistoryEntry = viewModel::deleteBrowserHistoryEntry,
                            onClearHistory = viewModel::clearBrowserHistory,
                            onClearCacheAndCookies = viewModel::clearBrowserCacheAndCookies,
                            onToggleBookmark = viewModel::toggleBrowserBookmark,
                            onStreamDetected = viewModel::recordCapturedStream,
                            onClearCaptured = viewModel::clearCapturedStreams,
                            onSendToDownloader = { url, refUrl ->
                                viewModel.openUrlAutoDetected(url, refererUrl = refUrl)
                                navigateTo(AppTab.WORKSPACE)
                            },
                            onToast = viewModel::emitToast
                        )
                    }
                }
            }
        }

        // Save Location Prompt before download starts (defaults to ASK_EVERY_TIME)
        pendingSave?.let { req ->
            SaveLocationDialog(
                request = req,
                strings = strings,
                onPickFolder = {
                    folderPickTarget = FolderPickTarget.PENDING_SAVE
                    folderPicker.launch(null)
                },
                onResetDefault = viewModel::resetPendingSaveFolderToDefault,
                onConfirm = { makeAuto, customFileName ->
                    viewModel.confirmPendingSave(makeAuto, customFileName)
                    navigateTo(AppTab.DOWNLOADS)
                },
                onDismiss = viewModel::dismissPendingSave
            )
        }

        // Fullscreen Built-in Media3 Video & Audio Player Overlay
        val activePlayTask = remember(playingTaskId, tasks) {
            playingTaskId?.let { id -> tasks.firstOrNull { it.id == id } }
        }
        if (activePlayTask != null) {
            val playableQueue = remember(tasks) {
                tasks.filter { it.status == DownloadStatus.COMPLETED && !it.outputFileUri.isNullOrBlank() }
            }
            VideoPlayerScreen(
                initialTask = activePlayTask,
                playlist = playableQueue.ifEmpty { listOf(activePlayTask) },
                playerSettings = settings.playerSettings,
                strings = strings,
                onClose = { viewModel.closeBuiltInPlayer() },
                onOpenExternal = { task -> viewModel.storageManager.openFile(task.outputFileUri, task.outputFormat) },
                onShare = { task -> viewModel.storageManager.shareFile(task.outputFileUri, task.outputFormat) }
            )
        }
    }
}
