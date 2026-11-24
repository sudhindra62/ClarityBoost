package com.clarityboost.app.ai

import com.clarityboost.app.data.enhancement.SceneAnalysis
import com.clarityboost.app.domain.model.EnhancementType
import java.util.UUID

/**
 * Canonical Stage Identifiers for ClarityBoost Directed Processing Plans.
 */
enum class EnhancementStageId(
    val displayName: String,
    val description: String,
    val defaultWeight: Float
) {
    SCENE_ANALYSIS("Scene Analysis", "Estimating resolution, noise, exposure, and facial forensics", 0.10f),
    PRE_DENOISE("Adaptive Denoising", "Removing high-frequency sensor noise and film grain", 0.15f),
    PRE_DEBLUR("Deblurring & Deconvolution", "Restoring lost edges from camera shake and motion blur", 0.15f),
    LOW_LIGHT_ADJUST("Low-Light Expansion", "Lifting shadow underexposure and balancing dynamic range", 0.10f),
    JPEG_DEBLOCK("Compression Repair", "Eliminating 8x8 DCT blocking artifacts and mosquito noise", 0.10f),
    STAGE_A_UPSCALE("Real-ESRGAN UHD Upscale", "4x deep neural super-resolution with rolling-band tiling", 0.40f),
    STAGE_B_FACE_RESTORE("GFPGAN Face Restoration", "High-fidelity facial detail restoration with scale-adaptive blend", 0.35f),
    EYE_IRIS_REFINE("Eye & Iris Refinement", "Dense 10-point iris contour and specular preservation without synthetic eye replacement", 0.15f),
    TEETH_REFINE("Teeth & Oral Refinement", "Inner-lip contour and conservative enamel tone correction with gum protection", 0.15f),
    PORTRAIT_RELIGHT("Portrait Relighting & Texture Guard", "Surface normal illumination balancing with authentic pore preservation", 0.15f),
    BACKGROUND_DEFOCUS("Background Optimization", "Refining subject contrast and depth separation", 0.15f),
    SCRATCH_INPAINT("Scratch & Defect Inpainting", "Morphological defect detection and Navier-Stokes / Telea content inpainting", 0.15f),
    NATURAL_CLARITY("Natural AI Clarity", "Edge-preserving detail reconstruction, luminance-guided clarity and texture preservation", 0.25f),
    COLOR_CORRECTION("Tone & Color Calibration", "Adaptive histogram equalization (CLAHE) and white-balance correction", 0.10f),
    SMART_SHARPEN("Smart Edge Sharpening", "Edge-preserving unsharp masking with anti-ringing guard", 0.10f),
    OUTPUT_ENCODE("Output Encoding", "Lossless PNG / high-fidelity JPEG compression to gallery cache", 0.05f)
}

/**
 * Internal Tuning Profiles for Natural AI Clarity Refinement (Feature 1).
 *
 * LIGHT: Subtle edge acutance, gentle micro-contrast, zero risk of oversharpening.
 * NATURAL (Default): Balanced texture reconstruction, optimal for standard portraits and landscapes.
 * STRONG: Aggressive detail recovery for soft, degraded, or out-of-focus imagery.
 */
enum class NaturalClarityProfile(
    val id: String,
    val displayName: String,
    val boostFactor: Double,
    val unsharpStrength: Double,
    val enhancedBlendWeight: Double,
    val originalBlendWeight: Double
) {
    LIGHT("light", "Light Clarity", 1.15, 0.15, 0.70, 0.30),
    NATURAL("natural", "Natural Clarity", 1.30, 0.25, 0.85, 0.15),
    STRONG("strong", "Strong Restoration", 1.50, 0.35, 0.90, 0.10);

    companion object {
        fun fromId(id: String?): NaturalClarityProfile {
            return values().firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NATURAL
        }
    }
}

/**
 * A discrete executable stage within an [EnhancementPlan].
 */
data class EnhancementStage(
    val stageId: EnhancementStageId,
    val displayName: String = stageId.displayName,
    val requiredModels: List<String> = emptyList(),
    val dependencies: List<EnhancementStageId> = emptyList(),
    val weight: Float = stageId.defaultWeight,
    val parameters: Map<String, Any> = emptyMap()
)

/**
 * State of execution for an [EnhancementPlan].
 */
enum class PlanExecutionState {
    PENDING,
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED
}

/**
 * Directed Acyclic Graph (DAG) Plan representing the complete processing pipeline
 * for an image enhancement operation.
 *
 * Guarantees:
 * 1. Stages execute in strictly acyclic, topologically valid dependency order.
 * 2. No duplicate stages.
 * 3. Atomic cancellation token support.
 * 4. Transparent progress tracking normalized by stage weights.
 */
data class EnhancementPlan(
    val planId: String = UUID.randomUUID().toString(),
    val feature: EnhancementType,
    val featureId: String = feature.featureId,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sceneAnalysis: SceneAnalysis? = null,
    val stages: List<EnhancementStage>,
    val rationale: String = "Standard feature execution plan",
    var state: PlanExecutionState = PlanExecutionState.PENDING,
    var currentStageIndex: Int = 0,
    var progress: Float = 0.0f,
    var isCancelled: Boolean = false,
    var failureReason: String? = null
) {
    init {
        validateAcyclic()
    }

    /**
     * Validates that the stage list has no duplicate stages, no self-dependencies,
     * and that every dependency precedes the stage in execution order (topological order).
     */
    fun validateAcyclic() {
        val stageSet = stages.map { it.stageId }.toSet()
        val seenStages = mutableSetOf<EnhancementStageId>()
        for (stage in stages) {
            val id = stage.stageId
            require(!seenStages.contains(id)) {
                "Duplicate stage detected in EnhancementPlan: $id"
            }
            for (dep in stage.dependencies) {
                require(stageSet.contains(dep)) {
                    "Missing dependency: stage $id depends on $dep, but $dep is not present in plan"
                }
                require(seenStages.contains(dep)) {
                    "Dependency violation: stage $id depends on $dep, but $dep has not executed yet"
                }
            }
            seenStages.add(id)
        }
    }

    /**
     * Returns the union of all model identifiers required across all stages.
     */
    fun totalRequiredModels(): Set<String> {
        return stages.flatMap { it.requiredModels }.toSet()
    }

    /**
     * Calculates the overall plan progress given the current stage and its intra-stage progress [0.0..1.0].
     */
    fun computeProgress(currentStageId: EnhancementStageId, stageProgressFraction: Float): Float {
        val totalWeight = stages.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.001f)
        var accumulated = 0.0f
        for (stage in stages) {
            if (stage.stageId == currentStageId) {
                accumulated += stage.weight * stageProgressFraction.coerceIn(0.0f, 1.0f)
                break
            } else {
                accumulated += stage.weight
            }
        }
        val normalized = (accumulated / totalWeight).coerceIn(0.0f, 1.0f)
        this.progress = normalized
        return normalized
    }

    /**
     * Requests atomic cancellation of this plan.
     */
    fun cancel() {
        isCancelled = true
        state = PlanExecutionState.CANCELLED
    }
}
