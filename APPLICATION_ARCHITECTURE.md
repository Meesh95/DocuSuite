# DocuSuite 2.0 — Application Architecture

> **Source of Truth:** Direct inspection of commit `815fb38` (`23` Gradle modules).

---

## 1. Module Topology

```mermaid
graph TD
    app[":app<br/>MainActivity, DocuSuiteApplication,<br/>NavHost, Manifest, Icons"]

    subgraph Features["Feature Modules (Jetpack Compose + Hilt ViewModels)"]
        fHome[":feature:home"]
        fTools[":feature:tools"]
        fFiles[":feature:files<br/>FilesScreen + FileViewerScreen"]
        fSettings[":feature:settings"]
        fPdf[":feature:pdf"]
        fImage[":feature:image"]
        fDoc[":feature:document"]
        fScan[":feature:scanner<br/>ScannerScreen + PhotoEditorDialog"]
        fUtil[":feature:utilities"]
    end

    subgraph Conversion["Conversion Engines & Orchestration"]
        cCore[":conversion:core<br/>ConversionOrchestrator, Registry,<br/>ConversionWorker (UNUSED)"]
        cPdf[":conversion:pdf<br/>PdfConversionEngine"]
        cImg[":conversion:image<br/>ImageConversionEngine"]
        cText[":conversion:text<br/>TextTransformer & Engine"]
        cOffice[":conversion:office<br/>OfficeDocumentExtractor"]
        cArch[":conversion:archive<br/>ArchiveProcessor"]
    end

    subgraph DataDomain["Domain & Data Layers"]
        domain[":domain<br/>Models, Repository Interfaces,<br/>Use Cases, ConversionEngine Contract"]
        data[":data<br/>Room DB v1, DAOs, Repositories,<br/>DataStore Settings"]
    end

    subgraph Core["Core Shared Modules"]
        coreDesign[":core:design<br/>M3 Theme & Shared Components"]
        coreFile[":core:file<br/>SafFileInspector, OutputSaver,<br/>TempFileManager"]
        coreSec[":core:security<br/>FileSignatureDetector, SafeArchiveGuard"]
        coreErr[":core:error<br/>ErrorCode, AppException"]
        coreCommon[":core:common<br/>Formatters, Extensions"]
    end

    app --> Features
    app --> data
    app --> cCore
    app --> cPdf
    app --> cImg
    app --> cText
    app --> cOffice
    app --> cArch

    Features --> domain
    Features --> coreDesign
    Features --> coreFile
    Features --> coreSec
    Features --> coreErr
    Features --> coreCommon
    fPdf --> cCore
    fPdf --> cPdf
    fImage --> cCore
    fImage --> cImg
    fDoc --> cCore
    fDoc --> cText
    fDoc --> cOffice
    fDoc --> cArch
    fFiles --> cOffice
    fFiles --> cArch

    cPdf --> cCore
    cImg --> cCore
    cText --> cCore
    cOffice --> cCore
    cArch --> cCore
    cCore --> domain
    cCore --> coreFile
    cCore --> coreSec
    cCore --> coreErr

    data --> domain
    data --> coreFile
    coreFile --> coreSec
    coreFile --> coreErr
    coreFile --> domain
```

---

## 2. Entry Points & DI Wiring

- **Application Class:** `app/.../DocuSuiteApplication.kt` (Hilt `@HiltAndroidApp`, WorkManager `Configuration.Provider` using `HiltWorkerFactory` — **note:** `ConversionWorker` is wired here but never scheduled by feature screens).
- **Single Activity:** [`MainActivity.kt`](app/src/main/kotlin/com/docusuite/app/MainActivity.kt) (`@AndroidEntryPoint`, `launchMode="singleTop"`, `enableEdgeToEdge()`, `installSplashScreen()`).
  - Extracts `ACTION_VIEW` (`intent.data`) and `ACTION_SEND` (`Intent.EXTRA_STREAM`) URIs into in-memory `incomingExternalUri`.
  - Uses an activity-owned `CoroutineScope(SupervisorJob() + Dispatchers.IO)` (`MainActivity.kt:67`) for onboarding dismissal (not lifecycle-scoped; tracked as `BUG-010`).
  - Observes `settingsRepository.observeSettings()` via `collectAsStateWithLifecycle(initialValue = UserSettings())`.
- **Theme:** `:core:design` `DocuSuiteTheme` (Material 3, warm orange palette, Light / Dark / System modes).

---

## 3. Navigation Graph

Four primary bottom-bar tabs (`TopTab` enum in `MainActivity.kt:118-127`):

| Route | Screen | Bottom Bar Visible |
|---|---|---|
| `tab/home` | `HomeScreen` | Yes |
| `tab/tools` | `ToolsScreen` | Yes |
| `tab/files` | `FilesScreen` | Yes |
| `tab/settings` | `SettingsScreen` | Yes |
| `files/viewer?uri={uri}` | `FileViewerScreen` | No |
| `pdf/{mode}` | `PdfToolScreen` | No |
| `image/{mode}` | `ImageToolScreen` | No |
| `document/{mode}` | `DocumentToolScreen` | No |
| `scanner/{mode}` | `ScannerScreen` | No |
| `utilities/{mode}` | `UtilitiesScreen` | No |

Observed routing flaws:
- `MainActivity.kt:143,212,233` use `URLEncoder`/`URLDecoder` instead of `Uri.encode`/`Uri.decode` for NavHost query parameters (`BUG-010`).
- `HomeScreen.kt:531` navigates to `opt.route` without forwarding the user-selected document URI (`BUG-009`).

---

## 4. Actual Runtime Conversion Data Flow

```mermaid
sequenceDiagram
    participant UI as Feature Screen<br/>(rememberCoroutineScope)
    participant SAF as SafFileInspector<br/>(:core:file)
    participant Orch as ConversionOrchestrator<br/>(:conversion:core)
    participant Eng as ConversionEngine<br/>(pdf/image/text/office)
    participant Save as OutputSaver<br/>(:core:file)
    participant DB as Room DB<br/>(:data)

    UI->>SAF: inspect(sourceUri)
    SAF-->>UI: InspectedFile (size, mime, magic-byte signature)
    UI->>Orch: execute(ConversionRequest)
    Note over Orch: BUG-004: inspects size only;<br/>ignores info.resolvedFormat!
    Orch->>Eng: convert(request, tempDir, progressCb)
    Eng-->>Orch: temp output file
    Orch->>Save: saveFile(tempFile, targetName, mimeType)
    Note over Save: BUG-002: fallback returns<br/>file:// URI (Uri.fromFile)
    Save-->>Orch: SavedFile (uri, sizeBytes)
    Orch->>DB: record History + FileRecord
    Note over UI: BUG-005: Several bypass flows<br/>(splitEveryPage, DocumentToolScreen,<br/>QR/EXIF) skip DB recording!
    Orch-->>UI: ConversionResult
```

---

## 5. Key Architectural Gaps Identified

1. **Direct-call bypassing of `ConversionOrchestrator` & `ConversionWorker`:** PDF toolkit operations, archive extraction, QR generation, and EXIF stripping execute inside Compose `rememberCoroutineScope()` rather than durable ViewModel/WorkManager scopes.
2. **In-process document viewers lack a unified `DocumentViewerRouter`:** `FileViewerScreen` (656 LOC) embeds PDF, Image, Text, OOXML, and Archive branches in a single `when` block inside a Composable screen.
3. **No document versioning layer:** Edits/conversions create standalone files or overwrite previews; there is no `document_versions` Room entity or history restoration API.
4. **No external/cloud engine adapter wired yet:** `ExternalOfficeRenderAdapter` exists strictly as an explicit throwing stub (`ErrorCode.REQUIRES_EXTERNAL_ENGINE`) to prevent silent uploads or fake Office-to-PDF rendering.
