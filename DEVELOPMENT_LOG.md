# DocuSuite 2.0 — Development Log

Chronological record of project commits and audit milestones.

---

## `374cda8` — `v0.4.1-alpha` Real-Device Fixes (CI Run [`52315723811`](https://github.com/Meesh95/DocuSuite/actions/runs/52315723811): SUCCESS, `2m55s`, `31,398,603` bytes)
- Switched `OutputSaver` default output on Android 10+ (API 29+) to **public `Downloads/DocuSuite/` via `MediaStore.Downloads`** (zero storage permissions needed, instantly visible in phone Files/Downloads app).
- Fixed infinite language-switching blinking loop (`MainActivity` no longer calls `LocaleManager` on `initialValue = UserSettings()`; `SettingsScreen` applies locale once only on explicit user tap).
- Hardened `SafFileInspector` (don't fail `inspect()` when OEM `OpenableColumns` query throws if `openInputStream` works; added `takePersistableReadPermission` / `takePersistableReadWritePermission` and wired across `Home`, `FileViewer`, `PdfTool`, `ImageTool`, `DocumentTool`, and `Utilities`).
- Hardened `compressPdf` (clamp `≤ 2200px`, verify non-empty output) and `compressToTargetSize` (verify non-empty bytes).
- Wired `onTaskCompleted` auto-return to **Home** with Toast + green banner right above **Recent Work** across PDF, Image, Document/Archive, Scanner (PDF, OCR TXT + DB log, standalone edit), and Utilities (QR/EXIF).

## `180cf91` — `v0.4.0-alpha` Phase 1 Stabilisation (CI Run [`52302377263`](https://github.com/Meesh95/DocuSuite/actions/runs/52302377263): SUCCESS, `3m37s`, `31,386,278` bytes)
- Fixed `BUG-001` (archive extraction persists files before deleting `jobDir`, optional SAF folder picker).
- Fixed `BUG-002` (`FileProvider` + `file_paths.xml` + `toShareableUri` + `ClipData` share intents).
- Fixed `BUG-003` (Unicode/Hindi PDF watermarks via shaped Android bitmap overlay + strict ASCII vector fast-path).
- Fixed `BUG-004` (partial: `ConversionOrchestrator` validates magic-byte `resolvedFormat`).
- Fixed `BUG-005` (`Dispatchers.IO` across PDF/Image/Document/Utilities + DB/history logging for `splitEveryPage`, Office/Text/Archive, QR, and EXIF outputs).
- Fixed `BUG-006` (`FileViewerScreen` `DisposableEffect` cleanup + encrypted PDF password dialog).
- Fixed `BUG-007` (EXIF preservation when `stripMetadata == false` on JPEG; `diffLines` on `Dispatchers.Default`).
- Fixed `BUG-008` (DataStore defaults wired to tool screens; Android 13+ `LocaleManager` synced).
- Fixed `BUG-009` (`HomeScreen` `?uri=` handoff, `organizePdf` `importPage` cloning, password decryption helper).
- Fixed `BUG-010` (`MainActivity` `lifecycleScope`, `onSaveInstanceState`, `Uri.encode`/`Uri.decode`, tightened `ACTION_SEND`).
- Fixed `BUG-011` (`PhotoEditorDialog` dewarp bitmap recycling + crop rotation note).
- Regenerated custom glossy orange icon with exact **`DocuSuite`** spelling (removed corner sparkle).
- Added CI audit steps: confirmed `org.bouncycastle:*-jdk15to18:1.72` (`SEC-001`) and `zipalign -c -P 16 -v 4` **passed**.

## 2026-12-28 — DocuSuite 2.0 Stage 1 & Stage 2 Audit (Docs Only)
- Completed full Phase Zero static source audit of commit `815fb38` (`23` modules, `11,612` Kotlin LOC).
- Confirmed **11 bugs** (`BUG-001`–`BUG-011`), including 2 Critical (`BUG-001` archive extraction deleting its own output, `BUG-002` missing `FileProvider` share crash).
- Completed live Stage 2 research on ONLYOFFICE, Collabora Online, Univer, Stirling-PDF, PDF.js, Tesseract OCR, Apache POI (`6.0.1`), LibreOffice (`MPL 2.0`), `pdfbox-android`/BouncyCastle CVEs (`SEC-001`), and Google Play's **16 KB memory page-size deadline (February 1, 2027)**.
- Authored all 13 DocuSuite 2.0 audit documents without modifying application code.

## `815fb38` — `v0.3.0-alpha` (CI Run [`52123100810`](https://github.com/Meesh95/DocuSuite/actions/runs/52123100810): SUCCESS, `1m57s`, `31,417,056` bytes)
- Added custom glossy orange launcher icons (`mipmap-*`, `play_store_icon_512.png`, splash `#E07419`).
- Added Microsoft Lens-style auto-edge detection & 4-corner perspective dewarp (`DocumentGeometry.kt`).
- Added freehand pen/highlighter drawing in `PhotoEditorDialog.kt`.
- Simplified Home screen to 2 hero actions + dynamic file converter sheet + unified Recent Work.
- Warm orange Material 3 palette & smooth NavHost fade/slide transitions.

## `44f6b9e` — `v0.2.0-alpha` fix (CI Run [`52107981086`](https://github.com/Meesh95/DocuSuite/actions/runs/52107981086): SUCCESS, `2m14s`, `30,963,245` bytes)
- Restored `onOpenFile` parameter in `FilesScreen.kt` and fixed `loadPreview` named arg `rotationDegrees` in `PhotoEditorDialog.kt` (fixing CI failure `52107596074`).

## `c864f46` — `v0.2.0-alpha` (CI Run `52107596074`: FAILED)
- Added Universal File Reader (`FileViewerScreen.kt`), `VIEW`/`SEND` intent filters, and post-capture `PhotoEditorDialog.kt` (resize, color grading incl. warmth, mirroring/flip/rotate, save).

## `32e6613` — `v0.1.1-alpha` (CI Run [`52106612229`](https://github.com/Meesh95/DocuSuite/actions/runs/52106612229): SUCCESS, `2m1s`, `30,853,583` bytes)
- Fixed Document Scanner camera preview bug (`ScannerImageLoader`), added multi-shot continuous capture filmstrip and full-screen preview.

## `29b4d92` — Docs CI record `[skip ci]`
- Recorded green baseline CI run `51550022306`.

## `c8a784c` — CI fix (CI Run [`51550022306`](https://github.com/Meesh95/DocuSuite/actions/runs/51550022306): SUCCESS, `2m51s`, `30,775,837` bytes)
- Fixed cross-module smart cast in `ImageConversionEngine.kt:175` and updated `stripExtension` test assertion in `SecurityGuardsTest.kt:64` (fixing CI failure `51549337199`).

## `a6e1bb5` — GitHub Actions CI (CI Run `51549337199`: FAILED)
- Added `.github/workflows/android-ci.yml` for API 36 compilation, unit tests, and debug APK artifact generation.

## `d73ef87` — Initial Commit (`v0.1.0-alpha`)
- Created 23-module Clean Architecture Android project (97 files, 9,636 lines), engines, UI, unit tests, and Play Store baseline docs.
