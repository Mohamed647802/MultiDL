package com.multidl.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.multidl.app.core.OutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PublishedFile(
    val uriString: String,
    val absolutePath: String?,
    val displayFolderLabel: String,
    val sizeBytes: Long
)

class StorageManager(private val context: Context) {

    fun workRootDir(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "work").also { if (!it.exists()) it.mkdirs() }
    }

    fun workDirForTask(taskId: String): File {
        return File(workRootDir(), taskId).also { if (!it.exists()) it.mkdirs() }
    }

    fun cleanupWorkDir(taskId: String) {
        val dir = File(workRootDir(), taskId)
        runCatching { if (dir.exists()) dir.deleteRecursively() }
    }

    fun cleanupOrphanWorkDirs(keepTaskIds: Set<String>): Long {
        var freed = 0L
        runCatching {
            workRootDir().listFiles()?.forEach { child ->
                if (!keepTaskIds.contains(child.name)) {
                    freed += dirSizeBytes(child)
                    child.deleteRecursively()
                }
            }
        }
        return freed
    }

    fun calculateTempBytes(keepTaskIds: Set<String> = emptySet()): Long {
        var total = 0L
        runCatching {
            workRootDir().listFiles()?.forEach { child ->
                if (!keepTaskIds.contains(child.name)) {
                    total += dirSizeBytes(child)
                }
            }
            context.cacheDir.listFiles()?.forEach { child ->
                if (child.name.startsWith("multidl_cookies_")) {
                    total += child.length()
                }
            }
        }
        return total
    }

    private fun dirSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L
    }

    fun resolveDisplayLabel(treeUri: Uri): String {
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val name = doc?.name
        if (!name.isNullOrBlank()) return name
        val decoded = Uri.decode(treeUri.lastPathSegment ?: "")
        return decoded.substringAfter(':', decoded).ifBlank { "Custom Folder" }
    }

    fun persistFolderPermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    suspend fun publishFile(
        sourceFile: File,
        desiredTitle: String,
        outputFormat: OutputFormat,
        targetFolderUri: String?,
        targetFolderLabel: String
    ): Result<PublishedFile> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(desiredTitle).ifBlank { "MultiDL_${System.currentTimeMillis()}" }
            val ext = outputFormat.extension
            val finalFileName = if (safeName.endsWith(".$ext", ignoreCase = true)) safeName else "$safeName.$ext"
            val mimeType = mimeFor(outputFormat)

            // 1. Custom SAF folder chosen by user
            if (!targetFolderUri.isNullOrBlank()) {
                val treeUri = Uri.parse(targetFolderUri)
                val folderDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (folderDoc != null && folderDoc.canWrite()) {
                    val created = folderDoc.createFile(mimeType, finalFileName)
                        ?: throw IllegalStateException("Cannot create file in selected folder")
                    context.contentResolver.openOutputStream(created.uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Cannot open output stream for selected folder")

                    return@runCatching PublishedFile(
                        uriString = created.uri.toString(),
                        absolutePath = null,
                        displayFolderLabel = targetFolderLabel.ifBlank { resolveDisplayLabel(treeUri) },
                        sizeBytes = sourceFile.length()
                    )
                }
            }

            // 2. Scoped Storage MediaStore (API 29+): Videos -> Movies/MultiDL (instant Gallery visibility!), Audio -> Music/MultiDL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val isAudio = outputFormat.isAudioOnly
                val collectionUri = if (isAudio) {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val relPath = if (isAudio) {
                    "${Environment.DIRECTORY_MUSIC}/MultiDL"
                } else {
                    "${Environment.DIRECTORY_MOVIES}/MultiDL"
                }
                val label = if (isAudio) "Music/MultiDL" else "Movies/MultiDL"

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, finalFileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(collectionUri, values)
                    ?: throw IllegalStateException("Failed to create MediaStore entry")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Failed to write MediaStore stream")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(itemUri, null, null)
                    throw e
                }
                return@runCatching PublishedFile(
                    uriString = itemUri.toString(),
                    absolutePath = null,
                    displayFolderLabel = label,
                    sizeBytes = sourceFile.length()
                )
            }

            // 3. Legacy public directory (API 24-28) + immediate MediaScanner indexing for Gallery
            val publicType = if (outputFormat.isAudioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            val label = if (outputFormat.isAudioOnly) "Music/MultiDL" else "Movies/MultiDL"
            val targetDir = File(Environment.getExternalStoragePublicDirectory(publicType), "MultiDL")
            if (!targetDir.exists()) targetDir.mkdirs()
            val destFile = uniqueFile(targetDir, safeName, ext)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out -> input.copyTo(out) }
            }
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
            PublishedFile(
                uriString = contentUri.toString(),
                absolutePath = destFile.absolutePath,
                displayFolderLabel = label,
                sizeBytes = destFile.length()
            )
        }
    }

    suspend fun publishSubtitleFile(
        sourceSrt: File,
        desiredTitle: String,
        targetFolderUri: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(desiredTitle).ifBlank { "MultiDL_${System.currentTimeMillis()}" }
            val finalFileName = "$safeName.srt"
            val mimeType = "application/x-subrip"

            if (!targetFolderUri.isNullOrBlank()) {
                val treeUri = Uri.parse(targetFolderUri)
                val folderDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (folderDoc != null && folderDoc.canWrite()) {
                    val created = folderDoc.createFile(mimeType, finalFileName)
                    if (created != null) {
                        context.contentResolver.openOutputStream(created.uri)?.use { out ->
                            FileInputStream(sourceSrt).use { input -> input.copyTo(out) }
                        }
                        return@runCatching
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, finalFileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MultiDL/Subtitles")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceSrt).use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (_: Exception) {
                    resolver.delete(itemUri, null, null)
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MultiDL/Subtitles")
                if (!dir.exists()) dir.mkdirs()
                val dest = uniqueFile(dir, safeName, "srt")
                FileInputStream(sourceSrt).use { input -> FileOutputStream(dest).use { out -> input.copyTo(out) } }
            }
        }
    }

    suspend fun deletePublishedFile(uriString: String?, absolutePath: String?): Boolean = withContext(Dispatchers.IO) {
        if (!absolutePath.isNullOrBlank()) {
            val f = File(absolutePath)
            if (f.exists() && f.delete()) return@withContext true
        }
        if (uriString.isNullOrBlank()) return@withContext false
        val uri = Uri.parse(uriString)
        val docDeleted = runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)
        if (docDeleted) return@withContext true
        runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    suspend fun renamePublishedFile(
        uriString: String?,
        absolutePath: String?,
        newTitle: String,
        outputFormat: OutputFormat
    ): Result<Pair<String?, String?>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(newTitle).ifBlank { throw IllegalArgumentException("Empty file name") }
            val ext = outputFormat.extension
            val finalFileName = if (safeName.endsWith(".$ext", ignoreCase = true)) safeName else "$safeName.$ext"

            if (!absolutePath.isNullOrBlank()) {
                val oldFile = File(absolutePath)
                if (oldFile.exists()) {
                    val newFile = File(oldFile.parentFile, finalFileName)
                    if (oldFile.renameTo(newFile)) {
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(oldFile.absolutePath, newFile.absolutePath),
                            null,
                            null
                        )
                        val newUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", newFile)
                        return@runCatching newUri.toString() to newFile.absolutePath
                    }
                }
            }

            if (uriString.isNullOrBlank()) return@runCatching uriString to absolutePath
            val uri = Uri.parse(uriString)

            if (uri.authority?.contains("media") == true) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, finalFileName)
                }
                context.contentResolver.update(uri, values, null, null)
                return@runCatching uriString to absolutePath
            }

            val doc = DocumentFile.fromSingleUri(context, uri)
            if (doc != null && doc.renameTo(finalFileName)) {
                return@runCatching doc.uri.toString() to null
            }

            uriString to absolutePath
        }
    }

    fun buildOpenIntent(uriString: String?, outputFormat: OutputFormat): Intent? {
        if (uriString.isNullOrBlank()) return null
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeFor(outputFormat))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openFile(uriString: String?, outputFormat: OutputFormat) {
        val intent = buildOpenIntent(uriString, outputFormat) ?: return
        runCatching { context.startActivity(intent) }
    }

    fun shareFile(uriString: String?, outputFormat: OutputFormat) {
        if (uriString.isNullOrBlank()) return
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeFor(outputFormat)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun mimeFor(outputFormat: OutputFormat): String = when (outputFormat) {
        OutputFormat.MP4 -> "video/mp4"
        OutputFormat.M4A -> "audio/mp4"
        OutputFormat.MP3 -> "audio/mpeg"
    }

    private fun uniqueFile(dir: File, baseName: String, ext: String): File {
        var candidate = File(dir, "$baseName.$ext")
        var count = 1
        while (candidate.exists()) {
            candidate = File(dir, "$baseName ($count).$ext")
            count++
        }
        return candidate
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_")
            .trim()
            .take(110)
    }
}
