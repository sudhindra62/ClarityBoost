import cv2
import torch
import numpy as np

from facexlib.utils.face_restoration_helper import FaceRestoreHelper
from gfpgan import GFPGANer


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = r"WhatsApp Image 2026-08-24 at 9.53.37 AM (1).jpeg"

GFPGAN_MODEL = r"GFPGANv1.4.pth"

OUTPUT_IMAGE = "reintegration_test.png"

DEVICE = "cuda"

GFPGAN_WEIGHT = 0.5


# ============================================================
# 1. LOAD ORIGINAL IMAGE
# ============================================================

print("=" * 60)
print("CLARITYBOOST - FACE REINTEGRATION TEST")
print("=" * 60)

print()
print("Loading original image...")

img = cv2.imread(INPUT_IMAGE)

if img is None:
    raise FileNotFoundError(
        f"Could not load image:\n{INPUT_IMAGE}"
    )

print("Original image:", img.shape)


# ============================================================
# 2. CREATE GFPGAN RESTORER
# ============================================================

print()
print("Loading official GFPGAN v1.4...")

restorer = GFPGANer(
    model_path=GFPGAN_MODEL,
    upscale=1,
    arch="clean",
    channel_multiplier=2,
    bg_upsampler=None,
    device=DEVICE
)

print("GFPGAN loaded successfully.")


# ============================================================
# 3. RUN COMPLETE FACE RESTORATION + REINTEGRATION
# ============================================================

print()
print("Running face detection...")
print("Running face alignment...")
print("Running GFPGAN restoration...")
print("Running face reintegration...")
print()

with torch.no_grad():

    cropped_faces, restored_faces, restored_image = (
        restorer.enhance(
            img,
            has_aligned=False,
            only_center_face=True,
            paste_back=True,
            weight=GFPGAN_WEIGHT
        )
    )


# ============================================================
# 4. VALIDATE RESULT
# ============================================================

if restored_image is None:

    raise RuntimeError(
        "Face reintegration failed."
    )


print("Face restoration complete.")
print("Restored faces:", len(restored_faces))

print(
    "Restored image:",
    restored_image.shape
)


# ============================================================
# 5. SAVE FULL IMAGE
# ============================================================

success = cv2.imwrite(
    OUTPUT_IMAGE,
    restored_image
)

if not success:

    raise RuntimeError(
        f"Could not save output:\n{OUTPUT_IMAGE}"
    )


# ============================================================
# 6. COMPLETE
# ============================================================

print()
print("=" * 60)
print("FACE REINTEGRATION COMPLETE")
print("=" * 60)

print()
print("Input :", INPUT_IMAGE)
print("Output:", OUTPUT_IMAGE)

print()
print("The enhanced face has been reintegrated")
print("into the original full image.")

print()
print("Next stage:")
print("Overall image enhancement -> Real-ESRGAN")
print("=" * 60)