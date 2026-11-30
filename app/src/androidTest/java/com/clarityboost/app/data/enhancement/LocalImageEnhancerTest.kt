package com.clarityboost.app.data.enhancement

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.ai.ModelAssetManager
import com.clarityboost.app.ai.OrtFaceRestorer
import com.clarityboost.app.ai.OrtUpscaler
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import com.clarityboost.app.data.enhancement.ColorProfile
import com.clarityboost.app.data.enhancement.WhiteBalanceInfo
import com.clarityboost.app.data.enhancement.EnhancementAlgorithms
import com.clarityboost.app.data.enhancement.ProcessingThrottler
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.domain.model.EnhancementType
import com.google.firebase.analytics.FirebaseAnalytics
import com.clarityboost.app.analytics.AnalyticsManager
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import kotlin.Result
import java.io.File

/**
 * Test-only harness to invoke the production enhancement pipeline for a single image.
 * This test collects evidence of actual production pipeline execution by running the
 * LocalImageEnhancer with real dependencies (except for SceneAnalyzer which is mocked).
 */
@RunWith(AndroidJUnit4::class)
class LocalImageEnhancerTest {

    private lateinit var context: Context
    private lateinit var modelAssetManager: ModelAssetManager
    private lateinit var ortUpscaler: OrtUpscaler
    private lateinit var ortFaceRestorer: OrtFaceRestorer
    private lateinit var throttler: ProcessingThrottler
    private lateinit var qualitySelector: EnhancementQualitySelector
    private lateinit var analyticsManager: AnalyticsManager
    private lateinit var deviceCapabilityManager: DeviceCapabilityManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        modelAssetManager = ModelAssetManager(context)
        ortUpscaler = OrtUpscaler(modelAssetManager)
        ortFaceRestorer = OrtFaceRestorer(modelAssetManager)
        val firebaseAnalytics = FirebaseAnalytics.getInstance(context)
        analyticsManager = AnalyticsManager(firebaseAnalytics)
        throttler = ProcessingThrottler(context)
        qualitySelector = EnhancementQualitySelector(context, throttler)
        deviceCapabilityManager = DeviceCapabilityManager(context, analyticsManager)
    }

    /**
     * Returns the test image from the app's cache directory under pictures/.
     * Copies from /data/local/tmp/ if not already present in private cache.
     */
    private fun setupTestImage(filename: String = "closeup_portrait.jpeg"): Uri {
        val cacheDir = File(context.cacheDir, "pictures")
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val privateFile = File(cacheDir, filename)
        if (!privateFile.exists() || privateFile.length() == 0L) {
            val tmpSource = File("/data/local/tmp", filename)
            if (tmpSource.exists() && tmpSource.length() > 0L) {
                tmpSource.copyTo(privateFile, overwrite = true)
                Log.i("LocalImageEnhancerTest", "Copied $filename from /data/local/tmp to ${privateFile.absolutePath}")
            } else {
                Assert.fail("Image not found in cache or /data/local/tmp: $filename")
            }
        }
        // Use the FileProvider authority from the manifest: "${applicationId}.fileprovider"
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, privateFile)
    }

    @Test
    fun testProductionEnhancementPipelineExecutesAndProducesOutput() {
        // Arrange
        val inputUri = setupTestImage("closeup_portrait.jpeg")
        val jobId = java.util.UUID.randomUUID().toString()
        val enhancementType = EnhancementType.UPSCALE_4X

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        // Act
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId)
        }

        Log.d("LocalImageEnhancerTest", "Enhancement result: $result")
        Assert.assertTrue("Enhancement must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file should exist", outputFile.exists())
        Assert.assertTrue("Output file should not be empty", outputFile.length() > 0)
    }

    @Test
    fun testEnhance_TEST_01_Male_Low_Quality_Input() {
        val inputUri = setupTestImage("TEST_01_Male_Low_Quality_Input.png")
        val jobId = "test_01_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        val enhancementType = EnhancementType.FACE_RESTORE

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId, featureId = "ai_face_restoration")
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i("LocalImageEnhancerTest", "TEST_01 finished in ${elapsedMs}ms, result: $result")

        Assert.assertTrue("TEST_01 enhancement must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file must have content", outputFile.length() > 0)

        // Stage 10: Save directly to MediaStore in Pictures/ClarityBoost
        val mediaStoreSaver = com.clarityboost.app.utils.MediaStoreSaver(context)
        val saveResult = mediaStoreSaver.saveImageToGallery(outputFile, "ClarityBoost_TEST_01_Enhanced.png")
        Assert.assertTrue("MediaStore save must succeed", saveResult.isSuccess)
        val galleryUri = saveResult.getOrThrow()
        Assert.assertNotNull("Gallery URI must be returned", galleryUri)
        Log.i("LocalImageEnhancerTest", "TEST_01 saved to gallery: $galleryUri")
    }

    @Test
    fun testEnhance_TEST_02_Male_Low_Quality_Input() {
        val inputUri = setupTestImage("TEST_02_Male_Low_Quality_Input.jpeg")
        val jobId = "test_02_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        val enhancementType = EnhancementType.FACE_RESTORE

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId, featureId = "ai_face_restoration")
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i("LocalImageEnhancerTest", "TEST_02 finished in ${elapsedMs}ms, result: $result")

        Assert.assertTrue("TEST_02 enhancement must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file must have content", outputFile.length() > 0)

        // Stage 10: Save directly to MediaStore in Pictures/ClarityBoost
        val mediaStoreSaver = com.clarityboost.app.utils.MediaStoreSaver(context)
        val saveResult = mediaStoreSaver.saveImageToGallery(outputFile, "ClarityBoost_TEST_02_Enhanced.png")
        Assert.assertTrue("MediaStore save must succeed", saveResult.isSuccess)
        val galleryUri = saveResult.getOrThrow()
        Assert.assertNotNull("Gallery URI must be returned", galleryUri)
        Log.i("LocalImageEnhancerTest", "TEST_02 saved to gallery: $galleryUri")
    }

    @Test
    fun testEnhance_TEST_01_BackgroundDepthMatting() {
        val inputUri = setupTestImage("TEST_01_Male_Low_Quality_Input.png")
        val jobId = "bg_test01_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        val enhancementType = EnhancementType.BACKGROUND_ENHANCE

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId, featureId = "background_enhance")
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i("LocalImageEnhancerTest", "BackgroundDepthMatting finished in ${elapsedMs}ms, result: $result")

        Assert.assertTrue("Background enhancement must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file must have content", outputFile.length() > 0)

        val mediaStoreSaver = com.clarityboost.app.utils.MediaStoreSaver(context)
        val saveResult = mediaStoreSaver.saveImageToGallery(outputFile, "ClarityBoost_TEST_01_BackgroundDefocus.png")
        Assert.assertTrue("MediaStore save must succeed", saveResult.isSuccess)
    }

    @Test
    fun testEnhance_TEST_02_ScratchDamageInpaint() {
        val inputUri = setupTestImage("TEST_02_Male_Low_Quality_Input.jpeg")
        val jobId = "scratch_test02_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        val enhancementType = EnhancementType.SCRATCH_REMOVAL

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId, featureId = "scratch_removal")
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i("LocalImageEnhancerTest", "ScratchDamageInpaint finished in ${elapsedMs}ms, result: $result")

        Assert.assertTrue("Scratch removal must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file must have content", outputFile.length() > 0)

        val mediaStoreSaver = com.clarityboost.app.utils.MediaStoreSaver(context)
        val saveResult = mediaStoreSaver.saveImageToGallery(outputFile, "ClarityBoost_TEST_02_ScratchInpaint.png")
        Assert.assertTrue("MediaStore save must succeed", saveResult.isSuccess)
    }

    @Test
    fun testEnhance_TEST_01_NaturalClarity() {
        val inputUri = setupTestImage("TEST_01_Male_Low_Quality_Input.png")
        val jobId = "clarity_test01_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        val enhancementType = EnhancementType.AUTO

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId, featureId = "ai_auto_enhance")
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i("LocalImageEnhancerTest", "NaturalClarity TEST_01 finished in ${elapsedMs}ms, result: $result")

        Assert.assertTrue("Natural clarity enhancement must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file must have content", outputFile.length() > 0)

        val mediaStoreSaver = com.clarityboost.app.utils.MediaStoreSaver(context)
        val saveResult = mediaStoreSaver.saveImageToGallery(outputFile, "ClarityBoost_TEST_01_NaturalClarity.png")
        Assert.assertTrue("MediaStore save must succeed", saveResult.isSuccess)
    }

    @Test
    fun testEnhance_TEST_02_NaturalClarity() {
        val inputUri = setupTestImage("TEST_02_Male_Low_Quality_Input.jpeg")
        val jobId = "clarity_test02_" + java.util.UUID.randomUUID().toString().substring(0, 8)
        val enhancementType = EnhancementType.AUTO

        val sceneAnalyzer = SceneAnalyzer(
            ApplicationProvider.getApplicationContext(),
            deviceCapabilityManager
        )

        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager
        )

        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId, featureId = "ai_auto_enhance")
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i("LocalImageEnhancerTest", "NaturalClarity TEST_02 finished in ${elapsedMs}ms, result: $result")

        Assert.assertTrue("Natural clarity enhancement must succeed", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file must have content", outputFile.length() > 0)

        val mediaStoreSaver = com.clarityboost.app.utils.MediaStoreSaver(context)
        val saveResult = mediaStoreSaver.saveImageToGallery(outputFile, "ClarityBoost_TEST_02_NaturalClarity.png")
        Assert.assertTrue("MediaStore save must succeed", saveResult.isSuccess)
    }
}