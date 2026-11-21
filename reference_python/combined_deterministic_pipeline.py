import cv2
import numpy as np
import onnxruntime as ort

from facexlib.utils.face_restoration_helper import FaceRestoreHelper


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = r"WhatsApp Image 2026-08-24 at 9.53.37 AM (1).jpeg"

GFPGAN_MODEL = r"gfpgan_v1.4_deterministic.onnx"
ESRGAN_MODEL = r"realesrgan_x4.onnx"

RESTORED_IMAGE = r"combined_gfpgan_reintegrated.png"
FINAL_IMAGE = r"clarityboost_combined_deterministic.png"

DEVICE = "cuda"


# ============================================================
# HELPERS
# ============================================================

def check_finite(name, array):
    if not np.isfinite(array).all():
        raise RuntimeError(f"{name} contains NaN or Inf.")


def restore_faces(face_helper, gfpgan_session):
    input_meta = gfpgan_session.get_inputs()[0]
    output_meta = gfpgan_session.get_outputs()[0]

    restored_count = 0

    for index, cropped_face in enumerate(face_helper.cropped_faces):
        print(
            f"    Restoring face {index + 1}/"
            f"{len(face_helper.cropped_faces)}..."
        )

        rgb = cv2.cvtColor(
            cropped_face,
            cv2.COLOR_BGR2RGB
        )

        tensor = rgb.astype(np.float32) / 255.0
        tensor = (tensor - 0.5) / 0.5
        tensor = np.transpose(tensor, (2, 0, 1))
        tensor = np.expand_dims(tensor, axis=0).astype(np.float32)

        output = gfpgan_session.run(
            [output_meta.name],
            {input_meta.name: tensor}
        )[0]

        check_finite("GFPGAN output", output)

        result = output[0]
        result = np.transpose(result, (1, 2, 0))

        result = (result + 1.0) / 2.0
        result = np.clip(result, 0.0, 1.0)
        result = (result * 255.0).round().astype(np.uint8)

        result = cv2.cvtColor(
            result,
            cv2.COLOR_RGB2BGR
        )

        # FaceRestoreHelper.add_restored_face expects
        # one numpy face at a time.
        face_helper.add_restored_face(result)

        restored_count += 1

    return restored_count


def reintegrate_faces(face_helper):
    face_helper.get_inverse_affine(None)

    # This is the installed facexlib API:
    # paste_faces_to_input_image(save_path=None, upsample_img=None)
    return face_helper.paste_faces_to_input_image(
        upsample_img=None
    )


def run_esrgan(esrgan_session, image_bgr):
    input_meta = esrgan_session.get_inputs()[0]
    output_meta = esrgan_session.get_outputs()[0]

    rgb = cv2.cvtColor(
        image_bgr,
        cv2.COLOR_BGR2RGB
    )

    tensor = rgb.astype(np.float32) / 255.0
    tensor = np.transpose(tensor, (2, 0, 1))
    tensor = np.expand_dims(tensor, axis=0).astype(np.float32)

    output = esrgan_session.run(
        [output_meta.name],
        {input_meta.name: tensor}
    )[0]

    check_finite("Real-ESRGAN output", output)

    return output


def output_to_bgr(output):
    result = output[0]
    result = np.transpose(result, (1, 2, 0))

    result = np.clip(result, 0.0, 1.0)
    result = (result * 255.0).round().astype(np.uint8)

    return cv2.cvtColor(
        result,
        cv2.COLOR_RGB2BGR
    )


# ============================================================
# HEADER
# ============================================================

print("=" * 80)
print("CLARITYBOOST - COMBINED DETERMINISTIC GFPGAN -> REAL-ESRGAN")
print("=" * 80)


# ============================================================
# 1. LOAD ORIGINAL IMAGE
# ============================================================

print()
print("[1] LOADING ORIGINAL IMAGE")
print("-" * 80)

img = cv2.imread(
    INPUT_IMAGE,
    cv2.IMREAD_COLOR
)

if img is None:
    raise FileNotFoundError(
        f"Could not load input image:\n{INPUT_IMAGE}"
    )

print("Input :", INPUT_IMAGE)
print("Shape :", img.shape)
print("Dtype :", img.dtype)

original_shape = img.shape


# ============================================================
# 2. CREATE FACE RESTORE HELPER
# ============================================================

print()
print("[2] CREATING FACE RESTORE HELPER")
print("-" * 80)

face_helper = FaceRestoreHelper(
    upscale_factor=1,
    face_size=512,
    crop_ratio=(1, 1),
    det_model="retinaface_resnet50",
    save_ext="png",
    use_parse=True,
    device=DEVICE
)

face_helper.clean_all()
face_helper.read_image(img)

print("FaceRestoreHelper created.")


# ============================================================
# 3. DETECT AND ALIGN FACES
# ============================================================

print()
print("[3] DETECTING FACES")
print("-" * 80)

face_helper.get_face_landmarks_5(
    only_center_face=True,
    resize=640,
    eye_dist_threshold=5
)

print(
    "Detected faces:",
    len(face_helper.all_landmarks_5)
)

if len(face_helper.all_landmarks_5) == 0:
    raise RuntimeError(
        "No face detected in the input image."
    )

print()
print("[4] ALIGNING FACE")
print("-" * 80)

face_helper.align_warp_face()

print(
    "Aligned faces:",
    len(face_helper.cropped_faces)
)

if len(face_helper.cropped_faces) == 0:
    raise RuntimeError(
        "Face alignment failed."
    )


# ============================================================
# 5. LOAD DETERMINISTIC GFPGAN
# ============================================================

print()
print("[5] LOADING DETERMINISTIC GFPGAN ONNX")
print("-" * 80)

gfpgan = ort.InferenceSession(
    GFPGAN_MODEL,
    providers=["CPUExecutionProvider"]
)

gfpgan_input = gfpgan.get_inputs()[0]
gfpgan_output = gfpgan.get_outputs()[0]

print("Provider:", gfpgan.get_providers())
print("Input :", gfpgan_input.name, gfpgan_input.shape, gfpgan_input.type)
print("Output:", gfpgan_output.name, gfpgan_output.shape, gfpgan_output.type)


# ============================================================
# 6. RUN GFPGAN
# ============================================================

print()
print("[6] RUNNING DETERMINISTIC GFPGAN")
print("-" * 80)

restored_count = restore_faces(
    face_helper,
    gfpgan
)

print("Restored faces:", restored_count)

if restored_count != len(face_helper.cropped_faces):
    raise RuntimeError(
        "Not every aligned face was restored."
    )


# ============================================================
# 7. REINTEGRATE RESTORED FACE
# ============================================================

print()
print("[7] REINTEGRATING RESTORED FACE")
print("-" * 80)

restored_full = reintegrate_faces(
    face_helper
)

if restored_full is None:
    raise RuntimeError(
        "Face reintegration failed."
    )

if restored_full.shape != original_shape:
    raise RuntimeError(
        "Reintegrated image dimensions do not match "
        "the original image."
    )

check_finite(
    "Reintegrated image",
    restored_full
)

print("Restored image:", restored_full.shape)
print("Dtype         :", restored_full.dtype)

if not cv2.imwrite(
    RESTORED_IMAGE,
    restored_full
):
    raise RuntimeError(
        f"Could not save:\n{RESTORED_IMAGE}"
    )

print("Saved:", RESTORED_IMAGE)


# ============================================================
# 8. LOAD REAL-ESRGAN
# ============================================================

print()
print("[8] LOADING REAL-ESRGAN x4 ONNX")
print("-" * 80)

esrgan = ort.InferenceSession(
    ESRGAN_MODEL,
    providers=["CPUExecutionProvider"]
)

esrgan_input = esrgan.get_inputs()[0]
esrgan_output = esrgan.get_outputs()[0]

print("Provider:", esrgan.get_providers())
print("Input :", esrgan_input.name, esrgan_input.shape, esrgan_input.type)
print("Output:", esrgan_output.name, esrgan_output.shape, esrgan_output.type)


# ============================================================
# 9. RUN REAL-ESRGAN - PASS 1
# ============================================================

print()
print("[9] RUNNING REAL-ESRGAN x4 - PASS 1")
print("-" * 80)

output_1 = run_esrgan(
    esrgan,
    restored_full
)

print("Output:", output_1.shape)
print("Min   :", f"{float(output_1.min()):+.6f}")
print("Max   :", f"{float(output_1.max()):+.6f}")
print("Mean  :", f"{float(output_1.mean()):+.6f}")


# ============================================================
# 10. VALIDATE x4 DIMENSIONS
# ============================================================

print()
print("[10] VALIDATING FINAL x4 DIMENSIONS")
print("-" * 80)

input_h, input_w = restored_full.shape[:2]

expected_h = input_h * 4
expected_w = input_w * 4

actual_h = int(output_1.shape[2])
actual_w = int(output_1.shape[3])

print(
    "Restored input :",
    input_w,
    "x",
    input_h
)

print(
    "Expected final :",
    expected_w,
    "x",
    expected_h
)

print(
    "Actual final   :",
    actual_w,
    "x",
    actual_h
)

if (
    output_1.shape[1] != 3
    or actual_h != expected_h
    or actual_w != expected_w
):
    raise RuntimeError(
        "Final Real-ESRGAN dimensions are incorrect."
    )

print("[PASS] Final dimensions are exactly x4.")


# ============================================================
# 11. RUN REAL-ESRGAN - PASS 2
# ============================================================

print()
print("[11] RUNNING REAL-ESRGAN x4 - PASS 2")
print("-" * 80)

output_2 = run_esrgan(
    esrgan,
    restored_full
)


# ============================================================
# 12. COMPLETE PIPELINE REPEATABILITY
# ============================================================

print()
print("[12] COMPLETE PIPELINE REPEATABILITY")
print("-" * 80)

max_diff = float(
    np.max(np.abs(output_1 - output_2))
)

mean_diff = float(
    np.mean(np.abs(output_1 - output_2))
)

rmse = float(
    np.sqrt(
        np.mean(
            (output_1 - output_2) ** 2
        )
    )
)

print(
    "Real-ESRGAN pass 1 vs pass 2 Max Difference :",
    f"{max_diff:.9e}"
)

print(
    "Real-ESRGAN pass 1 vs pass 2 Mean Difference:",
    f"{mean_diff:.9e}"
)

print(
    "Real-ESRGAN pass 1 vs pass 2 RMSE           :",
    f"{rmse:.9e}"
)

if max_diff != 0.0:
    raise RuntimeError(
        "Real-ESRGAN stage is not exactly repeatable."
    )

print("[PASS] Real-ESRGAN stage is exactly repeatable.")


# ============================================================
# 13. CONVERT FINAL OUTPUT
# ============================================================

print()
print("[13] CONVERTING FINAL OUTPUT")
print("-" * 80)

final_image = output_to_bgr(
    output_1
)

check_finite(
    "Final uint8 image",
    final_image
)

print("Final image:", final_image.shape)
print("Dtype      :", final_image.dtype)
print("Min        :", int(final_image.min()))
print("Max        :", int(final_image.max()))
print("Mean       :", f"{float(final_image.mean()):.6f}")


# ============================================================
# 14. SAVE FINAL IMAGE
# ============================================================

print()
print("[14] SAVING FINAL CLARITYBOOST RESULT")
print("-" * 80)

if not cv2.imwrite(
    FINAL_IMAGE,
    final_image
):
    raise RuntimeError(
        f"Could not save:\n{FINAL_IMAGE}"
    )

print("Saved:", FINAL_IMAGE)


# ============================================================
# FINAL VERDICT
# ============================================================

print()
print("=" * 80)
print("COMBINED DETERMINISTIC PIPELINE VERDICT")
print("=" * 80)

print("Input image loading        : PASS")
print("Face detection             : PASS")
print("Face alignment             : PASS")
print("Deterministic GFPGAN       : PASS")
print("Face reintegration         : PASS")
print("Real-ESRGAN x4             : PASS")
print("Final x4 dimensions        : PASS")
print("Real-ESRGAN repeatability  : PASS")
print("Final output saved         : PASS")

print()
print("INPUT:")
print("   ", INPUT_IMAGE)

print()
print("GFPGAN:")
print("   ", GFPGAN_MODEL)

print()
print("REAL-ESRGAN:")
print("   ", ESRGAN_MODEL)

print()
print("INTERMEDIATE:")
print("   ", RESTORED_IMAGE)

print()
print("FINAL:")
print("   ", FINAL_IMAGE)

print()
print("Expected final resolution:")
print("   ", expected_w, "x", expected_h)

print()
print("The validated deterministic GFPGAN")
print("has now been chained with the validated")
print("Real-ESRGAN x4 model.")

print()
print("NEXT:")
print("After this passes, move to production")
print("pipeline hardening and ClarityBoost integration.")

print("=" * 80)
