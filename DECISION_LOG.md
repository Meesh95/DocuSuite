# Decision Log (ADR)

## ADR-001 — Application Name & Configurable Package Identifier
- **Date:** 2026-12-24
- **Problem:** Final Google Play package name is not yet registered by the owner.
- **Alternatives:** Hardcode a guessed package name vs make it configurable.
- **Selected:** Use **DocuSuite** as working brand and `DOCUSUITE_APP_ID=com.docusuite.app` in `gradle.properties`, referenced from `app/build.gradle.kts`.
- **Reason:** Prevents premature lock-in and makes renaming trivial before Play Console registration.

## ADR-002 — SDK & Build Toolchain Versions (API 36 Play Store Compliance)
- **Date:** 2026-12-24
- **Problem:** Google Play mandates **targetSdk 36 (Android 16)** for all new apps and updates starting August 31, 2026.
- **Selected:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, AGP `8.9.1`, Gradle `8.11.1`, Kotlin `2.1.20`, KSP `2.1.20-1.0.32`, Hilt `2.55`, Compose BOM `2025.04.01`, Room `2.7.1`, Navigation Compose `2.8.9`, CameraX `1.4.2`, WorkManager `2.10.0`.
- **Reason:** Meets 2026 Play Store target API policy; all AndroidX/Google artifacts verified HTTP 200 against `dl.google.com`. `minSdk = 26` covers the vast majority of Android devices including budget devices in India while giving native `java.time`, adaptive icons, and modern SAF/MediaStore APIs.
- **Consequences:** Build environment must have JDK 17+ and Android SDK Platform 36.

## ADR-003 — Hybrid Local PDF Engine (Native Android + PDFBox-Android)
- **Date:** 2026-12-24
- **Problem:** Android's built-in `PdfRenderer` and `PdfDocument` handle rendering and basic creation, but cannot merge, split, rotate, watermark, inspect metadata, or password-protect PDFs.
- **Alternatives:** Paid commercial SDK (iText AGPL / PSPDFKit) vs `pdfbox-android` (Apache 2.0) vs custom raw PDF parser.
- **Selected:** Native `PdfRenderer` (PDF→Image) + `PdfDocument` (Images/Text→PDF) combined with `com.tom-roush:pdfbox-android:2.0.27.0` (Apache 2.0) isolated inside `:conversion:pdf`.
- **Security Note / Consequences:** `pdfbox-android:2.0.27.0` (Jan 2023) pulls older transitive BouncyCastle artifacts that carry known CVEs (e.g., CVE-2024-29857, CVE-2024-30171, CVE-2024-34447, and newer 2025/2026 findings). Add explicit Gradle dependency constraints / version audit before Play Store production release, and verify compatibility when upgrading `org.bouncycastle`. Never expose untrusted PDF parsing without size/timeout/OOM guards.

## ADR-004 — Honest Office Conversion Strategy
- **Date:** 2026-12-24
- **Problem:** Full Microsoft Office layout fidelity (DOCX/XLSX/PPTX → PDF) cannot be achieved reliably on-device without a heavy licensed engine or LibreOffice server.
- **Alternatives:** Fake/broken HTML-to-PDF claiming full Office fidelity vs silent cloud upload vs honest offline extraction + explicit adapter boundary.
- **Selected:** Implement genuine **offline** OOXML ZIP/XML extractors (`DOCX → TXT/HTML`, `XLSX → CSV/HTML`, `PPTX → TXT/media`) in `:conversion:office` using `SafeArchiveGuard`. For high-fidelity Office → PDF and legacy binary `.doc`/`.xls`/`.ppt`, expose `ExternalOfficeRenderAdapter` returning `REQUIRES_EXTERNAL_ENGINE` with transparent UI disclosure. No silent uploads.
- **Reason:** Strict adherence to Product Philosophy (Privacy & Transparency) and Rule 3 (no fake functionality).

## ADR-005 — Unbundled ML Kit OCR Models (English + Hindi/Devanagari)
- **Date:** 2026-12-24
- **Problem:** App needs English and Hindi OCR while keeping APK/AAB download size small for India users.
- **Alternatives:** Bundled ML Kit models (+4 MB per script per ABI) vs Play Services unbundled models (~260 KB per script).
- **Selected:** `com.google.android.gms:play-services-mlkit-text-recognition:19.0.2` (Latin) and `com.google.android.gms:play-services-mlkit-text-recognition-devanagari:16.0.2` (Devanagari/Hindi + Latin).
- **Consequences:** Requires Google Play Services on device and checks model availability honestly before running; reports `MODEL_UNAVAILABLE` if not yet downloaded or offline without prior download.

## ADR-006 — Pure-Kotlin JVM Modules for Future Multiplatform Readiness
- **Date:** 2026-12-24
- **Problem:** Future platforms include Web, Windows Desktop, and iOS.
- **Selected:** Keep `:core:common`, `:core:error`, `:core:security`, `:domain`, `:conversion:office`, and `:conversion:archive` free of Android framework dependencies (and keep text/markdown/HTML transforms pure Kotlin inside `:conversion:text`).
- **Reason:** Enables fast JVM unit testing and smooth future migration to Kotlin Multiplatform.

## ADR-007 — No Ads / No INTERNET Permission in Initial MVP
- **Date:** 2026-12-24
- **Problem:** Keep MVP privacy-first, trustworthy, and simple for Google Play Data Safety compliance.
- **Selected:** Do not integrate AdMob, Play Billing, or remote analytics in MVP; omit `INTERNET` permission in the base manifest (ML Kit Play Services handles model downloads outside app process). Prepare clean monetization interface (`EntitlementProvider`) for Release 3.
- **Reason:** Eliminates accidental data disclosure and satisfies "No ads in initial MVP" rule.
