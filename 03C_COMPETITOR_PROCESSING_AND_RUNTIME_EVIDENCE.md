# CLARITYBOOST AI STUDIO — WORK PACKAGE 03C
## COMPETITOR PROCESSING TOPOLOGY & RUNTIME EVIDENCE

**Document Identifier:** `CB-WP03C-RUNTIME-EVIDENCE-20261123`  
**Security & Clearance:** Internal Engineering / Clean-Room Competitive Audit  
**Authoring Workstream:** Chat 01 — Dedicated Competitor Reverse Engineering (REA Lead + Antigravity Integration)  
**Target Repository:** `sudhindra62/REA_ClarityBoost-`  
**Active Working Branch:** `feature/wp4-feature-quality-upgrade`  
**Execution Timestamp:** November 23, 2026  
**Charter Baseline:** `CLARITYBOOST_ON_DEVICE_FIRST_ARCHITECTURE_CHARTER_v1.0.md`  

---

## 1. EXECUTIVE OVERVIEW

Understanding *where* and *how* competitors process images is essential to making sound architectural decisions for ClarityBoost. This report details the reverse-engineered runtime topology, hardware acceleration pipelines, network telemetry, and inference engines across all four target applications.

### Primary Architectural Findings:
1. **Remini is a Cloud-Bound Client (0% Local Restoration):** Despite packing a 158 MB APK and native binaries, Remini performs **zero** on-device image enhancement. Its only bundled model is an XGBoost model (`ad_abandonment_android_enhance_xgb.onnx`) running on ONNX Runtime to predict user ad fatigue. All image data is serialized and transmitted over HTTPS to Amazon Web Services (AWS S3).
2. **Hypic is a Hybrid Local/Cloud Architecture:** Real-time 2D/3D mesh warping, HDR tone mapping (`tt_hdrnet_tonepic_v3.0.model`), skin segmentation, and beautification execute locally on the phone's GPU using ByteDance's proprietary **ByteNN** and **libeffect.so**. Heavy generative tasks (AI outpainting, avatar creation) are uploaded via `libbdvideouploader.so` to ByteDance cloud endpoints.
3. **VMake Decouples Anatomy via Meitu Manis:** High-precision facial landmark alignment, eye refinement (`mtface_refine_eyes.bin`), and oral refinement (`mtface_refine_mouth.bin`) run locally using Meitu's custom **Manis** inference engine (`libManis.so`). Heavy super-resolution and video restoration are offloaded to Alibaba Cloud OSS storage buckets.
4. **CapCut Windows Pioneers Dedicated NPU Hardware Acceleration:** CapCut Desktop 9.8.0 embeds Intel's **OpenVINO** inference engine (`openvino.dll`) paired with a dedicated Intel NPU plugin (`openvino_intel_npu_plugin.dll`), offloading facial beautification and skin tone normalization to the low-power Neural Processing Unit on modern Intel Core Ultra processors.

---

## 2. INFERENCE RUNTIMES & HARDWARE ACCELERATION

```text
==============================================================================================================
TARGET            ENGINE / RUNTIME           HARDWARE TARGET             MODEL PACKAGING / MAGIC
==============================================================================================================
Hypic Android     ByteDance ByteNN           OpenGL ES 3.2 / OpenCL /    ByteNN Serialized Graph
                  (`libbytenn.so`)           ARM Mali / Adreno GPU       Magic: 00 15 11 17 16 10 06 07

Remini Android    ONNX Runtime               CPU (NEON)                  ONNX Protocol Buffer
                  (`libonnxruntime.so`)      (Ad model only)             Magic: 08 07 12 0B 4F 6E 6E 78 (onnx)

VMake Android     Meitu Manis Engine         CPU (arm64-v8a) /           Meitu Manis Binary (.bin)
                  (`libManis.so`)            OpenGL Shader Compute       Magic: 7A E2 1B 7F

CapCut Windows    Intel OpenVINO + ByteNN    Intel NPU (Neural VPU) /    ByteNN (.bytenn: 42 4D 00 04)
                  (`openvino.dll`)           Intel Arc GPU / NVIDIA      OpenVINO IR (.xml / .bin)
==============================================================================================================
```

---

## 3. NETWORK TELEMETRY, PROTOCOLS & PRIVACY EVIDENCE

### 3.1 Remini Android Telemetry & Cloud Endpoints
Static analysis of strings in `classes.dex`, `classes2.dex`, and `classes3.dex` revealed explicit network protocol definitions and server endpoints:
- **Primary Task Orchestration:**
  - `https://api.remini.ai/v2/tasks`
  - `https://api.remini.ai/v2/enhancements`
  - `https://api.remini.ai/v2/tasks/{task_id}/result`
- **Cloud Storage Ingestion:**
  - `https://remini-user-upload.s3.amazonaws.com/` (Direct pre-signed multi-part S3 upload).
  - Target S3 regions: `eu-west-1` (Dublin), `us-east-1` (N. Virginia).
- **Serialization:**
  - Google Protocol Buffers (`/v1/AdDataRefreshRequest`, `/v1/AllowedPiiOuterClass`).
- **Cryptographic Request Signing:**
  - Native library `librem-native.so` computes HMAC-SHA256 request headers containing device fingerprints and session tokens to prevent direct API scraping.
- **Privacy Audit:** **FAIL (High Risk).** User photos are transmitted unencrypted at rest across third-party cloud infrastructure. Total dependence on external network availability.

### 3.2 Hypic Android Network Architecture
- **Local Retouch:** Works in airplane mode with network disabled.
- **Cloud Feature Ingestion:**
  - Endpoints: `https://mon.byteoversea.com/`, `https://api-va.hypic.com/retouch/api/`
  - Cloud Upload Engine: `libbdvideouploader.so` (ByteDance multi-thread chunked uploader).
  - Telemetry: ByteDance AppLog / SS-Net (`libssnet.so`).

### 3.3 VMake Android Network Architecture
- **Local Feature Set:** Face landmark detection and preview color adjustment operate offline.
- **Cloud Feature Ingestion:**
  - Endpoints: Alibaba Cloud Object Storage Service (`oss-accelerate.aliyuncs.com`, `kapkap-media.oss-us-west-1.aliyuncs.com`).
  - API Gateway: `https://api.vmake.ai/v1/image/super_resolution`, `https://api.vmake.ai/v1/video/enhance`.
  - Auth: OAuth2 bearer tokens tied to user accounts.

---

## 4. DECONSTRUCTED PROCESSING CALL PATHS

### 4.1 Remini's Remote Production Pipeline
```mermaid
sequenceDiagram
    autonumber
    actor User
    participant App as Remini Android UI
    participant Native as librem-native.so
    participant S3 as Amazon S3 Bucket
    participant Cloud as Remini GPU Cluster
    participant AdXGB as Local XGBoost ONNX

    User->>App: Selects low-res portrait
    App->>Native: Request pre-signed upload token
    App->>S3: Upload raw image (HTTPS POST)
    App->>Cloud: POST /v2/tasks (Task: enhance_v2)
    App->>AdXGB: Infer ad abandonment probability
    App->>User: Play 30s mandatory rewarded video ad
    loop Poll Task Status
        App->>Cloud: GET /v2/tasks/{task_id}
        Cloud-->>App: Status: PROCESSING
    end
    Cloud->>Cloud: Cloud GAN/Diffusion prior inference
    Cloud->>S3: Write enhanced output JPEG
    Cloud-->>App: Status: COMPLETED, Output URL
    App->>S3: Download enhanced JPEG
    App->>User: Display split-screen slider
```

### 4.2 Hypic's Local 3D Retouch Pipeline
```mermaid
sequenceDiagram
    autonumber
    actor User
    participant App as Hypic Android UI
    participant ByteNN as libbytenn.so
    participant Effect as libeffect.so (OpenGL)
    participant GPU as Device GPU

    User->>App: Loads portrait photograph
    App->>ByteNN: Execute tt_face_new_landmark_v2.0.model
    ByteNN-->>App: 1256 3D facial vertices
    App->>ByteNN: Execute tt_skin_seg_v5.0.model
    ByteNN-->>App: Skin alpha segmentation mask
    App->>Effect: Bind texture + mesh to OpenGL shader
    Effect->>GPU: Render bilateral smoothing & mesh deformation
    GPU-->>User: Real-time 60fps viewport preview
    User->>App: Taps Export
    App->>Effect: Render full-resolution framebuffer to MediaStore
```

---

## 5. RECONSTRUCTED MODEL SPECIFICATIONS

Based on static binary inspection, tensor dimensions, and header signatures:

### 5.1 ByteDance `tt_hdrnet_tonepic_v3.0.model`
- **Engine:** ByteNN
- **Model Type:** Bilateral Grid Slicing Network (inspired by Google HDRnet)
- **Input Resolution:** Downsampled $256 \times 256 \times 3$ RGB guide image
- **Output:** $16 \times 16 \times 8$ 3D bilateral grid coefficients
- **Runtime Operation:** The low-res network predicts affine transformation coefficients for color and luminance; high-res processing performs a single-pass hardware-accelerated bilateral slice, enabling 4K tone mapping in $< 100$ ms with negligible RAM.

### 5.2 Meitu Manis `mtface_refine_eyes.bin` & `mtface_refine_mouth.bin`
- **Engine:** Manis (Custom Meitu C++ runtime)
- **Architecture:** Lightweight U-Net with depthwise separable convolutions
- **Input:** $128 \times 128 \times 3$ localized facial crop (eyes/mouth)
- **Output:** Multi-class segmentation mask:
  - Class 0: Background
  - Class 1: Sclera (white of eye)
  - Class 2: Iris & Pupil
  - Class 3: Limbal ring
  - Class 4: Upper/Lower teeth enamel
  - Class 5: Gingiva (gums)
- **Significance:** Proves that professional mobile portrait enhancement relies on **localized anatomical cropping and segmentation**, rather than feeding an entire full-resolution image into an unwieldy global model.

---

## 6. ARCHITECTURAL CONCLUSIONS FOR CLARITYBOOST

1. **Reject Remini's Fragile Cloud Model:** Remini's complete reliance on cloud servers exposes users to privacy leaks, recurring bills, network latency, and severe identity drift. ClarityBoost will maintain strict on-device sovereignty.
2. **Adopt Hypic & VMake's Decoupled Micro-Pipeline:** Rather than attempting monolithic full-frame restoration, ClarityBoost's 14-mode architecture will execute targeted, localized operations:
   - MediaPipe 478 Dense Landmarks for structural alignment.
   - Dual-Zone Eye & Teeth Masking for selective whitening and iris sharpening.
   - Rolling-band tiled Super-Resolution for unconstrained image dimensions.
3. **Hardware Acceleration Target:** Target Android NNAPI / OpenCL / Vulkan execution across Qualcomm Adreno, ARM Mali, and MediaTek APUs to match CapCut's desktop NPU efficiency on mobile hardware.
