import cv2
import numpy as np
import onnxruntime as ort


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = "aligned_face.png"
OUTPUT_IMAGE = "restored_face_v2.png"

MODEL_PATH = "gfpgan_v1.4.onnx"


# ============================================================
# 1. LOAD IMAGE
# ============================================================

print("=" * 60)
print("GFPGAN RESTORATION - CORRECT PREPROCESSING TEST")
print("=" * 60)

img = cv2.imread(INPUT_IMAGE, cv2.IMREAD_COLOR)

if img is None:
    raise FileNotFoundError(INPUT_IMAGE)

print()
print("Input image:", img.shape)


# ============================================================
# 2. RESIZE TO 512x512
# ============================================================

img = cv2.resize(
    img,
    (512, 512),
    interpolation=cv2.INTER_LANCZOS4
)


# ============================================================
# 3. PREPARE LIKE OFFICIAL GFPGAN
# ============================================================

# OpenCV image:
# BGR uint8 [0,255]
#
# Convert:
# BGR -> RGB
# uint8 -> float32
# [0,255] -> [0,1]
# [0,1] -> [-1,1]

rgb = cv2.cvtColor(
    img,
    cv2.COLOR_BGR2RGB
)

tensor = rgb.astype(np.float32) / 255.0

tensor = (tensor - 0.5) / 0.5

tensor = tensor.transpose(2, 0, 1)

tensor = np.expand_dims(
    tensor,
    axis=0
).astype(np.float32)


print()
print("Prepared tensor:")
print("Shape :", tensor.shape)
print("Dtype :", tensor.dtype)
print("Range :", float(tensor.min()), "to", float(tensor.max()))


# ============================================================
# 4. LOAD ONNX MODEL
# ============================================================

print()
print("Loading GFPGAN ONNX...")

session = ort.InferenceSession(
    MODEL_PATH,
    providers=["CPUExecutionProvider"]
)

input_name = session.get_inputs()[0].name

print("GFPGAN loaded.")
print("Input:", input_name)


# ============================================================
# 5. RUN INFERENCE
# ============================================================

print()
print("Running GFPGAN...")
print("Please wait...")

outputs = session.run(
    None,
    {
        input_name: tensor
    }
)

output = outputs[0]

print()
print("Inference SUCCESS")
print("Output shape :", output.shape)
print("Output dtype :", output.dtype)
print(
    "Output range :",
    float(output.min()),
    "to",
    float(output.max())
)


# ============================================================
# 6. CONVERT GFPGAN OUTPUT BACK TO IMAGE
# ============================================================

output = output[0]

# CHW -> HWC
output = output.transpose(1, 2, 0)

# GFPGAN output is expected in [-1,1].
# Convert [-1,1] -> [0,1]

output = (output + 1.0) / 2.0

# Protect against numerical overflow.
output = np.clip(
    output,
    0.0,
    1.0
)

# [0,1] -> [0,255]
output = (
    output * 255.0
).round().astype(np.uint8)

# RGB -> BGR for OpenCV
output = cv2.cvtColor(
    output,
    cv2.COLOR_RGB2BGR
)


# ============================================================
# 7. SAVE
# ============================================================

success = cv2.imwrite(
    OUTPUT_IMAGE,
    output
)

if not success:
    raise RuntimeError(
        "Could not save output image."
    )


# ============================================================
# 8. COMPLETE
# ============================================================

print()
print("=" * 60)
print("GFPGAN RESTORATION TEST COMPLETE")
print("=" * 60)

print()
print("Input :", INPUT_IMAGE)
print("Output:", OUTPUT_IMAGE)
print("Size  :", output.shape)

print()
print("IMPORTANT:")
print("Compare restored_face_v2.png against aligned_face.png.")
print("=" * 60)