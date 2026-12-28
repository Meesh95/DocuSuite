# DocuSuite 2.0 — Project Overview

> **Audit Baseline:** Commit `815fb38` (`v0.3.0-alpha`, `versionCode = 4`) on `main`  
> **Audit Date:** 2026-12-28  
> **Stage:** Stage 1 (Phase Zero Application Audit) & Stage 2 (Technology / Repository Research) — **no source code modified yet**

---

## 1. Product Vision & Identity

**DocuSuite** is a privacy-first, offline-first, native Android document converter, PDF toolkit, document scanner, OCR tool, archive inspector, and universal file reader built for Google Play Store distribution.

- **Application ID:** `com.docusuite.app` (`gradle.properties`: `DOCUSUITE_APP_ID`)
- **Version:** `0.3.0-alpha` (`DOCUSUITE_VERSION_CODE=4`, `DOCUSUITE_VERSION_NAME=0.3.0-alpha`)
- **Target Audience:** Students, teachers, exam aspirants, office workers, freelancers, small businesses, and general smartphone users (initial priority: India — English + Hindi OCR/i18n foundation; international-ready).
- **Core Principles:** Simplicity, local-first privacy (no silent uploads, no `INTERNET` permission in base MVP), reliability, accessibility, low memory footprint, and honest format/limitation disclosure.
- **Repository:** `https://github.com/Meesh95/DocuSuite` (public, branch `main`)

---

## 2. Verified Technology Stack

Source of truth: [`gradle/libs.versions.toml`](gradle/libs.versions.toml) and [`app/build.gradle.kts`](app/build.gradle.kts).

| Layer | Technology / Version |
|---|---|
| Language & Build | Kotlin `2.1.20`, Gradle `8.11.1` (Kotlin DSL), AGP `8.9.1`, KSP `2.1.20-1.0.32` |
| SDK Levels | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26` (Android 8.0+) |
| UI & Navigation | Jetpack Compose BOM `2025.04.01`, Material 3, Navigation Compose `2.8.9`, SplashScreen `1.0.1` |
| Architecture & DI | 23-module Clean Architecture + MVVM, Hilt `2.55`, `hilt-work` `1.2.0` |
| Async & Background | Kotlin Coroutines `1.10.1` & Flow, WorkManager `2.10.0` (worker exists, **not yet enqueued** — see `BUG-004`) |
| Persistence | Room `2.7.1` (schema export enabled; JSON not yet committed), DataStore Preferences `1.1.4` |
| Storage & Imaging | Storage Access Framework (`documentfile` `1.1.0`), `exifinterface` `1.4.1`, Android `Bitmap` / `PdfRenderer` |
| Camera & OCR | CameraX `1.4.2`, ML Kit unbundled Play Services OCR (`latin` `19.0.2`, `devanagari` `16.0.2`) |
| Document Engines | `pdfbox-android` `2.0.27.0`, `zxing:core` `3.5.3`, custom OOXML extractor, custom ZIP/TAR/GZIP processor |
| Testing | JUnit `4.13.2`, MockK `1.13.17`, `kotlinx-coroutines-test` `1.10.1` (6 JVM unit test suites) |
| CI/CD | GitHub Actions `.github/workflows/android-ci.yml` (`ubuntu-latest`, JDK 17 Temurin, API 36) |

---

## 3. Codebase Scale

Measured at commit `815fb38`:

- **23 Gradle modules:** `:app`, 5 `:core:*`, `:domain`, `:data`, 6 `:conversion:*`, 9 `:feature:*`.
- **11,612 total Kotlin lines:** `11,245` lines in `src/main` + `367` lines in `src/test`.
- **Largest source files:**
  1. `feature/scanner/.../ScannerScreen.kt` — `1,592` LOC
  2. `feature/scanner/.../PhotoEditorDialog.kt` — `955` LOC
  3. `feature/files/.../FileViewerScreen.kt` — `656` LOC
  4. `feature/home/.../HomeScreen.kt` — `620` LOC
  5. `feature/pdf/.../PdfToolScreen.kt` — `616` LOC
  6. `conversion/pdf/.../PdfConversionEngine.kt` — `595` LOC

---

## 4. Release History Summary

| Version | Commit | Highlights | CI Run |
|---|---|---|---|
| `v0.1.0-alpha` | `d73ef87` → `c8a784c` | Initial 23-module architecture, engines, UI, tests, Play Store docs, GitHub Actions CI | [`51550022306`](https://github.com/Meesh95/DocuSuite/actions/runs/51550022306) (SUCCESS, ~29.4 MB) |
| `v0.1.1-alpha` | `32e6613` | Fixed camera preview display, added multi-shot continuous capture & filmstrip | [`52106612229`](https://github.com/Meesh95/DocuSuite/actions/runs/52106612229) (SUCCESS, ~29.4 MB) |
| `v0.2.0-alpha` | `c864f46` → `44f6b9e` | Universal File Reader (`FileViewerScreen`), `VIEW`/`SEND` intents, post-capture `PhotoEditorDialog` | [`52107981086`](https://github.com/Meesh95/DocuSuite/actions/runs/52107981086) (SUCCESS, ~29.5 MB) |
| `v0.3.0-alpha` | `815fb38` | Custom orange icon, Lens-style 4-corner auto-crop & dewarp, freehand pen/highlighter draw, minimal Home with file converter sheet, warm orange M3 palette & smooth NavHost transitions | [`52123100810`](https://github.com/Meesh95/DocuSuite/actions/runs/52123100810) (SUCCESS, ~30.0 MB) |

---

## 5. DocuSuite 2.0 Audit & Document Index

| Document | Purpose |
|---|---|
| [`PROJECT_OVERVIEW.md`](PROJECT_OVERVIEW.md) | Baseline identity, stack, scale, release summary |
| [`APPLICATION_ARCHITECTURE.md`](APPLICATION_ARCHITECTURE.md) | 23-module topology, Mermaid diagrams, navigation & data flow |
| [`FEATURE_AUDIT.md`](FEATURE_AUDIT.md) | Honest status of every feature (`Working` / `Partial` / `Broken` / `Missing`) |
| [`BUG_REGISTER.md`](BUG_REGISTER.md) | Confirmed defects (`BUG-001`–`BUG-011`), security/env items & suspected risks |
| [`PERFORMANCE_AUDIT.md`](PERFORMANCE_AUDIT.md) | UI thread, Compose recomposition, bitmap memory, file-size decomposition, WorkManager gap |
| [`DEPENDENCY_AUDIT.md`](DEPENDENCY_AUDIT.md) | Current dependency inventory + Stage 2 evaluation of 8 external repos/engines |
| [`SECURITY_AUDIT.md`](SECURITY_AUDIT.md) | Manifest/permissions, magic bytes, ZIP/XXE guards, `FileProvider`, BouncyCastle CVEs, 16 KB page alignment |
| [`DATABASE_SCHEMA.md`](DATABASE_SCHEMA.md) | Room v1 schema, DataStore keys, missing exported schema JSON, proposed v2 versioning |
| [`DEVELOPMENT_ROADMAP.md`](DEVELOPMENT_ROADMAP.md) | Controlled Stage 3 phased execution plan |
| [`DEVELOPMENT_LOG.md`](DEVELOPMENT_LOG.md) | Chronological engineering & audit log |
| [`TESTING_REPORT.md`](TESTING_REPORT.md) | Verified unit tests, test gaps, required real-world file corpus |
| [`KNOWN_LIMITATIONS.md`](KNOWN_LIMITATIONS.md) | Offline vs server boundaries, format/OCR limits, branding note |
| [`PROJECT_STATUS.md`](PROJECT_STATUS.md) | Current milestone snapshot, blockers, exact next step awaiting approval |

> **Existing Continuity Docs Preserved:** `README.md`, `ARCHITECTURE.md`, `DECISION_LOG.md`, `DEVELOPMENT_STATUS.md`, `TASK_REGISTER.md`, `BUG_TRACKER.md`, `CHANGELOG.md`, `SESSION_HANDOFF.md`, and `docs/*` remain intact in the repository.
