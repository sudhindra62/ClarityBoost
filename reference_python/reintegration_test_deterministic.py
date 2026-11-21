import cv2
import numpy as np
import onnxruntime as ort

from facexlib.utils.face_restoration_helper import FaceRestoreHelper


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = r"WhatsApp Image 2026-08-24 at 9.53.37 AM (1).jpeg"

GFPGAN_MODEL = r"gfpgan_v1.4_deterministic.onnx"

OUTPUT_IMAGE = r"reintegration_test_deterministic.png"

DEVICE = "cuda"

GFPGAN_WEIGHT = 0.5


# ============================================================
# 1. LOAD ORIGINAL IMAGE
# ============================================================

print("=" * 70)
print("CLARITYBOOST - DETERMINISTIC GFPGAN FACE REINTEGRATION TEST")
print("=" * 70)

print()
print("[1] Loading original image...")

img = cv2.imread(INPUT_IMAGE)

if img is None:
    raise FileNotFoundError(
        f"Could not load image:\n{INPUT_IMAGE}"
    )

print("Original image:", img.shape)


# ============================================================
# 2. CREATE FACE RESTORE HELPER
# ============================================================

print()
print("[2] Creating FaceRestoreHelper...")

face_helper = FaceRestoreHelper(
    upscale_factor=1,
    face_size=512,
    crop_ratio=(1, 1),
    det_model="retinaface_resnet50",
    save_ext="png",
    use_parse=True,
    device=DEVICE
)

print("FaceRestoreHelper created.")


# ============================================================
# 3. FACE DETECTION
# ============================================================

print()
print("[3] Running face detection...")

face_helper.clean_all()

face_helper.read_image(img)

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


# ============================================================
# 4. FACE ALIGNMENT / CROPPING
# ============================================================

print()
print("[4] Running face alignment...")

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
# 5. LOAD DETERMINISTIC GFPGAN ONNX
# ============================================================

print()
print("[5] Loading deterministic GFPGAN ONNX...")

session = ort.InferenceSession(
    GFPGAN_MODEL,
    providers=["CPUExecutionProvider"]
)

input_meta = session.get_inputs()[0]
output_meta = session.get_outputs()[0]

print("GFPGAN ONNX loaded.")

print(
    "Provider:",
    session.get_providers()
)

print(
    "Input :",
    input_meta.name,
    input_meta.shape,
    input_meta.type
)

print(
    "Output:",
    output_meta.name,
    output_meta.shape,
    output_meta.type
)


# ============================================================
# 6. RESTORE ALIGNED FACE WITH ONNX
# ============================================================

print()
print("[6] Running deterministic GFPGAN restoration...")

restored_faces = []

for index, cropped_face in enumerate(
    face_helper.cropped_faces
):

    print(
        f"    Restoring face {index + 1}/"
        f"{len(face_helper.cropped_faces)}..."
    )

    # --------------------------------------------------------
    # OpenCV face:
    # BGR uint8 [0,255]
    #
    # GFPGAN:
    # BGR -> RGB
    # [0,255] -> [0,1]
    # [0,1] -> [-1,1]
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
    # [-1,1] -> [0,1]
    # -> uint8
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

    restored_faces.append(result)

    print(
        "    Output:",
        result.shape
    )


# ============================================================
# 7. ADD RESTORED FACES TO HELPER
# ============================================================

print()
print("[7] Preparing restored faces for reintegration...")

for restored_face in restored_faces:
    face_helper.add_restored_face(
        restored_face
    )

print(
    "Restored faces:",
    len(face_helper.restored_faces)
)


# ============================================================
# 8. FACE REINTEGRATION
# ============================================================

print()
print("[8] Running face reintegration...")

face_helper.get_inverse_affine()

# IMPORTANT:
# The installed facexlib version exposes:
#
# paste_faces_to_input_image(
#     save_path=None,
#     upsample_img=None
# )
#
# Therefore unsupported arguments such as draw_box
# and face_upsample must NOT be passed.

restored_image = face_helper.paste_faces_to_input_image(
    upsample_img=None
)


# ============================================================
# 9. VALIDATE REINTEGRATED IMAGE
# ============================================================

if restored_image is None:
    raise RuntimeError(
        "Face reintegration failed."
    )

print()
print("Face reintegration complete.")

print(
    "Restored image:",
    restored_image.shape
)

print(
    "Output dtype:",
    restored_image.dtype
)


if restored_image.shape != img.shape:
    raise RuntimeError(
        "Reintegrated image dimensions do not match "
        "the original image."
    )


# ============================================================
# 10. SAVE
# ============================================================

print()
print("[9] Saving deterministic reintegration result...")

success = cv2.imwrite(
    OUTPUT_IMAGE,
    restored_image
)

if not success:
    raise RuntimeError(
        f"Could not save output:\n{OUTPUT_IMAGE}"
    )


# ============================================================
# 11. COMPLETE
# ============================================================

print()
print("=" * 70)
print("DETERMINISTIC GFPGAN FACE REINTEGRATION COMPLETE")
print("=" * 70)

print()
print("Input :")
print("   ", INPUT_IMAGE)

print()
print("GFPGAN:")
print("   ", GFPGAN_MODEL)

print()
print("Output:")
print("   ", OUTPUT_IMAGE)

print()
print("Original size:")
print("   ", img.shape)

print()
print("Restored size:")
print("   ", restored_image.shape)

print()
print("GFPGAN weight:")
print("   ", GFPGAN_WEIGHT)

print()
print("The deterministic ONNX GFPGAN output")
print("has been reintegrated into the original image.")

print()
print("NEXT:")
print("Compare this result with reintegration_test.png")
print("before proceeding to Real-ESRGAN.")

print("=" * 70)