package com.docusuite.conversion.office

import com.docusuite.conversion.text.TextTransformer
import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.security.SafeArchiveGuard
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Genuine offline OOXML (DOCX / XLSX / PPTX) extractor using safe ZIP & XXE-hardened XML parsing.
 * Does NOT claim full Microsoft Office layout rendering — high-fidelity Office-to-PDF requires an
 * external rendering engine (see [ExternalOfficeRenderAdapter]).
 */
class OfficeDocumentExtractor(
    private val guard: SafeArchiveGuard = SafeArchiveGuard()
) {

    fun docxToText(input: InputStream): String {
        val entries = readZipEntries(input, setOf("word/document.xml"))
        val docBytes = entries["word/document.xml"]
            ?: throw AppException(ErrorCode.INVALID_FILE, "Not a valid DOCX file (missing document.xml).")
        val doc = parseXmlSafely(docBytes)
        val paragraphs = mutableListOf<String>()
        val nodes = doc.getElementsByTagNameNS("*", "p")
        for (i in 0 until nodes.length) {
            val pNode = nodes.item(i)
            val sb = StringBuilder()
            collectWordRuns(pNode, sb)
            val line = sb.toString()
            if (line.isNotEmpty()) paragraphs.add(line)
        }
        return paragraphs.joinToString("\n\n")
    }

    fun docxToHtml(input: InputStream, title: String = "Document"): String =
        TextTransformer.txtToHtml(docxToText(input), title)

    fun xlsxToCsv(input: InputStream, sheetIndex: Int = 1): String {
        val rows = readXlsxSheetRows(input, sheetIndex)
        return rows.joinToString("\n") { row ->
            row.joinToString(",") { escapeCsv(it) }
        }
    }

    fun xlsxToHtml(input: InputStream, title: String = "Spreadsheet", sheetIndex: Int = 1): String {
        val rows = readXlsxSheetRows(input, sheetIndex)
        val body = buildString {
            appendLine("<table>")
            for ((idx, row) in rows.withIndex()) {
                val tag = if (idx == 0) "th" else "td"
                append("  <tr>")
                for (cell in row) {
                    append("<$tag>${TextTransformer.escapeHtml(cell)}</$tag>")
                }
                appendLine("</tr>")
            }
            appendLine("</table>")
        }
        return buildString {
            appendLine("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">")
            appendLine("<title>${TextTransformer.escapeHtml(title)}</title>")
            appendLine("<style>body{font-family:sans-serif;padding:16px}table{border-collapse:collapse;width:100%}th,td{border:1px solid #d1d5db;padding:6px 8px;text-align:left}th{background:#f3f4f6}</style>")
            appendLine("</head><body>")
            append(body)
            appendLine("</body></html>")
        }
    }

    fun pptxToText(input: InputStream): String {
        val zipEntries = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zis ->
            var count = 0
            var totalBytes = 0L
            while (true) {
                val entry = zis.nextEntry ?: break
                count++
                guard.checkEntryCount(count)
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && Regex("^ppt/slides/slide\\d+\\.xml$").matches(name)) {
                    val data = readLimitedBytes(zis, totalBytes)
                    totalBytes += data.size
                    zipEntries[name] = data
                }
                zis.closeEntry()
            }
        }
        if (zipEntries.isEmpty()) {
            throw AppException(ErrorCode.INVALID_FILE, "Not a valid PPTX file (no slides found).")
        }
        val ordered = zipEntries.entries.sortedBy {
            Regex("slide(\\d+)\\.xml$").find(it.key)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE
        }
        return ordered.mapIndexed { idx, (_, bytes) ->
            val doc = parseXmlSafely(bytes)
            val texts = mutableListOf<String>()
            val nodes = doc.getElementsByTagNameNS("*", "t")
            for (i in 0 until nodes.length) {
                val t = nodes.item(i).textContent?.trim()
                if (!t.isNullOrEmpty()) texts.add(t)
            }
            "--- Slide ${idx + 1} ---\n" + texts.joinToString("\n")
        }.joinToString("\n\n")
    }

    private fun readXlsxSheetRows(input: InputStream, sheetIndex: Int): List<List<String>> {
        val sheetName = "xl/worksheets/sheet$sheetIndex.xml"
        val entries = readZipEntries(input, setOf("xl/sharedStrings.xml", sheetName))
        val sheetBytes = entries[sheetName]
            ?: throw AppException(ErrorCode.INVALID_FILE, "Spreadsheet sheet $sheetIndex not found in XLSX file.")
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()

        val doc = parseXmlSafely(sheetBytes)
        val rowNodes = doc.getElementsByTagNameNS("*", "row")
        val rows = mutableListOf<List<String>>()
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cellNodes = rowEl.getElementsByTagNameNS("*", "c")
            val cells = mutableMapOf<Int, String>()
            var maxCol = -1
            for (j in 0 until cellNodes.length) {
                val cellEl = cellNodes.item(j) as? Element ?: continue
                val ref = cellEl.getAttribute("r")
                val colIdx = columnRefToIndex(ref).takeIf { it >= 0 } ?: j
                val type = cellEl.getAttribute("t")
                val value = when (type) {
                    "s" -> {
                        val idx = firstChildText(cellEl, "v")?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> firstChildText(cellEl, "t") ?: ""
                    "b" -> if (firstChildText(cellEl, "v") == "1") "TRUE" else "FALSE"
                    else -> firstChildText(cellEl, "v") ?: ""
                }
                cells[colIdx] = value
                if (colIdx > maxCol) maxCol = colIdx
            }
            if (maxCol >= 0) {
                rows.add((0..maxCol).map { cells[it] ?: "" })
            }
        }
        return rows
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = parseXmlSafely(bytes)
        val siNodes = doc.getElementsByTagNameNS("*", "si")
        val list = mutableListOf<String>()
        for (i in 0 until siNodes.length) {
            val sb = StringBuilder()
            collectTextNodes(siNodes.item(i), "t", sb)
            list.add(sb.toString())
        }
        return list
    }

    private fun collectWordRuns(node: Node, out: StringBuilder) {
        if (node.nodeType == Node.ELEMENT_NODE) {
            when (node.localName) {
                "t" -> out.append(node.textContent ?: "")
                "tab" -> out.append('\t')
                "br", "cr" -> out.append('\n')
                else -> {
                    val children = node.childNodes
                    for (i in 0 until children.length) collectWordRuns(children.item(i), out)
                }
            }
        }
    }

    private fun collectTextNodes(node: Node, targetLocalName: String, out: StringBuilder) {
        if (node.nodeType == Node.ELEMENT_NODE) {
            if (node.localName == targetLocalName) {
                out.append(node.textContent ?: "")
            } else {
                val children = node.childNodes
                for (i in 0 until children.length) collectTextNodes(children.item(i), targetLocalName, out)
            }
        }
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        val nodes = parent.getElementsByTagNameNS("*", localName)
        return if (nodes.length > 0) nodes.item(0).textContent else null
    }

    private fun columnRefToIndex(cellRef: String): Int {
        val letters = cellRef.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return -1
        var index = 0
        for (c in letters) {
            index = index * 26 + (c - 'A' + 1)
        }
        return index - 1
    }

    private fun escapeCsv(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun readZipEntries(input: InputStream, wanted: Set<String>): Map<String, ByteArray> {
        val out = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zis ->
            var count = 0
            var totalBytes = 0L
            while (true) {
                val entry = zis.nextEntry ?: break
                count++
                guard.checkEntryCount(count)
                val normalized = entry.name.replace('\\', '/')
                if (!entry.isDirectory && normalized in wanted) {
                    val data = readLimitedBytes(zis, totalBytes)
                    totalBytes += data.size
                    out[normalized] = data
                }
                zis.closeEntry()
            }
        }
        return out
    }

    private fun readLimitedBytes(input: InputStream, alreadyRead: Long): ByteArray {
        val buffer = ByteArray(8192)
        val baos = ByteArrayOutputStream()
        var entryBytes = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            entryBytes += read
            guard.checkSingleEntryBytes(entryBytes)
            guard.checkTotalBytes(alreadyRead + entryBytes)
            baos.write(buffer, 0, read)
        }
        return baos.toByteArray()
    }

    /**
     * XXE-hardened XML parser disabling DTDs, external entities, and network fetches.
     */
    private fun parseXmlSafely(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }
}

/**
 * Explicit boundary for high-fidelity Office -> PDF or legacy OLE2 binary conversions.
 * Never fakes fidelity and never uploads documents silently.
 */
object ExternalOfficeRenderAdapter {
    fun requireExternalEngine(): Nothing {
        throw AppException(
            code = ErrorCode.REQUIRES_EXTERNAL_ENGINE,
            userMessage = "Full-layout Office to PDF conversion and legacy DOC/XLS/PPT formats require a dedicated rendering server (such as LibreOffice) which is not enabled in this offline build. Your file was not uploaded."
        )
    }
}
