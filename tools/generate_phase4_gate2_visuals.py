import os
import sys
import json
import cv2
import numpy as np

def compute_metrics(img_a, img_b):
    """
    Computes MAE, RMSE, PSNR, Global SSIM, and Local Windowed SSIM (11x11 Gaussian sigma=1.5).
    Images are assumed to be uint8 BGR.
    """
    if img_a.shape != img_b.shape:
        img_b = cv2.resize(img_b, (img_a.shape[1], img_a.shape[0]), interpolation=cv2.INTER_AREA)

    a = img_a.astype(np.float64)
    b = img_b.astype(np.float64)

    # MAE & RMSE
    diff = np.abs(a - b)
    mae = float(np.mean(diff))
    mse = float(np.mean((a - b) ** 2))
    rmse = float(np.sqrt(mse))
    psnr = float(10.0 * np.log10((255.0 ** 2) / mse)) if mse > 1e-10 else 100.0

    # Global SSIM (Wang et al. 2004)
    c1 = (0.01 * 255.0) ** 2
    c2 = (0.03 * 255.0) ** 2
    mu_a = np.mean(a)
    mu_b = np.mean(b)
    sigma_a2 = np.var(a)
    sigma_b2 = np.var(b)
    sigma_ab = np.mean((a - mu_a) * (b - mu_b))
    global_ssim = float(((2.0 * mu_a * mu_b + c1) * (2.0 * sigma_ab + c2)) / \
                        ((mu_a ** 2 + mu_b ** 2 + c1) * (sigma_a2 + sigma_b2 + c2)))

    # Local Windowed SSIM (11x11 Gaussian, sigma=1.5) on luminance (Y in YCrCb)
    gray_a = cv2.cvtColor(img_a, cv2.COLOR_BGR2GRAY).astype(np.float64)
    gray_b = cv2.cvtColor(img_b, cv2.COLOR_BGR2GRAY).astype(np.float64)
    
    ksize = 11
    sigma = 1.5
    gaussian = cv2.getGaussianKernel(ksize, sigma)
    kernel = np.outer(gaussian, gaussian)

    mu_x = cv2.filter2D(gray_a, -1, kernel)
    mu_y = cv2.filter2D(gray_b, -1, kernel)

    mu_x2 = mu_x ** 2
    mu_y2 = mu_y ** 2
    mu_xy = mu_x * mu_y

    sigma_x2 = cv2.filter2D(gray_a ** 2, -1, kernel) - mu_x2
    sigma_y2 = cv2.filter2D(gray_b ** 2, -1, kernel) - mu_y2
    sigma_xy = cv2.filter2D(gray_a * gray_b, -1, kernel) - mu_xy

    ssim_map = ((2.0 * mu_xy + c1) * (2.0 * sigma_xy + c2)) / \
               ((mu_x2 + mu_y2 + c1) * (sigma_x2 + sigma_y2 + c2))
    local_ssim = float(np.mean(ssim_map))

    return {
        "MAE": mae,
        "RMSE": rmse,
        "PSNR": psnr,
        "Global_SSIM": global_ssim,
        "Local_SSIM": local_ssim
    }

def add_header(img, text, subtext="", height=90, bg_color=(25, 25, 30), text_color=(255, 255, 255), sub_color=(180, 180, 190)):
    h, w = img.shape[:2]
    header = np.full((height, w, 3), bg_color, dtype=np.uint8)
    font = cv2.FONT_HERSHEY_DUPLEX
    cv2.putText(header, text, (20, 36), font, 0.9, text_color, 2, cv2.LINE_AA)
    if subtext:
        cv2.putText(header, subtext, (20, 70), cv2.FONT_HERSHEY_SIMPLEX, 0.6, sub_color, 1, cv2.LINE_AA)
    return np.vstack([header, img])

def add_panel_label(img, title, subtitle="", height=70, bg_color=(35, 35, 42)):
    w = img.shape[1]
    banner = np.full((height, w, 3), bg_color, dtype=np.uint8)
    cv2.putText(banner, title, (15, 30), cv2.FONT_HERSHEY_DUPLEX, 0.8, (255, 255, 255), 2, cv2.LINE_AA)
    if subtitle:
        cv2.putText(banner, subtitle, (15, 56), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (200, 205, 215), 1, cv2.LINE_AA)
    return np.vstack([banner, img])

def generate_visual_01(py_full, and_full, out_path, metrics_full):
    print("Generating 01_python_vs_android_full.png...")
    # Resize both full images for presentation: width=960, height=1792 each
    disp_w = 960
    disp_h = 1792

    p_py = cv2.resize(py_full, (disp_w, disp_h), interpolation=cv2.INTER_AREA)
    p_and = cv2.resize(and_full, (disp_w, disp_h), interpolation=cv2.INTER_AREA)

    # Compute difference map
    diff = cv2.absdiff(p_py, p_and)
    diff_gray = cv2.cvtColor(diff, cv2.COLOR_BGR2GRAY)
    # Amplify difference by 5x for visual clarity
    diff_amp = np.clip(diff_gray.astype(np.float32) * 5.0, 0, 255).astype(np.uint8)
    diff_color = cv2.applyColorMap(diff_amp, cv2.COLORMAP_MAGMA)

    p1 = add_panel_label(p_py, "Python Reference (Full Pipeline)", "GFPGAN v1.4 + Real-ESRGAN x4 | 2880x5376")
    p2 = add_panel_label(p_and, "Android Production (Phase 4 Gate 2)", "Integrated OrtFaceRestorer + OrtUpscaler | 2880x5376")
    p3 = add_panel_label(diff_color, "Absolute Difference (|Python - Android|)", "Magma Colormap (5x amplified) | Error Analysis")

    combined = np.hstack([p1, p2, p3])
    subtext = f"Full Image Parity: MAE={metrics_full['MAE']:.3f} | RMSE={metrics_full['RMSE']:.3f} | PSNR={metrics_full['PSNR']:.2f} dB | Global SSIM={metrics_full['Global_SSIM']:.4f} | Local SSIM={metrics_full['Local_SSIM']:.4f}"
    final_img = add_header(combined, "CLARITYBOOST PHASE 4 GATE 2 — FULL PIPELINE REFERENCE PARITY", subtext, height=95)
    cv2.imwrite(out_path, final_img)
    print(f"Saved: {out_path} ({os.path.getsize(out_path)} bytes)")

def generate_visual_02(orig_img, phase3c_img, py_full, and_full, out_path, metrics_face):
    print("Generating 02_face_detail_comparison.png...")
    # Face crop region on 2880x5376 (4x):
    # X: 480..2480 (W=2000), Y: 1520..3920 (H=2400)
    # On native 720x1344:
    # X: 120..620 (W=500), Y: 380..980 (H=600)
    c_orig = orig_img[380:980, 120:620]
    c_p3c = phase3c_img[1520:3920, 480:2480]
    c_py = py_full[1520:3920, 480:2480]
    c_and = and_full[1520:3920, 480:2480]

    # Target display size per panel: 720x864
    disp_w = 720
    disp_h = 864

    p_orig = cv2.resize(c_orig, (disp_w, disp_h), interpolation=cv2.INTER_LANCZOS4)
    p_p3c = cv2.resize(c_p3c, (disp_w, disp_h), interpolation=cv2.INTER_AREA)
    p_py = cv2.resize(c_py, (disp_w, disp_h), interpolation=cv2.INTER_AREA)
    p_and = cv2.resize(c_and, (disp_w, disp_h), interpolation=cv2.INTER_AREA)

    # Face difference map
    diff = cv2.absdiff(p_py, p_and)
    diff_gray = cv2.cvtColor(diff, cv2.COLOR_BGR2GRAY)
    diff_amp = np.clip(diff_gray.astype(np.float32) * 5.0, 0, 255).astype(np.uint8)
    p_diff = cv2.applyColorMap(diff_amp, cv2.COLORMAP_MAGMA)

    p1 = add_panel_label(p_orig, "1. Original Input Face", "720x1344 crop (Bicubic scaled)")
    p2 = add_panel_label(p_p3c, "2. Historical Phase 3C (Buggy)", "0 faces detected, Real-ESRGAN only")
    p3 = add_panel_label(p_py, "3. Python Authoritative Full", "GFPGAN v1.4 + Real-ESRGAN x4")
    p4 = add_panel_label(p_and, "4. Android Phase 4 Gate 2 (New)", "Production OrtFaceRestorer + Real-ESRGAN")
    p5 = add_panel_label(p_diff, "5. Face Difference (|Python - Android|)", "Magma Colormap (5x amplified)")

    # 5 panels side by side
    combined = np.hstack([p1, p2, p3, p4, p5])
    subtext = f"Face Crop Parity (2000x2400): MAE={metrics_face['MAE']:.3f} | RMSE={metrics_face['RMSE']:.3f} | PSNR={metrics_face['PSNR']:.2f} dB | Global SSIM={metrics_face['Global_SSIM']:.4f} | Local SSIM={metrics_face['Local_SSIM']:.4f}"
    final_img = add_header(combined, "CLARITYBOOST PHASE 4 GATE 2 — HIGH-RESOLUTION FACIAL RESTORATION COMPARISON", subtext, height=95)
    cv2.imwrite(out_path, final_img)
    print(f"Saved: {out_path} ({os.path.getsize(out_path)} bytes)")

def generate_visual_03(gate1_aligned_crop, gate1_raw_crop, gate1_blended_crop, stage_b_img, and_full, out_path):
    print("Generating 03_gfpgan_restoration_comparison.png...")
    # Panel 1: Aligned 512x512 crop
    # Panel 2: Android Raw GFPGAN restored crop (512x512)
    # Panel 3: Android Blended GFPGAN crop (0.5 weight, 512x512)
    # Panel 4: Stage B On-Device composited face crop (720x1344 -> [380:980, 120:620])
    # Panel 5: Final Stage C production face crop after Real-ESRGAN (2880x5376 -> [1520:3920, 480:2480])

    c_stgb = stage_b_img[380:980, 120:620]
    c_stgc = and_full[1520:3920, 480:2480]

    disp_size = 640

    p1 = cv2.resize(gate1_aligned_crop, (disp_size, disp_size), interpolation=cv2.INTER_AREA)
    p2 = cv2.resize(gate1_raw_crop, (disp_size, disp_size), interpolation=cv2.INTER_AREA)
    p3 = cv2.resize(gate1_blended_crop, (disp_size, disp_size), interpolation=cv2.INTER_AREA)
    p4 = cv2.resize(c_stgb, (disp_size, disp_size), interpolation=cv2.INTER_AREA)
    p5 = cv2.resize(c_stgc, (disp_size, disp_size), interpolation=cv2.INTER_AREA)

    panel1 = add_panel_label(p1, "1. Aligned Face Crop", "Canonical 512x512 (Upright +7.61 deg)")
    panel2 = add_panel_label(p2, "2. Android Raw GFPGAN Output", "Direct ONNX output (512x512)")
    panel3 = add_panel_label(p3, "3. Linear Blended Crop (0.5)", "0.5*Raw + 0.5*Aligned (Python Parity)")
    panel4 = add_panel_label(p4, "4. Stage B Composited Face", "Inverse affine warped + feathered into 720x1344")
    panel5 = add_panel_label(p5, "5. Stage C Final Real-ESRGAN Face", "Full 4x upscaled production result (2880x5376)")

    combined = np.hstack([panel1, panel2, panel3, panel4, panel5])
    subtext = "Trace of facial transformation: Aligned Crop -> Raw GFPGAN Inference -> 0.5 Blend -> Full Image Compositing -> 4x Super-Resolution"
    final_img = add_header(combined, "CLARITYBOOST PHASE 4 GATE 2 — GFPGAN RESTORATION STAGES & BLENDING AUDIT", subtext, height=95)
    cv2.imwrite(out_path, final_img)
    print(f"Saved: {out_path} ({os.path.getsize(out_path)} bytes)")

def generate_visual_04(orig_img, out_path):
    print("Generating 04_landmark_alignment_diagnostic.png...")
    # Diagram comparing Buggy (-82.7 deg) vs Corrected (+7.61 deg) alignment
    # Measured ML Kit landmarks on closeup_portrait.jpeg:
    # leftEye = (157.33, 465.49)
    # rightEye = (650.80, 476.46)
    # nose = (444.94, 588.06)
    # mouthLeft = (212.46, 926.87)
    # mouthRight = (614.72, 905.74)

    lms = {
        "leftEye": (157.33, 465.49),
        "rightEye": (650.80, 476.46),
        "nose": (444.94, 588.06),
        "mouthLeft": (212.46, 926.87),
        "mouthRight": (614.72, 905.74)
    }

    # Canonical GFPGAN destination template:
    dst = {
        "leftEye": (192.98, 239.94),
        "rightEye": (318.90, 239.94),
        "nose": (256.00, 314.01),
        "mouthLeft": (201.54, 391.46),
        "mouthRight": (313.43, 391.46)
    }

    # Panel A: Original Image with plotted landmarks
    disp_w = 720
    disp_h = 1344
    p_orig = orig_img.copy()

    # Draw landmarks on p_orig
    colors = {
        "leftEye": (0, 255, 0),      # Green
        "rightEye": (255, 100, 0),   # Blue
        "nose": (0, 255, 255),       # Yellow
        "mouthLeft": (255, 0, 255),  # Magenta
        "mouthRight": (0, 165, 255)  # Orange
    }

    for name, pt in lms.items():
        x, y = int(round(pt[0])), int(round(pt[1]))
        cv2.circle(p_orig, (x, y), 12, colors[name], -1, cv2.LINE_AA)
        cv2.circle(p_orig, (x, y), 14, (255, 255, 255), 2, cv2.LINE_AA)
        cv2.putText(p_orig, f"{name} ({x},{y})", (x + 18, y + 6), cv2.FONT_HERSHEY_SIMPLEX, 0.65, (255, 255, 255), 2, cv2.LINE_AA)

    # Eye inter-ocular line
    pt_le = (int(round(lms["leftEye"][0])), int(round(lms["leftEye"][1])))
    pt_re = (int(round(lms["rightEye"][0])), int(round(lms["rightEye"][1])))
    cv2.line(p_orig, pt_le, pt_re, (0, 255, 0), 3, cv2.LINE_AA)

    panel_a = add_panel_label(p_orig, "A. ML Kit Measured Facial Landmarks", "Native 720x1344 | minFaceSize=0.05f | Accurate Mode", height=70)

    # Panel B: Buggy Crop (-82.71 deg sideways)
    src_buggy = np.array([
        [lms["rightEye"][0], lms["rightEye"][1]],
        [lms["leftEye"][0], lms["leftEye"][1]],
        [lms["nose"][0], lms["nose"][1]],
        [lms["mouthRight"][0], lms["mouthRight"][1]],
        [lms["mouthLeft"][0], lms["mouthLeft"][1]]
    ], dtype=np.float32)

    dst_arr = np.array([
        [dst["leftEye"][0], dst["leftEye"][1]],
        [dst["rightEye"][0], dst["rightEye"][1]],
        [dst["nose"][0], dst["nose"][1]],
        [dst["mouthLeft"][0], dst["mouthLeft"][1]],
        [dst["mouthRight"][0], dst["mouthRight"][1]]
    ], dtype=np.float32)

    aff_buggy, _ = cv2.estimateAffinePartial2D(src_buggy, dst_arr)
    crop_buggy = cv2.warpAffine(orig_img, aff_buggy, (512, 512))
    crop_buggy_large = cv2.resize(crop_buggy, (disp_w, disp_w), interpolation=cv2.INTER_AREA)

    # Create info canvas for buggy
    info_buggy = np.full((disp_h - disp_w, disp_w, 3), (25, 25, 30), dtype=np.uint8)
    cv2.putText(info_buggy, "DEFECT: Inverted Left/Right Mapping", (20, 50), cv2.FONT_HERSHEY_DUPLEX, 0.75, (0, 0, 255), 2, cv2.LINE_AA)
    cv2.putText(info_buggy, "src[0] = rightEye -> dst[0] = TemplateLeft (x=192.98)", (20, 95), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (220, 220, 220), 1, cv2.LINE_AA)
    cv2.putText(info_buggy, "src[1] = leftEye  -> dst[1] = TemplateRight (x=318.90)", (20, 130), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (220, 220, 220), 1, cv2.LINE_AA)
    cv2.putText(info_buggy, "Resulting Rotation: -82.71 degrees (Sideways)", (20, 180), cv2.FONT_HERSHEY_DUPLEX, 0.7, (0, 165, 255), 2, cv2.LINE_AA)
    cv2.putText(info_buggy, "Outcome: Complete facial destruction upon warp", (20, 225), cv2.FONT_HERSHEY_SIMPLEX, 0.6, (180, 180, 220), 1, cv2.LINE_AA)

    p_buggy = np.vstack([crop_buggy_large, info_buggy])
    panel_b = add_panel_label(p_buggy, "B. Pre-Gate 2 Buggy Alignment Crop", "512x512 Crop | Rotation: -82.71 deg (Sideways)", height=70)

    # Panel C: Corrected Upright Crop (+7.61 deg)
    src_corr = np.array([
        [lms["leftEye"][0], lms["leftEye"][1]],
        [lms["rightEye"][0], lms["rightEye"][1]],
        [lms["nose"][0], lms["nose"][1]],
        [lms["mouthLeft"][0], lms["mouthLeft"][1]],
        [lms["mouthRight"][0], lms["mouthRight"][1]]
    ], dtype=np.float32)

    aff_corr, _ = cv2.estimateAffinePartial2D(src_corr, dst_arr)
    crop_corr = cv2.warpAffine(orig_img, aff_corr, (512, 512))
    
    # Overlay destination template points on crop_corr
    crop_corr_annotated = crop_corr.copy()
    for name, pt in dst.items():
        x, y = int(round(pt[0])), int(round(pt[1]))
        cv2.circle(crop_corr_annotated, (x, y), 8, colors[name], -1, cv2.LINE_AA)
        cv2.circle(crop_corr_annotated, (x, y), 10, (255, 255, 255), 2, cv2.LINE_AA)
    cv2.line(crop_corr_annotated, (int(round(dst["leftEye"][0])), int(round(dst["leftEye"][1]))),
             (int(round(dst["rightEye"][0])), int(round(dst["rightEye"][1]))), (0, 255, 0), 2, cv2.LINE_AA)

    crop_corr_large = cv2.resize(crop_corr_annotated, (disp_w, disp_w), interpolation=cv2.INTER_AREA)

    # Create info canvas for correct
    info_corr = np.full((disp_h - disp_w, disp_w, 3), (25, 25, 30), dtype=np.uint8)
    cv2.putText(info_corr, "CORRECTION: Canonical 5-Point Mapping", (20, 50), cv2.FONT_HERSHEY_DUPLEX, 0.75, (0, 255, 0), 2, cv2.LINE_AA)
    cv2.putText(info_corr, "src[0] = leftEye  -> dst[0] = TemplateLeft (x=192.98)", (20, 95), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (220, 220, 220), 1, cv2.LINE_AA)
    cv2.putText(info_corr, "src[1] = rightEye -> dst[1] = TemplateRight (x=318.90)", (20, 130), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (220, 220, 220), 1, cv2.LINE_AA)
    cv2.putText(info_corr, "Resulting Rotation: +7.61 degrees (Upright)", (20, 180), cv2.FONT_HERSHEY_DUPLEX, 0.7, (0, 255, 0), 2, cv2.LINE_AA)
    cv2.putText(info_corr, "Outcome: Perfect alignment with GFPGAN canonical priors", (20, 225), cv2.FONT_HERSHEY_SIMPLEX, 0.6, (180, 255, 180), 1, cv2.LINE_AA)

    p_corr = np.vstack([crop_corr_large, info_corr])
    panel_c = add_panel_label(p_corr, "C. Gate 2 Corrected Alignment Crop", "512x512 Crop | Rotation: +7.61 deg (Upright)", height=70)

    combined = np.hstack([panel_a, panel_b, panel_c])
    subtext = "Landmark correspondence audit: Resolving the 90-degree inversion defect and restoring canonical GFPGAN face priors"
    final_img = add_header(combined, "CLARITYBOOST PHASE 4 GATE 2 — LANDMARK ALIGNMENT & POSE CORRECTION DIAGNOSTIC", subtext, height=95)
    cv2.imwrite(out_path, final_img)
    print(f"Saved: {out_path} ({os.path.getsize(out_path)} bytes)")

def main():
    out_dir = r"validation_android_runtime\phase4_gate2_visual_review"
    os.makedirs(out_dir, exist_ok=True)

    orig_path = r"test_inputs\closeup_portrait.jpeg"
    py_full_path = r"test_outputs\01_closeup_portrait.png"
    p3c_path = r"validation_android_runtime\phase3c_run_20261011_closeup_portrait\enhanced_ac27ab8f-0f1e-4500-8da1-2cbf4590de89.jpg"
    and_full_path = r"validation_android_runtime\phase4_gate2_run\enhanced_6bca1e9d-a6e8-48a7-a6a3-668b6cc37293.jpg"

    gate1_aligned_path = r"validation_android_runtime\phase4_gate1_raw\02_proposed_aligned_face_crop.png"
    gate1_raw_path = r"validation_android_runtime\phase4_gate1_raw\03_gfpgan_restored_raw_crop.png"
    gate1_blended_path = r"validation_android_runtime\phase4_gate1_raw\04_gfpgan_restored_blended_crop.png"
    stage_b_path = r"validation_android_runtime\stage_b_production_restored.png"

    print("Loading images...")
    orig_img = cv2.imread(orig_path)
    py_full = cv2.imread(py_full_path)
    p3c_img = cv2.imread(p3c_path)
    and_full = cv2.imread(and_full_path)

    gate1_aligned = cv2.imread(gate1_aligned_path)
    gate1_raw = cv2.imread(gate1_raw_path)
    gate1_blended = cv2.imread(gate1_blended_path)
    stage_b_img = cv2.imread(stage_b_path)

    # 1. Compute Full Image Parity Metrics (Python Reference vs Android Gate 2 Output)
    print("\n=== COMPUTING FULL IMAGE METRICS (Python Full vs Android Gate 2) ===")
    metrics_full = compute_metrics(py_full, and_full)
    for k, v in metrics_full.items():
        print(f"  {k}: {v}")

    # 2. Compute Face Region Parity Metrics ([1520:3920, 480:2480])
    print("\n=== COMPUTING FACE REGION METRICS (Python Full Face vs Android Gate 2 Face) ===")
    py_face = py_full[1520:3920, 480:2480]
    and_face = and_full[1520:3920, 480:2480]
    metrics_face = compute_metrics(py_face, and_face)
    for k, v in metrics_face.items():
        print(f"  {k}: {v}")

    # 3. Compute Phase 3C vs Python Full Baseline Metrics for comparison
    print("\n=== COMPUTING PHASE 3C BASELINE METRICS (Python Full vs Historical Phase 3C) ===")
    metrics_p3c_full = compute_metrics(py_full, p3c_img)
    for k, v in metrics_p3c_full.items():
        print(f"  {k}: {v}")
    
    p3c_face = p3c_img[1520:3920, 480:2480]
    metrics_p3c_face = compute_metrics(py_face, p3c_face)
    print("\n=== COMPUTING PHASE 3C BASELINE FACE METRICS ===")
    for k, v in metrics_p3c_face.items():
        print(f"  {k}: {v}")

    # Save quantitative metrics to JSON
    metrics_summary = {
        "full_image": {
            "python_vs_android_gate2": metrics_full,
            "python_vs_historical_phase3c": metrics_p3c_full
        },
        "face_region": {
            "python_vs_android_gate2": metrics_face,
            "python_vs_historical_phase3c": metrics_p3c_face
        }
    }
    metrics_json_path = os.path.join(out_dir, "gate2_quantitative_metrics.json")
    with open(metrics_json_path, "w") as f:
        json.dump(metrics_summary, f, indent=2)
    print(f"\nWrote quantitative metrics to {metrics_json_path}")

    # Generate 4 Visual Review Panels
    v1_path = os.path.join(out_dir, "01_python_vs_android_full.png")
    v2_path = os.path.join(out_dir, "02_face_detail_comparison.png")
    v3_path = os.path.join(out_dir, "03_gfpgan_restoration_comparison.png")
    v4_path = os.path.join(out_dir, "04_landmark_alignment_diagnostic.png")

    generate_visual_01(py_full, and_full, v1_path, metrics_full)
    generate_visual_02(orig_img, p3c_img, py_full, and_full, v2_path, metrics_face)
    generate_visual_03(gate1_aligned, gate1_raw, gate1_blended, stage_b_img, and_full, v3_path)
    generate_visual_04(orig_img, v4_path)

    print("\n=== ALL 4 VISUAL REVIEW PANELS GENERATED SUCCESSFULLY ===")

if __name__ == "__main__":
    main()
