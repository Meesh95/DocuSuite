# Google Play Store Publishing Checklist — DocuSuite

> **Important:** The AI agent prepares builds, assets, documentation, and compliance notes. Account creation, legal declarations, signing keys, and production submission require the **owner's explicit action and approval**.

## 1. Technical Compliance (Verified as of December 2026)
- [x] `compileSdk = 36` and `targetSdk = 36` (Android 16 — mandatory for new apps & updates since Aug 31, 2026)
- [x] `minSdk = 26` (Android 8.0)
- [x] Release format configured for Android App Bundle (`.aab`)
- [x] Uses Storage Access Framework — **does NOT request `MANAGE_EXTERNAL_STORAGE`**
- [x] No `INTERNET` permission in base MVP manifest; `cleartextTrafficPermitted="false"` in `network_security_config.xml`
- [x] R8 minification & resource shrinking enabled for `release` build type
- [ ] Run `./gradlew :app:bundleRelease` cleanly once Maven Central is accessible (`ENV-001`)
- [ ] Resolve/audit transitive BouncyCastle CVEs from `pdfbox-android:2.0.27.0` (`SEC-001`)
- [ ] Verify 16 KB ELF page-size alignment if any native `.so` libraries are pulled in (ML Kit / CameraX)

## 2. Package Identity & Signing (Owner Action Required)
- [ ] Replace placeholder `DOCUSUITE_APP_ID=com.docusuite.app` in `gradle.properties` with your final Play Store package name
- [ ] Generate a production upload keystore outside Git and configure `keystore.properties` (or CI env vars):
  ```properties
  DOCUSUITE_KEYSTORE_PATH=/secure/path/upload.jks
  DOCUSUITE_KEYSTORE_PASSWORD=***
  DOCUSUITE_KEY_ALIAS=upload
  DOCUSUITE_KEY_PASSWORD=***
  ```
- [ ] Enroll in **Play App Signing** in Google Play Console

## 3. Store Listing Assets (Draft Required Before Submission)
- **App Name:** DocuSuite: PDF & File Converter
- **Short Description (≤80 chars):** Convert PDFs & images, merge/split PDFs, scan docs & extract text offline.
- **Full Description:** Honest description covering ONLY verified working features (do not claim full Word-to-PDF layout fidelity locally).
- [ ] 512×512 PNG high-res store icon
- [ ] 1024×500 PNG feature graphic
- [ ] 2–8 phone screenshots captured from real device running finished build (never mockups of unbuilt screens)
- [ ] Hosted HTTPS Privacy Policy URL (based on `docs/PRIVACY_POLICY.md`)
- [ ] Support email address & website

## 4. Play Console Declarations (Owner Review Required)
- **Data Safety Form:** Verify accurate declaration (no off-device document uploads; check ML Kit Play Services SDK telemetry disclosure guidance from Google before submitting!)
- **Ads Declaration:** "No, my app does not contain ads" (for MVP)
- **Content Rating:** Complete IARC questionnaire
- **App Access:** All MVP features accessible without login
- **Permissions:** Only `CAMERA` (optional, for document scanner)

## 5. Testing Tracks Before Production
- [ ] Internal testing track upload & real-device smoke test (Android 10, 12, 14, 15, 16)
- [ ] Verify low-storage, permission denial, rotation, dark mode, large PDF, encrypted PDF, and interrupted conversion scenarios
- [ ] Closed testing track (if required by developer account type per current Play Console policy)
- [ ] Production rollout (staged rollout recommended: 10% → 25% → 50% → 100%)
