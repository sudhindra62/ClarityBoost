package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.util.Log
import com.clarityboost.app.ai.landmarks.FaceMeshLandmarkProvider
import com.clarityboost.app.ai.landmarks.FaceMeshResult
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
 * WP4.3 — Conservative Teeth & Oral Refinement Stage.
 *
 * Implements inner-mouth polygon masking and chroma-based dental enamel isolation.
 *
 * Strict Charter Invariants:
 * 1. Zero Synthetic Dentures: Never paste fake veneers or artificial teeth templates (violates Remini anti-pattern).
 * 2. Gum & Lip Protection: Strict physiological chroma separation ensures gums and lips are never whitened.
 * 3. Enamel Tone Calibration: Gentle yellow neutralization ($b^*$ desaturation) in LAB color space.
 * 4. Anti-Blowout Guard: Lightness $L^*$ is bounded to prevent chalky white clipping.
 */
@Singleton
class TeethRefinementStageHandler @Inject constructor(
    private val landmarkProvider: FaceMeshLandmarkProvider
) : EnhancementStageHandler {

    override val stageId = EnhancementStageId.TEETH_REFINE
    private val tag = "ClarityBoostTeethRefine"

    override suspend fun execute(context: StageExecutionContext): Bitmap {
        context.reportStageProgress(0.1f, "Isolating oral cavity and exposed dentition...")
        if (context.isCancelled()) throw CancellationException("Cancelled before teeth refinement")

        val sourceBitmap = context.currentBitmap
        val width = sourceBitmap.width
        val height = sourceBitmap.height

        val faces = landmarkProvider.detectFaces(sourceBitmap)
        if (faces.isEmpty() || !faces.any { it.isValid }) {
            Log.d(tag, "No dense facial mesh detected. Skipping teeth refinement.")
            context.reportStageProgress(1.0f, "Teeth refinement complete (no faces)")
            return sourceBitmap
        }

        context.reportStageProgress(0.3f, "Performing conservative enamel tone calibration and gum protection...")

        val srcMat = Mat()
        val destMat = Mat()
        Utils.bitmapToMat(sourceBitmap, srcMat)
        srcMat.copyTo(destMat)

        try {
            for (face in faces) {
                if (context.isCancelled()) throw CancellationException("Cancelled during teeth refinement")

                val innerLip = face.getInnerLipContour()
                if (innerLip.size >= 6) {
                    refineTeethInMouth(destMat, width, height, innerLip)
                }
            }

            val outBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(destMat, outBitmap)
            context.reportStageProgress(1.0f, "Teeth & oral refinement complete")
            return outBitmap
        } finally {
            srcMat.release()
            destMat.release()
        }
    }

    private fun refineTeethInMouth(
        imageMat: Mat,
        width: Int,
        height: Int,
        innerLipContour: List<LandmarkPoint3D>
    ) {
        val mouthMask = landmarkProvider.createPolygonMask(width, height, innerLipContour, featherPx = 2)

        try {
            val rgbMat = Mat()
            Imgproc.cvtColor(imageMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
            val labMat = Mat()
            Imgproc.cvtColor(rgbMat, labMat, Imgproc.COLOR_RGB2Lab)

            val planes = ArrayList<Mat>(3)
            Core.split(labMat, planes)
            val lChannel = planes[0] // 0..255 (OpenCV scale: L*255/100)
            val aChannel = planes[1] // Green..Red (128 is neutral, >128 is red/pink)
            val bChannel = planes[2] // Blue..Yellow (128 is neutral, >128 is yellow)

            // Dental Enamel Chroma Segmentation:
            // High Lightness (L >= 105), neutral-to-low red (a in [115..142]), neutral-to-yellow (b in [122..170])
            val enamelMask = Mat()
            val lowerEnamel = Scalar(105.0, 115.0, 122.0)
            val upperEnamel = Scalar(255.0, 142.0, 170.0)
            Core.inRange(labMat, lowerEnamel, upperEnamel, enamelMask)

            // Intersect with anatomical inner-lip boundary
            val finalTeethMask = Mat()
            Core.bitwise_and(mouthMask, enamelMask, finalTeethMask)

            // Feather teeth mask slightly to eliminate harsh color edges
            val featheredTeeth = Mat()
            Imgproc.GaussianBlur(finalTeethMask, featheredTeeth, Size(5.0, 5.0), 1.0)

            // Convert feathered mask to float [0.0..1.0]
            val maskFloat = Mat()
            featheredTeeth.convertTo(maskFloat, CvType.CV_32F, 1.0 / 255.0)

            // 1. Gentle Yellow Desaturation on B channel:
            // Neutral point in OpenCV 8-bit Lab is 128
            val bFloat = Mat()
            bChannel.convertTo(bFloat, CvType.CV_32F)
            val bDiff = Mat()
            Core.subtract(bFloat, Scalar(128.0), bDiff)
            // Reduce yellow offset by 30% strictly on enamel
            val bAdjust = Mat()
            Core.multiply(bDiff, Scalar(0.30), bAdjust)
            val bWeightedAdjust = Mat()
            Core.multiply(bAdjust, maskFloat, bWeightedAdjust)
            Core.subtract(bFloat, bWeightedAdjust, bFloat)
            bFloat.convertTo(bChannel, CvType.CV_8U)

            // 2. Conservative Lightness Boost on L channel:
            // Lift L by at most +6% without exceeding 245 (prevents blown-out chalky look)
            val lFloat = Mat()
            lChannel.convertTo(lFloat, CvType.CV_32F)
            val lBoost = Mat()
            Core.multiply(maskFloat, Scalar(14.0), lBoost)
            Core.add(lFloat, lBoost, lFloat)
            // Clamp to 245
            val maxL = Mat(height, width, CvType.CV_32F, Scalar(245.0))
            Core.min(lFloat, maxL, lFloat)
            lFloat.convertTo(lChannel, CvType.CV_8U)

            // Merge back to RGB
            Core.merge(planes, labMat)
            Imgproc.cvtColor(labMat, rgbMat, Imgproc.COLOR_Lab2RGB)

            // Alpha composite back into imageMat using featheredTeeth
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
            enamelMask.release()
            finalTeethMask.release()
            featheredTeeth.release()
            maskFloat.release()
            bFloat.release()
            bDiff.release()
            bAdjust.release()
            bWeightedAdjust.release()
            lFloat.release()
            lBoost.release()
            maxL.release()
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
            mouthMask.release()
        }
    }
}
