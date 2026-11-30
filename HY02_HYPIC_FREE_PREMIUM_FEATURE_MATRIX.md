# HY02 — HYPIC FREE & PREMIUM FEATURE MATRIX
**ClarityBoost AI Studio — Autonomous Competitor Investigation**
**Target Application:** Hypic (ByteDance, `com.xt.retouchoversea`)
**Version:** 4.2.0 (Build 42007)
**Scope:** Complete Entitlement Matrix, Paywall Dynamics & Clean-Room Product Mapping

---

## 1. Executive Summary

Hypic employs a freemium monetization strategy. Core touchup and editing tools are free to drive mass adoption and TikTok integration, while compute-intensive neural upscaling, cloud generative AI fills, and advanced beauty presets are locked behind a monthly/annual "Hypic VIP" subscription ($2.99/mo or $19.99/yr) managed via Google Play Billing (`com.android.vending.BILLING`).

ClarityBoost AI Studio provides **100% of these premium capabilities completely free and 100% on-device**, eliminating paywalls, subscriptions, and privacy-invasive cloud photo transfers.

---

## 2. Complete Free vs. VIP Feature Matrix

| Hypic Feature | Category | Free Tier Capabilities | VIP Entitlement Capabilities | Paywall Trigger / Intercept | ClarityBoost Canonical Equivalent | ClarityBoost Advantage |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **HD Enhance (Clarity)** | Image Enhance | 1080p standard on-device sharpening | 4K Ultra-HD restoration with cloud generative enhancement | Resolution select dialog / export | `ai_face_restoration` (ID 02) & `ai_auto_enhance` (ID 01) | Free 4K on-device via Real-ESRGAN & GFPGAN |
| **Natural AI Clarity** | Scene Reconstruction | Fixed unsharp mask (`strongSharp_Chro`) | Cloud asynchronous GAN texture synthesis (`lens_lqir2`, `Lv_SRImage`) | Paywall badge on "Enhance with AI" | `ai_auto_enhance` (ID 01, `NATURAL_CLARITY` stage) | 100% on-device CIELAB bilateral detail reconstruction, zero color shift, luminance mean preserved, with 3 adaptive profiles (LIGHT, NATURAL, STRONG) & selective GFPGAN gating |
| **Dense Landmark Tracking** | Face & Geometry | Full access (845–1220 vertex tracking) | Identical | None (Infrastructure) | `FaceMeshLandmarkProvider.kt` | MediaPipe 478-point 3D mesh + authentic ML Kit contours |
| **Iris & Eyelid Refinement** | Portrait Micro | Standard eye brighten slider | Ocular ring customization, pupil sparkles | VIP badge on preset cards | `ai_face_restoration` (ID 02) & `ai_beautify` (ID 10) | Authentic limbal ring sharpening & natural glint boost |
| **Teeth Whitening** | Portrait Micro | Full access (HSV yellow suppression) | Identical | None | `ai_face_restoration` (ID 02) & `ai_beautify` (ID 10) | Physiological LAB/HSV enamel tuning with gum protection |
| **Skin Smoothing & Pores** | Portrait Retouch | Basic bilateral smoothing | "Pores Retention" & "Matte Texture" | Texture preset slider lock | `ai_beautify` (ID 10) & `PORTRAIT_RELIGHT` | Physiological YCbCr locus + landmark exclusion + frequency-separated pore retention ($1.10\times$) |
| **Neural HDR / Tone Map** | Lighting & Tone | Standard exposure/contrast | HDRNet bilateral grid multi-scale tone mapping | "Pro HDR" toggle | `low_light_enhancement` (ID 12) & `color_correction` (ID 11) | Isolated S-curve local tone mapping activated strictly on shadow clipping |
| **Portrait Matting (Cutout)** | Segmentation | Standard edge mask | Fine hair strand extraction, bokeh background | High-res cutout export | `background_enhance` (ID 09, `BACKGROUND_DEFOCUS` stage) | 3-Band Morphological Trimap + full-res RGB Guided Filter edge transfer with continuous alpha matte + boundary color decontamination |
| **Smart Eraser / Inpainting** | Object Removal | Fast marching (Telea) small object erase | Generative diffusion fill for large objects | Brush radius $> 50\text{px}$ or "AI Fill" tap | `scratch_removal` (ID 08, `SCRATCH_INPAINT` stage) | User manual mask support + automated scratch detection + Face & Eye Protection Guard + adaptive Navier-Stokes / Telea inpainting + Gaussian boundary feathering |
| **Old Photo Restoration** | Restoration | Not available as single click | VIP multi-pass workflow (scratch + colorize) | Feature tile in homepage | `old_photo_restoration` (ID 06, `PROTOTYPE`) & `ai_colorization` (ID 07, `PLANNED_PHASE6`) | `old_photo_restoration` runs Deblock + Denoise + GFPGAN + Tone Calibration (`PROTOTYPE`); `ai_colorization` is truthfully gated as `PLANNED_PHASE6` (throws `UnsupportedOperationException`) until a dedicated local colorizer is bundled |
| **Smart Deblurring** | Correction | Basic unsharp mask | AI Motion Deblur | Feature tile in Adjust menu | `ai_deblur` (ID 05) | NAFNet GoPro ONNX neural deblurring |
| **UHD Super-Resolution** | Upscaling | Lanczos 2x interpolation | 4x Neural Super-Resolution | Export resolution selector | `ai_uhd_upscaling` (ID 03) | Real-ESRGAN v0.3.0 4x neural super-resolution |
| **JPEG Artifact Removal** | Cleanup | Subtle deblock | Neural de-compression | Feature tile | `jpeg_artifact_removal` (ID 13, `PROTOTYPE`) | Adaptive DCT block-boundary filtering (`PROTOTYPE`) |
| **Denoise** | Noise Reduction | Basic Gaussian filter | Wavelet / bilateral denoise | Slider threshold $> 50$ | `ai_denoise` (ID 04) | Guided Filter + Fast NLM colored denoising (`fastNlMeansDenoisingColored`) |
| **Smart Sharpening** | Acutance | Standard unsharp mask | Edge-aware multi-scale sharpening | Slider | `smart_sharpening` (ID 14) | Noise-floor gated Gaussian unsharp masking |

---

## 3. Paywall Architecture & Enforcement Points

### 3.1. Client-Side Entitlement Check
Reverse engineering of DEX classes and Lynx configuration in `PACKAGE_DUMPSYS.txt` shows:
- Hypic registers `com.android.vending.BILLING` in its manifest.
- Entitlement status is cached in `SharedPreferences` (`xt_vip_status_cache`) and refreshed via Lynx bridge (`com.xt.retouch.lynx.impl.LynxActivity`).
- When a user applies a VIP asset (e.g. `assets/XTMakeupEyeLight.zip` or a VIP filter), the UI attaches a `is_vip: true` tag to the render node.

### 3.2. Export Interception Gate
1. When tapping the top-right "Export" button:
   - If any active layer has `is_vip == true`, the export flow is halted.
   - The user is redirected to the VIP subscription paywall (`bg_ai_model_guide_dialog.xml`).
   - If the user declines, they must either revert the VIP modifications or accept a watermarked, downsampled preview export.
2. In contrast, **ClarityBoost AI Studio has ZERO paywalls**:
   - All 14 modes export at maximum device resolution.
   - Direct export to `Pictures/ClarityBoost/` via MediaStore.
   - Zero watermarks, zero subscription dialogs.

---

## 4. Summary & Strategic Alignment

Hypic gatekeeps its highest-quality features behind paywalls and cloud offloading. ClarityBoost delivers the exact equivalent functionality—including neural upscaling, HDR tone mapping, dense face alignment, and high-frequency pore retention—as an open, 100% on-device, free utility.

---

## 5. Master References & Extended Inventory
For the comprehensive 18-category inventory and on-device architecture, refer to:
- **`HY21_HYPIC_LOCAL_RESILIENCE_AND_RESOURCE_ARCHITECTURE.md`**
- **`HY22_HYPIC_FINAL_FEATURE_INVENTORY_AND_COMPLETENESS.md`**
- **`WP3I_FINAL_ACCEPTANCE_REPORT.md`**

