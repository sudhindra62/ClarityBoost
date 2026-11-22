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
                    relightFaceGeometry(destMat, width, height, faceOval)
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
        faceOval: List<LandmarkPoint3D>
    ) {
        val faceMask = landmarkProvider.createPolygonMask(width, height, faceOval, featherPx = 8)

        try {
            val rgbMat = Mat()
            Imgproc.cvtColor(imageMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
            val labMat = Mat()
            Imgproc.cvtColor(rgbMat, labMat, Imgproc.COLOR_RGB2Lab)

            val planes = ArrayList<Mat>(3)
            Core.split(labMat, planes)
            val lChannel = planes[0]

            // 1. Frequency Separation via Bilateral Filter
            val baseIllumination = Mat()
            Imgproc.bilateralFilter(lChannel, baseIllumination, 9, 75.0, 75.0)

            // Extract high-frequency skin pores: Texture = L - Base
            val lFloat = Mat()
            val baseFloat = Mat()
            lChannel.convertTo(lFloat, CvType.CV_32F)
            baseIllumination.convertTo(baseFloat, CvType.CV_32F)

            val poreTexture = Mat()
            Core.subtract(lFloat, baseFloat, poreTexture)

            // 2. Relight Base Illumination:
            // Lift deep shadows gently using bilateral gamma compression
            val relitBase = Mat()
            // Normalize base to [0..1]
            val baseNorm = Mat()
            baseFloat.convertTo(baseNorm, CvType.CV_32F, 1.0 / 255.0)

            // Apply gamma 0.85 to lift shadow tones smoothly without clipping highlights
            val gammaMat = Mat()
            Core.pow(baseNorm, 0.85, gammaMat)
            gammaMat.convertTo(relitBase, CvType.CV_32F, 255.0)

            // 3. Recombine: L_out = relitBase + (poreTexture * 1.10)
            // Accentuate authentic pores by 10% to prevent any plastic softening
            val weightedPores = Mat()
            Core.multiply(poreTexture, Scalar(1.10), weightedPores)

            val finalLFloat = Mat()
            Core.add(relitBase, weightedPores, finalLFloat)

            // Clamp [0..255]
            val minZero = Mat(height, width, CvType.CV_32F, Scalar(0.0))
            val max255 = Mat(height, width, CvType.CV_32F, Scalar(255.0))
            Core.max(finalLFloat, minZero, finalLFloat)
            Core.min(finalLFloat, max255, finalLFloat)
            finalLFloat.convertTo(lChannel, CvType.CV_8U)

            Core.merge(planes, labMat)
            Imgproc.cvtColor(labMat, rgbMat, Imgproc.COLOR_Lab2RGB)

            // Alpha blend back into imageMat using feathered faceMask
            val maskFloat = Mat()
            faceMask.convertTo(maskFloat, CvType.CV_32F, 1.0 / 255.0)

            val mask3C = Mat()
            val maskPlanes = listOf(maskFloat, maskFloat, maskFloat)
            Core.merge(maskPlanes, mask3C)

            val invMask3C = Mat()
            Core.subtract(Mat(height, width, CvType.CV_32FC3, Scalar(1.0, 1.0, 1.0)), mask3C, invMask3C)

            val originalRgb = Mat()
            Imgproc.cvtColor(imageMat, originalRgb, Imgproc.COLOR_RGBA2RGB)

            val origFloat = Mat()
            val enhancedFloat = Mat()
            val blendedRgb = Mat()
            originalRgb.convertTo(origFloat, CvType.CV_32FC3)
            rgbMat.convertTo(enhancedFloat, CvType.CV_32FC3)

            val term1 = Mat()
            val term2 = Mat()
            Core.multiply(origFloat, invMask3C, term1)
            Core.multiply(enhancedFloat, mask3C, term2)
            Core.add(term1, term2, blendedRgb)

            blendedRgb.convertTo(rgbMat, CvType.CV_8UC3)
            Imgproc.cvtColor(rgbMat, imageMat, Imgproc.COLOR_RGB2RGBA)

            // Cleanup
            rgbMat.release()
            labMat.release()
            baseIllumination.release()
            lFloat.release()
            baseFloat.release()
            poreTexture.release()
            baseNorm.release()
            gammaMat.release()
            relitBase.release()
            weightedPores.release()
            finalLFloat.release()
            minZero.release()
            max255.release()
            maskFloat.release()
            mask3C.release()
            invMask3C.release()
            originalRgb.release()
            origFloat.release()
            enhancedFloat.release()
            blendedRgb.release()
            term1.release()
            term2.release()
            planes.forEach { it.release() }
        } finally {
            faceMask.release()
        }
    }
}
