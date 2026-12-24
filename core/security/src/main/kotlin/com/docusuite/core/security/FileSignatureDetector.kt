package com.docusuite.core.security

/**
 * Detected format categories derived from file magic bytes (never blindly trusting extension).
 */
enum class DetectedSignature(val canonicalExtension: String, val mimeType: String) {
    PDF("pdf", "application/pdf"),
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp"),
    BMP("bmp", "image/bmp"),
    GIF("gif", "image/gif"),
    TIFF("tiff", "image/tiff"),
    HEIC("heic", "image/heic"),
    ZIP("zip", "application/zip"),
    GZIP("gz", "application/gzip"),
    TAR("tar", "application/x-tar"),
    OLE2("ole2", "application/x-ole-storage"),
    HTML("html", "text/html"),
    TEXT("txt", "text/plain"),
    UNKNOWN("", "application/octet-stream")
}

object FileSignatureDetector {
    const val HEADER_SAMPLE_SIZE = 512

    fun detect(header: ByteArray, length: Int = header.size): DetectedSignature {
        val len = length.coerceAtMost(header.size)
        if (len <= 0) return DetectedSignature.UNKNOWN

        // PDF: %PDF-
        if (len >= 5 &&
            header[0] == 0x25.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x44.toByte() &&
            header[3] == 0x46.toByte() &&
            header[4] == 0x2D.toByte()
        ) return DetectedSignature.PDF

        // JPEG: FF D8 FF
        if (len >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) return DetectedSignature.JPEG

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (len >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() &&
            header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() &&
            header[7] == 0x0A.toByte()
        ) return DetectedSignature.PNG

        // WebP: RIFF....WEBP
        if (len >= 12 &&
            matchesAscii(header, 0, "RIFF") &&
            matchesAscii(header, 8, "WEBP")
        ) return DetectedSignature.WEBP

        // GIF: GIF87a / GIF89a
        if (len >= 6 &&
            (matchesAscii(header, 0, "GIF87a") || matchesAscii(header, 0, "GIF89a"))
        ) return DetectedSignature.GIF

        // BMP: BM
        if (len >= 2 && header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()) {
            return DetectedSignature.BMP
        }

        // TIFF: II*\0 or MM\0*
        if (len >= 4 && (
                (header[0] == 0x49.toByte() && header[1] == 0x49.toByte() &&
                    header[2] == 0x2A.toByte() && header[3] == 0x00.toByte()) ||
                    (header[0] == 0x4D.toByte() && header[1] == 0x4D.toByte() &&
                        header[2] == 0x00.toByte() && header[3] == 0x2A.toByte())
                )
        ) return DetectedSignature.TIFF

        // HEIC/HEIF: ....ftyp(heic|heix|hevc|mif1|msf1)
        if (len >= 12 && matchesAscii(header, 4, "ftyp")) {
            val brand = String(header, 8, 4, Charsets.US_ASCII)
            if (brand in setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1")) {
                return DetectedSignature.HEIC
            }
        }

        // ZIP / OOXML (DOCX, XLSX, PPTX): PK\x03\x04 or PK\x05\x06 (empty zip) or PK\x07\x08
        if (len >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            ((header[2] == 0x03.toByte() && header[3] == 0x04.toByte()) ||
                (header[2] == 0x05.toByte() && header[3] == 0x06.toByte()) ||
                (header[2] == 0x07.toByte() && header[3] == 0x08.toByte()))
        ) return DetectedSignature.ZIP

        // GZIP: 1F 8B
        if (len >= 2 && header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()) {
            return DetectedSignature.GZIP
        }

        // Legacy OLE2 (DOC/XLS/PPT): D0 CF 11 E0 A1 B1 1A E1
        if (len >= 8 &&
            header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() && header[3] == 0xE0.toByte() &&
            header[4] == 0xA1.toByte() && header[5] == 0xB1.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0xE1.toByte()
        ) return DetectedSignature.OLE2

        // TAR (USTAR magic at offset 257)
        if (len >= 262 && matchesAscii(header, 257, "ustar")) {
            return DetectedSignature.TAR
        }

        // Heuristic text / HTML check
        if (looksLikeText(header, len)) {
            val preview = String(header, 0, len.coerceAtMost(256), Charsets.UTF_8)
                .trimStart()
                .lowercase()
            if (preview.startsWith("<!doctype html") ||
                preview.startsWith("<html") ||
                preview.startsWith("<head") ||
                preview.startsWith("<body")
            ) {
                return DetectedSignature.HTML
            }
            return DetectedSignature.TEXT
        }

        return DetectedSignature.UNKNOWN
    }

    private fun matchesAscii(bytes: ByteArray, offset: Int, pattern: String): Boolean {
        if (offset + pattern.length > bytes.size) return false
        for (i in pattern.indices) {
            if (bytes[offset + i] != pattern[i].code.toByte()) return false
        }
        return true
    }

    private fun looksLikeText(bytes: ByteArray, length: Int): Boolean {
        var suspiciousControl = 0
        for (i in 0 until length) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false // NUL byte indicates binary
            if (b < 0x09 || (b in 0x0E..0x1F && b != 0x1B)) {
                suspiciousControl++
            }
        }
        return suspiciousControl * 20 < length // < 5% control chars
    }
}
