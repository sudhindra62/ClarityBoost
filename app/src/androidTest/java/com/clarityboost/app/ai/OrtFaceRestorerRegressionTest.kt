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
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await

@RunWith(AndroidJUnit4::class)
class OrtFaceRestorerRegressionTest {

    private val tag = "OrtRegressionTest"
    private lateinit var context: Context
    private lateinit var modelAssetManager: ModelAssetManager
    private lateinit var ortFaceRestorer: OrtFaceRestorer

    private val expectedHashes = mapOf(
        "no_face.jpeg" to "dea9d9aa93dafc377bbba237c2ef2c6d0ab9da07eae098a640695784945a0860",
        "landscape.jpeg" to "5c918033efcce0e9cf4897b27d36df4141dc6adb7b0f81683431c91051cd822d",
        "group_photo.jpeg" to "d1a142e2d199a6ab353b155d43106602b84ef81106d7957efa37ca492b5ad294",
        "full_half_body.jpeg" to "585ff67fc4f1ee681006ca986439ba1e5b2ca1a491cb559f788aec73a8b20cc8",
        "object.jpeg" to "6da82250824c1816c1b46668b7bbcaf35ecede26df6f9bbf1fc69282e40f9481",
        "low_resolution.jpeg" to "a101f48debd9ec0d356e2feaa74e540ae069fa60e145aee57c7767e3d6f02986"
    )

    private val outputDir: File by lazy {
        File(context.filesDir, "phase4_gate3").apply { mkdirs() }
    }

    private val regressionReport = JSONObject()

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
        ortFaceRestorer.initialize()
    }

    @After
    fun tearDown() {
        ortFaceRestorer.release()
    }

    private fun findTestFile(filename: String): File {
        val candidates = listOf(
            File("/data/local/tmp/$filename"),
            File("/sdcard/Pictures/$filename")
        )
        val file = candidates.firstOrNull { it.exists() && it.length() > 0 }
            ?: throw IllegalStateException("File $filename not found on device in /data/local/tmp or /sdcard/Pictures")

        val actualSha256 = calculateSha256(file)
        val expectedSha256 = expectedHashes[filename]?.lowercase()
        Assert.assertEquals(
            "SHA256 for $filename must match reference",
            expectedSha256,
            actualSha256.lowercase()
        )
        return file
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

    private fun saveBitmapToPng(bmp: Bitmap, fileName: String): File {
        val file = File(outputDir, fileName)
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        Log.i(tag, "Saved artifact: ${file.absolutePath} (${file.length()} bytes)")
        return file
    }

    @Test
    fun testNoFaceAndLandscapeImagesAreCleanlyBypassed() {
        Log.i(tag, "=== REGRESSION STAGE 3: Testing No-Face and Landscape Clean Bypass ===")
        val cases = listOf("no_face.jpeg", "landscape.jpeg")
        val stageResults = JSONArray()

        for (filename in cases) {
            val file = findTestFile(filename)
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            Assert.assertNotNull("Bitmap $filename must decode", bmp)

            // 1. Direct ML Kit detection check
            val detectorOpts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.05f)
                .build()
            val detector = FaceDetection.getClient(detectorOpts)
            val image = InputImage.fromBitmap(bmp, 0)
            val detectedFaces = runBlocking { detector.process(image).await() }
            detector.close()

            Log.i(tag, "ML Kit detected ${detectedFaces.size} faces on $filename (${bmp.width}x${bmp.height})")
            Assert.assertEquals("Expected 0 faces on $filename", 0, detectedFaces.size)

            // 2. Production OrtFaceRestorer execution
            val startMs = System.currentTimeMillis()
            val resultBmp = runBlocking {
                ortFaceRestorer.restoreFaces(bmp)
            }
            val elapsedMs = System.currentTimeMillis() - startMs

            Assert.assertNotNull("Result bitmap must not be null for $filename", resultBmp)
            val nonNullResult = resultBmp!!
            // Identity equality: OrtFaceRestorer returns the exact same bitmap instance when faces.isEmpty()
            Assert.assertSame("Expected exact same bitmap instance bypassed for $filename", bmp, nonNullResult)
            Assert.assertEquals(bmp.width, nonNullResult.width)
            Assert.assertEquals(bmp.height, nonNullResult.height)

            val caseJson = JSONObject().apply {
                put("file", filename)
                put("sha256", expectedHashes[filename])
                put("dimensions", "${bmp.width}x${bmp.height}")
                put("detected_faces", detectedFaces.size)
                put("bypassed", true)
                put("identical_instance", bmp === resultBmp)
                put("elapsed_ms", elapsedMs)
            }
            stageResults.put(caseJson)
            Log.i(tag, "PASS: $filename cleanly bypassed in ${elapsedMs}ms without modification")
            bmp.recycle()
        }

        regressionReport.put("stage3_no_face_and_landscape", stageResults)
        persistReport()
    }

    @Test
    fun testMultiFaceGroupPhotoSequentialRestoration() {
        Log.i(tag, "=== REGRESSION STAGE 4: Testing Multi-Face Group Photo Sequential Restoration ===")
        val filename = "group_photo.jpeg"
        val file = findTestFile(filename)
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
        Assert.assertNotNull("Bitmap $filename must decode", bmp)

        // 1. ML Kit detection count
        val detectorOpts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.05f)
            .build()
        val detector = FaceDetection.getClient(detectorOpts)
        val image = InputImage.fromBitmap(bmp, 0)
        val detectedFaces = runBlocking { detector.process(image).await() }
        detector.close()

        val faceCount = detectedFaces.size
        Log.i(tag, "ML Kit detected $faceCount faces on $filename (${bmp.width}x${bmp.height})")
        Assert.assertTrue("Multi-face group photo must detect multiple faces (> 1), got $faceCount", faceCount > 1)

        val facesArray = JSONArray()
        for ((idx, f) in detectedFaces.withIndex()) {
            val box = f.boundingBox
            val hasAllLandmarks = f.getLandmark(FaceLandmark.LEFT_EYE) != null &&
                    f.getLandmark(FaceLandmark.RIGHT_EYE) != null &&
                    f.getLandmark(FaceLandmark.NOSE_BASE) != null &&
                    f.getLandmark(FaceLandmark.MOUTH_LEFT) != null &&
                    f.getLandmark(FaceLandmark.MOUTH_RIGHT) != null
            facesArray.put(JSONObject().apply {
                put("index", idx)
                put("box", "[${box.left}, ${box.top}, ${box.right}, ${box.bottom}]")
                put("has_all_5_landmarks", hasAllLandmarks)
            })
        }

        // 2. Production OrtFaceRestorer sequential execution
        val startMs = System.currentTimeMillis()
        val resultBmp = runBlocking {
            ortFaceRestorer.restoreFaces(bmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs

        Assert.assertNotNull("Result bitmap must not be null for $filename", resultBmp)
        val nonNullResult = resultBmp!!
        Assert.assertNotSame("Result bitmap must be a new restored bitmap instance", bmp, nonNullResult)
        Assert.assertEquals(bmp.width, nonNullResult.width)
        Assert.assertEquals(bmp.height, nonNullResult.height)

        val savedFile = saveBitmapToPng(nonNullResult, "group_photo_restored.png")

        val caseJson = JSONObject().apply {
            put("file", filename)
            put("sha256", expectedHashes[filename])
            put("dimensions", "${bmp.width}x${bmp.height}")
            put("detected_faces", faceCount)
            put("face_details", facesArray)
            put("sequential_restoration_success", true)
            put("elapsed_ms", elapsedMs)
            put("saved_artifact", savedFile.absolutePath)
        }
        regressionReport.put("stage4_multi_face_group_photo", caseJson)
        persistReport()
        Log.i(tag, "PASS: $filename multi-face restoration completed in ${elapsedMs}ms for $faceCount faces")

        bmp.recycle()
        resultBmp.recycle()
    }

    @Test
    fun testFullHalfBodySmallFaceDetectionAndRestoration() {
        Log.i(tag, "=== REGRESSION STAGE 5: Testing Full/Half Body Small Face Detection & Restoration ===")
        val filename = "full_half_body.jpeg"
        val file = findTestFile(filename)
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
        Assert.assertNotNull("Bitmap $filename must decode", bmp)

        // 1. ML Kit detection count with minFaceSize = 0.05f
        val detectorOpts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.05f)
            .build()
        val detector = FaceDetection.getClient(detectorOpts)
        val image = InputImage.fromBitmap(bmp, 0)
        val detectedFaces = runBlocking { detector.process(image).await() }
        detector.close()

        val faceCount = detectedFaces.size
        Log.i(tag, "ML Kit detected $faceCount faces on $filename (${bmp.width}x${bmp.height})")
        Assert.assertTrue("Full/half body person image must detect at least 1 face, got $faceCount", faceCount >= 1)

        val primaryFace = detectedFaces[0]
        val box = primaryFace.boundingBox
        val boxFraction = (box.width().toFloat() * box.height().toFloat()) / (bmp.width.toFloat() * bmp.height.toFloat())
        Log.i(tag, "Face bounding box: $box, area fraction of image: $boxFraction")

        // 2. Production OrtFaceRestorer execution
        val startMs = System.currentTimeMillis()
        val resultBmp = runBlocking {
            ortFaceRestorer.restoreFaces(bmp)
        }
        val elapsedMs = System.currentTimeMillis() - startMs

        Assert.assertNotNull("Result bitmap must not be null for $filename", resultBmp)
        val nonNullResult = resultBmp!!
        Assert.assertNotSame("Result bitmap must be a new restored bitmap instance", bmp, nonNullResult)
        Assert.assertEquals(bmp.width, nonNullResult.width)
        Assert.assertEquals(bmp.height, nonNullResult.height)

        val savedFile = saveBitmapToPng(nonNullResult, "full_half_body_restored.png")

        val caseJson = JSONObject().apply {
            put("file", filename)
            put("sha256", expectedHashes[filename])
            put("dimensions", "${bmp.width}x${bmp.height}")
            put("detected_faces", faceCount)
            put("face_box", "[${box.left}, ${box.top}, ${box.right}, ${box.bottom}]")
            put("face_area_fraction", boxFraction)
            put("small_face_restoration_success", true)
            put("elapsed_ms", elapsedMs)
            put("saved_artifact", savedFile.absolutePath)
        }
        regressionReport.put("stage5_full_half_body", caseJson)
        persistReport()
        Log.i(tag, "PASS: $filename small face restoration completed in ${elapsedMs}ms")

        bmp.recycle()
        resultBmp.recycle()
    }

    @Test
    fun testObjectAndLowResolutionImages() {
        Log.i(tag, "=== REGRESSION STAGE 6: Testing Object and Low Resolution Processing ===")
        val cases = listOf("object.jpeg", "low_resolution.jpeg")
        val stageResults = JSONArray()

        for (filename in cases) {
            val file = findTestFile(filename)
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            Assert.assertNotNull("Bitmap $filename must decode", bmp)

            // 1. Direct ML Kit detection check
            val detectorOpts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.05f)
                .build()
            val detector = FaceDetection.getClient(detectorOpts)
            val image = InputImage.fromBitmap(bmp, 0)
            val detectedFaces = runBlocking { detector.process(image).await() }
            detector.close()

            val faceCount = detectedFaces.size
            Log.i(tag, "ML Kit detected $faceCount faces on $filename (${bmp.width}x${bmp.height})")

            // 2. Production OrtFaceRestorer execution
            val startMs = System.currentTimeMillis()
            val resultBmp = runBlocking {
                ortFaceRestorer.restoreFaces(bmp)
            }
            val elapsedMs = System.currentTimeMillis() - startMs

            Assert.assertNotNull("Result bitmap must not be null for $filename", resultBmp)
            val nonNullResult = resultBmp!!
            Assert.assertEquals(bmp.width, nonNullResult.width)
            Assert.assertEquals(bmp.height, nonNullResult.height)

            val outputArtifactName = "${filename.substringBefore(".")}_restored.png"
            val savedFile = saveBitmapToPng(nonNullResult, outputArtifactName)

            val caseJson = JSONObject().apply {
                put("file", filename)
                put("sha256", expectedHashes[filename])
                put("dimensions", "${bmp.width}x${bmp.height}")
                put("detected_faces", faceCount)
                put("elapsed_ms", elapsedMs)
                put("saved_artifact", savedFile.absolutePath)
            }
            stageResults.put(caseJson)
            Log.i(tag, "PASS: $filename completed in ${elapsedMs}ms with $faceCount faces")

            bmp.recycle()
            if (resultBmp !== bmp) {
                resultBmp.recycle()
            }
        }

        regressionReport.put("stage6_object_and_low_resolution", stageResults)
        persistReport()
    }

    private fun persistReport() {
        val reportFile = File(outputDir, "gate3_regression_results.json")
        FileOutputStream(reportFile).use { fos ->
            fos.write(regressionReport.toString(2).toByteArray(Charsets.UTF_8))
        }
        Log.i(tag, "Persisted regression report to ${reportFile.absolutePath}")
    }
}
