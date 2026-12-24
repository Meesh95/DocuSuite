# Product Requirements Document (PRD) — DocuSuite

## 1. Product Vision
DocuSuite is an offline-first, privacy-respecting all-in-one Android document converter and file utility platform built for Google Play Store distribution.

## 2. Target Audience
- Students, teachers, and government exam aspirants (initial focus: India)
- Office employees, freelancers, and small businesses
- General smartphone users frequently converting images, scanning forms, and organizing PDFs

## 3. Core Principles
1. **Simplicity:** Clear, low-jargon workflows with realistic previews and progress feedback.
2. **Privacy:** Process locally on-device by default; zero silent uploads; zero document content collection.
3. **Reliability:** Honest format support; validated inputs and outputs; never overwrite originals.
4. **Accessibility:** High contrast, scalable typography, semantic content descriptions, minimum 48dp touch targets.
5. **Performance:** Off-main-thread processing, memory-safe bitmap downsampling, safe cancellation, temp cleanup.
6. **Transparency:** Clear explanations of quality trade-offs, format limits, permissions, and storage usage.

## 4. Release Scope

### Release 1 — MVP (Current Build Target)
- Navigation shell: Home, Tools, Files, Settings + global tool/file search
- Material 3 light/dark/system theme + English default with Hindi starter strings
- SAF file picker, magic-byte identification, preview foundation, safe output saving, temp file cleanup
- Room database (files, conversion history, scan documents) + DataStore preferences
- Reusable conversion engine + WorkManager background execution + cancellation + output validation
- Image conversion (JPG/PNG/WebP/BMP), resize, crop, rotate/flip, filters, quality/target-size compression, EXIF strip, batch
- PDF conversion (PDF↔JPG/PNG/WebP at 72/150/300 DPI, Images→PDF, TXT→PDF)
- PDF toolkit (merge, split, extract, reorder, rotate, delete, blank page, page numbers, watermark, compress, encrypt/unlock, metadata)
- Basic document scanner (CameraX, enhancement presets, multi-page scan→PDF)

### Release 2 — Advanced Document Tools
- Text/Web converters (TXT↔HTML, MD→HTML/TXT/PDF, HTML→TXT/PDF)
- Offline Office extractors (DOCX→TXT/HTML, XLSX→CSV/HTML, PPTX→TXT/media)
- ML Kit OCR (Latin/English & Devanagari/Hindi unbundled models) with copy/TXT export
- Archive utilities (ZIP create/inspect/extract, GZIP/TAR inspect/extract with security guards)
- Productivity utilities (QR/barcode, word/char/line counter, text diff, file info, image metadata viewer/stripper)

### Release 3 — Complete Platform (Future)
- Optional high-fidelity Office→PDF adapter (requires explicit user consent + dedicated server/engine)
- Additional OCR languages, full Hindi/international localization
- Optional monetization (`EntitlementProvider` seam — Play Billing / non-intrusive ads, never during conversions)
- Multiplatform extraction of pure-Kotlin modules to Web, Windows Desktop, and iOS

## 5. Feature Dependency Map
- **PDF → Image:** SAF picker → `FileSignatureDetector` → `PdfRenderer` → `Bitmap.compress` → `OutputSaver` → Room history
- **Images → PDF:** Multi-select SAF → EXIF orientation + downsampling → `PdfDocument` → `OutputSaver` → Room history
- **PDF Merge/Split/Edit:** SAF picker → password prompt (if encrypted) → `PdfBox-Android` → output validator → `OutputSaver`
- **Scan → PDF / OCR:** CameraX → enhancement ColorMatrix filter → multi-page queue → `PdfDocument` / ML Kit `TextRecognizer`
- **Office Extract / Archive:** SAF picker → `SafeArchiveGuard` → XML/stream parser → `OutputSaver`
