# CLARITYBOOST — AUTHORITATIVE CHATGPT NEW CONVERSATION HANDOFF
**Audit Timestamp:** 2026-10-20 12:05:00 IST  
**Project Root:** `C:\ClarityBoost_AIStudio`  
**Application ID:** `com.clarityboost.app`  
**Current HEAD Commit:** `d85428705531dc2ce20073e9745123ad5fc44db5` (Branch `main`)  
**Verified Baseline Stash Commit:** `9fffc9e2311d3c2df889adb1d70194de6fc82672` (Branch `recovery-post-audit-start`)  
**Active Emulator:** `emulator-5554` (AVD: `ClarityBoost_AndroidStudio`, Android 16 / API 36 / x86_64)  
**Reconciled Status:** **71 / 75 (94.7%) VERIFIED COMPLETE**, **3 BLOCKED EXTERNAL**, **1 IMPLEMENTED UNVERIFIED**  

---

## COPY-PASTE PROMPT FOR NEW CHATGPT CONVERSATION

```markdown
# CLARITYBOOST AI IMAGE ENHANCER — SESSION RESUMPTION & EXECUTION DIRECTIVE

You are continuing development on **ClarityBoost**, a production-grade Android AI Image Enhancer app.

### 1. CORE PROJECT PARAMETERS
* **Project Root:** `C:\ClarityBoost_AIStudio`
* **Application ID:** `com.clarityboost.app`
* **Platform:** Android 16 (API 36 target / API 26 min), Kotlin, Jetpack Compose, ONNX Runtime, OpenCV, ML Kit, Room, WorkManager, Hilt.
* **Active Git Branch:** `main` (HEAD: `d85428705531dc2ce20073e9745123ad5fc44db5`).
* **Active Emulator:** `emulator-5554` (AVD: `ClarityBoost_AndroidStudio`, Android 16 / API 36) is running and responsive.

### 2. NON-NEGOTIABLE DEVELOPMENT CONSTITUTION
1. **Strictly Additive Workflow:** Never delete, truncate, or discard existing working modules, phases, tests, or screens.
2. **Never Delete Entire Project:** You must NEVER delete the repository or project files under any circumstance.
3. **Protected AI Assets:** Never modify, re-export, quantize, or retrain the 4 frozen ONNX model files:
   - `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx` (SHA-256: `9ed7fdbc91cdf62d8389b38472ca5a9f71197e42d35795c4a01998725dd088ab`)
   - `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx.data` (SHA-256: `b36605ee150b4aa5c191ce6ed8036b0e63c57388e16c55e6d548e0ba4677225d`)
   - `app/src/main/assets/models/realesrgan_x4.onnx` (SHA-256: `1fb6cb0d959e7ff9f89f05307ebf46fe58770a69d415df6bde7d4642b6d5a75c`)
   - `app/src/main/assets/models/realesrgan_x4.onnx.data` (SHA-256: `e4d71ffa437370ec1256fd59c67cd317dd6d6be875b1dbf838c8035459ad2444`)
4. **100% On-Device AI:** Image processing executes entirely on device; no images or user data are ever uploaded to cloud servers.
5. **Preserve Working Tree:** The working tree contains uncommitted, verified UI enhancements, Room optimizations, and build rules that must NOT be discarded via reset or clean.

### 3. VERIFIED ACCOMPLISHMENTS (DO NOT RE-IMPLEMENT OR BREAK)
* **105 / 105 JVM Unit Tests PASS** across 14 test classes (`./gradlew testDebugUnitTest`).
* **3 / 3 Phase B Connected Android Tests PASS** (`com.clarityboost.app.data.PhaseBOfflinePersistenceTest`).
* **8 / 8 Canonical Image Categories PASS** with verified high-fidelity parity to Python references.
* **100% Offline Room Persistence:** AppDatabase and SQLite cache store jobs, URI paths, and status across app reopen.
* **1-Click Guest Mode:** Immediate access to image enhancement without sign-in; local credit ledger decrementing verified.
* **R8 Minification Enabled:** `app-release-unsigned.apk` (664 MB) and `app-release.aab` (495 MB) assemble cleanly with ProGuard shrinking.
* **October 18 UI Upgrades:** Guest fast-path, 4s timeout query protection, 0ms spinner, "Saved in Photos / Gallery ✓" notification, AndroidX Photo Picker.

### 4. RECONCILED REQUIREMENTS SCORECARD
* Total Audited Requirements: 75
* `VERIFIED COMPLETE`: 71 (94.7%)
* `BLOCKED EXTERNAL`: 3 (4.0%) [EXT-01: Firebase SHA-1, EXT-02: Play Console SKUs, PI-02: Keystore]
* `IMPLEMENTED UNVERIFIED`: 1 (1.3%) [SUP-01: Video Enhancement automated tests]

### 5. IMMEDIATE NEXT WORK ORDER
Consult `audit_20261020/FINAL_75_REQUIREMENT_REGISTER.csv` and `CLARITYBOOST_REMAINING_WORK_ORDER.md`:
1. **Manifest Consolidation:** Consolidate duplicate `FileProvider` declarations in `AndroidManifest.xml` (`.fileprovider` vs `.provider`).
2. **Release Keystore Signing:** Configure `signingConfigs.release` in `app/build.gradle.kts` for production APK/AAB signing.
3. **Play Asset Delivery (PAD):** Extract the 407 MB model assets into an install-time dynamic asset pack to satisfy Google Play's 150 MB initial download limit.
4. **Video Enhancement Automated Suite:** Create unit and instrumented tests for `LocalVideoEnhancer` and `VideoEnhancementWorker`.
5. **Physical Hardware Validation:** Generate signed release APK for installation and smoke testing on a physical Android device.

Please confirm you have read and understood this baseline and state your immediate next action.
```
