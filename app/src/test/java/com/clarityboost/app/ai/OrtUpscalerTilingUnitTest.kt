package com.clarityboost.app.ai

import org.junit.Assert.*
import org.junit.Test

class OrtUpscalerTilingUnitTest {

    @Test
    fun test_tile_generation_across_all_required_dimensions() {
        val requiredDims = listOf(1, 255, 256, 257, 270, 288, 300, 400, 480, 481, 500, 720, 1080)
        val tileSize = 256
        val overlap = 32
        val expectedStride = tileSize - overlap // 224

        for (dim in requiredDims) {
            val intervals = OrtUpscalerTilingHelper.generateTileIntervals(dim, tileSize, overlap)
            assertTrue("Intervals must not be empty for dim $dim", intervals.isNotEmpty())

            // 1. First interval starts at 0
            assertEquals("First interval must start at 0 for dim $dim", 0, intervals.first().start)

            // 2. Final interval ends at dim
            assertEquals("Final interval must end at dim for dim $dim", dim, intervals.last().end)

            // 3. Every interval has positive length and remains within bounds
            for (intv in intervals) {
                assertTrue("Interval length must be positive: $intv", intv.length > 0)
                assertTrue("Interval start must be >= 0: $intv", intv.start >= 0)
                assertTrue("Interval end must be <= dim: $intv", intv.end <= dim)
            }

            // 4. Consecutive intervals advance by expected stride (no excessive repositioning)
            for (k in 1 until intervals.size) {
                val advance = intervals[k].start - intervals[k - 1].start
                assertEquals("Consecutive tile starts must advance by stride ($expectedStride)", expectedStride, advance)
                
                // Adjacent overlap check
                val actualOverlap = intervals[k - 1].end - intervals[k].start
                assertTrue("Adjacent overlap must be positive: $actualOverlap", actualOverlap > 0)
                assertEquals("Adjacent overlap must equal nominal overlap ($overlap)", overlap, actualOverlap)
            }

            // 5. Complete pixel coverage without gaps
            val covered = BooleanArray(dim)
            for (intv in intervals) {
                for (p in intv.start until intv.end) {
                    covered[p] = true
                }
            }
            for (p in 0 until dim) {
                assertTrue("Pixel $p uncovered in dim $dim", covered[p])
            }
        }
    }

    @Test
    fun test_1d_and_2d_partition_of_unity_weights_sum_to_one() {
        val testDims = listOf(1, 255, 256, 257, 270, 288, 300, 400, 480, 481, 500, 720, 1080)
        val scale = 4

        for (dim in testDims) {
            val intervals = OrtUpscalerTilingHelper.generateTileIntervals(dim)
            val weights = OrtUpscalerTilingHelper.computeWeights1D(intervals, dim, scale)
            val outDim = dim * scale
            val accW = FloatArray(outDim)

            for (k in intervals.indices) {
                val s = intervals[k].start * scale
                val w = weights[k]
                for (i in w.indices) {
                    accW[s + i] += w[i]
                }
            }

            for (i in 0 until outDim) {
                assertTrue("Zero or negative weight at coord $i in dim $dim: ${accW[i]}", accW[i] > 0.0f)
                assertEquals("Weight sum mismatch at coord $i in dim $dim", 1.0f, accW[i], 0.001f)
            }
        }

        // 2D verification for 400x300 and 270x270 (including all 4 corners)
        val wIn = 400
        val hIn = 300
        val wOut = wIn * scale
        val hOut = hIn * scale
        val xInts = OrtUpscalerTilingHelper.generateTileIntervals(wIn)
        val yInts = OrtUpscalerTilingHelper.generateTileIntervals(hIn)
        val wxList = OrtUpscalerTilingHelper.computeWeights1D(xInts, wIn, scale)
        val wyList = OrtUpscalerTilingHelper.computeWeights1D(yInts, hIn, scale)

        val acc2D = Array(hOut) { FloatArray(wOut) }
        for (idxY in yInts.indices) {
            val yInt = yInts[idxY]
            val wy = wyList[idxY]
            val y0 = yInt.start * scale
            for (idxX in xInts.indices) {
                val xInt = xInts[idxX]
                val wx = wxList[idxX]
                val x0 = xInt.start * scale

                for (r in wy.indices) {
                    val wY = wy[r]
                    for (c in wx.indices) {
                        acc2D[y0 + r][x0 + c] += wY * wx[c]
                    }
                }
            }
        }

        // Verify all 4 image corners are covered and sum to 1.0
        val corners = listOf(
            Pair(0, 0),
            Pair(wOut - 1, 0),
            Pair(0, hOut - 1),
            Pair(wOut - 1, hOut - 1)
        )
        for ((cx, cy) in corners) {
            assertEquals("Corner ($cx, $cy) must have weight 1.0", 1.0f, acc2D[cy][cx], 0.001f)
        }

        // Verify entire 2D image
        for (y in 0 until hOut) {
            for (x in 0 until wOut) {
                assertTrue("Zero weight at ($x, $y)", acc2D[y][x] > 0.0f)
                assertEquals("Weight sum mismatch at ($x, $y)", 1.0f, acc2D[y][x], 0.001f)
            }
        }
    }

    @Test
    fun test_invalid_parameters_rejected() {
        // Invalid dimension <= 0
        try {
            OrtUpscalerTilingHelper.generateTileIntervals(0, 256, 32)
            fail("Expected IllegalArgumentException for dim=0")
        } catch (_: IllegalArgumentException) {}

        try {
            OrtUpscalerTilingHelper.generateTileIntervals(-10, 256, 32)
            fail("Expected IllegalArgumentException for dim < 0")
        } catch (_: IllegalArgumentException) {}

        // Invalid tile size <= 0
        try {
            OrtUpscalerTilingHelper.generateTileIntervals(400, 0, 32)
            fail("Expected IllegalArgumentException for tileSize=0")
        } catch (_: IllegalArgumentException) {}

        // Invalid overlap >= tileSize
        try {
            OrtUpscalerTilingHelper.generateTileIntervals(400, 256, 256)
            fail("Expected IllegalArgumentException for overlap >= tileSize")
        } catch (_: IllegalArgumentException) {}

        // Invalid overlap < 0
        try {
            OrtUpscalerTilingHelper.generateTileIntervals(400, 256, -1)
            fail("Expected IllegalArgumentException for overlap < 0")
        } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun test_production_memory_estimation_logic() {
        // 1. Standard 400x400 input -> 1600x1600 output (2,560,000 pixels)
        val est400 = OrtUpscalerTilingHelper.estimateMemory(
            inWidth = 400,
            inHeight = 400,
            scale = 4,
            availableMemoryBytes = 512L * 1024L * 1024L // 512 MB heap
        )
        assertEquals(1600, est400.outputWidth)
        assertEquals(1600, est400.outputHeight)
        assertEquals(2560000L, est400.totalOutputPixels)
        assertEquals(1024, est400.rowBandHeight) // minOf(1600, 256 * 4 = 1024)
        assertTrue("400x400 must be admissible on 512MB heap", est400.isAdmissible)
        assertNull(est400.rejectionReason)

        // 2. 1080x1920 input -> 4320x7680 output (33,177,600 pixels)
        val est1080 = OrtUpscalerTilingHelper.estimateMemory(
            inWidth = 1080,
            inHeight = 1920,
            scale = 4,
            availableMemoryBytes = 1024L * 1024L * 1024L // 1 GB heap
        )
        assertEquals(4320, est1080.outputWidth)
        assertEquals(7680, est1080.outputHeight)
        assertEquals(33177600L, est1080.totalOutputPixels)
        assertEquals(1024, est1080.rowBandHeight) // capped at tileSize * scale = 1024 rows
        // Peak accumulator bytes = 4320 * 1024 * 16 = 70,778,880 bytes (~67.5 MB)
        assertEquals(4320L * 1024L * 16L, est1080.peakAccumulatorBytes)
        // Output bitmap = 33177600 * 4 = 132,710,400 bytes (~126.5 MB)
        assertEquals(33177600L * 4L, est1080.outputBitmapBytes)

        // 3. Excessive resolution rejection (> 33,177,600 pixels)
        val estExcess = OrtUpscalerTilingHelper.estimateMemory(
            inWidth = 2000,
            inHeight = 5000, // 8000 x 20000 = 160,000,000 pixels
            scale = 4
        )
        assertFalse("Excessive resolution must be rejected", estExcess.isAdmissible)
        assertNotNull(estExcess.rejectionReason)
    }

    @Test
    fun test_rolling_band_numerical_equivalence_with_full_frame() {
        val inW = 300
        val inH = 350
        val scale = 4
        val tileSize = 256
        val overlap = 32
        val outW = inW * scale
        val outH = inH * scale

        val xInts = OrtUpscalerTilingHelper.generateTileIntervals(inW, tileSize, overlap)
        val yInts = OrtUpscalerTilingHelper.generateTileIntervals(inH, tileSize, overlap)
        val wxList = OrtUpscalerTilingHelper.computeWeights1D(xInts, inW, scale)
        val wyList = OrtUpscalerTilingHelper.computeWeights1D(yInts, inH, scale)

        // 1. Full-frame reference accumulation
        val fullR = FloatArray(outW * outH)
        val fullW = FloatArray(outW * outH)

        for (idxY in yInts.indices) {
            val yInt = yInts[idxY]
            val wy = wyList[idxY]
            val y0 = yInt.start * scale
            val th = yInt.length * scale

            for (idxX in xInts.indices) {
                val xInt = xInts[idxX]
                val wx = wxList[idxX]
                val x0 = xInt.start * scale
                val tw = xInt.length * scale

                for (r in 0 until th) {
                    val gy = y0 + r
                    val wY = wy[r]
                    val rowOff = gy * outW
                    for (c in 0 until tw) {
                        val gx = x0 + c
                        val w2d = wY * wx[c]
                        // Mock tile value based on coordinate
                        val v = ((gy * 31 + gx * 17) % 255) / 255.0f
                        fullR[rowOff + gx] += v * w2d
                        fullW[rowOff + gx] += w2d
                    }
                }
            }
        }

        // 2. Rolling row-band accumulation (bandHeight = minOf(outH, tileSize * scale) = 1024)
        val bandHeight = minOf(outH, tileSize * scale)
        val bandR = FloatArray(outW * bandHeight)
        val bandW = FloatArray(outW * bandHeight)
        val bandedResultR = FloatArray(outW * outH)
        var flushedRows = 0

        for (idxY in yInts.indices) {
            val yInt = yInts[idxY]
            val wy = wyList[idxY]
            val y0 = yInt.start * scale
            val th = yInt.length * scale

            for (idxX in xInts.indices) {
                val xInt = xInts[idxX]
                val wx = wxList[idxX]
                val x0 = xInt.start * scale
                val tw = xInt.length * scale

                for (r in 0 until th) {
                    val gy = y0 + r
                    val bandRow = gy % bandHeight
                    val bandRowOff = bandRow * outW
                    val wY = wy[r]
                    for (c in 0 until tw) {
                        val gx = x0 + c
                        val w2d = wY * wx[c]
                        val v = ((gy * 31 + gx * 17) % 255) / 255.0f
                        bandR[bandRowOff + gx] += v * w2d
                        bandW[bandRowOff + gx] += w2d
                    }
                }
            }

            // Flush rows
            val flushLimit = if (idxY < yInts.size - 1) yInts[idxY + 1].start * scale else outH
            for (y in flushedRows until flushLimit) {
                val bandRow = y % bandHeight
                val bandRowOff = bandRow * outW
                val outRowOff = y * outW
                for (x in 0 until outW) {
                    val idx = bandRowOff + x
                    val w = bandW[idx]
                    assertTrue("Weight must be positive at row $y col $x", w > 0f)
                    bandedResultR[outRowOff + x] = bandR[idx] / w

                    // Clear for circular reuse
                    bandR[idx] = 0f
                    bandW[idx] = 0f
                }
            }
            flushedRows = flushLimit
        }

        assertEquals(outH, flushedRows)

        // 3. Verify numerical equivalence between full-frame and rolling band
        for (y in 0 until outH) {
            val rowOff = y * outW
            for (x in 0 until outW) {
                val expected = fullR[rowOff + x] / fullW[rowOff + x]
                val actual = bandedResultR[rowOff + x]
                assertEquals("Mismatch at ($x, $y)", expected, actual, 0.0001f)
            }
        }
    }
}
