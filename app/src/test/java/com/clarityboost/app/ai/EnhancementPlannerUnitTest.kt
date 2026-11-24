package com.clarityboost.app.ai

import android.graphics.Rect
import com.clarityboost.app.data.enhancement.ColorProfile
import com.clarityboost.app.data.enhancement.FaceScaleCategory
import com.clarityboost.app.data.enhancement.ResolutionCategory
import com.clarityboost.app.data.enhancement.SceneAnalysis
import com.clarityboost.app.data.enhancement.WhiteBalanceInfo
import com.clarityboost.app.domain.model.EnhancementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EnhancementPlannerUnitTest {

    private fun createSyntheticSceneAnalysis(
        brightness: Float = 0.50f,
        contrast: Float = 0.50f,
        sharpness: Float = 0.60f,
        noiseLevel: Float = 0.15f,
        isLowLight: Boolean = false,
        isHighNoise: Boolean = false,
        isSoft: Boolean = false,
        hasCompressionArtifacts: Boolean = false,
        faceCount: Int = 0,
        needsWhiteBalanceCorrection: Boolean = false
    ): SceneAnalysis {
        return SceneAnalysis(
            brightness = brightness,
            contrast = contrast,
            sharpness = sharpness,
            noiseLevel = noiseLevel,
            dynamicRange = 0.5f,
            saturation = 0.5f,
            isLowLight = isLowLight,
            isBacklit = false,
            isPortrait = faceCount > 0,
            isHighNoise = isHighNoise,
            isSoft = isSoft,
            hasWashedColors = false,
            hasCompressionArtifacts = hasCompressionArtifacts,
            hasShadowClipping = false,
            hasHighlightClipping = false,
            faceCount = faceCount,
            faceRegions = if (faceCount > 0) listOf(Rect(100, 100, 300, 300)) else emptyList(),
            textureScore = 0.5f,
            recommendedProfile = ColorProfile.NATURAL,
            skinAreaRatio = if (faceCount > 0) 0.15f else 0.0f,
            isSkinHeavy = false,
            whiteBalance = WhiteBalanceInfo(6000, false, false, 1f, 1f, 1f),
            needsWhiteBalanceCorrection = needsWhiteBalanceCorrection,
            resolutionCategory = ResolutionCategory.HD,
            aspectRatio = 1.0f,
            megapixels = 1.0f,
            faceScaleCategory = if (faceCount > 0) FaceScaleCategory.MEDIUM else FaceScaleCategory.NONE,
            blurScore = 1f - sharpness,
            qualityScore = 0.7f,
            recommendedStages = emptyList(),
            recommendationReason = "",
            faceDetectionFailed = false
        )
    }

    @Test
    fun feature_registry_covers_all_14_mandatory_charter_modes() {
        val features = EnhancementRegistry.FEATURES
        assertEquals("EnhancementRegistry must register all 14 mandatory Charter modes", 14, features.size)

        val expectedIds = listOf(
            "ai_auto_enhance",
            "ai_face_restoration",
            "ai_uhd_upscaling",
            "ai_denoise",
            "ai_deblur",
            "old_photo_restoration",
            "ai_colorization",
            "scratch_removal",
            "background_enhance",
            "ai_beautify",
            "color_correction",
            "low_light_enhancement",
            "jpeg_artifact_removal",
            "smart_sharpening"
        )

        for (id in expectedIds) {
            assertTrue("Expected feature $id must exist in registry", features.containsKey(id))
            val feat = features.getValue(id)
            assertTrue("Display name must not be blank for $id", feat.displayName.isNotBlank())
            assertTrue("Description must not be blank for $id", feat.description.isNotBlank())
            assertTrue("Default stages must not be empty for $id", feat.defaultStages.isNotEmpty())
        }
    }

    @Test
    fun feature_isolation_guarantees_distinct_default_pipelines() {
        val faceRestore = EnhancementRegistry.FEATURES.getValue("ai_face_restoration")
        val upscaling = EnhancementRegistry.FEATURES.getValue("ai_uhd_upscaling")
        val denoise = EnhancementRegistry.FEATURES.getValue("ai_denoise")
        val lowLight = EnhancementRegistry.FEATURES.getValue("low_light_enhancement")

        // Face Restoration must route to STAGE_B_FACE_RESTORE and require GFPGAN model
        assertTrue(faceRestore.defaultStages.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertTrue(faceRestore.requiredModels.contains(EnhancementRegistry.MODEL_GFPGAN))
        assertFalse(faceRestore.defaultStages.contains(EnhancementStageId.STAGE_A_UPSCALE))

        // UHD Upscaling must route to STAGE_A_UPSCALE and require Real-ESRGAN model
        assertTrue(upscaling.defaultStages.contains(EnhancementStageId.STAGE_A_UPSCALE))
        assertTrue(upscaling.requiredModels.contains(EnhancementRegistry.MODEL_REAL_ESRGAN))
        assertFalse(upscaling.defaultStages.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))

        // Denoise must be dedicated and NOT silently invoke neural face models
        assertTrue(denoise.defaultStages.contains(EnhancementStageId.PRE_DENOISE))
        assertFalse(denoise.requiredModels.contains(EnhancementRegistry.MODEL_GFPGAN))

        // Low-Light must route to LOW_LIGHT_ADJUST
        assertTrue(lowLight.defaultStages.contains(EnhancementStageId.LOW_LIGHT_ADJUST))
    }

    @Test
    fun enhancement_plan_validates_acyclic_dependencies() {
        // Valid linear plan
        val validPlan = EnhancementPlan(
            feature = EnhancementType.UPSCALE,
            sourceWidth = 512,
            sourceHeight = 512,
            stages = listOf(
                EnhancementStage(EnhancementStageId.SCENE_ANALYSIS, dependencies = emptyList()),
                EnhancementStage(EnhancementStageId.STAGE_A_UPSCALE, dependencies = listOf(EnhancementStageId.SCENE_ANALYSIS)),
                EnhancementStage(EnhancementStageId.OUTPUT_ENCODE, dependencies = listOf(EnhancementStageId.STAGE_A_UPSCALE))
            )
        )
        validPlan.validateAcyclic()
        assertEquals(3, validPlan.stages.size)

        // Invalid plan: dependency appears AFTER stage (violates topological ordering)
        var exceptionThrown = false
        try {
            EnhancementPlan(
                feature = EnhancementType.UPSCALE,
                sourceWidth = 512,
                sourceHeight = 512,
                stages = listOf(
                    EnhancementStage(EnhancementStageId.STAGE_A_UPSCALE, dependencies = listOf(EnhancementStageId.SCENE_ANALYSIS)),
                    EnhancementStage(EnhancementStageId.SCENE_ANALYSIS, dependencies = emptyList())
                )
            )
        } catch (e: IllegalArgumentException) {
            exceptionThrown = true
        }
        assertTrue("Acyclic validation must reject backwards dependencies", exceptionThrown)

        // Invalid plan: duplicate stage
        var duplicateThrown = false
        try {
            EnhancementPlan(
                feature = EnhancementType.DENOISE,
                sourceWidth = 512,
                sourceHeight = 512,
                stages = listOf(
                    EnhancementStage(EnhancementStageId.PRE_DENOISE),
                    EnhancementStage(EnhancementStageId.PRE_DENOISE)
                )
            )
        } catch (e: IllegalArgumentException) {
            duplicateThrown = true
        }
        assertTrue("Acyclic validation must reject duplicate stages", duplicateThrown)
    }

    @Test
    fun auto_enhance_plan_adapts_to_scene_analysis_metrics() {
        // Case 1: Low-light, high-noise portrait with small resolution (<1080p)
        val analysis1 = createSyntheticSceneAnalysis(
            brightness = 0.20f,
            isLowLight = true,
            isHighNoise = true,
            faceCount = 1
        )
        val plan1 = EnhancementRegistry.buildPlan(EnhancementType.AUTO, 640, 480, analysis1)
        val stageIds1 = plan1.stages.map { it.stageId }

        assertTrue("Plan 1 must contain PRE_DENOISE", stageIds1.contains(EnhancementStageId.PRE_DENOISE))
        assertTrue("Plan 1 must contain STAGE_B_FACE_RESTORE for faceCount=1", stageIds1.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertTrue("Plan 1 must contain NATURAL_CLARITY", stageIds1.contains(EnhancementStageId.NATURAL_CLARITY))
        assertTrue("Plan 1 must contain SMART_SHARPEN", stageIds1.contains(EnhancementStageId.SMART_SHARPEN))
        assertTrue("Plan 1 must end with OUTPUT_ENCODE", stageIds1.last() == EnhancementStageId.OUTPUT_ENCODE)

        // Case 2: Clean 4K landscape photo with zero faces
        val analysis2 = createSyntheticSceneAnalysis(
            brightness = 0.55f,
            sharpness = 0.75f,
            noiseLevel = 0.08f,
            faceCount = 0
        )
        val plan2 = EnhancementRegistry.buildPlan(EnhancementType.AUTO, 3840, 2160, analysis2)
        val stageIds2 = plan2.stages.map { it.stageId }

        assertFalse("Clean 4K landscape must NOT include PRE_DENOISE", stageIds2.contains(EnhancementStageId.PRE_DENOISE))
        assertFalse("Clean 4K landscape must NOT include STAGE_B_FACE_RESTORE (zero faces)", stageIds2.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertTrue("Clean 4K landscape must include NATURAL_CLARITY", stageIds2.contains(EnhancementStageId.NATURAL_CLARITY))
        assertTrue("Clean 4K landscape must include SMART_SHARPEN", stageIds2.contains(EnhancementStageId.SMART_SHARPEN))
    }

    @Test
    fun selective_gfpgan_gating_gates_face_restoration_when_face_is_already_sharp() {
        // High-quality, sharp portrait (sharpness >= 0.65, not soft)
        val sharpFaceAnalysis = createSyntheticSceneAnalysis(
            brightness = 0.55f,
            sharpness = 0.82f,
            isSoft = false,
            faceCount = 1
        )
        val plan = EnhancementRegistry.buildPlan(EnhancementType.AUTO, 1080, 1920, sharpFaceAnalysis)
        val stageIds = plan.stages.map { it.stageId }

        // Must gate GFPGAN: do NOT restore faces that are already sharp, preventing synthetic identity alteration
        assertFalse("Sharp face (sharpness >= 0.65) must NOT invoke STAGE_B_FACE_RESTORE", stageIds.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertTrue("Sharp face portrait must still apply NATURAL_CLARITY", stageIds.contains(EnhancementStageId.NATURAL_CLARITY))

        // Check clarity profile selected is LIGHT for high-sharpness input
        val clarityStage = plan.stages.first { it.stageId == EnhancementStageId.NATURAL_CLARITY }
        assertEquals(NaturalClarityProfile.LIGHT, clarityStage.parameters["profile"])
    }

    @Test
    fun selective_gfpgan_gating_invokes_face_restoration_when_face_is_soft_or_degraded() {
        // Low-quality / degraded portrait (sharpness < 0.65 or isSoft=true)
        val softFaceAnalysis = createSyntheticSceneAnalysis(
            brightness = 0.40f,
            sharpness = 0.45f,
            isSoft = true,
            faceCount = 1
        )
        val plan = EnhancementRegistry.buildPlan(EnhancementType.AUTO, 640, 480, softFaceAnalysis)
        val stageIds = plan.stages.map { it.stageId }

        // Must invoke GFPGAN: soft/degraded face genuinely requires restoration
        assertTrue("Soft face (sharpness < 0.65) must invoke STAGE_B_FACE_RESTORE", stageIds.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertTrue(stageIds.contains(EnhancementStageId.NATURAL_CLARITY))

        // Check clarity profile selected is STRONG for soft input
        val clarityStage = plan.stages.first { it.stageId == EnhancementStageId.NATURAL_CLARITY }
        assertEquals(NaturalClarityProfile.STRONG, clarityStage.parameters["profile"])
    }

    @Test
    fun enhancement_plan_progress_and_cancellation() {
        val plan = EnhancementPlan(
            feature = EnhancementType.AUTO,
            sourceWidth = 720,
            sourceHeight = 1280,
            stages = listOf(
                EnhancementStage(EnhancementStageId.SCENE_ANALYSIS, weight = 0.20f),
                EnhancementStage(EnhancementStageId.STAGE_B_FACE_RESTORE, weight = 0.60f, dependencies = listOf(EnhancementStageId.SCENE_ANALYSIS)),
                EnhancementStage(EnhancementStageId.OUTPUT_ENCODE, weight = 0.20f, dependencies = listOf(EnhancementStageId.STAGE_B_FACE_RESTORE))
            )
        )

        // Progress computation
        val p1 = plan.computeProgress(EnhancementStageId.SCENE_ANALYSIS, 0.5f) // 0.10 / 1.0 = 0.10
        assertEquals(0.10f, p1, 0.01f)

        val p2 = plan.computeProgress(EnhancementStageId.STAGE_B_FACE_RESTORE, 0.5f) // (0.20 + 0.30) / 1.0 = 0.50
        assertEquals(0.50f, p2, 0.01f)

        val p3 = plan.computeProgress(EnhancementStageId.OUTPUT_ENCODE, 1.0f) // 1.0 / 1.0 = 1.0
        assertEquals(1.00f, p3, 0.01f)

        // Cancellation
        assertFalse(plan.isCancelled)
        plan.cancel()
        assertTrue(plan.isCancelled)
        assertEquals(PlanExecutionState.CANCELLED, plan.state)
    }

    @Test
    fun feature_identity_preserved_for_all_executable_modes() {
        val executableFeatureIds = listOf(
            "ai_auto_enhance",
            "ai_face_restoration",
            "ai_uhd_upscaling",
            "ai_denoise",
            "ai_deblur",
            "old_photo_restoration",
            "background_enhance",
            "ai_beautify",
            "color_correction",
            "low_light_enhancement",
            "jpeg_artifact_removal",
            "smart_sharpening"
        )

        for (featureId in executableFeatureIds) {
            val plan = EnhancementRegistry.buildPlan(featureId, 1024, 1024, null)
            assertEquals("Plan featureId must exactly match input featureId", featureId, plan.featureId)
            assertTrue("Plan stages must be non-empty", plan.stages.isNotEmpty())
            assertEquals("Plan must start with SCENE_ANALYSIS", EnhancementStageId.SCENE_ANALYSIS, plan.stages.first().stageId)
            assertEquals("Plan must end with OUTPUT_ENCODE", EnhancementStageId.OUTPUT_ENCODE, plan.stages.last().stageId)
            plan.validateAcyclic()
        }
    }

    @Test
    fun planned_phase6_features_blocked_from_execution() {
        val plannedIds = listOf("ai_colorization")
        for (id in plannedIds) {
            try {
                EnhancementRegistry.buildPlan(id, 1024, 1024, null)
                fail("buildPlan must throw UnsupportedOperationException for Phase 6 feature: $id")
            } catch (e: UnsupportedOperationException) {
                assertTrue("Exception message must cite Phase 6", e.message?.contains("Phase 6") == true)
            }
        }
    }

    @Test
    fun unknown_feature_id_strictly_rejected() {
        val unknownId = "non_existent_enhancement_mode"
        try {
            EnhancementType.fromFeatureId(unknownId)
            fail("EnhancementType.fromFeatureId must throw IllegalArgumentException for unknown ID")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains(unknownId) == true)
        }

        assertNull("fromFeatureIdOrNull must return null for unknown ID", EnhancementType.fromFeatureIdOrNull(unknownId))
        assertNotNull("fromFeatureIdOrNull must return valid enum for known ID", EnhancementType.fromFeatureIdOrNull("ai_auto_enhance"))

        try {
            EnhancementRegistry.buildPlan(unknownId, 512, 512, null)
            fail("EnhancementRegistry.buildPlan must throw IllegalArgumentException for unknown ID")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains(unknownId) == true)
        }
    }

    @Test
    fun feature_capability_status_honest_declarations() {
        val colorization = EnhancementRegistry.FEATURES.getValue("ai_colorization")
        assertEquals("AI Colorization must be marked PLANNED_PHASE6", FeatureCapabilityStatus.PLANNED_PHASE6, colorization.status)

        val scratch = EnhancementRegistry.FEATURES.getValue("scratch_removal")
        assertEquals("Scratch Removal is AVAILABLE_NATIVE via OpenCV morphological inpaint", FeatureCapabilityStatus.AVAILABLE_NATIVE, scratch.status)
        val scratchPlan = EnhancementRegistry.buildPlan("scratch_removal", 512, 512, null)
        assertTrue(scratchPlan.stages.any { it.stageId == EnhancementStageId.SCRATCH_INPAINT })

        val deblur = EnhancementRegistry.FEATURES.getValue("ai_deblur")
        assertEquals(FeatureCapabilityStatus.AVAILABLE_NEURAL, deblur.status)

        val oldPhoto = EnhancementRegistry.FEATURES.getValue("old_photo_restoration")
        assertEquals(FeatureCapabilityStatus.PROTOTYPE, oldPhoto.status)

        val auto = EnhancementRegistry.FEATURES.getValue("ai_auto_enhance")
        assertEquals(FeatureCapabilityStatus.AVAILABLE_NEURAL, auto.status)

        val denoise = EnhancementRegistry.FEATURES.getValue("ai_denoise")
        assertEquals(FeatureCapabilityStatus.AVAILABLE_NATIVE, denoise.status)
    }

    @Test
    fun low_light_gamma_formula_lifts_shadows_and_midtones_monotonically() {
        val gamma = LowLightGammaCurve.DEFAULT_GAMMA
        val lutData = LowLightGammaCurve.generateLut(gamma)
        val lut = IntArray(256) { lutData[it].toInt() and 0xFF }

        // 1. Boundary preservation
        assertEquals("Black point must remain 0", 0, lut[0])
        assertEquals("White point must remain 255", 255, lut[255])

        // 2. Monotonic shadow lifting (value must be strictly greater than input for 0 < i < 255)
        val shadowPixel = 51 // normalized = 0.20
        assertTrue("Shadow pixel 51 must be lifted, got ${lut[shadowPixel]}", lut[shadowPixel] > shadowPixel)
        assertEquals("Shadow pixel 51 should be lifted to ~80 (+57% lift)", 80, lut[shadowPixel])

        val midtonePixel = 128 // normalized ~ 0.50
        assertTrue("Midtone pixel 128 must be lifted, got ${lut[midtonePixel]}", lut[midtonePixel] > midtonePixel)
        assertEquals("Midtone pixel 128 should be lifted to ~155", 155, lut[midtonePixel])

        // 3. Monotonic non-decreasing across entire 0..255 range
        for (i in 0 until 255) {
            assertTrue("LUT must be monotonically non-decreasing at index $i: lut[$i]=${lut[i]}, lut[${i + 1}]=${lut[i + 1]}", lut[i + 1] >= lut[i])
        }

        // 4. Invalid gamma rejection
        try {
            LowLightGammaCurve.generateLut(-0.5f)
            fail("Negative gamma must be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("strictly positive") == true)
        }
    }
}
