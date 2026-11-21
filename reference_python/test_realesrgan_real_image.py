import cv2
import numpy as np
import onnxruntime as ort


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = r"reintegration_test_deterministic.png"
MODEL_PATH = r"realesrgan_x4.onnx"

OUTPUT_IMAGE = r"realesrgan_deterministic_real_test.png"

EXPECTED_SCALE = 4


# ============================================================
# HELPERS
# ============================================================

def finite_check(name, array):
    if not np.isfinite(array).all():
        raise RuntimeError(f"{name} contains NaN or Inf.")


def run_model(session, input_name, image_rgb):
    tensor = image_rgb.astype(np.float32) / 255.0

    tensor = np.transpose(tensor, (2, 0, 1))
    tensor = np.expand_dims(tensor, axis=0).astype(np.float32)

    output = session.run(
        [session.get_outputs()[0].name],
        {input_name: tensor}
    )[0]

    return output


# ============================================================
# HEADER
# ============================================================

print("=" * 90)
print("CLARITYBOOST - REAL-ESRGAN x4 REAL-IMAGE VALIDATION")
print("=" * 90)


# ============================================================
# 1. CHECK INPUT / MODEL
# ============================================================

print()
print("[1] CHECKING INPUT FILES")
print("-" * 90)

input_img = cv2.imread(INPUT_IMAGE, cv2.IMREAD_COLOR)

if input_img is None:
    raise FileNotFoundError(
        f"Could not load input image:\n{INPUT_IMAGE}"
    )

print("[+] Input image found:")
print("   ", INPUT_IMAGE)
print("    Shape :", input_img.shape)
print("    Dtype :", input_img.dtype)

print()
print("[+] Real-ESRGAN model:")
print("   ", MODEL_PATH)


# ============================================================
# 2. LOAD ONNX
# ============================================================

print()
print("[2] LOADING REAL-ESRGAN ONNX")
print("-" * 90)

session = ort.InferenceSession(
    MODEL_PATH,
    providers=["CPUExecutionProvider"]
)

input_meta = session.get_inputs()[0]
output_meta = session.get_outputs()[0]

print("Provider:", session.get_providers())
print("Input :", input_meta.name, input_meta.shape, input_meta.type)
print("Output:", output_meta.name, output_meta.shape, output_meta.type)


# ============================================================
# 3. PREPARE REAL IMAGE
# ============================================================

print()
print("[3] PREPARING REAL IMAGE")
print("-" * 90)

# OpenCV BGR -> RGB
image_rgb = cv2.cvtColor(
    input_img,
    cv2.COLOR_BGR2RGB
)

# Real-ESRGAN ONNX expects float32 RGB in [0,1]
tensor = image_rgb.astype(np.float32) / 255.0
tensor = np.transpose(tensor, (2, 0, 1))
tensor = np.expand_dims(tensor, axis=0).astype(np.float32)

print("Input tensor:")
print("    Shape :", tensor.shape)
print("    Dtype :", tensor.dtype)
print("    Min   :", f"{float(tensor.min()):+.6f}")
print("    Max   :", f"{float(tensor.max()):+.6f}")
print("    Mean  :", f"{float(tensor.mean()):+.6f}")

finite_check("Input tensor", tensor)


# ============================================================
# 4. RUN PASS 1
# ============================================================

print()
print("[4] REAL-ESRGAN INFERENCE - PASS 1")
print("-" * 90)

output_1 = session.run(
    [output_meta.name],
    {input_meta.name: tensor}
)[0]

print("Output:")
print("    Shape :", output_1.shape)
print("    Dtype :", output_1.dtype)
print("    Min   :", f"{float(output_1.min()):+.6f}")
print("    Max   :", f"{float(output_1.max()):+.6f}")
print("    Mean  :", f"{float(output_1.mean()):+.6f}")

finite_check("Real-ESRGAN output", output_1)


# ============================================================
# 5. CHECK DIMENSIONS
# ============================================================

print()
print("[5] VALIDATING x4 OUTPUT DIMENSIONS")
print("-" * 90)

input_h, input_w = input_img.shape[:2]
expected_h = input_h * EXPECTED_SCALE
expected_w = input_w * EXPECTED_SCALE

actual_h = int(output_1.shape[2])
actual_w = int(output_1.shape[3])

print("Input dimensions   :", input_w, "x", input_h)
print("Expected x4        :", expected_w, "x", expected_h)
print("Actual output      :", actual_w, "x", actual_h)

if output_1.shape[1] != 3:
    raise RuntimeError(
        f"Expected 3 output channels, got {output_1.shape[1]}."
    )

if actual_h != expected_h or actual_w != expected_w:
    raise RuntimeError(
        "Real-ESRGAN output dimensions are not exactly 4x."
    )

print("[PASS] Output dimensions are exactly x4.")


# ============================================================
# 6. REPEATABILITY
# ============================================================

print()
print("[6] REAL-IMAGE REPEATABILITY")
print("-" * 90)

output_2 = session.run(
    [output_meta.name],
    {input_meta.name: tensor}
)[0]

max_diff = float(np.max(np.abs(output_1 - output_2)))
mean_diff = float(np.mean(np.abs(output_1 - output_2)))
rmse = float(np.sqrt(np.mean((output_1 - output_2) ** 2)))

print("Run 1 vs Run 2 Max Difference :",
      f"{max_diff:.9e}")
print("Run 1 vs Run 2 Mean Difference:",
      f"{mean_diff:.9e}")
print("Run 1 vs Run 2 RMSE           :",
      f"{rmse:.9e}")

if max_diff != 0.0:
    raise RuntimeError(
        "Real-ESRGAN ONNX is not exactly repeatable on the real image."
    )

print("[PASS] Real-ESRGAN is exactly repeatable.")


# ============================================================
# 7. CONVERT OUTPUT TO IMAGE
# ============================================================

print()
print("[7] CONVERTING OUTPUT TO IMAGE")
print("-" * 90)

result = output_1[0]
result = np.transpose(result, (1, 2, 0))

# Model output is expected in [0,1].
result = np.clip(result, 0.0, 1.0)

result = (
    result * 255.0
).round().astype(np.uint8)

# RGB -> BGR for OpenCV
result_bgr = cv2.cvtColor(
    result,
    cv2.COLOR_RGB2BGR
)

print("Final image:")
print("    Shape :", result_bgr.shape)
print("    Dtype :", result_bgr.dtype)
print("    Min   :", int(result_bgr.min()))
print("    Max   :", int(result_bgr.max()))
print("    Mean  :", f"{float(result_bgr.mean()):.6f}")


# ============================================================
# 8. SAVE
# ============================================================

print()
print("[8] SAVING REAL-IMAGE RESULT")
print("-" * 90)

if not cv2.imwrite(OUTPUT_IMAGE, result_bgr):
    raise RuntimeError(
        f"Could not save output image:\n{OUTPUT_IMAGE}"
    )

print("[+] Saved:")
print("   ", OUTPUT_IMAGE)


# ============================================================
# FINAL VERDICT
# ============================================================

print()
print("=" * 90)
print("REAL-ESRGAN REAL-IMAGE VALIDATION VERDICT")
print("=" * 90)

print("Finite output          : PASS")
print("x4 dimensions          : PASS")
print("Real-image repeatability: PASS")
print("Output saved           : PASS")

print()
print("Input :")
print("   ", INPUT_IMAGE)

print()
print("Output:")
print("   ", OUTPUT_IMAGE)

print()
print("NEXT CHECKPOINT:")
print("Compare the generated image visually, then")
print("run the combined deterministic GFPGAN -> Real-ESRGAN pipeline.")

print("=" * 90)
