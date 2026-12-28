# DocuSuite 2.0 — Dependency & Repository Audit

> **Stage 2 Technology Research:** Verified against live documentation and registries as of December 2026.

---

## 1. Current Project Dependencies (`gradle/libs.versions.toml`)

| Dependency | Version | License | Status / Notes |
|---|---|---|---|
| AGP / Gradle | `8.9.1` / `8.11.1` | Apache 2.0 | Current stable baseline (`compileSdk/targetSdk = 36`) |
| Kotlin / KSP / Coroutines | `2.1.20` / `2.1.20-1.0.32` / `1.10.1` | Apache 2.0 | Clean, mutually compatible |
| Hilt / `hilt-work` | `2.55` / `1.2.0` | Apache 2.0 | Stable |
| Compose BOM / Navigation | `2025.04.01` / `2.8.9` | Apache 2.0 | Stable M3 baseline |
| Room / DataStore / WorkManager | `2.7.1` / `1.1.4` / `2.10.0` | Apache 2.0 | Stable; `ConversionWorker` not yet enqueued (`BUG-004`) |
| CameraX | `1.4.2` | Apache 2.0 | Check 16 KB ELF alignment before Feb 1, 2027 deadline |
| `documentfile` / `exifinterface` | `1.1.0` / `1.4.1` | Apache 2.0 | Stable |
| ML Kit Text Recognition (Latin / Devanagari) | `19.0.2` / `16.0.2` | Google Play Services ToS | Unbundled (small APK impact); requires Play Services |
| `com.tom-roush:pdfbox-android` | `2.0.27.0` | Apache 2.0 | **Stale (Jan 2023)** — pulls older transitive BouncyCastle (`SEC-001`) |
| `com.google.zxing:core` | `3.5.3` | Apache 2.0 | Pure Java, lightweight, stable |
| JUnit / MockK / Espresso | `4.13.2` / `1.13.17` / `3.6.1` | EPL / Apache 2.0 | Standard test deps |

---

## 2. Stage 2 Research: Candidate Repositories & Engines

Evaluated for **Android compatibility**, **offline support**, **license safety for commercial Play Store publishing**, **APK/server footprint**, and **fidelity**.

| Repository / Engine | License | Android / Offline Fit | Footprint / Infra | Strengths | Risks / Constraints | Recommendation |
|---|---|---|---|---|---|---|
| **[ONLYOFFICE Docs](https://github.com/ONLYOFFICE/DocumentServer)** | **AGPL v3** (Community) / Commercial | **Server-based** (`WebView` client only). **NOT** an offline Android library. | Dedicated server: ≥4 GB RAM, 40 GB disk, 4 GB swap (Docker) | High DOCX/XLSX/PPTX fidelity & real-time editing | Community Edition **restricts mobile web editing** (commercial license required). AGPL v3 copyleft obligations for SaaS/bundling. | **Defer / Do NOT embed.** Only evaluate for optional cloud Enterprise tier with explicit consent + commercial license. |
| **[Collabora Online](https://github.com/CollaboraOnline/online)** | **MPL 2.0** (per-file copyleft) | Server (`coolwsd` + WOPI + LibreOfficeKit). Separate Android app uses C++ LibreOfficeKit. | Server for Online; heavy native C++ NDK build for local Android | Strongest OSS Office rendering/editing fidelity | Very heavy native footprint & complex NDK/16 KB page-size build maintenance if embedded directly. | **Defer** for offline MVP. Best OSS candidate *if* DocuSuite adds self-hosted server editing later. |
| **[Univer](https://github.com/dream-num/univer)** | **Apache 2.0** (core) / Commercial (Server, Office conversion, charts, pivots) | WebView JS SDK; core runs client-side (offline-friendly for grid/doc UI). | Moderate WebView JS bundle | Cleanest permissive license for modern Sheets/Docs UI + formula engine | **Commercial license required** for Office file import/export conversion, charts, pivots, and server features. | **Strong candidate** for Phase 4 prototype of in-app spreadsheet/doc editing (after checking bundle size & round-trip gap). |
| **[Stirling-PDF](https://github.com/Stirling-Tools/Stirling-PDF)** | **MIT core / Open-core** (Team/Enterprise paid tiers on v1.0+ for self-host >5 users) | Java/Spring server & desktop — **cannot** embed directly in Android. | Server: 2–4 vCPU, 4 GB RAM, 10 GB disk (Docker) | Comprehensive PDF manipulation & LibreOffice conversion APIs | Open-core licensing limits for commercial multi-user SaaS; requires server hosting & explicit upload consent. | **Good optional backend** only if Phase 5 introduces an opt-in cloud conversion service. |
| **[PDF.js](https://github.com/mozilla/pdf.js)** | **Apache 2.0** | **100% offline** inside Android `WebView` (`assets/`); no server needed. | **~2–5 MB** JS/CSS assets | Mature text selection, search, links, AcroForms, annotations, zoom | Must keep updated for WebView security fixes; disable unnecessary network/eval features. | **RECOMMENDED (Phase 3)** for PDF Reader upgrade while keeping native `PdfRenderer`/`PDFBox` for fast thumbnails & manipulation. |
| **[Tesseract OCR](https://github.com/tesseract-ocr/tesseract)** (`Tesseract4Android`) | **Apache 2.0** (Leptonica BSD-2) | Native C++ NDK; **100% offline**, **100+ languages** incl. Hindi (`hin`) and regional Indian scripts. | Large per-ABI `.so` + ~5–15 MB `tessdata` per language | Works without Google Play Services; broad language coverage (Tamil/Telugu/Bengali/Kannada) | Must verify **16 KB ELF alignment** before Feb 1, 2027 Play Store deadline; heavier than ML Kit. | **Optional fallback / Feature Module.** Keep ML Kit as primary EN+HI engine for small APK size. |
| **[Apache POI](https://github.com/apache/poi)** (`6.0.1`, Dec 2026) | **Apache 2.0** | Pure Java; **heavy on Android** (high method count, XMLBeans/StAX/AWT friction). | **~15–30+ MB** transitive deps + high RAM | Rich DOCX/XLSX/PPTX DOM & formula support | Significant APK bloat & memory pressure on large XLSX on mobile devices. | **Avoid full POI in base APK.** Prefer streaming `XmlPullParser`/SAX OOXML readers for Phase 3; test POI only if needed in isolation. |
| **[LibreOffice](https://www.libreoffice.org/licenses/)** | **MPL 2.0** (base Apache 2.0 OpenOffice heritage + mixed third-party) | Headless server (`soffice --headless`) runs cleanly in Docker; native Android build (`LibreOfficeKit`) is huge & fragile for Play Store. | Desktop/Server: ~512 MB–4 GB RAM, 1.5 GB disk (minimum 256 MB RAM). Android viewer APK historically ~18–50 MB stripped. | Gold-standard OSS conversion fidelity (DOCX/XLSX/PPTX/ODF → PDF) | Native Android embedding adds massive C++ maintenance + 16 KB page-size rebuild burden; server mode requires hosting + explicit user consent. | **RECOMMENDED for Phase 5 server-side adapter only** (keep `ExternalOfficeRenderAdapter` stub honest until user opts in to cloud backend). |

---

## 3. Recommended Action Plan (Dependency & Security)

1. **Audit & pin transitive `org.bouncycastle` version** (`SEC-001`) or evaluate migrating off abandoned `pdfbox-android:2.0.27.0` (e.g., force compatible patched BouncyCastle or evaluate maintained fork) before production release.
2. **Verify 16 KB memory page-size alignment** for **all** packaged `.so` libraries before Google Play's **February 1, 2027** mandatory deadline (see `SECURITY_AUDIT.md`).
3. **Adopt PDF.js (Apache 2.0)** offline in Phase 3 for full-featured PDF reading (selection, search, forms).
4. **Upgrade streaming OOXML parser** (`XmlPullParser`) in `:conversion:office` before considering Apache POI.
5. **Keep GitHub Actions tags current** (`RISK-004`).
