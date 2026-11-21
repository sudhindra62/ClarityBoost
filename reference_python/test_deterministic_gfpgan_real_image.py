import os
import hashlib
import cv2
import numpy as np
import onnx
import onnxruntime as ort


# ============================================================
# SETTINGS
# ============================================================

INPUT_IMAGE = r"WhatsApp Image 2026-08-24 at 9.53.37 AM (1).jpeg"

MODEL_PATH = r"gfpgan_v1.4_deterministic.onnx"

OUTPUT_IMAGE = r"gfpgan_deterministic_real_test.png"


# ============================================================
# HELPERS
# ============================================================

def sha256_array(array):
    return hashlib.sha256(
        np.ascontiguousarray(array).tobytes()
    ).hexdigest()


def print_stats(name, array):
    print(f"{name}:")
    print(f"    Shape : {array.shape}")
    print(f"    Dtype : {array.dtype}")
    print(f"    Min   : {float(array.min()):+.6f}")
    print(f"    Max   : {float(array.max()):+.6f}")
    print(f"    Mean  : {float(array.mean()):+.6f}")


def compare(a, b):
    diff = np.abs(a.astype(np.float32) - b.astype(np.float32))

    return (
        float(np.max(diff)),
        float(np.mean(diff)),
        float(np.sqrt(np.mean(diff ** 2)))
    )


# ============================================================
# MAIN
# ============================================================

def main():

    print("=" * 100)
    print("DETERMINISTIC GFPGAN REAL-IMAGE VALIDATION")
    print("=" * 100)

    # --------------------------------------------------------
    # 1. FILE CHECK
    # --------------------------------------------------------

    print("\n[1] CHECKING INPUT FILES")
    print("-" * 100)

    if not os.path.exists(INPUT_IMAGE):
        raise FileNotFoundError(
            f"Input image not found:\n{INPUT_IMAGE}"
        )

    if not os.path.exists(MODEL_PATH):
        raise FileNotFoundError(
            f"Deterministic GFPGAN model not found:\n{MODEL_PATH}"
        )

    print("[+] Input image found:")
    print("    " + INPUT_IMAGE)

    print("[+] Deterministic GFPGAN found:")
    print("    " + MODEL_PATH)

    # --------------------------------------------------------
    # 2. ONNX STRUCTURE
    # --------------------------------------------------------

    print("\n[2] VALIDATING ONNX STRUCTURE")
    print("-" * 100)

    model = onnx.load(MODEL_PATH)
    onnx.checker.check_model(model)

    print("[+] ONNX Checker: PASS")
    print(f"    Nodes       : {len(model.graph.node)}")
    print(f"    Initializers: {len(model.graph.initializer)}")

    random_ops = [
        node
        for node in model.graph.node
        if node.op_type in {
            "RandomNormal",
            "RandomNormalLike",
            "RandomUniform",
            "RandomUniformLike"
        }
    ]

    print(f"    Random ops  : {len(random_ops)}")

    if random_ops:
        print("[FAIL] Random operators detected.")
        for node in random_ops:
            print(
                f"    {node.op_type}: {node.name}"
            )
        return

    print("[PASS] No ONNX random operators.")

    # --------------------------------------------------------
    # 3. LOAD IMAGE
    # --------------------------------------------------------

    print("\n[3] LOADING REAL IMAGE")
    print("-" * 100)

    image_bgr = cv2.imread(
        INPUT_IMAGE,
        cv2.IMREAD_COLOR
    )

    if image_bgr is None:
        raise RuntimeError(
            "OpenCV could not load the input image."
        )

    print_stats(
        "Original BGR image",
        image_bgr
    )

    # --------------------------------------------------------
    # 4. PREPARE 512x512 INPUT
    # --------------------------------------------------------

    print("\n[4] PREPARING GFPGAN INPUT")
    print("-" * 100)

    image_bgr_512 = cv2.resize(
        image_bgr,
        (512, 512),
        interpolation=cv2.INTER_LANCZOS4
    )

    image_rgb_512 = cv2.cvtColor(
        image_bgr_512,
        cv2.COLOR_BGR2RGB
    )

    # uint8 [0,255]
    #       ↓
    # float32 [0,1]
    #       ↓
    # float32 [-1,1]

    tensor = (
        image_rgb_512.astype(np.float32)
        / 255.0
    )

    tensor = (
        tensor - 0.5
    ) / 0.5

    # HWC → CHW
    tensor = tensor.transpose(
        2, 0, 1
    )

    # CHW → NCHW
    tensor = np.expand_dims(
        tensor,
        axis=0
    ).astype(np.float32)

    print_stats(
        "GFPGAN input tensor",
        tensor
    )

    print(
        "    SHA-256:",
        sha256_array(tensor)
    )

    # --------------------------------------------------------
    # 5. LOAD ONNX RUNTIME
    # --------------------------------------------------------

    print("\n[5] LOADING DETERMINISTIC GFPGAN")
    print("-" * 100)

    session = ort.InferenceSession(
        MODEL_PATH,
        providers=["CPUExecutionProvider"]
    )

    input_meta = session.get_inputs()[0]
    output_meta = session.get_outputs()[0]

    print("[+] ONNX Runtime session created.")
    print("    Providers:", session.get_providers())
    print(
        f"    Input : {input_meta.name} "
        f"{input_meta.shape} "
        f"{input_meta.type}"
    )
    print(
        f"    Output: {output_meta.name} "
        f"{output_meta.shape} "
        f"{output_meta.type}"
    )

    # --------------------------------------------------------
    # 6. FIRST INFERENCE
    # --------------------------------------------------------

    print("\n[6] RUNNING GFPGAN - PASS 1")
    print("-" * 100)

    output1 = session.run(
        [output_meta.name],
        {
            input_meta.name: tensor
        }
    )[0]

    print_stats(
        "GFPGAN output",
        output1
    )

    # --------------------------------------------------------
    # 7. SECOND INFERENCE
    # --------------------------------------------------------

    print("\n[7] RUNNING GFPGAN - PASS 2")
    print("-" * 100)

    output2 = session.run(
        [output_meta.name],
        {
            input_meta.name: tensor
        }
    )[0]

    print_stats(
        "GFPGAN output",
        output2
    )

    # --------------------------------------------------------
    # 8. REPEATABILITY
    # --------------------------------------------------------

    print("\n[8] REAL-IMAGE REPEATABILITY")
    print("-" * 100)

    max_diff, mean_diff, rmse = compare(
        output1,
        output2
    )

    print(
        f"Maximum Difference : {max_diff:.9e}"
    )

    print(
        f"Mean Difference    : {mean_diff:.9e}"
    )

    print(
        f"RMSE               : {rmse:.9e}"
    )

    if max_diff == 0.0:
        print(
            "[PASS] Deterministic GFPGAN is exactly "
            "repeatable on the real image."
        )
    else:
        print(
            "[WARNING] Real-image inference is not "
            "bitwise identical."
        )

    # --------------------------------------------------------
    # 9. CONVERT OUTPUT TO IMAGE
    # --------------------------------------------------------

    print("\n[9] CONVERTING GFPGAN OUTPUT TO IMAGE")
    print("-" * 100)

    result = output1[0]

    # CHW → HWC

    result = result.transpose(
        1, 2, 0
    )

    # [-1,1] → [0,1]

    result = (
        result + 1.0
    ) / 2.0

    result = np.clip(
        result,
        0.0,
        1.0
    )

    # [0,1] → [0,255]

    result = (
        result * 255.0
    ).round().astype(np.uint8)

    # RGB → BGR

    result_bgr = cv2.cvtColor(
        result,
        cv2.COLOR_RGB2BGR
    )

    print_stats(
        "Restored image",
        result_bgr
    )

    # --------------------------------------------------------
    # 10. SAVE
    # --------------------------------------------------------

    print("\n[10] SAVING REAL-IMAGE RESULT")
    print("-" * 100)

    if not cv2.imwrite(
        OUTPUT_IMAGE,
        result_bgr
    ):
        raise RuntimeError(
            "Could not save output image."
        )

    print("[+] Saved:")
    print("    " + os.path.abspath(OUTPUT_IMAGE))

    # --------------------------------------------------------
    # 11. FINAL VERDICT
    # --------------------------------------------------------

    print("\n" + "=" * 100)
    print("FINAL REAL-IMAGE GFPGAN VALIDATION")
    print("=" * 100)

    finite = np.isfinite(output1).all()

    print(
        "Finite output:",
        "PASS" if finite else "FAIL"
    )

    print(
        "Random operators:",
        "PASS (0)"
        if len(random_ops) == 0
        else "FAIL"
    )

    print(
        "Real-image repeatability:",
        "PASS"
        if max_diff == 0.0
        else "WARNING"
    )

    print("\nInput:")
    print("    " + INPUT_IMAGE)

    print("\nOutput:")
    print("    " + os.path.abspath(OUTPUT_IMAGE))

    print("\nIMPORTANT:")
    print(
        "This test uses the deterministic GFPGAN ONNX model "
        "and the validated [-1,1] preprocessing path."
    )

    print("=" * 100)


if __name__ == "__main__":
    main()