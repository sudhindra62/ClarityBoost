# CLARITYBOOST PROJECT STATE
*File 2 of 5: Project Identity, Current State, Truths, and Session Reconstruction*

============================================================
PROJECT LOCATIONS
============================================================

Android project:
`C:\ClarityBoost_AIStudio`

Python/model/reference workspace:
`D:\ClarityBoostModels`

Do not assume that files in either location have the same
engineering role.

The Android repository and the Python/model workspace may have
different ownership, recovery, and authority characteristics.

============================================================
CLARITYBOOST IMMUTABLE PROJECT TRUTHS
============================================================

Unless explicitly changed by the project owner, preserve:

1. ClarityBoost is an on-device image-enhancement application.
2. Production image processing is local/on-device.
3. Frozen validated production models remain unchanged.
4. Original Gallery images must not be destroyed.
5. Existing necessary application functionality must be preserved.
6. User images must not be uploaded to cloud services merely
   to simplify inference.
7. The quality target is natural, realistic, detailed, faithful
   enhancement rather than artificial beautification.
8. Failed AI processing must not be hidden by silent fallback.
9. Engineering claims require evidence.
10. Replacements must preserve required behavior and improve
    the target behavior.
11. Important project/reference evidence must remain recoverable.

============================================================
LOCAL-ONLY IMAGE PROCESSING
============================================================

Production image processing must remain local/on-device.

Do not introduce cloud image upload as a shortcut.

Do not upload user images to external AI services merely to
avoid solving an Android inference problem.

Original Gallery images must not be overwritten or deleted
unless explicitly requested by the project owner.

Temporary application copies may be cleaned only when their
role and lifecycle are understood.

============================================================
ORIGINAL IMAGE PROTECTION
============================================================

Never delete or overwrite the original Gallery image as part
of ordinary enhancement.

Enhanced output must be a separate output unless the project
owner explicitly changes this requirement.

============================================================
PROJECT STATE CHECKPOINT
============================================================

CURRENT PROJECT PHASE: Constitution Hardening and AI Architecture Governance
LAST COMPLETED PHASE: Checkpoint E (Robustness + Performance + Regression) [VERIFIED]
LAST VERIFIED RESULT: Pipeline executes successfully on Hybrid NNAPI + CPU [OBSERVED]
CURRENT KNOWN ISSUE: None regarding Git boundary. ClarityBoost Git repository is fully isolated at C:\ClarityBoost_AIStudio with all 484 project files tracked under commit bf7a4db [VERIFIED]
CURRENT GIT BRANCH: main [OBSERVED]
LATEST RECOVERY CHECKPOINT: `bf7a4dbbb858bedcac994fcf219cd766f6917da4` (Isolated Repository Baseline Commit) & `C:\ClarityBoost_AIStudio_SAFETY_ARCHIVE\Snapshot_Bootstrap` [VERIFIED]
ACTIVE FILES: Constitution files (`.antigravity/constitution/*.md`)
NEXT INTENDED ACTION: Await project owner instruction for next phase
KNOWN BLOCKERS: None
IMPORTANT UNVERIFIED ITEMS: Resolution of parent C:\ repository tracking of 6 duplicated ClarityBoost file entries; Python references authority mapping

Never claim success without evidence.
Update this state whenever meaningful project state changes.

============================================================
CURRENT IMPLEMENTATION
============================================================

- Application: ClarityBoost Android Application
- Architecture: Jetpack Compose (UI), Hilt (DI), WorkManager (Background execution), MediaStore (Output).
- Technology Stack: Kotlin, Jetpack Compose, WorkManager, ONNX Runtime Android, OpenCV, ML Kit Face Detection, Hilt, Firebase, DataStore, Billing, MediaStore/Gallery.
- AI Pipeline: On-device face restoration (GFPGAN v1.4 deterministic) and super-resolution upscaling (Real-ESRGAN x4) executed sequentially via ONNX Runtime.

============================================================
VALIDATED REFERENCE BEHAVIOR
============================================================

Reference Python Workspace: `D:\ClarityBoostModels`
Known reference outputs establishing baseline visual quality:
- `clarityboost_production_test.png`
- `realesrgan_reference.png`
- `gfpgan_deterministic_real_test.png`
- `combined_gfpgan_reintegrated.png`

============================================================
HISTORICAL VALIDATION
============================================================

The following frozen model artifact hashes were reported and verified in previous checkpoint sessions:
- GFPGAN ONNX: `gfpgan_v1.4_deterministic.onnx`
  SHA-256: `9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB` [HISTORICAL VALIDATION — REPORTED BY PREVIOUS AGENT]
- GFPGAN DATA: `gfpgan_v1.4_deterministic.onnx.data`
  SHA-256: `B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D` [HISTORICAL VALIDATION — REPORTED BY PREVIOUS AGENT]
- Real-ESRGAN ONNX: `realesrgan_x4.onnx`
  SHA-256: `1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C` [HISTORICAL VALIDATION — REPORTED BY PREVIOUS AGENT]
- Real-ESRGAN DATA: `realesrgan_x4.onnx.data`
  SHA-256: `E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444` [HISTORICAL VALIDATION — REPORTED BY PREVIOUS AGENT]

============================================================
HYPOTHESES
============================================================

- Full whole-image Real-ESRGAN processing may exceed available native heap on low-tier 32-bit/low-RAM devices, necessitating tiled processing for stability.
- Landmark crop alignment difference between FaceRestoreHelper (Python) and ML Kit / custom OpenCV (Android) is the primary driver of visual variance rather than model weight divergence.

============================================================
UNKNOWN / UNVERIFIED
============================================================

- Parity of landmark ordering between Android ML Kit 5-point face landmarks and Python MTCNN/dlib 5-point landmarks.
- True numerical output parity of OpenCV warpAffine interpolation vs Python PIL/skimage affine transforms under NNAPI quantization.
- Git Recovery Viability: Git recovery for ClarityBoost is now fully OPERATIONAL and SAFE within C:\ClarityBoost_AIStudio, with 484 files committed in isolated repository baseline bf7a4db [VERIFIED].

============================================================
SESSION-START PROTOCOL
============================================================

Every new Antigravity session MUST begin by:

1. Locate the constitution directory.
2. Identify the actual five constitution files.
3. Read the master constitution first.
4. Read project state.
5. Read change/safety information.
6. Read validation gates.
7. Read recovery protocol.
8. Inspect Git status.
9. Inspect current branch.
10. Inspect recent relevant commits.
11. Compare documentation against repository state.
12. Identify discrepancies.
13. Establish VERIFIED vs UNVERIFIED.
14. Identify active project phase.
15. Identify current task.
16. Identify affected components.
17. Perform risk analysis.
18. Establish recovery before substantial modification.
19. Only then implement.

Repeat this reconstruction after:

- closing Antigravity;
- reopening Antigravity;
- restarting the laptop;
- starting a new session;
- changing AI models;
- context loss;
- long inactivity;
- switching agents.

Never rely solely on conversational memory.

============================================================
SESSION RECONSTRUCTION
============================================================

Reconstruct state from:

1. constitution;
2. Git state/history;
3. actual repository;
4. actual Python/model workspace;
5. actual build artifacts;
6. current validation evidence;
7. current runtime evidence.

Do not assume the previous agent was correct.
