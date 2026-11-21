import os
import cv2
import torch

from basicsr.archs.rrdbnet_arch import RRDBNet
from realesrgan import RealESRGANer


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = "reintegration_test.png"
MODEL_PATH = "RealESRGAN_x4plus.pth"
OUTPUT_IMAGE = "realesrgan_test.png"

SCALE = 4

# RTX 2050 has limited VRAM, so use tiling.
TILE = 256
TILE_PAD = 32

DEVICE = "cuda" if torch.cuda.is_available() else "cpu"


# ============================================================
# START
# ============================================================

print("=" * 60)
print("CLARITYBOOST - REAL-ESRGAN TEST")
print("=" * 60)

print()
print("Device:", DEVICE)


# ============================================================
# 1. CHECK FILES
# ============================================================

if not os.path.exists(INPUT_IMAGE):
    raise FileNotFoundError(
        f"Input image not found:\n{INPUT_IMAGE}"
    )

if not os.path.exists(MODEL_PATH):
    raise FileNotFoundError(
        f"Real-ESRGAN model not found:\n{MODEL_PATH}"
    )


# ============================================================
# 2. LOAD IMAGE
# ============================================================

img = cv2.imread(
    INPUT_IMAGE,
    cv2.IMREAD_COLOR
)

if img is None:
    raise RuntimeError(
        f"Could not read:\n{INPUT_IMAGE}"
    )

print()
print("Input image:", img.shape)


# ============================================================
# 3. BUILD MATCHING RRDBNET ARCHITECTURE
# ============================================================

print()
print("Building Real-ESRGAN x4 architecture...")

model = RRDBNet(
    num_in_ch=3,
    num_out_ch=3,
    num_feat=64,
    num_block=23,
    num_grow_ch=32,
    scale=4
)

print("Architecture created.")


# ============================================================
# 4. CREATE REAL-ESRGAN ENGINE
# ============================================================

print()
print("Loading Real-ESRGAN weights...")

upsampler = RealESRGANer(
    scale=SCALE,
    model_path=MODEL_PATH,
    model=model,
    tile=TILE,
    tile_pad=TILE_PAD,
    pre_pad=10,
    half=False,
    device=DEVICE
)

print("Real-ESRGAN loaded successfully.")


# ============================================================
# 5. RUN UPSCALING
# ============================================================

print()
print("Running Real-ESRGAN...")
print("This may take some time...")

output, _ = upsampler.enhance(
    img,
    outscale=4
)


# ============================================================
# 6. VALIDATE
# ============================================================

if output is None:
    raise RuntimeError(
        "Real-ESRGAN returned no output."
    )

print()
print("Real-ESRGAN inference SUCCESS.")
print("Output image:", output.shape)


# ============================================================
# 7. SAVE
# ============================================================

success = cv2.imwrite(
    OUTPUT_IMAGE,
    output
)

if not success:
    raise RuntimeError(
        f"Could not save:\n{OUTPUT_IMAGE}"
    )


# ============================================================
# 8. COMPLETE
# ============================================================

print()
print("=" * 60)
print("REAL-ESRGAN TEST COMPLETE")
print("=" * 60)

print()
print("Input :", INPUT_IMAGE)
print("Output:", OUTPUT_IMAGE)

print()
print("Expected scaling:")
print(
    f"{img.shape[1]} x {img.shape[0]}"
    "  ->  "
    f"{output.shape[1]} x {output.shape[0]}"
)

print()
print("Open the output with:")
print("start", OUTPUT_IMAGE)

print("=" * 60)