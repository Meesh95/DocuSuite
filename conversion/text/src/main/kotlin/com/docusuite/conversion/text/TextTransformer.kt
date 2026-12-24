package com.docusuite.conversion.text

/**
 * Pure Kotlin text, Markdown, and HTML converters preserving UTF-8 encoding and basic formatting.
 * Android-free for future Kotlin Multiplatform reuse.
 */
object TextTransformer {

    fun txtToHtml(text: String, title: String = "Document"): String {
        val escapedTitle = escapeHtml(title)
        val paragraphs = text
            .replace("\r\n", "\n")
            .split(Regex("\\n{2,}"))
            .filter { it.isNotEmpty() }
            .joinToString("\n") { para ->
                val body = escapeHtml(para).replace("\n", "<br>\n")
                "  <p>$body</p>"
            }
        return wrapHtmlDocument(escapedTitle, paragraphs)
    }

    fun htmlToTxt(html: String): String {
        var result = html
            // Strip script and style blocks completely
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
            // Strip HTML comments
            .replace(Regex("(?s)<!--.*?-->"), "")
            // Preserve structural line breaks
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h[1-6]|li|tr|blockquote|pre)>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
            .replace(Regex("(?i)</(td|th)>"), "\t")
            // Strip remaining tags
            .replace(Regex("<[^>]+>"), "")
        result = decodeHtmlEntities(result)
        return result
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun markdownToHtml(markdown: String, title: String = "Document"): String {
        val lines = markdown.replace("\r\n", "\n").lines()
        val body = StringBuilder()
        var inCodeBlock = false
        var inUl = false
        var inOl = false

        fun closeLists() {
            if (inUl) { body.append("</ul>\n"); inUl = false }
            if (inOl) { body.append("</ol>\n"); inOl = false }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                closeLists()
                if (!inCodeBlock) {
                    body.append("<pre><code>")
                    inCodeBlock = true
                } else {
                    body.append("</code></pre>\n")
                    inCodeBlock = false
                }
                continue
            }
            if (inCodeBlock) {
                body.append(escapeHtml(rawLine)).append('\n')
                continue
            }
            if (trimmed.isEmpty()) {
                closeLists()
                continue
            }
            if (trimmed.matches(Regex("^([-*_])\\1{2,}$"))) {
                closeLists()
                body.append("<hr>\n")
                continue
            }
            val headingMatch = Regex("^(#{1,6})\\s+(.+)$").matchEntire(trimmed)
            if (headingMatch != null) {
                closeLists()
                val level = headingMatch.groupValues[1].length
                body.append("<h$level>${formatInlineMarkdown(headingMatch.groupValues[2])}</h$level>\n")
                continue
            }
            if (trimmed.startsWith("> ")) {
                closeLists()
                body.append("<blockquote>${formatInlineMarkdown(trimmed.drop(2))}</blockquote>\n")
                continue
            }
            val ulMatch = Regex("^[-*+]\\s+(.+)$").matchEntire(trimmed)
            if (ulMatch != null) {
                if (inOl) { body.append("</ol>\n"); inOl = false }
                if (!inUl) { body.append("<ul>\n"); inUl = true }
                body.append("  <li>${formatInlineMarkdown(ulMatch.groupValues[1])}</li>\n")
                continue
            }
            val olMatch = Regex("^\\d+\\.\\s+(.+)$").matchEntire(trimmed)
            if (olMatch != null) {
                if (inUl) { body.append("</ul>\n"); inUl = false }
                if (!inOl) { body.append("<ol>\n"); inOl = true }
                body.append("  <li>${formatInlineMarkdown(olMatch.groupValues[1])}</li>\n")
                continue
            }
            closeLists()
            body.append("<p>${formatInlineMarkdown(trimmed)}</p>\n")
        }
        closeLists()
        if (inCodeBlock) body.append("</code></pre>\n")
        return wrapHtmlDocument(escapeHtml(title), body.toString().trimEnd())
    }

    fun markdownToTxt(markdown: String): String = htmlToTxt(markdownToHtml(markdown))

    private fun formatInlineMarkdown(raw: String): String {
        var s = escapeHtml(raw)
        s = s.replace(Regex("`([^`]+)`")) { "<code>${it.groupValues[1]}</code>" }
        s = s.replace(Regex("\\*\\*(.+?)\\*\\*")) { "<strong>${it.groupValues[1]}</strong>" }
        s = s.replace(Regex("__(.+?)__")) { "<strong>${it.groupValues[1]}</strong>" }
        s = s.replace(Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)")) { "<em>${it.groupValues[1]}</em>" }
        s = s.replace(Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)")) {
            "<a href=\"${it.groupValues[2]}\">${it.groupValues[1]}</a>"
        }
        return s
    }

    fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun decodeHtmlEntities(text: String): String = text
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
        .replace(Regex("&#(\\d+);")) { match ->
            match.groupValues[1].toIntOrNull()
                ?.takeIf { it in 1..0x10FFFF }
                ?.let { String(Character.toChars(it)) } ?: match.value
        }

    private fun wrapHtmlDocument(escapedTitle: String, body: String): String = buildString {
        appendLine("<!DOCTYPE html>")
        appendLine("<html lang=\"en\">")
        appendLine("<head>")
        appendLine("  <meta charset=\"UTF-8\">")
        appendLine("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
        appendLine("  <title>$escapedTitle</title>")
        appendLine("  <style>")
        appendLine("    body { font-family: system-ui, -apple-system, sans-serif; line-height: 1.6; max-width: 780px; margin: 24px auto; padding: 0 16px; color: #1b1f23; }")
        appendLine("    pre { background: #f4f6f8; padding: 12px; border-radius: 6px; overflow-x: auto; }")
        appendLine("    code { font-family: monospace; background: #f4f6f8; padding: 1px 4px; border-radius: 4px; }")
        appendLine("    blockquote { border-left: 3px solid #2563eb; margin: 12px 0; padding: 4px 12px; color: #4b5563; }")
        appendLine("    table { border-collapse: collapse; width: 100%; }")
        appendLine("    th, td { border: 1px solid #d1d5db; padding: 6px 8px; text-align: left; }")
        appendLine("  </style>")
        appendLine("</head>")
        appendLine("<body>")
        appendLine(body)
        appendLine("</body>")
        appendLine("</html>")
    }
}
