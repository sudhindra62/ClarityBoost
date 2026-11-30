package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking

sealed class FaceRestorationResult {
    data class Success(val bitmap: Bitmap, val faceCount: Int) : FaceRestorationResult()
    data class NoFacesDetected(val originalBitmap: Bitmap) : FaceRestorationResult()
    data class DetectionFailed(val message: String, val cause: Throwable? = null) : FaceRestorationResult()
    data class InferenceFailed(val message: String, val cause: Throwable? = null) : FaceRestorationResult()
    data class Cancelled(val message: String) : FaceRestorationResult()
}

@Singleton
class OrtFaceRestorer @Inject constructor(
    private val modelPackManager: ModelPackManager
) {
    // Secondary constructor for backward compatibility with ModelAssetManager injection or tests
    constructor(modelAssetManager: ModelAssetManager) : this(
        ModelPackManager(modelAssetManager.context, modelAssetManager)
    )

    private val aiLogTag = "ClarityBoostAI"
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = "input"
    private val mutex = Mutex()
    private var activeLease: ModelPackManager.ModelLease? = null

    private fun getOptimalThreadCount(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        return cores.coerceIn(1, 4)
    }

    suspend fun ensureInitialized() {
        mutex.withLock {
            if (session == null) {
                try {
                    env = OrtEnvironment.getEnvironment()
                    val resolvedModel = modelPackManager.ensureModelReady("gfpgan_v1.4")
                    val modelFile = resolvedModel.primaryFile
                    val dataFile = resolvedModel.externalDataFile
                        ?: throw IllegalStateException("GFPGAN external data file missing")
                    Log.i(aiLogTag, "model resolved name=${modelFile.name} path=${modelFile.absolutePath}")
                    Log.i(aiLogTag, "model resolved name=${dataFile.name} path=${dataFile.absolutePath}")
                    Log.i(aiLogTag, "GFPGAN model path=${modelFile.absolutePath}")
                    Log.i(aiLogTag, "GFPGAN external data path=${dataFile.absolutePath}")
                    val threadCount = getOptimalThreadCount()
                    val opts = OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(threadCount)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                    }

                    // Acquire lease before session creation
                    val lease = modelPackManager.acquireLease("gfpgan_v1.4")
                        ?: throw IllegalStateException("GFPGAN model lease acquisition failed: model not ready")
                    activeLease = lease

                    try {
                        Log.i(aiLogTag, "GFPGAN configuring stable bounded CPU execution (threads=$threadCount)")
                        session = env?.createSession(modelFile.absolutePath, opts)
                    } catch (e: Throwable) {
                        lease.close()
                        activeLease = null
                        throw e
                    } finally {
                        opts.close()
                    }

                    inputName = session?.inputNames?.firstOrNull() ?: "input"
                    Log.i(aiLogTag, "GFPGAN input name=$inputName")
                    Log.i(aiLogTag, "GFPGAN session creation succeeded with active lease")
                } catch (e: Exception) {
                    Log.e(aiLogTag, "GFPGAN session creation failed: ${e.message}", e)
                    val s = session
                    session = null
                    try { s?.close() } catch (_: Throwable) {}
                    activeLease?.close()
                    activeLease = null
                    throw IllegalStateException("GFPGAN session creation failed: ${e.message}", e)
                }
            }
        }
    }

    @Deprecated("Use ensureInitialized() suspend function instead", ReplaceWith("ensureInitialized()"))
    fun initialize() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            throw IllegalStateException("initialize() cannot be called on the main thread")
        }
        runBlocking(Dispatchers.IO) {
            ensureInitialized()
        }
    }

    suspend fun restoreFaces(
        bitmap: Bitmap,
        enableExperimentalAdaptiveTiers: Boolean = true,
        onFaceProgress: ((currentFace: Int, totalFaces: Int, elapsedFaceMs: Long) -> Unit)? = null
    ): Bitmap? {
        return when (val result = restoreFacesDetailed(bitmap, enableExperimentalAdaptiveTiers, onFaceProgress)) {
            is FaceRestorationResult.Success -> result.bitmap
            is FaceRestorationResult.NoFacesDetected -> result.originalBitmap
            else -> null
        }
    }

    suspend fun restoreFacesDetailed(
        bitmap: Bitmap,
        enableExperimentalAdaptiveTiers: Boolean = true,
        onFaceProgress: ((currentFace: Int, totalFaces: Int, elapsedFaceMs: Long) -> Unit)? = null
    ): FaceRestorationResult = mutex.withLock {
        if (session == null) {
            Log.e(aiLogTag, "GFPGAN inference unavailable: model not loaded")
            return@withLock FaceRestorationResult.InferenceFailed("GFPGAN inference unavailable: model not loaded")
        }

        var scaledDetectionBitmap: Bitmap? = null
        var paddedDetectionBitmap: Bitmap? = null
        var detector: com.google.mlkit.vision.face.FaceDetector? = null
        var detectionScale = 1.0f
        var detectionPadX = 0f
        var detectionPadY = 0f
        val faces: List<Face> = try {
            val minDim = minOf(bitmap.width, bitmap.height)
            val detectionBitmap = if (minDim < 640) {
                val scale = 640f / minDim.toFloat()
                detectionScale = scale
                val scaledW = (bitmap.width * scale).toInt()
                val scaledH = (bitmap.height * scale).toInt()
                val scaledBmp = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
                scaledDetectionBitmap = scaledBmp
                scaledBmp
            } else {
                detectionScale = 1.0f
                bitmap
            }

            val options = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.05f)
                .build()
            
            val d = FaceDetection.getClient(options)
            detector = d
            val image = InputImage.fromBitmap(detectionBitmap, 0)
            
            val detectStartMs = System.currentTimeMillis()
            var detected = d.process(image).await()
            if (detected.isEmpty()) {
                val padX = (detectionBitmap.width * 0.25f).toInt().coerceAtLeast(32)
                val padY = (detectionBitmap.height * 0.25f).toInt().coerceAtLeast(32)
                val padded = Bitmap.createBitmap(
                    detectionBitmap.width + padX * 2,
                    detectionBitmap.height + padY * 2,
                    Bitmap.Config.ARGB_8888
                )
                paddedDetectionBitmap = padded
                val padCanvas = Canvas(padded)
                padCanvas.drawColor(android.graphics.Color.rgb(128, 128, 128))
                padCanvas.drawBitmap(detectionBitmap, padX.toFloat(), padY.toFloat(), null)
                val paddedDetected = d.process(InputImage.fromBitmap(padded, 0)).await()
                if (paddedDetected.isNotEmpty()) {
                    detectionPadX = padX.toFloat()
                    detectionPadY = padY.toFloat()
                    detected = paddedDetected
                    Log.i(aiLogTag, "GFPGAN padded close-up fallback detected faces=${detected.size} pad=${padX}x${padY}")
                }
            }
            val detectMs = System.currentTimeMillis() - detectStartMs
            Log.i("ClarityBoostPerf", "STAGE_4_FACE_DETECTION durationMs=$detectMs facesFound=${detected.size}")
            Log.i(aiLogTag, "face detection completed count=${detected.size}")
            Log.i(aiLogTag, "ML Kit face count=${detected.size}")
            detected
        } catch (e: kotlinx.coroutines.CancellationException) {
            Log.i(aiLogTag, "ML Kit face detection cancelled by coroutine")
            throw e
        } catch (e: Exception) {
            Log.e(aiLogTag, "ML Kit face detection failed", e)
            return@withLock FaceRestorationResult.DetectionFailed("ML Kit face detection failed: ${e.message}", e)
        } finally {
            detector?.close()
            scaledDetectionBitmap?.recycle()
            paddedDetectionBitmap?.recycle()
        }
        if (faces.isEmpty()) return@withLock FaceRestorationResult.NoFacesDetected(bitmap)

        var originalMat: Mat? = null
        var currentMat: Mat? = null
        var finalRgba: Mat? = null
        var restoredFaceCount = 0

        val finalBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && bitmap.colorSpace != null) {
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888, true, bitmap.colorSpace!!)
        } else {
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        }
        val rawPixelBuffer = java.nio.ByteBuffer.allocateDirect(bitmap.byteCount)
        bitmap.copyPixelsToBuffer(rawPixelBuffer)
        rawPixelBuffer.rewind()
        finalBitmap.copyPixelsFromBuffer(rawPixelBuffer)
        val canvas = Canvas(finalBitmap)
        var isSuccess = false

        try {
            val orig = Mat()
            originalMat = orig
            Utils.bitmapToMat(bitmap, orig)
            val cur = orig.clone()
            currentMat = cur

            for (face in faces) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (Thread.currentThread().isInterrupted) {
                    return@withLock FaceRestorationResult.Cancelled("Face restoration cancelled during iteration")
                }

                val faceStartMs = System.currentTimeMillis()
                val leftEyeRaw = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val rightEyeRaw = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                val noseRaw = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
                val mouthLeftRaw = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
                val mouthRightRaw = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position

                if (leftEyeRaw != null && rightEyeRaw != null && noseRaw != null && mouthLeftRaw != null && mouthRightRaw != null) {
                    val leftEyeX = ((leftEyeRaw.x - detectionPadX) / detectionScale).toDouble()
                    val leftEyeY = ((leftEyeRaw.y - detectionPadY) / detectionScale).toDouble()
                    val rightEyeX = ((rightEyeRaw.x - detectionPadX) / detectionScale).toDouble()
                    val rightEyeY = ((rightEyeRaw.y - detectionPadY) / detectionScale).toDouble()
                    val noseX = ((noseRaw.x - detectionPadX) / detectionScale).toDouble()
                    val noseY = ((noseRaw.y - detectionPadY) / detectionScale).toDouble()
                    val mouthLeftX = ((mouthLeftRaw.x - detectionPadX) / detectionScale).toDouble()
                    val mouthLeftY = ((mouthLeftRaw.y - detectionPadY) / detectionScale).toDouble()
                    val mouthRightX = ((mouthRightRaw.x - detectionPadX) / detectionScale).toDouble()
                    val mouthRightY = ((mouthRightRaw.y - detectionPadY) / detectionScale).toDouble()

                    val landmarks = normalizeViewerSpaceLandmarks(
                        leftEyeX, leftEyeY,
                        rightEyeX, rightEyeY,
                        mouthLeftX, mouthLeftY,
                        mouthRightX, mouthRightY
                    )

                    val eyeDistance = kotlin.math.hypot(landmarks.rightEyeX - landmarks.leftEyeX, landmarks.rightEyeY - landmarks.leftEyeY)
                    if (eyeDistance < 5.0) {
                        Log.w(aiLogTag, "Rejecting face: eye distance too small ($eyeDistance px)")
                        continue
                    }

                    val gfpganWeight = if (enableExperimentalAdaptiveTiers) {
                        computeScaleAdaptiveWeight(eyeDistance)
                    } else {
                        DEFAULT_GFPGAN_WEIGHT
                    }
                    Log.i(aiLogTag, "face eyeDistance=$eyeDistance, gfpganWeight=$gfpganWeight (adaptiveTiers=$enableExperimentalAdaptiveTiers)")

                    var srcPoints: MatOfPoint2f? = null
                    var dstPoints: MatOfPoint2f? = null
                    var inliers: Mat? = null
                    var affineMatrix: Mat? = null
                    var alignedFace: Mat? = null
                    var alignedFaceRgb: Mat? = null
                    var inputTensor: OnnxTensor? = null
                    var result: ai.onnxruntime.OrtSession.Result? = null
                    var restoredFace: Mat? = null
                    var restoredFaceRgba: Mat? = null
                    var restoredFaceBlendedRgba: Mat? = null
                    var inverseMatrix: Mat? = null
                    var roiMatrix: Mat? = null
                    var inverseWarped: Mat? = null
                    var mask: Mat? = null
                    var maskWarped: Mat? = null
                    var maskFloat: Mat? = null
                    var mask4c: Mat? = null
                    var invFloat: Mat? = null
                    var premulFloat: Mat? = null
                    var premul8u: Mat? = null
                    var finalRoiMat: Mat? = null
                    val splitChannels = ArrayList<Mat>()

                    try {
                        srcPoints = MatOfPoint2f(
                            Point(landmarks.leftEyeX, landmarks.leftEyeY),
                            Point(landmarks.rightEyeX, landmarks.rightEyeY),
                            Point(noseX, noseY),
                            Point(landmarks.mouthLeftX, landmarks.mouthLeftY),
                            Point(landmarks.mouthRightX, landmarks.mouthRightY)
                        )

                        dstPoints = MatOfPoint2f(
                            Point(CANONICAL_DST_TEMPLATE_POINTS[0].first, CANONICAL_DST_TEMPLATE_POINTS[0].second),
                            Point(CANONICAL_DST_TEMPLATE_POINTS[1].first, CANONICAL_DST_TEMPLATE_POINTS[1].second),
                            Point(CANONICAL_DST_TEMPLATE_POINTS[2].first, CANONICAL_DST_TEMPLATE_POINTS[2].second),
                            Point(CANONICAL_DST_TEMPLATE_POINTS[3].first, CANONICAL_DST_TEMPLATE_POINTS[3].second),
                            Point(CANONICAL_DST_TEMPLATE_POINTS[4].first, CANONICAL_DST_TEMPLATE_POINTS[4].second)
                        )

                        inliers = Mat()
                        affineMatrix = org.opencv.calib3d.Calib3d.estimateAffinePartial2D(
                            srcPoints,
                            dstPoints,
                            inliers,
                            org.opencv.calib3d.Calib3d.LMEDS
                        )
                        val inlierCount = Core.countNonZero(inliers)
                        if (affineMatrix.empty() || inlierCount < 3) {
                            Log.w(aiLogTag, "Rejecting face alignment: insufficient inliers ($inlierCount) or empty matrix")
                            continue
                        }

                        val a = affineMatrix.get(0, 0)[0]
                        val b = affineMatrix.get(1, 0)[0]
                        val angleDeg = Math.toDegrees(kotlin.math.atan2(b, a))
                        Log.i(aiLogTag, "face alignment angleDeg=$angleDeg, inliers=$inlierCount")

                        alignedFace = Mat()
                        Imgproc.warpAffine(cur, alignedFace, affineMatrix, Size(512.0, 512.0), Imgproc.INTER_LINEAR, Core.BORDER_REFLECT)

                        alignedFaceRgb = Mat()
                        Imgproc.cvtColor(alignedFace, alignedFaceRgb, Imgproc.COLOR_RGBA2RGB)

                        val rawBytes = ByteArray(512 * 512 * 3)
                        alignedFaceRgb.get(0, 0, rawBytes)

                        val floatBuffer = FloatBuffer.allocate(3 * 512 * 512)
                        val channelSize = 512 * 512
                        for (i in 0 until channelSize) {
                            val r = (rawBytes[i * 3].toInt() and 0xFF) / 255.0f
                            val g = (rawBytes[i * 3 + 1].toInt() and 0xFF) / 255.0f
                            val b = (rawBytes[i * 3 + 2].toInt() and 0xFF) / 255.0f
                            floatBuffer.put(0 * channelSize + i, (r - 0.5f) / 0.5f)
                            floatBuffer.put(1 * channelSize + i, (g - 0.5f) / 0.5f)
                            floatBuffer.put(2 * channelSize + i, (b - 0.5f) / 0.5f)
                        }
                        floatBuffer.rewind()

                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, 512, 512))
                        Log.i(aiLogTag, "GFPGAN inference started for face")
                        result = session?.run(mapOf(inputName to inputTensor))
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        Log.i(aiLogTag, "GFPGAN inference executed for face")
                        val outputTensor = result?.get(0) as? OnnxTensor
                        val outFloatArray = outputTensor?.floatBuffer
                        
                        if (outFloatArray != null) {
                            val rawFloats = FloatArray(3 * channelSize)
                            outFloatArray.rewind()
                            outFloatArray.get(rawFloats)

                            val outBytes = ByteArray(512 * 512 * 3)
                            for (i in 0 until channelSize) {
                                val r = ((rawFloats[0 * channelSize + i] * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
                                val g = ((rawFloats[1 * channelSize + i] * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
                                val b = ((rawFloats[2 * channelSize + i] * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
                                outBytes[i * 3] = r
                                outBytes[i * 3 + 1] = g
                                outBytes[i * 3 + 2] = b
                            }
                            restoredFace = Mat(512, 512, CvType.CV_8UC3)
                            restoredFace.put(0, 0, outBytes)

                            restoredFaceRgba = Mat()
                            Imgproc.cvtColor(restoredFace, restoredFaceRgba, Imgproc.COLOR_RGB2RGBA)

                            restoredFaceBlendedRgba = Mat()
                            Core.addWeighted(restoredFaceRgba, gfpganWeight, alignedFace, 1.0 - gfpganWeight, 0.0, restoredFaceBlendedRgba)

                            inverseMatrix = Mat()
                            Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)

                            val m00 = inverseMatrix.get(0, 0)[0]
                            val m01 = inverseMatrix.get(0, 1)[0]
                            val m02 = inverseMatrix.get(0, 2)[0]
                            val m10 = inverseMatrix.get(1, 0)[0]
                            val m11 = inverseMatrix.get(1, 1)[0]
                            val m12 = inverseMatrix.get(1, 2)[0]

                            val cornersX = doubleArrayOf(105.0, 407.0, 407.0, 105.0)
                            val cornersY = doubleArrayOf(100.0, 100.0, 450.0, 450.0)
                            var minX = Double.MAX_VALUE
                            var maxX = -Double.MAX_VALUE
                            var minY = Double.MAX_VALUE
                            var maxY = -Double.MAX_VALUE

                            for (cIdx in 0 until 4) {
                                val tx = m00 * cornersX[cIdx] + m01 * cornersY[cIdx] + m02
                                val ty = m10 * cornersX[cIdx] + m11 * cornersY[cIdx] + m12
                                if (tx < minX) minX = tx
                                if (tx > maxX) maxX = tx
                                if (ty < minY) minY = ty
                                if (ty > maxY) maxY = ty
                            }

                            val pad = 24
                            val roiX = (minX.toInt() - pad).coerceIn(0, cur.cols() - 1)
                            val roiY = (minY.toInt() - pad).coerceIn(0, cur.rows() - 1)
                            val roiR = (maxX.toInt() + pad + 1).coerceIn(roiX + 1, cur.cols())
                            val roiB = (maxY.toInt() + pad + 1).coerceIn(roiY + 1, cur.rows())
                            val roiW = roiR - roiX
                            val roiH = roiB - roiY
                            val faceRoi = org.opencv.core.Rect(roiX, roiY, roiW, roiH)

                            roiMatrix = inverseMatrix.clone()
                            roiMatrix.put(0, 2, m02 - roiX)
                            roiMatrix.put(1, 2, m12 - roiY)

                            val roiSize = Size(roiW.toDouble(), roiH.toDouble())
                            inverseWarped = Mat()
                            Imgproc.warpAffine(restoredFaceBlendedRgba, inverseWarped, roiMatrix, roiSize, Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT)

                            mask = Mat(512, 512, CvType.CV_8UC1, Scalar(0.0))
                            Imgproc.ellipse(
                                mask,
                                Point(256.0, 290.0),
                                Size(145.0, 175.0),
                                0.0,
                                0.0,
                                360.0,
                                Scalar(255.0),
                                -1
                            )
                            Imgproc.GaussianBlur(mask, mask, Size(35.0, 35.0), 0.0)
                            Imgproc.threshold(mask, mask, 8.0, 255.0, Imgproc.THRESH_TOZERO)
                            
                            maskWarped = Mat()
                            Imgproc.warpAffine(mask, maskWarped, roiMatrix, roiSize, Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT)

                            // High-Fidelity 32-bit Floating-Point Direct Alpha Blending on cur.submat(faceRoi)
                            // Eliminates double-multiplication dark halos and Skia premultiplication edge artifacts
                            val subCur = cur.submat(faceRoi)
                            val subFloat = Mat()
                            subCur.convertTo(subFloat, CvType.CV_32FC4)

                            invFloat = Mat()
                            inverseWarped.convertTo(invFloat, CvType.CV_32FC4)

                            maskFloat = Mat()
                            maskWarped.convertTo(maskFloat, CvType.CV_32FC1, 1.0 / 255.0)
                            mask4c = Mat()
                            Core.merge(listOf(maskFloat, maskFloat, maskFloat, maskFloat), mask4c)

                            val ones = Mat(mask4c.size(), CvType.CV_32FC4, Scalar(1.0, 1.0, 1.0, 1.0))
                            val oneMinusMask = Mat()
                            Core.subtract(ones, mask4c, oneMinusMask)
                            ones.release()

                            val blendedInv = Mat()
                            Core.multiply(invFloat, mask4c, blendedInv)

                            val blendedCur = Mat()
                            Core.multiply(subFloat, oneMinusMask, blendedCur)

                            val blendedTotal = Mat()
                            Core.add(blendedInv, blendedCur, blendedTotal)

                            premul8u = Mat()
                            blendedTotal.convertTo(premul8u, CvType.CV_8UC4)
                            premul8u.copyTo(subCur)

                            subCur.release()
                            subFloat.release()
                            oneMinusMask.release()
                            blendedInv.release()
                            blendedCur.release()
                            blendedTotal.release()

                            restoredFaceCount++
                            val faceDurationMs = System.currentTimeMillis() - faceStartMs
                            Log.i("ClarityBoostPerf", "STAGE_6_FACE_BLENDING durationMs=$faceDurationMs faceIndex=$restoredFaceCount")
                            Log.i(aiLogTag, "reintegration completed faceIndex=$restoredFaceCount in ${faceDurationMs}ms")
                            Log.i(aiLogTag, "GFPGAN face reintegration completed")
                            onFaceProgress?.invoke(restoredFaceCount, faces.size, faceDurationMs)
                        } else {
                            Log.e(aiLogTag, "GFPGAN inference returned no output")
                            return@withLock FaceRestorationResult.InferenceFailed("GFPGAN inference returned no output")
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.i(aiLogTag, "GFPGAN inference cancelled by coroutine")
                        throw e
                    } catch (e: Exception) {
                        Log.e(aiLogTag, "GFPGAN inference failed", e)
                        return@withLock FaceRestorationResult.InferenceFailed("GFPGAN inference failed: ${e.message}", e)
                    } finally {
                        inputTensor?.close()
                        result?.close()
                        srcPoints?.release()
                        dstPoints?.release()
                        inliers?.release()
                        affineMatrix?.release()
                        alignedFace?.release()
                        alignedFaceRgb?.release()
                        restoredFace?.release()
                        restoredFaceRgba?.release()
                        restoredFaceBlendedRgba?.release()
                        inverseMatrix?.release()
                        roiMatrix?.release()
                        inverseWarped?.release()
                        mask?.release()
                        maskWarped?.release()
                        maskFloat?.release()
                        mask4c?.release()
                        invFloat?.release()
                        premulFloat?.release()
                        premul8u?.release()
                        finalRoiMat?.release()
                        splitChannels.forEach { it.release() }
                        splitChannels.clear()
                    }
                }
            }

            if (faces.isNotEmpty() && restoredFaceCount == 0) {
                Log.e(aiLogTag, "GFPGAN restored zero faces from ${faces.size} detected faces")
                return@withLock FaceRestorationResult.InferenceFailed("GFPGAN restored zero faces from ${faces.size} detected faces")
            }

            Utils.matToBitmap(cur, finalBitmap)
            isSuccess = true
            Log.i(aiLogTag, "GFPGAN restored face count=$restoredFaceCount")
            return@withLock FaceRestorationResult.Success(finalBitmap, restoredFaceCount)
        } finally {
            if (!isSuccess) {
                finalBitmap.recycle()
            }
            originalMat?.release()
            currentMat?.release()
            finalRgba?.release()
        }
    }

    fun release() {
        runBlocking {
            mutex.withLock {
                val currentSession = session
                session = null
                try {
                    currentSession?.close()
                } catch (e: Exception) {
                    Log.w(aiLogTag, "Error closing GFPGAN session: ${e.message}")
                } finally {
                    activeLease?.close()
                    activeLease = null
                }
            }
        }
    }

    companion object {
        const val DEFAULT_GFPGAN_WEIGHT = 0.85

        val CANONICAL_DST_TEMPLATE_POINTS = listOf(
            Pair(192.98138, 239.94708), // viewer-left eye (subject's right)
            Pair(318.90277, 240.19360), // viewer-right eye (subject's left)
            Pair(256.63416, 314.01935), // nose tip/base
            Pair(201.26117, 371.41043), // viewer-left mouth corner
            Pair(313.08905, 371.15118)  // viewer-right mouth corner
        )

        data class NormalizedLandmarks(
            val leftEyeX: Double,
            val leftEyeY: Double,
            val rightEyeX: Double,
            val rightEyeY: Double,
            val mouthLeftX: Double,
            val mouthLeftY: Double,
            val mouthRightX: Double,
            val mouthRightY: Double
        )

        fun normalizeViewerSpaceLandmarks(
            leftEyeX: Double, leftEyeY: Double,
            rightEyeX: Double, rightEyeY: Double,
            mouthLeftX: Double, mouthLeftY: Double,
            mouthRightX: Double, mouthRightY: Double
        ): NormalizedLandmarks {
            val (viewerLeftEyeX, viewerLeftEyeY, viewerRightEyeX, viewerRightEyeY) =
                if (leftEyeX < rightEyeX) {
                    listOf(leftEyeX, leftEyeY, rightEyeX, rightEyeY)
                } else {
                    listOf(rightEyeX, rightEyeY, leftEyeX, leftEyeY)
                }

            val (viewerMouthLeftX, viewerMouthLeftY, viewerMouthRightX, viewerMouthRightY) =
                if (mouthLeftX < mouthRightX) {
                    listOf(mouthLeftX, mouthLeftY, mouthRightX, mouthRightY)
                } else {
                    listOf(mouthRightX, mouthRightY, mouthLeftX, mouthLeftY)
                }

            return NormalizedLandmarks(
                leftEyeX = viewerLeftEyeX,
                leftEyeY = viewerLeftEyeY,
                rightEyeX = viewerRightEyeX,
                rightEyeY = viewerRightEyeY,
                mouthLeftX = viewerMouthLeftX,
                mouthLeftY = viewerMouthLeftY,
                mouthRightX = viewerMouthRightX,
                mouthRightY = viewerMouthRightY
            )
        }

        fun computeScaleAdaptiveWeight(eyeDistance: Double): Double {
            return when {
                eyeDistance < 40.0 -> 0.90
                eyeDistance < 80.0 -> 0.85
                else -> 0.80
            }
        }
    }
}
