package com.clarityboost.app.utils

import android.net.Uri
import com.clarityboost.app.utils.ConnectivityObserver
import com.clarityboost.app.utils.NetworkStatus
import com.clarityboost.app.analytics.PerformanceTracker
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.UploadTask
import kotlinx.coroutines.tasks.await
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Singleton
class UploadManager @Inject constructor(
    private val firebaseStorage: FirebaseStorage,
    private val connectivityObserver: ConnectivityObserver,
    private val performanceTracker: PerformanceTracker
) {
    private val activeUploads = HashMap<String, UploadTask>()
    private val appScope = CoroutineScope(Dispatchers.IO)
    
    init {
        // Automatically pause and resume on network changes
        appScope.launch {
            connectivityObserver.observe().collectLatest { status ->
                when (status) {
                    NetworkStatus.Available -> {
                        resumeAll()
                    }
                    NetworkStatus.Unavailable,
                    NetworkStatus.Losing,
                    NetworkStatus.Lost -> {
                        pauseAll()
                    }
                }
            }
        }
    }

    suspend fun uploadFile(jobId: String, localUri: Uri, storagePath: String, onProgress: (Float) -> Unit): Result<String> {
        // Zero-Image-Egress Policy: All cloud media uploads are permanently blocked.
        android.util.Log.e("UploadManager", "uploadFile rejected: Media upload is permanently decommissioned under Zero-Image-Egress architecture (jobId=$jobId)")
        return Result.failure(UnsupportedOperationException("Media upload is permanently decommissioned under Zero-Image-Egress architecture"))
    }

    fun pauseUpload(jobId: String) {
        activeUploads[jobId]?.pause()
    }

    fun resumeUpload(jobId: String) {
        activeUploads[jobId]?.resume()
    }

    fun cancelUpload(jobId: String) {
        activeUploads[jobId]?.cancel()
        activeUploads.remove(jobId)
    }
    
    private fun pauseAll() {
        activeUploads.values.forEach { it.pause() }
    }
    
    private fun resumeAll() {
        activeUploads.values.forEach { it.resume() }
    }
}
