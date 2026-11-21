package com.clarityboost.app.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.ai.ModelAssetManager
import com.clarityboost.app.ai.OrtFaceRestorer
import com.clarityboost.app.ai.OrtUpscaler
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.data.enhancement.EnhancementAlgorithms
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.data.enhancement.ProcessingThrottler
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import com.clarityboost.app.data.local.AppDatabase
import com.clarityboost.app.data.local.dao.EnhancementJobDao
import com.clarityboost.app.data.local.entity.EnhancementJobEntity
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.data.repository.ProcessingHistoryRepositoryImpl
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.utils.MediaStoreSaver
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhaseBOfflinePersistenceTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var dao: EnhancementJobDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("phaseb_test.db")
        db = Room.databaseBuilder(context, AppDatabase::class.java, "phaseb_test.db")
            .allowMainThreadQueries()
            .build()
        dao = db.enhancementJobDao()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase("phaseb_test.db")
    }

    @Test
    fun test01_roomPersistenceAndReopenOnDevice() = runBlocking {
        // Insert jobs
        dao.insertJob(EnhancementJobEntity(
            jobId = "offline_job_001",
            userId = "guest",
            status = "completed",
            enhancementType = "UPSCALE_4X",
            localEnhancedPath = "/storage/emulated/0/Pictures/ClarityBoost/offline_001.jpg"
        ))

        dao.insertJob(EnhancementJobEntity(
            jobId = "offline_job_002",
            userId = "guest",
            status = "failed",
            enhancementType = "restore_face",
            errorMessage = "Out of memory"
        ))

        // Check history
        val history = dao.getJobHistory("guest").first()
        assertEquals(2, history.size)

        // Check filter by status
        val completedOnly = dao.getJobsByStatus("guest", "completed").first()
        assertEquals(1, completedOnly.size)
        assertEquals("offline_job_001", completedOnly[0].jobId)

        // Check favorite
        dao.updateFavorite("offline_job_001", true)
        val favorites = dao.getFavoritedJobs("guest").first()
        assertEquals(1, favorites.size)
        assertEquals("offline_job_001", favorites[0].jobId)

        // Simulate Process Death: Close and Reopen
        db.close()
        val reopenedDb = Room.databaseBuilder(context, AppDatabase::class.java, "phaseb_test.db")
            .allowMainThreadQueries()
            .build()
        val reopenedDao = reopenedDb.enhancementJobDao()

        val historyAfterRestart = reopenedDao.getJobHistory("guest").first()
        assertEquals(2, historyAfterRestart.size)
        val jobIds = historyAfterRestart.map { it.jobId }
        assertTrue(jobIds.contains("offline_job_001"))
        assertTrue(jobIds.contains("offline_job_002"))
        val job001 = historyAfterRestart.first { it.jobId == "offline_job_001" }
        assertTrue(job001.isFavorited)
        reopenedDb.close()
    }

    @Test
    fun test02_repositoryOfflineHandlingWithoutNetwork() = runBlocking {
        val firestore = FirebaseFirestore.getInstance()
        val repository = ProcessingHistoryRepositoryImpl(firestore, dao)

        val guestJob = ProcessingHistory(
            jobId = "guest_repo_job",
            userId = "guest",
            status = "queued",
            enhancementType = "UPSCALE_4X"
        )

        val createResult = repository.createJob(guestJob)
        assertTrue(createResult.isSuccess)

        // Update status to completed
        repository.updateJobStatus("guest_repo_job", "completed", localEnhancedPath = "/pictures/test.jpg")

        val retrieved = repository.observeJob("guest_repo_job").first()
        assertNotNull(retrieved)
        assertEquals("completed", retrieved?.status)
        assertEquals("/pictures/test.jpg", retrieved?.localEnhancedPath)
    }

    @Test
    fun test03_realOnDeviceEnhancementWorkflow() = runBlocking {
        // Initialize OpenCV
        val loadedOpenCv = try {
            System.loadLibrary("opencv_java4")
            true
        } catch (_: Throwable) {
            OpenCVLoader.initDebug()
        }
        assertTrue("OpenCV must initialize", loadedOpenCv)

        // Locate input test image
        val tmpFile = File("/data/local/tmp/closeup_portrait.jpeg")
        val cacheDir = File(context.cacheDir, "pictures").apply { mkdirs() }
        val targetFile = File(cacheDir, "closeup_portrait.jpeg")
        if (tmpFile.exists() && (!targetFile.exists() || targetFile.length() == 0L)) {
            tmpFile.copyTo(targetFile, overwrite = true)
        }

        if (!targetFile.exists()) {
            return@runBlocking // Skip if input wasn't available
        }

        val modelAssetManager = ModelAssetManager(context)
        val ortUpscaler = OrtUpscaler(modelAssetManager)
        val ortFaceRestorer = OrtFaceRestorer(modelAssetManager)
        val analyticsManager = AnalyticsManager(FirebaseAnalytics.getInstance(context))
        val throttler = ProcessingThrottler(context)
        val qualitySelector = EnhancementQualitySelector(context, throttler)
        val deviceCapabilityManager = DeviceCapabilityManager(context, analyticsManager)
        val sceneAnalyzer = SceneAnalyzer(context, deviceCapabilityManager)

        val localImageEnhancer = LocalImageEnhancer(
            context = context,
            sceneAnalyzer = sceneAnalyzer,
            algorithms = EnhancementAlgorithms,
            ortUpscaler = ortUpscaler,
            ortFaceRestorer = ortFaceRestorer,
            throttler = throttler,
            qualitySelector = qualitySelector,
            deviceCapabilityManager = deviceCapabilityManager
        )

        val firestore = FirebaseFirestore.getInstance()
        val repository = ProcessingHistoryRepositoryImpl(firestore, dao)
        val mediaStoreSaver = MediaStoreSaver(context)

        val jobId = "e2e_offline_test_job"
        // 1. Record job locally in Room
        repository.createJob(ProcessingHistory(
            jobId = jobId,
            userId = "guest",
            status = "queued",
            enhancementType = "UPSCALE_4X"
        ))

        // 2. Perform real on-device enhancement
        val enhanceResult = localImageEnhancer.enhance(
            inputUri = Uri.fromFile(targetFile),
            type = EnhancementType.UPSCALE_4X,
            jobId = jobId
        )
        assertTrue("Enhancement must succeed", enhanceResult.isSuccess)
        val enhancedFile = enhanceResult.getOrThrow()
        assertTrue("Enhanced file must exist", enhancedFile.exists())

        // 3. Save to MediaStore gallery
        val galleryResult = mediaStoreSaver.saveImageToGallery(enhancedFile, "enhanced_$jobId.jpg")
        assertTrue("MediaStore save must succeed", galleryResult.isSuccess)
        val galleryUri = galleryResult.getOrThrow()
        assertNotNull(galleryUri)

        // 4. Update status in Room
        repository.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri.toString())

        // 5. Verify in Room
        val savedJob = repository.observeJob(jobId).first()
        assertNotNull(savedJob)
        assertEquals("completed", savedJob?.status)
        assertNotNull(savedJob?.localEnhancedPath)
        assertEquals(galleryUri.toString(), savedJob?.localEnhancedPath)

        ortFaceRestorer.release()
        ortUpscaler.release()
    }
}
