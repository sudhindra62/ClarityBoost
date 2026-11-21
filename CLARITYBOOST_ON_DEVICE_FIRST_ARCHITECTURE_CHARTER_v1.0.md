# CLARITYBOOST AI STUDIO
# ON-DEVICE-FIRST PROCESSING, ZERO-MEDIA-RETENTION & ADAPTIVE QUALITY ARCHITECTURE

**Document type:** Mandatory Product Architecture Addendum  
**Version:** 1.0  
**Owner's product decision:** On-device processing is the default and required architecture  
**Applies to:** Every enhancement mode, image workflow, REA research task, Antigravity implementation, QA plan and release decision  
**Project:** ClarityBoost AI Studio (Android application; current package `com.clarityboost.app`)

---

## 1. Purpose and authority

This document records a non-negotiable product decision for ClarityBoost AI Studio:

> **The user's own phone performs the image-enhancement work. The original image is not uploaded to ClarityBoost servers or a cloud inference service. The finished image is saved directly to the user's device gallery. ClarityBoost does not retain a second, persistent copy of the user's original or enhanced image inside app-private storage, a ClarityBoost database, or a ClarityBoost-operated cloud-storage system.**

This is the product's defining architecture, not an optional optimization. All future reverse-engineering, feature design, model selection, performance work, privacy decisions, monetization plans and acceptance tests must respect it.

Treat this file as a mandatory addendum to `CLARITYBOOST_MASTER_PROJECT_CHARTER_v1.1.md`. It does not silently rewrite the original Charter or historical reports. If a previous report, proposal or prompt suggests cloud image upload, server-side enhancement, cloud image history, or persistent ClarityBoost media storage, this addendum records the owner's later and more specific decision: **do not implement those paths**. Flag any conflict and update the governing documentation through a reviewed amendment.

The existing WP2A, WP2A.1 and WP2A.2 reports remain historical engineering evidence. Their claims must still be checked against the actual repository and reproducible tests. Their model-delivery and CDN discussions must not be interpreted as permission to upload user photographs or use cloud inference.

## 2. Non-negotiable product invariants

1. **Local inference:** All image decoding, analysis, enhancement, restoration, denoising, sharpening, deblurring, color correction, upscaling, encoding and export run on the user's device.
2. **No image upload:** Do not send original images, intermediate image data, face crops, masks, thumbnails, enhanced outputs or image-derived embeddings to ClarityBoost servers, Firebase Storage, a CDN, analytics, crash reports, REA, Antigravity, or third-party inference APIs.
3. **No cloud inference fallback:** If local processing cannot run, report the exact limitation. Never silently upload the image or route it to a remote service.
4. **Gallery is the user's durable destination:** Save the finished result to the device's shared photo library, preferably in `Pictures/ClarityBoost` or the appropriate image collection, and make it visible to the user's Gallery/Photos app.
5. **No persistent in-app media library:** Do not keep duplicate original/output images in `filesDir`, databases, Room, SharedPreferences, app history folders, cloud backups or an app-managed gallery after a successful export.
6. **Transient processing data is allowed only when necessary:** Decode buffers, `Bitmap`/`Mat` objects, tile buffers and short-lived temporary cache files may be needed to process large images safely. They must be bounded, app-private, excluded from backup, not exposed to other apps, and deleted/recycled/released after success, failure or cancellation. This is temporary working space, not user-media storage.
7. **No custom image-storage backend:** Do not provision Firebase Storage, S3, a custom CDN or another service to store users' photos or outputs. Do not add a server merely to perform image enhancement.
8. **Offline enhancement:** Core enhancement must work with the device in airplane mode after the app and any selected on-device model assets are installed. Internet access may be used for separately disclosed functions such as loading advertisements or optional account/purchase operations, but never as a dependency for image processing.
9. **Device-adaptive quality:** Select a processing profile using measured device capability, current memory headroom, thermal state, input dimensions and workload—not the device's price, brand prestige or marketing tier.
10. **Honest output:** Never claim a quality tier, resolution, detail recovery, successful save or completion unless the pipeline actually produced and verified it.
11. **Identity preservation:** Preserve the source subject's identity, face shape, facial proportions, expression, gaze, skin tone, age appearance, hairline and other identity-defining features. Reference images define quality only; they do not authorize transferring another person's identity or features.
12. **User control:** The user can cancel processing. A cancelled or failed job must not leave partial gallery files, leaked native allocations, orphaned temporary media or a false success state.

## 3. Clarify what “no storage cost” means

The target is **zero ClarityBoost-operated cloud storage or image-processing infrastructure cost** and **no persistent duplicate media library maintained by the app**. The user's own phone necessarily uses some local resources while processing and saving a photograph.

A practical Android image pipeline cannot promise literally zero local storage or zero memory use. Large photographs often require decode buffers, working buffers, tiles and an encoded output stream. Some operations may require a temporary app-private cache file to avoid exhausting RAM. Therefore:

- Prefer streaming, tiled processing and bounded RAM buffers.
- Use short-lived files in the app cache only when required by memory-safe processing or codec constraints.
- Never use `filesDir` as a permanent image-history directory.
- Clean up temporary files on every exit path and run startup reconciliation to remove stale files after process death.
- Do not back up temporary image data.
- After export, retain only non-image application state that is genuinely needed (for example preferences, feature settings and non-sensitive job metadata). The default history must not contain a recoverable copy of the image.
- If the user explicitly chooses “Save to ClarityBoost history” in a future design, treat it as a separate opt-in feature requiring a clear explanation. It is not part of the default product architecture and must not silently be enabled.

The user's gallery copy is deliberately retained because the user owns it. The app must not delete the gallery export after saving.

## 4. Canonical end-to-end image workflow

Implement one real, observable pipeline shared by all 14 enhancement modes. Feature modes may select different stages, but must use the same safe ingestion, execution, cancellation, export and cleanup framework.

### Stage 1 — Select an image

- Use Android Photo Picker (`ActivityResultContracts.PickVisualMedia`) or the appropriate Storage Access Framework contract so the user grants access to the chosen image rather than granting broad library access unnecessarily.
- Preserve the returned `content://` URI and use `ContentResolver` to read it. Do not assume that the URI is a raw filesystem path.
- Request only the permissions required by the actual API level and workflow. Audit existing manifest permissions; remove obsolete broad storage permissions when no longer needed, without breaking supported older Android versions.
- Validate MIME type, dimensions, byte length, orientation metadata and decoder support before processing.
- Handle rotation and mirrored EXIF orientation correctly. Preserve color profile / color-space behavior where supported.
- Reject unsupported or corrupt input with an actionable error; never show fake progress or a success preview for an unprocessed source.

### Stage 2 — Inspect and plan locally

- Read image metadata and make a low-memory analysis pass where possible.
- Detect faces, blur, noise, low light, compression artifacts, dynamic range and image dimensions on-device.
- Build a feature-specific `EnhancementPlan` with explicit stages and selected processing profile.
- Record the selected engine for every stage: native classical CV, on-device neural model, or codec/format operation. Do not label a classical filter as neural AI.
- Avoid storing face crops, face embeddings or image-derived personal information beyond the current job's memory lifetime.

### Stage 3 — Build a device capability profile

Profile the actual runtime device. Do not infer capability from price (for example, “₹10,000 phone” or “iPhone”) or a hard-coded brand list.

Measure or query, as appropriate:

- Available RAM and app memory headroom, not just total installed RAM.
- CPU core count and supported instruction paths where safely discoverable.
- Supported Android version, ABI and native-library compatibility.
- Android Performance Class or other relevant platform capability indicators where available; treat missing values as unknown, not low quality.
- GPU / NNAPI / accelerator availability only after verifying that the selected operation and runtime delegate are supported and stable on that device.
- Recent measured latency for representative local operations, if a short calibration is safe and does not create a poor first-run experience.
- Current thermal status, battery constraints where relevant, and device load.
- Input resolution, image complexity, face count and expected peak working-set size.

The profile must be recalculated or adjusted when memory pressure or thermal conditions change. Do not assume a high-end device always has an available accelerator or adequate free RAM.

### Stage 4 — Choose an adaptive processing profile

Use capability-based profiles with measured limits. The names below are proposed labels; final thresholds must be established by benchmarks on representative physical devices.

| Profile | Intended device condition | Initial output target | Processing strategy |
|---|---|---|---|
| **Essential** | Low-memory / entry-level devices | 720p-class output where technically feasible | Native lightweight algorithms, conservative buffers, small tiles, reduced concurrency, no expensive multi-pass stages |
| **Balanced** | Mainstream devices with adequate headroom | Up to 1080p | Efficient multi-stage native processing; use a validated small on-device model only when memory and latency permit |
| **Advanced** | High-capability devices with sustained headroom | Up to 2K | Larger tiles or higher-quality model profile, stronger detail recovery, controlled multi-stage processing |
| **Ultra** | Flagship-class runtime capability confirmed by measurement | Up to 4K | Highest validated local model/algorithm profile, tiled processing, bounded memory, thermal-aware scheduling |

Important interpretation rules:

- “720p minimum” is an output-dimension target, not a guarantee that a low-resolution source contains recoverable native 720p detail. Upscaling can create a larger pixel grid but cannot guarantee genuinely recovered information.
- Preserve the original resolution when it already exceeds the selected output target and processing at native dimensions is safe. Never downscale a good high-resolution original merely because the device is powerful enough to advertise a tier.
- A 2K or 4K output is allowed only when the engine actually generates it and the device has sufficient memory/thermal headroom. Do not enlarge dimensions and call the result “4K AI restoration” unless image-quality validation supports the claim.
- A low-end phone should still get the best safe local result available, with an output target around 720p where feasible. If even that would risk a crash or would require inventing unsupported detail, explain the limitation and offer a safe lower-cost processing option rather than crashing or silently degrading.
- An Android app cannot run on an iPhone. If iPhone support is later required, plan a separate iOS application with equivalent on-device architecture and device profiling; do not imply Android code automatically serves iOS.
- Device price, model name and brand must never be the sole selector. A thermal-throttled flagship can be slower than a cool mid-range device.

### Stage 5 — Execute locally and safely

- Keep all image processing off the Android main thread.
- Use the appropriate coroutine dispatcher and/or a managed background execution component. Choose WorkManager or a foreground execution path only after checking duration, lifecycle requirements and current Android foreground-service restrictions.
- Use bounded tile processing, streaming and per-stage memory budgets. Avoid full-resolution float tensors or multiple full-size copies unless measured memory proves safe.
- Run only the necessary stages for the selected enhancement mode. Avoid loading multiple large neural sessions simultaneously.
- Release every OpenCV `Mat`, tensor, native buffer, model session, file descriptor and intermediate `Bitmap` deterministically in `finally` / structured resource scopes.
- Support cooperative cancellation between tiles and stages. A cancelled job must stop promptly, unwind native work safely and release all resources.
- Monitor Android thermal status when available. If thermal pressure rises, lower concurrency, tile workload, model complexity or target resolution in a controlled way. Explain a material quality-tier change to the user; do not misreport the selected profile.
- Use a single-job or explicitly bounded concurrency policy. Do not allow multiple enhancement jobs to multiply peak memory without an admission-control decision.
- Use actual stage progress, not a timer or animation pretending work is occurring. Progress must advance only when measured work advances.
- No cloud inference, remote image API, server-side fallback or hidden upload is allowed.

### Stage 6 — Export directly to the user's gallery

- Write the completed encoded output to Android shared media storage using `MediaStore.Images` (or the suitable shared collection and version-specific API).
- On Android versions supporting it, create the destination item with `IS_PENDING = 1`, stream the final encoded image to its content URI, flush/close the stream, verify successful completion and then set `IS_PENDING = 0` so it becomes visible to other gallery applications.
- Use a clear filename and a user-visible location such as `Pictures/ClarityBoost` where supported.
- Do not first save a persistent output under app-private storage and then create a second gallery copy. Stream to the MediaStore destination when feasible.
- If a temporary intermediate file is unavoidable, use cache only, clean it immediately after publication, and verify no residual file remains.
- If export fails, delete the pending MediaStore row / partial destination and return a genuine failure state.
- Show “Saved to Gallery” only after the MediaStore write is complete and the output URI can be queried/opened successfully.
- Offer a direct “View”, “Share” or “Open in Gallery” action using the saved content URI. The user remains the owner of the saved item.

### Stage 7 — Clean up and prove non-retention

On success, failure, cancellation, navigation away, process restart and app relaunch:

- Close streams and file descriptors.
- Recycle/release all temporary bitmaps, Mats, tensors and native buffers.
- Delete the input staging file and intermediate outputs, if any.
- Delete temporary face crops, masks, thumbnails and previews.
- Remove stale job artifacts from cache on next launch if Android killed the process before cleanup.
- Keep only the MediaStore gallery output and non-image app preferences/metadata.
- Do not copy the photo into Room, SQLite, Firebase, cloud backups, logs, analytics events or crash attachments.
- Ensure logs contain job IDs, stage names, timings, sizes and error codes only—not image bytes, filesystem paths that expose private content, face crops, thumbnails or personal EXIF location metadata.

## 5. Privacy, network and storage boundaries

### Permitted network use (separate from enhancement)

Network access may be considered for:

- AdMob ad requests and consent flows.
- Google Play purchase/subscription operations.
- Optional account functions only if the owner later approves their necessity.
- Non-image application configuration or update checks, with clear privacy documentation.

These functions must be architecturally isolated from the image pipeline. The enhancement engine must continue to work offline. No ad, analytics, crash, authentication or payment SDK may receive image content, image thumbnails, face crops, image-derived embeddings or output files.

### Prohibited network use

- Uploading original or enhanced images.
- Cloud-based face restoration, image enhancement, image analysis or upscaling.
- Remote logging of image content or EXIF data.
- Sending image URLs or content URIs to remote services.
- Using a cloud history/gallery for generated images.
- Quietly switching to a remote API when local inference fails.

### App data and backups

- Exclude all processing cache, temporary media and model working directories from Android Auto Backup and device-transfer backup.
- Do not persist media in Room or other databases. If a job ledger is needed, persist only non-sensitive job state and avoid retaining source URIs beyond the permission/lifecycle needs.
- Keep the output in shared user media storage, not the app's private directory.
- Provide a “Clear temporary data” diagnostic action if useful, but normal cleanup must be automatic.

## 6. Fourteen enhancement modes must remain genuine and local

The canonical feature registry contains these IDs. Keep IDs stable unless a reviewed migration is necessary. Do not mark a mode production-ready merely because it appears in the UI.

1. `ai_auto_enhance` — local scene-adaptive analysis, tone, contrast and detail balancing.
2. `ai_face_restoration` — local face-region restoration with strict identity and geometry preservation.
3. `ai_uhd_upscaling` — local super-resolution/upscaling, with honest resolution and detail claims.
4. `ai_denoise` — local noise reduction while preserving edges, pores, hair and fine textures.
5. `ai_deblur` — local motion deblurring; distinguish motion blur from defocus blur and do not overclaim.
6. `old_photo_restoration` — local scratch/dust repair, fading correction, tone/color restoration and face handling.
7. `ai_colorization` — local grayscale colorization; explicitly unavailable until a genuine local implementation is integrated and validated.
8. `scratch_removal` — local defect detection and inpainting; explicitly unavailable until genuine implementation is validated.
9. `background_enhance` — local segmentation and controlled background enhancement without changing the subject.
10. `ai_beautify` — optional, user-controlled natural portrait refinement; preserve identity and skin texture, avoid plastic smoothing.
11. `color_correction` — local white balance, exposure and color correction.
12. `low_light_enhancement` — local shadow recovery, denoising and highlight protection.
13. `jpeg_artifact_removal` — local deblocking/de-ringing while retaining real texture and text edges.
14. `smart_sharpening` — local edge-aware sharpening without halos, ringing or noise amplification.

For each mode, declare its true engine and state (for example native classical CV, on-device neural, prototype, unavailable). No feature may require a ClarityBoost inference server. If a mode needs a neural model, the model must execute on the phone and be included in the device storage/package budget decision.

## 7. Model and APK strategy — mandatory WP2B decision gate

The owner wants a base application under 150 MB and has expressed a strong preference to remove the existing large model assets if that is the most practical route to a genuinely working product. However, model removal must be evidence-based and must not destroy functioning work prematurely.

REA and Antigravity must:

1. Inspect the actual repository, build variants, APK/AAB size breakdown, asset sizes, native libraries, model assets and code paths that load each model.
2. Map every model file to the features that depend on it and identify all code paths that would break if it were removed.
3. Benchmark current model-based output against the supplied reference targets and input photographs on actual Android devices. Do not rely only on existing reports.
4. Prototype model-free native CV pipelines and/or smaller quantized on-device models where appropriate. Keep all inference local.
5. Compare visual quality, identity preservation, runtime, RAM, thermal behavior, device compatibility and base APK size using the same inputs and output settings.
6. Evaluate Play-delivered optional on-device model packs only if needed. Any optional model remains stored and executed on the user's device; this is not cloud inference. Do not create a ClarityBoost-hosted user-image service or persistent media bucket.
7. Prefer the smallest implementation that passes the real visual and performance acceptance criteria. Do not preserve a 700+ MB APK simply because it currently builds; equally, do not remove a model if doing so makes a feature fake or unusable.
8. Before deleting or excluding any model, create and verify a source-control checkpoint, a file/hash inventory and a rollback plan. Remove assets only after the replacement implementation passes agreed tests.
9. Produce a truthful size ledger for debug APK, release APK, AAB/base module and any optional device-delivered model packs. Do not claim “under 150 MB” based on a partial artifact.
10. If the 14-feature quality goal cannot be met below 150 MB with a model-free base, present evidence-backed options (small on-device models, optional device-side downloads, reduced scope or staged features). Do not propose cloud inference as a workaround.

A model pack may occupy local storage on the user's device. This is distinct from ClarityBoost paying to store user photographs. The trade-off must be disclosed and measured.

## 8. Image quality and reference-image acceptance

Project Sources contains six **expected-output references** and two **real input test photographs**:

### Expected outputs — visual quality only

- `REF_01_Closeup_Portrait_Quality.png` — close-up portrait restoration target: eyes, face detail, skin texture, sharpness and natural realism.
- `REF_02_Closeup_Portrait_Quality.jpg` — additional close-up portrait target and detail consistency.
- `REF_03_Skin_Detail_Quality.png` — close-up face/skin-detail quality target.
- `REF_04_Skin_Detail_Quality.png` — macro eye, eyelashes, pores and skin texture target.
- `REF_05_Before_After_Restoration.png` — old-photo restoration visual target.
- `REF_06_Before_After_Restoration.png` — additional restoration comparison target.

### Real inputs — the images to process

- `TEST_01_Male_Low_Quality_Input.png`
- `TEST_02_Male_Low_Quality_Input.jpeg`

**Critical rule:** REF 01–06 are not input photos and are not identity donors. TEST 01–02 are the inputs. Run the same source image through the actual app pipeline and compare its output with the references for *quality characteristics only*. Preserve each test subject's original identity, facial proportions, expression, eye direction, skin tone and recognizable features. Never make a test subject resemble a person in a reference image.

For repeatable QA, retain a controlled copy of each output as a test artifact outside the user's app media workflow (for example, a developer test fixture or local QA export with the owner's consent). That QA artifact is not a production user-media retention feature.

Evaluate:

- Natural eye, iris, eyelash, eyebrow and hair detail without artificial patterns.
- Skin pores and realistic microtexture without waxy/synthetic smoothing.
- Face geometry, expression, gaze, skin tone and identity consistency.
- Edge blending between restored regions and untouched background.
- Noise, blur, compression artifacts, halos, ringing, oversharpening and color shifts.
- Resolution, file integrity, decodeability and gallery visibility.
- Before/after improvement that is visibly meaningful without inventing details that are not supported by the source.

Use paired reference metrics such as PSNR/SSIM only where true ground-truth pairs exist. For real-world photographs without ground truth, combine blind image-quality metrics, face/landmark consistency checks, artifact inspection and human visual review. A high sharpness score alone is not proof of better quality.

## 9. Performance, memory, thermal and stability targets

- Product target: approximately 60 seconds or less for standard supported photo workloads on devices assigned to the applicable profile. This is a target to measure, not a guarantee for every input or phone.
- Benchmark separately at 720p-class, 1080p, 2K and 4K workloads, and separately for entry, mainstream and high-capability physical devices.
- Record input dimensions, output dimensions, selected profile, total time, per-stage time, peak Java/native memory, cancellation latency, thermal state and battery impact.
- Use bounded queues and a single active heavy enhancement job unless a safe concurrency budget is proven.
- Do not allocate multiple full-resolution image copies or multiple heavyweight model sessions concurrently without a demonstrated memory budget.
- Detect low-memory conditions before allocation and return a clear, recoverable message rather than allowing an OOM crash.
- Monitor thermal pressure and adapt workload. Android thermal status can affect CPU/GPU throughput and should influence quality scheduling.
- The UI must remain responsive; progress must be tied to actual work; stop/cancel must work; app backgrounding and process death must not leave corrupt gallery exports or orphaned files.
- Never use `android:largeHeap="true"` as a substitute for bounded memory engineering. Audit whether it is truly needed.

## 10. QA acceptance gates — no paper passes

Every mode must pass all applicable gates before being marked production-ready:

**A. Source and architecture gate**
- Repository code inspected; actual engine path identified; no dead/mock path or misleading label.
- Processing runs locally; no image-related network requests exist.
- All resource ownership and cleanup paths audited.

**B. Automated test gate**
- Unit tests for algorithm math and input edge cases.
- Instrumentation tests for real Android URI ingestion, processing, cancellation and MediaStore export.
- Regression tests for orientation, color space, large dimensions, corrupted inputs, no-face images, multiple faces and low memory.
- Network inspection / offline test proving enhancement works with no network and no source/output image is transmitted.
- Cache/filesystem audit proving transient media is removed after all terminal job states.

**C. Visual quality gate**
- Process both `TEST_01` and `TEST_02` using the actual app's user-facing selection and Enhance flow.
- Save the result through the real gallery-export path.
- Compare the saved result (not only an internal preview or an emulator-generated bitmap) against REF 01–06 quality targets.
- Verify identity and expression preservation and inspect artifacts at 100% and close-up scale.
- Keep exact settings and output files for reproducibility.

**D. Physical-device gate**
- Test at least one low-cost/low-memory Android phone, one mainstream phone and one high-capability Android phone where available.
- Test with airplane mode enabled; image enhancement must still work.
- Test long workloads, low storage, memory pressure, thermal load, app backgrounding, cancellation and repeated runs.
- Confirm the output appears in the user's Gallery and remains accessible after app restart and uninstall/reinstall (where gallery storage is preserved).
- Confirm the app itself has no retained duplicate original/output image or stale temporary file.

**E. Release gate**
- Release build manifest and dependencies audited.
- Base APK/AAB size measured correctly against the 150 MB target.
- Privacy disclosures accurately describe local processing and any separate ad/purchase network traffic.
- No test-only cleartext configuration leaks into release.
- No secrets, debug switches, test ad IDs or development endpoints in production.

Automated tests, emulator tests, code inspection, visual comparison and manual phone testing are different evidence categories. Report each separately. Never claim that one substitutes for another.

## 11. Monetization compatible with local-first processing

The business model must preserve the no-cloud-image-processing invariant.

- For Android in-app advertising, investigate **Google AdMob / Google Mobile Ads SDK** rather than assuming that website AdSense code is the mobile-app integration. Follow current Google consent, ad-format, test-ad and policy requirements.
- Ads may require internet access and third-party SDK communication, but must never receive user photographs, face crops, image-derived embeddings or enhanced outputs.
- Keep ad loading isolated from the enhancement worker. If the user is offline or ads fail to load, enhancement must still work.
- Consider non-intrusive native/banner placements and opt-in rewarded ads at natural user-controlled points. Never interrupt an active enhancement or make a fake processing result contingent on an ad.
- Google Play Billing can support Android digital purchases. Secure entitlement validation and subscription lifecycle management may require backend integration for robust fraud prevention. Do not promise a completely server-free subscription architecture without validating the security model. Prefer monetization options that minimize infrastructure, and obtain owner approval before introducing any paid backend service.
- Never monetize by selling, sharing or profiling private image content. Do not infer personal traits from photographs for ad targeting.

## 12. Required REA + Antigravity operating procedure

Treat REA and Antigravity as a coordinated engineering team. Each work package prompt must instruct them to:

1. Read the governing Charter, this addendum, all three master prompts, Android runtime/emulator governance, latest accepted reports, reference-image definitions and current repository state.
2. Inspect source code and build configuration before proposing a change. Identify exact files, call paths, dependencies, data flows and tests.
3. Research the publicly observable capabilities of CapCut, Remini and VMake, then implement independently using lawful, original code and appropriately licensed assets/models. Do not copy proprietary source code, protected model weights, private APIs or branding.
4. Keep every enhancement operation on-device. Reject server-side inference proposals and any user-image upload path.
5. Prefer a unified pipeline and reusable engines over 14 disconnected demos. The actual user-facing Enhance button must invoke the real selected feature engine.
6. Make changes in small, reviewable, rollback-safe work packages. Preserve unrelated work and do not run destructive Git operations.
7. Add tests before or alongside implementation. Run narrow tests first, then broader validation, avoiding repeated long builds without diagnosis.
8. Use the canonical AVD `ClarityBoost_AndroidStudio` / `emulator-5554`, the existing project SDK, existing ADB server and the verified project scripts only. Never create another AVD, system image, SDK copy or emulator directory.
9. Produce evidence: changed-file list, commit/patch, exact commands, build results, test output, APK/AAB sizes, device telemetry, before/after images, gallery export check, cleanup proof and unresolved limitations.
10. Distinguish `IMPLEMENTED`, `AUTOMATED_TESTED`, `VISUALLY_VERIFIED`, `PHYSICAL_PHONE_VERIFIED`, `BLOCKED` and `NOT_IMPLEMENTED`. Never declare a feature complete based only on code generation or an emulator demo.
11. Update the work-package tracker and state which dedicated ChatGPT conversation should handle the next stage. Chat 00 remains the master engineering controller.

## 13. Mandatory upcoming implementation sequence

This sequence is a planning baseline. Reconcile it with the actual repository; do not blindly repeat completed work.

- **WP2B — On-device model and package strategy:** audit actual model dependencies, prototype native/model-free and small local-model alternatives, run visual A/B comparisons, choose a safe removal/replacement path, and verify base package size below 150 MB where feasible. No cloud inference.
- **WP3 — Competitor capability research and feature architecture:** derive a lawful public-capability matrix for CapCut, Remini and VMake; map each selected capability to an independently implemented local engine and acceptance test.
- **WP4 — Fourteen local enhancement modes:** complete every feature in the canonical registry, including genuine implementations for currently prototype/planned modes; no fake controls or silent fallback.
- **WP5 — Complete Android experience:** picker, preview, feature settings, progress, cancellation, comparison, MediaStore export, share/open, local preferences and accessible UX. No persistent app media history by default.
- **WP6 — Device-adaptive performance and stability:** profile tiers, tiled/streaming processing, memory admission, thermal management, cancellation, lifecycle recovery, format support and approximately one-minute standard workloads.
- **WP7 — Reference-driven visual and privacy QA:** test both input images against all six quality references, automate suitable checks, inspect actual gallery exports, test offline/no-upload behavior and complete physical-phone validation.
- **WP8 — Monetization and production release:** AdMob, consent/privacy, optional purchase model, policy compliance, signing, release packaging, Play Store readiness, monitoring that excludes image content and final acceptance.

## 14. Project-wide definitions of done

ClarityBoost is not complete because a report says “37/37 tests passed,” an emulator preview looks good, or a generated image appears in an engineering tool.

The product goal is reached only when:

- A user selects an actual photo from their phone.
- The Enhance action runs the selected, real local engine using the device-adaptive profile.
- The output demonstrates a meaningful, natural improvement and preserves the original identity and expression.
- Processing is stable, cancellable and appropriately fast for the device profile.
- The result is saved directly to the user's gallery and can be opened after leaving the app.
- No original/output image is uploaded or retained as a persistent app-private/cloud copy.
- Temporary buffers and files are cleaned up on all terminal paths.
- All 14 features have truthful states and pass their feature-specific acceptance criteria.
- The app works offline for enhancement and does not hang, crash, freeze, leak memory or misreport progress in representative physical-device testing.
- The base package size and any optional on-device asset footprint are measured and disclosed accurately.
- Monetization, if enabled, does not compromise privacy or local enhancement.

**North-star statement:** ClarityBoost AI Studio is a privacy-first, offline-capable, on-device image-enhancement application. It uses each user's own device resources, adapts quality to measured device capability, saves finished images to the user's own gallery, and does not operate a cloud image-processing or user-photo storage service.

---

## 15. Official Android and Google implementation references

Use current official documentation during implementation; verify compatibility with the project's actual `minSdk`, `targetSdk`, libraries and build tools.

- Android Photo Picker: https://developer.android.com/training/data-storage/shared/photopicker
- App-specific cache and file storage: https://developer.android.com/training/data-storage/app-specific
- Shared media and MediaStore: https://developer.android.com/training/data-storage/shared/media
- MediaStore `IS_PENDING`: https://developer.android.com/reference/android/provider/MediaStore.MediaColumns#IS_PENDING
- Android memory guidance: https://developer.android.com/topic/performance/memory
- Android thermal API overview: https://developer.android.com/about/versions/10/features#thermal
- Android Performance Class: https://developer.android.com/topic/performance/performance-class
- Google Mobile Ads / AdMob Android setup: https://developers.google.com/admob/android/quick-start
- Google Play Billing integration: https://developer.android.com/google/play/billing/integrate

These links are technical references, not permission to add a remote image-processing service. The local-first and no-image-upload invariants in this addendum take precedence.
