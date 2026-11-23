package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.util.Log
import com.clarityboost.app.data.enhancement.EnhancementAlgorithms
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.ProcessingProfile
import com.clarityboost.app.data.enhancement.SceneAnalysis
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Execution context carrying state across pipeline stages.
 */
data class StageExecutionContext(
    val planId: String,
    val featureId: String,
    var currentBitmap: Bitmap,
    val originalSourceBitmap: Bitmap,
    var sceneAnalysis: SceneAnalysis,
    val config: EnhancementQualitySelector.ProcessingConfig,
    val profile: ProcessingProfile,
    val onProgress: ((progress: Int, stage: String) -> Unit)?,
    val isCancelled: () -> Boolean,
    val reportStageProgress: (fraction: Float, message: String) -> Unit = { _, _ -> }
)

/**
 * Contract for a discrete executable stage in the DAG pipeline.
 */
interface EnhancementStageHandler {
    val stageId: EnhancementStageId
    val requiredModels: List<String> get() = emptyList()
    suspend fun execute(context: StageExecutionContext): Bitmap
}

/**
 * Concrete Handlers for each Stage in ClarityBoost DAG.
 */
class SceneAnalysisStageHandler(
    private val sceneAnalyzer: SceneAnalyzer
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.SCENE_ANALYSIS

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.5f, "Analyzing scene forensics...")
        return context.currentBitmap
    }
}

class PreDenoiseStageHandler(
    private val algorithms: EnhancementAlgorithms
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.PRE_DENOISE

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.1f, "Applying adaptive edge-preserving denoise...")
        var mat = Mat()
        var denoised: Mat? = null
        var matNl: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }

            val d = if (context.config.useGuidedFilter) {
                EnhancementAlgorithms.guidedFilter(mat, mat, radius = context.config.guidedFilterRadius, epsilon = 0.02)
            } else {
                mat.clone()
            }
            denoised = d

            if (context.isCancelled()) throw CancellationException("Cancelled during denoise")

            val targetMat = if (context.sceneAnalysis.hasCompressionArtifacts || context.sceneAnalysis.isHighNoise) {
                val nl = Mat()
                matNl = nl
                Photo.fastNlMeansDenoisingColored(d, nl, 5f, 5f, 7, 21)
                nl
            } else {
                d
            }

            val outBitmap = Bitmap.createBitmap(targetMat.cols(), targetMat.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(targetMat, targetMat, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(targetMat, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            denoised?.release()
            matNl?.release()
        }
    }
}

class PreDeblurStageHandler(
    private val algorithms: EnhancementAlgorithms,
    private val ortDeblurrer: OrtDeblurrer? = null
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.PRE_DEBLUR

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Restoring edge clarity and deblurring...")

        // Execute NAFNet motion deblurring when requested by ai_deblur feature
        if (context.featureId == "ai_deblur") {
            val deblurrer = ortDeblurrer
                ?: throw IllegalStateException("NAFNet neural deblur engine is not configured for feature ai_deblur")

            if (!deblurrer.isInitialized()) {
                try {
                    deblurrer.ensureInitialized()
                } catch (e: Exception) {
                    throw IllegalStateException("NAFNet initialization failed for ai_deblur: ${e.message}", e)
                }
            }

            context.reportStageProgress(0.3f, "Executing NAFNet motion deblurring neural network...")
            val result = try {
                deblurrer.deblur(
                    inputBitmap = context.currentBitmap,
                    isCancelled = { context.isCancelled() },
                    onProgress = { currentTile, totalTiles, _ ->
                        val fraction = 0.3f + (currentTile.toFloat() / totalTiles.toFloat()) * 0.6f
                        context.reportStageProgress(fraction, "Deblurring tile $currentTile of $totalTiles...")
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IllegalStateException("NAFNet deblur inference encountered fatal exception: ${e.message}", e)
            }

            when (result) {
                is DeblurResult.Success -> {
                    Log.i("ClarityBoostAI", "NAFNet deblurring succeeded in ${result.elapsedMs}ms (${result.tilesProcessed} tiles)")
                    return result.bitmap
                }
                is DeblurResult.Cancelled -> {
                    throw CancellationException("NAFNet deblurring cancelled")
                }
                is DeblurResult.Failed -> {
                    throw IllegalStateException("NAFNet neural deblurring failed: ${result.message}")
                }
            }
        }

        val mat = Mat()
        var deblurred: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            val d = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.5, strength = 1.35f, threshold = 2)
            deblurred = d

            val outBitmap = Bitmap.createBitmap(d.cols(), d.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(d, d, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(d, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            deblurred?.release()
        }
    }
}

object LowLightGammaCurve {
    const val DEFAULT_GAMMA = 0.72f

    fun generateLut(gamma: Float = DEFAULT_GAMMA): ByteArray {
        require(gamma > 0.0f) { "Gamma must be strictly positive, got $gamma" }
        val exponent = gamma.toDouble()
        val lutData = ByteArray(256)
        for (i in 0 until 256) {
            val normalized = i / 255.0
            val corrected = Math.pow(normalized, exponent) * 255.0
            lutData[i] = corrected.toInt().coerceIn(0, 255).toByte()
        }
        return lutData
    }
}

class LowLightAdjustStageHandler(
    private val algorithms: EnhancementAlgorithms
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.LOW_LIGHT_ADJUST

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Lifting shadows and expanding dynamic range...")
        var mat = Mat()
        var claheMat: Mat? = null
        var gammaMat: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            val clahe = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 3.0, tileSize = 8)
            claheMat = clahe

            if (context.isCancelled()) {
                throw CancellationException("Cancelled during low light adjustment")
            }

            // Fixed gamma curve: V_out = V_in^gamma where gamma = 0.72 lifts shadows and midtones monotonically
            val gamma = applyGamma(clahe, LowLightGammaCurve.DEFAULT_GAMMA)
            gammaMat = gamma

            val outBitmap = Bitmap.createBitmap(gamma.cols(), gamma.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(gamma, gamma, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(gamma, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            claheMat?.release()
            gammaMat?.release()
        }
    }

    private fun applyGamma(src: Mat, gamma: Float): Mat {
        val lut = Mat(1, 256, CvType.CV_8U)
        val dst = Mat()
        try {
            val lutData = LowLightGammaCurve.generateLut(gamma)
            lut.put(0, 0, lutData)
            Core.LUT(src, lut, dst)
            return dst
        } catch (e: Throwable) {
            dst.release()
            throw e
        } finally {
            lut.release()
        }
    }
}

class JpegDeblockStageHandler : EnhancementStageHandler {
    override val stageId = EnhancementStageId.JPEG_DEBLOCK

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Smoothing 8x8 DCT compression block boundaries...")
        var mat = Mat()
        var filtered: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            val f = Mat()
            filtered = f
            Imgproc.bilateralFilter(mat, f, 7, 25.0, 25.0)

            val outBitmap = Bitmap.createBitmap(f.cols(), f.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(f, f, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(f, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            filtered?.release()
        }
    }
}

class StageAUpscaleHandler(
    private val ortUpscaler: OrtUpscaler,
    private val adaptiveUpscaler: AdaptiveUpscaler? = null
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.STAGE_A_UPSCALE
    override val requiredModels = listOf(EnhancementRegistry.MODEL_REAL_ESRGAN)

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.05f, "Running adaptive Real-ESRGAN UHD super-resolution...")
        Log.i("ClarityBoostAI", "Executing STAGE_A_UPSCALE on ${context.currentBitmap.width}x${context.currentBitmap.height} (Strict isolation: zero face alteration)")

        if (adaptiveUpscaler != null) {
            return adaptiveUpscaler.upscaleAdaptive(
                bitmap = context.currentBitmap,
                isCancelled = context.isCancelled
            ) { fraction, message ->
                context.reportStageProgress(fraction, message)
            }
        }

        try {
            ortUpscaler.ensureInitialized()
            val upscaled = ortUpscaler.upscale(
                inputBitmap = context.currentBitmap,
                isCancelled = context.isCancelled
            ) { currentTile, totalTiles, _ ->
                if (context.isCancelled()) {
                    throw CancellationException("Super-resolution cancelled during tile $currentTile/$totalTiles")
                }
                val fraction = currentTile.toFloat() / maxOf(totalTiles, 1).toFloat()
                context.reportStageProgress(fraction, "Super-resolution tile $currentTile/$totalTiles...")
            }
            return upscaled ?: throw IllegalStateException("Real-ESRGAN super-resolution failed to produce an output bitmap")
        } finally {
            ortUpscaler.release()
        }
    }
}

class StageBFaceRestoreHandler(
    private val ortFaceRestorer: OrtFaceRestorer
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.STAGE_B_FACE_RESTORE
    override val requiredModels = listOf(EnhancementRegistry.MODEL_GFPGAN)

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        Log.i("ClarityBoostAI", "Executing STAGE_B_FACE_RESTORE featureId=${context.featureId}")
        context.reportStageProgress(0.05f, "Initializing GFPGAN neural face restoration...")

        // CRITICAL ISOLATION CONTRACT:
        // For standalone face restoration ("ai_face_restoration" or "RESTORE_FACE"), the target
        // input bitmap is originalSourceBitmap to guarantee zero alteration of non-face background pixels!
        val targetInput = if (context.featureId == "ai_face_restoration" || context.featureId == "RESTORE_FACE") {
            context.originalSourceBitmap
        } else {
            context.currentBitmap
        }

        try {
            ortFaceRestorer.ensureInitialized()
            val result = ortFaceRestorer.restoreFacesDetailed(
                bitmap = targetInput,
                enableExperimentalAdaptiveTiers = true
            ) { faceIdx, totalFaces, _ ->
                if (context.isCancelled()) {
                    throw CancellationException("Face restoration cancelled during face $faceIdx/$totalFaces")
                }
                val fraction = faceIdx.toFloat() / maxOf(totalFaces, 1).toFloat()
                context.reportStageProgress(fraction, "Restoring face $faceIdx/$totalFaces...")
            }
            return when (result) {
                is FaceRestorationResult.Success -> {
                    Log.i("ClarityBoostAI", "Face restoration succeeded: restored ${result.faceCount} faces")
                    result.bitmap
                }
                is FaceRestorationResult.NoFacesDetected -> {
                    Log.i("ClarityBoostAI", "No faces detected in input, returning unmodified base image")
                    context.reportStageProgress(1.0f, "No faces detected; preserving original portrait detail")
                    result.originalBitmap
                }
                is FaceRestorationResult.Cancelled -> {
                    throw CancellationException(result.message)
                }
                is FaceRestorationResult.DetectionFailed -> {
                    throw IllegalStateException("Face detection stage failed: ${result.message}", result.cause)
                }
                is FaceRestorationResult.InferenceFailed -> {
                    throw IllegalStateException("GFPGAN inference failed: ${result.message}", result.cause)
                }
            }
        } finally {
            ortFaceRestorer.release()
        }
    }
}

class BackgroundDefocusStageHandler : EnhancementStageHandler {
    override val stageId = EnhancementStageId.BACKGROUND_DEFOCUS

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Applying cinematic background depth separation...")
        var mat = Mat()
        var blurred: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            val blurMat = Mat()
            blurred = blurMat
            Imgproc.GaussianBlur(mat, blurMat, Size(15.0, 15.0), 0.0)

            val resultMat = if (context.sceneAnalysis.faceRegions.isNotEmpty()) {
                val mask = Mat.zeros(mat.size(), CvType.CV_8UC1)
                try {
                    for (faceRect in context.sceneAnalysis.faceRegions) {
                        val p1 = Point(faceRect.left.toDouble(), faceRect.top.toDouble())
                        val p2 = Point(faceRect.right.toDouble(), faceRect.bottom.toDouble())
                        Imgproc.rectangle(mask, p1, p2, Scalar(255.0), -1)
                    }
                    Imgproc.GaussianBlur(mask, mask, Size(21.0, 21.0), 0.0)
                    mat.copyTo(blurMat, mask)
                } finally {
                    mask.release()
                }
                blurMat
            } else {
                blurMat
            }

            val outBitmap = Bitmap.createBitmap(resultMat.cols(), resultMat.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(resultMat, resultMat, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(resultMat, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            blurred?.release()
        }
    }
}

class ColorCorrectionStageHandler(
    private val algorithms: EnhancementAlgorithms
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.COLOR_CORRECTION

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Balancing tone, color calibration, and dynamic range...")
        val mat = Mat()
        var intermediate: Mat? = null
        var finalMat: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            val workingMat = if (context.sceneAnalysis.needsWhiteBalanceCorrection) {
                val wbMat = EnhancementAlgorithms.applyWhiteBalanceCorrection(mat, context.sceneAnalysis.whiteBalance)
                intermediate = wbMat
                wbMat
            } else {
                mat
            }

            val shadowLift = if (context.sceneAnalysis.hasShadowClipping) 0.10f else 0.05f
            val highlightRecovery = if (context.sceneAnalysis.hasHighlightClipping) 0.15f else 0.06f
            val toneMapped = EnhancementAlgorithms.applyToneMapping(workingMat, shadowLift, highlightRecovery, contrast = 1.06f)
            finalMat = toneMapped

            val outBitmap = Bitmap.createBitmap(toneMapped.cols(), toneMapped.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(toneMapped, toneMapped, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(toneMapped, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            intermediate?.release()
            finalMat?.release()
        }
    }
}

class SmartSharpenStageHandler(
    private val algorithms: EnhancementAlgorithms
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.SMART_SHARPEN

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Applying edge-adaptive unsharp sharpening...")
        val mat = Mat()
        var sharpened: Mat? = null
        try {
            Utils.bitmapToMat(context.currentBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            val s = EnhancementAlgorithms.adaptiveUnsharpMask(mat, sigma = 1.0, strength = 1.25f, threshold = 4)
            sharpened = s

            val outBitmap = Bitmap.createBitmap(s.cols(), s.rows(), Bitmap.Config.ARGB_8888)
            Imgproc.cvtColor(s, s, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(s, outBitmap)
            return outBitmap
        } finally {
            mat.release()
            sharpened?.release()
        }
    }
}

class OutputEncodeStageHandler : EnhancementStageHandler {
    override val stageId = EnhancementStageId.OUTPUT_ENCODE

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.9f, "Finalizing output encoding...")
        return context.currentBitmap
    }
}

class NoOpFallbackStageHandler(
    override val stageId: EnhancementStageId
) : EnhancementStageHandler {
    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(1.0f, "${stageId.displayName} (pass-through)")
        return context.currentBitmap
    }
}

/**
 * Topologically drives and executes an [EnhancementPlan] with cancellation and memory bounds.
 */
@Singleton
open class EnhancementStageExecutor(
    private val sceneAnalyzer: SceneAnalyzer,
    private val algorithms: EnhancementAlgorithms,
    private val ortUpscaler: OrtUpscaler,
    private val ortFaceRestorer: OrtFaceRestorer,
    private val ortDeblurrer: OrtDeblurrer? = null,
    private val eyeIrisHandler: EyeIrisRefinementStageHandler? = null,
    private val teethHandler: TeethRefinementStageHandler? = null,
    private val portraitRelightHandler: PortraitRelightStageHandler? = null,
    private val adaptiveUpscaler: AdaptiveUpscaler? = null,
    customHandlers: Map<EnhancementStageId, EnhancementStageHandler>? = null
) {
    @Inject constructor(
        sceneAnalyzer: SceneAnalyzer,
        algorithms: EnhancementAlgorithms,
        ortUpscaler: OrtUpscaler,
        ortFaceRestorer: OrtFaceRestorer,
        ortDeblurrer: OrtDeblurrer,
        eyeIrisHandler: EyeIrisRefinementStageHandler,
        teethHandler: TeethRefinementStageHandler,
        portraitRelightHandler: PortraitRelightStageHandler,
        adaptiveUpscaler: AdaptiveUpscaler
    ) : this(
        sceneAnalyzer,
        algorithms,
        ortUpscaler,
        ortFaceRestorer,
        ortDeblurrer,
        eyeIrisHandler,
        teethHandler,
        portraitRelightHandler,
        adaptiveUpscaler,
        null
    )

    constructor(
        sceneAnalyzer: SceneAnalyzer,
        algorithms: EnhancementAlgorithms,
        ortUpscaler: OrtUpscaler,
        ortFaceRestorer: OrtFaceRestorer,
        ortDeblurrer: OrtDeblurrer? = null,
        customHandlers: Map<EnhancementStageId, EnhancementStageHandler>? = null
    ) : this(
        sceneAnalyzer,
        algorithms,
        ortUpscaler,
        ortFaceRestorer,
        ortDeblurrer,
        null,
        null,
        null,
        null,
        customHandlers
    )

    private val handlers: Map<EnhancementStageId, EnhancementStageHandler> = customHandlers ?: listOf(
        SceneAnalysisStageHandler(sceneAnalyzer),
        PreDenoiseStageHandler(algorithms),
        PreDeblurStageHandler(algorithms, ortDeblurrer),
        LowLightAdjustStageHandler(algorithms),
        JpegDeblockStageHandler(),
        StageAUpscaleHandler(ortUpscaler, adaptiveUpscaler),
        StageBFaceRestoreHandler(ortFaceRestorer),
        eyeIrisHandler ?: NoOpFallbackStageHandler(EnhancementStageId.EYE_IRIS_REFINE),
        teethHandler ?: NoOpFallbackStageHandler(EnhancementStageId.TEETH_REFINE),
        portraitRelightHandler ?: NoOpFallbackStageHandler(EnhancementStageId.PORTRAIT_RELIGHT),
        BackgroundDefocusStageHandler(),
        ColorCorrectionStageHandler(algorithms),
        SmartSharpenStageHandler(algorithms),
        OutputEncodeStageHandler()
    ).associateBy { it.stageId }

    open suspend fun executePlan(
        plan: EnhancementPlan,
        inputBitmap: Bitmap,
        initialAnalysis: SceneAnalysis,
        config: EnhancementQualitySelector.ProcessingConfig,
        profile: ProcessingProfile,
        onProgress: ((progress: Int, stage: String) -> Unit)?,
        isCancelled: () -> Boolean = { false }
    ): Bitmap {
        // 1. Check cancellation before starting
        if (isCancelled() || plan.isCancelled || !coroutineContext.isActive) {
            plan.cancel()
            throw CancellationException("Enhancement cancelled before execution start")
        }

        // 2. Preflight validation: validate plan and handlers BEFORE transitioning to RUNNING
        if (plan.stages.isEmpty()) {
            val err = "Execution plan '${plan.planId}' contains no stages"
            plan.state = PlanExecutionState.FAILED
            plan.failureReason = err
            throw IllegalStateException(err)
        }

        for (stage in plan.stages) {
            if (!handlers.containsKey(stage.stageId)) {
                val err = "Execution plan contains unexecutable stage ${stage.stageId} with no registered handler"
                plan.state = PlanExecutionState.FAILED
                plan.failureReason = err
                throw IllegalStateException(err)
            }
        }

        var lastReported = 10
        val safeReport = { pct: Int, msg: String ->
            val safePct = pct.coerceIn(10, 90).coerceAtLeast(lastReported)
            lastReported = safePct
            onProgress?.invoke(safePct, msg)
        }

        // 3. Mark state as RUNNING only after successful preflight validation
        plan.state = PlanExecutionState.RUNNING
        var intermediateBitmap: Bitmap = inputBitmap

        val context = StageExecutionContext(
            planId = plan.planId,
            featureId = plan.featureId,
            currentBitmap = inputBitmap,
            originalSourceBitmap = inputBitmap,
            sceneAnalysis = initialAnalysis,
            config = config,
            profile = profile,
            onProgress = onProgress,
            isCancelled = isCancelled,
            reportStageProgress = { fraction, msg ->
                val currentStage = plan.stages.getOrNull(plan.currentStageIndex)
                if (currentStage != null) {
                    val currentWeightProgress = plan.computeProgress(currentStage.stageId, fraction)
                    val mappedPct = (10 + (currentWeightProgress * 80)).toInt()
                    safeReport(mappedPct, msg)
                }
            }
        )

        Log.i("ClarityBoostAI", "Beginning execution of Plan ${plan.planId} for feature=${plan.featureId} with ${plan.stages.size} stages")

        try {
            for ((index, stage) in plan.stages.withIndex()) {
                if (isCancelled() || plan.isCancelled || !coroutineContext.isActive) {
                    plan.cancel()
                    throw CancellationException("Enhancement cancelled before stage ${stage.stageId.name}")
                }

                plan.currentStageIndex = index
                val startWeightProgress = plan.computeProgress(stage.stageId, 0.0f)
                val startPct = (10 + (startWeightProgress * 80)).toInt()
                safeReport(startPct, stage.displayName)

                val handler = handlers[stage.stageId]
                    ?: throw IllegalStateException("No registered handler for stage ${stage.stageId}")

                val stageStartMs = System.currentTimeMillis()
                Log.i("ClarityBoostAI", "Executing stage [${index + 1}/${plan.stages.size}]: ${stage.stageId.name}")

                val previousBitmap = context.currentBitmap
                val stageResultBitmap = handler.execute(context)

                // Memory guard: recycle intermediate bitmap if it was newly allocated and not the original input
                if (stageResultBitmap !== previousBitmap && previousBitmap !== inputBitmap && !previousBitmap.isRecycled) {
                    previousBitmap.recycle()
                }
                intermediateBitmap = stageResultBitmap
                context.currentBitmap = stageResultBitmap

                val durationMs = System.currentTimeMillis() - stageStartMs
                Log.i("ClarityBoostPerf", "STAGE_${stage.stageId.name} durationMs=$durationMs")

                val endWeightProgress = plan.computeProgress(stage.stageId, 1.0f)
                val endPct = (10 + (endWeightProgress * 80)).toInt()
                safeReport(endPct, "${stage.displayName} pass complete")
            }

            plan.state = PlanExecutionState.COMPLETED
            plan.progress = 1.0f
            return context.currentBitmap
        } catch (e: CancellationException) {
            plan.cancel()
            if (intermediateBitmap !== inputBitmap && !intermediateBitmap.isRecycled) {
                intermediateBitmap.recycle()
            }
            throw e
        } catch (e: Throwable) {
            plan.state = PlanExecutionState.FAILED
            plan.failureReason = e.message ?: e.toString()
            if (intermediateBitmap !== inputBitmap && !intermediateBitmap.isRecycled) {
                intermediateBitmap.recycle()
            }
            throw e
        }
    }
}
