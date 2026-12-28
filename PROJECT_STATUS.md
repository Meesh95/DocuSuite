# DocuSuite 2.0 — Project Status

> **Last Updated:** 2026-12-28  
> **App Version:** `0.3.0-alpha` (`versionCode = 4`, commit `815fb38`, CI [`52123100810`](https://github.com/Meesh95/DocuSuite/actions/runs/52123100810) **GREEN**)

---

## Current Phase
- **Stage 1 — Existing Application Audit (Phase Zero):** **COMPLETED**
- **Stage 2 — Technology & Repository Research:** **COMPLETED**
- **Stage 3 — Controlled Implementation:** **PAUSED — AWAITING USER APPROVAL**

## Deliverables Completed (All 13 Required DocuSuite 2.0 Documents)
1. [`PROJECT_OVERVIEW.md`](PROJECT_OVERVIEW.md)
2. [`APPLICATION_ARCHITECTURE.md`](APPLICATION_ARCHITECTURE.md)
3. [`FEATURE_AUDIT.md`](FEATURE_AUDIT.md)
4. [`BUG_REGISTER.md`](BUG_REGISTER.md)
5. [`PERFORMANCE_AUDIT.md`](PERFORMANCE_AUDIT.md)
6. [`DEPENDENCY_AUDIT.md`](DEPENDENCY_AUDIT.md)
7. [`SECURITY_AUDIT.md`](SECURITY_AUDIT.md)
8. [`DATABASE_SCHEMA.md`](DATABASE_SCHEMA.md)
9. [`DEVELOPMENT_ROADMAP.md`](DEVELOPMENT_ROADMAP.md)
10. [`DEVELOPMENT_LOG.md`](DEVELOPMENT_LOG.md)
11. [`TESTING_REPORT.md`](TESTING_REPORT.md)
12. [`KNOWN_LIMITATIONS.md`](KNOWN_LIMITATIONS.md)
13. [`PROJECT_STATUS.md`](PROJECT_STATUS.md)

## Confirmed Issues Summary
- **Critical (2):** `BUG-001` (archive extraction deletes its own extracted files), `BUG-002` (missing `FileProvider` → `FileUriExposedException` on share).
- **High (4 + 1 Security):** `BUG-003` (Hindi/Unicode watermark crash), `BUG-004` (unused `ConversionWorker` & orchestrator ignores sniffed format), `BUG-005` (missing DB/history logs & Main-thread I/O), `BUG-006` (`FileViewerScreen` temp/bitmap leak & no encrypted PDF prompt), `SEC-001` (outdated transitive BouncyCastle via `pdfbox-android:2.0.27.0`).
- **Medium (5):** `BUG-007` (EXIF keep no-op & Main-thread LCS diff), `BUG-008` (DataStore defaults & language not wired), `BUG-009` (Home picker drops URI, pre-API 35 encrypted PDFs, duplicate page refs), `BUG-010` (`MainActivity` scope/process-death/URI encoding/manifest `*/*`), `BUG-011` (`PhotoEditorDialog` bitmap reuse & crop rotation sync).

## Active Environment Constraints
- `ENV-001`: Local VM blocked with HTTP 429 on Maven Central — GitHub Actions CI handles all Gradle builds & tests.
- `ENV-002`: No emulator/ADB device attached in VM.

## Exact Next Action (Pending Approval)
Await user approval to begin **Stage 3 — Phase 1 Stabilisation**, starting with:
1. `BUG-001` (Archive extraction persistence)
2. `BUG-002` (`FileProvider` safe sharing)
3. `BUG-003` (Unicode/Hindi watermark fix)
4. `BUG-004`–`BUG-011` + `SEC-001` BouncyCastle CI dependency inspection + exporting Room `1.json` schema.

Also awaiting owner preference on:
- Keeping vs correcting `"DocuSuit"` icon artwork spelling before Play Store launch.
- Preferred future direction for **Office Editing** (Phase 4): offline **Univer (Apache 2.0 core)** vs opt-in cloud **Collabora Online / ONLYOFFICE**.
