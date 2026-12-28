# DocuSuite 2.0 — Known Limitations

Honest disclosure of current technical, format, licensing, and environment limitations at commit `815fb38` (`v0.3.0-alpha`).

---

## 1. Offline vs Server Boundaries
- **Full-layout Office → PDF (`DOCX`/`XLSX`/`PPTX` → `PDF`) & legacy binary Office (`DOC`, `XLS`, `PPT`):** Not supported offline. `ExternalOfficeRenderAdapter` throws `REQUIRES_EXTERNAL_ENGINE` rather than faking layout or silently uploading documents. High-fidelity conversion requires an opt-in server (e.g., LibreOffice headless).
- **Office Document Editing (Word / Excel / PowerPoint editors):** Not implemented yet. Genuine mobile Office editing requires evaluating Univer (Apache 2.0 core / commercial Office conversion), Collabora Online (server/MPL 2.0), or ONLYOFFICE (commercial for mobile web editing).

## 2. Current Reader & Converter Limits
- **DOCX / XLSX / PPTX Viewing:** Currently offline plain text/CSV extraction only (no tables, images, formatting, slides, or multi-sheet XLSX tabs; XLSX defaults to Sheet 1).
- **PDF Viewing:** Uses `PdfRenderer` — no text selection, in-document search, clickable links, or AcroForms yet (planned: PDF.js in Phase 3).
- **PDF Watermarks & Page Numbers:** Currently limited to WinAnsi/Latin characters (`PDType1Font.HELVETICA_BOLD`) — crashes on Hindi/Devanagari/emoji until fixed (`BUG-003`).
- **PDF Compression:** Re-renders pages as raster images via `PdfRenderer`, so selectable vector text becomes rasterized in compressed output and small text-only PDFs can grow instead of shrink if not guarded.
- **Encrypted PDFs:** Unlock/protect works via `PDFBox`, but `FileViewerScreen`, `pdfToImages`, and `compressPdf` lack a password prompt/decryption path on API 26–34 (`BUG-006`, `BUG-009`).
- **Searchable PDF (OCR Layer):** ML Kit extracts copyable/saveable text, **not** an invisible searchable PDF text layer yet.
- **OCR Languages:** Unbundled Google ML Kit models for **English (Latin)** and **Hindi (Devanagari)** only. Requires Google Play Services & initial model download; regional Indian scripts (Tamil, Telugu, Bengali, Kannada, etc.) require additional modules/Tesseract.
- **EXIF Preservation:** Re-encoding images via `Bitmap.compress` currently strips EXIF/GPS even when "Remove EXIF / GPS" is unchecked (`BUG-007`).
- **Text Reader Cap:** `FileViewerScreen` caps inline text previews at `256 KB` (with truncation notice) to protect heap memory.
- **HEIC / TIFF / GIF:** Decoding depends on Android OS codecs; GIF frame extraction UI is not implemented.

## 3. Product & Branding Notes
- **App Icon Artwork Spelling:** The generated launcher icon from the supplied artwork renders `"DocuSuit"` without the trailing `"e"`. Confirm whether to retain or replace with `"DocuSuite"` artwork before Play Store launch.
- **Localization:** UI strings are English-only despite the Settings `en`/`hi` selector (`BUG-008`).
- **No Monetization / Ads / Analytics:** Intentionally excluded in MVP for privacy and UX quality.

## 4. Environment & Release Constraints
- **No Local Maven / Emulator in VM (`ENV-001`, `ENV-002`):** Builds & JVM tests run on GitHub Actions CI; physical-device testing is performed manually by the owner.
- **16 KB Page-Size Mandate:** Google Play requires 16 KB ELF page-size compliance for API 35+ updates with native `.so` libraries starting **February 1, 2027**. Not yet checked in CI.
- **Transitive BouncyCastle CVEs (`SEC-001`):** Must be audited/patched before production Play Store release.
