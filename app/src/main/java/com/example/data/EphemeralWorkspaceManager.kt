package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID

enum class ValidatedFileKind(val label: String, val mimeType: String) {
    PDF("PDF", "application/pdf"),
    IMAGE("Image", "image/*"),
    TEXT("Text", "text/plain")
}

data class EphemeralFile(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val file: File,
    val kind: ValidatedFileKind,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isGeneratedOutput: Boolean = false
)

data class ShredReport(
    val filesDeleted: Int,
    val bytesFreed: Long
)

sealed interface ImportResult {
    data class Success(val file: EphemeralFile) : ImportResult
    data class Invalid(val reason: String) : ImportResult
}

/**
 * Manages strictly isolated, ephemeral temporary files inside private cacheDir.
 * - No permanent storage, no database, no public exposure.
 * - Validates file size and magic bytes before importing.
 * - Supports automatic TTL sweeping and one-tap workspace shredding.
 */
class EphemeralWorkspaceManager(private val context: Context) {

    companion object {
        const val WORKSPACE_DIR_NAME = "docugenius_ephemeral_workspace"
        const val MAX_FILE_SIZE_BYTES = 25L * 1024L * 1024L // 25 MB safety cap
    }

    val workspaceDir: File
        get() = File(context.cacheDir, WORKSPACE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    val exportsDir: File
        get() = File(workspaceDir, "exports").apply {
            if (!exists()) mkdirs()
        }

    val importsDir: File
        get() = File(workspaceDir, "imports").apply {
            if (!exists()) mkdirs()
        }

    suspend fun validateAndImportUri(
        uri: Uri,
        allowedKinds: Set<ValidatedFileKind>
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val rawName = queryDisplayName(uri) ?: "document_${System.currentTimeMillis()}"
            val sanitizedName = rawName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").take(96)
            val detectedMime = resolver.getType(uri).orEmpty().lowercase()

            val reportedSize = queryFileSize(uri)
            if (reportedSize != null && reportedSize <= 0L) {
                return@withContext ImportResult.Invalid("The selected file is empty.")
            }
            if (reportedSize != null && reportedSize > MAX_FILE_SIZE_BYTES) {
                return@withContext ImportResult.Invalid(
                    "File exceeds the 25 MB on-device processing safety limit."
                )
            }

            val ext = sanitizedName.substringAfterLast('.', "").lowercase()
            val tempFile = File(
                importsDir,
                "${UUID.randomUUID()}.${ext.ifBlank { "tmp" }}"
            )

            var totalBytes = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_FILE_SIZE_BYTES) {
                            tempFile.delete()
                            return@withContext ImportResult.Invalid(
                                "File exceeds the 25 MB processing safety limit."
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@withContext ImportResult.Invalid("Unable to open selected document.")

            if (totalBytes == 0L) {
                tempFile.delete()
                return@withContext ImportResult.Invalid("The selected file has zero bytes.")
            }

            // Magic-byte & structure validation
            val header = readHeaderBytes(tempFile, 64)
            val validatedKind = classifyAndVerifyMagicBytes(header, detectedMime, ext)
            if (validatedKind == null || validatedKind !in allowedKinds) {
                shredFile(tempFile)
                val expected = allowedKinds.joinToString(" / ") { it.label }
                return@withContext ImportResult.Invalid(
                    "Unsupported or corrupted file signature. Expected: $expected."
                )
            }

            val finalMime = when (validatedKind) {
                ValidatedFileKind.PDF -> "application/pdf"
                ValidatedFileKind.IMAGE -> detectedMime.ifBlank { "image/jpeg" }
                ValidatedFileKind.TEXT -> detectedMime.ifBlank { "text/plain" }
            }

            ImportResult.Success(
                EphemeralFile(
                    displayName = sanitizedName,
                    file = tempFile,
                    kind = validatedKind,
                    mimeType = finalMime,
                    sizeBytes = totalBytes,
                    isGeneratedOutput = false
                )
            )
        } catch (e: Exception) {
            ImportResult.Invalid(e.localizedMessage ?: "Failed to validate selected file.")
        }
    }

    suspend fun createTempExportFile(displayName: String, extension: String): File =
        withContext(Dispatchers.IO) {
            val safeBase = displayName
                .substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
                .take(64)
                .ifBlank { "docugenius_output" }
            val unique = UUID.randomUUID().toString().take(6)
            File(exportsDir, "${safeBase}_$unique.$extension")
        }

    suspend fun exportToUserUri(sourceFile: File, targetUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(sourceFile.exists() && sourceFile.isFile) {
                    "Temporary output file no longer exists. Please re-run the tool."
                }
                var written = 0L
                context.contentResolver.openOutputStream(targetUri, "w")?.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                        }
                        output.flush()
                    }
                } ?: error("Could not open destination file for saving.")
                written
            }
        }

    fun getShareableUri(file: File): Uri {
        val authority = "${context.packageName}.ephemeral.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    suspend fun sweepExpiredFiles(retentionMinutes: Int): ShredReport =
        withContext(Dispatchers.IO) {
            if (retentionMinutes <= 0) {
                return@withContext ShredReport(0, 0L)
            }
            val cutoff = System.currentTimeMillis() - (retentionMinutes * 60_000L)
            var deletedCount = 0
            var bytesFreed = 0L
            listAllTempFiles().forEach { file ->
                if (file.lastModified() < cutoff) {
                    val size = file.length()
                    if (shredFile(file)) {
                        deletedCount++
                        bytesFreed += size
                    }
                }
            }
            ShredReport(deletedCount, bytesFreed)
        }

    suspend fun clearAllWorkspaceFiles(): ShredReport = withContext(Dispatchers.IO) {
        var deletedCount = 0
        var bytesFreed = 0L
        listAllTempFiles().forEach { file ->
            val size = file.length()
            if (shredFile(file)) {
                deletedCount++
                bytesFreed += size
            }
        }
        ShredReport(deletedCount, bytesFreed)
    }

    suspend fun deleteSingleFile(file: File): Long = withContext(Dispatchers.IO) {
        val size = if (file.exists()) file.length() else 0L
        shredFile(file)
        size
    }

    fun listAllTempFiles(): List<File> {
        val root = workspaceDir
        if (!root.exists()) return emptyList()
        return root.walkTopDown().filter { it.isFile }.toList()
    }

    fun totalWorkspaceBytes(): Long = listAllTempFiles().sumOf { it.length() }

    /**
     * Overwrites the first block with zeroes before unlinking to minimize residual bytes in cache.
     */
    private fun shredFile(file: File): Boolean {
        if (!file.exists()) return false
        runCatching {
            val overwriteLen = minOf(file.length(), 64L * 1024L).toInt()
            if (overwriteLen > 0) {
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(0)
                    raf.write(ByteArray(overwriteLen))
                }
            }
        }
        return file.delete()
    }

    private fun readHeaderBytes(file: File, maxLen: Int): ByteArray {
        val buf = ByteArray(maxLen)
        FileInputStream(file).use { stream ->
            val read = stream.read(buf)
            return if (read > 0) buf.copyOf(read) else ByteArray(0)
        }
    }

    private fun classifyAndVerifyMagicBytes(
        header: ByteArray,
        mime: String,
        ext: String
    ): ValidatedFileKind? {
        if (header.isEmpty()) return null

        // PDF signature: %PDF-
        if (header.size >= 5 &&
            header[0] == 0x25.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x44.toByte() &&
            header[3] == 0x46.toByte() &&
            header[4] == 0x2D.toByte()
        ) {
            return ValidatedFileKind.PDF
        }

        // PNG signature: 89 50 4E 47 0D 0A 1A 0A
        val isPng = header.size >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()

        // JPEG signature: FF D8 FF
        val isJpeg = header.size >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()

        // WEBP signature: RIFF....WEBP
        val isWebp = header.size >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()

        // BMP signature: BM
        val isBmp = header.size >= 2 &&
            header[0] == 'B'.code.toByte() &&
            header[1] == 'M'.code.toByte()

        if (isPng || isJpeg || isWebp || isBmp) {
            return ValidatedFileKind.IMAGE
        }

        // Plain Text / Markdown / CSV / JSON / XML validation (reject binary control bytes)
        val textExtensions = setOf("txt", "md", "markdown", "csv", "json", "xml", "log", "yaml", "yml")
        val looksLikeTextMime = mime.startsWith("text/") ||
            mime.contains("json") ||
            mime.contains("csv") ||
            mime.contains("xml") ||
            ext in textExtensions

        if (looksLikeTextMime) {
            val hasNullByte = header.any { it == 0x00.toByte() }
            if (!hasNullByte) {
                return ValidatedFileKind.TEXT
            }
        }

        return null
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }

    private fun queryFileSize(uri: Uri): Long? {
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
            } else null
        }
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.2f MB", mb)
}
