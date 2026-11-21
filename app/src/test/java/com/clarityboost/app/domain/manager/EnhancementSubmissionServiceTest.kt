package com.clarityboost.app.domain.manager

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.Operation
import androidx.work.WorkManager
import com.clarityboost.app.data.WorkStateRepository
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.FileType
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class EnhancementSubmissionServiceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private val creditManager = mock(CreditManager::class.java)
    private val processingHistoryRepository = mock(ProcessingHistoryRepository::class.java)
    private val workManager = mock(WorkManager::class.java)
    private val workStateRepository = mock(WorkStateRepository::class.java)
    private val operation = mock(Operation::class.java)

    private lateinit var service: EnhancementSubmissionService

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        `when`(operation.result).thenReturn(Futures.immediateFuture(Operation.SUCCESS))
        `when`(workManager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>())).thenReturn(operation)

        service = EnhancementSubmissionService(
            context = context,
            creditManager = creditManager,
            processingHistoryRepository = processingHistoryRepository,
            workManager = workManager,
            workStateRepository = workStateRepository
        )
    }

    @Test
    fun submissionLock_synchronousDoubleTapGuard_allowsOnlyFirstSubmission() {
        assertTrue("First attempt to acquire lock must succeed", service.tryAcquireSubmissionLock())
        assertFalse("Second concurrent attempt must fail while lock is held", service.tryAcquireSubmissionLock())

        service.releaseSubmissionLock()
        assertTrue("Acquisition must succeed again after release", service.tryAcquireSubmissionLock())
        service.releaseSubmissionLock()
    }

    @Test
    fun submitEnhancement_invalidOrEmptyUri_failsBeforeChargingCredit() = runTest {
        val emptyUri = Uri.parse("file:///non_existent_path_xyz.png")

        val request = EnhancementSubmissionRequest(
            userId = "test_user",
            inputUri = emptyUri,
            fileType = FileType.IMAGE,
            enhancementType = EnhancementType.UPSCALE_4X
        )

        val result = service.submitEnhancement(request)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)

        // Ensure credit was never touched
        verify(creditManager, never()).deductAndCreateJobAtomic(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
        verify(creditManager, never()).deductCredit(any())
    }

    @Test
    fun submitEnhancement_validFile_deductsCreditPersistsLocalJobAndEnqueuesGlobalQueue() = runTest {
        val testFile = tempFolder.newFile("valid_image.png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
            outputStream().use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        val fileUri = Uri.fromFile(testFile)

        `when`(creditManager.deductAndCreateJobAtomic(
            userId = eq("user_valid"),
            jobId = any(),
            fileUrl = eq(fileUri.toString()),
            fileType = eq("IMAGE"),
            enhancementType = eq("UPSCALE_4X"),
            fileSizeBytes = any(),
            isPremiumEntitlement = eq(false),
            forceAdCredit = eq(false),
            rewardToken = anyOrNull(),
            freePassReason = anyOrNull()
        )).thenReturn(Result.success(CreditDeductionResult(1, "dailyCredits")))

        `when`(processingHistoryRepository.createJob(any())).thenAnswer { invocation ->
            val job = invocation.getArgument<ProcessingHistory>(0)
            Result.success(job.jobId)
        }

        val request = EnhancementSubmissionRequest(
            userId = "user_valid",
            inputUri = fileUri,
            fileType = FileType.IMAGE,
            enhancementType = EnhancementType.UPSCALE_4X
        )

        val result = service.submitEnhancement(request)

        assertTrue("Enhancement submission should succeed", result.isSuccess)
        val submission = result.getOrThrow()
        val jobId = submission.jobId
        assertTrue(jobId.isNotBlank())

        // Verify local Room persistence
        val historyCaptor = org.mockito.kotlin.argumentCaptor<ProcessingHistory>()
        verify(processingHistoryRepository).createJob(historyCaptor.capture())
        val historyJob = historyCaptor.firstValue
        assertEquals(jobId, historyJob.jobId)
        assertEquals("user_valid", historyJob.userId)
        assertEquals("dailyCredits", historyJob.creditBucket)
        assertEquals(1, historyJob.creditsUsed)
        assertTrue(historyJob.isLocalJob)

        // Verify independent work queue policy (preventing WorkManager chained failure cascade)
        val workRequestCaptor = org.mockito.kotlin.argumentCaptor<OneTimeWorkRequest>()
        verify(workManager).enqueueUniqueWork(
            eq("enhancement_$jobId"),
            eq(ExistingWorkPolicy.KEEP),
            workRequestCaptor.capture()
        )
        val work = workRequestCaptor.firstValue
        assertTrue("Work must have individual job tag", work.tags.contains("enhancement_$jobId"))
        assertTrue("Work must have global queue tag", work.tags.contains(EnhancementSubmissionService.GLOBAL_IMAGE_INFERENCE_QUEUE))
        assertTrue("Work must have inference tag", work.tags.contains("clarityboost_inference"))
    }

    @Test
    fun submitEnhancement_creditDeductionFails_abortsWithoutEnqueuing() = runTest {
        val testFile = tempFolder.newFile("valid_image2.png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
            outputStream().use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        val fileUri = Uri.fromFile(testFile)

        `when`(creditManager.deductAndCreateJobAtomic(
            userId = eq("user_broke"),
            jobId = any(),
            fileUrl = any(),
            fileType = any(),
            enhancementType = any(),
            fileSizeBytes = any(),
            isPremiumEntitlement = any(),
            forceAdCredit = any(),
            rewardToken = anyOrNull(),
            freePassReason = anyOrNull()
        )).thenReturn(Result.failure(com.clarityboost.app.domain.exception.InsufficientCreditsException("Out of credits")))

        val request = EnhancementSubmissionRequest(
            userId = "user_broke",
            inputUri = fileUri,
            fileType = FileType.IMAGE,
            enhancementType = EnhancementType.UPSCALE_4X
        )

        val result = service.submitEnhancement(request)

        assertTrue(result.isFailure)
        verify(processingHistoryRepository, never()).createJob(any())
        verify(workManager, never()).enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>())
    }

    @Test
    fun submitEnhancement_emptyFile_failsDuringStagingBeforeCreditDeduction() = runTest {
        val emptyFile = tempFolder.newFile("empty.png")
        val fileUri = Uri.fromFile(emptyFile)

        val request = EnhancementSubmissionRequest(
            userId = "user_any",
            inputUri = fileUri,
            fileType = FileType.IMAGE,
            enhancementType = EnhancementType.UPSCALE_4X
        )

        val result = service.submitEnhancement(request)

        assertTrue("Empty file must fail staging before credit deduction", result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        verify(creditManager, never()).deductAndCreateJobAtomic(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
        verify(workManager, never()).enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>())
    }

    @Test
    fun submitEnhancement_corruptOrTruncatedImage_failsStagingAndRejectsBeforeCreditDeduction() = runTest {
        val corruptFile = tempFolder.newFile("corrupt.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00)) // truncated header
        }
        val fileUri = Uri.fromFile(corruptFile)

        val request = EnhancementSubmissionRequest(
            userId = "user_corrupt",
            inputUri = fileUri,
            fileType = FileType.IMAGE,
            enhancementType = EnhancementType.UPSCALE_4X
        )

        val result = service.submitEnhancement(request)

        assertTrue("Corrupted image must fail staging", result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        verify(creditManager, never()).deductAndCreateJobAtomic(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun submitEnhancement_unsupportedFileFormat_failsStagingBeforeCreditDeduction() = runTest {
        val textFile = tempFolder.newFile("document.txt").apply {
            writeText("This is plain text, not an image.")
        }
        val fileUri = Uri.fromFile(textFile)

        val request = EnhancementSubmissionRequest(
            userId = "user_txt",
            inputUri = fileUri,
            fileType = FileType.IMAGE,
            enhancementType = EnhancementType.UPSCALE_4X
        )

        val result = service.submitEnhancement(request)

        assertTrue("Plain text file must fail decodable bounds check", result.isFailure)
        verify(creditManager, never()).deductAndCreateJobAtomic(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun submitEnhancement_videoSubmission_succeedsAndPersistsLocalJob() = runTest {
        val videoFile = tempFolder.newFile("test_video.mp4").apply {
            writeBytes(ByteArray(1024) { 1 })
        }
        val fileUri = Uri.fromFile(videoFile)

        `when`(creditManager.deductAndCreateJobAtomic(
            userId = eq("user_vid"),
            jobId = any(),
            fileUrl = eq(fileUri.toString()),
            fileType = eq("VIDEO"),
            enhancementType = eq("AUTO"),
            fileSizeBytes = any(),
            isPremiumEntitlement = eq(false),
            forceAdCredit = eq(false),
            rewardToken = anyOrNull(),
            freePassReason = anyOrNull()
        )).thenReturn(Result.success(CreditDeductionResult(1, "dailyCredits")))

        `when`(processingHistoryRepository.createJob(any())).thenAnswer { invocation ->
            val job = invocation.getArgument<ProcessingHistory>(0)
            Result.success(job.jobId)
        }

        val request = EnhancementSubmissionRequest(
            userId = "user_vid",
            inputUri = fileUri,
            fileType = FileType.VIDEO,
            enhancementType = EnhancementType.UPSCALE_4X,
            videoEnhancementType = com.clarityboost.app.domain.model.VideoEnhancementType.AUTO
        )

        val result = service.submitEnhancement(request)

        assertTrue("Video submission must succeed", result.isSuccess)
        val submission = result.getOrThrow()
        assertTrue(submission.jobId.isNotBlank())
        verify(workManager).enqueueUniqueWork(
            eq("enhancement_${submission.jobId}"),
            eq(ExistingWorkPolicy.KEEP),
            any<OneTimeWorkRequest>()
        )
    }
}
