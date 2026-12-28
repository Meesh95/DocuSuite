package com.docusuite.core.file

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.security.DetectedSignature
import com.docusuite.core.security.FileSignatureDetector
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.OutputArtifact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

data class InspectedFile(
    val uri: String,
    val displayName: String,
    val extension: String,
    val declaredMimeType: String,
    val sizeBytes: Long,
    val signature: DetectedSignature,
    val resolvedFormat: FileFormat,
    val extensionMismatch: Boolean
)

/**
 * Safely inspects user-selected SAF URIs using ContentResolver and magic-byte sniffing.
 */
class SafFileInspector(private val context: Context) {

    fun isUriAccessible(uriString: String): Boolean = runCatching {
        val uri = Uri.parse(uriString)
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)

    suspend fun inspect(uriString: String): InspectedFile = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val resolver = context.contentResolver

        var displayName = "document"
        var sizeBytes = -1L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
        }.onFailure { err ->
            throw AppException(ErrorCode.FILE_ACCESS_DENIED, cause = err)
        }

        val declaredMime = resolver.getType(uri) ?: "application/octet-stream"
        val ext = FilenameSanitizer.extractExtension(displayName)
        val header = ByteArray(FileSignatureDetector.HEADER_SAMPLE_SIZE)
        val readCount = try {
            resolver.openInputStream(uri)?.use { it.read(header) }
                ?: throw AppException(ErrorCode.FILE_NOT_FOUND)
        } catch (se: SecurityException) {
            throw AppException(ErrorCode.FILE_ACCESS_DENIED, cause = se)
        }

        val signature = if (readCount > 0) FileSignatureDetector.detect(header, readCount) else DetectedSignature.UNKNOWN
        val formatFromExt = FileFormat.fromExtension(ext)
        val formatFromMime = FileFormat.fromMimeType(declaredMime)
        val formatFromSig = resolveFormatFromSignature(signature, formatFromExt)

        val resolvedFormat = when {
            formatFromSig != FileFormat.UNKNOWN -> formatFromSig
            formatFromExt != FileFormat.UNKNOWN -> formatFromExt
            else -> formatFromMime
        }

        val mismatch = formatFromExt != FileFormat.UNKNOWN &&
            signature != DetectedSignature.UNKNOWN &&
            !isSignatureCompatibleWithFormat(signature, formatFromExt)

        InspectedFile(
            uri = uriString,
            displayName = displayName,
            extension = ext,
            declaredMimeType = declaredMime,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            signature = signature,
            resolvedFormat = resolvedFormat,
            extensionMismatch = mismatch
        )
    }

    fun openInputStream(uriString: String): InputStream {
        val uri = Uri.parse(uriString)
        return try {
            context.contentResolver.openInputStream(uri)
                ?: throw AppException(ErrorCode.FILE_NOT_FOUND)
        } catch (se: SecurityException) {
            throw AppException(ErrorCode.FILE_ACCESS_DENIED, cause = se)
        }
    }

    fun copyUriToTempFile(uriString: String, target: File): File {
        target.parentFile?.mkdirs()
        openInputStream(uriString).use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 16 * 1024)
            }
        }
        return target
    }

    private fun resolveFormatFromSignature(sig: DetectedSignature, hint: FileFormat): FileFormat = when (sig) {
        DetectedSignature.PDF -> FileFormat.PDF
        DetectedSignature.JPEG -> FileFormat.JPG
        DetectedSignature.PNG -> FileFormat.PNG
        DetectedSignature.WEBP -> FileFormat.WEBP
        DetectedSignature.BMP -> FileFormat.BMP
        DetectedSignature.GIF -> FileFormat.GIF
        DetectedSignature.TIFF -> FileFormat.TIFF
        DetectedSignature.HEIC -> FileFormat.HEIC
        DetectedSignature.GZIP -> FileFormat.GZIP
        DetectedSignature.TAR -> FileFormat.TAR
        DetectedSignature.HTML -> FileFormat.HTML
        DetectedSignature.ZIP -> when (hint) {
            FileFormat.DOCX, FileFormat.XLSX, FileFormat.PPTX, FileFormat.ZIP -> hint
            else -> FileFormat.ZIP
        }
        DetectedSignature.OLE2 -> when (hint) {
            FileFormat.DOC, FileFormat.XLS, FileFormat.PPT -> hint
            else -> FileFormat.DOC
        }
        DetectedSignature.TEXT -> when (hint) {
            FileFormat.MARKDOWN, FileFormat.CSV, FileFormat.HTML, FileFormat.TXT -> hint
            else -> FileFormat.TXT
        }
        DetectedSignature.UNKNOWN -> FileFormat.UNKNOWN
    }

    private fun isSignatureCompatibleWithFormat(sig: DetectedSignature, fmt: FileFormat): Boolean = when (fmt) {
        FileFormat.PDF -> sig == DetectedSignature.PDF
        FileFormat.JPG -> sig == DetectedSignature.JPEG
        FileFormat.PNG -> sig == DetectedSignature.PNG
        FileFormat.WEBP -> sig == DetectedSignature.WEBP
        FileFormat.BMP -> sig == DetectedSignature.BMP
        FileFormat.GIF -> sig == DetectedSignature.GIF
        FileFormat.TIFF -> sig == DetectedSignature.TIFF
        FileFormat.HEIC -> sig == DetectedSignature.HEIC
        FileFormat.DOCX, FileFormat.XLSX, FileFormat.PPTX, FileFormat.ZIP -> sig == DetectedSignature.ZIP
        FileFormat.DOC, FileFormat.XLS, FileFormat.PPT -> sig == DetectedSignature.OLE2
        FileFormat.GZIP -> sig == DetectedSignature.GZIP
        FileFormat.TAR -> sig == DetectedSignature.TAR
        FileFormat.HTML -> sig == DetectedSignature.HTML || sig == DetectedSignature.TEXT
        FileFormat.TXT, FileFormat.MARKDOWN, FileFormat.CSV, FileFormat.RTF -> sig == DetectedSignature.TEXT || sig == DetectedSignature.HTML
        FileFormat.UNKNOWN -> true
    }
}

/**
 * Manages temporary processing directories safely inside app cache.
 */
class TempFileManager(private val context: Context) {
    private val rootDir: File get() = File(context.cacheDir, "docusuite_tmp")

    fun createJobDir(jobId: String): File {
        val dir = File(rootDir, FilenameSanitizer.sanitizeBaseName(jobId, "job"))
        dir.mkdirs()
        return dir
    }

    fun deleteJobDir(jobId: String) {
        runCatching {
            val dir = File(rootDir, FilenameSanitizer.sanitizeBaseName(jobId, "job"))
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    fun sweepStaleFiles(maxAgeMs: Long = 24L * 60L * 60L * 1000L): Long {
        var reclaimed = 0L
        val now = System.currentTimeMillis()
        if (!rootDir.exists()) return 0L
        rootDir.listFiles()?.forEach { child ->
            if (now - child.lastModified() > maxAgeMs) {
                reclaimed += dirSizeBytes(child)
                runCatching { child.deleteRecursively() }
            }
        }
        return reclaimed
    }

    fun clearAllCache(): Long {
        val bytes = dirSizeBytes(rootDir)
        runCatching { rootDir.deleteRecursively() }
        return bytes
    }

    fun currentCacheBytes(): Long = dirSizeBytes(rootDir)

    private fun dirSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}

/**
 * Checks free internal storage headroom before starting conversions.
 */
class StorageChecker(private val context: Context) {
    fun availableBytes(): Long = runCatching {
        val stat = StatFs(context.filesDir.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    fun ensureHeadroom(requiredBytes: Long, safetyMarginBytes: Long = 10L * 1024L * 1024L) {
        val free = availableBytes()
        if (free > 0L && free < requiredBytes + safetyMarginBytes) {
            throw AppException(ErrorCode.STORAGE_INSUFFICIENT)
        }
    }
}

/**
 * Saves validated output files to user-selected SAF directory or app-managed Documents folder.
 * Never overwrites original user files.
 */
class OutputSaver(private val context: Context) {

    fun defaultOutputDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        return File(base, "DocuSuite").apply { mkdirs() }
    }

    suspend fun saveFile(
        tempOutput: File,
        desiredFileName: String,
        mimeType: String,
        destinationTreeUri: String? = null
    ): OutputArtifact = withContext(Dispatchers.IO) {
        if (!tempOutput.exists() || tempOutput.length() <= 0L) {
            throw AppException(ErrorCode.OUTPUT_VALIDATION_FAILED)
        }

        val safeName = ensureSafeName(desiredFileName)
        if (!destinationTreeUri.isNullOrBlank()) {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(destinationTreeUri))
                ?: throw AppException(ErrorCode.FILE_ACCESS_DENIED, "Unable to access selected output folder.")
            val doc = tree.createFile(mimeType, safeName)
                ?: throw AppException(ErrorCode.FILE_ACCESS_DENIED, "Could not create output file in selected folder.")
            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                FileInputStream(tempOutput).use { inp -> inp.copyTo(out, 16 * 1024) }
            } ?: throw AppException(ErrorCode.FILE_ACCESS_DENIED)
            OutputArtifact(
                uri = doc.uri.toString(),
                fileName = doc.name ?: safeName,
                mimeType = mimeType,
                sizeBytes = tempOutput.length()
            )
        } else {
            val dir = defaultOutputDirectory()
            val target = resolveUniqueFile(dir, safeName)
            FileInputStream(tempOutput).use { inp ->
                FileOutputStream(target).use { out -> inp.copyTo(out, 16 * 1024) }
            }
            OutputArtifact(
                uri = Uri.fromFile(target).toString(),
                fileName = target.name,
                mimeType = mimeType,
                sizeBytes = target.length()
            )
        }
    }

    /**
     * Converts an app-managed file:// URI to a FileProvider content:// URI so Android 7+
     * share intents never throw FileUriExposedException.
     */
    fun toShareableUri(uriString: String): Uri {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val path = uri.path ?: return uri
            val file = File(path)
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrDefault(uri)
        }
        return uri
    }

    fun deleteIfAppManaged(uriString: String): Boolean = runCatching {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val f = File(uri.path ?: return false)
            val appRoot = defaultOutputDirectory().canonicalPath
            if (f.canonicalPath.startsWith(appRoot)) {
                return f.delete()
            }
        }
        false
    }.getOrDefault(false)

    private fun ensureSafeName(raw: String): String {
        val ext = FilenameSanitizer.extractExtension(raw)
        val base = FilenameSanitizer.stripExtension(raw)
        return FilenameSanitizer.buildOutputFileName(base, ext)
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val ext = FilenameSanitizer.extractExtension(fileName)
        val base = FilenameSanitizer.stripExtension(fileName)
        var counter = 1
        while (candidate.exists()) {
            val numbered = if (ext.isNotEmpty()) "$base ($counter).$ext" else "$base ($counter)"
            candidate = File(dir, numbered)
            counter++
        }
        return candidate
    }
}
