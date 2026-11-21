# CLARITYBOOST — MASTER BLOCKERS, DEFICIENCIES & RISK REGISTER
**Audit Run ID:** master_project_audit_20261018_1820 | **Date:** October 18, 2026

This document presents a comprehensive, transparent risk assessment of all unresolved items in the ClarityBoost project. Every item is classified with root-cause analysis, mitigation, and required resolution actions.

---

## 1. Executive Risk Summary

* **Internal Application Code Deficiencies:** **0** (All internal Kotlin, Compose, Room, WorkManager, and ONNX ML code is fully implemented and passes all automated tests).
* **External Ecosystem Provisioning Blockers:** **3**
* **Implemented Unverified Features:** **1**
* **Technical Debt / Architectural Risks:** **1**

---

## 2. External Ecosystem Blockers

### Blocker 1: Google Sign-In SHA-1 Registration (`EXT-01` / `NAV-03`)
* **Category:** Authentication & Cloud Sync
* **Severity:** Medium (Non-blocking for core app utility due to complete Guest Mode support)
* **Root Cause:**
  Google Sign-In Credential Manager requires the SHA-1 signing certificate fingerprint of the app's debug and release keystores to be added to the Google Cloud / Firebase Console project settings. Without this registration, `GoogleAuthClient.kt` receives an `ApiException: 10 (DEVELOPER_ERROR)` during live token exchange.
* **Mitigation Already in Place:**
  `GuestModeManager.kt` ensures that any user can bypass sign-in with 1 click. Full enhancement capabilities, history persistence, and local credit tracking are completely functional in Guest Mode.
* **Required Action:**
  The project owner must run `keytool -list -v -keystore <keystore>` and paste the SHA-1 and SHA-256 fingerprints into the Firebase Console under Project Settings -> Android Apps.

---

### Blocker 2: Google Play In-App Products Live Configuration (`EXT-02` / `BIL-05`)
* **Category:** Monetization & In-App Billing
* **Severity:** Medium (App functions smoothly with default local credits)
* **Root Cause:**
  `BillingManager.kt` uses Google Play Billing Library v7 and queries product IDs `credits_10`, `credits_50`, and `premium_monthly`. Google Play Billing returns an empty product list until these in-app product IDs are created, priced, and activated in the Google Play Console under **Monetize -> In-app products / Subscriptions**.
* **Mitigation Already in Place:**
  The app includes a local offline credit ledger (`CreditRepository.kt`) that seeds new installs with free enhancement credits and safely decrements upon each enhancement.
* **Required Action:**
  The Google Play Console merchant account owner must register the corresponding SKU IDs and publish them to an Internal Testing track.

---

### Blocker 3: Production Release Signing Keystore & Secrets (`PI-02` / `REL-05`)
* **Category:** Release Packaging & CI/CD
* **Severity:** High (Required before uploading to Google Play Store)
* **Root Cause:**
  The project is configured to produce `app-release-unsigned.apk`. A valid production keystore (`release.keystore`), keystore password, key alias, and key password must be supplied to generate a signed Android App Bundle (`.aab`) for Google Play.
* **Mitigation Already in Place:**
  The build system successfully compiles with full R8 optimization, ProGuard rules, and lint-vital checks via `assembleRelease`.
* **Required Action:**
  Provide the signing configuration via environment variables (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) in the build pipeline.

---

## 3. Implemented Unverified Feature

### Feature 1: Local Video Enhancement Pipeline (`SUP-01` / `AI-10`)
* **Category:** On-Device AI / Media Processing
* **Status:** IMPLEMENTED UNVERIFIED
* **Description:**
  `LocalVideoEnhancer.kt` and `VideoEnhancementWorker.kt` exist in the production source tree. They implement frame extraction via `MediaMetadataRetriever`, per-frame upscaling/restoration, and re-encoding.
* **Audit Finding:**
  While the Kotlin code compiles and is structurally sound, no automated instrumented test has passed a real MP4 video end-to-end through this worker on `emulator-5554`.
* **Required Action:**
  Add a targeted instrumented test in `app/src/androidTest/` that creates a synthetic 1-second 30fps MP4 video, passes it to `LocalVideoEnhancer`, and verifies that the output video is generated without dropped frames or out-of-memory errors.

---

## 4. Technical Debt & Distribution Optimization Risk

### Risk 1: Monolithic APK Size (678 MB)
* **Category:** App Distribution & User Acquisition
* **Description:**
  Because the complete GFPGAN v1.4 ONNX model (340 MB) and Real-ESRGAN x4 ONNX model (66 MB) are bundled directly inside `app/src/main/assets/models/`, the compiled release APK is approximately 678 MB.
* **Impact:**
  Google Play imposes a 150 MB limit for standard base APKs.
* **Recommended Architecture Optimization:**
  Migrate model assets from standard APK assets to **Google Play Feature Delivery / Play Asset Delivery (PAD)** using an `install-time` asset pack. This satisfies Play Store limits while preserving 100% offline functionality immediately upon installation.
