package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.util.Log
import com.clarityboost.app.ai.landmarks.FaceMeshLandmarkProvider
import com.clarityboost.app.ai.landmarks.LandmarkPoint3D
import kotlinx.coroutines.CancellationException
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WP4.4 — Natural Portrait Relighting & Skin Microtexture Guard Stage.
 *
 * Employs frequency separation and edge-preserving bilateral illumination modeling to:
 * 1. Balance harsh cast shadows and blown-out highlights across facial geometry.
 * 2. Strictly preserve authentic skin pores and microtexture without plastic smoothing.
 *
 * Anti-Pattern Elimination:
 * Directly solves the "plastic doll / porcelain skin" artifact observed in CapCut and Remini.
 */
@Singleton
class PortraitRelightStageHandler @Inject constructor(
    private val landmarkProvider: FaceMeshLandmarkProvider
) : EnhancementStageHandler {

    override val stageId = EnhancementStageId.PORTRAIT_RELIGHT
    private val tag = "ClarityBoostRelight"

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.1f, "Estimating facial surface illumination and contour geometry...")
        if (context.isCancelled()) throw CancellationException("Cancelled before portrait relighting")

        val sourceBitmap = context.currentBitmap
        val width = sourceBitmap.width
        val height = sourceBitmap.height

        val faces = landmarkProvider.detectFaces(sourceBitmap)
        if (faces.isEmpty() || !faces.any { it.isValid }) {
            Log.d(tag, "No dense facial mesh detected. Skipping portrait relighting.")
            context.reportStageProgress(1.0f, "Portrait relighting complete (no faces)")
            return sourceBitmap
        }

        context.reportStageProgress(0.4f, "Applying frequency separation: relighting base illumination while locking pore microtexture...")

        val srcMat = Mat()
        val destMat = Mat()
        Utils.bitmapToMat(sourceBitmap, srcMat)
        srcMat.copyTo(destMat)

        try {
            for (face in faces) {
                if (context.isCancelled()) throw CancellationException("Cancelled during portrait relighting")

                val faceOval = face.getFaceOval()
                if (faceOval.size >= 10) {
                    relightFaceGeometry(destMat, width, height, face)
                }
            }

            val outBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(destMat, outBitmap)
            context.reportStageProgress(1.0f, "Portrait relighting complete")
            return outBitmap
        } finally {
            srcMat.release()
            destMat.release()
        }
    }

    private fun relightFaceGeometry(
        imageMat: Mat,
        width: Int,
        height: Int,
        face: com.clarityboost.app.ai.landmarks.FaceMeshResult
    ) {
        val faceOval = face.getFaceOval()
        val allocatedMats = mutableListOf<Mat>()
        fun Mat.track(): Mat = apply { allocatedMats.add(this) }

        // Dynamically compute edge feathering based on image dimensions (prevents harsh jawline seams)
        val dynamicFeather = (minOf(width, height) / 50).coerceIn(8, 24)
        val faceMask = landmarkProvider.createPolygonMask(width, height, faceOval, featherPx = dynamicFeather).track()

        // Landmark exclusion zones: eyes and lips are excluded from skin smoothing (Feature 4)
        val leftEye = face.getLeftEyeContour()
        if (leftEye.isNotEmpty()) {
            val eyeMask = landmarkProvider.createPolygonMask(width, height, leftEye, featherPx = 4).track()
            Core.subtract(faceMask, eyeMask, faceMask)
        }
        val rightEye = face.getRightEyeContour()
        if (rightEye.isNotEmpty()) {
            val eyeMask = landmarkProvider.createPolygonMask(width, height, rightEye, featherPx = 4).track()
            Core.subtract(faceMask, eyeMask, faceMask)
        }
        val lips = face.getOuterLipContour()
        if (lips.isNotEmpty()) {
            val lipsMask = landmarkProvider.createPolygonMask(width, height, lips, featherPx = 4).track()
            Core.subtract(faceMask, lipsMask, faceMask)
        }

        try {
            val rgbMat = Mat().track()
            Imgproc.cvtColor(imageMat, rgbMat, Imgproc.COLOR_RGBA2RGB)

            // Physiological YCbCr/YCrCb skin locus detection (Hypic tt_skin_seg clean-room equivalent):
            // Normal skin locus: 133 <= Cr <= 175 and 77 <= Cb <= 130
            val ycrcb = Mat().track()
            Imgproc.cvtColor(rgbMat, ycrcb, Imgproc.COLOR_RGB2YCrCb)
            val ycrcbPlanes = ArrayList<Mat>(3)
            Core.split(ycrcb, ycrcbPlanes)
            ycrcbPlanes.forEach { it.track() }
            val crMat = ycrcbPlanes[1]
            val cbMat = ycrcbPlanes[2]

            val crInRange = Mat().track()
            val cbInRange = Mat().track()
            val skinLocus = Mat().track()
            Core.inRange(crMat, Scalar(128.0), Scalar(178.0), crInRange)
            Core.inRange(cbMat, Scalar(75.0), Scalar(136.0), cbInRange)
            Core.bitwise_and(crInRange, cbInRange, skinLocus)
            // Feather skin locus boundary to eliminate razor-sharp thresholding contours on deep shadow tones
            val locusFeather = (minOf(width, height) / 40).coerceIn(11, 31).let { if (it % 2 == 0) it + 1 else it }
            Imgproc.GaussianBlur(skinLocus, skinLocus, Size(locusFeather.toDouble(), locusFeather.toDouble()), 0.0)

            // Smoothly intersect anatomical face polygon mask with feathered skin locus
            Core.min(faceMask, skinLocus, faceMask)

            val labMat = Mat().track()
            Imgproc.cvtColor(rgbMat, labMat, Imgproc.COLOR_RGB2Lab)

            val planes = ArrayList<Mat>(3)
            Core.split(labMat, planes)
            planes.forEach { it.track() }
            val lChannel = planes[0]

            // 1. Frequency Separation via Bilateral Filter
            val baseIllumination = Mat().track()
            Imgproc.bilateralFilter(lChannel, baseIllumination, 9, 75.0, 75.0)

            // Extract high-frequency skin pores: Texture = L - Base
            val lFloat = Mat().track()
            val baseFloat = Mat().track()
            lChannel.convertTo(lFloat, CvType.CV_32F)
            baseIllumination.convertTo(baseFloat, CvType.CV_32F)

            val poreTexture = Mat().track()
            Core.subtract(lFloat, baseFloat, poreTexture)

            // 2. Relight Base Illumination:
            // Lift deep shadows gently using bilateral gamma compression
            val relitBase = Mat().track()
            // Normalize base to [0..1]
            val baseNorm = Mat().track()
            baseFloat.convertTo(baseNorm, CvType.CV_32F, 1.0 / 255.0)

            // Apply gamma 0.85 to lift shadow tones smoothly without clipping highlights
            val gammaMat = Mat().track()
            Core.pow(baseNorm, 0.85, gammaMat)
            gammaMat.convertTo(relitBase, CvType.CV_32F, 255.0)

            // 3. Recombine: L_out = relitBase + (poreTexture * 1.10)
            // Accentuate authentic pores by 10% to prevent any plastic softening
            val weightedPores = Mat().track()
            Core.multiply(poreTexture, Scalar(1.10), weightedPores)

            val finalLFloat = Mat().track()
            Core.add(relitBase, weightedPores, finalLFloat)

            // Clamp [0..255]
            val minZero = Mat(height, width, CvType.CV_32F, Scalar(0.0)).track()
            val max255 = Mat(height, width, CvType.CV_32F, Scalar(255.0)).track()
            Core.max(finalLFloat, minZero, finalLFloat)
            Core.min(finalLFloat, max255, finalLFloat)
            finalLFloat.convertTo(lChannel, CvType.CV_8U)

            Core.merge(planes, labMat)
            Imgproc.cvtColor(labMat, rgbMat, Imgproc.COLOR_Lab2RGB)

            // Alpha blend back into imageMat using feathered faceMask
            val maskFloat = Mat().track()
            faceMask.convertTo(maskFloat, CvType.CV_32F, 1.0 / 255.0)

            val mask3C = Mat().track()
            val maskPlanes = listOf(maskFloat, maskFloat, maskFloat)
            Core.merge(maskPlanes, mask3C)

            val invMask3C = Mat().track()
            val whiteMat = Mat(height, width, CvType.CV_32FC3, Scalar(1.0, 1.0, 1.0)).track()
            Core.subtract(whiteMat, mask3C, invMask3C)

            val originalRgb = Mat().track()
            Imgproc.cvtColor(imageMat, originalRgb, Imgproc.COLOR_RGBA2RGB)

            val origFloat = Mat().track()
            val enhancedFloat = Mat().track()
            val blendedRgb = Mat().track()
            originalRgb.convertTo(origFloat, CvType.CV_32FC3)
            rgbMat.convertTo(enhancedFloat, CvType.CV_32FC3)

            val term1 = Mat().track()
            val term2 = Mat().track()
            Core.multiply(origFloat, invMask3C, term1)
            Core.multiply(enhancedFloat, mask3C, term2)
            Core.add(term1, term2, blendedRgb)

            blendedRgb.convertTo(rgbMat, CvType.CV_8UC3)
            Imgproc.cvtColor(rgbMat, imageMat, Imgproc.COLOR_RGB2RGBA)
        } finally {
            allocatedMats.forEach { mat ->
                try { mat.release() } catch (ignored: Throwable) {}
            }
        }
    }
}
