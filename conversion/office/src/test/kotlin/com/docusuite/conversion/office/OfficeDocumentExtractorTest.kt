package com.docusuite.conversion.office

import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfficeDocumentExtractorTest {
    private val extractor = OfficeDocumentExtractor()

    @Test
    fun docxToText_extractsParagraphs() {
        val docx = buildZip(
            mapOf(
                "word/document.xml" to """
                    <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:body>
                        <w:p><w:r><w:t>Hello DocuSuite</w:t></w:r></w:p>
                        <w:p><w:r><w:t>Second paragraph</w:t></w:r></w:p>
                      </w:body>
                    </w:document>
                """.trimIndent()
            )
        )
        val text = extractor.docxToText(ByteArrayInputStream(docx))
        assertTrue(text.contains("Hello DocuSuite"))
        assertTrue(text.contains("Second paragraph"))
    }

    @Test
    fun xlsxToCsv_resolvesSharedStringsAndValues() {
        val xlsx = buildZip(
            mapOf(
                "xl/sharedStrings.xml" to """
                    <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <si><t>Name</t></si>
                      <si><t>Score</t></si>
                      <si><t>Asha</t></si>
                    </sst>
                """.trimIndent(),
                "xl/worksheets/sheet1.xml" to """
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <sheetData>
                        <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                        <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2"><v>98</v></c></row>
                      </sheetData>
                    </worksheet>
                """.trimIndent()
            )
        )
        val csv = extractor.xlsxToCsv(ByteArrayInputStream(xlsx))
        assertEquals("Name,Score\nAsha,98", csv)
    }

    @Test
    fun pptxToText_ordersSlidesProperly() {
        val pptx = buildZip(
            mapOf(
                "ppt/slides/slide2.xml" to """<p:sld xmlns:p="http://p" xmlns:a="http://a"><a:t>Second</a:t></p:sld>""",
                "ppt/slides/slide1.xml" to """<p:sld xmlns:p="http://p" xmlns:a="http://a"><a:t>First</a:t></p:sld>"""
            )
        )
        val text = extractor.pptxToText(ByteArrayInputStream(pptx))
        assertTrue(text.indexOf("First") < text.indexOf("Second"))
    }

    @Test
    fun externalOfficeAdapter_failsHonestlyWithRequiresExternalEngine() {
        val ex = assertThrows(AppException::class.java) {
            ExternalOfficeRenderAdapter.requireExternalEngine()
        }
        assertEquals(ErrorCode.REQUIRES_EXTERNAL_ENGINE, ex.error.code)
    }

    private fun buildZip(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
