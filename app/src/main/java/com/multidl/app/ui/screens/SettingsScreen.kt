package com.multidl.app.ui.screens

import com.multidl.app.core.PlayerSettings

import androidx.compose.material.icons.rounded.PlayArrow

import androidx.compose.foundation.layout.Box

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
    onUpdatePlayerSettings: ((PlayerSettings) -> PlayerSettings) -> Unit,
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


        // Organized Built-in Video Player Settings Section
        item {
            val ps = settings.playerSettings
            val ar = strings.isArabic
            SettingsCard(
                title = if (ar) "مشغّل الفيديو المدمج (الإعدادات الكاملة)" else "Built-in Video Player Settings",
                icon = Icons.Rounded.PlayArrow,
                accent = AppPrimary
            ) {
                // --- 1. Display & Layout ---
                Text(
                    text = if (ar) "1) المظهر والتنسيق" else "1) Display & Layout",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPrimary,
                    fontSize = 13.sp
                )
                PlayerToggleRow(
                    title = if (ar) "تنسيق وشكل المشغّل بالإنجليزية (LTR)" else "English LTR Player Layout",
                    desc = if (ar) "شريط التقدم وأزرار التقديم والترجيع من اليسار لليمين دائماً" else "Keep seekbar and skip controls left-to-right",
                    checked = ps.forceLtrPlayerLayout,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(forceLtrPlayerLayout = v) } }
                )
                Text(
                    text = if (ar) "وضع العرض الافتراضي للفيديو" else "Default Video Resize Mode",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Fit", 1 to "Zoom", 2 to "Stretch").forEach { (idx, label) ->
                        FilterChip(
                            selected = ps.defaultResizeMode == idx,
                            onClick = { onUpdatePlayerSettings { it.copy(defaultResizeMode = idx) } },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = AppPrimary
                            )
                        )
                    }
                }
                PlayerToggleRow(
                    title = if (ar) "تدوير أفقي تلقائي للفيديوهات العريضة" else "Auto-Landscape for Wide Videos",
                    desc = if (ar) "يقلب الشاشة تلقائياً للوضع الأفقي عند فتح فيديو عريض" else "Automatically switch to landscape for widescreen videos",
                    checked = ps.autoLandscapeWideVideos,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(autoLandscapeWideVideos = v) } }
                )
                Text(
                    text = if (ar) "إخفاء أزرار التحكم تلقائياً بعد" else "Auto-Hide Controls After",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 5, 8).forEach { sec ->
                        FilterChip(
                            selected = ps.controlsTimeoutSeconds == sec,
                            onClick = { onUpdatePlayerSettings { it.copy(controlsTimeoutSeconds = sec) } },
                            label = { Text("${sec}s", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppSecondary.copy(alpha = 0.22f),
                                selectedLabelColor = AppSecondary
                            )
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(AppBorder.copy(alpha = 0.6f)))

                // --- 2. Speed & Seeking ---
                Text(
                    text = if (ar) "2) السرعة والتخطي" else "2) Speed & Seeking",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPrimary,
                    fontSize = 13.sp
                )
                Text(
                    text = if (ar) "سرعة التشغيل الافتراضية" else "Default Playback Speed",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                        FilterChip(
                            selected = ps.defaultPlaybackSpeed == spd,
                            onClick = { onUpdatePlayerSettings { it.copy(defaultPlaybackSpeed = spd) } },
                            label = { Text("${spd}x", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = AppPrimary
                            )
                        )
                    }
                }
                PlayerToggleRow(
                    title = if (ar) "تسريع الفيديو عند الضغط المطوّل" else "Long-Press Speed Boost",
                    desc = if (ar) "استمر بالضغط على الفيديو لتسريعه مؤقتاً ويعود للطبيعي عند رفع إصبعك" else "Hold video to speed up temporarily, release to restore",
                    checked = ps.longPressSpeedEnabled,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(longPressSpeedEnabled = v) } }
                )
                if (ps.longPressSpeedEnabled) {
                    Text(
                        text = if (ar) "سرعة الضغط المطوّل" else "Long-Press Speed",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                            FilterChip(
                                selected = ps.longPressSpeed == spd,
                                onClick = { onUpdatePlayerSettings { it.copy(longPressSpeed = spd) } },
                                label = { Text("${spd}x", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AppPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = AppPrimary
                                )
                            )
                        }
                    }
                }
                Text(
                    text = if (ar) "مدة التخطي (تقديم / ترجيع)" else "Skip Step Duration",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        FilterChip(
                            selected = ps.seekStepSeconds == sec,
                            onClick = { onUpdatePlayerSettings { it.copy(seekStepSeconds = sec) } },
                            label = { Text("${sec}s", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppSecondary.copy(alpha = 0.22f),
                                selectedLabelColor = AppSecondary
                            )
                        )
                    }
                }
                PlayerToggleRow(
                    title = if (ar) "التخطي باللمس المزدوج يمين ويسار" else "Double-Tap Left/Right to Seek",
                    desc = if (ar) "لمس مزدوج على اليمين للتقديم وعلى اليسار للترجيع" else "Double-tap right to forward, left to rewind",
                    checked = ps.doubleTapSeekEnabled,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(doubleTapSeekEnabled = v) } }
                )

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(AppBorder.copy(alpha = 0.6f)))

                // --- 3. Touch Gestures ---
                Text(
                    text = if (ar) "3) الإيماءات والتحكم باللمس" else "3) Touch Gestures",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPrimary,
                    fontSize = 13.sp
                )
                PlayerToggleRow(
                    title = if (ar) "حصر الإيماءات داخل إطار الفيديو فقط" else "Restrict Gestures to Video Area Only",
                    desc = if (ar) "يمنع تغيير الصوت والإضاءة عند لمس المساحات السوداء أعلى/أسفل الفيديو" else "Ignores gestures in black letterbox bars around the video",
                    checked = ps.gesturesOnlyInVideoArea,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(gesturesOnlyInVideoArea = v) } }
                )
                PlayerToggleRow(
                    title = if (ar) "السحب الرأسي للسطوع والصوت" else "Vertical Swipe Brightness & Volume",
                    desc = if (ar) "الجانب الأيسر للسطوع والجانب الأيمن لمستوى الصوت" else "Left side adjusts brightness, right side adjusts volume",
                    checked = ps.enableBrightnessVolumeGestures,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(enableBrightnessVolumeGestures = v) } }
                )
                PlayerToggleRow(
                    title = if (ar) "السحب الأفقي لتقديم وترجيع الفيديو" else "Horizontal Swipe to Seek",
                    desc = if (ar) "اسحب يميناً أو يساراً داخل الفيديو للتنقل السلس في الوقت" else "Drag horizontally across video to scrub timeline",
                    checked = ps.enableHorizontalSeekGesture,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(enableHorizontalSeekGesture = v) } }
                )

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(AppBorder.copy(alpha = 0.6f)))

                // --- 4. PiP & Advanced Playback ---
                Text(
                    text = if (ar) "4) صورة داخل صورة (PiP) والتشغيل المتقدم" else "4) PiP & Advanced Playback",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppPrimary,
                    fontSize = 13.sp
                )
                PlayerToggleRow(
                    title = if (ar) "تفعيل ميزة صورة داخل صورة (PiP)" else "Enable Picture-in-Picture (PiP)",
                    desc = if (ar) "تشغيل الفيديو في نافذة عائمة صغيرة فوق التطبيقات الأخرى" else "Play video in a floating window over other apps",
                    checked = ps.pipEnabled,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(pipEnabled = v) } }
                )
                if (ps.pipEnabled) {
                    PlayerToggleRow(
                        title = if (ar) "دخول تلقائي لـ PiP عند الخروج من التطبيق" else "Auto-Enter PiP on Home",
                        desc = if (ar) "يتحول الفيديو تلقائياً لنافذة عائمة عند الضغط على زر الرئيسية" else "Automatically enters PiP when pressing Home while playing",
                        checked = ps.autoPipOnLeave,
                        onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(autoPipOnLeave = v) } }
                    )
                }
                PlayerToggleRow(
                    title = if (ar) "حفظ واستكمال آخر موضع توقف" else "Remember Playback Position",
                    desc = if (ar) "يكمل كل فيديو من آخر ثانية توقفت عندها تلقائياً" else "Automatically resumes each video where you left off",
                    checked = ps.rememberPlaybackPosition,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(rememberPlaybackPosition = v) } }
                )
                PlayerToggleRow(
                    title = if (ar) "تشغيل الفيديو التالي تلقائياً" else "Auto-Play Next Video",
                    desc = if (ar) "ينتقل تلقائياً للفيديو التالي في قائمة التحميلات عند الانتهاء" else "Automatically plays next downloaded item when finished",
                    checked = ps.autoPlayNext,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(autoPlayNext = v) } }
                )
                PlayerToggleRow(
                    title = if (ar) "استمرار تشغيل الصوت في الخلفية" else "Background Audio Playback",
                    desc = if (ar) "يُبقي الصوت شغالاً عند إغلاق الشاشة أو الخروج بدون PiP" else "Keep audio playing when minimizing the app",
                    checked = ps.backgroundAudioPlayback,
                    onCheckedChange = { v -> onUpdatePlayerSettings { it.copy(backgroundAudioPlayback = v) } }
                )
                Text(
                    text = if (ar) "تضخيم الصوت الافتراضي (Audio Boost)" else "Default Audio Boost",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100, 125, 150, 175, 200).forEach { pct ->
                        FilterChip(
                            selected = ps.defaultAudioBoostPercent == pct,
                            onClick = { onUpdatePlayerSettings { it.copy(defaultAudioBoostPercent = pct) } },
                            label = { Text("${pct}%", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = AppPrimary
                            )
                        )
                    }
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

@Composable
private fun PlayerToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall)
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
