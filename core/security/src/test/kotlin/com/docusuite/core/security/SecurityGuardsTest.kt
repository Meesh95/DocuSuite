package com.docusuite.core.security

import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SecurityGuardsTest {

    @Test
    fun detector_identifiesCommonMagicBytes() {
        assertEquals(DetectedSignature.PDF, FileSignatureDetector.detect("%PDF-1.7\n".toByteArray()))
        assertEquals(DetectedSignature.JPEG, FileSignatureDetector.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals(DetectedSignature.PNG, FileSignatureDetector.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals(DetectedSignature.ZIP, FileSignatureDetector.detect(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertEquals(DetectedSignature.GZIP, FileSignatureDetector.detect(byteArrayOf(0x1F, 0x8B.toByte(), 0x08)))
        assertEquals(DetectedSignature.HTML, FileSignatureDetector.detect("<!DOCTYPE html><html></html>".toByteArray()))
        assertEquals(DetectedSignature.TEXT, FileSignatureDetector.detect("Hello world plain text".toByteArray()))
    }

    @Test
    fun archiveGuard_blocksZipSlipAndAbsolutePaths() {
        val dir = Files.createTempDirectory("guard_test").toFile()
        try {
            val guard = SafeArchiveGuard()
            val safe = guard.resolveSafeEntry(dir, "docs/report.pdf")
            assertTrue(safe.canonicalPath.startsWith(dir.canonicalPath))

            val traversal = assertThrows(AppException::class.java) {
                guard.resolveSafeEntry(dir, "../../etc/passwd")
            }
            assertEquals(ErrorCode.ARCHIVE_UNSAFE, traversal.error.code)

            val backslash = assertThrows(AppException::class.java) {
                guard.resolveSafeEntry(dir, "..\\..\\evil.sh")
            }
            assertEquals(ErrorCode.ARCHIVE_UNSAFE, backslash.error.code)

            val abs = assertThrows(AppException::class.java) {
                guard.resolveSafeEntry(dir, "/tmp/escape.txt")
            }
            assertEquals(ErrorCode.ARCHIVE_UNSAFE, abs.error.code)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun archiveGuard_blocksZipBombRatio() {
        val guard = SafeArchiveGuard()
        val ex = assertThrows(AppException::class.java) {
            guard.checkCompressionRatio(compressedBytes = 10_000L, uncompressedBytes = 5_000_000L)
        }
        assertEquals(ErrorCode.ARCHIVE_UNSAFE, ex.error.code)
    }

    @Test
    fun filenameSanitizer_cleansReservedAndIllegalChars() {
        assertEquals("CON_file.pdf", FilenameSanitizer.buildOutputFileName("CON", "PDF"))
        assertEquals("my_doc_v2.png", FilenameSanitizer.buildOutputFileName("my:doc/v2", ".PNG"))
        assertEquals("report.final", FilenameSanitizer.stripExtension("/path/report.final.pdf"))
        assertEquals("pdf", FilenameSanitizer.extractExtension("/path/report.final.pdf"))
    }
}
