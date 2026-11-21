import os

files = [
    "app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt",
    "app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt",
    "app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt",
    "app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt",
    "app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt",
    "app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt",
    "app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt",
    "app/src/main/java/com/clarityboost/app/domain/usecase/EnhancementUseCase.kt",
    "app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt",
    "app/src/main/java/com/clarityboost/app/utils/FilePickerManager.kt",
    "app/src/main/java/com/clarityboost/app/presentation/screens/EnhanceScreen.kt",
    "app/src/main/java/com/clarityboost/app/utils/MediaStoreSaver.kt",
    "app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt",
    "app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt",
    "app/src/main/java/com/clarityboost/app/data/storage/FileStorageManager.kt",
    "app/src/main/java/com/clarityboost/app/utils/CacheCleanupManager.kt",
    "app/src/main/java/com/clarityboost/app/worker/FileCleanupWorker.kt",
    "app/src/main/java/com/clarityboost/app/data/remote/ApiService.kt",
    "app/src/main/java/com/clarityboost/app/data/model/EnhancementRequest.kt",
    "app/src/main/java/com/clarityboost/app/data/model/EnhancementResponse.kt",
    "app/src/main/java/com/clarityboost/app/di/NetworkModule.kt",
    "app/src/main/java/com/clarityboost/app/worker/UploadWorker.kt",
    "app/build.gradle.kts",
    "settings.gradle.kts",
    "app/src/main/AndroidManifest.xml"
]

with open("full_response.txt", "w") as out:
    for f in files:
        out.write(f"### {os.path.basename(f)}\n")
        out.write(f"`{f}`\n```kotlin\n" if f.endswith(".kt") else f"`{f}`\n```xml\n" if f.endswith(".xml") else f"`{f}`\n```gradle\n")
        if os.path.exists(f):
            with open(f, "r") as infile:
                out.write(infile.read())
        else:
            out.write("FILE NOT FOUND\n")
        out.write("\n```\n\n")

    out.write("""
### CURRENT OFFLINE PIPELINE
1. **Image Selection:** `EnhanceScreen.kt` launches an `ActivityResultContracts.GetContent()` via `FilePickerManager.kt` to select an image.
2. **ViewModel Handling:** `EnhancementSelectionViewModel.kt` receives the URI, handles permission/credits via `gatekeeper`, and enqueues the `ImageEnhancementWorker` via `WorkManager`. `StartEnhancementUseCase` registers the job in Firestore.
3. **WorkManager Execution:** `ImageEnhancementWorker.kt` runs in the background. It updates the Foreground notification, fetches device capabilities, and calls `LocalImageEnhancer.enhance()`.
4. **Enhancement (Local):** `LocalImageEnhancer.kt` orchestrates the process:
    - Analyzes the scene using `SceneAnalyzer.kt` (detects faces, low light, resolution).
    - If faces are present, uses `OrtFaceRestorer.kt` (ONNX GFPGAN).
    - If upscale is requested, uses `OrtUpscaler.kt` (ONNX Real-ESRGAN).
    - Applies OpenCV filters (`EnhancementAlgorithms.kt`) for CLAHE, unsharp mask, etc.
    - Saves the result to a local cache directory.
5. **Output:** `LocalImageEnhancer` returns the File path. `ImageEnhancementWorker` updates the UI state via `LocalProcessingPipeline`.
6. **Saving:** `ResultScreen.kt` allows the user to save. `ResultViewModel.kt` calls `MediaStoreSaver.saveImageToGallery()` which writes it to the public `Pictures` directory using `MediaStore`.
7. **Cleanup:** `FileCleanupWorker.kt` (and `CacheCleanupManager.kt`) periodically delete old files from the cache directories.

### CURRENT ONLINE PIPELINE
- **Execution Sequence:** Currently **ORPHANED/STUBBED**.
- `ApiService.kt` defines a Retrofit interface with `@POST("enhance")` to send an `EnhancementRequest` and receive an `EnhancementResponse`.
- `UploadWorker.kt` exists to upload original images to Firebase Storage (`FileStorageManager.kt`) and could conceptually pass the resulting URL to the backend.
- However, it is **not called** in the primary `EnhancementSelectionViewModel.kt` flow. The ViewModel exclusively queues `ImageEnhancementWorker` which hardcodes usage of `LocalImageEnhancer`. The network layer is entirely bypassed in the current build.

### MODEL INTEGRATION STATUS
- **realesrgan_x4.onnx**: **MISSING**. Referenced in `OrtUpscaler.kt` (expected at `app/src/main/assets/models/realesrgan_x4.onnx`), but the file does not exist.
- **gfpgan_v1.4.onnx**: **MISSING**. Referenced in `OrtFaceRestorer.kt` (expected at `app/src/main/assets/models/gfpgan_v1.4.onnx`), but the file does not exist.
- **esrgan_lite.tflite**: **DUMMY**. Exists at `app/src/main/assets/models/esrgan_lite.tflite` but is exactly 0 bytes. Currently unreferenced by the active ONNX pipeline.
- **ML Kit Face Detection**: **FUNCTIONAL**. Included in `build.gradle.kts`. Used dynamically in `SceneAnalyzer.kt` to detect face bounds.
- **OpenCV**: **FUNCTIONAL**. Initialized on startup (`OpenCvInitializer.kt`). Used extensively in `EnhancementAlgorithms.kt`.
""")
