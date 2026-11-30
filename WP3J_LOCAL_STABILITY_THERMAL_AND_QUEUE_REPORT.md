# WP3J — Local Stability, Thermal Throttling & Bounded Queue Report

**Work Package:** WP3J (Master Prompt 10 — Continuation and Completion Order)  
**Repository:** `sudhindra62/REA_ClarityBoost-`  
**Branch:** `feature/wp4-feature-quality-upgrade`  
**Date:** 2026-11-30  

---

## 1. Bounded Queue & Worker Resilience

- **Single-Active Serialization (`GlobalInferenceQueue.kt`):** Enforces `MAX_ACTIVE = 1` and `MAX_PENDING = 3`, rejecting excess requests with `InferenceQueueBusyException` and releasing capacity cleanly on coroutine cancellation.
- **API 31+ `stopReason` Compatibility (`ImageEnhancementWorker.kt`):** Uses `getSafeStopReason()` (`Build.VERSION.SDK_INT >= Build.VERSION_CODES.S` guard with `-256` fallback on API 26–30) and `@VisibleForTesting internal var testStopReasonOverride: Int?` for deterministic unit testing (`ImageEnhancementWorkerStagingTest.kt`).
- **Deferred Startup Initialization (`UserRepositoryImpl.kt`):** `usersCollection` changed to `by lazy { firestore.collection(...) }`, removing synchronous `FirestoreClient` initialization from the main thread inside `ClarityBoostApp.onCreate()` and eliminating cold-start `bg anr` timeouts.

---

## 2. Thermal, Scene & Matting Hardening Discovered on Emulator

1. **`ProcessingThrottler.kt`:** Virtual emulator thermal HALs (`ranchu`, `sdk_gphone`, `generic`) without real hardware thermal providers are excluded from the 15-second thermal-poll wait, reducing multi-test overhead while preserving real thermal headroom throttling on physical devices.
2. **`SceneAnalyzer.kt` & `OrtFaceRestorer.kt`:** Added a 25% border-padding fallback retry when ML Kit face detection returns `0` faces on extreme close-up portraits (`TEST_02_Male_Low_Quality_Input.jpeg`). Verified `faceCount=1` and `restored 1 faces` on `TEST_02`.
3. **`EnhancementStageExecutor.kt` (`BackgroundDefocusStageHandler`):** Replaced face-less radial vignette with a centered subject ROI fallback, enforced a `4%` (min `2px`) GrabCut background border margin, and added `CvException` ROI fallback so `BACKGROUND_ENHANCE` completes cleanly on close-ups (`TEST_02`).
4. **`OrtUpscaler.kt`:** Enabled `OrtSession.SessionOptions.OptLevel.ALL_OPT` for ONNX CPU execution, reducing 15-tile Real-ESRGAN x4 latency on `TEST_02` (`548x1024 -> 2192x4096`) from ~56 minutes projected to **427.95s (`7m 08s`)** (`~31–35s` per `256x256` tile on emulator CPU).

---

## 3. Hardware Acceptance Boundary

- Real physical-device thermal ramp, NPU/NNAPI delegate behavior, and low-RAM OOM stress remain **BLOCKED / PENDING HARDWARE** (no physical handset connected; all runtime checks performed on `emulator-5554`).
