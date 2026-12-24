# Bug & Risk Tracker — DocuSuite

| ID | Severity | Module | Description | Root Cause / Details | Status | Fix / Mitigation | Regression Test |
|---|---|---|---|---|---|---|---|
| ENV-001 | High (Build Env) | Build / Gradle | Maven Central (`repo.maven.apache.org`) returns HTTP 429 in cloud VM | Shared egress IP rate-limited by Cloudflare on Central | OPEN (External) | Keep standard `google()` + `mavenCentral()` in `settings.gradle.kts`; verify locally or when rate limit resets. Compile pure-Kotlin checks directly where possible. | N/A (external) |
| ENV-002 | Medium (QA Env) | Testing | No Android emulator or physical device connected in VM | Headless cloud VM has no emulator/ADB device | OPEN (External) | Execute JVM unit tests and document real-device / Play Console Internal Testing checklist honestly. | N/A (external) |
| SEC-001 | High (Pre-Release) | `:conversion:pdf` | `com.tom-roush:pdfbox-android:2.0.27.0` pulls older transitive BouncyCastle dependencies with known CVEs | Library last released Jan 2023 | TRACKED | Add Gradle dependency constraints/security audit step in `conversion/pdf/build.gradle.kts` & verify patched `org.bouncycastle` version compatibility before Play Store production release. | Dependency check before release |
