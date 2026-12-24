package com.docusuite.domain

import com.docusuite.core.error.ErrorCode
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.usecase.ValidateConversionRequestUseCase
import com.docusuite.domain.util.DiffType
import com.docusuite.domain.util.TextUtilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {
    private val validator = ValidateConversionRequestUseCase()

    @Test
    fun validator_acceptsValidRequestAndRejectsInvalidParams() {
        val valid = ConversionRequest(
            jobId = "j1",
            sourceUris = listOf("content://doc/1"),
            sourceFileNames = listOf("a.pdf"),
            sourceFormat = FileFormat.PDF,
            targetFormat = FileFormat.JPG,
            outputBaseName = "page",
            options = ConversionOptions(quality = 85, dpi = 150)
        )
        assertNull(validator(valid))

        val badQuality = valid.copy(options = ConversionOptions(quality = 150))
        assertEquals(ErrorCode.INVALID_PARAMETERS, validator(badQuality)?.code)

        val emptySrc = valid.copy(sourceUris = emptyList())
        assertEquals(ErrorCode.FILE_NOT_FOUND, validator(emptySrc)?.code)

        val unknownFmt = valid.copy(sourceFormat = FileFormat.UNKNOWN)
        assertNotNull(validator(unknownFmt))
    }

    @Test
    fun textUtilities_countsWordsLinesAndDiffs() {
        val stats = TextUtilities.analyze("Hello world!\n\nSecond paragraph here.")
        assertEquals(5, stats.words)
        assertEquals(3, stats.lines)
        assertEquals(2, stats.paragraphs)
        assertEquals(1, stats.estimatedReadMinutes)

        val diff = TextUtilities.diffLines("a\nb\nc", "a\nx\nc")
        assertTrue(diff.any { it.type == DiffType.REMOVED && it.text == "b" })
        assertTrue(diff.any { it.type == DiffType.ADDED && it.text == "x" })
        assertTrue(diff.any { it.type == DiffType.SAME && it.text == "a" })
    }
}
