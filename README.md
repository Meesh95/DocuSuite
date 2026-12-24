# DocuSuite — All-in-One Document Converter & File Utility Platform

**Platform:** Native Android (Kotlin, Jetpack Compose, Material 3)  
**Target SDK:** API 36 (Android 16 — meets Google Play Aug 31, 2026 requirement)  
**Minimum SDK:** API 26 (Android 8.0)  
**Architecture:** Clean Architecture + MVVM + Multi-module Conversion Engine  
**Privacy Model:** Offline-first, local on-device processing by default  

## Overview

DocuSuite is a production-oriented Android document conversion, PDF management, scanning, OCR, and file utility application designed for students, educators, exam aspirants, office workers, freelancers, and small businesses — suitable internationally with an initial focus on India (English + Hindi/Devanagari OCR support planned & wired via ML Kit).

## Key Capabilities

- **Image Conversion & Processing:** JPG, PNG, WebP conversions, BMP → JPG/PNG, resize, crop, rotate, flip, grayscale/brightness/contrast/saturation adjustments, quality & target-size compression, metadata stripping, and batch processing with per-file status.
- **PDF Conversion & Toolkit:** Images → PDF, PDF → JPG/PNG/WebP (72 / 150 / 300 DPI), TXT/Markdown/HTML → PDF, PDF merge, split, page extraction, rotate, delete, reorder, duplicate, blank page insert, page numbers, text watermark, compression, password protection/authorized unlock, metadata inspection.
- **Text & Web Conversion:** TXT ↔ HTML, Markdown → HTML / TXT / PDF, HTML → TXT / PDF.
- **Office Extraction (Offline):** DOCX → TXT / HTML, XLSX → CSV / HTML, PPTX → TXT & embedded media extraction. *(High-fidelity Office → PDF requires an external rendering engine and is honestly marked unsupported locally — no silent uploads.)*
- **Archive Utilities (Security-Hardened):** ZIP create/inspect/extract, GZIP extract, TAR inspect/extract with ZIP-Slip path-traversal, entry-count, and decompression-ratio (ZIP bomb) guards.
- **Document Scanner & OCR:** CameraX live capture, multi-page scan queue, perspective/contrast enhancement presets, PDF export, ML Kit Text Recognition (Latin/English & Devanagari/Hindi).
- **Productivity Utilities:** QR & Barcode generator (ZXing), word/character/line counter, text comparison (diff), file size calculator, file info viewer, image metadata viewer/remover.

## Project Documentation (AI Continuity System)

| File | Purpose |
|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Module boundaries, layers, conversion engine, Room schema, security |
| [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) | Current phase, completed/pending tasks, build & test status |
| [TASK_REGISTER.md](TASK_REGISTER.md) | Master task tracker with IDs, dependencies, statuses |
| [DECISION_LOG.md](DECISION_LOG.md) | Recorded architectural & library decisions (ADR log) |
| [BUG_TRACKER.md](BUG_TRACKER.md) | Known bugs, severity, root causes, regression tests |
| [CHANGELOG.md](CHANGELOG.md) | Versioned change history |
| [SESSION_HANDOFF.md](SESSION_HANDOFF.md) | Exact handoff state for continuing in future AI sessions |
| [docs/PRD.md](docs/PRD.md) | Product requirements & release scopes (MVP / R2 / R3) |
| [docs/COMPATIBILITY_MATRIX.md](docs/COMPATIBILITY_MATRIX.md) | Verified format compatibility & honest limitations |
| [docs/GOOGLE_PLAY_CHECKLIST.md](docs/GOOGLE_PLAY_CHECKLIST.md) | Play Store release, signing, Data Safety & policy checklist |
| [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) | Draft privacy policy (in-app & Play Console URL draft) |

## Build Requirements

- JDK 17+ (JDK 21 installed in this workspace)
- Android Studio Meerkat / Narwhal+ (AGP 8.9.1, Gradle 8.11.1)
- Android SDK Platform 36 (`compileSdk = 36`, `targetSdk = 36`)
- Access to Google Maven (`dl.google.com`) and Maven Central (`repo.maven.apache.org`)

## Package Configuration

The application ID is configurable via `DOCUSUITE_APP_ID` in `gradle.properties` (currently placeholder `com.docusuite.app`). Replace it with your verified Google Play package name before Play Console submission.

## Signing & Security

Never commit `.jks` / `.keystore` files or signing passwords. Configure release signing via environment variables or untracked `keystore.properties` (see [docs/GOOGLE_PLAY_CHECKLIST.md](docs/GOOGLE_PLAY_CHECKLIST.md)).

## License Notice

This project uses open-source libraries including Apache 2.0 components (AndroidX, Kotlin, Material 3, PDFBox-Android, ZXing Core). Review transitive dependency licenses and CVEs before commercial release.
