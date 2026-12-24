package com.docusuite.conversion.archive

import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveProcessorTest {
    private val processor = ArchiveProcessor()

    @Test
    fun zipCreateInspectAndExtract_roundTripsSafely() {
        val dir = Files.createTempDirectory("arch_test").toFile()
        val outDir = Files.createTempDirectory("arch_out").toFile()
        try {
            val src = dir.resolve("hello.txt").apply { writeText("Hello Archive!") }
            val zipBytes = ByteArrayOutputStream().apply {
                processor.createZip(listOf("docs/hello.txt" to src), this)
            }.toByteArray()

            val inspected = processor.inspectZip(ByteArrayInputStream(zipBytes))
            assertEquals(1, inspected.size)
            assertEquals("docs/hello.txt", inspected.first().name)

            val extracted = processor.extractZipSafely(ByteArrayInputStream(zipBytes), outDir)
            assertEquals(1, extracted.size)
            assertEquals("Hello Archive!", extracted.first().readText())
        } finally {
            dir.deleteRecursively()
            outDir.deleteRecursively()
        }
    }

    @Test
    fun zipExtract_blocksMaliciousTraversalEntry() {
        val outDir = Files.createTempDirectory("arch_evil").toFile()
        try {
            val evilZip = ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zos ->
                    zos.putNextEntry(ZipEntry("../evil.txt"))
                    zos.write("pwned".toByteArray())
                    zos.closeEntry()
                }
            }.toByteArray()
            val ex = assertThrows(AppException::class.java) {
                processor.extractZipSafely(ByteArrayInputStream(evilZip), outDir)
            }
            assertEquals(ErrorCode.ARCHIVE_UNSAFE, ex.error.code)
        } finally {
            outDir.deleteRecursively()
        }
    }

    @Test
    fun gzipExtract_restoresContent() {
        val outDir = Files.createTempDirectory("gz_test").toFile()
        try {
            val gzBytes = ByteArrayOutputStream().apply {
                GZIPOutputStream(this).use { it.write("Compressed text!".toByteArray(Charsets.UTF_8)) }
            }.toByteArray()
            val out = processor.extractGzipSafely(ByteArrayInputStream(gzBytes), outDir.resolve("file.txt"))
            assertTrue(out.exists())
            assertEquals("Compressed text!", out.readText(Charsets.UTF_8))
        } finally {
            outDir.deleteRecursively()
        }
    }
}
