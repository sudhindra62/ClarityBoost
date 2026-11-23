# HY04 — CLARITYBOOST HYPIC-INSPIRED ORIGINAL FEATURE IMPLEMENTATION
**ClarityBoost AI Studio — Autonomous Competitor Investigation**
**Target Application:** Hypic (ByteDance, `com.xt.retouchoversea`)
**ClarityBoost Modules:** `com.clarityboost.app.ai` & `com.clarityboost.app.data.enhancement`
**Status:** Clean-Room Implemented, Truthful Landmark Architecture & Production-Integrated

---

## 1. Executive Summary

This specification documents the clean-room, original implementation of Hypic-inspired capabilities inside ClarityBoost AI Studio. All implementations adhere strictly to the **On-Device-First Architecture Charter**, the **14 Canonical Mode Invariant**, and **Anatomical / Landmark Truthfulness Directives**.

---

## 2. Priority Implementation Upgrades (WP3C)

### 2.1. Face Geometry & Landmark Architecture Truthfulness
* **Problem Addressed:** The previous ML Kit fallback in `FaceMeshLandmarkProvider.kt` generated an ellipse of ~350 synthetic points and claimed to be a full 478-point MediaPipe mesh. This violated engineering truthfulness, risking anatomical distortion if synthetic filler coordinates were interpreted as measured anatomy.
* **Original Solution Implemented:**
  1. Introduced explicit capability typing:
     ```kotlin
     enum class LandmarkCapability {
         AUTHENTIC_478_DENSE_MESH, // Authentic MediaPipe Tasks Vision 478 dense 3D points
         MLKIT_AUTHENTIC_CONTOURS,  // Authentic Google ML Kit Face Contours (discrete polygons)
         SYNTHETIC_TEST_MESH,       // Explicitly flagged unit-test-only synthetic mesh
         UNAVAILABLE                // Failed detection or uninitialized
     }
     ```
  2. In `FaceMeshResult`:
     - When `AUTHENTIC_478_DENSE_MESH`: contains 478 measured 3D landmarks from MediaPipe Tasks Vision.
     - When `MLKIT_AUTHENTIC_CONTOURS`: `landmarks` is `emptyList()`. It **NEVER claims 478 points** and **NEVER fills synthetic ellipse points**.
     - Provides truthful, separate measured contour properties:
       * `authenticFaceOval: List<LandmarkPoint3D>`
       * `authenticLeftEyeContour: List<LandmarkPoint3D>`
       * `authenticRightEyeContour: List<LandmarkPoint3D>`
       * `authenticInnerLipContour: List<LandmarkPoint3D>`
       * `authenticOuterLipContour: List<LandmarkPoint3D>`
       * `authenticLeftIrisCenter: LandmarkPoint3D?`
       * `authenticRightIrisCenter: LandmarkPoint3D?`
       * `authenticLeftIrisBoundary: List<LandmarkPoint3D>`
       * `authenticRightIrisBoundary: List<LandmarkPoint3D>`
  3. Accessor methods (`getLeftEyeContour()`, `getInnerLipContour()`, `getFaceOval()`, `getLeftIrisPoints()`) dynamically return the authentic measured points regardless of whether the backend is MediaPipe or ML Kit.
  4. If an operation strictly requires dense surface geometry (e.g., 3D mesh depth deformation), it checks `face.isDenseMesh`. If false, it safely bypasses with an explicit logged reason instead of operating on hallucinated filler coordinates.

### 2.2. Natural Skin Processing & Pore Preservation
* **Hypic Approach:** Dual-model cascade (`tt_skin_seg_v5.0.model` for mask, `tt_skin_unified_v3.0.model` for tone) with bilateral filtering and frequency-separated pore synthesis.
* **ClarityBoost Clean-Room Implementation:**
  - `OpenCvEnhancer.kt` and `OrtFaceRestorer.kt`:
    * Isolates facial skin area using the authentic face oval boundary.
    * Applies edge-preserving bilateral filtering ($d = 9$, $\sigma_{Color} = 75$, $\sigma_{Space} = 75$) strictly inside the skin region.
    * Preserves high-frequency pore texture by applying scale-adaptive GFPGAN v1.4 fidelity weight ($w = 0.85$ default, $0.90$ for low-res).
    * Never applies global smoothing to eyes, eyebrows, hair, lips, or beard stubble.

### 2.3. Facial Micro-Enhancement (Eyes, Teeth, Lips)
* **Eye & Iris Refinement (`EyeIrisRefinementStageHandler.kt`):**
  - Isolates eyelid contour polygon and extracts ocular centroid.
  - Normalizes sclera in LAB color space: lifts $L^*$ by $+6\%$ and neutralizes red/yellow chromaticity ($a^*, b^*$).
  - Enhances iris micro-contrast via high-frequency unsharp mask on the iris disk, sharpening the limbal ring while strictly preserving pupil center, natural corneal glints, and gaze vector.
* **Teeth Whitening (`TeethRefinementStageHandler.kt`):**
  - Isolates inner lip contour polygon (mouth cavity).
  - Evaluates dental enamel chroma in HSV color space: suppresses yellow saturation ($S \gets S \cdot (1 - w)$ where $w = 0.25$) and normalizes value ($V \gets \min(255, V \cdot (1 + 0.12w))$).
  - Uses physiological chroma thresholds to ensure gums and lips are never whitened.

### 2.4. Neural HDR & Local Tone Mapping
* **Hypic Approach:** HDRNet bilateral grid (`tt_hdrnet_effect_v4.0.model`, `tt_hdrnet_tonepic_v3.0.model`).
* **ClarityBoost Clean-Room Implementation (`OpenCvEnhancer.kt`):**
  - Multi-scale CIELAB luminance processing:
    1. Converts image to CIELAB space.
    2. Separates luminance channel ($L^*$).
    3. Applies Contrast Limited Adaptive Histogram Equalization (CLAHE) with clip limit $2.0$ and grid size $8\times 8$ to expand local shadow contrast without blowing out highlights.
    4. Applies Gray-World chromatic adaptation across $a^*$ and $b^*$ channels to remove color casts and stabilize skin tones.
    5. Converts back to RGB with highlight clamping below 250 in 8-bit space.

### 2.5. Background Matting & Hair Boundary Refinement
* **Hypic Approach:** `tt_matting_v15.0.model` (207 KB).
* **ClarityBoost Clean-Room Implementation (`OpenCvEnhancer.kt`):**
  - Foreground-background trimap estimation using authentic face oval and upper body contours.
  - Iterative GrabCut segmentation combined with bilateral edge feathering ($\sigma = 3.0$) along hair boundaries to prevent edge halos or background leakage.

### 2.6. Smart Object Removal & Inpainting
* **Hypic Approach:** FastCV Telea inpainting on-device; diffusion inpainting on cloud for VIP.
* **ClarityBoost Clean-Room Implementation (`OpenCvEnhancer.kt`):**
  - 100% On-Device multi-pass morphological inpainting supporting both Telea fast-marching and Navier-Stokes fluid-dynamics boundary propagation.
  - Dynamic mask feathering and Poisson boundary blending to eliminate hard edges.

---

## 3. Preservation of 14 Canonical Feature Modes

All implementations are mapped into the exact 14 canonical feature modes:
1. `ai_auto_enhance`
2. `ai_face_restoration`
3. `ai_uhd_upscaling`
4. `ai_denoise`
5. `ai_deblur`
6. `old_photo_restoration`
7. `ai_colorization`
8. `scratch_removal`
9. `background_enhance`
10. `ai_beautify`
11. `color_correction`
12. `low_light_enhancement`
13. `jpeg_artifact_removal`
14. `smart_sharpening`

Zero feature modes have been added, renamed, or deleted. All mappings are continuous and verified.
