# ANDROID EMULATOR GOVERNANCE

*(This document contains the full permanent workflow for using the existing `ClarityBoost_AndroidStudio` AVD. It is a copy of `CLARITYBOOST_ANDROID_EMULATOR_WORKFLOW.md` for clarity within the governance hierarchy.)*

## 1. Purpose
The entire ClarityBoost Android project must **reuse the single existing AVD** – `ClarityBoost_AndroidStudio` – for every build, install, test, and validation cycle. No additional emulators, AVDs, or system images may be created, downloaded, or modified unless explicitly authorized. This guarantees consistent device state, minimizes disk usage, and prevents accidental data loss.

## 2. Existing Emulator Identity
- **AVD Name**: `ClarityBoost_AndroidStudio`
- **AVD Location**: `D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd`
- **Expected Device Serial**: `emulator-5554`
- **Android Version**: Android 12 (API 36)
- **CPU Architecture**: x86_64
- **RAM**: 4 GB
- **Data Partition**: 4 GB
- **GPU**: enabled
- **System Image**: `C:\ClarityBoost_AIStudio\android_sdk\system-images\android-36-ext18\google_apis_playstore\x86_64`
- **AVD Registration**: Verified via `avdmanager list avd` and `adb devices`.

## 3. Existing SDK Paths
```powershell
$projectSdk = "C:\\ClarityBoost_AIStudio\\android_sdk"
$androidSdkRoot = $projectSdk
$env:ANDROID_SDK_ROOT = $androidSdkRoot
$env:ANDROID_HOME = $androidSdkRoot
```
All subsequent commands must reference `$projectSdk`.

## 4. Existing AVD Location
See section 2.

## 5. Existing Android System Image
`C:\ClarityBoost_AIStudio\android_sdk\system-images\android-36-ext18\google_apis_playstore\x86_64`

## 6. Why this Emulator Must Not Be Recreated
- Disk space constraints: D:\ClarityBoost_AVD already consumes ~50 GB.
- Consistent state: Reusing the same data partition preserves user data and app caches.
- Reproducibility: All builds must target the same device configuration.
- Compliance: Project policy forbids creating or downloading new system images.

## 7. Known Historical Startup Problem and Its Correction
The AVD initially failed to start because `image.sysdir.1` pointed to `android_sdk\android_sdk\system-images\…`. It was corrected to the relative path `system-images\android-36-ext18\google_apis_playstore\x86_64\`. Do **not** revert this change.

## 8. How to Open Android Studio and the ClarityBoost Project
1. Double‑click **Android Studio**.
2. When prompted, choose *Open an existing project*.
3. Navigate to `C:\ClarityBoost_AIStudio` and open it.

## 9. How to Open Android Studio Terminal
In the IDE, click **View → Tool Windows → Terminal** (or press `Ctrl+Alt+T`).

## 10. How to Set ANDROID_SDK_ROOT and ANDROID_HOME
In the terminal, run:
```powershell
$projectSdk = "C:\\ClarityBoost_AIStudio\\android_sdk"
$env:ANDROID_SDK_ROOT = $projectSdk
$env:ANDROID_HOME   = $projectSdk
```
or source the provided `start_clarityboost_emulator.ps1` script (step 12). The script sets both variables automatically.

## 11. How to Verify the Existing AVD
Run in the terminal:
```powershell
avdmanager list avd
```
The output should list `ClarityBoost_AndroidStudio` with the path above.

## 12. How to Start the Existing Emulator
```powershell
& "$projectSdk\emulator\emulator.exe" -avd ClarityBoost_AndroidStudio -no-snapshot -gpu auto
```

## 13. How to Wait for Boot Completion
Use adb to poll for `sys.boot_completed=1`:
```powershell
while ($true) {
    $boot = & "$adb" shell getprop sys.boot_completed 2>$null
    if ($boot.Trim() -eq "1") { break }
    Start-Sleep -Seconds 1
}
```

## 14. How to Verify ADB Sees emulator‑5554
```powershell
& "$adb" devices
# Expect:
# emulator-5554    device
```

## 15. How to Build the ClarityBoost APK
From the terminal run:
```powershell
./gradlew assembleDebug
```
The APK will appear in `app\build\outputs\apk\debug\app-debug.apk`.

## 16. How to Install the APK on the Existing Emulator
```powershell
& "$adb" install -r app\build\outputs\apk\debug\app-debug.apk
```

## 17. How to Launch the ClarityBoost Application
```powershell
& "$adb" shell monkey -p com.clarityboost.app -c android.intent.category.LAUNCHER 1
```

## 18. How to Inspect Logcat
```powershell
& "$adb" logcat -s ClarityBoost
```

## 19. How to Run Android Tests on the Existing Emulator
```powershell
./gradlew connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.emulatorSerial=emulator-5554
```

## 20. How to Perform Runtime Validation
Run the `reference_python/clarityboost_production.py` against the images produced on the emulator, compare with `test_outputs/`, and capture logs. The exact steps depend on the validation script.

## 21. How to Collect APK/Output Artifacts
- APK: `app\build\outputs\apk\debug\app-debug.apk`
- Logcat: redirect `adb logcat` to a file or use `adb logcat -d > logs.txt`.
- Test reports: `app\build\reports\tests\`.

## 22. How to Stop/Restart the Emulator Safely
To stop:
```powershell
& "$adb" emu kill
```
Or simply close the emulator window. The `stop_clarityboost_emulator.ps1` script (optional) does the same.

## 23. What NOT to Do
- Do **not** create a new AVD, download a new system image, or delete the existing `.avd` folder.
- Do **not** run `avdmanager create avd` or `sdkmanager` commands that modify the AVD.
- Do **not** wipe userdata unless explicitly authorized.
- Do **not** modify the system image or `.avd` files.

## 24. Troubleshooting
| Issue | Symptom | Fix |
|------|---------|-----|
| Emulator fails to start | `failed to create socket` | Ensure `$projectSdk` paths are correct and `emulator.exe` is present. |
| adb does not see emulator | `*no devices*` | Verify the emulator is running and `adb start-server` is executed. |
| Boot hangs | No `sys.boot_completed=1` | Increase boot timeout, check for system logs in logcat, or restart the emulator. |
| Gradle fails to download SDK components | Network error | Ensure internet connectivity; manual install via SDK Manager is prohibited.

## 25. Disk‑Storage Protection Rules
- Do not download another Android system image.
- Do not create another AVD.
- Do not create another emulator directory.
- Do not install duplicate SDK components.
- Do not copy the system image into another folder.
- Do not create a second emulator for Claude or VS Code.
- Do not wipe the existing AVD unless explicitly authorized.
- Reuse the existing `D:\ClarityBoost_AVD` storage.

## 26. Claude Code Instructions for Future Testing
When **Claude Code** is asked to build, install, test, or validate the ClarityBoost Android app, it must:
1. Check if `ClarityBoost_AndroidStudio` (serial `emulator-5554`) is already running.
2. If running, reuse it.
3. If not, start the existing AVD via `tools\start_clarityboost_emulator.ps1`.
4. Never create a replacement AVD or download a new system image unless explicitly authorized.
5. Obey the Universal 40-Minute Execution Limit: No command, build, test, script, or background process may run continuously for more than 40 minutes. The Android Emulator process (`emulator-5554`) and persistent ADB server daemon are the ONLY two permanent exceptions. At ~35 minutes, proactive execution control triggers to checkpoint and terminate safely. Task completion is mandatory: decompose remaining work into shorter tasks or valid alternative technical implementations rather than abandoning tasks.

## 27. Exact Copy‑Paste Commands
- Open terminal: `Ctrl+Alt+T`.
- Set SDK envs:
  ```powershell
  $projectSdk = "C:\\ClarityBoost_AIStudio\\android_sdk"
  $env:ANDROID_SDK_ROOT = $projectSdk
  $env:ANDROID_HOME   = $projectSdk
  ```
- Start emulator:
  ```powershell
  .\tools\start_clarityboost_emulator.ps1
  ```
- Build APK:
  ```powershell
  .\gradlew assembleDebug
  ```
- Install APK:
  ```powershell
  & "$env:ANDROID_SDK_ROOT\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
  ```
- Launch app:
  ```powershell
  & "$env:ANDROID_SDK_ROOT\platform-tools\adb.exe" shell monkey -p com.clarityboost.app -c android.intent.category.LAUNCHER 1
  ```
- Run tests:
  ```powershell
  .\gradlew connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.emulatorSerial=emulator-5554
  ```

---
End of workflow documentation.
