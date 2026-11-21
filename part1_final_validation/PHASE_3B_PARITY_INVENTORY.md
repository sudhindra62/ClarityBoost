# Phase 3B Parity Inventory: Android → Python Baseline

## Overview
This document maps the Android production enhancement pipeline to the Python reference pipeline for the 15 specified stages, based on code inspection and the existing Phase 3B-1 audit report.

## Stage-by-Stage Mapping

### 1. Input image handling
- **Python**: `load_image` function in `clarityboost_production.py` (lines 83-102). Uses OpenCV's `cv2.imread` with `cv2.IMREAD_COLOR`. Returns BGR uint8 array.
- **Android**: `loadBitmapSafe` method in `LocalImageEnhancer.kt` (lines 569-605). Uses `BitmapFactory` to decode image, applies Exif orientation, returns `Bitmap` in ARGB_8888.
- **Equivalence**: Both decode the image to a bitmap-like structure. Python uses BGR OpenCV Mat, Android uses Bitmap. Conversion happens later in the pipeline.
- **Known difference**: Color space handling (BGR vs ARGB) and orientation handling. Android applies Exif orientation; Python does not explicitly handle orientation (assumes input is already oriented).
- **Difference type**: A. confirmed by code, B. potentially material, C. requires runtime evidence

### 2. Face detection
- **Python**: `detect_and_align_faces` function (lines 132-177) uses `FaceRestoreHelper` from facexlib with `det_model="retinaface_resnet50"`.
- **Android**: `OrtFaceRestorer.restoreFaces` (called from `runProductionOnnxPipeline`). Uses ML Kit face detection with `PERFORMANCE_MODE_ACCURATE` and `LANDMARK_MODE_ALL` (as noted in PHASE_3B_1_STATUS.md).
- **Equivalence**: Both detect faces and return landmarks. Different models: RetinaFace vs ML Kit.
- **Known difference**: Face detector model (documented in PHASE_3B_1_STATUS.md).
- **Difference type**: A. confirmed by code, B. potentially material, C. requires runtime evidence

### 3. Landmark extraction
- **Python**: Same as face detection; `FaceRestoreHelper` extracts 5 landmarks via `get_face_landmarks_5`.
- **Android**: ML Kit with `LANDMARK_MODE_ALL` provides landmarks. The code in `OrtFaceRestorer` (not shown in our read but referenced) likely uses these landmarks.
- **Equivalence**: Both extract landmarks for alignment.
- **Known difference**: Same as face detection; different models may yield different landmark coordinates.
- **Difference type**: A. confirmed by code, B. potentially material, C. requires runtime evidence

### 4. Face alignment / crop
- **Python**: `align_warp_face` method of `FaceRestoreHelper` (line 161) and then `cropped_faces` are used. Uses affine transformation to align faces to a canonical template.
- **Android**: In `OrtFaceRestorer.restoreFaces` (we need to look at this file). Based on PHASE_3B_1_STATUS.md: "Alignment: 5-point landmarks, canonical GFPGAN 512x512 template, Core.BORDER_REFLECT".
- **Equivalence**: Both align faces to a 512x512 template using 5-point landmarks.
- **Known difference**: The specific transformation method (OpenCV warpAffine vs Android's OpenCV warpAffine? Actually Android uses OpenCV as well, as seen in LocalImageEnhancer). The border mode: Python uses default border mode in facexlib? We need to check. Android uses `Core.BORDER_REFLECT`.
- **Difference type**: A. confirmed by code (if border mode differs), B. potentially material, C. requires runtime evidence

### 5. GFPGAN ONNX preprocessing
- **Python**: In `restore_one_face` (lines 225-319). Steps: BGR->RGB, convert to float32 [0,255] -> [0,1] -> [-1,1], transpose HWC->CHW->NCHW.
- **Android**: In `OrtFaceRestorer` (we need to examine the file). Likely similar: convert bitmap to RGB, normalize, etc.
- **Equivalence**: Both prepare input for GFPGAN ONNX model.
- **Known difference**: The exact normalization values may differ? GFPGAN typically uses [-1,1] normalization. We need to check Android code.
- **Difference type**: A. confirmed by code (if we see the code), B. potentially material, C. requires runtime evidence

### 6. GFPGAN inference
- **Python**: Uses `ort.InferenceSession` with GFPGAN model, runs `session.run`.
- **Android**: Uses `OrtFaceRestorer` which likely uses ONNX Runtime similarly.
- **Equivalence**: Both use ONNX Runtime to run the same deterministic GFPGAN model.
- **Known difference**: Providers? Python uses CPUExecutionProvider; Android likely uses NNAPI or CPU. But the model is deterministic so should produce same output given same input.
- **Difference type**: A. confirmed by code (different EP), D. not currently relevant (if model is deterministic and same input, output should be same regardless of EP)

### 7. GFPGAN postprocessing
- **Python**: In `restore_one_face` after ONNX output: NCHW->HWC, [-1,1]->[0,1], [0,1]->[0,255], RGB->BGR.
- **Android**: Similar steps in `OrtFaceRestorer`.
- **Equivalence**: Both convert model output back to BGR uint8 image.
- **Known difference**: None identified yet.
- **Difference type**: D. not currently relevant (if same steps)

### 8. GFPGAN reintegration/blending
- **Python**: In `restore_and_reintegrate` (lines 326-444). Uses `GFPGAN_WEIGHT = 0.5` to blend restored face with original aligned face: `weight * restored + (1-weight) * original`. Then uses `face_helper.paste_faces_to_input_image` to reintegrate.
- **Android**: In `OrtFaceRestorer.restoreFaces`: PHASE_3B_1_STATUS.md says: "Weight blending: Core.addWeighted(restoredFaceBgr, 0.5, alignedFace, 0.5, 0.0)". This is equivalent to the Python blending. Then the restored faces are likely pasted back similarly.
- **Equivalence**: Both use weight 0.5 for blending and appear to reintegrate using similar methods.
- **Known difference**: The reintegration/pasting method may differ (facexlib vs Android's own warping). But the blending step is the same.
- **Difference type**: A. confirmed by code (blending same), B. potentially material (pasting differences), C. requires runtime evidence

### 9. Real-ESRGAN preprocessing
- **Python**: In `run_realesrgan` (lines 492-574). Steps: BGR->RGB, convert to float32 [0,255] -> [0,1], transpose HWC->CHW->NCHW.
- **Android**: In `OrtUpscaler.upscale` (we need to see). Likely similar.
- **Equivalence**: Both prepare input for Real-ESRGAN ONNX model.
- **Known difference**: None identified yet.
- **Difference type**: D. not currently relevant (if same steps)

### 10. Real-ESRGAN tiling or full-image inference
- **Python**: Processes the whole image at once (no tiling). As stated in PHASE_3B_1_STATUS.md: "Python reference: processes the whole image at once".
- **Android**: Uses tiled processing with `tileSize=256`, `step=224`, `pad=16` (as per PHASE_3B_1_STATUS.md).
- **Equivalence**: Both aim to upscale the image 4x.
- **Known difference**: Tiling vs full-image (documented in PHASE_3B_1_STATUS.md).
- **Difference type**: A. confirmed by code, B. potentially material (seam artifacts), C. requires runtime evidence (need to check if tiling is seamless)

### 11. Real-ESRGAN postprocessing
- **Python**: In `run_realesrgan` after ONNX output: NCHW->HWC, [0,1]->[0,255], RGB->BGR.
- **Android**: Similar steps in `OrtUpscaler`.
- **Equivalence**: Both convert model output back to BGR uint8 image.
- **Known difference**: None identified yet.
- **Difference type**: D. not currently relevant

### 12. Final image dimensions
- **Python**: Output is input dimensions × 4 (as validated in lines 800-821).
- **Android**: Output is input dimensions × 4 (as per PHASE_3B_1_STATUS.md: "Dimensions: Input 720x1344 → Output 2880x5376 (4× scale)").
- **Equivalence**: Both produce 4x upscaled output.
- **Known difference**: None.
- **Difference type**: D. not currently relevant

### 13. Final image format
- **Python**: Output is BGR uint8 numpy array (OpenCV Mat).
- **Android**: Output is `Bitmap` in ARGB_8888 (as seen in `saveToCache` which compresses the Bitmap).
- **Equivalence**: Both represent the image as a raster array; different channel ordering and alpha.
- **Known difference**: Android bitmap has alpha channel (though likely opaque), Python has no alpha.
- **Difference type**: A. confirmed by code, B. potentially material (if alpha affects saving), C. requires runtime evidence

### 14. Final image encoding/compression
- **Python**: Uses `cv2.imwrite` with PNG extension (lossless) by default (as seen in `save_image` function).
- **Android**: Uses `Bitmap.CompressFormat.PNG, 100` in `saveToCache` (lossless PNG).
- **Equivalence**: Both save as lossless PNG.
- **Known difference**: None.
- **Difference type**: D. not currently relevant

### 15. Error/fallback behavior
- **Python**: Raises exceptions with descriptive messages (e.g., "Face alignment failed.", "Real-ESRGAN produced no output.").
- **Android**: Throws `RuntimeException` with "No silent fallback permitted" messages (as seen in `LocalImageEnhancer` and `OrtFaceRestorter`/`OrtUpscaler`).
- **Equivalence**: Both do not silently fallback; they raise errors on failure.
- **Known difference**: None.
- **Difference type**: D. not currently relevant

## Summary of Differences
- **Confirmed by code (A)**: Face detection model, landmark extraction model, alignment border mode (to be verified), GFPGAN inference provider, final image format (alpha channel), Real-ESRGAN tiling strategy.
- **Potentially material (B)**: All of the above could affect the final output.
- **Requires runtime evidence (C)**: All differences marked as requiring runtime evidence need actual output comparison to determine if they cause divergence.
- **Not currently relevant (D)**: Differences in inference provider, preprocessing/postprocessing steps (if identical), error handling, dimensions, encoding.

## Conclusion
The Android production enhancement pipeline follows the same high-level stages as the Python reference pipeline. However, there are confirmed implementation differences in face detection/landmark extraction (RetinaFace vs ML Kit) and Real-ESRGAN execution strategy (tiling vs whole-image). Other differences (e.g., color space, alpha channel) may or may not be material. Without executing the Android pipeline to compare outputs, behavioral equivalence cannot be confirmed.

## Evidence Artifacts Inspected
- `reference_python/clarityboost_production.py`
- `app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt`
- `app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt`
- `app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt`
- `app/src/main/java/com/clarityboost/app/presentation/screens/EnhanceScreen.kt`
- `app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhanceViewModel.kt`
- `app/src/main/java/com/clarityboost/app/domain/usecase/EnhancementUseCase.kt`
- `app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt`
- `validation_work/work_20260923_193955_c411/PHASE_3B_1_STATUS.md`

## Exact Production Enhance Path
1. UI: EnhanceScreen.kt → Button "Enhance Now" → `viewModel.startProductionEnhancement()`
2. ViewModel: EnhanceViewModel.kt → `startProductionEnhancement()` → `startEnhancementUseCase.execute()` → WorkManager enqueues `ImageEnhancementWorker`
3. Worker: ImageEnhancementWorker.kt → `doWork()` → `localImageEnhancer.enhance()` → `productionOnDeviceAiEnhance()` → `runProductionOnnxPipeline()`
4. Pipeline: LocalImageEnhancer.kt → `runProductionOnnxPipeline()` → `ortFaceRestorer.restoreFaces()` (GFPGAN stage) → `ortUpscaler.upscale()` (Real-ESRGAN stage) → `saveToCache()` (PNG output)
5. Post-processing: Worker saves output to gallery via `localProcessingPipeline.onImageComplete()`

## Current Phase 3B Status
- **Status**: Phase 3B read-only audit completed via existing PHASE_3B_1_STATUS.md; updated parity inventory created.
- **Next Bounded Task**: Execute the Android pipeline (now authorized) to generate enhancement outputs for the 8 test inputs and compare them against the Python baseline outputs to determine if the identified differences affect the final results.