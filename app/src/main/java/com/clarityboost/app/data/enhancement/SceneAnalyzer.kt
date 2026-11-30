package com.clarityboost.app.data.enhancement

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

enum class ColorProfile { NATURAL, PORTRAIT, CINEMATIC, NEUTRAL, VIVID }

enum class ResolutionCategory { TINY, SD, HD, UHD }

enum class FaceScaleCategory { NONE, SMALL, MEDIUM, LARGE }

data class WhiteBalanceInfo(
    val colorTemperature: Int,
    val isTooWarm: Boolean,
    val isTooCool: Boolean,
    val redGain: Float,
    val greenGain: Float,
    val blueGain: Float
)

data class SceneAnalysis(
    val brightness: Float,          // 0.0-1.0
    val contrast: Float,            // 0.0-1.0
    val sharpness: Float,           // 0.0-1.0 (higher = already sharp)
    val noiseLevel: Float,          // 0.0-1.0 (higher = more noise)
    val dynamicRange: Float,        // 0.0-1.0
    val saturation: Float,          // 0.0-1.0
    val isLowLight: Boolean,
    val isBacklit: Boolean,
    val isPortrait: Boolean,        // face detected
    val isHighNoise: Boolean,
    val isSoft: Boolean,            // lacks sharpness
    val hasWashedColors: Boolean,
    val hasCompressionArtifacts: Boolean,
    val hasShadowClipping: Boolean,
    val hasHighlightClipping: Boolean,
    val faceCount: Int,
    val faceRegions: List<Rect>,    // android.graphics.Rect
    val textureScore: Float,        // 0.0-1.0 (higher = more texture)
    val recommendedProfile: ColorProfile,
    val skinAreaRatio: Float = 0f,
    val isSkinHeavy: Boolean = false,
    val whiteBalance: WhiteBalanceInfo = WhiteBalanceInfo(6000, false, false, 1f, 1f, 1f),
    val needsWhiteBalanceCorrection: Boolean = false,
    val resolutionCategory: ResolutionCategory = ResolutionCategory.HD,
    val aspectRatio: Float = 1.0f,
    val megapixels: Float = 1.0f,
    val faceScaleCategory: FaceScaleCategory = FaceScaleCategory.NONE,
    val blurScore: Float = 0.0f,
    val qualityScore: Float = 0.5f,
    val recommendedStages: List<String> = emptyList(),
    val recommendationReason: String = "",
    val faceDetectionFailed: Boolean = false
)

@Singleton
class SceneAnalyzer @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val deviceCapabilityManager: DeviceCapabilityManager
) {

    private fun detectCompressionArtifacts(mat: Mat): Boolean {
        val gray = Mat()
        try {
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
            var boundaryDiff = 0.0
            var interiorDiff = 0.0
            val startY = max(0, gray.rows() / 2 - 128)
            val startX = max(0, gray.cols() / 2 - 128)
            val endY = min(gray.rows() - 1, startY + 256)
            val endX = min(gray.cols() - 1, startX + 256)
            val cropSize = (endY - startY) * (endX - startX)
            if (cropSize > 0) {
                var region: Mat? = null
                try {
                    region = Mat(gray, org.opencv.core.Rect(startX, startY, endX - startX, endY - startY))
                    val buffer = ByteArray(cropSize)
                    region.get(0, 0, buffer)
                    val width = endX - startX
                    val height = endY - startY
                    for (y in 0 until height - 1) {
                        for (x in 0 until width - 1) {
                            val p0 = buffer[y * width + x].toInt() and 0xFF
                            val px = buffer[y * width + x + 1].toInt() and 0xFF
                            val py = buffer[(y + 1) * width + x].toInt() and 0xFF
                            val dx = Math.abs(p0 - px)
                            val dy = Math.abs(p0 - py)
                            if ((startX + x) % 8 == 7) boundaryDiff += dx else interiorDiff += dx
                            if ((startY + y) % 8 == 7) boundaryDiff += dy else interiorDiff += dy
                        }
                    }
                } finally {
                    region?.release()
                }
            }
            val blockingArtifactScore = if (interiorDiff > 0) {
                ((boundaryDiff / 2.0) / (interiorDiff / 14.0)).toFloat() - 1f
            } else 0f
            return blockingArtifactScore > 0.3f
        } finally {
            gray.release()
        }
    }

    private fun computeTextureScore(mat: Mat): Float {
        val gray = Mat()
        val gradX = Mat()
        val gradY = Mat()
        val magnitude = Mat()
        val mean = MatOfDouble()
        val stddev = MatOfDouble()
        try {
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
            Imgproc.Sobel(gray, gradX, CvType.CV_32F, 1, 0)
            Imgproc.Sobel(gray, gradY, CvType.CV_32F, 0, 1)
            Core.magnitude(gradX, gradY, magnitude)
            Core.meanStdDev(magnitude, mean, stddev)
            val textureScore = minOf(1.0f, (mean.get(0, 0)[0] / 50.0).toFloat())
            return textureScore
        } finally {
            gradX.release()
            gradY.release()
            magnitude.release()
            gray.release()
            mean.release()
            stddev.release()
        }
    }

    companion object {

        private var isOpenCvLoaded = false

        fun initOpenCv() {
            if (isOpenCvLoaded) return
            try {
                System.loadLibrary("opencv_java4")
                isOpenCvLoaded = true
            } catch (e: Throwable) {
                try {
                    isOpenCvLoaded = OpenCVLoader.initDebug()
                } catch (t: Throwable) {
                    t.printStackTrace()
                }
            }
        }
    }

    init {
        initOpenCv()
    }

    fun detectSkinArea(mat: Mat): Float {
        val hsv = Mat()
        val skinMask = Mat()
        val skinMask2 = Mat()
        try {
            Imgproc.cvtColor(mat, hsv, Imgproc.COLOR_RGB2HSV)
            val lowerSkin = org.opencv.core.Scalar(0.0, 30.0, 60.0)
            val upperSkin = org.opencv.core.Scalar(25.0, 170.0, 255.0)
            Core.inRange(hsv, lowerSkin, upperSkin, skinMask)
            
            val lowerSkin2 = org.opencv.core.Scalar(160.0, 30.0, 60.0)
            val upperSkin2 = org.opencv.core.Scalar(180.0, 170.0, 255.0)
            Core.inRange(hsv, lowerSkin2, upperSkin2, skinMask2)
            
            Core.add(skinMask, skinMask2, skinMask)
            val skinPixels = Core.countNonZero(skinMask)
            val totalPixels = mat.rows() * mat.cols()
            
            return skinPixels.toFloat() / totalPixels.toFloat()
        } finally {
            hsv.release()
            skinMask.release()
            skinMask2.release()
        }
    }

    fun detectWhiteBalance(mat: Mat): WhiteBalanceInfo {
        val channels = ArrayList<Mat>()
        val rMean: Double
        val gMean: Double
        val bMean: Double
        try {
            Core.split(mat, channels)
            rMean = Core.mean(channels[0]).`val`[0].coerceAtLeast(1e-4)
            gMean = Core.mean(channels[1]).`val`[0].coerceAtLeast(1e-4)
            bMean = Core.mean(channels[2]).`val`[0].coerceAtLeast(1e-4)
        } finally {
            channels.forEach { it.release() }
        }
        
        val grayMean = ((rMean + gMean + bMean) / 3.0).coerceAtLeast(1e-4)
        val redGain = (grayMean / rMean).toFloat().coerceIn(0.5f, 1.8f)
        val greenGain = (grayMean / gMean).toFloat().coerceIn(0.5f, 1.8f)
        val blueGain = (grayMean / bMean).toFloat().coerceIn(0.5f, 1.8f)
        
        val rbRatio = rMean / bMean
        val colorTemp = when {
            rbRatio > 1.4 -> 3200
            rbRatio > 1.15 -> 4500
            rbRatio < 0.85 -> 7500
            else -> 6000
        }
        
        return WhiteBalanceInfo(
            colorTemperature = colorTemp,
            isTooWarm = rbRatio > 1.2,
            isTooCool = rbRatio < 0.88,
            redGain = if (redGain.isNaN()) 1.0f else redGain,
            greenGain = if (greenGain.isNaN()) 1.0f else greenGain,
            blueGain = if (blueGain.isNaN()) 1.0f else blueGain
        )
    }

    suspend fun analyze(bitmap: Bitmap): SceneAnalysis = withContext(Dispatchers.Default) {
        val analysisStart = System.currentTimeMillis()
        val profile = deviceCapabilityManager.getProfile()
        val isLowEnd = profile.tier == DeviceTier.LOW_END
        
        val mat = Mat()
        val lab = Mat()
        val lChannel = Mat()
        val aChannel = Mat()
        val bChannel = Mat()
        val channels = ArrayList<Mat>()
        val gray = Mat()
        val laplacian = Mat()
        val blurred = Mat()
        val diff = Mat()
        val hsv = Mat()
        val hsvChannels = ArrayList<Mat>()

        val shadowMat = Mat()
        val highlightMat = Mat()
        val mean = MatOfDouble()
        val stddev = MatOfDouble()

        try {
            // STEP 1 - Convert to Mat and compute basic statistics
            Utils.bitmapToMat(bitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            } else if (mat.channels() == 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_GRAY2RGB)
            }
            
            Imgproc.cvtColor(mat, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, channels)
            channels[0].copyTo(lChannel)
            
            Core.meanStdDev(lChannel, mean, stddev)
            val brightness = (mean.get(0, 0)[0] / 255.0).toFloat()
            val contrast = (stddev.get(0, 0)[0] / 128.0).toFloat()
            
            val isLowLight = brightness < 0.35f
            
            Imgproc.threshold(lChannel, shadowMat, 15.0, 255.0, Imgproc.THRESH_BINARY_INV)
            val shadowClippingCount = Core.countNonZero(shadowMat)
            val hasShadowClipping = (shadowClippingCount.toFloat() / (lChannel.rows() * lChannel.cols())) > 0.05f
            
            Imgproc.threshold(lChannel, highlightMat, 240.0, 255.0, Imgproc.THRESH_BINARY)
            val highlightClippingCount = Core.countNonZero(highlightMat)
            val hasHighlightClipping = (highlightClippingCount.toFloat() / (lChannel.rows() * lChannel.cols())) > 0.05f
            
            val isBacklit = hasShadowClipping && hasHighlightClipping && contrast > 0.6f
            
            val dynamicRange = minOf(1.0f, contrast * 1.5f) // Approximate dynamic range

            // STEP 2 - Sharpness detection
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
            Imgproc.Laplacian(gray, laplacian, CvType.CV_64F)
            Core.meanStdDev(laplacian, mean, stddev)
            val stdDevValue = stddev.get(0, 0)[0]
            val sharpnessScore = (stdDevValue * stdDevValue).toFloat()
            val sharpness = minOf(1.0f, sharpnessScore / 500f)
            val isSoft = sharpness < 0.4f
            
            // STEP 3 - Noise estimation
            // Note: Spatial 3x3 Gaussian absolute residual captures true two-sided high-frequency residual energy
            // without saturating/clipping negative deviations to zero.
            // Downstream stages correlate textureScore and sharpness to avoid over-smoothing authentic micro-details.
            Imgproc.GaussianBlur(gray, blurred, Size(3.0, 3.0), 0.0)
            Core.absdiff(gray, blurred, diff)
            Core.meanStdDev(diff, mean, stddev)
            val noiseLevel = minOf(1.0f, stddev.get(0, 0)[0].toFloat() / 20f)
            val isHighNoise = noiseLevel > 0.4f
            
            // STEP 4 - Compression artifact detection
            val hasCompressionArtifacts = if (!isLowEnd) {
                detectCompressionArtifacts(mat)
            } else {
                isHighNoise && isSoft && noiseLevel > 0.3f
            }
            
            // STEP 5 - Saturation analysis
            Imgproc.cvtColor(mat, hsv, Imgproc.COLOR_RGB2HSV)
            Core.split(hsv, hsvChannels)
            Core.meanStdDev(hsvChannels[1], mean, stddev)
            val saturation = (mean.get(0, 0)[0] / 255.0).toFloat()
            val hasWashedColors = saturation < 0.25f
            
            // STEP 6 - Texture score
            val textureScore = if (!isLowEnd) {
                computeTextureScore(mat)
            } else {
                (sharpness * 0.8f).coerceIn(0f, 1f)
            }

            // STEP 7 - Face detection with guaranteed ML Kit client cleanup and cancellation propagation
            var rawAvgFaceWidth = 0.0
            var faceDetectionFailed = false
            val (faceCount, faceRegions) = run {
                val options = FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                    .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                    .setMinFaceSize(0.05f)
                    .build()
                val faceDetector = FaceDetection.getClient(options)
                try {
                    val inputImage = InputImage.fromBitmap(bitmap, 0)
                    var faces = faceDetector.process(inputImage).await()
                    var padXOffset = 0
                    var padYOffset = 0

                    // Close-up portraits touching frame edges often need spatial border padding for ML Kit detection
                    if (faces.isEmpty() && bitmap.width >= 32 && bitmap.height >= 32) {
                        val borderX = (bitmap.width * 0.25f).toInt().coerceAtLeast(32)
                        val borderY = (bitmap.height * 0.25f).toInt().coerceAtLeast(32)
                        val padded = Bitmap.createBitmap(
                            bitmap.width + borderX * 2,
                            bitmap.height + borderY * 2,
                            Bitmap.Config.ARGB_8888
                        )
                        try {
                            val canvas = android.graphics.Canvas(padded)
                            canvas.drawColor(android.graphics.Color.DKGRAY)
                            canvas.drawBitmap(bitmap, borderX.toFloat(), borderY.toFloat(), null)
                            val paddedFaces = faceDetector.process(InputImage.fromBitmap(padded, 0)).await()
                            if (paddedFaces.isNotEmpty()) {
                                faces = paddedFaces
                                padXOffset = borderX
                                padYOffset = borderY
                            }
                        } finally {
                            padded.recycle()
                        }
                    }

                    val count = faces.size
                    if (faces.isNotEmpty()) {
                        rawAvgFaceWidth = faces.map { it.boundingBox.width() }.average()
                    }
                    val regions = faces.mapNotNull { face ->
                        val rect = face.boundingBox
                        val left = rect.left - padXOffset
                        val top = rect.top - padYOffset
                        val right = rect.right - padXOffset
                        val bottom = rect.bottom - padYOffset
                        val padX = (rect.width() * 0.15f).toInt()
                        val padY = (rect.height() * 0.15f).toInt()
                        val clamped = Rect(
                            max(0, left - padX),
                            max(0, top - padY),
                            min(bitmap.width, right + padX),
                            min(bitmap.height, bottom + padY)
                        )
                        if (clamped.width() > 4 && clamped.height() > 4) clamped else null
                    }
                    Pair(regions.size, regions)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    faceDetectionFailed = true
                    android.util.Log.w("SceneAnalyzer", "Face detection failed: ${e.message}", e)
                    Pair(0, emptyList<Rect>())
                } finally {
                    try {
                        faceDetector.close()
                    } catch (_: Exception) {}
                }
            }
            val isPortrait = faceCount > 0
            
            // STEP 8 - Recommend color profile
            val skinAreaRatio = if (!isLowEnd) detectSkinArea(mat) else 0.0f
            val finalSkinAreaRatio = if (isLowEnd && isPortrait) 0.25f else skinAreaRatio
            val isSkinHeavy = finalSkinAreaRatio > 0.25f
            val whiteBalance = detectWhiteBalance(mat)
            val needsWhiteBalanceCorrection = whiteBalance.isTooWarm || whiteBalance.isTooCool

            val recommendedProfile = when {
                isPortrait && !isLowLight -> ColorProfile.PORTRAIT
                isLowLight -> ColorProfile.NATURAL
                contrast > 0.7f && !isPortrait -> ColorProfile.CINEMATIC
                hasWashedColors -> ColorProfile.VIVID
                else -> ColorProfile.NATURAL
            }

            // STEP 9 - Geometric & Forensics Classification
            val srcW = bitmap.width
            val srcH = bitmap.height
            val megapixels = (srcW * srcH) / 1_000_000f
            val aspectRatio = srcW.toFloat() / srcH.toFloat().coerceAtLeast(1f)
            val maxDim = max(srcW, srcH)
            val resolutionCategory = when {
                maxDim < 480 -> ResolutionCategory.TINY
                maxDim < 1080 -> ResolutionCategory.SD
                maxDim < 2160 -> ResolutionCategory.HD
                else -> ResolutionCategory.UHD
            }

            val faceScaleCategory = if (faceCount > 0 && rawAvgFaceWidth > 0.0) {
                when {
                    rawAvgFaceWidth < 60.0 -> FaceScaleCategory.SMALL
                    rawAvgFaceWidth < 160.0 -> FaceScaleCategory.MEDIUM
                    else -> FaceScaleCategory.LARGE
                }
            } else {
                FaceScaleCategory.NONE
            }

            val blurScore = (1.0f - sharpness).coerceIn(0f, 1f)
            val qualityScore = ((sharpness * 0.35f) + ((1.0f - noiseLevel) * 0.35f) + (contrast * 0.30f)).coerceIn(0f, 1f)

            // STEP 10 - Formulate Rule-Based Recommendations
            val recommendedStages = mutableListOf<String>()
            val reasons = mutableListOf<String>()

            if (isLowLight || hasShadowClipping) {
                recommendedStages.add("LOW_LIGHT_ADJUST")
                reasons.add("Low brightness ($brightness) or shadow clipping detected")
            }
            if (hasCompressionArtifacts) {
                recommendedStages.add("JPEG_DEBLOCK")
                reasons.add("8x8 compression blocking artifacts detected")
            } else if (isHighNoise) {
                recommendedStages.add("PRE_DENOISE")
                reasons.add("High sensor noise ($noiseLevel) detected")
            }
            if (maxDim < 1080) {
                recommendedStages.add("STAGE_A_UPSCALE")
                reasons.add("Sub-1080p resolution ($srcW x $srcH) benefits from 4x super-resolution")
            }
            if (faceCount > 0) {
                recommendedStages.add("STAGE_B_FACE_RESTORE")
                reasons.add("$faceCount face(s) detected with scale=$faceScaleCategory")
            }
            if (needsWhiteBalanceCorrection || hasWashedColors) {
                recommendedStages.add("COLOR_CORRECTION")
                reasons.add("Color temperature imbalance (${whiteBalance.colorTemperature}K) or low saturation")
            }
            if (isSoft && !isHighNoise) {
                recommendedStages.add("SMART_SHARPEN")
                reasons.add("Soft edges detected (sharpness=$sharpness)")
            }
            if (recommendedStages.isEmpty()) {
                recommendedStages.add("COLOR_CORRECTION")
                reasons.add("Balanced standard enhancement")
            }
            val recommendationReason = reasons.joinToString("; ")

            android.util.Log.d("SceneAnalyzer", "Analysis completed in ${System.currentTimeMillis() - analysisStart}ms | tier=${profile.tierLabel}")
            SceneAnalysis(
                brightness = brightness,
                contrast = contrast,
                sharpness = sharpness,
                noiseLevel = noiseLevel,
                dynamicRange = dynamicRange,
                saturation = saturation,
                isLowLight = isLowLight,
                isBacklit = isBacklit,
                isPortrait = isPortrait,
                isHighNoise = isHighNoise,
                isSoft = isSoft,
                hasWashedColors = hasWashedColors,
                hasCompressionArtifacts = hasCompressionArtifacts,
                hasShadowClipping = hasShadowClipping,
                hasHighlightClipping = hasHighlightClipping,
                faceCount = faceCount,
                faceRegions = faceRegions,
                textureScore = textureScore,
                recommendedProfile = recommendedProfile,
                skinAreaRatio = finalSkinAreaRatio,
                isSkinHeavy = isSkinHeavy,
                whiteBalance = whiteBalance,
                needsWhiteBalanceCorrection = needsWhiteBalanceCorrection,
                resolutionCategory = resolutionCategory,
                aspectRatio = aspectRatio,
                megapixels = megapixels,
                faceScaleCategory = faceScaleCategory,
                blurScore = blurScore,
                qualityScore = qualityScore,
                recommendedStages = recommendedStages,
                recommendationReason = recommendationReason,
                faceDetectionFailed = faceDetectionFailed
            )
        } finally {
            mat.release()
            lab.release()
            lChannel.release()
            aChannel.release()
            bChannel.release()
            shadowMat.release()
            highlightMat.release()
            channels.forEach { it.release() }
            gray.release()
            laplacian.release()
            blurred.release()
            diff.release()
            hsv.release()
            hsvChannels.forEach { it.release() }
            mean.release()
            stddev.release()
        }
    }
}
