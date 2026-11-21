# Phase 1B-1: Python Reference Role Mapping - Coordinator Report

## File-Role Table

| File | Role | Primary Purpose |
|------|------|-----------------|
| **Worker A** | | |
| clarityboost_production.py | Main production pipeline | End-to-end image enhancement pipeline using deterministic ONNX models (GFPGAN + Real-ESRGAN) with face detection, alignment, restoration, reintegration, and upscaling |
| combined_deterministic_pipeline.py | Validation script | Validates deterministic GFPGAN → Real-ESRGAN pipeline repeatability and correctness |
| clarityboost_pipeline_reference.py | Reference implementation | PyTorch-based reference pipeline using official GFPGAN and Real-ESRGAN repositories |
| clarityboost_general_reference.py | Generalized pipeline | Enhancement pipeline with fallback mechanism if GFPGAN fails |
| **Worker B** | | |
| align_face_test.py | Alignment test | Tests face alignment using RetinaFace detection and affine transformation |
| detect_face_test.py | Detection test | Tests face detection with RetinaFace and visualization |
| restore_face_test.py | Restoration test | Tests GFPGAN ONNX restoration with correct preprocessing pipeline |
| reintegration_test.py | Reintegration test | Tests face reintegration using official PyTorch GFPGANer |
| reintegration_test_deterministic.py | Deterministic reintegration test | Tests face reintegration using deterministic GFPGAN ONNX model |
| **Worker C** | | |
| test_deterministic_gfpgan_real_image.py | GFPGAN validation | Validates deterministic GFPGAN ONNX repeatability and real-image processing |
| validate_production_gfpgan.py | GFPGAN validation | Validates production GFPGAN ONNX structure, randomness, and inference repeatability |
| realesrgan_reference.py | Real-ESRGAN reference | Reference implementation for Real-ESRGAN testing with tiling |
| realesrgan_test.py | Real-ESRGAN test | Identical to reference; validates Real-ESRGAN upscaling |
| test_realesrgan_real_image.py | Real-ESRGAN validation | Tests Real-ESRGAN upscaling on reintegrated real images |
| validate_realesrgan_stage.py | Real-ESRGAN validation | Validates Real-ESRGAN stage outputs (structure, randomness, repeatability) |

## Processing-Stage Map

| Stage | Responsible Files | Key Operations |
|-------|-------------------|----------------|
| **Input Loading** | clarityboost_production.py (load_image), clarityboost_pipeline_reference.py (cv2.imread), clarityboost_general_reference.py (load_image), Worker B/C test files (cv2.imread) | Read image from file, convert to appropriate color space |
| **Face Detection** | clarityboost_production.py (FaceRestoreHelper), clarityboost_pipeline_reference.py (GFPGANer.detect), clarityboost_general_reference.py (GFPGANer.detect), Worker B: align_face_test.py, detect_face_test.py (RetinaFace via facexlib) | Detect faces using RetinaFace (resnet50) model, return bounding boxes and 5-point landmarks |
| **Face Alignment** | clarityboost_production.py (FaceRestoreHelper.align_warp_face), clarityboost_pipeline_reference.py (handled internally by GFPGANer), clarityboost_general_reference.py (handled internally), Worker B: align_face_test.py (affine warp using estimated transform) | Warp detected faces to canonical alignment using similarity transform; output size 512x512 |
| **GFPGAN Preprocessing** | clarityboost_production.py (restore_one_face), clarityboost_pipeline_reference.py (internal), clarityboost_general_reference.py (internal), Worker C: test_deterministic_gfpgan_real_image.py, validate_production_gfpgan.py, restore_face_test.py, reintegration_test_deterministic.py | Convert BGR uint8 [0,255] → RGB → normalize to [0,1] → scale to [-1,1] → HWC → CHW → add batch dimension → NCHW float32 |
| **GFPGAN Inference** | clarityboost_production.py (ort.InferenceSession.run), clarityboost_pipeline_reference.py (GFPGANer.enhance), clarityboost_general_reference.py (GFPGANer.enhance), Worker C: test_deterministic_gfpgan_real_image.py, validate_production_gfpgan.py, restore_face_test.py, reintegration_test_deterministic.py | Run ONNX/PyTorch model; ONNX: deterministic GFPGAN v1.4; PyTorch: official GFPGAN v1.4 |
| **GFPGAN Postprocessing** | clarityboost_production.py (restore_one_face), clarityboost_pipeline_reference.py (internal), clarityboost_general_reference.py (internal), Worker C: test_deterministic_gfpgan_real_image.py, validate_production_gfpgan.py, restore_face_test.py, reintegration_test_deterministic.py | Convert NCHW → HWC → scale [-1,1] → [0,1] → clamp → [0,255] → round → uint8 → RGB → BGR |
| **Face Reintegration** | clarityboost_production.py (FaceRestoreHelper.paste_faces_to_input_image), clarityboost_pipeline_reference.py (GFPGANer.paste_back=True), clarityboost_general_reference.py (GFPGANer.paste_back=True), Worker B: reintegration_test.py, reintegration_test_deterministic.py (FaceRestoreHelper) | Blend restored faces with original aligned image using GFPGAN_WEIGHT (0.5) via weighted sum, then paste back using inverse affine matrices |
| **Real-ESRGAN Preprocessing** | clarityboost_production.py (run_realesrgan), clarityboost_pipeline_reference.py (RealESRGANer.enhance), clarityboost_general_reference.py (RealESRGANer.enhance), Worker C: realesrgan_reference.py, realesrgan_test.py, test_realesrgan_real_image.py, validate_realesrgan_stage.py | Convert BGR uint8 [0,255] → RGB → normalize to [0,1] → HWC → CHW → add batch dimension → NCHW float32 |
| **Real-ESRGAN Inference** | clarityboost_production.py (ort.InferenceSession.run), clarityboost_pipeline_reference.py (RealESRGANer.enhance), clarityboost_general_reference.py (RealESRGANer.enhance), Worker C: realesrgan_reference.py, realesrgan_test.py, test_realesrgan_real_image.py, validate_realesrgan_stage.py | Run ONNX/PyTorch model; ONNX: realesrgan_x4; PyTorch: RealESRGAN_x4plus |
| **Real-ESRGAN Postprocessing** | clarityboost_production.py (run_realesrgan), clarityboost_pipeline_reference.py (internal), clarityboost_general_reference.py (internal), Worker C: realesrgan_reference.py, realesrgan_test.py, test_realesrgan_real_image.py, validate_realesrgan_stage.py | Convert NCHW → HWC → clamp [0,1] → [0,255] → round → uint8 → RGB → BGR |
| **Tiling (Real-ESRGAN)** | clarityboost_pipeline_reference.py (tile=512, tile_pad=20, pre_pad=10), clarityboost_general_reference.py (tile=256, tile_pad=10, pre_pad=10), Worker C: realesrgan_reference.py/test (tile=256, tile_pad=32, pre_pad=10) | Split large images into tiles with padding to handle VRAM limits; process each tile separately |
| **Output Saving** | clarityboost_production.py (save_image), clarityboost_pipeline_reference.py (cv2.imwrite), clarityboost_general_reference.py (save_output), Worker C: all test scripts (cv2.imwrite) | Save final enhanced image to disk as PNG (lossless) |

## Dependency Map

### Local Python File Dependencies (Import Graph)
```
clarityboost_production.py
├── facexlib.utils.face_restoration_helper
├── onnxruntime
├── cv2
├── numpy
├── os
└── sys

clarityboost_pipeline_reference.py
├── torch
├── gfpgan (official)
├── basicsr.archs.rrdbnet_arch
├── realesrgan (official)
├── cv2
├── numpy
└── os

clarityboost_general_reference.py
├── torch
├── gfpgan (official)
├── basicsr.archs.rrdbnet_arch
├── realesrgan (official)
├── cv2
├── numpy
└── os

# Worker B files (shared dependencies)
align_face_test.py
detect_face_test.py
restore_face_test.py
reintegration_test.py
reintegration_test_deterministic.py
├── facexlib.detection
├── facexlib.detection.retinaface
├── facexlib.detection.retinaface_utils
├── torch
├── cv2
└── numpy

# Worker C files (shared dependencies)
test_deterministic_gfpgan_real_image.py
validate_production_gfpgan.py
realesrgan_reference.py
realesrgan_test.py
test_realesrgan_real_image.py
validate_realesrgan_stage.py
├── cv2
├── numpy
├── onnxruntime
└── (some import torch for model loading in validation scripts)
```

### Cross-Worker Dependencies
- No direct Python file imports between workers (all are standalone scripts)
- Shared dependencies: OpenCV, NumPy, ONNX Runtime, PyTorch (in some), facexlib
- Model file dependencies: All workers reference the same ONNX model files:
  - `gfpgan_v1.4_deterministic.onnx`
  - `gfpgan_v1.4_deterministic.onnx.data`
  - `realesrgan_x4.onnx`
  - `realesrgan_x4.onnx.data`

## Candidate Authoritative Pipeline

Based on evidence from the files inspected, **clarityboost_production.py** is the candidate authoritative production reference pipeline for the following reasons:

1. **Matches Android Pipeline Stages**: 
   - Executes the exact sequence: Input → Face Detection → Alignment → GFPGAN → Reintegration → Real-ESRGAN → Output
   - Uses the same deterministic ONNX models as specified in the Android assets
   - Implements identical preprocessing/postprocessing steps as described in the validation gates

2. **Correct Model Usage**:
   - Loads `gfpgan_v1.4_deterministic.onnx` and `realesrgan_x4.onnx` directly
   - Uses ONNX Runtime with CPUExecutionProvider (matching Android constraints)
   - Applies GFPGAN_WEIGHT = 0.5 during reintegration blending

3. **Complete Pipeline Implementation**:
   - Includes all stages: face detection (via FaceRestoreHelper), alignment, restoration, reintegration, and upscaling
   - Saves intermediate GFPGAN output for verification
   - Validates output dimensions and data types
   - Handles both face and no-face cases appropriately

4. **Validation Alignment**:
   - The validation scripts in Worker C (e.g., validate_production_gfpgan.py, validate_realesrgan_stage.py) are designed to verify the correctness of this pipeline's components
   - Combined deterministic pipeline validation (Worker A) builds upon this foundation

5. **No Fallbacks or Alternatives**:
   - Unlike clarityboost_general_reference.py, it does not include fallback mechanisms
   - Unlike clarityboost_pipeline_reference.py, it uses the validated ONNX models rather than PyTorch equivalents
   - It is the most direct translation of the intended Android enhancement pipeline to Python for reference purposes

**Evidence from File Content**:
- The file opens with a clear header comment describing the pipeline: "Deterministic GFPGAN ONNX + Real-ESRGAN x4 ONNX"
- The main() function orchestrates all stages in the correct order
- Model loading and inference use the exact ONNX file names specified in the Android assets
- Preprocessing and postprocessing steps match the documented requirements ([0,255]→[0,1]→[-1,1]→NCHW for GFPGAN, [0,255]→[0,1]→NCHW for Real-ESRGAN)
- Face reintegration uses the documented weight of 0.5
- Output saving uses lossless PNG format

## Unresolved Questions

1. **Exact Preprocessing Numerical Details**:
   - While the scripts show the transformation steps, we need to verify the exact numerical ranges used in the Android pipeline (e.g., whether [0,255]→[0,1] uses division by 255.0 or 255, and whether [-1,1]→[0,1] uses (x+1)/2 or alternative formulation)

2. **Tiling Parameters Consistency**:
   - Different scripts use different tiling parameters:
     - clarityboost_pipeline_reference.py: tile=512, tile_pad=20, pre_pad=10
     - clarityboost_general_reference.py: tile=256, tile_pad=10, pre_pad=10
     - Worker C validation scripts: tile=256, tile_pad=32, pre_pad=10
   - Need to determine which parameters match the Android implementation

3. **Face Detection Model Specifics**:
   - All scripts use `retinaface_resnet50` via facexlib, but we need to confirm:
     - Confidence threshold used (0.5 in Worker B tests)
     - NMS threshold (0.4 in Worker B tests)
     - Whether landmarks are exactly the 5-point set used by GFPGAN (left eye, right eye, nose, left mouth, right mouth)

4. **Intermediate Image Handling**:
   - clarityboost_production.py saves an intermediate GFPGAN output (`clarityboost_production_gfpgan.png`)
   - Need to verify if this intermediate is used or required in the Android pipeline

5. **Device and Provider Selection**:
   - The Python scripts default to CPUExecutionProvider for ONNX models
   - Need to verify if Android uses NNAPI, GPU, or other execution providers under certain conditions

6. **Randomness and Determinism Verification**:
   - While validation scripts check for repeatability (max_diff == 0), we need to confirm this holds across multiple runs with the exact same inputs as used in Android

## Scope Confirmation

✅ **Phase 1B-1 Scope Completion**: 
- All assigned files for Workers A, B, and C have been read and analyzed
- File-role table, processing-stage map, dependency map, and candidate authoritative pipeline have been documented
- Unresolved questions have been identified for subsequent phases
- No modifications were made to any files (inspection-only constraint maintained)
- No Python scripts were executed (validation-only approach followed)

The analysis confirms that clarityboost_production.py represents the most authoritative end-to-end reference pipeline matching the described Android enhancement flow, using the validated deterministic ONNX models with correct preprocessing and postprocessing steps.

**Next Step**: Await further instructions before proceeding to Phase 1B-2 (Python execution) or Android analysis.