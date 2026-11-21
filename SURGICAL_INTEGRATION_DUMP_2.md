### app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt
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

### app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt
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

### app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt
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

### app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt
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

### app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt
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

### app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt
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

### app/src/main/java/com/clarityboost/app/domain/usecase/EnhancementUseCase.kt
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

### app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt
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

### app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt
```kotlin
package com.clarityboost.app.data.enhancement

import com.clarityboost.app.analytics.AnalyticsEvent
import com.clarityboost.app.analytics.AnalyticsManager
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class DeviceTier { LOW_END, MID_RANGE, HIGH_END }

data class ProcessingProfile(
    val imageResolutionLimit: Int,
    val sharpenStrength: Float,
    val textureRecoveryStrength: Float,
    val frequencySeparationEnabled: Boolean,
    val laplacianLevels: Int,
    val useTemporalVideoFilters: Boolean,
    val useEyeEnhancement: Boolean,
    val useAdvancedToneMapping: Boolean,
    val maxVideoResolution: Int,
    val useParallelProcessing: Boolean,
    val maxThreads: Int,
    val tier: DeviceTier,
    val tierLabel: String // "Basic" / "Standard" / "Premium"
)

@Singleton
class DeviceCapabilityManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val analyticsManager: AnalyticsManager
) {

    // SECTION 1 — RAM detection:
    private fun getRamGb(): Float = try {
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)
        memInfo.totalMem / (1024f * 1024f * 1024f) // Convert bytes → GB
    } catch (e: Exception) {
        4f // Safe default: assume 4GB = MID_RANGE
    }

    private fun getRamScore(): Int {
        val gb = getRamGb()
        return when {
            gb >= 8f -> 3   // HIGH_END
            gb >= 4f -> 2   // MID_RANGE
            else -> 1        // LOW_END
        }
    }

    // SECTION 2 — CPU cores detection:
    private fun getCpuCores(): Int = try {
        Runtime.getRuntime().availableProcessors()
    } catch (e: Exception) { 4 } // Safe default: 4 cores = MID_RANGE

    private fun getCpuScore(): Int {
        val cores = getCpuCores()
        return when {
            cores > 8 -> 3
            cores >= 6 -> 2
            else -> 1
        }
    }

    // SECTION 3 — Android Performance Class detection (API 31+):
    private fun getPerformanceClassScore(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when (Build.VERSION.MEDIA_PERFORMANCE_CLASS) {
                Build.VERSION_CODES.S -> 2       // Performance class 12 = MID_RANGE
                Build.VERSION_CODES.TIRAMISU -> 3 // Performance class 13 = HIGH_END
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> 3 // Performance class 14 = HIGH_END
                else -> 0  // Unknown or below class 12
            }
        } else {
            0  // Pre-S: ignore performance class
        }
    }

    // SECTION 4 — Thermal state detection:
    enum class ThermalState { COOL, WARM, HOT, SEVERE }

    fun getThermalState(): ThermalState = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val headroom = powerManager.getThermalHeadroom(5)
            when {
                headroom < 0f -> ThermalState.COOL     // Negative = no data = assume ok
                headroom < 0.2f -> ThermalState.SEVERE
                headroom < 0.4f -> ThermalState.HOT
                headroom < 0.65f -> ThermalState.WARM
                else -> ThermalState.COOL
            }
        } else {
            ThermalState.COOL  // Pre-Q: cannot measure, assume cool
        }
    } catch (e: Exception) { ThermalState.COOL } // Safe default: assume cool

    // SECTION 5 — Battery level detection:
    private fun getBatteryPercent(): Int = try {
        val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context.registerReceiver(null, intentFilter)
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) ((level.toFloat() / scale.toFloat()) * 100).toInt() else 100
    } catch (e: Exception) { 100 } // Safe default: assume full battery

    // SECTION 6 — GPU availability check:
    private fun hasGpuAcceleration(): Boolean = try {
        // Check if Vulkan is available (indicator of capable GPU)
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val configInfo = actManager.deviceConfigurationInfo
        // OpenGL ES 3.1+ = capable GPU for our purposes
        configInfo.reqGlEsVersion >= 0x00030001
    } catch (e: Exception) { false } // Safe default: assume no GPU

    // SECTION 7 — Compute base tier from scores:
    private fun computeBaseTier(): DeviceTier {
        val ramScore = getRamScore()
        val cpuScore = getCpuScore()
        val perfClassScore = getPerformanceClassScore()
        val hasGpu = hasGpuAcceleration()
        // Weighted composite score
        // RAM = most important (40%), CPU = (35%), PerfClass = (15%), GPU = (10%)
        val composite = (ramScore * 0.40 + cpuScore * 0.35 + perfClassScore * 0.15 + (if (hasGpu) 3 else 1) * 0.10)
        return when {
            composite >= 2.6 -> DeviceTier.HIGH_END
            composite >= 1.8 -> DeviceTier.MID_RANGE
            else -> DeviceTier.LOW_END
        }
    }

    // SECTION 8 — Apply thermal and battery adjustments:
    private fun applyAdjustments(baseTier: DeviceTier): DeviceTier {
        val thermal = getThermalState()
        val battery = getBatteryPercent()
        var tier = baseTier
        // Thermal downgrades
        tier = when (thermal) {
            ThermalState.SEVERE -> DeviceTier.LOW_END  // Force minimum
            ThermalState.HOT -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
            ThermalState.WARM -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE  // Only downgrade HIGH
                else -> tier  // Keep MID and LOW
            }
            ThermalState.COOL -> tier
        }
        // Battery downgrade
        if (battery in 1..19) {
            tier = when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
        }

        if (tier != baseTier) {
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleOccurred(
                originalTier = baseTier.name,
                downgradedToTier = tier.name,
                thermalState = thermal.name
            ))
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleCount)
        }
        return tier
    }

    // SECTION 9 — Build ProcessingProfile from tier:
    private fun buildProfile(tier: DeviceTier): ProcessingProfile {
        val profile = when (tier) {
            DeviceTier.LOW_END -> ProcessingProfile(
                imageResolutionLimit = 1440,
                sharpenStrength = 0.9f,
                textureRecoveryStrength = 0.8f,
                frequencySeparationEnabled = false,
                laplacianLevels = 2,
                useTemporalVideoFilters = false,
                useEyeEnhancement = false,
                useAdvancedToneMapping = false,
                maxVideoResolution = 720,
                useParallelProcessing = false,
                maxThreads = 2,
                tier = DeviceTier.LOW_END,
                tierLabel = "Basic"
            )
            DeviceTier.MID_RANGE -> ProcessingProfile(
                imageResolutionLimit = 2048,
                sharpenStrength = 1.15f,
                textureRecoveryStrength = 1.0f,
                frequencySeparationEnabled = true,
                laplacianLevels = 3,
                useTemporalVideoFilters = true,
                useEyeEnhancement = true,
                useAdvancedToneMapping = true,
                maxVideoResolution = 1080,
                useParallelProcessing = true,
                maxThreads = 4,
                tier = DeviceTier.MID_RANGE,
                tierLabel = "Standard"
            )
            DeviceTier.HIGH_END -> ProcessingProfile(
                imageResolutionLimit = 4032,   // ~12MP longest side
                sharpenStrength = 1.3f,
                textureRecoveryStrength = 1.2f,
                frequencySeparationEnabled = true,
                laplacianLevels = 5,
                useTemporalVideoFilters = true,
                useEyeEnhancement = true,
                useAdvancedToneMapping = true,
                maxVideoResolution = 2160,     // 4K
                useParallelProcessing = true,
                maxThreads = Runtime.getRuntime().availableProcessors(),
                tier = DeviceTier.HIGH_END,
                tierLabel = "Premium"
            )
        }
        // Validate — ensure no value is outside safe bounds
        return profile.copy(
            maxThreads = profile.maxThreads.coerceIn(1, 8),
            laplacianLevels = profile.laplacianLevels.coerceIn(1, 6),
            sharpenStrength = profile.sharpenStrength.coerceIn(0.5f, 2.0f),
            textureRecoveryStrength = profile.textureRecoveryStrength.coerceIn(0.5f, 1.5f),
            imageResolutionLimit = profile.imageResolutionLimit.coerceIn(720, 4032)
        )
    }

    // SECTION 10 — Public API with caching:
    // Cache profile for current session — re-evaluate if thermal changes
    private var cachedProfile: ProcessingProfile? = null
    private var cacheTimestampMs: Long = 0L
    private val CACHE_VALIDITY_MS = 30_000L // Re-evaluate every 30 seconds
    fun getProfile(): ProcessingProfile {
        return try {
            val now = System.currentTimeMillis()
            if (cachedProfile == null || (now - cacheTimestampMs) > CACHE_VALIDITY_MS) {
                val baseTier = computeBaseTier()
                val adjustedTier = applyAdjustments(baseTier)
                cachedProfile = buildProfile(adjustedTier)
                cacheTimestampMs = now
            }
            cachedProfile!!
        } catch (e: Exception) {
            android.util.Log.e("DeviceCapabilityManager", "Profile detection failed — using MID_RANGE default", e)
            buildProfile(DeviceTier.MID_RANGE)
        }
    }
    fun getTierLabel(): String = getProfile().tierLabel
    fun getCurrentTier(): DeviceTier = getProfile().tier
    // Force re-evaluation (called when thermal state changes)
    fun invalidateCache() { cachedProfile = null }
    // Diagnostic info for analytics
    fun getDiagnostics(): Map<String, Any> = mapOf(
        "ram_gb" to getRamGb(),
        "cpu_cores" to getCpuCores(),
        "battery_percent" to getBatteryPercent(),
        "thermal_state" to getThermalState().name,
        "has_gpu" to hasGpuAcceleration(),
        "selected_tier" to getCurrentTier().name
    )

    private var thermalThrottleCount = 0

    fun getThermalThrottleCount(): Int = thermalThrottleCount

    @RequiresApi(Build.VERSION_CODES.R)
    fun registerThermalListener() {
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            powerManager.addThermalStatusListener(java.util.concurrent.Executors.newSingleThreadExecutor()) { status ->
                val newThermal = when (status) {
                    PowerManager.THERMAL_STATUS_SEVERE,
                    PowerManager.THERMAL_STATUS_CRITICAL,
                    PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalState.SEVERE
                    PowerManager.THERMAL_STATUS_MODERATE -> ThermalState.HOT
                    PowerManager.THERMAL_STATUS_LIGHT -> ThermalState.WARM
                    else -> ThermalState.COOL
                }
                if (newThermal == ThermalState.HOT || newThermal == ThermalState.SEVERE) {
                    thermalThrottleCount++
                    invalidateCache()
                    android.util.Log.i("DeviceCapabilityManager", "Thermal state changed to $newThermal — cache invalidated")
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("DeviceCapabilityManager", "Thermal listener registration failed", e)
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun buildProfileForTest(tier: DeviceTier): ProcessingProfile = buildProfile(tier)

    @androidx.annotation.VisibleForTesting
    internal fun applyAdjustmentsForTest(
        baseTier: DeviceTier,
        thermalState: ThermalState,
        batteryPercent: Int
    ): DeviceTier {
        var tier = baseTier
        tier = when (thermalState) {
            ThermalState.SEVERE -> DeviceTier.LOW_END
            ThermalState.HOT -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
            ThermalState.WARM -> when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                else -> tier
            }
            ThermalState.COOL -> tier
        }
        if (batteryPercent in 1..19) {
            tier = when (tier) {
                DeviceTier.HIGH_END -> DeviceTier.MID_RANGE
                DeviceTier.MID_RANGE -> DeviceTier.LOW_END
                DeviceTier.LOW_END -> DeviceTier.LOW_END
            }
        }
        return tier
    }

    @androidx.annotation.VisibleForTesting
    internal fun forceExpireCache() { cacheTimestampMs = 0L }
}

```

### app/src/main/java/com/clarityboost/app/di/AppModule.kt
```kotlin
package com.clarityboost.app.di

import android.content.Context
import com.clarityboost.app.domain.media.ImageEnhancer
import com.clarityboost.app.domain.media.VideoProcessor
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    
    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager {
        return WorkManager.getInstance(context)
    }
    
    /* 
     * --- WORK MANAGER SETUP INSTRUCTIONS ---
     * 1. Register UploadWorker with Hilt WorkerFactory: Done via @HiltWorker on UploadWorker.kt
     * 2. HiltWorkerFactory configuration: Implemented in ClarityBoostApp.kt using Configuration.Provider
     * 
     * 3. How to enqueue and observe WorkManager progress in a ViewModel:
     * 
     * @HiltViewModel
     * class MyViewModel @Inject constructor(
     *     @ApplicationContext private val context: Context
     * ) : ViewModel() {
     * 
     *     fun startUpload(jobId: String, fileUri: String) {
     *         val constraints = Constraints.Builder()
     *             .setRequiredNetworkType(NetworkType.CONNECTED)
     *             .setRequiresBatteryNotLow(true)
     *             .build()
     *             
     *         val uploadWorkRequest = OneTimeWorkRequestBuilder<UploadWorker>()
     *             .setConstraints(constraints)
     *             .setInputData(workDataOf("jobId" to jobId, "fileUri" to fileUri))
     *             .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
     *             .build()
     *             
     *         WorkManager.getInstance(context).enqueue(uploadWorkRequest)
     *         
     *         // Observe progress
     *         WorkManager.getInstance(context)
     *             .getWorkInfoByIdLiveData(uploadWorkRequest.id)
     *             .observeForever { workInfo ->
     *                 if (workInfo != null && workInfo.state == WorkInfo.State.RUNNING) {
     *                     val progress = workInfo.progress.getFloat("progress", 0f)
     *                     // Update UI state with progress
     *                 }
     *             }
     *     }
     * }
     */

    @Provides
    @Singleton
    fun provideImageEnhancer(
        @ApplicationContext context: Context,
        localImageEnhancer: com.clarityboost.app.data.enhancement.LocalImageEnhancer
    ): ImageEnhancer {
        return ImageEnhancer(context, localImageEnhancer)
    }

    @Provides
    @Singleton
    fun provideVideoProcessor(
        @ApplicationContext context: Context,
        localVideoEnhancer: com.clarityboost.app.data.enhancement.LocalVideoEnhancer
    ): VideoProcessor {
        return VideoProcessor(context, localVideoEnhancer)
    }

    @Provides
    @Singleton
    fun provideEnhancementAlgorithms(): com.clarityboost.app.data.enhancement.EnhancementAlgorithms {
        return com.clarityboost.app.data.enhancement.EnhancementAlgorithms
    }
}

```

### app/build.gradle.kts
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

### app/src/main/AndroidManifest.xml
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

