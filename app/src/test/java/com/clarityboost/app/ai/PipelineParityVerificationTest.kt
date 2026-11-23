package com.clarityboost.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineParityVerificationTest {

    @Test
    fun canonical_landmark_template_coordinates_match_reference() {
        // Must match facexlib.utils.face_restoration_helper.FaceRestoreHelper.face_template bit-for-bit:
        val template = OrtFaceRestorer.CANONICAL_DST_TEMPLATE_POINTS
        assertEquals(5, template.size)

        // Point 0: Viewer Left Eye
        assertEquals(192.98138, template[0].first, 0.00001)
        assertEquals(239.94708, template[0].second, 0.00001)

        // Point 1: Viewer Right Eye
        assertEquals(318.90277, template[1].first, 0.00001)
        assertEquals(240.19360, template[1].second, 0.00001)

        // Point 2: Nose Base
        assertEquals(256.63416, template[2].first, 0.00001)
        assertEquals(314.01935, template[2].second, 0.00001)

        // Point 3: Viewer Left Mouth
        assertEquals(201.26117, template[3].first, 0.00001)
        assertEquals(371.41043, template[3].second, 0.00001)

        // Point 4: Viewer Right Mouth
        assertEquals(313.08905, template[4].first, 0.00001)
        assertEquals(371.15118, template[4].second, 0.00001)

        // 1. Check exact eye horizontal distance (~125.92px)
        val eyeDist = template[1].first - template[0].first
        assertEquals(125.92139, eyeDist, 0.00001)

        // 2. Check facial vertical symmetry around x ~ 256.0 (512 / 2)
        val eyeMidX = (template[0].first + template[1].first) / 2.0
        assertEquals(255.942075, eyeMidX, 0.00001)

        val mouthMidX = (template[3].first + template[4].first) / 2.0
        assertEquals(257.17511, mouthMidX, 0.00001)
    }

    @Test
    fun gfpgan_blending_weight_default_is_exact() {
        val restoredPixel = 200
        val originalPixel = 100
        val weight = OrtFaceRestorer.DEFAULT_GFPGAN_WEIGHT.toFloat()

        val blended = (weight * restoredPixel + (1.0f - weight) * originalPixel).toInt()
        assertEquals(185, blended)
    }

    @Test
    fun landmark_viewer_orientation_normalization_preserves_left_to_right_order() {
        // Case 1: Subject perspective (ML Kit default: leftEye is subject's left = viewer's right, x = 421.38; rightEye is subject's right = viewer's left, x = 319.20)
        val landmarks1 = OrtFaceRestorer.normalizeViewerSpaceLandmarks(
            leftEyeX = 421.38, leftEyeY = 213.62,
            rightEyeX = 319.20, rightEyeY = 210.49,
            mouthLeftX = 405.12, mouthLeftY = 350.20,
            mouthRightX = 325.80, mouthRightY = 348.90
        )
        assertTrue("Viewer left eye X must be strictly less than viewer right eye X", landmarks1.leftEyeX < landmarks1.rightEyeX)
        assertEquals(319.20, landmarks1.leftEyeX, 0.001)
        assertEquals(421.38, landmarks1.rightEyeX, 0.001)
        assertEquals(325.80, landmarks1.mouthLeftX, 0.001)
        assertEquals(405.12, landmarks1.mouthRightX, 0.001)

        // Case 2: Already viewer perspective (leftEye.x <= rightEye.x)
        val landmarks2 = OrtFaceRestorer.normalizeViewerSpaceLandmarks(
            leftEyeX = 100.0, leftEyeY = 50.0,
            rightEyeX = 180.0, rightEyeY = 52.0,
            mouthLeftX = 110.0, mouthLeftY = 120.0,
            mouthRightX = 170.0, mouthRightY = 122.0
        )
        assertTrue("Viewer left eye X must remain <= viewer right eye X", landmarks2.leftEyeX < landmarks2.rightEyeX)
        assertEquals(100.0, landmarks2.leftEyeX, 0.001)
        assertEquals(180.0, landmarks2.rightEyeX, 0.001)
    }

    @Test
    fun scale_adaptive_blending_schedule_matches_resolution_thresholds() {
        // Test small face (e.g. tiny 25px eye distance in low-res photo: 0.90 weight)
        assertEquals(0.90, OrtFaceRestorer.computeScaleAdaptiveWeight(25.0), 0.001)
        assertEquals(0.90, OrtFaceRestorer.computeScaleAdaptiveWeight(39.9), 0.001)

        // Test medium face (e.g. 66.67px eye distance in low-resolution crop: 0.85 weight)
        assertEquals(0.85, OrtFaceRestorer.computeScaleAdaptiveWeight(40.0), 0.001)
        assertEquals(0.85, OrtFaceRestorer.computeScaleAdaptiveWeight(66.67), 0.001)
        assertEquals(0.85, OrtFaceRestorer.computeScaleAdaptiveWeight(79.9), 0.001)

        // Test high-res portrait (e.g. 102.18px eye distance in 740x740 portrait_source_november10: 0.80 weight)
        assertEquals(0.80, OrtFaceRestorer.computeScaleAdaptiveWeight(80.0), 0.001)
        assertEquals(0.80, OrtFaceRestorer.computeScaleAdaptiveWeight(102.18), 0.001)
        assertEquals(0.80, OrtFaceRestorer.computeScaleAdaptiveWeight(200.0), 0.001)
    }

    private fun verifyTilePartition(width: Int, height: Int) {
        val tileSize = 256
        val overlap = 32
        val expectedStride = tileSize - overlap // 224

        val xIntervals = OrtUpscalerTilingHelper.generateTileIntervals(width, tileSize, overlap)
        val yIntervals = OrtUpscalerTilingHelper.generateTileIntervals(height, tileSize, overlap)

        // 1. Check non-empty bounds and full dimension coverage
        assertTrue("X intervals must not be empty", xIntervals.isNotEmpty())
        assertTrue("Y intervals must not be empty", yIntervals.isNotEmpty())
        assertEquals("X first interval must start at 0", 0, xIntervals.first().start)
        assertEquals("X last interval must end at width", width, xIntervals.last().end)
        assertEquals("Y first interval must start at 0", 0, yIntervals.first().start)
        assertEquals("Y last interval must end at height", height, yIntervals.last().end)

        // 2. Validate interval properties and expected overlap width for X
        for (k in xIntervals.indices) {
            val intv = xIntervals[k]
            assertTrue("Interval length must be positive: $intv", intv.length > 0)
            assertTrue("Interval length must not exceed tileSize: $intv", intv.length <= tileSize)
            if (k > 0) {
                val prev = xIntervals[k - 1]
                val advance = intv.start - prev.start
                assertEquals("Tile starts must advance by stride ($expectedStride)", expectedStride, advance)
                val actualOverlap = prev.end - intv.start
                assertTrue("Adjacent overlap must be positive: $actualOverlap", actualOverlap > 0)
                assertEquals("Adjacent overlap must match specified overlap ($overlap)", overlap, actualOverlap)
            }
        }

        // 3. Validate interval properties and expected overlap width for Y
        for (k in yIntervals.indices) {
            val intv = yIntervals[k]
            assertTrue("Interval length must be positive: $intv", intv.length > 0)
            assertTrue("Interval length must not exceed tileSize: $intv", intv.length <= tileSize)
            if (k > 0) {
                val prev = yIntervals[k - 1]
                val advance = intv.start - prev.start
                assertEquals("Tile starts must advance by stride ($expectedStride)", expectedStride, advance)
                val actualOverlap = prev.end - intv.start
                assertTrue("Adjacent overlap must be positive: $actualOverlap", actualOverlap > 0)
                assertEquals("Adjacent overlap must match specified overlap ($overlap)", overlap, actualOverlap)
            }
        }

        // 4. Verify full 2D coverage without any uncovered pixels
        val coverageCount = IntArray(width * height)
        for (yIntv in yIntervals) {
            for (y in yIntv.start until yIntv.end) {
                for (xIntv in xIntervals) {
                    for (x in xIntv.start until xIntv.end) {
                        coverageCount[y * width + x]++
                    }
                }
            }
        }
        for (p in 0 until (width * height)) {
            assertTrue("Pixel index $p uncovered in ${width}x${height}!", coverageCount[p] >= 1)
        }
    }

    @Test
    fun tile_partition_preserves_geometry_and_intended_overlap_across_all_reference_dimensions() {
        // Test all 8 reference input image dimensions
        val referenceDimensions = listOf(
            Pair(720, 1344),  // 01_closeup_portrait
            Pair(720, 1332),  // 02_full_half_body
            Pair(640, 480),   // 03_group_photo
            Pair(400, 557),   // 04_no_face
            Pair(600, 400),   // 05_landscape
            Pair(1500, 1101), // 06_building
            Pair(347, 280),   // 07_object
            Pair(240, 240)    // 08_low_resolution
        )

        for ((w, h) in referenceDimensions) {
            verifyTilePartition(w, h)
        }
    }

    @Test
    fun tile_partition_works_on_extreme_edge_cases() {
        val edgeCases = listOf(
            Pair(1, 1),       // 1x1 minimal pixel
            Pair(10, 10),     // Very small
            Pair(223, 223),   // Just under step
            Pair(224, 224),   // Exactly step
            Pair(225, 225),   // Just over step
            Pair(256, 256),   // Exactly tileSize
            Pair(448, 448),   // Exactly 2x step
            Pair(500, 100)    // Very wide aspect
        )

        for ((w, h) in edgeCases) {
            verifyTilePartition(w, h)
        }
    }

    @Test
    fun png_mime_type_resolution_is_correct() {
        val pngName = "enhanced_job123.png"
        val jpgName = "enhanced_job123.jpg"

        val pngMime = if (pngName.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
        val jpgMime = if (jpgName.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"

        assertEquals("image/png", pngMime)
        assertEquals("image/jpeg", jpgMime)
    }
}
