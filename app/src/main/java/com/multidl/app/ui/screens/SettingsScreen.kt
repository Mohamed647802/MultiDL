package com.multidl.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.CodecPreference
import com.multidl.app.core.GlobalSettings
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SaveMode
import com.multidl.app.core.SiteId
import com.multidl.app.sites.SiteRegistry
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.theme.AppBg
import com.multidl.app.ui.theme.AppBorder
import com.multidl.app.ui.theme.AppPrimary
import com.multidl.app.ui.theme.AppSecondary
import com.multidl.app.ui.theme.AppSurface
import com.multidl.app.ui.theme.AppSurfaceElevated
import com.multidl.app.ui.theme.AppTextPrimary
import com.multidl.app.ui.theme.AppTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: GlobalSettings,
    browserPrefs: BrowserPreferences,
    strings: UiStrings,
    isUpdatingEngine: Boolean,
    engineUpdateStatus: String?,
    onSetLanguage: (AppLanguage) -> Unit,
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
    onSetBrowserAdBlock: (Boolean) -> Unit,
    onSetBrowserPopupBlock: (Boolean) -> Unit,
    onClearBrowserData: () -> Unit,
    onCleanTempFiles: () -> Unit,
    onUpdateSiteQuality: (SiteId, Int) -> Unit,
    onUpdateSiteFormat: (SiteId, OutputFormat) -> Unit,
    onUpdateSiteNoWatermark: (SiteId, Boolean) -> Unit,
    onUpdateSiteCompactSize: (SiteId, Boolean) -> Unit,
    onUpdateSiteCodec: (SiteId, CodecPreference) -> Unit,
    onPickSiteFolder: (SiteId) -> Unit,
    onResetSiteFolder: (SiteId) -> Unit,
    onUpdateSiteSaveMode: (SiteId, SaveMode?) -> Unit
) {
    var editingSiteId by remember { mutableStateOf<SiteId?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        item {
            Text(
                text = strings.navSettings,
                style = MaterialTheme.typography.headlineSmall
            )
        }

        // Save Location Dedicated Section
        item {
            SettingsCard(
                title = strings.settingsSaveSection,
                icon = Icons.Rounded.FolderOpen,
                accent = AppPrimary
            ) {
                Text(strings.saveModeLabel, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.defaultSaveMode == SaveMode.ASK_EVERY_TIME,
                        onClick = { onSetSaveMode(SaveMode.ASK_EVERY_TIME) },
                        label = { Text(strings.askEveryTime, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppPrimary.copy(alpha = 0.2f),
                            selectedLabelColor = AppPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = settings.defaultSaveMode == SaveMode.AUTO_DEFAULT,
                        onClick = { onSetSaveMode(SaveMode.AUTO_DEFAULT) },
                        label = { Text(strings.autoSaveDefault, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppPrimary.copy(alpha = 0.2f),
                            selectedLabelColor = AppPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AppSurfaceElevated,
                    border = BorderStroke(1.dp, AppBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(strings.currentDefaultFolder, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = settings.defaultFolderLabel,
                            color = AppPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${strings.lastUsedFolder}: ${settings.lastUsedFolderLabel}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPickDefaultFolder,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AppBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.chooseFolder, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onResetDefaultFolder,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AppBorder)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Language Section
        item {
            SettingsCard(
                title = strings.settingsLanguageSection,
                icon = Icons.Rounded.Language,
                accent = AppSecondary
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.language == AppLanguage.AR,
                        onClick = { onSetLanguage(AppLanguage.AR) },
                        label = { Text("العربية (RTL)", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppSecondary.copy(alpha = 0.2f),
                            selectedLabelColor = AppSecondary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = settings.language == AppLanguage.EN,
                        onClick = { onSetLanguage(AppLanguage.EN) },
                        label = { Text("English (LTR)", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppSecondary.copy(alpha = 0.2f),
                            selectedLabelColor = AppSecondary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Engine Manual Update Section
        item {
            SettingsCard(
                title = strings.settingsEngineSection,
                icon = Icons.Rounded.SystemUpdate,
                accent = AppPrimary
            ) {
                Text(
                    text = "${strings.currentEngineVersion}: ${settings.ytDlpVersion}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onManualUpdateEngine,
                    enabled = !isUpdatingEngine,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isUpdatingEngine) {
                        CircularProgressIndicator(
                            color = Color(0xFF052E1C),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.updatingEngine, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.updateEngineBtn, fontWeight = FontWeight.Bold)
                    }
                }
                if (!engineUpdateStatus.isNullOrBlank()) {
                    Text(
                        text = engineUpdateStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppSecondary
                    )
                }
            }
        }

        // Queue & Speed Settings
        item {
            SettingsCard(
                title = strings.settingsQueueSection,
                icon = Icons.Rounded.Speed,
                accent = AppSecondary
            ) {
                Text(
                    text = "${strings.concurrentDownloadsLabel}: ${settings.maxConcurrentDownloads}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.maxConcurrentDownloads.toFloat(),
                    onValueChange = { onSetMaxConcurrent(it.roundToInt()) },
                    valueRange = 1f..5f,
                    steps = 3,
                    colors = SliderDefaults.colors(thumbColor = AppSecondary, activeTrackColor = AppSecondary)
                )

                Text(
                    text = "${strings.autoRetryLabel}: ${settings.autoRetryCount}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.autoRetryCount.toFloat(),
                    onValueChange = { onSetAutoRetry(it.roundToInt()) },
                    valueRange = 0f..5f,
                    steps = 4,
                    colors = SliderDefaults.colors(thumbColor = AppPrimary, activeTrackColor = AppPrimary)
                )

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.aria2cLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(strings.aria2cDesc, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.useAria2cAccelerator,
                        onCheckedChange = onSetAria2c,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppPrimary, checkedTrackColor = AppPrimary.copy(alpha = 0.35f))
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings.clipboardToggleLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.autoDetectClipboard,
                        onCheckedChange = onSetClipboardDetect,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppSecondary, checkedTrackColor = AppSecondary.copy(alpha = 0.35f))
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.wifiOnlyLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(strings.wifiOnlyDesc, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.wifiOnlyDownloads,
                        onCheckedChange = onSetWifiOnly,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppPrimary, checkedTrackColor = AppPrimary.copy(alpha = 0.35f))
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.audioLangOptionLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(strings.audioLangOptionDesc, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.enableAudioLanguageSelection,
                        onCheckedChange = onSetEnableAudioLang,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppSecondary, checkedTrackColor = AppSecondary.copy(alpha = 0.35f))
                    )
                }

                OutlinedButton(
                    onClick = onCleanTempFiles,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.cleanTempFiles, fontSize = 12.sp)
                }
            }
        }

        // Smart Browser & Privacy Section (AdBlock + Popup Blocker + Cookies + Clear Cache)
        item {
            SettingsCard(
                title = strings.settingsBrowserSection,
                icon = Icons.Rounded.Tune,
                accent = AppSecondary
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(strings.adBlocker, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Switch(
                        checked = browserPrefs.adBlockEnabled,
                        onCheckedChange = onSetBrowserAdBlock,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppPrimary, checkedTrackColor = AppPrimary.copy(alpha = 0.35f))
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.popupBlockLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(strings.popupBlockDesc, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = browserPrefs.popupBlockEnabled,
                        onCheckedChange = onSetBrowserPopupBlock,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppPrimary, checkedTrackColor = AppPrimary.copy(alpha = 0.35f))
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.browserCookiesLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(strings.browserCookiesDesc, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.useBrowserCookies,
                        onCheckedChange = onSetUseBrowserCookies,
                        colors = SwitchDefaults.colors(checkedThumbColor = AppSecondary, checkedTrackColor = AppSecondary.copy(alpha = 0.35f))
                    )
                }
                OutlinedButton(
                    onClick = onClearBrowserData,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.clearCacheCookies, fontSize = 12.sp)
                }
            }
        }

        // Per-Site Quick Override List
        item {
            SettingsCard(
                title = strings.perSiteOverrideSection,
                icon = Icons.Rounded.Tune,
                accent = AppPrimary
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SiteRegistry.allModules.forEach { module ->
                        val accent = Color(module.accentColorHex)
                        OutlinedButton(
                            onClick = { editingSiteId = module.id },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(module.title(strings.isArabic), color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = strings.nonDrmNotice,
                style = MaterialTheme.typography.bodySmall,
                color = AppTextSecondary,
                modifier = Modifier.padding(bottom = 16.dp)
            )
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
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = AppTextPrimary)
            }
            content()
        }
    }
}
