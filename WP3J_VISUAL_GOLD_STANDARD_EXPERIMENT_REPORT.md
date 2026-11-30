# WP3J — Visual Gold-Standard Experiment Report

**Audit Target:** Master Prompt 10 — Part F & Part G (`F1–F8`, `G1–G4`)  
**Device:** `emulator-5554` (`ClarityBoost_AndroidStudio`, Android 16 / API 36, `airplane_mode_on = 1`)  

## Evidence Ledger

- **[VERIFIED OUTPUT RESULT]** Generated and pulled `40 / 40` production-pipeline PNG outputs (`20` for `TEST_01_Male_Low_Quality_Input.png` `900x508`, `20` for `TEST_02_Male_Low_Quality_Input.jpeg` `548x1024`) covering all `13` runnable canonical modes, `3` Natural AI Clarity profiles (`light`, `natural`, `strong`), `3` Hair-Aware Matting outputs (`matting_alpha`, `matting_cutout`, `matting_defocus`), and `smart_eraser_manual`.
- **[VERIFIED OUTPUT RESULT]** Visual review at 100% and 200% (`WP3J_1130_TEST_01_*`, `WP3J_1130_TEST_02_*` vs `REF_01–REF_06`) confirmed:
  - `Natural Clarity` preserves original exposure and skin color (`lumaDrift` `0.09%–0.47%`, `chromaDelta` `0.42–0.46`).
  - `OrtFaceRestorer` padded close-up detection (`restored 1 faces` on `TEST_02`) + feathered YCbCr skin masking in `PortraitRelightStageHandler` eliminated dark-skin slate contours and restored natural pores/whiskers/lips without identity drift.
  - `Real-ESRGAN 4x` produced seam-free `3600x2032` (`TEST_01`, `1,330.23s`) and `2192x4096` (`TEST_02`, `427.95s` with `OptLevel.ALL_OPT`) outputs.
  - Honest remaining visual gaps: classical GrabCut matting on `TEST_01` retains minor upper-corner wall shadow near white shirt; `ai_denoise` mildly softens fine hair/stubble; `color_correction` retains mild greenish highlight cast on `TEST_02`; `low_light_enhancement` brightens already well-lit inputs when forced directly.
- **[VERIFIED EXECUTION RESULT]** `MediaStoreSaver` export to `Pictures/ClarityBoost/` verified on `emulator-5554` (`_id=102`, `WP3J_TEST_01_Gallery_1796014600672.png`, `363,296` bytes) and unit-tested (`MediaStoreSaverTest` `5/5`).
- **[PARTIAL / GAP NOTED]** Interactive UI click-through (manual Photo Picker -> UI progress -> Gallery app launch) was not automated with UI Automator/Espresso; runtime acceptance was executed via `WP3JFullAcceptanceAndExperimentsTest`, `PhaseBOfflinePersistenceTest`, `OrtFaceRestorerRegressionTest`, and `MainActivity` cold launch.
- **[BLOCKED]** Physical-device visual/camera/gallery validation: `BLOCKED / PENDING HARDWARE`.
