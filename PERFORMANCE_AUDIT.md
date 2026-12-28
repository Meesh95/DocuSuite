# DocuSuite 2.0 — Performance Audit

> **Methodology:** Static analysis of source code at commit `815fb38` (no emulator/profiler attached in VM — see `ENV-002`). Runtime timings and heap profiles must be collected on a physical device during Stage 3 Phase 2.

---

## 1. Main-Thread I/O & Compute Hotspots (Confirmed)

| Location | Operation | Impact | Fix Target |
|---|---|---|---|
| `feature/utilities/.../UtilitiesScreen.kt:399-415` | `copyUriToTempFile` on Main thread (no `try/catch`) | ANR risk on large photos; StrictMode violation | Move to `withContext(Dispatchers.IO)` |
| `feature/pdf/.../PdfToolScreen.kt:447-520` | Synchronous `copyUriToTempFile` in toolkit branches | Main-thread stalls on large PDFs | Move to `withContext(Dispatchers.IO)` |
| `feature/image/.../ImageToolScreen.kt:104` | `fileInspector.inspect(uri.toString())` in `scope.launch` (Main) | Disk/ContentResolver reads on UI thread | Move to `withContext(Dispatchers.IO)` |
| `feature/utilities/.../UtilitiesScreen.kt:242` | `TextUtilities.diffLines` (up to 500×500 LCS DP = 250k ops) inside `remember` | Dropped frames while typing/pasting | Move to `LaunchedEffect` + `Dispatchers.Default` |

---

## 2. Background Processing & Lifecycle Resilience

- **Unused WorkManager Worker (`BUG-004`):** `ConversionWorker` exists in `:conversion:core`, wired with `HiltWorkerFactory`, yet **zero screens enqueue it**.
- **Risk:** Multi-page PDF export, PDF compression, batch image conversion, and OCR currently run inside `rememberCoroutineScope()`. Rotating the screen, pressing Back, or OS background eviction kills active jobs mid-flight and can orphan temp files.
- **Recommendation:** Route short interactive tasks (< 2s) through `viewModelScope`, and route multi-page PDF / batch image / compress jobs through `WorkManager` with foreground notification, cancel button, and guaranteed `TempFileManager` cleanup.

---

## 3. Memory & Bitmap Management Risks

1. **`FileViewerScreen.kt:152-177` (`BUG-006`):**
   - `ViewerContent.ImageDoc.bitmap` (up to `2048px`) is never recycled when replaced or popped.
   - `currentJobDir` is only deleted when switching URIs, never on screen exit (`DisposableEffect.onDispose`), accumulating temp PDFs/images in app cache.
2. **`PhotoEditorDialog.kt:167-179` (`BUG-011`):**
   - Repeated `1280px` dewarp allocations during drag/adjustment rely on GC instead of controlled lifecycle reuse/recycling.
3. **`OfficeDocumentExtractor.kt:248-259` (`RISK-002`):**
   - Uses DOM parsing (`DocumentBuilderFactory`) for `word/document.xml`, `xl/sharedStrings.xml`, and `xl/worksheets/sheetN.xml`. Safe against small/medium files via `SafeArchiveGuard`, but an XLSX with 50k+ rows will allocate large DOM trees. Switch to streaming `XmlPullParser` / `SAXParser` during Phase 3 reader upgrades.
4. **PDF Rendering:**
   - `FileViewerScreen` renders one PDF page at a time (good baseline), but lacks an `LruCache` for thumbnails/adjacent pages when scrolling rapidly.

---

## 4. Oversized Composable Files (Maintainability & Recomposition Risk)

| File | LOC | Risk & Decomposition Plan |
|---|---|---|
| `feature/scanner/.../ScannerScreen.kt` | `1,592` | CameraX setup, multi-shot filmstrip, OCR pipeline, export UI, and state all live in one file — broad recompositions on every state tweak. Split into `ScannerViewModel`, `CameraCapturePane`, `PageFilmstrip`, `OcrSheet`, and `ScannerExportBar`. |
| `feature/scanner/.../PhotoEditorDialog.kt` | `955` | Auto-crop, color grading, resize, mirror/rotate, and freehand canvas in one dialog. Split into per-tool editors + hoisted `PhotoEditorState`. |
| `feature/files/.../FileViewerScreen.kt` | `656` | Houses PDF, image, text, OOXML, archive, and metadata viewers together. Extract a `DocumentViewerRouter` + dedicated reader composables. |
| `feature/home/.../HomeScreen.kt` | `620` | Extract conversion bottom sheet & recent-work cards. |
| `feature/pdf/.../PdfToolScreen.kt` | `616` | Split view logic by mode (`merge`, `split`, `compress`, `organize`, `watermark`, `security`). |

---

## 5. APK Size Baseline & Budget

- **Current debug APK (`v0.3.0-alpha`, CI `52123100810`):** `31,417,056` bytes (**~30.0 MB** universal debug APK, no R8 minification).
- **Release AAB projection:** With R8/resource shrinking + Play ABI splits, expected baseline install size is ~12–18 MB (before optional ML Kit model downloads handled by Play Services).
- **Guardrail:** Avoid pulling full native C++ office suites (~100+ MB) or heavyweight Java libraries (full Apache POI ~15–30+ MB) into the base APK. Any optional large engine should be modular (Play Feature Delivery) or opt-in server-side.
