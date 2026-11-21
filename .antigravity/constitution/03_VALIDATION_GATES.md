# CLARITYBOOST VALIDATION GATES
*File 4 of 5: Validation Ladder, AI Pipeline Gates, Quality Protocols, and Definition of Done*

============================================================
FACTS VS ASSUMPTIONS
============================================================

Every important project statement must be classified.

Use these labels:

VERIFIED
OBSERVED
REPORTED
ASSUMED
HYPOTHESIS
UNVERIFIED
UNKNOWN
NOT YET TESTED
HISTORICAL VALIDATION

Never promote:

REPORTED → VERIFIED

ASSUMED → VERIFIED

HYPOTHESIS → FACT

STATIC INSPECTION → RUNTIME SUCCESS

BUILD SUCCESS → END-TO-END SUCCESS

APK MODEL PRESENCE → MODEL EXECUTION

MODEL EXECUTION → PIPELINE CORRECTNESS

PIPELINE EXECUTION → IMAGE QUALITY PARITY

A previous agent's claim is not automatically evidence.

A screenshot of a source tree is not runtime proof.

A successful command is not proof of its intended outcome
unless the command actually validates that outcome.

============================================================
EVIDENCE PROVENANCE
============================================================

For important claims, preserve where the evidence came from.

Possible provenance:

- current source inspection;
- current command output;
- current build output;
- current runtime logs;
- current device/emulator observation;
- current image output;
- current hash computation;
- previous project record;
- previous agent report;
- user-provided information;
- historical experiment.

Never represent historical evidence as freshly executed evidence.

If evidence is inherited from an earlier agent, label it:

REPORTED BY PREVIOUS AGENT

or:

HISTORICAL VALIDATION — NOT INDEPENDENTLY VERIFIED IN CURRENT SESSION

Preserve the historical claim when useful.

Do not falsely promote it.

============================================================
REFERENCE EVIDENCE PRESERVATION
============================================================

Known-good outputs and validation artifacts are evidence.

Do not delete them merely because they are not runtime
dependencies.

If an artifact establishes:

- model correctness;
- numerical parity;
- pipeline behavior;
- image quality;
- regression evidence;
- historical behavior;

preserve it unless there is a documented safe archival strategy.

============================================================
VALIDATION EVIDENCE LADDER
============================================================

The following are separate validation levels:

1. Source inspection
2. Static validation
3. Unit/component validation
4. Build validation
5. APK validation
6. Model-integrity validation
7. Installation validation
8. Runtime validation
9. Actual Enhance-button validation
10. Visible output validation
11. Python-reference comparison
12. Regression validation
13. Final end-to-end acceptance

Never collapse these levels.

Explicitly remember:

BUILD PASS != RUNTIME PASS

RUNTIME PASS != VISIBLE OUTPUT PASS

VISIBLE OUTPUT PASS != QUALITY PARITY PASS

APK MODEL PRESENCE != MODEL EXECUTION

MODEL EXECUTION != CORRECT PIPELINE ROUTING

============================================================
FROZEN PRODUCTION AI PIPELINE
============================================================

The intended production architecture is:

User selects image
→ existing Enhance UI/action
→ ViewModel/action
→ WorkManager
→ ImageEnhancementWorker
→ LocalImageEnhancer
→ face processing
→ GFPGAN
→ inverse-affine reintegration
→ Real-ESRGAN
→ final output
→ MediaStore/Gallery

Known relevant Android files include:

app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt

app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt

app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt

app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt

ModelAssetManager.kt

Known Android technology includes:

- Kotlin
- Jetpack Compose
- WorkManager
- ONNX Runtime Android
- OpenCV
- ML Kit Face Detection
- Hilt
- Firebase
- DataStore
- Billing
- MediaStore/Gallery

Do not claim the intended flow is runtime-proven merely because
the source structure resembles it.

Trace actual references and execution.

============================================================
ACTUAL ENHANCE FLOW PROOF
============================================================

For future pipeline implementation tasks, prove:

Enhance UI/action
→ ViewModel/action
→ WorkManager enqueue
→ ImageEnhancementWorker
→ LocalImageEnhancer
→ OrtFaceRestorer
→ reintegration
→ OrtUpscaler
→ output
→ MediaStore/Gallery

Do not infer this solely from filenames.

Trace:

- actual call sites;
- actual references;
- actual runtime logs;
- actual execution;
- actual output.

============================================================
PYTHON ↔ ANDROID PARITY
============================================================

Differences between Python and Android are not automatically
bugs.

Potential differences include:

- face detector;
- landmark detector;
- landmark ordering;
- FaceRestoreHelper vs custom OpenCV;
- affine transform;
- crop geometry;
- interpolation;
- border mode;
- inverse affine;
- mask generation;
- feathering;
- blending;
- GFPGAN weight;
- whole-image vs tiled Real-ESRGAN;
- NNAPI vs CPU;
- image encoding;
- JPEG vs PNG;
- memory constraints.

Classify differences:

A. DEFINITELY INCORRECT
B. PROBABLY RELEVANT
C. POSSIBLY RELEVANT
D. DIFFERENT BUT NOT PROVEN TO BE A PROBLEM

Do not promote B/C/D to A without evidence.

============================================================
FACERESTOREHELPER RULE
============================================================

Do not blindly port FaceRestoreHelper to Kotlin.

First understand:

- landmark ordering;
- affine transformation;
- crop geometry;
- interpolation;
- border mode;
- inverse affine;
- mask generation;
- feathering;
- blending;
- face paste/reintegration.

Then determine which behavior can be reproduced accurately
with the existing Android/OpenCV stack.

============================================================
REAL-ESRGAN TILING RULE
============================================================

Do not remove Android tiling merely because a Python reference
uses whole-image inference.

Before replacing tiling with whole-image processing, evaluate:

- available memory;
- native allocations;
- peak memory;
- OOM risk;
- latency;
- ANR risk;
- device capability;
- input dimensions.

If Python uses whole-image inference and Android uses tiling,
classify it as:

DIFFERENT — RELEVANCE UNKNOWN

until experimentally demonstrated otherwise.

============================================================
IMAGE QUALITY OBJECTIVE
============================================================

The goal is not merely to generate an output image.

The desired result is:

- natural;
- realistic;
- detailed;
- faithful to the original;
- geometrically correct;
- appropriately sharp;
- not excessively smooth;
- not artificially shiny;
- not excessively colorful;
- not oversaturated;
- not artificially beautified;
- not unnecessarily hallucinated.

If technically functional processing produces visibly worse
quality, that is a regression.

Do not hide a pipeline mismatch using arbitrary:

- sharpening;
- saturation;
- HDR;
- color grading;
- beautification;
- contrast enhancement;
- unrelated AI algorithms.

Find the actual divergence.

============================================================
VISUAL REGRESSION PROTOCOL
============================================================

When quality becomes worse:

DO NOT immediately add post-processing.

Compare:

1. original input;
2. detected face;
3. aligned 512×512 face;
4. GFPGAN output;
5. reintegrated image;
6. Real-ESRGAN input;
7. Real-ESRGAN output;
8. final output.

Identify the first meaningful divergence.

Then investigate that stage.

Do not change multiple variables simultaneously when a
controlled experiment can isolate the cause.

============================================================
CONTROLLED EXPERIMENTS
============================================================

Useful experiments include:

Experiment A:
Current Android face restoration + current reintegration.

Experiment B:
Current Android alignment + GFPGAN 0.5 blend.

Experiment C:
Current face processing + whole-image Real-ESRGAN.

Experiment D:
Current face processing + tiled Real-ESRGAN.

Experiment E:
Android aligned 512×512 face vs Python aligned face.

Experiment F:
GFPGAN output using exactly the same aligned tensor.

Experiment G:
Real-ESRGAN output using exactly the same input tensor.

Always identify which variable changed.

============================================================
MULTI-FACE / NO-FACE BEHAVIOR
============================================================

Future validation must explicitly consider:

- one face;
- multiple faces;
- no face;
- portrait;
- full/half-body;
- group photo;
- landscape;
- building;
- object;
- low-resolution image.

Do not assume one successful portrait proves the general
pipeline works.

============================================================
REGRESSION BARRIER
============================================================

Every consequential change must compare:

BEFORE
vs
AFTER

for relevant behavior.

Where applicable check:

- image enhancement;
- face handling;
- multiple faces;
- no-face behavior;
- output dimensions;
- Gallery/MediaStore;
- WorkManager;
- Firebase;
- billing;
- UI;
- model loading;
- model integrity;
- memory;
- performance;
- error handling;
- local-only behavior.

If image quality improves but required application behavior
breaks, reject or revise the change.

============================================================
DEFINITION OF DONE
============================================================

A pipeline is NOT complete merely because:

- source compiles;
- Gradle builds;
- APK installs;
- model assets exist;
- ONNX session initializes;
- worker executes;
- an image file appears.

True completion requires evidence that:

1. Correct UI action was triggered.
2. Correct processing path executed.
3. Correct frozen models were loaded.
4. Model assets were intact.
5. Correct preprocessing occurred.
6. Correct face detection occurred.
7. Correct alignment occurred.
8. Correct GFPGAN inference occurred.
9. Correct reintegration occurred.
10. Correct Real-ESRGAN inference occurred.
11. Correct output was generated.
12. Output appeared in intended Gallery/MediaStore location.
13. Original image was preserved.
14. Output dimensions are correct.
15. Output quality was evaluated.
16. Python reference behavior was compared where relevant.
17. Relevant regressions were checked.
18. Memory/performance behavior was evaluated where relevant.
19. Failures were exposed rather than hidden.
20. Evidence was recorded.
