# DocuSuite 2.0 — Testing Report

> **Honesty Note:** Local VM has no emulator/ADB device (`ENV-002`) and hits HTTP 429 on Maven Central (`ENV-001`). All automated builds and unit tests run on **GitHub Actions CI** (`ubuntu-latest`, JDK 17 Temurin, Android SDK API 36).

---

## 1. Automated CI Test Status (Latest: Commit `815fb38`, Run [`52123100810`](https://github.com/Meesh95/DocuSuite/actions/runs/52123100810))

- **Build & Test Result:** **SUCCESS** in `1m57s`
- **Artifacts Produced:**
  - `docusuite-debug-apk`: `31,417,056` bytes (~30.0 MB, expires `2027-01-10T14:32:17Z`)
  - `unit-test-reports`: `36,800` bytes

### Verified JVM Unit Test Suites (`6` files, `367` total test LOC)
| Test File | Module | Coverage Focus | CI Status |
|---|---|---|---|
| `FormattersTest.kt` | `:core:common` | File size & date formatting | Passed |
| `SecurityGuardsTest.kt` | `:core:security` | Magic-byte sniffing, filename sanitization, ZIP-Slip & bomb guards | Passed |
| `DomainLogicTest.kt` | `:domain` | Page ranges, format mappings, validation | Passed |
| `TextTransformerTest.kt` | `:conversion:text` | TXT / HTML / Markdown conversion logic | Passed |
| `OfficeDocumentExtractorTest.kt` | `:conversion:office` | OOXML DOCX/XLSX/PPTX extraction & XXE safety | Passed |
| `ArchiveProcessorTest.kt` | `:conversion:archive` | ZIP/TAR/GZIP safe inspection, creation, extraction | Passed |

---

## 2. Testing Gaps (Not Yet Covered)

| Test Category | Current Status | Priority |
|---|---|---|
| PDF engine unit/integration tests (`merge`, `split`, `compress`, `organize` duplicates, Unicode watermark, password) | **0 tests** | **HIGH** (Phase 1) |
| Image engine tests (format matrix, resize, EXIF preservation vs strip, target KB) | **0 tests** | **HIGH** (Phase 1) |
| Room DAO & Migration tests (`1.json` schema missing!) | **0 tests** | **HIGH** (Phase 1) |
| `ConversionOrchestrator` format-mismatch rejection test | **0 tests** | **HIGH** (Phase 1) |
| Instrumented / Compose UI / Navigation tests | **0 tests** | Medium (Phase 2/7) |
| StrictMode disk-read/write & bitmap leak checks | **Not run** | High (Phase 1/2) |
| 16 KB ELF page alignment verification (`zipalign -c -P 16 -v 4`) | **Not run** | **HIGH** (before Feb 1, 2027) |
| Physical-device verification of `v0.3.0-alpha` | Partial (owner sideloaded & tested camera capture flow; systematic matrix pending) | High |

---

## 3. Required Real-World Test Corpus (To Assemble in Stage 3)

- Small text-based PDF (1 page, vector) & large multi-page PDF (50+ pages, mixed images)
- Scanned image-only PDF & rotated / mixed-dimension PDF
- Password-protected PDF (known password) & corrupted/truncated PDF
- Disguised file (JPEG renamed to `.pdf`)
- Small & complex DOCX (tables, headings, images, Hindi Devanagari text)
- Multi-sheet XLSX with formulas, inline strings, and shared strings
- Multi-slide PPTX with images and shapes
- Large high-res JPEG with GPS/EXIF metadata, transparent PNG, animated GIF, HEIC photo
- Nested ZIP, ZIP with `../` traversal entry, oversized GZIP, and TAR with symlink entry
