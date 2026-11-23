import os
import sys
import zipfile
import json
import hashlib
import re

def compute_sha256(filepath):
    if not os.path.exists(filepath):
        return "FILE_NOT_FOUND"
    h = hashlib.sha256()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest().upper()

def inspect_apk(apk_path, name):
    print(f"\n==========================================")
    print(f"INSPECTING APK: {name} ({os.path.basename(apk_path)})")
    print(f"==========================================")
    if not os.path.exists(apk_path):
        print(f"File not found: {apk_path}")
        return None
    
    file_size = os.path.getsize(apk_path)
    sha256 = compute_sha256(apk_path)
    
    with zipfile.ZipFile(apk_path, 'r') as z:
        namelist = z.namelist()
        
        # Native libraries
        native_libs = [f for f in namelist if f.startswith('lib/')]
        arm64_libs = [f for f in native_libs if 'arm64-v8a' in f]
        
        # Assets & Models
        assets = [f for f in namelist if f.startswith('assets/')]
        model_candidates = [
            f for f in assets 
            if any(ext in f.lower() for ext in ['.onnx', '.tflite', '.bin', '.param', '.mnn', '.bytenn', '.model', '.pb', '.pt', '.pth', '.caffemodel', '.engine', '.dat', '.json', '.xml'])
            and not f.endswith('.json') or ('model' in f.lower() or 'weight' in f.lower() or 'net' in f.lower() or 'face' in f.lower() or 'sr' in f.lower() or 'retouch' in f.lower())
        ]
        
        # Specific model extensions
        raw_models = [
            f for f in namelist 
            if any(f.lower().endswith(ext) for ext in ['.onnx', '.tflite', '.bin', '.mnn', '.bytenn', '.model', '.pb', '.pt', '.pth', '.weights'])
        ]
        
        # Signatures
        sig_files = [f for f in namelist if f.startswith('META-INF/') and any(f.endswith(ext) for ext in ['.RSA', '.DSA', '.EC', '.SF', 'MANIFEST.MF'])]
        
        print(f"Size: {file_size:,} bytes ({file_size / (1024*1024):.2f} MB)")
        print(f"SHA256: {sha256}")
        print(f"Total entries: {len(namelist):,}")
        print(f"Native libs total: {len(native_libs)}, arm64-v8a: {len(arm64_libs)}")
        print(f"Raw model files found: {len(raw_models)}")
        
        if arm64_libs:
            print("\n--- Top Native Libs (arm64-v8a) ---")
            for lib in arm64_libs[:25]:
                info = z.getinfo(lib)
                print(f"  {os.path.basename(lib)} ({info.file_size:,} bytes)")
            if len(arm64_libs) > 25:
                print(f"  ... and {len(arm64_libs) - 25} more libraries.")

        if raw_models:
            print("\n--- Bundled Model Files ---")
            for m in raw_models[:30]:
                info = z.getinfo(m)
                print(f"  {m} ({info.file_size:,} bytes)")
            if len(raw_models) > 30:
                print(f"  ... and {len(raw_models) - 30} more model files.")
                
        return {
            "name": name,
            "file": os.path.basename(apk_path),
            "size_bytes": file_size,
            "sha256": sha256,
            "native_libs": [os.path.basename(f) for f in arm64_libs],
            "models": [{"path": m, "size": z.getinfo(m).file_size} for m in raw_models],
            "sig_files": sig_files
        }

def main():
    root = r"C:\ClarityBoost_AIStudio"
    results = {}
    
    # 1. Remini
    remini_base = os.path.join(root, "competitors", "Remini", "base.apk")
    remini_split = os.path.join(root, "competitors", "Remini", "split_config.arm64_v8a.apk")
    results["remini_base"] = inspect_apk(remini_base, "Remini Base")
    results["remini_arm64"] = inspect_apk(remini_split, "Remini ARM64 Split")
    
    # 2. Hypic
    hypic_base = os.path.join(root, "competitors", "Hypic", "base.apk")
    results["hypic_base"] = inspect_apk(hypic_base, "Hypic Base")
    
    # 3. VMake
    vmake_base = os.path.join(root, "competitors", "VMake", "base.apk")
    vmake_split = os.path.join(root, "competitors", "VMake", "split_config.arm64_v8a.apk")
    results["vmake_base"] = inspect_apk(vmake_base, "VMake Base")
    results["vmake_arm64"] = inspect_apk(vmake_split, "VMake ARM64 Split")
    
    out_json = os.path.join(root, "competitors", "wp3_apk_deep_inspection.json")
    with open(out_json, "w") as f:
        json.dump(results, f, indent=2)
    print(f"\nDetailed JSON written to: {out_json}")

if __name__ == "__main__":
    main()
