package com.clarityboost.app.utils

import com.clarityboost.app.analytics.PerformanceTracker
import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadProgress(val bytesDownloaded: Long, val totalBytes: Long)

@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStoreSaver: MediaStoreSaver,
    private val notificationManager: DownloadNotificationManager,
    private val performanceTracker: PerformanceTracker
) {
    private val _downloadProgressFlow = MutableStateFlow(DownloadProgress(0, 0))
    val downloadProgressFlow: Flow<DownloadProgress> = _downloadProgressFlow.asStateFlow()

    suspend fun downloadEnhancedFile(jobId: String, userId: String, isVideo: Boolean = false): Result<File> = withContext(Dispatchers.IO) {
        val ext = if (isVideo) "mp4" else "jpg"
        val localFile = File(context.cacheDir, "enhanced_${jobId}.$ext")
        if (localFile.exists() && localFile.length() > 0L) {
            Result.success(localFile)
        } else {
            Result.failure(UnsupportedOperationException("Remote cloud media download is permanently decommissioned under Zero-Image-Egress architecture"))
        }
    }
    
    suspend fun downloadToGallery(jobId: String, userId: String, isVideo: Boolean = false): Result<Uri> {
        return Result.failure(UnsupportedOperationException("Remote cloud media download is permanently decommissioned under Zero-Image-Egress architecture"))
    }

    fun downloadToFile(jobId: String, destinationUri: Uri): Result<Unit> {
        return try {
            var cachedFile = File(context.cacheDir, "enhanced_${jobId}.jpg")
            if (!cachedFile.exists()) {
                cachedFile = File(context.cacheDir, "enhanced_${jobId}.mp4")
            }
            if (!cachedFile.exists()) {
                throw Exception("Enhanced file not found in cache")
            }
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                FileInputStream(cachedFile).use { input ->
                    input.copyTo(out)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
