# SYQR – Build, Testing & Deployment Guide

## 1. Prerequisites

- **Android Studio / JDK:** JDK 11+, Android Compile/Target SDK 36 (`minSdk 24`).
- **Firebase Project:** Configured in `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` (`firestore_database_id = ai-studio-android-syqr-5289ee12-6d47-4068-aad1-42b073e4c441`).
- **Google Sign-In:** Debug/Release SHA-1 & SHA-256 registered in Firebase OAuth client (`default_web_client_id`).

---

## 2. Running Automated Tests

### Android Unit & Robolectric Suite
```bash
./gradlew :app:testDebugUnitTest
```
Covers:
- `SyqrEngineTest`: Reed-Solomon GF(256) burst error correction, CRC-16 tamper detection, V1–V6 round-trips, `90°/180°/270°` matrix de-rotation, and version/capacity selection.
- `SyqrBitmapAndQrRobolectricTest`: Native graphics bitmap rendering & decoding for SYQR Starmoon and ZXing Standard QR, all 25 Universal QR payload builders, AES-256-GCM encryption, HMAC-SHA256 signatures, phishing URL detector, rate limiter, SVG & PDF 1.4 export.
- `SyqrUiAndIntegrationRobolectricTest`: Compose UI `AuthScreen` test, encrypted + signed SYQR Starmoon bitmap round-trip, and Room offline persistence (`LocalSavedCodeDao`, `LocalScanHistoryDao`).

### Firestore Security Rules Tests (Emulator)
```bash
firebase emulators:start --only firestore --project syqr-test
# In another shell:
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
Validates 5 isolation, privilege escalation, collaborator sharing, immutable analytics, and RBAC admin suites.

---

## 3. Building & Deploying

1. **Compile Android Debug APK:**
   ```bash
   ./gradlew :app:assembleDebug
   ```
2. **Build Release App Bundle / APK:**
   ```bash
   ./gradlew :app:bundleRelease
   ```
3. **Deploy Firestore Rules:**
   ```bash
   firebase deploy --only firestore:rules
   ```

---

## 4. Design Studio & Export Notes
- Exports support **PNG**, **SVG**, and **PDF** via Android `FileProvider` (`com.aistudio.syqr.kzmpxq.fileprovider`) and `Intent.ACTION_SEND`.
- The Design Studio performs live WCAG luminance contrast & Quiet-Zone checks (`SyqrRendererAndExporter.evaluateCompatibility`) and keeps finder rings unobstructed to preserve real-world scannability.
