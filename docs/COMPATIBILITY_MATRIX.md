# Conversion Compatibility Matrix — DocuSuite

> Only conversions backed by a real implementation are marked `SUPPORTED`. Conversions needing external servers or unavailable native codecs are transparently marked `NOT_LOCAL` / `DEFERRED`.

| Source | Target | Engine | Processing | Status | Known Limitations |
|---|---|---|---|---|---|
| JPG | PNG, WebP | `ImageConversionEngine` | Local (Android `Bitmap`) | SUPPORTED | Lossless PNG may be larger; WebP lossy/lossless API 30+ |
| PNG | JPG, WebP | `ImageConversionEngine` | Local (Android `Bitmap`) | SUPPORTED | Transparency flattened to white background when saving JPG |
| WebP | JPG, PNG | `ImageConversionEngine` | Local (Android `Bitmap`) | SUPPORTED | Static WebP frame decoded; animated WebP exports first frame |
| BMP | JPG, PNG, WebP | `ImageConversionEngine` | Local (Android `Bitmap`) | SUPPORTED | Large BMPs are memory-guarded/downsampled if needed |
| HEIC/TIFF/GIF | JPG, PNG | `ImageConversionEngine` | Local | PARTIAL | HEIC depends on device OS codec (API 28+); TIFF requires third-party decoder (deferred) |
| JPG / PNG / WebP | PDF | `PdfConversionEngine` | Local (`PdfDocument`) | SUPPORTED | Multi-image PDF, preserves aspect ratio & EXIF orientation |
| PDF | JPG, PNG, WebP | `PdfConversionEngine` | Local (`PdfRenderer`) | SUPPORTED | 72 / 150 / 300 DPI (clamped for low-RAM safety); encrypted PDFs require password |
| PDF | PDF (merge/split/rotate/delete/reorder/duplicate/blank/watermark/page numbers/encrypt/unlock/compress) | `PdfToolkit` | Local (`PdfBox-Android`) | SUPPORTED | Password removal only when valid password supplied; compression re-renders/re-encodes images and only reports savings when smaller |
| TXT | PDF | `TextConversionEngine` | Local (`PdfDocument`) | SUPPORTED | UTF-8 text wrapping, pagination, basic monospace/sans layout |
| TXT | HTML | `TextConversionEngine` | Local (pure Kotlin) | SUPPORTED | Escapes HTML entities, preserves paragraphs |
| HTML | TXT | `TextConversionEngine` | Local (pure Kotlin) | SUPPORTED | Strips tags/scripts/styles safely, decodes common entities |
| HTML | PDF | `TextConversionEngine` | Local (clean text → `PdfDocument`) | SUPPORTED | Basic readable layout (does not execute JS/external CSS) |
| Markdown | HTML | `TextConversionEngine` | Local (pure Kotlin) | SUPPORTED | Headings, bold/italic, code blocks, inline code, links, lists, blockquotes, rules |
| Markdown | TXT, PDF | `TextConversionEngine` | Local | SUPPORTED | Renders structured headings/paragraphs |
| DOCX | TXT, HTML | `OfficeConversionEngine` | Local (pure Kotlin ZIP/XML) | SUPPORTED | Extracts text, paragraphs, headings, tables; ignores embedded macros/complex styling |
| XLSX | CSV, HTML | `OfficeConversionEngine` | Local (pure Kotlin ZIP/XML) | SUPPORTED | Extracts shared strings & sheet cells; formulas emit cached values |
| PPTX | TXT | `OfficeConversionEngine` | Local (pure Kotlin ZIP/XML) | SUPPORTED | Extracts slide text in order |
| DOCX / XLSX / PPTX | PDF | `OfficeConversionEngine` | External engine required | NOT_LOCAL | High-fidelity rendering requires LibreOffice/licensed engine — explicitly returns `REQUIRES_EXTERNAL_ENGINE` (no silent upload) |
| DOC / XLS / PPT (legacy binary) | DOCX / XLSX / PPTX / PDF | `OfficeConversionEngine` | External engine required | NOT_LOCAL | Legacy OLE2 binary formats are not rendered locally |
| ZIP | Extract / Inspect / Create | `ArchiveConversionEngine` | Local (pure Kotlin) | SUPPORTED | Protected by `SafeArchiveGuard` (ZIP-Slip, entry cap, byte cap, ratio cap) |
| GZIP | Extract | `ArchiveConversionEngine` | Local (pure Kotlin) | SUPPORTED | Size & ratio capped |
| TAR | Inspect / Extract | `ArchiveConversionEngine` | Local (pure Kotlin) | SUPPORTED | POSIX/USTAR header parser with path-traversal guards |
| Image / Scan | Text (OCR) | `OcrEngine` | Local (ML Kit Play Services) | SUPPORTED* | English (`latin`) & Hindi (`devanagari`); requires Play Services model availability |
| PDF | Text | `PdfToolkit` | Local (`PdfBox-Android`) | SUPPORTED | Extracts embedded text layer; scanned image PDFs require OCR |
