# CLARITYBOOST AI STUDIO — PERMANENT ANDROID RUNTIME ENVIRONMENT GUIDE

**Authority:** `C:\ClarityBoost_AIStudio_backups\CLARITYBOOST_MASTER_PROJECT_CHARTER.md`  
**Workspace:** `C:\ClarityBoost_AIStudio`  
**Environment Version:** 1.0 (Sprint 5.5R Permanent Specification)  
**Date:** November 14, 2026  

---

## 1. Executive Summary & Strict Architectural Invariants

This document establishes the **permanent, authoritative specification** for the Android emulation and physical hardware execution layer used by ClarityBoost AI Studio.

### The Five Inviolable Invariants:
1. **Never Duplicate the Android SDK**: The sole authoritative Android SDK installation is located at `C:\ClarityBoost_AIStudio\android_sdk`. Do not download, install, or unzip secondary SDKs in user directories or temporary workspaces.
2. **Never Duplicate or Recreate the AVD**: The canonical AVD is `ClarityBoost_AndroidStudio` (storage path: `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd`, config pointer: `%USERPROFILE%\.android\avd\ClarityBoost_AndroidStudio.ini`). Do not invoke `avdmanager create avd` to spawn redundant emulators.
3. **Single ADB Daemon Discipline**: Exactly one ADB server process must run on host port `5037`. All tooling, build scripts, Gradle tasks, and commands must use `C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe`.
4. **Single Running Emulator Instance**: Only one emulator instance (`emulator-5554`) is permitted. Before attempting any launch, scripts must verify whether `emulator-5554` is already running and in the `device` state.
5. **No Blind Cold Booting**: Never terminate or relaunch the emulator between routine tasks. Maintain warm sessions and verify state with `adb getprop sys.boot_completed`.

---

## 2. Environment Specifications

| Parameter | Authoritative Value | Notes / Configuration Path |
| :--- | :--- | :--- |
| **Android SDK Root** | `C:\ClarityBoost_AIStudio\android_sdk` | Set `$env:ANDROID_HOME` & `$env:ANDROID_SDK_ROOT` |
| **AVD Identifier** | `ClarityBoost_AndroidStudio` | `target=android-36-ext18` |
| **AVD Disk Location** | `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd` | Dedicated high-speed NVMe storage |
| **Target OS / API** | Android API 36 (`google_apis_playstore`) | System Image: `system-images\android-36-ext18\google_apis_playstore\x86_64\` |
| **Architecture** | `x86_64` (64-bit native on x86_64 host) | Full vector extensions enabled |
| **vCPU Cores** | 4 Cores (`hw.cpu.ncore = 4`) | Matches modern mid/high-tier Android SoC Big-core clusters |
| **RAM Allocation** | 4096 MB (`hw.ramSize = 4096`) | Prevents low-memory killer (LMK) eviction during UHD inference |
| **Data Partition** | 16 GB (`disk.dataPartition.size = 17179869184`) | Sufficient for multiple ~680MB APK revisions and test caches |
| **Graphics Engine** | SwiftShader (`-gpu swiftshader_indirect`) | Deterministic software rasterization avoiding host GPU driver quirks |
| **Display Geometry** | 320 x 640 dp @ 160 dpi | Compact headless profile minimizing frame rendering overhead |

---

## 3. Automation Scripts & Operational Procedures

### Idempotent Startup
All environment setup and startup is managed via:
```powershell
powershell -ExecutionPolicy Bypass -File "C:\ClarityBoost_AIStudio\scripts\android\Start-ClarityBoost-Android.ps1"
```

**Script Capabilities:**
- Inspects running process tree and ADB port `5037`.
- Checks `adb devices` for `emulator-5554`.
- If online, leaves running instance completely undisturbed and outputs health status.
- If offline or missing, launches emulator headless with optimal parameters:
  `-avd ClarityBoost_AndroidStudio -no-snapshot-load -no-audio -no-boot-anim -gpu swiftshader_indirect -no-window`
- Polls `getprop sys.boot_completed` until responsive.
- Automatically disables window/animator scaling to accelerate UI transitions.
- Enforces `svc power stayon true` to prevent sleep timeouts.
- Disables background Play Store package syncing (`pm disable-user --user 0 com.android.vending`) to eliminate random CPU spikes.

### ADB Health & Diagnostics Quick Commands
```powershell
$adb = "C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe"

# 1. Device check
& $adb devices -l

# 2. Boot verification
& $adb shell getprop sys.boot_completed

# 3. Memory & LMK status
& $adb shell dumpsys meminfo com.clarityboost.app

# 4. Filtered Logcat for AI Inference
& $adb logcat -v time -s OrtFaceRestorer:D OrtUpscaler:D LocalImageEnhancer:D AndroidRuntime:E
```

---

## 4. Benchmark Staging & Artifact Locations

| Artifact | Host Path | On-Device Target Path |
| :--- | :--- | :--- |
| **Portrait Source** | `test_inputs\portrait_source_november10.jpg` | `/sdcard/Download/portrait_source_november10.jpg` |
| **Skin Detail Target** | `test_inputs\skin_detail_reference_november10.jpg` | `/sdcard/Download/skin_detail_reference_november10.jpg` |
| **Restoration Target**| `test_inputs\before_after_restoration_target_november10.jpg` | `/sdcard/Download/before_after_restoration_target_november10.jpg` |
| **Closeup Portrait** | `test_inputs\closeup_portrait.jpeg` | `/data/local/tmp/closeup_portrait.jpeg` |
| **Output Gallery** | `test_outputs\` | `/data/data/com.clarityboost.app/files/restored/` |

---

## 5. Troubleshooting & Maintenance

1. **ADB Device Offline / Daemon Mismatch:**
   - Never kill the emulator process directly if ADB disconnects.
   - Run: `& $adb kill-server` followed by `& $adb start-server` and `& $adb devices`.
2. **Cold App Startup Latency:**
   - The production APK is ~687 MB due to packaged uncompressed ONNX models (`gfpgan_v1.4_deterministic.onnx` [332MB] and `realesrgan_x4.onnx` [64MB] plus data buffers).
   - Under SwiftShader software rendering, initial dexopt / class verification during cold install takes ~20–30s.
   - Standard `am instrument` test runners without extended timeouts may report premature ANRs if cold-launched.
   - Solution: Use warm starts (`am start -W -n com.clarityboost.app/.presentation.MainActivity`) or configure test runners with `-e timeout_msec 300000` / test harness activities.
3. **Emulator Snapshot Policy:**
   - Emulators are launched with `-no-snapshot-load` to guarantee a clean, pristine memory footprint free from stale heap corruptions across test cycles.
