package com.clarityboost.app.ai

import android.graphics.Bitmap
import com.clarityboost.app.data.enhancement.ColorProfile
import com.clarityboost.app.data.enhancement.EnhancementAlgorithms
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.ProcessingProfile
import com.clarityboost.app.data.enhancement.SceneAnalysis
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import com.clarityboost.app.domain.model.EnhancementType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EnhancementPlanStateUnitTest {

    private val sceneAnalyzer = mock<SceneAnalyzer>()
    private val algorithms = mock<EnhancementAlgorithms>()
    private val ortUpscaler = mock<OrtUpscaler>()
    private val ortFaceRestorer = mock<OrtFaceRestorer>()

    private lateinit var dummyBitmap: Bitmap
    private lateinit var dummyAnalysis: SceneAnalysis
    private lateinit var dummyConfig: EnhancementQualitySelector.ProcessingConfig
    private lateinit var dummyProfile: ProcessingProfile

    @Before
    fun setUp() {
        dummyBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        dummyAnalysis = SceneAnalysis(
            brightness = 0.5f,
            contrast = 0.5f,
            sharpness = 0.5f,
            noiseLevel = 0.1f,
            dynamicRange = 0.8f,
            saturation = 0.5f,
            isLowLight = false,
            isBacklit = false,
            isPortrait = false,
            isHighNoise = false,
            isSoft = false,
            hasWashedColors = false,
            hasCompressionArtifacts = false,
            hasShadowClipping = false,
            hasHighlightClipping = false,
            faceCount = 0,
            faceRegions = emptyList(),
            textureScore = 0.5f,
            recommendedProfile = ColorProfile.NATURAL
        )
        dummyConfig = EnhancementQualitySelector.ProcessingConfig(
            pyramidLevels = 3,
            maxInputMegapixels = 6,
            useGuidedFilter = true,
            guidedFilterRadius = 8,
            useTfLite = false,
            textureRecovery = true,
            description = "test"
        )
        dummyProfile = ProcessingProfile(
            imageResolutionLimit = 1920,
            sharpenStrength = 1.0f,
            textureRecoveryStrength = 1.0f,
            frequencySeparationEnabled = true,
            laplacianLevels = 3,
            useTemporalVideoFilters = false,
            useEyeEnhancement = false,
            useAdvancedToneMapping = false,
            maxVideoResolution = 1080,
            useParallelProcessing = false,
            maxThreads = 2,
            tier = com.clarityboost.app.data.enhancement.DeviceTier.MID_RANGE,
            tierLabel = "Mid Tier"
        )
    }

    @Test
    fun `empty plan fails preflight and transitions to FAILED without running`() = runBlocking {
        val executor = EnhancementStageExecutor(sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer)
        val emptyPlan = EnhancementPlan(
            planId = "plan_empty",
            feature = EnhancementType.AUTO,
            sourceWidth = 100,
            sourceHeight = 100,
            stages = emptyList()
        )

        assertEquals(PlanExecutionState.PENDING, emptyPlan.state)

        try {
            executor.executePlan(
                plan = emptyPlan,
                inputBitmap = dummyBitmap,
                initialAnalysis = dummyAnalysis,
                config = dummyConfig,
                profile = dummyProfile,
                onProgress = null
            )
            fail("Expected IllegalStateException for empty plan")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("contains no stages"))
        }

        assertEquals(PlanExecutionState.FAILED, emptyPlan.state)
        assertNotNull(emptyPlan.failureReason)
        assertTrue(emptyPlan.failureReason!!.contains("contains no stages"))
    }

    @Test
    fun `missing stage handler fails preflight and transitions to FAILED`() = runBlocking {
        val stage = EnhancementStage(
            stageId = EnhancementStageId.STAGE_A_UPSCALE,
            displayName = "Super Resolution",
            weight = 1.0f
        )
        val plan = EnhancementPlan(
            planId = "plan_missing_handler",
            feature = EnhancementType.UPSCALE,
            sourceWidth = 100,
            sourceHeight = 100,
            stages = listOf(stage)
        )

        // Custom executor with an empty handler registry
        val executorWithNoHandlers = EnhancementStageExecutor(
            sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer,
            customHandlers = emptyMap()
        )

        assertEquals(PlanExecutionState.PENDING, plan.state)

        try {
            executorWithNoHandlers.executePlan(
                plan = plan,
                inputBitmap = dummyBitmap,
                initialAnalysis = dummyAnalysis,
                config = dummyConfig,
                profile = dummyProfile,
                onProgress = null
            )
            fail("Expected IllegalStateException for unexecutable stage")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("no registered handler"))
        }

        assertEquals(PlanExecutionState.FAILED, plan.state)
        assertNotNull(plan.failureReason)
        assertTrue(plan.failureReason!!.contains("no registered handler"))
    }

    @Test
    fun `cancellation before execution marks plan CANCELLED`() = runBlocking {
        val stage = EnhancementStage(
            stageId = EnhancementStageId.SCENE_ANALYSIS,
            displayName = "Scene Analysis",
            weight = 1.0f
        )
        val plan = EnhancementPlan(
            planId = "plan_pre_cancelled",
            feature = EnhancementType.AUTO,
            sourceWidth = 100,
            sourceHeight = 100,
            stages = listOf(stage)
        )

        val executor = EnhancementStageExecutor(sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer)

        try {
            executor.executePlan(
                plan = plan,
                inputBitmap = dummyBitmap,
                initialAnalysis = dummyAnalysis,
                config = dummyConfig,
                profile = dummyProfile,
                onProgress = null,
                isCancelled = { true }
            )
            fail("Expected CancellationException")
        } catch (e: CancellationException) {
            assertTrue(e.message!!.contains("cancelled"))
        }

        assertEquals(PlanExecutionState.CANCELLED, plan.state)
        assertTrue(plan.isCancelled)
    }

    @Test
    fun `stage exception marks plan FAILED with reason`() = runBlocking {
        val failingStageId = EnhancementStageId.SCENE_ANALYSIS
        val failingHandler = object : EnhancementStageHandler {
            override val stageId = failingStageId
            override suspend fun execute(context: StageExecutionContext): Bitmap {
                throw RuntimeException("Simulated hardware error during stage")
            }
        }

        val stage = EnhancementStage(
            stageId = failingStageId,
            displayName = "Scene Analysis",
            weight = 1.0f
        )
        val plan = EnhancementPlan(
            planId = "plan_exception",
            feature = EnhancementType.AUTO,
            sourceWidth = 100,
            sourceHeight = 100,
            stages = listOf(stage)
        )

        val executor = EnhancementStageExecutor(
            sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer,
            customHandlers = mapOf(failingStageId to failingHandler)
        )

        try {
            executor.executePlan(
                plan = plan,
                inputBitmap = dummyBitmap,
                initialAnalysis = dummyAnalysis,
                config = dummyConfig,
                profile = dummyProfile,
                onProgress = null
            )
            fail("Expected RuntimeException")
        } catch (e: RuntimeException) {
            assertEquals("Simulated hardware error during stage", e.message)
        }

        assertEquals(PlanExecutionState.FAILED, plan.state)
        assertEquals("Simulated hardware error during stage", plan.failureReason)
    }

    @Test
    fun `successful execution transitions state to COMPLETED with monotonic progress`() = runBlocking {
        val dummyHandler1 = object : EnhancementStageHandler {
            override val stageId = EnhancementStageId.SCENE_ANALYSIS
            override suspend fun execute(context: StageExecutionContext): Bitmap {
                context.reportStageProgress(0.5f, "Halfway stage 1")
                return context.currentBitmap
            }
        }
        val dummyHandler2 = object : EnhancementStageHandler {
            override val stageId = EnhancementStageId.OUTPUT_ENCODE
            override suspend fun execute(context: StageExecutionContext): Bitmap {
                context.reportStageProgress(0.8f, "Finishing stage 2")
                return context.currentBitmap
            }
        }

        val stages = listOf(
            EnhancementStage(
                stageId = EnhancementStageId.SCENE_ANALYSIS,
                displayName = "Stage 1",
                weight = 0.5f
            ),
            EnhancementStage(
                stageId = EnhancementStageId.OUTPUT_ENCODE,
                displayName = "Stage 2",
                weight = 0.5f
            )
        )

        val plan = EnhancementPlan(
            planId = "plan_success",
            feature = EnhancementType.AUTO,
            sourceWidth = 100,
            sourceHeight = 100,
            stages = stages
        )

        val executor = EnhancementStageExecutor(
            sceneAnalyzer, algorithms, ortUpscaler, ortFaceRestorer,
            customHandlers = mapOf(
                EnhancementStageId.SCENE_ANALYSIS to dummyHandler1,
                EnhancementStageId.OUTPUT_ENCODE to dummyHandler2
            )
        )

        val reportedProgress = mutableListOf<Int>()
        val result = executor.executePlan(
            plan = plan,
            inputBitmap = dummyBitmap,
            initialAnalysis = dummyAnalysis,
            config = dummyConfig,
            profile = dummyProfile,
            onProgress = { pct, _ -> reportedProgress.add(pct) }
        )

        assertNotNull(result)
        assertEquals(PlanExecutionState.COMPLETED, plan.state)
        assertEquals(1.0f, plan.progress, 0.001f)

        // Verify strictly monotonic progress
        assertTrue("Expected progress reports", reportedProgress.isNotEmpty())
        for (i in 0 until reportedProgress.size - 1) {
            assertTrue(
                "Progress must be monotonically non-decreasing: ${reportedProgress[i]} <= ${reportedProgress[i + 1]}",
                reportedProgress[i] <= reportedProgress[i + 1]
            )
        }
    }
}
