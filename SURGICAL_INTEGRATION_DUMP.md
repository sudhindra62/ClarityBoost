### LocalImageEnhancer.kt
`app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt`
```kotlin
package com.clarityboost.app.data.enhancement

import androidx.core.os.bundleOf
import com.google.firebase.analytics.FirebaseAnalytics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.clarityboost.app.ai.OrtUpscaler
import com.clarityboost.app.ai.OrtFaceRestorer
import com.clarityboost.app.domain.model.EnhancementType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

fun android.graphics.Rect.toOpenCvRect(maxCols: Int = Int.MAX_VALUE, maxRows: Int = Int.MAX_VALUE): org.opencv.core.Rect {
    val clampedLeft = left.coerceIn(0, (maxCols - 1).coerceAtLeast(0))
    val clampedTop = top.coerceIn(0, (maxRows - 1).coerceAtLeast(0))
    val clampedWidth = width().coerceIn(1, (maxCols - clampedLeft).coerceAtLeast(1))
    val clampedHeight = height().coerceIn(1, (maxRows - clampedTop).coerceAtLeast(1))
    return org.opencv.core.Rect(clampedLeft, clampedTop, clampedWidth, clampedHeight)
}

/**
 * Main Image Enhancement Pipeline for ClarityBoost Phase 8.
 * Orchestrates Scene Analysis, Laplacian Pyramid Enhancement, Frequency Separation,
 * Edge-Preserving Guided Filtering, Adaptive Unsharp Masking, CLAHE Dynamic Range,
 * Face Restoration, and Color Grading.
 */

@Singleton
class LocalImageEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sceneAnalyzer: SceneAnalyzer,
    private val algorithms: EnhancementAlgorithms,
    private val ortUpscaler: OrtUpscaler,
    private val ortFaceRestorer: OrtFaceRestorer,
    private val throttler: ProcessingThrottler,
    private val qualitySelector: EnhancementQualitySelector,
    private val deviceCapabilityManager: DeviceCapabilityManager
) {
    suspend fun enhance(inputUri: Uri, type: EnhancementType, jobId: String): Result<File> {
        return withContext(Dispatchers.Default) {
            ortUpscaler.initialize()
            ortFaceRestorer.initialize()
            runCatching {
                throttler.waitIfTooHot()
                val config = qualitySelector.selectConfig()
                val profile = deviceCapabilityManager.getProfile()
                FirebaseAnalytics.getInstance(context).logEvent("processing_quality_tier", bundleOf("tier" to config.description))
                val startTime = System.currentTimeMillis()

                val maxPixels = profile.imageResolutionLimit * profile.imageResolutionLimit
                val maxMegapixels = (maxPixels / 1_000_000).coerceAtLeast(4)
                val bitmap = loadBitmapSafe(inputUri, maxMegapixels) ?: throw IOException("Cannot decode image from $inputUri")

                // Analyze scene with MLKit & OpenCV
                val analysis = sceneAnalyzer.analyze(bitmap)

                // Route to appropriate enhancement pipeline
                val enhanced = when (type) {
                    EnhancementType.AUTO -> autoEnhance(bitmap, analysis, config, profile)
                    EnhancementType.UPSCALE, EnhancementType.UPSCALE_4X -> upscaleEnhance(bitmap, analysis, config, profile)
                    EnhancementType.SHARPEN -> sharpenEnhance(bitmap, analysis, config, profile)
                    EnhancementType.DENOISE, EnhancementType.REMOVE_NOISE -> denoiseEnhance(bitmap, analysis, config, profile)
                    EnhancementType.LOW_LIGHT -> lowLightEnhance(bitmap, analysis, config, profile)
                    EnhancementType.FACE_RESTORE, EnhancementType.RESTORE_FACE -> faceEnhance(bitmap, analysis, config, profile)
                    EnhancementType.COLORIZE -> colorizeEnhance(bitmap, analysis, config, profile)
                    else -> autoEnhance(bitmap, analysis, config, profile)
                }

                // Save result to cache
                val outputFile = saveToCache(enhanced, jobId)

                bitmap.recycle()
                enhanced.recycle()

                outputFile
            }
        }
    }

    /**
     * Flagship 10-step enhancement pipeline producing dramatic yet natural quality improvement.
     */
    private suspend fun autoEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        var mat = Mat()
        val mat8bit = Mat()
        val resultBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)

        try {
            // Step 1 — Convert to Mat & work in RGB Float32 precision
            Utils.bitmapToMat(bitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            } else if (mat.channels() == 1) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_GRAY2RGB)
            }

            // Step 2 — Conditional Denoising (guided filter & fastNlMeans)
            if (analysis.isHighNoise || analysis.hasCompressionArtifacts) {
                val denoisedGuided = if (config.useGuidedFilter) EnhancementAlgorithms.guidedFilter(mat, mat, radius = config.guidedFilterRadius, epsilon = 0.02) else mat.clone()
                mat.release()
                mat = denoisedGuided

                if (analysis.hasCompressionArtifacts) {
                    val matNl = Mat()
                    Photo.fastNlMeansDenoisingColored(mat, matNl, 6f, 6f, 7, 21)
                    mat.release()
                    mat = matNl
                }
            }

            // Step 3 — Tone and Exposure Correction (CLAHE & Gamma)
            if (analysis.hasShadowClipping || analysis.hasHighlightClipping || profile.useAdvancedToneMapping) {
                if (analysis.isLowLight) {
                    val claheMat = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 3.0, tileSize = 8)
                    val gammaMat = applyGamma(claheMat, gamma = 0.72f)
                    claheMat.release()
                    mat.release()
                    mat = gammaMat
                } else if (analysis.isBacklit) {
                    val claheMat = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 4.0, tileSize = 6)
                    mat.release()
                    mat = claheMat
                } else {
                    val claheMat = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 2.0, tileSize = 10)
                    mat.release()
                    mat = claheMat
                }
            }

            if (analysis.needsWhiteBalanceCorrection) {
                val wbMat = EnhancementAlgorithms.applyWhiteBalanceCorrection(mat, analysis.whiteBalance)
                mat.release()
                mat = wbMat
            }

            // Tone mapping — recover highlights and lift shadows
            val shadowLift = if (analysis.hasShadowClipping) 0.12f else 0.06f
            val highlightRecovery = if (analysis.hasHighlightClipping) 0.18f else 0.08f
            val toneMappedMat = EnhancementAlgorithms.applyToneMapping(mat, shadowLift, highlightRecovery, contrast = 1.08f)
            mat.release()
            mat = toneMappedMat

            // Step 4 — Frequency Separation and Texture Enhancement
            val blurRadius = if (analysis.isPortrait) 7 else 9
            val layers = EnhancementAlgorithms.frequencySeparate(mat, blurRadius)

            // Enhance low frequency with guided filter
            val enhancedLow = EnhancementAlgorithms.guidedFilter(layers.lowFreq, layers.lowFreq, radius = 8, epsilon = 0.01)

            val highStrength = when {
                analysis.isSoft && analysis.isPortrait -> 1.45f
                analysis.isSoft -> 1.5f
                analysis.isHighNoise -> 1.1f
                else -> 1.3f
            }

            val mergedFreq = EnhancementAlgorithms.frequencyMerge(
                EnhancementAlgorithms.FrequencyLayers(enhancedLow, layers.highFreq),
                lowStrength = 1.0f,
                highStrength = highStrength
            )

            layers.lowFreq.release()
            layers.highFreq.release()
            enhancedLow.release()
            mat.release()
            mat = mergedFreq

            // Step 5 — Laplacian Pyramid Enhancement (Core Resolution Recovery)
            val pyramidStrength = when {
                analysis.isSoft && !analysis.isHighNoise -> 1.5f
                analysis.isHighNoise -> 1.1f
                else -> 1.3f
            }
            val pyramidEnhanced = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = config.pyramidLevels, enhanceStrength = pyramidStrength)
            mat.release()
            mat = pyramidEnhanced

            // Explicit texture recovery — fabric, hair, skin micro-details
            val texturedMat = if (config.textureRecovery) EnhancementAlgorithms.recoverTexture(mat, analysis.textureScore, analysis.isPortrait, profile.textureRecoveryStrength) else mat.clone()
            mat.release()
            mat = texturedMat

            // Step 6 — Local Contrast (Micro-Contrast & Depth Perception)
            val lcStrength = if (analysis.isPortrait) 0.20f else 0.28f
            val lcEnhanced = EnhancementAlgorithms.localContrastEnhancement(mat, kernelSize = 13, strength = lcStrength)
            mat.release()
            mat = lcEnhanced

            // Step 7 — Adaptive Unsharp Mask (Edge-Aware, Halo-Free Sharpening)
            val sharpStrength = when {
                analysis.isSoft && analysis.isPortrait -> 1.4f
                analysis.isSoft -> 1.6f
                analysis.isHighNoise -> 0.8f
                else -> 1.2f
            }
            val sharpEnhanced = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.2, strength = sharpStrength, threshold = 4)
            mat.release()
            mat = sharpEnhanced

            // Step 8 — Color Science Profile
            val colorEnhanced = EnhancementAlgorithms.applyColorProfile(mat, analysis.recommendedProfile)
            mat.release()
            mat = colorEnhanced

            // Step 9 — Portrait Face Preservation Pass
            if (analysis.isPortrait && analysis.faceRegions.isNotEmpty()) {
                for (faceRect in analysis.faceRegions) {
                    val clampedLeft = faceRect.left.coerceIn(0, mat.cols() - 1)
                    val clampedTop = faceRect.top.coerceIn(0, mat.rows() - 1)
                    val clampedWidth = faceRect.width().coerceIn(1, mat.cols() - clampedLeft)
                    val clampedHeight = faceRect.height().coerceIn(1, mat.rows() - clampedTop)

                    if (clampedWidth > 4 && clampedHeight > 4) {
                        val rect = org.opencv.core.Rect(clampedLeft, clampedTop, clampedWidth, clampedHeight)
                        val faceMat = mat.submat(rect)
                        val smoothFace = Mat()

                        // Gentle bilateral filter: preserves facial contours and features while smoothing skin noise
                        Imgproc.bilateralFilter(faceMat, smoothFace, 9, 40.0, 40.0)

                        // Blend: 65% bilateral smoothing + 35% original texture
                        Core.addWeighted(smoothFace, 0.65, faceMat, 0.35, 0.0, faceMat)

                        smoothFace.release()
                        faceMat.release()
                    }
                }
                // ADD: Eye clarity enhancement — most noticeable portrait improvement
                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                mat.release()
                mat = eyeEnhancedMat
            }

            // Step 10 — Final Normalization & Bitmap Conversion
            Core.normalize(mat, mat, 0.0, 255.0, Core.NORM_MINMAX)
            mat.convertTo(mat8bit, CvType.CV_8UC3)
            Utils.matToBitmap(mat8bit, resultBitmap)

            return resultBitmap
        } finally {
            mat.release()
            mat8bit.release()
        }
    }

    /**
     * Super-resolution upscale pipeline using autoEnhance + ESRGAN-Lite / Lanczos4.
     */
    private suspend fun upscaleEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        val autoEnhanced = autoEnhance(bitmap, analysis, config, profile)
        
        if (!config.useTfLite) {
            val mat = Mat()
            Utils.bitmapToMat(autoEnhanced, mat)
            val upscaled = Mat()
            Imgproc.resize(mat, upscaled, org.opencv.core.Size(mat.cols() * 2.0, mat.rows() * 2.0), 0.0, 0.0, Imgproc.INTER_CUBIC)
            val result = Bitmap.createBitmap(upscaled.cols(), upscaled.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(upscaled, result)
            mat.release()
            upscaled.release()
            autoEnhanced.recycle()
            return result
        }
        
        val upscaledBitmap = ortUpscaler.upscale(autoEnhanced)
        if (upscaledBitmap != null) {
            return upscaledBitmap
        } else {
            android.util.Log.e("LocalImageEnhancer", "AI Super Resolution: FAILED - Falling back to OpenCV Lanczos4")
            val mat = Mat()
            Utils.bitmapToMat(autoEnhanced, mat)
            val upscaled = Mat()
            Imgproc.resize(mat, upscaled, org.opencv.core.Size(mat.cols() * 2.0, mat.rows() * 2.0), 0.0, 0.0, Imgproc.INTER_CUBIC)
            val result = Bitmap.createBitmap(upscaled.cols(), upscaled.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(upscaled, result)
            mat.release()
            upscaled.release()
            return result
        }
    }

    /**
     * Dedicated detail recovery and aggressive unsharp pipeline.
     */
    private suspend fun sharpenEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(bitmap, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            // Tone correction
            var temp = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 2.0, tileSize = 8)
            mat.release()
            mat = temp

            // Frequency separation with high boost (1.6f)
            val layers = EnhancementAlgorithms.frequencySeparate(mat, blurRadius = 9)
            temp = EnhancementAlgorithms.frequencyMerge(layers, lowStrength = 1.0f, highStrength = 1.6f)
            layers.lowFreq.release()
            layers.highFreq.release()
            mat.release()
            mat = temp

            // Laplacian pyramid with strength 1.6f
            temp = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = profile.laplacianLevels, enhanceStrength = profile.sharpenStrength)
            mat.release()
            mat = temp

            // Adaptive unsharp mask with strength 1.8f, sigma 1.0
            temp = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.0, strength = 1.8f, threshold = 3)
            mat.release()
            mat = temp

            // Local contrast with strength 0.35f
            temp = EnhancementAlgorithms.localContrastEnhancement(mat, kernelSize = 15, strength = 0.35f)
            mat.release()
            mat = temp

            // Color profile VIVID
            temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.VIVID)
            mat.release()
            mat = temp

            Utils.matToBitmap(mat, resultBitmap)
            return resultBitmap
        } finally {
            mat.release()
        }
    }

    /**
     * Noise reduction pipeline using guided filtering and Non-Local Means.
     */
    private suspend fun denoiseEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(bitmap, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            // Edge-preserving guided filter denoising
            var temp = EnhancementAlgorithms.guidedFilter(mat, mat, radius = 16, epsilon = 0.1)
            mat.release()
            mat = temp

            // Non-local means colored denoising
            val denoised = Mat()
            Photo.fastNlMeansDenoisingColored(mat, denoised, 8f, 8f, 7, 21)
            mat.release()
            mat = denoised

            // Gentle frequency separation (highStrength = 1.15f)
            val layers = EnhancementAlgorithms.frequencySeparate(mat, blurRadius = 9)
            temp = EnhancementAlgorithms.frequencyMerge(layers, lowStrength = 1.0f, highStrength = 1.15f)
            layers.lowFreq.release()
            layers.highFreq.release()
            mat.release()
            mat = temp

            // Gentle Laplacian pyramid (strength = 1.2f)
            temp = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = profile.laplacianLevels, enhanceStrength = profile.sharpenStrength)
            mat.release()
            mat = temp

            // Gentle adaptive unsharp (strength = 0.9f)
            temp = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.5, strength = 0.9f, threshold = 4)
            mat.release()
            mat = temp

            // Color profile NATURAL
            temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.NATURAL)
            mat.release()
            mat = temp

            Utils.matToBitmap(mat, resultBitmap)
            return resultBitmap
        } finally {
            mat.release()
        }
    }

    /**
     * Shadow and underexposure restoration pipeline.
     */
    private suspend fun lowLightEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(bitmap, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            // CLAHE with high clip limit
            var temp = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 4.0, tileSize = 6)
            mat.release()
            mat = temp

            // Gamma correction: gamma = 0.65f
            temp = applyGamma(mat, 0.65f)
            mat.release()
            mat = temp

            // Clean noise introduced by brightening
            temp = EnhancementAlgorithms.guidedFilter(mat, mat, radius = 12, epsilon = 0.05)
            mat.release()
            mat = temp

            // Frequency separation
            val layers = EnhancementAlgorithms.frequencySeparate(mat, blurRadius = 9)
            temp = EnhancementAlgorithms.frequencyMerge(layers, lowStrength = 1.0f, highStrength = 1.2f)
            layers.lowFreq.release()
            layers.highFreq.release()
            mat.release()
            mat = temp

            // Local contrast
            temp = EnhancementAlgorithms.localContrastEnhancement(mat, kernelSize = 15, strength = 0.35f)
            mat.release()
            mat = temp

            // Warm color grade: slight orange lift in shadows via LUT (R+8 below midtone)
            val shadowLut = Mat(1, 256, CvType.CV_8UC1)
            val shadowData = ByteArray(256)
            for (i in 0..255) {
                shadowData[i] = if (i < 128) min(255, i + 8).toByte() else i.toByte()
            }
            shadowLut.put(0, 0, shadowData)
            val channels = ArrayList<Mat>()
            Core.split(mat, channels)
            Core.LUT(channels[0], shadowLut, channels[0])
            Core.merge(channels, mat)
            shadowLut.release()
            channels.forEach { it.release() }

            // Adaptive unsharp mask
            temp = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.5, strength = 1.3f, threshold = 3)
            mat.release()
            mat = temp

            // Color Profile NATURAL
            temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.NATURAL)
            mat.release()
            mat = temp

            Utils.matToBitmap(mat, resultBitmap)
            return resultBitmap
        } finally {
            mat.release()
        }
    }

    /**
     * Portrait face restoration and skin texture refinement pipeline.
     */
    private suspend fun faceEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        val autoEnhanced = autoEnhance(bitmap, analysis, config, profile)
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(autoEnhanced.width, autoEnhanced.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(autoEnhanced, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            for (faceRect in analysis.faceRegions) {
                val clampedLeft = faceRect.left.coerceIn(0, mat.cols() - 1)
                val clampedTop = faceRect.top.coerceIn(0, mat.rows() - 1)
                val clampedWidth = faceRect.width().coerceIn(1, mat.cols() - clampedLeft)
                val clampedHeight = faceRect.height().coerceIn(1, mat.rows() - clampedTop)

                if (clampedWidth > 10 && clampedHeight > 10) {
                    val rect = org.opencv.core.Rect(clampedLeft, clampedTop, clampedWidth, clampedHeight)
                    val faceMat = mat.submat(rect)

                    // Frequency separation on face region
                    val layers = EnhancementAlgorithms.frequencySeparate(faceMat, blurRadius = 9)

                    // Low frequency: bilateral filter (smooth skin)
                    val smoothLow = Mat()
                    Imgproc.bilateralFilter(layers.lowFreq, smoothLow, 7, 25.0, 50.0)

                    // High frequency: boost texture (pores, hair, lashes)
                    val highBoost = Mat()
                    Core.multiply(layers.highFreq, Scalar(1.4, 1.4, 1.4), highBoost)

                    val merged = EnhancementAlgorithms.frequencyMerge(
                        EnhancementAlgorithms.FrequencyLayers(smoothLow, highBoost),
                        lowStrength = 1.0f,
                        highStrength = 1.6f
                    )

                    // Blend: 75% enhanced + 25% original
                    Core.addWeighted(faceMat, 0.70, merged, 0.30, 0.0, faceMat)

                    // Eye region (top 30% of face): extra sharpening pass
                    val eyeHeight = max(1, (rect.height * 0.3).toInt())
                    val eyeRect = org.opencv.core.Rect(0, 0, rect.width, eyeHeight)
                    val eyeMat = faceMat.submat(eyeRect)
                    val sharpEye = EnhancementAlgorithms.adaptiveUnsharpMask(eyeMat, sigma = 1.5, strength = 1.5f, threshold = 3)
                    sharpEye.copyTo(eyeMat)

                    smoothLow.release()
                    highBoost.release()
                    merged.release()
                    layers.lowFreq.release()
                    layers.highFreq.release()
                    sharpEye.release()
                    eyeMat.release()
                    faceMat.release()
                }
            }
            if (analysis.faceRegions.isNotEmpty()) {
                if (profile.useEyeEnhancement) {
                    val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)
                    mat.release()
                    mat = eyeEnhancedMat
                }
            }

            val temp = EnhancementAlgorithms.applyColorProfile(mat, ColorProfile.PORTRAIT)
            mat.release()
            mat = temp

            Utils.matToBitmap(mat, resultBitmap)
            return resultBitmap
        } finally {
            mat.release()
            autoEnhanced.recycle()
        }
    }

    /**
     * Grayscale / vintage photo colorization and tone balancing pipeline.
     */
    private suspend fun colorizeEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(bitmap, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            val gray = Mat()
            Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)

            val sepia = Mat()
            val rgbChannels = ArrayList<Mat>()

            val rLut = Mat(1, 256, CvType.CV_8UC1)
            val gLut = Mat(1, 256, CvType.CV_8UC1)
            val bLut = Mat(1, 256, CvType.CV_8UC1)
            val rData = ByteArray(256)
            val gData = ByteArray(256)
            val bData = ByteArray(256)

            for (i in 0..255) {
                rData[i] = min(255, (i * 1.08).toInt()).toByte()
                gData[i] = min(255, (i * 0.87).toInt()).toByte()
                bData[i] = min(255, (i * 0.68).toInt()).toByte()
            }
            rLut.put(0, 0, rData)
            gLut.put(0, 0, gData)
            bLut.put(0, 0, bData)

            val r = Mat()
            val g = Mat()
            val b = Mat()
            Core.LUT(gray, rLut, r)
            Core.LUT(gray, gLut, g)
            Core.LUT(gray, bLut, b)

            rgbChannels.add(r)
            rgbChannels.add(g)
            rgbChannels.add(b)
            Core.merge(rgbChannels, sepia)

            // Blend sepia 80% + original/warm tone 20%
            Core.addWeighted(sepia, 0.8, mat, 0.2, 0.0, mat)

            // Micro-contrast boost
            var temp = EnhancementAlgorithms.localContrastEnhancement(mat, kernelSize = 15, strength = 0.35f)
            mat.release()
            mat = temp

            // Gentle unsharp mask
            temp = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.5, strength = 1.2f, threshold = 3)
            mat.release()
            mat = temp

            Utils.matToBitmap(mat, resultBitmap)

            gray.release()
            sepia.release()
            rLut.release()
            gLut.release()
            bLut.release()
            r.release()
            g.release()
            b.release()
            rgbChannels.forEach { it.release() }

            return resultBitmap
        } finally {
            mat.release()
        }
    }

    /**
     * Memory-safe bitmap loading with bounds measurement and persistable URI permissions.
     */
    private fun loadBitmapSafe(uri: Uri, maxMegapixels: Int = 10): Bitmap? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Ignore SecurityException if URI is transient or non-persistable
            }

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }

            // Cap at 10 megapixels to avoid out-of-memory on large mobile camera files
            val maxPixels = maxMegapixels * 1_000_000
            var sampleSize = 1
            while ((options.outWidth / sampleSize) * (options.outHeight / sampleSize) > maxPixels) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Saves the processed bitmap into the application cache directory.
     */
    private fun saveToCache(bitmap: Bitmap, jobId: String): File {
        val dir = File(context.cacheDir, "enhanced")
        if (!dir.exists()) dir.mkdirs()

        val file = File(dir, "$jobId.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        return file
    }

    /**
     * LUT-based Gamma correction.
     */
    private fun applyGamma(mat: Mat, gamma: Float): Mat {
        val lut = Mat(1, 256, CvType.CV_8UC1)
        val lutData = ByteArray(256)
        for (i in 0..255) {
            lutData[i] = min(255, (255.0 * (i / 255.0).pow(gamma.toDouble())).toInt()).toByte()
        }
        lut.put(0, 0, lutData)
        val result = Mat()
        Core.LUT(mat, lut, result)
        lut.release()
        return result
    }

    private fun enhanceEyeClarity(mat: Mat, faceRegions: List<android.graphics.Rect>): Mat {
        if (faceRegions.isEmpty()) return mat
        val result = mat.clone()
        for (faceRect in faceRegions) {
            val eyeTop = faceRect.top + (faceRect.height() * 0.15).toInt()
            val eyeBottom = faceRect.top + (faceRect.height() * 0.50).toInt()
            val eyeLeft = faceRect.left + (faceRect.width() * 0.05).toInt()
            val eyeRight = faceRect.right - (faceRect.width() * 0.05).toInt()
            if (eyeTop >= eyeBottom || eyeLeft >= eyeRight) continue
            if (eyeTop < 0 || eyeLeft < 0 || eyeBottom > mat.rows() || eyeRight > mat.cols()) continue
            val eyeRegionRect = org.opencv.core.Rect(
                eyeLeft, eyeTop,
                eyeRight - eyeLeft,
                eyeBottom - eyeTop
            )
            val eyeMat = result.submat(eyeRegionRect)
            val enhancedEyes = Mat()
            Imgproc.bilateralFilter(eyeMat, enhancedEyes, 5, 20.0, 20.0)
            val blurred = Mat()
            Imgproc.GaussianBlur(enhancedEyes, blurred, Size(0.0, 0.0), 0.8)
            val diff = Mat()
            Core.subtract(enhancedEyes, blurred, diff)
            Core.addWeighted(enhancedEyes, 1.0, diff, 1.8, 0.0, enhancedEyes)
            val lChannel = Mat()
            val eyeLab = Mat()
            Imgproc.cvtColor(enhancedEyes, eyeLab, Imgproc.COLOR_RGB2Lab)
            val eyeChannels = ArrayList<Mat>()
            Core.split(eyeLab, eyeChannels)
            val clahe = Imgproc.createCLAHE(2.5, Size(4.0, 4.0))
            clahe.apply(eyeChannels[0], lChannel)
            eyeChannels[0] = lChannel
            Core.merge(eyeChannels, eyeLab)
            Imgproc.cvtColor(eyeLab, enhancedEyes, Imgproc.COLOR_Lab2RGB)
            Core.addWeighted(enhancedEyes, 0.80, eyeMat, 0.20, 0.0, eyeMat)
            enhancedEyes.release(); blurred.release(); diff.release()
            eyeLab.release(); eyeChannels.forEach { it.release() }
        }
        return result
    }
}

```

### EnhancementAlgorithms.kt
`app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt`
```kotlin
package com.clarityboost.app.data.enhancement

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min

/**
 * Core Enhancement Algorithm Library for ClarityBoost Phase 8.
 * Provides Laplacian Pyramid Enhancement, Frequency Separation, Guided Filtering,
 * Adaptive Unsharp Masking, Local Contrast Enhancement, CLAHE Tone Mapping,
 * and LUT-based Color Science Profiles.
 */
object EnhancementAlgorithms {

    // =========================================================================
    // ALGORITHM 1 — Laplacian Pyramid Enhancement (Premium Resolution Recovery)
    // =========================================================================
    fun laplacianPyramidEnhance(mat: Mat, levels: Int = 4, enhanceStrength: Float = 1.2f): Mat {
        val actualLevels = if (mat.total() * mat.elemSize() > 40_000_000) 3 else levels
        val gaussianPyramid = mutableListOf<Mat>()
        val laplacianPyramid = mutableListOf<Mat>()
        val matFloat = Mat()
        var reconstructed: Mat = Mat()
        val result = Mat()

        try {
            mat.convertTo(matFloat, CvType.CV_32F)
            gaussianPyramid.add(matFloat.clone())

            // 1. Build Gaussian pyramid
            for (i in 1..actualLevels) {
                val down = Mat()
                Imgproc.pyrDown(gaussianPyramid[i - 1], down)
                gaussianPyramid.add(down)
            }

            // 2. Build Laplacian pyramid (fine to coarse detail layers)
            for (i in 0 until actualLevels) {
                val up = Mat()
                Imgproc.pyrUp(gaussianPyramid[i + 1], up, gaussianPyramid[i].size())
                val laplacian = Mat()
                Core.subtract(gaussianPyramid[i], up, laplacian)
                laplacianPyramid.add(laplacian)
                up.release()
            }

            // 3. Enhance each Laplacian level — fine levels boosted more, coarse levels less
            for (i in 0 until actualLevels) {
                val levelStrength = enhanceStrength * (1.0f - i * 0.15f)
                Core.multiply(
                    laplacianPyramid[i],
                    Scalar(levelStrength.toDouble(), levelStrength.toDouble(), levelStrength.toDouble()),
                    laplacianPyramid[i]
                )
            }

            // 4. Reconstruct from enhanced pyramid
            reconstructed = gaussianPyramid[actualLevels].clone()
            for (i in actualLevels - 1 downTo 0) {
                val up = Mat()
                Imgproc.pyrUp(reconstructed, up, gaussianPyramid[i].size())
                val newReconstructed = Mat()
                Core.add(up, laplacianPyramid[i], newReconstructed)
                reconstructed.release()
                reconstructed = newReconstructed
                up.release()
            }

            // 5. Clamp to valid 8-bit range [0, 255]
            reconstructed.convertTo(result, CvType.CV_8U)
            return result.clone()
        } finally {
            matFloat.release()
            gaussianPyramid.forEach { it.release() }
            laplacianPyramid.forEach { it.release() }
            reconstructed.release()
            result.release()
        }
    }

    // =========================================================================
    // ALGORITHM 2 — Frequency Separation (Skin & Texture Enhancement)
    // =========================================================================
    data class FrequencyLayers(val lowFreq: Mat, val highFreq: Mat)

    fun frequencySeparate(mat: Mat, blurRadius: Int = 9): FrequencyLayers {
        val lowFreq = Mat()
        val highFreq = Mat()
        val matF = Mat()
        val lowF = Mat()
        val highF = Mat()

        try {
            val effectiveRadius = if (blurRadius % 2 == 0) blurRadius + 1 else blurRadius
            // Low frequency = blurred version (color, tone, general shapes)
            Imgproc.GaussianBlur(mat, lowFreq, Size(effectiveRadius.toDouble(), effectiveRadius.toDouble()), 0.0)

            // High frequency = original - lowFreq (texture, pores, fine detail) + 128 offset
            mat.convertTo(matF, CvType.CV_32F)
            lowFreq.convertTo(lowF, CvType.CV_32F)
            Core.subtract(matF, lowF, highF)
            Core.add(highF, Scalar(128.0, 128.0, 128.0), highF)
            highF.convertTo(highFreq, CvType.CV_8U)

            return FrequencyLayers(lowFreq.clone(), highFreq.clone())
        } finally {
            lowFreq.release()
            highFreq.release()
            matF.release()
            lowF.release()
            highF.release()
        }
    }

    fun frequencyMerge(layers: FrequencyLayers, lowStrength: Float = 1.0f, highStrength: Float = 1.3f): Mat {
        val lowF = Mat()
        val highF = Mat()
        val enhancedHigh = Mat()
        val resultF = Mat()
        val result = Mat()

        try {
            layers.lowFreq.convertTo(lowF, CvType.CV_32F)
            layers.highFreq.convertTo(highF, CvType.CV_32F)

            // Scale high frequency: subtract 128, multiply by strength
            Core.subtract(highF, Scalar(128.0, 128.0, 128.0), enhancedHigh)
            Core.multiply(
                enhancedHigh,
                Scalar(highStrength.toDouble(), highStrength.toDouble(), highStrength.toDouble()),
                enhancedHigh
            )

            // Optional low frequency scaling
            if (lowStrength != 1.0f) {
                Core.multiply(lowF, Scalar(lowStrength.toDouble(), lowStrength.toDouble(), lowStrength.toDouble()), lowF)
            }

            // Recombine low + enhanced high
            Core.add(lowF, enhancedHigh, resultF)
            resultF.convertTo(result, CvType.CV_8U)
            return result.clone()
        } finally {
            lowF.release()
            highF.release()
            enhancedHigh.release()
            resultF.release()
            result.release()
        }
    }

    // =========================================================================
    // ALGORITHM 3 — Guided Filtering (Edge-Preserving Smoothing)
    // =========================================================================
    fun guidedFilter(src: Mat, guide: Mat = src, radius: Int = 8, epsilon: Double = 0.01): Mat {
        val srcChannels = ArrayList<Mat>()
        val guideChannels = ArrayList<Mat>()
        val outChannels = ArrayList<Mat>()
        val result = Mat()

        try {
            Core.split(src, srcChannels)
            Core.split(guide, guideChannels)

            val numChannels = srcChannels.size
            val filterSize = Size((2 * radius + 1).toDouble(), (2 * radius + 1).toDouble())

            for (c in 0 until numChannels) {
                val srcCh = srcChannels[c]
                val guideCh = if (guideChannels.size > c) guideChannels[c] else guideChannels[0]

                val I = Mat()
                val P = Mat()
                val meanI = Mat()
                val meanP = Mat()
                val meanIP = Mat()
                val meanII = Mat()
                val covIP = Mat()
                val varI = Mat()
                val a = Mat()
                val b = Mat()
                val meanA = Mat()
                val meanB = Mat()
                val q = Mat()
                val temp = Mat()
                val outCh = Mat()

                try {
                    guideCh.convertTo(I, CvType.CV_32F, 1.0 / 255.0)
                    srcCh.convertTo(P, CvType.CV_32F, 1.0 / 255.0)

                    // mean_I = boxFilter(I)
                    Imgproc.boxFilter(I, meanI, CvType.CV_32F, filterSize)
                    // mean_p = boxFilter(p)
                    Imgproc.boxFilter(P, meanP, CvType.CV_32F, filterSize)

                    // mean_Ip = boxFilter(I .* p)
                    Core.multiply(I, P, temp)
                    Imgproc.boxFilter(temp, meanIP, CvType.CV_32F, filterSize)

                    // mean_II = boxFilter(I .* I)
                    Core.multiply(I, I, temp)
                    Imgproc.boxFilter(temp, meanII, CvType.CV_32F, filterSize)

                    // cov_Ip = mean_Ip - mean_I .* mean_p
                    Core.multiply(meanI, meanP, temp)
                    Core.subtract(meanIP, temp, covIP)

                    // var_I = mean_II - mean_I .* mean_I
                    Core.multiply(meanI, meanI, temp)
                    Core.subtract(meanII, temp, varI)

                    // a = cov_Ip ./ (var_I + epsilon)
                    Core.add(varI, Scalar(epsilon), temp)
                    Core.divide(covIP, temp, a)

                    // b = mean_p - a .* mean_I
                    Core.multiply(a, meanI, temp)
                    Core.subtract(meanP, temp, b)

                    // mean_a = boxFilter(a)
                    Imgproc.boxFilter(a, meanA, CvType.CV_32F, filterSize)
                    // mean_b = boxFilter(b)
                    Imgproc.boxFilter(b, meanB, CvType.CV_32F, filterSize)

                    // q = mean_a .* I + mean_b
                    Core.multiply(meanA, I, temp)
                    Core.add(temp, meanB, q)

                    q.convertTo(outCh, CvType.CV_8U, 255.0)
                    outChannels.add(outCh.clone())
                } finally {
                    I.release()
                    P.release()
                    meanI.release()
                    meanP.release()
                    meanIP.release()
                    meanII.release()
                    covIP.release()
                    varI.release()
                    a.release()
                    b.release()
                    meanA.release()
                    meanB.release()
                    q.release()
                    temp.release()
                    outCh.release()
                }
            }

            Core.merge(outChannels, result)
            return result.clone()
        } finally {
            srcChannels.forEach { it.release() }
            guideChannels.forEach { it.release() }
            outChannels.forEach { it.release() }
            result.release()
        }
    }

    // =========================================================================
    // ALGORITHM 4 — Adaptive Unsharp Mask (Edge-Aware, Halo-Free Sharpening)
    // =========================================================================
    fun adaptiveUnsharpMask(mat: Mat, sigma: Double = 1.5, strength: Float = 1.2f, threshold: Int = 3): Mat {
        val blurred = Mat()
        val diff = Mat()
        val mask = Mat()
        val maskGray = Mat()
        val mask8U = Mat()
        val diffF = Mat()
        val matF = Mat()
        val sharpenedF = Mat()
        val sharpened = Mat()
        val result = mat.clone()

        try {
            Imgproc.GaussianBlur(mat, blurred, Size(0.0, 0.0), sigma)

            mat.convertTo(matF, CvType.CV_32F)
            blurred.convertTo(diffF, CvType.CV_32F)
            Core.subtract(matF, diffF, diff)

            // Threshold: only sharpen where difference is above noise floor
            Core.absdiff(mat, blurred, mask)
            if (mask.channels() > 1) {
                Imgproc.cvtColor(mask, maskGray, Imgproc.COLOR_RGB2GRAY)
            } else {
                mask.copyTo(maskGray)
            }
            Imgproc.threshold(maskGray, mask8U, threshold.toDouble(), 255.0, Imgproc.THRESH_BINARY)

            // Apply sharpening strength
            Core.multiply(diff, Scalar(strength.toDouble(), strength.toDouble(), strength.toDouble()), diffF)
            Core.add(matF, diffF, sharpenedF)
            sharpenedF.convertTo(sharpened, CvType.CV_8U)

            // Blend: use sharpened where mask > 0, original where mask == 0
            sharpened.copyTo(result, mask8U)

            return result.clone()
        } finally {
            blurred.release()
            diff.release()
            mask.release()
            maskGray.release()
            mask8U.release()
            diffF.release()
            matF.release()
            sharpenedF.release()
            sharpened.release()
            result.release()
        }
    }

    // =========================================================================
    // ALGORITHM 5 — Local Contrast Enhancement (Micro-Contrast Depth Perception)
    // =========================================================================
    fun localContrastEnhancement(mat: Mat, kernelSize: Int = 15, strength: Float = 0.3f): Mat {
        val lab = Mat()
        val channels = ArrayList<Mat>()
        val localMean = Mat()
        val enhanced = Mat()
        val lChannelF = Mat()
        val localMeanF = Mat()
        val localContrastF = Mat()
        val enhancedF = Mat()
        val result = Mat()

        try {
            Imgproc.cvtColor(mat, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, channels)
            val lChannel = channels[0]

            val effectiveKernel = if (kernelSize % 2 == 0) kernelSize + 1 else kernelSize
            Imgproc.boxFilter(lChannel, localMean, -1, Size(effectiveKernel.toDouble(), effectiveKernel.toDouble()))

            lChannel.convertTo(lChannelF, CvType.CV_32F)
            localMean.convertTo(localMeanF, CvType.CV_32F)

            // Local contrast = L - localMean
            Core.subtract(lChannelF, localMeanF, localContrastF)

            // Enhance local contrast: L + localContrast * strength
            Core.multiply(localContrastF, Scalar(strength.toDouble()), localContrastF)
            Core.add(lChannelF, localContrastF, enhancedF)
            enhancedF.convertTo(enhanced, CvType.CV_8U)

            channels[0].release()
            channels[0] = enhanced.clone()
            Core.merge(channels, lab)

            Imgproc.cvtColor(lab, result, Imgproc.COLOR_Lab2RGB)
            return result.clone()
        } finally {
            lab.release()
            channels.forEach { it.release() }
            localMean.release()
            enhanced.release()
            lChannelF.release()
            localMeanF.release()
            localContrastF.release()
            enhancedF.release()
            result.release()
        }
    }

    // =========================================================================
    // ALGORITHM 6 — CLAHE Tone Mapping (Dynamic Range Recovery)
    // =========================================================================
    fun claheToneMap(mat: Mat, clipLimit: Double = 2.5, tileSize: Int = 8): Mat {
        val lab = Mat()
        val channels = ArrayList<Mat>()
        val enhanced = Mat()
        val result = Mat()

        try {
            Imgproc.cvtColor(mat, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, channels)

            val clahe = Imgproc.createCLAHE(clipLimit, Size(tileSize.toDouble(), tileSize.toDouble()))
            clahe.apply(channels[0], enhanced)

            channels[0].release()
            channels[0] = enhanced.clone()
            Core.merge(channels, lab)

            Imgproc.cvtColor(lab, result, Imgproc.COLOR_Lab2RGB)
            return result.clone()
        } finally {
            lab.release()
            channels.forEach { it.release() }
            enhanced.release()
            result.release()
        }
    }

    // =========================================================================
    // ALGORITHM 7 — Color Science Profiles (LUT-Based Color Grading)
    // =========================================================================
    fun applyColorProfile(mat: Mat, profile: ColorProfile): Mat {
        var result = mat.clone()
        val hsv = Mat()
        val lab = Mat()
        val hsvChannels = ArrayList<Mat>()
        val labChannels = ArrayList<Mat>()
        val lut = Mat(1, 256, CvType.CV_8UC1)
        val lutData = ByteArray(256)

        try {
            when (profile) {
                ColorProfile.NATURAL -> {
                    // NATURAL: subtle +3 warmth on shadows, +5 clarity on midtones
                    // R LUT: +2 below 128, 0 above. G unchanged. B: -2 below 128. Saturation: x1.05.
                    val rgbChannels = ArrayList<Mat>()
                    Core.split(result, rgbChannels)

                    // R Channel warmth in shadows
                    for (i in 0..255) {
                        lutData[i] = (if (i < 128) min(255, i + 2) else i).toByte()
                    }
                    lut.put(0, 0, lutData)
                    Core.LUT(rgbChannels[0], lut, rgbChannels[0])

                    // B Channel coolness reduction in shadows
                    for (i in 0..255) {
                        lutData[i] = (if (i < 128) max(0, i - 2) else i).toByte()
                    }
                    lut.put(0, 0, lutData)
                    Core.LUT(rgbChannels[2], lut, rgbChannels[2])

                    Core.merge(rgbChannels, result)
                    rgbChannels.forEach { it.release() }

                    // Saturation: x1.05
                    Imgproc.cvtColor(result, hsv, Imgproc.COLOR_RGB2HSV)
                    Core.split(hsv, hsvChannels)
                    Core.multiply(hsvChannels[1], Scalar(1.05), hsvChannels[1])
                    Core.merge(hsvChannels, hsv)
                    Imgproc.cvtColor(hsv, result, Imgproc.COLOR_HSV2RGB)

                    // +5 clarity on midtones via local contrast
                    val clarityResult = localContrastEnhancement(result, 15, 0.05f)
                    result.release()
                    result = clarityResult
                }

                ColorProfile.PORTRAIT -> {
                    // PORTRAIT: face-region / skin-tone aware warmth.
                    // Skin colored (H: 0-30 deg [0-15 in OpenCV], S: 20-80% [51-204 in OpenCV]) -> warmth
                    // Background -> slightly cooler. Subject pops.
                    Imgproc.cvtColor(result, hsv, Imgproc.COLOR_RGB2HSV)

                    val skinMask1 = Mat()
                    val skinMask2 = Mat()
                    val skinMask = Mat()

                    Core.inRange(hsv, Scalar(0.0, 51.0, 30.0), Scalar(15.0, 204.0, 255.0), skinMask1)
                    Core.inRange(hsv, Scalar(165.0, 51.0, 30.0), Scalar(180.0, 204.0, 255.0), skinMask2)
                    Core.bitwise_or(skinMask1, skinMask2, skinMask)

                    val bgMask = Mat()
                    Core.bitwise_not(skinMask, bgMask)

                    val rgbChannels = ArrayList<Mat>()
                    Core.split(result, rgbChannels)

                    val warmR = Mat(1, 256, CvType.CV_8UC1)
                    val warmB = Mat(1, 256, CvType.CV_8UC1)
                    val coolR = Mat(1, 256, CvType.CV_8UC1)
                    val coolB = Mat(1, 256, CvType.CV_8UC1)

                    val lutDataWarmR = ByteArray(256)
                    val lutDataWarmB = ByteArray(256)
                    val lutDataCoolR = ByteArray(256)
                    val lutDataCoolB = ByteArray(256)

                    for (i in 0..255) {
                        lutDataWarmR[i] = min(255, i + 5).toByte()
                        lutDataWarmB[i] = max(0, i - 5).toByte()
                        lutDataCoolR[i] = max(0, i - 2).toByte()
                        lutDataCoolB[i] = min(255, i + 3).toByte()
                    }
                    warmR.put(0, 0, lutDataWarmR)
                    warmB.put(0, 0, lutDataWarmB)
                    coolR.put(0, 0, lutDataCoolR)
                    coolB.put(0, 0, lutDataCoolB)

                    val rWarm = Mat()
                    val bWarm = Mat()
                    val rCool = Mat()
                    val bCool = Mat()

                    Core.LUT(rgbChannels[0], warmR, rWarm)
                    Core.LUT(rgbChannels[2], warmB, bWarm)
                    Core.LUT(rgbChannels[0], coolR, rCool)
                    Core.LUT(rgbChannels[2], coolB, bCool)

                    // Blend based on skin mask
                    rWarm.copyTo(rgbChannels[0], skinMask)
                    rCool.copyTo(rgbChannels[0], bgMask)
                    bWarm.copyTo(rgbChannels[2], skinMask)
                    bCool.copyTo(rgbChannels[2], bgMask)

                    Core.merge(rgbChannels, result)

                    rgbChannels.forEach { it.release() }
                    skinMask1.release()
                    skinMask2.release()
                    skinMask.release()
                    bgMask.release()
                    warmR.release()
                    warmB.release()
                    coolR.release()
                    coolB.release()
                    rWarm.release()
                    bWarm.release()
                    rCool.release()
                    bCool.release()
                }

                ColorProfile.CINEMATIC -> {
                    // CINEMATIC: slight crush blacks (0-20 -> 10-20), Teal shadows + orange highlights via split-toning LUT
                    // Saturation x0.95, Contrast x1.1
                    Imgproc.cvtColor(result, lab, Imgproc.COLOR_RGB2Lab)
                    Core.split(lab, labChannels)

                    // Contrast x1.1 on L channel with lifted shadows
                    for (i in 0..255) {
                        var v = ((i - 128) * 1.1 + 128).toInt()
                        if (i <= 20) v = 10 + i / 2
                        lutData[i] = min(255, max(0, v)).toByte()
                    }
                    lut.put(0, 0, lutData)
                    Core.LUT(labChannels[0], lut, labChannels[0])

                    // a channel (green-red): shadows -> green/teal (a-), highlights -> red/orange (a+)
                    for (i in 0..255) {
                        var aVal = i
                        if (i < 128) aVal -= 2 else aVal += 2
                        lutData[i] = min(255, max(0, aVal)).toByte()
                    }
                    lut.put(0, 0, lutData)
                    Core.LUT(labChannels[1], lut, labChannels[1])

                    // b channel (blue-yellow): shadows -> blue/teal (b-), highlights -> yellow/orange (b+)
                    for (i in 0..255) {
                        var bVal = i
                        if (i < 128) bVal -= 4 else bVal += 4
                        lutData[i] = min(255, max(0, bVal)).toByte()
                    }
                    lut.put(0, 0, lutData)
                    Core.LUT(labChannels[2], lut, labChannels[2])

                    Core.merge(labChannels, lab)
                    Imgproc.cvtColor(lab, result, Imgproc.COLOR_Lab2RGB)

                    // Saturation x0.95
                    Imgproc.cvtColor(result, hsv, Imgproc.COLOR_RGB2HSV)
                    hsvChannels.clear()
                    Core.split(hsv, hsvChannels)
                    Core.multiply(hsvChannels[1], Scalar(0.95), hsvChannels[1])
                    Core.merge(hsvChannels, hsv)
                    Imgproc.cvtColor(hsv, result, Imgproc.COLOR_HSV2RGB)
                }

                ColorProfile.VIVID -> {
                    // VIVID: saturation x1.2, microcontrast boost +15 clarity
                    Imgproc.cvtColor(result, hsv, Imgproc.COLOR_RGB2HSV)
                    Core.split(hsv, hsvChannels)
                    Core.multiply(hsvChannels[1], Scalar(1.2), hsvChannels[1])
                    Core.merge(hsvChannels, hsv)
                    Imgproc.cvtColor(hsv, result, Imgproc.COLOR_HSV2RGB)

                    val localContrastResult = localContrastEnhancement(result, 15, 0.15f)
                    result.release()
                    result = localContrastResult
                }

                ColorProfile.NEUTRAL -> {
                    // NEUTRAL: auto white balance via gray-world algorithm
                    val rgbChannels = ArrayList<Mat>()
                    Core.split(result, rgbChannels)

                    val meanR = Core.mean(rgbChannels[0]).`val`[0]
                    val meanG = Core.mean(rgbChannels[1]).`val`[0]
                    val meanB = Core.mean(rgbChannels[2]).`val`[0]

                    val meanGray = (meanR + meanG + meanB) / 3.0

                    if (meanR > 0 && meanG > 0 && meanB > 0) {
                        val scaleR = meanGray / meanR
                        val scaleG = meanGray / meanG
                        val scaleB = meanGray / meanB

                        Core.multiply(rgbChannels[0], Scalar(scaleR), rgbChannels[0])
                        Core.multiply(rgbChannels[1], Scalar(scaleG), rgbChannels[1])
                        Core.multiply(rgbChannels[2], Scalar(scaleB), rgbChannels[2])
                    }

                    Core.merge(rgbChannels, result)
                    rgbChannels.forEach { it.release() }
                }
            }
            return result.clone()
        } finally {
            result.release()
            hsv.release()
            lab.release()
            hsvChannels.forEach { it.release() }
            labChannels.forEach { it.release() }
            lut.release()
        }
    }

    fun applyWhiteBalanceCorrection(mat: Mat, wbInfo: WhiteBalanceInfo): Mat {
        val channels = ArrayList<Mat>()
        Core.split(mat, channels)
        
        Core.multiply(channels[0], Scalar(wbInfo.redGain.toDouble()), channels[0])
        Core.multiply(channels[1], Scalar(wbInfo.greenGain.toDouble()), channels[1])
        Core.multiply(channels[2], Scalar(wbInfo.blueGain.toDouble()), channels[2])
        
        val result = Mat()
        Core.merge(channels, result)
        Core.normalize(result, result, 0.0, 255.0, Core.NORM_MINMAX)
        
        channels.forEach { it.release() }
        
        return result
    }
    fun applyToneMapping(mat: Mat, shadowLift: Float = 0.08f, highlightRecovery: Float = 0.12f, contrast: Float = 1.1f): Mat {
        val lut = MatOfByte()
        val lutData = ByteArray(256)
        for (i in 0..255) {
            val normalized = i / 255.0
            val lifted = normalized * (1.0 - shadowLift) + shadowLift
            val recovered = if (lifted > (1.0 - highlightRecovery)) {
                1.0 - (1.0 - lifted) * 0.5
            } else lifted
            val sCurve = 0.5 + (recovered - 0.5) * contrast
            lutData[i] = (sCurve.coerceIn(0.0, 1.0) * 255).toInt().toByte()
        }
        lut.fromArray(*lutData)
        
        val lab = Mat()
        Imgproc.cvtColor(mat, lab, Imgproc.COLOR_RGB2Lab)
        val channels = ArrayList<Mat>()
        Core.split(lab, channels)
        val lChannelFloat = Mat()
        
        val originalL = channels[0]
        originalL.convertTo(lChannelFloat, CvType.CV_8UC1)
        
        val mappedL = Mat()
        Core.LUT(lChannelFloat, lut, mappedL)
        channels[0] = mappedL
        originalL.release()
        
        Core.merge(channels, lab)
        val result = Mat()
        Imgproc.cvtColor(lab, result, Imgproc.COLOR_Lab2RGB)
        
        lut.release()
        lab.release()
        lChannelFloat.release()
        channels.forEach { it.release() }
        return result
    }

    fun recoverTexture(mat: Mat, textureScore: Float, isPortrait: Boolean, strengthOverride: Float? = null): Mat {
        val sigma = if (isPortrait) 1.5 else 1.2
        val blurred = Mat()
        Imgproc.GaussianBlur(mat, blurred, Size(0.0, 0.0), sigma)
        
        val highPass = Mat()
        Core.subtract(mat, blurred, highPass)
        
        val baseStrength = when {
            isPortrait && textureScore < 0.3f -> 0.7f
            isPortrait && textureScore >= 0.3f -> 1.1f
            textureScore < 0.3f -> 1.2f
            else -> 1.4f
        }
        val finalStrength = if (strengthOverride != null) baseStrength * strengthOverride else baseStrength
        
        val boostedTexture = Mat()
        Core.multiply(highPass, Scalar(finalStrength.toDouble(), finalStrength.toDouble(), finalStrength.toDouble()), boostedTexture)
        
        val result = Mat()
        Core.add(blurred, boostedTexture, result)
        Core.normalize(result, result, 0.0, 255.0, Core.NORM_MINMAX)
        
        blurred.release()
        highPass.release()
        boostedTexture.release()
        return result
    }
}
```

### LocalProcessingPipeline.kt
`app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt`
```kotlin
package com.clarityboost.app.pipeline

import android.content.Context
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.utils.MediaStoreSaver
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalProcessingPipeline @Inject constructor(
    private val historyRepo: ProcessingHistoryRepository,
    private val mediaStoreSaver: MediaStoreSaver,
    private val notificationBuilder: NotificationBuilder,
    private val creditManager: CreditManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    suspend fun onImageComplete(jobId: String, outputFile: File) {
        // Save to gallery
        val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, "enhanced_$jobId").getOrNull()
        
        // Update Firestore
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri?.toString())
        
        // Send notification
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete cache file
        outputFile.delete()
        File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
    }

    suspend fun onVideoComplete(jobId: String, outputFile: File) {
        val galleryUri = mediaStoreSaver.saveVideoToGallery(outputFile, "enhanced_video_$jobId").getOrNull()
        
        historyRepo.updateJobStatus(jobId, "completed", localEnhancedPath = galleryUri?.toString())
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete both input temp and output cache files
        outputFile.delete()
        File(context.cacheDir, "video_in").listFiles()?.forEach { if (it.name.contains(jobId)) it.delete() }
        File(context.cacheDir, "video_out").listFiles()?.forEach { if (it.name.contains(jobId)) it.delete() }
    }

    suspend fun onJobFailed(jobId: String, error: String) {
        historyRepo.updateJobStatus(jobId, "failed", errorMessage = error)
        getCurrentUserId()?.let { userId ->
            creditManager.refundCredit(userId = userId)
        }
        notificationBuilder.buildEnhancementFailedNotification(jobId, error)
    }

    private fun getCurrentUserId(): String? {
        return FirebaseAuth.getInstance().currentUser?.uid
    }
}

```

### SceneAnalyzer.kt
`app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt`
```kotlin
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
    val needsWhiteBalanceCorrection: Boolean = false
)

@Singleton
class SceneAnalyzer @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val deviceCapabilityManager: DeviceCapabilityManager
) {

    private fun detectCompressionArtifacts(mat: Mat): Boolean {
        val gray = Mat()
        Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
        var boundaryDiff = 0.0
        var interiorDiff = 0.0
        val startY = max(0, gray.rows() / 2 - 128)
        val startX = max(0, gray.cols() / 2 - 128)
        val endY = min(gray.rows() - 1, startY + 256)
        val endX = min(gray.cols() - 1, startX + 256)
        val cropSize = (endY - startY) * (endX - startX)
        if (cropSize > 0) {
            val region = Mat(gray, org.opencv.core.Rect(startX, startY, endX - startX, endY - startY))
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
            region.release()
        }
        val blockingArtifactScore = if (interiorDiff > 0) {
            ((boundaryDiff / 2.0) / (interiorDiff / 14.0)).toFloat() - 1f
        } else 0f
        gray.release()
        return blockingArtifactScore > 0.3f
    }

    private fun computeTextureScore(mat: Mat): Float {
        val gray = Mat()
        Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)
        val gradX = Mat()
        val gradY = Mat()
        Imgproc.Sobel(gray, gradX, CvType.CV_32F, 1, 0)
        Imgproc.Sobel(gray, gradY, CvType.CV_32F, 0, 1)
        val magnitude = Mat()
        Core.magnitude(gradX, gradY, magnitude)
        val mean = MatOfDouble()
        val stddev = MatOfDouble()
        Core.meanStdDev(magnitude, mean, stddev)
        val textureScore = minOf(1.0f, (mean.get(0, 0)[0] / 50.0).toFloat())
        gradX.release()
        gradY.release()
        magnitude.release()
        gray.release()
        mean.release()
        stddev.release()
        return textureScore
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
        Imgproc.cvtColor(mat, hsv, Imgproc.COLOR_RGB2HSV)
        val lowerSkin = org.opencv.core.Scalar(0.0, 30.0, 60.0)
        val upperSkin = org.opencv.core.Scalar(25.0, 170.0, 255.0)
        val skinMask = Mat()
        Core.inRange(hsv, lowerSkin, upperSkin, skinMask)
        
        val lowerSkin2 = org.opencv.core.Scalar(160.0, 30.0, 60.0)
        val upperSkin2 = org.opencv.core.Scalar(180.0, 170.0, 255.0)
        val skinMask2 = Mat()
        Core.inRange(hsv, lowerSkin2, upperSkin2, skinMask2)
        
        Core.add(skinMask, skinMask2, skinMask)
        val skinPixels = Core.countNonZero(skinMask)
        val totalPixels = mat.rows() * mat.cols()
        
        hsv.release()
        skinMask.release()
        skinMask2.release()
        
        return skinPixels.toFloat() / totalPixels.toFloat()
    }

    fun detectWhiteBalance(mat: Mat): WhiteBalanceInfo {
        val channels = ArrayList<Mat>()
        Core.split(mat, channels)
        val rMean = Core.mean(channels[0]).`val`[0]
        val gMean = Core.mean(channels[1]).`val`[0]
        val bMean = Core.mean(channels[2]).`val`[0]
        channels.forEach { it.release() }
        
        val grayMean = (rMean + gMean + bMean) / 3.0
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
            redGain = redGain,
            greenGain = greenGain,
            blueGain = blueGain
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
            
            val shadowMat = Mat()
            Imgproc.threshold(lChannel, shadowMat, 15.0, 255.0, Imgproc.THRESH_BINARY_INV)
            val shadowClippingCount = Core.countNonZero(shadowMat)
            val hasShadowClipping = (shadowClippingCount.toFloat() / (lChannel.rows() * lChannel.cols())) > 0.05f
            shadowMat.release()
            
            val highlightMat = Mat()
            Imgproc.threshold(lChannel, highlightMat, 240.0, 255.0, Imgproc.THRESH_BINARY)
            val highlightClippingCount = Core.countNonZero(highlightMat)
            val hasHighlightClipping = (highlightClippingCount.toFloat() / (lChannel.rows() * lChannel.cols())) > 0.05f
            highlightMat.release()
            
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
            Imgproc.GaussianBlur(gray, blurred, Size(3.0, 3.0), 0.0)
            Core.subtract(gray, blurred, diff)
            Core.meanStdDev(diff, mean, stddev)
            val noiseLevel = minOf(1.0f, stddev.get(0, 0)[0].toFloat() / 15f)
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

            // STEP 7 - Face detection
            val (faceCount, faceRegions) = try {
                val options = if (isLowEnd) {
                    FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                        .build()
                } else {
                    FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                        .build()
                }
                val faceDetector = FaceDetection.getClient(options)
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                
                val faces = faceDetector.process(inputImage).await()
                val count = faces.size
                val regions = faces.map { face ->
                    val rect = face.boundingBox
                    val padX = (rect.width() * 0.15f).toInt()
                    val padY = (rect.height() * 0.15f).toInt()
                    Rect(
                        max(0, rect.left - padX),
                        max(0, rect.top - padY),
                        min(bitmap.width, rect.right + padX),
                        min(bitmap.height, rect.bottom + padY)
                    )
                }
                Pair(count, regions)
            } catch (e: Throwable) {
                Pair(0, emptyList<Rect>())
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
                needsWhiteBalanceCorrection = needsWhiteBalanceCorrection
            )
        } finally {
            mat.release()
            lab.release()
            lChannel.release()
            aChannel.release()
            bChannel.release()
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

```

### OrtUpscaler.kt
`app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt`
```kotlin
package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OrtUpscaler @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null

    fun initialize() {
        if (env == null) {
            try {
                env = OrtEnvironment.getEnvironment()
                val modelFile = java.io.File(context.cacheDir, "realesrgan_x4.onnx")
                if (!modelFile.exists()) {
                    context.assets.open("models/realesrgan_x4.onnx").use { input ->
                        java.io.FileOutputStream(modelFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                val opts = OrtSession.SessionOptions()
                try {
                    opts.addNnapi() // Use Android GPU/NPU if available
                } catch(e: Exception) {
                    Log.w("OrtUpscaler", "NNAPI not available, falling back to CPU")
                }
                session = env?.createSession(modelFile.absolutePath, opts)
                Log.i("OrtUpscaler", "AI Super Resolution Model Loaded Successfully")
            } catch (e: Exception) {
                Log.e("OrtUpscaler", "Failed to load SR model: ${e.message}")
            }
        }
    }

    fun upscale(inputBitmap: Bitmap): Bitmap? {
        if (session == null) {
            Log.e("OrtUpscaler", "AI Super Resolution: FAILED - Model not loaded")
            return null
        }

        val originalMat = Mat()
        Utils.bitmapToMat(inputBitmap, originalMat)
        if (originalMat.channels() == 4) Imgproc.cvtColor(originalMat, originalMat, Imgproc.COLOR_RGBA2RGB)

        // RealESRGAN Tiling logic to prevent OOM and avoid border artifacts
        val tileSize = 256
        val overlap = 32
        val scale = 4

        val outWidth = originalMat.cols() * scale
        val outHeight = originalMat.rows() * scale
        val outputMat = Mat(outHeight, outWidth, CvType.CV_8UC3)

        val step = tileSize - overlap
        
        for (y in 0 until originalMat.rows() step step) {
            for (x in 0 until originalMat.cols() step step) {
                // To prevent ANRs and allow cancellation
                // kotlinx.coroutines.currentCoroutineContext().ensureActive() - Needs suspend modifier.
                // We will just do a fast yield checking if Thread is interrupted, or we just let it be since upscale might not be suspend.
                if (Thread.currentThread().isInterrupted) {
                    originalMat.release()
                    outputMat.release()
                    return null
                }
                val endY = minOf(y + tileSize, originalMat.rows())
                val endX = minOf(x + tileSize, originalMat.cols())
                
                val startY = maxOf(0, endY - tileSize)
                val startX = maxOf(0, endX - tileSize)

                val actualTileW = endX - startX
                val actualTileH = endY - startY
                
                // Extract Tile
                val tileRect = org.opencv.core.Rect(startX, startY, actualTileW, actualTileH)
                val tileMat = originalMat.submat(tileRect)

                // Preprocess NCHW [0, 1]
                val floatBuffer = FloatBuffer.allocate(3 * actualTileH * actualTileW)
                for (c in 0 until 3) {
                    for (ty in 0 until actualTileH) {
                        for (tx in 0 until actualTileW) {
                            val pixel = tileMat.get(ty, tx)
                            val p = (pixel[c] / 255.0).toFloat()
                            floatBuffer.put(c * actualTileH * actualTileW + ty * actualTileW + tx, p)
                        }
                    }
                }
                floatBuffer.rewind()

                var inputTensor: OnnxTensor? = null
                var result: ai.onnxruntime.OrtSession.Result? = null
                
                try {
                    inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, actualTileH.toLong(), actualTileW.toLong()))
                    result = session?.run(mapOf("input" to inputTensor))
                    val outputTensor = result?.get(0) as? OnnxTensor
                    val outFloatArray = outputTensor?.floatBuffer
                    
                    if (outFloatArray != null) {
                        // Valid output tile processing
                        val outTileH = actualTileH * scale
                        val outTileW = actualTileW * scale

                        // Calculate valid region to paste to avoid boundary artifacts
                        val validStartY = if (startY == 0) 0 else (overlap / 2) * scale
                        val validStartX = if (startX == 0) 0 else (overlap / 2) * scale
                        val validEndY = if (endY == originalMat.rows()) outTileH else outTileH - (overlap / 2) * scale
                        val validEndX = if (endX == originalMat.cols()) outTileW else outTileW - (overlap / 2) * scale

                        for (ty in validStartY until validEndY) {
                            for (tx in validStartX until validEndX) {
                                val r = (outFloatArray.get(0 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                                val g = (outFloatArray.get(1 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                                val b = (outFloatArray.get(2 * outTileH * outTileW + ty * outTileW + tx).coerceIn(0f, 1f) * 255).toDouble()
                                
                                val globalY = startY * scale + ty
                                val globalX = startX * scale + tx
                                if (globalY < outHeight && globalX < outWidth) {
                                    outputMat.put(globalY, globalX, r, g, b)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("OrtUpscaler", "Inference Failed on Tile", e)
                } finally {
                    inputTensor?.close()
                    result?.close()
                    tileMat.release()
                }
            }
        }

        val finalBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(outputMat, finalBitmap)
        originalMat.release()
        outputMat.release()
        return finalBitmap
    }

    fun release() {
        session?.close()
        env?.close()
    }
}

```

### OrtFaceRestorer.kt
`app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt`
```kotlin
package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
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

@Singleton
class OrtFaceRestorer @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null

    fun initialize() {
        if (env == null) {
            try {
                env = OrtEnvironment.getEnvironment()
                val modelFile = java.io.File(context.cacheDir, "gfpgan_v1.4.onnx")
                if (!modelFile.exists()) {
                    context.assets.open("models/gfpgan_v1.4.onnx").use { input ->
                        java.io.FileOutputStream(modelFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                val opts = OrtSession.SessionOptions()
                try {
                    opts.addNnapi() // Use Android GPU/NPU if available
                } catch(e: Exception) {
                    Log.w("OrtFaceRestorer", "NNAPI not available, falling back to CPU")
                }
                session = env?.createSession(modelFile.absolutePath, opts)
                Log.i("OrtFaceRestorer", "AI Face Restoration Model Loaded Successfully")
            } catch (e: Exception) {
                Log.e("OrtFaceRestorer", "Failed to load Face Restoration model: ${e.message}")
            }
        }
    }

    suspend fun restoreFaces(bitmap: Bitmap): Bitmap? {
        if (session == null) {
            Log.e("OrtFaceRestorer", "AI Face Restoration: FAILED - Model not loaded")
            return null
        }

        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .build()
        
        val detector = FaceDetection.getClient(options)
        val image = InputImage.fromBitmap(bitmap, 0)
        
        val faces = try {
            detector.process(image).await()
        } catch (e: Exception) {
            Log.e("OrtFaceRestorer", "Face detection failed", e)
            emptyList()
        }

        detector.close()
        if (faces.isEmpty()) return bitmap

        val originalMat = Mat()
        Utils.bitmapToMat(bitmap, originalMat)
        if (originalMat.channels() == 4) Imgproc.cvtColor(originalMat, originalMat, Imgproc.COLOR_RGBA2RGB)
        
        var currentMat = originalMat.clone()

        for (face in faces) {
            if (Thread.currentThread().isInterrupted) {
                originalMat.release()
                currentMat.release()
                return null
            }
            val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
            val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
            val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
            val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position

            if (leftEye != null && rightEye != null && nose != null && mouthLeft != null && mouthRight != null) {
                val srcPoints = MatOfPoint2f(
                    Point(leftEye.x.toDouble(), leftEye.y.toDouble()),
                    Point(rightEye.x.toDouble(), rightEye.y.toDouble()),
                    Point(nose.x.toDouble(), nose.y.toDouble()),
                    Point(mouthLeft.x.toDouble(), mouthLeft.y.toDouble()),
                    Point(mouthRight.x.toDouble(), mouthRight.y.toDouble())
                )

                // GFPGAN Standard 512x512 Template
                val dstPoints = MatOfPoint2f(
                    Point(192.98, 239.94),
                    Point(318.90, 239.94),
                    Point(256.00, 314.01),
                    Point(201.54, 391.46),
                    Point(313.43, 391.46)
                )

                val affineMatrix = org.opencv.calib3d.Calib3d.estimateAffinePartial2D(srcPoints, dstPoints)
                if (affineMatrix.empty()) continue

                val alignedFace = Mat()
                Imgproc.warpAffine(currentMat, alignedFace, affineMatrix, Size(512.0, 512.0))

                // Preprocess NCHW [-1, 1]
                val floatBuffer = FloatBuffer.allocate(3 * 512 * 512)
                for (c in 0 until 3) {
                    for (y in 0 until 512) {
                        for (x in 0 until 512) {
                            val pixel = alignedFace.get(y, x)
                            // RGB order, normalize to 0-1 then to -1 to 1
                            val p = (pixel[c] / 255.0).toFloat()
                            floatBuffer.put(c * 512 * 512 + y * 512 + x, (p - 0.5f) / 0.5f)
                        }
                    }
                }
                floatBuffer.rewind()

                var inputTensor: OnnxTensor? = null
                var result: ai.onnxruntime.OrtSession.Result? = null
                var restoredFace: Mat? = null
                var inverseMatrix: Mat? = null
                var inverseWarped: Mat? = null
                var mask: Mat? = null
                var maskWarped: Mat? = null
                
                try {
                    inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, 512, 512))
                    result = session?.run(mapOf("input" to inputTensor))
                    val outputTensor = result?.get(0) as? OnnxTensor
                    val outFloatArray = outputTensor?.floatBuffer
                    
                    if (outFloatArray != null) {
                        // Denormalize [-1, 1] to [0, 255] HWC
                        restoredFace = Mat(512, 512, CvType.CV_8UC3)
                        for (y in 0 until 512) {
                            for (x in 0 until 512) {
                                val r = ((outFloatArray.get(0 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                                val g = ((outFloatArray.get(1 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                                val b = ((outFloatArray.get(2 * 512 * 512 + y * 512 + x) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255).toDouble()
                                restoredFace.put(y, x, r, g, b)
                            }
                        }

                        inverseMatrix = Mat()
                        Imgproc.invertAffineTransform(affineMatrix, inverseMatrix)

                        inverseWarped = Mat()
                        Imgproc.warpAffine(restoredFace, inverseWarped, inverseMatrix, currentMat.size())

                        // Create Mask for feathered blending
                        mask = Mat(512, 512, CvType.CV_8UC1, Scalar(255.0))
                        // Black out the edges
                        Imgproc.rectangle(mask, Point(0.0, 0.0), Point(511.0, 511.0), Scalar(0.0), 30)
                        Imgproc.GaussianBlur(mask, mask, Size(51.0, 51.0), 0.0)
                        
                        maskWarped = Mat()
                        Imgproc.warpAffine(mask, maskWarped, inverseMatrix, currentMat.size())
                        
                        // Blend
                        val blended = currentMat.clone()
                        for (y in 0 until currentMat.rows()) {
                            for (x in 0 until currentMat.cols()) {
                                val alpha = maskWarped.get(y, x)[0] / 255.0
                                if (alpha > 0.01) {
                                    val orig = currentMat.get(y, x)
                                    val rest = inverseWarped.get(y, x)
                                    blended.put(y, x, 
                                        orig[0] * (1 - alpha) + rest[0] * alpha,
                                        orig[1] * (1 - alpha) + rest[1] * alpha,
                                        orig[2] * (1 - alpha) + rest[2] * alpha
                                    )
                                }
                            }
                        }
                        
                        currentMat.release()
                        currentMat = blended
                    }
                } catch (e: Exception) {
                    Log.e("OrtFaceRestorer", "Inference Failed", e)
                } finally {
                    inputTensor?.close()
                    result?.close()
                    restoredFace?.release()
                    alignedFace.release()
                    affineMatrix.release()
                    inverseMatrix?.release()
                    inverseWarped?.release()
                    mask?.release()
                    maskWarped?.release()
                }
            }
        }

        val finalBitmap = Bitmap.createBitmap(currentMat.cols(), currentMat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(currentMat, finalBitmap)
        originalMat.release()
        currentMat.release()
        return finalBitmap
    }

    fun release() {
        session?.close()
        env?.close()
    }
}

```

### ImageEnhancementWorker.kt
`app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt`
```kotlin
package com.clarityboost.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.analytics.AnalyticsEvent
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import android.graphics.BitmapFactory
import com.clarityboost.app.pipeline.LocalProcessingPipeline
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class ImageEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localImageEnhancer: LocalImageEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder,
    private val deviceCapabilityManager: DeviceCapabilityManager,
    private val analyticsManager: AnalyticsManager
) : CoroutineWorker(context, workerParams) {

    private val NOTIF_ID = 101

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: return@withContext Result.failure()
        val enhancementTypeStr = inputData.getString("enhancementType") ?: "AUTO"
        val inputUri = Uri.parse(inputUriString)
        val enhancementType = EnhancementType.valueOf(enhancementTypeStr)
        
        setForeground(createForegroundInfo("Enhancing your image..."))
        setProgress(workDataOf("progress" to 10, "stage" to "Analyzing scene..."))
        
        val profile = deviceCapabilityManager.getProfile()
        val diagnostics = deviceCapabilityManager.getDiagnostics()
        // Fire tier selected event
        analyticsManager.logEvent(AnalyticsEvent.DeviceTierSelected(
            tier = profile.tier.name,
            tierLabel = profile.tierLabel,
            ramGb = diagnostics["ram_gb"] as Float,
            cpuCores = diagnostics["cpu_cores"] as Int,
            thermalState = diagnostics["thermal_state"] as String,
            batteryPercent = diagnostics["battery_percent"] as Int,
            hasGpu = diagnostics["has_gpu"] as Boolean
        ))
        val startTime = System.currentTimeMillis()
        
        val result = localImageEnhancer.enhance(inputUri, enhancementType, jobId)
        setProgress(workDataOf("progress" to 80, "stage" to "Saving to gallery..."))
        
        return@withContext result.fold(
            onSuccess = { outputFile ->
                val durationMs = System.currentTimeMillis() - startTime
                
                // Get image dimensions for inputMegapixels
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                applicationContext.contentResolver.openInputStream(inputUri)?.use { 
                    BitmapFactory.decodeStream(it, null, options) 
                }
                
                analyticsManager.logEvent(AnalyticsEvent.ProcessingCompleted(
                    enhancementType = enhancementType.name,
                    fileType = "image",
                    processingTimeMs = durationMs,
                    selectedTier = profile.tierLabel,
                    thermalStateAtStart = diagnostics["thermal_state"] as String,
                    inputMegapixels = (options.outWidth * options.outHeight / 1_000_000f)
                ))
                
                localProcessingPipeline.onImageComplete(jobId, outputFile)
                setProgress(workDataOf("progress" to 100, "stage" to "Done!"))
                Result.success(workDataOf("jobId" to jobId, "localPath" to outputFile.absolutePath))
            },
            onFailure = { error ->
                localProcessingPipeline.onJobFailed(jobId, error.message ?: "Unknown error")
                Result.failure(workDataOf("error" to error.message))
            }
        )
    }
    
    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo("Enhancing your image...")
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val notification = notificationBuilder.buildUploadProgressNotification(0f, text)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }
}

```

### EnhancementUseCase.kt
`app/src/main/java/com/clarityboost/app/domain/usecase/EnhancementUseCase.kt`
```kotlin
package com.clarityboost.app.domain.usecase

import android.net.Uri
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.manager.EnhancementGatekeeper
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.FileType
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.google.firebase.Timestamp
import java.util.UUID
import javax.inject.Inject

class StartEnhancementUseCase @Inject constructor(
    private val historyRepo: ProcessingHistoryRepository,
    private val creditManager: CreditManager,
    private val gatekeeper: EnhancementGatekeeper
) {
    suspend fun execute(
        userId: String,
        inputUri: Uri,
        fileType: FileType,
        enhancementType: EnhancementType,
        videoEnhancementType: VideoEnhancementType = VideoEnhancementType.AUTO
    ): Result<String> {
        return runCatching {
            val jobId = UUID.randomUUID().toString()
            
            // Create job in Firestore
            historyRepo.createJob(
                ProcessingHistory(
                    jobId = jobId,
                    userId = userId,
                    status = "queued",
                    fileType = fileType.name,
                    enhancementType = if (fileType == FileType.IMAGE) enhancementType.name
                        else videoEnhancementType.name,
                    isLocalJob = true,
                    originalLocalUri = inputUri.toString(),
                    createdAt = Timestamp.now()
                )
            )
            jobId
        }
    }
}

```

### EnhancementSelectionViewModel.kt
`app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt`
```kotlin
package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.ads.AdMonetizationManager
import com.clarityboost.app.ads.RewardType
import com.clarityboost.app.data.WorkStateRepository
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.manager.EnhancementGatekeeper
import com.clarityboost.app.domain.model.*
import com.clarityboost.app.domain.usecase.StartEnhancementUseCase
import com.clarityboost.app.worker.ImageEnhancementWorker
import com.clarityboost.app.worker.VideoEnhancementWorker
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class NavigationEvent {
    data class ToProcessingScreen(val jobId: String) : NavigationEvent()
}

@HiltViewModel
class EnhancementSelectionViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val gatekeeper: EnhancementGatekeeper,
    private val adMonetizationManager: AdMonetizationManager,
    private val creditManager: CreditManager,
    private val startEnhancementUseCase: StartEnhancementUseCase,
    private val workManager: WorkManager,
    private val workStateRepository: WorkStateRepository,
    
    @ApplicationContext private val context: Context,
    private val deviceCapabilityManager: com.clarityboost.app.data.enhancement.DeviceCapabilityManager
) : ViewModel() {

    private val _selectedUri = MutableStateFlow<Uri?>(null)
    val selectedUri = _selectedUri.asStateFlow()

    private val _fileInfo = MutableStateFlow<FileInfo?>(null)
    val fileInfo = _fileInfo.asStateFlow()

    private val _selectedFileType = MutableStateFlow(FileType.IMAGE)
    val selectedFileType = _selectedFileType.asStateFlow()

    private val _selectedEnhancementType = MutableStateFlow(EnhancementType.UPSCALE_4X)
    val selectedEnhancementType = _selectedEnhancementType.asStateFlow()
    
    private val _selectedVideoType = MutableStateFlow(VideoEnhancementType.AUTO)
    val selectedVideoType = _selectedVideoType.asStateFlow()
    val selectedVideoEnhancementType = _selectedVideoType.asStateFlow()

    private val _selectedQuality = MutableStateFlow(Quality.X2)
    val selectedQuality = _selectedQuality.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium = _isPremium.asStateFlow()

    private val _gatePermission = MutableStateFlow<GatePermission>(GatePermission.WatchAdToEnhance(false))
    val gatePermission = _gatePermission.asStateFlow()

    private val _navigationEvent = MutableStateFlow<NavigationEvent?>(null)
    val navigationEvent = _navigationEvent.asStateFlow()

    private val _jobIdStarted = MutableStateFlow<String?>(null)
    val jobIdStarted = _jobIdStarted.asStateFlow()
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage = _errorMessage.asStateFlow()

    val tierLabel: StateFlow<String> = flow {
        emit(deviceCapabilityManager.getTierLabel())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "Standard"
    )

    private val userId: String
        get() = auth.currentUser?.uid ?: "guest"

    init {
        viewModelScope.launch {
            auth.currentUser?.uid?.let { uid ->
                gatekeeper.getPermission(uid).collect {
                    _gatePermission.value = it
                }
            }
        }
    }

    val canEnhance = combine(_selectedUri, _selectedEnhancementType) { uri, type ->
        uri != null && type != null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setFile(uri: Uri, info: FileInfo) {
        _selectedUri.value = uri
        _fileInfo.value = info
        _selectedFileType.value = if (info.isVideo) FileType.VIDEO else FileType.IMAGE
    }

    fun setEnhancementType(type: EnhancementType) {
        _selectedEnhancementType.value = type
    }
    
    fun setVideoEnhancementType(type: VideoEnhancementType) {
        _selectedVideoType.value = type
    }

    fun setQuality(quality: Quality) {
        _selectedQuality.value = quality
    }

    fun onEnhanceClicked(activity: Activity) {
        viewModelScope.launch {
            val permission = gatekeeper.getPermission(userId).first()
            val isVideo = _selectedFileType.value == FileType.VIDEO
            
            when (permission) {
                is GatePermission.PremiumUnlimited -> launchEnhancement()
                is GatePermission.HasDailyCredits -> {
                    creditManager.deductCredit(userId)
                    launchEnhancement()
                }
                is GatePermission.HasAdCredits -> {
                    creditManager.deductAdCredit(userId)
                    launchEnhancement()
                }
                is GatePermission.WatchAdToEnhance -> {
                    if (permission.adReady) {
                        val rewardType = if (isVideo) RewardType.VIDEO else RewardType.IMAGE
                        adMonetizationManager.showRewardedAd(
                            type = rewardType,
                            activity = activity,
                            onRewarded = { _: Int ->
                                viewModelScope.launch { launchEnhancement() }
                            },
                            onDismissed = { /* User skipped — do nothing */ }
                        )
                    } else {
                        // Ad not ready — start 3s wait then free pass
                        _gatePermission.value = GatePermission.WatchAdToEnhance(false)
                        delay(3000)
                        launchEnhancement() // Free pass after timeout
                    }
                }
                is GatePermission.FreePass -> launchEnhancement()
            }
        }
    }

    private suspend fun launchEnhancement() {
        val inputUri = selectedUri.value ?: return
        val currentUserId = userId
        val jobId = startEnhancementUseCase.execute(
            userId = currentUserId,
            inputUri = inputUri,
            fileType = selectedFileType.value,
            enhancementType = selectedEnhancementType.value,
            videoEnhancementType = selectedVideoType.value
        ).getOrElse { 
            _errorMessage.value = "Failed to start enhancement"
            return
        }

        // Enqueue WorkManager job
        val workRequest = if (selectedFileType.value == FileType.IMAGE) {
            val constraints = androidx.work.Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                .setInputData(workDataOf(
                    "jobId" to jobId,
                    "inputUri" to inputUri.toString(),
                    "enhancementType" to selectedEnhancementType.value.name
                ))
                .setConstraints(constraints)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
        } else {
            OneTimeWorkRequestBuilder<VideoEnhancementWorker>()
                .setInputData(workDataOf(
                    "jobId" to jobId,
                    "inputUri" to inputUri.toString(),
                    "videoEnhancementType" to selectedVideoType.value.name
                ))
                .build()
        }

        workStateRepository.saveWorkIdForJob(jobId, workRequest.id)

        WorkManager.getInstance(context).enqueueUniqueWork(
            "enhancement_$jobId",
            ExistingWorkPolicy.KEEP,
            workRequest
        )

        _navigationEvent.value = NavigationEvent.ToProcessingScreen(jobId)
        _jobIdStarted.value = jobId
    }

    fun onNavigationHandled() {
        _navigationEvent.value = null
    }

    override fun onCleared() {
        super.onCleared()
        
    }
}

```

### FilePickerManager.kt
`app/src/main/java/com/clarityboost/app/utils/FilePickerManager.kt`
```kotlin
package com.clarityboost.app.utils

import android.content.Context
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FilePickerManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun pickImage(launcher: ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?>) {
        launcher.launch(
            PickVisualMediaRequest(
                mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly
            )
        )
    }

    fun pickVideo(launcher: ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?>) {
        launcher.launch(
            PickVisualMediaRequest(
                mediaType = ActivityResultContracts.PickVisualMedia.VideoOnly
            )
        )
    }

    fun pickImageOrVideo(launcher: ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?>) {
        launcher.launch(
            PickVisualMediaRequest(
                mediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo
            )
        )
    }

    fun createTempCameraUri(): Uri {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir: File = File(context.cacheDir, "pictures").apply { mkdirs() }
        val file = File.createTempFile("JPEG_${timeStamp}_", ".jpg", storageDir)
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun takePersistableUriPermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
               uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // Not all providers support this — ignore silently
        }
    }

    fun captureFromCamera(launcher: ManagedActivityResultLauncher<Uri, Boolean>, uri: Uri) {
        launcher.launch(uri)
    }
}

```

### EnhanceScreen.kt
`app/src/main/java/com/clarityboost/app/presentation/screens/EnhanceScreen.kt`
```kotlin
package com.clarityboost.app.presentation.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.clarityboost.app.presentation.viewmodel.EnhanceViewModel
import com.clarityboost.app.utils.NetworkResult
import com.clarityboost.app.presentation.components.WatchAdBottomSheet
import com.clarityboost.app.presentation.viewmodel.AdState
import android.app.Activity

import com.clarityboost.app.presentation.viewmodel.UserViewModel
import com.clarityboost.app.ads.AdManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext

import com.clarityboost.app.presentation.viewmodel.RewardedAdViewModel

@Suppress("UNUSED_PARAMETER")
@Composable
fun EnhanceScreen(
    navController: NavController,
    adManager: AdManager?,
    userViewModel: UserViewModel = hiltViewModel(),
    viewModel: EnhanceViewModel = hiltViewModel(),
    rewardedAdViewModel: RewardedAdViewModel = hiltViewModel()
) {
    val selectedImageUri by viewModel.selectedImageUri.collectAsState()
    val enhancementState by viewModel.enhancementState.collectAsState()
    
    val showOutOfCreditsDialog by viewModel.showOutOfCredits.collectAsState()

    val context = LocalContext.current
    val activity = context as? ComponentActivity
    
    LaunchedEffect(Unit) {
        // Ads are loaded automatically by AdMonetizationManager on startup
    }

    // Keep track of completion count for interstitial
    // This could also be persisted in DataStore or ViewModel
    var completionCount by remember { mutableStateOf(0) }
    
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Ignore if provider doesn't support it
            }
        }
        viewModel.setSelectedImage(uri)
    }

    LaunchedEffect(enhancementState) {
        if (enhancementState is NetworkResult.Success) {
            completionCount++
            if (completionCount % 3 == 0) {
                if (activity != null && adManager != null) {
                    adManager.showInterstitialAd(activity) {}
                }
            }
            if (activity != null) {
                viewModel.maybeShowRatingPrompt(activity)
            }
        }
    }

    val imageAdState by rewardedAdViewModel.imageAdState.collectAsState()
    val videoAdState by rewardedAdViewModel.videoAdState.collectAsState()

    if (showOutOfCreditsDialog) {
        WatchAdBottomSheet(
            onDismissRequest = { viewModel.dismissOutOfCredits() },
            onWatchImageAd = { 
                viewModel.dismissOutOfCredits()
                activity?.let { rewardedAdViewModel.showImageRewardedAd(it) }
            },
            onWatchVideoAd = { 
                viewModel.dismissOutOfCredits()
                activity?.let { rewardedAdViewModel.showVideoRewardedAd(it) }
            },
            onGoPremium = { 
                viewModel.dismissOutOfCredits()
                navController.navigate("subscription_screen") 
            },
            dailyCreditsRemaining = 0,
            isImageAdReady = imageAdState == AdState.READY,
            isVideoAdReady = videoAdState == AdState.READY
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "AI Quality Enhancer",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 24.dp, top = 24.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.LightGray),
            contentAlignment = Alignment.Center
        ) {
            when {
                enhancementState is NetworkResult.Success -> {
                    Image(
                        painter = rememberAsyncImagePainter((enhancementState as NetworkResult.Success<String>).data),
                        contentDescription = "Enhanced",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                selectedImageUri != null -> {
                    Image(
                        painter = rememberAsyncImagePainter(selectedImageUri),
                        contentDescription = "Original",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Text("Select an image to start")
                }
            }

            if (enhancementState is NetworkResult.Loading) {
                CircularProgressIndicator()
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (enhancementState is NetworkResult.Error) {
            Text(
                text = (enhancementState as NetworkResult.Error).message ?: "Error",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = { galleryLauncher.launch("image/*") }) {
                Text(if (selectedImageUri == null) "Select Image" else "Change Image")
            }

            if (selectedImageUri != null && enhancementState !is NetworkResult.Loading && enhancementState !is NetworkResult.Success) {
                Button(
                    onClick = { 
                        // Simplified check, normally depends on user viewmodel or state
                        viewModel.enhanceImage() 
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Enhance Now")
                }
            }
        }
    }
}

```

### MediaStoreSaver.kt
`app/src/main/java/com/clarityboost/app/utils/MediaStoreSaver.kt`
```kotlin
package com.clarityboost.app.utils

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreSaver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private fun checkLegacyStoragePermission() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            if (permission != PackageManager.PERMISSION_GRANTED) {
                throw SecurityException("WRITE_EXTERNAL_STORAGE permission required for Android 9 and below")
            }
        }
    }

    fun saveImageToGallery(file: File, displayName: String): Result<Uri> {
        return try {
            checkLegacyStoragePermission()
            
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AIEnhancer")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "AIEnhancer")
                    if (!dir.exists()) dir.mkdirs()
                    put(MediaStore.MediaColumns.DATA, File(dir, displayName).absolutePath)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val uri = resolver.insert(collection, contentValues) ?: throw Exception("Failed to create MediaStore entry")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }

            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveVideoToGallery(file: File, displayName: String): Result<Uri> {
        return try {
            checkLegacyStoragePermission()

            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AIEnhancer")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "AIEnhancer")
                    if (!dir.exists()) dir.mkdirs()
                    put(MediaStore.MediaColumns.DATA, File(dir, displayName).absolutePath)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val uri = resolver.insert(collection, contentValues) ?: throw Exception("Failed to create MediaStore entry")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }

            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

```

### ResultViewModel.kt
`app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt`
```kotlin
package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.analytics.PerformanceDashboardHelper
import com.google.firebase.perf.metrics.Trace
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.utils.DownloadManager
import com.clarityboost.app.utils.ShareManager
import com.clarityboost.app.ads.AdManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import com.clarityboost.app.ads.SmartInterstitialManager
import com.clarityboost.app.data.billing.BillingManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

sealed class JobUiState {
    object Loading : JobUiState()
    data class Processing(val progress: Int, val job: ProcessingHistory) : JobUiState()
    data class Completed(val job: ProcessingHistory) : JobUiState()
    data class Failed(val error: String, val job: ProcessingHistory?) : JobUiState()
}

sealed class DownloadState {
    object IDLE : DownloadState()
    data class DOWNLOADING(val progress: Int) : DownloadState()
    object SAVED : DownloadState()
    data class ERROR(val message: String) : DownloadState()
}

@HiltViewModel
class ResultViewModel @Inject constructor(
    private val repository: ProcessingHistoryRepository,
    private val downloadManager: DownloadManager,
    private val shareManager: ShareManager,
    private val watermarkManager: com.clarityboost.app.utils.WatermarkManager,
    val adManager: AdManager,
    private val performanceTracker: PerformanceTracker,
    val smartInterstitialManager: SmartInterstitialManager,
    val billingManager: BillingManager
) : ViewModel() {

    private val _jobState = MutableStateFlow<JobUiState>(JobUiState.Loading)
    val jobState: StateFlow<JobUiState> = _jobState.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.IDLE)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()
    
    private val _hasWatermarkRemoved = MutableStateFlow(false)
    val hasWatermarkRemoved: StateFlow<Boolean> = _hasWatermarkRemoved.asStateFlow()

    private var currentJobId: String? = null
    
    private var queueTrace: Trace? = null
    private var processingTrace: Trace? = null
    private var lastStatus: String? = null

    init {
        checkUserWatermarkStatus()
    }
    
    fun checkUserWatermarkStatus() {
        val auth = FirebaseAuth.getInstance()
        val userId = auth.currentUser?.uid ?: return
        val firestore = FirebaseFirestore.getInstance()
        firestore.collection("users").document(userId)
            .get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    _hasWatermarkRemoved.value = doc.getBoolean("watermarkRemoved") ?: false
                }
            }
    }

    fun loadJob(jobId: String) {
        currentJobId = jobId
        viewModelScope.launch {
            repository.observeJob(jobId).collect { job ->
                if (job == null) {
                    _jobState.value = JobUiState.Failed("Job not found", null)
                } else {
                    // Performance tracing logic
                    if (lastStatus == null) {
                        if (job.status.lowercase() == "queued" || job.status.lowercase() == "uploading") {
                            queueTrace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_ENHANCEMENT_QUEUE_WAIT)
                        } else if (job.status.lowercase() == "processing") {
                            processingTrace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_ENHANCEMENT_PROCESSING)
                        }
                    } else if (lastStatus != job.status) {
                        if (job.status.lowercase() == "processing") {
                            queueTrace?.let { performanceTracker.stopTrace(it) }
                            queueTrace = null
                            processingTrace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_ENHANCEMENT_PROCESSING)
                        } else if (job.status.lowercase() == "completed" || job.status.lowercase() == "failed") {
                            queueTrace?.let { performanceTracker.stopTrace(it) }
                            processingTrace?.let { performanceTracker.stopTrace(it) }
                            queueTrace = null
                            processingTrace = null
                        }
                    }
                    lastStatus = job.status
                    
                    when (job.status.lowercase()) {
                        "queued", "processing", "uploading" -> {
                            _jobState.value = JobUiState.Processing(job.progress, job)
                        }
                        "completed" -> {
                            if (_jobState.value !is JobUiState.Completed) {
                                viewModelScope.launch {
                                    kotlinx.coroutines.delay(500L)
                                    smartInterstitialManager.checkAndTriggerPrompt()
                                }
                            }
                            _jobState.value = JobUiState.Completed(job)
                        }
                        "failed" -> {
                            _jobState.value = JobUiState.Failed(job.errorMessage ?: "Unknown error", job)
                        }
                    }
                }
            }
        }
    }

    fun downloadToGallery(userId: String, isVideo: Boolean, isLocalJob: Boolean = false) {
        val jobId = currentJobId ?: return
        if (isLocalJob) {
            _downloadState.value = DownloadState.SAVED
            return
        }
        viewModelScope.launch {
            _downloadState.value = DownloadState.DOWNLOADING(0)
            
            // Launch a secondary coroutine to track progress
            launch {
                downloadManager.downloadProgressFlow.collect { progress ->
                    if (progress.totalBytes > 0) {
                        val pct = (progress.bytesDownloaded * 100 / progress.totalBytes).toInt()
                        if (_downloadState.value is DownloadState.DOWNLOADING) {
                            _downloadState.value = DownloadState.DOWNLOADING(pct)
                        }
                    }
                }
            }
            
            val result = downloadManager.downloadToGallery(jobId, userId, isVideo)
            if (result.isSuccess) {
                _downloadState.value = DownloadState.SAVED
            } else {
                _downloadState.value = DownloadState.ERROR(result.exceptionOrNull()?.message ?: "Failed to save")
            }
        }
    }

    private fun processShareWithWatermark(uri: Uri, context: Context, isVideo: Boolean, shareAction: (Uri) -> Unit) {
        if (isVideo) {
            shareAction(uri)
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val isPremium = adManager.isPremiumUser.first()
            if (isPremium) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    shareAction(uri)
                }
            } else {
                try {
                    val originalBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                        android.graphics.ImageDecoder.decodeBitmap(source)
                    } else {
                        android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    val watermarkedBitmap = watermarkManager.addWatermark(originalBitmap)
                    val outputDir = java.io.File(context.cacheDir, "share_watermarks")
                    outputDir.mkdirs()
                    val tempFile = java.io.File.createTempFile("share_", ".jpg", outputDir)
                    java.io.FileOutputStream(tempFile).use { out ->
                        watermarkedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    val tempUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", tempFile)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(tempUri)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(uri) // fallback
                    }
                }
            }
        }
    }

    fun shareImage(uri: Uri, context: Context, isVideo: Boolean) {
        processShareWithWatermark(uri, context, isVideo) { finalUri ->
            if (isVideo) {
                shareManager.shareVideo(finalUri, context)
            } else {
                shareManager.shareImage(finalUri, context)
            }
        }
    }

    fun shareToWhatsApp(uri: Uri, context: Context) {
        processShareWithWatermark(uri, context, false) { finalUri ->
            shareManager.shareToWhatsApp(finalUri, context)
        }
    }

    fun shareToInstagram(uri: Uri, context: Context) {
        processShareWithWatermark(uri, context, false) { finalUri ->
            shareManager.shareToInstagram(finalUri, context)
        }
    }

    fun toggleFavorite(jobId: String, currentStatus: Boolean) {
        viewModelScope.launch {
            repository.toggleFavorite(jobId, !currentStatus)
        }
    }

    fun cancelJob() {
        if (currentJobId == null) return
        // Implement cancel/refund logic
    }

    fun retryJob() {
        // Implement retry logic (refund credit, requeue, etc)
        // Or trigger a new intent to restart flow
    }
}

```

### ResultScreen.kt
`app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt`
```kotlin
package com.clarityboost.app.presentation.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.clarityboost.app.presentation.components.BeforeAfterSlider
import com.clarityboost.app.presentation.components.InlineVideoPlayer
import com.clarityboost.app.presentation.viewmodel.DownloadState
import com.clarityboost.app.presentation.viewmodel.JobUiState
import com.clarityboost.app.presentation.viewmodel.ResultViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

import com.clarityboost.app.presentation.components.WatermarkRemovalBanner
import com.clarityboost.app.presentation.components.InterstitialPromptBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    navController: NavController,
    jobId: String,
    viewModel: ResultViewModel = hiltViewModel()
) {
    val jobState by viewModel.jobState.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()
    val showPrompt by viewModel.smartInterstitialManager.showPrompt.collectAsState()
    val hasWatermarkRemoved by viewModel.hasWatermarkRemoved.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    LaunchedEffect(jobId) {
        viewModel.loadJob(jobId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Enhancement Result") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (jobState is JobUiState.Completed) {
                        val job = (jobState as JobUiState.Completed).job
                        IconButton(onClick = { viewModel.toggleFavorite(jobId, job.isFavorited) }) {
                            Icon(
                                imageVector = if (job.isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (job.isFavorited) Color.Red else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Trigger interstitial ad when saved successfully
            LaunchedEffect(downloadState) {
                if (downloadState is DownloadState.SAVED) {
                    // activity is already defined above
                    if (activity != null) {
                        viewModel.adManager.showInterstitialAd(activity) {}
                    }
                }
            }
            when (jobState) {
                is JobUiState.Loading -> {
                    Spacer(modifier = Modifier.height(100.dp))
                    CircularProgressIndicator()
                }
                is JobUiState.Processing -> {
                    // We shouldn't see this anymore because of ProcessingProgressScreen
                    Spacer(modifier = Modifier.height(100.dp))
                    CircularProgressIndicator()
                }
                is JobUiState.Completed -> {
                    val completedState = jobState as JobUiState.Completed
                    val job = completedState.job

                    // Success Sparkle Animation
                    val sparkleComposition by rememberLottieComposition(LottieCompositionSpec.Asset("success_sparkles.json"))
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        LottieAnimation(
                            composition = sparkleComposition,
                            iterations = 1,
                            modifier = Modifier.size(150.dp)
                        )
                    }

                    // Before/After Area
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(400.dp)
                            .padding(16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        if (job.fileType == "video") {
                            InlineVideoPlayer(
                                uri = android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            BeforeAfterSlider(
                                beforeImageUrl = if (job.isLocalJob && job.originalLocalUri != null) job.originalLocalUri else job.originalFileUrl,
                                afterImageUrl = if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: "",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        
                        // Quality Badge
                        com.clarityboost.app.presentation.screens.components.EnhancementQualityBadge(
                            fileType = job.fileType,
                            enhancementType = job.enhancementType,
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        )
                    }

                    // Stats Strip
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        val enhancementBadgeText = when (job.enhancementType.uppercase()) {
                            "AUTO" -> "Auto Enhanced"
                            "SHARPEN" -> "Sharpened"
                            "DENOISE" -> "Denoised"
                            "UPSCALE_2X" -> "2x Upscaled"
                            "UPSCALE_4X" -> "4x Super Res"
                            "COLORIZE" -> "Colorized"
                            "RESTORE_FACE" -> "Face Restored"
                            "HDR_BOOST" -> "HDR Boosted"
                            "LOW_LIGHT" -> "Low Light Enhanced"
                            "PORTRAIT_ENHANCE" -> "Portrait Enhanced"
                            else -> job.enhancementType.replace("_", " ").lowercase().split(" ").joinToString(" ") { word ->
                                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
                            }
                        }

                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val processingTimeSec = (job.processingTimeMs ?: 0L) / 1000
                                Text(
                                    text = "⚡ Enhanced in ${if (processingTimeSec > 0) processingTimeSec else 1}s", 
                                    style = MaterialTheme.typography.bodyMedium, 
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = enhancementBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Lock, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(16.dp), 
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "🔒 Processed on your device", 
                                    style = MaterialTheme.typography.bodySmall, 
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Action Buttons
                    Button(
                        onClick = { if (job.isLocalJob) { android.widget.Toast.makeText(context, "Already saved to gallery", android.widget.Toast.LENGTH_SHORT).show() } else { viewModel.downloadToGallery(currentUser?.uid ?: "", job.fileType == "video", job.isLocalJob) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        when (downloadState) {
                            is DownloadState.DOWNLOADING -> {
                                val progress = (downloadState as DownloadState.DOWNLOADING).progress
                                Text("Downloading... $progress%")
                            }
                            is DownloadState.SAVED -> {
                                Text("Saved to Gallery \u2713") // Checkmark
                            }
                            is DownloadState.ERROR -> {
                                Text("Error, Try Again")
                            }
                            else -> {
                                Text("Download to Gallery")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    
                    if (!hasWatermarkRemoved && !viewModel.adManager.isPremiumUser.collectAsState(initial = false).value) {
                        WatermarkRemovalBanner(
                            billingManager = viewModel.billingManager,
                            onPurchaseSuccess = { viewModel.checkUserWatermarkStatus() }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    OutlinedButton(
                        onClick = { viewModel.shareImage(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context, job.fileType == "video") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Text("Share")
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { viewModel.shareToWhatsApp(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text("WhatsApp")
                        }

                        Button(
                            onClick = { viewModel.shareToInstagram(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            contentPadding = PaddingValues(),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .background(
                                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFFf09433), Color(0xFFe6683c), 
                                            Color(0xFFdc2743), Color(0xFFcc2366), 
                                            Color(0xFFbc1888)
                                        )
                                    ),
                                    shape = RoundedCornerShape(50)
                                )
                        ) {
                            Text("Instagram")
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    TextButton(onClick = { 
                        navController.navigate("enhance_selection") {
                            popUpTo("home_screen")
                        }
                    }) {
                        Text("Enhance Another Image")
                    }
                    
                    Spacer(modifier = Modifier.height(32.dp))
                }
                is JobUiState.Failed -> {
                    val failedState = jobState as JobUiState.Failed
                    
                    Spacer(modifier = Modifier.height(60.dp))
                    
                    // Error illustration placeholder
                    Box(modifier = Modifier.size(150.dp).background(Color.Red.copy(alpha = 0.2f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Text("!", style = MaterialTheme.typography.displayLarge, color = Color.Red)
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Text(
                        text = "Enhancement Failed",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = failedState.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    
                    Spacer(modifier = Modifier.height(48.dp))
                    
                    Button(
                        onClick = { viewModel.retryJob() },
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)
                    ) {
                        Text("Try Again")
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedButton(
                        onClick = { 
                            val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                data = android.net.Uri.parse("mailto:support@clarityboost.com")
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Support Request - Job $jobId")
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)
                    ) {
                        Text("Contact Support")
                    }
                }
            } // Close when
            } // Close Column
            
            InterstitialPromptBanner(
                isVisible = showPrompt,
                onWatchClick = {
                    if (activity != null) {
                        viewModel.smartInterstitialManager.showAd(activity)
                    }
                },
                onDismissClick = {
                    viewModel.smartInterstitialManager.dismissPrompt()
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

```

### FileStorageManager.kt
`app/src/main/java/com/clarityboost/app/data/storage/FileStorageManager.kt`
```kotlin
package com.clarityboost.app.data.storage

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles Firebase Storage folder architecture according to Phase 4 setup.
 */
@Singleton
class FileStorageManager @Inject constructor(
    private val firebaseStorage: FirebaseStorage,
    private val auth: FirebaseAuth
) {
    
    private fun getUserId(): String {
        return auth.currentUser?.uid ?: throw IllegalStateException("User not logged in")
    }

    /**
     * Uploads the raw file to `originals/{userId}/{jobId}/original.{ext}`
     */
    suspend fun uploadOriginalFile(jobId: String, uri: Uri, extension: String = "jpg"): String {
        val userId = getUserId()
        val path = "originals/$userId/$jobId/original.$extension"
        val storageRef = firebaseStorage.reference.child(path)
        
        val metadata = StorageMetadata.Builder()
            .setContentType(if (extension == "mp4") "video/mp4" else "image/jpeg")
            .build()
            
        storageRef.putFile(uri, metadata).await()
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Gets the download URL for the enhanced file which is written by Cloud Functions.
     * Path: `enhanced/{userId}/{jobId}/enhanced.{ext}`
     */
    suspend fun getEnhancedFileUrl(jobId: String, extension: String = "jpg"): String {
        val userId = getUserId()
        val path = "enhanced/$userId/$jobId/enhanced.$extension"
        val storageRef = firebaseStorage.reference.child(path)
        
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Gets the download URL for the generated thumbnail.
     * Path: `thumbnails/{userId}/{jobId}/thumb.jpg`
     */
    suspend fun getThumbnailUrl(jobId: String): String {
        val userId = getUserId()
        val path = "thumbnails/$userId/$jobId/thumb.jpg"
        val storageRef = firebaseStorage.reference.child(path)
        
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Uploads user profile photo to `avatars/{userId}/avatar.jpg`
     */
    suspend fun uploadAvatar(uri: Uri): String {
        val userId = getUserId()
        val path = "avatars/$userId/avatar.jpg"
        val storageRef = firebaseStorage.reference.child(path)
        
        val metadata = StorageMetadata.Builder()
            .setContentType("image/jpeg")
            .build()
            
        storageRef.putFile(uri, metadata).await()
        return storageRef.downloadUrl.await().toString()
    }

    /**
     * Simulates a chunked upload using temp paths.
     * Path: `temp/{userId}/{sessionId}/chunk_{index}`
     */
    suspend fun uploadChunk(sessionId: String, chunkIndex: Int, chunk: ByteArray) {
        val userId = getUserId()
        val path = "temp/$userId/$sessionId/chunk_$chunkIndex"
        val storageRef = firebaseStorage.reference.child(path)
        
        storageRef.putBytes(chunk).await()
    }
}

```

### CacheCleanupManager.kt
`app/src/main/java/com/clarityboost/app/utils/CacheCleanupManager.kt`
```kotlin
package com.clarityboost.app.utils

import android.content.Context
import coil.imageLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import coil.annotation.ExperimentalCoilApi

@OptIn(ExperimentalCoilApi::class)
@Singleton
class CacheCleanupManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun clearImageCache(): Result<Long> {
        return try {
            var freed: Long = 0
            val diskCache = context.imageLoader.diskCache
            if (diskCache != null) {
                freed += diskCache.size
                diskCache.clear()
            }
            Result.success(freed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearVideoCache(): Result<Long> {
        return try {
            val videoCacheDir = File(context.cacheDir, "compressed_videos")
            val size = getFolderSize(videoCacheDir)
            if (videoCacheDir.exists()) {
                videoCacheDir.deleteRecursively()
            }
            Result.success(size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearAllCache(): Result<Long> {
        return try {
            var totalFreed: Long = 0
            val imgRes = clearImageCache()
            if (imgRes.isSuccess) {
                totalFreed += imgRes.getOrDefault(0L)
            }
            val vidRes = clearVideoCache()
            if (vidRes.isSuccess) {
                totalFreed += vidRes.getOrDefault(0L)
            }
            
            // Clear other temp folders
            val tempDir = context.cacheDir
            if (tempDir.exists() && tempDir.isDirectory) {
                tempDir.listFiles()?.forEach { file ->
                    if (file.isFile && (file.name.startsWith("comp_") || 
                        file.name.startsWith("compressed_") || 
                        file.name.startsWith("thumb_") || 
                        file.name.startsWith("enhanced_") ||
                        file.name.startsWith("share_"))) {
                        val size = file.length()
                        if (file.delete()) {
                            totalFreed += size
                        }
                    }
                }
            }

            Result.success(totalFreed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getOldTempFiles(): List<File> {
        val oldFiles = mutableListOf<File>()
        val oneDayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        
        val tempDir = context.cacheDir
        if (tempDir.exists() && tempDir.isDirectory) {
            traverseAndFindOld(tempDir, oneDayAgo, oldFiles)
        }
        return oldFiles
    }
    
    private fun traverseAndFindOld(dir: File, threshold: Long, result: MutableList<File>) {
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                traverseAndFindOld(file, threshold, result)
            } else {
                if (file.lastModified() < threshold) {
                    result.add(file)
                }
            }
        }
    }

    fun getFolderSize(file: File): Long {
        var size: Long = 0
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                size += getFolderSize(child)
            }
        } else {
            size = file.length()
        }
        return size
    }

    fun enforceStorageLimits() {
        val enhancedDir = File(context.cacheDir, "enhanced")
        val videoOutDir = File(context.cacheDir, "video_out")
        val videoInDir = File(context.cacheDir, "video_in")
        
        var enhancedSize = if (enhancedDir.exists()) getFolderSize(enhancedDir) else 0L
        val limit = 100L * 1024 * 1024
        val targetSize = 50L * 1024 * 1024
        
        if (enhancedSize > limit) {
            val allFiles = enhancedDir.listFiles()?.toMutableList() ?: mutableListOf()
            allFiles.sortBy { it.lastModified() }
            for (file in allFiles) {
                if (enhancedSize <= targetSize) break
                val size = file.length()
                if (file.delete()) {
                    enhancedSize -= size
                }
            }
        }
    }
    fun cleanInputTempFile(uri: android.net.Uri) {
        val filePath = uri.path ?: return
        val file = File(filePath)
        // Only delete if it's inside our cache directory
        if (file.absolutePath.startsWith(context.cacheDir.absolutePath)) {
            if (file.exists()) {
                file.delete()
            }
        }
    }
}

```

### FileCleanupWorker.kt
`app/src/main/java/com/clarityboost/app/worker/FileCleanupWorker.kt`
```kotlin
package com.clarityboost.app.worker

import android.content.Context
import android.os.Bundle
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.clarityboost.app.utils.CacheCleanupManager
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class FileCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val cacheCleanupManager: CacheCleanupManager,
    private val analytics: FirebaseAnalytics
) : CoroutineWorker(context, params) {

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun doWork(): Result {
        return try {
            var totalFreed = 0L
            
            // Delete old temp files older than 24 hours
            val oldFiles = cacheCleanupManager.getOldTempFiles()
            for (file in oldFiles) {
                val size = file.length()
                if (file.delete()) {
                    totalFreed += size
                }
            }
            
            // Delete Coil cache entries older than 30 days
            val coilCacheDir = applicationContext.imageLoader.diskCache?.directory?.toFile()
            if (coilCacheDir != null && coilCacheDir.exists()) {
                val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                coilCacheDir.listFiles()?.forEach { file ->
                    if (file.lastModified() < thirtyDaysAgo) {
                        val size = file.length()
                        if (file.delete()) {
                            totalFreed += size
                        }
                    }
                }
            }

            // Log cleanup stats to Firebase Analytics
            val bundle = Bundle().apply {
                putLong("freed_bytes", totalFreed)
            }
            analytics.logEvent("cache_cleanup_run", bundle)

            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure()
        }
    }
}

fun scheduleCacheCleanup(context: Context) {
    val constraints = androidx.work.Constraints.Builder()
        .setRequiresDeviceIdle(true)
        .setRequiresCharging(true)
        .build()
        
    val request = PeriodicWorkRequestBuilder<FileCleanupWorker>(7, TimeUnit.DAYS)
        .setConstraints(constraints)
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "FileCleanupWorker", 
        ExistingPeriodicWorkPolicy.KEEP, 
        request
    )
}

```

### ApiService.kt
`app/src/main/java/com/clarityboost/app/data/remote/ApiService.kt`
```kotlin
package com.clarityboost.app.data.remote

import com.clarityboost.app.data.model.EnhancementRequest
import com.clarityboost.app.data.model.EnhancementResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Body
import retrofit2.http.Path

interface ApiService {
    @POST("enhance")
    suspend fun enhanceMedia(@Body request: EnhancementRequest): Response<EnhancementResponse>
    
    @GET("enhance/status/{id}")
    suspend fun getEnhancementStatus(@Path("id") id: String): Response<EnhancementResponse>
}

```

### EnhancementRequest.kt
`app/src/main/java/com/clarityboost/app/data/model/EnhancementRequest.kt`
```kotlin
package com.clarityboost.app.data.model

data class EnhancementRequest(
    val imageUrl: String,
    val enhancementType: String = "upscale"
)

```

### EnhancementResponse.kt
`app/src/main/java/com/clarityboost/app/data/model/EnhancementResponse.kt`
```kotlin
package com.clarityboost.app.data.model

data class EnhancementResponse(
    val id: String,
    val originalUrl: String,
    val enhancedUrl: String,
    val status: String
)

```

### NetworkModule.kt
`app/src/main/java/com/clarityboost/app/di/NetworkModule.kt`
```kotlin
package com.clarityboost.app.di

import com.clarityboost.app.data.remote.ApiService
import com.clarityboost.app.utils.Constants
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Cache
import java.io.File
import okhttp3.Interceptor

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (com.clarityboost.app.BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        
        val cacheSize = 10L * 1024 * 1024 // 10 MB
        val cache = Cache(File(context.cacheDir, "http_cache"), cacheSize)

        return OkHttpClient.Builder()
            .cache(cache)
            .addInterceptor(loggingInterceptor)
            .addInterceptor(com.clarityboost.app.error.NetworkErrorInterceptor())
            // OkHttp handles Gzip decryption automatically if you don't add your own Accept-Encoding header, 
            // but for sending compressed bodies, you'd add a custom interceptor.
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept-Encoding", "gzip")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideApiService(retrofit: Retrofit): ApiService {
        return retrofit.create(ApiService::class.java)
    }
}

```

### UploadWorker.kt
`app/src/main/java/com/clarityboost/app/worker/UploadWorker.kt`
```kotlin
package com.clarityboost.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.utils.UploadManager
import com.clarityboost.app.utils.StorageUsageTracker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import java.io.File

@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val uploadManager: UploadManager,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storageUsageTracker: StorageUsageTracker
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString("jobId") ?: return Result.failure()
        val fileUriString = inputData.getString("fileUri") ?: return Result.failure()
        val extension = inputData.getString("extension") ?: "jpg"
        
        val uri = Uri.parse(fileUriString)
        val userId = auth.currentUser?.uid ?: return Result.failure()
        
        val fileSizeBytes = uri.path?.let { File(it).length() } ?: 0L
        val storagePath = "originals/$userId/$jobId/original.$extension"

        return try {
            val uploadNotificationManager = com.clarityboost.app.notification.UploadProgressNotificationManager(applicationContext)
            val notification = uploadNotificationManager.buildUploadProgressNotification(0f, "Image_$jobId")
            setForeground(androidx.work.ForegroundInfo(id.hashCode(), notification))
            setProgress(workDataOf("progress" to 0f))
            
            // Limit enforcement logic - fails work if limit exceeded
            val isPremium = firestore.collection("users").document(userId).get().await().getBoolean("isPremium") ?: false
            val storageLimit = if (isPremium) 5L * 1024 * 1024 * 1024 else 500L * 1024 * 1024
            val currentStorage = storageUsageTracker.getCloudStorageUsedOnce(userId)
            
            if (currentStorage + fileSizeBytes > storageLimit) {
                // Return failure with limit exceeded error so UI can show dialog
                updateJobStatus(jobId, userId, "UPLOAD_FAILED", "STORAGE_LIMIT_EXCEEDED")
                return Result.failure(workDataOf("error" to "STORAGE_LIMIT_EXCEEDED"))
            }

            // Wait for upload
            val result = uploadManager.uploadFile(jobId, uri, storagePath) { progress ->
                setProgressAsync(workDataOf("progress" to progress))
            }
            
            if (result.isSuccess) {
                // Update storage usage bytes in Firestore
                storageUsageTracker.updateCloudStorageUsed(userId, fileSizeBytes)

                // Create Firestore job document and trigger enhancement queue
                val downloadUrl = result.getOrNull()
                val jobData = hashMapOf(
                    "id" to jobId,
                    "userId" to userId,
                    "originalUrl" to downloadUrl,
                    "status" to "QUEUED",
                    "originalSizeBytes" to fileSizeBytes,
                    "softDeleted" to false,
                    "createdAt" to com.google.firebase.Timestamp.now()
                )
                
                firestore.collection("jobs").document(jobId).set(jobData).await()
                
                Result.success(workDataOf("downloadUrl" to downloadUrl))
            } else {
                updateJobStatus(jobId, userId, "UPLOAD_FAILED", result.exceptionOrNull()?.message)
                if (runAttemptCount < 3) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        } catch (e: Exception) {
            updateJobStatus(jobId, userId, "UPLOAD_FAILED", e.message)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    private suspend fun updateJobStatus(jobId: String, userId: String, status: String, errorMsg: String?) {
        try {
            val updateData = mutableMapOf<String, Any>("status" to status)
            if (errorMsg != null) {
                updateData["error"] = errorMsg
            }
            firestore.collection("jobs").document(jobId).update(updateData).await()
        } catch (e: Exception) {
            // Document might not exist yet, so we set it
            val jobData = hashMapOf(
                "id" to jobId,
                "userId" to userId,
                "status" to status,
                "error" to (errorMsg ?: "Unknown error"),
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            firestore.collection("jobs").document(jobId).set(jobData).await()
        }
    }
}

```

### build.gradle.kts
`app/build.gradle.kts`
```gradle
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp") version "2.0.21-1.0.25"
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.clarityboost.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aistudio.clarityboost.xyza"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/6300978111\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
        buildConfigField("boolean", "CLOUD_AI_ENABLED", "true")
        buildConfigField("boolean", "LOCAL_AI_ENABLED", "true")
        buildConfigField("boolean", "CLOUD_STORAGE_FOR_MEDIA", "false")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-text-google-fonts")
    
    // Hilt
    implementation("com.google.dagger:hilt-android:2.51.1")
    ksp("com.google.dagger:hilt-compiler:2.51.1")
    
    // Media3 / ExoPlayer
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    // Lottie & Glide
    implementation("com.airbnb.android:lottie-compose:6.4.0")
    implementation("com.github.bumptech.glide:glide:4.16.0")

    // MLKit Face Detection
    implementation("androidx.hilt:hilt-work:1.2.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.google.android.gms:play-services-ads:23.3.0")
    implementation("com.google.android.play:app-update-ktx:2.1.0")
    implementation("com.google.android.play:review-ktx:2.0.1")
    implementation("com.google.android.ump:user-messaging-platform:3.0.0")
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-functions")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-perf")
    implementation("com.google.firebase:firebase-config")
    implementation("com.google.firebase:firebase-storage")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.credentials:credentials:1.3.0-rc01")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0-rc01")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.jakewharton.timber:timber:5.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    implementation("com.android.billingclient:billing-ktx:7.1.1")
    implementation("com.google.protobuf:protobuf-javalite:3.25.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.datastore:datastore:1.1.1")
    implementation("org.opencv:opencv:4.9.0")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.17.1")
    
    // OpenCV
    
    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

```

### settings.gradle.kts
`settings.gradle.kts`
```gradle
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ClarityBoost"
include(":app")

```

### AndroidManifest.xml
`app/src/main/AndroidManifest.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools"
    package="com.clarityboost.app">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
    <uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" tools:ignore="ScopedStorage" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />

    <application
        android:name=".ClarityBoostApp"
        android:allowBackup="true"
        android:hardwareAccelerated="true"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.ClarityBoost">
        
        <property android:name="android.adservices.AD_SERVICES_CONFIG" android:resource="@xml/gma_ad_services_config" tools:replace="android:resource" />

        <!-- AdMob App ID required by Google Mobile Ads SDK -->
        <meta-data
            android:name="com.google.android.gms.ads.APPLICATION_ID"
            android:value="ca-app-pub-3940256099942544~3347511713" />

        <meta-data
            android:name="firebase_performance_collection_enabled"
            android:value="false" />
        <meta-data
            android:name="firebase_performance_collection_deactivated"
            android:value="true" />

        <service
            android:name="androidx.work.impl.foreground.SystemForegroundService"
            android:foregroundServiceType="dataSync"
            tools:node="merge" />

        <provider
            android:name="androidx.startup.InitializationProvider"
            android:authorities="${applicationId}.androidx-startup"
            android:exported="false"
            tools:node="merge">
            <meta-data
                android:name="androidx.work.WorkManagerInitializer"
                android:value="androidx.startup"
                tools:node="remove" />
            <meta-data
                android:name="com.clarityboost.app.data.enhancement.OpenCvInitializer"
                android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.FirebaseAppInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.TimberInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.CrashlyticsInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.AnalyticsInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.AdMobInitializer" android:value="androidx.startup" />
            <meta-data android:name="com.clarityboost.app.initializer.RemoteConfigInitializer" android:value="androidx.startup" />

        </provider>

        <activity
            android:name=".presentation.MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>

```


### CURRENT OFFLINE PIPELINE
1. **Image Selection:** `EnhanceScreen.kt` launches an `ActivityResultContracts.GetContent()` via `FilePickerManager.kt` to select an image.
2. **ViewModel Handling:** `EnhancementSelectionViewModel.kt` receives the URI, handles permission/credits via `gatekeeper`, and enqueues the `ImageEnhancementWorker` via `WorkManager`. `StartEnhancementUseCase` registers the job in Firestore.
3. **WorkManager Execution:** `ImageEnhancementWorker.kt` runs in the background. It updates the Foreground notification, fetches device capabilities, and calls `LocalImageEnhancer.enhance()`.
4. **Enhancement (Local):** `LocalImageEnhancer.kt` orchestrates the process:
    - Analyzes the scene using `SceneAnalyzer.kt` (detects faces, low light, resolution).
    - If faces are present, uses `OrtFaceRestorer.kt` (ONNX GFPGAN).
    - If upscale is requested, uses `OrtUpscaler.kt` (ONNX Real-ESRGAN).
    - Applies OpenCV filters (`EnhancementAlgorithms.kt`) for CLAHE, unsharp mask, etc.
    - Saves the result to a local cache directory.
5. **Output:** `LocalImageEnhancer` returns the File path. `ImageEnhancementWorker` updates the UI state via `LocalProcessingPipeline`.
6. **Saving:** `ResultScreen.kt` allows the user to save. `ResultViewModel.kt` calls `MediaStoreSaver.saveImageToGallery()` which writes it to the public `Pictures` directory using `MediaStore`.
7. **Cleanup:** `FileCleanupWorker.kt` (and `CacheCleanupManager.kt`) periodically delete old files from the cache directories.

### CURRENT ONLINE PIPELINE
- **Execution Sequence:** Currently **ORPHANED/STUBBED**.
- `ApiService.kt` defines a Retrofit interface with `@POST("enhance")` to send an `EnhancementRequest` and receive an `EnhancementResponse`.
- `UploadWorker.kt` exists to upload original images to Firebase Storage (`FileStorageManager.kt`) and could conceptually pass the resulting URL to the backend.
- However, it is **not called** in the primary `EnhancementSelectionViewModel.kt` flow. The ViewModel exclusively queues `ImageEnhancementWorker` which hardcodes usage of `LocalImageEnhancer`. The network layer is entirely bypassed in the current build.

### MODEL INTEGRATION STATUS
- **realesrgan_x4.onnx**: **MISSING**. Referenced in `OrtUpscaler.kt` (expected at `app/src/main/assets/models/realesrgan_x4.onnx`), but the file does not exist.
- **gfpgan_v1.4.onnx**: **MISSING**. Referenced in `OrtFaceRestorer.kt` (expected at `app/src/main/assets/models/gfpgan_v1.4.onnx`), but the file does not exist.
- **esrgan_lite.tflite**: **DUMMY**. Exists at `app/src/main/assets/models/esrgan_lite.tflite` but is exactly 0 bytes. Currently unreferenced by the active ONNX pipeline.
- **ML Kit Face Detection**: **FUNCTIONAL**. Included in `build.gradle.kts`. Used dynamically in `SceneAnalyzer.kt` to detect face bounds.
- **OpenCV**: **FUNCTIONAL**. Initialized on startup (`OpenCvInitializer.kt`). Used extensively in `EnhancementAlgorithms.kt`.
