# WP2B MODEL FLEET RATIONALISATION & RUNTIME DEPENDENCY AUDIT
**ClarityBoost AI Studio — Engineering Audit & Architectural Ledger**
**Lead Systems Auditor:** REA (Independent Lead Reverse Engineer & Auditor)
**Implementation Lead:** Antigravity (Sole Git Writer)
**Date:** November 23, 2026
**Branch:** `feature/wp4-feature-quality-upgrade`
**Scope:** Complete physical source tree model fleet inventory, runtime dependency tracing, APK packaging rules, and approved model retention decisions.

---

## 1. Executive Summary & Directive Alignment

In strict accordance with **Master Prompt 04 (WP3D)** and Chat 00 master engineering directives:
1. **Model Fleet Philosophy:** Retain only the minimum necessary, correctly licensed, verified on-device neural model packs. Keep classical native algorithms (OpenCV guided filter, bilateral filter, CLAHE, Wiener deconvolution) where mathematically optimal.
2. **Anti-Monolith Invariant:** Never bundle 400+ MB of neural weights inside the base APK. The base APK payload must remain under 150 MB (with an engineering target under 60 MB excluding dynamic model packs).
3. **Generative Fidelity Invariant:** Never claim classical filters replace generative portrait restoration models (GFPGAN). Never label Lanczos interpolation as neural super-resolution (Real-ESRGAN).
4. **Proprietary Competitor Boundary:** Zero Hypic proprietary `.model` files, ByteNN binaries, shaders, or Qualcomm DSP RPCs are bundled or executed. All capabilities are implemented cleanly using verified open standards.

---

## 2. Complete Model Fleet Physical Source Inventory

| Model Identifier | Physical File Path | Size (Bytes) | SHA-256 Digest | Format | External Data File | License | Status & Classification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`gfpgan_v1.4`** | `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx` | 1,019,490 | `9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB` | ONNX v8 (opset 11) | `gfpgan_v1.4_deterministic.onnx.data` (340,197,376 bytes, SHA-256 `B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D`) | Apache-2.0 | **CORE_REQUIRED** (Dynamic Model Pack) |
| **`realesrgan_x4`** | `app/src/main/assets/models/realesrgan_x4.onnx` | 2,111,143 | `1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C` | ONNX v8 (opset 17) | `realesrgan_x4.onnx.data` (66,737,664 bytes, SHA-256 `E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444`) | BSD-3-Clause | **CORE_REQUIRED** (Dynamic Model Pack) |
| **`nafnet_gopro`** | `app/src/main/assets/models/nafnet_gopro_width32.onnx` | 70,405,487 | `F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5` | ONNX v8 (opset 13) | None (Self-contained) | Megvii Research License | **OPTIONAL_PACK** (Dynamic Model Pack) |
| **`face_landmarker`** | Dynamic Storage / Cache | 3,761,166 | `C2932906CBE2877B70BE9F731DCB2BA1A6494F3C474D9578F128E6EB356BF809` | MediaPipe Vision Task | None (TFLite bundle) | Apache-2.0 | **OPTIONAL_PACK** (Dynamic Model Pack) |
| **`reference_gfp`** | `reference_python/gfpgan_v1.4_deterministic.onnx` | LFS Pointer (1,019,490) | `9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB` | Git LFS | `reference_python/gfpgan_v1.4_deterministic.onnx.data` (Git ignored) | Apache-2.0 | **DUPLICATE** (Development Reference) |
| **`reference_esrgan`**| `reference_python/realesrgan_x4.onnx` | LFS Pointer (2,111,143) | `1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C` | Git LFS | `reference_python/realesrgan_x4.onnx.data` (LFS Pointer) | BSD-3-Clause | **DUPLICATE** (Development Reference) |
| **`gfpgan_png`** | `app/src/main/assets/models/clarityboost_production_gfpgan.png` | 722,264 | `322C3DF87F774868D8A3C8F5A2AEE603650ED6EA...` | PNG Image | None | ClarityBoost Test Asset | **UNREFERENCED_CANDIDATE** (Exclude from packaging) |

---

## 3. Runtime Call Path & Dependency Matrix

### 3.1 `gfpgan_v1.4` (GFPGAN Face Restoration)
- **Feature Mapping:** `ai_face_restoration`, `old_photo_restoration`, `ai_beautify`, `ai_auto_enhance`.
- **Runtime Constructor:** `OrtFaceRestorer.kt` (calls `ModelPackManager.acquireLease("gfpgan_v1.4")` or `ModelAssetManager.prepareGfpgan()`).
- **Call Chain:**
  `LocalImageEnhancer.enhance()` ➔ `EnhancementStageExecutor.executePlan()` ➔ `StageBFaceRestoreHandler.execute()` ➔ `OrtFaceRestorer.restoreFacesDetailed()`.
- **Inference Dimensions:** Input: `[1, 3, 512, 512]`, Output: `[1, 3, 512, 512]`.
- **Execution Policy:** Strict single-model execution; session released immediately in `finally`.
- **Decision:** **RETAIN.** Essential for high-fidelity facial reconstruction without plastic flattening. Excluded from base APK; served via verified internal storage cache (`/data/data/com.clarityboost.app/files/models/`).

### 3.2 `realesrgan_x4` (Real-ESRGAN UHD Super-Resolution)
- **Feature Mapping:** `ai_uhd_upscaling`, `ai_auto_enhance`.
- **Runtime Constructor:** `OrtUpscaler.kt` / `AdaptiveUpscaler.kt`.
- **Call Chain:**
  `LocalImageEnhancer.enhance()` ➔ `EnhancementStageExecutor.executePlan()` ➔ `StageAUpscaleHandler.execute()` ➔ `AdaptiveUpscaler.upscaleAdaptive()` ➔ `OrtUpscaler.upscale()`.
- **Inference Dimensions:** Input: `[1, 3, 256, 256]`, Output: `[1, 3, 1024, 1024]` (256x256 padded tiles with 16px overlap).
- **Execution Policy:** Memory-aware tiling. If device heap < 384 MB, gracefully delegates to high-order bicubic/Lanczos-4 with edge-preserving guided unsharp masking.
- **Decision:** **RETAIN.** Real neural super-resolution; never fake Lanczos as AI. Delivered via dynamic model pack.

### 3.3 `nafnet_gopro` (NAFNet Deblurrer)
- **Feature Mapping:** `ai_deblur`.
- **Runtime Constructor:** `OrtDeblurrer.kt`.
- **Call Chain:**
  `EnhancementStageExecutor.executePlan()` ➔ `PreDeblurStageHandler.execute()` ➔ `OrtDeblurrer.deblur()`.
- **Inference Dimensions:** Input: `[1, 3, 256, 256]`, Output: `[1, 3, 256, 256]`.
- **Fallback Policy:** If model not ready, honesty policy strictly activates Wiener deconvolution and Richardson-Lucy iterative deblurring with diagnostic tagging.
- **Decision:** **RETAIN AS OPTIONAL PACK.**

### 3.4 `face_landmarker` (MediaPipe Face Landmarker)
- **Feature Mapping:** `ai_face_restoration`, `ai_beautify`, `EyeIrisRefinementStageHandler`, `TeethRefinementStageHandler`, `PortraitRelightStageHandler`.
- **Runtime Constructor:** `FaceMeshLandmarkProvider.kt`.
- **Output:** Authentic 478 3D landmarks (including 10-point iris boundaries).
- **Fallback Policy:** `MLKitFaceContourFallback` providing authentic face, eye, and lip contours with explicit `LandmarkCapability.MLKIT_AUTHENTIC_CONTOURS`. Zero synthetic filler points.
- **Decision:** **RETAIN AS OPTIONAL PACK.**

---

## 4. Packaging & Base APK Size Rationalisation

### 4.1 Root Cause of Monolithic APK Blocker
Previously, packaging included `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx.data` (340 MB) + `nafnet_gopro_width32.onnx` (70 MB) + `realesrgan_x4.onnx.data` (67 MB) + 4 native ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` totaling ~240 MB). This produced an **803 MB monolithic APK**, exhausting `system_server` heap on Android 16 (API 36).

### 4.2 Packaging Remediation Plan
1. **ABI Targeting:**
   - Debug (Emulator): `abiFilters.add("x86_64")` (reduces native libraries by ~75%).
   - Release: Filter to `arm64-v8a` for physical flagship devices.
2. **Model Dynamic Delivery:**
   - The large model data files (`*.onnx.data`, 70 MB `nafnet`) are managed via `ModelPackManager` dynamic installation and already persist in the verified device directory `/data/data/com.clarityboost.app/files/models/`.
   - In production packaging, large models are downloaded on first feature launch via `ModelPackManager.downloadAndInstall()`, keeping the base APK well below the **150 MB ceiling** (target base APK: ~45–55 MB).

---

## 5. Architectural Ledger & Audit Conclusions

1. **Zero Hallucination Policy:** Downstream stage handlers (`EyeIrisRefinementStageHandler`, `TeethRefinementStageHandler`, `PortraitRelightStageHandler`) now strictly inspect `face.capability`. When authentic dense iris points are unavailable, contour-only safe sclera normalization is executed with zero iris center claims.
2. **Deterministic Memory Safety:** Every OpenCV `Mat` allocated in pipeline stages is wrapped in a tracking registry and explicitly released in `finally`. Sessions are closed immediately after each stage pass.
3. **Repository Cleanliness:** Reference ONNX models in `reference_python/` are properly tracked as Git LFS pointers matching `.gitattributes`. Zero raw binaries are tracked in standard Git tree objects.
