# WP3J — Bounded Queue and Thermal Admission Verification

**Audit Target:** Master Prompt 10 — Part D (`D1–D5`)  
**Repository:** `sudhindra62/REA_ClarityBoost-` | **Branch:** `feature/wp4-feature-quality-upgrade`  

## Evidence Ledger

- **[VERIFIED SOURCE FACT]** `GlobalInferenceQueue.kt` enforces `MAX_ACTIVE = 1` and `MAX_PENDING = 3`, rejecting a 4th pending request with `InferenceQueueBusyException`.
- **[VERIFIED SOURCE FACT]** Handover cancellation race in `GlobalInferenceQueue.kt` (`lines 100-105`) detects `activeToken == myToken` inside `catch (CancellationException)` and immediately calls `advanceQueueLocked()` so waiting jobs are never stranded.
- **[VERIFIED SOURCE FACT]** `ProcessingThrottler.kt` excludes virtual emulator thermal HALs (`ranchu`, `sdk_gphone`, `generic`) when `thermalHeadroomProvider == null && currentThermalStatusProvider == null`, while preserving bounded thermal wait + `getSafeThermalProfile()` fallback on supported hardware.
- **[VERIFIED SOURCE FACT]** `UserRepositoryImpl.kt` defers `usersCollection` via `by lazy`, removing synchronous `FirestoreClient` initialization from `ClarityBoostApp.onCreate()`.
- **[VERIFIED SOURCE FACT]** `OrtFaceRestorer.kt`, `OrtDeblurrer.kt`, and `OrtUpscaler.kt` bind ONNX Runtime CPU Execution Provider (`1..4` threads; `OptLevel.ALL_OPT` on `OrtUpscaler.kt`). GPU/NPU execution is **not** claimed.
- **[VERIFIED EXECUTION RESULT]** `GlobalInferenceQueueTest`, `ProcessingThrottlerUnitTest`, and `DeviceCapabilityManagerTest` pass inside `:app:testDebugUnitTest` (`313/313` passed, `0` failures).
- **[BLOCKED]** Physical-device thermal ramp and real NNAPI/NPU delegate verification: `BLOCKED / PENDING HARDWARE`.
