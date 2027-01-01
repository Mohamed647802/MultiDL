package com.multidl.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.BrowserSearchEngine
import com.multidl.app.core.CodecPreference
import com.multidl.app.core.GlobalSettings
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.PlayerSettings
import com.multidl.app.core.SaveMode
import com.multidl.app.core.SettingsLayoutMode
import com.multidl.app.core.SiteId
import com.multidl.app.sites.SiteRegistry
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

private enum class SettingsSectionId {
    GENERAL,
    ENGINE,
    PLAYER,
    BROWSER,
    SITES
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: GlobalSettings,
    browserPrefs: BrowserPreferences,
    strings: UiStrings,
    isUpdatingEngine: Boolean,
    engineUpdateStatus: String?,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetSettingsLayoutMode: (SettingsLayoutMode) -> Unit,
    onSetSaveMode: (SaveMode) -> Unit,
    onPickDefaultFolder: () -> Unit,
    onResetDefaultFolder: () -> Unit,
    onManualUpdateEngine: () -> Unit,
    onSetMaxConcurrent: (Int) -> Unit,
    onSetAria2c: (Boolean) -> Unit,
    onSetAutoRetry: (Int) -> Unit,
    onSetClipboardDetect: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetUseBrowserCookies: (Boolean) -> Unit,
    onSetEnableAudioLang: (Boolean) -> Unit,
    onSetPrewarmEngine: (Boolean) -> Unit,
    onSetFastNativeExtractors: (Boolean) -> Unit,
    onSetBrowserAdBlock: (Boolean) -> Unit,
    onSetBrowserPopupBlock: (Boolean) -> Unit,
    onSetBrowserAutoHideBars: (Boolean) -> Unit,
    onSetBrowserSaveHistory: (Boolean) -> Unit,
    onClearBrowserHistory: () -> Unit,
    onSetBrowserSearchEngine: (BrowserSearchEngine) -> Unit,
    onSetBrowserForceDark: (Boolean) -> Unit,
    onSetBrowserTextZoom: (Int) -> Unit,
    onSetBrowserHomepage: (String) -> Unit,
    onSetBrowserDataSaver: (Boolean) -> Unit,
    onToggleAdBlockWhitelist: (String) -> Unit,
    onClearBrowserData: () -> Unit,
    onCleanTempFiles: () -> Unit,
    onUpdatePlayerSettings: ((PlayerSettings) -> PlayerSettings) -> Unit,
    onResetEngineSection: () -> Unit,
    onResetPlayerSection: () -> Unit,
    onResetBrowserSection: () -> Unit,
    onExportBackupJson: () -> Unit,
    onImportBackupJson: () -> Unit,
    onUpdateSiteQuality: (SiteId, Int) -> Unit,
    onUpdateSiteFormat: (SiteId, OutputFormat) -> Unit,
    onUpdateSiteNoWatermark: (SiteId, Boolean) -> Unit,
    onUpdateSiteCompactSize: (SiteId, Boolean) -> Unit,
    onUpdateSiteCodec: (SiteId, CodecPreference) -> Unit,
    onPickSiteFolder: (SiteId) -> Unit,
    onResetSiteFolder: (SiteId) -> Unit,
    onUpdateSiteSaveMode: (SiteId, SaveMode?) -> Unit
) {
    val ar = strings.isArabic
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(SettingsSectionId.GENERAL) }
    var expandedAccordion by remember { mutableStateOf<SettingsSectionId?>(SettingsSectionId.GENERAL) }
    var editingSiteId by remember { mutableStateOf<SiteId?>(null) }
    var homepageDraft by remember(browserPrefs.homepageUrl) { mutableStateOf(browserPrefs.homepageUrl) }

    val q = searchQuery.trim().lowercase()
    val isSearching = q.isNotBlank()

    fun sectionMatches(sec: SettingsSectionId): Boolean {
        if (!isSearching) return true
        val keywords = when (sec) {
            SettingsSectionId.GENERAL -> "عام لغة حفظ مجلد نسخ احتياطي استعادة تبويبات مطوية general language save folder backup restore layout tabs accordion"
            SettingsSectionId.ENGINE -> "محرك سرعة تحميل متزامن aria2c حافظة واي فاي wifi صوت مؤقتة تحديث prewarm fast native engine speed queue retry clipboard temp"
            SettingsSectionId.PLAYER -> "مشغل فيديو سرعة ضغط مطول تخطي ايماءات سطوع صوت pip صورة داخل صورة ترجمة لقطة زوم تكبير player speed long press seek gesture brightness volume pip snapshot pinch zoom subtitle cc boost"
            SettingsSectionId.BROWSER -> "متصفح سجل history اعلانات نوافذ منبثقة كوكيز داكن نص صفحة رئيسية استثناء توفير بيانات صور محرك بحث browser adblock popup cookies dark zoom homepage whitelist data saver search engine scroll"
            SettingsSectionId.SITES -> "منصات يوتيوب تيك توك انستجرام فيسبوك تويتر كوديك جودة platforms youtube tiktok instagram facebook twitter codec quality"
        }
        return keywords.contains(q)
    }

    val isTabsMode = settings.settingsLayoutMode == SettingsLayoutMode.TABS && !isSearching

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        // Header + Layout Switcher + Instant Search Bar
        Surface(color = AppSurface, border = BorderStroke(1.dp, AppBorder)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.navSettings,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    // Smooth Instant Switcher between Accordion & Tabs
                    Surface(
                        onClick = {
                            val next = if (settings.settingsLayoutMode == SettingsLayoutMode.ACCORDION) {
                                SettingsLayoutMode.TABS
                            } else {
                                SettingsLayoutMode.ACCORDION
                            }
                            onSetSettingsLayoutMode(next)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = AppSurfaceElevated,
                        border = BorderStroke(1.dp, AppPrimary.copy(alpha = 0.6f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (settings.settingsLayoutMode == SettingsLayoutMode.TABS) {
                                    Icons.Rounded.Tab
                                } else {
                                    Icons.Rounded.ViewAgenda
                                },
                                contentDescription = null,
                                tint = AppPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (settings.settingsLayoutMode == SettingsLayoutMode.TABS) {
                                    if (ar) "تبويبات" else "Tabs"
                                } else {
                                    if (ar) "أقسام مطوية" else "Accordion"
                                },
                                color = AppPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // Instant Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (ar) "ابحث في الإعدادات (مثلاً: PiP، سرعة، سجل، داكن...)" else "Search settings (e.g. PiP, speed, history, dark...)",
                            fontSize = 12.sp,
                            color = AppTextSecondary
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AppTextSecondary, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, null, tint = AppTextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppPrimary,
                        unfocusedBorderColor = AppBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Horizontal Tabs Bar (shown in TABS mode)
                if (isTabsMode) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        val tabsList = listOf(
                            SettingsSectionId.GENERAL to (if (ar) "عام والحفظ" else "General"),
                            SettingsSectionId.ENGINE to (if (ar) "التحميل والسرعة" else "Speed"),
                            SettingsSectionId.PLAYER to (if (ar) "المشغّل" else "Player"),
                            SettingsSectionId.BROWSER to (if (ar) "المتصفح" else "Browser"),
                            SettingsSectionId.SITES to (if (ar) "المنصات" else "Sites")
                        )
                        tabsList.forEach { (secId, label) ->
                            FilterChip(
                                selected = selectedTab == secId,
                                onClick = { selectedTab = secId },
                                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AppPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = AppPrimary
                                )
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // =================================================================
            // 1. GENERAL, LANGUAGE, SAVE LOCATION & BACKUP
            // =================================================================
            if (sectionMatches(SettingsSectionId.GENERAL) && (!isTabsMode || selectedTab == SettingsSectionId.GENERAL)) {
                item {
                    CollapsibleSettingsSection(
                        title = if (ar) "عام، اللغة، مكان الحفظ والنسخ الاحتياطي" else "General, Language, Save & Backup",
                        subtitle = if (ar) "شكل الإعدادات • اللغة • المجلد الافتراضي • تصدير/استيراد" else "Layout • Language • Folder • Backup JSON",
                        icon = Icons.Rounded.Language,
                        accent = AppPrimary,
                        isTabsMode = isTabsMode,
                        expanded = isTabsMode || isSearching || expandedAccordion == SettingsSectionId.GENERAL,
                        onToggle = {
                            expandedAccordion = if (expandedAccordion == SettingsSectionId.GENERAL) null else SettingsSectionId.GENERAL
                        }
                    ) {
                        // Settings Layout Mode Switcher inside General too
                        Text(
                            text = if (ar) "نمط عرض شاشة الإعدادات" else "Settings View Style",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.settingsLayoutMode == SettingsLayoutMode.ACCORDION,
                                onClick = { onSetSettingsLayoutMode(SettingsLayoutMode.ACCORDION) },
                                label = { Text(if (ar) "أقسام مطوية (Accordion)" else "Accordion", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                            )
                            FilterChip(
                                selected = settings.settingsLayoutMode == SettingsLayoutMode.TABS,
                                onClick = { onSetSettingsLayoutMode(SettingsLayoutMode.TABS) },
                                label = { Text(if (ar) "تبويبات أفقية (Tabs)" else "Horizontal Tabs", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                            )
                        }

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // Interface Language
                        Text(strings.settingsLanguageSection, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.language == AppLanguage.AR,
                                onClick = { onSetLanguage(AppLanguage.AR) },
                                label = { Text("العربية", fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                            )
                            FilterChip(
                                selected = settings.language == AppLanguage.EN,
                                onClick = { onSetLanguage(AppLanguage.EN) },
                                label = { Text("English", fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                            )
                        }

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // Save Mode & Folder
                        Text(strings.saveModeLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.defaultSaveMode == SaveMode.ASK_EVERY_TIME,
                                onClick = { onSetSaveMode(SaveMode.ASK_EVERY_TIME) },
                                label = { Text(strings.askEveryTime, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                            )
                            FilterChip(
                                selected = settings.defaultSaveMode == SaveMode.AUTO_DEFAULT,
                                onClick = { onSetSaveMode(SaveMode.AUTO_DEFAULT) },
                                label = { Text(strings.autoSaveDefault, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                            )
                        }
                        Text("${strings.currentDefaultFolder}: ${settings.defaultFolderLabel}", style = MaterialTheme.typography.bodySmall, color = AppPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onPickDefaultFolder,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.chooseFolder, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onResetDefaultFolder,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder)
                            ) {
                                Text(if (ar) "افتراضي" else "Reset", fontSize = 12.sp)
                            }
                        }

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // Backup & Restore JSON
                        Text(
                            text = if (ar) "النسخ الاحتياطي والاستعادة (الإعدادات والمفضلة)" else "Backup & Restore (Settings & Bookmarks)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onExportBackupJson,
                                colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Upload, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (ar) "تصدير نسخة" else "Export JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onImportBackupJson,
                                border = BorderStroke(1.dp, AppSecondary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = AppSecondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (ar) "استيراد نسخة" else "Import JSON", color = AppSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // =================================================================
            // 2. ENGINE, ULTRA SPEED & DOWNLOAD QUEUE
            // =================================================================
            if (sectionMatches(SettingsSectionId.ENGINE) && (!isTabsMode || selectedTab == SettingsSectionId.ENGINE)) {
                item {
                    CollapsibleSettingsSection(
                        title = if (ar) "المحرك والسرعة وإدارة التحميلات" else "Engine, Max Speed & Downloads",
                        subtitle = if (ar) "محللات فورية • HTTP/2 • التجهيز المسبق • الواي فاي" else "Native Extractors • HTTP/2 • Pre-warm • Queue",
                        icon = Icons.Rounded.Speed,
                        accent = AppSecondary,
                        isTabsMode = isTabsMode,
                        expanded = isTabsMode || isSearching || expandedAccordion == SettingsSectionId.ENGINE,
                        onToggle = {
                            expandedAccordion = if (expandedAccordion == SettingsSectionId.ENGINE) null else SettingsSectionId.ENGINE
                        }
                    ) {
                        SettingsToggleRow(
                            title = if (ar) "المحللات الفورية لكل المنصات (HTTP/2)" else "Instant Native Extractors (All Platforms)",
                            desc = if (ar) "تحليل فوري بأقل من ثانيتين لـ YouTube / TikTok / X / FB / IG قبل اللجوء لـ yt-dlp" else "Sub-2s analysis for YouTube/TikTok/X/FB/IG with automatic yt-dlp fallback",
                            checked = settings.fastNativeExtractorsEnabled,
                            onCheckedChange = onSetFastNativeExtractors
                        )
                        SettingsToggleRow(
                            title = if (ar) "التجهيز المسبق للمحرك عند فتح التطبيق" else "Pre-warm Engine on App Launch",
                            desc = if (ar) "يجهّز المحرك في الخلفية فور الفتح لتقليل زمن أول تحميل" else "Initializes engine silently on launch to speed up first download",
                            checked = settings.prewarmEngineOnLaunch,
                            onCheckedChange = onSetPrewarmEngine
                        )

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        Text("${strings.concurrentDownloadsLabel}: ${settings.maxConcurrentDownloads}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 3, 4, 5).forEach { count ->
                                FilterChip(
                                    selected = settings.maxConcurrentDownloads == count,
                                    onClick = { onSetMaxConcurrent(count) },
                                    label = { Text("$count", fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                                )
                            }
                        }

                        Text("${strings.autoRetryLabel}: ${settings.autoRetryCount}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 1, 2, 3, 5).forEach { count ->
                                FilterChip(
                                    selected = settings.autoRetryCount == count,
                                    onClick = { onSetAutoRetry(count) },
                                    label = { Text("$count") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppSecondary.copy(alpha = 0.22f), selectedLabelColor = AppSecondary)
                                )
                            }
                        }

                        SettingsToggleRow(strings.aria2cLabel, strings.aria2cDesc, settings.useAria2cAccelerator, onSetAria2c)
                        SettingsToggleRow(strings.clipboardToggleLabel, "", settings.autoDetectClipboard, onSetClipboardDetect)
                        SettingsToggleRow(strings.wifiOnlyLabel, strings.wifiOnlyDesc, settings.wifiOnlyDownloads, onSetWifiOnly)
                        SettingsToggleRow(strings.audioLangOptionLabel, strings.audioLangOptionDesc, settings.enableAudioLanguageSelection, onSetEnableAudioLang)

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        Text("${strings.currentEngineVersion}: ${settings.ytDlpVersion}", style = MaterialTheme.typography.bodySmall, color = AppSecondary)
                        Button(
                            onClick = onManualUpdateEngine,
                            enabled = !isUpdatingEngine,
                            colors = ButtonDefaults.buttonColors(containerColor = AppSecondary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isUpdatingEngine) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.updatingEngine, color = Color.Black, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.Refresh, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.updateEngineBtn, color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!engineUpdateStatus.isNullOrBlank()) {
                            Text(engineUpdateStatus, style = MaterialTheme.typography.bodySmall, color = AppPrimary)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onCleanTempFiles,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(strings.cleanTempFiles, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = onResetEngineSection,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppWarning.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Rounded.RestartAlt, null, tint = AppWarning, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (ar) "افتراضي" else "Reset", color = AppWarning, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // =================================================================
            // 3. BUILT-IN PRO VIDEO PLAYER SETTINGS
            // =================================================================
            if (sectionMatches(SettingsSectionId.PLAYER) && (!isTabsMode || selectedTab == SettingsSectionId.PLAYER)) {
                item {
                    val ps = settings.playerSettings
                    CollapsibleSettingsSection(
                        title = if (ar) "مشغّل الفيديو المدمج" else "Built-in Video Player",
                        subtitle = if (ar) "ضغط مطوّل بكل الشاشة • إيماءات الإطار • PiP • لقطة شاشة • ترجمة" else "Full-screen Long-Press • Frame Gestures • PiP • Snapshot • CC",
                        icon = Icons.Rounded.PlayArrow,
                        accent = AppPrimary,
                        isTabsMode = isTabsMode,
                        expanded = isTabsMode || isSearching || expandedAccordion == SettingsSectionId.PLAYER,
                        onToggle = {
                            expandedAccordion = if (expandedAccordion == SettingsSectionId.PLAYER) null else SettingsSectionId.PLAYER
                        }
                    ) {
                        // 1) Display & Layout
                        Text(if (ar) "1) المظهر والتنسيق" else "1) Display & Layout", color = AppPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        SettingsToggleRow(
                            if (ar) "تنسيق وشكل المشغّل بالإنجليزية (LTR)" else "English LTR Player Layout",
                            if (ar) "شريط التقدم وأزرار التخطي من اليسار لليمين دائماً" else "Keep seekbar & skip buttons left-to-right",
                            ps.forceLtrPlayerLayout
                        ) { v -> onUpdatePlayerSettings { it.copy(forceLtrPlayerLayout = v) } }

                        Text(if (ar) "وضع العرض الافتراضي" else "Default Resize Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Fit", 1 to "Zoom", 2 to "Stretch").forEach { (idx, label) ->
                                FilterChip(
                                    selected = ps.defaultResizeMode == idx,
                                    onClick = { onUpdatePlayerSettings { it.copy(defaultResizeMode = idx) } },
                                    label = { Text(label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                                )
                            }
                        }

                        SettingsToggleRow(
                            if (ar) "تدوير أفقي تلقائي للفيديوهات العريضة" else "Auto-Landscape Wide Videos",
                            if (ar) "يقلب الشاشة تلقائياً عند فتح فيديو عريض" else "Auto-rotate to landscape for widescreen videos",
                            ps.autoLandscapeWideVideos
                        ) { v -> onUpdatePlayerSettings { it.copy(autoLandscapeWideVideos = v) } }

                        Text(if (ar) "إخفاء أزرار التحكم بعد" else "Auto-Hide Controls After", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(3, 5, 8).forEach { sec ->
                                FilterChip(
                                    selected = ps.controlsTimeoutSeconds == sec,
                                    onClick = { onUpdatePlayerSettings { it.copy(controlsTimeoutSeconds = sec) } },
                                    label = { Text("${sec}s", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppSecondary.copy(alpha = 0.22f), selectedLabelColor = AppSecondary)
                                )
                            }
                        }

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // 2) Speed & Seeking
                        Text(if (ar) "2) السرعة والتخطي" else "2) Speed & Seeking", color = AppPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text(if (ar) "سرعة التشغيل الافتراضية" else "Default Playback Speed", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                                FilterChip(
                                    selected = ps.defaultPlaybackSpeed == spd,
                                    onClick = { onUpdatePlayerSettings { it.copy(defaultPlaybackSpeed = spd) } },
                                    label = { Text("${spd}x", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                                )
                            }
                        }

                        SettingsToggleRow(
                            if (ar) "تسريع الفيديو عند الضغط المطوّل" else "Long-Press Speed Boost",
                            if (ar) "استمر بالضغط للتسريع المؤقت ويعود للطبيعي فور رفع إصبعك" else "Hold to speed up temporarily, release to restore",
                            ps.longPressSpeedEnabled
                        ) { v -> onUpdatePlayerSettings { it.copy(longPressSpeedEnabled = v) } }

                        if (ps.longPressSpeedEnabled) {
                            SettingsToggleRow(
                                if (ar) "الضغط المطوّل يعمل في أي مكان بالشاشة" else "Long-Press Works Anywhere on Screen",
                                if (ar) "يشمل المساحات السوداء أعلى/أسفل الفيديو لراحة اليد" else "Works even on black bars above/below video",
                                ps.longPressAnywhereOnScreen
                            ) { v -> onUpdatePlayerSettings { it.copy(longPressAnywhereOnScreen = v) } }

                            Text(if (ar) "سرعة الضغط المطوّل" else "Long-Press Speed", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                                    FilterChip(
                                        selected = ps.longPressSpeed == spd,
                                        onClick = { onUpdatePlayerSettings { it.copy(longPressSpeed = spd) } },
                                        label = { Text("${spd}x", fontSize = 12.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                                    )
                                }
                            }
                        }

                        Text(if (ar) "مدة التخطي (تقديم / ترجيع)" else "Skip Step Duration", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                FilterChip(
                                    selected = ps.seekStepSeconds == sec,
                                    onClick = { onUpdatePlayerSettings { it.copy(seekStepSeconds = sec) } },
                                    label = { Text("${sec}s", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppSecondary.copy(alpha = 0.22f), selectedLabelColor = AppSecondary)
                                )
                            }
                        }

                        SettingsToggleRow(
                            if (ar) "التخطي باللمس المزدوج يمين ويسار" else "Double-Tap Seek Left/Right",
                            "",
                            ps.doubleTapSeekEnabled
                        ) { v -> onUpdatePlayerSettings { it.copy(doubleTapSeekEnabled = v) } }

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // 3) Touch Gestures
                        Text(if (ar) "3) الإيماءات والتحكم باللمس" else "3) Touch Gestures", color = AppPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        SettingsToggleRow(
                            if (ar) "حصر السطوع والصوت داخل إطار الفيديو فقط" else "Brightness/Volume Only in Video Frame",
                            if (ar) "يتجاهل لمس المساحات السوداء أعلى/أسفل الفيديو (بينما الضغط المطوّل يعمل بكل الشاشة)" else "Ignores black letterbox bars for brightness/volume",
                            ps.gesturesOnlyInVideoArea
                        ) { v -> onUpdatePlayerSettings { it.copy(gesturesOnlyInVideoArea = v) } }

                        SettingsToggleRow(
                            if (ar) "السحب الرأسي للسطوع والصوت" else "Vertical Swipe Brightness & Volume",
                            if (ar) "اليسار للسطوع واليمين للصوت" else "Left for brightness, right for volume",
                            ps.enableBrightnessVolumeGestures
                        ) { v -> onUpdatePlayerSettings { it.copy(enableBrightnessVolumeGestures = v) } }

                        SettingsToggleRow(
                            if (ar) "السحب الأفقي لتقديم وترجيع الفيديو" else "Horizontal Swipe to Seek",
                            "",
                            ps.enableHorizontalSeekGesture
                        ) { v -> onUpdatePlayerSettings { it.copy(enableHorizontalSeekGesture = v) } }

                        SettingsToggleRow(
                            if (ar) "التكبير بإصبعين (Pinch-to-Zoom)" else "Pinch-to-Zoom (Two Fingers)",
                            if (ar) "تكبير يدوي حر داخل الفيديو حتى 300%" else "Free 2-finger zoom up to 300%",
                            ps.pinchToZoomEnabled
                        ) { v -> onUpdatePlayerSettings { it.copy(pinchToZoomEnabled = v) } }

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // 4) PiP, Snapshot, Subtitles & Playback
                        Text(if (ar) "4) PiP والأدوات المتقدمة (لقطة شاشة • ترجمة)" else "4) PiP, Snapshot, Subtitles & Playback", color = AppPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        SettingsToggleRow(
                            if (ar) "تفعيل صورة داخل صورة (PiP)" else "Enable Picture-in-Picture (PiP)",
                            "",
                            ps.pipEnabled
                        ) { v -> onUpdatePlayerSettings { it.copy(pipEnabled = v) } }

                        if (ps.pipEnabled) {
                            SettingsToggleRow(
                                if (ar) "دخول تلقائي لـ PiP عند الخروج من التطبيق" else "Auto-Enter PiP on Home",
                                "",
                                ps.autoPipOnLeave
                            ) { v -> onUpdatePlayerSettings { it.copy(autoPipOnLeave = v) } }
                        }

                        SettingsToggleRow(
                            if (ar) "إظهار زر لقطة الشاشة الصافية (Snapshot)" else "Show Frame Snapshot Button",
                            if (ar) "يحفظ إطار الفيديو للمعرض بجودته الأصلية بدون أزرار" else "Saves clean video frame directly to Gallery",
                            ps.showSnapshotButton
                        ) { v -> onUpdatePlayerSettings { it.copy(showSnapshotButton = v) } }

                        Text(if (ar) "حجم خط الترجمة الافتراضي (CC)" else "Default Subtitle Font Size", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(14, 18, 22, 26).forEach { sp ->
                                FilterChip(
                                    selected = ps.subtitleFontSizeSp == sp,
                                    onClick = { onUpdatePlayerSettings { it.copy(subtitleFontSizeSp = sp) } },
                                    label = { Text("${sp}sp", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppSecondary.copy(alpha = 0.22f), selectedLabelColor = AppSecondary)
                                )
                            }
                        }

                        SettingsToggleRow(if (ar) "حفظ واستكمال آخر موضع توقف" else "Remember Playback Position", "", ps.rememberPlaybackPosition) { v ->
                            onUpdatePlayerSettings { it.copy(rememberPlaybackPosition = v) }
                        }
                        SettingsToggleRow(if (ar) "تشغيل الفيديو التالي تلقائياً" else "Auto-Play Next Video", "", ps.autoPlayNext) { v ->
                            onUpdatePlayerSettings { it.copy(autoPlayNext = v) }
                        }
                        SettingsToggleRow(if (ar) "استمرار تشغيل الصوت في الخلفية" else "Background Audio Playback", "", ps.backgroundAudioPlayback) { v ->
                            onUpdatePlayerSettings { it.copy(backgroundAudioPlayback = v) }
                        }

                        Text(if (ar) "تضخيم الصوت الافتراضي (Audio Boost)" else "Default Audio Boost", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(100, 125, 150, 175, 200).forEach { pct ->
                                FilterChip(
                                    selected = ps.defaultAudioBoostPercent == pct,
                                    onClick = { onUpdatePlayerSettings { it.copy(defaultAudioBoostPercent = pct) } },
                                    label = { Text("${pct}%", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onResetPlayerSection,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppWarning.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.RestartAlt, null, tint = AppWarning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (ar) "إعادة ضبط إعدادات المشغّل للافتراضي" else "Reset Player Settings to Default", color = AppWarning, fontSize = 12.sp)
                        }
                    }
                }
            }

            // =================================================================
            // 4. SMART BROWSER, HISTORY & PRIVACY
            // =================================================================
            if (sectionMatches(SettingsSectionId.BROWSER) && (!isTabsMode || selectedTab == SettingsSectionId.BROWSER)) {
                item {
                    CollapsibleSettingsSection(
                        title = if (ar) "المتصفح الذكي، السجل والخصوصية" else "Smart Browser, History & Privacy",
                        subtitle = if (ar) "إخفاء الأشرطة • محرك البحث • السجل • داكن • تكبير النص • AdBlock" else "Auto-Hide • Search Engine • History • Dark • Zoom • AdBlock",
                        icon = Icons.Rounded.Public,
                        accent = AppSecondary,
                        isTabsMode = isTabsMode,
                        expanded = isTabsMode || isSearching || expandedAccordion == SettingsSectionId.BROWSER,
                        onToggle = {
                            expandedAccordion = if (expandedAccordion == SettingsSectionId.BROWSER) null else SettingsSectionId.BROWSER
                        }
                    ) {
                        SettingsToggleRow(
                            if (ar) "إخفاء الأشرطة تلقائياً عند التمرير لتحت" else "Auto-Hide Bars on Scroll",
                            if (ar) "يوفر مساحة عرض أكبر أثناء التصفح وتظهر فوراً عند التمرير لفوق" else "Hides top & bottom bars when scrolling down",
                            browserPrefs.autoHideBarsOnScroll,
                            onSetBrowserAutoHideBars
                        )

                        // Search Engine Picker
                        Text(if (ar) "محرك البحث الافتراضي" else "Default Search Engine", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BrowserSearchEngine.entries.forEach { engine ->
                                FilterChip(
                                    selected = browserPrefs.searchEngine == engine,
                                    onClick = { onSetBrowserSearchEngine(engine) },
                                    label = { Text(engine.label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppPrimary.copy(alpha = 0.22f), selectedLabelColor = AppPrimary)
                                )
                            }
                        }

                        // Homepage URL
                        Text(if (ar) "الصفحة الرئيسية للمتصفح" else "Browser Homepage", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = homepageDraft,
                                onValueChange = { homepageDraft = it },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AppPrimary, unfocusedBorderColor = AppBorder),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val clean = homepageDraft.trim().ifBlank { "https://www.google.com" }
                                    onSetBrowserHomepage(if (clean.startsWith("http")) clean else "https://$clean")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (ar) "حفظ" else "Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Text Zoom Slider (80% - 150%)
                        Text(
                            text = "${if (ar) "تكبير نص الصفحات (Text Zoom)" else "Webpage Text Zoom"}: ${browserPrefs.textZoomPercent}%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = browserPrefs.textZoomPercent.coerceIn(80, 150).toFloat(),
                            onValueChange = { onSetBrowserTextZoom((it / 5f).toInt() * 5) },
                            valueRange = 80f..150f,
                            colors = SliderDefaults.colors(thumbColor = AppSecondary, activeTrackColor = AppSecondary)
                        )

                        SettingsToggleRow(
                            if (ar) "الوضع الداكن الإجباري للمواقع (Force Dark)" else "Force Dark Mode on Webpages",
                            if (ar) "يحول الصفحات البيضاء لوضع داكن مريح للعين" else "Converts bright webpages into eye-friendly dark mode",
                            browserPrefs.forceDarkWebpages,
                            onSetBrowserForceDark
                        )
                        SettingsToggleRow(
                            if (ar) "وضع توفير البيانات (إيقاف تحميل الصور)" else "Data Saver (Block Images)",
                            if (ar) "تصفح خفيف جداً على بيانات الهاتف بدون تحميل صور الصفحات" else "Loads pages without images to save cellular data",
                            browserPrefs.dataSaverBlockImages,
                            onSetBrowserDataSaver
                        )

                        HorizontalDivider(color = AppBorder.copy(alpha = 0.5f))

                        // History & Privacy
                        SettingsToggleRow(
                            if (ar) "حفظ سجل التصفح (History)" else "Save Browsing History",
                            if (ar) "المحفوظ حالياً: ${browserPrefs.history.size} صفحة (التبويب المتخفي لا يُحفظ أبداً)" else "Saved: ${browserPrefs.history.size} pages (Incognito is never saved)",
                            browserPrefs.saveHistoryEnabled,
                            onSetBrowserSaveHistory
                        )
                        SettingsToggleRow(strings.adBlocker, "", browserPrefs.adBlockEnabled, onSetBrowserAdBlock)
                        SettingsToggleRow(strings.popupBlockLabel, strings.popupBlockDesc, browserPrefs.popupBlockEnabled, onSetBrowserPopupBlock)
                        SettingsToggleRow(strings.browserCookiesLabel, strings.browserCookiesDesc, settings.useBrowserCookies, onSetUseBrowserCookies)

                        // AdBlock Whitelist Management
                        if (browserPrefs.adBlockWhitelist.isNotEmpty()) {
                            Text(
                                text = if (ar) "المواقع المستثناة من مانع الإعلانات (اضغط للإزالة):" else "AdBlock Whitelisted Sites (tap to remove):",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppSecondary
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                browserPrefs.adBlockWhitelist.forEach { domain ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { onToggleAdBlockWhitelist(domain) },
                                        label = { Text("$domain ✕", fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AppWarning.copy(alpha = 0.2f), selectedLabelColor = AppWarning)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onClearBrowserHistory,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (ar) "مسح السجل" else "Clear History", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = onClearBrowserData,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppDanger.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (ar) "مسح الكاش/كوكيز" else "Clear Cache", color = AppDanger, fontSize = 11.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = onResetBrowserSection,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppWarning.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.RestartAlt, null, tint = AppWarning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (ar) "إعادة ضبط إعدادات المتصفح للافتراضي" else "Reset Browser Settings to Default", color = AppWarning, fontSize = 12.sp)
                        }
                    }
                }
            }

            // =================================================================
            // 5. PER-SITE QUICK SETTINGS
            // =================================================================
            if (sectionMatches(SettingsSectionId.SITES) && (!isTabsMode || selectedTab == SettingsSectionId.SITES)) {
                item {
                    CollapsibleSettingsSection(
                        title = strings.perSiteOverrideSection,
                        subtitle = if (ar) "تخصيص الكوديك والجودة والمجلد لكل منصة" else "Codec, quality & custom folder per platform",
                        icon = Icons.Rounded.Tune,
                        accent = AppPrimary,
                        isTabsMode = isTabsMode,
                        expanded = isTabsMode || isSearching || expandedAccordion == SettingsSectionId.SITES,
                        onToggle = {
                            expandedAccordion = if (expandedAccordion == SettingsSectionId.SITES) null else SettingsSectionId.SITES
                        }
                    ) {
                        SiteRegistry.allModules.forEach { mod ->
                            val cfg = settings.settingsFor(mod.id, mod.defaultQualityHeight, mod.defaultFormat)
                            val accent = Color(mod.accentColorHex)
                            Surface(
                                onClick = { editingSiteId = mod.id },
                                shape = RoundedCornerShape(12.dp),
                                color = AppSurfaceElevated,
                                border = BorderStroke(1.dp, AppBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.2f)) {
                                        Text(
                                            text = mod.badgeText,
                                            color = accent,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (ar) mod.nameAr else mod.nameEn,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontSize = 13.sp
                                        )
                                        val qLabel = if (cfg.defaultQualityHeight == 0) strings.bestAvailable else "${cfg.defaultQualityHeight}p"
                                        Text(
                                            text = "$qLabel • ${cfg.defaultFormat.extension.uppercase()} • ${cfg.customFolderLabel ?: strings.followGlobal}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.Tune, null, tint = AppTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Text(
                            text = strings.nonDrmNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppTextSecondary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }

    editingSiteId?.let { siteId ->
        val module = SiteRegistry.byId(siteId)
        val siteCfg = settings.settingsFor(siteId, module.defaultQualityHeight, module.defaultFormat)
        SiteSettingsDialog(
            module = module,
            siteSettings = siteCfg,
            strings = strings,
            onDismiss = { editingSiteId = null },
            onUpdateQuality = { onUpdateSiteQuality(siteId, it) },
            onUpdateFormat = { onUpdateSiteFormat(siteId, it) },
            onUpdateNoWatermark = { onUpdateSiteNoWatermark(siteId, it) },
            onUpdateCompactSize = { onUpdateSiteCompactSize(siteId, it) },
            onUpdateCodec = { onUpdateSiteCodec(siteId, it) },
            onPickFolder = { onPickSiteFolder(siteId) },
            onResetFolder = { onResetSiteFolder(siteId) },
            onUpdateSaveMode = { onUpdateSiteSaveMode(siteId, it) }
        )
    }
}

@Composable
private fun CollapsibleSettingsSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    isTabsMode: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, if (expanded) accent.copy(alpha = 0.45f) else AppBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isTabsMode, onClick = onToggle)
                    .padding(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!isTabsMode) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = AppTextSecondary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    HorizontalDivider(color = AppBorder.copy(alpha = 0.6f))
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (desc.isNotBlank()) {
                Text(desc, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AppPrimary,
                checkedTrackColor = AppPrimary.copy(alpha = 0.35f)
            )
        )
    }
}
