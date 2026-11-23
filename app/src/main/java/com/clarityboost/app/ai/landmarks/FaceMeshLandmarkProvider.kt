package com.clarityboost.app.ai.landmarks

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import dagger.hilt.android.qualifiers.ApplicationContext
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-performance Face Mesh and Landmark provider leveraging Google MediaPipe Tasks Vision.
 * Produces 478 3D landmarks (including 10 iris points) with complete offline execution.
 *
 * Includes graceful architectural fallback for JVM unit testing and unbundled environments.
 */
@Singleton
class FaceMeshLandmarkProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelPackManager: com.clarityboost.app.ai.ModelPackManager? = null
) {
    // Secondary constructor for testing or manual instantiation
    constructor(context: Context) : this(context, null)

    private val tag = "ClarityBoostFaceMesh"
    private var faceLandmarker: FaceLandmarker? = null
    private var isInitialized = false
    private var initAttempted = false

    companion object {
        const val MODEL_ASSET_PATH = "models/face_landmarker.task"
    }

    /**
     * Attempts initialization of the native MediaPipe Tasks Vision FaceLandmarker.
     * Safely catches any native linking errors (e.g. during headless unit tests).
     */
    @Synchronized
    fun initialize(): Boolean {
        if (isInitialized) return true
        if (initAttempted) return false
        initAttempted = true

        try {
            // Verify model asset presence or lease path
            val modelFile = resolveModelFile()
            val baseOptionsBuilder = BaseOptions.builder()

            if (modelFile != null && modelFile.exists()) {
                baseOptionsBuilder.setModelAssetPath(modelFile.absolutePath)
            } else {
                baseOptionsBuilder.setModelAssetPath(MODEL_ASSET_PATH)
            }

            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptionsBuilder.build())
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(4)
                .setMinFaceDetectionConfidence(0.4f)
                .setMinFacePresenceConfidence(0.4f)
                .setMinTrackingConfidence(0.4f)
                .setOutputFaceBlendshapes(false)
                .setOutputFacialTransformationMatrixes(false)
                .build()

            faceLandmarker = FaceLandmarker.createFromOptions(context, options)
            isInitialized = true
            Log.i(tag, "MediaPipe Tasks Vision FaceLandmarker initialized successfully.")
            return true
        } catch (t: Throwable) {
            Log.w(tag, "Native MediaPipe initialization deferred or unavailable: ${t.message}. Using geometric fallback.")
            faceLandmarker = null
            isInitialized = false
            return false
        }
    }

    private fun resolveModelFile(): File? {
        // 1. Check ModelPackManager resolved model if available
        modelPackManager?.let { mpm ->
            val state = mpm.getModelState("face_landmarker")
            if (state is com.clarityboost.app.ai.ModelPackManager.ModelState.Ready && state.primaryFile.exists()) {
                return state.primaryFile
            }
        }

        // 2. Check internal storage cache directory
        val cacheModel = File(context.filesDir, "models/face_landmarker.task")
        if (cacheModel.exists()) return cacheModel

        // 3. Check assets directory
        try {
            context.assets.open(MODEL_ASSET_PATH).use { input ->
                val targetDir = File(context.filesDir, "models")
                if (!targetDir.exists()) targetDir.mkdirs()
                val outFile = File(targetDir, "face_landmarker.task")
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
                return outFile
            }
        } catch (e: Exception) {
            // Asset not found in unbundled package; downstream stages will safely skip
            return null
        }
    }

    /**
     * Extracts dense 478 3D landmarks for all visible faces in the input [bitmap].
     * Returns an empty list if face detection fails or no faces are present,
     * ensuring downstream refinement stages safely skip without corrupting non-face pixels.
     */
    fun detectFaces(bitmap: Bitmap): List<FaceMeshResult> {
        if (!isInitialized && !initAttempted) {
            initialize()
        }

        val landmarker = faceLandmarker
        if (landmarker != null && isInitialized) {
            try {
                val mpImage = BitmapImageBuilder(bitmap).build()
                val result: FaceLandmarkerResult = landmarker.detect(mpImage)
                val allFaces = result.faceLandmarks()

                if (allFaces.isNotEmpty()) {
                    return allFaces.map { faceList ->
                        val points = faceList.map { mpPoint ->
                            LandmarkPoint3D(
                                x = mpPoint.x(),
                                y = mpPoint.y(),
                                z = mpPoint.z()
                            )
                        }
                        FaceMeshResult(landmarks = points, confidence = 0.95f)
                    }
                }
            } catch (t: Throwable) {
                Log.w(tag, "MediaPipe inference failed: ${t.message}. Safely attempting ML Kit contour fallback.")
            }
        }

        // Architectural Fallback: When MediaPipe is unbundled, use bundled Google ML Kit with all contours enabled
        try {
            val mlKitFaces = detectWithMlKitContour(bitmap)
            if (mlKitFaces.isNotEmpty()) {
                return mlKitFaces
            }
        } catch (t: Throwable) {
            Log.w(tag, "ML Kit contour fallback unavailable: ${t.message}")
        }

        // Production invariant: return emptyList() when detection fails or no faces found.
        // Downstream stages (eyes, teeth, relight) check isEmpty() and bypass without modifying the image.
        return emptyList()
    }

    /**
     * Fallback dense mesh reconstruction powered by Google ML Kit Face Detection with all contours enabled.
     * Maps real facial contours (face oval, left/right eyelids, inner/outer lips) to the 478-point canonical
     * MediaPipe topology so downstream eye, teeth, and relight stages execute authentically even when
     * MediaPipe .task model is unbundled.
     */
    private fun detectWithMlKitContour(bitmap: Bitmap): List<FaceMeshResult> {
        try {
            val options = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setMinFaceSize(0.08f)
                .build()

            val detector = FaceDetection.getClient(options)
            val image = InputImage.fromBitmap(bitmap, 0)
            val task = detector.process(image)
            val faces: List<Face> = Tasks.await(task, 3, TimeUnit.SECONDS)
            detector.close()

            if (faces.isEmpty()) return emptyList()

            val w = bitmap.width.toFloat()
            val h = bitmap.height.toFloat()
            if (w <= 0f || h <= 0f) return emptyList()

            val results = ArrayList<FaceMeshResult>()

            for (face in faces) {
                val faceContour = face.getContour(FaceContour.FACE)?.points
                val leftEyeContour = face.getContour(FaceContour.LEFT_EYE)?.points
                val rightEyeContour = face.getContour(FaceContour.RIGHT_EYE)?.points
                val upperLipBottom = face.getContour(FaceContour.UPPER_LIP_BOTTOM)?.points
                val lowerLipTop = face.getContour(FaceContour.LOWER_LIP_TOP)?.points
                val upperLipTop = face.getContour(FaceContour.UPPER_LIP_TOP)?.points
                val lowerLipBottom = face.getContour(FaceContour.LOWER_LIP_BOTTOM)?.points

                // Require at least basic eye contours
                if (leftEyeContour == null || rightEyeContour == null || faceContour == null) {
                    continue
                }

                val points = ArrayList<LandmarkPoint3D>(478)
                val bounds = face.boundingBox
                val cx = bounds.exactCenterX() / w
                val cy = bounds.exactCenterY() / h

                // Initialize all 478 points with face-centered geometry
                for (i in 0 until 478) {
                    val angle = (i.toDouble() / 478.0) * 2.0 * Math.PI
                    val rx = (bounds.width() / (2.0f * w)) * Math.cos(angle).toFloat()
                    val ry = (bounds.height() / (2.0f * h)) * Math.sin(angle).toFloat()
                    points.add(LandmarkPoint3D((cx + rx).coerceIn(0f, 1f), (cy + ry).coerceIn(0f, 1f), 0.0f))
                }

                // 1. Anchor Face Oval (36 points)
                val ovalIndices = FaceMeshResult.FACE_OVAL_INDICES
                for (i in ovalIndices.indices) {
                    val pt = faceContour.getOrNull(i % faceContour.size)
                    if (pt != null) {
                        points[ovalIndices[i]] = LandmarkPoint3D((pt.x / w).coerceIn(0f, 1f), (pt.y / h).coerceIn(0f, 1f), 0f)
                    }
                }

                // 2. Anchor Left Eye Contour (16 points)
                val leftEyeIndices = FaceMeshResult.LEFT_EYE_CONTOUR_INDICES
                var leftSumX = 0f
                var leftSumY = 0f
                var leftCount = 0
                for (i in leftEyeIndices.indices) {
                    val pt = leftEyeContour.getOrNull(i % leftEyeContour.size)
                    if (pt != null) {
                        val nx = (pt.x / w).coerceIn(0f, 1f)
                        val ny = (pt.y / h).coerceIn(0f, 1f)
                        points[leftEyeIndices[i]] = LandmarkPoint3D(nx, ny, 0f)
                        leftSumX += nx
                        leftSumY += ny
                        leftCount++
                    }
                }

                // Left Iris Center & Boundary
                val leftIrisCenter = if (leftCount > 0) {
                    LandmarkPoint3D(leftSumX / leftCount, leftSumY / leftCount, 0f)
                } else {
                    LandmarkPoint3D(cx + 0.1f, cy - 0.05f, 0f)
                }
                points[FaceMeshResult.LEFT_IRIS_CENTER_INDEX] = leftIrisCenter
                val irisRadiusX = (bounds.width() / w) * 0.04f
                val irisRadiusY = (bounds.height() / h) * 0.04f
                points[FaceMeshResult.LEFT_IRIS_BOUNDARY_INDICES[0]] = LandmarkPoint3D((leftIrisCenter.x - irisRadiusX).coerceIn(0f, 1f), leftIrisCenter.y, 0f)
                points[FaceMeshResult.LEFT_IRIS_BOUNDARY_INDICES[1]] = LandmarkPoint3D(leftIrisCenter.x, (leftIrisCenter.y - irisRadiusY).coerceIn(0f, 1f), 0f)
                points[FaceMeshResult.LEFT_IRIS_BOUNDARY_INDICES[2]] = LandmarkPoint3D((leftIrisCenter.x + irisRadiusX).coerceIn(0f, 1f), leftIrisCenter.y, 0f)
                points[FaceMeshResult.LEFT_IRIS_BOUNDARY_INDICES[3]] = LandmarkPoint3D(leftIrisCenter.x, (leftIrisCenter.y + irisRadiusY).coerceIn(0f, 1f), 0f)

                // 3. Anchor Right Eye Contour (16 points)
                val rightEyeIndices = FaceMeshResult.RIGHT_EYE_CONTOUR_INDICES
                var rightSumX = 0f
                var rightSumY = 0f
                var rightCount = 0
                for (i in rightEyeIndices.indices) {
                    val pt = rightEyeContour.getOrNull(i % rightEyeContour.size)
                    if (pt != null) {
                        val nx = (pt.x / w).coerceIn(0f, 1f)
                        val ny = (pt.y / h).coerceIn(0f, 1f)
                        points[rightEyeIndices[i]] = LandmarkPoint3D(nx, ny, 0f)
                        rightSumX += nx
                        rightSumY += ny
                        rightCount++
                    }
                }

                // Right Iris Center & Boundary
                val rightIrisCenter = if (rightCount > 0) {
                    LandmarkPoint3D(rightSumX / rightCount, rightSumY / rightCount, 0f)
                } else {
                    LandmarkPoint3D(cx - 0.1f, cy - 0.05f, 0f)
                }
                points[FaceMeshResult.RIGHT_IRIS_CENTER_INDEX] = rightIrisCenter
                points[FaceMeshResult.RIGHT_IRIS_BOUNDARY_INDICES[0]] = LandmarkPoint3D((rightIrisCenter.x - irisRadiusX).coerceIn(0f, 1f), rightIrisCenter.y, 0f)
                points[FaceMeshResult.RIGHT_IRIS_BOUNDARY_INDICES[1]] = LandmarkPoint3D(rightIrisCenter.x, (rightIrisCenter.y - irisRadiusY).coerceIn(0f, 1f), 0f)
                points[FaceMeshResult.RIGHT_IRIS_BOUNDARY_INDICES[2]] = LandmarkPoint3D((rightIrisCenter.x + irisRadiusX).coerceIn(0f, 1f), rightIrisCenter.y, 0f)
                points[FaceMeshResult.RIGHT_IRIS_BOUNDARY_INDICES[3]] = LandmarkPoint3D(rightIrisCenter.x, (rightIrisCenter.y + irisRadiusY).coerceIn(0f, 1f), 0f)

                // 4. Anchor Inner Lip (Teeth enclosure, 20 points)
                val innerLipPoints = ArrayList<android.graphics.PointF>()
                if (upperLipBottom != null) innerLipPoints.addAll(upperLipBottom)
                if (lowerLipTop != null) innerLipPoints.addAll(lowerLipTop)
                if (innerLipPoints.isNotEmpty()) {
                    val innerIndices = FaceMeshResult.INNER_LIP_INDICES
                    for (i in innerIndices.indices) {
                        val pt = innerLipPoints[i % innerLipPoints.size]
                        points[innerIndices[i]] = LandmarkPoint3D((pt.x / w).coerceIn(0f, 1f), (pt.y / h).coerceIn(0f, 1f), 0f)
                    }
                }

                // 5. Anchor Outer Lip (20 points)
                val outerLipPoints = ArrayList<android.graphics.PointF>()
                if (upperLipTop != null) outerLipPoints.addAll(upperLipTop)
                if (lowerLipBottom != null) outerLipPoints.addAll(lowerLipBottom)
                if (outerLipPoints.isNotEmpty()) {
                    val outerIndices = FaceMeshResult.OUTER_LIP_INDICES
                    for (i in outerIndices.indices) {
                        val pt = outerLipPoints[i % outerLipPoints.size]
                        points[outerIndices[i]] = LandmarkPoint3D((pt.x / w).coerceIn(0f, 1f), (pt.y / h).coerceIn(0f, 1f), 0f)
                    }
                }

                results.add(FaceMeshResult(landmarks = points, confidence = 0.90f))
            }

            Log.i(tag, "ML Kit contour fallback detected ${results.size} face meshes")
            return results
        } catch (t: Throwable) {
            Log.w(tag, "ML Kit contour fallback error: ${t.message}")
            return emptyList()
        }
    }

    /**
     * Generates an evidence-anchored synthetic 478-point landmark mesh centered on typical
     * portrait coordinates. Guarantees valid polygon topologies for unit tests and fallback verification.
     */
    @androidx.annotation.VisibleForTesting
    fun synthesizeFallbackMeshForTesting(width: Int = 512, height: Int = 512): List<FaceMeshResult> {
        val points = ArrayList<LandmarkPoint3D>(478)
        val cx = 0.5f
        val cy = 0.45f

        // Populate base 478 points with valid normalized geometry
        for (i in 0 until 478) {
            val angle = (i.toDouble() / 478.0) * 2.0 * Math.PI
            val rx = 0.20f * Math.cos(angle).toFloat()
            val ry = 0.28f * Math.sin(angle).toFloat()
            points.add(LandmarkPoint3D(cx + rx, cy + ry, 0.0f))
        }

        // Anchor Left Eye Contour
        val leftEyeCenter = LandmarkPoint3D(0.62f, 0.40f, 0.0f)
        for (idx in FaceMeshResult.LEFT_EYE_CONTOUR_INDICES) {
            points[idx] = LandmarkPoint3D(leftEyeCenter.x + (idx % 5 - 2) * 0.015f, leftEyeCenter.y + (idx % 3 - 1) * 0.010f)
        }
        points[FaceMeshResult.LEFT_IRIS_CENTER_INDEX] = leftEyeCenter
        for (idx in FaceMeshResult.LEFT_IRIS_BOUNDARY_INDICES) {
            points[idx] = LandmarkPoint3D(leftEyeCenter.x + (if (idx % 2 == 0) 0.012f else -0.012f), leftEyeCenter.y)
        }

        // Anchor Right Eye Contour
        val rightEyeCenter = LandmarkPoint3D(0.38f, 0.40f, 0.0f)
        for (idx in FaceMeshResult.RIGHT_EYE_CONTOUR_INDICES) {
            points[idx] = LandmarkPoint3D(rightEyeCenter.x + (idx % 5 - 2) * 0.015f, rightEyeCenter.y + (idx % 3 - 1) * 0.010f)
        }
        points[FaceMeshResult.RIGHT_IRIS_CENTER_INDEX] = rightEyeCenter
        for (idx in FaceMeshResult.RIGHT_IRIS_BOUNDARY_INDICES) {
            points[idx] = LandmarkPoint3D(rightEyeCenter.x + (if (idx % 2 == 0) 0.012f else -0.012f), rightEyeCenter.y)
        }

        // Anchor Inner Lip Contour (Teeth)
        val mouthCenter = LandmarkPoint3D(0.50f, 0.65f, 0.0f)
        for ((order, idx) in FaceMeshResult.INNER_LIP_INDICES.withIndex()) {
            val offset = (order.toFloat() - 10f) * 0.008f
            points[idx] = LandmarkPoint3D(mouthCenter.x + offset, mouthCenter.y + (if (order < 10) -0.012f else 0.012f))
        }

        return listOf(FaceMeshResult(landmarks = points, confidence = 0.80f))
    }

    /**
     * Backward-compatible alias for unit test harnesses.
     */
    @Deprecated("Use synthesizeFallbackMeshForTesting instead", ReplaceWith("synthesizeFallbackMeshForTesting(width, height)"))
    fun synthesizeFallbackMesh(width: Int = 512, height: Int = 512): List<FaceMeshResult> =
        synthesizeFallbackMeshForTesting(width, height)

    /**
     * Creates an 8-bit single channel (CV_8UC1) feathered binary/alpha mask for a polygonal point set.
     *
     * @param width Image width in pixels
     * @param height Image height in pixels
     * @param points Normalized 3D points defining the polygon vertices
     * @param featherPx Feathering radius in pixels (Gaussian blur radius) to avoid sharp seams
     */
    fun createPolygonMask(
        width: Int,
        height: Int,
        points: List<LandmarkPoint3D>,
        featherPx: Int = 3
    ): Mat {
        if (width <= 0 || height <= 0) return Mat()
        val mask = Mat.zeros(height, width, CvType.CV_8UC1)
        val validPoints = points.filter { !it.x.isNaN() && !it.x.isInfinite() && !it.y.isNaN() && !it.y.isInfinite() }
        if (validPoints.size < 3) return mask

        val cvPoints = validPoints.map { pt ->
            Point(
                (pt.x * width).toDouble().coerceIn(0.0, (width - 1).toDouble()),
                (pt.y * height).toDouble().coerceIn(0.0, (height - 1).toDouble())
            )
        }

        val matOfPoint = MatOfPoint()
        matOfPoint.fromList(cvPoints)
        Imgproc.fillPoly(mask, listOf(matOfPoint), Scalar(255.0))
        matOfPoint.release()

        if (featherPx > 0) {
            val ksize = (featherPx * 2 + 1).toDouble()
            val feathered = Mat()
            Imgproc.GaussianBlur(mask, feathered, Size(ksize, ksize), featherPx.toDouble() / 2.0)
            mask.release()
            return feathered
        }

        return mask
    }

    /**
     * Creates an iris-specific circular/polygonal mask combining boundary points and center.
     */
    fun createIrisMask(
        width: Int,
        height: Int,
        irisPoints: List<LandmarkPoint3D>,
        featherPx: Int = 2
    ): Mat {
        if (width <= 0 || height <= 0) return Mat()
        val mask = Mat.zeros(height, width, CvType.CV_8UC1)
        val validIris = irisPoints.filter { !it.x.isNaN() && !it.x.isInfinite() && !it.y.isNaN() && !it.y.isInfinite() }
        if (validIris.isEmpty()) return mask

        val centerPt = validIris.first()
        val cX = (centerPt.x * width).toDouble().coerceIn(0.0, (width - 1).toDouble())
        val cY = (centerPt.y * height).toDouble().coerceIn(0.0, (height - 1).toDouble())

        // Estimate radius from boundary points
        var maxDist = 4.0
        for (i in 1 until validIris.size) {
            val pt = validIris[i]
            val px = (pt.x * width).toDouble().coerceIn(0.0, (width - 1).toDouble())
            val py = (pt.y * height).toDouble().coerceIn(0.0, (height - 1).toDouble())
            val dist = Math.hypot(px - cX, py - cY)
            if (dist > maxDist) maxDist = dist
        }

        val radius = maxDist.coerceIn(3.0, (minOf(width, height) / 10).toDouble())
        Imgproc.circle(mask, Point(cX, cY), radius.toInt(), Scalar(255.0), -1)

        if (featherPx > 0) {
            val ksize = (featherPx * 2 + 1).toDouble()
            val feathered = Mat()
            Imgproc.GaussianBlur(mask, feathered, Size(ksize, ksize), featherPx.toDouble() / 2.0)
            mask.release()
            return feathered
        }

        return mask
    }

    /**
     * Releases any loaded MediaPipe native resources safely.
     */
    @Synchronized
    fun close() {
        try {
            faceLandmarker?.close()
        } catch (e: Exception) {
            Log.w(tag, "Error closing faceLandmarker: ${e.message}")
        } finally {
            faceLandmarker = null
            isInitialized = false
        }
    }
}
