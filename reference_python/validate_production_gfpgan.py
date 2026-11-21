import os
import hashlib
import numpy as np
import onnx
import onnxruntime as ort


MODEL_PATH = r"D:\ClarityBoostModels\gfpgan_v1.4.onnx"


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def compare(a, b):
    diff = np.abs(a - b)

    max_diff = float(np.max(diff))
    mean_diff = float(np.mean(diff))
    rmse = float(np.sqrt(np.mean((a - b) ** 2)))

    denom = float(np.max(np.abs(a)))
    relative = max_diff / denom if denom > 0 else 0.0

    return max_diff, mean_diff, rmse, relative


def main():
    print("=" * 100)
    print("PRODUCTION GFPGAN ONNX VALIDATION")
    print("=" * 100)

    # ------------------------------------------------------------------
    # 1. FILE CHECK
    # ------------------------------------------------------------------
    print("\n[1] CHECKING PRODUCTION MODEL")
    print("-" * 100)

    if not os.path.exists(MODEL_PATH):
        print("[FAIL] Production model does not exist:")
        print(MODEL_PATH)
        return

    size_mb = os.path.getsize(MODEL_PATH) / (1024 * 1024)

    print("[+] Model found:")
    print("    " + MODEL_PATH)
    print(f"[+] File size: {size_mb:.2f} MB")
    print("[+] SHA-256:")
    print("    " + sha256_file(MODEL_PATH))

    # ------------------------------------------------------------------
    # 2. ONNX STRUCTURAL VALIDATION
    # ------------------------------------------------------------------
    print("\n[2] ONNX STRUCTURAL VALIDATION")
    print("-" * 100)

    try:
        model = onnx.load(MODEL_PATH)
        onnx.checker.check_model(model)

        print("[+] ONNX Checker: PASS")

        print(f"    Opset count: {len(model.opset_import)}")

        for opset in model.opset_import:
            print(f"    Domain='{opset.domain}' Version={opset.version}")

        print(f"    Graph nodes: {len(model.graph.node)}")
        print(f"    Initializers: {len(model.graph.initializer)}")

    except Exception as e:
        print("[FAIL] ONNX structural validation failed:")
        print(e)
        return

    # ------------------------------------------------------------------
    # 3. INPUT / OUTPUT INSPECTION
    # ------------------------------------------------------------------
    print("\n[3] MODEL INPUT / OUTPUT")
    print("-" * 100)

    for value in model.graph.input:
        dims = []

        for d in value.type.tensor_type.shape.dim:
            if d.dim_value:
                dims.append(str(d.dim_value))
            elif d.dim_param:
                dims.append(d.dim_param)
            else:
                dims.append("?")

        print(
            f"Input : '{value.name}' "
            f"Shape=[{', '.join(dims)}]"
        )

    for value in model.graph.output:
        dims = []

        for d in value.type.tensor_type.shape.dim:
            if d.dim_value:
                dims.append(str(d.dim_value))
            elif d.dim_param:
                dims.append(d.dim_param)
            else:
                dims.append("?")

        print(
            f"Output: '{value.name}' "
            f"Shape=[{', '.join(dims)}]"
        )

    # ------------------------------------------------------------------
    # 4. RANDOMNESS INSPECTION
    # ------------------------------------------------------------------
    print("\n[4] RANDOM OPERATOR INSPECTION")
    print("-" * 100)

    random_nodes = [
        node for node in model.graph.node
        if node.op_type in {
            "RandomNormal",
            "RandomNormalLike",
            "RandomUniform",
            "RandomUniformLike"
        }
    ]

    print(f"Random operator count: {len(random_nodes)}")

    for node in random_nodes:
        print(
            f"    {node.op_type}: "
            f"name='{node.name}'"
        )

    if len(random_nodes) == 0:
        print("[+] No ONNX random operators found.")
    else:
        print("[!] Production model contains ONNX random operators.")

    # ------------------------------------------------------------------
    # 5. ONNX RUNTIME SESSION
    # ------------------------------------------------------------------
    print("\n[5] CREATING ONNX RUNTIME SESSION")
    print("-" * 100)

    try:
        session = ort.InferenceSession(
            MODEL_PATH,
            providers=["CPUExecutionProvider"]
        )

        print("[+] ONNX Runtime session created.")
        print("    Providers:")
        for provider in session.get_providers():
            print("    - " + provider)

    except Exception as e:
        print("[FAIL] Could not create ONNX Runtime session:")
        print(e)
        return

    input_meta = session.get_inputs()[0]
    output_meta = session.get_outputs()[0]

    print(f"    Input name : {input_meta.name}")
    print(f"    Input shape: {input_meta.shape}")
    print(f"    Input type : {input_meta.type}")

    print(f"    Output name : {output_meta.name}")
    print(f"    Output shape: {output_meta.shape}")
    print(f"    Output type : {output_meta.type}")

    # ------------------------------------------------------------------
    # 6. FIXED INPUT
    # ------------------------------------------------------------------
    print("\n[6] CREATING FIXED TEST INPUT")
    print("-" * 100)

    rng = np.random.default_rng(123456)

    sample = rng.standard_normal(
        (1, 3, 512, 512),
        dtype=np.float32
    )

    print(f"    Shape : {sample.shape}")
    print(f"    Dtype : {sample.dtype}")
    print(f"    Min   : {sample.min():+.6f}")
    print(f"    Max   : {sample.max():+.6f}")
    print(f"    Mean  : {sample.mean():+.6f}")

    # ------------------------------------------------------------------
    # 7. REPEATED ONNX INFERENCE
    # ------------------------------------------------------------------
    print("\n[7] REPEATED PRODUCTION ONNX INFERENCE")
    print("-" * 100)

    try:
        output1 = session.run(
            [output_meta.name],
            {input_meta.name: sample}
        )[0]

        output2 = session.run(
            [output_meta.name],
            {input_meta.name: sample}
        )[0]

        output3 = session.run(
            [output_meta.name],
            {input_meta.name: sample}
        )[0]

    except Exception as e:
        print("[FAIL] Production ONNX inference failed:")
        print(e)
        return

    print(f"[+] Output shape: {output1.shape}")
    print(f"    Min : {output1.min():+.6f}")
    print(f"    Max : {output1.max():+.6f}")
    print(f"    Mean: {output1.mean():+.6f}")

    repeat12 = compare(output1, output2)
    repeat13 = compare(output1, output3)

    print("\nRun 1 vs Run 2:")
    print(f"    Max Difference : {repeat12[0]:.9e}")
    print(f"    Mean Difference: {repeat12[1]:.9e}")

    print("\nRun 1 vs Run 3:")
    print(f"    Max Difference : {repeat13[0]:.9e}")
    print(f"    Mean Difference: {repeat13[1]:.9e}")

    # ------------------------------------------------------------------
    # 8. FINAL PRODUCTION VALIDATION
    # ------------------------------------------------------------------
    print("\n" + "=" * 100)
    print("FINAL PRODUCTION GFPGAN VALIDATION")
    print("=" * 100)

    finite = np.isfinite(output1).all()

    print(f"\nFinite output: {'PASS' if finite else 'FAIL'}")

    if finite:
        print("[+] No NaN or Inf detected.")

    if repeat12[0] <= 1e-6 and repeat13[0] <= 1e-6:
        print("[+] Production ONNX inference is repeatable.")
    else:
        print("[!] Production ONNX inference is not exactly repeatable.")

    print("\nProduction model:")
    print("    " + MODEL_PATH)

    print("\nIMPORTANT:")
    print("This diagnostic validates the actual production GFPGAN")
    print("ONNX file independently.")
    print("It does NOT modify the model.")

    print("\n" + "=" * 100)
    print("PRODUCTION GFPGAN VALIDATION COMPLETE")
    print("=" * 100)


if __name__ == "__main__":
    main()