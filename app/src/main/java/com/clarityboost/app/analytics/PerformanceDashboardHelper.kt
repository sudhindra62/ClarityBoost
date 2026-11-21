package com.clarityboost.app.analytics

/**
 * Helper class for mapping and documenting Firebase Performance Metrics
 * to Business KPIs.
 * 
 * --- Performance Dashboard Mappings ---
 * 1. image_compression_time: Measures how long `ImageCompressor.compressImage()` takes.
 *    - KPI: Ensures fast UX before uploading files.
 *    - Attributes: input_size_kb, output_size_kb, compression_ratio.
 *    - Alert Threshold: Alert if image_compression_time p75 > 3000ms.
 * 
 * 2. file_upload_time: Measures how long `UploadManager.uploadFile()` takes.
 *    - KPI: User retention and upload reliability.
 *    - Attributes: file_size_bytes, upload_speed_kbps.
 *    - Alert Threshold: Alert if file_upload_time p75 > 30000ms.
 * 
 * 3. enhancement_queue_wait_time: Time from job creation to status = 'processing'.
 *    - KPI: System backlog and queue health.
 *    - Alert Threshold: Alert if enhancement_queue_wait_time p75 > 60000ms.
 * 
 * 4. app_cold_start: From `Application.onCreate` to first frame of `HomeScreen`.
 *    - KPI: App responsiveness.
 *    - Alert Threshold: Alert if app_cold_start p75 > 4000ms.
 * 
 * 5. file_download_time: Measures how long downloaded Enhanced files take.
 *    - KPI: Media consumption speed.
 * 
 * --- How to configure alerts in Firebase Console ---
 * 1. Go to Firebase Console -> Performance -> Dashboard.
 * 2. Click on the three dots (...) next to the specific trace (e.g., `image_compression_time`).
 * 3. Select "Alert settings".
 * 4. Choose Metric "Duration" and Percentile "75th".
 * 5. Set the threshold (e.g., Greater than 3000 ms).
 * 6. Save Alert. You will now receive emails/notifications if the threshold is breached.
 * 
 * --- Common Memory Leaks & Fixes (LeakCanary) ---
 * 1. Firestore listener not removed in ViewModel onCleared()
 *    Fix: Store the ListenerRegistration returned by `addSnapshotListener` and call `.remove()` inside `override fun onCleared()`
 * 
 * 2. ExoPlayer not released in Composable onDispose()
 *    Fix: Use DisposableEffect in Compose and call `player.release()` in `onDispose { }`.
 * 
 * 3. WorkManager observer not removed
 *    Fix: Observe WorkManager info as a flow using `.asFlow()` or use viewLifecycleOwner correctly, ensuring observers aren't duplicating unremoved instances.
 */
object PerformanceDashboardHelper {
    const val TRACE_IMAGE_COMPRESSION_TIME = "image_compression_time"
    const val TRACE_FILE_UPLOAD_TIME = "file_upload_time"
    const val TRACE_ENHANCEMENT_QUEUE_WAIT = "enhancement_queue_wait_time"
    const val TRACE_ENHANCEMENT_PROCESSING = "enhancement_processing_time"
    const val TRACE_FILE_DOWNLOAD_TIME = "file_download_time"
    
    // Startup
    const val TRACE_APP_COLD_START = "app_cold_start"
    const val TRACE_AUTH_CHECK_TIME = "auth_check_time"
    const val TRACE_FIRESTORE_FIRST_LOAD = "firestore_first_load"
    
    // UI Loads
    const val TRACE_HISTORY_SCREEN_LOAD = "history_screen_load"
    const val TRACE_BEFORE_AFTER_RENDER = "before_after_slider_render"
}
