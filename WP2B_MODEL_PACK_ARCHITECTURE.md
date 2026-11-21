# CLARITYBOOST AI STUDIO — WP2B
# MODEL PACK ARCHITECTURE SPECIFICATION: OPTION D (HYBRID TIERED DELIVERY)

**Document Identifier:** `WP2B-ARCH-SPEC-20261121`  
**Execution Date:** November 21, 2026  
**Workspace Root:** `C:\ClarityBoost_AIStudio`  
**Application ID:** `com.clarityboost.app`  
**Governing Charters:**  
- `CLARITYBOOST_MASTER_PROJECT_CHARTER_v1.2.md` (Canonical Constitution)  
- `CLARITYBOOST_ON_DEVICE_FIRST_ARCHITECTURE_CHARTER_v1.0.md` (Mandatory Addendum)  
**Reporting Controller:** ChatGPT — Chat 00 (Master Engineering Control)  
**Executing Engineering Team:** Antigravity + REA  

---

## 1. EXECUTIVE OVERVIEW & OBJECTIVE

The purpose of **Option D (Hybrid Tiered Delivery)** is to satisfy Google Play Store distribution limits ($\le 150$ MB initial download, with an engineering target base application size $< 50$ MB) while preserving 100% of the state-of-the-art on-device neural enhancement capabilities provided by deep neural networks (`GFPGAN v1.4`, `Real-ESRGAN x4`, `NAFNet GoPro`).

Under the monolithic packaging approach, bundling 481 MB of uncompressed ONNX weights directly inside `app/src/main/assets/models/` resulted in an unmanageable debug APK of **~723 MB** (compressed) / **~782 MB** (uncompressed).

Option D structurally decouples the application into two strictly governed layers:
1. **The Base Application Package ($\approx 42.4$ MB per-ABI download size)**: Installs instantaneously from Google Play. Operates **100% offline out-of-the-box** for native OpenCV and classical computer-vision enhancement modes.
2. **Dynamic On-Demand Neural Model Packs**: Delivered securely over HTTPS or Play Feature Delivery directly to app-private internal storage (`context.filesDir/models/`). Verified cryptographically via SHA-256 before activation.

---

## 2. HIGH-LEVEL TIERED SYSTEM TOPOLOGY

```mermaid
flowchart TD
    subgraph GooglePlay["Google Play Distribution / Initial Install"]
        BaseAAB["Base App Bundle (< 50 MB Download)<br/>UI + WorkManager + OpenCV Native + Heuristics"]
    end

    subgraph BaseRuntime["Base On-Device Runtime (Immediate Offline Availability)"]
        UI["Jetpack Compose UI"] --> REG["EnhancementRegistry"]
        REG --> EXEC["EnhancementStageExecutor"]
        EXEC --> CV["OpenCV Native Engine"]
        CV --> SAVER["MediaStoreSaver (Pictures/ClarityBoost)"]
        
        NATIVE_MODES["Genuine Native Modes Available:<br/>• ai_denoise<br/>• color_correction<br/>• low_light_enhancement<br/>• smart_sharpening<br/>• jpeg_artifact_removal<br/>• background_enhance<br/>• ai_uhd_upscaling (2x Lanczos Fallback)"]
    end

    subgraph DynamicPacks["Dynamic On-Demand Neural Model Packs (HTTPS / Play Feature Delivery)"]
        MPM["ModelPackManager.kt"]
        
        P1["Pack 1: pack_portrait_master (341.2 MB)<br/>GFPGAN v1.4 Graph + Weights<br/>Powers: ai_face_restoration, old_photo, beautify"]
        P2["Pack 2: pack_sr_master (68.8 MB)<br/>Real-ESRGAN x4 Graph + Weights<br/>Powers: ai_uhd_upscaling (4x)"]
        P3["Pack 3: pack_deblur_master (70.4 MB)<br/>NAFNet GoPro Graph<br/>Powers: ai_deblur"]
    end

    BaseAAB --> BaseRuntime
    MPM -->|"On-Demand Download & Verification"| P1
    MPM -->|"On-Demand Download & Verification"| P2
    MPM -->|"On-Demand Download & Verification"| P3

    P1 --> ORT["ONNX Runtime Engine"]
    P2 --> ORT
    P3 --> ORT
    ORT --> SAVER
```

---

## 3. MODEL PACK CATALOGUE & DESCRIPTORS

Each model pack is catalogued with strict cryptographic metadata in `ModelPackManager.kt`:

### 3.1 Pack 1: `pack_portrait_master` (GFPGAN v1.4)
- **Model ID:** `gfpgan_v1.4`
- **Display Name:** "GFPGAN v1.4 Deterministic Facial Restorer"
- **Version:** `1.4.0`
- **Primary Graph File:** `gfpgan_v1.4_deterministic.onnx`
  - Byte Size: `1,019,490` bytes
  - SHA-256: `9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB`
- **External Weights File:** `gfpgan_v1.4_deterministic.onnx.data`
  - Byte Size: `340,197,376` bytes
  - SHA-256: `B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D`
- **Total Payload:** `341,216,866` bytes (~325.4 MB)
- **Input Tensor:** `input` ($1 \times 3 \times 512 \times 512$ RGB, float32 normalized $[-1.0, 1.0]$)
- **Output Tensor:** `output` ($1 \times 3 \times 512 \times 512$ RGB, float32 $[-1.0, 1.0]$)
- **Governing Modes:** `ai_face_restoration`, `old_photo_restoration`, `ai_beautify`, `ai_auto_enhance` (Stage B).
- **License / Provenance:** Apache-2.0 / Tencent ARC Lab Official Clean Export.

### 3.2 Pack 2: `pack_sr_master` (Real-ESRGAN x4)
- **Model ID:** `realesrgan_x4`
- **Display Name:** "Real-ESRGAN x4 Plus Super-Resolution"
- **Version:** `0.2.5`
- **Primary Graph File:** `realesrgan_x4.onnx`
  - Byte Size: `2,111,143` bytes
  - SHA-256: `1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C`
- **External Weights File:** `realesrgan_x4.onnx.data`
  - Byte Size: `66,737,664` bytes
  - SHA-256: `E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444`
- **Total Payload:** `68,848,807` bytes (~65.7 MB)
- **Input Tensor:** `input` ($1 \times 3 \times 256 \times 256$ RGB, float32 $[0.0, 1.0]$)
- **Output Tensor:** `output` ($1 \times 3 \times 1024 \times 1024$ RGB, float32 $[0.0, 1.0]$)
- **Tiling Strategy:** Rolling-band $256 \times 256$ tiles with 16-pixel overlap to bound peak RAM $< 512$ MB.
- **Governing Modes:** `ai_uhd_upscaling`, `ai_auto_enhance` (Stage A).
- **License / Provenance:** BSD-3-Clause / Real-ESRGAN Official Release x4 Plus.

### 3.3 Pack 3: `pack_deblur_master` (NAFNet GoPro)
- **Model ID:** `nafnet_gopro`
- **Display Name:** "NAFNet GoPro Motion Deblurrer"
- **Version:** `1.0.0`
- **Primary Graph File:** `nafnet_gopro_width32.onnx`
  - Byte Size: `70,405,487` bytes
  - SHA-256: `F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5`
- **External Weights File:** None (self-contained weights).
- **Total Payload:** `70,405,487` bytes (~67.1 MB)
- **Input Tensor:** `input` ($1 \times 3 \times 256 \times 256$ RGB, float32 $[0.0, 1.0]$)
- **Output Tensor:** `output` ($1 \times 3 \times 256 \times 256$ RGB, float32 $[0.0, 1.0]$)
- **Governing Modes:** `ai_deblur`.
- **License / Provenance:** Megvii Research NAFNet License / GoPro Width32 Deterministic.

---

## 4. `ModelPackManager` ARCHITECTURAL SAFEGUARDS

### 4.1 Storage Isolation & Directory Structure
Model packs are isolated strictly within app-private internal storage:
```text
context.filesDir/
└── models/
    ├── gfpgan_v1.4_deterministic.onnx
    ├── gfpgan_v1.4_deterministic.onnx.data
    ├── realesrgan_x4.onnx
    ├── realesrgan_x4.onnx.data
    ├── nafnet_gopro_width32.onnx
    └── staging/  (temporary download staging and verification)
```
> [!IMPORTANT]
> Models are application system assets, not user media. Under NO circumstances are user photographs, crops, or processed images ever written to or read from `context.filesDir/models/`. User photographs reside solely in volatile RAM during execution and are saved directly to `Pictures/ClarityBoost` via Android MediaStore.

### 4.2 Concurrency & Active Lease Management
To prevent race conditions where a model is deleted, updated, or evicted during active neural inference, `ModelPackManager` implements an atomic **Lease Contract**:
- Before creating an `OrtSession`, the engine must acquire a `ModelLease`:
  ```kotlin
  val lease = modelPackManager.acquireLease(modelId) ?: throw IllegalStateException("Model not ready")
  ```
- Active leases increment an `AtomicInteger` reference counter tracked per `modelId`.
- Any call to `deleteOptionalModel()` or `stageAndInstallPack()` checks `getActiveLeaseCount(modelId)`. If leases are $> 0$, the operation is immediately rejected with an `IllegalStateException`, guaranteeing session stability.
- When inference finishes, the session is closed and `lease.close()` safely decrements the counter.

### 4.3 Network Engine & Resumable Downloads
- **HTTPS Only**: All download URLs are strictly enforced as secure HTTPS endpoints.
- **Temporary Part Files**: Active downloads stream to `.tmp` files (`${destination.name}.tmp`) to prevent corrupted partial files from contaminating the active model directory.
- **HTTP Range Support**: If a network connection is dropped mid-download, `downloadWithResume` queries `tmpFile.length()` and passes `Range: bytes=${downloadedBytes}-`. If the remote server responds with `HTTP 206 Partial Content`, bytes are appended. If `HTTP 416` or `HTTP 200` is returned, the `.tmp` file is safely reset and re-downloaded from offset 0.
- **Deduplication**: Simultaneous requests to download the same model are deduplicated using per-model synchronization locks (`getLockForModel(modelId)`).

### 4.4 Cryptographic Verification & Atomic Swaps
- **Double Verification**: File length is checked against `expectedSizeBytes`, followed by a full streaming SHA-256 digest computation using 32 KB chunk buffers.
- **Atomic Staging Directory Swap**: When a multi-file pack (such as GFPGAN's `.onnx` and `.onnx.data`) is updated, all files are staged inside a temporary `staging/` directory. Once every file passes SHA-256 verification, the existing files are backed up to `backup/`, the staged files are renamed atomically into `models/`, and `backup/` is purged. If verification fails, the staging directory is deleted with zero impact on the existing active model.

### 4.5 Storage Pre-Check & LRU Eviction
- **Pre-Check Buffer**: Before initiating any download, `ModelPackManager` queries `StatFs(context.filesDir)`. It mandates that available bytes must exceed `requiredBytes + 100 MB` safety headroom.
- **Safe Eviction**: Under low device storage conditions, optional model packs can be evicted in LRU order, strictly verifying that `getActiveLeaseCount(modelId) == 0`.

---

## 5. OFFLINE & MISSING-MODEL UI CONTRACT

In strict adherence to the project charter, the application behaves truthfully under all operational states:

| Scenario | Application Behavior |
|---|---|
| **Model Pack Installed & Offline** | Executes genuine on-device neural inference using ONNX Runtime. |
| **Model Pack Missing & Device Offline** | Displays a clear, truthful informational dialog explaining that the neural model pack is not installed and requires a network connection to download. **Zero cloud fallback is attempted.** If a native alternative exists (such as 2x Lanczos upscale for `ai_uhd_upscaling`), it is offered with explicit labeling of its quality characteristics. |
| **Model Pack Missing & Device Online** | Explains the download requirement, displays exact file size, and requires explicit user consent before initiating the background download. |
| **Download Incomplete or Hash Invalid** | The `.tmp` file is retained or purged; the model is NOT activated; the user is notified with an actionable retry button. |
| **Active Processing Job Cancelled** | The background worker immediately cleans up intermediate bitmaps and temporary memory allocations; zero partial files remain. |

---

## 6. ARCHITECTURAL CONCLUSION

Option D establishes a robust, production-grade foundation that reconciles high-end neural quality with practical Play Store delivery requirements.
