package com.clarityboost.app.presentation.viewmodel

import android.app.NotificationManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.clarityboost.app.analytics.PerformanceDashboardHelper
import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.utils.MediaStoreSaver
import com.clarityboost.app.utils.DownloadManager
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.usecase.DeleteJobUseCase
import com.clarityboost.app.domain.usecase.GetProcessingHistoryUseCase
import com.clarityboost.app.domain.usecase.ToggleFavoriteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import javax.inject.Inject

sealed class HistoryUiState {
    object Loading : HistoryUiState()
    data class Success(val jobs: List<ProcessingHistory>) : HistoryUiState()
    object Empty : HistoryUiState()
    data class Error(val message: String) : HistoryUiState()
}

sealed class FavoritesUiState {
    object Loading : FavoritesUiState()
    data class Success(val jobs: List<ProcessingHistory>) : FavoritesUiState()
    object Empty : FavoritesUiState()
    data class Error(val message: String) : FavoritesUiState()
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val getProcessingHistoryUseCase: GetProcessingHistoryUseCase,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val toggleFavoriteUseCase: ToggleFavoriteUseCase,
    private val deleteJobUseCase: DeleteJobUseCase,
    private val performanceTracker: PerformanceTracker,
    private val workManager: WorkManager,
    @ApplicationContext private val context: Context? = null,
    private val mediaStoreSaver: MediaStoreSaver? = null,
    private val downloadManager: DownloadManager? = null
) : ViewModel() {

    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    constructor(
        getProcessingHistoryUseCase: GetProcessingHistoryUseCase,
        processingHistoryRepository: ProcessingHistoryRepository,
        toggleFavoriteUseCase: ToggleFavoriteUseCase,
        deleteJobUseCase: DeleteJobUseCase,
        performanceTracker: PerformanceTracker,
        workManager: WorkManager? = null,
        context: Context? = null,
        mediaStoreSaver: MediaStoreSaver? = null,
        downloadManager: DownloadManager? = null,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : this(
        getProcessingHistoryUseCase = getProcessingHistoryUseCase,
        processingHistoryRepository = processingHistoryRepository,
        toggleFavoriteUseCase = toggleFavoriteUseCase,
        deleteJobUseCase = deleteJobUseCase,
        performanceTracker = performanceTracker,
        workManager = workManager ?: (context?.let { WorkManager.getInstance(it) } ?: throw IllegalArgumentException("WorkManager must be provided")),
        context = context,
        mediaStoreSaver = mediaStoreSaver,
        downloadManager = downloadManager
    ) {
        this.ioDispatcher = ioDispatcher
    }

    private val _historyState = MutableStateFlow<HistoryUiState>(HistoryUiState.Loading)
    val historyState: StateFlow<HistoryUiState> = _historyState.asStateFlow()

    private val _favoritesState = MutableStateFlow<FavoritesUiState>(FavoritesUiState.Loading)
    val favoritesState: StateFlow<FavoritesUiState> = _favoritesState.asStateFlow()

    private val _filterType = MutableStateFlow<String?>(null)
    val filterType: StateFlow<String?> = _filterType.asStateFlow()

    private val _categoryFilter = MutableStateFlow("All")
    val categoryFilter: StateFlow<String> = _categoryFilter.asStateFlow()

    private val _rawJobs = MutableStateFlow<List<ProcessingHistory>?>(null)
    private val _historyError = MutableStateFlow<String?>(null)
    private var initializedUserId: String? = null
    private var historyCollectionJob: Job? = null
    private val activeReconcilingJobs = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        viewModelScope.launch {
            combine(_rawJobs, _categoryFilter, _filterType, _historyError) { jobs, category, type, error ->
                if (error != null) {
                    HistoryUiState.Error(error)
                } else if (jobs == null) {
                    HistoryUiState.Loading
                } else {
                    var filtered = jobs
                    if (category.equals("Images", ignoreCase = true)) {
                        filtered = filtered.filter { it.fileType.isEmpty() || it.fileType.equals("image", ignoreCase = true) }
                    } else if (category.equals("Videos", ignoreCase = true)) {
                        filtered = filtered.filter { it.fileType.equals("video", ignoreCase = true) }
                    } else if (category.equals("Favorites", ignoreCase = true)) {
                        filtered = filtered.filter { it.isFavorited }
                    }

                    if (type != null) {
                        filtered = filtered.filter { it.enhancementType.equals(type, ignoreCase = true) }
                    }

                    if (filtered.isEmpty()) {
                        HistoryUiState.Empty
                    } else {
                        HistoryUiState.Success(filtered)
                    }
                }
            }.collect { state ->
                _historyState.value = state
            }
        }
    }

    fun setCategoryFilter(category: String) {
        _categoryFilter.value = category
    }

    fun loadHistory(userId: String, forceReload: Boolean = false) {
        if (!forceReload && initializedUserId == userId && _historyError.value == null) return
        initializedUserId = userId

        historyCollectionJob?.cancel()
        _historyError.value = null

        val trace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_HISTORY_SCREEN_LOAD)
        var isFirstLoad = true

        historyCollectionJob = viewModelScope.launch {
            if (_rawJobs.value == null) {
                _historyState.value = HistoryUiState.Loading
            }
            getProcessingHistoryUseCase(userId)
                .catch { e ->
                    initializedUserId = null
                    _historyError.value = e.message ?: "Failed to load history"
                    if (isFirstLoad) { performanceTracker.stopTrace(trace); isFirstLoad = false }
                }
                .collect { jobs ->
                    if (isFirstLoad) { performanceTracker.stopTrace(trace); isFirstLoad = false }
                    _historyError.value = null
                    _rawJobs.value = jobs
                    reconcileStaleJobs(jobs)
                }
        }
    }

    internal fun reconcileStaleJobs(jobs: List<ProcessingHistory>) {
        val wm = workManager
        viewModelScope.launch(ioDispatcher) {
            val pendingJobs = jobs.filter {
                it.status.equals("queued", ignoreCase = true) || it.status.equals("processing", ignoreCase = true)
            }
            for (job in pendingJobs) {
                val isLocal = job.isLocalJob || !job.originalLocalUri.isNullOrBlank() || job.originalFileUrl.startsWith("content://") || job.originalFileUrl.startsWith("file://")
                if (!isLocal) {
                    continue
                }
                if (!activeReconcilingJobs.add(job.jobId)) {
                    continue
                }
                val notifId = (job.jobId.hashCode() and 0x7FFFFFFF) % 100000 + 1000
                try {
                    // Check if enhanced result file already exists on disk or MediaStore
                    val existingPath = job.localEnhancedPath ?: job.enhancedFileUrl
                    val isFileValid = if (!existingPath.isNullOrBlank()) {
                        if (existingPath.startsWith("content://")) {
                            try {
                                context?.contentResolver?.openInputStream(android.net.Uri.parse(existingPath))?.use {
                                    it.available() > 0 || it.read() != -1
                                } ?: false
                            } catch (_: Throwable) { false }
                        } else {
                            try {
                                val file = java.io.File(existingPath)
                                file.exists() && file.length() > 0L
                            } catch (_: Throwable) { false }
                        }
                    } else false

                    if (isFileValid) {
                        val updateResult = processingHistoryRepository.updateJobStatus(
                            jobId = job.jobId,
                            status = "completed",
                            localEnhancedPath = existingPath
                        )
                        if (updateResult.isSuccess) {
                            android.util.Log.i("ClarityBoostAI", "Reconciled job with existing enhanced file to completed jobId=${job.jobId}")
                            cancelNotification(notifId)
                            continue
                        }
                    }

                    var queryFailed = false
                    val workInfos = try {
                        val uniqueList = try { wm.getWorkInfosForUniqueWork("enhancement_${job.jobId}").get() } catch (_: Throwable) {
                            null
                        }
                        if (!uniqueList.isNullOrEmpty()) {
                            uniqueList
                        } else {
                            val tagJob = try { wm.getWorkInfosByTag("enhancement_job_${job.jobId}").get() } catch (_: Throwable) { null }
                            if (!tagJob.isNullOrEmpty()) {
                                tagJob
                            } else {
                                val tagPlain = try { wm.getWorkInfosByTag("enhancement_${job.jobId}").get() } catch (_: Throwable) { null }
                                tagPlain
                            }
                        }
                    } catch (_: Throwable) {
                        queryFailed = true
                        null
                    }

                    if (queryFailed) {
                        android.util.Log.w("ClarityBoostAI", "WorkManager query failed for jobId=${job.jobId}; skipping reconciliation to prevent false failure")
                        continue
                    }

                    val activeWork = workInfos?.firstOrNull()
                    if (activeWork != null) {
                        when (activeWork.state) {
                            WorkInfo.State.SUCCEEDED -> {
                                val galleryUri = activeWork.outputData.getString("galleryUri") ?: job.localEnhancedPath
                                if (!galleryUri.isNullOrBlank()) {
                                    val updateResult = processingHistoryRepository.updateJobStatus(
                                        jobId = job.jobId,
                                        status = "completed",
                                        localEnhancedPath = galleryUri
                                    )
                                    if (updateResult.isSuccess) {
                                        android.util.Log.i("ClarityBoostAI", "Reconciled job to completed jobId=${job.jobId} uri=$galleryUri")
                                        cancelNotification(notifId)
                                    }
                                } else {
                                    android.util.Log.w("ClarityBoostAI", "WorkInfo SUCCEEDED for jobId=${job.jobId} but output URI not yet available")
                                }
                            }
                            WorkInfo.State.FAILED -> {
                                val errorReason = activeWork.outputData.getString("error") ?: "Enhancement failed"
                                processingHistoryRepository.updateJobStatus(
                                    jobId = job.jobId,
                                    status = "failed",
                                    errorMessage = errorReason
                                )
                                cancelNotification(notifId)
                                android.util.Log.i("ClarityBoostAI", "Reconciled job to failed jobId=${job.jobId} reason=$errorReason")
                            }
                            WorkInfo.State.CANCELLED -> {
                                val cancelReason = activeWork.outputData.getString("error") ?: "Enhancement cancelled"
                                processingHistoryRepository.updateJobStatus(
                                    jobId = job.jobId,
                                    status = "cancelled",
                                    errorMessage = cancelReason
                                )
                                cancelNotification(notifId)
                                android.util.Log.i("ClarityBoostAI", "Reconciled job to cancelled jobId=${job.jobId} reason=$cancelReason")
                            }
                            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                                if (!job.status.equals("queued", ignoreCase = true)) {
                                    processingHistoryRepository.updateJobStatus(job.jobId, "queued")
                                }
                            }
                            WorkInfo.State.RUNNING -> {
                                if (!job.status.equals("processing", ignoreCase = true)) {
                                    processingHistoryRepository.updateJobStatus(job.jobId, "processing")
                                }
                                val currentProgress = activeWork.progress.getInt("progress", 0)
                                if (currentProgress > job.progress) {
                                    processingHistoryRepository.updateJob(job.jobId, mapOf("progress" to currentProgress))
                                }
                            }
                        }
                    } else {
                        // WorkInfo is definitively missing from WorkManager (query succeeded and returned empty list)
                        val jobTime = try { job.createdAt.toDate().time } catch (_: Throwable) { 0L }
                        val jobAgeMs = if (jobTime > 0L) System.currentTimeMillis() - jobTime else Long.MAX_VALUE
                        if (jobAgeMs > 60_000L) {
                            val errorReason = "Enhancement interrupted (process terminated)"
                            processingHistoryRepository.updateJobStatus(
                                jobId = job.jobId,
                                status = "failed",
                                errorMessage = errorReason
                            )
                            cancelNotification(notifId)
                            android.util.Log.w("ClarityBoostAI", "Reconciled stale missing job to failed jobId=${job.jobId}")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("ClarityBoostAI", "Failed to reconcile job state jobId=${job.jobId}: ${e.message}")
                } finally {
                    activeReconcilingJobs.remove(job.jobId)
                }
            }
        }
    }

    private fun cancelNotification(notifId: Int) {
        try {
            val nm = context?.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notifId)
        } catch (_: Exception) {}
    }

    fun loadFavorites(userId: String) {
        viewModelScope.launch {
            _favoritesState.value = FavoritesUiState.Loading
            processingHistoryRepository.getFavoritedJobs(userId)
                .catch { e -> _favoritesState.value = FavoritesUiState.Error(e.message ?: "Unknown error") }
                .collect { jobs ->
                    if (jobs.isEmpty()) {
                        _favoritesState.value = FavoritesUiState.Empty
                    } else {
                        _favoritesState.value = FavoritesUiState.Success(jobs)
                    }
                }
        }
    }

    fun toggleFavorite(jobId: String, isFavorited: Boolean) {
        viewModelScope.launch {
            toggleFavoriteUseCase(jobId, isFavorited)
        }
    }

    fun deleteJob(jobId: String) {
        viewModelScope.launch {
            deleteJobUseCase(jobId)
        }
    }

    fun setFilter(userId: String, type: String?) {
        _filterType.value = type
        loadHistory(userId, forceReload = true)
    }

    fun downloadJob(job: ProcessingHistory, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            val ctx = context
            val localPath = job.localEnhancedPath
            val isVideo = job.fileType.equals("video", ignoreCase = true)

            // 1. If localEnhancedPath is a content:// URI, verify it is still accessible
            if (!localPath.isNullOrBlank() && localPath.startsWith("content://")) {
                val isReadable = try {
                    ctx?.contentResolver?.openInputStream(android.net.Uri.parse(localPath))?.use {
                        it.available() > 0 || it.read() != -1
                    } ?: false
                } catch (_: Throwable) { false }

                if (isReadable) {
                    withContext(Dispatchers.Main) {
                        onResult(true, "Already saved to device gallery")
                    }
                    return@launch
                }
            }

            // 2. If localEnhancedPath is a local file (e.g. cache or private filesDir), export to MediaStore
            val localFile = if (!localPath.isNullOrBlank() && !localPath.startsWith("content://")) {
                val filePath = if (localPath.startsWith("file://")) android.net.Uri.parse(localPath).path ?: "" else localPath
                val f = java.io.File(filePath)
                if (f.exists() && f.length() > 0L) f else null
            } else null

            if (localFile != null && mediaStoreSaver != null) {
                val ext = if (isVideo) "mp4" else if (localFile.extension.equals("png", true)) "png" else "jpg"
                val displayName = "ClarityBoost_${job.jobId}.${ext}"
                val saveResult = if (isVideo) {
                    mediaStoreSaver.saveVideoToGallery(localFile, displayName)
                } else {
                    mediaStoreSaver.saveImageToGallery(localFile, displayName)
                }

                saveResult.fold(
                    onSuccess = { uri: Uri ->
                        processingHistoryRepository.updateJobStatus(
                            jobId = job.jobId,
                            status = "completed",
                            localEnhancedPath = uri.toString()
                        )
                        withContext(Dispatchers.Main) {
                            onResult(true, "Saved to device gallery")
                        }
                    },
                    onFailure = { err: Throwable ->
                        withContext(Dispatchers.Main) {
                            onResult(false, "Failed to save to gallery: ${err.message}")
                        }
                    }
                )
                return@launch
            }

            // 3. If enhancedFileUrl is a remote cloud URL, download via DownloadManager
            val remoteUrl = job.enhancedFileUrl
            if (!remoteUrl.isNullOrBlank() && downloadManager != null) {
                withContext(Dispatchers.Main) {
                    onResult(true, "Downloading to gallery...")
                }
                val downloadResult = downloadManager.downloadToGallery(job.jobId, job.userId, isVideo)
                downloadResult.fold(
                    onSuccess = { uri: Uri ->
                        processingHistoryRepository.updateJobStatus(
                            jobId = job.jobId,
                            status = "completed",
                            localEnhancedPath = uri.toString()
                        )
                        withContext(Dispatchers.Main) {
                            onResult(true, "Downloaded to device gallery")
                        }
                    },
                    onFailure = { err: Throwable ->
                        withContext(Dispatchers.Main) {
                            onResult(false, "Download failed: ${err.message}")
                        }
                    }
                )
                return@launch
            }

            withContext(Dispatchers.Main) {
                onResult(false, "No enhanced media available to download")
            }
        }
    }
}
