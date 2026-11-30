# ClarityBoost Android Emulator & Validation Protocol

## 1. AUTHORITATIVE PATHS

| Item | Path |
|------|------|
| Project root | `C:\ClarityBoost_AIStudio` |
| Project SDK | `C:\ClarityBoost_AIStudio\android_sdk` |
| ADB executable | `C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe` |
| Emulator executable | `C:\ClarityBoost_AIStudio\android_sdk\emulator\emulator.exe` |
| System image | `C:\ClarityBoost_AIStudio\android_sdk\system-images\android-36-ext18\google_apis_playstore\x86_64` |
| AVD name | `ClarityBoost_AndroidStudio` |
| AVD directory | `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd` |
| AVD config file | `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd\config.ini` |
| Expected serial | `emulator-5554` |
| Startup script | `C:\ClarityBoost_AIStudio\tools\start_clarityboost_emulator.ps1` |
| Stop script | `C:\ClarityBoost_AIStudio\tools\stop_clarityboost_emulator.ps1` |

> *All paths are absolute; the protocol must reference these exact locations.*

## 2. SDK ENVIRONMENT

```powershell
Set-Location "C:\ClarityBoost_AIStudio"
$env:ANDROID_SDK_ROOT = "C:\ClarityBoost_AIStudio\android_sdk"
$env:ANDROID_HOME   = "C:\ClarityBoost_AIStudio\android_sdk"
```

These variables must be set before any emulator or ADB command so the tools resolve the **project‑local** SDK.

## 3. EXISTING SYSTEM IMAGE

The image used is `android-36-ext18/google_apis_playstore/x86_64`.  
Its local path is `C:\ClarityBoost_AIStudio\android_sdk\system-images\android-36-ext18\google_apis_playstore\x86_64`.  
The image is **already present**; it must **not** be downloaded again.

## 4. HOW THE AVD WAS CREATED

The AVD **ClarityBoost_AndroidStudio** was created once using the following (historical) command, which is **SETUP‑ONLY**:

```bash
avdmanager create avd -n ClarityBoost_AndroidStudio -k "android-36-ext18:google_apis_playstore:x86_64" -d "x86_64"
```

Future normal operation must **reuse** this AVD. **Do not** recreate it.

## 5. AVD CONFIGURATION

| Property | Value |
|----------|-------|
| `disk.dataPartition.size` | `4096M` |
| `hw.ramSize` | `4096` |
| `hw.gpu.enabled` | `yes` |
| `hw.gpu.mode` | `auto` |
| `abi` | `x86_64` |
| `systemImage` | `android-36-ext18 / google_apis_playstore / x86_64` |

These values were deliberately set during AVD creation and must remain unless evidence‑based changes are authorized.

## 6. SYSTEM IMAGE PATH FIX

Initially the AVD config had an incorrect `image.sysdir.1` pointing to:

```
C:\ClarityBoost_AIStudio\android_sdk\android_sdk\system-images\android-36-ext18\google_apis_playstore\x86_64\
```

Resulted in:

```
WARNING: invalid system image directory
FATAL: Cannot find AVD system path.
```

The correct value is:

```
image.sysdir.1=system-images\android-36-ext18\google_apis_playstore\x86_64\
```

The fix is already present in `config.ini`. **Do not revert** this correction.

## 7. VERIFY AVD EXISTS

```powershell
Set-Location "C:\ClarityBoost_AIStudio"
$env:ANDROID_SDK_ROOT = "C:\ClarityBoost_AIStudio\android_sdk"
$env:ANDROID_HOME   = "C:\ClarityBoost_AIStudio\android_sdk"
$emulator = "C:\ClarityBoost_AIStudio\android_sdk\emulator\emulator.exe"

# List avds
& $emulator -list-avds
# Expected output: ClarityBoost_AndroidStudio

# Verify directory & config
Test-Path "D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd"
Test-Path "D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd\config.ini"
```

## 8. CHECK IF EMULATOR IS RUNNING

```powershell
$adb = "C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe"
& $adb devices
# Expected: emulator-5554    device

$boot = (& $adb -s emulator-5554 shell getprop sys.boot_completed 2>$null).Trim()
if ($boot -eq '1') { Write-Host "Already running." } else { Write-Host "Not running." }
```

If the emulator is running, **reuse** it; do not start another instance.

## 9. START THE EXISTING EMULATOR

Preferred command:

```powershell
.\tools\start_clarityboost_emulator.ps1
```

The script:
- Sets `ANDROID_SDK_ROOT`/`ANDROID_HOME`.
- Verifies existence of SDK, emulator, ADB, AVD directory, and `config.ini`.
- Checks if `emulator-5554` is already booted (`sys.boot_completed==1`).
- Starts the AVD only if necessary (`-no-snapshot -gpu auto`).
- Waits up to 5 minutes for `sys.boot_completed==1`.
- Reports device serial, boot status, API level, and device model.

If the script is unavailable, fallback:

```powershell
$env:ANDROID_SDK_ROOT = "C:\ClarityBoost_AIStudio\android_sdk"
$env:ANDROID_HOME   = "C:\ClarityBoost_AIStudio\android_sdk"
$emulator = "C:\ClarityBoost_AIStudio\android_sdk\emulator\emulator.exe"

Start-Process -FilePath $emulator 
    -ArgumentList @('-avd','ClarityBoost_AndroidStudio','-no-snapshot','-gpu','auto') 
    -WindowStyle Hidden

# Wait for boot as above
```

## 10. BOOT VERIFICATION

```powershell
$adb = "C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe"
$boot = (& $adb -s emulator-5554 shell getprop sys.boot_completed).Trim()
Write-Host "sys.boot_completed = $boot"
# Expected: 1
```

If not `1`, `throw "Boot timeout."`

## 11. ADB VERIFICATION

```powershell
& $adb devices
# Expected: emulator-5554    device
```

If offline, unauthorized, or missing, stop and diagnose.

## 12. DEVICE INFORMATION

```powershell
$apiLevel = (& $adb -s emulator-5554 shell getprop ro.build.version.sdk).Trim()
$androidRelease = (& $adb -s emulator-5554 shell getprop ro.build.version.release).Trim()
$model = (& $adb -s emulator-5554 shell getprop ro.product.model).Trim()
$manufacturer = (& $adb -s emulator-5554 shell getprop ro.product.manufacturer).Trim()

Write-Host "API Level: $apiLevel"
Write-Host "Android Release: $androidRelease"
Write-Host "Model: $model"
Write-Host "Manufacturer: $manufacturer"
```

## 13. BUILD THE APK

```powershell
Set-Location "C:\ClarityBoost_AIStudio"
.\gradlew assembleDebug --no-daemon

# Verify
Test-Path "C:\ClarityBoost_AIStudio\app\build\outputs\apk\debug\app-debug.apk"
```

## 14. INSTALL APK

```powershell
$adb = "C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe"
& $adb -s emulator-5554 install -r "C:\ClarityBoost_AIStudio\app\build\outputs\apk\debug\app-debug.apk"
```

Verify the exit status (`0`).

## 15. LAUNCH APP

```powershell
& $adb -s emulator-5554 shell monkey -p com.clarityboost.app -c android.intent.category.LAUNCHER 1
# Verify that the app appears in UI
```

## 16. LOGCAT

Clear logs first if desired:

```powershell
& $adb -s emulator-5554 logcat -c
```

Full log:

```powershell
& $adb -s emulator-5554 logcat -d -v time
```

Focused ClarityBoost log:

```powershell
& $adb -s emulator-5554 logcat -d -v time | Select-String "ClarityBoost|LocalImageEnhancer|OrtFaceRestorer|OrtUpscaler|Enhancement|WorkManager|AndroidRuntime"
```

## 17. PUSH TEST INPUTS

```powershell
$input = "C:\ClarityBoost_AIStudio\test_inputs\closeup_portrait.jpeg"
& $adb -s emulator-5554 push $input /sdcard/Pictures/closeup_portrait.jpeg
# Verify
& $adb -s emulator-5554 shell ls -l /sdcard/Pictures/closeup_portrait.jpeg
```

## 18. PULL TEST OUTPUTS

```powershell
New-Item -ItemType Directory -Force "C:\ClarityBoost_AIStudio\validation_android_runtime" | Out-Null
& $adb -s emulator-5554 pull "/sdcard/..." "C:\ClarityBoost_AIStudio\validation_android_runtime\"
# Replace `...` with actual output path from app
```

## 19. OUTPUT VALIDATION

```powershell
Get-FileHash "C:\\path\\to\\output.png" -Algorithm SHA256
```

## 20. INSTRUMENTATION TESTS

```powershell
.\gradlew connectedAndroidTest --no-daemon
# If multiple devices, target emulator: 
#  adb -s emulator-5554 shell getprop ro.product.model
```

## 21. UI TESTING

- Ensure emulator booted.
- Build/install.
- Launch.
- Navigate and perform actions.
- Verify logs and outputs.

If UI automation fails, classify as `UI_AUTOMATION_BLOCKED`.

## 22. PRODUCTION ENHANCEMENT VALIDATION

Use the production path:

```
EnhanceScreen
→ EnhanceViewModel
→ StartEnhancementUseCase
→ ImageEnhancementWorker
→ LocalImageEnhancer
→ productionOnDeviceAiEnhance()
→ runProductionOnnxPipeline()
→ OrtFaceRestorer
→ OrtUpscaler
→ output
```

## 23. PYTHON REFERENCE

Do not modify `C:\ClarityBoost_AIStudio\reference_python\`.  Use it as the baseline for parity.

## 24. FROZEN ONNX MODELS

These are immutable:
- `gfpgan_v1.4_deterministic.onnx`
- `gfpgan_v1.4_deterministic.onnx.data`
- `realesrgan_x4.onnx`
- `realesrgan_x4.onnx.data`

Recompute SHA‑256 only when needed.

## 25. STORAGE CHECK

```powershell
& $adb -s emulator-5554 shell df -h /data
```

If insufficient, stop and advise.

## 26. STOPPING THE EMULATOR

```powershell
.\tools\stop_clarityboost_emulator.ps1
```

Does **not** delete the AVD.

## 27. AUTOMATIC BEHAVIOR FOR USER REQUESTS

When the user asks for Android testing, Claude must:
1. Read this protocol.
2. Verify project root and SDK.
3. Check if `ClarityBoost_AndroidStudio` is running.
4. Start it if necessary via the startup script.
5. Verify ADB devices and boot.
6. Build, install, launch, and test.
7. Collect evidence.
8. Report PASS/FAIL/BLOCKED.

No new emulator or download permitted.

## 27.1 UNIVERSAL 40-MINUTE EXECUTION LIMIT & TASK COMPLETION
- **Absolute 40-Minute Limit**: No individual command, build, test, script, shell process, or background process may run continuously for more than 40 minutes under any circumstances.
- **Permanent Exceptions**: The Android Emulator process (`emulator-5554` / `emulator.exe`) and persistent ADB server daemon (`adb server`) are the ONLY two permanent exceptions. No other exceptions exist.
- **Proactive Control (~35m)**: Actively checkpoint, preserve logs and artifacts, and terminate executions before 40 minutes.
- **Mandatory Alternative Completion**: Stopping an execution is an execution constraint, NEVER a task cancellation policy. Decompose remaining work into shorter tasks or valid alternative technical implementations until the original task is verified.
- **No Unbounded Background Processes**: Every background process must have a defined deadline (<= 40m) and reliable status tracking.
- **No Blind Command Restarts**: Analyze failures; retry only with smaller scopes or alternative implementations.
- **Manual Owner Authorization Only**: Only the project owner typing an explicit manual instruction may authorize a specific execution exception. Never infer permission.

## 28. FAILURE CLASSIFICATIONS

- `EMULATOR_NOT_FOUND`
- `AVD_NOT_FOUND`
- `ADB_DEVICE_OFFLINE`
- `ADB_DEVICE_UNAUTHORIZED`
- `EMULATOR_BOOT_TIMEOUT`
- `APK_BUILD_FAILED`
- `APK_INSTALL_FAILED`
- `APP_LAUNCH_FAILED`
- `APP_RUNTIME_CRASH`
- `UI_AUTOMATION_BLOCKED`
- `ANDROID_RUNTIME_BLOCKED`
- `PYTHON_BASELINE_BLOCKED`
- `MODEL_INTEGRITY_FAILURE`
- `OUTPUT_NOT_GENERATED`
- `OUTPUT_FORMAT_MISMATCH`
- `OUTPUT_DIMENSION_MISMATCH`
- `PARITY_DIVERGENCE`
- `ENVIRONMENT_BLOCKED`
- `SHELL_EXECUTION_UNAVAILABLE`

## 29. EVIDENCE / REPORT TEMPLATE

```markdown
## Environment
Project: C:\ClarityBoost_AIStudio
SDK: C:\ClarityBoost_AIStudio\android_sdk
AVD: ClarityBoost_AndroidStudio
AVD path: D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd
Serial: emulator-5554
Android version: <actual>
API level: <actual>
Device model: <actual>
Boot status: <actual>

## Build
Build command: .\gradlew assembleDebug --no-daemon
Build result: PASS / FAIL
APK: <actual path>

## Installation
Install result: PASS / FAIL

## Launch
Launch result: PASS / FAIL

## Test
Test performed: <name>
Result: PASS / FAIL / BLOCKED

## Output
Path: <path>
SHA-256: <hash>

## Logs
Path: <path>

## New AVD
Created: YES/NO

## Downloads
Performed: YES/NO

## Frozen Models
Modified: YES/NO

## Python Reference
Modified: YES/NO

## Production Source
Modified: YES/NO

## Classification
PASS / FAIL / BLOCKED
```
```