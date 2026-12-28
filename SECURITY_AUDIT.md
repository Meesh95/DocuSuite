# DocuSuite 2.0 — Security & Privacy Audit

> **Audit Baseline:** Commit `815fb38` (`targetSdk = 36`, `minSdk = 26`).

---

## 1. Positive Security Controls Already Verified

| Control | Location | Verification |
|---|---|---|
| Minimal permissions | `app/src/main/AndroidManifest.xml:5-12` | Only optional `CAMERA` permission; **no `MANAGE_EXTERNAL_STORAGE`**, **no `INTERNET`** permission in base MVP |
| Cleartext traffic disabled | `AndroidManifest.xml:21` | `networkSecurityConfig` enforces `cleartextTrafficPermitted="false"` |
| Magic-byte file sniffing | `core/security/.../FileSignatureDetector.kt` | Detects PDF, PNG, JPG, WebP, GIF, BMP, HEIC, ZIP/OOXML, TAR, GZIP, OLE2 |
| ZIP-Slip & ZIP-bomb protection | `core/security/.../SafeArchiveGuard.kt`, `ArchiveProcessor.kt` | Enforces canonical destination path, max entry count, per-entry byte cap, total byte cap, and compression ratio (unit-tested in `SecurityGuardsTest.kt`) |
| Safe TAR symlink handling | `ArchiveProcessor.kt:204-207` | Skips symlinks and special device entries instead of creating unsafe links |
| XXE-hardened XML parser | `OfficeDocumentExtractor.kt:248-259` | Disables DTDs, external general/parameter entities, external DTD loading, enables `FEATURE_SECURE_PROCESSING` |
| No silent cloud uploads | `OfficeDocumentExtractor.kt:266-273` | `ExternalOfficeRenderAdapter` explicitly throws `REQUIRES_EXTERNAL_ENGINE` |
| No `ExtractEmbeddedFiles` usage | `:conversion:pdf` | Confirmed DocuSuite does **not** invoke PDFBox's `ExtractEmbeddedFiles` example class (unaffected by CVE-2026-23907 / CVE-2026-33929) |

---

## 2. Security Findings & Risks

### `SEC-001` — Outdated transitive `org.bouncycastle` via `pdfbox-android:2.0.27.0` (**HIGH — Pre-Production Blocker**)
- **Issue:** `com.tom-roush:pdfbox-android:2.0.27.0` has not had a release since Jan 2023 and pulls an older transitive BouncyCastle version affected by known CVEs (including CVE-2024-29857, CVE-2024-30171, CVE-2024-34447, and BouncyCastle `<1.85` CVE-2026-59648).
- **Mitigation:** Run `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` in CI to inspect the exact resolved `org.bouncycastle` artifact; apply Gradle dependency constraints to pin a patched BouncyCastle release if API-compatible with PDFBox 2.x, or evaluate a maintained Android PDFBox fork. Verify encryption/decryption unit tests pass after upgrading.

### `SEC-002` — Missing `FileProvider` / `file://` URI exposure (`BUG-002`, **CRITICAL**)
- **Issue:** `FileStorageComponents.kt:276` returns `Uri.fromFile(target).toString()` on fallback, causing `FileUriExposedException` when passed to `Intent.ACTION_SEND`.
- **Mitigation:** Register `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`) with minimal scoped paths and always grant `FLAG_GRANT_READ_URI_PERMISSION`.

### `SEC-003` — `ConversionOrchestrator` trusts caller-declared format (`BUG-004`, **HIGH**)
- **Issue:** `ConversionOrchestrator.kt:71-77` reads `info` for file size only, ignoring `info.resolvedFormat`. A disguised malicious/malformed file renamed to `.pdf` or `.jpg` bypasses format-mismatch rejection at the orchestrator gate.
- **Mitigation:** Validate `info.resolvedFormat` against `request.sourceFormat` before invoking any conversion engine.

### `SEC-004` — Overly permissive `ACTION_SEND` & `ACTION_VIEW` manifest filters (`BUG-010`, **MEDIUM**)
- **Issue:** `AndroidManifest.xml:71` declares `<data android:mimeType="*/*" />` in `ACTION_SEND`, and `ACTION_VIEW` exposes `file` scheme alongside `application/octet-stream`.
- **Mitigation:** Restrict intent filters strictly to supported document/image/archive MIME types.

### `SEC-005` — Unencrypted backup exposure check (`allowBackup="true"`, **LOW/MEDIUM**)
- **Issue:** `AndroidManifest.xml:16` has `android:allowBackup="true"` with XML rules; verify `backup_rules.xml` and `data_extraction_rules.xml` explicitly exclude `cache/` temporary decrypted PDFs and any app-private scanned documents if sensitive.
- **Mitigation:** Audit XML backup rules during Phase 1 stabilisation.

### `SEC-006` — GZIP decompression ratio guard (`RISK-003`, **LOW**)
- **Issue:** `ArchiveProcessor.kt:123-140` enforces total/entry byte limits on GZIP extraction, but lacks a compression-ratio check.
- **Mitigation:** Track compressed bytes read (where measurable) or enforce a tighter safe extraction cap + explicit user warning.

---

## 3. Google Play Compliance & 16 KB Page-Size Deadline

| Requirement | Status | Deadline / Notes |
|---|---|---|
| `targetSdk = 36` | Compliant | Mandatory for Google Play updates since **August 31, 2026** |
| **16 KB memory page-size support** | **Needs CI Check** | Mandatory on **February 1, 2027** for apps targeting API 35+ containing native `.so` libraries! Pure Kotlin/Java is unaffected, but **CameraX / ML Kit / any future Tesseract or LibreOfficeKit `.so` files** must be verified via `zipalign -c -P 16 -v 4` and ELF LOAD alignment check (`>= 2**14`). |
| Scoped Storage / SAF | Compliant | Uses SAF + MediaStore; no `MANAGE_EXTERNAL_STORAGE` |
| Data Safety & Privacy Policy | Baseline ready | Draft in `docs/PRIVACY_POLICY.md`; must be updated if any cloud AI or server-side Office converter is added later |
| Signing Keys | Safe | No `.jks`/`.keystore` or secrets committed to Git |
