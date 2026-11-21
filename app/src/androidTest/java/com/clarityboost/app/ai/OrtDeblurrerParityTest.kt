package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
class OrtDeblurrerParityTest {

    private val tag = "OrtDeblurrerTest"
    private lateinit var context: Context
    private lateinit var modelAssetManager: ModelAssetManager
    private lateinit var ortDeblurrer: OrtDeblurrer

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

        modelAssetManager = ModelAssetManager(context)
        ortDeblurrer = OrtDeblurrer(modelAssetManager)
    }

    @After
    fun tearDown() {
        ortDeblurrer.release()
    }

    @Test
    fun test01_nafnet_model_load_and_initialization() {
        Log.i(tag, "=== [Test 01] Verifying NAFNet Initialization ===")
        Assert.assertFalse("Should not be initialized initially", ortDeblurrer.isInitialized())
        ortDeblurrer.initialize()
        Assert.assertTrue("Should be initialized after initialize()", ortDeblurrer.isInitialized())
        ortDeblurrer.release()
        Assert.assertFalse("Should be uninitialized after release()", ortDeblurrer.isInitialized())
        Log.i(tag, "=== [Test 01] Passed ===")
    }

    @Test
    fun test02_nafnet_motion_deblur_synthetic() {
        Log.i(tag, "=== [Test 02] NAFNet Motion Deblur on Synthetic Motion Blur ===")
        val testFile = findInputFile("portrait_source_november10.jpg")
        val inputBmp = BitmapFactory.decodeFile(testFile.absolutePath)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        val inW = inputBmp.width
        val inH = inputBmp.height

        // Apply synthetic linear motion blur using OpenCV 15x15 kernel @ 45 degrees
        val kernelSize = 15
        val kernel = Mat.zeros(kernelSize, kernelSize, CvType.CV_32F)
        val valArray = floatArrayOf(1.0f / kernelSize.toFloat())
        for (i in 0 until kernelSize) {
            kernel.put(i, i, valArray)
        }

        val origMat = Mat()
        val blurredMat = Mat()
        Utils.bitmapToMat(inputBmp, origMat)
        Imgproc.filter2D(origMat, blurredMat, -1, kernel)
        kernel.release()

        val blurredBmp = Bitmap.createBitmap(inW, inH, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(blurredMat, blurredBmp)

        // Measure Laplacian variance of blurred image
        val blurredGray = Mat()
        Imgproc.cvtColor(blurredMat, blurredGray, Imgproc.COLOR_RGBA2GRAY)
        val blurredLap = Mat()
        Imgproc.Laplacian(blurredGray, blurredLap, CvType.CV_64F)
        val stdDevBlurred = org.opencv.core.MatOfDouble()
        val meanBlurred = org.opencv.core.MatOfDouble()
        org.opencv.core.Core.meanStdDev(blurredLap, meanBlurred, stdDevBlurred)
        val blurredVariance = stdDevBlurred.get(0, 0)[0] * stdDevBlurred.get(0, 0)[0]
        blurredLap.release()
        blurredGray.release()
        blurredMat.release()
        origMat.release()

        // Run NAFNet deblurring
        ortDeblurrer.initialize()
        val startMs = System.currentTimeMillis()
        val result = ortDeblurrer.deblur(blurredBmp)
        val elapsedMs = System.currentTimeMillis() - startMs

        Assert.assertTrue("DeblurResult must be Success", result is DeblurResult.Success)
        val successResult = result as DeblurResult.Success
        val deblurredBmp = successResult.bitmap

        Assert.assertEquals("Deblurred width must match input", inW, deblurredBmp.width)
        Assert.assertEquals("Deblurred height must match input", inH, deblurredBmp.height)

        // Measure Laplacian variance of deblurred image
        val deblurredMat = Mat()
        val deblurredGray = Mat()
        val deblurredLap = Mat()
        Utils.bitmapToMat(deblurredBmp, deblurredMat)
        Imgproc.cvtColor(deblurredMat, deblurredGray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.Laplacian(deblurredGray, deblurredLap, CvType.CV_64F)
        val stdDevDeblurred = org.opencv.core.MatOfDouble()
        val meanDeblurred = org.opencv.core.MatOfDouble()
        org.opencv.core.Core.meanStdDev(deblurredLap, meanDeblurred, stdDevDeblurred)
        val deblurredVariance = stdDevDeblurred.get(0, 0)[0] * stdDevDeblurred.get(0, 0)[0]
        deblurredLap.release()
        deblurredGray.release()
        deblurredMat.release()

        Log.i(tag, "Laplacian variance: blurred=$blurredVariance, deblurred=$deblurredVariance (ratio=${deblurredVariance / blurredVariance})")
        Assert.assertTrue("Deblurred variance ($deblurredVariance) must exceed blurred variance ($blurredVariance)", deblurredVariance > blurredVariance)

        // Save output artifacts
        val blurredFile = File(outputDir, "05_synthetic_motion_blurred.png")
        saveBitmapToPng(blurredBmp, blurredFile)
        val deblurredFile = File(outputDir, "05_nafnet_deblurred.png")
        saveBitmapToPng(deblurredBmp, deblurredFile)

        val manifest = JSONObject().apply {
            put("case_id", "test02_nafnet_motion_deblur_synthetic")
            put("feature_id", "ai_deblur")
            put("model_name", "nafnet_gopro_width32")
            put("input_filename", testFile.name)
            put("dimensions", "${inW}x${inH}")
            put("elapsed_ms", elapsedMs)
            put("tiles_processed", successResult.tilesProcessed)
            put("blurred_laplacian_variance", blurredVariance)
            put("deblurred_laplacian_variance", deblurredVariance)
            put("variance_gain_ratio", deblurredVariance / blurredVariance)
            put("status", "SUCCESS")
        }
        val manifestFile = File(outputDir, "05_nafnet_deblur_result.json")
        FileOutputStream(manifestFile).use { fos ->
            fos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
        }

        blurredBmp.recycle()
        inputBmp.recycle()
        deblurredBmp.recycle()
        Log.i(tag, "=== [Test 02] Passed successfully in ${elapsedMs}ms ===")
    }

    @Test
    fun test03_nafnet_cooperative_cancellation() {
        Log.i(tag, "=== [Test 03] Verifying Cooperative Mid-Inference Cancellation ===")
        val testFile = findInputFile("portrait_source_november10.jpg")
        val inputBmp = BitmapFactory.decodeFile(testFile.absolutePath)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)
        Assert.assertTrue("Input bitmap must be large enough for multi-tile inference (>384px)", inputBmp.width > 384)

        ortDeblurrer.initialize()
        var completedTiles = 0
        val result = ortDeblurrer.deblur(
            inputBmp,
            isCancelled = {
                // Trigger cancellation strictly after at least 1 tile has completed
                completedTiles >= 1
            },
            onProgress = { currentTile, totalTiles, elapsedTileMs ->
                Log.i(tag, "Tile $currentTile of $totalTiles completed in ${elapsedTileMs}ms")
                completedTiles = currentTile
            }
        )

        Assert.assertTrue("Result must be DeblurResult.Cancelled", result is DeblurResult.Cancelled)
        val cancelResult = result as DeblurResult.Cancelled
        Log.i(tag, "Cancellation message: ${cancelResult.message}, completedTiles=$completedTiles")
        Assert.assertTrue("Cancellation must occur after at least 1 tile completed", completedTiles >= 1)
        inputBmp.recycle()
        Log.i(tag, "=== [Test 03] Passed ===")
    }

    @Test
    fun test04_nafnet_paired_reference_psnr_ssim() {
        Log.i(tag, "=== [Test 04] NAFNet Paired-Reference PSNR/SSIM Evaluation ===")
        val testFile = findInputFile("portrait_source_november10.jpg")
        val fullBmp = BitmapFactory.decodeFile(testFile.absolutePath)
        Assert.assertNotNull("Input bitmap must decode", fullBmp)

        // Crop a clean 256x256 patch from center as ground-truth reference
        val cropX = (fullBmp.width - 256) / 2
        val cropY = (fullBmp.height - 256) / 2
        val sharpRefBmp = Bitmap.createBitmap(fullBmp, cropX, cropY, 256, 256)
        fullBmp.recycle()

        // Apply synthetic motion blur kernel (15x15 @ 45 deg)
        val kernelSize = 15
        val kernel = Mat.zeros(kernelSize, kernelSize, CvType.CV_32F)
        val valArray = floatArrayOf(1.0f / kernelSize.toFloat())
        for (i in 0 until kernelSize) {
            kernel.put(i, i, valArray)
        }

        val sharpMat = Mat()
        val blurredMat = Mat()
        Utils.bitmapToMat(sharpRefBmp, sharpMat)
        Imgproc.filter2D(sharpMat, blurredMat, -1, kernel)
        kernel.release()

        val blurredBmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(blurredMat, blurredBmp)

        // Compute baseline PSNR and SSIM between Sharp Reference and Blurred
        val sharpRgb = Mat()
        val blurredRgb = Mat()
        Imgproc.cvtColor(sharpMat, sharpRgb, Imgproc.COLOR_RGBA2RGB)
        Imgproc.cvtColor(blurredMat, blurredRgb, Imgproc.COLOR_RGBA2RGB)

        val blurredPsnr = Core.PSNR(sharpRgb, blurredRgb)
        val blurredSsim = computeSsim(sharpRgb, blurredRgb)
        Log.i(tag, "Baseline Blurred metrics: PSNR=${blurredPsnr}dB, SSIM=$blurredSsim")

        // Run NAFNet deblur
        ortDeblurrer.initialize()
        val result = ortDeblurrer.deblur(blurredBmp)
        Assert.assertTrue("DeblurResult must be Success", result is DeblurResult.Success)
        val deblurredBmp = (result as DeblurResult.Success).bitmap

        val deblurredMat = Mat()
        val deblurredRgb = Mat()
        Utils.bitmapToMat(deblurredBmp, deblurredMat)
        Imgproc.cvtColor(deblurredMat, deblurredRgb, Imgproc.COLOR_RGBA2RGB)

        val deblurredPsnr = Core.PSNR(sharpRgb, deblurredRgb)
        val deblurredSsim = computeSsim(sharpRgb, deblurredRgb)
        val psnrGain = deblurredPsnr - blurredPsnr
        val ssimGain = deblurredSsim - blurredSsim

        Log.i(tag, "Deblurred metrics: PSNR=${deblurredPsnr}dB (gain=+${psnrGain}dB), SSIM=$deblurredSsim (gain=+${ssimGain})")

        // Clean up Mats
        sharpMat.release()
        blurredMat.release()
        sharpRgb.release()
        blurredRgb.release()
        deblurredMat.release()
        deblurredRgb.release()

        // Assert quantitative restoration improvement
        Assert.assertTrue("Deblurred PSNR ($deblurredPsnr) must exceed blurred PSNR ($blurredPsnr)", deblurredPsnr > blurredPsnr)
        Assert.assertTrue("PSNR gain must be at least +3.0 dB (got $psnrGain dB)", psnrGain >= 3.0)
        Assert.assertTrue("Deblurred SSIM ($deblurredSsim) must exceed blurred SSIM ($blurredSsim)", deblurredSsim > blurredSsim)
        Assert.assertTrue("SSIM gain must be at least +0.10 (got $ssimGain)", ssimGain >= 0.10)

        // Save artifacts and json manifest
        saveBitmapToPng(sharpRefBmp, File(outputDir, "05_paired_ground_truth.png"))
        saveBitmapToPng(blurredBmp, File(outputDir, "05_paired_blurred_input.png"))
        saveBitmapToPng(deblurredBmp, File(outputDir, "05_paired_nafnet_deblurred.png"))

        val metricsJson = JSONObject().apply {
            put("case_id", "test04_nafnet_paired_reference_psnr_ssim")
            put("feature_id", "ai_deblur")
            put("model_name", "nafnet_gopro_width32")
            put("sharp_ground_truth_psnr", "inf")
            put("blurred_psnr_db", blurredPsnr)
            put("deblurred_psnr_db", deblurredPsnr)
            put("psnr_gain_db", psnrGain)
            put("blurred_ssim", blurredSsim)
            put("deblurred_ssim", deblurredSsim)
            put("ssim_gain", ssimGain)
            put("status", "SUCCESS")
        }
        val manifestFile = File(outputDir, "05_paired_psnr_ssim_manifest.json")
        FileOutputStream(manifestFile).use { fos ->
            fos.write(metricsJson.toString(2).toByteArray(Charsets.UTF_8))
        }

        sharpRefBmp.recycle()
        blurredBmp.recycle()
        deblurredBmp.recycle()
        Log.i(tag, "=== [Test 04] Passed successfully with PSNR gain +${psnrGain}dB and SSIM gain +${ssimGain} ===")
    }

    private fun computeSsim(i1: Mat, i2: Mat): Double {
        val c1 = 6.5025
        val c2 = 58.5225

        val i1f = Mat()
        val i2f = Mat()
        i1.convertTo(i1f, CvType.CV_32F)
        i2.convertTo(i2f, CvType.CV_32F)

        val i22 = i2f.mul(i2f)
        val i12 = i1f.mul(i1f)
        val i1i2 = i1f.mul(i2f)

        val mu1 = Mat()
        val mu2 = Mat()
        val gaussianSize = Size(11.0, 11.0)
        Imgproc.GaussianBlur(i1f, mu1, gaussianSize, 1.5)
        Imgproc.GaussianBlur(i2f, mu2, gaussianSize, 1.5)

        val mu12 = mu1.mul(mu1)
        val mu22 = mu2.mul(mu2)
        val mu1mu2 = mu1.mul(mu2)

        val sigma12 = Mat()
        val sigma22 = Mat()
        val sigma12cross = Mat()

        Imgproc.GaussianBlur(i12, sigma12, gaussianSize, 1.5)
        Core.subtract(sigma12, mu12, sigma12)

        Imgproc.GaussianBlur(i22, sigma22, gaussianSize, 1.5)
        Core.subtract(sigma22, mu22, sigma22)

        Imgproc.GaussianBlur(i1i2, sigma12cross, gaussianSize, 1.5)
        Core.subtract(sigma12cross, mu1mu2, sigma12cross)

        val t1 = Mat()
        Core.multiply(mu1mu2, Scalar.all(2.0), t1)
        Core.add(t1, Scalar.all(c1), t1)

        val t2 = Mat()
        Core.multiply(sigma12cross, Scalar.all(2.0), t2)
        Core.add(t2, Scalar.all(c2), t2)

        val t3 = t1.mul(t2)

        val b1 = Mat()
        Core.add(mu12, mu22, b1)
        Core.add(b1, Scalar.all(c1), b1)

        val b2 = Mat()
        Core.add(sigma12, sigma22, b2)
        Core.add(b2, Scalar.all(c2), b2)

        val b3 = b1.mul(b2)

        val ssimMap = Mat()
        Core.divide(t3, b3, ssimMap)

        val ssimScalar = Core.mean(ssimMap)
        val meanSsim = (ssimScalar.`val`[0] + ssimScalar.`val`[1] + ssimScalar.`val`[2]) / 3.0

        i1f.release(); i2f.release(); i22.release(); i12.release(); i1i2.release()
        mu1.release(); mu2.release(); mu12.release(); mu22.release(); mu1mu2.release()
        sigma12.release(); sigma22.release(); sigma12cross.release()
        t1.release(); t2.release(); t3.release(); b1.release(); b2.release(); b3.release()
        ssimMap.release()

        return meanSsim
    }

    private fun findInputFile(name: String): File {
        val candidates = listOf(
            File("/data/local/tmp/$name"),
            File("/sdcard/$name"),
            File("/sdcard/Download/$name"),
            File(context.filesDir, name),
            File(context.cacheDir, name)
        )
        for (cand in candidates) {
            if (cand.exists() && cand.length() > 0) return cand
        }
        val appData = File("/data/user/0/com.clarityboost.app/files", name)
        if (appData.exists() && appData.length() > 0) return appData

        throw java.io.FileNotFoundException("Test file $name not found on device")
    }

    private fun saveBitmapToPng(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
    }
}
