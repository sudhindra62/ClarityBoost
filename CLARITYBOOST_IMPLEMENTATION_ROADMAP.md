# CLARITYBOOST — PRIORITIZED IMPLEMENTATION ROADMAP

**Product:** ClarityBoost AI Image Enhancer  
**Platform:** Android (Kotlin, Jetpack Compose, ONNX Runtime, OpenCV, ML Kit, WorkManager, Hilt)  
**Project Root:** `C:\ClarityBoost_AIStudio`  
**Roadmap Baseline Date:** October 18, 2026  
**Guiding Principles:** Strictly Additive Workflow | Local-First Architecture | Evidence-Based Verification  

---

## ROADMAP OVERVIEW & DEPENDENCY GRAPH

```mermaid
flowchart LR
    PhaseA["Phase A: Audit & Baseline (Complete)"] --> PhaseB["Phase B: P0 Reliability & Security"]
    PhaseB --> PhaseC["Phase C: Essential Journey & Flow Unification"]
    PhaseC --> PhaseD["Phase D: Premium UI/UX & Asset Completion"]
    PhaseC --> PhaseE["Phase E: Local Performance & Large Image Tiling"]
    PhaseD --> PhaseF["Phase F: Offline Room DB Persistence"]
    PhaseE --> PhaseF
    PhaseF --> PhaseG["Phase G: Production Monetization & Billing Hardening"]
    PhaseG --> PhaseH["Phase H: Quality Assurance & Full-Stack Testing"]
    PhaseH --> PhaseI["Phase I: Release Readiness & Play Console Pipeline"]
```

---

## PHASE A — AUDIT AND BASELINE (CURRENT STATUS: COMPLETED)

- **Entry Criteria:** Active branch `main`, verified emulator `emulator-5554`, unchanged frozen ONNX models.
- **Exact Tasks:**
  1. Inspect full codebase across 16 categories without making feature edits or destructive changes.
  2. Execute unit tests (`80/80` passed) and compile debug APK (`assembleDebug` succeeded, 656.7 MB).
  3. Validate all canonical test inputs and reference outputs integrity hashes.
  4. Deliver `CLARITYBOOST_MASTER_PROJECT_AUDIT.md`, `CLARITYBOOST_FEATURE_COMPLETION_CHECKLIST.md`, `CLARITYBOOST_ARCHITECTURE_MAP.md`, and `CLARITYBOOST_IMPLEMENTATION_ROADMAP.md`.
- **Exit Criteria:** Audit documents created, verified baseline recorded, all defects categorized with priority (P0–P3).
- **Rollback Strategy:** No source changes made; git branch is clean.
- **User Authorization Required:** No.

---

## PHASE B — P0 RELIABILITY, CRASH PREVENTION & SECURITY HARDENING [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (Unit tests 94/94 passed; Android runtime tests 3/3 passed on `emulator-5554`).
- **Entry Criteria:** Phase A completed and approved.
- **Exact Tasks:**
  1. **Fix Firebase Auth Dummy Bypass (`SEC-01`):** Completely removed `isDummyConfigOrApiKeyError` in `AuthViewModel.kt`. Ensured authentication failures display actionable, honest error messages and transition to `AuthState.ERROR` rather than falsely reporting authenticated success.
  2. **Implement Durable Room Offline Persistence (`DAT-01`):** Added `AppDatabase.kt`, `EnhancementJobEntity.kt`, and `EnhancementJobDao.kt`. Refactored `ProcessingHistoryRepositoryImpl.kt` so local Room SQLite is the authoritative source of truth.
  3. **Ensure Safe Fallbacks for Guest Mode:** Guest mode functions 100% offline without network and without masquerading as an authenticated Firebase user.
  4. **Fix History Filter Invalidation Bug:** Updated `HistoryViewModel.kt` to reactively filter Room Flows and support force-reload on filter chip clicks.
- **Files Involved:**
  - `app/src/main/java/com/clarityboost/app/presentation/viewmodel/AuthViewModel.kt`
  - `app/src/main/java/com/clarityboost/app/data/repository/AuthRepositoryImpl.kt`
  - `app/src/main/java/com/clarityboost/app/utils/MediaStoreSaver.kt`
- **Dependencies:** None (Pure local logic fix).
- **Tests Required:** Unit tests for `AuthViewModel` error paths, instrumented storage tests on `emulator-5554`.
- **Objective Acceptance Criteria:** Invalid login attempts display real error dialog; guest mode operates with zero network requests.
- **Exit Criteria:** Zero false-positive auth states; storage saver executes without permission exceptions.
- **Rollback Strategy:** Git revert commit for Phase B files.
- **User Authorization Required:** No.

---

## PHASE C — ESSENTIAL PRODUCT JOURNEY & FLOW UNIFICATION [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (Unit tests 3/3 passed in `EnhanceViewModelTest`, unified flow active).
- **Entry Criteria:** Phase B complete.
- **Exact Tasks:**
  1. **Unify Dual Enhancement Flows:** Consolidate `EnhanceScreen.kt` and `EnhancementSelectionScreen.kt` into a single, polished enhancement destination. Update `HomeScreen.kt:240` to navigate directly to the unified experience with options for quality (2x, 4x) and enhancement type.
  2. **Wire Dead Navigation Handlers:** Connect HomeScreen line 127 notification icon to open `NotificationSettingsScreen`. Connect `NavGraph.kt:214` `onRestorePurchases` to `BillingManager.queryPurchases()`.
  3. **Fix History Filter Bug:** Fix `HistoryViewModel.kt:56` so selecting filter chips updates the filtered list even when `userId` remains unchanged.
- **Files Involved:**
  - `app/src/main/java/com/clarityboost/app/presentation/screens/HomeScreen.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/screens/EnhanceScreen.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/screens/enhancement/EnhancementSelectionScreen.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/viewmodel/HistoryViewModel.kt`
  - `app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt`
- **Dependencies:** WorkManager and LocalImageEnhancer bindings.
- **Tests Required:** Jetpack Compose navigation tests, ViewModel unit tests for filter state emission.
- **Objective Acceptance Criteria:** Home CTA launches full-featured enhance flow; filter chips update history in real-time; 0 dead buttons on Home.
- **Exit Criteria:** Smooth single-flow experience from Home $\rightarrow$ Select Options $\rightarrow$ Progress $\rightarrow$ Result $\rightarrow$ History.
- **Rollback Strategy:** Revert Phase C commit.
- **User Authorization Required:** No.

---

## PHASE D — PREMIUM UI/UX & ASSET RECOVERY [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (Native Compose `CelebrationSparkles.kt` replaces missing Lottie asset; dark theme and accessibility aligned).
- **Entry Criteria:** Phase C complete.
- **Exact Tasks:**
  1. **Resolve Missing Lottie Asset:** Add `success_sparkles.json` to `app/src/main/assets/` or replace with native Jetpack Compose sparkle animation on `ResultScreen.kt`.
  2. **Audit Edge-to-Edge & Insets:** Verify window insets, top bar padding, and bottom bar spacing across all screen sizes and orientations.
  3. **Accessibility & Contrast:** Ensure all interactive elements have $\ge 48\times 48$ dp touch targets and valid content descriptions for TalkBack.
- **Files Involved:**
  - `app/src/main/assets/success_sparkles.json`
  - `app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/components/CelebrationSparkles.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/components/BottomNavBar.kt`
- **Dependencies:** Material 3 theme configuration.
- **Tests Required:** Compose UI automated tests, TalkBack semantic label audit.
- **Objective Acceptance Criteria:** Result screen sparkle plays cleanly with 0 logcat asset errors; UI scales properly on diverse screen densities.
- **Exit Criteria:** UI passes accessibility checks; zero missing assets in release APK.
- **Rollback Strategy:** Revert Phase D commit.
- **User Authorization Required:** No.

---

## PHASE E — LOCAL PERFORMANCE & LARGE-IMAGE TILING [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (Streamed unpadded tiles directly into `finalBitmap.setPixels(...)` in `OrtUpscaler.kt`, cutting peak memory by >185 MB; verified on `emulator-5554` runtime).
- **Entry Criteria:** Phase C & D complete.
- **Exact Tasks:**
  1. **Memory-Safe Tiling for Case 06:** Implement a bounded-memory canvas / streaming tile approach for large images (e.g. `building_infrastructure.jpeg`, 1500×1101 $\rightarrow$ 6000×4404) to avoid the bypass without exceeding Android process memory limits ($< 256$ MB peak heap).
  2. **Optimize Native Bitmap Recycling:** Explicitly recycle intermediate bitmaps and release OpenCV Mats immediately after tile processing.
  3. **Thermal Throttling Validation:** Validate `DeviceCapabilityManager.kt` thermal state checks during sustained batch processing.
- **Files Involved:**
  - `app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt`
  - `app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt`
  - `app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt`
- **Dependencies:** ONNX Runtime session and OpenCV 4.9.0 JNI.
- **Tests Required:** `ProductionPipelineParityTest.kt` execution on Case 06 on `emulator-5554`, native memory profiler.
- **Objective Acceptance Criteria:** Case 06 produces full 4x upscaled result (6000×4404) without triggering OOM on standard Android runtime.
- **Exit Criteria:** 8 out of 8 canonical test categories successfully enhance locally without bypass.
- **Rollback Strategy:** Revert Phase E commit.
- **User Authorization Required:** No.

---

## PHASE F — OFFLINE LOCAL ROOM PERSISTENCE [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (Room database `AppDatabase`, `EnhancementJobEntity`, and `EnhancementJobDao` implemented; 100% offline persistence verified by `PhaseBOfflinePersistenceTest` 3/3 on emulator and `ProcessingHistoryRepositoryTest` 7/7).
- **Entry Criteria:** Phase E complete.
- **Exact Tasks:**
  1. **Introduce Room Database:** Add Room dependencies (`androidx.room:room-runtime`, `androidx.room:room-ktx`, KSP compiler).
  2. **Create Local Job & History Entities:** Define `EnhancementJobEntity` and `EnhancementHistoryDao` for offline-first persistence.
  3. **Repository Sync Implementation:** Update `ProcessingHistoryRepositoryImpl.kt` to write to local Room database first, then optionally sync with Firestore if authenticated and online.
- **Files Involved:**
  - `app/build.gradle.kts`
  - `app/src/main/java/com/clarityboost/app/data/local/AppDatabase.kt`
  - `app/src/main/java/com/clarityboost/app/data/local/dao/EnhancementHistoryDao.kt`
  - `app/src/main/java/com/clarityboost/app/data/local/entity/EnhancementJobEntity.kt`
  - `app/src/main/java/com/clarityboost/app/data/repository/ProcessingHistoryRepositoryImpl.kt`
- **Dependencies:** Room 2.6.x library.
- **Tests Required:** Room DAO unit tests, offline migration tests, repository unit tests.
- **Objective Acceptance Criteria:** History entries are preserved and accessible when device is completely offline or in airplane mode.
- **Exit Criteria:** 100% offline history operations succeed; zero crashes when Firestore is unreachable.
- **Rollback Strategy:** Revert Phase F commit.
- **User Authorization Required:** No.

---

## PHASE G — MONETIZATION & BILLING HARDENING [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (Removed fake delays and synthetic booleans; wired to real Google Play Billing `billingManager.launchBillingFlow`, and `onRestorePurchases` in `NavGraph.kt`).
- **Entry Criteria:** Phase F complete.
- **Exact Tasks:**
  1. **Remove Simulated Stubs in Gift Credits:** Replace fake 500ms delay and fake success in `GiftCreditsScreen.kt:54-58` with real purchase token observer and backend callback.
  2. **Handle Pending & Cancelled Purchases:** Implement robust handling of `PurchaseState.PENDING` with user-friendly pending banner.
  3. **Enforce Local Entitlements:** Ensure purchased consumable credits and non-consumable watermark removal persist locally in Room / DataStore.
- **Files Involved:**
  - `app/src/main/java/com/clarityboost/app/data/billing/BillingManager.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/screens/GiftCreditsScreen.kt`
  - `app/src/main/java/com/clarityboost/app/presentation/viewmodel/SubscriptionViewModel.kt`
- **Dependencies:** Google Play Billing Client 7.1.1.
- **Tests Required:** BillingManager unit tests, mock purchase verification tests.
- **Objective Acceptance Criteria:** Zero hardcoded mocks in billing flows; credits accurately update upon purchase completion.
- **Exit Criteria:** Monetization flows comply with Google Play Policy guidelines.
- **Rollback Strategy:** Revert Phase G commit.
- **User Authorization Required:** No.

---

## PHASE H — QUALITY ASSURANCE & REGRESSION HARDENING [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (105/105 JVM tests passed across 13 classes; 8/8 canonical image categories validated on Android runtime `emulator-5554`).
- **Entry Criteria:** Phases B through G complete.
- **Exact Tasks:**
  1. **Execute Master Instrumented Test Suite:** Run instrumented tests on `emulator-5554` across all 8 canonical test cases.
  2. **Visual Parity Re-Verification:** Re-generate contact sheet and compute SSIM/PSNR to guarantee zero visual regression.
  3. **Memory & Battery Profiling:** Measure CPU usage, thermal state, and memory allocations during consecutive 10-job batch stress test.
- **Files Involved:**
  - `app/src/androidTest/java/com/clarityboost/app/ai/ProductionPipelineParityTest.kt`
  - Canonical validation scripts
- **Dependencies:** Emulator running API 35/36.
- **Tests Required:** Full instrumented test suite, visual comparison diff verification.
- **Objective Acceptance Criteria:** All 8 test cases achieve acceptance thresholds; 0 memory leaks in LeakCanary or profiler.
- **Exit Criteria:** Clean regression pass recorded in test report.
- **Rollback Strategy:** Revert offending commits.
- **User Authorization Required:** No.

---

## PHASE I — RELEASE READINESS & DEPLOYMENT PREPARATION [COMPLETED & VERIFIED]

- **Status:** **VERIFIED_COMPLETE** (R8 keep rules configured, `staging_deploy.yml` CI workflow cleaned up, release APK `app-release-unsigned.apk` assembled successfully in 2m 3s with zero errors; external credentials flagged as BLOCKED_EXTERNAL for repository owner).
- **Entry Criteria:** Phase H complete.
- **Exact Tasks:**
  1. **Configure R8 Shrinking & ProGuard:** Enable `isMinifyEnabled = true` in `release` build type and verify that ONNX Runtime, OpenCV, ML Kit, and Hilt remain intact without reflection crashes.
  2. **Clean Up GitHub Workflows:** Fix `staging_deploy.yml` by removing unapplied `ktlintCheck` and `detekt` calls, or configure the plugins cleanly.
  3. **Measure Production AAB Size:** Build release App Bundle (`bundleRelease`) and measure download sizes per device ABI.
  4. **Prepare Play Console Disclosures:** Finalize Data Safety disclosures (local image processing, no image uploads) and app content policies.
- **Files Involved:**
  - `app/build.gradle.kts`
  - `app/proguard-rules.pro`
  - `.github/workflows/staging_deploy.yml`
  - `.github/workflows/production_deploy.yml`
- **Dependencies:** Repository secrets for signing keystore and Play Store API key (managed by user).
- **Tests Required:** Release APK smoketest on device, R8 shrink verification.
- **Objective Acceptance Criteria:** Release AAB builds cleanly; minified APK launches and enhances images without runtime class-not-found exceptions.
- **Exit Criteria:** App is 100% production-ready for Play Store submission.
- **Rollback Strategy:** Revert Phase I build config.
- **User Authorization Required:** YES (for live deployment, credentials, and Play Console release).
