package com.docusuite.conversion.text

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTransformerTest {
    @Test
    fun txtToHtml_escapesHtmlAndPreservesParagraphs() {
        val html = TextTransformer.txtToHtml("Hello <script>alert(1)</script>\n\nLine 2 & more", "Note")
        assertTrue(html.contains("&lt;script&gt;"))
        assertFalse(html.contains("<script>alert"))
        assertTrue(html.contains("<p>Line 2 &amp; more</p>"))
    }

    @Test
    fun htmlToTxt_stripsScriptsAndDecodesEntities() {
        val txt = TextTransformer.htmlToTxt("<html><head><style>body{color:red}</style></head><body><h1>Title</h1><p>A &amp; B</p><script>bad()</script></body></html>")
        assertTrue(txt.contains("Title"))
        assertTrue(txt.contains("A & B"))
        assertFalse(txt.contains("bad()"))
        assertFalse(txt.contains("color:red"))
    }

    @Test
    fun markdownToHtml_rendersHeadingsListsAndFormatting() {
        val md = "# Heading\n\n**Bold** and `code`\n\n- Item 1\n- Item 2"
        val html = TextTransformer.markdownToHtml(md)
        assertTrue(html.contains("<h1>Heading</h1>"))
        assertTrue(html.contains("<strong>Bold</strong>"))
        assertTrue(html.contains("<code>code</code>"))
        assertTrue(html.contains("<ul>"))
        assertTrue(html.contains("<li>Item 1</li>"))
    }
}
