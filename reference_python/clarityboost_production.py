import os
import sys
import cv2
import numpy as np
import onnxruntime as ort

from facexlib.utils.face_restoration_helper import FaceRestoreHelper


# ============================================================
# CLARITYBOOST - PRODUCTION IMAGE ENHANCEMENT
#
# Deterministic GFPGAN ONNX
# +
# Real-ESRGAN x4 ONNX
#
# Pipeline:
#
# Input
#   ↓
# Face Detection
#   ↓
# Face Alignment
#   ↓
# Deterministic GFPGAN
#   ↓
# Face Reintegration
#   ↓
# Real-ESRGAN x4
#   ↓
# Final Output
# ============================================================


# ============================================================
# SETTINGS
# ============================================================

GFPGAN_MODEL = r"gfpgan_v1.4_deterministic.onnx"

REALESRGAN_MODEL = r"realesrgan_x4.onnx"

DEFAULT_OUTPUT = r"clarityboost_production_output.png"

GFPGAN_WEIGHT = 0.5

GFPGAN_PROVIDER = "CPUExecutionProvider"

REALESRGAN_PROVIDER = "CPUExecutionProvider"


# ============================================================
# 1. CHECK REQUIRED FILES
# ============================================================

def check_files():

    print("[1/8] Checking required model files...")

    if not os.path.isfile(GFPGAN_MODEL):
        raise FileNotFoundError(
            f"Missing deterministic GFPGAN model:\n"
            f"{GFPGAN_MODEL}"
        )

    if not os.path.isfile(REALESRGAN_MODEL):
        raise FileNotFoundError(
            f"Missing Real-ESRGAN model:\n"
            f"{REALESRGAN_MODEL}"
        )

    print("      GFPGAN ONNX found:")
    print(f"      {os.path.abspath(GFPGAN_MODEL)}")

    print("      Real-ESRGAN ONNX found:")
    print(f"      {os.path.abspath(REALESRGAN_MODEL)}")


# ============================================================
# 2. LOAD INPUT IMAGE
# ============================================================

def load_image(input_path):

    print("[2/8] Loading input image...")

    image = cv2.imread(
        input_path,
        cv2.IMREAD_COLOR
    )

    if image is None:
        raise ValueError(
            f"Could not read image:\n{input_path}"
        )

    h, w = image.shape[:2]

    print(f"      Input size : {w} x {h}")
    print(f"      Image type : {image.dtype}")

    return image


# ============================================================
# 3. CREATE FACE RESTORE HELPER
# ============================================================

def create_face_helper(device):

    print("[3/8] Creating FaceRestoreHelper...")

    helper = FaceRestoreHelper(
        upscale_factor=1,
        face_size=512,
        crop_ratio=(1, 1),
        det_model="retinaface_resnet50",
        save_ext="png",
        use_parse=True,
        device=device
    )

    print("      FaceRestoreHelper created.")

    return helper


# ============================================================
# 4. FACE DETECTION + ALIGNMENT
# ============================================================

def detect_and_align_faces(
    image,
    face_helper
):

    print("[4/8] Detecting and aligning faces...")

    face_helper.clean_all()

    face_helper.read_image(image)

    face_helper.get_face_landmarks_5(
        only_center_face=False,
        resize=640,
        eye_dist_threshold=5
    )

    face_count = len(
        face_helper.all_landmarks_5
    )

    print(f"      Faces detected : {face_count}")

    if face_count == 0:

        print("      No faces detected.")

        return 0

    face_helper.align_warp_face()

    aligned_count = len(
        face_helper.cropped_faces
    )

    print(
        f"      Faces aligned  : {aligned_count}"
    )

    if aligned_count == 0:

        raise RuntimeError(
            "Face alignment failed."
        )

    return aligned_count


# ============================================================
# 5. LOAD DETERMINISTIC GFPGAN
# ============================================================

def load_gfpgan():

    print("[5/8] Loading deterministic GFPGAN ONNX...")

    session = ort.InferenceSession(
        GFPGAN_MODEL,
        providers=[GFPGAN_PROVIDER]
    )

    input_meta = session.get_inputs()[0]

    output_meta = session.get_outputs()[0]

    print("      GFPGAN loaded.")

    print(
        "      Provider:",
        session.get_providers()
    )

    print(
        "      Input :",
        input_meta.name,
        input_meta.shape,
        input_meta.type
    )

    print(
        "      Output:",
        output_meta.name,
        output_meta.shape,
        output_meta.type
    )

    return session, input_meta, output_meta


# ============================================================
# 6. RESTORE ONE FACE WITH GFPGAN
# ============================================================

def restore_one_face(
    cropped_face,
    session,
    input_meta,
    output_meta
):

    # --------------------------------------------------------
    # FaceRestoreHelper gives us:
    #
    # BGR uint8 [0,255]
    #
    # Deterministic GFPGAN expects:
    #
    # BGR
    #   ↓
    # RGB
    #   ↓
    # [0,255] -> [0,1]
    #   ↓
    # [0,1] -> [-1,1]
    #   ↓
    # HWC -> CHW -> NCHW
    # --------------------------------------------------------

    rgb = cv2.cvtColor(
        cropped_face,
        cv2.COLOR_BGR2RGB
    )

    tensor = (
        rgb.astype(np.float32) / 255.0
    )

    tensor = (
        tensor - 0.5
    ) / 0.5

    tensor = tensor.transpose(
        2,
        0,
        1
    )

    tensor = np.expand_dims(
        tensor,
        axis=0
    ).astype(np.float32)

    # --------------------------------------------------------
    # GFPGAN ONNX
    # --------------------------------------------------------

    output = session.run(
        [output_meta.name],
        {
            input_meta.name: tensor
        }
    )[0]

    # --------------------------------------------------------
    # NCHW -> HWC
    # [-1,1] -> [0,1]
    # [0,1] -> [0,255]
    # RGB -> BGR
    # --------------------------------------------------------

    result = output[0]

    result = result.transpose(
        1,
        2,
        0
    )

    result = (
        result + 1.0
    ) / 2.0

    result = np.clip(
        result,
        0.0,
        1.0
    )

    result = (
        result * 255.0
    ).round().astype(np.uint8)

    result = cv2.cvtColor(
        result,
        cv2.COLOR_RGB2BGR
    )

    return result


# ============================================================
# 7. GFPGAN RESTORATION + REINTEGRATION
# ============================================================

def restore_and_reintegrate(
    image,
    face_helper
):

    print("[6/8] Restoring faces with deterministic GFPGAN...")

    session, input_meta, output_meta = load_gfpgan()

    restored_count = 0

    for index, cropped_face in enumerate(
        face_helper.cropped_faces
    ):

        print(
            f"      Restoring face "
            f"{index + 1}/"
            f"{len(face_helper.cropped_faces)}..."
        )

        restored_face = restore_one_face(
            cropped_face,
            session,
            input_meta,
            output_meta
        )

        # ----------------------------------------------------
        # Match official GFPGAN weight behavior.
        #
        # weight = 1.0
        #     full restored face
        #
        # weight = 0.0
        #     original aligned face
        #
        # weight = 0.5
        #     balanced restoration
        # ----------------------------------------------------

        if GFPGAN_WEIGHT < 1.0:

            restored_face = (
                GFPGAN_WEIGHT * restored_face.astype(
                    np.float32
                )
                +
                (1.0 - GFPGAN_WEIGHT)
                * cropped_face.astype(
                    np.float32
                )
            )

            restored_face = np.clip(
                restored_face,
                0,
                255
            ).round().astype(
                np.uint8
            )

        # ----------------------------------------------------
        # IMPORTANT:
        #
        # add_restored_face() expects ONE face,
        # not the complete list.
        # ----------------------------------------------------

        face_helper.add_restored_face(
            restored_face
        )

        restored_count += 1

    print(
        f"      Faces restored : {restored_count}"
    )

    if restored_count == 0:

        print(
            "      No faces restored."
        )

        return image.copy(), restored_count

    # --------------------------------------------------------
    # Generate inverse affine matrices.
    # --------------------------------------------------------

    face_helper.get_inverse_affine()

    # --------------------------------------------------------
    # Paste restored faces back into original image.
    # --------------------------------------------------------

    restored_image = (
        face_helper.paste_faces_to_input_image(
            upsample_img=None
        )
    )

    if restored_image is None:

        raise RuntimeError(
            "Face reintegration failed."
        )

    print(
        "      Face reintegration complete."
    )

    print(
        "      Restored image:",
        restored_image.shape
    )

    return restored_image, restored_count


# ============================================================
# 8. LOAD REAL-ESRGAN ONNX
# ============================================================

def load_realesrgan():

    print("[7/8] Loading Real-ESRGAN x4 ONNX...")

    session = ort.InferenceSession(
        REALESRGAN_MODEL,
        providers=[REALESRGAN_PROVIDER]
    )

    input_meta = session.get_inputs()[0]

    output_meta = session.get_outputs()[0]

    print("      Real-ESRGAN loaded.")

    print(
        "      Provider:",
        session.get_providers()
    )

    print(
        "      Input :",
        input_meta.name,
        input_meta.shape,
        input_meta.type
    )

    print(
        "      Output:",
        output_meta.name,
        output_meta.shape,
        output_meta.type
    )

    return session, input_meta, output_meta


# ============================================================
# 9. RUN REAL-ESRGAN x4
# ============================================================

def run_realesrgan(
    image,
    session,
    input_meta,
    output_meta
):

    print("      Running Real-ESRGAN x4...")

    # --------------------------------------------------------
    # OpenCV:
    #
    # BGR uint8 [0,255]
    #
    # Real-ESRGAN ONNX:
    #
    # RGB [0,1]
    # HWC -> CHW -> NCHW
    # --------------------------------------------------------

    rgb = cv2.cvtColor(
        image,
        cv2.COLOR_BGR2RGB
    )

    tensor = (
        rgb.astype(np.float32) / 255.0
    )

    tensor = tensor.transpose(
        2,
        0,
        1
    )

    tensor = np.expand_dims(
        tensor,
        axis=0
    ).astype(np.float32)

    # --------------------------------------------------------
    # ONNX inference
    # --------------------------------------------------------

    output = session.run(
        [output_meta.name],
        {
            input_meta.name: tensor
        }
    )[0]

    # --------------------------------------------------------
    # NCHW -> HWC
    # [0,1] -> [0,255]
    # RGB -> BGR
    # --------------------------------------------------------

    result = output[0]

    result = result.transpose(
        1,
        2,
        0
    )

    result = np.clip(
        result,
        0.0,
        1.0
    )

    result = (
        result * 255.0
    ).round().astype(
        np.uint8
    )

    result = cv2.cvtColor(
        result,
        cv2.COLOR_RGB2BGR
    )

    return result


# ============================================================
# 10. SAVE IMAGE
# ============================================================

def save_image(
    image,
    output_path
):

    success = cv2.imwrite(
        output_path,
        image
    )

    if not success:

        raise RuntimeError(
            f"Could not save output:\n"
            f"{output_path}"
        )

    print(
        f"      Saved: {os.path.abspath(output_path)}"
    )


# ============================================================
# MAIN
# ============================================================

def main():

    if len(sys.argv) < 2:

        print()
        print("Usage:")
        print()
        print(
            'python clarityboost_production.py '
            '"input_image"'
        )
        print()
        print("Optional output:")
        print()
        print(
            'python clarityboost_production.py '
            '"input_image" "output_image.png"'
        )
        print()

        return

    input_path = sys.argv[1]

    if len(sys.argv) >= 3:

        output_path = sys.argv[2]

    else:

        output_path = DEFAULT_OUTPUT

    print()
    print("=" * 70)
    print(
        "CLARITYBOOST - PRODUCTION "
        "DETERMINISTIC ENHANCEMENT"
    )
    print("=" * 70)
    print()

    print("Input :")
    print(f"  {input_path}")

    print()

    print("Output:")
    print(f"  {output_path}")

    print()

    # --------------------------------------------------------
    # 1. Check models
    # --------------------------------------------------------

    check_files()

    # --------------------------------------------------------
    # 2. Load image
    # --------------------------------------------------------

    original = load_image(
        input_path
    )

    # --------------------------------------------------------
    # Face processing device.
    #
    # ONNX models remain CPUExecutionProvider because
    # those are the validated providers for the models.
    # --------------------------------------------------------

    try:

        import torch

        device = (
            "cuda"
            if torch.cuda.is_available()
            else "cpu"
        )

    except Exception:

        device = "cpu"

    print()
    print("Face-processing device:", device)

    # --------------------------------------------------------
    # 3. Face helper
    # --------------------------------------------------------

    face_helper = create_face_helper(
        device
    )

    # --------------------------------------------------------
    # 4. Detection + alignment
    # --------------------------------------------------------

    face_count = detect_and_align_faces(
        original,
        face_helper
    )

    # --------------------------------------------------------
    # No face case.
    #
    # We still perform Real-ESRGAN enhancement on
    # the complete image.
    # --------------------------------------------------------

    if face_count == 0:

        print()
        print(
            "No face restoration will be performed."
        )

        gfpgan_result = original.copy()

        restored_count = 0

    else:

        # ----------------------------------------------------
        # 5. Deterministic GFPGAN + reintegration
        # ----------------------------------------------------

        gfpgan_result, restored_count = (
            restore_and_reintegrate(
                original,
                face_helper
            )
        )

    # --------------------------------------------------------
    # Save GFPGAN intermediate
    # --------------------------------------------------------

    intermediate_path = (
        "clarityboost_production_gfpgan.png"
    )

    print()
    print(
        "Saving GFPGAN intermediate..."
    )

    save_image(
        gfpgan_result,
        intermediate_path
    )

    # --------------------------------------------------------
    # 6. Real-ESRGAN
    # --------------------------------------------------------

    realesrgan_session, realesrgan_input, realesrgan_output = (
        load_realesrgan()
    )

    print()
    print("[8/8] Running final Real-ESRGAN x4...")

    final_image = run_realesrgan(
        gfpgan_result,
        realesrgan_session,
        realesrgan_input,
        realesrgan_output
    )

    # --------------------------------------------------------
    # Validate final image
    # --------------------------------------------------------

    if final_image is None:

        raise RuntimeError(
            "Real-ESRGAN produced no output."
        )

    if final_image.dtype != np.uint8:

        final_image = np.clip(
            final_image,
            0,
            255
        ).astype(
            np.uint8
        )

    original_h, original_w = (
        original.shape[:2]
    )

    final_h, final_w = (
        final_image.shape[:2]
    )

    expected_w = original_w * 4
    expected_h = original_h * 4

    if (
        final_w != expected_w
        or
        final_h != expected_h
    ):

        raise RuntimeError(
            "Real-ESRGAN output dimensions are incorrect.\n"
            f"Expected: {expected_w} x {expected_h}\n"
            f"Actual  : {final_w} x {final_h}"
        )

    # --------------------------------------------------------
    # Save final image
    # --------------------------------------------------------

    print()
    print(
        "Saving final ClarityBoost output..."
    )

    save_image(
        final_image,
        output_path
    )

    # --------------------------------------------------------
    # FINAL REPORT
    # --------------------------------------------------------

    print()
    print("=" * 70)
    print(
        "CLARITYBOOST PRODUCTION PIPELINE COMPLETE"
    )
    print("=" * 70)

    print()
    print("Input:")
    print(
        f"  {input_path}"
    )

    print()
    print("Deterministic GFPGAN:")
    print(
        f"  {GFPGAN_MODEL}"
    )

    print()
    print("Real-ESRGAN:")
    print(
        f"  {REALESRGAN_MODEL}"
    )

    print()
    print("Faces detected:")
    print(
        f"  {face_count}"
    )

    print()
    print("Faces restored:")
    print(
        f"  {restored_count}"
    )

    print()
    print("Original dimensions:")
    print(
        f"  {original_w} x {original_h}"
    )

    print()
    print("Final dimensions:")
    print(
        f"  {final_w} x {final_h}"
    )

    print()
    print("GFPGAN weight:")
    print(
        f"  {GFPGAN_WEIGHT}"
    )

    print()
    print("Intermediate:")
    print(
        f"  {intermediate_path}"
    )

    print()
    print("Final:")
    print(
        f"  {output_path}"
    )

    print()
    print("Pipeline:")
    print("  Input image")
    print("      ↓")
    print("  Face detection")
    print("      ↓")
    print("  Face alignment")
    print("      ↓")
    print("  Deterministic GFPGAN ONNX")
    print("      ↓")
    print("  Face reintegration")
    print("      ↓")
    print("  Real-ESRGAN x4 ONNX")
    print("      ↓")
    print("  Final ClarityBoost image")

    print()
    print(
        "STATUS: PRODUCTION MODEL PIPELINE READY"
    )

    print("=" * 70)


# ============================================================
# ENTRY POINT
# ============================================================

if __name__ == "__main__":
    main()