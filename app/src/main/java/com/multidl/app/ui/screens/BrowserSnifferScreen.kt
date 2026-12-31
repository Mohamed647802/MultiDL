package com.multidl.app.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.BrowserTabState
import com.multidl.app.ui.CapturedStream
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.theme.AppBg
import com.multidl.app.ui.theme.AppBorder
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
import java.util.UUID

class BrowserBackController {
    var onBackRequested: (() -> Boolean)? = null
    fun handleBack(): Boolean = onBackRequested?.invoke() == true
}

private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private const val JS_VIDEO_SCANNER = """
(function() {
  try {
    var urls = [];
    document.querySelectorAll('video, video source, source').forEach(function(el) {
      var s = el.currentSrc || el.src || el.getAttribute('src');
      if (s && s.indexOf('http') === 0) urls.push(s);
    });
    return JSON.stringify(urls);
  } catch (e) { return '[]'; }
})();
"""

@SuppressLint("SetJavaScriptEnabled")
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
    onClearCacheAndCookies: () -> Unit,
    onToggleBookmark: (title: String, url: String) -> Unit,
    onStreamDetected: (url: String, refererUrl: String?) -> Unit,
    onClearCaptured: () -> Unit,
    onSendToDownloader: (url: String, refererUrl: String?) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val tabs = remember {
        mutableStateListOf<BrowserTabState>().apply {
            val initial = browserPrefs.tabs.ifEmpty {
                listOf(BrowserTabState(id = "tab_default", url = "https://www.google.com", title = "Google"))
            }
            addAll(initial)
        }
    }
    var activeTabIndex by remember {
        mutableIntStateOf(browserPrefs.activeTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)))
    }
    var syncedFromPrefs by remember { mutableStateOf(false) }

    // Restore persisted tabs when DataStore emits real saved state on cold start
    LaunchedEffect(browserPrefs.tabs) {
        if (!syncedFromPrefs && browserPrefs.tabs.isNotEmpty()) {
            val currentDefault = tabs.size == 1 && tabs[0].id == "tab_default" && tabs[0].url == "https://www.google.com"
            if (currentDefault && browserPrefs.tabs != tabs.toList()) {
                tabs.clear()
                tabs.addAll(browserPrefs.tabs)
                activeTabIndex = browserPrefs.activeTabIndex.coerceIn(0, tabs.lastIndex)
            }
            syncedFromPrefs = true
        }
    }

    val activeTab = tabs.getOrElse(activeTabIndex) {
        BrowserTabState(id = "tab_default", url = "https://www.google.com", title = "Google")
    }

    var addressInput by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var showStreamsPanel by remember { mutableStateOf(false) }
    var showBookmarksPanel by remember { mutableStateOf(false) }

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val desktopModeRef = remember { mutableStateOf(browserPrefs.desktopMode) }
    val adBlockRef = remember { mutableStateOf(browserPrefs.adBlockEnabled) }
    val popupBlockRef = remember { mutableStateOf(browserPrefs.popupBlockEnabled) }
    desktopModeRef.value = browserPrefs.desktopMode
    adBlockRef.value = browserPrefs.adBlockEnabled
    popupBlockRef.value = browserPrefs.popupBlockEnabled

    fun persistNow() {
        onSaveTabs(tabs.toList(), activeTabIndex)
    }

    fun scanDomVideos(wv: WebView?) {
        wv?.evaluateJavascript(JS_VIDEO_SCANNER) { raw ->
            if (!raw.isNullOrBlank() && raw != "null") {
                val cleaned = raw.trim('"').replace("\\\"", "\"").replace("\\/", "/")
                val pageRef = wv.url
                Regex("https?://[^\"\\]\\s]+").findAll(cleaned).forEach { m ->
                    onStreamDetected(m.value, pageRef)
                }
            }
        }
    }

    fun createWebViewForTab(tab: BrowserTabState): WebView {
        return createConfiguredWebView(
            context = context,
            initialUrl = tab.url,
            desktopModeProvider = { desktopModeRef.value },
            adBlockProvider = { adBlockRef.value },
            popupBlockProvider = { popupBlockRef.value },
            onProgressChanged = { p ->
                if (tabs.getOrNull(activeTabIndex)?.id == tab.id) {
                    loadProgress = p
                }
            },
            onPageUpdated = { newUrl, newTitle ->
                val idx = tabs.indexOfFirst { it.id == tab.id }
                if (idx >= 0) {
                    val existing = tabs[idx]
                    val resolvedTitle = newTitle?.takeIf { it.isNotBlank() }
                        ?: extractHostShort(newUrl)
                        ?: existing.title
                    val updated = existing.copy(url = newUrl, title = resolvedTitle)
                    if (updated != existing) {
                        tabs[idx] = updated
                        persistNow()
                    }
                    if (idx == activeTabIndex) {
                        addressInput = newUrl
                    }
                }
            },
            onStreamDetected = onStreamDetected,
            onDirectDownload = { dlUrl, refUrl -> onSendToDownloader(dlUrl, refUrl) },
            onDomScan = { wv -> scanDomVideos(wv) }
        )
    }

    val activeWebView = remember(activeTab.id) {
        webViews.getOrPut(activeTab.id) { createWebViewForTab(activeTab) }
    }

    // Apply Desktop Mode changes live to active WebView
    LaunchedEffect(browserPrefs.desktopMode, activeTab.id) {
        applyDesktopMode(activeWebView, browserPrefs.desktopMode)
    }

    // Register step-by-step Back button handler for MainActivity
    DisposableEffect(activeTab.id, showStreamsPanel, showBookmarksPanel) {
        backController.onBackRequested = {
            when {
                showStreamsPanel -> {
                    showStreamsPanel = false
                    true
                }
                showBookmarksPanel -> {
                    showBookmarksPanel = false
                    true
                }
                activeWebView.canGoBack() -> {
                    activeWebView.goBack()
                    true
                }
                else -> false
            }
        }
        onDispose {
            backController.onBackRequested = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            webViews.clear()
        }
    }

    fun navigateActiveTab(rawInput: String) {
        val target = resolveAddressOrSearch(rawInput)
        addressInput = target
        val idx = activeTabIndex.coerceIn(0, tabs.lastIndex)
        tabs[idx] = tabs[idx].copy(url = target, title = extractHostShort(target) ?: tabs[idx].title)
        persistNow()
        activeWebView.loadUrl(target)
    }

    fun addNewTab(url: String = "https://www.google.com", title: String = "Google") {
        if (tabs.size >= 10) {
            onToast(if (strings.isArabic) "الحد الأقصى 10 صفحات مفتوحة" else "Maximum 10 tabs open")
            return
        }
        val newTab = BrowserTabState(
            id = "tab_${UUID.randomUUID().toString().take(8)}",
            url = url,
            title = title
        )
        tabs.add(newTab)
        activeTabIndex = tabs.lastIndex
        addressInput = url
        persistNow()
    }

    fun closeTab(index: Int) {
        if (tabs.size <= 1) {
            navigateActiveTab("https://www.google.com")
            return
        }
        val removed = tabs.removeAt(index)
        webViews.remove(removed.id)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex)
        addressInput = tabs[activeTabIndex].url
        persistNow()
    }

    val isBookmarked = remember(browserPrefs.bookmarks, activeTab.url) {
        browserPrefs.bookmarks.any { it.url == activeTab.url }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        // 1. TOP MULTI-TAB BAR
        Surface(color = Color(0xFF0E131D), border = BorderStroke(1.dp, AppBorder)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(tabs, key = { _, t -> t.id }) { idx, tab ->
                        val selected = idx == activeTabIndex
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AppPrimary.copy(alpha = 0.22f) else AppSurfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 1.dp,
                                color = if (selected) AppPrimary else AppBorder
                            ),
                            modifier = Modifier
                                .widthIn(min = 96.dp, max = 165.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    activeTabIndex = idx
                                    addressInput = tab.url
                                    persistNow()
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp)
                            ) {
                                Text(
                                    text = tab.title.ifBlank { extractHostShort(tab.url) ?: "Tab" },
                                    color = if (selected) AppPrimary else AppTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (tabs.size > 1) {
                                    IconButton(
                                        onClick = { closeTab(idx) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = strings.close,
                                            tint = AppTextSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppPrimary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, AppPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { addNewTab() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = strings.newTab,
                            tint = AppPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. SMART ADDRESS BAR + FULL TOOLBAR
        Surface(color = AppSurface, border = BorderStroke(1.dp, AppBorder)) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        placeholder = { Text(strings.browserSearchHint, color = AppTextSecondary, fontSize = 13.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateActiveTab(addressInput) }),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppSecondary,
                            unfocusedBorderColor = AppBorder,
                            focusedTextColor = AppTextPrimary,
                            unfocusedTextColor = AppTextPrimary
                        ),
                        leadingIcon = {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = AppSecondary, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { navigateActiveTab(addressInput) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppSecondary, contentColor = Color(0xFF042F2E)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = strings.go)
                    }
                }

                // Navigation & Smart Options Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (activeWebView.canGoBack()) activeWebView.goBack() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (strings.isArabic) "رجوع" else "Back",
                                tint = AppTextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { if (activeWebView.canGoForward()) activeWebView.goForward() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = if (strings.isArabic) "تقدم" else "Forward",
                                tint = AppTextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (loadProgress in 1..99) activeWebView.stopLoading()
                                else activeWebView.reload()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (loadProgress in 1..99) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = if (strings.isArabic) "تحديث" else "Refresh",
                                tint = AppTextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                showBookmarksPanel = !showBookmarksPanel
                                if (showBookmarksPanel) showStreamsPanel = false
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Bookmarks,
                                contentDescription = strings.bookmarks,
                                tint = if (showBookmarksPanel) AppSecondary else AppTextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = !browserPrefs.desktopMode
                                onSetDesktopMode(next)
                                applyDesktopMode(activeWebView, next)
                                activeWebView.reload()
                                onToast(
                                    if (next) (if (strings.isArabic) "تم تفعيل وضع الكمبيوتر" else "Desktop mode ON")
                                    else (if (strings.isArabic) "تم الرجوع لوضع الهاتف" else "Mobile mode ON")
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DesktopWindows,
                                contentDescription = strings.desktopMode,
                                tint = if (browserPrefs.desktopMode) AppPrimary else AppTextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = !browserPrefs.adBlockEnabled
                                onSetAdBlock(next)
                                onToast(
                                    if (next) (if (strings.isArabic) "مانع الإعلانات: مُفعّل" else "Ad Blocker: ON")
                                    else (if (strings.isArabic) "مانع الإعلانات: متوقف" else "Ad Blocker: OFF")
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = strings.adBlocker,
                                tint = if (browserPrefs.adBlockEnabled) AppPrimary else AppTextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                scanDomVideos(activeWebView)
                                showStreamsPanel = true
                                showBookmarksPanel = false
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Radar,
                                contentDescription = strings.scanPageVideos,
                                tint = AppWarning,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            showStreamsPanel = !showStreamsPanel
                            if (showStreamsPanel) showBookmarksPanel = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (capturedStreams.isNotEmpty()) AppPrimary else AppSurfaceElevated
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${capturedStreams.size}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = AppSecondary,
                trackColor = AppSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }

        // 3. BOOKMARKS & QUICK SITES DRAWER
        if (showBookmarksPanel) {
            Surface(
                color = AppSurfaceElevated,
                border = BorderStroke(1.dp, AppBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.bookmarks, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                        Button(
                            onClick = {
                                onToggleBookmark(activeTab.title, activeTab.url)
                                onToast(
                                    if (isBookmarked) strings.removeBookmark else strings.addBookmark
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isBookmarked) AppWarning else AppPrimary,
                                contentColor = Color(0xFF0A0F18)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (isBookmarked) strings.removeBookmark else strings.addBookmark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(browserPrefs.bookmarks, key = { it.url }) { bm ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AppSurface,
                                border = BorderStroke(1.dp, AppBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showBookmarksPanel = false
                                        navigateActiveTab(bm.url)
                                    }
                            ) {
                                Text(
                                    text = bm.title,
                                    color = AppTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. CAPTURED VIDEO STREAMS DRAWER
        if (showStreamsPanel) {
            Surface(
                color = AppSurfaceElevated,
                border = BorderStroke(1.dp, AppBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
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
                            fontSize = 14.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (capturedStreams.isNotEmpty()) {
                                IconButton(onClick = onClearCaptured, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = strings.clear, tint = AppTextSecondary)
                                }
                            }
                            IconButton(onClick = { showStreamsPanel = false }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = AppTextSecondary)
                            }
                        }
                    }

                    if (capturedStreams.isEmpty()) {
                        Text(
                            text = strings.noCapturedStreams,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(capturedStreams, key = { it.url }) { stream ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = AppSurface,
                                    border = BorderStroke(1.dp, AppBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(stream.label, color = AppPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = stream.url,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(stream.url))
                                                onToast(strings.copiedToast)
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyUrl, tint = AppTextSecondary, modifier = Modifier.size(16.dp))
                                        }
                                        Button(
                                            onClick = { onSendToDownloader(stream.url, stream.refererUrl ?: activeTab.url) },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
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

        // 5. LIVE ACTIVE TAB WEBVIEW HOST
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { container ->
                if (container.childCount != 1 || container.getChildAt(0) !== activeWebView) {
                    container.removeAllViews()
                    (activeWebView.parent as? ViewGroup)?.removeView(activeWebView)
                    container.addView(
                        activeWebView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        // 6. BOTTOM QUICK ACTION BAR
        Surface(color = AppSurface, border = BorderStroke(1.dp, AppBorder)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = activeTab.url,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(activeTab.url))
                        onToast(strings.copiedToast)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyUrl, tint = AppTextSecondary, modifier = Modifier.size(16.dp))
                }
                Button(
                    onClick = { onSendToDownloader(activeTab.url, activeTab.url) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.sendToDownloader, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(
    context: Context,
    initialUrl: String,
    desktopModeProvider: () -> Boolean,
    adBlockProvider: () -> Boolean,
    popupBlockProvider: () -> Boolean,
    onProgressChanged: (Int) -> Unit,
    onPageUpdated: (url: String, title: String?) -> Unit,
    onStreamDetected: (url: String, refererUrl: String?) -> Unit,
    onDirectDownload: (url: String, refererUrl: String?) -> Unit,
    onDomScan: (WebView) -> Unit
): WebView {
    return WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(true)
        applyDesktopMode(this, desktopModeProvider())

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
                if (!u.isNullOrBlank()) onPageUpdated(u, title)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                // Block unwanted popup ads completely when popupBlock is enabled
                if (popupBlockProvider()) return false
                return false
            }
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val target = request?.url?.toString().orEmpty()
                if (target.isBlank()) return true
                if (!target.startsWith("http://") && !target.startsWith("https://")) {
                    // Prevent ERR_UNKNOWN_URL_SCHEME for intent://, market://, etc.
                    return true
                }
                if (adBlockProvider() && isBlockedAdUrl(target)) {
                    return true
                }
                if (popupBlockProvider() && request?.isForMainFrame == true && isLikelyPopupRedirect(target, view?.url)) {
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    onPageUpdated(url, view?.title)
                }
                if (view != null) {
                    onDomScan(view)
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (!url.isNullOrBlank()) {
                    onPageUpdated(url, view?.title)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                if (adBlockProvider() && isBlockedAdUrl(reqUrl)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                if (isSniffablePublicMedia(reqUrl)) {
                    val ref = request?.requestHeaders?.get("Referer")
                    post { onStreamDetected(reqUrl, ref ?: view?.url) }
                }
                return super.shouldInterceptRequest(view, request)
            }
        }

        loadUrl(initialUrl)
    }
}

private fun isLikelyPopupRedirect(targetUrl: String, currentUrl: String?): Boolean {
    val lower = targetUrl.lowercase()
    return lower.contains("/popunder") ||
        lower.contains("/popup") ||
        lower.contains("clickadu") ||
        lower.contains("adsterra") ||
        lower.contains("hilltopads") ||
        lower.contains("monetag") ||
        lower.contains("trafficjunky") ||
        lower.contains("juicyads") ||
        lower.contains("realsrv.com")
}

private fun applyDesktopMode(webView: WebView, desktop: Boolean) {
    webView.settings.apply {
        userAgentString = if (desktop) DESKTOP_UA else null
        useWideViewPort = desktop
        loadWithOverviewMode = desktop
    }
}

private fun resolveAddressOrSearch(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return "https://www.google.com"
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    val looksLikeDomain = !trimmed.contains(" ") && trimmed.contains(".")
    return if (looksLikeDomain) {
        "https://$trimmed"
    } else {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        "https://www.google.com/search?q=$encoded"
    }
}

private fun extractHostShort(url: String): String? {
    return runCatching {
        URI(url).host?.removePrefix("www.")?.removePrefix("m.")
    }.getOrNull()
}

private val AD_HOST_KEYWORDS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google",
    "pagead2.googlesyndication",
    "adnxs.com",
    "popads.net",
    "popcash.net",
    "propellerads.com",
    "exoclick.com",
    "outbrain.com",
    "taboola.com",
    "mgid.com",
    "adsrvr.org",
    "criteo.com"
)

private fun isBlockedAdUrl(url: String): Boolean {
    val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
    return AD_HOST_KEYWORDS.any { kw -> host == kw || host.endsWith(".$kw") || host.contains(kw) }
}

private fun isSniffablePublicMedia(url: String): Boolean {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return false
    val lower = url.lowercase()
    val path = lower.substringBefore('?').substringBefore('#')
    if (path.endsWith(".mp4") ||
        path.endsWith(".m3u8") ||
        path.endsWith(".mpd") ||
        path.endsWith(".webm") ||
        path.endsWith(".mov") ||
        path.endsWith(".m4a") ||
        path.endsWith(".mp3")
    ) {
        return true
    }
    return lower.contains(".m3u8?") ||
        lower.contains(".mpd?") ||
        lower.contains(".mp4?") ||
        lower.contains("mime=video") ||
        lower.contains("master.json")
}
