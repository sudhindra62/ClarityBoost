import os
import sys
import cv2
import torch

from gfpgan import GFPGANer
from basicsr.archs.rrdbnet_arch import RRDBNet
from realesrgan import RealESRGANer


# ============================================================
# CLARITYBOOST - GENERALIZED IMAGE ENHANCEMENT
# GFPGAN v1.4 + Real-ESRGAN x4
# ============================================================

GFPGAN_MODEL = "GFPGANv1.4.pth"
REALESRGAN_MODEL = "RealESRGAN_x4plus.pth"

DEFAULT_OUTPUT = "clarityboost_general_output.png"


def check_files():
    print("[1/7] Checking required files...")

    if not os.path.isfile(GFPGAN_MODEL):
        raise FileNotFoundError(
            f"Missing GFPGAN model: {GFPGAN_MODEL}"
        )

    if not os.path.isfile(REALESRGAN_MODEL):
        raise FileNotFoundError(
            f"Missing Real-ESRGAN model: {REALESRGAN_MODEL}"
        )

    print("      Required models found.")


def load_image(input_path):
    print("[2/7] Loading input image...")

    image = cv2.imread(input_path, cv2.IMREAD_COLOR)

    if image is None:
        raise ValueError(
            f"Could not read image: {input_path}"
        )

    h, w = image.shape[:2]

    print(f"      Input size: {w} x {h}")

    return image


def restore_faces(image, device):
    print("[3/7] Running GFPGAN v1.4 face restoration...")
    print("      Loading official PyTorch GFPGAN...")

    gfpgan = GFPGANer(
        model_path=GFPGAN_MODEL,
        upscale=1,
        arch="clean",
        channel_multiplier=2,
        bg_upsampler=None,
        device=device
    )

    print("      GFPGAN loaded.")
    print()
    print("      Detecting and restoring faces...")
    print("      Please wait...")
    print()

    try:
        cropped_faces, restored_faces, restored_image = gfpgan.enhance(
            image,
            has_aligned=False,
            only_center_face=False,
            paste_back=True,
            weight=0.5
        )

        face_count = len(cropped_faces)
        restored_count = len(restored_faces)

        print("      GFPGAN complete.")
        print(f"      Faces detected : {face_count}")
        print(f"      Faces restored : {restored_count}")

        if restored_image is None:
            restored_image = image.copy()

        return restored_image, face_count

    except Exception as e:
        print()
        print("      GFPGAN did not produce a usable result.")
        print(f"      Reason: {e}")
        print()
        print("      Continuing with original image.")
        return image.copy(), 0


def save_intermediate(image):
    output = "clarityboost_general_gfpgan.png"

    cv2.imwrite(output, image)

    print(f"      GFPGAN intermediate saved: {output}")

    return output


def build_realesrgan(device):
    print("[4/7] Building Real-ESRGAN x4...")

    model = RRDBNet(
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
        scale=4,
        model_path=REALESRGAN_MODEL,
        model=model,
        tile=256,
        tile_pad=10,
        pre_pad=10,
        half=True,
        device=device
    )

    print("      Real-ESRGAN loaded successfully.")

    return upsampler


def run_realesrgan(image, upsampler):
    print("[5/7] Running Real-ESRGAN x4...")
    print("      Please wait...")
    print()

    output, _ = upsampler.enhance(
        image,
        outscale=4
    )

    print()
    print("      Real-ESRGAN inference complete.")

    h, w = output.shape[:2]

    print(f"      Output size: {w} x {h}")

    return output


def final_prepare(image):
    print("[6/7] Applying final image preparation...")

    # Ensure valid 8-bit BGR image.
    if image.dtype != "uint8":
        image = image.clip(0, 255).astype("uint8")

    print("      Final image prepared.")

    return image


def save_output(image, output_path):
    print("[7/7] Saving final ClarityBoost image...")

    success = cv2.imwrite(output_path, image)

    if not success:
        raise RuntimeError(
            f"Could not save output: {output_path}"
        )

    print()
    print("============================================================")
    print("CLARITYBOOST GENERALIZED ENHANCEMENT COMPLETE")
    print("============================================================")
    print()
    print(f"Saved: {output_path}")
    print()
    print("============================================================")


def main():

    if len(sys.argv) < 2:
        print()
        print("Usage:")
        print()
        print("python clarityboost_general.py input_image")
        print()
        print("Example:")
        print(
            "python clarityboost_general.py "
            "\"photo.jpg\""
        )
        print()
        print("Optional output:")
        print()
        print(
            "python clarityboost_general.py "
            "\"photo.jpg\" \"enhanced.png\""
        )
        print()
        return

    input_path = sys.argv[1]

    if len(sys.argv) >= 3:
        output_path = sys.argv[2]
    else:
        output_path = DEFAULT_OUTPUT

    print()
    print("============================================================")
    print("CLARITYBOOST - GENERALIZED IMAGE ENHANCEMENT")
    print("============================================================")
    print()

    if not os.path.isfile(input_path):
        print(f"ERROR: Input image not found:")
        print(input_path)
        return

    device = "cuda" if torch.cuda.is_available() else "cpu"

    print(f"Device: {device}")

    if device == "cuda":
        print(f"GPU: {torch.cuda.get_device_name(0)}")

    print()
    print(f"Input : {input_path}")
    print(f"Output: {output_path}")
    print()

    # --------------------------------------------------------
    # 1. Files
    # --------------------------------------------------------

    check_files()

    # --------------------------------------------------------
    # 2. Input
    # --------------------------------------------------------

    original = load_image(input_path)

    # --------------------------------------------------------
    # 3. GFPGAN
    # --------------------------------------------------------

    gfpgan_result, face_count = restore_faces(
        original,
        device
    )

    save_intermediate(gfpgan_result)

    # --------------------------------------------------------
    # 4. Real-ESRGAN
    # --------------------------------------------------------

    upsampler = build_realesrgan(device)

    # --------------------------------------------------------
    # 5. Real-ESRGAN inference
    # --------------------------------------------------------

    enhanced = run_realesrgan(
        gfpgan_result,
        upsampler
    )

    # --------------------------------------------------------
    # 6. Final preparation
    # --------------------------------------------------------

    final_image = final_prepare(enhanced)

    # --------------------------------------------------------
    # 7. Save
    # --------------------------------------------------------

    save_output(
        final_image,
        output_path
    )

    print()
    print("Input dimensions:")
    print(
        f"  {original.shape[1]} x {original.shape[0]}"
    )

    print()
    print("Final dimensions:")
    print(
        f"  {final_image.shape[1]} x {final_image.shape[0]}"
    )

    print()
    print(f"Faces detected: {face_count}")

    print()
    print("Pipeline:")
    print("  Input")
    print("    ↓")
    print("  GFPGAN v1.4")
    print("    ↓")
    print("  Face-restored image")
    print("    ↓")
    print("  Real-ESRGAN x4")
    print("    ↓")
    print("  Final enhanced image")
    print()


if __name__ == "__main__":
    main()