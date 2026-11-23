"""
CLARITYBOOST AI STUDIO — WP3 DEEP COMPETITOR REVERSE ENGINEERING TOOLCHAIN
Audited, enhanced, and verified to inspect:
  1. Hypic (com.xt.retouchoversea)
  2. Remini (com.bigwinepot.nwdn.international)
  3. VMake (com.starii.kapkap)
  4. CapCut Windows (9.8.0.4213)

Features:
- Full recursive scan across all splits (base, arm64, en, xhdpi)
- Binary AXML manifest parsing (package, version, SDKs, permissions, components)
- Android APK Signing Block (v2/v3) X.509 certificate parser and SHA-256 fingerprint extraction
- Native library inventory categorized by ABI with exact byte sizes
- Model inventory across ByteNN, Meitu Manis (.bin), OpenVINO (xml/bin), ONNX, TFLite, MNN
- CapCut Windows desktop engine inventory (ByteNN, OpenVINO, NPU plugin, models)
- Structured outputs: JSON + CSV exports
- Safe read-only operations with error handling
"""

import os
import sys
import zipfile
import struct
import hashlib
import json
import csv
from datetime import datetime, timezone
from cryptography import x509

def compute_sha256(filepath):
    if not os.path.exists(filepath):
        return "FILE_NOT_FOUND"
    h = hashlib.sha256()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest().upper()

def parse_axml(data):
    """Parses binary AndroidManifest.xml string pool and tags."""
    if len(data) < 8:
        return {"error": "AXML data too small"}
    magic, file_size = struct.unpack('<II', data[:8])
    if magic != 0x00080003:
        return {"error": f"Invalid AXML magic: {hex(magic)}"}
    
    pos = 8
    chunk_type, chunk_size = struct.unpack('<II', data[pos:pos+8])
    if chunk_type != 0x001C0001:
        return {"error": "Expected string pool chunk"}
    
    sp_data = data[pos:pos+chunk_size]
    string_count, style_count, flags, strings_start, styles_start = struct.unpack('<IIIII', sp_data[8:28])
    offsets = [struct.unpack('<I', sp_data[28+i*4:32+i*4])[0] for i in range(string_count)]
    is_utf8 = bool(flags & (1 << 8))
    strings = []
    base = strings_start
    for off in offsets:
        cur = base + off
        if cur >= len(sp_data):
            strings.append("")
            continue
        if is_utf8:
            u16len = sp_data[cur]
            cur += 1
            if u16len & 0x80: cur += 1
            u8len = sp_data[cur]
            cur += 1
            if u8len & 0x80: cur += 1
            s = sp_data[cur:cur+u8len].decode('utf-8', errors='ignore')
        else:
            if cur + 2 > len(sp_data):
                strings.append("")
                continue
            u16len = struct.unpack('<H', sp_data[cur:cur+2])[0]
            cur += 2
            if u16len & 0x8000: cur += 2
            s = sp_data[cur:cur+u16len*2].decode('utf-16le', errors='ignore')
        strings.append(s)
    
    cur = 8 + chunk_size
    if cur + 8 <= len(data):
        res_type, res_size = struct.unpack('<II', data[cur:cur+8])
        if res_type == 0x00080180:
            cur += res_size
    
    manifest_attrs = {}
    uses_sdk = {}
    permissions = []
    activities = []
    services = []
    receivers = []
    providers = []
    application_info = {}
    
    while cur + 8 <= len(data):
        c_type, c_size = struct.unpack('<II', data[cur:cur+8])
        if c_size == 0:
            break
        if c_type == 0x00100102: # START_TAG
            if cur + 36 <= len(data):
                line_num, comment_idx, ns_idx, name_idx, attr_start, attr_size, attr_count, id_idx, class_idx, style_idx = struct.unpack('<IIIIHHHHHH', data[cur+8:cur+36])
                tag_name = strings[name_idx] if name_idx < len(strings) else 'unknown'
                attrs = {}
                a_cur = cur + 36
                for _ in range(attr_count):
                    if a_cur + 20 <= len(data):
                        a_ns, a_name, a_val_str, a_type, a_data = struct.unpack('<IIIII', data[a_cur:a_cur+20])
                        a_name_str = strings[a_name] if a_name < len(strings) else str(a_name)
                        val = strings[a_val_str] if (a_val_str < len(strings) and a_val_str != 0xFFFFFFFF) else a_data
                        attrs[a_name_str] = val
                        a_cur += 20
                if tag_name == 'manifest':
                    manifest_attrs = attrs
                elif tag_name == 'uses-sdk':
                    uses_sdk = attrs
                elif tag_name == 'uses-permission':
                    if 'name' in attrs:
                        permissions.append(attrs['name'])
                elif tag_name == 'activity':
                    if 'name' in attrs:
                        activities.append(attrs['name'])
                elif tag_name == 'service':
                    if 'name' in attrs:
                        services.append(attrs['name'])
                elif tag_name == 'receiver':
                    if 'name' in attrs:
                        receivers.append(attrs['name'])
                elif tag_name == 'provider':
                    if 'name' in attrs:
                        providers.append(attrs['name'])
                elif tag_name == 'application':
                    application_info = attrs
        cur += c_size

    return {
        "package": manifest_attrs.get("package", "UNKNOWN"),
        "versionCode": manifest_attrs.get("versionCode", "UNKNOWN"),
        "versionName": manifest_attrs.get("versionName", "UNKNOWN"),
        "compileSdkVersion": manifest_attrs.get("compileSdkVersion", "UNKNOWN"),
        "minSdkVersion": uses_sdk.get("minSdkVersion", "UNKNOWN"),
        "targetSdkVersion": uses_sdk.get("targetSdkVersion", "UNKNOWN"),
        "application_name": application_info.get("name", "UNKNOWN"),
        "permissions_count": len(permissions),
        "permissions": permissions,
        "activities_count": len(activities),
        "services_count": len(services),
        "receivers_count": len(receivers),
        "providers_count": len(providers)
    }

def extract_apk_signing_certs(apk_path):
    """Extracts APK Signing Block v2/v3 X.509 certificates and computes SHA256 fingerprints."""
    try:
        with open(apk_path, 'rb') as f:
            f.seek(0, 2)
            file_size = f.tell()
            search_len = min(file_size, 65535 + 22)
            f.seek(file_size - search_len)
            buf = f.read(search_len)
            eocd_idx = buf.rfind(b'\x50\x4b\x05\x06')
            if eocd_idx == -1:
                return {"schemes": [], "certs": [], "error": "No ZIP EOCD record"}
            eocd_pos = file_size - search_len + eocd_idx
            f.seek(eocd_pos + 16)
            cd_offset = struct.unpack('<I', f.read(4))[0]
            
            f.seek(cd_offset - 16)
            magic = f.read(16)
            if magic != b'APK Sig Block 42':
                return {"schemes": ["v1_only"], "certs": [], "note": "No APK Sig Block (v1 JAR only)"}
            
            f.seek(cd_offset - 24)
            block_size = struct.unpack('<Q', f.read(8))[0]
            block_start = cd_offset - 8 - block_size
            f.seek(block_start + 8)
            pairs_data = f.read(block_size - 32)
            
            offset = 0
            schemes = []
            certs = []
            while offset + 12 <= len(pairs_data):
                pair_len, pair_id = struct.unpack('<QI', pairs_data[offset:offset+12])
                pair_val = pairs_data[offset+12:offset+8+pair_len]
                offset += 8 + pair_len
                if pair_id in [0x7109871a, 0xf05368c0, 0x1b93ad61]:
                    scheme_name = 'v2' if pair_id == 0x7109871a else ('v3' if pair_id == 0xf05368c0 else 'v3.1')
                    schemes.append(scheme_name)
                    signers_len = struct.unpack('<I', pair_val[:4])[0]
                    spos = 4
                    while spos + 4 <= len(pair_val):
                        signer_len = struct.unpack('<I', pair_val[spos:spos+4])[0]
                        spos += 4
                        signer_bytes = pair_val[spos:spos+signer_len]
                        spos += signer_len
                        # Parse signed_data
                        sd_len = struct.unpack('<I', signer_bytes[:4])[0]
                        sd = signer_bytes[4:4+sd_len]
                        d_len = struct.unpack('<I', sd[:4])[0]
                        c_pos = 4 + d_len
                        c_seq_len = struct.unpack('<I', sd[c_pos:c_pos+4])[0]
                        c_pos += 4
                        c_end = c_pos + c_seq_len
                        while c_pos + 4 <= c_end:
                            cert_len = struct.unpack('<I', sd[c_pos:c_pos+4])[0]
                            c_pos += 4
                            cert_der = sd[c_pos:c_pos+cert_len]
                            c_pos += cert_len
                            cert = x509.load_der_x509_certificate(cert_der)
                            fp = hashlib.sha256(cert_der).hexdigest().upper()
                            certs.append({
                                "scheme": scheme_name,
                                "subject": cert.subject.rfc4514_string(),
                                "issuer": cert.issuer.rfc4514_string(),
                                "sha256": fp,
                                "serial": hex(cert.serial_number),
                                "not_before": cert.not_valid_before_utc.isoformat(),
                                "not_after": cert.not_valid_after_utc.isoformat()
                            })
            return {"schemes": list(set(schemes)), "certs": certs}
    except Exception as e:
        return {"schemes": [], "certs": [], "error": str(e)}

def inspect_single_apk(apk_path, competitor_name, split_type):
    """Deep inspects an APK archive: native libs, models, manifest, signatures."""
    if not os.path.exists(apk_path):
        return None
    
    file_size = os.path.getsize(apk_path)
    sha256 = compute_sha256(apk_path)
    
    manifest_info = {}
    native_libs_by_abi = {}
    models = []
    total_entries = 0
    dex_entries = []
    
    with zipfile.ZipFile(apk_path, 'r') as z:
        namelist = z.namelist()
        total_entries = len(namelist)
        
        # Manifest
        if "AndroidManifest.xml" in namelist:
            try:
                manifest_info = parse_axml(z.read("AndroidManifest.xml"))
            except Exception as e:
                manifest_info = {"error": str(e)}
                
        # DEX files
        dex_entries = [f for f in namelist if f.endswith('.dex')]
        
        # Native libraries
        for name in namelist:
            if name.startswith('lib/') and name.endswith('.so'):
                parts = name.split('/')
                if len(parts) >= 3:
                    abi = parts[1]
                    lib_name = parts[2]
                    info = z.getinfo(name)
                    if abi not in native_libs_by_abi:
                        native_libs_by_abi[abi] = []
                    native_libs_by_abi[abi].append({
                        "name": lib_name,
                        "size": info.file_size,
                        "path": name
                    })
                    
        # Models and neural assets
        model_extensions = ('.onnx', '.tflite', '.bin', '.mnn', '.bytenn', '.model', '.pb', '.pt', '.pth', '.weights', '.caffemodel', '.engine', '.param')
        for name in namelist:
            lower = name.lower()
            if any(lower.endswith(ext) for ext in model_extensions) or ('assets/model' in lower or 'assets/ai' in lower or 'assets/nn' in lower):
                # Filter out obvious non-models like json strings if misclassified
                if lower.endswith('.json') and not ('model' in lower or 'graph' in lower):
                    continue
                info = z.getinfo(name)
                # Read first 16 bytes for magic
                magic_hex = ""
                try:
                    with z.open(name) as mf:
                        head = mf.read(16)
                        magic_hex = head.hex()
                except Exception:
                    pass
                
                # Classify model format
                fmt = "Unknown"
                if lower.endswith('.onnx'): fmt = "ONNX"
                elif lower.endswith('.tflite'): fmt = "TFLite"
                elif lower.endswith('.mnn'): fmt = "MNN"
                elif lower.endswith('.bytenn') or 'bytenn' in lower: fmt = "ByteNN"
                elif lower.endswith('.bin') and magic_hex.startswith("7ae21b7f"): fmt = "Meitu Manis (.bin)"
                elif lower.endswith('.model') and magic_hex.startswith("00151117"): fmt = "ByteDance ByteNN Graph (.model)"
                elif lower.endswith('.bin'): fmt = "Raw Binary / Weights"
                elif lower.endswith('.pb'): fmt = "TensorFlow Protobuf"
                elif lower.endswith('.param'): fmt = "NCNN Param"
                
                models.append({
                    "path": name,
                    "filename": os.path.basename(name),
                    "size_bytes": info.file_size,
                    "format": fmt,
                    "magic_hex": magic_hex
                })
                
    # Signature block
    sig_info = extract_apk_signing_certs(apk_path)
    
    return {
        "competitor": competitor_name,
        "split_type": split_type,
        "filename": os.path.basename(apk_path),
        "filepath": apk_path,
        "size_bytes": file_size,
        "sha256": sha256,
        "total_zip_entries": total_entries,
        "dex_count": len(dex_entries),
        "dex_files": dex_entries,
        "manifest": manifest_info,
        "native_libs": native_libs_by_abi,
        "models": models,
        "signatures": sig_info
    }

def inspect_capcut_windows(app_dir):
    """Deep inspects CapCut Windows 9.8.0.4213 installed under %LOCALAPPDATA%."""
    if not os.path.exists(app_dir):
        return {"error": f"CapCut Windows directory not found: {app_dir}"}
    
    dlls = []
    exes = []
    models = []
    total_size = 0
    total_files = 0
    
    for root, dirs, files in os.walk(app_dir):
        for f in files:
            full_path = os.path.join(root, f)
            total_files += 1
            try:
                sz = os.path.getsize(full_path)
                total_size += sz
                lower = f.lower()
                rel_path = os.path.relpath(full_path, app_dir)
                
                if lower.endswith('.dll'):
                    dlls.append({"name": f, "rel_path": rel_path, "size_bytes": sz})
                elif lower.endswith('.exe'):
                    exes.append({"name": f, "rel_path": rel_path, "size_bytes": sz})
                elif any(lower.endswith(ext) for ext in ('.onnx', '.xml', '.bin', '.model', '.bytenn', '.pb', '.pt')) or 'model' in lower or 'weights' in lower:
                    # Model candidate
                    magic_hex = ""
                    try:
                        with open(full_path, "rb") as mf:
                            head = mf.read(16)
                            magic_hex = head.hex()
                    except Exception:
                        pass
                    
                    fmt = "Unknown"
                    if lower.endswith('.xml') and ('openvino' in rel_path.lower() or 'model' in rel_path.lower()): fmt = "OpenVINO IR XML"
                    elif lower.endswith('.bin') and ('openvino' in rel_path.lower() or 'model' in rel_path.lower()): fmt = "OpenVINO IR Weights (.bin)"
                    elif lower.endswith('.model') and magic_hex.startswith("424d0004"): fmt = "ByteDance ByteNN Model"
                    elif lower.endswith('.onnx'): fmt = "ONNX"
                    elif lower.endswith('.bytenn'): fmt = "ByteNN"
                    
                    models.append({
                        "name": f,
                        "rel_path": rel_path,
                        "size_bytes": sz,
                        "format": fmt,
                        "magic_hex": magic_hex
                    })
            except Exception:
                pass
                
    # Detect acceleration plugins
    has_openvino = any('openvino.dll' in d['name'].lower() for d in dlls)
    has_intel_npu = any('openvino_intel_npu_plugin.dll' in d['name'].lower() for d in dlls)
    has_bytenn = any('bytenn' in d['name'].lower() for d in dlls)
    has_nvjpeg = any('nvjpeg' in d['name'].lower() for d in dlls)
    has_bytebench = any('bytebench' in d['name'].lower() for d in dlls)
    
    return {
        "version": "9.8.0.4213",
        "install_path": app_dir,
        "total_files": total_files,
        "total_size_bytes": total_size,
        "dll_count": len(dlls),
        "exe_count": len(exes),
        "model_candidate_count": len(models),
        "runtimes": {
            "OpenVINO": has_openvino,
            "Intel_NPU_Plugin": has_intel_npu,
            "ByteNN": has_bytenn,
            "NVJPEG": has_nvjpeg,
            "ByteBench": has_bytebench
        },
        "dlls_sample": dlls[:40],
        "all_dlls": dlls,
        "all_exes": exes,
        "all_models": models
    }

def main():
    root_dir = r"C:\ClarityBoost_AIStudio"
    competitors_dir = os.path.join(root_dir, "competitors")
    local_appdata = os.environ.get("LOCALAPPDATA", r"C:\Users\Sudhindra Kumar\AppData\Local")
    capcut_app_dir = os.path.join(local_appdata, "CapCut", "Apps", "9.8.0.4213")
    
    print("=" * 70)
    print("CLARITYBOOST AI STUDIO — WP3 DEEP FOUR-COMPETITOR AUDIT")
    print(f"Timestamp: {datetime.now(timezone.utc).isoformat()}")
    print("=" * 70)
    
    results = {
        "audit_meta": {
            "tool": "tools/wp3_deep_competitor_analysis.py",
            "version": "2.0.0-audited",
            "timestamp": datetime.now(timezone.utc).isoformat(),
            "environment": "Windows 11 / Python 3.14 / Cryptography"
        },
        "android_targets": {},
        "windows_targets": {}
    }
    
    # 1. Hypic Android
    print("\n[1/4] Auditing Hypic Android (com.xt.retouchoversea)...")
    hypic_dir = os.path.join(competitors_dir, "Hypic")
    hypic_base = os.path.join(hypic_dir, "base.apk")
    hypic_res = inspect_single_apk(hypic_base, "Hypic", "base")
    if hypic_res:
        results["android_targets"]["Hypic"] = [hypic_res]
        print(f"  Base APK: {hypic_res['size_bytes']:,} bytes | SHA256: {hypic_res['sha256'][:16]}...")
        print(f"  Package: {hypic_res['manifest'].get('package')} v{hypic_res['manifest'].get('versionName')} (Code {hypic_res['manifest'].get('versionCode')})")
        print(f"  Signatures: {hypic_res['signatures']['schemes']} | Certs: {len(hypic_res['signatures']['certs'])}")
        print(f"  arm64-v8a native libs: {len(hypic_res['native_libs'].get('arm64-v8a', []))}")
        print(f"  Bundled models: {len(hypic_res['models'])}")
        
    # 2. Remini Android
    print("\n[2/4] Auditing Remini Android (com.bigwinepot.nwdn.international)...")
    remini_dir = os.path.join(competitors_dir, "Remini")
    remini_splits = [
        ("base", os.path.join(remini_dir, "base.apk")),
        ("split_config.arm64_v8a", os.path.join(remini_dir, "split_config.arm64_v8a.apk")),
        ("split_config.en", os.path.join(remini_dir, "split_config.en.apk")),
        ("split_config.xhdpi", os.path.join(remini_dir, "split_config.xhdpi.apk"))
    ]
    results["android_targets"]["Remini"] = []
    for s_name, s_path in remini_splits:
        s_res = inspect_single_apk(s_path, "Remini", s_name)
        if s_res:
            results["android_targets"]["Remini"].append(s_res)
            print(f"  Split [{s_name}]: {s_res['size_bytes']:,} bytes | SHA256: {s_res['sha256'][:16]}...")
            if s_name == "base":
                print(f"    Package: {s_res['manifest'].get('package')} v{s_res['manifest'].get('versionName')} (Code {s_res['manifest'].get('versionCode')})")
                print(f"    Signatures: {s_res['signatures']['schemes']} | Certs: {len(s_res['signatures']['certs'])}")
            if "arm64-v8a" in s_res["native_libs"]:
                print(f"    arm64-v8a native libs: {len(s_res['native_libs']['arm64-v8a'])}")
            if s_res["models"]:
                print(f"    Bundled models: {len(s_res['models'])}")

    # 3. VMake Android
    print("\n[3/4] Auditing VMake Android (com.starii.kapkap)...")
    vmake_dir = os.path.join(competitors_dir, "VMake")
    vmake_splits = [
        ("base", os.path.join(vmake_dir, "base.apk")),
        ("split_config.arm64_v8a", os.path.join(vmake_dir, "split_config.arm64_v8a.apk")),
        ("split_config.en", os.path.join(vmake_dir, "split_config.en.apk")),
        ("split_config.xhdpi", os.path.join(vmake_dir, "split_config.xhdpi.apk"))
    ]
    results["android_targets"]["VMake"] = []
    for s_name, s_path in vmake_splits:
        s_res = inspect_single_apk(s_path, "VMake", s_name)
        if s_res:
            results["android_targets"]["VMake"].append(s_res)
            print(f"  Split [{s_name}]: {s_res['size_bytes']:,} bytes | SHA256: {s_res['sha256'][:16]}...")
            if s_name == "base":
                print(f"    Package: {s_res['manifest'].get('package')} v{s_res['manifest'].get('versionName')} (Code {s_res['manifest'].get('versionCode')})")
                print(f"    Signatures: {s_res['signatures']['schemes']} | Certs: {len(s_res['signatures']['certs'])}")
            if "arm64-v8a" in s_res["native_libs"]:
                print(f"    arm64-v8a native libs: {len(s_res['native_libs']['arm64-v8a'])}")
            if s_res["models"]:
                print(f"    Bundled models: {len(s_res['models'])}")

    # 4. CapCut Windows
    print("\n[4/4] Auditing CapCut Windows (9.8.0.4213)...")
    capcut_res = inspect_capcut_windows(capcut_app_dir)
    results["windows_targets"]["CapCut_Windows"] = capcut_res
    if "error" not in capcut_res:
        print(f"  Installed dir: {capcut_res['install_path']}")
        print(f"  Total files: {capcut_res['total_files']:,} ({capcut_res['total_size_bytes'] / (1024*1024):.1f} MB)")
        print(f"  DLL count: {capcut_res['dll_count']} | EXE count: {capcut_res['exe_count']}")
        print(f"  Model candidates: {capcut_res['model_candidate_count']}")
        print(f"  Hardware Runtimes: {capcut_res['runtimes']}")
    else:
        print(f"  Error: {capcut_res['error']}")

    # Export JSON
    out_json = os.path.join(competitors_dir, "wp3_complete_competitor_audit.json")
    with open(out_json, "w", encoding="utf-8") as f:
        json.dump(results, f, indent=2)
    print(f"\n[+] Master structured JSON written to: {out_json}")

    # Export CSVs:
    # 1. Splits inventory
    splits_csv = os.path.join(competitors_dir, "wp3_apk_splits_inventory.csv")
    with open(splits_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["Competitor", "SplitType", "Filename", "SizeBytes", "SizeMB", "SHA256", "PackageName", "VersionName", "VersionCode", "MinSdk", "TargetSdk", "SigningSchemes", "CertSHA256"])
        for comp, splits in results["android_targets"].items():
            for sp in splits:
                m = sp["manifest"]
                certs = sp["signatures"].get("certs", [])
                cert_fp = certs[0]["sha256"] if certs else "NONE"
                schemes = "|".join(sp["signatures"].get("schemes", []))
                writer.writerow([
                    comp, sp["split_type"], sp["filename"], sp["size_bytes"],
                    f"{sp['size_bytes'] / (1024*1024):.2f}",
                    sp["sha256"],
                    m.get("package", ""), m.get("versionName", ""), m.get("versionCode", ""),
                    m.get("minSdkVersion", ""), m.get("targetSdkVersion", ""),
                    schemes, cert_fp
                ])
    print(f"[+] Splits CSV written to: {splits_csv}")

    # 2. Native libs inventory
    libs_csv = os.path.join(competitors_dir, "wp3_native_libraries_inventory.csv")
    with open(libs_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["Competitor", "SplitType", "ABI", "LibraryName", "SizeBytes", "PathInApk"])
        for comp, splits in results["android_targets"].items():
            for sp in splits:
                for abi, libs in sp["native_libs"].items():
                    for lib in libs:
                        writer.writerow([comp, sp["split_type"], abi, lib["name"], lib["size"], lib["path"]])
    print(f"[+] Native libs CSV written to: {libs_csv}")

    # 3. Models inventory
    models_csv = os.path.join(competitors_dir, "wp3_models_inventory.csv")
    with open(models_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["Competitor", "Platform", "ModelPath", "Filename", "Format", "SizeBytes", "SizeKB", "MagicHex"])
        for comp, splits in results["android_targets"].items():
            for sp in splits:
                for m in sp["models"]:
                    writer.writerow([comp, "Android", m["path"], m["filename"], m["format"], m["size_bytes"], f"{m['size_bytes']/1024:.2f}", m["magic_hex"]])
        if "error" not in capcut_res:
            for m in capcut_res["all_models"]:
                writer.writerow(["CapCut", "Windows", m["rel_path"], m["name"], m["format"], m["size_bytes"], f"{m['size_bytes']/1024:.2f}", m["magic_hex"]])
    print(f"[+] Models CSV written to: {models_csv}")

    print("\n[V] WP3 Complete Four-Competitor Audit Toolchain Finished Successfully.")

if __name__ == "__main__":
    main()
