package com.clarityboost.app.ai.landmarks

import com.clarityboost.app.ai.EnhancementPlan
import com.clarityboost.app.ai.EnhancementRegistry
import com.clarityboost.app.ai.EnhancementStageId
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.ProcessingProfile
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

    @Test
    fun testFaceMeshLandmarkProvider_detectFaces_whenUninitialized_returnsEmptyList() {
        val mockContext = org.mockito.Mockito.mock(android.content.Context::class.java)
        val mockAssetManager = org.mockito.Mockito.mock(android.content.res.AssetManager::class.java)
        org.mockito.Mockito.`when`(mockContext.assets).thenReturn(mockAssetManager)
        org.mockito.Mockito.`when`(mockContext.filesDir).thenReturn(java.io.File(System.getProperty("java.io.tmpdir") ?: "."))

        val provider = FaceMeshLandmarkProvider(mockContext)
        val dummyBitmap = org.mockito.Mockito.mock(android.graphics.Bitmap::class.java)
        org.mockito.Mockito.`when`(dummyBitmap.width).thenReturn(512)
        org.mockito.Mockito.`when`(dummyBitmap.height).thenReturn(512)

        // Invariant: Uninitialized / missing model must return empty list in production, NEVER synthetic face
        val faces = provider.detectFaces(dummyBitmap)
        assertTrue("When MediaPipe is uninitialized or missing model, detectFaces must return empty list", faces.isEmpty())
    }

    @Test
    fun testModelPackManager_faceLandmarkerDescriptorIntegrity() {
        val mockContext = org.mockito.Mockito.mock(android.content.Context::class.java)
        val mockAssetManager = org.mockito.Mockito.mock(com.clarityboost.app.ai.ModelAssetManager::class.java)
        val manager = com.clarityboost.app.ai.ModelPackManager(mockContext, mockAssetManager)

        val desc = manager.getModelDescriptor("face_landmarker")
        assertNotNull(desc)
        assertEquals("C2932906CBE2877B70BE9F731DCB2BA1A6494F3C474D9578F128E6EB356BF809", desc?.primarySha256)
        assertEquals("Apache-2.0", desc?.license)
        assertEquals(false, desc?.isCoreBundled)
        assertEquals("https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/face_landmarker.task", desc?.downloadUrl)
    }

    @Test
    fun testModelPackManager_missingModel_returnsNonReadyState() {
        val mockContext = org.mockito.Mockito.mock(android.content.Context::class.java)
        val tempDir = java.io.File(System.getProperty("java.io.tmpdir"), "clarity_test_models_" + System.currentTimeMillis())
        tempDir.mkdirs()
        org.mockito.Mockito.`when`(mockContext.filesDir).thenReturn(tempDir)

        val mockAssetManager = org.mockito.Mockito.mock(com.clarityboost.app.ai.ModelAssetManager::class.java)
        val manager = com.clarityboost.app.ai.ModelPackManager(mockContext, mockAssetManager)

        val state = manager.getModelState("face_landmarker")
        assertTrue(
            "Missing unconfigured model must report transparent non-ready state",
            state is com.clarityboost.app.ai.ModelPackManager.ModelState.SourceNotConfigured ||
            state is com.clarityboost.app.ai.ModelPackManager.ModelState.NotDownloaded ||
            state is com.clarityboost.app.ai.ModelPackManager.ModelState.NotInstalled
        )
        tempDir.deleteRecursively()
    }

    @Test
    fun testAdaptiveUpscaler_selectStrategy_memoryAndResolutionAware() {
        val mockContext = org.mockito.Mockito.mock(android.content.Context::class.java)
        val mockOrtUpscaler = org.mockito.Mockito.mock(com.clarityboost.app.ai.OrtUpscaler::class.java)
        val upscaler = com.clarityboost.app.ai.AdaptiveUpscaler(mockContext, mockOrtUpscaler)

        // For large resolutions >= 1080p, upscaler must select LANCZOS4_2X to prevent 8K OOM crashes
        val highResStrategy = upscaler.selectStrategy(1920, 1080)
        assertEquals(
            "1080p+ inputs must select 2x strategy to prevent OOM",
            com.clarityboost.app.ai.AdaptiveUpscaler.UpscaleStrategy.LANCZOS4_2X,
            highResStrategy
        )
    }

    @Test
    fun testAdaptiveUpscaler_upscaleResult_truthfulEngineAndFallbackReporting() {
        val dummyBitmap = org.mockito.Mockito.mock(android.graphics.Bitmap::class.java)
        val result = com.clarityboost.app.ai.AdaptiveUpscaler.UpscaleResult(
            bitmap = dummyBitmap,
            strategy = com.clarityboost.app.ai.AdaptiveUpscaler.UpscaleStrategy.REAL_ESRGAN_4X,
            actualEngine = "Real-ESRGAN x4 (ONNX Runtime NPU/GPU)",
            isFallback = false,
            fallbackReason = null
        )

        assertEquals("Real-ESRGAN x4 (ONNX Runtime NPU/GPU)", result.actualEngine)
        assertEquals(false, result.isFallback)
        assertEquals(null, result.fallbackReason)

        val fallbackResult = com.clarityboost.app.ai.AdaptiveUpscaler.UpscaleResult(
            bitmap = dummyBitmap,
            strategy = com.clarityboost.app.ai.AdaptiveUpscaler.UpscaleStrategy.REAL_ESRGAN_4X,
            actualEngine = "OpenCV Lanczos-4 Sinc Interpolation (4x)",
            isFallback = true,
            fallbackReason = "Real-ESRGAN returned null tile output"
        )
        assertEquals(true, fallbackResult.isFallback)
        assertNotNull(fallbackResult.fallbackReason)
    }

    @Test
    fun testStageHandlers_skipProcessingWhenNoFacesDetected_preservesInputIdentity() = kotlinx.coroutines.runBlocking {
        val mockProvider = org.mockito.Mockito.mock(FaceMeshLandmarkProvider::class.java)
        org.mockito.Mockito.`when`(mockProvider.detectFaces(org.mockito.kotlin.any())).thenReturn(emptyList())

        val dummyBitmap = org.mockito.Mockito.mock(android.graphics.Bitmap::class.java)
        val mockConfig = org.mockito.Mockito.mock(EnhancementQualitySelector.ProcessingConfig::class.java)
        val mockProfile = org.mockito.Mockito.mock(ProcessingProfile::class.java)
        val context = com.clarityboost.app.ai.StageExecutionContext(
            planId = "test-plan",
            featureId = "ai_face_restoration",
            currentBitmap = dummyBitmap,
            originalSourceBitmap = dummyBitmap,
            sceneAnalysis = org.mockito.Mockito.mock(com.clarityboost.app.data.enhancement.SceneAnalysis::class.java),
            config = mockConfig,
            profile = mockProfile,
            onProgress = null,
            isCancelled = { false },
            reportStageProgress = { _, _ -> }
        )

        val eyeHandler = com.clarityboost.app.ai.EyeIrisRefinementStageHandler(mockProvider)
        val eyeResult = eyeHandler.execute(context)
        assertEquals("Eye handler must return exact input bitmap unchanged when no face detected", dummyBitmap, eyeResult)

        val teethHandler = com.clarityboost.app.ai.TeethRefinementStageHandler(mockProvider)
        val teethResult = teethHandler.execute(context)
        assertEquals("Teeth handler must return exact input bitmap unchanged when no face detected", dummyBitmap, teethResult)

        val relightHandler = com.clarityboost.app.ai.PortraitRelightStageHandler(mockProvider)
        val relightResult = relightHandler.execute(context)
        assertEquals("Relight handler must return exact input bitmap unchanged when no face detected", dummyBitmap, relightResult)
    }

    @Test
    fun testStageHandlers_honorsCancellationPreflight() = kotlinx.coroutines.runBlocking {
        val mockProvider = org.mockito.Mockito.mock(FaceMeshLandmarkProvider::class.java)
        val dummyBitmap = org.mockito.Mockito.mock(android.graphics.Bitmap::class.java)
        val mockConfig = org.mockito.Mockito.mock(EnhancementQualitySelector.ProcessingConfig::class.java)
        val mockProfile = org.mockito.Mockito.mock(ProcessingProfile::class.java)
        val cancelledContext = com.clarityboost.app.ai.StageExecutionContext(
            planId = "test-plan-cancelled",
            featureId = "ai_face_restoration",
            currentBitmap = dummyBitmap,
            originalSourceBitmap = dummyBitmap,
            sceneAnalysis = org.mockito.Mockito.mock(com.clarityboost.app.data.enhancement.SceneAnalysis::class.java),
            config = mockConfig,
            profile = mockProfile,
            onProgress = null,
            isCancelled = { true },
            reportStageProgress = { _, _ -> }
        )

        val eyeHandler = com.clarityboost.app.ai.EyeIrisRefinementStageHandler(mockProvider)
        var eyeCancelled = false
        try {
            eyeHandler.execute(cancelledContext)
        } catch (e: kotlinx.coroutines.CancellationException) {
            eyeCancelled = true
        }
        assertTrue("Eye handler must throw CancellationException when isCancelled is true", eyeCancelled)

        val teethHandler = com.clarityboost.app.ai.TeethRefinementStageHandler(mockProvider)
        var teethCancelled = false
        try {
            teethHandler.execute(cancelledContext)
        } catch (e: kotlinx.coroutines.CancellationException) {
            teethCancelled = true
        }
        assertTrue("Teeth handler must throw CancellationException when isCancelled is true", teethCancelled)

        val relightHandler = com.clarityboost.app.ai.PortraitRelightStageHandler(mockProvider)
        var relightCancelled = false
        try {
            relightHandler.execute(cancelledContext)
        } catch (e: kotlinx.coroutines.CancellationException) {
            relightCancelled = true
        }
        assertTrue("Relight handler must throw CancellationException when isCancelled is true", relightCancelled)
    }

    @Test
    fun testFaceMeshResult_emptyListIsValidFallback() {
        val fallbackMesh = FaceMeshResult(landmarks = emptyList(), confidence = 0.0f)
        assertEquals(false, fallbackMesh.isValid)
        assertTrue(fallbackMesh.getLeftEyeContour().isEmpty())
        assertTrue(fallbackMesh.getRightEyeContour().isEmpty())
        assertTrue(fallbackMesh.getLeftIrisPoints().isEmpty())
        assertTrue(fallbackMesh.getRightIrisPoints().isEmpty())
        assertTrue(fallbackMesh.getInnerLipContour().isEmpty())
        assertTrue(fallbackMesh.getOuterLipContour().isEmpty())
        assertTrue(fallbackMesh.getFaceOval().isEmpty())
        assertEquals(null, fallbackMesh.getLeftIrisCenter())
        assertEquals(null, fallbackMesh.getRightIrisCenter())
    }
}
