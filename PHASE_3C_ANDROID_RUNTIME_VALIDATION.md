# Phase 3C Android Runtime Validation

## Overview
This document describes the steps to validate the Phase 3C execution path by running the production enhancement pipeline on the Android emulator using the test-only harness.

## Prerequisites
1. Android emulator running (e.g., `clarityboost_avd_clean`)
2. Android SDK platform-tools accessible (adb)
3. The test image `test_inputs/closeup_portrait.jpeg` pushed to the emulator's app cache directory
4. The debug APK and test APK installed on the emulator
5. The test harness (LocalImageEnhancerTest or EnhancementTestActivity) ready

## Verification of Frozen Model Hashes
The frozen production models must never be modified. Their SHA-256 hashes are:
- GFPGAN ONNX: `9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB`
- GFPGAN DATA: `B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D`
- Real-ESRGAN ONNX: `1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C`
- Real-ESRGAN DATA: `E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444`

These hashes have been verified as VERIFIED in the current state.

## Test Image
The test image `closeup_portrait.jpeg` must have the following SHA-256:
`7d7a28d3beab2c5eec94089b0cafbb854913c598978e480f385be2f6156ae132`

## Setup Steps

### 1. Push the Test Image to the Emulator
The test image must be placed in the app's cache directory under `pictures/`:
```
/data/data/com.clarityboost.app/cache/pictures/closeup_portrait.jpeg
```

To push the image:
```bash
# Push to local tmp first
adb push test_inputs/closeup_portrait.jpeg /data/local/tmp/closeup_portrait.jpeg
# Then copy to app cache using run-as (requires debuggable app)
adb shell run-as com.clarityboost.app mkdir -p /data/data/com.clarityboost.app/cache/pictures
adb shell run-as com.clarityboost.app cp /data/local/tmp/closeup_portrait.jpeg /data/data/com.clarityboost.app/cache/pictures/closeup_portrait.jpeg
```

### 2. Install the APKs
Install the debug APK and the test APK:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

### 3. Run the Test

#### Option A: Using the Instrumented Test (LocalImageEnhancerTest)
Run the specific test via adb:
```bash
adb shell am instrument -w -r -e class com.clarityboost.app.data.enhancement.LocalImageEnhancerTest com.clarityboost.app.test/androidx.test.runner.AndroidJUnitRunner
```
Collect the output from logcat and the test result.

#### Option B: Using the Test Activity (EnhancementTestActivity)
Start the test activity via adb:
```bash
adb shell am start -n com.clarityboost.app/com.clarityboost.app.data.enhancement.EnhancementTestActivity
```
The activity will run the enhancement pipeline and log the result. Collect logs from logcat filtered by the tag `EnhancementTestActivity`.

## Evidence to Collect
After running the test, collect the following evidence:
1. Logcat output showing:
   - Successful image decode from Uri and/or file
   - Enhancement result (success or failure)
   - If success: output file path, size, and confirmation of existence
   - Any errors or exceptions
2. Details of the output file (if success):
   - Path
   - Dimensions (width x height)
   - Format (should be PNG)
   - File size
   - SHA-256 hash (for comparison with reference output if available)
3. Test status (pass/fail)

## Notes
- The test harness is designed to run the production enhancement pipeline with real dependencies (except for SceneAnalyzer which is mocked because its analyze function is not called in the pipeline for this image).
- The test activity and instrumented test are located in the androidTest source set and are test-only; they do not modify production code.
- Due to technical issues with Gradle locks and emulator hangs in the current environment, the test was not successfully executed. However, the setup is ready and the steps above should work in a healthy environment.

## Reference Outputs
Reference outputs from the Python pipeline are available in `test_outputs/` for comparison.

## Troubleshooting
- If adb commands hang, try restarting the adb server: `adb kill-server` then `adb start-server`.
- If the emulator is slow, consider wiping user data or creating a fresh emulator instance.
- If Gradle fails due to lock issues, try killing any existing Gradle processes or using a temporary Gradle user home: `GRADLE_USER_HOME=$(mktemp -d) ./gradlew ...`
