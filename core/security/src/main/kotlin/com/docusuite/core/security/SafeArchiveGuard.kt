package com.docusuite.core.security

import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import java.io.File

/**
 * Security guardrails against ZIP-Slip path traversal, ZIP bombs, and oversized extraction.
 */
data class ArchiveSafetyLimits(
    val maxEntries: Int = 5_000,
    val maxSingleEntryBytes: Long = 100L * 1024L * 1024L, // 100 MB
    val maxTotalExtractedBytes: Long = 250L * 1024L * 1024L, // 250 MB
    val maxCompressionRatio: Double = 100.0
)

class SafeArchiveGuard(
    val limits: ArchiveSafetyLimits = ArchiveSafetyLimits()
) {
    /**
     * Resolves an archive entry path safely inside [targetDir], throwing [AppException]
     * with [ErrorCode.ARCHIVE_UNSAFE] on traversal, null bytes, or prefix escape attempts.
     */
    fun resolveSafeEntry(targetDir: File, entryName: String): File {
        if (entryName.isBlank() || entryName.contains('\u0000')) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "Archive entry contains an invalid or empty path."
            )
        }
        // Normalize Windows-style backslashes before validating traversal tokens
        val normalized = entryName.replace('\\', '/')
        if (normalized.startsWith("/") || Regex("^[a-zA-Z]:/").containsMatchIn(normalized)) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "Archive entry attempted to write to an absolute path."
            )
        }
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "Archive entry attempted directory traversal outside destination."
            )
        }

        val canonicalTarget = targetDir.canonicalFile
        val resolved = File(canonicalTarget, normalized).canonicalFile
        val targetPrefix = canonicalTarget.path.let {
            if (it.endsWith(File.separator)) it else it + File.separator
        }
        if (resolved.path != canonicalTarget.path && !resolved.path.startsWith(targetPrefix)) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "Archive entry escapes the extraction directory."
            )
        }
        return resolved
    }

    fun checkEntryCount(currentCount: Int) {
        if (currentCount > limits.maxEntries) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "Archive exceeds the maximum allowed entry count (${limits.maxEntries})."
            )
        }
    }

    fun checkSingleEntryBytes(writtenBytes: Long) {
        if (writtenBytes > limits.maxSingleEntryBytes) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "An entry inside the archive exceeds the single-file safety limit."
            )
        }
    }

    fun checkTotalBytes(totalWrittenBytes: Long) {
        if (totalWrittenBytes > limits.maxTotalExtractedBytes) {
            throw AppException(
                ErrorCode.ARCHIVE_UNSAFE,
                "Archive exceeds the total extraction size safety limit."
            )
        }
    }

    fun checkCompressionRatio(compressedBytes: Long, uncompressedBytes: Long) {
        if (compressedBytes > 0L && uncompressedBytes > 1024L * 1024L) {
            val ratio = uncompressedBytes.toDouble() / compressedBytes.toDouble()
            if (ratio > limits.maxCompressionRatio) {
                throw AppException(
                    ErrorCode.ARCHIVE_UNSAFE,
                    "Archive appears to have an unsafe compression ratio (possible zip bomb)."
                )
            }
        }
    }
}

object FilenameSanitizer {
    private val ILLEGAL_CHARS = Regex("[\\\\/:*?\"<>|\\x00-\\x1F]")
    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun sanitizeBaseName(raw: String, fallback: String = "document"): String {
        val cleaned = raw
            .replace(ILLEGAL_CHARS, "_")
            .replace("..", "_")
            .trim(' ', '.', '_')
            .take(120)
        if (cleaned.isEmpty()) return fallback
        return if (cleaned.uppercase() in RESERVED_NAMES) "${cleaned}_file" else cleaned
    }

    fun buildOutputFileName(baseName: String, extension: String): String {
        val safeBase = sanitizeBaseName(baseName)
        val cleanExt = extension.trim().trimStart('.').lowercase()
            .filter { it.isLetterOrDigit() }
        return if (cleanExt.isEmpty()) safeBase else "$safeBase.$cleanExt"
    }

    fun stripExtension(fileName: String): String {
        val name = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    fun extractExtension(fileName: String): String {
        val name = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dot = name.lastIndexOf('.')
        return if (dot > 0 && dot < name.lastIndex) name.substring(dot + 1).lowercase() else ""
    }
}
