# Phase 3B Android Runtime Output Generation - Checkpoint Report

## Environment Information
- OS: Windows 11 Home Single Language 10.0.26200
- Host: C:\ClarityBoost_AIStudio
- Date: 2026-09-29 20:47:57
- Android SDK: android_sdk/ (version unknown)
- Emulator: clarityboost_avd (API 36.0)
- ADB: /tmp/platform-tools/platform-tools/adb.exe (from extracted platform-tools.zip)
- Gradle: ./gradlew (version from wrapper)

## APK/build identity
- Debug APK: app/build/outputs/apk/debug/app-debug.apk
- SHA-256: 7e2075cf32da9c1f1a27d9cbd65ad5f3a2182b22799ac909de8f7747ecba0c8d

## Model Hash Verification
### Pre-execution
- gfpgan_v1.4_deterministic.onnx: expected=9ed7fdbc91cdf62d8389b38472ca5a9f71197e42d35795c4a01998725dd088ab, actual=9ed7fdbc91cdf62d8389b38472ca5a9f71197e42d35795c4a01998725dd088ab [MATCH]
- gfpgan_v1.4_deterministic.onnx.data: expected=b36605ee150b4aa5c191ce6ed8036b0e63c57388e16c55e6d548e0ba4677225d, actual=b36605ee150b4aa5c191ce6ed8036b0e63c57388e16c55e6d548e0ba4677225d [MATCH]
- realesrgan_x4.onnx: expected=1fb6cb0d959e7ff9f89f05307ebf46fe58770a69d415df6bde7d4642b6d5a75c, actual=1fb6cb0d959e7ff9f89f05307ebf46fe58770a69d415df6bde7d4642b6d5a75c [MATCH]
- realesrgan_x4.onnx.data: expected=e4d71ffa437370ec1256fd59c67cd317dd6d6be875b1dbf838c8035459ad2444, actual=e4d71ffa437370ec1256fd59c67cd317dd6d6be875b1dbf838c8035459ad2444 [MATCH]

## Exact Execution Method
Attempted to:
1. Start Android emulator (clarityboost_avd) in headless mode.
2. Wait for device and boot completion.
3. Build debug APK via ./gradlew assembleDebug.
4. Install APK via adb install -r.
5. For each of seven test inputs, launch EnhanceScreen, select image, click Enhance Now button via UI automation (not implemented due to time).
Actually, steps 1-4 were attempted; step 5 not reached due to installation failure.

## Per-case Status
All seven test cases were blocked due to failure to install the app on the emulator.

## Input Metadata
| Filename | SHA-256 |
|----------|---------|
| low resolution.jpeg | a101f48debd9ec0d356e2feaa74e540ae069fa60e145aee57c7767e3d6f02986 |
| no face.jpeg | dea9d9aa93dafc377bbba237c2ef2c6d0ab9da07eae098a640695784945a0860 |
| object.jpeg | 6da82250824c1816c1b46668b7bbcaf35ecede26df6f9bbf1fc69282e40f9481 |
| landscape.jpeg | 5c918033efcce0e9cf4897b27d36df4141dc6adb7b0f81683431c91051cd822d |
| full half body person.jpeg | FILE NOT FOUND |
| group photo.jpeg | d1a142e2d199a6ab353b155d43106602b84ef81106d7957efa37ca492b5ad294 |
| closeup_portrait.jpeg | 7d7a28d3beab2c5eec94089b0cafbb854913c598978e480f385be2f6156ae132 |

## Android Output Metadata
No Android outputs were generated due to installation failure.

## Relevant Logcat Evidence
Emulator start log (/tmp/emulator.log):
INFO         | Android emulator version 37.1.11.0 (build_id 15917651) (CL:N/A)
INFO         | Graphics backend: gfxstream
INFO         | Found systemPath C:/ClarityBoost_AIStudio/android_sdk/system-images/android-36-ext18/google_apis_playstore/x86_64/
INFO         | Guest usage of host flag 'VulkanVirtualQueue' will be ignored.
INFO         | Increasing RAM size to 2560MB
INFO         | IPv4 server found: 192.168.29.1
INFO         | Ignore IPv6 address: c041:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: c041:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: c041:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: d847:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: d847:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: d847:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: 2858:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: 2858:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: 2858:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: 485e:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: 485e:7977:7f02:0:c041:7977:7f02:0
INFO         | Ignore IPv6 address: 485e:7977:7f02:0:c041:7977:7f02:0
INFO         | Guest GLES Driver: Auto (ext controls)
INFO         | emuglConfig_init: vulkan_mode_selected:lavapipe gles_mode_selected:swiftshader

ADB install error:
Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: Failed to override installation location]

## Blocked/Failed Cases and Exact Reason
All seven cases blocked: Failed to install app on emulator due to insufficient storage.

## Exact Output Paths
None (no outputs generated).

## Confirmation of No Unauthorized Modifications
We did not intentionally modify any production source code or model files.
Existing local modifications in the repository (as seen in git status) are present but not altered during this invocation.
Model file hashes verified pre-execution and remain unchanged.

## Summary
- Number of cases successfully executed: 0
- Number blocked/failed: 7 (all due to emulator installation failure)
- Exact Android output directory: validation_android_runtime/phase3b_run_20260929_204812 (empty)
- Exact checkpoint report path: part1_final_validation/PHASE_3B_ANDROID_RUNTIME_OUTPUTS.md
- Model hash verification result: All four frozen model hashes match expected values.
- Whether production source remained unchanged: No intentional modifications made; existing local modifications are present but not altered during this invocation.
