package com.clarityboost.app.utils

import com.clarityboost.app.analytics.PerformanceTracker
import android.content.Context
import android.net.Uri
import com.google.firebase.storage.FirebaseStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadProgress(val bytesDownloaded: Long, val totalBytes: Long)

@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseStorage: FirebaseStorage,
    private val mediaStoreSaver: MediaStoreSaver,
    private val notificationManager: DownloadNotificationManager,
    private val performanceTracker: PerformanceTracker
) {
    private val _downloadProgressFlow = MutableStateFlow(DownloadProgress(0, 0))
    val downloadProgressFlow: Flow<DownloadProgress> = _downloadProgressFlow.asStateFlow()

    suspend fun downloadEnhancedFile(jobId: String, userId: String, isVideo: Boolean = false): Result<File> = withContext(Dispatchers.IO) {
        val trace = performanceTracker.startTrace("file_download_time")
        try {
            val ext = if (isVideo) "mp4" else "jpg"
            val storagePath = "enhanced/$userId/$jobId/enhanced.$ext"
            val storageRef = firebaseStorage.reference.child(storagePath)

            val localFile = File(context.cacheDir, "enhanced_${jobId}.$ext")
            
            notificationManager.showProgress(0)

            val task = storageRef.getFile(localFile)
            
            task.addOnProgressListener { snapshot ->
                if (snapshot.totalByteCount > 0) {
                    val progress = (100f * snapshot.bytesTransferred / snapshot.totalByteCount).toInt()
                    _downloadProgressFlow.value = DownloadProgress(snapshot.bytesTransferred, snapshot.totalByteCount)
                    notificationManager.showProgress(progress)
                }
            }
            
            task.await()
            notificationManager.showProgress(100)
            performanceTracker.stopTrace(trace)
            Result.success(localFile)
        } catch (e: Exception) {
            notificationManager.showError(e.message ?: "Download failed")
            performanceTracker.stopTrace(trace)
            Result.failure(e)
        }
    }
    
    suspend fun downloadToGallery(jobId: String, userId: String, isVideo: Boolean = false): Result<Uri> {
        return try {
            val ext = if (isVideo) "mp4" else "jpg"
            
            val fileResult = downloadEnhancedFile(jobId, userId, isVideo)
            if (fileResult.isSuccess) {
                val localFile = fileResult.getOrNull()!!
                val resultUri = if (isVideo) {
                    mediaStoreSaver.saveVideoToGallery(localFile, "ClarityBoost_${System.currentTimeMillis()}.$ext")
                } else {
                    mediaStoreSaver.saveImageToGallery(localFile, "ClarityBoost_${System.currentTimeMillis()}.$ext")
                }
                
                if (resultUri.isSuccess) {
                    notificationManager.showCompleted(resultUri.getOrNull())
                } else {
                    notificationManager.showError(resultUri.exceptionOrNull()?.message ?: "Failed to save to gallery")
                }
                
                resultUri
            } else {
                Result.failure(fileResult.exceptionOrNull() ?: Exception("Download failed"))
            }
        } catch (e: Exception) {
            notificationManager.showError(e.message ?: "Failed to download")
            Result.failure(e)
        }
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
