# ClarityBoost Android Emulator Workflow

> **This document permanently defines how the ClarityBoost team must use the single, pre\-configured Android emulator for all builds, tests, and manual verification.**

## 1. Purpose
All developers and automated workflows must **reuse the existing `ClarityBoost_AndroidStudio` AVD**. No new emulator, AVD, system image, or SDK components should ever be created, downloaded, or deleted unless explicitly authorized. This preserves disk space and guarantees a consistent test environment.

## 2. Existing Emulator Identity
| Item | Value |
|------|-------|
| AVD Name | `ClarityBoost_AndroidStudio` |
| AVD Path | `D:\\ClarityBoost_AVD\\ClarityBoost_AndroidStudio.avd` |
| System Image | `C:\\ClarityBoost_AIStudio\\android_sdk\\system-images\\android-36-ext18\\google_apis_playstore\\x86_64` |
| Expected Device Serial | `emulator-5554` |

## 3. Existing SDK Paths
| Path | Description |
|------|-------------|
| `C:\\ClarityBoost_AIStudio\\android_sdk` | SDK root used by all tooling |
| `C:\\ClarityBoost_AIStudio\\android_sdk\\emulator\\emulator.exe` | Emulator binary |
| `C:\\ClarityBoost_AIStudio\\android_sdk\\platform-tools\\adb.exe` | ADB binary |

## 4. Existing AVD Location
`D:\\ClarityBoost_AVD\\ClarityBoost_AndroidStudio.avd`

## 5. Existing Android System Image
`C:\\ClarityBoost_AIStudio\\android_sdk\\system-images\\android-36-ext18\\google_apis_playstore\\x86_64`

## 6. Why This Emulator Must Not Be Recreated
Re\-creating the AVD or downloading a new system image would:
* Consume tens of gigabytes of disk space.
* Reset any custom emulator settings (RAM, data partition size, GPU config).
* Break the reproducibility guarantees for CI runs and manual debugging.

## 7. Known Historical Startup Problem and Its Correction
*Previous issue:* The AVD's `image.sysdir.1` path was incorrectly set to `android_sdk\\system-images\\...`, causing the system image to be interpreted relative to `C:\\ClarityBoost_AIStudio\\android_sdk\\android_sdk`. The correction uses the relative path `system-images\\android-36-ext18\\google_apis_playstore\\x86_64` which is resolved against `ANDROID_SDK_ROOT`.

## 8. How to Open Android Studio and the ClarityBoost Project
1. Launch **Android Studio** from the Start menu or desktop shortcut.
2. In Android Studio, select **Open** and navigate to `C:\\ClarityBoost_AIStudio`.
3. Let Android Studio import the Gradle project.

## 9. How to Open Android Studio Terminal
1. In Android Studio, open the **Terminal** pane (bottom toolbar).
2. The terminal starts in `C:\\ClarityBoost_AIStudio`.

## 10. How to Set ANDROID_SDK_ROOT and ANDROID_HOME
```powershell
$projectSdk = 'C:\\ClarityBoost_AIStudio\\android_sdk'
$env:ANDROID_SDK_ROOT = $projectSdk
$env:ANDROID_HOME    = $projectSdk
```

## 11. How to Verify the Existing AVD
Run:
```powershell
& 'C:\\ClarityBoost_AIStudio\\android_sdk\\tools\\avdmanager.exe' list avd
```
Look for the line starting with `Name: ClarityBoost_AndroidStudio`.

## 12. How to Start the Existing Emulator
Run the reusable startup script:
```powershell
C:\\ClarityBoost_AIStudio\\tools\\start_clarityboost_emulator.ps1
```
The script will:
1. Set `ANDROID_SDK_ROOT` and `ANDROID_HOME`.
2. Check that `emulator.exe`, `adb.exe`, and the AVD folder exist.
3. If `emulator-5554` is already running and booted, it reports reuse.
4. Otherwise it starts the AVD with `-no-snapshot -gpu auto`.
5. Waits for `sys.boot_completed=1` and prints device info.

## 13. How to Wait for Boot Completion
The script internally polls:
```powershell
$boot = & $adb -s emulator-5554 shell getprop sys.boot_completed
```
and exits the loop when the output is `1`.

## 14. How to Verify ADB Sees emulator-5554
After the script finishes, run:
```powershell
& $adb devices
```
The output should contain:
```
emulator-5554\tdevice
```

## 15. How to Build the ClarityBoost APK
From the Android Studio terminal run:
```powershell
./gradlew assembleDebug
```
This uses the project’s Gradle configuration and does **not** download new SDK components.

## 16. How to Install the APK on the Existing Emulator
```powershell
& 'C:\\ClarityBoost_AIStudio\\android_sdk\\platform-tools\\adb.exe' -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
```

## 17. How to Launch the ClarityBoost Application
The app will launch automatically when installed, or you can start it manually from the emulator home screen.

## 18. How to Inspect Logcat
```powershell
& $adb logcat -s ClarityBoost
```
or filter by tag.

## 19. How to Run Android Tests on the Existing Emulator
```powershell
./gradlew connectedAndroidTest
```
Ensure `emulator-5554` is listed by `adb devices` before running.

## 20. How to Perform Runtime Validation
After the app runs, use the provided validation scripts or manual UI checks. All outputs should be captured on the device storage or copied via `adb pull`.

## 21. How to Collect APK/Output Artifacts
```powershell
adb pull /sdcard/ClarityBoost/output/ artifacts_folder
```
Replace paths as appropriate.

## 22. How to Stop/Restart the Emulator Safely
Run the optional stop script:
```powershell
C:\\ClarityBoost_AIStudio\\tools\\stop_clarityboost_emulator.ps1
```
The script terminates the `emulator-5554` process without deleting data.

## 23. What NOT to Do
* Never run `avdmanager create` or `sdkmanager`. 
* Never delete the `D:\\ClarityBoost_AVD` folder or its contents.
* Never copy the system image elsewhere.
* Never wipe the emulator userdata automatically.

## 24. Troubleshooting
| Symptom | Likely Cause | Fix |
|---------|--------------|-----|
| `adb: command not found` | `adb.exe` path wrong | Set `$adb` to the absolute path shown in Section 10 |
| `emulator-5554 not booting` | AVD corrupted | Stop and delete the emulator, then recreate it manually (only after explicit authorization) |
| `sys.boot_completed` never 1 | Emulator stuck | Increase wait timeout in the script or check logs for errors |

## 25. Disk‑Storage Protection Rules
* Do not download another Android system image.
* Do not create another AVD.
* Do not create another emulator directory.
* Do not install duplicate SDK components.
* Do not copy the system image into another folder.
* Do not wipe the existing AVD unless explicitly authorized.
* Use the existing `D:\ClarityBoost_AVD` storage.

## 26. Claude Code Instructions for Future Testing
When Claude Code is asked to build, install, test, validate, or visually inspect the ClarityBoost Android application, it must:
1. Check whether `ClarityBoost_AndroidStudio / emulator-5554` is already running.
2. If running, reuse it.
3. If not running, start it using `tools\start_clarityboost_emulator.ps1`.
4. Never create a replacement AVD or download a new system image unless explicitly authorized.

## 27. Exact Copy‑Paste Commands
*Start the emulator* (single run):
```powershell
C:\\ClarityBoost_AIStudio\\tools\\start_clarityboost_emulator.ps1
```
*Build APK*:
```powershell
./gradlew assembleDebug
```
*Install APK*:
```powershell
C:\\ClarityBoost_AIStudio\\android_sdk\\platform-tools\\adb.exe -s emulator-5554 install -r app\\build\\outputs\\apk\\debug\\app-debug.apk
```
*Run tests*:
```powershell
./gradlew connectedAndroidTest
```
*Pull logs*:
```powershell
adb logcat -v threadtime > logcat.txt
```
*Pull artifacts*:
```powershell
adb pull /sdcard/ClarityBoost/output artifacts_folder
```

---
**Important:** All commands use the project‑local SDK paths and assume that the AVD `ClarityBoost_AndroidStudio` is pre‑configured and registered. No new emulator resources will be created or downloaded.
