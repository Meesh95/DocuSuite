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

### `SEC-001` — Outdated transitive `org.bouncycastle:1.72` via `pdfbox-android:2.0.27.0` (**HIGH — Confirmed by CI `52302377263`**)
- **Confirmed Resolved Versions:**
  - `org.bouncycastle:bcprov-jdk15to18:1.72`
  - `org.bouncycastle:bcpkix-jdk15to18:1.72`
  - `org.bouncycastle:bcutil-jdk15to18:1.72`
- **Issue:** `1.72` is affected by known CVEs (including CVE-2024-29857, CVE-2024-30171, CVE-2024-34447, and `<1.85` CVE-2026-59648).
- **Mitigation:** Pin patched `org.bouncycastle:*-jdk15to18` versions via Gradle dependency constraints in Phase 2 (after verifying compatibility with PDFBox encryption/decryption).

### `SEC-002` — Missing `FileProvider` / `file://` URI exposure (`BUG-002`, **FIXED in `180cf91`**)
- Registered `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`) + `res/xml/file_paths.xml`; `OutputSaver.toShareableUri(...)` converts app-managed `file://` URIs to `content://` with `ClipData` and `FLAG_GRANT_READ_URI_PERMISSION`.

### `SEC-003` — `ConversionOrchestrator` trusts caller-declared format (`BUG-004`, **FIXED in `180cf91`**)
- `ConversionOrchestrator` now rejects files whose magic-byte `resolvedFormat` contradicts the declared `sourceFormat` family.

### `SEC-004` — Overly permissive `ACTION_SEND` & `ACTION_VIEW` manifest filters (`BUG-010`, **FIXED in `180cf91`**)
- Removed wildcard `<data android:mimeType="*/*" />` from `ACTION_SEND` and `file` scheme from `ACTION_VIEW`.

### `SEC-005` — Unencrypted backup exposure check (`allowBackup="true"`, **LOW/MEDIUM**)
- Confirmed `backup_rules.xml` and `data_extraction_rules.xml` already exclude `docusuite_tmp/` and `docusuite.db`. Device-transfer also excludes `docusuite_tmp/`.

### `SEC-006` — GZIP decompression ratio guard (`RISK-003`, **LOW**)
- **Issue:** `ArchiveProcessor.kt:123-140` enforces total/entry byte limits on GZIP extraction, but lacks a compression-ratio check.
- **Mitigation:** Track compressed bytes read or tighten cap in Phase 2.

---

## 3. Google Play Compliance & 16 KB Page-Size Deadline

| Requirement | Status | Deadline / Notes |
|---|---|---|
| `targetSdk = 36` | Compliant | Mandatory for Google Play updates since **August 31, 2026** |
| **16 KB memory page-size support** | **`zipalign -P 16` PASSED** (CI `52302377263`) | Mandatory **February 1, 2027**; ELF LOAD segment check on any packaged `.so` libraries recommended in Phase 2 release prep |
| Scoped Storage / SAF | Compliant | Uses SAF + MediaStore; no `MANAGE_EXTERNAL_STORAGE` |
| Data Safety & Privacy Policy | Baseline ready | Draft in `docs/PRIVACY_POLICY.md` |
| Signing Keys | Safe | No `.jks`/`.keystore` or secrets committed to Git |
