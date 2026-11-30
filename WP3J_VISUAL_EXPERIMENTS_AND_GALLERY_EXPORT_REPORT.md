# WP3J — Visual Experiments & Android Gallery Export Report

**Work Package:** WP3J (Master Prompt 10 — Continuation and Completion Order)  
**Device:** `emulator-5554` (`ClarityBoost_AndroidStudio`, Android 16 / API 36, `airplane_mode_on = 1`)  
**Inputs:** `TEST_01_Male_Low_Quality_Input.png` (`900x508`), `TEST_02_Male_Low_Quality_Input.jpeg` (`548x1024`), benchmarked visually against `REF_01–REF_06`.  
**Date:** 2026-11-30  

---

## 1. Execution & Export Summary

- **40 / 40 Fresh Visual Outputs Generated & Pulled:**
  - `20` artifacts for `TEST_01` and `20` artifacts for `TEST_02` covering all `13` runnable canonical modes, `3` Natural AI Clarity profiles (`light`, `natural`, `strong`), `3` Hair-Aware Matting outputs (`matting_alpha`, `matting_cutout`, `matting_defocus`), and manual-mask `Smart Eraser` (`smart_eraser_manual`).
- **Gallery Export (`MediaStoreSaver`):** Verified `Pictures/ClarityBoost/` `MediaStore` entries (`_id=102`, `WP3J_TEST_01_Gallery_1796014600672.png`, `363,296` bytes) with `IS_PENDING` 1 -> 0 transition and partial-entry cleanup (`MediaStoreSaverTest` `5/5` + `WP3JFullAcceptanceAndExperimentsTest#test03`).

---

## 2. Measured Latencies & Quantitative Metrics (Post-Fix Runs)

| Mode / Profile | `TEST_01` (`900x508`) Duration | `TEST_02` (`548x1024`) Duration | Quantitative / Visual Notes |
|:---------------|:-------------------------------|:--------------------------------|:----------------------------|
| `natural_clarity_light` | `<2s` | `<2s` | Luma drift `0.09%` / `0.09%`, `chromaDelta=0.42/0.43`, `lapVar 1.39x/1.24x` |
| `natural_clarity_natural` | `<2s` | `<2s` | Luma drift `0.12%` / `0.15%`, `chromaDelta=0.46/0.44`, `lapVar 2.06x/1.59x` |
| `natural_clarity_strong` | `<2s` | `<2s` | Luma drift `0.30%` / `0.47%`, `chromaDelta=0.46/0.45`, `lapVar 3.00x/2.02x` |
| `ai_auto_enhance` | `116.80s` | `125.92s` | Restores `TEST_02` pores/whiskers crisply; `lapVar 10.03x/4.48x` |
| `ai_face_restoration` | `108.28s` | `189.56s` | Padded ML Kit detects `TEST_02` face (`1/1`); feathered YCbCr mask removed slate blotches |
| `ai_uhd_upscaling` (`4x`) | `1,330.23s` (`3600x2032`, `6.78 MB`) | `427.95s` (`2192x4096`, `8.09 MB`) | `OptLevel.ALL_OPT` cut 15-tile `TEST_02` to `7m 08s`; zero tile seams |
| `ai_deblur` (NAFNet) | `116.07s` | `75.26s` | Natural mild deblur (`lapVar 1.31x/1.15x`) |
| `background_enhance` (Matting) | `35.57s` | `50.58s` | Continuous alpha transition px (`13..242`): `61,878` (`TEST_01`) / `76,103` (`TEST_02`) |
| `scratch_removal` | `24.38s` | `27.69s` | Clean defect/manual-mask inpainting |
| `ai_denoise` | `24.10s` | `22.97s` | Reduced blur (`epsilon=0.0025`); still slightly softens `TEST_01` fine texture |
| `color_correction` | `11.04s` | `22.50s` | Fixed `CV_32F` WB + continuous shoulder; mild green tint remains on `TEST_02` shadow |
| `low_light_enhancement` | `11.68s` | `21.18s` | Brightens well-lit inputs (`TEST_01`/`TEST_02`) noticeably when forced manually |
| `old_photo_restoration` (`PROTOTYPE`) | `103.77s` | `167.65s` | Clean GFPGAN + tone pipeline; no slate contours |
| `ai_beautify` (`PROTOTYPE`) | `121.50s` | `189.91s` | Clean GFPGAN + tone pipeline; no slate contours |
| `jpeg_artifact_removal` (`PROTOTYPE`) | `11.93s` | `21.30s` | Subtle deblocking |
| `smart_sharpening` | `11.70s` | `22.28s` | Clean acutance (`lapVar 2.74x/3.50x`, `lumaDrift=0.01%`) |

---

## 3. Honest Visual Quality Audit (100% & 200% Crops vs `REF_01–REF_06`)

- **Strengths Verified:** `Natural Clarity` (`LIGHT/NATURAL/STRONG`) preserves authentic skin color and exposure (`<0.5%` luma drift). On `TEST_02`, adding 25% padded close-up detection to `OrtFaceRestorer` plus feathered YCbCr skin masking in `PortraitRelightStageHandler` eliminated dark-skin threshold blotches and restored sharp pores, eyelashes, and lip texture without identity drift. `Real-ESRGAN 4x` produces smooth, seam-free `2192x4096` and `3600x2032` outputs.
- **Remaining Visual Limitations:** Classical GrabCut matting (`TEST_01`) retains minor upper-corner wall shadow near white clothing; `ai_denoise` still mildly softens fine beard/hair detail; `color_correction` retains a mild greenish highlight cast on `TEST_02`'s cool shadow tint; `low_light_enhancement` applies strong gamma lift even on non-dark inputs when invoked directly.
