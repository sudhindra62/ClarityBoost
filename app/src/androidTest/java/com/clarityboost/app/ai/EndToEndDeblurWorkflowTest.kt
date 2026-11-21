package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.data.enhancement.EnhancementAlgorithms
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.data.enhancement.ProcessingThrottler
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import com.clarityboost.app.domain.model.EnhancementType
import org.json.JSONObject
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
class EndToEndDeblurWorkflowTest {

    private val tag = "DeblurWorkflowTest"
    private lateinit var context: Context
    private lateinit var localImageEnhancer: LocalImageEnhancer

    private val outputDir: File by lazy {
        File(context.filesDir, "test_outputs").apply { mkdirs() }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val loadedOpenCv = try {
            System.loadLibrary("opencv_java4")
            true
        } catch (_: Throwable) {
            OpenCVLoader.initDebug()
        }
        Assert.assertTrue("OpenCV must initialize", loadedOpenCv)

        val analytics = com.clarityboost.app.analytics.AnalyticsManager(
            com.google.firebase.analytics.FirebaseAnalytics.getInstance(context)
        )
        val devCap = DeviceCapabilityManager(context, analytics)
        val sceneAnalyzer = SceneAnalyzer(context, devCap)
        val algorithms = EnhancementAlgorithms
        val modelAssetManager = ModelAssetManager(context)
        val ortUpscaler = OrtUpscaler(modelAssetManager)
        val ortFaceRestorer = OrtFaceRestorer(modelAssetManager)
        val ortDeblurrer = OrtDeblurrer(modelAssetManager)
        val throttler = ProcessingThrottler(context)
        val qualitySelector = EnhancementQualitySelector(context, throttler)
        val stageExecutor = EnhancementStageExecutor(
            sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer, ortDeblurrer
        )

        localImageEnhancer = LocalImageEnhancer(
            context = context,
            sceneAnalyzer = sceneAnalyzer,
            algorithms = algorithms,
            ortUpscaler = ortUpscaler,
            ortFaceRestorer = ortFaceRestorer,
            throttler = throttler,
            qualitySelector = qualitySelector,
            deviceCapabilityManager = devCap,
            stageExecutor = stageExecutor,
            ortDeblurrer = ortDeblurrer
        )
    }

    @Test
    fun testEndToEndDeblurWorkflow() {
        Log.i(tag, "=== Starting End-to-End AI Deblur Pipeline Workflow Test ===")
        val inputFile = ensureInputFile()
        Assert.assertTrue("Synthetic motion blurred input must exist", inputFile.exists() && inputFile.length() > 0)

        val inputUri = Uri.fromFile(inputFile)
        val jobId = "job_e2e_deblur_${System.currentTimeMillis()}"

        val reportedProgress = mutableListOf<Pair<Int, String>>()
        val startMs = System.currentTimeMillis()

        val result = runBlocking {
            localImageEnhancer.enhance(
                inputUri = inputUri,
                type = EnhancementType.DEBLUR,
                jobId = jobId,
                featureId = "ai_deblur",
                onProgress = { pct, stage ->
                    Log.i(tag, "Progress: $pct% - $stage")
                    reportedProgress.add(pct to stage)
                }
            )
        }
        val elapsedMs = System.currentTimeMillis() - startMs

        Assert.assertTrue("Result must be success: ${result.exceptionOrNull()?.message}", result.isSuccess)
        val outputFile = result.getOrThrow()
        Assert.assertTrue("Output file must exist", outputFile.exists())
        Assert.assertTrue("Output file size must be > 50KB", outputFile.length() > 50_000)

        // Verify output can decode
        val outputBmp = BitmapFactory.decodeFile(outputFile.absolutePath)
        Assert.assertNotNull("Output bitmap must decode", outputBmp)
        Assert.assertEquals("Width must match input", 740, outputBmp.width)
        Assert.assertEquals("Height must match input", 740, outputBmp.height)

        // Copy to test_outputs
        val destFile = File(outputDir, "06_e2e_deblur_workflow_result.png")
        outputFile.copyTo(destFile, overwrite = true)

        val manifest = JSONObject().apply {
            put("case_id", "test_e2e_deblur_workflow")
            put("feature_id", "ai_deblur")
            put("enhancement_type", "DEBLUR")
            put("job_id", jobId)
            put("input_path", inputFile.absolutePath)
            put("input_bytes", inputFile.length())
            put("output_path", destFile.absolutePath)
            put("output_bytes", destFile.length())
            put("output_dimensions", "${outputBmp.width}x${outputBmp.height}")
            put("elapsed_ms", elapsedMs)
            put("progress_reports_count", reportedProgress.size)
            put("status", "SUCCESS")
        }
        val manifestFile = File(outputDir, "06_e2e_deblur_workflow_result.json")
        FileOutputStream(manifestFile).use { fos ->
            fos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
        }

        outputBmp.recycle()
        Log.i(tag, "=== End-to-End AI Deblur Pipeline Workflow Test PASSED in ${elapsedMs}ms ===")
    }

    private fun ensureInputFile(): File {
        val target = File(outputDir, "05_synthetic_motion_blurred.png")
        if (target.exists() && target.length() > 0) return target

        val candidates = listOf(
            File("/data/local/tmp/portrait_source_november10.jpg"),
            File("/sdcard/portrait_source_november10.jpg"),
            File("/sdcard/Download/portrait_source_november10.jpg"),
            File(context.filesDir, "portrait_source_november10.jpg")
        )
        val src = candidates.firstOrNull { it.exists() && it.length() > 0 }
            ?: throw IllegalStateException("Neither 05_synthetic_motion_blurred.png nor portrait source exists")

        val inputBmp = BitmapFactory.decodeFile(src.absolutePath)
        val kernelSize = 15
        val kernel = org.opencv.core.Mat.zeros(kernelSize, kernelSize, org.opencv.core.CvType.CV_32F)
        val valArray = floatArrayOf(1.0f / kernelSize.toFloat())
        for (i in 0 until kernelSize) {
            kernel.put(i, i, valArray)
        }
        val origMat = org.opencv.core.Mat()
        val blurredMat = org.opencv.core.Mat()
        org.opencv.android.Utils.bitmapToMat(inputBmp, origMat)
        org.opencv.imgproc.Imgproc.filter2D(origMat, blurredMat, -1, kernel)
        kernel.release()
        val blurredBmp = Bitmap.createBitmap(inputBmp.width, inputBmp.height, Bitmap.Config.ARGB_8888)
        org.opencv.android.Utils.matToBitmap(blurredMat, blurredBmp)
        FileOutputStream(target).use { fos ->
            blurredBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        origMat.release()
        blurredMat.release()
        blurredBmp.recycle()
        inputBmp.recycle()
        return target
    }
}
