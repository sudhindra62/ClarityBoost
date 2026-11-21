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
     * The image must be pushed to this location via adb before running the test:
     *   adb push test_inputs/closeup_portrait.jpeg /data/local/tmp/closeup_portrait.jpeg
     *   adb shell run-as com.clarityboost.app cp /data/local/tmp/closeup_portrait.jpeg /data/data/com.clarityboost.app/cache/pictures/closeup_portrait.jpeg
     */
    private fun setupTestImage(): Uri {
        val cacheDir = File(context.cacheDir, "pictures")
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val privateFile = File(cacheDir, "closeup_portrait.jpeg")
        if (!privateFile.exists()) {
            Assert.fail("Image not found in cache directory: ${privateFile.absolutePath}")
        }
        // Use the FileProvider authority from the manifest: "${applicationId}.fileprovider"
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, privateFile)
    }

    @Test
    fun testProductionEnhancementPipelineExecutesAndProducesOutput() {
        // Arrange
        val inputUri = setupTestImage()
        // Try to decode the image from the Uri to see if it's valid
        val bitmapFromUri = try {
            context.contentResolver.openInputStream(inputUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (e: Exception) {
            null
        }
        if (bitmapFromUri == null) {
            Log.e("LocalImageEnhancerTest", "Failed to decode image from Uri: $inputUri")
        } else {
            Log.d("LocalImageEnhancerTest", "Successfully decoded image from Uri: ${bitmapFromUri.width}x${bitmapFromUri.height}")
            bitmapFromUri.recycle()
        }
        // Try to decode the image from the file directly
        val cacheDir = File(context.cacheDir, "pictures")
        val file = File(cacheDir, "closeup_portrait.jpeg")
        val bitmapFromFile = BitmapFactory.decodeFile(file.absolutePath)
        if (bitmapFromFile == null) {
            Log.e("LocalImageEnhancerTest", "Failed to decode image from file: ${file.absolutePath}")
        } else {
            Log.d("LocalImageEnhancerTest", "Successfully decoded image from file: ${bitmapFromFile.width}x${bitmapFromFile.height}")
            bitmapFromFile.recycle()
        }
        val jobId = java.util.UUID.randomUUID().toString()
        val enhancementType = EnhancementType.UPSCALE_4X

        // Create real SceneAnalyzer instance (analyze function won't be called)
        val sceneAnalyzer = SceneAnalyzer(
                ApplicationProvider.getApplicationContext(),
                deviceCapabilityManager
        )

        // Create the LocalImageEnhancer instance with real dependencies
        val localImageEnhancer = com.clarityboost.app.data.enhancement.LocalImageEnhancer(
            context,
            sceneAnalyzer,
            EnhancementAlgorithms, // use the object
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

        // Debug logging using Android Log
        Log.d("LocalImageEnhancerTest", "Enhancement result type: ${result::class.simpleName}")
        Log.d("LocalImageEnhancerTest", "Enhancement result: $result")
        if (result.isSuccess) {
            Log.d("LocalImageEnhancerTest", "Success: ${result.getOrThrow()}")
        } else {
            Log.e("LocalImageEnhancerTest", "Failure: ${result.exceptionOrNull()}", result.exceptionOrNull())
        }

        // Assert
        Assert.assertNotNull("Enhancement result should not be null", result)
        val outputFile = result.getOrElse { File("") }
        Assert.assertTrue("Output file should exist", outputFile.exists())
        Assert.assertTrue("Output file should not be empty", outputFile.length() > 0)
    }
}