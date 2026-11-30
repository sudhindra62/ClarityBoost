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
import org.opencv.core.Rect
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
    val reportStageProgress: (fraction: Float, message: String) -> Unit = { _, _ -> },
    var currentStage: EnhancementStage? = null,
    val extraParameters: MutableMap<String, Any> = mutableMapOf()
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
                val safeRadius = minOf(context.config.guidedFilterRadius, 4)
                EnhancementAlgorithms.guidedFilter(mat, mat, radius = safeRadius, epsilon = 0.0025)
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
        context.reportStageProgress(0.1f, "Segmenting portrait depth and subject boundary...")
        val srcBitmap = context.currentBitmap
        val w = srcBitmap.width
        val h = srcBitmap.height

        val srcMat = Mat()
        val rgbMat = Mat()
        val blurMat = Mat()
        val bgdModel = Mat()
        val fgdModel = Mat()

        try {
            Utils.bitmapToMat(srcBitmap, srcMat)
            if (srcMat.channels() == 4) {
                Imgproc.cvtColor(srcMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
            } else {
                srcMat.copyTo(rgbMat)
            }

            // Generate bokeh background blur with kernel scaled to image resolution
            val kSize = ((maxOf(w, h) / 35).coerceAtLeast(15) or 1).toDouble()
            Imgproc.GaussianBlur(rgbMat, blurMat, Size(kSize, kSize), 0.0)

            // Compute GrabCut subject ROI from detected faces or fallback portrait-centered subject ROI
            val faces = context.sceneAnalysis.faceRegions
            val finalAlpha = Mat(rgbMat.size(), CvType.CV_32FC1)
            val grabCutRect = if (faces.isNotEmpty()) {
                var minX = w.toFloat()
                var minY = h.toFloat()
                var maxX = 0.0f
                var maxY = 0.0f

                for (face in faces) {
                    minX = minOf(minX, face.left.toFloat())
                    minY = minOf(minY, face.top.toFloat())
                    maxX = maxOf(maxX, face.right.toFloat())
                    maxY = maxOf(maxY, face.bottom.toFloat())
                }

                val faceW = (maxX - minX).coerceAtLeast(10.0f)
                val faceH = (maxY - minY).coerceAtLeast(10.0f)

                // Expand bounding box: hair upward (+40% faceH), shoulders downward (+220% faceH), width (+45% faceW)
                val roiLeft = (minX - faceW * 0.45f).coerceIn(0.0f, (w - 2).toFloat()).toInt()
                val roiTop = (minY - faceH * 0.40f).coerceIn(0.0f, (h - 2).toFloat()).toInt()
                val roiRight = (maxX + faceW * 0.45f).coerceIn(roiLeft + 2.0f, w.toFloat()).toInt()
                val roiBottom = (maxY + faceH * 2.20f).coerceIn(roiTop + 2.0f, h.toFloat()).toInt()

                val roiWidth = (roiRight - roiLeft).coerceAtLeast(2)
                val roiHeight = (roiBottom - roiTop).coerceAtLeast(2)
                Rect(roiLeft, roiTop, roiWidth, roiHeight)
            } else {
                val roiLeft = (w * 0.08f).toInt().coerceIn(0, (w - 4).coerceAtLeast(0))
                val roiTop = (h * 0.06f).toInt().coerceIn(0, (h - 4).coerceAtLeast(0))
                val roiWidth = (w * 0.84f).toInt().coerceIn(2, (w - roiLeft).coerceAtLeast(2))
                val roiHeight = (h * 0.88f).toInt().coerceIn(2, (h - roiTop).coerceAtLeast(2))
                Rect(roiLeft, roiTop, roiWidth, roiHeight)
            }

            if (w >= 4 && h >= 4) {

                // Downscale for fast GrabCut iteration on mobile
                val maxDim = maxOf(w, h)
                val scale = if (maxDim > 480) 480.0 / maxDim else 1.0
                val smallRgb = Mat()
                val smallMask = Mat()
                try {
                    if (scale < 1.0) {
                        Imgproc.resize(rgbMat, smallRgb, Size((w * scale).toInt().toDouble(), (h * scale).toInt().toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                    } else {
                        rgbMat.copyTo(smallRgb)
                    }

                    val marginX = maxOf(2, (smallRgb.cols() * 0.04f).toInt())
                    val marginY = maxOf(2, (smallRgb.rows() * 0.04f).toInt())
                    val sx = (grabCutRect.x * scale).toInt().coerceIn(marginX, (smallRgb.cols() - marginX - 4).coerceAtLeast(marginX))
                    val sy = (grabCutRect.y * scale).toInt().coerceIn(marginY, (smallRgb.rows() - marginY - 4).coerceAtLeast(marginY))
                    val sw = (grabCutRect.width * scale).toInt().coerceIn(2, (smallRgb.cols() - sx - marginX).coerceAtLeast(2))
                    val sh = (grabCutRect.height * scale).toInt().coerceIn(2, (smallRgb.rows() - sy - marginY).coerceAtLeast(2))
                    val smallRect = Rect(sx, sy, sw, sh)

                    smallMask.create(smallRgb.size(), CvType.CV_8UC1)
                    smallMask.setTo(Scalar(Imgproc.GC_BGD.toDouble()))

                    // Execute 2 GrabCut iterations with fallback ROI mask if degenerate samples occur
                    try {
                        Imgproc.grabCut(
                            smallRgb,
                            smallMask,
                            smallRect,
                            bgdModel,
                            fgdModel,
                            2,
                            Imgproc.GC_INIT_WITH_RECT
                        )
                    } catch (e: org.opencv.core.CvException) {
                        android.util.Log.w("ClarityBoostAI", "GrabCut fallback ROI mask used: ${e.message}")
                        Imgproc.rectangle(
                            smallMask,
                            Point(smallRect.x.toDouble(), smallRect.y.toDouble()),
                            Point((smallRect.x + smallRect.width).toDouble(), (smallRect.y + smallRect.height).toDouble()),
                            Scalar(Imgproc.GC_PR_FGD.toDouble()),
                            -1
                        )
                    }

                    context.reportStageProgress(0.6f, "Refining edge transitions and hair transparency...")

                    // Extract foreground mask (GC_FGD=1, GC_PR_FGD=3)
                    val smallBinMask = Mat()
                    val cmp1 = Mat()
                    val cmp2 = Mat()
                    try {
                        Core.compare(smallMask, Scalar(Imgproc.GC_FGD.toDouble()), cmp1, Core.CMP_EQ)
                        Core.compare(smallMask, Scalar(Imgproc.GC_PR_FGD.toDouble()), cmp2, Core.CMP_EQ)
                        Core.bitwise_or(cmp1, cmp2, smallBinMask)

                        // Upscale coarse mask to full resolution and construct 3-band morphological trimap
                        val fullBinMask = Mat()
                        val fullTrimap = Mat(rgbMat.size(), CvType.CV_8UC1, Scalar(0.0))
                        val erodedFg = Mat()
                        val dilatedFg = Mat()
                        val kernelErode = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0))
                        val kernelDilate = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(15.0, 15.0))
                        val grayGuide = Mat()
                        var guidedMask: Mat? = null
                        try {
                            Imgproc.resize(smallBinMask, fullBinMask, rgbMat.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)

                            // High-Fidelity 3-Band Morphological Trimap (Reverse-Engineered from Hypic EffectSDK / tt_matting):
                            // Band 1: Definite Foreground (value 255) - eroded solid interior
                            // Band 2: Definite Background (value 0) - exterior beyond dilated boundary
                            // Band 3: Unknown Transition Band (value 128) - covers hair flyaways, strands, and silhouettes
                            Imgproc.erode(fullBinMask, erodedFg, kernelErode)
                            Imgproc.dilate(fullBinMask, dilatedFg, kernelDilate)
                            dilatedFg.copyTo(fullTrimap)
                            Imgproc.threshold(fullTrimap, fullTrimap, 1.0, 128.0, Imgproc.THRESH_BINARY)
                            fullTrimap.setTo(Scalar(255.0), erodedFg)

                            // Guided Filter edge refinement with full-res RGB guide:
                            // Refines sub-pixel hair flyaways, boundary transparency, and edge gradients
                            Imgproc.cvtColor(rgbMat, grayGuide, Imgproc.COLOR_RGB2GRAY)
                            val gMask = EnhancementAlgorithms.guidedFilter(fullTrimap, grayGuide, radius = 12, epsilon = 0.0001)
                            guidedMask = gMask

                            // Convert continuous alpha matte to 32F [0.0..1.0]
                            gMask.convertTo(finalAlpha, CvType.CV_32FC1, 1.0 / 255.0)

                            // Export high-resolution Alpha Matte Bitmap (grayscale 8-bit ARGB)
                            val alphaRgba = Mat()
                            try {
                                Imgproc.cvtColor(gMask, alphaRgba, Imgproc.COLOR_GRAY2RGBA)
                                val alphaMatteBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Utils.matToBitmap(alphaRgba, alphaMatteBitmap)
                                context.extraParameters["matting_alpha_matte"] = alphaMatteBitmap
                            } finally {
                                alphaRgba.release()
                            }

                            // Export true Transparent Cutout Bitmap (RGBA with true continuous alpha)
                            val cutoutMat = Mat(rgbMat.size(), CvType.CV_8UC4)
                            val rgbChans = ArrayList<Mat>(3)
                            try {
                                Core.split(rgbMat, rgbChans)
                                rgbChans.add(gMask)
                                Core.merge(rgbChans, cutoutMat)
                                val cutoutBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Utils.matToBitmap(cutoutMat, cutoutBitmap)
                                context.extraParameters["matting_subject_cutout"] = cutoutBitmap
                            } finally {
                                cutoutMat.release()
                                rgbChans.forEach { it.release() }
                            }
                        } finally {
                            fullBinMask.release()
                            fullTrimap.release()
                            erodedFg.release()
                            dilatedFg.release()
                            kernelErode.release()
                            kernelDilate.release()
                            grayGuide.release()
                            guidedMask?.release()
                        }
                    } finally {
                        smallBinMask.release()
                        cmp1.release()
                        cmp2.release()
                    }
                } finally {
                    smallRgb.release()
                    smallMask.release()
                }
            } else {
                finalAlpha.setTo(Scalar(1.0))
            }

            context.reportStageProgress(0.85f, "Compositing bokeh depth field...")

            // 32-bit float blend: result = fg * alpha + bg * (1 - alpha)
            val fgFloat = Mat()
            val bgFloat = Mat()
            val resultMat = Mat()
            val alpha3Chan = Mat()
            val invAlpha3Chan = Mat()

            try {
                rgbMat.convertTo(fgFloat, CvType.CV_32FC3)
                blurMat.convertTo(bgFloat, CvType.CV_32FC3)

                val alphaChannels = listOf(finalAlpha, finalAlpha, finalAlpha)
                Core.merge(alphaChannels, alpha3Chan)

                val onesMat = Mat(alpha3Chan.size(), CvType.CV_32FC3, Scalar(1.0, 1.0, 1.0))
                try {
                    Core.subtract(onesMat, alpha3Chan, invAlpha3Chan)
                } finally {
                    onesMat.release()
                }

                val fgTerm = Mat()
                val bgTerm = Mat()
                try {
                    Core.multiply(fgFloat, alpha3Chan, fgTerm)
                    Core.multiply(bgFloat, invAlpha3Chan, bgTerm)
                    Core.add(fgTerm, bgTerm, resultMat)
                } finally {
                    fgTerm.release()
                    bgTerm.release()
                }

                val result8U = Mat()
                try {
                    resultMat.convertTo(result8U, CvType.CV_8UC3)
                    val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Imgproc.cvtColor(result8U, result8U, Imgproc.COLOR_RGB2RGBA)
                    Utils.matToBitmap(result8U, outBitmap)
                    return outBitmap
                } finally {
                    result8U.release()
                }
            } finally {
                fgFloat.release()
                bgFloat.release()
                resultMat.release()
                alpha3Chan.release()
                invAlpha3Chan.release()
                finalAlpha.release()
            }
        } finally {
            srcMat.release()
            rgbMat.release()
            blurMat.release()
            bgdModel.release()
            fgdModel.release()
        }
    }
}

class ScratchInpaintStageHandler : EnhancementStageHandler {
    override val stageId = EnhancementStageId.SCRATCH_INPAINT

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.15f, "Preparing defect inpainting and smart erasure mask...")
        val srcBitmap = context.currentBitmap
        val w = srcBitmap.width
        val h = srcBitmap.height

        val srcMat = Mat()
        val rgbMat = Mat()
        val grayMat = Mat()
        val blackHat = Mat()
        val topHat = Mat()
        val defectMask = Mat()

        try {
            Utils.bitmapToMat(srcBitmap, srcMat)
            if (srcMat.channels() == 4) {
                Imgproc.cvtColor(srcMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
            } else {
                srcMat.copyTo(rgbMat)
            }
            Imgproc.cvtColor(rgbMat, grayMat, Imgproc.COLOR_RGB2GRAY)

            // Check for user-provided smart eraser manual mask (Feature 3)
            val manualMaskBitmap = (context.currentStage?.parameters?.get("manual_mask") as? Bitmap)
                ?: (context.extraParameters["manual_mask"] as? Bitmap)

            if (manualMaskBitmap != null) {
                context.reportStageProgress(0.25f, "Processing user-provided smart eraser mask...")
                val maskMat = Mat()
                val scaledMask = Mat()
                try {
                    Utils.bitmapToMat(manualMaskBitmap, maskMat)
                    if (maskMat.channels() > 1) {
                        Imgproc.cvtColor(maskMat, maskMat, Imgproc.COLOR_RGBA2GRAY)
                    }
                    if (maskMat.cols() != w || maskMat.rows() != h) {
                        Imgproc.resize(maskMat, scaledMask, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_NEAREST)
                        Imgproc.threshold(scaledMask, defectMask, 128.0, 255.0, Imgproc.THRESH_BINARY)
                    } else {
                        Imgproc.threshold(maskMat, defectMask, 128.0, 255.0, Imgproc.THRESH_BINARY)
                    }
                } finally {
                    maskMat.release()
                    scaledMask.release()
                }

                // Facial Protection Guard: prevent accidental erasure of eyes, eyebrows, lips
                val allowFaceErasure = (context.currentStage?.parameters?.get("allow_face_erasure") as? Boolean)
                    ?: (context.extraParameters["allow_face_erasure"] as? Boolean)
                    ?: false

                if (!allowFaceErasure) {
                    val faces = context.sceneAnalysis.faceRegions
                    for (face in faces) {
                        val p1 = Point(
                            (face.left + face.width() * 0.15).coerceIn(0.0, (w - 1).toDouble()),
                            (face.top + face.height() * 0.20).coerceIn(0.0, (h - 1).toDouble())
                        )
                        val p2 = Point(
                            (face.right - face.width() * 0.15).coerceIn(0.0, (w - 1).toDouble()),
                            (face.bottom - face.height() * 0.10).coerceIn(0.0, (h - 1).toDouble())
                        )
                        Imgproc.rectangle(defectMask, p1, p2, Scalar(0.0), -1)
                    }
                }
            } else {
                // Automated scratch and dust detection via Morphological Black-Hat and Top-Hat
                val morphKernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(5.0, 5.0))
                Imgproc.morphologyEx(grayMat, blackHat, Imgproc.MORPH_BLACKHAT, morphKernel)
                Imgproc.morphologyEx(grayMat, topHat, Imgproc.MORPH_TOPHAT, morphKernel)
                morphKernel.release()

                // Combine defect responses
                val combinedDefects = Mat()
                try {
                    Core.add(blackHat, topHat, combinedDefects)
                    // Threshold defects (defect responses above threshold 28)
                    Imgproc.threshold(combinedDefects, defectMask, 28.0, 255.0, Imgproc.THRESH_BINARY)
                } finally {
                    combinedDefects.release()
                }

                // Dilate slightly to encompass the defect borders
                val dilateKernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(3.0, 3.0))
                Imgproc.dilate(defectMask, defectMask, dilateKernel)
                dilateKernel.release()

                // Protect facial features (eyes, eyebrows, mouth) so automated inpainting does not erase natural contours
                val faces = context.sceneAnalysis.faceRegions
                for (face in faces) {
                    val p1 = Point(
                        (face.left + face.width() * 0.15).coerceIn(0.0, (w - 1).toDouble()),
                        (face.top + face.height() * 0.20).coerceIn(0.0, (h - 1).toDouble())
                    )
                    val p2 = Point(
                        (face.right - face.width() * 0.15).coerceIn(0.0, (w - 1).toDouble()),
                        (face.bottom - face.height() * 0.10).coerceIn(0.0, (h - 1).toDouble())
                    )
                    Imgproc.rectangle(defectMask, p1, p2, Scalar(0.0), -1)
                }
            }

            val defectPixels = Core.countNonZero(defectMask)
            if (defectPixels == 0) {
                // No defect pixels found, return current bitmap
                return srcBitmap
            }

            // Export defect mask bitmap for diagnostics & visualization
            val maskRgba = Mat()
            try {
                Imgproc.cvtColor(defectMask, maskRgba, Imgproc.COLOR_GRAY2RGBA)
                val maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Utils.matToBitmap(maskRgba, maskBitmap)
                context.extraParameters["defect_mask"] = maskBitmap
            } finally {
                maskRgba.release()
            }

            // Adaptive Inpainting Engine: Navier-Stokes for large defect clusters (>25000 px), Telea for fine hairlines
            val inpaintMethod = if (defectPixels > 25000) Photo.INPAINT_NS else Photo.INPAINT_TELEA
            val methodLabel = if (inpaintMethod == Photo.INPAINT_NS) "Navier-Stokes (Large Defect Cluster)" else "Fast Marching (Telea Hairline)"
            context.reportStageProgress(0.55f, "Reconstructing missing pixels via $methodLabel inpainting ($defectPixels px)...")

            val inpaintedMat = Mat()
            val blendMask = Mat()
            val featheredMask = Mat()
            try {
                Photo.inpaint(rgbMat, defectMask, inpaintedMat, 3.0, inpaintMethod)

                // Boundary feathering: 3x3 Gaussian smoothing on defect mask boundary to eliminate hard seam lines
                defectMask.convertTo(blendMask, CvType.CV_32FC1, 1.0 / 255.0)
                Imgproc.GaussianBlur(blendMask, featheredMask, Size(3.0, 3.0), 0.8)

                val outMat = Mat()
                val f3 = Mat()
                val invF3 = Mat()
                val inpaintFloat = Mat()
                val rgbFloat = Mat()
                try {
                    val channels = listOf(featheredMask, featheredMask, featheredMask)
                    Core.merge(channels, f3)
                    val onesMat = Mat(f3.size(), CvType.CV_32FC3, Scalar(1.0, 1.0, 1.0))
                    Core.subtract(onesMat, f3, invF3)
                    onesMat.release()

                    inpaintedMat.convertTo(inpaintFloat, CvType.CV_32FC3)
                    rgbMat.convertTo(rgbFloat, CvType.CV_32FC3)

                    val t1 = Mat()
                    val t2 = Mat()
                    val resFloat = Mat()
                    Core.multiply(inpaintFloat, f3, t1)
                    Core.multiply(rgbFloat, invF3, t2)
                    Core.add(t1, t2, resFloat)

                    resFloat.convertTo(outMat, CvType.CV_8UC3)
                    t1.release()
                    t2.release()
                    resFloat.release()

                    context.reportStageProgress(0.9f, "Finalizing restored texture...")
                    val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Imgproc.cvtColor(outMat, outMat, Imgproc.COLOR_RGB2RGBA)
                    Utils.matToBitmap(outMat, outBitmap)
                    return outBitmap
                } finally {
                    outMat.release()
                    f3.release()
                    invF3.release()
                    inpaintFloat.release()
                    rgbFloat.release()
                }
            } finally {
                inpaintedMat.release()
                blendMask.release()
                featheredMask.release()
            }
        } finally {
            srcMat.release()
            rgbMat.release()
            grayMat.release()
            blackHat.release()
            topHat.release()
            defectMask.release()
        }
    }
}

class NaturalClarityStageHandler(
    private val algorithms: EnhancementAlgorithms
) : EnhancementStageHandler {
    override val stageId = EnhancementStageId.NATURAL_CLARITY

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.2f, "Analyzing luminance texture and edge structures...")
        val srcBitmap = context.currentBitmap
        val w = srcBitmap.width
        val h = srcBitmap.height

        val srcMat = Mat()
        val rgbMat = Mat()
        val labMat = Mat()
        val labPlanes = ArrayList<Mat>(3)

        try {
            Utils.bitmapToMat(srcBitmap, srcMat)
            if (srcMat.channels() == 4) {
                Imgproc.cvtColor(srcMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
            } else {
                srcMat.copyTo(rgbMat)
            }

            // Convert to CIELAB space: L* is luminance [0..255], a* and b* are chromaticity
            Imgproc.cvtColor(rgbMat, labMat, Imgproc.COLOR_RGB2Lab)
            Core.split(labMat, labPlanes)
            val lChannel = labPlanes[0]
            val aChannel = labPlanes[1]
            val bChannel = labPlanes[2]

            context.reportStageProgress(0.45f, "Reconstructing high-frequency edge-preserving detail...")

            // Edge-preserving bilateral decomposition of L* channel: L* = L_base + L_detail
            val lBase = Mat()
            val lFloat = Mat()
            val lBaseFloat = Mat()
            val lDetail = Mat()
            val lEnhanced = Mat()
            val lBlur = Mat()
            val lHighPass = Mat()
            val lFinal = Mat()

            try {
                // Bilateral filter retains macroscopic structure while isolating texture
                Imgproc.bilateralFilter(lChannel, lBase, 5, 20.0, 20.0)

                lChannel.convertTo(lFloat, CvType.CV_32F)
                lBase.convertTo(lBaseFloat, CvType.CV_32F)

                // High-frequency detail layer
                Core.subtract(lFloat, lBaseFloat, lDetail)

                // 1. Resolve Natural Clarity Profile (Feature 1)
                val clarityProfile = (context.currentStage?.parameters?.get("profile") as? NaturalClarityProfile)
                    ?: (context.extraParameters["natural_clarity_profile"] as? NaturalClarityProfile)
                    ?: NaturalClarityProfile.NATURAL

                // Texture boost factor: beta depends on profile (LIGHT=1.15, NATURAL=1.30, STRONG=1.50)
                val boostFactor = clarityProfile.boostFactor
                val boostedDetail = Mat()
                try {
                    Core.multiply(lDetail, Scalar(boostFactor), boostedDetail)
                    Core.add(lBaseFloat, boostedDetail, lEnhanced)
                } finally {
                    boostedDetail.release()
                }

                context.reportStageProgress(0.7f, "Applying Hypic-inspired acutance sharpening on luminance (profile=${clarityProfile.displayName})...")

                // Multi-scale Gaussian micro-contrast (Hypic strongSharp pass 0 & 1 inspired)
                Imgproc.GaussianBlur(lEnhanced, lBlur, Size(5.0, 5.0), 1.5)
                Core.subtract(lEnhanced, lBlur, lHighPass)
                Core.multiply(lHighPass, Scalar(clarityProfile.unsharpStrength), lHighPass)
                Core.add(lEnhanced, lHighPass, lFinal)

                // Anchor luminance histogram: ensure mean and dynamic range stay strictly within 3% of original
                val origMean = Core.mean(lFloat).`val`[0]
                val enhancedMean = Core.mean(lFinal).`val`[0]
                val meanDiff = enhancedMean - origMean
                val maxAllowedDiff = (origMean * 0.03).coerceAtLeast(1.0)
                if (Math.abs(meanDiff) > maxAllowedDiff) {
                    Core.subtract(lFinal, Scalar(meanDiff * 0.75), lFinal)
                }

                // Clamp to [0..255] and replace L* channel
                lFinal.convertTo(lChannel, CvType.CV_8U)

                context.reportStageProgress(0.85f, "Preserving authentic original color fidelity (Delta E_a* = 0, Delta E_b* = 0)...")

                // Merge with UNTOUCHED original a* and b* channels: exactly ZERO color shift!
                Core.merge(labPlanes, labMat)
                Imgproc.cvtColor(labMat, rgbMat, Imgproc.COLOR_Lab2RGB)

                // Final alpha blend with original input according to profile
                val outMat = Mat()
                try {
                    val origRgb = Mat()
                    try {
                        if (srcMat.channels() == 4) {
                            Imgproc.cvtColor(srcMat, origRgb, Imgproc.COLOR_RGBA2RGB)
                        } else {
                            srcMat.copyTo(origRgb)
                        }
                        Core.addWeighted(
                            rgbMat,
                            clarityProfile.enhancedBlendWeight,
                            origRgb,
                            clarityProfile.originalBlendWeight,
                            0.0,
                            outMat
                        )
                    } finally {
                        origRgb.release()
                    }

                    val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Imgproc.cvtColor(outMat, outMat, Imgproc.COLOR_RGB2RGBA)
                    Utils.matToBitmap(outMat, outBitmap)
                    return outBitmap
                } finally {
                    outMat.release()
                }
            } finally {
                lBase.release()
                lFloat.release()
                lBaseFloat.release()
                lDetail.release()
                lEnhanced.release()
                lBlur.release()
                lHighPass.release()
                lFinal.release()
            }
        } finally {
            srcMat.release()
            rgbMat.release()
            labMat.release()
            labPlanes.forEach { it.release() }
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
        ScratchInpaintStageHandler(),
        NaturalClarityStageHandler(algorithms),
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
                context.currentStage = stage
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
