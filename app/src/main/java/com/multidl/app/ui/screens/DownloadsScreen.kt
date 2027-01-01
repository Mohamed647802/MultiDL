package com.multidl.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
    onRemove: (taskId: String, deleteDeviceFile: Boolean) -> Unit,
    onRename: (taskId: String, newTitle: String) -> Unit,
    onPlayInApp: (DownloadTask) -> Unit,
    onOpen: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit,
    onClearFinished: () -> Unit,
    onToast: (String) -> Unit
) {
    var filterTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<DownloadTask?>(null) }
    var renameCandidate by remember { mutableStateOf<DownloadTask?>(null) }
    var renameText by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    val filtered = remember(tasks, filterTab, searchQuery) {
        val base = when (filterTab) {
            1 -> tasks.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.CONNECTING ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.MERGING ||
                    it.status == DownloadStatus.PAUSED
            }
            2 -> tasks.filter { it.status == DownloadStatus.COMPLETED }
            3 -> tasks.filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELED }
            else -> tasks
        }
        val q = searchQuery.trim()
        if (q.isBlank()) base else base.filter { it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true) }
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

                if (tasks.size >= 3) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchDownloadsHint, fontSize = 12.sp, color = AppTextSecondary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp), tint = AppTextSecondary) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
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
                        onRequestDelete = {
                            if (task.status == DownloadStatus.COMPLETED && !task.outputFileUri.isNullOrBlank()) {
                                deleteCandidate = task
                            } else {
                                onRemove(task.id, false)
                            }
                        },
                        onRequestRename = {
                            renameCandidate = task
                            renameText = task.title
                        },
                        onPlayInApp = { onPlayInApp(task) },
                        onOpen = { onOpen(task) },
                        onShare = { onShare(task) },
                        onCopyLink = {
                            clipboard.setText(AnnotatedString(task.url))
                            onToast(strings.copiedToast)
                        },
                        onCopyError = {
                            clipboard.setText(AnnotatedString(task.errorMessage.orEmpty()))
                            onToast(strings.copiedToast)
                        }
                    )
                }
            }
        }
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = AppSurface,
            title = { Text(strings.deleteTitle, style = MaterialTheme.typography.titleLarge) },
            text = { Text(target.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                Button(
                    onClick = {
                        onRemove(target.id, true)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppDanger)
                ) {
                    Text(strings.deleteWithFile, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        onRemove(target.id, false)
                        deleteCandidate = null
                    }) {
                        Text(strings.deleteListOnly)
                    }
                    TextButton(onClick = { deleteCandidate = null }) {
                        Text(strings.cancel, color = AppTextSecondary)
                    }
                }
            }
        )
    }

    renameCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { renameCandidate = null },
            containerColor = AppSurface,
            title = { Text(strings.renameTitle, style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) onRename(target.id, renameText)
                        renameCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppPrimary)
                ) {
                    Text(strings.confirm, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameCandidate = null }) {
                    Text(strings.cancel, color = AppTextSecondary)
                }
            }
        )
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
    onRequestDelete: () -> Unit,
    onRequestRename: () -> Unit,
    onPlayInApp: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onCopyError: () -> Unit
) {
    val module = SiteRegistry.byId(task.siteId)
    val accent = Color(module.accentColorHex)

    val (statusLabel, statusColor) = when (task.status) {
        DownloadStatus.QUEUED -> strings.statusQueued to AppTextSecondary
        DownloadStatus.ANALYZING -> strings.analyzing to AppSecondary
        DownloadStatus.CONNECTING -> strings.statusConnecting to AppSecondary
        DownloadStatus.DOWNLOADING -> strings.statusDownloading to AppPrimary
        DownloadStatus.MERGING -> strings.statusMerging to AppSecondary
        DownloadStatus.PAUSED -> strings.statusPaused to AppWarning
        DownloadStatus.COMPLETED -> strings.statusCompleted to AppPrimary
        DownloadStatus.FAILED -> strings.statusFailed to AppDanger
        DownloadStatus.CANCELED -> strings.statusCanceled to AppTextSecondary
    }

    val canPlayInApp = task.status == DownloadStatus.COMPLETED && !task.outputFileUri.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppBorder),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (canPlayInApp) Modifier.clickable { onPlayInApp() } else Modifier)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!task.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = task.thumbnailUrl,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 68.dp, height = 46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppSurfaceElevated)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = module.badgeText,
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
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

            if (task.status == DownloadStatus.CONNECTING || task.status == DownloadStatus.MERGING) {
                LinearProgressIndicator(
                    color = AppSecondary,
                    trackColor = AppSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else if (task.status == DownloadStatus.DOWNLOADING) {
                val safeProgress = if (task.progress.isFinite()) (task.progress / 100f).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { safeProgress },
                    color = AppPrimary,
                    trackColor = AppSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val stats = buildList {
                    add(statusLabel)
                    if ((task.status == DownloadStatus.CONNECTING || task.status == DownloadStatus.MERGING) && task.statusDetail.isNotBlank()) {
                        add(task.statusDetail)
                    }
                    if (task.status == DownloadStatus.DOWNLOADING) {
                        add("${task.progress.toInt()}%")
                        if (task.totalBytes > 0L) {
                            add("${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}")
                        }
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
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (task.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.CONNECTING, DownloadStatus.QUEUED -> {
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
                            IconButton(onClick = onRequestDelete, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = AppTextSecondary)
                            }
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                            IconButton(onClick = onRetry, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = strings.retry, tint = AppSecondary)
                            }
                            IconButton(onClick = onCopyLink, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyLink, tint = AppTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = onRequestDelete, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = AppTextSecondary)
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            IconButton(onClick = onPlayInApp, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = AppPrimary)
                            }
                            IconButton(onClick = onOpen, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = strings.open, tint = AppTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Share, contentDescription = strings.share, tint = AppSecondary)
                            }
                            IconButton(onClick = onRequestRename, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Edit, contentDescription = strings.rename, tint = AppTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = onRequestDelete, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = AppTextSecondary)
                            }
                        }
                        else -> Unit
                    }
                }
            }

            if (!task.errorMessage.isNullOrBlank() && (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.PAUSED)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = task.errorMessage,
                        color = if (task.status == DownloadStatus.FAILED) Color(0xFFFCA5A5) else AppWarning,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (task.status == DownloadStatus.FAILED) {
                        TextButton(onClick = onCopyError) {
                            Text(strings.copyError, fontSize = 11.sp, color = AppSecondary)
                        }
                    }
                }
            }
        }
    }
}
