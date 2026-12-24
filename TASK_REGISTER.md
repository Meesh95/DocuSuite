# Master Task Register — DocuSuite

Statuses: `NOT_STARTED` | `IN_PROGRESS` | `BLOCKED` | `COMPLETED` | `NEEDS_REVIEW`

| Task ID | Phase | Description | Dependencies | Priority | Status | Acceptance Criteria | Tests |
|---|---|---|---|---|---|---|---|
| T-001 | P0 | Inspect OS, JDK, Android SDK, Gradle, Git, disk, devices | None | P0 | COMPLETED | Full environment inventory recorded | Verified via shell |
| T-002 | P0 | Verify compatible SDK/AGP/Kotlin/AndroidX versions | T-001 | P0 | COMPLETED | API 36 requirement & artifact versions verified | Google Maven HTTP 200 |
| T-003 | P0 | Initialize Git repo, `.gitignore`, continuity docs | T-001 | P0 | COMPLETED | Git repo ready with all 7 continuity docs | `git status` |
| T-004 | P0 | Scaffold Gradle multi-module build & version catalog | T-002 | P0 | COMPLETED | 23 modules declared cleanly in `settings.gradle.kts` | Build check pending `ENV-001` |
| T-101 | P1 | Create PRD (`docs/PRD.md`) | T-003 | P0 | COMPLETED | MVP/R2/R3 scopes documented | Doc review |
| T-102 | P1 | Create Compatibility Matrix (`docs/COMPATIBILITY_MATRIX.md`) | T-101 | P0 | COMPLETED | Every supported/unsupported format listed honestly | Doc review |
| T-103 | P1 | Create Architecture doc (`ARCHITECTURE.md`) | T-003 | P0 | COMPLETED | Layers, pipeline, DB, security documented | Doc review |
| T-104 | P1 | Create Privacy Policy & Play Store Checklist | T-101 | P0 | COMPLETED | Accurate offline-first disclosures | Doc review |
| T-201 | P2 | Material 3 design system (`:core:design`) | T-004 | P0 | COMPLETED | Light/dark/system theme, typography, reusable components | Needs Gradle build |
| T-202 | P2 | Bottom navigation & 4 main screens (Home, Tools, Files, Settings) | T-201 | P0 | COMPLETED | Working navigation & real empty states | Needs Gradle build |
| T-301 | P3 | Pure-Kotlin `:core:common`, `:core:error`, `:core:security` | T-004 | P0 | COMPLETED | Magic bytes, ZIP guard, sanitizer, ErrorCode | Unit tests written |
| T-302 | P3 | `:core:file` SAF picker, OutputSaver, TempFileManager, StorageChecker | T-301 | P0 | COMPLETED | Safe URI inspection, output write, temp cleanup | Needs Gradle build |
| T-303 | P3 | Room DB + DataStore (`:data`) | T-301 | P0 | COMPLETED | Entities, DAOs, schema export, preferences | Needs Gradle build |
| T-401 | P4 | Conversion engine contracts & use cases (`:domain`) | T-301 | P0 | COMPLETED | Engine, registry, request/result, validation | Unit tests written |
| T-402 | P4 | `:conversion:core` orchestrator + WorkManager worker | T-401, T-302, T-303 | P0 | COMPLETED | 14-step pipeline, progress, cancel, history | Needs Gradle build |
| T-501 | P5 | `:conversion:image` (JPG/PNG/WebP/BMP, resize, edit, compress, batch) | T-402 | P0 | COMPLETED | All conversions wired + real source format detection | Needs Gradle build |
| T-502 | P5 | `:conversion:pdf` (PDF↔Images, Images→PDF, TXT→PDF) | T-402 | P0 | COMPLETED | Configurable DPI 72/150/300 & quality | Needs Gradle build |
| T-601 | P6 | Advanced PDF toolkit (merge, split, extract, reorder, rotate, delete, blank, page numbers, watermark, compress, encrypt/unlock, metadata) | T-502 | P0 | COMPLETED | Real PDF manipulation via PDFBox-Android | Needs Gradle build |
| T-701 | P7 | `:conversion:text` (TXT/MD/HTML transforms) | T-402 | P1 | COMPLETED | Preserves encoding & formatting | Unit tests written |
| T-702 | P7 | `:conversion:office` (DOCX/XLSX/PPTX offline extractors + honest PDF guard) | T-301, T-402 | P1 | COMPLETED | Real ZIP/XML extraction, XXE/ZIP-bomb hardened | Unit tests written |
| T-703 | P7 | `:conversion:archive` (ZIP create/inspect/extract, GZIP/TAR extract) | T-301, T-402 | P1 | COMPLETED | Hardened extraction with preview | Unit tests written |
| T-801 | P8 | `:feature:scanner` (CameraX, presets, multi-page PDF export, ML Kit EN/HI OCR) | T-502 | P1 | COMPLETED | Real camera & unbundled ML Kit OCR | Device QA pending |
| T-901 | P9 | `:feature:utilities` (QR/barcode, word counter, diff, file info, EXIF) | T-302 | P1 | COMPLETED | All 6 utilities implemented | Needs Gradle build |
| T-1001 | P10 | History, starred, search, sort, share, delete, cleanup | T-303 | P0 | COMPLETED | Handles revoked URIs gracefully | Needs Gradle build |
| T-1101 | P11 | Static security & privacy audit | T-501..T-1001 | P0 | COMPLETED | Zero critical/high static findings; `SEC-001` tracked | `rg` scan clean |
| T-1201 | P12 | Unit test suite execution & Android build | T-1101 | P0 | COMPLETED | All 23 modules compile & unit tests pass in CI | GH Actions run `51550022306` |
| T-1301 | P13 | Monetization-ready `EntitlementProvider` seam (free MVP) | T-202 | P2 | COMPLETED | Clean interface, zero ads in MVP | Code review |
| T-1401 | P14 | Polish: adaptive icon, splash, onboarding, EN + HI strings, Privacy UI | T-202 | P1 | COMPLETED | Accessible, localized-ready UI | Code review |
| T-1501 | P15 | Release configs (`debug`/`staging`/`release`), R8 rules, Play Store docs | T-1401 | P0 | COMPLETED | Ready for owner signing & AAB upload | Config review |
