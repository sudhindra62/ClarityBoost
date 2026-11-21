# CLARITYBOOST AI STUDIO
# MASTER PROJECT CONTINUITY ADDENDUM — COMPLETE ENGINEERING RULEBOOK, HISTORICAL CONTEXT & IMPLEMENTATION CONTROL

**Document Type:** Master Prompt 2 — Mandatory Companion to the Original Project Handoff  
**Project:** ClarityBoost AI Studio  
**Purpose:** Preserve all additional project knowledge, engineering decisions, historical defects, user expectations, verification requirements and implementation instructions that must survive the transition to a new ChatGPT conversation.

**Governing instruction:** This document and Master Project Handoff 1 must be read together. Neither document replaces the other. In case of overlapping instructions, follow the more specific engineering requirement, preserve existing project work, and ask the user only when an actual decision cannot safely be inferred.

**On-device alignment revision:** This is the architecture-aligned edition of Master Prompt 2. All non-conflicting historical context, technical instructions, reference protocols, checklists and roadmap content are retained. Only provisions that could permit cloud image processing, image upload, persistent duplicate media storage or a conflicting image-data workflow have been surgically clarified or replaced. The On-Device-First Architecture Charter v1.0 remains the mandatory architecture addendum. Consolidated Charter v1.2 is marked Proposed in the supplied document and must remain proposed until the project owner explicitly approves it.

---

# PART 1 — HOW TO USE THESE TWO MASTER PROMPTS

The new ChatGPT conversation must treat the two documents as one combined project specification.

Master Prompt 1 establishes:
- Product vision.
- Overall architecture.
- The fourteen canonical features.
- Model strategy.
- Competitor research.
- Work-package roadmap.
- Visual quality expectations.
- Monetization goals.
- General preservation and safety rules.

Master Prompt 2 adds:
- Detailed project history.
- Specific previously encountered mistakes.
- Actual source files and scripts that require inspection.
- Detailed Android runtime constraints.
- Important infrastructure and integration dependencies.
- Image-reference handling rules.
- Stronger manual-acceptance requirements.
- Evidence standards.
- Additional performance, security and reliability requirements.
- A more precise procedure for continuing work across multiple ChatGPT conversations.

**Do not interpret this second prompt as an instruction to start another independent project.**

Continue the same existing ClarityBoost AI Studio repository.

The first response in the new conversation should acknowledge both documents and establish the current checkpoint.

Then inspect the additional files supplied by the user.

---

# PART 2 — COMPLETE HISTORICAL CONTEXT THAT MUST NOT BE LOST

## 2.1 Why this project became a reverse-engineering project

The original intention was to develop an Android application with AI-based image-enhancement features using existing ONNX models and computer-vision algorithms.

The project integrated GFPGAN, Real-ESRGAN and NAFNet.

However, the user encountered a major problem.

Even after several successful Antigravity and REA reports, builds and emulator tests, the actual image-enhancement results obtained when manually testing the installed application on a phone were not satisfactory.

The output could look noticeably worse than expected.

The application also had problems such as:

- Closing during image enhancement.
- Getting stuck during processing.
- Excessively long processing.
- High APK size.
- High storage consumption.
- Poor facial restoration.
- Insufficiently detailed output.
- Processing that appeared successful in automated reports but was not satisfactory in real usage.
- Possibility of different processing paths being used by automated tests and the actual application.

This is the reason the project shifted towards studying the publicly observable enhancement capabilities of CapCut, Remini and Vmake.

The user wants a genuinely functional application, not an application that merely contains model files.

## 2.2 The user's explicit preference about model files

The user originally integrated large models because they expected the models to improve the application.

After manually testing the results, the user became dissatisfied with the actual quality.

The user subsequently suggested removing the model files and proceeding with a reverse-engineered architecture.

This is an important preference.

Do not defend the existing model architecture merely because it required substantial development effort.

Evaluate the entire architecture and determine whether the model files are actually helping achieve the product goal.

The preferred outcome is:

- A smaller application.
- A genuinely working enhancement engine.
- Natural and highly detailed outputs.
- No unnecessary model dependencies.
- Reliable feature routing.
- No application closure.
- Approximately one-minute processing for standard supported workloads.
- All image processing performed on the user's own Android device.
- No image upload, cloud inference, server-side enhancement or persistent duplicate image storage.

If the existing models cannot deliver acceptable results and another suitable **on-device** architecture is more practical, recommend replacing them. Any replacement must execute locally on the user's phone. Do not use cloud inference or upload user photographs as a replacement, fallback, experiment or performance shortcut.

However, never create a situation in which all model files are deleted and their functionality is replaced with fake filters.

The replacement must exist, compile, execute and produce valid outputs through the actual on-device application workflow before the old implementation is retired. Optional delivery of licensed model-weight artifacts to the user's device may be evaluated, but only the model artifacts may be downloaded; user photographs must never be transmitted, and all inference must remain local.

## 2.3 Why automated test success is insufficient

Earlier implementation reports repeatedly declared the enhancement system fully functional.

Yet manual testing exposed the discrepancy.

The new ChatGPT must investigate this possibility at every layer:

1. Does the test invoke the actual production feature?
2. Does the test use the real enhancement engine?
3. Does the test use the same image dimensions and colour format?
4. Does the test use the same feature parameters?
5. Does the test exercise the same scene-analysis logic?
6. Does the actual app use the same model or processing engine?
7. Is the test bypassing the ViewModel?
8. Is the test bypassing WorkManager?
9. Is the actual output encoded differently?
10. Is the final image being replaced by an original or cached image?
11. Is the output bitmap being recycled before display?
12. Does the Gallery contain the actual enhanced output?
13. Does the manual result match the automated test artifact?

If any of these differ, investigate the discrepancy.

Do not assume that the model itself is the only possible cause of bad output.

There could also be problems with:

- RGB/BGR conversion.
- Pixel normalization.
- Image rotation.
- Tensor channel order.
- Model input resizing.
- Model output denormalization.
- Face-landmark alignment.
- Inverse affine warping.
- Image masks.
- Output blending.
- JPEG compression.
- Bitmap lifecycle.
- Wrong feature-ID routing.
- Incomplete stage execution.
- Incorrect output persistence.

The objective is to identify the actual root cause.

---

# PART 3 — PRESERVE THE ENTIRE EXISTING CODEBASE AND THE ORIGINAL 27-FILE WORK

The user previously supplied screenshots indicating that a substantial implementation changed twenty-seven files.

The screenshot showed:

**27 files changed, approximately +1,945 additions and -58 deletions.**

Some of the visible Kotlin files included:

- `EndToEndDeblurWorkflowTest.kt`
- `OrtDeblurrerParityTest.kt`
- `ProductionPipelineParityTest.kt`
- `EnhancementRegistry.kt`
- `EnhancementStageExecutor.kt`
- `ModelAssetManager.kt`
- `OrtDeblurrer.kt`
- `OrtFaceRestorer.kt`
- `LocalImageEnhancer.kt`
- `SceneAnalyzer.kt`

The Python scripts visible in another screenshot included:

- `check_img.py`
- `check_up_down.py`
- `download_nafnet.py`
- `export_and_verify_parity.py`
- `inspect_nafnet_pth.py`
- `print_all_keys.py`
- `pull_outputs.py`
- `save_embedded.py`
- `test_nafnet_load.py`

There were also documentation and acceptance-gate files.

These are only the files visible in the screenshots. The actual Git change list and patch must be inspected to establish all twenty-seven files.

## 3.1 Mandatory full change-set audit

Do not review only the ten visible Kotlin files.

Read the complete relevant Git diff.

Inspect:

- Every changed Kotlin file.
- Every new Kotlin file.
- Every removed file.
- Every Python script.
- Every Gradle file.
- Every Android manifest.
- Every resource file.
- Every model descriptor.
- Every unit test.
- Every instrumentation test.
- Every documentation file.
- Every patch.

Determine why each file was created or modified.

Classify every change as:

- Required and correct.
- Required but incomplete.
- Incorrect.
- Redundant.
- Test-only.
- Documentation-only.
- Unused.
- Potentially dangerous.
- Requires further verification.

Pay special attention to whether test-only code has accidentally entered the production application.

## 3.2 Never use reports as a substitute for source inspection

Reports describe what another agent claims to have accomplished.

The source code determines what was actually implemented.

The test logs determine what was executed.

The installed APK determines what the customer receives.

The manually produced image determines whether the visual requirement is actually satisfied.

Use all four sources of evidence.

---

# PART 4 — ADDITIONAL SOURCE FILES AND ANDROID INTEGRATION REQUIREMENTS

The following areas were discussed or modified during earlier project development and must not be overlooked.

## 4.1 AndroidManifest.xml

The project has had multiple versions of the Android manifest.

The earlier manifest contained:

`android:usesCleartextTraffic="true"`

inside the main application manifest.

A later implementation moved the exception into the debug manifest and set the production manifest to HTTPS-only.

Inspect the actual merged manifests rather than relying on individual XML files.

Check:

- Application class.
- Permissions.
- Notification permission.
- Image and video permissions.
- Foreground-service permissions.
- FileProvider.
- WorkManager foreground service.
- Custom initialization provider.
- Firebase messaging service.
- Notification receiver.
- MainActivity.
- Custom URI schemes.
- HTTPS App Links.
- Backup configuration.
- Data extraction configuration.
- Release and debug differences.

Use Android's modern photo picker where appropriate, avoiding unnecessary broad storage permissions.

Do not request access to video or all images if the actual feature does not require it.

## 4.2 Custom initialisation and provider removal

Previously supplied manifests removed automatic Firebase and AdMob initialization providers and modified AndroidX Startup and WorkManager initialization.

This is an important integration risk.

Check the actual initialization architecture.

Verify that:

- Hilt is initialized correctly.
- Firebase is initialized exactly once.
- Analytics and Crashlytics are initialized as intended.
- Mobile Ads are initialized correctly where required.
- WorkManager uses the intended configuration.
- Any manually disabled provider has an intentional alternative.
- The custom `TimberInitializer` does not cause startup-order problems.

Do not remove an initialization provider without proving how its responsibilities are handled elsewhere.

## 4.3 FileProvider

Inspect:

- Provider authority.
- `file_paths.xml`.
- URI permission grants.
- Export and share functionality.
- External app access.
- Temporary file cleanup.

The user must be able to share the enhanced image without exposing internal storage paths.

## 4.4 App Links and deep links

The supplied manifest previously included:

- `clarityboost://`
- `aienhancer://`
- `https://aienhancer.app`
- `https://clarityboost.app`

Verify that those links route to actual application destinations.

Check domain verification, appropriate intent handling and invalid-link behaviour.

Do not leave advertised deep links that lead nowhere.

## 4.5 Notifications

Inspect:

- Firebase Cloud Messaging.
- Notification channels.
- Notification action receiver.
- Android 13+ notification permission.
- Processing progress notifications.
- Cancel-action behaviour.
- Notification cleanup after completion.

A processing notification must correspond to a real running enhancement job.

Do not show false completion notifications.

## 4.6 AdMob

The previously supplied manifest used the Google test application ID:

`ca-app-pub-3940256099942544~3347511713`

This must not be mistaken for a production publisher ID.

Inspect the existing AdMob architecture and use actual production identifiers only when the user's legitimate AdMob account and configuration are available.

Keep test and production configurations separate.

Ad failures must not crash image processing or prevent normal navigation.

## 4.7 Firebase and crash reporting

The earlier manifest contained metadata disabling Firebase Performance and Crashlytics collection.

Audit the complete project configuration.

Determine which diagnostic services are active, which are intentionally disabled, and which are required for production.

Crash diagnostics should be useful without collecting private image content or unnecessarily sensitive data. No Firebase, analytics, crash-reporting or diagnostic component may receive original photographs, enhanced outputs, thumbnails, previews, face crops, masks, embeddings, image URLs/content URIs or image-derived personal data. Keep telemetry to non-image job identifiers, feature names, timings, dimensions where safe, status and error codes.

Use privacy-conscious telemetry and clear diagnostic logging.

---

# PART 5 — MODEL ARCHITECTURE: ADDITIONAL TECHNICAL WARNINGS

This section extends the model strategy in Master Prompt 1.

## 5.1 Historical frozen model hashes

The previous reports recorded these canonical values:

**GFPGAN**

`gfpgan_v1.4_deterministic.onnx`

- Bytes: `1,019,490`
- SHA-256:

`9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB`

`gfpgan_v1.4_deterministic.onnx.data`

- Bytes: `340,197,376`
- SHA-256:

`B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D`

**Real-ESRGAN**

`realesrgan_x4.onnx`

- Bytes: `2,111,143`
- SHA-256:

`1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C`

`realesrgan_x4.onnx.data`

- Bytes: `66,737,664`
- SHA-256:

`E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444`

**NAFNet**

`nafnet_gopro_width32.onnx`

- Bytes: `70,405,487`
- SHA-256:

`F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5`

The associated PyTorch checkpoint was reported as:

`NAFNet-GoPro-width32.pth`

- Reported bytes: `68,671,121`
- SHA-256:

`19394E6155D12EF6371D1D57496F87F0EC88F92BDFFA27C0792690722D5D1A5C`

These values are historical reference values, not instructions to recreate or re-export the models.

If assets are preserved, independently confirm the actual hashes before any operation.

## 5.2 ONNX Runtime shared environment

An earlier defect involved one inference engine closing `OrtEnvironment` while another engine still depended on it.

The historical correction was to close each engine's own ONNX session without destroying the process-wide shared environment.

Inspect this again.

Ensure that:

- The shared runtime is owned correctly.
- Engine sessions are independent where intended.
- Session teardown does not invalidate other engines.
- Inference cannot continue against a released session.
- Session recreation is safe.
- Multiple feature requests cannot cause unsafe concurrent session access.

## 5.3 Model integrity versus processing performance

One historical implementation relied on file length and modification time to cache verified models.

Another implementation attempted full SHA-256 verification each time an existing file was prepared.

Both strategies have consequences.

A full hash of a 340 MB file can create a substantial delay.

An unchecked metadata cache can allow a same-size modified file to be accepted.

Design a defensible integrity strategy based on actual threat assumptions.

For example, distinguish:

- Model installation verification.
- Cold-start verification.
- Verification before a new session loads.
- Repeated model-state queries.
- Cached verification within a process.
- Forced recovery after suspicious changes.

Do not pretend file timestamps alone provide cryptographic verification.

Do not blindly calculate several hundred megabytes of hashes on every image-processing request if a safe and more efficient lifecycle design is available.

Measure the actual verification overhead.

## 5.4 Transactional model installation

GFPGAN and Real-ESRGAN use two-file model packs.

Never allow a graph file from one version to be combined with external data from another version.

If the model architecture is retained:

- Stage all artifacts.
- Validate every artifact.
- Preserve the prior valid pack.
- Verify all files before publication.
- Prevent replacement under an active lease.
- Provide recoverable publication.
- Keep installation state consistent.
- Re-test failed installation and rollback.
- Treat any optional network delivery as **model-weight/artifact delivery to the user's device only**; it is not image upload, cloud inference or a user-media storage service.
- Execute all model inference locally on the user's device after the artifact is installed.
- Never include user photographs, image crops, thumbnails or image-derived data in model-download or telemetry requests.

## 5.5 Licensing and attribution

The historical reports referred to NAFNet and BasicSR licensing.

Before redistributing any model, code or derived weights, independently verify:

- Official repository.
- Checkpoint source.
- Model licence.
- Training and dataset restrictions.
- Exported model provenance.
- Required attribution.
- Third-party notices.
- Commercial-use terms.

Do not assume that an architecture licence automatically proves that every separately hosted checkpoint or dataset may be redistributed without restrictions.

---

# PART 6 — REA AND ANTIGRAVITY WORKFLOW

The user relies on Antigravity and REA to implement changes in the actual development environment.

ChatGPT's responsibility is to provide the engineering direction, review the evidence and generate the next implementation prompt.

## 6.1 Historical REA setup

The user previously used:

`https://github.com/morluto/rea.git`

The recorded installation command was:

```powershell
npx rea-agents@latest setup
```

Previously reported environment:

- Node.js `v24.22.2`
- npm `11.13.0`
- Git `2.53.0.windows.2`
- REA server `6.8.0`
- REA package `rea-agents@6.8.0`
- Reported catalogue: 229 MCP tools and 175 CLI commands.

These are historical values. Check the actual installed environment before assuming they remain unchanged.

A previous diagnostic identified missing prerequisites for APK-analysis tooling:

- JADX MCP Server.
- Apktool.
- `adb.exe` on PATH.

Later documentation reported that the configured SDK and ADB executable were operational.

Do not reinstall these tools automatically.

Check whether a requirement is actually necessary for the current task.

## 6.2 Correct use of REA

REA must be used for systematic repository inspection, investigation and implementation assistance.

Use it to:

- Explore existing architecture.
- Identify feature entry points.
- Trace execution routes.
- Investigate call graphs.
- Find unused code.
- Identify dependencies.
- Investigate competing implementations within the project.
- Inspect application-owned APKs where useful.
- Audit Android behaviours.
- Compare actual implementation and documentation.
- Track changes.
- Coordinate focused agents where supported.

Do not use reverse engineering as an excuse to rewrite the entire application unnecessarily.

## 6.3 Use multiple agents intelligently

Where REA and Antigravity support multi-agent work, assign separate responsibilities.

Suggested responsibilities:

**Agent A — Architecture Investigator**

Inspects the existing project and identifies production feature routes.

**Agent B — Computer Vision Researcher**

Studies the selected competitor capability and relevant technical literature.

**Agent C — Android Engineer**

Implements Kotlin and Compose integrations.

**Agent D — Image Processing Engineer**

Implements native or neural algorithms and image-quality validation.

**Agent E — QA Engineer**

Builds test cases and verifies actual output.

**Agent F — Independent Reviewer**

Checks the implementation, reports and evidence independently.

Do not allow multiple agents to edit the same production files simultaneously without an explicit coordination mechanism.

Avoid uncontrolled parallel Gradle builds.

Have one final integration owner review the combined diff.

## 6.4 Competitor testing boundaries

Research only publicly observable capabilities, legitimate demonstrations, public documentation and permitted user workflows.

Do not extract private proprietary source code, bypass access controls or copy protected model weights.

The output should be an independently implemented ClarityBoost architecture.

---

# PART 7 — THE REFERENCE IMAGE PROTOCOL MUST BE FOLLOWED EXACTLY

This section is especially important.

The user has already discussed multiple generations of reference images and has specifically instructed that the images be provided to Antigravity in a particular order.

Do not change the meaning of that sequence.

## 7.1 The four-image portrait experiment

When the task involves portrait restoration or close-up face-quality benchmarking, use this precise order:

**IMAGE 1 — NEW ULTRA-DETAILED CLOSE-UP PORTRAIT**

The female portrait with visible freckles, detailed skin, clearly defined eyes and realistic facial texture.

Purpose:
- Overall portrait restoration quality.
- Natural facial appearance.
- Visible skin detail.
- Facial proportions.
- Clear eyes.
- High-resolution facial texture.

**IMAGE 2 — NEW EYE AND SKIN DETAIL REFERENCE**

The detailed close-up image showing one eye, eyelashes, eyebrow, skin texture and surrounding facial detail.

Purpose:
- Eye micro-detail.
- Iris.
- Pupil.
- Eyelashes.
- Eyebrow strands.
- Pores.
- Natural skin texture.

**IMAGE 3 — NEW BEFORE/AFTER RESTORATION TARGET**

The image containing the old damaged portrait on the left and its restored appearance on the right.

Purpose:
- Old-photo restoration.
- Surface-damage recovery.
- Natural restoration.
- Improved facial clarity.
- Before-and-after visual quality.

**IMAGE 4 — ORIGINAL LOW-QUALITY MALE INPUT**

The previously supplied blurry male close-up portrait.

Purpose:
- This is the actual image to be processed.
- Analyse its quality.
- Enhance this person's actual photograph.
- Produce a new output using ClarityBoost.

### Critical instruction

The first three images are references for the expected output quality.

The fourth image is the genuine input photograph.

Do not use the first three as the input to the male restoration experiment.

Do not transplant the female references' eyes, nose, skin or identity into the male output.

Preserve the fourth image's actual identity and expression.

The output must be derived from the fourth image using the actual application processing pipeline.

The owner-supplied REF and TEST files are benchmark fixtures for controlled development and local validation. Keep their image bytes in the owner's local project/test environment and process them locally. Do not send customer photographs or benchmark image bytes to remote inference APIs, cloud image services, analytics/crash services or external agents. Agent prompts may identify the exact fixture filenames and describe the required visual properties; any pixel-level inspection must occur locally in an approved environment that does not transmit the image content.

## 7.2 Old November 10 images

The historically documented images remain important.

Preserve:

`closeup_portrait.jpeg`

Use as a genuine portrait-restoration input.

`portrait_source_november10.jpg`

Use as a second real portrait input and for controlled testing.

`skin_detail_reference_november10.jpg`

Use as an additional natural skin-detail reference, not as a source of identity or facial attributes to transfer to someone else.

`before_after_restoration_target_november10.jpg`

Use as an old-photo visual target board, not as the normal source image for a portrait enhancement test.

The older image strip containing four thumbnails also included a male low-quality portrait.

The user explicitly preferred that male image as a test input rather than treating all the older thumbnails as equally good output references.

Retain the original male file as a test case.

Do not invent a filename for the newer generated reference images. Once the actual files are saved, assign and record their real filenames.

## 7.3 When reference images are necessary

Use the references for:

- Face restoration.
- Portrait enhancement.
- Skin-detail inspection.
- Eye-detail validation.
- Natural texture evaluation.
- Old-photo restoration.
- Final visual-quality acceptance.
- Comparing reference-quality characteristics to actual application outputs.

## 7.4 When reference images are not necessary

Do not repeatedly attach them when working on:

- Model-pack integrity.
- Gradle compilation.
- ADB and emulator recovery.
- Firebase initialization.
- Authentication.
- Billing.
- App permissions.
- WorkManager configuration.
- Crash recovery.
- Backend implementation.
- HTTP model downloads.
- General navigation.

For those tasks, code, logs, manifests, architecture diagrams and test evidence are more appropriate.

## 7.5 Additional reference images for future work

When the project reaches WP7, create a structured benchmark reference library where useful.

Required categories:

1. Close-up natural portrait.
2. Low-resolution face.
3. Motion-blurred portrait.
4. Defocused portrait.
5. Eye-detail macro.
6. Natural skin texture.
7. Old damaged portrait.
8. Scratched old photograph.
9. Grayscale portrait.
10. Underexposed portrait.
11. High-noise photograph.
12. JPEG-compressed image.
13. Low-resolution landscape.
14. Detailed architecture.
15. Natural scenery.
16. Product photograph.
17. Portrait with complex background.

Every image must have a recorded purpose.

Never transfer one individual's identity to another.

---

# PART 8 — IMAGE ENHANCEMENT MUST BE BASED ON ACTUAL IMAGE ANALYSIS

A major expectation is that ClarityBoost must choose the right processing logic rather than simply executing one generic enhancement sequence on every photograph.

Implement a scene-adaptive system.

## 8.1 Initial image analysis

For every supported input, analyse relevant characteristics such as:

- Dimensions.
- Orientation.
- Colour format.
- Exposure.
- Brightness distribution.
- Contrast.
- Noise.
- Blur.
- Compression artefacts.
- Face presence.
- Face count.
- Face size.
- Foreground/background.
- Image quality.
- Available device memory.

Use the analysis to decide which stages are suitable.

## 8.2 Adaptive feature planning

The enhancement plan must depend on the requested feature and the image characteristics.

Examples:

A photograph that is already bright and clear should not receive excessive brightness, sharpening and saturation.

A dark noisy photograph should not receive aggressive sharpening before its noise problem is addressed.

A portrait should receive appropriate face-aware processing while preserving the surrounding image.

An old photograph with visible damage should receive damage repair before its final tonal treatment.

A compressed image should receive suitable deblocking and artefact reduction.

A motion-blurred image should not be advertised as restored through mere unsharp masking.

## 8.3 Processing order

The engine should define a proper sequence for each feature.

For example, a possible portrait-restoration sequence is:

1. Decode and normalise input.
2. Analyse scene.
3. Detect face.
4. Estimate image quality.
5. Select enhancement strength.
6. Apply appropriate noise control.
7. Execute face restoration.
8. Blend face and surrounding image carefully.
9. Perform controlled global correction.
10. Validate output.
11. Encode.
12. Save.

This is an example of a possible architecture, not a mandatory identical sequence for every portrait.

The actual algorithm must be based on the feature and the inspected image.

## 8.4 Quality levels

Where appropriate, provide selectable processing levels:

- Fast.
- Balanced.
- High Quality.

Each must represent a genuinely different configuration.

Do not merely change the label or progress animation.

For example, different levels may adjust resolution, iteration count, tile size, restoration strength or other technically meaningful parameters.

Avoid exposing technical controls that the average user cannot understand unless placed in advanced settings.

---

# PART 9 — FACIAL IDENTITY AND VISUAL FIDELITY: ADDITIONAL REQUIREMENTS

The user's expectation is not simply that ClarityBoost creates a sharp image.

It must create a sharp image that still represents the same person.

## 9.1 Facial geometry

Validate:

- Eye centres.
- Eye distance.
- Eye shape.
- Nose position.
- Lip position.
- Mouth shape.
- Face width.
- Jawline.
- Face orientation.
- Facial proportions.

Avoid introducing artificial symmetry that was not present in the original.

## 9.2 Expression

Preserve:

- Eye expression.
- Mouth expression.
- Smile or neutral expression.
- Eyebrow position.
- Gaze direction.
- Natural facial asymmetry.

## 9.3 Skin and texture

Do not smooth the skin until it looks plastic.

Preserve:

- Pores.
- Freckles.
- Natural complexion.
- Texture variations.
- Fine lines.
- Natural highlights and shadows.

## 9.4 Eye quality

Pay particular attention to eyes because the supplied reference images emphasise their detail.

Check:

- Iris structure.
- Pupil size and location.
- Sclera.
- Eyelashes.
- Eyebrows.
- Catchlight realism.
- No duplicated pupils.
- No artificial rings.
- No distorted eye geometry.

## 9.5 No fabricated detail claims

Upscaling a face does not mean every new pixel represents recovered ground truth.

A generative restoration system may infer missing details.

When image information is insufficient, the system must prioritise identity and realism over aggressive reconstruction.

Do not claim pixel-perfect recovery of information that is absent from the source image.

---

# PART 10 — ACTUAL IMAGE OUTPUT AND FILE MANAGEMENT

This is another area where previous automated and manual results could diverge.

## 10.1 Preserve the original input

Every job must retain a read-only reference to the user's existing source photograph only for the lifetime of the active job and, where needed, the current comparison session.

Do not copy the original into persistent app-private storage, a database, an app-managed history folder or any cloud service. Do not overwrite, modify or delete the source photograph in the user's Gallery.

Use the photo-picker/Storage Access Framework `content://` URI and a `ContentResolver` stream. Retain only the access grant required for the active job; clear the URI and release/revoke access when the job reaches a terminal state, subject to Android's permission lifecycle. Keep decoded source buffers only in bounded memory or short-lived cache working space and clean them on every exit path.

Create a stable, non-sensitive job identifier. Associate feature choice, settings, status, timings and other non-image processing metadata with that job. Do not persist source/output image bytes, thumbnails, face data or long-lived media URIs in the job record.

## 10.2 Input handling

Test:

- JPG.
- JPEG.
- PNG.
- WebP.
- Large camera photographs.
- Images with EXIF rotation.
- Images with unusual aspect ratios.
- Images with transparency.
- Images from Android photo picker.
- Images from other applications.
- Images with restricted URI permissions.

Do not assume that a file path always exists for a `content://` URI.

Use ContentResolver streams correctly.

## 10.3 Output handling

The actual enhanced image must:

- Have valid dimensions.
- Decode successfully.
- Preserve the expected orientation.
- Use appropriate encoding.
- Preserve adequate colour fidelity.
- Avoid accidental JPEG quality loss.
- Be fully written to the user's shared Gallery/MediaStore destination before being exposed as complete.
- Remain accessible after application restart through the user's Gallery/Photos app; the durable image is the user's gallery item, not a ClarityBoost-private copy.
- Be associated with the active enhancement job using non-image metadata while the job/result screen is active. Do not persist a media URI, recoverable image reference, thumbnail or output bytes in an app-managed history/database after the job is terminal.
- Use a verified MediaStore content URI for the immediate result/view/share session, then release the app's transient reference when that session ends. The user retains the gallery item.

Use PNG where appropriate for lossless processing and JPEG with deliberate quality settings where appropriate for practical photographic output.

Do not blindly encode every photograph as PNG without considering resulting file size.

## 10.4 Before-and-after presentation

The application should display the original and the true saved enhanced output.

Provide a comparison experience similar to professional photo-enhancement apps.

A visual comparison screen must not display:

- A separately generated preview instead of the saved output.
- A stale cached image.
- A resized low-quality thumbnail as the final image.
- An unrelated reference image.
- An unenhanced original falsely labelled as the result.

The comparison must load the actual artifact associated with the completed job: the read-only source from the active session and the true MediaStore/Gallery output. Keep comparison buffers and media references transient. Do not create a persistent in-app original/output pair or save either image in Room or app history. After the session ends or the app restarts, the gallery output remains with the user; to compare again, ask the user to reselect the original through the photo picker if the source URI is no longer available.

---

# PART 11 — ADDITIONAL WORKMANAGER AND PROCESS-DEATH REQUIREMENTS

A previous WP5 report discussed WorkManager persistence and process-death recovery.

Those claims must be verified more carefully.

## 11.1 Durable processing

The processing job should have a persisted identity and state.

Suggested states:

- QUEUED.
- PREPARING.
- ANALYSING.
- PROCESSING.
- VALIDATING.
- SAVING.
- COMPLETED.
- FAILED.
- CANCELLED.

The actual database model should be inspected before adding new fields. Persist only non-image job metadata and state (for example job ID, feature ID, status, timestamps and duration). Never persist image bytes, thumbnails, face crops, masks, embeddings, source/output file copies or long-lived source/output content URIs in Room/SQLite or another app-managed history.

## 11.2 Process death

Do not claim WorkManager automatically resumes arbitrary neural processing exactly where it stopped.

WorkManager can reschedule persistent work, but restarting an image-processing task requires a safe job design.

A reliable implementation should:

- Leave the original photograph unchanged in the user's own Gallery/source provider; never create a persistent ClarityBoost copy.
- Persist only non-image job metadata and state.
- Record completed stages as metadata when useful, without retaining image-derived data.
- Use bounded RAM or short-lived app-private cache files for any required intermediate media; never save durable image intermediates in app storage, Room or cloud storage.
- Detect and delete incomplete/stale temporary files, including through next-launch reconciliation after process death.
- While a job is active, retain only the source URI/grant required to read the original. If Android still grants access after process death, restart safely from the original source. If access is no longer available, fail clearly and ask the user to reselect the original; do not recover it from a hidden app copy.
- Restart from the source or a non-media checkpoint, or restart the job cleanly. Do not persist image checkpoints.
- Export the final result directly to the user's Gallery/MediaStore and verify the saved item.
- Avoid duplicate Gallery exports by using non-image job state/idempotency controls.
- Avoid duplicate credit deductions.
- Avoid concurrent execution of the same task.
- Restore non-image UI/job state when the user reopens the application. A prior image preview is not restored from app history; the user can open the result in Gallery.

The original photograph remains in the user's own source location unless the user independently deletes it. ClarityBoost must not retain a second copy to guarantee recovery.

## 11.3 Foreground notifications

Inspect current Android foreground-service and WorkManager constraints for the application's target SDK.

Do not assume that adding a foreground notification automatically prevents operating-system termination.

Verify:

- Correct service type.
- Required permissions.
- Notification channel.
- User-visible progress.
- Cancellation action.
- Platform restrictions.
- Battery and background policies.

Do not claim zero-ANR or zero-crash guarantees merely because a foreground worker was implemented.

## 11.4 Credits and jobs

If the application uses credits or premium entitlements:

- Reserve credits according to an explicit rule.
- Deduct only after the defined successful completion event.
- Handle cancellations.
- Handle retries.
- Handle duplicate submissions.
- Avoid charging the same job twice.
- Reconcile server and local entitlement states.

---

# PART 12 — ADDITIONAL QUALITY-ASSURANCE REQUIREMENTS

The user expects professional operation, not just algorithmic correctness.

## 12.1 Functional test matrix

Include tests for:

- Fresh installation.
- Application upgrade.
- Sign-in.
- Sign-out.
- Profile load.
- Gallery selection.
- Feature selection.
- Processing.
- Cancellation.
- Backgrounding.
- Screen rotation.
- Activity recreation.
- Process termination.
- Network interruption.
- Low storage.
- Low memory.
- Invalid image.
- Unsupported image.
- Repeated processing.
- Multiple queued tasks.
- Output persistence.
- Gallery export.
- Sharing.
- Purchase flow.
- Subscription restoration.
- Account deletion.
- Notification handling.

## 12.2 Stress testing

A single successful enhancement is insufficient.

Run multiple consecutive enhancement jobs.

Test:

- Same photograph repeatedly.
- Different image sizes.
- Portrait and landscape.
- Face and non-face.
- Large and small files.
- Cancellation followed by a new job.
- Rapid repeated button presses.
- App backgrounding.
- App relaunch.
- Low-memory conditions.

Inspect whether memory steadily increases after each job.

Look for:

- Bitmap leaks.
- Native Mat leaks.
- Multiple ONNX sessions.
- Stale coroutine jobs.
- Duplicate WorkManager requests.
- Temporary file buildup.
- Duplicate output records.
- UI state not resetting.

## 12.3 Failure-injection testing

Deliberately test failures in a controlled test environment.

Examples:

- Invalid URI.
- Missing model.
- Corrupted model.
- Wrong model hash.
- Insufficient storage.
- Network disconnection affecting a permitted non-image service (for example ads, account or billing), or an optional model-artifact download if that delivery path is approved.
- Failed non-image service request or failed optional model-artifact download. Core image processing must remain functional offline and must never make an image/network request.
- Inference exception.
- Native processing exception.
- User cancellation.
- Process interruption.
- Failed image encoding.

A professional application should report a recoverable error rather than crashing whenever possible.

## 12.4 Independent verification

The independent reviewer must inspect:

- The actual production call path.
- The generated APK.
- The merged manifest.
- Actual model assets, if retained.
- Job database changes.
- Image files produced by the app.
- Logs from real execution.
- Test evidence.

Do not let the same implementation agent be the sole authority for acceptance.

---

# PART 13 — EXACT EVIDENCE AND REPORTING POLICY

All upcoming work packages must use a consistent evidence standard.

## 13.1 Evidence categories

Classify each claim as:

**A. Source verified**

The code exists and has been inspected.

**B. Build verified**

The actual relevant Gradle task completed successfully.

**C. Unit verified**

A unit test passed.

**D. Integration verified**

Actual connected production components executed together.

**E. Emulator verified**

The feature ran on the canonical emulator.

**F. Physical-device verified**

The feature ran on a real supported Android phone.

**G. Manual user verified**

The user tested the installed application and confirmed the result.

These are separate levels of verification.

Do not combine them into one generic PASS.

## 13.2 Report metrics honestly

For every enhancement test, record where possible:

- Input file.
- Input dimensions.
- Output dimensions.
- Input format.
- Output format.
- Feature ID.
- Algorithm or model.
- Processing configuration.
- Processing duration.
- Maximum memory.
- Output file size.
- Errors or warnings.
- Visual quality result.

If there is a clean reference image:

- Calculate PSNR.
- Calculate SSIM.
- Calculate suitable perceptual metrics.
- Compare edge retention.
- Compare face geometry.

If there is no ground truth, say so.

## 13.3 Avoid unsupported claims

Never use phrases such as:

- Zero crashes guaranteed.
- No errors whatsoever.
- Production-ready.
- Better than Remini.
- Perfect identity preservation.
- 100% visually accurate.
- Real-device verified.

unless the evidence supports the statement and the scope is made clear.

An emulator running x86_64 is not an ARM64 phone.

A test suite that finishes successfully is not proof that every feature works.

An image created by a Python reference script is not proof of actual Android app output.

## 13.4 Evidence archive

For each work package, maintain an organised archive.

At minimum:

- Baseline inspection.
- Defect report.
- Architecture report.
- Source-code patch.
- Build log.
- Test log.
- Visual outputs where applicable.
- Metrics.
- Performance data.
- Acceptance report.
- Remaining blockers.

Benchmark outputs may be retained only as owner-authorized development/QA artifacts in the local project/backup workspace when they are necessary for reproducibility. They must never be copied into the shipped app's persistent media storage or uploaded to a cloud photo store. Do not archive private customer photographs or generated customer outputs; use the approved benchmark fixtures and non-personal evidence instead.

Use the existing backup folder structure.

Do not scatter new reports across unrelated locations.

---

# PART 14 — ADDITIONAL PERFORMANCE REQUIREMENTS AND REALISTIC TRADE-OFFS

The one-minute requirement is important.

But the one-minute target must not be achieved by returning a poor output or pretending a job is complete.

## 14.1 Distinguish processing time from complete job time

Measure separately:

1. Initial application loading.
2. Image selection.
3. Decoding.
4. Scene analysis.
5. Model loading, if applicable.
6. Main enhancement.
7. Reconstruction.
8. Output encoding.
9. Saving.
10. Result display.

This identifies what actually consumes time.

## 14.2 Workload-specific targets

Define a benchmark set rather than using one arbitrary image.

Suggested workloads:

- Small portrait.
- Standard 1080p portrait.
- Large phone photograph.
- 4K photograph.
- Close-up face.
- Old photograph.
- No-face landscape.

Set practical time targets for each supported workload.

## 14.3 Hardware-aware processing

Use actual device capabilities to choose:

- Resolution.
- Processing engine.
- Tile dimensions.
- Thread count.
- Memory budget.
- Quality level.

Do not always use the maximum processing configuration.

Avoid CPU overuse and unnecessary heating.

## 14.4 Optimization methods

Investigate:

- Efficient image decoding.
- Proper sampling.
- Reduced redundant copies.
- Native buffer reuse where safe.
- ONNX session reuse where appropriate.
- Avoiding repeated large-file hashing.
- Efficient tile overlap.
- Optimised OpenCV operations.
- Output compression.
- Background execution.
- Sequential model usage.

Do not introduce complicated caching that risks using stale or incorrect results.

All caching must have clear ownership and invalidation.

## 14.5 APK size verification

Define exactly what the 150 MB target refers to:

- Base APK.
- Universal APK.
- Split APK download.
- AAB upload size.
- Installed application size.
- Total app storage with downloaded model packs.

Report all relevant sizes.

Do not state that the APK is under 150 MB merely because an Android App Bundle has a different upload size or the optional models are excluded from the installed base application.

---

# PART 15 — ADDITIONAL SECURITY, PRIVACY AND COMMERCIAL REQUIREMENTS

## 15.1 User image privacy — mandatory on-device boundary

Photographs and image-derived content are personal media. The following rules are absolute for the product's normal and premium workflows:

- Perform all image decoding, metadata processing, analysis, face detection, restoration, enhancement, inference, post-processing, encoding and export locally on the user's Android device.
- Never upload an original image, enhanced output, preview, thumbnail, face crop, mask, embedding, image URL, content URI, EXIF location or other image-derived data to ClarityBoost servers, Firebase, a CDN, a third-party inference API, analytics, crash reporting, REA or Antigravity.
- Never use cloud/server-side image enhancement, remote image analysis or a hidden remote fallback when local processing fails.
- Core enhancement must work offline after the app and any selected on-device model artifacts are installed.
- Use bounded memory and short-lived, app-private cache files only when required. Exclude temporary media and model working data from backup and delete temporary files/buffers on success, failure, cancellation and next-launch recovery.
- Save the final image directly to the user's Gallery/MediaStore. Do not retain a second persistent image copy or app-managed image history.
- Keep only non-image job metadata where needed; clear source/output media URIs and transient references at the end of the active job/session.
- Protect account-specific non-image data and prevent any unrelated SDK from accessing image content.

A consent dialog does not create an exception to this architecture. A change to the no-image-upload/no-cloud-inference rule requires a formal owner-approved amendment to the governing On-Device-First Architecture Charter and consolidated Charter. Until then, image upload and remote inference are prohibited.

## 15.2 Local image processing and permitted network boundaries

There is no cloud image-processing path to implement or secure. All enhancement must remain on-device. If a local engine, model or device profile cannot safely process an image, report the actual limitation, preserve the source and offer a safe local alternative or request the user to retry/reselect. Never upload the image to complete the job.

Network requests may be used only for separately disclosed non-image functions such as authentication/account metadata, ads and consent, purchase/subscription/entitlement verification, notifications, non-image configuration, or an explicitly approved download of licensed model-weight artifacts to the user's device. A model-artifact download may contain model files and integrity metadata only; it must never contain or receive user images. All inference using those artifacts must run locally after download. Use HTTPS, authentication where appropriate, request timeouts, validation, rate limits and secure credential handling for these non-image/model-artifact operations.

Never hardcode server administrative credentials in the Android application.

## 15.3 Non-image backend cost control

Do not provision a cloud inference service, custom user-image storage backend, photo CDN, cloud gallery or server merely to process or retain user photographs. The target is no ClarityBoost-operated cloud image-processing cost and no persistent cloud photo-storage cost.

The product may still incur costs or platform dependencies for separately disclosed non-image services. Before enabling or scaling those services, calculate where applicable:

- Authentication/account-service cost.
- Advertising and consent-service costs/revenue.
- Purchase/subscription verification and billing costs.
- Notification and non-image configuration costs.
- Optional model-artifact hosting and delivery cost, if that on-device model-delivery path is approved.
- Bandwidth for those non-image/model-artifact requests.
- Monthly expected usage.
- Free-tier consumption and limits.
- Subscription and advertising revenue.

Introduce quotas or credits based on an actual business model, without linking those services to image uploads or remote inference.

Do not make the application dependent on a non-image service that cannot be financially maintained. Core image enhancement must remain available offline and must not be blocked by an ads, account, payment or configuration outage, except where a specific non-image entitlement legitimately governs access to a premium feature.

## 15.4 Third-party licences

Keep a proper third-party licence inventory.

Review:

- OpenCV.
- ONNX Runtime.
- ML Kit.
- Model weights.
- Model code.
- Image-processing libraries.
- Font assets.
- Icons.
- Firebase SDKs.
- Advertisement SDKs.

Produce a third-party notices section for distribution.

## 15.5 Play Store readiness

The final release must account for:

- Target SDK requirements.
- App signing.
- Release shrinking.
- Dependency compatibility.
- Store listing.
- Data safety declarations.
- Privacy policy.
- Subscription disclosures.
- Billing rules.
- Advertising disclosures.
- Permissions.
- Android foreground-service rules.
- Supported device architecture.
- App content requirements.

Confirm the applicable current requirements at the time of release rather than relying on older assumptions.

---

# PART 16 — ADDITIONAL MONETIZATION AND PRODUCT-LEVEL EXPECTATIONS

The user expects a company-quality application.

Do not finish image enhancement and forget the rest of the application.

## 16.1 Professional UI

Audit the entire application visually.

It should have:

- Consistent typography.
- Proper spacing.
- Predictable navigation.
- Clear selected-state indicators.
- Professional loading screens.
- Meaningful error messages.
- Smooth animations.
- Accessible controls.
- Consistent colours.
- Responsive layout.
- No overflowing text.
- No endless loading cursor.
- No broken screen transitions.

## 16.2 Profile and settings

A previously reported issue involved the profile option continuously displaying a loading cursor.

This must be explicitly investigated.

Check:

- Profile repository.
- Authentication state.
- Loading state transitions.
- Network errors.
- Empty data.
- Coroutine completion.
- StateFlow updates.
- Retry mechanisms.

The profile must reach a real success, empty or error state.

It must never remain in perpetual loading because a state transition was missed.

## 16.3 Authentication

The user expects:

- Sign-up.
- Login.
- Sign-out.
- Session persistence.
- Password recovery.
- Profile loading.
- Correct user separation.

Ensure signing out actually clears the session and navigates to the correct screen.

## 16.4 Subscription and credit model

Inspect existing monetization code before introducing new systems.

Design the logic so that:

- Users can see their subscription status.
- Entitlements are checked properly.
- Free and premium limits are respected.
- Successful jobs are recorded.
- Failed jobs are not charged.
- Duplicate jobs do not consume duplicate credits.
- Purchase restoration works.
- Billing errors are understandable.
- Server and client states are reconciled for non-image purchase, subscription and entitlement metadata only. Never send image content, image-derived data or media URIs to the billing/account backend.

## 16.5 Advertising

Treat advertisements as a separate feature of the complete product.

Do not allow ad loading to interfere with the enhancement worker.

If reward advertisements grant credits, verify rewards on the appropriate trusted backend where required.

Do not reward fake or incomplete advertisements.

---

# PART 17 — PROJECT DECISION LOG AND RULES FOR FUTURE CHATS

The new ChatGPT must maintain a concise project decision log.

Include:

| Decision area | Rule |
|---|---|
| Existing repository | Continue the original repository |
| Branch | Verify current branch; do not assume an old branch is still active |
| Project safety | Backup before major changes |
| Original models | Preserve outside the app before removal |
| APK target | Prefer base size at or below 150 MB |
| Model architecture | Choose based on genuine quality and operational feasibility |
| Competitor research | Publicly observable functionality only |
| Features | Fourteen independent working modes |
| Image quality | Natural and identity-preserving |
| Image processing | Entirely on the user's own device; no image upload or cloud inference |
| Image retention | Final image saved to the user's Gallery; no persistent duplicate app/cloud copy; temporary working media cleaned |
| Network boundary | Non-image services only; optional approved model-artifact downloads place weights on the device for local inference |
| Processing time | Target around one minute on defined supported workloads |
| Testing | Test actual production call paths |
| Emulator | Reuse canonical existing AVD |
| ADB | Reuse existing server on port 5037 |
| Gradle | Single controlled process and worker |
| Visual references | Keep input and output references separate |
| Reporting | Evidence-based and honest |
| Manual testing | Required before final acceptance |
| Monetization | Complete before final release readiness |

If the repository state differs from the historical state, record the new fact.

Never silently overwrite a decision without explaining why it changed.

---

# PART 18 — WORK PACKAGE EXECUTION CONTROL

This section adds a more rigorous method for controlling all upcoming work.

## 18.1 Package hierarchy

Continue with the following planned sequence:

| Package | Primary responsibility |
|---|---|
| WP2A.2 | Last confirmed completed checkpoint |
| WP2B | Model strategy and APK-size decision |
| WP3 | Competitor research and product-level reverse-engineering specification |
| WP4 | Complete feature-engine implementation |
| WP5 | Complete user-facing on-device workflow and non-image backend integrations (account, billing/entitlements, ads/consent and notifications); no image-processing or image-storage backend |
| WP6 | Crash, stability, lifecycle and security |
| WP7 | Image quality, references and visual validation |
| WP8 | Performance and real-device optimisation |
| WP9 | Monetization, release and final acceptance |

If the first inspection reveals an unfinished prerequisite, resolve it before proceeding.

Do not invent completion of an earlier package.

## 18.2 Every package must have an explicit boundary

Every implementation prompt must say:

- What has already been completed.
- What must not be repeated.
- What must be inspected.
- What must be modified.
- What must not be modified.
- What tests are required.
- What evidence must be archived.
- What conditions constitute acceptance.
- Where the work must stop.

## 18.3 Prompt generation expectations

The user expects the new ChatGPT to create detailed, ready-to-paste Antigravity + REA prompts.

Each prompt must be complete enough to be executed without the user having to invent missing engineering requirements.

The prompt should include:

- Exact file paths where known.
- Exact class names where known.
- Dependencies.
- Existing implementation behaviour.
- Required architecture.
- Test methods.
- Acceptance conditions.
- Emulator instructions.
- Backup instructions.
- Output archive paths.
- Visual-reference instructions.
- Stop boundary.

Do not make the implementation prompt unnecessarily broad.

Divide substantial work into controlled, logically dependent work packages.

## 18.4 Review after each implementation

When Antigravity and REA return their files:

1. Read all submitted reports.
2. Read the actual source changes.
3. Identify differences between the report and the code.
4. Identify missing tests.
5. Review failures and warnings.
6. Check build status.
7. Check visual artifacts where applicable.
8. Decide whether the work package has genuinely passed.
9. Generate the next prompt.

Never let a claimed completion automatically trigger the next phase.

---

# PART 19 — HOW THE NEW CHATGPT SHOULD WORK WITH THE USER

The user expects continuity across the project.

The new ChatGPT must maintain an evolving understanding of:

- The current branch.
- Latest commit.
- Latest work package.
- Actual code changes.
- Existing emulator state.
- Build and test results.
- Model strategy.
- Current APK size.
- Remaining feature gaps.
- Current visual references.
- Open defects.
- Monetization status.

When a new source file or report is supplied, examine it in relation to the existing project.

Do not ask for something already provided.

If a specific source file is missing from the current conversation, state exactly what is required.

Do not make up source details.

## 19.1 Regular progress summaries

After each package, provide:

- What changed.
- What is genuinely verified.
- What remains incomplete.
- Any risks.
- Whether reference images are required next.
- The next recommended package.

Keep a cumulative completion matrix.

## 19.2 User's practical testing responsibility

When a package reaches physical-device validation, provide a precise testing procedure.

For example:

1. Install the newly built APK.
2. Select a specified reference input from the Gallery.
3. Choose a specified feature.
4. Start processing.
5. Observe progress.
6. Wait for the completed result.
7. Compare the original and output.
8. Save the image.
9. Inspect the saved image.
10. Report the visible quality and any error.

Do not make the user repeat the same test unnecessarily.

Use a different reference input only when testing a new characteristic or regression.

## 19.3 Honest responsibility boundaries

ChatGPT provides engineering direction, prompt generation and review.

Antigravity and REA perform repository modifications in their configured environment.

The user performs actual installation and physical-device testing when required.

Do not claim to have modified the Windows project unless an actual connected tool has performed the modification.

Do not claim a test has passed unless its execution evidence is provided.

---

# PART 20 — FINAL SUPPLEMENTARY PRODUCT ACCEPTANCE MATRIX

The following matrix provides additional acceptance conditions to supplement Master Prompt 1.

| Area | Must demonstrate |
|---|---|
| App launch | No crash or startup deadlock |
| Home screen | All advertised modes navigate correctly |
| Profile | No endless loading state |
| Authentication | Sign-in and sign-out function correctly |
| Image picker | Genuine gallery selection works |
| URI handling | Correct access to selected images |
| EXIF | Orientation preserved |
| Feature selection | Correct processing engine selected |
| Scene analysis | Actual input characteristics analysed |
| Face restoration | Identity and expression preserved |
| Eye detail | Natural iris and eyelashes |
| Skin detail | Visible natural texture |
| Upscaling | True resolution increase and valid output |
| Deblurring | Actual motion-deblur processing |
| Denoising | Noise decreases without destroying detail |
| Old photos | Proper restoration pipeline |
| Colorization | Genuine plausible colourization |
| Scratch removal | Defect repair |
| Background | Appropriate foreground separation |
| Beautify | Natural portrait correction |
| Color correction | Balanced white balance and tones |
| Low-light | Recoverable shadows |
| JPEG artifacts | Reduced block and ringing artefacts |
| Sharpening | Controlled edge enhancement |
| Progress | Real stage progress |
| Cancellation | Clean cancellation |
| Output | Actual enhanced image saved |
| Comparison | Real original versus saved enhanced result |
| Gallery | Correct MediaStore output |
| WorkManager | Durable job state |
| Memory | No sustained growth across repeated jobs |
| Performance | Defined standard workload around one minute |
| Backend | Correct non-image API and authentication behaviour; no image-processing or user-media storage endpoint |
| Monetization | Correct non-image entitlements and purchase handling without image-data transfer |
| On-device architecture | Image analysis, enhancement, inference, encoding and export all run locally and work offline |
| Media retention | Final result is saved in Gallery; no persistent duplicate image in app storage, database, backup or cloud; temporary media is cleaned |
| Security | No exposed secrets, image uploads, cloud inference or unintended image-derived telemetry |
| Release | Actual signed release artifact tested |

---

# PART 21 — WHAT MUST NEVER HAPPEN AGAIN

The following failures are specifically prohibited throughout this project:

1. Antigravity reporting a feature as implemented without actual production integration.
2. REA reporting reverse engineering as completed without actual implementation evidence.
3. Generating an enhanced-looking image outside ClarityBoost and presenting it as the app's output.
4. Running a test against one engine while the app uses another.
5. Using a test-specific code path to claim production functionality.
6. Replacing an advanced feature with a generic filter without disclosing the difference.
7. Removing model files before implementing replacement functionality.
8. Removing working authentication or navigation while modifying image processing.
9. Rebuilding the project from scratch without identifying why the existing architecture cannot be retained.
10. Creating another emulator to solve a problem with the existing emulator.
11. Launching multiple Gradle builds simultaneously.
12. Leaving frozen processes running for hours.
13. Increasing `largeHeap` and assuming memory problems are solved.
14. Claiming WorkManager guarantees uninterrupted processing without verifying recovery behaviour.
15. Presenting an idle memory snapshot as peak-memory proof.
16. Treating an emulator test as physical-device proof.
17. Allowing infinite loading indicators.
18. Deducting user credits for failed jobs.
19. Saving corrupted or incomplete image output.
20. Changing the input person's identity to make the output look more attractive.
21. Copying another reference person's facial characteristics into the test photograph.
22. Claiming all fourteen modes are complete when some remain prototypes.
23. Treating an AAB size as equivalent to the installed APK size without explaining the difference.
24. Publishing an APK with debug-only security exceptions.
25. Declaring the project production-ready before actual manual acceptance.
26. Uploading user photographs or image-derived data, adding cloud/server-side image inference, or keeping persistent duplicate image copies in app/cloud storage; the user's device and Gallery are the processing and durable-media locations.

---

# PART 22 — FINAL INSTRUCTIONS FOR THE NEW CHATGPT

You must understand one thing above everything else:

**The project is being built to deliver an actual consumer-ready image-enhancement product.**

The user does not want a collection of AI model files, a collection of Kotlin classes or impressive engineering reports.

The user wants ClarityBoost to work as a real application.

When all work packages are complete, the user should be able to take a photograph from their phone, open ClarityBoost, choose the desired enhancement mode, have the user's own phone perform the complete enhancement locally, receive a visibly improved natural image, inspect the full-resolution result, compare it with the original during the active session and save it directly to the user's Gallery successfully. The app must not upload the photograph, invoke cloud inference or retain a second persistent copy of the source or result. Only bounded, short-lived processing buffers/cache are permitted and must be cleaned after the job.

The output quality should aim to match the standard of Remini, CapCut and Vmake, particularly for detailed close-up portraits.

The subject's identity, expression and natural facial characteristics must remain intact.

The application should be stable, responsive, secure and professionally designed.

The user prefers a smaller application and is willing to remove the current large model files if their dependencies can be replaced with a genuinely functioning architecture.

Do not preserve a broken implementation merely because it exists.

Do not remove a working implementation merely because its files are large.

Investigate, benchmark, decide and prove.

## Required first action

After receiving both master prompts:

1. Read the additional project files the user supplies.
2. Confirm that WP2A.2 is the last reported implementation milestone.
3. Audit the actual repository and current branch state.
4. Review the complete existing change set and patches.
5. Check the Android Runtime Guide.
6. Verify the actual current emulator and ADB setup without creating duplicates.
7. Reconcile WP2A.2 reports with the current code.
8. Evaluate the model-removal and APK-size options.
9. Identify all remaining blockers.
10. Generate the next complete implementation prompt, normally WP2B, with the necessary safety measures and acceptance conditions.

**Do not repeat completed work unnecessarily. Do not skip necessary work. Do not generate fake evidence.**

Continue acting as the permanent engineering continuity partner until the entire ClarityBoost AI Studio project has reached its final user-tested product and monetization acceptance stage.

---

# END OF MASTER PROJECT CONTINUITY ADDENDUM

**Together with Master Project Handoff 1, this document defines the combined project context, expectations, engineering constraints, implementation roadmap, safety measures and final product requirements.**