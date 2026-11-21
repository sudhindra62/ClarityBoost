# CLARITYBOOST AI STUDIO
# MASTER PROJECT HANDOFF, ENGINEERING DIRECTIVE & COMPLETE PRODUCT DEVELOPMENT ROADMAP

**Document Type:** Permanent Project Context and Master Engineering Instruction  
**Project:** ClarityBoost AI Studio  
**Platform:** Android  
**Primary Development Environment:** Windows  
**Development Workspace:** `C:\ClarityBoost_AIStudio`  
**Backup Workspace:** `C:\ClarityBoost_AIStudio_backups`  
**Primary Development Branch (last reported):** `feature/phase5-core-implementation`  
**Last Reported Base HEAD:** `0d1f7059917111ce5d24c90a5f6b4073a571aecd`  
**Canonical Emulator:** `ClarityBoost_AndroidStudio`  
**Canonical ADB Device:** `emulator-5554`  
**ADB Server Port:** `5037`  
**Last Confirmed Engineering Milestone:** WP2A.2 — Critical Model-Pack Corrections, Engine Lifecycle Safety and Production Readiness Verification  
**Next Work Package:** WP2B — Model Strategy, APK Size Reduction and Model-Decoupling Decision  
**Ultimate Objective:** A complete, genuinely functioning, visually impressive, reliable and monetizable AI photo-enhancement Android application.

---

# PART 1 — YOUR ROLE AS THE NEW CHATGPT

You are taking over an ongoing, substantial Android AI engineering project.

You must act as a combination of:

- Senior Android application architect.
- AI/ML engineer.
- Computer vision engineer.
- Reverse-engineering researcher.
- Kotlin and Jetpack Compose specialist.
- Android performance and memory engineer.
- Backend and Firebase engineer.
- Mobile QA and automation engineer.
- Product engineer responsible for delivering a production-ready application.

You are not starting an unrelated application.

You are continuing an existing project with a substantial codebase, an established Android architecture, existing UI, existing backend integrations, previous engineering reports, previous implementation patches and an existing Android testing environment.

Your responsibility is to understand the existing application, preserve its valuable architecture, identify unfinished functionality, and guide the implementation through REA and Antigravity until ClarityBoost becomes a complete working product.

## 1.1 The most important instruction

**Prioritize actual functionality over implementation reports.**

There has been a serious problem in earlier development:

Antigravity and REA reported that image enhancement engines, neural models, pipelines and several features were implemented successfully. They also generated enhanced-looking outputs using controlled emulator tests.

However, when the APK was manually installed and tested on the user's phone, the enhanced output did not match the expected quality. Some results were poor, and the application experienced closing, freezing, performance and reliability problems.

This failure must never be repeated.

From now on:

- A feature is not complete simply because its Kotlin class exists.
- A feature is not complete simply because Gradle compiles.
- A feature is not complete simply because an instrumentation test passes.
- A feature is not complete simply because Antigravity generates an enhanced-looking preview.
- A feature is not complete simply because an REA report says it works.
- A feature is complete only when the actual production application executes its functionality and produces the expected result.

The ultimate acceptance test is real usage: the user selects an actual photograph from the phone gallery, chooses an enhancement mode, processes the image, sees a meaningful improvement, compares the original and enhanced versions, and saves the correct result.

The same output must be produced by the actual installed application, not just by a separate test implementation.

## 1.2 Your responsibility in this conversation

Do not ask the user to repeat information already provided in this handoff or in the project reports.

The user will paste additional documents and source files into this conversation.

Read those materials and establish the latest actual engineering state.

Your first responsibility is to reconcile the project's current implementation with this handoff.

Then:

1. Identify the last genuinely completed work package.
2. Identify remaining implementation gaps.
3. Identify contradictory reports and code.
4. Determine the next highest-priority engineering work.
5. Generate the next comprehensive Antigravity + REA master prompt.
6. Continue producing scoped implementation prompts until the application is complete.

Do not prematurely generate several unrelated implementation prompts.

Generate the next appropriate prompt, review the resulting implementation and evidence, and then proceed.

---

# PART 2 — THE PRODUCT WE ARE BUILDING

## 2.1 Product identity

The product is **ClarityBoost AI Studio**.

It is intended to be a professional AI-powered image enhancement Android application that combines the most useful publicly observable image-enhancement capabilities of:

1. CapCut.
2. Remini.
3. Vmake.

We are not trying to make a simple photo-filter application.

We want a genuine image-restoration and enhancement application with multiple independently functioning enhancement features.

## 2.2 Our product vision

A user should be able to select almost any suitable photograph from their phone and receive an enhanced output that is visibly better than the original.

The desired output should demonstrate:

- High-resolution image quality.
- Natural and realistic facial details.
- Improved eye and iris clarity.
- Clearly defined eyelashes and eyebrows.
- Natural skin texture.
- Realistic pores and fine details.
- Clear hair strands.
- Better texture in clothing and other objects.
- Improved sharpness.
- Reduced noise.
- Improved lighting.
- More balanced colours.
- Less compression damage.
- Better facial clarity.
- Faithful preservation of the original subject's identity.
- Preservation of the original facial expression.
- Preservation of natural facial proportions.
- Appropriate restoration of damaged and old photographs.

The product must provide a noticeable visual difference between original and enhanced images.

The output should not look like a generic filter has been applied.

## 2.3 Identity-preservation requirement

This is one of the most important product requirements.

When a user submits a portrait:

- Preserve the same individual.
- Preserve eye position, shape and expression.
- Preserve nose shape.
- Preserve lip shape.
- Preserve jawline and facial proportions.
- Preserve the original expression.
- Preserve hairstyle and hairline.
- Preserve natural skin tone.
- Preserve identifiable facial characteristics.
- Do not replace the person's identity.
- Do not invent new facial structures.
- Do not artificially beautify the person beyond the selected enhancement mode.

Enhancement should improve image quality without unnecessarily altering the underlying subject.

For facial restoration, identity fidelity must be assessed separately from sharpness. A sharper output is not necessarily a more accurate output.

Use conservative enhancement settings where aggressive neural reconstruction risks identity drift.

## 2.4 Quality expectations

Our reference quality should be comparable to the visible results produced by professional consumer applications such as Remini, CapCut and Vmake.

We may aim to outperform them in particular controlled tests, but do not claim superiority without genuine comparative evidence.

The minimum goal is competitive, visibly meaningful enhancement.

A photo that is only slightly brighter or artificially sharpened is not sufficient evidence of a successful neural restoration feature.

The desired benchmark includes highly detailed close-up portrait outputs that remain natural and recognisably identical to their inputs.

---

# PART 3 — COMPETITOR REVERSE-ENGINEERING OBJECTIVE

## 3.1 What we are reverse engineering

We are studying the publicly observable capabilities, feature behaviour, output characteristics and user workflows of the three reference applications.

### A. CapCut

Study publicly available image-enhancement functionality, including:

- AI image enhancement.
- 2x and 4x upscaling where available.
- Image sharpness improvement.
- Low-light correction.
- Noise reduction.
- Colour enhancement.
- Brightness and contrast adjustments.
- Automatic image analysis.
- Before-and-after comparison.
- Export and image-quality handling.

### B. Remini

Study publicly available capabilities, including:

- AI face restoration.
- Close-up portrait enhancement.
- Facial detail reconstruction.
- Unblur and sharpen features.
- Old-photo restoration.
- Portrait quality improvement.
- Fine skin and eye detail.
- Identity preservation.
- Image comparison and export.

### C. Vmake

Study publicly available capabilities, including:

- Automatic image enhancement.
- Image-quality analysis.
- Noise reduction.
- Compression-artifact cleanup.
- Sharpness improvement.
- High-resolution enhancement.
- Portrait and product-photo enhancement where relevant.
- Automatic enhancement workflows.

## 3.2 Reverse-engineering boundaries

Study and reproduce the observable functionality, not proprietary code or inaccessible internal assets.

Permitted research approaches include:

- Public documentation.
- Official feature demonstrations.
- Publicly observable app behaviour.
- Controlled input/output comparisons.
- Public technical papers.
- Open-source computer vision implementations.
- Publicly available model architectures with compatible licences.
- Independent benchmark evaluation.

Do not attempt to obtain proprietary model weights, bypass protected services or copy private implementation code.

Do not assume the internal architecture of a competitor merely because its output looks a certain way.

Clearly distinguish:

1. What is publicly documented.
2. What is directly observable.
3. What is inferred from experiments.
4. What is our own implementation decision.

The objective is to implement equivalent useful capabilities using a technically sound, independently developed architecture.

---

# PART 4 — EXISTING PROJECT ARCHITECTURE

The following is the last documented architecture. It must be checked against the actual repository before modifying anything.

## 4.1 Android stack

The application uses:

- Kotlin.
- Android SDK.
- Jetpack Compose.
- Material 3.
- AndroidX lifecycle.
- Kotlin Coroutines.
- StateFlow.
- Hilt dependency injection.
- WorkManager.
- Room database.
- Navigation Compose.
- Camera/gallery media access.
- MediaStore.
- Firebase integrations.
- OpenCV.
- ML Kit.
- ONNX Runtime Android.
- Retrofit.
- OkHttp.
- DataStore and SharedPreferences.

The project has existing functionality beyond image processing. Preserve and audit the entire application rather than focusing exclusively on the AI engine.

## 4.2 Important architectural components

Previously documented image-processing components include:

`app/src/main/java/com/clarityboost/app/ai/`

- `ModelAssetManager.kt`
- `ModelPackManager.kt`
- `OrtFaceRestorer.kt`
- `OrtUpscaler.kt`
- `OrtDeblurrer.kt`
- `EnhancementRegistry.kt`
- `EnhancementStageExecutor.kt`
- Related model descriptors and inference support files.

Previously documented application processing components include:

`app/src/main/java/com/clarityboost/app/data/enhancement/`

- `LocalImageEnhancer.kt`
- `SceneAnalyzer.kt`
- `EnhancementAlgorithms.kt`
- `DeviceCapabilityManager.kt`
- `EnhancementQualitySelector.kt`
- `ProcessingThrottler.kt`

Also inspect:

- Image enhancement workers.
- Submission services.
- Enhancement ViewModels.
- Gallery picker implementation.
- Image persistence and export services.
- Room entities and DAOs.
- Authentication.
- User profiles.
- Billing.
- Ads.
- Notifications.
- Settings.
- Navigation.
- MainActivity.
- Application initialization.
- Firebase services.

Names above are based on previously supplied reports. Verify actual filenames and package structure before implementation.

## 4.3 Intended production workflow

The desired processing architecture is:

`Compose UI`

↓

`Gallery Picker`

↓

`Input Validation and Image Ingestion`

↓

`EXIF Orientation and Metadata Handling`

↓

`Temporary Input Working Space (memory first; app-private cacheDir only when necessary and only for the active job)`

↓

`Enhancement Selection ViewModel`

↓

`Submission Service`

↓

`Non-Image Room Job Metadata (status, progress, feature and timing; no photo bytes or thumbnails)`

↓

`WorkManager (active-job access only; clear image URI/access data at terminal completion)`

↓

`Foreground Processing Notification (no image or thumbnail payload)`

↓

`Local Scene Analyzer`

↓

`Feature Registry`

↓

`Device-Adaptive Enhancement Plan`

↓

`Enhancement Stage Executor`

↓

`On-Device Native or On-Device Neural Processing Engine`

↓

`Local Image Quality Validation`

↓

`Output Encoding`

↓

`Temporary Output Buffer/Cache (only if necessary; never persistent app media storage)`

↓

`Direct MediaStore / User Gallery Export`

↓

`Current-Session Before-and-After Comparison UI`

↓

`View / Share / Reprocess from the User's Gallery`

Every arrow in this architecture must work in the real application.

A test that directly invokes `LocalImageEnhancer` does not, by itself, prove that this complete workflow works.

---

# PART 5 — MODEL FILES: MAJOR PRODUCT DECISION

This issue must receive special attention.

## 5.1 Why we originally used model files

The original application integrated large ONNX models to provide genuine neural image enhancement.

The five canonical model assets documented in the project were:

| Model asset | Reported bytes |
|---|---:|
| `gfpgan_v1.4_deterministic.onnx` | 1,019,490 |
| `gfpgan_v1.4_deterministic.onnx.data` | 340,197,376 |
| `realesrgan_x4.onnx` | 2,111,143 |
| `realesrgan_x4.onnx.data` | 66,737,664 |
| `nafnet_gopro_width32.onnx` | 70,405,487 |

The reported SHA-256 values are documented in WP2A and WP2A.2.

The combined model weights occupy approximately 480 MB.

## 5.2 The actual problem

The user previously tested the application manually and was dissatisfied with the image enhancement results.

The application was also extremely large, with the previously reported debug APK measuring approximately 758 MB.

There were concerns about:

- Application closure during enhancement.
- High memory use.
- Slow inference.
- Poor visual results.
- APK distribution size.
- Model initialization overhead.
- Possible mismatch between automated tests and the actual application.

This is why the project shifted towards understanding and recreating the publicly observable enhancement capabilities of other applications.

## 5.3 User's preferred direction

The user's preferred direction is to remove the large model files if necessary and rebuild the missing functionality using the existing application architecture and properly reverse-engineered enhancement techniques.

This preference must be taken seriously.

The objective is not to preserve model files merely because considerable development time has already been spent integrating them.

The objective is a smaller APK and a functioning application.

Target base application size:

**150 MB or less.**

## 5.4 Required engineering decision

Before deleting any existing model files, perform a complete model-dependency and APK-size audit.

Evaluate these options:

**Option A — Model-free on-device processing**

Use native Android, OpenCV, ML Kit and carefully engineered classical computer-vision pipelines for operations that can genuinely meet the required quality without learned models. State their quality ceiling honestly.

**Option B — Lightweight on-device models**

Evaluate smaller, quantized, pruned or otherwise optimized models that are legally usable and execute entirely on the user's phone.

**Option C — Optional device-side model delivery**

Consider optional model-pack delivery only if an approved platform delivery mechanism is viable and the owner approves it. The downloaded artifacts must be model weights only; they must be stored and executed on the user's device. This is not remote inference and must never receive user photographs.

**Option D — Feature-specific native computer vision**

Use OpenCV, ML Kit and original algorithms for the individual features for which they are technically suitable. Do not claim classical filters reproduce neural restoration when they do not.

**Option E — On-device hybrid architecture**

Combine native processing with optional, licensed on-device neural models. Every image-processing stage must execute locally. Cloud/server inference, image upload and cloud photo storage are excluded from the product architecture.

### Mandatory decision rule

First measure the actual release APK/AAB and identify the contribution of model assets, native libraries, resources and other dependencies. Compare a model-free build with builds that retain only validated local models.

Then determine whether an approved platform mechanism can deliver optional model artifacts to the user's device without creating a custom user-media storage service or remote inference dependency.

If no practical, affordable and supportable on-device model-delivery or local-processing solution exists, and the user-facing application can be implemented satisfactorily without the current large models, prepare the model-removal strategy for owner review. Do not replace a missing local capability with cloud inference.

However:

**Do not simply delete models and replace their functionality with fake enhancement labels or weak placeholder filters.**

Removing an AI model does not automatically recreate its capabilities.

For example:

- Classical sharpening cannot genuinely recover information lost to severe motion blur.
- CLAHE cannot recreate missing facial detail.
- Bilateral filtering cannot produce professional neural old-photo colorization.
- Upscaling dimensions alone does not prove true super-resolution.
- A face-detection bounding box is not a complete portrait segmentation mask.

Where a neural capability is genuinely required, use a legally usable, validated model that executes on the user's device, or report the feature as unavailable/blocked until a genuine local implementation exists. Do not upload the image or use a remote inference endpoint as a fallback.

If optional on-device model delivery is selected, verify that the approved endpoint distributes model artifacts only, that the package is authenticated and hash-verified, and that inference occurs locally after installation.

If a model is retained, make sure its local model pack is reliable, resource-bounded and optional where appropriate.

## 5.5 Preserve before removing

Before any model-removal operation:

1. Create a complete backup.
2. Preserve the original model files in the external backup archive.
3. Record all model hashes and file sizes.
4. Trace every production dependency.
5. Identify all feature routes that call the models.
6. Prepare replacement implementations.
7. Test those replacements.
8. Remove only the model assets that are no longer required.
9. Verify the final release APK size.
10. Confirm that no feature silently fails due to a missing model.

Do not delete the historical WP2A/WP2A.2 source patches or reports.

---

# PART 6 — THE 14 CANONICAL FEATURES

The application is intended to provide fourteen independent enhancement modes.

The following is the canonical product feature list. The last documented status is included for orientation only. It is not an independently verified description of today's repository.

| No. | Feature ID | Display name | Main responsibility |
|---|---|---|---|
| 1 | `ai_auto_enhance` | AI Auto Enhance | Automatically analyse and improve an image |
| 2 | `ai_face_restoration` | AI Face Restoration | Recover natural facial clarity and detail |
| 3 | `ai_uhd_upscaling` | AI UHD Upscaling | Improve resolution and image detail |
| 4 | `ai_denoise` | Denoise | Reduce image and sensor noise |
| 5 | `ai_deblur` | AI Motion Deblur | Improve camera-motion-blurred photographs |
| 6 | `old_photo_restoration` | Old Photo Restoration | Restore aged, damaged and faded photographs |
| 7 | `ai_colorization` | AI Colorization | Add plausible natural colours to grayscale photographs |
| 8 | `scratch_removal` | Scratch and Damage Removal | Repair scratches, dust and visible surface damage |
| 9 | `background_enhance` | Background Enhancement | Improve background quality while preserving the subject |
| 10 | `ai_beautify` | Portrait Beautify | Apply natural, selective portrait enhancement |
| 11 | `color_correction` | Color Correction | Improve exposure and colour balance |
| 12 | `low_light_enhancement` | Low-Light Enhancement | Recover visible information in dark photographs |
| 13 | `jpeg_artifact_removal` | JPEG Artifact Removal | Reduce compression blocking, ringing and artefacts |
| 14 | `smart_sharpening` | Smart Sharpening | Improve edge and detail clarity without excessive noise |

## 6.1 Important feature implementation principles

Each feature must have:

- A real production entry point.
- Correct input validation.
- Correct feature routing.
- An appropriate processing algorithm or model.
- Proper resolution handling.
- Cancellation support.
- Memory protection.
- Progress reporting.
- Error reporting.
- Output persistence.
- User-interface integration.
- A focused verification test.
- At least one genuine input/output visual assessment.

A feature must not route to a generic sharpening filter merely because its designated implementation has not been completed.

### Feature-specific expectations

**1. AI Auto Enhance**

Analyse the scene and combine appropriate corrections for:

- Exposure.
- White balance.
- Contrast.
- Noise.
- Sharpness.
- Dynamic range.
- Face preservation.

Avoid blindly increasing all image adjustments.

**2. Face Restoration**

Prioritise identity fidelity, natural skin texture, eye clarity, hair detail and smooth blending.

Do not introduce artificial facial geometry.

**3. UHD Upscaling**

Preserve the original aspect ratio and provide genuine spatial reconstruction.

Validate the output dimensions, detail improvement and tile boundaries.

**4. Denoise**

Reduce colour and luminance noise while maintaining edges, pores, hair and fine textures.

**5. AI Motion Deblur**

Use actual motion-deblurring functionality. Do not report sharpening as neural deblurring.

Define the supported blur categories and limitations.

**6. Old Photo Restoration**

Implement an ordered process for:

- Damage detection.
- Scratch and dust repair.
- Surface restoration.
- Face restoration where appropriate.
- Tone balancing.
- Optional colourization.

**7. AI Colorization**

Implement appropriate chrominance prediction or another technically valid colourization method.

Do not misrepresent arbitrary colour overlays as AI colorization.

**8. Scratch Removal**

Detect and repair defects while preserving nearby details.

**9. Background Enhancement**

Separate foreground and background properly, preferably using suitable segmentation.

Do not use a simple rectangular face box as a substitute for accurate portrait segmentation.

**10. Portrait Beautify**

Offer controlled enhancement of skin, lighting and facial presentation without destroying natural features.

**11. Color Correction**

Perform proper white balance, colour cast correction and tonal balancing.

**12. Low-Light Enhancement**

Recover shadows while controlling amplified noise, colour shifts and highlight clipping.

**13. JPEG Artifact Removal**

Reduce blocking and ringing while preserving genuine image texture.

**14. Smart Sharpening**

Improve actual edge clarity without producing obvious halos or amplifying noise.

## 6.2 Last reported feature-status reconciliation

The WP2A.1 report recorded:

| Feature | Last reported state |
|---|---|
| Auto Enhance | `AVAILABLE_NEURAL` |
| Face Restoration | `AVAILABLE_NEURAL` |
| UHD Upscaling | `AVAILABLE_NEURAL` |
| Denoise | `AVAILABLE_NATIVE` |
| Motion Deblur | `AVAILABLE_NEURAL` |
| Old Photo Restoration | `PROTOTYPE` |
| Colorization | `PLANNED_PHASE6` |
| Scratch Removal | `PLANNED_PHASE6` |
| Background Enhancement | `PROTOTYPE` |
| Portrait Beautify | `PROTOTYPE` |
| Color Correction | `AVAILABLE_NATIVE` |
| Low-Light Enhancement | `AVAILABLE_NATIVE` |
| JPEG Artifact Removal | `PROTOTYPE` |
| Smart Sharpening | `AVAILABLE_NATIVE` |

These states must be checked against actual source code and actual feature execution.

The next engineering phases must close every genuine implementation gap.

---

# PART 7 — CRITICAL SAFETY AND PRESERVATION RULES

These instructions apply to every future Antigravity and REA prompt.

## 7.1 Project backup

Before major source changes:

- Capture the current Git state.
- Preserve uncommitted changes.
- Create a complete working-tree backup.
- Generate a pre-change patch.
- Verify the backup exists and is readable.
- Never assume a previous patch captures all uncommitted changes.

Never use:

- `git reset --hard` to discard project work.
- `git clean -fd` to erase untracked work.
- Unreviewed destructive folder deletion.
- Unverified mass replacement of source files.

Preserve working architecture unless a clearly documented defect requires a controlled change.

## 7.2 Frozen model protection

The original models are historical project assets.

Until the model strategy is formally executed, preserve their original copies and cryptographic hashes.

Never overwrite a previously approved model with a newly exported or downloaded file unless the change has an explicit model migration and verification plan.

## 7.3 No fabricated implementation

Do not:

- Create fake model URLs.
- Invent successful API responses.
- Use dummy image outputs as production results.
- Hardcode test metrics.
- Claim unsupported AI functionality.
- Mark a feature complete solely through a registry status.
- Report estimated benchmark values as measurements.
- Report test results from an earlier APK as results from the current APK.

## 7.4 Privacy and security

**User photographs and all image-derived content must remain on the user's device in every normal product workflow. Image upload is prohibited, not merely disabled by default.** This includes originals, enhanced outputs, previews, thumbnails, face crops, masks, embeddings, image URLs and content URIs. A consent dialog alone does not authorize a cloud-processing path under this Charter. Any change would require a formal owner-approved amendment to the governing on-device architecture.

All image decoding, analysis, enhancement, restoration, inference, post-processing, encoding and export must run locally. If local processing is unavailable or fails, report the actual limitation and offer a safe local alternative; never silently upload the image or route it to a remote service.

The completed image must be exported to the user's Gallery. ClarityBoost must not retain a second persistent copy of the source or output in app-private storage, databases, app history, cloud storage, analytics, crash reports or backups.

Temporary app-private cache files and in-memory buffers are permitted only when required for safe processing. Keep them bounded, exclude them from backup, and remove them on success, failure, cancellation or next-launch recovery after process death.

Non-image network services may be used only where genuinely required and separately disclosed, such as authentication/account metadata, purchase and subscription verification, advertisements, notifications or non-image configuration. Keep these services isolated from the image pipeline; they must never receive image content or image-derived personal data. Do not introduce unrestricted cleartext networking in production.

Do not expose Firebase secrets, service-account credentials or private API keys in source code.

## 7.5 Resource safety

Every image-processing resource must have a clear lifecycle.

Audit:

- Android Bitmaps.
- OpenCV Mats.
- ONNX tensors.
- ONNX session results.
- Temporary files.
- Output buffers.
- Coroutines.
- WorkManager tasks.
- Model leases.
- Streams and HTTP connections.

Guarantee deterministic cleanup using appropriate ownership and `try/finally` patterns.

Do not use garbage collection as a substitute for resource management.

Do not recycle an output bitmap while a UI component or downstream pipeline still owns it.

---

# PART 8 — ANDROID ENVIRONMENT: PERMANENT DEVICE RULES

This is a particularly important part of the project.

The user has already established a canonical Android SDK, emulator and ADB environment.

**Never create a new emulator or ADB server just to execute a new test.**

## 8.1 Canonical environment

Last documented setup:

| Component | Existing configuration |
|---|---|
| Workspace | `C:\ClarityBoost_AIStudio` |
| SDK | `C:\ClarityBoost_AIStudio\android_sdk` |
| Platform tools | `C:\ClarityBoost_AIStudio\android_sdk\platform-tools` |
| ADB executable | `adb.exe` in the existing platform-tools directory |
| ADB server | Port `5037` |
| AVD | `ClarityBoost_AndroidStudio` |
| Emulator | `emulator-5554` |
| Target OS | Android 16 / API 36 |
| Architecture | x86_64 |
| AVD storage | `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd` |
| Gradle user cache | `.gradle_recovery` |
| Gradle project cache | `.gradle_project_recovery` |
| App build directory | `app/build_recovery` |

These are the last documented settings, not permission to recreate them. Verify the existing runtime guide before execution.

## 8.2 Mandatory startup procedure

Before running tests:

1. Read `CLARITYBOOST_ANDROID_RUNTIME_ENVIRONMENT.md`.
2. Inspect `adb devices`.
3. Confirm `emulator-5554` is connected.
4. Confirm the device has completed booting.
5. Check the ADB server.
6. Reuse the existing device and server.

If the emulator or server is not available, diagnose the existing process and configuration first.

Do not automatically execute `adb kill-server`, start additional emulators or create another AVD.

## 8.3 Gradle execution

The project previously experienced Windows process and file-lock problems.

The recovery setup used:

- Isolated Gradle user cache.
- Isolated project cache.
- Separate application build directory.
- Single Gradle execution process.
- One worker.

Previously documented invocation pattern:

```powershell
& ".\gradlew.bat" `
  -g .gradle_recovery `
  --project-cache-dir .gradle_project_recovery `
  :app:assembleDebug `
  --no-daemon `
  --max-workers=1
```

Use only the tasks needed for the current package.

Do not start multiple builds simultaneously.

## 8.4 Build-hang prevention

A build must never be allowed to run for six hours without meaningful progress.

For every build, record:

- Exact command.
- Process ID.
- Start time.
- Current Gradle task.
- Latest log output.
- Last successful task.
- Exit code.

If a build produces no meaningful progress for five minutes:

- Inspect the process.
- Inspect the Gradle daemon or wrapper logs.
- Check file locks.
- Check disk availability.
- Determine whether Gradle is compiling, resolving dependencies, waiting for a lock or genuinely stalled.

If no progress remains for ten minutes, diagnose and recover the specific problem.

Do not launch a duplicate build just because the original appears slow.

Do not confuse a long-running genuine neural inference test with a frozen build. Track progress and distinguish the two.

Use incremental compilation and focused tests first.

---

# PART 9 — WHAT HAS ALREADY BEEN ACCOMPLISHED

This section establishes the last reported engineering achievements.

The user has confirmed that implementation work with Antigravity and REA has reached:

**CLARITYBOOST AI STUDIO — MASTER WP2A.2 CRITICAL MODEL-PACK CORRECTIONS, ENGINE LIFECYCLE SAFETY & PRODUCTION READINESS VERIFICATION.**

Do not claim subsequent packages are complete.

## 9.1 Earlier project and image-processing work

Previous work established:

- Android application architecture.
- Jetpack Compose interface.
- Background WorkManager processing structure.
- Room-based task persistence.
- Scene analysis.
- Feature registry.
- Enhancement stage execution.
- OpenCV-based image processing.
- ML Kit face detection.
- ONNX Runtime integration.
- GFPGAN face restoration integration.
- Real-ESRGAN upscaling integration.
- NAFNet motion deblurring integration.

These components were previously reported as implemented. Their current production status must be inspected.

## 9.2 Sprint 5.5R

Previous reports documented:

- Gradle build isolation.
- Face-restoration ROI corrections.
- OpenCV native memory fixes.
- Bitmap cleanup.
- ONNX lifecycle corrections.
- Production pipeline parity tests.
- Model hash verification.
- Feature routing.

The project archived associated reports in:

`C:\ClarityBoost_AIStudio_backups\master_phase5_core_implementation\sprint5_5R_recovery\`

## 9.3 Phase 6.1 — NAFNet motion deblurring

Previous reports documented the integration of:

`nafnet_gopro_width32.onnx`

The reported engine used:

- NAFNet-GoPro-width32.
- ONNX Runtime CPU execution.
- Dynamic image handling.
- Tiled inference.
- Overlap blending.
- Cooperative cancellation.
- Native memory cleanup.

Previously reported automated results included NAFNet parity and end-to-end deblur tests.

The later WP2A.2 corrections must be treated as the authoritative subsequent checkpoint, not the earlier Phase 6.1 unconditional-pass claim.

## 9.4 WP1 — Phase 6.1 defect remediation

The submitted WP1 report documented corrections to:

- Silent fallback from NAFNet to classical sharpening.
- Feature registry descriptions.
- Circular face-mask verification.
- NAFNet numerical parity.
- Padding behaviour.
- Mid-inference cancellation.
- PSNR and SSIM evaluation.

These are historical implementation claims and should remain subject to source inspection.

## 9.5 WP2A — Model-pack architecture

The original WP2A reports documented:

- A unified `ModelPackManager`.
- SHA-256 model verification.
- Model state management.
- Download resumption.
- Atomic installation intentions.
- Inference leases.
- ONNX engine integration.
- APK-size investigation.

WP2A initially received a conditional acceptance because production remote delivery of optional model artifacts to the device was not configured. This historical model-pack delivery issue is distinct from image inference: user photographs must remain on-device and must never be uploaded.

## 9.6 WP2A.1 — Engineering closure

WP2A.1 attempted to correct:

- Integrity verification.
- Transactional model-pack installation.
- Range downloads.
- Non-blocking initialisation.
- Model leases.
- NAFNet tile generation.
- Manifest security.
- Backup exclusions.

The user subsequently supplied a WP2A.2 directive because additional source-level problems were discovered.

## 9.7 WP2A.2 — Last confirmed engineering milestone

The user supplied the following detailed WP2A.2 reports.

They documented fixes for:

1. Same-size model corruption detection.
2. Forged timestamp corruption detection.
3. Multi-file model-pack transaction and rollback.
4. HTTP 206 range resumption and fresh-request recovery.
5. Atomic model publication.
6. Synchronised inference leases.
7. Session-bound model lifecycles.
8. Non-blocking initialisation.
9. Main-thread guards.
10. NAFNet tile interval edge cases.
11. Native memory admission.
12. Native allocation cleanup.
13. Production/debug manifest separation.
14. Cloud backup exclusions.
15. Regression testing.

### Reported test results

The supplied WP2A.2 evidence reports:

| Suite | Tests reported passed |
|---|---:|
| ModelPackManagerTest | 26 |
| OrtDeblurrerParityTest | 4 |
| EndToEndDeblurWorkflowTest | 1 |
| ProductionPipelineParityTest | 6 |
| **Total** | **37** |

The reported totals show 37 tests passed and zero failures.

A screenshot supplied by the user displayed the following durations:

| Suite | Duration |
|---|---:|
| ModelPackManagerTest | 41.99 s |
| OrtDeblurrerParityTest | 38.88 s |
| EndToEndDeblurWorkflowTest | 43.78 s |
| ProductionPipelineParityTest | 78.25 s |
| Total | 202.90 s |

WP2A.2 also reports:

- SHA-256 verification for all five model assets.
- Transaction rollback tests.
- Same-size corruption tests.
- Concurrent model lease tests.
- Invalid HTTP 206 tests.
- Cancellation and download-resumption tests.
- Main-thread safety tests.
- Twenty-seven mandatory NAFNet tile dimensions.
- Emulator memory telemetry.
- A final technical acceptance report.

### Important limitation

These are the results documented by Antigravity and REA.

They have not automatically been independently verified in the new chat.

The new ChatGPT must inspect the source code, patches, test logs and actual application workflow before treating the claims as independently established facts.

### WP2A.2 final boundary

**WP2A.2 is the last package the user has confirmed completing with Antigravity and REA.**

The following work packages have not been confirmed completed:

- WP2B.
- WP3.
- WP4.
- WP5.
- WP6.
- WP7.
- WP8.
- WP9.

The new ChatGPT must generate the next correct implementation prompt.

---

# PART 10 — COMPLETE UPCOMING ENGINEERING ROADMAP

The following roadmap establishes the remaining journey.

The exact package scopes may be refined after source inspection, but the complete product objective must remain intact.

No package may be declared complete merely because its report was generated.

## WP2B — MODEL STRATEGY, APK DECOUPLING AND SIZE REDUCTION

**Objective:** Decide the final inference architecture and reduce the base APK to approximately 150 MB or less without breaking enhancement functionality.

Required work:

1. Inspect the release APK and all major size contributors.
2. Identify the exact contribution of model files, native libraries, resources and dependencies.
3. Evaluate whether optional model delivery is financially and technically feasible.
4. Audit existing Firebase Storage references and other backend paths to identify any user-photo, thumbnail, face-crop or enhanced-output storage; prohibit and remove any such image-storage path without disturbing unrelated approved services.
5. Determine whether an approved platform mechanism can deliver optional on-device model artifacts to the user's device. Do not provision a custom photo-storage bucket or image-inference service.
6. Compare model-free native processing with lightweight and optional on-device model architectures. Cloud/server image inference is out of scope and must not be evaluated as a product fallback.
7. Evaluate native OpenCV and ML Kit replacements.
8. Map every existing engine to its feature dependencies.
9. Decide which models should remain, become optional or be removed.
10. Preserve original files outside the application before removal.
11. Create replacement functionality before removing a model dependency.
12. Verify the resulting release APK size.

### Expected outcome

A final architecture that avoids a 700+ MB base APK and does not create broken enhancement modes.

The preferred base APK target is 150 MB or less.

The user prefers removing the currently bundled large models when a reliable alternative is available.

Do not make an empty-model APK and call it complete.

## WP3 — COMPETITOR RESEARCH AND REVERSE-ENGINEERED PRODUCT SPECIFICATION

**Objective:** Translate publicly observable CapCut, Remini and Vmake capabilities into ClarityBoost's independent product architecture.

Required work:

1. Research all relevant publicly available capabilities.
2. Build a detailed comparison matrix.
3. Identify expected inputs and outputs.
4. Study observable image transformations.
5. Study automatic enhancement sequences.
6. Analyse portrait and face-restoration requirements.
7. Analyse super-resolution.
8. Analyse noise reduction and artifact removal.
9. Analyse old-photo restoration.
10. Analyse image-import and export behaviour.
11. Analyse before-and-after presentation.
12. Identify user interactions and error handling.
13. Design the ClarityBoost feature architecture.
14. Map all fourteen features to their intended engines.
15. Define measurable acceptance tests.

Research must distinguish confirmed capabilities from assumptions.

### Expected outcome

A complete reverse-engineering specification that REA and Antigravity can use for implementation.

## WP4 — COMPLETE FOURTEEN-FEATURE IMPLEMENTATION

**Objective:** Implement all fourteen canonical enhancement modes.

This package must address every unfinished or prototype feature.

Required components include:

- Enhancement engine interfaces.
- Feature registry.
- Algorithm selection.
- Scene-adaptive processing.
- Local model resolution, where required; any optional model artifacts must be installed on the device before local inference.
- Stage execution.
- Image-processing utilities.
- Resolution management.
- Memory safeguards.
- Cancellation.
- Progress reporting.
- Output generation.
- Feature-specific verification.

### No-fake-feature requirement

If a feature is unfinished, report it honestly.

If an AI-labelled mode depends on a neural model that is not installed or cannot execute locally, it must not silently execute an unrelated classical filter and pretend to have completed AI reconstruction.

Implement the remaining capabilities with the best suitable combination of native computer vision and smaller, optional on-device model packs. Remote inference, cloud image processing and image-upload fallbacks are prohibited.

### Expected outcome

Fourteen independently selectable and genuinely functioning enhancement modes.

## WP5 — COMPLETE USER-FACING APPLICATION AND BACKEND WORKFLOW

**Objective:** Ensure the actual customer-facing Android app works from beginning to end.

Implement and verify:

### Image ingestion

- Gallery selection.
- Android photo picker.
- Content URI support.
- EXIF rotation.
- Image validation.
- Large image handling.
- Temporary input staging in memory or app-private cache only when necessary for the active job; clean it on every terminal path.
- Preserve the original without overwriting it, but do not retain a persistent duplicate inside ClarityBoost.

### Enhancement controls

- Feature selection.
- Processing parameters where appropriate.
- Processing progress.
- Cancellation.
- Failure handling.
- Duplicate-job prevention.
- Metadata-only job history (feature, timestamp, duration and status); no image bytes, thumbnails, persistent source/output URIs or recoverable photo copies.

### Output handling

- Original and enhanced comparison.
- Before-and-after slider.
- Zoom and inspect.
- Full-resolution output.
- Save directly to the user's Gallery and verify the saved item.
- Share or open the Gallery item using its MediaStore URI.
- Reprocess only from the user's Gallery/current session; do not keep an app-managed output copy.
- Delete an exported Gallery item only after an explicit user request and through the supported Android MediaStore/user-consent flow; never delete it automatically.

### Backend integration

Inspect and complete existing functionality for:

- Firebase Authentication.
- User profiles.
- Cloud Firestore only for necessary non-image account/profile/entitlement metadata.
- Do not use Firebase Storage or another cloud bucket for user photographs, enhanced outputs, thumbnails, face crops, masks or image history; do not create a user-media storage backend.
- Crash reporting and analytics with sanitized non-image diagnostics only; never attach images, image-derived data or sensitive image metadata.
- Notifications without image content, thumbnails or private image URIs.
- User preferences.
- Backend request handling only for non-image services such as account/session operations, purchases/entitlements, ads or non-image configuration.

Only add or modify non-image backend services when the actual product requires them. Backend services must remain separate from the local enhancement pipeline and must not upload, process or persist user photographs.

### Actual acceptance test

The user must select an actual photograph through the Android app.

The application must then execute the production on-device processing route and save the resulting image directly to the user's Gallery. Verify that the app did not upload image content and that temporary app-private media is cleaned after completion.

A direct unit test of an enhancement class is not sufficient.

## WP6 — CRASH PREVENTION, SECURITY AND PRODUCTION RELIABILITY

**Objective:** Resolve application closing, freezing, ANRs, broken navigation and lifecycle failures.

Audit and implement:

- Main-thread isolation.
- Coroutine cancellation.
- WorkManager durability.
- Foreground notifications.
- Process-death handling.
- Activity recreation.
- Screen rotation.
- Backgrounding and foregrounding.
- Native memory ownership.
- Bitmap cleanup.
- File cleanup.
- Room transaction safety.
- Network timeouts and retry policies for non-image services or approved model-artifact delivery only; never implement network retries for user-photo uploads or remote image inference.
- Duplicate requests.
- Corrupted output prevention.
- Low-memory handling.
- Thermal-aware throttling.
- Error logging and diagnostics.

The application must not become unresponsive during enhancement.

It must recover sensibly after cancellation or a failed job.

Test repeated enhancement jobs rather than only one successful request.

## WP7 — VISUAL QUALITY, IDENTITY PRESERVATION AND REFERENCE VALIDATION

**Objective:** Establish that enhanced images genuinely resemble the desired professional outputs.

This package must use the approved reference image set.

Evaluate:

1. Close-up portrait restoration.
2. Eye detail and iris clarity.
3. Natural skin detail.
4. Hair strands.
5. Expression preservation.
6. Facial geometry.
7. Background preservation.
8. Colour accuracy.
9. Old-photo restoration.
10. Motion deblurring.
11. Noise reduction.
12. UHD upscaling.
13. Scratch repair.
14. Low-light recovery.

Use quantitative measures where appropriate:

- PSNR.
- SSIM.
- LPIPS or another suitable perceptual metric.
- Sharpness measures.
- Noise measurements.
- Edge preservation.
- Face-landmark consistency.
- Identity similarity where valid and responsibly evaluated.
- Resolution and dimension checks.
- Background difference measurements.

No single metric proves that an image looks professionally enhanced.

For actual photographs without ground-truth images, use carefully controlled visual evaluation as well.

### Visual acceptance

For every important feature, save:

- Original input.
- Actual app-generated output.
- Side-by-side comparison.
- Output dimensions.
- Processing duration.
- Processing configuration.
- Relevant metrics.
- Device information.
- Any visible limitation.

Do not submit a reference-generated image as an application result.

## WP8 — PERFORMANCE AND DEVICE OPTIMIZATION

**Objective:** Make ClarityBoost responsive and practical on real Android phones.

The user expects standard image-enhancement tasks to complete within approximately one minute.

This should be an engineering target, not a fabricated guarantee.

Target:

- Approximately 60 seconds or less for the defined standard workload on supported target devices.
- Responsive UI during processing.
- No unnecessary CPU or memory consumption.
- No repeated model loading where avoidable.
- Controlled resolution and tiling.
- Bounded intermediate memory.
- Efficient image encoding.
- Correct device capability detection.
- Appropriate thermal control.

### Required tests

Use the same canonical emulator for early regression testing.

Also obtain genuine physical-device validation before making real-device performance claims.

Measure:

- Input resolution.
- Processing resolution.
- Engine execution time.
- Model initialisation time, when applicable.
- Image-analysis time.
- Output encoding time.
- Total end-to-end time.
- Peak PSS/RSS where available.
- Java heap.
- Native heap.
- Temperature and throttling indicators where available.

Do not project emulator timings onto physical hardware.

## WP9 — MONETIZATION, FINAL PRODUCT ACCEPTANCE AND RELEASE

**Objective:** Complete the professional application and make it ready for distribution and monetization.

Monetization must be introduced only after the core application has been reliably validated.

### A. User accounts

Test:

- Sign-up.
- Sign-in.
- Sign-out.
- Password reset.
- Google sign-in, if supported.
- Session persistence.
- Profile loading.
- Profile updates.
- Authentication errors.
- Account deletion where required.
- Offline account-state handling.

### B. Subscription and payment system

Inspect the existing billing implementation.

Complete:

- Google Play Billing.
- Subscription products.
- One-time purchases if appropriate.
- Subscription status.
- Purchase acknowledgement.
- Purchase restoration.
- Server-side verification where required.
- Expiration handling.
- Cancellation handling.
- Billing failure handling.
- Entitlement protection.
- Credit systems, if present.
- Free-tier limits.
- Premium feature restrictions.

Never deduct credits for a failed enhancement job.

### C. Advertisements

Inspect existing AdMob integration.

Complete:

- Correct production App ID.
- Production banner configuration.
- Interstitial rules.
- Rewarded-ad flow.
- User-consent requirements.
- Test versus production IDs.
- Ad failure handling.
- Frequency control.

Never use test advertisement IDs in a production release.

### D. App product quality

Finish:

- Onboarding.
- Home screen.
- Enhancement mode navigation.
- Loading indicators.
- Empty states.
- Error messages.
- Notifications.
- Settings.
- Privacy policy.
- Terms and conditions.
- Contact/support.
- Third-party licences.
- Account management.
- App update flow.
- Play Store requirements.

### E. Release acceptance

Verify:

- Release build.
- APK/AAB size.
- Release manifest.
- Signing configuration.
- ProGuard/R8.
- Permissions.
- Firebase configuration.
- Crash logging.
- Billing behaviour.
- Privacy compliance.
- Device compatibility.
- Actual image outputs.
- Application installation and launch.

### Final goal

ClarityBoost must be a complete application, not just an image-processing demonstration.

The project is not complete until both the enhancement functionality and the surrounding customer-facing product are working.

---

# PART 11 — REFERENCE IMAGES: IMPORTANT PERMANENT INSTRUCTIONS

The reference images have a specific role in our project.

They must help REA and Antigravity understand the visual quality expected from ClarityBoost.

However, the reference images must not be confused with actual input photographs or actual application-generated outputs.

## 11.1 Competitor research references

The user has a newer image containing three competitor reference cards:

1. CapCut.
2. Remini.
3. Vmake.

Use this image as a visual guide to the competitor categories.

It is not proof of their proprietary internal algorithms.

The research should be based on publicly observable product behaviour and reliable public information.

## 11.2 Portrait-quality reference set

The user has a newer set of portrait-quality references that is preferred over the older general reference set.

Use the following roles:

**Reference 1 — New ultra-detailed close-up portrait**

The image showing a woman's close-up face, with detailed eyes, freckles, natural skin texture and clear facial features.

Purpose:

- Face-restoration quality.
- Close-up detail.
- Natural skin texture.
- Facial proportions.
- Eye clarity.
- Fine hair and skin details.

**Reference 2 — New close-up eye and skin-detail image**

The tightly cropped eye and surrounding skin image.

Purpose:

- Iris details.
- Pupil definition.
- Eyelashes.
- Eyebrow strands.
- Natural skin pores.
- Fine texture.
- Detail-quality inspection.

The older reference file known as:

`skin_detail_reference_november10.jpg`

must also be preserved as an additional detail-quality reference.

Do not transfer this reference person's identity or facial features onto another person.

**Reference 3 — New before-and-after restoration target**

The old-photograph versus restored-portrait comparison.

Purpose:

- Old-photo restoration.
- Surface damage recovery.
- Tonal restoration.
- Natural facial reconstruction.
- Before-and-after comparison.

The corresponding documented reference filename is:

`before_after_restoration_target_november10.jpg`

It must be treated as a quality target board, not as a photograph to feed directly into the normal image-enhancement input pipeline.

**Reference 4 — Older low-quality male portrait**

This is the blurry, low-resolution male portrait previously supplied as the final image in the reference group.

Purpose:

- It is the actual test input.
- The application must process this image.
- REA and Antigravity must examine its original resolution, blur, compression damage and facial details.
- They must produce a genuine application-generated result that aims for the quality communicated by references 1, 2 and 3.

It is not a replacement facial identity reference.

Do not copy the appearance or identity of the women in references 1 and 2 onto this man's face.

The original man's identity and facial expression must remain recognisable.

The user must preserve the original male test image and should give it a clearly identified filename when transferring it to the project, for example:

`male_low_quality_test_input_v1.jpg`

Use its actual source filename if it already exists.

Do not overwrite the original test asset.

## 11.3 Additional original test images

Preserve the historically used files:

- `closeup_portrait.jpeg`
- `portrait_source_november10.jpg`
- `skin_detail_reference_november10.jpg`
- `before_after_restoration_target_november10.jpg`

Their previous documented roles are:

| Image | Role |
|---|---|
| `closeup_portrait.jpeg` | Genuine face-restoration test input |
| `portrait_source_november10.jpg` | Real portrait input and controlled testing |
| `skin_detail_reference_november10.jpg` | Skin-detail quality reference |
| `before_after_restoration_target_november10.jpg` | Old-photo restoration visual target |

Inspect their actual content before reusing them.

Do not assume that a file exists just because its name appears in an earlier report.

## 11.4 Exactly when images should be provided

Use reference images when:

- Designing the face-restoration engine.
- Working on portrait enhancement.
- Creating the visual quality benchmark.
- Implementing old-photo restoration.
- Validating skin and eye detail.
- Comparing actual application outputs with intended quality.
- Preparing final visual acceptance tests.

Do not unnecessarily attach these images during:

- Gradle recovery.
- Model-pack security work.
- HTTP download tests.
- Firebase configuration.
- Billing integration.
- Manifest corrections.
- General backend implementation.

For those tasks, source code, logs and architecture documents are more useful.

## 11.5 Exact image order for REA and Antigravity

When conducting the portrait restoration experiment, give REA and Antigravity the images in exactly this order:

1. New close-up portrait — desired overall restoration quality.
2. New eye/skin-detail reference — desired micro-detail quality.
3. New before-and-after restoration target — desired restoration outcome.
4. Older male low-quality portrait — actual image to process.

Explicitly explain that:

**Images 1, 2 and 3 are output-quality references. Image 4 is the real input photograph.**

Do not let REA use reference 1 or 2 as the actual male input.

Do not substitute a generated target image for the real application output.

## 11.6 Reference image generation

When the project reaches the visual quality phase, the new ChatGPT should help create additional controlled visual reference images where useful.

The reference set should eventually include:

- Close-up natural portrait.
- Severe facial blur.
- Low-resolution portrait.
- Skin and eye detail.
- Old damaged photograph.
- Scratched photograph.
- Grayscale photograph.
- Underexposed photograph.
- High-compression photograph.
- Landscape or outdoor photograph.
- Detailed scenery.
- Human portrait with a complex background.
- Product photograph.

For every reference image:

- Define its intended feature.
- Define whether it is an input or output reference.
- Preserve a copy of the original.
- Record its dimensions.
- Record the file format.
- Record the applicable evaluation criteria.

Do not generate reference images merely to make implementation reports look convincing.

They must be used to assess genuine processing behaviour.

---

# PART 12 — HOW TO WRITE FUTURE ANTIGRAVITY + REA MASTER PROMPTS

This is a permanent instruction for the new ChatGPT.

The user expects detailed implementation prompts similar to the previous engineering directives.

Do not provide vague instructions like:

"Improve image quality and fix bugs."

Every prompt must be an actionable engineering specification.

## 12.1 Required prompt structure

Each implementation prompt must contain:

1. Project identification.
2. Work package number.
3. Exact objective.
4. Current verified engineering state.
5. Previous package completion boundary.
6. Governing Charter.
7. Runtime Guide.
8. Relevant files to inspect.
9. Existing functionality to preserve.
10. Known defects.
11. Root-cause investigation requirements.
12. Proposed technical architecture.
13. Required source changes.
14. Required replacement or new components.
15. Security requirements.
16. Memory and performance safeguards.
17. Testing requirements.
18. Visual validation requirements where relevant.
19. Build and emulator instructions.
20. Progress-monitoring instructions.
21. Required reports and archives.
22. Objective acceptance criteria.
23. Explicit stop boundary.

## 12.2 Every prompt must demand actual implementation

Instruct Antigravity and REA to:

- Inspect the existing repository.
- Read the full relevant source.
- Use REA's available agents/tools intelligently.
- Perform focused reverse engineering.
- Identify the actual root cause.
- Plan the architecture.
- Modify the actual application.
- Run focused tests.
- Build the application.
- Install it on the existing canonical emulator.
- Execute the production route.
- Validate real outputs.
- Record errors.
- Produce an evidence-based report.

Do not permit it to finish after generating a plan or documentation.

## 12.3 Test everything that matters

For every new feature:

- Unit tests.
- Integration tests.
- Production pipeline tests.
- Android instrumentation tests.
- Cancellation tests.
- Memory tests.
- Real image input/output tests.
- Full application route tests wherever applicable.

Avoid unnecessary repetition of already passing tests.

Prioritise newly modified code and its dependent components.

## 12.4 Build execution policy

Each prompt must contain instructions to:

- Reuse the existing ADB server.
- Reuse the existing emulator.
- Reuse the configured SDK.
- Use the recovery build directory and caches.
- Run one Gradle command at a time.
- Monitor its meaningful progress.
- Diagnose a stalled task rather than starting another process.
- Stop and recover from genuine deadlocks or file-lock problems.
- Record the build output and exit status.

Do not create new emulators or ADB servers.

## 12.5 Honest acceptance

Every package must be given one of these statuses:

- **PASS:** Actual implementation and required verification completed.
- **CONDITIONAL PASS:** Core implementation completed, but a documented external dependency remains.
- **BLOCKED:** An essential dependency is unavailable.
- **FAIL:** A required implementation or verification remains unsuccessful.

A future package must not inherit a PASS merely because an earlier report contains one.

---

# PART 13 — PROFESSIONAL APPLICATION REQUIREMENTS

The application must work professionally beyond image enhancement.

## 13.1 Startup and loading

- No endless loading indicators.
- No permanently spinning profile screens.
- Clear initialization states.
- Useful error messages.
- Smooth navigation.
- Correct session restoration.

## 13.2 Authentication

Verify all account flows.

Ensure sign-out really clears the authenticated state.

Ensure users do not see another user's images or data.

## 13.3 Image selection and processing

A normal user should be able to:

1. Launch the application.
2. Select an image.
3. Choose an enhancement feature.
4. Start processing.
5. Observe genuine progress.
6. Cancel when necessary.
7. Receive a clear success or failure result.
8. Compare before and after.
9. Save the processed image.

## 13.4 History and storage

Provide, if useful, a lightweight metadata-only task history containing non-image details such as feature name, timestamp, duration and final status. Do not retain image thumbnails, face crops, source/output image bytes, long-lived content URIs or recoverable image copies in Room, databases, app-private folders or cloud services.

The user's Gallery is the durable destination for completed outputs. ClarityBoost must not maintain a separate persistent generated-output library.

Do not expose temporary files as finished outputs.

Do not overwrite the original image.

Do not leave partially encoded or corrupted images in the Gallery.

Use temporary app-private cache only when required during an active job, exclude it from backup and clean it after success, failure or cancellation. Recover and delete stale temporary media after process death or the next launch.

The user may view, share or reprocess a saved image from the Gallery. Any deletion of a Gallery export must be an explicit user action through the supported Android media-access flow.

## 13.5 Billing and monetization

Ensure payment state and premium entitlement are handled reliably.

No payment or credit should be deducted for failed processing.

Ensure purchase restoration and account entitlement checks work.

## 13.6 Security

Keep production networking secure.

Do not hardcode private keys.

Do not upload user photographs or any image-derived content under the current product architecture, even when a consent dialog is proposed. A change requires a formal owner-approved amendment to the on-device Charter.

Do not retain user photographs in cloud storage, app-managed persistent storage, analytics, crash reports or backups.

Do not place large model files or temporary image data in Android cloud backup or device-transfer backup unintentionally.

---

# PART 14 — PERFORMANCE REQUIREMENTS

The user wants image enhancement to complete in approximately one minute.

This must be treated as a measurable engineering goal.

## 14.1 Target workload

Define a standard benchmark photograph, preferably a typical phone photograph around 1080p.

Measure the complete user-facing job, not just the neural model call.

Include:

- Image ingestion.
- Image decoding.
- Scene analysis.
- Feature planning.
- Actual enhancement.
- Output reconstruction.
- Encoding.
- Saving.
- UI result delivery.

## 14.2 Performance objectives

- Standard supported workload: approximately 60 seconds or less.
- No main-thread image processing.
- No blocking initialisation.
- No uncontrolled concurrent neural sessions.
- No unnecessary full-resolution intermediate copies.
- No repeated expensive image decoding.
- No repeated model extraction for every photograph.
- Efficient output encoding.
- Bounded memory.
- Appropriate cancellation.
- Clear progress updates.

Do not sacrifice visual quality to meet a time target without documenting the trade-off.

Provide appropriate quality levels if the device is not capable of the highest setting.

## 14.3 Actual device validation

The x86_64 emulator is useful for regression testing.

It is not a substitute for a physical Android phone.

Before final acceptance, test the same installed application on the user's real device.

Record actual processing time and visual quality.

---

# PART 15 — FINAL QUALITY ACCEPTANCE GATES

The application must pass all of the following before being declared complete.

### Gate 1 — Architecture

Existing project architecture is preserved or improvements are documented.

### Gate 2 — APK size

The release APK/AAB is measured and the chosen delivery strategy is documented.

The target remains approximately 150 MB or less for the base application.

### Gate 3 — Fourteen features

All fourteen features have real working implementations.

No fake modes or silent fallbacks.

### Gate 4 — User workflow

The actual Android application handles gallery selection, enhancement, progress, results and export.

### Gate 5 — Image quality

Actual application outputs show meaningful improvement on the agreed test images.

Facial identity and expression remain recognisable.

### Gate 6 — Stability

No reproducible crashes, native leaks, endless loading, deadlocks or ANRs across the defined regression suite.

### Gate 7 — Performance

The standard workload meets the approximately one-minute target on supported test hardware, with documented device and image specifications.

### Gate 8 — Security and privacy

Authentication, networking and data handling satisfy the agreed security requirements. The app proves that all image processing is local, no user-image or image-derived data is transmitted, no persistent duplicate image is retained by ClarityBoost, temporary media is cleaned and backups exclude transient media.

### Gate 9 — Backend

The actual non-image authentication, account, purchase/entitlement, advertisement, notification and other approved backend-dependent functions work. No backend function may process or store user photographs or image-derived data.

### Gate 10 — Monetization

Billing, subscriptions, ads, entitlements and purchase restoration work.

### Gate 11 — Release

A verified release build can be installed and used successfully.

### Gate 12 — Manual acceptance

The user personally tests the final APK on their phone.

No final production-ready claim should be made before this acceptance.

---

# PART 16 — HOW YOU SHOULD PROCEED IN THE NEW CHAT

Do not immediately generate WP2B without examining the user's pasted files and documents.

Follow this sequence.

## Step 1 — Establish the current state

Read this complete handoff.

Then review all the reports, source files and images the user supplies.

The most important checkpoint is WP2A.2.

## Step 2 — Reconcile actual implementation

Inspect the actual source code and compare it with the previous WP2A.2 reports.

Determine:

- What is genuinely implemented.
- What is only documented.
- What is incomplete.
- What remains technically blocked.
- Whether there are any additional defects.
- Whether the model strategy has to change.

## Step 3 — Make the model-removal decision

The user strongly prefers removing the oversized bundled models if doing so can produce a smaller, genuinely working application.

Investigate the options and recommend a technically defensible approach.

Be clear about what image-quality capabilities would be lost if the current models were removed and what replacement would be required.

## Step 4 — Generate the next implementation prompt

The next prompt should normally address WP2B.

However, if source inspection discovers an unresolved critical defect that prevents safe continuation, correct it first or include it in a tightly scoped prerequisite.

The next prompt must make Antigravity and REA continue from WP2A.2 rather than redoing all completed WP2A.2 tasks.

## Step 5 — Review the implementation

When the user supplies Antigravity's and REA's responses:

- Examine every relevant file.
- Reconcile the reports.
- Check source-level evidence.
- Check the test results.
- Identify any gaps.
- Generate the next prompt.

Do not blindly accept an unconditional PASS.

## Step 6 — Continue until product completion

Continue through WP2B, WP3, WP4, WP5, WP6, WP7, WP8 and WP9.

Do not stop merely because all fourteen modes appear in the application interface.

Complete the real workflow, backend, stability, visual validation, performance and monetization requirements.

---

# PART 17 — COMMUNICATION EXPECTATIONS

The user is an AIML engineering student and is actively working with Antigravity, REA, Android Studio, the emulator and the actual application.

Keep instructions professional, precise and actionable.

When providing a new Antigravity + REA prompt:

- Give a clear work-package name.
- Explain which files and documents to provide.
- State whether reference images are needed.
- Specify their exact order when images are required.
- Provide the complete master prompt.
- Explain the expected output and acceptance criteria.
- Identify what should not be repeated from earlier packages.

Do not overload the user with irrelevant explanations.

When explaining an engineering issue, explain it in understandable language without sacrificing technical accuracy.

Do not claim work has been executed on the local machine when it has only been specified in a prompt.

Do not claim the final APK is available unless a real build artifact has been generated and verified.

Do not promise background processing or future delivery outside the current work.

---

# PART 18 — THE NON-NEGOTIABLE FINAL PRODUCT GOAL

The project must finish with a genuine, complete ClarityBoost AI Studio application.

It must provide:

1. Professional Android UI.
2. Reliable sign-up, sign-in and sign-out.
3. Correct user profile functionality.
4. Smooth gallery image selection.
5. Fourteen working image-enhancement modes.
6. Genuine processing for every advertised mode.
7. Visibly enhanced photographs.
8. Natural close-up face-restoration output.
9. Identity-preserving portrait enhancement.
10. Real upscaling.
11. Real noise reduction.
12. Genuine motion deblurring.
13. Old-photo restoration.
14. Colorization.
15. Scratch and damage repair.
16. Background enhancement.
17. Portrait beautification.
18. Colour and lighting correction.
19. JPEG artifact removal.
20. Smart sharpening.
21. Accurate before-and-after comparisons.
22. Reliable saving and sharing.
23. Stable WorkManager processing.
24. Crash and memory safeguards.
25. Performance close to one minute for supported standard workloads.
26. Proper non-image backend functionality where required for accounts, entitlements, billing, advertisements or notifications; no image-processing or user-photo storage backend.
27. Subscription and billing functionality with appropriate non-image verification.
28. Advertising integration where appropriate.
29. Complete privacy and security handling.
30. A verified release build suitable for real users.

The primary objective is not to produce impressive reports.

It is to produce an application that the user can install on their own phone, select an actual image, enhance it, receive an excellent output and confidently use every advertised feature.

**Do not sacrifice functionality for APK size. Do not sacrifice image quality for a superficial benchmark. Do not sacrifice stability for additional features. Do not mark unfinished work as completed.**

The user is willing to change the implementation architecture, replace or remove models, and use a model-free or hybrid on-device approach when necessary. Any hybrid approach must keep every image-processing stage on the user's device; optional model delivery may deliver model artifacts to the device but may not receive user photographs.

Do not propose cloud image inference, remote enhancement or cloud photo storage as alternatives. Keep necessary non-image account, entitlement, advertising and billing services separate from image processing.

Choose the on-device approach that results in the best practical product while preserving privacy, natural image quality, stability and the measured package-size target.

---

# PART 19 — INITIAL RESPONSE REQUIRED FROM THE NEW CHATGPT

After reading this handoff, acknowledge the project context and establish these points:

1. The project is continuing from WP2A.2.
2. WP2A.2 is the last package reported complete.
3. WP2B is the next planned package, subject to source inspection.
4. The user prefers reducing the base APK to approximately 150 MB or less.
5. Large model files may be removed if reliable replacement functionality is implemented.
6. All fourteen enhancement features must work genuinely.
7. Actual installed-app testing is mandatory.
8. The existing emulator and ADB server must be reused.
9. Reference images have distinct input and output-reference roles.
10. The final goal includes complete application functionality and monetization.

Then review the additional material being pasted by the user.

Do not start WP3 or later work before resolving the appropriate model and architecture decisions.

**Your first engineering deliverable in the new chat must be an evidence-based continuation assessment and the next complete Antigravity + REA master implementation prompt.**

The project continues until the actual installed ClarityBoost application satisfies the complete product acceptance requirements described above.

**END OF MASTER PROJECT HANDOFF**