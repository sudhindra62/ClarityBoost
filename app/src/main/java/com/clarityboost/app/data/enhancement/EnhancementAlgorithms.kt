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
        val matFloat = Mat()
        val channels = ArrayList<Mat>()
        val mergedFloat = Mat()
        val clamped = Mat()
        try {
            mat.convertTo(matFloat, CvType.CV_32F)
            Core.split(matFloat, channels)
            val rGain = wbInfo.redGain.toDouble().coerceIn(0.85, 1.18)
            val gGain = wbInfo.greenGain.toDouble().coerceIn(0.85, 1.18)
            val bGain = wbInfo.blueGain.toDouble().coerceIn(0.85, 1.18)
            Core.multiply(channels[0], Scalar(rGain), channels[0])
            Core.multiply(channels[1], Scalar(gGain), channels[1])
            Core.multiply(channels[2], Scalar(bGain), channels[2])
            Core.merge(channels, mergedFloat)
            mergedFloat.convertTo(clamped, CvType.CV_8U)
            return clamped.clone()
        } finally {
            matFloat.release()
            channels.forEach { it.release() }
            mergedFloat.release()
            clamped.release()
        }
    }
    fun applyToneMapping(mat: Mat, shadowLift: Float = 0.08f, highlightRecovery: Float = 0.12f, contrast: Float = 1.1f): Mat {
        val lut = MatOfByte()
        val lutData = ByteArray(256)
        val thresh = 1.0 - highlightRecovery
        for (i in 0..255) {
            val normalized = i / 255.0
            val lifted = normalized * (1.0 - shadowLift) + shadowLift
            val recovered = if (lifted > thresh) {
                thresh + (lifted - thresh) * 0.5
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