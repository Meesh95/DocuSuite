# DocuSuite 2.0 — Project Status

> **Last Updated:** 2026-12-28  
> **App Version:** `0.4.0-alpha` (`versionCode = 5`, commit `180cf91`, CI [`52302377263`](https://github.com/Meesh95/DocuSuite/actions/runs/52302377263) **GREEN** in `3m37s`, APK `31,386,278` bytes / ~29.9 MB)

---

## Owner Decisions Locked
- **Branding:** **`DocuSuite`** (icon regenerated with trailing `"e"` and bottom-right sparkle removed — spotless full-bleed orange).
- **Office Editing Direction (Phase 4):** **Offline-first** (evaluate **Univer Apache 2.0 core** in `WebView` + streaming OOXML readers; no mandatory cloud server).

## Phase Progress
- **Stage 1 — Phase Zero Application Audit:** **COMPLETED** (`d1f15e8`)
- **Stage 2 — Technology & Repository Research:** **COMPLETED** (`d1f15e8`)
- **Stage 3 — Phase 1 Stabilisation (`v0.4.0-alpha`):** **COMPLETED & CI GREEN** (`180cf91`, run [`52302377263`](https://github.com/Meesh95/DocuSuite/actions/runs/52302377263))
  - `BUG-001` **FIXED:** Archive extraction persists all extracted files via `OutputSaver` (optional custom SAF folder) *before* deleting `jobDir`.
  - `BUG-002` **FIXED:** `FileProvider` + `res/xml/file_paths.xml` + `OutputSaver.toShareableUri(...)` + `ClipData` in `FilesScreen` & `FileViewerScreen`.
  - `BUG-003` **FIXED:** Hindi/Devanagari/Unicode PDF watermarks render cleanly via shaped Android bitmap overlay (`LosslessFactory`) with strict ASCII vector fast-path.
  - `BUG-004` **PARTIAL FIXED:** `ConversionOrchestrator` now enforces magic-byte `resolvedFormat` validation. (`ConversionWorker` WorkManager wiring moves to Phase 2.)
  - `BUG-005` **FIXED:** All `copyUriToTempFile`/`inspect` calls moved to `Dispatchers.IO`; `splitEveryPage`, `DocumentToolScreen`, QR & EXIF tools now log to Room DB/history.
  - `BUG-006` **FIXED:** `FileViewerScreen` adds `DisposableEffect` temp/bitmap cleanup and password prompt for encrypted PDFs (`PDFBox` decryption).
  - `BUG-007` **FIXED:** `ImageConversionEngine` preserves safe EXIF tags when `stripMetadata == false` (JPEG); `diffLines` runs on `Dispatchers.Default`.
  - `BUG-008` **FIXED:** DataStore defaults wired into `PdfToolScreen`/`ImageToolScreen`; Android 13+ `LocaleManager` synced to `applicationLanguage`.
  - `BUG-009` **FIXED:** `HomeScreen` conversion sheet forwards `?uri=` to `pdf/`, `image/`, `document/` routes; `organizePdf` clones pages via `importPage`; `pdfToImages`/`compressPdf` accept passwords.
  - `BUG-010` **FIXED:** `MainActivity` uses `lifecycleScope`, preserves pending external URI across process death, switches to `Uri.encode`/`Uri.decode`, removes `*/*` from `ACTION_SEND`.
  - `BUG-011` **FIXED:** `PhotoEditorDialog` recycles superseded dewarped bitmaps via `awaitDispose` and clarifies crop orientation order when rotation is pending.
  - **CI Audits Added:**
    - `SEC-001` exact versions confirmed: `org.bouncycastle:{bcprov,bcpkix,bcutil}-jdk15to18:1.72` (upgrade/pin in Phase 2).
    - **16 KB page-size alignment:** `zipalign -c -P 16 -v 4 app-debug.apk` → **`Verification succesful`**.

## Active Environment Constraints
- `ENV-001`: Local VM blocked with HTTP 429 on Maven Central — GitHub Actions CI handles all Gradle builds & tests.
- `ENV-002`: No emulator/ADB device attached in VM — physical-device verification of `v0.4.0-alpha` pending owner sideload test.

## Next Exact Step — Stage 3, Phase 2
1. Pin patched `org.bouncycastle:*-jdk15to18` (`SEC-001`) and verify PDF encryption/decryption.
2. Wire `ConversionWorker` (WorkManager) for durable multi-page PDF exports, compression, and batch image conversions.
3. Decompose oversized files (`ScannerScreen.kt`, `PhotoEditorDialog.kt`, `FileViewerScreen.kt` → `DocumentViewerRouter`).
4. Add PDF thumbnail `LruCache`, commit Room `1.json` schema, and begin **Phase 3 Offline Readers** (PDF.js + streaming OOXML `XmlPullParser` readers).
