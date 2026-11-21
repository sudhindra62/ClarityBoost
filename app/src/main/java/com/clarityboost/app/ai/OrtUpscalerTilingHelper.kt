package com.clarityboost.app.ai

import kotlin.math.cos

/**
 * Shared production tiling geometry and resource estimation helper for OrtUpscaler.
 * Strictly implements the coordinator-specified interval generation,
 * exact partition of unity raised-cosine weighting, and checked memory budgeting.
 */
object OrtUpscalerTilingHelper {

    data class TileInterval(val start: Int, val end: Int) {
        val length: Int get() = end - start
    }

    data class MemoryEstimate(
        val outputWidth: Int,
        val outputHeight: Int,
        val totalOutputPixels: Long,
        val rowBandHeight: Int,
        val peakAccumulatorBytes: Long,
        val outputBitmapBytes: Long,
        val totalWorkingSetBytes: Long,
        val isAdmissible: Boolean,
        val rejectionReason: String?
    )

    /**
     * Strict tile interval generator.
     * 1. The first interval starts at 0.
     * 2. Subsequent intervals advance by stride = (tileSize - overlap).
     * 3. The final tile is permitted to be smaller than the nominal tileSize.
     * 4. Every input coordinate [0, dim - 1] is covered without gaps.
     * 5. No excessive final-tile repositioning is introduced.
     */
    fun generateTileIntervals(dim: Int, tileSize: Int = 256, overlap: Int = 32): List<TileInterval> {
        require(dim > 0) { "Dimension must be positive: $dim" }
        require(tileSize > 0) { "Tile size must be positive: $tileSize" }
        require(overlap in 0 until tileSize) { "Overlap must be in [0, tileSize): $overlap" }

        if (dim <= tileSize) {
            return listOf(TileInterval(0, dim))
        }

        val intervals = mutableListOf<TileInterval>()
        val stride = tileSize - overlap
        var start = 0
        while (start < dim) {
            val end = minOf(start + tileSize, dim)
            intervals.add(TileInterval(start, end))
            if (end == dim) break
            start += stride
        }
        return intervals
    }

    /**
     * Computes 1D raised-cosine weights for each tile interval guaranteeing
     * exact partition of unity (sum == 1.000000) across every output coordinate.
     */
    fun computeWeights1D(intervals: List<TileInterval>, dim: Int, scale: Int = 4): List<FloatArray> {
        val weights = mutableListOf<FloatArray>()
        val pi = Math.PI.toFloat()

        for (k in intervals.indices) {
            val s = intervals[k].start
            val e = intervals[k].end
            val x0 = s * scale
            val x1 = e * scale
            val len = x1 - x0
            val w = FloatArray(len) { 1.0f }

            // Left overlap with tile k - 1
            if (k > 0) {
                val prevEnd = intervals[k - 1].end
                val ovLeft = (prevEnd - s) * scale
                val rampLen = minOf(ovLeft, len)
                for (i in 0 until rampLen) {
                    val d = i + 0.5f
                    val ramp = 0.5f * (1.0f - cos(pi * d / ovLeft.toFloat()))
                    w[i] = minOf(w[i], ramp)
                }
            }

            // Right overlap with tile k + 1
            if (k < intervals.size - 1) {
                val nextStart = intervals[k + 1].start
                val ovRight = (e - nextStart) * scale
                val rampLen = minOf(ovRight, len)
                for (i in 0 until rampLen) {
                    val d = (ovRight - 1 - i) + 0.5f
                    val ramp = 0.5f * (1.0f - cos(pi * d / ovRight.toFloat()))
                    val targetIdx = len - ovRight + i
                    if (targetIdx in 0 until len) {
                        w[targetIdx] = minOf(w[targetIdx], ramp)
                    }
                }
            }
            weights.add(w)
        }
        return weights
    }

    /**
     * Calculates peak memory requirements and performs admission checks
     * using checked Long arithmetic.
     *
     * Working set accounting:
     * - Bounded row-band accumulator: (outputWidth * rowBandHeight * 16 bytes)
     * - Incremental flush buffer: (outputWidth * 64 rows * 4 bytes)
     * - ARGB_8888 output bitmap: (outputWidth * outputHeight * 4 bytes)
     * Full-frame unbanded worst case is 24 bytes per output pixel.
     */
    fun estimateMemory(
        inWidth: Int,
        inHeight: Int,
        scale: Int = 4,
        tileSize: Int = 256,
        maxSupportedPixels: Long = 33_177_600L, // 4320 x 7680 (1080p enlarged 4x)
        availableMemoryBytes: Long = Runtime.getRuntime().maxMemory()
    ): MemoryEstimate {
        require(inWidth > 0 && inHeight > 0) { "Input dimensions must be positive: ${inWidth}x${inHeight}" }
        require(scale > 0) { "Scale must be positive: $scale" }

        val checkedOutW = inWidth.toLong() * scale
        val checkedOutH = inHeight.toLong() * scale

        if (checkedOutW > Int.MAX_VALUE || checkedOutH > Int.MAX_VALUE) {
            return MemoryEstimate(
                outputWidth = 0, outputHeight = 0, totalOutputPixels = 0L,
                rowBandHeight = 0, peakAccumulatorBytes = 0L, outputBitmapBytes = 0L,
                totalWorkingSetBytes = 0L, isAdmissible = false,
                rejectionReason = "Scaled dimensions exceed integer limits: ${checkedOutW}x${checkedOutH}"
            )
        }

        val outW = checkedOutW.toInt()
        val outH = checkedOutH.toInt()
        val totalPixels = checkedOutW * checkedOutH

        if (totalPixels > maxSupportedPixels) {
            return MemoryEstimate(
                outputWidth = outW, outputHeight = outH, totalOutputPixels = totalPixels,
                rowBandHeight = 0, peakAccumulatorBytes = 0L, outputBitmapBytes = 0L,
                totalWorkingSetBytes = 0L, isAdmissible = false,
                rejectionReason = "Total output pixels ($totalPixels) exceed safety maximum ($maxSupportedPixels)"
            )
        }

        // Bounded row-band height = tileSize * scale (exact maximum active row span)
        // In row-major processing with tile size T and stride S, rows are flushed when interval m finishes.
        // The maximum distance between the newest active row and the lowest unflushed row is strictly T * scale.
        val rowBandHeight = minOf(outH, tileSize * scale)
        val peakAccumulatorBytes = outW.toLong() * rowBandHeight * 16L // 4 float channels (R, G, B, W)
        val rowBufferBytes = outW.toLong() * 4L                        // reusable transfer row
        val outputBitmapBytes = totalPixels * 4L                       // ARGB_8888 destination bitmap
        val inputStorageBytes = inWidth.toLong() * inHeight.toLong() * 7L // 4 bytes input Bitmap + 3 bytes RGB Mat
        val tileAndOnnxOverheadBytes = 35L * 1024L * 1024L             // ONNX tensors, FloatBuffer, OpenCV submat & session overhead
        val totalWorkingSetBytes = peakAccumulatorBytes + rowBufferBytes + outputBitmapBytes + inputStorageBytes + tileAndOnnxOverheadBytes

        // Available memory admission check: require working set <= 75% of max heap
        val safetyReserveBytes = (availableMemoryBytes * 0.75).toLong()
        val isAdmissible = totalWorkingSetBytes <= safetyReserveBytes
        val rejectionReason = if (!isAdmissible) {
            "Required working set (${totalWorkingSetBytes / (1024 * 1024)} MB) exceeds 75% safety reserve of heap (${safetyReserveBytes / (1024 * 1024)} MB)"
        } else null

        return MemoryEstimate(
            outputWidth = outW,
            outputHeight = outH,
            totalOutputPixels = totalPixels,
            rowBandHeight = rowBandHeight,
            peakAccumulatorBytes = peakAccumulatorBytes,
            outputBitmapBytes = outputBitmapBytes,
            totalWorkingSetBytes = totalWorkingSetBytes,
            isAdmissible = isAdmissible,
            rejectionReason = rejectionReason
        )
    }
}
