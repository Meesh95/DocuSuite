# Privacy Policy Draft — DocuSuite

**Effective Date:** Draft (Update URL & contact email prior to Google Play submission)  
**Developer:** [Owner / Legal Entity Name]  
**Contact:** [support@yourdomain.example]

## 1. Privacy-First Commitment
DocuSuite processes your documents, images, scans, and archives **locally on your Android device**.

## 2. Information We Do Not Collect
- We **do not** upload your documents, images, or PDFs to remote servers.
- We **do not** collect, sell, or share document contents, filenames, or extracted OCR text.
- We **do not** store PDF passwords anywhere on disk or send them over any network.
- We **do not** include advertising SDKs or behavioral tracking in this release.

## 3. Data Stored Locally on Your Device
- App preferences (theme, default quality, default compression level) stored via Jetpack DataStore.
- Metadata for files you choose to track, scan records, and conversion history stored locally in an on-device Room database.
- Temporary scratch files created during conversion inside the app's private cache directory, automatically deleted after completion and swept on startup.
- You can clear conversion history, managed metadata, and temporary cache anytime in **Settings → Storage Management**, or clear all app data via Android System Settings.

## 4. Permissions Explained
- **Camera (`android.permission.CAMERA`):** Used only when you actively open the Document Scanner. Never used in the background.
- **No Broad Storage Access:** DocuSuite uses the Android **Storage Access Framework** so you explicitly pick which files and folders the app can read or write. We do not request `MANAGE_EXTERNAL_STORAGE`.

## 5. On-Device OCR (Google ML Kit)
English and Hindi/Devanagari OCR models are supplied via Google Play Services (ML Kit Text Recognition v2). Recognition runs **on-device** once the model is available. Google Play Services may handle initial model delivery subject to Google's Privacy Policy.

## 6. Future Changes
If optional cloud conversion, billing, or advertising features are introduced in a future version, this policy and the Google Play Data Safety form will be updated **before** release, and cloud features will require explicit per-action user consent.
