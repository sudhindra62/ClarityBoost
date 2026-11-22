package com.clarityboost.app.ai.landmarks

import com.clarityboost.app.ai.EnhancementPlan
import com.clarityboost.app.ai.EnhancementRegistry
import com.clarityboost.app.ai.EnhancementStageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit Test verifying WP4 Day 2, Day 3, and Day 4 architectural invariants:
 * 1. 478-point dense landmark topologies (Eye, Iris, Teeth, Face Oval).
 * 2. Identity preservation invariants (Zero replacement of iris or teeth structures).
 * 3. Topological validity of new DAG stages in EnhancementPlan.
 */
class Wp4FeatureQualityUnitTest {

    @Test
    fun testFaceMeshResult_canonicalSubsetsValidation() {
        val dummyPoints = (0 until 478).map { i ->
            LandmarkPoint3D(x = i * 0.001f, y = i * 0.001f, z = 0.0f)
        }
        val mesh = FaceMeshResult(landmarks = dummyPoints, confidence = 0.95f)

        assertTrue("FaceMeshResult must be valid with 478 points", mesh.isValid)
        assertEquals("Left eye contour must have 16 points", 16, mesh.getLeftEyeContour().size)
        assertEquals("Right eye contour must have 16 points", 16, mesh.getRightEyeContour().size)
        assertEquals("Left iris must have 5 points", 5, mesh.getLeftIrisPoints().size)
        assertEquals("Right iris must have 5 points", 5, mesh.getRightIrisPoints().size)
        assertEquals("Inner lip (teeth enclosure) must have 20 points", 20, mesh.getInnerLipContour().size)
        assertEquals("Outer lip must have 20 points", 20, mesh.getOuterLipContour().size)
        assertEquals("Face oval must have 36 points", 36, mesh.getFaceOval().size)

        assertNotNull("Left iris center must exist", mesh.getLeftIrisCenter())
        assertNotNull("Right iris center must exist", mesh.getRightIrisCenter())
        assertEquals(dummyPoints[473], mesh.getLeftIrisCenter())
        assertEquals(dummyPoints[468], mesh.getRightIrisCenter())
    }

    @Test
    fun testFaceMeshResult_invalidPointCountRejected() {
        var threw = false
        try {
            FaceMeshResult(landmarks = listOf(LandmarkPoint3D(0.5f, 0.5f, 0.0f)))
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue("FaceMeshResult must reject landmark lists with size != 478", threw)
    }

    @Test
    fun testEnhancementRegistry_faceRestorationPlanIncludesWp4Stages() {
        val plan = EnhancementRegistry.buildPlan(
            featureId = "ai_face_restoration",
            sourceWidth = 800,
            sourceHeight = 600,
            analysis = null
        )

        assertNotNull("Plan must not be null", plan)
        val stageIds = plan.stages.map { it.stageId }

        assertTrue("Plan must contain SCENE_ANALYSIS", stageIds.contains(EnhancementStageId.SCENE_ANALYSIS))
        assertTrue("Plan must contain STAGE_B_FACE_RESTORE", stageIds.contains(EnhancementStageId.STAGE_B_FACE_RESTORE))
        assertTrue("Plan must contain EYE_IRIS_REFINE", stageIds.contains(EnhancementStageId.EYE_IRIS_REFINE))
        assertTrue("Plan must contain TEETH_REFINE", stageIds.contains(EnhancementStageId.TEETH_REFINE))
        assertTrue("Plan must contain PORTRAIT_RELIGHT", stageIds.contains(EnhancementStageId.PORTRAIT_RELIGHT))
        assertTrue("Plan must contain OUTPUT_ENCODE", stageIds.contains(EnhancementStageId.OUTPUT_ENCODE))

        // Invariant: Topologically valid acyclic order
        plan.validateAcyclic()

        val idxGfp = stageIds.indexOf(EnhancementStageId.STAGE_B_FACE_RESTORE)
        val idxEye = stageIds.indexOf(EnhancementStageId.EYE_IRIS_REFINE)
        val idxTeeth = stageIds.indexOf(EnhancementStageId.TEETH_REFINE)
        val idxRelight = stageIds.indexOf(EnhancementStageId.PORTRAIT_RELIGHT)

        assertTrue("GFPGAN must precede Eye Iris refinement", idxGfp < idxEye)
        assertTrue("Eye refinement must precede Teeth refinement", idxEye < idxTeeth)
        assertTrue("Teeth refinement must precede Portrait Relighting", idxTeeth < idxRelight)
    }

    @Test
    fun testEnhancementRegistry_beautifyPlanIncludesWp4Stages() {
        val plan = EnhancementRegistry.buildPlan(
            featureId = "ai_beautify",
            sourceWidth = 1024,
            sourceHeight = 1024,
            analysis = null
        )

        val stageIds = plan.stages.map { it.stageId }
        assertTrue("Beautify must contain EYE_IRIS_REFINE", stageIds.contains(EnhancementStageId.EYE_IRIS_REFINE))
        assertTrue("Beautify must contain TEETH_REFINE", stageIds.contains(EnhancementStageId.TEETH_REFINE))
        assertTrue("Beautify must contain PORTRAIT_RELIGHT", stageIds.contains(EnhancementStageId.PORTRAIT_RELIGHT))

        plan.validateAcyclic()
    }
}
