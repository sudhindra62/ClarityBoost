# CLARITYBOOST AI STUDIO
# MASTER PROJECT CHARTER

**Charter version:** 1.1 — Revised durable project governance  
**Effective date:** 18 November 2026  
**Status:** Proposed replacement for version 1.0; use as the current ChatGPT Project Source after review  
**Project root:** `C:\ClarityBoost_AIStudio`  
**Historical backup location:** `C:\ClarityBoost_AIStudio_backups\CLARITYBOOST_MASTER_PROJECT_CHARTER.md`  
**Application ID:** `com.clarityboost.app`  
**Final decision authority:** The project owner. REA, Antigravity and ChatGPT provide analysis and recommendations; they do not independently authorize destructive changes or external spending.

---

## 0. PURPOSE, AUTHORITY AND DOCUMENT PRECEDENCE

This Charter is the durable product, architecture, quality and safety constitution for ClarityBoost AI Studio. It governs engineering decisions across ChatGPT project conversations, REA analysis, Antigravity implementation, testing and release preparation.

### 0.1 Source-of-truth hierarchy

When instructions or records conflict, apply this order and explicitly report the conflict:

1. Applicable safety, security, platform and legal requirements.
2. The project owner's latest explicit, informed decision.
3. This approved Master Project Charter.
4. The latest independently verified repository state, test evidence and accepted work-package checkpoint.
5. The canonical Android runtime/emulator guide and local governance files.
6. Older reports, prompts, screenshots and historical claims.

A report is evidence to inspect, not proof by itself. The current repository, actual output files, test logs and device behaviour determine what is implemented.

### 0.2 Change control

Do not silently overwrite this Charter or change its core requirements. Proposed changes must include: the section affected, reason, impact, risks, compatibility with prior decisions and rollback plan. Version changes must be recorded in a change log.

The owner may approve a change explicitly. Do not interpret a suggestion, speculative option or technical possibility as authorization for irreversible deletion, data loss, paid cloud provisioning, production deployment or external purchases.

### 0.3 Evidence vocabulary

Every work item must use one of these states:

- **NOT STARTED** — no implementation evidence.
- **IN PROGRESS** — work has begun but is incomplete.
- **IMPLEMENTED, NOT VERIFIED** — source changes exist but required tests/evidence are missing.
- **AUTOMATED TESTED** — named tests passed with reproducible logs.
- **EMULATOR VERIFIED** — complete workflow verified on the canonical emulator.
- **PHYSICAL-DEVICE VERIFIED** — manually tested on a real Android phone, with evidence.
- **ACCEPTED** — all applicable acceptance criteria passed and independent review agrees.
- **BLOCKED** — a named dependency or external action prevents completion.

Never use “complete”, “production-ready”, “100% working”, “zero defects” or “competitor-level” solely because an agent report says so.

---

# PART A — PRODUCT VISION AND NON-NEGOTIABLE OUTCOMES

## 1. Product vision

Build ClarityBoost AI Studio into a professional Android image-enhancement application that produces genuinely improved, natural-looking, high-quality images through a reliable end-to-end user workflow.

Study the publicly observable enhancement capabilities and user workflows of:

- CapCut
- Remini
- VMake

The goal is to independently implement a coherent, competitive set of useful capabilities. The goal is not to copy proprietary code, private APIs, model weights, protected assets or inaccessible server systems.

ClarityBoost should combine suitable original algorithms, legally usable models, on-device processing and—only if justified and approved—a secure remote-inference service. Architecture must be selected based on measured output quality, latency, stability, privacy, licensing, cost and packaging impact.

Do not promise exact equivalence to a proprietary product. Establish comparative quality through controlled, documented experiments using comparable inputs and settings.

## 2. Core visual quality contract

Every relevant enhancement must prioritize:

- Preservation of the original person's identity, facial geometry, proportions, expression, age appearance and distinctive characteristics.
- Preservation of natural skin tone, complexion, freckles, moles and other visible identifying details unless the user explicitly selects a legitimate retouching operation.
- Clear but natural eyes, iris boundaries, eyelashes, eyebrows and hair strands where those details exist in the input.
- Realistic skin texture and pores without plastic smoothing, painted texture or invented detail.
- Natural colour, lighting, contrast, shadows and highlights.
- Clean edge transitions and blending without halos, ringing, seams or cut-out artifacts.
- Preservation of the photograph's composition, pose, background and objects unless a selected feature explicitly changes them.
- No unnecessary generative hallucinations, face reshaping, expression changes or identity substitution.

The output should look like the original photograph after professional enhancement—not a different or synthetically recreated person.

Do not optimize sharpness, pixel count or a single metric at the expense of naturalness and fidelity. When the input does not contain recoverable detail, do not claim that hidden original detail has been recovered with certainty. Clearly distinguish restoration, plausible reconstruction and simple sharpening.

Identity evaluation should use suitable face-embedding similarity metrics where legally and technically appropriate, with known limitations, as well as side-by-side human review. A similarity score alone is not proof of identity preservation.

## 3. Authoritative visual reference and input-image system

The following eight files are the project's primary visual test set in ChatGPT Project Sources. Inspect each actual image, not only its filename or thumbnail.

### 3.1 Expected-output references — REF_01 through REF_06

**Close-up portrait quality**

1. `REF_01_Closeup_Portrait_Quality.png`
2. `REF_02_Closeup_Portrait_Quality.jpg`

Use these to assess close-up face restoration quality: facial proportions, eye detail, eyebrows, eyelashes, skin texture, fine detail, natural colour and edge blending.

**Skin-detail quality**

3. `REF_03_Skin_Detail_Quality.png`
4. `REF_04_Skin_Detail_Quality.png`

Use these as detail-quality references for eyes, iris texture, eyelashes, brows, pores, fine skin texture and realistic local detail. They are not sources from which to copy a person's identity, eye colour or skin features onto another subject.

**Before/after restoration quality**

5. `REF_05_Before_After_Restoration.png`
6. `REF_06_Before_After_Restoration.png`

Use these as visual targets for restoration quality, cleanup, recovered clarity, tonal improvement and natural before/after presentation. Their depicted subjects are not identity templates for the test inputs.

### 3.2 Actual input photographs — TEST_01 and TEST_02

7. `TEST_01_Male_Low_Quality_Input.png`
8. `TEST_02_Male_Low_Quality_Input.jpeg`

These are the actual low-quality male portrait inputs for repeatable manual and automated application testing. Run the real ClarityBoost user workflow on them. Preserve each input subject's identity, expression, face shape, skin tone and visible characteristics.

### 3.3 Critical comparison rules

- REF_01–REF_06 are **expected-output quality references**; TEST_01–TEST_02 are **actual input photographs**.
- Do not feed the reference files into the application as if they were the two test inputs unless a separate test explicitly calls for that.
- Do not copy the identity, eyes, skin characteristics or facial geometry from any reference subject to either male input.
- Do not treat the before/after reference boards as paired ground truth for a different input photograph.
- PSNR/SSIM require a genuine aligned ground-truth pair. These six unrelated references are not mathematical ground truth for TEST_01 or TEST_02.
- Use side-by-side visual assessment for reference comparisons and objective metrics only where their mathematical assumptions are met.
- For old-photo restoration, create or obtain a genuinely damaged/aged test input with appropriate rights. Do not claim that an ordinary male portrait is an old photo if it is not.
- At final visual acceptance, add a broader test suite covering diverse skin tones, ages, lighting, face angles, blur/noise levels, landscapes, group images, non-face images and old photographs.

## 4. Canonical 14-feature catalogue

The final product must support these distinct user-selectable modes, retaining the existing feature IDs where possible:

1. `ai_auto_enhance` — AI Auto Enhance.
2. `ai_face_restoration` — AI Face Restoration.
3. `ai_uhd_upscaling` — UHD Upscaling, including supported 2×/4× options.
4. `ai_denoise` — Denoise.
5. `ai_deblur` — AI Motion Deblur.
6. `old_photo_restoration` — Old Photo Restoration.
7. `ai_colorization` — Black-and-white Photo Colorization.
8. `scratch_removal` — Scratch and Damage Removal.
9. `background_enhance` — Background Enhancement.
10. `ai_beautify` — Portrait Beautification.
11. `color_correction` — Colour Correction.
12. `low_light_enhancement` — Low-Light Enhancement.
13. `jpeg_artifact_removal` — JPEG Compression Artifact Removal.
14. `smart_sharpening` — Smart Sharpening and Detail Recovery.

Evaluate additional genuinely useful public competitor capabilities. Add them only through documented product and architecture decisions; do not inflate the catalogue with duplicate or cosmetic modes.

### 4.1 Feature isolation and truthful capability labels

Each mode must have a defined purpose, input constraints, pipeline, output, quality checks, failure handling and independent test coverage.

Selecting Denoise must not silently trigger Face Restore, Beautify, Colorize or Upscale. Auto Enhance may combine operations according to a documented adaptive plan. A dedicated mode may invoke a prerequisite only when it is an explicit, justified dependency and remains consistent with the user's selection.

Every mode must declare its real capability state, such as:

- `AVAILABLE_NATIVE` — fully implemented using available native processing and verified on the supported device class.
- `AVAILABLE_NEURAL` — a real neural model is available, loaded and executed successfully.
- `MODEL_REQUIRED` — a required model pack must be installed before processing.
- `REMOTE_REQUIRED` — a configured and authenticated remote service is required.
- `PROTOTYPE` — partially implemented and not accepted for production.
- `PLANNED` — not implemented.
- `BLOCKED` — a named dependency prevents use.

Do not brand a classical filter as neural AI. Do not silently replace failed neural inference with an unrelated classical filter and report success. Return observable, actionable errors when required processing cannot run.

---

# PART B — MODEL, PROCESSING AND PACKAGING STRATEGY

## 5. Evidence-based model strategy and removal decision

The historical project contains these model assets:

- `gfpgan_v1.4_deterministic.onnx`
- `gfpgan_v1.4_deterministic.onnx.data`
- `realesrgan_x4.onnx`
- `realesrgan_x4.onnx.data`
- `nafnet_gopro_width32.onnx`

The November WP2A reports provide expected sizes and SHA-256 values. Treat the repository's canonical asset manifest and a fresh physical hash audit as authoritative; do not rely on abbreviated hashes or copied report tables.

The project owner's current preference is to remove unnecessary bundled model files if that is the most reliable path to a working product and a base package below 150 MB. Earlier model integration did not produce the desired practical result during manual phone testing, despite reported automated test passes.

This preference requires investigation—not an assumption that models are necessarily the cause. Determine whether poor outputs are caused by model quality, preprocessing, post-processing, incorrect feature routing, user-workflow integration, resolution handling, model/session lifecycle or other defects.

Evaluate and compare at least these architectures:

**Option A — Model-free/on-device:** optimized native computer-vision pipelines and existing Android infrastructure. Document the quality ceiling and features that cannot reasonably be reproduced with classical methods alone.

**Option B — Lightweight/optional model delivery:** keep the base app small and deliver only genuinely useful, licensed and verified model packs on demand. Support offline inference after download.

**Option C — Secure remote inference:** use a properly configured backend for expensive neural processing, with authenticated HTTPS, privacy controls, quotas, observability, cost controls and a responsive fallback strategy.

**Option D — Hybrid:** keep suitable native processing on-device and use optional models or remote inference only for capabilities that demonstrably need them.

Compare quality, identity preservation, processing time, peak RAM, thermal load, APK/AAB size, total installed storage, offline behaviour, network dependency, privacy, licensing, reliability, operating cost and maintenance burden.

### 5.1 Migration and deletion safeguards

- Do not delete, alter or unbundle protected model assets merely to make a build smaller.
- First verify the actual app path and demonstrate the proposed replacement on TEST_01 and TEST_02 and suitable additional inputs.
- Capture baseline outputs, model hashes, code references, packaging size and current test evidence.
- Create a recoverable Git checkpoint and a separate asset backup/manifest.
- Identify every model reference, injection, registry entry, test, asset-copy path and release-packaging rule.
- Implement and validate replacement processing before removing the old release dependency.
- Test the resulting application with no removed model available, including a clean install and upgrade path.
- Verify no feature falsely reports success when its required replacement or service is unavailable.
- Remove obsolete assets from release packaging only after the migration passes acceptance and the owner approves the change. Retain rollback material until the release is accepted.

Do not claim that removing model files alone creates equivalent neural restoration quality. Learned model behaviour cannot be recreated merely by copying preprocessing or post-processing code.

## 6. Base application package target

Target the **base application package at 150 MB or less where technically feasible**. Report separately:

- Debug APK size.
- Release APK size.
- Android App Bundle size and relevant delivered split sizes where applicable.
- Base download/install footprint.
- Optional model-pack downloads.
- Total installed storage after model packs and caches.

Investigate current supported Play delivery mechanisms and secure HTTPS distribution. A download architecture is not production-ready merely because a downloader class exists; the actual approved storage bucket/CDN, access control, artifact metadata, TLS configuration, integrity checks and operational process must exist.

Do not sacrifice image quality, privacy or reliability solely to meet a package-size number. If the target cannot be reached with a justified architecture, document the actual blocker and quantified trade-off for the owner.

## 7. Model and inference integrity

Where models are retained, enforce:

- Canonical model descriptors, exact sizes and cryptographic hashes.
- SHA-256 verification before use, including multi-file ONNX external data.
- Staging and all-or-nothing publication.
- Preservation and rollback of a prior functioning model pack.
- Correct HTTP range-resumption validation and fresh restart on invalid partial responses.
- Cancellation that safely preserves or discards partial files according to the documented state machine.
- Model version compatibility and storage-space checks.
- Inference leases that prevent file replacement or deletion while sessions use the files.
- Session initialization off the Android main thread.
- One well-defined owner for the shared ONNX environment.
- Deterministic session, tensor, Bitmap and OpenCV Mat cleanup.
- No fake or empty model placeholders and no fabricated download URLs.

Record model provenance, commercial licence, attribution, use restrictions and deployment rights. Do not deploy an asset whose commercial use is not approved.

---

# PART C — COMPETITOR RESEARCH AND INDEPENDENT ENGINEERING

## 8. Authorized competitor research

Investigate publicly observable free and legitimately accessible paid/professional capabilities of CapCut, Remini and VMake using official applications, official distribution sources, public documentation, authorized APK inspection, controlled black-box tests, output comparisons and authorized network observations.

Do not bypass subscriptions, DRM, authentication, licensing or access controls. Do not steal proprietary code, private model weights, credentials or server infrastructure. Do not claim to know inaccessible cloud internals from client APK inspection.

Implement independent equivalents using original code, legally usable models and documented functional requirements.

## 9. Benchmark evidence record

For every competitor test, record:

- Product, platform, app version and subscription tier.
- Exact publicly accessible feature used.
- Input image, rights/source and resolution.
- User settings and selected strength.
- Network conditions and whether processing appears on-device or remote (state uncertainty).
- Processing time and observed wait stages.
- Output dimensions, file format and file size.
- Visible improvements, degradations and artifacts.
- Identity or composition changes.
- Before/after evidence and test limitations.

If a feature cannot be accessed, mark it unknown and state what legitimate access or input is missing. Never invent benchmark results.

## 10. Engineering approach

Inspect the existing code before designing a replacement. Reuse stable architecture and working modules where appropriate. Identify the actual causes of failed manual results by tracing the complete image path from picker URI through ingestion, decoding, orientation, analysis, feature routing, preprocessing, model/algorithm execution, post-processing, encoding, gallery persistence and result presentation.

Do not assume that a passing engine unit test proves the production app calls that engine correctly.

For each feature, document algorithm/model, pipeline stages, input/output constraints, expected quality, performance and memory budgets, cancellation, errors, and end-to-end tests.

---

# PART D — PERFORMANCE, STABILITY AND APPLICATION EXPERIENCE

## 11. Performance target

Target approximately one minute or less for a defined standard workload on defined supported hardware. This is a measurable objective, not a universal guarantee.

Create a benchmark matrix for image resolution, file size, image type and device tier. Measure median and high-percentile latency, decode/preprocessing/inference/post-processing/encoding time, model-load overhead, Java and native memory, CPU usage, thermal behaviour and output quality.

Use graceful lower-tier strategies where required. Never silently lower quality, resolution or processing stages without communicating the actual output constraints.

## 12. Stability and resource safety

Engineer and verify:

- Work queues with bounded concurrency and duplicate-job prevention.
- Background processing; no heavy work on the main thread.
- Resource-aware model/session scheduling.
- Memory admission and adaptive image/tile sizing.
- Reusable buffers only where ownership and cleanup are explicit.
- Deterministic release of OpenCV Mats, Bitmaps, file handles, streams, sockets and ONNX sessions.
- Cooperative cancellation and safe retries.
- Persistent job state and process-death recovery.
- Thermal and low-memory handling.
- Disk-space validation and safe cache cleanup.
- Accurate progress tied to real stages, not fabricated percentages.
- Reliable output encoding, atomic result persistence and gallery export.
- Clear error messages and retry paths.
- No infinite spinner, false success or silent fallback.

Use WorkManager/Room or the architecture already present where appropriate; inspect current implementation before replacing it.

## 13. Gradle/build hang governance

A previous compile command reportedly ran for over one hour without visible progress, and historical hangs reportedly exceeded six hours. The owner manually stopped a stalled command.

Before building, inspect active Gradle/Java processes, current build state, daemon and worker activity, logs, memory pressure, SDK configuration, ADB and emulator status. Prefer a targeted incremental build and capture output to a timestamped log.

If progress stops, diagnose process CPU/time, worker activity and relevant thread/build logs. Do not launch repeated competing Gradle commands or claim progress without evidence. Do not kill a healthy build blindly. Stop only after evidence indicates a genuine stall or resource hazard, preserving diagnostic logs.

## 14. Complete user-facing product workflow

Inspect and complete the existing application rather than assuming screens or services work. The accepted product workflow must cover, where applicable:

- Startup, onboarding and navigation.
- Authentication, account/session persistence, sign-in and sign-out.
- Image picker/camera, runtime permissions and content URI access.
- Input decoding, EXIF orientation, colour space and supported formats.
- Enhancement-mode choice and any intensity controls.
- Scene analysis and adaptive processing plan.
- Real background work and truthful progress.
- Cancellation, retry and recovery.
- Output encoding, resolution selection and metadata handling.
- Before/after comparison.
- Saving to the actual device gallery and verifying that saved file.
- Sharing/export.
- Processing history and result retrieval.
- User settings, privacy and data management.
- Notifications and lifecycle behaviour.
- Accessibility and error recovery.

A screen, button, API class, worker or test fixture is not a working feature until the actual user flow succeeds.

---

# PART E — PERMANENT ANDROID, GIT AND STORAGE GOVERNANCE

## 15. Canonical Android environment — reuse only

The only authorized AVD for routine project validation is:

- AVD name: `ClarityBoost_AndroidStudio`
- Expected serial: `emulator-5554`
- AVD directory: `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd`
- Project SDK: `C:\ClarityBoost_AIStudio\android_sdk`
- Existing ADB server port: `5037`
- Canonical startup script to verify locally: `C:\ClarityBoost_AIStudio\tools\start_clarityboost_emulator.ps1`
- Optional shutdown script to verify locally: `C:\ClarityBoost_AIStudio\tools\stop_clarityboost_emulator.ps1`

The detailed workflow is in `CLARITYBOOST_ANDROID_RUNTIME_ENVIRONMENT.md` and `ClarityBoost-Android-Emulator-Workflow.txt`. The uploaded script references ending in `.ps1.txt` are documentation/source copies, not automatically executable scripts.

### 15.1 Mandatory startup procedure

Before any build/test that needs Android:

1. Read the canonical runtime guide and applicable local `CLAUDE.md` governance files.
2. Verify the actual paths and contents of the existing startup script; do not assume the uploaded copy is identical.
3. Check whether the ADB server on port 5037 is already running.
4. Check `adb devices` and the state of `emulator-5554`.
5. If the canonical device is running and responsive, reuse it without restarting it.
6. If stopped, start the **existing** `ClarityBoost_AndroidStudio` AVD using the verified canonical script, then wait for `sys.boot_completed=1` and verify the serial.
7. Verify actual Android release/API/ABI on the device; do not rely on contradictory historical descriptions (for example, a document may incorrectly label API 36 as Android 12).
8. Preserve existing userdata and app state unless a specific test justifies a controlled action and the owner approves it.

### 15.2 Prohibited actions

Do not create another AVD, download another system image, duplicate the SDK, copy the AVD to another location, create another emulator storage directory, wipe userdata, change the canonical system image, or start/kill healthy ADB/emulator processes unnecessarily. Do not create a second environment for another agent. Any exceptional change requires the owner's explicit approval.

## 16. Git and backup preservation

At the start of each work package, inspect the actual repository root, branch, HEAD, working-tree status, recent history, untracked files and existing patches. Historical branch/commit details in older reports are not guaranteed to describe the current checkout.

Create a recoverable checkpoint before material changes. Preserve uncommitted user work. Never run destructive commands such as `git reset --hard`, `git clean -fd`, mass deletion or broad asset cleanup without explicit owner authorization and a verified recovery plan.

For every major work package, record changed files, rationale, tests, patch/commit identifier, backup location and rollback instructions. Do not claim that a patch was applied or committed unless Git evidence confirms it.

## 17. Security, privacy and licensing

- Release network traffic must use HTTPS/TLS. Cleartext exceptions, if essential for local tests, must be debug-only and narrowly scoped.
- Do not embed private keys, service-account credentials, signing secrets or unrestricted backend secrets in the APK or repository.
- Verify Firebase/backend rules and entitlement checks server-side; never trust a client-only premium flag.
- Request only permissions required for the current feature and supported Android version.
- Keep user photos private by default; document any upload, retention, processing and deletion behaviour.
- Obtain transparent consent for cloud processing and analytics where required.
- Do not sell or repurpose personal images or personal data without a lawful basis, clear disclosure and required consent.
- Respect model licences, attribution requirements, app-store policies, payment policies and competitor access terms.
- Exclude large model files and transient output caches from device/cloud backup where appropriate, while preserving essential user data.

---

# PART F — TESTING, EVIDENCE AND ACCEPTANCE

## 18. Verification levels

Evaluate the actual scope and execute the relevant levels; do not conflate them:

1. Static/source inspection.
2. Unit tests.
3. Integration tests.
4. Instrumentation tests on the canonical emulator.
5. Complete manual workflow on the emulator, including actual output file.
6. Physical Android phone testing.
7. Visual-quality acceptance against REF_01–REF_06 using TEST_01–TEST_02 and a broader test set.
8. Release/build/packaging validation.

Physical-device testing is mandatory before declaring real-user acceptance. Emulator success alone is insufficient.

## 19. Image-quality and output acceptance

For each applicable feature and test input:

1. Preserve the original file and record its hash, dimensions, format and metadata relevant to the test.
2. Import it through the real app picker or the documented genuine user workflow.
3. Select the actual enhancement feature in the UI.
4. Observe actual processing state and truthful progress.
5. Capture the actual generated output from the app's output path/gallery.
6. Confirm it exists, opens, has valid encoding, expected dimensions and is not merely a copy of the input falsely marked as enhanced.
7. Compare input/output side by side and at 100% crop for fine detail.
8. Compare appropriate output qualities to the six references without copying their subjects' identity.
9. Evaluate identity, face shape, expression, skin tone, eyes, eyelashes, pores, hair, edges, background and artifacts.
10. Record latency, peak memory where available, device/API/ABI, feature ID and logs.
11. Repeat after navigating away, reopening the app and testing cancellation/retry where relevant.

Use PSNR/SSIM only for correctly aligned input/ground-truth pairs. Use suitable perceptual/identity metrics only with documented methodology and limitations. Do not treat sharpness gain, model execution or a successful test assertion as sufficient evidence of pleasing image quality.

## 20. Required work-package report

Every major work package must provide:

- Objectives and scope.
- Repository branch and exact HEAD before/after.
- Files inspected and changed.
- Root causes found.
- Design and implementation decisions.
- Model/algorithm/license provenance where relevant.
- Build commands and actual exit codes.
- Test classes, test counts, pass/fail/skip/error totals and raw report/log paths.
- Emulator/phone identity and configuration.
- Actual input and output file paths, hashes, dimensions and sample evidence.
- Visual and quantitative quality assessment with limitations.
- Latency, memory and package-size measurements.
- Remaining defects, blockers and risk register.
- Rollback/checkpoint information.
- Independent acceptance matrix and explicit verdict.

No PASS without reproducible evidence. Report failed and skipped tests honestly.

---

# PART G — MASTER WORK-PACKAGE ROADMAP

## 21. Roadmap and sequencing

The historic ten-stage roadmap in Charter v1.0 remains useful as a high-level grouping, but it is not the current detailed execution tracker. The following work-package sequence reconciles the newer WP0–WP11 plan. The latest repository and accepted evidence determine exact status.

### WP0 — Baseline audit and preservation

Inspect source tree, Git, backups, build configuration, existing feature implementations, device environment, model assets and user-facing workflow. Secure a non-destructive checkpoint. The November 16 reports claim completion; independently re-verify against the current checkout.

### WP1 — Phase 6.1 defect corrections

Review the reported NAFNet failure fallback, registry truthfulness, independent face-mask test, upstream provenance/licensing, paired PSNR/SSIM and true mid-inference cancellation. The November 16 report claims full pass; verify source and evidence.

### WP2A — Model-pack integration

Review `ModelPackManager`, `ModelAssetManager`, engine integration, hash checks, download resumption, transactionality, leases and offline resolution. Initial report was conditional pending delivery infrastructure.

### WP2A.1 — Engineering closure

Review reported integrity, multi-file transaction, asynchronous initialization, tile geometry, memory lifecycle, manifest security and 31/31 test evidence.

### WP2A.2 — Critical model-pack corrections

Review reported same-size/timestamp-forgery detection, replacement rollback, HTTP 206 socket handling, lease/session concurrency, async initialization, 27 tile dimensions, memory and security. The November 17 report claims 37/37 tests passed. Treat this as a reported checkpoint and verify its actual source, logs and patch in the current checkout.

### WP2B — Model strategy, package size and deployment decision

This is the next model/packaging decision package unless the current repository audit finds an earlier unresolved blocker. Measure real APK/AAB and installed footprint; investigate removal versus optional model delivery versus remote/hybrid inference. Prove replacement quality before removing models. No CDN or cloud service may be called production-ready until actually provisioned and tested.

### WP3 — Competitor research and implementation specification

Complete lawful public-capability benchmarking of CapCut, Remini and VMake. Produce a feature-by-feature implementation specification, benchmark ledger, evidence limitations and architecture recommendation.

### WP4 — Canonical enhancement engine and 14-feature implementation

Implement the genuine scene analysis, adaptive planning, feature-specific pipelines, native/neural/remote routing and quality controls. Every advertised mode must do its real work and expose truthful readiness and errors.

### WP5 — Complete end-to-end user workflow

Connect picker, image ingestion, ViewModel, worker/queue, processing engine, progress, cancellation, encoding, gallery saving, history and before/after display. Verify actual user-selected images reach the intended engine.

### WP6 — Crash, ANR, lifecycle and performance reliability

Address application closure, hangs, process death, native memory leaks, OOM, concurrency, thermal behaviour, job recovery, low storage, real latency and truthful progress.

### WP7 — Visual quality and paired-image acceptance

Run the eight canonical visual files through the genuine workflow. Compare against reference targets, preserve identity, diagnose poor output, improve algorithms and extend test coverage. Add genuinely aligned ground-truth data for objective metrics where available.

### WP8 — Complete application and product acceptance

Verify every screen, navigation path, account/session operation, settings, permissions, export/share, history, accessibility and backend integration. Run full regression and physical-phone acceptance. No monetization gate may pass while core enhancement is still fake, incomplete or unreliable.

### WP9 — Production security, packaging and release readiness

Complete backend security, data protection, privacy, legal/licensing checks, crash reporting, release build, signing configuration, APK/AAB optimization, store compliance and deployment documentation. The base package target is 150 MB or less where feasible; report measured sizes.

### WP10 — Monetization

Only after WP8 core product acceptance and WP9 security/payment prerequisites are satisfied, implement appropriate free/premium plans, rewarded ads, credits/quotas, subscriptions, Google Play Billing, entitlement verification, purchase restoration, expiry/cancellation and payment error recovery. Use compliant payment and advertising flows; do not trust client-only entitlements.

### WP11 — Final release and operations

Complete signed release artifacts, production deployment, store listing/compliance, monitoring, support, analytics with privacy controls, incident response, maintenance and post-release regression.

### 21.1 Phase gate rule

Work packages may combine independent research and implementation tasks where this saves time, but dependencies must remain ordered. Do not start a dependent package while its prerequisite is materially unresolved. At each gate, the independent reviewer must inspect code, actual outputs, tests, device evidence and risks—not just the agent's report.

---

# PART H — REA, ANTIGRAVITY AND CHATGPT WORKING AGREEMENT

## 22. REA and Antigravity responsibilities

Treat REA and Antigravity as one coordinated engineering team with independent checks:

- **REA:** investigate observable requirements, image-processing methods, model/algorithm options, architecture, quality trade-offs, performance and risk. Challenge unsupported claims and review implementation evidence.
- **Antigravity:** inspect and modify the actual repository, connect existing app architecture, implement source changes, run builds/tests on the canonical environment and produce real output artifacts and logs.
- **ChatGPT:** act as project engineering controller, reconcile source documents, maintain roadmap and evidence status, challenge inconsistencies and prepare complete executable prompts for REA/Antigravity.
- **Owner:** approve destructive migrations, external infrastructure/spending, release decisions and scope changes.

A generated image, notebook output, demo screen, test fixture or emulator-only mock does not count as the actual ClarityBoost app output.

## 23. Required format for every Antigravity + REA master prompt

Each prompt must state:

1. Exact work-package objective and dependency.
2. Governing Charter and source documents to read.
3. Current repository/branch/HEAD to verify.
4. Files and call sites to inspect before edits.
5. Root-cause questions and expected analysis.
6. Competitor capability/REA research scope and lawful boundaries.
7. Target architecture and feature behaviour.
8. Specific implementation tasks and integration points.
9. No-touch/protected files, assets and environment rules.
10. Backup, Git and rollback requirements.
11. Build/test commands with bounded logging and stall diagnostics.
12. Canonical emulator use and physical-device requirements.
13. Actual-image input/output capture and reference mapping.
14. Objective metrics and human visual review methodology.
15. Performance, memory, privacy, security and licence checks.
16. Deliverables, reports, patch/commit details and evidence paths.
17. Acceptance criteria, status classification and stop boundary.

Prompts should be comprehensive enough to execute the related work as a coherent package, but must not ask agents to make irreversible decisions beyond their authorization. Avoid repeated broad audits when a focused verification is sufficient.

---

# PART I — MONETIZATION AND RELEASE GATES

## 24. Monetization gate

Monetization is not a substitute for working product functionality. Do not implement paywalls or premium claims around nonfunctional features.

Before WP10, confirm:

- Core supported enhancement modes genuinely work from the app UI.
- Output is visibly improved on the approved test set.
- Identity and naturalness checks pass.
- Physical-device user journey succeeds.
- Processing latency and failure behaviour are measured.
- App stability and security acceptance pass.
- Backend infrastructure required for accounts, entitlements or cloud inference exists and is secured.

Monetization may include free and premium tiers, rewarded advertising, credits, subscriptions and appropriate payment methods, subject to platform rules and the owner's approval. Provide transparent prices, renewal terms, cancellation, restore-purchase and refund/support paths.

## 25. Final release gate

Before declaring production release readiness, provide a complete working release candidate, signed build, measured package/install sizes, feature acceptance matrix, real-device image-quality evidence, security/privacy/licence review, crash/ANR and performance results, regression evidence, release/rollback plan and operations documentation.

Do not describe the app as production-ready if signing, backend configuration, store compliance, real-device verification or any critical user workflow remains blocked.

---

# PART J — PROJECT SOURCE FILES AND CONTINUITY

## 26. Required durable project sources

In the ChatGPT Project, keep this Charter as a **Source file**, alongside:

- `master-prompt-1.txt`
- `master-prompt-2.txt`
- `master-prompt-3.txt`
- `charter-master-prompt.txt` (historical v1.0 copy; retain as archive, clearly label superseded once v1.1 is approved)
- `clarityboost-android-runtime-env.txt`
- The emulator workflow and canonical startup/shutdown script references
- `REF_01` through `REF_06`
- `TEST_01` and `TEST_02`
- Latest accepted WP reports, patches and evidence index

Project Settings → Instructions should contain only concise standing directions to consult these Sources, follow this Charter, preserve the environment and verify evidence. Do not paste the entire long Charter into the limited Instructions field.

A new project conversation should begin by asking ChatGPT to read all relevant Sources, confirm their availability and reconcile the latest verified checkpoint before generating an implementation prompt. Do not assume that every separate conversation automatically has every other conversation's full context; make the Sources and an up-to-date evidence/continuation report the durable handoff.

## 27. Charter change log

### Version 1.1 — 18 November 2026

This revision preserves the sound product, visual-quality, feature-isolation, competitor-research, performance, security and independent-supervision principles of version 1.0, while clarifying:

- The exact six REF output files and two TEST input files and their roles.
- The need to preserve identity without copying reference subjects' features.
- The current model-removal/optional-delivery/remote/hybrid decision framework, while retaining migration and rollback safeguards.
- The full five-file historical model asset set, including NAFNet.
- The current WP2A/WP2A.1/WP2A.2 reported checkpoint and the next WP2B decision package, subject to independent verification.
- The detailed WP0–WP11 continuation roadmap through monetization and release.
- Canonical emulator/ADB identity, paths, startup-script verification and prohibition on duplicate AVDs/SDKs.
- Git preservation, Gradle stall diagnostics, actual app output validation and physical-phone acceptance.
- ChatGPT Project Sources versus the concise Project Settings Instructions field.

### Version 1.0 — 9 November 2026

Original durable project baseline. Retain an unmodified archival copy for traceability.

---

**End of ClarityBoost AI Studio Master Project Charter v1.1.**
