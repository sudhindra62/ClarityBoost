# CLARITYBOOST RECOVERY PROTOCOL
*File 5 of 5: Recovery Mechanisms, Model Integrity, Stop Conditions, and Self-Audit*

============================================================
NO ROUTINE SAFETY-ARCHIVE FOLDER
============================================================

Do NOT create:

SAFETY_ARCHIVE

backup

backup2

backup_final

or scattered duplicate backup trees as the routine recovery
mechanism.

Use Git/checkpoints as the primary recovery system.

However, if an important artifact is outside Git and cannot be
recovered through Git, establish an appropriate safe recovery
mechanism before changing it.

Do not create unnecessary permanent duplicate trees.

============================================================
MODEL INTEGRITY TRIPWIRE
============================================================

The following are frozen production model artifacts:

gfpgan_v1.4_deterministic.onnx
gfpgan_v1.4_deterministic.onnx.data

realesrgan_x4.onnx
realesrgan_x4.onnx.data

They are immutable production artifacts.

Do NOT:

- retrain;
- regenerate;
- re-export;
- quantize;
- simplify;
- optimize;
- patch;
- modify;
- replace

these artifacts during ordinary application development.

A new model version requires a deliberately separate model
validation/versioning process.

Expected hashes:

GFPGAN ONNX:

9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB

GFPGAN DATA:

B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D

Real-ESRGAN ONNX:

1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C

Real-ESRGAN DATA:

E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444

These hashes are PROJECT HISTORY unless freshly verified.

Never claim a hash was freshly verified unless you actually
computed it.

============================================================
MODEL HASH TRIPWIRE
============================================================

If a frozen production model unexpectedly changes hash:

STOP.

Do not:

- repair it automatically;
- re-export it;
- overwrite it;
- replace it;
- optimize it;
- regenerate it.

Report:

- expected hash;
- observed hash;
- affected artifact;
- time/context of discovery;
- operation immediately preceding discovery;
- whether the file was tracked;
- recovery options.

Restore only through a known-safe recovery path.

============================================================
OLD MODEL / OLD PIPELINE PROTECTION
============================================================

Never silently switch to an older model or enhancement
implementation because the production pipeline fails.

Never conceal a failure by invoking:

- an old enhancement algorithm;
- an obsolete TFLite model;
- a fallback beautification path;
- an alternate cloud service;
- an unrelated image-processing implementation.

Failure must remain visible.

============================================================
NO SILENT FALLBACK
============================================================

If production AI inference fails:

1. expose the failure;
2. capture the actual error;
3. identify the failing stage;
4. diagnose the stage;
5. repair the real problem;
6. retest.

Do not make a failed production AI pipeline appear successful.

Do not silently substitute another enhancement algorithm.

============================================================
AUTOMATIC STOP CONDITIONS
============================================================

STOP and report instead of continuing automatically if:

1. A frozen production model hash unexpectedly changes.
2. A required file disappears unexpectedly.
3. A large unexpected number of files changes.
4. Git state becomes unexpectedly destructive or inconsistent.
5. Recovery of an important artifact cannot be established.
6. Constitution rules conflict with actual repository state and
   evidence cannot resolve the conflict.
7. An unknown critical production dependency is discovered.
8. Irreplaceable project/reference evidence may be destroyed.
9. An unexplained quality regression occurs.
10. An immutable project goal would change.
11. A security/privacy/local-only boundary would weaken.
12. Command blast radius cannot be determined reliably.
13. Undocumented critical functionality is discovered.
14. A validation gate would need to be weakened to claim success.
15. The agent cannot determine which implementation is
    authoritative.
16. Two project artifacts appear authoritative but conflict.
17. An important file exists outside Git with no recovery path.
18. A proposed cleanup could destroy historical evidence.
19. A generated artifact unexpectedly replaces an existing
    artifact without a verified reason.
20. A test result contradicts the documented project state.
21. The agent is tempted to use a workaround merely to make a
    test/build pass.
22. The only available solution violates an immutable project
    truth.
23. The agent cannot distinguish whether a change is reversible.
24. A previous agent claim is the only evidence for a critical
    success condition.

Stopping is preferable to making an unsafe assumption.

============================================================
FINAL SELF-AUDIT
============================================================

After editing the constitution or completing major tasks:

Verify:

1. Exactly five constitution files exist.
2. No sixth constitution file was created.
3. No new constitution folder was created.
4. No application source changed.
5. No Python pipeline changed.
6. No ONNX model changed.
7. No .onnx.data changed.
8. No model asset changed.
9. No Gradle changed.
10. No Firebase changed.
11. No UI changed.
12. No required project files were deleted.
13. No backup-tree clutter was created.
14. Important untracked files were not discarded.
15. The four frozen model hashes remain unchanged if they were
    inspected/verified during this task.
16. All valid previous constitution rules remain represented.
17. All new autonomous-agent protections are represented.
18. Naming contradictions have been resolved.
19. Evidence labels are explicit.
20. No unsupported success claims remain.
21. Project-state requirements are present.
22. Recovery requirements are present.
23. Validation gates are present.
24. Model protection is present.
25. Local-only requirements are present.
26. Original Gallery protection is present.
27. No-silent-fallback protection is present.
28. Replacement and regression barriers are present.
29. Automatic stop conditions are present.
30. The constitution remains practical and readable.
