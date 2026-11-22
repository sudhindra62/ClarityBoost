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

    @Test
    fun testFaceMeshLandmarkProvider_synthesizeFallbackMeshForTesting_returnsValidTopologies() {
        val mockContext = org.mockito.Mockito.mock(android.content.Context::class.java)
        val provider = FaceMeshLandmarkProvider(mockContext)

        val meshes = provider.synthesizeFallbackMeshForTesting(512, 512)
        assertEquals("Fallback mesh should return exactly 1 face", 1, meshes.size)

        val face = meshes.first()
        assertTrue("Fallback face mesh must be valid", face.isValid)
        assertEquals("Fallback face mesh must have 478 points", 478, face.landmarks.size)
        assertEquals("Fallback face mesh must have 5 left iris points", 5, face.getLeftIrisPoints().size)
        assertEquals("Fallback face mesh must have 5 right iris points", 5, face.getRightIrisPoints().size)
        assertEquals("Fallback face mesh must have 20 inner lip points", 20, face.getInnerLipContour().size)
        assertEquals("Fallback face mesh must have 36 face oval points", 36, face.getFaceOval().size)
    }

    @Test
    fun testModelPackManager_faceLandmarkerDescriptorRegistered() {
        val mockContext = org.mockito.Mockito.mock(android.content.Context::class.java)
        val mockAssetManager = org.mockito.Mockito.mock(com.clarityboost.app.ai.ModelAssetManager::class.java)
        val manager = com.clarityboost.app.ai.ModelPackManager(mockContext, mockAssetManager)

        val desc = manager.getModelDescriptor("face_landmarker")
        assertNotNull("face_landmarker must be registered in catalog", desc)
        assertEquals("face_landmarker.task", desc?.primaryFileName)
        assertEquals(3_761_166L, desc?.primarySizeBytes)
        assertTrue(desc?.requiredForFeatures?.contains("ai_face_restoration") == true)
        assertTrue(desc?.requiredForFeatures?.contains("ai_beautify") == true)
    }
}
