# Test Documentation

## 1. End-to-end flow test checklist:
**Image enhancement flow:**
- [ ] User picks image from gallery
- [ ] File validation passes (size, type)
- [ ] EnhancementGatekeeper returns correct permission for user type
- [ ] Free user sees Watch Ad screen when credits empty
- [ ] Ad unavailable → FreePass granted → auto-starts in 2 seconds
- [ ] WorkManager job enqueued correctly
- [ ] Foreground notification appears
- [ ] Processing completes in under 10 seconds for image on mid-range device
- [ ] Result saved to gallery in Pictures/AIEnhancer/ folder
- [ ] Cache file deleted after save
- [ ] Firestore job updated: status=completed, localEnhancedPath set
- [ ] Navigates to ResultScreen
- [ ] BeforeAfterSlider shows original vs enhanced
- [ ] Download button saves to gallery (already saved — show toast 'Already in gallery')
- [ ] Share button opens Android share sheet
- [ ] Watermark visible for free users, hidden for premium
- [ ] History screen shows new job with local thumbnail

**Video enhancement flow:**
- [ ] User picks video from gallery
- [ ] Duration check: over 15s shows upgrade prompt for free users
- [ ] FFmpeg filter chain builds correctly for selected type
- [ ] Progress updates in notification: 'Enhancing your video... 45%'
- [ ] Video processes in under 90 seconds for 15s 1080p
- [ ] Hardware encoder tried first, software fallback if needed
- [ ] Result saved to gallery in Movies/AIEnhancer/
- [ ] Cache file deleted
- [ ] ResultScreen shows video thumbnail comparison

## 2. Device-specific tests for India market:
- **Samsung A32 (Helio G80):** TFLite GPU delegate may fail → verify OpenCV fallback works
- **Redmi Note 11 (Snapdragon 680):** test FFmpeg hardware encoder h264_mediacodec
- **Realme C35 (Unisoc T616, 4GB):** test on weakest target device — must not OOM
- **For each:** verify no crash, acceptable speed, result looks visually improved

## 3. Quality verification — the most important test:
- Show the before/after to 3 real people (not developers)
- They must say 'yes this looks better' for at least 4 of 6 enhancement types
- If sharpen result looks worse: reduce luma_amount in FFmpeg filter or OpenCV strength
- If colorize looks bad: adjust sepia LUT ratios
- If face restore looks unnatural: reduce bilateral filter diameter from 15 to 9
- Tweak constants until results feel premium — this is critical for retention

## 4. Common errors and fixes:
**UnsatisfiedLinkError: libtensorflowlite_jni.so not found:**
- **Fix:** ensure abiFilters in build.gradle only includes arm64-v8a and armeabi-v7a
- **Fix:** add packagingOptions { pickFirst '**\/libc++_shared.so' } to build.gradle

**TFLite GPU delegate crash on Samsung Exynos/Mali GPU:**
- **Fix:** wrap GpuDelegate() in try-catch, fall back to CPU interpreter silently
- **Fix:** add GpuDelegate.Options().setForceBackend(GpuDelegate.Options.GpuBackend.OPENCL) for Mali

**FFmpeg h264_mediacodec encoder not found:**
- **Fix:** catch ReturnCode failure and retry with -c:v mpeg4 -q:v 3
- **Fix:** test encoder availability using MediaCodecList before FFmpeg command

**OpenCV initLocal() returns false:**
- **Fix:** check OpenCV AAR is correctly added — use com.quickbirdstudios:opencv-contrib:4.5.3.0
- **Fix:** call initLocal() only from main thread in Application.onCreate

**OutOfMemoryError on 3MP+ image on 2GB RAM device:**
- **Fix:** BitmapSafeLoader reduces to 4MP on low memory — verify this triggers correctly
- **Fix:** explicitly call System.gc() before TFLite inference on low-memory devices

**WorkManager job not running on Xiaomi MIUI:**
- Already handled in Phase 5 battery whitelist prompt — verify it still triggers

**SecurityException: Permission denied for Uri after WorkManager retry:**
- **Fix:** persist Uri permission with context.contentResolver.takePersistableUriPermission()
- Call this immediately when user picks file in FilePickerManager from Phase 4
