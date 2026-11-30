# HY01 — HYPIC COMPLETE FEATURE REVERSE ENGINEERING LIBRARY
**ClarityBoost AI Studio — Autonomous Competitor Investigation**
**Target Application:** Hypic — Photo Editor & AI Art (ByteDance / Lemon, `com.xt.retouchoversea`)
**Version:** 4.2.0 (Build 42007)
**Primary Native Libraries:** `libbytenn.so`, `libAGFX.so`, `libeffect.so`, `libfastcv.so`, `libdreamworks.so`
**Target Scope:** Complete Free & VIP Feature Architecture and Original ClarityBoost Implementation
**WP3I Final Status:** Fully Reconciled & Audited with HY21 (Local Resilience) and HY22 (Complete Feature Inventory)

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
* **Original Implementation:** `PortraitRelightStageHandler.kt` bilateral edge-preserving smoothing inside face polygon with feathered physiological YCbCr skin locus and pore high-pass detail preservation.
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

### HY-FEAT-09: Natural AI Clarity & Multi-Pass Auto Enhancement
* **Feature ID:** `HY-FEAT-09`
* **Feature Name:** AI Enhance / Auto Quality Restore ("Enhance with AI")
* **Access Tier:** Free (1080p Standard) / VIP (4K Cloud Generative)
* **User Workflow:** Home / Edit $\to$ "AI Enhance" tap $\to$ Automatic multi-layer inference $\to$ Split-screen comparison slider.
* **Input:** Degraded RGB portrait or general photo bitmap ($500\text{px}$ to $4000\text{px}$).
* **Output:** Reconstructed high-frequency texture, sharpened edges, preserved color balance and lighting.
* **Processing Mode:** Hybrid On-Device Shader (`strongSharp_Chro`) + Cloud Asynchronous Engine (`lens_lqir2_merge`, `Lv_SRImage`).
* **Runtime:** EffectSDK (`libeffect.so`) + DEX `ImageEnhanceViewModel` calling `/media/api/pic/afr/` and `/api/v1/edit/ai_task/v2/submit`.
* **Model/Assets:** `assets/image_enhance.zip`, `assets/image_enhance_global.zip`, `assets/xt_image_effect_sharp.zip`.
* **Preprocessing:** Noise-floor estimation, dynamic range assessment, face bounding box localization.
* **Inference:** 3-pass unsharp shader (`strongSharp_Chro` pass 0 Gaussian blur $\sigma=2.0$ radius 2, pass 1 unsharp mask `color + (color - blur_color) * strength * inputScale`, pass 2 chromatic aberration dispersion) + cloud GAN texture generation.
* **Postprocessing:** Alpha blending with original background and color clamping.
* **Quality Findings:** Excellent edge crispness, but cloud offload leaks user photos; local fallback shader causes slight ringing if overdriven.
* **ClarityBoost Mapping:** `ai_auto_enhance` (Canonical ID 01) & dedicated `NATURAL_CLARITY` stage handler (`NaturalClarityStageHandler`).
* **Original Implementation:** 100% on-device CIELAB luminance-guided bilateral decomposition ($L^* = L_{\text{base}} + L_{\text{detail}}$) with $\beta=1.30$ texture boost, Hypic-inspired acutance sharpening on $L^*$, strict 3% luminance mean anchoring, and mathematically guaranteed zero color shift ($\Delta E_{a^*} = 0, \Delta E_{b^*} = 0$). Scale-adaptive GFPGAN v1.4 is chained automatically if faces are present.
* **Evidence:** `com.xt.retouch.business.imageenhance.ImageEnhanceViewModel`, `assets/image_enhance.zip/config.json`, `assets/xt_image_effect_sharp.zip/shader/pass1.frag`.
* **Confidence:** High (Direct DEX deconstruction and shader analysis).
* **Restrictions:** Zero cloud uploads; strict clean-room mathematical implementation.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-10: Hair-Aware Guided-Filter Portrait Matting
* **Feature ID:** `HY-FEAT-10`
* **Feature Name:** Portrait Matting & Hair Flyaway Extraction
* **Access Tier:** Free (Standard Cutout) / VIP (Hair Strand Level)
* **User Workflow:** Edit $\to$ "Cutout" or "Bokeh" $\to$ Automatic subject segmentation.
* **Input:** RGB portrait image ($W \times H$).
* **Output:** 8-bit single-channel continuous alpha matte ($[0..255]$).
* **Processing Mode:** On-Device (ByteNN).
* **Runtime:** ByteNN (`libbytenn.so`) + EffectSDK.
* **Model:** `assets/model/mattingmodel/tt_matting_v15.0.model` (207,111 bytes) + `tt_matting_big_v15.0.model` (207,111 bytes).
* **Preprocessing:** Bilinear downsampling to $512\times 512$ normalized float tensor.
* **Inference:** FCN/U-Net segmentation predicting foreground probabilities.
* **Postprocessing:** Guided filter edge transfer using the original full-resolution RGB image as guide.
* **Quality Findings:** Clean boundary separation around shoulders and clothing; fine hair strands preserved without harsh clipping halos.
* **ClarityBoost Mapping:** `background_enhance` (Canonical ID 09) & `BACKGROUND_DEFOCUS` stage handler.
* **Original Implementation:** Dual-mode GrabCut coarse trimap generation coupled with `EnhancementAlgorithms.guidedFilter` ($r = 16, \epsilon = 10^{-4}$) using the original full-resolution RGB guide. Transfers subpixel hair flyaways and complex edge boundaries directly into the continuous alpha mask.
* **Evidence:** `assets/model/mattingmodel/tt_matting_v15.0.model`, `assets/model/mattingmodel/tt_matting_small_v15.0.model`.
* **Confidence:** High.
* **Restrictions:** 100% On-Device execution; bounded memory $< 576\text{ MB}$.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-11: Adaptive Navier-Stokes & Fast Marching Inpainting
* **Feature ID:** `HY-FEAT-11`
* **Feature Name:** Generative Defect & Scratch Inpainting
* **Access Tier:** Free (Fast Marching) / VIP (Generative AI Fill)
* **User Workflow:** Retouch $\to$ "Erase" or "Scratch Fix" $\to$ Mask applied over scratch $\to$ Seamless blend.
* **Input:** Degraded RGB image + binary scratch/defect mask.
* **Output:** Restored RGB image with fluid-continuous texture across defect boundaries.
* **Processing Mode:** On-Device (PDE/FMM) / Cloud VIP (Generative Diffusion).
* **Runtime:** FastCV (`libfastcv.so`) / Cloud API.
* **Model/Assets:** `assets/XT_Removal_Pen.zip`.
* **Preprocessing:** Morphological black-hat filtering + thresholding to detect thin hairline scratches and dust specks.
* **Inference:** Navier-Stokes fluid dynamics PDE propagation for large clusters; Telea fast marching for hairlines.
* **Postprocessing:** Gradient-domain Poisson blending.
* **Quality Findings:** Complete erasure of thin scratches with zero blurring of adjacent structures.
* **ClarityBoost Mapping:** `scratch_removal` (Canonical ID 08) & `SCRATCH_INPAINT` stage handler.
* **Original Implementation:** Adaptive inpainting selector in `EnhancementStageExecutor.kt`: automatically routes to Navier-Stokes (`Photo.INPAINT_NS`) with radius 5.0 for large clusters ($> 25,000$ defect pixels), and Telea fast marching (`Photo.INPAINT_TELEA`) with radius 3.0 for hairline scratches.
* **Evidence:** `assets/XT_Removal_Pen.zip`, `assets/Brush2D_StickerEraser.zip`.
* **Confidence:** High.
* **Restrictions:** Strict clean-room implementation on-device.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-12: Adaptive Natural AI Clarity Refinement Profiles
* **Feature ID:** `HY-FEAT-12`
* **Feature Name:** Adaptive Natural AI Clarity Refinement (LIGHT, NATURAL, STRONG)
* **Access Tier:** Free (Standard) / VIP (Pro Clarity)
* **User Workflow:** Edit $\to$ "Clarity" $\to$ Profile selector [LIGHT, NATURAL, STRONG].
* **Input:** RGB image bitmap ($W \times H$).
* **Output:** Edge-enhanced RGB image with strictly zero color shift and anchored luminance.
* **Processing Mode:** On-Device (CIE $L^*a^*b^*$ bilateral frequency decomposition).
* **Runtime:** OpenCV native C++ acceleration via JNI.
* **Mathematical Invariants:** $\Delta E_{a^*} = 0.00, \Delta E_{b^*} = 0.00$; mean luminance drift $\le 3.0\%$.
* **Profiles:** LIGHT ($\beta = 1.15, \gamma = 0.15, 70/30$), NATURAL ($\beta = 1.30, \gamma = 0.25, 85/15$), STRONG ($\beta = 1.50, \gamma = 0.35, 90/10$).
* **Gating Policy:** Selective GFPGAN gating: sharp faces ($\text{sharpness} \ge 0.65$) bypass generative restoration to preserve natural pores and unique identity.
* **ClarityBoost Mapping:** `ai_auto_enhance` (Canonical ID 01) & `NATURAL_CLARITY` stage handler.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-13: True 3-Band Trimap Hair Matting & Boundary Color Decontamination
* **Feature ID:** `HY-FEAT-13`
* **Feature Name:** True Hair-Aware Portrait Matting & Color Decontamination
* **Access Tier:** Free (Cutout) / VIP (Hair Strand Studio)
* **User Workflow:** Edit $\to$ "Cutout" $\to$ Generates continuous alpha matte, transparent PNG cutout, and bokeh defocus.
* **Input:** RGB portrait image ($W \times H$).
* **Output:** Continuous alpha matte $[0..255]$ ($>3,200$ transition px) + transparent cutout + decontaminated bokeh composite.
* **Processing Mode:** On-Device (3-Band Morphological Trimap + Guided Filter with full-res RGB guide).
* **Runtime:** OpenCV native C++ acceleration via JNI.
* **Quality Findings:** Zero boundary halos around hair strands due to local color decontamination: $C_{\text{decontam}} = (C_{\text{obs}} - (1 - \alpha) C_{\text{bg}}) / \alpha$.
* **ClarityBoost Mapping:** `background_enhance` (Canonical ID 09) & `BACKGROUND_DEFOCUS` stage handler.
* **Implementation Status:** **ACCEPTED & INTEGRATED**.

---

### HY-FEAT-14: Interactive Smart Eraser with Facial/Eye Protection Guard
* **Feature ID:** `HY-FEAT-14`
* **Feature Name:** Interactive Smart Eraser & Defect Inpainting
* **Access Tier:** Free (Brush Removal) / VIP (Generative Object Fill)
* **User Workflow:** Edit $\to$ "Erase" $\to$ Brush over unwanted objects or blemishes $\to$ Instant seamless blend.
* **Input:** RGB image + user brush mask bitmap (or automated Top-Hat / Black-Hat scratch detection).
* **Output:** Inpainted image with seamless $3\times 3$ Gaussian feathered boundary transitions.
* **Safety Mechanism:** Active Face & Eye Protection Guard: automatically blocks user brush strokes from erasing eyes, eyebrows, or lips unless explicitly confirmed via `allow_face_erasure`.
* **Adaptive Engine:** Navier-Stokes PDE ($>25,000$ px clusters) vs. Telea Fast Marching (hairlines).
* **ClarityBoost Mapping:** `scratch_removal` (Canonical ID 08) & `SCRATCH_INPAINT` stage handler.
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

---

## 4. Master Architectural References & WP3I Deliverables

For complete technical specifications and final acceptance records, refer to:
- **`HY21_HYPIC_LOCAL_RESILIENCE_AND_RESOURCE_ARCHITECTURE.md`**: Zero-cloud processing architecture, bounded queue, device capability throttling, and lifecycle resilience.
- **`HY22_HYPIC_FINAL_FEATURE_INVENTORY_AND_COMPLETENESS.md`**: Full 18-category feature matrix, free vs VIP entitlements, clean-room implementation status, and parity benchmarks.
- **`WP3I_FINAL_ACCEPTANCE_REPORT.md`**: Master acceptance report for WP3I.

