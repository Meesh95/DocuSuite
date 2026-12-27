package com.docusuite.domain.model

enum class ToolCategory(val id: String, val title: String, val subtitle: String) {
    DOCUMENT("document", "Document Converter", "Text, Markdown, HTML, Office extraction & archives"),
    PDF("pdf", "PDF Tools", "Merge, split, compress, organize, protect & inspect"),
    IMAGE("image", "Image Tools", "Convert, resize, edit, compress & batch process"),
    SCANNER("scanner", "Scanner & OCR", "Scan paper documents and extract English/Hindi text"),
    FILE_UTILITIES("files_util", "File Utilities", "Archive inspector, file info, metadata & size calculator"),
    TEXT_UTILITIES("text_util", "Text Utilities", "QR/barcode, word counter & text comparison")
}

data class ToolDescriptor(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: ToolCategory,
    val route: String,
    val badge: String? = null
)

object ToolCatalog {
    val allTools: List<ToolDescriptor> = listOf(
        // PDF Tools
        ToolDescriptor("pdf_to_img", "PDF to Image", "Export pages as JPG, PNG, or WebP", ToolCategory.PDF, "pdf/to_image", "Popular"),
        ToolDescriptor("img_to_pdf", "Images to PDF", "Combine photos into one PDF", ToolCategory.PDF, "pdf/from_image", "Popular"),
        ToolDescriptor("pdf_merge", "Merge PDFs", "Combine and reorder multiple PDFs", ToolCategory.PDF, "pdf/merge", "Popular"),
        ToolDescriptor("pdf_split", "Split PDF", "Split by page, range, or extract pages", ToolCategory.PDF, "pdf/split"),
        ToolDescriptor("pdf_compress", "Compress PDF", "Reduce PDF file size safely", ToolCategory.PDF, "pdf/compress"),
        ToolDescriptor("pdf_organize", "Organize PDF", "Rotate, delete, reorder, blank page", ToolCategory.PDF, "pdf/organize"),
        ToolDescriptor("pdf_watermark", "Watermark & Numbers", "Add text watermark or page numbers", ToolCategory.PDF, "pdf/watermark"),
        ToolDescriptor("pdf_security", "Protect / Unlock PDF", "Encrypt or unlock with valid password", ToolCategory.PDF, "pdf/security"),
        ToolDescriptor("pdf_text", "PDF to Text", "Extract embedded text layer", ToolCategory.PDF, "pdf/extract_text"),

        // Image Tools
        ToolDescriptor("img_convert", "Convert Image", "JPG, PNG, WebP, BMP conversions", ToolCategory.IMAGE, "image/convert", "Popular"),
        ToolDescriptor("img_compress", "Compress Image", "Quality or target-size compression", ToolCategory.IMAGE, "image/compress"),
        ToolDescriptor("img_resize", "Resize & Edit", "Resize, rotate, flip, filters & strip EXIF", ToolCategory.IMAGE, "image/edit"),
        ToolDescriptor("img_batch", "Batch Images", "Convert or compress multiple photos", ToolCategory.IMAGE, "image/batch"),

        // Document Converter
        ToolDescriptor("doc_text", "TXT / MD / HTML", "Convert text, Markdown & HTML to PDF/HTML/TXT", ToolCategory.DOCUMENT, "document/text"),
        ToolDescriptor("doc_office", "Office Extractor", "DOCX/XLSX/PPTX to TXT, CSV & HTML offline", ToolCategory.DOCUMENT, "document/office", "Offline"),
        ToolDescriptor("doc_archive", "Archive Tools", "ZIP create, inspect & safe ZIP/TAR/GZIP extract", ToolCategory.DOCUMENT, "document/archive"),

        // Scanner & OCR
        ToolDescriptor("scan_doc", "Scan Document", "Camera scan, enhance & export PDF", ToolCategory.SCANNER, "scanner/camera", "Popular"),
        ToolDescriptor("ocr_extract", "Image to Text (OCR)", "Extract English & Hindi text on-device", ToolCategory.SCANNER, "scanner/ocr", "EN/HI"),

        // File Utilities
        ToolDescriptor("util_reader", "Open & Read Any File", "View PDFs, images, text, Office & ZIP offline", ToolCategory.FILE_UTILITIES, "files/viewer", "New"),
        ToolDescriptor("util_file_info", "File Info & Signature", "Verify true format, MIME & size", ToolCategory.FILE_UTILITIES, "utilities/file_info"),
        ToolDescriptor("util_exif", "Image Metadata", "View and strip EXIF/GPS metadata", ToolCategory.FILE_UTILITIES, "utilities/exif"),
        ToolDescriptor("util_size", "Size Calculator", "Estimate file size & storage units", ToolCategory.FILE_UTILITIES, "utilities/size_calc"),

        // Text Utilities
        ToolDescriptor("util_qr", "QR & Barcode", "Generate QR codes and barcodes offline", ToolCategory.TEXT_UTILITIES, "utilities/qr"),
        ToolDescriptor("util_counter", "Word Counter", "Count words, chars, lines & read time", ToolCategory.TEXT_UTILITIES, "utilities/word_count"),
        ToolDescriptor("util_diff", "Text Comparison", "Compare two text blocks line by line", ToolCategory.TEXT_UTILITIES, "utilities/text_diff")
    )

    fun byCategory(category: ToolCategory): List<ToolDescriptor> =
        allTools.filter { it.category == category }

    fun search(query: String): List<ToolDescriptor> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allTools
        return allTools.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.category.title.lowercase().contains(q)
        }
    }
}
