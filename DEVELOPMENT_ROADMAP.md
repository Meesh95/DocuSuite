# DocuSuite 2.0 — Development Roadmap

> **Gating Rule:** Stage 3 implementation begins **only after user approval** of the Stage 1 audit and Stage 2 technology recommendations.

---

## Phase 1 — Application Stabilisation (Priority: CRITICAL / Immediate)
Fix all confirmed bugs in `BUG_REGISTER.md` before adding any major new features:
1. **`BUG-001` (Critical):** Fix Archive Extraction (`DocumentToolScreen.kt`) to persist extracted files via SAF `OpenDocumentTree` or `MediaStore` *before* cleaning up `jobDir`.
2. **`BUG-002` (Critical):** Add `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`) + `res/xml/file_paths.xml`, update `OutputSaver` fallback and `FilesScreen`/`FileViewerScreen` share intents.
3. **`BUG-003` (High):** Embed Unicode font (Noto Sans + Devanagari subset) or upfront glyph check for PDF watermark & page numbers so Hindi/Unicode never crashes.
4. **`BUG-004` (High):** Enforce magic-byte `info.resolvedFormat` validation in `ConversionOrchestrator`.
5. **`BUG-005` (High):** Move all `copyUriToTempFile` / `fileInspector.inspect` calls to `Dispatchers.IO` and route `splitEveryPage`, `DocumentToolScreen`, `QrGeneratorView`, and `ExifMetadataView` outputs into Room DB/history via one shared helper.
6. **`BUG-006` (High):** Add `DisposableEffect` cleanup for `FileViewerScreen` temp dirs & bitmaps; add password dialog for encrypted PDFs via `PDFBox`.
7. **`BUG-007`–`BUG-011` (Medium):**
   - Implement real EXIF preservation when `stripMetadata == false` (for JPEG/WebP where supported).
   - Move `TextUtilities.diffLines` to `Dispatchers.Default`.
   - Wire DataStore defaults (`default_image_quality`, `default_pdf_compression`, `strip_metadata_default`) into tool ViewModels and wire `app_language` locale switcher (with Hindi `values-hi/strings.xml`).
   - Pass picked URI from `HomeScreen` conversion sheet to target tool screens (`?uri={uri}`).
   - Clone/import pages in `organizePdf` for duplicate indices; add PDFBox decryption helper for pre-API 35 `PdfRenderer`.
   - Replace `MainActivity.appScope` with `lifecycleScope`, preserve `incomingExternalUri` across process death, use `Uri.encode`/`Uri.decode`, tighten `ACTION_SEND` MIME filters, and audit `backup_rules.xml`.
   - Fix `PhotoEditorDialog` bitmap reuse & crop tab rotation sync.
8. **`SEC-001`:** Audit resolved `org.bouncycastle` version in CI and pin a patched release (or plan replacement for `pdfbox-android:2.0.27.0`).
9. **Database hygiene (`GAP-001`):** Commit exported Room schema `1.json` in `data/schemas/`.

---

## Phase 2 — Performance, Background Work & Codebase Modularity
1. Wire `ConversionWorker` (WorkManager) for multi-page PDF exports, PDF compression, and batch image conversions with foreground progress notification and cancellation.
2. Decompose oversized files:
   - `ScannerScreen.kt` (1,592 LOC) → ViewModel + Camera, Filmstrip, OCR, Export composables.
   - `PhotoEditorDialog.kt` (955 LOC) → Hoisted state + per-tab editors.
   - `FileViewerScreen.kt` (656 LOC) → `DocumentViewerRouter` + dedicated readers.
   - `PdfToolScreen.kt` (616 LOC) & `HomeScreen.kt` (620 LOC).
3. Add `LruCache` thumbnail caching in PDF Reader; enable StrictMode in debug builds.
4. Upgrade GitHub Actions workflow actions (`RISK-004`) and add a CI step checking **16 KB ELF page alignment** of packaged `.so` files (deadline: **February 1, 2027**).

---

## Phase 3 — Universal Document Reader Upgrade
1. **PDF Reader:** Integrate offline **PDF.js (Apache 2.0)** in hardened `WebView` for text selection, in-document search, links, and form viewing; keep native `PdfRenderer`/`PDFBox` for fast thumbnails & manipulation.
2. **DOCX Reader:** Replace plain text dump with streaming `XmlPullParser` OOXML → clean HTML/CSS rendered offline (paragraphs, headings, bold/italic, lists, tables, embedded images).
3. **XLSX Reader:** Multi-sheet tabs, virtualized Compose `LazyColumn`+horizontal scroll grid, basic formatting, cached formula values.
4. **PPTX Reader:** Per-slide canvas/HTML cards displaying text, shapes, tables, and embedded images with full-screen slide pager.
5. **Markdown / HTML / CSV Readers:** Rendered previews alongside raw text mode.
6. **Searchable PDF:** Add invisible ML Kit OCR text layer overlay when exporting scanned documents.

---

## Phase 4 — Office Document Editing (Decision Gate)
Do **not** implement until user chooses licensing & hosting model:
- **Option A (Offline-first grid/doc editing):** Prototype **Univer (Apache 2.0 core)** in `WebView` (note: Office file round-trip/charts require commercial license or custom bridge).
- **Option B (High-fidelity collaborative server editing):** **Collabora Online (MPL 2.0)** or **ONLYOFFICE Developer Edition (Commercial)** — requires dedicated server hosting, HTTPS, and explicit per-document upload consent.

---

## Phase 5 — Advanced Conversion Engine & Optional Server Adapter
1. Centralize Format Compatibility Registry (`source → target → engine → fidelity → local/cloud`).
2. Add **optional** `LibreOffice` headless Docker backend adapter (behind explicit user consent & opt-in `INTERNET` flavor/feature flag) for full-layout DOCX/XLSX/PPTX/ODF → PDF and legacy DOC/XLS/PPT.
3. Optional downloadable **Tesseract4Android** module for regional Indian OCR languages beyond ML Kit EN/HI (must pass 16 KB page-size alignment check).
4. Add PDF annotations (text/image/signature overlay) and document version management (`document_versions` Room v2 migration).

---

## Phase 6 — AI Document Intelligence (Architecture Only Until Stable)
- Keep isolated behind explicit consent, zero background document exfiltration, preview-before-edit diff approval, and automatic version snapshot before applying changes.

---

## Phase 7 — Comprehensive QA & Google Play Release Readiness
1. Real-world file test corpus (see `TESTING_REPORT.md`).
2. Espresso / Compose UI tests & Room migration tests.
3. Physical-device testing across Android 8–16, compact & tablet screens, low-memory and low-storage conditions.
4. Play Store submission readiness: release R8 build, signing config (local/secret, never committed), Data Safety form, Privacy Policy, store assets, and **16 KB page-size verification** (mandatory **Feb 1, 2027**).
