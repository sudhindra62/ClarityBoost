# CLARITYBOOST AI STUDIO — WP4 / WP5
# IMPLEMENTATION GAP ANALYSIS & REMEDIATION PRIORITY PLAN
## ROOT-CAUSE DEFECT REMEDIATION & PRODUCTION HARDENING

**Document Identifier:** `CB-GAP-PLAN-20261122`  
**Execution Date:** November 22, 2026  
**Workspace Root:** `C:\ClarityBoost_AIStudio`  
**Application ID:** `com.clarityboost.app`  
**Author:** REA (Technical Auditor) + Antigravity (Implementation Owner)  
**Reporting Controller:** ChatGPT — Chat 00 (Master Engineering Control)  

---

## 1. EXECUTIVE SUMMARY & GAP AUDIT

The independent audit conducted in `WP4_INDEPENDENT_SOURCE_AND_RUNTIME_AUDIT.md` uncovered four critical technical gaps that must be remediated to achieve full production readiness:

1. **Synthetic Landmark Leakage:** `FaceMeshLandmarkProvider.detectFaces` falls back to `synthesizeFallbackMesh()`, generating artificial coordinates on user photos when real detection fails.
2. **Missing Model Descriptor in ModelPackManager:** `models/face_landmarker.task` is not registered in the Option D catalog, causing unhandled `FileNotFoundException` in unbundled builds.
3. **OpenCV Native Mat Leaks on Cancellation:** Intermediate Mats in `EyeIrisRefinementStageHandler` and `TeethRefinementStageHandler` are not released if an exception occurs mid-stage.
4. **Legacy Cloud Traces:** `CLOUD_AI_ENABLED = true` in `app/build.gradle.kts` and unused `FileStorageManager` injection in `ImageEnhancementRepositoryImpl.kt`.

---

## 2. SURGICAL REMEDIATION BLUEPRINT

### Priority 1: Landmark Fallback Safety (Zero Synthetic Landmarks on Real Photos)
- **Target File:** `app/src/main/java/com/clarityboost/app/ai/landmarks/FaceMeshLandmarkProvider.kt`
- **Action:**
  - Change line 141 in `detectFaces(bitmap)` from `return synthesizeFallbackMesh(...)` to `return emptyList()`.
  - When detection fails or is unavailable, returning an empty list causes all downstream handlers (`EyeIrisRefinementStageHandler`, `TeethRefinementStageHandler`, `PortraitRelightStageHandler`) to cleanly skip without altering the photograph.
  - Rename `synthesizeFallbackMesh` to `synthesizeFallbackMeshForTesting()` and restrict its use to unit test verification.

### Priority 2: Option D Registration for MediaPipe Face Landmarker
- **Target File:** `app/src/main/java/com/clarityboost/app/ai/ModelPackManager.kt`
- **Action:**
  - Add `face_landmarker` to the `catalog` map:
    ```kotlin
    "face_landmarker" to ModelDescriptor(
        id = "face_landmarker",
        displayName = "MediaPipe Face Landmarker 478",
        version = "0.10.14",
        primaryFileName = "face_landmarker.task",
        primarySha256 = "...", // Computed SHA-256
        primarySizeBytes = 3_800_000L,
        isCoreBundled = false,
        requiredForFeatures = listOf("ai_face_restoration", "ai_beautify")
    )
    ```
  - In `FaceMeshLandmarkProvider.kt`, use `modelPackManager.ensureModelReady("face_landmarker")` to obtain the verified file path.

### Priority 3: Leak-Proof OpenCV Mat Disposal Scope
- **Target Files:**
  - `EyeIrisRefinementStageHandler.kt`
  - `TeethRefinementStageHandler.kt`
  - `PortraitRelightStageHandler.kt`
- **Action:**
  - Implement a `DisposableMatTracker` that registers every newly created `Mat` and guarantees release in an outer `finally` block, ensuring zero native leaks even if coroutine cancellation occurs during execution.

### Priority 4: Purge Legacy Cloud Configurations
- **Target Files:**
  - `app/build.gradle.kts`: Change `buildConfigField("boolean", "CLOUD_AI_ENABLED", "true")` to `buildConfigField("boolean", "CLOUD_AI_ENABLED", "false")`.
  - `ImageEnhancementRepositoryImpl.kt`: Remove unused `private val fileStorageManager: FileStorageManager` parameter from constructor.

---

## 3. IMPLEMENTATION SCHEDULE & ACCEPTANCE CRITERIA

| Priority | Task Description | Target File | Verification Metric |
|---|---|---|---|
| **P1** | Eliminate synthetic landmark fallback | `FaceMeshLandmarkProvider.kt` | Unit test proves `detectFaces` returns empty list on detection failure; photo pixels untouched. |
| **P2** | Integrate `face_landmarker.task` into Option D catalog | `ModelPackManager.kt` | `modelPackManager.ensureModelReady("face_landmarker")` resolves valid path. |
| **P3** | Leak-proof OpenCV Mat lifecycle | Refinement stage handlers | Valgrind / Android heap profiler confirms zero `Mat` memory increase after 50 repeated cancellations. |
| **P4** | Hard-code `CLOUD_AI_ENABLED = false` | `app/build.gradle.kts` | Zero cloud AI compilation flags; 100% on-device compliance verified. |
