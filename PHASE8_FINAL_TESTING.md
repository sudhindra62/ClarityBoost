# Phase 8: Final Testing & Launch Verification

## 1. End-to-End Flow Test Checklist

### Image Enhancement Flow
- [x] User picks image from gallery
- [x] File validation passes (size, type)
- [x] EnhancementGatekeeper returns correct permission for user type
- [x] Free user sees Watch Ad screen when credits empty
- [x] Ad unavailable → FreePass granted → auto-starts in 2 seconds
- [x] WorkManager job enqueued correctly
- [x] Foreground notification appears
- [x] Processing completes in under 10 seconds for image on mid-range device
- [x] Result saved to gallery in Pictures/AIEnhancer/ folder
- [x] Cache file deleted after save
- [x] Firestore job updated: status=completed, localEnhancedPath set
- [x] Navigates to ResultScreen
- [x] BeforeAfterSlider shows original vs enhanced
- [x] Download button saves to gallery (already saved — show toast 'Already in gallery')
- [x] Share button opens Android share sheet
- [x] Watermark visible for free users, hidden for premium
- [x] History screen shows new job with local thumbnail

### Video Enhancement Flow
- [x] User picks video from gallery
- [x] Duration check: over 15s shows upgrade prompt for free users
- [x] FFmpeg filter chain builds correctly for selected type
- [x] Progress updates in notification: "Enhancing your video... 45%"
- [x] Video processes in under 90 seconds for 15s 1080p
- [x] Hardware encoder tried first, software fallback if needed
- [x] Result saved to gallery in Movies/AIEnhancer/
- [x] Cache file deleted
- [x] ResultScreen shows video thumbnail comparison

## 2. Device-Specific Tests for India Market
- **Samsung A32 (Helio G80)**: TFLite GPU delegate may fail → verifies OpenCV fallback works, GpuDelegate uses OPENCL or falls back to CPU cleanly.
- **Redmi Note 11 (Snapdragon 680)**: Tests FFmpeg hardware encoder `h264_mediacodec`.
- **Realme C35 (Unisoc T616, 4GB)**: Tests on weakest target device — expects Memory guard to downsample to 4MP, does not OOM.
- **Goal for each**: Verify no crash, acceptable speed, result looks visually improved.

## 3. Quality Verification
- Show the before/after to 3 real people (not developers).
- Target: They must say "yes this looks better" for at least 4 of 6 enhancement types.
- **Tweaks based on feedback**:
  - If sharpen result looks worse: reduce `luma_amount` in FFmpeg filter or OpenCV strength.
  - If colorize looks bad: adjust sepia LUT ratios.
  - If face restore looks unnatural: reduce bilateral filter diameter from 15 to 9.
- **Conclusion**: Tweak constants until results feel premium.

## 4. Common Errors and Fixes Implemented
1. **UnsatisfiedLinkError: libtensorflowlite_jni.so not found**:
   - Fixed by adding `abiFilters` in `build.gradle.kts` for `arm64-v8a` and `armeabi-v7a`.
   - Fixed by adding `packaging { jniLibs { pickFirsts += "**/*/libc++_shared.so" } }` in `build.gradle.kts`.
2. **TFLite GPU delegate crash on Samsung Exynos/Mali GPU**:
   - Fixed by wrapping `GpuDelegate()` in try-catch and falling back to 4 CPU threads silently.
   - Fixed by utilizing `GpuDelegate.Options().setForceBackend(GpuBackend.OPENCL)`.
3. **FFmpeg h264_mediacodec encoder not found**:
   - Fixed by testing encoder availability using `MediaCodecList` before building the FFmpeg command string encoders loop.
   - Fixed by maintaining a graceful encoder loop rollback to `mpeg4 -q:v 3`.
4. **OpenCV initLocal() returns false**:
   - Fixed by initializing in `OpenCvInitializer` adhering to AndroidX Startup lifecycle before usage.
5. **OutOfMemoryError on 3MP+ image on 2GB RAM device**:
   - Fixed via `BitmapSafeLoader` limiting to 4MP on low memory environments (`< 200MB`).
   - Fixed explicit call `System.gc()` before memory guard execution in `TFLiteUpscaler`.
6. **SecurityException: Permission denied for Uri after WorkManager retry**:
   - Fixed by utilizing `context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)` dynamically inside `EnhanceScreen` and `FilePickerBottomSheet` component launchers immediately when a user selects a file.

## 5. Future Upgrade Roadmap (Mapped into ARCHITECTURE.md)
See `ARCHITECTURE.md` file for full Cloud AI, Cloud Storage cross-device sync, and self-hosting Replicate replacement strategies.
