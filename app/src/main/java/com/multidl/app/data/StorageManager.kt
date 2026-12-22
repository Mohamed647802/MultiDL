package com.multidl.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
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

    fun workDirForTask(taskId: String): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "work/$taskId").also { if (!it.exists()) it.mkdirs() }
    }

    fun cleanupWorkDir(taskId: String) {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "work/$taskId")
        runCatching { if (dir.exists()) dir.deleteRecursively() }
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
            val mimeType = when (outputFormat) {
                OutputFormat.MP4 -> "video/mp4"
                OutputFormat.M4A -> "audio/mp4"
                OutputFormat.MP3 -> "audio/mpeg"
            }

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

            // 2. Scoped Storage MediaStore.Downloads (API 29+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, finalFileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MultiDL")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Failed to create MediaStore download entry")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Failed to write MediaStore stream")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(itemUri, null, null)
                    throw e
                }
                return@runCatching PublishedFile(
                    uriString = itemUri.toString(),
                    absolutePath = null,
                    displayFolderLabel = "Download/MultiDL",
                    sizeBytes = sourceFile.length()
                )
            }

            // 3. Legacy Downloads directory (API 24-28)
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "MultiDL"
            )
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val destFile = uniqueFile(downloadsDir, safeName, ext)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out -> input.copyTo(out) }
            }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
            PublishedFile(
                uriString = contentUri.toString(),
                absolutePath = destFile.absolutePath,
                displayFolderLabel = "Download/MultiDL",
                sizeBytes = destFile.length()
            )
        }
    }

    fun openFile(uriString: String?, outputFormat: OutputFormat) {
        if (uriString.isNullOrBlank()) return
        val uri = Uri.parse(uriString)
        val mime = when (outputFormat) {
            OutputFormat.MP4 -> "video/mp4"
            OutputFormat.M4A -> "audio/mp4"
            OutputFormat.MP3 -> "audio/mpeg"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun shareFile(uriString: String?, outputFormat: OutputFormat) {
        if (uriString.isNullOrBlank()) return
        val uri = Uri.parse(uriString)
        val mime = when (outputFormat) {
            OutputFormat.MP4 -> "video/mp4"
            OutputFormat.M4A -> "audio/mp4"
            OutputFormat.MP3 -> "audio/mpeg"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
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
