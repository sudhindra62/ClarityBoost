package com.clarityboost.app.pipeline

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.utils.MediaStoreSaver
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class LocalProcessingPipelineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val historyRepo = mock<ProcessingHistoryRepository>()
    private val mediaStoreSaver = mock<MediaStoreSaver>()
    private val notificationBuilder = mock<NotificationBuilder>()
    private val creditManager = mock<CreditManager>()
    private lateinit var context: Context

    private lateinit var pipeline: LocalProcessingPipeline

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Clear any leftover refund prefs for isolation
        context.getSharedPreferences("clarityboost_refund_idempotency", Context.MODE_PRIVATE)
            .edit().clear().commit()

        kotlinx.coroutines.runBlocking {
            whenever(historyRepo.updateJobStatus(any(), any(), anyOrNull(), anyOrNull()))
                .thenReturn(Result.success(Unit))
            whenever(historyRepo.markJobCompleted(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), any()))
                .thenReturn(Result.success(Unit))
            whenever(historyRepo.getActiveJobIds())
                .thenReturn(Result.success(emptyList()))
            whenever(historyRepo.updateJob(any(), any()))
                .thenReturn(Result.success(Unit))
            whenever(creditManager.refundCredit(any(), anyOrNull(), anyOrNull()))
                .thenReturn(Result.success(true))
        }

        pipeline = LocalProcessingPipeline(
            historyRepo = historyRepo,
            mediaStoreSaver = mediaStoreSaver,
            notificationBuilder = notificationBuilder,
            creditManager = creditManager,
            context = context
        )
    }

    private fun createValidImageFile(filename: String, format: android.graphics.Bitmap.CompressFormat): File {
        val file = tempFolder.newFile(filename)
        val bitmap = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        file.outputStream().use { out ->
            bitmap.compress(format, 100, out)
        }
        return file
    }

    @Test
    fun onImageComplete_withValidPng_savesWithPngExtensionAndReturnsUri() = runTest {
        val testFile = createValidImageFile("test_job.png", android.graphics.Bitmap.CompressFormat.PNG)
        val expectedUri = Uri.parse("content://media/external/images/media/8888")
        whenever(mediaStoreSaver.saveImageToGallery(testFile, "enhanced_job_123.png"))
            .thenReturn(Result.success(expectedUri))

        val resultUri = pipeline.onImageComplete("job_123", testFile)

        assertEquals(expectedUri, resultUri)
        verify(mediaStoreSaver).saveImageToGallery(testFile, "enhanced_job_123.png")
        verify(historyRepo).markJobCompleted(
            jobId = eq("job_123"),
            localEnhancedPath = eq(expectedUri.toString()),
            anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), any()
        )
    }

    @Test
    fun onImageComplete_withJpegFile_savesWithJpgExtensionAndReturnsUri() = runTest {
        val testFile = createValidImageFile("test_photo.jpg", android.graphics.Bitmap.CompressFormat.JPEG)
        val expectedUri = Uri.parse("content://media/external/images/media/9999")
        whenever(mediaStoreSaver.saveImageToGallery(testFile, "enhanced_job_456.jpg"))
            .thenReturn(Result.success(expectedUri))

        val resultUri = pipeline.onImageComplete("job_456", testFile)

        assertEquals(expectedUri, resultUri)
        verify(mediaStoreSaver).saveImageToGallery(testFile, "enhanced_job_456.jpg")
    }

    @Test
    fun onImageComplete_withCorruptedNonImageFile_throwsIOExceptionWithoutSaving() = runTest {
        val corruptFile = tempFolder.newFile("corrupt.png").apply {
            writeBytes(ByteArray(100) { 0xFF.toByte() })
        }
        org.robolectric.shadows.ShadowBitmapFactory.provideWidthAndHeightHints(corruptFile.absolutePath, -1, -1)
        try {
            pipeline.onImageComplete("job_corrupt", corruptFile)
            fail("Expected IOException for non-decodable image")
        } catch (e: IOException) {
            assertTrue(e.message?.contains("not a valid decodable image") == true)
        }
        verify(mediaStoreSaver, never()).saveImageToGallery(any(), any())
    }

    @Test
    fun onImageComplete_withMissingOrEmptyFile_throwsIOExceptionWithoutSaving() = runTest {
        val emptyFile = tempFolder.newFile("empty_job.png") // 0 bytes

        try {
            pipeline.onImageComplete("job_empty", emptyFile)
            fail("Expected IOException for empty file")
        } catch (e: IOException) {
            assertTrue(e.message?.contains("empty") == true)
        }

        verify(mediaStoreSaver, never()).saveImageToGallery(any(), any())
    }

    @Test
    fun onImageComplete_gallerySaveFails_throwsException() = runTest {
        val testFile = createValidImageFile("test_save_fail.png", android.graphics.Bitmap.CompressFormat.PNG)
        whenever(mediaStoreSaver.saveImageToGallery(any(), any()))
            .thenReturn(Result.failure(IOException("Disk full")))

        try {
            pipeline.onImageComplete("job_disk_full", testFile)
            fail("Expected IOException on gallery save failure")
        } catch (e: Exception) {
            assertEquals("Disk full", e.message)
        }
    }

    @Test
    fun onJobFailed_idempotency_onlyRefundsOnceAcrossMultipleCalls() = runTest {
        val job = ProcessingHistory(
            jobId = "job_dup",
            userId = "user_paying",
            creditsUsed = 1
        )
        whenever(historyRepo.observeJob("job_dup")).thenReturn(flowOf(job))

        // First failure call
        val firstRefund = pipeline.onJobFailed("job_dup", "Enhancement failed: out of memory")
        // Second duplicate failure call for same jobId
        val secondRefund = pipeline.onJobFailed("job_dup", "Enhancement failed: duplicate call")

        assertTrue("First failure call must process refund", firstRefund)
        assertFalse("Second failure call for same jobId must not grant a second refund", secondRefund)
    }

    @Test
    fun onJobFailed_firstAttemptFails_retryCanRefundSuccessfully() = runTest {
        val job = ProcessingHistory(
            jobId = "job_retry_1",
            userId = "user_paying",
            creditsUsed = 1
        )
        whenever(historyRepo.observeJob("job_retry_1")).thenReturn(flowOf(job))

        // Simulate first refund attempt failing due to network/server timeout
        whenever(creditManager.refundCredit(any(), anyOrNull(), anyOrNull()))
            .thenReturn(Result.failure(IOException("Network error")))

        val firstRefund = pipeline.onJobFailed("job_retry_1", "Error 1")
        assertFalse("First attempt failed, so refundSuccess must be false", firstRefund)

        // Now network recovers and retry occurs
        whenever(creditManager.refundCredit(any(), anyOrNull(), anyOrNull()))
            .thenReturn(Result.success(true))

        val secondRefund = pipeline.onJobFailed("job_retry_1", "Error 1 retry")
        assertTrue("Retry should succeed and process refund", secondRefund)
    }

    @Test
    fun onJobFailed_withNullJob_doesNotDefaultToRefund() = runTest {
        whenever(historyRepo.observeJob("job_missing")).thenReturn(flowOf(null))

        val refunded = pipeline.onJobFailed("job_missing", "Missing job record")

        assertFalse("Must not refund if job record is missing", refunded)
        verify(creditManager, never()).refundCredit(any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun onJobFailed_withCancelInMessage_stillRecordsFailedAndDoesNotCancel() = runTest {
        pipeline.onJobFailed("job_cancelled", "Enhancement cancelled by user")

        verify(historyRepo).updateJobStatus(
            jobId = "job_cancelled",
            status = "failed",
            errorMessage = "Enhancement cancelled by user"
        )
    }

    @Test
    fun onJobFailed_withCreditsUsedZero_doesNotRefund() = runTest {
        val jobZero = ProcessingHistory(
            jobId = "job_zero_cred",
            userId = "user_paying",
            creditsUsed = 0
        )
        whenever(historyRepo.observeJob("job_zero_cred")).thenReturn(flowOf(jobZero))

        val refunded = pipeline.onJobFailed("job_zero_cred", "OOM error")

        assertFalse("Must not refund if creditsUsed is 0", refunded)
        verify(creditManager, never()).refundCredit(any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun onJobFailed_withCreditsUsedPositive_refundsSuccessfully() = runTest {
        val jobPaid = ProcessingHistory(
            jobId = "job_one_cred",
            userId = "user_paying",
            creditsUsed = 1
        )
        whenever(historyRepo.observeJob("job_one_cred")).thenReturn(flowOf(jobPaid))
        whenever(creditManager.refundCredit(org.mockito.kotlin.eq("user_paying"), org.mockito.kotlin.eq("job_one_cred"), anyOrNull()))
            .thenReturn(Result.success(true))

        val refunded = pipeline.onJobFailed("job_one_cred", "Inference failed")

        assertTrue("Must refund if creditsUsed > 0 and user is valid", refunded)
        verify(creditManager).refundCredit(org.mockito.kotlin.eq("user_paying"), org.mockito.kotlin.eq("job_one_cred"), anyOrNull())
    }

    @Test
    fun onJobCancelled_marksStatusCancelledAndRefundsIfCreditsUsed() = runTest {
        val jobPaid = ProcessingHistory(
            jobId = "job_explicit_cancel",
            userId = "user_paying",
            creditsUsed = 1
        )
        whenever(historyRepo.observeJob("job_explicit_cancel")).thenReturn(flowOf(jobPaid))
        whenever(creditManager.refundCredit(org.mockito.kotlin.eq("user_paying"), org.mockito.kotlin.eq("job_explicit_cancel"), anyOrNull()))
            .thenReturn(Result.success(true))

        val refunded = pipeline.onJobCancelled("job_explicit_cancel", "User cancelled")

        assertTrue("Must refund when job is cancelled with creditsUsed > 0", refunded)
        verify(historyRepo).updateJobStatus(
            jobId = "job_explicit_cancel",
            status = "cancelled",
            errorMessage = "User cancelled"
        )
        verify(creditManager).refundCredit(org.mockito.kotlin.eq("user_paying"), org.mockito.kotlin.eq("job_explicit_cancel"), anyOrNull())
    }

    @Test
    fun onVideoComplete_successfulSave_marksCompletedAndReturnsUri() = runTest {
        val videoFile = tempFolder.newFile("test_video.mp4").apply {
            writeBytes(ByteArray(1024) { 0x01 })
        }
        val expectedUri = Uri.parse("content://media/external/video/media/7777")
        whenever(mediaStoreSaver.saveVideoToGallery(videoFile, "enhanced_video_vid_1"))
            .thenReturn(Result.success(expectedUri))

        val resultUri = pipeline.onVideoComplete("vid_1", videoFile)

        assertEquals(expectedUri, resultUri)
        verify(mediaStoreSaver).saveVideoToGallery(videoFile, "enhanced_video_vid_1")
        verify(historyRepo).markJobCompleted(
            jobId = eq("vid_1"),
            localEnhancedPath = eq(expectedUri.toString()),
            anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), any()
        )
        verify(notificationBuilder).buildEnhancementCompleteNotification("vid_1", null, null)
    }

    @Test
    fun onVideoComplete_failedMediaStoreExport_retainsGeneratedVideoAndThrows() = runTest {
        val videoFile = tempFolder.newFile("test_video_fail.mp4").apply {
            writeBytes(ByteArray(2048) { 0x02 })
        }
        whenever(mediaStoreSaver.saveVideoToGallery(videoFile, "enhanced_video_vid_fail"))
            .thenReturn(Result.failure(IOException("Storage permission denied")))

        try {
            pipeline.onVideoComplete("vid_fail", videoFile)
            fail("Expected IOException when video save fails")
        } catch (e: Exception) {
            assertEquals("Storage permission denied", e.message)
        }

        assertTrue("Output video file must be PRESERVED on save failure to prevent data loss", videoFile.exists())
        verify(historyRepo, never()).updateJobStatus(org.mockito.kotlin.eq("vid_fail"), org.mockito.kotlin.eq("completed"), anyOrNull(), anyOrNull())
        verify(notificationBuilder, never()).buildEnhancementCompleteNotification(org.mockito.kotlin.eq("vid_fail"), anyOrNull(), anyOrNull())
    }

    @Test
    fun onVideoComplete_nullGalleryUri_throwsAndDoesNotMarkCompleted() = runTest {
        val videoFile = tempFolder.newFile("test_video_null.mp4").apply {
            writeBytes(ByteArray(512) { 0x03 })
        }
        whenever(mediaStoreSaver.saveVideoToGallery(videoFile, "enhanced_video_vid_null"))
            .thenReturn(Result.failure(IOException("MediaStore save returned null URI for video")))

        try {
            pipeline.onVideoComplete("vid_null", videoFile)
            fail("Expected IOException when gallery save returns null URI")
        } catch (e: Exception) {
            assertTrue(e.message?.contains("null URI") == true)
        }

        assertTrue("Output video file must be retained", videoFile.exists())
        verify(historyRepo, never()).updateJobStatus(org.mockito.kotlin.eq("vid_null"), org.mockito.kotlin.eq("completed"), anyOrNull(), anyOrNull())
        verify(notificationBuilder, never()).buildEnhancementCompleteNotification(org.mockito.kotlin.eq("vid_null"), anyOrNull(), anyOrNull())
    }

    @Test
    fun cleanupStaleCacheFiles_preservesActiveJobsInCacheAndStagedInputs() = runTest {
        val enhancedDir = File(context.cacheDir, "enhanced").apply { mkdirs() }
        val activeEnhanced = File(enhancedDir, "active_job_1.png").apply { writeText("data") }
        val staleEnhanced = File(enhancedDir, "stale_job_old.png").apply {
            writeText("stale")
            setLastModified(System.currentTimeMillis() - 7200_000L) // 2 hours old
        }

        val stagedDir = File(context.filesDir, "staged_inputs").apply { mkdirs() }
        val activeStaged = File(stagedDir, "active_job_1.jpg").apply { writeText("staged_data") }
        val staleStaged = File(stagedDir, "stale_abandoned_job.jpg").apply {
            writeText("abandoned")
            setLastModified(System.currentTimeMillis() - 100_000_000L) // > 24 hours
        }

        pipeline.cleanupStaleCacheFiles(setOf("active_job_1"))

        assertTrue("Active enhanced file must be preserved", activeEnhanced.exists())
        assertFalse("Stale enhanced file must be deleted", staleEnhanced.exists())
        assertTrue("Active staged file must be preserved", activeStaged.exists())
        assertFalse("Stale abandoned staged file must be deleted", staleStaged.exists())
    }

    @Test
    fun onImageComplete_dbPersistenceFails_throwsAndPreservesOutputFile() = runTest {
        val testFile = createValidImageFile("test_db_fail.png", android.graphics.Bitmap.CompressFormat.PNG)
        val expectedUri = Uri.parse("content://media/external/images/media/1111")
        whenever(mediaStoreSaver.saveImageToGallery(any(), any())).thenReturn(Result.success(expectedUri))
        whenever(historyRepo.markJobCompleted(any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(), any()))
            .thenReturn(Result.failure(IOException("Database disk I/O error")))

        try {
            pipeline.onImageComplete("job_db_fail", testFile)
            fail("Expected IOException when DB persistence fails")
        } catch (e: Exception) {
            assertEquals("Database disk I/O error", e.message)
        }

        assertTrue("Output file must be preserved on DB persistence failure", testFile.exists())
        verify(notificationBuilder, never()).buildEnhancementCompleteNotification(any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun onJobCancelled_suppressesFailedNotification() = runTest {
        pipeline.onJobCancelled("job_user_cancelled", "User cancelled")

        verify(notificationBuilder, never()).buildEnhancementFailedNotification(any(), any())
    }

    @Test
    fun cleanupStaleCacheFiles_activeRoomJob_preservesStagedFileEvenIfOlderThan24h() = runTest {
        whenever(historyRepo.getActiveJobIds()).thenReturn(Result.success(listOf("active_room_job")))

        val stagedDir = File(context.filesDir, "staged_inputs").apply { mkdirs() }
        val activeStaged = File(stagedDir, "active_room_job.jpg").apply {
            writeText("staged_data")
            setLastModified(System.currentTimeMillis() - 100_000_000L) // > 24 hours old
        }

        pipeline.cleanupStaleCacheFiles()

        assertTrue("Staged input for active Room job must be preserved even if > 24h old", activeStaged.exists())
    }

    @Test
    fun cleanupStaleCacheFiles_roomQueryFails_failsSafeAndPreservesAllStagedFiles() = runTest {
        whenever(historyRepo.getActiveJobIds()).thenReturn(Result.failure(IOException("Room query failed")))

        val stagedDir = File(context.filesDir, "staged_inputs").apply { mkdirs() }
        val orphanStaged = File(stagedDir, "orphan_staged.jpg").apply {
            writeText("orphan_data")
            setLastModified(System.currentTimeMillis() - 100_000_000L) // > 24 hours old
        }

        pipeline.cleanupStaleCacheFiles()

        assertTrue("All staged files must be preserved when active jobs query fails (fail-safe)", orphanStaged.exists())
    }

    @Test
    fun cleanupStaleCacheFiles_partFileModifiedRecently_isPreserved() = runTest {
        whenever(historyRepo.getActiveJobIds()).thenReturn(Result.success(emptyList()))

        val stagedDir = File(context.filesDir, "staged_inputs").apply { mkdirs() }
        val recentPart = File(stagedDir, "upload_in_progress.part").apply {
            writeText("part_data")
            setLastModified(System.currentTimeMillis() - 60_000L) // 1 minute old
        }

        pipeline.cleanupStaleCacheFiles()

        assertTrue("Active .part file modified within the last hour must never be deleted", recentPart.exists())
    }
}
