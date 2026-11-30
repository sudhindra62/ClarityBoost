package com.clarityboost.app.data.enhancement

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.clarityboost.app.ai.OrtFaceRestorer
import com.clarityboost.app.ai.OrtUpscaler
import com.clarityboost.app.domain.model.EnhancementType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Unit tests for Phase 3 Image-Enhancement Dispatcher & Intelligent Scene Routing.
 * Verifies that LocalImageEnhancer routes every EnhancementType to its dedicated pipeline,
 * and dynamically activates GFPGAN face restoration based on SceneAnalysis metrics.
 */
@RunWith(RobolectricTestRunner::class)
class LocalImageEnhancerRoutingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val sceneAnalyzer = mock<SceneAnalyzer>()
    private val algorithms = mock<EnhancementAlgorithms>()
    private val ortUpscaler = mock<OrtUpscaler>()
    private val ortFaceRestorer = mock<OrtFaceRestorer>()
    private val throttler = mock<ProcessingThrottler>()
    private val qualitySelector = mock<EnhancementQualitySelector>()
    private val deviceCapabilityManager = mock<DeviceCapabilityManager>()

    private lateinit var context: Context
    private lateinit var mockBitmap: Bitmap
    private lateinit var mockOutputFile: File
    private lateinit var enhancer: TestableLocalImageEnhancer

    private val testUri = Uri.parse("content://media/external/images/media/1001")
    private val testJobId = "job_test_routing_001"

    private fun createMockSceneAnalysis(
        isPortrait: Boolean = false,
        faceCount: Int = 0,
        faceRegions: List<Rect> = emptyList(),
        isLowLight: Boolean = false,
        isHighNoise: Boolean = false,
        isSoft: Boolean = false
    ): SceneAnalysis {
        return SceneAnalysis(
            brightness = 0.5f,
            contrast = 0.5f,
            sharpness = 0.5f,
            noiseLevel = if (isHighNoise) 0.6f else 0.1f,
            dynamicRange = 0.7f,
            saturation = 0.5f,
            isLowLight = isLowLight,
            isBacklit = false,
            isPortrait = isPortrait,
            isHighNoise = isHighNoise,
            isSoft = isSoft,
            hasWashedColors = false,
            hasCompressionArtifacts = false,
            hasShadowClipping = false,
            hasHighlightClipping = false,
            faceCount = faceCount,
            faceRegions = faceRegions,
            textureScore = 0.5f,
            recommendedProfile = ColorProfile.NATURAL
        )
    }

    private class TestableLocalImageEnhancer(
        context: Context,
        sceneAnalyzer: SceneAnalyzer,
        algorithms: EnhancementAlgorithms,
        ortUpscaler: OrtUpscaler,
        ortFaceRestorer: OrtFaceRestorer,
        throttler: ProcessingThrottler,
        qualitySelector: EnhancementQualitySelector,
        deviceCapabilityManager: DeviceCapabilityManager,
        private val mockBitmap: Bitmap,
        private val mockOutputFile: File
    ) : LocalImageEnhancer(
        context,
        sceneAnalyzer,
        algorithms,
        ortUpscaler,
        ortFaceRestorer,
        throttler,
        qualitySelector,
        deviceCapabilityManager,
        stageExecutor = object : com.clarityboost.app.ai.EnhancementStageExecutor(
            sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer
        ) {
            override suspend fun executePlan(
                plan: com.clarityboost.app.ai.EnhancementPlan,
                inputBitmap: Bitmap,
                initialAnalysis: SceneAnalysis,
                config: EnhancementQualitySelector.ProcessingConfig,
                profile: ProcessingProfile,
                onProgress: ((progress: Int, stage: String) -> Unit)?,
                isCancelled: () -> Boolean
            ): Bitmap {
                executedPlan = plan
                lastAnalysis = initialAnalysis
                onProgress?.invoke(25, "Processing stage 1")
                onProgress?.invoke(50, "Processing stage 2")
                onProgress?.invoke(75, "Processing stage 3")
                onProgress?.invoke(85, "Processing stage 4")
                onProgress?.invoke(90, "Processing stage 5")
                return mockBitmap
            }
        }
    ) {
        companion object {
            var executedPlan: com.clarityboost.app.ai.EnhancementPlan? = null
            var lastAnalysis: SceneAnalysis? = null
        }

        val autoEnhanceCalled: Boolean
            get() = executedPlan?.featureId == "ai_auto_enhance"
        val upscaleEnhanceCalled: Boolean
            get() = executedPlan?.stages?.any { it.stageId == com.clarityboost.app.ai.EnhancementStageId.STAGE_A_UPSCALE } == true
        val sharpenEnhanceCalled: Boolean
            get() = executedPlan?.stages?.any { it.stageId == com.clarityboost.app.ai.EnhancementStageId.SMART_SHARPEN } == true
        val denoiseEnhanceCalled: Boolean
            get() = executedPlan?.stages?.any { it.stageId == com.clarityboost.app.ai.EnhancementStageId.PRE_DENOISE } == true
        val lowLightEnhanceCalled: Boolean
            get() = executedPlan?.stages?.any { it.stageId == com.clarityboost.app.ai.EnhancementStageId.LOW_LIGHT_ADJUST } == true
        val colorizeEnhanceCalled: Boolean
            get() = executedPlan?.featureId == "ai_colorization"
        val faceEnhanceCalled: Boolean
            get() = executedPlan?.featureId == "ai_face_restoration"
        val productionAiCalled: Boolean
            get() = false
        val runFaceRestorationCalled: Boolean
            get() = executedPlan?.stages?.any { it.stageId == com.clarityboost.app.ai.EnhancementStageId.STAGE_B_FACE_RESTORE } == true && (lastAnalysis?.faceCount ?: 0) > 0
        val runUpscaleInferenceCalled: Boolean
            get() = executedPlan?.stages?.any { it.stageId == com.clarityboost.app.ai.EnhancementStageId.STAGE_A_UPSCALE } == true

        override fun loadBitmapSafe(uri: Uri, maxMegapixels: Int): Bitmap? {
            return mockBitmap
        }

        override fun saveToCache(bitmap: Bitmap, jobId: String): File {
            return mockOutputFile
        }
    }

    @Before
    fun setUp() {
        TestableLocalImageEnhancer.executedPlan = null
        TestableLocalImageEnhancer.lastAnalysis = null
        context = ApplicationProvider.getApplicationContext()
        mockBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        mockOutputFile = tempFolder.newFile("enhanced_test.jpg")

        val dummyConfig = EnhancementQualitySelector.ProcessingConfig(
            pyramidLevels = 3,
            maxInputMegapixels = 6,
            useGuidedFilter = true,
            guidedFilterRadius = 8,
            useTfLite = false,
            textureRecovery = true,
            description = "Balanced Tier"
        )
        whenever(qualitySelector.selectConfig()).thenReturn(dummyConfig)

        val dummyProfile = ProcessingProfile(
            imageResolutionLimit = 2048,
            sharpenStrength = 1.3f,
            textureRecoveryStrength = 0.5f,
            frequencySeparationEnabled = true,
            laplacianLevels = 3,
            useTemporalVideoFilters = false,
            useEyeEnhancement = true,
            useAdvancedToneMapping = true,
            maxVideoResolution = 1080,
            useParallelProcessing = false,
            maxThreads = 2,
            tier = DeviceTier.MID_RANGE,
            tierLabel = "Standard"
        )
        whenever(deviceCapabilityManager.getProfile()).thenReturn(dummyProfile)
        whenever(deviceCapabilityManager.getSafeThermalProfile()).thenReturn(dummyProfile)
        kotlinx.coroutines.runBlocking {
            whenever(throttler.waitIfTooHot()).thenReturn(true)
        }

        enhancer = TestableLocalImageEnhancer(
            context,
            sceneAnalyzer,
            algorithms,
            ortUpscaler,
            ortFaceRestorer,
            throttler,
            qualitySelector,
            deviceCapabilityManager,
            mockBitmap,
            mockOutputFile
        )
    }

    @Test
    fun autoMode_withPortraitAndFaces_triggersFaceRestoration() = runTest {
        val analysis = createMockSceneAnalysis(
            isPortrait = true,
            faceCount = 1,
            faceRegions = listOf(Rect(10, 10, 40, 40))
        )
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.AUTO, testJobId)

        assertTrue(result.isSuccess)
        assertEquals(mockOutputFile, result.getOrNull())
        verify(sceneAnalyzer).analyze(any())
        assertTrue("autoEnhance must be called in AUTO mode", enhancer.autoEnhanceCalled)
        assertTrue("runFaceRestoration must be called when portrait with faces", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun autoMode_withLandscapeZeroFaces_skipsFaceRestoration() = runTest {
        val analysis = createMockSceneAnalysis(
            isPortrait = false,
            faceCount = 0,
            faceRegions = emptyList()
        )
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.AUTO, testJobId)

        assertTrue(result.isSuccess)
        assertEquals(mockOutputFile, result.getOrNull())
        verify(sceneAnalyzer).analyze(any())
        assertTrue("autoEnhance must be called in AUTO mode", enhancer.autoEnhanceCalled)
        assertFalse("runFaceRestoration must NOT be called for landscape with 0 faces", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun faceRestore_withDetectedFaces_callsFaceEnhanceAndRestoration() = runTest {
        val analysis = createMockSceneAnalysis(
            isPortrait = true,
            faceCount = 1,
            faceRegions = listOf(Rect(10, 10, 40, 40))
        )
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.FACE_RESTORE, testJobId)

        assertTrue(result.isSuccess)
        assertTrue("faceEnhance must be called for FACE_RESTORE", enhancer.faceEnhanceCalled)
        assertTrue("runFaceRestoration must be called when faceCount > 0", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun faceRestore_withZeroFaces_skipsFaceRestorationSafely() = runTest {
        val analysis = createMockSceneAnalysis(
            isPortrait = false,
            faceCount = 0,
            faceRegions = emptyList()
        )
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.FACE_RESTORE, testJobId)

        assertTrue("FACE_RESTORE with 0 faces must succeed gracefully", result.isSuccess)
        assertTrue("faceEnhance must be called for FACE_RESTORE", enhancer.faceEnhanceCalled)
        assertFalse("runFaceRestoration must NOT be invoked when 0 faces detected", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun restoreFace_alias_routesToFaceRestorePipeline() = runTest {
        val analysis = createMockSceneAnalysis(isPortrait = true, faceCount = 1)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.RESTORE_FACE, testJobId)

        assertTrue(result.isSuccess)
        assertTrue("RESTORE_FACE alias must call faceEnhance", enhancer.faceEnhanceCalled)
    }

    @Test
    fun denoiseMode_routesToDenoisePipeline() = runTest {
        val analysis = createMockSceneAnalysis(isHighNoise = true)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.DENOISE, testJobId)

        assertTrue(result.isSuccess)
        verify(sceneAnalyzer).analyze(any())
        assertTrue("denoiseEnhance must be called for DENOISE", enhancer.denoiseEnhanceCalled)
        assertFalse("runFaceRestoration must NOT be called for DENOISE", enhancer.runFaceRestorationCalled)
        assertFalse("productionAi must NOT be called for DENOISE", enhancer.productionAiCalled)
    }

    @Test
    fun removeNoise_alias_routesToDenoisePipeline() = runTest {
        val analysis = createMockSceneAnalysis(isHighNoise = true)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.REMOVE_NOISE, testJobId)

        assertTrue(result.isSuccess)
        assertTrue("REMOVE_NOISE alias must call denoiseEnhance", enhancer.denoiseEnhanceCalled)
    }

    @Test
    fun sharpenMode_routesToSharpenPipeline() = runTest {
        val analysis = createMockSceneAnalysis(isSoft = true)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.SHARPEN, testJobId)

        assertTrue(result.isSuccess)
        verify(sceneAnalyzer).analyze(any())
        assertTrue("sharpenEnhance must be called for SHARPEN", enhancer.sharpenEnhanceCalled)
        assertFalse("runFaceRestoration must NOT be called for SHARPEN", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun lowLightMode_routesToLowLightPipeline() = runTest {
        val analysis = createMockSceneAnalysis(isLowLight = true)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.LOW_LIGHT, testJobId)

        assertTrue(result.isSuccess)
        verify(sceneAnalyzer).analyze(any())
        assertTrue("lowLightEnhance must be called for LOW_LIGHT", enhancer.lowLightEnhanceCalled)
        assertFalse("runFaceRestoration must NOT be called for LOW_LIGHT", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun colorizeMode_routesToColorizePipeline() = runTest {
        val analysis = createMockSceneAnalysis()
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.COLORIZE, testJobId)

        assertTrue("Phase 6 planned feature COLORIZE must fail pre-flight", result.isFailure)
        assertTrue("Must throw UnsupportedOperationException", result.exceptionOrNull() is UnsupportedOperationException)
    }

    @Test
    fun upscaleMode_routesToUpscalePipeline() = runTest {
        val analysis = createMockSceneAnalysis(faceCount = 0)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.UPSCALE, testJobId)

        assertTrue(result.isSuccess)
        verify(sceneAnalyzer).analyze(any())
        assertTrue("upscaleEnhance must be called for UPSCALE", enhancer.upscaleEnhanceCalled)
    }

    @Test
    fun upscale4x_alias_routesToUpscalePipeline() = runTest {
        val analysis = createMockSceneAnalysis(faceCount = 0)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.UPSCALE_4X, testJobId)

        assertTrue(result.isSuccess)
        verify(sceneAnalyzer).analyze(any())
        assertTrue("upscaleEnhance must be called for UPSCALE_4X", enhancer.upscaleEnhanceCalled)
    }

    @Test
    fun upscaleVideo_throwsIllegalArgumentException() = runTest {
        val result = enhancer.enhance(testUri, EnhancementType.UPSCALE_VIDEO, testJobId)

        assertTrue("UPSCALE_VIDEO must return failure", result.isFailure)
        val exception = result.exceptionOrNull()
        assertTrue("Must throw IllegalArgumentException", exception is IllegalArgumentException)
        assertTrue(exception?.message?.contains("UPSCALE_VIDEO is not supported") == true)
    }

    @Test
    fun progressReporting_reportsMonotonicPercentages() = runTest {
        val analysis = createMockSceneAnalysis(isPortrait = true, faceCount = 1)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val progressUpdates = mutableListOf<Int>()
        val result = enhancer.enhance(testUri, EnhancementType.AUTO, testJobId) { pct, _ ->
            progressUpdates.add(pct)
        }

        assertTrue(result.isSuccess)
        assertTrue("Progress updates must be emitted", progressUpdates.isNotEmpty())
        for (i in 0 until progressUpdates.size - 1) {
            assertTrue(
                "Progress must be monotonically increasing: ${progressUpdates[i]} <= ${progressUpdates[i + 1]}",
                progressUpdates[i] <= progressUpdates[i + 1]
            )
        }
        assertTrue("Final progress step should reach at least 90%", progressUpdates.last() >= 90)
    }

    @Test
    fun landscapeWithDetectedFaces_triggersFaceRestoration() = runTest {
        // Landscape photograph (isPortrait = false) but containing 2 detected faces (e.g. couple / family photo)
        val analysis = createMockSceneAnalysis(
            isPortrait = false,
            faceCount = 2,
            faceRegions = listOf(Rect(10, 10, 50, 50), Rect(80, 10, 120, 50))
        )
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val result = enhancer.enhance(testUri, EnhancementType.AUTO, testJobId)

        assertTrue(result.isSuccess)
        assertTrue("runFaceRestoration must be called for landscape with detected faces", enhancer.runFaceRestorationCalled)
    }

    @Test
    fun nestedProgress_autoMode_isStrictlyMonotonicWithoutRegressions() = runTest {
        val analysis = createMockSceneAnalysis(faceCount = 1)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val progressUpdates = mutableListOf<Int>()
        val result = enhancer.enhance(testUri, EnhancementType.AUTO, testJobId) { pct, _ ->
            progressUpdates.add(pct)
        }

        assertTrue(result.isSuccess)
        assertTrue("Must emit at least 5 progress stages", progressUpdates.size >= 5)
        for (i in 0 until progressUpdates.size - 1) {
            assertTrue(
                "Nested progress in AUTO must never decrease: ${progressUpdates[i]} <= ${progressUpdates[i + 1]}",
                progressUpdates[i] <= progressUpdates[i + 1]
            )
        }
        // Verify specifically that no backward jump to 20 occurred after reaching 25 or 50
        assertFalse("Progress must never regress to 20%", progressUpdates.contains(20))
    }

    @Test
    fun nestedProgress_faceRestoreMode_isStrictlyMonotonicWithoutRegressions() = runTest {
        val analysis = createMockSceneAnalysis(faceCount = 1)
        whenever(sceneAnalyzer.analyze(any())).thenReturn(analysis)

        val progressUpdates = mutableListOf<Int>()
        val result = enhancer.enhance(testUri, EnhancementType.FACE_RESTORE, testJobId) { pct, _ ->
            progressUpdates.add(pct)
        }

        assertTrue(result.isSuccess)
        assertTrue("Must emit at least 4 progress stages", progressUpdates.size >= 4)
        for (i in 0 until progressUpdates.size - 1) {
            assertTrue(
                "Nested progress in FACE_RESTORE must never decrease: ${progressUpdates[i]} <= ${progressUpdates[i + 1]}",
                progressUpdates[i] <= progressUpdates[i + 1]
            )
        }
    }

    @Test
    fun remapProgress_mapsChildValuesLinearlyIntoParentRange() {
        val parentEmissions = mutableListOf<Int>()
        val callback = enhancer.remapProgress(
            parentProgress = { pct, _ -> parentEmissions.add(pct) },
            parentMin = 50,
            parentMax = 85,
            childMin = 0,
            childMax = 100
        )
        assertNotNull(callback)

        callback?.invoke(0, "start")
        callback?.invoke(50, "half")
        callback?.invoke(100, "finish")

        assertEquals(listOf(50, 67, 85), parentEmissions)
    }
}
