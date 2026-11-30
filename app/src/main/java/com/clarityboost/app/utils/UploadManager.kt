package com.clarityboost.app.utils

import android.net.Uri
import com.clarityboost.app.analytics.PerformanceTracker
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UploadManager @Inject constructor(
    private val connectivityObserver: ConnectivityObserver,
    private val performanceTracker: PerformanceTracker
) {
    suspend fun uploadFile(jobId: String, localUri: Uri, storagePath: String, onProgress: (Float) -> Unit): Result<String> {
        // Zero-Image-Egress Policy: All cloud media uploads are permanently blocked.
        android.util.Log.e("UploadManager", "uploadFile rejected: Media upload is permanently decommissioned under Zero-Image-Egress architecture (jobId=$jobId)")
        return Result.failure(UnsupportedOperationException("Media upload is permanently decommissioned under Zero-Image-Egress architecture"))
    }

    fun pauseUpload(jobId: String) {
        // No-op: upload pipeline decommissioned
    }

    fun resumeUpload(jobId: String) {
        // No-op: upload pipeline decommissioned
    }

    fun cancelUpload(jobId: String) {
        // No-op: upload pipeline decommissioned
    }
}
