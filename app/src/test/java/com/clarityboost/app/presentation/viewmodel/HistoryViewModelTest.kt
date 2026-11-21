package com.clarityboost.app.presentation.viewmodel

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.usecase.DeleteJobUseCase
import com.clarityboost.app.domain.usecase.GetProcessingHistoryUseCase
import com.clarityboost.app.domain.usecase.ToggleFavoriteUseCase
import com.google.common.util.concurrent.ListenableFuture
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import androidx.test.core.app.ApplicationProvider
import com.clarityboost.app.utils.MediaStoreSaver
import com.clarityboost.app.utils.DownloadManager
import android.net.Uri
import java.io.File
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HistoryViewModelTest {

    private val getProcessingHistoryUseCase = mock<GetProcessingHistoryUseCase>()
    private val processingHistoryRepository = mock<ProcessingHistoryRepository>()
    private val toggleFavoriteUseCase = mock<ToggleFavoriteUseCase>()
    private val deleteJobUseCase = mock<DeleteJobUseCase>()
    private val performanceTracker = mock<PerformanceTracker>()
    private val workManager = mock<WorkManager>()
    private val mediaStoreSaver = mock<MediaStoreSaver>()
    private val downloadManager = mock<DownloadManager>()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: HistoryViewModel

    private val sampleJobs = listOf(
        ProcessingHistory(
            jobId = "job_1",
            userId = "user_1",
            fileType = "image",
            enhancementType = "upscale",
            isFavorited = false
        ),
        ProcessingHistory(
            jobId = "job_2",
            userId = "user_1",
            fileType = "image",
            enhancementType = "restore_face",
            isFavorited = true
        ),
        ProcessingHistory(
            jobId = "job_3",
            userId = "user_1",
            fileType = "video",
            enhancementType = "upscale_video",
            isFavorited = false
        )
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        whenever(getProcessingHistoryUseCase("user_1")).thenReturn(flowOf(sampleJobs))
        kotlinx.coroutines.runBlocking {
            whenever(processingHistoryRepository.updateJobStatus(any(), any(), any(), any()))
                .thenReturn(Result.success(Unit))
            whenever(processingHistoryRepository.updateJob(any(), any()))
                .thenReturn(Result.success(Unit))
        }

        viewModel = HistoryViewModel(
            getProcessingHistoryUseCase = getProcessingHistoryUseCase,
            processingHistoryRepository = processingHistoryRepository,
            toggleFavoriteUseCase = toggleFavoriteUseCase,
            deleteJobUseCase = deleteJobUseCase,
            performanceTracker = performanceTracker,
            workManager = workManager,
            context = ApplicationProvider.getApplicationContext(),
            mediaStoreSaver = mediaStoreSaver,
            downloadManager = downloadManager,
            ioDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadHistory_successStateWithAllJobs() = runTest(testDispatcher) {
        viewModel.loadHistory("user_1")
        advanceUntilIdle()

        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Success)
        val success = state as HistoryUiState.Success
        assertEquals(3, success.jobs.size)
    }

    @Test
    fun filterByCategory_imagesOnly() = runTest(testDispatcher) {
        viewModel.loadHistory("user_1")
        advanceUntilIdle()

        viewModel.setCategoryFilter("Images")
        advanceUntilIdle()

        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Success)
        val success = state as HistoryUiState.Success
        assertEquals(2, success.jobs.size)
        assertTrue(success.jobs.all { it.fileType == "image" })
    }

    @Test
    fun filterByCategory_videosOnly() = runTest(testDispatcher) {
        viewModel.loadHistory("user_1")
        advanceUntilIdle()

        viewModel.setCategoryFilter("Videos")
        advanceUntilIdle()

        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Success)
        val success = state as HistoryUiState.Success
        assertEquals(1, success.jobs.size)
        assertEquals("job_3", success.jobs.first().jobId)
    }

    @Test
    fun filterByCategory_favoritesOnly() = runTest(testDispatcher) {
        viewModel.loadHistory("user_1")
        advanceUntilIdle()

        viewModel.setCategoryFilter("Favorites")
        advanceUntilIdle()

        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Success)
        val success = state as HistoryUiState.Success
        assertEquals(1, success.jobs.size)
        assertEquals("job_2", success.jobs.first().jobId)
        assertTrue(success.jobs.first().isFavorited)
    }

    @Test
    fun filterByType_enhancementTypeFiltering() = runTest(testDispatcher) {
        viewModel.loadHistory("user_1")
        advanceUntilIdle()

        viewModel.setFilter("user_1", "restore_face")
        advanceUntilIdle()

        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Success)
        val success = state as HistoryUiState.Success
        assertEquals(1, success.jobs.size)
        assertEquals("job_2", success.jobs.first().jobId)
    }

    @Test
    fun filter_noMatches_emitsEmptyState() = runTest(testDispatcher) {
        viewModel.loadHistory("user_1")
        advanceUntilIdle()

        viewModel.setFilter("user_1", "non_existent_type")
        advanceUntilIdle()

        val state = viewModel.historyState.value
        assertTrue(state is HistoryUiState.Empty)
    }

    @Test
    fun toggleFavorite_invokesUseCase() = runTest(testDispatcher) {
        viewModel.toggleFavorite("job_1", true)
        advanceUntilIdle()
        verify(toggleFavoriteUseCase).invoke("job_1", true)
    }

    @Test
    fun deleteJob_invokesUseCase() = runTest(testDispatcher) {
        viewModel.deleteJob("job_1")
        advanceUntilIdle()
        verify(deleteJobUseCase).invoke("job_1")
    }

    @Test
    fun reconcileStaleJobs_succeededWorkInfo_reconcilesToCompleted_notFailed() = runTest(testDispatcher) {
        val pendingJob = ProcessingHistory(
            jobId = "job_succ",
            userId = "user_1",
            status = "processing"
        )
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.SUCCEEDED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf("galleryUri" to "content://media/enhanced/123"))

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(listOf(mockWorkInfo))
        whenever(workManager.getWorkInfosForUniqueWork("enhancement_job_succ")).thenReturn(future)

        viewModel.reconcileStaleJobs(listOf(pendingJob))
        advanceUntilIdle()

        // Succeeded work must update status to completed with galleryUri, NEVER to failed!
        verify(processingHistoryRepository).updateJobStatus(
            jobId = "job_succ",
            status = "completed",
            localEnhancedPath = "content://media/enhanced/123"
        )
        verify(processingHistoryRepository, never()).updateJobStatus(
            jobId = "job_succ",
            status = "failed",
            errorMessage = "Enhancement interrupted"
        )
    }

    @Test
    fun reconcileStaleJobs_succeededWorkInfo_delayedUri_doesNotMarkFailed() = runTest(testDispatcher) {
        val pendingJob = ProcessingHistory(
            jobId = "job_delayed_uri",
            userId = "user_1",
            status = "processing",
            createdAt = Timestamp(Date(System.currentTimeMillis() - 180_000L))
        )
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.SUCCEEDED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf())

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(listOf(mockWorkInfo))
        whenever(workManager.getWorkInfosForUniqueWork("enhancement_job_delayed_uri")).thenReturn(future)

        viewModel.reconcileStaleJobs(listOf(pendingJob))
        advanceUntilIdle()

        // Succeeded work with delayed URI must not be marked failed based on old createdAt!
        verify(processingHistoryRepository, never()).updateJobStatus(
            eq("job_delayed_uri"),
            eq("failed"),
            anyOrNull(),
            anyOrNull()
        )
    }

    @Test
    fun reconcileStaleJobs_failedWorkInfo_reconcilesToFailed() = runTest(testDispatcher) {
        val pendingJob = ProcessingHistory(
            jobId = "job_fail",
            userId = "user_1",
            status = "processing"
        )
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.FAILED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf("error" to "Low memory killed"))

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(listOf(mockWorkInfo))
        whenever(workManager.getWorkInfosForUniqueWork("enhancement_job_fail")).thenReturn(future)

        viewModel.reconcileStaleJobs(listOf(pendingJob))
        advanceUntilIdle()

        verify(processingHistoryRepository).updateJobStatus(
            jobId = "job_fail",
            status = "failed",
            errorMessage = "Low memory killed"
        )
    }

    @Test
    fun reconcileStaleJobs_cancelledWorkInfo_reconcilesToCancelled() = runTest(testDispatcher) {
        val pendingJob = ProcessingHistory(
            jobId = "job_cancel",
            userId = "user_1",
            status = "processing"
        )
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.CANCELLED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf("error" to "User stopped enhancement"))

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(listOf(mockWorkInfo))
        whenever(workManager.getWorkInfosForUniqueWork("enhancement_job_cancel")).thenReturn(future)

        viewModel.reconcileStaleJobs(listOf(pendingJob))
        advanceUntilIdle()

        verify(processingHistoryRepository).updateJobStatus(
            jobId = "job_cancel",
            status = "cancelled",
            errorMessage = "User stopped enhancement"
        )
    }

    @Test
    fun reconcileStaleJobs_runningWorkInfo_updatesProgress() = runTest(testDispatcher) {
        val pendingJob = ProcessingHistory(
            jobId = "job_running",
            userId = "user_1",
            status = "processing",
            progress = 20
        )
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.RUNNING)
        whenever(mockWorkInfo.progress).thenReturn(workDataOf("progress" to 75))

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(listOf(mockWorkInfo))
        whenever(workManager.getWorkInfosForUniqueWork("enhancement_job_running")).thenReturn(future)

        viewModel.reconcileStaleJobs(listOf(pendingJob))
        advanceUntilIdle()

        verify(processingHistoryRepository).updateJob("job_running", mapOf("progress" to 75))
    }

    @Test
    fun reconcileStaleJobs_missingWorkInfo_oldJob_marksFailed() = runTest(testDispatcher) {
        // Job created 10 minutes ago
        val oldDate = Date(System.currentTimeMillis() - 600_000L)
        val staleJob = ProcessingHistory(
            jobId = "job_stale",
            userId = "user_1",
            status = "queued",
            createdAt = Timestamp(oldDate)
        )

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(emptyList())
        whenever(workManager.getWorkInfosForUniqueWork("enhancement_job_stale")).thenReturn(future)

        viewModel.reconcileStaleJobs(listOf(staleJob))
        advanceUntilIdle()

        verify(processingHistoryRepository).updateJobStatus(
            jobId = "job_stale",
            status = "failed",
            errorMessage = "Enhancement interrupted (process terminated)"
        )
    }

    @Test
    fun loadHistory_errorCanBeRetried() = runTest(testDispatcher) {
        whenever(getProcessingHistoryUseCase("retry_user")).thenReturn(flow {
            throw RuntimeException("Network error")
        })

        viewModel.loadHistory("retry_user")
        advanceUntilIdle()

        assertTrue(viewModel.historyState.value is HistoryUiState.Error)
        assertEquals("Network error", (viewModel.historyState.value as HistoryUiState.Error).message)

        // Now recover use case and retry without forceReload
        whenever(getProcessingHistoryUseCase("retry_user")).thenReturn(flowOf(sampleJobs))
        viewModel.loadHistory("retry_user", forceReload = false)
        advanceUntilIdle()

        assertTrue(viewModel.historyState.value is HistoryUiState.Success)
        assertEquals(3, (viewModel.historyState.value as HistoryUiState.Success).jobs.size)
    }

    @Test
    fun reconcileStaleJobs_nonLocalJob_skippedWithoutReconciliation() = runTest(testDispatcher) {
        val oldDate = Date(System.currentTimeMillis() - 600_000L)
        val nonLocalJob = ProcessingHistory(
            jobId = "job_cloud_remote",
            userId = "user_1",
            status = "processing",
            createdAt = Timestamp(oldDate),
            isLocalJob = false
        )

        viewModel.reconcileStaleJobs(listOf(nonLocalJob))
        advanceUntilIdle()

        // Non-local job must not be queried via local WorkManager or marked failed
        verify(workManager, never()).getWorkInfosByTag("enhancement_job_cloud_remote")
        verify(workManager, never()).getWorkInfosForUniqueWork("enhancement_job_cloud_remote")
        verify(processingHistoryRepository, never()).updateJobStatus(
            eq("job_cloud_remote"),
            any(),
            anyOrNull(),
            anyOrNull()
        )
    }

    @Test
    fun reconcileStaleJobs_resolvesByTagInGlobalQueue() = runTest(testDispatcher) {
        val pendingJob = ProcessingHistory(
            jobId = "job_global_queue",
            userId = "user_1",
            status = "processing",
            isLocalJob = true
        )
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.SUCCEEDED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf("galleryUri" to "content://media/external/images/media/999"))

        val tagFuture = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(tagFuture.get()).thenReturn(listOf(mockWorkInfo))
        whenever(workManager.getWorkInfosByTag("enhancement_job_global_queue")).thenReturn(tagFuture)

        viewModel.reconcileStaleJobs(listOf(pendingJob))
        advanceUntilIdle()

        verify(processingHistoryRepository).updateJobStatus(
            jobId = "job_global_queue",
            status = "completed",
            localEnhancedPath = "content://media/external/images/media/999"
        )
    }

    @Test
    fun downloadJob_withLocalPrivateFile_exportsToMediaStore() = runTest {
        val tempFile = File.createTempFile("enhanced_test", ".png")
        tempFile.writeText("image_data")
        val job = ProcessingHistory(
            jobId = "job_dl_local",
            userId = "user_1",
            localEnhancedPath = tempFile.absolutePath,
            fileType = "image"
        )
        val expectedUri = Uri.parse("content://media/external/images/media/3333")
        whenever(mediaStoreSaver.saveImageToGallery(any(), any())).thenReturn(Result.success(expectedUri))

        var callbackSuccess = false
        var callbackMsg = ""
        viewModel.downloadJob(job) { success, msg ->
            callbackSuccess = success
            callbackMsg = msg
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue("Download must succeed for valid local file", callbackSuccess)
        assertTrue("Callback message must indicate gallery save", callbackMsg.contains("Saved to device gallery"))
        verify(mediaStoreSaver).saveImageToGallery(eq(tempFile), any())
        verify(processingHistoryRepository).updateJobStatus(
            jobId = eq("job_dl_local"),
            status = eq("completed"),
            localEnhancedPath = eq(expectedUri.toString()),
            errorMessage = anyOrNull()
        )
        tempFile.delete()
    }

    @Test
    fun downloadJob_withRemoteUrl_downloadsViaDownloadManager() = runTest {
        val job = ProcessingHistory(
            jobId = "job_dl_remote",
            userId = "user_1",
            localEnhancedPath = null,
            enhancedFileUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/img.jpg",
            fileType = "image"
        )
        val expectedUri = Uri.parse("content://media/external/images/media/4444")
        whenever(downloadManager.downloadToGallery(eq("job_dl_remote"), eq("user_1"), eq(false)))
            .thenReturn(Result.success(expectedUri))

        var callbackSuccess = false
        var callbackMsg = ""
        viewModel.downloadJob(job) { success, msg ->
            callbackSuccess = success
            callbackMsg = msg
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue("Download must succeed for remote URL", callbackSuccess)
        verify(downloadManager).downloadToGallery(eq("job_dl_remote"), eq("user_1"), eq(false))
    }
}
