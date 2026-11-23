# CLARITYBOOST AI STUDIO — WORK PACKAGE 03D
## CLARITYBOOST 14-MODE CANONICAL FEATURE MAPPING & IMPLEMENTATION SPECIFICATION

**Document Identifier:** `CB-WP03D-FEATURE-SPEC-20261123`  
**Security & Clearance:** Internal Engineering / Architecture Blueprint  
**Authoring Workstream:** Chat 01 — Dedicated Competitor Reverse Engineering (REA Lead + Antigravity Integration)  
**Target Repository:** `sudhindra62/REA_ClarityBoost-`  
**Active Working Branch:** `feature/wp4-feature-quality-upgrade`  
**Execution Timestamp:** November 23, 2026  
**Charter Baseline:** `CLARITYBOOST_ON_DEVICE_FIRST_ARCHITECTURE_CHARTER_v1.0.md` & `CLARITYBOOST_MASTER_PROJECT_CHARTER_v1.2.md`  

---

## 1. MANDATORY ARCHITECTURAL FOUNDATION

Per Project Charter v1.2 and the On-Device-First Architecture Charter v1.0, ClarityBoost enforces a strict 100% on-device image processing topology:
- **Zero Cloud Inference:** No external API requests, no image uploads to Amazon S3, ByteDance, Alibaba Cloud, or Firebase Storage.
- **Direct Gallery Saving:** All completed outputs are written directly to the Android MediaStore (`Pictures/ClarityBoost`).
- **Zero Identity Drift:** Qualitative reference targets (`REF_01`–`REF_06`) provide standards for sharpness, pores, and contrast, but the subject's original facial geometry, gaze, expression, and skin tone from `TEST_01` and `TEST_02` must remain strictly preserved.
- **Canonical Feature Preservation:** The exact 14 Charter feature identifiers must remain immutable across UI, navigation, and inference engines.

---

## 2. UNIFIED PRODUCTION PIPELINE ARCHITECTURE

Rather than building fourteen disconnected pipelines, ClarityBoost executes through a unified, memory-bounded on-device engine pipeline:

```mermaid
flowchart TD
    A["Photo Picker (Content URI)"] --> B["Decode & EXIF Normalization"]
    B --> C["Local Image & Scene Analysis"]
    C --> D["Device Capability & Thermal Check"]
    D --> E["Feature-Specific Plan Generation"]
    E --> F["Native / Local Neural Dispatch"]
    F --> G["Bounded Tiled Execution (RAM < 512MB)"]
    G --> H["Visual Quality & Identity Verification"]
    H --> I["Hardware Encode (JPEG/PNG)"]
    I --> J["Direct MediaStore Gallery Export"]
    J --> K["Temporary Bitmap & Native Mat Cleanup"]
```

### Detailed Pipeline Stages:
1. **Photo Picker:** System Photo Picker provides read-only scoped `content://` URI.
2. **Decode & EXIF Normalization:** Ingests bitmap with EXIF rotation compensation; preserves original color profile.
3. **Local Image Analysis:** OpenCV native analysis calculates laplacian variance (blur), noise sigma, dynamic range histogram, and MediaPipe dense facial landmarks (478 points).
4. **Device Capability Analysis:** Inspects available RAM, CPU core count, and thermal headroom to select tile sizes ($256 \times 256$ or $512 \times 512$) and execution threading.
5. **Feature Plan Generation:** Resolves the exact sequential operations required for the requested mode.
6. **Engine Dispatch:** Routes execution to OpenCV Native C++ filters, MediaPipe ML pipelines, or ONNX Runtime neural models (`LocalImageEnhancer.kt`, `GlobalInferenceQueue.kt`).
7. **Quality Validation:** Computes PSNR/SSIM against original to ensure no identity corruption or structural collapse.
8. **MediaStore Export:** Streams processed bytes directly into `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` under `Pictures/ClarityBoost` via `MediaStoreSaver.kt`.
9. **Cleanup:** Explicitly invokes `bitmap.recycle()` and frees native OpenCV `Mat` pointers in `finally` blocks to guarantee zero memory leaks.

---

## 3. MASTER 14-FEATURE MAPPING & IMPLEMENTATION SPECIFICATION

Every competitor capability discovered in Hypic, Remini, VMake, and CapCut Windows is mapped directly to ClarityBoost's 14 canonical Charter modes:

```text
========================================================================================================================
FEATURE ID & NAME      COMPETITOR PARITY SOURCE  CURRENT REPO STATUS         ORIGINAL ON-DEVICE SOLUTION
========================================================================================================================
01. ai_auto_enhance    Hypic (HDRNet Tonepic)    IMPLEMENTED_BUT_INSUFFICIENT Adaptive Bilateral Contrast + Color Saturation
02. ai_face_restore    VMake (Eye/Mouth Manis)   REQUIRES_UPGRADE             MediaPipe 478 Dense Landmarks + GFPGAN v1.4
03. ai_uhd_upscale     CapCut (OpenVINO SR)      IMPLEMENTED_BUT_INSUFFICIENT Real-ESRGAN x4 with Rolling-Band Tiling
04. ai_denoise         CapCut (UNet Denoise)     ALREADY_IMPLEMENTED_VERIFIED Fast Non-Local Means (NLM) + Wavelet Threshold
05. ai_deblur          Remini (Cloud GAN)        IMPLEMENTED_BUT_INSUFFICIENT NAFNet Patch Deblur + Wiener Deconvolution
06. old_photo_restore  Remini (Old Photo)        IMPLEMENTED_NOT_VERIFIED     Combined Inpaint + Histogram Stretch + Denoise
07. ai_colorization    Remini (Cloud Colorize)   MODEL_REQUIRED               DeOldify / ECCV16 Colorization ONNX Model
08. scratch_removal    Hypic (VIP Smart Eraser)  IMPLEMENTED_NOT_VERIFIED     Fast Marching Method (Telea) Inpainting
09. background_enhance VMake (3D Matting)        IMPLEMENTED_NOT_VERIFIED     MediaPipe Selfie Segmentation + Bokeh Shader
10. ai_beautify        CapCut (Skinunified)      ALREADY_IMPLEMENTED_VERIFIED Guided Filter Skin Smoothing + Pore Preservation
11. color_correction   Hypic (Color Card LUT)    ALREADY_IMPLEMENTED_VERIFIED LAB-Space Histogram Equalization + Auto-WB
12. low_light_enhance  Hypic (HDRNet Tone)       ALREADY_IMPLEMENTED_VERIFIED CLAHE (TileGrid 8x8) + Retinex Multi-Scale
13. jpeg_artifact_rem  CapCut (Artifact Filter)  ALREADY_IMPLEMENTED_VERIFIED DCT Block Boundary Smoothing + Deblocking
14. smart_sharpening   Hypic (Edge Sharp)        ALREADY_IMPLEMENTED_VERIFIED Unsharp Masking with Threshold Luminance Guard
========================================================================================================================
```

---

## 4. DETAILED SPECIFICATION BY CANONICAL FEATURE

### Feature 01: `ai_auto_enhance`
- **Competitor Parity:** Hypic's `tt_hdrnet_tonepic_v3.0.model` (ByteNN bilateral grid slicing).
- **Current Repo Implementation:** `OpenCVImageEnhancer.kt` applying basic equalizeHist.
- **Truthful Status:** `IMPLEMENTED_BUT_INSUFFICIENT`
- **Recommended Original Solution:** Implement an adaptive dual-stage enhancer:
  1. Downsample image to $256 \times 256$ to estimate global illumination and chrominance histograms.
  2. Apply Multi-Scale Retinex with Color Restoration (MSRCR) combined with adaptive S-curve tone mapping.
- **Resource Budget:** $< 60$ MB RAM, $< 800$ ms latency on Snapdragon 7-series / Dimensity 8000.
- **Acceptance Test:** Validated on low-contrast underexposed images with dynamic range expansion $\ge 2.5\times$ without highlight clipping.

### Feature 02: `ai_face_restoration`
- **Competitor Parity:** VMake's `mtface_refine_eyes.bin` & `mtface_refine_mouth.bin` + Remini's facial prior.
- **Current Repo Implementation:** `FaceRestorePipeline.kt` with basic crop alignment.
- **Truthful Status:** `REQUIRES_UPGRADE`
- **Recommended Original Solution:** 
  1. Extract 478 dense 3D landmarks via MediaPipe FaceMesh to construct anatomically precise polygonal masks:
     - Left Iris (indices: 468–472), Right Iris (indices: 473–477).
     - Inner Oral Cavity & Teeth (indices: 13, 14, 82, 87, 312, 317).
     - Facial Boundary Oval (indices: 10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136, 172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109).
  2. For high-fidelity face reconstruction, dispatch localized $512 \times 512$ affine warp crop to GFPGAN v1.4 ONNX model, running on NNAPI/GPU.
  3. Apply localized bilateral sharpening to limbal ring and teeth enamel with gum tissue protection.
- **Identity Preservation Control:** Strict affine warp matrix inversion and soft Laplacian pyramid feathering around outer jawline to ensure original facial geometry is 100% preserved.
- **Resource Budget:** $< 350$ MB peak RAM (single face crop), $< 4.5$ s inference.

### Feature 03: `ai_uhd_upscaling`
- **Competitor Parity:** CapCut Windows OpenVINO super-resolution & VMake 4K upscale.
- **Current Repo Implementation:** `SuperResolutionHelper.kt` with basic bicubic/EDSR.
- **Truthful Status:** `IMPLEMENTED_BUT_INSUFFICIENT`
- **Recommended Original Solution:**
  1. Real-ESRGAN x4 Compact model in ONNX format.
  2. Mandatory $256 \times 256$ rolling-band tiling with 32-pixel overlap margin and linear cross-fade blending to prevent tile boundary seams.
- **Resource Budget:** Max RAM bounded to $\le 450$ MB regardless of input size; $12$ s – $28$ s total for 4K export.

### Feature 04: `ai_denoise`
- **Competitor Parity:** CapCut Windows audio/visual denoise engine.
- **Current Repo Implementation:** OpenCV `fastNlMeansDenoisingColored`.
- **Truthful Status:** `ALREADY_IMPLEMENTED_VERIFIED`
- **Enhancement:** Add adaptive noise estimation based on Laplacian variance in high-frequency regions to dynamically tune `h` (filter strength between 3 and 10) to prevent texture smearing.

### Feature 05: `ai_deblur`
- **Competitor Parity:** Remini motion deblur.
- **Current Repo Implementation:** `NAFNetDeblurHelper.kt`.
- **Truthful Status:** `IMPLEMENTED_BUT_INSUFFICIENT`
- **Recommended Original Solution:** Deploy lightweight NAFNet (Nonlinear Activation Free Network) GoPro model running on $256 \times 256$ overlapping patches for severe motion blur, with native Wiener deconvolution fallback for mild optical defocus blur.

### Feature 06: `old_photo_restoration`
- **Competitor Parity:** Remini vintage photo restoration.
- **Current Repo Implementation:** Multi-pass sequential filter.
- **Truthful Status:** `IMPLEMENTED_NOT_VERIFIED`
- **Recommended Original Solution:** Integrated multi-pass pipeline:
  1. Automatic scratch and tear detection via morphological top-hat filtering.
  2. Fast Marching inpainting over scratch masks.
  3. Desaturate yellowed paper tone via LAB-space B-channel normalization.
  4. Global contrast stretching and localized face restoration.

### Feature 07: `ai_colorization`
- **Competitor Parity:** Remini cloud colorization.
- **Current Repo Implementation:** Stub/placeholder color mapping.
- **Truthful Status:** `MODEL_REQUIRED`
- **Recommended Original Solution:** Integrate DeOldify-Light or ECCV16 Colorization ONNX model ($256 \times 256$ input). Predicts $A$ and $B$ color channels from grayscale luminance $L$, then combines with original full-resolution $L$ channel for sharp, high-res colorization.
- **Resource Budget:** Model size $\le 32$ MB, peak RAM $< 220$ MB.

### Feature 08: `scratch_removal`
- **Competitor Parity:** Hypic VIP Smart Eraser.
- **Current Repo Implementation:** OpenCV `inpaint` with manual mask.
- **Truthful Status:** `IMPLEMENTED_NOT_VERIFIED`
- **Recommended Original Solution:** Automated scratch detector generating binary scratch masks via multi-scale morphological Black-Hat filtering followed by Telea Fast Marching Method inpainting with a 3-pixel radius.

### Feature 09: `background_enhance`
- **Competitor Parity:** VMake AI Background & Hypic Portrait Matting.
- **Current Repo Implementation:** Simple thresholding mask.
- **Truthful Status:** `IMPLEMENTED_NOT_VERIFIED`
- **Recommended Original Solution:** MediaPipe Selfie Segmentation (landscape model, $< 1$ MB) to extract 32-bit floating-point alpha matte. Apply depth-of-field synthetic bokeh (Gaussian blur radius proportional to distance from focal plane) while keeping the foreground subject tack sharp.

### Feature 10: `ai_beautify`
- **Competitor Parity:** CapCut Windows `skinunified` & Hypic `tt_skin_unified`.
- **Current Repo Implementation:** `OpenCVImageEnhancer.kt` bilateral filter.
- **Truthful Status:** `ALREADY_IMPLEMENTED_VERIFIED`
- **Refinement:** Ensure high-frequency skin pore detail is extracted via high-pass filtering and blended back with 35% opacity over the smoothed bilateral base to strictly avoid plastic "porcelain doll" skin.

### Feature 11: `color_correction`
- **Competitor Parity:** Hypic color card LUT and CapCut color grading.
- **Current Repo Implementation:** OpenCV LAB-space A/B balancing.
- **Truthful Status:** `ALREADY_IMPLEMENTED_VERIFIED`
- **Operation:** Converts RGB to CIELAB, computes mean $A$ and $B$ color offsets to eliminate environmental color casts (e.g. fluorescent green or tungsten yellow), and rescales $L$ channel dynamically.

### Feature 12: `low_light_enhancement`
- **Competitor Parity:** Hypic HDR tone curve model.
- **Current Repo Implementation:** CLAHE (Contrast Limited Adaptive Histogram Equalization).
- **Truthful Status:** `ALREADY_IMPLEMENTED_VERIFIED`
- **Operation:** CLAHE applied on Luminance channel with $8 \times 8$ grid tiles and clip limit $2.5$, followed by bilateral chroma denoising to prevent low-light color noise amplification.

### Feature 13: `jpeg_artifact_removal`
- **Competitor Parity:** CapCut artifact cleanup.
- **Current Repo Implementation:** OpenCV deblocking filter.
- **Truthful Status:** `ALREADY_IMPLEMENTED_VERIFIED`
- **Operation:** Selective $8 \times 8$ block boundary smoothing combined with adaptive median filtering across high-compression DCT block edges.

### Feature 14: `smart_sharpening`
- **Competitor Parity:** Hypic unsharp mask and edge detection.
- **Current Repo Implementation:** OpenCV Unsharp Masking with edge threshold.
- **Truthful Status:** `ALREADY_IMPLEMENTED_VERIFIED`
- **Operation:** Laplacian edge detection with threshold guard: edges with gradient amplitude $< 12$ are ignored to prevent noise amplification; true object contours and eyelashes are crisply emphasized with zero halo ringing.

---

## 5. SEPARATE PROPOSED PRODUCT ENHANCEMENTS (BEYOND 14 MODES)

Discovered in competitor research but requiring explicit owner approval before scope expansion:
1. **AI Portrait Relighting (from Hypic):** Synthetic directional key/fill lighting using surface normals estimated from 3D FaceMesh.
2. **AI Document Scan De-warping (from VMake):** Perspective and curved page flattening for old document photography.
3. **Multi-Subject Face Clustering (from Remini):** Auto-detecting and indexing multiple distinct faces in group photos for individualized enhancement.

*Recommendation:* Do NOT add these to the core 14 modes at this stage. Keep ClarityBoost focused on executing the 14 Charter modes with perfection.
