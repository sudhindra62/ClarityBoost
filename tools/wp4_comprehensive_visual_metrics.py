import os
import sys
import json
import hashlib
import cv2
import numpy as np

def compute_sha256(filepath):
    if not os.path.exists(filepath):
        return "FILE_NOT_FOUND"
    h = hashlib.sha256()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest().upper()

def analyze_image_properties(img_path):
    if not os.path.exists(img_path):
        return None
    file_size = os.path.getsize(img_path)
    sha256 = compute_sha256(img_path)
    img = cv2.imread(img_path)
    if img is None:
        return None
    h, w, c = img.shape
    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    
    laplacian_var = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    mean_lum = float(np.mean(gray))
    std_lum = float(np.std(gray))
    min_lum = int(np.min(gray))
    max_lum = int(np.max(gray))
    mean_sat = float(np.mean(hsv[:, :, 1]))
    
    return {
        "file_name": os.path.basename(img_path),
        "path": img_path,
        "width": w,
        "height": h,
        "channels": c,
        "file_size_bytes": file_size,
        "sha256": sha256,
        "sharpness_laplacian_var": round(laplacian_var, 2),
        "mean_luminance": round(mean_lum, 2),
        "std_luminance": round(std_lum, 2),
        "dynamic_range": [min_lum, max_lum],
        "mean_saturation": round(mean_sat, 2)
    }

def compute_comparison_metrics(img_a, img_b):
    if img_a.shape != img_b.shape:
        img_b = cv2.resize(img_b, (img_a.shape[1], img_a.shape[0]), interpolation=cv2.INTER_AREA)
    a = img_a.astype(np.float64)
    b = img_b.astype(np.float64)
    diff = np.abs(a - b)
    mae = float(np.mean(diff))
    mse = float(np.mean((a - b) ** 2))
    rmse = float(np.sqrt(mse))
    psnr = float(10.0 * np.log10((255.0 ** 2) / mse)) if mse > 1e-10 else 100.0
    
    c1 = (0.01 * 255.0) ** 2
    c2 = (0.03 * 255.0) ** 2
    mu_a = np.mean(a)
    mu_b = np.mean(b)
    sigma_a2 = np.var(a)
    sigma_b2 = np.var(b)
    sigma_ab = np.mean((a - mu_a) * (b - mu_b))
    global_ssim = float(((2.0 * mu_a * mu_b + c1) * (2.0 * sigma_ab + c2)) /
                        ((mu_a ** 2 + mu_b ** 2 + c1) * (sigma_a2 + sigma_b2 + c2)))
    return {
        "MAE": round(mae, 3),
        "RMSE": round(rmse, 3),
        "PSNR": round(psnr, 2),
        "Global_SSIM": round(global_ssim, 4)
    }

def main():
    root = r"C:\ClarityBoost_AIStudio"
    input_dir = os.path.join(root, "Expected_Input_By_User")
    ref_dir = os.path.join(root, "Expected_Outputs_By_MyApp")
    bench_dir = os.path.join(root, "benchmark_results")
    
    inputs = [
        os.path.join(input_dir, "TEST_01_Male_Low_Quality_Input.png"),
        os.path.join(input_dir, "TEST_02_Male_Low_Quality_Input.jpeg")
    ]
    
    refs = [
        os.path.join(ref_dir, "REF_01_Closeup_Portrait_Quality.png"),
        os.path.join(ref_dir, "REF_02_Closeup_Portrait_Quality.jpg"),
        os.path.join(ref_dir, "REF_03_Skin_Detail_Quality.png"),
        os.path.join(ref_dir, "REF_04_Skin_Detail_Quality.png"),
        os.path.join(ref_dir, "REF_05_Before_After_Restoration.png"),
        os.path.join(ref_dir, "REF_06_Before_After_Restoration.png")
    ]
    
    restored = [
        os.path.join(bench_dir, "TEST_01_GFPGAN_restored.png"),
        os.path.join(bench_dir, "TEST_01_NAFNet_deblur_patch.png"),
        os.path.join(bench_dir, "TEST_02_Enhanced_Restored.png")
    ]
    
    results = {
        "inputs": [analyze_image_properties(p) for p in inputs],
        "references": [analyze_image_properties(p) for p in refs],
        "restorations": [analyze_image_properties(p) for p in restored],
        "comparisons": {}
    }
    
    # Compare TEST_01 input vs GFPGAN restored
    img_t1_in = cv2.imread(inputs[0])
    img_t1_out = cv2.imread(restored[0])
    if img_t1_in is not None and img_t1_out is not None:
        results["comparisons"]["TEST_01_vs_GFPGAN_restored"] = compute_comparison_metrics(img_t1_in, img_t1_out)
        
    # Compare TEST_02 input vs Enhanced Restored
    img_t2_in = cv2.imread(inputs[1])
    img_t2_out = cv2.imread(restored[2])
    if img_t2_in is not None and img_t2_out is not None:
        results["comparisons"]["TEST_02_vs_Enhanced_Restored"] = compute_comparison_metrics(img_t2_in, img_t2_out)

    out_json = os.path.join(bench_dir, "wp4_visual_benchmark_analysis.json")
    with open(out_json, "w") as f:
        json.dump(results, f, indent=2)
        
    print("=== WP4 COMPREHENSIVE VISUAL METRICS REPORT ===")
    print("\n[INPUT IMAGES]")
    for item in results["inputs"]:
        print(f"  {item['file_name']}: {item['width']}x{item['height']}, Sharpness={item['sharpness_laplacian_var']}, MeanLum={item['mean_luminance']}, Sat={item['mean_saturation']}, SHA256={item['sha256'][:16]}...")

    print("\n[REFERENCE TARGETS]")
    for item in results["references"]:
        print(f"  {item['file_name']}: {item['width']}x{item['height']}, Sharpness={item['sharpness_laplacian_var']}, MeanLum={item['mean_luminance']}, Sat={item['mean_saturation']}, SHA256={item['sha256'][:16]}...")

    print("\n[RESTORED OUTPUTS]")
    for item in results["restorations"]:
        print(f"  {item['file_name']}: {item['width']}x{item['height']}, Sharpness={item['sharpness_laplacian_var']}, MeanLum={item['mean_luminance']}, Sat={item['mean_saturation']}, SHA256={item['sha256'][:16]}...")

    print("\n[COMPARISON METRICS (Input vs Restored)]")
    for k, v in results["comparisons"].items():
        print(f"  {k}: PSNR={v['PSNR']} dB, Global SSIM={v['Global_SSIM']}, MAE={v['MAE']}, RMSE={v['RMSE']}")

if __name__ == "__main__":
    main()
