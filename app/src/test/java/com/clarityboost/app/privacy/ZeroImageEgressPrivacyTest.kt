package com.clarityboost.app.privacy

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.data.local.AppDatabase
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.data.repository.FirestoreMetadataSanitizer
import com.clarityboost.app.data.repository.ProcessingHistoryRepositoryImpl
import com.clarityboost.app.data.storage.FileStorageManager
import com.clarityboost.app.utils.ConnectivityObserver
import com.clarityboost.app.utils.DownloadManager
import com.clarityboost.app.utils.DownloadNotificationManager
import com.clarityboost.app.utils.MediaStoreSaver
import com.clarityboost.app.utils.StorageUsageTracker
import com.clarityboost.app.utils.UploadManager
import com.clarityboost.app.worker.UploadWorker
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import java.util.concurrent.Executor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ZeroImageEgressPrivacyTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun sanitizer_stripsAllForbiddenMediaDimensionAndNestedKeys() {
        val raw = mapOf<String, Any>(
            "jobId" to "job-1",
            "userId" to "user-1",
            "status" to "completed",
            "progress" to 100,
            "enhancementType" to "AUTO",
            "originalFileUrl" to "content://media/external/images/media/99",
            "enhancedFileUrl" to "https://firebasestorage.googleapis.com/v0/b/app/o/img.jpg",
            "originalLocalUri" to "content://media/external/images/media/99",
            "localEnhancedPath" to "/storage/emulated/0/Pictures/ClarityBoost/out.jpg",
            "originalWidth" to 1920,
            "originalHeight" to 1080,
            "resultWidth" to 3840,
            "resultHeight" to 2160,
            "fileSizeBytes" to 123456L,
            "resultFileSizeBytes" to 654321L,
            "nestedPayload" to mapOf("uri" to "content://media/1"),
            "errorMessage" to "Failed reading content://media/external/images/media/99 at /storage/emulated/0/temp.png"
        )

        val sanitized = FirestoreMetadataSanitizer.sanitizeJobMap(raw)

        assertEquals(setOf("jobId", "userId", "status", "progress", "enhancementType", "errorMessage"), sanitized.keys)
        val err = sanitized["errorMessage"] as String
        assertFalse(err.contains("content://"))
        assertFalse(err.contains("/storage/"))
        assertTrue(err.contains("[REDACTED_LOCAL_MEDIA]"))
    }

    @Test
    fun processingHistoryRepository_updateAndCompleteNeverEmitMediaFieldsToFirestore() = runTest {
        val firestore = mock(FirebaseFirestore::class.java)
        val collection = mock(CollectionReference::class.java)
        val docRef = mock(DocumentReference::class.java)
        `when`(firestore.collection("processing_history")).thenReturn(collection)
        `when`(collection.document("job-priv-1")).thenReturn(docRef)
        `when`(docRef.update(any<Map<String, Any>>())).thenReturn(Tasks.forResult(null))
        `when`(docRef.set(any<Map<String, Any>>())).thenReturn(Tasks.forResult(null))
        `when`(docRef.set(any<Map<String, Any>>(), any())).thenReturn(Tasks.forResult(null))

        val repo = ProcessingHistoryRepositoryImpl(firestore, database.enhancementJobDao())
        repo.createJob(
            ProcessingHistory(
                jobId = "job-priv-1",
                userId = "auth-user-1",
                originalFileUrl = "content://media/external/images/media/42",
                originalLocalUri = "content://media/external/images/media/42",
                status = "queued",
                enhancementType = "AUTO",
                fileType = "image"
            )
        )

        repo.updateJob(
            "job-priv-1",
            mapOf(
                "status" to "processing",
                "originalFileUrl" to "content://media/external/images/media/42",
                "localEnhancedPath" to "/storage/emulated/0/Pictures/ClarityBoost/x.png",
                "resultWidth" to 2048,
                "resultHeight" to 2048,
                "arbitraryField" to "file:///data/user/0/secret.jpg"
            )
        )

        repo.markJobCompleted(
            jobId = "job-priv-1",
            localEnhancedPath = "content://media/external/images/media/108",
            resultWidth = 2048,
            resultHeight = 2048,
            resultFileSizeBytes = 999999L,
            processingTimeMs = 1500L,
            completedAt = 123456789L
        )

        // Allow async Firestore IO sync coroutines to execute in real wall time
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            kotlinx.coroutines.delay(250L)
        }

        val captor = argumentCaptor<Map<String, Any>>()
        verify(docRef, atLeastOnce()).update(captor.capture())
        for (payload in captor.allValues) {
            for (k in payload.keys) {
                assertTrue("Unexpected non-allowlisted Firestore key '$k'", k in FirestoreMetadataSanitizer.ALLOWED_REMOTE_JOB_FIELDS)
            }
            for (v in payload.values) {
                val str = v.toString()
                assertFalse("URI leaked to Firestore: $str", str.contains("content://"))
                assertFalse("File path leaked to Firestore: $str", str.contains("/storage/"))
            }
        }
    }

    @Test
    fun legacyUploadAndCloudDownloadFacades_arePermanentlyDecommissioned() = runTest {
        val uploadManager = UploadManager(mock(ConnectivityObserver::class.java), mock(PerformanceTracker::class.java))
        val uploadResult = uploadManager.uploadFile("j1", Uri.parse("content://media/1"), "originals/j1.jpg") {}
        assertTrue(uploadResult.isFailure)
        assertTrue(uploadResult.exceptionOrNull() is UnsupportedOperationException)

        val storageManager = FileStorageManager(mock(FirebaseAuth::class.java))
        var threw = false
        try {
            storageManager.uploadOriginalFile("j1", Uri.parse("content://media/1"))
        } catch (_: UnsupportedOperationException) {
            threw = true
        }
        assertTrue(threw)

        val downloadManager = DownloadManager(
            context,
            mock(MediaStoreSaver::class.java),
            mock(DownloadNotificationManager::class.java),
            mock(PerformanceTracker::class.java)
        )
        val dlResult = downloadManager.downloadToGallery("j1", "u1", false)
        assertTrue(dlResult.isFailure)
        assertTrue(dlResult.exceptionOrNull() is UnsupportedOperationException)

        val worker = TestListenableWorkerBuilder.from(context, UploadWorker::class.java)
            .setInputData(workDataOf("jobId" to "j1"))
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters
                ): ListenableWorker = UploadWorker(
                    context = appContext,
                    params = workerParameters,
                    uploadManager = uploadManager,
                    firestore = mock(FirebaseFirestore::class.java),
                    auth = mock(FirebaseAuth::class.java),
                    storageUsageTracker = StorageUsageTracker(context, mock(FirebaseFirestore::class.java))
                )
            })
            .build()
        val workResult = worker.doWork()
        assertEquals(ListenableWorker.Result.failure(workResult.outputData), workResult)
    }

    @Test
    fun storageUsageTracker_alwaysReportsZeroCloudStorage() = runTest {
        val tracker = StorageUsageTracker(context, mock(FirebaseFirestore::class.java))
        assertEquals(0L, tracker.getCloudStorageUsedOnce("user-1"))
    }
}
