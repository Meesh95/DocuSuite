# Architecture — DocuSuite

## 1. Architectural Pattern

DocuSuite uses **Clean Architecture + MVVM** across a **multi-module Gradle Kotlin DSL** Android project. Business logic and conversion engines are strictly isolated from Jetpack Compose UI and ViewModels.

Future-ready for Web, Windows Desktop, and iOS: `:core:common`, `:core:error`, `:core:security`, `:domain`, `:conversion:text`, `:conversion:office`, and `:conversion:archive` are designed as **pure Kotlin/JVM modules** with zero Android framework imports (easy to migrate to Kotlin Multiplatform later).

## 2. Module Graph

```text
DocumentUtility/
├── app/                     # Hilt app, MainActivity, Navigation graph, Play Store release configs
├── core/
│   ├── common/              # [JVM] Result, AppDispatchers, formatters, extensions
│   ├── error/               # [JVM] ErrorCode taxonomy, AppError, user-facing message mapper
│   ├── security/            # [JVM] FileSignatureDetector, SafeArchiveGuard, FilenameSanitizer
│   ├── file/                # [Android] SAF inspector, OutputSaver, TempFileManager, StorageChecker
│   └── design/              # [Android] Material 3 theme (light/dark/system), typography, components
├── domain/                  # [JVM] Models, repository interfaces, ConversionEngine, use cases
├── data/                    # [Android] Room DB (v1), DataStore prefs, repository impls, Hilt module
├── conversion/
│   ├── core/                # [Android] ConversionRegistry, Orchestrator, ConversionWorker (WorkManager)
│   ├── image/               # [Android] Bitmap/WebP/PNG/JPG/BMP converter, resize/crop/filter/compress
│   ├── pdf/                 # [Android] PdfRenderer + PdfDocument + PdfBox-Android toolkit
│   ├── text/                # [JVM+Android] TXT/MD/HTML transforms + Android PDF text renderer
│   ├── office/              # [JVM] Offline OOXML ZIP/XML extractors (DOCX/XLSX/PPTX) + explicit guard
│   └── archive/             # [JVM] Security-hardened ZIP/TAR/GZIP inspect, extract & create
├── feature/
│   ├── home/                # Home dashboard, search, recents, quick shortcuts
│   ├── tools/               # Categorized tool browser & search
│   ├── files/               # Managed files, starred, scans, history, sort/filter/delete/share
│   ├── settings/            # Theme, language, defaults, storage cleanup, privacy policy, about
│   ├── pdf/                 # Merge, split, compress, rotate/organize, watermark, security, metadata
│   ├── image/               # Convert, resize, edit/filters, compress, batch processing
│   ├── document/            # Text/MD/HTML/Office/Archive converter UI
│   ├── scanner/             # CameraX scanner, enhancement presets, multi-page PDF export, ML Kit OCR
│   └── utilities/           # QR/barcode generator, word counter, text diff, file info, metadata
└── docs/                    # PRD, compatibility matrix, privacy policy, Play Store checklist
```

## 3. Dependency Rules

- `:app` may depend on `:feature:*`, `:conversion:*`, `:data`, `:domain`, `:core:*`.
- `:feature:*` may depend on `:domain`, `:core:design`, `:core:common`, `:core:error`, `:core:file`, `:core:security` (and `:conversion:*` only via `:domain` interfaces injected by Hilt).
- `:conversion:*` may depend on `:domain`, `:core:common`, `:core:error`, `:core:security`, `:core:file`.
- `:data` implements `:domain` repository interfaces.
- `:domain` depends only on `:core:common` and `:core:error` (zero Android imports).

## 4. Conversion Engine Architecture

All conversions flow through the common contract in `:domain`:

```kotlin
interface ConversionEngine {
    val engineId: String
    fun supports(sourceFormat: FileFormat, targetFormat: FileFormat): Boolean
    suspend fun convert(
        request: ConversionRequest,
        onProgress: (ConversionProgress) -> Unit = {}
    ): ConversionResult
}
```

### Standard 14-Step Processing Pipeline (`ConversionOrchestrator`)
1. Receive `ConversionRequest` with source URI(s), requested format, options, output name, destination.
2. Validate file existence and read access via SAF.
3. Detect actual file format using magic-byte signatures (`FileSignatureDetector`) — never trust extension alone.
4. Resolve matching `ConversionEngine` from `ConversionRegistry`; reject unsupported pairs with `UNSUPPORTED_FORMAT`.
5. Validate conversion parameters (DPI, quality 1–100, page ranges, target dimensions).
6. Check free storage headroom via `StorageChecker`; fail fast with `STORAGE_INSUFFICIENT`.
7. Dispatch execution off the main thread (`AppDispatchers.io` / `default`) or via `WorkManager` (`ConversionWorker`).
8. Emit genuine progress updates (e.g., `pageIndex / totalPages`, `fileIndex / totalFiles`) or honest indeterminate state.
9. Execute conversion inside the engine with structured cancellation (`ensureActive()`).
10. Validate generated output (exists, non-empty, signature/readability check); fail with `OUTPUT_VALIDATION_FAILED` if invalid.
11. Persist output to user-selected SAF destination or `MediaStore` / app-managed output directory.
12. Record entry in `ConversionHistoryEntity` and `FileEntity` in Room.
13. Clean up temporary processing files safely in `finally`.
14. Return structured `ConversionResult.Success` or `ConversionResult.Failure`.

## 5. Storage Architecture

- **No broad storage permissions** (`MANAGE_EXTERNAL_STORAGE` is NOT requested — fully Play Store compliant).
- Uses **Storage Access Framework** (`OpenDocument`, `OpenMultipleDocuments`, `CreateDocument`, `OpenDocumentTree`) with persistable URI permissions when requested.
- Temporary scratch files live exclusively under `context.cacheDir/docusuite_tmp/<jobId>/` and are deleted after each job plus swept on startup for files older than 24h.
- Original user files are never modified or deleted unless the user explicitly invokes delete on an app-managed output.

## 6. Database Schema (`DocumentUtilityDatabase`, Room v1)

- **`files` (`FileEntity`)**: `id`, `displayName`, `mimeType`, `extension`, `fileSize`, `sourceUri`, `createdAt`, `modifiedAt`, `category`, `isStarred`.
- **`conversion_history` (`ConversionHistoryEntity`)**: `id`, `sourceFileName`, `sourceFormat`, `targetFormat`, `outputUri`, `outputFileName`, `outputSize`, `conversionStatus`, `conversionDurationMs`, `createdAt`, `errorCode`, `errorMessage`.
- **`scan_documents` (`ScanDocumentEntity`)**: `id`, `documentName`, `pageCount`, `createdAt`, `modifiedAt`, `exportUri`, `ocrLanguage`, `extractedTextPreview`.
- **Preferences (`UserPreferencesDataStore`)**: `themeMode`, `applicationLanguage`, `defaultImageQuality`, `defaultPdfCompression`, `preferredImageFormat`, `defaultSaveBehavior`, `stripExifByDefault`, `onboardingCompleted`.

Schema exports are enabled (`room.schemaLocation`) and destructive migration fallback is disabled in production builds to protect user data.

## 7. Security Boundaries

- **Magic-byte sniffing** (`FileSignatureDetector`) protects against spoofed extensions/MIME types.
- **Archive hardening** (`SafeArchiveGuard`) blocks:
  - Path traversal / ZIP Slip (`../`, absolute paths, canonical prefix escapes, null bytes, backslash tricks)
  - Oversized individual files (default cap: 100 MB) and total extracted bytes (default cap: 250 MB)
  - Excessive entry count (default cap: 5,000 entries)
  - Extreme compression ratios / ZIP bombs (default cap: 100:1)
- **Sensitive logging guard**: Document contents, passwords, and raw user URI paths are never written to logs.
- **Password handling**: PDF passwords are passed as `CharArray`/transient parameters, never stored in Room or DataStore, and cleared after use.
- **Network security**: `network_security_config.xml` enforces HTTPS-only (`cleartextTrafficPermitted="false"`). No `INTERNET` permission is required for MVP local features (declared only if/when cloud/analytics/billing is explicitly added by the owner).

## 8. Error Handling Taxonomy

All errors map cleanly through `ErrorCode` in `:core:error`:
`UNSUPPORTED_FORMAT`, `INVALID_FILE`, `FILE_NOT_FOUND`, `FILE_ACCESS_DENIED`, `STORAGE_INSUFFICIENT`, `PASSWORD_REQUIRED`, `INVALID_PASSWORD`, `CONVERSION_FAILED`, `PROCESS_CANCELLED`, `OUT_OF_MEMORY`, `OUTPUT_VALIDATION_FAILED`, `ARCHIVE_UNSAFE`, `REQUIRES_EXTERNAL_ENGINE`, `MODEL_UNAVAILABLE`.
