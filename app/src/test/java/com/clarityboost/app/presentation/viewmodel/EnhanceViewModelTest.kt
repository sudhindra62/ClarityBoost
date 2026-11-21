package com.clarityboost.app.presentation.viewmodel

import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.data.WorkStateRepository
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.usecase.EnhanceImageUseCase
import com.clarityboost.app.domain.usecase.StartEnhancementUseCase
import com.clarityboost.app.engagement.RatingPromptManager
import com.clarityboost.app.utils.NetworkResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EnhanceViewModelTest {

    private val enhanceImageUseCase = mock<EnhanceImageUseCase>()
    private val ratingPromptManager = mock<RatingPromptManager>()
    private val startEnhancementUseCase = mock<StartEnhancementUseCase>()
    private val workManager = mock<WorkManager>()
    private val workStateRepository = mock<WorkStateRepository>()
    private val enhancementSubmissionService = mock<com.clarityboost.app.domain.manager.EnhancementSubmissionService>()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: EnhanceViewModel
    private val defaultWorkId = UUID.randomUUID()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val emptyFuture = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(emptyFuture.get()).thenReturn(emptyList())
        whenever(workManager.getWorkInfosByTag("clarityboost_inference")).thenReturn(emptyFuture)
        whenever(workManager.getWorkInfoByIdFlow(any())).thenReturn(flowOf(null))

        kotlinx.coroutines.runBlocking {
            whenever(enhancementSubmissionService.submitEnhancement(any()))
                .thenReturn(Result.success(com.clarityboost.app.domain.manager.SubmissionResult("job_test_789", defaultWorkId)))
            whenever(startEnhancementUseCase.execute(any(), any(), any(), any(), any()))
                .thenReturn(Result.success("job_default"))
        }

        viewModel = EnhanceViewModel(
            enhanceImageUseCase = enhanceImageUseCase,
            ratingPromptManager = ratingPromptManager,
            startEnhancementUseCase = startEnhancementUseCase,
            workManager = workManager,
            workStateRepository = workStateRepository,
            enhancementSubmissionService = enhancementSubmissionService,
            ioDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun setSelectedImage_updatesState() {
        val testUri = Uri.parse("content://media/external/images/media/123")
        viewModel.setSelectedImage(testUri)
        assertEquals(testUri, viewModel.selectedImageUri.value)
    }

    @Test
    fun setSelectedType_updatesState() {
        viewModel.setSelectedType(EnhancementType.FACE_RESTORE)
        assertEquals(EnhancementType.FACE_RESTORE, viewModel.selectedType.value)

        viewModel.setSelectedType(EnhancementType.UPSCALE)
        assertEquals(EnhancementType.UPSCALE, viewModel.selectedType.value)
    }

    @Test
    fun startProductionEnhancement_enqueuesWorkAndEmitsJobId() = runTest(testDispatcher) {
        val testUri = Uri.parse("content://media/external/images/media/456")
        viewModel.setSelectedImage(testUri)

        viewModel.startProductionEnhancement(EnhancementType.UPSCALE)
        advanceUntilIdle()

        assertEquals("job_test_789", viewModel.processingJobId.value)
        verify(enhancementSubmissionService).submitEnhancement(any())

        viewModel.onProcessingNavigationHandled()
        assertNull(viewModel.processingJobId.value)
    }

    @Test
    fun legacyEnhanceImage_delegatesToProductionEnhancement() = runTest(testDispatcher) {
        val testUri = Uri.parse("content://media/external/images/media/777")
        viewModel.setSelectedImage(testUri)

        viewModel.enhanceImage()
        advanceUntilIdle()

        assertEquals("job_test_789", viewModel.processingJobId.value)
        verify(enhancementSubmissionService).submitEnhancement(any())
    }

    @Test
    fun enhancementState_releasesLoading_onWorkSucceeded() = runTest(testDispatcher) {
        val workId = UUID.randomUUID()
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.SUCCEEDED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf("jobId" to "job_succ_123"))

        whenever(workManager.getWorkInfoByIdFlow(workId)).thenReturn(flowOf(mockWorkInfo))

        viewModel.observeWorkState(workId)
        advanceUntilIdle()

        val state = viewModel.enhancementState.value
        assertTrue("Expected Success state after work SUCCEEDED", state is NetworkResult.Success)
        assertEquals("job_succ_123", (state as NetworkResult.Success).data)
    }

    @Test
    fun enhancementState_releasesLoading_onWorkFailed() = runTest(testDispatcher) {
        val workId = UUID.randomUUID()
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.FAILED)
        whenever(mockWorkInfo.outputData).thenReturn(workDataOf("error" to "Out of memory during enhancement"))

        whenever(workManager.getWorkInfoByIdFlow(workId)).thenReturn(flowOf(mockWorkInfo))

        viewModel.observeWorkState(workId)
        advanceUntilIdle()

        val state = viewModel.enhancementState.value
        assertTrue("Expected Error state after work FAILED", state is NetworkResult.Error)
        assertEquals("Out of memory during enhancement", (state as NetworkResult.Error).message)
    }

    @Test
    fun enhancementState_releasesLoading_onWorkCancelled() = runTest(testDispatcher) {
        val workId = UUID.randomUUID()
        val mockWorkInfo = mock<WorkInfo>()
        whenever(mockWorkInfo.state).thenReturn(WorkInfo.State.CANCELLED)

        whenever(workManager.getWorkInfoByIdFlow(workId)).thenReturn(flowOf(mockWorkInfo))

        viewModel.observeWorkState(workId)
        advanceUntilIdle()

        val state = viewModel.enhancementState.value
        assertNull("Expected null/idle state after work CANCELLED", state)
    }

    @Test
    fun startProductionEnhancement_preventsDuplicateSubmissionWhileLoading() = runTest(testDispatcher) {
        val testUri = Uri.parse("content://media/external/images/media/456")
        viewModel.setSelectedImage(testUri)

        val runningWorkInfo = mock<WorkInfo>()
        whenever(runningWorkInfo.state).thenReturn(WorkInfo.State.RUNNING)
        whenever(workManager.getWorkInfoByIdFlow(any())).thenReturn(flowOf(runningWorkInfo))

        kotlinx.coroutines.runBlocking {
            whenever(startEnhancementUseCase.execute(any(), any(), any(), any(), any()))
                .thenReturn(Result.success("job_1"))
        }

        viewModel.startProductionEnhancement(EnhancementType.AUTO)
        advanceUntilIdle()

        assertTrue(viewModel.enhancementState.value is NetworkResult.Loading)

        // Second tap while still Loading must be rejected
        viewModel.startProductionEnhancement(EnhancementType.AUTO)
        advanceUntilIdle()

        // enhancementSubmissionService.submitEnhancement should only have been called once!
        verify(enhancementSubmissionService, times(1)).submitEnhancement(any())
    }

    @Test
    fun setSelectedImage_preservesLoadingStateWhileProcessing() = runTest(testDispatcher) {
        val testUri = Uri.parse("content://media/image1")
        viewModel.setSelectedImage(testUri)

        val runningWorkInfo = mock<WorkInfo>()
        whenever(runningWorkInfo.state).thenReturn(WorkInfo.State.RUNNING)
        whenever(workManager.getWorkInfoByIdFlow(any())).thenReturn(flowOf(runningWorkInfo))

        kotlinx.coroutines.runBlocking {
            whenever(startEnhancementUseCase.execute(any(), any(), any(), any(), any()))
                .thenReturn(Result.success("job_1"))
        }

        viewModel.startProductionEnhancement(EnhancementType.AUTO)
        advanceUntilIdle()

        assertTrue(viewModel.enhancementState.value is NetworkResult.Loading)

        // Change selected image
        val newUri = Uri.parse("content://media/image2")
        viewModel.setSelectedImage(newUri)

        assertEquals(newUri, viewModel.selectedImageUri.value)
        // Guard must be preserved: enhancementState must NOT be wiped to null while running
        assertTrue("Loading state must not be cleared by setSelectedImage while processing", viewModel.enhancementState.value is NetworkResult.Loading)
    }

    @Test
    fun subsequentJob_allowedAfterFirstJobCompletes() = runTest(testDispatcher) {
        val testUri = Uri.parse("content://media/image1")
        viewModel.setSelectedImage(testUri)

        val workFlow = MutableStateFlow<WorkInfo?>(null)
        val runningWork = mock<WorkInfo>().apply { whenever(state).thenReturn(WorkInfo.State.RUNNING) }
        val succeededWork = mock<WorkInfo>().apply {
            whenever(state).thenReturn(WorkInfo.State.SUCCEEDED)
            whenever(outputData).thenReturn(workDataOf("jobId" to "job_1"))
        }

        whenever(workManager.getWorkInfoByIdFlow(any())).thenReturn(workFlow)

        kotlinx.coroutines.runBlocking {
            whenever(startEnhancementUseCase.execute(any(), any(), any(), any(), any()))
                .thenReturn(Result.success("job_1"))
                .thenReturn(Result.success("job_2"))
        }

        // 1. Start job 1
        viewModel.startProductionEnhancement(EnhancementType.AUTO)
        workFlow.value = runningWork
        advanceUntilIdle()
        assertTrue(viewModel.enhancementState.value is NetworkResult.Loading)

        // Job 1 completes
        workFlow.value = succeededWork
        advanceUntilIdle()
        assertTrue(viewModel.enhancementState.value is NetworkResult.Success)

        // 2. Start subsequent job 2
        viewModel.startProductionEnhancement(EnhancementType.AUTO)
        advanceUntilIdle()

        // Both jobs successfully submitted through EnhancementSubmissionService!
        verify(enhancementSubmissionService, times(2)).submitEnhancement(any())
    }

    @Test
    fun startupRecovery_runningWork_restoresLoadingAndJobId() = runTest(testDispatcher) {
        val workId = UUID.randomUUID()
        val runningWork = mock<WorkInfo>().apply {
            whenever(id).thenReturn(workId)
            whenever(state).thenReturn(WorkInfo.State.RUNNING)
            whenever(tags).thenReturn(setOf("enhancement_job_restored_888", "clarityboost_inference"))
        }

        val future = mock<ListenableFuture<List<WorkInfo>>>()
        whenever(future.get()).thenReturn(listOf(runningWork))
        whenever(workManager.getWorkInfosByTag("clarityboost_inference")).thenReturn(future)
        whenever(workManager.getWorkInfoByIdFlow(workId)).thenReturn(flowOf(runningWork))

        val newVm = EnhanceViewModel(
            enhanceImageUseCase = enhanceImageUseCase,
            ratingPromptManager = ratingPromptManager,
            startEnhancementUseCase = startEnhancementUseCase,
            workManager = workManager,
            workStateRepository = workStateRepository,
            enhancementSubmissionService = enhancementSubmissionService,
            ioDispatcher = testDispatcher
        )
        advanceUntilIdle()

        assertTrue("Expected loading state restored on startup", newVm.enhancementState.value is NetworkResult.Loading)
        assertEquals("job_restored_888", newVm.processingJobId.value)
    }

    @Test
    fun startProductionEnhancement_withSubmissionService_observesWorkIdDirectly() = runTest(testDispatcher) {
        val submissionService = mock<com.clarityboost.app.domain.manager.EnhancementSubmissionService>()
        val testWorkId = UUID.randomUUID()
        val expectedSubmission = com.clarityboost.app.domain.manager.SubmissionResult("job_sub_123", testWorkId)
        whenever(submissionService.submitEnhancement(any())).thenReturn(Result.success(expectedSubmission))

        val vmWithService = EnhanceViewModel(
            enhanceImageUseCase = enhanceImageUseCase,
            ratingPromptManager = ratingPromptManager,
            startEnhancementUseCase = startEnhancementUseCase,
            workManager = workManager,
            workStateRepository = workStateRepository,
            enhancementSubmissionService = submissionService,
            ioDispatcher = testDispatcher
        )

        val testUri = Uri.parse("content://media/external/images/media/999")
        vmWithService.setSelectedImage(testUri)
        vmWithService.startProductionEnhancement(EnhancementType.UPSCALE)
        advanceUntilIdle()

        assertEquals("job_sub_123", vmWithService.processingJobId.value)
        verify(submissionService).submitEnhancement(any())
        verify(workManager).getWorkInfoByIdFlow(eq(testWorkId))
    }
}
