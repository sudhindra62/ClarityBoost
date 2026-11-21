# CLARITYBOOST — REMAINING WORK ORDER & RELEASE ROADMAP
**Audit Date:** October 20, 2026 | **Project Root:** `C:\ClarityBoost_AIStudio`

---

## PRIORITIZED IMPLEMENTATION WORK ORDER

This document outlines the exact, prioritized sequence of technical actions required to transition ClarityBoost from its verified audit state to commercial release on the Google Play Store.

---

### Task 1: Consolidate AndroidManifest FileProvider Declarations (P1 — Tech Debt)
* **Problem:** `AndroidManifest.xml` defines two separate `androidx.core.content.FileProvider` tags:
  1. `${applicationId}.fileprovider` (used in `FilePickerManager.kt`)
  2. `${applicationId}.provider` (used in `ResultViewModel.kt`)
* **Solution:** Consolidate into a single canonical provider `${applicationId}.fileprovider`, update references in `ResultViewModel.kt` and `FilePickerManager.kt`, and verify image sharing and photo picking continue to function without error.

---

### Task 2: Release Keystore Configuration & Build Signing (P0 — Release Blocker)
* **Problem:** `app-release.aab` and `app-release-unsigned.apk` are currently unsigned.
* **Solution:**
  1. Create a production keystore (or inject existing keystore secrets).
  2. Configure `signingConfigs.release` in `app/build.gradle.kts` using environment variables.
  3. Validate `./gradlew.bat assembleRelease` and `./gradlew.bat bundleRelease` produce signed release artifacts.

---

### Task 3: Play Asset Delivery (PAD) Architecture Setup (P1 — Play Store Compliance)
* **Problem:** Google Play limits base APKs to 150 MB. ClarityBoost's 407 MB of model weights currently live inside `app/src/main/assets/models/`.
* **Solution:**
  1. Create an asset pack module `:models_pack` using `install-time` delivery.
  2. Move the 4 ONNX model files into `:models_pack/src/main/assets/models/`.
  3. Update `ModelLoader.kt` to retrieve model assets via Android's `AssetPackManager` or asset manager fallback.
  4. Verify base APK shrinks to <35 MB while full offline inference functions immediately upon installation.

---

### Task 4: External Google Ecosystem Dashboards Configuration (P0 — External Blockers)
* **EXT-01 (Firebase Google Sign-In):**
  - Extract SHA-1 and SHA-256 fingerprints from debug and release keystores via `keytool`.
  - Add fingerprints to the Firebase Console Android app configuration.
  - Download updated `google-services.json` and replace `app/google-services.json`.
* **EXT-02 (Play Console In-App Billing):**
  - Set up merchant account in Google Play Console.
  - Create in-app products: `credits_10`, `credits_50`.
  - Create subscription: `premium_monthly`.
  - Activate products and publish app to an Internal Testing track.

---

### Task 5: Video Enhancement Automated Test Suite (P2 — Supplementary Feature)
* **Problem:** `LocalVideoEnhancer.kt` and `VideoEnhancementWorker.kt` exist in source code, but have 0 automated tests (`IMPLEMENTED_UNVERIFIED`).
* **Solution:**
  1. Create `LocalVideoEnhancerTest.kt` in `app/src/test/`.
  2. Add unit tests for video frame extraction, batch processing coordination, and output reassembly.
  3. Test with a short 3-second sample MP4 on `emulator-5554`.

---

### Task 6: Physical Android Device Sideload & Smoke Test (P1 — QA Gate)
* **Action:** Install the signed release APK on a physical Android phone via `adb install -r app-release.apk`.
* **Validation:** Execute a full user journey on real mobile hardware:
  - Photo selection from real camera roll.
  - On-device AI enhancement of portrait and high-resolution images.
  - Memory and thermal stability verification.
  - Image export to device gallery.
