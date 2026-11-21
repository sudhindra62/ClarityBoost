# ClarityBoost — Phase 4: Implementation Plan & Reference Pipeline Fidelity

**Document Version:** 1.0.0  
**Date:** October 11, 2026  
**Project Root:** `C:\ClarityBoost_AIStudio`  
**Target Environment:** Android Emulator (`emulator-5554`, Android 16 / API 36, x86_64)  
**Author:** Senior Android Computer-Vision & ML Inference Validation Engineer  
**Status:** **PLANNING ONLY — STRICT STOP POINT ENFORCED (NO CODE MODIFIED)**

---

## 1. Objective & Product Requirement

The required product behavior is:

> **When a user selects an image and taps Enhance in the Android app, the output must reproduce the validated Python reference pipeline's enhancement behavior and visual quality as closely as technically achievable.**

### Authoritative Acceptance References
1. **Original Test Input:** `test_inputs\closeup_portrait.jpeg` ($720 \times 1344$, SHA-256: `7D7A28D3...`)
2. **Python Full Pipeline Reference:** `test_outputs\01_closeup_portrait.png` ($2880 \times 5376$, SHA-256: `3DE267D6...`, RetinaFace + GFPGAN + Real-ESRGAN x4)
3. **Python Direct Real-ESRGAN Reference:** `test_outputs\01_closeup_portrait_reference.png` ($2880 \times 5376$, SHA-256: `987DC658...`, Real-ESRGAN x4 only)
4. **Existing Android Phase 3C Output:** `validation_android_runtime\phase3c_run_20261011_closeup_portrait\enhanced_ac27ab8f-0f1e-4500-8da1-2cbf4590de89.jpg` ($2880 \times 5376$, SHA-256: `4107D71F...`, GFPGAN bypassed due to zero detected faces)
5. **Phase 3E & 3F Reports and Visual Review Deliverables:**
   - `PHASE_3E_FACE_DETECTION_DIAGNOSTICS.md`
   - `PHASE_3F_LANDMARK_AUDIT_AND_VISUAL_REVIEW.md`
   - `validation_android_runtime\phase3f_visual_review\01_before_after_overview.png`
   - `validation_android_runtime\phase3f_visual_review\02_face_detail_comparison.png`
   - `validation_android_runtime\phase3f_visual_review\03_alignment_diagnostic.png`

---

## 2. Forensic Audit Findings & Verified Root Causes

A comprehensive audit of `reference_python/`, `facexlib`, and the Android production source code established three distinct root causes that currently prevent Android from reproducing the Python full-pipeline reference:

### Root Cause 1: Landmark Ordering Cross-Inversion in `OrtFaceRestorer.kt`
- **Location:** `app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt` lines 111–117.
- **Defect:** In `srcPoints`, the author mapped `rightEye` to Index 0 and `leftEye` to Index 1, and similarly inverted `mouthRight` (Index 3) and `mouthLeft` (Index 4).
- **Physical Coordinates:** In ML Kit, `LEFT_EYE` has $X \approx 157.3$ (**viewer's left**), whereas `RIGHT_EYE` has $X \approx 650.8$ (**viewer's right**).
- **Canonical GFPGAN Template (`dstPoints`):** Point 0 is $(192.98, 239.94)$ (**viewer's left**), and Point 1 is $(318.90, 239.94)$ (**viewer's right**).
- **Mathematical Impact:** `org.opencv.calib3d.Calib3d.estimateAffinePartial2D` solves for similarity transforms where $\det(M) = s^2 > 0$ and cannot mirror coordinates. When given crossed landmarks, the solver rotates the face crop by **$+94.98^\circ$ (sideways)**.
- **Proof:** Proven mathematically and empirically in Phase 3F; verified via script that correcting the ordering produces an upright rotation of **$-8.73^\circ$** with scale $0.3106$.

### Root Cause 2: Face Detector Sensitivity Configuration
- **Location:** `app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt` lines 69–72.
- **Defect:** The production detector builds `FaceDetectorOptions` with default parameters without specifying `setMinFaceSize(...)` or applying an aspect-ratio-preserving downscale.
- **Impact on $720 \times 1344$ Portrait:** ML Kit's default `minFaceSize = 0.1f` combined with portrait aspect ratio caused anchor generators to reject the face candidate (`count = 0`).
- **Python Parity Finding:** In `reference_python/clarityboost_production.py` line 145, `facexlib.get_face_landmarks_5(resize=640)` downsizes the image to 640p before detection and multiplies returned coordinates by the scale factor.
- **Phase 3E Evidence:**
  - Setting `setMinFaceSize(0.05f)` detected 1 face on native $720 \times 1344$ bitmap in 2,008 ms.
  - Resizing to 640p detected 1 face in 610 ms (3.3x faster).
  - Both configurations return identical landmark locations within sub-pixel accuracy.

### Root Cause 3: GFPGAN Restoration Weight Blending Parity
- **Location:** `reference_python/clarityboost_production.py` lines 45 & 367–378; `reference_python/clarityboost_pipeline_reference.py` line 30.
- **Defect in Android:** `OrtFaceRestorer.kt` currently uses 100% of the raw neural network output (`restoredFaceBgr`) without blending the original aligned face crop.
- **Python Reference Standard:** The validated Python reference explicitly uses:
  $$\text{restored\_face} = \text{weight} \cdot \text{restored} + (1.0 - \text{weight}) \cdot \text{cropped\_original}$$
  with `GFPGAN_WEIGHT = 0.5`. This prevents uncanny-valley over-smoothing, preserves natural skin texture, and matches `test_outputs/01_closeup_portrait.png`.

---

## 3. Targeted, Minimal Proposed Patch

To preserve maximum architecture stability and prevent unintended regressions, **100% of the required changes are encapsulated strictly within a single file**:  
`app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt`.

No other production files need modification. `LocalImageEnhancer.kt`, `OrtUpscaler.kt`, and `ImageEnhancementWorker.kt` already contain the proper sequential bindings (`restoreFaces` $\to$ `upscale`).

### Exact Surgical Diff Proposal

```kotlin
// FILE: app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt

// ---------------------------------------------------------------------
// CHANGE A: Detector Configuration (Lines 69-72)
// ---------------------------------------------------------------------
<<<< ORIGINAL CODE
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .build()
==== PROPOSED FIX
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.05f)
            .build()
>>>>

// ---------------------------------------------------------------------
// CHANGE B: Landmark Ordering (Lines 111-117)
// ---------------------------------------------------------------------
<<<< ORIGINAL CODE
                val srcPoints = MatOfPoint2f(
                    Point(rightEye.x.toDouble(), rightEye.y.toDouble()),
                    Point(leftEye.x.toDouble(), leftEye.y.toDouble()),
                    Point(nose.x.toDouble(), nose.y.toDouble()),
                    Point(mouthRight.x.toDouble(), mouthRight.y.toDouble()),
                    Point(mouthLeft.x.toDouble(), mouthLeft.y.toDouble())
                )
==== PROPOSED FIX
                val srcPoints = MatOfPoint2f(
                    Point(leftEye.x.toDouble(), leftEye.y.toDouble()),
                    Point(rightEye.x.toDouble(), rightEye.y.toDouble()),
                    Point(nose.x.toDouble(), nose.y.toDouble()),
                    Point(mouthLeft.x.toDouble(), mouthLeft.y.toDouble()),
                    Point(mouthRight.x.toDouble(), mouthRight.y.toDouble())
                )
>>>>

// ---------------------------------------------------------------------
// CHANGE C: GFPGAN Weight Blending (Lines 195-197)
// ---------------------------------------------------------------------
<<<< ORIGINAL CODE
                        // Convert GFPGAN RGB output → BGR for blending into OpenCV BGR currentMat
                        restoredFaceBgr = Mat()
                        Imgproc.cvtColor(restoredFace, restoredFaceBgr, Imgproc.COLOR_RGB2BGR)

                        inverseMatrix = Mat()
                        Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)
==== PROPOSED FIX
                        // Convert GFPGAN RGB output → BGR for blending into OpenCV BGR currentMat
                        val restoredRawBgr = Mat()
                        Imgproc.cvtColor(restoredFace, restoredRawBgr, Imgproc.COLOR_RGB2BGR)

                        // Blend with original aligned crop matching Python reference (GFPGAN_WEIGHT = 0.5)
                        restoredFaceBgr = Mat()
                        Core.addWeighted(restoredRawBgr, 0.5, alignedFace, 0.5, 0.0, restoredFaceBgr)
                        restoredRawBgr.release()

                        inverseMatrix = Mat()
                        Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)
>>>>
```

---

## 4. Protected Assets & Untouched Files

Under the Phase 4 charter, the following files and directories are **strictly immutable**:

### Immutable Models & References
* `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx` (`9ED7FDBC...`)
* `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx.data` (`B36605EE...`)
* `app/src/main/assets/models/realesrgan_x4.onnx` (`1FB6CB0D...`)
* `app/src/main/assets/models/realesrgan_x4.onnx.data` (`E4D71FFA...`)
* Entire `reference_python/` directory and scripts.
* Entire `test_inputs/` directory.
* Entire `test_outputs/` directory.

### Explicitly Protected Production Code
* `app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt`
* `app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt`
* `app/src/main/java/com/clarityboost/app/ai/ModelAssetManager.kt`
* `app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt`
* `app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt`
* All UI screens, components, view models, navigation graphs, WorkManager, Firebase, and billing logic.
* All build files (`build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`).

---

## 5. Test Matrix & Execution-Cost Estimate

To strictly avoid launching expensive 30-minute full-pipeline runs prematurely, validation is staged in bounded gates:

```
[ Gate 1: Fast InstrumentedTest ]  (~30 seconds)
       ↓ Passes (1 face, 5 landmarks, GFPGAN restored, inverse warped)
[ Gate 2: Full Production Enhancement ] (~29 minutes on emulator-5554)
       ↓ Passes (Real-ESRGAN x4, 24 tiles, 2880x5376 output generated)
[ Gate 3: Regression Coverage ] (~2 minutes)
       ↓ No-face, multi-face, full-body detection verification
[ Gate 4: Quantitative & Visual Review ] (~1 minute)
```

### Detailed Test Matrix

| Test Suite / Step | Target Scope | Execution Environment | Expected Duration | Pass Criteria |
| :--- | :--- | :--- | :--- | :--- |
| **Stage 1: Fast Unit/Instrumentation Test** | `OrtFaceRestorerTest.kt` on `closeup_portrait.jpeg` | `emulator-5554` (API 36) | **~30 seconds** | 1 face detected, upright affine matrix ($\theta \approx -8.7^\circ$), GFPGAN session runs, restored face non-null, valid blended output. |
| **Stage 2: Full Production Enhancement** | End-to-end production workflow via app / WorkManager | `emulator-5554` (API 36) | **~29 minutes** | Logcat confirms: (1) `ML Kit face count=1`, (2) `GFPGAN face reintegration completed`, (3) `Real-ESRGAN upscaling started`, (4) 24 tiles processed, (5) $2880 \times 5376$ output saved. |
| **Stage 3: No-Face Regression** | `no face.jpeg`, `landscape.jpeg` | `emulator-5554` (API 36) | **~15 seconds** | `ML Kit face count=0`, GFPGAN cleanly bypassed, original bitmap passed directly to upscaler, zero crash/exception. |
| **Stage 4: Multi-Face Regression** | `group photo.jpeg` | `emulator-5554` (API 36) | **~30 seconds** | Multiple faces detected, each face landmarked and sequentially processed without cross-face corruption. |
| **Stage 5: Full-Body Regression** | `full_half body person.jpeg` | `emulator-5554` (API 36) | **~15 seconds** | Smaller face detected with `minFaceSize(0.05f)`, landmarks valid. |

---

## 6. Proposed Parity Metric Thresholds

Rather than arbitrary guesses, thresholds are derived from empirically measured baseline variations:
- **Baseline runtime variation:** Measured between Python Direct Reference and Android 3C Output: MAE = 2.20, RMSE = 3.92, PSNR = 36.26 dB, SSIM = 0.9975.
- **GFPGAN contribution delta:** Measured between Python Direct Reference and Python Full Reference: MAE = 2.84, RMSE = 5.05, PSNR = 34.06 dB.

### Proposed Acceptance Thresholds for Full Pipeline Parity

| Metric | Threshold | Justification |
| :--- | :--- | :--- |
| **Global MAE** | $\mathbf{\le 3.50}$ | Captures natural float32 vs ONNX runtime and sub-pixel landmark alignment variations while ensuring facial enhancement parity. |
| **Global RMSE** | $\mathbf{\le 6.50}$ | Precludes large localized pixel deviations or inverted artifacts. |
| **Global PSNR** | $\mathbf{\ge 32.50\text{ dB}}$ | Exceeds standard compression fidelity bounds. |
| **Global SSIM** | $\mathbf{\ge 0.990}$ | Ensures structural preservation of background, hair, and clothing. |
| **Face Crop SSIM** | $\mathbf{\ge 0.920}$ | Localized to facial bounding box; confirms true GFPGAN reconstruction (previously ~0.80 when GFPGAN was bypassed). |

---

## 7. Before / After Visual Validation Plan

Upon completion of the production enhancement run, a dedicated validation suite will generate:
1. `validation_android_runtime/phase4_visual_validation/01_full_pipeline_overview.png`:
   - 3-Panel comparison: Original ($720 \times 1344$) $\vert$ Python Full ($2880 \times 5376$) $\vert$ Android Phase 4 Output ($2880 \times 5376$).
2. `validation_android_runtime/phase4_visual_validation/02_face_detail_parity.png`:
   - 4-Panel spatial face crop comparison: Original $\vert$ Python Full $\vert$ Android Phase 3C (bypassed) $\vert$ Android Phase 4 (restored).
3. `validation_android_runtime/phase4_visual_validation/03_difference_heatmap.png`:
   - Absolute difference error heatmap between Android Phase 4 Output and Python Full Reference.

---

## 8. Rollback Procedure

Before applying any edit:
1. Create a timestamped backup of the target file:
   `Copy-Item app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt.bak_phase4`
2. If any failure or unexpected regression occurs during Stage 1 or 2:
   `Copy-Item app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt.bak_phase4 app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt -Force`
3. Git restoration fallback:
   `git checkout -- app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt`

---

## 9. Risks and Unresolved Questions

1. **Emulator Runtime Duration (~29 minutes):**
   - *Risk:* Full-image Real-ESRGAN x4 on Android emulator CPU takes ~29 minutes for 24 tiles.
   - *Mitigation:* Gate 1 executes the fast test harness (~30 seconds) verifying landmark alignment, affine matrix, and GFPGAN inference before launching Gate 2.
2. **Sub-pixel Landmark Discrepancy between ML Kit and RetinaFace:**
   - *Risk:* ML Kit and RetinaFace use slightly different facial feature points (e.g. eye pupil center vs eye corners).
   - *Mitigation:* The 5-point similarity affine transform least-squares fit absorbs sub-pixel variations, yielding near-identical bounding scale and rotation angles ($-8.7^\circ$).
3. **Thermal / Memory Constraints on Emulator:**
   - *Risk:* The emulator process has been running as a daemon.
   - *Mitigation:* Memory checks in Phase 3C confirmed 1.8+ GB free heap, and intermediate bitmaps/tensors are released systematically.

---

## 10. Required Governance Stop

> [!CAUTION]
> **GOVERNANCE STOP ACTIVATED**  
> In strict compliance with the prompt directives:
> - Zero production code files have been modified.
> - Zero build configurations have been altered.
> - Zero models or reference baselines have been touched.
>
> **Execution is blocked at this point. Implementation will proceed only after receiving your explicit approval of this plan.**
