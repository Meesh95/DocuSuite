package com.docusuite.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FormattersTest {
    @Test
    fun formatBytes_scalesUnits() {
        assertEquals("0 B", Formatters.formatBytes(0))
        assertEquals("512 B", Formatters.formatBytes(512))
        assertEquals("1.0 KB", Formatters.formatBytes(1024))
        assertEquals("2.5 MB", Formatters.formatBytes((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun sizeReduction_reportsHonestIncreaseAndDecrease() {
        assertEquals(50, Formatters.calculateSizeReductionPercent(1000, 500))
        assertEquals("Reduced by 50%", Formatters.formatSizeChangeSummary(1000, 500))
        assertEquals("Increased by 20%", Formatters.formatSizeChangeSummary(1000, 1200))
        assertEquals("No size change", Formatters.formatSizeChangeSummary(1000, 1000))
    }

    @Test
    fun parsePageSelection_parsesAndDeduplicates() {
        assertEquals(listOf(0, 1, 2, 4, 6), Formatters.parsePageSelection("1-3, 5, 7, 2", 10))
        assertEquals(listOf(0, 1, 2), Formatters.parsePageSelection("", 3))
    }

    @Test
    fun parsePageSelection_rejectsOutOfBoundsAndMalformed() {
        assertThrows(IllegalArgumentException::class.java) {
            Formatters.parsePageSelection("1-12", 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Formatters.parsePageSelection("5-2", 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Formatters.parsePageSelection("abc", 10)
        }
    }
}
