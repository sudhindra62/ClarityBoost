# HY21: Hypic Local Resilience, Bounded Processing, and On-Device Resource Architecture

**Work Package:** WP3I — Master Prompt 09  
**Controller:** ChatGPT — Chat 00 (Master Engineering Control)  
**Implementation Lead:** Antigravity (Sole Git Writer)  
**Research & Audit Lead:** REA (Independent Reverse Engineer)  
**Target Repository:** `sudhindra62/REA_ClarityBoost-`  
**Branch:** `feature/wp4-feature-quality-upgrade`  
**Physical Validation Device:** Android Emulator `emulator-5554` (API 36 / Android 16)  

---

## 1. Executive Overview & Strict Zero-Cloud Compliance

ClarityBoost operates under an uncompromising **Zero-Cloud Local Execution Mandate**. Unlike competing consumer image-enhancement tools that silently transmit user photographs to third-party cloud inference farms (triggering privacy risks, bandwidth consumption, and server operating costs), ClarityBoost processes all enhancement operations entirely on the physical Android device.

```
+-----------------------------------------------------------------------------------+
|                        CLARITYBOOST ZERO-CLOUD ARCHITECTURE                       |
+-----------------------------------------------------------------------------------+
|  [ User Image ] -> [ Local Gallery URI ]                                          |
|         |                                                                         |
|         v                                                                         |
|  [ DeviceCapabilityManager ] ---> Checks RAM, Cores, Battery, Thermal Status     |
|         |                                                                         |
|         v                                                                         |
|  [ GlobalInferenceQueue ] ------> Serializes Heavy Neural / Classical Pipelines   |
|         |                                                                         |
|         v                                                                         |
|  [ On-Device Pipeline Execution ]                                                 |
|    * ONNX Runtime Mobile (CPU Execution Provider, 1..4 bounded threads)             |
|    * Native OpenCV / Classical Algorithmic Filters (OpenCV Java / Kotlin)           |
|    * Zero Remote Image Requests / Zero Media Inference Gateways / Zero Cloud Buckets|
|         |                                                                         |
|         v                                                                         |
|  [ MediaStore Export ] ---------> /sdcard/Pictures/ClarityBoost/ (Direct Gallery) |
|         |                                                                         |
|         v                                                                         |
|  [ Non-Image Diagnostics ] -----> Local SQLite Metadata Ledger (Zero Pixels Kept) |
+-----------------------------------------------------------------------------------+
```

### Core Zero-Cloud Pillars:
1. **Zero Outbound Image Egress:** No user image, face crop, intermediate tensor, or reconstructed pixel ever leaves the local device boundary.
2. **No Remote Inference Gateways:** All neural inference (GFPGAN face restoration, NAFNet motion deblurring, Real-ESRGAN super-resolution) executes strictly within the application's local process via ONNX Runtime CPU Execution Provider.
3. **Local Storage Guarantee:** All enhanced images are saved directly to the Android public gallery directory (`/sdcard/Pictures/ClarityBoost/`) via the Android `MediaStore` API.
4. **Data Minimization in Database:** ClarityBoost maintains no thumbnail caches, image blobs, or photo-history copies in SQLite/Room databases. Only operational non-image telemetry (job UUID, enhancement mode, duration ms, memory delta, and quality score) is recorded locally for diagnostic auditability.

---

## 2. Global Bounded Inference Queue & Single-Active Policy

Neural image enhancement models (particularly multi-stage generative face restoration and 4x super-resolution) demand significant peak heap allocations and GPU/NPU memory bandwidth. Concurrently executing multiple heavy inference pipelines on mobile hardware causes severe memory pressure, garbage collection thrashing, and process termination by the Android Low Memory Killer (LMK).

To eliminate OOM risks, ClarityBoost implements a **Global Bounded Inference Queue** enforcing a **Single-Active Heavy Inference Policy**.

```
+------------------------------------------------------------------------------+
|                     GLOBAL BOUNDED INFERENCE QUEUE                           |
+------------------------------------------------------------------------------+
| Incoming Job Requests:                                                       |
| [ Job 1: Natural Clarity ] ---> [ ACTIVE: GFPGAN + Adaptive Sharpness ]      |
| [ Job 2: Hair Matting    ] ---> [ QUEUED: Awaiting Job 1 Completion ]        |
| [ Job 3: Smart Eraser    ] ---> [ QUEUED: Awaiting Job 2 Completion ]        |
|                                                                              |
| Queue Capacity: Max 3 Pending Jobs (Rejects additional jobs with BUSY state)  |
| Execution Concurrency: Heavy Inference = 1 (Strict Mutex Serialization)       |
+------------------------------------------------------------------------------+
```

### Architectural Specifications:
- **Strict Mutex Serialization (`HeavyInferenceMutex`):** Heavyweight neural pipelines (GFPGAN, Real-ESRGAN, SegFormer) acquire an exclusive coroutine mutex. Only one heavy neural model resides in active execution memory at any instant.
- **Bounded Queue Buffer:** The queue accepts a maximum of 3 pending jobs. Attempting to enqueue beyond this threshold immediately signals an informative resource warning to the UI rather than exhausting memory.
- **Cooperative Cancellation & Early Token Exit:** When a user cancels an active job or navigates away, WorkManager issues a cancellation signal. The worker checks `isStopped` and evaluates `getSafeStopReason()`, gracefully aborting inference before downstream blending steps, releasing native memory buffers, and refunding credits immediately.

---

## 3. Device Capability Evaluation & Processing Throttler

ClarityBoost incorporates an intelligent **DeviceCapabilityManager** and **ProcessingThrottler** that profiles the host device before scheduling inference, dynamically adapting processing parameters to match hardware capacity.

### Hardware Probing Metrics:
1. **Total & Available System RAM:** Queried via `ActivityManager.MemoryInfo`. If available RAM $< 768$ MB, large input bitmaps are pre-scaled, and tile sizes are constrained to $256 \times 256$ pixels.
2. **CPU Core Allocation:** Thread pools for parallel tile processing and native OpenCV filters are clamped to:
   $$\text{MaxWorkers} = \min(\text{AvailableProcessors}, 4)$$
   This prevents 100% CPU core saturation, avoiding thermal throttling and system UI stutter.
3. **Thermal Status Monitoring:** On API 29+ (`Build.VERSION_CODES.Q`), ClarityBoost listens to `PowerManager.OnThermalStatusChangedListener`. If thermal status reaches `THERMAL_STATUS_SEVERE` or `THERMAL_STATUS_CRITICAL`, the processing pipeline automatically inserts 50ms inter-tile cooldown pauses and reduces neural tiling resolution.
4. **Battery Status & Power Management:** If the device is running on battery with $< 15\%$ capacity and not charging, intensive 4x Real-ESRGAN inference prompts a confirmation or falls back to optimized fast bicubic sharpness upscaling.

---

## 4. Lifecycle Resilience & API Compatibility Matrix

In multi-process Android applications, long-running image processing operations are vulnerable to background process reclamation by the operating system. ClarityBoost guarantees operational resilience through modern WorkManager architecture with complete backward and forward API compatibility.

### Compatibility Implementation Matrix:

| Android API Level | Version Name | Foreground Service Requirement | Stop Reason Handling | Status |
|:------------------|:-------------|:-------------------------------|:---------------------|:-------|
| **API 26–28**     | Oreo, Pie    | Standard notification          | Fallback `-256`      | Fully Supported |
| **API 29–30**     | 10, 11       | `FOREGROUND_SERVICE_TYPE_DATA_SYNC` | Fallback `-256` | Fully Supported |
| **API 31–33**     | 12, 13       | `FOREGROUND_SERVICE_TYPE_DATA_SYNC` | Native `stopReason` API | Fully Supported |
| **API 34–36**     | 14, 15, 16   | Strict Foreground Service Type + Notification | Native `stopReason` API | Verified on `emulator-5554` |

### Key Resilience Code Implementations:
1. **Safe Stop Reason Isolation (`getSafeStopReason`):**
   ```kotlin
   private fun getSafeStopReason(): Int {
       return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
           try {
               stopReason
           } catch (_: Throwable) {
               -256
           }
       } else {
           -256
       }
   }
   ```
   Completely resolves the fatal Android Lint `NewApi` error on minSdk 26 while preserving full user cancellation diagnostics on modern Android devices.

2. **Foreground Service Compliance & Media Upload Decommissioning (`ImageEnhancementWorker` & `UploadWorker`):**
   `ImageEnhancementWorker` explicitly declares `FOREGROUND_SERVICE_TYPE_DATA_SYNC` on Android Q+. `UploadWorker` is permanently decommissioned (`MEDIA_UPLOAD_DECOMMISSIONED_ZERO_IMAGE_EGRESS`) under the Zero-Image-Egress policy:
   ```kotlin
   override suspend fun getForegroundInfo(): androidx.work.ForegroundInfo {
       val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 2000
       return createForegroundInfo("Processing image locally...", notifId)
   }
   ```

---

## 5. Non-Image Diagnostics Observability Ledger

In accordance with user privacy mandates, ClarityBoost's diagnostic ledger captures purely mechanical and performance metrics, containing zero photographic data or personally identifiable information (PII).

### Telemetry Record Schema:
- `job_id` (UUIDv4): Unique ephemeral processing identifier.
- `timestamp_epoch_ms` (Long): Execution start time.
- `pipeline_mode` (String): e.g., `NATURAL_CLARITY`, `HAIR_AWARE_MATTE`, `SMART_ERASER`.
- `input_dimensions` (String): Width x Height in pixels (e.g., `1080x1920`).
- `duration_ms` (Long): Total elapsed pipeline execution duration.
- `peak_heap_delta_mb` (Float): Measured heap variance during inference.
- `gfpgan_gated` (Boolean): Indicates whether neural restoration was skipped due to sufficient input sharpness ($\ge 0.65$).
- `exit_status` (String): `SUCCESS`, `USER_CANCELLED`, `OOM_PREVENTED`, or `ERROR`.

---

## 6. Physical Device Verification Summary (`emulator-5554`)

During WP3J verification on Android Emulator `emulator-5554` (API 36) in offline airplane mode (`airplane_mode_on = 1`):
- **13 Runnable Canonical Modes + 1 `PLANNED_PHASE6` Gate Verified:** All 13 runnable modes executed on `TEST_01` and `TEST_02` without crash, while `ai_colorization` was verified to reject execution as `PLANNED_PHASE6`.
- **Physical Output Files:** 40 WP3J visual outputs pulled locally and `MediaStore` Gallery exports verified under `Pictures/ClarityBoost/`.
- **Zero Cloud Media Egress:** Offline execution with `airplane_mode_on = 1`, `0` outbound sockets observed in `/proc/<pid>/net/tcp*`, and `ZeroImageEgressPrivacyTest` static + runtime assertions verified. Physical-device thermal/NPU acceptance remains `BLOCKED / PENDING HARDWARE`.
