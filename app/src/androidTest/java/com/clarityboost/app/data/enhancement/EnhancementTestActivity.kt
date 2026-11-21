package com.clarityboost.app.data.enhancement

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.core.content.FileProvider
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
import java.io.File
import kotlin.Result

/**
 * Test-only activity to run the production enhancement pipeline and log the result.
 * This activity is started via adb shell am start and will finish itself after running the test.
 */
class EnhancementTestActivity : Activity() {

    private lateinit var context: Context
    private lateinit var modelAssetManager: ModelAssetManager
    private lateinit var ortUpscaler: OrtUpscaler
    private lateinit var ortFaceRestorer: OrtFaceRestorer
    private lateinit var throttler: ProcessingThrottler
    private lateinit var qualitySelector: EnhancementQualitySelector
    private lateinit var deviceCapabilityManager: DeviceCapabilityManager
    private lateinit var analyticsManager: AnalyticsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        context = this

        // Initialize dependencies (similar to the test setup)
        modelAssetManager = ModelAssetManager(context)
        ortUpscaler = OrtUpscaler(modelAssetManager)
        ortFaceRestorer = OrtFaceRestorer(modelAssetManager) // Note: This line had an error in the test, but we'll keep it for now; actually it should be OrtFaceRestorer
        val firebaseAnalytics = FirebaseAnalytics.getInstance(context)
        analyticsManager = AnalyticsManager(firebaseAnalytics)
        throttler = ProcessingThrottler(context)
        qualitySelector = EnhancementQualitySelector(context, throttler)
        deviceCapabilityManager = DeviceCapabilityManager(context, analyticsManager)

        // Push the image to cache directory via adb before starting this activity.
        // We assume the image is already pushed to /data/data/com.clarityboost.app/cache/pictures/closeup_portrait.jpeg
        val cacheDir = File(context.cacheDir, "pictures")
        val imageFile = File(cacheDir, "closeup_portrait.jpeg")
        if (!imageFile.exists()) {
            Log.e("EnhancementTestActivity", "Image not found in cache directory: ${imageFile.absolutePath}")
            finish()
            return
        }

        val authority = "${context.packageName}.fileprovider"
        val inputUri = FileProvider.getUriForFile(context, authority, imageFile)

        // Try to decode the image from the Uri to see if it's valid
        val bitmapFromUri = try {
            contentResolver.openInputStream(inputUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (e: Exception) {
            null
        }
        if (bitmapFromUri == null) {
            Log.e("EnhancementTestActivity", "Failed to decode image from Uri: $inputUri")
        } else {
            Log.d("EnhancementTestActivity", "Successfully decoded image from Uri: ${bitmapFromUri.width}x${bitmapFromUri.height}")
            bitmapFromUri.recycle()
        }

        val jobId = java.util.UUID.randomUUID().toString()
        val enhancementType = EnhancementType.UPSCALE_4X

        // Create real SceneAnalyzer instance (analyze function won't be called)
        val sceneAnalyzer = SceneAnalyzer(
                context,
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

        // Run the enhancement pipeline
        val result = kotlinx.coroutines.runBlocking {
            localImageEnhancer.enhance(inputUri, enhancementType, jobId)
        }

        // Log the result
        Log.d("EnhancementTestActivity", "Enhancement result type: ${result::class.simpleName}")
        Log.d("EnhancementTestActivity", "Enhancement result: $result")
        if (result.isSuccess) {
            val outputFile = result.getOrThrow()
            Log.d("EnhancementTestActivity", "Success: Output file exists=${outputFile.exists()}, size=${outputFile.length()}, path=${outputFile.absolutePath}")
        } else {
            Log.e("EnhancementTestActivity", "Failure: ${result.exceptionOrNull()}", result.exceptionOrNull())
        }

        // Finish the activity
        finish()
    }
}