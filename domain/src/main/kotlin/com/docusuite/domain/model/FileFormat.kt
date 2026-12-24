package com.docusuite.domain.model

enum class FileCategory(val displayName: String) {
    DOCUMENT("Document"),
    PDF("PDF"),
    IMAGE("Image"),
    SPREADSHEET("Spreadsheet"),
    PRESENTATION("Presentation"),
    TEXT("Text"),
    ARCHIVE("Archive"),
    OTHER("Other")
}

/**
 * Canonical supported and recognized file formats across DocuSuite.
 */
enum class FileFormat(
    val extension: String,
    val mimeType: String,
    val displayName: String,
    val category: FileCategory,
    val isLocallyReadable: Boolean = true
) {
    PDF("pdf", "application/pdf", "PDF", FileCategory.PDF),
    JPG("jpg", "image/jpeg", "JPG", FileCategory.IMAGE),
    PNG("png", "image/png", "PNG", FileCategory.IMAGE),
    WEBP("webp", "image/webp", "WebP", FileCategory.IMAGE),
    BMP("bmp", "image/bmp", "BMP", FileCategory.IMAGE),
    GIF("gif", "image/gif", "GIF", FileCategory.IMAGE),
    HEIC("heic", "image/heic", "HEIC", FileCategory.IMAGE),
    TIFF("tiff", "image/tiff", "TIFF", FileCategory.IMAGE, isLocallyReadable = false),

    TXT("txt", "text/plain", "TXT", FileCategory.TEXT),
    HTML("html", "text/html", "HTML", FileCategory.TEXT),
    MARKDOWN("md", "text/markdown", "Markdown", FileCategory.TEXT),
    CSV("csv", "text/csv", "CSV", FileCategory.SPREADSHEET),
    RTF("rtf", "application/rtf", "RTF", FileCategory.DOCUMENT, isLocallyReadable = false),

    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX", FileCategory.DOCUMENT),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "XLSX", FileCategory.SPREADSHEET),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "PPTX", FileCategory.PRESENTATION),

    DOC("doc", "application/msword", "DOC", FileCategory.DOCUMENT, isLocallyReadable = false),
    XLS("xls", "application/vnd.ms-excel", "XLS", FileCategory.SPREADSHEET, isLocallyReadable = false),
    PPT("ppt", "application/vnd.ms-powerpoint", "PPT", FileCategory.PRESENTATION, isLocallyReadable = false),

    ZIP("zip", "application/zip", "ZIP", FileCategory.ARCHIVE),
    TAR("tar", "application/x-tar", "TAR", FileCategory.ARCHIVE),
    GZIP("gz", "application/gzip", "GZIP", FileCategory.ARCHIVE),
    UNKNOWN("", "application/octet-stream", "Unknown", FileCategory.OTHER, isLocallyReadable = false);

    companion object {
        fun fromExtension(ext: String): FileFormat {
            val clean = ext.trim().trimStart('.').lowercase()
            return when (clean) {
                "jpeg", "jpg", "jpe" -> JPG
                "markdown", "mdown", "md" -> MARKDOWN
                "htm", "html" -> HTML
                "tif", "tiff" -> TIFF
                "heif", "heic" -> HEIC
                "gzip", "gz" -> GZIP
                else -> entries.firstOrNull { it.extension == clean } ?: UNKNOWN
            }
        }

        fun fromMimeType(mime: String?): FileFormat {
            if (mime.isNullOrBlank()) return UNKNOWN
            val clean = mime.substringBefore(';').trim().lowercase()
            return entries.firstOrNull { it.mimeType == clean } ?: UNKNOWN
        }
    }
}

data class DocumentFile(
    val id: Long = 0L,
    val displayName: String,
    val mimeType: String,
    val extension: String,
    val fileSize: Long,
    val sourceUri: String,
    val createdAt: Long,
    val modifiedAt: Long,
    val category: FileCategory,
    val isStarred: Boolean = false
)
