package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.analytics.PerformanceDashboardHelper
import com.google.firebase.perf.metrics.Trace
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.utils.DownloadManager
import com.clarityboost.app.utils.ShareManager
import com.clarityboost.app.ads.AdManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import com.clarityboost.app.ads.SmartInterstitialManager
import com.clarityboost.app.data.billing.BillingManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

sealed class JobUiState {
    object Loading : JobUiState()
    data class Processing(val progress: Int, val job: ProcessingHistory) : JobUiState()
    data class Completed(val job: ProcessingHistory) : JobUiState()
    data class Failed(val error: String, val job: ProcessingHistory?) : JobUiState()
}

sealed class DownloadState {
    object IDLE : DownloadState()
    data class DOWNLOADING(val progress: Int) : DownloadState()
    object SAVED : DownloadState()
    data class ERROR(val message: String) : DownloadState()
}

@HiltViewModel
class ResultViewModel @Inject constructor(
    private val repository: ProcessingHistoryRepository,
    private val downloadManager: DownloadManager,
    private val shareManager: ShareManager,
    private val watermarkManager: com.clarityboost.app.utils.WatermarkManager,
    val adManager: AdManager,
    private val performanceTracker: PerformanceTracker,
    val smartInterstitialManager: SmartInterstitialManager,
    val billingManager: BillingManager
) : ViewModel() {

    private val _jobState = MutableStateFlow<JobUiState>(JobUiState.Loading)
    val jobState: StateFlow<JobUiState> = _jobState.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.IDLE)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()
    
    private val _hasWatermarkRemoved = MutableStateFlow(false)
    val hasWatermarkRemoved: StateFlow<Boolean> = _hasWatermarkRemoved.asStateFlow()

    private var currentJobId: String? = null
    
    private var queueTrace: Trace? = null
    private var processingTrace: Trace? = null
    private var lastStatus: String? = null

    init {
        checkUserWatermarkStatus()
    }
    
    fun checkUserWatermarkStatus() {
        val auth = FirebaseAuth.getInstance()
        val userId = auth.currentUser?.uid ?: return
        val firestore = FirebaseFirestore.getInstance()
        firestore.collection("users").document(userId)
            .get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    _hasWatermarkRemoved.value = doc.getBoolean("watermarkRemoved") ?: false
                }
            }
    }

    fun loadJob(jobId: String) {
        currentJobId = jobId
        viewModelScope.launch {
            repository.observeJob(jobId).collect { job ->
                if (job == null) {
                    _jobState.value = JobUiState.Failed("Job not found", null)
                } else {
                    // Performance tracing logic
                    if (lastStatus == null) {
                        if (job.status.lowercase() == "queued" || job.status.lowercase() == "uploading") {
                            queueTrace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_ENHANCEMENT_QUEUE_WAIT)
                        } else if (job.status.lowercase() == "processing") {
                            processingTrace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_ENHANCEMENT_PROCESSING)
                        }
                    } else if (lastStatus != job.status) {
                        if (job.status.lowercase() == "processing") {
                            queueTrace?.let { performanceTracker.stopTrace(it) }
                            queueTrace = null
                            processingTrace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_ENHANCEMENT_PROCESSING)
                        } else if (job.status.lowercase() == "completed" || job.status.lowercase() == "failed") {
                            queueTrace?.let { performanceTracker.stopTrace(it) }
                            processingTrace?.let { performanceTracker.stopTrace(it) }
                            queueTrace = null
                            processingTrace = null
                        }
                    }
                    lastStatus = job.status
                    
                    when (job.status.lowercase()) {
                        "queued", "processing", "uploading" -> {
                            _jobState.value = JobUiState.Processing(job.progress, job)
                        }
                        "completed" -> {
                            if (_jobState.value !is JobUiState.Completed) {
                                viewModelScope.launch {
                                    kotlinx.coroutines.delay(500L)
                                    smartInterstitialManager.checkAndTriggerPrompt()
                                }
                            }
                            _jobState.value = JobUiState.Completed(job)
                        }
                        "failed" -> {
                            _jobState.value = JobUiState.Failed(job.errorMessage ?: "Unknown error", job)
                        }
                    }
                }
            }
        }
    }

    fun downloadToGallery(userId: String, isVideo: Boolean, isLocalJob: Boolean = false) {
        val jobId = currentJobId ?: return
        if (isLocalJob) {
            _downloadState.value = DownloadState.SAVED
            return
        }
        viewModelScope.launch {
            _downloadState.value = DownloadState.DOWNLOADING(0)
            
            // Launch a secondary coroutine to track progress
            launch {
                downloadManager.downloadProgressFlow.collect { progress ->
                    if (progress.totalBytes > 0) {
                        val pct = (progress.bytesDownloaded * 100 / progress.totalBytes).toInt()
                        if (_downloadState.value is DownloadState.DOWNLOADING) {
                            _downloadState.value = DownloadState.DOWNLOADING(pct)
                        }
                    }
                }
            }
            
            val result = downloadManager.downloadToGallery(jobId, userId, isVideo)
            if (result.isSuccess) {
                _downloadState.value = DownloadState.SAVED
            } else {
                _downloadState.value = DownloadState.ERROR(result.exceptionOrNull()?.message ?: "Failed to save")
            }
        }
    }

    private fun processShareWithWatermark(uri: Uri, context: Context, isVideo: Boolean, shareAction: (Uri) -> Unit) {
        if (isVideo) {
            shareAction(uri)
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val isPremium = adManager.isPremiumUser.first()
            if (isPremium) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    shareAction(uri)
                }
            } else {
                try {
                    val originalBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                        android.graphics.ImageDecoder.decodeBitmap(source)
                    } else {
                        android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    val watermarkedBitmap = watermarkManager.addWatermark(originalBitmap)
                    val outputDir = java.io.File(context.cacheDir, "share_watermarks")
                    outputDir.mkdirs()
                    val tempFile = java.io.File.createTempFile("share_", ".jpg", outputDir)
                    java.io.FileOutputStream(tempFile).use { out ->
                        watermarkedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    val tempUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(tempUri)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(uri) // fallback
                    }
                }
            }
        }
    }

    fun shareImage(uri: Uri, context: Context, isVideo: Boolean) {
        processShareWithWatermark(uri, context, isVideo) { finalUri ->
            if (isVideo) {
                shareManager.shareVideo(finalUri, context)
            } else {
                shareManager.shareImage(finalUri, context)
            }
        }
    }

    fun shareToWhatsApp(uri: Uri, context: Context) {
        processShareWithWatermark(uri, context, false) { finalUri ->
            shareManager.shareToWhatsApp(finalUri, context)
        }
    }

    fun shareToInstagram(uri: Uri, context: Context) {
        processShareWithWatermark(uri, context, false) { finalUri ->
            shareManager.shareToInstagram(finalUri, context)
        }
    }

    fun toggleFavorite(jobId: String, currentStatus: Boolean) {
        viewModelScope.launch {
            repository.toggleFavorite(jobId, !currentStatus)
        }
    }

    fun cancelJob() {
        if (currentJobId == null) return
        // Implement cancel/refund logic
    }

    fun retryJob() {
        // Implement retry logic (refund credit, requeue, etc)
        // Or trigger a new intent to restart flow
    }
}
