package com.clarityboost.app.worker

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ProgressUpdater
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import androidx.work.impl.utils.taskexecutor.SerialExecutor
import androidx.work.impl.utils.taskexecutor.TaskExecutor
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.data.enhancement.DeviceTier
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.data.enhancement.ProcessingProfile
import com.clarityboost.app.domain.manager.GlobalInferenceQueue
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.pipeline.LocalProcessingPipeline
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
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
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
class ImageEnhancementWorkerStagingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private val localImageEnhancer = mock<LocalImageEnhancer>()
    private val localProcessingPipeline = mock<LocalProcessingPipeline>()
    private val notificationBuilder = mock<NotificationBuilder>()
    private val deviceCapabilityManager = mock<DeviceCapabilityManager>()
    private val analyticsManager = mock<AnalyticsManager>()
    private val globalInferenceQueue = GlobalInferenceQueue()

    private val progressUpdater = mock<ProgressUpdater>()
    private val foregroundUpdater = mock<ForegroundUpdater>()

    private val directExecutor = Executor { it.run() }
    private val serialExecutor = object : SerialExecutor {
        override fun execute(command: Runnable) { command.run() }
        override fun hasPendingTasks(): Boolean = false
    }
    private val taskExecutor = object : TaskExecutor {
        override fun getMainThreadExecutor(): Executor = directExecutor
        override fun getSerialTaskExecutor(): SerialExecutor = serialExecutor
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val dummyProfile = ProcessingProfile(
            imageResolutionLimit = 1920,
            sharpenStrength = 1.0f,
            textureRecoveryStrength = 1.0f,
            frequencySeparationEnabled = true,
            laplacianLevels = 3,
            useTemporalVideoFilters = false,
            useEyeEnhancement = false,
            useAdvancedToneMapping = false,
            maxVideoResolution = 1080,
            useParallelProcessing = false,
            maxThreads = 2,
            tier = DeviceTier.MID_RANGE,
            tierLabel = "Mid Tier"
        )
        whenever(deviceCapabilityManager.getProfile()).thenReturn(dummyProfile)
        whenever(deviceCapabilityManager.getDiagnostics()).thenReturn(emptyMap())

        val dummyNotif = NotificationCompat.Builder(context, "test_channel")
            .setContentTitle("Test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        whenever(notificationBuilder.buildUploadProgressNotification(any(), any())).thenReturn(dummyNotif)
        whenever(foregroundUpdater.setForegroundAsync(any(), any(), any())).thenReturn(Futures.immediateFuture(null))
        whenever(progressUpdater.updateProgress(any(), any(), any())).thenReturn(Futures.immediateFuture(null))

        runBlocking {
            whenever(localProcessingPipeline.onJobStarted(any())).thenReturn(Unit)
            whenever(localProcessingPipeline.onJobProgress(any(), any())).thenReturn(Unit)
            whenever(localProcessingPipeline.onJobFailed(any(), any())).thenReturn(true)
            whenever(localProcessingPipeline.onJobCancelled(any(), any())).thenReturn(true)
        }
    }

    private fun createWorkerParams(inputData: Data): WorkerParameters {
        val workerParams = mock<WorkerParameters>()
        whenever(workerParams.id).thenReturn(UUID.randomUUID())
        whenever(workerParams.inputData).thenReturn(inputData)
        whenever(workerParams.tags).thenReturn(setOf("enhancement_test"))
        whenever(workerParams.runAttemptCount).thenReturn(0)
        whenever(workerParams.taskExecutor).thenReturn(taskExecutor)
        whenever(workerParams.progressUpdater).thenReturn(progressUpdater)
        whenever(workerParams.foregroundUpdater).thenReturn(foregroundUpdater)
        return workerParams
    }

    @Test
    fun doWork_successfulProcessing_preservesStagedInputUntilOutputPersistenceSucceeds(): Unit = runBlocking {
        val stagedFile = tempFolder.newFile("test_staged.jpg").apply {
            writeBytes(ByteArray(100) { 0x0A })
        }
        val outputFile = tempFolder.newFile("test_output.png").apply {
            writeBytes(ByteArray(200) { 0x0B })
        }
        val expectedGalleryUri = Uri.parse("content://media/external/images/media/5050")

        whenever(localImageEnhancer.enhance(any(), any(), any(), anyOrNull(), any(), anyOrNull()))
            .thenReturn(Result.success(outputFile))
        whenever(localProcessingPipeline.onImageComplete(eq("job_success"), eq(outputFile), anyOrNull()))
            .thenReturn(expectedGalleryUri)

        val inputData = Data.Builder()
            .putString("jobId", "job_success")
            .putString("inputUri", "content://media/picker/0/1")
            .putString("stagedInputPath", stagedFile.absolutePath)
            .putString("enhancementType", "AUTO")
            .build()

        val worker = ImageEnhancementWorker(
            context,
            createWorkerParams(inputData),
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )

        val result = worker.doWork()

        assertTrue("Expected Result.Success, got $result", result is androidx.work.ListenableWorker.Result.Success)
        verify(localProcessingPipeline).onImageComplete(eq("job_success"), eq(outputFile), anyOrNull())
        // Staged input is cleanly deleted AFTER verified completion
        assertFalse("Staged input should be deleted after successful gallery persistence", stagedFile.exists())
    }

    @Test
    fun doWork_systemInterruption_preservesStagedInputForRetry(): Unit = runBlocking {
        val stagedFile = tempFolder.newFile("test_retry.jpg").apply {
            writeBytes(ByteArray(100) { 0x0C })
        }

        val workerParams = createWorkerParams(
            Data.Builder()
                .putString("jobId", "job_retry")
                .putString("inputUri", "content://media/picker/0/2")
                .putString("stagedInputPath", stagedFile.absolutePath)
                .putString("enhancementType", "AUTO")
                .build()
        )

        val worker = ImageEnhancementWorker(
            context,
            workerParams,
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )
        // Mark worker stopped by system (preemption / timeout)
        worker.stop(WorkInfo.STOP_REASON_PREEMPT)

        try {
            worker.doWork()
            fail("Expected CancellationException on system interruption")
        } catch (e: CancellationException) {
            assertTrue("Expected interrupted by system in message, got: ${e.message}", e.message?.contains("interrupted by system") == true)
        }

        // The staged file MUST NOT be deleted so retry attempt can use it!
        assertTrue("Staged input file MUST be preserved across system interruptions for retry", stagedFile.exists())
        // System stop must NOT mark the job permanently cancelled or failed in Room
        verify(localProcessingPipeline, never()).onJobCancelled(any(), any())
        verify(localProcessingPipeline, never()).onJobFailed(any(), any())
    }

    @Test
    fun doWork_missingStagedFile_failsExplicitlyAndDoesNotFallBackToPhotoPicker(): Unit = runBlocking {
        val nonExistentPath = File(tempFolder.root, "deleted_staged.jpg").absolutePath

        val inputData = Data.Builder()
            .putString("jobId", "job_missing_staged")
            .putString("inputUri", "content://media/picker/0/999")
            .putString("stagedInputPath", nonExistentPath)
            .putString("enhancementType", "AUTO")
            .build()

        val worker = ImageEnhancementWorker(
            context,
            createWorkerParams(inputData),
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )

        val result = worker.doWork()

        assertTrue("Missing staged input must return Result.failure", result is androidx.work.ListenableWorker.Result.Failure)
        verify(localImageEnhancer, never()).enhance(any(), any(), any(), anyOrNull(), any(), anyOrNull())
        verify(localProcessingPipeline).onJobFailed(eq("job_missing_staged"), org.mockito.kotlin.check {
            assertTrue("Error message must report missing staged file", it.contains("missing, invalid"))
        })
    }

    @Test
    fun doWork_incompletePartFile_failsExplicitlyAndRejectsInference(): Unit = runBlocking {
        val partFile = tempFolder.newFile("test_job.part").apply {
            writeBytes(ByteArray(50) { 0x01 })
        }

        val inputData = Data.Builder()
            .putString("jobId", "job_part_file")
            .putString("inputUri", "content://media/picker/0/100")
            .putString("stagedInputPath", partFile.absolutePath)
            .putString("enhancementType", "AUTO")
            .build()

        val worker = ImageEnhancementWorker(
            context,
            createWorkerParams(inputData),
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )

        val result = worker.doWork()

        assertTrue("Incomplete .part file must return Result.failure", result is androidx.work.ListenableWorker.Result.Failure)
        verify(localImageEnhancer, never()).enhance(any(), any(), any(), anyOrNull(), any(), anyOrNull())
    }

    @Test
    fun doWork_explicitUserCancellation_cleansUpStagedInput(): Unit = runBlocking {
        val stagedFile = tempFolder.newFile("test_cancel.jpg").apply {
            writeBytes(ByteArray(100) { 0x0D })
        }

        val workerParams = createWorkerParams(
            Data.Builder()
                .putString("jobId", "job_cancel_user")
                .putString("inputUri", "content://media/picker/0/3")
                .putString("stagedInputPath", stagedFile.absolutePath)
                .putString("enhancementType", "AUTO")
                .build()
        )

        val worker = ImageEnhancementWorker(
            context,
            workerParams,
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )
        worker.stop(WorkInfo.STOP_REASON_CANCELLED_BY_APP)

        try {
            worker.doWork()
            fail("Expected CancellationException on user cancel")
        } catch (e: CancellationException) {
            assertTrue(e.message?.contains("cancelled by user") == true)
        }

        assertFalse("Staged input must be deleted on explicit user cancellation", stagedFile.exists())
        verify(localProcessingPipeline).onJobCancelled(eq("job_cancel_user"), eq("Enhancement cancelled by user"))
    }

    @Test
    fun doWork_onImageCompleteFailure_attempt0_returnsRetryAndRetainsFiles(): Unit = runBlocking {
        val stagedFile = tempFolder.newFile("test_staged_retry.jpg").apply {
            writeBytes(ByteArray(100) { 0x0A })
        }
        val outputFile = tempFolder.newFile("test_out_retry.png").apply {
            writeBytes(ByteArray(200) { 0x0B })
        }
        whenever(localImageEnhancer.enhance(any(), any(), any(), anyOrNull(), any(), anyOrNull())).thenReturn(Result.success(outputFile))
        whenever(localProcessingPipeline.onImageComplete(any(), any(), anyOrNull())).thenThrow(java.lang.RuntimeException("Database persist error"))

        val workerParams = createWorkerParams(
            Data.Builder()
                .putString("jobId", "job_db_retry")
                .putString("inputUri", "content://media/picker/0/5")
                .putString("stagedInputPath", stagedFile.absolutePath)
                .putString("enhancementType", "AUTO")
                .build()
        )
        val worker = ImageEnhancementWorker(
            context,
            workerParams,
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )

        val result = worker.doWork()

        assertTrue("Failure during finalization on attempt 0 must return Result.retry()", result is androidx.work.ListenableWorker.Result.Retry)
        assertTrue("Staged input file must be preserved for retry", stagedFile.exists())
        verify(localProcessingPipeline, never()).onJobFailed(any(), any())
    }

    @Test
    fun doWork_resumesFromExistingOutputFile_skipsInference(): Unit = runBlocking {
        val enhancedDir = File(context.cacheDir, "enhanced").apply { mkdirs() }
        val existingCachedFile = File(enhancedDir, "job_resume_skip.png")
        val validBmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        java.io.FileOutputStream(existingCachedFile).use { out ->
            validBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        validBmp.recycle()

        val stagedFile = tempFolder.newFile("test_staged_skip.jpg").apply {
            writeBytes(ByteArray(100) { 0x0A })
        }
        val expectedUri = Uri.parse("content://media/external/images/media/5555")
        whenever(localProcessingPipeline.onImageComplete(eq("job_resume_skip"), eq(existingCachedFile), anyOrNull()))
            .thenReturn(expectedUri)

        val workerParams = createWorkerParams(
            Data.Builder()
                .putString("jobId", "job_resume_skip")
                .putString("inputUri", "content://media/picker/0/6")
                .putString("stagedInputPath", stagedFile.absolutePath)
                .putString("enhancementType", "AUTO")
                .build()
        )
        val worker = ImageEnhancementWorker(
            context,
            workerParams,
            localImageEnhancer,
            localProcessingPipeline,
            notificationBuilder,
            deviceCapabilityManager,
            analyticsManager,
            globalInferenceQueue
        )

        val result = worker.doWork()

        assertTrue("Resuming from existing output must succeed", result is androidx.work.ListenableWorker.Result.Success)
        verify(localImageEnhancer, never()).enhance(any(), any(), any(), anyOrNull(), any(), anyOrNull())
        verify(localProcessingPipeline).onImageComplete(eq("job_resume_skip"), eq(existingCachedFile), anyOrNull())
        assertFalse("Staged input file must be deleted after successful completion", stagedFile.exists())
        existingCachedFile.delete()
    }
}
