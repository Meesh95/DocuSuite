package com.docusuite.domain.util

import kotlin.math.ceil

data class TextStats(
    val characters: Int,
    val charactersNoSpaces: Int,
    val words: Int,
    val lines: Int,
    val paragraphs: Int,
    val sentences: Int,
    val estimatedReadMinutes: Int
)

enum class DiffType { SAME, ADDED, REMOVED }

data class DiffLine(
    val type: DiffType,
    val text: String,
    val leftLineNumber: Int?,
    val rightLineNumber: Int?
)

/**
 * Pure Kotlin text statistics and LCS-based line comparison utilities.
 */
object TextUtilities {
    fun analyze(text: String): TextStats {
        if (text.isEmpty()) {
            return TextStats(0, 0, 0, 0, 0, 0, 0)
        }
        val chars = text.length
        val charsNoSpaces = text.count { !it.isWhitespace() }
        val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        val lines = text.split('\n').size
        val paragraphs = text.split(Regex("(?:\\r?\\n){2,}")).count { it.isNotBlank() }
        val sentences = Regex("[.!?]+(?:\\s|$)").findAll(text.trim()).count()
            .let { if (it == 0 && words > 0) 1 else it }
        val readMinutes = if (words == 0) 0 else ceil(words / 200.0).toInt()
        return TextStats(
            characters = chars,
            charactersNoSpaces = charsNoSpaces,
            words = words,
            lines = lines,
            paragraphs = paragraphs,
            sentences = sentences,
            estimatedReadMinutes = readMinutes
        )
    }

    /**
     * Computes line-level diff using Longest Common Subsequence (bounded for mobile safety).
     */
    fun diffLines(left: String, right: String, maxLines: Int = 500): List<DiffLine> {
        val a = left.replace("\r\n", "\n").split('\n').take(maxLines)
        val b = right.replace("\r\n", "\n").split('\n').take(maxLines)
        val m = a.size
        val n = b.size

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    result.add(DiffLine(DiffType.SAME, a[i], i + 1, j + 1))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffType.REMOVED, a[i], i + 1, null))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffType.ADDED, b[j], null, j + 1))
                    j++
                }
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffType.REMOVED, a[i], i + 1, null))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffType.ADDED, b[j], null, j + 1))
            j++
        }
        return result
    }
}
