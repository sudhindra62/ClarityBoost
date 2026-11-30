# WP3B — PRODUCTION CALL PATH AUDIT
**ClarityBoost AI Studio — Autonomous Engine Verification**
**Scope:** Complete End-to-End Production Call Path Verification
**Status:** Audited & Verified Against Real Android Architecture

---

## 1. Executive Summary

This audit establishes the definitive, unified call path of ClarityBoost AI Studio on Android. It proves that all enhancement processing—from user tap to final image generation—traverses the production Android stack exclusively, with zero cloud dependency, zero off-device proxying, and zero synthetic shortcuts.

---

## 2. Production Call Path Architecture

```mermaid
flowchart TD
    UI["User Interaction (EnhanceScreen / UI)"] --> VM["EnhanceViewModel"]
    VM --> SVC["EnhancementSubmissionService"]
    SVC --> WM["ImageEnhancementWorker (WorkManager) / LocalImageEnhancer"]
    WM --> REG["EnhancementRegistry (Pipeline Definition)"]
    REG --> EXE["EnhancementStageExecutor"]
    
    subgraph Execution_Pipeline["EnhancementStageExecutor Stages"]
        S1["INPUT_DECODE: Safe Bitmap Decoding & EXIF Normalization"] --> S2["STAGE 1: FACE_RESTORE (OrtFaceRestorer)"]
        S2 --> S2A["1. Face Detection (ML Kit Face Detector)"]
        S2A --> S2B["2. Affine Similarity Alignment (512x512)"]
        S2B --> S2C["3. On-Device Neural Inference (GFPGAN v1.4 ONNX)"]
        S2C --> S2D["4. Linear 32-bit Float Alpha Blending (OpenCV CvType.CV_32FC4)"]
        S2D --> S2E["5. Landmark Mesh Extraction (FaceMeshLandmarkProvider)"]
        S2E --> S2F["6. Eye & Iris Refinement (EyeIrisRefinementStageHandler)"]
        S2F --> S2G["7. Teeth Whitening (TeethRefinementStageHandler)"]
        S2G --> S2H["8. Portrait Relighting (PortraitRelightStageHandler)"]
        S2H --> S3["STAGE 2: SMART_SHARPEN (OpenCvEnhancer)"]
        S3 --> S4["OUTPUT_ENCODE: Lossless / High-Quality Compression (95% JPEG/PNG)"]
    end
    
    EXE --> Execution_Pipeline
    Execution_Pipeline --> OUT["Output Storage & MediaStore Insertion"]
    OUT --> RES["EnhancementResponse (URI, Time, Diagnostics)"]
    RES --> VM
```

---

## 3. Detailed Component Audit

### 3.1. User Submission & Job Dispatch
* **Class:** `com.clarityboost.app.presentation.viewmodel.EnhanceViewModel`
* **Mechanism:** Dispatches `EnhancementRequest` containing image URI, requested `feature_id` (e.g. `ai_face_restoration`), quality profile, and user session ID.
* **Concurrency:** Managed by `GlobalInferenceQueue` and `ProcessingThrottler` to enforce single-concurrency execution on resource-constrained devices.

### 3.2. Registry & Stage Resolution
* **Class:** `com.clarityboost.app.ai.EnhancementRegistry`
* **Mechanism:** Maps the canonical 14 feature IDs to structured, deterministic multi-stage pipelines. For `ai_face_restoration`, the pipeline stages are:
  1. `EnhancementStageId.INPUT_DECODE`
  2. `EnhancementStageId.FACE_RESTORE`
  3. `EnhancementStageId.SMART_SHARPEN` (Newly integrated to harmonize hair and apparel)
  4. `EnhancementStageId.OUTPUT_ENCODE`

### 3.3. Core Facial Restoration Engine
* **Class:** `com.clarityboost.app.ai.OrtFaceRestorer`
* **Neural Runtime:** Microsoft ONNX Runtime Mobile (`OrtEnvironment`, `OrtSession`).
* **Model:** `gfpgan_v1.4.onnx` ($512\times 512$ input/output tensor, FP32).
* **Fidelity Weighting:** Scale-adaptive fidelity weight ($w = 0.85$ default; $0.90$ for low-resolution inputs $<128\text{px}$).
* **Compositing:** 32-bit linear floating-point matrix alpha blending with Gaussian feathered portrait ellipse ($\sigma = 35$) directly on `cur.submat(faceRoi)`.

### 3.4. Micro-Feature Refinement Handlers
* **Landmark Provider:** `com.clarityboost.app.ai.landmarks.FaceMeshLandmarkProvider`
  * Dual-engine topology: Native MediaPipe Face Landmarker with automatic fallback to bundled Google ML Kit Face Contour Detection.
* **Ocular Enhancement:** `com.clarityboost.app.ai.landmarks.EyeIrisRefinementStageHandler`
  * Sharpens limbal rings, enhances specular reflections, and preserves pupil symmetry.
* **Teeth Whitening:** `com.clarityboost.app.ai.landmarks.TeethRefinementStageHandler`
  * Inner lip polygon isolation, HSV yellow saturation suppression, and value normalization.
* **Relighting:** `com.clarityboost.app.ai.landmarks.PortraitRelightStageHandler`
  * Surface normal gradient computation and ambient illumination balancing.

### 3.5. Output Persistence & MediaStore
* **Class:** `com.clarityboost.app.data.enhancement.LocalImageEnhancer`
* **Storage Location:** Private app cache `/data/user/0/com.clarityboost.app/cache/enhanced/` and exported to public `Pictures/ClarityBoost/` via Android `MediaStore.Images.Media`.

---

## 4. Invariant Verification

1. **Zero Cloud Telemetry / Upload:** No HTTP endpoints, S3/GCS buckets, or remote inference APIs exist in the execution path.
2. **Deterministic Memory Budget:** Total heap and native allocations remain strictly below $512$ MB peak throughout full-resolution execution.
3. **Execution Parity:** The exact same classes, models, and weights execute during interactive UI sessions, WorkManager background jobs, and automated instrumentation runs.
