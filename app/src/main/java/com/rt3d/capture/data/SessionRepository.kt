package com.rt3d.capture.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SessionRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val sessionsRootDir: File
        get() = File(context.getExternalFilesDir(null), "sessions").apply {
            if (!exists()) mkdirs()
        }

    fun createSessionDirectory(): Pair<String, File> {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        var sessionId = "session_$stamp"
        var dir = File(sessionsRootDir, sessionId)
        var suffix = 1
        while (dir.exists()) {
            sessionId = "session_${stamp}_$suffix"
            dir = File(sessionsRootDir, sessionId)
            suffix++
        }
        dir.mkdirs()
        return sessionId to dir
    }

    fun writeMetadata(sessionDir: File, metadata: SessionMetadata) {
        val file = File(sessionDir, "session_metadata.json")
        file.writeText(json.encodeToString(metadata))
    }

    suspend fun listSessions(): List<SessionSummary> = withContext(Dispatchers.IO) {
        val dirs = sessionsRootDir.listFiles { f -> f.isDirectory } ?: return@withContext emptyList()
        dirs.sortedByDescending { it.name }.map { dir ->
            val metaFile = File(dir, "session_metadata.json")
            val metadata = if (metaFile.exists()) {
                runCatching { json.decodeFromString<SessionMetadata>(metaFile.readText()) }.getOrNull()
            } else {
                null
            }
            val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
            val totalSize = files.sumOf { it.length() }
            SessionSummary(
                sessionId = metadata?.sessionId ?: dir.name,
                directoryPath = dir.absolutePath,
                startTimeIso = metadata?.startTimeIso ?: dir.name,
                durationMs = metadata?.durationMs ?: 0L,
                totalSizeBytes = totalSize,
                fileCount = files.size,
                metadata = metadata
            )
        }
    }

    suspend fun deleteSession(sessionDir: File): Boolean = withContext(Dispatchers.IO) {
        sessionDir.deleteRecursively()
    }

    suspend fun exportSessionToDocuments(sessionDir: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val files = sessionDir.listFiles()?.filter { it.isFile }.orEmpty()
            require(files.isNotEmpty()) { "Session directory has no files to export" }

            val resolver = context.contentResolver
            val relativeRoot = "${Environment.DIRECTORY_DOCUMENTS}/RT3DCapture/${sessionDir.name}"
            var exportedCount = 0

            for (file in files) {
                val mimeType = when (file.extension.lowercase(Locale.US)) {
                    "mp4" -> "video/mp4"
                    "json" -> "application/json"
                    "csv" -> "text/csv"
                    else -> "application/octet-stream"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeRoot)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = resolver.insert(collection, values)
                    ?: error("Failed to create MediaStore entry for ${file.name}")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        BufferedInputStream(FileInputStream(file)).use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    } ?: error("Failed to open output stream for ${file.name}")

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    exportedCount++
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
            }
            "$relativeRoot ($exportedCount files)"
        }
    }

    suspend fun createSessionZipUri(sessionDir: File): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val exportsDir = File(context.cacheDir, "exports").apply {
                if (!exists()) mkdirs()
            }
            val zipFile = File(exportsDir, "${sessionDir.name}.zip")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                val files = sessionDir.listFiles()?.filter { it.isFile }.orEmpty()
                val buffer = ByteArray(64 * 1024)
                for (file in files) {
                    val entry = ZipEntry("${sessionDir.name}/${file.name}")
                    zos.putNextEntry(entry)
                    BufferedInputStream(FileInputStream(file)).use { bis ->
                        while (true) {
                            val read = bis.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                        }
                    }
                    zos.closeEntry()
                }
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
        }
    }

    fun getAvailableStorageBytes(): Long {
        return sessionsRootDir.usableSpace
    }
}
