package com.clarityboost.app.ai

import com.clarityboost.app.data.enhancement.SceneAnalysis
import com.clarityboost.app.domain.model.EnhancementType

/**
 * Capability Status for Feature Modes in ClarityBoost.
 * Strictly adheres to the "Zero Fake Features" rule.
 */
enum class FeatureCapabilityStatus {
    AVAILABLE_NATIVE,    // Full native OpenCV / algorithmic implementation
    AVAILABLE_NEURAL,    // Full on-device ONNX neural implementation (GFPGAN / Real-ESRGAN)
    PROTOTYPE,           // Algorithmic prototype / proof-of-concept
    PLANNED_PHASE6       // Legitimate planned feature scheduled for Phase 6 dedicated model acquisition
}

/**
 * Authoritative Metadata for a user-facing enhancement mode.
 */
data class FeatureDescriptor(
    val featureId: String,
    val enhancementType: EnhancementType,
    val displayName: String,
    val description: String,
    val status: FeatureCapabilityStatus,
    val isAvailableOffline: Boolean = true,
    val requiredModels: List<String> = emptyList(),
    val supportedInputTypes: List<String> = listOf("image/jpeg", "image/png", "image/webp"),
    val defaultStages: List<EnhancementStageId>
)

/**
 * Central Feature Registry enforcing Feature Isolation and Orchestration across
 * all 14 mandatory Charter enhancement modes.
 */
object EnhancementRegistry {

    const val MODEL_GFPGAN = "models/gfpgan_v1.4_deterministic.onnx"
    const val MODEL_REAL_ESRGAN = "models/realesrgan_x4.onnx"
    const val MODEL_FACE_DETECTOR = "face_detector_v2.tflite"
    const val MODEL_NAFNET = "models/nafnet_gopro_width32.onnx"

    val FEATURES: Map<String, FeatureDescriptor> = listOf(
        // 1. AI Auto Enhance
        FeatureDescriptor(
            featureId = "ai_auto_enhance",
            enhancementType = EnhancementType.AUTO,
            displayName = "AI Auto Enhance",
            description = "Intelligently analyzes scene and builds dynamic multi-stage enhancement plan",
            status = FeatureCapabilityStatus.AVAILABLE_NEURAL,
            requiredModels = listOf(MODEL_REAL_ESRGAN, MODEL_GFPGAN),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.PRE_DENOISE,
                EnhancementStageId.STAGE_A_UPSCALE,
                EnhancementStageId.STAGE_B_FACE_RESTORE,
                EnhancementStageId.COLOR_CORRECTION,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 2. AI Face Restoration
        FeatureDescriptor(
            featureId = "ai_face_restoration",
            enhancementType = EnhancementType.FACE_RESTORE,
            displayName = "AI Face Restoration",
            description = "Restores high-fidelity facial features, eyes, and teeth using GFPGAN with scale-adaptive blend",
            status = FeatureCapabilityStatus.AVAILABLE_NEURAL,
            requiredModels = listOf(MODEL_GFPGAN),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.STAGE_B_FACE_RESTORE,
                EnhancementStageId.EYE_IRIS_REFINE,
                EnhancementStageId.TEETH_REFINE,
                EnhancementStageId.PORTRAIT_RELIGHT,
                EnhancementStageId.SMART_SHARPEN,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 3. AI UHD Upscaling
        FeatureDescriptor(
            featureId = "ai_uhd_upscaling",
            enhancementType = EnhancementType.UPSCALE,
            displayName = "AI UHD Upscaling (4x)",
            description = "Enlarges resolution 4x with Real-ESRGAN neural rolling-band tiling",
            status = FeatureCapabilityStatus.AVAILABLE_NEURAL,
            requiredModels = listOf(MODEL_REAL_ESRGAN),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.STAGE_A_UPSCALE,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 4. Denoise
        FeatureDescriptor(
            featureId = "ai_denoise",
            enhancementType = EnhancementType.DENOISE,
            displayName = "Denoise",
            description = "Removes high-frequency camera sensor grain, chromatic noise, and ISO speckle using native edge-preserving bilateral and non-local means filtering",
            status = FeatureCapabilityStatus.AVAILABLE_NATIVE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.PRE_DENOISE,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 5. AI Deblur
        FeatureDescriptor(
            featureId = "ai_deblur",
            enhancementType = EnhancementType.DEBLUR,
            displayName = "AI Motion Deblur",
            description = "Neural motion deblurring powered by NAFNet (Nonlinear Activation Free Network) trained on camera shake",
            status = FeatureCapabilityStatus.AVAILABLE_NEURAL,
            requiredModels = listOf(MODEL_NAFNET),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.PRE_DEBLUR,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 6. Old Photo Restoration
        FeatureDescriptor(
            featureId = "old_photo_restoration",
            enhancementType = EnhancementType.OLD_PHOTO,
            displayName = "Old Photo Restoration",
            description = "Multi-stage composite restoration: Deblocking, bilateral denoising, GFPGAN face restoration, and tone calibration (Prototype - Inpainting Planned for Phase 6)",
            status = FeatureCapabilityStatus.PROTOTYPE,
            requiredModels = listOf(MODEL_GFPGAN),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.JPEG_DEBLOCK,
                EnhancementStageId.PRE_DENOISE,
                EnhancementStageId.STAGE_B_FACE_RESTORE,
                EnhancementStageId.COLOR_CORRECTION,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 7. AI Colorization
        FeatureDescriptor(
            featureId = "ai_colorization",
            enhancementType = EnhancementType.COLORIZE,
            displayName = "AI Colorization",
            description = "AI-based colorization of monochrome images (Planned for Phase 6 with dedicated deep neural colorizer)",
            status = FeatureCapabilityStatus.PLANNED_PHASE6,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.COLOR_CORRECTION,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 8. Scratch & Damage Removal
        FeatureDescriptor(
            featureId = "scratch_removal",
            enhancementType = EnhancementType.SCRATCH_REMOVAL,
            displayName = "Scratch & Damage Removal",
            description = "High-precision morphological defect extraction and Navier-Stokes / Telea fast marching inpainting",
            status = FeatureCapabilityStatus.AVAILABLE_NATIVE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.PRE_DENOISE,
                EnhancementStageId.SCRATCH_INPAINT,
                EnhancementStageId.SMART_SHARPEN,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 9. Background Enhancement
        FeatureDescriptor(
            featureId = "background_enhance",
            enhancementType = EnhancementType.BACKGROUND_ENHANCE,
            displayName = "Background Depth & Matting",
            description = "Hair-aware portrait matting via multi-pass GrabCut and GuidedFilter edge refinement with depth-of-field bokeh defocus",
            status = FeatureCapabilityStatus.AVAILABLE_NATIVE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.BACKGROUND_DEFOCUS,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 10. AI Portrait Beautify
        FeatureDescriptor(
            featureId = "ai_beautify",
            enhancementType = EnhancementType.AI_BEAUTIFY,
            displayName = "AI Portrait Beautify",
            description = "Face-aware portrait refinement using GFPGAN restoration and soft tone balancing (Prototype)",
            status = FeatureCapabilityStatus.PROTOTYPE,
            requiredModels = listOf(MODEL_GFPGAN),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.STAGE_B_FACE_RESTORE,
                EnhancementStageId.COLOR_CORRECTION,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 11. Color Correction
        FeatureDescriptor(
            featureId = "color_correction",
            enhancementType = EnhancementType.COLOR_CORRECTION,
            displayName = "Color Correction",
            description = "Adaptive CLAHE contrast optimization and white-balance temperature correction",
            status = FeatureCapabilityStatus.AVAILABLE_NATIVE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.COLOR_CORRECTION,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 12. Low-Light Enhancement
        FeatureDescriptor(
            featureId = "low_light_enhancement",
            enhancementType = EnhancementType.LOW_LIGHT,
            displayName = "Low-Light Enhancement",
            description = "Lifts underexposed shadows while preventing noise amplification and highlight clipping",
            status = FeatureCapabilityStatus.AVAILABLE_NATIVE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.LOW_LIGHT_ADJUST,
                EnhancementStageId.COLOR_CORRECTION,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 13. JPEG Artifact Removal
        FeatureDescriptor(
            featureId = "jpeg_artifact_removal",
            enhancementType = EnhancementType.JPEG_ARTIFACT,
            displayName = "JPEG Artifact Removal",
            description = "DCT boundary smoothing and compression noise reduction filter (Prototype)",
            status = FeatureCapabilityStatus.PROTOTYPE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.JPEG_DEBLOCK,
                EnhancementStageId.OUTPUT_ENCODE
            )
        ),
        // 14. Smart Sharpening
        FeatureDescriptor(
            featureId = "smart_sharpening",
            enhancementType = EnhancementType.SHARPEN,
            displayName = "Smart Sharpening",
            description = "Edge-adaptive unsharp masking with strict thresholding to eliminate halos",
            status = FeatureCapabilityStatus.AVAILABLE_NATIVE,
            requiredModels = emptyList(),
            defaultStages = listOf(
                EnhancementStageId.SCENE_ANALYSIS,
                EnhancementStageId.SMART_SHARPEN,
                EnhancementStageId.OUTPUT_ENCODE
            )
        )
    ).associateBy { it.featureId }

    /**
     * Constructs a topologically sorted, evidence-based [EnhancementPlan] driven by [featureId].
     */
    fun buildPlan(
        featureId: String,
        sourceWidth: Int,
        sourceHeight: Int,
        analysis: SceneAnalysis?
    ): EnhancementPlan {
        val descriptor = FEATURES[featureId]
            ?: throw IllegalArgumentException("Unknown enhancement featureId: '$featureId'")
        if (descriptor.status == FeatureCapabilityStatus.PLANNED_PHASE6) {
            throw UnsupportedOperationException("Enhancement feature '$featureId' is scheduled for Phase 6 and cannot be executed.")
        }

        val stages = mutableListOf<EnhancementStage>()
        val rationaleBuilder = StringBuilder()

        // Stage 0: Always start with Scene Analysis
        stages.add(
            EnhancementStage(
                stageId = EnhancementStageId.SCENE_ANALYSIS,
                dependencies = emptyList()
            )
        )
        var lastStageId = EnhancementStageId.SCENE_ANALYSIS

        when (featureId) {
            "ai_auto_enhance" -> {
                rationaleBuilder.append("Auto Enhance Orchestration: ")
                if (analysis != null) {
                    // Rule 1: Low-Light
                    if (analysis.isLowLight || analysis.hasShadowClipping) {
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.LOW_LIGHT_ADJUST,
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[Low-Light: brightness=${analysis.brightness} < 0.35] ")
                    }

                    // Rule 2: Noise / Compression (Use validated PRE_DENOISE, avoid prototype JPEG_DEBLOCK in auto mode)
                    if (analysis.hasCompressionArtifacts || analysis.isHighNoise) {
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.PRE_DENOISE,
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[Denoise: artifacts/noise detected (noiseLevel=${analysis.noiseLevel})] ")
                    }

                    // Rule 3: Upscaling for smaller inputs
                    val maxDim = maxOf(sourceWidth, sourceHeight)
                    if (maxDim < 1080) {
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.STAGE_A_UPSCALE,
                            requiredModels = listOf(MODEL_REAL_ESRGAN),
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[UHD Upscale: dim=$maxDim < 1080p] ")
                    }

                    // Rule 4: Facial Restoration
                    if (analysis.faceCount > 0) {
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.STAGE_B_FACE_RESTORE,
                            requiredModels = listOf(MODEL_GFPGAN),
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[Face Restore: ${analysis.faceCount} face(s) detected] ")
                    }

                    // Rule 5: Color & Tone
                    if (analysis.needsWhiteBalanceCorrection || analysis.hasWashedColors) {
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.COLOR_CORRECTION,
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[Color Calibration: temp=${analysis.whiteBalance.colorTemperature}K] ")
                    }

                    // Rule 6: Smart Sharpening
                    if (analysis.isSoft && !analysis.isHighNoise) {
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.SMART_SHARPEN,
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[Smart Sharpen: sharpness=${analysis.sharpness} < 0.40] ")
                    }

                    if (stages.size == 1) { // Only SCENE_ANALYSIS added so far
                        val stage = EnhancementStage(
                            stageId = EnhancementStageId.COLOR_CORRECTION,
                            dependencies = listOf(lastStageId)
                        )
                        stages.add(stage)
                        lastStageId = stage.stageId
                        rationaleBuilder.append("[Balanced Standard Enhancement] ")
                    }
                } else {
                    val stage = EnhancementStage(
                        stageId = EnhancementStageId.COLOR_CORRECTION,
                        dependencies = listOf(lastStageId)
                    )
                    stages.add(stage)
                    lastStageId = stage.stageId
                    rationaleBuilder.append("[Standard Auto Baseline]")
                }
            }

            "ai_face_restoration" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.STAGE_B_FACE_RESTORE,
                    requiredModels = listOf(MODEL_GFPGAN),
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId

                val eyeStage = EnhancementStage(
                    stageId = EnhancementStageId.EYE_IRIS_REFINE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(eyeStage)
                lastStageId = eyeStage.stageId

                val teethStage = EnhancementStage(
                    stageId = EnhancementStageId.TEETH_REFINE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(teethStage)
                lastStageId = teethStage.stageId

                val relightStage = EnhancementStage(
                    stageId = EnhancementStageId.PORTRAIT_RELIGHT,
                    dependencies = listOf(lastStageId)
                )
                stages.add(relightStage)
                lastStageId = relightStage.stageId

                rationaleBuilder.append("Dedicated Face Restoration via GFPGAN with 10-Point Eye, Enamel & Pore Refinement")
            }

            "ai_uhd_upscaling" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.STAGE_A_UPSCALE,
                    requiredModels = listOf(MODEL_REAL_ESRGAN),
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated 4x UHD Upscaling via Real-ESRGAN (Zero face pass)")
            }

            "ai_denoise" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.PRE_DENOISE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated Edge-Preserving Denoise Filter")
            }

            "ai_deblur" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.PRE_DEBLUR,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated Deconvolution & Edge Restoration")
            }

            "old_photo_restoration" -> {
                val deblockStage = EnhancementStage(
                    stageId = EnhancementStageId.JPEG_DEBLOCK,
                    dependencies = listOf(lastStageId)
                )
                stages.add(deblockStage)
                lastStageId = deblockStage.stageId

                val denoiseStage = EnhancementStage(
                    stageId = EnhancementStageId.PRE_DENOISE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(denoiseStage)
                lastStageId = denoiseStage.stageId

                if ((analysis?.faceCount ?: 1) > 0) {
                    val faceStage = EnhancementStage(
                        stageId = EnhancementStageId.STAGE_B_FACE_RESTORE,
                        requiredModels = listOf(MODEL_GFPGAN),
                        dependencies = listOf(lastStageId)
                    )
                    stages.add(faceStage)
                    lastStageId = faceStage.stageId
                }

                val colorStage = EnhancementStage(
                    stageId = EnhancementStageId.COLOR_CORRECTION,
                    dependencies = listOf(lastStageId)
                )
                stages.add(colorStage)
                lastStageId = colorStage.stageId

                rationaleBuilder.append("Old Photo Multi-Stage: Deblock + Denoise + Face Restore + Tone Correction")
            }

            "ai_colorization" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.COLOR_CORRECTION,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated Color & Tone Calibration")
            }

            "scratch_removal" -> {
                val denoiseStage = EnhancementStage(
                    stageId = EnhancementStageId.PRE_DENOISE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(denoiseStage)
                lastStageId = denoiseStage.stageId

                val inpaintStage = EnhancementStage(
                    stageId = EnhancementStageId.SCRATCH_INPAINT,
                    dependencies = listOf(lastStageId)
                )
                stages.add(inpaintStage)
                lastStageId = inpaintStage.stageId

                val sharpenStage = EnhancementStage(
                    stageId = EnhancementStageId.SMART_SHARPEN,
                    dependencies = listOf(lastStageId)
                )
                stages.add(sharpenStage)
                lastStageId = sharpenStage.stageId

                rationaleBuilder.append("Native Morphological Scratch Inpainting & Defect Restoration")
            }

            "background_enhance" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.BACKGROUND_DEFOCUS,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated Background Depth & Defocus Optimization")
            }

            "ai_beautify" -> {
                val faceStage = EnhancementStage(
                    stageId = EnhancementStageId.STAGE_B_FACE_RESTORE,
                    requiredModels = listOf(MODEL_GFPGAN),
                    dependencies = listOf(lastStageId)
                )
                stages.add(faceStage)
                lastStageId = faceStage.stageId

                val eyeStage = EnhancementStage(
                    stageId = EnhancementStageId.EYE_IRIS_REFINE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(eyeStage)
                lastStageId = eyeStage.stageId

                val teethStage = EnhancementStage(
                    stageId = EnhancementStageId.TEETH_REFINE,
                    dependencies = listOf(lastStageId)
                )
                stages.add(teethStage)
                lastStageId = teethStage.stageId

                val relightStage = EnhancementStage(
                    stageId = EnhancementStageId.PORTRAIT_RELIGHT,
                    dependencies = listOf(lastStageId)
                )
                stages.add(relightStage)
                lastStageId = relightStage.stageId

                val toneStage = EnhancementStage(
                    stageId = EnhancementStageId.COLOR_CORRECTION,
                    dependencies = listOf(lastStageId)
                )
                stages.add(toneStage)
                lastStageId = toneStage.stageId

                rationaleBuilder.append("Portrait Beautify & Tone Refinement with Iris, Teeth and Microtexture Guard")
            }

            "color_correction" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.COLOR_CORRECTION,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated Tone & Color Balance Optimization")
            }

            "low_light_enhancement" -> {
                val lowLightStage = EnhancementStage(
                    stageId = EnhancementStageId.LOW_LIGHT_ADJUST,
                    dependencies = listOf(lastStageId)
                )
                stages.add(lowLightStage)
                lastStageId = lowLightStage.stageId

                val toneStage = EnhancementStage(
                    stageId = EnhancementStageId.COLOR_CORRECTION,
                    dependencies = listOf(lastStageId)
                )
                stages.add(toneStage)
                lastStageId = toneStage.stageId

                rationaleBuilder.append("Dedicated Low-Light Dynamic Range Expansion & Tone Balancing")
            }

            "jpeg_artifact_removal" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.JPEG_DEBLOCK,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated 8x8 DCT Deblocking & Compression Noise Removal")
            }

            "smart_sharpening" -> {
                val stage = EnhancementStage(
                    stageId = EnhancementStageId.SMART_SHARPEN,
                    dependencies = listOf(lastStageId)
                )
                stages.add(stage)
                lastStageId = stage.stageId
                rationaleBuilder.append("Dedicated Edge-Adaptive Smart Sharpening")
            }

            else -> {
                throw IllegalArgumentException("Unsupported featureId for plan construction: $featureId")
            }
        }

        // Always end with Output Encoding
        stages.add(
            EnhancementStage(
                stageId = EnhancementStageId.OUTPUT_ENCODE,
                dependencies = listOf(lastStageId)
            )
        )

        val enumType = EnhancementType.fromFeatureId(featureId)

        return EnhancementPlan(
            feature = enumType,
            featureId = featureId,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            sceneAnalysis = analysis,
            stages = stages,
            rationale = rationaleBuilder.toString().trim()
        )
    }

    /**
     * Overload supporting legacy callers dispatching with [EnhancementType].
     */
    fun buildPlan(
        type: EnhancementType,
        sourceWidth: Int,
        sourceHeight: Int,
        analysis: SceneAnalysis?
    ): EnhancementPlan {
        return buildPlan(type.featureId, sourceWidth, sourceHeight, analysis)
    }
}
