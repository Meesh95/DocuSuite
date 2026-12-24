package com.docusuite.core.common

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure formatting helpers for file sizes, percentages, and durations.
 */
object Formatters {
    private val SIZE_UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < SIZE_UNITS.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        return if (value >= 100.0 || unitIndex == 0) {
            String.format(Locale.US, "%.0f %s", value, SIZE_UNITS[unitIndex])
        } else {
            String.format(Locale.US, "%.1f %s", value, SIZE_UNITS[unitIndex])
        }
    }

    /**
     * Returns percentage size reduction. Negative means the output is larger than input.
     */
    fun calculateSizeReductionPercent(originalBytes: Long, resultBytes: Long): Int {
        if (originalBytes <= 0L) return 0
        val delta = originalBytes - resultBytes
        return ((delta.toDouble() / originalBytes.toDouble()) * 100.0).roundToInt()
    }

    fun formatSizeChangeSummary(originalBytes: Long, resultBytes: Long): String {
        val pct = calculateSizeReductionPercent(originalBytes, resultBytes)
        return when {
            pct > 0 -> "Reduced by $pct%"
            pct < 0 -> "Increased by ${abs(pct)}%"
            else -> "No size change"
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs < 1000L) return "${durationMs.coerceAtLeast(0L)} ms"
        val seconds = durationMs / 1000.0
        return if (seconds < 60.0) {
            String.format(Locale.US, "%.1f s", seconds)
        } else {
            val mins = (durationMs / 60_000L)
            val secs = (durationMs % 60_000L) / 1000L
            "${mins}m ${secs}s"
        }
    }

    /**
     * Parses a 1-based page range specification like "1-3, 5, 7-9" into sorted unique 0-based indices.
     * Throws IllegalArgumentException for malformed tokens or out-of-bounds page numbers.
     */
    fun parsePageSelection(spec: String, totalPages: Int): List<Int> {
        require(totalPages > 0) { "Document has no pages" }
        val trimmed = spec.trim()
        if (trimmed.isEmpty()) return (0 until totalPages).toList()

        val result = linkedSetOf<Int>()
        for (rawToken in trimmed.split(',')) {
            val token = rawToken.trim()
            if (token.isEmpty()) continue
            if ('-' in token) {
                val parts = token.split('-')
                require(parts.size == 2) { "Invalid range: '$token'" }
                val start = parts[0].trim().toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid start page in '$token'")
                val end = parts[1].trim().toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid end page in '$token'")
                require(start in 1..totalPages && end in 1..totalPages && start <= end) {
                    "Page range '$token' is out of bounds (1..$totalPages)"
                }
                for (page in start..end) result.add(page - 1)
            } else {
                val page = token.toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid page number: '$token'")
                require(page in 1..totalPages) {
                    "Page $page is out of bounds (1..$totalPages)"
                }
                result.add(page - 1)
            }
        }
        require(result.isNotEmpty()) { "No valid pages selected" }
        return result.toList()
    }
}
