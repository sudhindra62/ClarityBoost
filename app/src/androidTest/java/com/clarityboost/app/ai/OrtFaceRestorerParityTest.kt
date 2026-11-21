package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlin.math.atan2

@RunWith(AndroidJUnit4::class)
class OrtFaceRestorerParityTest {

    private val tag = "OrtParityTest"
    private lateinit var context: Context
    private lateinit var modelAssetManager: ModelAssetManager
    private lateinit var ortFaceRestorer: OrtFaceRestorer
    private lateinit var testImageFile: File
    private val expectedImageSha256 = "7D7A28D3BEAB2C5EEC94089B0CAFBB854913C598978E480F385BE2F6156AE132"

    private val outputDir: File by lazy {
        File(context.filesDir, "phase4_gate1").apply { mkdirs() }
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
        ortFaceRestorer = OrtFaceRestorer(modelAssetManager)

        val candidates = listOf(
            File("/data/local/tmp/closeup_portrait.jpeg"),
            File("/sdcard/Pictures/closeup_portrait.jpeg")
        )
        testImageFile = candidates.firstOrNull { it.exists() && it.length() > 0 }
            ?: throw IllegalStateException("closeup_portrait.jpeg not found on device")

        val actualSha256 = calculateSha256(testImageFile)
        Log.i(tag, "Loaded test image: ${testImageFile.absolutePath} SHA256=$actualSha256")
        Assert.assertEquals(
            "Test image SHA256 must match authoritative reference",
            expectedImageSha256.lowercase(),
            actualSha256.lowercase()
        )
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

    private fun saveMatToPng(mat: Mat, fileName: String): File {
        val file = File(outputDir, fileName)
        val rgba = Mat()
        if (mat.channels() == 3) {
            Imgproc.cvtColor(mat, rgba, Imgproc.COLOR_BGR2RGBA)
        } else if (mat.channels() == 1) {
            Imgproc.cvtColor(mat, rgba, Imgproc.COLOR_GRAY2RGBA)
        } else {
            mat.copyTo(rgba)
        }
        val bmp = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rgba, bmp)
        rgba.release()
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
        Log.i(tag, "Saved artifact: ${file.absolutePath} size=${file.length()}")
        return file
    }

    @Test
    fun testProductionOrtFaceRestorerDirectExecution() {
        Log.i(tag, "=== STEP 1: Testing production OrtFaceRestorer on native 720x1344 ===")
        val nativeBmp = BitmapFactory.decodeFile(testImageFile.absolutePath)
        Assert.assertNotNull("Native bitmap must decode", nativeBmp)
        Assert.assertEquals(720, nativeBmp.width)
        Assert.assertEquals(1344, nativeBmp.height)

        ortFaceRestorer.initialize()
        val startMs = System.currentTimeMillis()
        val resultNative = runBlocking {
            ortFaceRestorer.restoreFaces(nativeBmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        Log.i(tag, "Step 1 restoreFaces on native completed in ${elapsedMs}ms, result=${resultNative != null}")

        Assert.assertNotNull("Production result must not be null", resultNative)
        val modified = (resultNative !== nativeBmp)
        Log.i(tag, "Step 1 production result returned modified bitmap: $modified")
        Assert.assertTrue("Production OrtFaceRestorer must detect face and return modified bitmap", modified)

        // Save stage B restored output
        val stageBFile = File(outputDir, "stage_b_production_restored.png")
        FileOutputStream(stageBFile).use { fos ->
            resultNative!!.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        Log.i(tag, "Saved Stage B production restored bitmap to: ${stageBFile.absolutePath} size=${stageBFile.length()}")

        ortFaceRestorer.release()
    }

    @Test
    fun testComprehensiveFaceAlignmentAndGfpganInference() {
        Log.i(tag, "=== STEP 2: Comprehensive Landmark Audit & Real GFPGAN ONNX Inference ===")
        val nativeBmp = BitmapFactory.decodeFile(testImageFile.absolutePath)
        Assert.assertNotNull(nativeBmp)

        val metadata = JSONObject()
        metadata.put("test_input", testImageFile.name)
        metadata.put("sha256", calculateSha256(testImageFile))
        metadata.put("dimensions", "${nativeBmp.width}x${nativeBmp.height}")

        // 1. Detect faces with sensitivity minFaceSize=0.05f to capture portrait face
        val detectorOpts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.05f)
            .build()
        val detector = FaceDetection.getClient(detectorOpts)
        val inputImage = InputImage.fromBitmap(nativeBmp, 0)

        val faces = runBlocking { detector.process(inputImage).await() }
        detector.close()

        Log.i(tag, "Detected faces count=${faces.size}")
        Assert.assertTrue("Must detect at least 1 face with sensitivity 0.05f", faces.isNotEmpty())
        val face = faces[0]

        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position!!
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position!!
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position!!
        val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position!!
        val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position!!

        val lmsJson = JSONObject().apply {
            put("leftEye", JSONObject().put("x", leftEye.x).put("y", leftEye.y))
            put("rightEye", JSONObject().put("x", rightEye.x).put("y", rightEye.y))
            put("nose", JSONObject().put("x", nose.x).put("y", nose.y))
            put("mouthLeft", JSONObject().put("x", mouthLeft.x).put("y", mouthLeft.y))
            put("mouthRight", JSONObject().put("x", mouthRight.x).put("y", mouthRight.y))
        }
        metadata.put("measured_landmarks", lmsJson)
        Log.i(tag, "Measured landmarks: $lmsJson")

        // 2. Canonical GFPGAN 512x512 Destination Template
        val dstPoints = MatOfPoint2f(
            Point(192.98, 239.94),
            Point(318.90, 239.94),
            Point(256.00, 314.01),
            Point(201.54, 391.46),
            Point(313.43, 391.46)
        )

        // 3. Current Buggy Landmark Mapping in production OrtFaceRestorer.kt (lines 111-117)
        val srcPointsBuggy = MatOfPoint2f(
            Point(rightEye.x.toDouble(), rightEye.y.toDouble()),
            Point(leftEye.x.toDouble(), leftEye.y.toDouble()),
            Point(nose.x.toDouble(), nose.y.toDouble()),
            Point(mouthRight.x.toDouble(), mouthRight.y.toDouble()),
            Point(mouthLeft.x.toDouble(), mouthLeft.y.toDouble())
        )
        val affineBuggy = org.opencv.calib3d.Calib3d.estimateAffinePartial2D(srcPointsBuggy, dstPoints)
        val aB = affineBuggy.get(0, 0)[0]
        val bB = affineBuggy.get(1, 0)[0]
        val scaleB = Math.sqrt(aB * aB + bB * bB)
        val angleBuggyDeg = Math.toDegrees(atan2(bB, aB))
        val detBuggy = aB * aB + bB * bB

        val buggyJson = JSONObject().apply {
            put("scale", scaleB)
            put("rotation_deg", angleBuggyDeg)
            put("determinant", detBuggy)
            put("matrix", "[[${affineBuggy.get(0,0)[0]}, ${affineBuggy.get(0,1)[0]}, ${affineBuggy.get(0,2)[0]}], [${affineBuggy.get(1,0)[0]}, ${affineBuggy.get(1,1)[0]}, ${affineBuggy.get(1,2)[0]}]]")
        }
        metadata.put("buggy_mapping", buggyJson)
        Log.i(tag, "Buggy mapping: rotation=$angleBuggyDeg deg, scale=$scaleB")

        // 4. Corrected Canonical Landmark Mapping (Proposed Phase 4 Fix)
        val srcPointsCorrect = MatOfPoint2f(
            Point(leftEye.x.toDouble(), leftEye.y.toDouble()),
            Point(rightEye.x.toDouble(), rightEye.y.toDouble()),
            Point(nose.x.toDouble(), nose.y.toDouble()),
            Point(mouthLeft.x.toDouble(), mouthLeft.y.toDouble()),
            Point(mouthRight.x.toDouble(), mouthRight.y.toDouble())
        )
        val affineCorrect = org.opencv.calib3d.Calib3d.estimateAffinePartial2D(srcPointsCorrect, dstPoints)
        val aC = affineCorrect.get(0, 0)[0]
        val bC = affineCorrect.get(1, 0)[0]
        val scaleC = Math.sqrt(aC * aC + bC * bC)
        val angleCorrectDeg = Math.toDegrees(atan2(bC, aC))
        val detCorrect = aC * aC + bC * bC

        val correctJson = JSONObject().apply {
            put("scale", scaleC)
            put("rotation_deg", angleCorrectDeg)
            put("determinant", detCorrect)
            put("matrix", "[[${affineCorrect.get(0,0)[0]}, ${affineCorrect.get(0,1)[0]}, ${affineCorrect.get(0,2)[0]}], [${affineCorrect.get(1,0)[0]}, ${affineCorrect.get(1,1)[0]}, ${affineCorrect.get(1,2)[0]}]]")
        }
        metadata.put("correct_mapping", correctJson)
        Log.i(tag, "Correct mapping: rotation=$angleCorrectDeg deg, scale=$scaleC")

        // 5. Convert native image to OpenCV BGR Mat
        val originalMat = Mat()
        Utils.bitmapToMat(nativeBmp, originalMat)
        if (originalMat.channels() == 4) Imgproc.cvtColor(originalMat, originalMat, Imgproc.COLOR_RGBA2BGR)

        // 6. Warp aligned crops
        val alignedFaceBuggy = Mat()
        Imgproc.warpAffine(originalMat, alignedFaceBuggy, affineBuggy, Size(512.0, 512.0))
        saveMatToPng(alignedFaceBuggy, "01_buggy_aligned_face_crop.png")

        val alignedFaceCorrect = Mat()
        Imgproc.warpAffine(originalMat, alignedFaceCorrect, affineCorrect, Size(512.0, 512.0))
        saveMatToPng(alignedFaceCorrect, "02_proposed_aligned_face_crop.png")

        // 7. Execute real GFPGAN ONNX model inference using real prepared model
        val preparedModel = modelAssetManager.prepareGfpgan()
        val env = OrtEnvironment.getEnvironment()
        val sessionOpts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
        }
        val session = env.createSession(preparedModel.modelFile.absolutePath, sessionOpts)
        val inputName = session.inputNames.first()

        // Preprocess alignedFaceCorrect to NCHW [-1, 1] RGB float tensor
        val alignedFaceRgb = Mat()
        Imgproc.cvtColor(alignedFaceCorrect, alignedFaceRgb, Imgproc.COLOR_BGR2RGB)
        val rawBytes = ByteArray(512 * 512 * 3)
        alignedFaceRgb.get(0, 0, rawBytes)
        alignedFaceRgb.release()

        val channelSize = 512 * 512
        val floatBuffer = FloatBuffer.allocate(3 * channelSize)
        for (i in 0 until channelSize) {
            val r = (rawBytes[i * 3].toInt() and 0xFF) / 255.0f
            val g = (rawBytes[i * 3 + 1].toInt() and 0xFF) / 255.0f
            val b = (rawBytes[i * 3 + 2].toInt() and 0xFF) / 255.0f
            floatBuffer.put(0 * channelSize + i, (r - 0.5f) / 0.5f)
            floatBuffer.put(1 * channelSize + i, (g - 0.5f) / 0.5f)
            floatBuffer.put(2 * channelSize + i, (b - 0.5f) / 0.5f)
        }
        floatBuffer.rewind()

        val inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, 512, 512))
        val inferenceStartMs = System.currentTimeMillis()
        val result = session.run(mapOf(inputName to inputTensor))
        val inferenceDurationMs = System.currentTimeMillis() - inferenceStartMs
        metadata.put("gfpgan_inference_ms", inferenceDurationMs)
        Log.i(tag, "Real GFPGAN ONNX inference completed in ${inferenceDurationMs}ms")

        val outputTensor = result.get(0) as OnnxTensor
        val outFloatBuffer = outputTensor.floatBuffer

        // Denormalize [-1, 1] to [0, 255] RGB Mat
        val outBytes = ByteArray(512 * 512 * 3)
        for (i in 0 until channelSize) {
            val r = ((outFloatBuffer.get(0 * channelSize + i) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
            val g = ((outFloatBuffer.get(1 * channelSize + i) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
            val b = ((outFloatBuffer.get(2 * channelSize + i) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
            outBytes[i * 3] = r
            outBytes[i * 3 + 1] = g
            outBytes[i * 3 + 2] = b
        }
        val restoredFaceRgb = Mat(512, 512, CvType.CV_8UC3)
        restoredFaceRgb.put(0, 0, outBytes)
        val restoredFaceRawBgr = Mat()
        Imgproc.cvtColor(restoredFaceRgb, restoredFaceRawBgr, Imgproc.COLOR_RGB2BGR)
        saveMatToPng(restoredFaceRawBgr, "03_gfpgan_restored_raw_crop.png")

        // 8. Apply 0.5 weight blending with original aligned crop matching Python reference
        val restoredFaceBlendedBgr = Mat()
        Core.addWeighted(restoredFaceRawBgr, 0.5, alignedFaceCorrect, 0.5, 0.0, restoredFaceBlendedBgr)
        saveMatToPng(restoredFaceBlendedBgr, "04_gfpgan_restored_blended_crop.png")

        // 9. Inverse-affine warping and feather compositing into original 720x1344 image
        val inverseMatrix = Mat()
        Imgproc.invertAffineTransform(affineCorrect, inverseMatrix)
        val inverseWarped = Mat()
        Imgproc.warpAffine(restoredFaceBlendedBgr, inverseWarped, inverseMatrix, originalMat.size())

        val mask = Mat(512, 512, CvType.CV_8UC1, Scalar(255.0))
        Imgproc.rectangle(mask, Point(0.0, 0.0), Point(511.0, 511.0), Scalar(0.0), 30)
        Imgproc.GaussianBlur(mask, mask, Size(51.0, 51.0), 0.0)
        val maskWarped = Mat()
        Imgproc.warpAffine(mask, maskWarped, inverseMatrix, originalMat.size())

        val maskFloat = Mat()
        maskWarped.convertTo(maskFloat, CvType.CV_32FC1, 1.0 / 255.0)
        val mask3c = Mat()
        Core.merge(listOf(maskFloat, maskFloat, maskFloat), mask3c)
        val invMask3c = Mat()
        val ones = Mat(mask3c.size(), mask3c.type(), Scalar(1.0, 1.0, 1.0))
        Core.subtract(ones, mask3c, invMask3c)

        val currentFloat = Mat()
        val inverseFloat = Mat()
        originalMat.convertTo(currentFloat, CvType.CV_32FC3)
        inverseWarped.convertTo(inverseFloat, CvType.CV_32FC3)

        val part1 = Mat()
        val part2 = Mat()
        Core.multiply(currentFloat, invMask3c, part1)
        Core.multiply(inverseFloat, mask3c, part2)
        val blendedFloat = Mat()
        Core.add(part1, part2, blendedFloat)

        val fullCompositedBgr = Mat()
        blendedFloat.convertTo(fullCompositedBgr, CvType.CV_8UC3)
        saveMatToPng(fullCompositedBgr, "05_full_composited_restored_image.png")

        // Write summary metadata JSON
        val metaFile = File(outputDir, "gate1_audit_results.json")
        FileOutputStream(metaFile).use { fos ->
            fos.write(metadata.toString(2).toByteArray(Charsets.UTF_8))
        }
        Log.i(tag, "Written gate1 metadata to ${metaFile.absolutePath}")

        // Cleanup
        inputTensor.close()
        result.close()
        session.close()
        env.close()
        originalMat.release()
        alignedFaceBuggy.release()
        alignedFaceCorrect.release()
        restoredFaceRgb.release()
        restoredFaceRawBgr.release()
        restoredFaceBlendedBgr.release()
        inverseMatrix.release()
        inverseWarped.release()
        mask.release()
        maskWarped.release()
        maskFloat.release()
        mask3c.release()
        invMask3c.release()
        ones.release()
        currentFloat.release()
        inverseFloat.release()
        part1.release()
        part2.release()
        blendedFloat.release()
        fullCompositedBgr.release()
        nativeBmp.recycle()
    }
}
