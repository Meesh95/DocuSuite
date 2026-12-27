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

## [0.2.0-alpha] — 2026-12-27 (Universal File Reader & Post-Capture Photo Editor)
### Added
- **Universal In-App File Reader (`FileViewerScreen`)**: Offline viewer for PDFs (page-by-page + pinch-zoom), images (EXIF-upright + pinch-zoom), text/code/CSV/MD/HTML (256 KB safe preview + copy), DOCX/XLSX/PPTX text extraction, ZIP/TAR entry inspection, and metadata/open-external fallback for unknown binaries.
- **"Open with DocuSuite" & Share-to-Read**: Play-Store-safe `VIEW` and `SEND` intent filters (no `MANAGE_EXTERNAL_STORAGE` required) plus prominent **Open & Read Any File** buttons on Home, Tools, and Files tabs, and tap-to-read on saved/recent files.
- **Immediate Post-Capture Photo Editor (`PhotoEditorDialog`)**: Opens right after clicking a camera photo (with **Edit shot** toggle for rapid multi-shot bursts), and from any grid card or preview dialog.
  - **Color Grading**: Presets + live Brightness, Contrast, Saturation, and **Warmth/Temperature** sliders (warmth also applied during save in `ImageConversionEngine`).
  - **Mirroring & Rotate**: Horizontal mirror (`↔`), vertical flip (`↕`), and 90° rotation matching saved output order.
  - **Resize**: Quick presets (`Original`, `1920w`, `1280w`, `1080w`, `800w`, `640w`) and custom width/height with aspect ratio lock.
  - **Saving**: **Apply & Next** (updates scan page and returns to camera for multi-shot capture) and **Save JPG/PNG/WebP** (exports standalone edited image to Files & History).

## [0.3.0-alpha] — 2026-12-27 (Custom Icon, Microsoft Lens Auto-Crop, Freehand Draw & Minimal Home)
### Added
- **Custom Orange App Icon**: Generated adaptive foreground/background gradient + mdpi–xxxhdpi square & round launcher icons + 512×512 Play Store icon (`docs/store-assets/play_store_icon_512.png`). Updated SplashScreen & Material 3 primary accent palette to harmonize with the icon.
- **Microsoft Lens-Style Auto-Adjust & Freehand Crop (`DocumentGeometry.kt`)**:
  - Automatic offline document edge detection on capture with 4 large draggable orange corner handles.
  - Real perspective homography dewarp (`Matrix.setPolyToPoly`) straightening tilted photos on preview & save.
  - Quick **Auto Adjust**, **Full Page**, and **Preview Straightened Document** actions.
- **Freehand Editing / Markup (`Draw` tab)**: Pen (Black, Blue, Red, White; Thin/Medium/Thick) and translucent Yellow/Green Highlighter with Undo & Clear — baked pixel-perfectly into saved output.
- **Simplified Home Screen**: Focused around **2 minimal hero actions** (**Scan / Click Document** and **Pick File & Convert** from phone storage with a dynamic scrollable bottom sheet showing **all supported conversion & action options** for the chosen file) plus a unified **Recent Work** list (scans + files + conversions) directly accessible with one tap.
- **Smooth UI Transitions**: Fluid fade + slide animations across Navigation Compose routes.
