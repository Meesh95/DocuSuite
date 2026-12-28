# DocuSuite 2.0 — Bug Register

> Every confirmed defect below was verified directly in the source code at commit `815fb38`.  
> Suspected risks (not yet reproduced in runtime) and environment constraints are listed separately in Sections 2 and 3.

---

## 1. Confirmed Defects

### `BUG-001` — Archive extraction deletes its own extracted files
- **Affected module:** `:feature:document` (`DocumentToolScreen.kt:251-317`)
- **Severity:** **CRITICAL** (silent data loss + false success message)
- **Description:** ZIP/TAR/GZIP extraction writes files into temporary `File(jobDir, "extracted")`, displays `"Safely extracted N file(s)"`, never copies them via `outputSaver.saveFile(...)`, and then deletes the entire `jobDir` in the `finally` block at line `317`.
- **Reproduction steps:** Open Tools → Archive → Extract any valid ZIP/TAR/GZIP file. App reports success, yet no extracted files exist anywhere accessible to the user.
- **Root cause:** Missing `outputSaver.saveFile(...)` loop (or saving a user-chosen SAF tree / MediaStore folder) before `viewModel.tempFileManager.deleteJobDir(jobId)`.
- **Proposed solution:** Prompt user with `OpenDocumentTree` (or save into Downloads/DocuSuite/Extracted via `MediaStore` on API 29+) and copy every extracted file, reporting actual saved count and destination URIs. Only show success after persistence succeeds.
- **Testing requirements:** Unit/integration test verifying extracted files persist after `jobDir` cleanup; verify cancellation and partial-failure reporting.
- **Resolution status:** **OPEN**

### `BUG-002` — `FileUriExposedException` when sharing app-managed files (Android 7+)
- **Affected module:** `:core:file` (`FileStorageComponents.kt:276`), `:feature:files` (`FilesScreen.kt:274`, `FileViewerScreen.kt:281`), `:app` (`AndroidManifest.xml`)
- **Severity:** **CRITICAL** (guaranteed crash on API 24+, and `minSdk = 26`)
- **Description:** `OutputSaver` fallback returns `Uri.fromFile(target).toString()` (`file://` scheme). `FilesScreen` and `FileViewerScreen` pass that URI to `Intent.ACTION_SEND`, and no `androidx.core.content.FileProvider` is registered in `AndroidManifest.xml`.
- **Reproduction steps:** Generate a file via the internal app-files fallback path, then tap Share in `FilesScreen` or `FileViewerScreen`. Throws `android.os.FileUriExposedException`.
- **Root cause:** Absence of `FileProvider` authority + `res/xml/file_paths.xml` and returning raw `file://` URIs instead of `content://` URIs.
- **Proposed solution:** Register `FileProvider` (`${applicationId}.fileprovider`) with scoped `<files-path>` / `<cache-path>`, add a helper to convert `file://` URIs to `content://` with `FLAG_GRANT_READ_URI_PERMISSION`, and pass `ClipData` for Android 11+ chooser previews.
- **Testing requirements:** Share saved PDF/image/text from both `FilesScreen` and `FileViewerScreen` on Android 8–16; verify no `FileUriExposedException`.
- **Resolution status:** **OPEN**

### `BUG-003` — PDF Watermark & Page Numbers crash on Unicode / Hindi / Devanagari text
- **Affected module:** `:conversion:pdf` (`PdfConversionEngine.kt:453-465`)
- **Severity:** **HIGH**
- **Description:** `cs.setFont(PDType1Font.HELVETICA_BOLD, ...)` supports only WinAnsiEncoding (ISO-8859-1 subset). Entering Hindi/Devanagari, emoji, smart quotes, or other non-Latin glyphs throws `IllegalArgumentException`.
- **Reproduction steps:** Open PDF → Watermark → enter Hindi text (e.g., `"गोपनीय"`) or an emoji → execute.
- **Root cause:** Hardcoded `PDType1Font.HELVETICA_BOLD` instead of an embedded Unicode TTF (`PDType0Font.load`) or safe fallback validation.
- **Proposed solution:** Bundle or load a permissive-license TTF font (e.g., Noto Sans / Noto Sans Devanagari subset) via `PDType0Font.load`, or detect unencodable glyphs upfront and surface an actionable `ErrorCode.CONVERSION_FAILED` message before writing.
- **Testing requirements:** Unit test with Latin, Hindi Devanagari, smart quotes, and emoji watermark strings verifying valid PDF output.
- **Resolution status:** **OPEN**

### `BUG-004` — `ConversionWorker` unused & `ConversionOrchestrator` ignores sniffed file format
- **Affected module:** `:conversion:core` (`ConversionOrchestrator.kt:71-77`, `ConversionWorker.kt`), all feature screens
- **Severity:** **HIGH**
- **Description:**
  1. `ConversionWorker` (WorkManager) is declared and Hilt-wired, but zero feature screens enqueue it — every conversion runs in Compose `rememberCoroutineScope()` and cancels on rotation, back navigation, or background kill.
  2. `ConversionOrchestrator.kt:71-77` calls `fileInspector.inspect(uri)` for size only and ignores `info.resolvedFormat`, blindly trusting `request.sourceFormat`.
- **Reproduction steps:** (1) Rename a JPEG to `.pdf` and run a PDF conversion — orchestrator accepts declared format. (2) Start a large batch image or PDF conversion and rotate screen or press Home — work cancels abruptly.
- **Root cause:** Feature screens call `orchestrator` directly from Composable scopes; `ConversionOrchestrator` never compares `info.resolvedFormat` against `request.sourceFormat`.
- **Proposed solution:** Enforce `info.resolvedFormat` validation (reject or remap mismatched extensions honestly with warning); migrate long-running conversions (multi-page PDF, batch image, compress) to ViewModel-owned jobs + `WorkManager` (`ConversionWorker`) with foreground progress & safe cancellation.
- **Testing requirements:** Unit test for mismatched extension rejection; instrumented/manual test verifying conversion survives rotation and backgrounding.
- **Resolution status:** **OPEN**

### `BUG-005` — Missing DB/History recording & synchronous Main-thread I/O
- **Affected module:** `:feature:pdf` (`PdfToolScreen.kt:447-520`), `:feature:document` (`DocumentToolScreen.kt`), `:feature:utilities` (`UtilitiesScreen.kt:399-415`), `:feature:image` (`ImageToolScreen.kt:104`)
- **Severity:** **HIGH**
- **Description:**
  1. `PdfToolScreen.kt:466-471` (`splitEveryPage`), `DocumentToolScreen.kt` (Office/Text/Archive outputs), and `UtilitiesScreen.kt` (QR & EXIF outputs) never insert into `FileRepository` or `ConversionHistoryRepository`.
  2. `UtilitiesScreen.kt:399-415` (`ExifMetadataView`) calls `copyUriToTempFile` on Main thread with no `try/catch`.
  3. `PdfToolScreen.kt:447-520` runs synchronous `copyUriToTempFile` calls outside `withContext(Dispatchers.IO)`.
  4. `ImageToolScreen.kt:104` calls `fileInspector.inspect(uri.toString())` inside `scope.launch` on Main dispatcher.
- **Reproduction steps:** Run Split-Every-Page, DOCX→TXT, or QR Generator and check Home/Files/History — outputs are absent. Pick a large file in EXIF Viewer or PDF Tools — triggers ANR risk / StrictMode disk-read violation.
- **Root cause:** Inconsistent manual persistence & dispatcher switching across feature screens.
- **Proposed solution:** Move all file copying/inspection strictly to `Dispatchers.IO` with structured `runCatching` error handling, and route every persisted output through a shared `recordOutput(...)` helper.
- **Testing requirements:** StrictMode `detectDiskReads()`/`detectDiskWrites()` audit + verify every tool creates a History & File record.
- **Resolution status:** **OPEN**

### `BUG-006` — `FileViewerScreen` temp leak, bitmap lifecycle leak & no encrypted PDF prompt
- **Affected module:** `:feature:files` (`FileViewerScreen.kt:152-177`)
- **Severity:** **HIGH**
- **Description:**
  1. `currentJobDir` is only deleted when opening a *different* URI (`FileViewerScreen.kt:156`), never when leaving the screen (`DisposableEffect.onDispose`).
  2. `ViewerContent.ImageDoc.bitmap` is never recycled when replaced or disposed.
  3. Encrypted PDFs fail with a generic `PdfRenderer` error with no password input dialog.
- **Reproduction steps:** Open several large PDFs/images and navigate back repeatedly — cache temp dirs grow until app restart/cleanup; open a password-protected PDF — fails without prompting for password.
- **Root cause:** Missing `DisposableEffect` cleanup and missing `SecurityException`/password check via `PDFBox`.
- **Proposed solution:** Add `DisposableEffect` to delete `currentJobDir` and recycle active `Bitmap`s (once Compose stops referencing them); catch encrypted PDF `SecurityException` and display a password prompt backed by `PDFBox` decryption to temp file.
- **Testing requirements:** Verify cache directory empty after back navigation; verify password-protected PDF opens cleanly with correct password and rejects wrong password safely.
- **Resolution status:** **OPEN**

### `BUG-007` — `stripMetadata = false` is a no-op & Main-thread LCS diff
- **Affected module:** `:conversion:image` (`ImageConversionEngine.kt`), `:feature:utilities` (`UtilitiesScreen.kt:242`)
- **Severity:** **MEDIUM**
- **Description:**
  1. Unchecking "Remove EXIF / GPS metadata" in `ImageToolScreen` still strips all EXIF/GPS metadata because `Bitmap.compress` drops metadata tags unconditionally.
  2. `UtilitiesScreen.kt:242` runs `TextUtilities.diffLines` (up to 500×500 DP = 250k operations) synchronously inside `remember(left, right)` on Main thread.
- **Reproduction steps:** (1) Convert a geotagged JPEG with "Remove EXIF/GPS" unchecked — output has no GPS/camera EXIF. (2) Paste two 500-line texts in Text Compare — causes frame drops on UI thread.
- **Root cause:** Missing `ExifInterface` tag copy when `stripMetadata == false`; diff computed directly during Compose composition.
- **Proposed solution:** Copy safe non-orientation EXIF tags via `ExifInterface` when `stripMetadata == false` (or explicitly disclose when format doesn't support EXIF, e.g. PNG); compute `diffLines` off Main thread via `LaunchedEffect` + `withContext(Dispatchers.Default)`.
- **Testing requirements:** Round-trip EXIF retention test on JPEG; jank-free Text Compare benchmark with 500-line inputs.
- **Resolution status:** **OPEN**

### `BUG-008` — Persisted Settings defaults are not wired into screens
- **Affected module:** `:feature:settings`, `:feature:image`, `:feature:pdf`, `:app`
- **Severity:** **MEDIUM**
- **Description:** `SettingsScreen` saves `default_image_quality`, `default_pdf_compression`, `strip_metadata_default`, and `app_language` (`en`/`hi`) to DataStore (`DataStoreSettingsRepository.kt:25-32`), but tool screens hardcode their own defaults and `app_language` never switches Android locale (`AppCompatDelegate.setApplicationLocales`).
- **Reproduction steps:** Change default image quality to `60%` or language to Hindi in Settings → open Image Converter or return Home — defaults remain `88%`/`65%` and UI stays in English.
- **Root cause:** Feature ViewModels do not collect `SettingsRepository`; no `AppCompatDelegate` / `LocaleManager` hook exists.
- **Proposed solution:** Inject `SettingsRepository` into tool ViewModels to initialize defaults; wire per-app language via `AppCompatDelegate.setApplicationLocales` (API 33+ native + AppCompat backport) once Hindi `values-hi/strings.xml` resources are added.
- **Testing requirements:** Change each setting, relaunch affected screen, verify initial values and locale match DataStore.
- **Resolution status:** **OPEN**

### `BUG-009` — Home picker drops URI, pre-API 35 encrypted PDF rendering gap, & duplicate page refs
- **Affected module:** `:feature:home` (`HomeScreen.kt:531`), `:conversion:pdf` (`PdfConversionEngine.kt:425-434`)
- **Severity:** **MEDIUM**
- **Description:**
  1. Selecting a file in `HomeScreen`'s "Pick File & Convert" sheet navigates to `"pdf/to_image"`, `"image/convert"`, etc. without passing the selected `uri`, forcing users to re-pick the file.
  2. `pdfToImages` and `compressPdf` rely on native `PdfRenderer` with no password path on API 26–34.
  3. `organizePdf` adds `src.getPage(idx)` by reference without cloning when duplicate indices are supplied.
- **Reproduction steps:** Use Home → Pick File → select PDF → tap "PDF to JPG" → destination screen starts empty. Call `organizePdf` with `[0, 0]` to duplicate page 1.
- **Root cause:** Route definitions lack optional `?uri=` parameter; `organizePdf` skips page cloning; `PdfRenderer` doesn't accept passwords prior to API 35.
- **Proposed solution:** Add optional `?uri={uri}` to conversion tool routes and pre-populate selected file; clone/import pages safely for duplicate indices; add optional password decryption helper via `PDFBox` before `PdfRenderer`.
- **Testing requirements:** End-to-end navigation test from Home sheet verifying selected URI arrives; unit test for duplicate page indices `[0, 0]`.
- **Resolution status:** **OPEN**

### `BUG-010` — Activity scope leak, URI state loss on process death, query encoding & broad manifest filters
- **Affected module:** `:app` (`MainActivity.kt:67-68,143,212,233`, `AndroidManifest.xml:42-72`)
- **Severity:** **MEDIUM**
- **Description:**
  1. `MainActivity.kt:67` uses an unbounded `CoroutineScope(SupervisorJob() + Dispatchers.IO)` instead of `lifecycleScope`.
  2. `incomingExternalUri` is plain activity state (`mutableStateOf`), lost on process death before `LaunchedEffect` runs.
  3. NavHost routes use `URLEncoder`/`URLDecoder` (turns spaces into `+`) instead of `Uri.encode`/`Uri.decode`.
  4. `AndroidManifest.xml:71` includes `<data android:mimeType="*/*" />` in `ACTION_SEND` (shows DocuSuite in unrelated share sheets) and mixes `content` + `file` with `application/octet-stream` in `ACTION_VIEW`.
- **Reproduction steps:** Share a video/audio/app link — DocuSuite appears in the share sheet.
- **Root cause:** Quick initial scaffolding of `MainActivity` and `AndroidManifest.xml`.
- **Proposed solution:** Replace `appScope` with `lifecycleScope`; store pending URI in `SavedStateHandle`/Intent flag; switch to `Uri.encode`/`Uri.decode`; tighten `SEND` intent filters to supported document/image/archive MIME types.
- **Testing requirements:** Process-death test (`adb shell am kill`); verify share sheet filtering on Android 14–16.
- **Resolution status:** **OPEN**

### `BUG-011` — `PhotoEditorDialog` bitmap reallocation & unrotated crop tab state
- **Affected module:** `:feature:scanner` (`PhotoEditorDialog.kt:167-179`)
- **Severity:** **MEDIUM**
- **Description:** Dewarped `1280px` bitmaps are reallocated repeatedly without explicit recycling during slider/corner interaction, and rotating in the `Mirror` tab then switching back to `Auto Crop` displays the unrotated source crop image.
- **Reproduction steps:** Capture a document → open Editor → rotate 90° in Mirror tab → switch back to Auto Crop tab.
- **Root cause:** Rotation state is applied after the crop preview rather than feeding into the crop source bitmap; previous temporary dewarped bitmaps wait for GC.
- **Proposed solution:** Decompose `PhotoEditorDialog` into smaller state holders, reuse/recycle superseded preview bitmaps safely (after state swap), and keep crop coordinates synchronized with current rotation.
- **Testing requirements:** Manual/UI test across Auto Crop → Rotate → Mirror → Auto Crop → Freehand Draw → Save; monitor heap usage in Android Studio Profiler.
- **Resolution status:** **OPEN**

---

## 2. Suspected / Unverified Risks (Not Yet Confirmed Runtime Bugs)

| ID | Affected Module | Risk Description | Recommended Verification |
|---|---|---|---|
| `RISK-001` | `:conversion:pdf` | `PdfConversionEngine.compressPdf` rasterizes pages via `PdfRenderer`, which can occasionally *increase* output size on small vector/text-only PDFs if not compared honestly (UI warns, needs test corpus). | Test on 10 KB vector PDF + 5 MB scanned PDF |
| `RISK-002` | `:conversion:office` | `OfficeDocumentExtractor` parses XML with DOM (`DocumentBuilderFactory`) inside `SafeArchiveGuard` limits; large XLSX sheets could still cause high heap spikes. | Benchmark with 10 MB / 50k-row XLSX |
| `RISK-003` | `:conversion:archive` | `extractGzipSafely` enforces `checkSingleEntryBytes` and `checkTotalBytes`, but lacks a compression-ratio check on GZIP stream. | Test with crafted high-ratio `.gz` file |
| `RISK-004` | `:app` / CI | GitHub Actions uses Node-20-deprecated actions (`checkout@v4`, `setup-java@v4`, `upload-artifact@v4`, `setup-android@v3`, `setup-gradle@v4`). Non-blocking today; may fail when GitHub removes Node 20 runner support. | Upgrade to current major tags |

---

## 3. Environment & Dependency Issues (Non-App Bugs)

| ID | Category | Description | Status |
|---|---|---|---|
| `SEC-001` | Security / Supply Chain | `pdfbox-android:2.0.27.0` (last released Jan 2023) pulls an older transitive `org.bouncycastle` version with known CVEs. See `SECURITY_AUDIT.md`. | **OPEN** (resolve before Play Store prod) |
| `ENV-001` | Dev Environment | Local VM egress IP gets HTTP 429 from `repo.maven.apache.org`. All Gradle builds/tests run on GitHub Actions CI. | Workaround active |
| `ENV-002` | Dev Environment | No Android emulator or ADB device attached in this VM; physical-device testing performed by project owner. | Open constraint |
