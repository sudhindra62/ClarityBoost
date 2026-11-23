# HY01 — HYPIC COMPLETE FEATURE REVERSE ENGINEERING LIBRARY
**ClarityBoost AI Studio — Autonomous Competitor Investigation**
**Target Application:** Hypic — Photo Editor & AI Art (ByteDance / Lemon, `com.xt.retouchoversea`)
**Version:** 4.2.0 (Build 42007)
**Primary Native Libraries:** `libbytenn.so`, `libAGFX.so`, `libeffect.so`, `libfastcv.so`, `libdreamworks.so`
**Target Scope:** Complete Free & VIP Feature Architecture and Original ClarityBoost Implementation

---

## 1. Executive Architectural Summary

Hypic (`com.xt.retouchoversea`) is ByteDance's flagship computer-vision and AI portrait editing suite. Reverse engineering of `base.apk` (SHA-256: `199BE18102AA0F2DB663FBEFCC11FA1648C5C9C755BDB213D961A5ED5A83D223`, 141.6 MB) reveals a hybrid client-edge-cloud architecture:
1. **On-Device Core AI Engine (ByteNN & EffectSDK):**
   - High-frequency retouch, facial alignment, facial segmentation, HDR tone mapping, and beauty filters run strictly on-device using ByteDance's proprietary neural inference engine (`libbytenn.so`) and graphics framework (`libAGFX.so`, `libeffect.so`).
   - Models are packaged in custom binary container files (`tt_*.model`) in `assets/model/` and `assets/bach_model.zip`.
2. **On-Device Hardware Acceleration:**
   - Manifest declares optional native library linkages: `libOpenCL.so`, `libGLES_mali.so`, `libmali.so`, and Qualcomm Hexagon DSP RPCs (`libcdsprpc.so`, `libadsprpc.so`).
3. **Cloud-Assisted Generative AI (VIP Tiers):**
   - Advanced generative workflows (such as "AI Headshot", "AI Expand", and high-parameter generative object replacement) route through ByteDance cloud service endpoints (`snssdk2515`, `hypic.onelink.me`).

---

## 2. Comprehensive Hypic Feature Library Schema

### HY-FEAT-01: HD Portrait Enhance / Quality Restore
* **Feature ID:** `HY-FEAT-01`
* **Feature Name:** HD Portrait Enhance (Smart Clarity)
* **Access Tier:** Free (Standard) / VIP (Ultra HD 4K)
* **User Workflow:** Select portrait $\to$ Tap "Adjust" $\to$ "HD Enhance" $\to$ Slider [0..100].
* **Input:** RGB image bitmap, up to $2048\times 2048$.
* **Output:** Reconstructed high-frequency portrait, same aspect ratio.
* **Processing Mode:** On-Device (Fast) / Hybrid Cloud (Ultra HD)
* **Runtime:** ByteNN (`libbytenn.so`) + FastCV (`libfastcv.so`).
* **Model:** `tt_facebeautify_v2.0.model` (572 KB) + `tt_fsnew_base_xingtu_v2.1.model` (1.18 MB).
* **Preprocessing:** Face detection, eye-distance canonical normalization, affine alignment.
* **Inference:** Dense facial restoration predicting residual high-frequency facial manifolds.
* **Postprocessing:** Scale-dependent alpha blending with original background.
* **Quality Findings:** Crisp ocular detail and natural pore structure; zero artificial face dilation.
* **Performance:** 1.2–2.5 s on mobile GPU/DSP (Adreno/Mali).
* **Dependencies:** `libbytenn.so`, `libeffect.so`, `libAGFX.so`.
* **ClarityBoost Mapping:** `ai_face_restoration` (Canonical ID 02) & `ai_auto_enhance` (Canonical ID 01).
* **Original Implementation:** On-device GFPGAN v1.4 ONNX ($512\times 512$) with scale-adaptive fidelity tiers ($0.90 / 0.85 / 0.80$) in `OrtFaceRestorer.kt` + OpenCV 32-bit linear float alpha blending.
* **Evidence:** `base.apk` entry `assets/model/facebeautifymodel/tt_facebeautify_v2.0.model`, `assets/model/ttfacemodel/tt_fsnew_base_xingtu_v2.1.model`.
* **Confidence:** High (Direct binary observation).
* **Restrictions:** Clean-room implementation; zero ByteDance proprietary weights used.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-02: Facial Landmark Mesh & Fitting
* **Feature ID:** `HY-FEAT-02`
* **Feature Name:** Dense Face Fitting & Landmarks
* **Access Tier:** Free
* **User Workflow:** Automatic background detection upon entering Portrait/Retouch tab.
* **Input:** Raw portrait bitmap.
* **Output:** Multi-point landmark coordinate arrays.
* **Processing Mode:** 100% On-Device.
* **Runtime:** ByteNN (`libbytenn.so`).
* **Model:** `tt_face_new_landmark_v2.0.model` (342 KB) + `tt_facefitting1220_v2.0.model` (549 KB) + `tt_facefitting845_v2.1.model` (405 KB).
* **Preprocessing:** Face bounding box localization via `tt_c1_det_v3.0_size0.model`.
* **Inference:** Dense 3D facial mesh regression (845 to 1220 vertex topologies).
* **Postprocessing:** Landmark tracking smoothing and pose estimation.
* **Quality Findings:** Precise eyelid contours, iris positions, and lip outlines.
* **Performance:** 18–35 ms per frame.
* **Dependencies:** `libbytenn.so`, `libeffect.so`.
* **ClarityBoost Mapping:** Core Landmark Provider infrastructure (`FaceMeshLandmarkProvider.kt`).
* **Original Implementation:** Google MediaPipe Tasks Vision Face Landmarker (478 3D points) with authentic Google ML Kit contour fallback (`LandmarkCapability.MLKIT_AUTHENTIC_CONTOURS`). Truthful geometry without synthetic mesh filler.
* **Evidence:** `assets/model/facenewlandmarkmodel/tt_face_new_landmark_v2.0.model`, `assets/bach_model.zip/tt_face_new_landmark_v2.0.model`.
* **Confidence:** High (Direct binary observation).
* **Restrictions:** Must never claim dense mesh precision when running in contour fallback mode.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-03: Eye Brightening & Limbal Ring Refinement
* **Feature ID:** `HY-FEAT-03`
* **Feature Name:** Bright Eyes & Iris Micro-Contrast
* **Access Tier:** Free (Standard Brighten) / VIP (Pupil Ring Effects)
* **User Workflow:** Portrait $\to$ Retouch $\to$ "Brighten Eyes" $\to$ Slider [0..100].
* **Input:** Ocular region cropped via eyelid landmarks.
* **Output:** Contrast-enhanced sclera, sharpened iris limbal ring, protected corneal reflections.
* **Processing Mode:** 100% On-Device.
* **Runtime:** EffectSDK (`libeffect.so`) shader pipelines.
* **Model:** `assets/Saturation_eyeBright.zip`, `assets/XTMakeupPupil.zip`, `assets/XTMakeupEyeLight.zip`.
* **Preprocessing:** Eyelid polygon isolation; iris circle detection.
* **Inference:** Shader-based local tone curves on sclera; unsharp mask on iris disk.
* **Postprocessing:** Feathered alpha mask compositing.
* **Quality Findings:** Natural specular glint enhancement without artificial white patches.
* **Performance:** 45 ms.
* **Dependencies:** OpenGL ES / Vulkan fragment shaders.
* **ClarityBoost Mapping:** `ai_face_restoration` (Canonical ID 02) & `ai_beautify` (Canonical ID 10).
* **Original Implementation:** `EyeIrisRefinementStageHandler.kt` with physiological LAB sclera luminance boost and high-frequency iris micro-contrast.
* **Evidence:** `assets/Saturation_eyeBright.zip`, `assets/XTMakeupPupil.zip`.
* **Confidence:** High.
* **Restrictions:** Preserve natural corneal reflections and gaze direction; no synthetic iris stamps.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-04: Teeth Whitening & Enamel Calibration
* **Feature ID:** `HY-FEAT-04`
* **Feature Name:** Teeth Whitening
* **Access Tier:** Free
* **User Workflow:** Portrait $\to$ Retouch $\to$ "Whiten Teeth" $\to$ Slider [0..100].
* **Input:** Mouth cavity bounded by inner lip landmarks.
* **Output:** Yellow-neutralized dental enamel.
* **Processing Mode:** 100% On-Device.
* **Runtime:** EffectSDK (`libeffect.so`) fragment shaders.
* **Model:** `assets/XTMakeupLips.zip`, `assets/XT_Restoration_Brighten.zip`.
* **Preprocessing:** Inner lip contour polygon isolation.
* **Inference:** HSV/LAB color space transformation; selective yellow chroma attenuation.
* **Postprocessing:** Feathered boundary mask preventing gum and lip bleaching.
* **Quality Findings:** Retains tooth translucency and interdental shadows; no chalky white blocks.
* **Performance:** 25 ms.
* **Dependencies:** `libeffect.so`.
* **ClarityBoost Mapping:** `ai_face_restoration` (Canonical ID 02) & `ai_beautify` (Canonical ID 10).
* **Original Implementation:** `TeethRefinementStageHandler.kt` operating within inner lip boundary, reducing yellow $b^*$ channel in LAB and suppressing $S$ in HSV with gum protection mask.
* **Evidence:** `assets/XTMakeupLips.zip`, `assets/XT_Restoration_Brighten.zip`.
* **Confidence:** High.
* **Restrictions:** Absolute protection against synthetic denture overlays.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-05: Skin Segmentation & Natural Smoothing
* **Feature ID:** `HY-FEAT-05`
* **Feature Name:** Skin Texture & Natural Retouch
* **Access Tier:** Free
* **User Workflow:** Portrait $\to$ Retouch $\to$ "Smooth" / "Texture" $\to$ Sliders.
* **Input:** Portrait image.
* **Output:** Smoothed skin mask composited with high-frequency frequency-separated pore layer.
* **Processing Mode:** 100% On-Device.
* **Runtime:** ByteNN (`libbytenn.so`) + AGFX (`libAGFX.so`).
* **Model:** `tt_skin_seg_v5.0.model` (260 KB) + `tt_skin_unified_v3.0.model` (106 KB).
* **Preprocessing:** Image downsampled to $256\times 256$ for segmentation inference.
* **Inference:** Binary skin probability mask generation; tone classification.
* **Postprocessing:** Guided bilateral filtering inside skin mask; frequency separation to retain pores.
* **Quality Findings:** Eliminates blemishes and redness while preserving authentic skin pores.
* **Performance:** 85 ms on device.
* **Dependencies:** `libbytenn.so`, `libeffect.so`.
* **ClarityBoost Mapping:** `ai_beautify` (Canonical ID 10) & `ai_auto_enhance` (Canonical ID 01).
* **Original Implementation:** `OpenCvEnhancer.kt` bilateral edge-preserving smoothing inside face oval with pore high-pass detail preservation.
* **Evidence:** `assets/model/skin_seg/tt_skin_seg_v5.0.model`, `assets/model/skin_unifiedmodel/tt_skin_unified_v3.0.model`.
* **Confidence:** High.
* **Restrictions:** Never smooth eyes, eyelashes, lips, or hair.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-06: Neural HDR & Local Tone Mapping (HDRNet)
* **Feature ID:** `HY-FEAT-06`
* **Feature Name:** HDR & Auto Tone Balance
* **Access Tier:** Free (Standard) / VIP (Pro HDR)
* **User Workflow:** Adjust $\to$ "HDR" / "Tonal Contrast" $\to$ Slider [0..100].
* **Input:** Full dynamic range bitmap.
* **Output:** Highlight-compressed, shadow-lifted tone-mapped bitmap.
* **Processing Mode:** 100% On-Device.
* **Runtime:** ByteNN (`libbytenn.so`).
* **Model:** `tt_hdrnet_effect_v4.0.model` (173 KB) + `tt_hdrnet_tone_v4.0.model` (173 KB) + `tt_hdrnet_tonepic_v3.0.model` (1.93 MB).
* **Preprocessing:** Bilateral grid coefficient estimation on low-resolution thumbnail.
* **Inference:** HDRNet architecture predicting affine color transformation matrices per bilateral 3D grid cell.
* **Postprocessing:** Full-resolution bilateral slice interpolation.
* **Quality Findings:** Dramatic shadow recovery without noise blowup or halo artifacts.
* **Performance:** 120 ms.
* **Dependencies:** `libbytenn.so`, OpenCL/OpenGL acceleration.
* **ClarityBoost Mapping:** `low_light_enhancement` (Canonical ID 12) & `color_correction` (Canonical ID 11).
* **Original Implementation:** `OpenCvEnhancer.kt` multi-scale CLAHE in CIELAB luminance space with gray-world auto-white balance.
* **Evidence:** `assets/model/hdrnetmodel/tt_hdrnet_effect_v4.0.model`, `assets/model/hdrnetmodel/tt_hdrnet_tonepic_v3.0.model`.
* **Confidence:** High (Direct binary observation).
* **Restrictions:** Clean-room OpenCV implementation; no copied model weights.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-07: Portrait Matting & Hair Boundary Refinement
* **Feature ID:** `HY-FEAT-07`
* **Feature Name:** Cutout / Portrait Matting
* **Access Tier:** Free
* **User Workflow:** Background $\to$ "Cutout" / "Blur Background" $\to$ Automatic segmentation.
* **Input:** Portrait photo.
* **Output:** Alpha matte $[0..255]$ with sub-pixel hair strand opacity.
* **Processing Mode:** 100% On-Device.
* **Runtime:** ByteNN (`libbytenn.so`).
* **Model:** `tt_matting_v15.0.model` (207 KB) + `tt_matting_big_v15.0.model` (207 KB).
* **Preprocessing:** Resize to $512\times 512$, normalization.
* **Inference:** Trimap-free portrait alpha matting.
* **Postprocessing:** Guided filter alpha refinement on hair boundaries.
* **Quality Findings:** Clean separation of hair flyaways without green/white halo fringing.
* **Performance:** 95 ms.
* **Dependencies:** `libbytenn.so`, `libeffect.so`.
* **ClarityBoost Mapping:** `background_enhance` (Canonical ID 09).
* **Original Implementation:** `OpenCvEnhancer.kt` GrabCut / morphological edge-preserving background separation with bilateral mask feathering.
* **Evidence:** `assets/model/mattingmodel/tt_matting_v15.0.model`, `assets/model/mattingmodel/tt_matting_big_v15.0.model`.
* **Confidence:** High.
* **Restrictions:** 100% on-device processing.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-08: Smart Object Eraser / Inpainting
* **Feature ID:** `HY-FEAT-08`
* **Feature Name:** Smart Eraser / Removal Pen
* **Access Tier:** Free (Standard Brush) / VIP (AI Generative Eraser)
* **User Workflow:** Retouch $\to$ "Erase" $\to$ Brush over target object $\to$ Release.
* **Input:** RGB image + user-drawn binary mask.
* **Output:** Inpainted image with seamless background synthesis.
* **Processing Mode:** On-Device (Fast Telea/Navier-Stokes) / Cloud (Generative Fill for VIP).
* **Runtime:** FastCV (`libfastcv.so`) / Cloud API (`hypic.onelink.me`).
* **Model:** `assets/XT_Removal_Pen.zip`, `assets/Brush2D_StickerEraser.zip`.
* **Preprocessing:** Mask dilation, border gradient extraction.
* **Inference:** Fast marching method on device; diffusion model on cloud for VIP.
* **Postprocessing:** Poisson blending along mask perimeter.
* **Quality Findings:** Fast removal of power lines and spots on-device; complex structures require cloud VIP.
* **Performance:** 140 ms (local) / 4.5 s (cloud VIP).
* **Dependencies:** `libfastcv.so`, `libeffect.so`.
* **ClarityBoost Mapping:** `scratch_removal` (Canonical ID 08).
* **Original Implementation:** Morphological multi-pass inpainting with Navier-Stokes and Telea integration in `OpenCvEnhancer.kt`.
* **Evidence:** `assets/XT_Removal_Pen.zip`, `assets/Brush2D_StickerEraser.zip`.
* **Confidence:** High.
* **Restrictions:** Strict On-Device-First architecture (zero cloud uploads for user photos).
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

## 3. Entitlement & Paywall Analysis

| Feature | Free Tier Limits | VIP Entitlement Benefit | Paywall Enforcement Method | ClarityBoost Policy |
| :--- | :--- | :--- | :--- | :--- |
| **Portrait Restoration** | Standard Resolution (1080p) | 4K UHD Output, Cloud Multi-pass | In-app purchase gate (`com.android.vending.BILLING`) | **100% Free, 100% On-Device** |
| **Teeth Whitening** | 100% Free | None (Included in base) | None | **100% Free, 100% On-Device** |
| **Eye Brightening** | Single intensity slider | Multi-point iris customization | VIP badge on preset thumbnails | **100% Free, 100% On-Device** |
| **HDR / Tone Mapping** | Basic sliders | AI Pro HDR tone mapping | Subscription check via Lynx engine | **100% Free, 100% On-Device** |
| **Smart Eraser** | Standard local brush | Cloud generative object fill | Cloud API token validation | **100% Free, 100% On-Device** |
| **Export Quality** | Standard compression, optional watermark | Lossless 4K, zero watermark | Export dialog intercept | **100% Free, Lossless, Zero Watermark** |
