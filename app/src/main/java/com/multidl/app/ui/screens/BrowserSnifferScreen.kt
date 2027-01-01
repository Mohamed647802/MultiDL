package com.multidl.app.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multidl.app.core.BrowserHistoryEntry
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.BrowserSearchEngine
import com.multidl.app.core.BrowserTabState
import com.multidl.app.ui.CapturedStream
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.theme.AppBg
import com.multidl.app.ui.theme.AppBorder
import com.multidl.app.ui.theme.AppDanger
import com.multidl.app.ui.theme.AppPrimary
import com.multidl.app.ui.theme.AppSecondary
import com.multidl.app.ui.theme.AppSurface
import com.multidl.app.ui.theme.AppSurfaceElevated
import com.multidl.app.ui.theme.AppTextPrimary
import com.multidl.app.ui.theme.AppTextSecondary
import com.multidl.app.ui.theme.AppWarning
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class BrowserBackController {
    var onBackRequested: (() -> Boolean)? = null
    fun handleBack(): Boolean = onBackRequested?.invoke() ?: false
}

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private val BLOCKED_AD_DOMAINS = listOf(
    "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.",
    "pagead2.googlesyndication.com", "adnxs.com", "adsrvr.org", "taboola.com", "outbrain.com",
    "popads.net", "popcash.net", "propellerads.com", "exoclick.com", "juicyads.com",
    "trafficjunky.com", "adsterra.com", "clickadu.com", "hilltopads.com", "monetag.com",
    "realsrv.com", "mgid.com", "revcontent.com", "criteo.com", "pubmatic.com", "rubiconproject.com"
)

@Composable
fun BrowserSnifferScreen(
    browserPrefs: BrowserPreferences,
    capturedStreams: List<CapturedStream>,
    strings: UiStrings,
    backController: BrowserBackController,
    onSaveTabs: (List<BrowserTabState>, Int) -> Unit,
    onSetDesktopMode: (Boolean) -> Unit,
    onSetAdBlock: (Boolean) -> Unit,
    onSetPopupBlock: (Boolean) -> Unit,
    onSetForceDarkWebpages: (Boolean) -> Unit,
    onSetDataSaverImages: (Boolean) -> Unit,
    onToggleAdBlockWhitelist: (String) -> Unit,
    onRecordHistory: (url: String, title: String) -> Unit,
    onDeleteHistoryEntry: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onClearCacheAndCookies: () -> Unit,
    onToggleBookmark: (title: String, url: String) -> Unit,
    onStreamDetected: (url: String, refererUrl: String?) -> Unit,
    onClearCaptured: () -> Unit,
    onSendToDownloader: (url: String, refererUrl: String?) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val ar = strings.isArabic

    val tabs = remember {
        mutableStateOf(
            browserPrefs.tabs.ifEmpty {
                listOf(BrowserTabState(id = "tab_default", url = browserPrefs.homepageUrl, title = "Home"))
            }
        )
    }
    var activeTabIndex by remember {
        mutableIntStateOf(browserPrefs.activeTabIndex.coerceIn(0, (tabs.value.size - 1).coerceAtLeast(0)))
    }
    val activeTab = tabs.value.getOrElse(activeTabIndex) { tabs.value.first() }
    val webViews = remember { mutableStateMapOf<String, WebView>() }

    var urlBarText by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var pageProgress by remember { mutableIntStateOf(100) }
    var barsVisible by remember { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabsDialog by remember { mutableStateOf(false) }
    var showLibraryDialog by remember { mutableStateOf(false) } // Bookmarks + History
    var libraryDialogTab by remember { mutableIntStateOf(0) } // 0=History, 1=Bookmarks
    var historySearch by remember { mutableStateOf("") }
    var showCapturedPanel by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }

    // Live refs for WebView clients
    val desktopModeRef = remember { mutableStateOf(browserPrefs.desktopMode) }
    val adBlockRef = remember { mutableStateOf(browserPrefs.adBlockEnabled) }
    val popupBlockRef = remember { mutableStateOf(browserPrefs.popupBlockEnabled) }
    val forceDarkRef = remember { mutableStateOf(browserPrefs.forceDarkWebpages) }
    val dataSaverRef = remember { mutableStateOf(browserPrefs.dataSaverBlockImages) }
    val textZoomRef = remember { mutableIntStateOf(browserPrefs.textZoomPercent) }
    val autoHideRef = remember { mutableStateOf(browserPrefs.autoHideBarsOnScroll) }
    val whitelistRef = remember { mutableStateOf(browserPrefs.adBlockWhitelist) }
    val saveHistoryRef = remember { mutableStateOf(browserPrefs.saveHistoryEnabled) }

    desktopModeRef.value = browserPrefs.desktopMode
    adBlockRef.value = browserPrefs.adBlockEnabled
    popupBlockRef.value = browserPrefs.popupBlockEnabled
    forceDarkRef.value = browserPrefs.forceDarkWebpages
    dataSaverRef.value = browserPrefs.dataSaverBlockImages
    textZoomRef.intValue = browserPrefs.textZoomPercent
    autoHideRef.value = browserPrefs.autoHideBarsOnScroll
    whitelistRef.value = browserPrefs.adBlockWhitelist
    saveHistoryRef.value = browserPrefs.saveHistoryEnabled

    val currentHost = remember(activeTab.url) { extractHostDomain(activeTab.url) }
    val isCurrentWhitelisted = currentHost.isNotBlank() && browserPrefs.adBlockWhitelist.contains(currentHost)
    val isBookmarked = browserPrefs.bookmarks.any { it.url == activeTab.url }

    fun persistTabsNow(list: List<BrowserTabState> = tabs.value, idx: Int = activeTabIndex) {
        val nonIncognito = list.filterNot { it.isIncognito }
        if (nonIncognito.isNotEmpty()) {
            onSaveTabs(nonIncognito, idx.coerceIn(0, nonIncognito.lastIndex))
        }
    }

    fun updateTabMeta(tabId: String, newUrl: String, newTitle: String?) {
        val updated = tabs.value.map { t ->
            if (t.id == tabId) t.copy(url = newUrl, title = newTitle?.ifBlank { null } ?: t.title) else t
        }
        tabs.value = updated
        if (activeTab.id == tabId) {
            urlBarText = newUrl
        }
        persistTabsNow(updated, activeTabIndex)
    }

    fun resolveInputToUrl(raw: String, engine: BrowserSearchEngine): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return browserPrefs.homepageUrl.ifBlank { "https://www.google.com" }
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
        if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
        val q = URLEncoder.encode(trimmed, "UTF-8")
        return engine.queryUrlPrefix + q
    }

    fun scanDomVideos(wv: WebView) {
        val js = """
            (function() {
              var out = [];
              document.querySelectorAll('video, video source, audio, audio source').forEach(function(el) {
                var s = el.currentSrc || el.src;
                if (s && s.indexOf('http') === 0) out.push(s);
              });
              return out.join('\n');
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { res ->
            if (!res.isNullOrBlank() && res != "null") {
                val cleaned = res.trim('"').replace("\\n", "\n").replace("\\/", "/")
                val pageRef = wv.url
                Regex("https?://[^\"\\\\\\s]+").findAll(cleaned).forEach { m ->
                    onStreamDetected(m.value, pageRef)
                }
            }
        }
    }

    fun applyWebViewLiveSettings(wv: WebView, isIncognito: Boolean) {
        applyDesktopMode(wv, desktopModeRef.value)
        wv.settings.textZoom = textZoomRef.intValue.coerceIn(75, 160)
        wv.settings.loadsImagesAutomatically = !dataSaverRef.value
        wv.settings.blockNetworkImage = dataSaverRef.value
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { wv.settings.isAlgorithmicDarkeningAllowed = forceDarkRef.value }
        }
        if (isIncognito) {
            wv.settings.saveFormData = false
            wv.settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        }
    }

    fun getOrCreateWebView(tab: BrowserTabState): WebView {
        return webViews.getOrPut(tab.id) {
            createProWebView(
                context = context,
                initialUrl = tab.url,
                isIncognito = tab.isIncognito,
                desktopModeProvider = { desktopModeRef.value },
                adBlockProvider = { adBlockRef.value },
                popupBlockProvider = { popupBlockRef.value },
                forceDarkProvider = { forceDarkRef.value },
                dataSaverProvider = { dataSaverRef.value },
                textZoomProvider = { textZoomRef.intValue },
                whitelistProvider = { whitelistRef.value },
                autoHideProvider = { autoHideRef.value },
                onScrollDirection = { scrollingDown ->
                    if (autoHideRef.value) {
                        barsVisible = !scrollingDown
                    }
                },
                onProgressChanged = { p ->
                    if (tabs.value.getOrNull(activeTabIndex)?.id == tab.id) {
                        pageProgress = p
                    }
                },
                onPageUpdated = { u, t, recordHist ->
                    updateTabMeta(tab.id, u, t)
                    if (recordHist && !tab.isIncognito && saveHistoryRef.value && u.startsWith("http")) {
                        onRecordHistory(u, t?.ifBlank { u } ?: u)
                    }
                },
                onStreamDetected = onStreamDetected,
                onDirectDownload = { dlUrl, refUrl -> onSendToDownloader(dlUrl, refUrl) },
                onDomScan = { wv -> scanDomVideos(wv) }
            )
        }
    }

    fun openNewTab(url: String = browserPrefs.homepageUrl.ifBlank { "https://www.google.com" }, incognito: Boolean = false) {
        val tab = BrowserTabState(
            id = "tab_${UUID.randomUUID().toString().take(8)}",
            url = url,
            title = if (incognito) (if (ar) "متخفي" else "Incognito") else (if (ar) "تبويب جديد" else "New Tab"),
            isIncognito = incognito
        )
        val updated = tabs.value + tab
        tabs.value = updated
        activeTabIndex = updated.lastIndex
        urlBarText = url
        barsVisible = true
        persistTabsNow(updated, activeTabIndex)
    }

    fun closeTab(index: Int) {
        val list = tabs.value
        if (list.size <= 1) {
            val home = browserPrefs.homepageUrl.ifBlank { "https://www.google.com" }
            val only = list.first()
            webViews[only.id]?.loadUrl(home)
            updateTabMeta(only.id, home, "Home")
            return
        }
        val removed = list[index]
        webViews.remove(removed.id)?.destroy()
        val updated = list.toMutableList().also { it.removeAt(index) }
        tabs.value = updated
        activeTabIndex = activeTabIndex.coerceIn(0, updated.lastIndex)
        urlBarText = updated[activeTabIndex].url
        persistTabsNow(updated, activeTabIndex)
    }

    // Re-apply live WebView settings when toggled in Settings or Menu
    LaunchedEffect(
        browserPrefs.desktopMode,
        browserPrefs.forceDarkWebpages,
        browserPrefs.textZoomPercent,
        browserPrefs.dataSaverBlockImages
    ) {
        webViews.forEach { (id, wv) ->
            val isIncog = tabs.value.firstOrNull { it.id == id }?.isIncognito == true
            applyWebViewLiveSettings(wv, isIncog)
            if (browserPrefs.forceDarkWebpages) {
                injectForceDarkCss(wv)
            } else {
                removeForceDarkCss(wv)
            }
        }
        if (!browserPrefs.autoHideBarsOnScroll) barsVisible = true
    }

    // Back handler: FindBar -> CapturedPanel -> WebView Back -> Close extra tab
    DisposableEffect(activeTab.id, showFindBar, showCapturedPanel) {
        backController.onBackRequested = {
            when {
                showFindBar -> {
                    showFindBar = false
                    findQuery = ""
                    webViews[activeTab.id]?.clearMatches()
                    true
                }
                showCapturedPanel -> {
                    showCapturedPanel = false
                    true
                }
                webViews[activeTab.id]?.canGoBack() == true -> {
                    webViews[activeTab.id]?.goBack()
                    true
                }
                else -> false
            }
        }
        onDispose { backController.onBackRequested = null }
    }

    val incognitoAccent = Color(0xFFA855F7)
    val topBarBg = if (activeTab.isIncognito) Color(0xFF1A102B) else AppSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        // 1. SLIM BRAVE/CHROME TOP BAR (Auto-hides smoothly on scroll down)
        AnimatedVisibility(
            visible = barsVisible || showFindBar,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Surface(color = topBarBg, border = BorderStroke(1.dp, AppBorder)) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .padding(horizontal = 8.dp)
                    ) {
                        // Compact Address / Search Pill
                        Surface(
                            color = AppSurfaceElevated,
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(
                                1.dp,
                                if (activeTab.isIncognito) incognitoAccent.copy(alpha = 0.7f) else AppBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp)
                            ) {
                                if (activeTab.isIncognito) {
                                    Icon(
                                        Icons.Rounded.VisibilityOff,
                                        contentDescription = "Incognito",
                                        tint = incognitoAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = AppTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                BasicTextField(
                                    value = urlBarText,
                                    onValueChange = { urlBarText = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = AppTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    cursorBrush = SolidColor(AppPrimary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            focusManager.clearFocus()
                                            val target = resolveInputToUrl(urlBarText, browserPrefs.searchEngine)
                                            getOrCreateWebView(activeTab).loadUrl(target)
                                        }
                                    ),
                                    decorationBox = { inner ->
                                        if (urlBarText.isEmpty()) {
                                            Text(
                                                strings.browserSearchHint,
                                                color = AppTextSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1
                                            )
                                        }
                                        inner()
                                    },
                                    modifier = Modifier.weight(1f)
                                )

                                IconButton(
                                    onClick = {
                                        val wv = webViews[activeTab.id]
                                        if (pageProgress in 1..99) wv?.stopLoading() else wv?.reload()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (pageProgress in 1..99) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                        contentDescription = "Reload",
                                        tint = AppTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // Compact Tab Count Chip [2]
                        Surface(
                            onClick = { showTabsDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            color = AppSurfaceElevated,
                            border = BorderStroke(1.5.dp, if (activeTab.isIncognito) incognitoAccent else AppPrimary),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${tabs.value.size}",
                                    color = if (activeTab.isIncognito) incognitoAccent else AppPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Overflow Menu (⋮) with all Pro Browser Tools
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = AppTextPrimary, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = AppSurface
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (ar) "تبويب متخفي جديد" else "New Incognito Tab", color = incognitoAccent, fontWeight = FontWeight.Bold) },
                                    leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null, tint = incognitoAccent) },
                                    onClick = {
                                        showOverflowMenu = false
                                        openNewTab(incognito = true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (ar) "السجل (History)" else "History", color = AppTextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.History, null, tint = AppSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        libraryDialogTab = 0
                                        showLibraryDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBookmarked) strings.removeBookmark else strings.addBookmark, color = AppTextPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            null,
                                            tint = AppWarning
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onToggleBookmark(activeTab.title, activeTab.url)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (ar) "البحث داخل الصفحة" else "Find in Page", color = AppTextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AppPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showFindBar = true
                                    }
                                )
                                HorizontalDivider(color = AppBorder)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${strings.desktopMode}: ${if (browserPrefs.desktopMode) "ON" else "OFF"}",
                                            color = AppTextPrimary
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.DesktopWindows, null, tint = if (browserPrefs.desktopMode) AppPrimary else AppTextSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val next = !browserPrefs.desktopMode
                                        onSetDesktopMode(next)
                                        webViews[activeTab.id]?.let {
                                            applyDesktopMode(it, next)
                                            it.reload()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${if (ar) "الوضع الداكن للمواقع" else "Force Dark Web"}: ${if (browserPrefs.forceDarkWebpages) "ON" else "OFF"}",
                                            color = AppTextPrimary
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.DarkMode, null, tint = if (browserPrefs.forceDarkWebpages) AppPrimary else AppTextSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onSetForceDarkWebpages(!browserPrefs.forceDarkWebpages)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${if (ar) "توفير البيانات (بدون صور)" else "Data Saver (No Images)"}: ${if (browserPrefs.dataSaverBlockImages) "ON" else "OFF"}",
                                            color = AppTextPrimary
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.DataSaverOn, null, tint = if (browserPrefs.dataSaverBlockImages) AppWarning else AppTextSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onSetDataSaverImages(!browserPrefs.dataSaverBlockImages)
                                        webViews[activeTab.id]?.reload()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${strings.adBlocker}: ${if (browserPrefs.adBlockEnabled) "ON" else "OFF"}",
                                            color = AppTextPrimary
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Shield, null, tint = if (browserPrefs.adBlockEnabled) AppPrimary else AppTextSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onSetAdBlock(!browserPrefs.adBlockEnabled)
                                    }
                                )
                                if (currentHost.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isCurrentWhitelisted) {
                                                    if (ar) "تفعيل منع الإعلانات على $currentHost" else "Re-enable AdBlock on $currentHost"
                                                } else {
                                                    if (ar) "استثناء $currentHost من منع الإعلانات" else "Whitelist $currentHost"
                                                },
                                                color = AppSecondary,
                                                fontSize = 12.sp
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Shield, null, tint = AppSecondary) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onToggleAdBlockWhitelist(currentHost)
                                            webViews[activeTab.id]?.reload()
                                        }
                                    )
                                }
                                HorizontalDivider(color = AppBorder)
                                DropdownMenuItem(
                                    text = { Text(strings.copyUrl, color = AppTextPrimary) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = AppTextSecondary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        clipboard.setText(AnnotatedString(activeTab.url))
                                        onToast(strings.copiedToast)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.clearCacheCookies, color = AppDanger) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, tint = AppDanger) },
                                    onClick = {
                                        showOverflowMenu = false
                                        webViews.values.forEach { it.clearCache(true) }
                                        onClearCacheAndCookies()
                                    }
                                )
                            }
                        }
                    }

                    // Slim Find-in-Page bar
                    if (showFindBar) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppSurfaceElevated)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            BasicTextField(
                                value = findQuery,
                                onValueChange = { q ->
                                    findQuery = q
                                    webViews[activeTab.id]?.findAllAsync(q)
                                },
                                singleLine = true,
                                textStyle = TextStyle(color = AppTextPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(AppPrimary),
                                decorationBox = { inner ->
                                    if (findQuery.isEmpty()) {
                                        Text(if (ar) "ابحث داخل الصفحة..." else "Find in page...", color = AppTextSecondary, fontSize = 12.sp)
                                    }
                                    inner()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )
                            IconButton(onClick = { webViews[activeTab.id]?.findNext(false) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowUp, null, tint = AppTextPrimary)
                            }
                            IconButton(onClick = { webViews[activeTab.id]?.findNext(true) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = AppTextPrimary)
                            }
                            IconButton(
                                onClick = {
                                    showFindBar = false
                                    findQuery = ""
                                    webViews[activeTab.id]?.clearMatches()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Close, null, tint = AppTextSecondary)
                            }
                        }
                    }

                    if (pageProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { pageProgress / 100f },
                            color = if (activeTab.isIncognito) incognitoAccent else AppPrimary,
                            trackColor = AppSurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    }
                }
            }
        }

        // 2. MAIN WEBVIEW AREA (Maximized proportional screen space!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            key(activeTab.id) {
                AndroidView(
                    factory = {
                        getOrCreateWebView(activeTab).apply {
                            (parent as? ViewGroup)?.removeView(this)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Expandable Captured Streams Panel (floating cleanly above the thin bar)
            if (showCapturedPanel) {
                Surface(
                    color = AppSurface.copy(alpha = 0.97f),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    border = BorderStroke(1.dp, AppBorder),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${strings.capturedStreams} (${capturedStreams.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = AppPrimary,
                                fontSize = 14.sp
                            )
                            Row {
                                if (capturedStreams.isNotEmpty()) {
                                    TextButton(onClick = onClearCaptured) {
                                        Text(strings.clear, fontSize = 11.sp, color = AppTextSecondary)
                                    }
                                }
                                IconButton(onClick = { showCapturedPanel = false }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Close, null, tint = AppTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (capturedStreams.isEmpty()) {
                            Text(
                                text = strings.noCapturedStreams,
                                color = AppTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(capturedStreams, key = { it.url }) { stream ->
                                    Surface(
                                        color = AppSurfaceElevated,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, AppBorder)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(stream.label, color = AppSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                Text(stream.url, color = AppTextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Button(
                                                onClick = {
                                                    showCapturedPanel = false
                                                    onSendToDownloader(stream.url, stream.refererUrl ?: activeTab.url)
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(strings.sendToDownloader, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. COMPACT THIN VIDEO CAPTURE BAR (Always accessible, slim 38dp!)
        Surface(
            color = AppSurfaceElevated,
            border = BorderStroke(1.dp, AppBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
            ) {
                Surface(
                    onClick = { showCapturedPanel = !showCapturedPanel },
                    shape = RoundedCornerShape(14.dp),
                    color = if (capturedStreams.isNotEmpty()) AppPrimary.copy(alpha = 0.22f) else AppSurface,
                    border = BorderStroke(1.dp, if (capturedStreams.isNotEmpty()) AppPrimary else AppBorder)
                ) {
                    Text(
                        text = "${if (ar) "ملتقط" else "Found"}: ${capturedStreams.size}",
                        color = if (capturedStreams.isNotEmpty()) AppPrimary else AppTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                TextButton(
                    onClick = {
                        webViews[activeTab.id]?.let { scanDomVideos(it) }
                        onToast(if (ar) "تم فحص الصفحة عن فيديوهات" else "Scanned page for videos")
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(strings.scanPageVideos, color = AppSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.weight(1f))

                Button(
                    onClick = { onSendToDownloader(activeTab.url, activeTab.url) },
                    colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.sendToDownloader, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // 4. SLIM BOTTOM NAVIGATION BAR (Auto-hides smoothly on scroll down)
        AnimatedVisibility(
            visible = barsVisible,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Surface(color = topBarBg, border = BorderStroke(1.dp, AppBorder)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    IconButton(onClick = { webViews[activeTab.id]?.goBack() }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = AppTextPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { webViews[activeTab.id]?.goForward() }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward", tint = AppTextPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = {
                            val home = browserPrefs.homepageUrl.ifBlank { "https://www.google.com" }
                            getOrCreateWebView(activeTab).loadUrl(home)
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = "Home", tint = AppTextPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = {
                            libraryDialogTab = 0
                            showLibraryDialog = true
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = "History & Bookmarks", tint = AppSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { openNewTab(incognito = false) }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = strings.newTab, tint = AppPrimary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }

    // Tabs Switcher Dialog (Normal + Incognito)
    if (showTabsDialog) {
        AlertDialog(
            onDismissRequest = { showTabsDialog = false },
            containerColor = AppSurface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (ar) "التبويبات (${tabs.value.size})" else "Tabs (${tabs.value.size})", color = AppTextPrimary, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            showTabsDialog = false
                            openNewTab(incognito = true)
                        }) {
                            Text(if (ar) "+ متخفي" else "+ Incognito", color = incognitoAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            showTabsDialog = false
                            openNewTab(incognito = false)
                        }) {
                            Text("+ ${if (ar) "جديد" else "New"}", color = AppPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    items(tabs.value.size) { idx ->
                        val tab = tabs.value[idx]
                        val isCurrent = idx == activeTabIndex
                        Surface(
                            onClick = {
                                activeTabIndex = idx
                                urlBarText = tab.url
                                showTabsDialog = false
                                persistTabsNow(tabs.value, idx)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrent) AppPrimary.copy(alpha = 0.18f) else AppSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                when {
                                    tab.isIncognito -> incognitoAccent
                                    isCurrent -> AppPrimary
                                    else -> AppBorder
                                }
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                if (tab.isIncognito) {
                                    Icon(Icons.Rounded.VisibilityOff, null, tint = incognitoAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tab.title, color = AppTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tab.url, color = AppTextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { closeTab(idx) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, null, tint = AppTextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTabsDialog = false }) {
                    Text(strings.close, color = AppTextSecondary)
                }
            }
        )
    }

    // History & Bookmarks Dialog
    if (showLibraryDialog) {
        val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.US) }
        val filteredHistory = remember(browserPrefs.history, historySearch) {
            val q = historySearch.trim()
            if (q.isBlank()) browserPrefs.history
            else browserPrefs.history.filter { it.title.contains(q, true) || it.url.contains(q, true) }
        }
        AlertDialog(
            onDismissRequest = { showLibraryDialog = false },
            containerColor = AppSurface,
            title = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { libraryDialogTab = 0 },
                        shape = RoundedCornerShape(10.dp),
                        color = if (libraryDialogTab == 0) AppPrimary.copy(alpha = 0.22f) else AppSurfaceElevated
                    ) {
                        Text(
                            text = if (ar) "السجل (${browserPrefs.history.size})" else "History (${browserPrefs.history.size})",
                            color = if (libraryDialogTab == 0) AppPrimary else AppTextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        onClick = { libraryDialogTab = 1 },
                        shape = RoundedCornerShape(10.dp),
                        color = if (libraryDialogTab == 1) AppPrimary.copy(alpha = 0.22f) else AppSurfaceElevated
                    ) {
                        Text(
                            text = "${strings.bookmarks} (${browserPrefs.bookmarks.size})",
                            color = if (libraryDialogTab == 1) AppPrimary else AppTextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 360.dp)) {
                    if (libraryDialogTab == 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = historySearch,
                                onValueChange = { historySearch = it },
                                placeholder = { Text(if (ar) "ابحث في السجل..." else "Search history...", fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AppPrimary, unfocusedBorderColor = AppBorder),
                                modifier = Modifier.weight(1f)
                            )
                            if (browserPrefs.history.isNotEmpty()) {
                                IconButton(onClick = onClearHistory) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear History", tint = AppDanger)
                                }
                            }
                        }
                        if (filteredHistory.isEmpty()) {
                            Text(if (ar) "السجل فارغ" else "No history yet", color = AppTextSecondary, fontSize = 12.sp)
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(filteredHistory, key = { "${it.visitedAtMillis}_${it.url}" }) { entry: BrowserHistoryEntry ->
                                    Surface(
                                        onClick = {
                                            showLibraryDialog = false
                                            getOrCreateWebView(activeTab).loadUrl(entry.url)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = AppSurfaceElevated,
                                        border = BorderStroke(1.dp, AppBorder)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.title, color = AppTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${dateFmt.format(Date(entry.visitedAtMillis))} • ${entry.url}", color = AppTextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = { onDeleteHistoryEntry(entry.visitedAtMillis) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.Delete, null, tint = AppTextSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (browserPrefs.bookmarks.isEmpty()) {
                            Text(if (ar) "لا توجد مفضلة" else "No bookmarks", color = AppTextSecondary, fontSize = 12.sp)
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(browserPrefs.bookmarks, key = { it.url }) { bm ->
                                    Surface(
                                        onClick = {
                                            showLibraryDialog = false
                                            getOrCreateWebView(activeTab).loadUrl(bm.url)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = AppSurfaceElevated,
                                        border = BorderStroke(1.dp, AppBorder)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(bm.title, color = AppTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(bm.url, color = AppTextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = { onToggleBookmark(bm.title, bm.url) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.Delete, null, tint = AppTextSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLibraryDialog = false }) {
                    Text(strings.close, color = AppTextSecondary)
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createProWebView(
    context: Context,
    initialUrl: String,
    isIncognito: Boolean,
    desktopModeProvider: () -> Boolean,
    adBlockProvider: () -> Boolean,
    popupBlockProvider: () -> Boolean,
    forceDarkProvider: () -> Boolean,
    dataSaverProvider: () -> Boolean,
    textZoomProvider: () -> Int,
    whitelistProvider: () -> List<String>,
    autoHideProvider: () -> Boolean,
    onScrollDirection: (scrollingDown: Boolean) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onPageUpdated: (url: String, title: String?, recordHistory: Boolean) -> Unit,
    onStreamDetected: (url: String, refererUrl: String?) -> Unit,
    onDirectDownload: (url: String, refererUrl: String?) -> Unit,
    onDomScan: (WebView) -> Unit
): WebView {
    return WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = !isIncognito
        settings.mediaPlaybackRequiresUserGesture = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.textZoom = textZoomProvider().coerceIn(75, 160)
        settings.loadsImagesAutomatically = !dataSaverProvider()
        settings.blockNetworkImage = dataSaverProvider()
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(true)
        if (isIncognito) {
            settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { settings.isAlgorithmicDarkeningAllowed = forceDarkProvider() }
        }
        applyDesktopMode(this, desktopModeProvider())

        // Smooth Auto-Hide Bars on Scroll
        setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            if (!autoHideProvider()) return@setOnScrollChangeListener
            val dy = scrollY - oldScrollY
            if (dy > 38 && scrollY > 120) {
                onScrollDirection(true)
            } else if (dy < -22 || scrollY < 60) {
                onScrollDirection(false)
            }
        }

        setDownloadListener { dlUrl, _, _, _, _ ->
            if (dlUrl.startsWith("http://") || dlUrl.startsWith("https://")) {
                post { onDirectDownload(dlUrl, this.url) }
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgressChanged(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                val u = view?.url
                if (!u.isNullOrBlank()) onPageUpdated(u, title, false)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                if (popupBlockProvider()) return false
                return false
            }
        }

        webViewClient = object : WebViewClient() {
            private fun isAdBlockActiveForPage(pageUrl: String?): Boolean {
                if (!adBlockProvider()) return false
                val host = extractHostDomain(pageUrl.orEmpty())
                if (host.isNotBlank() && whitelistProvider().contains(host)) return false
                return true
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val target = request?.url?.toString().orEmpty()
                if (target.isBlank()) return true
                if (!target.startsWith("http://") && !target.startsWith("https://")) return true
                if (isAdBlockActiveForPage(view?.url) && isBlockedAdUrl(target)) return true
                if (popupBlockProvider() && request?.isForMainFrame == true && isLikelyPopupRedirect(target)) return true
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    onPageUpdated(url, view?.title, true)
                }
                if (view != null) {
                    if (forceDarkProvider()) injectForceDarkCss(view)
                    onDomScan(view)
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (!url.isNullOrBlank()) {
                    onPageUpdated(url, view?.title, false)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                val pageRef = request?.requestHeaders?.get("Referer")
                if (isAdBlockActiveForPage(pageRef) && isBlockedAdUrl(reqUrl)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                if (isSniffablePublicMedia(reqUrl)) {
                    post { onStreamDetected(reqUrl, pageRef ?: view?.url) }
                }
                return super.shouldInterceptRequest(view, request)
            }
        }

        loadUrl(initialUrl)
    }
}

private fun applyDesktopMode(webView: WebView, enabled: Boolean) {
    webView.settings.userAgentString = if (enabled) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
    webView.settings.useWideViewPort = true
    webView.settings.loadWithOverviewMode = true
}

private fun injectForceDarkCss(webView: WebView) {
    val js = """
        (function(){
          if(document.getElementById('multidl-dark-style')) return;
          var s = document.createElement('style');
          s.id = 'multidl-dark-style';
          s.innerHTML = 'html { filter: invert(0.92) hue-rotate(180deg) !important; background: #111 !important; } img, video, picture, canvas, iframe { filter: invert(1) hue-rotate(180deg) !important; }';
          document.head && document.head.appendChild(s);
        })();
    """.trimIndent()
    webView.evaluateJavascript(js, null)
}

private fun removeForceDarkCss(webView: WebView) {
    webView.evaluateJavascript("var e=document.getElementById('multidl-dark-style'); if(e) e.remove();", null)
}

private fun extractHostDomain(rawUrl: String): String {
    return runCatching {
        URI(rawUrl).host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
    }.getOrDefault("")
}

private fun isBlockedAdUrl(url: String): Boolean {
    val lower = url.lowercase()
    return BLOCKED_AD_DOMAINS.any { lower.contains(it) }
}

private fun isLikelyPopupRedirect(targetUrl: String): Boolean {
    val lower = targetUrl.lowercase()
    return lower.contains("/popunder") || lower.contains("/popup") ||
        lower.contains("clickadu") || lower.contains("adsterra") ||
        lower.contains("hilltopads") || lower.contains("monetag") ||
        lower.contains("trafficjunky") || lower.contains("juicyads") || lower.contains("realsrv.com")
}

private fun isSniffablePublicMedia(rawUrl: String): Boolean {
    val lower = rawUrl.substringBefore('?').substringBefore('#').lowercase()
    return lower.endsWith(".m3u8") || lower.endsWith(".mpd") ||
        lower.endsWith(".mp4") || lower.endsWith(".webm") ||
        lower.endsWith(".mov") || lower.endsWith(".m4a") ||
        lower.endsWith(".mp3") || rawUrl.contains("videoplayback", ignoreCase = true)
}
