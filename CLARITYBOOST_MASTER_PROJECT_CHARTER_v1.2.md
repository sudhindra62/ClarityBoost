# CLARITYBOOST AI STUDIO
# MASTER PROJECT CHARTER v1.2

**Document type:** Consolidated product, architecture, engineering and release charter  
**Version:** 1.2  
**Date:** 21 November 2026  
**Status:** Proposed for project-owner approval  
**Project root:** `C:\ClarityBoost_AIStudio`  
**Application ID:** `com.clarityboost.app`  
**Owner:** Project owner (final decision authority)  
**Supersedes, after approval:** `CLARITYBOOST_MASTER_PROJECT_CHARTER_v1.1.md` and the separate `CLARITYBOOST_ON_DEVICE_FIRST_ARCHITECTURE_CHARTER_v1.0.md` as governing documents. Retain both originals as historical records; do not delete them.

---

## 0. HOW THIS CHARTER MUST BE USED

### 0.1 Purpose

This is the single consolidated source of truth for ClarityBoost AI Studio. It combines the foundational Master Project Charter with the later On-Device-First Architecture Charter. It governs product decisions, REA research, Antigravity implementation, ChatGPT project control, testing, privacy, packaging, monetization and release.

The defining product decision is mandatory:

> **ClarityBoost processes users' photographs on the users' own devices. It does not upload photographs for processing or store a second persistent copy of users' photographs. The completed image is saved to the user's device gallery.**

### 0.2 Approval and document precedence

This file is marked **Proposed** until the project owner approves it. Once approved, it becomes the canonical consolidated Charter. Until then, the owner's latest explicit decisions and the existing On-Device-First Architecture Charter govern on-device processing and no-media-retention decisions.

After approval, resolve conflicts in this order:

1. Applicable law, safety, platform, security and licensing requirements.
2. The project owner's latest explicit, informed decision.
3. This approved `CLARITYBOOST_MASTER_PROJECT_CHARTER_v1.2.md`.
4. The current repository state and independently reproducible evidence from accepted checkpoints.
5. Canonical Android runtime, emulator and local governance files.
6. Older prompts, reports, screenshots, drafts and historical claims.

The v1.1 Charter and On-Device-First v1.0 document remain in Project Sources for traceability. After v1.2 approval, label them **HISTORICAL — SUPERSEDED BY v1.2**; do not continue treating them as separate competing authorities.

### 0.3 Owner approval boundaries

REA, Antigravity and ChatGPT may inspect, recommend, implement reversible changes and present evidence. Only the project owner may authorize:

- Irreversible deletion or replacement of model assets, user data, backups or project files.
- Destructive Git operations, history rewriting, branch deletion or workspace cleanup.
- Paid infrastructure, subscriptions, purchases, public hosting or external spending.
- Production deployment, release publication or changes to signing credentials.
- A change to the mandatory on-device/no-image-upload architecture.

A suggestion, experiment or technical possibility is not authorization. When approval is needed, state the exact action, affected files/assets, expected benefit, risks, alternatives and rollback plan.

### 0.4 Evidence vocabulary

Use these statuses consistently:

- `NOT STARTED` — no work or evidence.
- `IN PROGRESS` — work has begun but is incomplete.
- `IMPLEMENTED, NOT VERIFIED` — source changes exist; required verification is missing.
- `AUTOMATED TESTED` — named tests passed with reproducible logs.
- `EMULATOR VERIFIED` — the real app workflow passed on the canonical emulator.
- `PHYSICAL-DEVICE VERIFIED` — manually tested on a real Android phone with captured evidence.
- `ACCEPTED` — all applicable criteria passed and independent review agrees.
- `BLOCKED` — a named dependency or owner decision prevents progress.

A report is a claim to verify, not proof by itself. Never claim `PASS`, `complete`, `production-ready`, `100% working` or `zero defects` without evidence that supports the exact claim.

---

# PART A — PRODUCT VISION AND NON-NEGOTIABLE ARCHITECTURE

## 1. Product vision

Build ClarityBoost AI Studio into a professional Android image-enhancement application with genuinely useful, natural-looking enhancement features inspired by publicly observable capabilities of CapCut, Remini and VMake.

The app must:

1. Process images locally using the user's own phone CPU/GPU/available on-device accelerators where supported and validated.
2. Adapt processing quality and workload to measured device capability, input resolution, available memory and thermal state.
3. Work offline for core image enhancement after the app and any required local model assets are installed.
4. Save the completed image directly to the user's shared device gallery.
5. Remove temporary processing media after completion, failure or cancellation; do not maintain a persistent ClarityBoost copy or cloud photo library.
6. Provide an honest, stable, responsive user experience from launch and image selection through enhancement, saving, viewing, sharing, sign-in/sign-out where applicable, and error recovery.
7. Target a base application package of **150 MB or less**, where feasible without falsely claiming quality or functionality.
8. Monetize separately through compliant advertising and/or purchases without uploading or retaining user photographs.

The goal is an independently engineered product with comparable *useful outcomes* to selected competitor capabilities—not an exact clone and not a promise of proprietary-equivalent results without evidence.

## 2. Mandatory on-device and zero-persistent-media rules

These rules apply to every feature, screen, API, worker, SDK, test, monetization path and future work package.

### 2.1 Image processing must remain on the user's device

All image decoding, metadata handling, analysis, face detection, restoration, denoising, deblurring, sharpening, color correction, upscaling, encoding and export must execute locally on the Android device.

**Prohibited:**

- Uploading original images, enhanced images, thumbnails, previews, face crops, masks, image-derived embeddings or image content to ClarityBoost servers, Firebase Storage, a CDN, third-party inference APIs, REA, Antigravity or analytics/crash services.
- Cloud/server-side image enhancement or analysis.
- Hidden remote fallback when local processing fails.
- Cloud image history, user-photo storage buckets or persistent remote media backups.

If local processing is unsupported or fails, show the actual reason and a safe next action. Never upload the image to make the feature appear to work.

### 2.2 Gallery is the user's durable destination

Save the finished image to the Android shared photo library, preferably under `Pictures/ClarityBoost` where supported. Use `MediaStore` and appropriate Android-version behavior. Confirm the saved item can be queried/opened and is visible in Gallery/Photos before reporting success.

The user's gallery copy is intentionally retained. ClarityBoost must not delete it after export.

### 2.3 No persistent in-app image library

After a successful export, ClarityBoost must not retain a second persistent copy of the original or enhanced image in:

- `filesDir`, app-managed image folders or a persistent cache.
- Room, SQLite, databases, SharedPreferences or a local media-history table.
- Firebase or another cloud service.
- Android Auto Backup or device-transfer backups.
- Logs, analytics, crash reports or notification payloads.

The default app history may contain only non-image metadata genuinely needed by the product (for example feature name, timestamp, duration and status). It must not contain a recoverable photo, thumbnail, face crop or a long-lived image URI that silently preserves access.

### 2.4 Temporary working data is permitted only when necessary

Image processing necessarily uses memory and may need short-lived app-private cache files for large images or codec constraints. This is **temporary device working space**, not persistent ClarityBoost storage.

- Prefer bounded RAM buffers, streaming and tiled processing.
- Use `cacheDir` only when needed; never use it as a permanent media library.
- Keep temporary files app-private and excluded from backup.
- Clean up files, bitmaps, Mats, tensors, face crops, masks and previews on success, error and cancellation.
- Reconcile and remove stale temporary files on next launch after process death.
- Do not expose temporary files to other apps.
- Do not log image bytes, photo content, face data or sensitive EXIF location data.

Literal zero local storage or zero memory use is not technically possible. The product target is **no ClarityBoost-operated cloud photo storage or image-inference cost and no persistent duplicate image storage inside the app**.

### 2.5 Network isolation

Core enhancement must work in airplane mode. Internet may be used only for separately disclosed non-image functions such as ads, optional account operations, purchase/subscription validation, and non-image configuration. These systems must be isolated from the image pipeline and must never receive image content or derived face/image data.

Do not promise that the entire business has zero operating cost: ad, account, billing or other non-image services may have costs or platform dependencies. The architecture specifically avoids cloud image processing and ClarityBoost-hosted user-photo storage.

## 3. Identity-preserving visual quality contract

Every applicable portrait feature must preserve the input subject's:

- Identity and recognizable facial characteristics.
- Face shape, facial proportions, jawline, cheekbones, nose, lips and eye geometry.
- Expression, gaze, pose and age appearance.
- Natural skin tone, complexion, freckles, moles and visible identifying details.
- Hairline, hairstyle and other distinctive traits.

Quality priorities:

- Natural eye, iris, eyebrow, eyelash and hair detail.
- Realistic pores and skin microtexture without waxy smoothing or artificial texture.
- Natural color, white balance, exposure, shadows and highlights.
- Clean blending and edges without halos, seams, ringing or cut-out artifacts.
- Preservation of composition, background and objects unless the selected feature explicitly changes them.
- No face reshaping, expression alteration, invented identity details or identity substitution.

The output should look like the same original photograph after careful professional enhancement—not a different or synthetically recreated person.

Do not claim to recover hidden detail with certainty when it is absent from the input. Distinguish actual restoration, plausible reconstruction, upscaling and sharpening. A larger pixel grid is not proof of recovered information. Identity-similarity metrics may support review but are not proof on their own; human side-by-side review is mandatory.

## 4. Device-adaptive quality and performance profiles

Quality must be selected from measured runtime capability—not the user's phone price, brand prestige or marketing category.

Assess, where available and relevant:

- Available RAM and app memory headroom, not just installed RAM.
- CPU cores and validated instruction support.
- Android version, ABI, native-library compatibility and device performance class.
- GPU, NNAPI or other accelerator support only after validating the actual engine/delegate.
- Current thermal state, device load and sustained throughput.
- Input dimensions, format, complexity, detected faces and estimated working-set size.
- Recent measured operation latency if calibration is safe and useful.

Reassess when memory pressure or thermal conditions change. Do not assume that a flagship always has free RAM or a working accelerator.

| Profile | Runtime condition | Initial output objective | Processing approach |
|---|---|---|---|
| `ESSENTIAL` | Entry-level or memory-constrained device | 720p-class where feasible | Lightweight local stages, conservative buffers, small tiles and bounded work |
| `BALANCED` | Mainstream device with adequate headroom | Up to 1080p | Efficient multi-stage processing and validated local models where safe |
| `ADVANCED` | High-capability device with sustained headroom | Up to 2K | Higher-quality local stages/models and controlled multi-pass work |
| `ULTRA` | Flagship-class capability confirmed by measurement | Up to 4K | Highest validated local quality, tiled processing and thermal-aware scheduling |

Rules:

- `720p minimum` is an output target where technically feasible, not a promise that a low-resolution source contains real 720p detail.
- Preserve a high-resolution input's native dimensions when safe; do not downscale merely because a profile has a named target.
- Offer 2K/4K only when the engine truly generates those dimensions and device quality/memory validation supports the result.
- If a low-end device cannot safely achieve the target, explain the limitation and choose the best safe local result rather than crashing or silently inventing detail.
- Android code does not run on iPhone. Any future iOS support requires a separately engineered iOS app with equivalent on-device processing and profiling.

### 4.1 Processing-time target

Target **approximately 60 seconds or less** for a defined standard photo workload on each supported device profile. This is a benchmark goal, not a universal guarantee for every input or device.

Measure median and high-percentile times separately for decode, analysis, preprocessing, enhancement, postprocessing and export. Record input/output dimensions, profile, memory, thermal state and quality. Do not fake progress or promise a one-minute result without measurements.

---

# PART B — VISUAL REFERENCES, INPUT TESTS AND FEATURES

## 5. Canonical visual reference set

Inspect the actual eight image files in Project Sources. Filenames alone or thumbnails are not a substitute for image inspection.

### 5.1 Expected-output quality references — REF_01 to REF_06

**Close-up portrait quality**

1. `REF_01_Closeup_Portrait_Quality.png`
2. `REF_02_Closeup_Portrait_Quality.jpg`

Use for close-up restoration quality: natural face detail, eye/eyebrow/eyelash detail, skin texture, facial proportions, color and edge blending.

**Skin-detail quality**

3. `REF_03_Skin_Detail_Quality.png`
4. `REF_04_Skin_Detail_Quality.png`

Use for eye, iris, eyelash, eyebrow, pore and natural skin microtexture quality. Do not transfer the reference subject's eye color, skin features or identity to a test subject.

**Before/after restoration quality**

5. `REF_05_Before_After_Restoration.png`
6. `REF_06_Before_After_Restoration.png`

Use for restoration, cleanup, natural clarity, tonal improvement and before/after presentation quality. Do not use the depicted people as identity templates.

### 5.2 Actual input photographs — TEST_01 and TEST_02

7. `TEST_01_Male_Low_Quality_Input.png`
8. `TEST_02_Male_Low_Quality_Input.jpeg`

These are the actual low-quality male portrait inputs to process through the real ClarityBoost app workflow. Preserve the identity, facial proportions, expression, gaze, skin tone and recognizable traits of each input.

### 5.3 Comparison rules

- REF_01–REF_06 define **expected-output quality characteristics**. TEST_01–TEST_02 are **the actual input photographs**.
- Never use REF images as input images for these tests unless a separate test specifically requires it.
- Never copy reference-person identity or features onto either test subject.
- The six references are not aligned ground truth for TEST_01 or TEST_02. Do not calculate or claim PSNR/SSIM between unrelated people/images as restoration accuracy.
- Use PSNR/SSIM only for a genuine aligned input/ground-truth pair. For real photographs without ground truth, combine human visual review, artifact inspection and suitable perceptual measures with limitations stated.
- Add additional licensed/consented inputs covering varied skin tones, ages, lighting, face angles, blur/noise, group images, landscapes, non-face content and genuinely aged/damaged photos.
- Old-photo restoration must be tested with a genuinely aged or damaged input; do not mislabel an ordinary portrait as an old photograph.

## 6. Canonical 14-feature catalogue

Keep the existing feature IDs wherever possible. Each feature must have a real pipeline, stated engine, input constraints, output, failure behavior, tests and truthful capability status.

1. `ai_auto_enhance` — local scene-aware automatic enhancement.
2. `ai_face_restoration` — local face restoration with strict identity/geometry preservation.
3. `ai_uhd_upscaling` — local 2x/4x or other validated upscaling with honest output-dimension claims.
4. `ai_denoise` — local noise reduction while preserving skin, hair and edges.
5. `ai_deblur` — local motion/defocus deblurring with correct blur classification and no overclaim.
6. `old_photo_restoration` — local dust/scratch cleanup, fading correction, tonal restoration and face handling.
7. `ai_colorization` — genuine local grayscale colorization; unavailable until implemented and validated.
8. `scratch_removal` — local defect detection/inpainting; unavailable until genuinely implemented and validated.
9. `background_enhance` — local subject/background analysis and controlled background enhancement.
10. `ai_beautify` — optional user-controlled natural refinement, preserving identity and texture.
11. `color_correction` — local white balance, exposure and color adjustment.
12. `low_light_enhancement` — local shadow recovery, denoise and highlight protection.
13. `jpeg_artifact_removal` — local deblocking/de-ringing while retaining real detail.
14. `smart_sharpening` — local edge-aware sharpening without halos or noise amplification.

### 6.1 Truthful capability states

Use explicit states such as:

- `AVAILABLE_NATIVE` — native/classical implementation exists and is verified for the declared device scope.
- `AVAILABLE_NEURAL` — an actual on-device neural model executes successfully.
- `MODEL_REQUIRED` — an on-device model pack must be installed before execution.
- `PROTOTYPE` — partial implementation; not production-ready.
- `PLANNED` — not implemented.
- `BLOCKED` — a named dependency prevents use.

Do not use `REMOTE_REQUIRED` for image enhancement. Do not label classical CV as neural AI. Do not silently substitute another feature or filter when the selected engine fails. Never expose a fake button or claim success without an actual changed output.

### 6.2 Feature isolation

Selecting Denoise must not silently trigger Face Restore, Beautify, Colorize or Upscale. Auto Enhance may combine stages according to a documented adaptive plan. A dedicated mode may call a prerequisite only when it is an explicit, technically justified dependency and does not contradict the user's selection.

---

# PART C — MODEL STRATEGY AND PACKAGE SIZE

## 7. Model and APK strategy — WP2B decision gate

Historical model assets reported in the project include:

- `gfpgan_v1.4_deterministic.onnx`
- `gfpgan_v1.4_deterministic.onnx.data`
- `realesrgan_x4.onnx`
- `realesrgan_x4.onnx.data`
- `nafnet_gopro_width32.onnx`

Historical WP2A reports claimed a roughly 723 MB debug APK and roughly 458 MB of extracted model assets. These figures are historical claims only; verify actual current files and build artifacts before making decisions.

The owner strongly prefers removing unnecessary bundled models if that is the best practical way to deliver a genuinely working app and meet the 150 MB base-package target. Prior manual output quality was unsatisfactory despite reported automated test passes. Investigate the complete production path before blaming models alone.

### 7.1 Required architecture comparison

Evaluate these **on-device-only** options:

- **A — Native/model-free:** native Android/OpenCV/classical computer-vision pipelines. State the achievable quality ceiling honestly; classical filters cannot automatically reproduce learned neural restoration.
- **B — Lightweight local models:** small, quantized, pruned or otherwise optimized models that are licensed and execute entirely on the phone.
- **C — Optional local model delivery:** deliver an optional model pack to the device only if an approved platform delivery mechanism is viable. The model is stored and executed locally; it is not remote inference or user-photo storage.
- **D — Native + local-model hybrid:** use native stages for suitable operations and local models only for tasks that demonstrably benefit from learned inference.

Compare visual quality, identity preservation, latency, peak RAM, thermal load, ABI/device support, offline behavior, download/package footprint, total installed storage, license and maintenance burden.

### 7.2 Mandatory model-removal safeguards

Before removing, excluding or replacing any model:

1. Inspect the current repository, build variants, actual APK/AAB, assets, native libraries, model descriptors and every code/test call site.
2. Map each model to every feature and stage that depends on it.
3. Capture baseline outputs from TEST_01 and TEST_02 through the actual app workflow, plus hashes, dimensions, settings, processing times and package sizes.
4. Prototype replacement engines and compare output quality side by side with REF_01–REF_06 quality characteristics.
5. Create and verify a Git checkpoint, model file/hash inventory and separate recoverable backup.
6. Implement the replacement and update routing, feature states, DI, tests, asset preparation, packaging and cleanup paths.
7. Test clean installation, upgrade, offline use, cancellation, failures and a build with the proposed assets excluded.
8. Prove that no feature falsely reports success or silently uses an unrelated fallback.
9. Present measured results, risks and rollback plan to the owner for approval before irreversible asset deletion.
10. Keep rollback material until the owner accepts the migration.

Do not retain a model merely because it exists. Do not delete a model merely to reduce the APK. Do not claim that REA or Antigravity can recreate neural model behavior by writing classical filters. If the visual target cannot be met under 150 MB without local models, present the quantified trade-off; do not switch to cloud inference.

### 7.3 Size reporting

Report separately:

- Debug APK size.
- Release APK size.
- AAB size and relevant delivered base/split sizes.
- Base download/install footprint.
- Optional on-device model download size.
- Total installed app + model footprint.
- Temporary working/cache footprint.

The 150 MB target applies to the **base application package**. Never claim success based on a partial or incorrectly chosen artifact. Do not sacrifice privacy, reliability or image quality without an owner-reviewed trade-off.

## 8. Model integrity if any local models remain

Where models are retained, enforce:

- Canonical descriptors, exact byte lengths and SHA-256 validation before inference.
- Full verification of all external ONNX data files.
- Multi-file staging and all-or-nothing publication.
- Preservation/rollback of a previously working pack on update failure.
- Correct HTTP Range/206 resumption parsing; invalid 206 responses must disconnect and restart from byte 0.
- Cancellation that preserves or removes partial data according to a tested state machine.
- Storage-space checks and model-version compatibility.
- Inference leases preventing deletion/replacement while sessions use model files.
- Asynchronous initialization off the Android main thread.
- One well-defined owner for the process-wide ONNX environment.
- Deterministic release of sessions, tensors, Mats, bitmaps, streams and file handles.
- No empty placeholders, fabricated hashes, fake download URLs or unlicensed assets.

Model delivery, if any, must never entail uploading user images. Do not provision a custom image-storage or inference backend.

---

# PART D — COMPETITOR RESEARCH AND ENGINEERING METHOD

## 9. Lawful public-capability research

Study publicly observable capabilities and workflows of:

- CapCut
- Remini
- VMake

Use official applications, publicly available documentation, legitimately accessible product tiers, authorized APK inspection, controlled black-box tests, output comparisons and authorized network observations.

Do not bypass subscriptions, DRM, authentication or access controls. Do not steal proprietary code, private APIs, credentials, model weights, assets or server infrastructure. Do not claim to know inaccessible server-side implementation from client observations.

Implement independent equivalents using original code, legally usable algorithms, open-source components and properly licensed on-device models. Do not copy branding or protected UI assets.

## 10. Competitor benchmark ledger

For each experiment, record:

- Product/platform/version and free/paid tier.
- Public feature and exact selected settings.
- Input source, rights/consent, format and dimensions.
- Processing path as observed; label on-device/remote conclusions as confirmed or uncertain.
- Network conditions and processing time.
- Output dimensions, format and file size.
- Observable improvements, defects, artifacts and identity changes.
- Before/after files and test limitations.

If a feature cannot legitimately be accessed, mark it `UNKNOWN/BLOCKED` and explain what access or evidence is missing. Never invent benchmark results.

## 11. Required engineering workflow

Inspect existing source and trace the full production path before proposing a rewrite:

`Photo Picker URI → ContentResolver ingestion → decode/EXIF/color handling → local scene analysis → device profile → selected feature plan → preprocessing → native/local-model engine → postprocessing → encoding → MediaStore gallery export → output verification → temporary-data cleanup → UI result`.

Identify whether the Enhance UI actually calls the intended engine. A successful isolated model test does not prove that the production screen or selected feature uses that model correctly.

For every feature document: engine type, algorithm/model provenance and license, stages, input/output constraints, profile behavior, quality limitations, latency/RAM budget, cancellation, errors and end-to-end tests.

---

# PART E — ANDROID APP WORKFLOW, PERFORMANCE AND STABILITY

## 12. Canonical image workflow

All 14 features must use one safe, observable processing/export framework with feature-specific stage plans.

### Stage 1 — Image selection and ingestion

- Prefer Android Photo Picker (`ActivityResultContracts.PickVisualMedia`) or the appropriate Storage Access Framework contract.
- Keep and read the granted `content://` URI through `ContentResolver`; never assume it is a raw filesystem path.
- Request only permissions actually required for the supported Android version and workflow. Audit/remove obsolete broad storage permissions safely.
- Validate MIME type, format, byte length, dimensions, orientation and decoder support.
- Correct EXIF rotations/mirroring and preserve color-space/profile behavior where supported.
- Reject corrupt/unsupported input with a clear error; never show fake progress or a fake enhanced preview.

### Stage 2 — Local analysis and feature plan

Analyze image dimensions, faces, blur, noise, low light, compression artifacts and scene characteristics locally. Build a feature-specific plan with explicit stage names and actual native/model engine identities. Keep face crops, masks and embeddings only in the current job's memory/temporary lifetime.

### Stage 3 — Bounded local execution

- All heavy work runs off the Android main thread.
- Use bounded queues and duplicate-job prevention; default to one active heavy enhancement unless safe concurrency is proven.
- Use tiled/streaming execution and memory admission; avoid unnecessary full-resolution float buffers and simultaneous heavyweight model sessions.
- Monitor memory and thermal state; adapt workload safely and inform the user of a material profile/quality change.
- Support cooperative cancellation between stages/tiles.
- Tie progress to actual completed work; no fake timer-based percentage.
- Release every Mat, Bitmap, tensor, model session, buffer, stream and descriptor deterministically.
- Do not silently reduce output quality, resolution or stages. State actual selected profile and resulting dimensions.

### Stage 4 — Reliable gallery export

- Encode to an appropriate output format and insert into shared media using `MediaStore`.
- Use `IS_PENDING` where supported: create pending item, write and close the stream, verify the output, then publish it.
- Use a clear name and `Pictures/ClarityBoost` where supported.
- Stream directly to MediaStore when feasible. If temporary output staging is unavoidable, use cache only and delete it immediately after export.
- If export fails, remove the pending/partial MediaStore item and report failure.
- Show `Saved to Gallery` only after the final item can be queried/opened.
- Provide View/Open/Share actions using the saved content URI.

### Stage 5 — Cleanup and non-retention verification

On success, failure, cancellation, app navigation, process death and relaunch:

- Close all streams/descriptors and release native resources.
- Delete temporary source copies, intermediate outputs, thumbnails, crops and masks.
- Clean stale job artifacts on next launch.
- Keep only the gallery export and legitimate non-image app settings/metadata.
- Exclude transient media from backup.
- Do not keep long-lived access to source URIs without a real user-facing need.

## 13. Complete product workflow

Inspect and complete the real app, not just isolated engines or mock screens. Verify:

- Startup, onboarding and navigation.
- Guest/local enhancement path where appropriate; authentication/session persistence, sign-in and sign-out if the app requires accounts.
- Picker/camera entry, URI permission lifecycle and image preview.
- Feature selection, quality/intensity controls and truthful availability states.
- Scene analysis, device profile and adaptive plan.
- Real processing, progress, cancellation, retry and process-death recovery.
- Before/after comparison using the current session's temporary preview only.
- MediaStore gallery saving, View/Open, share/export and save-failure recovery.
- Non-image settings, privacy controls and accessible UX.
- Notifications where genuinely required.
- Local job metadata only if needed; no persistent image thumbnails or photo-history copies.

A button, screen, worker, API, mock image or test fixture is not a working feature until the actual user journey succeeds.

## 14. Performance, memory, thermal and stability requirements

Engineer and test:

- Bounded work queues and duplicate-job prevention.
- Background dispatch; no heavy work on the main thread.
- Memory admission and adaptive image/tile sizing.
- Bounded native buffers and explicit ownership.
- Deterministic cleanup of OpenCV Mats, Bitmaps, tensors, sessions, file handles and sockets.
- Cooperative cancellation and safe retries.
- Persistent non-image job state/recovery only if genuinely needed.
- Thermal and low-memory handling.
- Disk-space validation and safe temporary-cache cleanup.
- Accurate progress and clear errors.
- Atomic gallery export and no orphaned partial files.
- No infinite spinner, hidden fallback, ANR, crash, freeze or false success.

Use existing WorkManager/Room/components where appropriate; inspect the current architecture first. Do not add persistent image storage merely to support job recovery.

Do not use `android:largeHeap="true"` as a substitute for bounded memory. Verify whether it is needed.

## 15. Gradle/build hang governance

Historical reports describe build commands running for more than one hour, and in older cases more than six hours, without visible progress. A previous command was manually stopped by the owner.

Before building:

1. Check for an already-running Gradle/Java build and do not launch competing builds.
2. Inspect branch/worktree, Gradle wrapper, daemon/worker state, SDK, available memory/storage and emulator/ADB status.
3. Prefer a focused incremental task before a full build.
4. Capture timestamped console output and Gradle logs.
5. Observe actual CPU, disk, worker and log activity; lack of console text alone does not prove a hang.
6. If progress genuinely stalls, diagnose the process/thread/log state. Stop only a confirmed stalled or unsafe build, preserve diagnostics and report the exact reason.
7. Never repeat a long build blindly or claim progress without evidence.

---

# PART F — SECURITY, PRIVACY, GIT AND ANDROID ENVIRONMENT GOVERNANCE

## 16. Security, privacy and licensing

- Release network traffic must use HTTPS/TLS. Any localhost cleartext exception must be limited to debug/test manifests and must not leak into release.
- Do not embed private keys, service-account credentials, signing secrets or unrestricted backend secrets in the APK or repository.
- Do not transmit image content, thumbnails, face data, embeddings, EXIF location or image URIs to ads, analytics, crash reporting, authentication or billing services.
- Request only permissions required by current Android versions and actual app behavior.
- Disclose any non-image account, ads, billing or analytics traffic accurately and obtain consent where required.
- Verify backend and entitlement rules server-side when such services exist; do not trust client-only premium flags.
- Respect model/software licenses, attribution, commercial-use restrictions, platform policies and competitor terms.
- Exclude temporary media and model working files from backup as appropriate; protect essential non-image app state.
- Do not sell, share or profile users' photographs or infer personal traits from image content.

## 17. Git, backups and source preservation

At the start of each work package inspect the actual repository root, branch, HEAD, working-tree status, recent history, untracked files, submodules and existing patches. Historical branch/commit IDs in reports may not match the current checkout.

Before material changes, create a recoverable checkpoint using the project's established process. Preserve all user changes and untracked work. Record changed files, reason, tests, commit/patch ID, backup location and rollback instructions.

Never run destructive commands such as `git reset --hard`, `git clean -fd`, broad deletion, model purges, branch deletion or history rewriting without explicit owner approval and a verified backup/rollback plan.

GitHub integration is useful only if the actual repository is accessible and the owner has intentionally published or granted access. Do not assume the connector can see local files or every repository. Never push project files, secrets, signing keys, personal images or private data without authorization.

## 18. Canonical Android emulator and ADB governance

Routine project validation must reuse the one existing environment only:

- AVD: `ClarityBoost_AndroidStudio`
- Expected serial: `emulator-5554`
- AVD directory: `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd`
- Project SDK: `C:\ClarityBoost_AIStudio\android_sdk`
- Existing ADB server: port `5037`
- Canonical startup script to verify locally: `C:\ClarityBoost_AIStudio\tools\start_clarityboost_emulator.ps1`
- Optional shutdown script to verify locally: `C:\ClarityBoost_AIStudio\tools\stop_clarityboost_emulator.ps1`
- Detailed runtime guide: `clarityboost-android-runtime-env.txt`
- Emulator workflow reference: `ClarityBoost-Android-Emulator-Workflow.txt`

### 18.1 Mandatory procedure

Before any build/test requiring Android:

1. Read the runtime guide and local governance files (`CLAUDE.md` bootstrap and canonical governance file) if present.
2. Verify the actual project startup script on disk; do not assume an uploaded `.txt` copy is executable or identical.
3. Set `ANDROID_SDK_ROOT` and `ANDROID_HOME` to the existing project SDK as directed by the verified guide/script.
4. Check the existing ADB server and `adb devices` before starting or restarting anything.
5. If `emulator-5554` is running and responsive, reuse it without restarting.
6. If stopped, launch only the existing `ClarityBoost_AndroidStudio` AVD using the verified project script; wait for `sys.boot_completed=1` and confirm the serial.
7. Verify actual Android release, API level and ABI on the device. Do not repeat contradictory historical claims such as describing API 36 as Android 12 without verification.
8. Preserve userdata and installed app state unless a specific approved test requires otherwise.

### 18.2 Prohibited environment actions

Do not create another AVD, download another system image, duplicate the SDK, copy the AVD, create another emulator directory, wipe userdata, modify the canonical system image or restart/kill a healthy emulator/ADB server unnecessarily. Do not create a second environment for another agent. If the existing environment is genuinely broken, diagnose it and request owner approval before a destructive repair.

The AVD is reported to consume substantial disk space. Storage conservation is mandatory. Never run unnecessary SDK downloads or duplicate builds/environments.

---

# PART G — TESTING, EVIDENCE AND ACCEPTANCE

## 19. Verification levels

Keep evidence categories separate:

1. Static/source inspection.
2. Unit tests.
3. Integration tests.
4. Instrumentation tests on the canonical emulator.
5. Complete manual workflow on the canonical emulator, including the actual saved image.
6. Physical Android phone testing.
7. Visual-quality review against REF_01–REF_06 using TEST_01–TEST_02 and a broader test suite.
8. Offline/no-image-upload and temporary-file cleanup verification.
9. Release packaging, security and policy validation.

Physical-device testing is mandatory before user-facing acceptance. Emulator success is necessary where relevant but is not sufficient.

## 20. Required per-image acceptance procedure

For each applicable feature and test input:

1. Preserve the original test input and record its file hash, dimensions and format.
2. Import through the actual application picker/user workflow.
3. Select the actual feature and settings in the UI.
4. Record selected device profile and engine/stages.
5. Observe real progress and cancellation behavior.
6. Capture the actual output saved through the app's MediaStore gallery path.
7. Confirm the saved file exists, opens, decodes, has a valid format and the actual dimensions claimed by the app.
8. Confirm it is not a copy of the input falsely marked as enhanced.
9. Compare input/output side by side and at 100% crops; assess identity, expression, skin tone, eyes, lashes, pores, hair, edges, background, color and artifacts.
10. Compare quality characteristics with REF_01–REF_06 without identity transfer.
11. Record time, memory, thermal status, phone model/API/ABI, feature ID, settings and logs.
12. Confirm temporary image files are gone and no image-related network transfer occurred.
13. Repeat after app navigation/relaunch and test failure/cancellation/retry.

Use objective metrics only where their assumptions are valid. Sharpness gain, model invocation, test assertion or successful save alone does not prove good image quality.

## 21. Offline and no-retention acceptance

For representative end-to-end jobs:

- Enable airplane mode and prove image enhancement still works after local resources are installed.
- Inspect network activity/SDK boundaries to confirm no image bytes, image URI, face crop, mask, embedding or output are transmitted.
- Inspect app-private storage, cache, databases, preferences, backups and logs before and after success/failure/cancellation/relaunch.
- Confirm no persistent app-private image duplicate or stale temporary media remains after terminal cleanup.
- Confirm the output remains accessible in the user's Gallery.

## 22. Physical-device matrix

Test, where devices are available:

- At least one entry-level/low-memory Android phone.
- At least one mainstream Android phone.
- At least one high-capability Android phone.

Test offline mode, large images, low storage, low memory, thermal pressure, backgrounding, repeated enhancement, cancellation, app process death, gallery export and restart. Do not infer all phone tiers from one emulator.

## 23. Required work-package report

Every major work package must report:

- Objective, scope and dependency.
- Repository root, branch and exact HEAD before/after.
- Files inspected and changed.
- Root causes and evidence.
- Architecture/implementation decisions and alternatives.
- Model/algorithm provenance and license where applicable.
- Exact commands, exit codes and timestamped log paths.
- Test suites, counts, pass/fail/skip/error totals and raw reports.
- Device/AVD identity and actual API/ABI.
- Actual input/output file paths, hashes, dimensions and comparison evidence.
- Gallery export, offline behavior, network and cleanup evidence.
- Visual-quality assessment and limitations.
- Latency, memory, thermal and package-size measurements.
- Remaining defects, blockers and risk register.
- Git checkpoint, patch/commit and rollback information.
- Acceptance matrix and explicit verdict.
- Recommended next work package and the dedicated ChatGPT conversation for it.

Never fabricate logs, test output, commit IDs, artifacts, benchmarks or device measurements. Report skipped and failed tests honestly.

---

# PART H — CANONICAL WORK-PACKAGE ROADMAP

## 24. Roadmap and dependencies

The roadmap below consolidates the original project plan and the later On-Device-First sequence. It is the canonical numbering to use going forward. The current repository and reproducible evidence determine whether any item is actually complete.

### WP0 — Baseline audit and preservation

Inspect repository, source tree, Git state, backups, build configuration, current feature paths, manifests, model assets, app user workflow, Android SDK, ADB and emulator. Create a safe checkpoint. Re-verify all historical reports against the current checkout.

### WP1 — Phase 6.1 defect corrections

Audit reported NAFNet behavior, registry truthfulness, face-mask isolation, model/algorithm provenance, valid paired quality metrics and genuine mid-inference cancellation. Verify existing fixes; do not repeat already proven work unnecessarily.

### WP2A — Model-pack integration

Audit `ModelPackManager`, `ModelAssetManager`, model descriptors, inference engine integration, asset integrity, download resumption, pack installation, leases and offline resolution. Historical initial verdict was conditional; independently verify current source/evidence.

### WP2A.1 — Engineering closure

Verify the reported integrity-cache, multi-file transaction, asynchronous initialization, tile geometry, native memory, manifest security and 31/31 test checkpoint against actual source and logs.

### WP2A.2 — Critical model-pack corrections

Verify the reported same-size/timestamp-forgery detection, transaction rollback, HTTP 206 socket handling, lease/session concurrency, async initialization, tile edge cases, memory behavior and 37/37 test checkpoint against actual source, patch and logs. These are historical reported results, not automatic proof of current repository state.

### WP2B — On-device model strategy and package reduction

Make the architecture decision required by Part C: audit dependencies, prototype and visually compare native/model-free and lightweight local-model alternatives, plan safe model retirement/retention, validate offline operation and measure base APK/AAB against 150 MB. No cloud inference or user-photo storage.

### WP3 — Competitor capability research and feature architecture

Build a lawful public-capability matrix for CapCut, Remini and VMake. Record controlled benchmarks and map selected capabilities to independent local engines, user-visible behavior and acceptance tests.

### WP4 — Fourteen local enhancement features

Implement and integrate every canonical mode with genuine feature-specific logic, truthful states, identity preservation, resource budgets and tests. No fake controls, silent fallback or remote image service.

### WP5 — Complete Android user experience and processing integration

Integrate picker, URI ingestion, preview, feature controls, actual engine routing, progress, cancellation, before/after comparison, MediaStore export, sharing/opening, non-image settings, accessibility and session/account behavior where applicable. No persistent app media history by default.

### WP6 — Performance, stability and lifecycle reliability

Complete device profiling, adaptive quality, bounded memory, thermal scheduling, tiled processing, cancellation, job recovery, format support, Gradle/build reliability and the approximately one-minute standard-workload target. Test representative physical phones.

### WP7 — Visual-quality, privacy and device QA

Run TEST_01 and TEST_02 through the actual app for all relevant modes. Compare saved Gallery outputs with REF_01–REF_06 quality targets. Expand test coverage. Prove offline processing, no image upload and no persistent duplicate media. Complete physical-device acceptance.

### WP8 — Full product acceptance

Verify the entire application from startup to image selection, processing, gallery save, view/share, account/session operations, settings, error handling, accessibility and recovery. Core enhancement must be genuinely useful and stable before monetization work begins.

### WP9 — Security, packaging and production readiness

Complete manifest/dependency audit, privacy disclosures, permissions, data protection, licensing, crash/ANR review, release build, signing configuration, package-size evidence, Play policy checks and deployment documentation. Do not add cloud image processing or photo storage.

### WP10 — Monetization

Only after WP8 acceptance and WP9 security/payment prerequisites:

- Evaluate Google AdMob / Google Mobile Ads for Android; do not assume website AdSense code is the Android app integration.
- Consider non-intrusive ads and optional rewarded ads at user-controlled points; never interrupt an active enhancement or gate a fake result.
- Consider credits or subscriptions only with clear prices, renewal/cancellation/restore/refund support and owner approval.
- Use Google Play Billing for applicable Android digital purchases and secure entitlement validation.
- Keep all ad, account and billing systems isolated from image processing; no image/face/thumbnail data may reach them.
- Be transparent about any non-image backend cost or dependency.

### WP11 — Final release and operations

Complete signed release artifacts, store listing/compliance, final physical-device acceptance, privacy/licensing review, monitoring that excludes image content, support, rollback, maintenance, incident response and post-release regression.

### 24.1 Phase-gate rule

Independent research and implementation tasks may run in parallel when safe, but dependencies must remain ordered. Do not bypass a materially unresolved prerequisite. A gate is accepted only after code, output images, tests, privacy evidence, device behavior, risks and owner decisions have been reviewed—not merely because an agent report says so.

---

# PART I — CHATGPT, REA AND ANTIGRAVITY OPERATING AGREEMENT

## 25. Roles

- **Project owner:** final authority for destructive changes, spending, scope changes and release.
- **REA:** researches public capabilities, algorithms/models, local architecture options, quality, performance, licensing and trade-offs; challenges unsupported claims.
- **Antigravity:** inspects and modifies the actual repository, integrates real app paths, runs builds/tests on the canonical environment and captures actual outputs/logs.
- **ChatGPT:** acts as principal engineering partner and execution controller; reads Sources, tracks decisions/status, reconciles reports, challenges inconsistencies and writes complete executable REA + Antigravity prompts.

Treat REA and Antigravity as one coordinated engineering team with independent review. A generated image, notebook output, test fixture, static mock or emulator-only demonstration is not the final ClarityBoost app output.

## 26. Required implementation-prompt structure

Every major REA + Antigravity prompt must include:

1. Work-package objective, scope, prerequisites and stop boundary.
2. Governing documents and specific Sources to read.
3. Actual repository root, branch and HEAD to inspect.
4. Files, dependencies, call sites and data flows to inspect before editing.
5. Root-cause questions and expected research findings.
6. Lawful competitor research scope where relevant.
7. On-device target architecture and feature behavior.
8. Exact implementation and integration tasks.
9. Protected/no-touch assets, files and environment rules.
10. Backup, Git checkpoint, rollback and owner-approval requirements.
11. Focused build/test commands, logs and stall-diagnosis procedure.
12. Canonical AVD/ADB requirements and physical-device test plan.
13. Actual input-image/output-image and Gallery-save verification.
14. Quality, identity, performance, memory, thermal, privacy and licensing checks.
15. Deliverables, reports, raw evidence and acceptance criteria.
16. Honest status classification and next-step recommendation.

Prompts should implement a coherent work package and combine independent tasks where efficient. Do not order blind rewrites or irreversible cleanup. Do not ask agents to repeat already verified work without a reason.

## 27. ChatGPT Project Sources and conversation routing

Keep this Charter in Project Sources as the canonical project constitution after owner approval. Keep the original v1.1 and On-Device-First v1.0 as historical references after v1.2 approval. Keep the three master prompts, Android runtime/emulator guide, workflow/script references, six REF images, two TEST images and latest accepted engineering reports as supporting Sources.

Project Settings → Instructions should contain a concise standing instruction to consult this Charter and relevant Sources, follow the on-device/no-upload rules, preserve the canonical emulator and require evidence. Do not paste the entire Charter into the limited Instructions field.

Do not assume separate conversations automatically contain every other conversation's full history. Sources provide shared project context, but for each new work package ChatGPT must confirm relevant Sources are available and read them before acting. Maintain a current checkpoint/continuation report so progress survives conversation changes.

Use this eight-conversation structure:

- **Chat 00 — Master Engineering Control:** canonical status, decisions, work-package tracker, next prompt and routing. This remains the project controller.
- **Chat 01 — Competitor Reverse Engineering:** lawful CapCut, Remini and VMake research/benchmark ledger.
- **Chat 02 — WP2B Model and APK Strategy:** local model/native comparison, safe model migration and package-size target.
- **Chat 03 — Fourteen Enhancement Features:** feature engines, routing, truthful capability and quality tests.
- **Chat 04 — Android UI and Backend:** app experience, picker, gallery, account/session and non-image services.
- **Chat 05 — Performance and Stability:** memory, ANR, crashes, thermal behavior, cancellation and one-minute target.
- **Chat 06 — QA and Visual Benchmarking:** REF/TEST suite, physical-phone tests, privacy and output quality.
- **Chat 07 — Monetization and Release:** AdMob, billing, policy, signing and release.

Chat 00 must tell the owner when a task belongs in another numbered conversation, identify which chat to use and provide a short handoff containing current decisions, evidence, blockers and the next task. Do not switch chats prematurely or lose the master status record.

## 28. Start-of-task checklist

Before proposing an implementation prompt or modifying code:

1. Confirm the task and current work-package number.
2. Read this approved Charter and the relevant project Sources.
3. Inspect the latest checkpoint and identify which report claims are still unverified.
4. Inspect current repository/Git/environment state through available authorized tools.
5. Identify completed work, unfinished work, blockers and dependencies.
6. Confirm the change respects local-only processing, no image upload, no persistent app media retention, identity preservation and the 150 MB target.
7. Decide whether REA research, Antigravity code changes, or both are required.
8. Produce a precise prompt and acceptance plan; then track evidence and update the next step.

Do not begin by inventing an arbitrary prompt or restarting an already completed work package.

---

# PART J — DEFINITION OF DONE AND CHANGE CONTROL

## 29. Product-wide definition of done

ClarityBoost's goal is reached only when all of the following are demonstrated:

- A user selects an actual photo from their Android device.
- The selected feature runs its real local engine using a measured device-adaptive profile.
- The saved output shows a meaningful, natural improvement and preserves the original subject's identity and expression.
- Output dimensions and quality claims match what was actually produced.
- Standard workloads meet the measured latency target for the declared device profiles, or limitations are clearly disclosed.
- The workflow remains responsive, cancellable and stable under representative memory/thermal conditions.
- The result is saved directly to the user's Gallery and can be opened after leaving/restarting the app.
- No original/output image is uploaded or retained as a persistent duplicate in ClarityBoost storage.
- Temporary image data and native resources are cleaned on all terminal paths.
- All 14 features have truthful states and pass their feature-specific acceptance criteria before being advertised as available.
- Core enhancement works offline.
- Base package and optional local-model footprint are measured and accurately disclosed; the base package meets the 150 MB target where technically feasible.
- Security, privacy, licensing, monetization and release requirements pass their respective gates.

**North star:** ClarityBoost AI Studio is a privacy-first, offline-capable, on-device image-enhancement app. It uses the user's own device resources, adapts quality to measured capability, saves the finished image to the user's own gallery and does not operate a cloud image-processing or user-photo storage service.

## 30. Charter changes

Do not silently modify this Charter. A proposed amendment must state the section, reason, evidence, compatibility impact, risks, owner decision required and rollback/documentation plan. Increment the version and preserve the previous file unchanged.

## 31. Technical references

Use current official documentation and verify compatibility against the actual project's `minSdk`, `targetSdk`, libraries and build tools:

- Android Photo Picker: https://developer.android.com/training/data-storage/shared/photopicker
- App-specific storage/cache: https://developer.android.com/training/data-storage/app-specific
- Shared media / MediaStore: https://developer.android.com/training/data-storage/shared/media
- MediaStore `IS_PENDING`: https://developer.android.com/reference/android/provider/MediaStore.MediaColumns#IS_PENDING
- Android memory guidance: https://developer.android.com/topic/performance/memory
- Android thermal guidance: https://developer.android.com/about/versions/10/features#thermal
- Android Performance Class: https://developer.android.com/topic/performance/performance-class
- Google Mobile Ads Android setup: https://developers.google.com/admob/android/quick-start
- Google Play Billing integration: https://developer.android.com/google/play/billing/integrate

These are technical references, not permission to add remote image processing or photo storage.

---

**END — CLARITYBOOST AI STUDIO MASTER PROJECT CHARTER v1.2 (PROPOSED FOR OWNER APPROVAL)**
