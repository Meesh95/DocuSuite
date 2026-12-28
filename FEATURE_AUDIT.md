# DocuSuite 2.0 — Feature Audit

> **Status Legend:**  
> - **Working** — Implemented end-to-end in source with genuine processing & output saving (automated JVM test or code-verified; physical-device test status noted in `TESTING_REPORT.md`).  
> - **Partial** — Core logic works, but has confirmed UX, edge-case, persistence, or fidelity limitations.  
> - **Broken** — Confirmed defect prevents advertised outcome or causes crash/data loss.  
> - **UI-Only** — Controls exist without real backend effect.  
> - **Missing** — Not implemented yet.

---

## 1. Navigation & Core Shell (`:app`, `:feature:home`, `:feature:tools`, `:feature:settings`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| 4-tab Bottom Navigation (`Home`, `Tools`, `Files`, `Settings`) | Working | `MainActivity.kt:118-220`; smooth fade/slide transitions added in `v0.3.0-alpha` |
| Onboarding Privacy Dialog | Working | Shown once until `onboarding_completed = true` (`MainActivity.kt:289-298`) |
| `ACTION_VIEW` / `ACTION_SEND` "Open With" | Partial | Works for common types; lost on process death (`BUG-010`); overly broad `*/*` SEND filter |
| Home — Scan hero & Recent Work | Working | Unified recent files & conversions; opens `FileViewerScreen` |
| Home — Pick File & Convert bottom sheet | Partial | Dynamic format options shown, **but drops picked URI on navigation** (`HomeScreen.kt:531`, `BUG-009`) |
| Tools directory & search | Working | Routes to all 5 tool feature modules |
| Settings — Theme mode (`Light`/`Dark`/`System`) | Working | Observed reactively in `MainActivity.kt:76-79` |
| Settings — Language (`en`/`hi`) | UI-Only | Persisted to DataStore, **never applies Android locale** (`BUG-008`) |
| Settings — Default image quality / PDF compression / Strip metadata | UI-Only | Persisted to DataStore, **never read by tool screens** (`BUG-008`) |

---

## 2. File Management & Universal Reader (`:core:file`, `:feature:files`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| SAF Document Picker & Persistable Read URI | Working | `ActivityResultContracts.OpenDocument` + `takePersistableUriPermission` |
| Magic-byte File Signature Identification | Working | `FileSignatureDetector.kt` checks PDF, PNG, JPG, WebP, GIF, BMP, HEIC, ZIP/OOXML, TAR, GZIP, OLE2 |
| File Listing, Filtering, Sorting, Star, Rename, Delete | Working | Room-backed `FilesScreen.kt` |
| Share App-Managed File (`ACTION_SEND`) | **Broken** | `FileStorageComponents.kt:276` emits `file://` URI without `FileProvider` → `FileUriExposedException` (`BUG-002`) |
| Universal Reader — PDF | Partial | Uses `PdfRenderer` with page nav/zoom; **no text selection, search, bookmarks, or password prompt** (`BUG-006`) |
| Universal Reader — Images (JPG/PNG/WebP/BMP/GIF/HEIC) | Partial | Up to 2048px decode + pinch zoom; **bitmap never recycled, temp dir leaked on exit** (`BUG-006`) |
| Universal Reader — TXT/MD/HTML/CSV/RTF/Code | Partial | UTF-8 text preview capped at 256 KB; **no rendered HTML/Markdown view or CSV grid** |
| Universal Reader — DOCX/XLSX/PPTX | Partial | **Text/CSV extraction only** (`FileViewerScreen.kt:178-192`); XLSX limited to Sheet 1; no layout/images/tables/slides |
| Universal Reader — ZIP / TAR inspection | Working | Lists archive entries safely via `ArchiveProcessor` |
| Document Version History / Restore | Missing | No `document_versions` Room table yet (`DATABASE_SCHEMA.md`) |

---

## 3. PDF Toolkit & Conversion (`:conversion:pdf`, `:feature:pdf`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| PDF → JPG / PNG / WebP (72/150/300 DPI) | Partial | Uses native `PdfRenderer`; **no password support pre-API 35** (`BUG-009`) |
| JPG / PNG / WebP → PDF | Working | `PdfConversionEngine` creates multi-page PDF |
| PDF → TXT extraction | Working | Uses `PDFBox` `PDFTextStripper` |
| PDF Merge | Working | Uses `PDFMergerUtility` |
| PDF Split (range / individual / extract) | Partial | Works, **but `splitEveryPage` skips DB/history logging** (`PdfToolScreen.kt:466-471`, `BUG-005`) |
| PDF Compress (Low/Med/High + honest comparison) | Partial | Re-renders via `PdfRenderer` (rasterizes vector text); no password support (`BUG-009`) |
| PDF Organize (rotate, reorder, delete, duplicate) | Partial | `organizePdf` adds `src.getPage(idx)` by reference without cloning on duplicates (`BUG-009`) |
| PDF Watermark & Page Numbers | **Broken** (Unicode) | Uses `PDType1Font.HELVETICA_BOLD` (WinAnsi only) — **crashes on Hindi/Devanagari/emoji/smart quotes** (`BUG-003`) |
| PDF Protect (Encrypt) / Unlock (known password) | Working | Uses `PDFBox` `StandardProtectionPolicy` / `PDDocument.load(file, password)` |
| PDF Annotations (text/image/signature/draw overlays) | Missing | Not implemented in PDF toolkit |
| Searchable PDF (OCR text layer) | Missing | ML Kit text extraction exists, invisible PDF text layer does not |

---

## 4. Image Conversion & Processing (`:conversion:image`, `:feature:image`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| JPG / PNG / WebP cross-conversion | Working | `ImageConversionEngine` via Android `Bitmap.compress` |
| HEIC / BMP / GIF / TIFF decoding to JPG/PNG/WebP | Partial | Depends on Android OS codec availability; GIF is single-frame (no frame extractor UI) |
| Image Resize, Rotate, Flip, Grayscale/Filters | Working | `ImageConversionEngine` + `ImageToolScreen` |
| Image Compression (quality & target max KB) | Working | Iterative binary/step quality search in `ImageConversionEngine` |
| Batch Image Processing | Partial | Runs in Compose `rememberCoroutineScope()` — **lost on rotation/background kill** (`BUG-004`) |
| Preserve EXIF Metadata (`stripMetadata = false`) | **Broken** | Always re-encodes via `Bitmap.compress`, **stripping EXIF/GPS even when unchecked** (`BUG-007`) |

---

## 5. Document, Office & Archive (`:conversion:text`, `:conversion:office`, `:conversion:archive`, `:feature:document`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| TXT / Markdown / HTML conversions (to PDF/HTML/TXT) | Partial | Core `TextTransformer` works (unit-tested); outputs **not logged to Room DB/history** (`BUG-005`) |
| DOCX → TXT / HTML | Partial | Offline OOXML XML text extraction (`OfficeDocumentExtractor.kt`); loses tables/styles/images; no DB history log |
| XLSX → CSV / HTML | Partial | Single-sheet (`sheet1` default) extraction with sharedStrings; no formula evaluation; no DB history log |
| PPTX → Slide Text | Partial | Extracts `<a:t>` text per slide in numeric order; no layout/images/shapes; no DB history log |
| DOCX/XLSX/PPTX → PDF & legacy DOC/XLS/PPT | Missing (Explicit) | Intentionally blocked via `ExternalOfficeRenderAdapter` (`REQUIRES_EXTERNAL_ENGINE`) — no silent upload |
| ZIP / TAR / GZIP Inspection | Working | Safe entry counts, size limits, path-traversal checks (unit-tested) |
| ZIP Creation | Partial | Works, **but output not logged to DB/history** (`BUG-005`) |
| ZIP / TAR / GZIP Extraction | **Broken** | **Extracts into `jobDir/extracted`, never calls `outputSaver.saveFile(...)`, then `finally` deletes `jobDir`** (`DocumentToolScreen.kt:251-317`, `BUG-001`) |

---

## 6. Document Scanner & OCR (`:feature:scanner`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| CameraX Live Preview & Multi-shot Capture | Working | Fixed in `v0.1.1-alpha`; thumbnail filmstrip & full-screen preview |
| Microsoft Lens-style Auto Edge Detection & 4-Corner Dewarp | Working | `DocumentGeometry.kt` (`v0.3.0-alpha`), draggable corners |
| Post-Capture Photo Editor (Resize, Color Grading, Mirror, Rotate) | Partial | Functional; **bitmap leak & unrotated crop view when returning from Mirror tab** (`BUG-011`) |
| Freehand Pen / Highlighter Drawing | Working | Added in `v0.3.0-alpha` (`PhotoEditorDialog.kt`) |
| Export Scans to PDF / Images | Working | Multi-page PDF export & individual images |
| OCR (English + Hindi via ML Kit Play Services) | Working (Code) | Unbundled models (`ocr,ocr_devanagari`); needs Play Services & first-use download; other Indian languages not yet added |
| Searchable PDF from OCR | Missing | Planned for Phase 3/5 |

---

## 7. Additional Utilities (`:feature:utilities`)

| Feature | Status | Evidence / Notes |
|---|---|---|
| QR Code Generator (ZXing) | Partial | Generates PNG; **never logs saved file to DB/history** (`BUG-005`) |
| Barcode Generator | Missing | Only QR UI currently exposed |
| Word / Character / Line Counter | Working | Local real-time calculation |
| Text Comparison (Diff) | Partial | Works, **but synchronous 500×500 LCS DP runs inside `remember` on Main thread** (`UtilitiesScreen.kt:242`, `BUG-007`) |
| File Information Viewer | Working | Displays format, signature, size, MIME |
| EXIF Metadata Viewer & Stripper | Partial | Calls `copyUriToTempFile` on Main thread without `try/catch` (`UtilitiesScreen.kt:399-415`); no DB history log (`BUG-005`) |

---

## 8. Office Editing & AI Intelligence (DocuSuite 2.0 Future Phases)

| Feature | Status |
|---|---|
| Word / Excel / PowerPoint Editors | Missing (Evaluated in `DEPENDENCY_AUDIT.md`) |
| AI Document Assistant (Summarise, Q&A, Formula help) | Missing (Architecture deferred to Phase 6 after readers/editors stabilise) |
