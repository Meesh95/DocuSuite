package com.docusuite.conversion.archive

import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.security.SafeArchiveGuard
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ArchiveEntryInfo(
    val name: String,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val isDirectory: Boolean
)

/**
 * Security-hardened archive inspection, extraction, and creation (ZIP, GZIP, TAR).
 * Protects against ZIP Slip path traversal, oversized files, entry floods, and ZIP bombs.
 */
class ArchiveProcessor(
    private val guard: SafeArchiveGuard = SafeArchiveGuard()
) {

    fun inspectZip(input: InputStream): List<ArchiveEntryInfo> {
        val entries = mutableListOf<ArchiveEntryInfo>()
        ZipInputStream(BufferedInputStream(input)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                guard.checkEntryCount(entries.size + 1)
                entries.add(
                    ArchiveEntryInfo(
                        name = entry.name,
                        compressedSize = entry.compressedSize.coerceAtLeast(-1L),
                        uncompressedSize = entry.size.coerceAtLeast(-1L),
                        isDirectory = entry.isDirectory
                    )
                )
                zis.closeEntry()
            }
        }
        return entries
    }

    fun extractZipSafely(input: InputStream, targetDir: File): List<File> {
        targetDir.mkdirs()
        val extracted = mutableListOf<File>()
        var entryCount = 0
        var totalWritten = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(BufferedInputStream(input)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                guard.checkEntryCount(entryCount)
                val dest = guard.resolveSafeEntry(targetDir, entry.name)
                if (entry.isDirectory) {
                    dest.mkdirs()
                } else {
                    dest.parentFile?.mkdirs()
                    var entryWritten = 0L
                    BufferedOutputStream(FileOutputStream(dest)).use { out ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryWritten += read
                            totalWritten += read
                            guard.checkSingleEntryBytes(entryWritten)
                            guard.checkTotalBytes(totalWritten)
                            guard.checkCompressionRatio(entry.compressedSize, entryWritten)
                            out.write(buffer, 0, read)
                        }
                    }
                    extracted.add(dest)
                }
                zis.closeEntry()
            }
        }
        return extracted
    }

    fun createZip(files: List<Pair<String, File>>, output: OutputStream) {
        ZipOutputStream(BufferedOutputStream(output)).use { zos ->
            val buffer = ByteArray(8192)
            val usedNames = mutableSetOf<String>()
            for ((rawName, file) in files) {
                if (!file.exists() || !file.isFile) continue
                var safeName = rawName.replace('\\', '/').trimStart('/').replace("..", "_")
                if (safeName.isBlank()) safeName = file.name
                var uniqueName = safeName
                var suffix = 1
                while (!usedNames.add(uniqueName)) {
                    val dot = safeName.lastIndexOf('.')
                    uniqueName = if (dot > 0) {
                        "${safeName.substring(0, dot)} ($suffix)${safeName.substring(dot)}"
                    } else {
                        "$safeName ($suffix)"
                    }
                    suffix++
                }
                zos.putNextEntry(ZipEntry(uniqueName))
                FileInputStream(file).use { fis ->
                    while (true) {
                        val read = fis.read(buffer)
                        if (read <= 0) break
                        zos.write(buffer, 0, read)
                    }
                }
                zos.closeEntry()
            }
        }
    }

    fun extractGzipSafely(input: InputStream, outputFile: File): File {
        outputFile.parentFile?.mkdirs()
        var totalWritten = 0L
        val buffer = ByteArray(8192)
        GZIPInputStream(BufferedInputStream(input)).use { gzis ->
            BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
                while (true) {
                    val read = gzis.read(buffer)
                    if (read <= 0) break
                    totalWritten += read
                    guard.checkSingleEntryBytes(totalWritten)
                    guard.checkTotalBytes(totalWritten)
                    out.write(buffer, 0, read)
                }
            }
        }
        return outputFile
    }

    fun inspectTar(input: InputStream): List<ArchiveEntryInfo> {
        val entries = mutableListOf<ArchiveEntryInfo>()
        val bis = BufferedInputStream(input)
        val header = ByteArray(512)
        while (true) {
            val read = readFully(bis, header)
            if (read == 0 || header.all { it == 0.toByte() }) break
            if (read < 512) throw AppException(ErrorCode.INVALID_FILE, "Truncated TAR header.")
            guard.checkEntryCount(entries.size + 1)
            val name = parseTarString(header, 0, 100)
            val prefix = parseTarString(header, 345, 155)
            val fullName = if (prefix.isNotEmpty()) "$prefix/$name" else name
            val size = parseTarOctal(header, 124, 12)
            val typeFlag = header[156].toInt().toChar()
            val isDir = typeFlag == '5'
            entries.add(ArchiveEntryInfo(fullName, size, size, isDir))
            skipTarPayload(bis, size)
        }
        return entries
    }

    fun extractTarSafely(input: InputStream, targetDir: File): List<File> {
        targetDir.mkdirs()
        val extracted = mutableListOf<File>()
        val bis = BufferedInputStream(input)
        val header = ByteArray(512)
        val buffer = ByteArray(8192)
        var entryCount = 0
        var totalWritten = 0L

        while (true) {
            val read = readFully(bis, header)
            if (read == 0 || header.all { it == 0.toByte() }) break
            if (read < 512) throw AppException(ErrorCode.INVALID_FILE, "Truncated TAR header.")
            entryCount++
            guard.checkEntryCount(entryCount)
            val name = parseTarString(header, 0, 100)
            val prefix = parseTarString(header, 345, 155)
            val fullName = if (prefix.isNotEmpty()) "$prefix/$name" else name
            val size = parseTarOctal(header, 124, 12)
            val typeFlag = header[156].toInt().toChar()

            guard.checkSingleEntryBytes(size)
            val dest = guard.resolveSafeEntry(targetDir, fullName)
            when (typeFlag) {
                '5' -> dest.mkdirs()
                '0', '\u0000' -> {
                    dest.parentFile?.mkdirs()
                    var remaining = size
                    BufferedOutputStream(FileOutputStream(dest)).use { out ->
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                            val n = bis.read(buffer, 0, toRead)
                            if (n <= 0) throw AppException(ErrorCode.INVALID_FILE, "Unexpected end of TAR file.")
                            totalWritten += n
                            guard.checkTotalBytes(totalWritten)
                            out.write(buffer, 0, n)
                            remaining -= n
                        }
                    }
                    extracted.add(dest)
                }
                else -> {
                    // Safely skip symlinks/special device entries instead of creating unsafe filesystem links
                    skipBytesExact(bis, size)
                }
            }
            val padding = (512L - (size % 512L)) % 512L
            if (padding > 0L) skipBytesExact(bis, padding)
        }
        return extracted
    }

    private fun readFully(input: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val n = input.read(dest, total, dest.size - total)
            if (n <= 0) return total
            total += n
        }
        return total
    }

    private fun skipTarPayload(input: InputStream, size: Long) {
        val padding = (512L - (size % 512L)) % 512L
        skipBytesExact(input, size + padding)
    }

    private fun skipBytesExact(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (input.read() == -1) break
                remaining--
            }
        }
    }

    private fun parseTarString(buf: ByteArray, offset: Int, length: Int): String {
        var end = offset
        while (end < offset + length && buf[end] != 0.toByte()) end++
        return String(buf, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun parseTarOctal(buf: ByteArray, offset: Int, length: Int): Long {
        val str = parseTarString(buf, offset, length).trim()
        if (str.isEmpty()) return 0L
        return str.toLongOrNull(8)
            ?: throw AppException(ErrorCode.INVALID_FILE, "Invalid TAR entry size field.")
    }
}
