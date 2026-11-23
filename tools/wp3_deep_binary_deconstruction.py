import os
import sys
import zipfile
import re
import struct

def search_strings_in_bytes(data, min_len=4):
    result = []
    current = []
    for b in data:
        if 32 <= b <= 126:
            current.append(chr(b))
        else:
            if len(current) >= min_len:
                result.append("".join(current))
            current = []
    if len(current) >= min_len:
        result.append("".join(current))
    return result

def analyze_remini_dex():
    root = r"C:\ClarityBoost_AIStudio\competitors\Remini\base.apk"
    print("\n==========================================")
    print("1. REMINI DEEP DEX & NETWORK ENDPOINT AUDIT")
    print("==========================================")
    if not os.path.exists(root):
        print("Remini base.apk not found")
        return
    
    with zipfile.ZipFile(root, 'r') as z:
        dex_files = [f for f in z.namelist() if f.endswith('.dex')]
        print(f"Total DEX files in Remini: {len(dex_files)}")
        
        endpoint_patterns = [
            re.compile(r'https?://[a-zA-Z0-9_\-\./]+remini[a-zA-Z0-9_\-\./]*', re.IGNORECASE),
            re.compile(r'https?://[a-zA-Z0-9_\-\./]+bendingspoons[a-zA-Z0-9_\-\./]*', re.IGNORECASE),
            re.compile(r'https?://[a-zA-Z0-9_\-\./]+s3[a-zA-Z0-9_\-\./]*', re.IGNORECASE),
            re.compile(r'/v[0-9]/[a-zA-Z0-9_\-/]+')
        ]
        
        found_endpoints = set()
        task_types = set()
        
        for dex_name in dex_files:
            dex_data = z.read(dex_name)
            strings = search_strings_in_bytes(dex_data, min_len=5)
            for s in strings:
                for p in endpoint_patterns:
                    matches = p.findall(s)
                    for m in matches:
                        if len(m) < 100:
                            found_endpoints.add(m)
                if any(k in s.lower() for k in ['enhance_task', 'restoration_task', 'task_type', 'face_enhance', 'codeformer', 'gfpgan']):
                    if len(s) < 80:
                        task_types.add(s)
                        
        print("\n--- Discovered Remini API Endpoints ---")
        for ep in sorted(list(found_endpoints))[:30]:
            print(f"  {ep}")
            
        print("\n--- Discovered Remini Task / Enhancement Signatures ---")
        for t in sorted(list(task_types))[:25]:
            print(f"  {t}")

def analyze_hypic_models():
    root = r"C:\ClarityBoost_AIStudio\competitors\Hypic\base.apk"
    print("\n==========================================")
    print("2. HYPIC BYTENN MODEL INTERNAL FORMAT AUDIT")
    print("==========================================")
    if not os.path.exists(root):
        print("Hypic base.apk not found")
        return
        
    with zipfile.ZipFile(root, 'r') as z:
        models = [f for f in z.namelist() if f.startswith('assets/model/') and f.endswith('.model')]
        print(f"Total .model files in Hypic: {len(models)}")
        
        sample_models = [
            'assets/model/hdrnetmodel/tt_hdrnet_tonepic_v3.0.model',
            'assets/model/facebeautifymodel/tt_facebeautify_v2.0.model',
            'assets/model/facefitting/tt_facefitting1256_v2.0.model',
            'assets/model/scenerecognitionmodel/tt_c1_small_v8.0.model'
        ]
        
        for m in sample_models:
            if m in z.namelist():
                data = z.read(m)
                magic = data[:16]
                hex_magic = " ".join(f"{b:02X}" for b in magic)
                strings = search_strings_in_bytes(data, min_len=4)
                
                # Filter for layer names, ops, tensor names
                tensor_names = [s for s in strings if any(k in s.lower() for k in ['conv', 'relu', 'input', 'output', 'batchnorm', 'weight', 'bias', 'data', 'fc', 'sigmoid', 'gemm', 'norm', 'pool', 'concat']) and len(s) < 40]
                
                print(f"\nModel: {os.path.basename(m)} ({len(data):,} bytes)")
                print(f"  Magic Bytes: {hex_magic}")
                print(f"  Discovered Tensor / Layer Indicators ({len(tensor_names)} found):")
                for tn in tensor_names[:10]:
                    print(f"    - {tn}")

def analyze_vmake_models():
    root = r"C:\ClarityBoost_AIStudio\competitors\VMake\base.apk"
    print("\n==========================================")
    print("3. VMAKE MEITU MANIS MODEL FORMAT AUDIT")
    print("==========================================")
    if not os.path.exists(root):
        print("VMake base.apk not found")
        return
        
    with zipfile.ZipFile(root, 'r') as z:
        models = [f for f in z.namelist() if f.startswith('assets/MTAiModel/') and f.endswith('.bin')]
        print(f"Total .bin models in VMake: {len(models)}")
        
        sample_models = [
            'assets/MTAiModel/FaceDetectModel/mtface_3d.bin',
            'assets/MTAiModel/FaceDetectModel/mtface_refine_eyes.bin',
            'assets/MTAiModel/FaceDetectModel/mtface_refine_mouth.bin',
            'assets/MTAiModel/FaceDetectModel/mtface_fa_heavy.bin'
        ]
        
        for m in sample_models:
            if m in z.namelist():
                data = z.read(m)
                magic = data[:16]
                hex_magic = " ".join(f"{b:02X}" for b in magic)
                strings = search_strings_in_bytes(data, min_len=4)
                mesh_strings = [s for s in strings if any(k in s.lower() for k in ['mesh', 'vertex', 'landmark', 'point', 'tensor', 'layer', 'conv', 'eye', 'mouth', 'lip', 'iris', 'weight', 'shape', 'node']) and len(s) < 40]
                
                print(f"\nModel: {os.path.basename(m)} ({len(data):,} bytes)")
                print(f"  Magic Bytes: {hex_magic}")
                print(f"  Discovered Feature Identifiers ({len(mesh_strings)} found):")
                for ms in mesh_strings[:10]:
                    print(f"    - {ms}")

def analyze_capcut_windows_models():
    root = r"C:\ClarityBoost_AIStudio\competitors\CapCut_Windows"
    installed_dir = os.path.expandvars(r"%LOCALAPPDATA%\CapCut\Apps\9.8.0.4213")
    print("\n==========================================")
    print("4. CAPCUT WINDOWS MODEL & NPU RUNTIME AUDIT")
    print("==========================================")
    
    models_dir = os.path.join(installed_dir, "Resources", "models")
    if not os.path.exists(models_dir):
        print(f"Models directory not found at: {models_dir}")
        return
        
    sample_files = [
        os.path.join(models_dir, "noise_reduction", "nn_denoise.bytenn"),
        os.path.join(models_dir, "skinunified_v1.0_size1.bytenn"),
        os.path.join(models_dir, "bingo_facegan_model", "female_gan_v3.0.model"),
        os.path.join(models_dir, "tt_interactive_matting", "tt_interactive_matting_v1.0.model")
    ]
    
    for fpath in sample_files:
        if os.path.exists(fpath):
            file_size = os.path.getsize(fpath)
            with open(fpath, "rb") as f:
                data = f.read(65536)
            magic = data[:16]
            hex_magic = " ".join(f"{b:02X}" for b in magic)
            strings = search_strings_in_bytes(data, min_len=4)
            tech_strings = [s for s in strings if any(k in s.lower() for k in ['bytenn', 'openvino', 'conv', 'layer', 'input', 'output', 'denoise', 'skin', 'matting', 'gan', 'tensor']) and len(s) < 45]
            
            print(f"\nModel: {os.path.basename(fpath)} ({file_size:,} bytes)")
            print(f"  Header Magic: {hex_magic}")
            print(f"  Header Strings ({len(tech_strings)} found):")
            for ts in tech_strings[:10]:
                print(f"    - {ts}")

def main():
    analyze_remini_dex()
    analyze_hypic_models()
    analyze_vmake_models()
    analyze_capcut_windows_models()

if __name__ == "__main__":
    main()
