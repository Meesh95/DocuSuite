# Changelog — DocuSuite

All notable changes to this project will be documented in this file.

## [0.1.0-alpha] — 2026-12-24 (Initial Architecture & Build)
### Added
- Phase 0 environment inspection and Google Play target API 36 (Android 16) verification.
- Phase 1 documentation and mandatory AI continuity files (`README.md`, `ARCHITECTURE.md`, `DECISION_LOG.md`, `DEVELOPMENT_STATUS.md`, `TASK_REGISTER.md`, `BUG_TRACKER.md`, `CHANGELOG.md`, `SESSION_HANDOFF.md`, `docs/*`).
- Multi-module Clean Architecture scaffold, pure-JVM core & security layers, conversion engines, Room database, DataStore preferences, Jetpack Compose Material 3 app shell, feature modules, and Play Store release configurations (progressive commits tracked in Git).

## [0.1.1-alpha] — 2026-12-27 (Scanner Camera Preview & Multi-Shot Fix)
### Fixed
- Fixed Document Scanner not displaying actual captured camera photos (`SCAN-001`).
- Used unique UUID filenames for camera shots and prevented synchronous `ProcessCameraProvider.get()` in `onDispose`.
- Moved scanned pages list into `ScannerViewModel` so captured photos survive screen rotation.
- Recorded exported scan PDFs in `FileRepository` and `ConversionHistoryRepository` so they appear in Files and Home recents.
### Added
- Full-screen live CameraX capture UI with framing guides, flash/torch toggle, shutter flash animation, and continuous multi-shot shutter button.
- Instant auto-scrolling thumbnail filmstrip under the shutter showing every captured photo upright (EXIF-aware) with page badges and quick delete.
- Optional **Preview shot** toggle to automatically open the full-screen preview immediately after clicking a photo.
- Full-screen photo preview dialog with Prev/Next navigation, Rotate 90°, Delete, and live enhancement preset preview.
- 2-column visual photo grid in Review & Export (and OCR mode) with Rotate, Reorder (`←`/`→`), and Delete controls.
