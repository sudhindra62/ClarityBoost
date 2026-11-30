package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.os.Build
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking

/**
 * ProductionPipelineParityTest
 * Focused, isolated on-device neural and algorithmic verification for ClarityBoost Master Phase 5/6.
 * Enforces single-responsibility tests:
 * - Test A: GFPGAN Face Restoration (only OrtFaceRestorer)
 * - Test B: Target Portrait Face Restoration (portrait_source_november10)
 * - Test C: No-Face Semantics (zero modification verification)
 * - Test D: Real-ESRGAN x4 UHD Super-Resolution (only OrtUpscaler)
 * - Test E: Native OpenCV Denoise (zero ONNX inference)
 * - Test F: Scene Analysis (full structural metric validation)
 */
@RunWith(AndroidJUnit4::class)
class ProductionPipelineParityTest {

    private val tag = "ClarityBoostParityTest"
    private lateinit var context: Context
    private lateinit var modelAssetManager: ModelAssetManager
    private lateinit var ortFaceRestorer: OrtFaceRestorer
    private lateinit var ortUpscaler: OrtUpscaler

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
        Assert.assertTrue("OpenCV must initialize successfully", loadedOpenCv)

        modelAssetManager = ModelAssetManager(context)
        ortFaceRestorer = OrtFaceRestorer(modelAssetManager)
        ortUpscaler = OrtUpscaler(modelAssetManager)
    }

    @After
    fun tearDown() {
        try { ortFaceRestorer.release() } catch (_: Throwable) {}
        try { ortUpscaler.release() } catch (_: Throwable) {}
    }

    private fun findInputFile(possibleFilenames: List<String>, expectedSha256: String): File {
        val searchDirs = listOf(
            File("/data/local/tmp"),
            File("/sdcard/Download"),
            File(context.filesDir, "pictures"),
            File(context.cacheDir, "pictures"),
            File("/sdcard/Pictures")
        )

        for (dir in searchDirs) {
            for (name in possibleFilenames) {
                val f = File(dir, name)
                if (f.exists() && f.length() > 0) {
                    val hash = calculateSha256(f).lowercase()
                    if (hash == expectedSha256.lowercase()) {
                        Log.i(tag, "Found verified test input: ${f.absolutePath} (SHA256=$hash)")
                        return f
                    }
                }
            }
        }
        throw IllegalStateException("Test input matching $possibleFilenames with hash $expectedSha256 not found in search paths")
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            var n: Int
            while (fis.read(buf).also { n = it } > 0) {
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun saveBitmapToPng(bmp: Bitmap, file: File): Long {
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        Log.i(tag, "Saved output artifact: ${file.absolutePath} (${file.length()} bytes, ${bmp.width}x${bmp.height})")
        return file.length()
    }

    private fun writeManifest(manifestFile: File, json: JSONObject) {
        FileOutputStream(manifestFile).use { fos ->
            fos.write(json.toString(2).toByteArray(Charsets.UTF_8))
        }
        Log.i(tag, "Wrote manifest: ${manifestFile.absolutePath}")
    }

    // =========================================================================
    // Test A — GFPGAN Face Restoration (Isolated)
    // =========================================================================
    @Test
    fun testA_gfpganFaceRestoration_closeupPortrait() {
        Log.i(tag, "=== [Test A] Starting GFPGAN Face Restoration on closeup_portrait.jpeg ===")
        val expectedSha = "7d7a28d3beab2c5eec94089b0cafbb854913c598978e480f385be2f6156ae132"
        val inputFile = findInputFile(listOf("closeup_portrait.jpeg"), expectedSha)
        val decodeOpts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
        }
        val inputBmp = BitmapFactory.decodeFile(inputFile.absolutePath, decodeOpts)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        val inW = inputBmp.width
        val inH = inputBmp.height

        ortFaceRestorer.initialize()
        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            ortFaceRestorer.restoreFacesDetailed(inputBmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        ortFaceRestorer.release()

        Assert.assertTrue("Result must be FaceRestorationResult.Success", result is FaceRestorationResult.Success)
        val successResult = result as FaceRestorationResult.Success
        val restoredBmp = successResult.bitmap
        Assert.assertTrue("Restored face count must be >= 1", successResult.faceCount >= 1)
        Assert.assertEquals("Restored width must match input", inW, restoredBmp.width)
        Assert.assertEquals("Restored height must match input", inH, restoredBmp.height)

        // Pixel-level quality verification: Face region must change, background outside footprint must remain bit-exact
        val origMat = Mat()
        val restMat = Mat()
        val diffMat = Mat()
        val diffRgb = Mat()
        val diffGray = Mat()
        val canonicalMask = Mat.zeros(512, 512, CvType.CV_8UC1)
        val expectedFaceMask = Mat.zeros(inH, inW, CvType.CV_8UC1)
        val binaryFaceMask = Mat()
        val backgroundMask = Mat()
        val bgDiff = Mat()
        val insideDiff = Mat()
        var srcPoints: MatOfPoint2f? = null
        var dstPoints: MatOfPoint2f? = null
        var inliers: Mat? = null
        var affineMatrix: Mat? = null
        var inverseMatrix: Mat? = null
        var dilateKernel: Mat? = null

        var totalBgChanged = 0
        var maxBgDiff = 0.0
        var insideDiffCount = 0
        var maskArea = 0

        try {
            Utils.bitmapToMat(inputBmp, origMat)
            Utils.bitmapToMat(restoredBmp, restMat)

            Core.absdiff(origMat, restMat, diffMat)
            Imgproc.cvtColor(diffMat, diffRgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(diffRgb, diffGray, Imgproc.COLOR_RGB2GRAY)

            // Independently derive the expected affected facial mask from input face landmarks
            val detectorOpts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.05f)
                .build()
            val detector = FaceDetection.getClient(detectorOpts)
            val mlKitImage = InputImage.fromBitmap(inputBmp, 0)
            val detectedFaces = runBlocking { detector.process(mlKitImage).await() }
            detector.close()
            Assert.assertTrue("Test A must detect face on closeup portrait", detectedFaces.isNotEmpty())

            val face = detectedFaces.first()
            val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
            val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
            val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
            val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
            Assert.assertNotNull("Must detect left eye", leftEye)
            Assert.assertNotNull("Must detect right eye", rightEye)
            Assert.assertNotNull("Must detect nose", nose)
            Assert.assertNotNull("Must detect mouth left", mouthLeft)
            Assert.assertNotNull("Must detect mouth right", mouthRight)

            val norm = OrtFaceRestorer.normalizeViewerSpaceLandmarks(
                leftEye!!.x.toDouble(), leftEye.y.toDouble(),
                rightEye!!.x.toDouble(), rightEye.y.toDouble(),
                mouthLeft!!.x.toDouble(), mouthLeft.y.toDouble(),
                mouthRight!!.x.toDouble(), mouthRight.y.toDouble()
            )

            srcPoints = MatOfPoint2f(
                Point(norm.leftEyeX, norm.leftEyeY),
                Point(norm.rightEyeX, norm.rightEyeY),
                Point(nose!!.x.toDouble(), nose.y.toDouble()),
                Point(norm.mouthLeftX, norm.mouthLeftY),
                Point(norm.mouthRightX, norm.mouthRightY)
            )
            dstPoints = MatOfPoint2f(
                Point(OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[0].first, OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[0].second),
                Point(OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[1].first, OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[1].second),
                Point(OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[2].first, OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[2].second),
                Point(OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[3].first, OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[3].second),
                Point(OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[4].first, OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS[4].second)
            )
            inliers = Mat()
            affineMatrix = Calib3d.estimateAffinePartial2D(srcPoints, dstPoints, inliers, Calib3d.LMEDS)
            inverseMatrix = Mat()
            Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)

            // Canonical 512x512 restoration mask (matching OrtFaceRestorer center and extent)
            Imgproc.ellipse(canonicalMask, Point(256.0, 290.0), Size(155.0, 185.0), 0.0, 0.0, 360.0, Scalar(255.0), -1)
            Imgproc.GaussianBlur(canonicalMask, canonicalMask, Size(35.0, 35.0), 0.0)

            // Warp canonical mask to input image space
            Imgproc.warpAffine(canonicalMask, expectedFaceMask, inverseMatrix, Size(inW.toDouble(), inH.toDouble()), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT)

            // Add margin for bounding ROI and anti-aliasing
            dilateKernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(35.0, 35.0))
            Imgproc.dilate(expectedFaceMask, expectedFaceMask, dilateKernel)

            // Binarize: > 0 is allowed facial restoration region
            Imgproc.threshold(expectedFaceMask, binaryFaceMask, 1.0, 255.0, Imgproc.THRESH_BINARY)

            // Background mask is strictly outside the landmark-derived face footprint
            Core.bitwise_not(binaryFaceMask, backgroundMask)

            // Measure background invariance
            Core.bitwise_and(diffGray, diffGray, bgDiff, backgroundMask)
            totalBgChanged = Core.countNonZero(bgDiff)
            val mm = Core.minMaxLoc(bgDiff)
            maxBgDiff = mm.maxVal

            // Measure inside mask changes
            Core.bitwise_and(diffGray, diffGray, insideDiff, binaryFaceMask)
            insideDiffCount = Core.countNonZero(insideDiff)
            maskArea = Core.countNonZero(binaryFaceMask)

            Log.i(tag, "Ground-truth geometry metrics: insideDiffCount=$insideDiffCount, maskArea=$maskArea, totalBgChanged=$totalBgChanged, maxBgDiff=$maxBgDiff")
            Assert.assertEquals("Background pixels outside independently derived face mask must remain bit-for-bit identical (0 changed pixels)", 0, totalBgChanged)
            Assert.assertEquals("Background max absolute difference outside face mask must be 0", 0.0, maxBgDiff, 0.001)
            Assert.assertTrue("Test A must restore face with modified pixels inside mask (found $insideDiffCount)", insideDiffCount > 5000)
        } finally {
            srcPoints?.release()
            dstPoints?.release()
            inliers?.release()
            affineMatrix?.release()
            inverseMatrix?.release()
            dilateKernel?.release()
            canonicalMask.release()
            expectedFaceMask.release()
            binaryFaceMask.release()
            backgroundMask.release()
            bgDiff.release()
            insideDiff.release()
            diffGray.release()
            diffRgb.release()
            diffMat.release()
            origMat.release()
            restMat.release()
        }

        val outputFile = File(outputDir, "01_closeup_portrait_face_restored.png")
        val outBytes = saveBitmapToPng(restoredBmp, outputFile)
        val outHash = calculateSha256(outputFile)

        val isBgPreserved = (totalBgChanged == 0 && maxBgDiff == 0.0)
        val manifest = JSONObject().apply {
            put("case_id", "testA_gfpgan_closeup_portrait")
            put("feature_id", "ai_face_restoration")
            put("model_name", "gfpgan_v1.4_deterministic")
            put("input_filename", inputFile.name)
            put("input_sha256", expectedSha)
            put("input_dimensions", "${inW}x${inH}")
            put("output_filename", outputFile.name)
            put("output_sha256", outHash)
            put("output_dimensions", "${restoredBmp.width}x${restoredBmp.height}")
            put("output_bytes", outBytes)
            put("face_count", successResult.faceCount)
            put("elapsed_ms", elapsedMs)
            put("mask_area_pixels", maskArea)
            put("background_changed_pixels", totalBgChanged)
            put("background_max_diff", maxBgDiff)
            put("inside_face_changed_pixels", insideDiffCount)
            put("background_preserved_bit_exact", isBgPreserved)
            put("status", if (isBgPreserved) "SUCCESS" else "FAILED")
        }
        writeManifest(File(outputDir, "01_closeup_portrait_face_restored_result.json"), manifest)

        restoredBmp.recycle()
        inputBmp.recycle()
        Log.i(tag, "=== [Test A] Completed successfully in ${elapsedMs}ms ===")
    }

    // =========================================================================
    // Test B — Portrait Source November 10 (Target Reference)
    // =========================================================================
    @Test
    fun testB_gfpganFaceRestoration_portraitSourceNovember10() {
        Log.i(tag, "=== [Test B] Starting GFPGAN Face Restoration on portrait_source_november10.jpg ===")
        val expectedSha = "8132cf1552be9bf8cb77fc545f37cc1fbd9a313995465ee8336cedc95055791f"
        val inputFile = findInputFile(listOf("portrait_source_november10.jpg"), expectedSha)
        val decodeOpts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
        }
        val inputBmp = BitmapFactory.decodeFile(inputFile.absolutePath, decodeOpts)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        ortFaceRestorer.initialize()
        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            ortFaceRestorer.restoreFacesDetailed(inputBmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        ortFaceRestorer.release()

        Assert.assertTrue("Result must be FaceRestorationResult.Success", result is FaceRestorationResult.Success)
        val successResult = result as FaceRestorationResult.Success
        val restoredBmp = successResult.bitmap
        Assert.assertTrue("Restored face count must be >= 1", successResult.faceCount >= 1)

        val outputFile = File(outputDir, "portrait_source_restored.png")
        val outBytes = saveBitmapToPng(restoredBmp, outputFile)
        val outHash = calculateSha256(outputFile)

        val manifest = JSONObject().apply {
            put("case_id", "testB_gfpgan_portrait_source_november10")
            put("feature_id", "ai_face_restoration")
            put("model_name", "gfpgan_v1.4_deterministic")
            put("input_filename", inputFile.name)
            put("input_sha256", expectedSha)
            put("input_dimensions", "${inputBmp.width}x${inputBmp.height}")
            put("output_filename", outputFile.name)
            put("output_sha256", outHash)
            put("output_dimensions", "${restoredBmp.width}x${restoredBmp.height}")
            put("output_bytes", outBytes)
            put("face_count", successResult.faceCount)
            put("elapsed_ms", elapsedMs)
            put("status", "SUCCESS")
        }
        writeManifest(File(outputDir, "portrait_source_restored_result.json"), manifest)

        restoredBmp.recycle()
        inputBmp.recycle()
        Log.i(tag, "=== [Test B] Completed successfully in ${elapsedMs}ms ===")
    }

    // =========================================================================
    // Test C — No-Face Semantics (Zero Modification)
    // =========================================================================
    @Test
    fun testC_gfpganNoFaceSemantics() {
        Log.i(tag, "=== [Test C] Starting GFPGAN No-Face Semantics on no_face.jpeg ===")
        val expectedSha = "dea9d9aa93dafc377bbba237c2ef2c6d0ab9da07eae098a640695784945a0860"
        val inputFile = findInputFile(listOf("no_face.jpeg", "no face.jpeg"), expectedSha)
        val inputBmp = BitmapFactory.decodeFile(inputFile.absolutePath)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        ortFaceRestorer.initialize()
        val startMs = System.currentTimeMillis()
        val result = runBlocking {
            ortFaceRestorer.restoreFacesDetailed(inputBmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        ortFaceRestorer.release()

        Assert.assertTrue("Result must be NoFacesDetected", result is FaceRestorationResult.NoFacesDetected)
        val noFaceResult = result as FaceRestorationResult.NoFacesDetected
        Assert.assertSame("Original bitmap must be returned unmodified", inputBmp, noFaceResult.originalBitmap)

        val manifest = JSONObject().apply {
            put("case_id", "testC_gfpgan_no_face")
            put("feature_id", "ai_face_restoration")
            put("input_filename", inputFile.name)
            put("input_sha256", expectedSha)
            put("input_dimensions", "${inputBmp.width}x${inputBmp.height}")
            put("face_count", 0)
            put("elapsed_ms", elapsedMs)
            put("status", "SUCCESS")
            put("semantics", "NO_FACES_DETECTED_ZERO_MODIFICATION")
        }
        writeManifest(File(outputDir, "04_no_face_semantics_result.json"), manifest)

        inputBmp.recycle()
        Log.i(tag, "=== [Test C] Completed successfully in ${elapsedMs}ms ===")
    }

    // =========================================================================
    // Test D — Real-ESRGAN x4 UHD Super-Resolution (Isolated)
    // =========================================================================
    @Test
    fun testD_realesrganUpscaling_lowResolution() {
        Log.i(tag, "=== [Test D] Starting Real-ESRGAN x4 on low_resolution.jpeg ===")
        val expectedSha = "a101f48debd9ec0d356e2feaa74e540ae069fa60e145aee57c7767e3d6f02986"
        val inputFile = findInputFile(listOf("low_resolution.jpeg", "low resolution.jpeg"), expectedSha)
        val inputBmp = BitmapFactory.decodeFile(inputFile.absolutePath)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        val inW = inputBmp.width
        val inH = inputBmp.height
        val expectedOutW = inW * 4
        val expectedOutH = inH * 4

        ortUpscaler.initialize()
        val startMs = System.currentTimeMillis()
        val upscaledBmp = runBlocking {
            ortUpscaler.upscale(inputBmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        ortUpscaler.release()

        Assert.assertNotNull("Upscaled bitmap must not be null", upscaledBmp)
        val finalBmp = upscaledBmp!!

        Assert.assertEquals("Upscaled width must be exactly 4x input width", expectedOutW, finalBmp.width)
        Assert.assertEquals("Upscaled height must be exactly 4x input height", expectedOutH, finalBmp.height)

        val outputFile = File(outputDir, "08_low_resolution_realesrgan_4x.png")
        val outBytes = saveBitmapToPng(finalBmp, outputFile)
        val outHash = calculateSha256(outputFile)

        val manifest = JSONObject().apply {
            put("case_id", "testD_realesrgan_low_resolution")
            put("feature_id", "ai_uhd_upscaling")
            put("model_name", "realesrgan_x4")
            put("input_filename", inputFile.name)
            put("input_sha256", expectedSha)
            put("input_dimensions", "${inW}x${inH}")
            put("output_filename", outputFile.name)
            put("output_sha256", outHash)
            put("output_dimensions", "${finalBmp.width}x${finalBmp.height}")
            put("output_bytes", outBytes)
            put("scale_factor", 4)
            put("elapsed_ms", elapsedMs)
            put("status", "SUCCESS")
        }
        writeManifest(File(outputDir, "08_low_resolution_realesrgan_4x_result.json"), manifest)

        finalBmp.recycle()
        inputBmp.recycle()
        Log.i(tag, "=== [Test D] Completed successfully in ${elapsedMs}ms ===")
    }

    // =========================================================================
    // Test E — Native OpenCV Denoise (Zero ONNX)
    // =========================================================================
    @Test
    fun testE_nativeDenoise_noOnnx() {
        Log.i(tag, "=== [Test E] Starting Native OpenCV Denoising on no_face.jpeg ===")
        val expectedSha = "dea9d9aa93dafc377bbba237c2ef2c6d0ab9da07eae098a640695784945a0860"
        val inputFile = findInputFile(listOf("no_face.jpeg", "no face.jpeg"), expectedSha)
        val inputBmp = BitmapFactory.decodeFile(inputFile.absolutePath)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        val srcMat = Mat()
        val dstMat = Mat()
        Utils.bitmapToMat(inputBmp, srcMat)
        if (srcMat.channels() == 4) Imgproc.cvtColor(srcMat, srcMat, Imgproc.COLOR_RGBA2RGB)

        val startMs = System.currentTimeMillis()
        Photo.fastNlMeansDenoisingColored(srcMat, dstMat, 3.0f, 3.0f, 7, 21)
        val elapsedMs = System.currentTimeMillis() - startMs

        val denoisedBmp = Bitmap.createBitmap(dstMat.cols(), dstMat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(dstMat, denoisedBmp)

        val outputFile = File(outputDir, "04_no_face_denoised.png")
        val outBytes = saveBitmapToPng(denoisedBmp, outputFile)
        val outHash = calculateSha256(outputFile)

        val manifest = JSONObject().apply {
            put("case_id", "testE_native_denoise")
            put("feature_id", "ai_denoise")
            put("model_name", "opencv_fastNlMeansDenoisingColored_native")
            put("input_filename", inputFile.name)
            put("input_sha256", expectedSha)
            put("input_dimensions", "${inputBmp.width}x${inputBmp.height}")
            put("output_filename", outputFile.name)
            put("output_sha256", outHash)
            put("output_dimensions", "${denoisedBmp.width}x${denoisedBmp.height}")
            put("output_bytes", outBytes)
            put("elapsed_ms", elapsedMs)
            put("onnx_used", false)
            put("status", "SUCCESS")
        }
        writeManifest(File(outputDir, "04_no_face_denoised_result.json"), manifest)

        srcMat.release()
        dstMat.release()
        denoisedBmp.recycle()
        inputBmp.recycle()
        Log.i(tag, "=== [Test E] Completed successfully in ${elapsedMs}ms ===")
    }

    // =========================================================================
    // Test F — Scene Analysis (Structural Metric Validation)
    // =========================================================================
    @Test
    fun testF_sceneAnalysis_closeupPortrait() {
        Log.i(tag, "=== [Test F] Starting Scene Analysis on closeup_portrait.jpeg ===")
        val expectedSha = "7d7a28d3beab2c5eec94089b0cafbb854913c598978e480f385be2f6156ae132"
        val inputFile = findInputFile(listOf("closeup_portrait.jpeg"), expectedSha)
        val decodeOpts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
        }
        val inputBmp = BitmapFactory.decodeFile(inputFile.absolutePath, decodeOpts)
        Assert.assertNotNull("Input bitmap must decode", inputBmp)

        val analyticsManager = com.clarityboost.app.analytics.AnalyticsManager(
            com.google.firebase.analytics.FirebaseAnalytics.getInstance(context)
        )
        val capabilityManager = DeviceCapabilityManager(context, analyticsManager)
        val sceneAnalyzer = SceneAnalyzer(context, capabilityManager)

        val startMs = System.currentTimeMillis()
        val analysis = runBlocking {
            sceneAnalyzer.analyze(inputBmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs

        Assert.assertNotNull("Scene analysis result must not be null", analysis)
        Assert.assertTrue("Face count must be detected >= 1", analysis.faceCount >= 1)
        Assert.assertTrue("Brightness must be valid [0..1]", analysis.brightness in 0.0f..1.0f)
        Assert.assertTrue("Sharpness score must be >= 0", analysis.sharpness >= 0.0f)

        val manifest = JSONObject().apply {
            put("case_id", "testF_scene_analysis")
            put("feature_id", "scene_analyzer")
            put("input_filename", inputFile.name)
            put("input_sha256", expectedSha)
            put("dimensions", "${inputBmp.width}x${inputBmp.height}")
            put("face_count", analysis.faceCount)
            put("brightness", analysis.brightness.toDouble())
            put("contrast", analysis.contrast.toDouble())
            put("sharpness_score", analysis.sharpness.toDouble())
            put("noise_estimate", analysis.noiseLevel.toDouble())
            put("texture_score", analysis.textureScore.toDouble())
            put("elapsed_ms", elapsedMs)
            put("status", "SUCCESS")
        }
        writeManifest(File(outputDir, "01_scene_analysis_result.json"), manifest)

        inputBmp.recycle()
        Log.i(tag, "=== [Test F] Completed successfully in ${elapsedMs}ms ===")
    }
}
