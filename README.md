# Horizon — Local Marketplace Android App

**Horizon** is a trilingual (French, English, Arabic with automatic RTL/LTR layout) peer-to-peer local marketplace built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Firebase Auth (Google Sign-In)**, and **Cloud Firestore**.

---

## Features

- **5 Local Marketplace Categories**: Used & New Furniture, Phones & Electronics, Clothes & Shoes, Home Goods, and Small Business Products.
- **Zero-Permission Photo Upload**: Sellers attach product images via the Android Photo Picker (`PickVisualMedia`), automatically compressed for fast Firestore delivery.
- **Search & Multi-Filter Discovery**: Filter by keyword, category, item condition (New, Used, Small Business), and city.
- **Direct Real-Time Chat**: Built-in buyer–seller messaging with quick-reply chips.
- **Credibility Rating System**: Public 1–5 star ratings and reviews visible on listings, chats, and user profiles.
- **Trilingual UI (`FR | EN | AR`)**: Instant in-app language switching persisted locally.

---

## Tech Stack

- **UI**: Jetpack Compose + Material Design 3 + Adaptive `NavigationBar` / `NavigationRail`
- **Architecture**: MVVM (`ViewModel` + `StateFlow`) + Repository pattern
- **Backend**: Firebase Firestore (`ai-studio-android-ca1c8c5b-0aca-4727-afc3-2ff25c8d8cff` named database) & Firebase Authentication (Google Sign-In via Jetpack Credential Manager)
- **Navigation**: Type-safe Navigation Compose (`kotlinx.serialization` / Compose Navigation)
- **Image Loading**: Coil + Base64 Bitmap decoding

---

## Project Structure

- `app/src/main/java/com/example/` — Kotlin source code (`auth`, `data`, `model`, `ui`)
- `app/src/main/res/` — Trilingual string resources (`values`, `values-en`, `values-ar`), Cairo/Tajawal fonts, drawables, and adaptive launcher icon
- `firestore.rules` — Zero-trust Cloud Firestore security rules
- `firestore.test.js` — Firestore rules emulator test suite
- `firebase.json` & `firebase-blueprint.json` — Firebase emulator config & schema blueprint

---

## Building Locally (After Cloning from GitHub)

### 1. Create or Restore the Debug Keystore
`debug.keystore` is excluded from Git by `.gitignore`. If `debug.keystore.base64` is present, decode it; otherwise generate a local debug keystore with `keytool`:

- **Generate with `keytool` (recommended if `debug.keystore.base64` is absent)**:
  ```bash
  keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
  ```
- **Or decode `debug.keystore.base64` (macOS / Linux)**:
  ```bash
  base64 -d debug.keystore.base64 > debug.keystore
  ```
- **Or decode on Windows (PowerShell)**:
  ```powershell
  [Convert]::FromBase64String((Get-Content debug.keystore.base64 -Raw)) | Set-Content -Encoding Byte debug.keystore
  ```

### 2. Build the Debug APK
- **Android Studio**: Open the root folder, wait for Gradle Sync, and click **Build > Build Bundle(s) / APK(s) > Build APK(s)** (or **Run**).
- **Command Line**:
  ```bash
  chmod +x gradlew
  ./gradlew assembleDebug
  ```
  The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

### 3. GitHub Actions Auto-Build
This repository includes `.github/workflows/android.yml`. Every push to `main` or `master` automatically builds `app-debug.apk` and attaches it under the **Actions > Artifacts** tab for direct download.

---

## Firebase Notes

- `app/google-services.json` is omitted during GitHub export for security. The APK still compiles via GitHub Actions, and to enable Google Sign-In & Firestore on your own build, download `google-services.json` from your Firebase Console and place it in `app/google-services.json`.
- Ensure your release or local debug SHA-1 fingerprint is registered in your Firebase project (`app/google-services.json`) for Google Sign-In to succeed on physical devices.
- To deploy Firestore rules:
  ```bash
  firebase deploy --only firestore:rules
  ```
