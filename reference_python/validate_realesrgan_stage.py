import os
import sys
import hashlib
import numpy as np
import torch
import onnx
import onnxruntime as ort

# BasicSR / torchvision compatibility
try:
    import torchvision.transforms.functional_tensor
except ImportError:
    try:
        import torchvision.transforms.functional as F
        import types
        sys.modules["torchvision.transforms.functional_tensor"] = types.ModuleType(
            "torchvision.transforms.functional_tensor"
        )
        sys.modules["torchvision.transforms.functional_tensor"].rgb_to_grayscale = (
            F.rgb_to_grayscale
        )
    except Exception:
        pass

from basicsr.archs.rrdbnet_arch import RRDBNet


# ============================================================
# SETTINGS
# ============================================================

MODEL_DIR = r"D:\ClarityBoostModels"

REALESRGAN_PTH = os.path.join(
    MODEL_DIR, "RealESRGAN_x4plus.pth"
)

REALESRGAN_ONNX = os.path.join(
    MODEL_DIR, "realesrgan_x4.onnx"
)

TEST_SIZE = 256
SEED = 42
TOLERANCE = 1e-4


# ============================================================
# HELPERS
# ============================================================

def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def extract_state_dict(checkpoint):
    if isinstance(checkpoint, dict):
        if "params_ema" in checkpoint:
            return checkpoint["params_ema"]
        if "params" in checkpoint:
            return checkpoint["params"]
        if "state_dict" in checkpoint:
            return checkpoint["state_dict"]
    return checkpoint


def build_model():
    model = RRDBNet(
        num_in_ch=3,
        num_out_ch=3,
        num_feat=64,
        num_block=23,
        num_grow_ch=32,
        scale=4
    )

    checkpoint = torch.load(
        REALESRGAN_PTH,
        map_location="cpu"
    )

    state_dict = extract_state_dict(checkpoint)

    # Handle checkpoints that prefix keys with "module."
    if isinstance(state_dict, dict):
        state_dict = {
            (k[7:] if k.startswith("module.") else k): v
            for k, v in state_dict.items()
        }

    model.load_state_dict(
        state_dict,
        strict=True
    )

    model.eval()
    return model


# ============================================================
# MAIN
# ============================================================

print("=" * 90)
print("CLARITYBOOST - REAL-ESRGAN x4 SURGICAL VALIDATION")
print("=" * 90)


# ------------------------------------------------------------
# 1. FILE CHECK
# ------------------------------------------------------------

print("\n[1] CHECKING REAL-ESRGAN FILES")
print("-" * 90)

for path in [REALESRGAN_PTH, REALESRGAN_ONNX]:
    if not os.path.isfile(path):
        raise FileNotFoundError(
            f"Required file not found:\n{path}"
        )
    print("[+] Found:", path)
    print("    Size :", os.path.getsize(path), "bytes")
    print("    SHA256:", sha256_file(path))


# ------------------------------------------------------------
# 2. LOAD PYTORCH REFERENCE
# ------------------------------------------------------------

print("\n[2] LOADING PYTORCH REAL-ESRGAN REFERENCE")
print("-" * 90)

model = build_model()

print("[+] RRDBNet loaded with strict=True.")
print("    Architecture: RRDBNet")
print("    Blocks      : 23")
print("    Features    : 64")
print("    Growth      : 32")
print("    Scale       : x4")
print("    Mode        : eval()")


# ------------------------------------------------------------
# 3. ONNX STRUCTURE
# ------------------------------------------------------------

print("\n[3] VALIDATING ONNX STRUCTURE")
print("-" * 90)

onnx_model = onnx.load(REALESRGAN_ONNX)
onnx.checker.check_model(onnx_model)

print("[+] ONNX Checker: PASS")

for opset in onnx_model.opset_import:
    print(
        f"    Domain='{opset.domain}' Version={opset.version}"
    )

print("    Graph nodes :", len(onnx_model.graph.node))
print("    Initializers:", len(onnx_model.graph.initializer))


# ------------------------------------------------------------
# 4. ONNX RUNTIME CONTRACT
# ------------------------------------------------------------

print("\n[4] VALIDATING ONNX RUNTIME CONTRACT")
print("-" * 90)

session = ort.InferenceSession(
    REALESRGAN_ONNX,
    providers=["CPUExecutionProvider"]
)

input_meta = session.get_inputs()[0]
output_meta = session.get_outputs()[0]

print("Provider:", session.get_providers())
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

if input_meta.name != "input":
    raise RuntimeError(
        f"Unexpected input name: {input_meta.name}"
    )

if output_meta.name != "output":
    raise RuntimeError(
        f"Unexpected output name: {output_meta.name}"
    )

if input_meta.type != "tensor(float)":
    raise RuntimeError(
        f"Unexpected input type: {input_meta.type}"
    )

if output_meta.type != "tensor(float)":
    raise RuntimeError(
        f"Unexpected output type: {output_meta.type}"
    )

print("[PASS] ONNX input/output names and types are correct.")


# ------------------------------------------------------------
# 5. DETERMINISTIC TEST INPUT
# ------------------------------------------------------------

print("\n[5] CREATING FIXED TEST INPUT")
print("-" * 90)

torch.manual_seed(SEED)
np.random.seed(SEED)

test_input = torch.rand(
    1,
    3,
    TEST_SIZE,
    TEST_SIZE,
    dtype=torch.float32
)

test_np = test_input.numpy()

print("Shape :", test_np.shape)
print("Dtype :", test_np.dtype)
print("Min   :", f"{test_np.min():+.6f}")
print("Max   :", f"{test_np.max():+.6f}")
print("Mean  :", f"{test_np.mean():+.6f}")


# ------------------------------------------------------------
# 6. PYTORCH REFERENCE INFERENCE
# ------------------------------------------------------------

print("\n[6] PYTORCH REFERENCE INFERENCE")
print("-" * 90)

with torch.no_grad():
    pt_output = model(test_input)

pt = pt_output.cpu().numpy()

print("Shape :", pt.shape)
print("Dtype :", pt.dtype)
print("Min   :", f"{pt.min():+.6f}")
print("Max   :", f"{pt.max():+.6f}")
print("Mean  :", f"{pt.mean():+.6f}")

if not np.isfinite(pt).all():
    raise RuntimeError(
        "PyTorch output contains NaN or Inf."
    )

print("[PASS] PyTorch output is finite.")


# ------------------------------------------------------------
# 7. ONNX INFERENCE
# ------------------------------------------------------------

print("\n[7] ONNX RUNTIME INFERENCE")
print("-" * 90)

ort_output = session.run(
    [output_meta.name],
    {
        input_meta.name: test_np
    }
)[0]

print("Shape :", ort_output.shape)
print("Dtype :", ort_output.dtype)
print("Min   :", f"{ort_output.min():+.6f}")
print("Max   :", f"{ort_output.max():+.6f}")
print("Mean  :", f"{ort_output.mean():+.6f}")

if not np.isfinite(ort_output).all():
    raise RuntimeError(
        "ONNX output contains NaN or Inf."
    )

print("[PASS] ONNX output is finite.")


# ------------------------------------------------------------
# 8. PYTORCH vs ONNX NUMERICAL PARITY
# ------------------------------------------------------------

print("\n[8] PYTORCH vs ONNX NUMERICAL PARITY")
print("-" * 90)

if pt.shape != ort_output.shape:
    raise RuntimeError(
        f"Shape mismatch: PyTorch={pt.shape}, ONNX={ort_output.shape}"
    )

diff = np.abs(pt - ort_output)

max_diff = float(np.max(diff))
mean_diff = float(np.mean(diff))
rmse = float(np.sqrt(np.mean((pt - ort_output) ** 2)))
relative_error = float(
    np.linalg.norm(pt - ort_output)
    / (np.linalg.norm(pt) + 1e-8)
)

print("Maximum Absolute Difference :", f"{max_diff:.9e}")
print("Mean Absolute Difference    :", f"{mean_diff:.9e}")
print("RMSE                        :", f"{rmse:.9e}")
print("Relative Error              :", f"{relative_error:.9e}")

if max_diff <= TOLERANCE:
    print(
        f"[PASS] Numerical parity <= {TOLERANCE:.0e}"
    )
else:
    print(
        f"[WARNING] Numerical parity > {TOLERANCE:.0e}"
    )


# ------------------------------------------------------------
# 9. ONNX REPEATABILITY
# ------------------------------------------------------------

print("\n[9] ONNX REPEATABILITY")
print("-" * 90)

run1 = ort_output

run2 = session.run(
    [output_meta.name],
    {input_meta.name: test_np}
)[0]

run3 = session.run(
    [output_meta.name],
    {input_meta.name: test_np}
)[0]

d12 = np.abs(run1 - run2)
d13 = np.abs(run1 - run3)

print(
    "Run 1 vs Run 2 Max Diff :",
    f"{np.max(d12):.9e}"
)
print(
    "Run 1 vs Run 2 Mean Diff:",
    f"{np.mean(d12):.9e}"
)
print(
    "Run 1 vs Run 3 Max Diff :",
    f"{np.max(d13):.9e}"
)
print(
    "Run 1 vs Run 3 Mean Diff:",
    f"{np.mean(d13):.9e}"
)

if np.max(d12) == 0.0 and np.max(d13) == 0.0:
    print("[PASS] Real-ESRGAN ONNX is exactly repeatable.")
else:
    print(
        "[WARNING] Real-ESRGAN ONNX is not exactly repeatable."
    )


# ------------------------------------------------------------
# 10. FINAL VERDICT
# ------------------------------------------------------------

print("\n" + "=" * 90)
print("REAL-ESRGAN SURGICAL VALIDATION VERDICT")
print("=" * 90)

print(
    "ONNX structure          : PASS"
)
print(
    "Runtime contract        : PASS"
)
print(
    "Finite PyTorch output   : PASS"
)
print(
    "Finite ONNX output      : PASS"
)
print(
    f"Numerical parity        : "
    f"{'PASS' if max_diff <= TOLERANCE else 'REVIEW REQUIRED'}"
)
print(
    "ONNX repeatability      : "
    f"{'PASS' if np.max(d12) == 0.0 and np.max(d13) == 0.0 else 'REVIEW REQUIRED'}"
)

print("\nIMPORTANT:")
print("This script is validation-only.")
print("It does NOT modify:")
print("  - RealESRGAN_x4plus.pth")
print("  - realesrgan_x4.onnx")
print("  - the ClarityBoost application")
print("  - the deterministic GFPGAN ONNX")

print("\nNEXT CHECKPOINT:")
print("Use the complete output of this script to determine whether")
print("Real-ESRGAN is ready for real-image integration.")

print("=" * 90)
