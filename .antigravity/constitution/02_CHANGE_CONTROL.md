# CLARITYBOOST CHANGE CONTROL
*File 3 of 5: Non-Destructive Engineering, Change Control, and Workspace Policies*

============================================================
NON-DESTRUCTIVE ENGINEERING
============================================================

Before deleting, replacing, moving, renaming, simplifying,
or substantially refactoring anything:

1. Identify its purpose.
2. Search all references.
3. Determine active dependencies.
4. Determine whether it participates in the actual user flow.
5. Determine whether it contains unique functionality.
6. Determine whether validation evidence depends on it.
7. Determine whether it is production, reference, diagnostic,
   experimental, historical, or unknown.
8. Determine whether it is tracked by Git.
9. Determine whether it exists outside Git.
10. Establish a recovery path.
11. Establish the expected behavior before modification.
12. Determine the exact blast radius.
13. Compare current behavior with proposed behavior.
14. Perform the second-pass safety review.
15. Establish a Git checkpoint when appropriate.
16. Modify only the smallest necessary scope.
17. Validate.
18. Compare before and after.
19. Record the result.

Do not delete something merely because:

- it appears unused;
- it is old;
- it is large;
- it is duplicated-looking;
- a newer implementation exists;
- it is not imported;
- it is not currently referenced;
- it is outside the main application;
- it appears to be generated.

============================================================
NO BLIND OVERWRITE
============================================================

Never blindly overwrite an important artifact.

Before overwriting:

1. Identify the current version.
2. Identify ownership/role.
3. Determine Git tracking state.
4. Determine references.
5. Determine unique functionality.
6. Determine recovery path.
7. Establish checkpoint if appropriate.
8. Compare intended replacement.
9. Validate the replacement plan.
10. Then overwrite only if justified.

The previous version must remain recoverable whenever the
artifact is important.

============================================================
REPLACEMENT MUST PRESERVE + IMPROVE
============================================================

A replacement is acceptable only when BOTH are true:

A. REQUIRED EXISTING BEHAVIOR IS PRESERVED.

AND

B. THE TARGET BEHAVIOR IS IMPROVED OR THE REPLACEMENT IS
OBJECTIVELY MORE APPROPRIATE FOR ITS intended role.

Not sufficient evidence:

- shorter code;
- fewer files;
- fewer lines;
- newer framework;
- cleaner architecture;
- compilation;
- faster execution alone;
- subjective visual preference.

A replacement that improves one dimension but causes an
unacceptable regression is NOT an improvement.

Use:

CURRENT
→ ANALYZE
→ DEPENDENCIES
→ RISKS
→ PROPOSE
→ CHALLENGE
→ RECOVERY CHECKPOINT
→ MODIFY
→ BUILD
→ TEST
→ VALIDATE
→ COMPARE
→ DOCUMENT

If improvement cannot be demonstrated:

PRESERVE THE EXISTING VERSION.

============================================================
BLAST-RADIUS ANALYSIS
============================================================

Before executing any command capable of deleting, overwriting,
moving, renaming, synchronizing, cleaning, resetting, or
recursively modifying files, determine its blast radius.

Examples include:

Remove-Item
del
rmdir
rd
git clean
git reset
git restore
git checkout
Move-Item
Rename-Item
robocopy /MIR
recursive synchronization commands
bulk search-and-replace
automated refactoring
mass file generation
scripts that delete build/project files

Required sequence:

IDENTIFY TARGET
→ DETERMINE SCOPE
→ DETERMINE WHAT CHANGES
→ DETERMINE WHAT MAY BE LOST
→ CHECK RECOVERY
→ EXECUTE
→ VERIFY RESULT

Prefer the smallest possible scope.

Never use a broad destructive command when a narrow command
can accomplish the same objective.

============================================================
DESTRUCTIVE GIT OPERATIONS
============================================================

Git is the primary recovery mechanism when Git is available.

However, never assume Git protects everything.

Never use:

git reset --hard

git clean -fd

git clean -fdx

git restore .

git checkout .

git push --force

or equivalent destructive operations.

These are prohibited unless the project owner explicitly
authorizes the exact destructive operation.

Because broad command autonomy has been granted, do NOT infer
authorization for these commands from general command permission.

If recovery can be achieved without a destructive Git command,
use the safer method.

Never rewrite history destructively.

Never force-push.

============================================================
GIT-FIRST RECOVERY
============================================================

Before major changes:

1. Inspect git status.
2. Inspect current branch.
3. Inspect recent commits.
4. Determine whether the repository is healthy.
5. Determine whether relevant files are tracked.
6. Identify important untracked files.
7. Identify ignored-but-important files.
8. Establish a coherent checkpoint.
9. Prefer a dedicated branch or coherent checkpoint commit
   when appropriate.
10. Make changes in coherent commits.
11. Keep rollback possible.

Git is preferred.

Git is not magic.

============================================================
UNTRACKED / IGNORED FILE SAFETY
============================================================

Git cannot recover an untracked or ignored file merely because
it exists in the working tree.

Therefore:

- inspect git status;
- identify important untracked files;
- identify important ignored files;
- determine their purpose;
- preserve them;
- never blindly clean them;
- never delete them merely to obtain a clean Git status.

Do not equate:

CLEAN GIT STATUS

with:

SAFE PROJECT STATE.

============================================================
OUTSIDE-REPOSITORY ARTIFACT PROTECTION
============================================================

D:\ClarityBoostModels is outside the Android repository.

It may contain:

- production/reference pipelines;
- validation scripts;
- diagnostics;
- experiments;
- historical scripts;
- model-export tools;
- model artifacts;
- reference outputs;
- numerical validation evidence;
- image-quality evidence.

Do not assume these files are disposable.

Before changing important outside-repository artifacts:

- identify their role;
- classify them;
- identify whether they are authoritative;
- identify recovery;
- preserve evidence;
- record the change.

Do not perform cleanup simply because the directory is large.

============================================================
PYTHON WORKSPACE POLICY
============================================================

D:\ClarityBoostModels may contain multiple generations of work.

Classify files as:

PRODUCTION
REFERENCE
VALIDATION
DIAGNOSTIC
EXPERIMENTAL
HISTORICAL
UNKNOWN

Never classify based solely on filename.

Before relying on a Python file:

1. inspect it;
2. determine purpose;
3. classify it;
4. identify associated outputs;
5. compare competing scripts;
6. determine authority;
7. distinguish reference behavior from Android behavior.

Do not automatically integrate every Python file into Android.

The goal is to reproduce the required behavior, not blindly
port every implementation detail.

============================================================
IMPORTANT PYTHON REFERENCES
============================================================

Maintain awareness of potentially important files including:

clarityboost_production.py
combined_deterministic_pipeline.py

clarityboost_pipeline.py
clarityboost_pipeline_baseline.py
clarityboost_pipeline_reference.py

clarityboost_general.py
clarityboost_general_baseline.py
clarityboost_general_reference.py

align_face_test.py
detect_face_test.py
restore_face_test.py
reintegration_test.py
reintegration_test_deterministic.py

test_deterministic_gfpgan_real_image.py
validate_production_gfpgan.py

realesrgan_main.py
realesrgan_reference.py
realesrgan_test.py
test_realesrgan_real_image.py
validate_realesrgan_stage.py

diagnose_gfpgan_architecture.py
diagnose_gfpgan_decoder_layers.py
diagnose_gfpgan_determinism.py
diagnose_gfpgan_end_to_end_repro.py
diagnose_gfpgan_intermediate.py
diagnose_gfpgan_noise_neutralization.py
diagnose_gfpgan_onnx.py
diagnose_gfpgan_operator_divergence.py
diagnose_gfpgan_rootcause.py
diagnose_gfpgan_seeded_onnx_parity.py
diagnose_gfpgan_stylegan_math.py

export_gfpgan_deterministic.py
export_and_validate.py
export_models.py

These names do NOT establish authority.

Inspect before relying on them.

============================================================
NO CLEANUP WITHOUT PURPOSE
============================================================

Cleanup is not automatically beneficial.

Do not perform broad cleanup merely because the project contains:

- old Python files;
- diagnostics;
- tests;
- reference outputs;
- experiments;
- large files;
- generated files;
- unused-looking code;
- duplicate-looking artifacts.

First determine whether each item has:

- production value;
- reference value;
- validation value;
- historical value;
- recovery value.

Cleanup is a separate deliberate engineering activity.

============================================================
TWO-PASS REASONING
============================================================

Before consequential changes:

PASS 1 — UNDERSTAND

Understand:

- requested change;
- current implementation;
- dependencies;
- desired result;
- constraints;
- recovery.

PASS 2 — CHALLENGE

Ask:

- Could this remove functionality?
- Could this alter model behavior?
- Could this alter reference behavior?
- Could this introduce regression?
- Could this alter memory?
- Could this alter output quality?
- Could this break another feature?
- Is there a smaller change?
- Is the old implementation recoverable?
- Is the proposed improvement demonstrated?
- Is the command's blast radius known?
- Is there a safer alternative?
- Is this actually necessary?

Only after PASS 2 may implementation begin.

============================================================
CHANGE RECORD
============================================================

For every major architectural, AI, pipeline, model-integration,
or destructive change record:

DATE
CHANGE
REASON
FILES AFFECTED
DEPENDENCIES CHECKED
RECOVERY CHECKPOINT
EXPECTED BENEFIT
VALIDATION PERFORMED
RESULT
REGRESSIONS CHECKED
ROLLBACK STATUS

Use the existing constitution/change-control mechanism.

Do not create dozens of new documentation files.
