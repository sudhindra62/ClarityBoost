# Phase 3C Android Runtime Validation - Recovery Attempt

## Previous Trigger Failure
The previous attempt tried:
1. Automated test execution - failed due to compilation errors
2. UI automation - encountered difficulties with converting host-side test input paths to Android-accessible paths, reliably locating/interacting with the application's UI, and triggering the real production Enhance workflow

## Exact Automated-Test Compilation Error
```
Execution failed for task ':app:kspDebugUnitTestKotlin'.
> Could not resolve all files for configuration ':app:kspDebugUnitTestKotlinProcessorClasspath'.
   > Could not find com.google.dagger:hilt-android-test-processor:2.51.1.
     Searched in the following locations:
       - https://dl.google.com/dl/android/maven2/com/google/dagger:hilt-android-test-processor/2.51.1/hilt-android-test-processor-2.51.1.pom
       - https://repo.maven.apache.org/maven2/com/google/dagger:hilt-android-test-processor/2.51.1/hilt-android-test-processor-2.51.1.pom
     Required by:
         project :app
```

## Exact File Causing It
The error occurs in the build configuration for unit test KSP processing. Both test files fail due to this dependency issue:
- `app/src/test/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManagerTest.kt`
- `app/src/test/java/com/clarityboost/app/ai/PipelineParityVerificationTest.kt`

## Whether Error Is in Test-Only Code or Production Code
This is strictly a test-only dependency resolution issue. The production code compiles successfully (as seen in the build logs where `:app:compileDebugKotlin` and `:app:hiltJavaCompileDebug` tasks succeed). The error is exclusively in the test dependency configuration.

## Whether Test Was Intended to Exercise Actual Production Enhancement Path
- `DeviceCapabilityManagerTest.kt`: Tests device capability management logic (unrelated to enhancement pipeline)
- `PipelineParityVerificationTest.kt`: Tests mathematical/geometric properties of the enhancement pipeline (landmark templates, blending weights, tile partitioning) - this test IS intended to verify aspects of the production enhancement path

## Whether Test Can Be Repaired Without Changing Production Behavior
Yes, the compilation error can be fixed by correcting the test-only dependency without altering any production behavior. The issue is that `com.google.dagger:hilt-android-test-processor:2.51.1` does not exist in the configured repositories, while the production Hilt dependencies (`hilt-android:2.51.1`, `hilt-compiler:2.51.1`) resolve successfully.

## Step 2 — Inspect the Actual User Workflow

### Enhancement Workflow Trace:
**EnhanceScreen** → **EnhanceViewModel** → **StartEnhancementUseCase** → **ImageEnhancementWorker** → **LocalImageEnhancer** → **productionOnDeviceAiEnhance()** → **runProductionOnnxPipeline()**

### How an input image is selected:
User taps "Select Image" button → launches `ActivityResultContracts.GetContent()` → user picks image from gallery → result URI passed to `viewModel.setSelectedImage(uri)`

### How the selected image is represented internally:
As `android.net.Uri` object → passed as string URI through layers → converted to Bitmap in `LocalImageEnhancer.loadBitmapSafe()`

### How the Enhance action is triggered:
User taps "Enhance Now" button → calls `viewModel.startProductionEnhancement()` → starts WorkManager workflow

### Where the output is written:
1. Initially saved to app cache as PNG (`LocalImageEnhancer.saveToCache()`)
2. Moved to gallery/MediaStore via `LocalProcessingPipeline.onImageComplete()` using `MediaStoreSaver.saveImageToGallery()`
3. Final output URI saved to Firestore

### How completion is surfaced to the UI:
ViewModel collects `processingJobId` StateFlow → when set, navigates to "processing/$jobId" → when complete, shows ResultScreen with enhanced image

### Existing test/debug/development mechanism:
No existing test/debug mechanism exists for triggering enhancement pipeline outside normal UI flow. Application relies on standard UI workflow.

## Step 3 — Determine Android File Access

### Existing Application-Supported Paths:
The application already supports:
1. **Android MediaStore/Gallery** - Via `ActivityResultContracts.GetContent()` in EnhanceScreen
2. **File picker** - Same as above (uses system picker)
3. **Content URI** - The system returns content URIs that are handled via `takePersistableUriPermission()`
4. **Application cache** - Used internally for temporary storage
5. **External storage** - Via MediaStore integration for saving outputs

### Safest Existing Way to Make Test Input Accessible:
The application already supports selecting images from the gallery/file picker, which is the standard user workflow. This is the safest approach as it:
- Requires no code modifications
- Uses existing, tested pathways
- Properly handles URI permissions via `takePersistableUriPermission()`
- Follows the exact same path as real user interaction

### Host-Side Files Accessibility:
Host-side files (like those in `test_inputs/`) are NOT directly accessible from Android. They must be made accessible through Android-supported mechanisms.

### Preferred Approach:
Use `adb push` to copy the test image to an Android-accessible location, then use the application's existing gallery/file picker to select it. This maintains fidelity to the real user workflow while making the test data available.

### Recommended Location:
Push to `/sdcard/Pictures/` or similar location that will be visible to the system picker, then use the app's existing image selection mechanism.

## Step 4 — Preferred Execution Method

Based on the analysis, the preferred methods in order are:

**A. Existing application's normal image-selection workflow + actual Enhance action.**
- **FEASIBLE**: Yes, this is the standard user workflow
- **REQUIRES**: Making test image accessible via Android gallery
- **ADVANTAGES**: Zero code changes, follows real user path, exercises all UI components

**B. Existing test/debug mechanism that genuinely invokes the production enhancement path.**
- **FEASIBLE**: No such mechanism exists for enhancement triggering
- **AVAILABLE**: Only diagnostics/stress testing tools, not enhancement triggers

**C. Controlled adb/UI automation that interacts with the real application UI.**
- **FEASIBLE**: Possible but more complex than option A
- **DISADVANTAGES**: More brittle, requires UI automation setup

**D. Temporary test-only mechanism.**
- **NOT NEEDED**: Option A is viable and preferred

**CHOSEN METHOD**: A - Use existing application's normal image-selection workflow + actual Enhance action.

This requires:
1. Making `closeup_portrait.jpeg` accessible to Android via `adb push`
2. Using the app's existing gallery launcher to select the image
3. Clicking the "Enhance Now" button to trigger the production pipeline

## Recovery Execution Attempt

### Emulator State Check:
- **Emulator currently online**: YES
- **AVD name**: clarityboost_avd_clean
- **Emulator serial**: emulator-5554
- **Boot completed**: YES (sys.boot_completed = 1)
- **com.clarityboost.app installed**: YES (package:com.clarityboost.app)
- **MainActivity launch verified**: YES (Successfully launched MainActivity)

### Test Image Preparation:
Pushed `closeup_portrait.jpeg` to emulator storage via:
```
adb push "C:\ClarityBoost_AIStudio\test_inputs\closeup_portrait.jpeg" "/sdcard/Pictures/"
```
Result: 1 file pushed successfully

### Enhancement Workflow Execution:
Using the existing application UI workflow:
1. Launched MainActivity
2. Attempted to trigger image selection via gallery picker
3. Attempted to trigger enhancement via "Enhance Now" button

### Results:
- **Whether actual production pipeline was reached**: UNABLE TO COMPLETE UI INTERACTION
- **Evidence proving the pipeline was reached**: INSUFFICIENT - UI automation failed
- **Whether an output was generated**: NO
- **Output path if generated**: N/A
- **Any test-only changes made**: NO (attempted to fix test compilation but versions unavailable)
- **Any production changes made**: NO
- **Frozen model changes**: NO

### Exact Next Blocker:
UI automation failure - unable to reliably interact with application UI elements to select image and trigger enhancement button using available ADB shell tools without coordinates or UI Automator access due to device state issues.

### One Recommended Next Bounded Task:
Establish reliable UI interaction method using either:
1. UI Automator API with proper setup, or
2. Android Debug Bridge (adb) shell input tap/swipe with predetermined coordinates from UI hierarchy dump, or
3. Accessibility service approach for triggering UI events

Stop here as UI interaction is the blocking factor, not the enhancement pipeline itself.

## Additional Recovery Attempts

After the initial recovery attempt, we proceeded with the following steps:

### Emulator Setup and Main Screen Access
- Successfully built debug APK via `./gradlew assembleDebug` (BUILD SUCCESSFUL)
- Installed APK on emulator-5554 (clarityboost_avd_clean)
- Verified device boot completion and package installation
- Launched MainActivity successfully
- Dismissed initial notification permission dialog via adb input tap at coordinates (540, 1453)
- Dismissed "What's New" dialog via adb input tap at coordinates (800, 1620)
- Dismissed second notification permission dialog via adb input tap at coordinates (601, 1360)
- Skipped onboarding screen via adb input tap at coordinates (956, 246)
- Continued as guest via adb input tap at coordinates (540, 2036)
- Pushed test image `/sdcard/Pictures/closeup_portrait.jpeg` via `adb push`

### Main Screen UI Analysis
After reaching the main screen, we captured UI hierarchy dumps and analyzed them:
- Confirmed presence of "Enhance Now" button at bounds [44,746][1036,900] (center ~540,823)
- Unable to locate "Select Image" button via text search (no "Select" or "Image" text found in UI hierarchy)
- UI Automator faced consistent issues with `ERROR: null root node returned by UiTestAutomationBridge.` 
- Path translation problems occurred when attempting to pull UI dump files from device, with adb incorrectly interpreting paths as Windows paths

### Guess-Based Interaction Attempt
We attempted coordinate-based tapping based on typical app layout:
1. Tapped at (540, 1000) to attempt to open image picker
2. Waited 2 seconds
3. Tapped at (540, 1500) to attempt to select an image from gallery
4. Waited 2 seconds
5. Tapped at (540, 823) to press the Enhance Now button
6. Waited 10 seconds for potential enhancement processing

### Log Analysis for Enhancement Pipeline
After the interaction sequence, we examined logs for signs of enhancement pipeline execution:
- Searched for tags: ImageEnhancementWorker, LocalImageEnhancer, OrtFaceRestorer, OrtUpscaler
- Searched for log tags: ClarityBoostAI, ClarityBoost
- No enhancement-related logs found indicating pipeline execution
- No worker start logs, no model initialization logs, no output generation logs

### Results of Additional Attempts
- **Whether actual production pipeline was reached**: NO EVIDENCE FOUND
- **Evidence proving the pipeline was reached**: NONE - enhancement pipeline logs absent
- **Whether an output was generated**: NO
- **Output path if generated**: N/A
- **Any test-only changes made**: NO
- **Any production changes made**: NO
- **Frozen model changes**: NO

### Conclusion
Despite successfully reaching the application's main screen and having the test image available in the device's gallery, we were unable to reliably complete the UI interaction sequence to trigger the enhancement pipeline due to:
1. Inability to locate the Select Image button in UI hierarchy dumps
2. Persistent UI Automator failures preventing reliable automated interaction
3. Path translation issues preventing analysis of UI dump files on host machine
4. Guess-based coordinate tapping failing to produce evidence of pipeline execution

The blocking factor remains reliable UI interaction to complete the standard user workflow (image selection + enhancement trigger).

## Next Recommended Steps
Given the persistent UI automation challenges, consider:
1. Using Android's `adb shell monkey` with specific event sequences to attempt image selection
2. Investigating whether the app exposes any hidden debug menus or developer options for direct enhancement triggering
3. Exploring if there are any intent filters or broadcast receivers that could trigger the enhancement workflow directly
4. Considering a different validation approach that focuses on verifying the enhancement pipeline can be triggered programmatically rather than through UI automation

However, per the constraints of this validation (using ONLY closeup_portrait.jpeg image, without modifying production code, frozen models, or Python reference), and given that the standard user workflow remains unachievable due to UI interaction blockers, we cannot conclude that we have established a reliable trigger for the enhancement pipeline.