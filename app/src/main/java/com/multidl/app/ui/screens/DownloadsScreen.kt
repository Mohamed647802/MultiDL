package com.multidl.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multidl.app.core.DownloadStatus
import com.multidl.app.core.DownloadTask
import com.multidl.app.sites.SiteRegistry
import com.multidl.app.ui.components.UiStrings
import com.multidl.app.ui.components.formatBytes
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

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTask>,
    strings: UiStrings,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRemove: (String) -> Unit,
    onOpen: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit,
    onClearFinished: () -> Unit
) {
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Active, 2=Done, 3=Failed

    val filtered = remember(tasks, filterTab) {
        when (filterTab) {
            1 -> tasks.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.MERGING ||
                    it.status == DownloadStatus.PAUSED
            }
            2 -> tasks.filter { it.status == DownloadStatus.COMPLETED }
            3 -> tasks.filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
            else -> tasks
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBg)
    ) {
        Surface(color = AppSurface, border = BorderStroke(1.dp, AppBorder)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${strings.navDownloads} (${tasks.size})",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    TextButton(onClick = onClearFinished) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppTextSecondary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.clearFinished, color = AppTextSecondary, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0 to strings.allTab,
                        1 to strings.activeTab,
                        2 to strings.completedTab,
                        3 to strings.failedTab
                    ).forEach { (idx, label) ->
                        FilterChip(
                            selected = filterTab == idx,
                            onClick = { filterTab = idx },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = AppPrimary
                            )
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(strings.noDownloads, color = AppTextSecondary, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered.distinctBy { it.id }, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        strings = strings,
                        onPause = { onPause(task.id) },
                        onResume = { onResume(task.id) },
                        onRetry = { onRetry(task.id) },
                        onCancel = { onCancel(task.id) },
                        onRemove = { onRemove(task.id) },
                        onOpen = { onOpen(task) },
                        onShare = { onShare(task) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    strings: UiStrings,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val module = SiteRegistry.byId(task.siteId)
    val accent = Color(module.accentColorHex)

    val (statusLabel, statusColor) = when (task.status) {
        DownloadStatus.QUEUED -> strings.statusQueued to AppTextSecondary
        DownloadStatus.ANALYZING -> strings.analyzing to AppSecondary
        DownloadStatus.DOWNLOADING -> strings.statusDownloading to AppPrimary
        DownloadStatus.MERGING -> strings.statusMerging to AppSecondary
        DownloadStatus.PAUSED -> strings.statusPaused to AppWarning
        DownloadStatus.COMPLETED -> strings.statusCompleted to AppPrimary
        DownloadStatus.FAILED -> strings.statusFailed to AppDanger
        DownloadStatus.CANCELED -> strings.statusCanceled to AppTextSecondary
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = module.badgeText,
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${task.qualityLabel} • ${task.targetFolderLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.MERGING) {
                val safeProgress = if (task.progress.isFinite()) (task.progress / 100f).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { safeProgress },
                    color = if (task.status == DownloadStatus.MERGING) AppSecondary else AppPrimary,
                    trackColor = AppSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val stats = buildList {
                    add(statusLabel)
                    if (task.status == DownloadStatus.DOWNLOADING) {
                        add("${task.progress.toInt()}%")
                        if (task.speedText.isNotBlank()) add(task.speedText)
                        if (task.etaSeconds > 0) add("${task.etaSeconds}s")
                    }
                    if (task.status == DownloadStatus.COMPLETED && task.outputFileSizeBytes > 0) {
                        add(formatBytes(task.outputFileSizeBytes))
                    }
                }.joinToString(" • ")

                Text(
                    text = stats,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (task.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                            IconButton(onClick = onPause, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Pause, contentDescription = strings.pause, tint = AppWarning)
                            }
                            IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = AppDanger)
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            IconButton(onClick = onResume, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = strings.resume, tint = AppPrimary)
                            }
                            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = AppTextSecondary)
                            }
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                            IconButton(onClick = onRetry, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = strings.retry, tint = AppSecondary)
                            }
                            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = AppTextSecondary)
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            IconButton(onClick = onOpen, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = strings.open, tint = AppPrimary)
                            }
                            IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Share, contentDescription = strings.share, tint = AppSecondary)
                            }
                            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = AppTextSecondary)
                            }
                        }
                        else -> Unit
                    }
                }
            }

            if (!task.errorMessage.isNullOrBlank() && task.status == DownloadStatus.FAILED) {
                Text(
                    text = task.errorMessage,
                    color = Color(0xFFFCA5A5),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
