package com.clarityboost.app.ai

import com.clarityboost.app.data.enhancement.ColorProfile
import com.clarityboost.app.data.enhancement.FaceScaleCategory
import com.clarityboost.app.data.enhancement.ResolutionCategory
import com.clarityboost.app.data.enhancement.SceneAnalysis
import com.clarityboost.app.data.enhancement.WhiteBalanceInfo
import com.clarityboost.app.domain.model.EnhancementType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EnhancementProductionExecutionTest {

    private fun createSyntheticSceneAnalysis(faceCount: Int = 0): SceneAnalysis {
        return SceneAnalysis(
            brightness = 0.50f,
            contrast = 0.50f,
            sharpness = 0.60f,
            noiseLevel = 0.15f,
            dynamicRange = 0.5f,
            saturation = 0.5f,
            isLowLight = false,
            isBacklit = false,
            isPortrait = faceCount > 0,
            isHighNoise = false,
            isSoft = false,
            hasWashedColors = false,
            hasCompressionArtifacts = false,
            hasShadowClipping = false,
            hasHighlightClipping = false,
            faceCount = faceCount,
            faceRegions = emptyList(),
            textureScore = 0.5f,
            recommendedProfile = ColorProfile.NATURAL,
            skinAreaRatio = 0.0f,
            isSkinHeavy = false,
            whiteBalance = WhiteBalanceInfo(6000, false, false, 1f, 1f, 1f),
            needsWhiteBalanceCorrection = false,
            resolutionCategory = ResolutionCategory.HD,
            aspectRatio = 1.0f,
            megapixels = 1.0f,
            faceScaleCategory = FaceScaleCategory.NONE,
            blurScore = 0.4f,
            qualityScore = 0.7f,
            recommendedStages = emptyList(),
            recommendationReason = "",
            faceDetectionFailed = false
        )
    }

    // =========================================================================
    // SECTION A: Feature Identity Contract Tests
    // =========================================================================

    @Test
    fun feature_identity_unique_14_primary_ids() {
        val allIds = EnhancementType.PRIMARY_14_MODES.map { it.featureId }
        assertEquals("Primary modes must have exactly 14 entries", 14, allIds.size)
        assertEquals("All 14 feature IDs must be strictly unique", 14, allIds.distinct().size)
    }

    @Test
    fun feature_identity_legacy_enum_compatibility() {
        // Legacy jobs persisted with enum names must map to their canonical featureId
        val legacyUpscale = EnhancementType.valueOf("UPSCALE_4X")
        assertEquals("ai_uhd_upscaling", legacyUpscale.featureId)

        val legacyFace = EnhancementType.valueOf("RESTORE_FACE")
        assertEquals("ai_face_restoration", legacyFace.featureId)

        val legacyNoise = EnhancementType.valueOf("REMOVE_NOISE")
        assertEquals("ai_denoise", legacyNoise.featureId)
    }

    @Test
    fun feature_identity_planned_features_rejected_pre_flight() {
        val plannedModes = listOf("scratch_removal", "ai_colorization")
        for (mode in plannedModes) {
            try {
                EnhancementRegistry.buildPlan(mode, 512, 512, null)
                fail("buildPlan must reject planned Phase 6 mode: $mode")
            } catch (e: UnsupportedOperationException) {
                assertTrue("Error message must indicate Phase 6", e.message?.contains("Phase 6") == true)
            }
        }
    }

    // =========================================================================
    // SECTION B: Plan Execution State Machine & Lifecycle Tests
    // =========================================================================

    @Test
    fun plan_lifecycle_state_transitions() {
        val plan = EnhancementPlan(
            feature = EnhancementType.UPSCALE,
            sourceWidth = 512,
            sourceHeight = 512,
            stages = listOf(
                EnhancementStage(EnhancementStageId.SCENE_ANALYSIS),
                EnhancementStage(EnhancementStageId.OUTPUT_ENCODE, dependencies = listOf(EnhancementStageId.SCENE_ANALYSIS))
            )
        )

        assertEquals("Initial state must be PENDING", PlanExecutionState.PENDING, plan.state)
        assertEquals(0.0f, plan.progress, 0.001f)
        assertFalse(plan.isCancelled)

        // Cancel
        plan.cancel()
        assertEquals(PlanExecutionState.CANCELLED, plan.state)
        assertTrue(plan.isCancelled)
    }

    @Test
    fun plan_cancellation_aborts_progress_monotonically() {
        val plan = EnhancementRegistry.buildPlan("ai_face_restoration", 600, 600, null)
        val stages = plan.stages

        var previousProgress = -1.0f
        for (stage in stages) {
            val pStart = plan.computeProgress(stage.stageId, 0.0f)
            assertTrue("Progress must be non-decreasing at stage start", pStart >= previousProgress)
            previousProgress = pStart

            val pMid = plan.computeProgress(stage.stageId, 0.5f)
            assertTrue("Progress must be non-decreasing at intra-stage", pMid >= previousProgress)
            previousProgress = pMid

            val pEnd = plan.computeProgress(stage.stageId, 1.0f)
            assertTrue("Progress must be non-decreasing at stage end", pEnd >= previousProgress)
            previousProgress = pEnd
        }
        assertEquals(1.0f, previousProgress, 0.01f)
    }

    // =========================================================================
    // SECTION C: Processing Isolation Tests (Zero Cross-Contamination)
    // =========================================================================

    @Test
    fun isolation_uhd_upscaling_never_invokes_gfpgan_or_face_restoration() {
        // Even when faces are present, standalone UHD Upscaling must NEVER include STAGE_B_FACE_RESTORE
        val analysisWithFaces = createSyntheticSceneAnalysis(faceCount = 3)
        val plan = EnhancementRegistry.buildPlan("ai_uhd_upscaling", 800, 800, analysisWithFaces)

        val stageIds = plan.stages.map { it.stageId }
        assertTrue("UHD Upscaling must execute STAGE_A_UPSCALE", stageIds.contains(EnhancementStageId.STAGE_A_UPSCALE))
        assertFalse("UHD Upscaling must NEVER execute STAGE_B_FACE_RESTORE", stageIds.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))

        val requiredModels = plan.totalRequiredModels()
        assertTrue("Must require Real-ESRGAN", requiredModels.contains(EnhancementRegistry.MODEL_REAL_ESRGAN))
        assertFalse("Must NEVER require GFPGAN", requiredModels.contains(EnhancementRegistry.MODEL_GFPGAN))
    }

    @Test
    fun isolation_face_restoration_never_invokes_upscaler_or_background_stages() {
        val plan = EnhancementRegistry.buildPlan("ai_face_restoration", 800, 800, null)

        val stageIds = plan.stages.map { it.stageId }
        assertTrue("Must contain STAGE_B_FACE_RESTORE", stageIds.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertFalse("Must NEVER contain STAGE_A_UPSCALE", stageIds.contains(EnhancementStageId.STAGE_A_UPSCALE))
        assertFalse("Must NEVER contain PRE_DENOISE", stageIds.contains(EnhancementStageId.PRE_DENOISE))
        assertFalse("Must NEVER contain SMART_SHARPEN", stageIds.contains(EnhancementStageId.SMART_SHARPEN))
        assertFalse("Must NEVER contain BACKGROUND_DEFOCUS", stageIds.contains(EnhancementStageId.BACKGROUND_DEFOCUS))

        val requiredModels = plan.totalRequiredModels()
        assertTrue("Must require GFPGAN", requiredModels.contains(EnhancementRegistry.MODEL_GFPGAN))
        assertFalse("Must NEVER require Real-ESRGAN", requiredModels.contains(EnhancementRegistry.MODEL_REAL_ESRGAN))
    }

    @Test
    fun isolation_denoise_never_invokes_neural_models() {
        val plan = EnhancementRegistry.buildPlan("ai_denoise", 1024, 1024, null)

        val stageIds = plan.stages.map { it.stageId }
        assertEquals(listOf(EnhancementStageId.SCENE_ANALYSIS, EnhancementStageId.PRE_DENOISE, EnhancementStageId.OUTPUT_ENCODE), stageIds)
        assertTrue("Denoise must require zero neural models", plan.totalRequiredModels().isEmpty())
    }

    @Test
    fun isolation_smart_sharpening_never_invokes_deblur() {
        val plan = EnhancementRegistry.buildPlan("smart_sharpening", 1024, 1024, null)

        val stageIds = plan.stages.map { it.stageId }
        assertTrue("Smart sharpen must execute SMART_SHARPEN", stageIds.contains(EnhancementStageId.SMART_SHARPEN))
        assertFalse("Smart sharpen must NEVER execute PRE_DEBLUR", stageIds.contains(EnhancementStageId.PRE_DEBLUR))
        assertTrue("Smart sharpen requires zero neural models", plan.totalRequiredModels().isEmpty())
    }

    @Test
    fun isolation_low_light_uses_dedicated_handler_pipeline() {
        val plan = EnhancementRegistry.buildPlan("low_light_enhancement", 1024, 1024, null)

        val stageIds = plan.stages.map { it.stageId }
        assertTrue("Low light must execute LOW_LIGHT_ADJUST", stageIds.contains(EnhancementStageId.LOW_LIGHT_ADJUST))
        assertTrue("Low light must execute COLOR_CORRECTION", stageIds.contains(EnhancementStageId.COLOR_CORRECTION))
        assertFalse("Low light must NEVER execute STAGE_A_UPSCALE", stageIds.contains(EnhancementStageId.STAGE_A_UPSCALE))
        assertFalse("Low light must NEVER execute STAGE_B_FACE_RESTORE", stageIds.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
    }

    // =========================================================================
    // SECTION D: Monotonic Progress Guarantees
    // =========================================================================

    @Test
    fun progress_computation_bounded_between_zero_and_one() {
        for (feature in EnhancementType.PRIMARY_14_MODES) {
            if (feature.featureId == "scratch_removal" || feature.featureId == "ai_colorization") continue
            val plan = EnhancementRegistry.buildPlan(feature.featureId, 640, 480, null)
            for (stage in plan.stages) {
                val p0 = plan.computeProgress(stage.stageId, 0.0f)
                val p50 = plan.computeProgress(stage.stageId, 0.5f)
                val p100 = plan.computeProgress(stage.stageId, 1.0f)

                assertTrue("Progress at 0% must be >= 0.0", p0 >= 0.0f)
                assertTrue("Progress must be monotonic: p0 <= p50", p0 <= p50)
                assertTrue("Progress must be monotonic: p50 <= p100", p50 <= p100)
                assertTrue("Progress at 100% must be <= 1.0", p100 <= 1.0f)
            }
        }
    }
}
