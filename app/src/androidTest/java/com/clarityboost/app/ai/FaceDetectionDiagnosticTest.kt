package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class FaceDetectionDiagnosticTest {

    private val logTag = "ClarityBoostDiag"
    private lateinit var originalBitmap: Bitmap

    @Before
    fun setUp() {
        val candidates = listOf(
            File("/data/local/tmp/closeup_portrait.jpeg"),
            File("/sdcard/Pictures/closeup_portrait.jpeg")
        )
        val file = candidates.firstOrNull { it.exists() && it.length() > 0 }
            ?: throw IllegalStateException("closeup_portrait.jpeg not found in /data/local/tmp or /sdcard/Pictures")

        Log.i(logTag, "Loading test input from: ${file.absolutePath} size=${file.length()}")
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        originalBitmap = BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: throw IllegalStateException("Failed to decode bitmap from ${file.absolutePath}")
        Log.i(logTag, "Decoded original bitmap: ${originalBitmap.width}x${originalBitmap.height} config=${originalBitmap.config}")
    }

    private data class TestCaseResult(
        val caseId: String,
        val description: String,
        val inputWidth: Int,
        val inputHeight: Int,
        val rotationDegrees: Float,
        val performanceMode: String,
        val minFaceSize: Float?,
        val elapsedMs: Long,
        val faceCount: Int,
        val faces: List<Map<String, Any?>>,
        val exception: String? = null
    )

    private fun runCase(
        caseId: String,
        description: String,
        bitmap: Bitmap,
        perfMode: Int,
        minFaceSize: Float? = null,
        rotationAppliedToBitmap: Float = 0f
    ): TestCaseResult {
        val modeStr = if (perfMode == FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE) "ACCURATE" else "FAST"
        Log.i(logTag, "=== RUNNING CASE $caseId: $description ($modeStr, ${bitmap.width}x${bitmap.height}) ===")

        val builder = FaceDetectorOptions.Builder()
            .setPerformanceMode(perfMode)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)

        if (minFaceSize != null) {
            builder.setMinFaceSize(minFaceSize)
        }
        val options = builder.build()
        val detector = FaceDetection.getClient(options)
        val image = InputImage.fromBitmap(bitmap, 0)

        val startTime = System.currentTimeMillis()
        var faceCount = 0
        val detectedFacesList = mutableListOf<Map<String, Any?>>()
        var errorMsg: String? = null

        try {
            val faces: List<Face> = runBlocking {
                detector.process(image).await()
            }
            val elapsed = System.currentTimeMillis() - startTime
            faceCount = faces.size
            Log.i(logTag, "Case $caseId completed in ${elapsed}ms: faceCount=$faceCount")

            for ((idx, face) in faces.withIndex()) {
                val box = face.boundingBox
                val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
                val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
                val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position

                Log.i(logTag, "Case $caseId Face #$idx: box=[${box.left}, ${box.top}, ${box.right}, ${box.bottom}] (${box.width()}x${box.height()})")
                Log.i(logTag, "Case $caseId Face #$idx landmarks: leftEye=$leftEye rightEye=$rightEye nose=$nose mouthLeft=$mouthLeft mouthRight=$mouthRight")
                Log.i(logTag, "Case $caseId Face #$idx roll=${face.headEulerAngleZ}° yaw=${face.headEulerAngleY}°")

                detectedFacesList.add(
                    mapOf(
                        "index" to idx,
                        "box" to mapOf("left" to box.left, "top" to box.top, "right" to box.right, "bottom" to box.bottom, "width" to box.width(), "height" to box.height()),
                        "leftEye" to leftEye?.let { mapOf("x" to it.x, "y" to it.y) },
                        "rightEye" to rightEye?.let { mapOf("x" to it.x, "y" to it.y) },
                        "nose" to nose?.let { mapOf("x" to it.x, "y" to it.y) },
                        "mouthLeft" to mouthLeft?.let { mapOf("x" to it.x, "y" to it.y) },
                        "mouthRight" to mouthRight?.let { mapOf("x" to it.x, "y" to it.y) },
                        "eulerZ_roll" to face.headEulerAngleZ,
                        "eulerY_yaw" to face.headEulerAngleY
                    )
                )
            }

            return TestCaseResult(
                caseId = caseId,
                description = description,
                inputWidth = bitmap.width,
                inputHeight = bitmap.height,
                rotationDegrees = rotationAppliedToBitmap,
                performanceMode = modeStr,
                minFaceSize = minFaceSize,
                elapsedMs = elapsed,
                faceCount = faceCount,
                faces = detectedFacesList
            )
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startTime
            errorMsg = e.message ?: e.toString()
            Log.e(logTag, "Case $caseId failed: $errorMsg", e)
            return TestCaseResult(
                caseId = caseId,
                description = description,
                inputWidth = bitmap.width,
                inputHeight = bitmap.height,
                rotationDegrees = rotationAppliedToBitmap,
                performanceMode = modeStr,
                minFaceSize = minFaceSize,
                elapsedMs = elapsed,
                faceCount = 0,
                faces = emptyList(),
                exception = errorMsg
            )
        } finally {
            detector.close()
        }
    }

    @Test
    fun executeAllControlledDiagnostics() {
        val results = mutableListOf<TestCaseResult>()

        // Case A: Original 720x1344 bitmap, ACCURATE detector
        results.add(
            runCase(
                caseId = "A",
                description = "Original 720x1344 bitmap, ACCURATE mode",
                bitmap = originalBitmap,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE
            )
        )

        // Case B: Aspect-ratio-preserving resize to longest edge = 640 (343x640), ACCURATE detector
        // Scale factor: 640.0 / 1344.0 = ~0.47619 -> 720 * 0.47619 = ~343
        val targetH_640 = 640
        val targetW_640 = (originalBitmap.width * (640f / originalBitmap.height)).toInt() // 342 or 343
        val scaled640 = Bitmap.createScaledBitmap(originalBitmap, targetW_640, targetH_640, true)
        results.add(
            runCase(
                caseId = "B",
                description = "Aspect-preserving resize to 640p (${scaled640.width}x${scaled640.height}), ACCURATE mode",
                bitmap = scaled640,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE
            )
        )

        // Case C: Aspect-ratio-preserving resize to longest edge = 512 (274x512), ACCURATE detector
        val targetH_512 = 512
        val targetW_512 = (originalBitmap.width * (512f / originalBitmap.height)).toInt() // ~274
        val scaled512 = Bitmap.createScaledBitmap(originalBitmap, targetW_512, targetH_512, true)
        results.add(
            runCase(
                caseId = "C",
                description = "Aspect-preserving resize to 512p (${scaled512.width}x${scaled512.height}), ACCURATE mode",
                bitmap = scaled512,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE
            )
        )

        // Case D1: Compare FAST mode on 640p resized bitmap
        results.add(
            runCase(
                caseId = "D1",
                description = "640p resized bitmap (${scaled640.width}x${scaled640.height}), FAST mode",
                bitmap = scaled640,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_FAST
            )
        )

        // Case D2: Compare FAST mode on original 720x1344 bitmap
        results.add(
            runCase(
                caseId = "D2",
                description = "Original 720x1344 bitmap, FAST mode",
                bitmap = originalBitmap,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_FAST
            )
        )

        // Case E: Rotated +9.5 degrees (compensating facial roll of -9.5 deg to upright)
        // Documented method: Matrix postRotate(+9.5f)
        val matrix = Matrix().apply { postRotate(9.5f) }
        val rotatedBitmap = Bitmap.createBitmap(
            originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true
        )
        results.add(
            runCase(
                caseId = "E",
                description = "Rotated +9.5 deg (${rotatedBitmap.width}x${rotatedBitmap.height}), ACCURATE mode",
                bitmap = rotatedBitmap,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE,
                rotationAppliedToBitmap = 9.5f
            )
        )

        // Case F1: Sensitivity tuning - setMinFaceSize(0.05f) on original 720x1344
        results.add(
            runCase(
                caseId = "F1",
                description = "Original 720x1344, ACCURATE mode, minFaceSize=0.05f",
                bitmap = originalBitmap,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE,
                minFaceSize = 0.05f
            )
        )

        // Case F2: Sensitivity tuning - setMinFaceSize(0.01f) on original 720x1344
        results.add(
            runCase(
                caseId = "F2",
                description = "Original 720x1344, ACCURATE mode, minFaceSize=0.01f",
                bitmap = originalBitmap,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE,
                minFaceSize = 0.01f
            )
        )

        // Case F3: Combination - 640p resize with minFaceSize=0.05f
        results.add(
            runCase(
                caseId = "F3",
                description = "640p resize (${scaled640.width}x${scaled640.height}), ACCURATE mode, minFaceSize=0.05f",
                bitmap = scaled640,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE,
                minFaceSize = 0.05f
            )
        )

        // Case F4: Combination - Rotated +9.5 deg at 640p
        val scaledRotated = Bitmap.createScaledBitmap(rotatedBitmap, (rotatedBitmap.width * (640f / rotatedBitmap.height)).toInt(), 640, true)
        results.add(
            runCase(
                caseId = "F4",
                description = "Rotated +9.5 deg at 640p (${scaledRotated.width}x${scaledRotated.height}), ACCURATE mode",
                bitmap = scaledRotated,
                perfMode = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE,
                rotationAppliedToBitmap = 9.5f
            )
        )

        // Clean up temporary bitmaps
        if (scaled640 != originalBitmap) scaled640.recycle()
        if (scaled512 != originalBitmap) scaled512.recycle()
        if (rotatedBitmap != originalBitmap) rotatedBitmap.recycle()
        if (scaledRotated != originalBitmap) scaledRotated.recycle()

        // Build and save summary JSON report
        val jsonArray = JSONArray()
        for (r in results) {
            val obj = JSONObject().apply {
                put("caseId", r.caseId)
                put("description", r.description)
                put("inputWidth", r.inputWidth)
                put("inputHeight", r.inputHeight)
                put("rotationDegrees", r.rotationDegrees)
                put("performanceMode", r.performanceMode)
                put("minFaceSize", r.minFaceSize ?: JSONObject.NULL)
                put("elapsedMs", r.elapsedMs)
                put("faceCount", r.faceCount)
                put("faces", JSONArray(r.faces.map { JSONObject(it) }))
                put("exception", r.exception ?: JSONObject.NULL)
            }
            jsonArray.put(obj)
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outFile = File(context.cacheDir, "phase3e_diagnostic_results.json")
        FileOutputStream(outFile).use { fos ->
            fos.write(jsonArray.toString(2).toByteArray(Charsets.UTF_8))
        }
        Log.i(logTag, "Diagnostic results written to: ${outFile.absolutePath} (${outFile.length()} bytes)")
        Log.i(logTag, "DIAGNOSTIC SUMMARY:\n${jsonArray.toString(2)}")
    }
}
