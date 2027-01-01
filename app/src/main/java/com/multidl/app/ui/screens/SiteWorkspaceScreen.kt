package com.multidl.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.multidl.app.core.CodecPreference
import com.multidl.app.core.GlobalSettings
import com.multidl.app.core.OutputFormat
import com.multidl.app.core.SaveMode
import com.multidl.app.core.SearchResultItem
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import com.multidl.app.core.VideoFormatOption
import com.multidl.app.sites.SiteModule
import com.multidl.app.sites.SiteRegistry
import com.multidl.app.ui.WorkspaceState
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.components.formatBytes
import com.multidl.app.ui.components.formatDuration
import com.multidl.app.ui.theme.AppBg
import com.multidl.app.ui.theme.AppBorder
import com.multidl.app.ui.theme.AppDanger
import com.multidl.app.ui.theme.AppPrimary
import com.multidl.app.ui.theme.AppSurface
import com.multidl.app.ui.theme.AppSurfaceElevated
import com.multidl.app.ui.theme.AppTextPrimary
import com.multidl.app.ui.theme.AppTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SiteWorkspaceScreen(
    state: WorkspaceState,
    settings: GlobalSettings,
    strings: UiStrings,
    onBack: () -> Unit,
    onUrlChanged: (String) -> Unit,
    onClearUrl: () -> Unit,
    onAnalyze: () -> Unit,
    onCancelAnalysis: () -> Unit,
    onSelectSearchResult: (SearchResultItem) -> Unit,
    onImportBatchTxt: () -> Unit,
    onOpenBrowserSniffer: () -> Unit,
    onSelectAudioTab: (Boolean) -> Unit,
    onSelectFormat: (String) -> Unit,
    onSelectAudioTrack: (String?) -> Unit,
    onSetDownloadSubtitles: (Boolean) -> Unit,
    onSetTrimEnabled: (Boolean) -> Unit,
    onSetTrimStart: (String) -> Unit,
    onSetTrimEnd: (String) -> Unit,
    onTogglePlaylistEntry: (Int) -> Unit,
    onSelectAllPlaylist: (Boolean) -> Unit,
    onStartDownload: () -> Unit,
    onOpenSiteSettings: () -> Unit,
    onDismissSiteSettings: () -> Unit,
    onUpdateSiteQuality: (SiteId, Int) -> Unit,
    onUpdateSiteFormat: (SiteId, OutputFormat) -> Unit,
    onUpdateSiteNoWatermark: (SiteId, Boolean) -> Unit,
    onUpdateSiteCompactSize: (SiteId, Boolean) -> Unit,
    onUpdateSiteCodec: (SiteId, CodecPreference) -> Unit,
    onPickSiteFolder: (SiteId) -> Unit,
    onResetSiteFolder: (SiteId) -> Unit,
    onUpdateSiteSaveMode: (SiteId, SaveMode?) -> Unit
) {
    val module = SiteRegistry.byId(state.selectedSiteId)
    val siteCfg = settings.settingsFor(module.id, module.defaultQualityHeight, module.defaultFormat)
    val accent = Color(module.accentColorHex)
    val secondary = Color(module.secondaryColorHex)
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val supportsSmartSearch = module.id == SiteId.GENERIC || module.id == SiteId.YOUTUBE
    val isBusy = state.isAnalyzing || state.isSearching

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        // Branded per-site header
        Surface(
            color = AppSurface,
            border = BorderStroke(1.dp, AppBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(secondary.copy(alpha = 0.35f), AppSurface)
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = AppTextPrimary)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = module.badgeText,
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = module.title(strings.isArabic),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = module.supportedExamples.take(2).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onOpenSiteSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = strings.siteSettings, tint = accent)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // URL / Smart Search input card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = AppSurface,
                    border = BorderStroke(1.dp, AppBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        OutlinedTextField(
                            value = state.urlInput,
                            onValueChange = onUrlChanged,
                            placeholder = {
                                Text(
                                    if (supportsSmartSearch) strings.smartSearchHint else strings.pasteUrlHint,
                                    color = AppTextSecondary
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { if (!isBusy) { keyboardController?.hide(); onAnalyze() } }),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                unfocusedBorderColor = AppBorder,
                                focusedTextColor = AppTextPrimary,
                                unfocusedTextColor = AppTextPrimary,
                                cursorColor = accent
                            ),
                            trailingIcon = {
                                if (state.urlInput.isNotBlank()) {
                                    IconButton(onClick = onClearUrl) {
                                        Icon(Icons.Rounded.Clear, contentDescription = strings.clear, tint = AppTextSecondary)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text.orEmpty()
                                    val extracted = SiteRegistry.extractUrlsFromText(clip).firstOrNull() ?: clip.trim()
                                    if (extracted.isNotBlank()) onUrlChanged(extracted)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.paste, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onImportBatchTxt,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(".txt", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onOpenBrowserSniffer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.navBrowser, fontSize = 12.sp, maxLines = 1)
                            }
                        }

                        Button(
                            onClick = { keyboardController?.hide(); onAnalyze() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color(0xFF0A0F18)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = Color(0xFF0A0F18),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (state.isSearching) strings.searching else strings.analyzing,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (supportsSmartSearch) strings.searchOrAnalyze else strings.analyze,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (isBusy) {
                            OutlinedButton(
                                onClick = onCancelAnalysis,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, com.multidl.app.ui.theme.AppDanger.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (strings.isArabic) "إلغاء التحليل" else "Cancel Analysis",
                                    color = com.multidl.app.ui.theme.AppDanger,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (!state.analysisError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AppDanger.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, AppDanger.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.analysisError,
                                    color = Color(0xFFFCA5A5),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Smart Search Results (when user searched by keywords)
            if (state.searchResults.isNotEmpty() && state.analysisResult == null) {
                item {
                    Text(
                        text = strings.searchResultsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = accent
                    )
                }
                items(state.searchResults, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, AppBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSearchResult(item) }
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            if (!item.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 104.dp, height = 62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AppSurfaceElevated)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val meta = buildList {
                                    item.uploader?.let { add(it) }
                                    val dur = formatDuration(item.durationSeconds)
                                    if (dur.isNotBlank()) add(dur)
                                }.joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(text = meta, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Analysis result card
            val analysis = state.analysisResult
            if (analysis != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = AppSurface,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (!analysis.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = analysis.thumbnailUrl,
                                        contentDescription = analysis.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 104.dp, height = 66.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AppSurfaceElevated)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = analysis.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val meta = buildList {
                                        analysis.uploader?.let { add(it) }
                                        val dur = formatDuration(analysis.durationSeconds)
                                        if (dur.isNotBlank()) add(dur)
                                        if (analysis.isPlaylist) add("${strings.playlistDetected}: ${analysis.playlistEntries.size}")
                                    }.joinToString(" • ")
                                    Text(text = meta, style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilterChip(
                                    selected = !state.audioOnlyTabSelected,
                                    onClick = { onSelectAudioTab(false) },
                                    label = { Text(strings.videoWithOriginalAudioTab, maxLines = 1, fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.2f),
                                        selectedLabelColor = accent,
                                        selectedLeadingIconColor = accent
                                    ),
                                    modifier = Modifier.weight(1.3f)
                                )
                                FilterChip(
                                    selected = state.audioOnlyTabSelected,
                                    onClick = { onSelectAudioTab(true) },
                                    label = { Text(strings.audioOnlyTab, maxLines = 1, fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.2f),
                                        selectedLabelColor = accent,
                                        selectedLeadingIconColor = accent
                                    ),
                                    modifier = Modifier.weight(0.9f)
                                )
                            }

                            if (!state.audioOnlyTabSelected) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AppPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.mergedAudioBadge,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AppPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            val options = if (state.audioOnlyTabSelected) analysis.audioOptions else analysis.videoOptions
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                options.forEach { opt ->
                                    FormatOptionRow(
                                        option = opt,
                                        selected = opt.formatId == state.selectedFormatOptionId,
                                        accent = accent,
                                        onClick = { onSelectFormat(opt.formatId) }
                                    )
                                }
                            }

                            // Optional Audio Track Picker (ONLY shown when enabled in Settings & multi-language video)
                            if (settings.enableAudioLanguageSelection && analysis.audioTracks.size > 1 && !analysis.isPlaylist) {
                                Text(strings.audioTrackLabel, style = MaterialTheme.typography.titleMedium, fontSize = 13.sp)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    analysis.audioTracks.forEach { track ->
                                        FilterChip(
                                            selected = state.selectedAudioTrackId == track.formatId,
                                            onClick = { onSelectAudioTrack(track.formatId) },
                                            label = { Text(track.label, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                                selectedLabelColor = accent
                                            )
                                        )
                                    }
                                }
                            }

                            // Optional Subtitles & Trim by Time
                            if (!analysis.isPlaylist) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.trimVideoLabel, style = MaterialTheme.typography.bodySmall, color = AppTextPrimary)
                                    Switch(
                                        checked = state.trimEnabled,
                                        onCheckedChange = onSetTrimEnabled,
                                        colors = SwitchDefaults.colors(checkedThumbColor = accent)
                                    )
                                }
                                if (state.trimEnabled) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedTextField(
                                            value = state.trimStartInput,
                                            onValueChange = onSetTrimStart,
                                            placeholder = { Text(strings.trimStartHint, fontSize = 12.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = state.trimEndInput,
                                            onValueChange = onSetTrimEnd,
                                            placeholder = { Text(strings.trimEndHint, fontSize = 12.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (analysis.hasSubtitles) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(strings.downloadSubsLabel, style = MaterialTheme.typography.bodySmall, color = AppTextPrimary)
                                        Switch(
                                            checked = state.downloadSubtitles,
                                            onCheckedChange = onSetDownloadSubtitles,
                                            colors = SwitchDefaults.colors(checkedThumbColor = accent)
                                        )
                                    }
                                }
                            }

                            val selectedCount = if (analysis.isPlaylist) analysis.playlistEntries.count { it.selected } else 1
                            Button(
                                onClick = onStartDownload,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (analysis.isPlaylist) "${strings.downloadSelected} ($selectedCount)" else strings.downloadNow,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }

                if (analysis.isPlaylist && analysis.playlistEntries.isNotEmpty()) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${strings.playlistDetected} (${analysis.playlistEntries.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row {
                                TextButton(onClick = { onSelectAllPlaylist(true) }) {
                                    Text(strings.selectAll, color = accent, fontSize = 12.sp)
                                }
                                TextButton(onClick = { onSelectAllPlaylist(false) }) {
                                    Text(strings.selectNone, color = AppTextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    items(analysis.playlistEntries, key = { it.index }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AppSurface,
                            border = BorderStroke(1.dp, if (entry.selected) accent.copy(alpha = 0.45f) else AppBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePlaylistEntry(entry.index) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Checkbox(
                                    checked = entry.selected,
                                    onCheckedChange = { onTogglePlaylistEntry(entry.index) },
                                    colors = CheckboxDefaults.colors(checkedColor = accent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.index}. ${entry.title}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val dur = formatDuration(entry.durationSeconds)
                                    if (dur.isNotBlank()) {
                                        Text(text = dur, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showSiteSettingsSheet) {
        SiteSettingsDialog(
            module = module,
            siteSettings = siteCfg,
            strings = strings,
            onDismiss = onDismissSiteSettings,
            onUpdateQuality = { onUpdateSiteQuality(module.id, it) },
            onUpdateFormat = { onUpdateSiteFormat(module.id, it) },
            onUpdateNoWatermark = { onUpdateSiteNoWatermark(module.id, it) },
            onUpdateCompactSize = { onUpdateSiteCompactSize(module.id, it) },
            onUpdateCodec = { onUpdateSiteCodec(module.id, it) },
            onPickFolder = { onPickSiteFolder(module.id) },
            onResetFolder = { onResetSiteFolder(module.id) },
            onUpdateSaveMode = { onUpdateSiteSaveMode(module.id, it) }
        )
    }
}

@Composable
private fun FormatOptionRow(
    option: VideoFormatOption,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else AppSurfaceElevated,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else AppBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else if (option.isAudioOnly) Icons.Rounded.Audiotrack else Icons.Rounded.Videocam,
                contentDescription = null,
                tint = if (selected) accent else AppTextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 14.sp,
                    color = AppTextPrimary
                )
                val details = buildList {
                    add(option.outputFormat.extension.uppercase())
                    option.vcodec?.let { add(it.uppercase()) }
                    option.acodec?.let { add("+$it") }
                }.joinToString(" • ")
                Text(text = details, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = formatBytes(option.estimatedTotalBytes, isExact = option.isExactSize),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else AppTextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SiteSettingsDialog(
    module: SiteModule,
    siteSettings: SiteSettings,
    strings: UiStrings,
    onDismiss: () -> Unit,
    onUpdateQuality: (Int) -> Unit,
    onUpdateFormat: (OutputFormat) -> Unit,
    onUpdateNoWatermark: (Boolean) -> Unit,
    onUpdateCompactSize: (Boolean) -> Unit,
    onUpdateCodec: (CodecPreference) -> Unit,
    onPickFolder: () -> Unit,
    onResetFolder: () -> Unit,
    onUpdateSaveMode: (SaveMode?) -> Unit
) {
    val accent = Color(module.accentColorHex)
    val qualities = listOf(0 to strings.bestAvailable, 2160 to "4K", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppSurface,
        titleContentColor = AppTextPrimary,
        textContentColor = AppTextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "${strings.siteSettings}: ${module.title(strings.isArabic)}",
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = strings.defaultQualityLabel, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    qualities.forEach { (h, label) ->
                        FilterChip(
                            selected = siteSettings.defaultQualityHeight == h,
                            onClick = { onUpdateQuality(h) },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                selectedLabelColor = accent
                            )
                        )
                    }
                }

                Text(text = strings.defaultFormatLabel, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutputFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = siteSettings.defaultFormat == fmt,
                            onClick = { onUpdateFormat(fmt) },
                            label = { Text(fmt.extension.uppercase(), fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                selectedLabelColor = accent
                            )
                        )
                    }
                }

                if (module.supportsCompactSizeOption) {
                    Text(text = strings.codecPrefLabel, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                    val activeCodec = siteSettings.effectiveCodec()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            CodecPreference.COMPACT_VP9 to strings.codecVp9,
                            CodecPreference.SMALLEST_AV1 to strings.codecAv1,
                            CodecPreference.COMPATIBLE_H264 to strings.codecH264
                        ).forEach { (pref, label) ->
                            FilterChip(
                                selected = activeCodec == pref,
                                onClick = { onUpdateCodec(pref) },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = accent
                                )
                            )
                        }
                    }
                }

                if (module.supportsWatermarkFreeOption) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.noWatermarkLabel, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                            Text(strings.noWatermarkDesc, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = siteSettings.preferNoWatermark,
                            onCheckedChange = onUpdateNoWatermark,
                            colors = SwitchDefaults.colors(checkedThumbColor = accent, checkedTrackColor = accent.copy(alpha = 0.35f))
                        )
                    }
                }

                Text(text = strings.siteFolderLabel, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onPickFolder,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AppBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = siteSettings.customFolderLabel ?: strings.followGlobal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp
                        )
                    }
                    if (siteSettings.customFolderUri != null) {
                        TextButton(onClick = onResetFolder) {
                            Text(strings.clear, color = AppTextSecondary, fontSize = 12.sp)
                        }
                    }
                }

                Text(text = strings.siteSaveOverrideLabel, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = siteSettings.saveModeOverride == null,
                        onClick = { onUpdateSaveMode(null) },
                        label = { Text(strings.followGlobal, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = siteSettings.saveModeOverride == SaveMode.ASK_EVERY_TIME,
                        onClick = { onUpdateSaveMode(SaveMode.ASK_EVERY_TIME) },
                        label = { Text(strings.askEveryTime, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = siteSettings.saveModeOverride == SaveMode.AUTO_DEFAULT,
                        onClick = { onUpdateSaveMode(SaveMode.AUTO_DEFAULT) },
                        label = { Text(strings.autoSaveDefault, fontSize = 11.sp) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A0F18))
            ) {
                Text(strings.close, fontWeight = FontWeight.Bold)
            }
        }
    )
}
