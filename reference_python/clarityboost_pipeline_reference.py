import os
import cv2
import torch
import numpy as np

from gfpgan import GFPGANer

from basicsr.archs.rrdbnet_arch import RRDBNet
from realesrgan import RealESRGANer


# ============================================================
# CLARITYBOOST - COMPLETE IMAGE ENHANCEMENT PIPELINE
# ============================================================

INPUT_IMAGE = r"WhatsApp Image 2026-08-24 at 9.53.37 AM (1).jpeg"

GFPGAN_MODEL = r"GFPGANv1.4.pth"
REALESRGAN_MODEL = r"RealESRGAN_x4plus.pth"

OUTPUT_IMAGE = "clarityboost_output.png"

DEVICE = "cuda" if torch.cuda.is_available() else "cpu"

# ------------------------------------------------------------
# GFPGAN
# ------------------------------------------------------------

GFPGAN_UPSCALE = 1
GFPGAN_WEIGHT = 0.5

# ------------------------------------------------------------
# Real-ESRGAN
# ------------------------------------------------------------

REALESRGAN_SCALE = 4

# Smaller tiles help GPUs with limited VRAM.
REALESRGAN_TILE = 512
REALESRGAN_TILE_PAD = 20
REALESRGAN_PRE_PAD = 10

# RTX 2050 supports CUDA, but FP16 can sometimes cause
# unnecessary problems depending on the environment.
REALESRGAN_HALF = False


# ============================================================
# PRINT HEADER
# ============================================================

print("=" * 60)
print("CLARITYBOOST - COMPLETE IMAGE ENHANCEMENT")
print("=" * 60)

print()
print("Device:", DEVICE)
print("Input :", INPUT_IMAGE)
print()


# ============================================================
# 1. CHECK FILES
# ============================================================

print("[1/7] Checking required files...")

if not os.path.isfile(INPUT_IMAGE):
    raise FileNotFoundError(
        f"Input image not found:\n{INPUT_IMAGE}"
    )

if not os.path.isfile(GFPGAN_MODEL):
    raise FileNotFoundError(
        f"GFPGAN model not found:\n{GFPGAN_MODEL}"
    )

if not os.path.isfile(REALESRGAN_MODEL):
    raise FileNotFoundError(
        f"Real-ESRGAN model not found:\n{REALESRGAN_MODEL}"
    )

print("      All required files found.")
print()


# ============================================================
# 2. LOAD ORIGINAL IMAGE
# ============================================================

print("[2/7] Loading original image...")

original = cv2.imread(
    INPUT_IMAGE,
    cv2.IMREAD_COLOR
)

if original is None:
    raise RuntimeError(
        "OpenCV could not load the input image."
    )

original_h, original_w = original.shape[:2]

print(
    "      Original size:",
    f"{original_w} x {original_h}"
)

print()


# ============================================================
# 3. GFPGAN FACE RESTORATION
# ============================================================

print("[3/7] Running GFPGAN v1.4 face restoration...")
print("      Loading official PyTorch GFPGAN model...")
print()

gfpgan = GFPGANer(
    model_path=GFPGAN_MODEL,
    upscale=GFPGAN_UPSCALE,
    arch="clean",
    channel_multiplier=2,
    bg_upsampler=None,
    device=DEVICE
)

print("      GFPGAN loaded.")
print()
print("      Detecting and restoring faces...")
print("      Please wait...")
print()

cropped_faces, restored_faces, gfpgan_output = gfpgan.enhance(
    original,
    has_aligned=False,
    only_center_face=False,
    paste_back=True,
    weight=GFPGAN_WEIGHT
)

print()
print("      GFPGAN complete.")
print("      Faces detected:", len(cropped_faces))
print("      Faces restored:", len(restored_faces))

if gfpgan_output is None:
    raise RuntimeError(
        "GFPGAN did not produce a reintegrated image."
    )

print()


# ============================================================
# SAVE GFPGAN INTERMEDIATE RESULT
# ============================================================

GFPGAN_OUTPUT = "clarityboost_gfpgan.png"

if not cv2.imwrite(
    GFPGAN_OUTPUT,
    gfpgan_output
):
    raise RuntimeError(
        "Could not save GFPGAN intermediate result."
    )

print(
    "      GFPGAN intermediate saved:",
    GFPGAN_OUTPUT
)

print()


# ============================================================
# 4. BUILD REAL-ESRGAN
# ============================================================

print("[4/7] Building Real-ESRGAN x4...")

realesrgan_model = RRDBNet(
    num_in_ch=3,
    num_out_ch=3,
    num_feat=64,
    num_block=23,
    num_grow_ch=32,
    scale=4
)

print("      Architecture created.")

print()
print("      Loading Real-ESRGAN weights...")

upsampler = RealESRGANer(
    scale=REALESRGAN_SCALE,
    model_path=REALESRGAN_MODEL,
    model=realesrgan_model,
    tile=REALESRGAN_TILE,
    tile_pad=REALESRGAN_TILE_PAD,
    pre_pad=REALESRGAN_PRE_PAD,
    half=REALESRGAN_HALF,
    device=DEVICE
)

print("      Real-ESRGAN loaded successfully.")
print()


# ============================================================
# 5. REAL-ESRGAN ENHANCEMENT
# ============================================================

print("[5/7] Running Real-ESRGAN x4...")
print("      Please wait...")
print()

realesrgan_output, _ = upsampler.enhance(
    gfpgan_output,
    outscale=REALESRGAN_SCALE
)

if realesrgan_output is None:
    raise RuntimeError(
        "Real-ESRGAN did not produce an output image."
    )

print()
print("      Real-ESRGAN inference complete.")

output_h, output_w = realesrgan_output.shape[:2]

print(
    "      Output size:",
    f"{output_w} x {output_h}"
)

print()


# ============================================================
# 6. CONSERVATIVE FINAL POST-PROCESSING
# ============================================================

print("[6/7] Applying final image preparation...")

# Real-ESRGAN already performs the main enhancement.
# Do NOT apply aggressive sharpening or artificial
# face processing here because the validated
# Real-ESRGAN output is our quality reference.

final_image = realesrgan_output

# Make absolutely sure the output is valid uint8.
if final_image.dtype != np.uint8:

    final_image = np.clip(
        final_image,
        0,
        255
    ).astype(np.uint8)

print("      Final image prepared.")
print()


# ============================================================
# 7. SAVE FINAL OUTPUT
# ============================================================

print("[7/7] Saving final ClarityBoost image...")

success = cv2.imwrite(
    OUTPUT_IMAGE,
    final_image
)

if not success:
    raise RuntimeError(
        f"Could not save final image:\n{OUTPUT_IMAGE}"
    )

print()
print("=" * 60)
print("CLARITYBOOST PIPELINE COMPLETE")
print("=" * 60)

print()
print("Input:")
print(
    f"  {original_w} x {original_h}"
)

print()
print("Faces detected:")
print(
    f"  {len(cropped_faces)}"
)

print()
print("GFPGAN:")
print(
    "  Official PyTorch GFPGAN v1.4"
)

print()
print("Real-ESRGAN:")
print(
    "  Real-ESRGAN x4"
)

print()
print("Final output:")
print(
    f"  {output_w} x {output_h}"
)

print()
print("Saved:")
print(
    f"  {OUTPUT_IMAGE}"
)

print()
print("============================================================")
print("CLARITYBOOST END-TO-END ENHANCEMENT FINISHED")
print("============================================================")