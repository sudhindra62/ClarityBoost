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
        // FUTURE PREMIUM: enable cloudStorageForMedia for cross-device sync
        if (com.clarityboost.app.utils.AppFeatureFlags.cloudStorageForMedia) {
            val trace = performanceTracker.startTrace("file_upload_time")
            val startTime = System.currentTimeMillis()
            return try {
                val storageRef = firebaseStorage.reference.child(storagePath)
                
                // Check file size for chunked upload vs direct
                val file = File(localUri.path ?: "")
                if (file.exists()) {
                    val size = file.length()
                    performanceTracker.incrementMetric(trace, "file_size_bytes", size)
                }
                // Note: Firebase Storage Android SDK handles chunked resumes internally for large files
                // when using putFile. It uses resumable uploads by default.
                
                val uploadTask = storageRef.putFile(localUri)
                activeUploads[jobId] = uploadTask
                
                uploadTask.addOnProgressListener { taskSnapshot ->
                    val progress = (100.0 * taskSnapshot.bytesTransferred) / taskSnapshot.totalByteCount
                    onProgress(progress.toFloat() / 100f)
                }
                
                uploadTask.await()
                val downloadUrl = storageRef.downloadUrl.await().toString()
                
                activeUploads.remove(jobId)

                val durationMs = System.currentTimeMillis() - startTime
                val kbps = if (durationMs > 0 && file.exists()) ((file.length() / 1024f) / (durationMs / 1000f)).toLong() else 0L
                performanceTracker.incrementMetric(trace, "upload_speed_kbps", kbps)
                performanceTracker.stopTrace(trace)
                
                Result.success(downloadUrl)
            } catch (e: Exception) {
                activeUploads.remove(jobId)
                performanceTracker.stopTrace(trace)
                Result.failure(e)
            }
        } else {
            return Result.success(localUri.toString())
        }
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
