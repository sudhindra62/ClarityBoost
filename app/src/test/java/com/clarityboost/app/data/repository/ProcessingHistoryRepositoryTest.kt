package com.clarityboost.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.clarityboost.app.data.local.AppDatabase
import com.clarityboost.app.data.local.dao.EnhancementJobDao
import com.clarityboost.app.data.model.ProcessingHistory
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ProcessingHistoryRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var dao: EnhancementJobDao
    private lateinit var firestore: FirebaseFirestore
    private lateinit var repository: ProcessingHistoryRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.enhancementJobDao()
        firestore = mock(FirebaseFirestore::class.java)

        repository = ProcessingHistoryRepositoryImpl(
            firestore = firestore,
            enhancementJobDao = dao
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createJob_persistsLocallyInRoomAndEmitsViaFlow() = runBlocking {
        val testJob = ProcessingHistory(
            jobId = "test_job_001",
            userId = "user_abc",
            originalFileUrl = "content://media/1",
            status = "queued",
            enhancementType = "UPSCALE_4X",
            createdAt = Timestamp.now()
        )

        val result = repository.createJob(testJob)
        assertTrue(result.isSuccess)
        assertEquals("test_job_001", result.getOrNull())

        val historyList = repository.getJobHistory("user_abc").first()
        assertEquals(1, historyList.size)
        assertEquals("test_job_001", historyList[0].jobId)
        assertEquals("queued", historyList[0].status)
    }

    @Test
    fun updateJobStatus_updatesStatusAndEnhancedPathInRoom() = runBlocking {
        val testJob = ProcessingHistory(
            jobId = "test_job_002",
            userId = "user_abc",
            status = "processing"
        )
        repository.createJob(testJob)

        val updateResult = repository.updateJobStatus(
            jobId = "test_job_002",
            status = "completed",
            localEnhancedPath = "/storage/emulated/0/Pictures/ClarityBoost/enhanced_002.jpg"
        )
        assertTrue(updateResult.isSuccess)

        val observed = repository.observeJob("test_job_002").first()
        assertNotNull(observed)
        assertEquals("completed", observed?.status)
        assertEquals("/storage/emulated/0/Pictures/ClarityBoost/enhanced_002.jpg", observed?.localEnhancedPath)
        assertNotNull(observed?.completedAt)
    }

    @Test
    fun repeatedWorkerExecution_doesNotCreateDuplicateRecords() = runBlocking {
        val stableJobId = "worker_job_stable_123"
        val initialJob = ProcessingHistory(
            jobId = stableJobId,
            userId = "user_123",
            status = "queued"
        )

        // Worker execution 1: create job
        repository.createJob(initialJob)

        // Worker execution 2 (retry / re-enqueue): create same job again
        repository.createJob(initialJob.copy(status = "processing"))

        // Worker execution 3: completion
        repository.updateJobStatus(stableJobId, "completed", localEnhancedPath = "/path/result.jpg")

        val history = repository.getJobHistory("user_123").first()
        // Must contain exactly 1 entry, never duplicated
        assertEquals(1, history.size)
        assertEquals(stableJobId, history[0].jobId)
        assertEquals("completed", history[0].status)
    }

    @Test
    fun filters_returnCorrectFilteredResults() = runBlocking {
        repository.createJob(ProcessingHistory(jobId = "job_1", userId = "user_1", status = "completed", enhancementType = "UPSCALE_4X"))
        repository.createJob(ProcessingHistory(jobId = "job_2", userId = "user_1", status = "failed", enhancementType = "restore_face"))
        repository.createJob(ProcessingHistory(jobId = "job_3", userId = "user_1", status = "completed", enhancementType = "denoise"))

        val completedJobs = repository.getJobsByStatus("user_1", "completed").first()
        assertEquals(2, completedJobs.size)
        assertTrue(completedJobs.all { it.status == "completed" })

        val failedJobs = repository.getJobsByStatus("user_1", "failed").first()
        assertEquals(1, failedJobs.size)
        assertEquals("job_2", failedJobs[0].jobId)

        // Favorite toggle test
        repository.toggleFavorite("job_1", true)
        val favorites = repository.getFavoritedJobs("user_1").first()
        assertEquals(1, favorites.size)
        assertEquals("job_1", favorites[0].jobId)
        assertTrue(favorites[0].isFavorited)
    }

    @Test
    fun softDelete_excludesDeletedJobsFromHistory() = runBlocking {
        repository.createJob(ProcessingHistory(jobId = "job_del_1", userId = "user_1", status = "completed"))
        repository.createJob(ProcessingHistory(jobId = "job_del_2", userId = "user_1", status = "completed"))

        assertEquals(2, repository.getJobHistory("user_1").first().size)

        repository.softDeleteJob("job_del_1")

        val remaining = repository.getJobHistory("user_1").first()
        assertEquals(1, remaining.size)
        assertEquals("job_del_2", remaining[0].jobId)
    }

    @Test
    fun guestModeAndOffline_fullyOperationalWithoutNetwork() = runBlocking {
        // In guest mode, userId is "guest" or "guest_user", network is completely disabled
        val guestJob = ProcessingHistory(
            jobId = "guest_job_999",
            userId = "guest",
            originalFileUrl = "file:///temp/input.jpg",
            status = "completed",
            localEnhancedPath = "/storage/emulated/0/Pictures/ClarityBoost/guest_999.jpg"
        )

        val createResult = repository.createJob(guestJob)
        assertTrue(createResult.isSuccess)

        val guestHistory = repository.getJobHistory("guest").first()
        assertEquals(1, guestHistory.size)
        assertEquals("guest_job_999", guestHistory[0].jobId)
        assertEquals("completed", guestHistory[0].status)
    }

    @Test
    fun databaseReopen_preservesHistoryAcrossProcessDeath() = runBlocking {
        context.deleteDatabase("test_persistent.db")

        // Phase 1: Open DB, insert job, close DB (simulating process run)
        val realDb1 = Room.databaseBuilder(context, AppDatabase::class.java, "test_persistent.db")
            .allowMainThreadQueries()
            .build()
        val repo1 = ProcessingHistoryRepositoryImpl(firestore, realDb1.enhancementJobDao())

        repo1.createJob(ProcessingHistory(
            jobId = "survivor_job_777",
            userId = "user_reopen",
            status = "completed",
            localEnhancedPath = "/pictures/survivor.jpg"
        ))
        realDb1.close()

        // Phase 2: Reopen DB on same file (simulating app relaunch after process death)
        val realDb2 = Room.databaseBuilder(context, AppDatabase::class.java, "test_persistent.db")
            .allowMainThreadQueries()
            .build()
        val repo2 = ProcessingHistoryRepositoryImpl(firestore, realDb2.enhancementJobDao())

        val historyAfterRestart = repo2.getJobHistory("user_reopen").first()
        realDb2.close()
        context.deleteDatabase("test_persistent.db")

        assertEquals(1, historyAfterRestart.size)
        assertEquals("survivor_job_777", historyAfterRestart[0].jobId)
        assertEquals("/pictures/survivor.jpg", historyAfterRestart[0].localEnhancedPath)
    }
}
