# CLARITYBOOST AI STUDIO — PHASE 6 MODEL ACQUISITION & IMPLEMENTATION PLAN
## NEURAL COLORIZATION, SCRATCH INPAINTING, TRUE MOTION DEBLURRING & SEMANTIC SEGMENTATION

**Document Authority:** `C:\ClarityBoost_AIStudio_backups\CLARITYBOOST_MASTER_PROJECT_CHARTER.md`  
**Workspace:** `C:\ClarityBoost_AIStudio`  
**Milestone:** Master Phase 6 Architectural Blueprint  
**Date:** November 14, 2026  
**Status:** DRAFT SPECIFICATION — PRE-IMPLEMENTATION READINESS  

---

## 1. Executive Summary & Objective

In Master Phase 5 (Sprint 5.1 through 5.5R), ClarityBoost established the core foundational neural pipelines:
1. **GFPGAN v1.4** (Deterministic 512x512 facial restoration with 5-point landmark affine normalization and OpenCV Poisson/elliptical blending).
2. **Real-ESRGAN x4plus** (64-channel RRDB neural super-resolution with deterministic 192x192 tiling, 32px boundary overlap, and Hann window blending).

The objective of **Master Phase 6** is to eliminate the remaining pre-credit feature guards and transition ClarityBoost from 2 core models to a comprehensive 6-model neural suite powering all 14 user-visible enhancement modes:
- **`ai_colorization`** (DDColor / DeOldify)
- **`scratch_removal`** (LaMa — Large Mask Inpainting)
- **`true_deblur`** (NAFNet / Restormer)
- **`portrait_segmentation`** (BiSeNetV2 / MobileNetV4 Semantic Segmentation)

This plan details model selection, ONNX conversion pipelines, tensor specifications, Android memory budgets, execution architectures, and acceptance gates.

---

## 2. Model Evaluation & Selection Matrix

| Capability | Candidate Architecture | Parameter Count / Model Size | Pros | Cons | Recommendation |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Colorization** | **DDColor (ICCV 2023)**<br>`damo/cv_ddcolor_image-colorization` | ~40M params<br>~150 MB (FP32) / 75 MB (FP16) | Dual-decoder architecture; vivid natural color semantics without muddy sepia bleed; state-of-the-art FID on historical photography. | Requires luminance-chrominance ($L \to ab$) color space conversions. | **SELECTED (DDColor-tiny / standard)** |
| Colorization (Alt) | **DeOldify (NoGAN)** | ~65M params<br>~210 MB (FP32) | Established community baseline; smooth gradients. | Prone to blue/purple fringing on edges and inconsistent skin tone saturation. | Backup fallback |
| **Inpainting** | **LaMa (WACV 2022)**<br>Fast Fourier Convolutions | ~51M params<br>~196 MB (FP32) / 98 MB (FP16) | Large receptive field via spectral transforms; excels at thin repetitive scratches and large missing blotches; zero iterative diffusion steps (instant 1-pass inference). | Requires binary damage mask tensor input ($1 \times 1 \times H \times W$). | **SELECTED (LaMa)** |
| Inpainting (Alt) | **MAT (Mask-Aware Transformer)** | ~110M params<br>~420 MB | Superior texture synthesis on complex scenes. | Massive memory footprint exceeding mobile 512MB threshold. | Rejected for mobile |
| **Deblurring** | **NAFNet (ECCV 2022)**<br>Nonlinear Activation Free Net | ~17M params (NAFNet-width32)<br>~68 MB (FP32) | Inter-block skip connections without activation functions; extremely fast inference; handles heavy camera shake and defocus. | Best results require patch tiling for images $>1024\times1024$. | **SELECTED (NAFNet-GoPro/REDS)** |
| Deblurring (Alt) | **Restormer (CVPR 2022)** | ~26M params<br>~105 MB | Highest benchmark PSNR. | Quadratic attention scaling causes OOM on high resolutions. | Secondary benchmark |
| **Segmentation** | **BiSeNetV2 / MobileNetV4** | ~3.5M params<br>~14 MB (FP32) | Bilateral segmentation (detail branch + semantic branch); $>60$ FPS on mobile; sharp hair boundaries. | Trained primarily on portrait subsets. | **SELECTED (BiSeNetV2-Portrait)** |

---

## 3. Neural Architecture & ONNX Pipeline Specifications

### 3.1 Feature: `ai_colorization` — DDColor
- **Upstream Repository:** `https://github.com/piddnad/DDColor` (Alibaba Research)
- **Architecture:** Dual-Decoder Colorization network featuring visual query embeddings interacting with cross-scale feature pyramids.
- **Color Space:** CIE $Lab$ Color Space.
  - Input: $L$-channel (Luminance, normalized $[0, 100]$ or $[-1, 1]$ depending on export config).
  - Tensor Shape: `[1, 1, 512, 512]` (Float32).
  - Output: $ab$-channels (Chrominance, $[-128, 127]$).
  - Tensor Shape: `[1, 2, 512, 512]` (Float32).
- **Post-Processing:**
  1. Upscale predicted $ab$ channels to original input dimensions using bicubic interpolation.
  2. Concatenate with original high-resolution $L$ channel (guarantees 100% preservation of original sharpness and grain structure).
  3. Convert $Lab \to RGB$ via OpenCV `Imgproc.cvtColor(lab, rgb, Imgproc.COLOR_Lab2RGB)`.
- **Opset Compatibility:** ONNX Opset 17, avoiding unsupported PyTorch grid_sampler variants.

### 3.2 Feature: `scratch_removal` — LaMa (Large Mask Inpainting)
- **Upstream Repository:** `https://github.com/advimman/lama`
- **Architecture:** ResNet-like backbone with Fast Fourier Convolution (FFC) blocks operating across spatial and frequency domains simultaneously.
- **Input Tensors:**
  - `image`: `[1, 3, 512, 512]` (Float32, normalized $[0, 1]$).
  - `mask`: `[1, 1, 512, 512]` (Float32, binary $\{0.0, 1.0\}$, where $1.0$ indicates scratched/damaged regions).
- **Mask Generation Pipeline:**
  - Hybrid automated scratch detector:
    1. Multi-scale Black Hat morphological filtering ($1\times15$, $15\times1$, $3\times3$ structuring elements) to capture elongated cracks.
    2. Adaptive thresholding and Canny edge filtering.
    3. User interactive brush overlay mask (for manual touch-ups).
- **Output Tensor:** `[1, 3, 512, 512]` (Float32, repaired RGB).
- **Poisson Blending:** Blended into original background using seamlessClone or alpha-blended distance-transform boundary feathering.

### 3.3 Feature: `true_deblur` — NAFNet
- **Upstream Repository:** `https://github.com/megvii-research/NAFNet`
- **Architecture:** Nonlinear Activation Free network replacing ReLU/GELU with SimpleGate (element-wise multiplication) and Simplified Channel Attention.
- **Input Tensor:** `[1, 3, 512, 512]` or `[1, 3, H, W]` (supports dynamic spatial dimensions with pad to multiple of 32).
- **Tiling Strategy:** For full-resolution photos, 256x256 tiles with 32px overlap processed sequentially through `OrtDeblurrer`.

### 3.4 Feature: `cinematic_portrait` — BiSeNetV2 Semantic Masking
- **Replaces:** Rectangular bounding-box heuristic in `BackgroundDefocusStageHandler`.
- **Input Tensor:** `[1, 3, 512, 512]` (Float32, RGB normalized mean/std).
- **Output Tensor:** `[1, 2, 512, 512]` (ArgMax provides pixel-perfect human silhouette mask including hair and clothing).
- **Application:** Soft bokeh blur applied strictly to background while leaving portrait subject pristine.

---

## 4. Model Packaging & Storage Architecture

### Model Asset Ledger & Delivery Strategy
With 4 additional models, total raw FP32 weights would exceed 400 MB. To keep the base APK download lightweight for Google Play compliance:

| Model ID | Weight File | Size (FP16 / INT8) | Packaging Strategy |
| :--- | :--- | :--- | :--- |
| `gfpgan_v1.4` | `gfpgan_v1.4_deterministic.onnx` | 332 MB | Packaged in APK / Local Assets |
| `realesrgan_x4` | `realesrgan_x4.onnx` | 64 MB | Packaged in APK / Local Assets |
| `ddcolor_v1` | `ddcolor_512.onnx` | 75 MB (FP16) | Download-on-Demand via `ModelDownloadManager` with hash validation |
| `lama_inpainting` | `lama_fp16.onnx` | 98 MB (FP16) | Download-on-Demand with pre-credit progress sheet |
| `nafnet_deblur` | `nafnet_width32.onnx` | 34 MB (FP16) | Download-on-Demand |
| `bisenet_portrait` | `bisenetv2_portrait.onnx` | 14 MB (FP16) | Packaged in Base Assets |

### Safe Pre-Flight Download Flow
```mermaid
flowchart TD
    UserSelects[User Selects Feature: e.g. Colorize] --> CheckLocal{Model Cached in app_models/?}
    CheckLocal -- Yes --> VerifyHash{SHA-256 Matches Ledger?}
    VerifyHash -- Valid --> ExecutePipeline[Execute Enhancement DAG]
    VerifyHash -- Corrupted --> Redownload[Re-download Model]
    CheckLocal -- No --> PromptDownload[Show Model Download Sheet: 75MB]
    PromptDownload -- Confirmed --> DownloadWorker[Background WorkManager Download]
    DownloadWorker --> VerifyHash
    PromptDownload -- Cancelled --> Abort[Keep Feature Guarded - No Credit Deducted]
```

---

## 5. Phase 6 Implementation Road Map & Acceptance Gates

### Gate G6-1: Upstream ONNX Conversion & Numerical Parity
- Convert PyTorch weights using Python 3.10 + ONNX 1.14 + torch 2.1.
- Run host parity tests comparing PyTorch native vs ONNX Runtime CPU.
- Maximum allowable L1 divergence: $< 1.0 \times 10^{-4}$.

### Gate G6-2: Pre-Credit Availability & UI Integration
- Un-guard `ai_colorization` in `EnhancementRegistry.kt`.
- Bind `ColorizeStageHandler` into `EnhancementStageExecutor.kt`.
- Maintain strict pre-credit guarantee: if model is missing or user cancels download, zero credits are deducted.

### Gate G6-3: On-Device Android Execution & Latency Benchmarks
- Benchmark on `ClarityBoost_AndroidStudio` (API 36).
- Inference latency targets:
  - DDColor: $< 8.0\text{ s}$ per 512x512 frame on CPU.
  - LaMa: $< 6.5\text{ s}$ per 512x512 frame on CPU.
  - NAFNet: $< 5.0\text{ s}$ per 512x512 tile on CPU.
  - BiSeNetV2: $< 800\text{ ms}$ on CPU.

### Gate G6-4: Visual Quality & Identity Preservation
- Historical B&W photo validation using reference portraits.
- Zero color bleeding onto high-contrast boundaries.
- Scratch removal must fill fissures without blurring surrounding skin pores.
- 100% background isolation for non-target regions.
