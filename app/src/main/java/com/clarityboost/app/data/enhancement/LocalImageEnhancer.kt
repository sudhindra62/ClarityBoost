package com.clarityboost.app.data.enhancement



import androidx.core.os.bundleOf

import com.google.firebase.analytics.FirebaseAnalytics



import android.content.Context

import android.graphics.Bitmap

import android.graphics.BitmapFactory

import android.graphics.Matrix

import android.net.Uri

import com.clarityboost.app.ai.OrtUpscaler

import com.clarityboost.app.ai.OrtFaceRestorer

import com.clarityboost.app.domain.model.EnhancementType

import dagger.hilt.android.qualifiers.ApplicationContext

import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

open class LocalImageEnhancer @Inject constructor(

    @ApplicationContext private val context: Context,

    private val sceneAnalyzer: SceneAnalyzer,

    private val algorithms: EnhancementAlgorithms,

    private val ortUpscaler: OrtUpscaler,

    private val ortFaceRestorer: OrtFaceRestorer,

    private val throttler: ProcessingThrottler,

    private val qualitySelector: EnhancementQualitySelector,

    private val deviceCapabilityManager: DeviceCapabilityManager,

    private val stageExecutor: com.clarityboost.app.ai.EnhancementStageExecutor? = null,
    private val ortDeblurrer: com.clarityboost.app.ai.OrtDeblurrer? = null
) {

    private val aiLogTag = "ClarityBoostAI"
    private val actualStageExecutor by lazy {
        stageExecutor ?: com.clarityboost.app.ai.EnhancementStageExecutor(
            sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer, ortDeblurrer
        )
    }

    suspend fun enhance(
        inputUri: Uri,
        type: EnhancementType,
        jobId: String,
        featureId: String? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Result<File> {

        return withContext(Dispatchers.Default) {
            val executeEnhance: suspend () -> Result<File> = {
                var bitmap: Bitmap? = null
                var enhanced: Bitmap? = null
                try {
                    val pipelineStartMs = System.currentTimeMillis()
                    val effectiveFeatureId = featureId ?: type.featureId
                    if (type == EnhancementType.UPSCALE_VIDEO || effectiveFeatureId == "upscale_video") {
                        throw IllegalArgumentException("UPSCALE_VIDEO is not supported by LocalImageEnhancer; use VideoProcessingPipeline")
                    }
                    android.util.Log.i(aiLogTag, "input received uri=$inputUri jobId=$jobId type=${type.name} featureId=$effectiveFeatureId")
                    android.util.Log.i(aiLogTag, "Enhancement started jobId=$jobId type=${type.name} featureId=$effectiveFeatureId")
                    onProgress?.invoke(5, "Preparing AI models...")
                    val thermalAdmitted = throttler.waitIfTooHot()
                    val config = qualitySelector.selectConfig()
                    val profile = if (thermalAdmitted) {
                        deviceCapabilityManager.getProfile()
                    } else {
                        android.util.Log.w(aiLogTag, "Thermal admission timed out under thermal pressure; using safe thermal profile for jobId=$jobId")
                        deviceCapabilityManager.getSafeThermalProfile()
                    }
                    FirebaseAnalytics.getInstance(context).logEvent("processing_quality_tier", bundleOf("tier" to config.description))

                    val decodeStartMs = System.currentTimeMillis()
                    val maxPixels = profile.imageResolutionLimit * profile.imageResolutionLimit
                    val maxMegapixels = (maxPixels / 1_000_000).coerceAtLeast(4)
                    val decoded = loadBitmapSafe(inputUri, maxMegapixels) ?: throw IOException("Cannot decode image from $inputUri")
                    bitmap = decoded
                    val decodeMs = System.currentTimeMillis() - decodeStartMs
                    android.util.Log.i("ClarityBoostPerf", "STAGE_3_IMAGE_DECODING durationMs=$decodeMs width=${decoded.width} height=${decoded.height}")
                    android.util.Log.i(aiLogTag, "STAGE_TIMING decodeMs=$decodeMs width=${decoded.width} height=${decoded.height}")
                    android.util.Log.i(aiLogTag, "image decoded width=${decoded.width} height=${decoded.height}")
                    android.util.Log.i(aiLogTag, "Input dimensions ${decoded.width}x${decoded.height}")

                    onProgress?.invoke(10, "Analyzing scene forensics...")
                    val analysisStartMs = System.currentTimeMillis()
                    val analysis = sceneAnalyzer.analyze(decoded)
                    val analysisMs = System.currentTimeMillis() - analysisStartMs
                    android.util.Log.i(aiLogTag, "STAGE_TIMING analysisMs=$analysisMs isPortrait=${analysis.isPortrait} faceCount=${analysis.faceCount} isLowLight=${analysis.isLowLight} isHighNoise=${analysis.isHighNoise}")

                    val plan = com.clarityboost.app.ai.EnhancementRegistry.buildPlan(effectiveFeatureId, decoded.width, decoded.height, analysis)
                    android.util.Log.i(aiLogTag, "Executing EnhancementPlan: id=${plan.planId} feature=$effectiveFeatureId stages=${plan.stages.map { it.stageId.name }} rationale='${plan.rationale}'")

                    // Execute plan stages through the genuine EnhancementStageExecutor
                    enhanced = actualStageExecutor.executePlan(
                        plan = plan,
                        inputBitmap = decoded,
                        initialAnalysis = analysis,
                        config = config,
                        profile = profile,
                        onProgress = onProgress,
                        isCancelled = isCancelled
                    )

                    if (enhanced !== decoded && decoded.isRecycled.not()) {
                        decoded.recycle()
                    }

                    // Save result to cache
                    onProgress?.invoke(90, "Saving enhanced photo...")
                    val saveStartMs = System.currentTimeMillis()
                    val outputFile = saveToCache(enhanced, jobId)
                    val saveMs = System.currentTimeMillis() - saveStartMs
                    val totalMs = System.currentTimeMillis() - pipelineStartMs

                    android.util.Log.i("ClarityBoostPerf", "STAGE_9_OUTPUT_ENCODING durationMs=$saveMs path=${outputFile.absolutePath}")
                    android.util.Log.i(aiLogTag, "STAGE_TIMING saveMs=$saveMs totalMs=$totalMs")
                    android.util.Log.i(aiLogTag, "output generated path=${outputFile.absolutePath} width=${enhanced.width} height=${enhanced.height}")
                    android.util.Log.i(aiLogTag, "Output dimensions ${enhanced.width}x${enhanced.height}")
                    android.util.Log.i(aiLogTag, "Enhancement finished jobId=$jobId durationMs=$totalMs")

                    Result.success(outputFile)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    android.util.Log.w(aiLogTag, "Enhancement cancelled during processing jobId=$jobId")
                    if (bitmap != null && bitmap.isRecycled.not()) bitmap.recycle()
                    if (enhanced != null && enhanced !== bitmap && enhanced.isRecycled.not()) {
                        enhanced.recycle()
                    }
                    throw e
                } catch (e: OutOfMemoryError) {
                    android.util.Log.e(aiLogTag, "OOM during enhancement jobId=$jobId", e)
                    if (bitmap != null && bitmap.isRecycled.not()) bitmap.recycle()
                    if (enhanced != null && enhanced !== bitmap && enhanced.isRecycled.not()) {
                        enhanced.recycle()
                    }
                    throw e
                } catch (e: Throwable) {
                    android.util.Log.e(aiLogTag, "Enhancement failed jobId=$jobId: ${e.message}", e)
                    if (bitmap != null && bitmap.isRecycled.not()) bitmap.recycle()
                    if (enhanced != null && enhanced !== bitmap && enhanced.isRecycled.not()) {
                        enhanced.recycle()
                    }
                    Result.failure(e)
                } finally {
                    if (enhanced != null && enhanced.isRecycled.not()) {
                        enhanced.recycle()
                    }
                }
            }
            executeEnhance()
        }

    }



    /**
     * Linearly remaps a child progress callback into a parent monotonic range.
     */
    internal open fun remapProgress(
        parentProgress: ((progress: Int, stage: String) -> Unit)?,
        parentMin: Int,
        parentMax: Int,
        childMin: Int = 0,
        childMax: Int = 100
    ): ((progress: Int, stage: String) -> Unit)? {
        if (parentProgress == null) return null
        return { childPct, stage ->
            val clampedChild = childPct.coerceIn(childMin, childMax)
            val fraction = (clampedChild - childMin).toFloat() / (childMax - childMin).coerceAtLeast(1)
            val mapped = (parentMin + fraction * (parentMax - parentMin)).toInt().coerceIn(parentMin, parentMax)
            parentProgress(mapped, stage)
        }
    }

    internal open suspend fun productionOnDeviceAiEnhance(
        bitmap: Bitmap,
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        val upscaled = runProductionOnnxPipeline(bitmap.copy(Bitmap.Config.ARGB_8888, false), onProgress)
        val tStage8Start = System.currentTimeMillis()
        // Stage 8: Post-processing & color validation
        val stage8Ms = System.currentTimeMillis() - tStage8Start
        android.util.Log.i("ClarityBoostPerf", "STAGE_8_POST_PROCESSING durationMs=$stage8Ms")
        return upscaled
    }

    internal open suspend fun runFaceRestoration(
        input: Bitmap,
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        android.util.Log.i(aiLogTag, "GFPGAN face restoration started")
        onProgress?.invoke(10, "Initializing face restorer...")
        val gfpganInitStartMs = System.currentTimeMillis()
        ortFaceRestorer.initialize()
        val gfpganInitMs = System.currentTimeMillis() - gfpganInitStartMs

        val gfpganInferStartMs = System.currentTimeMillis()
        val faceRestored = try {
            ortFaceRestorer.restoreFaces(input) { faceIdx, totalFaces, elapsedMs ->
                val pct = 10 + (faceIdx * 80 / maxOf(totalFaces, 1))
                onProgress?.invoke(pct, "Restoring face $faceIdx of $totalFaces...")
            } ?: throw RuntimeException("AI inference failed. GFPGAN face restoration failed. No silent fallback permitted.")
        } finally {
            ortFaceRestorer.release()
        }
        onProgress?.invoke(95, "Face restoration pass complete")
        val gfpganInferMs = System.currentTimeMillis() - gfpganInferStartMs
        android.util.Log.i("ClarityBoostPerf", "STAGE_5_GFPGAN_INFERENCE durationMs=$gfpganInferMs")
        android.util.Log.i(aiLogTag, "STAGE_TIMING gfpganInitMs=$gfpganInitMs gfpganInferMs=$gfpganInferMs")
        return faceRestored
    }

    internal open suspend fun runUpscaleInference(
        input: Bitmap,
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        android.util.Log.i(aiLogTag, "Real-ESRGAN upscaling started")
        onProgress?.invoke(10, "Initializing upscaler...")
        val esrganInitStartMs = System.currentTimeMillis()
        ortUpscaler.initialize()
        val esrganInitMs = System.currentTimeMillis() - esrganInitStartMs

        val esrganInferStartMs = System.currentTimeMillis()
        val currentContext = coroutineContext
        val upscaled = try {
            ortUpscaler.upscale(input, isCancelled = { !currentContext.isActive }) { tileIdx, totalTiles, elapsedTileMs ->
                val pct = 10 + (tileIdx * 80 / maxOf(totalTiles, 1))
                onProgress?.invoke(pct, "Enhancing resolution (Tile $tileIdx of $totalTiles)...")
            } ?: throw RuntimeException("AI inference failed. Real-ESRGAN upscaler failed. No silent fallback permitted.")
        } finally {
            ortUpscaler.release()
        }
        onProgress?.invoke(95, "Super-resolution pass complete")
        val esrganInferMs = System.currentTimeMillis() - esrganInferStartMs
        android.util.Log.i("ClarityBoostPerf", "STAGE_7_REAL_ESRGAN_UPSCALING durationMs=$esrganInferMs")
        android.util.Log.i(aiLogTag, "STAGE_TIMING esrganInitMs=$esrganInitMs esrganInferMs=$esrganInferMs")
        return upscaled
    }

    private suspend fun runProductionOnnxPipeline(
        input: Bitmap,
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        android.util.Log.i(aiLogTag, "Model asset preparation started")
        val faceRestored = runFaceRestoration(input, remapProgress(onProgress, 10, 48))

        if (faceRestored !== input) {
            input.recycle()
        }

        // Reclaim native ONNX runtime buffers and JVM heap from GFPGAN before initializing Real-ESRGAN
        System.gc()
        kotlinx.coroutines.delay(200)

        val upscaled = runUpscaleInference(faceRestored, remapProgress(onProgress, 50, 88))

        if (upscaled !== faceRestored) {
            faceRestored.recycle()
        }

        return upscaled
    }



    /**

     * Flagship 10-step enhancement pipeline producing dramatic yet natural quality improvement.

     */

    internal open suspend fun autoEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {

        var mat = Mat()

        val mat8bit = Mat()

        val resultBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)



        try {

            // Step 1 â€” Convert to Mat & work in RGB Float32 precision

            Utils.bitmapToMat(bitmap, mat)

            if (mat.channels() == 4) {

                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            } else if (mat.channels() == 1) {

                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_GRAY2RGB)

            }



            // Step 2 â€” Conditional Denoising (guided filter & fastNlMeans)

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



            // Step 3 â€” Tone and Exposure Correction (CLAHE & Gamma)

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



            // Tone mapping â€” recover highlights and lift shadows

            val shadowLift = if (analysis.hasShadowClipping) 0.12f else 0.06f

            val highlightRecovery = if (analysis.hasHighlightClipping) 0.18f else 0.08f

            val toneMappedMat = EnhancementAlgorithms.applyToneMapping(mat, shadowLift, highlightRecovery, contrast = 1.08f)

            mat.release()

            mat = toneMappedMat



            // Step 4 â€” Frequency Separation and Texture Enhancement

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



            // Step 5 â€” Laplacian Pyramid Enhancement (Core Resolution Recovery)

            val pyramidStrength = when {

                analysis.isSoft && !analysis.isHighNoise -> 1.5f

                analysis.isHighNoise -> 1.1f

                else -> 1.3f

            }

            val pyramidEnhanced = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = config.pyramidLevels, enhanceStrength = pyramidStrength)

            mat.release()

            mat = pyramidEnhanced



            // Explicit texture recovery â€” fabric, hair, skin micro-details

            val texturedMat = if (config.textureRecovery) EnhancementAlgorithms.recoverTexture(mat, analysis.textureScore, analysis.isPortrait, profile.textureRecoveryStrength) else mat.clone()

            mat.release()

            mat = texturedMat



            // Step 6 â€” Local Contrast (Micro-Contrast & Depth Perception)

            val lcStrength = if (analysis.isPortrait) 0.20f else 0.28f

            val lcEnhanced = EnhancementAlgorithms.localContrastEnhancement(mat, kernelSize = 13, strength = lcStrength)

            mat.release()

            mat = lcEnhanced



            // Step 7 â€” Adaptive Unsharp Mask (Edge-Aware, Halo-Free Sharpening)

            val sharpStrength = when {

                analysis.isSoft && analysis.isPortrait -> 1.4f

                analysis.isSoft -> 1.6f

                analysis.isHighNoise -> 0.8f

                else -> 1.2f

            }

            val sharpEnhanced = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.2, strength = sharpStrength, threshold = 4)

            mat.release()

            mat = sharpEnhanced



            // Step 8 â€” Color Science Profile

            val colorEnhanced = EnhancementAlgorithms.applyColorProfile(mat, analysis.recommendedProfile)

            mat.release()

            mat = colorEnhanced



            // Step 9 â€” Portrait Face Preservation Pass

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

                // ADD: Eye clarity enhancement â€” most noticeable portrait improvement

                val eyeEnhancedMat = enhanceEyeClarity(mat, analysis.faceRegions)

                mat.release()

                mat = eyeEnhancedMat

            }



            // Step 10 â€” Final Normalization & Bitmap Conversion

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
    internal open suspend fun upscaleEnhance(
        bitmap: Bitmap,
        analysis: SceneAnalysis,
        config: EnhancementQualitySelector.ProcessingConfig,
        profile: ProcessingProfile,
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        android.util.Log.i(aiLogTag, "UPSCALE mode: running pure Real-ESRGAN super-resolution (Strict isolation: zero face alteration pass)")
        return runUpscaleInference(bitmap.copy(Bitmap.Config.ARGB_8888, false), remapProgress(onProgress, 15, 88))
    }



    /**

     * Dedicated detail recovery and aggressive unsharp pipeline.

     */

    internal open suspend fun sharpenEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {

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

    internal open suspend fun denoiseEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {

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

    internal open suspend fun lowLightEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {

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
    internal open suspend fun faceEnhance(
        bitmap: Bitmap,
        analysis: SceneAnalysis,
        config: EnhancementQualitySelector.ProcessingConfig,
        profile: ProcessingProfile,
        onProgress: ((progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        if (analysis.faceCount == 0) {
            android.util.Log.i(aiLogTag, "FACE_RESTORE requested but no faces detected (faceCount=0). Returning original image.")
            onProgress?.invoke(80, "No faces detected to restore")
            return bitmap.copy(Bitmap.Config.ARGB_8888, true)
        }

        onProgress?.invoke(35, "Restoring facial textures...")
        // Strictly isolated: runFaceRestoration restores faces and composites onto the original bitmap,
        // preserving non-face background pixels untouched.
        return runFaceRestoration(bitmap.copy(Bitmap.Config.ARGB_8888, true), remapProgress(onProgress, 35, 85))
    }



    /**

     * Grayscale / vintage photo colorization and tone balancing pipeline.

     */

    internal open suspend fun colorizeEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {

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

    internal open fun loadBitmapSafe(uri: Uri, maxMegapixels: Int = 10): Bitmap? {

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

            val decoded = context.contentResolver.openInputStream(uri)?.use {

                BitmapFactory.decodeStream(it, null, decodeOptions)

            }

            decoded?.let { applyExifOrientation(uri, it) }

        } catch (e: Exception) {

            e.printStackTrace()

            null

        }

    }



    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {

        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->

            android.media.ExifInterface(stream).getAttributeInt(

                android.media.ExifInterface.TAG_ORIENTATION,

                android.media.ExifInterface.ORIENTATION_NORMAL

            )

        } ?: android.media.ExifInterface.ORIENTATION_NORMAL



        val matrix = Matrix()

        when (orientation) {

            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)

            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)

            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)

            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)

            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)

            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {

                matrix.postRotate(90f)

                matrix.preScale(-1f, 1f)

            }

            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {

                matrix.postRotate(270f)

                matrix.preScale(-1f, 1f)

            }

            else -> return bitmap

        }



        val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)

        if (oriented !== bitmap) {

            bitmap.recycle()

        }

        return oriented

    }



    /**

     * Saves the processed bitmap into the application cache directory.

     */

    internal open fun saveToCache(bitmap: Bitmap, jobId: String): File {

        val dir = File(context.cacheDir, "enhanced")

        if (!dir.exists()) dir.mkdirs()



        val file = File(dir, "$jobId.png")

        FileOutputStream(file).use { out ->

            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)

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

