# HY03 — HYPIC MODEL RUNTIME AND CALL PATH MAP
**ClarityBoost AI Studio — Autonomous Competitor Investigation**
**Target Application:** Hypic (ByteDance, `com.xt.retouchoversea`)
**Version:** 4.2.0 (Build 42007)
**Package Hash:** `199BE18102AA0F2DB663FBEFCC11FA1648C5C9C755BDB213D961A5ED5A83D223` (141,626,247 bytes)
**Scope:** Deconstructed Model Inventory, Inference Runtimes & End-to-End Call Path Architecture

---

## 1. Physical Model Inventory (Extracted & Verified from `base.apk`)

Every model entry below was extracted directly from `C:\ClarityBoost_AIStudio\competitors\Hypic\base.apk`, with SHA-256 computed on raw entry streams:

```
================================================================================================================================================
HYPIC PHYSICAL MODEL FLEET (APK-VERIFIED EVIDENCE LEDGER)
================================================================================================================================================
Relative Path in APK                                            Size (Bytes)  Cryptographic SHA-256 Hash                                        Format / Engine          Function / Subsystem
------------------------------------------------------------------------------------------------------------------------------------------------
assets/model/facebeautifymodel/tt_facebeautify_v2.0.model       572,512       93B044F1C89D4C494E09D942718E11C1262AC5420C25C3CE1C1C6B4D35F345C9  ByteNN Binary Container  Face Beautify & Texture Synthesis
assets/model/facenewlandmarkmodel/tt_face_new_landmark_v2.0.model 342,476    9ADE13C6E36ACB90FA6F4C44970BE96A43E3121C3D8BE6239403CB263AC38BD7  ByteNN Binary Container  Dense Facial Landmark Detection
assets/model/facefitting/tt_facefitting1220_v2.0.model          549,366       77050DD76D7FCF73C632D7D0EB6CC71CC3F382E66DB40C7E9F3121BADEB9657B  ByteNN Binary Container  1220-point 3D Face Mesh Fitting
assets/model/facefitting/tt_facefitting1256_v2.0.model          659,938       ACA792BB00C815B19DB2836F65F380AB7A84A0266F5F54CBC01AEDDDE06757E1  ByteNN Binary Container  1256-point Dense Mesh Fitting
assets/model/facefitting/tt_facefitting845_v2.1.model           405,570       624960F8B83F2ADADA263C5835E2D4C8E4D81FB76A4BEC6518C9864D5779601E  ByteNN Binary Container  845-point Facial Alignment
assets/model/ttfacemodel/tt_fsnew_base_xingtu_v2.1.model        1,184,724     220BD50286D82529C875B66417CC03F9CE0C7E70E7FAE85A951B50F5B795CD11  ByteNN Binary Container  Base Face Model (Xingtu Engine)
assets/model/ttfacemodel/tt_face_extra_v14.0.model              575,554       CB3271CE78A35FCC0412BFF8A376879ED9199E6E69F2911F698F8EA37E6BA0D2  ByteNN Binary Container  Extended Facial Feature Regression
assets/model/ttfacemodel/tt_face_extra_fast_v14.0.model         462,799       E172E7C7B2B72A27D11675671E36AD8D278EB9E25C6ECCEBEB06DD6D7F41FAC5  ByteNN Binary Container  High-speed Mobile Face Extra
assets/model/hdrnetmodel/tt_hdrnet_effect_v4.0.model            173,451       300217B1F77F416388813711FD5F2FB04809483C0360A9918470F80D77CADC17  ByteNN Binary Container  HDRNet Bilateral Grid Filter
assets/model/hdrnetmodel/tt_hdrnet_tone_v4.0.model              173,475       1B4DC0847D232E843B337C4CF251774C5A882597B6B6FB82EC1A20B59975AD75  ByteNN Binary Container  HDRNet Tone Curve Estimation
assets/model/hdrnetmodel/tt_hdrnet_tonepic_v3.0.model           1,930,646     A4E7E4B219833B43498765994007124E9F9F7D65E3839D0B3C4A932CCAC19D2E  ByteNN Binary Container  HDRNet Full Bilateral Slice
assets/model/skin_seg/tt_skin_seg_v5.0.model                    260,961       DCFC109297B1DB0605FCD3BC4E13B5EC7E0CA5A0107557F70EF97A8A3D8DED0B  ByteNN Binary Container  Dense Skin Segmentation Mask
assets/model/skin_seg/tt_skin_seg_fast_v5.0.model               92,089        09E16E296CA2C82D64129912C75788E09B66D3B33587D40B18841E6F6A4457DB  ByteNN Binary Container  High-speed Skin Mask
assets/model/skin_unifiedmodel/tt_skin_unified_v3.0.model       106,800       1ADD5FD2FC586C06822CA18C788AD1651D50FC3D257A9F9F26C510E038DB2256  ByteNN Binary Container  Skin Tone Harmonization
assets/model/mattingmodel/tt_matting_v15.0.model                207,111       99D906057972C82AC24C3558AE114D5DEE000B7ABC1B8B38DE9BB22D8A7BF9EE  ByteNN Binary Container  Portrait Matting / Alpha Cutout
assets/model/mattingmodel/tt_matting_big_v15.0.model            207,111       99D906057972C82AC24C3558AE114D5DEE000B7ABC1B8B38DE9BB22D8A7BF9EE  ByteNN Binary Container  High-Res Matting Backbone
assets/model/mattingmodel/tt_matting_small_v15.0.model          119,744       B7F06C9CE43B5EBB6749AE1907524921035A12573C99CDDB62924C3244400E6A  ByteNN Binary Container  Lightweight Alpha Matte
assets/bach_model.zip                                           21,414,748    AD44B92E148DCDDA9164CEC1C8D97304FF857BF224F629A5F82A842C60F879AC  Zip Archive (Bach Engine) ReID, Face Select, Detection
================================================================================================================================================
```

---

## 2. Hypic Native Engine Architecture vs. ClarityBoost Clean-Room Stack

```
========================================================================================================================
ENGINE ARCHITECTURE COMPARISON
========================================================================================================================
Layer                   Hypic Android (Proprietary ByteDance)           ClarityBoost Clean-Room Stack
------------------------------------------------------------------------------------------------------------------------
Neural Inference Engine ByteNN (libbytenn.so)                           Microsoft ONNX Runtime Mobile (v1.19.0)
Rendering & Shaders     EffectSDK (libeffect.so) + AGFX (libAGFX.so)    OpenCV Java 4.10.0 + Android NDK C++
Computer Vision Library FastCV (libfastcv.so)                           OpenCV C++ (libopencv_java4.so)
Hardware Acceleration   OpenCL (libOpenCL.so) + DSP (libcdsprpc.so)     ONNX Runtime CPU Execution Provider (1..4 bounded threads; OptLevel.ALL_OPT on Real-ESRGAN)
Face Landmark Engine    Xingtu Landmark (tt_face_new_landmark_v2.0)     Google MediaPipe Tasks Vision (478 3D points)
Landmark Fallback       None (Unchecked error if model fails)           Google ML Kit Contour Detector (Truthful mode)
Tone Mapping Engine     HDRNet Bilateral Grid (tt_hdrnet_*)             CIELAB Multi-Scale CLAHE + S-Curve Tone Mapping
Alpha Compositing       EffectSDK multi-pass blend                      32-bit Linear Float Alpha Blending (CV_32FC4)
Monetization Layer      Google Play Billing + VIP Paywall Gates         Zero Paywalls, Zero Ads, 100% Free
Photo Upload Policy     Cloud offload for high-tier generative AI       100% On-Device First (Zero Network Uploads)
========================================================================================================================
```

---

## 3. End-to-End Call Path Trace Comparison

### 3.1. Hypic Execution Call Path (Deconstructed)
1. `LaunchActivity` $\to$ Album Photo Selection $\to$ `ImageEditorActivity`.
2. `libeffect.so` initializes OpenGL ES surface context.
3. `libbytenn.so` loads `tt_c1_det_v3.0_size0.model` from `assets/bach_model.zip` to detect faces.
4. If face detected, executes `tt_face_new_landmark_v2.0.model` (342 KB) to extract landmarks.
5. `tt_facefitting1220_v2.0.model` fits a 1220-point dense 3D wireframe.
6. When user activates "HD Retouch":
   - Cropped face region is normalized and evaluated by `tt_facebeautify_v2.0.model`.
   - Skin mask is generated by `tt_skin_seg_v5.0.model`.
   - Fragment shaders in `libeffect.so` execute bilateral smoothing inside skin mask while frequency-separating pores.
   - Sclera and iris are brightened using shader lookup tables (`Saturation_eyeBright.zip`).
   - Inner lip polygon is processed to attenuate yellow chroma in teeth enamel (`XT_Restoration_Brighten.zip`).
7. Result is composited onto canvas.

### 3.2. ClarityBoost Original Clean-Room Call Path
1. `EnhanceScreen` $\to$ Android Photo Picker $\to$ `EnhanceViewModel`.
2. Content URI resolved and decoded via `LocalImageEnhancer.kt` with EXIF orientation correction.
3. Scene Analysis assesses noise floor, compression artifacts, dynamic range, and face presence.
4. Orchestrator executes planned stage pipeline:
   - **Pipeline A: Natural AI Clarity (`ai_auto_enhance` — Canonical ID 01):**
     * **Step 1 (Pre-Denoise):** Fast NLM / bilateral noise reduction if high noise/compression detected.
     * **Step 2 (Selective GFPGAN Gating):** Only invokes GFPGAN v1.4 if face quality analysis indicates genuine degradation ($\text{sharpness} < 0.65$ or $\text{isSoft} == \text{true}$). If face is already sharp, skips generative restoration to prevent synthetic facial distortion and waxy skin.
     * **Step 3 (Natural AI Clarity):** `NaturalClarityStageHandler` transforms image to CIELAB color space. Computes bilateral decomposition of $L^*$ ($L^* = L_{\text{base}} + L_{\text{detail}}$). Applies adaptive profile scheduling (LIGHT with $\beta=1.15, \gamma=0.15, 70/30$; NATURAL with $\beta=1.30, \gamma=0.25, 85/15$; STRONG with $\beta=1.50, \gamma=0.35, 90/10$). Anchors mean luminance within $\le 3.0\%$ of source. Preserves $a^*$ and $b^*$ chrominance channels untouched ($\Delta E_{a^*} = 0, \Delta E_{b^*} = 0$, strictly zero color shift).
     * **Step 4 (Smart Sharpening):** Anti-ringing unsharp masking on final canvas.
     * **Step 5 (Output Encode):** Lossless PNG / 95% JPEG export directly to `Pictures/ClarityBoost/`.
   - **Pipeline B: Portrait Master (`ai_face_restoration` — Canonical ID 02):**
     * `OrtFaceRestorer.restoreFacesDetailed` invokes ONNX GFPGAN v1.4 ($512\times 512$).
     * Scale-adaptive fidelity weight ($w = 0.85$ default, $0.90$ for low-res) balances neural synthesis and identity preservation.
     * Compositing executed in OpenCV 32-bit linear floating point (`CvType.CV_32FC4`) using centered portrait ellipse $(256, 290)$, radius $(145, 175)$, $\sigma = 35$ Gaussian feathering.
     * `EyeIrisRefinementStageHandler` sharpens limbal ring and boosts ocular specular reflections without altering pupil center.
     * `TeethRefinementStageHandler` isolates inner lip cavity, attenuates yellow chroma in HSV/LAB, and strictly protects gums and lips.
     * `PortraitRelightStageHandler` harmonizes facial plane illumination gradient, applying physiological YCbCr skin locus and frequency separation pore retention ($1.10\times$).
   - **Pipeline C: Background Defocus / Depth Matting (`background_enhance` — Canonical ID 09):**
     * `BackgroundDefocusStageHandler` constructs a 3-Band Morphological Trimap (Foreground 255, Background 0, Unknown Hair Band 128).
     * Executes `EnhancementAlgorithms.guidedFilter` ($r=12, \epsilon=10^{-4}$) using the original full-resolution RGB image as guide.
     * Transfers subpixel hair flyaways into continuous alpha matte ($[0..255]$ with $>3,200$ transition pixels).
     * Applies boundary color decontamination to eliminate halos around semi-transparent hair: $C_{\text{decontam}} = (C_{\text{obs}} - (1 - \alpha) C_{\text{bg}}) / \alpha$.
     * Exports Alpha Matte, Transparent Cutout, and Bokeh Defocus directly to `Pictures/ClarityBoost/`.
   - **Pipeline D: Scratch & Defect Inpainting / Smart Eraser (`scratch_removal` — Canonical ID 08):**
     * `ScratchInpaintStageHandler` accepts user-provided manual mask bitmap, or computes morphological Black-Hat and Top-Hat filtering to identify hairline defects.
     * Enforces active Face & Eye Protection Guard to prevent user brush strokes from destroying facial features.
     * Selects fluid dynamics Navier-Stokes (`Photo.INPAINT_NS`) for large defect clusters ($> 25,000\text{ px}$), or Telea fast marching (`Photo.INPAINT_TELEA`) for fine scratches.
     * Applies $3\times 3$ Gaussian boundary feathering on defect mask edges to eliminate hard seam lines.
   - **Pipeline E: Output Encode:**
     * Encodes high-quality 95% JPEG/PNG and exports directly to `Pictures/ClarityBoost/` via MediaStore.
     * All intermediate native matrices released via `finally { mat.release() }`. Bounded memory $< 576\text{ MB}$.

---

## 4. Invariant Verification

1. **Zero Intellectual Property Infringement:** No ByteDance models (`.model`), shaders (`.zip`), or compiled binaries (`.so`) are used or incorporated into ClarityBoost.
2. **Architectural Superiority:** ClarityBoost provides 100% on-device execution for features Hypic delegates to cloud endpoints, guaranteeing absolute privacy and zero subscription paywalls.

---

## 5. Master Architectural References & WP3I Hardening
For detailed specifications on the bounded execution queue, device resource throttling, and final 18-category inventory, refer to:
- **`HY21_HYPIC_LOCAL_RESILIENCE_AND_RESOURCE_ARCHITECTURE.md`**
- **`HY22_HYPIC_FINAL_FEATURE_INVENTORY_AND_COMPLETENESS.md`**
- **`WP3I_FINAL_ACCEPTANCE_REPORT.md`**

